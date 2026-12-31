# Plan: footprint-modular-ui-overhaul

## 本片目标与改动（一个可独立验收的结果）
完成全端 4 个上帝文件拆解的最后一战：将 **4,249 行的 `FootprintScreen.kt`** 拆分为 **7 个单向无环的精简模块（每文件 <= 790 行）**，同时收紧 Tab 4 首屏纵向留白并将「我的门店清单」升级为默认紧凑单行可展开摘要栏，让极具辨识度的可收藏旧票根手账卡（`FootprintJournalCard`）大幅上移进入首屏黄金视区；全过程保持高德地图 `DisposableEffect` 销毁释放、5 连点版本号彩蛋、`MainActivity.kt` 调用签名及全部既有单测 100% 零破坏。

### 一、7 文件单向无环拆分（同属 `package com.gatherpoint.mvp.feature.footprint`）
```
L0: FootprintModelsAndHelpers.kt（纯 JVM 叶子：数据类、常量与 11 个纯函数，~256 行）
       ▲
L1: FootprintJournalAndMap.kt（旧票根手账卡 + 高德地图卡 + 5 连点底栏，~680 行）
       ▲
L2: FootprintHistoryAndArchive.kt（历史页 + 统计条 + 折叠门店清单，~617 行）
    FootprintManualEntrySheet.kt（补录足迹抽屉 + 地点搜索弹窗，~742 行）
    FootprintEditAndMerchantSheets.kt（编辑足迹抽屉 + 添加门店抽屉，~780 行）
    FootprintSquadEditorSheet.kt（常聚搭子编辑抽屉，~615 行）
       ▲
L3: FootprintScreen.kt（根壳 + 搭子页 + 在线监听，~715 行）
```
1. **`FootprintModelsAndHelpers.kt`（新增，~256 行，零 Compose UI）**：
   - 承接 `SquadMemberProfile`、`VERDICT_WHITELIST` / `VERDICT_WISHLIST` / `VERDICT_BLACKLIST`、`MerchantListSummary`、`HardAvoidOptions`、`TravelModeOptions` 以及全部 11 个纯函数（`summarizeMerchantPreferences`、`validateManualFootprintDraft`、`buildManualFootprintEntity`、`isValidCoordinatePair`、`validateSquadMemberDraft`、`buildSquadBatchParticipants`、`resolveSquadSessionCity`、`decodeSquadMembers`、`encodeSquadMembers`、`internal fun decodeStringList`、`internal fun decodeStringMap`），同包名下零破坏 `MainActivity.kt` 与既有单测导入。
2. **`FootprintJournalAndMap.kt`（新增，~680 行）**：
   - 承接 `internal val RatingOptions`、`internal val MerchantVerdictOptions`、`internal fun warmFieldColors()`、`internal fun HiddenVersionFooter`（原样保留 2000ms 内 5 连点触发逻辑）、`internal fun FootprintJournalCard`（旧票根 `ReceiptCard`）与 `internal fun FootprintMapCard`（原样保留 `onCreate`/`onResume`/`onPause`/`onDestroy` + `destroyOnce` + `bitmap.recycle()` + `setOnTouchListener` 防滑动冲突）+ `LegendDot` + `createDotMarkerBitmap`。
3. **`FootprintHistoryAndArchive.kt`（新增，~617 行）**：
   - 承接 `internal fun FootprintHistoryContent`、`SummaryStatCell`、`ModeChip`、`MerchantListArchiveCard` 及新增纯函数 `internal fun formatMerchantArchiveCollapsedSummary(summary: MerchantListSummary): String`。
4. **`FootprintManualEntrySheet.kt`（新增，~742 行）**：
   - 承接 `internal fun ManualFootprintSheet` 与 `private fun PlaceSearchDialog`。
5. **`FootprintEditAndMerchantSheets.kt`（新增，~780 行）**：
   - 承接 `internal fun EditFootprintSheet` 与 `internal fun AddMerchantPreferenceSheet`。
6. **`FootprintSquadEditorSheet.kt`（新增，~615 行）**：
   - 承接 `private fun travelModeIcon` 与 `internal fun SquadEditorSheet`。
7. **`FootprintScreen.kt`（从 4,249 行瘦身至 ~715 行）**：
   - 保留完全不变的 `public fun FootprintScreen(...)` 签名、`SquadProfilesContent` / `SquadCard`、`rememberIsOnline` / `checkCurrentOnline`、状态与弹层接线，清理无用导入 `Icons.Outlined.Star`。

### 二、Tab 4 首屏视觉呼吸与「旧票根上移」精修
1. **收紧顶部与卡片纵向冗余留白（`FootprintScreen.kt`、`FootprintHistoryAndArchive.kt`、`CityBadgeStrip.kt`）**：
   - `FootprintScreen` 顶部 `GpSegmentedSwitch` 容器收紧为 `padding(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 2.dp)`（不改动 `MainActivity.kt`）；
   - `FootprintHistoryContent` `LazyColumn` 收紧为 `contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)`、`spacedBy(8.dp)`；
   - `SummaryStatCell` 卡片内边距收紧至 `vertical = 8.dp`、竖线 `22.dp`；`CityBadgeStrip` 内边距收紧至 `vertical = 8.dp`、`spacedBy(6.dp)`、印章卡纵向 `5.dp`；`ModeChip` 收紧至 `minHeight = 40.dp`（合计省约 75dp）。
2. **「我的门店清单」升级为默认紧凑单行折叠栏（`FootprintHistoryAndArchive.kt`）**：
   - 默认收起为单行清晰纸面条：`我的门店清单` + `formatMerchantArchiveCollapsedSummary(summary)`（如 `想去 1 · 常去 0 · 避雷 0`）+ 右侧 `展开 ▾`，点击原地平滑展开完整筛选标签与门店操作行（`约人去这` / `转常去` / `转避雷` / 删除，功能 100% 保留）。
   - 此举将第一张锯齿旧票根手账卡（`FootprintJournalCard`）额外上提 **~180–240dp**，首屏直接完整呈现可收藏旧票根！
3. **新增纯逻辑单测（`FootprintArchiveSummaryTest.kt`）**：
   - 覆盖 `formatMerchantArchiveCollapsedSummary`（全零 / 混合计数 / 单项计数无多余分隔符）以及迁移至 `FootprintModelsAndHelpers.kt` 的 `decodeStringList`、`decodeStringMap`、`summarizeMerchantPreferences`、`resolveSquadSessionCity` 回归断言。

### 三、并行编排参数（遵循用户「代理换成 neon」要求）
- 全部编码与验收代理均使用 **Gemini Neon (High)**（`gemini-4-neon-high`），沿用 2 阶段零冲突流水线：
  - **阶段 1（3 路并行抽离，暂不动 `FootprintScreen.kt`）**：
    - `footprint-core-history`：新建 `FootprintModelsAndHelpers.kt`、`FootprintJournalAndMap.kt`、`FootprintHistoryAndArchive.kt`、`FootprintArchiveSummaryTest.kt`，并收紧 `CityBadgeStrip.kt` 纵向留白；
    - `footprint-entry-sheets`：新建 `FootprintManualEntrySheet.kt` + `FootprintEditAndMerchantSheets.kt`；
    - `footprint-squad-sheet`：新建 `FootprintSquadEditorSheet.kt`。
  - **阶段 2（单路瘦身）**：`footprint-core-history` 瘦身 `FootprintScreen.kt` 至 ~715 行并清理无用 import。
  - **阶段 3（独立只读验收 + Pixel 8 终态实机截屏）**：`verifier` 跑全量单测、Debug 构建、治理检查与全仓行数审计，并装入 `Pixel_8` 模拟器重截 Tab 4 首屏确认旧票根完整露面，更新 5 屏同框画廊与桌面 APK。

- **留待后续切片**：无（至此 Android 全端 4 个上帝文件——`TravelScreen`、`PartyScreen`、`AssistantScreen`、`FootprintScreen`——全部完成拆解与暖纸票根级视觉重构）。

## 不动区与风险
- **不动区**：
  - `MainActivity.kt`、`core/ui/**`、Tab 1/2/3 全部文件、同目录 `FootprintRecapSheet.kt` 与 `SharedAlbumSyncHelper.kt`、后端 `server/**` 与 H5 `web/**` 均不触碰。
  - 既有单测 `FootprintWishlistAndManualEntryTest.kt`、`LocationAndSquadBehaviorTest.kt`、`DecisionChartsAndRecapTest.kt` 零修改。
- **潜在风险与缓解**：
  - `FootprintMapCard` 的高德 `MapView` 销毁与 `Bitmap.recycle()` 逻辑以及 `HiddenVersionFooter` 的 5 连点彩蛋必须逐字保真迁入 `FootprintJournalAndMap.kt`，由 `verifier` 重点比对逐行审计。
  - **实机验证项**：本机 `Pixel_8` 模拟器在线，完成后直接装机截取 Tab 4 折叠态与展开态，肉眼确认旧票根已上移至首屏黄金区。

## 验证方式
1. **Android 全量 JVM 单元测试**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest --no-daemon`
   - 预期：全部套件通过（含新增 `FootprintArchiveSummaryTest` 及既有 3 组足迹/搭子/复盘单测与全仓零回归）。
2. **Android Debug 全量构建**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon`
   - 预期：`BUILD SUCCESSFUL`，0 编译错误与无用 import 警告；拆分后的 7 个模块均 `<= 800` 行。
3. **治理检查 + 终态模拟器视觉复核**：
   - `rg -n "Icons\.Rounded|999\.dp" android/app/src/main/java/com/gatherpoint/mvp/feature/footprint` 结果为 0；
   - `node .trellis/bin/cli.js diff-tests` 与 `node .trellis/bin/cli.js spec check` 全绿；
   - 在 `Pixel_8` 模拟器安装新 Debug APK，实机重截 Tab 4 足迹首屏并刷新 5 屏同框对照图与桌面 APK。

## 关键文件与接力
- **关键文件**：
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/FootprintScreen.kt`（4,249 行瘦身）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/FootprintModelsAndHelpers.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/FootprintJournalAndMap.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/FootprintHistoryAndArchive.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/FootprintManualEntrySheet.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/FootprintEditAndMerchantSheets.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/FootprintSquadEditorSheet.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/CityBadgeStrip.kt`（纵向内边距微调）
  - `android/app/src/test/java/com/gatherpoint/mvp/FootprintArchiveSummaryTest.kt`（新增）
- **治理变更**：无
- **决策与理由**：
  - **7 文件分层单向拆分（L0 纯模型 → L1 票根/地图 → L2 历史/4 抽屉 → L3 根壳）**：4,049 行有效代码拆成 6 个会令单文件超 830 行，拆成 7 个可在不割裂单个抽屉 Composable 的前提下令全员严控在 `<= 780` 行且零循环依赖。
  - **「我的门店清单」改为默认单行折叠摘要 + 收紧纵向内边距，不动 `MainActivity.kt`**：既避免扩大跨文件风险，又能让首屏腾出 ~250dp，直接完整展示第一张锯齿旧票根手账卡，同时保留全部门店操作 1 点展开。
  - **全员 Gemini Neon (High) 三路并行抽离**：最大化并行速度且零文件冲突，最后经独立只读验收 + 模拟器实机截屏收官。
- **下一步**：待用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start footprint-modular-ui-overhaul` 进入 `building` 态，立即派发 Gemini Neon Swarm 收官！
