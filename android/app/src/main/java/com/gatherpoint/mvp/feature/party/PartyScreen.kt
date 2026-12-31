package com.gatherpoint.mvp.feature.party

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import android.util.Log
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import android.content.Intent
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.database.ConfirmedPlanSnapshotEntity
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.network.BatchParticipantsRequest
import com.gatherpoint.mvp.core.network.CategoryGroup
import com.gatherpoint.mvp.core.network.ConflictPayload
import com.gatherpoint.mvp.core.network.CreateSessionRequest
import com.gatherpoint.mvp.core.network.EphemeralImageEncoder
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.GeneratePlansRequest
import com.gatherpoint.mvp.core.network.GenerationJobResponse
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.GeoSearchRequest
import com.gatherpoint.mvp.core.network.HardAvoidTag
import com.gatherpoint.mvp.core.network.JobStatus
import com.gatherpoint.mvp.core.network.ParticipantDraft
import com.gatherpoint.mvp.core.network.ParticipantItem
import com.gatherpoint.mvp.core.network.ParticipantPatchRequest
import com.gatherpoint.mvp.core.network.ParticipantSource
import com.gatherpoint.mvp.core.network.ParticipantUpsertRequest
import com.gatherpoint.mvp.core.network.ParseChatRequest
import com.gatherpoint.mvp.core.network.PlansResultBundle
import com.gatherpoint.mvp.core.network.PreferCategory
import com.gatherpoint.mvp.core.network.PublicConfirmedPlan
import com.gatherpoint.mvp.core.network.PublicMemberCommute
import com.gatherpoint.mvp.core.network.PublicPoiCard
import com.gatherpoint.mvp.core.network.RecommendationPlan
import com.gatherpoint.mvp.core.network.RelaxationPatch
import com.gatherpoint.mvp.core.network.SessionDetailResponse
import com.gatherpoint.mvp.core.network.SessionMode
import com.gatherpoint.mvp.core.network.SessionStatus
import com.gatherpoint.mvp.core.network.SessionSummary
import com.gatherpoint.mvp.core.network.SwapPlanRequest
import com.gatherpoint.mvp.core.network.SwapTarget
import com.gatherpoint.mvp.core.network.TimeSlot
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.CityPickerSheet
import com.gatherpoint.mvp.core.ui.DEFAULT_ORGANIZER_NICKNAME
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.GpMemberTag
import com.gatherpoint.mvp.core.ui.GpSegmentedSwitch
import com.gatherpoint.mvp.core.ui.GpSheetActionBar
import com.gatherpoint.mvp.core.ui.GpSheetHeader
import com.gatherpoint.mvp.core.ui.HeroAccent
import com.gatherpoint.mvp.core.ui.HeroActionButton
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.OrganizerAutoJoinResult
import com.gatherpoint.mvp.core.ui.OrganizerProfile
import com.gatherpoint.mvp.core.ui.OrganizerProfileStore
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.QuickPlacesStore
import com.gatherpoint.mvp.core.ui.RadiusCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusDialog
import com.gatherpoint.mvp.core.ui.RadiusSheet
import com.gatherpoint.mvp.core.ui.RadiusTag
import com.gatherpoint.mvp.core.ui.ReceiptCard
import com.gatherpoint.mvp.core.ui.ReceiptDashedDivider
import com.gatherpoint.mvp.core.ui.ReceiptLedgerBox
import com.gatherpoint.mvp.core.ui.ReceiptLedgerRow
import com.gatherpoint.mvp.core.ui.ReceiptStampBadge
import com.gatherpoint.mvp.core.ui.SavedQuickPlace
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmOutlineVariant
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.WarmStone
import com.gatherpoint.mvp.core.ui.isOrganizerInParticipants
import com.gatherpoint.mvp.core.ui.monoTabularNums
import com.gatherpoint.mvp.core.ui.resolveOrganizerOriginForCity
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.core.ui.toDraftParticipantItem
import com.gatherpoint.mvp.core.ui.tryAutoJoinOrganizer
import com.gatherpoint.mvp.core.widget.refreshGatherPointWidgets
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

private enum class PartyUiStage {
    LOBBY,
    PLANS,
    ESCORT,
}

private data class DraftRowState(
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

private data class PendingPreSessionImport(
    val titleSuggestion: String,
    val city: String,
    val mode: SessionMode,
    val targetTimeHint: String?,
    val drafts: List<DraftRowState>,
)

@Composable
fun PartyScreen(
    container: AppContainer,
    isTabActive: Boolean = true,
    pendingDestination: Pair<String, String>?,
    pendingTargetDateIso: String? = null,
    onConsumePendingDestination: () -> Unit,
    pendingOpenParty: Pair<String?, Int>? = null,
    onConsumePendingOpenParty: () -> Unit = {},
    pendingOpenWheel: Int? = null,
    onConsumePendingOpenWheel: () -> Unit = {},
    onAskAiForCuisine: (prompt: String) -> Unit = {},
    onNavigateToMenuScanner: () -> Unit,
    onNavigateToFootprint: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val localSessions by container.dao.observeLocalSessions().collectAsState(initial = emptyList())
    val activeSessionId by container.activeSessionId.collectAsState()
    val lastCity by container.lastCity.collectAsState()
    val recoveryEpoch by container.connectionRecoveryEpoch.collectAsState()
    val merchantPrefs by container.dao.observeMerchantPreferences().collectAsState(initial = emptyList())
    val lastKnownLocation by container.lastKnownLocation.collectAsState()
    val organizerStore = remember(context) { OrganizerProfileStore(context) }
    val quickPlacesStore = remember(context) { QuickPlacesStore(context) }
    var organizerProfile by remember { mutableStateOf(organizerStore.loadProfile()) }
    var pinnedQuickPlaces by remember { mutableStateOf(quickPlacesStore.loadPinnedPlaces()) }

    val activeLocalSession = remember(localSessions, activeSessionId) {
        localSessions.firstOrNull { it.sessionId == activeSessionId }
            ?: localSessions.firstOrNull { it.status != "COMPLETED" }
    }

    var uiStage by remember { mutableStateOf(PartyUiStage.LOBBY) }
    var isCreatingNew by remember { mutableStateOf(false) }

    var sessionDetail by remember { mutableStateOf<SessionDetailResponse?>(null) }
    var plansBundle by remember { mutableStateOf<PlansResultBundle?>(null) }
    var confirmedSnapshot by remember { mutableStateOf<ConfirmedPlanSnapshotEntity?>(null) }
    var selectedPlanId by remember { mutableStateOf<String?>(null) }

    var isLoadingDetail by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var isGenerating by remember { mutableStateOf(false) }
    var isFinishingProgress by remember { mutableStateOf(false) }
    var generatingJob by remember { mutableStateOf<GenerationJobResponse?>(null) }
    var conflictPayload by remember { mutableStateOf<ConflictPayload?>(null) }
    var isSwapping by remember { mutableStateOf(false) }
    var isConfirming by remember { mutableStateOf(false) }
    var isSessionMenuExpanded by remember { mutableStateOf(false) }

    var showManualMemberDialog by remember { mutableStateOf(false) }
    var editingParticipant by remember { mutableStateOf<ParticipantItem?>(null) }
    var showEditSessionSheet by remember { mutableStateOf(false) }
    var isSavingSessionEdit by remember { mutableStateOf(false) }
    var editSessionError by remember { mutableStateOf<String?>(null) }
    var showImportDrawer by remember { mutableStateOf(false) }
    var showQrModal by remember { mutableStateOf(false) }
    var showDecisionWheel by remember { mutableStateOf(false) }

    // Pre-filled create form values (also receives pendingDestination from Tab 1)
    var createTitle by remember { mutableStateOf("周五小聚") }
    var createCity by remember(lastCity) { mutableStateOf(lastCity.ifBlank { "杭州市" }) }
    var createTimePresetIndex by remember { mutableIntStateOf(0) }
    var createCustomDateTime by remember { mutableStateOf(defaultTargetTimeIso(0)) }
    var createTimeSlot by remember { mutableStateOf(TimeSlot.DINNER) }
    var createMode by remember { mutableStateOf(SessionMode.COMBO) }
    var createExpectedParticipants by remember { mutableStateOf<Int?>(4) }
    var isCreatingSession by remember { mutableStateOf(false) }
    var includeSelfOnCreate by remember { mutableStateOf(true) }
    var draftSelfOriginOverride by remember { mutableStateOf<GeoCandidate?>(null) }
    var showSelfEditorSheet by remember { mutableStateOf(false) }
    var selfEditorJoinsActiveSession by remember { mutableStateOf(false) }
    var isSelfLocating by remember { mutableStateOf(false) }
    var isSelfJoining by remember { mutableStateOf(false) }
    var silentCreateLocateAttemptedForCity by remember { mutableStateOf<String?>(null) }

    // Pre-session chat screenshot import state (avoids creating empty sessions!)
    var isParsingPreSessionImage by remember { mutableStateOf(false) }
    var preSessionImport by remember { mutableStateOf<PendingPreSessionImport?>(null) }

    LaunchedEffect(pendingDestination, pendingTargetDateIso) {
        if (pendingDestination != null) {
            val (destCity, destName) = pendingDestination
            if (destCity.isNotBlank()) createCity = destCity
            if (destName.isNotBlank()) {
                createTitle = if (destName.contains("·")) destName else "去${destName}小聚"
            }
            if (!pendingTargetDateIso.isNullOrBlank()) {
                val offsetStr = OffsetDateTime.now().offset.toString()
                createTimePresetIndex = -1
                createCustomDateTime = "${pendingTargetDateIso.trim()}T18:30:00$offsetStr"
            }
            statusError = null
            conflictPayload = null
            isCreatingNew = true
            uiStage = PartyUiStage.LOBBY
            onConsumePendingDestination()
        }
    }

    LaunchedEffect(pendingOpenWheel) {
        if (pendingOpenWheel != null) {
            showDecisionWheel = true
            onConsumePendingOpenWheel()
        }
    }

    LaunchedEffect(pendingOpenParty) {
        val jump = pendingOpenParty ?: return@LaunchedEffect
        isCreatingNew = false
        val targetId = jump.first ?: activeLocalSession?.sessionId
        val targetSession = targetId?.let { id ->
            localSessions.firstOrNull { it.sessionId == id }
                ?: withContext(Dispatchers.IO) { container.dao.getLocalSession(id) }
        }
        if (targetSession != null && (
                targetSession.status == SessionStatus.CONFIRMED.name ||
                    targetSession.status == SessionStatus.COMPLETED.name
                )
        ) {
            val snap = withContext(Dispatchers.IO) {
                container.dao.getConfirmedSnapshot(targetSession.sessionId)
            }
            if (snap != null) {
                confirmedSnapshot = snap
                uiStage = PartyUiStage.ESCORT
            }
        }
        onConsumePendingOpenParty()
    }

    // Ensure Room snapshot is observed when active session changes
    LaunchedEffect(activeLocalSession?.sessionId) {
        val current = activeLocalSession
        if (current == null) {
            sessionDetail = null
            plansBundle = null
            confirmedSnapshot = null
            selectedPlanId = null
            conflictPayload = null
            uiStage = PartyUiStage.LOBBY
            return@LaunchedEffect
        }
        if (activeSessionId != current.sessionId) {
            container.setActiveSession(current.sessionId)
        }
        val localSnap = withContext(Dispatchers.IO) {
            container.dao.getConfirmedSnapshot(current.sessionId)
        }
        confirmedSnapshot = localSnap
        if (localSnap != null && (
                current.status == SessionStatus.CONFIRMED.name ||
                    current.status == SessionStatus.COMPLETED.name
                )
        ) {
            uiStage = PartyUiStage.ESCORT
        }
        statusError = null
        conflictPayload = null
        isLoadingDetail = true
        try {
            val detail = container.api.getSessionDetail(current.sessionId, current.organizerToken)
            sessionDetail = detail
            syncLocalSessionFromSummary(container, detail.session, current.organizerToken)

            when (detail.session.status) {
                SessionStatus.CONFIRMED, SessionStatus.COMPLETED -> {
                    uiStage = PartyUiStage.ESCORT
                    runCatching {
                        container.api.getSessionPlans(current.sessionId, current.organizerToken)
                    }.onSuccess { bundle ->
                        plansBundle = bundle
                        selectedPlanId = detail.session.selectedPlanId ?: bundle.plans.firstOrNull()?.planId
                    }
                }
                SessionStatus.GENERATED -> {
                    uiStage = PartyUiStage.PLANS
                    runCatching {
                        container.api.getSessionPlans(current.sessionId, current.organizerToken)
                    }.onSuccess { bundle ->
                        plansBundle = bundle
                        selectedPlanId = selectedPlanId?.takeIf { id -> bundle.plans.any { it.planId == id } }
                            ?: bundle.plans.firstOrNull()?.planId
                    }
                }
                SessionStatus.COLLECTING -> {
                    uiStage = PartyUiStage.LOBBY
                    plansBundle = null
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // Offline resilience: fall back cleanly to confirmed snapshot if available
            if (confirmedSnapshot != null) {
                uiStage = PartyUiStage.ESCORT
                statusError = "当前离线，已展示本地保存的方案"
            } else {
                statusError = "暂无法拉取聚会详情，请检查网络后重试"
            }
        } finally {
            isLoadingDetail = false
        }
    }

    // Foreground silent polling during Stage 1 lobby so H5 companion submissions appear automatically
    LaunchedEffect(activeLocalSession?.sessionId, uiStage, isCreatingNew, isGenerating) {
        val current = activeLocalSession ?: return@LaunchedEffect
        if (uiStage != PartyUiStage.LOBBY || isCreatingNew || isGenerating) return@LaunchedEffect
        while (true) {
            delay(8_000L)
            val currentStatus = sessionDetail?.session?.status
            if (currentStatus != null && currentStatus != SessionStatus.COLLECTING) {
                break
            }
            if (currentStatus == SessionStatus.COLLECTING) {
                val previousCount = sessionDetail?.participants?.size
                try {
                    val detail = container.api.getSessionDetail(current.sessionId, current.organizerToken)
                    sessionDetail = detail
                    syncLocalSessionFromSummary(container, detail.session, current.organizerToken)
                    if (previousCount != detail.participants.size) {
                        Log.i(
                            "GatherPointParty",
                            "lobby_auto_sync session=${current.sessionId} participants=${detail.participants.size}",
                        )
                    }
                    if (detail.session.status != SessionStatus.COLLECTING) {
                        break
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    // Silent failure; retry on next 8s tick without flickering spinner
                }
            }
        }
    }

    fun refreshSession() {
        val current = activeLocalSession ?: return
        scope.launch {
            isLoadingDetail = true
            statusError = null
            try {
                val detail = container.api.getSessionDetail(current.sessionId, current.organizerToken)
                sessionDetail = detail
                syncLocalSessionFromSummary(container, detail.session, current.organizerToken)
                if (detail.session.status == SessionStatus.GENERATED ||
                    detail.session.status == SessionStatus.CONFIRMED
                ) {
                    runCatching {
                        container.api.getSessionPlans(current.sessionId, current.organizerToken)
                    }.onSuccess { bundle ->
                        plansBundle = bundle
                        selectedPlanId = selectedPlanId?.takeIf { id -> bundle.plans.any { it.planId == id } }
                            ?: detail.session.selectedPlanId
                            ?: bundle.plans.firstOrNull()?.planId
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                statusError = readablePartyError(e, "暂无法更新聚会信息，请稍后重试")
            } finally {
                isLoadingDetail = false
            }
        }
    }

    LaunchedEffect(recoveryEpoch) {
        if (recoveryEpoch > 0 && activeLocalSession != null && !isCreatingNew) {
            refreshSession()
        }
    }

    fun triggerPlanGeneration(
        forceRecalculate: Boolean = false,
        relaxationPatch: RelaxationPatch? = null,
    ) {
        val current = activeLocalSession ?: return
        if (isGenerating) return
        scope.launch {
            isGenerating = true
            isFinishingProgress = false
            statusError = null
            conflictPayload = null
            generatingJob = null
            try {
                val whitelist = merchantPrefs.filter { it.verdict == "WHITELIST" }.map { it.poiId }
                val blacklist = merchantPrefs.filter { it.verdict == "BLACKLIST" }.map { it.poiId }
                var job = container.api.startPlanGeneration(
                    sessionId = current.sessionId,
                    organizerToken = current.organizerToken,
                    request = GeneratePlansRequest(
                        whitelistPoiIds = whitelist,
                        blacklistPoiIds = blacklist,
                        forceRecalculate = forceRecalculate,
                        relaxationPatch = relaxationPatch,
                    ),
                )
                generatingJob = job

                var attempt = 0
                while (job.status == JobStatus.QUEUED || job.status == JobStatus.RUNNING) {
                    val waitMs = if (attempt < 2) 1000L else 2000L
                    delay(waitMs)
                    attempt += 1
                    job = container.api.getGenerationJob(
                        sessionId = current.sessionId,
                        jobId = job.jobId,
                        organizerToken = current.organizerToken,
                    )
                    generatingJob = job
                }

                when (job.status) {
                    JobStatus.SUCCEEDED -> {
                        isFinishingProgress = true
                        val rampStartMs = System.nanoTime() / 1_000_000L
                        val bundle = job.result ?: container.api.getSessionPlans(
                            current.sessionId,
                            current.organizerToken,
                        )
                        plansBundle = bundle
                        selectedPlanId = bundle.plans.firstOrNull()?.planId
                        sessionDetail = runCatching {
                            container.api.getSessionDetail(current.sessionId, current.organizerToken)
                        }.getOrNull()?.also { detail ->
                            syncLocalSessionFromSummary(container, detail.session, current.organizerToken)
                        } ?: sessionDetail
                        val elapsedRampMs = (System.nanoTime() / 1_000_000L) - rampStartMs
                        val remainingRampMs = (GENERATION_FINISH_RAMP_MS - elapsedRampMs).coerceAtLeast(0L)
                        if (remainingRampMs > 0L) {
                            delay(remainingRampMs)
                        }
                        uiStage = PartyUiStage.PLANS
                    }
                    JobStatus.CONFLICT -> {
                        conflictPayload = job.conflict ?: ConflictPayload(
                            reason = "当前大家的预算、出行或忌口条件暂时没有同时满足的好店",
                            relaxationOptions = emptyList(),
                        )
                    }
                    JobStatus.FAILED -> {
                        statusError = job.error?.message ?: "方案计算未完成，请稍后重试"
                    }
                    else -> Unit
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                statusError = readablePartyError(e, "暂时没法开始计算，请确认至少有 1 位有效同伴且网络正常")
            } finally {
                isFinishingProgress = false
                isGenerating = false
            }
        }
    }

    fun swapPlan(plan: RecommendationPlan, target: SwapTarget) {
        val current = activeLocalSession ?: return
        if (isSwapping) return
        scope.launch {
            isSwapping = true
            try {
                val res = container.api.swapPlanPoi(
                    sessionId = current.sessionId,
                    planId = plan.planId,
                    organizerToken = current.organizerToken,
                    request = SwapPlanRequest(
                        target = target,
                        excludePoiIds = merchantPrefs.filter { it.verdict == "BLACKLIST" }.map { it.poiId },
                    ),
                )
                plansBundle = plansBundle?.let { old ->
                    old.copy(
                        plans = old.plans.map { if (it.planId == plan.planId) res.plan else it },
                    )
                }
                Toast.makeText(
                    context,
                    if (target == SwapTarget.DINING) "已换一家正餐，还剩 ${res.remainingCandidatesCount} 家备选"
                    else "已换一家饭后去处，还剩 ${res.remainingCandidatesCount} 家备选",
                    Toast.LENGTH_SHORT,
                ).show()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    readablePartyError(e, "暂时没有更多可替换的店了"),
                    Toast.LENGTH_SHORT,
                ).show()
            } finally {
                isSwapping = false
            }
        }
    }

    fun confirmPlan(plan: RecommendationPlan) {
        val current = activeLocalSession ?: return
        if (isConfirming) return
        scope.launch {
            isConfirming = true
            try {
                val res = container.api.confirmSessionPlan(
                    sessionId = current.sessionId,
                    organizerToken = current.organizerToken,
                    request = com.gatherpoint.mvp.core.network.ConfirmPlanRequest(planId = plan.planId),
                )
                val snapshot = persistConfirmedSnapshot(
                    container = container,
                    session = res.session,
                    publicPlan = res.publicConfirmedPlan,
                    weatherSummary = plansBundle?.weatherSnapshot?.advice ?: res.publicConfirmedPlan.weatherSummary,
                    weatherIsRainy = plansBundle?.weatherSnapshot?.isRainyOrExtreme
                        ?: res.publicConfirmedPlan.weatherIsRainy,
                )
                confirmedSnapshot = snapshot
                syncLocalSessionFromSummary(container, res.session, current.organizerToken)
                refreshGatherPointWidgets(context)
                sessionDetail = runCatching {
                    container.api.getSessionDetail(current.sessionId, current.organizerToken)
                }.getOrNull() ?: sessionDetail?.copy(session = res.session)
                selectedPlanId = res.confirmedPlan.planId
                plansBundle = plansBundle?.let { old ->
                    old.copy(
                        plans = old.plans.map {
                            if (it.planId == res.confirmedPlan.planId) res.confirmedPlan else it
                        },
                    )
                }
                uiStage = PartyUiStage.ESCORT
                Toast.makeText(context, "已确定方案，快发海报到群里吧", Toast.LENGTH_SHORT).show()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    readablePartyError(e, "确定方案失败，请稍后重试"),
                    Toast.LENGTH_SHORT,
                ).show()
            } finally {
                isConfirming = false
            }
        }
    }

    val preSessionImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isParsingPreSessionImage = true
            statusError = null
            try {
                val deviceId = container.getOrEnsureDeviceId()
                val jpegBytes = withContext(Dispatchers.IO) {
                    EphemeralImageEncoder.encodeUriToJpegBytes(context.contentResolver, uri)
                }
                val resp = container.api.parseChatImage(
                    image = EphemeralImageEncoder.toImageMultipartPart(jpegBytes),
                    city = EphemeralImageEncoder.toTextRequestBody(createCity.ifBlank { "杭州市" }),
                    sessionId = null,
                    deviceId = deviceId,
                    organizerToken = null,
                )
                if (resp.drafts.isEmpty()) {
                    Toast.makeText(context, "没识别到明确的成员信息，可换一张截图或手动发起", Toast.LENGTH_SHORT).show()
                } else {
                    preSessionImport = PendingPreSessionImport(
                        titleSuggestion = resp.titleSuggestion?.takeIf { it.isNotBlank() } ?: createTitle,
                        city = createCity.ifBlank { "杭州市" },
                        mode = resp.modeSuggestion ?: createMode,
                        targetTimeHint = resp.targetTimeHint,
                        drafts = resp.drafts.map { it.toDraftRowState(ParticipantSource.CHAT_IMAGE_AI) },
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                statusError = readablePartyError(e, "截图识别暂不可用，你可以先新建聚会再手动添加")
            } finally {
                isParsingPreSessionImage = false
            }
        }
    }

    // Stage routing when active session exists and not in "+ 新建聚会" mode
    val effectiveShowCreate = isCreatingNew || activeLocalSession == null

    LaunchedEffect(isTabActive, effectiveShowCreate) {
        if (isTabActive) {
            organizerProfile = organizerStore.loadProfile()
            pinnedQuickPlaces = quickPlacesStore.loadPinnedPlaces()
        }
    }

    val normalizedCreateCity = remember(createCity) {
        createCity.trim().takeIf { it.isNotEmpty() }?.let(LocationHelper::ensureCitySuffix).orEmpty()
    }
    val sameCityPinnedPlaces = remember(normalizedCreateCity, pinnedQuickPlaces) {
        if (normalizedCreateCity.isEmpty()) emptyList()
        else pinnedQuickPlaces.filter {
            it.city.isNotBlank() && LocationHelper.ensureCitySuffix(it.city) == normalizedCreateCity
        }
    }
    val resolvedCreateOrigin = remember(
        normalizedCreateCity,
        lastKnownLocation,
        organizerProfile,
        pinnedQuickPlaces,
        draftSelfOriginOverride,
    ) {
        val override = draftSelfOriginOverride?.takeIf {
            normalizedCreateCity.isNotEmpty() &&
                it.district.isNotBlank() &&
                LocationHelper.ensureCitySuffix(it.district) == normalizedCreateCity
        }
        override ?: resolveOrganizerOriginForCity(
            targetCity = createCity,
            lastKnownLocation = lastKnownLocation,
            profile = organizerProfile,
            pinnedQuickPlaces = pinnedQuickPlaces,
        )
    }

    LaunchedEffect(effectiveShowCreate, isTabActive, normalizedCreateCity, resolvedCreateOrigin) {
        if (!effectiveShowCreate || !isTabActive || normalizedCreateCity.isEmpty()) return@LaunchedEffect
        if (resolvedCreateOrigin != null) return@LaunchedEffect
        if (silentCreateLocateAttemptedForCity == normalizedCreateCity) return@LaunchedEffect
        if (!LocationHelper.hasLocationPermission(context)) return@LaunchedEffect
        silentCreateLocateAttemptedForCity = normalizedCreateCity
        val fetched = LocationHelper.fetchCurrentLocation(context, fallbackCity = createCity)
        val lat = fetched.gcj02Lat
        val lng = fetched.gcj02Lng
        if (fetched.isFromRealLocation && lat != null && lng != null) {
            val detectedCity = fetched.detectedCity?.takeIf { it.isNotBlank() }?.let(LocationHelper::ensureCitySuffix)
            container.updateLastKnownLocation(
                GeoCandidate(
                    poiId = null,
                    name = fetched.displayName.ifBlank { "当前位置" },
                    address = detectedCity ?: createCity,
                    district = detectedCity.orEmpty(),
                    gcj02Lat = lat,
                    gcj02Lng = lng,
                ),
            )
        }
    }

    val resolvedMyNickname = remember(activeLocalSession?.myNickname, organizerProfile.nickname) {
        activeLocalSession?.myNickname?.trim()?.takeIf { it.isNotEmpty() }
            ?: organizerProfile.nickname.trim().ifBlank { DEFAULT_ORGANIZER_NICKNAME }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgCanvas),
    ) {
        // Multi-session switcher top bar (shown in LOBBY / create mode; Stage 2 has its own floating bar)
        if (effectiveShowCreate || uiStage != PartyUiStage.PLANS) {
            PartyTopSwitcherBar(
                sessions = localSessions,
                activeSession = if (effectiveShowCreate) null else activeLocalSession,
                menuExpanded = isSessionMenuExpanded,
                onToggleMenu = { isSessionMenuExpanded = it },
                onSelectSession = { chosen ->
                    isSessionMenuExpanded = false
                    statusError = null
                    conflictPayload = null
                    isCreatingNew = false
                    scope.launch { container.setActiveSession(chosen.sessionId) }
                },
                onCreateNew = {
                    isSessionMenuExpanded = false
                    statusError = null
                    conflictPayload = null
                    isCreatingNew = true
                    uiStage = PartyUiStage.LOBBY
                },
                onRefresh = if (!effectiveShowCreate) ::refreshSession else null,
                onOpenDecisionWheel = { showDecisionWheel = true },
            )
        }

        when {
            effectiveShowCreate -> {
                CreateSessionLobbyContent(
                    localSessionsCount = localSessions.size,
                    title = createTitle,
                    onTitleChange = { createTitle = it },
                    city = createCity,
                    onCityChange = { createCity = it },
                    presetIndex = createTimePresetIndex,
                    onPresetSelect = { idx ->
                        createTimePresetIndex = idx
                        createCustomDateTime = defaultTargetTimeIso(idx)
                    },
                    customTargetTime = createCustomDateTime,
                    onCustomTargetTimeChange = {
                        createCustomDateTime = it
                        createTimePresetIndex = -1
                    },
                    timeSlot = createTimeSlot,
                    onTimeSlotChange = { createTimeSlot = it },
                    mode = createMode,
                    onModeChange = { createMode = it },
                    expectedParticipants = createExpectedParticipants,
                    onExpectedParticipantsChange = { createExpectedParticipants = it },
                    includeSelf = includeSelfOnCreate,
                    onIncludeSelfChange = { includeSelfOnCreate = it },
                    organizerProfile = organizerProfile,
                    resolvedOrigin = resolvedCreateOrigin,
                    sameCityPinnedPlaces = sameCityPinnedPlaces,
                    isLocatingOrigin = isSelfLocating,
                    onLocateSelfOrigin = {
                        if (isSelfLocating) return@CreateSessionLobbyContent
                        scope.launch {
                            isSelfLocating = true
                            try {
                                val fetched = LocationHelper.fetchCurrentLocation(
                                    context = context,
                                    fallbackCity = createCity,
                                )
                                val lat = fetched.gcj02Lat
                                val lng = fetched.gcj02Lng
                                if (fetched.isFromRealLocation && lat != null && lng != null) {
                                    val detectedCity = fetched.detectedCity
                                        ?.takeIf { it.isNotBlank() }
                                        ?.let(LocationHelper::ensureCitySuffix)
                                    val candidate = GeoCandidate(
                                        poiId = null,
                                        name = fetched.displayName.ifBlank { "当前位置" },
                                        address = detectedCity ?: createCity,
                                        district = detectedCity.orEmpty(),
                                        gcj02Lat = lat,
                                        gcj02Lng = lng,
                                    )
                                    container.updateLastKnownLocation(candidate)
                                    val targetNorm = LocationHelper.ensureCitySuffix(createCity)
                                    if (detectedCity != null && detectedCity != targetNorm) {
                                        Toast.makeText(
                                            context,
                                            "当前定位在$detectedCity，请点「改资料」选${targetNorm}出发地",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        draftSelfOriginOverride = candidate.copy(district = targetNorm)
                                    }
                                } else {
                                    Toast.makeText(
                                        context,
                                        fetched.fallbackReason ?: "未获取到定位，请点「改资料」选点",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            } finally {
                                isSelfLocating = false
                            }
                        }
                    },
                    onSelectQuickPlaceOrigin = { place ->
                        val targetNorm = LocationHelper.ensureCitySuffix(createCity)
                        draftSelfOriginOverride = place.toGeoCandidate().copy(district = targetNorm)
                    },
                    onEditSelfProfile = {
                        selfEditorJoinsActiveSession = false
                        showSelfEditorSheet = true
                    },
                    isCreating = isCreatingSession,
                    isParsingImage = isParsingPreSessionImage,
                    errorMessage = statusError,
                    onDismissError = { statusError = null },
                    onCancel = if (activeLocalSession != null) ({
                        statusError = null
                        isCreatingNew = false
                    }) else null,
                    onPickScreenshot = {
                        preSessionImagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onCreate = {
                        if (isCreatingSession) return@CreateSessionLobbyContent
                        scope.launch {
                            isCreatingSession = true
                            statusError = null
                            try {
                                val normalizedTime = normalizeIsoWithOffset(createCustomDateTime)
                                val res = container.api.createSession(
                                    CreateSessionRequest(
                                        title = createTitle.trim().ifBlank { "周五小聚" },
                                        city = createCity.trim().ifBlank { "杭州市" },
                                        targetTime = normalizedTime,
                                        timeSlot = createTimeSlot,
                                        mode = createMode,
                                        expectedParticipants = createExpectedParticipants,
                                    ),
                                )
                                container.setLastCity(res.session.city)
                                syncLocalSessionFromSummary(container, res.session, res.organizerToken)
                                if (includeSelfOnCreate) {
                                    val cleanNickname = organizerProfile.nickname
                                        .trim()
                                        .ifBlank { DEFAULT_ORGANIZER_NICKNAME }
                                    val nowIso = OffsetDateTime.now().toString()
                                    withContext(Dispatchers.IO) {
                                        container.dao.updateLocalSessionMyNickname(
                                            res.session.sessionId,
                                            cleanNickname,
                                            nowIso,
                                        )
                                    }
                                    val sessionOrigin = resolvedCreateOrigin?.takeIf {
                                        it.district.isBlank() ||
                                            LocationHelper.ensureCitySuffix(it.district) ==
                                            LocationHelper.ensureCitySuffix(res.session.city)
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
                                        organizerProfile = updatedProfile
                                        val joinResult = tryAutoJoinOrganizer(
                                            container = container,
                                            sessionId = res.session.sessionId,
                                            organizerToken = res.organizerToken,
                                            profile = updatedProfile,
                                            origin = sessionOrigin,
                                        )
                                        if (joinResult is OrganizerAutoJoinResult.Failed) {
                                            Toast.makeText(
                                                context,
                                                "聚会已建好，自动加入失败，可在名单里一键补加",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                }
                                draftSelfOriginOverride = null
                                container.setActiveSession(res.session.sessionId)
                                isCreatingNew = false
                                uiStage = PartyUiStage.LOBBY
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                statusError = readablePartyError(e, "创建失败，请检查网络后重试")
                            } finally {
                                isCreatingSession = false
                            }
                        }
                    },
                )
            }

            uiStage == PartyUiStage.PLANS && plansBundle != null -> {
                PartyMapAndPlanStage(
                    container = container,
                    isTabActive = isTabActive,
                    sessionSummary = sessionDetail?.session,
                    organizerToken = activeLocalSession.organizerToken,
                    plansBundle = plansBundle!!,
                    selectedPlanId = selectedPlanId,
                    merchantPreferences = merchantPrefs,
                    isSwapping = isSwapping,
                    isConfirming = isConfirming,
                    isRecalculating = isGenerating,
                    onSelectPlan = { selectedPlanId = it },
                    onBackToLobby = { uiStage = PartyUiStage.LOBBY },
                    onRecalculate = { triggerPlanGeneration(forceRecalculate = true) },
                    onSwapPoi = ::swapPlan,
                    onConfirmPlan = ::confirmPlan,
                    onOpenDecisionWheel = { showDecisionWheel = true },
                    onTogglePreference = { poi, verdict ->
                        scope.launch(Dispatchers.IO) {
                            val existing = merchantPrefs.firstOrNull { it.poiId == poi.poiId }
                            if (existing?.verdict == verdict) {
                                container.dao.deleteMerchantPreference(poi.poiId)
                            } else {
                                val resolvedCity = sessionDetail?.session?.city
                                    ?: activeLocalSession.city
                                container.dao.upsertMerchantPreference(
                                    com.gatherpoint.mvp.core.database.MerchantPreferenceEntity(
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
                    },
                )
            }

            uiStage == PartyUiStage.ESCORT && (confirmedSnapshot != null || sessionDetail?.session?.status == SessionStatus.CONFIRMED || sessionDetail?.session?.status == SessionStatus.COMPLETED) -> {
                PartyEscortStage(
                    container = container,
                    isTabActive = isTabActive,
                    localSession = activeLocalSession,
                    sessionDetail = sessionDetail,
                    confirmedSnapshot = confirmedSnapshot,
                    plansBundle = plansBundle,
                    merchantPreferences = merchantPrefs,
                    onBackToPlans = if (plansBundle != null && sessionDetail?.session?.status != SessionStatus.COMPLETED) {
                        { uiStage = PartyUiStage.PLANS }
                    } else null,
                    onCheckinsUpdated = { updatedBoard ->
                        sessionDetail = sessionDetail?.copy(checkins = updatedBoard)
                    },
                    onNavigateToMenuScanner = onNavigateToMenuScanner,
                    onNavigateToFootprint = onNavigateToFootprint,
                    onSessionCompleted = {
                        sessionDetail = sessionDetail?.copy(
                            session = sessionDetail!!.session.copy(status = SessionStatus.COMPLETED),
                        )
                    },
                )
            }

            else -> {
                Stage1LobbyContent(
                    localSession = activeLocalSession,
                    detail = sessionDetail,
                    myNickname = resolvedMyNickname,
                    isSelfJoining = isSelfJoining,
                    plansAvailable = plansBundle != null && plansBundle!!.plans.isNotEmpty(),
                    isLoading = isLoadingDetail,
                    isAutoSyncing = sessionDetail?.session?.status == SessionStatus.COLLECTING && !isGenerating,
                    isGenerating = isGenerating,
                    isFinishingProgress = isFinishingProgress,
                    generatingJob = generatingJob,
                    conflictPayload = conflictPayload,
                    errorMessage = statusError,
                    onDismissError = { statusError = null },
                    onRetry = ::refreshSession,
                    onDismissConflict = { conflictPayload = null },
                    onApplyRelaxation = { patch -> triggerPlanGeneration(forceRecalculate = true, relaxationPatch = patch) },
                    onJoinSelf = {
                        if (isSelfJoining) return@Stage1LobbyContent
                        val currentProfile = organizerStore.loadProfile()
                        val currentPinned = quickPlacesStore.loadPinnedPlaces()
                        organizerProfile = currentProfile
                        pinnedQuickPlaces = currentPinned
                        val sessionCity = sessionDetail?.session?.city ?: activeLocalSession.city
                        val origin = resolveOrganizerOriginForCity(
                            targetCity = sessionCity,
                            lastKnownLocation = lastKnownLocation,
                            profile = currentProfile,
                            pinnedQuickPlaces = currentPinned,
                        )
                        if (origin == null) {
                            selfEditorJoinsActiveSession = true
                            showSelfEditorSheet = true
                        } else {
                            scope.launch {
                                isSelfJoining = true
                                try {
                                    when (
                                        val res = tryAutoJoinOrganizer(
                                            container = container,
                                            sessionId = activeLocalSession.sessionId,
                                            organizerToken = activeLocalSession.organizerToken,
                                            profile = currentProfile,
                                            origin = origin,
                                            existingParticipants = sessionDetail?.participants.orEmpty(),
                                        )
                                    ) {
                                        is OrganizerAutoJoinResult.Joined -> {
                                            Toast.makeText(context, "已把你加入名单", Toast.LENGTH_SHORT).show()
                                            refreshSession()
                                        }
                                        OrganizerAutoJoinResult.AlreadyPresent -> {
                                            Toast.makeText(context, "你已经在名单里啦", Toast.LENGTH_SHORT).show()
                                            refreshSession()
                                        }
                                        OrganizerAutoJoinResult.SkippedNoOrigin -> {
                                            selfEditorJoinsActiveSession = true
                                            showSelfEditorSheet = true
                                        }
                                        is OrganizerAutoJoinResult.Failed -> {
                                            Toast.makeText(
                                                context,
                                                readablePartyError(res.error, "加入失败，请稍后重试"),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                } finally {
                                    isSelfJoining = false
                                }
                            }
                        }
                    },
                    onOpenAddMember = {
                        editingParticipant = null
                        showManualMemberDialog = true
                    },
                    onEditMember = { member ->
                        editingParticipant = member
                        showManualMemberDialog = true
                    },
                    onToggleMemberActive = { member, active ->
                        scope.launch {
                            try {
                                container.api.updateParticipant(
                                    sessionId = activeLocalSession.sessionId,
                                    participantId = member.id,
                                    organizerToken = activeLocalSession.organizerToken,
                                    request = ParticipantPatchRequest(isActive = active),
                                )
                                refreshSession()
                            } catch (e: Exception) {
                                Toast.makeText(context, readablePartyError(e, "切换状态失败"), Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onDeleteMember = { member ->
                        scope.launch {
                            try {
                                container.api.deleteParticipant(
                                    sessionId = activeLocalSession.sessionId,
                                    participantId = member.id,
                                    organizerToken = activeLocalSession.organizerToken,
                                )
                                refreshSession()
                            } catch (e: Exception) {
                                Toast.makeText(context, readablePartyError(e, "移除同伴失败"), Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onOpenImportDrawer = { showImportDrawer = true },
                    onCopyInviteLink = {
                        val rawUrl = sessionDetail?.session?.joinUrl ?: activeLocalSession.joinUrl
                        val url = container.resolveReachableUrl(rawUrl)
                        NativeHelpers.copyToClipboard(context, "聚会邀请链接", url)
                        Toast.makeText(context, "已复制邀请链接，去微信群粘贴吧", Toast.LENGTH_SHORT).show()
                    },
                    onCopyInviteCopy = {
                        val currentSession = sessionDetail?.session
                        val rawUrl = currentSession?.joinUrl ?: activeLocalSession.joinUrl
                        val copy = buildWeChatInviteCopy(
                            title = currentSession?.title ?: activeLocalSession.title,
                            city = currentSession?.city ?: activeLocalSession.city,
                            formattedTime = formatFriendlyPartyTime(
                                currentSession?.targetTime ?: activeLocalSession.targetTime,
                            ),
                            joinedCount = sessionDetail?.participants?.size ?: 0,
                            joinUrl = container.resolveReachableUrl(rawUrl),
                        )
                        NativeHelpers.copyToClipboard(context, "群聊约饭文案", copy)
                        Toast.makeText(context, "已复制群聊约饭文案，直接发群即可", Toast.LENGTH_SHORT).show()
                    },
                    onOpenQrModal = { showQrModal = true },
                    onOpenEditSession = {
                        editSessionError = null
                        showEditSessionSheet = true
                    },
                    onViewPlans = { uiStage = PartyUiStage.PLANS },
                    onStartGenerate = { triggerPlanGeneration(forceRecalculate = false) },
                )
            }
        }
    }

    if (showEditSessionSheet && activeLocalSession != null) {
        val currentSession = sessionDetail?.session
        val initialTimeSlot = currentSession?.timeSlot
            ?: runCatching { TimeSlot.valueOf(activeLocalSession.timeSlot) }.getOrDefault(TimeSlot.DINNER)
        val initialMode = currentSession?.mode
            ?: runCatching { SessionMode.valueOf(activeLocalSession.mode) }.getOrDefault(SessionMode.COMBO)
        val initialExpected = if (currentSession != null) {
            currentSession.expectedParticipants
        } else {
            activeLocalSession.expectedParticipants
        }
        PartyEditSessionSheet(
            initialTitle = currentSession?.title ?: activeLocalSession.title,
            initialCity = currentSession?.city ?: activeLocalSession.city,
            initialTargetTime = currentSession?.targetTime ?: activeLocalSession.targetTime,
            initialTimeSlot = initialTimeSlot,
            initialMode = initialMode,
            initialExpectedParticipants = initialExpected,
            participantsCount = sessionDetail?.participants?.size ?: 0,
            isSaving = isSavingSessionEdit,
            errorMessage = editSessionError,
            onDismiss = {
                showEditSessionSheet = false
                editSessionError = null
            },
            onSave = { req ->
                if (isSavingSessionEdit) return@PartyEditSessionSheet
                scope.launch {
                    isSavingSessionEdit = true
                    editSessionError = null
                    try {
                        val previousVersion = sessionDetail?.session?.planningVersion
                        val updated = container.api.updateSession(
                            sessionId = activeLocalSession.sessionId,
                            organizerToken = activeLocalSession.organizerToken,
                            request = req,
                        )
                        syncLocalSessionFromSummary(
                            container = container,
                            summary = updated.session,
                            organizerToken = activeLocalSession.organizerToken,
                        )
                        container.setLastCity(updated.session.city)
                        sessionDetail = updated
                        if (previousVersion != null && updated.session.planningVersion > previousVersion) {
                            plansBundle = null
                            selectedPlanId = null
                            conflictPayload = null
                            Toast.makeText(
                                context,
                                "聚会已更新，请重新计算最新公平方案",
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else {
                            Toast.makeText(context, "已保存聚会信息", Toast.LENGTH_SHORT).show()
                        }
                        showEditSessionSheet = false
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        editSessionError = readablePartyError(e, "保存聚会修改失败，请重试")
                    } finally {
                        isSavingSessionEdit = false
                    }
                }
            },
        )
    }

    // Manual add / edit member bottom sheet
    if (showDecisionWheel) {
        DecisionWheelSheet(
            defaultCity = sessionDetail?.session?.city
                ?: activeLocalSession?.city
                ?: lastCity.ifBlank { "杭州市" },
            plans = plansBundle?.plans.orEmpty(),
            merchantPreferences = merchantPrefs,
            onDismiss = { showDecisionWheel = false },
            onSelectPlan = { pickedPlanId ->
                selectedPlanId = pickedPlanId
                if (plansBundle != null) {
                    isCreatingNew = false
                    uiStage = PartyUiStage.PLANS
                }
            },
            onCreatePartyWithTopic = { topicCity, topic ->
                if (topicCity.isNotBlank()) createCity = topicCity
                createTitle = "去${topic}小聚"
                statusError = null
                conflictPayload = null
                isCreatingNew = true
                uiStage = PartyUiStage.LOBBY
            },
            onAskAiForCuisine = onAskAiForCuisine,
        )
    }

    if (showManualMemberDialog && activeLocalSession != null) {
        val cityForSearch = sessionDetail?.session?.city ?: activeLocalSession.city
        val isEditingSelf = editingParticipant != null &&
            editingParticipant!!.nickname.trim().equals(resolvedMyNickname, ignoreCase = true)
        MemberEditorSheet(
            container = container,
            city = cityForSearch,
            existing = editingParticipant,
            isSelfMode = isEditingSelf,
            onDismiss = {
                showManualMemberDialog = false
                editingParticipant = null
            },
            onSave = { req ->
                scope.launch {
                    try {
                        val current = editingParticipant
                        if (current == null) {
                            container.api.addParticipant(
                                sessionId = activeLocalSession.sessionId,
                                organizerToken = activeLocalSession.organizerToken,
                                request = req,
                            )
                        } else {
                            container.api.updateParticipant(
                                sessionId = activeLocalSession.sessionId,
                                participantId = current.id,
                                organizerToken = activeLocalSession.organizerToken,
                                request = ParticipantPatchRequest(
                                    nickname = req.nickname,
                                    originName = req.originName,
                                    originGcj02Lat = req.originGcj02Lat,
                                    originGcj02Lng = req.originGcj02Lng,
                                    travelMode = req.travelMode,
                                    budgetMax = req.budgetMax,
                                    hardAvoidTags = req.hardAvoidTags,
                                    preferCategories = req.preferCategories,
                                    isActive = req.isActive,
                                ),
                            )
                            if (isEditingSelf) {
                                val normCity = LocationHelper.ensureCitySuffix(cityForSearch)
                                val updatedProfile = organizerProfile.copy(
                                    nickname = req.nickname,
                                    originName = req.originName,
                                    originAddress = if (organizerProfile.originName == req.originName &&
                                        organizerProfile.originCity == normCity
                                    ) {
                                        organizerProfile.originAddress
                                    } else {
                                        normCity
                                    },
                                    originCity = normCity,
                                    originGcj02Lat = req.originGcj02Lat,
                                    originGcj02Lng = req.originGcj02Lng,
                                    travelMode = req.travelMode,
                                    budgetMax = req.budgetMax,
                                    hardAvoidTags = req.hardAvoidTags,
                                    preferCategories = req.preferCategories,
                                )
                                organizerStore.saveProfile(updatedProfile)
                                organizerProfile = updatedProfile
                                val nowIso = OffsetDateTime.now().toString()
                                withContext(Dispatchers.IO) {
                                    container.dao.updateLocalSessionMyNickname(
                                        activeLocalSession.sessionId,
                                        req.nickname,
                                        nowIso,
                                    )
                                }
                            }
                        }
                        showManualMemberDialog = false
                        editingParticipant = null
                        refreshSession()
                    } catch (e: Exception) {
                        Toast.makeText(context, readablePartyError(e, "保存同伴信息失败"), Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    if (showSelfEditorSheet) {
        val sessionForJoin = if (selfEditorJoinsActiveSession) activeLocalSession else null
        val targetCity = if (sessionForJoin != null) {
            sessionDetail?.session?.city ?: sessionForJoin.city
        } else {
            createCity.ifBlank { "杭州市" }
        }
        val normTargetCity = LocationHelper.ensureCitySuffix(targetCity)
        val selfOriginOverride = if (sessionForJoin != null) {
            resolveOrganizerOriginForCity(
                targetCity = targetCity,
                lastKnownLocation = lastKnownLocation,
                profile = organizerProfile,
                pinnedQuickPlaces = pinnedQuickPlaces,
            )
        } else {
            resolvedCreateOrigin
        }
        MemberEditorSheet(
            container = container,
            city = targetCity,
            existing = organizerProfile.toDraftParticipantItem(
                sessionId = sessionForJoin?.sessionId ?: "draft",
                city = targetCity,
                originOverride = selfOriginOverride,
            ),
            isSelfMode = true,
            onDismiss = {
                showSelfEditorSheet = false
                selfEditorJoinsActiveSession = false
            },
            onSave = { req ->
                val updatedProfile = OrganizerProfile(
                    nickname = req.nickname.trim().ifBlank { DEFAULT_ORGANIZER_NICKNAME },
                    originName = req.originName.trim(),
                    originAddress = if (organizerProfile.originName == req.originName &&
                        organizerProfile.originCity == normTargetCity
                    ) {
                        organizerProfile.originAddress
                    } else {
                        normTargetCity
                    },
                    originCity = normTargetCity,
                    originGcj02Lat = req.originGcj02Lat,
                    originGcj02Lng = req.originGcj02Lng,
                    travelMode = req.travelMode,
                    budgetMax = req.budgetMax,
                    hardAvoidTags = req.hardAvoidTags,
                    preferCategories = req.preferCategories,
                )
                organizerStore.saveProfile(updatedProfile)
                organizerProfile = updatedProfile
                val pickedOrigin = GeoCandidate(
                    poiId = null,
                    name = req.originName.trim(),
                    address = updatedProfile.originAddress.orEmpty().ifBlank { normTargetCity },
                    district = normTargetCity,
                    gcj02Lat = req.originGcj02Lat,
                    gcj02Lng = req.originGcj02Lng,
                )

                if (sessionForJoin != null) {
                    scope.launch {
                        isSelfJoining = true
                        try {
                            when (
                                val res = tryAutoJoinOrganizer(
                                    container = container,
                                    sessionId = sessionForJoin.sessionId,
                                    organizerToken = sessionForJoin.organizerToken,
                                    profile = updatedProfile,
                                    origin = pickedOrigin,
                                    existingParticipants = sessionDetail?.participants.orEmpty(),
                                )
                            ) {
                                is OrganizerAutoJoinResult.Joined -> {
                                    Toast.makeText(context, "已保存资料并加入名单", Toast.LENGTH_SHORT).show()
                                    showSelfEditorSheet = false
                                    selfEditorJoinsActiveSession = false
                                    refreshSession()
                                }
                                OrganizerAutoJoinResult.AlreadyPresent -> {
                                    Toast.makeText(context, "资料已更新", Toast.LENGTH_SHORT).show()
                                    showSelfEditorSheet = false
                                    selfEditorJoinsActiveSession = false
                                    refreshSession()
                                }
                                OrganizerAutoJoinResult.SkippedNoOrigin -> {
                                    Toast.makeText(context, "请先选择出发地", Toast.LENGTH_SHORT).show()
                                }
                                is OrganizerAutoJoinResult.Failed -> {
                                    Toast.makeText(
                                        context,
                                        readablePartyError(res.error, "保存成功，但加入名单失败"),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        } finally {
                            isSelfJoining = false
                        }
                    }
                } else {
                    draftSelfOriginOverride = pickedOrigin
                    showSelfEditorSheet = false
                    selfEditorJoinsActiveSession = false
                }
            },
        )
    }

    // In-session WeChat text / screenshot import sheet
    if (showImportDrawer && activeLocalSession != null) {
        val cityForSearch = sessionDetail?.session?.city ?: activeLocalSession.city
        ChatImportBottomSheet(
            container = container,
            city = cityForSearch,
            sessionId = activeLocalSession.sessionId,
            organizerToken = activeLocalSession.organizerToken,
            onDismiss = { showImportDrawer = false },
            onImported = { rows ->
                scope.launch {
                    try {
                        val reqs = rows.map { row ->
                            ParticipantUpsertRequest(
                                nickname = row.nickname,
                                originName = row.originName,
                                originGcj02Lat = row.originLat ?: error("请先确认「${row.nickname}」的出发地"),
                                originGcj02Lng = row.originLng ?: error("请先确认「${row.nickname}」的出发地"),
                                travelMode = row.travelMode,
                                budgetMax = row.budgetMax,
                                hardAvoidTags = row.hardAvoidTags,
                                preferCategories = row.preferCategories,
                                isActive = true,
                                source = row.source,
                            )
                        }
                        container.api.batchAddParticipants(
                            sessionId = activeLocalSession.sessionId,
                            organizerToken = activeLocalSession.organizerToken,
                            request = BatchParticipantsRequest(replaceExisting = false, participants = reqs),
                        )
                        showImportDrawer = false
                        refreshSession()
                        Toast.makeText(context, "已导入 ${reqs.size} 位同伴", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, readablePartyError(e, "导入失败，请确认出发地"), Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    // Pre-session screenshot draft confirm sheet (only creates session when user confirms!)
    preSessionImport?.let { pending ->
        PreSessionDraftConfirmDialog(
            container = container,
            initial = pending,
            onDismiss = { preSessionImport = null },
            onConfirmCreateAndImport = { title, city, mode, rows ->
                scope.launch {
                    try {
                        val missing = rows.firstOrNull { it.originLat == null || it.originLng == null }
                        if (missing != null) {
                            Toast.makeText(context, "请先点选「${missing.nickname}」的出发地", Toast.LENGTH_SHORT).show()
                            return@launch
                        }
                        val normalizedTime = normalizeIsoWithOffset(createCustomDateTime)
                        val created = container.api.createSession(
                            CreateSessionRequest(
                                title = title.ifBlank { "周五小聚" },
                                city = city.ifBlank { "杭州市" },
                                targetTime = normalizedTime,
                                timeSlot = createTimeSlot,
                                mode = mode,
                            ),
                        )
                        container.setLastCity(created.session.city)
                        syncLocalSessionFromSummary(container, created.session, created.organizerToken)

                        if (rows.isNotEmpty()) {
                            container.api.batchAddParticipants(
                                sessionId = created.session.sessionId,
                                organizerToken = created.organizerToken,
                                request = BatchParticipantsRequest(
                                    replaceExisting = false,
                                    participants = rows.map { row ->
                                        ParticipantUpsertRequest(
                                            nickname = row.nickname,
                                            originName = row.originName,
                                            originGcj02Lat = row.originLat!!,
                                            originGcj02Lng = row.originLng!!,
                                            travelMode = row.travelMode,
                                            budgetMax = row.budgetMax,
                                            hardAvoidTags = row.hardAvoidTags,
                                            preferCategories = row.preferCategories,
                                            isActive = true,
                                            source = ParticipantSource.CHAT_IMAGE_AI,
                                        )
                                    },
                                ),
                            )
                        }
                        preSessionImport = null
                        isCreatingNew = false
                        container.setActiveSession(created.session.sessionId)
                        uiStage = PartyUiStage.LOBBY
                        Toast.makeText(context, "已创建聚会并导入 ${rows.size} 位同伴", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, readablePartyError(e, "发起聚会失败，请稍后重试"), Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    // QR Code modal
    if (showQrModal && activeLocalSession != null) {
        val rawJoinUrl = sessionDetail?.session?.joinUrl ?: activeLocalSession.joinUrl
        val serverBaseUrl by container.serverBaseUrl.collectAsState()
        val joinUrl = remember(rawJoinUrl, serverBaseUrl) {
            container.resolveReachableUrl(rawJoinUrl)
        }
        val qrBitmap = remember(joinUrl) { NativeHelpers.generateQrBitmap(joinUrl, 512) }
        Dialog(onDismissRequest = { showQrModal = false }) {
            Surface(
                shape = RoundedCornerShape(RadiusDialog),
                color = BgSurface,
                border = BorderStroke(1.dp, BorderHairline),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "当面扫码填表",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = sessionDetail?.session?.title ?: activeLocalSession.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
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
                        ) {
                            Text("暂无法生成二维码", color = TextSecondary)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    WarmPill(
                        text = "请用系统相机扫码，或复制链接到浏览器打开",
                        tone = WarmPillTone.Warn,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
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
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(joinUrl))
                                    context.startActivity(intent)
                                }.onFailure {
                                    Toast.makeText(context, "未找到可用浏览器", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    TextButton(
                        onClick = { showQrModal = false },
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .defaultMinSize(minHeight = 44.dp),
                    ) {
                        Text("关闭", color = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun PartyTopSwitcherBar(
    sessions: List<LocalSessionEntity>,
    activeSession: LocalSessionEntity?,
    menuExpanded: Boolean,
    onToggleMenu: (Boolean) -> Unit,
    onSelectSession: (LocalSessionEntity) -> Unit,
    onCreateNew: () -> Unit,
    onRefresh: (() -> Unit)?,
    onOpenDecisionWheel: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)) {
            Surface(
                shape = RoundedCornerShape(RadiusControl),
                color = BgSurface,
                border = BorderStroke(1.dp, BorderHairline),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(RoundedCornerShape(RadiusControl))
                    .clickable { onToggleMenu(true) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Group,
                        contentDescription = null,
                        tint = BrandPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = activeSession?.title ?: "新建聚会",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = "切换聚会",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { onToggleMenu(false) },
                containerColor = BgSurface,
            ) {
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, tint = BrandPrimary)
                            Text("新建聚会", color = BrandPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    },
                    onClick = onCreateNew,
                )
                if (sessions.isNotEmpty()) {
                    HorizontalDivider(color = BgSubtle)
                    sessions.forEach { item ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (item.sessionId == activeSession?.sessionId) BrandPrimary else TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${item.city} · ${statusLabel(item.status)} · ${NativeHelpers.formatIsoTimeShort(item.targetTime)}",
                                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                                        color = TextMuted,
                                    )
                                }
                            },
                            onClick = { onSelectSession(item) },
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(RadiusControl),
                color = BrandTint,
                border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.28f)),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(RoundedCornerShape(RadiusControl))
                    .clickable(onClick = onOpenDecisionWheel),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Casino,
                        contentDescription = null,
                        tint = BrandPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "今天吃什么",
                        style = MaterialTheme.typography.labelMedium,
                        color = BrandPrimary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            if (onRefresh != null) {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "刷新",
                        tint = TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateSessionLobbyContent(
    localSessionsCount: Int,
    title: String,
    onTitleChange: (String) -> Unit,
    city: String,
    onCityChange: (String) -> Unit,
    presetIndex: Int,
    onPresetSelect: (Int) -> Unit,
    customTargetTime: String,
    onCustomTargetTimeChange: (String) -> Unit,
    timeSlot: TimeSlot,
    onTimeSlotChange: (TimeSlot) -> Unit,
    mode: SessionMode,
    onModeChange: (SessionMode) -> Unit,
    expectedParticipants: Int?,
    onExpectedParticipantsChange: (Int?) -> Unit,
    includeSelf: Boolean,
    onIncludeSelfChange: (Boolean) -> Unit,
    organizerProfile: OrganizerProfile,
    resolvedOrigin: GeoCandidate?,
    sameCityPinnedPlaces: List<SavedQuickPlace>,
    isLocatingOrigin: Boolean,
    onLocateSelfOrigin: () -> Unit,
    onSelectQuickPlaceOrigin: (SavedQuickPlace) -> Unit,
    onEditSelfProfile: () -> Unit,
    isCreating: Boolean,
    isParsingImage: Boolean,
    errorMessage: String?,
    onDismissError: () -> Unit,
    onCancel: (() -> Unit)?,
    onPickScreenshot: () -> Unit,
    onCreate: () -> Unit,
) {
    val context = LocalContext.current
    var showCityPicker by remember { mutableStateOf(false) }
    val presetLabels = listOf("今晚 18:30", "明午 12:00", "周六 18:30")
    val friendlyTimeText = remember(customTargetTime) { formatFriendlyPartyTime(customTargetTime) }

    fun openDateTimePickers() {
        val currentLdt = parseIsoToLocalDateTimeOrNull(customTargetTime)
            ?: LocalDateTime.now(ZoneId.of("Asia/Shanghai")).withSecond(0).withNano(0)
        DatePickerDialog(
            context,
            { _, year, monthZeroBased, dayOfMonth ->
                TimePickerDialog(
                    context,
                    { _, hourOfDay, minute ->
                        onCustomTargetTimeChange(
                            buildIsoFromLocalDateTime(
                                year = year,
                                month = monthZeroBased + 1,
                                dayOfMonth = dayOfMonth,
                                hour = hourOfDay,
                                minute = minute,
                            ),
                        )
                    },
                    currentLdt.hour,
                    currentLdt.minute,
                    true,
                ).show()
            },
            currentLdt.year,
            currentLdt.monthValue - 1,
            currentLdt.dayOfMonth,
        ).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Quick scenario templates to eliminate cold empty-form feel
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "快捷模板",
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PARTY_QUICK_TEMPLATES.forEach { tpl ->
                    val isSelected = title == tpl.title && timeSlot == tpl.timeSlot && mode == tpl.mode
                    Surface(
                        shape = RoundedCornerShape(RadiusCard),
                        color = if (isSelected) BrandTint else BgSurface,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) BrandPrimary else BorderHairline,
                        ),
                        modifier = Modifier
                            .width(152.dp)
                            .defaultMinSize(minHeight = 84.dp)
                            .clip(RoundedCornerShape(RadiusCard))
                            .clickable {
                                onTitleChange(tpl.title)
                                onPresetSelect(tpl.presetTimeIndex)
                                onTimeSlotChange(tpl.timeSlot)
                                onModeChange(tpl.mode)
                                Toast.makeText(context, "已填入「${tpl.title}」", Toast.LENGTH_SHORT).show()
                            },
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            WarmPill(
                                text = tpl.badge,
                                tone = if (isSelected) WarmPillTone.Brand else WarmPillTone.Subtle,
                            )
                            Text(
                                text = tpl.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isSelected) BrandPrimary else TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tpl.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Screenshot pre-session quick import card (zero empty sessions!)
        PorcelainCard(
            backgroundColor = BrandTint,
            onClick = if (isParsingImage) null else onPickScreenshot,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(RadiusControl))
                        .background(BgSurface)
                        .border(1.dp, BorderHairline, RoundedCornerShape(RadiusControl)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isParsingImage) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = BrandPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Image,
                            contentDescription = null,
                            tint = BrandPrimary,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isParsingImage) "正在识别群聊截图…" else "上传微信群聊截图一键发起",
                        style = MaterialTheme.typography.titleMedium,
                        color = BrandPrimary,
                    )
                    Text(
                        text = "先预览提取名单，确认后再创建聚会",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        PorcelainCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GpInputField(
                    value = title,
                    onValueChange = onTitleChange,
                    label = "聚会名称",
                    placeholder = "例如：周五湖滨吃牛肉锅",
                    singleLine = true,
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "城市",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                    )
                    Surface(
                        shape = RoundedCornerShape(RadiusControl),
                        color = BgSubtle,
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 42.dp)
                            .clip(RoundedCornerShape(RadiusControl))
                            .clickable { showCityPicker = true },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = BrandPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = city.ifBlank { "请选择城市" },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (city.isBlank()) TextMuted else TextPrimary,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "切换",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BrandPrimary,
                                )
                                Icon(
                                    imageVector = Icons.Outlined.ChevronRight,
                                    contentDescription = null,
                                    tint = BrandPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "聚会时间",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        presetLabels.forEachIndexed { idx, label ->
                            GpChoiceChip(
                                text = label,
                                selected = presetIndex == idx,
                                onClick = { onPresetSelect(idx) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                minHeight = 36.dp,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(RadiusControl),
                        color = BgSubtle,
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 42.dp)
                            .clip(RoundedCornerShape(RadiusControl))
                            .clickable(onClick = ::openDateTimePickers),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = BrandPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = friendlyTimeText,
                                    style = MaterialTheme.typography.bodyMedium.tabularNums(),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "改时间 ▾",
                                style = MaterialTheme.typography.labelMedium,
                                color = BrandPrimary,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "时段",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TimeSlot.entries.forEach { slot ->
                            GpChoiceChip(
                                text = timeSlotLabel(slot),
                                selected = timeSlot == slot,
                                onClick = { onTimeSlotChange(slot) },
                                modifier = Modifier.weight(1f),
                                minHeight = 40.dp,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "这次怎么约",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                    )
                    GpSegmentedSwitch(
                        options = listOf("只吃顿饭", "吃完顺便玩"),
                        selectedIndex = if (mode == SessionMode.COMBO) 1 else 0,
                        onSelect = { idx ->
                            onModeChange(if (idx == 1) SessionMode.COMBO else SessionMode.DINING_ONLY)
                        },
                    )
                    Text(
                        text = if (mode == SessionMode.COMBO) {
                            "正餐 + 步行可达的咖啡/KTV/桌游/电影等"
                        } else {
                            "专心聚餐，按大家出发地找公平好店"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "预计人数",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EXPECTED_PARTICIPANT_PRESETS.forEach { preset ->
                            GpChoiceChip(
                                text = preset?.let { "${it}人" } ?: "不限",
                                selected = expectedParticipants == preset,
                                onClick = { onExpectedParticipantsChange(preset) },
                                minHeight = 36.dp,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                    Text(
                        text = "仅作凑局进度参考，临时多来朋友最多仍可加至 8 人",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        PorcelainCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "我的参与信息",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = if (includeSelf) "我也参加，自动加入名单" else "本次仅帮忙组织，暂不入列",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Switch(
                        checked = includeSelf,
                        onCheckedChange = onIncludeSelfChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = BrandPrimary,
                        ),
                    )
                }

                AnimatedVisibility(visible = includeSelf) {
                    val cleanNickname = organizerProfile.nickname.trim().ifBlank { DEFAULT_ORGANIZER_NICKNAME }
                    val isDefaultNickname = cleanNickname == DEFAULT_ORGANIZER_NICKNAME
                    val avoidSummary = if (organizerProfile.hardAvoidTags.isEmpty()) {
                        "无忌口"
                    } else {
                        organizerProfile.hardAvoidTags.joinToString("、") { hardAvoidLabel(it) }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HorizontalDivider(color = WarmStone.copy(alpha = 0.4f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = cleanNickname,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                GpMemberTag(text = "我", isSelf = true)
                                if (isDefaultNickname) {
                                    Text(
                                        text = "改为微信常用昵称 ›",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandPrimary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(RadiusTag))
                                            .clickable(onClick = onEditSelfProfile)
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                text = "改资料",
                                style = MaterialTheme.typography.labelMedium,
                                color = BrandPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(RadiusControl))
                                    .clickable(onClick = onEditSelfProfile)
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = if (resolvedOrigin != null) BrandPrimary else TextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = resolvedOrigin?.name
                                    ?: "未选「${city.ifBlank { "当前城市" }}」出发地",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (resolvedOrigin != null) TextPrimary else TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "${travelModeLabel(organizerProfile.travelMode)} · 人均≤¥${organizerProfile.budgetMax} · $avoidSummary",
                            style = MaterialTheme.typography.bodySmall.tabularNums(),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GpChoiceChip(
                                text = if (isLocatingOrigin) "定位中…" else "当前定位",
                                selected = false,
                                enabled = !isLocatingOrigin,
                                onClick = onLocateSelfOrigin,
                                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                                minHeight = 36.dp,
                            )
                            sameCityPinnedPlaces.forEach { place ->
                                GpChoiceChip(
                                    text = place.label,
                                    selected = resolvedOrigin?.name == place.name &&
                                        resolvedOrigin.gcj02Lat == place.gcj02Lat &&
                                        resolvedOrigin.gcj02Lng == place.gcj02Lng,
                                    onClick = { onSelectQuickPlaceOrigin(place) },
                                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                                    minHeight = 36.dp,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            DismissibleErrorBanner(
                message = errorMessage,
                onDismiss = onDismissError,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (onCancel != null) {
                SecondaryActionButton(
                    text = "返回当前聚会",
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                )
            }
            HeroActionButton(
                text = if (isCreating) "创建中…" else "发起聚会",
                onClick = onCreate,
                enabled = !isCreating,
                modifier = Modifier.weight(1.4f),
            )
        }

        Spacer(Modifier.height(16.dp))
    }

    if (showCityPicker) {
        CityPickerSheet(
            currentCity = city,
            onSelectCity = { picked ->
                onCityChange(picked)
                showCityPicker = false
            },
            onDismiss = { showCityPicker = false },
        )
    }
}

@Composable
private fun Stage1LobbyContent(
    localSession: LocalSessionEntity,
    detail: SessionDetailResponse?,
    myNickname: String,
    isSelfJoining: Boolean,
    plansAvailable: Boolean,
    isLoading: Boolean,
    isAutoSyncing: Boolean,
    isGenerating: Boolean,
    isFinishingProgress: Boolean,
    generatingJob: GenerationJobResponse?,
    conflictPayload: ConflictPayload?,
    errorMessage: String?,
    onDismissError: () -> Unit,
    onRetry: () -> Unit,
    onDismissConflict: () -> Unit,
    onApplyRelaxation: (RelaxationPatch) -> Unit,
    onJoinSelf: () -> Unit,
    onOpenAddMember: () -> Unit,
    onEditMember: (ParticipantItem) -> Unit,
    onToggleMemberActive: (ParticipantItem, Boolean) -> Unit,
    onDeleteMember: (ParticipantItem) -> Unit,
    onOpenImportDrawer: () -> Unit,
    onCopyInviteLink: () -> Unit,
    onCopyInviteCopy: () -> Unit,
    onOpenQrModal: () -> Unit,
    onOpenEditSession: () -> Unit,
    onViewPlans: () -> Unit,
    onStartGenerate: () -> Unit,
) {
    val participants = detail?.participants.orEmpty()
    val activeCount = participants.count { it.isActive }
    val session = detail?.session
    val effectiveStatus = session?.status
        ?: runCatching { SessionStatus.valueOf(localSession.status) }.getOrDefault(SessionStatus.COLLECTING)
    val canEditSession = effectiveStatus == SessionStatus.COLLECTING || effectiveStatus == SessionStatus.GENERATED
    val effectiveExpected = if (session != null) {
        session.expectedParticipants
    } else {
        localSession.expectedParticipants
    }
    val progressState = computePartyProgress(
        activeCount = activeCount,
        totalCount = participants.size,
        expectedParticipants = effectiveExpected,
    )
    val isSelfJoined = isOrganizerInParticipants(participants, myNickname)
    val generationStartMs = remember(isGenerating) {
        if (isGenerating) System.nanoTime() / 1_000_000L else 0L
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Signature receipt session overview card
            item {
                val receiptCode = (session?.shareCode ?: localSession.shareCode)
                    .trim()
                    .takeIf { it.isNotEmpty() }
                    ?.let { "NO.${it.take(8).uppercase()}" }
                val modeLabel = if ((session?.mode?.name ?: localSession.mode) == "COMBO") {
                    "吃完顺便玩"
                } else {
                    "只吃顿饭"
                }
                val stampText = if (effectiveStatus == SessionStatus.COLLECTING) {
                    "收集中"
                } else {
                    statusLabel(effectiveStatus.name)
                }
                val stampTint = when (effectiveStatus) {
                    SessionStatus.COLLECTING -> HeroAccent
                    SessionStatus.COMPLETED -> TextMuted
                    else -> GatherPointThemeTokens.extendedColors.safeFg
                }
                val countLabel = if (effectiveExpected != null && effectiveExpected > 0) {
                    "${participants.size}/$effectiveExpected"
                } else {
                    "$activeCount/${participants.size}"
                }

                ReceiptCard(
                    showTopTeeth = true,
                    showBottomTeeth = true,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Masthead
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "聚点 · 聚会清单",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                ),
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (receiptCode != null) {
                                Text(
                                    text = receiptCode,
                                    style = MaterialTheme.typography.labelSmall.monoTabularNums(),
                                    color = TextMuted,
                                    maxLines = 1,
                                )
                            }
                            if (canEditSession) {
                                Surface(
                                    shape = RoundedCornerShape(RadiusControl),
                                    color = BgSubtle,
                                    border = BorderStroke(1.dp, BorderHairline),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 32.dp)
                                        .clip(RoundedCornerShape(RadiusControl))
                                        .clickable(onClick = onOpenEditSession),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = "编辑聚会",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = "编辑",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }

                        ReceiptDashedDivider()

                        // Title + stamp badge
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = session?.title ?: localSession.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            ReceiptStampBadge(
                                text = stampText,
                                tint = stampTint,
                            )
                        }

                        // Key-value receipt ledger
                        ReceiptLedgerBox {
                            ReceiptLedgerRow(
                                label = "城市",
                                value = session?.city ?: localSession.city,
                            )
                            ReceiptLedgerRow(
                                label = "时间",
                                value = NativeHelpers.formatIsoTimeShort(session?.targetTime ?: localSession.targetTime),
                                showTopDivider = true,
                            )
                            ReceiptLedgerRow(
                                label = "玩法",
                                value = modeLabel,
                                valueColor = BrandPrimary,
                                showTopDivider = true,
                            )
                            if (detail?.weatherSnapshot != null) {
                                val w = detail.weatherSnapshot
                                ReceiptLedgerRow(
                                    label = "天气",
                                    value = "${w.text} ${w.tempC.toInt()}°",
                                    valueColor = if (w.isRainyOrExtreme) {
                                        GatherPointThemeTokens.extendedColors.warnFg
                                    } else {
                                        GatherPointThemeTokens.extendedColors.safeFg
                                    },
                                    showTopDivider = true,
                                )
                            }
                            ReceiptLedgerRow(
                                label = "当前人数",
                                value = countLabel,
                                isMonoValue = true,
                                showTopDivider = true,
                            )
                        }

                        if (detail?.weatherSnapshot != null && detail.weatherSnapshot.advice.isNotBlank()) {
                            val w = detail.weatherSnapshot
                            WarmPill(
                                text = w.advice,
                                tone = if (w.isRainyOrExtreme) WarmPillTone.Warn else WarmPillTone.Safe,
                            )
                        }

                        ReceiptDashedDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SecondaryActionButton(
                                text = "复制链接",
                                onClick = onCopyInviteLink,
                                leadingIcon = Icons.Outlined.ContentCopy,
                                modifier = Modifier.weight(1f),
                            )
                            SecondaryActionButton(
                                text = "扫码填表",
                                onClick = onOpenQrModal,
                                leadingIcon = Icons.Outlined.QrCode2,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        SecondaryActionButton(
                            text = "复制催填文案",
                            onClick = onCopyInviteCopy,
                            leadingIcon = Icons.Outlined.Group,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Quick import entry
            item {
                PorcelainCard(
                    backgroundColor = BrandTint,
                    onClick = onOpenImportDrawer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = BrandPrimary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "导入群聊文字 / 截图",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = BrandPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "自动提取出发地、预算和忌口，确认后再加入名单",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            }

            // View generated plans shortcut when returning to lobby
            if (plansAvailable) {
                item {
                    PorcelainCard(
                        backgroundColor = GatherPointThemeTokens.extendedColors.safeBg,
                        onClick = onViewPlans,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "已有算好的公平方案",
                                style = MaterialTheme.typography.titleMedium,
                                color = GatherPointThemeTokens.extendedColors.safeFg,
                            )
                            Text(
                                text = "去查看 ›",
                                style = MaterialTheme.typography.labelLarge,
                                color = GatherPointThemeTokens.extendedColors.safeFg,
                            )
                        }
                    }
                }
            }

            // Async generation progress card (visible immediately on click with slow-first fake curve)
            if (isGenerating) {
                item(key = "generation_progress") {
                    PartyGenerationProgressCard(
                        backendStage = generatingJob?.stage,
                        backendStageMessage = generatingJob?.stageMessage,
                        backendProgressPercent = generatingJob?.progressPercent ?: 0,
                        isFinishing = isFinishingProgress,
                        startedAtMs = generationStartMs,
                    )
                }
            }

            // Conflict relaxation card (up to 3 actionable buttons!)
            if (conflictPayload != null) {
                item {
                    PorcelainCard(
                        backgroundColor = GatherPointThemeTokens.extendedColors.warnBg,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = GatherPointThemeTokens.extendedColors.warnFg,
                                    )
                                    Text(
                                        text = "当前条件暂时凑不出合适好店",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = GatherPointThemeTokens.extendedColors.warnFg,
                                    )
                                }
                                IconButton(onClick = onDismissConflict, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = TextSecondary)
                                }
                            }
                            Text(
                                text = conflictPayload.reason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                            )
                            conflictPayload.relaxationOptions.take(3).forEach { opt ->
                                PrimaryActionButton(
                                    text = opt.label,
                                    onClick = { onApplyRelaxation(opt.patchPayload) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            // Dismissible error notice with retry
            if (!errorMessage.isNullOrBlank()) {
                item {
                    DismissibleErrorBanner(
                        message = errorMessage,
                        onDismiss = onDismissError,
                        onRetry = onRetry,
                    )
                }
            }

            // Progress & members header
            item {
                PorcelainCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = progressState.label,
                                    style = MaterialTheme.typography.titleMedium.tabularNums(),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (isAutoSyncing && participants.isNotEmpty()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(GatherPointThemeTokens.extendedColors.safeFg),
                                        )
                                        Text(
                                            text = "自动同步中",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted,
                                        )
                                    }
                                }
                            }
                            TextButton(
                                onClick = onOpenAddMember,
                                modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("添加同伴", color = BrandPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { progressState.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(RadiusTag)),
                            color = BrandPrimary,
                            trackColor = BgSubtle,
                        )
                        if (!isSelfJoined && !(isLoading && participants.isEmpty())) {
                            Surface(
                                shape = RoundedCornerShape(RadiusControl),
                                color = BrandTint.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(RadiusControl))
                                    .clickable(enabled = !isSelfJoining, onClick = onJoinSelf),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "你还没在名单里",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                    )
                                    Text(
                                        text = if (isSelfJoining) "加入中…" else "把我加入名单 ›",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = BrandPrimary,
                                    )
                                }
                            }
                        }
                        if (isLoading && participants.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = BrandPrimary, modifier = Modifier.size(28.dp))
                            }
                        } else if (participants.isEmpty()) {
                            Text(
                                text = "还没有人加入，点「把我加入名单」、导入群聊或分享链接邀请大家填写。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            }

            items(participants, key = { it.id }) { member ->
                val isSelf = member.nickname.trim().equals(myNickname.trim(), ignoreCase = true)
                ParticipantRowCard(
                    member = member,
                    isSelf = isSelf,
                    onEdit = { onEditMember(member) },
                    onToggleActive = { checked -> onToggleMemberActive(member, checked) },
                    onDelete = { onDeleteMember(member) },
                )
            }
        }

        // Sticky bottom CTA
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter),
            color = BgCanvas.copy(alpha = 0.96f),
            shadowElevation = 0.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(thickness = 1.dp, color = BorderHairline)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    val canGenerate = canStartPlanGeneration(activeCount)
                    HeroActionButton(
                        text = startPlanButtonLabel(activeCount, isGenerating),
                        onClick = onStartGenerate,
                        enabled = !isGenerating && canGenerate,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ParticipantRowCard(
    member: ParticipantItem,
    isSelf: Boolean = false,
    onEdit: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    PorcelainCard(
        backgroundColor = if (member.isActive) BgSurface else BgSubtle,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (member.isActive) BrandTint else BorderHairline),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = member.nickname.take(1).ifBlank { "友" },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (member.isActive) BrandPrimary else TextSecondary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = member.nickname,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (member.isActive) TextPrimary else TextMuted,
                        )
                        if (isSelf) {
                            GpMemberTag(text = "我", isSelf = true)
                        }
                        WarmPill(text = sourceLabel(member.source), tone = WarmPillTone.Subtle)
                    }
                    Text(
                        text = "${member.originName} · ${travelModeLabel(member.travelMode)} · 人均≤¥${member.budgetMax}",
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = member.isActive,
                    onCheckedChange = onToggleActive,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = BrandPrimary,
                    ),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (member.hardAvoidTags.isEmpty()) {
                        WarmPill(text = "无忌口", tone = WarmPillTone.Safe)
                    } else {
                        member.hardAvoidTags.forEach { tag ->
                            WarmPill(text = hardAvoidLabel(tag), tone = WarmPillTone.Danger)
                        }
                    }
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Edit, contentDescription = "编辑", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "移除", tint = TextMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatImportBottomSheet(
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            GpSheetHeader(
                title = "快速导入群聊",
                subtitle = "识别文字或截图中的出发地、预算与忌口",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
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
                                isParsing = true
                                parseError = null
                                try {
                                    val res = container.api.parseWeChatText(
                                        sessionId = sessionId,
                                        organizerToken = organizerToken,
                                        request = ParseChatRequest(rawText = rawText.trim()),
                                    )
                                    drafts = res.drafts.map { it.toDraftRowState(ParticipantSource.CHAT_AI) }
                                    if (drafts.isEmpty()) parseError = "没识别到明确的成员，请补全昵称和出发地"
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (e: Exception) {
                                    parseError = readablePartyError(e, "文字解析暂不可用")
                                } finally {
                                    isParsing = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    PrimaryActionButton(
                        text = if (isParsing) "正在识别截图…" else "选择群聊截图（仅本次识别）",
                        enabled = !isParsing,
                        leadingIcon = Icons.Outlined.Image,
                        onClick = {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (!parseError.isNullOrBlank()) {
                    WarmPill(text = parseError!!, tone = WarmPillTone.Warn, leadingIcon = Icons.Outlined.WarningAmber)
                }

                if (drafts.isNotEmpty()) {
                    Text(
                        text = "预览提取结果（共 ${drafts.size} 人）",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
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
        val target = drafts.getOrNull(idx)
        if (target != null) {
            LandmarkSearchDialog(
                container = container,
                city = city,
                initialKeyword = target.originText.ifBlank { target.originName },
                onDismiss = { pickingIndex = null },
                onSelect = { candidate ->
                    drafts = drafts.mapIndexed { i, r ->
                        if (i == idx) {
                            r.copy(
                                originName = candidate.name,
                                originLat = candidate.gcj02Lat,
                                originLng = candidate.gcj02Lng,
                            )
                        } else r
                    }
                    pickingIndex = null
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreSessionDraftConfirmDialog(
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            GpSheetHeader(
                title = "确认截图识别结果",
                subtitle = "核对名称、城市与出发地后再发起聚会",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                GpInputField(
                    value = title,
                    onValueChange = { title = it },
                    label = "聚会名称",
                    placeholder = "例如：周五小聚",
                    singleLine = true,
                )

                Surface(
                    shape = RoundedCornerShape(RadiusControl),
                    color = BgSubtle,
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(RadiusControl))
                        .clickable { showCityPicker = true },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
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
                    Text(
                        text = "识别到 ${rows.size} 位同伴",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                    )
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
        CityPickerSheet(
            currentCity = city,
            onSelectCity = { picked ->
                city = picked
                showCityPicker = false
            },
            onDismiss = { showCityPicker = false },
        )
    }

    pickingIndex?.let { idx ->
        val target = rows.getOrNull(idx)
        if (target != null) {
            LandmarkSearchDialog(
                container = container,
                city = city,
                initialKeyword = target.originText.ifBlank { target.originName },
                onDismiss = { pickingIndex = null },
                onSelect = { candidate ->
                    rows = rows.mapIndexed { i, r ->
                        if (i == idx) {
                            r.copy(
                                originName = candidate.name,
                                originLat = candidate.gcj02Lat,
                                originLng = candidate.gcj02Lng,
                            )
                        } else r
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
    val pillFg = if (needsOrigin) GatherPointThemeTokens.extendedColors.warnFg else GatherPointThemeTokens.extendedColors.safeFg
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
                    color = if (needsOrigin) GatherPointThemeTokens.extendedColors.warnBg else GatherPointThemeTokens.extendedColors.safeBg,
                    border = BorderStroke(1.dp, pillFg.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(RadiusTag))
                        .clickable(onClick = onPickOrigin),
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
private fun DismissibleErrorBanner(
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
                    Text("重试", style = MaterialTheme.typography.labelMedium, color = ext.dangerFg, fontWeight = FontWeight.SemiBold)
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

@Composable
internal fun WarmSegmentedTwoWay(
    leftLabel: String,
    rightLabel: String,
    selectedRight: Boolean,
    onSelectRight: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(BgSubtle, RoundedCornerShape(RadiusControl))
            .border(1.dp, BorderHairline, RoundedCornerShape(RadiusControl))
            .padding(3.dp),
    ) {
        listOf(false to leftLabel, true to rightLabel).forEach { (isRight, label) ->
            val selected = selectedRight == isRight
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(RadiusTag))
                    .background(if (selected) BgSurface else Color.Transparent)
                    .let { base ->
                        if (selected) base.border(1.dp, BorderHairline, RoundedCornerShape(RadiusTag)) else base
                    }
                    .clickable { onSelectRight(isRight) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) TextPrimary else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun warmTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = BrandPrimary,
    unfocusedBorderColor = Color(0xFFD6CFC4),
    focusedContainerColor = BgSurface,
    unfocusedContainerColor = BgSubtle,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = BrandPrimary,
)

@Composable
internal fun warmFilterChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = BgSubtle,
    labelColor = TextSecondary,
    selectedContainerColor = BrandTint,
    selectedLabelColor = BrandPrimary,
)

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

internal fun categoryGroupLabel(group: CategoryGroup): String = when (group) {
    CategoryGroup.DINING -> "正餐"
    CategoryGroup.ENTERTAINMENT -> "饭后去处"
    CategoryGroup.LIGHT_SOCIAL -> "轻社交"
}

private fun statusLabel(status: String): String = when (status) {
    "COLLECTING" -> "征集中"
    "GENERATED" -> "待确定"
    "CONFIRMED" -> "已确定"
    "COMPLETED" -> "已结束"
    else -> "进行中"
}

private fun ParticipantDraft.toDraftRowState(source: ParticipantSource): DraftRowState = DraftRowState(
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

private fun defaultTargetTimeIso(presetIndex: Int): String {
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
            val ldt = java.time.LocalDateTime.parse(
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
