# Plan: server-weather-h5-poi-fixes

## 本片目标与改动（仅 1 个可独立验证的最小闭环）

一次性打通三轮实机验收中暴露的 4 项跨端与服务端真 Bug，让「全国任意市县天气」「微信/浏览器打开 H5 邀请页」「AI 助手真实餐饮推荐」「异地城市浏览周边便民」全部形成端到端闭环：

1. **全国任意市/县/区实时天气（柳州市、安吉县、迪庆州等）**
   - `server/app/gateways/qweather.py`：新增 `lookup_city_center(city)`，先查现有 14 城内存快表，未命中再查 SQLite `geo_search_cache`（独立前缀键 `city_center:{normalized}`，30 天 TTL + stale fallback，无需新建表），再调用已实测连通的和风 `/geo/v2/city/lookup?location=<city>&range=cn`（共享 `qweather:weather` 45,000/月配额熔断桶，零消耗高德 5,000/月搜索配额）。
   - `server/app/routers/travel.py` 与 `server/app/agent/tools.py`：`get_travel_briefing` 与 `tool_fetch_weather` 统一接入 `lookup_city_center(city)`，全国任意市、县、区、自治州均可查实时天气与 5 分钟级降水。

2. **修复 H5 邀请页 `/join/{share_code}` 404 与前端解析空码 Bug**
   - `server/app/main.py`：同时挂载 `/s/{share_code}` 与 `/join/{share_code}`（均标记 `include_in_schema=False`，保持 OpenAPI Gate 1 的 24 paths / 27 ops 契约零变动）。
   - `web/js/api.js:51`：将路径正则从 `/\/s\/([A-Za-z0-9]+)\/?$/` 升级为 `/\/(?:s|join)\/([A-Za-z0-9]+)\/?$/`，确保通过 `/join/{share_code}` 打开 H5 时正常解析 `share_code` 并加载聚会与填表交互。

3. **修复 AI 助手美食推荐混入汽车 4S 店（冠松丰田）并清理后端可见黑话**
   - `server/app/gateways/amap.py`：`search_landmarks` 增加可选参数 `types: str | None = None`，非空时传给 `/v5/place/text` 并纳入缓存键，不影响普通地标搜索缓存。
   - `server/app/agent/tools.py` & `server/app/agent/graph.py`：
     - `tool_search_real_pois` 在 fallback 到 `search_landmarks` 时透传 `_infer_around_types(keyword)`（默认餐饮 `050000|050500`）、对整句用户提问归一化检索关键词（避免把整句对话当店名搜），并按允许大类前缀（`05` 餐饮 / `08` 休闲娱乐）过滤候选 POI，杜绝汽车 4S 店等无关品类混入；
     - 清理 `tools.py:668,670`、`graph.py:108,125`、`qweather.py:526`、`lifecycle.py:153,170` 中暴露给用户的工程/PRD 黑话（「三联业态」「改局草案」「聚会局」改为自然口吻「聚会提议」「聚会」「适合室内外聚餐游玩」；保留 `_DRAFT_KEYWORDS` 意图匹配词不受影响）。

4. **修复 Android Tab 1 切异地城市后点周边便民被强行弹回 GPS 城市**
   - `android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelScreen.kt`：
     - 为 `fetchAndApplyCurrentLocation` 增加 `allowSwitchCity: Boolean` 区分调用来源：仅「用户主动点击出发地定位」或「冷启动首次自动定位」允许自动切城；
     - 在周边便民区块触发查询且当前 `originPlace == null` 时，不再自动把用户手动切换的异地城市覆盖回 GPS 所在地：改为在当前选定城市内引导选择具体地点（或若用户已定位且同城则直接使用当前位置），彻底消除切到安吉县点充电桩被弹回上海的错乱体验。

- **留待后续切片**：无（本片完成后重启本机后端与重装模拟器 APK，端到端实测闭环）。

## 不动区与风险
- **不动区**：OpenAPI 既有 24 paths / 27 ops 契约不变；SQLite 表结构不新增迁移表（直接复用 `geo_search_cache`）；严禁将城市天气坐标解析接到 `amap:search`（保护 5,000 次/月免费搜索配额）；严禁修改 Android ABI 过滤规则与高德隐私初始化顺序。
- **风险与缓释**：本地后台运行的旧 `uvicorn` 进程不会自动热重载，后端代码修改验收通过后须重启本机 `uvicorn` 进程，再在模拟器 Chrome 实测 H5 页面渲染。

## 验证方式
1. **服务端全量单测 + 契约校验**：
   `server\.venv\Scripts\pytest.exe server\tests -v && node .trellis/bin/cli.js spec check --strict`
   新增覆盖 `/join/{share_code}` 返回 200、`lookup_city_center` 缓存与降级、餐饮 POI 过滤掉非餐饮 `typecode`（如 `020100` 4S 店）的单元测试；预期全绿且 `test_openapi_contract.py` 通过。
2. **Android 构建与单测 + 模拟器端到端实机验证**：
   `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest :app:assembleDebug --no-daemon`
   重启本机后端后，在 `emulator-5554` 实测并截屏确认：(a) 切到「安吉县 / 柳州市」实时显示真实天气；(b) 切到「安吉县」点周边便民不再弹回「上海市」；(c) Tab 2 点击「浏览器打开」Chrome 正常渲染 H5 填表页（非 404）；(d) Tab 3 问「今天去哪吃」仅返回真实餐饮门店且无黑话。

## 关键文件与接力
- **关键文件**：
  - `server/app/gateways/qweather.py`
  - `server/app/routers/travel.py`
  - `server/app/main.py`
  - `web/js/api.js`
  - `server/app/gateways/amap.py`
  - `server/app/agent/tools.py`
  - `server/app/agent/graph.py`
  - `server/app/services/lifecycle.py`
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelScreen.kt`
  - 测试：`server/tests/test_web_h5.py`、`server/tests/test_travel_and_assistant.py`、`server/tests/test_gateways_and_health.py`
- **决策与理由**：
  - **和风 `/geo/v2/city/lookup` + `geo_search_cache`（选用） vs 高德搜索（弃用）**：已实测专属和风 Host 返回 `200`（如安吉县 `30.63197, 119.68789`），走 45,000 次/月宽裕桶并 30 天落库缓存，零消耗高德 5,000 次/月搜索配额；若未来更换天气供应商再重评。
  - **双路由 `/s/` + `/join/` 与双正则（选用） vs 仅改单侧（弃用）**：同时兼容已发出的 `/join/` 链接与既有 `/s/` 测试/文档，且均 `include_in_schema=False` 不破坏 OpenAPI 契约。
  - **异地无出发地时点周边便民默认行为**：直接打开该城市内的地点搜索框（`LandmarkSearchDialog`）让用户选具体商圈/位置后再查周边，避免用距用户实际目的地几十公里的「县城中心」返回不准的充电桩/公厕，且绝不触发 GPS 把城市弹回上海（如你更希望直接按县城中心先查出结果，确认时说一声即可切换）。
- **下一步**：待用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start server-weather-h5-poi-fixes` 进入 `building` 态实施并端到端实机验证。
