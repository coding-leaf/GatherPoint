# Plan: server-sqlite-streaming-and-timeouts

## 本片目标与改动（一个可独立验收的结果）

**独立验收结果**：消除后端存储并发/WAL 膨胀隐患、相册写锁阻塞与 200MB 永久死锁、出行简报串行超时与跨零点东八区错位，以及 Tab 3 SSE 长连接断连/信号量泄漏与视觉超时倒挂问题；全链路不改对外 REST/OpenAPI 契约（28 paths / 31 ops 零漂移）。

```mermaid
flowchart TB
    subgraph SQLite["SQLite 存储隔离与防膨胀"]
        DBW["gatherpoint.db 写连接<br/>_write_lock + shielded rollback"]
        DBR["gatherpoint.db 只读连接(mode=ro)<br/>真 WAL 并发读，不插队写事务"]
        CP["langgraph_checkpoints.db<br/>去除无用 AsyncSqliteSaver 写放大<br/>双库 wal_autocheckpoint=200 + 2MB 截断上限"]
    end
    subgraph Runtime["接口提速、GC 与流式稳定"]
        PH["photos.py<br/>写盘移出写事务 + 启动/定时清理过期相册"]
        TR["travel/briefing & /health<br/>4 路和风并发 + BEIJING_TZ 统一口径"]
        AI["Tab 3 SSE & 视觉<br/>12s 心跳 + 剩余预算透传 + 任务关闭回收<br/>视觉总预算 35s (< Nginx 45s)"]
    end
    MAIN["main.py lifespan<br/>启动清理 + 6h 周期维护(过期线程/相册/缓存 + passive checkpoint)"]
    MAIN --> SQLite
    MAIN --> Runtime
```

### 预期行为与验收通过条件
1. **SQLite 读写连接隔离、WAL 限幅与定时维护**（[database.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/db/database.py)、[checkpoint.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/db/checkpoint.py)、[main.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/main.py)）：
   - `Database` 拆分为 **1 条专用写连接**（`_write_lock` + `BEGIN IMMEDIATE` + `asyncio.shield` 安全回滚）与 **独立只读连接**（文件库以 `mode=ro` + `PRAGMA query_only=ON` 打开；内存库回退单连接），所有 `connection()` / `get_*` 读操作走只读连接，彻底消除读写在同一条连接上交错；
   - `gatherpoint.db` 与 `langgraph_checkpoints.db` 统一设置 `PRAGMA wal_autocheckpoint=200`、`PRAGMA journal_size_limit=2097152`（2MB 截断上限）、`PRAGMA temp_store=MEMORY`、`PRAGMA auto_vacuum=INCREMENTAL`，并在 `close()` 执行 `PRAGMA optimize; PRAGMA wal_checkpoint(TRUNCATE);`；
   - `gatherpoint.db` 补齐缺失索引（4 张缓存表的 `expires_at`、`generation_jobs(status)`、`recommendation_plans(dining_poi_id)` / `(after_poi_id)`）并移除重复 `UNIQUE` 列的冗余索引（`idx_sessions_share_code`、`idx_sessions_organizer_token_hash`）；`checkpoint.py` 补 `idx_assistant_threads_expires_at`；
   - **消除 `langgraph_checkpoints.db` 15 分钟暴涨 4.1MB WAL**：[graph.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/agent/graph.py) 编译 `StateGraph` 时不再挂载无用的 `checkpointer=AsyncSqliteSaver`（业务记忆已 100% 由 `assistant_threads`/`assistant_messages` 承载，`_node_prepare_turn` 每轮重置图状态），保留 `delete_thread_for_device` 与 `purge_expired_threads` 对历史残留 `checkpoints`/`writes` 表的兼容清理；
   - `main.py` lifespan 增加 6 小时周期后台维护任务（清理过期对话线程、过期聚会与过期缓存、过期/孤儿相册文件，并执行 `wal_checkpoint(PASSIVE)` + `incremental_vacuum(200)`），退出时干净取消。
2. **相册上传去锁阻塞 + 过期相册自动 GC**（[photos.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/routers/photos.py)）：
   - 上传链路改为「只读快速预校验张数/配额 → **在事务外** `asyncio.to_thread` 写盘 → 进入极短 `immediate_transaction()` 原子复核并 `INSERT`」，任何异常或取消均在 `BaseException` 分支删文件防孤儿，彻底避免磁盘 I/O 卡死全站 SQLite 写锁；
   - 新增 `purge_expired_session_photos`（启动与周期维护调用）：删除已过 7 天有效期聚会的 `session_photos` 行及对应磁盘文件，并清扫目录中无库记录的孤儿文件，杜绝 200MB 磁盘配额永久锁死。
3. **出行简报并发化与东八区时区统一**（[travel.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/routers/travel.py)、[holiday.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/gateways/holiday.py)、[database.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/db/database.py)）：
   - `GET /api/v1/travel/briefing` 在 `get_now` 未触发配额熔断后，使用 `asyncio.gather` 并发拉取 `get_alerts`、`get_minutely_5m`、`get_indices_1d`、`get_hourly`（冷缓存由串行最坏 30s+ 降为并发单次 RTT 级，远低于 Nginx 30s 超时）；
   - 修复 `database.py:_ensure_utc8` 对 aware UTC `datetime` 未转东八区的 Bug（修正 00:00–08:00 `/health` 查到昨天配额）；`travel.py` 与 `holiday.py` 统一用 `datetime.now(BEIJING_TZ).date()` 替代 `date.today()`。
4. **Tab 3 SSE 稳定性、任务回收与视觉总预算对齐 Nginx**（[graph.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/agent/graph.py)、[assistant.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/routers/assistant.py)、[tools.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/agent/tools.py)）：
   - 严守既有反泄漏不变量（保留 `stream_live = (tool_choice == "none")` 防止 `propose_gathering_draft` 过渡文案提前泄漏，保留固定 4 工具 `OPENAI_ASSISTANT_TOOLS` 维持前缀缓存与有界 ReAct 契约）；
   - `stream_chat` 等待事件队列时每 `12s` 发送 `: keepalive\n\n` SSE 心跳注释帧，防止移动网络/NAT 静默断连；
   - `_invoke_llm_once` 动态传入剩余回合预算（`min(25.0, remaining_turn_budget)`），单次只读工具调用加 `10.0s` 超时保护，`_node_emit_draft_terminal` 并发解析多成员出发地坐标；
   - `AssistantService` 追踪活跃 `graph_task` 并在 `close()` 中优雅取消等待；
   - `assistant.py` 为 `_chat_semaphore` / `image_semaphore` 获取增加 `5.0s` 超时上限（超时返回 `429 RATE_LIMITED` `retryable=True`），并修复客户端在 `StreamingResponse` 尚未迭代前断连导致预取 `image_semaphore` 许可泄漏的边角问题；
   - `tools.py` 的 `analyze_chat_screenshot` 与 `analyze_menu_image` 传入总截止时间 `timeout=35.0`（结合 Slice 1 的共享截止时间机制，确保跨空回复重试不超过 35s，在 Nginx `45s` 前稳定返回确定性降级 JSON，不吐裸 `504`）。

- **留待后续切片**：
  - **Slice 3（`prod-2c2g-ops-and-polling-polish`）**：阿里云 `systemd`（`--timeout-graceful-shutdown 12`、`--proxy-headers`、`--limit-concurrency 64`、`--no-access-log`）与 `nginx`（`keepalive`、`/static/` 直出、缩减 `limit_req_zone` 省 32MB RAM）、高德/和风配额与 `SingleFlight` 取消隔离、`ETag/304` 轮询省流、`after-party` 经纬度框选 + `NO_ALCOHOL` 过滤、`swap` 剩余计数口径对齐、视觉图片压缩与相册 `FileResponse` / EXIF 清理、输入校验与 IP 限流加固。

## 不动区与风险
- **不动区**：
  - OpenAPI 28 paths / 31 ops（v2.3.0）零漂移；不改动任何 Android 客户端代码；
  - 不改动差异化 `max_tokens`（`8192` / `16384` / `4096`）、`thinking: disabled` 及 `OPENAI_ASSISTANT_TOOLS` 固定 4 工具契约；
  - 不改动 `stream_live = (tool_choice == "none")` 反过渡文案泄漏逻辑，不新增第三方依赖；
  - 本片暂不部署阿里云、不执行 `git push`。
- **潜在风险与缓解**：
  - `Database` 拆分只读连接后，需确保只读连接在 `init_db()` 创建表与 WAL 模式**之后**再打开，且 `:memory:` 或尚未存在的路径能正确回退，避免单测失败；
  - 相册上传改为「先写盘再原子写库」后，写盘与入库之间的异常/取消必须都在 `BaseException` 中清理磁盘文件，并通过单测覆盖“超配额/写库异常时磁盘无残留”。

## 验证方式
1. **服务端全量行为级测试**：
   - 命令：`server\.venv\Scripts\pytest.exe server\tests -v`
   - 预期：全部通过（含 `test_openapi_contract.py` 零漂移）。新增行为级断言覆盖：
     - `test_db_and_quota.py`：验证读写连接隔离（并发写事务期间只读查询不报错、不脏读）、WAL `wal_autocheckpoint=200` & `journal_size_limit=2097152`、`_ensure_utc8` 传入 UTC `00:30+08:00`（即 UTC 前一日 `16:30Z`）时 `/health` 与配额写入对齐同一北京时间日期、`purge_expired_data` 清理过期缓存/会话；
     - `test_session_photos.py`：验证磁盘写入不在 SQLite `immediate_transaction` 持锁期间执行、超配额或异常时无残留文件、`purge_expired_session_photos` 清理超 7 天相册行+文件+孤儿文件并释放 200MB 额度；
     - `test_travel_and_assistant.py`：验证 `GET /travel/briefing` 4 路和风并发执行且使用 `BEIJING_TZ` 日期、Tab 3 对话不再往 `checkpoints`/`writes` 写冗余行、SSE 长时间等待发出 `: keepalive` 心跳、`AssistantService.close()` 回收活跃任务、视觉超时总预算 `≤35s`、`image_semaphore` 早期断连不泄漏及信号量超时返回 `429`。
2. **Trellis 门禁检查**：
   - 命令：`node .trellis/bin/cli.js diff-tests` 与 `node .trellis/bin/cli.js spec check`
   - 预期：无弱化测试断言，Spec 变更与本片 `治理变更` 声明一致。
3. **已知未自动测项**：
   - 阿里云 2C2G 生产环境连续运行 24 小时后的 WAL 文件体积与内存曲线（待全部切片验证后经你确认部署再观测）。

## 关键文件与接力
- **关键文件**：
  - `server/app/db/database.py`、`server/app/db/checkpoint.py`、`server/app/main.py`
  - `server/app/routers/photos.py`
  - `server/app/routers/travel.py`、`server/app/gateways/holiday.py`
  - `server/app/agent/graph.py`、`server/app/routers/assistant.py`、`server/app/agent/tools.py`
  - `server/tests/test_db_and_quota.py`、`server/tests/test_session_photos.py`、`server/tests/test_travel_and_assistant.py`
- **治理变更**：`.trellis/spec/server-contracts.md`（若确认去除无用的 `AsyncSqliteSaver`，同步更新第 37 行关于 `AsyncSqliteSaver` 的说明）
- **决策与理由**：
  - **去掉无用的 `AsyncSqliteSaver` checkpointer（推荐默认假设，待用户确认）**：源码与实机证实对话记忆 100% 走 `assistant_messages`，`_node_prepare_turn` 每轮重置图状态，挂载 `AsyncSqliteSaver` 仅产生每轮 30–50 行无效写入并在 15 分钟内撑出 4.1MB WAL；备选方案为保留 saver 并在每轮后删旧 checkpoint，但仍产生大量无用磁盘写入；未来若真引入 LangGraph `interrupt()` 跨请求恢复时再重新挂载。
  - **保留 Tab 3 `stream_live = (tool_choice == "none")` 与固定 4 工具（基于既有契约与测试核实，非待定分歧）**：`test_transitional_text_not_leaked_and_invalid_draft_json_rejected` 与 `test_react_budget_exhaustion_invalid_args_and_length_truncation` 明确锁定这两项产品与 KV 缓存不变量，因此本片通过 `: keepalive` 心跳、剩余预算透传、工具超时和并发地理编码提升稳定性与延迟，不破坏既有流式反泄漏契约。
  - **相册上传采用「只读预检 → 事务外写盘 → 短事务原子校验入库」**：既彻底消除 SQLite 全局写锁阻塞，又避免恶意超配额请求空写磁盘，也不存在临时幽灵 DB 记录。
- **下一步**：待用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start server-sqlite-streaming-and-timeouts` 进入编码实现（若继续用 `/swarm` + 氦，按 3 个互不重叠文件组并行派工：`db-storage`、`photos-travel`、`agent-stream` + `verifier`）。
