# Plan: v230-departure-widget-shortcuts

## 本片目标与改动（一个可独立验收的结果）
作为 v2.3.0 的 **Slice B1（纯 Android 端，0 服务端契约改动，0 新增外部 API 配额）**，交付「出行/赴约错峰联动 + Android 桌面原生系统能力」完整闭环：

1. **全员错峰出发时刻表 + 本人动态提醒提前量 + Tab 1 待赴聚会联动条**
   - 新增纯 JVM 可单测计算器 `core/work/StaggeredDepartureCalculator.kt`：基于已落库的 `ConfirmedPlanSnapshotEntity.memberCommutesJson` 与 `targetTime`，按 `聚会时间 − (成员通勤分钟数 + 10 分钟缓冲)` 排出全员出门顺序（最远者优先），输出每人**绝对建议出门时刻（`HH:mm`）**、匹配 `myNickname` 的本人动态提前量 `mySuggestedLeadMinutes`（15–180 分钟安全钳位，未命中回退 35 分钟），以及可直接发微信群的自然口吻错峰时刻文案。
   - 新增独立组件 `feature/party/StaggeredDepartureCard.kt` 挂入 `PartyEscortStage`：展示全员错峰出发顺序、高亮本机已绑定成员、提供「复制错峰表发群」；在点击「开启/重新预约出发提醒」时自动透传 `leadMinutes = mySuggestedLeadMinutes` 给 `scheduleEscortReminder`。
   - 新增独立组件 `feature/travel/UpcomingPartyBanner.kt` 挂入 `TravelScreen` 顶部：当 Room 中存在未结束的 `CONFIRMED` 聚会时，展示紧凑单行提醒条（如 `待赴聚会 · 潮汕牛肉锅 · 建议 17:45 前出发 ›`），点击直达 Tab 2 对应聚会局，打通 Tab 1 ↔ Tab 2 双向闭环。

2. **App Shortcuts（长按图标快捷方式）与内部深链路由**
   - 新增 `android/app/src/main/res/xml/shortcuts.xml` 并在 `AndroidManifest.xml` 挂接 `android.app.shortcuts` 元数据，提供 3 个零依赖高频快捷入口：
     - `今日出行`（直达 Tab 1）
     - `到店拍菜单`（直达 Tab 3「拍菜单」子页）
     - `查看聚会`（直达 Tab 2 当前活跃局）
   - 在 `MainActivity.kt` 复用现有 `singleTop` + `onNewIntent` + `StateFlow` 消费模式，新增纯 JVM 可单测路由解析 `parseShortcutTarget(rawTarget, sessionId)`，统一承接 App Shortcuts 与桌面微件的点击跳转（含精准切到指定 `sessionId` 的聚会护航页）。

3. **Jetpack Glance 双态静态快照桌面微件（防死钟、0 后台轮询、0 外部 API 增量）**
   - 在 `android/app/build.gradle.kts` 引入官方依赖 `androidx.glance:glance-appwidget:1.1.1` 与 `androidx.glance:glance-material3:1.1.1`；在 `AndroidManifest.xml` 注册 `GatherPointWidgetReceiver` 及 `res/xml/gatherpoint_widget_info.xml`（`updatePeriodMillis="0"` 严禁后台轮询）。
   - 在 `GatherPointDao` 仅增加 2 个只读查询 `observeAllConfirmedSnapshots()` 与 `getMostRecentTravelBriefing()`（**不改表结构，Room 保持 `version = 2`**）。
   - 新增独立模块 `core/widget/WidgetSnapshotLoader.kt` + `GatherPointWidget.kt`（含 `GatherPointWidgetReceiver`）：
     - **赴约态（存在活跃 `CONFIRMED` 局）**：Warm Hearth 暖石白卡片展示店名、**绝对建议出发时刻（如 `建议 17:45 前出发`，绝不放过期倒计时防死钟）**、商圈与快捷按钮「看聚会 / 导航」；
     - **日常出行态（无待赴局）**：读取 Room 最新 `travel_briefing_cache`，展示城市、实况气温、行动结论（带伞/穿衣）、假期胶囊与真实缓存更新时间；
     - **空态**：无本地数据时展示友好引导卡点击进入 App。
   - **纯事件驱动刷新**：仅在 4 个明确用户动作后异步调用 `refreshGatherPointWidgets(context)`——① Tab 1 天气缓存落库后、② Tab 2 定案或切换本机成员身份后、③ Tab 2 手动/自动结束聚会归档后、④ 点击微件角标「刷新」按钮（纯重读 Room，0 网络请求）。

- **留待后续切片**：
  - **Slice B2（`v230-holiday-packing-wheel`）**：服务端 `TravelBriefingResponse` 增 2 个可选字段（`upcoming_windows` 未来 14 天窗口 + `hourly_summary` 复用已有 `get_hourly`）与 `docs/api-contract.yaml` 同步 + Tab 1 调休弹窗与真实气象带物芯片条 + Tab 2「今天吃什么」Canvas 盲盒转盘与跨端带坐标「存想去」闭环。
  - **Slice C（`v230-charts-recap-cloud-photos`）**：Tab 2 Canvas 全员通勤公平分布条形图与加权堆叠得分条 + 2C2G 服务端足迹云合照上传/持久化存储接口 + Tab 4 足迹 AI 复盘文案与轻量商圈徽章 + `docs/prd.md` v2.3.0 更新。

## 不动区与风险
- **本片不动区**：
  - 不修改 `server/`、`web/`、`docs/api-contract.yaml`（保持 OpenAPI 24 paths / 27 ops 零漂移）；
  - 不改动 Room 表结构与 `version = 2`（仅新增 1 个只读 `@Query`）；
  - 不修改 `NativeHelpers.kt`、`AppContainer.kt`（受监控 spec 文件保持干净，本片 `治理变更: 无`）；
  - 不触碰 `abiFilters` 与高德隐私初始化顺序；不启用任何微件后台周期轮询或实时倒计时。
- **已知风险与规避**：
  - Glance `1.1.1` 与 Kotlin `2.2.10` / Compose BOM `2025.05.01` 的编译兼容性风险 → 通过实跑 `:app:assembleDebug` + `:app:testDebugUnitTest` 立即验证，若版本冲突即时锁定兼容补丁版本并回写决策；
  - 桌面微件实机渲染与长按图标 Shortcuts 弹出依赖 Android Launcher 运行态，JVM 单测仅能覆盖快照状态机、错峰计算与路由解析逻辑，桌面真实添加与点击列为本片已知待真机复核项。

## 验证方式
1. **Android 单元测试 + Debug 全量编译（必跑全绿）**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest :app:assembleDebug --no-daemon`
   - 预期：新增 `StaggeredDepartureAndWidgetTest.kt`（覆盖错峰出发顺序/绝对时刻/动态提前量/未匹配兜底/发群文案、微件三态快照构建与绝不含相对倒计时、Shortcut 与微件路由解析）及全部既有单测通过，含 Glance 新依赖的 Debug APK 编译成功。
2. **契约与治理回归守门**：
   - `server\.venv\Scripts\pytest.exe server\tests -v`（确认服务端 47 项全绿）
   - `node .trellis/bin/cli.js spec check --strict`（确认 0 stale spec）
3. **已知未自动测项（待真机/模拟器快速点检）**：
   - 长按桌面 App 图标验证 3 个快捷方式正确弹出并跳转到对应 Tab/子页；
   - 在桌面添加 4×2「聚点」微件，验证无聚会显示今日缓存天气、定案后切为「建议 XX:XX 前出发」且点击可直达聚会或导航。

## 关键文件与接力
- **关键文件**：
  - `android/app/build.gradle.kts`（引入 `androidx.glance:glance-appwidget:1.1.1` & `glance-material3:1.1.1`）
  - `android/app/src/main/AndroidManifest.xml`（注册 `GatherPointWidgetReceiver` 与 `android.app.shortcuts`）
  - `android/app/src/main/res/xml/shortcuts.xml` & `gatherpoint_widget_info.xml` & `res/values/strings.xml`（快捷方式与 4×2 微件配置）
  - `android/app/src/main/java/com/gatherpoint/mvp/core/database/GatherPointDatabase.kt`（增只读 `observeAllConfirmedSnapshots()` & `getMostRecentTravelBriefing()`）
  - `android/app/src/main/java/com/gatherpoint/mvp/core/work/StaggeredDepartureCalculator.kt`（新建：全员错峰出发时刻表与本人动态提前量计算）
  - `android/app/src/main/java/com/gatherpoint/mvp/core/widget/WidgetSnapshotLoader.kt` & `GatherPointWidget.kt`（新建：双态静态快照桌面微件、Receiver 与事件驱动刷新）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/StaggeredDepartureCard.kt`（新建：Stage 3 错峰出发卡片）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/travel/UpcomingPartyBanner.kt`（新建：Tab 1 顶部待赴聚会轻提醒条）
  - `android/app/src/main/java/com/gatherpoint/mvp/MainActivity.kt`、`feature/assistant/AssistantScreen.kt`、`feature/party/PartyEscortAndPoster.kt`、`feature/party/PartyScreen.kt`、`feature/travel/TravelScreen.kt`（轻量挂接入口、一次性路由防回弹与事件刷新调用）
  - `android/app/src/test/java/com/gatherpoint/mvp/StaggeredDepartureAndWidgetTest.kt`（新建：行为单测）
- **治理变更**：无
- **决策与理由**：
  - **选「拆分为 B1（纯端侧出行联动 + Glance 微件 + Shortcuts）与 B2（服务端契约 + 14 天窗口/带物 + 盲盒草单）」弃「合并为一个大 Slice B」**：将新依赖/Manifest/微件运行时风险与 OpenAPI 零漂移契约演化彻底解耦，每片独立可测可提交。重评前提：无。
  - **选「微件纯事件驱动 + 绝对建议出发时刻 + `updatePeriodMillis=0`」弃「后台周期轮询 + 相对倒计时」**：避免国产 ROM 杀后台导致倒计时“死钟”穿帮，且 100% 保持 0 外部 API 消耗。重评前提：无。
- **下一步**：用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start v230-departure-widget-shortcuts` 进入编码实现（也可在新会话中运行 `node .trellis/bin/cli.js task use v230-departure-widget-shortcuts` 接力）。
