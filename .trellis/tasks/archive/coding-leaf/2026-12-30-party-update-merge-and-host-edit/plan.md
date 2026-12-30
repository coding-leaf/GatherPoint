# Plan: party-update-merge-and-host-edit

## 本片目标与改动（一个可独立验收的结果）
解决聚会更新与主机管理链路上的 4 个核心体验问题：① 修复 AI 聚会草案卡确认更新时无脑追加导致 3+4=7 人的问题（默认智能合并、保护 H5 已填表同伴与团长标记，并提供显式覆盖切换开关）；② 引入软目标「预计人数」（2–8 人可配、默认 4 人或选填，保留 8 人硬上限不变），打通服务端 SQLite 迁移与 Android Room 迁移；③ 为 Tab 2 主机补齐「编辑聚会」抽屉（标题/城市/时间/时段/模式/预计人数）；④ 修复 Tab 2 进度条 `3/3人` 却画成 `3/8` 以及长标题把顶栏「今天吃什么」挤扁成 `🎲 今` 的布局缺陷。

### 跨端数据与状态流
```text
1. 预计人数 (软目标 2..8, 8人硬上限不变)
   Android 发起/编辑聚会 ──▶ POST / PATCH /api/v1/sessions (expected_participants: 2..8 | null)
                         ──▶ SQLite party_sessions (幂等 ALTER TABLE 迁移, 改预计人数不递增 planning_version)
                         ──▶ SessionSummary / PublicSessionResponse 透传 (保持 max_participants=8 const 不破契约)
                         ──▶ Room LocalSessionEntity (v2 -> v3 MIGRATION_2_3) & Tab 2 进度条按预计人数绘制

2. AI 卡片更新聚会 (智能合并 vs 显式覆盖)
   Layer 2 read_session_readonly ──▶ 注入脱敏 member_briefs (仅昵称/来源短标/参与态/地标简称)
   Android SessionDraftConfirmCard (UPDATE_SESSION)
     ├─ 默认「智能合并」：拉最新成员 → 命中 WEB_FORM 保护不覆写 / 命中非填表成员 PATCH 更新 / 新增成员 batch 追加 (≤8)
     └─ 切换「覆盖原名单」：仍默认保护 WEB_FORM 填表行防 H5 幽灵态与 8/8 豁免击穿，清理旧手动/群聊成员后写入新名单，并保住团长 myNickname 绑定
```

### 具体改动清单
1. **服务端预计人数、SQLite 迁移与 AI Layer 2 成员摘要（`server/` + `docs/api-contract.yaml`）**
   - **数据库迁移（`server/app/db/database.py`）**：`party_sessions` 建表增加 `expected_participants INTEGER CHECK (expected_participants IS NULL OR (expected_participants >= 2 AND expected_participants <= 8))`；在 `init_db()` 中通过 `PRAGMA table_info(party_sessions)` 检测老库并幂等执行 `ALTER TABLE party_sessions ADD COLUMN expected_participants INTEGER`，兼容存量 `gatherpoint.db`。
   - **Schema & OpenAPI（`server/app/schemas/party.py`, `docs/api-contract.yaml`, `server/tests/test_openapi_contract.py`）**：
     - `CreateSessionRequest`、`UpdateSessionRequest`、`SessionSummary`、`PublicSessionResponse` 新增可选字段 `expected_participants: int | None = Field(default=None, ge=2, le=8)`（不加入 `required`，YAML 用 OpenAPI 3.1 `anyOf: [{type: integer, minimum: 2, maximum: 8}, {type: 'null'}]`）；
     - 保持 `PublicSessionResponse.max_participants: Literal[8] = 8` 与 `PublicParticipantSubmitResponse.max_participants: Literal[8] = 8`（`const: 8` + `_force_required`）零破坏，保持 OpenAPI 28 paths / 31 ops / v2.3.0 不变。
   - **路由读写（`server/app/routers/sessions.py`, `server/app/routers/public.py`）**：
     - `create_session` 写入 `expected_participants`；`update_session` 在 `COLLECTING`/`GENERATED` 态支持修改 `expected_participants`（含通过显式值更新，**不递增 `planning_version`**，允许调小至 `< 当前人数` 而不踢人或锁表）；`row_to_session_summary` 与 `get_public_session` 透传该字段。
   - **AI Layer 2 脱敏成员摘要（`server/app/agent/tools.py`, `server/app/agent/graph.py`）**：
     - `read_session_readonly` 增加轻量 `member_briefs`（最多 8 条：仅含清洗后昵称 ≤12 字、来源中文短标 `自助填表`/`手动`/`群聊`、参与态、地标简称，严禁含经纬度/`idempotency_key`/`participant_id`）。
     - `_build_layer2_system_block` 注入现有成员清单，更新 `STATIC_SYSTEM_PROMPT` 提示 AI 更新已关联聚会时核对已有成员，保护 `[自助填表]` 成员、避免把团长重复生成为新成员。

2. **Android Room v3 迁移、AI 草案合并引擎与 Tab 2 主机编辑/布局修复（`android/`）**
   - **DTO & Room 无损迁移（`ApiModels.kt`, `GatherPointDatabase.kt`）**：
     - `CreateSessionRequest` / `UpdateSessionRequest` / `SessionSummary` / `PublicSessionResponse` 新增 `expectedParticipants: Int? = null` (`@SerialName("expected_participants")`)；
     - `LocalSessionEntity` 增加 `expectedParticipants: Int? = null`，`GatherPointDatabase` 升至 `version = 3` 并新增 `MIGRATION_2_3`（`ALTER TABLE local_sessions ADD COLUMN expectedParticipants INTEGER`），同步更新 `syncLocalSessionFromSummary` 保留 `myNickname` 并落库 `expectedParticipants`。
   - **AI 草案更新智能合并引擎（新建 `feature/assistant/SessionDraftMerge.kt` + 接入 `AssistantScreen.kt`）**：
     - 纯 JVM 可测算法 `planDraftParticipantUpdate(...)`：按 `nickname.trim()` 忽略大小写匹配现有成员，且将草案中的 `"我"` 自动映射到团长本人（命中 `myNickname` 或 `"团长"`）；
     - **智能合并模式（默认）**：命中 `WEB_FORM` 保护不覆写并记入提示、命中非 `WEB_FORM` 走 `PATCH /participants/{id}` 局部更新、未命中新成员校验 `<= 8` 后走 `POST /participants/batch(replaceExisting = false)` 追加；
     - **覆盖原名单模式（用户主动切换）**：在确认卡片顶部提供清晰切换开关「智能合并（默认）| 覆盖原名单」；选覆盖时仍保护 `WEB_FORM` 填表行（附提示说明保留已自助填表同伴以防链接状态错乱），通过 `PATCH` 复用同名非填表行 + `DELETE` 移除不再名单内的旧手动/群聊成员 + `batch` 插入新成员，严禁调 `replaceExisting = true` 整表删空 `idempotency_key`；并保持团长 `myNickname` 绑定不丢失。
     - 同步修复关联聚会城市错位：`AssistantScreen.kt` 在已关联聚会时优先向聊天接口传递 `linkedSession.city`（防止改城后旧城残留）。
   - **Tab 2 主机编辑聚会抽屉与发起表单（新建 `feature/party/PartyEditSessionSheet.kt` + 接入 `PartyScreen.kt`）**：
     - 发起聚会表单增加「预计人数」胶囊行（`3人` / `4人` 默认 / `5人` / `6人` / `8人` / `不限`）；
     - `Stage1LobbyContent` 仅在 `COLLECTING`/`GENERATED` 态提供「编辑」入口，唤起 `PartyEditSessionSheet`（复用 `GpSheetHeader`、`GpSheetActionBar`、`GpInputField`、`GpChoiceChip`、`GpSegmentedSwitch`、`CityPickerSheet` 与既有日期时间选择器），支持修改标题、城市、日期时间、时段、模式、预计人数；改城市且已有成员时提示核对出发地；保存成功后同步 Room，若 `planning_version` 递增则失效旧 `plansBundle` 防误定案过期方案。
   - **Tab 2 进度条 & 顶栏截断修复（`PartyScreen.kt`）**：
     - 进度条取消写死 `8f` 分母：有 `expectedParticipants` 时展示 `参与名单（已入列 X / 预计 Y 人）` 且按 `(participants.size / expected.toFloat()).coerceIn(0f, 1f)` 绘制（5/4 满格且不报错）；无 `expectedParticipants` 时展示 `参与名单（$activeCount/${participants.size}人）` 且按 `activeCount / max(1, participants.size)` 绘制，彻底消除 `3/3人` 进度条却亮 `3/8` 的错位。
     - `PartyTopSwitcherBar` 外层 `Box` 与内层标题 `Text` **同时**加 `Modifier.weight(1f, fill = false)`，右侧「今天吃什么」`Text` 加 `softWrap = false`，顶栏热区提至 `>= 40.dp`；`Stage1LobbyContent` 城市+时间行加 `Modifier.weight(1f)` + `maxLines = 1, Ellipsis`。

3. **预期行为与通过条件**
   - 原局已有 `1`（填表）、`团长`（手动）、`2`（填表）共 3 人时，AI 给出包含 `我/朋友A/朋友B/朋友C` 的更新卡片：默认「智能合并」模式下，`我` 匹配更新到团长记录、`1`/`2`（填表）完整保留、`朋友A/B/C` 增量加入，不再凭空多出一个重复的自己；切换「覆盖原名单」时，可清掉旧手动/群聊成员而仍保护 `WEB_FORM` 填表同伴不丢 `idempotency_key`。
   - 团长新建聚会可设预计人数（默认 4 人，可在 2–8 或不限之间选），建局后在 `COLLECTING`/`GENERATED` 态可随时点「编辑」改标题、城市、时间、时段、模式、预计人数；`CONFIRMED`/`COMPLETED` 态隐藏编辑入口且服务端返 409。
   - 预计 4 人且已入列 3 人时，Tab 2 显示 `3 / 预计 4 人`、进度条亮 75%；临时来第 5 人时仍放行（至 8 人硬上限）且进度条满格 100%；未设预计人数且 3/3 有效参与时进度条满格 100%。
   - 聚会标题长如「周五小聚 · 闽北人家/江南小厨」时，360dp + `1.08f` 字号下左侧标题自动省略号截断，右侧「今天吃什么」完整显示不变成 `🎲 今`。
   - 老库 SQLite（无 `expected_participants` 列）与 Room v2 本地库升级启动零异常。

4. **留待后续切片**
   - **切片 3（H5 收银小票 + 可撕票根改版）**：`web/` 全状态热敏收银小票 + 虚线半圆可撕票根视觉与交互改造、H5 头部读取 `session.expected_participants` 展示预计人数（仍按 `max_participants=8` 满员拦截）、微信裸 IP 引导补齐与 `test_web_h5.py` 全量回归。

## 不动区与风险
- **不动区**：本片不修改 `web/` 下任何 HTML/CSS/JS 文件（留待切片 3 统一重构）；不修改 `participants.py` 8 人硬上限和 `public.py` 8/8 幂等自改放行语义；不改动 `planner.py` / `amap.py` / `qweather.py`。
- **风险与防线**：
  - **SQLite 老库启动崩溃风险**：必须编写专项单测构造不含 `expected_participants` 列的老 `party_sessions` 表，验证 `init_db()` 幂等 `ALTER TABLE` 迁移与后续读写正常。
  - **Room v2 -> v3 迁移崩溃风险**：必须写 `MIGRATION_2_3` 并在单测校验 SQL 与实体字段对齐，严禁开启 destructive migration。
  - **AI 更新并发竞态**：客户端执行合并前重新拉取最新 `getSessionDetail`，若期间有成员变动或超 8 人硬上限则友好提示不部分静默失败；且绝不调用 `replaceExisting = true` 破坏 H5 `idempotency_key`。
  - **OpenAPI 零漂移门禁**：`docs/api-contract.yaml` 同步补充 `expected_participants`（`anyOf` 3.1 nullable，非 required），保留 `max_participants` 的 `const: 8` 与 `_force_required`。

## 验证方式
1. **服务端全量单测 + 契约门禁**：
   - 命令：`server\.venv\Scripts\pytest.exe server\tests -v`
   - 行为级断言覆盖：
     - `test_db_and_quota.py`：构造无 `expected_participants` 列的老 `party_sessions` 表，实跑 `init_db()` 断言幂等迁移成功且支持 2..8 / `NULL` 读写与非法值约束。
     - `test_party_and_h5_api.py`：验证创建/更新 `expected_participants`（不递增 `planning_version`、可调小至 `< participant_count`、超过 8 报 422）、`GET /public/sessions/{code}` 透传 `expected_participants` 且 8/8 满员+幂等自改原样全绿。
     - `test_travel_and_assistant.py`：验证 `read_session_readonly` 与 Layer 2 注入脱敏 `member_briefs`（含来源中文标，不含经纬度/`idempotency_key`/`participant_id`）。
     - `test_openapi_contract.py`：全量零漂移通过（28 paths / 31 ops / v2.3.0）。
2. **Android 单元测试 + Debug 构建**：
   - 命令：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest :app:assembleDebug --no-daemon`
   - 行为级断言覆盖：
     - `AssistantFlowAndImageTest.kt`：纯 JVM 单测 `planDraftParticipantUpdate` 覆盖：① 智能合并保护 `WEB_FORM`、将 `"我"` 映射到团长、`PATCH` 更新同名手动成员、增量添加新成员、超 8 人拦截至清晰提示；② 覆盖模式清理旧手动/群聊成员同时保护 `WEB_FORM` 填表行与团长 `myNickname`。
     - `PartyTemplatesAndPolishTest.kt`（或 `EscortReminderBehaviorTest.kt`）：进度条比例计算单测（有 `expectedParticipants` / 超预计人数 5/4 / 无预计人数 3/3）、Room `MIGRATION_2_3` 语句与 `UpdateSessionRequest` 序列化单测。
3. **已知未测项（需真机/模拟器手动复核）**：
   - 360dp 窄屏 + 1.08x 字号下 Tab 2 顶栏长标题截断与「编辑聚会」抽屉在软键盘弹出时的安全区滚动；AI 确认卡切换合并/覆盖开关的真机完整联调。

## 关键文件与接力
- **关键文件（后端组，互不重叠）**：
  - `server/app/db/database.py`
  - `server/app/schemas/party.py`
  - `server/app/routers/sessions.py`
  - `server/app/routers/public.py`
  - `server/app/agent/tools.py`
  - `server/app/agent/graph.py`
  - `docs/api-contract.yaml`
  - `server/tests/test_db_and_quota.py`、`server/tests/test_party_and_h5_api.py`、`server/tests/test_travel_and_assistant.py`、`server/tests/test_openapi_contract.py`
- **关键文件（Android 组，互不重叠）**：
  - `android/app/src/main/java/com/gatherpoint/mvp/core/network/ApiModels.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/core/database/GatherPointDatabase.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/SessionDraftMerge.kt`（新建）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantScreen.kt`
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyEditSessionSheet.kt`（新建）
  - `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyScreen.kt`
  - `android/app/src/test/java/com/gatherpoint/mvp/AssistantFlowAndImageTest.kt`、`android/app/src/test/java/com/gatherpoint/mvp/PartyTemplatesAndPolishTest.kt`
- **治理变更**：`docs/api-contract.yaml`（新增可空 `expected_participants` 字段，保持 28 paths / 31 ops / `max_participants` `const: 8` 不变）。
- **决策与理由**：
  - **成员更新策略**：选「默认智能合并（同名更新、保护 H5 `WEB_FORM` 与团长 `我` 标）+ 卡片切换覆盖开关」，弃「直接设 `replaceExisting = true`」——已由用户拍板，且交叉审查证实整表删除会抹掉 H5 幂等键导致同伴陷入幽灵态与 8/8 自改豁免击穿；重评前提：若未来后端支持按 `participant_id` 原地事务 upsert 可再简化客户端多次 PATCH 为单次原子请求。
  - **人数配置语义**：选「软目标 `expected_participants`（2–8 可设、默认 4 人或选填）+ 保留 8 人硬上限」，弃「可调硬上限 `max_participants`」——已由用户拍板，避免临时多来朋友被 409 拦在门外、避免调小人数低于当前人数倒挂，且 0 破坏现有 8 人 OpenAPI 契约与测试；重评前提：若后续需要严格名额抢位（如限量包间）再引入硬名额锁。
  - **独立子模块拆分**：`AssistantScreen.kt` 与 `PartyScreen.kt` 均已超 2500 行，按规范将合并决策逻辑拆入 `SessionDraftMerge.kt`、将主机编辑抽屉拆入 `PartyEditSessionSheet.kt`，降低回归面并提升纯 JVM 可测性。
- **下一步**：用户确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start party-update-merge-and-host-edit` 进入 `building` 态，继续以 **Gemini Helium (High)** 并行编码 Swarm（后端组 + Android 组）+ 独立只读 `verifier` 完成切片 2 验收。
