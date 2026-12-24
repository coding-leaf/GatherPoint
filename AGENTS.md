# 聚点（GatherPoint）

> 面向 3–8 人高频熟人小团体的日常出行、本地生活多模态 AI 参谋与众意聚会决策应用（Android 4 Tab 原生客户端 + 免投票两态 HTTPS H5 + FastAPI 快慢双轨服务端 + 群 Webhook，详见 `docs/prd.md` v2.2.0）。

## 验收命令（改完必跑）
- 服务端单测：`server\.venv\Scripts\pytest.exe server\tests -v`
- 真实 API 体检：`server\.venv\Scripts\python.exe server\scripts\probe_apis.py`
- Android Debug 构建：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon`（AGP `8.12.2` + `build-tools 35.0.0`）

## 本项目真实暗坑（看代码推不出来的硬规则）
- **高德配额与 QPS 红线**：个人实名免费搜索仅 **5,000 次/月** 且并发约 **3 QPS**；严禁做打字实时联想搜索，服务端必须统一代理、按商圈网格缓存 POI 并加 `≤ 2 QPS` 令牌桶限流；多起点测距优先走 `/v3/distance`（15 万次/月 LBS 宽裕配额，注意 `type=2` 公交已下线，公交须单独走 `/v3/direction/transit/integrated`）。
- **和风天气防扣费红线**：50,000 次/月免费后转后付费按量计费，须使用专属 `API Host` 并在服务端设硬熔断上限。
- **AI 严禁幻觉编店**：默认 `LLM_MODEL=deepseek-flash`（已确认支持原生视觉输入），仅授权用于 v2.2.0 范围——微信群聊文字/截图解析、高德召回的真实 `poi_id` 批量语义打标与持久化缓存、Tab 3 本地生活多模态问答、拍菜单 3 桶分析，以及只读工具调用生成结构化草案卡；严守四条底线：(1) 严禁虚构不存在的商家，(2) 所有创建/修改聚会的写操作必须经用户点击确认（Human-in-the-Loop），(3) 上传图片仅在内存瞬时处理、阅后即焚不落盘，(4) AI 异常时必须可确定性降级。
- **微信裸 IP 拦截规避**：自有服务器采用 IP HTTPS 承接同伴免装填表页时，页面与文案必须引导“系统相机扫码 / 复制链接至系统浏览器打开”，并配置受移动系统信任的 IP SSL 证书。
- **高德 Android 地图 SDK ABI 坑**：`com.amap.api:3dmap:10.0.600` 仅含 `arm64-v8a` / `armeabi-v7a` 原生库，**无 `x86_64`**；`abiFilters` 严禁包含 `x86_64`，否则支持 ARM 转译的模拟器会按 `x86_64` 启动并报 `libAMapSDK_MAP_v10_0_600.so not found`（地图黑屏）。且创建 `MapView` 前必须先调用 `MapsInitializer.updatePrivacyShow/Agree`。
- **需求范围红线（Non-Goals）**：严格锁定 3–8 人熟人小局与「正餐 + 室内续摊 + 轻社交」三联业态；不做 AA 记账、不做 10–30 人大包间预订、不做社媒爬虫。

## 工作流
- 轻量改动（单文件、意图明确）：直接改 → 跑验收命令 → 简短汇报。
- 复杂任务（跨模块、疑难排错、有取舍）：走 `tlx-plan` 与 `task create` → 确认后 `task start` 按 `tlx-build` 编码 → 独立只读 `tlx-verify` → 提交后 `task archive`。
- 重复踩坑或用户纠偏：走 `tlx-distill`（优先沉淀为测试/Linter，不写冗余文档）。

## 文档存放规范（双层分流）
- 过程性调研报告：放 `.trellis/tasks/<user>/<YYYY-MM-DD>-<slug>/research/NN-<topic>.md`（小写 kebab-case，随 `task archive` 自动归档）。
- 长期跨任务活文档（定稿 PRD、选型 ADR 等）：放 `docs/`（按需建文件，不预建空目录）。
- 路径绑定技术暗坑与外部契约：放 `.trellis/spec/<domain>.md`（代码期按需建立，受 `spec check` 守门）。

## 协同约定
- 贴合周边风格，围绕当前切片真实需求保持结构简洁；同仓既有校验、契约与工具逻辑统一收口复用；当目标文件体量较大或承载多子域职责时，将新增子域拆分为独立子模块/子组件挂接；修改范围聚焦本片关联链路，涉及 `git push` 或线上资源变更前先经用户确认。
- 遇到真实业务歧义先用大白话对齐，意图明确即直接推进；完成后开头用 3 行大白话说明改了什么、如何实测、残余风险（无则写无）。
