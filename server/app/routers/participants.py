"""Organizer participant CRUD and WeChat text parsing endpoints."""

from __future__ import annotations

import json
from typing import Any
from uuid import uuid4

from fastapi import APIRouter, Depends, Path, Request

from app.db.database import Database
from app.gateways import GatewayError
from app.gateways.deepseek import DeepSeekGateway
from app.schemas.foundation import ErrorCode, ErrorResponse
from app.schemas.party import (
    BatchParticipantsRequest,
    BatchParticipantsResponse,
    ParseChatRequest,
    ParseChatResponse,
    ParticipantDeleteResponse,
    ParticipantMutationResponse,
    ParticipantPatchRequest,
    ParticipantUpsertRequest,
    SessionStatus,
)
from app.services.lifecycle import (
    AUTO_COMPLETE_HOURS,
    MAX_PARTICIPANTS,
    parse_iso_datetime,
    parse_wechat_text,
    require_organizer_session,
    row_to_participant_item,
    to_iso_utc,
    utc_now,
)

from datetime import timedelta

router = APIRouter(prefix="/api/v1/sessions/{session_id}", tags=["Participants"])

_ERROR_RESPONSES: dict[int | str, dict[str, Any]] = {
    401: {"model": ErrorResponse},
    404: {"model": ErrorResponse},
    409: {"model": ErrorResponse},
    422: {"model": ErrorResponse},
}


async def _fetch_unlocked_session_in_tx(conn: Any, session_id: str) -> dict[str, Any]:
    """Re-read session inside BEGIN IMMEDIATE, apply 12h lazy complete, and enforce writable state."""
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
    status = str(session["status"])
    now = utc_now()
    if status == SessionStatus.CONFIRMED.value:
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
            status = SessionStatus.COMPLETED.value

    if status in (SessionStatus.CONFIRMED.value, SessionStatus.COMPLETED.value):
        raise GatewayError(
            code=ErrorCode.SESSION_LOCKED.value,
            message="聚会已定案或已结束，不能再修改成员期望",
            http_status=409,
            retryable=False,
        )
    return session


async def _bump_planning_version(conn: Any, session_id: str, now_iso: str) -> int:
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
        "SELECT planning_version FROM party_sessions WHERE session_id = ? LIMIT 1;",
        (session_id,),
    ) as cursor:
        row = await cursor.fetchone()
    return int(row["planning_version"]) if row is not None else 0


async def _count_participants(conn: Any, session_id: str) -> int:
    async with conn.execute(
        "SELECT COUNT(*) AS cnt FROM participant_expectations WHERE session_id = ?;",
        (session_id,),
    ) as cursor:
        row = await cursor.fetchone()
    return int(row["cnt"]) if row is not None else 0


def _dedupe_enum_values(items: list[Any]) -> list[str]:
    seen: set[str] = set()
    out: list[str] = []
    for item in items:
        val = item.value if hasattr(item, "value") else str(item)
        if val not in seen:
            seen.add(val)
            out.append(val)
    return out


async def _insert_participant_row(
    conn: Any,
    session_id: str,
    item: ParticipantUpsertRequest,
    now_iso: str,
) -> dict[str, Any]:
    participant_id = f"p_{uuid4().hex}"
    hard_avoid_json = json.dumps(_dedupe_enum_values(item.hard_avoid_tags), ensure_ascii=False)
    prefer_json = json.dumps(_dedupe_enum_values(item.prefer_categories), ensure_ascii=False)
    await conn.execute(
        """
        INSERT INTO participant_expectations (
            id, session_id, nickname, origin_name,
            origin_gcj02_lat, origin_gcj02_lng,
            travel_mode, budget_max,
            hard_avoid_tags_json, prefer_categories_json,
            is_active, source, idempotency_key,
            created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, ?, ?);
        """,
        (
            participant_id,
            session_id,
            item.nickname.strip(),
            item.origin_name.strip(),
            float(item.origin_gcj02_lat),
            float(item.origin_gcj02_lng),
            item.travel_mode.value,
            int(item.budget_max),
            hard_avoid_json,
            prefer_json,
            1 if item.is_active else 0,
            item.source.value,
            now_iso,
            now_iso,
        ),
    )
    async with conn.execute(
        "SELECT * FROM participant_expectations WHERE id = ? LIMIT 1;",
        (participant_id,),
    ) as cursor:
        row = await cursor.fetchone()
    assert row is not None
    return dict(row)


@router.post(
    "/participants",
    operation_id="addParticipant",
    status_code=201,
    response_model=ParticipantMutationResponse,
    responses=_ERROR_RESPONSES,
)
async def add_participant(
    req: ParticipantUpsertRequest,
    request: Request,
    session_id: str = Path(..., min_length=8, max_length=64),
    _session: dict[str, Any] = Depends(require_organizer_session),
) -> ParticipantMutationResponse:
    """Add a single participant expectation inside a BEGIN IMMEDIATE transaction."""
    db: Database = request.app.state.db
    now_iso = to_iso_utc(utc_now())

    async with db.immediate_transaction() as conn:
        await _fetch_unlocked_session_in_tx(conn, session_id)
        existing_count = await _count_participants(conn, session_id)
        if existing_count >= MAX_PARTICIPANTS:
            raise GatewayError(
                code=ErrorCode.PARTICIPANT_LIMIT_REACHED.value,
                message="聚会最多支持 8 位成员",
                http_status=409,
                retryable=False,
            )
        inserted = await _insert_participant_row(conn, session_id, req, now_iso)
        planning_version = await _bump_planning_version(conn, session_id, now_iso)
        new_count = existing_count + 1

    return ParticipantMutationResponse(
        participant=row_to_participant_item(inserted),
        planning_version=planning_version,
        participant_count=new_count,
    )


@router.post(
    "/participants/batch",
    operation_id="batchAddParticipants",
    status_code=201,
    response_model=BatchParticipantsResponse,
    responses=_ERROR_RESPONSES,
)
async def batch_add_participants(
    req: BatchParticipantsRequest,
    request: Request,
    session_id: str = Path(..., min_length=8, max_length=64),
    _session: dict[str, Any] = Depends(require_organizer_session),
) -> BatchParticipantsResponse:
    """Atomically batch-insert (or replace) 1..8 participant expectations."""
    db: Database = request.app.state.db
    now_iso = to_iso_utc(utc_now())

    async with db.immediate_transaction() as conn:
        await _fetch_unlocked_session_in_tx(conn, session_id)
        if req.replace_existing:
            if len(req.participants) > MAX_PARTICIPANTS:
                raise GatewayError(
                    code=ErrorCode.PARTICIPANT_LIMIT_REACHED.value,
                    message="聚会最多支持 8 位成员",
                    http_status=409,
                    retryable=False,
                )
            await conn.execute(
                "DELETE FROM participant_expectations WHERE session_id = ?;",
                (session_id,),
            )
        else:
            existing_count = await _count_participants(conn, session_id)
            if existing_count + len(req.participants) > MAX_PARTICIPANTS:
                raise GatewayError(
                    code=ErrorCode.PARTICIPANT_LIMIT_REACHED.value,
                    message="超出 8 人小局人数上限，请精简后再添加",
                    http_status=409,
                    retryable=False,
                )

        inserted_rows = [
            await _insert_participant_row(conn, session_id, item, now_iso)
            for item in req.participants
        ]
        planning_version = await _bump_planning_version(conn, session_id, now_iso)
        total_count = await _count_participants(conn, session_id)

    return BatchParticipantsResponse(
        participants=[row_to_participant_item(r) for r in inserted_rows],
        planning_version=planning_version,
        participant_count=total_count,
    )


@router.patch(
    "/participants/{participant_id}",
    operation_id="updateParticipant",
    response_model=ParticipantMutationResponse,
    responses=_ERROR_RESPONSES,
)
async def update_participant(
    req: ParticipantPatchRequest,
    request: Request,
    session_id: str = Path(..., min_length=8, max_length=64),
    participant_id: str = Path(..., min_length=8, max_length=64),
    _session: dict[str, Any] = Depends(require_organizer_session),
) -> ParticipantMutationResponse:
    """Partially update a participant expectation (including is_active toggle)."""
    db: Database = request.app.state.db
    now_iso = to_iso_utc(utc_now())

    async with db.immediate_transaction() as conn:
        await _fetch_unlocked_session_in_tx(conn, session_id)
        async with conn.execute(
            """
            SELECT *
              FROM participant_expectations
             WHERE id = ? AND session_id = ?
             LIMIT 1;
            """,
            (participant_id, session_id),
        ) as cursor:
            existing = await cursor.fetchone()
        if existing is None:
            raise GatewayError(
                code=ErrorCode.PARTICIPANT_NOT_FOUND.value,
                message="未找到该成员记录",
                http_status=404,
                retryable=False,
            )

        updates: list[str] = []
        params: list[Any] = []
        if req.nickname is not None:
            updates.append("nickname = ?")
            params.append(req.nickname.strip())
        if req.origin_name is not None:
            updates.append("origin_name = ?")
            params.append(req.origin_name.strip())
        if req.origin_gcj02_lat is not None:
            updates.append("origin_gcj02_lat = ?")
            params.append(float(req.origin_gcj02_lat))
        if req.origin_gcj02_lng is not None:
            updates.append("origin_gcj02_lng = ?")
            params.append(float(req.origin_gcj02_lng))
        if req.travel_mode is not None:
            updates.append("travel_mode = ?")
            params.append(req.travel_mode.value)
        if req.budget_max is not None:
            updates.append("budget_max = ?")
            params.append(int(req.budget_max))
        if req.hard_avoid_tags is not None:
            updates.append("hard_avoid_tags_json = ?")
            params.append(json.dumps(_dedupe_enum_values(req.hard_avoid_tags), ensure_ascii=False))
        if req.prefer_categories is not None:
            updates.append("prefer_categories_json = ?")
            params.append(json.dumps(_dedupe_enum_values(req.prefer_categories), ensure_ascii=False))
        if req.is_active is not None:
            updates.append("is_active = ?")
            params.append(1 if req.is_active else 0)

        if updates:
            updates.append("updated_at = ?")
            params.append(now_iso)
            params.extend([participant_id, session_id])
            await conn.execute(
                f"UPDATE participant_expectations SET {', '.join(updates)} WHERE id = ? AND session_id = ?;",
                tuple(params),
            )
            planning_version = await _bump_planning_version(conn, session_id, now_iso)
        else:
            async with conn.execute(
                "SELECT planning_version FROM party_sessions WHERE session_id = ? LIMIT 1;",
                (session_id,),
            ) as cursor:
                vrow = await cursor.fetchone()
            planning_version = int(vrow["planning_version"]) if vrow is not None else 0

        async with conn.execute(
            "SELECT * FROM participant_expectations WHERE id = ? AND session_id = ? LIMIT 1;",
            (participant_id, session_id),
        ) as cursor:
            updated_row = await cursor.fetchone()
        assert updated_row is not None
        total_count = await _count_participants(conn, session_id)

    return ParticipantMutationResponse(
        participant=row_to_participant_item(dict(updated_row)),
        planning_version=planning_version,
        participant_count=total_count,
    )


@router.delete(
    "/participants/{participant_id}",
    operation_id="deleteParticipant",
    response_model=ParticipantDeleteResponse,
    responses=_ERROR_RESPONSES,
)
async def delete_participant(
    request: Request,
    session_id: str = Path(..., min_length=8, max_length=64),
    participant_id: str = Path(..., min_length=8, max_length=64),
    _session: dict[str, Any] = Depends(require_organizer_session),
) -> ParticipantDeleteResponse:
    """Delete a participant expectation and increment planning_version."""
    db: Database = request.app.state.db
    now_iso = to_iso_utc(utc_now())

    async with db.immediate_transaction() as conn:
        await _fetch_unlocked_session_in_tx(conn, session_id)
        cursor = await conn.execute(
            "DELETE FROM participant_expectations WHERE id = ? AND session_id = ?;",
            (participant_id, session_id),
        )
        if not cursor.rowcount:
            raise GatewayError(
                code=ErrorCode.PARTICIPANT_NOT_FOUND.value,
                message="未找到该成员记录",
                http_status=404,
                retryable=False,
            )
        planning_version = await _bump_planning_version(conn, session_id, now_iso)
        total_count = await _count_participants(conn, session_id)

    return ParticipantDeleteResponse(
        deleted_id=participant_id,
        planning_version=planning_version,
        participant_count=total_count,
    )


@router.post(
    "/parse-chat",
    operation_id="parseWeChatText",
    response_model=ParseChatResponse,
    responses=_ERROR_RESPONSES,
)
async def parse_chat(
    req: ParseChatRequest,
    request: Request,
    session_id: str = Path(..., min_length=8, max_length=64),
    session: dict[str, Any] = Depends(require_organizer_session),
) -> ParseChatResponse:
    """Parse pasted WeChat chat text into participant drafts without writing to DB."""
    if str(session["status"]) in (SessionStatus.CONFIRMED.value, SessionStatus.COMPLETED.value):
        raise GatewayError(
            code=ErrorCode.SESSION_LOCKED.value,
            message="聚会已定案或已结束，不能再解析录入成员",
            http_status=409,
            retryable=False,
        )
    deepseek_gateway: DeepSeekGateway = request.app.state.deepseek_gateway
    return await parse_wechat_text(
        deepseek_gateway,
        city=str(session["city"]),
        raw_text=req.raw_text,
    )
