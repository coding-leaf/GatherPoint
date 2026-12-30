# Plan: ai-md-rich-cards-weather-nav

## 本片目标与改动（一个可独立验收的结果）
将 Tab 3 AI 助手从“纯文本裸出 Markdown、仅能查实时天气、缺少导航/天气富卡片”升级为**支持 Markdown 与表格排版、未来 7 天逐日天气卡、路线对比与一键原生导航卡**的多模态本地生活参谋，并同步修复有坐标搜店丢弃 `keyword` 与方案生成 Stage 1 串行超时残余隐患。

### 跨端联动流程
```text
User Query (天气 / 路线 / 导航 / 找店)
  └─▶ DeepSeek ReAct (tools.py / graph.py)
       ├─ get_weather ──▶ QWeather (now + alerts + daily_7d[可选增强]) + holiday(14d离线)
       │                  ──▶ SSE: weather_card + metadata_json
       ├─ compare_commute ─▶ Amap (测距/公交/骑行，缺起点时直出目的地导航卡)
       │                  ──▶ SSE: commute_card (含 dest GCJ-02 + amap_nav_uri) + metadata_json
       ├─ search_places ──▶ Amap search_around (泛类共享缓存 / 具名先本地匹配再 :kw= 隔离)
       │                  ──▶ SSE: poi_cards + metadata_json
       └─ text_delta ─────▶ Android AssistantChatCard:
                             [核查胶囊(历史可展开)] → [天气卡 / 导航对比卡] → [Markdown+表格正文(不回缩)] → [POI卡 / 草案卡]
                             └─ 点击「一键导航」──▶ MapNavigationHelper.openMapNavigation (GCJ-02 原生选择器)
```

### 具体改动清单
1. **服务端 AI 工具与富卡片 SSE 协议（`server/` + `docs/api-contract.yaml`）**
   - **7 天天气预报复用**：扩展 `get_weather`（新增可选 `forecast_days: 1..7`，默认 `7`），在 `tool_fetch_weather` 中并发调用 `qweather.build_weather_snapshot`、`qweather.get_alerts` 与已封装好的 `qweather.get_daily_7d`（`get_daily_7d` 失败/熔断时降级为空列表并透传降级码，绝不把实时天气判为不可用），叠加 0 配额 `holiday.get_upcoming_14d_windows()` 标注周末/假日/补班标签；更新 `STATIC_SYSTEM_PROMPT` 与 Layer 2 注入未来 7 天节假日摘要。
   - **出行对比与一键导航卡**：扩展 `compare_commute` 同时支持「两地耗时对比 + 导航」与「单目的地快速导航卡」（解析到目的地坐标但缺起点时仍返回 `available=True, navigation_only=True` 的导航卡），补充返回 `origin_gcj02_lat/lng`、`dest_gcj02_lat/lng`、`amap_nav_uri`；修复核查摘要露出 `DRIVING/TRANSIT/BICYCLING` 英文枚举，并将核查完成态文案改为中文过去时。
   - **有坐标搜店关键词修复**：扩展 `AmapGateway.search_around` 支持可选 `keywords: str | None = None`；泛类大词保持无关键词共享缓存键（复用 `planner.py`/`travel.py` 25 条缓存），具名/细分菜系先零配额匹配无关键词本地缓存，未命中再调带 `keywords` 的 `search_around` 并隔离缓存键 `:kw={normalized}`，守住高德 5,000 次/月配额红线。
   - **契约与历史持久化**：在 `AiStreamEventType` 末尾同序追加 `weather_card`、`commute_card`，新增 `AiWeatherForecastDay`、`AiWeatherCardEventData`、`AiCommuteOptionItem`、`AiCommuteCardEventData`、`AiStepItem`；`AssistantMessageItem` 增加默认可空字段 `weather_card=None`、`commute_card=None`、`steps=[]`（不入 `required`，兼容历史 `metadata_json`）；在 `_node_execute_tools` 尾部发射（`step_done` 后、`text_delta` 前）并用 `_TurnRuntime` 去重标志防多轮重发，补齐 `stream_chat` 事件分发白名单；同步更新 `docs/api-contract.yaml` 与 `test_openapi_contract.py` 的 `_REQUIRED_OBJECT_SCHEMAS`。
   - **方案生成 Stage 1 超时加固**：将 `planner.py` Stage 1（`CALC_HUB`）的 `hub × 公交` 查询改为受 `AsyncTokenBucket(≤2.0 QPS)` 统一节流的单呼有界并发（单呼小超时 + Stage 1 预算护栏，超时单项回落 `estimate_commute` 直线估算，各 hub 独立收集 `(summary, degs)` 后按固定顺序归并）；在 `AmapGateway.close()` 回收令牌桶 `_drainer` 后台任务。

2. **Android Tab 3 Markdown 渲染、富卡片与原生导航（`android/`）**
   - **成熟 Markdown 解析库 + 暖瓷渲染组件（`android/app/build.gradle.kts` + `feature/assistant/AssistantMarkdown.kt`）**：引入纯 JVM 成熟标准库 `org.commonmark:commonmark`、`commonmark-ext-gfm-tables`、`commonmark-ext-gfm-strikethrough`（锁定最新兼容版，Java 11+ / API 24+，零 Compose BOM 冲突）将正文解析为标准 AST，由 `AssistantMarkdown.kt` 将 AST 节点渲染为暖瓷风格 Compose 组件（`#` 标题、嵌套无序/有序列表、`>` 引用、围栏代码块、分割线、横向可滚圆角 GFM 表格卡片，以及单元格/段落内的 `**加粗**`、`*斜体*`、`~~删除线~~`、`` `行内代码` ``），流式阶段由标准 AST 容错未闭合片段。
   - **独立富卡片组件（`feature/assistant/AssistantRichCards.kt`）**：
     - `AssistantWeatherCard`：实时天气 + 预警红条 + 穿衣带伞建议 + 横向可滚未来 7 天逐日预报芯片（日期、假日/周末标、天气、温区、降水）。
     - `AssistantCommuteCard`：起终点抬头 + 驾车/地铁公交（线路与票价）/骑行对比行（缺起点时切换为紧凑「导航目的地卡」）+ 「一键导航」主按钮，直接复用 `MapNavigationHelper.openMapNavigation` 唤起 GCJ-02 原生地图选择器（高德/百度/腾讯，无原生兜底网页）。
   - **气泡排版与历史同步（`ApiModels.kt`, `AssistantScreen.kt`）**：补齐新 SSE 事件与 `AssistantMessageItem` 反序列化及历史回载 `steps`/`weather_card`/`commute_card` 映射；`AssistantChatCard` 将天气卡/导航对比卡固定渲染在核查胶囊后、Markdown 正文前（零流式跳动），取消流式结束后自动折回 3 行，并扩大核查胶囊触控热区（≥40dp）使其在历史线程同样可展开。

3. **预期行为与通过条件**
   - 问「后面几天有没有好天气出去」时，AI 弹出包含实时天气与未来 7 天逐日预报（含周末/假日标）的天气卡片，正文正确渲染加粗/列表，不再声称查不到未来几天预报。
   - 问「去福建师范大学仓山校区怎么走 / 导航去仓山校区」时，AI 弹出路线对比或目的地导航卡片，核查详情全中文无 `DRIVING/TRANSIT` 英文词，点击「一键导航」唤起本机地图选择器；即使模型输出 Markdown 表格也能以横向滚动表格卡片清晰排版。
   - 在有坐标场景换具体店名/菜系追问时，不再因丢弃 `keyword` 反复命中同一份缓存只返回相同 2 家店。
   - 退出重进历史对话，天气卡、导航对比卡与「已完成 N 项实时核查」展开明细完整还原，且老库历史线程反序列化零异常。
   - 5–8 人全公交或高德偶发超时场景下，Stage 1 在预算内完成并确定性降级直线估算，不拖垮 45s 方案生成上限。

4. **留待后续切片**
   - **切片 2（聚会更新语义 + 主机编辑与人数配置）**：AI 更新卡片默认智能合并（保护 H5 填表成员与团长 `我` 标）+ 可切换「覆盖原名单」开关、Layer 2 脱敏成员摘要、软目标 `expected_participants`（2–8 可配，含 SQLite `ALTER TABLE` + Room 迁移）、Tab 2 主机编辑聚会抽屉、3/8 进度条与顶栏「今天吃什么」截断修复。
   - **切片 3（H5 收银小票 + 可撕票根改版）**：`web/` 全状态热敏收银小票 + 虚线半圆可撕票根视觉与交互改造、`expected_participants` 展示联动、微信裸 IP 引导补齐与 `test_web_h5.py` 全量回归。

## 不动区与风险
- **不动区**：本片不修改数据库表结构（不改 `party_sessions`、不做 Room schema 升级）、不修改 `web/` H5 文件、不修改 `batch_add_participants` 与 `PartyScreen.kt` 聚会大厅 UI（全部留给切片 2/3）；保持 OpenAPI 28 paths / 31 ops 与版本 `2.3.0` 不变。
- **风险与防线**：
  - 和风 50,000 次/月硬熔断红线：`get_daily_7d` 走现有 2h `geohash5` 全局缓存 + 24h stale 兜底 + 共享 `qweather:weather` 熔断桶；低配额单测若因冷查多 1 次调用触熔断，须在单测明确断言实时天气仍可用、预报降级为空。
  - 高德 5,000 次/月与 ≤2 QPS 红线：`search_around` 仅在具名本地缓存未命中时走 `:kw=` 隔离查询；Stage 1 并发全程经 `AsyncTokenBucket(≤2.0 QPS)` 节流，严禁用 `wait_for(gather)` 丢弃已完成结果，也严禁给 `plan_transit` 套 `SingleFlight` 导致超时无法中止扣配额。
  - OpenAPI 零漂移门禁：`AiStreamEventType` 枚举顺序、`AssistantMessageItem` 可空性（OpenAPI 3.1 `anyOf`）与 `_REQUIRED_OBJECT_SCHEMAS` 必须三方同序对齐。

## 验证方式
1. **服务端全量单测 + 契约零漂移门禁**：
   - 命令：`server\.venv\Scripts\pytest.exe server\tests -v`
   - 行为级断言覆盖：
     - `test_openapi_contract.py`：全量通过（28 paths / 31 ops，新 SSE 事件类型与卡片/步骤 schema 纳入 `_REQUIRED_OBJECT_SCHEMAS` 校验）。
     - `test_travel_and_assistant.py`：验证 `get_weather` 返回 7 日预报与熔断降级、`compare_commute` 满起点与缺起点纯导航卡、核查摘要无英文枚举、SSE 帧序（`step_done -> weather_card/commute_card -> poi_cards -> text_delta -> done`）、多轮不重复发射卡片、`get_thread` 兼容旧 `metadata_json` 并还原 `weather_card`/`commute_card`/`steps`、`search_places` 具名关键词不污染无关键词缓存。
     - `test_planner_invariants.py` & `test_gateways_and_health.py`：验证 Stage 1 并发公交限流不破 2 QPS、单呼超时单项降级且不丢弃已完成 hub、`AmapGateway.close()` 回收 `_drainer` 无 pending task 告警。
2. **Android 单元测试 + Debug 构建**：
   - 命令：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest :app:assembleDebug --no-daemon`
   - 行为级断言覆盖（`AssistantFlowAndImageTest.kt`）：Markdown 块级/行内/表格/流式未闭合片段解析单测、`weather_card` & `commute_card` & `steps` SSE/历史 DTO 反序列化单测、导航卡调用 `buildNativeMapNavTargets` 坐标与 `dev=0` 校验。
3. **真实 API 体检**：
   - 命令：`server\.venv\Scripts\python.exe server\scripts\probe_apis.py`
4. **已知未测项（需真机/模拟器手动复核）**：
   - Android 真机上 Markdown 表格横向滑动手感、流式输出视觉无跳动、以及点击「一键导航」弹出系统地图选择器；另外线上阿里云服务是否已部署 `dd36b73` 需另行核对。

## 关键文件与接力
- **关键文件（后端组，互不重叠）**：
  - `server/app/schemas/travel_ai.py`
  - `server/app/agent/tools.py`
  - `server/app/agent/graph.py`
  - `server/app/gateways/amap.py`
  - `server/app/services/planner.py`
  - `docs/api-contract.yaml`
  - `server/tests/test_openapi_contract.py`、`server/tests/test_travel_and_assistant.py`、`server/tests/test_planner_invariants.py`、`server/tests/test_gateways_and_health.py`
- **关键文件（Android 组，互不重叠）**：
  - `android/app/build.gradle.kts`
  - `android/app/src/main/java/com/gatherpoint/mvp/core/network/ApiModels.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantMarkdown.kt`（新建）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantRichCards.kt`（新建）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantScreen.kt`
  - `android/app/src/test/java/com/gatherpoint/mvp/AssistantFlowAndImageTest.kt`
- **治理变更**：`docs/api-contract.yaml`（同步新增 SSE 卡片事件与历史消息可选字段）；`.trellis/spec/server-contracts.md`（若需补充 7 日预报/导航卡/隔离关键词缓存约定，待实现落地后按需同步）。
- **决策与理由**：
  - **切片顺序**：选「切片 1（AI 渲染/卡片/天气/导航/超时）→ 切片 2（聚会更新/主机编辑/人数）→ 切片 3（H5 小票票根）」，已由用户拍板，优先解决当前最高频的 AI 体验与导航卡片需求。
  - **导航能力承载方式**：选「扩展现有 `compare_commute` 支持两地对比与单目的地导航卡」，弃「新增第 5 个独立导航 tool」——依据是保持 `OPENAI_ASSISTANT_TOOLS` 4 工具精简与高路由命中率，且两地查路天然需要一键导航按钮；重评前提：若后续需要复杂多途经点或实时路况播报再拆分独立工具。
  - **Markdown 渲染方案**：选「引入 `org.commonmark`（`commonmark` + `commonmark-ext-gfm-tables` + `commonmark-ext-gfm-strikethrough`）做标准 AST 解析 + 暖瓷 Compose 节点渲染」，弃「手写正则自研解析器」与「`mikepenz:multiplatform-markdown-renderer-m3` 新版」——依据是：① 手写正则在表格嵌加粗、嵌套列表、转义符场景易碎，而 Android 依赖编译打进 APK 不存在 H5 那样的运行期外链风险；② 实测核查 `mikepenz` 0.42+ 要求升级 `compileSdk 37` 与更新的 Compose Multiplatform/BOM，会与当前 `compileSdk 35 + compose-bom:2025.05.01` 冲突；③ `commonmark-java` 为纯 JVM（Java 11+ / API 24+），与本项目 `Java 17 / minSdk 26 / compileSdk 35` 零冲突、无 Compose 传递依赖，且表格/代码块可 100% 定制为暖瓷卡片并做纯 JVM 单测。重评前提：若未来统一升级项目至最新 `compileSdk` 与 Compose BOM 且需要 LaTeX/图片内嵌渲染，再评估直接接入全套 UI 渲染库。
  - **卡片位置与折叠**：选「结构化卡置核查胶囊与正文之间 + 取消流式结束后自动折回 3 行」，弃「卡片置底 + 3 行折叠」——依据是匹配 `step_done → cards → text_delta` 帧序，杜绝流式推挤闪屏与表格被腰斩。
  - **有坐标搜店关键词修复**：选「泛类共享缓存 + 具名先本地匹配再 `:kw=` 隔离查询」，弃「全量无脑传 keywords 或纯本地 25 条过滤」——兼顾热门商圈具名召回准确度与高德 5,000 次/月配额红线。
- **下一步**：用户确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start ai-md-rich-cards-weather-nav` 进入 `building` 态，可按「后端组 + Android 组」并行编码（共享契约已在上述方案锁定），随后走 `tlx-verify` 独立只读验收。
