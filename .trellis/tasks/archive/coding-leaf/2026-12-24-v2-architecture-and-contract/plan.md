# Plan: v2.2.0 需求、架构与接口契约同步升级（v2-architecture-and-contract）

## 本片目标与改动（仅 1 个可独立验证的最小闭环）

- **项目定位**：Android 课程设计，以**真实 API 跑通、功能完整、UI 精致、技术亮点和现场答辩演示流畅**为核心目标；避免过度工程化（不追求生产级高并发/高可用/复杂容错），严守 API 配额保护、图片阅后即焚隐私保护与真实 POI 防幻觉红线。
- **本片唯一闭环**：以 `.stitch/DESIGN.md`、`docs/ui-spec.md`（v2.2）及归档任务 `2026-12-22-v2-life-agent-design` 为单一真源（SSOT），将仓内 4 份核心规格与约束文档同步升级至 **`v2.2.0`**，完成 Clean-Slate 破坏性清理、最终技术决策落盘、需求-架构-接口 100% 可追溯对齐，并通过独立只读 `tlx-verify` 验收。
- **核心改动文件（共 4 份，严格满足切片 ≤ 12 上限）**：
  1. `docs/prd.md`（v1.1 → v2.2.0）
  2. `docs/architecture.md`（v1.1 → v2.2.0）
  3. `docs/api-contract.yaml`（OpenAPI 3.1.0，1.1.0 → 2.2.0）
  4. `AGENTS.md`（更新旧的 AI 使用范围限制以适配 v2.2.0 智轨对话与多模态本地生活问答/拍菜单，继续严守禁幻觉编店与异常确定性降级）
- **核心边界变化（v1.1 → v2.2.0）**：
  - **4 Tab 导航与多聚会上下文**：客户端重构为 `出行` · `聚点` · `AI 助手` · `足迹`（`常聚搭子` 收口至 `足迹` 分段器）；Android 本地 Room `local_sessions` 支持同时存在多个活跃聚会，默认展示最近操作的局并支持手动切换，通过显式 `activeSessionId` 统一关联聚点首页、拍菜单 `SESSION` 模式与 AI 助手上下文，杜绝跨局串味。
  - **免投票两态 H5 与聚会生命周期**：彻底删除 H5 投票 PK（`plan_votes`、`/votes`、投票脚本），收口为两态 H5；支持组织者手动结束与超聚会开始时间 12 小时服务端读时懒结束（零调度基础设施）；`COMPLETED` 状态在 H5 态 2 展示只读回顾（保留商家地址与导航，隐藏签到与报桌号），Android 端检测到结束后自动在本地 Room 生成足迹记录。
  - **2C2G 单进程快慢双轨 + 多模态生活助手**：Tab 1/2/H5 走确定性 REST + 异步 Job 轮询（Tab 2 公平选圈）；Tab 3 引入 LangGraph + 独立 SQLite Checkpoint（7 天记忆、支持历史回读与主动清空）+ `multipart/form-data` SSE 流式多模态核查；AI 写操作严格执行 Human-in-the-Loop（仅调用只读工具并生成结构化草案卡，创建/修改聚会必须用户点击确认后由客户端调业务 API 执行）。
  - **未建局截图草案防空局**：群聊截图解析抽为不绑定 `session_id` 的独立端点 `POST /api/v1/ai/parse-chat-image`，确认草案后再创建聚会，避免产生空聚会。
  - **视觉模型已确认**：默认模型名统一为 `LLM_MODEL=deepseek-flash`（用户已确认支持原生视觉输入，沿用严格 3 账号体系不增第 4 方 AI 供应商，Slice 1 正常实网联调并保留 `LLM_VISION_UNAVAILABLE` 运行期降级兜底）。
  - **端点数精确收口**：原 20 操作 − 删 1（`/votes`）+ 增 8 = **27 个有效操作（24 条路径模板）**。
- **留待后续切片**：
  - Slice 1（`server-core`）：FastAPI 双轨后端 + 业务/Checkpoint 双 SQLite + `probe_apis.py` 真实联调（含 `deepseek-flash` 多模态、和风预警/5m 降水/指数、高德 `/v5/place/text` 与静态图/骑行）+ `pytest` 契约零漂移单测；
  - Slice 2（`real-ui-mvp`）：免投票两态 H5 + Android 4 Tab 核心真机页（手动 `AppContainer`、`abiFilters` 禁 `x86_64`）与演示稿同步更新；
  - Slice 3（`closure-and-deploy`）：留存能力、端云缓存回显演示保障与 2C2G IP HTTPS 部署。

---

## 一、影响面分析（Diff-First）：新增 / 变更 / 破坏性删除清单

### 1.1 `docs/prd.md`（v1.1，189 行 → v2.2.0）

| 类别 | 精确位置（原行号） | 具体内容与变更动作 |
| :--- | :--- | :--- |
| **破坏性删除** | L5, L45, L48, L76, L80, L187 | 删除「三态 H5」「备选方案投票 PK」、Mermaid 投票节点 `V` 及 `FR-01` 态 2 投票段落，改免投票两态 H5 |
| **破坏性删除** | L46, L106, L187 | 删除「左滑单站换店 / 左滑换店」手势，统一改为显式 `48dp` **`换一家`** 按钮 |
| **破坏性删除** | L49, L109, L129–L131, L187, L189 | 删除平票摇一摇盲盒、P1.5 网红店「踢馆体检」与 P2 Glance 小组件（保留飞行模式离线与缓存回显查看） |
| **变更** | L3–L6 | 升级至 `v2.2.0`；适用范围对齐 4 Tab + 两态 H5 + 群 Webhook；修复 L6 前置调研断链（指向 `archive/` 下真实路径） |
| **变更** | L12–L56 | §1 补充日常出行 + 本地生活多模态 AI 参谋定位（课设精益交付，严守 3–8 人核心与 Non-Goals）；§2 流程图补充 Tab 1 `约人去这 →`、未建局截图/对话草案卡转入、`复制方案发群`、`到店拍菜单 ›`、12h 自动结束归入足迹 |
| **变更** | L74–L118 (`FR-01`–`FR-05`) | 补全多聚会切换（显式当前选中局，默认最近操作局）；对齐三选一出行 `地铁公交 \| 打车 \| 自驾`；补齐态 1 6 热门地铁站+确认卡+微信引导条、态 2 定案导航与 **`COMPLETED` 只读回顾（隐藏签到/报桌号，保留地址与导航）**；补齐 12h 自动结束+手动结束；补齐 45% 缺图与 35% 缺人均/营业时间诚实 UI；补齐 `≤230dp` 方案卡、5 维详情抽屉、2 动作状态栏通知、Webhook 推群；将工程黑话与用户可见文案严格区隔 |
| **变更** | L120–L127 (`FR-06/07`) | 收口至 Tab 4 `足迹` 双分段器（`城市足迹 \| 常聚搭子`）；明确足迹记录**方案、时间、地点、参与成员、实际到场情况、人均预算、聚会合照和个人评价**，聚会结束后自动归入足迹，本地 Room 存储且合照不上传云端，**明确不做年度统计与复杂偏好画像**；补冷启动空态与离线徽章 |
| **变更** | L137–L189 (§5–§8) | 领域模型去 `PlanVote`，`TravelMode` 含 `TAXI`，补 `checkin_status`/`table_note`/`active_session` 上下文；§6 写入 3 账号铁三角（`deepseek-flash` 已确认支持视觉）+ 配额熔断 + 6 项诚实降级 + **真实缓存回显（标明缓存与更新时间、禁 Mock 演示模式）** + ABI 禁 `x86_64`；§7 Non-Goals 追加禁 `.ics` 课表、禁 H5 投票、禁 OCR/Paraformer ASR/多平台冗余 AI/Mock 演示模式、禁年度统计与复杂偏好画像、禁后台 GPS；§8 更新 v2.2 验收基线 |
| **新增** | `FR-09`（Tab 1） | `出行` 日常入口：城市切换 + 本地 `chinesecalendar` 2026 调休胶囊、紧凑出门决策卡（和风预警/实况/2h 5m 降水/折叠指数）、起终点出行比价（1 主推 + 2 备选 + `约人去这 →`）、双锚点周边便民（`目的地周边 \| 我当前附近` + 最近门店导航） |
| **新增** | `FR-10`（Tab 3） | `AI 助手`：`生活对话`（7 天记忆、历史回读与清空、多模态本地生活图问答：群聊截图/菜单/餐厅/菜品/商家截图/出行图、未建局直接传截图出聚会草案卡、写操作必须用户点击确认、流式核查折叠、发图 2 选 1 不乱跳页、原生语音/发送互斥）+ `拍菜单`（`SESSION` 关联当前选中局复用组织者凭证 / `SOLO` 独立使用、3 桶筛选、外语直译、缺价「待核实」、图片阅后即焚不落盘）+ 纯黑 `#111111` 全屏服务员忌口大字卡 |

### 1.2 `docs/architecture.md`（v1.1，580 行 → v2.2.0）

| 类别 | 精确位置（原行号） | 具体内容与变更动作 |
| :--- | :--- | :--- |
| **破坏性删除** | L65, L246–L256, L378, L389–L390 | 删除 `plan_votes` 表、`POST /public/.../votes` 路由、投票状态机与清旧票事务 |
| **破坏性删除** | L3, L12, L15, L109, L377, L504, L512–L515, L531, L553, L562, L568, L578–L579 | 删除 H5 投票脚本与三态描述，收口为免投票两态 H5；重写旧 ADR-01 / ADR-07 |
| **破坏性删除** | L64, L70, L91–L92, L240, L366, L385, L394, L459–L461, L506–L510, L538, L553, L579–L580 | 清除左滑换店手势（保留 `POST /swap` 改称「换一家」按钮）、删 `SensorManager` 摇一摇、双案 PK 海报、Glance 小组件、P1.5 踢馆体检、旧 4 Tab 目录映射 |
| **变更** | L1–L114 (§1–§3) | 升级 v2.2.0 与课设务实边界；重构 C4 容器图（Android 4 Tab + 两态 H5 + FastAPI 快慢双轨 + 双 SQLite 文件 + 3 账号铁三角 `deepseek-flash` + 本地 `chinesecalendar` + 群 Webhook）；更新技术栈锁版（`langgraph`、`langgraph-checkpoint-sqlite`、`chinesecalendar`、OkHttp SSE、`@Multipart`、系统 `SpeechRecognizer`） |
| **变更** | L272–L323 (§4 数据模型) | 修正 L273 `geohash5≈4.9km` / `geohash6≈1.2×0.6km`；`weather_cache` 分级 TTL；`commute_cache` 补 `TAXI`/`BICYCLING`/`EBIKE`；`api_quota_usage` 增日/月双层桶；`TravelMode` 增 `TAXI`；Room `PartyFootprintEntity` 补参与成员/实际到场/人均预算快照，`LocalSessionEntity` 配合 `activeSessionId` 支撑多聚会切换，新增轻量 `TravelBriefingCacheEntity`（带 `cachedAt`）支撑答辩断网真数据回显 |
| **变更** | L356–L477 (§5–§6) | 清理状态机投票分支；新增 **`CONFIRMED → COMPLETED` 服务端读时懒切换（超 `target_time + 12h`）+ Android 端自动归入 Room 足迹**机制（零调度基础设施）；明确 H5 `COMPLETED` 态 2 只读回顾隐藏签到/报桌号；**明确保留既有 H5 `Idempotency-Key` 与启动僵尸 Job 清理，不叠加额外分布式幂等与 SSE 断流续传** |
| **变更** | L478–L580 (§7–§10) | 重组 4 Tab 工程目录（`travel`/`party`/`assistant`/`footprint`）+ `activeSessionId` 全局状态管理；更新 ADR-08–12 与 3 切片路线图 |
| **新增** | §4.4 & §5.4 | LangGraph 智轨架构：独立 `data/langgraph_checkpoints.db`（WAL、`cache_size=-4000`、7 天记忆 TTL 与主动清空）、只读工具集 + Human-in-the-Loop 草案卡确认（绝不直写业务库）、`multipart/form-data` SSE 流式核查、`Semaphore(3)`、`45s` 硬超时、异常友好提示重试 |
| **新增** | §6.5–§6.7 | 多模态阅后即焚不落盘三层管线（端侧压缩剥 EXIF → Nginx `client_body_buffer_size 5m` → FastAPI 绕过 `SpooledTemporaryFile` 直读内存 `bytearray ≤ 4 MB` → 魔数校验 → `finally` 清零、零图像日志）；Tab 1 `X-Device-Id` + 分级缓存 + 日/月熔断；GCJ-02 显式坐标 + `null` 兜底 + 端云双层真缓存回显（禁 Mock） |

### 1.3 `docs/api-contract.yaml`（OpenAPI 3.1.0，1.1.0 → 2.2.0）

| 类别 | 精确位置（原行号） | 具体内容与变更动作 |
| :--- | :--- | :--- |
| **破坏性删除** | L368–L402, L1361–L1363, L1424–L1435, L1443–L1499, L1997, L2035–L2040, L2052–L2091 | 删除 `POST /api/v1/public/sessions/{share_code}/votes`、4 个投票 Schema、`RecommendationPlan` 3 票数字段、`PublicSessionResponse.voting_plans` |
| **破坏性删除** | L5, L35, L37, L349, L354, L484, L570, L572, L2229 | 清除所有「三态 H5」「投票 PK」「清 `plan_votes`」「左滑换店」文案（保留 `POST /swap` 改称「换一家」） |
| **变更** | L4–L14, L110–L160, L343–L366, L644–L648 | 升级 `2.2.0`；`GET /sessions/{id}` 与 `GET /public/sessions/{code}` 补充 12h 读时懒切 `COMPLETED` 契约；`getPublicSession` 两态化且明确 `COMPLETED` 仅返只读回顾+导航（隐藏签到/报桌号操作）；`DeviceIdHeaderAuth` 覆盖 Tab 1/Tab 3/`/geo/search`；**保留 H5 `Idempotency-Key`**；严守 OpenAPI 3.1.0 零 `nullable:` |
| **变更** | L767–L773, L864–L906 | `TravelMode` 增 `TAXI`；`ParticipantSource` 增 `CHAT_IMAGE_AI`；扩展 `DegradationCode`（天气预警/5m 降水/调休/周边/公交/骑行/视觉/缓存过期等）与 `ErrorCode`（`DEVICE_ID_REQUIRED`、`IMAGE_TOO_LARGE`、`UNSUPPORTED_MEDIA_TYPE`、`IMAGE_UNREADABLE`、`THREAD_NOT_FOUND`、`AMAP_DIRECTION_FAILED`、`AI_PROVIDER_UNAVAILABLE`） |
| **新增** | Tags / Responses / Common Schemas | 新增 `Travel`、`Assistant` Tag；`413 PayloadTooLargeError`、`415 UnsupportedMediaTypeError`；`Gcj02Point`（显式 `gcj02_lat`/`gcj02_lng`）与 `CacheMeta`（含 `is_stale`/`cached_at` 支撑答辩缓存回显标注） |
| **新增** | Tab 1 `Travel`（3 端点） | `GET /api/v1/travel/briefing`、`POST /api/v1/travel/commute`、`POST /api/v1/travel/nearby` |
| **新增** | Tab 3 & 多模态 `Assistant`（5 操作 / 4 路径） | `POST /api/v1/ai/parse-chat-image`（不绑 `session_id`，`multipart/form-data`，避免空聚会，支持 `DeviceId` 或 `Organizer`）、`POST /api/v1/ai/chat/stream`（`multipart/form-data` 支持文本 + 可选本地生活图片 `≤4 MB`，SSE `text/event-stream` + `AiStreamEvent` 含只读核查步骤/真店卡/人机确认草案卡）、`GET /api/v1/ai/threads/{thread_id}` & `DELETE /api/v1/ai/threads/{thread_id}`（7 天记忆回读与清空）、`POST /api/v1/ai/menu/analyze`（`multipart/form-data`，`SESSION` 复用 `Organizer` 凭证 / `SOLO` 独立 `DeviceId`，3 桶菜品 + `WaiterCardSummary`） |

### 1.4 `AGENTS.md`（局部精准更新）
- 仅更新「AI 严禁幻觉编店」红线条目：允许 `deepseek-flash` 承担 v2.2.0 授权范围（微信群聊文字/截图解析、高德真店批量语义打标缓存、Tab 3 本地生活多模态问答、拍菜单 3 桶分析与只读工具草案生成），**明确要求写操作必须用户点击确认、上传图片阅后即焚不落盘、继续严禁幻觉编店与异常确定性降级**；其余红线（高德配额/QPS、和风硬熔断、裸 IP HTTPS、Android ABI 禁 `x86_64`、Non-Goals）原样保留。

---

## 二、需求-架构-接口可追溯矩阵（RTM）

| REQ ID | SSOT & 拍板来源 | `docs/prd.md` | `docs/architecture.md` 模块 / 存储 / 护栏 | `docs/api-contract.yaml` 端点 / Schema |
| :--- | :--- | :--- | :--- | :--- |
| **REQ-01–03** 视觉 Tokens、无障碍、全人话 | `.stitch/DESIGN.md`；`docs/ui-spec.md:11-45` | §1, §6.5, §8 | §1 原则、§3.1 双端同源 Token、§7.2 零黑话门禁 | 面向展示字段（`cost_display`/`opentime_display` 零工程术语） |
| **REQ-04** 缺项 `null`、6 项降级 & 缓存回显保障 | `docs/ui-spec.md:14,117-125`；用户拍板 §8 | `FR-03`, §6.3 | 缺价 `-15` 分、服务端旧缓存 `is_stale` + Android Room 本地快照（含 Tab 1 简报缓存 + 更新时间标注，禁 Mock） | OpenAPI 3.1 `type: [..., 'null']`、`DegradationCode`、`CacheMeta` |
| **REQ-05** 4 Tab 骨架 & 多聚会切换 | `.stitch/DESIGN.md:171`；`docs/ui-spec.md:52`；用户拍板 §7 | §1, §2, `FR-01` | 4 Tab 目录 + Room `local_sessions` + 全局 `activeSessionId` 联动 Tab 2/拍菜单/AI 上下文 | `Travel`/`Sessions`/`Participants`/`Planning`/`PublicH5`/`Assistant` 全分组 |
| **REQ-06–09** Tab 1 调休、决策卡、比价、双锚点便民 | `docs/ui-spec.md:55-67` | `FR-09` | `travel` 路由 + `qweather`/`amap` 网关 + 本地 `chinesecalendar`；`geohash5/6` 缓存 + `singleflight` + 日/月熔断 | `GET /api/v1/travel/briefing`、`POST /api/v1/travel/commute`、`POST /api/v1/travel/nearby`、`Gcj02Point`、`CacheMeta` |
| **REQ-10** Tab 2 征集大厅 + 群聊文字/截图建局（无空局） | `docs/ui-spec.md:70-73`；用户拍板 §4 | `FR-01` | `sessions`/`participants` 路由 + 独立无会话截图解析 + `BEGIN IMMEDIATE` | `POST/GET/PATCH /sessions`、`participants/*`、`POST /parse-chat`、`POST /api/v1/ai/parse-chat-image`（不绑 `session_id`） |
| **REQ-11–13** 地图选方案、`换一家`、详情、`复制方案发群` | `docs/ui-spec.md:74-81`；`.stitch/DESIGN.md:163-179` | `FR-02`, `FR-03`, `FR-04` | 公平选圈异步 Job（`Semaphore(2)`/`45s`/僵尸清理）+ 0 外呼 `swap`；本地拼发群文案（0 API） | `POST /generate`、`GET /jobs/{job_id}`、`GET /plans`、`POST /plans/{plan_id}/swap`（去左滑/去清票）；`RecommendationPlan`（去 3 票数） |
| **REQ-14/16** 定案护航、12h 懒结束、Webhook、2 动作通知 | `docs/ui-spec.md:82-86,112`；用户拍板 §5 | `FR-05` | `confirm` + 签到 + 临时加场（0 外呼）+ **服务端读时懒切 `COMPLETED`（12h）+ 端侧自动归入足迹** + `CalendarContract`/`NotificationCompat.Action` | `POST /sessions/{id}/confirm`、`GET/PATCH /sessions/{id}`、`PUT /public/.../checkin`、`POST /sessions/{id}/after-party` |
| **REQ-15** 免投票两态 H5（含 `COMPLETED` 只读回顾） | `docs/ui-spec.md:104-111`；用户拍板 §5 | `FR-01`, `FR-05`, §7 | `public` 路由 + 两态静态页（**删 `plan_votes` 与投票脚本**）；**保留 `Idempotency-Key`**；`COMPLETED` 隐藏签到/报桌号 | `GET /public/sessions/{code}`（去 `voting_plans`，两态+`COMPLETED` 只读）、`POST /public/.../participants`、`PUT /public/.../checkin`（**已删 `/votes`**） |
| **REQ-17/18** Tab 3 多模态生活对话、7 天记忆、人机确认草案 | `docs/ui-spec.md:89-93`；用户拍板 §2–§4 | `FR-10` | `assistant` 路由（`multipart/form-data` SSE）+ LangGraph 只读工具 + 独立 `langgraph_checkpoints.db`（7d TTL）+ 草案卡点击写库 + 系统原生语音 | `POST /api/v1/ai/chat/stream`（文本+可选本地生活图片→SSE）、`GET/DELETE /api/v1/ai/threads/{thread_id}`、`AiStreamEvent`、`AiSessionDraftCard` |
| **REQ-19/20** Tab 3 拍菜单（`SESSION`/`SOLO`）+ 服务员忌口卡 | `docs/ui-spec.md:94-97`；用户拍板 §4 | `FR-10`, `FR-05` | `multimodal` 纯内存阅后即焚三层管线（Nginx 5m 缓冲 + 绕过 `SpooledTemporaryFile` + `bytearray ≤ 4 MB` + 魔数 + `finally` 清零）+ `screenBrightness=0.9f` | `POST /api/v1/ai/menu/analyze`（`SESSION` 复用 `Organizer` / `SOLO` 独立 `DeviceId`）、`MenuAnalyzeResponse`、`WaiterCardSummary` |
| **REQ-21–23** Tab 4 `足迹`（自动归档完整字段）& `常聚搭子` | `docs/ui-spec.md:100-102,125`；用户拍板 §5–§6 | `FR-06`, `FR-07`, `FR-08` | 纯本地 Android Room（`party_footprints` 含方案/时间/地点/成员/实际到场/预算/合照/评价、`squad_profiles`、`merchant_preferences`），合照不上云，不做年度统计/画像 | 复用 `POST /api/v1/geo/search` 与 `POST /participants/batch` |
| **REQ-24/25** 3 账号铁三角、`deepseek-flash` 视觉、2C2G 红线 | `2026-12-22` 归档；`AGENTS.md`；用户拍板 §1–§3 | §6, §7 | 2C2G `uvicorn --workers 1` + 双 SQLite WAL + `deepseek-flash` + 高德/和风熔断 + ABI 禁 `x86_64` + 隐私前置 | `GET /health`、`401/409/410/413/415/429/503` 统一 `ErrorResponse` |

---

## 三、已锁定决策与理由（用户评审通过）

1. **AI 对话流式核查与记忆**：选 **Tab 3 `multipart/form-data` SSE + 独立 SQLite Checkpoint（`data/langgraph_checkpoints.db`，7 天 TTL、支持历史回读与清空）+ Tab 2 异步 Job 轮询**，弃全站轮询与同库存储。*理由*：隔离 SQLite 单写者锁竞争、兼顾实时流式核查与多模态带图零落盘问答；不叠 SSE `Last-Event-ID` 断点续传，异常友好提示+重试或历史回读即可。*重评前提*：后续脱离课设演进多实例生产部署时迁 PostgreSQL/Redis Stream。
2. **AI 权限与防空局**：选 **LangGraph 仅只读工具 + 写操作 Human-in-the-Loop 草案卡确认 + 无会话绑定 `POST /api/v1/ai/parse-chat-image`**，弃 AI 自动落库与先建空局再传图。*理由*：天然匹配双 SQLite 无跨库事务边界，杜绝 AI 误写与垃圾空局。
3. **视觉模型与三账号铁三角**：锁定 **`LLM_MODEL=deepseek-flash`**（用户已确认支持原生视觉输入），严守高德 + 和风 + DeepSeek 三账号体系（不增第 4 方 AI/OCR/ASR，Tab 3 语音走 Android 原生系统语音），Slice 1 正常实网联调并保留 `LLM_VISION_UNAVAILABLE` 运行期降级兜底；同步更新 `AGENTS.md` 放开 AI 能力边界同时继续严禁幻觉编店。
4. **多模态上传与阅后即焚不落盘**：选 **`multipart/form-data` + 端/Nginx/FastAPI 三层纯内存管线**，弃 Base64 JSON；堵死 Nginx `client_body_temp_path`（配 `client_body_buffer_size 5m`）与 Starlette `SpooledTemporaryFile`（`>1MB` 默认落 `/tmp`，改流式直读 `bytearray ≤ 4 MB`），魔数验图、`finally` 清零、日志零图像留存。
5. **聚会生命周期、足迹与多局切换**：选 **手动结束 + 服务端读时懒切 `COMPLETED`（超 `target_time + 12h`，零调度器）+ Android 端自动归入本地 Room 足迹 + H5 态 2 `COMPLETED` 只读回顾（隐藏签到/报桌号）+ `activeSessionId` 多局显式上下文**；足迹记录方案/时间/地点/成员/实际到场/人均预算/本地合照/评价，明确不做年度统计与复杂偏好画像。
6. **课设务实防护与既有幂等保留**：选 **保留既有 H5 `Idempotency-Key`（支撑态 1 改表与态 2 4 态签到不刷脏数据）与启动僵尸 Job 清理 + Tab 1 `X-Device-Id` + `geohash5/6` 分级缓存 + 日/月配额熔断 + 端云双层真缓存回显（标更新时间，禁 Mock）**，弃新增分布式幂等表与复杂生产级容错。

---

## 四、Swarm 并行编排与模型配置（全部使用 `gemini-helium-high`）

- **互不重叠文件所有权（3 位作者并行 + 1 位独立只读验收 + 1 位卡顿监控）**：
  1. `prd-author`（`gemini-helium-high`）：独占写入 `docs/prd.md` 与 `AGENTS.md`
  2. `arch-author`（`gemini-helium-high`）：独占写入 `docs/architecture.md`
  3. `contract-author`（`gemini-helium-high`）：独占写入 `docs/api-contract.yaml`
  4. `verifier`（`gemini-helium-high`，严格只读，三份文档改完后拉起）：执行独立 `tlx-verify`
  5. `monitor`（`gemini-helium-high`）：Swarm 卡顿监控
- **共享契约冻结表（全部作者严格同频）**：
  - 版本号：`v2.2.0` / OpenAPI `3.1.0` `info.version: 2.2.0`
  - 精确 27 个操作 / 24 条路径模板（见 §二 RTM 及 §1.3 清单；总览与计数完全一致）
  - 枚举统一：`TravelMode: [TRANSIT, TAXI, DRIVING, WALKING]`、`ParticipantSource: [MANUAL, CHAT_AI, CHAT_IMAGE_AI, WEB_FORM]`、`MenuAnalyzeMode: [SESSION, SOLO]`、`MenuBucket: [AVOID, ADJUST, SAFE]`、`NearbyAnchorType: [DESTINATION, CURRENT_LOCATION]`、`NearbyCategory: [PARKING, PHARMACY_24H, EV_CHARGER, RESTROOM]`
  - 公共对象：`Gcj02Point`（新端点显式 `{gcj02_lat, gcj02_lng}`，老端点保扁平 `gcj02_*`）、`CacheMeta`（含 `cache_hit`, `cache_bucket`, `cached_at`, `ttl_seconds_remaining`, `is_stale`）、`AiStreamEvent` 联合体
  - 模型口径：`LLM_MODEL=deepseek-flash`（原生视觉已确认支持，保留 `LLM_VISION_UNAVAILABLE` 运行期降级）
  - 零遗留红线：绝不残留 `plan_votes`、`/votes`、`vote.js`、三态 H5、投票 PK、左滑换店、`SensorManager`、踢馆体检、Glance、`nullable:`；不引入 `.ics` 课表（仅保留 `CalendarContract` 加入日历）

---

## 不动区与风险

- **不动区（本片严禁修改）**：
  - SSOT 真源：`.stitch/DESIGN.md`、`docs/ui-spec.md`、`docs/gatherpoint-v2-prototype.html`、`.trellis/tasks/archive/coding-leaf/2026-12-22-v2-life-agent-design/`
  - 既有调研与演示文件：`docs/feasibility-report.md`、`docs/api-setup-guide.md`、`docs/gatherpoint-direction-deck.html`、`docs/gatherpoint-presentation.html`
  - 工具链与密钥：`.trellis/bin/`、`.agents/`、`.local-secrets/`
- **残余风险与缓解**：
  - 虽已确认 `deepseek-flash` 支持视觉，仍须在 Slice 1 `probe_apis.py` 中与和风新端点、高德 `/v5/place/text` 一同做真实联调验通，并靠 `LLM_VISION_UNAVAILABLE` 与旧缓存回显兜底现场答辩波动。
  - `.stitch/DESIGN.md` 与 `docs/ui-spec.md` 存在少量像素级微差（如 BottomSheet `28%/58%/88%` vs `25%/55%/88%`），不篡改 SSOT 原文，统一以 `.stitch/DESIGN.md` 为视觉 Token 精确真源。

---

## 验证方式

三份规格文档与 `AGENTS.md` 改完后，由独立只读 `verifier`（`tlx-verify`）执行全部验收门禁：
1. **OpenAPI 3.1.0 结构与严格规范脚本验证**（Python `yaml.safe_load`）：
   - `docs/api-contract.yaml` 合法 YAML、`openapi == "3.1.0"`、`info.version == "2.2.0"`、零 `nullable:` 键、零悬空 `$ref`、精确 24 路径模板 / 27 操作、`/votes` 路径为 0 命中、`POST /api/v1/ai/chat/stream` 与 `POST /api/v1/ai/parse-chat-image`、`POST /api/v1/ai/menu/analyze` 均采用 `multipart/form-data`、`Idempotency-Key` 仍保留于 H5 `participants` 与 `checkin`。
2. **Clean-Slate 旧词零残留扫描**：
   - `rg -n "plan_votes|/votes|vote\.js|投票 PK|三态 H5|左滑换店|左滑单站|SensorManager|踢馆体检|Glance" docs/prd.md docs/architecture.md docs/api-contract.yaml AGENTS.md` 确认 0 处误留（仅允许在 Non-Goals / 变更说明中声明已彻底移除且无死链/废弃壳子）。
3. **跨文档一致性、RTM 与硬红线精审**：
   - 核对 RTM 全部 `REQ-01`–`REQ-25` 在 4 份文档 100% 闭环；核对版本号、端点/表数、枚举、错误码、降级码、`deepseek-flash` 口径、3 账号铁三角、高德 `≤ 2 QPS` / 和风硬熔断、GCJ-02 显式坐标、缺项 `null`、2C2G 单进程、阅后即焚不落盘、12h 懒结束与 H5 `COMPLETED` 隐藏签到、多聚会 `activeSessionId`、缓存回显禁 Mock 全部跨文档一致。
4. **Trellis 规范检查**：
   - `node .trellis/bin/cli.js spec check` 退出码 `0`。

---

## 关键文件与接力

- **关键文件**：`docs/prd.md`、`docs/architecture.md`、`docs/api-contract.yaml`、`AGENTS.md`
- **决策与理由**：见上方「三、已锁定决策与理由」（已评审通过）。
- **下一步**：执行 `node .trellis/bin/cli.js task start v2-architecture-and-contract`，启动全氦模型 Swarm 并行改写 4 份文档并执行独立 `tlx-verify`，验收通过后汇报用户确认归档。
