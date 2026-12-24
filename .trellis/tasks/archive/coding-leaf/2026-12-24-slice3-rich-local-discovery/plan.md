# Plan: Slice 3 — 充实 4 Tab 高频体验与顺手打磨细节（slice3-rich-local-discovery）

## 本片目标与改动（仅 1 个可独立验证的最小闭环）
- **本片唯一闭环**：在不突破既有 27 接口 OpenAPI 契约、不造假数据、不浪费高德配额的前提下，充实全部 4 个 Tab 的日常高频功能，彻底消除冷启动“空荡感”，并顺手收口前两片留下的 5 处非阻塞小瑕疵；**不写正则扫描脚本、不改规约/文档**。
- **拟触达核心文件（11 个源码/配置 + 3 个独立行为单测，3 路氦代理零重叠并行）**：
  - **组 A（`travel-rich`｜Tab 1 出行充实 + 定位/选点细节打磨）**：
    1. 新建 `android/app/src/main/java/com/gatherpoint/mvp/core/ui/QuickPlacesStore.kt`：本地持久化「常用地点（家/公司/学校/自定义）」与「最近搜索历史」纯数据存储及去重逻辑。
    2. 修改 `android/app/src/main/java/com/gatherpoint/mvp/core/location/LocationHelper.kt`：海外英文地名不再误拼中文“市”。
    3. 修改 `android/app/src/main/java/com/gatherpoint/mvp/core/ui/MapPickerDialog.kt`：过滤 Google Plus Code（如 `6G79+VFM`）不直接用作选点展示名。
    4. 修改 `android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelScreen.kt`：新增「常用地点（家/公司/学校）」真实选点保存与一键比价快捷条、本城热门商圈快选芯片与最近搜索回填、以及按当前天气联动的「今日出行灵感」直达卡。
    5. 新建单测 `android/app/src/test/java/com/gatherpoint/mvp/QuickPlacesAndLocationPolishTest.kt`。
  - **组 B（`party-assistant-rich`｜Tab 2 聚点 & Tab 3 AI 助手充实 + 细节打磨）**：
    6. 新建 `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyTemplatesAndHelpers.kt`：4 套场景快捷开局模板、微信群约饭/催填话术生成器、3 人开算门槛校验与远端签到状态同步纯函数。
    7. 修改 `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyScreen.kt`：新建页增加横滑「场景快捷开局」模板卡；征集大厅增加「复制催填文案」按钮；`<3` 位活跃成员时显式提示「至少 3 位参与同伴才能算公平方案」并禁用开算按钮。
    8. 修改 `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyEscortAndPoster.kt`：当远端 `checkins` 包含团长最新状态（如通知栏触发的「在路上」）时，顶部 4 态胶囊自动同步高亮对应状态。
    9. 修改 `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantScreen.kt`：将首屏空态升级为 2×2 高频本地生活场景工具卡网格（今日避雨/去哪吃、预算人数配菜建议、群聊截图建局、附近高口碑聚餐真店），消除首屏大面积留白。
    10. 新建单测 `android/app/src/test/java/com/gatherpoint/mvp/PartyTemplatesAndPolishTest.kt`。
  - **组 C（`footprint-rich`｜Tab 4 个人吃喝档案充实 + 顶栏细节打磨）**：
    11. 修改 `android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/FootprintScreen.kt`：复用 Room `merchant_preferences` 支持「想去清单（`WISHLIST`）/ 红榜（`WHITELIST`）/ 避雷（`BLACKLIST`）」三态主动搜店收藏（调用真实锁城 `/api/v1/geo/search`）并支持一键导航或「约人去这」；新增「手动补录聚会手账」弹窗（真实搜店拿真坐标点亮地图、支持本地合照不上云）。
    12. 修改 `android/app/src/main/java/com/gatherpoint/mvp/MainActivity.kt` 与 `android/app/src/main/AndroidManifest.xml`：`MainActivity` 补齐 `android:launchMode="singleTop"`；顶栏连接状态胶囊微调为更简洁的成品样式（已连上收敛为低干扰小圆点图标，未连上保持清晰提示）；打通足迹/想去清单「约人去这」直达 Tab 2 建局。
    13. 新建单测 `android/app/src/test/java/com/gatherpoint/mvp/FootprintWishlistAndManualEntryTest.kt`。
- **留待后续切片**：无（本片完成后 4 Tab 既有硬伤与高频充实度均已闭环）。

## 不动区与风险
- **不动区**：`server/`、`web/`、`docs/`、`AGENTS.md`、`.local-secrets/`；Room 数据库表结构保持 v1 不破坏既有本地数据；`abiFilters` 严禁包含 `x86_64`；UI 零工程黑话。
- **风险与缓解**：复用 `merchant_preferences.verdict` 增加 `"WISHLIST"` 不需要升级 Room Schema，且 `PartyScreen.kt` 现有 `filter { it.verdict == "WHITELIST" }` / `filter { it.verdict == "BLACKLIST" }` 保持天然隔离，可在后续开局按需复用。

## 验证方式
1. 真实行为单测与构建：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest :app:assembleDebug --no-daemon` 全部单测全绿且 APK `x86_64 = 0`，后端 `pytest` 42/42 全绿。
2. 本机 `emulator-5554` 装包实跑 4 Tab 截屏与真实日志验证：
   - Tab 1：常用地点保存（家/公司真坐标）+ 快捷芯片一键填充 + 地图选点过滤 Plus Code 截屏；
   - Tab 2：场景快捷开局模板 + 大厅「复制催填文案」与 3 人门槛提示截屏；
   - Tab 3：AI 助手 2×2 场景工具卡首屏截屏；
   - Tab 4：主动搜店加入「想去清单」+「手动补录聚会手账」（真实搜索上海/杭州门店入库 Room 并点亮地图）截屏；
   - 全量 `logcat` 零 `FATAL EXCEPTION`、零 `UnsatisfiedLinkError`。

## 关键文件与接力
- **关键文件**：`QuickPlacesStore.kt`、`TravelScreen.kt`、`PartyTemplatesAndHelpers.kt`、`PartyScreen.kt`、`PartyEscortAndPoster.kt`、`AssistantScreen.kt`、`FootprintScreen.kt`、`MainActivity.kt`、`AndroidManifest.xml`
- **决策与理由**：全部新能力均建立在真实高德锁城搜索与本地 Room/SharedPreferences 存储之上，零假店、零 Schema 破坏迁移、不改动 27 接口服务端契约。
- **下一步**：启动 `task start slice3-rich-local-discovery`，派发 3 路氦代理并行编码。
