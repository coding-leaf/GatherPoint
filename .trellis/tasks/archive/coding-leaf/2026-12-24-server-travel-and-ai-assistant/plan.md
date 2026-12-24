# Plan: Slice 1C — Tab 1 出行、Tab 3 多模态 AI 助手与 OpenAPI 3.1.0 全量零漂移门禁（server-travel-and-ai-assistant）

## 本片目标与改动（仅 1 个可独立验证的最小闭环）

- **本片唯一闭环**：补全后端最后 **8 个操作 / 7 条路径模板**（Tab 1 `Travel` ×3 + Tab 3 `Assistant` ×5），落地纯内存 `multipart/form-data` 三层防溢盘阅后即焚管线、LangGraph `AsyncSqliteSaver` 独立 7 天记忆库 + 只读工具 + Human-in-the-Loop 草案卡 + SSE 流式核查，建立 Gate 1 全量 **24 路径 / 27 操作 OpenAPI 3.1.0 零漂移契约单测**，并顺带修复 Slice 1A/1B 遗留的 3 项小 Nit。
- **拟触达核心文件（11 个，测试文件单独豁免）**：
  1. `server/app/schemas/travel_ai.py`（严格对齐 OpenAPI 3.1.0 契约的全部 `Travel` & `Assistant` 枚举与 Pydantic v2 模型，零 `nullable:`）
  2. `server/app/gateways/holiday.py`（修复 Nit：将 `chinesecalendar` 英文节假日名映射为中文显示名）
  3. `server/app/gateways/qweather.py`（修复 Nit：移除已退役 403 `/v7/warning/now` 回退，专走实测 200 的 `/weatheralert/v1/current`）
  4. `server/app/services/planner.py`（修复 Nit：`_fetch_hub_group_poi_ids` 严格遵守 `persist_as_poi=False`，避免商圈 POI 写入 `cached_poi_profiles`）
  5. `server/app/routers/travel.py`（`GET /api/v1/travel/briefing`、`POST /api/v1/travel/commute`、`POST /api/v1/travel/nearby`；`X-Device-Id` 滑动窗口限流、`geohash5/6` 缓存、和风熔断返 `200` 过期缓存或 `null` 保调休胶囊正常返回）
  6. `server/app/agent/__init__.py`
  7. `server/app/agent/ephemeral_media.py`（绕过 Starlette `SpooledTemporaryFile`，通过 `request.stream()` + `python-multipart` 直读进内存 `bytearray`；`>4 MB` 立刻返 `413 IMAGE_TOO_LARGE`；JPEG/PNG/WebP 魔数校验否则 `415 UNSUPPORTED_MEDIA_TYPE`；`Semaphore(2)`；`finally` 清零释放、零 `/tmp` 落盘）
  8. `server/app/agent/tools.py`（LangGraph 严格只读工具集：天气/出行/高德真店查询、群聊截图草案提取、拍菜单 3 桶分析 + 外语直译 + 缺价 `"待核实"` + 服务员忌口卡摘要；严禁幻觉编店与直写业务库）
  9. `server/app/agent/graph.py`（LangGraph `StateGraph` + `AsyncSqliteSaver` 接入独立 `data/langgraph_checkpoints.db`；`Semaphore(3)`、`45s` 硬超时、SSE `AiStreamEvent` 9 变体推送、7 天设备隔离记忆、state 严禁存图片字节）
  10. `server/app/routers/assistant.py`（`POST /api/v1/ai/parse-chat-image` 不绑 `session_id` 防空局、`POST /api/v1/ai/chat/stream` `multipart/form-data` → SSE `text/event-stream`、`GET/DELETE /api/v1/ai/threads/{thread_id}`、`POST /api/v1/ai/menu/analyze` `SESSION`/`SOLO`）
  11. `server/app/main.py`（挂载 `travel` / `assistant` 路由并在 `lifespan` 初始化/关闭 `AssistantService`）
- **配套单测（豁免计数）**：`server/tests/test_travel_and_assistant.py`、`server/tests/test_openapi_contract.py`（Gate 1 全量 24 路径 / 27 操作零漂移验收）。
- **留待后续切片**：
  - Slice 2A（`web-two-state-h5`）：零构建免投票两态 H5（含 FastAPI 静态与 `/s/{share_code}` 挂载及端到端验证）；
  - Slice 2B+（`android-*` & `deploy-2c2g`）：Android 4 Tab 客户端与 2C2G Nginx/IP-SSL 部署模板。

---

## 共享接口冻结契约（Swarm 三位作者严格同频）

1. **`server/app/schemas/travel_ai.py`**：精确导出 OpenAPI 契约全部 `Travel` & `Assistant` 枚举与模型（特别确认 `CommuteMode`, `NearbyAnchorType`, `NearbyCategory`, `MenuAnalyzeMode`, `MenuBucket`, `AiStreamEventType`, `TravelBriefingResponse`, `TravelCommuteRequest`, `TravelCommuteResponse`, `TravelNearbyRequest`, `TravelNearbyResponse`, `ParseChatImageResponse`, `AiStreamEvent`, `AssistantThreadResponse`, `AssistantThreadDeleteResponse`, `MenuAnalyzeResponse`, `WaiterCardSummary` 与契约属性名/`required`/可空 100% 一致）。
2. **`server/app/agent/ephemeral_media.py`**：导出 `EphemeralMultipartResult`（`fields: dict[str, str]`, `image_bytes: bytearray | None`, `image_mime: str | None`, `image_filename: str | None`, `clear()`）与 `async def parse_ephemeral_multipart(request: Request, *, require_image: bool, max_image_bytes: int = 4 * 1024 * 1024) -> EphemeralMultipartResult`（严格绕过 Starlette `UploadFile` / `SpooledTemporaryFile`，超限抛 `413 IMAGE_TOO_LARGE`，非图魔数抛 `415 UNSUPPORTED_MEDIA_TYPE`）。
3. **`server/app/agent/graph.py`**：导出 `AssistantService(settings, db, checkpoint_store, amap, qweather, deepseek)`（挂于 `app.state.assistant_service`，提供 `init()` / `close()`、`parse_chat_image(...)`、`analyze_menu(...)`、`stream_chat(...)`、`get_thread(thread_id, device_id)`、`delete_thread(thread_id, device_id)`）。
4. **Swarm 并行分工（全氦模型 `gemini-helium-high`，零重叠）**：
   - `travel-schemas-author`：`server/app/schemas/travel_ai.py`、`server/app/gateways/holiday.py`、`server/app/gateways/qweather.py`、`server/app/services/planner.py`、`server/app/routers/travel.py`
   - `agent-assistant-author`：`server/app/agent/__init__.py`、`server/app/agent/ephemeral_media.py`、`server/app/agent/tools.py`、`server/app/agent/graph.py`、`server/app/routers/assistant.py`
   - `contract-gate-author`：`server/app/main.py`、`server/tests/test_travel_and_assistant.py`、`server/tests/test_openapi_contract.py`
   - `verifier-1c`（只读 `tlx-verify`）：跑全量 `pytest`（含 OpenAPI 全量 24/27 零漂移）、零 `/tmp` 落盘审计、`spec check` 与 `diff-tests`。

---

## 不动区与风险

- **不动区**：`docs/prd.md`、`docs/architecture.md`、`docs/api-contract.yaml`、`AGENTS.md`、`server/app/db/*`、`server/app/schemas/foundation.py`、`server/app/schemas/party.py`、`server/app/routers/{sessions,participants,public,planning}.py`、`.local-secrets/`。
- **风险与缓解**：OpenAPI 路由自动生成对 `multipart/form-data`（手工读 `request.stream()`）若不声明 `openapi_extra`，FastAPI 不会自动在 `app.openapi()` 里产出 `requestBody.content['multipart/form-data']`——因此在 `assistant.py` 的 3 个上传端点中通过 `openapi_extra` 精确声明与 `docs/api-contract.yaml` 一致的 `multipart/form-data` `requestBody`（且对 `chat/stream` 声明 `text/event-stream` 200 响应），确保运行时零落盘与 OpenAPI 零漂移双全！

---

## 验证方式

1. 全量服务端单测：`server\.venv\Scripts\pytest.exe server\tests -v`（覆盖全部 24 路径 / 27 操作 OpenAPI 3.1.0 零漂移门禁 + 3 MB 上传零 `/tmp` 落盘 + `413`/`415` + SSE 流式 + 7 天设备隔离 + 拍菜单 + 出行熔断降级）。
2. 独立只读 `tlx-verify` + `node .trellis/bin/cli.js spec check` + `node .trellis/bin/cli.js diff-tests`。

---

## 关键文件与接力

- **关键文件**：`server/app/schemas/travel_ai.py`、`server/app/routers/travel.py`、`server/app/agent/ephemeral_media.py`、`server/app/agent/tools.py`、`server/app/agent/graph.py`、`server/app/routers/assistant.py`、`server/app/main.py`
- **决策与理由**：通过 `request.stream()` + `python-multipart` 彻底绕过 `SpooledTemporaryFile` 落盘暗坑，并以 `openapi_extra` 保持 `app.openapi()` 与 `docs/api-contract.yaml` 100% 一致；本片完成后整个 Slice 1 后端 27 操作全面收口，即可进入 Slice 2A 两态 H5 与 Android 客户端。
- **下一步**：启动 `task start server-travel-and-ai-assistant`，拉起 3 个氦模型作者并行编码，验收提交归档后推进 Slice 2A（`web-two-state-h5`）。
