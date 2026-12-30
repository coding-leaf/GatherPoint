# 聚点｜去定量化方案排序与事实推荐对比（Slice 1：Android 客户端）

## 本片目标与改动（一个可独立验收的结果）
- **零权重纯事实字典序重排**：Android 沿用「最公平 / 最省钱 / 高口碑」三入口（默认最公平），对当前筛选后的候选方案本地重排，同步更新列表顺序、推荐理由与群对比文案，不发额外请求。废除原草案的 `5:1:1` 加权名次，改用纯字典序（尾部以 `planId` 兜底保证确定性）：
  - **最公平**：有效通勤优先 → `fairnessCost`（同量纲分钟代价）升序 → 最远成员耗时升序 → 价格完整优先 → `planId` 升序。
  - **最省钱**：价格完整（`costCompleteFlag && totalCostEstimate != null`）优先（缺价显式后置）→ 合计人均升序 → `fairnessCost` 升序 → `planId` 升序。
  - **高口碑**：正餐原始星级有效优先 → 原始星级降序 → `fairnessCost` 升序 → `planId` 升序。
- **彻底清除前端 4 处分数曝光与五维堆叠图**：
  - 方案卡片（`PartyMapAndPlanSheet.kt`）：移除 `${plan.matchScore}分` 胶囊，仅展示客观事实胶囊（最远耗时、实价或人均待定、同栋不用淋雨、原始星级）与 1 句跟随当前排序入口的动态事实理由（不写死静态槽位头衔，避免筛选或换店后标签与事实冲突）。
  - 方案详情（`PartyMapAndPlanSheet.kt`）：移除 `WeightedScoreStackedBar` 卡片，改为**「条件核对清单」**（列出全员最远/平均耗时、预算达标或待核实、同栋/步行衔接、忌口/室内与原始星级等事实依据）；保留纯事实的 `CommuteFairnessChart`（全员真实分钟图）。
  - 群对比分享文案（`PartyMapAndPlanSheet.kt`）：移除 `（XX分）`，仅输出商圈、费用（或待定）、最远耗时、同栋/星级等客观事实。
  - 定案页与离线快照（`PartyEscortAndPoster.kt`）：移除 `${it}分方案` 胶囊，在线/离线均只展示客观事实，不依赖临时排序模式。
- **筛选与选中态联动**：筛选、换店后即时重排；显式选中的方案按 `planId` 保持，若被筛除则回退首项；定案按当前所点 `planId` 执行。缺数据直标“待确认”，无有效比较项时不宣称最优。
- **留待后续切片（Slice 2：`backend-qualitative-ranking`）**：冻结数据库与 OpenAPI 契约的前提下，无破坏替换服务端 `fairness.py` / `planner.py` 选案内核（拔除 `35/25/20/15/5` 与线性 `rank_key`，改为安全域内三视角词典序去重选案与换店继承，旧 `match_score`/`score_breakdown` 兼容字段统一置 `0` 标 `@deprecated`，重写 `test_planner_invariants.py` 并同步 `docs/prd.md`、`docs/architecture.md`）。已结束的 4.0 汇报与离线原型保留历史版本。

## 不动区与风险
- 不动服务端代码、SQLite/Room Schema、OpenAPI 契约与 H5；保留 `ApiModels.kt` 与 `GatherPointDatabase.kt` 中的旧分数字段仅用于反序列化与老快照兼容，严禁 UI/排序/文案读取或据此编造理由。
- `DecisionCharts.kt` 中的 `WeightedScoreStackedBar` 仅撤除业务页面调用（或同步核对单测），不误删 `CommuteFairnessChart` 及其他图表。
- **已知阶段性限制**：在 Slice 2 落地前，客户端仅能在服务端已返回的至多 3 套方案内重排，无法找回服务端旧初筛已淘汰的门店；该限制将在 Slice 2 彻底收口。

## 验证方式
- **自动化验证**：运行 `server\.venv\Scripts\pytest.exe server\tests -v`、`server\.venv\Scripts\python.exe server\scripts\probe_apis.py`、Android Debug 构建（`:app:assembleDebug --no-daemon`）以及 `:app:testDebugUnitTest`。
- **行为级单测**：新增 `PlanRecommendationTest.kt`，覆盖三种纯字典序重排、并列确定性、缺价/缺星级后置、空集与单方案边界、筛选与换店后重排、动态理由与群对比文案零分数露出；同步核对 `DecisionChartsAndRecapTest.kt`、`PartyFilterAndTimeBehaviorTest.kt`、`StaggeredDepartureAndWidgetTest.kt`。
- **已知未自动测项（手工/真机复查）**：用同一组 3 套候选连续切换 3 次排序入口，核对列表、详情条件核对清单、复制文案、地图选中项与最终定案（含离线快照）均不露分且无额外网络请求。

## 关键文件与接力
- **关键文件**（以 `android/app/src/main/java/com/gatherpoint/mvp/` 为根）：
  - 新增独立纯逻辑子模块 `feature/party/PlanRecommendation.kt`（承载三视角纯字典序排序、动态事实理由、条件核对清单数据与无分数群对比文案构建）。
  - 修改 `feature/party/PartyMapAndPlanSheet.kt`、`feature/party/PartyEscortAndPoster.kt`；核对 `core/ui/DecisionCharts.kt` 调用关系并保留 `CommuteFairnessChart`。
  - 测试：`android/app/src/test/java/com/gatherpoint/mvp/PlanRecommendationTest.kt`（新增），核对 `DecisionChartsAndRecapTest.kt`。
- **治理变更**：无。
- **决策与理由**：
  - 废除 `5:1:1` 名次加权改纯字典序，彻底消除无实验依据的人工权重；采用动态事实理由而非写死静态槽位头衔，规避去重撞车与换店后标签穿帮。
  - 冻结契约与表结构先交付客户端 Slice 1，再由独立 Slice 2 无破坏替换服务端选案内核，兼顾 4 人联调稳定性与端到端彻底去定量化。
  - **待确认默认假设**：(1) 第 16 页保留同量纲 `fairnessCost`（分钟代价）供「最公平」排序使用，仅彻底去定量化第 17 页跨量纲选店；(2) 按 Slice 1（客户端）→ Slice 2（服务端）两片依次推进与独立验收。
- **下一步**：当前处于 `planning` 态，待用户确认本方案及上述 2 项默认假设后，执行 `node .trellis/bin/cli.js task start recommendation-reasons` 进入编码。
