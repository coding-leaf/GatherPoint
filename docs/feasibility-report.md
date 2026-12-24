# 可行性验证收官总结（GatherPoint / 聚点）

> **验证日期**：2026-12-19  
> **状态**：✅ 全部核心假设验证通过，应急 MVP 底座已按计划清理，避免旧代码干扰正式开发。  
> **关联文档**：[prd.md](file:///d:/code/Workspace/AndroidProjectEND/workspace/docs/prd.md) · [api-setup-guide.md](file:///d:/code/Workspace/AndroidProjectEND/workspace/docs/api-setup-guide.md)

---

## 1. 验证结论总览

| 验证维度 | 结论 | 实证结果 |
| :--- | :---: | :--- |
| **外部 API 可接入性** | ✅ 通过 | `probe_apis.py` **7/7 PASS**（高德 4 项、和风 2 项、DeepSeek `deepseek-flash` 415ms） |
| **高德 POI 2.0 字段质量** | ⚠️ 需空值兜底 | 20 条样本中：`rating` **20/20 (100%)**、`cost` **13/20 (65%)**、`photos` **11/20 (55%)**、`opentime_today` **13/20 (65%)** |
| **核心算法与冷启动耗时** | ✅ 通过 | 真实杭州群聊端到端生成：**2 个候选商圈、3 套方案，冷启动耗时 17.2s**（命中缓存后大幅提速） |
| **Android + 高德地图 SDK** | ✅ 通过 | 修复 `x86_64` ABI 错配后，`primaryCpuAbi=arm64-v8a`，无 `libAMapSDK_MAP` 报错 |
| **2C2G 国内服务器适配** | ✅ 通过 | FastAPI + SQLite + `httpx` 直调最稳；Dify 自托管需 2C4G+（塞不下）；AgentScope 纯 Python 库虽可塞下但当前单步 JSON 调用无需引入 |

---

## 2. 必留工程经验（正式开发直接照抄，别再踩坑）

### 2.1 高德开放平台（Web 服务）
- **配额与限流**：个人实名搜索仅 **5,000 次/月**，并发约 **3 QPS**；服务端必须统一代理、按商圈网格缓存 POI（≥ 7 天）并加 **`≤ 2 QPS` 令牌桶限流**，客户端严禁做打字实时联想搜索。
- **接口实测可用**：
  - 地理/文本搜索：`/v3/place/text`（实测 417ms）
  - POI 2.0 周边搜索：`/v5/place/around?show_fields=business,photos`（实测 243ms）
  - 多起点测距：`/v3/distance`（**仅用 `type=1` 驾车 / `type=3` 步行**；实测 161ms；**`type=2` 公交已下线**）
  - 公交/地铁路线：`/v3/direction/transit/integrated`（实测 316ms）
- **产品设计铁律**：约 **35%** 真实商家缺 `cost` 与 `opentime_today`，约 **45%** 缺 `photos`——正式 UI 必须明确展示“人均待定 / 营业时间建议致电确认”与占位图，绝不编造数据。

### 2.2 高德 Android 地图 SDK（`com.amap.api:3dmap:10.0.600`）
- **与 Web 服务 Key 相互独立**，须在控制台绑定包名 `com.gatherpoint.mvp` 与本机 `debug.keystore` SHA1。
- **ABI 必踩坑**：`10.0.600` 仅含 `arm64-v8a` / `armeabi-v7a` 原生库，**无 `x86_64`**。`app/build.gradle.kts` 的 `abiFilters` **严禁包含 `x86_64`**，否则支持 ARM 转译的模拟器（`x86_64,arm64-v8a`）会按 `x86_64` 启动并报错：
  ```text
  dlopen failed: library "libAMapSDK_MAP_v10_0_600.so" not found
  ```
  症状是高德水印与 `+/-` 按钮可见，但**地图底图全黑**。
- **隐私合规前置**：实例化 `MapView` 前**必须**先调用：
  ```kotlin
  MapsInitializer.updatePrivacyShow(context.applicationContext, true, true)
  MapsInitializer.updatePrivacyAgree(context.applicationContext, true)
  ```

### 2.3 本地 Android 构建配方（本机零卡死）
- **已缓存组合**：`AGP 8.12.2` + `gradle-8.13-bin` + `build-tools 35.0.0` + JDK 21（`GRADLE_USER_HOME=D:\computerRequirements\gradle\.gradle`）。
- **避坑**：不要用 `AGP 8.5.2`，它会强行拉取本机未安装的 `build-tools 34.0.0` 并卡死。

### 2.4 和风天气（QWeather）
- 免费额度 50,000 次/月，超额转后付费按量计费；必须使用控制台专属 `API Host` + 请求头 `X-QW-Api-Key`，并在服务端设月度硬熔断（推荐 `45000`）。
- `/v7/weather/now`（实测 577ms）与 `/v7/weather/24h`（实测 90ms）均已跑通。

### 2.5 LLM（DeepSeek）
- 通用 OpenAI 兼容接口（`LLM_BASE_URL=https://api.deepseek.com/v1`，`LLM_MODEL=deepseek-flash`，实测 415ms）。
- **严禁幻觉编店**：仅用于解析粘贴的微信群聊文本，以及对高德返回的真实 `poi_id` 批量语义打标（缓存 ≥ 30 天，LLM 异常时必须走 `typecode` + 关键词确定性降级）。

### 2.6 2C2G 国内服务器 & 微信防拦截
- **AI 编排**：直调 `httpx` + OpenAI 兼容接口最轻最稳；**Dify** 自托管 Docker 版空载 2.5–4GB+，2C2G 塞不下；**AgentScope** 仅在未来需要多轮 Tool-Use / 多 Agent 协同时再评估引入。
- **IP HTTPS 规避**：免装同伴填表页若走裸 IP HTTPS，必须配置受系统信任的 IP SSL 证书，并在页首提示“系统相机扫码 / 复制链接至系统浏览器打开”。

---

## 3. 环境变量键名参考（不含真实密钥）

正式工程启动时，可从本地忽略目录 `.local-secrets/` 中取回已验证过的密钥：
- 服务端：`AMAP_WEB_KEY`, `AMAP_QPS_LIMIT=2.0`, `QWEATHER_API_HOST`, `QWEATHER_API_KEY`, `QWEATHER_MONTHLY_LIMIT=45000`, `LLM_BASE_URL`, `LLM_API_KEY`, `LLM_MODEL`, `PUBLIC_BASE_URL`, `DB_PATH`, `HOST`, `PORT`, `POI_CACHE_DAYS=7`, `AI_TAG_CACHE_DAYS=30`
- Android：`sdk.dir`, `AMAP_ANDROID_KEY`
