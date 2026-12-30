"""Foundation Pydantic v2 schemas aligned verbatim with docs/api-contract.yaml (OpenAPI 3.1.0, v2.2.0)."""

from __future__ import annotations

from datetime import datetime
from enum import Enum
from typing import Annotated, Any, Literal

from pydantic import BaseModel, Field, StringConstraints


class DegradationCode(str, Enum):
    LLM_UNAVAILABLE_FALLBACK_RULES = "LLM_UNAVAILABLE_FALLBACK_RULES"
    LLM_TIMEOUT_FALLBACK_RULES = "LLM_TIMEOUT_FALLBACK_RULES"
    WEATHER_QUOTA_CIRCUIT_OPEN = "WEATHER_QUOTA_CIRCUIT_OPEN"
    WEATHER_UNAVAILABLE_SKIPPED = "WEATHER_UNAVAILABLE_SKIPPED"
    WEATHER_OUT_OF_7D_RANGE = "WEATHER_OUT_OF_7D_RANGE"
    AMAP_TRANSIT_FALLBACK_DRIVE = "AMAP_TRANSIT_FALLBACK_DRIVE"
    COST_UNKNOWN_INCLUDED = "COST_UNKNOWN_INCLUDED"
    WEATHER_ALERT_UNAVAILABLE = "WEATHER_ALERT_UNAVAILABLE"
    WEATHER_MINUTELY_UNAVAILABLE = "WEATHER_MINUTELY_UNAVAILABLE"
    HOLIDAY_DATA_UNAVAILABLE = "HOLIDAY_DATA_UNAVAILABLE"
    AMAP_NEARBY_UNAVAILABLE = "AMAP_NEARBY_UNAVAILABLE"
    AMAP_TRANSIT_UNAVAILABLE = "AMAP_TRANSIT_UNAVAILABLE"
    AMAP_BICYCLING_UNAVAILABLE = "AMAP_BICYCLING_UNAVAILABLE"
    AMAP_QUOTA_CIRCUIT_OPEN = "AMAP_QUOTA_CIRCUIT_OPEN"
    LLM_VISION_UNAVAILABLE = "LLM_VISION_UNAVAILABLE"
    IMAGE_PARTIAL_READ = "IMAGE_PARTIAL_READ"
    STREAM_INTERRUPTED = "STREAM_INTERRUPTED"
    STALE_CACHE_FALLBACK = "STALE_CACHE_FALLBACK"


class ErrorCode(str, Enum):
    VALIDATION_ERROR = "VALIDATION_ERROR"
    UNAUTHORIZED_ORGANIZER = "UNAUTHORIZED_ORGANIZER"
    DEVICE_ID_REQUIRED = "DEVICE_ID_REQUIRED"
    SESSION_NOT_FOUND = "SESSION_NOT_FOUND"
    SESSION_EXPIRED = "SESSION_EXPIRED"
    SESSION_LOCKED = "SESSION_LOCKED"
    PARTICIPANT_LIMIT_REACHED = "PARTICIPANT_LIMIT_REACHED"
    PARTICIPANT_NOT_FOUND = "PARTICIPANT_NOT_FOUND"
    INSUFFICIENT_PARTICIPANTS = "INSUFFICIENT_PARTICIPANTS"
    JOB_NOT_FOUND = "JOB_NOT_FOUND"
    PLAN_NOT_FOUND = "PLAN_NOT_FOUND"
    NO_MORE_SWAP_CANDIDATES = "NO_MORE_SWAP_CANDIDATES"
    CONSTRAINTS_UNSATISFIABLE = "CONSTRAINTS_UNSATISFIABLE"
    AMAP_QUOTA_EXCEEDED = "AMAP_QUOTA_EXCEEDED"
    AMAP_DIRECTION_FAILED = "AMAP_DIRECTION_FAILED"
    IMAGE_TOO_LARGE = "IMAGE_TOO_LARGE"
    UNSUPPORTED_MEDIA_TYPE = "UNSUPPORTED_MEDIA_TYPE"
    IMAGE_UNREADABLE = "IMAGE_UNREADABLE"
    THREAD_NOT_FOUND = "THREAD_NOT_FOUND"
    AI_PROVIDER_UNAVAILABLE = "AI_PROVIDER_UNAVAILABLE"
    EXTERNAL_UPSTREAM_ERROR = "EXTERNAL_UPSTREAM_ERROR"
    RATE_LIMITED = "RATE_LIMITED"
    STORAGE_QUOTA_EXCEEDED = "STORAGE_QUOTA_EXCEEDED"
    INTERNAL_ERROR = "INTERNAL_ERROR"


class Gcj02Point(BaseModel):
    gcj02_lat: float = Field(..., ge=-90.0, le=90.0)
    gcj02_lng: float = Field(..., ge=-180.0, le=180.0)
    crs: Literal["GCJ-02"] = "GCJ-02"


class CacheMeta(BaseModel):
    cache_hit: bool
    cache_bucket: str
    cached_at: datetime
    ttl_seconds_remaining: int = Field(..., ge=0)
    is_stale: bool


class ErrorDetail(BaseModel):
    code: ErrorCode
    message: str
    retryable: bool
    details: dict[str, Any] | None = None
    request_id: str


class ErrorResponse(BaseModel):
    error: ErrorDetail


class QuotaStatusItem(BaseModel):
    provider: str
    quota_bucket: str
    year_month: str
    call_count: int = Field(..., ge=0)
    hard_limit: int = Field(..., ge=1)
    day_key: str | None = None
    day_call_count: int | None = Field(default=None, ge=0)
    day_hard_limit: int | None = Field(default=None, ge=1)
    circuit_open: bool


class HealthResponse(BaseModel):
    status: Literal["ok", "degraded"]
    sqlite_wal: bool
    llm_configured: bool
    weather_configured: bool
    quotas: list[QuotaStatusItem]
    server_time: datetime


class GeoSearchRequest(BaseModel):
    city: Annotated[str, StringConstraints(strip_whitespace=True, min_length=2, max_length=32)]
    keyword: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=64)]


class GeoCandidate(BaseModel):
    poi_id: str | None = None
    name: str
    address: str
    district: str
    gcj02_lat: float = Field(..., ge=-90.0, le=90.0)
    gcj02_lng: float = Field(..., ge=-180.0, le=180.0)


class GeoSearchResponse(BaseModel):
    city: str
    keyword: str
    cache_hit: bool
    cache: CacheMeta | None = None
    candidates: list[GeoCandidate] = Field(..., max_length=5)
