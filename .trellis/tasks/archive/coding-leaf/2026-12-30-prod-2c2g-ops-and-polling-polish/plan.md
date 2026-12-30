# Plan: prod-2c2g-ops-and-polling-polish

## 本片目标与改动（一个可独立验收的结果）

**独立验收结果**：完成 2C2G 线上部署配置调优、高德/和风配额防浪费与 `SingleFlight` 取消隔离、`after-party` 框选与 `swap` 计数口径修复、相册流式输出、高频轮询 `ETag/304` 省流以及输入校验/防刷卫生加固；全链路保持 OpenAPI 28 paths / 31 ops（v2.3.0）零漂移、不引入新第三方依赖、不改 Android 代码。

```mermaid
flowchart LR
    OPS["deploy/<br/>systemd graceful-shutdown/限流/无重复访问日志<br/>nginx keepalive/static直出/限流区缩容省32MB"]
    GW["网关与出行<br/>SingleFlight取消隔离 · Amap前台优先与延迟扣额<br/>QWeather去city键+陈旧上限 · /commute并发+去prefer键"]
    PLAN["方案后链路与相册<br/>after-party地理框选+NO_ALCOHOL<br/>swap计数对齐 · FileResponse流式吐图"]
    POLL["轮询省流与输入卫生<br/>sessions/public/jobs弱ETag 304<br/>strip_whitespace + 列表长度上限 + IP限流"]
```

### 预期行为与验收通过条件
1. **2C2G 仓库部署模板调优（本地配置，暂不远程部署）**（[gatherpoint.service](file:///d:/code/Workspace/AndroidProjectEND/workspace/deploy/gatherpoint.service)、[nginx-gatherpoint.conf](file:///d:/code/Workspace/AndroidProjectEND/workspace/deploy/nginx-gatherpoint.conf)）：
   - `deploy/gatherpoint.service`：Uvicorn 启动参数补 `--timeout-graceful-shutdown 12 --proxy-headers --forwarded-allow-ips=127.0.0.1 --limit-concurrency 64 --no-access-log`，补 `LimitNOFILE=4096`，将资源护栏对齐当前共机 2C2G 实机值 `MemoryHigh=350M` / `MemoryMax=450M`（附注独占机可放宽）。
   - `deploy/nginx-gatherpoint.conf`：新增 `upstream gatherpoint_backend { server 127.0.0.1:8000; keepalive 16; }`，所有反向代理复用 `proxy_http_version 1.1; proxy_set_header Connection "";`；4 个 `limit_req_zone` 由 `10m` 缩为 `2m`（节省 ~32MB 共享内存）；`/static/` 改 Nginx 直出（`alias /opt/gatherpoint/web/;`）；补齐 `location /join/` 对齐 `/s/`；启用 `gzip on`（覆盖 JSON/JS/CSS）并在 `/api/v1/ai/chat/stream` 显式加 `gzip off;`。
2. **高德 / 和风配额保护、`SingleFlight` 取消隔离与 `/travel/commute` 优化**（[database.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/db/database.py)、[amap.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/gateways/amap.py)、[qweather.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/gateways/qweather.py)、[travel.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/routers/travel.py)）：
   - `SingleFlight.do()` 改用独立 `asyncio.Task` + `asyncio.shield` 共享，单调用者取消不再把 `CancelledError` 传播给其余合并等待者；
   - `amap.py`：校验 `amap_web_key` 并等待令牌桶后再扣配额（避免未配置 Key 或排队取消白烧 5,000/月搜索额度）；`AsyncTokenBucket` 支持前台交互优先（搜地点/出行交互不被动卡在后台方案生成队列后）；`search_around` 补齐过期缓存兜底（stale fallback）；
   - `qweather.py`：`_cache_key` 去掉冗余 `city` 文本（按 `endpoint_kind:gh5:window_key` 统一命中同一地理格），`allow_stale=True` 增加陈旧上限（分钟级/预警 `2h`，实况/指数/逐小时 `24h`），对未知城市名加 `1h` 负缓存防止重复烧额度；
   - `travel.py`：`POST /api/v1/travel/commute` 缓存键移除 `prefer_mode`（缓存 4 路原始选项、切换偏好纯本地重排 0 次外部调用），4 路高德调用包入 `SingleFlight` 并用 `asyncio.gather` 并发执行；应用层 `_SlidingWindowRateLimiter` 结合 `(client_ip, device_id)` 防随机伪造 `X-Device-Id` 绕过限流。
3. **相册流式输出、`after-party` 框选与 `swap` 计数口径对齐**（[photos.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/routers/photos.py)、[planner.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/services/planner.py)、[database.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/db/database.py)）：
   - `photos.py`：`GET /api/v1/public/photos/{photo_token}` 改用 Starlette `FileResponse` 分块流式返回（避免 2MB 整块读入 Python 内存，保留 `nosniff` / `inline` / `Cache-Control: private, max-age=86400` 头）；
   - `planner.py` + `database.py`：新增 `idx_poi_city_group_geo ON cached_poi_profiles(city, category_group, gcj02_lat, gcj02_lng)`；`get_after_party_suggestions` 改为经纬度框选（`±0.01°` 或同 `indoor_cpid`）而非全城 `SELECT *`，并加载活跃成员忌口在存在 `NO_ALCOHOL` 时过滤酒吧类门店；
   - `planner.py`：`_build_plan_model_from_maps` 的 `dining_swap_remaining` / `after_swap_remaining` 复用与 `swap_plan_poi` 一致的步行距离与预算口径，确保 `SwapPlanResponse.remaining_candidates_count` 与 `plan.*_swap_remaining` 一致。
4. **高频轮询 `ETag/304` 省流与输入校验卫生加固**（[sessions.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/routers/sessions.py)、[public.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/routers/public.py)、[planning.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/routers/planning.py)、[assistant.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/routers/assistant.py)、[party.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/schemas/party.py)、[travel_ai.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/schemas/travel_ai.py)、[foundation.py](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/app/schemas/foundation.py)）：
   - `GET /api/v1/sessions/{id}`、`GET /api/v1/public/sessions/{code}`、`GET /api/v1/sessions/{id}/jobs/{job_id}` 输出弱 `ETag`，客户端携带匹配 `If-None-Match` 时直接返回 `304 Not Modified`（`200` 响应结构不变，不影响既有客户端）；
   - Pydantic 必填文本字段（`nickname`、`origin_name`、`title`、`city`、`keyword` 等）加 `strip_whitespace=True` 拦截纯空格入库（返回 `422`）；限制 `FootprintRecapRequest.participant_names` 单项长度 `≤24`、`SwapPlanRequest.exclude_poi_ids` 列表 `≤100` 且单项 `≤64`；`GET /api/v1/ai/threads/{thread_id}` 仅返回最近 60 条消息。

- **留待后续切片**：无（本片为既定三切片的最后一片；三片全部验收归档后，由你决定是否统一提交并部署到阿里云）。

## 不动区与风险
- **不动区**：
  - OpenAPI 28 paths / 31 ops（v2.3.0）零漂移；不改 Android 客户端代码；
  - **不引入 `Pillow` 等新第三方依赖**（Android 端 `EphemeralImageEncoder` 与 `LocalFootprintPhotoStore` 已做端侧缩放与 EXIF 剥离）；
  - 保留 `travel.py` 与 `amap.py` 既有的 `city.strip()` 缓存键规范（符合 `server-contracts.md`）；
  - 本片仅更新仓内 `deploy/` 配置模板，**不远程改动阿里云服务器或执行 `git push`**。
- **潜在风险与缓解**：
  - Pydantic 启用 `strip_whitespace=True` 后，全空白字符串将严格触发 `422`；需复核全部既有单测确保没有依赖纯空格通过校验的用例；
  - `FileResponse` 返回相册时需确认响应头与现有 `test_session_photos.py` 断言完全一致（`content-type`、`x-content-type-options: nosniff`、`content-disposition: inline`、`cache-control`）；
  - `ETag` 计算必须涵盖所有影响响应体的状态字段（如 `updated_at`、`planning_version`、最新打卡/相册/任务更新时间），避免误返 `304` 导致旧数据。

## 验证方式
1. **服务端全量行为级测试**：
   - 命令：`server\.venv\Scripts\pytest.exe server\tests -v`
   - 预期：全绿（含 `test_openapi_contract.py` 28 paths / 31 ops 零漂移）。新增行为级断言覆盖：
     - `test_db_and_quota.py`：`SingleFlight` 首调用者取消时其余合并等待者正常拿到结果；
     - `test_gateways_and_health.py`：Amap 未配置 Key/取消排队不扣配额、前台优先通道、`search_around` 过期兜底；QWeather 同坐标不同 `city` 文本共享缓存、陈旧上限生效、未知城市负缓存；
     - `test_planner_invariants.py`：`after-party` 经纬度框选不扫远郊且 `NO_ALCOHOL` 过滤酒吧；`swap` 前后 `plan.*_swap_remaining` 与 `remaining_candidates_count` 一致；
     - `test_party_and_h5_api.py`：`GET /sessions/{id}`、`GET /public/sessions/{code}`、`GET /jobs/{job_id}` 的 `ETag` + `If-None-Match` 命中 `304` 且状态变更后 `ETag` 变化返回 `200`；纯空格 `nickname`/`title`/`origin_name` 返回 `422`；
     - `test_travel_and_assistant.py`：`/travel/commute` 切换 `prefer_mode` 命中同一缓存（0 次额外高德调用）且 4 路并发；`GET /threads/{id}` 截断至最近 60 条；IP 限流防换 `X-Device-Id` 绕过；
     - `test_session_photos.py`：`FileResponse` 返回正确二进制内容与安全响应头。
2. **Trellis 门禁检查**：
   - 命令：`node .trellis/bin/cli.js diff-tests` 与 `node .trellis/bin/cli.js spec check`
   - 预期：无弱化测试断言，Spec 变更与 `治理变更` 对齐。
3. **已知未自动测项**：
   - `deploy/nginx-gatherpoint.conf` 在真实 Nginx 中的 `nginx -t` 语法验证与 `deploy/gatherpoint.service` 在阿里云实机重载验证（待你确认部署时在阿里云执行）。

## 关键文件与接力
- **关键文件**：
  - `deploy/gatherpoint.service`、`deploy/nginx-gatherpoint.conf`
  - `server/app/db/database.py`、`server/app/gateways/amap.py`、`server/app/gateways/qweather.py`
  - `server/app/services/planner.py`、`server/app/routers/photos.py`、`server/app/routers/travel.py`
  - `server/app/routers/sessions.py`、`server/app/routers/public.py`、`server/app/routers/planning.py`、`server/app/routers/assistant.py`
  - `server/app/schemas/party.py`、`server/app/schemas/travel_ai.py`、`server/app/schemas/foundation.py`
  - `server/tests/test_db_and_quota.py`、`server/tests/test_gateways_and_health.py`、`server/tests/test_planner_invariants.py`、`server/tests/test_party_and_h5_api.py`、`server/tests/test_travel_and_assistant.py`、`server/tests/test_session_photos.py`
- **治理变更**：`.trellis/spec/server-contracts.md`（若需同步补充 QWeather 去 `city` 键与相册 `FileResponse`/轮询 `ETag` 约定，本片列入治理白名单）
- **决策与理由**：
  - **不引入 `Pillow` 服务端图片缩放依赖（推荐默认假设，待用户确认）**：Android 客户端已在 `EphemeralImageEncoder` 与 `LocalFootprintPhotoStore` 完成压缩纠偏与 EXIF 剥离；本片不新增原生 C 扩展依赖以维持部署零风险与遵循“不引入额外框架”原则；若未来需面向非 Android 第三方客户端做服务端强制压缩再单列任务引入。
  - **仅改仓内 `deploy/` 模板，暂不远程部署阿里云**（已按用户指示锁定）：待三片全部验收通过后再统一决策部署。
  - **保留 `amap.py`/`travel.py` 的 `city.strip()` 缓存键，仅去掉 `qweather.py` 的 `city` 键与 `/commute` 的 `prefer_mode` 键**：遵循 `server-contracts.md` 城市缓存规范，同时消除和风同坐标跨城市别名穿透与通勤切偏好重复查高德。
- **下一步**：待用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start prod-2c2g-ops-and-polling-polish` 进入编码实现（继续使用 `/swarm` + 氦，按 3 个互不重叠文件组并行派工：`ops-gateways`、`planner-photos`、`polling-schemas` + `verifier-s3`）。
