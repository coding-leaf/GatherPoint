# Plan: Slice 2C — Android 4 Tab 完整原生交互与高德地图/海报/SSE/忌口卡闭环（android-tabs-complete）

## 本片目标与改动（仅 1 个可独立验证的最小闭环）

- **本片唯一闭环**：在 Slice 2B 底座上落地全部 **4 Tab 原生 Jetpack Compose 交互页面**（`出行` · `聚点` · `AI 助手` · `足迹`）及跨 Tab 衔接、真实高德 3D `MapView`、三段式 BottomSheet、`Canvas` 离屏长图海报、`CalendarContract` 加入日历、2 动作状态栏通知、OkHttp SSE 多模态生活对话与人机确认草案卡、拍菜单 3 桶与纯黑提亮服务员忌口卡、Room 自动归档 8 字段足迹与常聚搭子，实跑 `:app:assembleDebug --no-daemon` 产出全功能 Debug APK 并验证零 `x86_64` ABI 与零工程黑话泄露。
- **拟触达核心文件（9 个，严格满足 ≤ 12 上限）**：
  1. `android/app/src/main/java/com/gatherpoint/mvp/core/ui/NativeHelpers.kt`（公共原生能力：高德 `dev=0` 自适应导航唤起、ZXing 二维码 `Bitmap`、`CalendarContract` 加入日历、2 动作状态栏赴约通知、剪贴板与分享）
  2. `android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelScreen.kt`（Tab 1 `出行`：城市切换 + 本地 2026 调休胶囊、紧凑出门决策卡含预警/2h 5m 降水迷你图/折叠指数、Room 真缓存回显标注更新时间、起终点 6 方式比价 + `约人去这 →`、双锚点周边便民）
  3. `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyScreen.kt`（Tab 2 阶段 1：多聚会 `activeSessionId` 切换、征集大厅、微信文本与无会话群聊截图解析防空局、ZXing 二维码弹窗、实时进度与异步轮询）
  4. `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyMapAndPlanSheet.kt`（Tab 2 阶段 2：高德 3D `MapView` 单选中方案 `Polyline`、三段式 BottomSheet、`复制方案发群`、`≤230dp` 精简方案卡配显式 **`换一家`** / `定案发海报`〔禁左滑〕、5 维详情抽屉与红黑榜）
  5. `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyEscortAndPoster.kt`（Tab 2 阶段 3：倒计时、`一键高德导航`、4 态签到与桌号、Coil `.allowHardware(false)` 离屏海报、`加入日历`、`推送群聊`、`到店拍菜单 ›`、`临时加场续摊 ›`、手动结束归入足迹）
  6. `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantScreen.kt`（Tab 3 `生活对话`：OkHttp SSE 流式核查折叠、3 行摘要+真店卡、人机确认聚会草案卡、7 天历史回读与清空、左下发图 2 选 1 不乱跳页、Android 原生系统语音与发送互斥）
  7. `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/MenuAndWaiterScreen.kt`（Tab 3 `拍菜单`：`SESSION` 绑 `activeSessionId` / `SOLO` 独立、内存压缩上传、3 桶筛选+外语直译+`"待核实"`、纯黑 `#111111` 全屏服务员忌口卡自动提亮 `screenBrightness=0.9f` 关闭还原）
  8. `android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/FootprintScreen.kt`（Tab 4 `足迹`：`城市足迹 | 常聚搭子` 双分段器、8 字段自动归档手账与 `PickVisualMedia` 本地合照不上云、高德点亮红黑榜地图、冷启动空态与离线徽章、不做年度统计/画像、`1 秒开局`）
  9. `android/app/src/main/java/com/gatherpoint/mvp/MainActivity.kt`（接入 4 Tab 完整页面与全部跨 Tab 衔接状态传递）
- **留待后续切片**：
  - Slice 3（`deploy-2c2g-and-closure`）：2C2G Nginx（`client_body_buffer_size 5m` + `proxy_buffering off` + IP SSL）、`systemd` 单进程部署模板与全仓最终验收。

---

## 共享接口冻结契约（Swarm 四位作者严格同频）

1. **`MainActivity.kt` 跨 Tab 回调契约**：
   - `TravelScreen(container, onInviteToParty: (city: String, destName: String) -> Unit)`
   - `PartyScreen(container, pendingDestination: Pair<String, String>?, onConsumePendingDestination: () -> Unit, onNavigateToMenuScanner: () -> Unit, onNavigateToFootprint: () -> Unit)`
   - `AssistantScreen(container, initialSubTab: Int, onSubTabConsumed: () -> Unit, onJumpToPartySession: (sessionId: String) -> Unit)`
   - `FootprintScreen(container, onQuickStartSquad: (squadId: String) -> Unit, onJumpToPartyLobby: () -> Unit)`
2. **`NativeHelpers.kt` 公共助手契约**：`openAmapNavigation(context, navUri, name, lat, lng)`, `copyToClipboard(context, label, text)`, `sharePlainText(context, text)`, `generateQrBitmap(content, sizePx = 512): Bitmap?`, `openAddToCalendarIntent(context, title, location, startEpochMillis)`, `showEscortReminderNotification(context, title, subtitle, navUri)`（含 `已在路上` / `一键导航` 2 个 `NotificationCompat.Action`）。
3. **Swarm 并行分工（全氦模型 `gemini-helium-high`，零重叠）**：
   - `tab1-travel-author`：`TravelScreen.kt`
   - `tab2-party-author`：`PartyScreen.kt`、`PartyMapAndPlanSheet.kt`、`PartyEscortAndPoster.kt`
   - `tab3-assistant-author`：`AssistantScreen.kt`、`MenuAndWaiterScreen.kt`
   - `tab4-wire-author`：`NativeHelpers.kt`、`FootprintScreen.kt`、`MainActivity.kt` + 实跑 `:app:assembleDebug --no-daemon`
   - `verifier-2c`（只读 `tlx-verify`）：核验 APK 编译、0 `x86_64`、全人话零黑话、全红线与既有 `pytest` 回归。

---

## 不动区与风险

- **不动区**：`server/`、`web/`、`docs/`、`.stitch/`、`AGENTS.md`、`.local-secrets/`、Slice 2B Gradle/Manifest/Database/Network 文件（除非编译期确有接口缺口需最小补全）。
- **风险与缓解**：Compose `MapView` 与垂直滚动容器嵌套滑动冲突须用 `requestDisallowInterceptTouchEvent` 妥善隔离；服务员忌口卡提亮须在 `DisposableEffect.onDispose` 严格恢复原始亮度。

---

## 验证方式

1. Android Debug 构建：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon` 退出码 `0`。
2. APK ABI 检查（`arm64-v8a` / `armeabi-v7a`，`0` 条 `x86_64`）+ Android UI 字符串零工程黑话扫描 + `pytest` 42 测全绿 + 独立只读 `tlx-verify` + `spec check`。

---

## 关键文件与接力

- **关键文件**：`android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelScreen.kt`、`android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyScreen.kt`、`android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantScreen.kt`、`android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/FootprintScreen.kt`、`android/app/src/main/java/com/gatherpoint/mvp/MainActivity.kt`
- **决策与理由**：4 个 Tab 各自独立包与文件，由 4 个氦模型作者并行实现并在 `MainActivity` 统一集成编译，最大化并发同时零文件冲突。
- **下一步**：启动 `task start android-tabs-complete`，4 路并行构建并实跑 `:app:assembleDebug` 验收归档，随后完成 Slice 3 部署收口。
