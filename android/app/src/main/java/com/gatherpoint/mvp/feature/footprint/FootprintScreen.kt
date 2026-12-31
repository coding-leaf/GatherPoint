package com.gatherpoint.mvp.feature.footprint

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.database.PartyFootprintEntity
import com.gatherpoint.mvp.core.database.SquadProfileEntity
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.DeveloperServerAddressDialog
import com.gatherpoint.mvp.core.ui.GpSegmentedSwitch
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.LocalFootprintPhotoStore
import com.gatherpoint.mvp.core.ui.MissingPhotoPlaceholder
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusDialog
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import java.time.OffsetDateTime
import java.util.UUID

@Composable
fun FootprintScreen(
    container: AppContainer,
    onQuickStartSquad: (squadId: String) -> Unit,
    onJumpToPartyLobby: () -> Unit,
    onInvitePlaceToParty: (city: String, placeName: String) -> Unit = { _, _ -> onJumpToPartyLobby() },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val footprints by container.dao.observeFootprints().collectAsState(initial = emptyList())
    val squads by container.dao.observeSquads().collectAsState(initial = emptyList())
    val preferences by container.dao.observeMerchantPreferences().collectAsState(initial = emptyList())
    val localSessions by container.dao.observeLocalSessions().collectAsState(initial = emptyList())
    val defaultCity by container.lastCity.collectAsState()
    val serverBaseUrl by container.serverBaseUrl.collectAsState()
    val isOnline by rememberIsOnline(context)

    var selectedSegment by rememberSaveable { mutableIntStateOf(0) } // 0: 城市足迹, 1: 常聚搭子
    var viewMode by rememberSaveable { mutableIntStateOf(0) } // 0: 聚会手账, 1: 点亮地图
    var hasManuallySelectedVerdict by rememberSaveable { mutableStateOf(false) }
    var selectedVerdictFilter by rememberSaveable { mutableStateOf(VERDICT_WISHLIST) }
    var syncingFootprintId by remember { mutableStateOf<String?>(null) }

    var editingFootprint by remember { mutableStateOf<PartyFootprintEntity?>(null) }
    var recapFootprint by remember { mutableStateOf<PartyFootprintEntity?>(null) }
    var showManualFootprintSheet by remember { mutableStateOf(false) }
    var showAddPreferenceDialog by remember { mutableStateOf(false) }
    var addPreferenceInitialVerdict by remember { mutableStateOf(VERDICT_WISHLIST) }
    var editingSquad by remember { mutableStateOf<SquadProfileEntity?>(null) }
    var showCreateSquadDialog by remember { mutableStateOf(false) }
    var deleteSquadTarget by remember { mutableStateOf<SquadProfileEntity?>(null) }
    var showDeveloperDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        container.autoArchiveCompletedSessions()
    }

    val preferenceByPoiId = remember(preferences) {
        preferences.associateBy { it.poiId }
    }
    val localSessionById = remember(localSessions) {
        localSessions.filter { it.organizerToken.isNotBlank() }.associateBy { it.sessionId }
    }
    val footprintCityByPoiId = remember(footprints) {
        footprints
            .filter { it.diningPoiId.isNotBlank() && it.city.isNotBlank() }
            .associate { it.diningPoiId to it.city }
    }
    val merchantSummary = remember(preferences) {
        summarizeMerchantPreferences(preferences)
    }
    // Smart default: focus the first non-empty bucket so saved stores are immediately visible
    LaunchedEffect(merchantSummary, hasManuallySelectedVerdict) {
        if (!hasManuallySelectedVerdict) {
            selectedVerdictFilter = when {
                merchantSummary.wishlistCount > 0 -> VERDICT_WISHLIST
                merchantSummary.whitelistCount > 0 -> VERDICT_WHITELIST
                merchantSummary.blacklistCount > 0 -> VERDICT_BLACKLIST
                else -> VERDICT_WISHLIST
            }
        }
    }
    val resolvedDefaultCity = remember(defaultCity) {
        LocationHelper.ensureCitySuffix(defaultCity.trim().ifBlank { "杭州市" })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgCanvas),
    ) {
        // Top 2-way segmented control
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 2.dp),
        ) {
            GpSegmentedSwitch(
                options = listOf("城市足迹", "常聚搭子"),
                selectedIndex = selectedSegment,
                onSelect = { selectedSegment = it },
                compact = false,
            )
        }

        if (selectedSegment == 0) {
            FootprintHistoryContent(
                footprints = footprints,
                preferences = preferences,
                preferenceByPoiId = preferenceByPoiId,
                localSessionById = localSessionById,
                serverBaseUrl = serverBaseUrl,
                syncingFootprintId = syncingFootprintId,
                merchantSummary = merchantSummary,
                defaultCity = resolvedDefaultCity,
                isOnline = isOnline,
                viewMode = viewMode,
                selectedVerdictFilter = selectedVerdictFilter,
                onVerdictFilterChange = {
                    hasManuallySelectedVerdict = true
                    selectedVerdictFilter = it
                },
                onViewModeChange = { viewMode = it },
                onOpenManualFootprint = { showManualFootprintSheet = true },
                onOpenAddPreference = { initialVerdict ->
                    addPreferenceInitialVerdict = initialVerdict
                    showAddPreferenceDialog = true
                },
                onInvitePlaceToParty = { pref ->
                    val targetCity = footprintCityByPoiId[pref.poiId] ?: resolvedDefaultCity
                    onInvitePlaceToParty(targetCity, pref.poiName)
                },
                onChangePreferenceVerdict = { pref, newVerdict ->
                    scope.launch {
                        container.dao.upsertMerchantPreference(
                            pref.copy(
                                verdict = newVerdict,
                                updatedAt = OffsetDateTime.now().toString(),
                            ),
                        )
                        val label = when (newVerdict) {
                            VERDICT_WISHLIST -> "想去"
                            VERDICT_WHITELIST -> "常去"
                            VERDICT_BLACKLIST -> "避雷"
                            else -> "门店清单"
                        }
                        Toast.makeText(context, "已移至$label", Toast.LENGTH_SHORT).show()
                    }
                },
                onJumpToPartyLobby = onJumpToPartyLobby,
                onEditFootprint = { editingFootprint = it },
                onOpenRecap = { recapFootprint = it },
                onSyncSharedAlbum = { footprint, localSession ->
                    if (syncingFootprintId == null) {
                        syncingFootprintId = footprint.footprintId
                        scope.launch {
                            try {
                                val result = syncFootprintPhotosToSharedAlbum(
                                    context = context,
                                    container = container,
                                    footprint = footprint,
                                    localSession = localSession,
                                )
                                Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                            } finally {
                                syncingFootprintId = null
                            }
                        }
                    }
                },
                onRemovePreference = { poiId ->
                    scope.launch {
                        container.dao.deleteMerchantPreference(poiId)
                        Toast.makeText(context, "已移出名单", Toast.LENGTH_SHORT).show()
                    }
                },
                onTriggerDeveloperDialog = { showDeveloperDialog = true },
            )
        } else {
            SquadProfilesContent(
                squads = squads,
                onCreateSquad = { showCreateSquadDialog = true },
                onEditSquad = { editingSquad = it },
                onDeleteSquad = { deleteSquadTarget = it },
                onToggleMemberActive = { squad, memberIndex ->
                    scope.launch {
                        val current = decodeSquadMembers(squad.membersJson).toMutableList()
                        if (memberIndex in current.indices) {
                            val target = current[memberIndex]
                            current[memberIndex] = target.copy(isActive = !target.isActive)
                            container.dao.upsertSquad(
                                squad.copy(
                                    membersJson = encodeSquadMembers(current),
                                    updatedAt = OffsetDateTime.now().toString(),
                                ),
                            )
                        }
                    }
                },
                onQuickStartSquad = onQuickStartSquad,
                onTriggerDeveloperDialog = { showDeveloperDialog = true },
            )
        }
    }

    editingFootprint?.let { footprint ->
        EditFootprintSheet(
            footprint = footprint,
            existingPreference = preferenceByPoiId[footprint.diningPoiId],
            serverBaseUrl = serverBaseUrl,
            onDismiss = { editingFootprint = null },
            onSave = { attended, actualCost, photoUris, ratingLevel, note, verdict ->
                scope.launch {
                    val sandboxPhotos = LocalFootprintPhotoStore.persistPhotosToSandbox(context, photoUris)
                    container.dao.updateFootprintDetails(
                        footprintId = footprint.footprintId,
                        attendedMembersJson = GatherPointJson.encodeToString(attended),
                        actualCostPerPerson = actualCost,
                        photoUrisJson = GatherPointJson.encodeToString(sandboxPhotos),
                        ratingLevel = ratingLevel,
                        summaryNote = note?.trim()?.takeIf { it.isNotEmpty() },
                    )
                    if (footprint.diningPoiId.isNotBlank()) {
                        if (verdict == null) {
                            container.dao.deleteMerchantPreference(footprint.diningPoiId)
                        } else {
                            container.dao.upsertMerchantPreference(
                                MerchantPreferenceEntity(
                                    poiId = footprint.diningPoiId,
                                    poiName = footprint.diningPoiName,
                                    categoryGroup = "DINING",
                                    verdict = verdict,
                                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                                    updatedAt = OffsetDateTime.now().toString(),
                                    city = footprint.city.takeIf { it.isNotBlank() },
                                    gcj02Lat = footprint.diningGcj02Lat.takeIf { it != 0.0 },
                                    gcj02Lng = footprint.diningGcj02Lng.takeIf { it != 0.0 },
                                ),
                            )
                        }
                    }
                    editingFootprint = null
                    Toast.makeText(context, "手账已保存", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    recapFootprint?.let { footprint ->
        FootprintRecapSheet(
            container = container,
            footprint = footprint,
            onApplyToNote = { generatedText ->
                scope.launch {
                    container.dao.updateFootprintDetails(
                        footprintId = footprint.footprintId,
                        attendedMembersJson = footprint.attendedMembersJson,
                        actualCostPerPerson = footprint.actualCostPerPerson,
                        photoUrisJson = footprint.photoUrisJson,
                        ratingLevel = footprint.ratingLevel,
                        summaryNote = generatedText.take(300),
                    )
                }
            },
            onDismiss = { recapFootprint = null },
        )
    }

    if (showManualFootprintSheet) {
        ManualFootprintSheet(
            container = container,
            defaultCity = resolvedDefaultCity,
            onDismiss = { showManualFootprintSheet = false },
            onSave = { entity, optionalVerdict ->
                scope.launch {
                    val rawPhotos = decodeStringList(entity.photoUrisJson)
                    val sandboxPhotos = LocalFootprintPhotoStore.persistPhotosToSandbox(context, rawPhotos)
                    val savedEntity = entity.copy(
                        photoUrisJson = GatherPointJson.encodeToString(sandboxPhotos),
                    )
                    container.dao.upsertFootprint(savedEntity)
                    if (optionalVerdict != null && savedEntity.diningPoiId.isNotBlank()) {
                        container.dao.upsertMerchantPreference(
                            MerchantPreferenceEntity(
                                poiId = savedEntity.diningPoiId,
                                poiName = savedEntity.diningPoiName,
                                categoryGroup = "DINING",
                                verdict = optionalVerdict,
                                note = savedEntity.summaryNote,
                                updatedAt = OffsetDateTime.now().toString(),
                                city = savedEntity.city.takeIf { it.isNotBlank() },
                                gcj02Lat = savedEntity.diningGcj02Lat.takeIf { it != 0.0 },
                                gcj02Lng = savedEntity.diningGcj02Lng.takeIf { it != 0.0 },
                            ),
                        )
                    }
                    showManualFootprintSheet = false
                    Toast.makeText(context, "已记入聚会足迹", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    if (showAddPreferenceDialog) {
        AddMerchantPreferenceSheet(
            container = container,
            defaultCity = resolvedDefaultCity,
            initialVerdict = addPreferenceInitialVerdict,
            onDismiss = { showAddPreferenceDialog = false },
            onSave = { entity ->
                scope.launch {
                    container.dao.upsertMerchantPreference(entity)
                    hasManuallySelectedVerdict = true
                    selectedVerdictFilter = entity.verdict
                    showAddPreferenceDialog = false
                    val label = when (entity.verdict) {
                        VERDICT_WISHLIST -> "想去"
                        VERDICT_WHITELIST -> "常去"
                        VERDICT_BLACKLIST -> "避雷"
                        else -> "门店清单"
                    }
                    Toast.makeText(context, "已加入$label", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    if (showCreateSquadDialog || editingSquad != null) {
        SquadEditorSheet(
            container = container,
            defaultCity = resolvedDefaultCity,
            initialSquad = editingSquad,
            onDismiss = {
                showCreateSquadDialog = false
                editingSquad = null
            },
            onSave = { name, members ->
                scope.launch {
                    val nowIso = OffsetDateTime.now().toString()
                    val existing = editingSquad
                    val entity = SquadProfileEntity(
                        squadId = existing?.squadId ?: "sq_${UUID.randomUUID().toString().take(8)}",
                        squadName = name.trim(),
                        membersJson = encodeSquadMembers(members),
                        createdAt = existing?.createdAt ?: nowIso,
                        updatedAt = nowIso,
                    )
                    container.dao.upsertSquad(entity)
                    showCreateSquadDialog = false
                    editingSquad = null
                    Toast.makeText(
                        context,
                        if (existing == null) "搭子已创建" else "搭子已更新",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
    }

    if (showDeveloperDialog) {
        DeveloperServerAddressDialog(
            container = container,
            onDismiss = { showDeveloperDialog = false },
        )
    }

    deleteSquadTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteSquadTarget = null },
            containerColor = BgSurface,
            shape = RoundedCornerShape(RadiusDialog),
            title = {
                Text(
                    text = "删除常聚搭子",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
            },
            text = {
                Text(
                    text = "确定删除「${target.squadName}」吗？删除后不会影响已保存的聚会足迹。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            },
            confirmButton = {
                PrimaryActionButton(
                    text = "确认删除",
                    onClick = {
                        scope.launch {
                            container.dao.deleteSquad(target.squadId)
                            deleteSquadTarget = null
                        }
                    },
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteSquadTarget = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("取消", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun SquadProfilesContent(
    squads: List<SquadProfileEntity>,
    onCreateSquad: () -> Unit,
    onEditSquad: (SquadProfileEntity) -> Unit,
    onDeleteSquad: (SquadProfileEntity) -> Unit,
    onToggleMemberActive: (SquadProfileEntity, Int) -> Unit,
    onQuickStartSquad: (String) -> Unit,
    onTriggerDeveloperDialog: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (squads.isNotEmpty()) {
            item(key = "squad_header_action") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "常用搭子（${squads.size}）",
                        style = MaterialTheme.typography.titleMedium.tabularNums(),
                        color = TextPrimary,
                    )
                    SecondaryActionButton(
                        text = "新建搭子",
                        onClick = onCreateSquad,
                        leadingIcon = Icons.Outlined.Add,
                    )
                }
            }
        }

        if (squads.isEmpty()) {
            item(key = "squad_empty") {
                PorcelainCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MissingPhotoPlaceholder(
                            icon = Icons.Outlined.Groups,
                            size = 56.dp,
                            iconSize = 26.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "还没有常聚搭子",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "保存常聚朋友的出发地与忌口，下次一键发起聚会直接带入。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    PrimaryActionButton(
                        text = "创建第一组搭子",
                        onClick = onCreateSquad,
                        leadingIcon = Icons.Outlined.Add,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            items(
                items = squads,
                key = { it.squadId },
            ) { squad ->
                SquadCard(
                    squad = squad,
                    onEdit = { onEditSquad(squad) },
                    onDelete = { onDeleteSquad(squad) },
                    onToggleMemberActive = { index -> onToggleMemberActive(squad, index) },
                    onQuickStart = { onQuickStartSquad(squad.squadId) },
                )
            }
        }

        item(key = "squad_version_footer") {
            HiddenVersionFooter(onTriggerDeveloperDialog = onTriggerDeveloperDialog)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SquadCard(
    squad: SquadProfileEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleMemberActive: (Int) -> Unit,
    onQuickStart: () -> Unit,
) {
    val members = remember(squad.membersJson) { decodeSquadMembers(squad.membersJson) }
    val activeCount = remember(members) { members.count { it.isActive } }
    val missingCoordCount = remember(members) {
        members.count { it.isActive && !isValidCoordinatePair(it.originLat, it.originLng) }
    }

    PorcelainCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = squad.squadName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "本次参与 $activeCount / ${members.size} 人 · 点姓名切换",
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = TextSecondary,
                )
            }
            Row {
                IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "编辑搭子",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "删除搭子",
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (members.isEmpty()) {
            Text(
                text = "暂无成员，点右上角编辑添加朋友",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                members.forEachIndexed { index, member ->
                    FilterChip(
                        selected = member.isActive,
                        onClick = { onToggleMemberActive(index) },
                        label = {
                            val modeLabel = TravelModeOptions.firstOrNull { it.first == member.travelMode }?.second ?: "公交"
                            Text(
                                text = if (member.isActive) {
                                    "${member.nickname} · $modeLabel"
                                } else {
                                    "${member.nickname}（缺席）"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = if (member.isActive) {
                            {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else {
                            null
                        },
                        shape = RoundedCornerShape(RadiusControl),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BgSubtle,
                            selectedLabelColor = InkPrimary,
                            selectedLeadingIconColor = InkPrimary,
                            containerColor = BgSurface,
                            labelColor = TextMuted,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = member.isActive,
                            borderColor = BorderHairline,
                            selectedBorderColor = InkPrimary,
                            borderWidth = 1.dp,
                            selectedBorderWidth = 1.2.dp,
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 38.dp),
                    )
                }
            }
        }

        if (missingCoordCount > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            WarmPill(
                text = "有 $missingCoordCount 位参与成员待确认真实出发地，点右上角编辑",
                tone = WarmPillTone.Danger,
                leadingIcon = Icons.Outlined.LocationOn,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        PrimaryActionButton(
            text = if (activeCount > 0) "一键发起聚会（$activeCount 人）" else "一键发起聚会",
            onClick = onQuickStart,
            enabled = activeCount > 0,
            leadingIcon = Icons.Outlined.FlashOn,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun rememberIsOnline(context: Context): State<Boolean> {
    val state = remember { mutableStateOf(checkCurrentOnline(context)) }
    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            return@DisposableEffect onDispose {}
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                state.value = true
            }

            override fun onLost(network: Network) {
                state.value = checkCurrentOnline(context)
            }

            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities,
            ) {
                state.value = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        }
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
        }
        onDispose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }
    return state
}

private fun checkCurrentOnline(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
