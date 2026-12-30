# Plan: organizer-auto-join

## 本片目标与改动（一个可独立验收的结果）
解决「发起聚会后，我自己不算人、名单显示 0 人且提示还差 3 位同伴」的问题：让本机记住「我的默认出行资料」，发起聚会时自动把“我”作为第 1 位参与者入列，并在聚会大厅清晰标识“我”的身份与快捷入列入口。

### 预期行为与边界
1. **本机默认资料与实时定位共享（纯端侧持久化，零服务端契约变更）**
   - 新增独立模块 `android/app/src/main/java/com/gatherpoint/mvp/core/ui/OrganizerProfileStore.kt`：
     - 持久化 `OrganizerProfile`（昵称默认 `"团长"`，与 `EscortReminderWorker.kt` 一致，避免同伴在 H5 看到违和的“我”，并引导用户改成自己的微信常用昵称；默认出发地名/地址/城市/GCJ-02 坐标、默认出行方式 `TRANSIT`、默认人均上限 `150`、硬忌口 `hardAvoidTags`、偏好品类 `preferCategories`）。
     - 提供纯函数 `resolveOrganizerOriginForCity(...)`：按「本机最新实时定位（同城） → 已保存的默认出发地（同城） → `QuickPlacesStore` 常去地点（家/公司/学校，同城）」优先级匹配本次聚会城市的出发地；**异地聚会绝不误带原城市坐标，也不伪造市中心坐标**。
     - 提供统一辅助 `tryAutoJoinOrganizer(...)`：在建局完成后自动调用既有 `POST /api/v1/sessions/{sessionId}/participants` 将“我”作为活跃成员入列，并同步写入 `LocalSessionEntity.myNickname`；若昵称已在名单中则跳过防重复，若网络异常仅做温和提示不阻断建局。
   - 在 `AppContainer.kt` 增加内存态 `lastKnownLocation: StateFlow<GeoCandidate?>` 与 `updateLastKnownLocation(...)`，在 `TravelScreen.kt` 拿到真实定位时自动写入（严格遵守异地浏览防弹回规则，仅缓存真实定位不改城市）。
2. **「新建聚会」页自动带入“我”并支持顺手微调**
   - 在 `PartyScreen.kt` 的 `CreateSessionLobbyContent` 中增加紧凑的「我的参与信息」卡片（默认勾选「我也参加，建局自动加入名单」）：
     - 展示当前昵称（未自定义仍为“团长”时轻提示可改为自己的微信常用昵称，同伴在网页页将看到该昵称）、本次出发地（同城自动带入定位或常去地，支持一键点击「当前定位」或同城「家/公司/学校」快捷切换）、出行方式、人均上限与忌口摘要。
     - 点击「修改我的资料」复用现有 `PartyMemberSheet.kt` 的 `MemberEditorSheet`（扩展轻量 `isSelfMode` 模式：标题为「我的出行资料」，保存时同时更新本次建局草稿并持久化到 `OrganizerProfileStore`）。
     - 进入建局页且当前未命中出发地、已有定位权限时，静默尝试获取一次同城定位（绝不切换用户已选的异地城市）。
     - 点「发起聚会」时：若勾选“我也参加”且已有有效出发地，建局后自动把“我”加为第 1 位成员，进入大厅直接显示 `1 位参与 / 1 人已填`，底部提示 `还差 2 人才能算公平方案（当前 1/3）`；若尚未选出发地，仍正常建局并在大厅顶栏给出「补充我的出发地加入名单」一键入口。
   - 同步收口 AI 助手「约这里」建局入口（`AssistantScreen.kt:startPartyFromPoi`）：复用 `tryAutoJoinOrganizer(...)`，点「约这里」发起新局时若同城出发地就绪也自动把自己带入第 1 位。
3. **聚会大厅身份标识与文案同步**
   - `Stage1LobbyContent` 名单标题改为 `参与名单（X 位参与 / Y 人已填）`；列表项命中 `localSession.myNickname` 时在昵称旁显示品牌橙 `我` 标签；编辑自己的条目时同步回写 `OrganizerProfileStore` 与 `localSession.myNickname`。
   - 当“我”尚不在当前聚会名单中（如无定位先建局、历史旧局或误删自己），在名单卡片顶部展示一键按钮「把我加入名单」（同城已有出发地则直接入列，缺少出发地则拉起预填个人资料的 `MemberEditorSheet`）。
   - `PartyTemplatesAndHelpers.kt` 将底栏按钮未满 3 人文案更新为 `还差 X 人才能算公平方案（当前 Y/3）`，并同步更新既有单测。

- **留待后续切片**：
  - 切片 2：导航唤起原生安卓地图选择器（高德 / 百度 / 腾讯，均无时兜底网页）+ `AndroidManifest.xml` `<queries>`。
  - 切片 3：实机 UI 瘦身与防截断适配（全局 `fontScale` 上限、顶底栏整合、卡片/胶囊紧凑排版）。
  - 切片 4（单独深度设计）：AI 助手多轮对话记忆与工具调度流程重构。

## 不动区与风险
- **不动区**：服务端 Python 代码与 OpenAPI 契约（28 paths / 31 ops）、Room 数据库结构（复用既有 `local_sessions.myNickname`，零 Migration）、H5 填表页、Tab 4 搭子一键开局（已有完整搭子名单不重复叠加）、以及本次留待切片 2/3/4 的导航、全局 UI 瘦身与 AI 对话链路。
- **风险与防范**：
  - 异地建局误把本市定位当作异地出发地 → `resolveOrganizerOriginForCity` 强制按标准化城市名匹配，跨城时返回 `null` 并显式引导选点。
  - 建局成功但自动加入本人接口偶发超时 → 建局结果保留、不回滚不阻塞进入大厅，大厅展示「把我加入名单」一键补救入口。

## 验证方式
1. **Android JVM 行为级单测**：
   - 命令：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:testDebugUnitTest --no-daemon`
   - 预期全绿，重点覆盖新增 `OrganizerProfileAndAutoJoinTest.kt`（资料编解码与默认值、同城优先级解析 `GPS > 已存资料 > 常去地点`、异地城市坐标严格隔离、防重复入列判定、`ParticipantUpsertRequest` 构造与预算边界校验）及更新后的 `PartyTemplatesAndPolishTest.kt`。
2. **Android Debug 构建**：
   - 命令：`& "D:\computerRequirements\gradle\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android :app:assembleDebug --no-daemon`
   - 预期 `BUILD SUCCESSFUL`。
3. **服务端单测回归（确认零回归）**：
   - 命令：`server\.venv\Scripts\pytest.exe server\tests -v`
   - 预期全绿。
4. **已知未自动测项（交由实机安装后人工确认）**：真机 GPS 权限弹窗与首次定位回填、建局后大厅「我」标签与编辑同步交互体验。

## 关键文件与接力
- **关键文件**：
  - 新增：`android/app/src/main/java/com/gatherpoint/mvp/core/ui/OrganizerProfileStore.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/di/AppContainer.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/feature/travel/TravelScreen.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyScreen.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyMemberSheet.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/feature/party/PartyTemplatesAndHelpers.kt`
  - 修改：`android/app/src/main/java/com/gatherpoint/mvp/feature/assistant/AssistantScreen.kt`
  - 新增测试：`android/app/src/test/java/com/gatherpoint/mvp/OrganizerProfileAndAutoJoinTest.kt`
  - 更新测试：`android/app/src/test/java/com/gatherpoint/mvp/PartyTemplatesAndPolishTest.kt`
- **治理变更**：无
- **决策与理由**：
  - 选「本地记住默认出行资料 + 建局后自动调用既有添加成员接口」而非「改服务端 `POST /sessions` 新增字段」：前者已由用户确认，且可保持 OpenAPI 零漂移、Room 零 Migration，同时天然兼容 H5 与护航阶段（同步写好 `myNickname`）；若未来需要多设备云端同步个人档案，再另行扩展服务端接口。
  - 选「默认昵称 `团长` + 引导自定义微信常用昵称 + 本机大厅行附加品牌橙 `我` 标签」而非直接向后端传 `"我"`：用户明确指出同伴打开 H5 看到 `"我"` 会违和；`团长` 也与既有 `EscortReminderWorker.kt` 兜底昵称一致，且自定义一次后永久记住。
  - 选「复用 `MemberEditorSheet`（扩展 `isSelfMode`）」而非新建独立表单弹窗：避免出发地搜索、地图选点、交通方式、预算与忌口校验逻辑重复维护。
- **下一步**：用户审阅确认本 `plan.md` 后，执行 `node .trellis/bin/cli.js task start organizer-auto-join` 进入编码实现与验收。
