# Plan: android-paper-receipt-foundation

## 本片目标与改动（一个可独立验收的结果）
将 Android 端底层视觉骨架从「大圆角 + 软阴影 + 满屏橙块/胖胶囊 + Rounded 图标」收紧为与 H5 同源的「**暖纸印刷 + 矢量票根基础体系**」，在不破坏任何既有业务页面调用签名的前提下，让全端复用的基础卡片、按钮、输入框、标签、分段切换、底部导航与公共选点弹窗立刻呈现清爽利落的纸面印刷质感，并为后续切片提供像素对齐的矢量票根组件库。

### 具体改动范围
1. **设计 Token 与基础视觉组件收紧（`core/ui/Theme.kt`）**
   - 保留既有颜色常量名向后兼容（217+ 处引用零破坏），新增纸面印刷语义辅助：`BorderHairline`（`WarmStone #D6CFC4`）、`BorderTintedSubtle`（`Color(0x221C1917)`）、`HeroAccent`（`BrandPrimary #C2410C`）、`InkPrimary`（`TextPrimary #1C1917`）、`PaperReceiptBg`（`BgSurface #FFFFFF`）与圆角常量 `RadiusCard = 5.dp`、`RadiusControl = 4.dp`、`RadiusTag = 3.dp`、`RadiusSheet = 10.dp`。
   - 新增 `TextStyle.monoTabularNums()`（`FontFamily.Monospace + fontFeatureSettings = "tnum"`），明确规范：**仅用于纯数字/金额/时间/编号**，含中文正文维持 `tabularNums()` 避免国产 ROM 等宽中文字体回退发虚。
   - `PorcelainCard`：圆角由 `14.dp` 收紧至 `5.dp`，去除软阴影（`shadowElevation = 0.dp`），改为默认 `1.dp` 清晰细边框（白/暖纸底用 `WarmStone`，带语义浅底色如 `SafeBg`/`WarnBg`/`BrandTint` 时自动用 `BorderTintedSubtle` 防边框突兀；`selected = true` 保留 `1.5.dp BrandPrimary` 高亮）。
   - 三级按钮体系落地：
     - `PrimaryActionButton` 新增可选参数 `isHero: Boolean = false`（保持 36 处既有调用完全兼容）：默认常规主操作采用 **炭墨黑 `#1C1917`** + `4.dp` 圆角；`isHero = true` 时采用 **赤陶橙 `#C2410C`**；同步提供语义封装 `HeroActionButton(...)` 供每屏唯一的最高优先级 CTA 调用。
     - `SecondaryActionButton` 改为 **纯白纸底 `#FFFFFF` + `1.dp WarmStone` 细框** + `4.dp` 圆角（禁用态 `BgSubtle` 浅框）。
   - `WarmPill`：圆角由 `999.dp` 胖胶囊收紧为 `3.dp` 印刷小标签 + `1.dp` 对应语义淡细框（保持 `text` 首位参数与全部 5 个 `WarmPillTone` 兼容）。
   - `MissingPhotoPlaceholder`：默认图标由 `Icons.Rounded.Restaurant` 改为 `Icons.Outlined.Restaurant`，默认圆角收紧至 `4.dp`，暖灰纸底 + `1.dp` 细框替代大块浅杏色块。
2. **新增独立矢量票根组件模块（`core/ui/ReceiptComponents.kt`）**
   - 纯函数几何与编码助手（供 JVM 单测直接覆盖，且可被后续海报 `android.graphics.Canvas` 复用）：
     - `computeSawtoothCount(widthPx, targetToothWidthPx)` 与 `computeSawtoothVertices(widthPx, toothHeightPx, toothCount, isTop)`：按容器宽度整数均分锯齿，消除边缘半截锯齿；
     - `computeReceiptBarcodeBars(seed)`：基于局号/日期确定性生成条形码柱宽序列。
   - 矢量 Compose 组件（全量按 `density` 像素对齐绘制，零切图、零 `Offscreen` 离屏损耗）：
     - `ReceiptCard`：上下矢量锯齿纸边 + 左右 `1.dp WarmStone` 细边 + 可选 `stubContent` 与 `tearLabel`（中间撕票段采用真实矢量半圆内凹轮廓，**真镂空不靠底色块遮挡**，换任意背景不穿帮）；
     - `ReceiptDashedDivider`：像素对齐 `PathEffect.dashPathEffect` 虚线分隔；
     - `ReceiptStampBadge`：`-6°` 微倾双层细框橡皮图章（外 `1.5.dp` + 内 `0.8.dp`，`3.dp` 圆角，墨色 `0.90f` + 极淡同色印底 `0.10f`）；
     - `ReceiptLedgerBox` / `ReceiptLedgerRow`：暖纸底 `#F6F4EF` + `4.dp` 虚线框 + 键值点线行；
     - `ReceiptBarcode`：矢量像素对齐条形码 + `monoTabularNums()` 编号；
     - `GpMemberTag`：轻量化成员标签（普通成员暖纸底细框；`isSelf = true` 用浅暖白底 `#FFF9F5` + 柔和赤陶细框 + 左侧 `6.dp` 赤陶小圆点，绝不用重黑实心块抢标题焦点）。
3. **公共表单与抽屉控件收紧（`core/ui/GpComponents.kt`）**
   - `GpInputField`：圆角 `12.dp → 4.dp`，默认容器改为纯白纸面 `BgSurface` + 静态 `1.dp WarmStone` 细框（聚焦态 `1.5.dp TextPrimary`，报错态 `1.5.dp DangerFg`），清除图标换 `Icons.Outlined.Close`。
   - `GpChoiceChip`：默认 `cornerRadius` 从 `10.dp → 3.dp`，未选中改为白/暖纸细框，选中态默认改为浅暖纸底 `#EFECE6` + `1.5.dp TextPrimary`（保留所有颜色/圆角覆盖参数向后兼容）。
   - `GpSegmentedSwitch`：外轨 `4.dp` + `1.dp WarmStone` 细框，选中滑块去 `shadowElevation` 改为 `3.dp` 白底 + `1.dp TextPrimary` 细框。
   - `GpSheetHeader` / `GpSheetActionBar` / `DeveloperServerAddressDialog`：图标换 `Icons.Outlined.Close`；分隔线收紧为 `1.dp WarmStone`；loading 按钮圆角 `4.dp`；弹窗容器统一 `6.dp` 圆角 + `1.dp` 细框。
4. **全局壳层与共享选点弹窗收口（`MainActivity.kt`、`CityPickerSheet.kt`、`MapPickerDialog.kt`）**
   - `MainActivity.kt`：
     - `MainTab` 四枚图标从 `Icons.Rounded.*` 切换为 `Icons.Outlined.{Explore, Groups, AutoAwesome, Map}`（复用既有 `material-icons-extended`，不增依赖）。
     - 底部导航栏：移除 `shadowElevation = 8.dp` 与选中态 `999.dp` 浅杏大胶囊，改为顶部 `1.dp WarmStone` 实线 + 选中项顶部 `2.dp × 24.dp` 炭墨短指示线 + 炭墨/浅灰文字图标反差；保持 `58.dp + navigationBarsPadding()` 紧凑高度及系统导航栏纯白底色一致。
     - `ShellTopBar` 保持简洁并去除多余圆润装饰。
   - `CityPickerSheet.kt`：抽屉顶部圆角 `20.dp → 10.dp` + 顶部 `1.dp TextPrimary` 边线；图标全换 `Icons.Outlined.*`；定位卡与城市网格按钮去 `999.dp` / `10.dp` 覆写，统一使用新 `GpChoiceChip` 默认印刷方角。
   - `MapPickerDialog.kt`：弹窗圆角 `16.dp → 6.dp` + `1.dp WarmStone` 细框并降低冗余软阴影；搜索按钮改为炭墨 `4.dp`；图标全换 `Icons.Outlined.*`；底部确认卡改为 `1.dp` 顶线，去大块软阴影。
5. **行为级单元测试覆盖**
   - 保留 `ThemeScalingAndCompactUiTest.kt` 既有字号缩放断言零回归。
   - 新增 `ReceiptGeometryAndDesignTokensTest.kt`：覆盖锯齿齿数边界与顶点对称性（小屏/宽屏/零宽兜底）、条形码确定性与非空段校验、核心圆角与按钮色阶契约（常规主按钮炭墨 vs Hero CTA 赤陶橙、卡片/控件/标签/抽屉圆角层级）。

- **留待后续切片**：
  - **切片 2**：Tab 2（`PartyScreen` / `PartyEscortAndPoster` 含小票风分享海报 / `PartyMapAndPlanSheet` / `PartyMemberSheet` / `PartyEditSessionSheet` / `DecisionWheelSheet` / `StaggeredDepartureCard`）接入完整小票组件、每屏唯一 Hero CTA 与 10dp 抽屉，同时精修 Tab 1（`TravelScreen` / `UpcomingPartyBanner` / `PackingAdviceBar` / `UpcomingHolidaySheet`）为「轻账单风」并清理局部 `16.dp`/`999.dp` 硬编码与 `Icons.Rounded`。
  - **切片 3**：Tab 3（`MenuAndWaiterScreen` 将黑底血红服务员忌口卡重构为暖白纸面「大字厨房备注单」，清理 `AssistantScreen` / `AssistantRichCards` / `AssistantSheets` 硬编码大圆角）+ Tab 4（`FootprintScreen` / `FootprintRecapSheet` / `CityBadgeStrip` 升级为可收藏旧票根与城市盖章墙）+ 全端零术语文案与 `Icons.Rounded` 终态收口。

## 不动区与风险
- **不动区**：
  - 后端 `server/**`、Web H5 `web/**`、桌面微件 `GatherPointWidget.kt`、Room 数据库结构及网络契约均不触碰。
  - `Theme.kt` 中 `WaiterBg` / `WaiterFg` / `WaiterAlert` / `WaiterAlertBg` 与既有全部颜色常量名保持存在（直至切片 3 改造服务员忌口卡），避免任何未迁移页面编译或运行异常。
  - `MIN_FONT_SCALE`（`0.85f`）、`MAX_FONT_SCALE`（`1.08f`）、`clampFontScale` 及 `MainActivity` 中高德地图生命周期/跨 Tab 一次性路由哨兵逻辑严格保持不动。
- **潜在风险与缓解**：
  - 既有 12 处调用向 `PorcelainCard` 传入了自定义 `backgroundColor`（`BgCanvas`/`SafeBg`/`WarnBg`/`BrandTint`），改为默认 `1.dp` 细框时需按底色区分纯纸边框 `WarmStone` 与半透明柔和边框 `BorderTintedSubtle`，防止绿色/黄色卡片套上生硬灰框。
  - 既有 8 处功能页调用显式向 `GpChoiceChip` 传了 `cornerRadius = 999.dp`（位于 Tab 3/Tab 4），本片保持参数向后兼容，确保零编译破坏，由切片 2/3 统一收口清理。
  - **已知未自动测项**：Compose 真机/模拟器肉眼视觉渲染（锯齿锐利度、撕口真镂空边缘、底栏 2dp 顶线对齐）需在安装 Debug APK 到模拟器或真机后目视/截图核验。

## 验证方式
1. **Android JVM 单元测试（含新增几何/设计契约测试 + 既有全部单测）**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest --no-daemon`
   - 预期：全部通过，含 `ThemeScalingAndCompactUiTest` 与新增 `ReceiptGeometryAndDesignTokensTest`。
2. **Android Debug 全量构建验证**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon`
   - 预期：`BUILD SUCCESSFUL`，无未解析图标/签名不兼容错误。
3. **静态调用链与视觉核查**：
   - 用 `rg` 核查本片改动文件（`Theme.kt`、`ReceiptComponents.kt`、`GpComponents.kt`、`MainActivity.kt`、`CityPickerSheet.kt`、`MapPickerDialog.kt`）不再残留 `Icons.Rounded`、`shadowElevation = 8.dp` 或胶囊 `999.dp`；若本地连有 ADB 模拟器则安装启动核对首页与底栏实机观感，否则将真机目视列为已知未测项交用户复核。

## 关键文件与接力
- **关键文件**：
  - `android/app/src/main/java/com/gatherpoint/mvp/core/ui/Theme.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/core/ui/ReceiptComponents.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/core/ui/GpComponents.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/MainActivity.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/core/ui/CityPickerSheet.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/core/ui/MapPickerDialog.kt`
  - `android/app/src/test/java/com/gatherpoint/mvp/ReceiptGeometryAndDesignTokensTest.kt`（新增）
  - `android/app/src/test/java/com/gatherpoint/mvp/ThemeScalingAndCompactUiTest.kt`（只读回归验证）
- **治理变更**：无
- **决策与理由**：
  - **拆分为 3 个独立可验收切片（切片 1 基础设计系统+票根库+底栏 → 切片 2 聚会/海报/出行 → 切片 3 助手/厨房备注单/足迹）**：原因在于底层组件（`PorcelainCard`/`PrimaryActionButton`/`GpInputField` 等）覆盖全仓 200+ 处调用，先稳定底座并独立跑通单测与构建，能把各业务页精修风险隔离在可控范围内；若后续希望跳过某页仅改局部，可在切片 2 建任务前重评。
  - **三级按钮默认策略（`PrimaryActionButton` 默认炭墨黑，新增 `isHero = true` / `HeroActionButton` 用赤陶橙）**：已与用户拍板「每屏唯一赤陶橙 CTA + 炭墨常规操作 + 白底细框辅助」；把既有 36 处 `PrimaryActionButton` 默认切炭墨黑可立即消除满屏橙块，再在切片 2/3 对每屏唯一主 CTA 显式标 `isHero = true`。
  - **矢量锯齿与真镂空撕口（选原生像素对齐 `Canvas`/`Path`，弃切图与 `BlendMode.Clear`/`Multiply` 离屏层）**：已与用户完成取舍——白纸上 `Multiply` 与纯色数学等价却增离屏开销，改用 `0.90f` 墨色透明度 + `0.10f` 印底；撕票半圆直接用内凹矢量路径真镂空，换底色不穿帮且无性能负担。
  - **等宽字体细分（纯数字/金额/局号用 `monoTabularNums()`，中文正文仅用 `tabularNums()`）**：防止部分国产安卓 ROM 的中文等宽字体回退发虚。
  - **零新依赖复用 `Icons.Outlined.*`**：经查 `android/app/build.gradle.kts:89` 已引入 `material-icons-extended`，无需改动 Gradle 依赖。
- **下一步**：待用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start android-paper-receipt-foundation` 进入 `building` 态，按 `Theme.kt` → `ReceiptComponents.kt` → `GpComponents.kt` → `MainActivity.kt` + `CityPickerSheet.kt` + `MapPickerDialog.kt` → 单测与构建的顺序落地。
