# Plan: native-map-navigation

## 本片目标与改动（一个可独立验收的结果）
解决「点导航直接跳转浏览器而不唤起本机地图软件」的问题：改为检测本机已安装的高德地图、百度地图、腾讯地图，统一唤起**原生安卓系统选择器**供用户挑选已装地图导航；当三者均未安装时再兜底打开高德网页地图。

### 预期行为与边界
1. **声明 Android 11+ 包可见性（`AndroidManifest.xml`）**
   - 在 `android/app/src/main/AndroidManifest.xml` 添加 `<queries>`，声明 `com.autonavi.minimap`（高德地图）、`com.baidu.BaiduMap`（百度地图）、`com.tencent.map`（腾讯地图）及 `androidamap` / `baidumap` / `qqmap` / `geo` Scheme，确保在 `targetSdk = 35`（Android 11–15）设备上能准确探测本机已安装地图。
2. **新增纯逻辑可测的地图导航模块（`MapNavigationHelper.kt`）并接入 `NativeHelpers.kt`**
   - 新增 `android/app/src/main/java/com/gatherpoint/mvp/core/ui/MapNavigationHelper.kt`：
     - 纯函数 `buildNativeMapNavTargets(name, lat, lng)`：基于 GCJ-02 坐标构造 3 个原生地图 Intent URI（严格校验有限且非 `(0,0)` 坐标）：
       - **高德地图**（`com.autonavi.minimap`）：`androidamap://route/plan/?sourceApplication=GatherPoint&dlat={lat}&dlon={lng}&dname={encodedName}&dev=0&t=0`（强制 `dev=0`，支持进入后一键切换驾车/公交/步行并开始导航）。
       - **百度地图**（`com.baidu.BaiduMap`）：`baidumap://map/direction?destination=name:{encodedName}|latlng:{lat},{lng}&coord_type=gcj02&mode=driving&src=andr.gatherpoint.mvp`（强制 `coord_type=gcj02` 防 500m 偏移）。
       - **腾讯地图**（`com.tencent.map`）：`qqmap://map/routeplan?type=drive&to={encodedName}&tocoord={lat},{lng}&referer=GatherPoint`（原生 GCJ-02）。
     - 纯函数 `buildFallbackWebNavUrl(navUri, name, lat, lng)`：仅在无任何原生地图时作为网页兜底（保留或构造 `https://uri.amap.com/...` 并规范 `dev=0`）。
     - 纯函数 `resolveMapNavigationPlan(installedPackages, navUri, name, lat, lng)`：
       - 若高德/百度/腾讯中至少安装了 1 个 → 返回 `NativeChooser(targets)`（按安装集合过滤，绝不混入浏览器）。
       - 若三者均未安装 → 返回 `WebFallback(url)`（走系统浏览器打开高德网页版）。
       - 无有效坐标也无可用链接 → 返回 `Unavailable`。
     - 运行时构造 `buildMapNavigationLaunchIntent(context, navUri, name, lat, lng)`：
       - 探测每个目标 `Intent.setPackage(target.packageName)` 是否可被 `PackageManager.resolveActivity(..., MATCH_DEFAULT_ONLY)` 解析；
       - 命中原生地图时，**统一通过 `Intent.createChooser(primaryIntent, "选择地图导航")`**（多于 1 个时附加 `Intent.EXTRA_INITIAL_INTENTS`）唤起原生安卓系统选择器，避免静默硬跳某一家地图，且不把浏览器排在前面；
       - 均未安装时退回 `Intent(Intent.ACTION_VIEW, Uri.parse(webFallbackUrl))`。
   - 更新 `android/app/src/main/java/com/gatherpoint/mvp/core/ui/NativeHelpers.kt`：
     - `openAmapNavigation(...)` 委托至 `MapNavigationHelper.openMapNavigation(...)`，全仓 10 处端内导航入口（Tab 1/2/3/4、转盘、护航、方案地图）自动生效，零调用方改动。
     - `showEscortReminderNotification(...)` 的「一键导航」通知操作改为复用 `MapNavigationHelper.buildMapNavigationLaunchIntent(...)`，点击通知同样唤起原生地图选择器（无地图时兜底网页）。
3. **桌面微件「一键导航」同步收口**
   - 在 `WidgetSnapshotLoader.kt` 的 `GatherPointWidgetState.PartyEscort` 补充可选 `diningLat: Double?` / `diningLng: Double?`（保留 `navUrl` 字段与 `buildWidgetAmapNavUrl` 兼容既有单测），在 `GatherPointWidget.kt` 中用 `MapNavigationHelper.buildMapNavigationLaunchIntent(...)` 生成导航 Intent。
4. **同步更新治理 Spec**
   - 在 `.trellis/spec/android-client-ux.md` 记录本机原生地图选择器与 Android 11+ `<queries>` / GCJ-02 坐标系约定。

- **留待后续切片**：
  - 切片 3：实机 UI 瘦身与防截断适配（全局 `fontScale` 上限、顶底栏整合、卡片/胶囊紧凑排版）。
  - 切片 4（单独深度设计）：AI 助手多轮对话记忆与工具调度流程重构。

## 不动区与风险
- **不动区**：服务端 `amap.py` / `fairness.py` 返回的 `amap_nav_uri` 字段（H5 网页端仍需该 HTTPS 链接，保持 OpenAPI 零漂移）、Room 数据库结构、聚会逻辑与切片 3/4 范围。
- **风险与防范**：
  - 部分国产 ROM 对 `Intent.createChooser` + `EXTRA_INITIAL_INTENTS` 在仅装 1 个地图时会自动直进该地图、装 2–3 个时弹出原生选择面板——这属于原生系统选择器标准行为；若遇到 `ActivityNotFoundException` 或 `SecurityException`，依次回退单地图直启再兜底网页，保证永不崩溃、永不死链。
  - 百度地图默认使用 BD-09，若漏传 `coord_type=gcj02` 会偏移数百米 → 通过单元测试显式断言 `coord_type=gcj02` 与高德 `dev=0`。

## 验证方式
1. **Android JVM 行为级单测**：
   - 命令：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest --no-daemon`
   - 预期全绿，重点覆盖新增 `MapNavigationHelperTest.kt`（三家地图 GCJ-02 URI 格式与参数断言 `dev=0`/`coord_type=gcj02`/`tocoord=`、即使服务端传入 `https://uri.amap.com/...` 只要本机装了地图也绝不先走网页、多地图/单地图/零地图路由分支、非法或 `(0,0)` 坐标处理）及既有 `StaggeredDepartureAndWidgetTest.kt`、`ReachableUrlAndLocationTest.kt`。
2. **Android Debug 构建 & Spec 守门**：
   - 命令：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon` 与 `node .trellis/bin/cli.js spec check`
   - 预期 `BUILD SUCCESSFUL` 且 `spec check` 无过期告警。
3. **已知未自动测项（交由真机安装后人工确认）**：真机同时安装高德/百度/腾讯其中 1–3 款地图时，点击端内/通知/桌面微件「导航」实际弹出的原生系统选择器与坐标落点精度。

## 关键文件与接力
- **关键文件**：
  - 修改：`android/app/src/main/AndroidManifest.xml`
  - 新增：`android/app/src/main/java/com/gatherpoint/mvp/core/ui/MapNavigationHelper.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/core/ui/NativeHelpers.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/core/widget/WidgetSnapshotLoader.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/core/widget/GatherPointWidget.kt`
  - 新增测试：`android/app/src/test/java/com/gatherpoint/mvp/MapNavigationHelperTest.kt`
- **治理变更**：`.trellis/spec/android-client-ux.md`
- **决策与理由**：
  - 选「端侧探测高德/百度/腾讯 + `Intent.createChooser` 原生系统选择器 + 无地图时兜底网页」而非「改服务端返回 `androidamap://`」：按用户拍板，原生选择器可直接支持三家主流地图且不把浏览器排在前面；服务端继续下发通用 `https://uri.amap.com/...` 还能保证 H5 网页同伴端不受影响。
  - 选高德 `androidamap://route/plan/?...&dev=0&t=0` 而非仅驾车 `androidamap://navi`：进入路线规划页后用户可一键切驾车/地铁公交/步行再开导航，更符合聚点 4 种出行方式场景。
- **下一步**：用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start native-map-navigation`，并复用当前 Helium Swarm（`builder` + `verifier`）编码验收。
