package com.gatherpoint.mvp.feature.assistant

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.network.AiCommuteCardEventData
import com.gatherpoint.mvp.core.network.AiSessionDraftCard
import com.gatherpoint.mvp.core.network.AiStreamEvent
import com.gatherpoint.mvp.core.network.AiWeatherCardEventData
import com.gatherpoint.mvp.core.network.BatchParticipantsRequest
import com.gatherpoint.mvp.core.network.CreateSessionRequest
import com.gatherpoint.mvp.core.network.EphemeralImageEncoder
import com.gatherpoint.mvp.core.network.GeoSearchRequest
import com.gatherpoint.mvp.core.network.HardAvoidTag
import com.gatherpoint.mvp.core.network.ParticipantDraft
import com.gatherpoint.mvp.core.network.ParticipantSource
import com.gatherpoint.mvp.core.network.ParticipantUpsertRequest
import com.gatherpoint.mvp.core.network.PoiDetail
import com.gatherpoint.mvp.core.network.SessionMode
import com.gatherpoint.mvp.core.network.SseHttpException
import com.gatherpoint.mvp.core.network.TimeSlot
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.core.network.UpdateSessionRequest
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BorderTintedSubtle
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.DangerBg
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.GpSegmentedSwitch
import com.gatherpoint.mvp.core.ui.HeroActionButton
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.MapNavigationHelper
import com.gatherpoint.mvp.core.ui.MissingPhotoPlaceholder
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.OrganizerAutoJoinResult
import com.gatherpoint.mvp.core.ui.OrganizerProfileStore
import com.gatherpoint.mvp.core.ui.QuickPlacesStore
import com.gatherpoint.mvp.core.ui.isOrganizerInParticipants
import com.gatherpoint.mvp.core.ui.resolveOrganizerOriginForCity
import com.gatherpoint.mvp.core.ui.tryAutoJoinOrganizer
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.RadiusCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusDialog
import com.gatherpoint.mvp.core.ui.RadiusSheet
import com.gatherpoint.mvp.core.ui.RadiusTag
import com.gatherpoint.mvp.core.ui.ReceiptDashedDivider
import com.gatherpoint.mvp.core.ui.SafeBg
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.createCameraCaptureTarget
import com.gatherpoint.mvp.core.ui.decodeDownsampledPreviewBitmap
import com.gatherpoint.mvp.core.ui.encodeCapturedPhotoAndPurge
import com.gatherpoint.mvp.core.ui.purgeTempFile
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.max

private const val ASSISTANT_PREFS_NAME = "gatherpoint_assistant_prefs"
private const val KEY_THREAD_ID = "thread_id"
private const val KEY_THREAD_HISTORY_JSON = "thread_history_index_json"

private data class LiveCheckStep(
    val stepId: String,
    val label: String,
    val status: String, // "running" | "ok" | "degraded" | "error"
    val durationMs: Int? = null,
    val summary: String? = null,
)

private data class ChatBubbleState(
    val localId: String,
    val role: String, // "user" | "assistant"
    val content: String,
    val hasImage: Boolean = false,
    val steps: List<LiveCheckStep> = emptyList(),
    val stepCount: Int = 0,
    val stepsExpanded: Boolean = false,
    val isStreaming: Boolean = false,
    val poiCards: List<PoiDetail> = emptyList(),
    val weatherCard: AiWeatherCardEventData? = null,
    val commuteCard: AiCommuteCardEventData? = null,
    val sessionDraft: AiSessionDraftCard? = null,
    val confirmedSessionId: String? = null,
    val degradationNote: String? = null,
    val errorText: String? = null,
    val retryPrompt: String? = null,
    val retryImageBytes: ByteArray? = null,
    val createdAt: String = "",
)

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgCanvas),
    ) {
        // 2-way top segmented control: 生活对话 | 拍菜单
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
        ) {
            GpSegmentedSwitch(
                options = listOf("生活对话", "拍菜单"),
                selectedIndex = selectedSubTab,
                onSelect = { selectedSubTab = it },
                compact = false,
            )
        }

        when (selectedSubTab) {
            0 -> LifeChatSubTab(
                container = container,
                prefillPrompt = prefillPrompt,
                onPrefillPromptConsumed = onPrefillPromptConsumed,
                onSwitchToMenuScanner = { selectedSubTab = 1 },
                onJumpToPartySession = onJumpToPartySession,
            )
            else -> MenuScannerTab(container = container)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
    val prefs = remember(context) {
        context.getSharedPreferences(ASSISTANT_PREFS_NAME, Context.MODE_PRIVATE)
    }

    val lastCity by container.lastCity.collectAsState()
    val lastKnownLocation by container.lastKnownLocation.collectAsState()
    val localSessions by container.dao.observeLocalSessions().collectAsState(initial = emptyList())
    val merchantPrefs by container.dao.observeMerchantPreferences().collectAsState(initial = emptyList())
    val wishlistPoiIds = remember(merchantPrefs) {
        merchantPrefs
            .filter { it.verdict.equals("WISHLIST", ignoreCase = true) }
            .map { it.poiId }
            .toSet()
    }

    // Explicit linked session (default null / unlinked — never implicitly bind activeSessionId)
    var linkedSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    val linkedSession = remember(localSessions, linkedSessionId) {
        linkedSessionId?.let { id -> localSessions.firstOrNull { it.sessionId == id } }
    }

    var threadId by remember { mutableStateOf(prefs.getString(KEY_THREAD_ID, null)) }
    var threadHistory by remember {
        mutableStateOf(decodeThreadHistoryIndex(prefs.getString(KEY_THREAD_HISTORY_JSON, null)))
    }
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

    fun saveThreadId(newId: String?) {
        threadId = newId
        prefs.edit().apply {
            if (newId.isNullOrBlank()) remove(KEY_THREAD_ID) else putString(KEY_THREAD_ID, newId)
        }.apply()
    }

    fun persistThreadHistory(updated: List<AssistantThreadRecord>) {
        threadHistory = updated
        prefs.edit().putString(KEY_THREAD_HISTORY_JSON, encodeThreadHistoryIndex(updated)).apply()
    }

    fun recordThreadInIndex(targetId: String, titleHint: String) {
        if (targetId.isBlank()) return
        val nowIso = OffsetDateTime.now(ZoneId.of("Asia/Shanghai")).toString()
        val updated = upsertThreadHistoryIndex(
            existing = threadHistory,
            record = AssistantThreadRecord(
                threadId = targetId,
                title = formatDraftPromptTitle(titleHint),
                city = lastCity,
                updatedAt = nowIso,
            ),
        )
        persistThreadHistory(updated)
    }

    fun clearAttachment() {
        attachedImageBytes = null
        attachedImageBitmap = null
    }

    fun releaseAllRetryImages() {
        for (i in messages.indices) {
            if (messages[i].retryImageBytes != null) {
                messages[i] = messages[i].copy(retryImageBytes = null)
            }
        }
    }

    fun decodePreviewInMemory(bytes: ByteArray): ImageBitmap? = decodeDownsampledPreviewBitmap(bytes)

    fun updateMessage(localId: String, transform: (ChatBubbleState) -> ChatBubbleState) {
        val idx = messages.indexOfFirst { it.localId == localId }
        if (idx >= 0) {
            messages[idx] = transform(messages[idx])
        }
    }

    fun startNewConversation() {
        activeStreamJob?.cancel()
        isStreaming = false
        releaseAllRetryImages()
        saveThreadId(null)
        messages.clear()
        clearAttachment()
        historyNotice = "已开启新对话"
    }

    fun loadThreadHistory(
        showEmptyFeedback: Boolean,
        targetThreadIdOverride: String? = null,
    ) {
        val targetThreadId = (targetThreadIdOverride ?: threadId)?.takeIf { it.isNotBlank() }
        if (targetThreadId == null) {
            if (showEmptyFeedback) {
                historyNotice = "暂无 7 天内对话记录"
            }
            return
        }
        if (targetThreadIdOverride != null && targetThreadIdOverride != threadId) {
            activeStreamJob?.cancel()
            isStreaming = false
            releaseAllRetryImages()
            saveThreadId(targetThreadId)
        }
        scope.launch {
            isLoadingHistory = true
            historyNotice = null
            runCatching {
                val deviceId = container.getOrEnsureDeviceId()
                container.api.getAssistantThread(targetThreadId, deviceId)
            }.onSuccess { resp ->
                messages.clear()
                resp.messages.forEach { item ->
                    val mappedSteps = item.steps.mapIndexed { idx, step ->
                        LiveCheckStep(
                            stepId = "hist_${idx}_${step.toolName}",
                            label = step.label,
                            status = step.status,
                            durationMs = step.durationMs,
                            summary = step.summary.takeIf { it.isNotBlank() },
                        )
                    }
                    messages.add(
                        ChatBubbleState(
                            localId = item.messageId.ifBlank { UUID.randomUUID().toString() },
                            role = item.role,
                            content = item.content,
                            hasImage = item.hasImage,
                            steps = mappedSteps,
                            stepCount = max(item.stepCount, mappedSteps.size),
                            stepsExpanded = false,
                            poiCards = item.poiCards,
                            weatherCard = item.weatherCard,
                            commuteCard = item.commuteCard,
                            sessionDraft = item.sessionDraft,
                            createdAt = item.createdAt,
                        ),
                    )
                }
                val firstUserTitle = resp.messages.firstOrNull { it.role == "user" }?.content.orEmpty()
                if (firstUserTitle.isNotBlank() || threadHistory.none { it.threadId == targetThreadId }) {
                    recordThreadInIndex(targetThreadId, firstUserTitle)
                }
                if (messages.isEmpty() && showEmptyFeedback) {
                    historyNotice = "暂无 7 天内对话记录"
                } else if (showEmptyFeedback) {
                    historyNotice = "已载入对话（${messages.size} 条）"
                }
            }.onFailure { err ->
                if (err is HttpException && err.code() == 404) {
                    persistThreadHistory(removeThreadFromIndex(threadHistory, targetThreadId))
                    if (threadId == targetThreadId) {
                        saveThreadId(null)
                        messages.clear()
                    }
                    if (showEmptyFeedback) {
                        historyNotice = "该对话已过期或不存在"
                    }
                } else if (showEmptyFeedback) {
                    historyNotice = friendlyErrorMessage(err)
                }
            }
            isLoadingHistory = false
        }
    }

    fun deleteThreadById(targetThreadId: String) {
        if (targetThreadId == threadId) {
            activeStreamJob?.cancel()
            isStreaming = false
            releaseAllRetryImages()
        }
        scope.launch {
            runCatching {
                val deviceId = container.getOrEnsureDeviceId()
                container.api.deleteAssistantThread(targetThreadId, deviceId)
            }
            persistThreadHistory(removeThreadFromIndex(threadHistory, targetThreadId))
            if (targetThreadId == threadId) {
                saveThreadId(null)
                messages.clear()
                clearAttachment()
                historyNotice = "已删除当前对话"
            } else {
                historyNotice = "已删除一条历史对话"
            }
        }
    }

    fun clearThreadMemory() {
        val targetThreadId = threadId
        if (!targetThreadId.isNullOrBlank()) {
            deleteThreadById(targetThreadId)
        } else {
            activeStreamJob?.cancel()
            isStreaming = false
            releaseAllRetryImages()
            messages.clear()
            clearAttachment()
            historyNotice = "已清空对话记忆"
        }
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
            messages.add(
                ChatBubbleState(
                    localId = "u_${UUID.randomUUID()}",
                    role = "user",
                    content = finalPrompt,
                    hasImage = imageBytes != null,
                ),
            )
        } else {
            messages.removeAll { it.localId == replaceErrorLocalId }
        }

        val assistantId = "a_${UUID.randomUUID()}"
        messages.add(
            ChatBubbleState(
                localId = assistantId,
                role = "assistant",
                content = "",
                hasImage = imageBytes != null,
                isStreaming = true,
                retryPrompt = finalPrompt,
                retryImageBytes = imageBytes,
            ),
        )
        historyNotice = null
        isStreaming = true

        activeStreamJob = scope.launch {
            val deviceId = container.getOrEnsureDeviceId()
            val requestLinkedSessionId = linkedSessionId
            val organizerToken = requestLinkedSessionId?.let { sid ->
                linkedSession?.organizerToken ?: withContext(Dispatchers.IO) {
                    container.dao.getLocalSession(sid)?.organizerToken
                }
            }
            val effectiveChatCity = linkedSession?.city?.trim()?.takeIf { it.isNotEmpty() } ?: lastCity
            val sameCityGps = resolveChatGpsForCity(effectiveChatCity, lastKnownLocation)
            val threadTitleHint = messages.firstOrNull { it.role == "user" }?.content
                ?.takeIf { it.isNotBlank() }
                ?: finalPrompt

            var receivedTerminal = false
            container.sseClient.streamChat(
                deviceId = deviceId,
                message = finalPrompt,
                organizerToken = organizerToken,
                threadId = threadId,
                city = effectiveChatCity,
                currentGcj02Lat = sameCityGps?.first,
                currentGcj02Lng = sameCityGps?.second,
                sessionId = if (organizerToken != null) requestLinkedSessionId else null,
                imageJpegBytes = imageBytes,
            ).catch { err ->
                receivedTerminal = true
                val messageText = if (
                    err is SseHttpException &&
                    (err.statusCode == 401 || err.statusCode == 404) &&
                    requestLinkedSessionId != null
                ) {
                    linkedSessionId = null
                    val notice = "原关联聚会已失效，已自动取消关联，可直接重发"
                    Toast.makeText(context, notice, Toast.LENGTH_LONG).show()
                    notice
                } else {
                    friendlyErrorMessage(err)
                }
                updateMessage(assistantId) { current ->
                    current.copy(
                        isStreaming = false,
                        errorText = messageText,
                    )
                }
            }.collect { rawEvent ->
                val typed = rawEvent.toTypedEventOrNull() ?: return@collect
                when (typed) {
                    is AiStreamEvent.Meta -> {
                        saveThreadId(typed.data.threadId)
                        recordThreadInIndex(typed.data.threadId, threadTitleHint)
                    }

                    is AiStreamEvent.StepStart -> {
                        updateMessage(assistantId) { current ->
                            val updated = current.steps.toMutableList()
                            val existingIdx = updated.indexOfFirst { it.stepId == typed.data.stepId }
                            val item = LiveCheckStep(
                                stepId = typed.data.stepId,
                                label = typed.data.label,
                                status = "running",
                            )
                            if (existingIdx >= 0) updated[existingIdx] = item else updated.add(item)
                            current.copy(
                                steps = updated,
                                stepCount = max(current.stepCount, updated.size),
                            )
                        }
                    }

                    is AiStreamEvent.StepDone -> {
                        updateMessage(assistantId) { current ->
                            val updated = current.steps.toMutableList()
                            val existingIdx = updated.indexOfFirst { it.stepId == typed.data.stepId }
                            val item = LiveCheckStep(
                                stepId = typed.data.stepId,
                                label = typed.data.label,
                                status = typed.data.status,
                                durationMs = typed.data.durationMs,
                                summary = typed.data.summary,
                            )
                            if (existingIdx >= 0) updated[existingIdx] = item else updated.add(item)
                            current.copy(
                                steps = updated,
                                stepCount = max(current.stepCount, updated.size),
                            )
                        }
                    }

                    is AiStreamEvent.TextDelta -> {
                        updateMessage(assistantId) { current ->
                            current.copy(content = current.content + typed.data.delta)
                        }
                    }

                    is AiStreamEvent.PoiCards -> {
                        updateMessage(assistantId) { current ->
                            current.copy(poiCards = typed.data.items)
                        }
                    }

                    is AiStreamEvent.WeatherCard -> {
                        updateMessage(assistantId) { current ->
                            current.copy(weatherCard = typed.data)
                        }
                    }

                    is AiStreamEvent.CommuteCard -> {
                        updateMessage(assistantId) { current ->
                            current.copy(commuteCard = typed.data)
                        }
                    }

                    is AiStreamEvent.SessionDraft -> {
                        // Strict Human-in-the-Loop: ONLY display draft card; NEVER auto-create!
                        updateMessage(assistantId) { current ->
                            current.copy(sessionDraft = typed.data)
                        }
                    }

                    is AiStreamEvent.Degradation -> {
                        updateMessage(assistantId) { current ->
                            val note = typed.data.message.ifBlank {
                                "部分实时信息暂不可用，已用现有结果整理"
                            }
                            current.copy(degradationNote = note)
                        }
                    }

                    is AiStreamEvent.Done -> {
                        receivedTerminal = true
                        saveThreadId(typed.data.threadId)
                        recordThreadInIndex(typed.data.threadId, threadTitleHint)
                        updateMessage(assistantId) { current ->
                            current.copy(
                                isStreaming = false,
                                stepCount = max(typed.data.stepCount, current.steps.size),
                                stepsExpanded = false,
                                retryImageBytes = null, // Release in-memory image after success
                            )
                        }
                    }

                    is AiStreamEvent.Error -> {
                        receivedTerminal = true
                        updateMessage(assistantId) { current ->
                            current.copy(
                                isStreaming = false,
                                errorText = typed.data.message.ifBlank { "回答中断，请重试" },
                            )
                        }
                    }

                    is AiStreamEvent.Unknown -> Unit
                }
            }

            if (!receivedTerminal) {
                updateMessage(assistantId) { current ->
                    current.copy(
                        isStreaming = false,
                        stepsExpanded = false,
                        retryImageBytes = if (current.content.isBlank() && current.errorText == null) {
                            current.retryImageBytes
                        } else {
                            null
                        },
                        errorText = if (current.content.isBlank() && current.errorText == null) {
                            "连接提前结束，请重试"
                        } else {
                            current.errorText
                        },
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
                val resolvedCity = draft.city.trim().ifBlank { lastCity }
                val resolvedSlot = draft.timeSlot ?: TimeSlot.DINNER
                val resolvedMode = draft.mode ?: SessionMode.COMBO
                val resolvedTime = normalizeTargetTimeWithOffset(draft.targetTime, resolvedSlot)
                val resolvedTitle = draft.title.trim().ifBlank { "朋友小聚" }

                val existingLocal = if (
                    isUpdateDraft(draft) && !draft.targetSessionId.isNullOrBlank()
                ) {
                    withContext(Dispatchers.IO) {
                        container.dao.getLocalSession(draft.targetSessionId)
                    }
                } else {
                    null
                }

                val isActualUpdate = existingLocal != null
                val sessionId: String
                val organizerToken: String
                val validParticipants = resolvedParticipants.filter(::hasValidOriginCoords)
                val finalSkippedCount = (draft.participants.size - validParticipants.size).coerceAtLeast(skippedCount)
                val source = if (fromImage) ParticipantSource.CHAT_IMAGE_AI else ParticipantSource.CHAT_AI
                val incomingRequests = validParticipants.map { p ->
                    ParticipantUpsertRequest(
                        nickname = p.nickname.trim().ifBlank { "朋友" },
                        originName = (p.originName ?: p.originText).orEmpty().ifBlank { "待确认出发地" },
                        originGcj02Lat = p.originGcj02Lat!!,
                        originGcj02Lng = p.originGcj02Lng!!,
                        travelMode = p.travelMode,
                        budgetMax = p.budgetMax ?: 150,
                        hardAvoidTags = p.hardAvoidTags,
                        preferCategories = p.preferCategories,
                        isActive = true,
                        source = source,
                    )
                }

                val toastMessage: String

                if (existingLocal != null) {
                    sessionId = existingLocal.sessionId
                    organizerToken = existingLocal.organizerToken

                    // Refresh latest server member list first to avoid stale overwrites or exceeding 8.
                    val latestDetail = container.api.getSessionDetail(
                        sessionId = existingLocal.sessionId,
                        organizerToken = existingLocal.organizerToken,
                    )
                    val mergePlan = if (incomingRequests.isNotEmpty()) {
                        planDraftParticipantUpdate(
                            existing = latestDetail.participants,
                            incoming = incomingRequests,
                            myNickname = existingLocal.myNickname,
                            mode = mergeMode,
                        )
                    } else {
                        null
                    }
                    if (mergePlan != null && mergePlan.hasOverflow) {
                        throw IllegalStateException(
                            "合并后将达到 ${mergePlan.projectedTotalCount} 人，超过 8 人上限，请先精简名单",
                        )
                    }

                    val updated = container.api.updateSession(
                        sessionId = existingLocal.sessionId,
                        organizerToken = existingLocal.organizerToken,
                        request = UpdateSessionRequest(
                            title = resolvedTitle,
                            city = resolvedCity,
                            targetTime = resolvedTime,
                            timeSlot = resolvedSlot,
                            mode = resolvedMode,
                        ),
                    )
                    val nowIso = OffsetDateTime.now(ZoneId.of("Asia/Shanghai")).toString()
                    withContext(Dispatchers.IO) {
                        container.dao.upsertLocalSession(
                            existingLocal.copy(
                                title = updated.session.title,
                                city = updated.session.city,
                                targetTime = updated.session.targetTime,
                                timeSlot = updated.session.timeSlot.name,
                                mode = updated.session.mode.name,
                                status = updated.session.status.name,
                                lastOpenedAt = nowIso,
                                updatedAt = nowIso,
                                myNickname = mergePlan?.preservedOrganizerNickname ?: existingLocal.myNickname,
                                expectedParticipants = updated.session.expectedParticipants,
                            ),
                        )
                    }

                    if (mergePlan != null) {
                        // Never call replaceExisting=true; protect WEB_FORM idempotency keys & 8/8 self-edit.
                        for (toDelete in mergePlan.toDelete) {
                            container.api.deleteParticipant(
                                sessionId = sessionId,
                                participantId = toDelete.id,
                                organizerToken = organizerToken,
                            )
                        }
                        for (patchOp in mergePlan.toPatch) {
                            container.api.updateParticipant(
                                sessionId = sessionId,
                                participantId = patchOp.participantId,
                                organizerToken = organizerToken,
                                request = patchOp.request,
                            )
                        }
                        if (mergePlan.toAdd.isNotEmpty()) {
                            container.api.batchAddParticipants(
                                sessionId = sessionId,
                                organizerToken = organizerToken,
                                request = BatchParticipantsRequest(
                                    replaceExisting = false,
                                    participants = mergePlan.toAdd,
                                ),
                            )
                        }
                        toastMessage = formatDraftMergeResultToast(
                            plan = mergePlan,
                            skippedCount = finalSkippedCount,
                        )
                    } else {
                        toastMessage = formatDraftConfirmedToast(
                            isUpdate = true,
                            addedCount = 0,
                            skippedCount = finalSkippedCount,
                        )
                    }
                } else {
                    val created = container.api.createSession(
                        CreateSessionRequest(
                            title = resolvedTitle,
                            city = resolvedCity,
                            targetTime = resolvedTime,
                            timeSlot = resolvedSlot,
                            mode = resolvedMode,
                        ),
                    )
                    sessionId = created.session.sessionId
                    organizerToken = created.organizerToken
                    val nowIso = OffsetDateTime.now(ZoneId.of("Asia/Shanghai")).toString()
                    withContext(Dispatchers.IO) {
                        container.dao.upsertLocalSession(
                            LocalSessionEntity(
                                sessionId = created.session.sessionId,
                                shareCode = created.session.shareCode,
                                joinUrl = container.resolveReachableUrl(created.session.joinUrl),
                                organizerToken = created.organizerToken,
                                title = created.session.title,
                                city = created.session.city,
                                targetTime = created.session.targetTime,
                                timeSlot = created.session.timeSlot.name,
                                mode = created.session.mode.name,
                                status = created.session.status.name,
                                lastOpenedAt = nowIso,
                                createdAt = created.session.createdAt,
                                updatedAt = created.session.updatedAt,
                                expectedParticipants = created.session.expectedParticipants,
                            ),
                        )
                    }

                    var addedCount = 0
                    if (incomingRequests.isNotEmpty()) {
                        val batchResp = container.api.batchAddParticipants(
                            sessionId = sessionId,
                            organizerToken = organizerToken,
                            request = BatchParticipantsRequest(
                                replaceExisting = false,
                                participants = incomingRequests,
                            ),
                        )
                        addedCount = incomingRequests.size
                        val profile = OrganizerProfileStore(context).loadProfile()
                        if (!isOrganizerInParticipants(batchResp.participants, profile.nickname)) {
                            val pinnedPlaces = QuickPlacesStore(context).loadPinnedPlaces()
                            val origin = resolveOrganizerOriginForCity(
                                targetCity = resolvedCity,
                                lastKnownLocation = container.lastKnownLocation.value,
                                profile = profile,
                                pinnedQuickPlaces = pinnedPlaces,
                            )
                            tryAutoJoinOrganizer(
                                container = container,
                                sessionId = sessionId,
                                organizerToken = organizerToken,
                                profile = profile,
                                origin = origin,
                                existingParticipants = batchResp.participants,
                            )
                        }
                    } else {
                        val profile = OrganizerProfileStore(context).loadProfile()
                        val pinnedPlaces = QuickPlacesStore(context).loadPinnedPlaces()
                        val origin = resolveOrganizerOriginForCity(
                            targetCity = resolvedCity,
                            lastKnownLocation = container.lastKnownLocation.value,
                            profile = profile,
                            pinnedQuickPlaces = pinnedPlaces,
                        )
                        tryAutoJoinOrganizer(
                            container = container,
                            sessionId = sessionId,
                            organizerToken = organizerToken,
                            profile = profile,
                            origin = origin,
                        )
                    }
                    toastMessage = formatDraftConfirmedToast(
                        isUpdate = false,
                        addedCount = addedCount,
                        skippedCount = finalSkippedCount,
                    )
                }

                container.setActiveSession(sessionId)
                sessionId to toastMessage
            }.onSuccess { (sessionId, toastMessage) ->
                pendingOriginConfirm = null
                updateMessage(localMsgId) { it.copy(confirmedSessionId = sessionId) }
                Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
                onJumpToPartySession(sessionId)
            }.onFailure { err ->
                Toast.makeText(context, friendlyErrorMessage(err), Toast.LENGTH_LONG).show()
            }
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
        val hasMissingCoords = draft.participants.any { !hasValidOriginCoords(it) }
        if (hasMissingCoords) {
            pendingOriginFromImage = fromImage
            pendingOriginMergeMode = mergeMode
            pendingOriginConfirm = localMsgId to draft
            return
        }
        executeConfirmSessionDraft(
            localMsgId = localMsgId,
            draft = draft,
            fromImage = fromImage,
            resolvedParticipants = draft.participants,
            skippedCount = 0,
            mergeMode = mergeMode,
        )
    }

    fun startPartyFromPoi(poi: PoiDetail) {
        if (busyPoiId != null) return
        busyPoiId = poi.poiId
        scope.launch {
            runCatching {
                val targetTime = normalizeTargetTimeWithOffset(null, TimeSlot.DINNER)
                val created = container.api.createSession(
                    CreateSessionRequest(
                        title = "去 ${poi.name.take(16)}",
                        city = lastCity,
                        targetTime = targetTime,
                        timeSlot = TimeSlot.DINNER,
                        mode = SessionMode.COMBO,
                    ),
                )
                val nowIso = OffsetDateTime.now(ZoneId.of("Asia/Shanghai")).toString()
                withContext(Dispatchers.IO) {
                    container.dao.upsertLocalSession(
                        LocalSessionEntity(
                            sessionId = created.session.sessionId,
                            shareCode = created.session.shareCode,
                            joinUrl = container.resolveReachableUrl(created.session.joinUrl),
                            organizerToken = created.organizerToken,
                            title = created.session.title,
                            city = created.session.city,
                            targetTime = created.session.targetTime,
                            timeSlot = created.session.timeSlot.name,
                            mode = created.session.mode.name,
                            status = created.session.status.name,
                            lastOpenedAt = nowIso,
                            createdAt = created.session.createdAt,
                            updatedAt = created.session.updatedAt,
                        ),
                    )
                }
                val profile = OrganizerProfileStore(context).loadProfile()
                val pinnedPlaces = QuickPlacesStore(context).loadPinnedPlaces()
                val origin = resolveOrganizerOriginForCity(
                    targetCity = created.session.city,
                    lastKnownLocation = container.lastKnownLocation.value,
                    profile = profile,
                    pinnedQuickPlaces = pinnedPlaces,
                )
                val joinResult = tryAutoJoinOrganizer(
                    container = container,
                    sessionId = created.session.sessionId,
                    organizerToken = created.organizerToken,
                    profile = profile,
                    origin = origin,
                )
                container.setActiveSession(created.session.sessionId)
                created.session.sessionId to joinResult
            }.onSuccess { (sessionId, joinResult) ->
                val message = if (joinResult is OrganizerAutoJoinResult.Failed) {
                    "已发起聚会，请在大厅点击「把我加入名单」补填"
                } else {
                    "已发起聚会，正在打开"
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                onJumpToPartySession(sessionId)
            }.onFailure { err ->
                Toast.makeText(context, friendlyErrorMessage(err), Toast.LENGTH_LONG).show()
            }
            busyPoiId = null
        }
    }

    // Load 7-day history silently on first mount if a saved threadId exists
    LaunchedEffect(Unit) {
        if (messages.isEmpty() && !threadId.isNullOrBlank()) {
            loadThreadHistory(showEmptyFeedback = false)
        }
    }

    // Auto-scroll smoothly when new messages arrive
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    // System camera capture -> pure in-memory compression with immediate temp file purge
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val file = pendingCameraFilePath?.let(::File)
        val uri = pendingCameraUriString?.let(Uri::parse)
        pendingCameraFilePath = null
        pendingCameraUriString = null

        if (!success || file == null || uri == null) {
            purgeTempFile(file)
            return@rememberLauncherForActivityResult
        }

        scope.launch {
            isEncodingImage = true
            runCatching {
                encodeCapturedPhotoAndPurge(context, file, uri)
            }.onSuccess { bytes ->
                attachedImageBytes = bytes
                attachedImageBitmap = withContext(Dispatchers.Default) {
                    decodePreviewInMemory(bytes)
                }
                historyNotice = null
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    err.message?.takeIf { it.isNotBlank() } ?: "照片读取失败，请重试",
                    Toast.LENGTH_SHORT,
                ).show()
            }
            isEncodingImage = false
        }
    }

    fun launchCameraCapture() {
        val (file, uri) = try {
            createCameraCaptureTarget(context)
        } catch (_: Exception) {
            Toast.makeText(context, "暂时无法准备拍照，请改从相册选图", Toast.LENGTH_SHORT).show()
            return
        }
        pendingCameraFilePath = file.absolutePath
        pendingCameraUriString = uri.toString()
        try {
            takePictureLauncher.launch(uri)
        } catch (_: ActivityNotFoundException) {
            pendingCameraFilePath = null
            pendingCameraUriString = null
            purgeTempFile(file)
            Toast.makeText(context, "未找到系统相机，请改从相册选图", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            pendingCameraFilePath = null
            pendingCameraUriString = null
            purgeTempFile(file)
            Toast.makeText(context, "无法打开相机，请改从相册选图", Toast.LENGTH_SHORT).show()
        }
    }

    // System photo picker -> pure in-memory compression (zero disk writes)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val shouldAutoSendScreenshot = pendingScreenshotAutoSend
        pendingScreenshotAutoSend = false
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isEncodingImage = true
            runCatching {
                withContext(Dispatchers.IO) {
                    EphemeralImageEncoder.encodeUriToJpegBytes(context.contentResolver, uri)
                }
            }.onSuccess { bytes ->
                if (shouldAutoSendScreenshot) {
                    isEncodingImage = false
                    sendChatMessage(
                        promptOverride = "帮我识别这张群聊截图并生成聚会提议",
                        imageBytesOverride = bytes,
                    )
                } else {
                    attachedImageBytes = bytes
                    attachedImageBitmap = withContext(Dispatchers.Default) {
                        decodePreviewInMemory(bytes)
                    }
                    historyNotice = null
                }
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    err.message?.takeIf { it.isNotBlank() } ?: "图片读取失败，请换一张",
                    Toast.LENGTH_SHORT,
                ).show()
            }
            isEncodingImage = false
        }
    }

    // Android native system speech recognizer (zero paid voice service)
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val recognized = matches?.firstOrNull()?.trim().orEmpty()
            if (recognized.isNotEmpty()) {
                inputText = if (inputText.isBlank()) recognized else "$inputText $recognized"
            }
        }
    }

    fun launchSystemSpeech() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.CHINA.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "说出你的问题")
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "未检测到系统语音输入服务，请直接打字", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(context, "当前设备暂不支持语音输入", Toast.LENGTH_SHORT).show()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact utility strip: city + explicit linked session pill + new thread / history / delete
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = lastCity,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    maxLines = 1,
                )

                val currentLinked = linkedSession
                if (currentLinked != null) {
                    Surface(
                        shape = RoundedCornerShape(RadiusTag),
                        color = BrandTint,
                        border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(RadiusTag))
                            .clickable(role = Role.Button) { showLinkSessionSheet = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = "已关联：${currentLinked.title.take(8)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = BrandPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "取消关联聚会",
                                tint = BrandPrimary,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(RoundedCornerShape(RadiusTag))
                                    .clickable(role = Role.Button) {
                                        linkedSessionId = null
                                        historyNotice = "已取消关联聚会"
                                    }
                                    .padding(1.dp),
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(RadiusControl),
                        color = BgSurface,
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier
                            .clip(RoundedCornerShape(RadiusControl))
                            .clickable(role = Role.Button) { showLinkSessionSheet = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "关联聚会",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(RadiusControl),
                    color = BgSurface,
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier
                        .clip(RoundedCornerShape(RadiusControl))
                        .clickable(role = Role.Button) { startNewConversation() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "新对话",
                            tint = TextPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "新对话",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            maxLines = 1,
                        )
                    }
                }
                IconButton(
                    onClick = { showHistorySheet = true },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = "最近对话",
                        tint = TextSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = { showClearConfirm = true },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "清空对话记忆",
                        tint = TextSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        if (isLoadingHistory || !historyNotice.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isLoadingHistory) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 2.dp,
                        color = BrandPrimary,
                    )
                    Text(
                        text = "正在载入对话记录…",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted,
                    )
                } else {
                    Text(
                        text = historyNotice.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Conversation feed
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (messages.isEmpty()) {
                item {
                    EmptyChatCard(
                        city = lastCity,
                        onSendQuickPrompt = { prompt -> sendChatMessage(promptOverride = prompt) },
                        onPickChatScreenshot = {
                            pendingScreenshotAutoSend = true
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    )
                }
            } else {
                // Quick prompt strip stays reachable above messages
                item(key = "quick_prompts_row") {
                    QuickPromptsRow(
                        city = lastCity,
                        onSendQuickPrompt = { prompt -> sendChatMessage(promptOverride = prompt) },
                        onPickChatScreenshot = {
                            pendingScreenshotAutoSend = true
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    )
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
                        onToggleWishlistPoi = { poi ->
                            scope.launch(Dispatchers.IO) {
                                val existing = merchantPrefs.firstOrNull { it.poiId == poi.poiId }
                                if (existing?.verdict.equals("WISHLIST", ignoreCase = true)) {
                                    container.dao.deleteMerchantPreference(poi.poiId)
                                } else {
                                    container.dao.upsertMerchantPreference(
                                        MerchantPreferenceEntity(
                                            poiId = poi.poiId,
                                            poiName = poi.name,
                                            categoryGroup = poi.categoryGroup.name,
                                            verdict = "WISHLIST",
                                            updatedAt = OffsetDateTime.now().toString(),
                                            city = lastCity.ifBlank { null },
                                            address = poi.address.takeIf { it.isNotBlank() },
                                            gcj02Lat = poi.gcj02Lat,
                                            gcj02Lng = poi.gcj02Lng,
                                        ),
                                    )
                                }
                            }
                        },
                        onToggleSteps = {
                            updateMessage(msg.localId) { it.copy(stepsExpanded = !it.stepsExpanded) }
                        },
                        onNavigateCommute = { card ->
                            MapNavigationHelper.openMapNavigation(
                                context = context,
                                navUri = card.amapNavUri,
                                name = card.destName,
                                lat = card.destGcj02Lat ?: 0.0,
                                lng = card.destGcj02Lng ?: 0.0,
                            )
                        },
                        onNavigatePoi = { poi ->
                            NativeHelpers.openAmapNavigation(
                                context = context,
                                navUri = poi.amapNavUri,
                                name = poi.name,
                                lat = poi.gcj02Lat,
                                lng = poi.gcj02Lng,
                            )
                        },
                        onStartPartyFromPoi = { poi -> startPartyFromPoi(poi) },
                        onConfirmDraft = { draft, mergeMode ->
                            confirmSessionDraft(msg.localId, draft, msg.hasImage, mergeMode)
                        },
                        onOpenConfirmedSession = { sid -> onJumpToPartySession(sid) },
                        onRetry = {
                            val prompt = msg.retryPrompt ?: return@AssistantChatCard
                            sendChatMessage(
                                promptOverride = prompt,
                                imageBytesOverride = msg.retryImageBytes,
                                replaceErrorLocalId = msg.localId,
                            )
                        },
                    )
                }
            }
        }

        // Bottom composer with in-memory image preview strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgSurface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedVisibility(visible = attachedImageBytes != null || isEncodingImage) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BrandTint, RoundedCornerShape(RadiusControl))
                        .border(1.dp, BorderTintedSubtle, RoundedCornerShape(RadiusControl))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (isEncodingImage) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = BrandPrimary,
                        )
                        Text(
                            text = "正在处理图片...",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        if (attachedImageBitmap != null) {
                            Image(
                                bitmap = attachedImageBitmap!!,
                                contentDescription = "待发送图片预览",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(RadiusControl)),
                            )
                        } else {
                            MissingPhotoPlaceholder(
                                icon = Icons.Outlined.Image,
                                size = 40.dp,
                                cornerRadius = RadiusControl,
                                iconSize = 20.dp,
                            )
                        }
                        Text(
                            text = "照片仅用于本次识别，不会保存",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = ::clearAttachment,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "移除图片",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Left 42dp attachment icon opening explicit 3-way choice sheet
                Surface(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(RadiusControl))
                        .clickable(role = Role.Button) { showAttachSheet = true },
                    shape = RoundedCornerShape(RadiusControl),
                    color = BgSubtle,
                    border = BorderStroke(1.dp, BorderHairline),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
                            contentDescription = "拍照、选图或拍菜单",
                            tint = TextPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                val hasContent = inputText.isNotBlank() || attachedImageBytes != null
                GpInputField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = "问天气、找店或贴群聊",
                    singleLine = false,
                    maxLines = 3,
                    showClearButton = false,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (hasContent && !isStreaming && !isEncodingImage) {
                                sendChatMessage()
                            }
                        },
                    ),
                    modifier = Modifier.weight(1f),
                )

                if (hasContent) {
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 54.dp, minHeight = 42.dp)
                            .clip(RoundedCornerShape(RadiusControl))
                            .clickable(
                                enabled = !isStreaming && !isEncodingImage,
                                role = Role.Button,
                            ) { sendChatMessage() },
                        shape = RoundedCornerShape(RadiusControl),
                        color = if (!isStreaming && !isEncodingImage) InkPrimary else BgSubtle,
                        border = if (!isStreaming && !isEncodingImage) null else BorderStroke(1.dp, BorderHairline),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Send,
                                contentDescription = "发送",
                                tint = if (!isStreaming && !isEncodingImage) Color.White else TextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "发送",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (!isStreaming && !isEncodingImage) Color.White else TextMuted,
                            )
                        }
                    }
                } else {
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 54.dp, minHeight = 42.dp)
                            .clip(RoundedCornerShape(RadiusControl))
                            .clickable(role = Role.Button) { launchSystemSpeech() },
                        shape = RoundedCornerShape(RadiusControl),
                        color = BgSubtle,
                        border = BorderStroke(1.dp, BorderHairline),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Mic,
                                contentDescription = "语音输入",
                                tint = TextPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "语音",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                            )
                        }
                    }
                }
            }
        }
    }

    // Explicit 3-way attachment choice sheet (NEVER auto-jump pages!)
    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
            containerColor = BgCanvas,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "选择图片用途",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))

                PorcelainCard(
                    onClick = {
                        showAttachSheet = false
                        launchCameraCapture()
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(BrandTint, RoundedCornerShape(RadiusControl))
                                .border(1.dp, BorderTintedSubtle, RoundedCornerShape(RadiusControl)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = null,
                                tint = BrandPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "拍现场照片提问",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "拍门头、菜品或现场，照片仅用于本次识别，不会保存",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = TextMuted,
                        )
                    }
                }

                PorcelainCard(
                    onClick = {
                        showAttachSheet = false
                        pendingScreenshotAutoSend = false
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MissingPhotoPlaceholder(
                            icon = Icons.Outlined.Image,
                            size = 48.dp,
                            iconSize = 22.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "从相册选生活图问答",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "群聊截图、餐厅门头、菜品或出行信息",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = TextMuted,
                        )
                    }
                }

                PorcelainCard(
                    onClick = {
                        showAttachSheet = false
                        onSwitchToMenuScanner()
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(SafeBg, RoundedCornerShape(RadiusControl))
                                .border(1.dp, BorderTintedSubtle, RoundedCornerShape(RadiusControl)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CameraAlt,
                                contentDescription = null,
                                tint = SafeFg,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "切去拍实体菜单",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "按忌口自动分栏，并生成服务员大字卡",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = TextMuted,
                        )
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            shape = RoundedCornerShape(RadiusDialog),
            containerColor = BgSurface,
            title = {
                Text(
                    text = "清空对话记忆",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
            },
            text = {
                Text(
                    text = "将清除当前设备近 7 天的助手对话记录，已创建的聚会不受影响。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            },
            confirmButton = {
                PrimaryActionButton(
                    text = "确认清空",
                    onClick = {
                        showClearConfirm = false
                        clearThreadMemory()
                    },
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirm = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(
                        text = "取消",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary,
                    )
                }
            },
        )
    }

    if (showHistorySheet) {
        ThreadHistorySheet(
            records = threadHistory,
            activeThreadId = threadId,
            onSelectThread = { selectedId ->
                loadThreadHistory(showEmptyFeedback = true, targetThreadIdOverride = selectedId)
            },
            onDeleteThread = { deleteId -> deleteThreadById(deleteId) },
            onNewThread = { startNewConversation() },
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

    val pendingOrigin = pendingOriginConfirm
    if (pendingOrigin != null) {
        val (originLocalMsgId, originDraft) = pendingOrigin
        val targetCity = originDraft.city.trim().ifBlank { lastCity }
        DraftOriginConfirmSheet(
            draft = originDraft,
            resolvedCity = targetCity,
            isSubmitting = busyDraftId == originDraft.draftId,
            onSearchGeo = { city, keyword ->
                val deviceId = container.getOrEnsureDeviceId()
                container.api.searchGeoLandmarks(
                    request = GeoSearchRequest(city = city, keyword = keyword),
                    deviceId = deviceId,
                ).candidates
            },
            onConfirm = { resolvedParticipants, skippedCount ->
                executeConfirmSessionDraft(
                    localMsgId = originLocalMsgId,
                    draft = originDraft,
                    fromImage = pendingOriginFromImage,
                    resolvedParticipants = resolvedParticipants,
                    skippedCount = skippedCount,
                    mergeMode = pendingOriginMergeMode,
                )
            },
            onDismiss = { pendingOriginConfirm = null },
        )
    }
}

@Composable
private fun EmptyChatCard(
    city: String,
    onSendQuickPrompt: (String) -> Unit,
    onPickChatScreenshot: () -> Unit,
) {
    val activeCity = city.trim().ifBlank { "附近" }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PorcelainCard(
            contentPadding = PaddingValues(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MissingPhotoPlaceholder(
                    icon = Icons.Outlined.AutoAwesome,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "生活问答与聚会参谋",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "查${activeCity}天气与真实好店，或传群聊截图自动生成聚会提议。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AssistantToolGridCard(
                    icon = Icons.Outlined.Restaurant,
                    title = "今天去哪吃",
                    subtitle = "查天气与高口碑好店",
                    onClick = {
                        onSendQuickPrompt("今天在${activeCity}去哪吃？帮我查实时天气并推荐真实高口碑聚餐好店")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                AssistantToolGridCard(
                    icon = Icons.Outlined.RestaurantMenu,
                    title = "预算配菜参谋",
                    subtitle = "按人数预算给搭配",
                    onClick = {
                        onSendQuickPrompt("在${activeCity}4个人聚餐，人均120元左右，帮我给一套不踩雷的点菜搭配思路")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AssistantToolGridCard(
                    icon = Icons.Outlined.AddPhotoAlternate,
                    title = "截图发起聚会",
                    subtitle = "选微信截图出提议",
                    onClick = onPickChatScreenshot,
                    highlight = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                AssistantToolGridCard(
                    icon = Icons.Outlined.Umbrella,
                    title = "雨天室内去处",
                    subtitle = "避雨餐厅与玩乐去处",
                    onClick = {
                        onSendQuickPrompt("${activeCity}雨天适合聚会的室内去处，推荐避雨餐厅和吃完顺便玩的桌游或咖啡")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun AssistantToolGridCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 88.dp)
            .clip(RoundedCornerShape(RadiusCard))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(RadiusCard),
        color = if (highlight) BrandTint else BgSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlight) BrandPrimary.copy(alpha = 0.45f) else BorderHairline,
        ),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(RadiusControl))
                    .background(if (highlight) BgSurface else BrandTint)
                    .border(1.dp, BorderTintedSubtle, RoundedCornerShape(RadiusControl)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = BrandPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (highlight) BrandPrimary else TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun QuickPromptsRow(
    city: String,
    onSendQuickPrompt: (String) -> Unit,
    onPickChatScreenshot: () -> Unit,
) {
    val activeCity = city.trim().ifBlank { "附近" }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GpChoiceChip(
            text = "今天在${activeCity}去哪吃",
            selected = false,
            onClick = { onSendQuickPrompt("今天在${activeCity}去哪吃？帮我查实时天气并推荐真实高口碑聚餐好店") },
            unselectedContainerColor = BgSurface,
        )
        GpChoiceChip(
            text = "截图发起聚会",
            selected = true,
            onClick = onPickChatScreenshot,
        )
        GpChoiceChip(
            text = "雨天室内去处",
            selected = false,
            onClick = { onSendQuickPrompt("${activeCity}雨天适合聚会的室内去处，推荐避雨餐厅和吃完顺便玩的桌游或咖啡") },
            unselectedContainerColor = BgSurface,
        )
    }
}

@Composable
private fun UserChatBubble(msg: ChatBubbleState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Surface(
            shape = RoundedCornerShape(RadiusCard),
            color = InkPrimary,
            modifier = Modifier.widthIn(max = 260.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (msg.hasImage) {
                    WarmPill(
                        text = "已附图片",
                        tone = WarmPillTone.Brand,
                        leadingIcon = Icons.Outlined.Image,
                    )
                }
                Text(
                    text = msg.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun AssistantChatCard(
    msg: ChatBubbleState,
    busyDraftId: String?,
    busyPoiId: String?,
    wishlistPoiIds: Set<String>,
    onToggleWishlistPoi: (PoiDetail) -> Unit,
    onToggleSteps: () -> Unit,
    onNavigateCommute: (AiCommuteCardEventData) -> Unit,
    onNavigatePoi: (PoiDetail) -> Unit,
    onStartPartyFromPoi: (PoiDetail) -> Unit,
    onConfirmDraft: (AiSessionDraftCard, DraftUpdateMergeMode) -> Unit,
    onOpenConfirmedSession: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val ext = GatherPointThemeTokens.extendedColors
    val displayStepCount = max(msg.stepCount, msg.steps.size)
    val latestStep = msg.steps.lastOrNull()

    PorcelainCard(
        contentPadding = PaddingValues(14.dp),
    ) {
        // Streaming live step progress bar OR collapsed completed capsule
        if (msg.isStreaming) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BgSubtle, RoundedCornerShape(RadiusTag))
                    .border(1.dp, BorderHairline, RoundedCornerShape(RadiusTag))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = BrandPrimary,
                )
                Text(
                    text = latestStep?.label ?: "正在核查实时信息…",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (displayStepCount > 0) {
                    Text(
                        text = "$displayStepCount 项",
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        color = TextMuted,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        } else if (displayStepCount > 0) {
            Row(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(RadiusTag))
                    .background(BgSubtle)
                    .border(1.dp, BorderHairline, RoundedCornerShape(RadiusTag))
                    .clickable(enabled = msg.steps.isNotEmpty(), role = Role.Button) {
                        onToggleSteps()
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = SafeFg,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "已完成 $displayStepCount 项实时核查",
                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                    color = TextSecondary,
                )
                if (msg.steps.isNotEmpty()) {
                    Icon(
                        imageVector = if (msg.stepsExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            AnimatedVisibility(visible = msg.stepsExpanded && msg.steps.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .background(BgCanvas, RoundedCornerShape(RadiusControl))
                        .border(1.dp, BorderHairline, RoundedCornerShape(RadiusControl))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    msg.steps.forEach { step ->
                        val dotColor = when (step.status) {
                            "ok" -> SafeFg
                            "degraded" -> ext.warnFg
                            "error" -> DangerFg
                            else -> BrandPrimary
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(7.dp)
                                    .background(dotColor, CircleShape),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                )
                                if (!step.summary.isNullOrBlank()) {
                                    Text(
                                        text = step.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            step.durationMs?.let { ms ->
                                Text(
                                    text = String.format(Locale.US, "%.1fs", ms / 1000.0),
                                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                                    color = TextMuted,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Honest degradation notice
        if (!msg.degradationNote.isNullOrBlank()) {
            WarmPill(
                text = msg.degradationNote,
                tone = WarmPillTone.Warn,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Rich cards placed right below check-steps capsule and ABOVE Markdown body
        // (matches SSE order: step_done -> weather_card / commute_card -> text_delta)
        if (msg.weatherCard != null) {
            AssistantWeatherCard(card = msg.weatherCard)
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (msg.commuteCard != null) {
            AssistantCommuteCard(
                card = msg.commuteCard,
                onNavigate = { onNavigateCommute(msg.commuteCard) },
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        // AI reply body rendered with CommonMark AST + GFM tables in full (no snap-back to 3 lines)
        if (msg.content.isNotBlank()) {
            AssistantMarkdownText(markdown = msg.content.trim())
        } else if (msg.isStreaming) {
            Text(
                text = "正在整理建议…",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
            )
        }

        // Friendly inline error & retry
        if (!msg.errorText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DangerBg, RoundedCornerShape(RadiusControl))
                    .border(1.dp, BorderTintedSubtle, RoundedCornerShape(RadiusControl))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = DangerFg,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = msg.errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = DangerFg,
                    modifier = Modifier.weight(1f),
                )
                if (msg.retryPrompt != null) {
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(RadiusControl))
                            .clickable(role = Role.Button, onClick = onRetry),
                        shape = RoundedCornerShape(RadiusControl),
                        color = BgSurface,
                        border = BorderStroke(1.dp, DangerFg.copy(alpha = 0.35f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = DangerFg,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "重试",
                                style = MaterialTheme.typography.labelMedium,
                                color = DangerFg,
                            )
                        }
                    }
                }
            }
        }

        // Compact grouped real POI list (zero bloat, zero "人均待定" noise)
        if (msg.poiCards.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(RadiusCard),
                color = BgCanvas,
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    msg.poiCards.forEachIndexed { index, poi ->
                        if (index > 0) {
                            ReceiptDashedDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                        AssistantPoiRow(
                            poi = poi,
                            isCreatingParty = busyPoiId == poi.poiId,
                            isWishlisted = poi.poiId in wishlistPoiIds,
                            onToggleWishlist = { onToggleWishlistPoi(poi) },
                            onNavigate = { onNavigatePoi(poi) },
                            onStartParty = { onStartPartyFromPoi(poi) },
                        )
                    }
                }
            }
        }

        // Human-in-the-Loop session draft confirmation card
        if (msg.sessionDraft != null) {
            Spacer(modifier = Modifier.height(12.dp))
            SessionDraftConfirmCard(
                draft = msg.sessionDraft,
                confirmedSessionId = msg.confirmedSessionId,
                isSubmitting = busyDraftId == msg.sessionDraft.draftId,
                onConfirm = { mergeMode -> onConfirmDraft(msg.sessionDraft, mergeMode) },
                onOpenSession = onOpenConfirmedSession,
            )
        }
    }
}

@Composable
private fun AssistantPoiRow(
    poi: PoiDetail,
    isCreatingParty: Boolean,
    isWishlisted: Boolean,
    onToggleWishlist: () -> Unit,
    onNavigate: () -> Unit,
    onStartParty: () -> Unit,
) {
    val validCost = poi.costDisplay
        .trim()
        .takeIf { it.isNotBlank() && !it.contains("待定") && !it.contains("未知") && poi.avgCost != null }
    val addressText = poi.address.ifBlank { poi.businessArea.orEmpty() }.trim()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val photoUrl = poi.photoUrls.firstOrNull()?.takeIf { it.isNotBlank() }
            if (photoUrl != null) {
                SubcomposeAsyncImage(
                    model = photoUrl,
                    contentDescription = poi.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(RadiusControl)),
                    loading = {
                        MissingPhotoPlaceholder(
                            icon = Icons.Outlined.Restaurant,
                            size = 40.dp,
                            cornerRadius = RadiusControl,
                            iconSize = 18.dp,
                        )
                    },
                    error = {
                        MissingPhotoPlaceholder(
                            icon = Icons.Outlined.Restaurant,
                            size = 40.dp,
                            cornerRadius = RadiusControl,
                            iconSize = 18.dp,
                        )
                    },
                )
            } else {
                MissingPhotoPlaceholder(
                    icon = Icons.Outlined.Restaurant,
                    size = 40.dp,
                    cornerRadius = RadiusControl,
                    iconSize = 18.dp,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = poi.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val metaParts = buildList {
                    if (poi.rating != null) {
                        add(String.format(Locale.US, "★ %.1f", poi.rating))
                    }
                    if (validCost != null) {
                        add(validCost)
                    }
                    if (addressText.isNotBlank()) {
                        add(addressText)
                    }
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(RadiusControl),
                color = if (isWishlisted) BrandTint else BgSurface,
                border = if (isWishlisted) BorderStroke(1.dp, BrandPrimary) else BorderStroke(1.dp, BorderHairline),
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .clip(RoundedCornerShape(RadiusControl))
                    .clickable(role = Role.Button, onClick = onToggleWishlist),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (isWishlisted) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = null,
                        tint = if (isWishlisted) BrandPrimary else TextSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = if (isWishlisted) "已想去" else "存想去",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isWishlisted) BrandPrimary else TextPrimary,
                        maxLines = 1,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(RadiusControl),
                color = BgSurface,
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .clip(RoundedCornerShape(RadiusControl))
                    .clickable(role = Role.Button, onClick = onNavigate),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Navigation,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "导航",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        maxLines = 1,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(RadiusControl),
                color = BrandTint,
                border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .clip(RoundedCornerShape(RadiusControl))
                    .clickable(enabled = !isCreatingParty, role = Role.Button, onClick = onStartParty),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Groups,
                        contentDescription = null,
                        tint = BrandPrimary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = if (isCreatingParty) "发起中…" else "约这里",
                        style = MaterialTheme.typography.labelMedium,
                        color = BrandPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionDraftConfirmCard(
    draft: AiSessionDraftCard,
    confirmedSessionId: String?,
    isSubmitting: Boolean,
    onConfirm: (DraftUpdateMergeMode) -> Unit,
    onOpenSession: (String) -> Unit,
) {
    val isUpdate = isUpdateDraft(draft)
    var mergeMode by remember(draft.draftId) { mutableStateOf(DraftUpdateMergeMode.SMART_MERGE) }

    Surface(
        shape = RoundedCornerShape(RadiusCard),
        color = BrandTint,
        border = BorderStroke(1.5.dp, BrandPrimary),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WarmPill(
                    text = when {
                        confirmedSessionId != null && isUpdate -> "已更新聚会"
                        confirmedSessionId != null -> "已发起聚会"
                        isUpdate -> "更新提议"
                        else -> "聚会提议"
                    },
                    tone = if (confirmedSessionId != null) WarmPillTone.Safe else WarmPillTone.Warn,
                )
                Text(
                    text = draft.city,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
            }

            Text(
                text = draft.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WarmPill(
                    text = when (draft.mode) {
                        SessionMode.DINING_ONLY -> "只吃顿饭"
                        SessionMode.COMBO, null -> "吃完顺便玩"
                    },
                    tone = WarmPillTone.Subtle,
                )
                val timeLabel = draft.targetTime?.let {
                    NativeHelpers.formatIsoTimeShort(it).takeIf { f -> f != "--" }
                } ?: timeSlotLabel(draft.timeSlot)
                WarmPill(text = timeLabel, tone = WarmPillTone.Subtle)
            }

            if (draft.summary.isNotBlank()) {
                Text(
                    text = draft.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }

            if (isUpdate && draft.participants.isNotEmpty() && confirmedSessionId == null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GpSegmentedSwitch(
                        options = listOf("智能合并", "覆盖原名单"),
                        selectedIndex = if (mergeMode == DraftUpdateMergeMode.REPLACE_NON_WEB) 1 else 0,
                        onSelect = { idx ->
                            mergeMode = if (idx == 1) {
                                DraftUpdateMergeMode.REPLACE_NON_WEB
                            } else {
                                DraftUpdateMergeMode.SMART_MERGE
                            }
                        },
                        compact = true,
                    )
                    Text(
                        text = if (mergeMode == DraftUpdateMergeMode.SMART_MERGE) {
                            "按昵称匹配更新，默认保护已自助填表的同伴与团长标记"
                        } else {
                            "移除旧手动/群聊成员并按新名单重排，仍保护已自助填表的同伴"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }

            if (draft.participants.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "识别到 ${draft.participants.size} 位同伴",
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        color = TextPrimary,
                    )
                    draft.participants.forEach { p ->
                        DraftParticipantRow(participant = p)
                    }
                }
            }

            if (confirmedSessionId != null) {
                PrimaryActionButton(
                    text = "查看这场聚会",
                    onClick = { onOpenSession(confirmedSessionId) },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                HeroActionButton(
                    text = draftActionButtonLabel(draft, isSubmitting),
                    enabled = !isSubmitting,
                    onClick = { onConfirm(mergeMode) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun DraftParticipantRow(participant: ParticipantDraft) {
    val originDisplay = (participant.originName ?: participant.originText).orEmpty().trim()
    val missingCoords = participant.originGcj02Lat == null || participant.originGcj02Lng == null
    val metaLine = buildList {
        add(travelModeLabel(participant.travelMode))
        participant.budgetMax?.let { add("≤¥$it") }
    }.joinToString(" · ")
    val avoidText = participant.hardAvoidTags.map(::hardAvoidLabel).joinToString(" / ")

    Surface(
        shape = RoundedCornerShape(RadiusControl),
        color = BgSurface,
        border = BorderStroke(1.dp, BorderHairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = participant.nickname,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                )
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                    color = TextSecondary,
                )
            }
            if (originDisplay.isNotBlank() || missingCoords) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = originDisplay.ifBlank { "出发地待补充" },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (missingCoords) TextMuted else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (missingCoords && originDisplay.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "待补定位",
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandPrimary,
                        )
                    }
                }
            }
            if (avoidText.isNotBlank()) {
                Text(
                    text = "忌口：$avoidText",
                    style = MaterialTheme.typography.bodySmall,
                    color = DangerFg,
                )
            }
        }
    }
}

private fun normalizeTargetTimeWithOffset(raw: String?, slot: TimeSlot): String {
    if (!raw.isNullOrBlank()) {
        val parsed = runCatching { OffsetDateTime.parse(raw) }.getOrNull()
        if (parsed != null) return parsed.toString()
    }
    val zone = ZoneId.of("Asia/Shanghai")
    val now = OffsetDateTime.now(zone)
    val targetHour = when (slot) {
        TimeSlot.LUNCH -> 12
        TimeSlot.AFTERNOON_TEA -> 15
        TimeSlot.DINNER -> 18
        TimeSlot.LATE_NIGHT -> 21
    }
    val targetMinute = when (slot) {
        TimeSlot.DINNER -> 30
        else -> 0
    }
    val todayCandidate = now.withHour(targetHour).withMinute(targetMinute).withSecond(0).withNano(0)
    val target = if (todayCandidate.isAfter(now.plusMinutes(30))) {
        todayCandidate
    } else {
        todayCandidate.plusDays(1)
    }
    return target.toString()
}

private fun timeSlotLabel(slot: TimeSlot?): String = when (slot) {
    TimeSlot.LUNCH -> "午饭"
    TimeSlot.AFTERNOON_TEA -> "下午茶"
    TimeSlot.LATE_NIGHT -> "宵夜"
    TimeSlot.DINNER, null -> "晚饭"
}

private fun travelModeLabel(mode: TravelMode): String = when (mode) {
    TravelMode.TRANSIT -> "地铁公交"
    TravelMode.TAXI -> "打车"
    TravelMode.DRIVING -> "自驾"
    TravelMode.WALKING -> "步行"
}

internal fun hardAvoidLabel(tag: HardAvoidTag): String = when (tag) {
    HardAvoidTag.NO_SPICY -> "不吃辣"
    HardAvoidTag.NO_SEAFOOD -> "不吃海鲜"
    HardAvoidTag.HALAL -> "清真"
    HardAvoidTag.NO_BEEF_LAMB -> "不吃牛羊"
    HardAvoidTag.VEGETARIAN -> "素食"
    HardAvoidTag.NO_ALCOHOL -> "不喝酒"
}

private fun friendlyErrorMessage(err: Throwable): String = when (err) {
    is SseHttpException -> when (err.statusCode) {
        429 -> "提问太频繁，请稍后再试"
        503, 502, 504 -> "服务暂不可用，请稍后重试"
        else -> "请求未成功，请重试"
    }
    is HttpException -> when (err.code()) {
        429 -> "操作太频繁，请稍后再试"
        401, 403 -> "当前聚会权限已过期，请重新打开"
        404 -> "未找到相关记录"
        else -> "服务响应异常，请重试"
    }
    is IOException -> "网络连接不稳，请检查网络后重试"
    else -> err.message?.takeIf { it.isNotBlank() && it.length < 40 } ?: "暂时无法完成操作，请重试"
}
