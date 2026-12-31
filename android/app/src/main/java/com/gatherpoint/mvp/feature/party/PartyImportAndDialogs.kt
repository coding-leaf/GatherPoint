package com.gatherpoint.mvp.feature.party

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.network.BatchParticipantsRequest
import com.gatherpoint.mvp.core.network.EphemeralImageEncoder
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.HardAvoidTag
import com.gatherpoint.mvp.core.network.ParticipantDraft
import com.gatherpoint.mvp.core.network.ParticipantItem
import com.gatherpoint.mvp.core.network.ParticipantSource
import com.gatherpoint.mvp.core.network.ParticipantUpsertRequest
import com.gatherpoint.mvp.core.network.ParseChatRequest
import com.gatherpoint.mvp.core.network.PreferCategory
import com.gatherpoint.mvp.core.network.SessionDetailResponse
import com.gatherpoint.mvp.core.network.SessionMode
import com.gatherpoint.mvp.core.network.TimeSlot
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.CityPickerSheet
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.GpSegmentedSwitch
import com.gatherpoint.mvp.core.ui.GpSheetActionBar
import com.gatherpoint.mvp.core.ui.GpSheetHeader
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.OrganizerProfile
import com.gatherpoint.mvp.core.ui.OrganizerProfileStore
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusDialog
import com.gatherpoint.mvp.core.ui.RadiusSheet
import com.gatherpoint.mvp.core.ui.RadiusTag
import com.gatherpoint.mvp.core.ui.SavedQuickPlace
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmOutlineVariant
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.resolveOrganizerOriginForCity
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.core.ui.toDraftParticipantItem
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class DraftRowState(
    val nickname: String,
    val originText: String,
    val originName: String,
    val originLat: Double?,
    val originLng: Double?,
    val travelMode: TravelMode,
    val budgetMax: Int,
    val hardAvoidTags: List<HardAvoidTag>,
    val preferCategories: List<PreferCategory> = emptyList(),
    val source: ParticipantSource,
)

internal data class PendingPreSessionImport(
    val titleSuggestion: String,
    val city: String,
    val mode: SessionMode,
    val targetTimeHint: String?,
    val drafts: List<DraftRowState>,
)

internal fun ParticipantDraft.toDraftRowState(source: ParticipantSource): DraftRowState = DraftRowState(
    nickname = nickname,
    originText = originText.orEmpty(),
    originName = originName.orEmpty(),
    originLat = originGcj02Lat,
    originLng = originGcj02Lng,
    travelMode = travelMode,
    budgetMax = budgetMax ?: 150,
    hardAvoidTags = hardAvoidTags,
    preferCategories = preferCategories,
    source = source,
)

internal fun DraftRowState.toParticipantUpsertRequest(
    overrideSource: ParticipantSource? = null,
): ParticipantUpsertRequest = ParticipantUpsertRequest(
    nickname = nickname,
    originName = originName,
    originGcj02Lat = originLat ?: error("请先确认「${nickname}」的出发地"),
    originGcj02Lng = originLng ?: error("请先确认「${nickname}」的出发地"),
    travelMode = travelMode,
    budgetMax = budgetMax,
    hardAvoidTags = hardAvoidTags,
    preferCategories = preferCategories,
    isActive = true,
    source = overrideSource ?: source,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatImportBottomSheet(
    container: AppContainer,
    city: String,
    sessionId: String,
    organizerToken: String,
    onDismiss: () -> Unit,
    onImported: (List<DraftRowState>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var useImageTab by remember { mutableStateOf(false) }
    var rawText by remember { mutableStateOf("") }
    var isParsing by remember { mutableStateOf(false) }
    var parseError by remember { mutableStateOf<String?>(null) }
    var drafts by remember { mutableStateOf<List<DraftRowState>>(emptyList()) }
    var pickingIndex by remember { mutableStateOf<Int?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isParsing = true
            parseError = null
            try {
                val deviceId = container.getOrEnsureDeviceId()
                val jpegBytes = withContext(Dispatchers.IO) {
                    EphemeralImageEncoder.encodeUriToJpegBytes(context.contentResolver, uri)
                }
                val resp = container.api.parseChatImage(
                    image = EphemeralImageEncoder.toImageMultipartPart(jpegBytes),
                    city = EphemeralImageEncoder.toTextRequestBody(city),
                    sessionId = EphemeralImageEncoder.toTextRequestBody(sessionId),
                    deviceId = deviceId,
                    organizerToken = organizerToken,
                )
                drafts = resp.drafts.map { it.toDraftRowState(ParticipantSource.CHAT_IMAGE_AI) }
                if (drafts.isEmpty()) parseError = "没识别到明确的同行名单，请换一张清晰的截图"
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                parseError = readablePartyError(e, "截图识别暂不可用")
            } finally {
                isParsing = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgSurface,
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
        dragHandle = { BottomSheetDefaults.DragHandle(color = WarmOutlineVariant) },
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            GpSheetHeader(title = "快速导入群聊", subtitle = "识别文字或截图中的出发地、预算与忌口", onDismiss = onDismiss)
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GpSegmentedSwitch(
                    options = listOf("粘贴群聊文字", "上传聊天截图"),
                    selectedIndex = if (useImageTab) 1 else 0,
                    onSelect = { idx -> useImageTab = idx == 1 },
                )

                if (!useImageTab) {
                    GpInputField(
                        value = rawText,
                        onValueChange = { rawText = it },
                        placeholder = "例如：小明从西湖文化广场坐地铁预算150不吃辣；小红从滨江天街打车预算120",
                        singleLine = false,
                        minLines = 3,
                        maxLines = 6,
                        showClearButton = false,
                    )
                    PrimaryActionButton(
                        text = if (isParsing) "识别中…" else "提取同伴信息",
                        enabled = !isParsing && rawText.isNotBlank(),
                        onClick = {
                            scope.launch {
                                isParsing = true; parseError = null
                                try {
                                    val res = container.api.parseWeChatText(sessionId, organizerToken, ParseChatRequest(rawText = rawText.trim()))
                                    drafts = res.drafts.map { it.toDraftRowState(ParticipantSource.CHAT_AI) }
                                    if (drafts.isEmpty()) parseError = "没识别到明确的成员，请补全昵称和出发地"
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (e: Exception) {
                                    parseError = readablePartyError(e, "文字解析暂不可用")
                                } finally { isParsing = false }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    PrimaryActionButton(
                        text = if (isParsing) "正在识别截图…" else "选择群聊截图（仅本次识别）",
                        enabled = !isParsing,
                        leadingIcon = Icons.Outlined.Image,
                        onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (!parseError.isNullOrBlank()) {
                    WarmPill(text = parseError!!, tone = WarmPillTone.Warn, leadingIcon = Icons.Outlined.WarningAmber)
                }

                if (drafts.isNotEmpty()) {
                    Text("预览提取结果（共 ${drafts.size} 人）", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    drafts.forEachIndexed { idx, row ->
                        DraftRowPreviewCard(
                            row = row,
                            onPickOrigin = { pickingIndex = idx },
                            onRemove = { drafts = drafts.filterIndexed { i, _ -> i != idx } },
                        )
                    }
                    PrimaryActionButton(
                        text = "确认加入名单（${drafts.size}人）",
                        enabled = drafts.isNotEmpty() && drafts.all { it.originLat != null && it.originLng != null },
                        leadingIcon = Icons.Outlined.CheckCircle,
                        onClick = { onImported(drafts) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    pickingIndex?.let { idx ->
        drafts.getOrNull(idx)?.let { target ->
            LandmarkSearchDialog(
                container = container,
                city = city,
                initialKeyword = target.originText.ifBlank { target.originName },
                onDismiss = { pickingIndex = null },
                onSelect = { candidate ->
                    drafts = drafts.mapIndexed { i, r ->
                        if (i == idx) r.copy(originName = candidate.name, originLat = candidate.gcj02Lat, originLng = candidate.gcj02Lng) else r
                    }
                    pickingIndex = null
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PreSessionDraftConfirmDialog(
    container: AppContainer,
    initial: PendingPreSessionImport,
    onDismiss: () -> Unit,
    onConfirmCreateAndImport: (String, String, SessionMode, List<DraftRowState>) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(initial.titleSuggestion) }
    var city by remember { mutableStateOf(initial.city) }
    var mode by remember { mutableStateOf(initial.mode) }
    var rows by remember { mutableStateOf(initial.drafts) }
    var pickingIndex by remember { mutableStateOf<Int?>(null) }
    var showCityPicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgSurface,
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
        dragHandle = { BottomSheetDefaults.DragHandle(color = WarmOutlineVariant) },
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.88f).navigationBarsPadding().imePadding()) {
            GpSheetHeader(title = "确认截图识别结果", subtitle = "核对名称、城市与出发地后再发起聚会", onDismiss = onDismiss)
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                GpInputField(value = title, onValueChange = { title = it }, label = "聚会名称", placeholder = "例如：周五小聚", singleLine = true)
                Surface(
                    shape = RoundedCornerShape(RadiusControl),
                    color = BgSubtle,
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(RadiusControl)).clickable { showCityPicker = true },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = BrandPrimary, modifier = Modifier.size(18.dp))
                            Text(city.ifBlank { "选择城市" }, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                        }
                        Text("切换城市", style = MaterialTheme.typography.labelMedium, color = BrandPrimary)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("这次怎么约", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    GpSegmentedSwitch(
                        options = listOf("只吃顿饭", "吃完顺便玩"),
                        selectedIndex = if (mode == SessionMode.COMBO) 1 else 0,
                        onSelect = { idx -> mode = if (idx == 1) SessionMode.COMBO else SessionMode.DINING_ONLY },
                    )
                }
                if (rows.isNotEmpty()) {
                    Text("识别到 ${rows.size} 位同伴", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                }
                rows.forEachIndexed { idx, row ->
                    DraftRowPreviewCard(
                        row = row,
                        onPickOrigin = { pickingIndex = idx },
                        onRemove = { rows = rows.filterIndexed { i, _ -> i != idx } },
                    )
                }
            }
            GpSheetActionBar(
                secondaryText = "取消",
                onSecondaryClick = onDismiss,
                primaryText = "确认发起并导入",
                primaryEnabled = rows.isNotEmpty() && rows.all { it.originLat != null && it.originLng != null },
                onPrimaryClick = { onConfirmCreateAndImport(title, city, mode, rows) },
            )
        }
    }

    if (showCityPicker) {
        CityPickerSheet(currentCity = city, onSelectCity = { city = it; showCityPicker = false }, onDismiss = { showCityPicker = false })
    }
    pickingIndex?.let { idx ->
        rows.getOrNull(idx)?.let { target ->
            LandmarkSearchDialog(
                container = container,
                city = city,
                initialKeyword = target.originText.ifBlank { target.originName },
                onDismiss = { pickingIndex = null },
                onSelect = { candidate ->
                    rows = rows.mapIndexed { i, r ->
                        if (i == idx) r.copy(originName = candidate.name, originLat = candidate.gcj02Lat, originLng = candidate.gcj02Lng) else r
                    }
                    pickingIndex = null
                },
            )
        }
    }
}

@Composable
private fun DraftRowPreviewCard(
    row: DraftRowState,
    onPickOrigin: () -> Unit,
    onRemove: () -> Unit,
) {
    val needsOrigin = row.originLat == null || row.originLng == null
    val ext = GatherPointThemeTokens.extendedColors
    val pillFg = if (needsOrigin) ext.warnFg else ext.safeFg
    Surface(
        shape = RoundedCornerShape(RadiusControl),
        color = BgSubtle,
        border = BorderStroke(1.dp, BorderHairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${row.nickname} · ${travelModeLabel(row.travelMode)} · ≤¥${row.budgetMax}",
                    style = MaterialTheme.typography.titleSmall.tabularNums(),
                    color = TextPrimary,
                )
                Surface(
                    shape = RoundedCornerShape(RadiusTag),
                    color = if (needsOrigin) ext.warnBg else ext.safeBg,
                    border = BorderStroke(1.dp, pillFg.copy(alpha = 0.25f)),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(RadiusTag)).clickable(onClick = onPickOrigin),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (needsOrigin) "待确认出发地：${row.originText.ifBlank { "点此搜索" }}" else "出发地：${row.originName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = pillFg,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.Close, contentDescription = "移除", tint = TextMuted)
            }
        }
    }
}

@Composable
internal fun PartyQrInviteDialog(
    container: AppContainer,
    title: String,
    rawJoinUrl: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val serverBaseUrl by container.serverBaseUrl.collectAsState()
    val joinUrl = remember(rawJoinUrl, serverBaseUrl) { container.resolveReachableUrl(rawJoinUrl) }
    val qrBitmap = remember(joinUrl) { NativeHelpers.generateQrBitmap(joinUrl, 512) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(RadiusDialog), color = BgSurface, border = BorderStroke(1.dp, BorderHairline)) {
            Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("当面扫码填表", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text(title, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(16.dp))
                if (qrBitmap != null) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "聚会填表二维码",
                        modifier = Modifier
                            .size(220.dp)
                            .clip(RoundedCornerShape(RadiusControl))
                            .background(Color.White)
                            .border(1.dp, BorderHairline, RoundedCornerShape(RadiusControl))
                            .padding(8.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(220.dp)
                            .background(BgSubtle, RoundedCornerShape(RadiusControl))
                            .border(1.dp, BorderHairline, RoundedCornerShape(RadiusControl)),
                        contentAlignment = Alignment.Center,
                    ) { Text("暂无法生成二维码", color = TextSecondary) }
                }
                Spacer(Modifier.height(12.dp))
                WarmPill(text = "请用系统相机扫码，或复制链接到浏览器打开", tone = WarmPillTone.Warn)
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryActionButton(
                        text = "复制链接",
                        onClick = {
                            NativeHelpers.copyToClipboard(context, "聚会邀请链接", joinUrl)
                            Toast.makeText(context, "已复制链接", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryActionButton(
                        text = "浏览器打开",
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(joinUrl))) }
                                .onFailure { Toast.makeText(context, "未找到可用浏览器", Toast.LENGTH_SHORT).show() }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                TextButton(onClick = onDismiss, modifier = Modifier.padding(top = 4.dp).defaultMinSize(minHeight = 44.dp)) {
                    Text("关闭", color = TextSecondary)
                }
            }
        }
    }
}

@Composable
internal fun PartySessionModalsHost(
    container: AppContainer,
    organizerStore: OrganizerProfileStore,
    activeLocalSession: LocalSessionEntity?,
    sessionDetail: SessionDetailResponse?,
    resolvedMyNickname: String,
    organizerProfile: OrganizerProfile,
    onOrganizerProfileUpdated: (OrganizerProfile) -> Unit,
    lastKnownLocation: GeoCandidate?,
    pinnedQuickPlaces: List<SavedQuickPlace>,
    createCity: String,
    createCustomDateTime: String,
    createTimeSlot: TimeSlot,
    resolvedCreateOrigin: GeoCandidate?,
    showEditSessionSheet: Boolean,
    isSavingSessionEdit: Boolean,
    editSessionError: String?,
    onDismissEditSession: () -> Unit,
    onSavingSessionEditChange: (Boolean) -> Unit,
    onEditSessionErrorChange: (String?) -> Unit,
    onSessionEdited: (SessionDetailResponse, Boolean) -> Unit,
    showManualMemberDialog: Boolean,
    editingParticipant: ParticipantItem?,
    onDismissManualMember: () -> Unit,
    showSelfEditorSheet: Boolean,
    selfEditorJoinsActiveSession: Boolean,
    onDismissSelfEditor: () -> Unit,
    onSelfJoiningChange: (Boolean) -> Unit,
    onDraftSelfOriginPicked: (GeoCandidate) -> Unit,
    showImportDrawer: Boolean,
    onDismissImportDrawer: () -> Unit,
    preSessionImport: PendingPreSessionImport?,
    onDismissPreSessionImport: () -> Unit,
    onPreSessionCreated: (String) -> Unit,
    showQrModal: Boolean,
    onDismissQrModal: () -> Unit,
    onRefreshSession: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (showEditSessionSheet && activeLocalSession != null) {
        val currentSession = sessionDetail?.session
        PartyEditSessionSheet(
            initialTitle = currentSession?.title ?: activeLocalSession.title,
            initialCity = currentSession?.city ?: activeLocalSession.city,
            initialTargetTime = currentSession?.targetTime ?: activeLocalSession.targetTime,
            initialTimeSlot = currentSession?.timeSlot
                ?: runCatching { TimeSlot.valueOf(activeLocalSession.timeSlot) }.getOrDefault(TimeSlot.DINNER),
            initialMode = currentSession?.mode
                ?: runCatching { SessionMode.valueOf(activeLocalSession.mode) }.getOrDefault(SessionMode.COMBO),
            initialExpectedParticipants = if (currentSession != null) currentSession.expectedParticipants else activeLocalSession.expectedParticipants,
            participantsCount = sessionDetail?.participants?.size ?: 0,
            isSaving = isSavingSessionEdit,
            errorMessage = editSessionError,
            onDismiss = onDismissEditSession,
            onSave = { req ->
                if (isSavingSessionEdit) return@PartyEditSessionSheet
                scope.launch {
                    onSavingSessionEditChange(true)
                    onEditSessionErrorChange(null)
                    try {
                        val prevVersion = sessionDetail?.session?.planningVersion
                        val updated = container.api.updateSession(activeLocalSession.sessionId, activeLocalSession.organizerToken, req)
                        syncLocalSessionFromSummary(container, updated.session, activeLocalSession.organizerToken)
                        container.setLastCity(updated.session.city)
                        val invalidated = prevVersion != null && updated.session.planningVersion > prevVersion
                        Toast.makeText(context, if (invalidated) "聚会已更新，请重新计算最新公平方案" else "已保存聚会信息", Toast.LENGTH_SHORT).show()
                        onSessionEdited(updated, invalidated)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        onEditSessionErrorChange(readablePartyError(e, "保存聚会修改失败，请重试"))
                    } finally {
                        onSavingSessionEditChange(false)
                    }
                }
            },
        )
    }

    if (showManualMemberDialog && activeLocalSession != null) {
        val cityForSearch = sessionDetail?.session?.city ?: activeLocalSession.city
        val isEditingSelf = editingParticipant != null && editingParticipant.nickname.trim().equals(resolvedMyNickname, ignoreCase = true)
        MemberEditorSheet(
            container = container,
            city = cityForSearch,
            existing = editingParticipant,
            isSelfMode = isEditingSelf,
            onDismiss = onDismissManualMember,
            onSave = { req ->
                scope.launch {
                    try {
                        savePartyParticipantAndSyncSelf(
                            container, organizerStore, activeLocalSession, cityForSearch,
                            editingParticipant, isEditingSelf, organizerProfile, req,
                        )?.let(onOrganizerProfileUpdated)
                        onDismissManualMember(); onRefreshSession()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        Toast.makeText(context, readablePartyError(e, "保存同伴信息失败"), Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    if (showSelfEditorSheet) {
        val sessionForJoin = if (selfEditorJoinsActiveSession) activeLocalSession else null
        val targetCity = if (sessionForJoin != null) sessionDetail?.session?.city ?: sessionForJoin.city else createCity.ifBlank { "杭州市" }
        val originOverride = if (sessionForJoin != null) {
            resolveOrganizerOriginForCity(targetCity, lastKnownLocation, organizerProfile, pinnedQuickPlaces)
        } else {
            resolvedCreateOrigin
        }
        MemberEditorSheet(
            container = container,
            city = targetCity,
            existing = organizerProfile.toDraftParticipantItem(sessionForJoin?.sessionId ?: "draft", targetCity, originOverride),
            isSelfMode = true,
            onDismiss = onDismissSelfEditor,
            onSave = { req ->
                scope.launch {
                    if (sessionForJoin != null) onSelfJoiningChange(true)
                    try {
                        val result = saveSelfProfileAndMaybeJoinSession(
                            container, organizerStore, organizerProfile, targetCity, req,
                            sessionForJoin, if (sessionForJoin != null) sessionDetail?.participants.orEmpty() else emptyList(),
                        )
                        onOrganizerProfileUpdated(result.updatedProfile)
                        if (sessionForJoin == null) {
                            onDraftSelfOriginPicked(result.pickedOrigin); onDismissSelfEditor()
                        } else {
                            handleOrganizerAutoJoinOutcome(
                                context = context,
                                result = result.autoJoinResult,
                                joinedMsg = "已保存资料并加入名单",
                                alreadyMsg = "资料已更新",
                                failedFallback = "保存成功，但加入名单失败",
                                onJoinedOrPresent = { onDismissSelfEditor(); onRefreshSession() },
                                onSkippedNoOrigin = { Toast.makeText(context, "请先选择出发地", Toast.LENGTH_SHORT).show() },
                            )
                        }
                    } finally {
                        if (sessionForJoin != null) onSelfJoiningChange(false)
                    }
                }
            },
        )
    }

    if (showImportDrawer && activeLocalSession != null) {
        ChatImportBottomSheet(
            container = container,
            city = sessionDetail?.session?.city ?: activeLocalSession.city,
            sessionId = activeLocalSession.sessionId,
            organizerToken = activeLocalSession.organizerToken,
            onDismiss = onDismissImportDrawer,
            onImported = { rows ->
                scope.launch {
                    try {
                        val reqs = rows.map { it.toParticipantUpsertRequest() }
                        container.api.batchAddParticipants(
                            activeLocalSession.sessionId, activeLocalSession.organizerToken,
                            BatchParticipantsRequest(replaceExisting = false, participants = reqs),
                        )
                        onDismissImportDrawer(); onRefreshSession()
                        Toast.makeText(context, "已导入 ${reqs.size} 位同伴", Toast.LENGTH_SHORT).show()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        Toast.makeText(context, readablePartyError(e, "导入失败，请确认出发地"), Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    preSessionImport?.let { pending ->
        PreSessionDraftConfirmDialog(
            container = container,
            initial = pending,
            onDismiss = onDismissPreSessionImport,
            onConfirmCreateAndImport = { title, city, mode, rows ->
                scope.launch {
                    try {
                        val missing = rows.firstOrNull { it.originLat == null || it.originLng == null }
                        if (missing != null) {
                            Toast.makeText(context, "请先点选「${missing.nickname}」的出发地", Toast.LENGTH_SHORT).show()
                            return@launch
                        }
                        val created = createSessionAndBatchImportParticipants(
                            container, title, city, createCustomDateTime, createTimeSlot, mode,
                            rows.map { it.toParticipantUpsertRequest(ParticipantSource.CHAT_IMAGE_AI) },
                        )
                        onPreSessionCreated(created.sessionId)
                        Toast.makeText(context, "已创建聚会并导入 ${rows.size} 位同伴", Toast.LENGTH_SHORT).show()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        Toast.makeText(context, readablePartyError(e, "发起聚会失败，请稍后重试"), Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    if (showQrModal && activeLocalSession != null) {
        PartyQrInviteDialog(
            container = container,
            title = sessionDetail?.session?.title ?: activeLocalSession.title,
            rawJoinUrl = sessionDetail?.session?.joinUrl ?: activeLocalSession.joinUrl,
            onDismiss = onDismissQrModal,
        )
    }
}
