# Plan: plan-timeout-and-progress-ux

## 本片目标与改动（一个可独立验收的结果）

**独立验收结果**：将用户点击「开始算公平方案」到产出推荐方案的端到端链路彻底止血与体验升级——冷缓存 `COMBO`（吃完顺便玩）聚会不再因 Stage 3 `AI_TAGGING` 串行耗时或 Stage 1 冗余测距撞上 45 秒超时墙，DeepSeek 慢/超时时稳定降级为确定性规则标签并成功出案；Android 端点击按钮即展示「先慢后快」平滑假进度条与动态文案，彻底消除「7 秒飙到 75% 后死卡」的体感问题。

```mermaid
flowchart LR
    U["用户点击开始算公平方案"] --> FE["前端立即显示假进度条 3%<br/>先慢爬(3%→42%→88%) + 轮播文案"]
    U --> S1["Stage 1 CALC_HUB<br/>TRANSIT去冗余驾车测距<br/>同起点去重+批量写cache"]
    S1 --> S2["Stage 2 FETCH_WEATHER_AND_POI<br/>天气与正餐/娱乐并发<br/>LIGHT_SOCIAL统一缓存键"]
    S2 --> S3["Stage 3 AI_TAGGING<br/>娱乐/轻社交直走rule_tag<br/>正餐初筛+10家/批×3并发<br/>16s总预算熔断→即时RULE_FALLBACK"]
    S3 --> S4["Stage 4 RANKING & DONE<br/>产出方案(含降级标记)"]
    S4 --> FE2["前端350~450ms加速冲至100%<br/>切入方案页"]
```

### 预期行为与验收通过条件
1. **Stage 3 `AI_TAGGING` 不再引发 45s 超时 + 全仓 LLM `max_tokens` / `finish_reason` 差异化护栏（服务端）**：
   - [deepseek.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/gateways/deepseek.py)（不引入额外预算框架，仅参数化护栏）：
     - `_post_completion` 显式补齐 `"thinking": {"type": "disabled"}`（已查证 `deepseek-flash` 缺省默认开启 64K Thinking 模式，是本次 12s ReadTimeout 的直接诱因之一）与 `max_tokens: int = 8192`；
     - 差异化上限（均在 `deepseek-flash` 官方允许的 `1..384K` 范围内）：
       - 通用结构化 JSON（`chat_json` / `chat_vision_json` / `footprint/recap`）：默认 **`8192`**；
       - 普通 Agent Tool Calling（`stream_chat_with_tools` 及 [graph.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/agent/graph.py#L646)）：从旧的 `1024` 调整为默认 **`8192`**；
       - 大菜单视觉分析（[tools.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/agent/tools.py#L1028) `analyze_menu_image`）、群聊截图解析（[tools.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/agent/tools.py#L924) `analyze_chat_screenshot`）、群聊长文本解析（[lifecycle.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/services/lifecycle.py#L870) `parse_chat_text`）：显式覆写为 **`16384`**；
       - 小型 POI 批量打标（[planner.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/services/planner.py#L1601)，10 家/批）：单独传 **`4096`**（实际输出 ~1000 tokens，留 4 倍安全余量防截断）；
     - **检查 `finish_reason` 与 JSON 完整性**：`_post_completion` 解析 `choices[0].finish_reason`，若为 `"length"` 则记录截断告警并直接返回失败（**不做无效重试**），避免截断 JSON 触发重复解析失败与浪费耗时；正常完成后经 `extract_json_object` 校验完整 JSON 对象；
     - `chat_json` 在空回复（`U+0020`）重试时共享同一个总 `timeout` 截止时间（不再 `2×timeout` 翻倍），并使用显式 `httpx.Timeout(read=remaining, connect=5.0)`。
   - [planner.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/services/planner.py)：
     - `ENTERTAINMENT` / `LIGHT_SOCIAL` 直接走 `rule_tag_poi`（与 [fairness.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/services/fairness.py#L424-L436) 一致，不送 LLM，冷缓存立减 ~67% 批次）；
     - `DINING` 先按黑名单、预算上限、快餐规则初筛再送 LLM；未命中有效 30 天 LLM 缓存的候选按 **每批 10 家** 切分，使用 `asyncio.Semaphore(3)` 受控并发；
     - 为 Stage 3 设置 **独立时间预算（`16.0s`）** 与首批失败/超时快速熔断：超时或批次失败时，**立即**对所有剩余未打标 POI 持久化 `RULE_FALLBACK`（保持 `ai_expires_at=NULL`）并记录 `LLM_UNAVAILABLE_FALLBACK_RULES`，正常进入 Stage 4 产出方案；
     - 内存原地更新 `poi_map`，省去打标后的二次全量 SQL 查询。
2. **Stage 1 / Stage 2 提速、缓存去串味与关键正确性修复（服务端）**：
   - [planner.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/services/planner.py) Stage 1：`TRANSIT` 成员不再预调用驾车 `measure_distance(type=1)`（`plan_transit` 返回空时沿用 `estimate_commute` 既有的直线兜底）；按 `(orig_gh6, travel_mode)` 对同出发地成员去重避免重复调 `plan_transit`；商圈按距离去重（如 `<800m` / 同 `gh6` 去重）；每商圈批量写入 `commute_cache`（1 次事务代替逐人写事务）。
   - [planner.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/services/planner.py) Stage 2：`LIGHT_SOCIAL` 统一使用 `AMAP_TYPES_LIGHT_SOCIAL_CLEAR` 拉取并缓存，沿用 Stage 4 既有雨天过滤 `OUTDOOR` 逻辑（彻底消除晴雨共享 `city:gh5:LIGHT_SOCIAL` 7 天缓存键互相污染）；按 `gh5` 去重商圈拉取，且天气查询与 `DINING`/`ENTERTAINMENT` 拉取并发执行；`_upsert_raw_pois` 改用 `executemany`。
   - [planner.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/services/planner.py) 任务并发与定案修复：`start_generation_job` 活跃任务判重与建单收口进单个 `immediate_transaction()`，配合 [database.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/db/database.py) 局部唯一索引 `idx_jobs_one_active_per_session` 防双击产生重复任务；`immediate_transaction` 的 `ROLLBACK;` 加 `asyncio.shield` 保护，防止任务取消时把连接卡死在未闭合事务中；修复 `load_plan_by_id` 漏传 `constraints` / `blacklist_ids` 导致 `POST /confirm` 快照写死 `"守住最低预算 ¥120"` 的 Bug。
   - [amap.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/gateways/amap.py) / [qweather.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/gateways/qweather.py)：每次请求显式传递 `timeout=httpx.Timeout(8.0, connect=4.0)`（高德）与 `httpx.Timeout(6.0, connect=3.0)`（和风），不再静默继承 `main.py` 注入客户端的 `15.0s` 全局超时。
3. **Android「先慢后快」平滑假进度条（端侧，已获用户许可）**：
   - 新增独立子模块 [PartyGenerationProgress.kt](file:///d:/code/Workspace/AndroidProjectEND/workspace/android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyGenerationProgress.kt)（避免继续膨胀 3500 行的 `PartyScreen.kt`）：
     - 纯 Kotlin 可单测状态机/曲线函数：点击即从 `3%` 起步；前段刻意放慢（约前 8 秒缓爬 `3% → 42%`）；中段按渐近曲线持续蠕动推进 `42% → 88%`（永不超 `92%`）并每 4 秒轮播细粒度阶段文案；收到后端 `SUCCEEDED` 时在 `380ms` 内加速冲刺到 `100%` 再切入方案页。
     - `PartyGenerationProgressCard`：通过 `animateFloatAsState` 驱动平滑 `LinearProgressIndicator`，与当前瓷白卡片视觉风格一致。
   - [PartyScreen.kt](file:///d:/code/Workspace/AndroidProjectEND/workspace/android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyScreen.kt)：精简接线——`isGenerating == true` 即立即渲染 `PartyGenerationProgressCard`（不等 `POST /generate` 返回 `generatingJob`），完成后展示 `100%` 短暂收口过渡再切 `PartyUiStage.PLANS`；保留 `FAILED` / `CONFLICT` 现有交互不变。

- **留待后续切片**：
  - **Slice 2（`server-sqlite-streaming-and-timeouts`）**：SQLite 读写连接拆分（防单连接读写交错）、去除死 LangGraph checkpointer 与双库 WAL 上限/定时维护、相册写盘移出 SQLite 写事务与过期相册文件 GC、`GET /travel/briefing` 并发化 + `/health` 与 `holiday.py` 东八区时区修复、Tab 3 真流式首字输出 / SSE 心跳 / 消第 4 轮 LLM、视觉接口总预算与 Nginx 45s 对齐。
  - **Slice 3（`prod-2c2g-ops-and-polling-polish`）**：阿里云 `systemd`（`--timeout-graceful-shutdown 12` 等）与 `nginx`（`keepalive`、`/static/` 直出、缩减 `limit_req_zone` 省 32MB RAM）、高德/和风配额与 `SingleFlight` 取消隔离、`ETag/304` 轮询省流、`get_after_party_suggestions` 经纬度框选与 `NO_ALCOHOL` 校验、`swap` 计数口径对齐、图片内存压缩与输入校验/IP 限流加固。

## 不动区与风险
- **不动区**：
  - OpenAPI 28 paths / 31 ops（v2.3.0）零漂移：`GenerationJobResponse`、`PlansResultBundle`、`ErrorCode`、`DegradationCode` 字段与枚举严格向后兼容，不改对外 Schema；
  - 不改 Android Room 数据库表结构、不新增任何 Python/Android 第三方依赖；
  - 本片不修改 Tab 3 AI 助手、相册、出行简报及阿里云 `systemd`/`nginx` 配置；
  - 未经用户再次确认前，不执行阿里云远程部署或 `git push`。
- **潜在风险与缓解**：
  - `ENTERTAINMENT`/`LIGHT_SOCIAL` 直走规则打标后，若个别门店名称极特殊，可能略少一条 `vibe_tags` 装饰标签；但 `fairness.py` 已证实这两类不依赖 LLM 做硬过滤或排序，且零幻觉、零风险。
  - `LIGHT_SOCIAL` 改用统一 `CLEAR` 缓存键拉取后，单次返回 20 条里可能混有少量室外公园，雨天过滤后仍剩室内咖啡/茶馆/清吧；若雨天极端场景下候选偏少，后续可在 Stage 4 监控日志评估是否单独补拉。
  - `PartyGenerationProgressCard` 完成后 380ms 冲刺到 100% 时若用户快速切走 Tab，协程取消需确保不泄漏状态或阻塞 `isGenerating = false` 复位（在 `finally` 中安全复位）。

## 验证方式
1. **服务端行为级单测（覆盖所有新不变量 + 回归既有契约）**：
   - 命令：`server\.venv\Scripts\pytest.exe server\tests -v`
   - 预期：全部通过（含 `test_openapi_contract.py` 28 paths / 31 ops 零漂移）。新增/迁移行为级断言：
     - `test_planner_invariants.py`：冷缓存 `COMBO`（含 40 正餐 + 娱乐 + 轻社交）并发打标且娱乐/轻社交 0 次 LLM 调用；模拟 DeepSeek 慢响应/全部 ReadTimeout 时，Stage 3 在预算内熔断并即时持久化 `RULE_FALLBACK`（`ai_expires_at=NULL`）+ 返回 `SUCCEEDED`（含 `LLM_UNAVAILABLE_FALLBACK_RULES`），不再抛 45s 超时；`TRANSIT` 成员 0 次调用 `measure_distance` 且同起点去重 `plan_transit`；晴/雨交替请求 `LIGHT_SOCIAL` 不互相污染；并发 `start_generation_job` 原子复用单任务；`confirm` 保留真实 `budget_cap` 而非硬编码 `120`。
     - `test_gateways_and_health.py`：验证 `_post_completion` 请求体必含 `thinking={"type":"disabled"}` 与默认 `max_tokens=8192`（支持调用方覆写 `16384`/`4096`）、`stream_chat_with_tools` 默认 `max_tokens=8192`、`finish_reason=="length"` 直接识别截断且不触发无效重试，以及空回复重试总耗时不超过传入 `timeout`。
2. **Android 端行为级单测 + Debug 构建**：
   - 命令：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest :app:assembleDebug --no-daemon`
   - 预期：全部单元测试通过且 `assembleDebug` 编译成功。新增 `PartyGenerationProgressTest.kt` 行为级验证：0s 起步即展示 `≥3%`；前 8s 增速慢于尾段冲刺；长时间停留在 `AI_TAGGING` 单调递增且封顶 `≤92%` 并触发动态文案轮播；收到完成信号后加速收口到 `100%`。
3. **已知未自动测项**：
   - 真机/模拟器上点击「开始算公平方案」后的视觉动画丝滑度与阿里云生产环境冷缓存实测耗时（待本片代码验收通过且用户确认部署后实机复测）。

## 关键文件与接力
- **关键文件**：
  - `server/app/gateways/deepseek.py`（非流式 `thinking: disabled`、差异化 `max_tokens` 默认 `8192`、`finish_reason=="length"` 截断检查、跨重试共享截止时间）
  - `server/app/agent/graph.py`、`server/app/agent/tools.py`、`server/app/services/lifecycle.py`（仅调整调用点 `max_tokens` 参数：`8192` / `16384`，不扩大重构范围）
  - `server/app/services/planner.py`（Stage 1/2/3 优化、POI 打标传 `max_tokens=4096`、原子判重、定案 `budget_cap` 修复）
  - `server/app/db/database.py`（`idx_jobs_one_active_per_session` 局部唯一索引、`asyncio.shield` 安全回滚）
  - `server/app/gateways/amap.py`、`server/app/gateways/qweather.py`（显式短超时）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyGenerationProgress.kt`（新建先慢后快假进度条子模块）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyScreen.kt`（精简接入进度卡与收口过渡）
  - `server/tests/test_planner_invariants.py`、`server/tests/test_gateways_and_health.py`、`android/app/src/test/java/com/gatherpoint/mvp/PartyGenerationProgressTest.kt`
- **治理变更**：无
- **决策与理由**：
  - **全仓 LLM 差异化 `max_tokens` 护栏 + `finish_reason` 截断检查**（按用户原则定稿，官方核查 `deepseek-flash` 支持最高 `384K` 且不传 `thinking` 时默认开启 64K 思考模式）：`max_tokens` 仅作异常复读安全护栏而非延迟优化手段——通用 JSON 与 Agent Tool Calling 统一默认 `8192`（取代 `graph.py` 旧的 `1024`），大菜单视觉分析与群聊图/文解析覆写 `16384`，10 家/批 POI 打标单独设 `4096`；`_post_completion` 检查 `finish_reason == "length"` 时直接判截断且不无效重试；不引入额外预算管理框架，不扩大本次重构范围。
  - **前端假进度条采用「先慢后快 + 动态文案 + 独立子模块」**（已获用户许可）：比直接渲染后端离散 `20%→50%→75%` 消除 75% 长时间死停焦虑，拆为独立文件避免 3500 行 `PartyScreen.kt` 继续膨胀。
  - **Stage 3 跳过娱乐/轻社交 LLM 打标 + 10家/批 × 3 并发 + 16s 总预算熔断**（推荐默认假设，待用户确认）：`fairness.py` 已证实娱乐/轻社交不依赖 LLM 做饮食硬过滤或排序；相比“全量保留并发调 LLM”可少 67% LLM 耗时与配额消耗，若未来需用 LLM 给续摊场所打细分氛围标签用于排序时再重评。
  - **`LIGHT_SOCIAL` 统一按 `CLEAR` 缓存键拉取、雨天靠 Stage 4 过滤 `OUTDOOR`**（推荐默认假设，待用户确认）：相比拆分 `LIGHT_SOCIAL_RAINY` / `LIGHT_SOCIAL_CLEAR` 两个缓存键，可省一半高德搜索配额（5,000 次/月硬红线）；若实测雨天单网格室内轻社交不足再改为双键。
  - **先做 Slice 1 闭环，把 SQLite 读写拆分 / WAL / Tab 3 流式 / 运维调优留给 Slice 2 & 3**（推荐默认假设，待用户确认）：符合每片单一独立验收原则，先止血本次线上超时主故障与进度条体验，风险隔离更清晰。
- **下一步**：待用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start plan-timeout-and-progress-ux` 进入编码实现（若希望新开会话接力，可执行 `node .trellis/bin/cli.js task use plan-timeout-and-progress-ux`）。
