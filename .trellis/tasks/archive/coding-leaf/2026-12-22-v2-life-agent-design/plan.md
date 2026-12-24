# Plan: v2.2 双端高保真交互原型、UI 规范与 DESIGN.md（已定稿归档）

## 最终交付物（3 份，v2.2 封版）
1. [`.stitch/DESIGN.md`](../../../../.stitch/DESIGN.md)：符合 `stitch::extract-design-md` 标准的机器可解析视觉真源（YAML Frontmatter 含 37 项 Material 3 色彩 Token、5 级字阶、圆角与间距 + 6 大视觉意图、组件约束与 Vibe Coding / Stitch 生成提示），已通过 `yaml.safe_load` 解析校验。
2. [`docs/ui-spec.md`](../../../../docs/ui-spec.md)：v2.2 界面交互与异常兜底规范（与原型及 `DESIGN.md` 100% 对齐）。
3. [`docs/gatherpoint-v2-prototype.html`](../../../../docs/gatherpoint-v2-prototype.html)：零构建依赖双端联动高保真交互原型（**定稿定位：仅供参考，写代码时以 `.stitch/DESIGN.md` 管视觉一致、以架构/契约管功能约束**）。

## 经红蓝对抗（9.3/10）与用户实测锁定的核心产品决策
1. **彻底砍掉无意义功能**：
   - **删除 `.ics` 课表导入**（与同城出行/聚会主线割裂）。
   - **删除同伴网页投票 PK（取消 H5 三态，精简为免投票「两态 H5」）**：每场聚会同伴最多点 **1 次**网页（老搭子或粘贴群聊局 **0 次**）；提交期望后立即切至「已提交给团长」确认卡（明示可关掉网页回微信群等海报）；团长在地图结果页如需商量直接点「复制方案发群」让群友微信扣 1/2/3，选定后直接「定案发海报」，H5 态 2 仅作按需点开的「定案导航与报桌号」。
   - **保留严格 3 账号官方 API 铁三角**（高德 + 和风天气 + DeepSeek V4.1-Flash）+ 本地开源库（`chinesecalendar` 2026 调休）+ 群 Webhook；严禁假数据 mock 与野鸡 API；不接入 ML Kit 中文 OCR、百炼 Paraformer ASR、多平台冗余翻译/大模型。
2. **补齐关键交互与消除歧义**：
   - **Tab 1 `出行`**：显式展示「起点 → 目的地」比价 + `约人去这 →` 衔接 Tab 2；「周边便民设施」显式提供 **`目的地周边` | `我当前附近`** 双锚点切换并直接呈现最近门店与导航键。
   - **Tab 2 `聚点`**：补齐完整 3 步闭环——**① 发起与征集大厅**（模式切换 + 群聊文字/截图快速建局 + 实时成员填写进度 + 链接/二维码，与 H5 态 1 实时同步）→ **② 地图 + 三段式 BottomSheet 选方案**（`复制方案发群` / `换一家` / `定案发海报`）→ **③ 定案赴约护航**（含「到店拍菜单」直达 Tab 3 与「附近 500m 临时续摊」弹层）。
   - **Tab 3 `AI 助手`**：生活对话（LangGraph 智轨流式核查 + 群聊导入识别草案卡 + 左下发图 2 选 1 菜单不乱跳页）+ 拍菜单参谋（支持切换 `当前 5 人局` / `单人点菜` + 纯黑 `#111111` 服务员忌口大字卡）。
   - **全站文案全人话化**：彻底清除手机界面内所有开发黑话（`GCJ-02`、`Canvas`、`Photo Picker`、`ACTION_SEND`、`幂等`、`LangGraph`、`Room`），右侧 H5 阶段切换移出手机边框。

## 实测验证记录
- 桌面端 `1440×900` 与移动端 `390×844` 浏览器自动化多轮视觉与交互走查全部 PASS：0 JS 控制台报错、0 横向溢出、全员地图标注（5 人 + 3 商圈）无裁切重叠、双端跨手机实时同步（提交期望→确认卡→大厅 5/5 同步→定案同步）、`复制方案发群` 弹窗、无内部黑话泄露。
- `.stitch/DESIGN.md` YAML 头经 Python `yaml.safe_load` 解析通过（37 色 + 5 字阶）；`node .trellis/bin/cli.js spec check` 退出码 0。

## 不动区与下个新对话接力清单（重要！）
- **本任务未修改（仍处于 v1.1 基线）**：`docs/prd.md`、`docs/architecture.md`、`docs/api-contract.yaml`、`docs/gatherpoint-direction-deck.html`、代码目录尚未初始化。
- **新对话第一步建议**：
  1. 新建架构同步任务（如 `v2-architecture-and-contract`），以 `.stitch/DESIGN.md`、`docs/ui-spec.md`（v2.2）及上述决策为准，将 `docs/prd.md`、`docs/architecture.md`（FastAPI 单进程快慢双轨 + LangGraph `AsyncSqliteSaver` + 精简两态 H5，**移除投票表/投票端点与 ICS 课表模块**）和 `docs/api-contract.yaml`（OpenAPI 3.1.0）同步升级至 **v2.2**，并跑独立 `tlx-verify`；
  2. 随后按三切片进入编码：Slice 1 真实后端 + `probe_apis.py` + `pytest` → Slice 2 `web/` 两态 H5 + `android/`（`com.gatherpoint.mvp`，手动 `AppContainer`，无 `x86_64` ABI）并真机/浏览器截图回填 `docs/gatherpoint-direction-deck.html` → Slice 3 留存功能与 2C2G HTTPS 部署。
