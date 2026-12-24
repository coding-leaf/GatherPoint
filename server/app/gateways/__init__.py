"""External API gateway package for GatherPoint (Amap, QWeather, DeepSeek, local holiday)."""

from __future__ import annotations

from typing import Any


class GatewayError(Exception):
    """Structured error raised by external gateways."""

    def __init__(
        self,
        code: str,
        message: str,
        http_status: int = 502,
        retryable: bool = True,
        details: dict[str, Any] | None = None,
    ) -> None:
        super().__init__(message)
        self.code = code
        self.message = message
        self.http_status = http_status
        self.retryable = retryable
        self.details = details


class QuotaExceededGatewayError(GatewayError):
    """Raised when an external quota hard fuse trips and no stale cache is available."""

    def __init__(
        self,
        code: str,
        message: str,
        http_status: int = 503,
        retryable: bool = False,
        details: dict[str, Any] | None = None,
    ) -> None:
        super().__init__(
            code=code,
            message=message,
            http_status=http_status,
            retryable=retryable,
            details=details,
        )


__all__ = [
    "GatewayError",
    "QuotaExceededGatewayError",
]
