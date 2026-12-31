# Plan: party-modular-ui-overhaul

## 本片目标与改动（一个可独立验收的结果）
将 3,817 行的「上帝文件」`PartyScreen.kt` 按职责拆分为 **5 个单向无环的精简模块（每文件 ~540–760 行）**，清理已无调用方的遗留死代码，并直接修复 Pixel 8 模拟器视觉验收中捕获的 **Tab 2（聚点）两处实机视觉瑕疵**（顶栏右侧无框刷新按钮与 Tab 1 不齐整；吸底禁用态 `再邀 3 人可算公平方案` 呈闷重灰块），同时保持全部轮询、方案生成、护航/转盘/成员/编辑抽屉路由与单测契约 100% 等价。

### 一、5 文件单向无环拆分（同属 `package com.gatherpoint.mvp.feature.party`）
```
PartyHelpers.kt（叶子模块：纯函数、标签、Room 同步与会话写操作协程）
   ▲                    ▲                        ▲
PartyTopBarAndCreate.kt  PartyLobbyStage.kt  PartyImportAndDialogs.kt
   ▲                    ▲                        ▲
   └────────────────────┼────────────────────────┘
                   PartyScreen.kt（瘦身主壳 <760 行）
```
1. **`PartyHelpers.kt`（新增，~540–620 行）**：
   - 承接 `DismissibleErrorBanner`、全部标签纯函数（`timeSlotLabel`、`travelModeLabel`、`hardAvoidLabel`、`sourceLabel`、`statusLabel`）、ISO 时间与进度纯函数（`buildIsoFromLocalDateTime`、`formatFriendlyPartyTime`、`parseIsoToLocalDateTimeOrNull`、`defaultTargetTimeIso`、`normalizeIsoWithOffset`、`PartyProgressState`、`computePartyProgress`、`readablePartyError`）、Room 同步（`syncLocalSessionFromSummary`、`persistConfirmedSnapshot`），以及从 `PartyScreen` 抽离的 4 个内聚 `internal suspend` 写操作辅助（创建会话自动入列、成员保存同步、自我资料保存入列、聊天预导入建局）。
   - 清理 4 个全仓 0 引用的废弃控件/函数（`WarmSegmentedTwoWay`、`warmTextFieldColors`、`warmFilterChipColors`、`categoryGroupLabel`）与 6 条无用 import。
2. **`PartyTopBarAndCreate.kt`（新增，~680–730 行）**：
   - 承接 `internal fun PartyTopSwitcherBar(...)` 与 `internal fun CreateSessionLobbyContent(...)`（移除未使用参数 `localSessionsCount`）。
3. **`PartyLobbyStage.kt`（新增，~630–680 行）**：
   - 承接 `internal fun Stage1LobbyContent(...)` 与 `private fun ParticipantRowCard(...)`，并新增纯态判断辅助 `internal enum class LobbyCtaVisualState { GUIDE_WAIT, GENERATING, READY_HERO }` + `internal fun resolveLobbyCtaVisualState(activeCount: Int, isGenerating: Boolean): LobbyCtaVisualState` 供单测覆盖。
4. **`PartyImportAndDialogs.kt`（新增，~580–640 行）**：
   - 承接 `DraftRowState`、`PendingPreSessionImport`、`ParticipantDraft.toDraftRowState`、`ChatImportBottomSheet`、`PreSessionDraftConfirmDialog`、`DraftRowPreviewCard`，以及从 `PartyScreen` 主体拆出的 `internal fun PartyQrInviteDialog(...)`。
5. **`PartyScreen.kt`（从 3,817 行瘦身至 ~650–760 行）**：
   - 保留完全不变的 `public fun PartyScreen(...)` 签名（与 `MainActivity.kt` 零改动对接）、全部状态、8 个 `LaunchedEffect`、轮询与算案编排、三阶段路由与 7 处弹层薄接线。

### 二、针对 Pixel 8 实机截图的视觉精修（对齐 Tab 1 品质标准）
1. **统一 Tab 2 顶栏三件套（`PartyTopBarAndCreate.kt`）**：
   - 参照 Tab 1 `TravelTopBar`：外边距与右组间距（`6.dp`）对齐，左侧会话下拉选择器、中间「今天吃什么」与右侧刷新按钮统一为 **严格 `40.dp` 等高、`RadiusControl (4.dp)`、`0.dp` 投影/色调高度**；
   - **修复实机无框刷新图标**：将右侧无框 `IconButton` 替换为 `40.dp × 40.dp` 纯白 `Surface` + `1.dp BorderHairline` 细框（刷新中显示 `16.dp` 轻量 `CircularProgressIndicator`，与 Tab 1 顶栏严丝合缝）。
2. **消除吸底闷重灰块 CTA（`PartyLobbyStage.kt`）**：
   - `Stage1LobbyContent` 吸底按钮按 `resolveLobbyCtaVisualState(activeCount, isGenerating)` 渲染三态：
     - `GUIDE_WAIT`（人数不足 `< 3`）：改为 Tab 1 同款清爽浅纸引导态（`BgCanvas` 底 + `1.dp BorderHairline` + `Icons.Outlined.Group` + `TextMuted` 居中提示 `startPlanButtonLabel(activeCount, false)`），彻底去除闷重暗灰 `WarmStone` 实心块；
     - `GENERATING`（生成中）：浅赤陶淡底 `BrandTint` + `1.dp BrandPrimary.copy(alpha = 0.35f)` + `15.dp` 转圈 + 进度文案（避免生成瞬间闪现闷灰禁用色）；
     - `READY_HERO`（满 3 人可算案）：高对比赤陶橙 **`HeroActionButton`**。
   - 同步微调 `CreateSessionLobbyContent` 模板卡 `tonalElevation = 0.dp`、统一 `BorderHairline` 分隔线，以及名单卡片右上角「+ 添加同伴」与边缘对齐。
3. **新增行为级单测（`PartyLobbyUiStateTest.kt`）**：
   - 覆盖 `resolveLobbyCtaVisualState` 全边界（`0/1/2/3/5` 人 × `isGenerating = false/true`）以及迁移至 `PartyHelpers.kt` 的核心纯函数（`statusLabel`、`timeSlotLabel`、`travelModeLabel`、`hardAvoidLabel`、`computePartyProgress`、`formatFriendlyPartyTime`）回归断言。

### 三、并行编排参数（遵循用户「代理换成 neon」要求）
- 全部编码与验收代理均使用 **Gemini Neon (High)**（`gemini-4-neon-high`），沿用 2 阶段零冲突流水线：
  - **阶段 1（双路并行，暂不动 `PartyScreen.kt`）**：`party-helpers-dialogs`（新建 `PartyHelpers.kt` + `PartyImportAndDialogs.kt`）与 `party-lobby-create`（新建 `PartyTopBarAndCreate.kt` + `PartyLobbyStage.kt` + `PartyLobbyUiStateTest.kt`）；
  - **阶段 2（单路瘦身）**：`party-helpers-dialogs` 瘦身 `PartyScreen.kt` 并完成接线；
  - **阶段 3（独立只读验收 + 模拟器实机复测）**：`verifier` 跑全量单测、Debug 构建、治理检查与行数扫描，并通过已启动的 `Pixel_8` 模拟器装机重截 Tab 2 实机图完成视觉闭环。

- **留待后续切片**：
  - **重构片 3**：Tab 3 助手（`AssistantScreen.kt` 2,879 行拆小模块 + 结构精修）；
  - **重构片 4**：Tab 4 足迹（`FootprintScreen.kt` 4,112 行拆小模块 + 顶部留白与旧票根精修）。

## 不动区与风险
- **不动区**：
  - `MainActivity.kt`、`core/ui/**`、Tab 1/3/4 所有页面、同目录既有独立模块（`PartyEscortAndPoster.kt`、`PartyMapAndPlanSheet.kt`、`PartyMemberSheet.kt`、`PartyEditSessionSheet.kt`、`DecisionWheelSheet.kt`、`StaggeredDepartureCard.kt`、`PartyGenerationProgress.kt`、`PartyTemplatesAndHelpers.kt`、`PlanRecommendation.kt`）、后端 `server/**` 与 H5 `web/**` 均不触碰。
  - 所有被既有单测锁死的公开/内部函数（`buildIsoFromLocalDateTime`、`formatFriendlyPartyTime`、`computePartyProgress`、`startPlanButtonLabel`）保持同包名与原签名 100% 兼容。
- **潜在风险与缓解**：
  - `PartyScreen.kt` 含 8 个 `LaunchedEffect` 和多路回调（如发起人自动入列、预导入建局、编辑同步本机昵称），抽离 4 个写操作 `suspend` 辅助时须原样保留异常捕获、Room 保留 `myNickname` 与 Toast 反馈，不改写业务语义。
  - **实机验证项**：本机 `Pixel_8` 模拟器已就绪，验收完成后可直接 `adb install -r` 并截取最新 Tab 2 实机图对照审图，无盲区。

## 验证方式
1. **Android 全量 JVM 单元测试**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest --no-daemon`
   - 预期：全部套件通过（含新增 `PartyLobbyUiStateTest` 及既有 `PartyTemplatesAndPolishTest`、`PartyFilterAndTimeBehaviorTest` 等全部零回归）。
2. **Android Debug 全量构建**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon`
   - 预期：`BUILD SUCCESSFUL`，0 编译错误与无用 import 警告；5 个文件各控制在 ~540–800 行内。
3. **治理检查 + 模拟器视觉复核**：
   - `rg -n "Icons\.Rounded|999\.dp" android/app/src/main/java/com/gatherpoint/mvp/feature/party` 结果为 0；
   - `node .trellis/bin/cli.js diff-tests` 与 `node .trellis/bin/cli.js spec check` 全绿；
   - 在 `Pixel_8` 模拟器安装新 Debug APK 并重截 Tab 2 聚会大厅，肉眼确认顶栏三件套 `40dp` 齐整 + 吸底浅纸引导态清爽无闷灰，同时刷新桌面 APK。

## 关键文件与接力
- **关键文件**：
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyScreen.kt`（3,817 行瘦身）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyHelpers.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyTopBarAndCreate.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyLobbyStage.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyImportAndDialogs.kt`（新增）
  - `android/app/src/test/java/com/gatherpoint/mvp/PartyLobbyUiStateTest.kt`（新增）
- **治理变更**：无
- **决策与理由**：
  - **严格单向 5 文件拆分（叶子 `PartyHelpers` → 3 个 UI 模块 → `PartyScreen` 瘦身壳）**：与 Tab 1 保持完全一致的模块化范式，消灭 3,817 行上帝文件，同时零改动 `MainActivity` 及 9 个既有同包文件/单测。
  - **顺手清理 4 个 0 引用废弃控件（`WarmSegmentedTwoWay`、`warmTextFieldColors`、`warmFilterChipColors`、`categoryGroupLabel`）**：已全仓核查 0 调用方，避免死代码带进新模块。
  - **编码代理切换为 Gemini Neon (High)**：按用户明确要求执行，沿用阶段 1 双路抽离 + 阶段 2 瘦身 + 阶段 3 独立验收与模拟器截屏闭环。
- **下一步**：待用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start party-modular-ui-overhaul` 进入 `building` 态，启动 Gemini Neon Swarm 实施并在 `Pixel_8` 模拟器上做前后对比视觉验收。
