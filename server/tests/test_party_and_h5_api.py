"""End-to-end offline tests for Slice 1B (17 operations across Sessions, Participants, PublicH5, Planning).

Uses temporary SQLite databases and httpx.MockTransport — zero live API quota burned.
"""

from __future__ import annotations

import asyncio
import hashlib
import json
import re
import time
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any

import httpx
from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app

_BASE32_RE = re.compile(r"^[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{10}$")
_VOTE_KEYS = frozenset({"vote_count", "votes", "voting_plans", "my_vote", "plan_votes"})


def _make_settings(tmp_path: Path, **overrides: Any) -> Settings:
    defaults: dict[str, Any] = dict(
        _env_file=None,
        amap_web_key="TEST_AMAP_KEY_SECRET_DO_NOT_LEAK",
        amap_qps_limit=10.0,
        amap_search_monthly_limit=4500,
        amap_search_daily_limit=200,
        amap_lbs_monthly_limit=120000,
        amap_lbs_daily_limit=5000,
        qweather_api_host="test-qw.example.invalid",
        qweather_api_key="TEST_QW_KEY_SECRET",
        qweather_monthly_limit=45000,
        qweather_daily_limit=1800,
        llm_base_url="https://llm.example.invalid/v1",
        llm_api_key="",  # Force deterministic RULE_FALLBACK unless overridden
        llm_model="deepseek-flash",
        llm_chat_daily_limit=100,
        llm_vision_daily_limit=50,
        public_base_url="https://127.0.0.1:8443",
        db_path=str(tmp_path / "gatherpoint.db"),
        checkpoint_db_path=str(tmp_path / "langgraph_checkpoints.db"),
    )
    defaults.update(overrides)
    return Settings(**defaults)


def _mock_transport(recorded_urls: list[str]) -> httpx.MockTransport:
    def _handler(request: httpx.Request) -> httpx.Response:
        url = str(request.url)
        recorded_urls.append(url)
        host = request.url.host
        path = request.url.path

        if "restapi.amap.com" in host:
            if path == "/v5/place/around":
                types = request.url.params.get("types", "")
                if "060101" in types:
                    return httpx.Response(
                        200,
                        json={
                            "status": "1",
                            "pois": [
                                {
                                    "id": "HUB001",
                                    "name": "龙湖滨江天街",
                                    "location": "120.212000,30.208000",
                                    "typecode": "060101",
                                    "address": "江汉路1515号",
                                    "business_area": "滨江",
                                }
                            ],
                        },
                    )
                if "050100" in types or "050200" in types:
                    return httpx.Response(
                        200,
                        json={
                            "status": "1",
                            "pois": [
                                {
                                    "id": f"DIN00{i}",
                                    "name": f"清淡杭帮菜馆{i}号",
                                    "location": f"120.{2120 + i:04d}00,30.208{i}00",
                                    "typecode": "050100",
                                    "address": f"江汉路{100 + i}号",
                                    "business_area": "滨江",
                                    "business": {
                                        "rating": f"{4.7 - i * 0.1:.1f}",
                                        "cost": str(68 + i * 5),
                                        "keytag": "杭帮菜 聚餐 包厢",
                                        "opentime_today": "11:00-22:00",
                                    },
                                    "indoor": {"cpid": "MALL_BJ", "floor": "4楼"},
                                    "photos": [{"url": f"https://img.example.invalid/din{i}.jpg"}],
                                }
                                for i in range(1, 5)
                            ],
                        },
                    )
                # Entertainment / Light social
                return httpx.Response(
                    200,
                    json={
                        "status": "1",
                        "pois": [
                            {
                                "id": f"AFT00{i}",
                                "name": f"室内桌游咖啡{i}号",
                                "location": f"120.{2121 + i:04d}00,30.208{i}00",
                                "typecode": "080300",
                                "address": f"江汉路{200 + i}号",
                                "business_area": "滨江",
                                "business": {
                                    "rating": f"{4.6 - i * 0.1:.1f}",
                                    "cost": str(25 + i * 3),
                                    "keytag": "桌游 室内 咖啡",
                                    "opentime_today": "12:00-23:30",
                                },
                                "indoor": {"cpid": "MALL_BJ", "floor": "5楼"},
                                "photos": [],
                            }
                            for i in range(1, 5)
                        ],
                    },
                )
            if path == "/v3/distance":
                return httpx.Response(
                    200,
                    json={
                        "status": "1",
                        "results": [
                            {"origin_id": str(idx + 1), "dest_id": "1", "distance": "3200", "duration": "780"}
                            for idx in range(8)
                        ],
                    },
                )
            if path == "/v3/direction/transit/integrated":
                return httpx.Response(
                    200,
                    json={
                        "status": "1",
                        "route": {
                            "distance": "3500",
                            "transits": [
                                {"duration": "1200", "cost": "4", "walking_distance": "350"}
                            ],
                        },
                    },
                )
            return httpx.Response(200, json={"status": "1", "pois": []})

        if host == "test-qw.example.invalid":
            if path == "/v7/weather/now":
                return httpx.Response(
                    200,
                    json={
                        "code": "200",
                        "now": {"temp": "20", "text": "晴", "icon": "100", "precip": "0.0"},
                    },
                )
            if path == "/v7/weather/7d":
                today = datetime.now(timezone.utc).date()
                daily = [
                    {
                        "fxDate": (today + timedelta(days=d)).isoformat(),
                        "tempMax": "23",
                        "tempMin": "15",
                        "textDay": "晴",
                        "iconDay": "100",
                        "precip": "0.0",
                    }
                    for d in range(7)
                ]
                return httpx.Response(200, json={"code": "200", "daily": daily})
            if path == "/v7/weather/24h":
                return httpx.Response(200, json={"code": "200", "hourly": []})
            if "/weatheralert/" in path:
                return httpx.Response(200, json={"alerts": []})
            return httpx.Response(200, json={"code": "200", "daily": []})

        return httpx.Response(500, json={"error": "unexpected mock url", "url": url})

    return httpx.MockTransport(_handler)


def _create_session(client: TestClient, *, mode: str = "COMBO", hours_ahead: int = 24) -> dict[str, Any]:
    target = (datetime.now(timezone.utc) + timedelta(hours=hours_ahead)).isoformat()
    resp = client.post(
        "/api/v1/sessions",
        json={
            "title": "周五滨江小聚",
            "city": "杭州市",
            "target_time": target,
            "time_slot": "DINNER",
            "mode": mode,
        },
    )
    assert resp.status_code == 201, resp.text
    return resp.json()


def _participant_payload(idx: int, **overrides: Any) -> dict[str, Any]:
    base: dict[str, Any] = {
        "nickname": f"搭子{idx}",
        "origin_name": f"地铁站{idx}",
        "origin_gcj02_lat": 30.20 + idx * 0.005,
        "origin_gcj02_lng": 120.20 + idx * 0.005,
        "travel_mode": "TRANSIT" if idx % 2 == 1 else "DRIVING",
        "budget_max": 180,
        "hard_avoid_tags": [],
        "prefer_categories": ["CANTON_ZHEJIANG"],
        "is_active": True,
        "source": "MANUAL",
    }
    base.update(overrides)
    return base


def _poll_job_until_done(
    client: TestClient,
    session_id: str,
    job_id: str,
    headers: dict[str, str],
) -> dict[str, Any]:
    deadline = time.monotonic() + 15.0
    last: dict[str, Any] = {}
    while time.monotonic() < deadline:
        resp = client.get(f"/api/v1/sessions/{session_id}/jobs/{job_id}", headers=headers)
        assert resp.status_code == 200, resp.text
        last = resp.json()
        if last["status"] in ("SUCCEEDED", "CONFLICT", "FAILED"):
            return last
        time.sleep(0.05)
    raise AssertionError(f"Job {job_id} did not finish in time; last={last}")


def _assert_no_vote_keys(obj: Any) -> None:
    if isinstance(obj, dict):
        for k, v in obj.items():
            assert k not in _VOTE_KEYS, f"Legacy vote key leaked: {k}"
            _assert_no_vote_keys(v)
    elif isinstance(obj, list):
        for item in obj:
            _assert_no_vote_keys(item)


def _assert_no_nullable_keys(obj: Any) -> None:
    if isinstance(obj, dict):
        assert "nullable" not in obj, f"OpenAPI 3.0 nullable found: {obj}"
        for v in obj.values():
            _assert_no_nullable_keys(v)
    elif isinstance(obj, list):
        for item in obj:
            _assert_no_nullable_keys(item)


def _run_sql(app: Any, sql: str, params: tuple[Any, ...] = ()) -> list[dict[str, Any]]:
    async def _exec() -> list[dict[str, Any]]:
        db = app.state.db
        async with db.immediate_transaction() as conn:
            cursor = await conn.execute(sql, params)
            rows = await cursor.fetchall()
        return [dict(r) for r in rows]

    # Run inside TestClient's portal loop when active.
    return asyncio.run(_exec()) if not hasattr(app, "_portal") else app._portal.call(_exec)


def test_full_lifecycle_swap_confirm_after_party_and_zero_votes(tmp_path: Path) -> None:
    recorded_urls: list[str] = []
    settings = _make_settings(tmp_path)
    async_client = httpx.AsyncClient(transport=_mock_transport(recorded_urls))
    app = create_app(settings, http_client=async_client)

    with TestClient(app) as client:
        # 1. Create session + verify plaintext token returned once & hashed in DB
        created = _create_session(client, mode="COMBO", hours_ahead=24)
        session = created["session"]
        session_id = session["session_id"]
        share_code = session["share_code"]
        token = created["organizer_token"]
        headers = {"X-Organizer-Token": token}

        assert _BASE32_RE.fullmatch(share_code)
        assert session["status"] == "COLLECTING"
        assert session["planning_version"] == 0

        # Unauthorized access rejected
        assert client.get(f"/api/v1/sessions/{session_id}").status_code == 401
        assert (
            client.get(
                f"/api/v1/sessions/{session_id}",
                headers={"X-Organizer-Token": "wrong-token"},
            ).status_code
            == 401
        )

        # Verify only SHA-256 hash is persisted in SQLite
        async def _check_hash() -> dict[str, Any]:
            async with app.state.db.connection() as conn:
                async with conn.execute(
                    "SELECT organizer_token_hash FROM party_sessions WHERE session_id = ?;",
                    (session_id,),
                ) as cur:
                    return dict(await cur.fetchone())

        row = client.portal.call(_check_hash)
        assert row["organizer_token_hash"] == hashlib.sha256(token.encode("utf-8")).hexdigest()
        assert token not in row["organizer_token_hash"]

        # 2. Organizer participant CRUD (add / batch / patch / atomic-origin 422 / delete)
        r_add = client.post(
            f"/api/v1/sessions/{session_id}/participants",
            headers=headers,
            json=_participant_payload(1),
        )
        assert r_add.status_code == 201, r_add.text
        p1_id = r_add.json()["participant"]["id"]
        assert r_add.json()["planning_version"] == 1

        r_batch = client.post(
            f"/api/v1/sessions/{session_id}/participants/batch",
            headers=headers,
            json={"participants": [_participant_payload(2), _participant_payload(3), _participant_payload(4)]},
        )
        assert r_batch.status_code == 201, r_batch.text
        assert r_batch.json()["participant_count"] == 4
        p4_id = r_batch.json()["participants"][2]["id"]

        # Partial origin update rejected with 422
        r_bad_origin = client.patch(
            f"/api/v1/sessions/{session_id}/participants/{p1_id}",
            headers=headers,
            json={"origin_name": "凤起路"},
        )
        assert r_bad_origin.status_code == 422

        # Valid patch updates is_active & increments planning_version
        v_before = r_batch.json()["planning_version"]
        r_patch = client.patch(
            f"/api/v1/sessions/{session_id}/participants/{p4_id}",
            headers=headers,
            json={"is_active": False},
        )
        assert r_patch.status_code == 200
        assert r_patch.json()["participant"]["is_active"] is False
        assert r_patch.json()["planning_version"] == v_before + 1

        r_del = client.delete(
            f"/api/v1/sessions/{session_id}/participants/{p4_id}",
            headers=headers,
        )
        assert r_del.status_code == 200
        assert r_del.json()["deleted_id"] == p4_id
        assert r_del.json()["participant_count"] == 3

        # 3. Session PATCH: title doesn't bump version; city bumps version; COMPLETED blocked in COLLECTING
        v_now = r_del.json()["planning_version"]
        r_title = client.patch(
            f"/api/v1/sessions/{session_id}",
            headers=headers,
            json={"title": "改个名字"},
        )
        assert r_title.status_code == 200
        assert r_title.json()["session"]["planning_version"] == v_now

        r_complete_early = client.patch(
            f"/api/v1/sessions/{session_id}",
            headers=headers,
            json={"status": "COMPLETED"},
        )
        assert r_complete_early.status_code == 409
        assert r_complete_early.json()["error"]["code"] == "SESSION_LOCKED"

        # 4. parse-chat with missing LLM key returns fallback drafts without writing to DB
        r_parse = client.post(
            f"/api/v1/sessions/{session_id}/parse-chat",
            headers=headers,
            json={"raw_text": "小明：我从文泽路地铁站出发，预算150，不吃辣\n小红：从学院路过去，人均200"},
        )
        assert r_parse.status_code == 200, r_parse.text
        assert "LLM_UNAVAILABLE_FALLBACK_RULES" in r_parse.json()["degradations"]
        assert len(r_parse.json()["drafts"]) == 2
        assert client.get(f"/api/v1/sessions/{session_id}", headers=headers).json()["participants"].__len__() == 3

        # 5. Generate plans (202) -> fingerprint dedup -> poll until SUCCEEDED
        r_gen = client.post(
            f"/api/v1/sessions/{session_id}/generate",
            headers=headers,
            json={"force_recalculate": False},
        )
        assert r_gen.status_code == 202, r_gen.text
        job_id = r_gen.json()["job_id"]

        r_gen_dedup = client.post(
            f"/api/v1/sessions/{session_id}/generate",
            headers=headers,
            json={"force_recalculate": False},
        )
        assert r_gen_dedup.status_code == 202
        assert r_gen_dedup.json()["job_id"] == job_id

        job_done = _poll_job_until_done(client, session_id, job_id, headers)
        assert job_done["status"] == "SUCCEEDED", job_done
        assert job_done["result"] is not None
        assert len(job_done["result"]["plans"]) >= 1

        # 6. GET /plans has ZERO vote fields
        r_plans = client.get(f"/api/v1/sessions/{session_id}/plans", headers=headers)
        assert r_plans.status_code == 200
        plans_bundle = r_plans.json()
        _assert_no_vote_keys(plans_bundle)
        plan_id = plans_bundle["plans"][0]["plan_id"]
        orig_dining_id = plans_bundle["plans"][0]["dining_poi"]["poi_id"]

        # H5 State 1 in GENERATED exposes has_draft_plans=True and NO voting plans
        r_pub_gen = client.get(f"/api/v1/public/sessions/{share_code}")
        assert r_pub_gen.status_code == 200
        pub_gen = r_pub_gen.json()
        assert pub_gen["has_draft_plans"] is True
        assert pub_gen["confirmed_plan"] is None
        _assert_no_vote_keys(pub_gen)

        # 7. Swap POI -> ZERO external HTTP calls
        calls_before_swap = len(recorded_urls)
        r_swap = client.post(
            f"/api/v1/sessions/{session_id}/plans/{plan_id}/swap",
            headers=headers,
            json={"target": "DINING", "exclude_poi_ids": []},
        )
        assert r_swap.status_code == 200, r_swap.text
        assert len(recorded_urls) == calls_before_swap, "swap must trigger 0 external calls"
        assert r_swap.json()["plan"]["dining_poi"]["poi_id"] != orig_dining_id

        # Check-in rejected while GENERATED
        r_checkin_early = client.put(
            f"/api/v1/public/sessions/{share_code}/checkin",
            headers={"Idempotency-Key": "checkin-early-key-01"},
            json={"nickname": "搭子1", "status": "ON_THE_WAY"},
        )
        assert r_checkin_early.status_code == 409
        assert r_checkin_early.json()["error"]["code"] == "SESSION_LOCKED"

        # 8. Confirm plan -> idempotent repeat 200; wrong plan_id 409; PATCH config 409
        r_confirm = client.post(
            f"/api/v1/sessions/{session_id}/confirm",
            headers=headers,
            json={"plan_id": plan_id},
        )
        assert r_confirm.status_code == 200, r_confirm.text
        assert r_confirm.json()["session"]["status"] == "CONFIRMED"
        assert r_confirm.json()["public_confirmed_plan"]["plan_id"] == plan_id

        r_confirm_again = client.post(
            f"/api/v1/sessions/{session_id}/confirm",
            headers=headers,
            json={"plan_id": plan_id},
        )
        assert r_confirm_again.status_code == 200

        r_confirm_other = client.post(
            f"/api/v1/sessions/{session_id}/confirm",
            headers=headers,
            json={"plan_id": "plan_nonexistent_other"},
        )
        assert r_confirm_other.status_code == 409
        assert r_confirm_other.json()["error"]["code"] == "SESSION_LOCKED"

        r_patch_locked = client.patch(
            f"/api/v1/sessions/{session_id}",
            headers=headers,
            json={"city": "上海市"},
        )
        assert r_patch_locked.status_code == 409
        assert r_patch_locked.json()["error"]["code"] == "SESSION_LOCKED"

        # 9. After-party suggestions -> ZERO Amap search calls, cache_only=True
        calls_before_after = len(recorded_urls)
        r_after = client.post(
            f"/api/v1/sessions/{session_id}/after-party",
            headers=headers,
            json={"blacklist_poi_ids": [], "whitelist_poi_ids": []},
        )
        assert r_after.status_code == 200, r_after.text
        assert r_after.json()["cache_only"] is True
        assert len(recorded_urls) == calls_before_after, "after-party must trigger 0 external calls"

        # 10. Manual complete CONFIRMED -> COMPLETED (idempotent repeat 200)
        r_done = client.patch(
            f"/api/v1/sessions/{session_id}",
            headers=headers,
            json={"status": "COMPLETED"},
        )
        assert r_done.status_code == 200
        assert r_done.json()["session"]["status"] == "COMPLETED"

        r_done_again = client.patch(
            f"/api/v1/sessions/{session_id}",
            headers=headers,
            json={"status": "COMPLETED"},
        )
        assert r_done_again.status_code == 200
        assert r_done_again.json()["session"]["status"] == "COMPLETED"

        # Votes endpoint permanently removed -> 404
        assert client.post(f"/api/v1/public/sessions/{share_code}/votes", json={}).status_code == 404


def test_h5_idempotency_8_cap_and_privacy(tmp_path: Path) -> None:
    settings = _make_settings(tmp_path)
    app = create_app(settings)

    with TestClient(app) as client:
        created = _create_session(client)
        session_id = created["session"]["session_id"]
        share_code = created["session"]["share_code"]
        token = created["organizer_token"]
        headers = {"X-Organizer-Token": token}

        # Missing / blank Idempotency-Key -> 422
        assert (
            client.post(
                f"/api/v1/public/sessions/{share_code}/participants",
                json={k: v for k, v in _participant_payload(1).items() if k not in ("is_active", "source")},
            ).status_code
            == 422
        )
        assert (
            client.post(
                f"/api/v1/public/sessions/{share_code}/participants",
                headers={"Idempotency-Key": "        "},
                json={k: v for k, v in _participant_payload(1).items() if k not in ("is_active", "source")},
            ).status_code
            == 422
        )

        # Fill 8 participants via H5
        keys = [f"h5-idemp-key-{i:04d}" for i in range(1, 9)]
        for idx, key in enumerate(keys, start=1):
            payload = _participant_payload(idx, nickname=f"朋友{idx}", budget_max=150, hard_avoid_tags=["NO_SPICY"])
            payload.pop("is_active")
            payload.pop("source")
            resp = client.post(
                f"/api/v1/public/sessions/{share_code}/participants",
                headers={"Idempotency-Key": key},
                json=payload,
            )
            assert resp.status_code == 200, resp.text
            assert resp.json()["updated"] is False
            assert resp.json()["participant_count"] == idx

        # 9th distinct key rejected with 409 PARTICIPANT_LIMIT_REACHED
        ninth_payload = _participant_payload(9, nickname="第九人")
        ninth_payload.pop("is_active")
        ninth_payload.pop("source")
        r_ninth = client.post(
            f"/api/v1/public/sessions/{share_code}/participants",
            headers={"Idempotency-Key": "h5-idemp-key-0009"},
            json=ninth_payload,
        )
        assert r_ninth.status_code == 409
        assert r_ninth.json()["error"]["code"] == "PARTICIPANT_LIMIT_REACHED"

        # Existing key CAN still update own record at 8/8!
        edit_payload = _participant_payload(1, nickname="朋友1改名", budget_max=220)
        edit_payload.pop("is_active")
        edit_payload.pop("source")
        r_edit = client.post(
            f"/api/v1/public/sessions/{share_code}/participants",
            headers={"Idempotency-Key": keys[0]},
            json=edit_payload,
        )
        assert r_edit.status_code == 200, r_edit.text
        assert r_edit.json()["updated"] is True
        assert r_edit.json()["nickname"] == "朋友1改名"
        assert r_edit.json()["participant_count"] == 8

        # Privacy check on GET /public/sessions/{share_code}
        r_pub = client.get(f"/api/v1/public/sessions/{share_code}")
        assert r_pub.status_code == 200
        pub_text = r_pub.text
        for forbidden in (
            token,
            "organizer_token",
            "organizer_token_hash",
            "origin_gcj02_lat",
            "origin_gcj02_lng",
            "budget_max",
            "hard_avoid_tags",
            "NO_SPICY",
            "voting_plans",
            settings.amap_web_key,
        ):
            assert forbidden not in pub_text, f"Sensitive value leaked in public H5: {forbidden}"

        # Confirm organizer still sees updated participant
        detail = client.get(f"/api/v1/sessions/{session_id}", headers=headers).json()
        assert len(detail["participants"]) == 8
        assert detail["participants"][0]["nickname"] == "朋友1改名"


def test_h5_checkin_expiry_and_12h_lazy_autocomplete(tmp_path: Path) -> None:
    recorded_urls: list[str] = []
    settings = _make_settings(tmp_path)
    async_client = httpx.AsyncClient(transport=_mock_transport(recorded_urls))
    app = create_app(settings, http_client=async_client)

    with TestClient(app) as client:
        created = _create_session(client, mode="COMBO", hours_ahead=2)
        session_id = created["session"]["session_id"]
        share_code = created["session"]["share_code"]
        headers = {"X-Organizer-Token": created["organizer_token"]}

        # Add 3 participants, generate & confirm
        r_batch = client.post(
            f"/api/v1/sessions/{session_id}/participants/batch",
            headers=headers,
            json={"participants": [_participant_payload(i) for i in range(1, 4)]},
        )
        assert r_batch.status_code == 201
        job = client.post(f"/api/v1/sessions/{session_id}/generate", headers=headers, json={}).json()
        done = _poll_job_until_done(client, session_id, job["job_id"], headers)
        assert done["status"] == "SUCCEEDED"
        plan_id = done["result"]["plans"][0]["plan_id"]
        assert client.post(
            f"/api/v1/sessions/{session_id}/confirm",
            headers=headers,
            json={"plan_id": plan_id},
        ).status_code == 200

        # Check-in works in CONFIRMED (including 8/8 self-update & 9th key rejected)
        for i in range(1, 9):
            r_ci = client.put(
                f"/api/v1/public/sessions/{share_code}/checkin",
                headers={"Idempotency-Key": f"checkin-key-{i:04d}"},
                json={"nickname": f"人{i}", "status": "ON_THE_WAY", "seat_note": f"A{i}"},
            )
            assert r_ci.status_code == 200
        assert (
            client.put(
                f"/api/v1/public/sessions/{share_code}/checkin",
                headers={"Idempotency-Key": "checkin-key-0009"},
                json={"nickname": "人9", "status": "ARRIVED"},
            ).json()["error"]["code"]
            == "PARTICIPANT_LIMIT_REACHED"
        )
        r_ci_self = client.put(
            f"/api/v1/public/sessions/{share_code}/checkin",
            headers={"Idempotency-Key": "checkin-key-0001"},
            json={"nickname": "人1", "status": "ARRIVED", "seat_note": "4楼A18靠窗"},
        )
        assert r_ci_self.status_code == 200
        assert any(c["status"] == "ARRIVED" and c["seat_note"] == "4楼A18靠窗" for c in r_ci_self.json()["checkins"])

        # Backdate target_time to now - 13h -> 12h read-time lazy auto-complete!
        past_target = (datetime.now(timezone.utc) - timedelta(hours=13)).isoformat()

        async def _backdate_target() -> None:
            async with app.state.db.immediate_transaction() as conn:
                await conn.execute(
                    "UPDATE party_sessions SET target_time = ? WHERE session_id = ?;",
                    (past_target, session_id),
                )

        client.portal.call(_backdate_target)

        # GET /public/sessions/{code} transitions CONFIRMED -> COMPLETED while preserving recap
        r_pub_done = client.get(f"/api/v1/public/sessions/{share_code}")
        assert r_pub_done.status_code == 200
        assert r_pub_done.json()["status"] == "COMPLETED"
        assert r_pub_done.json()["confirmed_plan"] is not None
        assert len(r_pub_done.json()["checkins"]) == 8

        # Organizer GET confirms status=COMPLETED & completed_at populated
        r_org_done = client.get(f"/api/v1/sessions/{session_id}", headers=headers)
        assert r_org_done.status_code == 200
        assert r_org_done.json()["session"]["status"] == "COMPLETED"

        async def _fetch_completed_at() -> str | None:
            async with app.state.db.connection() as conn:
                async with conn.execute(
                    "SELECT completed_at FROM party_sessions WHERE session_id = ?;",
                    (session_id,),
                ) as cur:
                    row = await cur.fetchone()
                    return row["completed_at"] if row is not None else None

        assert client.portal.call(_fetch_completed_at) is not None

        # Subsequent check-in in COMPLETED is rejected with 409 SESSION_LOCKED
        r_ci_locked = client.put(
            f"/api/v1/public/sessions/{share_code}/checkin",
            headers={"Idempotency-Key": "checkin-key-0001"},
            json={"nickname": "人1", "status": "ARRIVED"},
        )
        assert r_ci_locked.status_code == 409
        assert r_ci_locked.json()["error"]["code"] == "SESSION_LOCKED"

        # Backdate expires_at -> 410 SESSION_EXPIRED
        expired_at = (datetime.now(timezone.utc) - timedelta(minutes=5)).isoformat()

        async def _expire_session() -> None:
            async with app.state.db.immediate_transaction() as conn:
                await conn.execute(
                    "UPDATE party_sessions SET expires_at = ? WHERE session_id = ?;",
                    (expired_at, session_id),
                )

        client.portal.call(_expire_session)
        r_exp = client.get(f"/api/v1/public/sessions/{share_code}")
        assert r_exp.status_code == 410
        assert r_exp.json()["error"]["code"] == "SESSION_EXPIRED"


def test_openapi_slice_1b_has_19_ops_zero_nullable_zero_votes(tmp_path: Path) -> None:
    app = create_app(_make_settings(tmp_path))
    spec = app.openapi()
    assert spec["openapi"].startswith("3.1")
    _assert_no_nullable_keys(spec)

    op_ids: set[str] = set()
    for path, methods in spec["paths"].items():
        assert "/votes" not in path
        for method, op in methods.items():
            if method.lower() in ("get", "post", "put", "patch", "delete"):
                op_ids.add(op["operationId"])

    expected_ops = {
        "getHealth",
        "searchGeoLandmarks",
        "createSession",
        "getSessionDetail",
        "updateSession",
        "confirmSessionPlan",
        "addParticipant",
        "batchAddParticipants",
        "updateParticipant",
        "deleteParticipant",
        "parseWeChatText",
        "getPublicSession",
        "submitPublicParticipant",
        "upsertSessionCheckin",
        "startPlanGeneration",
        "getGenerationJob",
        "getSessionPlans",
        "swapPlanPoi",
        "getAfterPartySuggestions",
    }
    assert expected_ops.issubset(op_ids), f"Missing Slice 1B ops: {sorted(expected_ops - op_ids)}"


def test_polling_weak_etag_304_and_state_mutation(tmp_path: Path) -> None:
    recorded_urls: list[str] = []
    settings = _make_settings(tmp_path)
    async_client = httpx.AsyncClient(transport=_mock_transport(recorded_urls))
    app = create_app(settings, http_client=async_client)

    with TestClient(app) as client:
        created = _create_session(client, mode="COMBO", hours_ahead=24)
        session_id = created["session"]["session_id"]
        share_code = created["session"]["share_code"]
        headers = {"X-Organizer-Token": created["organizer_token"]}

        # 1. GET /sessions/{id}: initial 200 with weak ETag -> matching If-None-Match returns 304
        r_sess_1 = client.get(f"/api/v1/sessions/{session_id}", headers=headers)
        assert r_sess_1.status_code == 200
        etag_sess_1 = r_sess_1.headers.get("etag")
        assert etag_sess_1 is not None and etag_sess_1.startswith('W/"') and etag_sess_1.endswith('"')

        r_sess_304 = client.get(
            f"/api/v1/sessions/{session_id}",
            headers={**headers, "If-None-Match": etag_sess_1},
        )
        assert r_sess_304.status_code == 304
        assert r_sess_304.content == b""
        assert r_sess_304.headers.get("etag") == etag_sess_1

        # Comma-separated strong tag & wildcard both match weak ETag
        strong_tag = etag_sess_1[2:]
        r_sess_304_list = client.get(
            f"/api/v1/sessions/{session_id}",
            headers={**headers, "If-None-Match": f'"unrelated-tag", {strong_tag}'},
        )
        assert r_sess_304_list.status_code == 304

        r_sess_304_star = client.get(
            f"/api/v1/sessions/{session_id}",
            headers={**headers, "If-None-Match": "*"},
        )
        assert r_sess_304_star.status_code == 304

        # 2. GET /public/sessions/{code}: initial 200 with weak ETag -> matching returns 304
        r_pub_1 = client.get(f"/api/v1/public/sessions/{share_code}")
        assert r_pub_1.status_code == 200
        etag_pub_1 = r_pub_1.headers.get("etag")
        assert etag_pub_1 is not None and etag_pub_1.startswith('W/"')

        r_pub_304 = client.get(
            f"/api/v1/public/sessions/{share_code}",
            headers={"If-None-Match": etag_pub_1},
        )
        assert r_pub_304.status_code == 304
        assert r_pub_304.content == b""
        assert r_pub_304.headers.get("etag") == etag_pub_1

        # 3. Mutate session state (add participants) -> both endpoints return 200 with NEW ETags
        r_batch = client.post(
            f"/api/v1/sessions/{session_id}/participants/batch",
            headers=headers,
            json={"participants": [_participant_payload(1), _participant_payload(2), _participant_payload(3)]},
        )
        assert r_batch.status_code == 201

        r_sess_2 = client.get(
            f"/api/v1/sessions/{session_id}",
            headers={**headers, "If-None-Match": etag_sess_1},
        )
        assert r_sess_2.status_code == 200
        etag_sess_2 = r_sess_2.headers.get("etag")
        assert etag_sess_2 is not None and etag_sess_2 != etag_sess_1

        r_pub_2 = client.get(
            f"/api/v1/public/sessions/{share_code}",
            headers={"If-None-Match": etag_pub_1},
        )
        assert r_pub_2.status_code == 200
        etag_pub_2 = r_pub_2.headers.get("etag")
        assert etag_pub_2 is not None and etag_pub_2 != etag_pub_1

        # 4. GET /sessions/{id}/jobs/{job_id}: 200 -> 304 -> mismatched returns 200
        gen = client.post(f"/api/v1/sessions/{session_id}/generate", headers=headers, json={})
        assert gen.status_code == 202
        job_id = gen.json()["job_id"]
        _poll_job_until_done(client, session_id, job_id, headers)

        r_job_1 = client.get(f"/api/v1/sessions/{session_id}/jobs/{job_id}", headers=headers)
        assert r_job_1.status_code == 200
        etag_job_1 = r_job_1.headers.get("etag")
        assert etag_job_1 is not None and etag_job_1.startswith('W/"')

        r_job_304 = client.get(
            f"/api/v1/sessions/{session_id}/jobs/{job_id}",
            headers={**headers, "If-None-Match": etag_job_1},
        )
        assert r_job_304.status_code == 304
        assert r_job_304.content == b""
        assert r_job_304.headers.get("etag") == etag_job_1

        r_job_miss = client.get(
            f"/api/v1/sessions/{session_id}/jobs/{job_id}",
            headers={**headers, "If-None-Match": 'W/"0000000000000000"'},
        )
        assert r_job_miss.status_code == 200
        assert r_job_miss.headers.get("etag") == etag_job_1


def test_input_validation_hygiene_whitespace_and_exclude_caps(tmp_path: Path) -> None:
    settings = _make_settings(tmp_path)
    app = create_app(settings)

    with TestClient(app) as client:
        target = (datetime.now(timezone.utc) + timedelta(hours=24)).isoformat()

        # Whitespace-only CreateSessionRequest.title / city -> 422
        assert (
            client.post(
                "/api/v1/sessions",
                json={"title": "   ", "city": "杭州市", "target_time": target, "time_slot": "DINNER", "mode": "COMBO"},
            ).status_code
            == 422
        )
        assert (
            client.post(
                "/api/v1/sessions",
                json={"title": "周五聚会", "city": "   ", "target_time": target, "time_slot": "DINNER", "mode": "COMBO"},
            ).status_code
            == 422
        )

        # Valid session for subsequent checks
        created = _create_session(client)
        session_id = created["session"]["session_id"]
        share_code = created["session"]["share_code"]
        headers = {"X-Organizer-Token": created["organizer_token"]}

        # Whitespace-only ParticipantUpsertRequest.nickname / origin_name -> 422
        assert (
            client.post(
                f"/api/v1/sessions/{session_id}/participants",
                headers=headers,
                json=_participant_payload(1, nickname="   "),
            ).status_code
            == 422
        )
        assert (
            client.post(
                f"/api/v1/sessions/{session_id}/participants",
                headers=headers,
                json=_participant_payload(1, origin_name=" \t "),
            ).status_code
            == 422
        )

        # Whitespace-only PublicParticipantSubmitRequest.nickname / origin_name -> 422
        pub_bad_nick = _participant_payload(1, nickname="   ")
        pub_bad_nick.pop("is_active")
        pub_bad_nick.pop("source")
        assert (
            client.post(
                f"/api/v1/public/sessions/{share_code}/participants",
                headers={"Idempotency-Key": "ws-test-key-0001"},
                json=pub_bad_nick,
            ).status_code
            == 422
        )
        pub_bad_orig = _participant_payload(1, origin_name="   ")
        pub_bad_orig.pop("is_active")
        pub_bad_orig.pop("source")
        assert (
            client.post(
                f"/api/v1/public/sessions/{share_code}/participants",
                headers={"Idempotency-Key": "ws-test-key-0002"},
                json=pub_bad_orig,
            ).status_code
            == 422
        )

        # Whitespace-only CheckinUpsertRequest.nickname -> 422
        assert (
            client.put(
                f"/api/v1/public/sessions/{share_code}/checkin",
                headers={"Idempotency-Key": "ws-checkin-0001"},
                json={"nickname": "   ", "status": "ON_THE_WAY"},
            ).status_code
            == 422
        )

        # Whitespace-only ParseChatRequest.raw_text -> 422
        assert (
            client.post(
                f"/api/v1/sessions/{session_id}/parse-chat",
                headers=headers,
                json={"raw_text": "        "},
            ).status_code
            == 422
        )

        # Whitespace-only GeoSearchRequest.city / keyword -> 422
        assert client.post("/api/v1/geo/search", headers=headers, json={"city": "   ", "keyword": "西湖"}).status_code == 422
        assert client.post("/api/v1/geo/search", headers=headers, json={"city": "杭州市", "keyword": "   "}).status_code == 422

        # Oversized SwapPlanRequest.exclude_poi_ids (>100 items or >64 chars) -> 422
        assert (
            client.post(
                f"/api/v1/sessions/{session_id}/plans/plan_dummy_01/swap",
                headers=headers,
                json={"target": "DINING", "exclude_poi_ids": [f"P{i}" for i in range(101)]},
            ).status_code
            == 422
        )
        assert (
            client.post(
                f"/api/v1/sessions/{session_id}/plans/plan_dummy_01/swap",
                headers=headers,
                json={"target": "DINING", "exclude_poi_ids": ["P" * 65]},
            ).status_code
            == 422
        )


def test_expected_participants_crud_no_version_bump_and_locked_409(tmp_path: Path) -> None:
    app = create_app(_make_settings(tmp_path))
    with TestClient(app) as client:
        # Out-of-range create -> 422
        base_body = {
            "title": "预计人数测试",
            "city": "杭州市",
            "target_time": (datetime.now(timezone.utc) + timedelta(days=1)).isoformat(),
            "time_slot": "DINNER",
            "mode": "COMBO",
        }
        assert client.post("/api/v1/sessions", json={**base_body, "expected_participants": 1}).status_code == 422
        assert client.post("/api/v1/sessions", json={**base_body, "expected_participants": 9}).status_code == 422

        created = client.post("/api/v1/sessions", json={**base_body, "expected_participants": 4})
        assert created.status_code == 201, created.text
        session_id = created.json()["session"]["session_id"]
        share_code = created.json()["session"]["share_code"]
        token = created.json()["organizer_token"]
        headers = {"X-Organizer-Token": token}
        assert created.json()["session"]["expected_participants"] == 4
        assert created.json()["session"]["planning_version"] == 0

        # Add 3 participants -> planning_version = 1
        batch = client.post(
            f"/api/v1/sessions/{session_id}/participants/batch",
            headers=headers,
            json={
                "participants": [
                    {
                        "nickname": f"同伴{i}",
                        "origin_name": "西湖",
                        "origin_gcj02_lat": 30.25,
                        "origin_gcj02_lng": 120.16,
                        "travel_mode": "TRANSIT",
                        "budget_max": 100,
                    }
                    for i in range(3)
                ]
            },
        )
        assert batch.status_code == 201, batch.text
        pv_before = batch.json()["planning_version"]

        # Lowering expected_participants below participant_count (3 -> 2) is allowed & does NOT bump planning_version!
        patched = client.patch(
            f"/api/v1/sessions/{session_id}",
            headers=headers,
            json={"expected_participants": 2},
        )
        assert patched.status_code == 200, patched.text
        assert patched.json()["session"]["expected_participants"] == 2
        assert patched.json()["session"]["planning_version"] == pv_before

        # Public H5 endpoint exposes expected_participants and preserves max_participants == 8
        pub = client.get(f"/api/v1/public/sessions/{share_code}")
        assert pub.status_code == 200
        assert pub.json()["expected_participants"] == 2
        assert pub.json()["max_participants"] == 8

        # Invalid PATCH bounds -> 422
        assert client.patch(f"/api/v1/sessions/{session_id}", headers=headers, json={"expected_participants": 1}).status_code == 422
        assert client.patch(f"/api/v1/sessions/{session_id}", headers=headers, json={"expected_participants": 9}).status_code == 422

        # Clear via clear_expected_participants flag -> NULL (no version bump)
        cleared_flag = client.patch(
            f"/api/v1/sessions/{session_id}",
            headers=headers,
            json={"clear_expected_participants": True},
        )
        assert cleared_flag.status_code == 200, cleared_flag.text
        assert cleared_flag.json()["session"]["expected_participants"] is None
        assert cleared_flag.json()["session"]["planning_version"] == pv_before

        # Re-set then clear via explicit JSON null -> NULL (no version bump)
        assert client.patch(f"/api/v1/sessions/{session_id}", headers=headers, json={"expected_participants": 6}).json()["session"]["expected_participants"] == 6
        cleared_null = client.patch(
            f"/api/v1/sessions/{session_id}",
            headers=headers,
            json={"expected_participants": None},
        )
        assert cleared_null.status_code == 200, cleared_null.text
        assert cleared_null.json()["session"]["expected_participants"] is None
        assert cleared_null.json()["session"]["planning_version"] == pv_before

        # Public H5 reflects NULL cleanly
        pub_null = client.get(f"/api/v1/public/sessions/{share_code}")
        assert pub_null.status_code == 200
        assert pub_null.json()["expected_participants"] is None
        assert pub_null.json()["max_participants"] == 8

        # Force session to CONFIRMED -> modifying expected_participants or clearing returns 409 SESSION_LOCKED
        async def _lock_session() -> None:
            async with app.state.db.immediate_transaction() as conn:
                await conn.execute(
                    "UPDATE party_sessions SET status = 'CONFIRMED' WHERE session_id = ?;",
                    (session_id,),
                )

        client.portal.call(_lock_session)
        r_locked = client.patch(f"/api/v1/sessions/{session_id}", headers=headers, json={"expected_participants": 5})
        assert r_locked.status_code == 409
        assert r_locked.json()["error"]["code"] == "SESSION_LOCKED"
        r_locked_clear = client.patch(f"/api/v1/sessions/{session_id}", headers=headers, json={"clear_expected_participants": True})
        assert r_locked_clear.status_code == 409
        assert r_locked_clear.json()["error"]["code"] == "SESSION_LOCKED"
