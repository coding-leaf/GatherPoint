package com.gatherpoint.mvp.feature.assistant

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.network.AiSessionDraftCard
import com.gatherpoint.mvp.core.network.AiStreamEvent
import com.gatherpoint.mvp.core.network.EphemeralImageEncoder
import com.gatherpoint.mvp.core.network.GeoSearchRequest
import com.gatherpoint.mvp.core.network.ParticipantDraft
import com.gatherpoint.mvp.core.network.PoiDetail
import com.gatherpoint.mvp.core.network.SseHttpException
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderTintedSubtle
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.GpSegmentedSwitch
import com.gatherpoint.mvp.core.ui.MapNavigationHelper
import com.gatherpoint.mvp.core.ui.MissingPhotoPlaceholder
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.OrganizerAutoJoinResult
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusDialog
import com.gatherpoint.mvp.core.ui.RadiusSheet
import com.gatherpoint.mvp.core.ui.SafeBg
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.createCameraCaptureTarget
import com.gatherpoint.mvp.core.ui.decodeDownsampledPreviewBitmap
import com.gatherpoint.mvp.core.ui.encodeCapturedPhotoAndPurge
import com.gatherpoint.mvp.core.ui.purgeTempFile
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.File
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.UUID

@Composable
fun AssistantScreen(
    container: AppContainer,
    initialSubTab: Int?,
    onSubTabConsumed: () -> Unit,
    prefillPrompt: String? = null,
    onPrefillPromptConsumed: () -> Unit = {},
    onJumpToPartySession: (sessionId: String) -> Unit,
) {
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(initialSubTab) {
        if (initialSubTab != null && initialSubTab in 0..1) {
            selectedSubTab = initialSubTab
            onSubTabConsumed()
        }
    }
    Column(modifier = Modifier.fillMaxSize().background(BgCanvas)) {
        Box(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp)) {
            GpSegmentedSwitch(
                options = listOf("生活对话", "拍菜单"),
                selectedIndex = selectedSubTab,
                onSelect = { selectedSubTab = it },
                compact = false,
            )
        }
        if (selectedSubTab == 0) {
            LifeChatSubTab(
                container = container,
                prefillPrompt = prefillPrompt,
                onPrefillPromptConsumed = onPrefillPromptConsumed,
                onSwitchToMenuScanner = { selectedSubTab = 1 },
                onJumpToPartySession = onJumpToPartySession,
            )
        } else {
            MenuScannerTab(container = container)
        }
    }
}

@Composable
private fun LifeChatSubTab(
    container: AppContainer,
    prefillPrompt: String?,
    onPrefillPromptConsumed: () -> Unit,
    onSwitchToMenuScanner: () -> Unit,
    onJumpToPartySession: (sessionId: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val prefs = remember(context) { context.getSharedPreferences(ASSISTANT_PREFS_NAME, Context.MODE_PRIVATE) }

    val lastCity by container.lastCity.collectAsState()
    val lastKnownLocation by container.lastKnownLocation.collectAsState()
    val localSessions by container.dao.observeLocalSessions().collectAsState(initial = emptyList())
    val merchantPrefs by container.dao.observeMerchantPreferences().collectAsState(initial = emptyList())
    val wishlistPoiIds = remember(merchantPrefs) {
        merchantPrefs.filter { it.verdict.equals("WISHLIST", ignoreCase = true) }.map { it.poiId }.toSet()
    }

    // Explicit linked session (default null / unlinked — never implicitly bind activeSessionId)
    var linkedSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    val linkedSession = remember(localSessions, linkedSessionId) {
        linkedSessionId?.let { id -> localSessions.firstOrNull { it.sessionId == id } }
    }

    var threadId by remember { mutableStateOf(prefs.getString(KEY_THREAD_ID, null)) }
    var threadHistory by remember { mutableStateOf(decodeThreadHistoryIndex(prefs.getString(KEY_THREAD_HISTORY_JSON, null))) }
    val messages = remember { mutableStateListOf<ChatBubbleState>() }
    var inputText by remember { mutableStateOf("") }

    LaunchedEffect(prefillPrompt) {
        val text = prefillPrompt?.trim()?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        inputText = text
        onPrefillPromptConsumed()
    }

    var attachedImageBytes by remember { mutableStateOf<ByteArray?>(null) }
    var attachedImageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var isEncodingImage by remember { mutableStateOf(false) }
    var isStreaming by remember { mutableStateOf(false) }
    var activeStreamJob by remember { mutableStateOf<Job?>(null) }
    var isLoadingHistory by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showLinkSessionSheet by remember { mutableStateOf(false) }
    var pendingOriginConfirm by remember { mutableStateOf<Pair<String, AiSessionDraftCard>?>(null) }
    var pendingOriginFromImage by remember { mutableStateOf(false) }
    var pendingOriginMergeMode by remember { mutableStateOf(DraftUpdateMergeMode.SMART_MERGE) }
    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingScreenshotAutoSend by rememberSaveable { mutableStateOf(false) }
    var historyNotice by remember { mutableStateOf<String?>(null) }
    var busyDraftId by remember { mutableStateOf<String?>(null) }
    var busyPoiId by remember { mutableStateOf<String?>(null) }

    fun showToast(message: String, long: Boolean = false) =
        Toast.makeText(context, message, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()

    fun saveThreadId(newId: String?) {
        threadId = newId
        prefs.edit().apply { if (newId.isNullOrBlank()) remove(KEY_THREAD_ID) else putString(KEY_THREAD_ID, newId) }.apply()
    }

    fun persistThreadHistory(updated: List<AssistantThreadRecord>) {
        threadHistory = updated
        prefs.edit().putString(KEY_THREAD_HISTORY_JSON, encodeThreadHistoryIndex(updated)).apply()
    }

    fun recordThreadInIndex(targetId: String, titleHint: String) {
        if (targetId.isBlank()) return
        val nowIso = OffsetDateTime.now(ZoneId.of("Asia/Shanghai")).toString()
        val record = AssistantThreadRecord(targetId, formatDraftPromptTitle(titleHint), lastCity, nowIso)
        persistThreadHistory(upsertThreadHistoryIndex(existing = threadHistory, record = record))
    }

    fun clearAttachment() { attachedImageBytes = null; attachedImageBitmap = null }

    suspend fun attachEncodedImage(bytes: ByteArray) {
        attachedImageBytes = bytes
        attachedImageBitmap = withContext(Dispatchers.Default) { decodeDownsampledPreviewBitmap(bytes) }
        historyNotice = null
    }

    fun updateMessage(localId: String, transform: (ChatBubbleState) -> ChatBubbleState) {
        val idx = messages.indexOfFirst { it.localId == localId }
        if (idx >= 0) messages[idx] = transform(messages[idx])
    }

    fun cancelActiveStream() {
        activeStreamJob?.cancel()
        isStreaming = false
        for (i in messages.indices) {
            if (messages[i].retryImageBytes != null) messages[i] = messages[i].copy(retryImageBytes = null)
        }
    }

    fun resetActiveConversation(notice: String, clearSavedThreadId: Boolean = true) {
        cancelActiveStream()
        if (clearSavedThreadId) saveThreadId(null)
        messages.clear()
        clearAttachment()
        historyNotice = notice
    }

    fun startNewConversation() = resetActiveConversation("已开启新对话")

    fun loadThreadHistory(showEmptyFeedback: Boolean, targetThreadIdOverride: String? = null) {
        val targetThreadId = (targetThreadIdOverride ?: threadId)?.takeIf { it.isNotBlank() }
        if (targetThreadId == null) {
            if (showEmptyFeedback) historyNotice = "暂无 7 天内对话记录"
            return
        }
        if (targetThreadIdOverride != null && targetThreadIdOverride != threadId) {
            cancelActiveStream()
            saveThreadId(targetThreadId)
        }
        scope.launch {
            isLoadingHistory = true
            historyNotice = null
            runCatching { container.api.getAssistantThread(targetThreadId, container.getOrEnsureDeviceId()) }
                .onSuccess { resp ->
                    messages.clear()
                    messages.addAll(mapHistoryMessagesToBubbles(resp.messages))
                    val firstUserTitle = resp.messages.firstOrNull { it.role == "user" }?.content.orEmpty()
                    if (firstUserTitle.isNotBlank() || threadHistory.none { it.threadId == targetThreadId }) {
                        recordThreadInIndex(targetThreadId, firstUserTitle)
                    }
                    if (showEmptyFeedback) {
                        historyNotice = if (messages.isEmpty()) "暂无 7 天内对话记录" else "已载入对话（${messages.size} 条）"
                    }
                }
                .onFailure { err ->
                    if (err is HttpException && err.code() == 404) {
                        persistThreadHistory(removeThreadFromIndex(threadHistory, targetThreadId))
                        if (threadId == targetThreadId) { saveThreadId(null); messages.clear() }
                        if (showEmptyFeedback) historyNotice = "该对话已过期或不存在"
                    } else if (showEmptyFeedback) {
                        historyNotice = friendlyErrorMessage(err)
                    }
                }
            isLoadingHistory = false
        }
    }

    fun deleteThreadById(targetThreadId: String) {
        if (targetThreadId == threadId) cancelActiveStream()
        scope.launch {
            runCatching { container.api.deleteAssistantThread(targetThreadId, container.getOrEnsureDeviceId()) }
            persistThreadHistory(removeThreadFromIndex(threadHistory, targetThreadId))
            if (targetThreadId == threadId) resetActiveConversation("已删除当前对话")
            else historyNotice = "已删除一条历史对话"
        }
    }

    fun clearThreadMemory() {
        val targetThreadId = threadId
        if (!targetThreadId.isNullOrBlank()) deleteThreadById(targetThreadId)
        else resetActiveConversation("已清空对话记忆", clearSavedThreadId = false)
    }

    fun sendChatMessage(
        promptOverride: String? = null,
        imageBytesOverride: ByteArray? = null,
        replaceErrorLocalId: String? = null,
    ) {
        if (isStreaming || isEncodingImage) return
        val imageBytes = imageBytesOverride ?: attachedImageBytes
        val rawPrompt = (promptOverride ?: inputText).trim()
        val finalPrompt = when {
            rawPrompt.isNotEmpty() -> rawPrompt
            imageBytes != null -> "请帮我看看这张图并给出本地生活或聚会建议"
            else -> return
        }
        if (replaceErrorLocalId == null) {
            inputText = ""
            clearAttachment()
            messages.add(ChatBubbleState("u_${UUID.randomUUID()}", "user", finalPrompt, hasImage = imageBytes != null))
        } else {
            messages.removeAll { it.localId == replaceErrorLocalId }
        }
        val assistantId = "a_${UUID.randomUUID()}"
        messages.add(
            ChatBubbleState(
                localId = assistantId, role = "assistant", content = "", hasImage = imageBytes != null,
                isStreaming = true, retryPrompt = finalPrompt, retryImageBytes = imageBytes,
            ),
        )
        historyNotice = null; isStreaming = true

        activeStreamJob = scope.launch {
            val deviceId = container.getOrEnsureDeviceId()
            val reqSessionId = linkedSessionId
            val organizerToken = reqSessionId?.let { sid ->
                linkedSession?.organizerToken ?: withContext(Dispatchers.IO) { container.dao.getLocalSession(sid)?.organizerToken }
            }
            val effectiveCity = linkedSession?.city?.trim()?.takeIf { it.isNotEmpty() } ?: lastCity
            val sameCityGps = resolveChatGpsForCity(effectiveCity, lastKnownLocation)
            val titleHint = messages.firstOrNull { it.role == "user" }?.content?.takeIf { it.isNotBlank() } ?: finalPrompt

            var receivedTerminal = false
            container.sseClient.streamChat(
                deviceId = deviceId, message = finalPrompt, organizerToken = organizerToken,
                threadId = threadId, city = effectiveCity,
                currentGcj02Lat = sameCityGps?.first, currentGcj02Lng = sameCityGps?.second,
                sessionId = if (organizerToken != null) reqSessionId else null, imageJpegBytes = imageBytes,
            ).catch { err ->
                receivedTerminal = true
                val messageText = if (err is SseHttpException && (err.statusCode == 401 || err.statusCode == 404) && reqSessionId != null) {
                    linkedSessionId = null
                    "原关联聚会已失效，已自动取消关联，可直接重发".also { showToast(it, long = true) }
                } else {
                    friendlyErrorMessage(err)
                }
                updateMessage(assistantId) { it.copy(isStreaming = false, errorText = messageText) }
            }.collect { rawEvent ->
                val typed = rawEvent.toTypedEventOrNull() ?: return@collect
                when (typed) {
                    is AiStreamEvent.Meta -> { saveThreadId(typed.data.threadId); recordThreadInIndex(typed.data.threadId, titleHint) }
                    is AiStreamEvent.Unknown -> Unit
                    else -> {
                        if (typed is AiStreamEvent.Done) {
                            receivedTerminal = true; saveThreadId(typed.data.threadId); recordThreadInIndex(typed.data.threadId, titleHint)
                        } else if (typed is AiStreamEvent.Error) {
                            receivedTerminal = true
                        }
                        updateMessage(assistantId) { applyAiStreamEventToBubble(it, typed) }
                    }
                }
            }
            if (!receivedTerminal) {
                updateMessage(assistantId) { cur ->
                    val emptyFail = cur.content.isBlank() && cur.errorText == null
                    cur.copy(
                        isStreaming = false, stepsExpanded = false,
                        retryImageBytes = if (emptyFail) cur.retryImageBytes else null,
                        errorText = if (emptyFail) "连接提前结束，请重试" else cur.errorText,
                    )
                }
            }
            isStreaming = false
        }
    }

    fun executeConfirmSessionDraft(
        localMsgId: String,
        draft: AiSessionDraftCard,
        fromImage: Boolean,
        resolvedParticipants: List<ParticipantDraft>,
        skippedCount: Int,
        mergeMode: DraftUpdateMergeMode = DraftUpdateMergeMode.SMART_MERGE,
    ) {
        if (busyDraftId != null) return
        busyDraftId = draft.draftId
        scope.launch {
            runCatching {
                executeConfirmSessionDraftRequest(
                    context, container, lastCity, draft, fromImage, resolvedParticipants, skippedCount, mergeMode,
                )
            }.onSuccess { result ->
                pendingOriginConfirm = null
                updateMessage(localMsgId) { it.copy(confirmedSessionId = result.sessionId) }
                showToast(result.toastMessage)
                onJumpToPartySession(result.sessionId)
            }.onFailure { err -> showToast(friendlyErrorMessage(err), long = true) }
            busyDraftId = null
        }
    }

    fun confirmSessionDraft(
        localMsgId: String,
        draft: AiSessionDraftCard,
        fromImage: Boolean,
        mergeMode: DraftUpdateMergeMode = DraftUpdateMergeMode.SMART_MERGE,
    ) {
        if (busyDraftId != null) return
        if (draft.participants.any { !hasValidOriginCoords(it) }) {
            pendingOriginFromImage = fromImage
            pendingOriginMergeMode = mergeMode
            pendingOriginConfirm = localMsgId to draft
            return
        }
        executeConfirmSessionDraft(localMsgId, draft, fromImage, draft.participants, 0, mergeMode)
    }

    fun startPartyFromPoi(poi: PoiDetail) {
        if (busyPoiId != null) return
        busyPoiId = poi.poiId
        scope.launch {
            runCatching { createPartySessionFromPoi(context, container, lastCity, poi) }
                .onSuccess { result ->
                    showToast(
                        if (result.joinResult is OrganizerAutoJoinResult.Failed) "已发起聚会，请在大厅点击「把我加入名单」补填"
                        else "已发起聚会，正在打开",
                    )
                    onJumpToPartySession(result.sessionId)
                }
                .onFailure { err -> showToast(friendlyErrorMessage(err), long = true) }
            busyPoiId = null
        }
    }

    fun toggleWishlistPoi(poi: PoiDetail) {
        scope.launch(Dispatchers.IO) {
            val existing = merchantPrefs.firstOrNull { it.poiId == poi.poiId }
            if (existing?.verdict.equals("WISHLIST", ignoreCase = true)) {
                container.dao.deleteMerchantPreference(poi.poiId)
            } else {
                container.dao.upsertMerchantPreference(
                    MerchantPreferenceEntity(
                        poiId = poi.poiId, poiName = poi.name, categoryGroup = poi.categoryGroup.name,
                        verdict = "WISHLIST", updatedAt = OffsetDateTime.now().toString(),
                        city = lastCity.ifBlank { null }, address = poi.address.takeIf { it.isNotBlank() },
                        gcj02Lat = poi.gcj02Lat, gcj02Lng = poi.gcj02Lng,
                    ),
                )
            }
        }
    }

    // Load 7-day history silently on first mount if a saved threadId exists
    LaunchedEffect(Unit) {
        if (messages.isEmpty() && !threadId.isNullOrBlank()) loadThreadHistory(showEmptyFeedback = false)
    }
    // Auto-scroll smoothly when new messages arrive
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    // System camera capture -> pure in-memory compression with immediate temp file purge
    val takePictureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = pendingCameraFilePath?.let(::File)
        val uri = pendingCameraUriString?.let(Uri::parse)
        pendingCameraFilePath = null; pendingCameraUriString = null
        if (!success || file == null || uri == null) {
            purgeTempFile(file)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            isEncodingImage = true
            runCatching { encodeCapturedPhotoAndPurge(context, file, uri) }
                .onSuccess { attachEncodedImage(it) }
                .onFailure { err -> showToast(err.message?.takeIf { it.isNotBlank() } ?: "照片读取失败，请重试") }
            isEncodingImage = false
        }
    }

    fun launchCameraCapture() {
        val (file, uri) = try {
            createCameraCaptureTarget(context)
        } catch (_: Exception) {
            showToast("暂时无法准备拍照，请改从相册选图"); return
        }
        pendingCameraFilePath = file.absolutePath; pendingCameraUriString = uri.toString()
        try {
            takePictureLauncher.launch(uri)
        } catch (err: Exception) {
            pendingCameraFilePath = null; pendingCameraUriString = null; purgeTempFile(file)
            showToast(if (err is ActivityNotFoundException) "未找到系统相机，请改从相册选图" else "无法打开相机，请改从相册选图")
        }
    }

    // System photo picker -> pure in-memory compression (zero disk writes)
    val photoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val shouldAutoSendScreenshot = pendingScreenshotAutoSend
        pendingScreenshotAutoSend = false
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isEncodingImage = true
            runCatching {
                withContext(Dispatchers.IO) { EphemeralImageEncoder.encodeUriToJpegBytes(context.contentResolver, uri) }
            }.onSuccess { bytes ->
                if (shouldAutoSendScreenshot) {
                    isEncodingImage = false
                    sendChatMessage(promptOverride = "帮我识别这张群聊截图并生成聚会提议", imageBytesOverride = bytes)
                } else {
                    attachEncodedImage(bytes)
                }
            }.onFailure { err -> showToast(err.message?.takeIf { it.isNotBlank() } ?: "图片读取失败，请换一张") }
            isEncodingImage = false
        }
    }

    // Android native system speech recognizer (zero paid voice service)
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val recognized = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim().orEmpty()
            if (recognized.isNotEmpty()) inputText = if (inputText.isBlank()) recognized else "$inputText $recognized"
        }
    }

    fun launchSystemSpeech() {
        try {
            speechLauncher.launch(buildSystemSpeechIntent())
        } catch (err: Exception) {
            showToast(if (err is ActivityNotFoundException) "未检测到系统语音输入服务，请直接打字" else "当前设备暂不支持语音输入")
        }
    }

    val pickChatScreenshot: () -> Unit = {
        pendingScreenshotAutoSend = true
        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AssistantUtilityStrip(
            city = lastCity,
            linkedSession = linkedSession,
            onOpenLinkSessionSheet = { showLinkSessionSheet = true },
            onUnlinkSession = { linkedSessionId = null; historyNotice = "已取消关联聚会" },
            onStartNewConversation = ::startNewConversation,
            onOpenHistorySheet = { showHistorySheet = true },
            onRequestClearMemory = { showClearConfirm = true },
        )
        AssistantHistoryNoticeBar(isLoadingHistory = isLoadingHistory, historyNotice = historyNotice)

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (messages.isEmpty()) {
                item { EmptyChatCard(lastCity, { sendChatMessage(promptOverride = it) }, pickChatScreenshot) }
            } else {
                item(key = "quick_prompts_row") {
                    QuickPromptsRow(lastCity, { sendChatMessage(promptOverride = it) }, pickChatScreenshot)
                }
            }
            items(items = messages, key = { it.localId }) { msg ->
                if (msg.role == "user") {
                    UserChatBubble(msg = msg)
                } else {
                    AssistantChatCard(
                        msg = msg,
                        busyDraftId = busyDraftId,
                        busyPoiId = busyPoiId,
                        wishlistPoiIds = wishlistPoiIds,
                        onToggleWishlistPoi = ::toggleWishlistPoi,
                        onToggleSteps = { updateMessage(msg.localId) { it.copy(stepsExpanded = !it.stepsExpanded) } },
                        onNavigateCommute = { card ->
                            MapNavigationHelper.openMapNavigation(
                                context, card.amapNavUri, card.destName, card.destGcj02Lat ?: 0.0, card.destGcj02Lng ?: 0.0,
                            )
                        },
                        onNavigatePoi = { poi ->
                            NativeHelpers.openAmapNavigation(context, poi.amapNavUri, poi.name, poi.gcj02Lat, poi.gcj02Lng)
                        },
                        onStartPartyFromPoi = ::startPartyFromPoi,
                        onConfirmDraft = { draft, mergeMode -> confirmSessionDraft(msg.localId, draft, msg.hasImage, mergeMode) },
                        onOpenConfirmedSession = onJumpToPartySession,
                        onRetry = {
                            val prompt = msg.retryPrompt ?: return@AssistantChatCard
                            sendChatMessage(prompt, msg.retryImageBytes, msg.localId)
                        },
                    )
                }
            }
        }

        AssistantComposerBar(
            inputText = inputText,
            onInputTextChange = { inputText = it },
            hasAttachedImage = attachedImageBytes != null,
            attachedImageBitmap = attachedImageBitmap,
            isEncodingImage = isEncodingImage,
            isStreaming = isStreaming,
            onClearAttachment = ::clearAttachment,
            onOpenAttachSheet = { showAttachSheet = true },
            onSend = { sendChatMessage() },
            onLaunchVoiceInput = ::launchSystemSpeech,
        )
    }

    if (showAttachSheet) {
        AssistantAttachmentChoiceSheet(
            onTakeLivePhoto = { showAttachSheet = false; launchCameraCapture() },
            onPickFromGallery = {
                showAttachSheet = false; pendingScreenshotAutoSend = false
                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onSwitchToMenuScanner = { showAttachSheet = false; onSwitchToMenuScanner() },
            onDismiss = { showAttachSheet = false },
        )
    }
    if (showClearConfirm) {
        AssistantClearMemoryDialog(
            onConfirm = { showClearConfirm = false; clearThreadMemory() },
            onDismiss = { showClearConfirm = false },
        )
    }
    if (showHistorySheet) {
        ThreadHistorySheet(
            records = threadHistory,
            activeThreadId = threadId,
            onSelectThread = { loadThreadHistory(showEmptyFeedback = true, targetThreadIdOverride = it) },
            onDeleteThread = ::deleteThreadById,
            onNewThread = ::startNewConversation,
            onRefreshCurrent = { loadThreadHistory(showEmptyFeedback = true) },
            onDismiss = { showHistorySheet = false },
        )
    }
    if (showLinkSessionSheet) {
        LinkSessionSheet(
            sessions = localSessions,
            linkedSessionId = linkedSessionId,
            onSelectSession = { selectedId ->
                linkedSessionId = selectedId
                historyNotice = if (selectedId == null) {
                    "已取消关联聚会"
                } else {
                    val title = localSessions.firstOrNull { it.sessionId == selectedId }?.title.orEmpty()
                    if (title.isNotBlank()) "已关联聚会：$title" else "已关联聚会"
                }
            },
            onDismiss = { showLinkSessionSheet = false },
        )
    }
    pendingOriginConfirm?.let { (originLocalMsgId, originDraft) ->
        DraftOriginConfirmSheet(
            draft = originDraft,
            resolvedCity = originDraft.city.trim().ifBlank { lastCity },
            isSubmitting = busyDraftId == originDraft.draftId,
            onSearchGeo = { city, keyword ->
                container.api.searchGeoLandmarks(GeoSearchRequest(city, keyword), container.getOrEnsureDeviceId()).candidates
            },
            onConfirm = { resolvedParticipants, skippedCount ->
                executeConfirmSessionDraft(
                    originLocalMsgId, originDraft, pendingOriginFromImage, resolvedParticipants, skippedCount, pendingOriginMergeMode,
                )
            },
            onDismiss = { pendingOriginConfirm = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssistantAttachmentChoiceSheet(
    onTakeLivePhoto: () -> Unit,
    onPickFromGallery: () -> Unit,
    onSwitchToMenuScanner: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
        containerColor = BgCanvas,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("选择图片用途", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Spacer(Modifier.height(2.dp))
            AttachmentChoiceRow(
                "拍现场照片提问", "拍门头、菜品或现场，照片仅用于本次识别，不会保存",
                Icons.Outlined.PhotoCamera, BrandPrimary, BrandTint, onTakeLivePhoto,
            )
            AttachmentChoiceRow(
                "从相册选生活图问答", "群聊截图、餐厅门头、菜品或出行信息",
                Icons.Outlined.Image, onClick = onPickFromGallery,
            )
            AttachmentChoiceRow(
                "切去拍实体菜单", "按忌口自动分栏，并生成服务员大字卡",
                Icons.Outlined.CameraAlt, SafeFg, SafeBg, onSwitchToMenuScanner,
            )
        }
    }
}

@Composable
private fun AttachmentChoiceRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color? = null,
    iconBg: Color? = null,
    onClick: () -> Unit,
) {
    PorcelainCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (iconBg != null && iconTint != null) {
                Box(
                    modifier = Modifier.size(48.dp)
                        .background(iconBg, RoundedCornerShape(RadiusControl))
                        .border(1.dp, BorderTintedSubtle, RoundedCornerShape(RadiusControl)),
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp)) }
            } else {
                MissingPhotoPlaceholder(icon = icon, size = 48.dp, iconSize = 22.dp)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Icon(Icons.Outlined.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
        }
    }
}

@Composable
private fun AssistantClearMemoryDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(RadiusDialog),
        containerColor = BgSurface,
        title = { Text("清空对话记忆", style = MaterialTheme.typography.titleMedium, color = TextPrimary) },
        text = { Text("将清除当前设备近 7 天的助手对话记录，已创建的聚会不受影响。", style = MaterialTheme.typography.bodyMedium, color = TextSecondary) },
        confirmButton = { PrimaryActionButton(text = "确认清空", onClick = onConfirm) },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("取消", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            }
        },
    )
}
