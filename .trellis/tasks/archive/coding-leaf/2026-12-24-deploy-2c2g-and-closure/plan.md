# Plan: Slice 3 — 2C2G 生产部署模板、收口修缮与全栈验收（deploy-2c2g-and-closure）

## 本片目标与改动（仅 1 个可独立验证的最小闭环）

- **本片唯一闭环**：交付 2C2G 单进程生产部署模板（Nginx 内存零落盘上传缓冲 + SSE 关闭代理缓冲 + IP SSL 443 + IP 限流、`systemd` `--workers 1` 托管服务与答辩演练手册），同步修复前序切片遗留的 3 项轻微 Nit，并跑通全部 3 道全栈验收命令（服务端 `pytest`、实网 `probe_apis.py`、Android `:app:assembleDebug --no-daemon`）完成全工程交付闭环。
- **拟触达核心文件（6 个，测试文件单独豁免）**：
  1. `deploy/nginx-gatherpoint.conf`（443 IP SSL 反代至 `127.0.0.1:8000`；多模态上传路由配 `client_max_body_size 5m; client_body_buffer_size 5m;` 杜绝落盘；`/api/v1/ai/chat/stream` 配 `proxy_buffering off; proxy_read_timeout 90s;`；`geo`/`travel`/`ai` 分区 IP 限速）
  2. `deploy/gatherpoint.service`（`systemd` 单 worker `uvicorn app.main:app --host 127.0.0.1 --port 8000 --workers 1`、`MemoryMax=1200M`、崩溃自启）
  3. `deploy/DEPLOY.md`（2C2G 部署、IP SSL 配置、实网体检与断网真缓存答辩彩排指南）
  4. `server/scripts/probe_apis.py`（修复 Nit：移除已退役 403 `/v7/warning/now` 误报，保持实网体检输出全绿无噪）
  5. `android/app/src/main/java/com/gatherpoint/mvp/feature/footprint/FootprintScreen.kt`（修复 Nit：`mapView.onDestroy()` 增加防重入布尔保护）
  6. `android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyEscortAndPoster.kt`（修复 Nit：复用 `context.imageLoader` 替代每次新建 `ImageLoader`）
- **留待后续切片**：无（v2.2.0 全栈闭环收口）。

---

## 共享接口冻结契约（Swarm 两位作者严格同频）

- **Swarm 并行分工（全氦模型 `gemini-helium-high`，零重叠）**：
  1. `deploy-author`：`deploy/nginx-gatherpoint.conf`、`deploy/gatherpoint.service`、`deploy/DEPLOY.md`、`server/scripts/probe_apis.py`
  2. `android-polish-author`：`FootprintScreen.kt`、`PartyEscortAndPoster.kt` + 实跑 `:app:assembleDebug --no-daemon`
  3. `verifier-3`（只读 `tlx-verify`）：统一实跑 `pytest`、`probe_apis.py`、`:app:assembleDebug --no-daemon`、APK ABI 0 `x86_64` 检查、Nginx 配置条款审计、`spec check` 与 `diff-tests`。

---

## 不动区与风险

- **不动区**：`docs/*`、`.stitch/*`、`AGENTS.md`、`web/*`、`server/app/*`、`android/app/build.gradle.kts`、`.local-secrets/`。
- **风险与缓解**：本地为 Windows 开发机，无法在本地执行 Linux `nginx -t` / `systemd-analyze`，但须人工精审 Nginx 语法（分号/括号/指令作用域/上游头）与 systemd 字段合规性，并在 `DEPLOY.md` 中列出上线首检命令 `nginx -t` 与 `systemctl status`。

---

## 验证方式

1. 服务端单测：`server\.venv\Scripts\pytest.exe server\tests -v`（全绿，含 OpenAPI 24/27 零漂移）。
2. 真实 API 体检：`server\.venv\Scripts\python.exe server\scripts\probe_apis.py`（全绿无噪）。
3. Android Debug 构建：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon`（退出码 `0`，APK 无 `x86_64`）。
4. 独立只读 `tlx-verify` + `node .trellis/bin/cli.js spec check` + `node .trellis/bin/cli.js diff-tests`。

---

## 关键文件与接力

- **关键文件**：`deploy/nginx-gatherpoint.conf`、`deploy/gatherpoint.service`、`deploy/DEPLOY.md`、`server/scripts/probe_apis.py`
- **决策与理由**：将 2C2G 部署配置与前序轻量 Nit 合并为收口切片，并以完整 3 道 `AGENTS.md` 验收命令做最终全栈体检。
- **下一步**：启动 `task start deploy-2c2g-and-closure`，并行落地并全量验收、提交归档，向用户汇报全栈交付总览。
