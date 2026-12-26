# Plan: android-ui-redesign

## 本片目标与改动（仅 1 个可独立验证的最小闭环）

彻底重设计 Android 客户端的视觉体系、交互流与文案（聚焦用户反馈的 1–6 项核心问题及全量 4 Tab 源码自查出的真实缺陷），让 App 摆脱“开发调试工具拼接感”，达到自然直白的消费者级体验。所有改动严格限定在 `android/` 客户端内，零后端契约破坏。

### 问题逐项落地清单

1. **痛点 #1 — 彻底消灭顶栏「未连上」红标与“手动启动连接后端”开发者泄露**
   - `MainActivity.kt` + `di/AppContainer.kt`：
     - 从首页顶栏 `ShellTopBar` 彻底移除「未连上 / 未检测 / 连接中」胶囊及后端地址齿轮弹窗入口；顶栏合并瘦身，消灭 Shell 顶栏与 Tab 1 顶栏重叠的双层 108dp 冗余高度。
     - 修复 `AppContainer` DataStore 初始化竞态（暴露 `prefsLoaded` 等待配置就绪后再发首帧请求），加入前台恢复（`ON_RESUME`）与网络恢复静默自动重连，并在连接恢复后自动刷新当前页数据。
     - 真正离线/超时时仅在对应页面内容区给克制的重试轻提示，不向普通用户暴露 IP/端口/URL。
     - 开发者自定义服务器地址调试入口收口至 Tab 4「足迹/我的」最底部版本号**连续点击 5 次**隐藏彩蛋触发。

2. **痛点 #2 — 彻底消灭「手写城市名，如宁波市」，升级为全国城市选择器（全 App 复用）**
   - 新建 `core/ui/ChinaCitiesData.kt` + `core/ui/CityPickerSheet.kt`：
     - 纯本地内置全国所有直辖市、省会、地级市及热门县级/旅游城市静态数据（含省份、全拼、简拼，按 A–Z 分组），**零高德 API 消耗**。
     - 宽敞 `ModalBottomSheet`：顶部即时拼音/汉字搜索过滤（点击即选，无“确定”手写框）+「当前定位城市」一键自动定位（复用 `LocationHelper.fetchCurrentLocation`）+ 最近使用/热门城市 4 列网格 + A–Z 分组城市列表与快速字母索引。
     - 统一调用 `LocationHelper.ensureCitySuffix` 标准化城市名（避免服务端 `"杭州"` vs `"杭州市"` 缓存分裂），同时替换 Tab 1、Tab 2（建局）、Tab 4（小队/足迹）三处手写城市框。

3. **痛点 #3 — Tab 1 出行页全面瘦身重构，消灭「意义不明」与重复按钮**
   - `feature/travel/TravelScreen.kt`：
     - **天气决策卡**：删除后端写死 `aqi=None` 导致永远展示的「空气待定」废胶囊；修复首帧白板闪动；2 小时全 0 降水时给出直观「未来 2 小时无雨」结论；去掉「展示缓存数据」技术黑话与折叠区重复字段。
     - **起终点与出行比价卡**：收拢 4 处地图选点与 3 处定位重复入口，改造成高德/滴滴式紧凑双行路线卡（起点绿点 + 定位图标、终点橙点 + 地图选点图标、右侧固定位置互换按钮）；彻底删除灰色「暂时无法获取定位…」横条和下方重复的「定位当前位置」「地图选点」大按钮；起终点就绪后支持直接查路线与费用，文案直白（“查路线与估价”），删除“额度受限”等内部词。
     - **周边便民卡**：标题右侧放轻盈双态切换（附近 / 目的地周边），4 个分类（停车场、24h 药店、充电桩、公厕）改为**4 列等宽宫格（绝不截断第 4 项）**；删掉「先选择当前位置，才能查附近便民」「点上方分类按需查询最近点位」说明书废话，点击分类时若无定位自动尝试定位或轻引导选点。
     - **移除套话卡片**：砍掉与天气卡/约人按钮高度重复的「今日出行灵感」规则套话卡。

4. **痛点 #4 — 消灭「正餐 + 室内续摊」等 PRD 黑话，并修复底部「刷新失败」幽灵红条**
   - `feature/party/PartyScreen.kt` / `PartyMapAndPlanSheet.kt` / `PartyEscortAndPoster.kt` / `PartyTemplatesAndHelpers.kt`：
     - 「聚会形式：只吃正餐 / 正餐 + 室内续摊」改为一眼秒懂的人话：**「这次怎么约」→「只吃顿饭」（专心聚餐） vs 「吃完顺便玩」（正餐 + 步行可达的咖啡/桌游/KTV/电影等）**。
     - 全量替换 PRD/工程黑话：`室内续摊/续摊`、`免装填表`、`5 维匹配度`、`规则速算模式`、`同楼综合体/同楼零淋雨`、`征集大厅`、`建局/空局`、`定案`；统一跨页术语（统一「不喝酒」、「常去」）。
     - **修复底部红条 Bug**：`PartyScreen.kt` 切到新建聚会页（`isCreatingNew = true`）或从 Tab 1 跳入时清空 `statusError`，`refreshSession()` 改用 `readablePartyError` 并附带关闭/重试入口，不再吞错或把旧错误泄漏到新建页。

5. **痛点 #5 — 彻底重构「添加同伴」弹窗，解决“丑爆了”和“不支持指定”**
   - `core/ui/Theme.kt`（修全局视觉根因）+ `core/ui/GpComponents.kt`（新建共享基础组件）+ `feature/party/PartyScreen.kt`：
     - **修复全局视觉硬伤**：将 `GatherPointColorScheme.outline` 由深灰 `#6B6560` 改为柔和线色 `WarmStone`，并封装统一共享组件 `GpChoiceChip`（未选中清爽无黑框、选中淡橙底+品牌橙描边，彻底纠正视觉重心反转）、`GpInputField`（外置清晰小标题+圆角填充底，彻底根治 `OutlinedTextField` 浮标切开灰底裂开的问题）、`GpSegmentedSwitch`、`GpSheetHeader`。
     - **重构 `MemberEditorDialog` 为宽敞 `ModalBottomSheet`**：
       - **出发地支持指定**：同时提供「关键词搜索」+「地图选点指定」（复用 `MapPickerDialog`），清清楚楚展示已选地点。
       - **出行方式补全**：4 项等宽带图标卡（地铁公交 / 打车 / 自驾 / 补上后端已支持的步行 `WALKING`）。
       - **人均预算无截断无丑浮标**：整齐均分档位（¥80 / ¥120 / ¥150 / ¥200 / ¥300 / 自定义），点自定义平滑展开数字键盘输入（`KeyboardType.Number`，范围与后端对齐 `10..5000`）。
       - **忌口无裂缝 + 支持指定**：用 `FlowRow` 紧凑排布 6 项硬忌口（彻底消灭 2×3 网格中间裂缝），并新增**「想吃 / 饭后想去（可指定）」**直接开放后端已支持且已参与打分的 16 项 `prefer_categories`（火锅/烧烤/川湘/粤浙/日韩/西餐 & 桌游/KTV/咖啡甜品/电影/电玩/台球/清吧/逛展），同时支持**自定义忌口备注**（端侧持久化并自动带入服务员忌口大字卡）。

6. **痛点 #6 — 全量自查与顺手修复其余真实问题**
   - `core/ui/MapPickerDialog.kt`：禁止将裸经纬度直接当地名展示；无定位权限点定位按钮时明确引导授权；将“准星”改为“定位点”；统一 16dp 圆角与生命周期防双触发。
   - `MainActivity.kt`：Tab 切换采用状态保留（`saveable` / 避免切 Tab 销毁重置状态与重复耗配额）。
   - `PartyMapAndPlanSheet.kt`：修复 `ScoreBarRow("加分项", ..., 10)` 分母错误（后端满分是 `5`）；补全「常去/避雷」激活态视觉反馈；`MapView` 补 `destroyOnce` 幂等销毁。
   - `AssistantScreen.kt` & `MenuAndWaiterScreen.kt`：修复取消选图残留输入框文本；输入框支持 `ImeAction.Send`；去黑话（「聚会草案」→「聚会提议」、「正餐+室内续摊」→「吃完顺便玩」、「需嘱微调」→「提醒微调」）；拉取当前聚会忌口失败时显式告警不再静默吞错；单人点菜/服务员忌口大字卡支持自定义忌口备注。
   - `FootprintScreen.kt`：替换重复的手写城市框为共享 `CityPickerSheet`；将挤窄的 `SquadEditorDialog` 与 `AddMerchantPreferenceDialog` 升级为 `ModalBottomSheet`（并支持编辑小队成员与步行模式）；简化冷启动 5 层堆叠空态；统一术语（「不喝酒」「常去」）；底部版本号连点 5 次挂载隐藏开发者服务器设置。

- **留待后续切片**：
  1. 后端路由与召回修复（本片实机验收新发现）：`server/app/services/lifecycle.py:436` 下发 `/join/{share_code}` 与 `server/app/main.py:441` 挂载 `/s/{share_code}` 不一致导致 H5 404；AI 助手餐饮召回混入非餐饮 POI（如 4S 店）与后端 Prompt「改局草案」黑话。
  2. 后端为成员新增自由文本 `custom_avoid_notes` 字段持久化并接入 AI 排雷（本片零后端改动，自由文本忌口先存端侧 `CustomAvoidNotesStore` 直通服务员忌口大字卡）。
  3. 同步更新 [PartyTemplatesAndPolishTest.kt](android/app/src/test/java/com/gatherpoint/mvp/PartyTemplatesAndPolishTest.kt) 旧文案断言（`"10 秒免装填表"`），以及大文件深度拆包重构。

### Swarm 并行编排方案（全员使用氦 `gemini-helium-high`）

全部 4 个代码作者严格按文件目录零重叠并行，先由 `shell-city` 第一时间落地 `Theme.kt` + `GpComponents.kt` 并在板上公布组件签名，其余 3 组消费共享组件，最后由只读 `verifier` 统一编译并在已连接的 `emulator-5554` 实机逐页截屏验收：

| Worker | 模型 | 独占修改范围（严禁越界） | 交付职责 |
|---|---|---|---|
| `shell-city` | `gemini-helium-high` | `core/ui/*` (`Theme.kt`, `GpComponents.kt`, `ChinaCitiesData.kt`, `CityPickerSheet.kt`, `MapPickerDialog.kt`), `di/AppContainer.kt`, `MainActivity.kt` | 全局共享组件库、消灭未连上红标与启动竞态、全国城市选择器、地图选点精修、Tab 状态保持 |
| `travel-ux` | `gemini-helium-high` | `feature/travel/TravelScreen.kt` | Tab 1 全量瘦身重设计（去空气待定、合并路线入口、便民 4 宫格、去灵感套话） |
| `party-ux` | `gemini-helium-high` | `feature/party/*` (`PartyScreen.kt`, `PartyMapAndPlanSheet.kt`, `PartyEscortAndPoster.kt`, `PartyTemplatesAndHelpers.kt`) | 消灭 PRD 黑话、修 `statusError` 泄漏、重构「添加同伴」BottomSheet（地图选点+偏好指定+无裂缝忌口）、修 `bonusScore` 分母等 |
| `other-tabs-ux` | `gemini-helium-high` | `feature/assistant/*` (`AssistantScreen.kt`, `MenuAndWaiterScreen.kt`), `feature/footprint/FootprintScreen.kt` | Tab 3/Tab 4 全量视觉与文案重构、弹窗升级 BottomSheet、修取消选图与忌口静默吞错、挂载隐藏开发者入口 |
| `verifier` | `gemini-helium-high` | 只读（不改源码） | 先对当前模拟器截改前基线；再跑 Gradle Debug 构建、`adb install` 安装至 `emulator-5554`、逐页实机操作截屏并用视觉检查逐条验收 1–6 项 |
| `monitor` | `gemini-helium-high` | 只读 | Swarm 防卡死监控（`swarm_monitor` 技能） |

## 不动区与风险
- **不动区**：`server/` 后端代码与全部既有 HTTP/JSON 契约保持不变；`android/app/build.gradle.kts` 的 ABI 过滤规则（严禁加入 `x86_64`）与高德隐私合规初始化顺序严禁改动；严禁引入打字实时调高德联想搜索（城市搜索必须纯本地字典）。
- **风险与缓释**：4 个作者并行编辑同一工作区存在共享组件签名不同步风险 → 强制由 `shell-city` 首步提交 `GpComponents.kt` 签名并在 Swarm 板上通知其余 3 组，且由 `verifier` 独占 Gradle 编译与真机验收，避免并发构建锁死。

## 验证方式
1. **Android Debug 构建**：
   `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon`
   预期：`BUILD SUCCESSFUL`，无编译警告错误。
2. **模拟器实机逐页截屏与日志核查（`emulator-5554` + 本地 `127.0.0.1:8000` 后端）**：
   `adb -s emulator-5554 install -r android/app/build/outputs/apk/debug/app-debug.apk`
   逐一打开并截屏肉眼核查：(a) 首页顶栏无「未连上」；(b) 全国城市选择器即时搜索+定位+A–Z分组；(c) Tab 1 路线卡与 4 宫格周边便民；(d) Tab 2 聚会安排无黑话无幽灵红条；(e) 添加同伴 BottomSheet（无黑框/无裂缝/无截断/支持地图选点与偏好指定）；(f) Tab 3 AI 参谋/拍菜单与 Tab 4 足迹页；同时查 `adb logcat` 无崩溃异常。

## 关键文件与接力
- **关键文件**：
  - `android/app/src/main/java/com/gatherpoint/mvp/core/ui/Theme.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/core/ui/GpComponents.kt`（新建）
  - `android/app/src/main/java/com/gatherpoint/mvp/core/ui/ChinaCitiesData.kt`（新建）
  - `android/app/src/main/java/com/gatherpoint/mvp/core/ui/CityPickerSheet.kt`（新建）
  - `android/app/src/main/java/com/gatherpoint/mvp/core/ui/MapPickerDialog.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/di/AppContainer.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/MainActivity.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelScreen.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyScreen.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyMapAndPlanSheet.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyEscortAndPoster.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyTemplatesAndHelpers.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantScreen.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/MenuAndWaiterScreen.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/FootprintScreen.kt`
- **决策与理由**：
  - **零后端改动 vs 扩后端自由忌口字段**：实查 `server/app/schemas/party.py` 发现后端 `prefer_categories` 已原生支持 16 项正餐+下场偏好且参与打分（之前 UI 漏掉未展示），而 `hard_avoid_tags` 为 6 项闭合枚举。默认优先**纯端侧闭环**：立即开放地图选点、步行模式、16 项菜系/下场偏好指定，并将自定义忌口备注存端侧直通服务员忌口卡；如用户希望自由文本忌口同步给同行人与 AI 选店，可确认后扩后端可选字段。
  - **纯本地全国城市库 vs 调高德行政区 API**：遵循高德 5,000 次/月配额红线，静态内置全国城市字典实现毫秒级本地拼音/中文检索，零 API 消耗。
  - **所有 Swarm 代理模型**：按用户指令统一指定 `gemini-helium-high`（氦）。
  - **实施期补修决策（实机反馈驱动）**：
    - `AppContainer.kt` 新增回环地址静默自愈（`127.0.0.1`/`localhost` 不可达时自动短超时探测并持久化至 `10.0.2.2:8000`），解决模拟器未设 `adb reverse` 时的断连。
    - `NativeHelpers.kt` / `AppContainer.kt` 统一收口 `resolveReachableUrl`，重写后端默认下发的 `127.0.0.1` 邀请链接为当前可达 `serverBaseUrl`。
    - `LocationHelper.kt` 补全福建全 9 地级市坐标并拦截境外默认坐标；`MapPickerDialog.kt` 新增顶部手动触发地点搜索栏（严守零打字联想红线）。
    - 全 App 清扫「人均待定 / 空气待定 / 未记录成员 / 待标实到 / 待评价 / 营业时间建议致电确认」等无数据废占位，Tab 3 推荐商家收拢为单卡细分隔紧凑列表，Tab 1 周边便民在无目的地时隐藏切换开关。
- **下一步**：待用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start android-ui-redesign`（若触发大步幅提示则视确认情况推进），随即启动氦代理 Swarm 按分工并行实施与模拟器实机截屏验收。
