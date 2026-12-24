package com.gatherpoint.mvp

import android.content.Intent
import android.graphics.Color as AndroidColor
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.network.BatchParticipantsRequest
import com.gatherpoint.mvp.core.network.CheckinStatus
import com.gatherpoint.mvp.core.network.CheckinUpsertRequest
import com.gatherpoint.mvp.core.network.CreateSessionRequest
import com.gatherpoint.mvp.core.network.HealthResponse
import com.gatherpoint.mvp.core.network.SessionMode
import com.gatherpoint.mvp.core.network.SessionStatus
import com.gatherpoint.mvp.core.network.TimeSlot
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GatherPointTheme
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.work.EscortActionPayload
import com.gatherpoint.mvp.core.work.parseEscortActionExtras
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
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

private enum class MainTab(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
) {
    TRAVEL("travel", R.string.tab_travel, Icons.Rounded.Explore),
    PARTY("party", R.string.tab_party, Icons.Rounded.Groups),
    ASSISTANT("assistant", R.string.tab_assistant, Icons.Rounded.AutoAwesome),
    FOOTPRINT("footprint", R.string.tab_footprint, Icons.Rounded.Map),
}

private sealed interface ConnectionState {
    data object Idle : ConnectionState
    data object Checking : ConnectionState
    data class Connected(val health: HealthResponse) : ConnectionState
    data class Failed(val message: String) : ConnectionState
}

class MainActivity : ComponentActivity() {
    private val pendingEscortAction = MutableStateFlow<EscortActionPayload?>(null)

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
            handleEscortIntent(intent)
        }

        val container = (application as GatherPointApp).container
        setContent {
            GatherPointTheme {
                GatherPointShell(
                    container = container,
                    pendingEscortAction = pendingEscortAction,
                    onConsumeEscortAction = { pendingEscortAction.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleEscortIntent(intent)
    }

    private fun handleEscortIntent(intent: Intent?) {
        val payload = parseEscortActionExtras(
            action = intent?.getStringExtra("escort_action"),
            sessionId = intent?.getStringExtra("escort_session_id"),
        ) ?: return
        pendingEscortAction.value = payload
    }
}

@Composable
private fun GatherPointShell(
    container: AppContainer,
    pendingEscortAction: StateFlow<EscortActionPayload?>,
    onConsumeEscortAction: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.TRAVEL) }
    var connectionState by remember { mutableStateOf<ConnectionState>(ConnectionState.Idle) }
    var showServerDialog by remember { mutableStateOf(false) }

    // Cross-tab handoff state
    var pendingDestination by remember { mutableStateOf<Pair<String, String>?>(null) }
    var assistantInitialSubTab by rememberSaveable { mutableIntStateOf(0) }

    val serverBaseUrl by container.serverBaseUrl.collectAsState()
    val lastCity by container.lastCity.collectAsState()
    val escortAction by pendingEscortAction.collectAsState()

    LaunchedEffect(escortAction) {
        val payload = escortAction ?: return@LaunchedEffect
        onConsumeEscortAction()

        // Launch outside LaunchedEffect so resetting escortAction to null does not cancel the coroutine.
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

            selectedTab = MainTab.PARTY
            container.setActiveSession(target.sessionId)

            try {
                container.api.upsertSessionCheckin(
                    shareCode = target.shareCode,
                    idempotencyKey = UUID.randomUUID().toString(),
                    request = CheckinUpsertRequest(
                        nickname = "团长",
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

    val checkConnection: () -> Unit = {
        scope.launch {
            connectionState = ConnectionState.Checking
            connectionState = runCatching { container.api.getHealth() }
                .fold(
                    onSuccess = { ConnectionState.Connected(it) },
                    onFailure = { err ->
                        val reason = err.localizedMessage?.take(60)?.ifBlank { null }
                            ?: "请检查服务是否启动"
                        ConnectionState.Failed(reason)
                    },
                )
        }
    }

    LaunchedEffect(Unit) {
        container.autoArchiveCompletedSessions()
        checkConnection()
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(BgCanvas),
        containerColor = BgCanvas,
        bottomBar = {
            Surface(
                color = BgSurface,
                shadowElevation = 8.dp,
                tonalElevation = 0.dp,
            ) {
                NavigationBar(
                    containerColor = BgSurface,
                    tonalElevation = 0.dp,
                ) {
                    MainTab.entries.forEach { tab ->
                        val isSelected = selectedTab == tab
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = { selectedTab = tab },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = stringResource(tab.labelRes),
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(tab.labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = BrandPrimary,
                                selectedTextColor = BrandPrimary,
                                indicatorColor = BrandTint,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted,
                            ),
                        )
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
            ShellTopBar(
                tab = selectedTab,
                connectionState = connectionState,
                onOpenServerDialog = { showServerDialog = true },
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when (selectedTab) {
                    MainTab.TRAVEL -> {
                        TravelScreen(
                            container = container,
                            onInviteToParty = { city, destName ->
                                pendingDestination = city to destName
                                selectedTab = MainTab.PARTY
                            },
                        )
                    }

                    MainTab.PARTY -> {
                        PartyScreen(
                            container = container,
                            pendingDestination = pendingDestination,
                            onConsumePendingDestination = { pendingDestination = null },
                            onNavigateToMenuScanner = {
                                assistantInitialSubTab = 1
                                selectedTab = MainTab.ASSISTANT
                            },
                            onNavigateToFootprint = {
                                selectedTab = MainTab.FOOTPRINT
                            },
                        )
                    }

                    MainTab.ASSISTANT -> {
                        AssistantScreen(
                            container = container,
                            initialSubTab = assistantInitialSubTab,
                            onSubTabConsumed = { assistantInitialSubTab = 0 },
                            onJumpToPartySession = { sessionId ->
                                scope.launch {
                                    container.setActiveSession(sessionId)
                                    selectedTab = MainTab.PARTY
                                }
                            },
                        )
                    }

                    MainTab.FOOTPRINT -> {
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
                                                joinUrl = created.session.joinUrl,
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
                                            "已按「${squad.squadName}」创建新局（${batchPayload.size} 人）",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        selectedTab = MainTab.PARTY
                                    }.onFailure {
                                        Toast.makeText(
                                            context,
                                            "暂未连上服务，已切到聚点大厅，连网后可重试",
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

    if (showServerDialog) {
        ServerAddressDialog(
            initialUrl = serverBaseUrl,
            connectionState = connectionState,
            onDismiss = { showServerDialog = false },
            onSaveAndCheck = { normalizedUrl ->
                scope.launch {
                    container.setServerBaseUrl(normalizedUrl)
                    connectionState = ConnectionState.Checking
                    connectionState = runCatching { container.api.getHealth() }
                        .fold(
                            onSuccess = { ConnectionState.Connected(it) },
                            onFailure = { err ->
                                val reason = err.localizedMessage?.take(60)?.ifBlank { null }
                                    ?: "请检查服务地址"
                                ConnectionState.Failed(reason)
                            },
                        )
                }
            },
        )
    }
}

@Composable
private fun ShellTopBar(
    tab: MainTab,
    connectionState: ConnectionState,
    onOpenServerDialog: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(tab.labelRes),
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (tab == MainTab.TRAVEL) {
                WarmPill(
                    text = stringResource(R.string.app_name),
                    tone = WarmPillTone.Brand,
                )
            }
        }

        if (connectionState is ConnectionState.Connected) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "服务地址设置",
                        onClick = onOpenServerDialog,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    color = BgSurface,
                    shadowElevation = 1.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "服务已连接，点击打开服务地址设置",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 5.dp, end = 5.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(BgSurface)
                                .padding(1.5.dp)
                                .clip(CircleShape)
                                .background(SafeFg),
                        )
                    }
                }
            }
        } else {
            val (pillText, pillTone, pillIcon) = when (connectionState) {
                ConnectionState.Idle -> Triple("未检测", WarmPillTone.Subtle, Icons.Rounded.Settings)
                ConnectionState.Checking -> Triple("连接中", WarmPillTone.Warn, Icons.Rounded.Sync)
                is ConnectionState.Failed -> Triple("未连上", WarmPillTone.Danger, Icons.Rounded.CloudOff)
                is ConnectionState.Connected -> Triple("", WarmPillTone.Safe, Icons.Rounded.Settings)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(role = Role.Button, onClick = onOpenServerDialog)
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                WarmPill(
                    text = pillText,
                    tone = pillTone,
                    leadingIcon = pillIcon,
                )
            }
        }
    }
}

@Composable
private fun ServerAddressDialog(
    initialUrl: String,
    connectionState: ConnectionState,
    onDismiss: () -> Unit,
    onSaveAndCheck: (String) -> Unit,
) {
    var draftUrl by remember(initialUrl) { mutableStateOf(initialUrl) }
    var validationError by remember(initialUrl) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = {
            Text(
                text = "服务地址",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = draftUrl,
                    onValueChange = {
                        draftUrl = it
                        validationError = null
                    },
                    singleLine = true,
                    isError = validationError != null,
                    placeholder = { Text("http://10.0.2.2:8000") },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = BgSubtle,
                        unfocusedContainerColor = BgSubtle,
                        focusedBorderColor = BrandPrimary,
                        unfocusedBorderColor = Color.Transparent,
                        errorBorderColor = DangerFg,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = DangerFg,
                    )
                }

                val statusText = when (connectionState) {
                    ConnectionState.Idle -> null
                    ConnectionState.Checking -> "正在检查连接..."
                    is ConnectionState.Connected -> {
                        val parts = buildList {
                            add("已连接")
                            add(if (connectionState.health.weatherConfigured) "天气就绪" else "天气待配置")
                            add(if (connectionState.health.llmConfigured) "助手就绪" else "助手待配置")
                        }
                        parts.joinToString(" · ")
                    }
                    is ConnectionState.Failed -> "无法连接：${connectionState.message}"
                }

                if (statusText != null && validationError == null) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = when (connectionState) {
                            is ConnectionState.Connected -> BrandPrimary
                            is ConnectionState.Failed -> MaterialTheme.colorScheme.error
                            else -> TextSecondary
                        },
                    )
                }
            }
        },
        confirmButton = {
            PrimaryActionButton(
                text = "保存并检查",
                onClick = {
                    val trimmed = draftUrl.trim().trimEnd('/')
                    val parsed = trimmed.toHttpUrlOrNull()
                    if (parsed == null || (parsed.scheme != "http" && parsed.scheme != "https")) {
                        validationError = "请输入有效的服务地址（以 http:// 或 https:// 开头）"
                    } else {
                        validationError = null
                        onSaveAndCheck(trimmed)
                    }
                },
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp),
            ) {
                Text(
                    text = "关闭",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary,
                )
            }
        },
    )
}
