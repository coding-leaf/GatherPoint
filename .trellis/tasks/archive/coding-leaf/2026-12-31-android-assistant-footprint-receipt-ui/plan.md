# Plan: android-assistant-footprint-receipt-ui

## 本片目标与改动（一个可独立验收的结果）
完成 Android 端「暖纸印刷 + 关键票根」改造的最后一环：**Tab 3 助手清爽纸面化 + 「暖白大字厨房备注单」重构**、**Tab 4 足迹可收藏旧票根与城市印章墙**，以及 **全端 `Icons.Rounded`、`999.dp` 胖胶囊与 `16–28.dp` 抽屉/弹窗的终态清零**（含 `DecisionCharts.kt` 收口），使整个 Android 客户端 4 个 Tab 视觉语言彻底统一且与 H5 小票同源。

### 具体改动范围（按 3 组互斥文件划界）
1. **组 A — Tab 3 对话区、富卡片、抽屉、Markdown 与决策图表（`AssistantScreen.kt`、`AssistantRichCards.kt`、`AssistantSheets.kt`、`AssistantMarkdown.kt`、`core/ui/DecisionCharts.kt`）**
   - **`AssistantScreen.kt`**（聊天区保持清爽纸面印刷风，不加厚重锯齿）：
     - 顶部城市/关联聚会/新对话条去除 `999.dp` 胖胶囊，改用 `RadiusControl` / `RadiusTag` + `1.dp BorderHairline` 细框。
     - `EmptyChatCard` / `AssistantToolGridCard` 收紧至 `RadiusCard` / `RadiusControl` + 细框并去 `shadowElevation`；`QuickPromptsRow` 3 处 `GpChoiceChip` 移除显式 `cornerRadius = 999.dp`。
     - `UserChatBubble`：由浅杏色不对称 `16.dp` 胖气泡改为 **炭墨黑 `InkPrimary` + 纯白文字 + `RadiusCard`（`5.dp`）**；`AssistantChatCard` 内部进度胶囊、步骤面板、错误条、商家列表、操作按钮（`存想去`/`导航`/`约这里`）及 `SessionDraftConfirmCard` 全面去 `999.dp`/`14.dp` 改细框印刷风（当展示聚会草稿确认卡时，确认写入按钮升为 `HeroActionButton`）。
     - 底部输入栏（附件预览、添加/发送/语音按钮）收紧至 `RadiusControl`（`4.dp`）+ 细框；3 路附件 `ModalBottomSheet` 显式设置 `RadiusSheet`（`10.dp`），清空记忆 `AlertDialog` 显式设置 `RadiusDialog`（`6.dp`）；全部 ~34 处 `Icons.Rounded` 换 `Icons.Outlined`。
   - **`AssistantRichCards.kt` & `AssistantSheets.kt` & `AssistantMarkdown.kt`**：
     - 天气/通勤富卡片、日期标签、选项行全面收紧至 `RadiusCard`/`RadiusControl`/`RadiusTag` + 细框 + `ReceiptDashedDivider`，纯数字/温度/距离/费用挂 `monoTabularNums()`；`ThreadHistorySheet` / `LinkSessionSheet` / `DraftOriginConfirmSheet` 均显式设置 `RadiusSheet`（`10.dp`）并去除 `999.dp` 按钮；Markdown 引用/代码块/表格收紧至 `RadiusControl`/`RadiusCard`；全部 `Icons.Rounded` 换 `Icons.Outlined`。
   - **`core/ui/DecisionCharts.kt`**：`WeightedScoreStackedBar` 条形裁切由 `999.dp` 收紧为 `RadiusTag`（`3.dp`），`CommuteFairnessChart` 行卡与进度条收紧为 `RadiusCard`/`RadiusTag` + 细框（保留纯构建函数签名不动）。
2. **组 B — Tab 3 拍菜单与「暖白大字厨房备注单」重构（`MenuAndWaiterScreen.kt` + 新增 `KitchenWaiterNoteFormattingTest.kt`）**
   - **`WaiterDietaryCardDialog` 重构（彻底告别黑底血红惊悚风格）**：
     - 严格保留原有双 `DisposableEffect` 自动将 Activity & Dialog 屏幕亮度提至 `0.9f` 并在关闭时恢复原亮度的逻辑，保留 `WaiterCardSummary` 全部 5 项字段展示（`guestCount`、`headline`、`hardAvoidLabels`、`avoidDishNames`、`adjustNotes`）及过敏人工复核提示。
     - 视觉改为 **暖纸底 `BgCanvas (#F6F4EF)` + 居中 `ReceiptCard`（上下矢量锯齿 + 虚线分隔）**：顶部轻提示「已调亮屏幕，直接给服务员看即可」+ 右上角关闭按钮；礼貌醒目的大号深炭黑标题（`TextPrimary #1C1917`）+ `GpMemberTag` 风格「本桌 N 位」标；**过敏/硬忌口** 采用白里微红底（`#FFF8F6`）+ 醒目 `2.dp DangerFg (#B91C1C)` 实框 + 编号 `01/02` + 特大粗体炭黑字；避开菜品与后厨调整备注用虚线分隔清晰呈现；底部「关闭并返回」炭墨主按钮。
     - 抽离纯函数辅助（`formatKitchenNoteGuestBadge`、`formatKitchenNoteHeadline`、`formatKitchenAvoidIndex`）供 JVM 单测验证礼貌中文与无技术术语输出。
   - **`MenuScannerTab` / `MenuModeToggle` / `BucketFilterBar` / `MenuDishCard`**：
     - 移除 4 处 `GpChoiceChip(..., cornerRadius = 999.dp)` 显式覆写；收紧错误条、菜品桶筛选（去 `shadowElevation`）、菜品价格/状态标（`999.dp → RadiusTag`）与服务员备注框；按「每屏唯一赤陶橙 CTA」原则，将吸底「出示用餐忌口备注单」设为唯一 **`HeroActionButton`**，「拍照识别」用炭墨 `PrimaryActionButton`；全部 `Icons.Rounded` 换 `Icons.Outlined`。
   - **`KitchenWaiterNoteFormattingTest.kt`（新增 JVM 单测）**：验证人数徽标、礼貌默认标题兜底、零位补齐序号及无开发/惊悚术语断言。
3. **组 C — Tab 4 足迹可收藏旧票根、城市印章墙与复盘抽屉（`FootprintScreen.kt`、`CityBadgeStrip.kt`、`FootprintRecapSheet.kt`）**
   - **`FootprintScreen.kt`**：
     - 顶部快捷操作「记一笔足迹」升级为足迹页唯一 **`HeroActionButton`**（保留「添加门店」为白底细框 `SecondaryActionButton`）；统计数字挂 `monoTabularNums()`；视图切换 `ModeChip` 去 `shadowElevation` 改 `RadiusControl` + 细框。
     - **`FootprintJournalCard` 升级为可收藏「旧票根」**：换用 **`ReceiptCard`**（上下矢量锯齿 + `tearLabel = "聚会备忘"` + `stubContent` 承载同步相册/复盘入口）+ **`ReceiptStampBadge`** 呈现评分/结论印章 + `RadiusControl` 细框合照条 + 虚线账单信息行（时间/地点/人数/人均费用）；清除底栏操作按钮的 `999.dp` 胶囊。
     - `MerchantListArchiveCard` & `SquadEditorSheet` 移除显式 `cornerRadius = 999.dp` 及 `999.dp` 门店动作胶囊；所有 5 个抽屉与弹窗（`EditFootprintSheet`、`ManualFootprintSheet`、`AddMerchantPreferenceSheet`、`PlaceSearchDialog`、`SquadEditorSheet` 及顶层 `AlertDialog`）显式统一为 `RadiusSheet`（`10.dp`）与 `RadiusDialog`（`6.dp`），输入/照片/结果行收紧至 `RadiusControl` + 细框；全部 ~55 处 `Icons.Rounded` 换 `Icons.Outlined`。
     - 严格保留 `FootprintMapCard` 高德地图生命周期（`DisposableEffect` / `destroyOnce` / bitmap recycle）、`HiddenVersionFooter` 5 连点彩蛋及所有被单测导入的纯逻辑函数。
   - **`CityBadgeStrip.kt`**：将探索徽章条升级为 **盖章质感城市/统计印章墙**（`PorcelainCard` 纸面底 + 3 枚虚线细框轻度交替倾斜印章卡片 + `monoTabularNums()` 数值 + `Icons.Outlined.Explore`；保留 `buildFootprintExplorationSummary` 不动）。
   - **`FootprintRecapSheet.kt`**：`ModalBottomSheet` 由 `24.dp → RadiusSheet`（`10.dp`），复盘卡采用清爽虚线纸面层次，5 处 `Icons.Rounded` 换 `Icons.Outlined`（保留 `buildLocalFootprintRecap` 不动）。

- **留待后续切片**：无（本片完成后，Android 4 Tab + 公共组件 + 分享海报 + 厨房备注单的「纸面印刷 + 关键票根」全量改造即全部收官）。

## 不动区与风险
- **不动区**：
  - `Theme.kt`（保留既有 `WaiterBg`/`WaiterFg`/`WaiterAlert`/`WaiterAlertBg` 定义以防外部引用破坏）、`ReceiptComponents.kt`、`GpComponents.kt`、`MainActivity.kt`、`feature/travel/**`、`feature/party/**`、桌面微件 `GatherPointWidget.kt`、后端 `server/**` 与 H5 `web/**` 均不触碰。
  - 纯逻辑与既有单测依赖文件（`AssistantThreadHelpers.kt`、`SessionDraftMerge.kt`、`SharedAlbumSyncHelper.kt` 及 `FootprintScreen`/`CityBadgeStrip`/`FootprintRecapSheet`/`DecisionCharts`/`AssistantMarkdown`/`AssistantRichCards` 中全部被单测导入的数据类与纯函数）严格保持签名与行为不变。
- **潜在风险与缓解**：
  - `FootprintScreen.kt`（4,112 行）与 `AssistantScreen.kt`（2,879 行）体量较大，改造严格限制在 Compose UI 外观/形状/图标层，不动业务状态流、SSE 聊天、EXIF 照片落盘与高德地图生命周期。
  - `WaiterDietaryCardDialog` 亮屏模式改为暖白纸底后，在餐厅弱光环境本身已极亮且易读，保留 `0.9f` 自动提亮 + `onDispose` 恢复机制确保离开弹窗后不残留刺眼亮度。
  - **已知未自动测项**：全 4 Tab、暖白「用餐忌口备注单」在真机亮屏下的清晰度、以及足迹旧票根与城市盖章墙在 360dp 窄屏上的实机观感，需装机到模拟器/真机后目视验收。

## 验证方式
1. **Android 全量 JVM 单元测试**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest --no-daemon`
   - 预期：全部套件通过（含新增 `KitchenWaiterNoteFormattingTest` 与既有 `AssistantFlowAndImageTest`、`FootprintWishlistAndManualEntryTest`、`LocationAndSquadBehaviorTest`、`DecisionChartsAndRecapTest`、`EphemeralCameraBehaviorTest` 等全量零回归）。
2. **Android Debug 全量构建**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon`
   - 预期：`BUILD SUCCESSFUL`，无编译报错与新增无用 import 警告。
3. **全仓终态静态清零与治理核查**：
   - `rg -n "Icons\.Rounded" android/app/src/main/java/com/gatherpoint/mvp` 结果为 **0 条**（全 App 彻底清零 `Icons.Rounded`）；
   - 核查本片 9 个文件无残留 `20.dp`/`24.dp` 胖抽屉圆角、无残留 `999.dp` 胖胶囊标签/按钮、无 `WaiterBg` 黑底血红引用且无开发术语泄露；
   - 运行 `node .trellis/bin/cli.js diff-tests` 与 `node .trellis/bin/cli.js spec check` 全部通过。

## 关键文件与接力
- **关键文件**：
  - 组 A（Tab 3 对话与图表）：`feature/assistant/AssistantScreen.kt`、`AssistantRichCards.kt`、`AssistantSheets.kt`、`AssistantMarkdown.kt`、`core/ui/DecisionCharts.kt`
  - 组 B（Tab 3 拍菜单与暖白厨房备注单）：`feature/assistant/MenuAndWaiterScreen.kt`、`test/.../KitchenWaiterNoteFormattingTest.kt`（新增）
  - 组 C（Tab 4 足迹旧票根与印章墙）：`feature/footprint/FootprintScreen.kt`、`CityBadgeStrip.kt`、`FootprintRecapSheet.kt`
- **治理变更**：无
- **决策与理由**：
  - **按 3 组严格互斥文件并行实施（组 A 5 文件 / 组 B 菜单与备注单重绘 + 单测 / 组 C 足迹 3 文件）**：各组工作量均衡、无跨组编辑冲突，便于沿用 Swarm + Gemini Helium 三路并行与独立只读验收。
  - **保留 `Theme.kt` 中 `Waiter*` 常量定义但从 `WaiterDietaryCardDialog` 彻底摘除**：零破坏任何潜在外部引用，同时实现礼貌清爽的暖白纸面大字厨房备注单。
  - **顺带收口 `DecisionCharts.kt` 的 `999.dp` / `12.dp` 圆角**：作为全仓最后一处残留旧圆角的公共组件，一并归入组 A 完成全 App 终态统一。
- **下一步**：待用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start android-assistant-footprint-receipt-ui` 进入 `building` 态（可按用户指示继续以 Swarm 派发 Gemini Helium 3 路并行编码 + 独立只读验收）。
