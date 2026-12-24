# 聚点（GatherPoint）2C2G 部署与答辩彩排手册

> 适用拓扑：单台 2C2G 国内云服务器（Linux + Python 3.11 + Nginx + 受信任 IP SSL 证书）承载 FastAPI 单进程（`--workers 1`）与零构建免装两态 H5；Android 真机直连真实服务端与真实外部 API（严禁 Mock 演示模式）。

---

## 1. 准备运行环境与 `.env` 配置

```bash
# 1) 创建专用系统用户与部署目录
sudo useradd --system --home /opt/gatherpoint --shell /usr/sbin/nologin gatherpoint || true
sudo mkdir -p /opt/gatherpoint/server/data

# 2) 上传仓库中的 server/ 与 web/ 至 /opt/gatherpoint/（保持同级目录结构）
#    确保 /opt/gatherpoint/server/data 存在且属主可写
sudo chown -R gatherpoint:gatherpoint /opt/gatherpoint

# 3) 创建 Python 3.11 虚拟环境并安装依赖
cd /opt/gatherpoint/server
sudo -u gatherpoint python3.11 -m venv .venv
sudo -u gatherpoint .venv/bin/pip install --upgrade pip
sudo -u gatherpoint .venv/bin/pip install -r requirements.txt

# 4) 从模板生成 .env 并填写真实密钥（严禁提交仓库或设为全局可读）
sudo -u gatherpoint cp .env.example .env
sudo chmod 600 .env
sudo -u gatherpoint nano .env
```

关键变量核对：
- `AMAP_WEB_KEY`：高德 Web 服务 Key（限流 `AMAP_QPS_LIMIT=2.0`）。
- `QWEATHER_API_HOST` / `QWEATHER_API_KEY`：和风专属 API Host 与 Key（共享月熔断 `45000`）。
- `LLM_BASE_URL` / `LLM_API_KEY` / `LLM_MODEL`：默认 `deepseek-flash`（原生视觉）。
- `PUBLIC_BASE_URL`：填写 `https://<服务器公网IP>`（供生成 H5 分享短链与二维码）。
- `DB_PATH=data/gatherpoint.db` 与 `CHECKPOINT_DB_PATH=data/langgraph_checkpoints.db`。

> **内存与落盘红线**：`gatherpoint.service` 启用了 `ProtectSystem=strict` 与 `ReadWritePaths=/opt/gatherpoint/server/data`，请务必提前建好 `server/data` 目录并赋权给 `gatherpoint`。

---

## 2. 配置 ZeroSSL IP SSL 证书与 Nginx

1. **签发受移动系统信任的 IP SSL 证书**（以 ZeroSSL 为例）：
   - 在云控制台安全组放行 `80/tcp` 与 `443/tcp`（临时验证结束后仍保留 `80` 用于跳转 `443`）。
   - 选择 HTTP 文件验证时，临时取消 `nginx-gatherpoint.conf` 中 `/.well-known/pki-validation/` 注释完成签发。
   - 将完整链与私钥放到指定路径并收紧私钥权限：

```bash
sudo mkdir -p /etc/nginx/ssl
# 合并证书 + CA 链为 fullchain
sudo cp fullchain.crt /etc/nginx/ssl/gatherpoint_ip.fullchain.pem
sudo cp private.key   /etc/nginx/ssl/gatherpoint_ip.key
sudo chmod 644 /etc/nginx/ssl/gatherpoint_ip.fullchain.pem
sudo chmod 600 /etc/nginx/ssl/gatherpoint_ip.key
```

2. **部署并校验 Nginx 配置**：

```bash
sudo cp /opt/gatherpoint/deploy/nginx-gatherpoint.conf /etc/nginx/conf.d/gatherpoint.conf
sudo nginx -t
sudo systemctl reload nginx
```

> 说明：
> - 本配置包含 `limit_req_zone`，依赖 `/etc/nginx/conf.d/*.conf` 被主配置 `http { ... }` 引入。
> - 若 Nginx 版本 `≥ 1.25.1`，`listen 443 ssl http2;` 可能输出一条无害的弃用提示，不影响加载与功能。
> - 三个多模态路由已配置 `client_max_body_size 5m; client_body_buffer_size 5m;`，杜绝图片溢写临时盘；`/api/v1/ai/chat/stream` 已关闭 `proxy_buffering` 并透传 `X-Accel-Buffering: no`。

---

## 3. 启动 `systemd` 服务与 `/health` 自检

```bash
sudo cp /opt/gatherpoint/deploy/gatherpoint.service /etc/systemd/system/gatherpoint.service
sudo systemctl daemon-reload
sudo systemctl enable --now gatherpoint
sudo systemctl status gatherpoint --no-pager

# 查看实时日志（确认无 Key/Token/图片泄露）
sudo journalctl -u gatherpoint -n 50 --no-pager

# 验证本地与公网 HTTPS /health（核对 amap:search / amap:lbs / qweather:weather / llm 配额桶）
curl -sS http://127.0.0.1:8000/health | python3.11 -m json.tool
curl -sS https://<服务器公网IP>/health | python3.11 -m json.tool
```

验证 H5 入口与 443 跳转：
- `curl -I http://<服务器公网IP>/` 应返回 `301` 跳转至 `https://...`。
- `curl -sS -o /dev/null -D - https://<服务器公网IP>/s/TESTCODE23` 应返回 `200 text/html`。

---

## 4. 实网 API 体检（`probe_apis.py`）

```bash
sudo -u gatherpoint /opt/gatherpoint/server/.venv/bin/python \
  /opt/gatherpoint/server/scripts/probe_apis.py
```

- 预期输出：高德 `/v5/place/text`、`/v3/place/text`、`/v5/place/around`、`/v3/distance`（1/3）、`/v3/direction/transit`、`/v4/direction/bicycling`、`/v3/staticmap`，和风全部 7 个在用端点（含 `/weatheralert/v1/current`，已移除退役的 403 `/v7/warning/now`），DeepSeek 文本与原生视觉 JSON，以及本地 `chinesecalendar` 全部 `[PASS]`、无误报 `[FAIL]`。
- 若出现限流或网络波动，可隔 5 秒复测一次；切勿将 `.env` 内容粘贴到日志或截图。

---

## 5. Android Debug APK 安装与服务端地址配置

1. **构建前指定默认服务端地址（可选）**：在 `android/local.properties` 中添加（未填写则默认 `http://10.0.2.2:8000`）：

```properties
DEFAULT_SERVER_BASE_URL=https://<服务器公网IP>
```

2. **本地构建 Debug APK**（Windows PowerShell）：

```powershell
& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon
```

3. **安装到真机并确认 ABI 安全**：
   - 产物路径：`android/app/build/outputs/apk/debug/app-debug.apk`。
   - 安装命令：`adb install -r android/app/build/outputs/apk/debug/app-debug.apk`。
   - 确认 APK `lib/` 下仅含 `arm64-v8a` / `armeabi-v7a`，不含 `x86_64`（避免高德地图黑屏）。
   - 如需临时切换服务端地址，无需重装，直接在 App 内服务端地址设置项修改即可（通过 DataStore 持久化覆盖默认值）。

---

## 6. 答辩演练 Checklist（零 Mock 模式）

- [ ] **赛前预热真缓存**：连正常 Wi-Fi 实操一遍：① Tab 1 `出行`（拉取预警/实况/2h 降水/通勤比价/周边）；② Tab 2 `聚点`（建局 → 生成方案 → 显式 `换一家` → 定案）；③ Tab 3 `AI 助手`（发起一次实时对话与一次拍菜单），确保服务端 SQLite 与手机 Room 均已沉淀真实快照。
- [ ] **断网真缓存回显演练**：打开飞行模式 / 断开 Wi-Fi 后重进 Tab 1 `出行` 与 Tab 2 定案护航页，确认界面如实展示「缓存数据」与更新时间，无空白崩溃、无编造假店。
- [ ] **微信裸 IP 拦截引导验证**：用微信扫聚会二维码打开 `https://<IP>/s/<短码>`，确认顶部暖琥珀引导条正常显示、一键 `复制链接` 可贴入系统浏览器完成填表与 4 态签到。
- [ ] **AI 异常降级核对**：演练确认拔掉/清空 `LLM_API_KEY` 后，算案仍可完成并带规则降级标记，图片识别诚实返回不可用提示且不编造商家。
- [ ] **配额与日志红线检查**：确认 `/health` 配额远低于硬熔断线；检查 `journalctl -u gatherpoint` 无 Key、无 `organizer_token`、无图片字节或 Base64 片段。

### 常见排障速查

| 现象 | 可能原因 | 排查命令 / 处理 |
| :--- | :--- | :--- |
| `502 Bad Gateway` | FastAPI 未启动或端口非 `8000` | `systemctl status gatherpoint` 与 `journalctl -u gatherpoint -n 50` |
| 上传图报 `413` | 超过 4MB 应用上限或 Nginx `5m` 未生效 | 核查 `nginx -T \| grep -E "client_max_body_size\|client_body_buffer_size"` |
| 流式对话卡顿整段输出 | `proxy_buffering` 被外层覆盖 | 核查 `nginx -T \| grep -A 15 "chat/stream"` 与 `X-Accel-Buffering: no` |
| 接口返回 `429` | 触发 IP 限流（Geo 15/m, Travel 30/m, AI 12/m） | 等待 1 分钟或现场适度调高 `burst` 后 `nginx -t && systemctl reload nginx` |
| SQLite `readonly database` | `server/data` 属主不是 `gatherpoint` | `sudo chown -R gatherpoint:gatherpoint /opt/gatherpoint/server/data` |
