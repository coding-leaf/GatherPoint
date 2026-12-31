---
covers:
  - server/app/**/*.py
  - web/**/*
watch:
  - server/app/schemas/party.py
  - server/app/services/lifecycle.py
  - server/app/main.py
  - server/app/routers/travel.py
  - server/app/routers/photos.py
  - server/app/gateways/qweather.py
---

# 服务端跨端契约与召回品质约定

## 路由与邀请链接一致性
- **H5 双路径兼容契约与逆地理定位**：改动邀请页路由或前端路径解析时，须同步维护 `main.py`（同时挂载 `/s/{share_code}` 与 `/join/{share_code}`，均 `include_in_schema=False`）、`lifecycle.py:build_join_url` 与 `web/js/api.js:getShareCodeFromPath`（同时匹配 `s|join`），防止改单侧导致 404 或空短码，并保持 OpenAPI 28 paths / 31 ops（v2.3.0）零漂移；`POST /api/v1/geo/regeo`（`include_in_schema=False`，鉴权复用 `require_geo_auth`）走高德 `/v3/geocode/regeo` 与 15 万/月 LBS 桶 + 7 天 3 位网格缓存，供 H5 用户主动点击定位回填真实地标名（不消耗 5,000/月搜索额度）。
- **公网地址与微信裸 IP 拦截规避**：线上部署通过 `PUBLIC_BASE_URL` 注入真实可达的 HTTPS 域名或受移动系统信任的 IP SSL 证书地址；采用 IP HTTPS 承接同伴免装 H5 填表页时，页面与分享文案须引导“系统相机扫码 / 复制链接至系统浏览器打开”；本地开发默认 `http://127.0.0.1:8000` 时由端侧 `resolveReachableUrl` 负责模拟器/局域网重写。

## 双端 Schema 与数值范围对齐（同步核对 Android `ApiModels.kt`）
- **枚举契约**：
  - `HardAvoidTag` 为 6 项闭合枚举（`NO_SPICY` / `NO_SEAFOOD` / `HALAL` / `NO_BEEF_LAMB` / `VEGETARIAN` / `NO_ALCOHOL`）；自由文本忌口备注如需入库，应以独立可选字段向后兼容扩展。
  - `PreferCategory` 为 16 项闭合枚举（8 项正餐菜系 + 8 项饭后去处），已接入 `fairness.py` 无权重偏好命中统计与多视角去重选案。
  - `TravelMode` 为 4 项闭合枚举（`TRANSIT` / `TAXI` / `DRIVING` / `WALKING`）。
- **数值与空值契约**：`budget_max` 有效区间为 `10..5000`；`CreateSessionRequest`/`UpdateSessionRequest`/`SessionSummary`/`PublicSessionResponse` 支持可空软目标 `expected_participants`（`2..8` 或 `null`，`PATCH` 支持 `clear_expected_participants: true` 或显式 `null` 清空，仅改预计人数不递增 `planning_version`，`CONFIRMED`/`COMPLETED` 返 `409`；`party_sessions` 通过 `init_db()` 幂等 `ALTER TABLE` 兼容老库，`max_participants: Literal[8]`/`const: 8` 硬上限与 8/8 幂等自改放行不变）；`match_score` 与 `score_breakdown`（`bonus_score` 契约上限仍保留 `5` 以维持 OpenAPI 零漂移）已降级为全零兼容占位，服务端仅在 Top 3 公平商圈安全域内按零权重纯事实全序与三视角去重选案，两端 UI 与分享/定案页严禁展示或消费旧分数字段；天气简报 `aqi` 接入真实数据源后再下发非空值，端侧按空值自动隐藏；`TravelBriefingResponse` 附加可选字段 `upcoming_windows`（离线 `chinesecalendar` 未来 14 天休假/补班日，0 外部配额；**注意 `chinesecalendar.is_in_lieu(day)` 表示调休放假日而非周末补班日，补班日须判 `(not is_holiday) and weekday >= 5 and is_workday`**）与 `hourly_summary`（复用 2h Geohash5 缓存的 `qweather.get_hourly(24h)` 提炼未来 12 小时温差与降水摘要，配额熔断时跳过置 `null`）。
- **城市缓存键规范**：`travel.py` 与 `amap.py` 直接以 `city.strip()` 作为缓存键，保持双端统一使用带「市」后缀的标准城市名以最大化缓存命中率；`qweather.py` 天气缓存键仅按坐标格与窗口构造（`endpoint_kind:gh5:window_key`，不含 `city` 文本），`travel.py` 的 `/commute` 缓存键不含 `prefer_mode`（本地重排零外呼）。
- **高频轮询省流契约**：`GET /api/v1/sessions/{id}`、`GET /api/v1/public/sessions/{code}` 与 `GET /api/v1/sessions/{id}/jobs/{job_id}` 输出基于完整响应体计算的弱 `ETag`；客户端携带匹配 `If-None-Match` 时返回 `304 Not Modified`（`200` 响应结构不变）。
- **全国市县天气坐标解析**：缺省坐标查天气时，统一走 `qweather.lookup_city_center(city)`（14 城快表 → 复用 `geo_search_cache` 的 `city_center:{normalized}` 键 30 天缓存 + stale 降级 → 和风 `/geo/v2/city/lookup?range=cn`，404 时去行政区后缀重试一次），共享 `qweather:weather` 配额桶；严禁走高德搜索，避免消耗 5,000 次/月高德免费配额。

## POI 召回品质与对话风格
- **精准品类召回、上游限流与缓存隔离**：AI 找店走 `amap.search_landmarks(..., types=...)` 时，须先归一化口语整句提问、透传 `types` 并隔离缓存键（`:t={types}`，不污染普通地标搜索缓存），再按允许的 `typecode` 大类前缀白名单过滤候选，杜绝混入汽车 4S 店等无关 POI；高德搜索全量经服务端网格缓存与 `≤ 2 QPS` 令牌桶限流，多起点测距优先走 `/v3/distance`（15 万次/月 LBS 额度，注意 `type=2` 公交已下线，公交统一走 `/v3/direction/transit/integrated`）；和风天气须使用专属 `API Host` 并在服务端设硬熔断上限。
- **自然用户口吻**：AI 助手与模板生成的面向用户回复统一采用自然、亲切的生活口吻（如「聚会提议」「吃完顺便玩」「发起聚会」），保持与端侧术语一致；`POST /api/v1/ai/footprint/recap` 仅接收纯文本足迹摘要（不传图），复用 `llm:chat` 限流并在 LLM 不可用时返回确定性模板降级（`LLM_UNAVAILABLE_FALLBACK_RULES`）。

## 局内共享云相册（`session_photos` 第 13 张表）契约
- **三层图片边界**：Tab 3 多模态 AI 上传继续严守 `ephemeral_media.py` 纯内存阅后即焚不落盘；个人足迹本地图走 `LocalFootprintPhotoStore` 纠偏去 GPS EXIF 沙盒；仅当团长主动触发同步时，才通过 `POST /api/v1/sessions/{session_id}/photos`（强制 `X-Organizer-Token`）持久化至受 `systemd ReadWritePaths` 授权的 `server/data/session_photos/` 目录。
- **2C2G 熔断与安全吊销**：单张 ≤ 2 MB（魔数校验 JPEG/PNG/WebP）、单局 ≤ 6 张（`422`）、全局 200 MB 磁盘硬熔断（`503 STORAGE_QUOTA_EXCEEDED`），全部磁盘读写经 `asyncio.to_thread` 在 SQLite 写事务外执行（写盘前登记 `_IN_FLIGHT_PHOTO_FILES` 防止周期孤儿清扫误删在途上传，写盘异常或协程取消时在 `BaseException` 分支即时清理磁盘防孤儿文件）；启动与 6h 周期维护调用 `purge_expired_session_photos` 回收超 7 天聚会相册与孤儿文件；响应只返回相对路径 `/api/v1/public/photos/{photo_token}`（256-bit 随机 Token，切 IP 永不死链），读取经 `FileResponse` 流式输出并附带 `X-Content-Type-Options: nosniff`、`Content-Disposition: inline`、`Cache-Control: private, max-age=86400`，团长删除即删库删盘立即返回 `404`，所属聚会超 7 天有效期返回 `410 SESSION_EXPIRED`。

## AI 助手四层上下文、工具缓存与取消安全契约
- **真流式四层上下文与历史窗口**：`DeepSeekGateway.stream_chat_with_tools` 强制发送 `stream=True`、`thinking={"type":"disabled"}`、`stream_options={"include_usage":True}` 与固定 4 工具 `OPENAI_ASSISTANT_TOOLS`（`get_weather` / `search_places` / `compare_commute` / `propose_gathering_draft`）。`STATIC_SYSTEM_PROMPT`（Layer 0）与干净历史（Layer 1，由 `assistant_history_max_turns=30` / `assistant_history_max_tokens=16384` 控制，仅按完整 `(user, assistant)` 问答对从最旧端裁剪且附带精简 `verified_poi_anchor`）与运行态动态环境块（Layer 2，北京时间 + 离线 `chinesecalendar` + 城市/GPS + 关联聚会预取与最多 8 条脱敏 `member_briefs`［仅昵称/中文来源短标/参与态/地标简称，严禁经纬度与 `idempotency_key`］，严禁落库）严格隔离；`AiStreamEventType` 末尾追加 `weather_card` 与 `commute_card`（位于 `step_done` 后、`text_delta` 前，同步持久化至 `metadata_json` 与 `steps` 且兼容历史旧行）。
- **确定性 ReAct 有界出口**：只读工具轮次硬上限 `MAX_READONLY_TOOL_ROUNDS = 2`、单轮 `search_places <= 2` 且去重；同批含只读工具与 `propose_gathering_draft` 时，预算内先跑只读工具（直推 `poi_cards`）再直入终结出卡节点 `emit_draft_terminal`（不再回流 LLM）；仅当显式关联且未锁定（`COLLECTING`/`GENERATED`）的聚会并请求修改时才输出 `UPDATE_SESSION`，否则一律 `CREATE_SESSION`。
- **高德工具缓存与无假坐标红线**：`AmapGateway.search_around` 走 `geo_search_cache` 网格缓存（`around:{city}:{lat:.3f},{lng:.3f}:{types}:{radius}`，TTL 复用 `poi_cache_days` + `SingleFlight`，命中跳过 `amap:search` 计数）；`tool_compare_commute` 走 6h 起终点缓存并内联解析地标，缺起点/终点时如实提示补充位置，严禁伪造偏移坐标。
- **非流式 DeepSeek 与上游短超时护栏**：`deepseek-flash` 省略 `thinking` 时默认开启 64K 思考模式，非流式 `_post_completion` 须显式传 `thinking={"type":"disabled"}` 与差异化 `max_tokens`（通用 JSON / 流式工具 `8192`、大菜单与群聊图/文解析 `16384`、10 家/批 POI 打标 `4096`），`finish_reason == "length"` 时直接降级不重试，流式工具调用须完整结束（见 `[DONE]` 或合法 `finish_reason`）且参数通过 JSON 对象校验后方可执行；高德（`8s/connect 4s`）与和风（`6s/connect 3s`）单次请求显式传短超时；方案生成 `LIGHT_SOCIAL` 统一按 `CLEAR` 缓存键拉取、由 Stage 4 滤除雨天室外项。
- **无 Checkpointer 写放大、UTC 过期与图片并发移交**：`StateGraph` 不再挂载 `AsyncSqliteSaver`（对话记忆仅存 `CheckpointStore` 的 `assistant_threads`/`assistant_messages` 以避免无效 WAL 写放大，`delete_thread_for_device` 与 `purge_expired_threads` 仍保留对历史 `checkpoints`/`writes` 表的兼容清理）；全部 `ROLLBACK` 经 `asyncio.shield` 保护且时间统一按 UTC 解析比较（兼容旧 `+08:00` 行）；`/ai/chat/stream` 在解析 multipart 前对 `>64KB` 或缺失 `Content-Length` 请求预取 `image_semaphore`（无图立即归还，有图与 `_chat_semaphore` 均带单次释放标志并由 `StreamingResponse(background=BackgroundTask(...))` 兜底防止未迭代断连泄漏），断连取消时先等待 `graph_task` 完全退出再覆零可控 `bytearray` 并释放信号量。
