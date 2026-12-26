package com.gatherpoint.mvp.feature.assistant

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.asImageBitmap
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
import com.gatherpoint.mvp.core.network.AiSessionDraftCard
import com.gatherpoint.mvp.core.network.AiStreamEvent
import com.gatherpoint.mvp.core.network.BatchParticipantsRequest
import com.gatherpoint.mvp.core.network.CreateSessionRequest
import com.gatherpoint.mvp.core.network.EphemeralImageEncoder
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
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.DangerBg
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.GpSegmentedSwitch
import com.gatherpoint.mvp.core.ui.MissingPhotoPlaceholder
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.SafeBg
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.createCameraCaptureTarget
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
    val textExpanded: Boolean = false,
    val isStreaming: Boolean = false,
    val poiCards: List<PoiDetail> = emptyList(),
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
                .padding(horizontal = 16.dp, vertical = 6.dp),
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
    val activeSessionId by container.activeSessionId.collectAsState()
    val merchantPrefs by container.dao.observeMerchantPreferences().collectAsState(initial = emptyList())
    val wishlistPoiIds = remember(merchantPrefs) {
        merchantPrefs
            .filter { it.verdict.equals("WISHLIST", ignoreCase = true) }
            .map { it.poiId }
            .toSet()
    }

    var threadId by remember { mutableStateOf(prefs.getString(KEY_THREAD_ID, null)) }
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

    fun clearAttachment() {
        attachedImageBytes = null
        attachedImageBitmap = null
    }

    fun decodePreviewInMemory(bytes: ByteArray): ImageBitmap? = runCatching {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()

    fun updateMessage(localId: String, transform: (ChatBubbleState) -> ChatBubbleState) {
        val idx = messages.indexOfFirst { it.localId == localId }
        if (idx >= 0) {
            messages[idx] = transform(messages[idx])
        }
    }

    fun loadThreadHistory(showEmptyFeedback: Boolean) {
        val targetThreadId = threadId?.takeIf { it.isNotBlank() }
        if (targetThreadId == null) {
            if (showEmptyFeedback) {
                historyNotice = "暂无 7 天内对话记录"
            }
            return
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
                    messages.add(
                        ChatBubbleState(
                            localId = item.messageId.ifBlank { UUID.randomUUID().toString() },
                            role = item.role,
                            content = item.content,
                            hasImage = item.hasImage,
                            stepCount = item.stepCount,
                            stepsExpanded = false,
                            textExpanded = false,
                            poiCards = item.poiCards,
                            sessionDraft = item.sessionDraft,
                            createdAt = item.createdAt,
                        ),
                    )
                }
                if (messages.isEmpty() && showEmptyFeedback) {
                    historyNotice = "暂无 7 天内对话记录"
                } else if (showEmptyFeedback) {
                    historyNotice = "已载入近 7 天对话（${messages.size} 条）"
                }
            }.onFailure { err ->
                if (err is HttpException && err.code() == 404) {
                    saveThreadId(null)
                    if (showEmptyFeedback) {
                        historyNotice = "近 7 天记录已过期或尚未开始对话"
                    }
                } else if (showEmptyFeedback) {
                    historyNotice = friendlyErrorMessage(err)
                }
            }
            isLoadingHistory = false
        }
    }

    fun clearThreadMemory() {
        activeStreamJob?.cancel()
        isStreaming = false
        scope.launch {
            val targetThreadId = threadId
            if (!targetThreadId.isNullOrBlank()) {
                runCatching {
                    val deviceId = container.getOrEnsureDeviceId()
                    container.api.deleteAssistantThread(targetThreadId, deviceId)
                }
            }
            saveThreadId(null)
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
            val organizerToken = activeSessionId?.let { sid ->
                withContext(Dispatchers.IO) {
                    container.dao.getLocalSession(sid)?.organizerToken
                }
            }

            var receivedTerminal = false
            container.sseClient.streamChat(
                deviceId = deviceId,
                message = finalPrompt,
                organizerToken = organizerToken,
                threadId = threadId,
                city = lastCity,
                sessionId = activeSessionId,
                imageJpegBytes = imageBytes,
            ).catch { err ->
                receivedTerminal = true
                updateMessage(assistantId) { current ->
                    current.copy(
                        isStreaming = false,
                        errorText = friendlyErrorMessage(err),
                    )
                }
            }.collect { rawEvent ->
                val typed = rawEvent.toTypedEventOrNull() ?: return@collect
                when (typed) {
                    is AiStreamEvent.Meta -> {
                        saveThreadId(typed.data.threadId)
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

    fun confirmSessionDraft(localMsgId: String, draft: AiSessionDraftCard, fromImage: Boolean) {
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
                    draft.actionType == "UPDATE_SESSION" && !draft.targetSessionId.isNullOrBlank()
                ) {
                    withContext(Dispatchers.IO) {
                        container.dao.getLocalSession(draft.targetSessionId)
                    }
                } else {
                    null
                }

                val sessionId: String
                val organizerToken: String

                if (existingLocal != null) {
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
                    sessionId = updated.session.sessionId
                    organizerToken = existingLocal.organizerToken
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
                            ),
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
                            ),
                        )
                    }
                }

                // Only add participants with real coordinates; report missing ones honestly
                val validParticipants = draft.participants.filter {
                    it.originGcj02Lat != null && it.originGcj02Lng != null
                }
                val skippedCount = draft.participants.size - validParticipants.size
                if (validParticipants.isNotEmpty()) {
                    val source = if (fromImage) ParticipantSource.CHAT_IMAGE_AI else ParticipantSource.CHAT_AI
                    container.api.batchAddParticipants(
                        sessionId = sessionId,
                        organizerToken = organizerToken,
                        request = BatchParticipantsRequest(
                            replaceExisting = false,
                            participants = validParticipants.map { p ->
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
                            },
                        ),
                    )
                }

                container.setActiveSession(sessionId)
                Triple(sessionId, validParticipants.size, skippedCount)
            }.onSuccess { (sessionId, addedCount, skippedCount) ->
                updateMessage(localMsgId) { it.copy(confirmedSessionId = sessionId) }
                val toastText = if (skippedCount > 0) {
                    "已创建聚会（带入 $addedCount 人，$skippedCount 人需在聚点页补出发地）"
                } else {
                    "已创建聚会并带入名单"
                }
                Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
                onJumpToPartySession(sessionId)
            }.onFailure { err ->
                Toast.makeText(context, friendlyErrorMessage(err), Toast.LENGTH_LONG).show()
            }
            busyDraftId = null
        }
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
                container.setActiveSession(created.session.sessionId)
                created.session.sessionId
            }.onSuccess { sessionId ->
                Toast.makeText(context, "已发起聚会，正在打开", Toast.LENGTH_SHORT).show()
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
        // Compact utility strip: 7-day history & clear memory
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
                )
                if (isLoadingHistory) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = BrandPrimary,
                    )
                } else if (!historyNotice.isNullOrBlank()) {
                    Text(
                        text = "· $historyNotice",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { loadThreadHistory(showEmptyFeedback = true) },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = "刷新近 7 天对话",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = { showClearConfirm = true },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "清空对话记忆",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp),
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
                        onToggleTextExpand = {
                            updateMessage(msg.localId) { it.copy(textExpanded = !it.textExpanded) }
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
                        onConfirmDraft = { draft ->
                            confirmSessionDraft(msg.localId, draft, msg.hasImage)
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
                        .background(BrandTint, RoundedCornerShape(12.dp))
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
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                        } else {
                            MissingPhotoPlaceholder(
                                icon = Icons.Rounded.Image,
                                size = 40.dp,
                                cornerRadius = 8.dp,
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
                                imageVector = Icons.Rounded.Close,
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
                // Left 48dp attachment icon opening explicit 3-way choice sheet
                Surface(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { showAttachSheet = true },
                    shape = RoundedCornerShape(12.dp),
                    color = BgSubtle,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = "拍照、选图或拍菜单",
                            tint = TextPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                val hasContent = inputText.isNotBlank() || attachedImageBytes != null
                GpInputField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = "问天气、找店或贴群聊…",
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
                            .defaultMinSize(minWidth = 60.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                enabled = !isStreaming && !isEncodingImage,
                                role = Role.Button,
                            ) { sendChatMessage() },
                        shape = RoundedCornerShape(12.dp),
                        color = if (!isStreaming && !isEncodingImage) BrandPrimary else BgSubtle,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Send,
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
                            .defaultMinSize(minWidth = 60.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) { launchSystemSpeech() },
                        shape = RoundedCornerShape(12.dp),
                        color = BgSubtle,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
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
                                .background(BrandTint, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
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
                            imageVector = Icons.Rounded.KeyboardArrowRight,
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
                            icon = Icons.Rounded.Image,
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
                            imageVector = Icons.Rounded.KeyboardArrowRight,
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
                                .background(SafeBg, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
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
                            imageVector = Icons.Rounded.KeyboardArrowRight,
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
}

@Composable
private fun EmptyChatCard(
    city: String,
    onSendQuickPrompt: (String) -> Unit,
    onPickChatScreenshot: () -> Unit,
) {
    val activeCity = city.trim().ifBlank { "附近" }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PorcelainCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MissingPhotoPlaceholder(
                    icon = Icons.Rounded.AutoAwesome,
                    size = 48.dp,
                    iconSize = 24.dp,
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
                    icon = Icons.Rounded.Restaurant,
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
                    icon = Icons.Rounded.RestaurantMenu,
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
                    icon = Icons.Rounded.AddPhotoAlternate,
                    title = "截图发起聚会",
                    subtitle = "选微信截图出提议",
                    onClick = onPickChatScreenshot,
                    highlight = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                AssistantToolGridCard(
                    icon = Icons.Rounded.Umbrella,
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
            .defaultMinSize(minHeight = 112.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (highlight) BrandTint else BgSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlight) BrandPrimary.copy(alpha = 0.35f) else Color(0xFFEAE4DA),
        ),
        shadowElevation = if (highlight) 0.dp else 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (highlight) BgSurface else BrandTint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = BrandPrimary,
                    modifier = Modifier.size(22.dp),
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
            cornerRadius = 999.dp,
        )
        GpChoiceChip(
            text = "截图发起聚会",
            selected = true,
            onClick = onPickChatScreenshot,
            cornerRadius = 999.dp,
        )
        GpChoiceChip(
            text = "雨天室内去处",
            selected = false,
            onClick = { onSendQuickPrompt("${activeCity}雨天适合聚会的室内去处，推荐避雨餐厅和吃完顺便玩的桌游或咖啡") },
            unselectedContainerColor = BgSurface,
            cornerRadius = 999.dp,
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
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 6.dp,
                bottomStart = 16.dp,
                bottomEnd = 16.dp,
            ),
            color = BrandTint,
            modifier = Modifier.fillMaxWidth(0.84f),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (msg.hasImage) {
                    WarmPill(
                        text = "已附图片",
                        tone = WarmPillTone.Brand,
                        leadingIcon = Icons.Rounded.Image,
                    )
                }
                Text(
                    text = msg.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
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
    onToggleTextExpand: () -> Unit,
    onNavigatePoi: (PoiDetail) -> Unit,
    onStartPartyFromPoi: (PoiDetail) -> Unit,
    onConfirmDraft: (AiSessionDraftCard) -> Unit,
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
                    .background(BgSubtle, RoundedCornerShape(999.dp))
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
                    .clip(RoundedCornerShape(999.dp))
                    .background(BgSubtle)
                    .clickable(enabled = msg.steps.isNotEmpty(), role = Role.Button) {
                        onToggleSteps()
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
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
                        imageVector = if (msg.stepsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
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
                        .background(BgCanvas, RoundedCornerShape(12.dp))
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

        // AI reply body: default 3-line summary + 展开详情
        if (msg.content.isNotBlank()) {
            var hasOverflow by remember(msg.content) { mutableStateOf(false) }
            val canToggle = msg.textExpanded || hasOverflow || msg.content.length > 80

            Text(
                text = msg.content.trim(),
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                maxLines = if (msg.textExpanded || msg.isStreaming) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout ->
                    if (!msg.textExpanded && layout.hasVisualOverflow) {
                        hasOverflow = true
                    }
                },
            )

            if (!msg.isStreaming && canToggle) {
                Row(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onToggleTextExpand)
                        .defaultMinSize(minHeight = 36.dp)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (msg.textExpanded) "收起详情" else "展开详情",
                        style = MaterialTheme.typography.labelMedium,
                        color = BrandPrimary,
                    )
                    Icon(
                        imageVector = if (msg.textExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = BrandPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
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
                    .background(DangerBg, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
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
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClick = onRetry),
                        shape = RoundedCornerShape(8.dp),
                        color = BgSurface,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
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
                shape = RoundedCornerShape(14.dp),
                color = BgCanvas,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    msg.poiCards.forEachIndexed { index, poi ->
                        if (index > 0) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = GatherPointThemeTokens.extendedColors.dividerSubtle,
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
                onConfirm = { onConfirmDraft(msg.sessionDraft) },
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
                        .clip(RoundedCornerShape(10.dp)),
                    loading = {
                        MissingPhotoPlaceholder(
                            icon = Icons.Rounded.Restaurant,
                            size = 40.dp,
                            cornerRadius = 10.dp,
                            iconSize = 18.dp,
                        )
                    },
                    error = {
                        MissingPhotoPlaceholder(
                            icon = Icons.Rounded.Restaurant,
                            size = 40.dp,
                            cornerRadius = 10.dp,
                            iconSize = 18.dp,
                        )
                    },
                )
            } else {
                MissingPhotoPlaceholder(
                    icon = Icons.Rounded.Restaurant,
                    size = 40.dp,
                    cornerRadius = 10.dp,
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
                shape = RoundedCornerShape(999.dp),
                color = if (isWishlisted) BrandTint else BgSurface,
                border = if (isWishlisted) BorderStroke(1.dp, BrandPrimary) else BorderStroke(0.8.dp, Color(0xFFE2DBD0)),
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(role = Role.Button, onClick = onToggleWishlist),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (isWishlisted) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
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
                shape = RoundedCornerShape(999.dp),
                color = BgSurface,
                border = BorderStroke(0.8.dp, Color(0xFFE2DBD0)),
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(role = Role.Button, onClick = onNavigate),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Navigation,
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
                shape = RoundedCornerShape(999.dp),
                color = BrandTint,
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(enabled = !isCreatingParty, role = Role.Button, onClick = onStartParty),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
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
    onConfirm: () -> Unit,
    onOpenSession: (String) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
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
                    text = if (confirmedSessionId != null) "已发起聚会" else "聚会提议",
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
                PrimaryActionButton(
                    text = if (isSubmitting) "正在发起聚会…" else "确认发起聚会",
                    enabled = !isSubmitting,
                    onClick = onConfirm,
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
        shape = RoundedCornerShape(10.dp),
        color = BgSurface,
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
