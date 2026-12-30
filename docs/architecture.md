# 系统架构与工程设计说明书：聚点（GatherPoint）

> **文档状态**：v2.2.0（4 Tab 生活出行与多模态 AI 助手 + 免投票两态 H5 + 双 SQLite 快慢双轨 + 课设务实精益交付基线）  
> **更新日期**：2026-12-24  
> **配套机器契约**：[api-contract.yaml](file:///d:/code/Workspace/AndroidProjectEND/workspace/docs/api-contract.yaml)（OpenAPI 3.1.0 单一真源，27 个操作 / 24 条路径模板）  
> **上游需求与视觉真源**：[prd.md](file:///d:/code/Workspace/AndroidProjectEND/workspace/docs/prd.md) · [DESIGN.md](file:///d:/code/Workspace/AndroidProjectEND/workspace/.stitch/DESIGN.md) · [ui-spec.md](file:///d:/code/Workspace/AndroidProjectEND/workspace/docs/ui-spec.md) · [feasibility-report.md](file:///d:/code/Workspace/AndroidProjectEND/workspace/docs/feasibility-report.md) · [api-setup-guide.md](file:///d:/code/Workspace/AndroidProjectEND/workspace/docs/api-setup-guide.md)

---

## 1. 架构目标与核心工程原则

**聚点（GatherPoint）**是面向 3–8 人高频熟人小团体的本地生活与众意聚会决策应用，也是以**真实 API 跑通、功能完整、UI 精致、技术亮点与现场答辩演示流畅**为目标的 Android 课程设计。系统由 **Android 原生客户端（4 Tab：`出行` · `聚点` · `AI 助手` · `足迹`）+ 零构建免装两态 H5（赴约同伴）+ 2C2G 国内单机快慢双轨服务端** 组成。

> **务实范围原则**：不追求生产级高并发、高可用或分布式容错基础设施（不引入消息队列、调度器、分布式幂等表或 SSE 断点续传）；集中守住三条不可退让的底线：**API 配额防超支与防刷**、**用户上传图片阅后即焚不落盘**、**严禁 AI 幻觉编造商家**。

全系统围绕六条工程原则构建：

1. **把不确定性关进笼子**：核心业务状态、硬底线过滤、公平度算分 100% 确定性可控；高德、和风、DeepSeek 三家官方外部依赖全部经服务端统一代理、**限流、分级缓存、日/月双层熔断与诚实降级**。
2. **快慢双轨与人机确认（Human-in-the-Loop）**：Tab 1/2 与 H5 走确定性 REST + 异步 Job 轮询；Tab 3 引入 LangGraph 流式核查，但 AI **仅允许调用只读工具并生成结构化草案卡**，所有创建/修改聚会的写操作必须由用户点击确认后由客户端调用业务 REST API 执行。
3. **共享放云端、隐私留本机、图片不上盘**：跨人协作（期望/轻签到）与省额缓存存云端 `data/gatherpoint.db`；AI 7 天对话记忆隔离存 `data/langgraph_checkpoints.db`；常聚搭子、红黑榜、图文足迹（含合照 URI）与离线快照留 Android 本地 Room；群聊截图/餐厅图/菜单图全程纯内存阅后即焚。
4. **契约先行（Contract-First）**：以 [api-contract.yaml](file:///d:/code/Workspace/AndroidProjectEND/workspace/docs/api-contract.yaml)（OpenAPI 3.1.0，27 个操作 / 24 条路径模板）作为三端唯一接口真源，服务端自动化单测校验 `app.openapi()` 零漂移。
5. **真实数据优先 + 真缓存回显（禁 Mock 演示模式）**：开发联调与现场答辩一律直连真实服务端与真实外部 API；上游限流或弱网时仅回放服务端/端侧已落库的**真实历史缓存**，并显式标注「缓存数据」与更新时间，严禁编造假商家、假价格或假菜单。
6. **坐标、单位与文案全链路显式化**：全系统经纬度统一高德原生 **GCJ-02**（新端点使用 `Gcj02Point { gcj02_lat, gcj02_lng }`，老端点保持扁平 `gcj02_*`），耗时区分秒与分钟，时间带时区 ISO-8601；工程术语严禁泄露至用户可见界面文案。

---

## 2. 系统总体架构（C4 视图）

### 2.1 容器与部署视图（Container & Deployment）

```mermaid
flowchart TB
    subgraph Users["用户侧（4 Tab 原生 + 免投票两态 H5）"]
        ORG["组织者 Android App (com.gatherpoint.mvp)<br/>Kotlin + Compose + MVVM + Room(6表)<br/>4 Tab: travel / party / assistant / footprint<br/>+ 高德 3D 地图 SDK + 系统语音"]
        COMP["赴约同伴免装两态 H5 (web/)<br/>系统相机扫码 / 系统浏览器打开<br/>index.html + styles.css + api/form/result.js"]
    end

    subgraph Server2C2G["2C2G 国内云服务器（单机部署）"]
        NGINX["Nginx 反向代理 :443<br/>受信任 IP SSL + IP 限速<br/>client_max_body_size 5m<br/>client_body_buffer_size 5m<br/>托管 /web · 透传 /api 与 /health"]
        API["FastAPI + Uvicorn (--workers 1)<br/>快轨: Tab 1/2/H5 REST + 异步 Job 轮询<br/>慢轨: LangGraph 只读工具 + SSE 流式核查<br/>纯内存 multipart 多模态管线 (≤4 MB)"]
        DB_BIZ[("data/gatherpoint.db<br/>aiosqlite + WAL<br/>12 表: 4业务 + 1协作 + 7支撑")]
        DB_CKPT[("data/langgraph_checkpoints.db<br/>AsyncSqliteSaver + WAL<br/>7天记忆 · cache_size=-4000<br/>按 X-Device-Id 隔离")]
    end

    subgraph LocalLib["本地开源库 & 群通知"]
        CAL["chinesecalendar (本地离线)<br/>2026 法定节假日与调休"]
        HOOK["群聊机器人 Webhook<br/>定案与出发通知推送"]
    end

    subgraph External["3 账号官方 API 铁三角（服务端统一代理）"]
        AMAP_WEB["高德 Web 服务<br/>POI 2.0 / 测距 / 公交 / 骑行 / 静态图<br/>令牌桶 ≤ 2 QPS · 日/月双熔断"]
        QW["和风天气 QWeather (专属 Host)<br/>预警 / 实况 / 5m降水 / 24h-72h-7d / 指数<br/>全端点共享月熔断 45,000 / 日 1,800"]
        LLM["DeepSeek (LLM_MODEL=deepseek-flash)<br/>已确认原生视觉输入<br/>群聊文字与截图 / 打标 / 对话 / 拍菜单"]
    end

    AMAP_SDK["高德 Android 3D 地图 SDK<br/>包名 + SHA1 绑定（仅地图渲染）"]

    ORG -->|"HTTPS REST + multipart + SSE<br/>X-Device-Id / X-Organizer-Token"| NGINX
    COMP -->|"HTTPS REST<br/>share_code / Idempotency-Key"| NGINX
    ORG -.->|"本地图层展示（排除 x86_64）"| AMAP_SDK
    NGINX --> API
    API --> DB_BIZ
    API --> DB_CKPT
    API --> CAL
    API -.->|"用户主动触发"| HOOK
    API -->|"httpx AsyncClient"| AMAP_WEB
    API -->|"httpx AsyncClient"| QW
    API -->|"httpx AsyncClient"| LLM
```

### 2.2 端云数据归属矩阵

| 归属与数据库文件 | 实体 / 表 | 职责说明 | 访问与同步策略 |
| :--- | :--- | :--- | :--- |
| **云端 `gatherpoint.db`（业务 4 表）** | `party_sessions` | 聚会局上下文、10 位 Base32 短码、团长私匙哈希、4 态流转（含读时 12h 懒结束）、`planning_version`、定案快照 | 组织者读写；同伴经 `share_code` 读脱敏两态视图 |
| **云端 `gatherpoint.db`（业务 4 表）** | `participant_expectations` | 3–8 位成员出发地（GCJ-02）、4 类出行方式、预算上限、硬忌口、品类偏好、幂等键 | 组织者全量管理；同伴经 H5 态 1 提交/修改自身记录 |
| **云端 `gatherpoint.db`（业务 4 表）** | `cached_poi_profiles` | 高德真店基础数据（7 天 TTL）与 AI 语义标签（30 天 TTL，`tag_source`）合并缓存 | 全站共享复用；7 天刷新高德字段时不洗掉有效 LLM 标签 |
| **云端 `gatherpoint.db`（业务 4 表）** | `recommendation_plans` | 胜出商圈、正餐+续摊组合、透明 5 维拆解、每人通勤明细与 Top 10–15 候选池（无投票字段） | 供地图选案、显式 **`换一家`** 零外呼换店与定案锁定 |
| **云端 `gatherpoint.db`（协作 1 表）** | `session_checkins` | 聚会当天 4 态轻签到与可选桌号备注（`CONFIRMED` 态写入，纯点击禁 GPS） | 每局 `≤ 8` 行，保留 `Idempotency-Key` 防重复脏行 |
| **云端 `gatherpoint.db`（支撑 7 表）** | `generation_jobs` / `hub_grid_cache` / `geo_search_cache` / `commute_cache` / `weather_cache` / `nearby_cache` / `api_quota_usage` | 异步生成任务追踪、商圈网格/地标/6 方式通勤/分级天气/双锚点周边缓存、日/月双层配额熔断计次 | 仅服务端内部读写，隔离第三方配额与并发抖动 |
| **云端 `langgraph_checkpoints.db`** | `assistant_threads` + LangGraph 内部表 (`checkpoints` / `writes`) | Tab 3 AI 助手 7 天对话记忆、线程归属索引与主动清空 | 独立 SQLite 文件，严格按 `X-Device-Id` 隔离；严禁存图片字节/巨量原始 POI JSON |
| **Android 本地 Room（私有 3 表）** | `squad_profiles` | 常聚搭子档案（常用出发地、出行方式、固定忌口） | 纯本地不上云；一键批量带入 `participants/batch` |
| **Android 本地 Room（私有 3 表）** | `merchant_preferences` | 团长红黑榜（`WHITELIST` 加权 / `BLACKLIST` 永久屏蔽） | 纯本地不上云；调 `POST /generate` 或 `after-party` 临时透传 `poi_id[]` |
| **Android 本地 Room（私有 3 表）** | `party_footprints` | 聚会足迹（方案、时间、地点、参与成员、实际到场、人均预算、本地合照 URI、个人评分与短评） | 聚会完成后自动归入；合照永不上云；**不做年度统计与复杂偏好画像** |
| **Android 本地 Room（支撑 3 表）** | `local_sessions` / `confirmed_plan_snapshots` / `travel_briefing_cache` | 多活跃聚会凭证清单（配合 `activeSessionId` 切换）、定案离线快照、Tab 1 出行简报真缓存（含 `cachedAt`） | 支撑多局上下文隔离、飞行模式离线查看与答辩断网真数据回显 |

> **表数量核验**：云端业务库 `data/gatherpoint.db` 精确 **12 张表**（4 业务 + 1 协作 + 7 支撑）；云端 AI 记忆库 `data/langgraph_checkpoints.db` 独立管理（含 `assistant_threads` 与 LangGraph 原生 checkpoint 表）；Android 本地 Room 精确 **6 张表**。

---

## 3. 技术栈精确锁版

> **锁版原则**：Android 端沿用本机 Gradle 缓存中已实测零卡死的构建配方（见 [feasibility-report.md](file:///d:/code/Workspace/AndroidProjectEND/workspace/docs/feasibility-report.md)）；服务端基于 Python `3.11` 异步生态，Slice 1 生成精确锁文件提交仓库。

### 3.1 Android 原生客户端（`android/`）

| 分类 | 技术 / 依赖 | 锁定版本 / 配置 | 选型与避坑说明 |
| :--- | :--- | :--- | :--- |
| **应用标识** | `applicationId` / `namespace` | `com.gatherpoint.mvp` | 沿用高德控制台已验证绑定包名，零返工 |
| **构建链** | Gradle / AGP / JDK | Gradle `8.13` · AGP `8.12.2` · JDK `21`（`jvmTarget = 17`） | 严禁回退 AGP `8.5.2`（缺失 `build-tools 34.0.0` 会卡死） |
| **SDK 与 ABI** | `minSdk` / `compileSdk` / `targetSdk` / `buildTools` | `26` / `35` / `35` / `35.0.0`；`abiFilters = ["arm64-v8a", "armeabi-v7a"]` | **严禁包含 `x86_64`**，防止高德地图 `.so` 缺失黑屏 |
| **语言与编译** | Kotlin / KSP | Kotlin `2.2.10` · KSP `2.2.10-2.0.2` | 全走 `ksp()`，禁用 `kapt` |
| **UI 与导航** | Jetpack Compose / Material 3 / Navigation | Compose BOM `2025.05.01` · `navigation-compose:2.8.9` | 视觉 Token 100% 同步 [DESIGN.md](file:///d:/code/Workspace/AndroidProjectEND/workspace/.stitch/DESIGN.md)（Warm Hearth `#F6F4EF`/`#FFFFFF`/`#C2410C`） |
| **架构与 DI** | MVVM + `StateFlow` + 手动 `AppContainer` | 零第三方 DI 插件 | 规避 Hilt/KSP2 构建碰撞；集中持有 `activeSessionId` 等跨 Tab 显式状态 |
| **本地持久化** | Room + DataStore Preferences | `androidx.room:*:2.7.1`（KSP）· `datastore-preferences:1.1.x` | Room 存 6 张表（含足迹与简报真缓存）；DataStore 存隐私标识、`device_id`（UUIDv4）、`active_session_id`、上次城市与服务地址 |
| **网络与流式** | Retrofit + OkHttp（SSE/`@Multipart`）+ `kotlinx.serialization` | `retrofit:2.11.0` · `converter-kotlinx-serialization:2.11.0` · `okhttp:4.12.0` · `kotlinx-serialization-json:1.8.1` | 强类型 DTO；Tab 3 走 OkHttp 直读 `text/event-stream` 与 `@Multipart` 上传内存 JPEG 字节数组 |
| **图片与长图** | Coil + Android `Canvas` / `MediaStore` | `io.coil-kt:coil-compose:2.7.0` | 离屏海报强制 **`.allowHardware(false)`** + 3 秒超时 + 45% 缺图暖色品类矢量占位 |
| **地图与原生能力** | 高德 3D SDK + 原生系统 API | `com.amap.api:3dmap:10.0.600` · `zxing-core:3.5.3` · `work-runtime-ktx` · `CalendarContract` · `PickVisualMedia` · `SpeechRecognizer` | 3D 地图与静态图、本地二维码、`加入日历`（不做 `.ics` 课表导入）、状态栏 2 动作赴约通知、相册内存压缩剥 EXIF、Tab 3 免费系统原生语音（零第三方 ASR） |

### 3.2 轻量服务端（`server/`）

| 分类 | 技术 / 依赖 | 锁定版本 / 配置 | 选型说明 |
| :--- | :--- | :--- | :--- |
| **运行时** | Python + ASGI 服务器 | Python `3.11.x` · `uvicorn[standard]`（`--workers 1`） | 2C2G 单进程省内存，契合 SQLite WAL 与内存 `singleflight` 锁 |
| **Web 与契约** | FastAPI + Pydantic v2 | `fastapi>=0.115,<1.0` · `pydantic>=2.10,<3.0` | 原生输出 OpenAPI 3.1.0，支持 `app.openapi()` 零漂移校验 |
| **双数据库** | SQLite 3 + `aiosqlite` | `aiosqlite>=0.20` | 业务库 `data/gatherpoint.db` + 独立记忆库 `data/langgraph_checkpoints.db` |
| **AI 编排** | LangGraph + Checkpoint SQLite | `langgraph>=0.3,<1.0` · `langgraph-checkpoint-sqlite>=2.0` | 仅挂载只读工具（天气/通勤/高德真店/草案结构化）；严禁引入 Dify |
| **外部客户端与日历** | `httpx` + `chinesecalendar` | `httpx>=0.28` · `chinesecalendar>=1.10` | 连接池直调 3 账号铁三角；本地离线计算 2026 法定节假日与调休 |
| **测试与体检** | `pytest` + `pytest-asyncio` + `pyyaml` | `pytest>=8.0` · `pytest-asyncio>=0.24` · `pyyaml>=6.0` | 契约比对、算法不变量、阅后即焚不落盘单测与 `probe_apis.py` 实网体检 |
| **外部模型口径** | DeepSeek 官方 OpenAI 兼容接口 | `LLM_MODEL=deepseek-flash`（默认） | 用户已确认支持原生视觉输入；严格沿用 3 账号体系不增第 4 方 AI/OCR/ASR，运行期保留 `LLM_VISION_UNAVAILABLE` 优雅降级 |

### 3.3 同伴免装两态 H5 与部署（`web/` + `deploy/`）

| 分类 | 技术 / 方案 | 说明 |
| :--- | :--- | :--- |
| **前端实现** | 零构建原生 HTML5 + CSS3 + ES6 Modules | `index.html`、`styles.css`、`js/api.js`、`js/form.js`、`js/result.js`；零构建依赖、零调试栏、共享 Warm Hearth Tokens |
| **反向代理与 HTTPS** | Nginx + 受移动系统信任的 IP SSL 证书 | 监听 `:443`；配置 `client_max_body_size 5m; client_body_buffer_size 5m;` 杜绝上传落盘；`/api/v1/ai/chat/stream` 关闭缓冲（`proxy_buffering off;`） |
| **防微信裸 IP 拦截** | `MicroMessenger` UA 检测 + 顶置暖琥珀引导条 | 提示「点右上角 `···` 在浏览器打开更顺畅」，内置一键 `复制链接` 按钮 |

### 3.4 全站 API 端点总览（27 个操作 / 24 条路径模板）

> 与 [api-contract.yaml](file:///d:/code/Workspace/AndroidProjectEND/workspace/docs/api-contract.yaml)（OpenAPI `3.1.0` / `info.version: 2.2.0`）逐条对齐。

| 类别 | 路径模板（24 条） | HTTP 方法 / 操作（27 个） | 鉴权与关键契约说明 |
| :--- | :--- | :--- | :--- |
| **保留/修订（17 路径 / 19 操作）** | `/health` | `GET` | 含 `amap:search`、`amap:lbs`、`qweather:weather`、`llm` 配额与熔断状态 |
| | `/api/v1/geo/search` | `POST` | `Organizer` / `ShareCode` / `DeviceId`；锁城点击搜索（禁打字联想），可选 `CacheMeta` |
| | `/api/v1/sessions` | `POST` | 创建聚会局，返回 `organizer_token` 与 `share_code` |
| | `/api/v1/sessions/{session_id}` | `GET`, `PATCH` | `Organizer`；`GET` 含 12h 读时懒切 `COMPLETED`；`PATCH` 支持手动结束 |
| | `/api/v1/sessions/{session_id}/confirm` | `POST` | `Organizer`；锁定方案写入冻结快照 |
| | `/api/v1/sessions/{session_id}/participants` | `POST` | `Organizer`；递增 `planning_version` |
| | `/api/v1/sessions/{session_id}/participants/batch` | `POST` | `Organizer`；搭子/草案批量原子导入 |
| | `/api/v1/sessions/{session_id}/participants/{participant_id}` | `PATCH`, `DELETE` | `Organizer`；更新/开关缺席/删除成员 |
| | `/api/v1/sessions/{session_id}/parse-chat` | `POST` | `Organizer`；粘贴微信群聊文本提取草案 |
| | `/api/v1/public/sessions/{share_code}` | `GET` | 公开两态视图（态 1 填表+确认卡 / 态 2 定案导航；`COMPLETED` 只读回顾隐藏签到/报桌号；含 12h 懒结束） |
| | `/api/v1/public/sessions/{share_code}/participants` | `POST` | `ShareCode` + **保留 `Idempotency-Key`**；满 8 人凭同键自改放行 |
| | `/api/v1/public/sessions/{share_code}/checkin` | `PUT` | `ShareCode` + **保留 `Idempotency-Key`**；仅 `CONFIRMED` 可写，`COMPLETED` 返 `409` |
| | `/api/v1/sessions/{session_id}/generate` | `POST` | `Organizer`；触发异步公平选圈 Job（`202 Accepted`） |
| | `/api/v1/sessions/{session_id}/jobs/{job_id}` | `GET` | `Organizer`；退避轮询阶段进度与结果 |
| | `/api/v1/sessions/{session_id}/plans` | `GET` | `Organizer`；拉取当前推荐方案列表（无投票字段） |
| | `/api/v1/sessions/{session_id}/plans/{plan_id}/swap` | `POST` | `Organizer`；显式 **`换一家`** 按钮，纯读候选池 0 外部 API |
| | `/api/v1/sessions/{session_id}/after-party` | `POST` | `Organizer`；定案后 500m 临时续摊（0 搜索配额） |
| **v2.2.0 新增（7 路径 / 8 操作）** | `/api/v1/travel/briefing` | `GET` | `DeviceId`；和风预警/实况/2h 5m 降水/折叠指数 + 本地 2026 调休 |
| | `/api/v1/travel/commute` | `POST` | `DeviceId`；6 方式出行比价（1 主推 + 2 备选 + 静态图/导航 URI） |
| | `/api/v1/travel/nearby` | `POST` | `DeviceId` 或 `Organizer`；双锚点周边便民（`DESTINATION` / `CURRENT_LOCATION`） |
| | `/api/v1/ai/parse-chat-image` | `POST` | `DeviceId` 或 `Organizer`；**不绑 `session_id` 防空局**，`multipart/form-data` 纯内存解析 |
| | `/api/v1/ai/chat/stream` | `POST` | `DeviceId`（可选 `Organizer`）；`multipart/form-data` → SSE `text/event-stream`（`AiStreamEvent`） |
| | `/api/v1/ai/threads/{thread_id}` | `GET`, `DELETE` | `DeviceId`；设备隔离的 7 天对话记忆回读与主动清空 |
| | `/api/v1/ai/menu/analyze` | `POST` | `multipart/form-data`；`SESSION` 复用 `Organizer` 凭证 / `SOLO` 独立 `DeviceId`，3 桶菜品 + 忌口卡 |

---

## 4. 完整数据模型设计

### 4.1 云端业务与支撑库 DDL（`data/gatherpoint.db`，共 12 张表）

> **SQLite 运行时强约束**：连接建立时统一执行 `PRAGMA journal_mode=WAL; PRAGMA synchronous=NORMAL; PRAGMA busy_timeout=5000; PRAGMA foreign_keys=ON;`。**写入事务内严禁执行任何外部网络 I/O**；涉及 8 人上限、换店与定案的竞态写入统一使用 `BEGIN IMMEDIATE`。

```sql
-- =====================================================================
-- 一、核心业务实体表（4 张）
-- =====================================================================

CREATE TABLE IF NOT EXISTS party_sessions (
    session_id              TEXT PRIMARY KEY,          -- UUIDv4，例如 "sess_..."
    share_code              TEXT NOT NULL UNIQUE,      -- 10 位去易混 Base32（不含 0/O/1/I），~50 bit 熵
    organizer_token_hash    TEXT NOT NULL UNIQUE,      -- SHA-256(organizer_token) 十六进制（供 /geo/search O(1) 反查）
    title                   TEXT NOT NULL,             -- 聚会标题，如 "周五小聚"
    city                    TEXT NOT NULL,             -- 目标城市（锁城依据），如 "杭州市"
    target_time             TEXT NOT NULL,             -- ISO-8601 带时区，如 "2026-12-25T18:30:00+08:00"
    time_slot               TEXT NOT NULL CHECK (time_slot IN ('LUNCH','AFTERNOON_TEA','DINNER','LATE_NIGHT')),
    mode                    TEXT NOT NULL CHECK (mode IN ('DINING_ONLY','COMBO')),
    status                  TEXT NOT NULL DEFAULT 'COLLECTING'
                            CHECK (status IN ('COLLECTING','GENERATED','CONFIRMED','COMPLETED')),
    planning_version        INTEGER NOT NULL DEFAULT 0,-- 成员期望增删改或配置变更均递增，触发 is_stale
    weather_snapshot_json   TEXT,                      -- JSON: WeatherSnapshot
    selected_plan_id        TEXT,                      -- 已定案的 plan_id
    confirmed_snapshot_json TEXT,                      -- JSON: PublicConfirmedPlan 冻结快照（态 2 只读视图与离线同步）
    completed_at            TEXT,                      -- 手动结束或 12h 懒结束时间戳（可空）
    created_at              TEXT NOT NULL,
    updated_at              TEXT NOT NULL,
    expires_at              TEXT NOT NULL              -- 默认 created_at + 7 天，过期后公开短码返 410
);
CREATE INDEX IF NOT EXISTS idx_sessions_share_code ON party_sessions(share_code);
CREATE INDEX IF NOT EXISTS idx_sessions_expires_at ON party_sessions(expires_at);
CREATE UNIQUE INDEX IF NOT EXISTS idx_sessions_organizer_token_hash ON party_sessions(organizer_token_hash);

CREATE TABLE IF NOT EXISTS participant_expectations (
    id                      TEXT PRIMARY KEY,
    session_id              TEXT NOT NULL REFERENCES party_sessions(session_id) ON DELETE CASCADE,
    nickname                TEXT NOT NULL,             -- 1–24 字
    origin_name             TEXT NOT NULL,
    origin_gcj02_lat        REAL NOT NULL,             -- GCJ-02 纬度
    origin_gcj02_lng        REAL NOT NULL,             -- GCJ-02 经度
    travel_mode             TEXT NOT NULL CHECK (travel_mode IN ('TRANSIT','TAXI','DRIVING','WALKING')),
    budget_max              INTEGER NOT NULL CHECK (budget_max >= 10 AND budget_max <= 5000),
    hard_avoid_tags_json    TEXT NOT NULL DEFAULT '[]',
    prefer_categories_json  TEXT NOT NULL DEFAULT '[]',
    is_active               INTEGER NOT NULL DEFAULT 1,-- 1=本次赴约，0=临时缺席
    source                  TEXT NOT NULL CHECK (source IN ('MANUAL','CHAT_AI','CHAT_IMAGE_AI','WEB_FORM')),
    idempotency_key         TEXT,                      -- H5 同伴幂等键（支持满 8 人后重复编辑自身记录）
    created_at              TEXT NOT NULL,
    updated_at              TEXT NOT NULL,
    UNIQUE (session_id, idempotency_key)
);
CREATE INDEX IF NOT EXISTS idx_participants_session ON participant_expectations(session_id);

CREATE TABLE IF NOT EXISTS cached_poi_profiles (
    poi_id                  TEXT PRIMARY KEY,          -- 高德真实 POI ID（严禁虚构）
    name                    TEXT NOT NULL,
    city                    TEXT NOT NULL,
    typecode                TEXT NOT NULL,
    category_group          TEXT NOT NULL CHECK (category_group IN ('DINING','ENTERTAINMENT','LIGHT_SOCIAL')),
    gcj02_lat               REAL NOT NULL,
    gcj02_lng               REAL NOT NULL,
    business_area           TEXT,
    address                 TEXT NOT NULL,
    tel                     TEXT,
    rating                  REAL,
    avg_cost                INTEGER,                   -- 约 35% 真实为 NULL，绝不写 0 伪造
    photo_urls_json         TEXT NOT NULL DEFAULT '[]',-- 约 45% 为空数组
    opentime_raw            TEXT,                      -- 约 35% 为 NULL
    keytag                  TEXT,
    indoor_cpid             TEXT,                      -- 高德 indoor.cpid 所属商场父 ID（同商场零淋雨实锤）
    floor_display           TEXT,
    raw_updated_at          TEXT NOT NULL,
    raw_expires_at          TEXT NOT NULL,             -- 默认 +7 天（刷新时不洗掉有效 AI 标签）
    is_group_friendly       INTEGER,
    dietary_tags_json       TEXT NOT NULL DEFAULT '[]',
    vibe_tags_json          TEXT NOT NULL DEFAULT '[]',
    indoor_flag             TEXT NOT NULL DEFAULT 'UNKNOWN'
                            CHECK (indoor_flag IN ('INDOOR','OUTDOOR','MALL_COMPLEX','UNKNOWN')),
    tag_source              TEXT CHECK (tag_source IN ('LLM','RULE_FALLBACK')),
    ai_tagged_at            TEXT,
    ai_expires_at           TEXT                       -- 默认 +30 天；RULE_FALLBACK 强制 NULL
);
CREATE INDEX IF NOT EXISTS idx_poi_city_group ON cached_poi_profiles(city, category_group);
CREATE INDEX IF NOT EXISTS idx_poi_raw_expires ON cached_poi_profiles(raw_expires_at);

CREATE TABLE IF NOT EXISTS generation_jobs (
    job_id                        TEXT PRIMARY KEY,
    session_id                    TEXT NOT NULL REFERENCES party_sessions(session_id) ON DELETE CASCADE,
    planning_version_snapshot     INTEGER NOT NULL,
    request_fingerprint           TEXT NOT NULL,
    effective_constraints_json    TEXT NOT NULL,       -- 供零外呼 swap 复验预算与雨天步行上限
    candidate_hubs_json           TEXT,
    status                        TEXT NOT NULL CHECK (status IN ('QUEUED','RUNNING','SUCCEEDED','CONFLICT','FAILED')),
    stage                         TEXT NOT NULL CHECK (stage IN ('INIT','CALC_HUB','FETCH_WEATHER_AND_POI','AI_TAGGING','RANKING','DONE')),
    progress_percent              INTEGER NOT NULL DEFAULT 0 CHECK (progress_percent >= 0 AND progress_percent <= 100),
    degradations_json             TEXT NOT NULL DEFAULT '[]',
    conflict_payload_json         TEXT,
    error_payload_json            TEXT,
    created_at                    TEXT NOT NULL,
    updated_at                    TEXT NOT NULL,
    finished_at                   TEXT
);
CREATE INDEX IF NOT EXISTS idx_jobs_session_status ON generation_jobs(session_id, status, created_at DESC);

CREATE TABLE IF NOT EXISTS recommendation_plans (
    plan_id                 TEXT PRIMARY KEY,
    session_id              TEXT NOT NULL REFERENCES party_sessions(session_id) ON DELETE CASCADE,
    job_id                  TEXT NOT NULL REFERENCES generation_jobs(job_id) ON DELETE CASCADE,
    hub_id                  TEXT NOT NULL,
    hub_name                TEXT NOT NULL,
    hub_gcj02_lat           REAL NOT NULL,
    hub_gcj02_lng           REAL NOT NULL,
    rank_order              INTEGER NOT NULL,          -- 1, 2, 3
    dining_poi_id           TEXT NOT NULL REFERENCES cached_poi_profiles(poi_id),
    after_poi_id            TEXT REFERENCES cached_poi_profiles(poi_id),
    same_mall_complex       INTEGER NOT NULL DEFAULT 0,-- 双非空 indoor_cpid 相等才为 1
    walk_seconds_between    INTEGER,
    member_commutes_json    TEXT NOT NULL,             -- MemberCommute[]
    total_cost_estimate     INTEGER,
    cost_complete_flag      INTEGER NOT NULL,          -- 1=全站均有人均，0=含「人均待定」
    match_score             INTEGER NOT NULL CHECK (match_score >= 0 AND match_score <= 100), -- 已废弃：固定写 0 保持契约兼容
    score_breakdown_json    TEXT NOT NULL,             -- 已废弃：固定写全 0 保持契约兼容
    explain_reasons_json    TEXT NOT NULL,             -- 人话透明拆解理由
    candidate_pool_json     TEXT NOT NULL,             -- Top 10–15 候选池（「换一家」按钮零外呼源）
    created_at              TEXT NOT NULL,
    updated_at              TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_plans_session_job ON recommendation_plans(session_id, job_id, rank_order);

-- =====================================================================
-- 二、轻量协作表（1 张，每局 ≤ 8 行，0 外部配额消耗）
-- =====================================================================

CREATE TABLE IF NOT EXISTS session_checkins (
    session_id              TEXT NOT NULL REFERENCES party_sessions(session_id) ON DELETE CASCADE,
    client_key              TEXT NOT NULL,             -- H5 复用 Idempotency-Key；团长端为 organizer:{session_id}
    nickname                TEXT NOT NULL,
    status                  TEXT NOT NULL CHECK (status IN ('NOT_STARTED','ON_THE_WAY','ARRIVING_SOON','ARRIVED')),
    seat_note               TEXT,                      -- 可选报桌号/暗号（≤ 40 字）
    updated_at              TEXT NOT NULL,
    PRIMARY KEY (session_id, client_key)
);

-- =====================================================================
-- 三、分级缓存与日/月配额硬熔断支撑表（6 张；含上方 generation_jobs 共 7 张支撑表）
-- =====================================================================

CREATE TABLE IF NOT EXISTS hub_grid_cache (
    cache_key               TEXT PRIMARY KEY,          -- "{city}:{geohash5}:{category_group}"（geohash5 ≈ 4.9km）
    poi_ids_json            TEXT NOT NULL,
    updated_at              TEXT NOT NULL,
    expires_at              TEXT NOT NULL              -- 默认 +7 天
);

CREATE TABLE IF NOT EXISTS geo_search_cache (
    cache_key               TEXT PRIMARY KEY,          -- "{city}:{normalized_keyword}"
    results_json            TEXT NOT NULL,             -- GeoCandidate[0..5]
    updated_at              TEXT NOT NULL,
    expires_at              TEXT NOT NULL              -- 默认 +30 天
);

CREATE TABLE IF NOT EXISTS commute_cache (
    cache_key               TEXT PRIMARY KEY,          -- "{origin_geohash6}:{dest_geohash6}:{commute_mode}"（geohash6 ≈ 1.2×0.6km）
    commute_mode            TEXT NOT NULL CHECK (commute_mode IN ('TRANSIT','TAXI','DRIVING','BICYCLING','EBIKE','WALKING')),
    duration_seconds        INTEGER NOT NULL,
    distance_meters         INTEGER NOT NULL,
    estimate_cost_yuan      REAL,                      -- 票价或打车估价（可空）
    summary_json            TEXT,                      -- 换乘/首末班/路况摘要（可空）
    updated_at              TEXT NOT NULL,
    expires_at              TEXT NOT NULL              -- 默认 +7 天；TAXI/实时路况建议 +15–30 分钟
);

CREATE TABLE IF NOT EXISTS weather_cache (
    cache_key               TEXT PRIMARY KEY,          -- "{endpoint}:{city}:{geohash4}:{window_key}"
    endpoint_kind           TEXT NOT NULL CHECK (endpoint_kind IN ('NOW','MINUTELY_5M','ALERT','HOURLY_24H','HOURLY_72H','DAILY_7D','INDICES_1D')),
    snapshot_json           TEXT NOT NULL,             -- 和风原字段规范化快照
    updated_at              TEXT NOT NULL,
    expires_at              TEXT NOT NULL              -- 分级 TTL: NOW/MINUTELY_5M 15m, ALERT 15–30m, 24h/72h/7d 2h, INDICES_1D 6h
);
CREATE INDEX IF NOT EXISTS idx_weather_expires ON weather_cache(expires_at);

CREATE TABLE IF NOT EXISTS nearby_cache (
    cache_key               TEXT PRIMARY KEY,          -- "{city}:{geohash6}:{category}"（geohash6 ≈ 1.2×0.6km）
    category                TEXT NOT NULL CHECK (category IN ('PARKING','PHARMACY_24H','EV_CHARGER','RESTROOM')),
    items_json              TEXT NOT NULL,             -- NearbyFacility[]（含 Gcj02Point 与诚实营业时间）
    updated_at              TEXT NOT NULL,
    expires_at              TEXT NOT NULL              -- 默认 +7 天
);

CREATE TABLE IF NOT EXISTS api_quota_usage (
    provider                TEXT NOT NULL,             -- 'amap' | 'qweather' | 'llm'
    quota_bucket            TEXT NOT NULL,             -- 'search' | 'lbs' | 'weather' | 'chat' | 'vision'
    period_type             TEXT NOT NULL CHECK (period_type IN ('DAY','MONTH')),
    period_key              TEXT NOT NULL,             -- DAY: 'YYYY-MM-DD' / MONTH: 'YYYY-MM'
    call_count              INTEGER NOT NULL DEFAULT 0,
    hard_limit              INTEGER NOT NULL,          -- amap:search 4500/月 & 200/日；amap:lbs 120000/月 & 5000/日；qweather:weather 45000/月 & 1800/日；llm 可配日软上限
    updated_at              TEXT NOT NULL,
    PRIMARY KEY (provider, quota_bucket, period_type, period_key)
);
```

### 4.2 Android 本地 Room 数据库（`GatherPointDatabase`，共 6 张表）

> **解耦原则**：Room Entity 严禁直接复用 Retrofit 网络 DTO；6 张表锁定初始 `version = 1`。

| Room Entity（表名） | 主键与核心列 | 用途说明 |
| :--- | :--- | :--- |
| `SquadProfileEntity` (`squad_profiles`) | `squadId` (PK), `squadName`, `membersJson`, `createdAt`, `updatedAt` | 常聚搭子档案（本地私有不上云），支持缺席开关与一键开局 |
| `MerchantPreferenceEntity` (`merchant_preferences`) | `poiId` (PK), `poiName`, `categoryGroup`, `verdict` (`WHITELIST`/`BLACKLIST`), `note`, `updatedAt` | 团长私人红黑榜（本地私有不上云），调 `generate`/`after-party` 时临时透传 |
| `PartyFootprintEntity` (`party_footprints`) | `footprintId` (PK), `sessionId` (UNIQUE), `title`, `city`, `visitedAt`, `hubName`, `diningPoiId`, `diningPoiName`, `diningGcj02Lat`, `diningGcj02Lng`, `afterPoiId`, `afterPoiName`, `planSummaryJson`, `participantsJson`, `attendedMembersJson`, `budgetPerPerson`, `actualCostPerPerson`, `photoUrisJson`, `ratingLevel`, `summaryNote`, `createdAt` | 聚会结束后自动生成；记录方案、时间、地点、参与成员、实际到场、人均预算、本地合照 URI（**永不上传云端**）与个人评价；**明确不做年度统计与复杂偏好画像** |
| `LocalSessionEntity` (`local_sessions`) | `sessionId` (PK), `shareCode`, `joinUrl`, `organizerToken`, `title`, `city`, `targetTime`, `timeSlot`, `mode`, `status`, `lastOpenedAt`, `createdAt`, `updatedAt` | 支持同时存在多个活跃聚会，配合 `AppContainer.activeSessionId` 手动切换并默认最近操作局 |
| `ConfirmedPlanSnapshotEntity` (`confirmed_plan_snapshots`) | `sessionId` (PK), `planId`, `title`, `city`, `targetTime`, `hubName`, `hubGcj02Lat`, `hubGcj02Lng`, `weatherSummary`, `weatherIsRainy`, `diningPoiJson`, `afterPoiJson`, `sameMallComplex`, `walkSecondsBetween`, `totalCostEstimate`, `costCompleteFlag`, `matchScore`, `memberCommutesJson`, `explainReasonsJson`, `savedAt` | 扁平离线快照，支撑飞行模式离线查看及端侧 `targetTime + 12h` 自动转入足迹 |
| `TravelBriefingCacheEntity` (`travel_briefing_cache`) | `cacheKey` (PK, `city:geohash5`), `payloadJson`, `cachedAt`, `isStale` | Tab 1 出行简报/预警/指数轻量本地真缓存，支撑答辩断网/限流时带更新时间标注的真实回显（禁 Mock） |

### 4.3 三端封闭业务词典与官方外部接口映射

与 [api-contract.yaml](file:///d:/code/Workspace/AndroidProjectEND/workspace/docs/api-contract.yaml) 100% 锁死为封闭枚举，严禁三端自由命名：

1. **v2.2.0 核心枚举矩阵**：
   - `TravelMode`（聚会成员出行方式）：`[TRANSIT, TAXI, DRIVING, WALKING]`（UI 3 选 1 分段器展示 `地铁公交 | 打车 | 自驾`，默认 `TRANSIT`）。
   - `CommuteMode`（Tab 1 比价方式）：`[TRANSIT, TAXI, DRIVING, BICYCLING, EBIKE, WALKING]`。
   - `ParticipantSource`：`[MANUAL, CHAT_AI, CHAT_IMAGE_AI, WEB_FORM]`。
   - `NearbyAnchorType`：`[DESTINATION, CURRENT_LOCATION]`。
   - `NearbyCategory`：`[PARKING, PHARMACY_24H, EV_CHARGER, RESTROOM]`。
   - `MenuAnalyzeMode`：`[SESSION, SOLO]`；`MenuBucket`：`[AVOID, ADJUST, SAFE]`。
2. **硬忌口（`HardAvoidTag`，6 项）与商家兼容标签（`DietaryCompatTag`，1:1）**：
   - `NO_SPICY` ↔ `COMPAT_NO_SPICY` · `NO_SEAFOOD` ↔ `COMPAT_NO_SEAFOOD` · `HALAL` ↔ `COMPAT_HALAL` · `NO_BEEF_LAMB` ↔ `COMPAT_NO_BEEF_LAMB` · `VEGETARIAN` ↔ `COMPAT_VEGETARIAN` · `NO_ALCOHOL` ↔ `COMPAT_NO_ALCOHOL`。
3. **三联业态偏好（`PreferCategory`，16 项）与高德 `typecode` 映射**：
   - `DINING`（召回 `050100|050200`，源头排除 `050300` 快餐）：`HOTPOT`/`BBQ`/`SICHUAN_HUNAN`/`CANTON_ZHEJIANG`/`REGIONAL_CN`/`BUFFET`/`JAPANESE_KOREAN`/`WESTERN`。
   - `ENTERTAINMENT`（`080302|080306|080113|080305|080308|080601`）：`KTV`/`BOARD_GAME`/`BILLIARDS`/`ARCADE_CAFE`/`CINEMA`。
   - `LIGHT_SOCIAL`（晴天含 `110101` 公园，雨雪天剔除）：`COFFEE_TEA_DESSERT`/`LOUNGE_BAR`/`MUSEUM_PARK`。
   - 商圈综合体粗筛：`060101|060102`。
4. **和风天气全端点共享配额 Bucket 与本地调休**：
   - 专属 API Host + `X-QW-Api-Key` + `gzip`，`location=lon,lat`（GCJ-02 同源）；**`/v7/weather/now`、`/weatheralert/v1`、`/v7/minutely/5m`、`/v7/weather/24h`、`/v7/weather/72h`、`/v7/weather/7d`、`/v7/indices/1d` 全部计入同一个 `qweather:weather` 熔断桶（45,000/月、1,800/日）**。
   - `is_rainy_or_extreme = true`：`icon` 落入 `300–399`、`400–499`、`507–515`，或气温 `≥36℃` / `≤0℃` / `windScale ≥ 6`。
   - 2026 法定节假日与调休由本地 `chinesecalendar` 离线计算，0 外部配额消耗；异常时返回 `HOLIDAY_DATA_UNAVAILABLE`。

### 4.4 独立 AI 记忆库设计（`data/langgraph_checkpoints.db`）

为隔离单写者锁竞争，LangGraph 记忆与业务数据库**物理分文件存储**。连接初始化强制执行：

```sql
PRAGMA journal_mode = WAL;
PRAGMA synchronous = NORMAL;
PRAGMA busy_timeout = 5000;
PRAGMA cache_size = -4000;          -- 约 4MB 缓存上限，适配 2C2G
PRAGMA auto_vacuum = INCREMENTAL;   -- 支持增量回收过期记忆空间
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS assistant_threads (
    thread_id       TEXT PRIMARY KEY,          -- UUIDv4
    device_id       TEXT NOT NULL,             -- X-Device-Id（强制归属校验，防跨设备窃读）
    session_id      TEXT,                      -- 可选关联的聚会 ID（仅作上下文提示，非外键）
    title           TEXT NOT NULL DEFAULT '新对话',
    message_count   INTEGER NOT NULL DEFAULT 0,
    created_at      TEXT NOT NULL,
    updated_at      TEXT NOT NULL,
    expires_at      TEXT NOT NULL              -- 默认 updated_at + 7 天
);
CREATE INDEX IF NOT EXISTS idx_threads_device_expires ON assistant_threads(device_id, expires_at DESC);
```

- **记忆瘦身与隐私铁律**：严禁把上传图片的原始字节、Base64 字符串或高德整包原始 JSON 写入 Checkpoint State；仅持久化文本消息、已过滤的精简 `poi_id`/卡片摘要与草案 JSON。
- **7 天 TTL 清理与主动清空**：FastAPI `lifespan` 启动时与 `GET /ai/threads/{thread_id}` 读时按 `expires_at < now` 顺手清理过期记录并周期性执行 `PRAGMA incremental_vacuum`（零后台调度器）；用户点清空调用 `DELETE /api/v1/ai/threads/{thread_id}` 同步删除 `assistant_threads` 与对应 LangGraph checkpoint/writes 行。

---

## 5. 核心状态机、端到端时序与快慢双轨引擎

### 5.1 `PartySession` vs `GenerationJob` 双状态机（含 12h 读时懒结束）

`PartySession.status` 严守 4 态（绝不塞入 `GENERATING`），同时彻底移除旧版二轮网页投票状态：

```mermaid
stateDiagram-v2
    [*] --> COLLECTING : POST /sessions 创建聚会局
    COLLECTING --> GENERATED : GenerationJob SUCCEEDED（首次出方案）
    GENERATED --> GENERATED : 补录重算 / 「换一家」零外呼换店
    GENERATED --> CONFIRMED : POST /sessions/{id}/confirm 团长锁定定案
    CONFIRMED --> COMPLETED : 手动 PATCH 或读时 now > target_time + 12h
    COLLECTING --> EXPIRED : 超过 expires_at（7天），公开短码返 410
```

**状态 × 动作合法矩阵**：

| 动作 / 端点 | `COLLECTING` | `GENERATED` | `CONFIRMED` | `COMPLETED` |
| :--- | :---: | :---: | :---: | :---: |
| 同伴 H5 态 1 提交/改表 (`POST /public/.../participants`) | ✅（先验 `Idempotency-Key` 再限 `<8`） | ✅（同左，递增 `planning_version`） | ❌ `409 SESSION_LOCKED` | ❌ `409 SESSION_LOCKED` |
| 同伴 H5 公开视图 (`GET /public/sessions/{code}`) | ✅ 态 1：填表 + 提交确认卡 | ✅ 态 1：填表/补填 + 提示团长算案中（`has_draft_plans=true`） | ✅ 态 2：定案导航 + 4 态签到/报桌号 | ✅ 态 2 只读回顾（保留地址与导航，**隐藏签到与报桌号**） |
| 赴约 4 态轻签到 (`PUT /public/.../checkin`) | ❌ `409` | ❌ `409` | ✅ 允许（先验 `Idempotency-Key` 再限 `<8`） | ❌ `409 SESSION_LOCKED` |
| 聚中临时加场 (`POST /sessions/{id}/after-party`) | ❌ `409` | ❌ `409` | ✅ 纯读 500m 缓存池（0 搜索配额） | ❌ `409` |
| 团长修改聚会配置 (`PATCH /sessions/{id}`) | ✅（改算图字段递增版本） | ✅（同左） | ✅ 仅允许切 `status=COMPLETED` | ✅ 幂等 |
| 团长增删改成员 / 批量导入 / `parse-chat` | ✅（递增 `planning_version`） | ✅（同左） | ❌ `409 SESSION_LOCKED` | ❌ `409 SESSION_LOCKED` |
| 团长触发生成 (`POST /generate`) | ✅（活跃成员 ≥ 3） | ✅（重算/松绑） | ❌ `409 SESSION_LOCKED` | ❌ `409 SESSION_LOCKED` |
| 团长 **`换一家`** (`POST /plans/{pid}/swap`) | ❌ `404/409` | ✅（`BEGIN IMMEDIATE`，0 外呼） | ❌ `409 SESSION_LOCKED` | ❌ `409 SESSION_LOCKED` |
| 团长定案 (`POST /confirm`) | ❌ `409` | ✅（仅锁最新成功 Job 方案） | ✅ 同 `plan_id` 幂等 / 异则 `409` | ❌ `409 SESSION_LOCKED` |

> **零调度器生命周期收口（读时懒结束）**：
> - `GET /api/v1/sessions/{session_id}` 与 `GET /api/v1/public/sessions/{share_code}` 读取到 `status == 'CONFIRMED'` 且 `now > target_time + 12h` 时，在返回前以毫秒级短事务原子更新 `status='COMPLETED', completed_at=now, updated_at=now`；无需 Cron/Celery 调度器。
> - **Android 端侧协同**：每次进入 Tab 2 或 Tab 4 时检查本机活跃/已定案会话（离线时直接基于 `confirmed_plan_snapshots.targetTime + 12h` 判定）；一旦发现会话切换为 `COMPLETED`，自动在本地 Room 生成默认 `PartyFootprintEntity`（按 `sessionId` 唯一键防重），补齐方案、时间、地点、成员、预算快照供用户补拍合照与评分。
> - **务实保留的既有护栏**：保留 H5 `Idempotency-Key`（确保态 1 改表与态 2 4 态签到在满 8 人与弱网重试时不产生脏数据）和 FastAPI `lifespan` 启动僵尸 Job 清理；**明确不叠加**额外的分布式幂等表或 SSE `Last-Event-ID` 断点续传。

### 5.2 异步方案生成与「换一家」核心时序（快轨）

```mermaid
sequenceDiagram
    autonumber
    actor Org as 组织者 Android
    participant API as FastAPI 服务端
    participant DB as gatherpoint.db (WAL)
    participant Ext as 高德 / 和风 / DeepSeek
    actor Comp as 同伴两态 H5

    Org->>API: POST /api/v1/sessions/{id}/generate (X-Organizer-Token)
    API->>DB: 查运行中 Job 或同指纹缓存
    alt 已有 RUNNING Job（防连点）
        API-->>Org: 202 Accepted（复用原 job_id）
    else 新建任务
        API->>DB: INSERT generation_jobs (QUEUED, effective_constraints_json)
        API-->>Org: 202 Accepted {job_id, poll_after_ms: 1000}
        Note over API: asyncio.create_task + Semaphore(2) + 硬超时 45s
        API->>Ext: Stage 1 [CALC_HUB]: 商圈粗筛 + /v3/distance & 公交精算
        API->>Ext: Stage 2 [FETCH_WEATHER_AND_POI]: 和风分级缓存 + 高德 POI 2.0 (≤2 QPS)
        API->>Ext: Stage 3 [AI_TAGGING]: 仅对未缓存 poi_id 调 deepseek-flash 打标
        Note over API: Stage 4 [RANKING]: 5 条硬底线 + 缺价 -15 分兜底 + Top 10–15 候选池
        API->>DB: 短事务写 plans + Job=SUCCEEDED + Session=GENERATED
    end

    loop Android 退避轮询 (1s → 2s，封顶 45s)
        Org->>API: GET /api/v1/sessions/{id}/jobs/{job_id}
        API-->>Org: 进度与完成态 plans + is_stale + degradations[]
    end

    Org->>API: POST /api/v1/sessions/{id}/plans/{plan_id}/swap (「换一家」按钮)
    API->>DB: BEGIN IMMEDIATE 纯读 candidate_pool_json（0 外部 API）
    API-->>Org: 新组合方案（重算人均、same_mall_complex 与步行秒数）

    Org->>API: POST /api/v1/sessions/{id}/confirm (plan_id)
    API->>DB: 冻结 confirmed_snapshot_json + Session=CONFIRMED
    API-->>Org: 200 OK（Android 同步写入 Room confirmed_plan_snapshots）

    Comp->>API: GET /api/v1/public/sessions/{share_code}
    API-->>Comp: 态 2 脱敏定案导航（CONFIRMED 开放签到；超 12h 懒切 COMPLETED 仅只读回顾）
```

### 5.3 核心算法与数据残缺兜底规则

1. **公平会合商圈两阶段漏斗**：中心点粗筛 `hub_grid_cache`（`/v5/place/around`，`060101|060102`）取 Top 3 商圈 → `/v3/distance`（`type=1` 驾车 / `type=3` 步行；**`type=2` 公交已下线**）打包测距，`TRANSIT` 单独走 `/v3/direction/transit/integrated`（异常降级驾车×1.4 并附 `AMAP_TRANSIT_FALLBACK_DRIVE`）；木桶代价函数 $\text{Cost}(H) = 0.5 \cdot \max_i t_i + 0.3 \cdot \bar{t} + 0.2 \cdot \sigma(t)$。
2. **5 条硬底线与 35% 缺价/45% 缺图诚实处理**：① 黑名单 100% 剔除；② 剔除 `is_group_friendly == false`（源头排除 `050300` 快餐）；③ 任一成员硬忌口不兼容剔除；④ 雨雪/极端天气剔除 `OUTDOOR` 且 `COMBO` 步行 `≤500m`（晴天 `≤800m`），两店非空 `indoor_cpid` 相等才标 `same_mall_complex=true`；⑤ 仅对明确有 `avg_cost` 且超 $B_{\min}$ 剔除，`avg_cost IS NULL` 显式归入 **Tier 1（缺价后置）** 并标 `cost_complete_flag=false` 与 `COST_UNKNOWN_INCLUDED`（UI 展示 **`人均待定`**）；缺营业时间展示 **`营业时间建议致电确认`**；缺图（~45%）回退暖色 `#FFF1E8` 品类矢量块。
3. **无权重事实词典序与三视角去重选案（取代跨量纲 100 分加权）**：正餐/续摊池及候选组合均按零权重全序元组排序（有价 Tier 0 优先 → 同栋/红榜/偏好命中/原始星级/人均 → `poi_id` 兜底）；在已锁定的 Top 3 公平商圈安全域内按「最均衡 / 预算最稳妥 / 偏好与口碑精选」三个互补视角去重推选至多 3 套方案，旧 `match_score` 与 `score_breakdown` 字段固定填 `0` 仅作跨端契约兼容、前端零消费。
4. **「换一家」零外呼换店**：仅从 `candidate_pool_json` 纯读替换，在 `BEGIN IMMEDIATE` 中复验预算与雨天步行约束，`DINING_ONLY` 换 `AFTER` 返 `422`；步行秒数确定性计算 `round(haversine_meters * 1.35 / (70.0 / 60.0))`。

### 5.4 LangGraph 快慢双轨与 Human-in-the-Loop（慢轨）

Tab 3 **`POST /api/v1/ai/chat/stream`**（`multipart/form-data`，支持文本 + 可选本地生活图片 `≤4 MB`）返回 SSE `text/event-stream`（响应头 `Cache-Control: no-cache; X-Accel-Buffering: no`）：

- **严格只读工具集（4 个）**：`lookup_weather_briefing`（和风缓存优先）、`lookup_commute_options`（高德路网/比价）、`search_real_pois`（仅限高德真实 `poi_id`，严禁虚构）、`build_session_draft`（输出结构化 `AiSessionDraftCard` JSON）。**AI 严禁直写 `party_sessions` 或 `participant_expectations`**。
- **Human-in-the-Loop 写操作流程**：用户在对话流看到草案卡后，点击确认按钮由 Android 客户端直接调用业务 REST API（`POST /api/v1/sessions` / `POST /participants/batch` / `PATCH /sessions/{id}`）落库，天然规避双 SQLite 跨库事务与 AI 误写。
- **未建局截图防空局**：群聊截图识别抽为**不绑定 `session_id`** 的独立端点 `POST /api/v1/ai/parse-chat-image`；用户核对识别草案并点确认后才真正创建聚会，彻底避免放弃操作留下垃圾空局。
- **并发、超时与无续传边界**：慢轨全局 `asyncio.Semaphore(3)`、单轮对话硬超时 `45s`；SSE 事件联合体 `AiStreamEvent` 含 `meta` / `step_start` / `step_done` / `text_delta` / `poi_cards` / `session_draft` / `degradation` / `done` / `error`；前端在流式核查完毕后折叠为单行胶囊 `已完成 N 项实时核查 ▾`。**不实现 SSE `Last-Event-ID` 断流续传**——断流时提示友好重试按钮，或通过 `GET /api/v1/ai/threads/{thread_id}` 回读已完成的 7 天历史消息。

---

## 6. 安全、阅后即焚多模态管线、配额熔断与缓存回显

### 6.1–6.4 综合安全、配额熔断与可观测性

| 维度 | 具体工程实现 | 验收防线 |
| :--- | :--- | :--- |
| **多级凭证最小权限** | 10 位 Base32 `share_code`（~50 bit 熵，7 天返 `410`）；32 字节 `organizer_token`（库仅存 SHA-256，常量时间比对）；`X-Device-Id`（UUIDv4，存 DataStore）覆盖 Tab 1、Tab 3 与未建局 `/geo/search`；`POST /ai/menu/analyze` 在 `SESSION` 模式复用 `Organizer` 凭证、`SOLO` 模式仅需 `X-Device-Id` | 公开页严禁泄露他人坐标、预算、忌口明细、群聊原文、红黑榜与 Token |
| **H5 幂等键保留** | 明确保留 `Idempotency-Key` 于 `POST /public/.../participants` 与 `PUT /public/.../checkin`（`BEGIN IMMEDIATE` 先查同键放行自改，再限 `<8`）；不另建分布式幂等表 | 满 8 人后原同伴修改出发地/报桌号成功且无重复脏行 |
| **高德与和风日/月双熔断** | 高德全局令牌桶 `≤ 2.0 QPS` + `singleflight` 锁；`api_quota_usage` 强制**月度硬上限 + 每日安全阀**：`amap:search` **4,500/月 & 200/日**；`amap:lbs` **120,000/月 & 5,000/日**（`type=2` 已下线）；`qweather:weather` 全端点共享桶 **45,000/月 & 1,800/日**；`llm:chat` / `llm:vision` 支持环境变量配置日软上限 | 达阈值即停调外部 API：和风自动跳过天气过滤返 `WEATHER_QUOTA_CIRCUIT_OPEN`，高德返 `503` 或回放旧缓存并标 `STALE_CACHE_FALLBACK` |
| **DeepSeek 视觉与防幻觉** | 默认 `LLM_MODEL=deepseek-flash`（原生视觉已确认）；JSON Mode 防 `U+0020` 纯空格暗坑（验 `content.strip()` 非空，最多重试 1 次）；单次超时 `12s`（视觉分析 `20s`）；逐条核验返回 `poi_id` 必在召回输入集内；失败降级规则打标（`tag_source=RULE_FALLBACK`，不覆写有效 LLM 标签）或返回 `LLM_VISION_UNAVAILABLE` | 拔掉 `LLM_API_KEY` 仍返回 200 降级结果；严禁虚构不存在的商家 |
| **僵尸 Job 与错误观测** | `lifespan` 启动扫残留 `QUEUED/RUNNING` Job 为 `FAILED(INTERNAL_ERROR)`（约 10 行代码）；快轨 `Semaphore(2)`/`45s`、慢轨 `Semaphore(3)`/`45s`、视觉 `Semaphore(2)`；统一 `ErrorResponse` + `X-Request-Id` 结构化日志（严禁打印 Key、`organizer_token`、图片字节与 Base64） | 前端仅依据封闭枚举 `error.code` 与 `degradations[]` 分支处理 |

### 6.5 多模态阅后即焚三层纯内存管线（零磁盘落盘）

适用于 `POST /api/v1/ai/parse-chat-image`、`POST /api/v1/ai/chat/stream`（带图）与 `POST /api/v1/ai/menu/analyze`：

1. **第一层｜Android 端侧预处理**：通过系统 `PickVisualMedia` 选图后直接在内存解码缩放至长边 **`≤ 1280px`**、压缩为 JPEG 质量 **75–80%**，重新编码**自动剥离 GPS/设备 EXIF 元数据**，校验体积 `≤ 4 MB` 后直接由 OkHttp 以 `multipart/form-data` 内存字节流发出，不写临时文件。
2. **第二层｜Nginx 内存缓冲防溢盘**：反向代理配置 `client_max_body_size 5m; client_body_buffer_size 5m;`，保证 4 MB 图片请求连同 multipart 边界完整停留在 Nginx 内存中，**杜绝触发 `client_body_temp_path` 写磁盘**。
3. **第三层｜FastAPI 绕过 `SpooledTemporaryFile`**：Starlette 默认 `UploadFile` 超过 1 MB 会溢写至 `/tmp` 临时文件。本项目所有图片端点**直接消费 `request.stream()`**（配合轻量 multipart 边界流式解析），写入预限长内存 **`bytearray`（`> 4 MB` 立即中断返回 `413 IMAGE_TOO_LARGE`）**：
   - 文件头魔数严格校验 **JPEG (`FF D8 FF`) / PNG (`89 50 4E 47`) / WebP (`RIFF...WEBP`)**，非法格式返 `415 UNSUPPORTED_MEDIA_TYPE`；
   - 受独立 `asyncio.Semaphore(2)` 并发保护（保护 2C2G 内存峰值）；
   - 请求结束或异常时在 **`finally`** 块显式清零并释放 `bytearray`；全链路日志严禁输出任何图片字节、Base64 片段或敏感 OCR 原文。

### 6.6 Tab 1 `出行` 防刷与配额保护

- `briefing` 与 `commute` 强制校验 `X-Device-Id`（UUIDv4）；`nearby` 支持 `X-Device-Id` 或 `X-Organizer-Token`，缺失返 `401 DEVICE_ID_REQUIRED`；
- Nginx 对 `/api/v1/travel/*` 与未建局 `/api/v1/geo/search` 执行 IP 速率限制（如 `15–30 req/min/IP`）；
- 同城市 `geohash5/6` 并发请求合并经进程内 **`singleflight` 异步锁**，杜绝多人/连点穿透外部配额；
- 全量接入 `weather_cache` 分级 TTL、`commute_cache` 与 `nearby_cache`（7 天 TTL），并受 `api_quota_usage` 日/月双层熔断保护。

### 6.7 答辩级真缓存回显、坐标显式化与 Slice 1 联调清单

- **端云双层真缓存回显（禁 Mock 模式）**：
  - 服务端：命中未过期缓存返 `CacheMeta { cache_hit: true, is_stale: false, cached_at, ttl_seconds_remaining }`；上游限流/超额/超时时允许回放已落库真实旧缓存并置 **`is_stale: true`** + `STALE_CACHE_FALLBACK`；
  - Android 端：`confirmed_plan_snapshots` 与 `travel_briefing_cache`（含 `cachedAt`）在断网或上游故障时直接呈现真实历史快照，顶栏明确展示「缓存数据 · 更新于 HH:mm」，绝不造假。
- **坐标与硬件红线**：新端点统一使用显式 `Gcj02Point { gcj02_lat, gcj02_lng }`，高德唤起 URI 必须传 **`dev=0`**；Android `abiFilters` **严禁含 `x86_64`**；实例化 `MapView` 前必先调 `MapsInitializer.updatePrivacyShow/Agree`；Tab 3 语音按钮直调系统原生 `SpeechRecognizer`（免费、零第三方 ASR）。
- **Slice 1 `probe_apis.py` 必验清单**：
  1. 高德 `/v5/place/text`（`region` + `city_limit=true`）对比 `/v3/place/text` 可用性与字段覆盖率（`rating`/`cost`/`photos`/`opentime_today`/`indoor.cpid`）；
  2. 高德 `/v3/distance`（`type=1/3`）、`/v3/direction/transit/integrated`、骑行路径与静态地图 URL 实测；
  3. 和风 `/weatheralert/v1`、`/v7/minutely/5m`、`/v7/indices/1d`、`/v7/weather/now|24h|72h|7d` 真实连通与套餐权限；
  4. `deepseek-flash` **原生视觉输入**（群聊截图/菜单图）真实响应延迟与 JSON 稳定性。

---

## 7. 客户端工程设计与双端交互细节

### 7.1 Android 端分层、手动 `AppContainer` 与多聚会 `activeSessionId`

```text
Compose Screen (纯声明式 UI，只消费 UiState + 回调，Tokens 源自 .stitch/DESIGN.md)
       │  StateFlow<UiState>
       ▼
ViewModel (单页协程、异步轮询退避 1s→2s、SSE 流式消费、显式「换一家」、12h 离线归档检查)
       │
       ▼
Repository (统一仲裁者：将可空 DTO 与 Room 6 表洗成 Domain Model，附真缓存元数据)
   ├── RemoteDataSource (Retrofit + OkHttp SSE/@Multipart + Token/DeviceId Interceptor)
   └── LocalDataSource  (Room 6 DAOs + PreferencesDataStore)
```

- **手动 `AppContainer` 与多局显式切换**：`GatherPointApp` 持有唯一 `AppContainer`，维护 `activeSessionId: StateFlow<String?>`（持久化至 DataStore，默认取 `local_sessions` 中 `lastOpenedAt` 最新局，支持 Tab 2 顶栏手动切换）；Tab 2 首页、Tab 3 `拍菜单`（`SESSION` 模式）与 Tab 3 `生活对话` 携带的聚会上下文**统一读取 `activeSessionId`**，彻底杜绝跨局串味。
- **自动足迹归档**：进入 Tab 2 或 Tab 4 时触发轻量检查——若某局在服务端已切 `COMPLETED`（含 12h 懒结束），或离线时本地 `confirmed_plan_snapshots.targetTime + 12h < now`，立即按 `sessionId` 幂等写入一条默认 `PartyFootprintEntity`（记录方案、时间、地点、成员、预算快照）。
- **高德 3D 地图与离屏海报**：唯一 `AmapContainer` 绑定生命周期与嵌套滑动拦截；Canvas 离屏长图海报强制 Coil `.allowHardware(false)` + 3 秒超时 + 缺图暖色矢量兜底；跨 App 导航必传 `dev=0`，未安装高德自动回退浏览器自适应 URI。

### 7.2 Android 4 Tab 信息架构与免投票两态 H5

**Android 4 Tab 完整骨架（严格对齐 [ui-spec.md](file:///d:/code/Workspace/AndroidProjectEND/workspace/docs/ui-spec.md) 与 [DESIGN.md](file:///d:/code/Workspace/AndroidProjectEND/workspace/.stitch/DESIGN.md)）**：
- **Tab 1｜`出行`（`feature/travel`）**：城市切换 + 本地 `chinesecalendar` 2026 调休胶囊；约 `136dp` 紧凑出门决策卡（预警/实况/2h 5m 降水/折叠指数）；起终点 6 方式比价（1 主推 + 2 备选 + `约人去这 →` 衔接 Tab 2）；双锚点周边便民（`目的地周边 | 我当前附近` + 最近门店导航）。
- **Tab 2｜`聚点`（`feature/party`）**：① 征集大厅（多局切换、模式 2 选 1、群聊文字/截图导入、链接/ZXing 二维码、实时填写名单）；② 高德 3D 地图 + 三段式 `BottomSheet`（`28%/58%/88%`，顶栏 **`复制方案发群`**，单选中方案 `polyline` 轨迹，`≤230dp` 精简卡配 **`换一家`** / `定案发海报`，**禁止边缘左滑手势**，5 维详情抽屉）；③ 定案护航页（`16:9` 静态图、`一键高德导航`、4 态签到+报桌号、`聚会海报 | 加入日历 | 推送群聊`、`到店拍菜单 ›` / `临时加场续摊 ›`、状态栏 2 动作赴约通知 `已在路上`/`一键导航`）。
- **Tab 3｜`AI 助手`（`feature/assistant`）**：`生活对话`（7 天记忆回读与清空、多模态本地生活图问答、未建局传群聊截图出草案卡、流式核查折叠、3 行摘要+真店卡、左下发图 2 选 1 不乱跳页、空文本原生语音/有文本发送互斥）| `拍菜单`（`SESSION` 绑 `activeSessionId` / `SOLO` 独立、`忌口避雷 | 需嘱微调 | 放心推荐` 3 桶、外语直译、缺价「待核实」、纯黑 `#111111` 全屏服务员忌口卡 `screenBrightness=0.9f`）。
- **Tab 4｜`足迹`（`feature/footprint`）**：`城市足迹`（记录方案/时间/地点/成员/实际到场/预算/本地合照/评价，高德点亮图与手账卡，冷启动空态与离线徽章，**不做年度统计与复杂偏好画像**）| `常聚搭子`（成员缺席开关与 1 秒开局）。

**免投票两态 H5（`web/`，零构建 `index.html + styles.css + js/api.js + js/form.js + js/result.js`）**：
- 微信内识别 `MicroMessenger` UA 顶置暖琥珀引导条（内置 `复制链接`）；
- **态 1（`COLLECTING` / `GENERATED`）**：昵称 → 6 热门地铁站快选 + 锁城点击搜索（禁实时 GPS）→ 3 选 1 出行分段器（`地铁公交 | 打车 | 自驾`）→ 预算/硬忌口/品类 → 提交后立即切至「已提交给团长」确认卡（明示可关网页回群等海报 + `修改刚才的填写`）；
- **态 2（`CONFIRMED` / `COMPLETED`）**：`CONFIRMED` 展示 `16:9` 静态图、双店卡、本人路程与顺路提示、`一键高德导航` 与 4 态签到/报桌号；**`COMPLETED`（含 12h 懒结束）渲染只读回顾（保留商家地址与导航，隐藏签到与报桌号输入）**。

> **全人话零黑话门禁**：界面文案禁止出现 `GCJ-02`、`Canvas`、`Room`、`Photo Picker`、`Idempotency-Key`、`ACTION_SEND`、`LangGraph`、`SQLite` 等工程术语。

---

## 8. 1–2 人 + AI 精益工程目录与 3 道硬门禁

### 8.1 Monorepo 目录布局

```text
workspace/
├── .stitch/DESIGN.md                    # Warm Hearth 视觉 Token 单一真源
├── docs/                                # 活文档与机器契约 (prd.md / architecture.md / api-contract.yaml / ui-spec.md)
├── server/                              # FastAPI 单进程快慢双轨 + 双 SQLite + 3 账号铁三角
│   ├── app/{main.py,config.py,db/,schemas/,routers/,gateways/,services/,agent/}
│   │   ├── routers/{health,geo,sessions,participants,planning,public,travel,assistant}.py
│   │   ├── gateways/{amap,qweather,deepseek,holiday}.py
│   │   └── agent/{graph.py,tools.py,checkpoint.py,ephemeral_media.py}
│   ├── data/{gatherpoint.db,langgraph_checkpoints.db}   # 运行期生成，不入库
│   ├── scripts/probe_apis.py            # 实网连通性与字段覆盖率体检
│   └── tests/                           # 契约零漂移 + 算法 + 懒结束 + 阅后即焚不落盘单测
├── web/                                 # 同伴免装两态 H5（零构建：index.html, styles.css, js/api|form|result.js）
├── deploy/                              # 2C2G 部署模板（Nginx 5m 缓冲 + IP SSL + systemd）
└── android/                             # Android 客户端（com.gatherpoint.mvp）
    └── app/src/main/java/com/gatherpoint/mvp/
        ├── GatherPointApp.kt            # 高德隐私前置 + AppContainer 持有者
        ├── di/AppContainer.kt           # 手动 DI + activeSessionId 全局状态
        ├── core/{network,database,model,ui}/
        ├── navigation/AppNavHost.kt     # 4 Tab 底部导航 + 二级路由
        └── feature/{travel,party,assistant,footprint}/
```

### 8.2 三道自动化硬门禁

1. **门禁 1｜OpenAPI 3.1.0 零漂移校验**：`server/tests/test_openapi_contract.py` 校验 `app.openapi()` 与 `docs/api-contract.yaml` 的全部 **24 路径 / 27 操作**、必填/可空语义（零 `nullable:`）完全一致。
2. **门禁 2｜拒绝假数据联调 + 真缓存回显**：Android/H5 一律直连真实服务端与真实外部 API；禁止业务层硬编码假餐厅；仅在 `server/tests/` 的网关单测边界注入 `probe_apis.py` 实录响应测试降级与熔断。
3. **门禁 3｜算法、隐私与安全不变量**：必测黑名单 100% 剔除、雨天剔除 `OUTDOOR`、`avg_cost=null` 降权 `-15` 不误杀、拔 `LLM_API_KEY` 返回 200 降级、`swap`/`after-party` 0 次搜索配额调用、H5 满 8 人凭同 `Idempotency-Key` 自改放行、`CONFIRMED` 超 12h 读时懒切 `COMPLETED` 且 `PUT /checkin` 返 `409`、上传 3 MB 图片不落 `/tmp` 临时文件、`>4 MB` 返 `413`、非图魔数返 `415`。

---

## 9. 关键架构决策记录（ADR-01 ~ ADR-12）

| ADR 编号 | 决策议题 | 最终拍板 | 对比后放弃方案 | 权衡依据与重评前提 |
| :---: | :--- | :--- | :--- | :--- |
| **ADR-01** | 同伴 H5 协作形态 | **免投票两态 H5**（态 1 填表+确认卡 / 态 2 定案导航与签到，`COMPLETED` 只读回顾）+ 地图页 `复制方案发群` | 网页多轮选案 / 全员装 APK / 小程序 | 砍掉低频二轮网页互动，同伴每局最多点 1 次（老搭子 0 次）；*重评前提*：获备案域名后再评估小程序 |
| **ADR-02** | 服务端与存储 | 2C2G 单机 FastAPI `--workers 1` + `aiosqlite` (WAL) + `httpx` | Docker Dify / MySQL + Redis | Dify 空载 2.5–4GB 塞不下 2C2G；*重评前提*：日活破万时迁 PostgreSQL |
| **ADR-03** | 无账号权限隔离 | 10 位 `share_code` + `X-Organizer-Token`（存 SHA-256）+ `X-Device-Id`（UUIDv4） | 手机号注册 JWT / 无鉴权 | 免短信合规同时保护隐私与防刷；*重评前提*：跨机云同步时引入账号体系 |
| **ADR-04** | 生成状态机与幂等 | `PartySession` 4 态 + 独立 `GenerationJob` 轮询 + 保留 H5 `Idempotency-Key` + 僵尸 Job 清理 | 同步长连接 / 额外分布式幂等表 | 兼顾课设精益与防连点/防重复脏行；*重评前提*：多 worker 时迁任务队列 |
| **ADR-05** | Android 构建与 DI | `com.gatherpoint.mvp` + 手动 `AppContainer` + `abiFilters` 排除 `x86_64` | Hilt + KSP2 / 包含 `x86_64` | 规避插件碰撞与高德 `.so` 黑屏；*重评前提*：20+ 页面后再迁 Hilt |
| **ADR-06** | 契约规范与演示保障 | 纯正 OpenAPI 3.1.0 + 端云双层真缓存回显（标 `cached_at`，禁 Mock 模式） | 假数据 Mock 演示模式 | 真实联调暴露客观缺项，答辩遇上游波动可靠真缓存兜底 |
| **ADR-07** | 功能范围红线 | 聚焦 4 Tab + 3 账号铁三角（`deepseek-flash`）；**明确禁止 `.ics` 课表导入**、本地 OCR/ASR、网页选案、边缘滑动手势切店、摇一摇抽签、网红店核验、桌面小组件、年度统计与复杂偏好画像 | 大而全功能堆砌 / 额外 AI 供应商 | 保持主线聚焦与课程设计按期高质量交付；系统 `CalendarContract` `加入日历` 正常保留 |
| **ADR-08** | 快慢双轨通信选型 | Tab 1/2/H5 走 REST + Job 轮询；Tab 3 走 `multipart/form-data` SSE 流式核查（`Semaphore(3)`/`45s`），**不做 `Last-Event-ID` 续传** | 全站轮询 / 全站 WebSocket / SSE 断点续传 | 兼顾实时核查体验与极简实现；断流靠友好重试与 7 天历史回读兜底 |
| **ADR-09** | 双 SQLite 物理隔离 | 业务库 `data/gatherpoint.db`（12 表）与记忆库 `data/langgraph_checkpoints.db`（7d TTL、`cache_size=-4000`）分文件 | 同库混存 LangGraph 表 | 隔离 SQLite 单写者锁竞争，记忆清理与备份零互相干扰 |
| **ADR-10** | 阅后即焚纯内存管线 | 端侧压缩剥 EXIF（`≤1280px`/`≤4 MB`）→ Nginx `client_body_buffer_size 5m` → FastAPI 绕过 `SpooledTemporaryFile` 直读 `bytearray` + 魔数 + `finally` 清零 | Base64 JSON / Starlette `UploadFile` 默认落 `/tmp` | 彻底堵死 Nginx 与 Starlette 两处隐式磁盘溢写，守住图片隐私红线 |
| **ADR-11** | 生命周期与足迹归档 | 手动结束 + 服务端读时懒切 `COMPLETED`（超 `target_time + 12h`）+ 端侧自动归入 Room 足迹（本地合照不上云） | 后台定时调度器 / 手动补录全部字段 | 零调度基础设施即可完成聚会闭环；H5 态 2 `COMPLETED` 自动收起签到与报桌号 |
| **ADR-12** | AI 权限与多局上下文 | LangGraph 仅只读工具 + Human-in-the-Loop 草案卡确认 + 无会话 `parse-chat-image` 防空局 + `activeSessionId` 多局显式切换 | AI 自动建局写库 / 单全局隐式会话 | 匹配双 SQLite 无跨库事务边界，杜绝误写、空局与跨局串味 |

---

## 10. 面向 1–2 人 + AI 的 3 切片实施路线图

| 切片 | 目标闭环 | 验收产出 |
| :--- | :--- | :--- |
| **Slice 1 (`server-core`)** | `server/` 全部 **27 个操作 / 24 条路径**、双 SQLite（业务 12 表 + 独立 Checkpoint 7d TTL）、3 账号铁三角（高德/和风全端点共享桶/`deepseek-flash` 原生视觉）、纯内存 `multipart` 三层防溢盘、读时 12h 懒结束、本地 `chinesecalendar`、`probe_apis.py` 与 `pytest` | `pytest`（含 OpenAPI 零漂移、不变量与零落盘单测）全绿；`probe_apis.py` 验证高德 `/v5/place/text`、和风新端点与 `deepseek-flash` 视觉实测 PASS |
| **Slice 2 (`real-ui-mvp`)** | ① `web/` 零构建**免投票两态 H5**（`api.js`/`form.js`/`result.js`，含确认卡与 `COMPLETED` 只读回顾）；<br>② `android/` 底座（手动 `AppContainer` + `activeSessionId` + Room 6 表 + `AmapContainer`）+ 4 Tab 核心真机页（`出行` / `聚点` 3 步闭环 / `AI 助手` 对话+拍菜单+纯黑忌口卡） | `:app:assembleDebug` 零报错；真机/模拟器直连真实后端截齐核心真图回填演示稿 |
| **Slice 3 (`closure-and-deploy`)** | 完善 Tab 4 `足迹`（自动归档完整字段 + 离线徽章 + 零统计冷启动）与 `常聚搭子`、端云双层真缓存回显演练、2C2G Nginx（`client_body_buffer_size 5m` + `proxy_buffering off` + 受信任 IP SSL）部署与现场答辩彩排 | 公网扫码两态 H5 全链路跑通；断网/拔 AI Key 真缓存与规则降级验收通过 |
