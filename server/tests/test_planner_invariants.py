"""Offline Gate-3 invariant tests for fairness engine, planner orchestrator, 0-API swap, and after-party."""

from __future__ import annotations

import asyncio
import json
import sqlite3
import time
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any

import pytest

from app.config import Settings
from app.db.database import Database
from app.gateways import GatewayError
from app.schemas.foundation import DegradationCode, ErrorCode
from app.schemas.party import (
    AfterPartyRequest,
    GeneratePlansRequest,
    JobStatus,
    RelaxationActionType,
    SessionStatus,
    SwapPlanRequest,
    SwapTarget,
    TagSource,
)
from app.services.fairness import (
    AMAP_TYPES_LIGHT_SOCIAL_CLEAR,
    DEPRECATED_SCORE_BREAKDOWN,
    build_conflict_relaxations,
    collect_active_constraints,
    compute_score_breakdown_and_reasons,
    estimate_commute,
    filter_and_score_after_pois,
    filter_and_score_dining_pois,
    is_same_mall_complex,
    rule_tag_poi,
    score_and_rank_candidates,
    select_diverse_top_plans,
)
from app.services.lifecycle import generate_organizer_token, generate_share_code, hash_token
import app.services.planner as planner_module
from app.services.planner import PlanningService


# ---------------------------------------------------------------------------
# Minimal mock gateways (assert zero unexpected upstream calls!)
# ---------------------------------------------------------------------------


class _FakeAmap:
    def __init__(
        self,
        *,
        hubs: list[dict[str, Any]] | None = None,
        dining: list[dict[str, Any]] | None = None,
        entertainment: list[dict[str, Any]] | None = None,
        light_social: list[dict[str, Any]] | None = None,
    ) -> None:
        self.hubs = hubs or []
        self.dining = dining or []
        self.entertainment = entertainment or []
        self.light_social = light_social or []
        self.search_calls = 0
        self.search_types_history: list[str] = []
        self.distance_calls = 0
        self.distance_calls_by_type: dict[int, int] = {}
        self.transit_calls = 0
        self.transit_origins: list[tuple[float, float]] = []

    def reset_counts(self) -> None:
        self.search_calls = 0
        self.search_types_history.clear()
        self.distance_calls = 0
        self.distance_calls_by_type.clear()
        self.transit_calls = 0
        self.transit_origins.clear()

    async def search_around(
        self,
        city: str,
        gcj02_lat: float,
        gcj02_lng: float,
        types: str,
        radius: int = 2000,
        page_size: int = 20,
    ) -> list[dict[str, Any]]:
        self.search_calls += 1
        self.search_types_history.append(types)
        if types.startswith("0601"):
            return list(self.hubs)
        if types.startswith("0501"):
            return list(self.dining)
        if types.startswith("0803"):
            return list(self.entertainment)
        if types.startswith("0505"):
            return list(self.light_social)
        return []

    async def measure_distance(
        self,
        origins: list[tuple[float, float]],
        destination: tuple[float, float],
        distance_type: int = 1,
    ) -> list[dict[str, Any]]:
        self.distance_calls += 1
        self.distance_calls_by_type[distance_type] = self.distance_calls_by_type.get(distance_type, 0) + 1
        return [
            {"origin_id": idx + 1, "distance_meters": 3200, "duration_seconds": 900}
            for idx in range(len(origins))
        ]

    async def plan_transit(
        self,
        origin: tuple[float, float],
        destination: tuple[float, float],
        city: str,
    ) -> dict[str, Any] | None:
        self.transit_calls += 1
        self.transit_origins.append(origin)
        return {
            "duration_seconds": 1200,
            "distance_meters": 4000,
            "estimate_cost_yuan": 4.0,
        }


class _FakeQWeather:
    def __init__(self, *, rainy: bool = False) -> None:
        self.rainy = rainy
        self.calls = 0

    def reset_counts(self) -> None:
        self.calls = 0

    async def build_weather_snapshot(
        self,
        city: str,
        lat: float,
        lng: float,
    ) -> tuple[dict[str, Any] | None, dict[str, Any], list[str]]:
        self.calls += 1
        snap = {
            "city": city,
            "text": "中雨" if self.rainy else "晴",
            "icon_code": "306" if self.rainy else "100",
            "temp_c": 18.0,
            "precip_mm": 6.5 if self.rainy else 0.0,
            "wind_scale": "3",
            "is_rainy_or_extreme": self.rainy,
            "advice": "中雨，已优先锁定室内综合体" if self.rainy else "天气适宜",
            "fetched_at": datetime.now(timezone.utc).isoformat(),
        }
        return snap, {"cache_hit": False, "is_stale": False}, []


class _FakeDeepSeek:
    def __init__(
        self,
        *,
        configured: bool = False,
        payload: dict[str, Any] | None = None,
        handler: Any = None,
    ) -> None:
        self._configured = configured
        self.payload = payload
        self.handler = handler
        self.calls = 0
        self.max_tokens_seen: list[int] = []
        self.batch_sizes: list[int] = []
        self.sent_poi_ids: list[str] = []
        self._inflight = 0
        self.max_concurrency = 0

    def reset_counts(self) -> None:
        self.calls = 0
        self.max_tokens_seen.clear()
        self.batch_sizes.clear()
        self.sent_poi_ids.clear()
        self.max_concurrency = 0

    @property
    def is_configured(self) -> bool:
        return self._configured

    async def chat_json(
        self,
        system_prompt: str,
        user_prompt: str,
        timeout: float = 12.0,
        temperature: float = 0.1,
        max_tokens: int = 8192,
    ) -> dict[str, Any] | None:
        self.calls += 1
        self.max_tokens_seen.append(max_tokens)
        self._inflight += 1
        if self._inflight > self.max_concurrency:
            self.max_concurrency = self._inflight
        try:
            data = json.loads(user_prompt)
            pois = data.get("pois") or []
            self.batch_sizes.append(len(pois))
            self.sent_poi_ids.extend(str(p["poi_id"]) for p in pois)
            if self.handler is not None:
                return await self.handler(pois, timeout, self.calls)
            return self.payload
        finally:
            self._inflight -= 1


async def _seed_session(
    db: Database,
    *,
    mode: str = "COMBO",
    status: str = "COLLECTING",
    budget: int = 150,
    hard_avoid_tags: list[str] | None = None,
    weather_rainy: bool = False,
) -> dict[str, Any]:
    now = datetime.now(timezone.utc)
    target = now + timedelta(days=1)
    session_id = f"sess_test_{generate_share_code(8).lower()}"
    share_code = generate_share_code(10)
    token_hash = hash_token(generate_organizer_token())
    weather_json = json.dumps(
        {
            "city": "杭州市",
            "text": "中雨" if weather_rainy else "晴",
            "icon_code": "306" if weather_rainy else "100",
            "temp_c": 18.0,
            "precip_mm": 5.0 if weather_rainy else 0.0,
            "wind_scale": "3",
            "is_rainy_or_extreme": weather_rainy,
            "advice": "中雨" if weather_rainy else "晴朗",
            "fetched_at": now.isoformat(),
        },
        ensure_ascii=False,
    )
    async with db.immediate_transaction() as conn:
        await conn.execute(
            """
            INSERT INTO party_sessions (
                session_id, share_code, organizer_token_hash, title, city,
                target_time, time_slot, mode, status, planning_version,
                weather_snapshot_json, created_at, updated_at, expires_at
            ) VALUES (?, ?, ?, '测试小聚', '杭州市', ?, 'DINNER', ?, ?, 1, ?, ?, ?, ?);
            """,
            (
                session_id,
                share_code,
                token_hash,
                target.isoformat(),
                mode,
                status,
                weather_json,
                now.isoformat(),
                now.isoformat(),
                (now + timedelta(days=7)).isoformat(),
            ),
        )
        for idx, (nick, lat, lng) in enumerate(
            [
                ("小周", 30.256, 120.163),
                ("陈悦", 30.265, 120.165),
                ("阿晴", 30.252, 120.180),
            ],
            start=1,
        ):
            await conn.execute(
                """
                INSERT INTO participant_expectations (
                    id, session_id, nickname, origin_name, origin_gcj02_lat, origin_gcj02_lng,
                    travel_mode, budget_max, hard_avoid_tags_json, prefer_categories_json,
                    is_active, source, created_at, updated_at
                ) VALUES (?, ?, ?, '地铁站', ?, ?, 'TRANSIT', ?, ?, '[]', 1, 'MANUAL', ?, ?);
                """,
                (
                    f"p_{session_id}_{idx}",
                    session_id,
                    nick,
                    lat,
                    lng,
                    budget,
                    json.dumps(hard_avoid_tags or []),
                    now.isoformat(),
                    now.isoformat(),
                ),
            )
        async with conn.execute("SELECT * FROM party_sessions WHERE session_id = ?;", (session_id,)) as cur:
            return dict(await cur.fetchone())


def _sample_poi(
    poi_id: str,
    name: str,
    *,
    category_group: str = "DINING",
    typecode: str = "050100",
    lat: float = 30.2565,
    lng: float = 120.1637,
    avg_cost: int | None = 60,
    rating: float = 4.6,
    indoor_cpid: str | None = None,
    indoor_flag: str = "INDOOR",
    dietary_tags: list[str] | None = None,
    is_group_friendly: bool = True,
) -> dict[str, Any]:
    return {
        "poi_id": poi_id,
        "name": name,
        "address": "测试路1号",
        "district": "上城区",
        "business_area": "湖滨",
        "typecode": typecode,
        "category_group": category_group,
        "gcj02_lat": lat,
        "gcj02_lng": lng,
        "tel": None,
        "rating": rating,
        "avg_cost": avg_cost,
        "photo_urls": [],
        "opentime_raw": None,
        "keytag": name,
        "indoor_cpid": indoor_cpid,
        "floor_display": "L3" if indoor_cpid else None,
        "indoor_flag": indoor_flag,
        "dietary_tags": dietary_tags
        if dietary_tags is not None
        else [
            "COMPAT_NO_SPICY",
            "COMPAT_NO_SEAFOOD",
            "COMPAT_NO_BEEF_LAMB",
            "COMPAT_VEGETARIAN",
            "COMPAT_NO_ALCOHOL",
        ],
        "vibe_tags": [],
        "is_group_friendly": is_group_friendly,
    }


async def _wait_for_job(service: PlanningService, session_row: dict[str, Any], job_id: str) -> Any:
    for _ in range(50):
        resp = await service.get_job_response(session_row, job_id)
        if resp.status in (JobStatus.SUCCEEDED, JobStatus.CONFLICT, JobStatus.FAILED):
            return resp
        await asyncio.sleep(0.02)
    raise AssertionError(f"Job {job_id} did not finish in time")


# ---------------------------------------------------------------------------
# Pure invariant tests (fairness.py)
# ---------------------------------------------------------------------------


def test_invariant_1_blacklist_100_percent_excluded() -> None:
    constraints = collect_active_constraints([{"budget_max": 120}], "DINING_ONLY", False)
    pois = [
        _sample_poi("B1", "黑名单店", avg_cost=50, rating=5.0),
        _sample_poi("G1", "正常好店", avg_cost=60, rating=4.5),
    ]
    res = filter_and_score_dining_pois(
        pois,
        blacklist_ids={"B1"},
        whitelist_ids={"B1"},  # Even if also whitelisted, blacklist MUST win!
        constraints=constraints,
    )
    assert [p["poi_id"] for p in res] == ["G1"]


def test_invariant_2_hard_avoids_and_rain_outdoor_veto() -> None:
    constraints = collect_active_constraints(
        [{"budget_max": 150, "hard_avoid_tags": ["NO_SPICY", "HALAL"]}],
        "COMBO",
        weather_is_rainy=True,
    )
    dining = [
        _sample_poi("D_OUT", "露天花园餐厅", indoor_flag="OUTDOOR", dietary_tags=["COMPAT_NO_SPICY", "COMPAT_HALAL"]),
        _sample_poi("D_NO_HALAL", "普通川菜馆", indoor_flag="INDOOR", dietary_tags=["COMPAT_NO_SPICY"]),
        _sample_poi("D_OK", "清真家常菜", indoor_flag="INDOOR", dietary_tags=["COMPAT_NO_SPICY", "COMPAT_HALAL"], indoor_cpid="M1"),
    ]
    filtered = filter_and_score_dining_pois(dining, blacklist_ids=set(), whitelist_ids=set(), constraints=constraints)
    assert [p["poi_id"] for p in filtered] == ["D_OK"]

    after = [
        _sample_poi("A_PARK", "湖畔公园", category_group="LIGHT_SOCIAL", typecode="110101", indoor_flag="OUTDOOR", avg_cost=None),
        _sample_poi("A_FAR", "很远的室内桌游", category_group="ENTERTAINMENT", typecode="080306", lat=30.2700, lng=120.1800, indoor_flag="INDOOR", avg_cost=40),
        _sample_poi("A_MALL", "同商场KTV", category_group="ENTERTAINMENT", typecode="080302", indoor_flag="MALL_COMPLEX", indoor_cpid="M1", avg_cost=50),
    ]
    after_res = filter_and_score_after_pois(
        after,
        anchor_dining=filtered[0],
        blacklist_ids=set(),
        whitelist_ids=set(),
        constraints=constraints,
    )
    assert [item[0]["poi_id"] for item in after_res] == ["A_MALL"]
    assert after_res[0][1] is True  # same_mall_complex


def test_invariant_3_unknown_cost_tiering_and_zero_score_compat() -> None:
    constraints = collect_active_constraints([{"budget_max": 100}], "DINING_ONLY", False)
    commutes = [{"participant_id": "p1", "nickname": "小周", "origin_name": "A", "travel_mode": "TRANSIT", "duration_minutes": 18, "distance_meters": 3000}]
    priced = _sample_poi("P1", "明确价好店", avg_cost=70, rating=4.2)
    unknown = _sample_poi("P2", "缺价高星店", avg_cost=None, rating=5.0)
    over_budget = _sample_poi("P3", "超预算店", avg_cost=120, rating=5.0)

    # Tier 0 (known price within budget) strictly precedes Tier 1 (unknown cost) even with lower rating; over_budget vetoed
    filtered = filter_and_score_dining_pois([unknown, priced, over_budget], blacklist_ids=set(), whitelist_ids=set(), constraints=constraints)
    assert [p["poi_id"] for p in filtered] == ["P1", "P2"]

    score_ok, bd_ok, reasons_ok, total_ok, complete_ok, disp_ok, degs_ok = compute_score_breakdown_and_reasons(
        dining=priced, after=None, member_commutes=commutes, constraints=constraints, whitelist_ids=set(), same_mall=False, walk_seconds=None
    )
    score_unk, bd_unk, reasons_unk, total_unk, complete_unk, disp_unk, degs_unk = compute_score_breakdown_and_reasons(
        dining=unknown, after=None, member_commutes=commutes, constraints=constraints, whitelist_ids=set(), same_mall=False, walk_seconds=None
    )
    assert complete_ok is True and total_ok == 70 and "COST_UNKNOWN_INCLUDED" not in degs_ok
    assert complete_unk is False and total_unk is None and disp_unk == "人均待定"
    assert "COST_UNKNOWN_INCLUDED" in degs_unk
    # Deprecated quantitative score fields stay strictly zero (no hidden 35/25/20/15/5 calculation)
    assert score_ok == 0 and score_unk == 0
    assert bd_ok == DEPRECATED_SCORE_BREAKDOWN and bd_unk == DEPRECATED_SCORE_BREAKDOWN
    assert any("人均约 ¥70" in r for r in reasons_ok)
    assert any("人均待定" in r for r in reasons_unk)


def test_invariant_9_zero_weight_determinism_and_three_angle_selection() -> None:
    constraints = collect_active_constraints([{"budget_max": 120}], "DINING_ONLY", False)

    # 1. Input-order invariance under tied ratings and missing costs (strict poi_id total order)
    tied_pois = [
        _sample_poi("P_C", "缺价C", avg_cost=None, rating=4.6),
        _sample_poi("P_A", "缺价A", avg_cost=None, rating=4.6),
        _sample_poi("P_B", "有价B", avg_cost=80, rating=4.6),
        _sample_poi("P_D", "有价D", avg_cost=80, rating=4.6),
    ]
    forward = [p["poi_id"] for p in filter_and_score_dining_pois(tied_pois, blacklist_ids=set(), whitelist_ids=set(), constraints=constraints)]
    backward = [p["poi_id"] for p in filter_and_score_dining_pois(list(reversed(tied_pois)), blacklist_ids=set(), whitelist_ids=set(), constraints=constraints)]
    assert forward == backward == ["P_B", "P_D", "P_A", "P_C"]

    # 2. Three-angle selection across 3 fair hubs surfaces fairest, cheapest, and top-rated without duplicate dining POIs
    hubs = [
        {"hub_id": "H1", "hub_name": "湖滨", "fairness_cost": 18.5, "max_commute_minutes": 24, "member_commutes": [{"duration_minutes": 20}, {"duration_minutes": 24}]},
        {"hub_id": "H2", "hub_name": "武林", "fairness_cost": 23.0, "max_commute_minutes": 28, "member_commutes": [{"duration_minutes": 22}, {"duration_minutes": 28}]},
        {"hub_id": "H3", "hub_name": "城西", "fairness_cost": 27.0, "max_commute_minutes": 32, "member_commutes": [{"duration_minutes": 25}, {"duration_minutes": 32}]},
    ]
    hub_dining = {
        "H1": [
            _sample_poi("D_FAIR", "湖滨均衡店", avg_cost=95, rating=4.6),
            _sample_poi("D_FAIR_2", "湖滨备选店", avg_cost=98, rating=4.5),
        ],
        "H2": [
            _sample_poi("D_H2_HI", "武林高星店", avg_cost=110, rating=4.7),
            _sample_poi("D_CHEAP", "武林实惠店", avg_cost=52, rating=4.2),
        ],
        "H3": [
            _sample_poi("D_TOP", "城西口碑王", avg_cost=115, rating=4.9),
            _sample_poi("D_UNK", "城西缺价店", avg_cost=None, rating=4.8),
        ],
    }

    candidate_plans = []
    for hub in hubs:
        ranked, pool = score_and_rank_candidates(
            dining_pois=hub_dining[hub["hub_id"]],
            after_pois=[],
            member_commutes=hub["member_commutes"],
            constraints=constraints,
            whitelist_ids=set(),
            blacklist_ids=set(),
        )
        for entry in ranked:
            assert entry["match_score"] == 0
            assert entry["score_breakdown"] == DEPRECATED_SCORE_BREAKDOWN
            candidate_plans.append({"hub": hub, "entry": entry, "pool": pool})

    selected = select_diverse_top_plans(candidate_plans, limit=3)
    selected_ids = [item["entry"]["dining"]["poi_id"] for item in selected]
    assert selected_ids == ["D_FAIR", "D_CHEAP", "D_TOP"]
    assert len(set(selected_ids)) == 3


def test_invariant_4_same_mall_complex_strictness() -> None:
    assert is_same_mall_complex({"indoor_cpid": None}, {"indoor_cpid": None}) is False
    assert is_same_mall_complex({"indoor_cpid": ""}, {"indoor_cpid": ""}) is False
    assert is_same_mall_complex({"indoor_cpid": "MALL_A"}, {"indoor_cpid": None}) is False
    assert is_same_mall_complex({"indoor_cpid": "MALL_A"}, {"indoor_cpid": "MALL_B"}) is False
    assert is_same_mall_complex({"indoor_cpid": "MALL_A"}, {"indoor_cpid": "MALL_A"}) is True
    assert is_same_mall_complex({"indoor_cpid": "MALL_A"}, None) is False


def test_invariant_8_conflict_relaxations_and_commute_estimates() -> None:
    conflict = build_conflict_relaxations(
        active_participants=[{"hard_avoid_tags": ["NO_SPICY"], "budget_max": 40}],
        session_mode="COMBO",
        weather_is_rainy=True,
        budget_cap=40,
    )
    assert 1 <= len(conflict["relaxation_options"]) <= 3
    valid_actions = {a.value for a in RelaxationActionType}
    for opt in conflict["relaxation_options"]:
        assert opt["action_type"] in valid_actions
        assert isinstance(opt["patch_payload"], dict)

    taxi = estimate_commute(30.25, 120.16, 30.28, 120.20, "TAXI", drive_sec=900, drive_dist_m=6000)
    assert taxi["duration_minutes"] == 15
    assert taxi["estimate_cost_yuan"] == pytest.approx(20.8, abs=0.1)

    fallback = estimate_commute(30.25, 120.16, 30.28, 120.20, "TRANSIT", drive_sec=1000, drive_dist_m=6000, transit_info=None)
    assert fallback["duration_seconds"] == 1400
    assert "AMAP_TRANSIT_FALLBACK_DRIVE" in fallback["degradations"]

    # rule_tag_poi sets RULE_FALLBACK and ai_expires_at=None
    tagged_park = rule_tag_poi({"name": "西湖公园", "typecode": "110101", "category_group": "LIGHT_SOCIAL"})
    assert tagged_park["indoor_flag"] == "OUTDOOR"
    assert tagged_park["tag_source"] == "RULE_FALLBACK"
    assert tagged_park["ai_expires_at"] is None


# ---------------------------------------------------------------------------
# End-to-end PlanningService tests (offline SQLite + mocked gateways)
# ---------------------------------------------------------------------------


@pytest.mark.asyncio
async def test_planner_rule_fallback_zero_api_swap_and_after_party(tmp_path: Path) -> None:
    db = Database(tmp_path / "test.db")
    await db.init_db()
    try:
        settings = Settings(db_path=str(tmp_path / "test.db"), llm_api_key="")
        amap = _FakeAmap(
            hubs=[
                {"poi_id": "HUB_1", "name": "湖滨银泰in77", "address": "延安路", "district": "上城区", "typecode": "060101", "gcj02_lat": 30.2564, "gcj02_lng": 120.1636},
            ],
            dining=[
                _sample_poi("D1", "杭帮小馆1", avg_cost=60, rating=4.8, indoor_cpid="MALL_1", indoor_flag="MALL_COMPLEX"),
                _sample_poi("D2", "杭帮小馆2", avg_cost=55, rating=4.6, indoor_cpid="MALL_1", indoor_flag="MALL_COMPLEX"),
                _sample_poi("D_BLK", "黑名单烤肉", avg_cost=50, rating=4.9, indoor_cpid="MALL_1", indoor_flag="MALL_COMPLEX"),
            ],
            entertainment=[
                _sample_poi("E1", "星光KTV", category_group="ENTERTAINMENT", typecode="080302", avg_cost=40, rating=4.7, indoor_cpid="MALL_1", indoor_flag="MALL_COMPLEX"),
                _sample_poi("E2", "乐享桌游", category_group="ENTERTAINMENT", typecode="080306", avg_cost=35, rating=4.5, indoor_cpid="MALL_1", indoor_flag="MALL_COMPLEX"),
            ],
            light_social=[
                _sample_poi("S_OUT", "室外公园", category_group="LIGHT_SOCIAL", typecode="110101", lat=30.2568, lng=120.1640, avg_cost=None, rating=4.9, indoor_flag="OUTDOOR"),
                _sample_poi("S_IN", "室内咖啡", category_group="LIGHT_SOCIAL", typecode="050500", lat=30.2570, lng=120.1640, avg_cost=30, rating=4.4, indoor_flag="INDOOR"),
            ],
        )
        qweather = _FakeQWeather(rainy=True)
        deepseek = _FakeDeepSeek(configured=False)  # Missing LLM_API_KEY
        service = PlanningService(settings, db, amap, qweather, deepseek)  # type: ignore[arg-type]

        session_row = await _seed_session(db, mode="COMBO", budget=120)
        job_resp = await service.start_generation_job(
            session_row,
            GeneratePlansRequest(blacklist_poi_ids=["D_BLK"]),
        )
        done = await _wait_for_job(service, session_row, job_resp.job_id)
        await service.shutdown()

        assert done.status == JobStatus.SUCCEEDED
        assert DegradationCode.LLM_UNAVAILABLE_FALLBACK_RULES in done.degradations
        assert done.result is not None
        assert len(done.result.plans) >= 1

        # Verify D_BLK excluded & OUTDOOR park excluded under rain
        plan = done.result.plans[0]
        assert plan.dining_poi.poi_id == "D1"
        assert plan.dining_poi.tag_source == TagSource.RULE_FALLBACK
        assert plan.after_poi is not None
        assert plan.after_poi.poi_id == "E1"
        assert plan.same_mall_complex is True

        # Verify RULE_FALLBACK strictly stores ai_expires_at IS NULL
        async with db.connection() as conn:
            async with conn.execute(
                "SELECT tag_source, ai_expires_at FROM cached_poi_profiles WHERE poi_id = 'D1';"
            ) as cur:
                row = await cur.fetchone()
        assert row["tag_source"] == "RULE_FALLBACK"
        assert row["ai_expires_at"] is None

        # Refresh fresh session row after job set status=GENERATED
        async with db.connection() as conn:
            async with conn.execute("SELECT * FROM party_sessions WHERE session_id = ?;", (session_row["session_id"],)) as cur:
                gen_session = dict(await cur.fetchone())
        assert gen_session["status"] == SessionStatus.GENERATED.value

        # 0-API swap test
        amap.reset_counts()
        qweather.reset_counts()
        deepseek.reset_counts()

        swapped = await service.swap_plan_poi(gen_session, plan.plan_id, SwapPlanRequest(target=SwapTarget.DINING))
        assert swapped.plan.dining_poi.poi_id == "D2"
        assert swapped.remaining_candidates_count == 0
        assert amap.search_calls == 0 and amap.distance_calls == 0 and amap.transit_calls == 0
        assert qweather.calls == 0 and deepseek.calls == 0

        # Exhausted swap pool raises 409 NO_MORE_SWAP_CANDIDATES
        with pytest.raises(GatewayError) as exc_info:
            await service.swap_plan_poi(
                gen_session,
                plan.plan_id,
                SwapPlanRequest(target=SwapTarget.DINING, exclude_poi_ids=["D1"]),
            )
        assert exc_info.value.code == ErrorCode.NO_MORE_SWAP_CANDIDATES.value
        assert exc_info.value.http_status == 409

        # Confirm session directly for 0-search after-party test
        async with db.immediate_transaction() as conn:
            await conn.execute(
                "UPDATE party_sessions SET status='CONFIRMED', selected_plan_id=? WHERE session_id=?;",
                (plan.plan_id, session_row["session_id"]),
            )
            async with conn.execute("SELECT * FROM party_sessions WHERE session_id = ?;", (session_row["session_id"],)) as cur:
                conf_session = dict(await cur.fetchone())

        amap.reset_counts()
        after_resp = await service.get_after_party_suggestions(
            conf_session,
            AfterPartyRequest(blacklist_poi_ids=["E2"]),
        )
        assert after_resp.cache_only is True
        assert amap.search_calls == 0  # Strictly 0 Amap search calls!
        returned_ids = [c.poi.poi_id for c in after_resp.candidates]
        assert "S_IN" in returned_ids
        assert "E2" not in returned_ids  # Blacklisted!
        assert "S_OUT" not in returned_ids  # Outdoor vetoed in rain!
        assert "E1" not in returned_ids  # Already selected after_poi!
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_preserve_valid_llm_tags_on_raw_poi_refresh(tmp_path: Path) -> None:
    db = Database(tmp_path / "llm_cache.db")
    await db.init_db()
    try:
        settings = Settings(db_path=str(tmp_path / "llm_cache.db"), llm_api_key="")
        future_exp = (datetime.now(timezone.utc) + timedelta(days=20)).isoformat()
        now_iso = datetime.now(timezone.utc).isoformat()
        async with db.immediate_transaction() as conn:
            await conn.execute(
                """
                INSERT INTO cached_poi_profiles (
                    poi_id, name, city, typecode, category_group,
                    gcj02_lat, gcj02_lng, address, raw_updated_at, raw_expires_at,
                    is_group_friendly, dietary_tags_json, vibe_tags_json, indoor_flag,
                    tag_source, ai_tagged_at, ai_expires_at
                ) VALUES (
                    'D_LLM', '老店', '杭州市', '050100', 'DINING',
                    30.256, 120.163, '旧地址', ?, ?,
                    1, '["COMPAT_HALAL","COMPAT_NO_SPICY"]', '["GROUP_FAVORITE"]', 'INDOOR',
                    'LLM', ?, ?
                );
                """,
                (now_iso, now_iso, now_iso, future_exp),
            )
        service = PlanningService(settings, db, _FakeAmap(), _FakeQWeather(), _FakeDeepSeek(configured=False))  # type: ignore[arg-type]
        await service._upsert_raw_pois(
            "杭州市",
            [{"poi_id": "D_LLM", "name": "老店(新招牌)", "typecode": "050100", "gcj02_lat": 30.256, "gcj02_lng": 120.163, "address": "新地址"}],
            "DINING",
        )
        poi_map = await service._load_poi_map({"D_LLM"})
        degs = await service._ensure_poi_tags(poi_map)
        assert degs == []  # LLM tag preserved, fallback not invoked!
        poi_after = (await service._load_poi_map({"D_LLM"}))["D_LLM"]
        assert poi_after["name"] == "老店(新招牌)"
        assert poi_after["tag_source"] == "LLM"
        assert poi_after["dietary_tags"] == ["COMPAT_HALAL", "COMPAT_NO_SPICY"]
        assert poi_after["ai_expires_at"] == future_exp
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_insufficient_participants_and_dining_only_swap_after_422(tmp_path: Path) -> None:
    db = Database(tmp_path / "guards.db")
    await db.init_db()
    try:
        settings = Settings(db_path=str(tmp_path / "guards.db"), llm_api_key="")
        amap = _FakeAmap(
            dining=[_sample_poi("D1", "小馆1", avg_cost=60)],
        )
        service = PlanningService(settings, db, amap, _FakeQWeather(rainy=False), _FakeDeepSeek(configured=False))  # type: ignore[arg-type]

        # Only 2 active participants -> 422 INSUFFICIENT_PARTICIPANTS
        session_row = await _seed_session(db, mode="DINING_ONLY", budget=100)
        async with db.immediate_transaction() as conn:
            await conn.execute(
                "UPDATE participant_expectations SET is_active = 0 WHERE id = ?;",
                (f"p_{session_row['session_id']}_3",),
            )
        with pytest.raises(GatewayError) as exc1:
            await service.start_generation_job(session_row, GeneratePlansRequest())
        assert exc1.value.http_status == 422
        assert exc1.value.code == ErrorCode.INSUFFICIENT_PARTICIPANTS.value

        # Re-enable 3rd participant, generate DINING_ONLY plan, verify swapping AFTER -> 422
        async with db.immediate_transaction() as conn:
            await conn.execute(
                "UPDATE participant_expectations SET is_active = 1 WHERE id = ?;",
                (f"p_{session_row['session_id']}_3",),
            )
        job_resp = await service.start_generation_job(session_row, GeneratePlansRequest())
        done = await _wait_for_job(service, session_row, job_resp.job_id)
        await service.shutdown()
        assert done.status == JobStatus.SUCCEEDED
        plan_id = done.result.plans[0].plan_id

        with pytest.raises(GatewayError) as exc2:
            await service.swap_plan_poi(session_row, plan_id, SwapPlanRequest(target=SwapTarget.AFTER))
        assert exc2.value.http_status == 422
        assert exc2.value.code == ErrorCode.VALIDATION_ERROR.value
    finally:
        await db.close()


# ---------------------------------------------------------------------------
# Slice 1 resilience & speedup invariants (plan-timeout-and-progress-ux)
# ---------------------------------------------------------------------------


@pytest.mark.asyncio
async def test_stage3_after_party_bypass_prefilter_and_concurrency(tmp_path: Path) -> None:
    db = Database(tmp_path / "stage3_concurrency.db")
    await db.init_db()
    try:
        settings = Settings(db_path=str(tmp_path / "stage3_concurrency.db"), llm_api_key="k")
        dining_ok = [_sample_poi(f"D_{i:02d}", f"家常小馆{i}", avg_cost=80, rating=4.6) for i in range(25)]
        dining_skip = [
            _sample_poi("D_BLK", "黑名单餐厅", avg_cost=60),
            _sample_poi("D_EXPENSIVE", "豪华餐厅", avg_cost=260),
            _sample_poi("D_FAST_CODE", "速食套餐", typecode="050300", avg_cost=30),
            _sample_poi("D_FAST_NAME", "肯德基湖滨店", typecode="050100", avg_cost=40),
        ]
        ent = [_sample_poi(f"E_{i}", f"桌游店{i}", category_group="ENTERTAINMENT", typecode="080306", avg_cost=40) for i in range(3)]
        social = [_sample_poi(f"S_{i}", f"咖啡馆{i}", category_group="LIGHT_SOCIAL", typecode="050500", avg_cost=30) for i in range(3)]

        async def _handler(pois: list[dict[str, Any]], timeout: float, call_no: int) -> dict[str, Any]:
            await asyncio.sleep(0.05)
            return {
                "tags": [
                    {
                        "poi_id": p["poi_id"],
                        "is_group_friendly": True,
                        "dietary_tags": ["COMPAT_NO_SPICY"],
                        "vibe_tags": ["GROUP_FAVORITE"],
                        "indoor_flag": "INDOOR",
                    }
                    for p in pois
                ]
            }

        amap = _FakeAmap(
            hubs=[{"poi_id": "H1", "name": "湖滨", "gcj02_lat": 30.2564, "gcj02_lng": 120.1636}],
            dining=[*dining_ok, *dining_skip],
            entertainment=ent,
            light_social=social,
        )
        deepseek = _FakeDeepSeek(configured=True, handler=_handler)
        service = PlanningService(settings, db, amap, _FakeQWeather(rainy=False), deepseek)  # type: ignore[arg-type]

        # Seed a valid 30d LLM tag on E_0 to verify bypass never overwrites valid LLM tags
        now_iso = datetime.now(timezone.utc).isoformat()
        future_exp = (datetime.now(timezone.utc) + timedelta(days=20)).isoformat()
        async with db.immediate_transaction() as conn:
            await conn.execute(
                """
                INSERT INTO cached_poi_profiles (
                    poi_id, name, city, typecode, category_group,
                    gcj02_lat, gcj02_lng, address, raw_updated_at, raw_expires_at,
                    is_group_friendly, dietary_tags_json, vibe_tags_json, indoor_flag,
                    tag_source, ai_tagged_at, ai_expires_at
                ) VALUES (
                    'E_0', '桌游店0', '杭州市', '080306', 'ENTERTAINMENT',
                    30.2565, 120.1637, '测试路1号', ?, ?,
                    1, '["COMPAT_NO_SPICY"]', '["PRIVATE_BOOTH"]', 'INDOOR',
                    'LLM', ?, ?
                );
                """,
                (now_iso, now_iso, now_iso, future_exp),
            )

        session_row = await _seed_session(db, mode="COMBO", budget=150)
        job_resp = await service.start_generation_job(
            session_row,
            GeneratePlansRequest(blacklist_poi_ids=["D_BLK"]),
        )
        done = await _wait_for_job(service, session_row, job_resp.job_id)
        await service.shutdown()

        assert done.status == JobStatus.SUCCEEDED
        assert DegradationCode.LLM_UNAVAILABLE_FALLBACK_RULES not in done.degradations
        # 25 eligible DINING POIs -> 3 batches of 10, 10, 5, all with max_tokens=4096
        assert deepseek.calls == 3
        assert sorted(deepseek.batch_sizes) == [5, 10, 10]
        assert deepseek.max_tokens_seen == [4096, 4096, 4096]
        assert deepseek.max_concurrency >= 2
        sent_set = set(deepseek.sent_poi_ids)
        assert sent_set == {f"D_{i:02d}" for i in range(25)}
        for excluded in ("D_BLK", "D_EXPENSIVE", "D_FAST_CODE", "D_FAST_NAME", "E_0", "E_1", "S_0"):
            assert excluded not in sent_set

        # Verify E_0 kept valid 30d LLM tag while E_1 / S_0 got RULE_FALLBACK (ai_expires_at=NULL)
        async with db.connection() as conn:
            async with conn.execute(
                "SELECT poi_id, tag_source, ai_expires_at FROM cached_poi_profiles WHERE poi_id IN ('D_00', 'E_0', 'E_1', 'S_0');"
            ) as cur:
                rows = {r["poi_id"]: dict(r) for r in await cur.fetchall()}
        assert rows["D_00"]["tag_source"] == "LLM" and rows["D_00"]["ai_expires_at"] is not None
        assert rows["E_0"]["tag_source"] == "LLM" and rows["E_0"]["ai_expires_at"] == future_exp
        assert rows["E_1"]["tag_source"] == "RULE_FALLBACK" and rows["E_1"]["ai_expires_at"] is None
        assert rows["S_0"]["tag_source"] == "RULE_FALLBACK" and rows["S_0"]["ai_expires_at"] is None
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_stage3_slow_llm_budget_expiry_and_batch_fail_fast(
    tmp_path: Path,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    monkeypatch.setattr(planner_module, "_AI_TAG_STAGE_BUDGET_SECONDS", 0.35)
    db = Database(tmp_path / "stage3_timeout.db")
    await db.init_db()
    try:
        settings = Settings(db_path=str(tmp_path / "stage3_timeout.db"), llm_api_key="k")
        dining = [_sample_poi(f"D_{i:02d}", f"餐馆{i}", avg_cost=70, rating=4.5) for i in range(15)]

        async def _slow_handler(pois: list[dict[str, Any]], timeout: float, call_no: int) -> dict[str, Any] | None:
            await asyncio.sleep(5.0)
            return None

        amap = _FakeAmap(
            hubs=[{"poi_id": "H1", "name": "湖滨", "gcj02_lat": 30.2564, "gcj02_lng": 120.1636}],
            dining=dining,
        )
        deepseek = _FakeDeepSeek(configured=True, handler=_slow_handler)
        service = PlanningService(settings, db, amap, _FakeQWeather(rainy=False), deepseek)  # type: ignore[arg-type]

        session_row = await _seed_session(db, mode="DINING_ONLY", budget=120)
        t0 = time.monotonic()
        job_resp = await service.start_generation_job(session_row, GeneratePlansRequest())
        done = await _wait_for_job(service, session_row, job_resp.job_id)
        elapsed = time.monotonic() - t0
        await service.shutdown()

        assert elapsed < 2.0
        assert done.status == JobStatus.SUCCEEDED
        assert DegradationCode.LLM_UNAVAILABLE_FALLBACK_RULES in done.degradations
        async with db.connection() as conn:
            async with conn.execute(
                "SELECT COUNT(*) AS cnt FROM cached_poi_profiles WHERE tag_source='RULE_FALLBACK' AND ai_expires_at IS NULL;"
            ) as cur:
                row = await cur.fetchone()
        assert int(row["cnt"]) == 15

        # Case B: fast batch failure cancels pending slow batch immediately
        async def _fail_fast_handler(pois: list[dict[str, Any]], timeout: float, call_no: int) -> dict[str, Any] | None:
            if call_no == 1:
                await asyncio.sleep(0.03)
                return None
            await asyncio.sleep(5.0)
            return None

        monkeypatch.setattr(planner_module, "_AI_TAG_STAGE_BUDGET_SECONDS", 10.0)
        deepseek_fail = _FakeDeepSeek(configured=True, handler=_fail_fast_handler)
        service2 = PlanningService(settings, db, amap, _FakeQWeather(rainy=False), deepseek_fail)  # type: ignore[arg-type]
        t1 = time.monotonic()
        job_resp2 = await service2.start_generation_job(
            session_row, GeneratePlansRequest(force_recalculate=True)
        )
        done2 = await _wait_for_job(service2, session_row, job_resp2.job_id)
        elapsed2 = time.monotonic() - t1
        await service2.shutdown()

        assert elapsed2 < 2.0
        assert done2.status == JobStatus.SUCCEEDED
        assert DegradationCode.LLM_UNAVAILABLE_FALLBACK_RULES in done2.degradations
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_stage1_transit_dedupe_and_hub_spatial_dedupe(tmp_path: Path) -> None:
    db = Database(tmp_path / "stage1.db")
    await db.init_db()
    try:
        settings = Settings(db_path=str(tmp_path / "stage1.db"), llm_api_key="")
        amap = _FakeAmap(
            hubs=[
                {"poi_id": "H1", "name": "湖滨A", "gcj02_lat": 30.2564, "gcj02_lng": 120.1636},
                # ~120m from H1 — MUST be deduped out
                {"poi_id": "H1_DUP", "name": "湖滨B", "gcj02_lat": 30.2572, "gcj02_lng": 120.1642},
                # ~2.1km away — kept
                {"poi_id": "H2", "name": "武林", "gcj02_lat": 30.2750, "gcj02_lng": 120.1636},
            ],
            dining=[_sample_poi("D1", "小馆1", avg_cost=60)],
        )
        service = PlanningService(settings, db, amap, _FakeQWeather(rainy=False), _FakeDeepSeek(configured=False))  # type: ignore[arg-type]
        session_row = await _seed_session(db, mode="DINING_ONLY", budget=120)
        # Put participant 2 at the exact same location as participant 1
        async with db.immediate_transaction() as conn:
            await conn.execute(
                "UPDATE participant_expectations SET origin_gcj02_lat = 30.256, origin_gcj02_lng = 120.163 WHERE id = ?;",
                (f"p_{session_row['session_id']}_2",),
            )

        job_resp = await service.start_generation_job(session_row, GeneratePlansRequest())
        done = await _wait_for_job(service, session_row, job_resp.job_id)
        await service.shutdown()

        assert done.status == JobStatus.SUCCEEDED
        # TRANSIT members NEVER call driving measure_distance(distance_type=1)
        assert amap.distance_calls_by_type.get(1, 0) == 0
        # 2 deduped hubs × 2 unique TRANSIT orig_gh6 (3 members, 2 co-located) = 4 transit calls
        assert amap.transit_calls == 4
        assert [h.hub_id for h in done.result.candidate_hubs] == ["H1", "H2"]
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_stage2_light_social_unified_cache_rainy_then_clear(tmp_path: Path) -> None:
    db = Database(tmp_path / "stage2_cache.db")
    await db.init_db()
    try:
        settings = Settings(db_path=str(tmp_path / "stage2_cache.db"), llm_api_key="")
        amap = _FakeAmap(
            hubs=[{"poi_id": "H1", "name": "湖滨", "gcj02_lat": 30.2564, "gcj02_lng": 120.1636}],
            dining=[_sample_poi("D1", "小馆", avg_cost=50, indoor_cpid="M1", indoor_flag="MALL_COMPLEX")],
            entertainment=[
                _sample_poi("E_LOW", "室内桌游", category_group="ENTERTAINMENT", typecode="080306", lat=30.2566, lng=120.1638, avg_cost=40, rating=3.8, indoor_flag="INDOOR"),
            ],
            light_social=[
                _sample_poi("S_PARK", "湖畔公园", category_group="LIGHT_SOCIAL", typecode="110101", lat=30.2566, lng=120.1638, avg_cost=20, rating=4.9, indoor_flag="OUTDOOR"),
                _sample_poi("S_CAFE", "室内精品咖啡", category_group="LIGHT_SOCIAL", typecode="050500", lat=30.2566, lng=120.1638, avg_cost=30, rating=4.3, indoor_flag="INDOOR"),
            ],
        )
        # 1. Rainy session fetches LIGHT_SOCIAL using unified CLEAR types, Stage 4 still vetoes OUTDOOR park
        rainy_service = PlanningService(settings, db, amap, _FakeQWeather(rainy=True), _FakeDeepSeek(configured=False))  # type: ignore[arg-type]
        s_rain = await _seed_session(db, mode="COMBO", budget=120, weather_rainy=True)
        j1 = await rainy_service.start_generation_job(s_rain, GeneratePlansRequest())
        done1 = await _wait_for_job(rainy_service, s_rain, j1.job_id)
        await rainy_service.shutdown()

        assert done1.status == JobStatus.SUCCEEDED
        assert AMAP_TYPES_LIGHT_SOCIAL_CLEAR in amap.search_types_history
        assert done1.result.plans[0].after_poi is not None
        assert done1.result.plans[0].after_poi.poi_id == "S_CAFE"

        # 2. Clear session at same location hits cache (0 extra search_around calls) and picks higher-rated park
        amap.reset_counts()
        clear_service = PlanningService(settings, db, amap, _FakeQWeather(rainy=False), _FakeDeepSeek(configured=False))  # type: ignore[arg-type]
        s_clear = await _seed_session(db, mode="COMBO", budget=120, weather_rainy=False)
        j2 = await clear_service.start_generation_job(s_clear, GeneratePlansRequest())
        done2 = await _wait_for_job(clear_service, s_clear, j2.job_id)
        await clear_service.shutdown()

        assert done2.status == JobStatus.SUCCEEDED
        assert amap.search_calls == 0
        assert done2.result.plans[0].after_poi is not None
        assert done2.result.plans[0].after_poi.poi_id == "S_PARK"
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_atomic_job_dedupe_partial_index_and_shielded_rollback(tmp_path: Path) -> None:
    db = Database(tmp_path / "atomic.db")
    await db.init_db()
    try:
        settings = Settings(db_path=str(tmp_path / "atomic.db"), llm_api_key="")
        amap = _FakeAmap(
            hubs=[{"poi_id": "H1", "name": "湖滨", "gcj02_lat": 30.2564, "gcj02_lng": 120.1636}],
            dining=[_sample_poi("D1", "小馆", avg_cost=50)],
        )
        service = PlanningService(settings, db, amap, _FakeQWeather(rainy=False), _FakeDeepSeek(configured=False))  # type: ignore[arg-type]
        session_row = await _seed_session(db, mode="DINING_ONLY", budget=120)

        results = await asyncio.gather(
            service.start_generation_job(session_row, GeneratePlansRequest()),
            service.start_generation_job(session_row, GeneratePlansRequest()),
            service.start_generation_job(session_row, GeneratePlansRequest()),
        )
        job_ids = {r.job_id for r in results}
        assert len(job_ids) == 1
        only_job_id = next(iter(job_ids))
        await _wait_for_job(service, session_row, only_job_id)
        await service.shutdown()

        async with db.connection() as conn:
            async with conn.execute(
                "SELECT COUNT(*) AS cnt FROM generation_jobs WHERE session_id = ?;",
                (session_row["session_id"],),
            ) as cur:
                assert int((await cur.fetchone())["cnt"]) == 1

        # Partial unique index directly rejects a second QUEUED/RUNNING row
        now_iso = datetime.now(timezone.utc).isoformat()
        async with db.immediate_transaction() as conn:
            await conn.execute(
                """
                INSERT INTO generation_jobs (
                    job_id, session_id, planning_version_snapshot, request_fingerprint,
                    effective_constraints_json, status, stage, progress_percent,
                    degradations_json, created_at, updated_at
                ) VALUES ('job_a', ?, 1, 'fp', '{}', 'QUEUED', 'INIT', 0, '[]', ?, ?);
                """,
                (session_row["session_id"], now_iso, now_iso),
            )
        with pytest.raises(sqlite3.IntegrityError):
            async with db.immediate_transaction() as conn:
                await conn.execute(
                    """
                    INSERT INTO generation_jobs (
                        job_id, session_id, planning_version_snapshot, request_fingerprint,
                        effective_constraints_json, status, stage, progress_percent,
                        degradations_json, created_at, updated_at
                    ) VALUES ('job_b', ?, 1, 'fp', '{}', 'RUNNING', 'INIT', 0, '[]', ?, ?);
                    """,
                    (session_row["session_id"], now_iso, now_iso),
                )

        # Verify shielded rollback on cancellation leaves DB cleanly usable
        entered = asyncio.Event()

        async def _cancelled_tx() -> None:
            async with db.immediate_transaction() as conn:
                await conn.execute(
                    "UPDATE party_sessions SET title = 'should_rollback' WHERE session_id = ?;",
                    (session_row["session_id"],),
                )
                entered.set()
                await asyncio.sleep(5.0)

        t = asyncio.create_task(_cancelled_tx())
        await entered.wait()
        t.cancel()
        with pytest.raises(asyncio.CancelledError):
            await t

        async with db.immediate_transaction() as conn:
            async with conn.execute(
                "SELECT title FROM party_sessions WHERE session_id = ?;",
                (session_row["session_id"],),
            ) as cur:
                assert (await cur.fetchone())["title"] == "测试小聚"
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_load_plan_by_id_preserves_real_budget_cap(tmp_path: Path) -> None:
    db = Database(tmp_path / "confirm_budget.db")
    await db.init_db()
    try:
        settings = Settings(db_path=str(tmp_path / "confirm_budget.db"), llm_api_key="")
        amap = _FakeAmap(
            hubs=[{"poi_id": "H1", "name": "湖滨", "gcj02_lat": 30.2564, "gcj02_lng": 120.1636}],
            dining=[_sample_poi("D1", "精致杭帮", avg_cost=180, rating=4.8)],
        )
        service = PlanningService(settings, db, amap, _FakeQWeather(rainy=False), _FakeDeepSeek(configured=False))  # type: ignore[arg-type]
        session_row = await _seed_session(db, mode="DINING_ONLY", budget=260)
        job_resp = await service.start_generation_job(session_row, GeneratePlansRequest())
        done = await _wait_for_job(service, session_row, job_resp.job_id)
        await service.shutdown()

        assert done.status == JobStatus.SUCCEEDED
        plan_id = done.result.plans[0].plan_id
        loaded_plan, _ = await service.load_plan_by_id(session_row, plan_id)
        assert "¥260" in loaded_plan.total_cost_display
        assert "¥120" not in loaded_plan.total_cost_display
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_after_party_geo_bbox_same_mall_and_no_alcohol_filtering(tmp_path: Path) -> None:
    db = Database(tmp_path / "after_party_bbox.db")
    await db.init_db()
    try:
        settings = Settings(db_path=str(tmp_path / "after_party_bbox.db"), llm_api_key="")
        amap = _FakeAmap()
        service = PlanningService(settings, db, amap, _FakeQWeather(rainy=False), _FakeDeepSeek(configured=False))  # type: ignore[arg-type]

        # Seed session with an active member carrying NO_ALCOHOL
        session_row = await _seed_session(db, mode="COMBO", status="CONFIRMED", budget=150, hard_avoid_tags=["NO_ALCOHOL"])
        session_id = str(session_row["session_id"])
        now_iso = datetime.now(timezone.utc).isoformat()
        future_exp = (datetime.now(timezone.utc) + timedelta(days=20)).isoformat()
        plan_id = "plan_after_bbox_1"

        async with db.immediate_transaction() as conn:
            pois = [
                # Anchor dining POI inside MALL_ANCHOR at (30.2564, 120.1636)
                ("D_ANCHOR", "锚点餐厅", "050100", "DINING", 30.2564, 120.1636, "MALL_ANCHOR", "MALL_COMPLEX", '["COMPAT_NO_ALCOHOL"]', "LLM", future_exp),
                # Nearby LLM-tagged cafe WITH COMPAT_NO_ALCOHOL -> KEPT
                ("A_NEAR_CAFE", "湖滨咖啡馆", "050500", "LIGHT_SOCIAL", 30.2570, 120.1640, None, "INDOOR", '["COMPAT_NO_ALCOHOL"]', "LLM", future_exp),
                # Same mall indoor_cpid slightly OUTSIDE +/-0.01 lat bbox -> KEPT via OR indoor_cpid = ?
                ("A_SAME_MALL_OFFSET", "同商场北翼KTV", "080302", "ENTERTAINMENT", 30.2680, 120.1636, "MALL_ANCHOR", "MALL_COMPLEX", '["COMPAT_NO_ALCOHOL"]', "RULE_FALLBACK", None),
                # Nearby RULE_FALLBACK-tagged bar (missing COMPAT_NO_ALCOHOL) -> EXCLUDED
                ("A_NEAR_BAR_RULE", "湖畔精酿酒吧", "080304", "LIGHT_SOCIAL", 30.2568, 120.1638, None, "INDOOR", '["COMPAT_NO_SPICY"]', "RULE_FALLBACK", None),
                # Nearby LLM-tagged bar (missing COMPAT_NO_ALCOHOL) -> EXCLUDED
                ("A_NEAR_BAR_LLM", "夜色小酒馆", "080304", "LIGHT_SOCIAL", 30.2566, 120.1639, None, "INDOOR", '["COMPAT_NO_SPICY","COMPAT_VEGETARIAN"]', "LLM", future_exp),
                # Nearby untagged bar -> EXCLUDED via rule_tag_poi fallback
                ("A_NEAR_BAR_UNTAGGED", "微醺清吧", "080304", "LIGHT_SOCIAL", 30.2567, 120.1637, None, "INDOOR", "[]", None, None),
                # Nearby untagged cafe -> KEPT via rule_tag_poi fallback
                ("A_NEAR_CAFE_UNTAGGED", "安静茶室", "050500", "LIGHT_SOCIAL", 30.2569, 120.1641, None, "INDOOR", "[]", None, None),
                # Faraway POI in same city (outside +/-0.01 lat, +/-0.015 lng bbox) -> EXCLUDED by SQL bbox
                ("A_FAR_CITY", "远郊桌面馆", "080306", "ENTERTAINMENT", 30.3500, 120.2800, None, "INDOOR", '["COMPAT_NO_ALCOHOL"]', "LLM", future_exp),
            ]
            for pid, name, tcode, cgroup, lat, lng, cpid, iflag, dtags, tsrc, ai_exp in pois:
                await conn.execute(
                    """
                    INSERT INTO cached_poi_profiles (
                        poi_id, name, city, typecode, category_group,
                        gcj02_lat, gcj02_lng, address, rating, avg_cost,
                        indoor_cpid, indoor_flag, dietary_tags_json, vibe_tags_json,
                        tag_source, ai_tagged_at, ai_expires_at, raw_updated_at, raw_expires_at
                    ) VALUES (?, ?, '杭州市', ?, ?, ?, ?, '测试路', 4.6, 35, ?, ?, ?, '[]', ?, ?, ?, ?, ?);
                    """,
                    (pid, name, tcode, cgroup, lat, lng, cpid, iflag, dtags, tsrc, now_iso, ai_exp, now_iso, future_exp),
                )

            await conn.execute(
                """
                INSERT INTO generation_jobs (
                    job_id, session_id, planning_version_snapshot, request_fingerprint,
                    effective_constraints_json, status, stage, progress_percent,
                    degradations_json, created_at, updated_at, finished_at
                ) VALUES ('job_after_bbox_1', ?, 1, 'fp_bbox', '{}', 'SUCCEEDED', 'DONE', 100, '[]', ?, ?, ?);
                """,
                (session_id, now_iso, now_iso, now_iso),
            )
            await conn.execute(
                """
                INSERT INTO recommendation_plans (
                    plan_id, session_id, job_id, hub_id, hub_name,
                    hub_gcj02_lat, hub_gcj02_lng, rank_order,
                    dining_poi_id, after_poi_id, same_mall_complex,
                    walk_seconds_between, member_commutes_json,
                    total_cost_estimate, cost_complete_flag, match_score,
                    score_breakdown_json, explain_reasons_json,
                    candidate_pool_json, created_at, updated_at
                ) VALUES (?, ?, 'job_after_bbox_1', 'H1', '湖滨', 30.2564, 120.1636, 1,
                          'D_ANCHOR', NULL, 0, NULL, '[]', 35, 1, 0, '{}', '[]', '{"dining_ids":[],"after_ids":[]}', ?, ?);
                """,
                (plan_id, session_id, now_iso, now_iso),
            )
            await conn.execute(
                "UPDATE party_sessions SET selected_plan_id = ? WHERE session_id = ?;",
                (plan_id, session_id),
            )
            async with conn.execute("SELECT * FROM party_sessions WHERE session_id = ?;", (session_id,)) as cur:
                conf_session = dict(await cur.fetchone())

        # Capture raw SQL params passed for the cached_poi_profiles bbox query
        resp = await service.get_after_party_suggestions(conf_session, AfterPartyRequest())
        returned_ids = {c.poi.poi_id for c in resp.candidates}
        assert returned_ids == {"A_NEAR_CAFE", "A_SAME_MALL_OFFSET", "A_NEAR_CAFE_UNTAGGED"}
        assert "A_FAR_CITY" not in returned_ids
        assert "A_NEAR_BAR_RULE" not in returned_ids
        assert "A_NEAR_BAR_LLM" not in returned_ids
        assert "A_NEAR_BAR_UNTAGGED" not in returned_ids
        assert amap.search_calls == 0

        # When NO_ALCOHOL belongs only to an INACTIVE participant, bars are NOT excluded
        async with db.immediate_transaction() as conn:
            await conn.execute(
                "UPDATE participant_expectations SET is_active = 0 WHERE session_id = ?;",
                (session_id,),
            )
        resp_relaxed = await service.get_after_party_suggestions(conf_session, AfterPartyRequest())
        relaxed_ids = {c.poi.poi_id for c in resp_relaxed.candidates}
        assert relaxed_ids & {"A_NEAR_BAR_RULE", "A_NEAR_BAR_LLM", "A_NEAR_BAR_UNTAGGED"}
        assert "A_FAR_CITY" not in relaxed_ids
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_swap_remaining_counts_match_feasibility_and_swap_response(tmp_path: Path) -> None:
    db = Database(tmp_path / "swap_counts.db")
    await db.init_db()
    try:
        settings = Settings(db_path=str(tmp_path / "swap_counts.db"), llm_api_key="")
        amap = _FakeAmap(
            hubs=[{"poi_id": "H1", "name": "湖滨", "gcj02_lat": 30.2564, "gcj02_lng": 120.1636}],
            dining=[
                _sample_poi("D1", "均衡正餐1", avg_cost=50, rating=4.8, lat=30.2564, lng=120.1636),
                _sample_poi("D2", "均衡正餐2", avg_cost=45, rating=4.6, lat=30.2565, lng=120.1637),
                # Individually <= 100 (so enters dining_ids pool), but D_OVER_COMBO(80) + E1(30) = 110 > 100!
                _sample_poi("D_OVER_COMBO", "偏贵正餐", avg_cost=80, rating=4.5, lat=30.2564, lng=120.1636),
                # Individually <= 100, but ~1.5km from E1/E2 without same_mall_complex (> 800m clear walk cap)!
                _sample_poi("D_TOO_FAR", "远距离正餐", avg_cost=40, rating=4.7, lat=30.2700, lng=120.1636),
            ],
            entertainment=[
                _sample_poi("E1", "近处KTV1", category_group="ENTERTAINMENT", typecode="080302", avg_cost=30, rating=4.8, lat=30.2565, lng=120.1636),
                _sample_poi("E2", "近处桌游2", category_group="ENTERTAINMENT", typecode="080306", avg_cost=40, rating=4.6, lat=30.2565, lng=120.1637),
                # Individually <= 100, D1(50) + E_OVER_COMBO(55) = 105 > 100 (infeasible for D1),
                # while D2(45) + E_OVER_COMBO(55) = 100 <= 100 (so it enters after_ids naturally!).
                _sample_poi("E_OVER_COMBO", "偏贵密室", category_group="ENTERTAINMENT", typecode="080306", avg_cost=55, rating=4.5, lat=30.2566, lng=120.1637),
                # Individually <= 100, but ~1.5km from D1/D2 (> 800m clear walk cap)!
                _sample_poi("E_TOO_FAR", "远距离影院", category_group="ENTERTAINMENT", typecode="080601", avg_cost=25, rating=4.9, lat=30.2700, lng=120.1636),
            ],
        )
        service = PlanningService(settings, db, amap, _FakeQWeather(rainy=False), _FakeDeepSeek(configured=False))  # type: ignore[arg-type]
        session_row = await _seed_session(db, mode="COMBO", budget=100, weather_rainy=False)
        job_resp = await service.start_generation_job(session_row, GeneratePlansRequest())
        done = await _wait_for_job(service, session_row, job_resp.job_id)
        await service.shutdown()

        assert done.status == JobStatus.SUCCEEDED
        assert done.result is not None

        async with db.connection() as conn:
            async with conn.execute("SELECT * FROM party_sessions WHERE session_id = ?;", (session_row["session_id"],)) as cur:
                gen_session = dict(await cur.fetchone())

        # Locate the plan anchored at (D1, E1) and inspect pool contents
        bundle = await service.get_session_plans_bundle(gen_session)
        target_plan = next(p for p in bundle.plans if p.dining_poi.poi_id == "D1")
        assert target_plan.after_poi is not None and target_plan.after_poi.poi_id == "E1"

        # Ensure pool genuinely contains the infeasible candidates so test would catch raw-length counting
        async with db.connection() as conn:
            async with conn.execute(
                "SELECT candidate_pool_json FROM recommendation_plans WHERE plan_id = ?;",
                (target_plan.plan_id,),
            ) as cur:
                pool = json.loads((await cur.fetchone())["candidate_pool_json"])
        assert {"D1", "D2", "D_OVER_COMBO", "D_TOO_FAR"}.issubset(set(pool["dining_ids"]))
        assert {"E1", "E2", "E_OVER_COMBO", "E_TOO_FAR"}.issubset(set(pool["after_ids"]))

        # Only D2 is feasible paired with E1 (D_OVER_COMBO exceeds 100, D_TOO_FAR exceeds 800m)
        assert target_plan.dining_swap_remaining == 1
        # Only E2 is feasible paired with D1 (E_OVER_COMBO exceeds 100, E_TOO_FAR exceeds 800m)
        assert target_plan.after_swap_remaining == 1

        # _hydrate_plan_model (load_plan_by_id) matches get_session_plans_bundle
        loaded, _ = await service.load_plan_by_id(gen_session, target_plan.plan_id)
        assert loaded.dining_swap_remaining == 1
        assert loaded.after_swap_remaining == 1

        # Swap DINING: remaining_candidates_count == plan.dining_swap_remaining == 0,
        # and after_swap_remaining becomes 2 because D2(45) + E_OVER_COMBO(55) = 100 <= 100!
        swapped_d = await service.swap_plan_poi(
            gen_session,
            target_plan.plan_id,
            SwapPlanRequest(target=SwapTarget.DINING),
        )
        assert swapped_d.plan.dining_poi.poi_id == "D2"
        assert swapped_d.remaining_candidates_count == 0
        assert swapped_d.plan.dining_swap_remaining == swapped_d.remaining_candidates_count
        assert swapped_d.plan.after_swap_remaining == 2

        # Next DINING swap immediately returns 409 (never falsely advertised)
        with pytest.raises(GatewayError) as exc_d:
            await service.swap_plan_poi(
                gen_session,
                target_plan.plan_id,
                SwapPlanRequest(target=SwapTarget.DINING, exclude_poi_ids=["D1"]),
            )
        assert exc_d.value.code == ErrorCode.NO_MORE_SWAP_CANDIDATES.value
        assert exc_d.value.http_status == 409

        # Swap AFTER (1): picks E2, remaining_candidates_count == plan.after_swap_remaining == 1 (E_OVER_COMBO)
        # For (D2=45, E2=40 -> 85<=100), D1(50)+E2(40)=90<=100 is still feasible -> dining_swap_remaining == 1!
        swapped_a = await service.swap_plan_poi(
            gen_session,
            target_plan.plan_id,
            SwapPlanRequest(target=SwapTarget.AFTER),
        )
        assert swapped_a.plan.after_poi is not None and swapped_a.plan.after_poi.poi_id == "E2"
        assert swapped_a.remaining_candidates_count == 1
        assert swapped_a.plan.after_swap_remaining == swapped_a.remaining_candidates_count
        assert swapped_a.plan.dining_swap_remaining == 1

        # Swap AFTER (2): picks E_OVER_COMBO (fits D2=45), remaining_candidates_count == 0,
        # and dining_swap_remaining drops to 0 because D1(50) + E_OVER_COMBO(55) = 105 > 100!
        swapped_a2 = await service.swap_plan_poi(
            gen_session,
            target_plan.plan_id,
            SwapPlanRequest(target=SwapTarget.AFTER, exclude_poi_ids=["E1"]),
        )
        assert swapped_a2.plan.after_poi is not None and swapped_a2.plan.after_poi.poi_id == "E_OVER_COMBO"
        assert swapped_a2.remaining_candidates_count == 0
        assert swapped_a2.plan.after_swap_remaining == swapped_a2.remaining_candidates_count
        assert swapped_a2.plan.dining_swap_remaining == 0

        # Next AFTER swap immediately returns 409
        with pytest.raises(GatewayError) as exc_a:
            await service.swap_plan_poi(
                gen_session,
                target_plan.plan_id,
                SwapPlanRequest(target=SwapTarget.AFTER, exclude_poi_ids=["E1", "E2"]),
            )
        assert exc_a.value.code == ErrorCode.NO_MORE_SWAP_CANDIDATES.value
        assert exc_a.value.http_status == 409
    finally:
        await db.close()


@pytest.mark.asyncio
async def test_stage1_concurrent_transit_qps_limit_and_timeout_isolation(
    tmp_path: Path,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    from app.gateways.amap import AsyncTokenBucket

    # 1. Token-bucket paced concurrent transit stays strictly <= 2.0 QPS
    db = Database(tmp_path / "stage1_qps.db")
    await db.init_db()
    bucket = AsyncTokenBucket(rate=2.0)
    try:
        acquire_times: list[float] = []

        class _PacedAmap(_FakeAmap):
            async def plan_transit(
                self,
                origin: tuple[float, float],
                destination: tuple[float, float],
                city: str,
            ) -> dict[str, Any] | None:
                await bucket.acquire(priority=1)
                acquire_times.append(time.monotonic())
                return {
                    "duration_seconds": 1200,
                    "distance_meters": 4000,
                    "estimate_cost_yuan": 4.0,
                }

        settings = Settings(db_path=str(tmp_path / "stage1_qps.db"), llm_api_key="")
        amap = _PacedAmap(
            hubs=[
                {"poi_id": "H1", "name": "湖滨", "gcj02_lat": 30.2564, "gcj02_lng": 120.1636},
                {"poi_id": "H2", "name": "武林", "gcj02_lat": 30.2750, "gcj02_lng": 120.1636},
            ],
            dining=[_sample_poi("D1", "小馆", avg_cost=60)],
        )
        service = PlanningService(settings, db, amap, _FakeQWeather(rainy=False), _FakeDeepSeek(configured=False))  # type: ignore[arg-type]
        try:
            session_row = await _seed_session(db, mode="DINING_ONLY", budget=120)
            job_resp = await service.start_generation_job(session_row, GeneratePlansRequest())
            # 6 calls at <= 2.0 QPS take ~2.5s; poll up to 6s.
            done = None
            for _ in range(150):
                resp = await service.get_job_response(session_row, job_resp.job_id)
                if resp.status in (JobStatus.SUCCEEDED, JobStatus.CONFLICT, JobStatus.FAILED):
                    done = resp
                    break
                await asyncio.sleep(0.04)
            assert done is not None, f"Job {job_resp.job_id} did not finish in time"
        finally:
            await service.shutdown()

        assert done.status == JobStatus.SUCCEEDED
        assert len(acquire_times) == 6  # 2 hubs × 3 distinct transit members
        acquire_times.sort()
        intervals = [b - a for a, b in zip(acquire_times, acquire_times[1:])]
        assert all(gap >= 0.45 for gap in intervals), f"QPS > 2.0 detected intervals={intervals}"
    finally:
        await bucket.close()
        await db.close()

    # 2. Single slow transit call degrades ONLY that item without dropping completed hubs or blowing timeout
    monkeypatch.setattr(planner_module, "_STAGE1_TRANSIT_TIMEOUT_SECONDS", 0.2)
    monkeypatch.setattr(planner_module, "_STAGE1_BUDGET_SECONDS", 5.0)
    db2 = Database(tmp_path / "stage1_timeout.db")
    await db2.init_db()
    try:
        class _SlowOneTransitAmap(_FakeAmap):
            async def plan_transit(
                self,
                origin: tuple[float, float],
                destination: tuple[float, float],
                city: str,
            ) -> dict[str, Any] | None:
                # Slow only (H1, p2=30.265,120.165)
                if abs(destination[0] - 30.2564) < 1e-4 and abs(origin[0] - 30.265) < 1e-4:
                    await asyncio.sleep(5.0)
                    return {"duration_seconds": 9999, "distance_meters": 9999, "estimate_cost_yuan": 10.0}
                await asyncio.sleep(0.02)
                return {"duration_seconds": 1800, "distance_meters": 6000, "estimate_cost_yuan": 5.0}

        settings2 = Settings(db_path=str(tmp_path / "stage1_timeout.db"), llm_api_key="")
        amap2 = _SlowOneTransitAmap(
            hubs=[
                {"poi_id": "H1", "name": "湖滨", "gcj02_lat": 30.2564, "gcj02_lng": 120.1636},
                {"poi_id": "H2", "name": "武林", "gcj02_lat": 30.2750, "gcj02_lng": 120.1636},
            ],
            dining=[_sample_poi("D1", "小馆", avg_cost=60)],
        )
        service2 = PlanningService(settings2, db2, amap2, _FakeQWeather(rainy=False), _FakeDeepSeek(configured=False))  # type: ignore[arg-type]
        session_row2 = await _seed_session(db2, mode="DINING_ONLY", budget=120)

        t0 = time.monotonic()
        job_resp2 = await service2.start_generation_job(session_row2, GeneratePlansRequest())
        done2 = await _wait_for_job(service2, session_row2, job_resp2.job_id)
        elapsed = time.monotonic() - t0
        await service2.shutdown()

        assert elapsed < 2.0
        assert done2.status == JobStatus.SUCCEEDED
        assert DegradationCode.AMAP_TRANSIT_UNAVAILABLE in done2.degradations
        assert DegradationCode.AMAP_TRANSIT_FALLBACK_DRIVE in done2.degradations

        # Inspect persisted candidate_hubs_json to verify per-hub member commutes
        async with db2.connection() as conn:
            async with conn.execute(
                "SELECT candidate_hubs_json FROM generation_jobs WHERE job_id = ?;",
                (job_resp2.job_id,),
            ) as cur:
                hubs_blob = json.loads((await cur.fetchone())["candidate_hubs_json"])
            async with conn.execute("SELECT COUNT(*) AS cnt FROM commute_cache;") as cur:
                cached_commutes = int((await cur.fetchone())["cnt"])

        hub_by_id = {h["hub_id"]: h for h in hubs_blob}
        h1_commutes = {c["nickname"]: c["duration_minutes"] for c in hub_by_id["H1"]["member_commutes"]}
        h2_commutes = {c["nickname"]: c["duration_minutes"] for c in hub_by_id["H2"]["member_commutes"]}

        # Healthy calls kept real 30 min (1800s); ONLY (H1, 陈悦) degraded to straight-line estimate
        assert h1_commutes["小周"] == 30
        assert h1_commutes["阿晴"] == 30
        assert h1_commutes["陈悦"] != 30
        assert h2_commutes == {"小周": 30, "陈悦": 30, "阿晴": 30}
        # Only 5 successful transit results cached; timed-out call did NOT poison commute_cache
        assert cached_commutes == 5
    finally:
        await db2.close()


@pytest.mark.asyncio
async def test_stage1_hub_degradation_order_deterministic(
    tmp_path: Path,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    db = Database(tmp_path / "stage1_order.db")
    await db.init_db()
    try:
        settings = Settings(db_path=str(tmp_path / "stage1_order.db"), llm_api_key="")
        amap = _FakeAmap(
            hubs=[
                {"poi_id": "H1", "name": "湖滨", "gcj02_lat": 30.2564, "gcj02_lng": 120.1636},
                {"poi_id": "H2", "name": "武林", "gcj02_lat": 30.2750, "gcj02_lng": 120.1636},
            ],
            dining=[_sample_poi("D1", "小馆", avg_cost=60)],
        )
        service = PlanningService(settings, db, amap, _FakeQWeather(rainy=False), _FakeDeepSeek(configured=False))  # type: ignore[arg-type]
        session_row = await _seed_session(db, mode="DINING_ONLY", budget=120)

        captured_hub_degs: list[str] = []
        orig_compute = service._compute_member_commutes

        async def _reordered_compute(
            city: str,
            participants: list[dict[str, Any]],
            hub_lat: float,
            hub_lng: float,
            *,
            stage_deadline: float | None = None,
            call_semaphore: asyncio.Semaphore | None = None,
        ) -> tuple[list[dict[str, Any]], list[str]]:
            commutes, _ = await orig_compute(
                city,
                participants,
                hub_lat,
                hub_lng,
                stage_deadline=stage_deadline,
                call_semaphore=call_semaphore,
            )
            if abs(hub_lat - 30.2564) < 1e-4:
                # H1 finishes AFTER H2
                await asyncio.sleep(0.08)
                return commutes, ["AMAP_TRANSIT_UNAVAILABLE"]
            # H2 finishes FIRST
            return commutes, ["AMAP_TRANSIT_FALLBACK_DRIVE"]

        monkeypatch.setattr(service, "_compute_member_commutes", _reordered_compute)
        orig_update = service._update_job_progress

        async def _capture_update(job_id: str, stage: Any, progress_percent: int, **kwargs: Any) -> None:
            if stage.value == "FETCH_WEATHER_AND_POI" and kwargs.get("degradations") is not None:
                captured_hub_degs.extend(kwargs["degradations"])
            await orig_update(job_id, stage, progress_percent, **kwargs)

        monkeypatch.setattr(service, "_update_job_progress", _capture_update)

        job_resp = await service.start_generation_job(session_row, GeneratePlansRequest())
        done = await _wait_for_job(service, session_row, job_resp.job_id)
        await service.shutdown()

        assert done.status == JobStatus.SUCCEEDED
        # Even though H2 finished first, H1's degradation appears before H2's in deterministic hub order
        assert captured_hub_degs == ["AMAP_TRANSIT_UNAVAILABLE", "AMAP_TRANSIT_FALLBACK_DRIVE"]
    finally:
        await db.close()
