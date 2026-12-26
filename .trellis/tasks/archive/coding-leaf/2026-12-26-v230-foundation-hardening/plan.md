# Plan: v230-foundation-hardening

## 本片目标与改动（一个可独立验收的结果）
作为 v2.3.0「同城生活工具扩展」全套 3 切片（Slice A → B → C）的第一片，先对 Android 端现存的 **4 类高危暗坑**做地基止血与数据层升级，确保后续扩展（微件、错峰出发、想去草单、云端合照与 AI 复盘）建立在无闪退、无通知错乱、无地图残影、合规免责的稳固底座上：

1. **修复赴约提醒 3 联 Bug + 持久化本机成员身份**
   - **消除立即触发双弹**：`scheduleEscortReminder()` 在 `schedule.fireImmediately == true` 时不再向 `WorkManager` 入队 `delay=0` 任务（或由 `scheduleEscortReminder` 内部统一判断：远期才入队 `WorkManager`、即时则取消该局旧预约并返回 `fireImmediately = true` 由调用方单次发通知），彻底杜绝连弹两条通知。
   - **独立通知 ID 与 PendingIntent**：在 `NativeHelpers.kt` 新增纯函数 `escortNotificationId(sessionId: String?)`（基于 `sessionId` 确定性映射至独立区间，避免固定 `2201` 互相覆盖），并同步为 `content` / `ON_THE_WAY` / `NAV` 分配独立 `requestCode`，支持多场聚会提醒并存。
   - **解绑 `"团长"` 硬编码**：在 `LocalSessionEntity` 增加可空列 `myNickname: String? = null` 及 `GatherPointDao.updateLocalSessionMyNickname(sessionId, nickname)`；`PartyEscortAndPoster.kt` 初始化读取 `localSession.myNickname ?: "团长"`，并在护航页签到区提供轻巧的身份选择芯片（可选当前局参与者/通勤列表中的真实昵称并持久化）；`MainActivity.kt` 处理通知栏 `ON_THE_WAY` 回调时改用 `target.myNickname?.takeIf { it.isNotBlank() } ?: "团长"`。
   - **诚实提醒文案**：赴约提醒状态与提示文案明确为参考提醒，并提示可搭配「加入日历」作为准点强兜底（不宣称 WorkManager 精准到分钟）。

2. **隔离 Tab 2 原生 `MapView` 生命周期，消除切 Tab 穿透残影**
   - `MainActivity.kt` 向 `PartyScreen` 透传 `isTabActive = (selectedTab == MainTab.PARTY)`；
   - `PartyScreen.kt` 将 `isTabActive` 传给 `PartyMapAndPlanStage`（Stage 2 全屏 3D 地图）与 `PartyEscortStage`（Stage 3 `EscortVenuePreviewMap`）；
   - 在两处 `MapView` 的 `DisposableEffect` / `LaunchedEffect(isTabActive)` 中：失活时执行 `mapView.onPause()` + `mapView.visibility = View.GONE`，激活时恢复 `mapView.visibility = View.VISIBLE` + `mapView.onResume()`，保留 `KeepAliveTabSlot` 表单状态的同时消除 `GLSurfaceView` Z-order 残影。

3. **补齐拍菜单与服务员大字卡过敏免责声明**
   - 在 `MenuAndWaiterScreen.kt` 的 3 桶菜单扫描结果页顶部（紧贴 3 桶筛选下方）与全屏纯黑 `0.9f` 提亮 `WaiterDietaryCardDialog` 底部，加入清晰克制的自然生活化提示：「识别结果仅供参考，重度过敏请务必当面与店员确认」，严守健康安全边界。

4. **Room 升级 `version = 1 -> 2` 与无损 `MIGRATION_1_2`（为 Slice B「想去草单」与身份持久化铺路）**
   - `MerchantPreferenceEntity` 新增 4 个默认 `null` 的可空列：`city: String? = null`、`address: String? = null`、`gcj02Lat: Double? = null`、`gcj02Lng: Double? = null`（保持既有全部构造调用点 100% 源码兼容）；
   - `LocalSessionEntity` 新增 `myNickname: String? = null`；
   - `GatherPointDatabase` 升级 `version = 2`，编写并注册显式无损 `MIGRATION_1_2`（5 条 `ALTER TABLE ... ADD COLUMN`），**严禁开启 `fallbackToDestructiveMigration()`**，确保覆盖安装后已有足迹、搭子团、偏好与 `organizerToken` 零丢失；
   - 新增纯 JVM 单元测试覆盖：`MIGRATION_1_2` 执行语句与非破坏性断言（含真实 SQLite 迁移验证）、`fireImmediately` 不双弹分支、多 `sessionId` 独立通知 ID、成员身份解析兜底逻辑。

- **留待后续切片**：
  - **Slice B（`v230-life-tools-widget`）**：全员错峰出发时刻表 + App Shortcuts & Deep Link + Jetpack Glance 双态静态快照桌面微件 + Tab 1 未来 14 天可约局窗口与真实气象带物芯片（启用 `qweather.get_hourly`）+ Tab 2「今天吃什么」Canvas 盲盒转盘与跨端「存想去」坐标写入闭环。
  - **Slice C（`v230-charts-recap-cloud-photos`）**：Tab 2 Canvas 全员通勤耗时公平条形图与加权堆叠得分条 + 2C2G 服务端足迹合照上传持久化存储与同步接口 + Tab 4 足迹 AI 复盘文案与轻量商圈徽章 + 同步更新 `docs/prd.md`（v2.3.0，明确区分 AI 视觉阅后即焚与用户主动持久化的足迹云合照）。

## 不动区与风险
- **本片不动区**：
  - 不改动 `server/` 任何路由、Schema 或 OpenAPI 契约（保持 24 paths / 27 ops 零漂移），不改动 `web/`；
  - 不新增任何 Gradle 外部依赖（Glance 留待 Slice B 引入）；
  - 不触碰 `abiFilters`（严禁包含 `x86_64`）与高德隐私合规初始化顺序；
  - 不做 `fallbackToDestructiveMigration()`，不修改既有 6 张表已有列名与主键约束。
- **已知风险与规避**：
  - Room `MIGRATION_1_2` 新增列的类型与可空性必须与 Entity 编译期生成的 schema 完全一致（`TEXT` / `REAL`，均不带 `NOT NULL`），否则首次升级运行 `RoomOpenHelper` 校验会报错 → 通过严格核对 KSP 生成代码 + SQLite 迁移实测验证规避；
  - 真机/模拟器切 Tab 视觉残影与通知栏多局实测为交互级验证，无法仅靠 JVM 单测覆盖，列为本片已知待真机复核项。

## 验证方式
1. **Android 单元测试 + Debug 全量编译（必跑全绿）**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest :app:assembleDebug --no-daemon`
   - 预期：新增及既有全部 JVM 单测通过（验证 `MIGRATION_1_2` DDL、即时提醒不双弹、不同 `sessionId` 通知 ID 互不冲突、本机昵称解析逻辑），`:app:assembleDebug` 编译零报错。
2. **真实 SQLite v1→v2 迁移验证 + 服务端回归守门**：
   - 使用 `server\.venv\Scripts\python.exe` 以真实 `sqlite3` 建 v1 表并插入样板足迹/搭子/偏好/会话行，执行 `MIGRATION_1_2` 的 5 条 `ALTER TABLE` 语句并校验老数据零丢失、新列默认 `NULL`；
   - 运行 `server\.venv\Scripts\pytest.exe server\tests -v` 确认服务端零回归。
3. **已知未自动测项（交由真机/模拟器手动快速点检）**：
   - 在 Android 设备/模拟器上快速切换 Tab 2（含 3D 地图）↔ Tab 1/3/4 观察无地图画面残影；
   - 触发立即赴约提醒确认仅弹出 1 条通知，点击「已在路上」验证使用所选成员昵称签到；
   - 打开拍菜单结果页与全屏服务员大字卡核对免责文案排版无遮挡。

## 关键文件与接力
- **关键文件**：
  - `android/app/src/main/java/com/gatherpoint/mvp/core/database/GatherPointDatabase.kt`（Room v2 实体扩列、`MIGRATION_1_2`、`updateLocalSessionMyNickname`）
  - `android/app/src/main/java/com/gatherpoint/mvp/core/work/EscortReminderWorker.kt`（防双弹调度分支与通知参数清理）
  - `android/app/src/main/java/com/gatherpoint/mvp/core/ui/NativeHelpers.kt`（按 `sessionId` 派生独立通知 ID 与 `PendingIntent` requestCode）
  - `android/app/src/main/java/com/gatherpoint/mvp/MainActivity.kt`（读取 `target.myNickname` 签到、向 `PartyScreen` 透传 `isTabActive`）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyScreen.kt`（透传 `isTabActive` 至 Stage 2 / Stage 3）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyMapAndPlanSheet.kt`（Stage 2 `MapView` 失活暂停隐藏）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyEscortAndPoster.kt`（Stage 3 `MapView` 失活暂停隐藏、绑定本机昵称选择芯片、修双弹调用与诚实提醒文案）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/MenuAndWaiterScreen.kt`（3 桶结果页与全屏大字卡过敏免责声明）
  - `android/app/src/test/java/com/gatherpoint/mvp/EscortReminderBehaviorTest.kt`（扩充防双弹、独立通知 ID、昵称解析与 `MIGRATION_1_2` 单测）
- **治理变更**：无
- **决策与理由**：
  - **选「显式无损 `MIGRATION_1_2`」弃「`fallbackToDestructiveMigration()`」**：本地 `party_footprints`、`squad_profiles` 与 `local_sessions.organizerToken` 均为端侧关键状态，清库会导致正在进行的聚会失联；无损扩列仅增 5 个可空列，风险可控。重评前提：无（生产与课设均不应破坏老数据）。
  - **选「透传 `isTabActive` 暂停隐藏 `MapView`」弃「撤掉 Tab 2 `KeepAliveTabSlot`」**：Tab 2 表单录入、已生成方案与筛选态需要跨 Tab 保持，直接卸载重绘体验倒退；按活跃态控制 `MapView` 可见性与生命周期兼顾保活与零残影。重评前提：若实机某些机型仍出现 `GLSurfaceView` 穿透，再降级为仅在 `isTabActive` 时挂载 `MapView`。
  - **Swarm 并行编排参数（用户批准后如启用 `/swarm`）**：
    - `worker-db-reminder`（共享模型）：独占 `GatherPointDatabase.kt`、`EscortReminderWorker.kt`、`NativeHelpers.kt` 与 `EscortReminderBehaviorTest.kt`；
    - `worker-party-map`（共享模型，待共享签名就绪后改）：独占 `MainActivity.kt`、`PartyScreen.kt`、`PartyMapAndPlanSheet.kt`、`PartyEscortAndPoster.kt`；
    - `worker-menu-safe`（共享模型，完全独立并行）：独占 `MenuAndWaiterScreen.kt`；
    - `verifier`（只读验收）：独立运行 Gradle 单测/构建、SQLite 迁移校验与源码核查。
- **下一步**：用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start v230-foundation-hardening` 进入编码实现（也可在新会话中运行 `node .trellis/bin/cli.js task use v230-foundation-hardening` 接力）。
