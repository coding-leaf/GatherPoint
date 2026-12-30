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

CITY_CENTER_TTL_SECONDS = 30 * 86400  # 30d
CITY_CENTER_NEGATIVE_TTL_SECONDS = 3600  # 1h negative cache for unknown cities

MAX_STALE_SECONDS: dict[str, int] = {
    "MINUTELY_5M": 7200,   # 2h
    "ALERT": 7200,         # 2h
    "NOW": 86400,          # 24h
    "INDICES_1D": 86400,   # 24h
    "HOURLY_24H": 86400,   # 24h
    "HOURLY_72H": 86400,   # 24h
    "DAILY_7D": 86400,     # 24h
}

CITY_CENTERS_FAST_TABLE: dict[str, tuple[float, float]] = {
    "杭州": (30.2741, 120.1551),
    "北京": (39.9042, 116.4074),
    "上海": (31.2304, 121.4737),
    "广州": (23.1291, 113.2644),
    "深圳": (22.5431, 114.0579),
    "成都": (30.5728, 104.0668),
    "南京": (32.0603, 118.7969),
    "武汉": (30.5928, 114.3055),
    "西安": (34.3416, 108.9398),
    "重庆": (29.5630, 106.5516),
    "苏州": (31.2989, 120.5853),
    "长沙": (28.2282, 112.9388),
    "天津": (39.3434, 117.3616),
    "厦门": (24.4798, 118.0894),
}

_CITY_LOOKUP_STRIP_SUFFIXES = (
    "藏族自治州",
    "白族自治州",
    "彝族自治州",
    "傣族自治州",
    "哈尼族彝族自治州",
    "布依族苗族自治州",
    "苗族侗族自治州",
    "土家族苗族自治州",
    "朝鲜族自治州",
    "回族自治州",
    "蒙古族自治州",
    "哈萨克自治州",
    "自治州",
    "地区",
    "特别行政区",
    "自治县",
    "市",
    "县",
    "区",
    "州",
    "盟",
)

_INT_RE = re.compile(r"\d+")
_WHITESPACE_RE = re.compile(r"\s+")


def _normalize_city_lookup_key(city: str) -> str:
    return _WHITESPACE_RE.sub("", city.strip()).lower()


def _strip_city_admin_suffix(city: str) -> str:
    cleaned = _WHITESPACE_RE.sub("", city.strip())
    for suffix in _CITY_LOOKUP_STRIP_SUFFIXES:
        if cleaned.endswith(suffix) and len(cleaned) - len(suffix) >= 2:
            return cleaned[: -len(suffix)]
    return cleaned


def _extract_cached_center(value: Any) -> tuple[float, float] | None:
    if isinstance(value, list) and value and isinstance(value[0], dict):
        if value[0].get("not_found"):
            return None
        lat = _safe_float(value[0].get("lat"))
        lng = _safe_float(value[0].get("lng"))
        if lat is not None and lng is not None and -90.0 <= lat <= 90.0 and -180.0 <= lng <= 180.0:
            return (lat, lng)
    return None


def _is_negative_center_cache(value: Any) -> bool:
    return (
        isinstance(value, list)
        and len(value) == 1
        and isinstance(value[0], dict)
        and bool(value[0].get("not_found"))
    )


def _parse_qweather_geo_location(payload: dict[str, Any] | None) -> tuple[float, float, str] | None:
    if not isinstance(payload, dict) or str(payload.get("code")) != "200":
        return None
    locations = payload.get("location")
    if not isinstance(locations, list):
        return None
    for entry in locations:
        if not isinstance(entry, dict):
            continue
        lat = _safe_float(entry.get("lat"))
        lng = _safe_float(entry.get("lon"))
        if lat is None or lng is None:
            continue
        if not (-90.0 <= lat <= 90.0 and -180.0 <= lng <= 180.0):
            continue
        name = str(entry.get("name") or "").strip()
        return (lat, lng, name)
    return None


def resolve_fast_city_center(city: str) -> tuple[float, float] | None:
    """Synchronous lookup against the 14-city fast memory table."""
    cleaned = _WHITESPACE_RE.sub("", city.strip()).removesuffix("市")
    return CITY_CENTERS_FAST_TABLE.get(cleaned)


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
        del city  # Share cache across "福州" / "福州市" / "" (GPS) for the same geohash5 cell.
        gh5 = encode_geohash(lat, lng, precision=5)
        return f"{endpoint_kind}:{gh5}:{window_key}"

    @staticmethod
    def _is_within_stale_cap(endpoint_kind: str, entry: CacheLookupResult) -> bool:
        if not entry.hit:
            return False
        if not entry.is_stale:
            return True
        if not entry.expires_at:
            return False
        cap = MAX_STALE_SECONDS.get(endpoint_kind, 86400)
        try:
            expires_dt = datetime.fromisoformat(entry.expires_at.replace("Z", "+00:00"))
            if expires_dt.tzinfo is None:
                expires_dt = expires_dt.replace(tzinfo=timezone.utc)
        except ValueError:
            return False
        age_seconds = (datetime.now(timezone.utc) - expires_dt.astimezone(timezone.utc)).total_seconds()
        return age_seconds <= cap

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
            resp = await self._get_client().get(
                url,
                params=params,
                headers=self._headers(),
                timeout=httpx.Timeout(6.0, connect=3.0),
            )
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
            if stale.hit and isinstance(stale.value, dict) and self._is_within_stale_cap(endpoint_kind, stale):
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
                if stale.hit and isinstance(stale.value, dict) and self._is_within_stale_cap(endpoint_kind, stale):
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
                if stale.hit and isinstance(stale.value, dict) and self._is_within_stale_cap(endpoint_kind, stale):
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

    async def lookup_city_center(
        self,
        city: str,
    ) -> tuple[tuple[float, float] | None, list[str]]:
        """Resolve any Chinese city/county/district/prefecture to (lat, lng).

        Resolution order:
        1. 14-city in-memory fast table (0 external calls)
        2. SQLite ``geo_search_cache`` under ``city_center:{normalized}`` (30-day TTL)
        3. QWeather ``/geo/v2/city/lookup?location=<city>&range=cn`` sharing ``qweather:weather``
           quota bucket (zero Amap search quota spent), with stale cache fallback on error/fuse.
        """
        clean_city = _WHITESPACE_RE.sub("", city.strip())
        if not clean_city:
            return None, ["WEATHER_UNAVAILABLE_SKIPPED"]

        fast_hit = resolve_fast_city_center(clean_city)
        if fast_hit is not None:
            return fast_hit, []

        cache_key = f"city_center:{_normalize_city_lookup_key(clean_city)}"
        cached = await self.db.get_geo_cache(cache_key, allow_stale=False)
        if cached.hit:
            if _is_negative_center_cache(cached.value):
                return None, ["WEATHER_UNAVAILABLE_SKIPPED"]
            coords = _extract_cached_center(cached.value)
            if coords is not None:
                return coords, []

        if not self.is_configured:
            stale = await self.db.get_geo_cache(cache_key, allow_stale=True)
            if stale.hit:
                coords = _extract_cached_center(stale.value)
                if coords is not None:
                    return coords, ["WEATHER_UNAVAILABLE_SKIPPED", "STALE_CACHE_FALLBACK"]
            return None, ["WEATHER_UNAVAILABLE_SKIPPED"]

        async def _fetch() -> tuple[tuple[float, float] | None, list[str]]:
            recheck = await self.db.get_geo_cache(cache_key, allow_stale=False)
            if recheck.hit:
                if _is_negative_center_cache(recheck.value):
                    return None, ["WEATHER_UNAVAILABLE_SKIPPED"]
                coords = _extract_cached_center(recheck.value)
                if coords is not None:
                    return coords, []

            allowed = await self._reserve_weather_quota()
            if not allowed:
                stale = await self.db.get_geo_cache(cache_key, allow_stale=True)
                if stale.hit:
                    coords = _extract_cached_center(stale.value)
                    if coords is not None:
                        return coords, ["WEATHER_QUOTA_CIRCUIT_OPEN", "STALE_CACHE_FALLBACK"]
                return None, ["WEATHER_QUOTA_CIRCUIT_OPEN"]

            status, payload = await self._request_json(
                "/geo/v2/city/lookup",
                {"location": clean_city, "range": "cn"},
            )
            parsed = _parse_qweather_geo_location(payload) if status == 200 else None
            definitive_not_found = (
                status == 200
                and isinstance(payload, dict)
                and (
                    str(payload.get("code")) == "404"
                    or (str(payload.get("code")) == "200" and parsed is None)
                )
            )

            # Retry once with administrative suffix stripped (e.g. "迪庆州" -> "迪庆") when QWeather returns 404.
            if parsed is None and status == 200 and isinstance(payload, dict) and str(payload.get("code")) == "404":
                short_city = _strip_city_admin_suffix(clean_city)
                if short_city != clean_city:
                    retry_allowed = await self._reserve_weather_quota()
                    if retry_allowed:
                        r_status, r_payload = await self._request_json(
                            "/geo/v2/city/lookup",
                            {"location": short_city, "range": "cn"},
                        )
                        parsed = _parse_qweather_geo_location(r_payload) if r_status == 200 else None
                        definitive_not_found = (
                            r_status == 200
                            and isinstance(r_payload, dict)
                            and (
                                str(r_payload.get("code")) == "404"
                                or (str(r_payload.get("code")) == "200" and parsed is None)
                            )
                        )
                    else:
                        stale = await self.db.get_geo_cache(cache_key, allow_stale=True)
                        if stale.hit:
                            coords = _extract_cached_center(stale.value)
                            if coords is not None:
                                return coords, ["WEATHER_QUOTA_CIRCUIT_OPEN", "STALE_CACHE_FALLBACK"]
                        return None, ["WEATHER_QUOTA_CIRCUIT_OPEN"]

            if parsed is None:
                stale = await self.db.get_geo_cache(cache_key, allow_stale=True)
                if stale.hit:
                    coords = _extract_cached_center(stale.value)
                    if coords is not None:
                        return coords, ["WEATHER_UNAVAILABLE_SKIPPED", "STALE_CACHE_FALLBACK"]
                if definitive_not_found:
                    await self.db.set_geo_cache(
                        cache_key,
                        [{"not_found": True}],
                        ttl_seconds=CITY_CENTER_NEGATIVE_TTL_SECONDS,
                    )
                return None, ["WEATHER_UNAVAILABLE_SKIPPED"]

            lat, lng, resolved_name = parsed
            await self.db.set_geo_cache(
                cache_key,
                [{"lat": lat, "lng": lng, "name": resolved_name or clean_city}],
                ttl_seconds=CITY_CENTER_TTL_SECONDS,
            )
            return (lat, lng), []

        return await self._singleflight.do(f"qw_city:{cache_key}", _fetch)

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
            if stale.hit and isinstance(stale.value, dict) and self._is_within_stale_cap("ALERT", stale):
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
                if stale.hit and isinstance(stale.value, dict) and self._is_within_stale_cap("ALERT", stale):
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
            status, payload = await self._request_json(v1_path)

            valid = (
                status == 200
                and payload is not None
                and ("code" not in payload or str(payload.get("code")) == "200")
            )
            if not valid:
                stale = await self.db.get_weather_cache(cache_key, allow_stale=True)
                if stale.hit and isinstance(stale.value, dict) and self._is_within_stale_cap("ALERT", stale):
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
            else f"当前{text}，适合室内外聚餐游玩"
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
