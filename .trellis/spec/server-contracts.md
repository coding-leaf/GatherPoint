---
covers:
  - server/app/**/*.py
watch:
  - server/app/schemas/party.py
  - server/app/services/lifecycle.py
  - server/app/main.py
  - server/app/routers/travel.py
  - server/app/gateways/qweather.py
---

# 服务端跨端契约与召回品质约定

## 路由与邀请链接一致性
- **H5 双路径兼容契约**：改动邀请页路由或前端路径解析时，须同步维护 `main.py`（同时挂载 `/s/{share_code}` 与 `/join/{share_code}`，均 `include_in_schema=False`）、`lifecycle.py:build_join_url` 与 `web/js/api.js:getShareCodeFromPath`（同时匹配 `s|join`），防止改单侧导致 404 或空短码，并保持 OpenAPI 25 paths / 28 ops（v2.3.0）零漂移。
- **公网地址配置**：线上部署通过 `PUBLIC_BASE_URL` 注入真实可达的 HTTPS 域名或受信任 IP 地址；本地开发默认 `http://127.0.0.1:8000` 时由端侧 `resolveReachableUrl` 负责模拟器/局域网重写。

## 双端 Schema 与数值范围对齐（同步核对 Android `ApiModels.kt`）
- **枚举契约**：
  - `HardAvoidTag` 为 6 项闭合枚举（`NO_SPICY` / `NO_SEAFOOD` / `HALAL` / `NO_BEEF_LAMB` / `VEGETARIAN` / `NO_ALCOHOL`）；自由文本忌口备注如需入库，应以独立可选字段向后兼容扩展。
  - `PreferCategory` 为 16 项闭合枚举（8 项正餐菜系 + 8 项饭后去处），已接入 `fairness.py` 推荐打分。
  - `TravelMode` 为 4 项闭合枚举（`TRANSIT` / `TAXI` / `DRIVING` / `WALKING`）。
- **数值与空值契约**：`budget_max` 有效区间为 `10..5000`；`score_breakdown.bonus_score` 满分为 `5`；天气简报 `aqi` 接入真实数据源后再下发非空值，端侧按空值自动隐藏；`TravelBriefingResponse` 附加可选字段 `upcoming_windows`（离线 `chinesecalendar` 未来 14 天休假/补班日，0 外部配额；**注意 `chinesecalendar.is_in_lieu(day)` 表示调休放假日而非周末补班日，补班日须判 `(not is_holiday) and weekday >= 5 and is_workday`**）与 `hourly_summary`（复用 2h Geohash5 缓存的 `qweather.get_hourly(24h)` 提炼未来 12 小时温差与降水摘要，配额熔断时跳过置 `null`）。
- **城市缓存键规范**：`travel.py` 与 `amap.py` 直接以 `city.strip()` 作为缓存键，保持双端统一使用带「市」后缀的标准城市名以最大化缓存命中率。
- **全国市县天气坐标解析**：缺省坐标查天气时，统一走 `qweather.lookup_city_center(city)`（14 城快表 → 复用 `geo_search_cache` 的 `city_center:{normalized}` 键 30 天缓存 + stale 降级 → 和风 `/geo/v2/city/lookup?range=cn`，404 时去行政区后缀重试一次），共享 `qweather:weather` 配额桶；严禁走高德搜索，避免消耗 5,000 次/月高德免费配额。

## POI 召回品质与对话风格
- **精准品类召回与缓存隔离**：AI 找店走 `amap.search_landmarks(..., types=...)` 时，须先归一化口语整句提问、透传 `types` 并隔离缓存键（`:t={types}`，不污染普通地标搜索缓存），再按允许的 `typecode` 大类前缀白名单过滤候选，杜绝混入汽车 4S 店等无关 POI；多起点公交测距统一走 `/v3/direction/transit/integrated`。
- **自然用户口吻**：AI 助手与模板生成的面向用户回复统一采用自然、亲切的生活口吻（如「聚会提议」「吃完顺便玩」「发起聚会」），保持与端侧术语一致；`POST /api/v1/ai/footprint/recap` 仅接收纯文本足迹摘要（不传图），复用 `llm:chat` 限流并在 LLM 不可用时返回确定性模板降级（`LLM_UNAVAILABLE_FALLBACK_RULES`）。
