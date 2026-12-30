"""Session lifecycle, auth guards, lazy completion, carpool hints, and chat parsing."""

from __future__ import annotations

import hashlib
import hmac
import json
import math
import re
import secrets
from collections.abc import Sequence
from datetime import datetime, timedelta, timezone
from typing import Any

from fastapi import Request

from app.db.database import Database
from app.gateways import GatewayError
from app.gateways.amap import AmapGateway
from app.gateways.deepseek import DeepSeekGateway
from app.schemas.foundation import DegradationCode, ErrorCode, GeoCandidate
from app.schemas.party import (
    CarpoolHint,
    CarpoolHintType,
    CheckinItem,
    CheckinStatus,
    GenerationJobBrief,
    HardAvoidTag,
    JobStage,
    JobStatus,
    ParseChatResponse,
    ParticipantDraft,
    ParticipantItem,
    ParticipantSource,
    PoiDetail,
    PreferCategory,
    PublicConfirmedPlan,
    PublicMemberCommute,
    PublicPoiCard,
    RecommendationPlan,
    SessionMode,
    SessionStatus,
    SessionSummary,
    TimeSlot,
    TravelMode,
    WeatherSnapshot,
)

BASE32_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
MAX_PARTICIPANTS = 8
SESSION_EXPIRY_DAYS = 7
AUTO_COMPLETE_HOURS = 12
CARPOOL_RADIUS_METERS = 2500.0
_EARTH_RADIUS_METERS = 6_371_000.0

_VALID_TRAVEL_MODES = frozenset(m.value for m in TravelMode)
_VALID_HARD_AVOIDS = frozenset(t.value for t in HardAvoidTag)
_VALID_PREFER_CATS = frozenset(c.value for c in PreferCategory)

_SPEAKER_LINE_RE = re.compile(
    r"^\s*(?:[-*•]\s*|\d+[.、)）]\s*)?([^\s:：,，]{1,16})\s*[:：]\s*(.+?)\s*$"
)
_BUDGET_PATTERNS = (
    re.compile(r"(?:预算|人均|消费|上限|控制在|不超过|最多|以内)[^\d]{0,4}(\d{2,4})"),
    re.compile(r"[¥￥]\s*(\d{2,4})"),
    re.compile(r"(\d{2,4})\s*(?:元|块|以内|左右|以下|/人|一人)"),
)
_ORIGIN_PATTERNS = (
    re.compile(r"从\s*([^,，。；;\s]{2,20}?)(?:出发|过去|走|坐|打车|开车)"),
    re.compile(r"在\s*([^,，。；;\s]{2,18}?(?:地铁站|站|广场|大厦|大学|学院|校区|园区|路口))"),
    re.compile(r"([^,，。；;\s]{2,16}(?:地铁站|火车站|南站|东站|西站|北站))"),
)

_AVOID_KEYWORDS: tuple[tuple[HardAvoidTag, tuple[str, ...]], ...] = (
    (HardAvoidTag.NO_SPICY, ("不吃辣", "不能吃辣", "忌辣", "怕辣", "戒辣", "微辣也不行", "不要辣")),
    (HardAvoidTag.NO_SEAFOOD, ("不吃海鲜", "海鲜过敏", "忌海鲜", "海产过敏", "虾蟹过敏", "不吃虾", "不吃蟹")),
    (HardAvoidTag.HALAL, ("清真", "回民", "不吃猪肉", "忌猪肉", "halal")),
    (HardAvoidTag.NO_BEEF_LAMB, ("不吃牛肉", "不吃羊肉", "不吃牛羊", "忌牛羊", "不吃牛", "不吃羊")),
    (HardAvoidTag.VEGETARIAN, ("素食", "吃素", "纯素", "只吃素")),
    (HardAvoidTag.NO_ALCOHOL, ("不喝酒", "不能喝酒", "忌酒", "禁酒", "滴酒不沾", "无酒精", "开车不能喝")),
)

_PREFER_KEYWORDS: tuple[tuple[PreferCategory, tuple[str, ...]], ...] = (
    (PreferCategory.HOTPOT, ("火锅", "涮肉", "串串", "潮汕牛肉")),
    (PreferCategory.BBQ, ("烧烤", "烤肉", "烤串", "韩式烤肉")),
    (PreferCategory.SICHUAN_HUNAN, ("川菜", "湘菜", "水煮鱼", "麻辣香锅", "江湖菜")),
    (PreferCategory.CANTON_ZHEJIANG, ("粤菜", "杭帮", "江浙", "茶餐厅", "早茶", "本帮")),
    (PreferCategory.REGIONAL_CN, ("家常菜", "东北菜", "西北菜", "云南菜", "贵州菜", "炒菜")),
    (PreferCategory.BUFFET, ("自助", "海鲜自助", "烤肉自助")),
    (PreferCategory.JAPANESE_KOREAN, ("日料", "寿司", "拉面", "居酒屋", "韩餐", "石锅拌饭", "烤鱼")),
    (PreferCategory.WESTERN, ("西餐", "牛排", "披萨", "意面", "汉堡", "简餐")),
    (PreferCategory.KTV, ("ktv", "KTV", "唱歌", "麦霸", "量贩")),
    (PreferCategory.BOARD_GAME, ("桌游", "剧本杀", "狼人杀", "密室")),
    (PreferCategory.BILLIARDS, ("台球", "斯诺克", "桌球")),
    (PreferCategory.ARCADE_CAFE, ("电玩", "抓娃娃", "网咖", "主机", "xbox", "ps5")),
    (PreferCategory.CINEMA, ("电影", "影院", "看片")),
    (PreferCategory.COFFEE_TEA_DESSERT, ("咖啡", "奶茶", "甜品", "下午茶", "茶馆", "烘焙")),
    (PreferCategory.LOUNGE_BAR, ("清吧", "酒吧", "小酌", "精酿", "酒馆")),
    (PreferCategory.MUSEUM_PARK, ("博物馆", "美术馆", "展览", "公园")),
)

_QUICK_LANDMARKS_BY_CITY: dict[str, tuple[dict[str, Any], ...]] = {
    "杭州": (
        {"name": "龙翔桥(地铁站)", "address": "地铁1号线", "district": "上城区", "gcj02_lat": 30.256414, "gcj02_lng": 120.163649},
        {"name": "凤起路(地铁站)", "address": "地铁1/2号线", "district": "拱墅区", "gcj02_lat": 30.265180, "gcj02_lng": 120.165620},
        {"name": "钱江路(地铁站)", "address": "地铁2/4/9号线", "district": "上城区", "gcj02_lat": 30.252855, "gcj02_lng": 120.207808},
        {"name": "文泽路(地铁站)", "address": "地铁1号线", "district": "钱塘区", "gcj02_lat": 30.311913, "gcj02_lng": 120.346968},
        {"name": "学院路(地铁站)", "address": "地铁2/10号线", "district": "西湖区", "gcj02_lat": 30.281726, "gcj02_lng": 120.130797},
        {"name": "滨康路(地铁站)", "address": "地铁1/5号线", "district": "滨江区", "gcj02_lat": 30.181739, "gcj02_lng": 120.219496},
    ),
    "北京": (
        {"name": "国贸(地铁站)", "address": "地铁1/10号线", "district": "朝阳区", "gcj02_lat": 39.908561, "gcj02_lng": 116.461231},
        {"name": "西单(地铁站)", "address": "地铁1/4号线", "district": "西城区", "gcj02_lat": 39.907440, "gcj02_lng": 116.374072},
        {"name": "三里屯(公交站)", "address": "工体北路", "district": "朝阳区", "gcj02_lat": 39.936910, "gcj02_lng": 116.454730},
        {"name": "中关村(地铁站)", "address": "地铁4号线", "district": "海淀区", "gcj02_lat": 39.983952, "gcj02_lng": 116.316415},
        {"name": "望京(地铁站)", "address": "地铁14/15号线", "district": "朝阳区", "gcj02_lat": 39.998520, "gcj02_lng": 116.469409},
        {"name": "崇文门(地铁站)", "address": "地铁2/5号线", "district": "东城区", "gcj02_lat": 39.901053, "gcj02_lng": 116.418193},
    ),
    "上海": (
        {"name": "人民广场(地铁站)", "address": "地铁1/2/8号线", "district": "黄浦区", "gcj02_lat": 31.232784, "gcj02_lng": 121.475190},
        {"name": "静安寺(地铁站)", "address": "地铁2/7/14号线", "district": "静安区", "gcj02_lat": 31.223686, "gcj02_lng": 121.446197},
        {"name": "徐家汇(地铁站)", "address": "地铁1/9/11号线", "district": "徐汇区", "gcj02_lat": 31.194503, "gcj02_lng": 121.436877},
        {"name": "世纪大道(地铁站)", "address": "地铁2/4/6/9号线", "district": "浦东新区", "gcj02_lat": 31.228661, "gcj02_lng": 121.527213},
        {"name": "五角场(地铁站)", "address": "地铁10号线", "district": "杨浦区", "gcj02_lat": 31.298186, "gcj02_lng": 121.514543},
        {"name": "中山公园(地铁站)", "address": "地铁2/3/4号线", "district": "长宁区", "gcj02_lat": 31.217992, "gcj02_lng": 121.416779},
    ),
    "广州": (
        {"name": "体育西路(地铁站)", "address": "地铁1/3号线", "district": "天河区", "gcj02_lat": 23.131580, "gcj02_lng": 113.321580},
        {"name": "珠江新城(地铁站)", "address": "地铁3/5号线", "district": "天河区", "gcj02_lat": 23.119293, "gcj02_lng": 113.321206},
        {"name": "公园前(地铁站)", "address": "地铁1/2号线", "district": "越秀区", "gcj02_lat": 23.125725, "gcj02_lng": 113.264362},
        {"name": "客村(地铁站)", "address": "地铁3/8号线", "district": "海珠区", "gcj02_lat": 23.096228, "gcj02_lng": 113.320497},
        {"name": "大学城北(地铁站)", "address": "地铁4号线", "district": "番禺区", "gcj02_lat": 23.057913, "gcj02_lng": 113.385419},
        {"name": "江南西(地铁站)", "address": "地铁2号线", "district": "海珠区", "gcj02_lat": 23.095679, "gcj02_lng": 113.274704},
    ),
    "深圳": (
        {"name": "车公庙(地铁站)", "address": "地铁1/7/9/11号线", "district": "福田区", "gcj02_lat": 22.535948, "gcj02_lng": 114.027366},
        {"name": "会展中心(地铁站)", "address": "地铁1/4号线", "district": "福田区", "gcj02_lat": 22.534597, "gcj02_lng": 114.060974},
        {"name": "高新园(地铁站)", "address": "地铁1号线", "district": "南山区", "gcj02_lat": 22.540161, "gcj02_lng": 113.953543},
        {"name": "后海(地铁站)", "address": "地铁2/11号线", "district": "南山区", "gcj02_lat": 22.517992, "gcj02_lng": 113.940352},
        {"name": "老街(地铁站)", "address": "地铁1/3号线", "district": "罗湖区", "gcj02_lat": 22.544636, "gcj02_lng": 114.117386},
        {"name": "深圳北站(地铁站)", "address": "地铁4/5/6号线", "district": "龙华区", "gcj02_lat": 22.609725, "gcj02_lng": 114.029113},
    ),
    "成都": (
        {"name": "春熙路(地铁站)", "address": "地铁2/3号线", "district": "锦江区", "gcj02_lat": 30.654818, "gcj02_lng": 104.079385},
        {"name": "天府广场(地铁站)", "address": "地铁1/2号线", "district": "青羊区", "gcj02_lat": 30.657427, "gcj02_lng": 104.065837},
        {"name": "省体育馆(地铁站)", "address": "地铁1/3号线", "district": "武侯区", "gcj02_lat": 30.631752, "gcj02_lng": 104.065997},
        {"name": "孵化园(地铁站)", "address": "地铁1/9/18号线", "district": "武侯区", "gcj02_lat": 30.573634, "gcj02_lng": 104.063194},
        {"name": "宽窄巷子(地铁站)", "address": "地铁4号线", "district": "青羊区", "gcj02_lat": 30.663413, "gcj02_lng": 104.051094},
        {"name": "犀浦(地铁站)", "address": "地铁2/6号线", "district": "郫都区", "gcj02_lat": 30.761096, "gcj02_lng": 103.972144},
    ),
    "福州": (
        {"name": "东街口·三坊七巷(地铁站)", "address": "地铁1/4号线", "district": "鼓楼区", "gcj02_lat": 26.085885, "gcj02_lng": 119.299378},
        {"name": "万象九宜城·宁化(地铁站)", "address": "地铁2号线", "district": "台江区", "gcj02_lat": 26.062903, "gcj02_lng": 119.293628},
        {"name": "东二环泰禾广场", "address": "化工路/竹屿", "district": "晋安区", "gcj02_lat": 26.087800, "gcj02_lng": 119.345600},
        {"name": "师大仓山·上藤(地铁站)", "address": "地铁1号线", "district": "仓山区", "gcj02_lat": 26.043660, "gcj02_lng": 119.320692},
        {"name": "大学城·上街(地铁站)", "address": "地铁2号线", "district": "闽侯县", "gcj02_lat": 26.062000, "gcj02_lng": 119.207000},
        {"name": "福州火车站(地铁站)", "address": "地铁1号线", "district": "晋安区", "gcj02_lat": 26.113000, "gcj02_lng": 119.319000},
    ),
    "厦门": (
        {"name": "中山公园(地铁站)", "address": "地铁1号线", "district": "思明区", "gcj02_lat": 24.458854, "gcj02_lng": 118.089975},
        {"name": "厦门火车站(地铁站)", "address": "地铁3号线", "district": "思明区", "gcj02_lat": 24.469222, "gcj02_lng": 118.114677},
        {"name": "莲坂(地铁站)", "address": "地铁1号线", "district": "思明区", "gcj02_lat": 24.475950, "gcj02_lng": 118.118162},
        {"name": "吕厝(地铁站)", "address": "地铁1/2号线", "district": "思明区", "gcj02_lat": 24.489933, "gcj02_lng": 118.128185},
        {"name": "SM城市广场", "address": "嘉禾路", "district": "湖里区", "gcj02_lat": 24.499285, "gcj02_lng": 118.125510},
        {"name": "集美学村·集美(地铁站)", "address": "地铁1号线", "district": "集美区", "gcj02_lat": 24.564142, "gcj02_lng": 118.092883},
    ),
    "南京": (
        {"name": "新街口(地铁站)", "address": "地铁1/2号线", "district": "秦淮区", "gcj02_lat": 32.053643, "gcj02_lng": 118.789103},
        {"name": "夫子庙(地铁站)", "address": "地铁3号线", "district": "秦淮区", "gcj02_lat": 32.023717, "gcj02_lng": 118.791177},
        {"name": "鼓楼(地铁站)", "address": "地铁1/4号线", "district": "鼓楼区", "gcj02_lat": 32.056604, "gcj02_lng": 118.787216},
        {"name": "南京南站(地铁站)", "address": "地铁1/3/S1/S3号线", "district": "雨花台区", "gcj02_lat": 31.968670, "gcj02_lng": 118.798322},
        {"name": "百家湖(地铁站)", "address": "地铁1号线", "district": "江宁区", "gcj02_lat": 31.931810, "gcj02_lng": 118.820969},
        {"name": "仙林中心(地铁站)", "address": "地铁2号线", "district": "栖霞区", "gcj02_lat": 32.098616, "gcj02_lng": 118.930322},
    ),
    "武汉": (
        {"name": "江汉路(地铁站)", "address": "地铁2/6号线", "district": "江汉区", "gcj02_lat": 30.579638, "gcj02_lng": 114.292533},
        {"name": "楚河汉街(地铁站)", "address": "地铁4号线", "district": "武昌区", "gcj02_lat": 30.553834, "gcj02_lng": 114.341309},
        {"name": "街道口(地铁站)", "address": "地铁2/8号线", "district": "洪山区", "gcj02_lat": 30.526813, "gcj02_lng": 114.353284},
        {"name": "光谷广场(地铁站)", "address": "地铁2号线", "district": "洪山区", "gcj02_lat": 30.505992, "gcj02_lng": 114.396042},
        {"name": "汉口火车站(地铁站)", "address": "地铁2号线", "district": "江汉区", "gcj02_lat": 30.615603, "gcj02_lng": 114.255142},
        {"name": "武汉火车站(地铁站)", "address": "地铁4/5/19号线", "district": "洪山区", "gcj02_lat": 30.607285, "gcj02_lng": 114.424533},
    ),
    "重庆": (
        {"name": "解放碑(轨道站)", "address": "临江门/较场口商圈", "district": "渝中区", "gcj02_lat": 29.557317, "gcj02_lng": 106.577090},
        {"name": "观音桥(轨道站)", "address": "轨道3/9号线", "district": "江北区", "gcj02_lat": 29.573509, "gcj02_lng": 106.532568},
        {"name": "大坪(轨道站)", "address": "轨道1/2号线", "district": "渝中区", "gcj02_lat": 29.540536, "gcj02_lng": 106.519103},
        {"name": "沙坪坝(轨道站)", "address": "轨道1/9/环线", "district": "沙坪坝区", "gcj02_lat": 29.541108, "gcj02_lng": 106.457473},
        {"name": "南坪(轨道站)", "address": "轨道3/10号线", "district": "南岸区", "gcj02_lat": 29.525814, "gcj02_lng": 106.569895},
        {"name": "重庆北站(轨道站)", "address": "轨道3/4/10/环线", "district": "渝北区", "gcj02_lat": 29.609579, "gcj02_lng": 106.550973},
    ),
    "西安": (
        {"name": "钟楼(地铁站)", "address": "地铁2/6号线", "district": "碑林区", "gcj02_lat": 34.259413, "gcj02_lng": 108.947056},
        {"name": "小寨(地铁站)", "address": "地铁2/3号线", "district": "雁塔区", "gcj02_lat": 34.225099, "gcj02_lng": 108.946652},
        {"name": "大雁塔(地铁站)", "address": "地铁3/4号线", "district": "雁塔区", "gcj02_lat": 34.218133, "gcj02_lng": 108.964006},
        {"name": "科技路(地铁站)", "address": "地铁3/6号线", "district": "雁塔区", "gcj02_lat": 34.231135, "gcj02_lng": 108.904372},
        {"name": "行政中心(地铁站)", "address": "地铁2/4号线", "district": "未央区", "gcj02_lat": 34.341031, "gcj02_lng": 108.947252},
        {"name": "西安北站(地铁站)", "address": "地铁2/4/14号线", "district": "未央区", "gcj02_lat": 34.379475, "gcj02_lng": 108.938644},
    ),
    "苏州": (
        {"name": "东方之门(地铁站)", "address": "地铁1/3号线", "district": "工业园区", "gcj02_lat": 31.316817, "gcj02_lng": 120.678970},
        {"name": "观前街(商圈)", "address": "临顿路/察院场", "district": "姑苏区", "gcj02_lat": 31.317727, "gcj02_lng": 120.619976},
        {"name": "乐桥(地铁站)", "address": "地铁1/4号线", "district": "姑苏区", "gcj02_lat": 31.306405, "gcj02_lng": 120.622346},
        {"name": "苏州火车站(地铁站)", "address": "地铁2/4号线", "district": "姑苏区", "gcj02_lat": 31.329306, "gcj02_lng": 120.610253},
        {"name": "狮山路(地铁站)", "address": "地铁3号线", "district": "虎丘区", "gcj02_lat": 31.293333, "gcj02_lng": 120.557883},
        {"name": "时代广场(地铁站)", "address": "地铁1/8号线", "district": "工业园区", "gcj02_lat": 31.322145, "gcj02_lng": 120.712946},
    ),
    "长沙": (
        {"name": "五一广场(地铁站)", "address": "地铁1/2号线", "district": "芙蓉区", "gcj02_lat": 28.190729, "gcj02_lng": 112.975813},
        {"name": "国金中心·IFS", "address": "黄兴路步行街", "district": "芙蓉区", "gcj02_lat": 28.191971, "gcj02_lng": 112.978946},
        {"name": "溁湾镇(地铁站)", "address": "地铁2/4号线", "district": "岳麓区", "gcj02_lat": 28.200020, "gcj02_lng": 112.963166},
        {"name": "湖南大学(地铁站)", "address": "地铁4号线", "district": "岳麓区", "gcj02_lat": 28.180386, "gcj02_lng": 112.946562},
        {"name": "万家丽广场(地铁站)", "address": "地铁2/5号线", "district": "芙蓉区", "gcj02_lat": 28.191532, "gcj02_lng": 113.030672},
        {"name": "长沙南站(地铁站)", "address": "地铁2/4号线", "district": "雨花区", "gcj02_lat": 28.147025, "gcj02_lng": 113.065739},
    ),
}

_CHAT_PARSE_SYSTEM_PROMPT = """你是聚会信息提取助手。仅从用户提供的微信群聊记录中提取最多 8 位参与者的出行与餐饮期望草案，返回严格 JSON 对象：
{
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
规则：
1. 只能使用上面列出的枚举值，不得发明新值。
2. 严禁编造群聊中未提及的人、地点坐标或商家信息。
3. 未明确说交通方式时默认 "TRANSIT"。
4. 若同一人发多条消息，请合并为一条草案。"""


# =========================================================================
# Token, Share Code, Time & Geometry Primitives
# =========================================================================


def generate_share_code(length: int = 10) -> str:
    """Generate a confusion-free Base32 share code (no 0/O/1/I)."""
    return "".join(secrets.choice(BASE32_ALPHABET) for _ in range(length))


def generate_organizer_token() -> str:
    """Generate a cryptographically random 32-byte URL-safe organizer token."""
    return secrets.token_urlsafe(32)


def hash_token(token: str) -> str:
    """Return lowercase SHA-256 hex digest of an organizer token."""
    return hashlib.sha256(token.encode("utf-8")).hexdigest()


def verify_token_hash(token: str, expected_hash: str) -> bool:
    """Constant-time comparison between plaintext token and stored SHA-256 hex hash."""
    if not token or not expected_hash:
        return False
    return hmac.compare_digest(hash_token(token), expected_hash)


def utc_now() -> datetime:
    """Return timezone-aware current UTC datetime."""
    return datetime.now(timezone.utc)


def parse_iso_datetime(value: str | datetime) -> datetime:
    """Parse an ISO-8601 timestamp string (supporting trailing 'Z') into tz-aware datetime."""
    if isinstance(value, datetime):
        return value if value.tzinfo is not None else value.replace(tzinfo=timezone.utc)
    normalized = value.strip().replace("Z", "+00:00")
    dt = datetime.fromisoformat(normalized)
    return dt if dt.tzinfo is not None else dt.replace(tzinfo=timezone.utc)


def to_iso_utc(dt: datetime) -> str:
    """Format a datetime as timezone-aware UTC ISO-8601 string."""
    aware = dt if dt.tzinfo is not None else dt.replace(tzinfo=timezone.utc)
    return aware.astimezone(timezone.utc).isoformat()


def haversine_meters(lat1: float, lng1: float, lat2: float, lng2: float) -> float:
    """Return great-circle distance in meters between two lat/lng points."""
    phi1 = math.radians(lat1)
    phi2 = math.radians(lat2)
    d_phi = math.radians(lat2 - lat1)
    d_lambda = math.radians(lng2 - lng1)
    a = (
        math.sin(d_phi / 2.0) ** 2
        + math.cos(phi1) * math.cos(phi2) * math.sin(d_lambda / 2.0) ** 2
    )
    c = 2.0 * math.atan2(math.sqrt(a), math.sqrt(max(0.0, 1.0 - a)))
    return _EARTH_RADIUS_METERS * c


def get_quick_landmarks(city: str) -> list[GeoCandidate]:
    """Return up to 6 preset city subway/landmark chips for H5 State 1 quick selection."""
    clean = city.strip().removesuffix("市")
    presets = _QUICK_LANDMARKS_BY_CITY.get(clean, ())
    return [GeoCandidate.model_validate(item) for item in presets]


# =========================================================================
# Session Lifecycle & Auth Dependencies
# =========================================================================


async def maybe_lazy_complete_session(
    db: Database,
    session_row: dict[str, Any],
    now: datetime | None = None,
) -> dict[str, Any]:
    """Lazily transition CONFIRMED -> COMPLETED when now > target_time + 12 hours."""
    if str(session_row.get("status")) != SessionStatus.CONFIRMED.value:
        return dict(session_row)

    ref_now = parse_iso_datetime(now) if now is not None else utc_now()
    target_dt = parse_iso_datetime(session_row["target_time"])
    if ref_now <= target_dt + timedelta(hours=AUTO_COMPLETE_HOURS):
        return dict(session_row)

    now_iso = to_iso_utc(ref_now)
    session_id = str(session_row["session_id"])
    async with db.immediate_transaction() as conn:
        await conn.execute(
            """
            UPDATE party_sessions
               SET status = 'COMPLETED',
                   completed_at = COALESCE(completed_at, ?),
                   updated_at = ?
             WHERE session_id = ?
               AND status = 'CONFIRMED';
            """,
            (now_iso, now_iso, session_id),
        )
        async with conn.execute(
            "SELECT * FROM party_sessions WHERE session_id = ? LIMIT 1;",
            (session_id,),
        ) as cursor:
            fresh = await cursor.fetchone()
    return dict(fresh) if fresh is not None else dict(session_row)


async def require_organizer_session(request: Request, session_id: str) -> dict[str, Any]:
    """FastAPI dependency verifying X-Organizer-Token and applying 12h lazy completion."""
    db: Database = request.app.state.db
    async with db.connection() as conn:
        async with conn.execute(
            "SELECT * FROM party_sessions WHERE session_id = ? LIMIT 1;",
            (session_id,),
        ) as cursor:
            row = await cursor.fetchone()

    if row is None:
        raise GatewayError(
            code=ErrorCode.SESSION_NOT_FOUND.value,
            message="聚会不存在",
            http_status=404,
            retryable=False,
        )

    session_dict = dict(row)
    token = request.headers.get("X-Organizer-Token", "").strip()
    if not token or not verify_token_hash(token, str(session_dict["organizer_token_hash"])):
        raise GatewayError(
            code=ErrorCode.UNAUTHORIZED_ORGANIZER.value,
            message="缺少或无效的团长凭证",
            http_status=401,
            retryable=False,
        )

    return await maybe_lazy_complete_session(db, session_dict)


async def get_public_session_or_raise(
    db: Database,
    share_code: str,
    *,
    now: datetime | None = None,
) -> dict[str, Any]:
    """Look up a public session by share_code, check 7-day expiry, and apply 12h lazy completion."""
    row = await db.find_session_by_share_code(share_code)
    if row is None:
        raise GatewayError(
            code=ErrorCode.SESSION_NOT_FOUND.value,
            message="聚会分享码不存在",
            http_status=404,
            retryable=False,
        )

    ref_now = parse_iso_datetime(now) if now is not None else utc_now()
    if parse_iso_datetime(row["expires_at"]) <= ref_now:
        raise GatewayError(
            code=ErrorCode.SESSION_EXPIRED.value,
            message="聚会分享链接已超过 7 天有效期",
            http_status=410,
            retryable=False,
        )

    return await maybe_lazy_complete_session(db, row, now=ref_now)


# =========================================================================
# DB Loaders & Serializers
# =========================================================================


def _parse_json_list(raw: Any) -> list[Any]:
    if isinstance(raw, list):
        return raw
    if not raw:
        return []
    try:
        parsed = json.loads(str(raw))
        return parsed if isinstance(parsed, list) else []
    except (TypeError, ValueError):
        return []


def row_to_participant_item(row: dict[str, Any]) -> ParticipantItem:
    """Convert a participant_expectations SQLite row dict into ParticipantItem."""
    hard_avoids = [
        HardAvoidTag(tag)
        for tag in _parse_json_list(row.get("hard_avoid_tags_json"))
        if tag in _VALID_HARD_AVOIDS
    ]
    prefers = [
        PreferCategory(cat)
        for cat in _parse_json_list(row.get("prefer_categories_json"))
        if cat in _VALID_PREFER_CATS
    ]
    return ParticipantItem(
        id=str(row["id"]),
        session_id=str(row["session_id"]),
        nickname=str(row["nickname"]),
        origin_name=str(row["origin_name"]),
        origin_gcj02_lat=float(row["origin_gcj02_lat"]),
        origin_gcj02_lng=float(row["origin_gcj02_lng"]),
        travel_mode=TravelMode(str(row["travel_mode"])),
        budget_max=int(row["budget_max"]),
        hard_avoid_tags=hard_avoids,
        prefer_categories=prefers,
        is_active=bool(row.get("is_active", 1)),
        source=ParticipantSource(str(row["source"])),
        created_at=parse_iso_datetime(row["created_at"]),
        updated_at=parse_iso_datetime(row["updated_at"]),
    )


async def load_participant_rows(db: Database, session_id: str) -> list[dict[str, Any]]:
    """Load raw participant_expectations rows ordered by creation time."""
    async with db.connection() as conn:
        async with conn.execute(
            """
            SELECT *
              FROM participant_expectations
             WHERE session_id = ?
             ORDER BY created_at ASC, id ASC;
            """,
            (session_id,),
        ) as cursor:
            rows = await cursor.fetchall()
    return [dict(r) for r in rows]


async def load_participants(db: Database, session_id: str) -> list[ParticipantItem]:
    """Load all participant expectations for a session as Pydantic models."""
    rows = await load_participant_rows(db, session_id)
    return [row_to_participant_item(r) for r in rows]


async def load_checkins(db: Database, session_id: str) -> list[CheckinItem]:
    """Load all session check-in entries ordered by latest update first."""
    async with db.connection() as conn:
        async with conn.execute(
            """
            SELECT nickname, status, seat_note, updated_at
              FROM session_checkins
             WHERE session_id = ?
             ORDER BY updated_at DESC, client_key ASC;
            """,
            (session_id,),
        ) as cursor:
            rows = await cursor.fetchall()
    return [
        CheckinItem(
            nickname=str(r["nickname"]),
            status=CheckinStatus(str(r["status"])),
            seat_note=str(r["seat_note"]) if r["seat_note"] is not None else None,
            updated_at=parse_iso_datetime(r["updated_at"]),
        )
        for r in rows
    ]


def build_join_url(public_base_url: str, share_code: str) -> str:
    """Build the public two-state H5 link from PUBLIC_BASE_URL and share_code."""
    return f"{public_base_url.rstrip('/')}/join/{share_code}"


def build_session_summary(session_row: dict[str, Any], public_base_url: str) -> SessionSummary:
    """Serialize a party_sessions row dict strictly matching OpenAPI SessionSummary."""
    share_code = str(session_row["share_code"])
    return SessionSummary(
        session_id=str(session_row["session_id"]),
        share_code=share_code,
        join_url=build_join_url(public_base_url, share_code),
        title=str(session_row["title"]),
        city=str(session_row["city"]),
        target_time=parse_iso_datetime(session_row["target_time"]),
        time_slot=TimeSlot(str(session_row["time_slot"])),
        mode=SessionMode(str(session_row["mode"])),
        status=SessionStatus(str(session_row["status"])),
        planning_version=int(session_row["planning_version"]),
        selected_plan_id=str(session_row["selected_plan_id"])
        if session_row.get("selected_plan_id")
        else None,
        created_at=parse_iso_datetime(session_row["created_at"]),
        updated_at=parse_iso_datetime(session_row["updated_at"]),
        expires_at=parse_iso_datetime(session_row["expires_at"]),
    )


async def load_session_summary(
    db: Database,
    session_row: dict[str, Any],
    public_base_url: str,
) -> SessionSummary:
    """Load the latest party_sessions row from DB and serialize as SessionSummary."""
    session_id = str(session_row["session_id"])
    async with db.connection() as conn:
        async with conn.execute(
            "SELECT * FROM party_sessions WHERE session_id = ? LIMIT 1;",
            (session_id,),
        ) as cursor:
            fresh = await cursor.fetchone()
    target = dict(fresh) if fresh is not None else session_row
    return build_session_summary(target, public_base_url)


async def load_latest_job_brief(db: Database, session_id: str) -> GenerationJobBrief | None:
    """Load the most recent generation_jobs brief for a session, or None."""
    async with db.connection() as conn:
        async with conn.execute(
            """
            SELECT job_id, status, stage, progress_percent,
                   planning_version_snapshot, created_at
              FROM generation_jobs
             WHERE session_id = ?
             ORDER BY created_at DESC, rowid DESC
             LIMIT 1;
            """,
            (session_id,),
        ) as cursor:
            row = await cursor.fetchone()
    if row is None:
        return None
    return GenerationJobBrief(
        job_id=str(row["job_id"]),
        status=JobStatus(str(row["status"])),
        stage=JobStage(str(row["stage"])),
        progress_percent=int(row["progress_percent"]),
        planning_version_snapshot=int(row["planning_version_snapshot"]),
        created_at=parse_iso_datetime(row["created_at"]),
    )


def parse_weather_snapshot(raw_json: Any) -> WeatherSnapshot | None:
    """Safely parse party_sessions.weather_snapshot_json into WeatherSnapshot."""
    if not raw_json:
        return None
    try:
        data = raw_json if isinstance(raw_json, dict) else json.loads(str(raw_json))
        return WeatherSnapshot.model_validate(data)
    except (TypeError, ValueError):
        return None


# =========================================================================
# Carpool Hints & Privacy-Sanitized Public Confirmed Plan
# =========================================================================


def _extract_participant_geo(item: dict[str, Any] | ParticipantItem) -> dict[str, Any]:
    if isinstance(item, ParticipantItem):
        return {
            "nickname": item.nickname,
            "lat": item.origin_gcj02_lat,
            "lng": item.origin_gcj02_lng,
            "travel_mode": item.travel_mode.value,
            "is_active": item.is_active,
        }
    return {
        "nickname": str(item["nickname"]),
        "lat": float(item["origin_gcj02_lat"]),
        "lng": float(item["origin_gcj02_lng"]),
        "travel_mode": str(item["travel_mode"]),
        "is_active": bool(item.get("is_active", True)),
    }


def compute_carpool_hints(
    participants: Sequence[dict[str, Any] | ParticipantItem],
    hub_lat: float,
    hub_lng: float,
) -> list[CarpoolHint]:
    """Compute privacy-safe carpool/shared-commute hints (nicknames only, zero coordinates)."""
    active = [_extract_participant_geo(p) for p in participants]
    active = [p for p in active if p["is_active"]]
    if len(active) < 2:
        return []

    hints: list[CarpoolHint] = []
    used_pairs: set[tuple[int, int]] = set()
    max_hints = 4

    # Pass 1: driver pickup matches (driver near a non-driver within 2.5km).
    for i, driver in enumerate(active):
        if driver["travel_mode"] != TravelMode.DRIVING.value:
            continue
        driver_to_hub = haversine_meters(driver["lat"], driver["lng"], hub_lat, hub_lng)
        for j, rider in enumerate(active):
            if i == j or rider["travel_mode"] == TravelMode.DRIVING.value:
                continue
            pair = (min(i, j), max(i, j))
            if pair in used_pairs:
                continue
            dist_between = haversine_meters(
                driver["lat"], driver["lng"], rider["lat"], rider["lng"]
            )
            rider_to_hub = haversine_meters(rider["lat"], rider["lng"], hub_lat, hub_lng)
            if dist_between <= CARPOOL_RADIUS_METERS and driver_to_hub + 500.0 >= rider_to_hub:
                used_pairs.add(pair)
                hints.append(
                    CarpoolHint(
                        hint_type=CarpoolHintType.DRIVE_PICKUP_MATCH,
                        member_nicknames=[driver["nickname"], rider["nickname"]],
                        message=f"{driver['nickname']}驾车出发，与{rider['nickname']}顺路可捎一程",
                    )
                )
                if len(hints) >= max_hints:
                    return hints

    # Pass 2: same-area buddies among non-drivers within 2.5km.
    for i in range(len(active)):
        if active[i]["travel_mode"] == TravelMode.DRIVING.value:
            continue
        for j in range(i + 1, len(active)):
            if active[j]["travel_mode"] == TravelMode.DRIVING.value:
                continue
            pair = (i, j)
            if pair in used_pairs:
                continue
            dist_between = haversine_meters(
                active[i]["lat"], active[i]["lng"], active[j]["lat"], active[j]["lng"]
            )
            if dist_between <= CARPOOL_RADIUS_METERS:
                used_pairs.add(pair)
                n1, n2 = active[i]["nickname"], active[j]["nickname"]
                hints.append(
                    CarpoolHint(
                        hint_type=CarpoolHintType.SAME_AREA_BUDDY,
                        member_nicknames=[n1, n2],
                        message=f"{n1}与{n2}出发区域相近，可结伴同行或拼车前往",
                    )
                )
                if len(hints) >= max_hints:
                    return hints

    return hints


def build_public_poi_card(
    poi: PoiDetail,
    amap_gateway: AmapGateway | None = None,
) -> PublicPoiCard:
    """Strip organizer-only markers (red/black list, dietary compat internals) for H5."""
    nav_uri = poi.amap_nav_uri
    if (not nav_uri or "dev=0" not in nav_uri) and amap_gateway is not None:
        nav_uri = amap_gateway.build_nav_uri(poi.name, poi.gcj02_lat, poi.gcj02_lng)
    elif not nav_uri:
        nav_uri = AmapGateway.build_nav_uri(poi.name, poi.gcj02_lat, poi.gcj02_lng)

    return PublicPoiCard(
        poi_id=poi.poi_id,
        name=poi.name,
        category_group=poi.category_group,
        gcj02_lat=poi.gcj02_lat,
        gcj02_lng=poi.gcj02_lng,
        business_area=poi.business_area,
        indoor_cpid=poi.indoor_cpid,
        floor_display=poi.floor_display,
        address=poi.address,
        tel=poi.tel,
        rating=poi.rating,
        avg_cost=poi.avg_cost,
        cost_display=poi.cost_display,
        photo_urls=list(poi.photo_urls),
        opentime_display=poi.opentime_display,
        indoor_flag=poi.indoor_flag,
        vibe_tags=list(poi.vibe_tags),
        amap_nav_uri=nav_uri,
    )


def build_public_confirmed_plan(
    plan: RecommendationPlan,
    session_row: dict[str, Any],
    participants: Sequence[dict[str, Any] | ParticipantItem],
    amap_gateway: AmapGateway | None = None,
    *,
    confirmed_at: datetime | None = None,
) -> PublicConfirmedPlan:
    """Build privacy-sanitized PublicConfirmedPlan (zero private coords/budgets/allergies/keys)."""
    weather = parse_weather_snapshot(session_row.get("weather_snapshot_json"))
    weather_summary = weather.advice if weather is not None else None
    weather_is_rainy = bool(weather.is_rainy_or_extreme) if weather is not None else False

    dining_card = build_public_poi_card(plan.dining_poi, amap_gateway=amap_gateway)
    after_card = (
        build_public_poi_card(plan.after_poi, amap_gateway=amap_gateway)
        if plan.after_poi is not None
        else None
    )
    public_commutes = [
        PublicMemberCommute(
            nickname=c.nickname,
            travel_mode=c.travel_mode,
            duration_minutes=c.duration_minutes,
        )
        for c in plan.member_commutes
    ]
    carpool_hints = compute_carpool_hints(participants, plan.hub_gcj02_lat, plan.hub_gcj02_lng)

    return PublicConfirmedPlan(
        plan_id=plan.plan_id,
        hub_name=plan.hub_name,
        hub_gcj02_lat=plan.hub_gcj02_lat,
        hub_gcj02_lng=plan.hub_gcj02_lng,
        weather_summary=weather_summary,
        weather_is_rainy=weather_is_rainy,
        dining_poi=dining_card,
        after_poi=after_card,
        same_mall_complex=plan.same_mall_complex,
        walk_seconds_between=plan.walk_seconds_between,
        total_cost_estimate=plan.total_cost_estimate,
        cost_complete_flag=plan.cost_complete_flag,
        total_cost_display=plan.total_cost_display,
        match_score=plan.match_score,
        explain_reasons=list(plan.explain_reasons),
        carpool_hints=carpool_hints,
        member_commutes=public_commutes,
        confirmed_at=confirmed_at or utc_now(),
    )


# =========================================================================
# WeChat Group Chat Text Parsing (LLM + Deterministic Rule Fallback)
# =========================================================================


def _sanitize_budget(raw: Any) -> int | None:
    if raw is None or isinstance(raw, bool):
        return None
    try:
        val = int(round(float(raw)))
    except (TypeError, ValueError):
        return None
    if 10 <= val <= 5000:
        return val
    return None


def _sanitize_travel_mode(raw: Any) -> TravelMode:
    if isinstance(raw, TravelMode):
        return raw
    candidate = str(raw or "").strip().upper()
    if candidate in _VALID_TRAVEL_MODES:
        return TravelMode(candidate)
    return TravelMode.TRANSIT


def _sanitize_llm_drafts(raw_drafts: Any) -> list[ParticipantDraft]:
    if not isinstance(raw_drafts, list):
        return []
    drafts: list[ParticipantDraft] = []
    for item in raw_drafts:
        if not isinstance(item, dict):
            continue
        nickname = str(item.get("nickname") or "").strip()[:24]
        if not nickname:
            continue
        origin_raw = item.get("origin_text")
        origin_text = str(origin_raw).strip()[:64] if isinstance(origin_raw, str) and origin_raw.strip() else None
        avoids = []
        raw_avoids = item.get("hard_avoid_tags")
        if isinstance(raw_avoids, list):
            for tag in raw_avoids:
                val = str(tag).strip().upper()
                if val in _VALID_HARD_AVOIDS:
                    enum_tag = HardAvoidTag(val)
                    if enum_tag not in avoids:
                        avoids.append(enum_tag)
        prefers = []
        raw_prefers = item.get("prefer_categories")
        if isinstance(raw_prefers, list):
            for cat in raw_prefers:
                val = str(cat).strip().upper()
                if val in _VALID_PREFER_CATS:
                    enum_cat = PreferCategory(val)
                    if enum_cat not in prefers:
                        prefers.append(enum_cat)
        drafts.append(
            ParticipantDraft(
                nickname=nickname,
                origin_text=origin_text,
                origin_name=None,
                origin_gcj02_lat=None,
                origin_gcj02_lng=None,
                travel_mode=_sanitize_travel_mode(item.get("travel_mode")),
                budget_max=_sanitize_budget(item.get("budget_max")),
                hard_avoid_tags=avoids,
                prefer_categories=prefers,
                needs_origin_confirm=True,
            )
        )
        if len(drafts) >= MAX_PARTICIPANTS:
            break
    return drafts


def _extract_travel_mode_from_text(text: str) -> TravelMode:
    if any(k in text for k in ("自驾", "开车", "顺路捎")):
        return TravelMode.DRIVING
    if any(k in text for k in ("打车", "滴滴", "网约车", "taxi")):
        return TravelMode.TAXI
    if any(k in text for k in ("步行", "走过去", "走路", "散步过去")):
        return TravelMode.WALKING
    return TravelMode.TRANSIT


def _extract_budget_from_text(text: str) -> int | None:
    for pattern in _BUDGET_PATTERNS:
        match = pattern.search(text)
        if match:
            val = _sanitize_budget(match.group(1))
            if val is not None:
                return val
    return None


def _extract_origin_from_text(text: str) -> str | None:
    for pattern in _ORIGIN_PATTERNS:
        match = pattern.search(text)
        if match:
            candidate = match.group(1).strip()
            if len(candidate) >= 2:
                return candidate[:64]
    return None


def _extract_avoids_from_text(text: str) -> list[HardAvoidTag]:
    lowered = text.lower()
    found: list[HardAvoidTag] = []
    for tag, keywords in _AVOID_KEYWORDS:
        if any(kw.lower() in lowered for kw in keywords):
            found.append(tag)
    return found


def _extract_prefers_from_text(text: str) -> list[PreferCategory]:
    lowered = text.lower()
    found: list[PreferCategory] = []
    for cat, keywords in _PREFER_KEYWORDS:
        if any(kw.lower() in lowered for kw in keywords):
            found.append(cat)
    return found


def _fallback_parse_wechat_text(raw_text: str) -> list[ParticipantDraft]:
    """Deterministic regex fallback for WeChat chat text extraction (no hallucinated coords)."""
    by_nickname: dict[str, list[str]] = {}
    order: list[str] = []

    for line in raw_text.splitlines():
        stripped = line.strip()
        if not stripped:
            continue
        match = _SPEAKER_LINE_RE.match(stripped)
        if match:
            nick = match.group(1).strip()[:24]
            content = match.group(2).strip()
            if not nick or not content:
                continue
            if nick not in by_nickname:
                if len(order) >= MAX_PARTICIPANTS:
                    continue
                by_nickname[nick] = []
                order.append(nick)
            by_nickname[nick].append(content)

    drafts: list[ParticipantDraft] = []
    for nick in order:
        combined = " ".join(by_nickname[nick])
        drafts.append(
            ParticipantDraft(
                nickname=nick,
                origin_text=_extract_origin_from_text(combined),
                origin_name=None,
                origin_gcj02_lat=None,
                origin_gcj02_lng=None,
                travel_mode=_extract_travel_mode_from_text(combined),
                budget_max=_extract_budget_from_text(combined),
                hard_avoid_tags=_extract_avoids_from_text(combined),
                prefer_categories=_extract_prefers_from_text(combined),
                needs_origin_confirm=True,
            )
        )
    return drafts


async def parse_wechat_text(
    deepseek: DeepSeekGateway,
    city: str,
    raw_text: str,
) -> ParseChatResponse:
    """Parse pasted WeChat chat text into participant drafts with deterministic fallback."""
    degradations: list[DegradationCode] = []

    if deepseek.is_configured:
        user_prompt = f"目标城市：{city.strip()}\n群聊记录：\n{raw_text.strip()}"
        parsed = await deepseek.chat_json(
            system_prompt=_CHAT_PARSE_SYSTEM_PROMPT,
            user_prompt=user_prompt,
            timeout=12.0,
            temperature=0.1,
            max_tokens=16384,
        )
        if isinstance(parsed, dict):
            drafts = _sanitize_llm_drafts(parsed.get("drafts"))
            return ParseChatResponse(drafts=drafts, degradations=degradations)

    degradations.append(DegradationCode.LLM_UNAVAILABLE_FALLBACK_RULES)
    fallback_drafts = _fallback_parse_wechat_text(raw_text)
    return ParseChatResponse(drafts=fallback_drafts, degradations=degradations)
