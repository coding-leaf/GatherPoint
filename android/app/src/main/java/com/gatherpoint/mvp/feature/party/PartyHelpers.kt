package com.gatherpoint.mvp.feature.party

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.database.ConfirmedPlanSnapshotEntity
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.network.BatchParticipantsRequest
import com.gatherpoint.mvp.core.network.ConfirmPlanRequest
import com.gatherpoint.mvp.core.network.ConflictPayload
import com.gatherpoint.mvp.core.network.CreateSessionRequest
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.GeneratePlansRequest
import com.gatherpoint.mvp.core.network.GenerationJobResponse
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.HardAvoidTag
import com.gatherpoint.mvp.core.network.JobStatus
import com.gatherpoint.mvp.core.network.ParticipantItem
import com.gatherpoint.mvp.core.network.ParticipantPatchRequest
import com.gatherpoint.mvp.core.network.ParticipantSource
import com.gatherpoint.mvp.core.network.ParticipantUpsertRequest
import com.gatherpoint.mvp.core.network.PlansResultBundle
import com.gatherpoint.mvp.core.network.PoiDetail
import com.gatherpoint.mvp.core.network.PublicConfirmedPlan
import com.gatherpoint.mvp.core.network.PublicMemberCommute
import com.gatherpoint.mvp.core.network.PublicPoiCard
import com.gatherpoint.mvp.core.network.RecommendationPlan
import com.gatherpoint.mvp.core.network.RelaxationPatch
import com.gatherpoint.mvp.core.network.SessionDetailResponse
import com.gatherpoint.mvp.core.network.SessionMode
import com.gatherpoint.mvp.core.network.SessionStatus
import com.gatherpoint.mvp.core.network.SessionSummary
import com.gatherpoint.mvp.core.network.TimeSlot
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.core.ui.DEFAULT_ORGANIZER_NICKNAME
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.OrganizerAutoJoinResult
import com.gatherpoint.mvp.core.ui.OrganizerProfile
import com.gatherpoint.mvp.core.ui.OrganizerProfileStore
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.tryAutoJoinOrganizer
import com.gatherpoint.mvp.core.widget.refreshGatherPointWidgets
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

@Composable
internal fun DismissibleErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    onRetry: (() -> Unit)? = null,
) {
    val ext = GatherPointThemeTokens.extendedColors
    Surface(
        shape = RoundedCornerShape(RadiusControl),
        color = ext.dangerBg,
        border = BorderStroke(1.dp, ext.dangerFg.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = ext.dangerFg,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = ext.dangerFg,
                modifier = Modifier.weight(1f),
            )
            if (onRetry != null) {
                TextButton(
                    onClick = onRetry,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                ) {
                    Text(
                        text = "重试",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.dangerFg,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "关闭提示",
                    tint = ext.dangerFg,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

internal fun timeSlotLabel(slot: TimeSlot): String = when (slot) {
    TimeSlot.LUNCH -> "午餐"
    TimeSlot.AFTERNOON_TEA -> "下午茶"
    TimeSlot.DINNER -> "晚餐"
    TimeSlot.LATE_NIGHT -> "夜宵"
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

internal fun sourceLabel(source: ParticipantSource): String = when (source) {
    ParticipantSource.MANUAL -> "手动"
    ParticipantSource.CHAT_AI -> "群聊"
    ParticipantSource.CHAT_IMAGE_AI -> "截图"
    ParticipantSource.WEB_FORM -> "填表"
}

internal fun statusLabel(status: String): String = when (status) {
    "COLLECTING" -> "征集中"
    "GENERATED" -> "待确定"
    "CONFIRMED" -> "已确定"
    "COMPLETED" -> "已结束"
    else -> "进行中"
}

private val ISO_WITH_SECONDS_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx")

fun buildIsoFromLocalDateTime(
    year: Int,
    month: Int,
    dayOfMonth: Int,
    hour: Int,
    minute: Int,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    val ldt = LocalDateTime.of(year, month, dayOfMonth, hour, minute, 0)
    val offset = zoneId.rules.getOffset(ldt)
    return OffsetDateTime.of(ldt, offset).format(ISO_WITH_SECONDS_FORMATTER)
}

fun formatFriendlyPartyTime(iso: String): String {
    val ldt = parseIsoToLocalDateTimeOrNull(iso) ?: return "请选择聚会时间"
    val weekday = when (ldt.dayOfWeek) {
        DayOfWeek.MONDAY -> "周一"
        DayOfWeek.TUESDAY -> "周二"
        DayOfWeek.WEDNESDAY -> "周三"
        DayOfWeek.THURSDAY -> "周四"
        DayOfWeek.FRIDAY -> "周五"
        DayOfWeek.SATURDAY -> "周六"
        DayOfWeek.SUNDAY -> "周日"
    }
    return String.format(
        "%d月%d日 %s %02d:%02d",
        ldt.monthValue,
        ldt.dayOfMonth,
        weekday,
        ldt.hour,
        ldt.minute,
    )
}

internal fun parseIsoToLocalDateTimeOrNull(raw: String): LocalDateTime? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null
    return runCatching { OffsetDateTime.parse(trimmed).toLocalDateTime() }.getOrElse {
        runCatching {
            LocalDateTime.parse(trimmed.replace(" ", "T"), DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        }.getOrNull()
    }
}

internal fun defaultTargetTimeIso(presetIndex: Int): String {
    val zone = ZoneId.of("Asia/Shanghai")
    val today = LocalDate.now(zone)
    val (date, time) = when (presetIndex) {
        0 -> today to LocalTime.of(18, 30)
        1 -> today.plusDays(1) to LocalTime.of(12, 0)
        else -> today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)) to LocalTime.of(18, 30)
    }
    return buildIsoFromLocalDateTime(
        year = date.year,
        month = date.monthValue,
        dayOfMonth = date.dayOfMonth,
        hour = time.hour,
        minute = time.minute,
        zoneId = zone,
    )
}

internal fun normalizeIsoWithOffset(raw: String): String {
    val trimmed = raw.trim()
    runCatching { return OffsetDateTime.parse(trimmed).toString() }
    val defaultZone = ZoneId.of("Asia/Shanghai")
    val fallback = defaultTargetTimeIso(0)
    return if (trimmed.isBlank()) {
        fallback
    } else {
        runCatching {
            val ldt = LocalDateTime.parse(
                trimmed.replace(" ", "T"),
                DateTimeFormatter.ISO_LOCAL_DATE_TIME,
            )
            OffsetDateTime.of(ldt, defaultZone.rules.getOffset(ldt)).toString()
        }.getOrDefault(fallback)
    }
}

internal data class PartyProgressState(
    val label: String,
    val progress: Float,
)

internal fun computePartyProgress(
    activeCount: Int,
    totalCount: Int,
    expectedParticipants: Int?,
): PartyProgressState {
    return if (expectedParticipants != null && expectedParticipants > 0) {
        PartyProgressState(
            label = "参与名单（已入列 $totalCount / 预计 ${expectedParticipants}人）",
            progress = (totalCount / expectedParticipants.toFloat()).coerceIn(0f, 1f),
        )
    } else {
        val safeProgress = if (totalCount <= 0) 0f else (activeCount / totalCount.toFloat()).coerceIn(0f, 1f)
        PartyProgressState(
            label = "参与名单（$activeCount/${totalCount}人）",
            progress = safeProgress,
        )
    }
}

internal suspend fun syncLocalSessionFromSummary(
    container: AppContainer,
    summary: SessionSummary,
    organizerToken: String,
) {
    val nowIso = OffsetDateTime.now().toString()
    withContext(Dispatchers.IO) {
        val existingNickname = container.dao.getLocalSession(summary.sessionId)?.myNickname
        container.dao.upsertLocalSession(
            LocalSessionEntity(
                sessionId = summary.sessionId,
                shareCode = summary.shareCode,
                joinUrl = container.resolveReachableUrl(summary.joinUrl),
                organizerToken = organizerToken,
                title = summary.title,
                city = summary.city,
                targetTime = summary.targetTime,
                timeSlot = summary.timeSlot.name,
                mode = summary.mode.name,
                status = summary.status.name,
                lastOpenedAt = nowIso,
                createdAt = summary.createdAt,
                updatedAt = summary.updatedAt,
                myNickname = existingNickname,
                expectedParticipants = summary.expectedParticipants,
            ),
        )
    }
}

internal suspend fun persistConfirmedSnapshot(
    container: AppContainer,
    session: SessionSummary,
    publicPlan: PublicConfirmedPlan,
    weatherSummary: String?,
    weatherIsRainy: Boolean,
): ConfirmedPlanSnapshotEntity {
    val entity = ConfirmedPlanSnapshotEntity(
        sessionId = session.sessionId,
        planId = publicPlan.planId,
        title = session.title,
        city = session.city,
        targetTime = session.targetTime,
        hubName = publicPlan.hubName,
        hubGcj02Lat = publicPlan.hubGcj02Lat,
        hubGcj02Lng = publicPlan.hubGcj02Lng,
        weatherSummary = weatherSummary ?: publicPlan.weatherSummary,
        weatherIsRainy = weatherIsRainy || publicPlan.weatherIsRainy,
        diningPoiJson = GatherPointJson.encodeToString<PublicPoiCard>(publicPlan.diningPoi),
        afterPoiJson = publicPlan.afterPoi?.let { GatherPointJson.encodeToString<PublicPoiCard>(it) },
        sameMallComplex = publicPlan.sameMallComplex,
        walkSecondsBetween = publicPlan.walkSecondsBetween,
        totalCostEstimate = publicPlan.totalCostEstimate?.toDouble(),
        costCompleteFlag = publicPlan.costCompleteFlag,
        matchScore = publicPlan.matchScore.toDouble(),
        memberCommutesJson = GatherPointJson.encodeToString<List<PublicMemberCommute>>(publicPlan.memberCommutes),
        explainReasonsJson = GatherPointJson.encodeToString<List<String>>(publicPlan.explainReasons),
        savedAt = OffsetDateTime.now().toString(),
    )
    withContext(Dispatchers.IO) {
        container.dao.upsertConfirmedSnapshot(entity)
    }
    return entity
}

internal fun readablePartyError(e: Throwable, fallback: String): String {
    val msg = e.message.orEmpty()
    return when {
        msg.contains("Unable to resolve host", ignoreCase = true) ||
            msg.contains("Failed to connect", ignoreCase = true) ->
            "当前网络连接异常，请稍后重试"
        msg.contains("timeout", ignoreCase = true) ->
            "响应超时，请稍后重试"
        msg.contains("409") ->
            "条件暂时无解，请放宽一个限制后再试"
        msg.contains("422") ->
            "填写内容有误，请检查后再试"
        else -> fallback
    }
}

internal data class CreateSessionWithSelfResult(
    val session: SessionSummary,
    val updatedProfile: OrganizerProfile?,
    val autoJoinFailed: Boolean,
)

internal suspend fun createPartySessionWithOptionalSelfJoin(
    container: AppContainer,
    organizerStore: OrganizerProfileStore,
    title: String,
    city: String,
    customDateTime: String,
    timeSlot: TimeSlot,
    mode: SessionMode,
    expectedParticipants: Int?,
    includeSelf: Boolean,
    organizerProfile: OrganizerProfile,
    resolvedCreateOrigin: GeoCandidate?,
): CreateSessionWithSelfResult {
    val normalizedTime = normalizeIsoWithOffset(customDateTime)
    val res = container.api.createSession(
        CreateSessionRequest(
            title = title.trim().ifBlank { "周五小聚" },
            city = city.trim().ifBlank { "杭州市" },
            targetTime = normalizedTime,
            timeSlot = timeSlot,
            mode = mode,
            expectedParticipants = expectedParticipants,
        ),
    )
    container.setLastCity(res.session.city)
    syncLocalSessionFromSummary(container, res.session, res.organizerToken)

    var savedProfile: OrganizerProfile? = null
    var autoJoinFailed = false
    if (includeSelf) {
        val cleanNickname = organizerProfile.nickname.trim().ifBlank { DEFAULT_ORGANIZER_NICKNAME }
        val nowIso = OffsetDateTime.now().toString()
        withContext(Dispatchers.IO) {
            container.dao.updateLocalSessionMyNickname(res.session.sessionId, cleanNickname, nowIso)
        }
        val sessionOrigin = resolvedCreateOrigin?.takeIf {
            it.district.isBlank() ||
                LocationHelper.ensureCitySuffix(it.district) == LocationHelper.ensureCitySuffix(res.session.city)
        }
        if (sessionOrigin != null) {
            val normCity = LocationHelper.ensureCitySuffix(res.session.city)
            val updatedProfile = organizerProfile.copy(
                nickname = cleanNickname,
                originName = sessionOrigin.name,
                originAddress = sessionOrigin.address.ifBlank { normCity },
                originCity = normCity,
                originGcj02Lat = sessionOrigin.gcj02Lat,
                originGcj02Lng = sessionOrigin.gcj02Lng,
            )
            organizerStore.saveProfile(updatedProfile)
            savedProfile = updatedProfile
            val joinResult = tryAutoJoinOrganizer(
                container, res.session.sessionId, res.organizerToken, updatedProfile, sessionOrigin,
            )
            autoJoinFailed = joinResult is OrganizerAutoJoinResult.Failed
        }
    }
    return CreateSessionWithSelfResult(res.session, savedProfile, autoJoinFailed)
}

internal suspend fun savePartyParticipantAndSyncSelf(
    container: AppContainer,
    organizerStore: OrganizerProfileStore,
    localSession: LocalSessionEntity,
    cityForSearch: String,
    existing: ParticipantItem?,
    isEditingSelf: Boolean,
    organizerProfile: OrganizerProfile,
    request: ParticipantUpsertRequest,
): OrganizerProfile? {
    if (existing == null) {
        container.api.addParticipant(localSession.sessionId, localSession.organizerToken, request)
        return null
    }
    container.api.updateParticipant(
        sessionId = localSession.sessionId,
        participantId = existing.id,
        organizerToken = localSession.organizerToken,
        request = ParticipantPatchRequest(
            nickname = request.nickname,
            originName = request.originName,
            originGcj02Lat = request.originGcj02Lat,
            originGcj02Lng = request.originGcj02Lng,
            travelMode = request.travelMode,
            budgetMax = request.budgetMax,
            hardAvoidTags = request.hardAvoidTags,
            preferCategories = request.preferCategories,
            isActive = request.isActive,
        ),
    )
    if (!isEditingSelf) return null
    val normCity = LocationHelper.ensureCitySuffix(cityForSearch)
    val updatedProfile = organizerProfile.copy(
        nickname = request.nickname,
        originName = request.originName,
        originAddress = if (organizerProfile.originName == request.originName && organizerProfile.originCity == normCity) {
            organizerProfile.originAddress
        } else {
            normCity
        },
        originCity = normCity,
        originGcj02Lat = request.originGcj02Lat,
        originGcj02Lng = request.originGcj02Lng,
        travelMode = request.travelMode,
        budgetMax = request.budgetMax,
        hardAvoidTags = request.hardAvoidTags,
        preferCategories = request.preferCategories,
    )
    organizerStore.saveProfile(updatedProfile)
    val nowIso = OffsetDateTime.now().toString()
    withContext(Dispatchers.IO) {
        container.dao.updateLocalSessionMyNickname(localSession.sessionId, request.nickname, nowIso)
    }
    return updatedProfile
}

internal data class SaveSelfProfileResult(
    val updatedProfile: OrganizerProfile,
    val pickedOrigin: GeoCandidate,
    val autoJoinResult: OrganizerAutoJoinResult?,
)

internal suspend fun saveSelfProfileAndMaybeJoinSession(
    container: AppContainer,
    organizerStore: OrganizerProfileStore,
    currentProfile: OrganizerProfile,
    targetCity: String,
    request: ParticipantUpsertRequest,
    sessionForJoin: LocalSessionEntity?,
    existingParticipants: List<ParticipantItem>,
): SaveSelfProfileResult {
    val normTargetCity = LocationHelper.ensureCitySuffix(targetCity)
    val updatedProfile = OrganizerProfile(
        nickname = request.nickname.trim().ifBlank { DEFAULT_ORGANIZER_NICKNAME },
        originName = request.originName.trim(),
        originAddress = if (currentProfile.originName == request.originName && currentProfile.originCity == normTargetCity) {
            currentProfile.originAddress
        } else {
            normTargetCity
        },
        originCity = normTargetCity,
        originGcj02Lat = request.originGcj02Lat,
        originGcj02Lng = request.originGcj02Lng,
        travelMode = request.travelMode,
        budgetMax = request.budgetMax,
        hardAvoidTags = request.hardAvoidTags,
        preferCategories = request.preferCategories,
    )
    organizerStore.saveProfile(updatedProfile)
    val pickedOrigin = GeoCandidate(
        poiId = null,
        name = request.originName.trim(),
        address = updatedProfile.originAddress.orEmpty().ifBlank { normTargetCity },
        district = normTargetCity,
        gcj02Lat = request.originGcj02Lat,
        gcj02Lng = request.originGcj02Lng,
    )
    val autoJoinResult = sessionForJoin?.let {
        tryAutoJoinOrganizer(container, it.sessionId, it.organizerToken, updatedProfile, pickedOrigin, existingParticipants)
    }
    return SaveSelfProfileResult(updatedProfile, pickedOrigin, autoJoinResult)
}

internal suspend fun createSessionAndBatchImportParticipants(
    container: AppContainer,
    title: String,
    city: String,
    customDateTime: String,
    timeSlot: TimeSlot,
    mode: SessionMode,
    participants: List<ParticipantUpsertRequest>,
): SessionSummary {
    val normalizedTime = normalizeIsoWithOffset(customDateTime)
    val created = container.api.createSession(
        CreateSessionRequest(
            title = title.ifBlank { "周五小聚" },
            city = city.ifBlank { "杭州市" },
            targetTime = normalizedTime,
            timeSlot = timeSlot,
            mode = mode,
        ),
    )
    container.setLastCity(created.session.city)
    syncLocalSessionFromSummary(container, created.session, created.organizerToken)
    if (participants.isNotEmpty()) {
        container.api.batchAddParticipants(
            created.session.sessionId,
            created.organizerToken,
            BatchParticipantsRequest(replaceExisting = false, participants = participants),
        )
    }
    return created.session
}

internal fun handleOrganizerAutoJoinOutcome(
    context: Context,
    result: OrganizerAutoJoinResult?,
    joinedMsg: String,
    alreadyMsg: String,
    failedFallback: String,
    onJoinedOrPresent: () -> Unit,
    onSkippedNoOrigin: () -> Unit,
) {
    when (result) {
        is OrganizerAutoJoinResult.Joined -> {
            Toast.makeText(context, joinedMsg, Toast.LENGTH_SHORT).show()
            onJoinedOrPresent()
        }
        OrganizerAutoJoinResult.AlreadyPresent -> {
            Toast.makeText(context, alreadyMsg, Toast.LENGTH_SHORT).show()
            onJoinedOrPresent()
        }
        OrganizerAutoJoinResult.SkippedNoOrigin -> onSkippedNoOrigin()
        is OrganizerAutoJoinResult.Failed ->
            Toast.makeText(context, readablePartyError(result.error, failedFallback), Toast.LENGTH_SHORT).show()
        null -> Unit
    }
}

internal data class SessionDetailFetchResult(
    val detail: SessionDetailResponse,
    val plansBundle: PlansResultBundle?,
    val selectedPlanId: String?,
)

internal suspend fun fetchSessionDetailWithOptionalPlans(
    container: AppContainer,
    sessionId: String,
    organizerToken: String,
    currentSelectedPlanId: String?,
    includeCompletedPlans: Boolean,
): SessionDetailFetchResult {
    val detail = container.api.getSessionDetail(sessionId, organizerToken)
    syncLocalSessionFromSummary(container, detail.session, organizerToken)
    val shouldLoadPlans = detail.session.status == SessionStatus.GENERATED ||
        detail.session.status == SessionStatus.CONFIRMED ||
        (includeCompletedPlans && detail.session.status == SessionStatus.COMPLETED)
    var bundle: PlansResultBundle? = null
    var nextSelected = currentSelectedPlanId
    if (shouldLoadPlans) {
        runCatching { container.api.getSessionPlans(sessionId, organizerToken) }
            .onSuccess { loaded ->
                bundle = loaded
                nextSelected = when {
                    includeCompletedPlans && detail.session.status != SessionStatus.GENERATED ->
                        detail.session.selectedPlanId ?: loaded.plans.firstOrNull()?.planId
                    detail.session.status == SessionStatus.GENERATED ->
                        currentSelectedPlanId?.takeIf { id -> loaded.plans.any { it.planId == id } }
                            ?: loaded.plans.firstOrNull()?.planId
                    else ->
                        currentSelectedPlanId?.takeIf { id -> loaded.plans.any { it.planId == id } }
                            ?: detail.session.selectedPlanId
                            ?: loaded.plans.firstOrNull()?.planId
                }
            }
    }
    return SessionDetailFetchResult(detail, bundle, nextSelected)
}

internal sealed interface PlanGenerationOutcome {
    data class Succeeded(
        val bundle: PlansResultBundle,
        val refreshedDetail: SessionDetailResponse?,
    ) : PlanGenerationOutcome
    data class Conflict(val payload: ConflictPayload) : PlanGenerationOutcome
    data class Failed(val message: String) : PlanGenerationOutcome
    data object Ignored : PlanGenerationOutcome
}

internal suspend fun runPlanGenerationJob(
    container: AppContainer,
    sessionId: String,
    organizerToken: String,
    merchantPrefs: List<MerchantPreferenceEntity>,
    forceRecalculate: Boolean,
    relaxationPatch: RelaxationPatch?,
    finishRampMs: Long,
    onJobProgress: (GenerationJobResponse) -> Unit,
    onFinishingRamp: () -> Unit,
): PlanGenerationOutcome {
    val whitelist = merchantPrefs.filter { it.verdict == "WHITELIST" }.map { it.poiId }
    val blacklist = merchantPrefs.filter { it.verdict == "BLACKLIST" }.map { it.poiId }
    var job = container.api.startPlanGeneration(
        sessionId = sessionId,
        organizerToken = organizerToken,
        request = GeneratePlansRequest(
            whitelistPoiIds = whitelist,
            blacklistPoiIds = blacklist,
            forceRecalculate = forceRecalculate,
            relaxationPatch = relaxationPatch,
        ),
    )
    onJobProgress(job)
    var attempt = 0
    while (job.status == JobStatus.QUEUED || job.status == JobStatus.RUNNING) {
        delay(if (attempt < 2) 1000L else 2000L)
        attempt += 1
        job = container.api.getGenerationJob(sessionId, job.jobId, organizerToken)
        onJobProgress(job)
    }
    return when (job.status) {
        JobStatus.SUCCEEDED -> {
            onFinishingRamp()
            val rampStartMs = System.nanoTime() / 1_000_000L
            val bundle = job.result ?: container.api.getSessionPlans(sessionId, organizerToken)
            val refreshed = runCatching { container.api.getSessionDetail(sessionId, organizerToken) }
                .getOrNull()
                ?.also { syncLocalSessionFromSummary(container, it.session, organizerToken) }
            val remainingMs = (finishRampMs - ((System.nanoTime() / 1_000_000L) - rampStartMs)).coerceAtLeast(0L)
            if (remainingMs > 0L) delay(remainingMs)
            PlanGenerationOutcome.Succeeded(bundle, refreshed)
        }
        JobStatus.CONFLICT -> PlanGenerationOutcome.Conflict(
            job.conflict ?: ConflictPayload(
                reason = "当前大家的预算、出行或忌口条件暂时没有同时满足的好店",
                relaxationOptions = emptyList(),
            ),
        )
        JobStatus.FAILED -> PlanGenerationOutcome.Failed(job.error?.message ?: "方案计算未完成，请稍后重试")
        else -> PlanGenerationOutcome.Ignored
    }
}

internal data class ConfirmPlanOutcome(
    val snapshot: ConfirmedPlanSnapshotEntity,
    val refreshedDetail: SessionDetailResponse?,
    val confirmedPlan: RecommendationPlan,
    val updatedSession: SessionSummary,
)

internal suspend fun confirmAndPersistSessionPlan(
    container: AppContainer,
    context: Context,
    sessionId: String,
    organizerToken: String,
    planId: String,
    plansBundle: PlansResultBundle?,
): ConfirmPlanOutcome {
    val res = container.api.confirmSessionPlan(
        sessionId = sessionId,
        organizerToken = organizerToken,
        request = ConfirmPlanRequest(planId = planId),
    )
    val snapshot = persistConfirmedSnapshot(
        container = container,
        session = res.session,
        publicPlan = res.publicConfirmedPlan,
        weatherSummary = plansBundle?.weatherSnapshot?.advice ?: res.publicConfirmedPlan.weatherSummary,
        weatherIsRainy = plansBundle?.weatherSnapshot?.isRainyOrExtreme ?: res.publicConfirmedPlan.weatherIsRainy,
    )
    syncLocalSessionFromSummary(container, res.session, organizerToken)
    refreshGatherPointWidgets(context)
    val refreshed = runCatching { container.api.getSessionDetail(sessionId, organizerToken) }.getOrNull()
    return ConfirmPlanOutcome(snapshot, refreshed, res.confirmedPlan, res.session)
}

internal suspend fun toggleMerchantPreferenceInRoom(
    container: AppContainer,
    merchantPrefs: List<MerchantPreferenceEntity>,
    poi: PoiDetail,
    verdict: String,
    resolvedCity: String,
) = withContext(Dispatchers.IO) {
    if (merchantPrefs.firstOrNull { it.poiId == poi.poiId }?.verdict == verdict) {
        container.dao.deleteMerchantPreference(poi.poiId)
    } else {
        container.dao.upsertMerchantPreference(
            MerchantPreferenceEntity(
                poiId = poi.poiId,
                poiName = poi.name,
                categoryGroup = poi.categoryGroup.name,
                verdict = verdict,
                updatedAt = OffsetDateTime.now().toString(),
                city = resolvedCity,
                address = poi.address.takeIf { it.isNotBlank() },
                gcj02Lat = poi.gcj02Lat,
                gcj02Lng = poi.gcj02Lng,
            ),
        )
    }
}

internal data class LocateOriginResult(
    val candidate: GeoCandidate?,
    val detectedCity: String?,
    val fallbackReason: String?,
)

internal suspend fun locateCurrentOriginCandidate(
    container: AppContainer,
    context: Context,
    fallbackCity: String,
): LocateOriginResult {
    val fetched = LocationHelper.fetchCurrentLocation(context = context, fallbackCity = fallbackCity)
    val lat = fetched.gcj02Lat
    val lng = fetched.gcj02Lng
    if (!fetched.isFromRealLocation || lat == null || lng == null) {
        return LocateOriginResult(null, null, fetched.fallbackReason)
    }
    val detectedCity = fetched.detectedCity?.takeIf { it.isNotBlank() }?.let(LocationHelper::ensureCitySuffix)
    val candidate = GeoCandidate(
        poiId = null,
        name = fetched.displayName.ifBlank { "当前位置" },
        address = detectedCity ?: fallbackCity,
        district = detectedCity.orEmpty(),
        gcj02Lat = lat,
        gcj02Lng = lng,
    )
    container.updateLastKnownLocation(candidate)
    return LocateOriginResult(candidate, detectedCity, null)
}
