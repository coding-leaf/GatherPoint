"""LangGraph-backed AI assistant service with 4-layer prefix-cache-friendly ReAct engine.

Safety invariants:
- ``StateGraph`` compiles statelessly without ``AsyncSqliteSaver``; conversation memory lives
  solely in ``CheckpointStore`` (``assistant_threads`` / ``assistant_messages``) to avoid dead
  WAL write amplification (``delete_thread_for_device`` and ``purge_expired_threads`` retain
  backward-compatible cleanup of legacy ``checkpoints`` / ``writes`` tables).
- Raw image bytes and base64 data URLs NEVER enter LangGraph state or SQLite checkpoints;
  per-request transient image data stays strictly in ``_TurnRuntime`` (ContextVar) and is
  cleaned up only AFTER ``graph_task`` has exited.
- All read-only tools strictly avoid DB writes; gathering creation/modification is emitted
  only as a Human-in-the-Loop ``AiSessionDraftCard`` (``requires_user_confirmation=True``)
  via the terminal ``emit_draft_terminal`` node (zero extra LLM round-trip).
"""

from __future__ import annotations

import asyncio
import base64
import json
import logging
import time
from collections.abc import AsyncIterator
from contextvars import ContextVar
from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone
from typing import Any, TypedDict
from uuid import uuid4

from langgraph.graph import END, START, StateGraph

from app.agent.tools import (
    OPENAI_ASSISTANT_TOOLS,
    analyze_chat_screenshot,
    analyze_menu_image,
    build_session_draft_card,
    read_session_readonly,
    tool_compare_commute,
    tool_fetch_weather,
    tool_search_real_pois,
)
from app.config import Settings
from app.db.checkpoint import CheckpointStore
from app.db.database import Database
from app.gateways import GatewayError
from app.gateways.amap import AmapGateway
from app.gateways.deepseek import DeepSeekGateway
from app.gateways.holiday import get_holiday_status, get_upcoming_14d_windows
from app.gateways.qweather import QWeatherGateway
from app.schemas.foundation import DegradationCode, ErrorCode, ErrorDetail
from app.schemas.party import (
    HardAvoidTag,
    ParticipantDraft,
    PoiDetail,
    SessionMode,
    TimeSlot,
)
from app.schemas.travel_ai import (
    AiCommuteCardEventData,
    AiCommuteCardStreamEvent,
    AiCommuteOptionItem,
    AiDegradationEventData,
    AiDegradationStreamEvent,
    AiDoneEventData,
    AiDoneStreamEvent,
    AiErrorStreamEvent,
    AiMetaEventData,
    AiMetaStreamEvent,
    AiPoiCardsEventData,
    AiPoiCardsStreamEvent,
    AiSessionDraftCard,
    AiSessionDraftStreamEvent,
    AiStepDoneEventData,
    AiStepDoneStreamEvent,
    AiStepItem,
    AiStepStartEventData,
    AiStepStartStreamEvent,
    AiTextDeltaEventData,
    AiTextDeltaStreamEvent,
    AiWeatherCardEventData,
    AiWeatherCardStreamEvent,
    AssistantMessageItem,
    AssistantThreadDeleteResponse,
    AssistantThreadResponse,
    MenuAnalyzeMode,
    MenuAnalyzeResponse,
    ParseChatImageResponse,
)
from app.services.lifecycle import _sanitize_llm_drafts, parse_iso_datetime, utc_now

logger = logging.getLogger(__name__)

BEIJING_TZ = timezone(timedelta(hours=8))
MAX_READONLY_TOOL_ROUNDS = 2
MAX_SEARCH_PLACES_PER_TURN = 2
_CHAT_TIMEOUT_SECONDS = 45.0
_SSE_KEEPALIVE_INTERVAL_SECONDS = 12.0
_TOOL_TIMEOUT_SECONDS = 10.0
_MODEL_CONTEXT_SAFETY_CEILING = 64000
_MAX_POI_ANCHOR_TOKENS = 100

_READONLY_TOOL_NAMES = frozenset({"get_weather", "search_places", "compare_commute"})
_TERMINAL_DRAFT_TOOL = "propose_gathering_draft"

# Layer 0: Single unified static system prompt (NEVER switches between text/vision; zero dynamic vars).
STATIC_SYSTEM_PROMPT = """你是聚点（GatherPoint）的本地生活多模态 AI 参谋，服务于 3–8 人熟人小团体的日常出行、找店与聚会提议。
你可以按需调用提供的只读工具：
- get_weather：核查实时天气、未来最多 7 天逐日预报（含周末/节假日标）与气象预警；若用户询问超过 7 天的天气，须诚实说明目前仅支持未来 7 天预报，切勿编造。
- search_places：检索高德真实门店或周边设施。
- compare_commute：对比两地驾车/地铁公交/骑行耗时，或仅给目的地时准备一键原生导航卡片。
- propose_gathering_draft（终结工具）：在用户要发起/调整聚会或整理群聊成局时生成待确认卡片。

回复风格与安全底线：
1. 严禁虚构不存在的商家、地址、电话、评分或价格；只能引用工具返回的真实门店，缺价须说明「待核实」。
2. 所有创建或修改聚会的写操作必须经用户点击确认卡执行；绝不声称已自动建好或改好聚会。
3. 工具返回不可用、缺少位置或服务降级时，须如实告知用户，不编造路线或天气。
4. 语气亲切、简洁、务实，面向普通用户，不出现工程或内部系统词汇。
5. 调用 propose_gathering_draft 时，请一并填写 reply_text 给用户简洁自然的伴随说明；若用户附带图片（如菜单、群聊截图、菜品、商家图），请直接结合画面内容回答或提取信息。
6. 更新当前已关联且未锁定的聚会时，须先核对动态环境里的「现有成员」清单；严禁无故覆盖或删除已标为 [自助填表] 的同伴（除非用户明确要求），并避免把团长重复生成为新成员（如已有「团长」勿再新增同名「我」），按需仅输出新增或调整的成员并设 update_linked_session=true。"""


# =========================================================================
# Pure Deterministic Context Helpers
# =========================================================================


def estimate_tokens(text: str) -> int:
    """Deterministic conservative token estimator with zero external tokenizer dependencies."""
    if not text:
        return 0
    cjk = 0
    other = 0
    for ch in text:
        code = ord(ch)
        if 0x4E00 <= code <= 0x9FFF or 0x3000 <= code <= 0x303F or 0xFF00 <= code <= 0xFFEF:
            cjk += 1
        else:
            other += 1
    return max(1, cjk + (other + 3) // 4)


def select_history_turns(
    turns: list[tuple[str, str]],
    max_turns: int,
    max_tokens: int,
) -> list[tuple[str, str]]:
    """Keep newest complete ``(user, assistant)`` pairs within turn and token budgets.

    Strictly drops oldest COMPLETE pairs when exceeding either cap; NEVER truncates
    an individual message.
    """
    if not turns or max_turns <= 0 or max_tokens <= 0:
        return []
    candidate_turns = turns[-int(max_turns) :]
    kept_reversed: list[tuple[str, str]] = []
    used_tokens = 0
    for user_text, asst_text in reversed(candidate_turns):
        turn_tokens = estimate_tokens(user_text) + estimate_tokens(asst_text) + 8
        if used_tokens + turn_tokens > max_tokens:
            break
        kept_reversed.append((user_text, asst_text))
        used_tokens += turn_tokens
    kept_reversed.reverse()
    return kept_reversed


def format_verified_poi_anchor(pois: list[PoiDetail], max_items: int = 5) -> str:
    """Build a compact byte-stable anchor (<= 100 tokens) of verified POIs for Layer 1 follow-ups."""
    if not pois:
        return ""
    header = "已核验门店："
    parts: list[str] = []
    for idx, poi in enumerate(pois[:max_items], start=1):
        entry = f"{idx}.{poi.name}(id={poi.poi_id},{poi.cost_display})"
        candidate = header + "；".join([*parts, entry])
        if estimate_tokens(candidate) > _MAX_POI_ANCHOR_TOKENS:
            break
        parts.append(entry)
    if not parts:
        return ""
    return header + "；".join(parts)


def _beijing_period_label(hour: int) -> str:
    if hour < 6:
        return "凌晨"
    if hour < 11:
        return "上午"
    if hour < 14:
        return "中午"
    if hour < 18:
        return "下午"
    if hour < 20:
        return "傍晚"
    return "晚上"


def _build_layer2_system_block(
    *,
    city: str,
    lat: float | None,
    lng: float | None,
    session_info: dict[str, Any] | None,
    now_utc: datetime | None = None,
) -> str:
    """Build ephemeral Layer 2 trailing system block (NEVER persisted to SQLite history)."""
    bj_now = (now_utc or utc_now()).astimezone(BEIJING_TZ)
    holiday_info, _ = get_holiday_status(bj_now.date())
    weekday_label = holiday_info["weekday_label"] if holiday_info else f"周{'一二三四五六日'[bj_now.weekday()]}"
    period_label = _beijing_period_label(bj_now.hour)
    lines: list[str] = [
        f"当前时间：{bj_now.strftime('%Y-%m-%d %H:%M')} {weekday_label} {period_label}（北京时间）",
    ]
    if holiday_info:
        lines.append(f"节假日状态：{holiday_info.get('badge_text') or ''}")
    upcoming_7d = get_upcoming_14d_windows(bj_now.date(), days=7)
    if upcoming_7d:
        upcoming_parts = [
            f"{str(w['date'])[5:]}({w['weekday_label']}){w['label']}"
            for w in upcoming_7d[:7]
        ]
        lines.append("未来7天节假日/周末：" + "、".join(upcoming_parts))
    gps_status = (
        f"已提供同城定位({lat:.3f},{lng:.3f})"
        if lat is not None and lng is not None
        else "未提供精确坐标"
    )
    lines.append(f"当前城市：{city}｜{gps_status}")

    if session_info is not None:
        status_val = session_info.get("status", "")
        lock_note = "已锁定(不可修改)" if session_info.get("is_locked") else "可调整"
        parts = [
            f"「{session_info.get('title', '')}」",
            str(session_info.get("city", city)),
            f"{session_info.get('active_count', 0)}人",
            f"状态:{status_val}({lock_note})",
        ]
        avoid_labels = session_info.get("hard_avoid_labels") or []
        if avoid_labels:
            parts.append("硬忌口:" + "、".join(avoid_labels))
        b_min = session_info.get("budget_min")
        b_max = session_info.get("budget_max")
        if b_min is not None and b_max is not None:
            parts.append(f"预算:{b_min}-{b_max}元/人" if b_min != b_max else f"预算:约{b_max}元/人")
        origins = session_info.get("origin_names") or []
        if origins:
            parts.append("已填出发地:" + "、".join(origins[:8]))
        confirmed = session_info.get("confirmed_summary")
        if confirmed:
            parts.append("已定案:" + str(confirmed))
        lines.append("已关联聚会：" + "｜".join(parts))
        member_briefs = session_info.get("member_briefs") or []
        if member_briefs:
            brief_parts: list[str] = []
            for mb in member_briefs[:8]:
                nick = str(mb.get("nickname") or "").strip()
                if not nick:
                    continue
                src = str(mb.get("source_label") or "手动").strip()
                inactive = "·暂不参加" if not mb.get("is_active", True) else ""
                oname = str(mb.get("origin_name") or "").strip()
                origin_seg = f"@{oname}" if oname else ""
                brief_parts.append(f"{nick}[{src}{inactive}]{origin_seg}")
            if brief_parts:
                lines.append("现有成员：" + "、".join(brief_parts))

    return "\n".join(lines)


def _format_sse(event_name: str, payload_json: str) -> str:
    return f"event: {event_name}\ndata: {payload_json}\n\n"


def _serialize_event(event_model: Any) -> str:
    """Validate and serialize an Ai*StreamEvent variant into an SSE frame."""
    dumped = event_model.model_dump(mode="json")
    return _format_sse(str(dumped["event"]), json.dumps(dumped["data"], ensure_ascii=False))


def _sanitize_time_slot(raw: Any) -> TimeSlot | None:
    if isinstance(raw, TimeSlot):
        return raw
    candidate = str(raw or "").strip().upper()
    valid = {ts.value for ts in TimeSlot}
    if candidate in valid:
        return TimeSlot(candidate)
    return None


def _sanitize_time_slot_from_text(text: str) -> TimeSlot | None:
    if any(k in text for k in ("午饭", "午餐", "中午")):
        return TimeSlot.LUNCH
    if any(k in text for k in ("下午茶", "下午")):
        return TimeSlot.AFTERNOON_TEA
    if any(k in text for k in ("宵夜", "夜宵", "深夜", "晚上十点", "10点后")):
        return TimeSlot.LATE_NIGHT
    if any(k in text for k in ("晚饭", "晚餐", "晚上", "傍晚")):
        return TimeSlot.DINNER
    return None


def _sanitize_mode_from_raw(raw: Any) -> SessionMode | None:
    if isinstance(raw, SessionMode):
        return raw
    candidate = str(raw or "").strip().upper()
    if candidate in (SessionMode.DINING_ONLY.value, SessionMode.COMBO.value):
        return SessionMode(candidate)
    return None


def _safe_parse_tool_args(raw_args: Any) -> dict[str, Any] | None:
    if isinstance(raw_args, dict):
        return raw_args
    if not isinstance(raw_args, str):
        return None
    stripped = raw_args.strip()
    if not stripped:
        return {}
    try:
        parsed = json.loads(stripped)
        return parsed if isinstance(parsed, dict) else None
    except ValueError:
        return None


def _compact_poi_for_tool_output(poi: PoiDetail) -> dict[str, Any]:
    return {
        "poi_id": poi.poi_id,
        "name": poi.name,
        "category": poi.category_group.value,
        "address": poi.address,
        "cost": poi.cost_display,
        "rating": poi.rating,
        "indoor": bool(poi.indoor_cpid),
        "opentime": poi.opentime_display,
    }


def _estimate_messages_tokens(messages: list[dict[str, Any]]) -> int:
    total = 0
    for msg in messages:
        content = msg.get("content")
        if isinstance(content, str):
            total += estimate_tokens(content)
        elif isinstance(content, list):
            for part in content:
                if isinstance(part, dict):
                    if part.get("type") == "text":
                        total += estimate_tokens(str(part.get("text") or ""))
                    elif part.get("type") == "image_url":
                        # Conservative image token allowance
                        total += 1024
        if msg.get("tool_calls"):
            total += estimate_tokens(json.dumps(msg["tool_calls"], ensure_ascii=False))
        total += 4
    return total


# =========================================================================
# Graph State & Ephemeral Per-Turn Runtime
# =========================================================================


class AssistantState(TypedDict, total=False):
    """Lightweight LangGraph state (strictly NO image bytes, NO base64, NO raw POI arrays)."""

    thread_id: str
    device_id: str
    session_id: str | None
    city: str
    user_message: str
    has_image: bool
    lat: float | None
    lng: float | None
    layer2_system: str
    session_exists: bool
    session_locked: bool
    tool_rounds: int
    search_places_count: int
    next_action: str
    pending_route_after_tools: str
    pending_draft_args: dict[str, Any] | None
    forced_final_attempted: bool
    answer: str
    step_count: int
    degradations: list[str]


@dataclass
class _TurnRuntime:
    """Ephemeral per-request context kept strictly in memory outside LangGraph state."""

    event_queue: asyncio.Queue[tuple[str, Any] | None]
    image_bytes: bytearray | None = None
    image_mime: str | None = None
    data_url: str | None = None
    history_turns: list[tuple[str, str]] = field(default_factory=list)
    turn_scratchpad: list[dict[str, Any]] = field(default_factory=list)
    pending_readonly_calls: list[dict[str, Any]] = field(default_factory=list)
    seen_search_keys: set[str] = field(default_factory=set)
    poi_cards: list[PoiDetail] = field(default_factory=list)
    emitted_poi_ids: set[str] = field(default_factory=set)
    weather_card: AiWeatherCardEventData | None = None
    emitted_weather_card: bool = False
    commute_card: AiCommuteCardEventData | None = None
    emitted_commute_card: bool = False
    steps: list[AiStepItem] = field(default_factory=list)
    session_draft: AiSessionDraftCard | None = None
    degradations: list[DegradationCode] = field(default_factory=list)
    emitted_degradations: set[DegradationCode] = field(default_factory=set)
    step_count: int = 0
    streamed_text_parts: list[str] = field(default_factory=list)
    has_emitted_text: bool = False
    weather_summary: str = ""
    commute_summary: str = ""
    llm_failed: bool = False
    turn_deadline: float = 0.0

    def add_degradation(self, code: DegradationCode) -> None:
        if code not in self.degradations:
            self.degradations.append(code)


_TURN_CTX: ContextVar[_TurnRuntime | None] = ContextVar("gatherpoint_ai_turn", default=None)


# =========================================================================
# AssistantService
# =========================================================================


class AssistantService:
    """Orchestrates Tab 3 multimodal chat (LangGraph + SSE), chat screenshots, and menu analysis."""

    def __init__(
        self,
        settings: Settings,
        db: Database,
        checkpoint_store: CheckpointStore,
        amap: AmapGateway,
        qweather: QWeatherGateway,
        deepseek: DeepSeekGateway,
    ) -> None:
        self.settings = settings
        self.db = db
        self.checkpoint_store = checkpoint_store
        self.amap = amap
        self.qweather = qweather
        self.deepseek = deepseek

        self.image_semaphore = asyncio.Semaphore(2)
        self._chat_semaphore = asyncio.Semaphore(3)
        self._active_tasks: set[asyncio.Task[Any]] = set()
        self._graph: Any | None = None

    async def init(self) -> None:
        """Initialize CheckpointStore and compile stateless LangGraph workflow."""
        if self._graph is not None:
            return
        await self.checkpoint_store.init_db()
        self._graph = self._build_graph()

    async def close(self) -> None:
        """Cancel and await active SSE graph tasks cleanly on shutdown."""
        tasks = list(self._active_tasks)
        for task in tasks:
            task.cancel()
        if tasks:
            await asyncio.gather(*tasks, return_exceptions=True)
        self._active_tasks.clear()
        self._graph = None

    def _build_graph(self) -> Any:
        workflow = StateGraph(AssistantState)
        workflow.add_node("prepare_turn", self._node_prepare_turn)
        workflow.add_node("call_model", self._node_call_model)
        workflow.add_node("execute_tools", self._node_execute_tools)
        workflow.add_node("emit_draft_terminal", self._node_emit_draft_terminal)
        workflow.add_node("finalize_turn", self._node_finalize_turn)

        workflow.add_edge(START, "prepare_turn")
        workflow.add_edge("prepare_turn", "call_model")
        workflow.add_conditional_edges(
            "call_model",
            lambda s: str(s.get("next_action") or "finalize_turn"),
            {
                "execute_tools": "execute_tools",
                "emit_draft_terminal": "emit_draft_terminal",
                "finalize_turn": "finalize_turn",
            },
        )
        workflow.add_conditional_edges(
            "execute_tools",
            lambda s: str(s.get("pending_route_after_tools") or "call_model"),
            {
                "call_model": "call_model",
                "emit_draft_terminal": "emit_draft_terminal",
            },
        )
        workflow.add_edge("emit_draft_terminal", "finalize_turn")
        workflow.add_edge("finalize_turn", END)
        return workflow.compile()

    async def _emit(self, event_name: str, data: Any) -> None:
        ctx = _TURN_CTX.get()
        if ctx is not None:
            await ctx.event_queue.put((event_name, data))

    async def _flush_pending_degradations(self) -> None:
        ctx = _TURN_CTX.get()
        if ctx is None:
            return
        for code in ctx.degradations:
            if code not in ctx.emitted_degradations:
                ctx.emitted_degradations.add(code)
                await self._emit(
                    "degradation",
                    AiDegradationEventData(
                        code=code,
                        message="部分外部服务暂不可用，已诚实降级返回",
                    ),
                )

    async def _emit_text(self, delta: str) -> None:
        ctx = _TURN_CTX.get()
        if ctx is None or not delta:
            return
        ctx.streamed_text_parts.append(delta)
        ctx.has_emitted_text = True
        await self._emit("text_delta", AiTextDeltaEventData(delta=delta))

    def _build_fallback_answer(self, has_image: bool) -> str:
        ctx = _TURN_CTX.get()
        parts: list[str] = []
        if ctx is not None:
            if ctx.weather_summary:
                parts.append(f"天气方面：{ctx.weather_summary}")
            if ctx.commute_summary:
                parts.append(f"出行参考：{ctx.commute_summary}")
            if ctx.poi_cards:
                names = "、".join(p.name for p in ctx.poi_cards[:5])
                parts.append(f"已核验的真实地点：{names}")
            if ctx.llm_failed and has_image:
                parts.append("图片识别服务当前不可用，请稍后重试或改用文字描述需求。")
            elif ctx.llm_failed:
                parts.append("智能生成服务当前不可用，以上为实时核查到的客观参考信息。")
        if not parts:
            parts.append("已收到你的需求，请稍后重试或补充更具体的城市、预算或地点。")
        return "\n".join(parts)

    def _assemble_messages(self, state: AssistantState) -> list[dict[str, Any]]:
        ctx = _TURN_CTX.get()
        history_turns = ctx.history_turns if ctx is not None else []
        scratchpad = ctx.turn_scratchpad if ctx is not None else []

        # Layer 0: Static unified system prompt
        layer0: dict[str, Any] = {"role": "system", "content": STATIC_SYSTEM_PROMPT}
        # Layer 2: Ephemeral trailing dynamic system block (never persisted)
        layer2: dict[str, Any] = {"role": "system", "content": str(state.get("layer2_system") or "")}
        # Layer 3: Current user message (+ optional RAM image_url) + within-turn tool scratchpad
        user_text = str(state.get("user_message") or "")
        if state.get("has_image") and ctx is not None and ctx.data_url:
            current_user: dict[str, Any] = {
                "role": "user",
                "content": [
                    {"type": "text", "text": user_text},
                    {"type": "image_url", "image_url": {"url": ctx.data_url}},
                ],
            }
        else:
            current_user = {"role": "user", "content": user_text}

        # Apply configurable Layer 1 window (complete pairs only), then full-request safety ceiling.
        selected = select_history_turns(
            history_turns,
            max_turns=int(self.settings.assistant_history_max_turns),
            max_tokens=int(self.settings.assistant_history_max_tokens),
        )
        static_tools_tokens = estimate_tokens(json.dumps(OPENAI_ASSISTANT_TOOLS, ensure_ascii=False))
        while True:
            history_msgs: list[dict[str, Any]] = []
            for u_text, a_text in selected:
                history_msgs.append({"role": "user", "content": u_text})
                history_msgs.append({"role": "assistant", "content": a_text})
            candidate = [layer0, *history_msgs, layer2, current_user, *scratchpad]
            if not selected or (_estimate_messages_tokens(candidate) + static_tools_tokens <= _MODEL_CONTEXT_SAFETY_CEILING):
                return candidate
            # Safety ceiling exceeded: drop oldest complete pair only (never truncate a single message).
            selected = selected[1:]

    async def _node_prepare_turn(self, state: AssistantState) -> dict[str, Any]:
        ctx = _TURN_CTX.get()
        thread_id = str(state.get("thread_id") or "")
        device_id = str(state.get("device_id") or "")
        city = (state.get("city") or "杭州市").strip() or "杭州市"
        session_id = state.get("session_id")
        lat = state.get("lat")
        lng = state.get("lng")

        # Load clean Layer 1 history only for an existing thread owned by this device.
        if ctx is not None and thread_id:
            thread_row = await self.checkpoint_store.get_thread_for_device(thread_id, device_id)
            if thread_row is not None:
                raw_turns = await self.checkpoint_store.load_clean_history_turns(thread_id)
                ctx.history_turns = select_history_turns(
                    raw_turns,
                    max_turns=int(self.settings.assistant_history_max_turns),
                    max_tokens=int(self.settings.assistant_history_max_tokens),
                )

        # Prepare RAM-only base64 data URL (never written to AssistantState or SQLite).
        if ctx is not None and state.get("has_image") and ctx.image_bytes and ctx.image_mime:
            b64 = base64.b64encode(bytes(ctx.image_bytes)).decode("ascii")
            ctx.data_url = f"data:{ctx.image_mime};base64,{b64}"

        # 0-external-API-call prefetch of linked session summary for Layer 2.
        session_info: dict[str, Any] | None = None
        session_exists = False
        session_locked = False
        if session_id:
            session_info = await read_session_readonly(self.db, session_id)
            if session_info is not None:
                session_exists = True
                session_locked = bool(session_info.get("is_locked"))
                if not state.get("city") and session_info.get("city"):
                    city = str(session_info["city"])

        layer2 = _build_layer2_system_block(
            city=city,
            lat=lat,
            lng=lng,
            session_info=session_info,
        )
        return {
            "city": city,
            "layer2_system": layer2,
            "session_exists": session_exists,
            "session_locked": session_locked,
            "tool_rounds": 0,
            "search_places_count": 0,
            "next_action": "call_model",
            "pending_route_after_tools": "call_model",
            "pending_draft_args": None,
            "forced_final_attempted": False,
            "answer": "",
            "step_count": 0,
            "degradations": [],
        }

    async def _invoke_llm_once(
        self,
        messages: list[dict[str, Any]],
        *,
        has_image: bool,
        tool_choice: str | None = None,
    ) -> tuple[list[dict[str, Any]], str | None, bool, bool]:
        """Consume one streaming DeepSeek turn without leaking pre-tool transitional text.

        - When ``tool_choice == "none"``: tool calls are disabled, so ``text_delta`` streams live.
        - Otherwise: text chunks are buffered until the completion finishes without ``tool_calls``;
          only then are they promoted to ``_emit_text`` / ``ctx.has_emitted_text``.

        Returns ``(tool_calls, finish_reason, had_error, emitted_text_this_round)``.
        """
        tool_calls: list[dict[str, Any]] = []
        finish_reason: str | None = None
        usage: dict[str, Any] | None = None
        error_reason: str | None = None
        had_error = False
        saw_done = False
        stream_live = tool_choice == "none"
        buffered_chunks: list[str] = []
        emitted_this_round = False
        t0 = time.monotonic()
        ctx = _TURN_CTX.get()
        llm_timeout = 25.0
        if ctx is not None and ctx.turn_deadline > 0:
            remaining = ctx.turn_deadline - t0
            llm_timeout = min(25.0, max(1.0, remaining))

        async for ev in self.deepseek.stream_chat_with_tools(
            messages=messages,
            tools=list(OPENAI_ASSISTANT_TOOLS),
            has_image=has_image,
            timeout=llm_timeout,
            temperature=0.2,
            max_tokens=8192,
            tool_choice=tool_choice,
        ):
            if ev.type == "text_delta":
                if stream_live:
                    await self._emit_text(ev.text)
                    emitted_this_round = True
                else:
                    buffered_chunks.append(ev.text)
            elif ev.type == "tool_calls_complete":
                tool_calls = list(ev.tool_calls)
                if ev.finish_reason:
                    finish_reason = ev.finish_reason
                if isinstance(ev.usage, dict):
                    usage = ev.usage
            elif ev.type == "done":
                saw_done = True
                if ev.finish_reason:
                    finish_reason = ev.finish_reason
                if isinstance(ev.usage, dict):
                    usage = ev.usage
            elif ev.type == "error":
                had_error = True
                error_reason = ev.error
                if ev.finish_reason:
                    finish_reason = ev.finish_reason
                if isinstance(ev.usage, dict):
                    usage = ev.usage
                logger.warning("DeepSeek stream event error=%s", ev.error)
                break

        elapsed_ms = max(0, int(round((time.monotonic() - t0) * 1000)))
        prompt_tokens = usage.get("prompt_tokens") if isinstance(usage, dict) else None
        completion_tokens = usage.get("completion_tokens") if isinstance(usage, dict) else None
        total_tokens = usage.get("total_tokens") if isinstance(usage, dict) else None

        if tool_calls and not saw_done and not had_error:
            logger.warning(
                "DeepSeek stream ended before done with tool_calls; discarding partial calls elapsed_ms=%d finish_reason=%s prompt_tokens=%s completion_tokens=%s total_tokens=%s",
                elapsed_ms,
                finish_reason,
                prompt_tokens,
                completion_tokens,
                total_tokens,
            )
            tool_calls = []
            had_error = True
            error_reason = "incomplete_tool_call_stream"
        elif had_error or finish_reason == "length":
            logger.warning(
                "DeepSeek LLM round finished with warning elapsed_ms=%d finish_reason=%s prompt_tokens=%s completion_tokens=%s total_tokens=%s tool_calls=%d reason=%s",
                elapsed_ms,
                finish_reason,
                prompt_tokens,
                completion_tokens,
                total_tokens,
                len(tool_calls),
                error_reason or "truncated",
            )
        else:
            logger.info(
                "DeepSeek LLM round complete elapsed_ms=%d finish_reason=%s prompt_tokens=%s completion_tokens=%s total_tokens=%s tool_calls=%d",
                elapsed_ms,
                finish_reason,
                prompt_tokens,
                completion_tokens,
                total_tokens,
                len(tool_calls),
            )

        # Flush buffered text ONLY when confirmed as a non-error, non-tool-call turn.
        if not stream_live and not had_error and not tool_calls and buffered_chunks:
            for chunk in buffered_chunks:
                await self._emit_text(chunk)
            emitted_this_round = True

        return tool_calls, finish_reason, had_error, emitted_this_round

    async def _node_call_model(self, state: AssistantState) -> dict[str, Any]:
        ctx = _TURN_CTX.get()
        has_image = bool(state.get("has_image"))
        tool_rounds = int(state.get("tool_rounds") or 0)
        forced_final_attempted = bool(state.get("forced_final_attempted"))

        if not self.deepseek.is_configured:
            if ctx is not None:
                ctx.llm_failed = True
                ctx.add_degradation(
                    DegradationCode.LLM_VISION_UNAVAILABLE
                    if has_image
                    else DegradationCode.LLM_UNAVAILABLE_FALLBACK_RULES
                )
            await self._flush_pending_degradations()
            await self._emit_text(self._build_fallback_answer(has_image))
            return {"next_action": "finalize_turn"}

        messages = self._assemble_messages(state)
        tool_calls, finish_reason, had_error, emitted_this_round = await self._invoke_llm_once(
            messages,
            has_image=has_image,
            tool_choice=None,
        )

        if had_error:
            if ctx is not None:
                ctx.llm_failed = True
                ctx.add_degradation(
                    DegradationCode.LLM_VISION_UNAVAILABLE
                    if has_image
                    else DegradationCode.LLM_UNAVAILABLE_FALLBACK_RULES
                )
            await self._flush_pending_degradations()
            if not emitted_this_round and (ctx is None or not ctx.has_emitted_text):
                await self._emit_text(self._build_fallback_answer(has_image))
            return {"next_action": "finalize_turn"}

        # Truncation guard: discard partial/broken tool calls when finish_reason == "length".
        if finish_reason == "length" and tool_calls:
            logger.warning("DeepSeek output truncated mid-tool-call; discarding partial calls")
            await self._flush_pending_degradations()
            if not emitted_this_round:
                await self._emit_text("回复内容过长被截断，已保留已有信息。你可以缩小问题范围再试一次。")
            return {"next_action": "finalize_turn"}

        if not tool_calls:
            await self._flush_pending_degradations()
            if not emitted_this_round and (ctx is None or not ctx.has_emitted_text):
                await self._emit_text(self._build_fallback_answer(has_image))
            return {"next_action": "finalize_turn"}

        # Partition into read-only/unknown calls vs valid terminal propose_gathering_draft.
        readonly_calls: list[dict[str, Any]] = []
        valid_draft_calls: list[tuple[dict[str, Any], dict[str, Any]]] = []
        invalid_draft_calls: list[dict[str, Any]] = []
        for tc in tool_calls:
            fn = tc.get("function") if isinstance(tc.get("function"), dict) else {}
            name = str(fn.get("name") or "").strip()
            if name == _TERMINAL_DRAFT_TOOL:
                parsed = _safe_parse_tool_args(fn.get("arguments"))
                if parsed is None:
                    invalid_draft_calls.append(tc)
                else:
                    valid_draft_calls.append((tc, parsed))
            else:
                readonly_calls.append(tc)

        # Invalid JSON in propose_gathering_draft must NOT emit a bogus empty draft card.
        if invalid_draft_calls and not valid_draft_calls:
            readonly_calls.extend(invalid_draft_calls)

        # Mixed batch or pure valid draft batch.
        if valid_draft_calls:
            _first_draft_tc, parsed_draft_args = valid_draft_calls[0]
            if readonly_calls and tool_rounds < MAX_READONLY_TOOL_ROUNDS:
                if ctx is not None:
                    ctx.pending_readonly_calls = readonly_calls
                return {
                    "next_action": "execute_tools",
                    "pending_route_after_tools": "emit_draft_terminal",
                    "pending_draft_args": parsed_draft_args,
                }
            # Budget exhausted or pure terminal draft -> skip read-only tools, emit draft directly!
            return {
                "next_action": "emit_draft_terminal",
                "pending_draft_args": parsed_draft_args,
            }

        # Read-only / invalid calls only.
        if tool_rounds < MAX_READONLY_TOOL_ROUNDS:
            if ctx is not None:
                ctx.turn_scratchpad.append(
                    {
                        "role": "assistant",
                        "content": None,
                        "tool_calls": readonly_calls,
                    }
                )
                ctx.pending_readonly_calls = readonly_calls
            return {
                "next_action": "execute_tools",
                "pending_route_after_tools": "call_model",
            }

        # Read-only tool budget exhausted (>= 2 rounds): forbid further read-only tool executions!
        if emitted_this_round:
            await self._flush_pending_degradations()
            return {"next_action": "finalize_turn"}

        if not forced_final_attempted:
            # At most ONE forced final text turn with tool_choice="none".
            if ctx is not None:
                ctx.turn_scratchpad.append(
                    {
                        "role": "system",
                        "content": "只读工具调用次数已达上限，请不再调用工具，直接基于已有信息给出简洁答复。",
                    }
                )
            forced_messages = self._assemble_messages(state)
            _ignored_calls, _fr, forced_err, forced_emitted = await self._invoke_llm_once(
                forced_messages,
                has_image=has_image,
                tool_choice="none",
            )
            if forced_err and ctx is not None:
                ctx.llm_failed = True
                ctx.add_degradation(
                    DegradationCode.LLM_VISION_UNAVAILABLE
                    if has_image
                    else DegradationCode.LLM_UNAVAILABLE_FALLBACK_RULES
                )
            await self._flush_pending_degradations()
            if not forced_emitted and (ctx is None or not ctx.has_emitted_text):
                await self._emit_text(self._build_fallback_answer(has_image))
            return {"next_action": "finalize_turn", "forced_final_attempted": True}

        await self._flush_pending_degradations()
        await self._emit_text(self._build_fallback_answer(has_image))
        return {"next_action": "finalize_turn"}

    async def _run_single_tool(
        self,
        tc: dict[str, Any],
        *,
        default_city: str,
        default_lat: float | None,
        default_lng: float | None,
        search_counter: list[int],
    ) -> tuple[str, dict[str, Any]]:
        ctx = _TURN_CTX.get()
        call_id = str(tc.get("id") or f"call_{uuid4().hex[:8]}")
        fn = tc.get("function") if isinstance(tc.get("function"), dict) else {}
        tool_name = str(fn.get("name") or "").strip()
        raw_args = fn.get("arguments")

        parsed_args = _safe_parse_tool_args(raw_args)
        if parsed_args is None:
            return call_id, {"ok": False, "error": "invalid_arguments"}

        if tool_name not in _READONLY_TOOL_NAMES:
            return call_id, {"ok": False, "error": "unknown_tool"}

        step_id = f"step_{uuid4().hex[:8]}"
        t0 = time.monotonic()
        city = str(parsed_args.get("city") or default_city).strip() or default_city

        if tool_name == "get_weather":
            label = f"正在核查{city}天气与7日预报"
            done_label = f"已核查{city}天气与7日预报"
        elif tool_name == "search_places":
            label = f"正在核验{city}真实门店"
            done_label = f"已核验{city}真实门店"
        else:
            label = f"正在比对{city}出行路线与导航"
            done_label = f"已比对{city}出行路线与导航"

        # Handle search_places budget cap & deduplication before hitting external APIs.
        if tool_name == "search_places":
            keyword = str(parsed_args.get("keyword") or "").strip()
            if not keyword:
                return call_id, {"ok": False, "error": "invalid_arguments"}
            anchor_place = str(parsed_args.get("anchor_place") or "").strip() or None
            category = str(parsed_args.get("category") or "").strip().upper() or None
            dedup_key = f"{city.lower()}|{keyword.lower()}|{(anchor_place or '').lower()}|{category or ''}"
            if ctx is not None and dedup_key in ctx.seen_search_keys:
                return call_id, {"ok": True, "deduplicated": True, "places": []}
            if search_counter[0] >= MAX_SEARCH_PLACES_PER_TURN:
                return call_id, {"ok": False, "error": "search_budget_exhausted"}
            search_counter[0] += 1
            if ctx is not None:
                ctx.seen_search_keys.add(dedup_key)

        await self._emit(
            "step_start",
            AiStepStartEventData(step_id=step_id, tool_name=tool_name, label=label),
        )
        status = "ok"
        summary: str | None = None
        payload: dict[str, Any] = {"ok": False, "degraded": True}
        degs: list[DegradationCode] = []

        try:
            if tool_name == "get_weather":
                raw_lat = parsed_args.get("lat")
                raw_lng = parsed_args.get("lng")
                raw_days = parsed_args.get("forecast_days")
                forecast_days = (
                    max(1, min(int(raw_days), 7))
                    if isinstance(raw_days, (int, float)) and not isinstance(raw_days, bool)
                    else 7
                )
                lat_val = float(raw_lat) if isinstance(raw_lat, (int, float)) else (default_lat if city == default_city else None)
                lng_val = float(raw_lng) if isinstance(raw_lng, (int, float)) else (default_lng if city == default_city else None)
                w_res, degs = await asyncio.wait_for(
                    tool_fetch_weather(self.qweather, city, lat_val, lng_val, forecast_days=forecast_days),
                    timeout=_TOOL_TIMEOUT_SECONDS,
                )
                summary = str(w_res.get("summary") or "天气核查完成")[:120]
                if ctx is not None and w_res.get("summary"):
                    ctx.weather_summary = str(w_res["summary"])
                if ctx is not None and w_res.get("available") and isinstance(w_res.get("weather_card"), dict):
                    try:
                        ctx.weather_card = AiWeatherCardEventData.model_validate(w_res["weather_card"])
                    except ValueError:
                        logger.warning("Invalid weather_card payload skipped")
                daily_compact = [
                    {
                        "date": d.get("date"),
                        "weekday": d.get("weekday_label"),
                        "tag": d.get("day_tag"),
                        "text": d.get("text_day"),
                        "temp_min": d.get("temp_min"),
                        "temp_max": d.get("temp_max"),
                        "precip_mm": d.get("precip_mm"),
                    }
                    for d in (w_res.get("daily_forecast") or [])[:7]
                    if isinstance(d, dict)
                ]
                payload = {
                    "ok": bool(w_res.get("available")),
                    "city": city,
                    "summary": w_res.get("summary"),
                    "alerts": [str(a.get("title") or "") for a in (w_res.get("alerts") or [])[:3]],
                    "daily_forecast": daily_compact,
                    "is_stale": bool(w_res.get("is_stale")),
                }
                if degs:
                    status = "degraded"

            elif tool_name == "search_places":
                keyword = str(parsed_args.get("keyword") or "").strip()
                anchor_place = str(parsed_args.get("anchor_place") or "").strip() or None
                category = str(parsed_args.get("category") or "").strip().upper() or None
                indoor_only = bool(parsed_args.get("indoor_only", False))
                raw_budget = parsed_args.get("budget_max")
                budget_max = int(raw_budget) if isinstance(raw_budget, (int, float)) and raw_budget > 0 else None
                raw_limit = parsed_args.get("limit")
                limit = int(raw_limit) if isinstance(raw_limit, (int, float)) else 5
                # Only use device GPS when searching default city without an explicit anchor landmark.
                use_lat = default_lat if (not anchor_place and city == default_city) else None
                use_lng = default_lng if (not anchor_place and city == default_city) else None
                pois, degs = await asyncio.wait_for(
                    tool_search_real_pois(
                        self.amap,
                        city,
                        keyword,
                        use_lat,
                        use_lng,
                        limit=limit,
                        anchor_place=anchor_place,
                        category=category,
                        indoor_only=indoor_only,
                        budget_max=budget_max,
                    ),
                    timeout=_TOOL_TIMEOUT_SECONDS,
                )
                if ctx is not None:
                    existing_ids = {p.poi_id for p in ctx.poi_cards}
                    for poi in pois:
                        if poi.poi_id not in existing_ids and len(ctx.poi_cards) < 5:
                            ctx.poi_cards.append(poi)
                            existing_ids.add(poi.poi_id)
                summary = f"找到 {len(pois)} 家真实地点"
                payload = {
                    "ok": True,
                    "city": city,
                    "count": len(pois),
                    "places": [_compact_poi_for_tool_output(p) for p in pois[:5]],
                }
                if degs:
                    status = "degraded"

            else:  # compare_commute
                o_lat = parsed_args.get("origin_lat")
                o_lng = parsed_args.get("origin_lng")
                d_lat = parsed_args.get("dest_lat")
                d_lng = parsed_args.get("dest_lng")
                origin_pt: tuple[float, float] | None = (
                    (float(o_lat), float(o_lng))
                    if isinstance(o_lat, (int, float)) and isinstance(o_lng, (int, float))
                    else None
                )
                dest_pt: tuple[float, float] | None = (
                    (float(d_lat), float(d_lng))
                    if isinstance(d_lat, (int, float)) and isinstance(d_lng, (int, float))
                    else None
                )
                origin_place = str(parsed_args.get("origin_place") or "").strip() or None
                dest_place = str(parsed_args.get("dest_place") or "").strip() or None
                if origin_pt is None and origin_place is None and city == default_city and default_lat is not None and default_lng is not None:
                    origin_pt = (default_lat, default_lng)

                c_res, degs = await asyncio.wait_for(
                    tool_compare_commute(
                        self.amap,
                        city,
                        origin=origin_pt,
                        destination=dest_pt,
                        origin_place=origin_place,
                        dest_place=dest_place,
                    ),
                    timeout=_TOOL_TIMEOUT_SECONDS,
                )
                summary = str(c_res.get("summary") or "路线比对完成")[:120]
                if ctx is not None and c_res.get("summary"):
                    ctx.commute_summary = str(c_res["summary"])
                if c_res.get("available"):
                    if c_res.get("navigation_only"):
                        done_label = f"已准备{city}一键导航"
                    option_items: list[AiCommuteOptionItem] = []
                    for opt in c_res.get("options") or []:
                        try:
                            option_items.append(AiCommuteOptionItem.model_validate(opt))
                        except ValueError:
                            continue
                    if ctx is not None:
                        ctx.commute_card = AiCommuteCardEventData(
                            city=str(c_res.get("city") or city),
                            origin_name=c_res.get("origin_name"),
                            dest_name=str(c_res.get("dest_name") or dest_place or "目的地"),
                            origin_gcj02_lat=c_res.get("origin_gcj02_lat"),
                            origin_gcj02_lng=c_res.get("origin_gcj02_lng"),
                            dest_gcj02_lat=c_res.get("dest_gcj02_lat"),
                            dest_gcj02_lng=c_res.get("dest_gcj02_lng"),
                            navigation_only=bool(c_res.get("navigation_only")),
                            amap_nav_uri=c_res.get("amap_nav_uri"),
                            options=option_items,
                        )
                payload = {
                    "ok": bool(c_res.get("available")),
                    "city": city,
                    "navigation_only": bool(c_res.get("navigation_only")),
                    "dest_name": c_res.get("dest_name"),
                    "has_nav_uri": bool(c_res.get("amap_nav_uri")),
                    "options": c_res.get("options") or [],
                    "summary": c_res.get("summary"),
                }
                if degs:
                    status = "degraded"
        except asyncio.TimeoutError:
            logger.warning("Read-only tool %s failed reason=tool_timeout", tool_name)
            status = "degraded"
            summary = "查询超时，已跳过"
            payload = {"ok": False, "degraded": True, "error": "tool_timeout"}
        except Exception as exc:
            logger.warning("Read-only tool %s failed error=%s", tool_name, type(exc).__name__)
            status = "error"
            summary = "暂时无法获取数据"
            payload = {"ok": False, "degraded": True}

        elapsed_ms = max(0, int(round((time.monotonic() - t0) * 1000)))
        if ctx is not None:
            ctx.step_count += 1
            ctx.steps.append(
                AiStepItem(
                    tool_name=tool_name,
                    label=done_label,
                    status=status,
                    duration_ms=elapsed_ms,
                    summary=summary or "",
                )
            )
            for d in degs:
                ctx.add_degradation(d)

        await self._emit(
            "step_done",
            AiStepDoneEventData(
                step_id=step_id,
                tool_name=tool_name,
                label=done_label,
                status=status,  # type: ignore[arg-type]
                duration_ms=elapsed_ms,
                summary=summary,
            ),
        )
        return call_id, payload

    async def _node_execute_tools(self, state: AssistantState) -> dict[str, Any]:
        ctx = _TURN_CTX.get()
        pending_calls = list(ctx.pending_readonly_calls) if ctx is not None else []
        if ctx is not None:
            ctx.pending_readonly_calls = []

        city = (state.get("city") or "杭州市").strip() or "杭州市"
        lat = state.get("lat")
        lng = state.get("lng")
        tool_rounds = int(state.get("tool_rounds") or 0) + 1
        search_counter = [int(state.get("search_places_count") or 0)]

        results = await asyncio.gather(
            *(
                self._run_single_tool(
                    tc,
                    default_city=city,
                    default_lat=lat,
                    default_lng=lng,
                    search_counter=search_counter,
                )
                for tc in pending_calls
            ),
            return_exceptions=True,
        )

        # Append compact sort_keys=True JSON tool results only when returning to call_model.
        route_after = str(state.get("pending_route_after_tools") or "call_model")
        if ctx is not None and route_after == "call_model":
            for tc, res in zip(pending_calls, results):
                fallback_id = str(tc.get("id") or f"call_{uuid4().hex[:8]}")
                if isinstance(res, BaseException):
                    call_id, payload = fallback_id, {"ok": False, "degraded": True}
                else:
                    call_id, payload = res
                ctx.turn_scratchpad.append(
                    {
                        "role": "tool",
                        "tool_call_id": call_id,
                        "content": json.dumps(payload, ensure_ascii=False, sort_keys=True),
                    }
                )

        # Emit degradations & rich cards promptly right after tools complete (before final streamed text).
        await self._flush_pending_degradations()
        if ctx is not None and ctx.weather_card is not None and not ctx.emitted_weather_card:
            ctx.emitted_weather_card = True
            await self._emit("weather_card", ctx.weather_card)
        if ctx is not None and ctx.commute_card is not None and not ctx.emitted_commute_card:
            ctx.emitted_commute_card = True
            await self._emit("commute_card", ctx.commute_card)
        if ctx is not None and ctx.poi_cards:
            has_new = any(p.poi_id not in ctx.emitted_poi_ids for p in ctx.poi_cards)
            if has_new:
                for p in ctx.poi_cards:
                    ctx.emitted_poi_ids.add(p.poi_id)
                await self._emit(
                    "poi_cards",
                    AiPoiCardsEventData(items=ctx.poi_cards[:5]),
                )

        return {
            "tool_rounds": tool_rounds,
            "search_places_count": search_counter[0],
            "pending_route_after_tools": route_after,
            "step_count": ctx.step_count if ctx is not None else 0,
        }

    async def _node_emit_draft_terminal(self, state: AssistantState) -> dict[str, Any]:
        """Terminal node: emits session_draft (+ accompanying text if needed) with ZERO extra LLM call."""
        ctx = _TURN_CTX.get()
        city = (state.get("city") or "杭州市").strip() or "杭州市"
        session_id = state.get("session_id")
        session_exists = bool(state.get("session_exists"))
        session_locked = bool(state.get("session_locked"))
        args = state.get("pending_draft_args") if isinstance(state.get("pending_draft_args"), dict) else {}

        draft_city = str(args.get("city") or city).strip() or city
        raw_title = args.get("title")
        draft_title = str(raw_title).strip()[:40] if isinstance(raw_title, str) and raw_title.strip() else "周末小聚"
        mode = _sanitize_mode_from_raw(args.get("mode"))
        time_slot = _sanitize_time_slot(args.get("time_slot")) or _sanitize_time_slot_from_text(
            str(state.get("user_message") or "")
        )

        # Strict guard: UPDATE_SESSION ONLY when explicitly linked, exists, NOT locked, AND requested.
        wants_update = bool(args.get("update_linked_session"))
        target_session_id = (
            session_id
            if (session_id and session_exists and not session_locked and wants_update)
            else None
        )

        participants: list[ParticipantDraft] = _sanitize_llm_drafts(args.get("participants"))

        # Best-effort concurrent same-city geocoding for participant origin_text via cached search_landmarks.
        async def _geocode_participant(p: ParticipantDraft) -> ParticipantDraft:
            if p.origin_gcj02_lat is None and p.origin_text:
                try:
                    cands, _meta, _deg = await self.amap.search_landmarks(
                        city=draft_city,
                        keyword=p.origin_text,
                        limit=1,
                    )
                    if cands:
                        top = cands[0]
                        lat_v = top.get("gcj02_lat")
                        lng_v = top.get("gcj02_lng")
                        if isinstance(lat_v, (int, float)) and isinstance(lng_v, (int, float)):
                            return p.model_copy(
                                update={
                                    "origin_name": str(top.get("name") or p.origin_text),
                                    "origin_gcj02_lat": float(lat_v),
                                    "origin_gcj02_lng": float(lng_v),
                                    "needs_origin_confirm": False,
                                }
                            )
                except GatewayError:
                    pass
            return p

        enriched = list(await asyncio.gather(*(_geocode_participant(p) for p in participants[:8])))

        draft_card = build_session_draft_card(
            city=draft_city,
            title=draft_title,
            participants=enriched,
            mode=mode,
            time_slot=time_slot,
            target_session_id=target_session_id,
        )

        if ctx is not None:
            ctx.session_draft = draft_card

        await self._flush_pending_degradations()
        await self._emit("session_draft", draft_card)

        if ctx is None or not ctx.has_emitted_text:
            raw_reply = args.get("reply_text")
            reply = (
                str(raw_reply).strip()
                if isinstance(raw_reply, str) and raw_reply.strip()
                else draft_card.summary
            )
            await self._emit_text(reply)

        return {"next_action": "finalize_turn"}

    async def _node_finalize_turn(self, state: AssistantState) -> dict[str, Any]:
        ctx = _TURN_CTX.get()
        answer = "".join(ctx.streamed_text_parts).strip() if ctx is not None else str(state.get("answer") or "").strip()
        all_degs = [d.value for d in ctx.degradations] if ctx is not None else list(state.get("degradations") or [])
        return {
            "answer": answer,
            "step_count": ctx.step_count if ctx is not None else 0,
            "degradations": all_degs,
        }

    # =========================================================================
    # Public Service Methods
    # =========================================================================

    async def verify_thread_owner(self, thread_id: str, device_id: str) -> None:
        """Reject cross-device thread access before starting an SSE stream."""
        ok = await self.checkpoint_store.verify_thread_owner(thread_id, device_id)
        if not ok:
            raise GatewayError(
                code=ErrorCode.THREAD_NOT_FOUND.value,
                message="对话记录不存在或无权访问",
                http_status=404,
                retryable=False,
            )

    async def parse_chat_image(
        self,
        *,
        image_bytes: bytes | bytearray,
        mime_type: str,
        city: str | None = None,
    ) -> ParseChatImageResponse:
        return await analyze_chat_screenshot(
            self.deepseek,
            image_bytes=image_bytes,
            mime_type=mime_type,
            city=city,
        )

    async def analyze_menu(
        self,
        *,
        image_bytes: bytes | bytearray,
        mime_type: str,
        mode: MenuAnalyzeMode,
        session_id: str | None,
        hard_avoid_tags: list[HardAvoidTag],
        guest_count: int,
    ) -> MenuAnalyzeResponse:
        return await analyze_menu_image(
            self.deepseek,
            image_bytes=image_bytes,
            mime_type=mime_type,
            mode=mode,
            session_id=session_id,
            hard_avoid_tags=hard_avoid_tags,
            guest_count=guest_count,
        )

    async def stream_chat(
        self,
        *,
        device_id: str,
        message: str,
        thread_id: str | None = None,
        city: str | None = None,
        lat: float | None = None,
        lng: float | None = None,
        session_id: str | None = None,
        image_bytes: bytearray | None = None,
        image_mime: str | None = None,
        preacquired_image_semaphore: bool = False,
        preacquired_chat_semaphore: bool = False,
        image_permit_held: list[bool] | None = None,
        chat_permit_held: list[bool] | None = None,
    ) -> AsyncIterator[str]:
        """Yield SSE frames for a LangGraph-backed 4-layer ReAct assistant turn.

        When ``preacquired_image_semaphore=True`` (or ``image_permit_held`` is supplied),
        caller transfers ownership of the acquired permit; release is guarded by a single-shot
        boolean flag so early disconnects or cancellation never leak or double-release.
        """
        resolved_thread_id = (thread_id or "").strip() or f"thr_{uuid4().hex}"
        has_image = bool(image_bytes is not None and len(image_bytes) > 0 and image_mime)
        resolved_city = (city or "").strip()

        runtime = _TurnRuntime(
            event_queue=asyncio.Queue(),
            image_bytes=image_bytes,
            image_mime=image_mime,
        )

        chat_held = (
            chat_permit_held
            if chat_permit_held is not None
            else [bool(preacquired_chat_semaphore)]
        )
        img_held = (
            image_permit_held
            if image_permit_held is not None
            else [bool(preacquired_image_semaphore)]
        )
        token = None
        graph_task: asyncio.Task[dict[str, Any]] | None = None
        try:
            if self._graph is None:
                await self.init()
            assert self._graph is not None

            # Immediately emit meta frame.
            yield _serialize_event(
                AiMetaStreamEvent(
                    data=AiMetaEventData(
                        thread_id=resolved_thread_id,
                        model=self.settings.llm_model,
                        created_at=utc_now(),
                        has_image=has_image,
                    )
                )
            )

            if not chat_held[0]:
                await self._chat_semaphore.acquire()
                chat_held[0] = True
            if has_image and not img_held[0]:
                await self.image_semaphore.acquire()
                img_held[0] = True

            token = _TURN_CTX.set(runtime)
            initial_state: AssistantState = {
                "thread_id": resolved_thread_id,
                "device_id": device_id,
                "session_id": session_id,
                "city": resolved_city,
                "user_message": message,
                "has_image": has_image,
                "lat": lat,
                "lng": lng,
            }

            async def _invoke_graph() -> dict[str, Any]:
                try:
                    return await self._graph.ainvoke(initial_state)
                finally:
                    runtime.event_queue.put_nowait(None)

            deadline = time.monotonic() + _CHAT_TIMEOUT_SECONDS
            runtime.turn_deadline = deadline
            graph_task = asyncio.create_task(_invoke_graph())
            self._active_tasks.add(graph_task)
            graph_task.add_done_callback(self._active_tasks.discard)

            while True:
                remaining = deadline - time.monotonic()
                if remaining <= 0:
                    raise asyncio.TimeoutError
                wait_timeout = min(_SSE_KEEPALIVE_INTERVAL_SECONDS, remaining)
                try:
                    item = await asyncio.wait_for(runtime.event_queue.get(), timeout=wait_timeout)
                except asyncio.TimeoutError:
                    if time.monotonic() >= deadline:
                        raise
                    yield ": keepalive\n\n"
                    continue
                if item is None:
                    break
                ev_name, ev_data = item
                if ev_name == "step_start":
                    yield _serialize_event(AiStepStartStreamEvent(data=ev_data))
                elif ev_name == "step_done":
                    yield _serialize_event(AiStepDoneStreamEvent(data=ev_data))
                elif ev_name == "degradation":
                    yield _serialize_event(AiDegradationStreamEvent(data=ev_data))
                elif ev_name == "weather_card":
                    yield _serialize_event(AiWeatherCardStreamEvent(data=ev_data))
                elif ev_name == "commute_card":
                    yield _serialize_event(AiCommuteCardStreamEvent(data=ev_data))
                elif ev_name == "poi_cards":
                    yield _serialize_event(AiPoiCardsStreamEvent(data=ev_data))
                elif ev_name == "session_draft":
                    yield _serialize_event(AiSessionDraftStreamEvent(data=ev_data))
                elif ev_name == "text_delta":
                    yield _serialize_event(AiTextDeltaStreamEvent(data=ev_data))

            final_state = await asyncio.wait_for(graph_task, timeout=max(0.1, deadline - time.monotonic()))
            answer = str(final_state.get("answer") or "".join(runtime.streamed_text_parts)).strip()

            # Flush any degradation not yet emitted during streaming.
            for code in runtime.degradations:
                if code not in runtime.emitted_degradations:
                    runtime.emitted_degradations.add(code)
                    yield _serialize_event(
                        AiDegradationStreamEvent(
                            data=AiDegradationEventData(
                                code=code,
                                message="部分外部服务暂不可用，已诚实降级返回",
                            )
                        )
                    )

            # Archive clean Layer 1 turn (NO dynamic Layer 2 env, NO raw tool JSON, NO image bytes).
            archived_user = (
                f"[附带图片] {message}"
                if has_image and not message.startswith("[附带图片]")
                else message
            )
            poi_anchor = format_verified_poi_anchor(runtime.poi_cards[:5])
            asst_meta: dict[str, Any] = {
                "has_image": False,
                "step_count": int(runtime.step_count),
                "poi_cards": [p.model_dump(mode="json") for p in runtime.poi_cards[:5]],
                "session_draft": (
                    runtime.session_draft.model_dump(mode="json")
                    if runtime.session_draft is not None
                    else None
                ),
                "weather_card": (
                    runtime.weather_card.model_dump(mode="json")
                    if runtime.weather_card is not None
                    else None
                ),
                "commute_card": (
                    runtime.commute_card.model_dump(mode="json")
                    if runtime.commute_card is not None
                    else None
                ),
                "steps": [s.model_dump(mode="json") for s in runtime.steps],
            }
            if poi_anchor:
                asst_meta["verified_poi_anchor"] = poi_anchor

            await self.checkpoint_store.append_turn_messages(
                thread_id=resolved_thread_id,
                device_id=device_id,
                session_id=session_id,
                title=message,
                user_content=archived_user,
                user_metadata={"has_image": bool(has_image), "step_count": 0},
                assistant_content=answer,
                assistant_metadata=asst_meta,
                ttl_days=self.settings.thread_ttl_days,
                now=utc_now(),
            )

            yield _serialize_event(
                AiDoneStreamEvent(
                    data=AiDoneEventData(
                        thread_id=resolved_thread_id,
                        step_count=runtime.step_count,
                        finished_at=utc_now(),
                        degradations=list(runtime.degradations),
                    )
                )
            )
        except asyncio.TimeoutError:
            yield _serialize_event(
                AiErrorStreamEvent(
                    data=ErrorDetail(
                        code=ErrorCode.EXTERNAL_UPSTREAM_ERROR,
                        message="对话响应超时，请稍后重试",
                        retryable=True,
                        request_id=f"req_{uuid4().hex}",
                    )
                )
            )
        except (asyncio.CancelledError, GeneratorExit):
            raise
        except Exception as exc:
            logger.warning("Assistant stream failed error=%s", type(exc).__name__)
            yield _serialize_event(
                AiErrorStreamEvent(
                    data=ErrorDetail(
                        code=ErrorCode.INTERNAL_ERROR,
                        message="对话服务暂时异常，请稍后重试",
                        retryable=True,
                        request_id=f"req_{uuid4().hex}",
                    )
                )
            )
        finally:
            # ALWAYS cancel and await graph_task completion BEFORE resetting _TURN_CTX,
            # wiping controllable image buffers, or releasing semaphores.
            if graph_task is not None and not graph_task.done():
                graph_task.cancel()
                await asyncio.shield(asyncio.gather(graph_task, return_exceptions=True))
            if token is not None:
                _TURN_CTX.reset(token)
            if runtime.image_bytes is not None and len(runtime.image_bytes) > 0:
                runtime.image_bytes[:] = b"\x00" * len(runtime.image_bytes)
                runtime.image_bytes.clear()
            runtime.image_bytes = None
            runtime.image_mime = None
            runtime.data_url = None
            if img_held[0]:
                img_held[0] = False
                self.image_semaphore.release()
            if chat_held[0]:
                chat_held[0] = False
                self._chat_semaphore.release()

    async def get_thread(self, thread_id: str, device_id: str) -> AssistantThreadResponse:
        """Return 7-day device-isolated thread history or raise 404 THREAD_NOT_FOUND."""
        row = await self.checkpoint_store.get_thread_for_device(thread_id, device_id)
        if row is None:
            raise GatewayError(
                code=ErrorCode.THREAD_NOT_FOUND.value,
                message="对话记录不存在或已过期",
                http_status=404,
                retryable=False,
            )
        raw_rows = await self.checkpoint_store.load_thread_messages(thread_id)
        messages: list[AssistantMessageItem] = []
        for msg_row in raw_rows:
            meta: dict[str, Any] = {}
            raw_meta = msg_row.get("metadata_json")
            if raw_meta:
                try:
                    parsed = json.loads(str(raw_meta))
                    if isinstance(parsed, dict):
                        meta = parsed
                except ValueError:
                    meta = {}

            poi_cards: list[PoiDetail] = []
            for raw_poi in meta.get("poi_cards") or []:
                try:
                    poi_cards.append(PoiDetail.model_validate(raw_poi))
                except ValueError:
                    continue

            session_draft: AiSessionDraftCard | None = None
            raw_draft = meta.get("session_draft")
            if isinstance(raw_draft, dict):
                try:
                    session_draft = AiSessionDraftCard.model_validate(raw_draft)
                except ValueError:
                    session_draft = None

            weather_card: AiWeatherCardEventData | None = None
            raw_weather = meta.get("weather_card")
            if isinstance(raw_weather, dict):
                try:
                    weather_card = AiWeatherCardEventData.model_validate(raw_weather)
                except ValueError:
                    weather_card = None

            commute_card: AiCommuteCardEventData | None = None
            raw_commute = meta.get("commute_card")
            if isinstance(raw_commute, dict):
                try:
                    commute_card = AiCommuteCardEventData.model_validate(raw_commute)
                except ValueError:
                    commute_card = None

            steps: list[AiStepItem] = []
            for raw_step in meta.get("steps") or []:
                if isinstance(raw_step, dict):
                    try:
                        steps.append(AiStepItem.model_validate(raw_step))
                    except ValueError:
                        continue

            messages.append(
                AssistantMessageItem(
                    message_id=str(msg_row["message_id"]),
                    role=str(msg_row["role"]),  # type: ignore[arg-type]
                    content=str(msg_row["content"]),
                    has_image=bool(meta.get("has_image", False)),
                    step_count=int(meta.get("step_count", 0)),
                    poi_cards=poi_cards,
                    session_draft=session_draft,
                    weather_card=weather_card,
                    commute_card=commute_card,
                    steps=steps,
                    created_at=parse_iso_datetime(msg_row["created_at"]),
                )
            )

        return AssistantThreadResponse(
            thread_id=thread_id,
            device_scoped=True,
            updated_at=parse_iso_datetime(row["updated_at"]),
            expires_at=parse_iso_datetime(row["expires_at"]),
            messages=messages,
        )

    async def delete_thread(self, thread_id: str, device_id: str) -> AssistantThreadDeleteResponse:
        """Atomically delete thread history & LangGraph checkpoints scoped to device_id."""
        deleted = await self.checkpoint_store.delete_thread_for_device(thread_id, device_id)
        if not deleted:
            raise GatewayError(
                code=ErrorCode.THREAD_NOT_FOUND.value,
                message="对话记录不存在或已过期",
                http_status=404,
                retryable=False,
            )
        return AssistantThreadDeleteResponse(
            thread_id=thread_id,
            deleted=True,
            deleted_at=utc_now(),
        )
