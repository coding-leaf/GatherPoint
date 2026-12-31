---
covers:
  - android/app/src/main/java/com/gatherpoint/mvp/**/*.kt
  - android/app/build.gradle.kts
watch:
  - android/app/src/main/java/com/gatherpoint/mvp/core/ui/GpComponents.kt
  - android/app/src/main/java/com/gatherpoint/mvp/di/AppContainer.kt
  - android/app/src/main/java/com/gatherpoint/mvp/core/ui/NativeHelpers.kt
  - android/app/src/main/java/com/gatherpoint/mvp/core/location/LocationHelper.kt
---

# Android 客户端设计规范与运行态约定

## 消费者界面与生活化表达
- **界面纯净度**：首页与主导航栏专注于用户任务本身；连接状态在后台静默维护与自动重试，开发者服务器地址配置统一收纳在 Tab 4 底部版本号连点 5 次唤起的 `DeveloperServerAddressDialog` 中。
- **自然生活化文案**：界面文案直接面向普通用户，使用口语化表达（如「只吃顿饭 / 吃完顺便玩」「发起聚会」「聚会提议」「提醒微调」「常去」「不喝酒」）。
- **只展示真实数据**：价格、人均、评价、空气质量、参与人数等字段有真实值时呈现，无数据时留白收起；同屏保留唯一刷新入口与唯一天气结论。
- **上下文清晰的交互控件**：仅在已选目的地时显示「出发地附近 / 目的地附近」切换与「约人去这」指向文案；周边锚点直接展示可读地标名（如「人民广场附近」）。

## 统一组件与 Compose 排版
- **复用基础组件库**：所有输入框、印刷标签、分段切换、票根组件与抽屉顶底栏统一复用 `core/ui/GpComponents.kt`、`Theme.kt` 与 `ReceiptComponents.kt`，保持暖纸细框（5/4/3dp 小圆角 + 1dp 细线）、炭墨主控 + 每屏唯一赤陶橙主 CTA、`Outlined` 线性图标与纯数字 `monoTabularNums()` 的视觉层级一致。
- **轻量高密列表**：多条商家或方案推荐统一收拢在单张圆角卡片内以细分隔线串联，单行右侧使用轻巧小胶囊（「导航」「约这里」），保持一屏良好浏览密度。
- **安全区表单抽屉**：承载表单的 `ModalBottomSheet` 统一配合 `Modifier.statusBarsPadding()`、合理高度上限（如 `fillMaxHeight(0.88f)`）与内部可滚 `weight(1f)`，确保顶部圆角清晰位于状态栏下方、底部操作栏始终稳固可见。

## 城市选择、定位与可达链接
- **全国本地城市选择**：涉及城市切换的场景统一复用 `CityPickerSheet`（纯本地全国城市库，支持拼音/汉字即时搜索、一键定位与 A–Z 索引），并通过 `LocationHelper.ensureCitySuffix` 标准化城市全称，保持服务端缓存键一致。
- **手动触发地点搜索**：起终点选择行与 `MapPickerDialog` 均提供直观的地点关键词输入与搜索入口，统一由用户点击「搜索」或键盘 `ImeAction.Search` 触发请求，以珍惜高德搜索配额。
- **回环自愈与可达外链**：`AppContainer` 在回环地址不可达时自动短超时探测并持久化切换至 `http://10.0.2.2:8000`；所有对外打开、生成二维码、复制分享与本地落库的后端 URL 统一经过 `container.resolveReachableUrl(...)` 重写为当前可达地址。
- **真实定位与坐标校验**：定位逻辑覆盖全国省会及福建全 9 地级市近邻兜底，并在 `CoordinateTransform.isOutOfChina` 命中境外坐标时如实提示手动选城；排查模拟器定位偏差时优先用 `adb shell dumpsys location` 核对虚拟 GPS 坐标。
- **异地浏览定位防弹回**：仅「冷启动首次自动定位」与「用户主动点击定位」允许自动切换当前城市（`allowSwitchCity = true`）；用户手动切换到异地城市且未选出发地时，触发周边便民须直接引导在当前城市内选点，严禁静默调用 GPS 将城市弹回本地。
- **发起人默认资料与同城定位缓存**：`AppContainer.lastKnownLocation` 仅缓存在内存中的真实 GPS 坐标；发起人自动入列优先匹配同城定位/默认资料/常去地点，严禁跨城混用或伪造市中心坐标，对外昵称默认 `团长` 并引导自定义（本机大厅列表附加品牌橙 `我` 标）。

## 运行态隔离与本地持久化红线
- **高德 3DMap ABI 与隐私合规红线**：`com.amap.api:3dmap:10.0.600` 仅含 `arm64-v8a` / `armeabi-v7a` 原生库（无 `x86_64`），`abiFilters` 严禁包含 `x86_64`，否则 ARM 转译模拟器会按 `x86_64` 启动报 `libAMapSDK_MAP_v10_0_600.so not found`（地图黑屏）；创建 `MapView` 前必须先调用 `MapsInitializer.updatePrivacyShow/Agree`。
- **原生 MapView 切页隔离**：置于 `KeepAliveTabSlot` 内的原生高德 `MapView` 须透传 `isTabActive`，失活时执行 `onPause() + View.GONE` 且在 `ON_RESUME` 时门控恢复，防止 `GLSurfaceView` 切页残影。
- **本地持久化与多局通知隔离**：Room 结构演进仅允许显式无损 `Migration`，服务端摘要回写本地会话时须保留本机专属列（如 `myNickname`）；赴约通知按 `sessionId` 派生独立通知 ID 与 `PendingIntent` requestCode，即时提醒不入队 `WorkManager` 防双弹。
- **跨 Tab 与外部入口一次性路由防回弹**：从 App Shortcuts、桌面微件或跨 Tab 回调触发一次性跳转（如切到「拍菜单」或定位某聚会护航页）时，一次性状态须用独立哨兵（`null` 或递增 `seq`）而非合法业务态（如 `0`）表示已消费，且须显式复位目标保活页的临时态（如 `isCreatingNew = false`），防止 `LaunchedEffect` 重组回弹或同 `sessionId` 重入失效；桌面微件坚持纯事件驱动与绝对时刻展示（`updatePeriodMillis="0"`、禁相对倒计时与后台轮询）。
- **本机足迹合照沙盒化与 EXIF 清洗**：从系统相册选入足迹的合照保存时须经 `LocalFootprintPhotoStore` 按 `ExifInterface` 纠偏方向、剥离原始 GPS EXIF 并压缩落入 `filesDir/footprint_photos/`，严禁长期仅依赖易失效的 `content://` 授权；同时对历史 `content://` 保留兼容读取与加载失败占位图。
- **本机原生地图选择器与 GCJ-02 导航**：端内、赴约通知与桌面微件导航统一收口至 `MapNavigationHelper`（`AndroidManifest.xml` `<queries>` 声明高德 `com.autonavi.minimap`、百度 `com.baidu.BaiduMap`、腾讯 `com.tencent.map` 及 `androidamap`/`baidumap`/`qqmap`/`geo` Scheme）；已装原生地图时经 `Intent.createChooser` 唤起系统选择器并强制 GCJ-02（高德 `dev=0`、百度 `coord_type=gcj02`、腾讯 `tocoord=lat,lng`），仅三者均未安装时兜底网页版。
- **全局字体缩放收口与紧凑布局密度**：`GatherPointTheme` 经 `clampFontScale` 将 `LocalDensity.fontScale` 收口至 `0.85f..1.08f` 以防系统字号放大撑爆固定宽度行；主导航底栏采用紧凑自定义高度（`58.dp` + `navigationBarsPadding()`），仅 Tab 4 保留外层 `ShellTopBar`（Tab 1/2/3 由页面自身顶栏承接），并用短动词文案与精简内边距避免四列便民、时间预设与并排按钮截断。
- **Tab 3 显式聚会关联、同城 GPS 透传、EXIF 纠偏与 SSE 背压防丢帧**：`AssistantScreen` 仅通过顶部胶囊显式关联 `linkedSessionId`（遇到 401/404 自动解绑且绝不锁死聊天），并通过 `resolveChatGpsForCity` 仅在同城有效时透传 `lastKnownLocation`；`EphemeralImageEncoder` 上传前按 `ExifInterface` 旋转/翻转纠偏并清理启动残留 `gp_cam_*.jpg`；`SseChatClient` 使用 `trySendBlocking` 杜绝真流式高频 `text_delta` 背压丢帧。
