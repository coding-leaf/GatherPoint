"""Tab 3 Multimodal AI Assistant endpoints (zero-disk ephemeral images + LangGraph SSE).

Aligned verbatim with docs/api-contract.yaml (OpenAPI 3.1.0, v2.3.0):
- POST   /api/v1/ai/parse-chat-image      (parseWeChatScreenshot)
- POST   /api/v1/ai/chat/stream           (streamAssistantChat)
- GET    /api/v1/ai/threads/{thread_id}   (getAssistantThread)
- DELETE /api/v1/ai/threads/{thread_id}   (deleteAssistantThread)
- POST   /api/v1/ai/menu/analyze          (analyzeMenuPhoto)
- POST   /api/v1/ai/footprint/recap       (generateFootprintRecap)
"""

from __future__ import annotations

import asyncio
import json
import re
from collections.abc import AsyncIterator
from typing import Any

from fastapi import APIRouter, Path, Request
from fastapi.responses import StreamingResponse
from pydantic import TypeAdapter
from starlette.background import BackgroundTask

from app.agent.ephemeral_media import DEFAULT_MAX_IMAGE_BYTES, parse_ephemeral_multipart
from app.agent.graph import AssistantService
from app.db.database import Database
from app.gateways import GatewayError
from app.gateways.deepseek import DeepSeekGateway
from app.schemas.foundation import DegradationCode, ErrorCode, ErrorResponse
from app.schemas.party import HardAvoidTag
from app.schemas.travel_ai import (
    AiStreamEvent,
    AssistantThreadDeleteResponse,
    AssistantThreadResponse,
    FootprintRecapRequest,
    FootprintRecapResponse,
    MenuAnalyzeMode,
    MenuAnalyzeResponse,
    ParseChatImageResponse,
    RecapStyle,
)
from app.services.lifecycle import (
    hash_token,
    load_participant_rows,
    maybe_lazy_complete_session,
    verify_token_hash,
)

router = APIRouter(prefix="/api/v1/ai", tags=["Assistant"])

_UUID_V4_RE = re.compile(
    r"^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$",
    re.IGNORECASE,
)
_VALID_HARD_AVOIDS = frozenset(tag.value for tag in HardAvoidTag)
_SEMAPHORE_ACQUIRE_TIMEOUT_SECONDS = 5.0


async def _acquire_semaphore_or_429(semaphore: asyncio.Semaphore) -> None:
    try:
        await asyncio.wait_for(semaphore.acquire(), timeout=_SEMAPHORE_ACQUIRE_TIMEOUT_SECONDS)
    except asyncio.TimeoutError as exc:
        raise GatewayError(
            code=ErrorCode.RATE_LIMITED.value,
            message="当前 AI 助手请求较忙，请稍后再试",
            http_status=429,
            retryable=True,
        ) from exc


# =========================================================================
# Auth & Form Validation Helpers
# =========================================================================


def _require_device_id(request: Request) -> str:
    raw = request.headers.get("X-Device-Id", "").strip()
    if not raw or not _UUID_V4_RE.fullmatch(raw):
        raise GatewayError(
            code=ErrorCode.DEVICE_ID_REQUIRED.value,
            message="缺少或无效的 X-Device-Id（须为 UUIDv4）",
            http_status=401,
            retryable=False,
        )
    return raw.lower()


async def _verify_organizer_for_session(
    request: Request,
    session_id: str,
) -> dict[str, Any]:
    db: Database = request.app.state.db
    async with db.connection() as conn:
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
    session_dict = dict(row)
    token = request.headers.get("X-Organizer-Token", "").strip()
    if not token or not verify_token_hash(token, str(session_dict["organizer_token_hash"])):
        raise GatewayError(
            code=ErrorCode.UNAUTHORIZED_ORGANIZER.value,
            message="缺少或无效的团长凭证",
            http_status=401,
            retryable=False,
        )
    return await maybe_lazy_complete_session(db, session_dict)


async def _require_device_or_organizer(request: Request) -> dict[str, str]:
    device_id = request.headers.get("X-Device-Id", "").strip()
    organizer_token = request.headers.get("X-Organizer-Token", "").strip()

    if not device_id and not organizer_token:
        raise GatewayError(
            code=ErrorCode.DEVICE_ID_REQUIRED.value,
            message="缺少认证请求头（X-Device-Id 或 X-Organizer-Token）",
            http_status=401,
            retryable=False,
        )

    if organizer_token:
        db: Database = request.app.state.db
        session = await db.find_session_by_organizer_token_hash(hash_token(organizer_token))
        if session is not None:
            return {"auth_type": "organizer", "session_id": str(session["session_id"])}
        if not device_id:
            raise GatewayError(
                code=ErrorCode.UNAUTHORIZED_ORGANIZER.value,
                message="无效的团长凭证",
                http_status=401,
                retryable=False,
            )

    if device_id and _UUID_V4_RE.fullmatch(device_id):
        return {"auth_type": "device_id", "device_id": device_id.lower()}

    raise GatewayError(
        code=ErrorCode.DEVICE_ID_REQUIRED.value,
        message="X-Device-Id 须为合法 UUIDv4",
        http_status=401,
        retryable=False,
    )


def _opt_str(fields: dict[str, str], key: str, *, min_len: int = 1, max_len: int = 2000) -> str | None:
    raw = fields.get(key)
    if raw is None:
        return None
    cleaned = raw.strip()
    if not cleaned:
        return None
    if len(cleaned) < min_len or len(cleaned) > max_len:
        raise GatewayError(
            code=ErrorCode.VALIDATION_ERROR.value,
            message=f"字段 {key} 长度须在 {min_len}–{max_len} 之间",
            http_status=422,
            retryable=False,
        )
    return cleaned


def _opt_float(
    fields: dict[str, str],
    key: str,
    *,
    minimum: float,
    maximum: float,
) -> float | None:
    raw = fields.get(key)
    if raw is None or not raw.strip():
        return None
    try:
        val = float(raw.strip())
    except ValueError as exc:
        raise GatewayError(
            code=ErrorCode.VALIDATION_ERROR.value,
            message=f"字段 {key} 须为有效数字",
            http_status=422,
            retryable=False,
        ) from exc
    if not (minimum <= val <= maximum):
        raise GatewayError(
            code=ErrorCode.VALIDATION_ERROR.value,
            message=f"字段 {key} 须在 {minimum}–{maximum} 范围内",
            http_status=422,
            retryable=False,
        )
    return val


def _opt_int(
    fields: dict[str, str],
    key: str,
    *,
    minimum: int,
    maximum: int,
) -> int | None:
    raw = fields.get(key)
    if raw is None or not raw.strip():
        return None
    try:
        val = int(raw.strip())
    except ValueError as exc:
        raise GatewayError(
            code=ErrorCode.VALIDATION_ERROR.value,
            message=f"字段 {key} 须为有效整数",
            http_status=422,
            retryable=False,
        ) from exc
    if not (minimum <= val <= maximum):
        raise GatewayError(
            code=ErrorCode.VALIDATION_ERROR.value,
            message=f"字段 {key} 须在 {minimum}–{maximum} 范围内",
            http_status=422,
            retryable=False,
        )
    return val


def _parse_hard_avoid_tags_json(raw: str | None) -> list[HardAvoidTag]:
    if raw is None or not raw.strip():
        return []
    try:
        parsed = json.loads(raw.strip())
    except ValueError as exc:
        raise GatewayError(
            code=ErrorCode.VALIDATION_ERROR.value,
            message="hard_avoid_tags_json 须为合法 JSON 数组",
            http_status=422,
            retryable=False,
        ) from exc
    if not isinstance(parsed, list):
        raise GatewayError(
            code=ErrorCode.VALIDATION_ERROR.value,
            message="hard_avoid_tags_json 须为字符串数组",
            http_status=422,
            retryable=False,
        )
    tags: list[HardAvoidTag] = []
    for item in parsed:
        val = str(item).strip().upper()
        if val not in _VALID_HARD_AVOIDS:
            raise GatewayError(
                code=ErrorCode.VALIDATION_ERROR.value,
                message=f"未知忌口标签：{val}",
                http_status=422,
                retryable=False,
            )
        tag = HardAvoidTag(val)
        if tag not in tags:
            tags.append(tag)
    return tags


# =========================================================================
# Inline OpenAPI 3.1.0 Multipart / SSE Specs (Zero Dangling $ref)
# =========================================================================

_PARSE_CHAT_IMAGE_OPENAPI_EXTRA: dict[str, Any] = {
    "security": [{"DeviceIdHeaderAuth": []}, {"OrganizerTokenAuth": []}],
    "requestBody": {
        "required": True,
        "content": {
            "multipart/form-data": {
                "schema": {
                    "type": "object",
                    "required": ["image"],
                    "properties": {
                        "image": {
                            "type": "string",
                            "contentMediaType": "image/*",
                            "description": "微信群聊截图（≤ 4 MB，JPEG/PNG/WebP 魔数校验，纯内存阅后即焚不落盘）",
                        },
                        "city": {
                            "type": "string",
                            "minLength": 2,
                            "maxLength": 32,
                            "description": "可选：目标城市",
                        },
                        "session_id": {
                            "type": "string",
                            "minLength": 8,
                            "maxLength": 64,
                            "description": "可选：既有聚会 ID 上下文（传递时须同时携带有效 X-Organizer-Token）",
                        },
                    },
                }
            }
        },
    },
}

_CHAT_STREAM_OPENAPI_EXTRA: dict[str, Any] = {
    "security": [
        {"DeviceIdHeaderAuth": []},
        {"DeviceIdHeaderAuth": [], "OrganizerTokenAuth": []},
    ],
    "requestBody": {
        "required": True,
        "content": {
            "multipart/form-data": {
                "schema": {
                    "type": "object",
                    "required": ["message"],
                    "properties": {
                        "message": {
                            "type": "string",
                            "minLength": 1,
                            "maxLength": 2000,
                            "description": "用户本轮提问文本",
                        },
                        "thread_id": {
                            "type": "string",
                            "minLength": 8,
                            "maxLength": 64,
                            "description": "可选：续接既有 7 天记忆线程",
                        },
                        "city": {
                            "type": "string",
                            "minLength": 2,
                            "maxLength": 32,
                            "description": "可选：当前锁选城市",
                        },
                        "current_gcj02_lat": {
                            "type": "number",
                            "format": "double",
                            "minimum": -90,
                            "maximum": 90,
                            "description": "可选：当前 GCJ-02 纬度（须与 current_gcj02_lng 成对传入）",
                        },
                        "current_gcj02_lng": {
                            "type": "number",
                            "format": "double",
                            "minimum": -180,
                            "maximum": 180,
                            "description": "可选：当前 GCJ-02 经度（须与 current_gcj02_lat 成对传入）",
                        },
                        "session_id": {
                            "type": "string",
                            "minLength": 8,
                            "maxLength": 64,
                            "description": "可选：显式关联聚会局上下文（只读查询，须同时携带 X-Organizer-Token）",
                        },
                        "image": {
                            "type": "string",
                            "contentMediaType": "image/*",
                            "description": "可选：本地生活图片（≤ 4 MB，JPEG/PNG/WebP 魔数校验，纯内存阅后即焚不落盘）",
                        },
                    },
                }
            }
        },
    },
}

_MENU_ANALYZE_OPENAPI_EXTRA: dict[str, Any] = {
    "security": [
        {"DeviceIdHeaderAuth": []},
        {"OrganizerTokenAuth": [], "DeviceIdHeaderAuth": []},
    ],
    "requestBody": {
        "required": True,
        "content": {
            "multipart/form-data": {
                "schema": {
                    "type": "object",
                    "required": ["image", "mode"],
                    "properties": {
                        "image": {
                            "type": "string",
                            "contentMediaType": "image/*",
                            "description": "实体菜单照片（≤ 4 MB，JPEG/PNG/WebP 魔数校验，纯内存阅后即焚不落盘）",
                        },
                        "mode": {
                            "type": "string",
                            "enum": ["SESSION", "SOLO"],
                        },
                        "session_id": {
                            "type": "string",
                            "minLength": 8,
                            "maxLength": 64,
                            "description": "mode=SESSION 时必填，且须携带 X-Organizer-Token",
                        },
                        "hard_avoid_tags_json": {
                            "type": "string",
                            "description": "可选：mode=SOLO 时的 HardAvoidTag JSON 数组字符串",
                        },
                        "guest_count": {
                            "type": "integer",
                            "minimum": 1,
                            "maximum": 8,
                            "description": "可选：用餐人数",
                        },
                    },
                }
            }
        },
    },
}


# =========================================================================
# Endpoints
# =========================================================================


@router.post(
    "/parse-chat-image",
    operation_id="parseWeChatScreenshot",
    response_model=ParseChatImageResponse,
    openapi_extra=_PARSE_CHAT_IMAGE_OPENAPI_EXTRA,
    responses={
        401: {"model": ErrorResponse},
        413: {"model": ErrorResponse},
        415: {"model": ErrorResponse},
        422: {"model": ErrorResponse},
        429: {"model": ErrorResponse},
        503: {"model": ErrorResponse},
    },
)
async def parse_wechat_screenshot(request: Request) -> ParseChatImageResponse:
    """Parse a WeChat group-chat screenshot strictly in memory (never creates an empty session)."""
    await _require_device_or_organizer(request)
    assistant: AssistantService = request.app.state.assistant_service

    await _acquire_semaphore_or_429(assistant.image_semaphore)
    multipart = None
    try:
        multipart = await parse_ephemeral_multipart(
            request,
            require_image=True,
            max_image_bytes=DEFAULT_MAX_IMAGE_BYTES,
        )
        city = _opt_str(multipart.fields, "city", min_len=2, max_len=32)
        session_id = _opt_str(multipart.fields, "session_id", min_len=8, max_len=64)
        if session_id is not None:
            session_row = await _verify_organizer_for_session(request, session_id)
            if city is None:
                city = str(session_row["city"])

        assert multipart.image_bytes is not None and multipart.image_mime is not None
        return await assistant.parse_chat_image(
            image_bytes=multipart.image_bytes,
            mime_type=multipart.image_mime,
            city=city,
        )
    finally:
        if multipart is not None:
            multipart.clear()
        assistant.image_semaphore.release()


_AI_STREAM_EVENT_SCHEMA: dict[str, Any] = TypeAdapter(AiStreamEvent).json_schema()


@router.post(
    "/chat/stream",
    operation_id="streamAssistantChat",
    response_class=StreamingResponse,
    openapi_extra=_CHAT_STREAM_OPENAPI_EXTRA,
    responses={
        200: {
            "description": "SSE 事件流（Content-Type: text/event-stream），每帧 event 与 data JSON 匹配 AiStreamEvent",
            "headers": {
                "Cache-Control": {
                    "description": "禁用代理与客户端缓存",
                    "schema": {"type": "string", "const": "no-cache"},
                },
                "X-Accel-Buffering": {
                    "description": "禁用 Nginx 缓冲以保证实时流式推送",
                    "schema": {"type": "string", "const": "no"},
                },
            },
            "content": {
                "text/event-stream": {
                    "schema": _AI_STREAM_EVENT_SCHEMA,
                }
            },
        },
        401: {"model": ErrorResponse},
        413: {"model": ErrorResponse},
        415: {"model": ErrorResponse},
        422: {"model": ErrorResponse},
        429: {"model": ErrorResponse},
        503: {"model": ErrorResponse},
    },
)
async def stream_assistant_chat(request: Request) -> StreamingResponse:
    """Multimodal Tab 3 assistant SSE stream backed by LangGraph + isolated 7-day Checkpoint DB."""
    device_id = _require_device_id(request)
    assistant: AssistantService = request.app.state.assistant_service

    raw_content_length = request.headers.get("content-length")
    may_have_image = True
    if raw_content_length is not None:
        try:
            may_have_image = int(raw_content_length.strip()) > 64 * 1024
        except ValueError:
            may_have_image = True

    img_permit_held = [False]
    chat_permit_held = [False]
    multipart = None

    def _release_img_permit() -> None:
        if img_permit_held[0]:
            img_permit_held[0] = False
            assistant.image_semaphore.release()

    def _release_chat_permit() -> None:
        if chat_permit_held[0]:
            chat_permit_held[0] = False
            assistant._chat_semaphore.release()

    def _cleanup_resources() -> None:
        if multipart is not None:
            multipart.clear()
        _release_img_permit()
        _release_chat_permit()

    try:
        if may_have_image:
            await _acquire_semaphore_or_429(assistant.image_semaphore)
            img_permit_held[0] = True

        multipart = await parse_ephemeral_multipart(
            request,
            require_image=False,
            max_image_bytes=DEFAULT_MAX_IMAGE_BYTES,
        )
        has_image = bool(
            multipart.image_bytes is not None
            and len(multipart.image_bytes) > 0
            and multipart.image_mime
        )
        # Immediately release image semaphore for text-only requests so they never block vision slots.
        if img_permit_held[0] and not has_image:
            _release_img_permit()
        elif has_image and not img_permit_held[0]:
            await _acquire_semaphore_or_429(assistant.image_semaphore)
            img_permit_held[0] = True

        message = _opt_str(multipart.fields, "message", min_len=1, max_len=2000)
        if message is None:
            raise GatewayError(
                code=ErrorCode.VALIDATION_ERROR.value,
                message="message 字段不能为空",
                http_status=422,
                retryable=False,
            )
        thread_id = _opt_str(multipart.fields, "thread_id", min_len=8, max_len=64)
        city = _opt_str(multipart.fields, "city", min_len=2, max_len=32)
        session_id = _opt_str(multipart.fields, "session_id", min_len=8, max_len=64)
        lat = _opt_float(multipart.fields, "current_gcj02_lat", minimum=-90.0, maximum=90.0)
        lng = _opt_float(multipart.fields, "current_gcj02_lng", minimum=-180.0, maximum=180.0)
        if (lat is None) != (lng is None):
            raise GatewayError(
                code=ErrorCode.VALIDATION_ERROR.value,
                message="current_gcj02_lat 与 current_gcj02_lng 须成对传入",
                http_status=422,
                retryable=False,
            )
        if session_id is not None:
            session_row = await _verify_organizer_for_session(request, session_id)
            if city is None:
                city = str(session_row["city"])
        if thread_id is not None:
            await assistant.verify_thread_owner(thread_id, device_id)

        await _acquire_semaphore_or_429(assistant._chat_semaphore)
        chat_permit_held[0] = True
    except BaseException:
        _cleanup_resources()
        raise

    preacquired_img = img_permit_held[0]
    preacquired_chat = chat_permit_held[0]
    assert multipart is not None

    async def _event_generator() -> AsyncIterator[str]:
        try:
            async for frame in assistant.stream_chat(
                device_id=device_id,
                message=message,
                thread_id=thread_id,
                city=city,
                lat=lat,
                lng=lng,
                session_id=session_id,
                image_bytes=multipart.image_bytes,
                image_mime=multipart.image_mime,
                preacquired_image_semaphore=preacquired_img,
                preacquired_chat_semaphore=preacquired_chat,
                image_permit_held=img_permit_held,
                chat_permit_held=chat_permit_held,
            ):
                yield frame
        finally:
            _cleanup_resources()

    return StreamingResponse(
        _event_generator(),
        media_type="text/event-stream",
        headers={
            "Cache-Control": "no-cache",
            "X-Accel-Buffering": "no",
        },
        background=BackgroundTask(_cleanup_resources),
    )


@router.get(
    "/threads/{thread_id}",
    operation_id="getAssistantThread",
    response_model=AssistantThreadResponse,
    openapi_extra={"security": [{"DeviceIdHeaderAuth": []}]},
    responses={
        401: {"model": ErrorResponse},
        404: {"model": ErrorResponse},
    },
)
async def get_assistant_thread(
    request: Request,
    thread_id: str = Path(..., min_length=8, max_length=64),
) -> AssistantThreadResponse:
    """Read back a device-isolated 7-day AI conversation thread (capped to latest 60 messages)."""
    device_id = _require_device_id(request)
    assistant: AssistantService = request.app.state.assistant_service
    thread = await assistant.get_thread(thread_id, device_id)
    if len(thread.messages) > 60:
        return thread.model_copy(update={"messages": thread.messages[-60:]})
    return thread


@router.delete(
    "/threads/{thread_id}",
    operation_id="deleteAssistantThread",
    response_model=AssistantThreadDeleteResponse,
    openapi_extra={"security": [{"DeviceIdHeaderAuth": []}]},
    responses={
        401: {"model": ErrorResponse},
        404: {"model": ErrorResponse},
    },
)
async def delete_assistant_thread(
    request: Request,
    thread_id: str = Path(..., min_length=8, max_length=64),
) -> AssistantThreadDeleteResponse:
    """Delete a device-isolated AI conversation thread and its LangGraph checkpoints."""
    device_id = _require_device_id(request)
    assistant: AssistantService = request.app.state.assistant_service
    return await assistant.delete_thread(thread_id, device_id)


@router.post(
    "/menu/analyze",
    operation_id="analyzeMenuPhoto",
    response_model=MenuAnalyzeResponse,
    openapi_extra=_MENU_ANALYZE_OPENAPI_EXTRA,
    responses={
        401: {"model": ErrorResponse},
        404: {"model": ErrorResponse},
        413: {"model": ErrorResponse},
        415: {"model": ErrorResponse},
        422: {"model": ErrorResponse},
        429: {"model": ErrorResponse},
        503: {"model": ErrorResponse},
    },
)
async def analyze_menu_photo(request: Request) -> MenuAnalyzeResponse:
    """Analyze a menu photo into AVOID / ADJUST / SAFE buckets + WaiterCardSummary."""
    device_id = _require_device_id(request)
    _ = device_id
    assistant: AssistantService = request.app.state.assistant_service
    db: Database = request.app.state.db

    await _acquire_semaphore_or_429(assistant.image_semaphore)
    multipart = None
    try:
        multipart = await parse_ephemeral_multipart(
            request,
            require_image=True,
            max_image_bytes=DEFAULT_MAX_IMAGE_BYTES,
        )
        raw_mode = _opt_str(multipart.fields, "mode", min_len=4, max_len=16)
        if raw_mode is None or raw_mode.upper() not in (
            MenuAnalyzeMode.SESSION.value,
            MenuAnalyzeMode.SOLO.value,
        ):
            raise GatewayError(
                code=ErrorCode.VALIDATION_ERROR.value,
                message="mode 字段须为 SESSION 或 SOLO",
                http_status=422,
                retryable=False,
            )
        mode = MenuAnalyzeMode(raw_mode.upper())
        session_id = _opt_str(multipart.fields, "session_id", min_len=8, max_len=64)
        guest_count_override = _opt_int(multipart.fields, "guest_count", minimum=1, maximum=8)
        solo_tags = _parse_hard_avoid_tags_json(multipart.fields.get("hard_avoid_tags_json"))

        if mode == MenuAnalyzeMode.SESSION:
            if session_id is None:
                raise GatewayError(
                    code=ErrorCode.VALIDATION_ERROR.value,
                    message="mode=SESSION 时须提供 session_id",
                    http_status=422,
                    retryable=False,
                )
            await _verify_organizer_for_session(request, session_id)
            participants = await load_participant_rows(db, session_id)
            active = [p for p in participants if bool(p.get("is_active", 1))]
            merged_tags: list[HardAvoidTag] = []
            for p in active:
                raw_json = p.get("hard_avoid_tags_json")
                if not raw_json:
                    continue
                try:
                    parsed_tags = json.loads(str(raw_json))
                except ValueError:
                    continue
                if isinstance(parsed_tags, list):
                    for t in parsed_tags:
                        val = str(t).strip().upper()
                        if val in _VALID_HARD_AVOIDS:
                            tag = HardAvoidTag(val)
                            if tag not in merged_tags:
                                merged_tags.append(tag)
            hard_avoid_tags = merged_tags
            guest_count = guest_count_override or max(1, min(len(active) or 1, 8))
        else:
            session_id = None
            hard_avoid_tags = solo_tags
            guest_count = guest_count_override or 1

        assert multipart.image_bytes is not None and multipart.image_mime is not None
        return await assistant.analyze_menu(
            image_bytes=multipart.image_bytes,
            mime_type=multipart.image_mime,
            mode=mode,
            session_id=session_id,
            hard_avoid_tags=hard_avoid_tags,
            guest_count=guest_count,
        )
    finally:
        if multipart is not None:
            multipart.clear()
        assistant.image_semaphore.release()


def _build_fallback_footprint_recap(req: FootprintRecapRequest) -> str:
    clean_names = [n.strip() for n in req.participant_names if n and n.strip()]
    people_phrase = (
        f"和{'、'.join(clean_names[:4])}{'等' if len(clean_names) > 4 else ''}{len(clean_names)}位搭子"
        if clean_names
        else "和几位好友"
    )
    venue = req.dining_name.strip()
    after_suffix = f"，饭后又顺路去了{req.after_name.strip()}" if req.after_name and req.after_name.strip() else ""
    cost_part = (
        f"，人均约 ¥{int(round(req.actual_cost_per_person))}"
        if req.actual_cost_per_person is not None and req.actual_cost_per_person > 0
        else ""
    )
    rating_map = {
        "RECOMMEND": "一致觉得值得二刷",
        "WORTH_REVISIT": "一致觉得值得二刷",
        "NORMAL": "整体中规中矩",
        "JUST_OK": "整体中规中矩",
        "AVOID": "稍微有点踩雷下次换一家",
    }
    rating_part = rating_map.get((req.rating_level or "").strip().upper(), "吃得非常开心")
    note_part = f"（{req.summary_note.strip()}）" if req.summary_note and req.summary_note.strip() else ""

    if req.style == RecapStyle.MOMENTS:
        return (
            f"「{req.title.strip()}」在{req.city.strip()}{req.hub_name.strip()}圆满收官！"
            f"打卡了{venue}{after_suffix}{cost_part}，{rating_part}。{note_part}"
        ).strip()
    if req.style == RecapStyle.REVIEW:
        return (
            f"【{req.hub_name.strip()}探店记录｜{venue}】"
            f"本次{people_phrase}小聚{cost_part}，{rating_part}。"
            f"{'饭后衔接' + req.after_name.strip() + '很顺路。' if req.after_name and req.after_name.strip() else ''}"
            f"{note_part}"
        ).strip()
    return (
        f"今天这场「{req.title.strip()}」圆满收官啦！感谢{people_phrase}准时赴约，"
        f"在{req.hub_name.strip()}吃了{venue}{after_suffix}{cost_part}，{rating_part}！{note_part}"
        "下次继续约起～"
    )


@router.post(
    "/footprint/recap",
    operation_id="generateFootprintRecap",
    response_model=FootprintRecapResponse,
    responses={
        401: {"model": ErrorResponse},
        422: {"model": ErrorResponse},
        429: {"model": ErrorResponse},
    },
)
async def generate_footprint_recap(
    request: Request,
    body: FootprintRecapRequest,
) -> FootprintRecapResponse:
    """Generate a natural-language party footprint recap from text-only metadata (no photos)."""
    _require_device_id(request)
    deepseek: DeepSeekGateway = request.app.state.deepseek_gateway

    style_desc = {
        RecapStyle.GROUP_CHAT: "发在熟人微信群里的轻松感谢与打趣口吻，温暖自然，80-130字",
        RecapStyle.MOMENTS: "发朋友圈的精简有画面感文案，不堆砌鸡汤和空洞形容词，60-110字",
        RecapStyle.REVIEW: "实用真诚的探店短评口吻，点出商圈、人均与是否适合朋友小聚，80-130字",
    }[body.style]

    system_prompt = (
        "你是「聚点」的本地生活小助手。请严格根据用户提供的真实聚会记录生成一段中文复盘文案，"
        "不得编造未提供的菜品、价格、天气或商家信息，不得包含任何技术或工程词汇。"
        "仅输出 JSON 对象：{\"recap_text\": \"...\"}。"
    )
    user_payload = {
        "style_requirement": style_desc,
        "title": body.title,
        "city": body.city,
        "hub_name": body.hub_name,
        "dining_name": body.dining_name,
        "after_name": body.after_name,
        "participant_names": body.participant_names,
        "actual_cost_per_person": body.actual_cost_per_person,
        "rating_level": body.rating_level,
        "summary_note": body.summary_note,
    }

    parsed = await deepseek.chat_json(
        system_prompt=system_prompt,
        user_prompt=json.dumps(user_payload, ensure_ascii=False),
        timeout=10.0,
        temperature=0.6,
    )
    ai_text = (
        str(parsed.get("recap_text") or "").strip()
        if isinstance(parsed, dict)
        else ""
    )
    if ai_text:
        return FootprintRecapResponse(
            style=body.style,
            recap_text=ai_text,
            used_fallback=False,
            degradations=[],
        )

    return FootprintRecapResponse(
        style=body.style,
        recap_text=_build_fallback_footprint_recap(body),
        used_fallback=True,
        degradations=[DegradationCode.LLM_UNAVAILABLE_FALLBACK_RULES],
    )
