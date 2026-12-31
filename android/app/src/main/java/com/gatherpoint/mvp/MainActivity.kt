package com.gatherpoint.mvp

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.network.BatchParticipantsRequest
import com.gatherpoint.mvp.core.network.CheckinStatus
import com.gatherpoint.mvp.core.network.CheckinUpsertRequest
import com.gatherpoint.mvp.core.network.CreateSessionRequest
import com.gatherpoint.mvp.core.network.SessionMode
import com.gatherpoint.mvp.core.network.SessionStatus
import com.gatherpoint.mvp.core.network.TimeSlot
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.GatherPointTheme
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.widget.refreshGatherPointWidgets
import com.gatherpoint.mvp.core.work.EscortActionPayload
import com.gatherpoint.mvp.core.work.ShortcutRoute
import com.gatherpoint.mvp.core.work.ShortcutTargetTab
import com.gatherpoint.mvp.core.work.parseEscortActionExtras
import com.gatherpoint.mvp.core.work.parseShortcutTarget
import com.gatherpoint.mvp.core.work.resolveActiveUpcomingParty
import com.gatherpoint.mvp.core.work.resolveEscortCheckinNickname
import com.gatherpoint.mvp.di.AppContainer
import com.gatherpoint.mvp.feature.assistant.AssistantScreen
import com.gatherpoint.mvp.feature.footprint.FootprintScreen
import com.gatherpoint.mvp.feature.footprint.buildSquadBatchParticipants
import com.gatherpoint.mvp.feature.footprint.decodeSquadMembers
import com.gatherpoint.mvp.feature.footprint.resolveSquadSessionCity
import com.gatherpoint.mvp.feature.party.PartyScreen
import com.gatherpoint.mvp.feature.travel.TravelScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

private enum class MainTab(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
) {
    TRAVEL("travel", R.string.tab_travel, Icons.Outlined.Explore),
    PARTY("party", R.string.tab_party, Icons.Outlined.Groups),
    ASSISTANT("assistant", R.string.tab_assistant, Icons.Outlined.AutoAwesome),
    FOOTPRINT("footprint", R.string.tab_footprint, Icons.Outlined.Map),
}

class MainActivity : ComponentActivity() {
    private val pendingEscortAction = MutableStateFlow<EscortActionPayload?>(null)
    private val pendingShortcutRoute = MutableStateFlow<ShortcutRoute?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                AndroidColor.WHITE,
                AndroidColor.WHITE,
            ),
        )
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            handleLaunchIntent(intent)
        }

        val container = (application as GatherPointApp).container
        setContent {
            GatherPointTheme {
                GatherPointShell(
                    container = container,
                    pendingEscortAction = pendingEscortAction,
                    onConsumeEscortAction = { pendingEscortAction.value = null },
                    pendingShortcutRoute = pendingShortcutRoute,
                    onConsumeShortcutRoute = { pendingShortcutRoute.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        val escort = parseEscortActionExtras(
            action = intent?.getStringExtra("escort_action"),
            sessionId = intent?.getStringExtra("escort_session_id"),
        )
        if (escort != null) {
            pendingEscortAction.value = escort
            return
        }
        val shortcut = parseShortcutTarget(
            rawTarget = intent?.getStringExtra("gp_shortcut_target"),
            sessionId = intent?.getStringExtra("gp_shortcut_session_id"),
        )
        if (shortcut != null) {
            pendingShortcutRoute.value = shortcut
        }
    }
}

@Composable
private fun GatherPointShell(
    container: AppContainer,
    pendingEscortAction: StateFlow<EscortActionPayload?>,
    onConsumeEscortAction: () -> Unit,
    pendingShortcutRoute: StateFlow<ShortcutRoute?>,
    onConsumeShortcutRoute: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val saveableStateHolder = rememberSaveableStateHolder()

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.TRAVEL) }
    var visitedTabs by remember { mutableStateOf(setOf(MainTab.TRAVEL)) }

    // Cross-tab handoff state (all one-shot signals use null / incrementing seq sentinels)
    var pendingDestination by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingTargetDateIso by remember { mutableStateOf<String?>(null) }
    var pendingPartyJump by remember { mutableStateOf<Pair<String?, Int>?>(null) }
    var partyJumpSeq by rememberSaveable { mutableIntStateOf(0) }
    var pendingOpenWheelSeq by remember { mutableStateOf<Int?>(null) }
    var wheelJumpSeq by rememberSaveable { mutableIntStateOf(0) }
    var assistantInitialSubTab by rememberSaveable { mutableStateOf<Int?>(null) }
    var assistantPrefillPrompt by remember { mutableStateOf<String?>(null) }

    fun openPartyTab(sessionId: String? = null) {
        partyJumpSeq += 1
        pendingPartyJump = sessionId to partyJumpSeq
        selectedTab = MainTab.PARTY
    }

    val lastCity by container.lastCity.collectAsState()
    val escortAction by pendingEscortAction.collectAsState()
    val shortcutRoute by pendingShortcutRoute.collectAsState()

    LaunchedEffect(selectedTab) {
        if (selectedTab !in visitedTabs) {
            visitedTabs = visitedTabs + selectedTab
        }
    }

    LaunchedEffect(shortcutRoute) {
        val route = shortcutRoute ?: return@LaunchedEffect
        onConsumeShortcutRoute()
        when (route.target) {
            ShortcutTargetTab.TRAVEL -> selectedTab = MainTab.TRAVEL
            ShortcutTargetTab.PARTY -> {
                val targetSessionId = route.sessionId ?: withContext(Dispatchers.IO) {
                    val sessions = container.dao.getLocalSessions()
                    val snapshots = container.dao.getAllConfirmedSnapshots()
                    resolveActiveUpcomingParty(sessions, snapshots)?.session?.sessionId
                }
                if (targetSessionId != null) {
                    container.setActiveSession(targetSessionId)
                }
                openPartyTab(targetSessionId)
            }
            ShortcutTargetTab.MENU_SCANNER -> {
                route.sessionId?.let { sid ->
                    container.setActiveSession(sid)
                }
                assistantInitialSubTab = 1
                selectedTab = MainTab.ASSISTANT
            }
            ShortcutTargetTab.DECISION_WHEEL -> {
                wheelJumpSeq += 1
                pendingOpenWheelSeq = wheelJumpSeq
                selectedTab = MainTab.PARTY
            }
        }
    }

    LaunchedEffect(escortAction) {
        val payload = escortAction ?: return@LaunchedEffect
        onConsumeEscortAction()

        scope.launch {
            val sessions = withContext(Dispatchers.IO) { container.dao.getLocalSessions() }
            val activeId = container.activeSessionId.value
            val target = payload.sessionId?.let { id -> sessions.firstOrNull { it.sessionId == id } }
                ?: activeId?.let { id -> sessions.firstOrNull { it.sessionId == id } }
                ?: sessions.firstOrNull { it.status == SessionStatus.CONFIRMED.name }

            if (target == null) {
                Log.i("GatherPointEscort", "escort_action_handled action=ON_THE_WAY session=none ok=false")
                Toast.makeText(context, "未找到对应的聚会记录，请先在聚点中查看", Toast.LENGTH_SHORT).show()
                selectedTab = MainTab.PARTY
                return@launch
            }

            container.setActiveSession(target.sessionId)
            openPartyTab(target.sessionId)

            try {
                container.api.upsertSessionCheckin(
                    shareCode = target.shareCode,
                    idempotencyKey = UUID.randomUUID().toString(),
                    request = CheckinUpsertRequest(
                        nickname = resolveEscortCheckinNickname(target.myNickname),
                        status = CheckinStatus.ON_THE_WAY,
                        seatNote = null,
                    ),
                )
                Log.i(
                    "GatherPointEscort",
                    "escort_action_handled action=ON_THE_WAY session=${target.sessionId} ok=true",
                )
                Toast.makeText(context, "已将你的赴约状态更新为：在路上", Toast.LENGTH_SHORT).show()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.i(
                    "GatherPointEscort",
                    "escort_action_handled action=ON_THE_WAY session=${target.sessionId} ok=false err=${e.message}",
                )
                Toast.makeText(context, "赴约状态同步失败，请稍后重试", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Initial silent check & archive after preferences are loaded
    LaunchedEffect(Unit) {
        container.autoArchiveCompletedSessions()
        refreshGatherPointWidgets(context)
        container.checkBackendHealth()
    }

    // Silent auto-reconnect on foreground resume
    DisposableEffect(lifecycleOwner, container) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    container.autoArchiveCompletedSessions()
                    refreshGatherPointWidgets(context)
                    container.checkBackendHealth()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Silent auto-reconnect when network becomes available again
    DisposableEffect(context, container) {
        val connectivityManager = runCatching {
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch {
                    container.checkBackendHealth()
                }
            }
        }
        val registered = runCatching {
            if (connectivityManager != null) {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                connectivityManager.registerNetworkCallback(request, callback)
                true
            } else {
                false
            }
        }.getOrDefault(false)

        onDispose {
            if (registered && connectivityManager != null) {
                runCatching { connectivityManager.unregisterNetworkCallback(callback) }
            }
        }
    }

    val activeVisited = remember(visitedTabs, selectedTab) { visitedTabs + selectedTab }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(BgCanvas),
        containerColor = BgCanvas,
        bottomBar = {
            Surface(
                color = BgSurface,
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                ) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = BorderHairline,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MainTab.entries.forEach { tab ->
                            val isSelected = selectedTab == tab
                            val contentColor = if (isSelected) InkPrimary else TextMuted
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable(role = Role.Tab) { selectedTab = tab },
                            ) {
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .width(24.dp)
                                            .height(2.dp)
                                            .background(InkPrimary),
                                    )
                                }
                                Column(
                                    modifier = Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = stringResource(tab.labelRes),
                                        tint = contentColor,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = contentColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Only Tab 4 (Footprint) needs the shell top bar; Tabs 1/2/3 own their integrated headers.
            if (selectedTab == MainTab.FOOTPRINT) {
                ShellTopBar(tab = selectedTab)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                // Keep visited pure-Compose tabs alive in memory (unplaced when inactive)
                // so forms, origin/destination, chat history, and scroll positions never reset.
                if (MainTab.TRAVEL in activeVisited) {
                    KeepAliveTabSlot(isActive = selectedTab == MainTab.TRAVEL) {
                        saveableStateHolder.SaveableStateProvider(MainTab.TRAVEL.route) {
                            TravelScreen(
                                container = container,
                                onInviteToParty = { city, destName ->
                                    pendingTargetDateIso = null
                                    pendingDestination = city to destName
                                    selectedTab = MainTab.PARTY
                                },
                                onOpenActiveParty = { sessionId ->
                                    scope.launch {
                                        container.setActiveSession(sessionId)
                                        openPartyTab(sessionId)
                                    }
                                },
                                onInviteForDate = { city, isoDate, label ->
                                    pendingTargetDateIso = isoDate
                                    pendingDestination = city to label
                                    selectedTab = MainTab.PARTY
                                },
                            )
                        }
                    }
                }

                if (MainTab.PARTY in activeVisited) {
                    val isPartyActive = selectedTab == MainTab.PARTY
                    KeepAliveTabSlot(isActive = isPartyActive) {
                        saveableStateHolder.SaveableStateProvider(MainTab.PARTY.route) {
                            PartyScreen(
                                container = container,
                                isTabActive = isPartyActive,
                                pendingDestination = pendingDestination,
                                pendingTargetDateIso = pendingTargetDateIso,
                                onConsumePendingDestination = {
                                    pendingDestination = null
                                    pendingTargetDateIso = null
                                },
                                pendingOpenParty = pendingPartyJump,
                                onConsumePendingOpenParty = { pendingPartyJump = null },
                                pendingOpenWheel = pendingOpenWheelSeq,
                                onConsumePendingOpenWheel = { pendingOpenWheelSeq = null },
                                onAskAiForCuisine = { prompt ->
                                    assistantPrefillPrompt = prompt
                                    assistantInitialSubTab = 0
                                    selectedTab = MainTab.ASSISTANT
                                },
                                onNavigateToMenuScanner = {
                                    assistantInitialSubTab = 1
                                    selectedTab = MainTab.ASSISTANT
                                },
                                onNavigateToFootprint = {
                                    selectedTab = MainTab.FOOTPRINT
                                },
                            )
                        }
                    }
                }

                if (MainTab.ASSISTANT in activeVisited) {
                    KeepAliveTabSlot(isActive = selectedTab == MainTab.ASSISTANT) {
                        saveableStateHolder.SaveableStateProvider(MainTab.ASSISTANT.route) {
                            AssistantScreen(
                                container = container,
                                initialSubTab = assistantInitialSubTab,
                                onSubTabConsumed = { assistantInitialSubTab = null },
                                prefillPrompt = assistantPrefillPrompt,
                                onPrefillPromptConsumed = { assistantPrefillPrompt = null },
                                onJumpToPartySession = { sessionId ->
                                    scope.launch {
                                        container.setActiveSession(sessionId)
                                        openPartyTab(sessionId)
                                    }
                                },
                            )
                        }
                    }
                }

                // Tab 4 may host an inline AMap GLSurfaceView, so compose it only while active
                // (preserving saveable state via SaveableStateHolder) to prevent surface z-order bleed.
                if (selectedTab == MainTab.FOOTPRINT) {
                    saveableStateHolder.SaveableStateProvider(MainTab.FOOTPRINT.route) {
                        FootprintScreen(
                            container = container,
                            onQuickStartSquad = { squadId ->
                                scope.launch {
                                    val squad = container.dao.getSquad(squadId)
                                    if (squad == null) {
                                        selectedTab = MainTab.PARTY
                                        return@launch
                                    }
                                    val activeMembers = decodeSquadMembers(squad.membersJson)
                                        .filter { it.isActive }
                                    val batchPayload = buildSquadBatchParticipants(activeMembers)
                                        .getOrElse { err ->
                                            Toast.makeText(
                                                context,
                                                err.message ?: "成员缺少真实坐标，请先编辑搭子确认出发地",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                            return@launch
                                        }
                                    val sessionCity = resolveSquadSessionCity(activeMembers, lastCity)
                                    val zone = ZoneId.systemDefault()
                                    val now = OffsetDateTime.now(zone)
                                    val eveningTarget = now
                                        .withHour(18)
                                        .withMinute(30)
                                        .truncatedTo(ChronoUnit.MINUTES)
                                        .let { if (it.isBefore(now)) it.plusDays(1) else it }
                                        .toString()

                                    val createResult = runCatching {
                                        val created = container.api.createSession(
                                            CreateSessionRequest(
                                                title = squad.squadName,
                                                city = sessionCity,
                                                targetTime = eveningTarget,
                                                timeSlot = TimeSlot.DINNER,
                                                mode = SessionMode.COMBO,
                                            ),
                                        )
                                        container.api.batchAddParticipants(
                                            sessionId = created.session.sessionId,
                                            organizerToken = created.organizerToken,
                                            request = BatchParticipantsRequest(
                                                replaceExisting = false,
                                                participants = batchPayload,
                                            ),
                                        )
                                        val nowIso = now.toString()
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
                                        container.setLastCity(sessionCity)
                                        container.setActiveSession(created.session.sessionId)
                                        Log.i(
                                            "GatherPointSquad",
                                            "quick_start city=$sessionCity members=${batchPayload.map { "${it.nickname}@(${it.originGcj02Lat},${it.originGcj02Lng})" }}",
                                        )
                                        created.session.sessionId
                                    }

                                    createResult.onSuccess {
                                        Toast.makeText(
                                            context,
                                            "已按「${squad.squadName}」创建聚会（${batchPayload.size} 人）",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        selectedTab = MainTab.PARTY
                                    }.onFailure {
                                        Toast.makeText(
                                            context,
                                            "网络暂时不可用，已切到聚点页，恢复后可重试",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        selectedTab = MainTab.PARTY
                                    }
                                }
                            },
                            onJumpToPartyLobby = {
                                selectedTab = MainTab.PARTY
                            },
                            onInvitePlaceToParty = { city, placeName ->
                                pendingDestination = city to placeName
                                selectedTab = MainTab.PARTY
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeepAliveTabSlot(
    isActive: Boolean,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints) }
        if (isActive) {
            val width = placeables.maxOfOrNull { it.width } ?: constraints.minWidth
            val height = placeables.maxOfOrNull { it.height } ?: constraints.minHeight
            layout(width, height) {
                placeables.forEach { it.placeRelative(0, 0) }
            }
        } else {
            layout(0, 0) {}
        }
    }
}

@Composable
private fun ShellTopBar(tab: MainTab) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(tab.labelRes),
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
