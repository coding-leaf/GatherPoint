# 聚点｜服务端无破坏去定量选案换芯（Slice 2）

## 本片目标与改动（一个可独立验收的结果）
- **彻底拔除服务端跨量纲定量打分与暗箱 `rank_key`**（保留第 16 页同量纲分钟 `fairness_cost` 锁定 Top 3 公平商圈安全域）：
  - `server/app/services/fairness.py`：
    - 移除 `35 / 25 / 20 / 15 / 5` 五维打分及 `-15` 扣分逻辑；`compute_score_breakdown_and_reasons` 改为事实理由与价格完整性构造器（内部委托给纯事实构建逻辑），兼容占位字段 `match_score` 统一返回 `0`、`score_breakdown` 五项统一返回 `0`（标注兼容废弃，严禁后台继续暗算旧总分）。
    - 替换 `filter_and_score_dining_pois` 中的线性 `rank_key`（`rating*5 + wl*10 + pref*6 + indoor*4 - 15`）为**零权重严格全序元组**：`Tier 0` 有明确人均价恒先于 `Tier 1` 缺价 → 红榜命中 → 偏好命中数（未忽略软偏好时）→ 雨天同商场/室内优先 → 商家原始星级降序 → 人均升序 → `poi_id` 升序兜底。
    - 替换 `filter_and_score_after_pois` 中的线性 `rank_key`（`rating*4 + wl*10 + mall*12 + pref*6 - walk/120 - 15`）为**零权重严格全序元组**：同栋商场优先 → `Tier 0` 有价优先 → 红榜命中 → 偏好命中数 → 步行耗时升序 → 原始星级降序 → 人均升序 → `poi_id` 升序兜底。
    - `score_and_rank_candidates` 不再按 `match_score` 排序，改按事实全序排序，并新增纯函数 `select_diverse_top_plans`：在已锁定的 Top 3 公平商圈安全域内，按**最均衡（最优公平商圈首位） / 预算最稳妥（安全域有价最低人均） / 偏好与口碑精选（安全域红榜+偏好+高星级）**三个互补视角去重选出至多 3 套不重复正餐方案（不足 3 套时按主字典序依次补齐，优先覆盖不同商圈）。
  - `server/app/services/planner.py`：
    - Stage 4 选案（`1075-1135`）接入 `select_diverse_top_plans`，替代原 `match_score` 截断。
    - `swap_plan_poi`（`547-624`）自动沿用无权重全序换店与零分兼容占位、生成最新事实理由。
- **单测与活文档同步**：
  - 更新 `server/tests/test_planner_invariants.py`：将原 `score_ok - score_unk >= 15` 迁移为等价且更强的定性不变量断言——① 有价 `Tier 0` 恒先于缺价 `Tier 1` 且缺价诚实标 `人均待定` + `COST_UNKNOWN_INCLUDED`；② `match_score == 0` 且 `score_breakdown` 五项全 `0`（防后台暗算旧分）；③ 乱序输入 100% 确定无抖动；④ 跨 3 个公平商圈能选出真实最低价与最高口碑代表，不会因旧总分被淘汰。
  - 同步更新 `docs/prd.md` 与 `docs/architecture.md` 中对第 17 页五维加权评分与前端堆叠条的过时描述，与终版实现对齐。
- **留待后续切片**：无（Slice 1 + Slice 2 共同完成第 17 页端到端去定量化闭环）。

## 不动区与风险
- **契约与表结构严格冻结**：不改动 `server/app/db/database.py`、`server/app/schemas/party.py`、`docs/api-contract.yaml`、Android `ApiModels.kt`、`GatherPointDatabase.kt` 与 H5（`web/`），确保 OpenAPI `28 paths / 31 ops` Gate 1 零漂移、老定案快照反序列化零 500、Room 零迁移。
- **风险**：历史数据库里已存在的旧定案记录仍带历史 `match_score` 数值，因 Slice 1 前端与 H5 均已零消费该字段，不影响展示。

## 验证方式
- 运行 `server\.venv\Scripts\pytest.exe server\tests -v`（全量 53+ 项通过，含 OpenAPI Gate 1 零漂移与新定性不变量测试）。
- 运行 `server\.venv\Scripts\python.exe server\scripts\probe_apis.py`、`node .trellis/bin/cli.js diff-tests`、`node .trellis/bin/cli.js spec check`。
- 运行 Android 构建与单测 `& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest :app:assembleDebug --no-daemon`，确认两端联动零回归。

## 关键文件与接力
- **关键文件**：`server/app/services/fairness.py`、`server/app/services/planner.py`、`server/tests/test_planner_invariants.py`、`docs/prd.md`、`docs/architecture.md`。
- **治理变更**：无（`server-contracts.md` 中仅说明 `score_breakdown.bonus_score` 上限 5，本片兼容返回 `0` 满足 `0..5`，不触发 Spec 失效；如归档后需补充定性排序说明再经用户确认走 `tlx-distill`）。
- **决策与理由**：
  - 保留旧分数字段统一填 `0` 而非删列/破契约，兼顾零迁移稳定性与彻底拔除后台暗算；
  - 在 Top 3 公平商圈安全域内做三视角去重选案，既保证客户端「最公平 / 最省钱 / 高口碑」拿得到真正省钱和高口碑的好店，又防止为了省 2 元把全员拉到远郊商圈。
- **下一步**：当前处于 `planning` 态，待用户审阅确认本方案后，执行 `node .trellis/bin/cli.js task start backend-qualitative-ranking` 进入编码实现。
