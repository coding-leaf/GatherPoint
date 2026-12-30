"""Strictly read-only tools and multimodal vision analyzers for the Tab 3 AI assistant.

Safety guarantees:
- ZERO direct writes to ``party_sessions`` or ``participant_expectations``.
- ZERO hallucinated venues: ``poi_cards`` are constructed exclusively from verified Amap POIs.
- ZERO disk persistence: uploaded images stay strictly in memory and are cleared by callers.
"""

from __future__ import annotations

import asyncio
import json
import logging
import re
from datetime import date, datetime, timedelta, timezone
from typing import Any
from uuid import uuid4

from app.db.database import Database
from app.gateways import GatewayError
from app.gateways.amap import AmapGateway
from app.gateways.deepseek import DeepSeekGateway
from app.gateways.holiday import get_upcoming_14d_windows
from app.gateways.qweather import QWeatherGateway, resolve_fast_city_center
from app.schemas.foundation import DegradationCode
from app.schemas.party import (
    CategoryGroup,
    HardAvoidTag,
    IndoorFlag,
    ParticipantDraft,
    PoiDetail,
    SessionMode,
    TimeSlot,
)
from app.schemas.travel_ai import (
    AiSessionDraftCard,
    MenuAnalyzeMode,
    MenuAnalyzeResponse,
    MenuBucket,
    MenuDishItem,
    ParseChatImageResponse,
    WaiterCardSummary,
)
from app.services.lifecycle import (
    _fallback_parse_wechat_text,
    _sanitize_llm_drafts,
    load_participant_rows,
)

logger = logging.getLogger(__name__)

HARD_AVOID_LABELS: dict[HardAvoidTag, str] = {
    HardAvoidTag.NO_SPICY: "不吃辣",
    HardAvoidTag.NO_SEAFOOD: "海鲜过敏",
    HardAvoidTag.HALAL: "清真",
    HardAvoidTag.NO_BEEF_LAMB: "不吃牛羊",
    HardAvoidTag.VEGETARIAN: "素食",
    HardAvoidTag.NO_ALCOHOL: "不喝酒",
}

_VALID_SESSION_MODES = frozenset(m.value for m in SessionMode)
_VALID_MENU_BUCKETS = frozenset(b.value for b in MenuBucket)
_PRICE_NUM_RE = re.compile(r"^\d+(?:\.\d{1,2})?$")

_CHAT_IMAGE_SYSTEM_PROMPT = """你是聚点（GatherPoint）的微信群聊截图解析助手。
请仔细阅读群聊截图中的对话内容，仅提取群聊里真实出现的成员期望草案、标题建议、聚会模式建议和时间提示。
必须严格返回如下 JSON 对象：
{
  "title_suggestion": "简短标题（不超过40字）或null",
  "mode_suggestion": "DINING_ONLY|COMBO|null",
  "target_time_hint": "例如 本周六 18:30 或null",
  "drafts": [
    {
      "nickname": "昵称（最多24字）",
      "origin_text": "出发地点原文或null",
      "travel_mode": "TRANSIT|TAXI|DRIVING|WALKING",
      "budget_max": 整数元或null,
      "hard_avoid_tags": ["NO_SPICY|NO_SEAFOOD|HALAL|NO_BEEF_LAMB|VEGETARIAN|NO_ALCOHOL"],
      "prefer_categories": ["HOTPOT|BBQ|SICHUAN_HUNAN|CANTON_ZHEJIANG|REGIONAL_CN|BUFFET|JAPANESE_KOREAN|WESTERN|KTV|BOARD_GAME|BILLIARDS|ARCADE_CAFE|CINEMA|COFFEE_TEA_DESSERT|LOUNGE_BAR|MUSEUM_PARK"]
    }
  ]
}
硬规则：
1. 只能使用上述枚举值，最多提取 8 位成员。
2. 严禁虚构截图中不存在的人、出发地坐标或商家信息。
3. 未明确提及交通方式时默认 "TRANSIT"。
4. 同一人发多条消息请合并为一条。"""

_MENU_ANALYZE_SYSTEM_PROMPT = """你是聚点（GatherPoint）的拍菜单智能参谋。
请结合提供的菜单照片、用餐人数与硬忌口清单，识别可见菜品并严格分入三个桶：
- AVOID：明确命中硬忌口或高风险应避雷
- ADJUST：可通过备注免辣/去葱/少油/不加酒等方式微调
- SAFE：符合当前忌口、可放心推荐
必须严格返回如下 JSON 对象：
{
  "dishes": [
    {
      "dish_name": "菜单原菜名（外语菜保留原文）",
      "translated_name": "若为外语菜填中文直译，中文菜填null",
      "bucket": "AVOID|ADJUST|SAFE",
      "reason": "简短中文判定理由",
      "price_yuan": 数字价格或null,
      "waiter_instruction": "给服务员的简短叮嘱（如免辣、不放蒜）或null"
    }
  ],
  "adjust_notes": ["汇总需要叮嘱服务员的关键要求"]
}
硬规则：
1. 严禁猜价：如果价格模糊、被遮挡或未标明，price_yuan 必须严格为 null。
2. 仅输出菜单照片中真实可见的菜品，不得编造菜名。"""

def resolve_city_center(city: str) -> tuple[float, float] | None:
    """Return an approximate GCJ-02 anchor from the 14-city fast table when GPS is absent."""
    return resolve_fast_city_center(city)


def format_price_display(price_yuan: float | None) -> str:
    """Format nullable dish price honestly; missing prices MUST be '待核实'."""
    if price_yuan is None:
        return "待核实"
    if float(price_yuan).is_integer():
        return f"¥{int(price_yuan)}"
    return f"¥{price_yuan:.2f}".rstrip("0").rstrip(".")


def _parse_nullable_price(raw: Any) -> float | None:
    if raw is None or isinstance(raw, bool):
        return None
    if isinstance(raw, (int, float)):
        val = float(raw)
        return val if 0.0 <= val <= 50000.0 else None
    text = str(raw).strip().lstrip("¥￥").strip()
    if not text or not _PRICE_NUM_RE.fullmatch(text):
        return None
    try:
        val = float(text)
    except ValueError:
        return None
    return val if 0.0 <= val <= 50000.0 else None


def _infer_category_group(typecode: str) -> CategoryGroup:
    code = (typecode or "").strip()
    if code.startswith("0505") or code.startswith("0506"):
        return CategoryGroup.LIGHT_SOCIAL
    if code.startswith("05"):
        return CategoryGroup.DINING
    if code.startswith(("0801", "0802", "0803", "0804", "0805", "0806")):
        return CategoryGroup.ENTERTAINMENT
    return CategoryGroup.DINING


_CATEGORY_TYPE_MAP: dict[str, str] = {
    "DINING": "050000|050500",
    "LIGHT_SOCIAL": "050500|050600|080304",
    "ENTERTAINMENT": "080000|080300",
    "PARKING": "150900",
    "PHARMACY": "090601",
    "EV_CHARGER": "011100",
    "RESTROOM": "200300",
}

_COMMUTE_CACHE_TTL_SECONDS = 6 * 3600
_BEIJING_TZ = timezone(timedelta(hours=8))
_WEEKDAY_LABELS = ("周一", "周二", "周三", "周四", "周五", "周六", "周日")
_COMMUTE_MODE_LABELS: dict[str, str] = {
    "DRIVING": "驾车",
    "TRANSIT": "地铁公交",
    "BICYCLING": "骑行",
    "WALKING": "步行",
    "TAXI": "打车",
}
_GENERIC_POI_KEYWORDS: frozenset[str] = frozenset({
    "美食", "餐厅", "饭店", "吃饭", "聚餐", "小吃", "吃的", "午餐", "晚餐", "夜宵", "宵夜", "午饭", "晚饭",
    "咖啡", "咖啡厅", "咖啡店", "咖啡甜品", "奶茶", "甜品", "下午茶", "茶馆",
    "酒吧", "清吧", "ktv", "桌游", "台球", "影院", "电影院", "电影", "休闲娱乐", "娱乐",
    "停车场", "停车", "药店", "药房", "充电桩", "充电站", "公厕", "厕所", "洗手间",
})

# Static, immutable Layer 0 tool definitions (4 tools: 3 read-only + 1 terminal draft tool).
# Keep key ordering stable to maximize upstream prefix cache reuse.
OPENAI_ASSISTANT_TOOLS: tuple[dict[str, Any], ...] = (
    {
        "type": "function",
        "function": {
            "name": "get_weather",
            "description": "查询指定城市或坐标的实时天气、未来最多7天逐日预报（含周末/节假日标）、穿衣/带伞建议与气象预警（只读）。",
            "parameters": {
                "type": "object",
                "properties": {
                    "city": {"type": "string", "description": "城市名称，如杭州市"},
                    "lat": {"type": "number", "description": "可选 GCJ-02 纬度"},
                    "lng": {"type": "number", "description": "可选 GCJ-02 经度"},
                    "forecast_days": {
                        "type": "integer",
                        "minimum": 1,
                        "maximum": 7,
                        "description": "可选：未来逐日预报天数（1-7，默认 7）",
                    },
                },
                "additionalProperties": False,
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "search_places",
            "description": "检索高德真实门店或周边设施（餐饮、咖啡/酒吧、KTV/桌游、停车场、药店、充电桩、公厕），严禁虚构店名。",
            "parameters": {
                "type": "object",
                "properties": {
                    "keyword": {"type": "string", "description": "搜索关键词，如潮汕牛肉锅、咖啡、停车场"},
                    "city": {"type": "string", "description": "可选城市名称"},
                    "anchor_place": {"type": "string", "description": "可选参照地标或商圈，如湖滨银泰"},
                    "category": {
                        "type": "string",
                        "enum": [
                            "DINING",
                            "LIGHT_SOCIAL",
                            "ENTERTAINMENT",
                            "PARKING",
                            "PHARMACY",
                            "EV_CHARGER",
                            "RESTROOM",
                        ],
                        "description": "可选门店大类",
                    },
                    "indoor_only": {"type": "boolean", "description": "可选：优先室内/商场综合体门店"},
                    "budget_max": {"type": "integer", "description": "可选：人均预算上限（元）"},
                    "limit": {"type": "integer", "minimum": 1, "maximum": 5, "description": "返回数量 1-5"},
                },
                "required": ["keyword"],
                "additionalProperties": False,
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "compare_commute",
            "description": "对比两地驾车、地铁公交与骑行耗时并准备一键导航卡片；仅给出目的地时也可生成单目的地快速导航卡片（只读；严禁编造坐标）。",
            "parameters": {
                "type": "object",
                "properties": {
                    "origin_place": {"type": "string", "description": "起点地标名称，如文泽路地铁站"},
                    "dest_place": {"type": "string", "description": "终点地标名称，如龙湖滨江天街"},
                    "city": {"type": "string", "description": "可选城市名称"},
                    "origin_lat": {"type": "number", "description": "可选起点纬度"},
                    "origin_lng": {"type": "number", "description": "可选起点经度"},
                    "dest_lat": {"type": "number", "description": "可选终点纬度"},
                    "dest_lng": {"type": "number", "description": "可选终点经度"},
                },
                "additionalProperties": False,
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "propose_gathering_draft",
            "description": "终结工具：当用户要发起聚会、整理群聊成局或提出修改已关联聚会时，生成结构化聚会提议确认卡（不会自动写入数据库，需用户点击确认）。",
            "parameters": {
                "type": "object",
                "properties": {
                    "title": {"type": "string", "description": "简短聚会标题（<=40字）"},
                    "city": {"type": "string", "description": "城市名称"},
                    "mode": {"type": "string", "enum": ["DINING_ONLY", "COMBO"], "description": "仅正餐或正餐+续摊"},
                    "time_slot": {
                        "type": "string",
                        "enum": ["LUNCH", "AFTERNOON_TEA", "DINNER", "LATE_NIGHT"],
                        "description": "聚会时段",
                    },
                    "update_linked_session": {
                        "type": "boolean",
                        "description": "仅当明确要求修改当前已关联且未锁定的聚会时为 true",
                    },
                    "participants": {
                        "type": "array",
                        "maxItems": 8,
                        "items": {
                            "type": "object",
                            "properties": {
                                "nickname": {"type": "string"},
                                "origin_text": {"type": ["string", "null"]},
                                "travel_mode": {
                                    "type": "string",
                                    "enum": ["TRANSIT", "TAXI", "DRIVING", "WALKING"],
                                },
                                "budget_max": {"type": ["integer", "null"]},
                                "hard_avoid_tags": {
                                    "type": "array",
                                    "items": {
                                        "type": "string",
                                        "enum": [
                                            "NO_SPICY",
                                            "NO_SEAFOOD",
                                            "HALAL",
                                            "NO_BEEF_LAMB",
                                            "VEGETARIAN",
                                            "NO_ALCOHOL",
                                        ],
                                    },
                                },
                                "prefer_categories": {
                                    "type": "array",
                                    "items": {
                                        "type": "string",
                                        "enum": [
                                            "HOTPOT",
                                            "BBQ",
                                            "SICHUAN_HUNAN",
                                            "CANTON_ZHEJIANG",
                                            "REGIONAL_CN",
                                            "BUFFET",
                                            "JAPANESE_KOREAN",
                                            "WESTERN",
                                            "KTV",
                                            "BOARD_GAME",
                                            "BILLIARDS",
                                            "ARCADE_CAFE",
                                            "CINEMA",
                                            "COFFEE_TEA_DESSERT",
                                            "LOUNGE_BAR",
                                            "MUSEUM_PARK",
                                        ],
                                    },
                                },
                            },
                            "required": ["nickname"],
                        },
                    },
                    "reply_text": {
                        "type": "string",
                        "description": "伴随提议卡片发给用户的简洁自然中文说明（<=180字，无工程黑话）",
                    },
                },
                "required": ["title"],
                "additionalProperties": False,
            },
        },
    },
)


_SPECIFIC_POI_TERMS: tuple[str, ...] = (
    # Facilities
    "停车场", "充电桩", "药店", "公厕",
    # Dining cuisines & styles
    "火锅", "潮汕牛肉", "串串", "烧烤", "烤肉", "烤鱼", "小龙虾",
    "川菜", "湘菜", "粤菜", "杭帮菜", "本帮菜", "江浙菜", "早茶", "茶餐厅",
    "东北菜", "西北菜", "云南菜", "贵州菜", "家常菜", "海鲜", "自助餐", "自助",
    "日料", "寿司", "拉面", "居酒屋", "韩餐", "西餐", "牛排", "披萨", "汉堡",
    "面馆", "小吃", "素食", "清真", "餐酒馆",
    # Light social & entertainment
    "下午茶", "咖啡", "奶茶", "甜品", "茶馆", "清吧", "酒吧", "精酿",
    "KTV", "ktv", "桌游", "剧本杀", "密室", "台球", "电玩", "电影院", "影院",
)

_CONVERSATIONAL_POI_RE = re.compile(
    r"(今天|今晚|明天|后天|周末|晚上|中午|下午|附近|周围|这里|这边|顺便|帮我|请问|"
    r"推荐|介绍|找几家|找一家|几家|一家|有什么|去哪儿|去哪|吃什么|玩什么|喝什么|"
    r"好吃的|好玩的|适合|怎么样|不错|聚餐|聚会|小聚|餐厅|饭店|门店|地方|"
    r"[吗呢吧啊呀？?，,。！!、\s]+)"
)


def _infer_around_types(query: str) -> str:
    text = query.lower()
    if any(k in text for k in ("停车场", "停车")):
        return "150900"
    if any(k in text for k in ("充电桩", "充电站")):
        return "011100"
    if any(k in text for k in ("药店", "药房")):
        return "090601"
    if any(k in text for k in ("公厕", "厕所", "洗手间")):
        return "200300"
    if any(k in text for k in ("ktv", "唱歌", "桌游", "台球", "剧本杀", "电影", "影院", "密室", "电玩", "去哪玩", "玩什么")):
        return "080000|080300"
    if any(k in text for k in ("咖啡", "奶茶", "甜品", "下午茶", "茶馆", "清吧", "酒吧")):
        return "050500|050600|080304"
    return "050000|050500"


def _allowed_typecode_prefixes(types: str) -> tuple[str, ...]:
    prefixes: list[str] = []
    for part in types.split("|"):
        code = part.strip()
        if len(code) >= 2 and code[:2].isdigit() and code[:2] not in prefixes:
            prefixes.append(code[:2])
    return tuple(prefixes) or ("05", "08")


def _matches_allowed_typecode(typecode: Any, allowed_prefixes: tuple[str, ...]) -> bool:
    code = str(typecode or "").strip()
    if not code:
        return False
    return any(code.startswith(prefix) for prefix in allowed_prefixes)


def _default_keyword_for_types(types: str) -> str:
    if types.startswith("1509"):
        return "停车场"
    if types.startswith("0111"):
        return "充电桩"
    if types.startswith("0906"):
        return "药店"
    if types.startswith("2003"):
        return "公厕"
    if types.startswith("08"):
        return "休闲娱乐"
    if types.startswith("0505"):
        return "咖啡甜品"
    return "美食"


def _normalize_poi_search_keyword(query: str, city: str, inferred_types: str) -> str:
    """Turn conversational user questions like '今天去哪吃' into clean Amap POI keywords."""
    raw = query.strip()
    if not raw:
        return _default_keyword_for_types(inferred_types)

    lowered = raw.lower()
    for term in _SPECIFIC_POI_TERMS:
        if term.lower() in lowered:
            return term

    if _CONVERSATIONAL_POI_RE.search(raw):
        cleaned = _CONVERSATIONAL_POI_RE.sub("", raw)
        city_clean = city.strip()
        if city_clean:
            cleaned = cleaned.replace(city_clean, "").replace(city_clean.removesuffix("市"), "")
        cleaned = cleaned.strip("吃玩喝看找去在的了 ")
        if 2 <= len(cleaned) <= 12:
            return cleaned
        return _default_keyword_for_types(inferred_types)

    return raw[:24]


def build_poi_detail_from_amap(raw: dict[str, Any]) -> PoiDetail | None:
    """Convert a real Amap POI dict into PoiDetail; rejects entries missing poi_id/name."""
    poi_id = str(raw.get("poi_id") or "").strip()
    name = str(raw.get("name") or "").strip()
    lat = raw.get("gcj02_lat")
    lng = raw.get("gcj02_lng")
    if not poi_id or not name or lat is None or lng is None:
        return None

    lat_f = float(lat)
    lng_f = float(lng)
    typecode = str(raw.get("typecode") or "050000").strip() or "050000"
    avg_cost = raw.get("avg_cost")
    avg_cost_int = int(avg_cost) if isinstance(avg_cost, (int, float)) and avg_cost > 0 else None
    cost_display = f"¥{avg_cost_int}/人" if avg_cost_int is not None else "人均待定"

    opentime_raw_val = raw.get("opentime_raw")
    opentime_raw = str(opentime_raw_val).strip() if isinstance(opentime_raw_val, str) and opentime_raw_val.strip() else None
    opentime_display = opentime_raw or "营业时间建议致电确认"

    indoor_cpid_val = raw.get("indoor_cpid")
    indoor_cpid = str(indoor_cpid_val).strip() if isinstance(indoor_cpid_val, str) and indoor_cpid_val.strip() else None

    photo_urls = [
        str(url).strip()
        for url in (raw.get("photo_urls") or [])
        if isinstance(url, str) and url.strip()
    ]

    return PoiDetail(
        poi_id=poi_id,
        name=name,
        category_group=_infer_category_group(typecode),
        typecode=typecode,
        gcj02_lat=lat_f,
        gcj02_lng=lng_f,
        business_area=str(raw.get("business_area")).strip() if raw.get("business_area") else None,
        indoor_cpid=indoor_cpid,
        floor_display=str(raw.get("floor_display")).strip() if raw.get("floor_display") else None,
        address=str(raw.get("address") or raw.get("district") or name).strip(),
        tel=str(raw.get("tel")).strip() if raw.get("tel") else None,
        rating=float(raw["rating"]) if isinstance(raw.get("rating"), (int, float)) else None,
        avg_cost=avg_cost_int,
        cost_display=cost_display,
        photo_urls=photo_urls,
        opentime_raw=opentime_raw,
        opentime_display=opentime_display,
        is_group_friendly=None,
        indoor_flag=IndoorFlag.MALL_COMPLEX if indoor_cpid else IndoorFlag.UNKNOWN,
        dietary_tags=[],
        vibe_tags=[],
        tag_source=None,
        is_whitelisted=False,
        amap_nav_uri=AmapGateway.build_nav_uri(name, lat_f, lng_f),
    )


def _to_degradation_codes(raw_codes: list[str]) -> list[DegradationCode]:
    valid = {c.value for c in DegradationCode}
    out: list[DegradationCode] = []
    for code in raw_codes:
        if code in valid:
            enum_code = DegradationCode(code)
            if enum_code not in out:
                out.append(enum_code)
    return out


def _extract_around_search_keyword(query: str, city: str) -> str | None:
    """Return None for generic category words (shares 25-item cache); else clean specific keyword."""
    raw = query.strip()
    if not raw:
        return None
    compact = re.sub(r"[？?，,。！!、\s]+", "", raw)
    if not compact or compact.lower() in _GENERIC_POI_KEYWORDS:
        return None

    cleaned = _CONVERSATIONAL_POI_RE.sub("", raw)
    city_clean = city.strip()
    if city_clean:
        cleaned = cleaned.replace(city_clean, "").replace(city_clean.removesuffix("市"), "")
    cleaned = cleaned.strip("吃玩喝看找去在的了 ？?，,。！!、")
    if not cleaned or cleaned.lower() in _GENERIC_POI_KEYWORDS:
        return None
    if not _CONVERSATIONAL_POI_RE.search(raw):
        return raw[:24]
    if 2 <= len(cleaned) <= 24:
        return cleaned
    return None


def _safe_int(raw: Any, default: int = 0) -> int:
    if isinstance(raw, bool) or raw is None:
        return default
    try:
        return int(round(float(str(raw).strip())))
    except (TypeError, ValueError):
        return default


def _safe_float(raw: Any, default: float = 0.0) -> float:
    if isinstance(raw, bool) or raw is None:
        return default
    try:
        return float(str(raw).strip())
    except (TypeError, ValueError):
        return default


def _parse_daily_forecast(
    daily_payload: Any,
    *,
    forecast_days: int = 7,
) -> list[dict[str, Any]]:
    """Parse QWeather /v7/weather/7d payload and annotate with offline holiday/weekend tags."""
    if not isinstance(daily_payload, dict):
        return []
    raw_daily = daily_payload.get("daily")
    if not isinstance(raw_daily, list) or not raw_daily:
        return []

    days_limit = max(1, min(int(forecast_days), 7))
    parsed_dates: list[tuple[dict[str, Any], date]] = []
    for item in raw_daily:
        if not isinstance(item, dict):
            continue
        fx_date = str(item.get("fxDate") or "").strip()
        if not fx_date:
            continue
        try:
            d_obj = date.fromisoformat(fx_date)
        except ValueError:
            continue
        parsed_dates.append((item, d_obj))
        if len(parsed_dates) >= days_limit:
            break

    if not parsed_dates:
        return []

    base_date = min(parsed_dates[0][1], datetime.now(_BEIJING_TZ).date())
    span_days = max(14, (parsed_dates[-1][1] - base_date).days + 2)
    windows_by_date: dict[str, dict[str, Any]] = {}
    for w in get_upcoming_14d_windows(start_date=base_date, days=min(span_days, 31)):
        w_date = str(w.get("date") or "")
        if w_date:
            windows_by_date[w_date] = w

    out: list[dict[str, Any]] = []
    for item, d_obj in parsed_dates:
        iso = d_obj.isoformat()
        weekday_label = _WEEKDAY_LABELS[d_obj.weekday()]
        w_info = windows_by_date.get(iso)
        if w_info is not None:
            if w_info.get("is_makeup_workday"):
                day_tag = "补班"
            elif w_info.get("is_holiday"):
                w_label = str(w_info.get("label") or "").strip()
                day_tag = "周末" if (not w_label or w_label == "周末正常休") else w_label
            else:
                day_tag = "工作日"
        else:
            day_tag = "工作日"

        text_day = str(item.get("textDay") or "未知").strip() or "未知"
        raw_icon = item.get("iconDay")
        icon_day = str(raw_icon).strip() if raw_icon is not None and str(raw_icon).strip() else None
        temp_min = _safe_int(item.get("tempMin"), 0)
        temp_max = _safe_int(item.get("tempMax"), temp_min)
        precip_mm = max(0.0, _safe_float(item.get("precip"), 0.0))

        icon_num = _safe_int(icon_day, -1) if icon_day is not None else -1
        is_rainy = bool((300 <= icon_num <= 499) or precip_mm >= 0.1 or ("雨" in text_day) or ("雪" in text_day))

        out.append(
            {
                "date": iso,
                "weekday_label": weekday_label,
                "day_tag": day_tag,
                "text_day": text_day,
                "icon_day": icon_day,
                "temp_min": temp_min,
                "temp_max": temp_max,
                "precip_mm": precip_mm,
                "is_rainy": is_rainy,
            }
        )
    return out


# =========================================================================
# Read-Only LangGraph Tools (ZERO writes, ZERO fabricated venues)
# =========================================================================


async def tool_fetch_weather(
    qweather: QWeatherGateway,
    city: str,
    lat: float | None = None,
    lng: float | None = None,
    *,
    forecast_days: int = 7,
) -> tuple[dict[str, Any], list[DegradationCode]]:
    """Read-only weather snapshot + alerts + optional 7-day forecast via QWeather cache/fuse gateway."""
    resolved_lat, resolved_lng = lat, lng
    lookup_degs: list[str] = []
    if resolved_lat is None or resolved_lng is None:
        fallback, lookup_degs = await qweather.lookup_city_center(city)
        if fallback is None:
            degs = _to_degradation_codes(lookup_degs) or [DegradationCode.WEATHER_UNAVAILABLE_SKIPPED]
            return {
                "city": city,
                "available": False,
                "daily_forecast": [],
                "weather_card": None,
                "summary": "缺少坐标，无法精确查询天气",
            }, degs
        resolved_lat, resolved_lng = fallback

    snap_res, alert_res, daily_res = await asyncio.gather(
        qweather.build_weather_snapshot(city=city, lat=resolved_lat, lng=resolved_lng),
        qweather.get_alerts(lat=resolved_lat, lng=resolved_lng, city=city),
        qweather.get_daily_7d(lat=resolved_lat, lng=resolved_lng, city=city),
        return_exceptions=True,
    )

    if isinstance(snap_res, BaseException):
        logger.warning("QWeather snapshot failed error=%s", type(snap_res).__name__)
        snapshot, meta, deg_raw = None, {"is_stale": False}, ["WEATHER_UNAVAILABLE_SKIPPED"]
    else:
        snapshot, meta, deg_raw = snap_res

    if isinstance(alert_res, BaseException):
        logger.warning("QWeather alerts failed error=%s", type(alert_res).__name__)
        alerts, alert_deg = [], ["WEATHER_UNAVAILABLE_SKIPPED"]
    else:
        alerts, _alert_meta, alert_deg = alert_res

    if isinstance(daily_res, BaseException):
        logger.warning("QWeather daily_7d degraded error=%s", type(daily_res).__name__)
        daily_payload, daily_deg = None, ["WEATHER_UNAVAILABLE_SKIPPED"]
    else:
        daily_payload, _daily_meta, daily_deg = daily_res

    degradations = _to_degradation_codes([*lookup_degs, *deg_raw, *alert_deg, *daily_deg])
    daily_forecast = _parse_daily_forecast(daily_payload, forecast_days=forecast_days)

    if snapshot is None:
        return {
            "city": city,
            "available": False,
            "alerts": alerts[:3],
            "daily_forecast": daily_forecast,
            "weather_card": None,
            "summary": "天气服务暂时不可用或已达安全上限",
            "is_stale": bool(meta.get("is_stale")),
        }, degradations

    temp_int = _safe_int(snapshot.get("temp_c"), 0)
    alert_titles = [str(a.get("title") or "").strip() for a in alerts[:3] if isinstance(a, dict) and str(a.get("title") or "").strip()]
    alert_text = f"，预警：{alert_titles[0]}" if alert_titles else ""
    forecast_note = f"，含未来{len(daily_forecast)}天预报" if daily_forecast else ""
    summary = f"{snapshot['text']} {temp_int}°C{alert_text}{forecast_note}；{snapshot['advice']}"

    weather_card: dict[str, Any] = {
        "city": city,
        "temp_c": temp_int,
        "text": str(snapshot.get("text") or "未知"),
        "icon_code": snapshot.get("icon_code"),
        "wind_scale": snapshot.get("wind_scale"),
        "precip_mm": max(0.0, _safe_float(snapshot.get("precip_mm"), 0.0)),
        "is_rainy_or_extreme": bool(snapshot.get("is_rainy_or_extreme")),
        "advice": str(snapshot.get("advice") or ""),
        "alerts": alert_titles,
        "is_stale": bool(meta.get("is_stale")),
        "daily_forecast": daily_forecast,
    }
    return {
        "city": city,
        "available": True,
        "snapshot": snapshot,
        "alerts": alerts[:3],
        "daily_forecast": daily_forecast,
        "weather_card": weather_card,
        "is_stale": bool(meta.get("is_stale")),
        "summary": summary,
    }, degradations


async def _resolve_place_coords(
    amap: AmapGateway,
    city: str,
    place: str,
) -> tuple[tuple[float, float] | None, str | None, list[DegradationCode]]:
    """Resolve a landmark string within city using the 30-day cached search_landmarks."""
    cleaned = place.strip()
    if not cleaned:
        return None, None, []
    try:
        candidates, _meta, deg_raw = await amap.search_landmarks(city=city, keyword=cleaned, limit=1)
        degs = _to_degradation_codes(deg_raw)
        if candidates:
            top = candidates[0]
            lat = top.get("gcj02_lat")
            lng = top.get("gcj02_lng")
            if isinstance(lat, (int, float)) and isinstance(lng, (int, float)):
                return (float(lat), float(lng)), str(top.get("name") or cleaned), degs
        return None, None, degs
    except GatewayError as exc:
        logger.info("Inline landmark resolution degraded place=%s code=%s", cleaned[:20], exc.code)
        code = (
            DegradationCode.AMAP_QUOTA_CIRCUIT_OPEN
            if exc.code == "AMAP_QUOTA_EXCEEDED"
            else DegradationCode.AMAP_NEARBY_UNAVAILABLE
        )
        return None, None, [code]


def _localize_commute_options(raw_options: list[dict[str, Any]]) -> list[dict[str, Any]]:
    """Ensure every commute option carries a Chinese mode_label and safe float cost_yuan."""
    normalized: list[dict[str, Any]] = []
    for raw in raw_options:
        if not isinstance(raw, dict):
            continue
        mode = str(raw.get("mode") or "").strip().upper()
        if not mode:
            continue
        mode_label = str(raw.get("mode_label") or _COMMUTE_MODE_LABELS.get(mode) or mode).strip()
        raw_cost = raw.get("cost_yuan")
        cost_yuan: float | None = None
        if raw_cost is not None and not isinstance(raw_cost, bool):
            try:
                cost_yuan = float(raw_cost)
            except (TypeError, ValueError):
                cost_yuan = None
        opt_summary = raw.get("summary")
        normalized.append(
            {
                "mode": mode,
                "mode_label": mode_label,
                "duration_minutes": max(1, _safe_int(raw.get("duration_minutes"), 1)),
                "distance_meters": max(0, _safe_int(raw.get("distance_meters"), 0)),
                "summary": str(opt_summary).strip() if isinstance(opt_summary, str) and opt_summary.strip() else None,
                "cost_yuan": cost_yuan,
            }
        )
    return normalized


def _format_commute_summary(options: list[dict[str, Any]]) -> str:
    if not options:
        return "暂无可用的路线耗时数据"
    return " / ".join(f"{opt['mode_label']} 约 {opt['duration_minutes']} 分钟" for opt in options)


async def tool_compare_commute(
    amap: AmapGateway,
    city: str,
    origin: tuple[float, float] | None = None,
    destination: tuple[float, float] | None = None,
    *,
    origin_place: str | None = None,
    dest_place: str | None = None,
) -> tuple[dict[str, Any], list[DegradationCode]]:
    """Read-only commute comparison & quick navigation card with inline landmark lookup and 6h OD cache.

    NEVER calls /v3/distance with type=2 and NEVER fabricates fake coordinate offsets.
    """
    clean_city = city.strip() or "杭州市"
    degradations: list[DegradationCode] = []
    resolved_origin = origin
    resolved_dest = destination
    origin_label: str | None = origin_place.strip() if origin_place else None
    dest_label: str | None = dest_place.strip() if dest_place else None

    if resolved_origin is None and origin_place:
        resolved_origin, found_name, degs = await _resolve_place_coords(amap, clean_city, origin_place)
        for d in degs:
            if d not in degradations:
                degradations.append(d)
        if found_name:
            origin_label = found_name

    if resolved_dest is None and dest_place:
        resolved_dest, found_name, degs = await _resolve_place_coords(amap, clean_city, dest_place)
        for d in degs:
            if d not in degradations:
                degradations.append(d)
        if found_name:
            dest_label = found_name

    # Single-destination quick navigation card when origin is unavailable.
    if resolved_origin is None and resolved_dest is not None:
        dlat, dlng = resolved_dest
        nav_dest_name = dest_label or "目的地"
        return {
            "city": clean_city,
            "available": True,
            "navigation_only": True,
            "origin_name": origin_label,
            "dest_name": nav_dest_name,
            "origin_gcj02_lat": None,
            "origin_gcj02_lng": None,
            "dest_gcj02_lat": dlat,
            "dest_gcj02_lng": dlng,
            "amap_nav_uri": AmapGateway.build_nav_uri(nav_dest_name, dlat, dlng),
            "options": [],
            "summary": f"已定位「{nav_dest_name}」，可直接点击一键导航前往",
            "cache_hit": False,
        }, degradations

    if resolved_origin is None or resolved_dest is None:
        return {
            "city": clean_city,
            "available": False,
            "navigation_only": False,
            "origin_name": origin_label,
            "dest_name": dest_label,
            "origin_gcj02_lat": resolved_origin[0] if resolved_origin is not None else None,
            "origin_gcj02_lng": resolved_origin[1] if resolved_origin is not None else None,
            "dest_gcj02_lat": None,
            "dest_gcj02_lng": None,
            "amap_nav_uri": None,
            "options": [],
            "summary": "缺少出发地或目的地位置，请补充具体地标或开启同城定位后再帮你对比路线",
        }, degradations

    olat, olng = resolved_origin
    dlat, dlng = resolved_dest
    nav_dest_name = dest_label or "目的地"
    nav_uri = AmapGateway.build_nav_uri(nav_dest_name, dlat, dlng)
    cache_key = f"commute:{clean_city}:{olat:.3f},{olng:.3f}->{dlat:.3f},{dlng:.3f}"

    def _hydrate_cached(raw_cached: dict[str, Any]) -> dict[str, Any]:
        hydrated = dict(raw_cached)
        opts = _localize_commute_options(hydrated.get("options") or [])
        hydrated["options"] = opts
        hydrated["summary"] = _format_commute_summary(opts)
        hydrated["cache_hit"] = True
        hydrated["origin_name"] = origin_label or hydrated.get("origin_name")
        hydrated["dest_name"] = dest_label or hydrated.get("dest_name") or nav_dest_name
        hydrated["origin_gcj02_lat"] = olat
        hydrated["origin_gcj02_lng"] = olng
        hydrated["dest_gcj02_lat"] = dlat
        hydrated["dest_gcj02_lng"] = dlng
        hydrated["navigation_only"] = False
        hydrated["amap_nav_uri"] = hydrated.get("amap_nav_uri") or nav_uri
        return hydrated

    cached = await amap.db.get_geo_cache(cache_key, allow_stale=False)
    if cached.hit and isinstance(cached.value, list) and cached.value and isinstance(cached.value[0], dict):
        return _hydrate_cached(cached.value[0]), degradations

    async def _fetch() -> tuple[dict[str, Any], list[DegradationCode]]:
        recheck = await amap.db.get_geo_cache(cache_key, allow_stale=False)
        if recheck.hit and isinstance(recheck.value, list) and recheck.value and isinstance(recheck.value[0], dict):
            return _hydrate_cached(recheck.value[0]), []

        fetch_degs: list[DegradationCode] = []
        options: list[dict[str, Any]] = []

        try:
            drive_rows = await amap.measure_distance([resolved_origin], resolved_dest, distance_type=1)
            if drive_rows:
                row = drive_rows[0]
                options.append(
                    {
                        "mode": "DRIVING",
                        "mode_label": _COMMUTE_MODE_LABELS["DRIVING"],
                        "duration_minutes": max(1, round(row["duration_seconds"] / 60)),
                        "distance_meters": row["distance_meters"],
                    }
                )
        except GatewayError as exc:
            logger.info("Commute drive measure unavailable code=%s", exc.code)
            fetch_degs.append(DegradationCode.AMAP_QUOTA_CIRCUIT_OPEN)

        transit = await amap.plan_transit(resolved_origin, resolved_dest, clean_city)
        if transit is not None:
            raw_cost = transit.get("estimate_cost_yuan")
            cost_val = float(raw_cost) if isinstance(raw_cost, (int, float)) and not isinstance(raw_cost, bool) else None
            options.append(
                {
                    "mode": "TRANSIT",
                    "mode_label": _COMMUTE_MODE_LABELS["TRANSIT"],
                    "duration_minutes": max(1, round(transit["duration_seconds"] / 60)),
                    "distance_meters": transit["distance_meters"],
                    "summary": transit.get("summary"),
                    "cost_yuan": cost_val,
                }
            )
        else:
            fetch_degs.append(DegradationCode.AMAP_TRANSIT_UNAVAILABLE)

        bike = await amap.plan_bicycling(resolved_origin, resolved_dest)
        if bike is not None:
            options.append(
                {
                    "mode": "BICYCLING",
                    "mode_label": _COMMUTE_MODE_LABELS["BICYCLING"],
                    "duration_minutes": max(1, round(bike["duration_seconds"] / 60)),
                    "distance_meters": bike["distance_meters"],
                }
            )
        else:
            fetch_degs.append(DegradationCode.AMAP_BICYCLING_UNAVAILABLE)

        summary = _format_commute_summary(options)

        result_payload: dict[str, Any] = {
            "city": clean_city,
            "available": bool(options),
            "navigation_only": False,
            "origin_name": origin_label,
            "dest_name": nav_dest_name,
            "origin_gcj02_lat": olat,
            "origin_gcj02_lng": olng,
            "dest_gcj02_lat": dlat,
            "dest_gcj02_lng": dlng,
            "amap_nav_uri": nav_uri,
            "options": options,
            "summary": summary,
            "cache_hit": False,
        }
        if options:
            await amap.db.set_geo_cache(cache_key, [result_payload], ttl_seconds=_COMMUTE_CACHE_TTL_SECONDS)
        return result_payload, fetch_degs

    fetched, fetch_degs = await amap._singleflight.do(f"commute:{cache_key}", _fetch)
    for d in fetch_degs:
        if d not in degradations:
            degradations.append(d)
    return fetched, degradations


async def tool_search_real_pois(
    amap: AmapGateway,
    city: str,
    keyword: str,
    lat: float | None = None,
    lng: float | None = None,
    limit: int = 5,
    *,
    anchor_place: str | None = None,
    category: str | None = None,
    indoor_only: bool = False,
    budget_max: int | None = None,
) -> tuple[list[PoiDetail], list[DegradationCode]]:
    """Search ONLY real verified Amap POIs with dev=0 nav URIs; never fabricates venues."""
    clamped_limit = max(1, min(int(limit), 5))
    degradations: list[DegradationCode] = []
    pois: list[PoiDetail] = []
    clean_city = city.strip() or "杭州市"

    resolved_lat, resolved_lng = lat, lng
    if (resolved_lat is None or resolved_lng is None) and anchor_place:
        coords, _name, anchor_degs = await _resolve_place_coords(amap, clean_city, anchor_place)
        for d in anchor_degs:
            if d not in degradations:
                degradations.append(d)
        if coords is not None:
            resolved_lat, resolved_lng = coords

    cat_key = (category or "").strip().upper()
    types = _CATEGORY_TYPE_MAP.get(cat_key) or _infer_around_types(keyword)
    allowed_prefixes = _allowed_typecode_prefixes(types)

    try:
        if resolved_lat is not None and resolved_lng is not None:
            around_kw = _extract_around_search_keyword(keyword, clean_city)
            raw_list = await amap.search_around(
                city=clean_city,
                gcj02_lat=resolved_lat,
                gcj02_lng=resolved_lng,
                types=types,
                radius=2000,
                page_size=max(clamped_limit * 2, 10),
                keywords=around_kw,
            )
            for raw in raw_list:
                if not _matches_allowed_typecode(raw.get("typecode"), allowed_prefixes):
                    continue
                detail = build_poi_detail_from_amap(raw)
                if detail is not None:
                    pois.append(detail)
                if len(pois) >= max(clamped_limit * 2, 10):
                    break

        if not pois:
            clean_kw = _normalize_poi_search_keyword(keyword, clean_city, types)
            raw_candidates, _meta, deg_raw = await amap.search_landmarks(
                city=clean_city,
                keyword=clean_kw,
                limit=clamped_limit,
                types=types,
            )
            for d in _to_degradation_codes(deg_raw):
                if d not in degradations:
                    degradations.append(d)
            for cand in raw_candidates:
                if not _matches_allowed_typecode(cand.get("typecode"), allowed_prefixes):
                    continue
                detail = build_poi_detail_from_amap(cand)
                if detail is not None:
                    pois.append(detail)
                if len(pois) >= max(clamped_limit * 2, 10):
                    break
    except GatewayError as exc:
        logger.info("Real POI search degraded code=%s", exc.code)
        code = (
            DegradationCode.AMAP_QUOTA_CIRCUIT_OPEN
            if exc.code == "AMAP_QUOTA_EXCEEDED"
            else DegradationCode.AMAP_NEARBY_UNAVAILABLE
        )
        if code not in degradations:
            degradations.append(code)

    # Soft filters: preserve results honestly rather than falsely returning empty on sparse data.
    filtered = list(pois)
    if indoor_only and filtered:
        indoor_matches = [
            p for p in filtered if p.indoor_cpid or p.indoor_flag in (IndoorFlag.MALL_COMPLEX, IndoorFlag.INDOOR)
        ]
        if indoor_matches:
            filtered = indoor_matches

    if budget_max is not None and budget_max > 0 and filtered:
        budget_matches = [p for p in filtered if p.avg_cost is None or p.avg_cost <= int(budget_max)]
        if budget_matches:
            filtered = budget_matches

    return filtered[:clamped_limit], degradations


_PARTICIPANT_SOURCE_LABELS: dict[str, str] = {
    "WEB_FORM": "自助填表",
    "MANUAL": "手动",
    "CHAT_AI": "群聊",
    "CHAT_IMAGE_AI": "群聊",
}


async def read_session_readonly(
    db: Database,
    session_id: str,
) -> dict[str, Any] | None:
    """Read-only enriched summary of an existing gathering session for Layer 2 prefetch."""
    async with db.connection() as conn:
        async with conn.execute(
            """
            SELECT session_id, title, city, target_time, time_slot, mode, status,
                   selected_plan_id, confirmed_snapshot_json
              FROM party_sessions
             WHERE session_id = ?
             LIMIT 1;
            """,
            (session_id,),
        ) as cursor:
            row = await cursor.fetchone()
    if row is None:
        return None
    participants = await load_participant_rows(db, session_id)
    active = [p for p in participants if bool(p.get("is_active", 1))]

    hard_avoid_tags: list[str] = []
    hard_avoid_labels: list[str] = []
    budgets: list[int] = []
    origin_names: list[str] = []

    for p in active:
        raw_tags = p.get("hard_avoid_tags_json")
        if raw_tags:
            try:
                parsed_tags = json.loads(str(raw_tags))
                if isinstance(parsed_tags, list):
                    for t in parsed_tags:
                        val = str(t).strip().upper()
                        if val and val not in hard_avoid_tags:
                            hard_avoid_tags.append(val)
                            try:
                                label = HARD_AVOID_LABELS[HardAvoidTag(val)]
                                if label not in hard_avoid_labels:
                                    hard_avoid_labels.append(label)
                            except ValueError:
                                pass
            except ValueError:
                pass

        b = p.get("budget_max")
        if isinstance(b, (int, float)) and int(b) > 0:
            budgets.append(int(b))

        oname = str(p.get("origin_name") or "").strip()
        if oname and oname not in origin_names:
            origin_names.append(oname)

    confirmed_summary: str | None = None
    raw_snap = row["confirmed_snapshot_json"]
    if raw_snap:
        try:
            snap = json.loads(str(raw_snap))
            if isinstance(snap, dict):
                hub = str(snap.get("hub_name") or "").strip()
                dining = snap.get("dining_poi") if isinstance(snap.get("dining_poi"), dict) else {}
                after = snap.get("after_poi") if isinstance(snap.get("after_poi"), dict) else {}
                dining_name = str(dining.get("name") or "").strip()
                after_name = str(after.get("name") or "").strip()
                parts = [p for p in (hub, dining_name, f"续摊:{after_name}" if after_name else "") if p]
                if parts:
                    confirmed_summary = " / ".join(parts)
        except ValueError:
            confirmed_summary = None

    status = str(row["status"])
    is_locked = status in ("CONFIRMED", "COMPLETED")
    member_briefs: list[dict[str, Any]] = []
    for p in participants[:8]:
        nick = str(p.get("nickname") or "").strip()[:12]
        if not nick:
            continue
        raw_source = str(p.get("source") or "MANUAL").strip().upper()
        member_briefs.append(
            {
                "nickname": nick,
                "source_label": _PARTICIPANT_SOURCE_LABELS.get(raw_source, "手动"),
                "is_active": bool(p.get("is_active", 1)),
                "origin_name": str(p.get("origin_name") or "").strip()[:16],
            }
        )
    return {
        "session_id": str(row["session_id"]),
        "title": str(row["title"]),
        "city": str(row["city"]),
        "target_time": str(row["target_time"]),
        "time_slot": str(row["time_slot"]),
        "mode": str(row["mode"]),
        "status": status,
        "is_locked": is_locked,
        "active_count": len(active),
        "hard_avoid_tags": hard_avoid_tags,
        "hard_avoid_labels": hard_avoid_labels,
        "budget_min": min(budgets) if budgets else None,
        "budget_max": max(budgets) if budgets else None,
        "origin_names": origin_names[:8],
        "confirmed_summary": confirmed_summary,
        "member_briefs": member_briefs,
    }


# =========================================================================
# Multimodal Vision Analyzers (Strictly in-memory, zero DB writes)
# =========================================================================


def _sanitize_mode_suggestion(raw: Any) -> SessionMode | None:
    if isinstance(raw, SessionMode):
        return raw
    candidate = str(raw or "").strip().upper()
    if candidate in _VALID_SESSION_MODES:
        return SessionMode(candidate)
    return None


async def analyze_chat_screenshot(
    deepseek: DeepSeekGateway,
    image_bytes: bytes | bytearray,
    mime_type: str,
    city: str | None = None,
) -> ParseChatImageResponse:
    """Parse a WeChat group-chat screenshot into participant drafts without creating a session."""
    if not deepseek.is_configured:
        return ParseChatImageResponse(
            drafts=[],
            title_suggestion=None,
            mode_suggestion=None,
            target_time_hint=None,
            degradations=[DegradationCode.LLM_VISION_UNAVAILABLE],
        )

    city_hint = f"目标城市：{city.strip()}" if city and city.strip() else "目标城市：未指定"
    parsed = await deepseek.chat_vision_json(
        system_prompt=_CHAT_IMAGE_SYSTEM_PROMPT,
        user_prompt=f"{city_hint}\n请提取群聊截图中的聚会参与者草案、标题与时间提示。",
        image_bytes=image_bytes,
        mime_type=mime_type,
        timeout=35.0,
        temperature=0.1,
        max_tokens=16384,
    )
    if not isinstance(parsed, dict):
        return ParseChatImageResponse(
            drafts=[],
            title_suggestion=None,
            mode_suggestion=None,
            target_time_hint=None,
            degradations=[DegradationCode.LLM_VISION_UNAVAILABLE],
        )

    drafts = _sanitize_llm_drafts(parsed.get("drafts"))
    raw_title = parsed.get("title_suggestion")
    title_suggestion = str(raw_title).strip()[:40] if isinstance(raw_title, str) and raw_title.strip() else None
    mode_suggestion = _sanitize_mode_suggestion(parsed.get("mode_suggestion"))
    raw_time_hint = parsed.get("target_time_hint")
    target_time_hint = (
        str(raw_time_hint).strip()[:64]
        if isinstance(raw_time_hint, str) and raw_time_hint.strip()
        else None
    )
    return ParseChatImageResponse(
        drafts=drafts,
        title_suggestion=title_suggestion,
        mode_suggestion=mode_suggestion,
        target_time_hint=target_time_hint,
        degradations=[],
    )


def _build_waiter_card(
    guest_count: int,
    hard_avoid_tags: list[HardAvoidTag],
    dishes: list[MenuDishItem],
    extra_adjust_notes: list[str] | None = None,
) -> WaiterCardSummary:
    clamped_guests = max(1, min(int(guest_count), 8))
    labels = [HARD_AVOID_LABELS[tag] for tag in hard_avoid_tags if tag in HARD_AVOID_LABELS]
    avoid_names = [d.dish_name for d in dishes if d.bucket == MenuBucket.AVOID]
    notes: list[str] = []
    for note in extra_adjust_notes or []:
        cleaned = str(note).strip()
        if cleaned and cleaned not in notes:
            notes.append(cleaned)
    for d in dishes:
        if d.bucket == MenuBucket.ADJUST:
            candidate = (d.waiter_instruction or f"{d.dish_name}：{d.reason}").strip()
            if candidate and candidate not in notes:
                notes.append(candidate)
    return WaiterCardSummary(
        guest_count=clamped_guests,
        headline=f"{clamped_guests} 位客人忌口提醒",
        hard_avoid_labels=labels,
        adjust_notes=notes[:12],
        avoid_dish_names=avoid_names[:20],
    )


async def analyze_menu_image(
    deepseek: DeepSeekGateway,
    image_bytes: bytes | bytearray,
    mime_type: str,
    *,
    mode: MenuAnalyzeMode,
    session_id: str | None,
    hard_avoid_tags: list[HardAvoidTag],
    guest_count: int,
) -> MenuAnalyzeResponse:
    """Analyze a menu photo into AVOID/ADJUST/SAFE buckets + full-screen WaiterCardSummary."""
    clamped_guests = max(1, min(int(guest_count), 8))
    dedup_tags: list[HardAvoidTag] = []
    for tag in hard_avoid_tags:
        if tag not in dedup_tags:
            dedup_tags.append(tag)

    if not deepseek.is_configured:
        waiter_card = _build_waiter_card(clamped_guests, dedup_tags, [])
        return MenuAnalyzeResponse(
            mode=mode,
            session_id=session_id if mode == MenuAnalyzeMode.SESSION else None,
            guest_count=clamped_guests,
            applied_hard_avoid_tags=dedup_tags,
            dishes=[],
            waiter_card=waiter_card,
            degradations=[DegradationCode.LLM_VISION_UNAVAILABLE],
        )

    tag_desc = (
        "、".join(f"{t.value}（{HARD_AVOID_LABELS[t]}）" for t in dedup_tags)
        if dedup_tags
        else "无明确硬忌口"
    )
    user_prompt = (
        f"模式：{mode.value}\n"
        f"用餐人数：{clamped_guests} 人\n"
        f"硬忌口清单：{tag_desc}\n"
        "请识别图中可见菜品，按 AVOID/ADJUST/SAFE 分类，外语菜补中文直译，模糊或缺价严格填 null。"
    )
    parsed = await deepseek.chat_vision_json(
        system_prompt=_MENU_ANALYZE_SYSTEM_PROMPT,
        user_prompt=user_prompt,
        image_bytes=image_bytes,
        mime_type=mime_type,
        timeout=35.0,
        temperature=0.1,
        max_tokens=16384,
    )
    if not isinstance(parsed, dict):
        waiter_card = _build_waiter_card(clamped_guests, dedup_tags, [])
        return MenuAnalyzeResponse(
            mode=mode,
            session_id=session_id if mode == MenuAnalyzeMode.SESSION else None,
            guest_count=clamped_guests,
            applied_hard_avoid_tags=dedup_tags,
            dishes=[],
            waiter_card=waiter_card,
            degradations=[DegradationCode.LLM_VISION_UNAVAILABLE],
        )

    raw_dishes = parsed.get("dishes") if isinstance(parsed.get("dishes"), list) else []
    dishes: list[MenuDishItem] = []
    for item in raw_dishes:
        if not isinstance(item, dict):
            continue
        dish_name = str(item.get("dish_name") or "").strip()[:80]
        if not dish_name:
            continue
        raw_trans = item.get("translated_name")
        translated_name = (
            str(raw_trans).strip()[:80]
            if isinstance(raw_trans, str) and raw_trans.strip()
            else None
        )
        raw_bucket = str(item.get("bucket") or "ADJUST").strip().upper()
        bucket = MenuBucket(raw_bucket) if raw_bucket in _VALID_MENU_BUCKETS else MenuBucket.ADJUST
        reason = str(item.get("reason") or "请结合实际口味确认").strip()[:160]
        price_yuan = _parse_nullable_price(item.get("price_yuan"))
        raw_instr = item.get("waiter_instruction")
        waiter_instruction = (
            str(raw_instr).strip()[:120]
            if isinstance(raw_instr, str) and raw_instr.strip()
            else None
        )
        dishes.append(
            MenuDishItem(
                dish_name=dish_name,
                translated_name=translated_name,
                bucket=bucket,
                reason=reason,
                price_yuan=price_yuan,
                price_display=format_price_display(price_yuan),
                waiter_instruction=waiter_instruction,
            )
        )

    raw_notes = parsed.get("adjust_notes") if isinstance(parsed.get("adjust_notes"), list) else []
    extra_notes = [str(n).strip()[:120] for n in raw_notes if isinstance(n, str) and n.strip()]
    waiter_card = _build_waiter_card(clamped_guests, dedup_tags, dishes, extra_adjust_notes=extra_notes)
    return MenuAnalyzeResponse(
        mode=mode,
        session_id=session_id if mode == MenuAnalyzeMode.SESSION else None,
        guest_count=clamped_guests,
        applied_hard_avoid_tags=dedup_tags,
        dishes=dishes,
        waiter_card=waiter_card,
        degradations=[],
    )


def build_session_draft_card(
    *,
    city: str,
    title: str,
    participants: list[ParticipantDraft],
    mode: SessionMode | None = None,
    time_slot: TimeSlot | None = None,
    target_session_id: str | None = None,
) -> AiSessionDraftCard:
    """Build a Human-in-the-Loop structured session draft card (never writes DB)."""
    action_type = "UPDATE_SESSION" if target_session_id else "CREATE_SESSION"
    clean_title = (title.strip() or "周末小聚")[:40]
    clean_city = (city.strip() or "杭州市")[:32]
    trimmed = participants[:8]
    if trimmed:
        summary = f"识别到 {len(trimmed)} 位成员信息，请核对后点击确认{'更新' if target_session_id else '创建'}聚会"
    else:
        summary = f"已生成「{clean_title}」聚会提议，请补充成员信息后点击确认{'更新' if target_session_id else '创建'}聚会"

    return AiSessionDraftCard(
        draft_id=f"draft_{uuid4().hex[:12]}",
        action_type=action_type,
        target_session_id=target_session_id,
        title=clean_title,
        city=clean_city,
        target_time=None,
        time_slot=time_slot,
        mode=mode or SessionMode.COMBO,
        participants=trimmed,
        requires_user_confirmation=True,
        summary=summary,
    )


def extract_drafts_from_text_fallback(raw_text: str) -> list[ParticipantDraft]:
    """Deterministic regex fallback for extracting participant drafts from chat text."""
    return _fallback_parse_wechat_text(raw_text)
