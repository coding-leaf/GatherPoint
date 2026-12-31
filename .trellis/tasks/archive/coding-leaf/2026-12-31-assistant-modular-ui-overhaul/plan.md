# Plan: assistant-modular-ui-overhaul

## 本片目标与改动（一个可独立验收的结果）
将 2,895 行的「上帝文件」`AssistantScreen.kt` 拆分为 **4 个单向无环的精简模块（每文件 <= 780 行）**，统一微调 Tab 3 对话页工具栏与输入栏的像素级对齐，并修复 Pixel 8 模拟器实机视觉验收在 `MenuAndWaiterScreen.kt` 捕获的 2 处真实瑕疵（拍菜单吸底禁用态呈闷重 `WarmStone` 灰块；非过敏忌口如「不吃辣 / 清真」误标为 `过敏 · 严禁`），同时保持全部 SSE 流式对话、HITL 聚会草稿确认、同城 GPS 透传、401/404 自动解绑、阅后即焚拍图、屏幕自动亮屏与既有单测 100% 等价。

### 一、4 文件单向无环拆分（同属 `package com.gatherpoint.mvp.feature.assistant`）
```
AssistantChatHelpers.kt（叶子模块：数据模型、纯函数、SSE 事件归约、HITL 写操作协程）
   ▲                             ▲
AssistantChatChrome.kt     AssistantChatCards.kt
   ▲                             ▲
   └──────────────┬──────────────┘
          AssistantScreen.kt（瘦身主壳 <= 720 行）
```
1. **`AssistantChatHelpers.kt`（新增，~525 行，零 Compose UI）**：
   - 承接 `ASSISTANT_PREFS_NAME`/`KEY_THREAD_ID`/`KEY_THREAD_HISTORY_JSON`、`LiveCheckStep`、`ChatBubbleState`、纯函数（`normalizeTargetTimeWithOffset`、`timeSlotLabel`、`travelModeLabel`、`internal fun hardAvoidLabel`、`friendlyErrorMessage`、`buildSystemSpeechIntent`、`mapHistoryMessagesToBubbles`）、纯 SSE 归约函数 `internal fun applyAiStreamEventToBubble(...)` 以及抽离的 `suspend` 业务操作（`executeConfirmSessionDraftRequest` 同时清理未读局部变量 `isActualUpdate`、`createPartySessionFromPoi`）。
2. **`AssistantChatChrome.kt`（新增，~630 行）**：
   - 承接 `AssistantUtilityStrip`、`AssistantHistoryNoticeBar`、`EmptyChatCard`、`AssistantToolGridCard`、`QuickPromptsRow`、`AssistantComposerBar`。
   - **像素级精修**：
     - 顶部工具栏（`关联聚会` / `已关联`、`+ 新对话`、`历史` / `清空` 图标键）全部统一为严格 **`32.dp` 等高** + `RadiusControl` + `6.dp` 间距；
     - 底部输入栏增加顶部 **`1.dp BorderHairline`** 分隔线，左右「添加附件 / 发送 / 语音」按钮与 `GpInputField` 统一对齐为 **`44.dp` 等高**，附件缩略图关闭键收紧至 `36.dp` 与 `40.dp` 缩略图对称。
3. **`AssistantChatCards.kt`（新增，~755 行）**：
   - 承接 `UserChatBubble`、`AssistantChatCard`、`AssistantPoiRow`、`SessionDraftConfirmCard`、`DraftParticipantRow`（保持清爽纸面风，不加厚重锯齿）。
4. **`AssistantScreen.kt`（从 2,895 行瘦身至 ~675 行）**：
   - 保留完全不变的 `public fun AssistantScreen(...)` 签名、精简 `LifeChatSubTab`（状态、3 个 `LaunchedEffect`、相机/相册/语音启动器、SSE 与抽屉接线）及 `AssistantAttachmentChoiceSheet` / `AssistantClearMemoryDialog`，并清理无用导入 `SecondaryActionButton`。

### 二、`MenuAndWaiterScreen.kt` 两处实机视觉与文案精修（最小精准改动）
1. **拍菜单吸底禁用态浅纸化（`MenuScannerTab`）**：
   - 当 `effectiveWaiterCard == null` 时，不再渲染闷重暗灰 `WarmStone` 禁用按钮，改为与 Tab 1/Tab 2 一致的清爽浅纸引导态（`Surface(BgCanvas + 1.dp BorderHairline + RadiusControl + minHeight 44.dp)`，居中 `Icons.Outlined.Visibility` + `TextMuted` `"先选忌口或拍菜单，生成用餐忌口备注单"`），省去下方多余提示行；当 `effectiveWaiterCard != null` 时切回高对比赤陶橙 **`HeroActionButton("出示用餐忌口备注单")`**。
2. **厨房备注单「过敏 vs 重点忌口」语义精准化（`WaiterDietaryCardDialog`）**：
   - 新增纯函数 `internal fun formatKitchenAvoidCategoryLabel(label: String): String`：命中过敏关键词（`过敏`、`allergy`、`花生`、`坚果`、`芒果`、`麸质`、`乳糖`、`蚕豆`）返回 **`"过敏 · 严禁"`**，其余饮食/宗教忌口（`不吃辣`、`清真`、`素食`、`不吃牛羊`、`不喝酒`、`不吃海鲜`、`不吃香菜` 等）返回 **`"重点忌口 · 严禁"`**，避免把「不吃辣」「清真」误标为过敏。

### 三、新增可证伪单元测试（`AssistantChatAndKitchenPolishTest.kt`）
- 覆盖 `formatKitchenAvoidCategoryLabel`（花生过敏/坚果/乳糖 → `过敏 · 严禁`；不吃辣/清真/素食/不喝酒 → `重点忌口 · 严禁`）；
- 覆盖 `applyAiStreamEventToBubble` 纯 SSE 归约（`StepStart` / `StepDone` / `TextDelta` 累加 / `PoiCards` / `Degradation` / `Done` / `Error`）；
- 覆盖迁移至 `AssistantChatHelpers.kt` 的 `hardAvoidLabel`、`friendlyErrorMessage`、`timeSlotLabel`、`travelModeLabel` 回归断言。

### 四、并行编排参数（遵循用户「代理换成 neon」要求）
- 全部编码与验收代理均使用 **Gemini Neon (High)**（`gemini-4-neon-high`），沿用 2 阶段零冲突流水线：
  - **阶段 1（双路并行，暂不动 `AssistantScreen.kt`）**：`assistant-helpers-menu`（新建 `AssistantChatHelpers.kt`、精修 `MenuAndWaiterScreen.kt` 2 处并新建 `AssistantChatAndKitchenPolishTest.kt`）与 `assistant-chrome-cards`（新建 `AssistantChatChrome.kt` + `AssistantChatCards.kt`）；
  - **阶段 2（单路瘦身）**：`assistant-helpers-menu` 瘦身 `AssistantScreen.kt` 并完成接线；
  - **阶段 3（独立只读验收 + Pixel 8 实机截屏复核）**：`verifier` 跑全量单测、Debug 构建、治理检查与行数审计，并装入 `Pixel_8` 模拟器复核 Tab 3 对话栏、拍菜单浅纸引导态与「重点忌口 · 严禁」备注单，更新同框对照图与桌面 APK。

- **留待后续切片**：
  - **重构片 4（最终重构片）**：Tab 4 足迹（`FootprintScreen.kt` 4,112 行拆小模块 + 顶部留白收紧与全 4 Tab 终态验收）。

## 不动区与风险
- **不动区**：
  - `MainActivity.kt`、`core/ui/**`、Tab 1/2/4 全部文件、同目录纯逻辑与富卡文件（`AssistantRichCards.kt`、`AssistantSheets.kt`、`AssistantMarkdown.kt`、`AssistantThreadHelpers.kt`、`SessionDraftMerge.kt`）、后端 `server/**` 与 H5 `web/**` 均不触碰。
  - `MenuAndWaiterScreen.kt` 中相机拍照、内存瞬时编码、双 `DisposableEffect` 亮屏 `0.9f` 恢复与 5 项 `WaiterCardSummary` 字段严格保持不动；既有单测 `AssistantFlowAndImageTest.kt` 与 `KitchenWaiterNoteFormattingTest.kt` 零修改。
- **潜在风险与缓解**：
  - SSE 事件归约涉及 `messages` 状态列表中多条消息按 ID 就地更新与 `retryImageBytes` 清理；抽离 `applyAiStreamEventToBubble` 为纯函数后由单测验证所有事件分支，`LifeChatSubTab` 中保留精确的 `updateMessage` 与成功释图逻辑。
  - **实机验证项**：本机 `Pixel_8` 模拟器已在线，完成后将直接安装最新 Debug APK 复核 Tab 3 三张实机画面并更新同框对比画廊。

## 验证方式
1. **Android 全量 JVM 单元测试**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest --no-daemon`
   - 预期：全部套件通过（含新增 `AssistantChatAndKitchenPolishTest` 及既有 `AssistantFlowAndImageTest`、`KitchenWaiterNoteFormattingTest` 等全量零回归）。
2. **Android Debug 全量构建**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon`
   - 预期：`BUILD SUCCESSFUL`，0 编译错误与无用 import 警告；拆分后的 4 个模块均 `<= 780` 行。
3. **治理检查 + 模拟器视觉复核**：
   - `rg -n "Icons\.Rounded|999\.dp" android/app/src/main/java/com/gatherpoint/mvp/feature/assistant` 结果为 0；
   - `node .trellis/bin/cli.js diff-tests` 与 `node .trellis/bin/cli.js spec check` 全绿；
   - 在 `Pixel_8` 模拟器安装新 Debug APK，实机重截 Tab 3 对话、拍菜单浅纸引导态与「重点忌口 · 严禁」厨房备注单并刷新同框对照图与桌面 APK。

## 关键文件与接力
- **关键文件**：
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantScreen.kt`（2,895 行瘦身）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantChatHelpers.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantChatChrome.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantChatCards.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/MenuAndWaiterScreen.kt`（精准 2 处精修）
  - `android/app/src/test/java/com/gatherpoint/mvp/AssistantChatAndKitchenPolishTest.kt`（新增）
- **治理变更**：无
- **决策与理由**：
  - **4 文件单向拆分（`AssistantChatHelpers` 叶子 → `AssistantChatChrome` / `AssistantChatCards` → `AssistantScreen` 瘦身壳）**：与 Tab 1/Tab 2 架构完全同构，消灭 2,895 行上帝文件且保持 `MainActivity` 与 `MenuAndWaiterScreen`（`hardAvoidLabel`）零外部改动。
  - **把 `applyAiStreamEventToBubble` 与 `formatKitchenAvoidCategoryLabel` 抽为纯函数**：既为 `AssistantScreen` 瘦身，又补上 SSE 流式归约与过敏/忌口分级的确定性 JVM 单测。
  - **全员 Gemini Neon (High)**：延续用户指定模型偏好，2 阶段零冲突流水线 + 独立只读验收 + 模拟器实机复测闭环。
- **下一步**：待用户确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start assistant-modular-ui-overhaul` 进入 `building` 态，立即派发 Gemini Neon Swarm 实施并实机验收。
