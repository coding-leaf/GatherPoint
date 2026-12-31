# Plan: travel-modular-ui-overhaul

## 本片目标与改动（一个可独立验收的结果）
将 3,293 行的「上帝文件」`TravelScreen.kt` 按子域拆分为 **5 个单向依赖的精简模块（每文件 ~350–760 行）**，并基于真机截图直接完成 **Tab 1（出行）的结构级 UI 重排与瑕疵根治**，让出行首页从「老表单套方框」真正进化为紧凑、利落、零重叠的「今日出行单」纸面排版，同时保持全部 GPS 定位防弹回、Room 缓存回显、通勤比价、常去地点与周边便民业务逻辑 100% 不变。

### 一、5 文件职责拆分（同属 `package com.gatherpoint.mvp.feature.travel`，严格单向依赖）
1. **`TravelScreen.kt`（瘦身至 ~720–760 行）**：
   - 仅保留公开入口 `TravelScreen(...)`（签名与 `MainActivity.kt` 调用零变化）、页面状态、3 个 `LaunchedEffect`（城市切换防误重置、首启定位、天气缓存与拉取）、业务回调、`LazyColumn` 组装与弹窗显隐调度；
   - 将跨模块复用的纯函数提升为 `internal`：`normalizeCityKey`、`readableTravelError`、`formatDistance`。
2. **`TravelHeaderAndWeather.kt`（新增，~520 行）**：
   - 承接 `TravelTopBar`、`OutingDecisionCard` 及天气子组件（`WeatherLoadingSkeleton`、`AqiCompactPill`、`PrecipitationSparkline`、`ExpandedIndicesPanel`）与天气纯辅助。
3. **`TravelCommuteSection.kt`（新增，~580 行）**：
   - 承接 `InvitePartyPillButton`、`CommuteInputCard`、`RouteEndpointRow`、`QuickPlacesBar`、`RecommendedCommuteCard`、`CompactAlternativeRow`、`InlineNoticeCard` 及通勤纯辅助。
4. **`TravelNearbySection.kt`（新增，~350 行）**：
   - 承接 `NearbyAmenitiesSection`、`NearbyFacilityRow`、`NEARBY_CATEGORIES` 与锚点可读名称纯辅助。
5. **`TravelDialogs.kt`（新增，~540 行）**：
   - 承接 `LandmarkSearchDialog`、从 `TravelScreen` 拆出的 `ManageQuickPlaceDialog` 与 `WeatherAlertDetailDialog`，以及被单测锁死的 `internal fun hotKeywordsForCity(city)`（同包名下零破坏既有测试导入）。

### 二、针对真机截图的结构级 UI 重排（彻底告别「老布局套方框」）
1. **顶栏抬头齐整统一（`TravelHeaderAndWeather.kt`）**：
   - 解决真机 `福州市`（白底 `44dp`）vs `明日元旦 ▾`（灰底 `40dp`）vs 无框刷新图标高低颜色不统一的问题：三者统一为 **`40.dp` 等高、`RadiusControl (4.dp)`、纯白纸面 `BgSurface` + `1.dp BorderHairline`**；节假日提示命中重要假期（如 `明日元旦`）时自动使用柔和赤陶淡底 `#FFF7F2` + 赤陶淡框，自然凸显不显脏灰。
2. **「今日出行单」票面重构（`TravelHeaderAndWeather.kt`）**：
   - 新增紧致顶部票面微抬头行（左：`"今日出行单"` + 简洁日期/缓存标识；右：12h 温差区间如 `14°~20°` 挂 `monoTabularNums()`），下接 `ReceiptDashedDivider`；
   - 主区打破旧版“左侧孤零零 28sp 数字 + 右侧互斥隐藏体感/风力”的松散结构：主温度升至 `36.sp ExtraBold monoTabularNums()` 与天气实况同行排版，次行同时保留「2h 降雨状态/柱状图」与「体感/湿度/风力」摘要，不因“无雨”而藏掉体感与风力；
   - 收紧 `PackingAdviceBar` 与底部可展开指数栏（`38.dp` 紧凑行），去掉和微抬头重复的冗余温差文案，大幅提升一屏信息密度与印刷节奏感。
3. **起终点卡片零重叠重写 & 去除闷重禁用灰块（`TravelCommuteSection.kt`）**：
   - **根治 `⇅` 压住 `定位` / `地图选` 的真机重叠 Bug**：废弃强制 48dp 最小尺寸导致向左溢出的 M3 `IconButton`，改用精准 `36.dp × 52.dp` 矢量细框 `Surface + clickable`，并在左侧起终点 `Column(weight(1f))` 与右侧交换按钮之间加足 **`8.dp` 显式间距**；
   - 清理 `RouteEndpointRow` 内冗余的放大镜图标，收紧 `定位`/`地图选` 为轻量 `28.dp` 细框小键，并在起终点绿点/赤陶点间增加细虚线连接，A→B 路径关系一目了然；
   - 收紧 `QuickPlacesBar`（家/公司/学校三等分细框条 `34.dp` 高）；
   - **消除未填目的地时一大块暗灰褐色 `WarmStone` 按钮**：未选齐起终点时改为清爽的浅纸细框引导态（`BgCanvas` 底 + `1.dp BorderHairline` + `TextMuted` 轻文字「选好起终点，查看路线与估价」），选齐起终点后立刻切换为高对比炭墨黑 `PrimaryActionButton`（不改全局 `Theme.kt`，避免影响其他页面）。
4. **周边便民与底部留白优化（`TravelNearbySection.kt`、`TravelScreen.kt`）**：
   - 4 列便民方块采用暖纸底 `BgCanvas` + `1.dp BorderHairline`（选中切炭墨黑 `InkPrimary` + 白字），与外层纯白 `PorcelainCard` 拉开干净层次；
   - 收紧首屏卡片间距并增加 `LazyColumn` 底部留白至 `28.dp`，避免底部导航线与「周边便民」卡片边缘生硬紧贴。
5. **可证伪纯逻辑单测补充**：
   - 新增/扩展单测 `TravelWeatherAndCommuteLayoutTest.kt`：覆盖「今日出行单」温差微抬头格式化、体感/风力不再被“无雨”屏蔽的纯格式化逻辑，以及拆分后 `hotKeywordsForCity`、`normalizeCityKey`、`formatDistance` 等跨模块共享纯函数回归验证。

- **留待后续切片**：
  - **重构片 2**：Tab 2 聚点（`PartyScreen.kt` 3,679 行拆小模块 + 大厅/发起/护航结构重排）；
  - **重构片 3**：Tab 3 助手（`AssistantScreen.kt` 2,879 行拆小模块 + 对话区/拍菜单重排）；
  - **重构片 4**：Tab 4 足迹（`FootprintScreen.kt` 4,112 行拆小模块 + 旧票根/印章墙/搭子档案重排）。

## 不动区与风险
- **不动区**：
  - `MainActivity.kt` 中 `TravelScreen(...)` 调用签名、Tab 2/3/4 所有页面、`core/ui/Theme.kt`、`core/ui/ReceiptComponents.kt`、`core/ui/GpComponents.kt`、`PackingAdviceBar.kt`、`UpcomingHolidaySheet.kt`、`UpcomingPartyBanner.kt`、后端 `server/**` 与 H5 `web/**` 均不触碰。
  - 既有 GPS 异地定位防弹回（`allowSwitchCity` / `skipNextCityReset`）、Room 本地缓存先读后刷、高德搜索手动触发配额红线与全部回调逻辑严格保持等价。
- **潜在风险与缓解**：
  - 拆分 3,293 行大文件时容易遗漏 `private` 依赖函数可见性或 `@OptIn` 注解；通过先锁定 5 个文件的 `internal` 接口与共享纯函数（`normalizeCityKey` / `readableTravelError` / `formatDistance`）避免任何循环依赖或未解析引用。
  - **已知未自动测项**：360dp–412dp 真机屏幕下 `⇅` 间距、顶栏三件套对齐与「今日出行单」视觉密度需通过重打 Debug APK 安装到真机目视复核。

## 验证方式
1. **Android 全量 JVM 单元测试**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest --no-daemon`
   - 预期：全量套件通过（含既有 `QuickPlacesAndLocationPolishTest`、`HolidayPackingAndWheelTest` 及新增 `TravelWeatherAndCommuteLayoutTest`）。
2. **Android Debug 全量构建**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon`
   - 预期：`BUILD SUCCESSFUL`，0 编译错误，0 无用 import 警告；且 5 个文件行数均受控（`TravelScreen.kt` < 800 行，其余 4 文件各 < 650 行）。
3. **治理与静态核查**：
   - `rg -n "Icons\.Rounded" android/app/src/main/java/com/gatherpoint/mvp/feature/travel` 结果为 0；
   - `node .trellis/bin/cli.js diff-tests` 与 `node .trellis/bin/cli.js spec check` 全部通过；
   - 构建完成后可按需同步最新 Debug APK 至 `D:\Desktop\聚点-纸面票根版-debug.apk` 供真机实测。

## 关键文件与接力
- **关键文件**：
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelScreen.kt`（瘦身重构）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelHeaderAndWeather.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelCommuteSection.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelNearbySection.kt`（新增）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelDialogs.kt`（新增）
  - `android/app/src/test/java/com/gatherpoint/mvp/TravelWeatherAndCommuteLayoutTest.kt`（新增）
- **治理变更**：无
- **决策与理由**：
  - **1 个 Tab = 1 个独立闭环切片，先拆 5 文件再重排 UI**：把 3,293 行拆为单向依赖的 5 个短模块，彻底消除「上帝文件」维护瓶颈，既立刻根治真机 Tab 1 的 3 处明显瑕疵，也为后续 Tab 2/3/4 树立标准化拆分模板。
  - **保留 `Theme.kt` 的 `PrimaryActionButton` 全局禁用色不变，在 `TravelCommuteSection` 对未选齐起终点使用浅纸细框引导态**：精准解决 Tab 1 首页一大块暗灰褐色发闷的问题，同时不对其他 Tab 表单禁用态引入意外对比度回归。
  - **用 `Surface + clickable` 替代 M3 `IconButton` 承接起终点交换按钮**：M3 `IconButton` 强制 48dp 触控撑大导致在窄屏紧邻控件时视觉向左溢出压住「定位/地图选」；改用精确尺寸 `Surface` + `8.dp` 显式间隔彻底根绝重叠。
- **下一步**：待用户确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start travel-modular-ui-overhaul` 进入 `building` 态，可沿用 Swarm + Gemini Helium 并行完成 5 文件拆分与结构重排，独立只读 `verifier` 验收通过后直接出最新 APK 丢到桌面供真机复核。
