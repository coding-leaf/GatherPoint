# Plan: Slice 1B — 聚会核心、公平选圈算法与免投票两态 H5 接口（server-party-and-public-h5-api）

## 本片目标与改动（仅 1 个可独立验证的最小闭环）

- **本片唯一闭环**：在 Slice 1A 底座上完整落地 Tab 2「聚点」与免投票两态 H5 的全部 **17 个操作 / 15 条路径模板**（`Sessions` ×4、`Participants` ×5、`PublicH5` ×3、`Planning` ×5），严格对齐 OpenAPI 3.1.0 契约、公平选圈不变量、零外呼「换一家」与临时续摊、H5 `Idempotency-Key` 满 8 人自改护栏、12 小时服务端读时懒结束（`CONFIRMED -> COMPLETED`）与 H5 态 2 只读回顾，并通过独立只读 `tlx-verify`。
- **拟触达核心文件（10 个，测试文件单独豁免）**：
  1. `server/app/schemas/party.py`（严格对齐 OpenAPI 3.1.0 契约的全部聚会/成员/两态 H5/规划 Pydantic v2 枚举与模型；零 `nullable:`；无任何投票字段）
  2. `server/app/services/__init__.py`
  3. `server/app/services/lifecycle.py`（10 位 Base32 `share_code`、32B `organizer_token` + SHA-256 常量时间校验、团长鉴权依赖、**读时 12h 懒切 `CONFIRMED -> COMPLETED`**、群聊文本解析 + 规则降级、顺路搭子计算、`PublicConfirmedPlan` 脱敏组装）
  4. `server/app/services/fairness.py`（确定性公平选圈引擎：硬忌口 100% 否决、黑名单 100% 剔除、雨雪天剔除 `OUTDOOR` 与收紧步行、`avg_cost=null` 降权 `-15` 且 `cost_complete_flag=false`、木桶最大耗时 + `TAXI` 计价估算、双非空 `indoor_cpid` 相等才判 `same_mall_complex=true`、5 维得分拆解、冲突检测与最多 3 个一键松绑建议、LLM 缺失时确定性规则打标兜底）
  5. `server/app/services/planner.py`（异步 Job 编排：`request_fingerprint` 防连点、`asyncio.Semaphore(2)`、`45s` 硬超时、阶段进度推进、高德 POI 召回+30 天 AI 语义打标缓存、`RULE_FALLBACK` 强制 `ai_expires_at=NULL`、候选池落库、**0 外呼「换一家」`swap_plan_poi`** 与 **0 搜索配额 `get_after_party_suggestions`**）
  6. `server/app/routers/__init__.py`
  7. `server/app/routers/sessions.py`（`POST /api/v1/sessions`、`GET/PATCH /api/v1/sessions/{session_id}`、`POST /api/v1/sessions/{session_id}/confirm`）
  8. `server/app/routers/participants.py`（`POST /participants`、`POST /participants/batch`、`PATCH/DELETE /participants/{participant_id}`、`POST /parse-chat`）
  9. `server/app/routers/public.py`（免投票两态 H5：`GET /public/sessions/{share_code}` 含 12h 懒结束与 `COMPLETED` 只读回顾、`POST /public/.../participants` 与 `PUT /public/.../checkin` 均保留 `Idempotency-Key` 且先查同键再验 `<8`、`COMPLETED` 调 `/checkin` 返 `409`；**无 `/votes`**）
  10. `server/app/routers/planning.py` & `server/app/main.py`（`POST /generate`、`GET /jobs/{job_id}`、`GET /plans`、`POST /plans/{plan_id}/swap`、`POST /after-party` + 主入口挂载 4 个路由）
- **配套单测（豁免计数）**：`server/tests/test_planner_invariants.py`、`server/tests/test_party_and_h5_api.py`。
- **留待后续切片**：
  - Slice 1C（`server-travel-and-ai-assistant`）：Tab 1 出行 3 端点 + Tab 3 AI 对话 SSE/线程/拍菜单/群聊截图 5 操作 + 纯内存阅后即焚中间件 + 全量 24 路径 / 27 操作 OpenAPI 3.1.0 零漂移总门禁（顺带清理 Slice 1A 2 个小 Nit）；
  - Slice 2A（`web-two-state-h5`）：零构建两态 H5；
  - Slice 2B+（`android-*` & `deploy-2c2g`）：Android 4 Tab 与 2C2G 部署。

---

## 共享接口冻结契约（Swarm 三位作者严格同频）

1. **`server/app/schemas/party.py`**：导出全部精确对齐 `docs/api-contract.yaml` 的枚举与模型：`SessionMode`, `TimeSlot`, `SessionStatus`, `TravelMode` (`[TRANSIT, TAXI, DRIVING, WALKING]`), `ParticipantSource` (`[MANUAL, CHAT_AI, CHAT_IMAGE_AI, WEB_FORM]`), `CategoryGroup`, `IndoorFlag`, `TagSource`, `JobStatus`, `JobStage`, `SwapTarget`, `CheckinStatus`, `CarpoolHintType`, `HardAvoidTag`, `DietaryCompatTag`, `PreferCategory`, `VibeTag`, `RelaxationActionType`, `WeatherSnapshot`, `PoiDetail`, `PublicPoiCard`, `MemberCommute`, `PublicMemberCommute`, `HubCandidateSummary`, `ScoreBreakdown`, `CarpoolHint`, `CheckinItem`, `RecommendationPlan`（**无投票字段**）, `PublicConfirmedPlan`, `CreateSessionRequest`, `SessionSummary`, `CreateSessionResponse`, `ParticipantItem`, `SessionDetailResponse`, `UpdateSessionRequest`, `ParticipantUpsertRequest`, `ParticipantPatchRequest`, `ParticipantMutationResponse`, `BatchParticipantsRequest`, `BatchParticipantsResponse`, `ParticipantDeleteResponse`, `ParseChatRequest`, `ParticipantDraft`, `ParseChatResponse`, `PublicSessionResponse`（**无 `voting_plans`，含 `has_draft_plans`**）, `CheckinUpsertRequest`, `CheckinBoardResponse`, `AfterPartyRequest`, `AfterPartyCandidate`, `AfterPartyResponse`, `PublicParticipantSubmitRequest`, `PublicParticipantSubmitResponse`, `RelaxationPatch`, `RelaxationOption`, `ConflictPayload`, `GeneratePlansRequest`, `GenerationJobBrief`, `PlansResultBundle`, `GenerationJobResponse`, `SwapPlanRequest`, `SwapPlanResponse`, `ConfirmPlanRequest`, `ConfirmPlanResponse`。
2. **`server/app/services/lifecycle.py`**：导出 `generate_share_code()`, `generate_organizer_token()`, `hash_token()`, `require_organizer_session(request, session_id)`, `get_public_session_or_raise(db, share_code)`, `maybe_lazy_complete_session(db, session_row, now=None)`, `load_session_summary(db, session_row)`, `load_participants(db, session_id)`, `load_checkins(db, session_id)`, `build_public_confirmed_plan(...)`, `compute_carpool_hints(...)`, `parse_wechat_text(deepseek_gateway, city, raw_text)`。
3. **`server/app/services/fairness.py` & `server/app/services/planner.py`**：导出 `PlanningService(settings, db, amap, qweather, deepseek)`（挂于 `app.state.planning_service`），提供 `start_generation_job(session_row, req)`, `get_job_response(session_row, job_id)`, `get_session_plans_bundle(session_row)`, `swap_plan_poi(session_row, plan_id, req)`, `get_after_party_suggestions(session_row, req)`，并导出纯函数 `rule_tag_poi(...)`, `score_and_rank_candidates(...)`, `build_conflict_relaxations(...)` 供确定性单测直接验证。
4. **Swarm 并行分工（全氦模型 `gemini-helium-high`，零重叠）**：
   - `schemas-lifecycle-author`：`server/app/schemas/party.py`、`server/app/services/__init__.py`、`server/app/services/lifecycle.py`
   - `planner-engine-author`：`server/app/services/fairness.py`、`server/app/services/planner.py`、`server/tests/test_planner_invariants.py`
   - `party-routers-author`：`server/app/routers/__init__.py`、`server/app/routers/{sessions,participants,public,planning}.py`、`server/app/main.py`、`server/tests/test_party_and_h5_api.py`
   - `verifier-1b`（只读 `tlx-verify`）：实跑全套 `pytest`、OpenAPI 3.1.0 19 端点逐项比对、全部不变量与 Clean-Slate 验收。

---

## 不动区与风险

- **不动区**：`docs/prd.md`、`docs/architecture.md`、`docs/api-contract.yaml`、`AGENTS.md`、`server/app/config.py`、`server/app/db/*`、`server/app/gateways/*`、`server/app/schemas/foundation.py`、`server/scripts/probe_apis.py`、`.local-secrets/`。
- **风险与缓解**：异步 Job 在 `TestClient` / `pytest` 生命周期中须确保后台 `asyncio.Task` 全部可等待或在 `lifespan` 关闭时优雅取消，避免 SQLite 连接已关闭后的悬空写操作。

---

## 验证方式

1. 全量服务端单测：`server\.venv\Scripts\pytest.exe server\tests -v`（覆盖 Slice 1A 16 测 + Slice 1B 全部不变量与 17 接口端到端测试）。
2. OpenAPI 3.1.0 子集契约零漂移检查：Python 脚本校验已实现的 17 路径 / 19 操作（Slice 1A ×2 + Slice 1B ×17）与 `docs/api-contract.yaml` 零漂移、零 `nullable:`、零 `/votes`。
3. 独立只读 `tlx-verify` + `node .trellis/bin/cli.js spec check` + `node .trellis/bin/cli.js diff-tests`。

---

## 关键文件与接力

- **关键文件**：`server/app/schemas/party.py`、`server/app/services/lifecycle.py`、`server/app/services/fairness.py`、`server/app/services/planner.py`、`server/app/routers/sessions.py`、`server/app/routers/participants.py`、`server/app/routers/public.py`、`server/app/routers/planning.py`、`server/app/main.py`
- **决策与理由**：复用 Slice 1A 数据库连接与网关不改底表，把聚会核心与两态 H5 17 个操作做成一个高内聚可证伪闭环，严格验证全部算法/隐私/懒结束/幂等不变量后再进入 Slice 1C。
- **下一步**：启动 `task start server-party-and-public-h5-api`，拉起 3 个氦模型作者并行编码，验收提交归档后推进 Slice 1C。
