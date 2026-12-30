"""No-vote two-state public H5 endpoints (State 1 form, State 2 invite/check-in or read-only recap)."""

from __future__ import annotations

import json
from datetime import timedelta
from typing import Any
from uuid import uuid4

from fastapi import APIRouter, Header, Path, Request, Response

from app.db.database import Database
from app.gateways import GatewayError
from app.routers.sessions import apply_weak_etag
from app.schemas.foundation import ErrorCode, ErrorResponse
from app.schemas.party import (
    CheckinBoardResponse,
    CheckinItem,
    CheckinStatus,
    CheckinUpsertRequest,
    PublicConfirmedPlan,
    PublicParticipantSubmitRequest,
    PublicParticipantSubmitResponse,
    PublicSessionResponse,
    SessionMode,
    SessionStatus,
    TimeSlot,
)
from app.services.lifecycle import (
    AUTO_COMPLETE_HOURS,
    MAX_PARTICIPANTS,
    get_public_session_or_raise,
    get_quick_landmarks,
    load_checkins,
    load_participant_rows,
    parse_iso_datetime,
    to_iso_utc,
    utc_now,
)

router = APIRouter(prefix="/api/v1/public/sessions/{share_code}", tags=["PublicH5"])

_SHARE_CODE_PATTERN = r"^[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{10}$"

_PUBLIC_RESPONSES: dict[int | str, dict[str, Any]] = {
    404: {"model": ErrorResponse},
    409: {"model": ErrorResponse},
    410: {"model": ErrorResponse},
    422: {"model": ErrorResponse},
    429: {"model": ErrorResponse},
}


def _clean_idempotency_key(raw_key: str) -> str:
    cleaned = raw_key.strip()
    if len(cleaned) < 8 or len(cleaned) > 128:
        raise GatewayError(
            code=ErrorCode.VALIDATION_ERROR.value,
            message="Idempotency-Key 请求头须为 8–128 位非空字符",
            http_status=422,
            retryable=False,
        )
    return cleaned


def _dedupe_enum_values(items: list[Any]) -> list[str]:
    seen: set[str] = set()
    out: list[str] = []
    for item in items:
        val = item.value if hasattr(item, "value") else str(item)
        if val not in seen:
            seen.add(val)
            out.append(val)
    return out


async def _fetch_public_session_in_tx(conn: Any, share_code: str) -> dict[str, Any]:
    """Fetch session by share_code inside BEGIN IMMEDIATE, check 7d expiry, and apply 12h lazy complete."""
    async with conn.execute(
        "SELECT * FROM party_sessions WHERE share_code = ? LIMIT 1;",
        (share_code,),
    ) as cursor:
        row = await cursor.fetchone()
    if row is None:
        raise GatewayError(
            code=ErrorCode.SESSION_NOT_FOUND.value,
            message="聚会分享码不存在",
            http_status=404,
            retryable=False,
        )
    session = dict(row)
    now = utc_now()
    if parse_iso_datetime(session["expires_at"]) <= now:
        raise GatewayError(
            code=ErrorCode.SESSION_EXPIRED.value,
            message="聚会分享链接已超过 7 天有效期",
            http_status=410,
            retryable=False,
        )
    if str(session["status"]) == SessionStatus.CONFIRMED.value:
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
                (now_iso, now_iso, str(session["session_id"])),
            )
            session["status"] = SessionStatus.COMPLETED.value
            session["completed_at"] = session.get("completed_at") or now_iso
            session["updated_at"] = now_iso
    return session


async def _load_checkins_in_tx(conn: Any, session_id: str) -> list[CheckinItem]:
    async with conn.execute(
        """
        SELECT nickname, status, seat_note, updated_at
          FROM session_checkins
         WHERE session_id = ?
         ORDER BY updated_at DESC, client_key ASC;
        """,
        (session_id,),
    ) as cursor:
        rows = await cursor.fetchall()
    return [
        CheckinItem(
            nickname=str(r["nickname"]),
            status=CheckinStatus(str(r["status"])),
            seat_note=str(r["seat_note"]) if r["seat_note"] is not None else None,
            updated_at=parse_iso_datetime(r["updated_at"]),
        )
        for r in rows
    ]


@router.get(
    "",
    operation_id="getPublicSession",
    response_model=PublicSessionResponse,
    responses={
        404: {"model": ErrorResponse},
        410: {"model": ErrorResponse},
    },
)
async def get_public_session(
    request: Request,
    response: Response,
    share_code: str = Path(..., pattern=_SHARE_CODE_PATTERN),
) -> PublicSessionResponse:
    """Privacy-sanitized two-state H5 view with 12h lazy CONFIRMED -> COMPLETED transition."""
    db: Database = request.app.state.db
    session = await get_public_session_or_raise(db, share_code)
    session_id = str(session["session_id"])
    status = SessionStatus(str(session["status"]))

    participant_rows = await load_participant_rows(db, session_id)
    submitted_nicknames = [str(r["nickname"]) for r in participant_rows]

    has_draft_plans = status == SessionStatus.GENERATED
    confirmed_plan: PublicConfirmedPlan | None = None
    checkins: list[CheckinItem] = []

    if status in (SessionStatus.CONFIRMED, SessionStatus.COMPLETED):
        raw_snapshot = session.get("confirmed_snapshot_json")
        if raw_snapshot:
            data = raw_snapshot if isinstance(raw_snapshot, dict) else json.loads(str(raw_snapshot))
            confirmed_plan = PublicConfirmedPlan.model_validate(data)
        checkins = await load_checkins(db, session_id)

    payload = PublicSessionResponse(
        share_code=str(session["share_code"]),
        title=str(session["title"]),
        city=str(session["city"]),
        target_time=parse_iso_datetime(session["target_time"]),
        time_slot=TimeSlot(str(session["time_slot"])),
        mode=SessionMode(str(session["mode"])),
        status=status,
        expires_at=parse_iso_datetime(session["expires_at"]),
        participant_count=min(MAX_PARTICIPANTS, len(participant_rows)),
        expected_participants=(
            int(session["expected_participants"])
            if session.get("expected_participants") is not None
            else None
        ),
        max_participants=8,
        submitted_nicknames=submitted_nicknames,
        quick_landmarks=get_quick_landmarks(str(session["city"])),
        has_draft_plans=has_draft_plans,
        confirmed_plan=confirmed_plan,
        checkins=checkins,
        shared_photos=await _load_public_session_photos(db, session_id),
    )
    return apply_weak_etag(request, response, payload)


async def _load_public_session_photos(db: Database, session_id: str) -> list[Any]:
    from app.routers.photos import load_session_photos

    return await load_session_photos(db, session_id)


@router.post(
    "/participants",
    operation_id="submitPublicParticipant",
    response_model=PublicParticipantSubmitResponse,
    responses=_PUBLIC_RESPONSES,
)
async def submit_public_participant(
    req: PublicParticipantSubmitRequest,
    request: Request,
    share_code: str = Path(..., pattern=_SHARE_CODE_PATTERN),
    idempotency_key: str = Header(..., alias="Idempotency-Key", min_length=8, max_length=128),
) -> PublicParticipantSubmitResponse:
    """Submit or update caller's own expectation; existing Idempotency-Key bypasses the 8-member cap."""
    clean_key = _clean_idempotency_key(idempotency_key)
    db: Database = request.app.state.db
    now_iso = to_iso_utc(utc_now())

    hard_avoid_json = json.dumps(_dedupe_enum_values(req.hard_avoid_tags), ensure_ascii=False)
    prefer_json = json.dumps(_dedupe_enum_values(req.prefer_categories), ensure_ascii=False)
    nickname = req.nickname.strip()
    origin_name = req.origin_name.strip()

    async with db.immediate_transaction() as conn:
        session = await _fetch_public_session_in_tx(conn, share_code)
        session_id = str(session["session_id"])
        if str(session["status"]) in (
            SessionStatus.CONFIRMED.value,
            SessionStatus.COMPLETED.value,
        ):
            raise GatewayError(
                code=ErrorCode.SESSION_LOCKED.value,
                message="团长已定案或聚会已结束，无法再修改期望",
                http_status=409,
                retryable=False,
            )

        # CRITICAL INVARIANT: check existing (session_id, idempotency_key) FIRST
        # so an already-submitted companion can edit their own record even at 8/8.
        async with conn.execute(
            """
            SELECT id
              FROM participant_expectations
             WHERE session_id = ? AND idempotency_key = ?
             LIMIT 1;
            """,
            (session_id, clean_key),
        ) as cursor:
            existing = await cursor.fetchone()

        if existing is not None:
            participant_id = str(existing["id"])
            updated = True
            await conn.execute(
                """
                UPDATE participant_expectations
                   SET nickname = ?,
                       origin_name = ?,
                       origin_gcj02_lat = ?,
                       origin_gcj02_lng = ?,
                       travel_mode = ?,
                       budget_max = ?,
                       hard_avoid_tags_json = ?,
                       prefer_categories_json = ?,
                       is_active = 1,
                       source = 'WEB_FORM',
                       updated_at = ?
                 WHERE id = ? AND session_id = ?;
                """,
                (
                    nickname,
                    origin_name,
                    float(req.origin_gcj02_lat),
                    float(req.origin_gcj02_lng),
                    req.travel_mode.value,
                    int(req.budget_max),
                    hard_avoid_json,
                    prefer_json,
                    now_iso,
                    participant_id,
                    session_id,
                ),
            )
        else:
            async with conn.execute(
                "SELECT COUNT(*) AS cnt FROM participant_expectations WHERE session_id = ?;",
                (session_id,),
            ) as cursor:
                cnt_row = await cursor.fetchone()
            current_count = int(cnt_row["cnt"]) if cnt_row is not None else 0
            if current_count >= MAX_PARTICIPANTS:
                raise GatewayError(
                    code=ErrorCode.PARTICIPANT_LIMIT_REACHED.value,
                    message="聚会已满 8 人，请联系团长调整",
                    http_status=409,
                    retryable=False,
                )
            participant_id = f"p_{uuid4().hex}"
            updated = False
            await conn.execute(
                """
                INSERT INTO participant_expectations (
                    id, session_id, nickname, origin_name,
                    origin_gcj02_lat, origin_gcj02_lng,
                    travel_mode, budget_max,
                    hard_avoid_tags_json, prefer_categories_json,
                    is_active, source, idempotency_key,
                    created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, 'WEB_FORM', ?, ?, ?);
                """,
                (
                    participant_id,
                    session_id,
                    nickname,
                    origin_name,
                    float(req.origin_gcj02_lat),
                    float(req.origin_gcj02_lng),
                    req.travel_mode.value,
                    int(req.budget_max),
                    hard_avoid_json,
                    prefer_json,
                    clean_key,
                    now_iso,
                    now_iso,
                ),
            )

        await conn.execute(
            """
            UPDATE party_sessions
               SET planning_version = planning_version + 1,
                   updated_at = ?
             WHERE session_id = ?;
            """,
            (now_iso, session_id),
        )
        async with conn.execute(
            "SELECT COUNT(*) AS cnt FROM participant_expectations WHERE session_id = ?;",
            (session_id,),
        ) as cursor:
            total_row = await cursor.fetchone()
        participant_count = int(total_row["cnt"]) if total_row is not None else 1

    return PublicParticipantSubmitResponse(
        participant_id=participant_id,
        nickname=nickname,
        updated=updated,
        participant_count=participant_count,
        max_participants=8,
    )


@router.put(
    "/checkin",
    operation_id="upsertSessionCheckin",
    response_model=CheckinBoardResponse,
    responses={
        404: {"model": ErrorResponse},
        409: {"model": ErrorResponse},
        410: {"model": ErrorResponse},
        422: {"model": ErrorResponse},
    },
)
async def upsert_session_checkin(
    req: CheckinUpsertRequest,
    request: Request,
    share_code: str = Path(..., pattern=_SHARE_CODE_PATTERN),
    idempotency_key: str = Header(..., alias="Idempotency-Key", min_length=8, max_length=128),
) -> CheckinBoardResponse:
    """Upsert 4-state check-in and table note (ONLY allowed in CONFIRMED state)."""
    clean_key = _clean_idempotency_key(idempotency_key)
    db: Database = request.app.state.db
    now_iso = to_iso_utc(utc_now())
    nickname = req.nickname.strip()
    seat_note = req.seat_note.strip() if req.seat_note is not None and req.seat_note.strip() else None

    async with db.immediate_transaction() as conn:
        session = await _fetch_public_session_in_tx(conn, share_code)
        session_id = str(session["session_id"])
        if str(session["status"]) != SessionStatus.CONFIRMED.value:
            raise GatewayError(
                code=ErrorCode.SESSION_LOCKED.value,
                message="仅已定案且未结束的聚会支持轻签到与报桌号",
                http_status=409,
                retryable=False,
            )

        # CRITICAL INVARIANT: check existing (session_id, client_key) FIRST
        # so an already-checked-in companion can update status/seat_note even at 8/8.
        async with conn.execute(
            """
            SELECT 1
              FROM session_checkins
             WHERE session_id = ? AND client_key = ?
             LIMIT 1;
            """,
            (session_id, clean_key),
        ) as cursor:
            existing = await cursor.fetchone()

        if existing is not None:
            await conn.execute(
                """
                UPDATE session_checkins
                   SET nickname = ?,
                       status = ?,
                       seat_note = ?,
                       updated_at = ?
                 WHERE session_id = ? AND client_key = ?;
                """,
                (nickname, req.status.value, seat_note, now_iso, session_id, clean_key),
            )
        else:
            async with conn.execute(
                "SELECT COUNT(*) AS cnt FROM session_checkins WHERE session_id = ?;",
                (session_id,),
            ) as cursor:
                cnt_row = await cursor.fetchone()
            current_count = int(cnt_row["cnt"]) if cnt_row is not None else 0
            if current_count >= MAX_PARTICIPANTS:
                raise GatewayError(
                    code=ErrorCode.PARTICIPANT_LIMIT_REACHED.value,
                    message="签到人数已达 8 人上限",
                    http_status=409,
                    retryable=False,
                )
            await conn.execute(
                """
                INSERT INTO session_checkins (
                    session_id, client_key, nickname, status, seat_note, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?);
                """,
                (session_id, clean_key, nickname, req.status.value, seat_note, now_iso),
            )

        checkins = await _load_checkins_in_tx(conn, session_id)

    return CheckinBoardResponse(checkins=checkins)
