package com.gatherpoint.mvp.feature.assistant

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.network.AiCommuteCardEventData
import com.gatherpoint.mvp.core.network.AiSessionDraftCard
import com.gatherpoint.mvp.core.network.AiStreamEvent
import com.gatherpoint.mvp.core.network.AiWeatherCardEventData
import com.gatherpoint.mvp.core.network.AssistantMessageItem
import com.gatherpoint.mvp.core.network.BatchParticipantsRequest
import com.gatherpoint.mvp.core.network.CreateSessionRequest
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
import com.gatherpoint.mvp.core.ui.OrganizerAutoJoinResult
import com.gatherpoint.mvp.core.ui.OrganizerProfileStore
import com.gatherpoint.mvp.core.ui.QuickPlacesStore
import com.gatherpoint.mvp.core.ui.isOrganizerInParticipants
import com.gatherpoint.mvp.core.ui.resolveOrganizerOriginForCity
import com.gatherpoint.mvp.core.ui.tryAutoJoinOrganizer
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.max

internal const val ASSISTANT_PREFS_NAME = "gatherpoint_assistant_prefs"
internal const val KEY_THREAD_ID = "thread_id"
internal const val KEY_THREAD_HISTORY_JSON = "thread_history_index_json"

internal data class LiveCheckStep(
    val stepId: String,
    val label: String,
    val status: String, // "running" | "ok" | "degraded" | "error"
    val durationMs: Int? = null,
    val summary: String? = null,
)

internal data class ChatBubbleState(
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

internal data class ConfirmSessionDraftResult(
    val sessionId: String,
    val toastMessage: String,
)

internal data class CreatePartyFromPoiResult(
    val sessionId: String,
    val joinResult: OrganizerAutoJoinResult,
)

internal fun normalizeTargetTimeWithOffset(raw: String?, slot: TimeSlot): String {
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

internal fun timeSlotLabel(slot: TimeSlot?): String = when (slot) {
    TimeSlot.LUNCH -> "午饭"
    TimeSlot.AFTERNOON_TEA -> "下午茶"
    TimeSlot.LATE_NIGHT -> "宵夜"
    TimeSlot.DINNER, null -> "晚饭"
}

internal fun travelModeLabel(mode: TravelMode): String = when (mode) {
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

internal fun friendlyErrorMessage(
    error: Throwable,
    fallback: String = "暂时无法完成操作，请重试",
): String = when (error) {
    is SseHttpException -> when (error.statusCode) {
        429 -> "提问太频繁，请稍后再试"
        503, 502, 504 -> "服务暂不可用，请稍后重试"
        else -> "请求未成功，请重试"
    }
    is HttpException -> when (error.code()) {
        429 -> "操作太频繁，请稍后再试"
        401, 403 -> "当前聚会权限已过期，请重新打开"
        404 -> "未找到相关记录"
        else -> "服务响应异常，请重试"
    }
    is IOException -> "网络连接不稳，请检查网络后重试"
    else -> error.message?.takeIf { it.isNotBlank() && it.length < 40 } ?: fallback
}

internal fun buildSystemSpeechIntent(): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(
            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
        )
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.CHINA.toLanguageTag())
        putExtra(RecognizerIntent.EXTRA_PROMPT, "说出你的问题")
    }

internal fun mapHistoryMessagesToBubbles(
    messages: List<AssistantMessageItem>,
): List<ChatBubbleState> = messages.map { item ->
    val mappedSteps = item.steps.mapIndexed { idx, step ->
        LiveCheckStep(
            stepId = "hist_${idx}_${step.toolName}",
            label = step.label,
            status = step.status,
            durationMs = step.durationMs,
            summary = step.summary.takeIf { it.isNotBlank() },
        )
    }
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
    )
}

/**
 * Pure deterministic SSE reducer that applies a typed [AiStreamEvent] to a [ChatBubbleState].
 * External side-effects (saving threadId/index, unlinking expired sessions, clearing other bubbles'
 * retry images) remain in `LifeChatSubTab`.
 */
internal fun applyAiStreamEventToBubble(
    current: ChatBubbleState,
    event: AiStreamEvent,
): ChatBubbleState = when (event) {
    is AiStreamEvent.StepStart -> {
        val updated = current.steps.toMutableList()
        val existingIdx = updated.indexOfFirst { it.stepId == event.data.stepId }
        val item = LiveCheckStep(
            stepId = event.data.stepId,
            label = event.data.label,
            status = "running",
        )
        if (existingIdx >= 0) updated[existingIdx] = item else updated.add(item)
        current.copy(
            steps = updated,
            stepCount = max(current.stepCount, updated.size),
        )
    }

    is AiStreamEvent.StepDone -> {
        val updated = current.steps.toMutableList()
        val existingIdx = updated.indexOfFirst { it.stepId == event.data.stepId }
        val item = LiveCheckStep(
            stepId = event.data.stepId,
            label = event.data.label,
            status = event.data.status,
            durationMs = event.data.durationMs,
            summary = event.data.summary,
        )
        if (existingIdx >= 0) updated[existingIdx] = item else updated.add(item)
        current.copy(
            steps = updated,
            stepCount = max(current.stepCount, updated.size),
        )
    }

    is AiStreamEvent.TextDelta -> current.copy(
        content = current.content + event.data.delta,
    )

    is AiStreamEvent.PoiCards -> current.copy(
        poiCards = event.data.items,
    )

    is AiStreamEvent.WeatherCard -> current.copy(
        weatherCard = event.data,
    )

    is AiStreamEvent.CommuteCard -> current.copy(
        commuteCard = event.data,
    )

    is AiStreamEvent.SessionDraft -> {
        // Strict Human-in-the-Loop: ONLY display draft card; NEVER auto-create!
        current.copy(sessionDraft = event.data)
    }

    is AiStreamEvent.Degradation -> {
        val note = event.data.message.ifBlank {
            "部分实时信息暂不可用，已用现有结果整理"
        }
        current.copy(degradationNote = note)
    }

    is AiStreamEvent.Done -> current.copy(
        isStreaming = false,
        stepCount = max(event.data.stepCount, current.steps.size),
        stepsExpanded = false,
        retryImageBytes = null, // Release in-memory image after success
    )

    is AiStreamEvent.Error -> current.copy(
        isStreaming = false,
        errorText = event.data.message.ifBlank { "回答中断，请重试" },
    )

    is AiStreamEvent.Meta,
    is AiStreamEvent.Unknown,
    -> current
}

/**
 * Executes a user-confirmed AI session draft (HITL): either smart-merges into an existing local
 * session (protecting `WEB_FORM` rows and enforcing the 8-participant cap) or creates a new
 * session and auto-joins the organizer when absent.
 */
internal suspend fun executeConfirmSessionDraftRequest(
    context: Context,
    container: AppContainer,
    lastCity: String,
    draft: AiSessionDraftCard,
    fromImage: Boolean,
    resolvedParticipants: List<ParticipantDraft>,
    skippedCount: Int,
    mergeMode: DraftUpdateMergeMode = DraftUpdateMergeMode.SMART_MERGE,
): ConfirmSessionDraftResult {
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
        val existingParticipants = if (incomingRequests.isNotEmpty()) {
            val batchResp = container.api.batchAddParticipants(
                sessionId = sessionId,
                organizerToken = organizerToken,
                request = BatchParticipantsRequest(
                    replaceExisting = false,
                    participants = incomingRequests,
                ),
            )
            addedCount = incomingRequests.size
            batchResp.participants
        } else {
            emptyList()
        }
        val profile = OrganizerProfileStore(context).loadProfile()
        if (existingParticipants.isEmpty() || !isOrganizerInParticipants(existingParticipants, profile.nickname)) {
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
                existingParticipants = existingParticipants,
            )
        }
        toastMessage = formatDraftConfirmedToast(
            isUpdate = false,
            addedCount = addedCount,
            skippedCount = finalSkippedCount,
        )
    }

    container.setActiveSession(sessionId)
    return ConfirmSessionDraftResult(
        sessionId = sessionId,
        toastMessage = toastMessage,
    )
}

/**
 * Creates a new party session seeded from an assistant POI recommendation card, upserts it into
 * local Room storage, and attempts organizer auto-join.
 */
internal suspend fun createPartySessionFromPoi(
    context: Context,
    container: AppContainer,
    lastCity: String,
    poi: PoiDetail,
): CreatePartyFromPoiResult {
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
    return CreatePartyFromPoiResult(
        sessionId = created.session.sessionId,
        joinResult = joinResult,
    )
}
