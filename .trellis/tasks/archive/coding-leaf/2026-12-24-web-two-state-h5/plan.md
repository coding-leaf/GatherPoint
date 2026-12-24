# Plan: Slice 2A — 同伴免装两态 H5 与服务端挂载（web-two-state-h5）

## 本片目标与改动（仅 1 个可独立验证的最小闭环）

- **本片唯一闭环**：严格对齐 `.stitch/DESIGN.md`（Warm Hearth Token）与 `docs/ui-spec.md` §4，零构建实现同伴免装「免投票两态 H5」（`web/` 5 个静态文件），并在 `server/app/main.py` 以 `include_in_schema=False` 挂载 `/s/{share_code}` 与 `/static/`（保持 OpenAPI 3.1.0 24 路径 / 27 操作零漂移），实现端到端联调与全人话零黑话验收。
- **拟触达核心文件（6 个，测试文件单独豁免）**：
  1. `web/index.html`（移动端 `360×800` 基准语义骨架，内置微信 `MicroMessenger` 暖琥珀引导条占位与双态根容器，严禁调试栏、严禁 `vote.js`）
  2. `web/styles.css`（100% 同步 Warm Hearth Design Tokens：`#F6F4EF`/`#FFFFFF`/`#EFECE6`/`#C2410C`/`#FFF1E8`/`#1C1917`/`#57534E`/`#6B6560`/`#E8F5EE`/`#146C4B`/`#FEF3C7`/`#92400E`/`#FEE2E2`/`#B91C1C`，去框分层暖影、`tabular-nums`、`≥12px` 字阶、`≥48px` 触控热区、`prefers-reduced-motion`）
  3. `web/js/api.js`（真实 REST 封装：拉取公开会话、点击式地标点搜、带 `localStorage` 持久化幂等键的期望提交与 4 态签到、微信 UA 识别与一键复制链接）
  4. `web/js/form.js`（态 1 `COLLECTING`/`GENERATED`：昵称、6 热门地铁站快选芯片 + 锁城点击搜索〔严禁打字实时联想、不取实时 GPS〕、3 选 1 出行 `地铁公交 | 打车 | 自驾`、4 档预算胶囊、6 项硬忌口、Top 6 可展开品类、吸底 `48px` 提交；提交后立即切至「已提交给团长」确认卡与 `修改刚才的填写` 入口）
  5. `web/js/result.js`（态 2 `CONFIRMED`/`COMPLETED`：双店精简卡含缺图暖色矢量占位与 `人均待定`/`营业时间建议致电确认` 诚实兜底、高亮本人路程与顺路搭子、`48px` `一键高德导航`；`CONFIRMED` 显示单行 4 态轻签到与 40 字桌号输入框；**`COMPLETED` 显示只读回顾徽章、保留商家地址与导航并隐藏签到与报桌号输入**；404/410 过期友好空态）
  6. `server/app/main.py`（挂载 `/static` → `web/` 与 `GET /s/{share_code}` → `web/index.html`，均 `include_in_schema=False` 不影响 OpenAPI 24/27 门禁）
- **配套测试（豁免计数）**：`server/tests/test_web_h5.py`（验证页面/静态资源 200、`vote.js` 404、全人话零工程黑话、零投票残留、零打字联想事件、OpenAPI 24/27 零漂移）。
- **留待后续切片**：
  - Slice 2B（`android-foundation`）：Android Gradle 工程底座（`AGP 8.12.2` + `build-tools 35.0.0`、`abiFilters` 禁 `x86_64`、`MapsInitializer` 隐私前置、手动 `AppContainer` + `activeSessionId`、Warm Hearth `Theme.kt`、Room 6 表 + Retrofit/OkHttp）；
  - Slice 2C（`android-tabs-core`）：Android 4 Tab 完整原生交互页面 + `:app:assembleDebug` 真机包构建；
  - Slice 3（`deploy-2c2g`）：2C2G Nginx（`client_body_buffer_size 5m` + `proxy_buffering off` + IP SSL）与 `systemd` 部署模板。

---

## 共享接口冻结契约（Swarm 两位作者严格同频）

1. **`web/index.html` DOM 挂载契约**：`#wechat-banner`（含 `#btn-copy-link`）、`#app-root`（由 `js/app` 路由或 `js/result.js` 入口按 `status` 分发至 `window.GPForm.render(...)` / `window.GPResult.render(...)`）、`#toast`；脚本加载顺序严格为 `/static/js/api.js` → `/static/js/form.js` → `/static/js/result.js`（共 3 个脚本，零 `vote.js`）。
2. **`window.GPApi` 导出契约（`web/js/api.js`）**：`getShareCodeFromPath()`, `isWeChatBrowser()`, `copyText(text)`, `getOrCreateClientKey(shareCode)`, `fetchPublicSession(shareCode)`, `searchLandmarks(shareCode, city, keyword)`, `submitParticipant(shareCode, payload)`, `upsertCheckin(shareCode, payload)`；`GET /api/v1/public/sessions/{share_code}` 返回精确字段对齐 `PublicSessionResponse`（`session_id`, `share_code`, `title`, `city`, `target_time`, `time_slot`, `mode`, `status`, `has_draft_plans`, `participant_count`, `max_participants`, `quick_landmarks`, `confirmed_plan`, `checkins`）。
3. **Swarm 并行分工（全氦模型 `gemini-helium-high`，零重叠）**：
   - `h5-ui-author`：`web/index.html`、`web/styles.css`、`web/js/api.js`、`web/js/form.js`、`web/js/result.js`
   - `h5-mount-test-author`：`server/app/main.py`、`server/tests/test_web_h5.py`
   - `verifier-2a`（只读 `tlx-verify`）：实跑全量 `pytest`、扫描 `web/` 零黑话与零投票残留、核验 OpenAPI 24/27 零漂移与两态状态渲染逻辑。

---

## 不动区与风险

- **不动区**：`.stitch/DESIGN.md`、`docs/*`、`AGENTS.md`、`server/app/{config,db,gateways,schemas,services,agent}/*`、`server/app/routers/*`、`.local-secrets/`。
- **风险与缓解**：绝不在 `web/` 中硬编码任何 `amap_web_key`；不向 H5 页面文本泄露 `GCJ-02`/`Idempotency-Key`/`Room`/`LangGraph`/`Canvas` 等内部术语；地标输入严格绑定点击「搜索」或回车提交，严禁 `input` 事件实时打高德接口。

---

## 验证方式

1. `server\.venv\Scripts\pytest.exe server\tests -v`（全量通过：既有 37 测 + `test_web_h5.py`）。
2. `node .trellis/bin/cli.js spec check` + `node .trellis/bin/cli.js diff-tests` + 独立只读 `tlx-verify`（含 HTML/CSS/JS 视觉 Token 与零黑话、零 `vote.js` 核查）。

---

## 关键文件与接力

- **关键文件**：`web/index.html`、`web/styles.css`、`web/js/api.js`、`web/js/form.js`、`web/js/result.js`、`server/app/main.py`
- **决策与理由**：零构建原生 HTML/CSS/JS 与 FastAPI 同源挂载，零额外前端工具链成本且完美契合 2C2G 单机部署。
- **下一步**：启动 `task start web-two-state-h5`，并行构建并验收归档，随后推进 Android 客户端切片。
