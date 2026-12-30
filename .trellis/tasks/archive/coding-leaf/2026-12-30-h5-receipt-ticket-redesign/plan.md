# Plan: h5-receipt-ticket-redesign

## 本片目标与改动（一个可独立验收的结果）
将 H5 免装填表与定案页（`web/`）整体重构为「Warm Hearth 热敏收银小票 + 虚线半圆可撕票根」视觉与交互体系（100% 纯 CSS 零外链依赖，适配 360px 窄屏触控），同步联动切片 2 的软目标 `expected_participants` 消除 H5 强制显示“/ 8 人”的困惑，并按 `AGENTS.md` 补齐微信裸 IP 的“系统相机扫码 / 复制链接至系统浏览器打开”引导文案。

### 页面状态与小票票根结构映射
```text
1. 态 1A（填表预点单小票 · 单层连续纸面，防 360px 双层挤压）
   ┌─ 锯齿顶边 ──────────────────────────────────────────┐
   │ 聚点 · GATHERPOINT            NO. <share_code>      │
   │ 聚会标题 / 城市·时间·模式 / 动态人数徽章+进度条      │
   ├─ - - - - - 01 你的昵称 ~ 06 想吃品类 (虚线分节) - - ─┤
   └─ 锯齿底边 (吸底提交栏预留 108px+safe-area 不遮锯齿) ──┘

2. 态 1B（提交成功回执 + 可撕票根）
   ┌─ 锯齿顶边 ── 上联：局情抬头 + 「已收单」倾斜印章 ────┐
   │ 等宽对齐 6 行个人填写小票明细 (昵称/出发地/方式/预算…) │
   ◑- - - - - - - - - - ✂ 票根撕裂线 - - - - - - - - - -◐
   │ 下联票根：留存提示 + 纯CSS装饰条形码 + 单号          │
   │          [修改刚才的填写]  [刷新看看是否已定案]      │
   └─ 锯齿底边 ──────────────────────────────────────────┘

3. 态 2A / 态 2B（已定案 / 已结束凭证 + 签到副联票根）
   ┌─ 锯齿顶边 ── 上联主凭证 + 「已定案 / 已结束」印章 ───┐
   │ 天气/预算明细 · 第一站正餐 · 第二站续摊 · 通勤明细表 │
   │ 顺路拼车提示 · 本场聚会合照九宫格（保持早于 isCompleted）│
   ◑- - - - - - - - - - ✂ 到达签到联 - - - - - - - - - -◐
   │ 下联副联：4态互动签到+40字桌号 (已结束转只读记录)    │
   │          + 纯CSS装饰条形码纪念票根                   │
   └─ 锯齿底边 ──────────────────────────────────────────┘

4. 异常 / 过期 / 满员态：统一作废/打烊小票 + 印章 + 重载按钮
```

### 具体改动清单
1. **入口与微信引导补齐（`web/index.html`）**
   - 保留 `/static/styles.css`、`/static/js/api.js`、`/static/js/form.js`、`/static/js/result.js` 引用与 `#wechat-banner` / `#app-root` / `#toast` 骨架结构；
   - 按 `AGENTS.md` 硬规则将 `#wechat-banner` 引导文案补齐为明确引导“系统相机扫码或复制链接至系统浏览器打开”（保持零技术黑话）；
   - 将初始骨架屏微调为小票轮廓占位，加载过渡更自然。
2. **纯 CSS 热敏小票 + 虚线半圆可撕票根样式系统（`web/styles.css`）**
   - **100% 零外链依赖**：新增 `--font-mono` 系统等宽字体栈用于单号、时间、预算、通勤分钟数与小票明细行，正文保留 `--font-sans`；严格保留 Warm Hearth 5 大核心色值（`#F6F4EF`、`#FFFFFF`、`#C2410C`、`#FEF3C7`、`#92400E`）、`tabular-nums`、`prefers-reduced-motion` 与 `48px` 最小触控高度，并顺手修复旧 `styles.css` 未定义的 `--border-subtle`。
   - **纯 CSS 小票装饰元件**：
     - 上下锯齿边缘（`.receipt-paper::before` / `::after` 45° 线性渐变，100% 宽内绘制零溢出）；
     - 中缝可撕票根缺口（`.ticket-tear` 左右半圆缺口用纯 CSS `radial-gradient` 扣出 `#F6F4EF` 桌布色 + 虚线撕裂线 + 副联标签）；仅在 `.receipt-paper` 设 `overflow-x: clip`，严禁给 `body` 加 `overflow-x: hidden` 以保住 `.wechat-banner` 吸顶；
     - 倾斜橡皮印章（`.receipt-stamp`：`--ok` 绿章、`--brand` 橙章、`--muted` 灰章、`--danger` 红章）；
     - 纯 CSS 装饰条形码（`.receipt-barcode`，`repeating-linear-gradient(90deg, ...)` + `aria-hidden="true"`）+ 等宽单号。
   - **360px 窄屏与打印适配**：填表态采用单层连续小票纸面 + 虚线分节（`.receipt-section`），360px 下 `.app-shell` 左右内边距收紧至 `12px`、纸面内边距 `14–16px`，保证输入框、3 段出行方式与 4 列签到按钮充裕不换行；`.app-shell.has-sticky-footer` 底部留白增至 `108px + safe-area` 避免遮挡底部锯齿；补充 `@media print` 隐藏微信条与吸底提交栏。
3. **动态预计人数联动与填表/回执小票交互（`web/js/form.js`, `web/js/api.js`）**
   - 头卡人数徽章与进度条按 `session.expected_participants` 与 `maxCount = Number(session.max_participants) || 8` 动态呈现：
     - 有 `expected_participants`（2–8）时：展示 `已填 X / 预计 Y 人`，进度条 `(X / Y)` 钳位 `0..100%`（临时多来人如 `5 / 预计 4 人` 满格不拦）；
     - 未设 `expected_participants`（`null`）时：展示 `已填 X 人`（不再硬挂 `/ 8 人`），进度条温和按 `X / maxCount` 呈现；
     - 新人满员硬拦截（`isFullForNewUser`）继续严格按 `maxCount` 判定，并将 `form.js` 满员横幅与 `api.js` `PARTICIPANT_LIMIT_REACHED` 兜底文案中的硬编码 `8` 改为动态插值，保留同 `Idempotency-Key` 满员自改放行。
   - 态 1A（填表态）重构为单层预点单小票 + 6 节虚线分节（保留全部原有交互：昵称、热区芯片 + 点击/回车搜地标、3 档出行、4 档预算、6 项忌口、16 项品类展开、吸底提交栏，**严禁实时联想搜索与 GPS 定位**）；
   - 态 1B（提交成功态）重构为「上联已收单小票明细 + 半圆虚线撕口 + 下联条形码票根与操作按钮」（严格保留 `已提交给团长` 与 `修改刚才的填写` 契约文案）。
4. **定案/已结束小票凭证与副联签到票根（`web/js/result.js`）**
   - 态 2A / 态 2B 重构为「上联聚会正式凭证（印章 + 天气/预算明细 + 正餐/续摊卡 + 通勤明细表 + 顺路提示 + 本场聚会合照）+ 半圆虚线撕口 + 下联签到副联票根与条形码」；
   - 严格保持 `buildSharedAlbumCard(session.shared_photos)` 在源码中位于 `if (isCompleted)` 之前，保持相册灯箱、高德导航、`tel:` 致电、4 态签到（`NOT_STARTED`/`ON_THE_WAY`/`ARRIVING_SOON`/`ARRIVED`）与 40 字桌号备注、`COMPLETED` 只读回顾和异常/过期作废小票完整可用。
5. **测试断言补强（`server/tests/test_web_h5.py`）**
   - 保持全部既有静态门禁与零黑话断言完好（严禁在 `index.html`/`form.js`/`result.js` 含注释中出现 `Canvas`、`投票`、`三态`、`左滑`、`GCJ-02`、`navigator.geolocation` 等禁用词）；
   - 新增断言验证：收银小票+票根样式关键标记（锯齿/撕口/印章/条形码/等宽字体）、动态 `expected_participants` 展示（含未设预计人数时不强挂 `/ 8`）以及微信系统相机扫码/复制链接引导文案。
6. **留待后续切片**：无（本片为本次 6 项用户反馈的最终切片）。

## 不动区与风险
- **不动区**：本片不修改 `server/app/**`（后端在切片 2 已完整透传 `expected_participants` 与 `max_participants`）、不修改 `android/**`、不修改 `docs/api-contract.yaml`（OpenAPI 保持 28 paths / 31 ops / v2.3.0）。
- **风险与防线**：
  - **`test_web_h5.py` 强词法扫描红线**：改写 `web/index.html`、`web/styles.css`、`web/js/form.js`、`web/js/result.js` 时严禁删掉 5 个 Warm Hearth 色值、严禁在代码或注释中写入禁用词（尤其注意别在注释里写 `Canvas`）、严禁移动 `buildSharedAlbumCard` 到 `if (isCompleted)` 之后。
  - **360px 窄屏挤压与吸顶破坏**：单层连续小票纸面 + 仅 `.receipt-paper` 用 `overflow-x: clip`，确保微信提示条 `position: sticky` 与 4 列签到按钮在 360px 屏下完好。
  - **浏览器视觉验证**：本片改造为纯前端视觉与交互升级，若环境支持可用本地测试服务 + 浏览器核验 360px 与桌面端实景渲染，无法真机微信实测的端单列为已知未测项。

## 验证方式
1. **服务端全量单测（含 H5 静态与接口门禁）**：
   - 命令：`server\.venv\Scripts\pytest.exe server\tests -v`
   - 行为级断言覆盖：`test_web_h5.py` 全部既有与新增断言全绿（双路径 `/s/` & `/join/`、5 大色值、48px/无障碍、零黑话、无输入联想/GPS、两态契约、相册渲染顺序、小票票根标记、预计人数联动、微信扫码引导），且 `test_party_and_h5_api.py` 与 `test_openapi_contract.py` 全量通过。
2. **静态与语法自检**：
   - 命令：`node --check web/js/api.js && node --check web/js/form.js && node --check web/js/result.js`（验证 Vanilla JS 零语法错误）+ `node .trellis/bin/cli.js diff-tests` + `node .trellis/bin/cli.js spec check`。
3. **已知未测项（需浏览器/手机实机复核）**：
   - 微信内嵌浏览器裸 IP 实测提示条与复制链接流程；360px 真机竖屏长小票滚动手感、锯齿边缘在 iOS Safari / Android Chrome 高 DPR 下的抗锯齿观感。

## 关键文件与接力
- **关键文件**：
  - `web/index.html`
  - `web/styles.css`
  - `web/js/api.js`
  - `web/js/form.js`
  - `web/js/result.js`
  - `server/tests/test_web_h5.py`
- **治理变更**：无
- **决策与理由**：
  - **纯 CSS 零外链小票实现**：选「纯 CSS 渐变锯齿 + 半圆缺口撕裂线 + 橡皮印章 + 装饰条形码 + 系统等宽字体」，弃「引入外部字体/SVG 图片/第三方库」——依据是 H5 面向移动弱网与裸 IP 环境，零外链才能保证瞬开且绝对不触碰 `Canvas` 禁用词红线；重评前提：若未来接入自有 CDN 域名并需要导出长图分享再评估。
  - **填表态单层小票 vs 双层嵌套**：选「态 1A 单层连续小票纸面 + 虚线分节；态 1B & 态 2 上联主票 + 半圆撕口 + 下联票根」，弃「小票外框里套 6 张独立白卡」——依据是交叉审查实测 360px 窄屏双层嵌套会把表单净宽压至 264px 导致输入框与 4 列签到按钮挤压变形。
  - **未设预计人数时的展示**：选「有 `expected_participants` 显示 `已填 X / 预计 Y 人`；未设时仅显示 `已填 X 人`（不再硬显示 `/ 8 人`），满员拦截仍走 `max_participants`」——彻底消除用户“怎么默认出来是 8 人”的困惑，同时 100% 兼容 8 人硬上限规则。
- **下一步**：用户确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start h5-receipt-ticket-redesign` 进入 `building` 态，由 **Gemini Helium (High)** 编码代理实施重构并由独立只读 `verifier` 完成验收。
