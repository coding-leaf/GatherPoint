"""Organizer party session lifecycle endpoints (create, detail, update/complete, confirm)."""

from __future__ import annotations

import hashlib
import json
import sqlite3
from datetime import timedelta
from typing import Any
from uuid import uuid4

from fastapi import APIRouter, Depends, Path, Request, Response
from pydantic import BaseModel

from app.config import Settings
from app.db.database import Database
from app.gateways import GatewayError
from app.gateways.amap import AmapGateway
from app.schemas.foundation import ErrorCode, ErrorResponse
from app.schemas.party import (
    ConfirmPlanRequest,
    ConfirmPlanResponse,
    CreateSessionRequest,
    CreateSessionResponse,
    PublicConfirmedPlan,
    SessionDetailResponse,
    SessionStatus,
    SessionSummary,
    UpdateSessionRequest,
)
from app.services.lifecycle import (
    AUTO_COMPLETE_HOURS,
    SESSION_EXPIRY_DAYS,
    build_public_confirmed_plan,
    build_session_summary,
    generate_organizer_token,
    generate_share_code,
    hash_token,
    load_checkins,
    load_latest_job_brief,
    load_participant_rows,
    load_participants,
    parse_iso_datetime,
    parse_weather_snapshot,
    require_organizer_session,
    to_iso_utc,
    utc_now,
)
from app.services.planner import PlanningService

router = APIRouter(prefix="/api/v1/sessions", tags=["Sessions"])


def _normalize_etag(tag: str) -> str:
    cleaned = tag.strip()
    if cleaned.startswith(("W/", "w/")):
        cleaned = cleaned[2:].strip()
    return cleaned


def apply_weak_etag(
    request: Request,
    response: Response,
    model: BaseModel,
) -> Any:
    """Attach a weak ETag header; return 304 Not Modified when If-None-Match matches."""
    digest = hashlib.sha256(model.model_dump_json().encode("utf-8")).hexdigest()[:16]
    etag = f'W/"{digest}"'
    response.headers["ETag"] = etag

    raw_if_none_match = request.headers.get("if-none-match")
    if raw_if_none_match:
        target = _normalize_etag(etag)
        for part in raw_if_none_match.split(","):
            candidate = part.strip()
            if candidate == "*" or (candidate and _normalize_etag(candidate) == target):
                return Response(status_code=304, headers={"ETag": etag})
    return model


def _build_session_summary(session_row: dict[str, Any], public_base_url: str) -> SessionSummary:
    summary = build_session_summary(session_row, public_base_url)
    raw_expected = session_row.get("expected_participants")
    expected_val = int(raw_expected) if raw_expected is not None else None
    return summary.model_copy(update={"expected_participants": expected_val})


async def _assemble_session_detail(
    db: Database,
    session_row: dict[str, Any],
    public_base_url: str,
) -> SessionDetailResponse:
    from app.routers.photos import load_session_photos

    session_id = str(session_row["session_id"])
    participants = await load_participants(db, session_id)
    checkins = await load_checkins(db, session_id)
    latest_job = await load_latest_job_brief(db, session_id)
    shared_photos = await load_session_photos(db, session_id)
    return SessionDetailResponse(
        session=_build_session_summary(session_row, public_base_url),
        participants=participants,
        weather_snapshot=parse_weather_snapshot(session_row.get("weather_snapshot_json")),
        latest_job=latest_job,
        checkins=checkins,
        shared_photos=shared_photos,
    )


async def _refresh_and_maybe_complete_in_tx(conn: Any, session_id: str) -> dict[str, Any]:
    async with conn.execute(
        "SELECT * FROM party_sessions WHERE session_id = ? LIMIT 1;",
        (session_id,),
    ) as cursor:
        row = await cursor.fetchone()
    if row is None:
        raise GatewayError(
            code=ErrorCode.SESSION_NOT_FOUND.value,
            message="聚会局不存在",
            http_status=404,
            retryable=False,
        )
    session = dict(row)
    if str(session["status"]) == SessionStatus.CONFIRMED.value:
        now = utc_now()
        if now > parse_iso_datetime(session["target_time"]) + timedelta(hours=AUTO_COMPLETE_HOURS):
            now_iso = to_iso_utc(now)
            await conn.execute(
                """
                UPDATE party_sessions
                   SET status = 'COMPLETED',
                       completed_at = COALESCE(completed_at, ?),
                       updated_at = ?
                 WHERE session_id = ? AND status = 'CONFIRMED';
                """,
                (now_iso, now_iso, session_id),
            )
            session["status"] = SessionStatus.COMPLETED.value
            session["completed_at"] = session.get("completed_at") or now_iso
            session["updated_at"] = now_iso
    return session


@router.post(
    "",
    operation_id="createSession",
    status_code=201,
    response_model=CreateSessionResponse,
    responses={422: {"model": ErrorResponse}},
)
async def create_session(
    req: CreateSessionRequest,
    request: Request,
) -> CreateSessionResponse:
    """Create a new party session returning the one-time plaintext organizer_token."""
    db: Database = request.app.state.db
    settings: Settings = request.app.state.settings

    now = utc_now()
    now_iso = to_iso_utc(now)
    expires_iso = to_iso_utc(now + timedelta(days=SESSION_EXPIRY_DAYS))
    target_iso = to_iso_utc(parse_iso_datetime(req.target_time))

    session_id = f"sess_{uuid4().hex}"
    organizer_token = generate_organizer_token()
    token_hash = hash_token(organizer_token)

    inserted_row: dict[str, Any] | None = None
    for _attempt in range(5):
        share_code = generate_share_code(10)
        try:
            async with db.immediate_transaction() as conn:
                await conn.execute(
                    """
                    INSERT INTO party_sessions (
                        session_id, share_code, organizer_token_hash,
                        title, city, target_time, time_slot, mode,
                        expected_participants,
                        status, planning_version,
                        created_at, updated_at, expires_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'COLLECTING', 0, ?, ?, ?);
                    """,
                    (
                        session_id,
                        share_code,
                        token_hash,
                        req.title.strip(),
                        req.city.strip(),
                        target_iso,
                        req.time_slot.value,
                        req.mode.value,
                        req.expected_participants,
                        now_iso,
                        now_iso,
                        expires_iso,
                    ),
                )
                async with conn.execute(
                    "SELECT * FROM party_sessions WHERE session_id = ? LIMIT 1;",
                    (session_id,),
                ) as cursor:
                    row = await cursor.fetchone()
                if row is not None:
                    inserted_row = dict(row)
            break
        except sqlite3.IntegrityError:
            continue

    if inserted_row is None:
        raise GatewayError(
            code=ErrorCode.INTERNAL_ERROR.value,
            message="生成聚会分享码失败，请重试",
            http_status=500,
            retryable=True,
        )

    return CreateSessionResponse(
        session=_build_session_summary(inserted_row, settings.public_base_url),
        organizer_token=organizer_token,
    )


@router.get(
    "/{session_id}",
    operation_id="getSessionDetail",
    response_model=SessionDetailResponse,
    responses={
        401: {"model": ErrorResponse},
        404: {"model": ErrorResponse},
    },
)
async def get_session_detail(
    request: Request,
    response: Response,
    session_id: str = Path(..., min_length=8, max_length=64),
    session: dict[str, Any] = Depends(require_organizer_session),
) -> SessionDetailResponse:
    """Return full organizer view (applies 12h lazy CONFIRMED -> COMPLETED)."""
    db: Database = request.app.state.db
    settings: Settings = request.app.state.settings
    detail = await _assemble_session_detail(db, session, settings.public_base_url)
    return apply_weak_etag(request, response, detail)


@router.patch(
    "/{session_id}",
    operation_id="updateSession",
    response_model=SessionDetailResponse,
    responses={
        401: {"model": ErrorResponse},
        404: {"model": ErrorResponse},
        409: {"model": ErrorResponse},
        422: {"model": ErrorResponse},
    },
)
async def update_session(
    req: UpdateSessionRequest,
    request: Request,
    session_id: str = Path(..., min_length=8, max_length=64),
    _session: dict[str, Any] = Depends(require_organizer_session),
) -> SessionDetailResponse:
    """Update planning config (COLLECTING/GENERATED) or mark CONFIRMED -> COMPLETED."""
    db: Database = request.app.state.db
    settings: Settings = request.app.state.settings
    now_iso = to_iso_utc(utc_now())

    expected_requested = (
        ("expected_participants" in req.model_fields_set)
        or req.clear_expected_participants
    )
    config_requested = expected_requested or any(
        val is not None
        for val in (req.title, req.city, req.target_time, req.time_slot, req.mode)
    )

    async with db.immediate_transaction() as conn:
        current = await _refresh_and_maybe_complete_in_tx(conn, session_id)
        status = str(current["status"])

        if status == SessionStatus.COMPLETED.value:
            if req.status == "COMPLETED" and not config_requested:
                updated_row = current
            else:
                raise GatewayError(
                    code=ErrorCode.SESSION_LOCKED.value,
                    message="聚会已结束归档，不能再修改配置",
                    http_status=409,
                    retryable=False,
                )
        elif status == SessionStatus.CONFIRMED.value:
            if config_requested:
                raise GatewayError(
                    code=ErrorCode.SESSION_LOCKED.value,
                    message="聚会已定案锁定，不能修改配置（仅支持手动结束聚会）",
                    http_status=409,
                    retryable=False,
                )
            if req.status == "COMPLETED":
                await conn.execute(
                    """
                    UPDATE party_sessions
                       SET status = 'COMPLETED',
                           completed_at = COALESCE(completed_at, ?),
                           updated_at = ?
                     WHERE session_id = ?;
                    """,
                    (now_iso, now_iso, session_id),
                )
                async with conn.execute(
                    "SELECT * FROM party_sessions WHERE session_id = ? LIMIT 1;",
                    (session_id,),
                ) as cursor:
                    updated_row = dict(await cursor.fetchone())
            else:
                updated_row = current
        else:
            # COLLECTING / GENERATED
            if req.status == "COMPLETED":
                raise GatewayError(
                    code=ErrorCode.SESSION_LOCKED.value,
                    message="仅已定案的聚会可手动结束归档",
                    http_status=409,
                    retryable=False,
                )

            updates: list[str] = []
            params: list[Any] = []
            planning_changed = False

            if req.title is not None:
                clean_title = req.title.strip()
                if clean_title != str(current["title"]):
                    updates.append("title = ?")
                    params.append(clean_title)
            if req.city is not None:
                clean_city = req.city.strip()
                if clean_city != str(current["city"]):
                    updates.append("city = ?")
                    params.append(clean_city)
                    planning_changed = True
            if req.target_time is not None:
                new_target_dt = parse_iso_datetime(req.target_time)
                old_target_dt = parse_iso_datetime(current["target_time"])
                if new_target_dt != old_target_dt:
                    updates.append("target_time = ?")
                    params.append(to_iso_utc(new_target_dt))
                    planning_changed = True
            if req.time_slot is not None and req.time_slot.value != str(current["time_slot"]):
                updates.append("time_slot = ?")
                params.append(req.time_slot.value)
                planning_changed = True
            if req.mode is not None and req.mode.value != str(current["mode"]):
                updates.append("mode = ?")
                params.append(req.mode.value)
                planning_changed = True
            # Soft target expected_participants: NEVER bumps planning_version and allows < participant_count.
            if req.clear_expected_participants or (
                "expected_participants" in req.model_fields_set and req.expected_participants is None
            ):
                if current.get("expected_participants") is not None:
                    updates.append("expected_participants = NULL")
            elif req.expected_participants is not None:
                old_exp = (
                    int(current["expected_participants"])
                    if current.get("expected_participants") is not None
                    else None
                )
                if req.expected_participants != old_exp:
                    updates.append("expected_participants = ?")
                    params.append(req.expected_participants)

            if planning_changed:
                updates.append("planning_version = planning_version + 1")

            if updates:
                updates.append("updated_at = ?")
                params.append(now_iso)
                params.append(session_id)
                await conn.execute(
                    f"UPDATE party_sessions SET {', '.join(updates)} WHERE session_id = ?;",
                    tuple(params),
                )
                async with conn.execute(
                    "SELECT * FROM party_sessions WHERE session_id = ? LIMIT 1;",
                    (session_id,),
                ) as cursor:
                    updated_row = dict(await cursor.fetchone())
            else:
                updated_row = current

    return await _assemble_session_detail(db, updated_row, settings.public_base_url)


@router.post(
    "/{session_id}/confirm",
    operation_id="confirmSessionPlan",
    response_model=ConfirmPlanResponse,
    responses={
        401: {"model": ErrorResponse},
        404: {"model": ErrorResponse},
        409: {"model": ErrorResponse},
    },
)
async def confirm_session_plan(
    req: ConfirmPlanRequest,
    request: Request,
    session_id: str = Path(..., min_length=8, max_length=64),
    _session: dict[str, Any] = Depends(require_organizer_session),
) -> ConfirmPlanResponse:
    """Confirm and lock a plan atomically, freezing the H5 State 2 public snapshot."""
    db: Database = request.app.state.db
    settings: Settings = request.app.state.settings
    amap_gateway: AmapGateway = request.app.state.amap_gateway
    planning_service: PlanningService = request.app.state.planning_service
    now = utc_now()
    now_iso = to_iso_utc(now)

    async with db.immediate_transaction() as conn:
        current = await _refresh_and_maybe_complete_in_tx(conn, session_id)
        status = str(current["status"])

        if status == SessionStatus.COMPLETED.value:
            raise GatewayError(
                code=ErrorCode.SESSION_LOCKED.value,
                message="聚会已结束，不能再修改定案方案",
                http_status=409,
                retryable=False,
            )

        if status == SessionStatus.CONFIRMED.value:
            selected_plan_id = current.get("selected_plan_id")
            if selected_plan_id != req.plan_id:
                raise GatewayError(
                    code=ErrorCode.SESSION_LOCKED.value,
                    message="聚会已定案锁定其他方案，无法更换",
                    http_status=409,
                    retryable=False,
                )
            plan_model, _job_dict = await planning_service.load_plan_by_id(current, req.plan_id)
            raw_snapshot = current.get("confirmed_snapshot_json")
            if raw_snapshot:
                snapshot_data = (
                    raw_snapshot if isinstance(raw_snapshot, dict) else json.loads(str(raw_snapshot))
                )
                public_plan = PublicConfirmedPlan.model_validate(snapshot_data)
            else:
                participant_rows = await load_participant_rows(db, session_id)
                public_plan = build_public_confirmed_plan(
                    plan_model,
                    current,
                    participant_rows,
                    amap_gateway=amap_gateway,
                    confirmed_at=parse_iso_datetime(current["updated_at"]),
                )
            return ConfirmPlanResponse(
                session=_build_session_summary(current, settings.public_base_url),
                confirmed_plan=plan_model,
                public_confirmed_plan=public_plan,
            )

        # COLLECTING / GENERATED: ensure plan exists and belongs to the latest succeeded job.
        plan_model, plan_job = await planning_service.load_plan_by_id(current, req.plan_id)
        async with conn.execute(
            """
            SELECT job_id
              FROM generation_jobs
             WHERE session_id = ?
               AND status = 'SUCCEEDED'
             ORDER BY created_at DESC, rowid DESC
             LIMIT 1;
            """,
            (session_id,),
        ) as cursor:
            latest_job_row = await cursor.fetchone()

        if latest_job_row is None or str(plan_job.get("job_id")) != str(latest_job_row["job_id"]):
            raise GatewayError(
                code=ErrorCode.SESSION_LOCKED.value,
                message="该方案来自历史已过期批次，请确认最新生成结果中的方案",
                http_status=409,
                retryable=False,
            )

        participant_rows = await load_participant_rows(db, session_id)
        public_plan = build_public_confirmed_plan(
            plan_model,
            current,
            participant_rows,
            amap_gateway=amap_gateway,
            confirmed_at=now,
        )
        snapshot_json = json.dumps(public_plan.model_dump(mode="json"), ensure_ascii=False)

        await conn.execute(
            """
            UPDATE party_sessions
               SET status = 'CONFIRMED',
                   selected_plan_id = ?,
                   confirmed_snapshot_json = ?,
                   updated_at = ?
             WHERE session_id = ?;
            """,
            (req.plan_id, snapshot_json, now_iso, session_id),
        )
        async with conn.execute(
            "SELECT * FROM party_sessions WHERE session_id = ? LIMIT 1;",
            (session_id,),
        ) as cursor:
            updated_row = dict(await cursor.fetchone())

    return ConfirmPlanResponse(
        session=_build_session_summary(updated_row, settings.public_base_url),
        confirmed_plan=plan_model,
        public_confirmed_plan=public_plan,
    )
