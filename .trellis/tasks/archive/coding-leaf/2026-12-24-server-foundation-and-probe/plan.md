# Plan: Slice 1A — 服务端底座、双 SQLite、3 账号网关与真实 API 体检（server-foundation-and-probe）

## 本片目标与改动（仅 1 个可独立验证的最小闭环）

- **本片唯一闭环**：搭建 `server/` 最小可运行闭环——Python 3.11 虚拟环境、配置管理、双 SQLite（业务 12 表 + 独立 7 天 AI 记忆库）、3 账号官方外部网关（高德 `≤2.0 QPS` / 和风全端点共享熔断桶 / `deepseek-flash` 文本+原生视觉）+ 本地 `chinesecalendar` 2026 调休、FastAPI 主入口（`GET /health` 与 `POST /api/v1/geo/search`），以及实网体检脚本 `server/scripts/probe_apis.py`，用真实密钥跑通外部 API 联调与单测，为 Slice 1B/1C 业务路由提供零猜测的实证底座。
- **拟触达核心文件（11 个，测试文件单独豁免）**：
  1. `server/requirements.txt`（锁定依赖：fastapi、uvicorn、aiosqlite、httpx、pydantic-settings、chinesecalendar、langgraph、langgraph-checkpoint-sqlite、pyyaml、pytest、pytest-asyncio）
  2. `server/app/config.py`（读取环境变量与 `server/.env`，管理全部配额阈值与缓存 TTL）
  3. `server/app/db/database.py`（业务库 12 张表精确 DDL、WAL、`BEGIN IMMEDIATE`、日/月原子配额熔断 `api_quota_usage`、纯 Python Geohash5/6 编码与内存 `singleflight` 锁）
  4. `server/app/db/checkpoint.py`（独立 `langgraph_checkpoints.db` WAL 初始化、`cache_size=-4000`、`auto_vacuum=INCREMENTAL`、`assistant_threads` 表及 7 天 TTL 清理与设备隔离操作）
  5. `server/app/gateways/amap.py`（`≤2.0 QPS` 令牌桶、`/v5/place/text` & `/v5/place/around`、`/v3/distance` 仅 `type=1/3`、`/v3/direction/transit/integrated`、骑行路径、静态地图 URL、`geo_search_cache`/`commute_cache`/`nearby_cache`/`hub_grid_cache` 与过期真缓存回显）
  6. `server/app/gateways/qweather.py`（专属 `QWEATHER_API_HOST` + `X-QW-Api-Key` + gzip、全端点共桶 45,000/月・1,800/日硬熔断、`/v7/weather/now|24h|72h|7d` + `/weatheralert/v1` + `/v7/minutely/5m` + `/v7/indices/1d`、分级 `weather_cache` 与过期真缓存回显）
  7. `server/app/gateways/deepseek.py`（OpenAI 兼容异步客户端、`LLM_MODEL=deepseek-flash` 文本 + 原生视觉 `image_url` base64 瞬时调用、纯空格输出防御、日软上限与结构化降级）
  8. `server/app/gateways/holiday.py`（本地 `chinesecalendar` 2026 调休/节假日胶囊，0 外部配额，`HOLIDAY_DATA_UNAVAILABLE` 降级）
  9. `server/app/schemas/foundation.py`（严格对齐 OpenAPI 3.1.0 的公共枚举、`ErrorResponse`、`HealthResponse`、`QuotaStatusItem`、`Gcj02Point`、`CacheMeta`、`GeoSearchRequest/Response`）
  10. `server/app/main.py`（FastAPI `lifespan` 初始化双库 + 僵尸 Job 清理、`X-Request-Id`、统一错误信封、`GET /health`、`POST /api/v1/geo/search`）
  11. `server/scripts/probe_apis.py`（实网体检脚本：验证高德 `/v5/place/text` vs `/v3/place/text`、`/v5/place/around`、`/v3/distance`、公交、骑行、静态图，和风全套端点，`deepseek-flash` 文本 + 原生视觉图片理解，以及 `chinesecalendar`）
- **配套单测（豁免计数）**：`server/tests/test_db_and_quota.py`、`server/tests/test_gateways_and_health.py`。
- **留待后续切片**：
  - Slice 1B（`server-party-and-public-h5-api`）：Tab 2 聚会/成员/规划/换店/续摊与免投票两态 H5 全部 17 个操作 + 12h 懒结束；
  - Slice 1C（`server-travel-and-ai-assistant`）：Tab 1 出行 3 端点 + Tab 3 多模态 SSE/拍菜单/线程记忆 5 操作 + 纯内存阅后即焚中间件 + OpenAPI 3.1.0 全量零漂移门禁测试；
  - Slice 2A（`web-two-state-h5`）：零构建免投票两态 H5；
  - Slice 2B+（`android-*` & `deploy-2c2g`）：Android 4 Tab 原生客户端与 2C2G 部署模板。

---

## 共享接口冻结契约（Swarm 三位作者严格同频）

1. **`server/app/config.py`**：导出 `Settings` 与 `get_settings() -> Settings`；加载 `server/.env`（可通过环境变量覆盖），关键字段：`amap_web_key`, `amap_qps_limit=2.0`, `amap_search_monthly_limit=4500`, `amap_search_daily_limit=200`, `amap_lbs_monthly_limit=120000`, `amap_lbs_daily_limit=5000`, `qweather_api_host`, `qweather_api_key`, `qweather_monthly_limit=45000`, `qweather_daily_limit=1800`, `llm_base_url`, `llm_api_key`, `llm_model="deepseek-flash"`, `llm_chat_daily_limit=500`, `llm_vision_daily_limit=100`, `public_base_url`, `db_path="server/data/gatherpoint.db"`, `checkpoint_db_path="server/data/langgraph_checkpoints.db"`, `poi_cache_days=7`, `ai_tag_cache_days=30`, `thread_ttl_days=7`, `host="0.0.0.0"`, `port=8000`。
2. **`server/app/db/database.py`**：导出 `Database(db_path: str)`，方法：`async init_db()`, `async close()`, `async connection()` / `async immediate_transaction()`, `async sweep_zombie_jobs() -> int`, `async check_and_increment_quota(provider, bucket, daily_limit, monthly_limit) -> QuotaCheckResult`, `async get_quota_snapshot() -> list[dict]`, `async get_cache(table, key, allow_stale=False)`, `async set_cache(...)`；导出纯 Python `encode_geohash(lat: float, lng: float, precision: int) -> str` 与 `SingleFlight`。
3. **`server/app/db/checkpoint.py`**：导出 `CheckpointStore(db_path: str)`，方法：`async init_db()`, `async close()`, `async purge_expired_threads(ttl_days: int = 7) -> int`, `async upsert_thread(thread_id, device_id, session_id=None, title="新对话")`, `async get_thread_for_device(thread_id, device_id) -> dict | None`, `async delete_thread_for_device(thread_id, device_id) -> bool`。
4. **Swarm 并行分工（全氦模型 `gemini-helium-high`，互不重叠）**：
   - `db-foundation-author`：`server/requirements.txt`、`server/.env.example`、`server/app/config.py`、`server/app/db/database.py`、`server/app/db/checkpoint.py`、`server/tests/test_db_and_quota.py` + 初始化 `server/.venv` 与复制 `.local-secrets/server.env` → `server/.env`（严禁打印密钥）。
   - `gateways-author`：`server/app/gateways/{amap,qweather,deepseek,holiday}.py`、`server/scripts/probe_apis.py`。
   - `api-app-author`：`server/app/schemas/foundation.py`、`server/app/main.py`、`server/tests/test_gateways_and_health.py`。
   - `verifier`（只读 `tlx-verify`）：待三者完工后独立实跑 `pytest`、`probe_apis.py`、`spec check` 与不变量审计。

---

## 不动区与风险

- **不动区**：`docs/prd.md`、`docs/architecture.md`、`docs/api-contract.yaml`、`docs/ui-spec.md`、`.stitch/DESIGN.md`、`AGENTS.md`、`.local-secrets/`、`docs/api-setup-guide.md`、`docs/feasibility-report.md`（仅作只读对照）。
- **风险与缓解**：
  - 真实 API 体检需消耗极少量额度（高德搜索约 3–4 次、和风约 5 次、DeepSeek 2 次），通过 `probe_apis.py` 单次定额探测严格控制配额；严禁在任何日志/输出/提交中打印真实密钥。
  - 若实测发现和风部分端点（如 `/weatheralert/v1` 或 `/v7/minutely/5m`）或高德 `/v5/place/text` 返回特殊状态码/字段结构，第一时间记录真实响应结构并在 Slice 1A 网关层完成精准兼容。

---

## 验证方式

1. 服务端单测：`server\.venv\Scripts\pytest.exe server\tests -v`（全部通过：12 表 DDL 校验、WAL/外键、`api_quota_usage` 日/月硬熔断、过期缓存回显、Geohash5/6 精度、7 天 Checkpoint TTL 清理与设备隔离、`/health` 与 `/api/v1/geo/search` 鉴权与缓存命中）。
2. 真实 API 体检：`server\.venv\Scripts\python.exe server\scripts\probe_apis.py`（实测高德、和风、`deepseek-flash` 文本+视觉、`chinesecalendar` 全量连通性并输出字段覆盖率）。
3. 独立只读 `tlx-verify` + `node .trellis/bin/cli.js spec check` + `node .trellis/bin/cli.js diff-tests`。

---

## 关键文件与接力

- **关键文件**：`server/app/config.py`、`server/app/db/database.py`、`server/app/db/checkpoint.py`、`server/app/gateways/amap.py`、`server/app/gateways/qweather.py`、`server/app/gateways/deepseek.py`、`server/app/main.py`、`server/scripts/probe_apis.py`
- **决策与理由**：将 Slice 1 拆为 1A（底座+实网体检）→ 1B（聚会与两态 H5 核心 API）→ 1C（Tab 1 出行 + Tab 3 多模态 AI + OpenAPI 零漂移总门禁），每片 ≤ 11 个核心文件且 1A 优先用真实密钥跑通 `probe_apis.py`，把外部 API 实测事实前置到所有业务路由之前。
- **下一步**：启动 `task start server-foundation-and-probe`，拉起全氦 Swarm 并行完成 Slice 1A、跑通 `pytest` 与 `probe_apis.py`、通过 `tlx-verify` 后本地提交并归档，继续推进 Slice 1B。
