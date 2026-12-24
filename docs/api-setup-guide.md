# GatherPoint（聚点）MVP 外部 API 申请与配置指南

本文档面向 GatherPoint MVP 可行性演示版（**Python FastAPI + SQLite + H5 免装填表页 + Android Compose**），手把手说明所有外部密钥的申请、配置、限流/防扣费红线及连通性体检方法。

> **重要安全提醒**：请先将 [server/.env.example](file:///d:/code/Workspace/AndroidProjectEND/workspace/server/.env.example) 复制为 `server/.env`，所有真实密钥只填在本地/服务器的 `server/.env` 或 `android/local.properties` 中，**切勿提交到 Git 仓库**。

---

## 配置总览清单

| 配置项 | 填写位置 | 是否必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `AMAP_WEB_KEY` | `server/.env` | **是** | 高德 **Web 服务** Key（服务端专用） |
| `AMAP_ANDROID_KEY` | `android/local.properties` | **是** | 高德 **Android 地图 SDK** Key（与 Web 服务 Key 独立） |
| `QWEATHER_API_HOST` | `server/.env` | 推荐 | 和风天气专属 API Host |
| `QWEATHER_API_KEY` | `server/.env` | 推荐 | 和风天气 API Key（通过 `X-QW-Api-Key` 请求头传递） |
| `LLM_BASE_URL` / `LLM_API_KEY` / `LLM_MODEL` | `server/.env` | 推荐 | OpenAI 兼容 LLM（缺省时自动降级为确定性规则） |

---

## 1. 高德 Web 服务 Key（服务端专用）

用于地标搜索（地理编码）、POI 2.0 周边召回（`/v5/place/around`）、多起点测距与公交路径规划。

### 申请步骤
1. 打开高德开放平台控制台：<https://console.amap.com/>，登录并完成**个人实名认证**。
2. 进入 **应用管理 → 我的应用 → 创建新应用**（例如命名为 `GatherPoint-MVP`）。
3. 在该应用下点击 **添加 Key**：
   - **Key 名称**：`gatherpoint-server-web`
   - **服务平台**：选择 **Web 服务**（注意：**不是** Web 端 JS API，也**不是** Android 平台）。
4. 复制生成的 Key，填入 `server/.env`：
   ```env
   AMAP_WEB_KEY=你的Web服务Key
   AMAP_QPS_LIMIT=2.0
   ```

### 配额与接口红线（必读）
- **免费搜索配额**：个人实名认证后，POI 搜索类接口免费额度为 **5,000 次/月**，并发上限约 **3 QPS**。
- **严禁打字实时联想**：H5 填表页与 App 均不开启 input 事件实时请求，必须由用户点击“搜索地标”后触发。
- **服务端限流**：本项目服务端已内置令牌桶限流器，默认 `AMAP_QPS_LIMIT=2.0`（`≤ 2 QPS`），**请勿调高超过 `2.0`**。
- **POI 缓存**：服务端按商圈网格坐标在 SQLite 中缓存 `POI_CACHE_DAYS=7` 天，重复生成方案不会重复消耗搜索额度。
- **测距接口变更避坑**：`/v3/distance` 的 `type=2`（公交测距）已下线；服务端对驾车/步行走 `/v3/distance`（`type=1` / `type=3`，LBS 配额宽裕），**公交路线单独走 `/v3/direction/transit/integrated`**。

---

## 2. 高德 Android 地图 SDK Key（客户端专用）

> **注意**：Android 地图 SDK Key 与上面的 Web 服务 Key **完全独立**，不能混用！

### 申请步骤
1. 在高德开放平台同一个应用（`GatherPoint-MVP`）下，再次点击 **添加 Key**：
   - **Key 名称**：`gatherpoint-android-debug`
   - **服务平台**：选择 **Android 平台**
   - **PackageName（包名）**：固定填写 `com.gatherpoint.mvp`
   - **发布版/调试版安全码 SHA1**：见下方 Windows PowerShell 获取命令。

### Windows PowerShell 获取 `debug.keystore` SHA1
在 Windows PowerShell 中执行以下命令（使用 Android Studio 自带或已安装的 JDK `keytool`）：

```powershell
keytool -list -v -keystore "$env:USERPROFILE\.android\debug.keystore" -alias androiddebugkey -storepass android -keypass android
```

如果系统未将 `keytool` 加入 `PATH`，可直接调用 Android Studio 自带 JBR：

```powershell
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -list -v -keystore "$env:USERPROFILE\.android\debug.keystore" -alias androiddebugkey -storepass android -keypass android
```

在输出中找到 **`证书指纹`** 下的 **`SHA1:`** 行，复制冒号分隔的大写十六进制字符串（例如 `AA:BB:CC:...`），粘贴到高德控制台。

### 配置到 Android 工程
在 Android 工程根目录的 `local.properties`（已被 `.gitignore` 忽略）中添加：

```properties
AMAP_ANDROID_KEY=你的Android平台Key
```

### 高德隐私合规提醒
高德 Android SDK 要求在初始化任何地图/定位组件前显式调用隐私合规接口（否则地图白屏或直接报错）：
- 展示隐私政策并取得用户同意后，调用：
  - `MapsInitializer.updatePrivacyShow(context, true, true)`
  - `MapsInitializer.updatePrivacyAgree(context, true)`
- 如后续打包 Release 版 APK，需要用 Release 签名证书重新计算 SHA1 并填入高德控制台的「发布版安全码 SHA1」。

---

## 3. 和风天气（QWeather）专属 API Host 与 Key

用于查询聚会目标时段天气，触发雨天/极端天气硬否决（自动倾向室内续摊、控制正餐到续摊步行距离 `≤ 500–800m`）。

### 申请步骤
1. 打开和风天气控制台：<https://console.qweather.com/>，注册登录并完成认证。
2. 进入 **项目管理 → 创建项目**（选择免费开发/按量模式）。
3. 在项目中添加凭证（**API KEY**），复制 Key。
4. 在 **设置 / 控制台首页** 找到你的 **专属 API Host**（形如 `abc123def.re.qweatherapi.com`，注意 **不要** 带 `https://` 前缀和末尾斜杠）。
5. 填入 `server/.env`：
   ```env
   QWEATHER_API_HOST=你的专属Host（不含https://）
   QWEATHER_API_KEY=你的和风APIKey
   QWEATHER_MONTHLY_LIMIT=45000
   ```
   服务端调用 `/v7/weather/now` 与 `/v7/weather/24h` 时会自动通过请求头 `X-QW-Api-Key` 鉴权并自动解压 gzip。

> **防扣费硬红线**：和风天气每月 **50,000 次免费**，**超额后会自动转入后付费按量计费**！本项目在 SQLite 中持久化记录当月和风调用次数，并默认设置 `QWEATHER_MONTHLY_LIMIT=45000`（预留 5,000 次安全缓冲），达到阈值后服务端自动熔断停调并降级返回警告，请务必保留该上限，同时建议在和风控制台开启消费预警/用量限额。

---

## 4. OpenAI 兼容 LLM 配置（三选一）

用于两项受控任务：① 解析粘贴的微信群聊文本为参与者期望草稿；② 对高德真实召回的 `poi_id` 批量语义打标（结果在 SQLite 缓存 `AI_TAG_CACHE_DAYS=30` 天）。**严禁 AI 幻觉编店**；若未配置 Key 或调用失败，服务端自动降级为确定性规则打标并给出提示。

### 国内主流平台对照表

| 平台 | 申请入口 | `LLM_BASE_URL` | 推荐 `LLM_MODEL` | 备注 |
| :--- | :--- | :--- | :--- | :--- |
| **DeepSeek** | <https://platform.deepseek.com/api_keys> | `https://api.deepseek.com/v1` | `deepseek-chat` | 默认模板配置，JSON 输出稳定 |
| **硅基流动（SiliconFlow）** | <https://cloud.siliconflow.cn/account/ak> | `https://api.siliconflow.cn/v1` | `Qwen/Qwen2.5-7B-Instruct` 或 `deepseek-ai/DeepSeek-V3` | 新人额度友好，多模型可切换 |
| **通义千问（DashScope）** | <https://bailian.console.aliyun.com/> | `https://dashscope.aliyuncs.com/compatible-mode/v1` | `qwen-plus` 或 `qwen-turbo` | 阿里云百炼 OpenAI 兼容模式 |

按所选平台修改 `server/.env`：

```env
LLM_BASE_URL=https://api.deepseek.com/v1
LLM_API_KEY=你的APIKey
LLM_MODEL=deepseek-chat
```

---

## 5. 2C2G 国内服务器 IP HTTPS 与微信裸 IP 拦截规避

MVP 演示期常部署在 **2 核 2G 国内云服务器** 上，若暂未绑定已备案域名，直接以裸 IP 提供同伴免装 H5 填表页时需要注意以下两点：

1. **配置受移动系统信任的 IP SSL 证书**：
   - 使用 Nginx / Caddy 反向代理本地 `127.0.0.1:8000`，监听 `443` 端口并配置针对公网 IP 签发的 SSL 证书（如 ZeroSSL 等支持 IP 证书的 CA）。
   - 将 `server/.env` 中的 `PUBLIC_BASE_URL` 设为 `https://<服务器公网IP>`，这样生成的 `join_url` 才是安全的 HTTPS 链接。
   - 单 worker 启动 Uvicorn（`--workers 1`）即可轻松满足 2C2G 下 3–8 人小团体并发，节省内存。
2. **规避微信内置浏览器拦截裸 IP**：
   - 微信内置浏览器容易拦截直接点开的裸 IP 链接或提示风险页。
   - 本项目的 H5 填表页顶部已放置醒目引导横幅，分享文案也应统一提示同伴：**「请使用手机系统相机扫码，或复制链接至系统浏览器打开」**。

---

## 6. 真实 API 连通性与字段覆盖率体检

填好 `server/.env` 后，在项目根目录运行体检脚本：

```powershell
python server/scripts/probe_apis.py
```

脚本会自动读取 `server/.env`，依次实测并输出：
- **高德地图**：地理编码、POI 2.0（`/v5/place/around`）、驾车/步行测距（`/v3/distance`）、公交路径规划（`/v3/direction/transit/integrated`）
- **和风天气**：实时天气（`/v7/weather/now`）与 24h 逐小时预报（`/v7/weather/24h`）
- **LLM**：OpenAI 兼容 Chat Completion 连通性与耗时

同时会打印各项接口的 HTTP 状态码、实测延迟、关键字段非空覆盖率（如 `rating`、`cost`、`photos`、`opentime_today`）以及 `PASS / SKIP / FAIL` 诊断结论。

> **排查提示**：若某项显示 `SKIP`，表示对应环境变量为空；若显示 `FAIL`，请优先核对 Key 类型（Web 服务 vs Android）、专属 `QWEATHER_API_HOST` 是否误带 `https://`，以及本机网络是否能直连目标 API。
