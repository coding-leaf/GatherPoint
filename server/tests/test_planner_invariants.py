"""Offline Gate-3 invariant tests for fairness engine, planner orchestrator, 0-API swap, and after-party."""

from __future__ import annotations

import asyncio
import json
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
        self.distance_calls = 0
        self.transit_calls = 0

    def reset_counts(self) -> None:
        self.search_calls = 0
        self.distance_calls = 0
        self.transit_calls = 0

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
    def __init__(self, *, configured: bool = False, payload: dict[str, Any] | None = None) -> None:
        self._configured = configured
        self.payload = payload
        self.calls = 0

    def reset_counts(self) -> None:
        self.calls = 0

    @property
    def is_configured(self) -> bool:
        return self._configured

    async def chat_json(
        self,
        system_prompt: str,
        user_prompt: str,
        timeout: float = 12.0,
        temperature: float = 0.1,
    ) -> dict[str, Any] | None:
        self.calls += 1
        return self.payload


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
