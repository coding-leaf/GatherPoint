# Plan: ai-assistant-redesign

## 本片目标与改动（一个可独立验收的结果）
基于 `deepseek-flash` 实测能力探针（并行 `tools[]` + `stream=True` + `image_url` 三合一 + `thinking={"type":"disabled"}` + 尾部动态 `system` 块），全面重构 AI 助手的 **LangGraph 多轮 ReAct 引擎、服务端高德工具缓存、全栈 P0/P1 缺陷修复与 Android 多话题/HITL 交互闭环**，同时严格保持 **OpenAPI 零漂移（28 paths / 31 ops）** 与四条 AI 安全底线，不引入新依赖、不扩大重构范围。

> **Prefix Cache 实测统计口径说明**：前期在 `deepseek-flash @ api.deepseek.com/v1` 实测（`thinking={"type":"disabled"}`、2 个示例 Tool + 约 250 字静态 System、同会话紧邻步调用）测得 `usage.prompt_cache_hit_tokens / usage.prompt_tokens` 为 `512/679 (75.4%)`、`640/863 (74.2%)`、`640/849 (75.4%)`。线上实际命中率受对话轮数、工具 Schema 长度与上游集群 LRU 淘汰影响动态变化；本片仅通过动静分离与稳定序列化自然复用前缀缓存，**不为进一步提高命中率引入额外架构复杂度**。

### 新版 LangGraph 状态机与上下文编排图

```mermaid
flowchart TD
    classDef static fill:#EFF6FF,stroke:#2563EB,stroke-width:1.5px,color:#1E3A8A
    classDef dyn fill:#FFF7ED,stroke:#C2410C,stroke-width:1.5px,color:#7C2D12
    classDef node fill:#F8FAFC,stroke:#475569,stroke-width:1.5px,color:#1E293B
    classDef tool fill:#ECFDF5,stroke:#059669,stroke-width:1.5px,color:#065F46
    classDef term fill:#FEF3C7,stroke:#D97706,stroke-width:1.5px,color:#92400E

    subgraph CTX["四层上下文拼装（历史预算独立于固定头与当轮临时块）"]
        L0["Layer 0 · 静态固定 4 Tool + 唯一静态 System"]:::static
        L1["Layer 1 · 跨轮干净历史（默认 <=30 轮 且 <=16,384 Token，按完整问答裁剪）"]:::static
        L2["Layer 2 · 尾部临时动态 System（时间/节假日/城市/GPS/聚会，不落库）"]:::dyn
        L3["Layer 3 · 当轮 User（+ 瞬时内存图片）+ 轮内 Tool 轨迹"]:::dyn
    end

    subgraph GRAPH["LangGraph StateGraph（确定性有界状态机）"]
        P["prepare_turn · 读裁剪后干净历史 + 0 外呼预取环境块"]:::node
        M["call_model · DeepSeek 真流式 Tool Calling（thinking=disabled）"]:::node
        T["execute_tools · asyncio.gather 并行执行只读工具（<=2 轮）"]:::tool
        D["emit_draft_terminal · 终结出卡节点（不回流 LLM）"]:::term
        F["finalize_turn · 干净归档 + 释放可控缓冲引用"]:::node
    end

    subgraph TOOLS["3 只读工具（带服务端缓存与配额护栏）"]
        W["get_weather · 和风分级缓存"]:::tool
        S["search_places · 周边网格缓存 + 单轮 <=2 次"]:::tool
        C["compare_commute · 起终点缓存 + 内联地标解析"]:::tool
    end

    L0 & L1 & L2 & L3 --> M
    P --> M
    M -->|"仅只读工具 且 rounds < 2"| T
    M -->|"混合批次且 rounds < 2：先跑只读工具再直入出卡"| T
    T --> W & S & C
    W & S & C -->|"常规只读：精简 sort_keys JSON 回流"| M
    W & S & C -->|"混合批次带 draft：直接出卡不回流"| D
    M -->|"命中 propose_gathering_draft"| D
    M -->|"纯文本完成 / rounds>=2 兜底收尾"| F
    D -->|"直推 session_draft 卡片"| F
```

### 预期行为与边界

#### A. 上下文历史策略（Layer 1 可配置长窗口，严禁过度压缩）
1. 在 `server/app/config.py` 新增两个可配置项：
   - `assistant_history_max_turns: int = 30`（默认最多 30 轮完整问答）
   - `assistant_history_max_tokens: int = 16384`（默认初始历史预算 16,384 Token，与固定静态 System/Tools、Layer 2 动态环境块、当轮图片及当轮 Tool 轨迹独立核算；同时保留总请求安全上限校验，确保完整请求不超模型上下文上限）
2. 历史裁剪纯函数 `select_history_turns(turns, max_turns, max_tokens)`：
   - 超出任一上限时，严格从最旧的**完整 `(user, assistant)` 问答对**开始整对丢弃，**严禁截断单条消息**。
   - 已归档的 `user` / `assistant` 文本与末尾精简 `verified_pois` 锚点序列化结果保持字节稳定，以尽可能复用前缀缓存；**禁止引入额外 LLM 摘要调用、向量数据库或复杂 Memory 机制**。
   - Layer 2 动态环境块仅在每次请求运行时临时构造并置于 Layer 1 之后、当轮 `user` 之前，**绝不写入历史表**。
   - Android 本地历史话题列表上限（近 10 条 `thread_id`）与服务端单会话模型历史窗口（30 轮 / 16,384 Token）相互独立，互不耦合。

#### B. Agent Loop 确定性边界（无无限循环、无无出口分支）
1. **只读工具预算耗尽（`tool_rounds >= MAX_READONLY_TOOL_ROUNDS = 2`）**：
   - 第 2 轮只读工具执行完毕回流 `call_model` 时，允许模型基于已有结果直接输出流式文本，或调用 Terminal Tool（`propose_gathering_draft`）。
   - **禁止再执行任何只读工具**：若模型在 `tool_rounds >= 2` 后仍发出只读工具调用且不含 `propose_gathering_draft`，直接跳过工具执行：若已流式产出正文则直接进 `finalize_turn`，否则执行至多 1 次 `tool_choice="none"` 强制终结收尾（若仍失败则走确定性兜底文本）→ `finalize_turn` → `END`。
2. **混合批次优先级（同批 `tool_calls` 同时含只读工具与 `propose_gathering_draft`）**：
   - 若 `tool_rounds < 2`：先在配额护栏内并行执行该批只读工具（产出真实天气 / `poi_cards` 与 `step_start`/`step_done`），完成后由状态标志直接路由进 **`emit_draft_terminal` → `finalize_turn` → `END`**（不再回流 `call_model`，省去额外 LLM 往返）。
   - 若 `tool_rounds >= 2`：直接丢弃只读工具，进入 **`emit_draft_terminal` → `finalize_turn` → `END`**。
3. **异常、非法参数与截断出口**：
   - **非法 JSON 参数 / 未知工具名**：不崩图，单条工具封装为确定性错误结果 `{"ok": false, "error": "invalid_arguments"}`（计入 `tool_rounds`），交由模型下步纠偏或按上限兜底退出。
   - **工具外部调用异常 / 配额熔断**：单工具内捕获并记录 `DegradationCode`，返回 `{"ok": false, "degraded": true}`，不拖垮同批并行执行的其他工具。
   - **输出截断（`finish_reason == "length"`）**：若截断发生在 `tool_calls` 半截 JSON 中，丢弃残缺调用；若已有正文则保留正文直接进 `finalize_turn`，否则输出确定性提示文本进 `finalize_turn` → `END`。
   - **空白 / 仅空格响应（DeepSeek `U+0020` 暗坑）**：沿用最多 1 次重试，仍空则走确定性降级回答 → `finalize_turn` → `END`。

#### C. SQLite 并发与事务安全（基于 `AsyncSqliteSaver` 源码审查定稿）
1. **单连接 + 共享锁边界**：
   - 经核查 `langgraph/checkpoint/sqlite/aio.py`，`AsyncSqliteSaver` 全部读写（`setup / aget_tuple / alist / aput / aput_writes / adelete_thread`）均在 `async with self.lock:` 内执行。
   - `AssistantService.init()` 将 `CheckpointStore._conn`（单连接）传入 `AsyncSqliteSaver` 并将 `saver.lock = checkpoint_store._write_lock` 绑定为同一把锁。
   - **防重入死锁红线**：`CheckpointStore` 任何持 `_write_lock` 的临界区内严禁调用 `saver.*` 或 `graph.ainvoke`；`CheckpointStore` 的读查询也经 `_write_lock` 串行保护，杜绝在共享连接上与 `BEGIN IMMEDIATE` 事务交叉。
2. **原子性界定与取消后防残留事务**：
   - **不将共享连接等同于跨表原子性**：`AsyncSqliteSaver.aput_writes` 在 `isolation_level=None` 下通过 `executemany` 逐句提交，与 `CheckpointStore` 的业务历史表分属独立边界。
   - `CheckpointStore` 的 `upsert_thread` / `append_turn_messages` / `delete_thread_for_device` / `purge_expired_threads` 内部显式 `BEGIN IMMEDIATE ... COMMIT`；在 `except BaseException:` 中通过 **`asyncio.shield` 包裹安全 `ROLLBACK`**（忽略“无活跃事务”），防止协程被 `CancelledError` 取消时在共享连接上留下悬空未关闭事务。
   - 删除 `AssistantService.delete_thread` 中冗余的二次 `saver.adelete_thread(thread_id)`（`CheckpointStore.delete_thread_for_device` 已在单事务内通过 `_delete_langgraph_rows` 原子删除 `assistant_threads` + `assistant_messages` + `checkpoints` + `writes`）。
3. **全表 UTC 时间比较修复（修 P1-1）**：
   - `CheckpointStore` 所有 `created_at / updated_at / expires_at` 统一转为 UTC ISO 存储；`get_thread_for_device` 与 `purge_expired_threads` 按解析后的 `datetime`（统一转 UTC）比较，兼容历史 `+08:00` 旧行，彻底消除 8 小时提前误删 Bug。

#### D. 图片资源生命周期与并发限流（基于 `ephemeral_media.py` 源码审查定稿）
1. **上传解析前并发限流 + 所有权移交（防空窗期与纯文本阻塞）**：
   - `stream_assistant_chat` 在调用 `parse_ephemeral_multipart` **之前**检查请求是否可能携带图片（`Content-Length > 64KB` 或未提供 `Content-Length`）：命中时先 `await assistant.image_semaphore.acquire()` 再解析 multipart（不再把 `image_semaphore` 传给会在返回前提前释放的 `parse_ephemeral_multipart`）。
   - 解析完成后：若实际无图片，**立即释放 `image_semaphore`**，纯文本聊天不被阻塞；若确实含图片，则将已持有的 `image_semaphore` 所有权直接移交给 `_event_generator` / `stream_chat`（`stream_chat` 不重复 acquire，防死锁），确保整个「解析 → 模型视觉调用 → 清理」生命周期内严格受 `image_semaphore(2)` 保护。
2. **断连先取消并等待 `graph_task` 退出，再清理资源**：
   - `stream_chat` 捕获 `BaseException`（覆盖 `asyncio.CancelledError`、`GeneratorExit`、`TimeoutError`、`Exception`）：先 `graph_task.cancel()` 并 `await asyncio.shield(asyncio.gather(graph_task, return_exceptions=True))` 确认后台任务彻底停止后，才在 `finally` 中重置 `_TURN_CTX`、尽力覆零可控的 `bytearray` 缓冲区并置 `None` 释放引用，最后归还信号量。
3. **实事求是的隐私边界**：
   - 原始上传图片不主动写入任何磁盘文件、SQLite 数据库或日志；进程内可控 `bytearray` 缓冲区在 `finally` 中尽力覆零并释放引用；**不承诺**彻底擦除 Python 不可变 `bytes`/`str`、`httpx` 内部网络缓冲或上游模型侧不可控副本。

#### E. 高德工具缓存 + 服务端网关与 Android 端闭环
1. **服务端高德缓存 & 工具收口（`amap.py` / `tools.py` / `deepseek.py`）**：
   - `AmapGateway.search_around` 接入基于既有 `geo_search_cache` 表的网格缓存（`around:{city}:{lat_3dp},{lng_3dp}:{types}:{radius}`，TTL 复用 `poi_cache_days` + `SingleFlight`）。
   - `tool_compare_commute` 接入起终点缓存（`commute:{city}:{olat_3dp},{olng_3dp}->{dlat_3dp},{dlng_3dp}`，TTL 6 小时 + `SingleFlight`），彻底删除无坐标时编造 `(+0.015, +0.015)` 假终点的代码。
   - 修复 `_infer_category_group` 死代码（`0505/0506` 先于 `05` 判为 `LIGHT_SOCIAL`）；`search_places` / `compare_commute` 内联地标解析（走 30 天 `geo_cache`）；`read_session_readonly` 升级返回全员合并硬忌口、预算区间、已填出发地商圈与状态，在 `prepare_turn` 阶段 0 外呼预取入 Layer 2。
   - `DeepSeekGateway.stream_chat_with_tools(...)` 封装真流式 `stream=True` + `thinking={"type":"disabled"}` + `max_tokens=1024` + `tool_calls` 分片聚合。
2. **Android 客户端闭环（`AssistantScreen.kt` / `MenuAndWaiterScreen.kt` / `GatherPointApi.kt` / `EphemeralCameraHelper.kt` / `GatherPointApp.kt`）**：
   - 同城自动透传 `container.lastKnownLocation` 到 `currentGcj02Lat/Lng`；
   - 取消隐式绑定 `activeSessionId`，改为顶部显式「关联聚会」切换胶囊（401/404 自动解绑不锁死聊天）；
   - 新增「新对话」按钮 + 本地近 10 条话题列表抽屉（复用既有 `GET/DELETE /threads/{id}`）；
   - HITL 聚会草案确认：若草案含缺少坐标的同伴，弹出简洁补选出发地抽屉后再建局，不再 100% 静默跳过，并联动 `tryAutoJoinOrganizer`；
   - `SseChatClient` 将 `trySend` 改为 `trySendBlocking` 防真流式高频 `text_delta` 背压丢帧；
   - `EphemeralImageEncoder` 去 EXIF 前按 `ExifInterface` 纠偏旋转；App 启动清理残留 `gp_cam_*.jpg`；预览缩略图降采样；`MenuAndWaiterScreen` 诚实标注自定义忌口仅展示在服务员大字卡、恢复显示「待核实」价格标签并在成功后释放 `lastMenuBytes`。

- **留待后续切片**：
  - 如后续需让 `/menu/analyze` 后端消费自由文本自定义忌口或上传本机黑名单，另立 OpenAPI 契约演进切片（同步更新 `docs/api-contract.yaml` 与 Gate 1）。
  - Slices 1–3 的 3 个轻量 P2 细节留待独立小片或收尾统一处理。

## 不动区与风险
- **不动区**：OpenAPI 契约（严守 `28 paths / 31 ops` 与 3 个 multipart 接口精确字段零漂移）、Room 数据库结构、H5 填表与定案页、Slices 1–3 已归档功能、不引入任何新第三方依赖。
- **风险与防范**：
  - `test_travel_and_assistant.py` 旧 Mock 与生产 Schema 漂移 → 同步升级对接 `stream_chat_with_tools`，保留完整回归覆盖。
  - 真流式模式下模型在发 `tool_calls` 前偶尔吐出短暂空白或过渡句 → 仅在确认无 `tool_calls` 的纯文本流或终结路径下向前端推正文（或缓冲首段直到确认是纯文本流再透传），避免工具调用轮出现残缺乱序文字。

## 验证方式
1. **服务端全量单测（含 OpenAPI Gate 1 零漂移 + 新状态机/历史/缓存/事务/断连测试）**：
   - 命令：`server\.venv\Scripts\pytest.exe server\tests -v`
   - 预期全绿，必须覆盖：
     - OpenAPI Gate 1 严格 `28 paths / 31 ops` 零漂移；
     - 历史轮数上限（30 轮可配置）、Token 预算上限（16,384 可配置）、按完整 `(user, assistant)` 问答对从最旧端裁剪且绝不截断单条消息、Layer 2 动态环境块不落库；
     - SSE 事件顺序（`meta -> step_start/step_done -> poi_cards/session_draft -> text_delta -> done`）、Terminal `propose_gathering_draft` 直出不二次调 LLM、混合批次优先级、2 轮预算耗尽终止、工具异常/非法参数/`finish_reason="length"` 截断退出；
     - `CancelledError` 断连取消先等待 `graph_task` 退出后再清理 `bytearray` 与释放信号量；
     - `CheckpointStore` 共享锁并发写/删/取消回滚不残留事务 + 跨时区 UTC 过期清理回归；
     - `search_around` 网格缓存命中与 `compare_commute` 无坐标不伪造偏移坐标。
2. **Android JVM 单测 & Debug 构建**：
   - 命令：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest :app:assembleDebug --no-daemon`
   - 预期全绿，含新增 `AssistantFlowAndImageTest.kt` 覆盖本地话题索引、同城 GPS 过滤、显式聚会关联状态、EXIF 方向旋转纯函数与 `SseChatClient` 背压不丢帧测试。
3. **Spec 守门 & 真实 API 体检**：
   - 命令：`node .trellis/bin/cli.js spec check`（完成后 ack）与 `server\.venv\Scripts\python.exe server\scripts\probe_apis.py`。
4. **已知未自动测项（真机手测）**：真机联网多轮真流式对话、群聊截图识别与补选出发地建局、竖拍菜单纠偏与新对话切换。

## 关键文件与接力
- **关键文件**：
  - 服务端：`server/app/config.py`、`server/app/gateways/deepseek.py`、`server/app/gateways/amap.py`、`server/app/db/checkpoint.py`、`server/app/agent/tools.py`、`server/app/agent/graph.py`、`server/app/routers/assistant.py`、`server/tests/test_travel_and_assistant.py`
  - Android：`android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantScreen.kt`、`android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/MenuAndWaiterScreen.kt`、`android/app/src/main/java/com/gatherpoint/mvp/core/network/GatherPointApi.kt`、`android/app/src/main/java/com/gatherpoint/mvp/core/ui/EphemeralCameraHelper.kt`、`android/app/src/main/java/com/gatherpoint/mvp/GatherPointApp.kt`、`android/app/src/test/java/com/gatherpoint/mvp/AssistantFlowAndImageTest.kt`
- **治理变更**：
  - `.trellis/spec/server-contracts.md`
  - `.trellis/spec/android-client-ux.md`
- **决策与理由**：
  - 选「30 轮 / 16,384 Token 可配置独立历史预算，按完整问答对裁剪，无 LLM 摘要/向量库」：按用户修订，既覆盖绝大多数 7 天熟人对话不失忆，又无额外摘要延迟与缓存抖动。
  - 选「`AsyncSqliteSaver` 复用 `CheckpointStore` 单连接与 `_write_lock`，同时显式区分业务历史事务边界并 `asyncio.shield` 保护 `ROLLBACK`」：经源码核查 `langgraph/checkpoint/sqlite/aio.py` 确认无重入前提，且诚实不把共享连接等同于跨表事务原子性。
  - 选「路由器入口对带图请求先取 `image_semaphore` 并将所有权移交给 SSE 生成器（纯文本解析后立即释放）」：经源码核查 `ephemeral_media.py:332-333` 发现直接传参会在解析完提前释放形成空窗期，所有权移交彻底消除空窗期且不阻塞纯文本聊天。
  - 选「OpenAPI 零漂移 + 拍菜单自定义忌口诚实文案提示 + Android 本地多线程索引」：在不破坏 Gate 1 与不引入新依赖的前提下闭环所有核心 P0/P1。
- **Swarm 并行编排参数**：
  - `server-builder`（`gemini-helium-high`）：独占 `server/` 与 `.trellis/spec/server-contracts.md`
  - `android-builder`（`gemini-helium-high`）：独占 `android/` 与 `.trellis/spec/android-client-ux.md`
  - `verifier`（`gemini-helium-high`）：双端合流后独立只读验收全量 pytest + Gradle + spec check + diff-tests + `probe_apis.py`
- **下一步**：确认最新修订后的 `plan.md` 后，执行 `node .trellis/bin/cli.js task start ai-assistant-redesign`，并行拉起 Helium Swarm（`server-builder` + `android-builder` + `verifier`）编码验收。
