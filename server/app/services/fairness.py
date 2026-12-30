"""Deterministic fairness scoring, rule tagging, hard-constraint filtering, and conflict relaxations.

Zero network calls — every function is pure and unit-testable offline.
Aligned verbatim with docs/api-contract.yaml (v2.2.0) and docs/architecture.md §4.3 / §5.3.
"""

from __future__ import annotations

import math
import statistics
from typing import Any
from urllib.parse import quote

# Closed 1:1 mapping: HardAvoidTag -> DietaryCompatTag (api-contract.yaml §二)
HARD_AVOID_TO_COMPAT: dict[str, str] = {
    "NO_SPICY": "COMPAT_NO_SPICY",
    "NO_SEAFOOD": "COMPAT_NO_SEAFOOD",
    "HALAL": "COMPAT_HALAL",
    "NO_BEEF_LAMB": "COMPAT_NO_BEEF_LAMB",
    "VEGETARIAN": "COMPAT_VEGETARIAN",
    "NO_ALCOHOL": "COMPAT_NO_ALCOHOL",
}

HARD_AVOID_LABELS: dict[str, str] = {
    "NO_SPICY": "不吃辣",
    "NO_SEAFOOD": "不吃海鲜",
    "HALAL": "清真",
    "NO_BEEF_LAMB": "不吃牛羊",
    "VEGETARIAN": "素食",
    "NO_ALCOHOL": "不饮酒",
}

# Amap POI 2.0 typecodes (architecture.md §4.3)
AMAP_TYPES_HUB = "060101|060102"
AMAP_TYPES_DINING = "050100|050200"  # Excludes 050300 fast food at source
AMAP_TYPES_ENTERTAINMENT = "080302|080306|080113|080305|080308|080601"
AMAP_TYPES_LIGHT_SOCIAL_CLEAR = "050500|080304|110101"
AMAP_TYPES_LIGHT_SOCIAL_RAINY = "050500|080304"  # Excludes 110101 parks in rain

TYPECODE_TO_CATEGORY_GROUP: dict[str, str] = {
    "0501": "DINING",
    "0502": "DINING",
    "0503": "DINING",
    "0504": "DINING",
    "0505": "LIGHT_SOCIAL",
    "0506": "DINING",
    "0507": "DINING",
    "0508": "DINING",
    "0509": "DINING",
    "080302": "ENTERTAINMENT",
    "080306": "ENTERTAINMENT",
    "080113": "ENTERTAINMENT",
    "080305": "ENTERTAINMENT",
    "080308": "ENTERTAINMENT",
    "080601": "ENTERTAINMENT",
    "080304": "LIGHT_SOCIAL",
    "110101": "LIGHT_SOCIAL",
    "1401": "LIGHT_SOCIAL",
    "1402": "LIGHT_SOCIAL",
}

PREFER_CATEGORY_KEYWORDS: dict[str, tuple[str, ...]] = {
    "HOTPOT": ("火锅", "海底捞", "捞王", "串串", "涮肉", "椰子鸡", "牛油", "铜锅"),
    "BBQ": ("烤肉", "烧烤", "烤串", "烤羊", "炭烤", "炙子", "韩式烤肉"),
    "SICHUAN_HUNAN": ("川菜", "湘菜", "渝", "成都", "重庆", "酸菜鱼", "水煮鱼", "小炒", "毛血旺"),
    "CANTON_ZHEJIANG": ("粤菜", "茶餐厅", "早茶", "顺德", "杭帮", "江浙", "本帮", "苏帮", "港式"),
    "REGIONAL_CN": ("西北", "东北", "云南", "贵州", "徽菜", "鲁菜", "闽菜", "潮汕", "新疆", "中餐"),
    "BUFFET": ("自助", "放题", "烤肉自助", "海鲜自助"),
    "JAPANESE_KOREAN": ("日料", "寿司", "拉面", "居酒屋", "寿喜烧", "韩餐", "韩国", "烤肉", "石锅"),
    "WESTERN": ("西餐", "牛排", "披萨", "意面", "汉堡", "法餐", "餐吧", "brunch"),
    "KTV": ("ktv", "量贩", "唱吧", "麦克风", "歌城"),
    "BOARD_GAME": ("桌游", "剧本杀", "狼人杀", "密室", "三国杀", "卡牌"),
    "BILLIARDS": ("台球", "桌球", "斯诺克", "球房"),
    "ARCADE_CAFE": ("电玩", "抓娃娃", "网咖", "电竞", "vr", "游戏厅"),
    "CINEMA": ("影城", "电影院", "影院", "imax", "私人影院"),
    "COFFEE_TEA_DESSERT": ("咖啡", "茶饮", "奶茶", "甜品", "烘焙", "蛋糕", "茶馆", "茶室", "cafe", "coffee"),
    "LOUNGE_BAR": ("酒吧", "清吧", "精酿", "小酒馆", "酒廊", "livehouse", "bar", "pub"),
    "MUSEUM_PARK": ("博物馆", "美术馆", "展览", "艺术", "公园", "植物园", "书店"),
}

OUTDOOR_TYPECODE_PREFIXES: tuple[str, ...] = ("1101", "1102")
OUTDOOR_KEYWORDS: tuple[str, ...] = (
    "公园",
    "植物园",
    "露天",
    "露营",
    "草坪",
    "湖畔",
    "江边",
    "沙滩",
    "步道",
    "户外",
    "广场集市",
    "夜市",
)

FAST_FOOD_TYPECODES: tuple[str, ...] = ("0503",)
FAST_FOOD_KEYWORDS: tuple[str, ...] = (
    "肯德基",
    "麦当劳",
    "华莱士",
    "汉堡王",
    "德克士",
    "沙县小吃",
    "黄焖鸡米饭",
    "快餐",
    "便当",
    "盖浇饭",
    "蜜雪冰城",
    "绝味鸭脖",
    "周黑鸭",
    "正新鸡排",
)

_SPICY_HEAVY_KEYWORDS = ("麻辣", "川菜", "湘菜", "毛血旺", "水煮", "辣卤", "串串", "干锅", "红油", "重辣")
_NO_SPICY_SAFE_KEYWORDS = (
    "粤菜",
    "茶餐厅",
    "早茶",
    "杭帮",
    "本帮",
    "江浙",
    "日料",
    "寿司",
    "拉面",
    "西餐",
    "牛排",
    "咖啡",
    "甜品",
    "茶室",
    "茶馆",
    "奶茶",
    "烘焙",
    "清汤",
    "菌菇",
    "椰子鸡",
    "潮汕",
    "自助",
    "烤肉",
    "涮肉",
    "粥",
)
_SEAFOOD_ONLY_KEYWORDS = ("海鲜", "刺身", "生蚝", "螃蟹", "大闸蟹", "龙虾", "烤鱼", "酸菜鱼", "水产", "日料", "寿司")
_HALAL_KEYWORDS = ("清真", "halal", "兰拉", "伊", "回民", "穆斯林")
_BEEF_LAMB_HEAVY_KEYWORDS = ("潮汕牛肉", "牛肉火锅", "牛排", "牛杂", "烤全羊", "羊肉", "手抓羊", "涮肉", "肥牛")
_VEGETARIAN_OK_KEYWORDS = (
    "素食",
    "斋",
    "轻食",
    "沙拉",
    "咖啡",
    "甜品",
    "茶",
    "烘焙",
    "自助",
    "菌菇",
    "面馆",
    "粥",
    "粤菜",
    "江浙",
    "杭帮",
    "本帮",
    "西餐",
    "日料",
    "火锅",
)
_ALCOHOL_HEAVY_KEYWORDS = ("酒吧", "精酿", "小酒馆", "清吧", "酒廊", "livehouse", "居酒屋", "izakaya", "bar", "pub")

DEPRECATED_SCORE_BREAKDOWN: dict[str, int] = {
    "fairness_score": 0,
    "budget_score": 0,
    "preference_score": 0,
    "quality_score": 0,
    "bonus_score": 0,
}
DEFAULT_CLEAR_MAX_WALK_METERS = 800
DEFAULT_RAIN_MAX_WALK_METERS = 500
WALK_DETOUR_FACTOR = 1.35
WALK_METERS_PER_SECOND = 70.0 / 60.0  # ~4.2 km/h matching architecture.md §5.3


def haversine_meters(lat1: float, lng1: float, lat2: float, lng2: float) -> float:
    """Great-circle distance in meters between two GCJ-02 coordinates."""
    r = 6_371_000.0
    phi1 = math.radians(lat1)
    phi2 = math.radians(lat2)
    d_phi = math.radians(lat2 - lat1)
    d_lam = math.radians(lng2 - lng1)
    a = math.sin(d_phi / 2.0) ** 2 + math.cos(phi1) * math.cos(phi2) * math.sin(d_lam / 2.0) ** 2
    return 2.0 * r * math.atan2(math.sqrt(a), math.sqrt(max(0.0, 1.0 - a)))


def estimate_walk_seconds(lat1: float, lng1: float, lat2: float, lng2: float) -> int:
    """Deterministic walk duration in seconds using architecture §5.3 formula."""
    meters = haversine_meters(lat1, lng1, lat2, lng2)
    if meters <= 0.0:
        return 0
    return int(round(meters * WALK_DETOUR_FACTOR / WALK_METERS_PER_SECOND))


def meters_to_max_walk_seconds(max_walk_meters: int) -> int:
    """Convert max straight-line walk radius in meters to walk-second threshold."""
    return int(round(max(0, max_walk_meters) * WALK_DETOUR_FACTOR / WALK_METERS_PER_SECOND))


def is_same_mall_complex(dining_poi: dict[str, Any], after_poi: dict[str, Any] | None) -> bool:
    """Return True strictly when BOTH POIs carry identical non-empty indoor_cpid."""
    if not after_poi:
        return False
    d_raw = dining_poi.get("indoor_cpid")
    a_raw = after_poi.get("indoor_cpid")
    d_cpid = str(d_raw).strip() if d_raw is not None else ""
    a_cpid = str(a_raw).strip() if a_raw is not None else ""
    return bool(d_cpid and a_cpid and d_cpid == a_cpid)


def infer_category_group(typecode: str, fallback: str = "DINING") -> str:
    """Map an Amap POI typecode to the closed CategoryGroup enum."""
    code = (typecode or "").strip()
    if not code:
        return fallback
    for prefix in (code[:6], code[:4]):
        if prefix in TYPECODE_TO_CATEGORY_GROUP:
            return TYPECODE_TO_CATEGORY_GROUP[prefix]
    if code.startswith("0505"):
        return "LIGHT_SOCIAL"
    if code.startswith("05"):
        return "DINING"
    if code.startswith("08"):
        return "ENTERTAINMENT"
    if code.startswith(("11", "14")):
        return "LIGHT_SOCIAL"
    return fallback


def format_cost_display(avg_cost: int | None) -> str:
    """Honest user-facing price label; never renders 0 for unknown prices."""
    if avg_cost is None or avg_cost <= 0:
        return "人均待定"
    return f"¥{int(avg_cost)}/人"


def format_opentime_display(opentime_raw: str | None) -> str:
    """Honest user-facing opening hours label."""
    if opentime_raw and str(opentime_raw).strip():
        return str(opentime_raw).strip()
    return "营业时间建议致电确认"


def build_nav_uri(name: str, gcj02_lat: float, gcj02_lng: float) -> str:
    """Build GCJ-02 explicit Amap navigation URI (dev=0)."""
    encoded = quote((name or "目的地").strip(), safe="")
    return (
        "https://uri.amap.com/navigation"
        f"?to={gcj02_lng:.6f},{gcj02_lat:.6f},{encoded}"
        "&mode=car&policy=1&src=gatherpoint&coordinate=gaode&callnative=1&dev=0"
    )


def _poi_text(poi: dict[str, Any]) -> str:
    return f"{poi.get('name') or ''} {poi.get('keytag') or ''} {poi.get('address') or ''}".lower()


def _matches_any(text: str, keywords: tuple[str, ...]) -> bool:
    return any(kw.lower() in text for kw in keywords)


def rule_tag_poi(poi: dict[str, Any]) -> dict[str, Any]:
    """Deterministic rule-based POI semantic tagger (fallback when LLM is unavailable/fails).

    Sets `tag_source="RULE_FALLBACK"` and `ai_expires_at=None` so rule tags never masquerade
    as 30-day cached LLM tags.
    """
    typecode = str(poi.get("typecode") or "").strip()
    category_group = str(poi.get("category_group") or infer_category_group(typecode))
    name_key = f"{poi.get('name') or ''} {poi.get('keytag') or ''}".lower()
    indoor_cpid = str(poi.get("indoor_cpid") or "").strip()
    avg_cost = poi.get("avg_cost")
    rating = poi.get("rating")
    opentime = str(poi.get("opentime_raw") or "").lower()

    # Group friendliness: exclude fast food at rule layer as well
    is_fast_food = (
        category_group == "DINING"
        and (typecode.startswith(FAST_FOOD_TYPECODES) or _matches_any(name_key, FAST_FOOD_KEYWORDS))
    )
    is_group_friendly = not is_fast_food

    # Indoor / outdoor classification
    if indoor_cpid:
        indoor_flag = "MALL_COMPLEX"
    elif typecode.startswith(OUTDOOR_TYPECODE_PREFIXES) or _matches_any(name_key, OUTDOOR_KEYWORDS):
        indoor_flag = "OUTDOOR"
    elif category_group in ("DINING", "ENTERTAINMENT") or typecode.startswith(
        ("0501", "0502", "0504", "0505", "0506", "0507", "0508", "0509", "0801", "0803", "0806", "1401", "1402")
    ):
        indoor_flag = "INDOOR"
    else:
        indoor_flag = "UNKNOWN"

    # Conservative dietary compatibility tags
    dietary_tags: list[str] = []
    is_alcohol_heavy = _matches_any(name_key, _ALCOHOL_HEAVY_KEYWORDS)
    is_spicy_heavy = _matches_any(name_key, _SPICY_HEAVY_KEYWORDS)
    is_seafood_heavy = _matches_any(name_key, _SEAFOOD_ONLY_KEYWORDS)
    is_beef_lamb_heavy = _matches_any(name_key, _BEEF_LAMB_HEAVY_KEYWORDS)

    if category_group == "DINING":
        if not is_spicy_heavy or _matches_any(name_key, _NO_SPICY_SAFE_KEYWORDS):
            dietary_tags.append("COMPAT_NO_SPICY")
        if not is_seafood_heavy:
            dietary_tags.append("COMPAT_NO_SEAFOOD")
        if _matches_any(name_key, _HALAL_KEYWORDS):
            dietary_tags.append("COMPAT_HALAL")
        if not is_beef_lamb_heavy:
            dietary_tags.append("COMPAT_NO_BEEF_LAMB")
        if _matches_any(name_key, _VEGETARIAN_OK_KEYWORDS) and not is_seafood_heavy:
            dietary_tags.append("COMPAT_VEGETARIAN")
        if not is_alcohol_heavy:
            dietary_tags.append("COMPAT_NO_ALCOHOL")
    else:
        # Entertainment & light social venues are generally compatible with food restrictions,
        # except bars/pubs fail NO_ALCOHOL.
        dietary_tags.extend(
            ["COMPAT_NO_SPICY", "COMPAT_NO_SEAFOOD", "COMPAT_NO_BEEF_LAMB", "COMPAT_VEGETARIAN"]
        )
        if not is_alcohol_heavy:
            dietary_tags.append("COMPAT_NO_ALCOHOL")

    # Vibe tags (strictly from closed VibeTag enum)
    vibe_tags: list[str] = []
    if indoor_flag == "MALL_COMPLEX":
        vibe_tags.append("MALL_INDOOR")
    if isinstance(avg_cost, (int, float)) and 0 < avg_cost <= 65:
        vibe_tags.append("STUDENT_BUDGET")
    if isinstance(rating, (int, float)) and rating >= 4.4 and is_group_friendly:
        vibe_tags.append("GROUP_FAVORITE")
    if _matches_any(name_key, ("咖啡", "茶", "桌游", "西餐", "粤菜", "杭帮", "甜品", "私房")):
        vibe_tags.append("GOOD_FOR_CHAT")
    if _matches_any(name_key, ("火锅", "烤肉", "烧烤", "ktv", "酒吧", "电玩", "串串")):
        vibe_tags.append("LIVELY")
    if _matches_any(name_key, ("咖啡", "茶室", "茶馆", "书店", "影城", "博物馆", "美术馆", "清吧")):
        vibe_tags.append("QUIET_COZY")
    if _matches_any(name_key, ("包厢", "包间", "ktv", "桌游", "剧本杀", "私密", "私人影院")):
        vibe_tags.append("PRIVATE_BOOTH")
    if (
        is_alcohol_heavy
        or _matches_any(name_key, ("烧烤", "ktv", "宵夜", "夜宵"))
        or any(tok in opentime for tok in ("23:", "00:", "01:", "02:", "24小时"))
    ):
        vibe_tags.append("LATE_NIGHT_OK")

    return {
        "is_group_friendly": is_group_friendly,
        "dietary_tags": sorted(set(dietary_tags)),
        "vibe_tags": sorted(set(vibe_tags)),
        "indoor_flag": indoor_flag,
        "tag_source": "RULE_FALLBACK",
        "ai_expires_at": None,
    }


def estimate_commute(
    origin_lat: float,
    origin_lng: float,
    dest_lat: float,
    dest_lng: float,
    travel_mode: str,
    drive_sec: int | None = None,
    drive_dist_m: int | None = None,
    walk_sec: int | None = None,
    walk_dist_m: int | None = None,
    transit_info: dict[str, Any] | None = None,
) -> dict[str, Any]:
    """Normalize commute duration/distance/fare across the 4 party TravelMode values."""
    straight_m = haversine_meters(origin_lat, origin_lng, dest_lat, dest_lng)
    degradations: list[str] = []
    mode = (travel_mode or "TRANSIT").upper()

    est_drive_dist = int(drive_dist_m) if drive_dist_m and drive_dist_m > 0 else int(round(straight_m * 1.3))
    est_drive_sec = (
        int(drive_sec)
        if drive_sec and drive_sec > 0
        else max(60, int(round(est_drive_dist / 7.8)))  # ~28 km/h urban avg
    )

    if mode == "WALKING":
        dist_m = int(walk_dist_m) if walk_dist_m and walk_dist_m > 0 else int(round(straight_m * WALK_DETOUR_FACTOR))
        dur_s = int(walk_sec) if walk_sec and walk_sec > 0 else estimate_walk_seconds(origin_lat, origin_lng, dest_lat, dest_lng)
        dur_s = max(60, dur_s)
        cost_yuan: float | None = 0.0
    elif mode == "DRIVING":
        dist_m = est_drive_dist
        dur_s = max(60, est_drive_sec)
        cost_yuan = None
    elif mode == "TAXI":
        dist_m = est_drive_dist
        dur_s = max(60, est_drive_sec)
        km = dist_m / 1000.0
        cost_yuan = round(13.0 + max(0.0, km - 3.0) * 2.6, 1)
    else:
        # TRANSIT (default)
        if isinstance(transit_info, dict) and int(transit_info.get("duration_seconds") or 0) > 0:
            dur_s = max(60, int(transit_info["duration_seconds"]))
            dist_m = int(transit_info.get("distance_meters") or est_drive_dist)
            raw_cost = transit_info.get("estimate_cost_yuan")
            cost_yuan = float(raw_cost) if raw_cost is not None else None
        else:
            dur_s = max(60, int(round(est_drive_sec * 1.4)))
            dist_m = est_drive_dist
            cost_yuan = None
            degradations.append("AMAP_TRANSIT_FALLBACK_DRIVE")

    return {
        "duration_seconds": dur_s,
        "duration_minutes": max(1, int(round(dur_s / 60.0))),
        "distance_meters": max(0, dist_m),
        "estimate_cost_yuan": cost_yuan,
        "degradations": degradations,
    }


def compute_fairness_metrics(member_commutes: list[dict[str, Any]]) -> tuple[float, int, float, float]:
    """Compute barrel-effect cost = 0.5*max + 0.3*avg + 0.2*stddev (in minutes)."""
    if not member_commutes:
        return 0.0, 0, 0.0, 0.0
    mins = [float(c["duration_minutes"]) for c in member_commutes]
    max_m = max(mins)
    avg_m = sum(mins) / len(mins)
    std_m = statistics.pstdev(mins) if len(mins) >= 2 else 0.0
    cost = 0.5 * max_m + 0.3 * avg_m + 0.2 * std_m
    return round(cost, 2), int(round(max_m)), round(avg_m, 1), round(std_m, 1)


def collect_active_constraints(
    active_participants: list[dict[str, Any]],
    session_mode: str,
    weather_is_rainy: bool,
    relaxation_patch: dict[str, Any] | None = None,
) -> dict[str, Any]:
    """Compute effective deterministic constraints from active participants + optional relaxation patch."""
    patch = relaxation_patch or {}
    raw_min_budget = min((int(p["budget_max"]) for p in active_participants), default=120)
    override_budget = patch.get("override_min_budget")
    effective_budget_cap = int(override_budget) if override_budget is not None else raw_min_budget

    override_mode = patch.get("override_mode")
    effective_mode = str(override_mode) if override_mode in ("DINING_ONLY", "COMBO") else str(session_mode)

    default_walk_m = DEFAULT_RAIN_MAX_WALK_METERS if weather_is_rainy else DEFAULT_CLEAR_MAX_WALK_METERS
    override_walk_m = patch.get("max_walk_meters")
    max_walk_meters = int(override_walk_m) if override_walk_m is not None else default_walk_m

    hard_avoid_tags: set[str] = set()
    prefer_categories: set[str] = set()
    for p in active_participants:
        for tag in p.get("hard_avoid_tags") or ():
            hard_avoid_tags.add(str(tag))
        for pref in p.get("prefer_categories") or ():
            prefer_categories.add(str(pref))

    allow_unknown_cost = True if patch.get("allow_unknown_cost") is None else bool(patch["allow_unknown_cost"])
    ignore_soft_preferences = bool(patch.get("ignore_soft_preferences") or False)

    return {
        "effective_mode": effective_mode,
        "effective_budget_cap": effective_budget_cap,
        "raw_min_budget": raw_min_budget,
        "hard_avoid_tags": sorted(hard_avoid_tags),
        "prefer_categories": sorted(prefer_categories),
        "weather_is_rainy": bool(weather_is_rainy),
        "max_walk_meters": max_walk_meters,
        "max_walk_seconds": meters_to_max_walk_seconds(max_walk_meters),
        "allow_unknown_cost": allow_unknown_cost,
        "ignore_soft_preferences": ignore_soft_preferences,
    }


def _poi_satisfies_hard_avoids(poi: dict[str, Any], hard_avoid_tags: list[str] | set[str], *, after_mode: bool = False) -> bool:
    if not hard_avoid_tags:
        return True
    dietary = set(poi.get("dietary_tags") or ())
    for avoid in hard_avoid_tags:
        if after_mode and avoid not in ("NO_ALCOHOL",):
            # After-party venues (KTV/cinema/board game) still respect NO_ALCOHOL strictly;
            # skip food-only avoids if the venue isn't DINING and doesn't serve restricted food.
            if poi.get("category_group") != "DINING":
                continue
        compat = HARD_AVOID_TO_COMPAT.get(avoid)
        if compat and compat not in dietary:
            return False
    return True


def _preference_match_count(poi: dict[str, Any], prefer_categories: list[str] | set[str]) -> int:
    if not prefer_categories:
        return 0
    text = _poi_text(poi)
    hits = 0
    for pref in prefer_categories:
        kws = PREFER_CATEGORY_KEYWORDS.get(pref, ())
        if kws and _matches_any(text, kws):
            hits += 1
    return hits


def to_poi_detail_dict(poi: dict[str, Any], whitelist_ids: set[str] | None = None) -> dict[str, Any]:
    """Serialize a cached POI dict into an OpenAPI `PoiDetail`-compatible dict."""
    avg_cost = poi.get("avg_cost")
    clean_cost = int(avg_cost) if isinstance(avg_cost, (int, float)) and avg_cost > 0 else None
    lat = float(poi["gcj02_lat"])
    lng = float(poi["gcj02_lng"])
    name = str(poi["name"])
    poi_id = str(poi["poi_id"])
    wl = whitelist_ids or set()
    return {
        "poi_id": poi_id,
        "name": name,
        "category_group": str(poi.get("category_group") or "DINING"),
        "typecode": str(poi.get("typecode") or ""),
        "gcj02_lat": lat,
        "gcj02_lng": lng,
        "business_area": poi.get("business_area") or None,
        "indoor_cpid": poi.get("indoor_cpid") or None,
        "floor_display": poi.get("floor_display") or None,
        "address": str(poi.get("address") or ""),
        "tel": poi.get("tel") or None,
        "rating": float(poi["rating"]) if poi.get("rating") is not None else None,
        "avg_cost": clean_cost,
        "cost_display": format_cost_display(clean_cost),
        "photo_urls": list(poi.get("photo_urls") or []),
        "opentime_raw": poi.get("opentime_raw") or None,
        "opentime_display": format_opentime_display(poi.get("opentime_raw")),
        "is_group_friendly": poi.get("is_group_friendly"),
        "indoor_flag": str(poi.get("indoor_flag") or "UNKNOWN"),
        "dietary_tags": list(poi.get("dietary_tags") or []),
        "vibe_tags": list(poi.get("vibe_tags") or []),
        "tag_source": poi.get("tag_source") or None,
        "is_whitelisted": poi_id in wl,
        "amap_nav_uri": build_nav_uri(name, lat, lng),
    }


def _compute_cost_fields(
    dining: dict[str, Any],
    after: dict[str, Any] | None,
    budget_cap: int,
) -> tuple[int | None, bool, str]:
    d_raw = dining.get("avg_cost")
    d_cost = int(d_raw) if isinstance(d_raw, (int, float)) and d_raw > 0 else None
    if after is None:
        if d_cost is not None:
            return d_cost, True, f"人均约 ¥{d_cost}（守住最低预算 ¥{budget_cap}）"
        return None, False, "人均待定"

    a_raw = after.get("avg_cost")
    a_cost = int(a_raw) if isinstance(a_raw, (int, float)) and a_raw > 0 else None
    if d_cost is not None and a_cost is not None:
        total = d_cost + a_cost
        return total, True, f"人均约 ¥{total}（正餐 ¥{d_cost} + 续摊 ¥{a_cost}）"
    if d_cost is not None and a_cost is None:
        return d_cost, False, f"正餐 ¥{d_cost} + 续摊人均待定"
    if d_cost is None and a_cost is not None:
        return a_cost, False, f"正餐人均待定 + 续摊 ¥{a_cost}"
    return None, False, "正餐与续摊均人均待定"


def _valid_positive_cost(poi: dict[str, Any]) -> int | None:
    raw = poi.get("avg_cost")
    if isinstance(raw, (int, float)) and raw > 0:
        return int(raw)
    return None


def _valid_positive_rating(poi: dict[str, Any]) -> float | None:
    raw = poi.get("rating")
    if isinstance(raw, (int, float)) and raw > 0:
        return float(raw)
    return None


def compute_score_breakdown_and_reasons(
    *,
    dining: dict[str, Any],
    after: dict[str, Any] | None,
    member_commutes: list[dict[str, Any]],
    constraints: dict[str, Any],
    whitelist_ids: set[str],
    same_mall: bool,
    walk_seconds: int | None,
) -> tuple[int, dict[str, int], list[str], int | None, bool, str, list[str]]:
    """Build deterministic factual reasons and cost/degradation metadata.

    Cross-dimension quantitative scoring (35/25/20/15/5 and -15 penalty) is retired:
    legacy `match_score` and `score_breakdown` return zero placeholders strictly for
    OpenAPI/SQLite/Room wire compatibility.
    """
    budget_cap = int(constraints["effective_budget_cap"])
    weather_is_rainy = bool(constraints["weather_is_rainy"])
    hard_avoids = constraints["hard_avoid_tags"]

    _, max_min, avg_min, _ = compute_fairness_metrics(member_commutes)
    total_cost, cost_complete, cost_display = _compute_cost_fields(dining, after, budget_cap)
    is_wl = str(dining["poi_id"]) in whitelist_ids or (after is not None and str(after["poi_id"]) in whitelist_ids)

    degradations: list[str] = []
    if not cost_complete:
        degradations.append("COST_UNKNOWN_INCLUDED")

    # Human-readable Chinese factual explanations (zero engineering jargon, zero synthetic scores)
    reasons: list[str] = []
    if member_commutes:
        reasons.append(f"全员最长路程约 {max_min} 分钟，平均约 {avg_min:.0f} 分钟")
    if same_mall:
        reasons.append("正餐与续摊在同一商场室内，转场不用风吹雨淋")
    elif after is not None and walk_seconds is not None:
        walk_min = max(1, int(round(walk_seconds / 60.0)))
        reasons.append(f"两站步行约 {walk_min} 分钟，衔接轻松")
    if hard_avoids:
        reasons.append("已按全员忌口严格筛选")
    if cost_complete and total_cost is not None:
        reasons.append(f"人均约 ¥{total_cost}，在预算 ¥{budget_cap} 内")
    else:
        reasons.append("含人均待定门店，出发前建议致电确认消费")
    if is_wl:
        reasons.append("命中你的红榜常去好店")
    if weather_is_rainy and dining.get("indoor_flag") in ("INDOOR", "MALL_COMPLEX"):
        reasons.append("当前天气不适户外，已优先安排室内场地")

    return 0, dict(DEPRECATED_SCORE_BREAKDOWN), reasons, total_cost, cost_complete, cost_display, degradations


def _dining_lex_key(
    poi: dict[str, Any],
    *,
    whitelist_ids: set[str],
    prefer_categories: list[str] | set[str],
    ignore_soft: bool,
    weather_is_rainy: bool,
) -> tuple[int, int, int, int, float, int, str]:
    """Strict zero-weight total-order tuple for dining POIs (smaller sorts first)."""
    poi_id = str(poi.get("poi_id") or "")
    avg_cost = _valid_positive_cost(poi)
    has_cost = avg_cost is not None
    pref_hits = 0 if ignore_soft else _preference_match_count(poi, prefer_categories)
    if weather_is_rainy:
        indoor_flag = str(poi.get("indoor_flag") or "")
        indoor_rank = 0 if indoor_flag == "MALL_COMPLEX" else (1 if indoor_flag == "INDOOR" else 2)
    else:
        indoor_rank = 0
    rating = _valid_positive_rating(poi)
    return (
        0 if has_cost else 1,
        0 if poi_id in whitelist_ids else 1,
        -pref_hits,
        indoor_rank,
        -(rating if rating is not None else -1.0),
        avg_cost if avg_cost is not None else 10**9,
        poi_id,
    )


def filter_and_score_dining_pois(
    pois: list[dict[str, Any]],
    *,
    blacklist_ids: set[str],
    whitelist_ids: set[str],
    constraints: dict[str, Any],
) -> list[dict[str, Any]]:
    """Apply all hard invariants to DINING POIs and sort by zero-weight factual tuples."""
    budget_cap = int(constraints["effective_budget_cap"])
    hard_avoids = constraints["hard_avoid_tags"]
    weather_is_rainy = bool(constraints["weather_is_rainy"])
    allow_unknown_cost = bool(constraints["allow_unknown_cost"])
    prefer_categories = constraints["prefer_categories"]
    ignore_soft = bool(constraints["ignore_soft_preferences"])

    passed: list[tuple[tuple[int, int, int, int, float, int, str], dict[str, Any]]] = []
    for poi in pois:
        poi_id = str(poi.get("poi_id") or "")
        if not poi_id or poi_id in blacklist_ids:
            continue
        if poi.get("category_group") != "DINING":
            continue
        if poi.get("is_group_friendly") is False:
            continue
        if weather_is_rainy and poi.get("indoor_flag") == "OUTDOOR":
            continue
        if not _poi_satisfies_hard_avoids(poi, hard_avoids, after_mode=False):
            continue

        avg_cost = _valid_positive_cost(poi)
        if avg_cost is not None:
            if avg_cost > budget_cap:
                continue
        elif not allow_unknown_cost:
            continue

        sort_key = _dining_lex_key(
            poi,
            whitelist_ids=whitelist_ids,
            prefer_categories=prefer_categories,
            ignore_soft=ignore_soft,
            weather_is_rainy=weather_is_rainy,
        )
        passed.append((sort_key, poi))

    passed.sort(key=lambda item: item[0])
    return [item[1] for item in passed]


def _after_lex_key(
    poi: dict[str, Any],
    *,
    same_mall: bool,
    walk_sec: int,
    whitelist_ids: set[str],
    prefer_categories: list[str] | set[str],
    ignore_soft: bool,
) -> tuple[int, int, int, int, int, float, int, str]:
    """Strict zero-weight total-order tuple for after-party POIs (smaller sorts first)."""
    poi_id = str(poi.get("poi_id") or "")
    avg_cost = _valid_positive_cost(poi)
    has_cost = avg_cost is not None
    pref_hits = 0 if ignore_soft else _preference_match_count(poi, prefer_categories)
    rating = _valid_positive_rating(poi)
    return (
        0 if same_mall else 1,
        0 if has_cost else 1,
        0 if poi_id in whitelist_ids else 1,
        -pref_hits,
        walk_sec,
        -(rating if rating is not None else -1.0),
        avg_cost if avg_cost is not None else 10**9,
        poi_id,
    )


def filter_and_score_after_pois(
    pois: list[dict[str, Any]],
    *,
    anchor_dining: dict[str, Any],
    blacklist_ids: set[str],
    whitelist_ids: set[str],
    constraints: dict[str, Any],
) -> list[tuple[dict[str, Any], bool, int]]:
    """Apply hard invariants to AFTER-party POIs relative to a dining anchor.

    Returns list of `(poi, same_mall_complex, walk_seconds)` sorted by zero-weight factual tuples.
    """
    budget_cap = int(constraints["effective_budget_cap"])
    hard_avoids = constraints["hard_avoid_tags"]
    weather_is_rainy = bool(constraints["weather_is_rainy"])
    max_walk_seconds = int(constraints["max_walk_seconds"])
    allow_unknown_cost = bool(constraints["allow_unknown_cost"])
    prefer_categories = constraints["prefer_categories"]
    ignore_soft = bool(constraints["ignore_soft_preferences"])

    d_id = str(anchor_dining.get("poi_id") or "")
    d_lat = float(anchor_dining["gcj02_lat"])
    d_lng = float(anchor_dining["gcj02_lng"])
    d_cost = _valid_positive_cost(anchor_dining)

    candidates: list[tuple[tuple[int, int, int, int, int, float, int, str], dict[str, Any], bool, int]] = []
    for poi in pois:
        poi_id = str(poi.get("poi_id") or "")
        if not poi_id or poi_id == d_id or poi_id in blacklist_ids:
            continue
        if poi.get("category_group") not in ("ENTERTAINMENT", "LIGHT_SOCIAL"):
            continue
        if weather_is_rainy and poi.get("indoor_flag") == "OUTDOOR":
            continue
        if not _poi_satisfies_hard_avoids(poi, hard_avoids, after_mode=True):
            continue

        same_mall = is_same_mall_complex(anchor_dining, poi)
        walk_sec = estimate_walk_seconds(d_lat, d_lng, float(poi["gcj02_lat"]), float(poi["gcj02_lng"]))
        if not same_mall and walk_sec > max_walk_seconds:
            continue

        a_cost = _valid_positive_cost(poi)
        if a_cost is not None:
            if a_cost > budget_cap:
                continue
            if d_cost is not None and (d_cost + a_cost) > budget_cap:
                continue
        elif not allow_unknown_cost:
            continue

        sort_key = _after_lex_key(
            poi,
            same_mall=same_mall,
            walk_sec=walk_sec,
            whitelist_ids=whitelist_ids,
            prefer_categories=prefer_categories,
            ignore_soft=ignore_soft,
        )
        candidates.append((sort_key, poi, same_mall, walk_sec))

    candidates.sort(key=lambda item: item[0])
    return [(c[1], c[2], c[3]) for c in candidates]


def _candidate_entry_lex_key(entry: dict[str, Any]) -> tuple[int, int, int, int, float, int, str]:
    """Primary zero-weight total-order tuple for paired plan candidates (smaller sorts first)."""
    cost_complete = bool(entry.get("cost_complete_flag"))
    total_cost = entry.get("total_cost_estimate")
    valid_cost = int(total_cost) if (cost_complete and isinstance(total_cost, (int, float)) and total_cost > 0) else 10**9
    dining_rating = entry.get("dining_rating")
    return (
        0 if cost_complete else 1,
        0 if entry.get("same_mall_complex") else 1,
        0 if entry.get("is_whitelisted") else 1,
        -int(entry.get("pref_hits") or 0),
        -(float(dining_rating) if isinstance(dining_rating, (int, float)) and dining_rating > 0 else -1.0),
        valid_cost,
        str(entry["dining"]["poi_id"]),
    )


def score_and_rank_candidates(
    *,
    dining_pois: list[dict[str, Any]],
    after_pois: list[dict[str, Any]],
    member_commutes: list[dict[str, Any]],
    constraints: dict[str, Any],
    whitelist_ids: set[str],
    blacklist_ids: set[str],
    pool_limit: int = 15,
) -> tuple[list[dict[str, Any]], dict[str, Any]]:
    """Pair dining (+ optional after-party) candidates and build zero-weight ranked plans + swap pool.

    Returns `(ranked_entries, candidate_pool)` where `candidate_pool` has keys
    `dining_ids` and `after_ids` (up to `pool_limit` verified poi_ids each).
    """
    filtered_dining = filter_and_score_dining_pois(
        dining_pois,
        blacklist_ids=blacklist_ids,
        whitelist_ids=whitelist_ids,
        constraints=constraints,
    )
    if not filtered_dining:
        return [], {"dining_ids": [], "after_ids": []}

    effective_mode = str(constraints["effective_mode"])
    prefer_categories = constraints["prefer_categories"]
    ignore_soft = bool(constraints["ignore_soft_preferences"])
    ranked: list[dict[str, Any]] = []
    pool_after_ids: list[str] = []
    seen_after: set[str] = set()

    if effective_mode == "DINING_ONLY":
        for d_poi in filtered_dining[:pool_limit]:
            score, breakdown, reasons, total_cost, complete, display, degs = compute_score_breakdown_and_reasons(
                dining=d_poi,
                after=None,
                member_commutes=member_commutes,
                constraints=constraints,
                whitelist_ids=whitelist_ids,
                same_mall=False,
                walk_seconds=None,
            )
            pref_hits = 0 if ignore_soft else _preference_match_count(d_poi, prefer_categories)
            ranked.append(
                {
                    "dining": d_poi,
                    "after": None,
                    "same_mall_complex": False,
                    "walk_seconds_between": None,
                    "match_score": score,
                    "score_breakdown": breakdown,
                    "explain_reasons": reasons,
                    "total_cost_estimate": total_cost,
                    "cost_complete_flag": complete,
                    "total_cost_display": display,
                    "degradations": degs,
                    "is_whitelisted": str(d_poi["poi_id"]) in whitelist_ids,
                    "pref_hits": pref_hits,
                    "dining_rating": _valid_positive_rating(d_poi),
                }
            )
    else:
        for d_poi in filtered_dining[:pool_limit]:
            after_matches = filter_and_score_after_pois(
                after_pois,
                anchor_dining=d_poi,
                blacklist_ids=blacklist_ids,
                whitelist_ids=whitelist_ids,
                constraints=constraints,
            )
            if not after_matches:
                continue
            for a_poi, _, _ in after_matches[:pool_limit]:
                aid = str(a_poi["poi_id"])
                if aid not in seen_after and len(pool_after_ids) < pool_limit:
                    seen_after.add(aid)
                    pool_after_ids.append(aid)

            best_after, same_mall, walk_sec = after_matches[0]
            score, breakdown, reasons, total_cost, complete, display, degs = compute_score_breakdown_and_reasons(
                dining=d_poi,
                after=best_after,
                member_commutes=member_commutes,
                constraints=constraints,
                whitelist_ids=whitelist_ids,
                same_mall=same_mall,
                walk_seconds=walk_sec,
            )
            pref_hits = (
                0
                if ignore_soft
                else _preference_match_count(d_poi, prefer_categories)
                + _preference_match_count(best_after, prefer_categories)
            )
            is_wl = str(d_poi["poi_id"]) in whitelist_ids or str(best_after["poi_id"]) in whitelist_ids
            ranked.append(
                {
                    "dining": d_poi,
                    "after": best_after,
                    "same_mall_complex": same_mall,
                    "walk_seconds_between": walk_sec,
                    "match_score": score,
                    "score_breakdown": breakdown,
                    "explain_reasons": reasons,
                    "total_cost_estimate": total_cost,
                    "cost_complete_flag": complete,
                    "total_cost_display": display,
                    "degradations": degs,
                    "is_whitelisted": is_wl,
                    "pref_hits": pref_hits,
                    "dining_rating": _valid_positive_rating(d_poi),
                }
            )

    ranked.sort(key=_candidate_entry_lex_key)
    pool_dining_ids = [str(p["poi_id"]) for p in filtered_dining[:pool_limit]]
    return ranked, {"dining_ids": pool_dining_ids, "after_ids": pool_after_ids}


def select_diverse_top_plans(
    candidate_plans: list[dict[str, Any]],
    *,
    limit: int = 3,
) -> list[dict[str, Any]]:
    """Select up to `limit` deduplicated plans across the Top-3 fair hub safe domain.

    Uses zero-weight lexicographic selection across three complementary angles:
    1) Fairest hub anchor (best commute fairness, then factual entry tuple)
    2) Lowest complete per-person budget anchor (strictly Tier-0 complete cost)
    3) Preference / whitelist / raw rating anchor
    Backfills remaining slots deterministically prioritizing distinct hubs and dining POIs.
    """
    if not candidate_plans or limit <= 0:
        return []

    def hub_fairness_key(item: dict[str, Any]) -> tuple[float, int, str]:
        hub = item["hub"]
        return (
            float(hub.get("fairness_cost", 0.0)),
            int(hub.get("max_commute_minutes", 0)),
            str(hub.get("hub_id", "")),
        )

    def dining_id(item: dict[str, Any]) -> str:
        return str(item["entry"]["dining"]["poi_id"])

    def hub_id(item: dict[str, Any]) -> str:
        return str(item["hub"]["hub_id"])

    selected: list[dict[str, Any]] = []
    used_dining_ids: set[str] = set()
    used_hub_ids: set[str] = set()

    def pick_one(pool: list[dict[str, Any]], key_fn: Any) -> None:
        if len(selected) >= limit or not pool:
            return
        chosen = min(pool, key=key_fn)
        selected.append(chosen)
        used_dining_ids.add(dining_id(chosen))
        used_hub_ids.add(hub_id(chosen))

    # Angle 1: Fairest commute hub anchor
    pick_one(
        candidate_plans,
        lambda item: (hub_fairness_key(item), _candidate_entry_lex_key(item["entry"])),
    )

    # Angle 2: Lowest complete budget anchor inside safe fair-hub domain
    complete_remaining = [
        item
        for item in candidate_plans
        if dining_id(item) not in used_dining_ids
        and bool(item["entry"].get("cost_complete_flag"))
        and isinstance(item["entry"].get("total_cost_estimate"), (int, float))
        and item["entry"]["total_cost_estimate"] > 0
    ]
    pick_one(
        complete_remaining,
        lambda item: (
            int(item["entry"]["total_cost_estimate"]),
            0 if hub_id(item) not in used_hub_ids else 1,
            hub_fairness_key(item),
            _candidate_entry_lex_key(item["entry"]),
        ),
    )

    # Angle 3: Whitelist / preference / raw rating anchor inside safe fair-hub domain
    remaining_for_quality = [
        item for item in candidate_plans if dining_id(item) not in used_dining_ids
    ]
    pick_one(
        remaining_for_quality,
        lambda item: (
            0 if item["entry"].get("is_whitelisted") else 1,
            -int(item["entry"].get("pref_hits") or 0),
            0 if item["entry"].get("dining_rating") is not None else 1,
            -(
                float(item["entry"]["dining_rating"])
                if isinstance(item["entry"].get("dining_rating"), (int, float))
                else -1.0
            ),
            0 if hub_id(item) not in used_hub_ids else 1,
            0 if item["entry"].get("cost_complete_flag") else 1,
            hub_fairness_key(item),
            dining_id(item),
        ),
    )

    # Deterministic backfill: prefer distinct hubs first, then any distinct dining POI
    if len(selected) < limit:
        ordered_rest = sorted(
            candidate_plans,
            key=lambda item: (_candidate_entry_lex_key(item["entry"]), hub_fairness_key(item)),
        )
        for item in ordered_rest:
            if len(selected) >= limit:
                break
            if dining_id(item) in used_dining_ids or hub_id(item) in used_hub_ids:
                continue
            selected.append(item)
            used_dining_ids.add(dining_id(item))
            used_hub_ids.add(hub_id(item))
        for item in ordered_rest:
            if len(selected) >= limit:
                break
            if dining_id(item) in used_dining_ids:
                continue
            selected.append(item)
            used_dining_ids.add(dining_id(item))

    return selected


def build_conflict_relaxations(
    active_participants: list[dict[str, Any]],
    session_mode: str,
    weather_is_rainy: bool,
    budget_cap: int,
    current_relaxation: dict[str, Any] | None = None,
) -> dict[str, Any]:
    """Build a human-friendly ConflictPayload with up to 3 actionable RelaxationOptions."""
    patch = current_relaxation or {}
    options: list[dict[str, Any]] = []

    effective_mode = str(patch.get("override_mode") or session_mode)
    if effective_mode == "COMBO":
        options.append(
            {
                "action_type": "SWITCH_TO_DINING_ONLY",
                "label": "切换为“仅正餐”",
                "description": "暂不打包续摊，优先把正餐定下来",
                "patch_payload": {"override_mode": "DINING_ONLY"},
            }
        )

    if len(options) < 3:
        bumped = min(5000, max(budget_cap + 30, int(round(budget_cap * 1.4 / 10.0) * 10)))
        if bumped > budget_cap:
            options.append(
                {
                    "action_type": "RAISE_MIN_BUDGET",
                    "label": f"将预算底线放宽至 ¥{bumped}",
                    "description": "覆盖更多口碑好店与吃喝组合",
                    "patch_payload": {"override_min_budget": bumped},
                }
            )

    if len(options) < 3 and effective_mode == "COMBO":
        current_walk = int(
            patch.get("max_walk_meters")
            or (DEFAULT_RAIN_MAX_WALK_METERS if weather_is_rainy else DEFAULT_CLEAR_MAX_WALK_METERS)
        )
        if current_walk < 1200:
            new_walk = 1200 if current_walk < 1000 else 1800
            options.append(
                {
                    "action_type": "ALLOW_LONGER_WALK",
                    "label": f"放宽两站步行至 {new_walk} 米",
                    "description": "扩大附近室内娱乐与茶饮咖啡备选圈",
                    "patch_payload": {"max_walk_meters": new_walk},
                }
            )

    if len(options) < 3 and patch.get("allow_unknown_cost") is False:
        options.append(
            {
                "action_type": "INCLUDE_UNKNOWN_COST",
                "label": "允许纳入人均待定门店",
                "description": "部分新开或小众门店暂无公开人均价格",
                "patch_payload": {"allow_unknown_cost": True},
            }
        )

    if len(options) < 3 and not patch.get("ignore_soft_preferences"):
        options.append(
            {
                "action_type": "RELAX_SOFT_PREFERENCES",
                "label": "放宽品类偏好加权",
                "description": "仅保留忌口与天气底线，扩大可选餐厅范围",
                "patch_payload": {"ignore_soft_preferences": True},
            }
        )

    has_avoids = any(p.get("hard_avoid_tags") for p in active_participants)
    if effective_mode == "COMBO" and weather_is_rainy:
        reason = f"当前最低预算 ¥{budget_cap} 且需兼顾室内步行限制，暂未找到满足全部条件的吃喝组合"
    elif has_avoids:
        reason = f"在当前最低预算 ¥{budget_cap} 与全员忌口要求下，暂无完全匹配的候选门店"
    else:
        reason = f"在当前最低预算 ¥{budget_cap} 范围内，暂未找到足够合适的聚会门店"

    return {
        "reason": reason,
        "relaxation_options": options[:3],
    }
