package com.gatherpoint.mvp.feature.party

import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.gatherpoint.mvp.core.database.ConfirmedPlanSnapshotEntity
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.network.ConflictPayload
import com.gatherpoint.mvp.core.network.EphemeralImageEncoder
import com.gatherpoint.mvp.core.network.GenerationJobResponse
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.ParticipantItem
import com.gatherpoint.mvp.core.network.ParticipantPatchRequest
import com.gatherpoint.mvp.core.network.ParticipantSource
import com.gatherpoint.mvp.core.network.PlansResultBundle
import com.gatherpoint.mvp.core.network.RecommendationPlan
import com.gatherpoint.mvp.core.network.RelaxationPatch
import com.gatherpoint.mvp.core.network.SessionDetailResponse
import com.gatherpoint.mvp.core.network.SessionMode
import com.gatherpoint.mvp.core.network.SessionStatus
import com.gatherpoint.mvp.core.network.SwapPlanRequest
import com.gatherpoint.mvp.core.network.SwapTarget
import com.gatherpoint.mvp.core.network.TimeSlot
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.DEFAULT_ORGANIZER_NICKNAME
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.OrganizerProfileStore
import com.gatherpoint.mvp.core.ui.QuickPlacesStore
import com.gatherpoint.mvp.core.ui.resolveOrganizerOriginForCity
import com.gatherpoint.mvp.core.ui.tryAutoJoinOrganizer
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime

private enum class PartyUiStage {
    LOBBY,
    PLANS,
    ESCORT,
}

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

    var isParsingPreSessionImage by remember { mutableStateOf(false) }
    var preSessionImport by remember { mutableStateOf<PendingPreSessionImport?>(null) }

    LaunchedEffect(pendingDestination, pendingTargetDateIso) {
        if (pendingDestination != null) {
            val (destCity, destName) = pendingDestination
            if (destCity.isNotBlank()) createCity = destCity
            if (destName.isNotBlank()) createTitle = if (destName.contains("·")) destName else "去${destName}小聚"
            if (!pendingTargetDateIso.isNullOrBlank()) {
                createTimePresetIndex = -1
                createCustomDateTime = "${pendingTargetDateIso.trim()}T18:30:00${OffsetDateTime.now().offset}"
            }
            statusError = null; conflictPayload = null; isCreatingNew = true; uiStage = PartyUiStage.LOBBY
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
        if (targetSession != null && (targetSession.status == SessionStatus.CONFIRMED.name || targetSession.status == SessionStatus.COMPLETED.name)) {
            withContext(Dispatchers.IO) { container.dao.getConfirmedSnapshot(targetSession.sessionId) }?.let { snap ->
                confirmedSnapshot = snap; uiStage = PartyUiStage.ESCORT
            }
        }
        onConsumePendingOpenParty()
    }

    LaunchedEffect(activeLocalSession?.sessionId) {
        val current = activeLocalSession
        if (current == null) {
            sessionDetail = null; plansBundle = null; confirmedSnapshot = null
            selectedPlanId = null; conflictPayload = null; uiStage = PartyUiStage.LOBBY
            return@LaunchedEffect
        }
        if (activeSessionId != current.sessionId) container.setActiveSession(current.sessionId)
        val localSnap = withContext(Dispatchers.IO) { container.dao.getConfirmedSnapshot(current.sessionId) }
        confirmedSnapshot = localSnap
        if (localSnap != null && (current.status == SessionStatus.CONFIRMED.name || current.status == SessionStatus.COMPLETED.name)) {
            uiStage = PartyUiStage.ESCORT
        }
        statusError = null; conflictPayload = null; isLoadingDetail = true
        try {
            val fetched = fetchSessionDetailWithOptionalPlans(
                container, current.sessionId, current.organizerToken, selectedPlanId, includeCompletedPlans = true,
            )
            sessionDetail = fetched.detail
            when (fetched.detail.session.status) {
                SessionStatus.CONFIRMED, SessionStatus.COMPLETED -> {
                    uiStage = PartyUiStage.ESCORT
                    fetched.plansBundle?.let { plansBundle = it }
                    selectedPlanId = fetched.selectedPlanId
                }
                SessionStatus.GENERATED -> {
                    uiStage = PartyUiStage.PLANS
                    fetched.plansBundle?.let { plansBundle = it }
                    selectedPlanId = fetched.selectedPlanId
                }
                SessionStatus.COLLECTING -> {
                    uiStage = PartyUiStage.LOBBY; plansBundle = null
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            if (confirmedSnapshot != null) {
                uiStage = PartyUiStage.ESCORT; statusError = "当前离线，已展示本地保存的方案"
            } else {
                statusError = "暂无法拉取聚会详情，请检查网络后重试"
            }
        } finally {
            isLoadingDetail = false
        }
    }

    LaunchedEffect(activeLocalSession?.sessionId, uiStage, isCreatingNew, isGenerating) {
        val current = activeLocalSession ?: return@LaunchedEffect
        if (uiStage != PartyUiStage.LOBBY || isCreatingNew || isGenerating) return@LaunchedEffect
        while (true) {
            delay(8_000L)
            val currentStatus = sessionDetail?.session?.status
            if (currentStatus != null && currentStatus != SessionStatus.COLLECTING) break
            if (currentStatus == SessionStatus.COLLECTING) {
                val previousCount = sessionDetail?.participants?.size
                try {
                    val detail = container.api.getSessionDetail(current.sessionId, current.organizerToken)
                    sessionDetail = detail
                    syncLocalSessionFromSummary(container, detail.session, current.organizerToken)
                    if (previousCount != detail.participants.size) {
                        Log.i("GatherPointParty", "lobby_auto_sync session=${current.sessionId} participants=${detail.participants.size}")
                    }
                    if (detail.session.status != SessionStatus.COLLECTING) break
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
            isLoadingDetail = true; statusError = null
            try {
                val fetched = fetchSessionDetailWithOptionalPlans(
                    container, current.sessionId, current.organizerToken, selectedPlanId, includeCompletedPlans = false,
                )
                sessionDetail = fetched.detail
                fetched.plansBundle?.let { plansBundle = it; selectedPlanId = fetched.selectedPlanId }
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
        if (recoveryEpoch > 0 && activeLocalSession != null && !isCreatingNew) refreshSession()
    }

    fun triggerPlanGeneration(forceRecalculate: Boolean = false, relaxationPatch: RelaxationPatch? = null) {
        val current = activeLocalSession ?: return
        if (isGenerating) return
        scope.launch {
            isGenerating = true; isFinishingProgress = false
            statusError = null; conflictPayload = null; generatingJob = null
            try {
                when (
                    val outcome = runPlanGenerationJob(
                        container = container,
                        sessionId = current.sessionId,
                        organizerToken = current.organizerToken,
                        merchantPrefs = merchantPrefs,
                        forceRecalculate = forceRecalculate,
                        relaxationPatch = relaxationPatch,
                        finishRampMs = GENERATION_FINISH_RAMP_MS,
                        onJobProgress = { generatingJob = it },
                        onFinishingRamp = { isFinishingProgress = true },
                    )
                ) {
                    is PlanGenerationOutcome.Succeeded -> {
                        plansBundle = outcome.bundle
                        selectedPlanId = outcome.bundle.plans.firstOrNull()?.planId
                        outcome.refreshedDetail?.let { sessionDetail = it }
                        uiStage = PartyUiStage.PLANS
                    }
                    is PlanGenerationOutcome.Conflict -> conflictPayload = outcome.payload
                    is PlanGenerationOutcome.Failed -> statusError = outcome.message
                    PlanGenerationOutcome.Ignored -> Unit
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                statusError = readablePartyError(e, "暂时没法开始计算，请确认至少有 1 位有效同伴且网络正常")
            } finally {
                isFinishingProgress = false; isGenerating = false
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
                    current.sessionId, plan.planId, current.organizerToken,
                    SwapPlanRequest(target, merchantPrefs.filter { it.verdict == "BLACKLIST" }.map { it.poiId }),
                )
                plansBundle = plansBundle?.let { old -> old.copy(plans = old.plans.map { if (it.planId == plan.planId) res.plan else it }) }
                val label = if (target == SwapTarget.DINING) "已换一家正餐" else "已换一家饭后去处"
                Toast.makeText(context, "$label，还剩 ${res.remainingCandidatesCount} 家备选", Toast.LENGTH_SHORT).show()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Toast.makeText(context, readablePartyError(e, "暂时没有更多可替换的店了"), Toast.LENGTH_SHORT).show()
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
                val outcome = confirmAndPersistSessionPlan(
                    container, context, current.sessionId, current.organizerToken, plan.planId, plansBundle,
                )
                confirmedSnapshot = outcome.snapshot
                sessionDetail = outcome.refreshedDetail ?: sessionDetail?.copy(session = outcome.updatedSession)
                selectedPlanId = outcome.confirmedPlan.planId
                plansBundle = plansBundle?.let { old ->
                    old.copy(plans = old.plans.map { if (it.planId == outcome.confirmedPlan.planId) outcome.confirmedPlan else it })
                }
                uiStage = PartyUiStage.ESCORT
                Toast.makeText(context, "已确定方案，快发海报到群里吧", Toast.LENGTH_SHORT).show()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Toast.makeText(context, readablePartyError(e, "确定方案失败，请稍后重试"), Toast.LENGTH_SHORT).show()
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
            isParsingPreSessionImage = true; statusError = null
            try {
                val deviceId = container.getOrEnsureDeviceId()
                val jpegBytes = withContext(Dispatchers.IO) { EphemeralImageEncoder.encodeUriToJpegBytes(context.contentResolver, uri) }
                val resp = container.api.parseChatImage(
                    image = EphemeralImageEncoder.toImageMultipartPart(jpegBytes),
                    city = EphemeralImageEncoder.toTextRequestBody(createCity.ifBlank { "杭州市" }),
                    sessionId = null, deviceId = deviceId, organizerToken = null,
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
        else pinnedQuickPlaces.filter { it.city.isNotBlank() && LocationHelper.ensureCitySuffix(it.city) == normalizedCreateCity }
    }
    val resolvedCreateOrigin = remember(normalizedCreateCity, lastKnownLocation, organizerProfile, pinnedQuickPlaces, draftSelfOriginOverride) {
        val override = draftSelfOriginOverride?.takeIf {
            normalizedCreateCity.isNotEmpty() && it.district.isNotBlank() && LocationHelper.ensureCitySuffix(it.district) == normalizedCreateCity
        }
        override ?: resolveOrganizerOriginForCity(createCity, lastKnownLocation, organizerProfile, pinnedQuickPlaces)
    }

    LaunchedEffect(effectiveShowCreate, isTabActive, normalizedCreateCity, resolvedCreateOrigin) {
        if (!effectiveShowCreate || !isTabActive || normalizedCreateCity.isEmpty()) return@LaunchedEffect
        if (resolvedCreateOrigin != null || silentCreateLocateAttemptedForCity == normalizedCreateCity) return@LaunchedEffect
        if (!LocationHelper.hasLocationPermission(context)) return@LaunchedEffect
        silentCreateLocateAttemptedForCity = normalizedCreateCity
        locateCurrentOriginCandidate(container, context, createCity)
    }

    val resolvedMyNickname = remember(activeLocalSession?.myNickname, organizerProfile.nickname) {
        activeLocalSession?.myNickname?.trim()?.takeIf { it.isNotEmpty() }
            ?: organizerProfile.nickname.trim().ifBlank { DEFAULT_ORGANIZER_NICKNAME }
    }

    Column(modifier = Modifier.fillMaxSize().background(BgCanvas)) {
        if (effectiveShowCreate || uiStage != PartyUiStage.PLANS) {
            PartyTopSwitcherBar(
                sessions = localSessions,
                activeSession = if (effectiveShowCreate) null else activeLocalSession,
                menuExpanded = isSessionMenuExpanded,
                onToggleMenu = { isSessionMenuExpanded = it },
                onSelectSession = { chosen ->
                    isSessionMenuExpanded = false; statusError = null; conflictPayload = null; isCreatingNew = false
                    scope.launch { container.setActiveSession(chosen.sessionId) }
                },
                onCreateNew = {
                    isSessionMenuExpanded = false; statusError = null; conflictPayload = null
                    isCreatingNew = true; uiStage = PartyUiStage.LOBBY
                },
                onRefresh = if (!effectiveShowCreate) ::refreshSession else null,
                onOpenDecisionWheel = { showDecisionWheel = true },
                isRefreshing = isLoadingDetail,
            )
        }

        when {
            effectiveShowCreate -> CreateSessionLobbyContent(
                title = createTitle, onTitleChange = { createTitle = it },
                city = createCity, onCityChange = { createCity = it },
                presetIndex = createTimePresetIndex,
                onPresetSelect = { idx -> createTimePresetIndex = idx; createCustomDateTime = defaultTargetTimeIso(idx) },
                customTargetTime = createCustomDateTime,
                onCustomTargetTimeChange = { createCustomDateTime = it; createTimePresetIndex = -1 },
                timeSlot = createTimeSlot, onTimeSlotChange = { createTimeSlot = it },
                mode = createMode, onModeChange = { createMode = it },
                expectedParticipants = createExpectedParticipants, onExpectedParticipantsChange = { createExpectedParticipants = it },
                includeSelf = includeSelfOnCreate, onIncludeSelfChange = { includeSelfOnCreate = it },
                organizerProfile = organizerProfile, resolvedOrigin = resolvedCreateOrigin,
                sameCityPinnedPlaces = sameCityPinnedPlaces, isLocatingOrigin = isSelfLocating,
                onLocateSelfOrigin = {
                    if (isSelfLocating) return@CreateSessionLobbyContent
                    scope.launch {
                        isSelfLocating = true
                        try {
                            val located = locateCurrentOriginCandidate(container, context, createCity)
                            if (located.candidate != null) {
                                val targetNorm = LocationHelper.ensureCitySuffix(createCity)
                                if (located.detectedCity != null && located.detectedCity != targetNorm) {
                                    Toast.makeText(context, "当前定位在${located.detectedCity}，请点「改资料」选${targetNorm}出发地", Toast.LENGTH_SHORT).show()
                                } else {
                                    draftSelfOriginOverride = located.candidate.copy(district = targetNorm)
                                }
                            } else {
                                Toast.makeText(context, located.fallbackReason ?: "未获取到定位，请点「改资料」选点", Toast.LENGTH_SHORT).show()
                            }
                        } finally { isSelfLocating = false }
                    }
                },
                onSelectQuickPlaceOrigin = { place ->
                    draftSelfOriginOverride = place.toGeoCandidate().copy(district = LocationHelper.ensureCitySuffix(createCity))
                },
                onEditSelfProfile = { selfEditorJoinsActiveSession = false; showSelfEditorSheet = true },
                isCreating = isCreatingSession, isParsingImage = isParsingPreSessionImage,
                errorMessage = statusError, onDismissError = { statusError = null },
                onCancel = if (activeLocalSession != null) ({ statusError = null; isCreatingNew = false }) else null,
                onPickScreenshot = { preSessionImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onCreate = {
                    if (isCreatingSession) return@CreateSessionLobbyContent
                    scope.launch {
                        isCreatingSession = true; statusError = null
                        try {
                            val result = createPartySessionWithOptionalSelfJoin(
                                container, organizerStore, createTitle, createCity, createCustomDateTime,
                                createTimeSlot, createMode, createExpectedParticipants, includeSelfOnCreate,
                                organizerProfile, resolvedCreateOrigin,
                            )
                            result.updatedProfile?.let { organizerProfile = it }
                            if (result.autoJoinFailed) {
                                Toast.makeText(context, "聚会已建好，自动加入失败，可在名单里一键补加", Toast.LENGTH_SHORT).show()
                            }
                            draftSelfOriginOverride = null
                            container.setActiveSession(result.session.sessionId)
                            isCreatingNew = false; uiStage = PartyUiStage.LOBBY
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            statusError = readablePartyError(e, "创建失败，请检查网络后重试")
                        } finally { isCreatingSession = false }
                    }
                },
            )

            uiStage == PartyUiStage.PLANS && plansBundle != null -> PartyMapAndPlanStage(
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
                    scope.launch {
                        toggleMerchantPreferenceInRoom(
                            container, merchantPrefs, poi, verdict, sessionDetail?.session?.city ?: activeLocalSession.city,
                        )
                    }
                },
            )

            uiStage == PartyUiStage.ESCORT && (
                confirmedSnapshot != null ||
                    sessionDetail?.session?.status == SessionStatus.CONFIRMED ||
                    sessionDetail?.session?.status == SessionStatus.COMPLETED
                ) -> PartyEscortStage(
                container = container,
                isTabActive = isTabActive,
                localSession = activeLocalSession,
                sessionDetail = sessionDetail,
                confirmedSnapshot = confirmedSnapshot,
                plansBundle = plansBundle,
                merchantPreferences = merchantPrefs,
                onBackToPlans = if (plansBundle != null && sessionDetail?.session?.status != SessionStatus.COMPLETED) ({ uiStage = PartyUiStage.PLANS }) else null,
                onCheckinsUpdated = { updatedBoard -> sessionDetail = sessionDetail?.copy(checkins = updatedBoard) },
                onNavigateToMenuScanner = onNavigateToMenuScanner,
                onNavigateToFootprint = onNavigateToFootprint,
                onSessionCompleted = {
                    sessionDetail = sessionDetail?.copy(session = sessionDetail!!.session.copy(status = SessionStatus.COMPLETED))
                },
            )

            else -> Stage1LobbyContent(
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
                    organizerProfile = currentProfile; pinnedQuickPlaces = currentPinned
                    val sessionCity = sessionDetail?.session?.city ?: activeLocalSession.city
                    val origin = resolveOrganizerOriginForCity(sessionCity, lastKnownLocation, currentProfile, currentPinned)
                    if (origin == null) {
                        selfEditorJoinsActiveSession = true; showSelfEditorSheet = true
                    } else {
                        scope.launch {
                            isSelfJoining = true
                            try {
                                val res = tryAutoJoinOrganizer(
                                    container, activeLocalSession.sessionId, activeLocalSession.organizerToken,
                                    currentProfile, origin, sessionDetail?.participants.orEmpty(),
                                )
                                handleOrganizerAutoJoinOutcome(
                                    context = context,
                                    result = res,
                                    joinedMsg = "已把你加入名单",
                                    alreadyMsg = "你已经在名单里啦",
                                    failedFallback = "加入失败，请稍后重试",
                                    onJoinedOrPresent = ::refreshSession,
                                    onSkippedNoOrigin = { selfEditorJoinsActiveSession = true; showSelfEditorSheet = true },
                                )
                            } finally { isSelfJoining = false }
                        }
                    }
                },
                onOpenAddMember = { editingParticipant = null; showManualMemberDialog = true },
                onEditMember = { member -> editingParticipant = member; showManualMemberDialog = true },
                onToggleMemberActive = { member, active ->
                    scope.launch {
                        try {
                            container.api.updateParticipant(
                                activeLocalSession.sessionId, member.id, activeLocalSession.organizerToken,
                                ParticipantPatchRequest(isActive = active),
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
                            container.api.deleteParticipant(activeLocalSession.sessionId, member.id, activeLocalSession.organizerToken)
                            refreshSession()
                        } catch (e: Exception) {
                            Toast.makeText(context, readablePartyError(e, "移除同伴失败"), Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onOpenImportDrawer = { showImportDrawer = true },
                onCopyInviteLink = {
                    val rawUrl = sessionDetail?.session?.joinUrl ?: activeLocalSession.joinUrl
                    NativeHelpers.copyToClipboard(context, "聚会邀请链接", container.resolveReachableUrl(rawUrl))
                    Toast.makeText(context, "已复制邀请链接，去微信群粘贴吧", Toast.LENGTH_SHORT).show()
                },
                onCopyInviteCopy = {
                    val currentSession = sessionDetail?.session
                    val rawUrl = currentSession?.joinUrl ?: activeLocalSession.joinUrl
                    val copy = buildWeChatInviteCopy(
                        title = currentSession?.title ?: activeLocalSession.title,
                        city = currentSession?.city ?: activeLocalSession.city,
                        formattedTime = formatFriendlyPartyTime(currentSession?.targetTime ?: activeLocalSession.targetTime),
                        joinedCount = sessionDetail?.participants?.size ?: 0,
                        joinUrl = container.resolveReachableUrl(rawUrl),
                    )
                    NativeHelpers.copyToClipboard(context, "群聊约饭文案", copy)
                    Toast.makeText(context, "已复制群聊约饭文案，直接发群即可", Toast.LENGTH_SHORT).show()
                },
                onOpenQrModal = { showQrModal = true },
                onOpenEditSession = { editSessionError = null; showEditSessionSheet = true },
                onViewPlans = { uiStage = PartyUiStage.PLANS },
                onStartGenerate = { triggerPlanGeneration(forceRecalculate = false) },
            )
        }
    }

    if (showDecisionWheel) {
        DecisionWheelSheet(
            defaultCity = sessionDetail?.session?.city ?: activeLocalSession?.city ?: lastCity.ifBlank { "杭州市" },
            plans = plansBundle?.plans.orEmpty(),
            merchantPreferences = merchantPrefs,
            onDismiss = { showDecisionWheel = false },
            onSelectPlan = { pickedPlanId ->
                selectedPlanId = pickedPlanId
                if (plansBundle != null) { isCreatingNew = false; uiStage = PartyUiStage.PLANS }
            },
            onCreatePartyWithTopic = { topicCity, topic ->
                if (topicCity.isNotBlank()) createCity = topicCity
                createTitle = "去${topic}小聚"
                statusError = null; conflictPayload = null; isCreatingNew = true; uiStage = PartyUiStage.LOBBY
            },
            onAskAiForCuisine = onAskAiForCuisine,
        )
    }

    PartySessionModalsHost(
        container = container, organizerStore = organizerStore,
        activeLocalSession = activeLocalSession, sessionDetail = sessionDetail,
        resolvedMyNickname = resolvedMyNickname, organizerProfile = organizerProfile,
        onOrganizerProfileUpdated = { organizerProfile = it },
        lastKnownLocation = lastKnownLocation, pinnedQuickPlaces = pinnedQuickPlaces,
        createCity = createCity, createCustomDateTime = createCustomDateTime,
        createTimeSlot = createTimeSlot, resolvedCreateOrigin = resolvedCreateOrigin,
        showEditSessionSheet = showEditSessionSheet, isSavingSessionEdit = isSavingSessionEdit,
        editSessionError = editSessionError,
        onDismissEditSession = { showEditSessionSheet = false; editSessionError = null },
        onSavingSessionEditChange = { isSavingSessionEdit = it },
        onEditSessionErrorChange = { editSessionError = it },
        onSessionEdited = { updated, invalidatedPlans ->
            sessionDetail = updated
            if (invalidatedPlans) { plansBundle = null; selectedPlanId = null; conflictPayload = null }
            showEditSessionSheet = false
        },
        showManualMemberDialog = showManualMemberDialog, editingParticipant = editingParticipant,
        onDismissManualMember = { showManualMemberDialog = false; editingParticipant = null },
        showSelfEditorSheet = showSelfEditorSheet, selfEditorJoinsActiveSession = selfEditorJoinsActiveSession,
        onDismissSelfEditor = { showSelfEditorSheet = false; selfEditorJoinsActiveSession = false },
        onSelfJoiningChange = { isSelfJoining = it },
        onDraftSelfOriginPicked = { draftSelfOriginOverride = it },
        showImportDrawer = showImportDrawer, onDismissImportDrawer = { showImportDrawer = false },
        preSessionImport = preSessionImport, onDismissPreSessionImport = { preSessionImport = null },
        onPreSessionCreated = { sessionId ->
            preSessionImport = null; isCreatingNew = false
            scope.launch { container.setActiveSession(sessionId) }; uiStage = PartyUiStage.LOBBY
        },
        showQrModal = showQrModal, onDismissQrModal = { showQrModal = false },
        onRefreshSession = ::refreshSession,
    )
}
