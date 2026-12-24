# Plan: Slice 2 — 拍菜单真机拍照、赴约通知/定时/地图闭环与聚点交互补齐（slice2-camera-escort-ux）

## 本片目标与改动（仅 1 个可独立验证的最小闭环）
- **本片唯一闭环**：一次性清零剩余 6 处 Android 端真实硬伤（洞 3–8），补齐对应真实行为 JVM 单测，并在本机 `emulator-5554` 实装实跑截屏与抓日志取证；**不写正则扫描脚本、不改规约/文档**。
- **拟触达核心文件（9 个源码文件 + 3 个独立行为单测文件，3 路氦代理零重叠并行）**：
  - **组 A（`camera-menu` · 洞 3）**：
    1. 新建 `android/app/src/main/java/com/gatherpoint/mvp/core/ui/EphemeralCameraHelper.kt`：`FileProvider` 临时拍照文件创建、`readAndPurgeTempFile` 保证读入内存后 `finally` 立即 `delete()`（阅后即焚）。
    2. 修改 `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/MenuAndWaiterScreen.kt`：补齐 `ActivityResultContracts.TakePicture()` 直接拍照与相册双入口；无活跃聚会时默认落到 `SOLO` 单人点菜。
    3. 修改 `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantScreen.kt`：发图操作单补齐「拍现场照片提问」直拍入口。
    4. 新建测试 `android/app/src/test/java/com/gatherpoint/mvp/EphemeralCameraBehaviorTest.kt`。
  - **组 B（`escort-notif` · 洞 4 + 洞 5）**：
    5. 新建 `android/app/src/main/java/com/gatherpoint/mvp/core/work/EscortReminderWorker.kt`：真实 `WorkManager` `CoroutineWorker` 定时出发提醒、提前量计算（默认提前 35 分钟）与 `escort_action` 解析纯函数。
    6. 修改 `android/app/src/main/java/com/gatherpoint/mvp/core/ui/NativeHelpers.kt`：`showEscortReminderNotification` 改返 `Boolean` 诚实反馈结果，通知动作携带 `escort_action=ON_THE_WAY` 与 `escort_session_id`。
    7. 修改 `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyEscortAndPoster.kt`：赴约页顶部补齐 16:9 高德 `MapView` 预览卡（标注正餐与可选续摊点，点击直达导航）；接入 Android 13+ `POST_NOTIFICATIONS` 动态权限弹窗、`WorkManager` 真定时提醒与诚实反馈。
    8. 修改 `android/app/src/main/java/com/gatherpoint/mvp/MainActivity.kt`：在 `onCreate` 与 `onNewIntent` 消费 `escort_action=ON_THE_WAY`，自动切换对应聚会并调用真实签到接口回写 `ON_THE_WAY`。
    9. 新建测试 `android/app/src/test/java/com/gatherpoint/mvp/EscortReminderBehaviorTest.kt`。
  - **组 C（`party-ux` · 洞 6 + 洞 7 + 洞 8）**：
    10. 修改 `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyScreen.kt`：新建聚会移除裸 ISO 文本框，改用原生日期/时间选择器并展示友好中文时间；阶段 1 征集大厅增加前台 8 秒轻量自动轮询同步 H5 同伴提交。
    11. 修改 `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyMapAndPlanSheet.kt`：Sheet 顶栏补齐 `48dp` 筛选按钮与筛选面板（仅室内/避雨、人均上限、最低口碑）及空结果一键清空。
    12. 新建测试 `android/app/src/test/java/com/gatherpoint/mvp/PartyFilterAndTimeBehaviorTest.kt`。
- **留待后续切片**：新增拓展功能（本城真店发现、想去清单、盲盒转盘、手动补录手账等）留给后续功能充实切片。

## 不动区与风险
- **不动区**：`server/`、`web/`、`docs/`、`AGENTS.md`、`.local-secrets/`；`abiFilters` 严禁包含 `x86_64`；UI 零工程黑话；不引入新第三方依赖。
- **风险与缓解**：相机直拍经 `TakePicture` + `FileProvider`（无需强索 Manifest `CAMERA` 权限），拍完无论成功或异常均在 `finally` 删除 `cacheDir` 临时文件；赴约页 16:9 地图采用原生 `MapView` 避免泄露服务端高德 Web Key。

## 验证方式
1. 真实行为单测与构建：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest :app:assembleDebug --no-daemon` 全部单测全绿且 APK `x86_64 = 0`。
2. 本机 `emulator-5554` 实跑截屏与日志证据：
   - Tab 3 拍菜单默认落单人点菜 + 「拍照识别 / 从相册选图」双入口截屏；
   - Tab 2 新建聚会友好日期时间选择器截屏（无裸 ISO 输入框）+ 征集大厅 H5/API 注入同伴后 8 秒内自动同步截屏；
   - Tab 2 方案页 Sheet 筛选面板截屏；
   - Tab 2 赴约页 16:9 高德地图预览 + 触发 `WorkManager` 出发提醒 + 模拟点击通知 `escort_action=ON_THE_WAY` 真实回写签到日志与截屏；
   - `adb logcat` 零 `FATAL EXCEPTION`、零 `UnsatisfiedLinkError`。

## 关键文件与接力
- **关键文件**：`EphemeralCameraHelper.kt`、`MenuAndWaiterScreen.kt`、`AssistantScreen.kt`、`EscortReminderWorker.kt`、`NativeHelpers.kt`、`PartyEscortAndPoster.kt`、`MainActivity.kt`、`PartyScreen.kt`、`PartyMapAndPlanSheet.kt`
- **决策与理由**：三组文件完全互不重叠，按 3 路氦代理并行开发后交独立氦验证代理跑单测、打包与模拟器全链路实跑取证。
- **下一步**：启动 `task start slice2-camera-escort-ux`，派发 3 路氦代理并行编码。
