"""Unit tests for Slice 1A FastAPI foundation, auth, caching, gateways, and holiday helper.

All tests run strictly offline using temp SQLite databases and httpx.MockTransport
(zero live external API quota spent).
"""

from __future__ import annotations

import asyncio
import base64
import hashlib
import json
import logging
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

import httpx
import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.db.database import Database
from app.gateways.amap import AmapGateway
from app.gateways.deepseek import DeepSeekGateway
from app.gateways.holiday import get_holiday_status
from app.gateways.qweather import QWeatherGateway
from app.main import create_app


def _make_settings(tmp_path: Path, **overrides) -> Settings:
    defaults = dict(
        _env_file=None,
        amap_web_key="test-amap-key",
        amap_qps_limit=2.0,
        amap_search_monthly_limit=4500,
        amap_search_daily_limit=200,
        amap_lbs_monthly_limit=120000,
        amap_lbs_daily_limit=5000,
        qweather_api_host="test-qw.example.invalid",
        qweather_api_key="test-qw-key",
        qweather_monthly_limit=45000,
        qweather_daily_limit=1800,
        llm_base_url="https://llm.example.invalid/v1",
        llm_api_key="test-llm-key",
        llm_model="deepseek-flash",
        llm_chat_daily_limit=10,
        llm_vision_daily_limit=10,
        db_path=str(tmp_path / "gatherpoint.db"),
        checkpoint_db_path=str(tmp_path / "langgraph_checkpoints.db"),
    )
    defaults.update(overrides)
    return Settings(**defaults)


async def _seed_session(
    db: Database,
    *,
    session_id: str,
    share_code: str,
    organizer_token: str,
    expires_delta: timedelta,
) -> None:
    now = datetime.now(timezone.utc)
    now_iso = now.isoformat()
    expires_iso = (now + expires_delta).isoformat()
    token_hash = hashlib.sha256(organizer_token.encode("utf-8")).hexdigest()
    async with db.immediate_transaction() as conn:
        await conn.execute(
            """
            INSERT INTO party_sessions (
                session_id, share_code, organizer_token_hash, title, city,
                target_time, time_slot, mode, status, planning_version,
                created_at, updated_at, expires_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'COLLECTING', 0, ?, ?, ?);
            """,
            (
                session_id,
                share_code,
                token_hash,
                "测试小聚",
                "杭州市",
                (now + timedelta(days=1)).isoformat(),
                "DINNER",
                "DINING_ONLY",
                now_iso,
                now_iso,
                expires_iso,
            ),
        )


def _amap_v5_text_payload() -> dict:
    return {
        "status": "1",
        "count": "2",
        "pois": [
            {
                "id": "B023B00001",
                "name": "文泽路(地铁站)",
                "address": "2号线;8号线",
                "adname": "钱塘区",
                "cityname": "杭州市",
                "location": "120.365123,30.312456",
                "typecode": "150500",
            },
            {
                "id": "B023B00002",
                "name": "龙湖杭州金沙天街",
                "address": "金沙大道560号",
                "adname": "钱塘区",
                "cityname": "杭州市",
                "location": "120.318900,30.309500",
                "typecode": "060101",
            },
        ],
    }


def test_health_returns_ok_and_request_id(tmp_path: Path) -> None:
    settings = _make_settings(tmp_path)
    app = create_app(settings)
    with TestClient(app) as client:
        resp = client.get("/health", headers={"X-Request-Id": "req-health-check-01"})
        assert resp.status_code == 200
        assert resp.headers["X-Request-Id"] == "req-health-check-01"
        assert app.version == "2.3.0"

        data = resp.json()
        assert data["status"] == "ok"
        assert data["sqlite_wal"] is True
        assert data["llm_configured"] is True
        assert data["weather_configured"] is True
        assert data["server_time"]

        buckets = {item["quota_bucket"] for item in data["quotas"]}
        assert {"amap:search", "amap:lbs", "qweather:weather", "llm:chat", "llm:vision"}.issubset(buckets)

        # Auto-generated X-Request-Id when absent
        resp2 = client.get("/health")
        assert resp2.status_code == 200
        assert resp2.headers["X-Request-Id"].startswith("req_")


def test_geo_search_auth_matrix_and_sqlite_cache_hit(tmp_path: Path) -> None:
    calls: list[httpx.Request] = []

    def handler(request: httpx.Request) -> httpx.Response:
        calls.append(request)
        if request.url.path == "/v5/place/text":
            return httpx.Response(200, json=_amap_v5_text_payload())
        return httpx.Response(404, json={"status": "0"})

    settings = _make_settings(tmp_path)
    mock_client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    app = create_app(settings, http_client=mock_client)

    valid_device_id = "123e4567-e89b-42d3-a456-426614174000"
    organizer_token = "org_secret_token_for_test"
    expired_share_code = "23456789AB"
    valid_share_code = "23456789CD"

    with TestClient(app) as client:
        # Seed sessions using the app's initialized event loop / db via TestClient portal
        client.portal.call(
            lambda: _seed_session(
                app.state.db,
                session_id="sess_valid_001",
                share_code=valid_share_code,
                organizer_token=organizer_token,
                expires_delta=timedelta(days=5),
            )
        )
        client.portal.call(
            lambda: _seed_session(
                app.state.db,
                session_id="sess_expired_001",
                share_code=expired_share_code,
                organizer_token="org_expired_token_for_test",
                expires_delta=timedelta(hours=-1),
            )
        )

        body = {"city": "杭州市", "keyword": "文泽路地铁站"}

        # 1. Missing auth -> 401 DEVICE_ID_REQUIRED
        r_missing = client.post("/api/v1/geo/search", json=body)
        assert r_missing.status_code == 401
        assert r_missing.json()["error"]["code"] == "DEVICE_ID_REQUIRED"
        assert r_missing.headers.get("X-Request-Id")

        # 2. Malformed X-Device-Id -> 401 DEVICE_ID_REQUIRED
        r_bad_dev = client.post(
            "/api/v1/geo/search",
            json=body,
            headers={"X-Device-Id": "not-a-valid-uuidv4"},
        )
        assert r_bad_dev.status_code == 401
        assert r_bad_dev.json()["error"]["code"] == "DEVICE_ID_REQUIRED"

        # 3. Expired X-Share-Code -> 410 SESSION_EXPIRED
        r_expired = client.post(
            "/api/v1/geo/search",
            json=body,
            headers={"X-Share-Code": expired_share_code},
        )
        assert r_expired.status_code == 410
        assert r_expired.json()["error"]["code"] == "SESSION_EXPIRED"

        # 4. Invalid X-Organizer-Token -> 401 UNAUTHORIZED_ORGANIZER
        r_bad_org = client.post(
            "/api/v1/geo/search",
            json=body,
            headers={"X-Organizer-Token": "wrong-token"},
        )
        assert r_bad_org.status_code == 401
        assert r_bad_org.json()["error"]["code"] == "UNAUTHORIZED_ORGANIZER"

        # 5. Valid UUIDv4 X-Device-Id -> 200 cache miss, calls upstream once
        r_first = client.post(
            "/api/v1/geo/search",
            json=body,
            headers={"X-Device-Id": valid_device_id},
        )
        assert r_first.status_code == 200
        d1 = r_first.json()
        assert d1["cache_hit"] is False
        assert d1["cache"]["cache_hit"] is False
        assert d1["cache"]["is_stale"] is False
        assert len(d1["candidates"]) == 2
        assert d1["candidates"][0]["poi_id"] == "B023B00001"
        assert len(calls) == 1

        # 6. Second identical request with valid X-Organizer-Token -> cache hit, 0 extra HTTP calls
        r_second = client.post(
            "/api/v1/geo/search",
            json=body,
            headers={"X-Organizer-Token": organizer_token},
        )
        assert r_second.status_code == 200
        d2 = r_second.json()
        assert d2["cache_hit"] is True
        assert d2["cache"]["cache_hit"] is True
        assert d2["cache"]["is_stale"] is False
        assert len(d2["candidates"]) == 2
        assert len(calls) == 1


def test_validation_and_unexpected_error_envelope(tmp_path: Path) -> None:
    settings = _make_settings(tmp_path)
    app = create_app(settings)

    @app.get("/_test_boom")
    async def _boom() -> dict:
        raise RuntimeError("super-secret-database-password-leak")

    with TestClient(app, raise_server_exceptions=False) as client:
        r_422 = client.post(
            "/api/v1/geo/search",
            json={"city": "杭", "keyword": ""},
            headers={"X-Device-Id": "123e4567-e89b-42d3-a456-426614174000"},
        )
        assert r_422.status_code == 422
        assert r_422.json()["error"]["code"] == "VALIDATION_ERROR"
        assert r_422.headers.get("X-Request-Id")

        r_500 = client.get("/_test_boom")
        assert r_500.status_code == 500
        payload = r_500.json()
        assert payload["error"]["code"] == "INTERNAL_ERROR"
        assert payload["error"]["retryable"] is True
        assert "super-secret" not in r_500.text
        assert r_500.headers.get("X-Request-Id")


@pytest.mark.asyncio
async def test_amap_distance_type_2_discontinued_guard(tmp_path: Path) -> None:
    settings = _make_settings(tmp_path)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    try:
        gw = AmapGateway(settings, db, client=httpx.AsyncClient(transport=httpx.MockTransport(
            lambda req: httpx.Response(200, json={"status": "1", "results": []})
        )))
        with pytest.raises(ValueError, match="discontinued"):
            await gw.measure_distance(
                origins=[(30.25, 120.16)],
                destination=(30.31, 120.36),
                distance_type=2,
            )
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_qweather_shared_bucket_fuse_returns_stale_cache(tmp_path: Path) -> None:
    upstream_calls: list[str] = []

    def handler(request: httpx.Request) -> httpx.Response:
        upstream_calls.append(request.url.path)
        if request.url.path == "/v7/weather/now":
            return httpx.Response(
                200,
                json={
                    "code": "200",
                    "updateTime": "2026-12-24T12:00+08:00",
                    "now": {"temp": "12", "text": "多云", "icon": "101", "windScale": "2", "precip": "0.0"},
                },
            )
        return httpx.Response(404, json={"code": "404"})

    settings = _make_settings(tmp_path, qweather_daily_limit=1, qweather_monthly_limit=10)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    try:
        gw = QWeatherGateway(settings, db, client=client)

        # Call 1: consumes the single allowed daily quota in shared bucket qweather:weather
        data1, meta1, deg1 = await gw.get_now(30.25, 120.16, city="杭州市")
        assert data1 is not None
        assert data1["now"]["temp"] == "12"
        assert meta1["cache_hit"] is False
        assert meta1["is_stale"] is False
        assert deg1 == []
        assert upstream_calls == ["/v7/weather/now"]

        # Expire the cached weather entry so the next call must consult the quota fuse
        past_iso = (datetime.now(timezone.utc) - timedelta(hours=2)).isoformat()
        async with db.immediate_transaction() as conn:
            await conn.execute("UPDATE weather_cache SET expires_at = ?;", (past_iso,))

        # Call 2: shared quota fused -> returns stale cache without calling upstream!
        data2, meta2, deg2 = await gw.get_now(30.25, 120.16, city="杭州市")
        assert data2 is not None
        assert data2["now"]["temp"] == "12"
        assert meta2["cache_hit"] is True
        assert meta2["is_stale"] is True
        assert "WEATHER_QUOTA_CIRCUIT_OPEN" in deg2
        assert "STALE_CACHE_FALLBACK" in deg2
        assert len(upstream_calls) == 1

        # Different QWeather endpoint shares the SAME qweather:weather bucket -> fused immediately
        data3, _meta3, deg3 = await gw.get_minutely_5m(30.25, 120.16, city="杭州市")
        assert data3 is None
        assert "WEATHER_QUOTA_CIRCUIT_OPEN" in deg3
        assert len(upstream_calls) == 1
    finally:
        await client.aclose()
        await db.close()


@pytest.mark.asyncio
async def test_deepseek_whitespace_defense_and_in_memory_vision(tmp_path: Path) -> None:
    captured_payloads: list[dict] = []
    call_index = 0

    def handler(request: httpx.Request) -> httpx.Response:
        nonlocal call_index
        call_index += 1
        body = json.loads(request.content.decode("utf-8"))
        captured_payloads.append(body)
        if call_index <= 2:
            # First two calls simulate DeepSeek whitespace-only content bug
            return httpx.Response(200, json={"choices": [{"message": {"content": "   \u0020  "}}]})
        return httpx.Response(
            200,
            json={"choices": [{"message": {"content": '{"items": ["番茄牛腩"], "ok": true}'}}]},
        )

    settings = _make_settings(tmp_path)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    try:
        gw = DeepSeekGateway(settings, db, client=client)

        # 1. Whitespace-only defense retries once (2 total HTTP calls) and returns None cleanly
        res_empty = await gw.chat_json("sys", "user")
        assert res_empty is None
        assert call_index == 2

        # 2. Vision call sends base64 data URL strictly in memory without creating files
        fake_png = b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR"
        before_files = {p.name for p in tmp_path.iterdir()}
        res_vision = await gw.chat_vision_json(
            "sys",
            "识别菜单",
            image_bytes=fake_png,
            mime_type="image/png",
        )
        after_files = {p.name for p in tmp_path.iterdir()}
        assert res_vision == {"items": ["番茄牛腩"], "ok": True}
        assert before_files == after_files

        expected_b64 = base64.b64encode(fake_png).decode("ascii")
        user_content = captured_payloads[-1]["messages"][1]["content"]
        assert user_content[1]["type"] == "image_url"
        assert user_content[1]["image_url"]["url"] == f"data:image/png;base64,{expected_b64}"
    finally:
        await client.aclose()
        await db.close()


def test_local_holiday_status_2026_zero_network() -> None:
    info, degradations = get_holiday_status(date(2026, 10, 1))
    assert degradations == []
    assert info is not None
    assert info["date"] == "2026-10-01"
    assert info["is_holiday"] is True
    assert info["badge_text"]

    work_info, work_deg = get_holiday_status(date(2026, 12, 24))
    assert work_deg == []
    assert work_info is not None
    assert work_info["weekday_label"] == "周四"
    assert work_info["is_workday"] is True
    assert work_info["badge_text"]


@pytest.mark.asyncio
async def test_qweather_lookup_city_center_cache_suffix_and_stale_fallback(tmp_path: Path) -> None:
    calls: list[tuple[str, dict[str, str]]] = []

    def handler(request: httpx.Request) -> httpx.Response:
        params = dict(request.url.params)
        calls.append((request.url.path, params))
        if request.url.path == "/geo/v2/city/lookup":
            loc = params.get("location")
            assert params.get("range") == "cn"
            if loc == "安吉县":
                return httpx.Response(
                    200,
                    json={
                        "code": "200",
                        "location": [
                            {"name": "安吉", "id": "101210202", "lat": "30.63197", "lon": "119.68789"}
                        ],
                    },
                )
            if loc == "迪庆州":
                return httpx.Response(200, json={"code": "404"})
            if loc == "迪庆":
                return httpx.Response(
                    200,
                    json={
                        "code": "200",
                        "location": [
                            {"name": "迪庆", "id": "101291301", "lat": "27.82685", "lon": "99.70646"}
                        ],
                    },
                )
        return httpx.Response(404, json={"code": "404"})

    settings = _make_settings(tmp_path, qweather_daily_limit=3, qweather_monthly_limit=3)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    try:
        gw = QWeatherGateway(settings, db, client=client)

        # 1. 14-city fast table hit -> zero upstream calls
        hz_coords, hz_degs = await gw.lookup_city_center("杭州市")
        assert hz_coords == (30.2741, 120.1551)
        assert hz_degs == []
        assert len(calls) == 0

        # 2. County lookup -> hits QWeather /geo/v2/city/lookup and caches in geo_search_cache
        aj_coords, aj_degs = await gw.lookup_city_center("安吉县")
        assert aj_coords == (30.63197, 119.68789)
        assert aj_degs == []
        assert len(calls) == 1

        # Second call hits SQLite cache -> zero extra network calls
        aj_coords2, aj_degs2 = await gw.lookup_city_center("安吉县")
        assert aj_coords2 == (30.63197, 119.68789)
        assert aj_degs2 == []
        assert len(calls) == 1

        # 3. Admin suffix retry ("迪庆州" -> 404 -> "迪庆" -> 200)
        dq_coords, dq_degs = await gw.lookup_city_center("迪庆州")
        assert dq_coords == (27.82685, 99.70646)
        assert dq_degs == []
        assert len(calls) == 3

        # Verify zero amap:search quota was consumed
        quotas = await db.get_quota_snapshot(limits=settings.default_quota_limits())
        amap_search = next(q for q in quotas if q["quota_bucket"] == "amap:search")
        assert amap_search["day_call_count"] == 0
        assert amap_search["call_count"] == 0

        # 4. Expire 安吉县 cache while qweather:weather quota is now exhausted (3/3) -> stale fallback!
        past = (datetime.now(timezone.utc) - timedelta(days=40)).isoformat()
        async with db.immediate_transaction() as conn:
            await conn.execute(
                "UPDATE geo_search_cache SET expires_at = ? WHERE cache_key = ?;",
                (past, "city_center:安吉县"),
            )
        stale_coords, stale_degs = await gw.lookup_city_center("安吉县")
        assert stale_coords == (30.63197, 119.68789)
        assert "WEATHER_QUOTA_CIRCUIT_OPEN" in stale_degs
        assert "STALE_CACHE_FALLBACK" in stale_degs
        assert len(calls) == 3
    finally:
        await client.aclose()
        await db.close()


@pytest.mark.asyncio
async def test_amap_search_landmarks_optional_types_and_cache_isolation(tmp_path: Path) -> None:
    calls: list[dict[str, str]] = []

    def handler(request: httpx.Request) -> httpx.Response:
        params = dict(request.url.params)
        calls.append(params)
        if params.get("types") == "050000|050500":
            return httpx.Response(
                200,
                json={
                    "status": "1",
                    "pois": [
                        {
                            "id": "B0FOOD001",
                            "name": "外婆家(滨江店)",
                            "address": "江汉路1515号",
                            "adname": "滨江区",
                            "location": "120.212100,30.208200",
                            "typecode": "050100",
                            "business": {"rating": "4.7", "cost": "85"},
                        }
                    ],
                },
            )
        return httpx.Response(200, json=_amap_v5_text_payload())

    settings = _make_settings(tmp_path)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    try:
        gw = AmapGateway(settings, db, client=client)

        plain, _, _ = await gw.search_landmarks("杭州市", "文泽路", 5)
        assert plain[0]["poi_id"] == "B023B00001"
        assert "types" not in calls[0]

        typed, _, _ = await gw.search_landmarks("杭州市", "文泽路", 5, types="050000|050500")
        assert typed[0]["poi_id"] == "B0FOOD001"
        assert typed[0]["avg_cost"] == 85
        assert calls[1].get("types") == "050000|050500"
        assert len(calls) == 2

        # Repeated typed call hits its isolated cache entry
        typed2, meta2, _ = await gw.search_landmarks("杭州市", "文泽路", 5, types="050000|050500")
        assert meta2["cache_hit"] is True
        assert typed2[0]["poi_id"] == "B0FOOD001"
        assert len(calls) == 2
    finally:
        await client.aclose()
        await db.close()


@pytest.mark.asyncio
async def test_deepseek_thinking_disabled_max_tokens_and_truncation_no_retry(
    tmp_path: Path,
    caplog: pytest.LogCaptureFixture,
) -> None:
    captured_payloads: list[dict] = []
    call_count = 0

    def handler(request: httpx.Request) -> httpx.Response:
        nonlocal call_count
        call_count += 1
        body = json.loads(request.content.decode("utf-8"))
        captured_payloads.append(body)
        if call_count == 1:
            return httpx.Response(
                200,
                json={
                    "choices": [{"message": {"content": '{"ok": true}'}, "finish_reason": "stop"}],
                    "usage": {"prompt_tokens": 11, "completion_tokens": 7, "total_tokens": 18},
                },
            )
        if call_count == 2:
            # Truncated output must return None immediately with NO retry.
            return httpx.Response(
                200,
                json={
                    "choices": [{"message": {"content": '{"items": ["截断'}, "finish_reason": "length"}],
                    "usage": {"prompt_tokens": 120, "completion_tokens": 4096, "total_tokens": 4216},
                },
            )
        # Truncated empty/whitespace output must also NOT retry.
        return httpx.Response(
            200,
            json={
                "choices": [{"message": {"content": "   "}, "finish_reason": "length"}],
                "usage": {"prompt_tokens": 50, "completion_tokens": 4096, "total_tokens": 4146},
            },
        )

    settings = _make_settings(tmp_path)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    try:
        gw = DeepSeekGateway(settings, db, client=client)

        with caplog.at_level(logging.INFO, logger="app.gateways.deepseek"):
            ok_res = await gw.chat_json("sys", "user")
            assert ok_res == {"ok": True}
            assert captured_payloads[0]["thinking"] == {"type": "disabled"}
            assert captured_payloads[0]["max_tokens"] == 8192

            trunc_res = await gw.chat_json("sys", "poi-batch", max_tokens=4096)
            assert trunc_res is None
            assert call_count == 2  # NO retry on finish_reason == "length"
            assert captured_payloads[1]["thinking"] == {"type": "disabled"}
            assert captured_payloads[1]["max_tokens"] == 4096

            trunc_ws = await gw.chat_json("sys", "poi-batch-ws", max_tokens=4096)
            assert trunc_ws is None
            assert call_count == 3  # NO retry even when truncated content is whitespace

        assert any(
            "finish_reason=length" in rec.message and "completion_tokens=4096" in rec.message
            for rec in caplog.records
        )
        assert any(
            "prompt_tokens=11" in rec.message and "total_tokens=18" in rec.message
            for rec in caplog.records
        )
    finally:
        await client.aclose()
        await db.close()


@pytest.mark.asyncio
async def test_deepseek_whitespace_retry_respects_end_to_end_deadline(tmp_path: Path) -> None:
    recorded_timeouts: list[dict] = []
    attempt_num = 0

    async def slow_ws_handler(request: httpx.Request) -> httpx.Response:
        nonlocal attempt_num
        attempt_num += 1
        recorded_timeouts.append(dict(request.extensions.get("timeout", {})))
        if attempt_num == 1:
            await asyncio.sleep(0.35)
        return httpx.Response(
            200,
            json={"choices": [{"message": {"content": "   "}, "finish_reason": "stop"}]},
        )

    settings = _make_settings(tmp_path)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(slow_ws_handler))
    try:
        gw = DeepSeekGateway(settings, db, client=client)

        # Case 1: total timeout=1.0s, attempt 1 takes 0.35s -> attempt 2 runs with smaller remaining read timeout
        res = await gw.chat_json("sys", "user", timeout=1.0)
        assert res is None
        assert attempt_num == 2
        assert recorded_timeouts[0]["read"] == pytest.approx(1.0, abs=0.05)
        assert recorded_timeouts[1]["read"] <= 0.75
        assert recorded_timeouts[1]["read"] > 0.2

        # Case 2: total timeout=0.45s, attempt 1 takes 0.35s -> remaining <= 0.2s -> stops without retry
        attempt_num = 0
        recorded_timeouts.clear()
        res_exhausted = await gw.chat_json("sys", "user", timeout=0.45)
        assert res_exhausted is None
        assert attempt_num == 1
    finally:
        await client.aclose()
        await db.close()


@pytest.mark.asyncio
async def test_llm_callsite_max_tokens_overrides_and_stream_default(tmp_path: Path) -> None:
    from app.agent.tools import analyze_chat_screenshot, analyze_menu_image
    from app.schemas.party import HardAvoidTag
    from app.schemas.travel_ai import MenuAnalyzeMode
    from app.services.lifecycle import parse_wechat_text

    seen_payloads: list[dict] = []

    def handler(request: httpx.Request) -> httpx.Response:
        body = json.loads(request.content.decode("utf-8"))
        seen_payloads.append(body)
        if body.get("stream"):
            sse = (
                'data: {"choices":[{"delta":{"content":"   "},"finish_reason":"length"}],'
                '"usage":{"prompt_tokens":10,"completion_tokens":8192,"total_tokens":8202}}\n\n'
                "data: [DONE]\n\n"
            )
            return httpx.Response(200, text=sse, headers={"content-type": "text/event-stream"})
        return httpx.Response(
            200,
            json={"choices": [{"message": {"content": '{"drafts":[],"dishes":[]}'}, "finish_reason": "stop"}]},
        )

    settings = _make_settings(tmp_path)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    try:
        gw = DeepSeekGateway(settings, db, client=client)
        fake_png = b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR"

        await analyze_chat_screenshot(gw, fake_png, "image/png", city="杭州市")
        assert seen_payloads[-1]["max_tokens"] == 16384
        assert seen_payloads[-1]["thinking"] == {"type": "disabled"}

        await analyze_menu_image(
            gw,
            fake_png,
            "image/png",
            mode=MenuAnalyzeMode.SOLO,
            session_id=None,
            hard_avoid_tags=[HardAvoidTag.NO_SPICY],
            guest_count=4,
        )
        assert seen_payloads[-1]["max_tokens"] == 16384

        await parse_wechat_text(gw, "杭州市", "小明：我在文泽路，预算100")
        assert seen_payloads[-1]["max_tokens"] == 16384

        stream_events = [
            ev
            async for ev in gw.stream_chat_with_tools(
                messages=[{"role": "user", "content": "hi"}],
                tools=[],
            )
        ]
        assert seen_payloads[-1]["max_tokens"] == 8192
        assert seen_payloads[-1]["thinking"] == {"type": "disabled"}
        # Truncated empty stream must NOT retry (only 1 stream request sent)
        stream_requests = [p for p in seen_payloads if p.get("stream")]
        assert len(stream_requests) == 1
        assert stream_events[-1].type == "error"
        assert stream_events[-1].error == "truncated_empty_response"
    finally:
        await client.aclose()
        await db.close()


@pytest.mark.asyncio
async def test_amap_and_qweather_override_shared_client_timeout(tmp_path: Path) -> None:
    seen_timeouts: dict[str, dict] = {}

    def handler(request: httpx.Request) -> httpx.Response:
        seen_timeouts[request.url.host] = dict(request.extensions.get("timeout", {}))
        if request.url.host == "restapi.amap.com":
            return httpx.Response(200, json=_amap_v5_text_payload())
        return httpx.Response(
            200,
            json={
                "code": "200",
                "updateTime": "2026-12-30T12:00+08:00",
                "now": {"temp": "10", "text": "晴", "icon": "100", "windScale": "2", "precip": "0.0"},
            },
        )

    settings = _make_settings(tmp_path)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    # Intentionally inject a loose 15.0s client like main.py does.
    shared_client = httpx.AsyncClient(
        transport=httpx.MockTransport(handler),
        timeout=httpx.Timeout(15.0, connect=10.0),
    )
    try:
        amap = AmapGateway(settings, db, client=shared_client)
        qw = QWeatherGateway(settings, db, client=shared_client)

        await amap.search_landmarks("杭州市", "文泽路", 5)
        await qw.get_now(30.25, 120.16, city="杭州市")

        assert seen_timeouts["restapi.amap.com"]["read"] == 8.0
        assert seen_timeouts["restapi.amap.com"]["connect"] == 4.0
        assert seen_timeouts["test-qw.example.invalid"]["read"] == 6.0
        assert seen_timeouts["test-qw.example.invalid"]["connect"] == 3.0
    finally:
        await shared_client.aclose()
        await db.close()


@pytest.mark.asyncio
async def test_stream_incomplete_tool_call_eof_emits_error_not_tool_calls(tmp_path: Path) -> None:
    def handler(request: httpx.Request) -> httpx.Response:
        # Clean EOF mid-tool-call: NO finish_reason and NO [DONE] sentinel.
        sse = (
            'data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"c1","type":"function",'
            '"function":{"name":"search_places","arguments":"{\\"keyword\\":\\"火"}}]}}]}\n\n'
        )
        return httpx.Response(200, text=sse, headers={"content-type": "text/event-stream"})

    settings = _make_settings(tmp_path)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    try:
        gw = DeepSeekGateway(settings, db, client=client)
        events = [
            ev
            async for ev in gw.stream_chat_with_tools(
                messages=[{"role": "user", "content": "帮我搜火锅"}],
                tools=[],
            )
        ]
        assert not any(ev.type == "tool_calls_complete" for ev in events)
        assert not any(ev.type == "done" for ev in events)
        assert events[-1].type == "error"
        assert events[-1].error == "incomplete_stream"
        assert events[-1].finish_reason is None
    finally:
        await client.aclose()
        await db.close()


@pytest.mark.asyncio
async def test_amap_no_quota_burn_on_missing_key_or_cancelled_wait(tmp_path: Path) -> None:
    def handler(request: httpx.Request) -> httpx.Response:
        if request.url.path == "/v5/place/text":
            return httpx.Response(200, json=_amap_v5_text_payload())
        return httpx.Response(200, json={"status": "1", "results": [{"origin_id": "1", "distance": "1000", "duration": "300"}]})

    # Case 1: missing amap_web_key must NOT charge search or lbs quota
    settings_no_key = _make_settings(tmp_path, amap_web_key="")
    db = Database(settings_no_key.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    try:
        gw = AmapGateway(settings_no_key, db, client=client)
        with pytest.raises(Exception) as exc1:
            await gw.search_landmarks("杭州市", "西湖", 5)
        assert getattr(exc1.value, "http_status", None) == 503
        with pytest.raises(Exception) as exc2:
            await gw.search_around("杭州市", 30.25, 120.16, "050000")
        assert getattr(exc2.value, "http_status", None) == 503
        with pytest.raises(Exception) as exc3:
            await gw.measure_distance([(30.25, 120.16)], (30.26, 120.17), distance_type=1)
        assert getattr(exc3.value, "http_status", None) == 503
        assert await gw.plan_transit((30.25, 120.16), (30.26, 120.17), "杭州市") is None
        assert await gw.plan_bicycling((30.25, 120.16), (30.26, 120.17)) is None

        quotas = await db.get_quota_snapshot(limits=settings_no_key.default_quota_limits())
        amap_search = next(q for q in quotas if q["quota_bucket"] == "amap:search")
        amap_lbs = next(q for q in quotas if q["quota_bucket"] == "amap:lbs")
        assert amap_search["call_count"] == 0
        assert amap_lbs["call_count"] == 0
    finally:
        await client.aclose()
        await db.close()

    # Case 2: task cancelled while waiting in token bucket must NOT charge quota
    settings_key = _make_settings(tmp_path / "cancel", amap_qps_limit=2.0)
    db2 = Database(settings_key.resolved_db_path)
    await db2.init_db()
    client2 = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    try:
        gw2 = AmapGateway(settings_key, db2, client=client2)
        # Consume immediate slot so the next call has to sleep ~0.5s in token bucket.
        await gw2._bucket.acquire(priority=0)

        t_cancelled = asyncio.create_task(gw2.search_landmarks("杭州市", "取消排队", 5))
        await asyncio.sleep(0.05)
        t_cancelled.cancel()
        with pytest.raises(asyncio.CancelledError):
            await t_cancelled

        await asyncio.sleep(0.05)
        quotas2 = await db2.get_quota_snapshot(limits=settings_key.default_quota_limits())
        amap_search2 = next(q for q in quotas2 if q["quota_bucket"] == "amap:search")
        assert amap_search2["call_count"] == 0
    finally:
        await client2.aclose()
        await db2.close()


@pytest.mark.asyncio
async def test_amap_token_bucket_serves_foreground_priority_first() -> None:
    from app.gateways.amap import AsyncTokenBucket

    bucket = AsyncTokenBucket(rate=2.0)
    order: list[str] = []

    # Occupy the immediate token so queued callers wait for the next 0.5s ticks.
    await bucket.acquire(priority=0)

    async def waiter(label: str, prio: int) -> None:
        await bucket.acquire(priority=prio)
        order.append(label)

    bg1 = asyncio.create_task(waiter("bg1", 1))
    bg2 = asyncio.create_task(waiter("bg2", 1))
    await asyncio.sleep(0.02)
    fg = asyncio.create_task(waiter("fg", 0))

    await asyncio.gather(bg1, bg2, fg)
    assert order == ["fg", "bg1", "bg2"]


@pytest.mark.asyncio
async def test_amap_search_around_stale_fallback_on_quota_and_error(tmp_path: Path) -> None:
    mode = "ok"

    def handler(request: httpx.Request) -> httpx.Response:
        if mode == "ok":
            return httpx.Response(
                200,
                json={
                    "status": "1",
                    "pois": [
                        {
                            "id": "B0AROUND1",
                            "name": "老头儿油爆虾",
                            "address": "江汉路",
                            "adname": "滨江区",
                            "location": "120.212100,30.208200",
                            "typecode": "050100",
                            "business": {"rating": "4.6", "cost": "75"},
                        }
                    ],
                },
            )
        return httpx.Response(500, json={"status": "0", "infocode": "10001"})

    settings = _make_settings(tmp_path, amap_search_daily_limit=1, amap_search_monthly_limit=10)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    try:
        gw = AmapGateway(settings, db, client=client)

        fresh = await gw.search_around("杭州市", 30.2081, 120.2121, "050000", radius=1500)
        assert len(fresh) == 1 and fresh[0]["poi_id"] == "B0AROUND1"

        # Expire cache while quota is exhausted (1/1) -> stale fallback succeeds
        past = (datetime.now(timezone.utc) - timedelta(days=30)).isoformat()
        async with db.immediate_transaction() as conn:
            await conn.execute("UPDATE geo_search_cache SET expires_at = ?;", (past,))

        stale_on_quota = await gw.search_around("杭州市", 30.2081, 120.2121, "050000", radius=1500)
        assert len(stale_on_quota) == 1 and stale_on_quota[0]["poi_id"] == "B0AROUND1"

        # Raise quota and trigger upstream 500 -> stale fallback still succeeds
        gw.settings = _make_settings(tmp_path, amap_search_daily_limit=10, amap_search_monthly_limit=10)
        mode = "fail"
        stale_on_err = await gw.search_around("杭州市", 30.2081, 120.2121, "050000", radius=1500)
        assert len(stale_on_err) == 1 and stale_on_err[0]["poi_id"] == "B0AROUND1"
    finally:
        await client.aclose()
        await db.close()


@pytest.mark.asyncio
async def test_qweather_city_agnostic_key_stale_caps_and_negative_city_cache(tmp_path: Path) -> None:
    calls: list[tuple[str, dict[str, str]]] = []

    def handler(request: httpx.Request) -> httpx.Response:
        calls.append((request.url.path, dict(request.url.params)))
        if request.url.path == "/v7/weather/now":
            return httpx.Response(
                200,
                json={
                    "code": "200",
                    "updateTime": "2026-12-30T12:00+08:00",
                    "now": {"temp": "18", "text": "晴", "icon": "100", "windScale": "2", "precip": "0.0"},
                },
            )
        if request.url.path == "/v7/minutely/5m":
            return httpx.Response(
                200,
                json={"code": "200", "summary": "未来两小时无雨", "minutely": []},
            )
        if request.url.path.startswith("/weatheralert/v1/current/"):
            return httpx.Response(200, json={"code": "200", "alerts": []})
        if request.url.path == "/geo/v2/city/lookup":
            return httpx.Response(200, json={"code": "404"})
        return httpx.Response(404, json={"code": "404"})

    settings = _make_settings(tmp_path, qweather_daily_limit=20, qweather_monthly_limit=20)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    try:
        gw = QWeatherGateway(settings, db, client=client)

        # 1. "福州市", "福州", and "" (GPS) at identical coords share the exact same geohash5 cache key
        d1, m1, _ = await gw.get_now(26.0745, 119.2965, city="福州市")
        d2, m2, _ = await gw.get_now(26.0745, 119.2965, city="福州")
        d3, m3, _ = await gw.get_now(26.0745, 119.2965, city="")
        assert d1 is not None and d2 is not None and d3 is not None
        assert m1["cache_hit"] is False
        assert m2["cache_hit"] is True
        assert m3["cache_hit"] is True
        assert sum(1 for p, _ in calls if p == "/v7/weather/now") == 1

        # 2. Stale caps: MINUTELY_5M/ALERT capped at 2h; NOW capped at 24h
        await gw.get_minutely_5m(26.0745, 119.2965, city="福州市")
        await gw.get_alerts(26.0745, 119.2965, city="福州市")
        # Expire everything by 3 hours -> MINUTELY_5M & ALERT rejected as too stale, NOW still accepted
        three_h_ago = (datetime.now(timezone.utc) - timedelta(hours=3)).isoformat()
        async with db.immediate_transaction() as conn:
            await conn.execute("UPDATE weather_cache SET expires_at = ?;", (three_h_ago,))
        # Exhaust quota so gateway can only serve stale cache if within cap
        gw.settings = _make_settings(tmp_path, qweather_daily_limit=1, qweather_monthly_limit=1)

        now_stale, now_meta, now_deg = await gw.get_now(26.0745, 119.2965, city="福州市")
        assert now_stale is not None and now_meta["is_stale"] is True
        assert "STALE_CACHE_FALLBACK" in now_deg

        min_stale, min_meta, _ = await gw.get_minutely_5m(26.0745, 119.2965, city="福州市")
        assert min_stale is None and min_meta["is_stale"] is False

        alert_stale, alert_meta, _ = await gw.get_alerts(26.0745, 119.2965, city="福州市")
        assert alert_stale == [] and alert_meta["is_stale"] is False

        # Expire NOW by 25 hours -> rejected beyond 24h stale cap
        twenty_five_h_ago = (datetime.now(timezone.utc) - timedelta(hours=25)).isoformat()
        async with db.immediate_transaction() as conn:
            await conn.execute("UPDATE weather_cache SET expires_at = ? WHERE endpoint_kind = 'NOW';", (twenty_five_h_ago,))
        now_too_old, now_old_meta, _ = await gw.get_now(26.0745, 119.2965, city="福州市")
        assert now_too_old is None and now_old_meta["is_stale"] is False

        # 3. Unknown city negative cache (1h) prevents repeated upstream quota burn
        gw.settings = _make_settings(tmp_path, qweather_daily_limit=20, qweather_monthly_limit=20)
        geo_before = sum(1 for p, _ in calls if p == "/geo/v2/city/lookup")
        c1, deg1 = await gw.lookup_city_center("不存在的星城")
        assert c1 is None and "WEATHER_UNAVAILABLE_SKIPPED" in deg1
        geo_after_first = sum(1 for p, _ in calls if p == "/geo/v2/city/lookup")
        assert geo_after_first == geo_before + 1

        c2, deg2 = await gw.lookup_city_center("不存在的星城")
        assert c2 is None and "WEATHER_UNAVAILABLE_SKIPPED" in deg2
        geo_after_second = sum(1 for p, _ in calls if p == "/geo/v2/city/lookup")
        assert geo_after_second == geo_after_first

        cached_neg = await db.get_geo_cache("city_center:不存在的星城", allow_stale=False)
        assert cached_neg.hit is True
        assert cached_neg.value == [{"not_found": True}]
        assert 3500 <= cached_neg.ttl_seconds_remaining <= 3600
    finally:
        await client.aclose()
        await db.close()


@pytest.mark.asyncio
async def test_amap_search_around_keyword_zero_quota_hit_and_isolated_cache(tmp_path: Path) -> None:
    calls: list[dict[str, str]] = []

    def handler(request: httpx.Request) -> httpx.Response:
        params = dict(request.url.params)
        calls.append(params)
        kw = params.get("keywords", "")
        if not kw:
            return httpx.Response(
                200,
                json={
                    "status": "1",
                    "pois": [
                        {
                            "id": "B0BASE1",
                            "name": "Haidilao Hotpot 湖滨店",
                            "address": "延安路258号",
                            "adname": "上城区",
                            "location": "120.163600,30.256400",
                            "typecode": "050100",
                            "business": {"rating": "4.8", "cost": "120", "keytag": "火锅"},
                        },
                        {
                            "id": "B0BASE2",
                            "name": "知味观",
                            "address": "仁和路83号",
                            "adname": "上城区",
                            "location": "120.164200,30.256800",
                            "typecode": "050100",
                            "business": {"rating": "4.5", "cost": "75", "keytag": "杭帮菜"},
                        },
                    ],
                },
            )
        return httpx.Response(
            200,
            json={
                "status": "1",
                "pois": [
                    {
                        "id": "B0KW1",
                        "name": "浅草屋日料",
                        "address": "平海路12号",
                        "adname": "上城区",
                        "location": "120.165000,30.257100",
                        "typecode": "050200",
                        "business": {"rating": "4.7", "cost": "150", "keytag": "日料 刺身"},
                    }
                ],
            },
        )

    settings = _make_settings(tmp_path)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    try:
        gw = AmapGateway(settings, db, client=client)
        base_key = "around:杭州市:30.256,120.164:050000:2000"

        # 1. Cold un-keyworded search populates base cache (1 API call)
        base_res = await gw.search_around("杭州市", 30.2564, 120.1636, "050000", radius=2000)
        assert [p["poi_id"] for p in base_res] == ["B0BASE1", "B0BASE2"]
        assert len(calls) == 1
        assert "keywords" not in calls[0]

        # 2. Blank keywords still share the exact un-keyworded cache key
        blank_res = await gw.search_around("杭州市", 30.2564, 120.1636, "050000", radius=2000, keywords="   ")
        assert [p["poi_id"] for p in blank_res] == ["B0BASE1", "B0BASE2"]
        assert len(calls) == 1

        # 3. Matching keyword (case-insensitive & multi-token across name/address/keytag) -> 0 quota hit!
        kw_hit1 = await gw.search_around(
            "杭州市", 30.2564, 120.1636, "050000", radius=2000, keywords="  HAIDILAO   "
        )
        assert [p["poi_id"] for p in kw_hit1] == ["B0BASE1"]
        kw_hit2 = await gw.search_around(
            "杭州市", 30.2564, 120.1636, "050000", radius=2000, keywords="延安路 火锅"
        )
        assert [p["poi_id"] for p in kw_hit2] == ["B0BASE1"]
        assert len(calls) == 1

        # Verify `type` field in cached items is also matched
        cached_raw = await db.get_geo_cache(base_key, allow_stale=False)
        assert cached_raw.hit and isinstance(cached_raw.value, list)
        enriched = [dict(cached_raw.value[0]), {**cached_raw.value[1], "type": "中餐馆;浙菜"}]
        await db.set_geo_cache(base_key, enriched, ttl_seconds=3600)
        kw_type_hit = await gw.search_around(
            "杭州市", 30.2564, 120.1636, "050000", radius=2000, keywords="浙菜"
        )
        assert [p["poi_id"] for p in kw_type_hit] == ["B0BASE2"]
        assert len(calls) == 1

        # 4. Non-matching keyword queries Amap with normalized keywords and caches under :kw= key
        kw_miss = await gw.search_around(
            "杭州市", 30.2564, 120.1636, "050000", radius=2000, keywords="  日料   刺身 "
        )
        assert [p["poi_id"] for p in kw_miss] == ["B0KW1"]
        assert len(calls) == 2
        assert calls[1].get("keywords") == "日料 刺身"

        # 5. Repeated keyword search hits isolated :kw= cache (0 extra API calls)
        kw_repeat = await gw.search_around(
            "杭州市", 30.2564, 120.1636, "050000", radius=2000, keywords="日料 刺身"
        )
        assert [p["poi_id"] for p in kw_repeat] == ["B0KW1"]
        assert len(calls) == 2

        # 6. Base un-keyworded cache was NEVER polluted by :kw= results
        base_check = await gw.search_around("杭州市", 30.2564, 120.1636, "050000", radius=2000)
        assert [p["poi_id"] for p in base_check] == ["B0BASE1", "B0BASE2"]
        kw_cached_entry = await db.get_geo_cache(f"{base_key}:kw=日料 刺身", allow_stale=False)
        assert kw_cached_entry.hit is True
        assert [p["poi_id"] for p in kw_cached_entry.value] == ["B0KW1"]

        quotas = await db.get_quota_snapshot(limits=settings.default_quota_limits())
        amap_search = next(q for q in quotas if q["quota_bucket"] == "amap:search")
        assert amap_search["call_count"] == 2
    finally:
        await gw.close()
        await client.aclose()
        await db.close()


@pytest.mark.asyncio
async def test_amap_gateway_close_cancels_drainer_cleanly(tmp_path: Path) -> None:
    settings = _make_settings(tmp_path, amap_qps_limit=2.0)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(lambda req: httpx.Response(200, json={"status": "1"})))
    try:
        gw = AmapGateway(settings, db, client=client)
        # Occupy the immediate token so queued waiters spawn the background _drainer task.
        await gw._bucket.acquire(priority=0)
        waiter1 = asyncio.create_task(gw._bucket.acquire(priority=1))
        waiter2 = asyncio.create_task(gw._bucket.acquire(priority=1))
        await asyncio.sleep(0.02)

        drainer = gw._bucket._drainer
        assert drainer is not None and not drainer.done()

        await gw.close()
        assert gw._bucket._drainer is None
        assert drainer.done()

        for waiter in (waiter1, waiter2):
            with pytest.raises(asyncio.CancelledError):
                await waiter

        # Calling close() again is idempotent.
        await gw.close()
    finally:
        await client.aclose()
        await db.close()


@pytest.mark.asyncio
async def test_amap_reverse_geocode_lbs_quota_grid_cache_municipality_and_degrade(
    tmp_path: Path,
) -> None:
    calls: list[tuple[str, dict[str, str]]] = []
    mode = "hangzhou"

    def handler(request: httpx.Request) -> httpx.Response:
        calls.append((request.url.path, dict(request.url.params)))
        if mode == "hangzhou":
            return httpx.Response(
                200,
                json={
                    "status": "1",
                    "regeocode": {
                        "formatted_address": "浙江省杭州市上城区延安路258号",
                        "addressComponent": {
                            "province": "浙江省",
                            "city": "杭州市",
                            "district": "上城区",
                            "township": "湖滨街道",
                            "streetNumber": {"street": "延安路", "number": "258号"},
                        },
                    },
                },
            )
        if mode == "beijing":
            return httpx.Response(
                200,
                json={
                    "status": "1",
                    "regeocode": {
                        "formatted_address": "北京市朝阳区望京街道",
                        "addressComponent": {
                            "province": "北京市",
                            "city": [],
                            "district": "朝阳区",
                            "township": [],
                            "streetNumber": {"street": [], "number": []},
                        },
                    },
                },
            )
        return httpx.Response(500, json={"status": "0", "infocode": "10001"})

    settings = _make_settings(tmp_path)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    try:
        gw = AmapGateway(settings, db, client=client)

        # Invalid coords rejected without quota or HTTP call
        with pytest.raises(ValueError):
            await gw.reverse_geocode(gcj02_lat=float("nan"), gcj02_lng=120.16)
        with pytest.raises(ValueError):
            await gw.reverse_geocode(gcj02_lat=95.0, gcj02_lng=120.16)
        assert len(calls) == 0

        # 1. Normal city reverse geocode -> uses LBS bucket, NOT search bucket
        c1, m1, d1 = await gw.reverse_geocode(gcj02_lat=30.256412, gcj02_lng=120.163621)
        assert d1 == []
        assert m1["cache_hit"] is False
        assert m1["is_stale"] is False
        assert c1 == {
            "name": "延安路258号",
            "address": "浙江省杭州市上城区延安路258号",
            "district": "上城区",
            "city": "杭州市",
            "gcj02_lat": 30.256412,
            "gcj02_lng": 120.163621,
        }
        assert len(calls) == 1
        assert calls[0][0] == "/v3/geocode/regeo"
        assert calls[0][1]["location"] == "120.163621,30.256412"
        assert calls[0][1]["extensions"] == "base"
        assert calls[0][1]["key"] == "test-amap-key"

        # 2. Same 3-decimal grid hits cache (0 extra HTTP calls) and keeps caller coords
        c2, m2, d2 = await gw.reverse_geocode(gcj02_lat=30.256488, gcj02_lng=120.163689)
        assert d2 == []
        assert m2["cache_hit"] is True
        assert m2["is_stale"] is False
        assert c2["name"] == "延安路258号"
        assert c2["gcj02_lat"] == 30.256488
        assert c2["gcj02_lng"] == 120.163689
        assert len(calls) == 1

        # 3. Municipality returns city: [] -> falls back to province, strips prefix for name
        mode = "beijing"
        c3, m3, d3 = await gw.reverse_geocode(gcj02_lat=39.9928, gcj02_lng=116.4810)
        assert d3 == []
        assert m3["cache_hit"] is False
        assert c3["city"] == "北京市"
        assert c3["district"] == "朝阳区"
        assert c3["name"] == "朝阳区望京街道"
        assert len(calls) == 2

        # 4. Quota audit: amap:lbs consumed 2 calls, amap:search consumed 0
        quotas = await db.get_quota_snapshot(limits=settings.default_quota_limits())
        amap_search = next(q for q in quotas if q["quota_bucket"] == "amap:search")
        amap_lbs = next(q for q in quotas if q["quota_bucket"] == "amap:lbs")
        assert amap_search["call_count"] == 0
        assert amap_lbs["call_count"] == 2

        # 5. Expire Hangzhou cache and fail upstream -> serves stale fallback
        past = (datetime.now(timezone.utc) - timedelta(days=30)).isoformat()
        async with db.immediate_transaction() as conn:
            await conn.execute(
                "UPDATE geo_search_cache SET expires_at = ? WHERE cache_key = ?;",
                (past, "regeo:30.256,120.164"),
            )
        mode = "fail"
        c_stale, m_stale, d_stale = await gw.reverse_geocode(
            gcj02_lat=30.256412,
            gcj02_lng=120.163621,
        )
        assert c_stale["name"] == "延安路258号"
        assert m_stale["cache_hit"] is True
        assert m_stale["is_stale"] is True
        assert "STALE_CACHE_FALLBACK" in d_stale

        # 6. Upstream error with NO stale cache -> degrades cleanly to 当前位置
        c_deg, m_deg, d_deg = await gw.reverse_geocode(gcj02_lat=26.0745, gcj02_lng=119.2965)
        assert c_deg == {
            "name": "当前位置",
            "address": "",
            "district": "",
            "city": "",
            "gcj02_lat": 26.0745,
            "gcj02_lng": 119.2965,
        }
        assert m_deg == {"cache_hit": False, "is_stale": False}
        assert d_deg == ["AMAP_NEARBY_UNAVAILABLE"]
    finally:
        await gw.close()
        await client.aclose()
        await db.close()


def test_geo_regeo_route_auth_and_openapi_unchanged(tmp_path: Path) -> None:
    calls: list[httpx.Request] = []

    def handler(request: httpx.Request) -> httpx.Response:
        calls.append(request)
        if request.url.path == "/v3/geocode/regeo":
            return httpx.Response(
                200,
                json={
                    "status": "1",
                    "regeocode": {
                        "formatted_address": "福建省福州市鼓楼区东街口100号",
                        "addressComponent": {
                            "province": "福建省",
                            "city": "福州市",
                            "district": "鼓楼区",
                            "township": "鼓东街道",
                            "streetNumber": {"street": "东街口", "number": "100号"},
                        },
                    },
                },
            )
        return httpx.Response(404, json={"status": "0"})

    settings = _make_settings(tmp_path)
    mock_client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    app = create_app(settings, http_client=mock_client)
    valid_share_code = "23456789EF"

    # OpenAPI schema must remain at exact 28 paths / 31 ops (route excluded from schema).
    schema = app.openapi()
    paths = schema["paths"]
    assert "/api/v1/geo/regeo" not in paths
    assert len(paths) == 28
    http_methods = {"get", "post", "put", "patch", "delete"}
    op_count = sum(
        1 for item in paths.values() for method in item.keys() if method.lower() in http_methods
    )
    assert op_count == 31

    with TestClient(app) as client:
        client.portal.call(
            lambda: _seed_session(
                app.state.db,
                session_id="sess_regeo_001",
                share_code=valid_share_code,
                organizer_token="org_regeo_token_test",
                expires_delta=timedelta(days=5),
            )
        )

        # Missing auth -> 401
        r_unauth = client.post("/api/v1/geo/regeo", json={"lat": 26.0822, "lng": 119.3022})
        assert r_unauth.status_code == 401
        assert r_unauth.json()["error"]["code"] == "DEVICE_ID_REQUIRED"

        # Invalid coords -> 422
        r_bad = client.post(
            "/api/v1/geo/regeo",
            json={"lat": 120.0, "lng": 119.3022},
            headers={"X-Share-Code": valid_share_code},
        )
        assert r_bad.status_code == 422
        assert r_bad.json()["error"]["code"] == "VALIDATION_ERROR"

        # First call with X-Share-Code -> 200 cache miss
        r1 = client.post(
            "/api/v1/geo/regeo",
            json={"lat": 26.08221, "lng": 119.30221, "city": "福州市"},
            headers={"X-Share-Code": valid_share_code},
        )
        assert r1.status_code == 200
        assert r1.json() == {
            "candidate": {
                "name": "东街口100号",
                "address": "福建省福州市鼓楼区东街口100号",
                "district": "鼓楼区",
                "city": "福州市",
                "gcj02_lat": 26.08221,
                "gcj02_lng": 119.30221,
            },
            "cache_hit": False,
        }
        assert len(calls) == 1

        # Second call inside same 3-decimal grid -> cache hit, 0 extra HTTP call
        r2 = client.post(
            "/api/v1/geo/regeo",
            json={"lat": 26.08249, "lng": 119.30249},
            headers={"X-Share-Code": valid_share_code},
        )
        assert r2.status_code == 200
        assert r2.json()["cache_hit"] is True
        assert r2.json()["candidate"]["name"] == "东街口100号"
        assert r2.json()["candidate"]["gcj02_lat"] == 26.08249
        assert r2.json()["candidate"]["gcj02_lng"] == 119.30249
        assert len(calls) == 1
