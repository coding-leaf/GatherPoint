# Plan: Slice 1 — 定位、地图选点与常聚搭子真坐标（android-gates-and-hardening）

## 本片目标与改动（仅 1 个可独立验证的最小闭环）
- **本片唯一闭环**：只修透并验真 Android 端最严重的两处硬伤——**洞 1（Tab 1 真实定位权限/定位获取/无权限降级 + 地图选点）**与**洞 2（Tab 4 常聚搭子真实地标搜索/地图选点 + 移除杭州硬编码坐标 + 非杭州城市真坐标开局传递）**，补齐真实行为 JVM 单测，并在本机 `emulator-5554` 装包实跑、提供实测截图与真实坐标/服务端请求日志证据。
- **本片不写正则扫描脚本、不改规约/文档**。
- **拟触达核心文件（6 个源码文件 + 1 个单测文件）**：
  1. `android/app/src/main/java/com/gatherpoint/mvp/core/location/LocationHelper.kt`（新子模块）：WGS-84 → GCJ-02 纯算法转换、Android `LocationManager` 真实定位获取（兼容 `GPS`/`NETWORK`/`PASSIVE` 与模拟器 `adb emu geo fix`）、`Geocoder` 逆地理地名/城市解析、拒绝权限确定性降级逻辑。
  2. `android/app/src/main/java/com/gatherpoint/mvp/core/ui/MapPickerDialog.kt`（新子模块）：可复用的高德 3D `MapView` 中心准星`地图选点`弹窗（输出真实 GCJ-02 `GeoCandidate`，不消耗高德 Web 搜索配额）。
  3. `android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelScreen.kt`：接入运行时定位权限弹窗与启动自动定位、一键重定位按钮、拒绝权限诚实降级提示（绝不捏造假位置），并在起终点选择与搜索弹窗接入`地图选点`。
  4. `android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/FootprintScreen.kt`：移除 `SquadMemberProfile` 默认硬编码坐标 `30.2741 / 120.1551`（改为可空 + 校验拦截）；`SquadEditorDialog` 接入锁城真实地标搜索与`地图选点`，未确认真实坐标禁止添加成员。
  5. `android/app/src/main/java/com/gatherpoint/mvp/MainActivity.kt`：`onQuickStartSquad` 改用共享纯函数构建成员批量请求，传递真实坐标；若存在缺少坐标的旧本地搭子则友好提示编辑补全，严禁回退硬编码坐标。
  6. `android/app/build.gradle.kts` 与 `android/app/src/test/java/com/gatherpoint/mvp/LocationAndSquadBehaviorTest.kt`：补充 JUnit 4 依赖与真实行为单测（覆盖非杭州城市真坐标传递、缺坐标拦截、拒绝定位权限降级、WGS-84→GCJ-02 精度）。
- **留待后续切片**：洞 3–8（拍菜单相机直拍、赴约通知权限/WorkManager/Intent 消费、赴约 16:9 地图、日期时间选择器、大厅自动轮询、Sheet 筛选）及后续功能充实，均拆至后续独立切片。

## 共享契约与 Swarm 并行分工（全员 `gemini-helium-high`）
- **`loc-travel`**（owns `LocationHelper.kt`、`MapPickerDialog.kt`、`TravelScreen.kt`）
- **`squad-geo`**（owns `FootprintScreen.kt`、`MainActivity.kt`、`android/app/build.gradle.kts`、`LocationAndSquadBehaviorTest.kt`）
- **`emulator-verifier`**（只读验证 + 构建单测 + 本机 `emulator-5554` 实装实跑截屏与服务端日志取证）
- **冻结接口**：
  - `com.gatherpoint.mvp.core.location.LocationFetchResult(gcj02Lat: Double?, gcj02Lng: Double?, displayName: String, detectedCity: String?, isFromRealLocation: Boolean, fallbackReason: String? = null)`
  - `com.gatherpoint.mvp.core.location.CoordinateTransform.wgs84ToGcj02(wgsLat: Double, wgsLng: Double): Pair<Double, Double>`
  - `com.gatherpoint.mvp.core.location.LocationHelper`: `hasLocationPermission(Context): Boolean`, `fetchCurrentLocation(Context, fallbackCity: String): LocationFetchResult`, `resolvePermissionDeniedFallback(fallbackCity: String): LocationFetchResult`, `cityCenterGcj02(city: String): Pair<Double, Double>`
  - `com.gatherpoint.mvp.core.ui.MapPickerDialog(city: String, initialLat: Double?, initialLng: Double?, title: String = "地图选点", onDismiss: () -> Unit, onConfirm: (GeoCandidate) -> Unit)`

## 不动区与风险
- **不动区**：`server/`、`web/`、`docs/`、`AGENTS.md`、`.local-secrets/`；`abiFilters` 严禁包含 `x86_64`；界面零工程黑话。
- **风险与缓解**：模拟器 `adb emu geo fix` 注入的是 WGS-84 且走 `GPS_PROVIDER`，`LocationHelper` 需同时支持 `getCurrentLocation`（API 30+）与 `getLastKnownLocation` 回退并完成 WGS-84 → GCJ-02 转换。

## 验证方式
1. 真实行为单测与构建：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest :app:assembleDebug --no-daemon` 全绿。
2. 本机 `emulator-5554` 装包实跑：
   - 拒绝定位权限降级截屏；
   - 注入非杭州坐标（如上海/北京）后 Tab 1 自动定位回填截屏 + 服务端真实坐标请求日志；
   - `地图选点` 高德 3D 地图渲染与选点回填截屏；
   - Tab 4 常聚搭子非杭州地标搜索/地图选点保存 +「1 秒开局」截屏 + 服务端真实非杭州坐标入库/请求日志；
   - `adb logcat` 零 `FATAL EXCEPTION`、零 `UnsatisfiedLinkError`。

## 关键文件与接力
- **关键文件**：`LocationHelper.kt`、`MapPickerDialog.kt`、`TravelScreen.kt`、`FootprintScreen.kt`、`MainActivity.kt`、`LocationAndSquadBehaviorTest.kt`
- **决策与理由**：定位采用 Android 原生 `LocationManager` + 纯算法 WGS-84→GCJ-02 转换（不引入额外定位 SDK 避免增加 ABI 风险），地图选点复用已有高德 3D `MapView`（零高德 Web 搜索配额消耗）。
- **下一步**：启动 Swarm（`loc-travel` + `squad-geo` + `emulator-verifier` + `monitor`）并行实现与模拟器实跑验收。
