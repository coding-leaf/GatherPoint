# Plan: v230-holiday-packing-wheel

## 本片目标与改动（一个可独立验收的结果）
作为 v2.3.0 的 **Slice B2（日常看天挑吃喝生活工具闭环 · 轻量前后端协同，0 高德配额增量）**，打通「看天带物 & 选休假窗口约局 → 纠结时盲盒抽签 → 跨端收藏带坐标想去清单」高频生活链路：

1. **服务端 `TravelBriefingResponse` 增 2 个向后兼容可选字段（保持 OpenAPI 24 paths / 27 ops 零漂移）**
   - `server/app/gateways/holiday.py` 新增离线纯函数 `get_upcoming_14d_windows(start_date)`（基于本地 `chinesecalendar`，**0 外部 API 消耗**），输出未来 14 天内的法定假期、周末与调休补班预警日（`date`、`weekday_label`、`label`、`is_holiday`、`is_makeup_workday`、`days_from_today`）。
   - `server/app/routers/travel.py` 在 `GET /api/v1/travel/briefing` 中（仅当共享和风配额未熔断时）复用已内置 2h Geohash5 缓存的 `qweather.get_hourly(lat, lng, hours=24, city)`，截取未来 12 小时提炼 `HourlyWeatherSummary`（`min_temp_c`、`max_temp_c`、`temp_swing_c`、`rain_hours_count`、`first_rain_time`、`summary_text`）；熔断或失败时优雅返回 `None`，绝不阻塞主天气简报。
   - `server/app/schemas/travel_ai.py`、`docs/api-contract.yaml`（严格 OpenAPI 3.1.0，零 `nullable:`）与 Android `ApiModels.kt` 同步新增 `UpcomingWindowItem`、`HourlyWeatherSummary` 及 `TravelBriefingResponse` 的两个可选字段（默认 `[]` / `null`，100% 兼容旧 Room 缓存 JSON）。

2. **Tab 1「未来 14 天可约局窗口」抽屉 +「真实气象带物芯片条」**
   - 新增独立组件 `feature/travel/UpcomingHolidaySheet.kt`：点击 Tab 1 顶栏既有调休胶囊弹出底部抽屉，展示未来 14 天休假与调休补班预警列表；每个休假日附带 `48dp` **`约这天局 →`** 按钮，点击携带 `(city, targetDate)` 跳转 Tab 2 建局页自动预填目标日期。
   - 新增独立组件 `feature/travel/PackingAdviceBar.kt` + 纯 JVM 规则引擎 `buildPackingAdviceChips(briefing)`：100% 消费真实可用气象字段（`current` 温湿度风力、`minutelyBars` 2h 降雨、`hourlySummary` 12h 温差与晚间雨、`alerts` 预警、`indices` 穿衣/紫外线指数，**严禁消费写死的 `aqi=None`**），产出 2–4 个紧凑带物芯片（如 `带折叠伞`、`温差大加外套`、`注意防晒`、`防风保暖`），嵌入天气决策卡内、不撑破首屏布局。

3. **Tab 2「今天吃什么」Canvas 盲盒转盘 + 跨端带坐标「存想去」闭环（0 外部 API 消耗）**
   - 新增独立组件 `feature/party/DecisionWheelSheet.kt` + 纯 JVM 候选池构建逻辑 `buildDecisionWheelPool(...)`：
     - **Compose `Canvas` 扇形转盘** + `Animatable` 缓出物理减速旋转 + 跨扇区边界实时触发 `LocalHapticFeedback` 机械刻度震感 + 显式 `48dp`「开始抽签」按钮（严禁摇一摇）；
     - **3 级冷启动防空池**：① `当前局方案`（导入本局已生成候选真店，抽中后支持「查看详情 / 复制发群」）→ ② `想去与常去`（消费 Room `WISHLIST + WHITELIST`，带有效 GCJ-02 坐标直接「一键导航 / 约人去这」，无坐标老数据诚实降级为「约人去这」）→ ③ `热门品类保底`（内置 8 大精选聚餐/日常品类，抽中后支持「按品类建局」或「去 AI 找附近真店」），保证空机冷启动 100% 可顺畅演示；
     - 入口：Tab 2 征集大厅顶栏轻胶囊「今天吃什么」、Stage 2 方案页「帮我抽一家」，并在 `res/xml/shortcuts.xml` 增补第 4 个长按快捷方式「今天吃什么」（直达 Tab 2 并拉起盲盒抽屉，遵循一次性哨兵防回弹规则）。
   - **跨端补齐带坐标「存想去」**：
     - 在 Tab 2 方案详情抽屉（`PartyMapAndPlanSheet.kt`）与 Tab 3 AI 真店卡片（`AssistantScreen.kt`）补齐 `48dp`「存想去 / 已想去」按钮，写入带完整 `city / address / gcj02Lat / gcj02Lng` 的 `MerchantPreferenceEntity(verdict = "WISHLIST")`；
     - 在 Tab 4 `FootprintScreen.kt` 门店清单（想去/常去）为含有效坐标的条目补齐轻巧「导航」按钮（旧数据缺坐标时保持诚实隐藏）。

- **留待后续切片**：
  - **Slice C（`v230-charts-recap-cloud-photos`）**：Tab 2 Canvas 全员通勤耗时公平条形图与加权堆叠得分条 + 2C2G 服务端足迹合照上传持久化存储与同步接口 + Tab 4 足迹 AI 复盘文案与轻量商圈徽章 + `docs/prd.md` v2.3.0 更新。

## 不动区与风险
- **本片不动区**：
  - 不新增外部 HTTP 路由路径（保持 OpenAPI 24 paths / 27 ops 不变），不改动 `web/`；
  - 不新增 Gradle 第三方依赖，不改动 Room `version = 2` 表结构（直接消费 Slice A 已迁好的坐标列）；
  - 不修改 `NativeHelpers.kt`、`AppContainer.kt`、`abiFilters` 与高德隐私初始化顺序；
  - 绝不消耗高德 5,000 次/月搜索配额（盲盒转盘、14 天窗口、带物芯片全部 0 高德请求）。
- **已知风险与规避**：
  - `GET /api/v1/travel/briefing` 未命中缓存时因调用 `qweather.get_hourly(24h)` 会多计 1 次 `qweather:weather`（已有 2h Geohash5 缓存且共享硬熔断，熔断时自动跳过返回 `null`，可控且不突破日/月熔断）；
  - `docs/api-contract.yaml` 受 `test_openapi_contract.py`（Gate 1 零漂移）严格守门 → 必须同步以 OpenAPI 3.1.0 规范补齐 2 个新 Schema 与字段并跑全套 `pytest` 验证。

## 验证方式
1. **服务端契约与单测（必跑全绿）**：
   - `server\.venv\Scripts\pytest.exe server\tests -v`
   - 预期：`test_openapi_contract.py`（Gate 1 零漂移）及新增的 `get_upcoming_14d_windows`、`travel/briefing` 的 `upcoming_windows` + `hourly_summary`（含配额熔断跳过 `hourly_summary=None`）测试全绿。
2. **Android 单元测试 + Debug 全量编译（必跑全绿）**：
   - `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest :app:assembleDebug --no-daemon`
   - 预期：新增 `HolidayPackingAndWheelTest.kt`（覆盖真实气象带物规则引擎、3 级防空盲盒池组装与坐标可用性判断、Shortcut 盲盒路由解析、旧 JSON 缺新字段反序列化向后兼容）及全部既有单测全绿，Debug APK 编译通过。
3. **治理与回归守门**：
   - `node .trellis/bin/cli.js diff-tests` 与 `node .trellis/bin/cli.js spec check --strict` 全绿。
4. **已知未自动测项（待真机/模拟器快速点检）**：
   - Tab 1 点调休胶囊弹 14 天抽屉并点「约这天局 →」确认 Tab 2 自动预填目标日期；
   - Tab 2 盲盒转盘旋转动画、触觉震动与抽中结果操作按钮手感确认。

## 关键文件与接力
- **关键文件**：
  - `server/app/gateways/holiday.py`（增离线 `get_upcoming_14d_windows`）
  - `server/app/schemas/travel_ai.py` & `docs/api-contract.yaml`（增 `UpcomingWindowItem`、`HourlyWeatherSummary` 及 `TravelBriefingResponse` 2 可选字段）
  - `server/app/routers/travel.py`（`briefing` 接入 `upcoming_windows` 与 2h 缓存 `get_hourly` 汇总）
  - `server/tests/test_travel_and_assistant.py` & `server/tests/test_openapi_contract.py`（补齐双字段与熔断测试）
  - `android/app/src/main/java/com/gatherpoint/mvp/core/network/ApiModels.kt`（同步 DTO）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/travel/UpcomingHolidaySheet.kt` & `PackingAdviceBar.kt`（新建独立组件与纯规则引擎）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/DecisionWheelSheet.kt`（新建 Canvas 盲盒转盘与 3 级防空池）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelScreen.kt`、`feature/party/PartyScreen.kt`、`feature/party/PartyMapAndPlanSheet.kt`、`feature/assistant/AssistantScreen.kt`、`feature/footprint/FootprintScreen.kt`、`MainActivity.kt`、`core/work/StaggeredDepartureCalculator.kt`、`res/xml/shortcuts.xml`、`res/values/strings.xml`（最小挂接与带坐标存想去闭环）
  - `android/app/src/test/java/com/gatherpoint/mvp/HolidayPackingAndWheelTest.kt`（新建行为单测）
- **治理变更**：`.trellis/spec/server-contracts.md`（同步记录 `TravelBriefingResponse` 2 个新增可选字段与 `get_hourly` 2h 缓存约定）
- **决策与理由**：
  - **选「扩展现有 `GET /api/v1/travel/briefing` 增加 2 个可选字段」弃「新建独立 `/holiday-guide` 与 `/hourly` 路由」**：保持 24 paths / 27 ops 契约稳定，减少移动端冷启动请求次数，且旧 Room 缓存 JSON 靠默认空值 100% 向后兼容。重评前提：无。
  - **选「盲盒 3 级防空池（方案池 → 本地想去/常去 → 内置 8 品类保底）」弃「仅消费本地收藏」**：彻底杜绝答辩新机/空数据演示时转盘空转冷场，且全程 0 高德配额消耗。重评前提：无。
- **下一步**：用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start v230-holiday-packing-wheel` 进入编码实现（也可在新会话中运行 `node .trellis/bin/cli.js task use v230-holiday-packing-wheel` 接力）。
