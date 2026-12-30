"""Tab 1 Travel endpoints: daily briefing, commute comparison, and dual-anchor nearby search.

Aligned verbatim with docs/api-contract.yaml (OpenAPI 3.1.0, v2.2.0).
"""

from __future__ import annotations

import asyncio
import hashlib
import re
import time
from collections import deque
from datetime import datetime, timedelta, timezone
from threading import Lock
from typing import Any

from fastapi import APIRouter, Depends, Query, Request

from app.db.database import Database, SingleFlight, encode_geohash
from app.gateways import GatewayError
from app.gateways.amap import AmapGateway
from app.gateways.holiday import get_holiday_status, get_upcoming_14d_windows
from app.gateways.qweather import CITY_CENTERS_FAST_TABLE, QWeatherGateway, resolve_fast_city_center
from app.schemas.foundation import CacheMeta, DegradationCode, ErrorCode, ErrorResponse, Gcj02Point
from app.schemas.party import TravelMode
from app.schemas.travel_ai import (
    CommuteMode,
    HolidayInfo,
    HourlyWeatherSummary,
    LifeIndexItem,
    MinutelyPrecipBar,
    NearbyCategory,
    NearbyFacilityItem,
    TravelBriefingResponse,
    TravelCommuteOption,
    TravelCommuteRequest,
    TravelCommuteResponse,
    TravelCurrentWeather,
    TravelNearbyRequest,
    TravelNearbyResponse,
    UpcomingWindowItem,
    WeatherAlertItem,
    WeatherAlertSeverity,
)
from app.services.fairness import estimate_walk_seconds, format_opentime_display, haversine_meters

router = APIRouter(prefix="/api/v1/travel", tags=["Travel"])

_BEIJING_TZ = timezone(timedelta(hours=8))

_UUID_V4_RE = re.compile(
    r"^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$",
    re.IGNORECASE,
)

_COMMUTE_COMPARE_TTL_SECONDS = 1800  # 30m (includes traffic/taxi estimates)
_NEARBY_CACHE_TTL_SECONDS = 7 * 86400  # 7d

_NEARBY_TYPECODES: dict[NearbyCategory, str] = {
    NearbyCategory.PARKING: "150900",
    NearbyCategory.PHARMACY_24H: "090601",
    NearbyCategory.EV_CHARGER: "011100",
    NearbyCategory.RESTROOM: "200300",
}

_CITY_CENTERS = CITY_CENTERS_FAST_TABLE

_RATE_LIMITS: dict[str, int] = {
    "briefing": 10,
    "commute": 10,
    "nearby": 6,
}

_VALID_DEGRADATIONS = frozenset(d.value for d in DegradationCode)
_VALID_ALERT_SEVERITIES = frozenset(s.value for s in WeatherAlertSeverity)


class _SlidingWindowRateLimiter:
    """In-memory per-(bucket, subject) 60s sliding-window rate limiter."""

    def __init__(self, window_seconds: float = 60.0, max_buckets: int = 4096) -> None:
        self._window = window_seconds
        self._max_buckets = max_buckets
        self._lock = Lock()
        self._events: dict[tuple[str, str], deque[float]] = {}

    def check(self, bucket: str, subject: str, limit: int) -> None:
        now = time.monotonic()
        cutoff = now - self._window
        key = (bucket, subject)
        with self._lock:
            if len(self._events) > self._max_buckets:
                stale_keys = [
                    k for k, dq in self._events.items() if not dq or dq[-1] <= cutoff
                ]
                for k in stale_keys:
                    self._events.pop(k, None)
            dq = self._events.get(key)
            if dq is None:
                dq = deque()
                self._events[key] = dq
            while dq and dq[0] <= cutoff:
                dq.popleft()
            if len(dq) >= limit:
                raise GatewayError(
                    code=ErrorCode.RATE_LIMITED.value,
                    message="请求过于频繁，请稍后再试",
                    http_status=429,
                    retryable=True,
                )
            dq.append(now)


_rate_limiter = _SlidingWindowRateLimiter()
_commute_singleflight = SingleFlight()


def _extract_client_ip(request: Request) -> str:
    real_ip = request.headers.get("X-Real-IP", "").strip()
    if real_ip:
        return real_ip
    if request.client is not None and request.client.host:
        return request.client.host
    return "unknown"


def _check_rate_limit(request: Request, bucket: str, subject: str, limit: int) -> None:
    _rate_limiter.check(bucket, f"sub:{subject}", limit)
    _rate_limiter.check(f"{bucket}:ip", f"ip:{_extract_client_ip(request)}", limit)


def _now_iso() -> str:
    return datetime.now(timezone.utc).astimezone().isoformat(timespec="seconds")


def _coerce_degradations(codes: list[str]) -> list[DegradationCode]:
    seen: set[str] = set()
    out: list[DegradationCode] = []
    for code in codes:
        if code in _VALID_DEGRADATIONS and code not in seen:
            seen.add(code)
            out.append(DegradationCode(code))
    return out


def _safe_float(value: Any) -> float | None:
    if value is None or isinstance(value, bool):
        return None
    try:
        return float(str(value).strip())
    except (TypeError, ValueError):
        return None


def _safe_int(value: Any) -> int | None:
    parsed = _safe_float(value)
    if parsed is None:
        return None
    return int(round(parsed))


def _resolve_city_center(city: str) -> tuple[float, float] | None:
    return resolve_fast_city_center(city)


def _precip_level(precip_mm: float) -> int:
    if precip_mm <= 0.0:
        return 0
    if precip_mm < 0.5:
        return 1
    if precip_mm < 2.5:
        return 2
    return 3


def require_device_id(request: Request) -> str:
    """Validate mandatory X-Device-Id UUIDv4 header (401 DEVICE_ID_REQUIRED)."""
    raw = request.headers.get("X-Device-Id", "").strip()
    if not raw or not _UUID_V4_RE.fullmatch(raw):
        raise GatewayError(
            code=ErrorCode.DEVICE_ID_REQUIRED.value,
            message="X-Device-Id 必须是合法的 UUIDv4",
            http_status=401,
            retryable=False,
        )
    return raw.lower()


async def require_device_or_organizer(request: Request) -> str:
    """Authenticate nearby search via X-Device-Id (UUIDv4) or X-Organizer-Token."""
    raw_device = request.headers.get("X-Device-Id", "").strip()
    raw_token = request.headers.get("X-Organizer-Token", "").strip()

    if raw_device:
        if _UUID_V4_RE.fullmatch(raw_device):
            return f"dev:{raw_device.lower()}"
        if not raw_token:
            raise GatewayError(
                code=ErrorCode.DEVICE_ID_REQUIRED.value,
                message="X-Device-Id 必须是合法的 UUIDv4",
                http_status=401,
                retryable=False,
            )

    if raw_token:
        db: Database = request.app.state.db
        token_hash = hashlib.sha256(raw_token.encode("utf-8")).hexdigest()
        session = await db.find_session_by_organizer_token_hash(token_hash)
        if session is not None:
            return f"org:{token_hash[:16]}"
        raise GatewayError(
            code=ErrorCode.UNAUTHORIZED_ORGANIZER.value,
            message="组织者凭证无效",
            http_status=401,
            retryable=False,
        )

    raise GatewayError(
        code=ErrorCode.DEVICE_ID_REQUIRED.value,
        message="请提供合法的 X-Device-Id 或 X-Organizer-Token",
        http_status=401,
        retryable=False,
    )


def _merge_cache_meta(metas: list[dict[str, Any]], default_bucket: str = "geohash5") -> CacheMeta:
    if not metas:
        return CacheMeta(
            cache_hit=False,
            cache_bucket=default_bucket,
            cached_at=datetime.fromisoformat(_now_iso()),
            ttl_seconds_remaining=0,
            is_stale=False,
        )
    any_hit = any(bool(m.get("cache_hit")) for m in metas)
    any_stale = any(bool(m.get("is_stale")) for m in metas)
    cached_at_raw = str(metas[0].get("cached_at") or _now_iso())
    ttl_min = min(max(0, int(m.get("ttl_seconds_remaining") or 0)) for m in metas)
    bucket = str(metas[0].get("cache_bucket") or default_bucket)
    return CacheMeta(
        cache_hit=any_hit,
        cache_bucket=bucket,
        cached_at=datetime.fromisoformat(cached_at_raw),
        ttl_seconds_remaining=ttl_min,
        is_stale=any_stale,
    )


@router.get(
    "/briefing",
    operation_id="getTravelBriefing",
    response_model=TravelBriefingResponse,
    responses={
        401: {"model": ErrorResponse},
        422: {"model": ErrorResponse},
        429: {"model": ErrorResponse},
    },
)
async def get_travel_briefing(
    request: Request,
    city: str = Query(..., min_length=2, max_length=32),
    gcj02_lat: float | None = Query(default=None, ge=-90.0, le=90.0),
    gcj02_lng: float | None = Query(default=None, ge=-180.0, le=180.0),
    device_id: str = Depends(require_device_id),
) -> TravelBriefingResponse:
    """Compact daily travel briefing combining offline holiday capsule + cached QWeather."""
    _check_rate_limit(request, "briefing", device_id, _RATE_LIMITS["briefing"])

    if (gcj02_lat is None) != (gcj02_lng is None):
        raise GatewayError(
            code=ErrorCode.VALIDATION_ERROR.value,
            message="gcj02_lat 与 gcj02_lng 必须成对传入",
            http_status=422,
            retryable=False,
        )

    today = datetime.now(_BEIJING_TZ).date()
    degradations: list[str] = []
    holiday_dict, holiday_degs = get_holiday_status(today)
    degradations.extend(holiday_degs)
    holiday = HolidayInfo.model_validate(holiday_dict) if holiday_dict else None
    upcoming_windows = [
        UpcomingWindowItem.model_validate(item) for item in get_upcoming_14d_windows(today)
    ]

    qweather: QWeatherGateway = request.app.state.qweather_gateway
    coords: tuple[float, float] | None
    if gcj02_lat is not None and gcj02_lng is not None:
        coords = (gcj02_lat, gcj02_lng)
    else:
        coords, lookup_degs = await qweather.lookup_city_center(city)
        degradations.extend(lookup_degs)

    alerts: list[WeatherAlertItem] = []
    current: TravelCurrentWeather | None = None
    minutely_summary: str | None = None
    minutely_bars: list[MinutelyPrecipBar] = []
    hourly_summary: HourlyWeatherSummary | None = None
    indices: list[LifeIndexItem] = []
    metas: list[dict[str, Any]] = []

    if coords is None:
        if not any(
            d in degradations
            for d in (
                DegradationCode.WEATHER_QUOTA_CIRCUIT_OPEN.value,
                DegradationCode.WEATHER_UNAVAILABLE_SKIPPED.value,
            )
        ):
            degradations.append(DegradationCode.WEATHER_UNAVAILABLE_SKIPPED.value)
    else:
        lat, lng = coords

        now_payload, now_meta, now_degs = await qweather.get_now(lat=lat, lng=lng, city=city)
        metas.append(now_meta)
        degradations.extend(now_degs)
        if isinstance(now_payload, dict) and isinstance(now_payload.get("now"), dict):
            now_obj = now_payload["now"]
            temp_c = _safe_float(now_obj.get("temp"))
            if temp_c is not None:
                humidity = _safe_int(now_obj.get("humidity"))
                if humidity is not None:
                    humidity = max(0, min(100, humidity))
                current = TravelCurrentWeather(
                    temp_c=temp_c,
                    feels_like_c=_safe_float(now_obj.get("feelsLike")),
                    text=str(now_obj.get("text") or "未知").strip(),
                    icon_code=str(now_obj.get("icon")).strip()
                    if now_obj.get("icon") is not None
                    else None,
                    precip_mm=max(0.0, _safe_float(now_obj.get("precip")) or 0.0),
                    humidity_percent=humidity,
                    wind_dir=str(now_obj.get("windDir")).strip()
                    if now_obj.get("windDir")
                    else None,
                    wind_scale=str(now_obj.get("windScale")).strip()
                    if now_obj.get("windScale")
                    else None,
                )

        # Avoid hammering QWeather if shared quota bucket already tripped.
        quota_tripped = DegradationCode.WEATHER_QUOTA_CIRCUIT_OPEN.value in now_degs
        if not quota_tripped:
            (
                (raw_alerts, alert_meta, alert_degs),
                (min_payload, min_meta, min_degs),
                (idx_payload, idx_meta, idx_degs),
                (hourly_payload, hourly_meta, hourly_degs),
            ) = await asyncio.gather(
                qweather.get_alerts(lat=lat, lng=lng, city=city),
                qweather.get_minutely_5m(lat=lat, lng=lng, city=city),
                qweather.get_indices_1d(lat=lat, lng=lng, city=city),
                qweather.get_hourly(lat=lat, lng=lng, hours=24, city=city),
            )

            metas.append(alert_meta)
            degradations.extend(alert_degs)
            for item in raw_alerts:
                sev_raw = str(item.get("severity") or "UNKNOWN")
                sev = WeatherAlertSeverity(
                    sev_raw if sev_raw in _VALID_ALERT_SEVERITIES else "UNKNOWN"
                )
                alerts.append(
                    WeatherAlertItem(
                        alert_id=str(item.get("alert_id") or "alert_0"),
                        title=str(item.get("title") or "天气预警"),
                        severity=sev,
                        type_name=item.get("type_name"),
                        text=str(item.get("text") or item.get("title") or "天气预警"),
                        issued_at=item.get("issued_at"),
                        expires_at=item.get("expires_at"),
                    )
                )

            metas.append(min_meta)
            degradations.extend(min_degs)
            if isinstance(min_payload, dict):
                summary_raw = str(min_payload.get("summary") or "").strip()
                minutely_summary = summary_raw or None
                raw_bars = min_payload.get("minutely")
                if isinstance(raw_bars, list):
                    for bar in raw_bars[:24]:
                        if not isinstance(bar, dict) or not bar.get("fxTime"):
                            continue
                        precip = max(0.0, _safe_float(bar.get("precip")) or 0.0)
                        try:
                            minutely_bars.append(
                                MinutelyPrecipBar(
                                    fx_time=bar["fxTime"],
                                    precip_mm=precip,
                                    level=_precip_level(precip),
                                )
                            )
                        except Exception:
                            continue

            metas.append(idx_meta)
            degradations.extend(idx_degs)
            if isinstance(idx_payload, dict) and isinstance(idx_payload.get("daily"), list):
                for entry in idx_payload["daily"]:
                    if not isinstance(entry, dict):
                        continue
                    code = str(entry.get("type") or "").strip()
                    name = str(entry.get("name") or "").strip()
                    category = str(entry.get("category") or "").strip()
                    if not (code and name and category):
                        continue
                    text_val = str(entry.get("text") or "").strip() or None
                    indices.append(
                        LifeIndexItem(
                            type_code=code,
                            name=name,
                            category=category,
                            text=text_val,
                        )
                    )

            metas.append(hourly_meta)
            degradations.extend(hourly_degs)
            hourly_summary = _summarize_next_12h_hourly(hourly_payload)

    action_headline: str | None = None
    if alerts:
        action_headline = alerts[0].title
    elif minutely_summary and any(b.precip_mm > 0 for b in minutely_bars):
        action_headline = f"{minutely_summary} · 建议带伞"
    elif current is not None:
        action_headline = f"当前{current.text} {current.temp_c:g}°C"

    return TravelBriefingResponse(
        city=city.strip(),
        query_date=today,
        holiday=holiday,
        upcoming_windows=upcoming_windows,
        alerts=alerts,
        current=current,
        action_headline=action_headline,
        minutely_summary=minutely_summary,
        minutely_bars=minutely_bars,
        hourly_summary=hourly_summary,
        aqi=None,
        sunset_time=None,
        indices=indices,
        cache=_merge_cache_meta(metas, default_bucket="geohash5"),
        degradations=_coerce_degradations(degradations),
    )


def _summarize_next_12h_hourly(payload: dict[str, Any] | None) -> HourlyWeatherSummary | None:
    if not isinstance(payload, dict):
        return None
    raw_hours = payload.get("hourly")
    if not isinstance(raw_hours, list) or not raw_hours:
        return None

    temps: list[float] = []
    rain_hours = 0
    first_rain_time: str | None = None
    for entry in raw_hours[:12]:
        if not isinstance(entry, dict):
            continue
        temp_val = _safe_float(entry.get("temp"))
        if temp_val is not None:
            temps.append(temp_val)
        precip_val = _safe_float(entry.get("precip")) or 0.0
        text_val = str(entry.get("text") or "")
        is_rainy = precip_val > 0.0 or ("雨" in text_val) or ("雪" in text_val)
        if is_rainy:
            rain_hours += 1
            if first_rain_time is None:
                fx_raw = str(entry.get("fxTime") or "").strip()
                m = re.search(r"T(\d{2}:\d{2})", fx_raw)
                if m:
                    first_rain_time = m.group(1)

    if not temps:
        return None

    min_t = min(temps)
    max_t = max(temps)
    swing = round(max(0.0, max_t - min_t), 1)
    parts = [f"未来12小时 {min_t:g}~{max_t:g}°C"]
    if rain_hours > 0:
        if first_rain_time:
            parts.append(f"{first_rain_time}起有降水")
        else:
            parts.append("局部有降水")
    elif swing >= 6.0:
        parts.append(f"温差约{swing:g}°C")
    return HourlyWeatherSummary(
        min_temp_c=min_t,
        max_temp_c=max_t,
        temp_swing_c=swing,
        rain_hours_count=rain_hours,
        first_rain_time=first_rain_time,
        summary_text=" · ".join(parts),
    )


def _estimate_taxi_yuan(distance_meters: int, transit_taxi_cost: float | None = None) -> int:
    if transit_taxi_cost is not None and transit_taxi_cost > 0:
        return int(round(transit_taxi_cost))
    base = 11.0
    extra_km = max(0.0, (distance_meters - 3000) / 1000.0)
    return max(11, int(round(base + extra_km * 2.5)))


def _choose_recommended(
    options: list[TravelCommuteOption],
    prefer_mode: TravelMode | None,
) -> tuple[TravelCommuteOption, list[TravelCommuteOption]]:
    if prefer_mode is not None:
        prefer_val = prefer_mode.value
        for idx, opt in enumerate(options):
            if opt.mode.value == prefer_val:
                rec = opt.model_copy(update={"recommended_reason": f"符合你的{opt.label}偏好"})
                alts = [o for i, o in enumerate(options) if i != idx][:2]
                return rec, alts

    ranked = sorted(
        options,
        key=lambda o: (
            o.duration_minutes,
            o.cost_yuan if o.cost_yuan is not None else 999,
        ),
    )
    best = ranked[0]
    reason = "耗时最短，综合性价比高"
    if best.mode == CommuteMode.TRANSIT:
        reason = "经济省心，避开路面拥堵"
    elif best.mode == CommuteMode.BICYCLING:
        reason = "短途灵活，骑行更快更省钱"
    elif best.mode == CommuteMode.WALKING:
        reason = "距离较近，步行直达最轻松"
    rec = best.model_copy(update={"recommended_reason": reason})
    alts = [o for o in options if o.mode != best.mode][:2]
    return rec, alts


@router.post(
    "/commute",
    operation_id="compareCommuteOptions",
    response_model=TravelCommuteResponse,
    responses={
        401: {"model": ErrorResponse},
        422: {"model": ErrorResponse},
        429: {"model": ErrorResponse},
        503: {"model": ErrorResponse},
    },
)
async def compare_commute_options(
    req: TravelCommuteRequest,
    request: Request,
    device_id: str = Depends(require_device_id),
) -> TravelCommuteResponse:
    """Compare same-city commute options returning 1 recommended + up to 2 compact alternatives."""
    _check_rate_limit(request, "commute", device_id, _RATE_LIMITS["commute"])

    db: Database = request.app.state.db
    amap: AmapGateway = request.app.state.amap_gateway
    o_lat, o_lng = req.origin.gcj02_lat, req.origin.gcj02_lng
    d_lat, d_lng = req.destination.gcj02_lat, req.destination.gcj02_lng
    orig_gh6 = encode_geohash(o_lat, o_lng, precision=6)
    dest_gh6 = encode_geohash(d_lat, d_lng, precision=6)
    cache_key = f"{req.city.strip()}:{orig_gh6}:{dest_gh6}:COMPARE"

    def _response_from_cached(
        summary_blob: dict[str, Any],
        *,
        cached_at: str | None,
        ttl_remaining: int,
        is_stale: bool,
        extra_degs: list[str] | None = None,
    ) -> TravelCommuteResponse | None:
        try:
            raw_degs = list(summary_blob.get("degradations") or [])
            if extra_degs:
                raw_degs.extend(extra_degs)
            raw_options = summary_blob.get("options")
            if isinstance(raw_options, list) and raw_options:
                parsed_options = [TravelCommuteOption.model_validate(o) for o in raw_options]
                recommended, alternatives = _choose_recommended(parsed_options, req.prefer_mode)
            else:
                # Backward compatibility for legacy cached entries without raw `options`.
                recommended = TravelCommuteOption.model_validate(summary_blob["recommended"])
                alternatives = [
                    TravelCommuteOption.model_validate(a)
                    for a in (summary_blob.get("alternatives") or [])[:2]
                ]
            return TravelCommuteResponse(
                city=req.city.strip(),
                origin=req.origin,
                destination=req.destination,
                recommended=recommended,
                alternatives=alternatives,
                cache=CacheMeta(
                    cache_hit=True,
                    cache_bucket="commute_grid",
                    cached_at=datetime.fromisoformat(cached_at or _now_iso()),
                    ttl_seconds_remaining=0 if is_stale else ttl_remaining,
                    is_stale=is_stale,
                ),
                degradations=_coerce_degradations(raw_degs),
            )
        except Exception:
            return None

    cached = await db.get_commute_cache(cache_key, allow_stale=False)
    if cached.hit and isinstance(cached.value, dict) and isinstance(cached.value.get("summary"), dict):
        hit_resp = _response_from_cached(
            cached.value["summary"],
            cached_at=cached.updated_at,
            ttl_remaining=cached.ttl_seconds_remaining,
            is_stale=False,
        )
        if hit_resp is not None:
            return hit_resp

    dest_label = (req.destination_name or "").strip() or "目的地"
    nav_uri = amap.build_nav_uri(dest_label, d_lat, d_lng)

    async def _fetch_commute_bundle() -> tuple[dict[str, Any], str, int, bool, bool]:
        recheck = await db.get_commute_cache(cache_key, allow_stale=False)
        if recheck.hit and isinstance(recheck.value, dict) and isinstance(recheck.value.get("summary"), dict):
            return (
                recheck.value["summary"],
                recheck.updated_at or _now_iso(),
                recheck.ttl_seconds_remaining,
                False,
                True,
            )

        degradations: list[str] = []
        quota_exceeded = False

        # Strictly use distance_type=1 (driving) and distance_type=3 (walking), NEVER type=2.
        raw_drive, raw_walk, raw_transit, raw_bike = await asyncio.gather(
            amap.measure_distance(
                origins=[(o_lat, o_lng)],
                destination=(d_lat, d_lng),
                distance_type=1,
                priority=0,
            ),
            amap.measure_distance(
                origins=[(o_lat, o_lng)],
                destination=(d_lat, d_lng),
                distance_type=3,
                priority=0,
            ),
            amap.plan_transit((o_lat, o_lng), (d_lat, d_lng), req.city, priority=0),
            amap.plan_bicycling((o_lat, o_lng), (d_lat, d_lng), priority=0),
            return_exceptions=True,
        )
        for item in (raw_drive, raw_walk, raw_transit, raw_bike):
            if isinstance(item, BaseException) and not isinstance(item, Exception):
                raise item

        drive_res: tuple[int, int] | None = None
        if isinstance(raw_drive, GatewayError):
            if raw_drive.code == ErrorCode.AMAP_QUOTA_EXCEEDED.value:
                quota_exceeded = True
                degradations.append(DegradationCode.AMAP_QUOTA_CIRCUIT_OPEN.value)
        elif isinstance(raw_drive, list) and raw_drive:
            drive_res = (
                int(raw_drive[0]["duration_seconds"]),
                int(raw_drive[0]["distance_meters"]),
            )

        walk_res: tuple[int, int] | None = None
        if isinstance(raw_walk, GatewayError):
            if raw_walk.code == ErrorCode.AMAP_QUOTA_EXCEEDED.value:
                quota_exceeded = True
                degradations.append(DegradationCode.AMAP_QUOTA_CIRCUIT_OPEN.value)
        elif isinstance(raw_walk, list) and raw_walk:
            walk_res = (
                int(raw_walk[0]["duration_seconds"]),
                int(raw_walk[0]["distance_meters"]),
            )

        transit_info = raw_transit if isinstance(raw_transit, dict) else None
        if isinstance(raw_transit, GatewayError) and raw_transit.code == ErrorCode.AMAP_QUOTA_EXCEEDED.value:
            quota_exceeded = True
            degradations.append(DegradationCode.AMAP_QUOTA_CIRCUIT_OPEN.value)

        bike_info = raw_bike if isinstance(raw_bike, dict) else None
        if isinstance(raw_bike, GatewayError) and raw_bike.code == ErrorCode.AMAP_QUOTA_EXCEEDED.value:
            quota_exceeded = True
            degradations.append(DegradationCode.AMAP_QUOTA_CIRCUIT_OPEN.value)

        options: list[TravelCommuteOption] = []
        if transit_info and transit_info.get("duration_seconds", 0) > 0:
            t_dur_min = max(1, int(round(int(transit_info["duration_seconds"]) / 60.0)))
            t_dist_m = max(0, int(transit_info.get("distance_meters") or 0))
            t_cost_raw = transit_info.get("estimate_cost_yuan")
            t_cost = int(round(t_cost_raw)) if t_cost_raw is not None and t_cost_raw >= 0 else None
            t_summary = str(transit_info.get("summary") or "公共交通可达")
            line_names = [s.strip() for s in t_summary.split("→") if s.strip()] if transit_info.get("summary") else []
            t_walk_m = int(transit_info.get("walking_distance_meters") or 0)
            options.append(
                TravelCommuteOption(
                    mode=CommuteMode.TRANSIT,
                    label="地铁公交",
                    duration_minutes=t_dur_min,
                    distance_meters=t_dist_m,
                    cost_yuan=t_cost,
                    cost_display=f"¥{t_cost}" if t_cost is not None else "价格待定",
                    summary=t_summary,
                    line_names=line_names,
                    transfer_count=max(0, len(line_names) - 1) if line_names else None,
                    walk_seconds=int(round(t_walk_m / 1.2)) if t_walk_m > 0 else None,
                    amap_nav_uri=nav_uri,
                )
            )
        else:
            degradations.append(DegradationCode.AMAP_TRANSIT_UNAVAILABLE.value)

        if drive_res is not None:
            d_sec, d_dist_m = drive_res
            d_dur_min = max(1, int(round(d_sec / 60.0)))
            taxi_yuan = _estimate_taxi_yuan(
                d_dist_m,
                transit_info.get("taxi_cost_yuan") if isinstance(transit_info, dict) else None,
            )
            options.append(
                TravelCommuteOption(
                    mode=CommuteMode.TAXI,
                    label="打车",
                    duration_minutes=d_dur_min,
                    distance_meters=d_dist_m,
                    cost_yuan=taxi_yuan,
                    cost_display=f"约 ¥{taxi_yuan}",
                    summary=f"约 {d_dist_m / 1000.0:.1f} km · 门到门直达",
                    line_names=[],
                    amap_nav_uri=nav_uri,
                )
            )
            options.append(
                TravelCommuteOption(
                    mode=CommuteMode.DRIVING,
                    label="自驾",
                    duration_minutes=d_dur_min,
                    distance_meters=d_dist_m,
                    cost_yuan=None,
                    cost_display="视油费停车",
                    summary=f"约 {d_dist_m / 1000.0:.1f} km · 驾车路线",
                    line_names=[],
                    amap_nav_uri=nav_uri,
                )
            )

        if bike_info and bike_info.get("duration_seconds", 0) > 0:
            b_dur_min = max(1, int(round(int(bike_info["duration_seconds"]) / 60.0)))
            b_dist_m = max(0, int(bike_info.get("distance_meters") or 0))
            options.append(
                TravelCommuteOption(
                    mode=CommuteMode.BICYCLING,
                    label="骑行",
                    duration_minutes=b_dur_min,
                    distance_meters=b_dist_m,
                    cost_yuan=0,
                    cost_display="免费/¥1.5",
                    summary=f"约 {b_dist_m / 1000.0:.1f} km · 骑行路线",
                    line_names=[],
                    amap_nav_uri=nav_uri,
                )
            )
        else:
            degradations.append(DegradationCode.AMAP_BICYCLING_UNAVAILABLE.value)

        if walk_res is not None:
            w_sec, w_dist_m = walk_res
            if w_dist_m <= 3000 or not options:
                options.append(
                    TravelCommuteOption(
                        mode=CommuteMode.WALKING,
                        label="步行",
                        duration_minutes=max(1, int(round(w_sec / 60.0))),
                        distance_meters=w_dist_m,
                        cost_yuan=0,
                        cost_display="免费",
                        summary=f"约 {w_dist_m / 1000.0:.1f} km · 步行直达",
                        line_names=[],
                        walk_seconds=max(0, w_sec),
                        amap_nav_uri=nav_uri,
                    )
                )

        if not options:
            stale = await db.get_commute_cache(cache_key, allow_stale=True)
            if stale.hit and isinstance(stale.value, dict) and isinstance(stale.value.get("summary"), dict):
                stale_blob = dict(stale.value["summary"])
                stale_degs = list(stale_blob.get("degradations") or [])
                if quota_exceeded:
                    stale_degs.append(DegradationCode.AMAP_QUOTA_CIRCUIT_OPEN.value)
                stale_degs.append(DegradationCode.STALE_CACHE_FALLBACK.value)
                stale_blob["degradations"] = stale_degs
                return stale_blob, stale.updated_at or _now_iso(), 0, True, True
            if quota_exceeded:
                raise GatewayError(
                    code=ErrorCode.AMAP_QUOTA_EXCEEDED.value,
                    message="高德路径测距额度已达安全上限，请稍后再试",
                    http_status=503,
                    retryable=False,
                )
            raise GatewayError(
                code=ErrorCode.AMAP_DIRECTION_FAILED.value,
                message="暂时无法获取两地出行方案",
                http_status=502,
                retryable=True,
            )

        default_rec, default_alts = _choose_recommended(options, None)
        unique_degs = _coerce_degradations(degradations)
        summary_payload = {
            "options": [o.model_dump(mode="json") for o in options],
            "recommended": default_rec.model_dump(mode="json"),
            "alternatives": [a.model_dump(mode="json") for a in default_alts],
            "degradations": [d.value for d in unique_degs],
        }
        cached_at_iso, _ = await db.set_commute_cache(
            cache_key=cache_key,
            commute_mode=default_rec.mode.value,
            duration_seconds=default_rec.duration_minutes * 60,
            distance_meters=default_rec.distance_meters,
            estimate_cost_yuan=float(default_rec.cost_yuan) if default_rec.cost_yuan is not None else None,
            summary=summary_payload,
            ttl_seconds=_COMMUTE_COMPARE_TTL_SECONDS,
        )
        return summary_payload, cached_at_iso, _COMMUTE_COMPARE_TTL_SECONDS, False, False

    summary_blob, cached_at_iso, ttl_remaining, is_stale, is_cache_hit = (
        await _commute_singleflight.do(cache_key, _fetch_commute_bundle)
    )
    resp = _response_from_cached(
        summary_blob,
        cached_at=cached_at_iso,
        ttl_remaining=ttl_remaining,
        is_stale=is_stale,
    )
    if resp is None:
        raise GatewayError(
            code=ErrorCode.AMAP_DIRECTION_FAILED.value,
            message="暂时无法获取两地出行方案",
            http_status=502,
            retryable=True,
        )
    if not is_cache_hit:
        return resp.model_copy(
            update={"cache": resp.cache.model_copy(update={"cache_hit": False})}
        )
    return resp


@router.post(
    "/nearby",
    operation_id="searchNearbyFacilities",
    response_model=TravelNearbyResponse,
    responses={
        401: {"model": ErrorResponse},
        422: {"model": ErrorResponse},
        429: {"model": ErrorResponse},
        503: {"model": ErrorResponse},
    },
)
async def search_nearby_facilities(
    req: TravelNearbyRequest,
    request: Request,
    subject: str = Depends(require_device_or_organizer),
) -> TravelNearbyResponse:
    """Dual-anchor nearby facility search cached by geohash6 + category (7d TTL)."""
    _check_rate_limit(request, "nearby", subject, _RATE_LIMITS["nearby"])

    db: Database = request.app.state.db
    amap: AmapGateway = request.app.state.amap_gateway
    lat, lng = req.anchor.gcj02_lat, req.anchor.gcj02_lng
    gh6 = encode_geohash(lat, lng, precision=6)
    cache_key = f"{req.city.strip()}:{gh6}:{req.category.value}:{req.radius_meters}"

    cached = await db.get_nearby_cache(cache_key, allow_stale=False)
    if cached.hit and isinstance(cached.value, list):
        items = [NearbyFacilityItem.model_validate(item) for item in cached.value[: req.limit]]
        return TravelNearbyResponse(
            anchor_type=req.anchor_type,
            anchor_name=req.anchor_name,
            anchor=req.anchor,
            category=req.category,
            items=items,
            cache=CacheMeta(
                cache_hit=True,
                cache_bucket="geohash6",
                cached_at=datetime.fromisoformat(cached.updated_at or _now_iso()),
                ttl_seconds_remaining=cached.ttl_seconds_remaining,
                is_stale=False,
            ),
            degradations=[],
        )

    typecode = _NEARBY_TYPECODES[req.category]
    try:
        raw_pois = await amap.search_around(
            city=req.city,
            gcj02_lat=lat,
            gcj02_lng=lng,
            types=typecode,
            radius=req.radius_meters,
            page_size=10,
            priority=0,
        )
    except GatewayError as exc:
        stale = await db.get_nearby_cache(cache_key, allow_stale=True)
        if stale.hit and isinstance(stale.value, list):
            degs = [DegradationCode.STALE_CACHE_FALLBACK]
            if exc.code == ErrorCode.AMAP_QUOTA_EXCEEDED.value:
                degs.insert(0, DegradationCode.AMAP_QUOTA_CIRCUIT_OPEN)
            else:
                degs.insert(0, DegradationCode.AMAP_NEARBY_UNAVAILABLE)
            return TravelNearbyResponse(
                anchor_type=req.anchor_type,
                anchor_name=req.anchor_name,
                anchor=req.anchor,
                category=req.category,
                items=[NearbyFacilityItem.model_validate(item) for item in stale.value[: req.limit]],
                cache=CacheMeta(
                    cache_hit=True,
                    cache_bucket="geohash6",
                    cached_at=datetime.fromisoformat(stale.updated_at or _now_iso()),
                    ttl_seconds_remaining=0,
                    is_stale=True,
                ),
                degradations=degs,
            )
        if exc.code == ErrorCode.AMAP_QUOTA_EXCEEDED.value:
            raise
        return TravelNearbyResponse(
            anchor_type=req.anchor_type,
            anchor_name=req.anchor_name,
            anchor=req.anchor,
            category=req.category,
            items=[],
            cache=CacheMeta(
                cache_hit=False,
                cache_bucket="geohash6",
                cached_at=datetime.fromisoformat(_now_iso()),
                ttl_seconds_remaining=0,
                is_stale=False,
            ),
            degradations=[DegradationCode.AMAP_NEARBY_UNAVAILABLE],
        )

    facilities: list[NearbyFacilityItem] = []
    for p in raw_pois:
        p_lat = float(p["gcj02_lat"])
        p_lng = float(p["gcj02_lng"])
        dist_m = max(0, int(round(haversine_meters(lat, lng, p_lat, p_lng))))
        walk_s = max(0, int(estimate_walk_seconds(lat, lng, p_lat, p_lng)))
        name = str(p.get("name") or "").strip()
        if not name or not p.get("poi_id"):
            continue
        opentime_raw = p.get("opentime_raw")
        facilities.append(
            NearbyFacilityItem(
                poi_id=str(p["poi_id"]),
                name=name,
                address=str(p.get("address") or "").strip() or name,
                location=Gcj02Point(gcj02_lat=p_lat, gcj02_lng=p_lng),
                distance_meters=dist_m,
                walk_seconds=walk_s,
                opentime_raw=opentime_raw,
                opentime_display=format_opentime_display(opentime_raw),
                tel=p.get("tel"),
                parking_spaces_display=None,
                amap_nav_uri=amap.build_nav_uri(name, p_lat, p_lng),
            )
        )

    if req.category == NearbyCategory.PHARMACY_24H:
        facilities.sort(
            key=lambda item: (
                0 if ("24" in item.name or "24" in (item.opentime_raw or "")) else 1,
                item.distance_meters,
            )
        )
    else:
        facilities.sort(key=lambda item: item.distance_meters)

    serialized = [item.model_dump(mode="json") for item in facilities[:10]]
    cached_at_iso, _ = await db.set_nearby_cache(
        cache_key=cache_key,
        category=req.category.value,
        items=serialized,
        ttl_seconds=_NEARBY_CACHE_TTL_SECONDS,
    )

    return TravelNearbyResponse(
        anchor_type=req.anchor_type,
        anchor_name=req.anchor_name,
        anchor=req.anchor,
        category=req.category,
        items=facilities[: req.limit],
        cache=CacheMeta(
            cache_hit=False,
            cache_bucket="geohash6",
            cached_at=datetime.fromisoformat(cached_at_iso),
            ttl_seconds_remaining=_NEARBY_CACHE_TTL_SECONDS,
            is_stale=False,
        ),
        degradations=[],
    )
