"""Async plan generation orchestrator, 0-API swap, and 0-search after-party engine.

Aligned verbatim with docs/api-contract.yaml (v2.2.0) and docs/architecture.md §5.1–§5.3.
"""

from __future__ import annotations

import asyncio
import hashlib
import json
import logging
import sqlite3
import time
from datetime import datetime, timedelta, timezone
from typing import Any
from uuid import uuid4

from app.config import Settings
from app.db.database import Database, encode_geohash
from app.gateways import GatewayError
from app.gateways.amap import AmapGateway
from app.gateways.deepseek import DeepSeekGateway
from app.gateways.qweather import QWeatherGateway
from app.schemas.foundation import DegradationCode, ErrorCode, ErrorDetail
from app.schemas.party import (
    AfterPartyCandidate,
    AfterPartyRequest,
    AfterPartyResponse,
    ConflictPayload,
    DietaryCompatTag,
    GeneratePlansRequest,
    GenerationJobResponse,
    HubCandidateSummary,
    IndoorFlag,
    JobStage,
    JobStatus,
    MemberCommute,
    PlansResultBundle,
    PoiDetail,
    RecommendationPlan,
    ScoreBreakdown,
    SessionStatus,
    SwapPlanRequest,
    SwapPlanResponse,
    SwapTarget,
    TagSource,
    TravelMode,
    VibeTag,
    WeatherSnapshot,
)
from app.services.fairness import (
    AMAP_TYPES_DINING,
    AMAP_TYPES_ENTERTAINMENT,
    AMAP_TYPES_HUB,
    AMAP_TYPES_LIGHT_SOCIAL_CLEAR,
    DEFAULT_CLEAR_MAX_WALK_METERS,
    DEFAULT_RAIN_MAX_WALK_METERS,
    _poi_satisfies_hard_avoids,
    build_conflict_relaxations,
    collect_active_constraints,
    compute_fairness_metrics,
    compute_score_breakdown_and_reasons,
    estimate_commute,
    estimate_walk_seconds,
    filter_and_score_after_pois,
    filter_and_score_dining_pois,
    haversine_meters,
    infer_category_group,
    is_same_mall_complex,
    rule_tag_poi,
    score_and_rank_candidates,
    select_diverse_top_plans,
    to_poi_detail_dict,
)
from app.services.lifecycle import (
    compute_carpool_hints,
    load_participant_rows,
    parse_iso_datetime,
    parse_weather_snapshot,
    to_iso_utc,
    utc_now,
)

logger = logging.getLogger(__name__)

_VALID_DIETARY_TAGS = frozenset(t.value for t in DietaryCompatTag)
_VALID_VIBE_TAGS = frozenset(t.value for t in VibeTag)
_VALID_INDOOR_FLAGS = frozenset(f.value for f in IndoorFlag)
_VALID_DEGRADATIONS = frozenset(d.value for d in DegradationCode)

_JOB_TIMEOUT_SECONDS = 45.0
_STAGE1_BUDGET_SECONDS = 18.0
_STAGE1_MIN_HEADROOM_SECONDS = 12.0
_STAGE1_CALL_CONCURRENCY = 3
_STAGE1_DISTANCE_TIMEOUT_SECONDS = 5.0
_STAGE1_TRANSIT_TIMEOUT_SECONDS = 5.0
_LLM_TAG_BATCH_SIZE = 10
_LLM_TAG_CONCURRENCY = 3
_LLM_TAG_MAX_TOKENS = 4096
_LLM_TAG_TIMEOUT_SECONDS = 10.0
_AI_TAG_STAGE_BUDGET_SECONDS = 16.0
_HUB_DEDUPE_DISTANCE_METERS = 800.0
_HUB_GRID_TTL_SECONDS = 7 * 86400
_COMMUTE_CACHE_TTL_DEFAULT = 7 * 86400
_COMMUTE_CACHE_TTL_TAXI = 30 * 60

_STAGE_MESSAGES: dict[JobStage, str] = {
    JobStage.INIT: "正在准备聚会条件...",
    JobStage.CALC_HUB: "正在计算公平商圈...",
    JobStage.FETCH_WEATHER_AND_POI: "拉取天气与真实店铺中...",
    JobStage.AI_TAGGING: "智能筛选忌口与口碑中...",
    JobStage.RANKING: "正在综合排序生成方案...",
    JobStage.DONE: "方案已生成",
}

_AI_TAG_SYSTEM_PROMPT = """你是本地生活门店语义打标助手。请仅根据输入的高德真实商家信息，为每个给定的 poi_id 输出严格的 JSON 对象：
{
  "tags": [
    {
      "poi_id": "必须原样来自输入列表",
      "is_group_friendly": true,
      "dietary_tags": ["COMPAT_NO_SPICY|COMPAT_NO_SEAFOOD|COMPAT_HALAL|COMPAT_NO_BEEF_LAMB|COMPAT_VEGETARIAN|COMPAT_NO_ALCOHOL"],
      "vibe_tags": ["GOOD_FOR_CHAT|LIVELY|QUIET_COZY|PRIVATE_BOOTH|LATE_NIGHT_OK|MALL_INDOOR|STUDENT_BUDGET|GROUP_FAVORITE"],
      "indoor_flag": "INDOOR|OUTDOOR|MALL_COMPLEX|UNKNOWN"
    }
  ]
}
规则：
1. 严禁虚构不存在的 poi_id 或商家。
2. 只能使用上述封闭枚举值；清真(COMPAT_HALAL)仅在明确清真/穆斯林餐饮时标注，不确定则不标。
3. 快餐/小吃外带店标 is_group_friendly=false。
4. 公园/露天广场/室外景点标 indoor_flag=OUTDOOR。"""


def _coerce_degradations(codes: list[str] | set[str]) -> list[DegradationCode]:
    seen: set[str] = set()
    out: list[DegradationCode] = []
    for code in codes:
        if code in _VALID_DEGRADATIONS and code not in seen:
            seen.add(code)
            out.append(DegradationCode(code))
    return out


def _safe_json_loads(raw: Any, default: Any) -> Any:
    if raw is None:
        return default
    if isinstance(raw, (dict, list)):
        return raw
    try:
        return json.loads(str(raw))
    except (TypeError, ValueError):
        return default


def _poi_row_to_dict(row: dict[str, Any]) -> dict[str, Any]:
    return {
        "poi_id": str(row["poi_id"]),
        "name": str(row["name"]),
        "city": str(row["city"]),
        "typecode": str(row["typecode"]),
        "category_group": str(row["category_group"]),
        "gcj02_lat": float(row["gcj02_lat"]),
        "gcj02_lng": float(row["gcj02_lng"]),
        "business_area": row.get("business_area"),
        "address": str(row.get("address") or ""),
        "tel": row.get("tel"),
        "rating": float(row["rating"]) if row.get("rating") is not None else None,
        "avg_cost": int(row["avg_cost"]) if row.get("avg_cost") is not None else None,
        "photo_urls": _safe_json_loads(row.get("photo_urls_json"), []),
        "opentime_raw": row.get("opentime_raw"),
        "keytag": row.get("keytag"),
        "indoor_cpid": row.get("indoor_cpid"),
        "floor_display": row.get("floor_display"),
        "raw_updated_at": row.get("raw_updated_at"),
        "raw_expires_at": row.get("raw_expires_at"),
        "is_group_friendly": bool(row["is_group_friendly"])
        if row.get("is_group_friendly") is not None
        else None,
        "dietary_tags": _safe_json_loads(row.get("dietary_tags_json"), []),
        "vibe_tags": _safe_json_loads(row.get("vibe_tags_json"), []),
        "indoor_flag": str(row.get("indoor_flag") or "UNKNOWN"),
        "tag_source": row.get("tag_source"),
        "ai_tagged_at": row.get("ai_tagged_at"),
        "ai_expires_at": row.get("ai_expires_at"),
    }


def _participant_row_to_domain(row: dict[str, Any]) -> dict[str, Any]:
    return {
        "id": str(row["id"]),
        "nickname": str(row["nickname"]),
        "origin_name": str(row["origin_name"]),
        "origin_gcj02_lat": float(row["origin_gcj02_lat"]),
        "origin_gcj02_lng": float(row["origin_gcj02_lng"]),
        "travel_mode": str(row["travel_mode"]),
        "budget_max": int(row["budget_max"]),
        "hard_avoid_tags": _safe_json_loads(row.get("hard_avoid_tags_json"), []),
        "prefer_categories": _safe_json_loads(row.get("prefer_categories_json"), []),
        "is_active": bool(row.get("is_active", 1)),
    }


def _unique_pool_pois(
    raw_ids: list[Any],
    poi_map: dict[str, dict[str, Any]],
    blocked: set[str],
) -> list[dict[str, Any]]:
    seen: set[str] = set()
    out: list[dict[str, Any]] = []
    for raw_id in raw_ids:
        cid = str(raw_id)
        if cid in seen or cid in blocked or cid not in poi_map:
            continue
        seen.add(cid)
        out.append(poi_map[cid])
    return out


def _filter_feasible_dining_swaps(
    candidate_pois: list[dict[str, Any]],
    *,
    paired_after: dict[str, Any] | None,
    blacklist_ids: set[str],
    whitelist_ids: set[str],
    constraints: dict[str, Any],
) -> list[tuple[dict[str, Any], bool, int | None]]:
    """Single source of truth for feasible DINING swaps paired against `paired_after`."""
    valid_dining = filter_and_score_dining_pois(
        candidate_pois,
        blacklist_ids=blacklist_ids,
        whitelist_ids=whitelist_ids,
        constraints=constraints,
    )
    max_walk_seconds = int(constraints["max_walk_seconds"])
    budget_cap = int(constraints["effective_budget_cap"])
    valid_candidates: list[tuple[dict[str, Any], bool, int | None]] = []
    for d_poi in valid_dining:
        if paired_after is None:
            valid_candidates.append((d_poi, False, None))
            continue
        same_mall = is_same_mall_complex(d_poi, paired_after)
        walk_s = estimate_walk_seconds(
            d_poi["gcj02_lat"],
            d_poi["gcj02_lng"],
            paired_after["gcj02_lat"],
            paired_after["gcj02_lng"],
        )
        if not same_mall and walk_s > max_walk_seconds:
            continue
        d_cost = d_poi.get("avg_cost")
        a_cost = paired_after.get("avg_cost")
        if (
            isinstance(d_cost, (int, float))
            and d_cost > 0
            and isinstance(a_cost, (int, float))
            and a_cost > 0
            and (d_cost + a_cost) > budget_cap
        ):
            continue
        valid_candidates.append((d_poi, same_mall, walk_s))
    return valid_candidates


def _compute_request_fingerprint(
    session_row: dict[str, Any],
    active_participant_ids: list[str],
    req: GeneratePlansRequest,
) -> str:
    payload = {
        "session_id": str(session_row["session_id"]),
        "city": str(session_row["city"]),
        "target_time": str(session_row["target_time"]),
        "time_slot": str(session_row["time_slot"]),
        "mode": str(session_row["mode"]),
        "planning_version": int(session_row["planning_version"]),
        "active_ids": sorted(active_participant_ids),
        "whitelist": sorted(set(req.whitelist_poi_ids)),
        "blacklist": sorted(set(req.blacklist_poi_ids)),
        "relaxation": req.relaxation_patch.model_dump(exclude_none=True)
        if req.relaxation_patch is not None
        else {},
    }
    encoded = json.dumps(payload, sort_keys=True, ensure_ascii=False).encode("utf-8")
    return hashlib.sha256(encoded).hexdigest()


class PlanningService:
    """Async orchestrator for plan generation, 0-API swap, and 0-search after-party."""

    def __init__(
        self,
        settings: Settings,
        db: Database,
        amap: AmapGateway,
        qweather: QWeatherGateway,
        deepseek: DeepSeekGateway,
    ) -> None:
        self.settings = settings
        self.db = db
        self.amap = amap
        self.qweather = qweather
        self.deepseek = deepseek
        self._semaphore = asyncio.Semaphore(2)
        self._tasks: set[asyncio.Task[Any]] = set()

    async def shutdown(self) -> None:
        """Cancel and await all in-flight generation tasks before closing SQLite."""
        pending = [t for t in self._tasks if not t.done()]
        for task in pending:
            task.cancel()
        if pending:
            await asyncio.gather(*pending, return_exceptions=True)
        self._tasks.clear()

    # ------------------------------------------------------------------
    # Public API entry points
    # ------------------------------------------------------------------

    async def start_generation_job(
        self,
        session_row: dict[str, Any],
        req: GeneratePlansRequest,
    ) -> GenerationJobResponse:
        """Validate, deduplicate by fingerprint, enqueue job, and launch background task."""
        status = str(session_row["status"])
        if status in (SessionStatus.CONFIRMED.value, SessionStatus.COMPLETED.value):
            raise GatewayError(
                code=ErrorCode.SESSION_LOCKED.value,
                message="聚会已定案或已结束，无法重新生成方案",
                http_status=409,
                retryable=False,
            )

        session_id = str(session_row["session_id"])
        participant_rows = await load_participant_rows(self.db, session_id)
        active_rows = [r for r in participant_rows if bool(r.get("is_active", 1))]
        if len(active_rows) < 3:
            raise GatewayError(
                code=ErrorCode.INSUFFICIENT_PARTICIPANTS.value,
                message="至少需要 3 位活跃成员才能开始生成方案",
                http_status=422,
                retryable=False,
                details={"active_count": len(active_rows), "minimum_required": 3},
            )

        fingerprint = _compute_request_fingerprint(
            session_row,
            [str(r["id"]) for r in active_rows],
            req,
        )

        now_iso = to_iso_utc(utc_now())
        job_id = f"job_{uuid4().hex[:20]}"
        relax_dict = (
            req.relaxation_patch.model_dump(exclude_none=True)
            if req.relaxation_patch is not None
            else {}
        )
        initial_constraints = {
            "whitelist_poi_ids": sorted(set(req.whitelist_poi_ids)),
            "blacklist_poi_ids": sorted(set(req.blacklist_poi_ids)),
            "relaxation_patch": relax_dict,
        }

        created_new = False
        job_row: dict[str, Any] | None = None
        try:
            async with self.db.immediate_transaction() as conn:
                async with conn.execute(
                    """
                    SELECT *
                      FROM generation_jobs
                     WHERE session_id = ?
                       AND status IN ('QUEUED', 'RUNNING')
                     ORDER BY created_at DESC, rowid DESC
                     LIMIT 1;
                    """,
                    (session_id,),
                ) as cursor:
                    active_job = await cursor.fetchone()
                if active_job is not None:
                    job_row = dict(active_job)
                elif not req.force_recalculate:
                    async with conn.execute(
                        """
                        SELECT *
                          FROM generation_jobs
                         WHERE session_id = ?
                           AND status = 'SUCCEEDED'
                           AND request_fingerprint = ?
                         ORDER BY created_at DESC, rowid DESC
                         LIMIT 1;
                        """,
                        (session_id, fingerprint),
                    ) as cursor:
                        cached_job = await cursor.fetchone()
                    if cached_job is not None:
                        job_row = dict(cached_job)

                if job_row is None:
                    await conn.execute(
                        """
                        INSERT INTO generation_jobs (
                            job_id, session_id, planning_version_snapshot, request_fingerprint,
                            effective_constraints_json, status, stage, progress_percent,
                            degradations_json, created_at, updated_at
                        ) VALUES (?, ?, ?, ?, ?, 'QUEUED', 'INIT', 0, '[]', ?, ?);
                        """,
                        (
                            job_id,
                            session_id,
                            int(session_row["planning_version"]),
                            fingerprint,
                            json.dumps(initial_constraints, ensure_ascii=False),
                            now_iso,
                            now_iso,
                        ),
                    )
                    async with conn.execute(
                        "SELECT * FROM generation_jobs WHERE job_id = ? LIMIT 1;",
                        (job_id,),
                    ) as cursor:
                        job_row = dict(await cursor.fetchone())
                    created_new = True
        except sqlite3.IntegrityError:
            async with self.db.connection() as conn:
                async with conn.execute(
                    """
                    SELECT *
                      FROM generation_jobs
                     WHERE session_id = ?
                       AND status IN ('QUEUED', 'RUNNING')
                     ORDER BY created_at DESC, rowid DESC
                     LIMIT 1;
                    """,
                    (session_id,),
                ) as cursor:
                    existing = await cursor.fetchone()
            if existing is None:
                raise
            job_row = dict(existing)

        if created_new:
            task = asyncio.create_task(
                self._run_generation_job_guarded(
                    job_id=job_id,
                    session_row=dict(session_row),
                    active_rows=active_rows,
                    whitelist_ids=set(req.whitelist_poi_ids),
                    blacklist_ids=set(req.blacklist_poi_ids),
                    relaxation_patch=relax_dict,
                )
            )
            self._tasks.add(task)
            task.add_done_callback(self._tasks.discard)

        return await self._serialize_job_row(session_row, job_row)

    async def get_job_response(self, session_row: dict[str, Any], job_id: str) -> GenerationJobResponse:
        """Fetch real-time status & terminal payload for a generation job."""
        session_id = str(session_row["session_id"])
        async with self.db.connection() as conn:
            async with conn.execute(
                "SELECT * FROM generation_jobs WHERE job_id = ? AND session_id = ? LIMIT 1;",
                (job_id, session_id),
            ) as cursor:
                row = await cursor.fetchone()
        if row is None:
            raise GatewayError(
                code=ErrorCode.JOB_NOT_FOUND.value,
                message="生成任务不存在",
                http_status=404,
                retryable=False,
            )
        return await self._serialize_job_row(session_row, dict(row))

    async def get_session_plans_bundle(self, session_row: dict[str, Any]) -> PlansResultBundle:
        """Return PlansResultBundle for the latest succeeded generation job."""
        session_id = str(session_row["session_id"])
        async with self.db.connection() as conn:
            async with conn.execute(
                """
                SELECT *
                  FROM generation_jobs
                 WHERE session_id = ?
                   AND status = 'SUCCEEDED'
                 ORDER BY created_at DESC, rowid DESC
                 LIMIT 1;
                """,
                (session_id,),
            ) as cursor:
                job_row = await cursor.fetchone()
        if job_row is None:
            raise GatewayError(
                code=ErrorCode.PLAN_NOT_FOUND.value,
                message="当前聚会尚未生成推荐方案",
                http_status=404,
                retryable=False,
            )
        return await self._build_plans_bundle(session_row, dict(job_row))

    async def load_plan_by_id(
        self,
        session_row: dict[str, Any],
        plan_id: str,
    ) -> tuple[RecommendationPlan, dict[str, Any]]:
        """Load a single RecommendationPlan and its parent job row (for confirm flow)."""
        session_id = str(session_row["session_id"])
        async with self.db.connection() as conn:
            async with conn.execute(
                """
                SELECT * FROM recommendation_plans
                 WHERE plan_id = ? AND session_id = ?
                 LIMIT 1;
                """,
                (plan_id, session_id),
            ) as cursor:
                plan_row = await cursor.fetchone()
            if plan_row is None:
                raise GatewayError(
                    code=ErrorCode.PLAN_NOT_FOUND.value,
                    message="指定推荐方案不存在",
                    http_status=404,
                    retryable=False,
                )
            plan_dict = dict(plan_row)
            async with conn.execute(
                "SELECT * FROM generation_jobs WHERE job_id = ? LIMIT 1;",
                (str(plan_dict["job_id"]),),
            ) as cursor:
                job_row = await cursor.fetchone()

        job_dict = dict(job_row) if job_row is not None else {}
        participant_rows = await load_participant_rows(self.db, session_id)
        constraints_blob = _safe_json_loads(job_dict.get("effective_constraints_json"), {})
        whitelist_ids = set(constraints_blob.get("whitelist_poi_ids") or [])
        blacklist_ids = set(constraints_blob.get("blacklist_poi_ids") or [])
        constraints = constraints_blob.get("constraints") or {}
        plan_model = await self._hydrate_plan_model(
            plan_dict,
            participant_rows,
            whitelist_ids,
            constraints=constraints,
            blacklist_ids=blacklist_ids,
        )
        return plan_model, job_dict

    async def swap_plan_poi(
        self,
        session_row: dict[str, Any],
        plan_id: str,
        req: SwapPlanRequest,
    ) -> SwapPlanResponse:
        """Swap DINING or AFTER POI purely from candidate_pool_json (0 external API calls)."""
        session_id = str(session_row["session_id"])
        exclude_set = set(req.exclude_poi_ids or [])

        async with self.db.immediate_transaction() as conn:
            async with conn.execute(
                "SELECT * FROM party_sessions WHERE session_id = ? LIMIT 1;",
                (session_id,),
            ) as cursor:
                fresh_session = await cursor.fetchone()
            if fresh_session is None:
                raise GatewayError(
                    code=ErrorCode.SESSION_NOT_FOUND.value,
                    message="聚会局不存在",
                    http_status=404,
                    retryable=False,
                )
            fresh_session_dict = dict(fresh_session)
            if str(fresh_session_dict["status"]) != SessionStatus.GENERATED.value:
                raise GatewayError(
                    code=ErrorCode.SESSION_LOCKED.value,
                    message="仅待定案状态支持换一家",
                    http_status=409,
                    retryable=False,
                )

            async with conn.execute(
                "SELECT * FROM recommendation_plans WHERE plan_id = ? AND session_id = ? LIMIT 1;",
                (plan_id, session_id),
            ) as cursor:
                plan_row_raw = await cursor.fetchone()
            if plan_row_raw is None:
                raise GatewayError(
                    code=ErrorCode.PLAN_NOT_FOUND.value,
                    message="推荐方案不存在",
                    http_status=404,
                    retryable=False,
                )
            plan_row = dict(plan_row_raw)

            if req.target == SwapTarget.AFTER and not plan_row.get("after_poi_id"):
                raise GatewayError(
                    code=ErrorCode.VALIDATION_ERROR.value,
                    message="仅正餐方案不支持更换续摊门店",
                    http_status=422,
                    retryable=False,
                )

            async with conn.execute(
                "SELECT effective_constraints_json FROM generation_jobs WHERE job_id = ? LIMIT 1;",
                (str(plan_row["job_id"]),),
            ) as cursor:
                job_row = await cursor.fetchone()
            constraints_blob = _safe_json_loads(
                job_row["effective_constraints_json"] if job_row else None,
                {},
            )
            whitelist_ids = set(constraints_blob.get("whitelist_poi_ids") or [])
            blacklist_ids = set(constraints_blob.get("blacklist_poi_ids") or [])
            constraints = constraints_blob.get("constraints") or collect_active_constraints(
                [],
                str(fresh_session_dict["mode"]),
                False,
            )

            pool = _safe_json_loads(plan_row.get("candidate_pool_json"), {})
            dining_pool_ids = [str(cid) for cid in (pool.get("dining_ids") or [])]
            after_pool_ids = [str(cid) for cid in (pool.get("after_ids") or [])]
            candidate_ids = dining_pool_ids if req.target == SwapTarget.DINING else after_pool_ids

            cur_dining_id = str(plan_row["dining_poi_id"])
            cur_after_id = str(plan_row["after_poi_id"]) if plan_row.get("after_poi_id") else None
            all_ids_needed = set(dining_pool_ids) | set(after_pool_ids) | {cur_dining_id}
            if cur_after_id:
                all_ids_needed.add(cur_after_id)

            poi_map = await self._load_poi_map_with_conn(conn, all_ids_needed)
            cur_dining = poi_map.get(cur_dining_id)
            cur_after = poi_map.get(cur_after_id) if cur_after_id else None
            if cur_dining is None:
                raise GatewayError(
                    code=ErrorCode.NO_MORE_SWAP_CANDIDATES.value,
                    message="当前方案候选数据已过期，请重新生成",
                    http_status=409,
                    retryable=False,
                )

            current_target_id = cur_dining_id if req.target == SwapTarget.DINING else cur_after_id
            blocked = exclude_set | blacklist_ids | ({current_target_id} if current_target_id else set())

            if req.target == SwapTarget.DINING:
                available_pois = _unique_pool_pois(candidate_ids, poi_map, blocked)
                valid_candidates = _filter_feasible_dining_swaps(
                    available_pois,
                    paired_after=cur_after,
                    blacklist_ids=blacklist_ids,
                    whitelist_ids=whitelist_ids,
                    constraints=constraints,
                )

                if not valid_candidates:
                    raise GatewayError(
                        code=ErrorCode.NO_MORE_SWAP_CANDIDATES.value,
                        message="候选池已无更多符合条件的正餐门店",
                        http_status=409,
                        retryable=False,
                    )
                new_dining, new_same_mall, new_walk_s = valid_candidates[0]
                new_after = cur_after
                remaining_count = len(valid_candidates) - 1
            else:
                available_pois = _unique_pool_pois(candidate_ids, poi_map, blocked)
                valid_after = filter_and_score_after_pois(
                    available_pois,
                    anchor_dining=cur_dining,
                    blacklist_ids=blacklist_ids,
                    whitelist_ids=whitelist_ids,
                    constraints=constraints,
                )
                if not valid_after:
                    raise GatewayError(
                        code=ErrorCode.NO_MORE_SWAP_CANDIDATES.value,
                        message="候选池已无更多符合条件的续摊门店",
                        http_status=409,
                        retryable=False,
                    )
                new_after, new_same_mall, new_walk_s = valid_after[0]
                new_dining = cur_dining
                remaining_count = len(valid_after) - 1

            member_commutes = _safe_json_loads(plan_row.get("member_commutes_json"), [])
            match_score, breakdown, reasons, total_cost, cost_complete, _, _ = (
                compute_score_breakdown_and_reasons(
                    dining=new_dining,
                    after=new_after,
                    member_commutes=member_commutes,
                    constraints=constraints,
                    whitelist_ids=whitelist_ids,
                    same_mall=new_same_mall,
                    walk_seconds=new_walk_s,
                )
            )

            now_iso = to_iso_utc(utc_now())
            await conn.execute(
                """
                UPDATE recommendation_plans
                   SET dining_poi_id = ?,
                       after_poi_id = ?,
                       same_mall_complex = ?,
                       walk_seconds_between = ?,
                       total_cost_estimate = ?,
                       cost_complete_flag = ?,
                       match_score = ?,
                       score_breakdown_json = ?,
                       explain_reasons_json = ?,
                       updated_at = ?
                 WHERE plan_id = ?;
                """,
                (
                    str(new_dining["poi_id"]),
                    str(new_after["poi_id"]) if new_after is not None else None,
                    1 if new_same_mall else 0,
                    new_walk_s,
                    total_cost,
                    1 if cost_complete else 0,
                    match_score,
                    json.dumps(breakdown, ensure_ascii=False),
                    json.dumps(reasons, ensure_ascii=False),
                    now_iso,
                    plan_id,
                ),
            )
            async with conn.execute(
                "SELECT * FROM recommendation_plans WHERE plan_id = ? LIMIT 1;",
                (plan_id,),
            ) as cursor:
                updated_plan_row = dict(await cursor.fetchone())
            async with conn.execute(
                "SELECT * FROM participant_expectations WHERE session_id = ? ORDER BY created_at ASC, id ASC;",
                (session_id,),
            ) as cursor:
                participant_rows = [dict(r) for r in await cursor.fetchall()]

            plan_model = self._build_plan_model_from_maps(
                updated_plan_row,
                poi_map,
                participant_rows,
                whitelist_ids,
                constraints,
                extra_exclude=exclude_set | {current_target_id} if current_target_id else exclude_set,
                blacklist_ids=blacklist_ids,
            )

        return SwapPlanResponse(
            plan=plan_model,
            remaining_candidates_count=max(0, remaining_count),
        )

    async def get_after_party_suggestions(
        self,
        session_row: dict[str, Any],
        req: AfterPartyRequest,
    ) -> AfterPartyResponse:
        """Pure-cache after-party lookup within 500m (rain) / 800m (clear); 0 Amap search calls."""
        if str(session_row["status"]) != SessionStatus.CONFIRMED.value:
            raise GatewayError(
                code=ErrorCode.SESSION_LOCKED.value,
                message="仅已定案进行中的聚会支持临时加场推荐",
                http_status=409,
                retryable=False,
            )

        session_id = str(session_row["session_id"])
        selected_plan_id = session_row.get("selected_plan_id")
        if not selected_plan_id:
            raise GatewayError(
                code=ErrorCode.PLAN_NOT_FOUND.value,
                message="未找到已定案的主方案",
                http_status=404,
                retryable=False,
            )

        async with self.db.connection() as conn:
            async with conn.execute(
                "SELECT dining_poi_id, after_poi_id FROM recommendation_plans WHERE plan_id = ? AND session_id = ? LIMIT 1;",
                (str(selected_plan_id), session_id),
            ) as cursor:
                plan_row = await cursor.fetchone()
            if plan_row is None:
                raise GatewayError(
                    code=ErrorCode.PLAN_NOT_FOUND.value,
                    message="未找到已定案的主方案",
                    http_status=404,
                    retryable=False,
                )
            anchor_id = str(plan_row["dining_poi_id"])
            current_after_id = str(plan_row["after_poi_id"]) if plan_row["after_poi_id"] else None
            async with conn.execute(
                "SELECT * FROM cached_poi_profiles WHERE poi_id = ? LIMIT 1;",
                (anchor_id,),
            ) as cursor:
                anchor_row = await cursor.fetchone()
            if anchor_row is None:
                raise GatewayError(
                    code=ErrorCode.PLAN_NOT_FOUND.value,
                    message="未找到定案正餐门店缓存信息",
                    http_status=404,
                    retryable=False,
                )
            anchor_poi = _poi_row_to_dict(dict(anchor_row))
            d_lat = float(anchor_poi["gcj02_lat"])
            d_lng = float(anchor_poi["gcj02_lng"])
            anchor_cpid = str(anchor_poi.get("indoor_cpid") or "").strip()
            lat_delta = 0.01
            lng_delta = 0.015

            if anchor_cpid:
                async with conn.execute(
                    """
                    SELECT *
                      FROM cached_poi_profiles
                     WHERE city = ?
                       AND category_group IN ('ENTERTAINMENT', 'LIGHT_SOCIAL')
                       AND (
                           (gcj02_lat BETWEEN ? AND ? AND gcj02_lng BETWEEN ? AND ?)
                           OR indoor_cpid = ?
                       );
                    """,
                    (
                        str(session_row["city"]),
                        d_lat - lat_delta,
                        d_lat + lat_delta,
                        d_lng - lng_delta,
                        d_lng + lng_delta,
                        anchor_cpid,
                    ),
                ) as cursor:
                    cached_rows = [dict(r) for r in await cursor.fetchall()]
            else:
                async with conn.execute(
                    """
                    SELECT *
                      FROM cached_poi_profiles
                     WHERE city = ?
                       AND category_group IN ('ENTERTAINMENT', 'LIGHT_SOCIAL')
                       AND gcj02_lat BETWEEN ? AND ?
                       AND gcj02_lng BETWEEN ? AND ?;
                    """,
                    (
                        str(session_row["city"]),
                        d_lat - lat_delta,
                        d_lat + lat_delta,
                        d_lng - lng_delta,
                        d_lng + lng_delta,
                    ),
                ) as cursor:
                    cached_rows = [dict(r) for r in await cursor.fetchall()]

        participant_rows = await load_participant_rows(self.db, session_id)
        active_hard_avoids: set[str] = set()
        for pr in participant_rows:
            if not bool(pr.get("is_active", 1)):
                continue
            for tag in _safe_json_loads(pr.get("hard_avoid_tags_json"), []):
                active_hard_avoids.add(str(tag))
        enforce_no_alcohol = "NO_ALCOHOL" in active_hard_avoids

        weather = parse_weather_snapshot(session_row.get("weather_snapshot_json"))
        weather_is_rainy = bool(weather.is_rainy_or_extreme) if weather is not None else False
        radius_meters = (
            DEFAULT_RAIN_MAX_WALK_METERS if weather_is_rainy else DEFAULT_CLEAR_MAX_WALK_METERS
        )

        blacklist_ids = set(req.blacklist_poi_ids) | {anchor_id}
        if current_after_id:
            blacklist_ids.add(current_after_id)
        whitelist_ids = set(req.whitelist_poi_ids)

        ranked: list[tuple[tuple[int, int, int, float], AfterPartyCandidate]] = []
        for row in cached_rows:
            poi = _poi_row_to_dict(row)
            pid = poi["poi_id"]
            if pid in blacklist_ids:
                continue
            if weather_is_rainy and poi["indoor_flag"] == IndoorFlag.OUTDOOR.value:
                continue
            if enforce_no_alcohol:
                effective_poi = poi
                if not poi.get("tag_source") and not poi.get("dietary_tags"):
                    tagged = rule_tag_poi(poi)
                    effective_poi = {**poi, "dietary_tags": tagged["dietary_tags"]}
                if not _poi_satisfies_hard_avoids(effective_poi, ["NO_ALCOHOL"], after_mode=True):
                    continue
            same_mall = is_same_mall_complex(anchor_poi, poi)
            straight_m = haversine_meters(d_lat, d_lng, poi["gcj02_lat"], poi["gcj02_lng"])
            if not same_mall and straight_m > float(radius_meters):
                continue
            walk_sec = estimate_walk_seconds(d_lat, d_lng, poi["gcj02_lat"], poi["gcj02_lng"])
            rating = float(poi["rating"]) if poi.get("rating") is not None else 0.0
            detail = PoiDetail.model_validate(to_poi_detail_dict(poi, whitelist_ids))
            sort_key = (
                1 if pid in whitelist_ids else 0,
                1 if same_mall else 0,
                -walk_sec,
                rating,
            )
            ranked.append(
                (
                    sort_key,
                    AfterPartyCandidate(
                        poi=detail,
                        same_mall_complex=same_mall,
                        walk_seconds=walk_sec,
                    ),
                )
            )

        ranked.sort(key=lambda item: item[0], reverse=True)
        return AfterPartyResponse(
            session_id=session_id,
            anchor_dining_name=anchor_poi["name"],
            cache_only=True,
            candidates=[item[1] for item in ranked[:5]],
        )

    # ------------------------------------------------------------------
    # Background job pipeline
    # ------------------------------------------------------------------

    async def _run_generation_job_guarded(
        self,
        *,
        job_id: str,
        session_row: dict[str, Any],
        active_rows: list[dict[str, Any]],
        whitelist_ids: set[str],
        blacklist_ids: set[str],
        relaxation_patch: dict[str, Any],
    ) -> None:
        try:
            async with self._semaphore:
                await asyncio.wait_for(
                    self._run_generation_job(
                        job_id=job_id,
                        session_row=session_row,
                        active_rows=active_rows,
                        whitelist_ids=whitelist_ids,
                        blacklist_ids=blacklist_ids,
                        relaxation_patch=relaxation_patch,
                    ),
                    timeout=_JOB_TIMEOUT_SECONDS,
                )
        except asyncio.CancelledError:
            await self._mark_job_failed(job_id, ErrorCode.INTERNAL_ERROR.value, "任务已取消", retryable=True)
            raise
        except asyncio.TimeoutError:
            await self._mark_job_failed(
                job_id,
                ErrorCode.EXTERNAL_UPSTREAM_ERROR.value,
                "方案生成超时，请稍后重试",
                retryable=True,
            )
        except GatewayError as exc:
            await self._mark_job_failed(job_id, exc.code, exc.message, retryable=exc.retryable)
        except Exception as exc:
            logger.exception("Generation job failed job_id=%s error=%s", job_id, type(exc).__name__)
            await self._mark_job_failed(
                job_id,
                ErrorCode.INTERNAL_ERROR.value,
                "方案生成服务异常，请稍后重试",
                retryable=True,
            )

    async def _update_job_progress(
        self,
        job_id: str,
        stage: JobStage,
        progress_percent: int,
        *,
        status: JobStatus = JobStatus.RUNNING,
        degradations: list[str] | None = None,
    ) -> None:
        now_iso = to_iso_utc(utc_now())
        async with self.db.immediate_transaction() as conn:
            if degradations is not None:
                await conn.execute(
                    """
                    UPDATE generation_jobs
                       SET status = ?,
                           stage = ?,
                           progress_percent = ?,
                           degradations_json = ?,
                           updated_at = ?
                     WHERE job_id = ?;
                    """,
                    (
                        status.value,
                        stage.value,
                        progress_percent,
                        json.dumps(sorted(set(degradations)), ensure_ascii=False),
                        now_iso,
                        job_id,
                    ),
                )
            else:
                await conn.execute(
                    """
                    UPDATE generation_jobs
                       SET status = ?,
                           stage = ?,
                           progress_percent = ?,
                           updated_at = ?
                     WHERE job_id = ?;
                    """,
                    (status.value, stage.value, progress_percent, now_iso, job_id),
                )

    async def _mark_job_failed(
        self,
        job_id: str,
        code: str,
        message: str,
        *,
        retryable: bool,
    ) -> None:
        now_iso = to_iso_utc(utc_now())
        payload = json.dumps(
            {
                "code": code if code in {e.value for e in ErrorCode} else ErrorCode.INTERNAL_ERROR.value,
                "message": message,
                "retryable": retryable,
            },
            ensure_ascii=False,
        )
        try:
            async with self.db.immediate_transaction() as conn:
                await conn.execute(
                    """
                    UPDATE generation_jobs
                       SET status = 'FAILED',
                           stage = 'DONE',
                           error_payload_json = ?,
                           updated_at = ?,
                           finished_at = ?
                     WHERE job_id = ?;
                    """,
                    (payload, now_iso, now_iso, job_id),
                )
        except Exception:
            logger.debug("Failed to persist FAILED status for job_id=%s", job_id)

    async def _run_generation_job(
        self,
        *,
        job_id: str,
        session_row: dict[str, Any],
        active_rows: list[dict[str, Any]],
        whitelist_ids: set[str],
        blacklist_ids: set[str],
        relaxation_patch: dict[str, Any],
    ) -> None:
        session_id = str(session_row["session_id"])
        city = str(session_row["city"])
        target_dt = parse_iso_datetime(session_row["target_time"])
        session_mode = str(session_row["mode"])
        participants = [_participant_row_to_domain(r) for r in active_rows]
        degradations: list[str] = []
        job_deadline = time.monotonic() + _JOB_TIMEOUT_SECONDS

        # Stage 1: CALC_HUB (20%)
        await self._update_job_progress(job_id, JobStage.CALC_HUB, 20)
        avg_lat = sum(p["origin_gcj02_lat"] for p in participants) / len(participants)
        avg_lng = sum(p["origin_gcj02_lng"] for p in participants) / len(participants)

        hub_raw_list = await self._fetch_candidate_hubs(city, avg_lat, avg_lng, degradations)
        stage1_budget = min(
            _STAGE1_BUDGET_SECONDS,
            max(0.0, job_deadline - time.monotonic() - _STAGE1_MIN_HEADROOM_SECONDS),
        )
        stage1_deadline = time.monotonic() + stage1_budget
        stage1_sem = asyncio.Semaphore(_STAGE1_CALL_CONCURRENCY)

        async def _evaluate_hub(
            idx: int,
            hub: dict[str, Any],
        ) -> tuple[int, dict[str, Any], list[str]]:
            commutes, hub_degs = await self._compute_member_commutes(
                city,
                participants,
                hub["gcj02_lat"],
                hub["gcj02_lng"],
                stage_deadline=stage1_deadline,
                call_semaphore=stage1_sem,
            )
            fairness_cost, max_min, avg_min, std_min = compute_fairness_metrics(commutes)
            summary = {
                "hub_id": hub["hub_id"],
                "hub_name": hub["hub_name"],
                "gcj02_lat": hub["gcj02_lat"],
                "gcj02_lng": hub["gcj02_lng"],
                "fairness_cost": fairness_cost,
                "max_commute_minutes": max_min,
                "avg_commute_minutes": avg_min,
                "commute_stddev_minutes": std_min,
                "member_commutes": commutes,
                "_order": idx,
            }
            return idx, summary, hub_degs

        hub_results_by_idx: dict[int, tuple[dict[str, Any], list[str]]] = {}
        hub_tasks = {
            asyncio.create_task(_evaluate_hub(idx, hub)): idx
            for idx, hub in enumerate(hub_raw_list)
        }
        pending_hubs: set[asyncio.Task[tuple[int, dict[str, Any], list[str]]]] = set(hub_tasks.keys())
        # Give inner per-call timeouts a brief grace window to settle and return partial results.
        outer_wait = max(0.0, stage1_deadline - time.monotonic()) + 0.5
        try:
            done_hubs, pending_hubs = await asyncio.wait(
                pending_hubs,
                timeout=outer_wait,
                return_when=asyncio.ALL_COMPLETED,
            )
            for finished in done_hubs:
                if finished.cancelled():
                    continue
                try:
                    idx, summary, hub_degs = finished.result()
                    hub_results_by_idx[idx] = (summary, hub_degs)
                except Exception as exc:
                    idx = hub_tasks[finished]
                    logger.warning(
                        "Stage 1 hub evaluation failed hub_idx=%d error=%s",
                        idx,
                        type(exc).__name__,
                    )
        finally:
            if pending_hubs:
                for task in pending_hubs:
                    task.cancel()
                await asyncio.gather(*pending_hubs, return_exceptions=True)

        # Merge results and degradations strictly in deterministic original hub order.
        hub_summaries: list[dict[str, Any]] = []
        for idx, hub in enumerate(hub_raw_list):
            if idx in hub_results_by_idx:
                summary, hub_degs = hub_results_by_idx[idx]
            else:
                fallback_commutes: list[dict[str, Any]] = []
                hub_degs = []
                has_transit = False
                for p in participants:
                    mode = str(p["travel_mode"]).upper()
                    est = estimate_commute(
                        origin_lat=p["origin_gcj02_lat"],
                        origin_lng=p["origin_gcj02_lng"],
                        dest_lat=hub["gcj02_lat"],
                        dest_lng=hub["gcj02_lng"],
                        travel_mode=mode,
                    )
                    if mode == TravelMode.TRANSIT.value:
                        has_transit = True
                    hub_degs.extend(est["degradations"])
                    fallback_commutes.append(
                        {
                            "participant_id": p["id"],
                            "nickname": p["nickname"],
                            "origin_name": p["origin_name"],
                            "travel_mode": mode,
                            "duration_minutes": est["duration_minutes"],
                            "distance_meters": est["distance_meters"],
                        }
                    )
                if has_transit:
                    hub_degs.insert(0, DegradationCode.AMAP_TRANSIT_UNAVAILABLE.value)
                fairness_cost, max_min, avg_min, std_min = compute_fairness_metrics(fallback_commutes)
                summary = {
                    "hub_id": hub["hub_id"],
                    "hub_name": hub["hub_name"],
                    "gcj02_lat": hub["gcj02_lat"],
                    "gcj02_lng": hub["gcj02_lng"],
                    "fairness_cost": fairness_cost,
                    "max_commute_minutes": max_min,
                    "avg_commute_minutes": avg_min,
                    "commute_stddev_minutes": std_min,
                    "member_commutes": fallback_commutes,
                    "_order": idx,
                }
            degradations.extend(hub_degs)
            hub_summaries.append(summary)

        hub_summaries.sort(key=lambda h: (h["fairness_cost"], h["_order"]))
        top_hubs = hub_summaries[:3]
        for h in top_hubs:
            h.pop("_order", None)

        # Stage 2: FETCH_WEATHER_AND_POI (50%)
        await self._update_job_progress(
            job_id,
            JobStage.FETCH_WEATHER_AND_POI,
            50,
            degradations=degradations,
        )
        weather_snapshot: dict[str, Any] | None = None
        now_dt = utc_now()
        delta_days = (target_dt - now_dt).total_seconds() / 86400.0
        override_mode = relaxation_patch.get("override_mode")
        pre_mode = str(override_mode) if override_mode in ("DINING_ONLY", "COMBO") else session_mode

        unique_gh5_hubs: dict[str, dict[str, Any]] = {}
        for hub in top_hubs:
            gh5 = encode_geohash(hub["gcj02_lat"], hub["gcj02_lng"], precision=5)
            unique_gh5_hubs.setdefault(gh5, hub)

        async def _fetch_weather() -> dict[str, Any] | None:
            if delta_days > 7.0 or delta_days < -1.0:
                degradations.append(DegradationCode.WEATHER_OUT_OF_7D_RANGE.value)
                return None
            snap, _, w_degs = await self.qweather.build_weather_snapshot(
                city=city,
                lat=top_hubs[0]["gcj02_lat"],
                lng=top_hubs[0]["gcj02_lng"],
            )
            degradations.extend(w_degs)
            if snap is not None:
                async with self.db.immediate_transaction() as conn:
                    await conn.execute(
                        "UPDATE party_sessions SET weather_snapshot_json = ?, updated_at = ? WHERE session_id = ?;",
                        (json.dumps(snap, ensure_ascii=False), to_iso_utc(utc_now()), session_id),
                    )
            return snap

        async def _fetch_gh5_pois(hub: dict[str, Any]) -> tuple[list[str], list[str]]:
            tasks = [
                self._fetch_hub_group_poi_ids(
                    city,
                    hub["gcj02_lat"],
                    hub["gcj02_lng"],
                    "DINING",
                    AMAP_TYPES_DINING,
                    radius=2500,
                    degradations=degradations,
                )
            ]
            if pre_mode == "COMBO":
                tasks.append(
                    self._fetch_hub_group_poi_ids(
                        city,
                        hub["gcj02_lat"],
                        hub["gcj02_lng"],
                        "ENTERTAINMENT",
                        AMAP_TYPES_ENTERTAINMENT,
                        radius=2000,
                        degradations=degradations,
                    )
                )
                # Always cache LIGHT_SOCIAL under the unified CLEAR types; Stage 4 vetoes OUTDOOR in rain.
                tasks.append(
                    self._fetch_hub_group_poi_ids(
                        city,
                        hub["gcj02_lat"],
                        hub["gcj02_lng"],
                        "LIGHT_SOCIAL",
                        AMAP_TYPES_LIGHT_SOCIAL_CLEAR,
                        radius=2000,
                        degradations=degradations,
                    )
                )
            fetched = await asyncio.gather(*tasks)
            dining_ids = fetched[0]
            after_ids = (
                list(dict.fromkeys([*fetched[1], *fetched[2]]))
                if pre_mode == "COMBO"
                else []
            )
            return dining_ids, after_ids

        gh5_keys = list(unique_gh5_hubs.keys())
        weather_snapshot, *gh5_results = await asyncio.gather(
            _fetch_weather(),
            *(_fetch_gh5_pois(unique_gh5_hubs[k]) for k in gh5_keys),
        )
        gh5_poi_ids: dict[str, tuple[list[str], list[str]]] = dict(zip(gh5_keys, gh5_results))

        weather_is_rainy = bool(weather_snapshot and weather_snapshot.get("is_rainy_or_extreme"))
        constraints = collect_active_constraints(
            participants,
            session_mode,
            weather_is_rainy,
            relaxation_patch,
        )

        hub_poi_ids: dict[str, tuple[list[str], list[str]]] = {}
        all_poi_ids: set[str] = set()
        for hub in top_hubs:
            gh5 = encode_geohash(hub["gcj02_lat"], hub["gcj02_lng"], precision=5)
            dining_ids, after_ids = gh5_poi_ids[gh5]
            hub_poi_ids[hub["hub_id"]] = (dining_ids, after_ids)
            all_poi_ids.update(dining_ids)
            all_poi_ids.update(after_ids)

        # Stage 3: AI_TAGGING (75%)
        await self._update_job_progress(
            job_id,
            JobStage.AI_TAGGING,
            75,
            degradations=degradations,
        )
        poi_map = await self._load_poi_map(all_poi_ids)
        remaining_stage_budget = min(
            _AI_TAG_STAGE_BUDGET_SECONDS,
            max(0.0, job_deadline - time.monotonic() - 2.0),
        )
        tag_degs = await self._ensure_poi_tags(
            poi_map,
            blacklist_ids=blacklist_ids,
            effective_budget_cap=int(constraints["effective_budget_cap"]),
            stage_budget_seconds=remaining_stage_budget,
        )
        degradations.extend(tag_degs)

        # Stage 4: RANKING (90%)
        await self._update_job_progress(
            job_id,
            JobStage.RANKING,
            90,
            degradations=degradations,
        )
        candidate_plans: list[dict[str, Any]] = []
        for hub in top_hubs:
            dining_ids, after_ids = hub_poi_ids[hub["hub_id"]]
            dining_pois = [poi_map[pid] for pid in dining_ids if pid in poi_map]
            after_pois = [poi_map[pid] for pid in after_ids if pid in poi_map]
            ranked, pool = score_and_rank_candidates(
                dining_pois=dining_pois,
                after_pois=after_pois,
                member_commutes=hub["member_commutes"],
                constraints=constraints,
                whitelist_ids=whitelist_ids,
                blacklist_ids=blacklist_ids,
                pool_limit=15,
            )
            if not ranked:
                continue
            for entry in ranked:
                candidate_plans.append(
                    {
                        "hub": hub,
                        "entry": entry,
                        "pool": pool,
                    }
                )

        # Pick Top 3 complementary plans inside the Top-3 fair hub safe domain (zero-weight)
        selected_plans = select_diverse_top_plans(candidate_plans, limit=3)
        for item in selected_plans:
            degradations.extend(item["entry"].get("degradations") or [])

        unique_degs = [d.value for d in _coerce_degradations(degradations)]
        constraints_blob = {
            "whitelist_poi_ids": sorted(whitelist_ids),
            "blacklist_poi_ids": sorted(blacklist_ids),
            "relaxation_patch": relaxation_patch,
            "constraints": constraints,
        }
        now_iso = to_iso_utc(utc_now())

        if not selected_plans:
            conflict = build_conflict_relaxations(
                active_participants=participants,
                session_mode=session_mode,
                weather_is_rainy=weather_is_rainy,
                budget_cap=int(constraints["effective_budget_cap"]),
                current_relaxation=relaxation_patch,
            )
            async with self.db.immediate_transaction() as conn:
                await conn.execute(
                    """
                    UPDATE generation_jobs
                       SET status = 'CONFLICT',
                           stage = 'DONE',
                           progress_percent = 100,
                           effective_constraints_json = ?,
                           candidate_hubs_json = ?,
                           degradations_json = ?,
                           conflict_payload_json = ?,
                           updated_at = ?,
                           finished_at = ?
                     WHERE job_id = ?;
                    """,
                    (
                        json.dumps(constraints_blob, ensure_ascii=False),
                        json.dumps(top_hubs, ensure_ascii=False),
                        json.dumps(unique_degs, ensure_ascii=False),
                        json.dumps(conflict, ensure_ascii=False),
                        now_iso,
                        now_iso,
                        job_id,
                    ),
                )
            return

        async with self.db.immediate_transaction() as conn:
            for rank, item in enumerate(selected_plans, start=1):
                hub = item["hub"]
                entry = item["entry"]
                pool = item["pool"]
                plan_id = f"plan_{uuid4().hex[:18]}"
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
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                    """,
                    (
                        plan_id,
                        session_id,
                        job_id,
                        str(hub["hub_id"]),
                        str(hub["hub_name"]),
                        float(hub["gcj02_lat"]),
                        float(hub["gcj02_lng"]),
                        rank,
                        str(entry["dining"]["poi_id"]),
                        str(entry["after"]["poi_id"]) if entry["after"] is not None else None,
                        1 if entry["same_mall_complex"] else 0,
                        entry["walk_seconds_between"],
                        json.dumps(hub["member_commutes"], ensure_ascii=False),
                        entry["total_cost_estimate"],
                        1 if entry["cost_complete_flag"] else 0,
                        int(entry["match_score"]),
                        json.dumps(entry["score_breakdown"], ensure_ascii=False),
                        json.dumps(entry["explain_reasons"], ensure_ascii=False),
                        json.dumps(pool, ensure_ascii=False),
                        now_iso,
                        now_iso,
                    ),
                )

            await conn.execute(
                """
                UPDATE generation_jobs
                   SET status = 'SUCCEEDED',
                       stage = 'DONE',
                       progress_percent = 100,
                       effective_constraints_json = ?,
                       candidate_hubs_json = ?,
                       degradations_json = ?,
                       updated_at = ?,
                       finished_at = ?
                 WHERE job_id = ?;
                """,
                (
                    json.dumps(constraints_blob, ensure_ascii=False),
                    json.dumps(top_hubs, ensure_ascii=False),
                    json.dumps(unique_degs, ensure_ascii=False),
                    now_iso,
                    now_iso,
                    job_id,
                ),
            )
            await conn.execute(
                """
                UPDATE party_sessions
                   SET status = 'GENERATED',
                       updated_at = ?
                 WHERE session_id = ?
                   AND status IN ('COLLECTING', 'GENERATED');
                """,
                (now_iso, session_id),
            )

    # ------------------------------------------------------------------
    # Upstream fetch + cache helpers
    # ------------------------------------------------------------------

    async def _fetch_candidate_hubs(
        self,
        city: str,
        avg_lat: float,
        avg_lng: float,
        degradations: list[str],
    ) -> list[dict[str, Any]]:
        gh5 = encode_geohash(avg_lat, avg_lng, precision=5)
        cache_key = f"{city.strip()}:{gh5}:HUB"
        cached = await self.db.get_hub_grid_cache(cache_key, allow_stale=False)
        hubs: list[dict[str, Any]] = []
        if cached.hit and isinstance(cached.value, list) and cached.value:
            if isinstance(cached.value[0], dict):
                for item in cached.value:
                    if isinstance(item, dict) and item.get("hub_id") and item.get("hub_name"):
                        hubs.append(
                            {
                                "hub_id": str(item["hub_id"]),
                                "hub_name": str(item["hub_name"]),
                                "gcj02_lat": float(item["gcj02_lat"]),
                                "gcj02_lng": float(item["gcj02_lng"]),
                            }
                        )
            else:
                hub_ids = [str(pid) for pid in cached.value]
                poi_map = await self._load_poi_map(set(hub_ids))
                for pid in hub_ids:
                    p = poi_map.get(pid)
                    if p is not None:
                        hubs.append(
                            {
                                "hub_id": str(p["poi_id"]),
                                "hub_name": str(p["name"]),
                                "gcj02_lat": float(p["gcj02_lat"]),
                                "gcj02_lng": float(p["gcj02_lng"]),
                            }
                        )
        else:
            try:
                raw_pois = await self.amap.search_around(
                    city=city,
                    gcj02_lat=avg_lat,
                    gcj02_lng=avg_lng,
                    types=AMAP_TYPES_HUB,
                    radius=4000,
                    page_size=20,
                )
            except GatewayError as exc:
                if exc.code == ErrorCode.AMAP_QUOTA_EXCEEDED.value:
                    degradations.append(DegradationCode.AMAP_QUOTA_CIRCUIT_OPEN.value)
                stale = await self.db.get_hub_grid_cache(cache_key, allow_stale=True)
                if stale.hit and isinstance(stale.value, list) and stale.value:
                    degradations.append(DegradationCode.STALE_CACHE_FALLBACK.value)
                    if isinstance(stale.value[0], dict):
                        hubs = [
                            {
                                "hub_id": str(item["hub_id"]),
                                "hub_name": str(item["hub_name"]),
                                "gcj02_lat": float(item["gcj02_lat"]),
                                "gcj02_lng": float(item["gcj02_lng"]),
                            }
                            for item in stale.value
                            if isinstance(item, dict) and item.get("hub_id") and item.get("hub_name")
                        ]
            else:
                # Never upsert hub POIs (060101|060102) into cached_poi_profiles as DINING.
                for p in raw_pois:
                    if p.get("poi_id") and p.get("name"):
                        hubs.append(
                            {
                                "hub_id": str(p["poi_id"]),
                                "hub_name": str(p["name"]),
                                "gcj02_lat": float(p["gcj02_lat"]),
                                "gcj02_lng": float(p["gcj02_lng"]),
                            }
                        )
                if hubs:
                    await self.db.set_hub_grid_cache(
                        cache_key,
                        self._dedupe_hubs(hubs, limit=5),  # type: ignore[arg-type]
                        ttl_seconds=_HUB_GRID_TTL_SECONDS,
                    )

        if not hubs:
            hubs.append(
                {
                    "hub_id": f"hub_center_{gh5}",
                    "hub_name": f"{city.removesuffix('市')}中心圈",
                    "gcj02_lat": avg_lat,
                    "gcj02_lng": avg_lng,
                }
            )
        return self._dedupe_hubs(hubs, limit=3)

    @staticmethod
    def _dedupe_hubs(hubs: list[dict[str, Any]], limit: int = 3) -> list[dict[str, Any]]:
        selected: list[dict[str, Any]] = []
        selected_gh6: set[str] = set()
        for hub in hubs:
            lat = float(hub["gcj02_lat"])
            lng = float(hub["gcj02_lng"])
            gh6 = encode_geohash(lat, lng, precision=6)
            if gh6 in selected_gh6:
                continue
            if any(
                haversine_meters(lat, lng, float(s["gcj02_lat"]), float(s["gcj02_lng"]))
                < _HUB_DEDUPE_DISTANCE_METERS
                for s in selected
            ):
                continue
            selected.append(hub)
            selected_gh6.add(gh6)
            if len(selected) >= limit:
                break
        return selected

    async def _fetch_hub_group_poi_ids(
        self,
        city: str,
        lat: float,
        lng: float,
        group_key: str,
        types: str,
        *,
        radius: int,
        degradations: list[str],
        persist_as_poi: bool = True,
    ) -> list[str]:
        gh5 = encode_geohash(lat, lng, precision=5)
        cache_key = f"{city.strip()}:{gh5}:{group_key}"
        cached = await self.db.get_hub_grid_cache(cache_key, allow_stale=False)
        if cached.hit and isinstance(cached.value, list):
            return [str(pid) for pid in cached.value]

        try:
            raw_pois = await self.amap.search_around(
                city=city,
                gcj02_lat=lat,
                gcj02_lng=lng,
                types=types,
                radius=radius,
                page_size=20,
            )
        except GatewayError as exc:
            if exc.code == ErrorCode.AMAP_QUOTA_EXCEEDED.value:
                degradations.append(DegradationCode.AMAP_QUOTA_CIRCUIT_OPEN.value)
            stale = await self.db.get_hub_grid_cache(cache_key, allow_stale=True)
            if stale.hit and isinstance(stale.value, list):
                degradations.append(DegradationCode.STALE_CACHE_FALLBACK.value)
                return [str(pid) for pid in stale.value]
            return []

        if not raw_pois:
            return []

        poi_ids = [str(p["poi_id"]) for p in raw_pois if p.get("poi_id")]
        if persist_as_poi:
            cat_group = group_key if group_key in ("DINING", "ENTERTAINMENT", "LIGHT_SOCIAL") else "DINING"
            await self._upsert_raw_pois(city, raw_pois, cat_group)
        await self.db.set_hub_grid_cache(cache_key, poi_ids, ttl_seconds=_HUB_GRID_TTL_SECONDS)
        return poi_ids

    async def _upsert_raw_pois(
        self,
        city: str,
        raw_pois: list[dict[str, Any]],
        fallback_category_group: str,
    ) -> None:
        """Upsert raw Amap POI fields WITHOUT wiping still-valid LLM tags."""
        now = utc_now()
        now_iso = to_iso_utc(now)
        raw_exp_iso = to_iso_utc(now + timedelta(days=self.settings.poi_cache_days))

        rows_to_upsert: list[tuple[Any, ...]] = []
        for p in raw_pois:
            poi_id = str(p.get("poi_id") or "").strip()
            if not poi_id:
                continue
            typecode = str(p.get("typecode") or "")
            cat_group = fallback_category_group or infer_category_group(typecode)
            rows_to_upsert.append(
                (
                    poi_id,
                    str(p.get("name") or ""),
                    city.strip(),
                    typecode,
                    cat_group,
                    float(p["gcj02_lat"]),
                    float(p["gcj02_lng"]),
                    p.get("business_area"),
                    str(p.get("address") or ""),
                    p.get("tel"),
                    float(p["rating"]) if p.get("rating") is not None else None,
                    int(p["avg_cost"]) if p.get("avg_cost") is not None else None,
                    json.dumps(list(p.get("photo_urls") or []), ensure_ascii=False),
                    p.get("opentime_raw"),
                    p.get("keytag"),
                    p.get("indoor_cpid"),
                    p.get("floor_display"),
                    now_iso,
                    raw_exp_iso,
                )
            )
        if not rows_to_upsert:
            return
        async with self.db.immediate_transaction() as conn:
            await conn.executemany(
                """
                INSERT INTO cached_poi_profiles (
                    poi_id, name, city, typecode, category_group,
                    gcj02_lat, gcj02_lng, business_area, address, tel,
                    rating, avg_cost, photo_urls_json, opentime_raw, keytag,
                    indoor_cpid, floor_display, raw_updated_at, raw_expires_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(poi_id) DO UPDATE SET
                    name = excluded.name,
                    city = excluded.city,
                    typecode = excluded.typecode,
                    category_group = excluded.category_group,
                    gcj02_lat = excluded.gcj02_lat,
                    gcj02_lng = excluded.gcj02_lng,
                    business_area = excluded.business_area,
                    address = excluded.address,
                    tel = excluded.tel,
                    rating = excluded.rating,
                    avg_cost = excluded.avg_cost,
                    photo_urls_json = excluded.photo_urls_json,
                    opentime_raw = excluded.opentime_raw,
                    keytag = excluded.keytag,
                    indoor_cpid = excluded.indoor_cpid,
                    floor_display = excluded.floor_display,
                    raw_updated_at = excluded.raw_updated_at,
                    raw_expires_at = excluded.raw_expires_at;
                """,
                rows_to_upsert,
            )

    async def _compute_member_commutes(
        self,
        city: str,
        participants: list[dict[str, Any]],
        hub_lat: float,
        hub_lng: float,
        *,
        stage_deadline: float | None = None,
        call_semaphore: asyncio.Semaphore | None = None,
    ) -> tuple[list[dict[str, Any]], list[str]]:
        dest_gh6 = encode_geohash(hub_lat, hub_lng, precision=6)
        degradations: list[str] = []
        results_by_id: dict[str, dict[str, Any]] = {}
        need_drive_measure: list[tuple[dict[str, Any], str]] = []
        need_walk_measure: list[tuple[dict[str, Any], str]] = []
        need_transit_measure: list[tuple[dict[str, Any], str]] = []

        for p in participants:
            mode = str(p["travel_mode"]).upper()
            orig_gh6 = encode_geohash(p["origin_gcj02_lat"], p["origin_gcj02_lng"], precision=6)
            cache_key = f"{orig_gh6}:{dest_gh6}:{mode}"
            cached = await self.db.get_commute_cache(cache_key, allow_stale=False)
            if cached.hit and isinstance(cached.value, dict):
                dur_s = max(60, int(cached.value["duration_seconds"]))
                results_by_id[p["id"]] = {
                    "participant_id": p["id"],
                    "nickname": p["nickname"],
                    "origin_name": p["origin_name"],
                    "travel_mode": mode,
                    "duration_minutes": max(1, int(round(dur_s / 60.0))),
                    "distance_meters": int(cached.value["distance_meters"]),
                }
                continue
            if mode == TravelMode.WALKING.value:
                need_walk_measure.append((p, orig_gh6))
            elif mode == TravelMode.TRANSIT.value:
                need_transit_measure.append((p, orig_gh6))
            else:
                need_drive_measure.append((p, orig_gh6))

        sem = call_semaphore or asyncio.Semaphore(_STAGE1_CALL_CONCURRENCY)
        deadline = stage_deadline if stage_deadline is not None else (time.monotonic() + _STAGE1_BUDGET_SECONDS)

        drive_map: dict[str, tuple[int, int]] = {}
        walk_map: dict[str, tuple[int, int]] = {}
        transit_map: dict[str, dict[str, Any] | None] = {}
        timed_out_transit_gh6s: set[str] = set()
        timed_out_drive = False
        timed_out_walk = False

        async def _run_distance(
            rep_gh6s: list[str],
            origins: list[tuple[float, float]],
            distance_type: int,
        ) -> tuple[str, dict[str, tuple[int, int]], bool]:
            label = "drive" if distance_type == 1 else "walk"
            if time.monotonic() >= deadline - 0.05:
                return label, {}, True
            try:
                async with sem:
                    remaining = deadline - time.monotonic()
                    if remaining <= 0.05:
                        return label, {}, True
                    per_timeout = min(_STAGE1_DISTANCE_TIMEOUT_SECONDS, remaining)
                    measured = await asyncio.wait_for(
                        self.amap.measure_distance(
                            origins=origins,
                            destination=(hub_lat, hub_lng),
                            distance_type=distance_type,
                        ),
                        timeout=per_timeout,
                    )
            except (asyncio.TimeoutError, TimeoutError):
                logger.warning("Stage 1 measure_distance timeout type=%d", distance_type)
                return label, {}, True
            except GatewayError:
                return label, {}, False
            out: dict[str, tuple[int, int]] = {}
            for row in measured:
                idx = int(row["origin_id"]) - 1
                if 0 <= idx < len(rep_gh6s):
                    out[rep_gh6s[idx]] = (
                        int(row["duration_seconds"]),
                        int(row["distance_meters"]),
                    )
            return label, out, False

        async def _run_transit(
            orig_gh6: str,
            rep: dict[str, Any],
        ) -> tuple[str, dict[str, Any] | None, bool]:
            if time.monotonic() >= deadline - 0.05:
                return orig_gh6, None, True
            try:
                async with sem:
                    remaining = deadline - time.monotonic()
                    if remaining <= 0.05:
                        return orig_gh6, None, True
                    per_timeout = min(_STAGE1_TRANSIT_TIMEOUT_SECONDS, remaining)
                    route = await asyncio.wait_for(
                        self.amap.plan_transit(
                            origin=(rep["origin_gcj02_lat"], rep["origin_gcj02_lng"]),
                            destination=(hub_lat, hub_lng),
                            city=city,
                        ),
                        timeout=per_timeout,
                    )
            except (asyncio.TimeoutError, TimeoutError):
                logger.warning("Stage 1 plan_transit timeout orig_gh6=%s", orig_gh6)
                return orig_gh6, None, True
            except GatewayError:
                return orig_gh6, None, True
            return orig_gh6, route, False

        pending_distance_tasks: dict[asyncio.Task[tuple[str, dict[str, tuple[int, int]], bool]], str] = {}
        pending_transit_tasks: dict[asyncio.Task[tuple[str, dict[str, Any] | None, bool]], str] = {}

        if need_drive_measure:
            drive_reps: dict[str, dict[str, Any]] = {}
            for p, orig_gh6 in need_drive_measure:
                drive_reps.setdefault(orig_gh6, p)
            rep_gh6s = list(drive_reps.keys())
            origins = [
                (drive_reps[gh]["origin_gcj02_lat"], drive_reps[gh]["origin_gcj02_lng"])
                for gh in rep_gh6s
            ]
            t = asyncio.create_task(_run_distance(rep_gh6s, origins, 1))
            pending_distance_tasks[t] = "drive"

        if need_walk_measure:
            walk_reps: dict[str, dict[str, Any]] = {}
            for p, orig_gh6 in need_walk_measure:
                walk_reps.setdefault(orig_gh6, p)
            rep_gh6s = list(walk_reps.keys())
            origins = [
                (walk_reps[gh]["origin_gcj02_lat"], walk_reps[gh]["origin_gcj02_lng"])
                for gh in rep_gh6s
            ]
            t = asyncio.create_task(_run_distance(rep_gh6s, origins, 3))
            pending_distance_tasks[t] = "walk"

        if need_transit_measure:
            transit_reps: dict[str, dict[str, Any]] = {}
            for p, orig_gh6 in need_transit_measure:
                transit_reps.setdefault(orig_gh6, p)
            for orig_gh6, rep in transit_reps.items():
                t = asyncio.create_task(_run_transit(orig_gh6, rep))
                pending_transit_tasks[t] = orig_gh6

        all_tasks: set[asyncio.Task[Any]] = set(pending_distance_tasks) | set(pending_transit_tasks)
        if all_tasks:
            wait_timeout = max(0.0, deadline - time.monotonic())
            done_tasks: set[asyncio.Task[Any]] = set()
            pending_tasks: set[asyncio.Task[Any]] = set(all_tasks)
            try:
                if wait_timeout > 0.0:
                    done_tasks, pending_tasks = await asyncio.wait(
                        all_tasks,
                        timeout=wait_timeout,
                        return_when=asyncio.ALL_COMPLETED,
                    )
            finally:
                if pending_tasks:
                    for task in pending_tasks:
                        task.cancel()
                    await asyncio.gather(*pending_tasks, return_exceptions=True)

            for task in done_tasks:
                if task.cancelled():
                    continue
                if task in pending_distance_tasks:
                    label, out, did_timeout = task.result()
                    if label == "drive":
                        drive_map = out
                        timed_out_drive = did_timeout
                    else:
                        walk_map = out
                        timed_out_walk = did_timeout
                elif task in pending_transit_tasks:
                    orig_gh6, route, did_fail = task.result()
                    transit_map[orig_gh6] = route
                    if did_fail:
                        timed_out_transit_gh6s.add(orig_gh6)

            for task in pending_tasks:
                if task in pending_distance_tasks:
                    if pending_distance_tasks[task] == "drive":
                        timed_out_drive = True
                    else:
                        timed_out_walk = True
                elif task in pending_transit_tasks:
                    timed_out_transit_gh6s.add(pending_transit_tasks[task])

        pending_cache: dict[str, dict[str, Any]] = {}
        for p, orig_gh6 in [*need_drive_measure, *need_walk_measure, *need_transit_measure]:
            pid = p["id"]
            mode = str(p["travel_mode"]).upper()
            drive_sec, drive_dist = drive_map.get(orig_gh6, (None, None))
            walk_sec, walk_dist = walk_map.get(orig_gh6, (None, None))
            transit_info = transit_map.get(orig_gh6) if mode == TravelMode.TRANSIT.value else None
            est = estimate_commute(
                origin_lat=p["origin_gcj02_lat"],
                origin_lng=p["origin_gcj02_lng"],
                dest_lat=hub_lat,
                dest_lng=hub_lng,
                travel_mode=mode,
                drive_sec=drive_sec,
                drive_dist_m=drive_dist,
                walk_sec=walk_sec,
                walk_dist_m=walk_dist,
                transit_info=transit_info,
            )
            is_transient_timeout = (
                (mode == TravelMode.TRANSIT.value and orig_gh6 in timed_out_transit_gh6s)
                or (mode == TravelMode.WALKING.value and timed_out_walk)
                or (mode in (TravelMode.DRIVING.value, TravelMode.TAXI.value) and timed_out_drive)
            )
            if mode == TravelMode.TRANSIT.value and orig_gh6 in timed_out_transit_gh6s:
                degradations.append(DegradationCode.AMAP_TRANSIT_UNAVAILABLE.value)
            degradations.extend(est["degradations"])
            if not is_transient_timeout:
                cache_key = f"{orig_gh6}:{dest_gh6}:{mode}"
                ttl = _COMMUTE_CACHE_TTL_TAXI if mode == TravelMode.TAXI.value else _COMMUTE_CACHE_TTL_DEFAULT
                pending_cache[cache_key] = {
                    "cache_key": cache_key,
                    "commute_mode": mode,
                    "duration_seconds": est["duration_seconds"],
                    "distance_meters": est["distance_meters"],
                    "estimate_cost_yuan": est["estimate_cost_yuan"],
                    "ttl_seconds": ttl,
                }
            results_by_id[pid] = {
                "participant_id": pid,
                "nickname": p["nickname"],
                "origin_name": p["origin_name"],
                "travel_mode": mode,
                "duration_minutes": est["duration_minutes"],
                "distance_meters": est["distance_meters"],
            }

        if pending_cache:
            await self.db.set_commute_cache_batch(list(pending_cache.values()))

        ordered = [results_by_id[p["id"]] for p in participants if p["id"] in results_by_id]
        return ordered, degradations

    async def _ensure_poi_tags(
        self,
        poi_map: dict[str, dict[str, Any]],
        *,
        blacklist_ids: set[str] | None = None,
        effective_budget_cap: int | None = None,
        stage_budget_seconds: float | None = None,
    ) -> list[str]:
        """Tag untagged/expired POIs; bypass LLM for after-party & filtered DINING POIs."""
        stage_start = time.monotonic()
        now = utc_now()
        blocked = blacklist_ids or set()
        rule_only: list[dict[str, Any]] = []
        llm_candidates: list[dict[str, Any]] = []

        for poi in poi_map.values():
            source = poi.get("tag_source")
            exp_raw = poi.get("ai_expires_at")
            if source == TagSource.LLM.value and exp_raw:
                try:
                    if parse_iso_datetime(exp_raw) > now:
                        # Valid 30-day LLM tag — strictly preserve!
                        continue
                except (TypeError, ValueError):
                    pass

            pid = str(poi["poi_id"])
            category_group = str(poi.get("category_group") or "")
            if category_group in ("ENTERTAINMENT", "LIGHT_SOCIAL"):
                rule_only.append(poi)
                continue

            avg_cost = poi.get("avg_cost")
            is_over_budget = (
                effective_budget_cap is not None
                and isinstance(avg_cost, (int, float))
                and avg_cost > 0
                and avg_cost > effective_budget_cap
            )
            is_fast_food = not rule_tag_poi(poi)["is_group_friendly"]
            if pid in blocked or is_over_budget or is_fast_food:
                rule_only.append(poi)
                continue

            llm_candidates.append(poi)

        degradations: list[str] = []
        if not llm_candidates:
            if rule_only:
                await self._persist_rule_fallback_tags(rule_only, poi_map=poi_map)
            elapsed_ms = int((time.monotonic() - stage_start) * 1000)
            logger.info(
                "Stage 3 AI_TAGGING elapsed_ms=%d total=%d rule_only=%d llm_candidates=0 batches=0 llm_tagged=0 rule_fallback=0 reason=none",
                elapsed_ms,
                len(poi_map),
                len(rule_only),
            )
            return degradations

        if not self.deepseek.is_configured:
            await self._persist_rule_fallback_tags([*rule_only, *llm_candidates], poi_map=poi_map)
            degradations.append(DegradationCode.LLM_UNAVAILABLE_FALLBACK_RULES.value)
            elapsed_ms = int((time.monotonic() - stage_start) * 1000)
            logger.warning(
                "Stage 3 AI_TAGGING elapsed_ms=%d total=%d rule_only=%d llm_candidates=%d batches=0 llm_tagged=0 rule_fallback=%d reason=LLM_NOT_CONFIGURED",
                elapsed_ms,
                len(poi_map),
                len(rule_only),
                len(llm_candidates),
                len(llm_candidates),
            )
            return degradations

        budget = (
            float(stage_budget_seconds)
            if stage_budget_seconds is not None
            else _AI_TAG_STAGE_BUDGET_SECONDS
        )
        deadline = stage_start + max(0.0, budget)
        batches = [
            llm_candidates[i : i + _LLM_TAG_BATCH_SIZE]
            for i in range(0, len(llm_candidates), _LLM_TAG_BATCH_SIZE)
        ]
        sem = asyncio.Semaphore(_LLM_TAG_CONCURRENCY)
        abort_event = asyncio.Event()
        abort_reason: str | None = None
        llm_updates: dict[str, dict[str, Any]] = {}
        fallback_from_llm: list[dict[str, Any]] = []
        completed_batch_indices: set[int] = set()

        async def _run_batch(
            batch_idx: int,
            batch: list[dict[str, Any]],
        ) -> tuple[int, dict[str, dict[str, Any]], list[dict[str, Any]], str | None]:
            if abort_event.is_set():
                return batch_idx, {}, list(batch), None
            async with sem:
                if abort_event.is_set():
                    return batch_idx, {}, list(batch), None
                remaining = deadline - time.monotonic()
                if remaining <= 0.2:
                    abort_event.set()
                    return batch_idx, {}, list(batch), "STAGE_BUDGET_EXPIRED"
                per_batch_timeout = min(_LLM_TAG_TIMEOUT_SECONDS, remaining)
                allowed_ids = {str(p["poi_id"]) for p in batch}
                compact_input = [
                    {
                        "poi_id": p["poi_id"],
                        "name": p["name"],
                        "typecode": p["typecode"],
                        "category_group": p["category_group"],
                        "keytag": p.get("keytag"),
                        "avg_cost": p.get("avg_cost"),
                        "rating": p.get("rating"),
                        "opentime_raw": p.get("opentime_raw"),
                        "indoor_cpid": p.get("indoor_cpid"),
                    }
                    for p in batch
                ]
                try:
                    parsed = await self.deepseek.chat_json(
                        system_prompt=_AI_TAG_SYSTEM_PROMPT,
                        user_prompt=json.dumps({"pois": compact_input}, ensure_ascii=False),
                        timeout=per_batch_timeout,
                        max_tokens=_LLM_TAG_MAX_TOKENS,
                    )
                except asyncio.CancelledError:
                    raise
                except Exception as exc:
                    logger.warning(
                        "Stage 3 LLM batch=%d failed error=%s",
                        batch_idx,
                        type(exc).__name__,
                    )
                    abort_event.set()
                    return batch_idx, {}, list(batch), f"BATCH_ERROR:{type(exc).__name__}"

                if not isinstance(parsed, dict) or not isinstance(parsed.get("tags"), list):
                    abort_event.set()
                    return batch_idx, {}, list(batch), "BATCH_FAILED_OR_TIMEOUT"

                batch_updates: dict[str, dict[str, Any]] = {}
                for entry in parsed["tags"]:
                    if not isinstance(entry, dict):
                        continue
                    pid = str(entry.get("poi_id") or "").strip()
                    # Anti-hallucination: reject any poi_id not present in the real Amap input batch
                    if pid not in allowed_ids:
                        continue
                    is_gf = bool(entry.get("is_group_friendly", True))
                    dietary = sorted(
                        {
                            str(t)
                            for t in (entry.get("dietary_tags") or [])
                            if str(t) in _VALID_DIETARY_TAGS
                        }
                    )
                    vibes = sorted(
                        {
                            str(t)
                            for t in (entry.get("vibe_tags") or [])
                            if str(t) in _VALID_VIBE_TAGS
                        }
                    )
                    indoor_raw = str(entry.get("indoor_flag") or "UNKNOWN").upper()
                    indoor = indoor_raw if indoor_raw in _VALID_INDOOR_FLAGS else "UNKNOWN"
                    batch_updates[pid] = {
                        "is_group_friendly": is_gf,
                        "dietary_tags": dietary,
                        "vibe_tags": vibes,
                        "indoor_flag": indoor,
                    }

                missing = [p for p in batch if str(p["poi_id"]) not in batch_updates]
                return batch_idx, batch_updates, missing, None

        tasks = [
            asyncio.create_task(_run_batch(idx, batch))
            for idx, batch in enumerate(batches)
        ]
        pending: set[asyncio.Task[Any]] = set(tasks)
        try:
            while pending:
                remaining = deadline - time.monotonic()
                if remaining <= 0.0:
                    abort_reason = "STAGE_BUDGET_EXPIRED"
                    abort_event.set()
                    break
                done, pending = await asyncio.wait(
                    pending,
                    timeout=remaining,
                    return_when=asyncio.FIRST_COMPLETED,
                )
                if not done:
                    abort_reason = "STAGE_BUDGET_EXPIRED"
                    abort_event.set()
                    break
                for finished in done:
                    batch_idx, batch_updates, missing, batch_reason = finished.result()
                    completed_batch_indices.add(batch_idx)
                    llm_updates.update(batch_updates)
                    fallback_from_llm.extend(missing)
                    if batch_reason is not None and abort_reason is None:
                        abort_reason = batch_reason
                if abort_reason is not None:
                    abort_event.set()
                    break
        finally:
            if pending:
                for task in pending:
                    task.cancel()
                await asyncio.gather(*pending, return_exceptions=True)

        for idx, batch in enumerate(batches):
            if idx not in completed_batch_indices:
                fallback_from_llm.extend(batch)

        llm_exp_iso = to_iso_utc(now + timedelta(days=self.settings.ai_tag_cache_days))
        now_iso = to_iso_utc(now)
        if llm_updates:
            await self._persist_llm_tags(llm_updates, now_iso=now_iso, llm_exp_iso=llm_exp_iso, poi_map=poi_map)

        # Dedupe fallback list while preserving order
        seen_fb: set[str] = set()
        combined_fallback: list[dict[str, Any]] = []
        for p in [*rule_only, *fallback_from_llm]:
            pid = str(p["poi_id"])
            if pid not in seen_fb and pid not in llm_updates:
                seen_fb.add(pid)
                combined_fallback.append(p)
        if combined_fallback:
            await self._persist_rule_fallback_tags(combined_fallback, poi_map=poi_map)

        if abort_reason is not None or fallback_from_llm:
            degradations.append(DegradationCode.LLM_UNAVAILABLE_FALLBACK_RULES.value)

        elapsed_ms = int((time.monotonic() - stage_start) * 1000)
        log_fn = logger.warning if (abort_reason or fallback_from_llm) else logger.info
        log_fn(
            "Stage 3 AI_TAGGING elapsed_ms=%d total=%d rule_only=%d llm_candidates=%d batches=%d llm_tagged=%d rule_fallback=%d reason=%s",
            elapsed_ms,
            len(poi_map),
            len(rule_only),
            len(llm_candidates),
            len(batches),
            len(llm_updates),
            len(fallback_from_llm),
            abort_reason or ("PARTIAL_MISSING" if fallback_from_llm else "none"),
        )
        return degradations

    async def _persist_llm_tags(
        self,
        llm_updates: dict[str, dict[str, Any]],
        *,
        now_iso: str,
        llm_exp_iso: str,
        poi_map: dict[str, dict[str, Any]] | None = None,
    ) -> None:
        rows: list[tuple[Any, ...]] = []
        for pid, data in llm_updates.items():
            rows.append(
                (
                    1 if data["is_group_friendly"] else 0,
                    json.dumps(data["dietary_tags"], ensure_ascii=False),
                    json.dumps(data["vibe_tags"], ensure_ascii=False),
                    data["indoor_flag"],
                    now_iso,
                    llm_exp_iso,
                    pid,
                )
            )
            if poi_map is not None and pid in poi_map:
                poi_map[pid]["is_group_friendly"] = bool(data["is_group_friendly"])
                poi_map[pid]["dietary_tags"] = list(data["dietary_tags"])
                poi_map[pid]["vibe_tags"] = list(data["vibe_tags"])
                poi_map[pid]["indoor_flag"] = str(data["indoor_flag"])
                poi_map[pid]["tag_source"] = TagSource.LLM.value
                poi_map[pid]["ai_tagged_at"] = now_iso
                poi_map[pid]["ai_expires_at"] = llm_exp_iso
        async with self.db.immediate_transaction() as conn:
            await conn.executemany(
                """
                UPDATE cached_poi_profiles
                   SET is_group_friendly = ?,
                       dietary_tags_json = ?,
                       vibe_tags_json = ?,
                       indoor_flag = ?,
                       tag_source = 'LLM',
                       ai_tagged_at = ?,
                       ai_expires_at = ?
                 WHERE poi_id = ?;
                """,
                rows,
            )

    async def _persist_rule_fallback_tags(
        self,
        pois: list[dict[str, Any]],
        *,
        poi_map: dict[str, dict[str, Any]] | None = None,
    ) -> None:
        """Persist deterministic rule tags with ai_expires_at=NULL (never 30d cached)."""
        now_iso = to_iso_utc(utc_now())
        rows: list[tuple[Any, ...]] = []
        for p in pois:
            pid = str(p["poi_id"])
            tagged = rule_tag_poi(p)
            rows.append(
                (
                    1 if tagged["is_group_friendly"] else 0,
                    json.dumps(tagged["dietary_tags"], ensure_ascii=False),
                    json.dumps(tagged["vibe_tags"], ensure_ascii=False),
                    tagged["indoor_flag"],
                    now_iso,
                    pid,
                    now_iso,
                )
            )
            if poi_map is not None and pid in poi_map:
                poi_map[pid]["is_group_friendly"] = bool(tagged["is_group_friendly"])
                poi_map[pid]["dietary_tags"] = list(tagged["dietary_tags"])
                poi_map[pid]["vibe_tags"] = list(tagged["vibe_tags"])
                poi_map[pid]["indoor_flag"] = str(tagged["indoor_flag"])
                poi_map[pid]["tag_source"] = TagSource.RULE_FALLBACK.value
                poi_map[pid]["ai_tagged_at"] = now_iso
                poi_map[pid]["ai_expires_at"] = None
        if not rows:
            return
        async with self.db.immediate_transaction() as conn:
            await conn.executemany(
                """
                UPDATE cached_poi_profiles
                   SET is_group_friendly = ?,
                       dietary_tags_json = ?,
                       vibe_tags_json = ?,
                       indoor_flag = ?,
                       tag_source = 'RULE_FALLBACK',
                       ai_tagged_at = ?,
                       ai_expires_at = NULL
                 WHERE poi_id = ?
                   AND NOT (tag_source = 'LLM' AND ai_expires_at IS NOT NULL AND ai_expires_at > ?);
                """,
                rows,
            )

    # ------------------------------------------------------------------
    # Serialization helpers
    # ------------------------------------------------------------------

    async def _load_poi_map_with_conn(
        self,
        conn: Any,
        poi_ids: set[str],
    ) -> dict[str, dict[str, Any]]:
        if not poi_ids:
            return {}
        id_list = list(poi_ids)
        placeholders = ",".join("?" for _ in id_list)
        async with conn.execute(
            f"SELECT * FROM cached_poi_profiles WHERE poi_id IN ({placeholders});",
            id_list,
        ) as cursor:
            rows = await cursor.fetchall()
        return {str(r["poi_id"]): _poi_row_to_dict(dict(r)) for r in rows}

    async def _load_poi_map(self, poi_ids: set[str]) -> dict[str, dict[str, Any]]:
        async with self.db.connection() as conn:
            return await self._load_poi_map_with_conn(conn, poi_ids)

    def _build_plan_model_from_maps(
        self,
        plan_row: dict[str, Any],
        poi_map: dict[str, dict[str, Any]],
        participant_rows: list[dict[str, Any]],
        whitelist_ids: set[str],
        constraints: dict[str, Any],
        *,
        extra_exclude: set[str] | None = None,
        blacklist_ids: set[str] | None = None,
    ) -> RecommendationPlan:
        d_id = str(plan_row["dining_poi_id"])
        a_id = str(plan_row["after_poi_id"]) if plan_row.get("after_poi_id") else None
        dining = poi_map[d_id]
        after = poi_map.get(a_id) if a_id else None
        pool = _safe_json_loads(plan_row.get("candidate_pool_json"), {})
        excl = set(extra_exclude or ())
        bl = set(blacklist_ids or ())
        base_constraints = collect_active_constraints(
            [],
            "COMBO" if after is not None else "DINING_ONLY",
            bool(constraints.get("weather_is_rainy", False)),
        )
        eff_constraints = {**base_constraints, **constraints} if constraints else base_constraints

        dining_blocked = excl | bl | {d_id}
        dining_pool_pois = _unique_pool_pois(pool.get("dining_ids") or [], poi_map, dining_blocked)
        dining_remaining = len(
            _filter_feasible_dining_swaps(
                dining_pool_pois,
                paired_after=after,
                blacklist_ids=bl,
                whitelist_ids=whitelist_ids,
                constraints=eff_constraints,
            )
        )
        if after is not None and a_id is not None:
            after_blocked = excl | bl | {a_id}
            after_pool_pois = _unique_pool_pois(pool.get("after_ids") or [], poi_map, after_blocked)
            after_remaining = len(
                filter_and_score_after_pois(
                    after_pool_pois,
                    anchor_dining=dining,
                    blacklist_ids=bl,
                    whitelist_ids=whitelist_ids,
                    constraints=eff_constraints,
                )
            )
        else:
            after_remaining = 0

        budget_cap = int(eff_constraints.get("effective_budget_cap") or 120)
        d_cost = dining.get("avg_cost")
        a_cost = after.get("avg_cost") if after is not None else None
        d_ok = isinstance(d_cost, (int, float)) and d_cost > 0
        a_ok = isinstance(a_cost, (int, float)) and a_cost > 0
        if after is None:
            total_cost_display = (
                f"人均约 ¥{int(d_cost)}（守住最低预算 ¥{budget_cap}）" if d_ok else "人均待定"
            )
        elif d_ok and a_ok:
            total_cost_display = f"人均约 ¥{int(d_cost) + int(a_cost)}（正餐 ¥{int(d_cost)} + 续摊 ¥{int(a_cost)}）"
        elif d_ok:
            total_cost_display = f"正餐 ¥{int(d_cost)} + 续摊人均待定"
        elif a_ok:
            total_cost_display = f"正餐人均待定 + 续摊 ¥{int(a_cost)}"
        else:
            total_cost_display = "正餐与续摊均人均待定"

        commutes_raw = _safe_json_loads(plan_row.get("member_commutes_json"), [])
        commutes = [MemberCommute.model_validate(c) for c in commutes_raw]
        breakdown = ScoreBreakdown.model_validate(
            _safe_json_loads(plan_row.get("score_breakdown_json"), {})
        )
        reasons = [str(r) for r in _safe_json_loads(plan_row.get("explain_reasons_json"), [])]
        carpool_hints = compute_carpool_hints(
            participant_rows,
            float(plan_row["hub_gcj02_lat"]),
            float(plan_row["hub_gcj02_lng"]),
        )

        return RecommendationPlan(
            plan_id=str(plan_row["plan_id"]),
            session_id=str(plan_row["session_id"]),
            hub_id=str(plan_row["hub_id"]),
            hub_name=str(plan_row["hub_name"]),
            hub_gcj02_lat=float(plan_row["hub_gcj02_lat"]),
            hub_gcj02_lng=float(plan_row["hub_gcj02_lng"]),
            rank_order=int(plan_row["rank_order"]),
            dining_poi=PoiDetail.model_validate(to_poi_detail_dict(dining, whitelist_ids)),
            after_poi=PoiDetail.model_validate(to_poi_detail_dict(after, whitelist_ids))
            if after is not None
            else None,
            same_mall_complex=bool(plan_row.get("same_mall_complex")),
            walk_seconds_between=int(plan_row["walk_seconds_between"])
            if plan_row.get("walk_seconds_between") is not None
            else None,
            member_commutes=commutes,
            total_cost_estimate=int(plan_row["total_cost_estimate"])
            if plan_row.get("total_cost_estimate") is not None
            else None,
            cost_complete_flag=bool(plan_row.get("cost_complete_flag")),
            total_cost_display=total_cost_display,
            match_score=int(plan_row["match_score"]),
            score_breakdown=breakdown,
            explain_reasons=reasons,
            carpool_hints=carpool_hints,
            dining_swap_remaining=max(0, dining_remaining),
            after_swap_remaining=max(0, after_remaining),
        )

    async def _hydrate_plan_model(
        self,
        plan_row: dict[str, Any],
        participant_rows: list[dict[str, Any]],
        whitelist_ids: set[str],
        constraints: dict[str, Any] | None = None,
        blacklist_ids: set[str] | None = None,
    ) -> RecommendationPlan:
        needed = {str(plan_row["dining_poi_id"])}
        if plan_row.get("after_poi_id"):
            needed.add(str(plan_row["after_poi_id"]))
        pool = _safe_json_loads(plan_row.get("candidate_pool_json"), {})
        for cid in pool.get("dining_ids") or []:
            needed.add(str(cid))
        for cid in pool.get("after_ids") or []:
            needed.add(str(cid))
        poi_map = await self._load_poi_map(needed)
        return self._build_plan_model_from_maps(
            plan_row,
            poi_map,
            participant_rows,
            whitelist_ids,
            constraints or {},
            blacklist_ids=blacklist_ids,
        )

    async def _build_plans_bundle(
        self,
        session_row: dict[str, Any],
        job_row: dict[str, Any],
    ) -> PlansResultBundle:
        session_id = str(session_row["session_id"])
        job_id = str(job_row["job_id"])
        async with self.db.connection() as conn:
            async with conn.execute(
                """
                SELECT *
                  FROM recommendation_plans
                 WHERE session_id = ? AND job_id = ?
                 ORDER BY rank_order ASC;
                """,
                (session_id, job_id),
            ) as cursor:
                plan_rows = [dict(r) for r in await cursor.fetchall()]

        participant_rows = await load_participant_rows(self.db, session_id)
        constraints_blob = _safe_json_loads(job_row.get("effective_constraints_json"), {})
        whitelist_ids = set(constraints_blob.get("whitelist_poi_ids") or [])
        blacklist_ids = set(constraints_blob.get("blacklist_poi_ids") or [])
        constraints = constraints_blob.get("constraints") or {}

        needed: set[str] = set()
        for pr in plan_rows:
            needed.add(str(pr["dining_poi_id"]))
            if pr.get("after_poi_id"):
                needed.add(str(pr["after_poi_id"]))
            pool = _safe_json_loads(pr.get("candidate_pool_json"), {})
            for cid in pool.get("dining_ids") or []:
                needed.add(str(cid))
            for cid in pool.get("after_ids") or []:
                needed.add(str(cid))
        poi_map = await self._load_poi_map(needed)

        plans = [
            self._build_plan_model_from_maps(
                pr,
                poi_map,
                participant_rows,
                whitelist_ids,
                constraints,
                blacklist_ids=blacklist_ids,
            )
            for pr in plan_rows
        ]
        hubs_raw = _safe_json_loads(job_row.get("candidate_hubs_json"), [])
        candidate_hubs = [HubCandidateSummary.model_validate(h) for h in hubs_raw[:3]]
        degs = _coerce_degradations(_safe_json_loads(job_row.get("degradations_json"), []))
        weather_snapshot = parse_weather_snapshot(session_row.get("weather_snapshot_json"))

        snap_ver = int(job_row["planning_version_snapshot"])
        cur_ver = int(session_row["planning_version"])
        return PlansResultBundle(
            session_id=session_id,
            job_id=job_id,
            planning_version_snapshot=snap_ver,
            current_planning_version=cur_ver,
            is_stale=(snap_ver != cur_ver),
            weather_snapshot=weather_snapshot,
            candidate_hubs=candidate_hubs,
            plans=plans,
            degradations=degs,
        )

    async def _serialize_job_row(
        self,
        session_row: dict[str, Any],
        job_row: dict[str, Any],
    ) -> GenerationJobResponse:
        status = JobStatus(str(job_row["status"]))
        stage = JobStage(str(job_row["stage"]))
        degs = _coerce_degradations(_safe_json_loads(job_row.get("degradations_json"), []))

        result_bundle: PlansResultBundle | None = None
        conflict_payload: ConflictPayload | None = None
        error_detail: ErrorDetail | None = None

        if status == JobStatus.SUCCEEDED:
            result_bundle = await self._build_plans_bundle(session_row, job_row)
        elif status == JobStatus.CONFLICT:
            raw_conflict = _safe_json_loads(job_row.get("conflict_payload_json"), None)
            if raw_conflict:
                conflict_payload = ConflictPayload.model_validate(raw_conflict)
        elif status == JobStatus.FAILED:
            raw_err = _safe_json_loads(job_row.get("error_payload_json"), None)
            if raw_err:
                code_str = str(raw_err.get("code") or ErrorCode.INTERNAL_ERROR.value)
                error_code = (
                    ErrorCode(code_str)
                    if code_str in {e.value for e in ErrorCode}
                    else ErrorCode.INTERNAL_ERROR
                )
                error_detail = ErrorDetail(
                    code=error_code,
                    message=str(raw_err.get("message") or "生成失败"),
                    retryable=bool(raw_err.get("retryable", True)),
                    details=raw_err.get("details"),
                    request_id=str(job_row["job_id"]),
                )

        poll_after_ms = 1000 if status in (JobStatus.QUEUED, JobStatus.RUNNING) else 1000
        return GenerationJobResponse(
            job_id=str(job_row["job_id"]),
            session_id=str(job_row["session_id"]),
            status=status,
            stage=stage,
            stage_message=_STAGE_MESSAGES.get(stage),
            progress_percent=int(job_row["progress_percent"]),
            planning_version_snapshot=int(job_row["planning_version_snapshot"]),
            poll_after_ms=poll_after_ms,
            degradations=degs,
            result=result_bundle,
            conflict=conflict_payload,
            error=error_detail,
            created_at=parse_iso_datetime(job_row["created_at"]),
            updated_at=parse_iso_datetime(job_row["updated_at"]),
            finished_at=parse_iso_datetime(job_row["finished_at"])
            if job_row.get("finished_at")
            else None,
        )
