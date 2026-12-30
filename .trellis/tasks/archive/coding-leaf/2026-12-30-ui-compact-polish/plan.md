# Plan: ui-compact-polish

## 本片目标与改动（一个可独立验收的结果）
解决实机截图暴露的「全局 UI 偏肿、顶底栏厚重、多处文字截断与首屏卡片被裁切」问题，在保持 Warm Hearth 视觉体系的前提下，完成全局缩放保护、基础组件瘦身与 4 个主要页面截断热点治理。

### 预期行为与边界
1. **全局字体缩放上限与精致字阶/组件瘦身（`Theme.kt` / `GpComponents.kt`）**
   - 在 `android/app/src/main/java/com/gatherpoint/mvp/core/ui/Theme.kt` 新增纯函数 `clampFontScale(raw: Float): Float`（收口至 `0.85f..1.08f`，彻底防止国产 ROM 1.15x–1.35x 系统字体缩放撑爆固定宽度行），并在 `GatherPointTheme` 中通过 `CompositionLocalProvider(LocalDensity provides Density(density.density, clampFontScale(density.fontScale)))` 全局生效。
   - 收紧 5 级字阶与行高：`DisplayStyle 28sp/32sp`、`TitleStyle 18sp/24sp`、`CardTitleStyle 15sp/20sp`、`BodyStyle 13.5sp/19sp`、`CaptionStyle 11.5sp/15sp`。
   - 统一收紧基础组件冗余留白：
     - `PorcelainCard`：默认内边距 `12.dp`（原 `14.dp`）、圆角 `14.dp`（原 `16.dp`）。
     - `PrimaryActionButton` / `SecondaryActionButton`：`minHeight = 44.dp`（原 `48.dp`）、内边距 `horizontal = 12.dp, vertical = 10.dp`、图标 `16.dp`。
     - `WarmPill`：`horizontal = 8.dp, vertical = 3.dp`、图标 `13.dp`。
     - `GpInputField`：`minHeight = 44.dp`、`horizontal = 10.dp`。
     - `GpChoiceChip`：`minHeight = 36.dp`（原 `40.dp`）、内边距 `horizontal = 10.dp, vertical = 7.dp`。
     - `GpSegmentedSwitch`：`itemMinHeight = 34.dp`（compact `30.dp`）、外轨 `3.dp`。
2. **顶底栏减重，释放首屏可视高度（`MainActivity.kt`）**
   - Tab 2（聚点）与 Tab 3（AI 助手）顶部已有专属切换栏，不再叠加外层 `ShellTopBar`（仅 Tab 4 足迹保留轻量 `vertical = 6.dp` 顶栏），单屏立刻多出 ~46dp 内容高度。
   - 底部导航栏改为紧凑自定义高度（内容区约 `60.dp` + `navigationBarsPadding()`，图标 `20.dp` + `labelMedium`），告别 Material 3 默认 `80.dp` 厚重底栏。
3. **逐屏修复实机截图中的截断与拥挤热点**
   - **Tab 1 出行（`TravelScreen.kt`）**：
     - `NearbyAmenitiesSection` 4 列便民入口改紧凑间距（`6.dp`）、高度 `56.dp`、`"24h药店"` 去掉空格且横向内边距 `2.dp`，彻底消除 `"24h 药..."` 截断。
     - `CommuteInputCard` 起终点行收紧至 `minHeight = 42.dp`、右侧「定位 / 地图选」小胶囊略收紧内边距，避免 `"输入目的..."` 过早截断。
   - **Tab 2 聚点（`PartyScreen.kt` / `PartyTemplatesAndHelpers.kt`）**：
     - `PartyTopSwitcherBar` 收紧至 `40.dp` 内，去掉建局页与顶栏重复的大字标题。
     - 建局页 3 个时间预设胶囊（`今晚 18:30` / `明午 12:00` / `周六 18:30`）指定 `contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)`、自定义时间行用 `bodyMedium.tabularNums()`，彻底消除 `"今晚 18:..."` 与 `"12月30日 周三 18:..."` 截断。
     - 聚会大厅并排双按钮精简文案为 `"复制链接"` 与 `"扫码填表"`（彻底消除 `"复制群..."` / `"当面扫..."`）；群聊导入卡片标题改为 `"导入群聊文字 / 截图"`（不折行掉孤字）；名单标题改为单行 `"参与名单（$activeCount/${participants.size}人）"`；底栏按钮未满 3 人文案更新为更短的 `"再邀 $missing 人可算公平方案（$safeCount/$MIN_PARTICIPANTS_FOR_PLANNING）"`，确保单行完整展示。
   - **Tab 3 AI 助手（`AssistantScreen.kt`）**：
     - 顶部工具条图标按钮收紧为 `36.dp`，减少顶部占高。
     - 空态欢迎卡与 2x2 功能卡收紧高度（`minHeight = 88.dp`、图标框 `32.dp`、内边距 `10.dp`），确保整组卡片在一屏内完整展示不裁顶。
     - 用户气泡改为 `Modifier.widthIn(max = 260.dp)` 按内容自适应宽度（短句 `"吃什么好"` 不再拉成 84% 空长条）。
     - 底部输入栏收紧至 `42.dp` 高度，placeholder 单行自然显示。
4. **同步更新治理 Spec**
   - 在 `.trellis/spec/android-client-ux.md` 记录全局 `fontScale` 收口（`0.85f..1.08f`）与紧凑顶底栏/组件密度约定。

- **留待后续切片**：
  - 切片 4（单独作为重要流程深度设计）：AI 助手多轮对话记忆、定位透传与工具调度流程重构。

## 不动区与风险
- **不动区**：服务端代码与 OpenAPI 契约、Room 数据库结构、导航唤起逻辑（切片 2）、发起人自动入列业务逻辑（切片 1）、AI 助手多轮对话后端与业务流（留待切片 4）。
- **风险与防范**：
  - 压缩 `startPlanButtonLabel` 文案会影响既有单测 `PartyTemplatesAndPolishTest.kt` → 本片同步迁移单测断言，并新增 `ThemeScalingAndCompactUiTest.kt` 校验 `clampFontScale` 边界与关键短文案不超长。
  - 自定义紧凑底栏须保留 `navigationBarsPadding()` 避免与全面屏手势条/三键导航重叠。

## 验证方式
1. **Android JVM 行为级单测**：
   - 命令：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest --no-daemon`
   - 预期全绿，重点覆盖新增 `ThemeScalingAndCompactUiTest.kt`（验证 `clampFontScale` 在 `0.7f / 1.0f / 1.15f / 1.35f / NaN` 下的精确夹紧行为，及 `startPlanButtonLabel` 紧凑文案长度约束）与同步更新的 `PartyTemplatesAndPolishTest.kt`。
2. **Android Debug 构建 & Spec 守门**：
   - 命令：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon` 与 `node .trellis/bin/cli.js spec check`
   - 预期 `BUILD SUCCESSFUL` 且 `spec check` 全绿（需 `spec ack`）。
3. **已知未自动测项（交由真机安装后人工确认）**：真机 5 个实测场景（出行页便民与起终点、聚点建局时间胶囊、聚点大厅双按钮与底栏 CTA、AI 助手空态首屏与对话气泡）的实际视觉密度、无截断效果及底部手势栏安全区。

## 关键文件与接力
- **关键文件**：
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/core/ui/Theme.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/core/ui/GpComponents.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/MainActivity.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelScreen.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyScreen.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyTemplatesAndHelpers.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantScreen.kt`
  - 新增测试：`android/app/src/test/java/com/gatherpoint/mvp/ThemeScalingAndCompactUiTest.kt`
  - 更新测试：`android/app/src/test/java/com/gatherpoint/mvp/PartyTemplatesAndPolishTest.kt`
- **治理变更**：`.trellis/spec/android-client-ux.md`
- **决策与理由**：
  - 选「全局 `fontScale` 收口到 `0.85f..1.08f` + 基础字阶与组件减重 + 热点文案/内边距定点治理」而非「只逐个页面硬调小字号」：实机肿胀的头号根因是系统字号倍率无上限叠加多层厚重顶底栏，先治根再修热点，才能保证全 App 风格一致、所有页面同步清爽。
  - 选「移除 Tab 2/3 重复外层 `ShellTopBar`」而非「把所有卡片压扁」：Tab 1 早已去掉重复顶栏效果更好，Tab 2/3 同步去掉后直接释放 ~46dp，首屏卡片自然完整呈现。
- **下一步**：用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start ui-compact-polish`，由 Helium Swarm（`builder` + `verifier`）编码验收。
