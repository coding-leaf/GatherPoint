# Plan: v230-charts-recap-sandbox-photos

## 本片目标与改动（一个可独立验收的结果）
作为对抗审查拆分后的 **Slice C1（算法可视化 + Tab 4 探索徽章 + 足迹 AI 复盘文案 + 本机合照沙盒持久化与 EXIF 纠偏）**，零风险交付答辩最具观感的可视化与 AI 全闭环（事前建局 → 事中参谋/拍菜单 → 事后足迹复盘），同时修补本机相册 `content://` 易失效与竖拍旋转隐患，为下片 Slice C2「基于 `share_code` 的局内共享云相册」打好端侧图片纠偏与压缩地基：

1. **Tab 2 决策详情 Compose `Canvas` 科学可视化（0 外部 API）**
   - 新增独立组件 `android/.../core/ui/DecisionCharts.kt` + 纯 JVM 数学汇总函数 `buildScoreSegments(plan)` & `buildCommuteFairnessStats(commutes)`：
     - **加权堆叠得分条**：严格按服务端真实满分权重 **`35 / 25 / 20 / 15 / 5`** 比例绘制纯色堆叠条 + 下方紧凑图例（维度名 + `得分/满分`，杜绝极窄色块塞文字不可读）；当 `plan.costCompleteFlag == false` 时，**显式展示「含待定均价扣分 `-15`」徽标与换算说明**，保证 5 维得分之和与顶部 `matchScore` 数学 100% 自洽；
     - **全员通勤耗时公平分布条形图（融合式，不丢原信息）**：顶部展示均值、最长短板与极差 $\Delta t$ 摘要，下方按耗时降序融合保留每位成员的「昵称（安全省略防溢出）· 出行方式 · 出发地 · 距离与打车估价」，内嵌 Compose `Canvas` 比例横条（标注全员均值竖虚线、最长木桶短板高亮品牌橙，安全防御 1 人局 / 全员 0 分钟除零边界）。
   - 在 `PartyMapAndPlanSheet.kt` 的 `PlanDetailBottomSheet` 就地替换原有 5 条普通进度条与纯文本通勤行。

2. **Tab 4 增量式「同城探索成就徽章」（不复读已有数字，0 外部 API）**
   - 新增独立组件 `android/.../feature/footprint/CityBadgeStrip.kt` + 纯 JVM 聚合函数 `buildFootprintExplorationSummary(footprints)`：
     - 严格避开复读已有 3 格统计卡与 `MerchantListArchiveCard` 的「想去/常去/避雷」数字，专注增量探索维度：**已点亮商圈数**、**覆盖城市数**、**累计同行人次**与**探索头衔**（如 `初探城隅 / 商圈熟客 / 同城领队 / 聚点老饕`），作为紧凑横条嵌入 `summary_strip` 卡片下方。

3. **足迹 AI 脱敏复盘文案（新增 1 条纯文本路由，OpenAPI 升至 `2.3.0` · `25 paths / 28 ops`）**
   - 服务端新增 `POST /api/v1/ai/footprint/recap`（`X-Device-Id` 鉴权，复用现有 `llm:chat` 500/日限流桶，**纯结构化短文本、绝不接收图片**）：
     - 请求体 `FootprintRecapRequest`：`title`, `city`, `hub_name`, `dining_name`, `after_name?`, `participant_names[]`, `actual_cost_per_person?`, `rating_level?`, `summary_note?`, `style (GROUP_CHAT | MOMENTS | REVIEW)`；
     - 响应体 `FootprintRecapResponse`：`style`, `recap_text`, `used_fallback`, `degradations[]`；当 DeepSeek 不可用、超时或配额熔断时，100% 确定性降级为自然口吻本地模板文案；
     - 同步更新 `docs/api-contract.yaml`（OpenAPI 3.1.0，零 `nullable:`，`version: 2.3.0`）、`server/app/main.py`（`version="2.3.0"`）、`deploy/nginx-gatherpoint.conf`（将 `= /api/v1/ai/footprint/recap` 纳入 `gp_ai` 限流）、`server/tests/test_openapi_contract.py`（`25 paths / 28 ops`）与 `server/tests/test_web_h5.py`（`25 / 28`）。
   - Android 端新增独立弹窗 `android/.../feature/footprint/FootprintRecapSheet.kt` 挂入 `FootprintJournalCard`：支持 3 风格切换生成、一键复制、系统纯文本分享（以及「写入手账备注」），断网时端侧直接走本地确定性模板兜底，0 失败率。

4. **本机合照沙盒持久化 + `ExifInterface` 旋转纠偏去 EXIF（根治 `content://` 删图失效与竖拍横躺）**
   - 新增独立工具 `android/.../core/ui/LocalFootprintPhotoStore.kt`：用户从相册挑选聚会合照时，按 `ExifInterface` 正确旋转 Bitmap（修正竖拍横躺）、等比缩放至长边 `≤ 1440px`、以 JPEG 82% 重编码写入 `appContext.filesDir/footprint_photos/{uuid}.jpg`（**自动剥离原始 EXIF GPS 隐私坐标**，返回 `file://` URI 存入 `photoUrisJson`）；保留对历史存量 `content://` URI 的兼容读取，并为 `FootprintJournalCard` 缩略图补齐加载失败友好占位图。

- **留待后续切片**：
  - **Slice C2（`v230-session-shared-cloud-album`）**：基于 `session_id / share_code` 的局内共享云相册（团长凭 `X-Organizer-Token` 上传经 `LocalFootprintPhotoStore` 纠偏去 EXIF 后的 ≤500KB 图片至 `/opt/gatherpoint/server/data/footprint_photos/`，单局 ≤6 张 + 全局 200MB 磁盘熔断 + 异步写盘 + Nginx `5m` 放行；读走 256-bit 高熵 Token 相对路径，同伴在 H5 态 2 结束回顾页也能直接查看聚会合照）+ 同步更新 `docs/prd.md` 至 v2.3.0。

## 不动区与风险
- **本片不动区**：
  - 不改动 SQLite 业务表结构（服务端维持 12 张表不变，Android Room 维持 `version = 2` 不变）；
  - 不触碰 `server/app/agent/ephemeral_media.py`（保持 Tab 3 临时识图纯内存阅后即焚）；
  - 不修改 `NativeHelpers.kt`、`AppContainer.kt`、`abiFilters` 与 `web/`；
  - 不做服务端图片落盘（留待 Slice C2 专项硬化）。
- **已知风险与规避**：
  - `test_openapi_contract.py`、`test_web_h5.py`、`docs/api-contract.yaml` 存在强路径/操作数校验 → 在本片一次同步更新至 `2.3.0` / `25 paths / 28 ops` 并实跑 `pytest` 全绿验证；
  - 本机沙盒复制图片在 `EditFootprintSheet` / `ManualFootprintSheet` 中若用户选图后取消保存，可能留下少量沙盒文件 → 仅在用户点击「保存」时或清理未引用文件时整理，且严格放在 `Dispatchers.IO` 避免卡顿 UI。

## 验证方式
1. **服务端全量单测与 OpenAPI 零漂移门禁（必跑全绿）**：
   - `server\.venv\Scripts\pytest.exe server\tests -v`
   - 预期：OpenAPI Gate 1（`2.3.0` / `25 paths / 28 ops` / 零 `nullable:`）、`test_web_h5.py` 以及新增的 `POST /api/v1/ai/footprint/recap`（含鉴权、3 风格输出与 LLM 熔断确定性模板降级）全部通过。
2. **Android 单元测试 + Debug 全量编译（必跑全绿）**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest :app:assembleDebug --no-daemon`
   - 预期：新增 `DecisionChartsAndRecapTest.kt`（覆盖 5 维得分 + `-15` 待定均价扣分数学一致性、通勤均值/极差/1人局/0分钟防除零、探索成就徽章去重聚合与头衔分级、离线复盘模板兜底与 `ExifInterface` 旋转角度纯函数）及全部既有单测全绿，Debug APK 编译通过。
3. **治理与回归守门**：
   - `node .trellis/bin/cli.js spec ack .trellis/spec/server-contracts.md`、`node .trellis/bin/cli.js diff-tests` 与 `node .trellis/bin/cli.js spec check --strict` 全绿。
4. **已知未自动测项（待真机/模拟器快速点检）**：
   - Tab 2 详情抽屉的 Canvas 堆叠条（含 `-15` 标注）与融合通勤条形图视觉排版；
   - Tab 4 选竖拍照片保存后确认方向不横躺，点击「生成复盘文案」核对 3 风格文案流畅度。

## 关键文件与接力
- **关键文件**：
  - `server/app/schemas/travel_ai.py`、`server/app/routers/assistant.py`、`server/app/main.py`、`docs/api-contract.yaml`、`deploy/nginx-gatherpoint.conf`（新增 `POST /api/v1/ai/footprint/recap`、升 `2.3.0` / `25 paths / 28 ops` 与 Nginx `gp_ai` 限流）
  - `server/tests/test_openapi_contract.py`、`server/tests/test_web_h5.py`、`server/tests/test_travel_and_assistant.py`（契约门禁同步与复盘接口测试）
  - `android/app/src/main/java/com/gatherpoint/mvp/core/network/ApiModels.kt` & `GatherPointApi.kt`（复盘接口 DTO 与客户端方法）
  - `android/app/src/main/java/com/gatherpoint/mvp/core/ui/DecisionCharts.kt`（新建：Canvas 公平通勤分布条与显式 `-15` 扣分堆叠条）
  - `android/app/src/main/java/com/gatherpoint/mvp/core/ui/LocalFootprintPhotoStore.kt`（新建：ExifInterface 纠偏去 EXIF 压缩落入 `filesDir/footprint_photos/`）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/CityBadgeStrip.kt` & `FootprintRecapSheet.kt`（新建：探索成就徽章与 AI 复盘文案抽屉）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyMapAndPlanSheet.kt` & `feature/footprint/FootprintScreen.kt`（轻量挂接入口）
  - `android/app/src/test/java/com/gatherpoint/mvp/DecisionChartsAndRecapTest.kt`（新建行为单测）
- **治理变更**：`.trellis/spec/server-contracts.md`（同步 OpenAPI 计数至 `25 paths / 28 ops` 并补充 `POST /api/v1/ai/footprint/recap` 文本降级契约）
- **决策与理由**：
  - **选「拆为 C1（图表+徽章+AI 复盘+本机沙盒纠偏）与 C2（基于 `share_code` 的局内共享云相册）」弃「原 Slice C 捆绑 `X-Device-Id` 云合照」**：对抗审查证实 `X-Device-Id` + `allowBackup=false` 无法实现重装/多端可读且与 Coil 鉴权死锁；拆分后 C1 零运维风险先行交付，C2 用 `share_code` 真共享且连 H5 态 2 都能看合照。重评前提：无。
  - **选「堆叠得分条显式标注 `-15` 待定均价扣分 + 融合保留出发地/打车估价的通勤条形图」弃「等半径雷达图或纯图形替换」**：严格对齐 `fairness.py:641-648` 数学口径且不回归丢失通勤详情。重评前提：无。
- **下一步**：用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start v230-charts-recap-sandbox-photos` 进入编码实现（也可在新会话中运行 `node .trellis/bin/cli.js task use v230-charts-recap-sandbox-photos` 接力）。
