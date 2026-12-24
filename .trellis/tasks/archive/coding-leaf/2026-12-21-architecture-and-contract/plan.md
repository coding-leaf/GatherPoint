# Plan: 系统架构、技术栈锁版、数据模型与 OpenAPI 接口契约设计

## 本片目标与改动（仅 1 个可独立验证的最小闭环）
- 完成符合软件工程规范的**产品增强定稿、系统架构、端云数据模型与 OpenAPI 接口契约闭环**（吸收指导老师“增强用户触手可及功能 + 汇报嵌入真实运行界面”反馈，并收拢为 **1–2 人 + AI 精益开发模式**），产出/同步 **3 份长期活文档**：
  1. `docs/prd.md`（升级至 v1.1）：在不触碰任何 Non-Goals 且 0 额外高德搜索配额前提下，沿“聚前 → 聚中 → 聚后”扩充用户可触摸功能——H5 升级为**三态完整协同**（填表 → 备选方案 1 秒投票 PK → 定案导航 + 4 态轻签到报桌号）、Android 升级为**4 Tab 丰满骨架**（多起点放射连线地图、3 胶囊纯本地偏好重排、商家详情半屏抽屉、平票摇一摇盲盒、系统日历与最晚出门/带伞提醒、顺路搭子雷达、鸽子/空降一键重算、聚中 500m 缓存临时加场、Photo Picker 图文拍立得手账、高德足迹点亮地图与 3 项趣味统计看板、P1.5 网红店踢馆体检）。
  2. `docs/architecture.md`（升级至 v1.1）：
     - C4 架构与端云数据归属（云端 SQLite 12 表：原 10 表 + `plan_votes` + `session_checkins`，`participant_expectations` 增 `is_active`；Android Room 5 表，扩展 `party_footprints` 照片/坐标/通勤王字段支撑图文手账与足迹地图）；
     - 精确锁版技术栈（Android `com.gatherpoint.mvp` + AGP `8.12.2` + Gradle `8.13` + JDK `21` + Kotlin `2.2.10` + KSP `2.2.10-2.0.2` + Compose BOM `2025.05.01` + 手动 `AppContainer` + Room `2.7.1` + Retrofit/OkHttp + `kotlinx.serialization` + Coil `2.7.0` + 高德 3D SDK `10.0.600` ARM-only + 原生 `SensorManager`/`CalendarContract`/`WorkManager`/`PickVisualMedia`；服务端 Python `3.11` + FastAPI + Uvicorn 单 worker + `aiosqlite` + `httpx` + Pydantic v2；免装 H5 零构建原生 HTML5/CSS/ES6 JS）；
     - 精简掉虚幻的 4 人协同摩擦，转为 **1–2 人 + AI 精益三步切片**（最快跑出真后端 + 黄金 7 屏真实可截图页面回填汇报网页），坚守**拒绝假数据 Mock / Real-Data-First / Fail Loudly** 与 3 道硬门禁。
  3. `docs/api-contract.yaml`（升级至 v1.1）：
     - **严格符合 OpenAPI 3.1.0 规范**（18 路径 / 20 接口，零废弃 `nullable`），新增同伴投票 `POST /public/sessions/{share_code}/votes`、4 态轻签到报桌号 `PUT /public/sessions/{share_code}/checkin`、聚中零配额临时加场 `POST /sessions/{session_id}/after-party`（透传本地红黑榜），扩展 H5 `GENERATED` 态脱敏投票列表、`is_active` 鸽子开关与 `carpool_hints` 顺路搭子提示。
- **留待后续切片**（面向 1–2 人 + AI、最快出齐真实可截图页面回填汇报网页的 3 步切片）：
  - **Slice 1（`server-core`，约 1 天）**：初始化 Git 仓库 + 搭建 `server/` FastAPI + `aiosqlite`（12 表）+ 高德/和风/DeepSeek 代理、限流熔断、公平算圈、投票/签到/临时加场、契约零漂移 `pytest` 与 `probe_apis.py`（本地 `127.0.0.1:8000` 立刻跑出真方案，暂不卡 SSL 部署）；
  - **Slice 2（`real-ui-mvp`，约 1.5–2 天）**：先落 `web/` 零构建 H5 三态真网页（填表/投票/定案签到），再落 `android/` 底座与核心 4 屏（组局/群聊提取/二维码、高德多起点放射连线地图、5 维方案卡+3 胶囊本地重排+详情抽屉+换店/摇一摇、Canvas 海报+写日历/出发提醒），直连本地真后端**立刻截齐真实运行图嵌回汇报网页**；
  - **Slice 3（`closure-and-deploy`，约 1.5 天）**：补齐 Tab2 搭子（鸽子开关）、Tab3 足迹（高德足迹点亮图 + Photo Picker 拍立得手账 + 3 项统计 + 换圈再来一局）、Tab4 离线飞行模式、P1.5 极简网红店踢馆体检与 2C2G Nginx IP SSL 上线验收（余量补 P2 Glance 小组件）。

## 不动区与风险
- **不动区**：`docs/feasibility-report.md`、`docs/api-setup-guide.md`、`docs/gatherpoint-direction-*`（待 Slice 2 截齐真图后再回填）、`.trellis/bin/`、`.agents/`、`.local-secrets/` 保持只读不改；本片不创建 `server/`、`android/`、`web/` 代码文件。
- **风险与缓释**：
  1. 端到端联调拒绝假数据 Mock、直连真实外部 API 时，需确保 Slice 1 优先落地 SQLite 7 天商圈缓存 + 30 天 AI 缓存 + 高德月度硬熔断，避免联调刷爆 5,000 次免费搜索额度；
  2. 新增功能全部限定为 0 额外高德搜索配额（投票/签到纯写库、重排与顺路雷达纯本地/几何计算、临时加场纯读缓存、足迹地图/手账纯 Room），防止功能变厚拖垮配额或 1–2 人交付节奏。

## 验证方式
- 运行 Python 校验脚本检查 `docs/api-contract.yaml`：验证 YAML 合法、严格 OpenAPI `3.1.0`（零废弃 `nullable:` 键）、顶层与路径结构完整、所有 `$ref` 引用零悬空、全部端点鉴权边界符合双凭证规则、全部单位/坐标系字段与枚举规范一致；
- 脚本+人工交叉核对 `docs/architecture.md` 与 `docs/api-contract.yaml` 的全部端点、状态枚举、7 实体字段及 PRD `FR-01`–`FR-08` 覆盖度 100% 一致，并执行 `node .trellis/bin/cli.js spec check` 零报错；
- 完成后走独立只读 `tlx-verify` 子代理复核契约与架构一致性。

## 关键文件与接力
- **关键文件**：`docs/prd.md`、`docs/architecture.md`、`docs/api-contract.yaml`
- **决策与理由**：
  1. **文档形态选「精简两件套（`architecture.md` 含数据模型 + `api-contract.yaml`）」弃「三件套 / 单文档」**：架构与表结构集中易读，独立 OpenAPI 3.1.0 YAML 直接服务于 AI 辅助开发的前后端机器校验。*重评前提*：若后续数据表超过 15 张，再拆分 `docs/data-model.md`。
  2. **无登录权限选「双凭证（10 位 Base32 `share_code` + 团长本地 `X-Organizer-Token`）」弃「无鉴权裸调」**：免手机号登录同时守住管理写权限；H5 定案后同链接切换只读邀请卡，且严格脱敏（不暴露他人精确坐标、个人预算底线与忌口明细）。*重评前提*：若演进为商业版引入账号体系，可平滑升级为 Bearer JWT。
  3. **方案生成选「独立 `GenerationJob` 异步轮询（`POST /generate` → `202` + `job_id` → `GET /jobs/{job_id}`）+ Session 严守 4 态」弃「同步 35s 长连接 / 把 `GENERATING` 塞进 Session」**：防弱网超时、真实驱动 PRD 分阶段进度、重算失败不破坏原会话状态，且配合 `planning_version`（覆盖成员增删改与城市/时段/模式变更）检测脏读并标 `is_stale`。*重评前提*：若并发超出单机单 worker，再升级至 Redis + 独立 worker。
  4. **Android 端选「沿用 `com.gatherpoint.mvp` + 手动 `AppContainer` 轻量 DI + `kotlinx.serialization`」弃「Hilt + KSP2 / 改新包名」**：沿用包名直接复用高德 Android Key；本地已缓存 Kotlin `2.2.10` + KSP `2.2.10-2.0.2` + Room `2.7.1`，手动 `AppContainer`（~60 行）在精益 1–2 人开发模式下同等解耦可测，且彻底规避 Hilt 与 Kotlin 2.2/KSP2 的构建碰撞风险。*重评前提*：若未来扩展至 20+ 页面大型多模块工程，再迁移至已稳定适配 Kotlin 2.2+ 的 Hilt `2.60.1+`。
  5. **测试与联调选「Real-Data-First / 拒绝假数据 Mock / 问题直接暴露」弃「三端靠手编假数据 Mock 联调」**：开发与联调直连真实 FastAPI + 真实高德/和风/LLM（靠 7 天/30 天缓存天然省额度），确保契约与真实数据残缺问题第一时间爆出；仅在高成本/配额耗损的外部网关单测与故障注入处使用 `probe_apis.py` 实录响应回放。*重评前提*：若高德免费额度临时耗尽或竞赛/答辩现场完全断网，再临时切换至本地缓存预热库。
  6. **契约版本选「纯正 OpenAPI 3.1.0（JSON Schema `type: [..., "null"]`）」弃「3.0.3 或混写 `nullable`」**：与 FastAPI 原生 `app.openapi()` 版本完全对齐，支持后端自动化零漂移单测门禁。*重评前提*：若引入仅支持 3.0.3 的外部代码生成插件，再增加 3.1→3.0 转换步骤。
  7. **响应指导老师反馈与 1–2 人真相，选「0 额外高德搜索配额的聚前/聚中/聚后高感知功能闭环（H5 三态投票与签到 + 4 Tab 原生交互与足迹地图手账）」弃「约时间投票 / 4 人协作仪式」**：显著拉升用户触手可及的功能丰满度与 Android 原生能力覆盖，同时砍掉破坏天气缓存键的时间投票与冗余 4 人分工摩擦，优先 3 步跑出真实可截图页面回填汇报网页。*重评前提*：若团队扩编至 4 人以上真并行开发，再恢复多分支与模块 Owner 机制。
- **下一步**：执行 `node .trellis/bin/cli.js task start architecture-and-contract`，按本计划完成 `docs/architecture.md` 与 `docs/api-contract.yaml` 并经独立只读 `tlx-verify` 验收后归档。
