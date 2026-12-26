# Plan: v230-session-shared-cloud-album

## 本片目标与改动（一个可独立验收的结果）
作为 v2.3.0 的收官切片 **Slice C2（基于 `session_id / share_code` 的局内共享云相册 + 免装 H5 态 2 看合照 + PRD v2.3.0 定稿同步）**，采用对抗审查选定的硬化方案，真正实现「团长端主动上传 → 2C2G 自有服务器安全持久化 → 同伴免装 H5 定案/回顾页实时共赏」的跨端合照闭环：

1. **服务端 2C2G 安全持久化存储与 3 条共享相册接口（OpenAPI `25/28` → `28 paths / 31 ops`）**
   - **SQLite 第 13 张表 `session_photos`**：在 `server/app/db/database.py` 新增 `session_photos(photo_id PK, session_id FK ON DELETE CASCADE, photo_token UNIQUE, file_name, mime_type, size_bytes, caption, created_at)` 与索引，同步更新 `EXPECTED_BUSINESS_TABLES`（13 张表）与 `test_db_and_quota.py`。
   - **落盘目录与硬防护**：新增配置 `session_photo_dir = "data/session_photos"`（经 `_resolve_server_path()` 严格锚定至 `/opt/gatherpoint/server/data/` 下，满足 `systemd ProtectSystem=strict` 与 `ReadWritePaths`）、`session_photo_max_bytes = 2MB`、`session_photo_max_per_session = 6`、`session_photo_total_quota_bytes = 200MB`（2C2G 防爆盘硬熔断）。
   - **安全与非阻塞实现**：新增独立路由模块 `server/app/routers/photos.py`（挂载到 `main.py`）：
     - `POST /api/v1/sessions/{session_id}/photos`（`operationId: uploadSessionPhoto`，强制 `X-Organizer-Token` 校验）：复用 `parse_ephemeral_multipart` 流式读入 + `detect_image_mime` 魔数校验（仅 JPEG/PNG/WebP），检查单局 ≤ 6 张与全局 200MB 磁盘上限，生成 256-bit `secrets.token_urlsafe(32)` 随机 `photo_token` 与 UUID 文件名（防路径穿越 `resolve().is_relative_to(...)`），经 `asyncio.to_thread` 异步落盘避免阻塞单 Worker 事件循环；返回 `SessionPhotoItem`（`url` 为相对路径 `/api/v1/public/photos/{photo_token}`，换服务器 IP 永不死链）。
     - `DELETE /api/v1/sessions/{session_id}/photos/{photo_id}`（`operationId: deleteSessionPhoto`，强制 `X-Organizer-Token`）：删库并异步删除磁盘文件，实现原链接立即 404 吊销。
     - `GET /api/v1/public/photos/{photo_token}`（`operationId: getSharedSessionPhoto`，正则校验 `^[A-Za-z0-9_-]{32,64}$`）：无需额外请求头（零改 Coil 且支持 H5 直接 `<img>`），返回真实 MIME、`X-Content-Type-Options: nosniff`、`Content-Disposition: inline`、`Cache-Control: private, max-age=86400`；若已删除返回 404，若所属聚会已超 7 天有效期返回 410。
   - **会话详情与 H5 态 2 顺带透出**：`PublicSessionResponse` 与 `SessionDetailResponse` 增加默认空列表字段 `shared_photos: list[SessionPhotoItem] = Field(default_factory=list)`（零额外请求即可展示合照）。
   - **部署配置同步**：`deploy/nginx-gatherpoint.conf` 新增 `location ~ ^/api/v1/sessions/[^/]+/photos$` 显式放行 `client_max_body_size 3m;` 与限流。

2. **免装 H5 态 2（定案/结束回顾页）新增「本场聚会合照」共享画廊**
   - 在 `web/js/result.js` 与 `web/css/styles.css` 中，当 `session.shared_photos` 非空时，于 State 2（`CONFIRMED` 与 `COMPLETED` 只读回顾态）渲染暖石白风格的共享合照横滑/网格卡片（仅接受以 `/api/v1/public/photos/` 开头的安全相对路径，纯 DOM 节点构建无 `innerHTML`），支持点击查看大图，同伴无需装 App 即可直接浏览与保存聚会合照。

3. **Android 端「同步到本局云相册」上传与状态联动**
   - `ApiModels.kt` & `GatherPointApi.kt` 新增 `SessionPhotoItem`、`SessionPhotoDeleteResponse`、`uploadSessionPhoto` 与 `deleteSessionPhoto`，并在 `SessionDetailResponse` 增加可选 `sharedPhotos: List<SessionPhotoItem> = emptyList()`。
   - 在 `FootprintScreen.kt` 新增轻巧同步入口（仅对关联真实 `LocalSessionEntity` 具备 `organizerToken` 且含本机合照的足迹展示「同步至共享相册」按钮）：自动将经 `LocalFootprintPhotoStore` 纠偏去 GPS EXIF 后的本地 JPEG 压缩文件（≤ 2MB）上传至本局云相册，并把返回的相对路径（经 `container.resolveReachableUrl` 动态拼接渲染）回显提示“同伴打开聚会链接即可查看”。

4. **全量契约、测试与 PRD v2.3.0 收官同步**
   - 同步更新 `docs/api-contract.yaml`（OpenAPI 3.1.0，零 `nullable:`，`28 paths / 31 ops`）、`server/tests/test_openapi_contract.py`（`28 / 31`）、`server/tests/test_web_h5.py`（`28 / 31` + H5 共享相册渲染断言）、`server/tests/test_db_and_quota.py`（13 张表）与新增 `server/tests/test_session_photos.py`（覆盖鉴权、魔数拒绝、单局 6 张上限、全局磁盘配额 503 熔断、删除即 404 吊销、7 天过期 410、H5 响应含 `shared_photos`）；
   - 同步更新 `docs/prd.md` 至 **v2.3.0**（纳入 Slice A/B1/B2/C1/C2 全部新功能，并清晰界定三层图片架构：① AI 临时识图纯内存阅后即焚不落盘；② 个人手账默认本机 EXIF 纠偏沙盒；③ 团长主动上传的 `share_code` 局内共享云相册）。

- **留待后续切片**：无（本片为 v2.3.0 完整收官片）。

## 不动区与风险
- **本片不动区**：
  - 严禁修改 `server/app/agent/ephemeral_media.py` 零落盘保证（Tab 3 聊天截图/拍菜单保持纯内存阅后即焚）；
  - 不改动 Android Room `version = 2` 表结构、不改动 `GatherPointApp.kt`（零改 Coil）、不改动 `NativeHelpers.kt` / `AppContainer.kt` / `abiFilters`；
  - 不做无登录全局跨机同步或 `X-Device-Id` 个人网盘（严格绑定 `session_id / share_code` 与 `X-Organizer-Token`）。
- **已知风险与规避**：
  - 多处测试门禁强绑定表数与 OpenAPI 路径/操作数（`test_db_and_quota.py`、`test_openapi_contract.py`、`test_web_h5.py`）→ 统一同步更新并全量实跑 `pytest` 验证；
  - 客户端同步多张合照时须防重复上传同一张本地图（按本地上传记录或上限 6 张校验，并仅传有效存在文件）。

## 验证方式
1. **服务端全量单测 + OpenAPI Gate 1 零漂移（必跑全绿）**：
   - `server\.venv\Scripts\pytest.exe server\tests -v`
   - 预期：新增 `test_session_photos.py` 与全部既有测试（50+ 项）全绿，验证 13 张表、OpenAPI `28 paths / 31 ops` 零漂移、单局 6 张上限、全局磁盘配额熔断、删除 404 吊销、`nosniff` 响应头与 H5 `shared_photos` 输出。
2. **Android 单元测试 + Debug 全量编译（必跑全绿）**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest :app:assembleDebug --no-daemon`
   - 预期：新增 DTO/相对路径解析与同步上限单测及既有全部单测通过，Debug APK 编译成功。
3. **治理与回归守门**：
   - `node .trellis/bin/cli.js spec ack .trellis/spec/server-contracts.md`、`node .trellis/bin/cli.js diff-tests` 与 `node .trellis/bin/cli.js spec check --strict` 全绿。
4. **已知未自动测项（待真机/模拟器快速点检）**：
   - 真机在足迹卡片点「同步至共享相册」，并用系统浏览器打开同局 `/s/{share_code}` 核对 H5 态 2 合照画廊渲染与点击查看大图。

## 关键文件与接力
- **关键文件**：
  - `server/app/config.py`、`server/app/db/database.py`、`server/app/schemas/party.py`、`server/app/routers/photos.py`（新建）、`server/app/routers/public.py`、`server/app/routers/sessions.py`、`server/app/main.py`
  - `deploy/nginx-gatherpoint.conf`、`docs/api-contract.yaml`、`docs/prd.md`
  - `web/js/result.js`、`web/css/styles.css`
  - `server/tests/test_session_photos.py`（新建）、`server/tests/test_db_and_quota.py`、`server/tests/test_openapi_contract.py`、`server/tests/test_web_h5.py`
  - `android/app/src/main/java/com/gatherpoint/mvp/core/network/ApiModels.kt`、`GatherPointApi.kt`、`feature/footprint/FootprintScreen.kt`
  - `android/app/src/test/java/com/gatherpoint/mvp/DecisionChartsAndRecapTest.kt`（补齐共享相册相对路径与上传约束单测）
- **治理变更**：`.trellis/spec/server-contracts.md`（同步 OpenAPI 计数至 `28 paths / 31 ops` 并记录 `session_photos` 磁盘熔断、256-bit Token 相对路径读取与 404/410 吊销契约）
- **决策与理由**：
  - **选「共享云相册挂 `session_id / share_code` + 写验 `X-Organizer-Token` + 读走 256-bit 高熵 Token 相对路径」弃「挂 `X-Device-Id` 宣称重装可读」**：既避免 `allowBackup=false` 与 Coil 无头 401 死锁，又天然支持同伴免装 H5 态 2 看聚会合照与切服务器 IP 不死链。重评前提：未来引入正式账号登录体系后再做跨机个人云足迹同步。
- **下一步**：用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start v230-session-shared-cloud-album` 进入编码实现（也可在新会话中运行 `node .trellis/bin/cli.js task use v230-session-shared-cloud-album` 接力）。
