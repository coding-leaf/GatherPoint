"""QWeather gateway with dedicated API host, shared quota fuse, and tiered caching."""

from __future__ import annotations

import logging
import re
from datetime import datetime, timezone
from typing import Any

import httpx

from app.config import Settings
from app.db.database import CacheLookupResult, Database, SingleFlight, encode_geohash

logger = logging.getLogger(__name__)

TTL_SECONDS: dict[str, int] = {
    "NOW": 900,           # 15m
    "MINUTELY_5M": 900,   # 15m
    "ALERT": 1200,        # 20m
    "HOURLY_24H": 7200,   # 2h
    "HOURLY_72H": 7200,   # 2h
    "DAILY_7D": 7200,     # 2h
    "INDICES_1D": 21600,  # 6h
}

_INT_RE = re.compile(r"\d+")


def _now_iso() -> str:
    return datetime.now(timezone.utc).astimezone().isoformat(timespec="seconds")


def _clean_host(host: str) -> str:
    cleaned = host.strip()
    if cleaned.startswith("https://"):
        cleaned = cleaned[len("https://") :]
    elif cleaned.startswith("http://"):
        cleaned = cleaned[len("http://") :]
    return cleaned.rstrip("/")


def _build_cache_meta(
    cache_hit: bool,
    cache_bucket: str,
    cached_at: str | None,
    ttl_seconds_remaining: int,
    is_stale: bool,
) -> dict[str, Any]:
    return {
        "cache_hit": cache_hit,
        "cache_bucket": cache_bucket,
        "cached_at": cached_at or _now_iso(),
        "ttl_seconds_remaining": max(0, int(ttl_seconds_remaining)),
        "is_stale": is_stale,
    }


def _safe_float(value: Any) -> float | None:
    if value is None or isinstance(value, bool):
        return None
    try:
        return float(str(value).strip())
    except (TypeError, ValueError):
        return None


def _max_wind_scale(wind_scale: str | None) -> int | None:
    if not wind_scale:
        return None
    nums = [int(n) for n in _INT_RE.findall(str(wind_scale))]
    return max(nums) if nums else None


def is_rainy_or_extreme(
    icon: str | None,
    temp_c: float | None,
    wind_scale: str | None,
) -> bool:
    """Return True when weather triggers indoor-first filtering (architecture §4.3)."""
    if icon is not None:
        match = _INT_RE.search(str(icon))
        if match:
            code = int(match.group(0))
            if (300 <= code <= 399) or (400 <= code <= 499) or (507 <= code <= 515):
                return True
    if temp_c is not None and (temp_c >= 36.0 or temp_c <= 0.0):
        return True
    max_wind = _max_wind_scale(wind_scale)
    if max_wind is not None and max_wind >= 6:
        return True
    return False


def _map_alert_severity(raw: str | None) -> str:
    if not raw:
        return "UNKNOWN"
    val = str(raw).strip().lower()
    if val in ("extreme", "red", "红", "红色"):
        return "EXTREME"
    if val in ("severe", "orange", "橙", "橙色"):
        return "SEVERE"
    if val in ("moderate", "yellow", "黄", "黄色"):
        return "MODERATE"
    if val in ("minor", "blue", "蓝", "蓝色", "white", "白色"):
        return "MINOR"
    return "UNKNOWN"


class QWeatherGateway:
    """Unified QWeather gateway sharing a single qweather:weather hard-fuse quota bucket."""

    def __init__(
        self,
        settings: Settings,
        db: Database,
        client: httpx.AsyncClient | None = None,
    ) -> None:
        self.settings = settings
        self.db = db
        self._host = _clean_host(settings.qweather_api_host)
        self._owns_client = client is None
        self._client: httpx.AsyncClient | None = client
        self._singleflight = SingleFlight()
        # Cached preference once confirmed: "v1" (/weatheralert/v1/current) or "v7" (/v7/warning/now)
        self._alert_path_mode: str = "v1"

    def _get_client(self) -> httpx.AsyncClient:
        if self._client is None:
            self._client = httpx.AsyncClient(timeout=httpx.Timeout(10.0, connect=5.0))
        return self._client

    async def close(self) -> None:
        if self._owns_client and self._client is not None:
            await self._client.aclose()
            self._client = None

    @property
    def is_configured(self) -> bool:
        return bool(self._host and self.settings.qweather_api_key.strip())

    def _headers(self) -> dict[str, str]:
        return {
            "X-QW-Api-Key": self.settings.qweather_api_key,
            "Accept-Encoding": "gzip",
        }

    def _cache_key(
        self,
        endpoint_kind: str,
        city: str,
        lat: float,
        lng: float,
        window_key: str = "default",
    ) -> str:
        gh5 = encode_geohash(lat, lng, precision=5)
        return f"{endpoint_kind}:{city.strip()}:{gh5}:{window_key}"

    async def _reserve_weather_quota(self) -> bool:
        res = await self.db.check_and_increment_quota(
            provider="qweather",
            quota_bucket="weather",
            daily_limit=self.settings.qweather_daily_limit,
            monthly_limit=self.settings.qweather_monthly_limit,
        )
        return res.allowed

    async def _request_json(self, path: str, params: dict[str, Any] | None = None) -> tuple[int, dict[str, Any] | None]:
        url = f"https://{self._host}{path}"
        try:
            resp = await self._get_client().get(url, params=params, headers=self._headers())
        except httpx.HTTPError as exc:
            logger.warning("QWeather request failed path=%s error=%s", path, type(exc).__name__)
            return 0, None
        if resp.status_code != 200:
            logger.warning("QWeather HTTP error path=%s status=%d", path, resp.status_code)
            return resp.status_code, None
        try:
            data = resp.json()
        except ValueError:
            return resp.status_code, None
        return resp.status_code, data if isinstance(data, dict) else None

    def _stale_result(
        self,
        stale: CacheLookupResult,
        degradations: list[str],
    ) -> tuple[dict[str, Any] | None, dict[str, Any], list[str]]:
        value = stale.value if isinstance(stale.value, dict) else None
        meta = _build_cache_meta(
            cache_hit=True,
            cache_bucket="geohash5",
            cached_at=stale.updated_at,
            ttl_seconds_remaining=0,
            is_stale=True,
        )
        return value, meta, degradations

    async def _cached_fetch(
        self,
        endpoint_kind: str,
        city: str,
        lat: float,
        lng: float,
        path: str,
        params: dict[str, Any] | None,
        unavailable_code: str = "WEATHER_UNAVAILABLE_SKIPPED",
        window_key: str = "default",
    ) -> tuple[dict[str, Any] | None, dict[str, Any], list[str]]:
        ttl_seconds = TTL_SECONDS[endpoint_kind]
        cache_key = self._cache_key(endpoint_kind, city, lat, lng, window_key)

        cached = await self.db.get_weather_cache(cache_key, allow_stale=False)
        if cached.hit and isinstance(cached.value, dict):
            meta = _build_cache_meta(
                cache_hit=True,
                cache_bucket="geohash5",
                cached_at=cached.updated_at,
                ttl_seconds_remaining=cached.ttl_seconds_remaining,
                is_stale=False,
            )
            return cached.value, meta, []

        if not self.is_configured:
            stale = await self.db.get_weather_cache(cache_key, allow_stale=True)
            if stale.hit and isinstance(stale.value, dict):
                return self._stale_result(stale, [unavailable_code, "STALE_CACHE_FALLBACK"])
            return None, _build_cache_meta(False, "geohash5", None, 0, False), [unavailable_code]

        async def _fetch() -> tuple[dict[str, Any] | None, dict[str, Any], list[str]]:
            recheck = await self.db.get_weather_cache(cache_key, allow_stale=False)
            if recheck.hit and isinstance(recheck.value, dict):
                meta = _build_cache_meta(
                    cache_hit=True,
                    cache_bucket="geohash5",
                    cached_at=recheck.updated_at,
                    ttl_seconds_remaining=recheck.ttl_seconds_remaining,
                    is_stale=False,
                )
                return recheck.value, meta, []

            allowed = await self._reserve_weather_quota()
            if not allowed:
                stale = await self.db.get_weather_cache(cache_key, allow_stale=True)
                if stale.hit and isinstance(stale.value, dict):
                    return self._stale_result(
                        stale,
                        ["WEATHER_QUOTA_CIRCUIT_OPEN", "STALE_CACHE_FALLBACK"],
                    )
                return (
                    None,
                    _build_cache_meta(False, "geohash5", None, 0, False),
                    ["WEATHER_QUOTA_CIRCUIT_OPEN"],
                )

            status, payload = await self._request_json(path, params)
            if status != 200 or payload is None or (
                "code" in payload and str(payload.get("code")) != "200"
            ):
                stale = await self.db.get_weather_cache(cache_key, allow_stale=True)
                if stale.hit and isinstance(stale.value, dict):
                    return self._stale_result(stale, [unavailable_code, "STALE_CACHE_FALLBACK"])
                return (
                    None,
                    _build_cache_meta(False, "geohash5", None, 0, False),
                    [unavailable_code],
                )

            await self.db.set_weather_cache(
                cache_key=cache_key,
                endpoint_kind=endpoint_kind,
                snapshot=payload,
                ttl_seconds=ttl_seconds,
            )
            return (
                payload,
                _build_cache_meta(False, "geohash5", _now_iso(), ttl_seconds, False),
                [],
            )

        return await self._singleflight.do(f"qw:{cache_key}", _fetch)

    async def get_now(
        self,
        lat: float,
        lng: float,
        city: str = "",
    ) -> tuple[dict[str, Any] | None, dict[str, Any], list[str]]:
        return await self._cached_fetch(
            "NOW",
            city,
            lat,
            lng,
            "/v7/weather/now",
            {"location": f"{lng:.2f},{lat:.2f}"},
            "WEATHER_UNAVAILABLE_SKIPPED",
        )

    async def get_hourly(
        self,
        lat: float,
        lng: float,
        hours: int = 24,
        city: str = "",
    ) -> tuple[dict[str, Any] | None, dict[str, Any], list[str]]:
        kind = "HOURLY_72H" if hours >= 72 else "HOURLY_24H"
        path = "/v7/weather/72h" if hours >= 72 else "/v7/weather/24h"
        return await self._cached_fetch(
            kind,
            city,
            lat,
            lng,
            path,
            {"location": f"{lng:.2f},{lat:.2f}"},
            "WEATHER_UNAVAILABLE_SKIPPED",
        )

    async def get_daily_7d(
        self,
        lat: float,
        lng: float,
        city: str = "",
    ) -> tuple[dict[str, Any] | None, dict[str, Any], list[str]]:
        return await self._cached_fetch(
            "DAILY_7D",
            city,
            lat,
            lng,
            "/v7/weather/7d",
            {"location": f"{lng:.2f},{lat:.2f}"},
            "WEATHER_UNAVAILABLE_SKIPPED",
        )

    async def get_minutely_5m(
        self,
        lat: float,
        lng: float,
        city: str = "",
    ) -> tuple[dict[str, Any] | None, dict[str, Any], list[str]]:
        return await self._cached_fetch(
            "MINUTELY_5M",
            city,
            lat,
            lng,
            "/v7/minutely/5m",
            {"location": f"{lng:.2f},{lat:.2f}"},
            "WEATHER_MINUTELY_UNAVAILABLE",
        )

    async def get_indices_1d(
        self,
        lat: float,
        lng: float,
        city: str = "",
        index_types: str = "1,3,7,9",
    ) -> tuple[dict[str, Any] | None, dict[str, Any], list[str]]:
        return await self._cached_fetch(
            "INDICES_1D",
            city,
            lat,
            lng,
            "/v7/indices/1d",
            {"location": f"{lng:.2f},{lat:.2f}", "type": index_types},
            "WEATHER_UNAVAILABLE_SKIPPED",
            window_key=index_types,
        )

    @staticmethod
    def _normalize_alerts(payload: dict[str, Any]) -> list[dict[str, Any]]:
        # Supports both QWeather /weatheralert/v1/current (`alerts`) and /v7/warning/now (`warning`).
        items: list[dict[str, Any]] = []
        raw_v1 = payload.get("alerts")
        if isinstance(raw_v1, list):
            for idx, entry in enumerate(raw_v1):
                if not isinstance(entry, dict):
                    continue
                event_type = entry.get("eventType") if isinstance(entry.get("eventType"), dict) else {}
                headline = str(entry.get("headline") or "").strip()
                desc = str(entry.get("description") or "").strip()
                title = headline or str(event_type.get("name") or "天气预警")
                items.append(
                    {
                        "alert_id": str(entry.get("id") or f"alert_{idx}"),
                        "title": title,
                        "severity": _map_alert_severity(entry.get("severity") or entry.get("color")),
                        "type_name": str(event_type.get("name")).strip()
                        if event_type.get("name")
                        else None,
                        "text": desc or title,
                        "issued_at": entry.get("issuedTime") or None,
                        "expires_at": entry.get("expireTime") or None,
                    }
                )
            return items

        raw_v7 = payload.get("warning")
        if isinstance(raw_v7, list):
            for idx, entry in enumerate(raw_v7):
                if not isinstance(entry, dict):
                    continue
                title = str(entry.get("title") or entry.get("typeName") or "天气预警").strip()
                items.append(
                    {
                        "alert_id": str(entry.get("id") or f"warn_{idx}"),
                        "title": title,
                        "severity": _map_alert_severity(entry.get("severity") or entry.get("severityColor")),
                        "type_name": str(entry.get("typeName")).strip() if entry.get("typeName") else None,
                        "text": str(entry.get("text") or title).strip(),
                        "issued_at": entry.get("pubTime") or None,
                        "expires_at": entry.get("endTime") or None,
                    }
                )
        return items

    async def get_alerts(
        self,
        lat: float,
        lng: float,
        city: str = "",
    ) -> tuple[list[dict[str, Any]], dict[str, Any], list[str]]:
        ttl_seconds = TTL_SECONDS["ALERT"]
        cache_key = self._cache_key("ALERT", city, lat, lng)

        cached = await self.db.get_weather_cache(cache_key, allow_stale=False)
        if cached.hit and isinstance(cached.value, dict):
            meta = _build_cache_meta(
                cache_hit=True,
                cache_bucket="geohash5",
                cached_at=cached.updated_at,
                ttl_seconds_remaining=cached.ttl_seconds_remaining,
                is_stale=False,
            )
            return self._normalize_alerts(cached.value), meta, []

        if not self.is_configured:
            stale = await self.db.get_weather_cache(cache_key, allow_stale=True)
            if stale.hit and isinstance(stale.value, dict):
                _, meta, deg = self._stale_result(
                    stale,
                    ["WEATHER_ALERT_UNAVAILABLE", "STALE_CACHE_FALLBACK"],
                )
                return self._normalize_alerts(stale.value), meta, deg
            return [], _build_cache_meta(False, "geohash5", None, 0, False), ["WEATHER_ALERT_UNAVAILABLE"]

        async def _fetch() -> tuple[list[dict[str, Any]], dict[str, Any], list[str]]:
            recheck = await self.db.get_weather_cache(cache_key, allow_stale=False)
            if recheck.hit and isinstance(recheck.value, dict):
                meta = _build_cache_meta(
                    cache_hit=True,
                    cache_bucket="geohash5",
                    cached_at=recheck.updated_at,
                    ttl_seconds_remaining=recheck.ttl_seconds_remaining,
                    is_stale=False,
                )
                return self._normalize_alerts(recheck.value), meta, []

            allowed = await self._reserve_weather_quota()
            if not allowed:
                stale = await self.db.get_weather_cache(cache_key, allow_stale=True)
                if stale.hit and isinstance(stale.value, dict):
                    _, meta, deg = self._stale_result(
                        stale,
                        ["WEATHER_QUOTA_CIRCUIT_OPEN", "STALE_CACHE_FALLBACK"],
                    )
                    return self._normalize_alerts(stale.value), meta, deg
                return (
                    [],
                    _build_cache_meta(False, "geohash5", None, 0, False),
                    ["WEATHER_QUOTA_CIRCUIT_OPEN"],
                )

            v1_path = f"/weatheralert/v1/current/{lat:.2f}/{lng:.2f}"
            v7_path = "/v7/warning/now"
            v7_params = {"location": f"{lng:.2f},{lat:.2f}"}

            if self._alert_path_mode == "v7":
                status, payload = await self._request_json(v7_path, v7_params)
            else:
                status, payload = await self._request_json(v1_path)
                if status == 404:
                    # Fallback once on 404 to legacy /v7/warning/now within quota.
                    if await self._reserve_weather_quota():
                        status2, payload2 = await self._request_json(v7_path, v7_params)
                        if status2 == 200 and payload2 is not None and str(payload2.get("code", "200")) == "200":
                            self._alert_path_mode = "v7"
                            status, payload = status2, payload2

            valid = (
                status == 200
                and payload is not None
                and ("code" not in payload or str(payload.get("code")) == "200")
            )
            if not valid:
                stale = await self.db.get_weather_cache(cache_key, allow_stale=True)
                if stale.hit and isinstance(stale.value, dict):
                    _, meta, deg = self._stale_result(
                        stale,
                        ["WEATHER_ALERT_UNAVAILABLE", "STALE_CACHE_FALLBACK"],
                    )
                    return self._normalize_alerts(stale.value), meta, deg
                return (
                    [],
                    _build_cache_meta(False, "geohash5", None, 0, False),
                    ["WEATHER_ALERT_UNAVAILABLE"],
                )

            await self.db.set_weather_cache(
                cache_key=cache_key,
                endpoint_kind="ALERT",
                snapshot=payload,
                ttl_seconds=ttl_seconds,
            )
            return (
                self._normalize_alerts(payload),
                _build_cache_meta(False, "geohash5", _now_iso(), ttl_seconds, False),
                [],
            )

        return await self._singleflight.do(f"qw:{cache_key}", _fetch)

    async def build_weather_snapshot(
        self,
        city: str,
        lat: float,
        lng: float,
    ) -> tuple[dict[str, Any] | None, dict[str, Any], list[str]]:
        """Build a WeatherSnapshot dict compatible with OpenAPI 3.1.0 from QWeather now."""
        payload, meta, degradations = await self.get_now(lat=lat, lng=lng, city=city)
        if not isinstance(payload, dict) or not isinstance(payload.get("now"), dict):
            return None, meta, degradations
        now_obj = payload["now"]
        temp_c = _safe_float(now_obj.get("temp"))
        precip_mm = _safe_float(now_obj.get("precip")) or 0.0
        icon_code = str(now_obj.get("icon")).strip() if now_obj.get("icon") is not None else None
        wind_scale = str(now_obj.get("windScale")).strip() if now_obj.get("windScale") is not None else None
        text = str(now_obj.get("text") or "未知").strip()
        rainy = is_rainy_or_extreme(icon_code, temp_c, wind_scale)
        advice = (
            f"当前{text}，已优先锁定室内综合体并限制两站步行 ≤ 500 米"
            if rainy
            else f"当前{text}，适合常规室内外三联业态组合"
        )
        snapshot = {
            "city": city,
            "text": text,
            "icon_code": icon_code,
            "temp_c": temp_c if temp_c is not None else 0.0,
            "precip_mm": max(0.0, precip_mm),
            "wind_scale": wind_scale,
            "is_rainy_or_extreme": rainy,
            "advice": advice,
            "fetched_at": payload.get("updateTime") or meta["cached_at"],
        }
        return snapshot, meta, degradations
