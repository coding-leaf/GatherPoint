package com.gatherpoint.mvp

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restaurant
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.network.HealthResponse
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.GatherPointTheme
import com.gatherpoint.mvp.core.ui.MissingPhotoPlaceholder
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.launch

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

        val container = (application as GatherPointApp).container
        setContent {
            GatherPointTheme {
                GatherPointShell(container = container)
            }
        }
    }
}

@Composable
private fun GatherPointShell(container: AppContainer) {
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.TRAVEL) }
    var connectionState by remember { mutableStateOf<ConnectionState>(ConnectionState.Idle) }
    var showServerDialog by remember { mutableStateOf(false) }

    val serverBaseUrl by container.serverBaseUrl.collectAsState()
    val lastCity by container.lastCity.collectAsState()
    val activeSessionId by container.activeSessionId.collectAsState()
    val localSessions by container.dao.observeLocalSessions().collectAsState(initial = emptyList())
    val footprints by container.dao.observeFootprints().collectAsState(initial = emptyList())
    val squads by container.dao.observeSquads().collectAsState(initial = emptyList())

    val scope = rememberCoroutineScope()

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
                city = lastCity,
                connectionState = connectionState,
                onOpenServerDialog = { showServerDialog = true },
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (selectedTab) {
                    MainTab.TRAVEL -> {
                        item {
                            TravelPlaceholderSection(
                                city = lastCity,
                                connectionState = connectionState,
                                onRetryConnection = checkConnection,
                                onGoParty = { selectedTab = MainTab.PARTY },
                            )
                        }
                    }

                    MainTab.PARTY -> {
                        item {
                            PartyPlaceholderSection(
                                sessionCount = localSessions.size,
                                hasActiveSession = activeSessionId != null,
                                onOpenAssistant = { selectedTab = MainTab.ASSISTANT },
                            )
                        }
                    }

                    MainTab.ASSISTANT -> {
                        item {
                            AssistantPlaceholderSection(
                                connectionState = connectionState,
                                onOpenServerDialog = { showServerDialog = true },
                            )
                        }
                    }

                    MainTab.FOOTPRINT -> {
                        item {
                            FootprintPlaceholderSection(
                                footprintCount = footprints.size,
                                squadCount = squads.size,
                                sessionCount = localSessions.size,
                                onGoParty = { selectedTab = MainTab.PARTY },
                            )
                        }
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
            onSaveAndCheck = { newUrl ->
                scope.launch {
                    val trimmed = newUrl.trim().trimEnd('/')
                    if (trimmed.isNotEmpty()) {
                        container.setServerBaseUrl(trimmed)
                    }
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
    city: String,
    connectionState: ConnectionState,
    onOpenServerDialog: () -> Unit,
) {
    val (pillText, pillTone, pillIcon) = when (connectionState) {
        ConnectionState.Idle -> Triple("未检测", WarmPillTone.Subtle, Icons.Rounded.Settings)
        ConnectionState.Checking -> Triple("连接中", WarmPillTone.Warn, Icons.Rounded.Sync)
        is ConnectionState.Connected -> Triple("已连接", WarmPillTone.Safe, Icons.Rounded.CheckCircle)
        is ConnectionState.Failed -> Triple("未连上", WarmPillTone.Danger, Icons.Rounded.CloudOff)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (tab == MainTab.TRAVEL) city else stringResource(tab.labelRes),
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

@Composable
private fun TravelPlaceholderSection(
    city: String,
    connectionState: ConnectionState,
    onRetryConnection: () -> Unit,
    onGoParty: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PorcelainCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = city,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = when (connectionState) {
                            is ConnectionState.Connected -> "服务已就绪，可查实时天气与出行比价"
                            ConnectionState.Checking -> "正在确认服务连接状态"
                            is ConnectionState.Failed -> "暂未连上服务，点击右上角状态可修改地址"
                            ConnectionState.Idle -> "点击下方按钮检查服务连接"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
                MissingPhotoPlaceholder(
                    icon = Icons.Rounded.LocationOn,
                    size = 48.dp,
                    iconSize = 24.dp,
                )
            }

            if (connectionState is ConnectionState.Connected) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WarmPill(
                        text = if (connectionState.health.weatherConfigured) "天气就绪" else "天气待配置",
                        tone = if (connectionState.health.weatherConfigured) WarmPillTone.Safe else WarmPillTone.Warn,
                    )
                    WarmPill(
                        text = if (connectionState.health.llmConfigured) "助手就绪" else "助手待配置",
                        tone = if (connectionState.health.llmConfigured) WarmPillTone.Safe else WarmPillTone.Warn,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = "检查连接",
                    onClick = onRetryConnection,
                    leadingIcon = Icons.Rounded.Refresh,
                    modifier = Modifier.weight(1f),
                )
                PrimaryActionButton(
                    text = "去聚点",
                    onClick = onGoParty,
                    modifier = Modifier.weight(1.25f),
                )
            }
        }

        PorcelainCard {
            Text(
                text = "同城出行与周边便民",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "实时降雨提醒、公共交通与打车对比、停车场及 24 小时药店入口将在此呈现。",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun PartyPlaceholderSection(
    sessionCount: Int,
    hasActiveSession: Boolean,
    onOpenAssistant: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PorcelainCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MissingPhotoPlaceholder(
                    icon = Icons.Rounded.Restaurant,
                    size = 56.dp,
                    iconSize = 26.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "3–8 人众意聚会",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (sessionCount > 0) {
                            "本机已记录 $sessionCount 场聚会"
                        } else {
                            "还没有聚会记录"
                        },
                        style = MaterialTheme.typography.bodyMedium.tabularNums(),
                        color = TextSecondary,
                    )
                }
                if (hasActiveSession) {
                    WarmPill(text = "进行中", tone = WarmPillTone.Brand)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WarmPill(text = "只吃正餐", tone = WarmPillTone.Subtle)
                WarmPill(text = "正餐 + 室内续摊", tone = WarmPillTone.Safe)
            }

            Spacer(modifier = Modifier.height(14.dp))
            SecondaryActionButton(
                text = "先问 AI 助手",
                onClick = onOpenAssistant,
                leadingIcon = Icons.Rounded.AutoAwesome,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AssistantPlaceholderSection(
    connectionState: ConnectionState,
    onOpenServerDialog: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PorcelainCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MissingPhotoPlaceholder(
                    icon = Icons.Rounded.AutoAwesome,
                    size = 56.dp,
                    iconSize = 26.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "本地生活与点菜参谋",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (connectionState is ConnectionState.Connected && connectionState.health.llmConfigured) {
                            "智能对话与拍菜单服务已就绪"
                        } else {
                            "连接服务后可使用生活问答与拍菜单"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WarmPill(text = "生活对话", tone = WarmPillTone.Brand)
                WarmPill(
                    text = "拍菜单",
                    tone = WarmPillTone.Subtle,
                    leadingIcon = Icons.Rounded.CameraAlt,
                )
            }

            if (connectionState !is ConnectionState.Connected) {
                Spacer(modifier = Modifier.height(14.dp))
                SecondaryActionButton(
                    text = "设置服务地址",
                    onClick = onOpenServerDialog,
                    leadingIcon = Icons.Rounded.Settings,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun FootprintPlaceholderSection(
    footprintCount: Int,
    squadCount: Int,
    sessionCount: Int,
    onGoParty: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PorcelainCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                FootprintStatItem(value = footprintCount.toString(), label = "场足迹")
                FootprintStatItem(value = squadCount.toString(), label = "组搭子")
                FootprintStatItem(value = sessionCount.toString(), label = "场记录")
            }
        }

        PorcelainCard {
            Text(
                text = if (footprintCount == 0) "还没有聚会足迹" else "已归档的聚会与常聚搭子",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "定案超过 12 小时的聚会自动留存在本机，离线也可随时查看。",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(14.dp))
            PrimaryActionButton(
                text = "前往聚点",
                onClick = onGoParty,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun FootprintStatItem(
    value: String,
    label: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(min = 72.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.tabularNums(),
            color = TextPrimary,
            fontWeight = FontWeight.ExtraBold,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted,
        )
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
                    onValueChange = { draftUrl = it },
                    singleLine = true,
                    placeholder = { Text("http://10.0.2.2:8000") },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = BgSubtle,
                        unfocusedContainerColor = BgSubtle,
                        focusedBorderColor = BrandPrimary,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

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

                if (statusText != null) {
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
                onClick = { onSaveAndCheck(draftUrl) },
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
