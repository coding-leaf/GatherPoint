"""Offline end-to-end tests for Slice 1C (Tab 1 Travel + Tab 3 Multimodal AI Assistant).

Uses temporary SQLite databases and httpx.MockTransport — zero live API quota burned.
"""

from __future__ import annotations

import json
import tempfile
from datetime import date, datetime, timedelta, timezone
from pathlib import Path
from typing import Any

import httpx
import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.gateways.holiday import get_holiday_status
from app.main import create_app

_DEVICE_A = "11111111-1111-4111-8111-111111111111"
_DEVICE_B = "22222222-2222-4222-8222-222222222222"

_VALID_PNG_HEADER = b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR\x00\x00\x00\x01\x00\x00\x00\x01\x08\x02\x00\x00\x00\x90wS\xde"
_VALID_JPEG_BYTES = b"\xff\xd8\xff\xe0\x00\x10JFIF\x00\x01\x01\x00\x00\x01\x00\x01\x00\x00\xff\xd9"


def _make_png_bytes(size: int) -> bytes:
    if size <= len(_VALID_PNG_HEADER):
        return _VALID_PNG_HEADER
    return _VALID_PNG_HEADER + (b"\x00" * (size - len(_VALID_PNG_HEADER)))


def _make_settings(tmp_path: Path, **overrides: Any) -> Settings:
    defaults: dict[str, Any] = dict(
        _env_file=None,
        amap_web_key="TEST_AMAP_KEY",
        amap_qps_limit=10.0,
        amap_search_monthly_limit=4500,
        amap_search_daily_limit=200,
        amap_lbs_monthly_limit=120000,
        amap_lbs_daily_limit=5000,
        qweather_api_host="test-qw.example.invalid",
        qweather_api_key="TEST_QW_KEY",
        qweather_monthly_limit=45000,
        qweather_daily_limit=1800,
        llm_base_url="https://llm.example.invalid/v1",
        llm_api_key="TEST_LLM_KEY",
        llm_model="deepseek-flash",
        llm_chat_daily_limit=200,
        llm_vision_daily_limit=100,
        public_base_url="https://127.0.0.1:8443",
        db_path=str(tmp_path / "gatherpoint.db"),
        checkpoint_db_path=str(tmp_path / "langgraph_checkpoints.db"),
    )
    defaults.update(overrides)
    return Settings(**defaults)


def _mock_transport(
    recorded: list[tuple[str, str, dict[str, str]]],
    *,
    llm_chat_reply: dict[str, Any] | None = None,
    llm_vision_reply: dict[str, Any] | None = None,
    nearby_omit_opentime: bool = True,
) -> httpx.MockTransport:
    def _handler(request: httpx.Request) -> httpx.Response:
        params = dict(request.url.params)
        recorded.append((request.method, str(request.url), params))
        host = request.url.host
        path = request.url.path

        # QWeather mocks
        if host == "test-qw.example.invalid":
            if path == "/geo/v2/city/lookup":
                loc = params.get("location", "")
                if loc in ("安吉县", "安吉"):
                    return httpx.Response(
                        200,
                        json={
                            "code": "200",
                            "location": [
                                {"name": "安吉", "id": "101210202", "lat": "30.63197", "lon": "119.68789"}
                            ],
                        },
                    )
                if loc in ("柳州市", "柳州"):
                    return httpx.Response(
                        200,
                        json={
                            "code": "200",
                            "location": [
                                {"name": "柳州", "id": "101300301", "lat": "24.32546", "lon": "109.41595"}
                            ],
                        },
                    )
                return httpx.Response(200, json={"code": "404"})
            if path == "/v7/weather/24h":
                base = datetime(2026, 12, 24, 13, 0, tzinfo=timezone(timedelta(hours=8)))
                hourly = []
                for idx in range(12):
                    fx = (base + timedelta(hours=idx)).isoformat()
                    temp = 17 - idx if idx < 8 else 9
                    is_rain = idx in (6, 7)
                    hourly.append(
                        {
                            "fxTime": fx,
                            "temp": str(temp),
                            "text": "小雨" if is_rain else "多云",
                            "precip": "0.6" if is_rain else "0.0",
                        }
                    )
                return httpx.Response(200, json={"code": "200", "hourly": hourly})
            if path == "/v7/weather/now":
                return httpx.Response(
                    200,
                    json={
                        "code": "200",
                        "updateTime": "2026-12-24T12:00:00+08:00",
                        "now": {
                            "temp": "14",
                            "feelsLike": "12",
                            "text": "小雨",
                            "icon": "305",
                            "precip": "0.8",
                            "humidity": "78",
                            "windDir": "东北风",
                            "windScale": "3",
                        },
                    },
                )
            if "/weatheralert/v1/current/" in path:
                return httpx.Response(
                    200,
                    json={
                        "alerts": [
                            {
                                "id": "alert-001",
                                "headline": "大风蓝色预警",
                                "eventType": {"name": "大风"},
                                "severity": "minor",
                                "description": "预计阵风6-7级，注意防风",
                                "issuedTime": "2026-12-24T10:00:00+08:00",
                                "expireTime": "2026-12-24T22:00:00+08:00",
                            }
                        ]
                    },
                )
            if path == "/v7/minutely/5m":
                base = datetime(2026, 12, 24, 12, 0, tzinfo=timezone(timedelta(hours=8)))
                return httpx.Response(
                    200,
                    json={
                        "code": "200",
                        "summary": "未来2小时有间歇小雨",
                        "minutely": [
                            {
                                "fxTime": (base + timedelta(minutes=5 * i)).isoformat(),
                                "precip": "0.2" if i < 6 else "0.0",
                                "type": "rain",
                            }
                            for i in range(24)
                        ],
                    },
                )
            if path == "/v7/indices/1d":
                return httpx.Response(
                    200,
                    json={
                        "code": "200",
                        "daily": [
                            {"type": "3", "name": "穿衣指数", "category": "较冷", "text": "建议穿夹克或风衣"},
                            {"type": "9", "name": "感冒指数", "category": "较易发", "text": "注意保暖"},
                        ],
                    },
                )
            if path == "/v7/weather/7d":
                today = datetime.now(timezone.utc).date()
                return httpx.Response(
                    200,
                    json={
                        "code": "200",
                        "daily": [
                            {
                                "fxDate": (today + timedelta(days=d)).isoformat(),
                                "tempMax": "17",
                                "tempMin": "10",
                                "textDay": "小雨",
                                "iconDay": "305",
                                "precip": "1.2",
                                "sunset": "17:04",
                            }
                            for d in range(7)
                        ],
                    },
                )
            return httpx.Response(200, json={"code": "200"})

        # Amap mocks
        if "restapi.amap.com" in host:
            if path == "/v3/distance":
                # Never allow discontinued type=2!
                assert params.get("type") != "2", f"Discontinued type=2 called on /v3/distance: {params}"
                dtype = params.get("type")
                dur = "900" if dtype == "1" else "2400"
                dist = "5200" if dtype == "1" else "3100"
                return httpx.Response(
                    200,
                    json={
                        "status": "1",
                        "results": [{"origin_id": "1", "dest_id": "1", "distance": dist, "duration": dur}],
                    },
                )
            if path == "/v3/direction/transit/integrated":
                return httpx.Response(
                    200,
                    json={
                        "status": "1",
                        "route": {
                            "taxi_cost": "22",
                            "transits": [
                                {
                                    "duration": "1500",
                                    "distance": "5800",
                                    "cost": "4",
                                    "walking_distance": "320",
                                    "segments": [
                                        {
                                            "bus": {
                                                "buslines": [{"name": "地铁1号线(文泽路--湘湖)"}]
                                            }
                                        }
                                    ],
                                }
                            ],
                        },
                    },
                )
            if path == "/v4/direction/bicycling":
                return httpx.Response(
                    200,
                    json={
                        "errcode": 0,
                        "data": {"paths": [{"duration": 1080, "distance": 4300}]},
                    },
                )
            if path in ("/v5/place/around", "/v5/place/text"):
                business: dict[str, Any] = {"rating": "4.6", "cost": "72", "tel": "0571-88888888"}
                if not nearby_omit_opentime:
                    business["opentime_today"] = "00:00-24:00"
                return httpx.Response(
                    200,
                    json={
                        "status": "1",
                        "pois": [
                            {
                                "id": "B0FFREAL01",
                                "name": "龙湖滨江天街地下停车场",
                                "location": "120.212100,30.208200",
                                "typecode": "150904",
                                "address": "江汉路1515号B2",
                                "adname": "滨江区",
                                "business": business,
                                "indoor": {"cpid": "MALL_BJ", "truefloor": "B2"},
                                "photos": [],
                            }
                        ],
                    },
                )
            return httpx.Response(200, json={"status": "1", "pois": []})

        # DeepSeek LLM mocks
        if host == "llm.example.invalid" and path == "/v1/chat/completions":
            body = json.loads(request.content.decode("utf-8"))
            is_stream = bool(body.get("stream"))
            is_vision = False
            for msg in body.get("messages", []):
                content = msg.get("content")
                if isinstance(content, list) and any(
                    isinstance(part, dict) and part.get("type") == "image_url" for part in content
                ):
                    is_vision = True
                    break

            if is_stream:
                assert body.get("thinking") == {"type": "disabled"}
                assert body.get("stream_options") == {"include_usage": True}
                messages = body.get("messages", [])
                has_tool_msg = any(m.get("role") == "tool" for m in messages)
                if not has_tool_msg and not is_vision:
                    # Round 0: emit parallel read-only tool calls (weather + parking search)
                    sse_lines = [
                        {
                            "choices": [
                                {
                                    "delta": {
                                        "tool_calls": [
                                            {
                                                "index": 0,
                                                "id": "call_w_1",
                                                "type": "function",
                                                "function": {"name": "get_weather", "arguments": '{"city":'},
                                            }
                                        ]
                                    }
                                }
                            ]
                        },
                        {
                            "choices": [
                                {
                                    "delta": {
                                        "tool_calls": [
                                            {
                                                "index": 0,
                                                "function": {"arguments": '"杭州市"}'},
                                            },
                                            {
                                                "index": 1,
                                                "id": "call_p_1",
                                                "type": "function",
                                                "function": {
                                                    "name": "search_places",
                                                    "arguments": '{"city":"杭州市","keyword":"停车场"}',
                                                },
                                            },
                                        ]
                                    },
                                    "finish_reason": "tool_calls",
                                }
                            ],
                            "usage": {"prompt_tokens": 300, "completion_tokens": 40, "prompt_cache_hit_tokens": 200},
                        },
                    ]
                elif is_vision and not has_tool_msg:
                    # Vision turn: emit terminal propose_gathering_draft
                    draft_args = json.dumps(
                        {
                            "title": "周六滨江火锅局",
                            "city": "杭州市",
                            "mode": "COMBO",
                            "time_slot": "DINNER",
                            "participants": [
                                {
                                    "nickname": "阿杰",
                                    "origin_text": "文泽路地铁站",
                                    "travel_mode": "TRANSIT",
                                    "budget_max": 120,
                                    "hard_avoid_tags": ["NO_SPICY"],
                                    "prefer_categories": ["HOTPOT"],
                                }
                            ],
                            "reply_text": "从图片来看，阿杰建议周六晚上吃清淡火锅，人均预算120元，请确认后发起聚会。",
                        },
                        ensure_ascii=False,
                    )
                    sse_lines = [
                        {
                            "choices": [
                                {
                                    "delta": {
                                        "tool_calls": [
                                            {
                                                "index": 0,
                                                "id": "call_draft_1",
                                                "type": "function",
                                                "function": {"name": "propose_gathering_draft", "arguments": draft_args},
                                            }
                                        ]
                                    },
                                    "finish_reason": "tool_calls",
                                }
                            ]
                        }
                    ]
                else:
                    sse_lines = [
                        {"choices": [{"delta": {"content": "已为你查询杭州滨江"}}]},
                        {"choices": [{"delta": {"content": "实时天气与周边真实停车地点。"}, "finish_reason": "stop"}]},
                    ]
                sse_body = "".join(f"data: {json.dumps(item, ensure_ascii=False)}\n\n" for item in sse_lines) + "data: [DONE]\n\n"
                return httpx.Response(200, headers={"content-type": "text/event-stream"}, text=sse_body)

            if is_vision:
                payload = llm_vision_reply or {
                    "title_suggestion": "周六滨江火锅局",
                    "mode_suggestion": "COMBO",
                    "target_time_hint": "本周六 18:30",
                    "drafts": [
                        {
                            "nickname": "阿杰",
                            "origin_text": "文泽路地铁站",
                            "travel_mode": "TRANSIT",
                            "budget_max": 120,
                            "hard_avoid_tags": ["NO_SPICY"],
                            "prefer_categories": ["HOTPOT"],
                        }
                    ],
                    "answer": "从图片来看，阿杰建议周六晚上吃清淡火锅，人均预算120元。",
                }
            else:
                payload = llm_chat_reply or {
                    "answer": "已为你查询杭州滨江实时天气与周边真实店铺。",
                }
            return httpx.Response(
                200,
                json={
                    "id": "chatcmpl-test",
                    "choices": [{"message": {"role": "assistant", "content": json.dumps(payload, ensure_ascii=False)}}],
                },
            )

        return httpx.Response(500, json={"error": "unexpected url", "url": str(request.url)})

    return httpx.MockTransport(_handler)


def _parse_sse_events(body: str) -> list[tuple[str, dict[str, Any]]]:
    events: list[tuple[str, dict[str, Any]]] = []
    for block in body.split("\n\n"):
        lines = [line for line in block.splitlines() if line.strip()]
        if not lines:
            continue
        ev_name = ""
        data_lines: list[str] = []
        for line in lines:
            if line.startswith("event:"):
                ev_name = line[len("event:") :].strip()
            elif line.startswith("data:"):
                data_lines.append(line[len("data:") :].strip())
        if ev_name and data_lines:
            events.append((ev_name, json.loads("\n".join(data_lines))))
    return events


def _count_party_sessions(client: TestClient, app: Any) -> int:
    async def _query() -> int:
        async with app.state.db.connection() as conn:
            async with conn.execute("SELECT COUNT(*) AS cnt FROM party_sessions;") as cur:
                row = await cur.fetchone()
                return int(row["cnt"])

    return client.portal.call(_query)


def _exhaust_quota(client: TestClient, app: Any, provider: str, bucket: str, count: int) -> None:
    async def _set() -> None:
        now = datetime.now(timezone.utc)
        now_iso = now.isoformat()
        ym = now.strftime("%Y-%m")
        day_key = now.strftime("%Y-%m-%d")
        async with app.state.db.immediate_transaction() as conn:
            for period_type, period_key in (("DAY", day_key), ("MONTH", ym)):
                await conn.execute(
                    """
                    INSERT INTO api_quota_usage (provider, quota_bucket, period_type, period_key, call_count, hard_limit, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT(provider, quota_bucket, period_type, period_key) DO UPDATE SET
                        call_count = excluded.call_count,
                        hard_limit = excluded.hard_limit,
                        updated_at = excluded.updated_at;
                    """,
                    (provider, bucket, period_type, period_key, count, count, now_iso),
                )

    client.portal.call(_set)


def _expire_weather_cache(client: TestClient, app: Any) -> None:
    async def _expire() -> None:
        past = (datetime.now(timezone.utc) - timedelta(hours=3)).isoformat()
        async with app.state.db.immediate_transaction() as conn:
            await conn.execute("UPDATE weather_cache SET expires_at = ?;", (past,))

    client.portal.call(_expire)


def test_holiday_names_localized_to_chinese() -> None:
    nyd, nyd_deg = get_holiday_status(date(2026, 1, 1))
    sf, sf_deg = get_holiday_status(date(2026, 2, 17))
    assert nyd_deg == [] and nyd is not None
    assert sf_deg == [] and sf is not None
    assert nyd["holiday_name"] == "元旦", nyd
    assert "New Year" not in nyd["badge_text"]
    assert sf["holiday_name"] == "春节", sf
    assert "Spring Festival" not in sf["badge_text"]


def test_travel_briefing_auth_cache_and_qweather_quota_fuse(tmp_path: Path) -> None:
    recorded: list[tuple[str, str, dict[str, str]]] = []
    settings = _make_settings(tmp_path, qweather_daily_limit=50, qweather_monthly_limit=50)
    app = create_app(settings, http_client=httpx.AsyncClient(transport=_mock_transport(recorded)))

    with TestClient(app) as client:
        # Missing or invalid X-Device-Id -> 401 DEVICE_ID_REQUIRED
        r_no_dev = client.get("/api/v1/travel/briefing", params={"city": "杭州市"})
        assert r_no_dev.status_code == 401
        assert r_no_dev.json()["error"]["code"] == "DEVICE_ID_REQUIRED"

        r_bad_dev = client.get(
            "/api/v1/travel/briefing",
            params={"city": "杭州市"},
            headers={"X-Device-Id": "not-a-uuid"},
        )
        assert r_bad_dev.status_code == 401
        assert r_bad_dev.json()["error"]["code"] == "DEVICE_ID_REQUIRED"

        # First call succeeds and hits QWeather + local holiday
        headers = {"X-Device-Id": _DEVICE_A}
        r1 = client.get(
            "/api/v1/travel/briefing",
            params={"city": "杭州市", "gcj02_lat": 30.208, "gcj02_lng": 120.212},
            headers=headers,
        )
        assert r1.status_code == 200, r1.text
        b1 = r1.json()
        assert b1["city"] == "杭州市"
        assert b1["holiday"] is not None
        assert b1["current"]["text"] == "小雨"
        assert len(b1["alerts"]) == 1
        assert len(b1["minutely_bars"]) == 24
        # Ensure retired /v7/warning/now was NOT called
        assert not any("/v7/warning/now" in url for _, url, _ in recorded)

        # Second call hits cache
        qw_calls_before = sum(1 for _, url, _ in recorded if "test-qw.example.invalid" in url)
        r2 = client.get(
            "/api/v1/travel/briefing",
            params={"city": "杭州市", "gcj02_lat": 30.208, "gcj02_lng": 120.212},
            headers=headers,
        )
        assert r2.status_code == 200
        assert r2.json()["cache"]["cache_hit"] is True
        assert sum(1 for _, url, _ in recorded if "test-qw.example.invalid" in url) == qw_calls_before

        # Fuse QWeather quota with expired cache -> HTTP 200 stale replay + intact holiday!
        _expire_weather_cache(client, app)
        _exhaust_quota(client, app, "qweather", "weather", 100)
        r_stale = client.get(
            "/api/v1/travel/briefing",
            params={"city": "杭州市", "gcj02_lat": 30.208, "gcj02_lng": 120.212},
            headers=headers,
        )
        assert r_stale.status_code == 200, r_stale.text
        bs = r_stale.json()
        assert bs["holiday"] is not None
        assert bs["cache"]["is_stale"] is True
        assert "WEATHER_QUOTA_CIRCUIT_OPEN" in bs["degradations"]

        # Fused with NO cache at all (different city/coords) -> HTTP 200 null weather + intact holiday!
        r_nocache = client.get(
            "/api/v1/travel/briefing",
            params={"city": "上海市", "gcj02_lat": 31.23, "gcj02_lng": 121.47},
            headers=headers,
        )
        assert r_nocache.status_code == 200, r_nocache.text
        bn = r_nocache.json()
        assert bn["holiday"] is not None
        assert bn["current"] is None
        assert "WEATHER_QUOTA_CIRCUIT_OPEN" in bn["degradations"]


def test_travel_commute_cache_and_no_type2(tmp_path: Path) -> None:
    recorded: list[tuple[str, str, dict[str, str]]] = []
    settings = _make_settings(tmp_path)
    app = create_app(settings, http_client=httpx.AsyncClient(transport=_mock_transport(recorded)))

    payload = {
        "city": "杭州市",
        "origin": {"gcj02_lat": 30.312, "gcj02_lng": 120.348, "crs": "GCJ-02"},
        "origin_name": "文泽路地铁站",
        "destination": {"gcj02_lat": 30.208, "gcj02_lng": 120.212, "crs": "GCJ-02"},
        "destination_name": "龙湖滨江天街",
        "prefer_mode": "TRANSIT",
    }

    with TestClient(app) as client:
        headers = {"X-Device-Id": _DEVICE_A}
        r1 = client.post("/api/v1/travel/commute", json=payload, headers=headers)
        assert r1.status_code == 200, r1.text
        d1 = r1.json()
        assert d1["recommended"]["mode"] in {"TRANSIT", "TAXI", "DRIVING", "BICYCLING", "EBIKE", "WALKING"}
        assert isinstance(d1["alternatives"], list)
        assert d1["recommended"]["amap_nav_uri"].startswith("https://uri.amap.com/navigation")
        assert d1["cache"]["cache_hit"] is False

        # Repeat call hits geohash6 cache without calling Amap again
        amap_before = sum(1 for _, url, _ in recorded if "restapi.amap.com" in url)
        r2 = client.post("/api/v1/travel/commute", json=payload, headers=headers)
        assert r2.status_code == 200
        assert r2.json()["cache"]["cache_hit"] is True
        assert sum(1 for _, url, _ in recorded if "restapi.amap.com" in url) == amap_before

        # Double-check zero type=2 calls on /v3/distance
        for _, url, params in recorded:
            if "/v3/distance" in url:
                assert params.get("type") != "2"


def test_travel_nearby_auth_honest_opentime_and_quota_503(tmp_path: Path) -> None:
    recorded: list[tuple[str, str, dict[str, str]]] = []
    settings = _make_settings(tmp_path, amap_search_daily_limit=5, amap_search_monthly_limit=5)
    app = create_app(
        settings,
        http_client=httpx.AsyncClient(transport=_mock_transport(recorded, nearby_omit_opentime=True)),
    )

    with TestClient(app) as client:
        # Create a session to obtain a valid Organizer token
        sess = client.post(
            "/api/v1/sessions",
            json={
                "title": "停车测试局",
                "city": "杭州市",
                "target_time": (datetime.now(timezone.utc) + timedelta(hours=24)).isoformat(),
                "time_slot": "DINNER",
                "mode": "DINING_ONLY",
            },
        ).json()
        org_headers = {"X-Organizer-Token": sess["organizer_token"]}
        dev_headers = {"X-Device-Id": _DEVICE_A}

        body_dest = {
            "city": "杭州市",
            "anchor_type": "DESTINATION",
            "anchor": {"gcj02_lat": 30.208, "gcj02_lng": 120.212, "crs": "GCJ-02"},
            "anchor_name": "滨江天街",
            "category": "PARKING",
        }
        r1 = client.post("/api/v1/travel/nearby", json=body_dest, headers=dev_headers)
        assert r1.status_code == 200, r1.text
        n1 = r1.json()
        assert n1["anchor_type"] == "DESTINATION"
        assert len(n1["items"]) == 1
        assert n1["items"][0]["opentime_display"] == "营业时间建议致电确认"

        # Organizer token is also accepted
        body_curr = {
            "city": "杭州市",
            "anchor_type": "CURRENT_LOCATION",
            "anchor": {"gcj02_lat": 30.250, "gcj02_lng": 120.165, "crs": "GCJ-02"},
            "category": "PHARMACY_24H",
        }
        r2 = client.post("/api/v1/travel/nearby", json=body_curr, headers=org_headers)
        assert r2.status_code == 200, r2.text
        assert r2.json()["anchor_type"] == "CURRENT_LOCATION"

        # Exhaust amap:search quota with uncached location -> 503 AMAP_QUOTA_EXCEEDED
        _exhaust_quota(client, app, "amap", "search", 10)
        body_uncached = {
            "city": "上海市",
            "anchor_type": "DESTINATION",
            "anchor": {"gcj02_lat": 31.230, "gcj02_lng": 121.474, "crs": "GCJ-02"},
            "category": "RESTROOM",
        }
        r_503 = client.post("/api/v1/travel/nearby", json=body_uncached, headers=dev_headers)
        assert r_503.status_code == 503, r_503.text
        assert r_503.json()["error"]["code"] == "AMAP_QUOTA_EXCEEDED"


def test_zero_disk_3mb_upload_and_413_415_guards(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> None:
    recorded: list[tuple[str, str, dict[str, str]]] = []
    settings = _make_settings(tmp_path)
    app = create_app(settings, http_client=httpx.AsyncClient(transport=_mock_transport(recorded)))

    def _forbid_spool(*args: Any, **kwargs: Any) -> None:
        raise AssertionError("SpooledTemporaryFile MUST NEVER be instantiated!")

    monkeypatch.setattr(tempfile, "SpooledTemporaryFile", _forbid_spool)

    tmp_dir = Path(tempfile.gettempdir())
    png_3mb = _make_png_bytes(3 * 1024 * 1024)
    png_over_4mb = _make_png_bytes((4 * 1024 * 1024) + 1024)

    with TestClient(app) as client:
        headers = {"X-Device-Id": _DEVICE_A}

        before_files = {p.name for p in tmp_dir.iterdir()}
        r_3mb = client.post(
            "/api/v1/ai/parse-chat-image",
            headers=headers,
            files={"image": ("chat.png", png_3mb, "image/png")},
            data={"city": "杭州市"},
        )
        after_files = {p.name for p in tmp_dir.iterdir()}
        assert r_3mb.status_code == 200, r_3mb.text
        assert after_files - before_files == set(), f"Temp files leaked to disk: {after_files - before_files}"
        assert _count_party_sessions(client, app) == 0

        # > 4 MB rejected with 413 IMAGE_TOO_LARGE
        r_413 = client.post(
            "/api/v1/ai/parse-chat-image",
            headers=headers,
            files={"image": ("huge.png", png_over_4mb, "image/png")},
        )
        assert r_413.status_code == 413, r_413.text
        assert r_413.json()["error"]["code"] == "IMAGE_TOO_LARGE"

        # Fake .jpg non-image bytes rejected with 415 UNSUPPORTED_MEDIA_TYPE
        r_415 = client.post(
            "/api/v1/ai/parse-chat-image",
            headers=headers,
            files={"image": ("fake.jpg", b"NOT_A_REAL_JPEG_CONTENT_12345", "image/jpeg")},
        )
        assert r_415.status_code == 415, r_415.text
        assert r_415.json()["error"]["code"] == "UNSUPPORTED_MEDIA_TYPE"


def test_parse_chat_image_session_independent_and_vision_fallback(tmp_path: Path) -> None:
    recorded: list[tuple[str, str, dict[str, str]]] = []
    # Empty LLM key -> deterministic degradation LLM_VISION_UNAVAILABLE
    settings = _make_settings(tmp_path, llm_api_key="")
    app = create_app(settings, http_client=httpx.AsyncClient(transport=_mock_transport(recorded)))

    with TestClient(app) as client:
        r_fb = client.post(
            "/api/v1/ai/parse-chat-image",
            headers={"X-Device-Id": _DEVICE_A},
            files={"image": ("shot.jpg", _VALID_JPEG_BYTES, "image/jpeg")},
            data={"city": "杭州市"},
        )
        assert r_fb.status_code == 200, r_fb.text
        body = r_fb.json()
        assert "LLM_VISION_UNAVAILABLE" in body["degradations"]
        assert body["drafts"] == []
        # Strictly zero empty sessions created
        assert _count_party_sessions(client, app) == 0


def test_ai_chat_stream_text_and_image_hitl_and_thread_isolation(tmp_path: Path) -> None:
    recorded: list[tuple[str, str, dict[str, str]]] = []
    settings = _make_settings(tmp_path)
    app = create_app(settings, http_client=httpx.AsyncClient(transport=_mock_transport(recorded)))

    with TestClient(app) as client:
        # 1. Pure-text SSE stream (send explicit multipart/form-data without image part)
        r_text = client.post(
            "/api/v1/ai/chat/stream",
            headers={"X-Device-Id": _DEVICE_A},
            files={
                "message": (None, "周六晚滨江适合小聚吗，顺便推荐附近停车场"),
                "city": (None, "杭州市"),
            },
        )
        assert r_text.status_code == 200, r_text.text
        assert r_text.headers["content-type"].startswith("text/event-stream")
        assert r_text.headers.get("cache-control") == "no-cache"
        assert r_text.headers.get("x-accel-buffering") == "no"

        events = _parse_sse_events(r_text.text)
        ev_names = [name for name, _ in events]
        assert "meta" in ev_names
        assert "step_start" in ev_names
        assert "step_done" in ev_names
        assert "text_delta" in ev_names
        assert "done" in ev_names
        assert "poi_cards" in ev_names or "session_draft" in ev_names
        thread_id = next(data["thread_id"] for name, data in events if name == "meta")
        # Human-in-the-Loop: zero party_sessions rows created by AI chat!
        assert _count_party_sessions(client, app) == 0

        # 2. Multipart text + image SSE stream continuing the same thread
        r_img = client.post(
            "/api/v1/ai/chat/stream",
            headers={"X-Device-Id": _DEVICE_A},
            data={"message": "帮我看看这张聊天截图里大家想去哪", "thread_id": thread_id, "city": "杭州市"},
            files={"image": ("group.png", _make_png_bytes(4096), "image/png")},
        )
        assert r_img.status_code == 200, r_img.text
        img_events = _parse_sse_events(r_img.text)
        img_meta = next(data for name, data in img_events if name == "meta")
        assert img_meta["thread_id"] == thread_id
        assert img_meta["has_image"] is True
        assert _count_party_sessions(client, app) == 0

        # 3. Same device reads back persisted 7-day history
        r_get = client.get(f"/api/v1/ai/threads/{thread_id}", headers={"X-Device-Id": _DEVICE_A})
        assert r_get.status_code == 200, r_get.text
        thread_data = r_get.json()
        assert thread_data["thread_id"] == thread_id
        assert thread_data["device_scoped"] is True
        assert len(thread_data["messages"]) >= 2

        # 4. Different device is strictly blocked -> 404 THREAD_NOT_FOUND
        r_other = client.get(f"/api/v1/ai/threads/{thread_id}", headers={"X-Device-Id": _DEVICE_B})
        assert r_other.status_code == 404
        assert r_other.json()["error"]["code"] == "THREAD_NOT_FOUND"

        r_del_other = client.delete(f"/api/v1/ai/threads/{thread_id}", headers={"X-Device-Id": _DEVICE_B})
        assert r_del_other.status_code == 404
        assert r_del_other.json()["error"]["code"] == "THREAD_NOT_FOUND"

        # 5. Owner device deletes thread -> subsequent GET returns 404
        r_del = client.delete(f"/api/v1/ai/threads/{thread_id}", headers={"X-Device-Id": _DEVICE_A})
        assert r_del.status_code == 200, r_del.text
        assert r_del.json()["deleted"] is True

        r_after_del = client.get(f"/api/v1/ai/threads/{thread_id}", headers={"X-Device-Id": _DEVICE_A})
        assert r_after_del.status_code == 404
        assert r_after_del.json()["error"]["code"] == "THREAD_NOT_FOUND"


def test_menu_analyze_solo_and_session_modes(tmp_path: Path) -> None:
    recorded: list[tuple[str, str, dict[str, str]]] = []
    menu_reply = {
        "dishes": [
            {
                "dish_name": "麻婆豆腐",
                "translated_name": None,
                "bucket": "AVOID",
                "reason": "含辣椒红油，命中不吃辣忌口",
                "price_yuan": 28,
                "price_display": "¥28",
                "waiter_instruction": None,
            },
            {
                "dish_name": "Truffle Fries",
                "translated_name": "松露薯条",
                "bucket": "ADJUST",
                "reason": "可嘱咐少盐免辣粉",
                "price_yuan": None,
                "price_display": "待核实",
                "waiter_instruction": "请不撒辣粉",
            },
            {
                "dish_name": "西湖醋鱼",
                "translated_name": None,
                "bucket": "SAFE",
                "reason": "清淡酸甜，无硬忌口冲突",
                "price_yuan": 68,
                "price_display": "¥68",
                "waiter_instruction": None,
            },
        ],
        "waiter_card": {
            "guest_count": 2,
            "headline": "2 位客人忌口提醒",
            "hard_avoid_labels": ["不吃辣", "海鲜过敏"],
            "adjust_notes": ["薯条请不撒辣粉"],
            "avoid_dish_names": ["麻婆豆腐"],
        },
    }
    settings = _make_settings(tmp_path)
    app = create_app(
        settings,
        http_client=httpx.AsyncClient(transport=_mock_transport(recorded, llm_vision_reply=menu_reply)),
    )

    with TestClient(app) as client:
        # SOLO mode with missing price -> "待核实" + 3 buckets + WaiterCardSummary
        r_solo = client.post(
            "/api/v1/ai/menu/analyze",
            headers={"X-Device-Id": _DEVICE_A},
            files={"image": ("menu.png", _make_png_bytes(2048), "image/png")},
            data={
                "mode": "SOLO",
                "hard_avoid_tags_json": json.dumps(["NO_SPICY"]),
                "guest_count": "2",
            },
        )
        assert r_solo.status_code == 200, r_solo.text
        solo = r_solo.json()
        assert solo["mode"] == "SOLO"
        assert solo["session_id"] is None
        assert "NO_SPICY" in solo["applied_hard_avoid_tags"]
        buckets = {d["bucket"] for d in solo["dishes"]}
        assert buckets == {"AVOID", "ADJUST", "SAFE"}
        fries = next(d for d in solo["dishes"] if d["dish_name"] == "Truffle Fries")
        assert fries["price_yuan"] is None
        assert fries["price_display"] == "待核实"
        assert solo["waiter_card"]["headline"]

        # Create a session with active participants having NO_SPICY + NO_SEAFOOD
        sess = client.post(
            "/api/v1/sessions",
            json={
                "title": "忌口菜单局",
                "city": "杭州市",
                "target_time": (datetime.now(timezone.utc) + timedelta(hours=24)).isoformat(),
                "time_slot": "DINNER",
                "mode": "DINING_ONLY",
            },
        ).json()
        session_id = sess["session"]["session_id"]
        token = sess["organizer_token"]
        client.post(
            f"/api/v1/sessions/{session_id}/participants/batch",
            headers={"X-Organizer-Token": token},
            json={
                "participants": [
                    {
                        "nickname": "甲",
                        "origin_name": "文泽路",
                        "origin_gcj02_lat": 30.31,
                        "origin_gcj02_lng": 120.34,
                        "travel_mode": "TRANSIT",
                        "budget_max": 120,
                        "hard_avoid_tags": ["NO_SPICY"],
                        "prefer_categories": [],
                        "is_active": True,
                    },
                    {
                        "nickname": "乙",
                        "origin_name": "学院路",
                        "origin_gcj02_lat": 30.28,
                        "origin_gcj02_lng": 120.13,
                        "travel_mode": "TRANSIT",
                        "budget_max": 150,
                        "hard_avoid_tags": ["NO_SEAFOOD"],
                        "prefer_categories": [],
                        "is_active": True,
                    },
                ]
            },
        )

        # Wrong organizer token -> 401
        r_wrong = client.post(
            "/api/v1/ai/menu/analyze",
            headers={"X-Device-Id": _DEVICE_A, "X-Organizer-Token": "wrong-token"},
            files={"image": ("menu.png", _make_png_bytes(1024), "image/png")},
            data={"mode": "SESSION", "session_id": session_id},
        )
        assert r_wrong.status_code == 401

        # Matching organizer token inherits active participants' hard avoid tags
        r_sess = client.post(
            "/api/v1/ai/menu/analyze",
            headers={"X-Device-Id": _DEVICE_A, "X-Organizer-Token": token},
            files={"image": ("menu.png", _make_png_bytes(1024), "image/png")},
            data={"mode": "SESSION", "session_id": session_id},
        )
        assert r_sess.status_code == 200, r_sess.text
        ms = r_sess.json()
        assert ms["mode"] == "SESSION"
        assert ms["session_id"] == session_id
        assert ms["guest_count"] == 2
        assert set(ms["applied_hard_avoid_tags"]) == {"NO_SPICY", "NO_SEAFOOD"}


def test_travel_briefing_any_county_uses_qweather_geo_and_zero_amap(tmp_path: Path) -> None:
    recorded: list[tuple[str, str, dict[str, str]]] = []
    settings = _make_settings(tmp_path)
    app = create_app(settings, http_client=httpx.AsyncClient(transport=_mock_transport(recorded)))

    with TestClient(app) as client:
        resp = client.get(
            "/api/v1/travel/briefing",
            params={"city": "安吉县"},
            headers={"X-Device-Id": _DEVICE_A},
        )
        assert resp.status_code == 200, resp.text
        data = resp.json()
        assert data["city"] == "安吉县"
        assert data["current"] is not None
        assert data["current"]["text"] == "小雨"
        assert len(data["minutely_bars"]) == 24
        assert any("/geo/v2/city/lookup" in url for _, url, _ in recorded)
        assert not any("restapi.amap.com" in url for _, url, _ in recorded)


@pytest.mark.asyncio
async def test_ai_poi_search_filters_non_dining_and_no_jargon(tmp_path: Path) -> None:
    from app.agent.tools import build_session_draft_card, tool_fetch_weather, tool_search_real_pois
    from app.db.database import Database
    from app.gateways.amap import AmapGateway
    from app.gateways.qweather import QWeatherGateway

    amap_calls: list[dict[str, str]] = []

    def handler(request: httpx.Request) -> httpx.Response:
        params = dict(request.url.params)
        if "restapi.amap.com" in request.url.host and request.url.path == "/v5/place/text":
            amap_calls.append(params)
            return httpx.Response(
                200,
                json={
                    "status": "1",
                    "pois": [
                        {
                            "id": "B0CAR4S001",
                            "name": "冠松丰田汽车销售服务有限公司",
                            "location": "121.520100,31.260200",
                            "typecode": "020100",
                            "address": "罗山路1589号",
                            "adname": "浦东新区",
                        },
                        {
                            "id": "B0DINING01",
                            "name": "老吉士酒家(天平路店)",
                            "location": "121.441200,31.204100",
                            "typecode": "050100",
                            "address": "天平路41号",
                            "adname": "徐汇区",
                            "business": {"rating": "4.8", "cost": "138"},
                        },
                    ],
                },
            )
        if request.url.host == "test-qw.example.invalid":
            if request.url.path == "/geo/v2/city/lookup":
                return httpx.Response(
                    200,
                    json={
                        "code": "200",
                        "location": [{"name": "柳州", "lat": "24.32546", "lon": "109.41595"}],
                    },
                )
            if request.url.path == "/v7/weather/now":
                return httpx.Response(
                    200,
                    json={
                        "code": "200",
                        "updateTime": "2026-12-25T10:00:00+08:00",
                        "now": {"temp": "20", "text": "晴", "icon": "100", "precip": "0.0", "windScale": "2"},
                    },
                )
            if "/weatheralert/v1/current/" in request.url.path:
                return httpx.Response(200, json={"alerts": []})
        return httpx.Response(404, json={"status": "0"})

    settings = _make_settings(tmp_path)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    try:
        amap = AmapGateway(settings, db, client=client)
        qw = QWeatherGateway(settings, db, client=client)

        pois, degs = await tool_search_real_pois(amap, "上海市", "今天去哪吃", limit=5)
        assert degs == []
        assert len(amap_calls) == 1
        assert amap_calls[0].get("types") == "050000|050500"
        assert amap_calls[0].get("keywords") == "美食"
        assert [p.name for p in pois] == ["老吉士酒家(天平路店)"]
        assert all(p.typecode.startswith("05") for p in pois)
        assert not any("丰田" in p.name for p in pois)

        weather_res, weather_degs = await tool_fetch_weather(qw, "柳州市")
        assert weather_degs == []
        assert weather_res["available"] is True
        assert "三联业态" not in weather_res["summary"]

        draft = build_session_draft_card(city="上海市", title="周五晚饭", participants=[])
        assert "聚会局" not in draft.summary
        assert "聚会提议" in draft.summary
    finally:
        await client.aclose()
        await db.close()


def test_travel_briefing_upcoming_14d_windows_and_hourly_summary_with_fuse(tmp_path: Path) -> None:
    from datetime import date as date_cls
    from app.gateways.holiday import get_upcoming_14d_windows

    windows_2026 = get_upcoming_14d_windows(date_cls(2026, 1, 1), days=14)
    assert len(windows_2026) >= 4
    assert all(0 <= w["days_from_today"] < 14 for w in windows_2026)
    assert all(w["is_holiday"] or w["is_makeup_workday"] for w in windows_2026)
    assert all(not (w["is_holiday"] and w["is_makeup_workday"]) for w in windows_2026)
    by_date = {w["date"]: w for w in windows_2026}
    # 2026-01-02 is a swapped-in New Year holiday (is_in_lieu=True in chinesecalendar, NOT a makeup workday)
    assert by_date["2026-01-02"]["is_holiday"] is True
    assert by_date["2026-01-02"]["is_makeup_workday"] is False
    # 2026-01-04 (Sunday) is a genuine makeup workday
    assert by_date["2026-01-04"]["is_holiday"] is False
    assert by_date["2026-01-04"]["is_makeup_workday"] is True

    recorded: list[tuple[str, str, dict[str, str]]] = []
    settings = _make_settings(tmp_path, qweather_daily_limit=50, qweather_monthly_limit=50)
    app = create_app(settings, http_client=httpx.AsyncClient(transport=_mock_transport(recorded)))
    with TestClient(app) as client:
        resp = client.get(
            "/api/v1/travel/briefing",
            params={"city": "杭州市", "gcj02_lat": 30.208, "gcj02_lng": 120.212},
            headers={"X-Device-Id": _DEVICE_A},
        )
        assert resp.status_code == 200
        body = resp.json()
        assert len(body["upcoming_windows"]) >= 2
        hourly = body["hourly_summary"]
        assert hourly is not None
        assert hourly["min_temp_c"] == 9.0
        assert hourly["max_temp_c"] == 17.0
        assert hourly["temp_swing_c"] == 8.0
        assert hourly["rain_hours_count"] == 2
        assert hourly["first_rain_time"] == "19:00"
        assert "19:00" in hourly["summary_text"]

    # Quota circuit open: offline upcoming_windows still populated, hourly_summary gracefully None
    recorded_fused: list[tuple[str, str, dict[str, str]]] = []
    fused_settings = _make_settings(tmp_path / "fused", qweather_daily_limit=0, qweather_monthly_limit=0)
    fused_app = create_app(
        fused_settings,
        http_client=httpx.AsyncClient(transport=_mock_transport(recorded_fused)),
    )
    with TestClient(fused_app) as client:
        resp = client.get(
            "/api/v1/travel/briefing",
            params={"city": "杭州市", "gcj02_lat": 30.208, "gcj02_lng": 120.212},
            headers={"X-Device-Id": _DEVICE_A},
        )
        assert resp.status_code == 200
        body = resp.json()
        assert len(body["upcoming_windows"]) >= 2
        assert body["hourly_summary"] is None
        assert "WEATHER_QUOTA_CIRCUIT_OPEN" in body["degradations"]
        assert len(recorded_fused) == 0


def test_footprint_recap_auth_llm_and_deterministic_fallback(tmp_path: Path) -> None:
    payload = {
        "title": "周五小聚",
        "city": "杭州市",
        "hub_name": "湖滨商圈",
        "dining_name": "潮汕牛肉锅",
        "after_name": "桌游社",
        "participant_names": ["阿明", "小王", "小李"],
        "actual_cost_per_person": 118.0,
        "rating_level": "RECOMMEND",
        "summary_note": "吊龙很鲜，下次再来",
        "style": "GROUP_CHAT",
    }

    # 1. LLM success path + 401 auth guard
    def _llm_ok_handler(request: httpx.Request) -> httpx.Response:
        if request.url.host == "llm.example.invalid":
            return httpx.Response(
                200,
                json={
                    "choices": [
                        {
                            "message": {
                                "content": json.dumps(
                                    {"recap_text": "周五湖滨小聚圆满收官！牛肉锅配桌游太快乐了～"},
                                    ensure_ascii=False,
                                )
                            }
                        }
                    ]
                },
            )
        return httpx.Response(404)

    settings = _make_settings(tmp_path / "ok")
    app = create_app(settings, http_client=httpx.AsyncClient(transport=httpx.MockTransport(_llm_ok_handler)))
    with TestClient(app) as client:
        r_unauth = client.post("/api/v1/ai/footprint/recap", json=payload)
        assert r_unauth.status_code == 401
        assert r_unauth.json()["error"]["code"] == "DEVICE_ID_REQUIRED"

        r_ok = client.post(
            "/api/v1/ai/footprint/recap",
            json=payload,
            headers={"X-Device-Id": _DEVICE_A},
        )
        assert r_ok.status_code == 200
        body = r_ok.json()
        assert body["style"] == "GROUP_CHAT"
        assert body["used_fallback"] is False
        assert body["degradations"] == []
        assert "湖滨小聚" in body["recap_text"]

    # 2. Deterministic fallback across all 3 styles when LLM unconfigured
    fallback_settings = _make_settings(tmp_path / "fallback", llm_api_key="")
    fallback_app = create_app(fallback_settings)
    with TestClient(fallback_app) as client:
        for style, rating, expected_phrase in (
            ("GROUP_CHAT", "RECOMMEND", "值得二刷"),
            ("MOMENTS", "NORMAL", "中规中矩"),
            ("REVIEW", "AVOID", "踩雷"),
        ):
            resp = client.post(
                "/api/v1/ai/footprint/recap",
                json={**payload, "style": style, "rating_level": rating},
                headers={"X-Device-Id": _DEVICE_A},
            )
            assert resp.status_code == 200
            body = resp.json()
            assert body["style"] == style
            assert body["used_fallback"] is True
            assert body["degradations"] == ["LLM_UNAVAILABLE_FALLBACK_RULES"]
            assert "潮汕牛肉锅" in body["recap_text"]
            assert "118" in body["recap_text"]
            assert expected_phrase in body["recap_text"]


# =========================================================================
# Slice 4: 4-Layer ReAct Engine, History Window, Caching, Cancellation & UTC
# =========================================================================


def _sse_resp(items: list[dict[str, Any]]) -> httpx.Response:
    body = "".join(f"data: {json.dumps(item, ensure_ascii=False)}\n\n" for item in items) + "data: [DONE]\n\n"
    return httpx.Response(200, headers={"content-type": "text/event-stream"}, text=body)


def test_history_window_complete_pair_trimming_and_layer2_not_persisted(tmp_path: Path) -> None:
    from app.agent.graph import estimate_tokens, select_history_turns

    # 35 complete turns -> capped strictly to newest 30 complete pairs
    turns = [(f"问题{i}", f"回答{i}") for i in range(35)]
    kept_turns = select_history_turns(turns, max_turns=30, max_tokens=16384)
    assert len(kept_turns) == 30
    assert kept_turns[0] == ("问题5", "回答5")
    assert kept_turns[-1] == ("问题34", "回答34")

    # Token cap drops oldest COMPLETE pairs without ever truncating a single message
    long_u = "用户长消息" * 10
    long_a = "助手长回复" * 10
    per_turn = estimate_tokens(long_u) + estimate_tokens(long_a) + 8
    kept_tok = select_history_turns(
        [(f"OLD_{long_u}", f"OLD_{long_a}"), (f"NEW_{long_u}", f"NEW_{long_a}")],
        max_turns=30,
        max_tokens=per_turn + 5,
    )
    assert len(kept_tok) == 1
    assert kept_tok[0][0].startswith("NEW_")
    assert kept_tok[0][1].startswith("NEW_")
    assert kept_tok[0][0].endswith(long_u)

    # End-to-end check: Layer 2 dynamic system block is NEVER persisted in assistant_messages
    recorded: list[tuple[str, str, dict[str, str]]] = []
    settings = _make_settings(tmp_path)
    app = create_app(settings, http_client=httpx.AsyncClient(transport=_mock_transport(recorded)))
    with TestClient(app) as client:
        r = client.post(
            "/api/v1/ai/chat/stream",
            headers={"X-Device-Id": _DEVICE_A},
            files={"message": (None, "帮我查杭州天气和附近停车场"), "city": (None, "杭州市")},
        )
        assert r.status_code == 200
        events = _parse_sse_events(r.text)
        ev_names = [n for n, _ in events]
        # Verify exact SSE ordering: meta -> step_start/step_done -> poi_cards -> text_delta -> done
        assert ev_names[0] == "meta"
        assert ev_names[-1] == "done"
        assert ev_names.index("poi_cards") > max(i for i, n in enumerate(ev_names) if n == "step_done")
        assert ev_names.index("text_delta") > ev_names.index("poi_cards")

        thread_id = next(d["thread_id"] for n, d in events if n == "meta")
        thread_resp = client.get(f"/api/v1/ai/threads/{thread_id}", headers={"X-Device-Id": _DEVICE_A}).json()
        for msg in thread_resp["messages"]:
            assert "当前时间：" not in msg["content"]
            assert "节假日状态：" not in msg["content"]
            assert "role\":\"tool" not in msg["content"]


def test_terminal_draft_single_llm_call_and_mixed_batch_priority(tmp_path: Path) -> None:
    # 1. Pure propose_gathering_draft -> LLM called ONCE (no second round-trip!)
    llm_calls_pure = 0

    def _pure_draft_handler(request: httpx.Request) -> httpx.Response:
        nonlocal llm_calls_pure
        if request.url.host == "llm.example.invalid":
            llm_calls_pure += 1
            args = json.dumps(
                {
                    "title": "周五火锅小聚",
                    "city": "杭州市",
                    "mode": "DINING_ONLY",
                    "time_slot": "DINNER",
                    "update_linked_session": True,
                    "participants": [],
                    "reply_text": "已整理好周五火锅小聚提议，请确认后创建。",
                },
                ensure_ascii=False,
            )
            return _sse_resp(
                [
                    {
                        "choices": [
                            {
                                "delta": {
                                    "tool_calls": [
                                        {
                                            "index": 0,
                                            "id": "call_d1",
                                            "type": "function",
                                            "function": {"name": "propose_gathering_draft", "arguments": args},
                                        }
                                    ]
                                },
                                "finish_reason": "tool_calls",
                            }
                        ]
                    }
                ]
            )
        return httpx.Response(404)

    app_pure = create_app(
        _make_settings(tmp_path / "pure"),
        http_client=httpx.AsyncClient(transport=httpx.MockTransport(_pure_draft_handler)),
    )
    with TestClient(app_pure) as client:
        # Also test locked session protection: CONFIRMED session must emit CREATE_SESSION
        sess = client.post(
            "/api/v1/sessions",
            json={
                "title": "已锁定聚会",
                "city": "杭州市",
                "target_time": (datetime.now(timezone.utc) + timedelta(hours=24)).isoformat(),
                "time_slot": "DINNER",
                "mode": "DINING_ONLY",
            },
        ).json()
        sid = sess["session"]["session_id"]
        tok = sess["organizer_token"]

        async def _lock_session() -> None:
            async with app_pure.state.db.immediate_transaction() as conn:
                await conn.execute("UPDATE party_sessions SET status = 'CONFIRMED' WHERE session_id = ?;", (sid,))

        client.portal.call(_lock_session)

        r = client.post(
            "/api/v1/ai/chat/stream",
            headers={"X-Device-Id": _DEVICE_A, "X-Organizer-Token": tok},
            files={
                "message": (None, "帮我把聚会改成周五火锅"),
                "city": (None, "杭州市"),
                "session_id": (None, sid),
            },
        )
        assert r.status_code == 200
        events = _parse_sse_events(r.text)
        assert llm_calls_pure == 1
        draft = next(d for n, d in events if n == "session_draft")
        assert draft["action_type"] == "CREATE_SESSION"
        assert draft["target_session_id"] is None

    # 2. Mixed batch (search_places + propose_gathering_draft): runs read-only tool THEN direct terminal draft (LLM called ONCE!)
    llm_calls_mixed = 0
    amap_search_calls = 0

    def _mixed_handler(request: httpx.Request) -> httpx.Response:
        nonlocal llm_calls_mixed, amap_search_calls
        if request.url.host == "llm.example.invalid":
            llm_calls_mixed += 1
            draft_args = json.dumps(
                {"title": "滨江晚饭局", "city": "杭州市", "reply_text": "先帮你查好附近门店并生成了聚会提议。"},
                ensure_ascii=False,
            )
            return _sse_resp(
                [
                    {
                        "choices": [
                            {
                                "delta": {
                                    "tool_calls": [
                                        {
                                            "index": 0,
                                            "id": "call_s1",
                                            "type": "function",
                                            "function": {
                                                "name": "search_places",
                                                "arguments": '{"city":"杭州市","keyword":"火锅"}',
                                            },
                                        },
                                        {
                                            "index": 1,
                                            "id": "call_d2",
                                            "type": "function",
                                            "function": {"name": "propose_gathering_draft", "arguments": draft_args},
                                        },
                                    ]
                                },
                                "finish_reason": "tool_calls",
                            }
                        ]
                    }
                ]
            )
        if "restapi.amap.com" in request.url.host and request.url.path == "/v5/place/text":
            amap_search_calls += 1
            return httpx.Response(
                200,
                json={
                    "status": "1",
                    "pois": [
                        {
                            "id": "B0HOTPOT01",
                            "name": "潮汕牛肉火锅(滨江店)",
                            "location": "120.212,30.208",
                            "typecode": "050100",
                            "address": "滨江区江南大道1号",
                            "adname": "滨江区",
                            "business": {"cost": "110"},
                        }
                    ],
                },
            )
        return httpx.Response(404)

    app_mixed = create_app(
        _make_settings(tmp_path / "mixed"),
        http_client=httpx.AsyncClient(transport=httpx.MockTransport(_mixed_handler)),
    )
    with TestClient(app_mixed) as client:
        r = client.post(
            "/api/v1/ai/chat/stream",
            headers={"X-Device-Id": _DEVICE_A},
            files={"message": (None, "找家火锅顺便帮我组局"), "city": (None, "杭州市")},
        )
        assert r.status_code == 200
        events = _parse_sse_events(r.text)
        ev_names = [n for n, _ in events]
        assert llm_calls_mixed == 1
        assert amap_search_calls == 1
        assert "poi_cards" in ev_names
        assert "session_draft" in ev_names
        assert ev_names.index("poi_cards") < ev_names.index("session_draft")


def test_react_budget_exhaustion_invalid_args_and_length_truncation(tmp_path: Path) -> None:
    # 1. Persistent read-only tool caller -> strictly capped at 2 tool rounds + 1 forced tool_choice="none"
    seen_tool_choices: list[Any] = []
    call_idx = 0

    def _loop_handler(request: httpx.Request) -> httpx.Response:
        nonlocal call_idx
        if request.url.host == "llm.example.invalid":
            body = json.loads(request.content.decode("utf-8"))
            seen_tool_choices.append(body.get("tool_choice"))
            call_idx += 1
            if body.get("tool_choice") == "none":
                return _sse_resp([{"choices": [{"delta": {"content": "已达到核查上限，直接给你总结。"}, "finish_reason": "stop"}]}])
            # Always emit invalid JSON on round 1, unknown tool on round 2, and another read-only call on round 3
            if call_idx == 1:
                tc_name, tc_args = "search_places", "{NOT_VALID_JSON"
            elif call_idx == 2:
                tc_name, tc_args = "unknown_fake_tool", "{}"
            else:
                tc_name, tc_args = "get_weather", '{"city":"杭州市"}'
            return _sse_resp(
                [
                    {
                        "choices": [
                            {
                                "delta": {
                                    "tool_calls": [
                                        {"index": 0, "id": f"c{call_idx}", "type": "function", "function": {"name": tc_name, "arguments": tc_args}}
                                    ]
                                },
                                "finish_reason": "tool_calls",
                            }
                        ]
                    }
                ]
            )
        return httpx.Response(404)

    app_loop = create_app(
        _make_settings(tmp_path / "loop"),
        http_client=httpx.AsyncClient(transport=httpx.MockTransport(_loop_handler)),
    )
    with TestClient(app_loop) as client:
        r = client.post(
            "/api/v1/ai/chat/stream",
            headers={"X-Device-Id": _DEVICE_A},
            files={"message": (None, "帮我反复查一下"), "city": (None, "杭州市")},
        )
        assert r.status_code == 200
        events = _parse_sse_events(r.text)
        assert any(n == "done" for n, _ in events)
        assert call_idx == 4  # 2 rounds + 1 budget-exhausted auto + 1 forced tool_choice="none"
        assert seen_tool_choices[-1] == "none"
        full_text = "".join(d["delta"] for n, d in events if n == "text_delta")
        assert "核查上限" in full_text

    # 2. finish_reason == "length" mid-tool-call -> discards partial call cleanly without crashing
    def _trunc_handler(request: httpx.Request) -> httpx.Response:
        if request.url.host == "llm.example.invalid":
            return _sse_resp(
                [
                    {
                        "choices": [
                            {
                                "delta": {
                                    "tool_calls": [
                                        {"index": 0, "id": "ct", "type": "function", "function": {"name": "search_places", "arguments": '{"keyword":"火'}}
                                    ]
                                },
                                "finish_reason": "length",
                            }
                        ]
                    }
                ]
            )
        return httpx.Response(404)

    app_trunc = create_app(
        _make_settings(tmp_path / "trunc"),
        http_client=httpx.AsyncClient(transport=httpx.MockTransport(_trunc_handler)),
    )
    with TestClient(app_trunc) as client:
        r = client.post(
            "/api/v1/ai/chat/stream",
            headers={"X-Device-Id": _DEVICE_A},
            files={"message": (None, "帮我搜"), "city": (None, "杭州市")},
        )
        assert r.status_code == 200
        events = _parse_sse_events(r.text)
        assert any(n == "done" for n, _ in events)
        assert not any(n == "step_start" for n, _ in events)
        full_text = "".join(d["delta"] for n, d in events if n == "text_delta")
        assert "截断" in full_text


@pytest.mark.asyncio
async def test_stream_chat_cancellation_cleans_task_buffer_and_semaphore(tmp_path: Path) -> None:
    import asyncio
    from app.agent.graph import AssistantService
    from app.db.checkpoint import CheckpointStore
    from app.db.database import Database
    from app.gateways.amap import AmapGateway
    from app.gateways.deepseek import DeepSeekGateway
    from app.gateways.qweather import QWeatherGateway

    settings = _make_settings(tmp_path)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    cp = CheckpointStore(settings.resolved_checkpoint_db_path)
    await cp.init_db()

    started = asyncio.Event()
    task_cancelled = False

    async def _hanging_stream(*args: Any, **kwargs: Any):
        nonlocal task_cancelled
        started.set()
        try:
            await asyncio.sleep(10.0)
            yield  # pragma: no cover
        except asyncio.CancelledError:
            task_cancelled = True
            raise

    client = httpx.AsyncClient()
    amap = AmapGateway(settings, db, client=client)
    qw = QWeatherGateway(settings, db, client=client)
    ds = DeepSeekGateway(settings, db, client=client)
    ds.stream_chat_with_tools = _hanging_stream  # type: ignore[method-assign]
    service = AssistantService(settings, db, cp, amap, qw, ds)
    await service.init()

    img_buf = bytearray(_VALID_PNG_HEADER + b"SECRET_IMAGE_BYTES")
    await service.image_semaphore.acquire()
    assert service.image_semaphore._value == 1

    try:
        gen = service.stream_chat(
            device_id=_DEVICE_A,
            message="看这张图",
            city="杭州市",
            image_bytes=img_buf,
            image_mime="image/png",
            preacquired_image_semaphore=True,
        )
        first_frame = await gen.__anext__()
        assert "event: meta" in first_frame
        # Advance generator so graph_task starts and enters the hanging LLM stream.
        next_task = asyncio.create_task(gen.__anext__())
        await asyncio.wait_for(started.wait(), timeout=2.0)

        # Cancel mid-flight and wait for cancellation/cleanup to complete.
        next_task.cancel()
        with pytest.raises(asyncio.CancelledError):
            await next_task
        await gen.aclose()

        assert task_cancelled is True
        assert len(img_buf) == 0  # wiped & cleared
        assert service.image_semaphore._value == 2  # released cleanly
        assert service._chat_semaphore._value == 3  # released cleanly
    finally:
        await service.close()
        await client.aclose()
        await cp.close()
        await db.close()


@pytest.mark.asyncio
async def test_checkpoint_store_utc_legacy_offset_and_cancel_rollback(tmp_path: Path) -> None:
    from app.db.checkpoint import CheckpointStore

    cp = CheckpointStore(tmp_path / "cp.db")
    await cp.init_db()
    try:
        conn, _lock = cp.get_shared_connection_and_lock()
        # Insert a legacy +08:00 row that expires at 2026-12-30T18:00:00+08:00 (= 2026-12-30T10:00:00Z).
        # At 2026-12-30T09:00:00Z it is NOT expired (1h remaining)!
        await conn.execute(
            """
            INSERT INTO assistant_threads (
                thread_id, device_id, session_id, title, message_count, created_at, updated_at, expires_at
            ) VALUES (?, ?, NULL, '旧时区对话', 2, ?, ?, ?);
            """,
            (
                "thr_legacy_plus8",
                _DEVICE_A,
                "2026-12-23T18:00:00+08:00",
                "2026-12-23T18:00:00+08:00",
                "2026-12-30T18:00:00+08:00",
            ),
        )
        not_expired_now = datetime(2026, 12, 30, 9, 0, tzinfo=timezone.utc)
        assert await cp.get_thread_for_device("thr_legacy_plus8", _DEVICE_A, now=not_expired_now) is not None
        assert await cp.purge_expired_threads(ttl_days=7, now=not_expired_now) == 0

        # At 2026-12-30T10:05:00Z it IS expired and gets purged cleanly!
        expired_now = datetime(2026, 12, 30, 10, 5, tzinfo=timezone.utc)
        assert await cp.purge_expired_threads(ttl_days=7, now=expired_now) == 1

        # Verify rollback safety leaves no dangling open transaction on shared connection
        with pytest.raises(PermissionError):
            await cp.upsert_thread("thr_owner", _DEVICE_A, title="a")
            await cp.upsert_thread("thr_owner", _DEVICE_B, title="hijack")
        assert conn._connection is not None
        assert not conn._connection.in_transaction
    finally:
        await cp.close()


@pytest.mark.asyncio
async def test_search_around_grid_cache_commute_no_fake_offset_and_category_group(tmp_path: Path) -> None:
    from app.agent.tools import _infer_category_group, tool_compare_commute
    from app.db.database import Database
    from app.gateways.amap import AmapGateway
    from app.schemas.party import CategoryGroup

    # Fixed dead-code bug: 0505/0506 -> LIGHT_SOCIAL before 05 -> DINING
    assert _infer_category_group("050500") == CategoryGroup.LIGHT_SOCIAL
    assert _infer_category_group("050600") == CategoryGroup.LIGHT_SOCIAL
    assert _infer_category_group("050100") == CategoryGroup.DINING

    upstream_calls = 0

    def _handler(request: httpx.Request) -> httpx.Response:
        nonlocal upstream_calls
        upstream_calls += 1
        if request.url.path == "/v5/place/around":
            return httpx.Response(
                200,
                json={
                    "status": "1",
                    "pois": [
                        {
                            "id": "B0CAFE01",
                            "name": "山池咖啡",
                            "location": "120.212,30.208",
                            "typecode": "050500",
                            "address": "滨江区1号",
                            "adname": "滨江区",
                            "business": {"cost": "45"},
                        }
                    ],
                },
            )
        if request.url.path == "/v5/place/text":
            return httpx.Response(200, json={"status": "1", "pois": []})
        return httpx.Response(500)

    settings = _make_settings(tmp_path)
    db = Database(settings.resolved_db_path)
    await db.init_db()
    client = httpx.AsyncClient(transport=httpx.MockTransport(_handler))
    try:
        amap = AmapGateway(settings, db, client=client)

        # search_around grid cache hit skips amap:search quota increment
        r1 = await amap.search_around("杭州市", 30.2081, 120.2121, "050500", radius=2000, page_size=10)
        r2 = await amap.search_around("杭州市", 30.2084, 120.2124, "050500", radius=2000, page_size=10)
        assert len(r1) == 1 and len(r2) == 1
        assert upstream_calls == 1
        quotas = await db.get_quota_snapshot(settings.default_quota_limits())
        search_q = next(q for q in quotas if q["quota_bucket"] == "amap:search")
        assert search_q["day_call_count"] == 1

        # compare_commute NEVER fabricates (+0.015, +0.015) fake offset when destination missing
        before_calls = upstream_calls
        res, _degs = await tool_compare_commute(amap, "杭州市", origin=(30.208, 120.212), destination=None)
        assert res["available"] is False
        assert res["options"] == []
        assert "缺少" in res["summary"]
        assert upstream_calls == before_calls
    finally:
        await client.aclose()
        await db.close()


def test_transitional_text_not_leaked_and_invalid_draft_json_rejected(tmp_path: Path) -> None:
    # 1. Transitional text before propose_gathering_draft MUST NOT leak before session_draft
    #    and MUST NOT suppress reply_text.
    def _transitional_draft_handler(request: httpx.Request) -> httpx.Response:
        if request.url.host == "llm.example.invalid":
            draft_args = json.dumps(
                {
                    "title": "周日桌游小聚",
                    "city": "杭州市",
                    "reply_text": "已整理好周日桌游小聚提议，请核对后点击确认创建。",
                },
                ensure_ascii=False,
            )
            return _sse_resp(
                [
                    {"choices": [{"delta": {"content": "我先帮你整理一下。"}}]},
                    {
                        "choices": [
                            {
                                "delta": {
                                    "tool_calls": [
                                        {
                                            "index": 0,
                                            "id": "call_td1",
                                            "type": "function",
                                            "function": {"name": "propose_gathering_draft", "arguments": draft_args},
                                        }
                                    ]
                                },
                                "finish_reason": "tool_calls",
                            }
                        ]
                    },
                ]
            )
        return httpx.Response(404)

    app_td = create_app(
        _make_settings(tmp_path / "td"),
        http_client=httpx.AsyncClient(transport=httpx.MockTransport(_transitional_draft_handler)),
    )
    with TestClient(app_td) as client:
        r = client.post(
            "/api/v1/ai/chat/stream",
            headers={"X-Device-Id": _DEVICE_A},
            files={"message": (None, "帮我组周日桌游局"), "city": (None, "杭州市")},
        )
        assert r.status_code == 200
        events = _parse_sse_events(r.text)
        ev_names = [n for n, _ in events]
        assert ev_names.index("session_draft") < ev_names.index("text_delta")
        full_text = "".join(d["delta"] for n, d in events if n == "text_delta")
        assert "我先帮你整理一下。" not in full_text
        assert "周日桌游小聚" in full_text

    # 2. Invalid JSON in propose_gathering_draft MUST NOT emit a bogus empty "周末小聚" card
    draft_retry_calls = 0

    def _invalid_draft_handler(request: httpx.Request) -> httpx.Response:
        nonlocal draft_retry_calls
        if request.url.host == "llm.example.invalid":
            draft_retry_calls += 1
            if draft_retry_calls == 1:
                return _sse_resp(
                    [
                        {
                            "choices": [
                                {
                                    "delta": {
                                        "tool_calls": [
                                            {
                                                "index": 0,
                                                "id": "call_bad_d1",
                                                "type": "function",
                                                "function": {"name": "propose_gathering_draft", "arguments": "{BROKEN_JSON"},
                                            }
                                        ]
                                    },
                                    "finish_reason": "tool_calls",
                                }
                            ]
                        }
                    ]
                )
            return _sse_resp(
                [
                    {"choices": [{"delta": {"content": "参数异常，请补充标题和成员后再试。"}, "finish_reason": "stop"}]}
                ]
            )
        return httpx.Response(404)

    app_bad = create_app(
        _make_settings(tmp_path / "bad_draft"),
        http_client=httpx.AsyncClient(transport=httpx.MockTransport(_invalid_draft_handler)),
    )
    with TestClient(app_bad) as client:
        r = client.post(
            "/api/v1/ai/chat/stream",
            headers={"X-Device-Id": _DEVICE_A},
            files={"message": (None, "帮我组个局"), "city": (None, "杭州市")},
        )
        assert r.status_code == 200
        events = _parse_sse_events(r.text)
        ev_names = [n for n, _ in events]
        assert "session_draft" not in ev_names
        assert draft_retry_calls == 2
        assert any(n == "done" for n, _ in events)
        full_text = "".join(d["delta"] for n, d in events if n == "text_delta")
        assert "参数异常" in full_text

    # 3. Transitional text before truncated tool_call MUST NOT suppress truncation notice
    def _trans_trunc_handler(request: httpx.Request) -> httpx.Response:
        if request.url.host == "llm.example.invalid":
            return _sse_resp(
                [
                    {"choices": [{"delta": {"content": "我先帮你查。"}}]},
                    {
                        "choices": [
                            {
                                "delta": {
                                    "tool_calls": [
                                        {
                                            "index": 0,
                                            "id": "ct2",
                                            "type": "function",
                                            "function": {"name": "search_places", "arguments": '{"keyword":"火'},
                                        }
                                    ]
                                },
                                "finish_reason": "length",
                            }
                        ]
                    },
                ]
            )
        return httpx.Response(404)

    app_tt = create_app(
        _make_settings(tmp_path / "tt"),
        http_client=httpx.AsyncClient(transport=httpx.MockTransport(_trans_trunc_handler)),
    )
    with TestClient(app_tt) as client:
        r = client.post(
            "/api/v1/ai/chat/stream",
            headers={"X-Device-Id": _DEVICE_A},
            files={"message": (None, "帮我搜"), "city": (None, "杭州市")},
        )
        assert r.status_code == 200
        events = _parse_sse_events(r.text)
        full_text = "".join(d["delta"] for n, d in events if n == "text_delta")
        assert "我先帮你查。" not in full_text
        assert "截断" in full_text
