"""Session-scoped shared cloud photo album endpoints (organizer write/delete, 256-bit token read).

Hardened for 2C2G single-worker deployment:
- Writes strictly under Settings.resolved_session_photo_dir (/opt/gatherpoint/server/data/session_photos)
- Magic-bytes validated (JPEG/PNG/WebP), <= 2 MB/photo, <= 6 photos/session, <= 200 MB total disk fuse
- Async disk I/O via asyncio.to_thread so event loop / SSE never blocks
- Delete removes DB row + disk file for instant 404 revocation; expired sessions (>7d) return 410
"""

from __future__ import annotations

import asyncio
import logging
import secrets
from datetime import datetime, timezone
from pathlib import Path as FsPath
from typing import Any
from uuid import uuid4

from fastapi import APIRouter, Depends, Path, Request, Response
from fastapi.responses import FileResponse

from app.agent.ephemeral_media import parse_ephemeral_multipart
from app.config import Settings
from app.db.database import Database
from app.gateways import GatewayError
from app.routers.sessions import require_organizer_session
from app.schemas.foundation import ErrorCode, ErrorResponse
from app.schemas.party import SessionPhotoDeleteResponse, SessionPhotoItem
from app.services.lifecycle import parse_iso_datetime, to_iso_utc, utc_now

logger = logging.getLogger(__name__)
router = APIRouter(tags=["SessionPhotos"])

# Tracks filenames currently between Step 2 disk write and Step 3 DB commit (or abort unlink)
# so concurrent purge_expired_session_photos orphan sweeps never delete an active upload.
_IN_FLIGHT_PHOTO_FILES: set[str] = set()

_PHOTO_TOKEN_PATTERN = r"^[A-Za-z0-9_-]{32,64}$"
_MIME_TO_EXT: dict[str, str] = {
    "image/jpeg": ".jpg",
    "image/png": ".png",
    "image/webp": ".webp",
}

_UPLOAD_PHOTO_OPENAPI_EXTRA: dict[str, Any] = {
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
                            "format": "binary",
                            "description": "压缩并去 EXIF 后的合照图片（<= 2 MB，JPEG/PNG/WebP）",
                        },
                        "caption": {
                            "type": "string",
                            "maxLength": 60,
                            "description": "可选照片简短说明",
                        },
                    },
                }
            }
        },
    }
}


def _safe_photo_path(base_dir: FsPath, file_name: str) -> FsPath:
    if not file_name or "/" in file_name or "\\" in file_name or ".." in file_name:
        raise ValueError("Invalid photo file name")
    resolved_base = base_dir.resolve()
    target = (resolved_base / file_name).resolve()
    if not target.is_relative_to(resolved_base):
        raise ValueError("Path escapes photo directory")
    return target


def _write_bytes_sync(base_dir: FsPath, file_name: str, payload: bytes) -> None:
    base_dir.mkdir(parents=True, exist_ok=True)
    target = _safe_photo_path(base_dir, file_name)
    target.write_bytes(payload)


def _resolve_existing_photo_path_sync(base_dir: FsPath, file_name: str) -> FsPath | None:
    target = _safe_photo_path(base_dir, file_name)
    if not target.is_file():
        return None
    return target


def _unlink_sync(base_dir: FsPath, file_name: str) -> bool:
    try:
        target = _safe_photo_path(base_dir, file_name)
        if target.is_file():
            target.unlink()
            return True
    except Exception:
        pass
    return False


def _list_regular_files_sync(base_dir: FsPath) -> list[str]:
    if not base_dir.exists():
        return []
    files: list[str] = []
    for entry in base_dir.iterdir():
        if entry.name.startswith("."):
            continue
        if entry.is_file():
            files.append(entry.name)
    return files


async def _check_photo_quotas(
    conn: Any,
    session_id: str,
    size_bytes: int,
    settings: Settings,
) -> None:
    async with conn.execute(
        "SELECT COUNT(*) FROM session_photos WHERE session_id = ?;",
        (session_id,),
    ) as cur:
        row_cnt = await cur.fetchone()
    existing_count = int(row_cnt[0]) if row_cnt is not None else 0
    if existing_count >= settings.session_photo_max_per_session:
        raise GatewayError(
            code=ErrorCode.VALIDATION_ERROR.value,
            message=f"每场聚会最多上传 {settings.session_photo_max_per_session} 张共享合照",
            http_status=422,
            retryable=False,
        )

    async with conn.execute(
        "SELECT COALESCE(SUM(size_bytes), 0) FROM session_photos;",
    ) as cur:
        row_sum = await cur.fetchone()
    total_used = int(row_sum[0]) if row_sum is not None else 0
    if total_used + size_bytes > settings.session_photo_total_quota_bytes:
        raise GatewayError(
            code=ErrorCode.STORAGE_QUOTA_EXCEEDED.value,
            message="云相册存储空间已达上限，请先清理旧合照后再试",
            http_status=503,
            retryable=False,
        )


async def purge_expired_session_photos(
    db: Database,
    photo_dir: FsPath,
    now: datetime | None = None,
) -> int:
    """Delete expired (>7d) session_photos rows, their disk files, and orphan disk files."""
    if now is None:
        current_utc = utc_now()
    elif now.tzinfo is None:
        current_utc = now.replace(tzinfo=timezone.utc)
    else:
        current_utc = now.astimezone(timezone.utc)

    async with db.connection() as conn:
        async with conn.execute(
            """
            SELECT sp.photo_id, sp.file_name, ps.expires_at
              FROM session_photos sp
              JOIN party_sessions ps ON ps.session_id = sp.session_id;
            """
        ) as cur:
            rows = await cur.fetchall()

    expired_ids: list[str] = []
    expired_files: list[str] = []
    for row in rows:
        if parse_iso_datetime(str(row["expires_at"])) <= current_utc:
            expired_ids.append(str(row["photo_id"]))
            expired_files.append(str(row["file_name"]))

    deleted_rows = 0
    if expired_ids:
        async with db.immediate_transaction() as conn:
            for i in range(0, len(expired_ids), 500):
                chunk = expired_ids[i : i + 500]
                placeholders = ",".join("?" for _ in chunk)
                cur = await conn.execute(
                    f"DELETE FROM session_photos WHERE photo_id IN ({placeholders});",
                    tuple(chunk),
                )
                deleted_rows += cur.rowcount if cur.rowcount and cur.rowcount > 0 else len(chunk)

        for fname in expired_files:
            await asyncio.to_thread(_unlink_sync, photo_dir, fname)

    deleted_orphans = 0
    if photo_dir.exists():
        # Order prevents TOCTOU race with concurrent uploads:
        # 1) snapshot disk files, 2) snapshot in-flight set, 3) query DB keep_files.
        disk_files = await asyncio.to_thread(_list_regular_files_sync, photo_dir)
        in_flight = set(_IN_FLIGHT_PHOTO_FILES)
        async with db.connection() as conn:
            async with conn.execute("SELECT file_name FROM session_photos;") as cur:
                remaining_rows = await cur.fetchall()
        keep_files = {str(r["file_name"]) for r in remaining_rows}
        protected_files = keep_files | in_flight
        for fname in disk_files:
            if fname not in protected_files:
                if await asyncio.to_thread(_unlink_sync, photo_dir, fname):
                    deleted_orphans += 1

    total_purged = deleted_rows + deleted_orphans
    if total_purged > 0:
        logger.info(
            "Purged %d session photo item(s) (%d expired rows, %d orphan files)",
            total_purged,
            deleted_rows,
            deleted_orphans,
        )
    return total_purged


async def load_session_photos(db: Database, session_id: str) -> list[SessionPhotoItem]:
    """Return ordered shared album photos for a session (relative token URLs)."""
    async with db.connection() as conn:
        async with conn.execute(
            """
            SELECT photo_id, photo_token, mime_type, size_bytes, caption, created_at
              FROM session_photos
             WHERE session_id = ?
             ORDER BY created_at ASC, photo_id ASC
             LIMIT 6;
            """,
            (session_id,),
        ) as cursor:
            rows = await cursor.fetchall()

    return [
        SessionPhotoItem(
            photo_id=str(row["photo_id"]),
            url=f"/api/v1/public/photos/{row['photo_token']}",
            mime_type=str(row["mime_type"]),
            size_bytes=int(row["size_bytes"]),
            caption=str(row["caption"]) if row["caption"] else None,
            created_at=parse_iso_datetime(str(row["created_at"])),
        )
        for row in rows
    ]


@router.post(
    "/api/v1/sessions/{session_id}/photos",
    operation_id="uploadSessionPhoto",
    status_code=201,
    response_model=SessionPhotoItem,
    openapi_extra=_UPLOAD_PHOTO_OPENAPI_EXTRA,
    responses={
        401: {"model": ErrorResponse},
        404: {"model": ErrorResponse},
        413: {"model": ErrorResponse},
        415: {"model": ErrorResponse},
        422: {"model": ErrorResponse},
        503: {"model": ErrorResponse},
    },
)
async def upload_session_photo(
    request: Request,
    session_id: str = Path(..., min_length=8, max_length=64),
    _session: dict[str, Any] = Depends(require_organizer_session),
) -> SessionPhotoItem:
    """Upload one shared party photo bound to [session_id] (organizer auth required)."""
    db: Database = request.app.state.db
    settings: Settings = request.app.state.settings
    photo_dir = settings.resolved_session_photo_dir

    multipart = None
    file_name: str | None = None
    file_written = False
    registered_in_flight = False
    try:
        multipart = await parse_ephemeral_multipart(
            request,
            require_image=True,
            max_image_bytes=settings.session_photo_max_bytes,
        )
        assert multipart.image_bytes is not None and multipart.image_mime is not None
        image_bytes = bytes(multipart.image_bytes)
        mime_type = multipart.image_mime
        ext = _MIME_TO_EXT.get(mime_type)
        if ext is None:
            raise GatewayError(
                code=ErrorCode.UNSUPPORTED_MEDIA_TYPE.value,
                message="仅支持 JPEG / PNG / WebP 格式合照",
                http_status=415,
                retryable=False,
            )

        raw_caption = multipart.fields.get("caption")
        caption = raw_caption.strip()[:60] if isinstance(raw_caption, str) and raw_caption.strip() else None

        photo_id = f"ph_{uuid4().hex[:20]}"
        photo_token = secrets.token_urlsafe(32)
        file_name = f"{photo_id}{ext}"
        size_bytes = len(image_bytes)
        now_dt = utc_now()
        now_iso = to_iso_utc(now_dt)

        # Step 1: Fast read-only quota pre-check before touching disk
        async with db.connection() as conn:
            await _check_photo_quotas(conn, session_id, size_bytes, settings)

        # Step 2: Write disk bytes OUTSIDE any SQLite write transaction.
        # Register before writing so concurrent orphan sweeps never unlink an in-flight upload.
        _IN_FLIGHT_PHOTO_FILES.add(file_name)
        registered_in_flight = True
        file_written = True
        await asyncio.to_thread(_write_bytes_sync, photo_dir, file_name, image_bytes)

        # Step 3: Short immediate transaction to atomically re-check caps and INSERT
        async with db.immediate_transaction() as conn:
            await _check_photo_quotas(conn, session_id, size_bytes, settings)
            await conn.execute(
                """
                INSERT INTO session_photos (
                    photo_id, session_id, photo_token, file_name,
                    mime_type, size_bytes, caption, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?);
                """,
                (
                    photo_id,
                    session_id,
                    photo_token,
                    file_name,
                    mime_type,
                    size_bytes,
                    caption,
                    now_iso,
                ),
            )

        return SessionPhotoItem(
            photo_id=photo_id,
            url=f"/api/v1/public/photos/{photo_token}",
            mime_type=mime_type,
            size_bytes=size_bytes,
            caption=caption,
            created_at=now_dt,
        )
    except BaseException:
        if file_written and file_name is not None:
            try:
                await asyncio.to_thread(_unlink_sync, photo_dir, file_name)
            except BaseException:
                _unlink_sync(photo_dir, file_name)
        raise
    finally:
        if registered_in_flight and file_name is not None:
            _IN_FLIGHT_PHOTO_FILES.discard(file_name)
        if multipart is not None:
            multipart.clear()


@router.delete(
    "/api/v1/sessions/{session_id}/photos/{photo_id}",
    operation_id="deleteSessionPhoto",
    response_model=SessionPhotoDeleteResponse,
    responses={
        401: {"model": ErrorResponse},
        404: {"model": ErrorResponse},
    },
)
async def delete_session_photo(
    request: Request,
    session_id: str = Path(..., min_length=8, max_length=64),
    photo_id: str = Path(..., min_length=6, max_length=64),
    _session: dict[str, Any] = Depends(require_organizer_session),
) -> SessionPhotoDeleteResponse:
    """Delete one shared photo (removes DB row + disk file for instant 404 revocation)."""
    db: Database = request.app.state.db
    settings: Settings = request.app.state.settings
    photo_dir = settings.resolved_session_photo_dir

    file_name: str | None = None
    remaining = 0
    async with db.immediate_transaction() as conn:
        async with conn.execute(
            """
            SELECT file_name
              FROM session_photos
             WHERE session_id = ? AND photo_id = ?
             LIMIT 1;
            """,
            (session_id, photo_id),
        ) as cur:
            row = await cur.fetchone()
        if row is None:
            raise GatewayError(
                code=ErrorCode.SESSION_NOT_FOUND.value,
                message="未找到该共享合照",
                http_status=404,
                retryable=False,
            )
        file_name = str(row["file_name"])
        await conn.execute(
            "DELETE FROM session_photos WHERE session_id = ? AND photo_id = ?;",
            (session_id, photo_id),
        )
        async with conn.execute(
            "SELECT COUNT(*) FROM session_photos WHERE session_id = ?;",
            (session_id,),
        ) as cur:
            cnt_row = await cur.fetchone()
        remaining = int(cnt_row[0]) if cnt_row is not None else 0

    if file_name is not None:
        await asyncio.to_thread(_unlink_sync, photo_dir, file_name)

    return SessionPhotoDeleteResponse(
        deleted_photo_id=photo_id,
        remaining_count=remaining,
    )


@router.get(
    "/api/v1/public/photos/{photo_token}",
    operation_id="getSharedSessionPhoto",
    responses={
        200: {
            "description": "共享合照二进制图片",
            "content": {
                "image/jpeg": {"schema": {"type": "string", "format": "binary"}},
                "image/png": {"schema": {"type": "string", "format": "binary"}},
                "image/webp": {"schema": {"type": "string", "format": "binary"}},
            },
        },
        404: {"model": ErrorResponse},
        410: {"model": ErrorResponse},
    },
)
async def get_shared_session_photo(
    request: Request,
    photo_token: str = Path(..., pattern=_PHOTO_TOKEN_PATTERN),
) -> Response:
    """Serve a shared session photo by unguessable 256-bit token (no auth header needed)."""
    db: Database = request.app.state.db
    settings: Settings = request.app.state.settings
    photo_dir = settings.resolved_session_photo_dir

    async with db.connection() as conn:
        async with conn.execute(
            """
            SELECT p.file_name, p.mime_type, s.expires_at
              FROM session_photos p
              JOIN party_sessions s ON s.session_id = p.session_id
             WHERE p.photo_token = ?
             LIMIT 1;
            """,
            (photo_token,),
        ) as cur:
            row = await cur.fetchone()

    if row is None:
        raise GatewayError(
            code=ErrorCode.SESSION_NOT_FOUND.value,
            message="照片不存在或已被删除",
            http_status=404,
            retryable=False,
        )

    if parse_iso_datetime(str(row["expires_at"])) <= utc_now():
        raise GatewayError(
            code=ErrorCode.SESSION_EXPIRED.value,
            message="该聚会分享链接已过期",
            http_status=410,
            retryable=False,
        )

    target = await asyncio.to_thread(
        _resolve_existing_photo_path_sync,
        photo_dir,
        str(row["file_name"]),
    )
    if target is None:
        raise GatewayError(
            code=ErrorCode.SESSION_NOT_FOUND.value,
            message="照片文件不存在或已被清理",
            http_status=404,
            retryable=False,
        )

    return FileResponse(
        path=target,
        media_type=str(row["mime_type"]),
        headers={
            "X-Content-Type-Options": "nosniff",
            "Content-Disposition": "inline",
            "Cache-Control": "private, max-age=86400",
        },
    )
