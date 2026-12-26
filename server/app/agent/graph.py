"""LangGraph-backed AI assistant service with isolated 7-day Checkpoint SQLite memory.

Safety invariants:
- ``AsyncSqliteSaver`` uses the independent ``data/langgraph_checkpoints.db`` file.
- Raw image bytes and base64 strings NEVER enter LangGraph state or SQLite checkpoints;
  per-request transient image data is passed solely via a ``ContextVar`` cleared in ``finally``.
- All LangGraph tools are strictly read-only; gathering creation/modification is emitted
  only as a Human-in-the-Loop ``AiSessionDraftCard`` (``requires_user_confirmation=True``).
"""

from __future__ import annotations

import asyncio
import json
import logging
import time
from collections.abc import AsyncIterator
from contextvars import ContextVar
from dataclasses import dataclass, field
from typing import Any, TypedDict
from uuid import uuid4

import aiosqlite
from langgraph.checkpoint.sqlite.aio import AsyncSqliteSaver
from langgraph.graph import END, START, StateGraph

from app.agent.tools import (
    analyze_chat_screenshot,
    analyze_menu_image,
    build_session_draft_card,
    extract_drafts_from_text_fallback,
    read_session_readonly,
    resolve_city_center,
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
    AiStepStartEventData,
    AiStepStartStreamEvent,
    AiTextDeltaEventData,
    AiTextDeltaStreamEvent,
    AssistantMessageItem,
    AssistantThreadDeleteResponse,
    AssistantThreadResponse,
    MenuAnalyzeMode,
    MenuAnalyzeResponse,
    ParseChatImageResponse,
)
from app.services.lifecycle import _sanitize_llm_drafts, parse_iso_datetime, to_iso_utc, utc_now

logger = logging.getLogger(__name__)

_CHAT_TIMEOUT_SECONDS = 45.0
_DELTA_CHUNK_SIZE = 28

_WEATHER_KEYWORDS = (
    "天气", "下雨", "降雨", "降水", "带伞", "冷不冷", "热不热",
    "气温", "温度", "预警", "台风", "大风", "穿什么", "防晒", "出门",
)
_COMMUTE_KEYWORDS = (
    "怎么去", "多久", "通勤", "地铁", "公交", "打车", "开车",
    "自驾", "骑车", "骑行", "路线", "比价", "远不远",
)
_POI_KEYWORDS = (
    "推荐", "好吃", "餐厅", "饭店", "火锅", "烧烤", "烤肉", "川菜", "湘菜",
    "粤菜", "杭帮", "日料", "西餐", "咖啡", "奶茶", "甜品", "酒吧", "清吧",
    "ktv", "桌游", "台球", "续摊", "去哪吃", "去哪玩", "门店", "店",
)
_DRAFT_KEYWORDS = (
    "建局", "组局", "约人", "开个局", "拉个局", "创建聚会", "新建聚会",
    "修改聚会", "改时间", "改地点", "聚会草案", "帮我约", "整理群聊",
)

_ASSISTANT_TEXT_SYSTEM_PROMPT = """你是聚点（GatherPoint）的本地生活多模态 AI 参谋。
请严格依据给定的只读核查结果（天气、通勤、高德真实门店、当前聚会摘要）与用户提问回答，返回严格 JSON 对象：
{
  "answer": "简洁、务实、可直接行动的中文回复（不超过 300 字；无黑话，不出现 GCJ-02/LangGraph/SQLite/Room 等工程词）",
  "create_session_draft": false,
  "draft_title": "若需要发起或调整聚会提议填简短标题，否则null",
  "draft_mode": "DINING_ONLY|COMBO|null",
  "draft_participants": []
}
硬规则：
1. 严禁虚构不存在的商家、电话、地址或评分。只能引用核查结果中真实出现的门店名。
2. 所有创建/修改聚会的动作都必须由用户点击确认卡执行；绝不声称已帮你建好或改好了聚会。
3. 若核查结果提示天气或高德不可用，须诚实告知用户。"""

_ASSISTANT_VISION_SYSTEM_PROMPT = """你是聚点（GatherPoint）的本地生活多模态 AI 参谋。
用户随问题上传了一张本地生活图片（可能是微信群聊截图、菜单、餐厅、菜品、商家截图或出行图）。
请结合图片内容、只读核查结果与用户提问回答，返回严格 JSON 对象：
{
  "image_kind": "chat_screenshot|menu|restaurant|dish|merchant|travel|other",
  "image_summary": "一句话客观概括图片关键内容（不超过 80 字）",
  "answer": "简洁、务实、可直接行动的中文回复（不超过 320 字；无黑话）",
  "create_session_draft": false,
  "draft_title": "仅当图片为群聊截图或用户明确要发起或调整聚会时填写简短标题，否则null",
  "draft_mode": "DINING_ONLY|COMBO|null",
  "draft_participants": [
    {
      "nickname": "昵称",
      "origin_text": "出发地点原文或null",
      "travel_mode": "TRANSIT|TAXI|DRIVING|WALKING",
      "budget_max": 整数元或null,
      "hard_avoid_tags": ["NO_SPICY|NO_SEAFOOD|HALAL|NO_BEEF_LAMB|VEGETARIAN|NO_ALCOHOL"],
      "prefer_categories": ["HOTPOT|BBQ|SICHUAN_HUNAN|CANTON_ZHEJIANG|REGIONAL_CN|BUFFET|JAPANESE_KOREAN|WESTERN|KTV|BOARD_GAME|BILLIARDS|ARCADE_CAFE|CINEMA|COFFEE_TEA_DESSERT|LOUNGE_BAR|MUSEUM_PARK"]
    }
  ]
}
硬规则：
1. 严禁虚构图中未出现的门店、菜价或人员。缺价须说“待核实”。
2. 若图片是微信群聊截图，设 create_session_draft=true 并提取 draft_participants（最多 8 人），提示用户确认后再创建聚会。
3. 绝不声称已自动修改或创建聚会。"""


class AssistantState(TypedDict, total=False):
    """Lightweight LangGraph state (strictly NO image bytes, NO raw POI arrays)."""

    thread_id: str
    device_id: str
    session_id: str | None
    city: str
    user_message: str
    has_image: bool
    lat: float | None
    lng: float | None
    wants_weather: bool
    wants_commute: bool
    wants_poi: bool
    wants_draft: bool
    weather_summary: str
    commute_summary: str
    poi_ids: list[str]
    poi_names: list[str]
    session_summary: str
    image_summary: str
    answer: str
    step_count: int
    degradations: list[str]


@dataclass
class _TurnRuntime:
    """Ephemeral per-request context kept strictly in memory outside LangGraph state."""

    event_queue: asyncio.Queue[tuple[str, Any] | None]
    image_bytes: bytearray | None = None
    image_mime: str | None = None
    poi_cards: list[PoiDetail] = field(default_factory=list)
    session_draft: AiSessionDraftCard | None = None
    degradations: list[DegradationCode] = field(default_factory=list)
    step_count: int = 0

    def add_degradation(self, code: DegradationCode) -> None:
        if code not in self.degradations:
            self.degradations.append(code)


_TURN_CTX: ContextVar[_TurnRuntime | None] = ContextVar("gatherpoint_ai_turn", default=None)


def _format_sse(event_name: str, payload_json: str) -> str:
    return f"event: {event_name}\ndata: {payload_json}\n\n"


def _serialize_event(event_model: Any) -> str:
    """Validate and serialize an Ai*StreamEvent variant into an SSE frame."""
    dumped = event_model.model_dump(mode="json")
    return _format_sse(str(dumped["event"]), json.dumps(dumped["data"], ensure_ascii=False))


def _chunk_text(text: str, chunk_size: int = _DELTA_CHUNK_SIZE) -> list[str]:
    if not text:
        return []
    return [text[i : i + chunk_size] for i in range(0, len(text), chunk_size)]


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


def _detect_intents(message: str, session_id: str | None) -> dict[str, bool]:
    lowered = message.lower()
    wants_weather = any(k in lowered for k in _WEATHER_KEYWORDS)
    wants_commute = any(k in lowered for k in _COMMUTE_KEYWORDS)
    wants_poi = any(k in lowered for k in _POI_KEYWORDS)
    wants_draft = any(k in lowered for k in _DRAFT_KEYWORDS)
    # Only read session context when explicitly provided.
    _ = session_id
    return {
        "wants_weather": wants_weather,
        "wants_commute": wants_commute,
        "wants_poi": wants_poi,
        "wants_draft": wants_draft,
    }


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
        self._lg_conn: aiosqlite.Connection | None = None
        self._saver: AsyncSqliteSaver | None = None
        self._graph: Any | None = None

    async def init(self) -> None:
        """Open the dedicated LangGraph AsyncSqliteSaver connection and compile StateGraph."""
        if self._graph is not None:
            return
        db_path = self.settings.resolved_checkpoint_db_path
        db_path.parent.mkdir(parents=True, exist_ok=True)
        conn = await aiosqlite.connect(str(db_path))
        if not hasattr(conn, "is_alive"):
            # Compat shim: aiosqlite 0.22+ removed Connection.is_alive(), which
            # langgraph-checkpoint-sqlite 2.0.11 still calls inside AsyncSqliteSaver.setup().
            conn.is_alive = lambda: bool(  # type: ignore[attr-defined]
                getattr(conn, "_running", False) and getattr(conn, "_connection", None) is not None
            )
        await conn.execute("PRAGMA journal_mode = WAL;")
        await conn.execute("PRAGMA synchronous = NORMAL;")
        await conn.execute("PRAGMA busy_timeout = 5000;")
        await conn.execute("PRAGMA cache_size = -4000;")
        await conn.commit()

        saver = AsyncSqliteSaver(conn)
        await saver.setup()
        self._lg_conn = conn
        self._saver = saver
        self._graph = self._build_graph(saver)

    async def close(self) -> None:
        """Close LangGraph's SQLite connection cleanly."""
        self._graph = None
        self._saver = None
        if self._lg_conn is not None:
            await self._lg_conn.close()
            self._lg_conn = None

    def _build_graph(self, checkpointer: AsyncSqliteSaver) -> Any:
        workflow = StateGraph(AssistantState)
        workflow.add_node("route_intent", self._node_route_intent)
        workflow.add_node("run_readonly_tools", self._node_run_readonly_tools)
        workflow.add_node("synthesize", self._node_synthesize)
        workflow.add_edge(START, "route_intent")
        workflow.add_edge("route_intent", "run_readonly_tools")
        workflow.add_edge("run_readonly_tools", "synthesize")
        workflow.add_edge("synthesize", END)
        return workflow.compile(checkpointer=checkpointer)

    async def _emit(self, event_name: str, data: Any) -> None:
        ctx = _TURN_CTX.get()
        if ctx is not None:
            await ctx.event_queue.put((event_name, data))

    async def _node_route_intent(self, state: AssistantState) -> dict[str, Any]:
        intents = _detect_intents(state.get("user_message", ""), state.get("session_id"))
        return {
            "wants_weather": intents["wants_weather"],
            "wants_commute": intents["wants_commute"],
            "wants_poi": intents["wants_poi"],
            "wants_draft": intents["wants_draft"],
            "weather_summary": "",
            "commute_summary": "",
            "poi_ids": [],
            "poi_names": [],
            "session_summary": "",
            "image_summary": "",
            "step_count": 0,
            "degradations": [],
        }

    async def _run_step(
        self,
        tool_name: str,
        label: str,
        coro: Any,
    ) -> tuple[Any, list[DegradationCode]]:
        ctx = _TURN_CTX.get()
        step_id = f"step_{uuid4().hex[:8]}"
        t0 = time.monotonic()
        await self._emit(
            "step_start",
            AiStepStartEventData(step_id=step_id, tool_name=tool_name, label=label),
        )
        status: str = "ok"
        summary: str | None = None
        result: Any = None
        degs: list[DegradationCode] = []
        try:
            result, degs = await coro
            if degs:
                status = "degraded"
        except Exception as exc:
            logger.warning("Read-only tool %s failed error=%s", tool_name, type(exc).__name__)
            status = "error"
            result = None
            degs = []
            summary = "暂时无法获取数据"
        elapsed_ms = max(0, int(round((time.monotonic() - t0) * 1000)))
        if ctx is not None:
            ctx.step_count += 1
            for d in degs:
                ctx.add_degradation(d)
        if summary is None:
            if isinstance(result, dict) and result.get("summary"):
                summary = str(result["summary"])[:120]
            elif isinstance(result, list):
                summary = f"找到 {len(result)} 家真实地点"
            elif result is not None:
                summary = "核查完成"
        await self._emit(
            "step_done",
            AiStepDoneEventData(
                step_id=step_id,
                tool_name=tool_name,
                label=label,
                status=status,  # type: ignore[arg-type]
                duration_ms=elapsed_ms,
                summary=summary,
            ),
        )
        return result, degs

    async def _node_run_readonly_tools(self, state: AssistantState) -> dict[str, Any]:
        ctx = _TURN_CTX.get()
        city = (state.get("city") or "杭州市").strip()
        lat = state.get("lat")
        lng = state.get("lng")
        session_id = state.get("session_id")
        message = state.get("user_message", "")

        updates: dict[str, Any] = {}
        degs_out: list[str] = []

        if session_id:
            async def _read_session() -> tuple[dict[str, Any], list[DegradationCode]]:
                info = await read_session_readonly(self.db, session_id)
                if info is None:
                    return {"summary": "未找到关联聚会"}, []
                return {
                    **info,
                    "summary": f"「{info['title']}」· {info['city']} · {info['active_count']} 人 · {info['status']}",
                }, []

            sess_res, sess_degs = await self._run_step(
                "read_session_context",
                "正在读取当前聚会上下文",
                _read_session(),
            )
            if isinstance(sess_res, dict) and sess_res.get("summary"):
                updates["session_summary"] = str(sess_res["summary"])
                if not state.get("city") and sess_res.get("city"):
                    city = str(sess_res["city"])
                    updates["city"] = city
            degs_out.extend(d.value for d in sess_degs)

        if state.get("wants_weather"):
            w_res, w_degs = await self._run_step(
                "get_weather_briefing",
                f"正在核查{city}实时天气",
                tool_fetch_weather(self.qweather, city, lat, lng),
            )
            if isinstance(w_res, dict):
                updates["weather_summary"] = str(w_res.get("summary") or "")
            degs_out.extend(d.value for d in w_degs)

        if state.get("wants_commute"):
            city_center = resolve_city_center(city)
            if city_center is None:
                city_center, _ = await self.qweather.lookup_city_center(city)
            origin = (lat, lng) if (lat is not None and lng is not None) else city_center
            dest = city_center
            if origin is not None and dest is not None:
                if origin == dest:
                    dest = (dest[0] + 0.015, dest[1] + 0.015)
                c_res, c_degs = await self._run_step(
                    "compare_commute",
                    f"正在比对{city}出行耗时",
                    tool_compare_commute(self.amap, city, origin, dest),
                )
                if isinstance(c_res, dict):
                    updates["commute_summary"] = str(c_res.get("summary") or "")
                degs_out.extend(d.value for d in c_degs)

        if state.get("wants_poi"):
            p_res, p_degs = await self._run_step(
                "search_amap_poi",
                f"正在核验{city}真实门店",
                tool_search_real_pois(self.amap, city, message, lat, lng, limit=5),
            )
            pois: list[PoiDetail] = p_res if isinstance(p_res, list) else []
            if ctx is not None and pois:
                ctx.poi_cards = pois[:5]
            updates["poi_ids"] = [p.poi_id for p in pois[:5]]
            updates["poi_names"] = [f"{p.name}（{p.cost_display}，{p.address}）" for p in pois[:5]]
            degs_out.extend(d.value for d in p_degs)

        updates["step_count"] = ctx.step_count if ctx is not None else 0
        updates["degradations"] = degs_out
        return updates

    async def _node_synthesize(self, state: AssistantState) -> dict[str, Any]:
        ctx = _TURN_CTX.get()
        city = (state.get("city") or "杭州市").strip()
        user_message = state.get("user_message", "")
        has_image = bool(state.get("has_image"))
        session_id = state.get("session_id")
        wants_draft = bool(state.get("wants_draft"))

        context_lines: list[str] = [f"当前城市：{city}"]
        if state.get("session_summary"):
            context_lines.append(f"关联聚会：{state['session_summary']}")
        if state.get("weather_summary"):
            context_lines.append(f"天气核查：{state['weather_summary']}")
        if state.get("commute_summary"):
            context_lines.append(f"出行比价：{state['commute_summary']}")
        poi_names = state.get("poi_names") or []
        if poi_names:
            context_lines.append("已核验真实门店：" + "；".join(poi_names))
        context_block = "\n".join(context_lines)

        parsed: dict[str, Any] | None = None
        image_summary = ""
        llm_failed = False

        if has_image and ctx is not None and ctx.image_bytes and ctx.image_mime:
            if self.deepseek.is_configured:
                step_id = f"step_{uuid4().hex[:8]}"
                t0 = time.monotonic()
                await self._emit(
                    "step_start",
                    AiStepStartEventData(
                        step_id=step_id,
                        tool_name="analyze_uploaded_image",
                        label="正在识别图片内容",
                    ),
                )
                parsed = await self.deepseek.chat_vision_json(
                    system_prompt=_ASSISTANT_VISION_SYSTEM_PROMPT,
                    user_prompt=f"{context_block}\n用户提问：{user_message}",
                    image_bytes=ctx.image_bytes,
                    mime_type=ctx.image_mime,
                    timeout=25.0,
                    temperature=0.2,
                )
                elapsed_ms = max(0, int(round((time.monotonic() - t0) * 1000)))
                ctx.step_count += 1
                if isinstance(parsed, dict):
                    image_summary = str(parsed.get("image_summary") or "").strip()[:120]
                    await self._emit(
                        "step_done",
                        AiStepDoneEventData(
                            step_id=step_id,
                            tool_name="analyze_uploaded_image",
                            label="正在识别图片内容",
                            status="ok",
                            duration_ms=elapsed_ms,
                            summary=image_summary or "图片解析完成",
                        ),
                    )
                else:
                    llm_failed = True
                    ctx.add_degradation(DegradationCode.LLM_VISION_UNAVAILABLE)
                    await self._emit(
                        "step_done",
                        AiStepDoneEventData(
                            step_id=step_id,
                            tool_name="analyze_uploaded_image",
                            label="正在识别图片内容",
                            status="degraded",
                            duration_ms=elapsed_ms,
                            summary="图片识别服务暂不可用",
                        ),
                    )
            else:
                llm_failed = True
                ctx.add_degradation(DegradationCode.LLM_VISION_UNAVAILABLE)
        elif self.deepseek.is_configured:
            parsed = await self.deepseek.chat_json(
                system_prompt=_ASSISTANT_TEXT_SYSTEM_PROMPT,
                user_prompt=f"{context_block}\n用户提问：{user_message}",
                timeout=18.0,
                temperature=0.2,
            )
            if not isinstance(parsed, dict):
                llm_failed = True
                if ctx is not None:
                    ctx.add_degradation(DegradationCode.LLM_UNAVAILABLE_FALLBACK_RULES)
        else:
            llm_failed = True
            if ctx is not None:
                ctx.add_degradation(DegradationCode.LLM_UNAVAILABLE_FALLBACK_RULES)

        answer = ""
        draft_card: AiSessionDraftCard | None = None
        if isinstance(parsed, dict):
            answer = str(parsed.get("answer") or "").strip()
            wants_create_from_llm = bool(parsed.get("create_session_draft"))
            draft_participants: list[ParticipantDraft] = _sanitize_llm_drafts(
                parsed.get("draft_participants")
            )
            if wants_create_from_llm or draft_participants or wants_draft:
                raw_title = parsed.get("draft_title")
                title = (
                    str(raw_title).strip()[:40]
                    if isinstance(raw_title, str) and raw_title.strip()
                    else "周末小聚"
                )
                draft_card = build_session_draft_card(
                    city=city,
                    title=title,
                    participants=draft_participants,
                    mode=_sanitize_mode_from_raw(parsed.get("draft_mode")),
                    time_slot=_sanitize_time_slot_from_text(user_message),
                    target_session_id=session_id,
                )

        if not answer:
            parts: list[str] = []
            if state.get("weather_summary"):
                parts.append(f"天气方面：{state['weather_summary']}")
            if state.get("commute_summary"):
                parts.append(f"出行参考：{state['commute_summary']}")
            if poi_names:
                parts.append("已核验的真实地点：" + "、".join(p.split("（", 1)[0] for p in poi_names))
            if llm_failed and has_image:
                parts.append("图片识别服务当前不可用，请稍后重试或改用文字描述需求。")
            elif llm_failed:
                parts.append("智能生成服务当前不可用，以上为实时核查到的客观参考信息。")
            if not parts:
                parts.append("已收到你的需求，请稍后重试或补充更具体的城市、预算或地点。")
            answer = "\n".join(parts)

        if draft_card is None and wants_draft:
            fallback_drafts = extract_drafts_from_text_fallback(user_message)
            draft_card = build_session_draft_card(
                city=city,
                title="周末小聚",
                participants=fallback_drafts,
                time_slot=_sanitize_time_slot_from_text(user_message),
                target_session_id=session_id,
            )

        if ctx is not None and draft_card is not None:
            ctx.session_draft = draft_card

        all_degs = [d.value for d in ctx.degradations] if ctx is not None else list(state.get("degradations") or [])
        return {
            "image_summary": image_summary,
            "answer": answer,
            "step_count": ctx.step_count if ctx is not None else 0,
            "degradations": all_degs,
        }

    # =========================================================================
    # Message Persistence Helpers (on CheckpointStore's isolated SQLite)
    # =========================================================================

    async def _append_turn_messages(
        self,
        *,
        thread_id: str,
        device_id: str,
        session_id: str | None,
        title: str,
        user_message: str,
        has_image: bool,
        assistant_content: str,
        step_count: int,
        poi_cards: list[PoiDetail],
        session_draft: AiSessionDraftCard | None,
    ) -> None:
        now = utc_now()
        now_iso = to_iso_utc(now)
        user_msg_id = f"msg_{uuid4().hex[:16]}"
        asst_msg_id = f"msg_{uuid4().hex[:16]}"
        asst_meta = {
            "has_image": False,
            "step_count": int(step_count),
            "poi_cards": [p.model_dump(mode="json") for p in poi_cards],
            "session_draft": session_draft.model_dump(mode="json") if session_draft is not None else None,
        }
        user_meta = {"has_image": bool(has_image), "step_count": 0}

        existing = await self.checkpoint_store.get_thread_for_device(thread_id, device_id, now=now)
        new_count = (int(existing["message_count"]) if existing else 0) + 2
        resolved_title = (
            str(existing["title"])
            if existing is not None and str(existing.get("title") or "").strip() not in ("", "新对话")
            else (title.strip()[:30] or "新对话")
        )
        await self.checkpoint_store.upsert_thread(
            thread_id,
            device_id,
            session_id=session_id,
            title=resolved_title,
            message_count=new_count,
            ttl_days=self.settings.thread_ttl_days,
            now=now,
        )

        async with self.checkpoint_store._write_lock:
            conn = self.checkpoint_store._require_conn()
            await conn.execute("BEGIN IMMEDIATE;")
            try:
                await conn.execute(
                    """
                    INSERT INTO assistant_messages (
                        message_id, thread_id, role, content, metadata_json, created_at
                    ) VALUES (?, ?, 'user', ?, ?, ?);
                    """,
                    (user_msg_id, thread_id, user_message, json.dumps(user_meta, ensure_ascii=False), now_iso),
                )
                await conn.execute(
                    """
                    INSERT INTO assistant_messages (
                        message_id, thread_id, role, content, metadata_json, created_at
                    ) VALUES (?, ?, 'assistant', ?, ?, ?);
                    """,
                    (
                        asst_msg_id,
                        thread_id,
                        assistant_content,
                        json.dumps(asst_meta, ensure_ascii=False),
                        now_iso,
                    ),
                )
                await conn.execute("COMMIT;")
            except BaseException:
                await conn.execute("ROLLBACK;")
                raise

    async def _load_thread_messages(self, thread_id: str) -> list[AssistantMessageItem]:
        conn = self.checkpoint_store._require_conn()
        async with conn.execute(
            """
            SELECT message_id, role, content, metadata_json, created_at
              FROM assistant_messages
             WHERE thread_id = ?
               AND role IN ('user', 'assistant')
             ORDER BY created_at ASC, rowid ASC;
            """,
            (thread_id,),
        ) as cursor:
            rows = await cursor.fetchall()

        messages: list[AssistantMessageItem] = []
        for row in rows:
            meta: dict[str, Any] = {}
            raw_meta = row["metadata_json"]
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

            messages.append(
                AssistantMessageItem(
                    message_id=str(row["message_id"]),
                    role=str(row["role"]),  # type: ignore[arg-type]
                    content=str(row["content"]),
                    has_image=bool(meta.get("has_image", False)),
                    step_count=int(meta.get("step_count", 0)),
                    poi_cards=poi_cards,
                    session_draft=session_draft,
                    created_at=parse_iso_datetime(row["created_at"]),
                )
            )
        return messages

    # =========================================================================
    # Public Service Methods
    # =========================================================================

    async def verify_thread_owner(self, thread_id: str, device_id: str) -> None:
        """Reject cross-device thread access before starting an SSE stream."""
        conn = self.checkpoint_store._require_conn()
        async with conn.execute(
            "SELECT device_id FROM assistant_threads WHERE thread_id = ? LIMIT 1;",
            (thread_id,),
        ) as cursor:
            row = await cursor.fetchone()
        if row is not None and str(row["device_id"]) != device_id:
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
    ) -> AsyncIterator[str]:
        """Yield SSE frames for a LangGraph-backed multimodal assistant turn."""
        if self._graph is None:
            await self.init()
        assert self._graph is not None

        resolved_thread_id = (thread_id or "").strip() or f"thr_{uuid4().hex}"
        has_image = bool(image_bytes is not None and len(image_bytes) > 0 and image_mime)
        resolved_city = (city or "杭州市").strip() or "杭州市"

        runtime = _TurnRuntime(
            event_queue=asyncio.Queue(),
            image_bytes=image_bytes,
            image_mime=image_mime,
        )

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

        acquired_chat = False
        acquired_img = False
        token = None
        graph_task: asyncio.Task[dict[str, Any]] | None = None
        try:
            await self._chat_semaphore.acquire()
            acquired_chat = True
            if has_image:
                await self.image_semaphore.acquire()
                acquired_img = True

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
            config = {"configurable": {"thread_id": resolved_thread_id}}

            async def _invoke_graph() -> dict[str, Any]:
                try:
                    return await self._graph.ainvoke(initial_state, config=config)
                finally:
                    await runtime.event_queue.put(None)

            graph_task = asyncio.create_task(_invoke_graph())
            deadline = time.monotonic() + _CHAT_TIMEOUT_SECONDS

            while True:
                remaining = deadline - time.monotonic()
                if remaining <= 0:
                    raise asyncio.TimeoutError
                item = await asyncio.wait_for(runtime.event_queue.get(), timeout=remaining)
                if item is None:
                    break
                ev_name, ev_data = item
                if ev_name == "step_start":
                    yield _serialize_event(AiStepStartStreamEvent(data=ev_data))
                elif ev_name == "step_done":
                    yield _serialize_event(AiStepDoneStreamEvent(data=ev_data))

            final_state = await asyncio.wait_for(graph_task, timeout=max(0.1, deadline - time.monotonic()))
            answer = str(final_state.get("answer") or "").strip()

            for code in runtime.degradations:
                yield _serialize_event(
                    AiDegradationStreamEvent(
                        data=AiDegradationEventData(
                            code=code,
                            message="部分外部服务暂不可用，已诚实降级返回",
                        )
                    )
                )

            if runtime.poi_cards:
                yield _serialize_event(
                    AiPoiCardsStreamEvent(data=AiPoiCardsEventData(items=runtime.poi_cards[:5]))
                )

            if runtime.session_draft is not None:
                yield _serialize_event(
                    AiSessionDraftStreamEvent(data=runtime.session_draft)
                )

            for chunk in _chunk_text(answer):
                yield _serialize_event(
                    AiTextDeltaStreamEvent(data=AiTextDeltaEventData(delta=chunk))
                )

            await self._append_turn_messages(
                thread_id=resolved_thread_id,
                device_id=device_id,
                session_id=session_id,
                title=message,
                user_message=message,
                has_image=has_image,
                assistant_content=answer,
                step_count=runtime.step_count,
                poi_cards=runtime.poi_cards[:5],
                session_draft=runtime.session_draft,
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
            if graph_task is not None and not graph_task.done():
                graph_task.cancel()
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
        except Exception as exc:
            logger.warning("Assistant stream failed error=%s", type(exc).__name__)
            if graph_task is not None and not graph_task.done():
                graph_task.cancel()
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
            if token is not None:
                _TURN_CTX.reset(token)
            if runtime.image_bytes is not None and len(runtime.image_bytes) > 0:
                runtime.image_bytes[:] = b"\x00" * len(runtime.image_bytes)
                runtime.image_bytes.clear()
            runtime.image_bytes = None
            runtime.image_mime = None
            if acquired_img:
                self.image_semaphore.release()
            if acquired_chat:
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
        messages = await self._load_thread_messages(thread_id)
        return AssistantThreadResponse(
            thread_id=thread_id,
            device_scoped=True,
            updated_at=parse_iso_datetime(row["updated_at"]),
            expires_at=parse_iso_datetime(row["expires_at"]),
            messages=messages,
        )

    async def delete_thread(self, thread_id: str, device_id: str) -> AssistantThreadDeleteResponse:
        """Delete thread history & LangGraph checkpoints scoped strictly to device_id."""
        deleted = await self.checkpoint_store.delete_thread_for_device(thread_id, device_id)
        if not deleted:
            raise GatewayError(
                code=ErrorCode.THREAD_NOT_FOUND.value,
                message="对话记录不存在或已过期",
                http_status=404,
                retryable=False,
            )
        if self._saver is not None:
            try:
                await self._saver.adelete_thread(thread_id)
            except Exception as exc:
                logger.warning("LangGraph checkpoint cleanup skipped error=%s", type(exc).__name__)
        return AssistantThreadDeleteResponse(
            thread_id=thread_id,
            deleted=True,
            deleted_at=utc_now(),
        )
