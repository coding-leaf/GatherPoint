"""Zero-disk in-memory multipart/form-data parser for ephemeral image uploads.

Completely bypasses Starlette ``Request.form()`` / ``UploadFile`` / ``SpooledTemporaryFile``
(which spills payloads > 1 MB to ``/tmp``). Image bytes are accumulated into a bounded
in-memory ``bytearray``, validated by magic bytes, and explicitly zeroed in ``clear()``.
"""

from __future__ import annotations

import asyncio
from dataclasses import dataclass, field

from fastapi import Request
from python_multipart.exceptions import MultipartParseError
from python_multipart.multipart import MultipartParser, parse_options_header

from app.gateways import GatewayError

DEFAULT_MAX_IMAGE_BYTES = 4 * 1024 * 1024  # 4 MB hard cap
_MAX_TEXT_FIELD_BYTES = 16 * 1024
_MAX_TOTAL_TEXT_BYTES = 64 * 1024
_CONTENT_LENGTH_HEADROOM = 1024 * 1024  # 1 MB headroom for multipart boundaries/text fields

_JPEG_MAGIC = b"\xff\xd8\xff"
_PNG_MAGIC = b"\x89PNG\r\n\x1a\n"
_RIFF_MAGIC = b"RIFF"
_WEBP_MAGIC = b"WEBP"


def _wipe_bytearray(buf: bytearray | None) -> None:
    """Overwrite and clear an in-memory bytearray so image bytes do not linger."""
    if buf is None:
        return
    if len(buf) > 0:
        buf[:] = b"\x00" * len(buf)
        buf.clear()


def detect_image_mime(data: bytes | bytearray) -> str | None:
    """Validate image magic bytes and return normalized MIME type, or None if invalid."""
    if len(data) >= 3 and bytes(data[:3]) == _JPEG_MAGIC:
        return "image/jpeg"
    if len(data) >= 8 and bytes(data[:8]) == _PNG_MAGIC:
        return "image/png"
    if len(data) >= 12 and bytes(data[:4]) == _RIFF_MAGIC and bytes(data[8:12]) == _WEBP_MAGIC:
        return "image/webp"
    return None


@dataclass
class EphemeralMultipartResult:
    """Parsed multipart text fields and optional transient image bytes."""

    fields: dict[str, str] = field(default_factory=dict)
    image_bytes: bytearray | None = None
    image_mime: str | None = None
    image_filename: str | None = None

    def clear(self) -> None:
        """Zero and release transient image bytes immediately."""
        _wipe_bytearray(self.image_bytes)
        self.image_bytes = None
        self.image_mime = None
        self.image_filename = None


def _decode_header_bytes(raw: bytearray) -> str:
    return bytes(raw).decode("latin-1").strip()


def _parse_content_disposition(value: str) -> tuple[str | None, str | None]:
    _, options = parse_options_header(value)
    raw_name = options.get(b"name")
    raw_filename = options.get(b"filename")
    name = raw_name.decode("utf-8", errors="replace") if raw_name is not None else None
    filename = (
        raw_filename.decode("utf-8", errors="replace")
        if raw_filename is not None and len(raw_filename) > 0
        else None
    )
    return name, filename


async def parse_ephemeral_multipart(
    request: Request,
    *,
    require_image: bool,
    max_image_bytes: int = DEFAULT_MAX_IMAGE_BYTES,
    image_field_name: str = "image",
    semaphore: asyncio.Semaphore | None = None,
) -> EphemeralMultipartResult:
    """Stream-parse ``multipart/form-data`` strictly in memory without touching disk.

    Raises:
        GatewayError(422 VALIDATION_ERROR): Invalid Content-Type, missing boundary, malformed body,
            or missing required image part.
        GatewayError(413 IMAGE_TOO_LARGE): Uploaded image exceeds ``max_image_bytes``.
        GatewayError(415 UNSUPPORTED_MEDIA_TYPE): Image fails JPEG/PNG/WebP magic-byte check.
    """
    content_type_header = request.headers.get("content-type", "")
    media_type_bytes, params = parse_options_header(content_type_header)
    if media_type_bytes != b"multipart/form-data":
        raise GatewayError(
            code="VALIDATION_ERROR",
            message="请求格式须为 multipart/form-data",
            http_status=422,
            retryable=False,
        )

    boundary = params.get(b"boundary")
    if not boundary:
        raise GatewayError(
            code="VALIDATION_ERROR",
            message="multipart/form-data 缺少 boundary 参数",
            http_status=422,
            retryable=False,
        )

    raw_content_length = request.headers.get("content-length")
    if raw_content_length is not None:
        try:
            content_length = int(raw_content_length.strip())
        except ValueError:
            content_length = -1
        if content_length > max_image_bytes + _CONTENT_LENGTH_HEADROOM:
            raise GatewayError(
                code="IMAGE_TOO_LARGE",
                message="上传图片体积超过 4 MB 上限",
                http_status=413,
                retryable=False,
            )

    fields: dict[str, str] = {}
    image_buf: bytearray | None = None
    image_filename: str | None = None
    seen_image_part = False
    total_text_bytes = 0

    # Per-part parser state
    cur_header_name = bytearray()
    cur_header_value = bytearray()
    cur_headers: dict[str, str] = {}
    cur_is_image = False
    cur_field_name: str | None = None
    cur_field_buf = bytearray()
    cur_skip_part = False

    def _flush_header() -> None:
        if cur_header_name:
            key = _decode_header_bytes(cur_header_name).lower()
            val = _decode_header_bytes(cur_header_value)
            cur_headers[key] = val
            cur_header_name.clear()
            cur_header_value.clear()

    def on_part_begin() -> None:
        nonlocal cur_is_image, cur_field_name, cur_skip_part
        cur_header_name.clear()
        cur_header_value.clear()
        cur_headers.clear()
        cur_is_image = False
        cur_field_name = None
        cur_field_buf.clear()
        cur_skip_part = False

    def on_header_field(data: bytes, start: int, end: int) -> None:
        cur_header_name.extend(data[start:end])

    def on_header_value(data: bytes, start: int, end: int) -> None:
        cur_header_value.extend(data[start:end])

    def on_header_end() -> None:
        _flush_header()

    def on_headers_finished() -> None:
        nonlocal cur_is_image, cur_field_name, cur_skip_part
        nonlocal image_buf, image_filename, seen_image_part
        disp = cur_headers.get("content-disposition", "")
        name, filename = _parse_content_disposition(disp)
        cur_field_name = name
        if name == image_field_name or filename is not None:
            if name != image_field_name:
                # Ignore unexpected file fields without allocating memory for them.
                cur_skip_part = True
                return
            if seen_image_part:
                _wipe_bytearray(image_buf)
                image_buf = None
                raise GatewayError(
                    code="VALIDATION_ERROR",
                    message="单次请求仅支持上传 1 张图片",
                    http_status=422,
                    retryable=False,
                )
            seen_image_part = True
            cur_is_image = True
            image_filename = filename
            image_buf = bytearray()
        else:
            cur_is_image = False

    def on_part_data(data: bytes, start: int, end: int) -> None:
        nonlocal total_text_bytes
        if cur_skip_part:
            return
        chunk_len = end - start
        if chunk_len <= 0:
            return
        if cur_is_image:
            assert image_buf is not None
            if len(image_buf) + chunk_len > max_image_bytes:
                _wipe_bytearray(image_buf)
                raise GatewayError(
                    code="IMAGE_TOO_LARGE",
                    message="上传图片体积超过 4 MB 上限",
                    http_status=413,
                    retryable=False,
                )
            image_buf.extend(data[start:end])
        else:
            if cur_field_name is None:
                return
            if len(cur_field_buf) + chunk_len > _MAX_TEXT_FIELD_BYTES:
                raise GatewayError(
                    code="VALIDATION_ERROR",
                    message="表单文本字段过长",
                    http_status=422,
                    retryable=False,
                )
            if total_text_bytes + chunk_len > _MAX_TOTAL_TEXT_BYTES:
                raise GatewayError(
                    code="VALIDATION_ERROR",
                    message="表单文本总长度超过限制",
                    http_status=422,
                    retryable=False,
                )
            cur_field_buf.extend(data[start:end])
            total_text_bytes += chunk_len

    def on_part_end() -> None:
        if cur_skip_part or cur_is_image:
            return
        if cur_field_name is not None:
            fields[cur_field_name] = bytes(cur_field_buf).decode("utf-8", errors="replace")
            cur_field_buf.clear()

    def on_end() -> None:
        return None

    parser = MultipartParser(
        boundary=boundary,
        callbacks={
            "on_part_begin": on_part_begin,
            "on_header_field": on_header_field,
            "on_header_value": on_header_value,
            "on_header_end": on_header_end,
            "on_headers_finished": on_headers_finished,
            "on_part_data": on_part_data,
            "on_part_end": on_part_end,
            "on_end": on_end,
        },
        max_size=max_image_bytes + _CONTENT_LENGTH_HEADROOM,
    )

    result = EphemeralMultipartResult()
    sem_acquired = False
    try:
        if semaphore is not None:
            await semaphore.acquire()
            sem_acquired = True

        async for chunk in request.stream():
            if chunk:
                parser.write(chunk)
        parser.finalize()
        parser.close()

        has_nonempty_image = image_buf is not None and len(image_buf) > 0
        if require_image and not has_nonempty_image:
            _wipe_bytearray(image_buf)
            image_buf = None
            raise GatewayError(
                code="VALIDATION_ERROR",
                message="请上传有效的图片文件（image 字段）",
                http_status=422,
                retryable=False,
            )

        image_mime: str | None = None
        if has_nonempty_image and image_buf is not None:
            image_mime = detect_image_mime(image_buf)
            if image_mime is None:
                _wipe_bytearray(image_buf)
                image_buf = None
                raise GatewayError(
                    code="UNSUPPORTED_MEDIA_TYPE",
                    message="仅支持 JPEG、PNG 或 WebP 格式图片",
                    http_status=415,
                    retryable=False,
                )
        elif image_buf is not None:
            # Empty optional image part -> discard cleanly
            _wipe_bytearray(image_buf)
            image_buf = None

        result.fields = fields
        result.image_bytes = image_buf
        result.image_mime = image_mime
        result.image_filename = image_filename
        return result
    except GatewayError:
        _wipe_bytearray(image_buf)
        result.clear()
        raise
    except MultipartParseError as exc:
        _wipe_bytearray(image_buf)
        result.clear()
        raise GatewayError(
            code="VALIDATION_ERROR",
            message="multipart/form-data 报文解析失败",
            http_status=422,
            retryable=False,
        ) from exc
    except BaseException:
        _wipe_bytearray(image_buf)
        result.clear()
        raise
    finally:
        cur_field_buf.clear()
        cur_header_name.clear()
        cur_header_value.clear()
        if sem_acquired and semaphore is not None:
            semaphore.release()
