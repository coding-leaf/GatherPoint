# Plan: Slice 2B — Android 原生工程底座、Room 6 表、网络/SSE 客户端与 4 Tab 骨架（android-foundation）

## 本片目标与改动（仅 1 个可独立验证的最小闭环）

- **本片唯一闭环**：搭建可真实编译打包 APK 的 Android 原生底座（`com.gatherpoint.mvp`，Gradle `8.13` + AGP `8.12.2` + `build-tools 35.0.0` + Kotlin `2.2.10` + KSP `2.2.10-2.0.2`，`abiFilters` 严禁 `x86_64`），落地 `MapsInitializer` 隐私合规前置、Room 6 张表（含足迹 8 字段与 Tab 1 简报真缓存）、强类型 OpenAPI 3.1.0 DTO + Retrofit/OkHttp（含 SSE 流式与内存压缩剥 EXIF 多模态上传）、手动 `AppContainer`（含持久化 UUIDv4 `device_id`、`activeSessionId` 多局显式状态与 12h 离线自动归档足迹）、Warm Hearth Material 3 主题以及 4 Tab 底部导航骨架，实跑 `:app:assembleDebug --no-daemon` 产出 Debug APK 并验证 APK 无 `x86_64`。
- **拟触达核心文件（12 个，严格满足 ≤ 12 上限）**：
  1. `android/settings.gradle.kts`
  2. `android/build.gradle.kts`
  3. `android/gradle.properties`
  4. `android/app/build.gradle.kts`（精确锁版、`abiFilters` 仅含 `arm64-v8a` / `armeabi-v7a`、读取本机私有属性中的 `AMAP_ANDROID_KEY` 与默认服务地址）
  5. `android/app/src/main/AndroidManifest.xml`（网络权限、高德 `com.amap.api.v2.apikey`、`FileProvider`、零后台 GPS 权限）
  6. `android/app/src/main/java/com/gatherpoint/mvp/GatherPointApp.kt`（启动前置调用 `MapsInitializer.updatePrivacyShow/Agree` + 单例 `AppContainer`）
  7. `android/app/src/main/java/com/gatherpoint/mvp/core/database/GatherPointDatabase.kt`（Room 6 张 Entity + DAO + Database `version = 1`，与网络 DTO 严格解耦）
  8. `android/app/src/main/java/com/gatherpoint/mvp/core/network/ApiModels.kt`（覆盖全部 24 路径 / 27 操作的 `@Serializable` 强类型模型与枚举）
  9. `android/app/src/main/java/com/gatherpoint/mvp/core/network/GatherPointApi.kt`（Retrofit REST + `@Multipart` 接口、OkHttp SSE 流式读取器、`EphemeralImageEncoder` 内存缩放 `≤1280px`/JPEG 78%/剥 EXIF 工具）
  10. `android/app/src/main/java/com/gatherpoint/mvp/di/AppContainer.kt`（手动 DI、`PreferencesDataStore`、`activeSessionId: StateFlow<String?>`、12h 离线/在线自动生成 Room 足迹助手、统一业务仓库）
  11. `android/app/src/main/java/com/gatherpoint/mvp/core/ui/Theme.kt`（Warm Hearth 37 色与 `ExtendedColors`、5 级 `tabular-nums` 字阶、纯黑 `#111111` 服务员主题、无边框卡片与诚实缺项占位通用组件）
  12. `android/app/src/main/java/com/gatherpoint/mvp/MainActivity.kt`（Material 3 4 Tab `NavigationBar`：`出行` · `聚点` · `AI 助手` · `足迹` 骨架入口与基础联调状态展示）
- **留待后续切片**：
  - Slice 2C（`android-tabs-complete`）：完整落地 4 Tab 全部原生业务页面（高德 3D 地图、三段式 BottomSheet、`Canvas` 离屏海报、`CalendarContract`、2 动作状态栏通知、SSE 流式对话、拍菜单与全屏提亮服务员忌口卡、足迹与搭子）；
  - Slice 3（`deploy-2c2g-and-closure`）：2C2G Nginx（`client_body_buffer_size 5m` + `proxy_buffering off` + IP SSL）与 `systemd` 部署模板。

---

## 共享接口冻结契约（Swarm 三位作者严格同频）

1. **Gradle 与包名**：`package com.gatherpoint.mvp`；`compileSdk = 35`、`targetSdk = 35`、`minSdk = 26`、`buildToolsVersion = "35.0.0"`、`jvmTarget = "17"`；`ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }`；复制私有 Android 密钥配置到本机忽略文件（严禁打印密钥）。
2. **Room 6 表与 DAO（`core.database`）**：导出 `SquadProfileEntity`, `MerchantPreferenceEntity`, `PartyFootprintEntity`, `LocalSessionEntity`, `ConfirmedPlanSnapshotEntity`, `TravelBriefingCacheEntity`, `GatherPointDao`, `GatherPointDatabase`（提供 `getInstance(context)`）。
3. **网络与 DI（`core.network` / `di`）**：导出 `GatherPointApi`、`SseChatClient`、`EphemeralImageEncoder`、`AppContainer`（暴露 `db`, `dao`, `api`, `sseClient`, `deviceId: StateFlow<String>`, `activeSessionId: StateFlow<String?>`, `serverBaseUrl: StateFlow<String>`, `lastCity: StateFlow<String>`, `setActiveSession(id)`, `setServerBaseUrl(url)`, `setLastCity(city)`, `autoArchiveExpiredSessions()`）。
4. **Swarm 并行分工（全氦模型 `gemini-helium-high`，零重叠）**：
   - `android-gradle-db-author`：Gradle 配置、Manifest、Room 数据库与本机私有属性复制（不打印密钥）。
   - `android-network-di-author`：网络 DTO、Retrofit/SSE 客户端、手动 DI 容器与 Application 入口。
   - `android-theme-shell-author`：Warm Hearth 主题、4 Tab 导航主 Activity 与基础 Android 资源 XML。
   - `verifier-2b`（只读 `tlx-verify`）：实跑 `:app:assembleDebug --no-daemon`、检查 APK 内 `.so` 架构确无 `x86_64`、检查 `MapsInitializer` 隐私前置与零密钥泄露、`spec check` 与 `git status`。

---

## 不动区与风险

- **不动区**：`server/`、`web/`、`docs/`、`.stitch/`、`AGENTS.md`、`.local-secrets/`。
- **风险与缓解**：首次 Gradle 解析若遇到个别依赖版本解析差异（如高德 Maven 坐标或 KSP 版本），在构建实测中即时核实并锁定真实可用版本，确保 `:app:assembleDebug --no-daemon` 100% 绿色出包。

---

## 验证方式

1. Android Debug 构建：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon` 退出码 `0` 并产出 `app-debug.apk`。
2. APK ABI 硬红线检查：解压/列出 APK 内 `lib/` 条目，确认存在 `arm64-v8a` / `armeabi-v7a` 且 **0 条 `x86_64`**。
3. 独立只读 `tlx-verify` + `node .trellis/bin/cli.js spec check` + 既有 `pytest` 回归全绿。

---

## 关键文件与接力

- **关键文件**：`android/app/build.gradle.kts`、`android/app/src/main/java/com/gatherpoint/mvp/GatherPointApp.kt`、`android/app/src/main/java/com/gatherpoint/mvp/core/database/GatherPointDatabase.kt`、`android/app/src/main/java/com/gatherpoint/mvp/core/network/GatherPointApi.kt`、`android/app/src/main/java/com/gatherpoint/mvp/di/AppContainer.kt`、`android/app/src/main/java/com/gatherpoint/mvp/core/ui/Theme.kt`、`android/app/src/main/java/com/gatherpoint/mvp/MainActivity.kt`
- **决策与理由**：先将 Gradle 构建链、高德 SDK ABI 避坑、Room 6 表、27 端点强类型网络层与手动 `AppContainer` 编成真实 Debug APK，避免把构建依赖排错和复杂 4 Tab UI 揉在一片里。
- **下一步**：启动 `task start android-foundation`，并行构建并实跑 `:app:assembleDebug --no-daemon` 验收归档，随后进入 Slice 2C（4 Tab 完整业务页面）。
