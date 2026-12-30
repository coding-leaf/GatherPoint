"""FastAPI application entrypoint for GatherPoint（聚点）v2.2.0."""

from __future__ import annotations

import asyncio
import hashlib
import logging
import re
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from pathlib import Path
from typing import Any
from uuid import uuid4

import httpx
from fastapi import Depends, FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.openapi.utils import get_openapi
from fastapi.responses import FileResponse, JSONResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field, TypeAdapter
from starlette.exceptions import HTTPException as StarletteHTTPException

from app.agent.graph import AssistantService
from app.config import Settings, get_settings
from app.db.checkpoint import CheckpointStore
from app.db.database import Database
from app.gateways import GatewayError
from app.gateways.amap import AmapGateway
from app.gateways.deepseek import DeepSeekGateway
from app.gateways.qweather import QWeatherGateway
from app.routers import assistant, participants, photos, planning, public, sessions, travel
from app.schemas.foundation import (
    CacheMeta,
    ErrorCode,
    ErrorDetail,
    ErrorResponse,
    GeoCandidate,
    GeoSearchRequest,
    GeoSearchResponse,
    HealthResponse,
    QuotaStatusItem,
)
from app.schemas.travel_ai import AiStreamEvent, AiStreamEventType
from app.services.planner import PlanningService

logger = logging.getLogger("gatherpoint.api")

WEB_DIR = Path(__file__).resolve().parents[2] / "web"

_MAINTENANCE_INTERVAL_SECONDS = 6 * 3600

_REQUEST_ID_RE = re.compile(r"^[A-Za-z0-9._:-]{1,128}$")
_UUID_V4_RE = re.compile(
    r"^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$",
    re.IGNORECASE,
)


class GeoRegeoRequest(BaseModel):
    lat: float = Field(ge=-90.0, le=90.0, allow_inf_nan=False)
    lng: float = Field(ge=-180.0, le=180.0, allow_inf_nan=False)
    city: str | None = None


class ApiError(Exception):
    """Structured domain error serialized via ErrorResponse."""

    def __init__(
        self,
        code: ErrorCode,
        message: str,
        http_status: int,
        retryable: bool = False,
        details: dict[str, Any] | None = None,
    ) -> None:
        super().__init__(message)
        self.code = code
        self.message = message
        self.http_status = http_status
        self.retryable = retryable
        self.details = details


def _get_or_create_request_id(request: Request) -> str:
    existing = getattr(request.state, "request_id", None)
    if existing:
        return existing
    incoming = request.headers.get("X-Request-Id", "").strip()
    req_id = incoming if _REQUEST_ID_RE.fullmatch(incoming) else f"req_{uuid4().hex}"
    request.state.request_id = req_id
    return req_id


def _build_error_response(
    request: Request,
    *,
    code: ErrorCode,
    message: str,
    http_status: int,
    retryable: bool,
    details: dict[str, Any] | None = None,
) -> JSONResponse:
    req_id = _get_or_create_request_id(request)
    payload = ErrorResponse(
        error=ErrorDetail(
            code=code,
            message=message,
            retryable=retryable,
            details=details,
            request_id=req_id,
        )
    )
    return JSONResponse(
        status_code=http_status,
        content=payload.model_dump(mode="json"),
        headers={"X-Request-Id": req_id},
    )


def _coerce_error_code(raw_code: str, http_status: int) -> ErrorCode:
    try:
        return ErrorCode(raw_code)
    except ValueError:
        return _default_error_code_for_status(http_status)


def _default_error_code_for_status(http_status: int) -> ErrorCode:
    mapping = {
        401: ErrorCode.UNAUTHORIZED_ORGANIZER,
        404: ErrorCode.SESSION_NOT_FOUND,
        409: ErrorCode.SESSION_LOCKED,
        410: ErrorCode.SESSION_EXPIRED,
        413: ErrorCode.IMAGE_TOO_LARGE,
        415: ErrorCode.UNSUPPORTED_MEDIA_TYPE,
        422: ErrorCode.VALIDATION_ERROR,
        429: ErrorCode.RATE_LIMITED,
        503: ErrorCode.AMAP_QUOTA_EXCEEDED,
    }
    return mapping.get(http_status, ErrorCode.INTERNAL_ERROR if http_status >= 500 else ErrorCode.EXTERNAL_UPSTREAM_ERROR)


def _parse_iso_datetime(value: str | datetime) -> datetime:
    if isinstance(value, datetime):
        return value if value.tzinfo is not None else value.replace(tzinfo=timezone.utc)
    normalized = value.replace("Z", "+00:00")
    dt = datetime.fromisoformat(normalized)
    return dt if dt.tzinfo is not None else dt.replace(tzinfo=timezone.utc)


def _check_response_quotas_open(quotas: list[QuotaStatusItem]) -> bool:
    return any(q.circuit_open for q in quotas)


async def _check_sqlite_wal(db: Database) -> bool:
    try:
        return await db.is_wal_enabled()
    except Exception:
        return False


async def require_geo_auth(request: Request) -> dict[str, str]:
    """Authenticate POST /api/v1/geo/search using organizer token, share code, or device UUIDv4."""
    db: Database = request.app.state.db
    organizer_token = request.headers.get("X-Organizer-Token", "").strip()
    share_code = request.headers.get("X-Share-Code", "").strip()
    device_id = request.headers.get("X-Device-Id", "").strip()

    if not organizer_token and not share_code and not device_id:
        raise ApiError(
            code=ErrorCode.DEVICE_ID_REQUIRED,
            message="Missing authentication header (X-Organizer-Token, X-Share-Code, or X-Device-Id).",
            http_status=401,
            retryable=False,
        )

    pending_error: ApiError | None = None

    if organizer_token:
        token_hash = hashlib.sha256(organizer_token.encode("utf-8")).hexdigest()
        session = await db.find_session_by_organizer_token_hash(token_hash)
        if session is not None:
            return {"auth_type": "organizer", "session_id": str(session["session_id"])}
        pending_error = ApiError(
            code=ErrorCode.UNAUTHORIZED_ORGANIZER,
            message="Invalid organizer token.",
            http_status=401,
            retryable=False,
        )

    if share_code:
        session = await db.find_session_by_share_code(share_code)
        if session is not None:
            expires_at = _parse_iso_datetime(session["expires_at"])
            if expires_at <= datetime.now(timezone.utc):
                pending_error = ApiError(
                    code=ErrorCode.SESSION_EXPIRED,
                    message="Share code has expired.",
                    http_status=410,
                    retryable=False,
                )
            else:
                return {"auth_type": "share_code", "session_id": str(session["session_id"])}
        elif pending_error is None:
            pending_error = ApiError(
                code=ErrorCode.UNAUTHORIZED_ORGANIZER,
                message="Invalid share code.",
                http_status=401,
                retryable=False,
            )

    if device_id:
        if _UUID_V4_RE.fullmatch(device_id):
            return {"auth_type": "device_id", "device_id": device_id.lower()}
        pending_error = ApiError(
            code=ErrorCode.DEVICE_ID_REQUIRED,
            message="X-Device-Id must be a valid UUIDv4.",
            http_status=401,
            retryable=False,
        )

    assert pending_error is not None
    raise pending_error


def create_app(
    settings: Settings | None = None,
    *,
    http_client: httpx.AsyncClient | None = None,
) -> FastAPI:
    """Create and configure the GatherPoint FastAPI application."""
    resolved_settings = settings or get_settings()

    @asynccontextmanager
    async def lifespan(app_instance: FastAPI):
        db = Database(resolved_settings.resolved_db_path)
        await db.init_db()
        swept = await db.sweep_zombie_jobs()
        if swept:
            logger.info("Swept %d zombie generation jobs on startup", swept)

        checkpoint_store = CheckpointStore(resolved_settings.resolved_checkpoint_db_path)
        await checkpoint_store.init_db()
        purged = await checkpoint_store.purge_expired_threads(resolved_settings.thread_ttl_days)
        if purged:
            logger.info("Purged %d expired assistant threads on startup", purged)
        purged_photos = await photos.purge_expired_session_photos(
            db, resolved_settings.resolved_session_photo_dir
        )
        if purged_photos:
            logger.info("Purged %d expired/orphan session photos on startup", purged_photos)
        purged_db = await db.purge_expired_data()
        if any(purged_db.values()):
            logger.info("Purged expired business DB rows on startup: %s", purged_db)

        async def _periodic_maintenance_loop() -> None:
            while True:
                await asyncio.sleep(_MAINTENANCE_INTERVAL_SECONDS)
                try:
                    t_cnt = await checkpoint_store.purge_expired_threads(
                        resolved_settings.thread_ttl_days
                    )
                    p_cnt = await photos.purge_expired_session_photos(
                        db, resolved_settings.resolved_session_photo_dir
                    )
                    d_cnt = await db.purge_expired_data()
                    logger.info(
                        "Periodic maintenance done: threads=%d photos=%d db=%s",
                        t_cnt,
                        p_cnt,
                        d_cnt,
                    )
                except asyncio.CancelledError:
                    raise
                except Exception:
                    logger.warning("Periodic maintenance iteration failed", exc_info=True)

        maintenance_task = asyncio.create_task(_periodic_maintenance_loop())

        owns_client = http_client is None
        client = http_client or httpx.AsyncClient(timeout=httpx.Timeout(15.0))

        app_instance.state.settings = resolved_settings
        app_instance.state.db = db
        app_instance.state.checkpoint_store = checkpoint_store
        app_instance.state.http_client = client
        app_instance.state.amap_gateway = AmapGateway(resolved_settings, db, client=client)
        app_instance.state.qweather_gateway = QWeatherGateway(resolved_settings, db, client=client)
        app_instance.state.deepseek_gateway = DeepSeekGateway(resolved_settings, db, client=client)
        planning_service = PlanningService(
            resolved_settings,
            db,
            app_instance.state.amap_gateway,
            app_instance.state.qweather_gateway,
            app_instance.state.deepseek_gateway,
        )
        app_instance.state.planning_service = planning_service

        assistant_service = AssistantService(
            resolved_settings,
            db,
            checkpoint_store,
            app_instance.state.amap_gateway,
            app_instance.state.qweather_gateway,
            app_instance.state.deepseek_gateway,
        )
        await assistant_service.init()
        app_instance.state.assistant_service = assistant_service

        try:
            yield
        finally:
            maintenance_task.cancel()
            try:
                await maintenance_task
            except asyncio.CancelledError:
                pass
            await planning_service.shutdown()
            await assistant_service.close()
            if owns_client:
                await client.aclose()
            await checkpoint_store.close()
            await db.close()

    app_instance = FastAPI(
        title="GatherPoint（聚点）REST API Contract",
        version="2.3.0",
        lifespan=lifespan,
    )
    app_instance.state.settings = resolved_settings

    @app_instance.middleware("http")
    async def request_id_middleware(request: Request, call_next):
        req_id = _get_or_create_request_id(request)
        response = await call_next(request)
        response.headers["X-Request-Id"] = req_id
        return response

    @app_instance.exception_handler(ApiError)
    async def handle_api_error(request: Request, exc: ApiError) -> JSONResponse:
        return _build_error_response(
            request,
            code=exc.code,
            message=exc.message,
            http_status=exc.http_status,
            retryable=exc.retryable,
            details=exc.details,
        )

    @app_instance.exception_handler(GatewayError)
    async def handle_gateway_error(request: Request, exc: GatewayError) -> JSONResponse:
        return _build_error_response(
            request,
            code=_coerce_error_code(exc.code, exc.http_status),
            message=exc.message,
            http_status=exc.http_status,
            retryable=exc.retryable,
        )

    @app_instance.exception_handler(StarletteHTTPException)
    async def handle_http_exception(request: Request, exc: StarletteHTTPException) -> JSONResponse:
        code = _default_error_code_for_status(exc.status_code)
        message = str(exc.detail) if exc.detail else "Request failed."
        retryable = exc.status_code in {429, 502, 503, 504}
        return _build_error_response(
            request,
            code=code,
            message=message,
            http_status=exc.status_code,
            retryable=retryable,
        )

    @app_instance.exception_handler(RequestValidationError)
    async def handle_validation_error(request: Request, exc: RequestValidationError) -> JSONResponse:
        sanitized = [
            {
                "loc": list(err.get("loc", ())),
                "msg": str(err.get("msg", "Invalid value")),
                "type": str(err.get("type", "value_error")),
            }
            for err in exc.errors()
        ]
        return _build_error_response(
            request,
            code=ErrorCode.VALIDATION_ERROR,
            message="Request validation failed.",
            http_status=422,
            retryable=False,
            details={"errors": sanitized},
        )

    @app_instance.exception_handler(Exception)
    async def handle_unexpected_error(request: Request, exc: Exception) -> JSONResponse:
        req_id = _get_or_create_request_id(request)
        logger.error("Unhandled error request_id=%s type=%s", req_id, type(exc).__name__)
        return _build_error_response(
            request,
            code=ErrorCode.INTERNAL_ERROR,
            message="Internal server error.",
            http_status=500,
            retryable=True,
        )

    @app_instance.get(
        "/health",
        tags=["System"],
        operation_id="getHealth",
        response_model=HealthResponse,
    )
    async def get_health(request: Request) -> HealthResponse:
        db: Database = request.app.state.db
        cur_settings: Settings = request.app.state.settings
        now = datetime.now(timezone.utc)
        sqlite_wal = await _check_sqlite_wal(db)
        limits = cur_settings.default_quota_limits()
        raw_quotas = await db.get_quota_snapshot(limits=limits, now=now) if sqlite_wal else []
        quotas = [QuotaStatusItem.model_validate(item) for item in raw_quotas]
        any_circuit_open = _check_response_quotas_open(quotas)
        return HealthResponse(
            status="ok" if sqlite_wal and not any_circuit_open else "degraded",
            sqlite_wal=sqlite_wal,
            llm_configured=bool(cur_settings.llm_api_key.strip()),
            weather_configured=bool(cur_settings.qweather_api_host.strip() and cur_settings.qweather_api_key.strip()),
            quotas=quotas,
            server_time=now,
        )

    @app_instance.post(
        "/api/v1/geo/search",
        tags=["Geo"],
        operation_id="searchGeoLandmarks",
        response_model=GeoSearchResponse,
        responses={
            401: {"model": ErrorResponse},
            410: {"model": ErrorResponse},
            422: {"model": ErrorResponse},
            429: {"model": ErrorResponse},
            503: {"model": ErrorResponse},
        },
    )
    async def search_geo_landmarks(
        req: GeoSearchRequest,
        request: Request,
        _auth: dict[str, str] = Depends(require_geo_auth),
    ) -> GeoSearchResponse:
        amap_gateway: AmapGateway = request.app.state.amap_gateway
        raw_candidates, raw_cache, _degradations = await amap_gateway.search_landmarks(
            req.city,
            req.keyword,
            5,
        )
        candidates = [
            GeoCandidate(
                poi_id=item.get("poi_id"),
                name=str(item.get("name", "")),
                address=str(item.get("address", "")),
                district=str(item.get("district", "")),
                gcj02_lat=float(item["gcj02_lat"]),
                gcj02_lng=float(item["gcj02_lng"]),
            )
            for item in raw_candidates[:5]
        ]
        cache_meta = CacheMeta.model_validate(raw_cache) if raw_cache else None
        cache_hit = bool(cache_meta.cache_hit) if cache_meta is not None else False
        return GeoSearchResponse(
            city=req.city,
            keyword=req.keyword,
            cache_hit=cache_hit,
            cache=cache_meta,
            candidates=candidates,
        )

    @app_instance.post(
        "/api/v1/geo/regeo",
        include_in_schema=False,
    )
    async def reverse_geo_location(
        req: GeoRegeoRequest,
        request: Request,
        _auth: dict[str, str] = Depends(require_geo_auth),
    ) -> dict[str, Any]:
        amap_gateway: AmapGateway = request.app.state.amap_gateway
        candidate, raw_cache, _degradations = await amap_gateway.reverse_geocode(
            gcj02_lat=req.lat,
            gcj02_lng=req.lng,
        )
        return {
            "candidate": candidate,
            "cache_hit": bool(raw_cache.get("cache_hit", False)) if raw_cache else False,
        }

    app_instance.include_router(sessions.router)
    app_instance.include_router(participants.router)
    app_instance.include_router(photos.router)
    app_instance.include_router(public.router)
    app_instance.include_router(planning.router)
    app_instance.include_router(travel.router)
    app_instance.include_router(assistant.router)

    if WEB_DIR.is_dir():
        app_instance.mount(
            "/static",
            StaticFiles(directory=str(WEB_DIR)),
            name="static",
        )

    @app_instance.get("/s/{share_code}", include_in_schema=False)
    @app_instance.get("/join/{share_code}", include_in_schema=False)
    async def serve_public_h5(share_code: str) -> FileResponse:
        del share_code  # Resolved client-side via GET /api/v1/public/sessions/{share_code}
        index_path = WEB_DIR / "index.html"
        if not index_path.is_file():
            raise StarletteHTTPException(status_code=404, detail="H5 page not found.")
        return FileResponse(
            index_path,
            media_type="text/html; charset=utf-8",
            headers={"Cache-Control": "no-cache"},
        )

    def custom_openapi() -> dict[str, Any]:
        if app_instance.openapi_schema:
            return app_instance.openapi_schema
        schema = get_openapi(
            title=app_instance.title,
            version=app_instance.version,
            routes=app_instance.routes,
            openapi_version="3.1.0",
        )
        components = schema.setdefault("components", {})
        security_schemes = components.setdefault("securitySchemes", {})
        security_schemes.setdefault(
            "OrganizerTokenAuth",
            {
                "type": "apiKey",
                "in": "header",
                "name": "X-Organizer-Token",
                "description": "创建聚会局时一次性颁发的团长私匙，存放在组织者 Android 本地 Room。",
            },
        )
        security_schemes.setdefault(
            "ShareCodeHeaderAuth",
            {
                "type": "apiKey",
                "in": "header",
                "name": "X-Share-Code",
                "description": "10 位去易混 Base32 公开短码，供免装 H5 调用 /api/v1/geo/search 时鉴权防刷。",
            },
        )
        security_schemes.setdefault(
            "DeviceIdHeaderAuth",
            {
                "type": "apiKey",
                "in": "header",
                "name": "X-Device-Id",
                "description": "Android 客户端首次安装生成的 UUIDv4（存 DataStore），用于 Tab 1 Travel、Tab 3 Assistant 及 /api/v1/geo/search 设备级隔离与防刷（配合 Nginx 严格 IP 限流）。缺失或非合法 UUIDv4 时返 401 DEVICE_ID_REQUIRED。",
            },
        )
        # Register SSE union & event-type enum in components.schemas from Pydantic SSOT.
        comp_schemas = components.setdefault("schemas", {})
        sse_schema = TypeAdapter(AiStreamEvent).json_schema(ref_template="#/components/schemas/{model}")
        sse_defs = sse_schema.pop("$defs", {})
        for def_name, def_body in sse_defs.items():
            comp_schemas.setdefault(def_name, def_body)
        comp_schemas.setdefault("AiStreamEvent", sse_schema)
        comp_schemas.setdefault(
            "AiStreamEventType",
            TypeAdapter(AiStreamEventType).json_schema(ref_template="#/components/schemas/{model}"),
        )
        stream_content = (
            schema.get("paths", {})
            .get("/api/v1/ai/chat/stream", {})
            .get("post", {})
            .get("responses", {})
            .get("200", {})
            .get("content", {})
        )
        if "text/event-stream" in stream_content:
            stream_content["text/event-stream"]["schema"] = {"$ref": "#/components/schemas/AiStreamEvent"}
        app_instance.openapi_schema = schema
        return schema

    app_instance.openapi = custom_openapi

    return app_instance


app = create_app()
