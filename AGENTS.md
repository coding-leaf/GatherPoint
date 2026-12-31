# 聚点（GatherPoint）

> 面向 3–8 人熟人小团体的日常出行、本地生活多模态 AI 参谋与众意聚会决策应用（Android 原生 4 Tab + 免装 HTTPS H5 + FastAPI 服务端 + 群 Webhook，详见 `docs/prd.md`）。

## 验收命令（改完必跑）
- 服务端单测：`server\.venv\Scripts\pytest.exe server\tests -v`
- 真实 API 体检：`server\.venv\Scripts\python.exe server\scripts\probe_apis.py`
- Android Debug 构建：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon`（AGP `8.12.2` + `build-tools 35.0.0`）

## 本项目真实暗坑（看代码推不出来的硬规则）
- **配额与防扣费红线**：高德搜索仅 5,000 次/月且并发 ~3 QPS（严禁打字联想，统一服务端代理缓存 + 限流，多起点测距走宽裕 LBS 额度）；和风天气 50,000 次/月后转后付费，须保留服务端硬熔断。
- **AI 安全与降级底线**：严禁幻觉虚构不存在的商家；所有创建/修改聚会写操作必须经用户点击确认（HITL）；AI 传图仅内存瞬时处理、阅后即焚不落盘；AI 异常时必须可确定性降级。
- **需求范围红线（Non-Goals）**：严格锁定 3–8 人熟人小局与「正餐 + 室内续摊 + 轻社交」；不做 AA 记账、不做 10–30 人大包间预订、不做社媒爬虫。

## 工作流
- 轻量改动（单文件、意图明确）：直接改 → 跑验收命令 → 简短汇报。
- 复杂任务（跨模块、疑难排错、有取舍）：走 `tlx-plan` 与 `task create` → 确认后 `task start` 按 `tlx-build` 编码 → 独立只读 `tlx-verify` → 提交后 `task archive`。
- 跨端契约定型、遇到隐性暗坑、重复踩坑或用户纠偏：走 `tlx-distill`（优先落成单测/校验，路径暗坑经确认后写入 `.trellis/spec/`）。

## 协同约定
- 贴合周边风格，围绕当前切片真实需求保持结构简洁；同仓既有校验、契约与工具逻辑统一收口复用；当目标文件体量较大或承载多子域职责时，将新增子域拆分为独立子模块/子组件挂接；修改范围聚焦本片关联链路，涉及 `git push` 或线上资源变更前先经用户确认。
- 遇到真实业务歧义先用大白话对齐，意图明确即直接推进；完成后开头用 3 行大白话说明改了什么、如何实测、残余风险（无则写无）。
