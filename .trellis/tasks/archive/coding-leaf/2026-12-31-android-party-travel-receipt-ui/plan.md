# Plan: android-party-travel-receipt-ui

## 本片目标与改动（一个可独立验收的结果）
在切片 1 已落地的「暖纸印刷 + 矢量票根组件库」之上，完成 **Tab 2（聚会全流程 + 分享海报）** 的核心小票票根化升级，以及 **Tab 1（出行）** 的轻账单风精修，使两个最高频核心页面彻底摆脱局部残留的大圆角（`12–24.dp`）、胖胶囊（`999.dp`）、软阴影与 `Icons.Rounded.*`，并严格执行「每屏唯一赤陶橙主 CTA + 炭墨常规操作 + 白底细框辅助」「零开发术语」「纯数字 `monoTabularNums()`」与轻量化「我」标签规范。

### 具体改动范围（按 3 组互斥文件划界）
1. **Tab 2 聚会大厅与发起/成员表单（`PartyScreen.kt`、`PartyGenerationProgress.kt`、`PartyMemberSheet.kt`、`PartyEditSessionSheet.kt`）**
   - **`PartyScreen.kt`**：
     - 顶部会话切换栏（`PartyTopSwitcherBar`）：移除 `999.dp` 胖胶囊与 `shadowElevation = 2.dp`，改用 `RadiusControl` / `RadiusTag` 扁平细框控件 + `Icons.Outlined.*`。
     - 发起聚会页（`CreateSessionLobbyContent`）：快捷模板卡与城市/时间行圆角收紧至 `RadiusCard`/`RadiusControl` + 细框；「我的参与信息」采用 `GpMemberTag(isSelf = true)`；底部唯一主 CTA「发起聚会」升级为 **`HeroActionButton`**。
     - 大厅局单页（`Stage1LobbyContent`）：主概览卡升级为 **`ReceiptCard`**（上下矢量锯齿 + 可选底部快捷操作撕票区）+ **`ReceiptStampBadge`**（如「收集中」「吃完顺便玩」斜盖双框印章）+ **`ReceiptLedgerBox` / `ReceiptLedgerRow`**（城市、时间、天气、进度虚线账单，纯数字/时间挂 `monoTabularNums()`）；`ParticipantRowCard` 中本人标换为 **`GpMemberTag(text = "我", isSelf = true)`**；进度条去 `999.dp` 改为 `RadiusTag`；吸底操作栏去掉 `shadowElevation = 6.dp` 改用顶 `1.dp BorderHairline`，其中 `startPlanButtonLabel(...)` 升级为本屏唯一 **`HeroActionButton`**（冲突放宽按钮保留默认炭墨 `PrimaryActionButton`）。
     - 二维码弹窗（`20.dp → RadiusDialog` + 细框）、`ChatImportBottomSheet` / `PreSessionDraftConfirmDialog`（`20.dp → RadiusSheet`）、`DraftRowPreviewCard` / `DismissibleErrorBanner` / `WarmSegmentedTwoWay` 全面去 `999.dp`/`14.dp` 改细框。
   - **`PartyGenerationProgress.kt`**：进度条 `999.dp → RadiusTag`（`3.dp`），百分比数字挂 `monoTabularNums()`。
   - **`PartyMemberSheet.kt` & `PartyEditSessionSheet.kt`**：`ModalBottomSheet` 统一显式设置 `shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet)`（`10.dp`），`LandmarkSearchDialog` 收紧至 `RadiusDialog`（`6.dp`），行容器与出行方式块统一 `RadiusControl` + 细框，预算标签去 `999.dp`；全量 `Icons.Rounded` 换 `Icons.Outlined`。
2. **Tab 2 聚会护航票根、小票海报、方案页与转盘（`PartyEscortAndPoster.kt`、`StaggeredDepartureCard.kt`、`PartyMapAndPlanSheet.kt`、`DecisionWheelSheet.kt`）**
   - **`PartyEscortAndPoster.kt`**：
     - 顶部已成局护航卡（`PartyEscortStage`）升级为完整 **`ReceiptCard`**（上下矢量锯齿 + **`ReceiptStampBadge`**「已定局 / 已结束」+ **`ReceiptLedgerBox`** 展示正餐、时间、人均、续摊与天气 + 真镂空撕票线 `tearLabel = "凭单集合"` + `stubContent` 内含预览图、`ReceiptBarcode` 与本屏唯一 **`HeroActionButton("一键高德导航")`**）。
     - 打卡状态行去 `999.dp` 改 `RadiusControl` 细框按钮；3 列快捷卡片 `EscortQuickActionTile` 收紧为 `RadiusCard` + `1.dp BorderHairline`（去 `shadowElevation`）；「结束聚会」保持默认炭墨 `PrimaryActionButton`。
     - `AfterPartyBottomSheet`（`20.dp → RadiusSheet`）、群推送/结束确认弹窗（`20.dp → RadiusDialog`）、`EscortVenuePreviewMap`（地图裁剪 `RadiusControl`，悬浮导航按钮去 `999.dp` 模糊阴影改为 `RadiusControl` + `BorderHairline`）。
     - **`generateAndSavePoster` 分享海报重绘**：替换旧版橙色渐变头 + `36f` 大圆角白卡，改绘 **暖纸底（`#F6F4EF`）+ 纯白热敏小票主体 + 矢量锯齿上下边（直接复用 `computeSawtoothCount` / `computeSawtoothVertices`）+ 虚线分隔 + 微倾双框印章（「已定局」）+ 正餐/续摊/座位/成员清单 + 底部矢量条形码（复用 `computeReceiptBarcodeBars`）**；抽离纯函数海报元数据/编号格式化辅助供 JVM 单测覆盖。
   - **`StaggeredDepartureCard.kt`**：行容器去 `12.dp` 改为 `ReceiptLedgerBox` / `ReceiptDashedDivider` 轻账单行，`isMe` 标换 `GpMemberTag(isSelf = true)`，建议出发时刻挂 `monoTabularNums()`。
   - **`PartyMapAndPlanSheet.kt`**：地图悬浮按钮与天气条去 `999.dp`/`14.dp` 大阴影改 `RadiusControl` + `BorderHairline`；可拖拽底抽屉收紧至 `RadiusSheet`（`10.dp` + 顶细线）与矩形拖手；排序条与筛选/转盘入口去 `999.dp`；`PoiThumbnail56` 圆角收紧至 `RadiusControl`（`4.dp`）；`PlanFilterBottomSheet` / `PlanDetailBottomSheet` 均收紧为 `RadiusSheet`（`10.dp`），详情确认 CTA「确定这套方案」设为抽屉内唯一 **`HeroActionButton`**。
   - **`DecisionWheelSheet.kt`**：`ModalBottomSheet` 由 `24.dp → RadiusSheet`（`10.dp`），全换 `Icons.Outlined`，开始抽签主按钮用 **`HeroActionButton`**。
3. **Tab 1 出行轻账单精修（`TravelScreen.kt`、`UpcomingPartyBanner.kt`、`PackingAdviceBar.kt`、`UpcomingHolidaySheet.kt`）**
   - **`TravelScreen.kt`**：
     - 顶栏城市选择与节假日入口去 `999.dp` 和 `shadowElevation` 改为 `RadiusControl`/`RadiusTag` 扁平细框 + `Icons.Outlined`。
     - `OutingDecisionCard` 保持清爽**轻账单风（不加厚重锯齿）**：大温度与时钟/最高最低温挂 `monoTabularNums()`，区块间用 `ReceiptDashedDivider` 分隔；`AqiCompactPill` 由 `999.dp → RadiusTag`。
     - 「约人去这 / 发起多人聚会」（`InvitePartyPillButton`）升级为首页唯一**赤陶橙 Hero CTA**（紧凑 `RadiusControl` 形态），查路线/导航保持炭墨或白底细框。
     - `CommuteInputCard`、`RouteEndpointRow`、`QuickPlacesBar`、`RecommendedCommuteCard`、`CompactAlternativeRow`、`NearbyAmenitiesSection`（4 列便民方块 `RadiusControl` + 细框）、`NearbyFacilityRow` 统一收紧圆角至 `RadiusCard`/`RadiusControl` 并用 `ReceiptDashedDivider` 串联；所有 Dialog（常去地点、天气预警、`LandmarkSearchDialog`）统一 `RadiusDialog`（`6.dp`）+ 细框去厚重阴影。
   - **`UpcomingPartyBanner.kt`、`PackingAdviceBar.kt`、`UpcomingHolidaySheet.kt`**：分别收紧为 `RadiusCard`/`RadiusTag`/`RadiusSheet`（`10.dp`）+ 细框，全部 `Icons.Rounded` 换 `Icons.Outlined`。
4. **行为级单元测试补强**
   - 新增/扩展单元测试 `PartyReceiptPosterFormattingTest.kt`：覆盖小票海报条形码种子回退（`shareCode` 优先、空则回退 `sessionId`）、局号展示格式化、无技术术语泄露等纯逻辑断言；确保全部 7 个涉及 `feature/party` 与 `feature/travel` 的既有单测零回归。

- **留待后续切片**：
  - **切片 3**：Tab 3（`MenuAndWaiterScreen` 将黑底血红服务员忌口卡重构为礼貌高对比暖白「大字厨房备注单」，`AssistantScreen` / `AssistantRichCards` / `AssistantSheets` 去大圆角）+ Tab 4（`FootprintScreen` / `FootprintRecapSheet` / `CityBadgeStrip` 升级为可收藏旧票根与城市盖章墙）+ 全端 `Icons.Rounded` 终态清零。

## 不动区与风险
- **不动区**：
  - 纯业务/测试依赖文件 `PartyTemplatesAndHelpers.kt`、`PlanRecommendation.kt` 的所有公开函数签名与返回文案（含被单测锁死的邀请话术与 `startPlanButtonLabel`）严格不动。
  - Tab 3（`feature/assistant/**`）、Tab 4（`feature/footprint/**`）、`core/ui/Theme.kt`、`core/ui/ReceiptComponents.kt`、`core/ui/GpComponents.kt`、桌面微件 `GatherPointWidget.kt`、后端 `server/**` 与 H5 `web/**` 均不触碰。
  - 既有高德 `MapView` 生命周期隔离（`isTabActive`）、异地定位防弹回逻辑与全部导航/打卡/海报存储路径严格保持不变。
- **潜在风险与缓解**：
  - `PartyScreen.kt`（3,679 行）与 `TravelScreen.kt`（3,232 行）篇幅较大，改图标与圆角时严禁触动状态变量、协程流或业务逻辑分支，聚焦纯 UI 样式、形状、细框与组件替换。
  - 分享海报 `generateAndSavePoster` 在 `Dispatchers.Default` 离屏绘制 1080px Bitmap，需保证锯齿顶点缩放、长店名截断与动态高度计算在含/不含续摊及多成员时都不越界裁切。
  - **已知未自动测项**：实机/模拟器上的 Compose 页面排版密度（含 360dp 窄屏下 `ReceiptCard` 锯齿与撕票行、4 列便民方块、生成的 PNG 海报图目视效果）需安装 Debug APK 后目视复核。

## 验证方式
1. **Android 全量 JVM 单元测试**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest --no-daemon`
   - 预期：全部套件通过（包含 7 个涉及 `feature/party` & `feature/travel` 的既有单测及新增 `PartyReceiptPosterFormattingTest`）。
2. **Android Debug 全量构建**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon`
   - 预期：`BUILD SUCCESSFUL`，无编译报错与新增无用 import 警告。
3. **静态质量与治理核查**：
   - `rg` 扫描 `feature/party/**` 与 `feature/travel/**` 确认零残留 `Icons.Rounded`、零 `20.dp`/`24.dp` 胖抽屉圆角、零无意义的 `999.dp` 胖胶囊（地图圆点 marker 等必要几何除外）且无开发术语泄露；
   - 运行 `node .trellis/bin/cli.js diff-tests` 与 `node .trellis/bin/cli.js spec check` 核验门禁通过。

## 关键文件与接力
- **关键文件**：
  - 组 A（聚会核心与表单）：`feature/party/PartyScreen.kt`、`PartyGenerationProgress.kt`、`PartyMemberSheet.kt`、`PartyEditSessionSheet.kt`
  - 组 B（聚会护航/海报/方案/转盘）：`feature/party/PartyEscortAndPoster.kt`、`StaggeredDepartureCard.kt`、`PartyMapAndPlanSheet.kt`、`DecisionWheelSheet.kt`、`test/.../PartyReceiptPosterFormattingTest.kt`（新增）
  - 组 C（Tab 1 出行轻账单）：`feature/travel/TravelScreen.kt`、`UpcomingPartyBanner.kt`、`PackingAdviceBar.kt`、`UpcomingHolidaySheet.kt`
- **治理变更**：无
- **决策与理由**：
  - **按 3 组严格互斥文件并行编排（组 A / 组 B / 组 C）**：调研确认 `PartyEscortAndPoster.kt` 依赖的 `PoiThumbnail56` 与 `StaggeredDepartureCard` 同在组 B，且跨组调用签名均不改变，若用户启用 `/swarm`（如沿用 Gemini Helium 编码 + 独立只读 `verifier` 验收），可零冲突并行推进。
  - **Tab 1 保持轻账单不加锯齿，Tab 2 大厅/护航/海报用完整锯齿票根**：遵循此前已对齐的视觉克制方案，兼顾首页高频扫描效率与聚会场景的仪式感记忆点。
  - **分享海报直接复用 `ReceiptComponents.kt` 纯几何函数**：保证端内护航票根与导出 PNG 海报的锯齿比例、条形码视觉完全同源，避免两套绘制公式漂移。
- **下一步**：待用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start android-party-travel-receipt-ui` 进入 `building` 态（可按用户指示继续以 Swarm 派发 Gemini Helium 3 路并行编码 + 独立只读验收）。
