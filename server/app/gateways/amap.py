"""Amap (Gaode) Web Service gateway with <= 2.0 QPS token bucket, quota fuses, and caching."""

from __future__ import annotations

import asyncio
import heapq
import logging
import math
import re
import time
from datetime import datetime, timezone
from typing import Any
from urllib.parse import quote

import httpx

from app.config import Settings
from app.db.database import CacheLookupResult, Database, SingleFlight
from app.gateways import GatewayError, QuotaExceededGatewayError

logger = logging.getLogger(__name__)

AMAP_BASE_URL = "https://restapi.amap.com"
AMAP_MAX_QPS = 2.0
GEO_CACHE_TTL_DAYS = 30
GEO_CACHE_TTL_SECONDS = GEO_CACHE_TTL_DAYS * 86400
_WHITESPACE_RE = re.compile(r"\s+")


def _now_iso() -> str:
    return datetime.now(timezone.utc).astimezone().isoformat(timespec="seconds")


def _normalize_keyword(keyword: str) -> str:
    return _WHITESPACE_RE.sub(" ", keyword.strip()).lower()


def _matches_around_keyword(poi: dict[str, Any], normalized_kw: str) -> bool:
    """Case-insensitive token match across name, address, type, and keytag."""
    tokens = normalized_kw.split()
    if not tokens:
        return True
    haystack = " ".join(
        str(poi.get(field) or "").lower()
        for field in ("name", "address", "type", "keytag")
    )
    return all(token in haystack for token in tokens)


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


def _safe_str(value: Any, default: str = "") -> str:
    if value is None or isinstance(value, (list, dict)):
        return default
    text = str(value).strip()
    return text if text else default


def _safe_float(value: Any) -> float | None:
    if value is None or isinstance(value, (list, dict, bool)):
        return None
    text = str(value).strip()
    if not text:
        return None
    try:
        return float(text)
    except (TypeError, ValueError):
        return None


def _safe_int(value: Any) -> int | None:
    parsed = _safe_float(value)
    if parsed is None or parsed <= 0:
        return None
    return int(round(parsed))


def _parse_gcj02(location: Any) -> tuple[float, float] | None:
    """Parse Amap 'lng,lat' string into (lat, lng) floats."""
    if not isinstance(location, str) or "," not in location:
        return None
    parts = location.split(",", 1)
    lng = _safe_float(parts[0])
    lat = _safe_float(parts[1])
    if lat is None or lng is None:
        return None
    if not (-90.0 <= lat <= 90.0 and -180.0 <= lng <= 180.0):
        return None
    return lat, lng


class AsyncTokenBucket:
    """Two-tier priority async rate limiter enforcing strictly <= 2.0 QPS for Amap Web APIs."""

    def __init__(self, rate: float = AMAP_MAX_QPS) -> None:
        clamped = min(float(rate), AMAP_MAX_QPS)
        if clamped <= 0:
            clamped = AMAP_MAX_QPS
        self.rate = clamped
        self._min_interval = 1.0 / clamped
        self._next_allowed = 0.0
        self._seq = 0
        self._waiters: list[tuple[int, int, asyncio.Future[None]]] = []
        self._drainer: asyncio.Task[None] | None = None

    async def acquire(self, priority: int = 1) -> None:
        """Wait for a rate-limit slot (0 = foreground priority, 1 = background)."""
        loop = asyncio.get_running_loop()
        now = time.monotonic()

        if not self._waiters and now >= self._next_allowed:
            self._next_allowed = now + self._min_interval
            return

        fut: asyncio.Future[None] = loop.create_future()
        self._seq += 1
        heapq.heappush(self._waiters, (int(priority), self._seq, fut))
        self._ensure_drainer()

        try:
            await fut
        except asyncio.CancelledError:
            if not fut.done():
                fut.cancel()
            raise

    def _ensure_drainer(self) -> None:
        if self._drainer is None or self._drainer.done():
            self._drainer = asyncio.create_task(self._drain())

    async def _drain(self) -> None:
        try:
            while self._waiters:
                while self._waiters and self._waiters[0][2].cancelled():
                    heapq.heappop(self._waiters)
                if not self._waiters:
                    break

                now = time.monotonic()
                wait = self._next_allowed - now
                if wait > 0:
                    await asyncio.sleep(wait)
                    continue

                _, _, fut = heapq.heappop(self._waiters)
                if fut.cancelled() or fut.done():
                    continue
                self._next_allowed = time.monotonic() + self._min_interval
                fut.set_result(None)
        finally:
            self._drainer = None

    async def close(self) -> None:
        """Cancel the background drainer task and clear pending waiters cleanly."""
        drainer = self._drainer
        self._drainer = None
        while self._waiters:
            _, _, fut = heapq.heappop(self._waiters)
            if not fut.done():
                fut.cancel()
        if drainer is not None and not drainer.done():
            drainer.cancel()
            try:
                await drainer
            except asyncio.CancelledError:
                pass


class AmapGateway:
    """Server-side proxy for Amap POI 2.0, distance, transit, bicycling, and static maps."""

    def __init__(
        self,
        settings: Settings,
        db: Database,
        client: httpx.AsyncClient | None = None,
    ) -> None:
        self.settings = settings
        self.db = db
        self._owns_client = client is None
        self._client: httpx.AsyncClient | None = client
        self._bucket = AsyncTokenBucket(min(settings.amap_qps_limit, AMAP_MAX_QPS))
        self._singleflight = SingleFlight()

    def _get_client(self) -> httpx.AsyncClient:
        if self._client is None:
            self._client = httpx.AsyncClient(timeout=httpx.Timeout(10.0, connect=5.0))
        return self._client

    async def close(self) -> None:
        await self._bucket.close()
        if self._owns_client and self._client is not None:
            await self._client.aclose()
            self._client = None

    async def _reserve_search_quota(self) -> tuple[bool, str | None]:
        res = await self.db.check_and_increment_quota(
            provider="amap",
            quota_bucket="search",
            daily_limit=self.settings.amap_search_daily_limit,
            monthly_limit=self.settings.amap_search_monthly_limit,
        )
        return res.allowed, res.exceeded_period

    async def _reserve_lbs_quota(self) -> tuple[bool, str | None]:
        res = await self.db.check_and_increment_quota(
            provider="amap",
            quota_bucket="lbs",
            daily_limit=self.settings.amap_lbs_daily_limit,
            monthly_limit=self.settings.amap_lbs_monthly_limit,
        )
        return res.allowed, res.exceeded_period

    def _ensure_api_key(self) -> None:
        if not self.settings.amap_web_key.strip():
            raise GatewayError(
                code="EXTERNAL_UPSTREAM_ERROR",
                message="高德 Web 服务密钥尚未配置",
                http_status=503,
                retryable=False,
            )

    async def _get_json(
        self,
        path: str,
        params: dict[str, Any],
        *,
        priority: int = 1,
        acquire_token: bool = True,
    ) -> dict[str, Any]:
        self._ensure_api_key()
        request_params = {**params, "key": self.settings.amap_web_key}
        if acquire_token:
            await self._bucket.acquire(priority=priority)
        url = f"{AMAP_BASE_URL}{path}"
        try:
            resp = await self._get_client().get(
                url,
                params=request_params,
                timeout=httpx.Timeout(8.0, connect=4.0),
            )
        except httpx.HTTPError as exc:
            logger.warning("Amap request failed path=%s error=%s", path, type(exc).__name__)
            raise GatewayError(
                code="EXTERNAL_UPSTREAM_ERROR",
                message="高德地图服务暂时不可用",
                http_status=502,
                retryable=True,
            ) from exc

        if resp.status_code != 200:
            logger.warning("Amap HTTP error path=%s status=%d", path, resp.status_code)
            raise GatewayError(
                code="EXTERNAL_UPSTREAM_ERROR",
                message="高德地图服务响应异常",
                http_status=502,
                retryable=True,
                details={"http_status": resp.status_code},
            )

        try:
            payload = resp.json()
        except ValueError as exc:
            raise GatewayError(
                code="EXTERNAL_UPSTREAM_ERROR",
                message="高德地图响应格式异常",
                http_status=502,
                retryable=True,
            ) from exc

        if not isinstance(payload, dict):
            raise GatewayError(
                code="EXTERNAL_UPSTREAM_ERROR",
                message="高德地图响应结构异常",
                http_status=502,
                retryable=True,
            )
        return payload

    @staticmethod
    def _parse_v5_candidate(poi: dict[str, Any]) -> dict[str, Any] | None:
        coords = _parse_gcj02(poi.get("location"))
        if coords is None:
            return None
        lat, lng = coords
        district = _safe_str(poi.get("adname")) or _safe_str(poi.get("cityname"))
        address = _safe_str(poi.get("address")) or district or _safe_str(poi.get("name"))
        business = poi.get("business") if isinstance(poi.get("business"), dict) else {}
        indoor = poi.get("indoor") if isinstance(poi.get("indoor"), dict) else {}
        photos_raw = poi.get("photos") if isinstance(poi.get("photos"), list) else []
        photo_urls = [
            _safe_str(item.get("url"))
            for item in photos_raw
            if isinstance(item, dict) and _safe_str(item.get("url"))
        ]
        opentime_raw = (
            _safe_str(business.get("opentime_today"))
            or _safe_str(business.get("opentime_week"))
            or None
        )
        return {
            "poi_id": _safe_str(poi.get("id")) or None,
            "name": _safe_str(poi.get("name")),
            "address": address,
            "district": district,
            "business_area": _safe_str(business.get("business_area")) or None,
            "gcj02_lat": lat,
            "gcj02_lng": lng,
            "typecode": _safe_str(poi.get("typecode")) or None,
            "tel": _safe_str(business.get("tel")) or None,
            "rating": _safe_float(business.get("rating")),
            "avg_cost": _safe_int(business.get("cost")),
            "photo_urls": photo_urls,
            "opentime_raw": opentime_raw,
            "indoor_cpid": _safe_str(indoor.get("cpid")) or None,
            "floor_display": _safe_str(indoor.get("truefloor")) or None,
        }

    @staticmethod
    def _parse_v5_poi(poi: dict[str, Any]) -> dict[str, Any] | None:
        coords = _parse_gcj02(poi.get("location"))
        if coords is None:
            return None
        lat, lng = coords
        business = poi.get("business") if isinstance(poi.get("business"), dict) else {}
        indoor = poi.get("indoor") if isinstance(poi.get("indoor"), dict) else {}
        photos_raw = poi.get("photos") if isinstance(poi.get("photos"), list) else []
        photo_urls = [
            _safe_str(item.get("url"))
            for item in photos_raw
            if isinstance(item, dict) and _safe_str(item.get("url"))
        ]
        opentime_raw = (
            _safe_str(business.get("opentime_today"))
            or _safe_str(business.get("opentime_week"))
            or None
        )
        return {
            "poi_id": _safe_str(poi.get("id")),
            "name": _safe_str(poi.get("name")),
            "address": _safe_str(poi.get("address")) or _safe_str(poi.get("adname")),
            "district": _safe_str(poi.get("adname")),
            "business_area": _safe_str(business.get("business_area")) or None,
            "typecode": _safe_str(poi.get("typecode")),
            "gcj02_lat": lat,
            "gcj02_lng": lng,
            "tel": _safe_str(business.get("tel")) or None,
            "rating": _safe_float(business.get("rating")),
            # Never fabricate 0 for missing average cost (~35% of real POIs lack cost).
            "avg_cost": _safe_int(business.get("cost")),
            "photo_urls": photo_urls,
            "opentime_raw": opentime_raw,
            "keytag": _safe_str(business.get("keytag")) or None,
            "indoor_cpid": _safe_str(indoor.get("cpid")) or None,
            "floor_display": _safe_str(indoor.get("truefloor")) or None,
        }

    def _stale_geo_response(
        self,
        stale: CacheLookupResult,
        limit: int,
        degradations: list[str],
    ) -> tuple[list[dict[str, Any]], dict[str, Any], list[str]]:
        items = stale.value if isinstance(stale.value, list) else []
        meta = _build_cache_meta(
            cache_hit=True,
            cache_bucket="geo_search",
            cached_at=stale.updated_at,
            ttl_seconds_remaining=0,
            is_stale=True,
        )
        return items[:limit], meta, degradations

    async def search_landmarks(
        self,
        city: str,
        keyword: str,
        limit: int = 5,
        types: str | None = None,
        *,
        priority: int = 0,
    ) -> tuple[list[dict[str, Any]], dict[str, Any], list[str]]:
        """City-locked manual landmark search via Amap /v5/place/text with 30-day cache."""
        clean_city = city.strip()
        clean_keyword = keyword.strip()
        clean_types = (types or "").strip()
        clamped_limit = max(1, min(int(limit), 5))
        cache_key = (
            f"{clean_city}:{_normalize_keyword(clean_keyword)}:t={clean_types}"
            if clean_types
            else f"{clean_city}:{_normalize_keyword(clean_keyword)}"
        )

        cached = await self.db.get_geo_cache(cache_key, allow_stale=False)
        if cached.hit and isinstance(cached.value, list):
            meta = _build_cache_meta(
                cache_hit=True,
                cache_bucket="geo_search",
                cached_at=cached.updated_at,
                ttl_seconds_remaining=cached.ttl_seconds_remaining,
                is_stale=False,
            )
            return cached.value[:clamped_limit], meta, []

        async def _fetch() -> tuple[list[dict[str, Any]], dict[str, Any], list[str]]:
            recheck = await self.db.get_geo_cache(cache_key, allow_stale=False)
            if recheck.hit and isinstance(recheck.value, list):
                meta = _build_cache_meta(
                    cache_hit=True,
                    cache_bucket="geo_search",
                    cached_at=recheck.updated_at,
                    ttl_seconds_remaining=recheck.ttl_seconds_remaining,
                    is_stale=False,
                )
                return recheck.value[:clamped_limit], meta, []

            try:
                self._ensure_api_key()
                await self._bucket.acquire(priority=priority)
            except GatewayError:
                stale = await self.db.get_geo_cache(cache_key, allow_stale=True)
                if stale.hit and isinstance(stale.value, list):
                    return self._stale_geo_response(
                        stale,
                        clamped_limit,
                        ["STALE_CACHE_FALLBACK"],
                    )
                raise

            allowed, exceeded_period = await self._reserve_search_quota()
            if not allowed:
                stale = await self.db.get_geo_cache(cache_key, allow_stale=True)
                if stale.hit and isinstance(stale.value, list):
                    return self._stale_geo_response(
                        stale,
                        clamped_limit,
                        ["AMAP_QUOTA_CIRCUIT_OPEN", "STALE_CACHE_FALLBACK"],
                    )
                raise QuotaExceededGatewayError(
                    code="AMAP_QUOTA_EXCEEDED",
                    message="高德地点搜索额度已达安全上限，请稍后再试",
                    http_status=503,
                    retryable=False,
                    details={
                        "provider": "amap",
                        "quota_bucket": "search",
                        "exceeded_period": exceeded_period,
                    },
                )

            try:
                text_params: dict[str, str] = {
                    "keywords": clean_keyword,
                    "region": clean_city,
                    "city_limit": "true",
                    "page_size": "5",
                    "show_fields": "business,indoor,photos",
                }
                if clean_types:
                    text_params["types"] = clean_types
                payload = await self._get_json(
                    "/v5/place/text",
                    text_params,
                    acquire_token=False,
                )
            except GatewayError:
                stale = await self.db.get_geo_cache(cache_key, allow_stale=True)
                if stale.hit and isinstance(stale.value, list):
                    return self._stale_geo_response(
                        stale,
                        clamped_limit,
                        ["STALE_CACHE_FALLBACK"],
                    )
                raise

            if str(payload.get("status")) != "1":
                logger.warning(
                    "Amap /v5/place/text non-success infocode=%s",
                    _safe_str(payload.get("infocode")),
                )
                stale = await self.db.get_geo_cache(cache_key, allow_stale=True)
                if stale.hit and isinstance(stale.value, list):
                    return self._stale_geo_response(
                        stale,
                        clamped_limit,
                        ["STALE_CACHE_FALLBACK"],
                    )
                raise GatewayError(
                    code="EXTERNAL_UPSTREAM_ERROR",
                    message="地标搜索返回异常",
                    http_status=502,
                    retryable=True,
                    details={"infocode": _safe_str(payload.get("infocode")) or None},
                )

            raw_pois = payload.get("pois") if isinstance(payload.get("pois"), list) else []
            candidates: list[dict[str, Any]] = []
            for poi in raw_pois:
                if isinstance(poi, dict):
                    parsed = self._parse_v5_candidate(poi)
                    if parsed is not None and parsed["name"]:
                        candidates.append(parsed)
                if len(candidates) >= 5:
                    break

            await self.db.set_geo_cache(cache_key, candidates, ttl_seconds=GEO_CACHE_TTL_SECONDS)
            meta = _build_cache_meta(
                cache_hit=False,
                cache_bucket="geo_search",
                cached_at=_now_iso(),
                ttl_seconds_remaining=GEO_CACHE_TTL_SECONDS,
                is_stale=False,
            )
            return candidates[:clamped_limit], meta, []

        return await self._singleflight.do(f"geo:{cache_key}", _fetch)

    async def search_around(
        self,
        city: str,
        gcj02_lat: float,
        gcj02_lng: float,
        types: str,
        radius: int = 2000,
        page_size: int = 20,
        keywords: str | None = None,
        *,
        priority: int = 1,
    ) -> list[dict[str, Any]]:
        """Nearby POI 2.0 search via Amap /v5/place/around with grid cache, SingleFlight, quota fuse, and token bucket."""
        clean_city = city.strip()
        clean_types = types.strip()
        clean_kw = _normalize_keyword(keywords) if keywords else ""
        clamped_radius = max(100, min(int(radius), 50000))
        clamped_page_size = max(1, min(int(page_size), 25))
        base_cache_key = f"around:{clean_city}:{gcj02_lat:.3f},{gcj02_lng:.3f}:{clean_types}:{clamped_radius}"
        cache_key = f"{base_cache_key}:kw={clean_kw}" if clean_kw else base_cache_key
        ttl_seconds = max(60, int(self.settings.poi_cache_days) * 86400)

        if clean_kw:
            base_cached = await self.db.get_geo_cache(base_cache_key, allow_stale=False)
            if base_cached.hit and isinstance(base_cached.value, list):
                matched = [
                    item
                    for item in base_cached.value
                    if isinstance(item, dict) and _matches_around_keyword(item, clean_kw)
                ]
                if matched:
                    return matched[:clamped_page_size]

        cached = await self.db.get_geo_cache(cache_key, allow_stale=False)
        if cached.hit and isinstance(cached.value, list):
            return cached.value[:clamped_page_size]

        async def _stale_fallback(reason: str) -> list[dict[str, Any]] | None:
            stale = await self.db.get_geo_cache(cache_key, allow_stale=True)
            if stale.hit and isinstance(stale.value, list):
                logger.warning(
                    "Amap /v5/place/around serving stale cache key=%s reason=%s",
                    cache_key,
                    reason,
                )
                return stale.value[:clamped_page_size]
            return None

        async def _fetch() -> list[dict[str, Any]]:
            if clean_kw:
                base_recheck = await self.db.get_geo_cache(base_cache_key, allow_stale=False)
                if base_recheck.hit and isinstance(base_recheck.value, list):
                    matched = [
                        item
                        for item in base_recheck.value
                        if isinstance(item, dict) and _matches_around_keyword(item, clean_kw)
                    ]
                    if matched:
                        return matched[:clamped_page_size]

            recheck = await self.db.get_geo_cache(cache_key, allow_stale=False)
            if recheck.hit and isinstance(recheck.value, list):
                return recheck.value[:clamped_page_size]

            try:
                self._ensure_api_key()
                await self._bucket.acquire(priority=priority)
            except GatewayError:
                stale_items = await _stale_fallback("missing_key")
                if stale_items is not None:
                    return stale_items
                raise

            allowed, exceeded_period = await self._reserve_search_quota()
            if not allowed:
                stale_items = await _stale_fallback(f"quota_{exceeded_period}")
                if stale_items is not None:
                    return stale_items
                raise QuotaExceededGatewayError(
                    code="AMAP_QUOTA_EXCEEDED",
                    message="高德周边搜索额度已达安全上限，请稍后再试",
                    http_status=503,
                    retryable=False,
                    details={
                        "provider": "amap",
                        "quota_bucket": "search",
                        "exceeded_period": exceeded_period,
                    },
                )

            around_params: dict[str, str] = {
                "location": f"{gcj02_lng:.6f},{gcj02_lat:.6f}",
                "region": clean_city,
                "types": clean_types,
                "radius": str(clamped_radius),
                "page_size": "25",
                "show_fields": "business,indoor,photos",
            }
            if clean_kw:
                around_params["keywords"] = clean_kw

            try:
                payload = await self._get_json(
                    "/v5/place/around",
                    around_params,
                    acquire_token=False,
                )
            except GatewayError:
                stale_items = await _stale_fallback("upstream_error")
                if stale_items is not None:
                    return stale_items
                raise

            if str(payload.get("status")) != "1":
                logger.warning(
                    "Amap /v5/place/around non-success infocode=%s",
                    _safe_str(payload.get("infocode")),
                )
                stale_items = await _stale_fallback("non_success_status")
                if stale_items is not None:
                    return stale_items
                raise GatewayError(
                    code="EXTERNAL_UPSTREAM_ERROR",
                    message="周边地点搜索返回异常",
                    http_status=502,
                    retryable=True,
                    details={"infocode": _safe_str(payload.get("infocode")) or None},
                )

            raw_pois = payload.get("pois") if isinstance(payload.get("pois"), list) else []
            results: list[dict[str, Any]] = []
            for poi in raw_pois:
                if isinstance(poi, dict):
                    parsed = self._parse_v5_poi(poi)
                    if parsed is not None and parsed["poi_id"] and parsed["name"]:
                        results.append(parsed)
            await self.db.set_geo_cache(cache_key, results, ttl_seconds=ttl_seconds)
            return results[:clamped_page_size]

        return await self._singleflight.do(f"around:{cache_key}", _fetch)

    async def reverse_geocode(
        self,
        *,
        gcj02_lat: float,
        gcj02_lng: float,
        priority: int = 0,
    ) -> tuple[dict[str, Any], dict[str, Any], list[str]]:
        """Reverse geocode GCJ-02 coordinates via Amap /v3/geocode/regeo using LBS quota."""
        if (
            isinstance(gcj02_lat, bool)
            or isinstance(gcj02_lng, bool)
            or not isinstance(gcj02_lat, (int, float))
            or not isinstance(gcj02_lng, (int, float))
            or not math.isfinite(gcj02_lat)
            or not math.isfinite(gcj02_lng)
        ):
            raise ValueError(f"Non-finite coordinates: lat={gcj02_lat!r}, lng={gcj02_lng!r}")

        lat = float(gcj02_lat)
        lng = float(gcj02_lng)
        if not (-90.0 <= lat <= 90.0 and -180.0 <= lng <= 180.0):
            raise ValueError(f"Coordinates out of range: lat={lat!r}, lng={lng!r}")

        rounded_lat = round(lat, 6)
        rounded_lng = round(lng, 6)
        cache_key = f"regeo:{lat:.3f},{lng:.3f}"
        ttl_seconds = max(60, int(self.settings.poi_cache_days) * 86400)

        def _with_coords(entry: dict[str, Any]) -> dict[str, Any]:
            return {
                "name": _safe_str(entry.get("name"), "当前位置"),
                "address": _safe_str(entry.get("address")),
                "district": _safe_str(entry.get("district")),
                "city": _safe_str(entry.get("city")),
                "gcj02_lat": rounded_lat,
                "gcj02_lng": rounded_lng,
            }

        def _degraded() -> tuple[dict[str, Any], dict[str, Any], list[str]]:
            return (
                {
                    "name": "当前位置",
                    "address": "",
                    "district": "",
                    "city": "",
                    "gcj02_lat": rounded_lat,
                    "gcj02_lng": rounded_lng,
                },
                {"cache_hit": False, "is_stale": False},
                ["AMAP_NEARBY_UNAVAILABLE"],
            )

        async def _stale_or_degrade(
            degradations_on_stale: list[str],
        ) -> tuple[dict[str, Any], dict[str, Any], list[str]]:
            stale = await self.db.get_geo_cache(cache_key, allow_stale=True)
            if stale.hit and isinstance(stale.value, list) and stale.value and isinstance(stale.value[0], dict):
                meta = _build_cache_meta(
                    cache_hit=True,
                    cache_bucket="geo_search",
                    cached_at=stale.updated_at,
                    ttl_seconds_remaining=0,
                    is_stale=True,
                )
                return _with_coords(stale.value[0]), meta, degradations_on_stale
            return _degraded()

        cached = await self.db.get_geo_cache(cache_key, allow_stale=False)
        if cached.hit and isinstance(cached.value, list) and cached.value and isinstance(cached.value[0], dict):
            meta = _build_cache_meta(
                cache_hit=True,
                cache_bucket="geo_search",
                cached_at=cached.updated_at,
                ttl_seconds_remaining=cached.ttl_seconds_remaining,
                is_stale=False,
            )
            return _with_coords(cached.value[0]), meta, []

        async def _fetch() -> tuple[dict[str, Any], dict[str, Any], list[str]]:
            recheck = await self.db.get_geo_cache(cache_key, allow_stale=False)
            if (
                recheck.hit
                and isinstance(recheck.value, list)
                and recheck.value
                and isinstance(recheck.value[0], dict)
            ):
                meta = _build_cache_meta(
                    cache_hit=True,
                    cache_bucket="geo_search",
                    cached_at=recheck.updated_at,
                    ttl_seconds_remaining=recheck.ttl_seconds_remaining,
                    is_stale=False,
                )
                return _with_coords(recheck.value[0]), meta, []

            try:
                self._ensure_api_key()
            except GatewayError:
                return await _stale_or_degrade(["STALE_CACHE_FALLBACK"])

            await self._bucket.acquire(priority=priority)

            allowed, _exceeded_period = await self._reserve_lbs_quota()
            if not allowed:
                return await _stale_or_degrade(["AMAP_QUOTA_CIRCUIT_OPEN", "STALE_CACHE_FALLBACK"])

            try:
                payload = await self._get_json(
                    "/v3/geocode/regeo",
                    {
                        "location": f"{lng:.6f},{lat:.6f}",
                        "extensions": "base",
                    },
                    acquire_token=False,
                )
            except GatewayError:
                return await _stale_or_degrade(["STALE_CACHE_FALLBACK"])

            if str(payload.get("status")) != "1":
                logger.warning(
                    "Amap /v3/geocode/regeo non-success infocode=%s",
                    _safe_str(payload.get("infocode")),
                )
                return await _stale_or_degrade(["STALE_CACHE_FALLBACK"])

            regeocode = payload.get("regeocode") if isinstance(payload.get("regeocode"), dict) else {}
            addr_comp = (
                regeocode.get("addressComponent")
                if isinstance(regeocode.get("addressComponent"), dict)
                else {}
            )
            province = _safe_str(addr_comp.get("province"))
            city = _safe_str(addr_comp.get("city")) or province
            district = _safe_str(addr_comp.get("district"))
            township = _safe_str(addr_comp.get("township"))
            formatted_address = _safe_str(regeocode.get("formatted_address"))

            street_info = (
                addr_comp.get("streetNumber")
                if isinstance(addr_comp.get("streetNumber"), dict)
                else {}
            )
            street = _safe_str(street_info.get("street"))
            number = _safe_str(street_info.get("number"))
            street_label = f"{street}{number}".strip()

            if street_label:
                name = street_label
            elif township:
                name = township
            elif formatted_address:
                stripped = formatted_address
                for prefix in (province, city):
                    if prefix and stripped.startswith(prefix):
                        stripped = stripped[len(prefix) :].strip()
                name = stripped or formatted_address
            else:
                name = "当前位置"

            candidate = {
                "name": name,
                "address": formatted_address,
                "district": district,
                "city": city,
                "gcj02_lat": rounded_lat,
                "gcj02_lng": rounded_lng,
            }
            await self.db.set_geo_cache(cache_key, [candidate], ttl_seconds=ttl_seconds)
            meta = _build_cache_meta(
                cache_hit=False,
                cache_bucket="geo_search",
                cached_at=_now_iso(),
                ttl_seconds_remaining=ttl_seconds,
                is_stale=False,
            )
            return candidate, meta, []

        return await self._singleflight.do(f"regeo:{cache_key}", _fetch)

    async def measure_distance(
        self,
        origins: list[tuple[float, float]],
        destination: tuple[float, float],
        distance_type: int = 1,
        *,
        priority: int = 1,
    ) -> list[dict[str, Any]]:
        """Batch distance measurement via /v3/distance.

        Strictly forbids distance_type=2 (transit is discontinued on Amap /v3/distance);
        use plan_transit() instead. Coordinates are (gcj02_lat, gcj02_lng).
        """
        if distance_type == 2:
            raise ValueError(
                "Amap /v3/distance distance_type=2 (transit) is discontinued; "
                "use plan_transit() instead."
            )
        if distance_type not in (0, 1, 3):
            raise ValueError(f"Unsupported distance_type={distance_type}; expected 0, 1, or 3.")
        if not origins:
            return []

        self._ensure_api_key()
        await self._bucket.acquire(priority=priority)

        allowed, exceeded_period = await self._reserve_lbs_quota()
        if not allowed:
            raise QuotaExceededGatewayError(
                code="AMAP_QUOTA_EXCEEDED",
                message="高德路径测距额度已达安全上限，请稍后再试",
                http_status=503,
                retryable=False,
                details={
                    "provider": "amap",
                    "quota_bucket": "lbs",
                    "exceeded_period": exceeded_period,
                },
            )

        origins_param = "|".join(f"{lng:.6f},{lat:.6f}" for lat, lng in origins)
        dest_lat, dest_lng = destination
        payload = await self._get_json(
            "/v3/distance",
            {
                "origins": origins_param,
                "destination": f"{dest_lng:.6f},{dest_lat:.6f}",
                "type": str(distance_type),
            },
            acquire_token=False,
        )
        if str(payload.get("status")) != "1":
            logger.warning(
                "Amap /v3/distance non-success infocode=%s",
                _safe_str(payload.get("infocode")),
            )
            raise GatewayError(
                code="AMAP_DIRECTION_FAILED",
                message="距离测算返回异常",
                http_status=502,
                retryable=True,
                details={"infocode": _safe_str(payload.get("infocode")) or None},
            )

        raw_results = payload.get("results") if isinstance(payload.get("results"), list) else []
        parsed: list[dict[str, Any]] = []
        for idx, item in enumerate(raw_results, start=1):
            if not isinstance(item, dict):
                continue
            origin_id = _safe_int(item.get("origin_id")) or idx
            dist_m = int(round(_safe_float(item.get("distance")) or 0.0))
            dur_s = int(round(_safe_float(item.get("duration")) or 0.0))
            parsed.append(
                {
                    "origin_id": origin_id,
                    "distance_meters": dist_m,
                    "duration_seconds": dur_s,
                }
            )
        parsed.sort(key=lambda row: row["origin_id"])
        return parsed

    async def plan_transit(
        self,
        origin: tuple[float, float],
        destination: tuple[float, float],
        city: str,
        *,
        priority: int = 1,
    ) -> dict[str, Any] | None:
        """Integrated public transit route via /v3/direction/transit/integrated."""
        try:
            self._ensure_api_key()
        except GatewayError:
            return None
        await self._bucket.acquire(priority=priority)
        allowed, _ = await self._reserve_lbs_quota()
        if not allowed:
            return None

        o_lat, o_lng = origin
        d_lat, d_lng = destination
        try:
            payload = await self._get_json(
                "/v3/direction/transit/integrated",
                {
                    "origin": f"{o_lng:.6f},{o_lat:.6f}",
                    "destination": f"{d_lng:.6f},{d_lat:.6f}",
                    "city": city.strip(),
                    "cityd": city.strip(),
                },
                acquire_token=False,
            )
        except GatewayError:
            return None

        if str(payload.get("status")) != "1":
            return None

        route = payload.get("route") if isinstance(payload.get("route"), dict) else {}
        transits = route.get("transits") if isinstance(route.get("transits"), list) else []
        if not transits or not isinstance(transits[0], dict):
            return None

        best = transits[0]
        segments = best.get("segments") if isinstance(best.get("segments"), list) else []
        summary_parts: list[str] = []
        for seg in segments:
            if not isinstance(seg, dict):
                continue
            bus = seg.get("bus") if isinstance(seg.get("bus"), dict) else {}
            buslines = bus.get("buslines") if isinstance(bus.get("buslines"), list) else []
            if buslines and isinstance(buslines[0], dict):
                line_name = _safe_str(buslines[0].get("name"))
                if line_name:
                    summary_parts.append(line_name.split("(", 1)[0])

        return {
            "duration_seconds": int(round(_safe_float(best.get("duration")) or 0.0)),
            "distance_meters": int(round(_safe_float(best.get("distance")) or 0.0)),
            "estimate_cost_yuan": _safe_float(best.get("cost")),
            "walking_distance_meters": int(round(_safe_float(best.get("walking_distance")) or 0.0)),
            "taxi_cost_yuan": _safe_float(route.get("taxi_cost")),
            "summary": " → ".join(summary_parts[:4]) if summary_parts else None,
        }

    async def plan_bicycling(
        self,
        origin: tuple[float, float],
        destination: tuple[float, float],
        *,
        priority: int = 1,
    ) -> dict[str, Any] | None:
        """Bicycling route via /v4/direction/bicycling."""
        try:
            self._ensure_api_key()
        except GatewayError:
            return None
        await self._bucket.acquire(priority=priority)
        allowed, _ = await self._reserve_lbs_quota()
        if not allowed:
            return None

        o_lat, o_lng = origin
        d_lat, d_lng = destination
        try:
            payload = await self._get_json(
                "/v4/direction/bicycling",
                {
                    "origin": f"{o_lng:.6f},{o_lat:.6f}",
                    "destination": f"{d_lng:.6f},{d_lat:.6f}",
                },
                acquire_token=False,
            )
        except GatewayError:
            return None

        if int(payload.get("errcode", -1)) != 0:
            return None

        data = payload.get("data") if isinstance(payload.get("data"), dict) else {}
        paths = data.get("paths") if isinstance(data.get("paths"), list) else []
        if not paths or not isinstance(paths[0], dict):
            return None

        best = paths[0]
        return {
            "duration_seconds": int(round(_safe_float(best.get("duration")) or 0.0)),
            "distance_meters": int(round(_safe_float(best.get("distance")) or 0.0)),
        }

    def build_static_map_url(
        self,
        gcj02_lat: float,
        gcj02_lng: float,
        zoom: int = 15,
        size: str = "640*360",
    ) -> str:
        """Build an Amap static map image URL (do not log this URL as it contains the key)."""
        z = max(3, min(int(zoom), 17))
        loc = f"{gcj02_lng:.6f},{gcj02_lat:.6f}"
        markers = f"mid,0xC2410C,A:{loc}"
        return (
            f"{AMAP_BASE_URL}/v3/staticmap"
            f"?location={loc}&zoom={z}&size={quote(size, safe='*')}"
            f"&markers={quote(markers, safe=',:')}"
            f"&key={quote(self.settings.amap_web_key, safe='')}"
        )

    @staticmethod
    def build_nav_uri(name: str, gcj02_lat: float, gcj02_lng: float) -> str:
        """Build an Amap adaptive navigation URI explicitly tagged dev=0 (GCJ-02)."""
        encoded_name = quote(name.strip() or "目的地", safe="")
        return (
            "https://uri.amap.com/navigation"
            f"?to={gcj02_lng:.6f},{gcj02_lat:.6f},{encoded_name}"
            "&mode=car&policy=1&src=gatherpoint&coordinate=gaode&callnative=1&dev=0"
        )
