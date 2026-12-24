package com.gatherpoint.mvp.feature.footprint

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Wallet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.LatLngBounds
import com.amap.api.maps.model.MarkerOptions
import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.database.PartyFootprintEntity
import com.gatherpoint.mvp.core.database.SquadProfileEntity
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.HardAvoidTag
import com.gatherpoint.mvp.core.network.ParticipantSource
import com.gatherpoint.mvp.core.network.ParticipantUpsertRequest
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.DangerBg
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.MapPickerDialog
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
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.di.AppContainer
import com.gatherpoint.mvp.feature.party.LandmarkSearchDialog
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.time.OffsetDateTime
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Local-only squad member profile stored inside `SquadProfileEntity.membersJson`.
 * Never hardcode city fallback coordinates here; null means the member has not confirmed a real landmark yet.
 */
@Serializable
data class SquadMemberProfile(
    @SerialName("nickname") val nickname: String,
    @SerialName("origin_name") val originName: String = "",
    @SerialName("origin_lat") val originLat: Double? = null,
    @SerialName("origin_lng") val originLng: Double? = null,
    @SerialName("origin_city") val originCity: String? = null,
    @SerialName("travel_mode") val travelMode: String = "TRANSIT",
    @SerialName("budget_max") val budgetMax: Int = 120,
    @SerialName("hard_avoids") val hardAvoids: List<String> = emptyList(),
    @SerialName("is_active") val isActive: Boolean = true,
)

private val SquadCityPresets: List<String> = listOf(
    "杭州市",
    "上海市",
    "北京市",
    "深圳市",
    "广州市",
    "成都市",
    "南京市",
    "苏州市",
    "武汉市",
    "西安市",
)

private val HardAvoidOptions: List<Pair<String, String>> = listOf(
    "NO_SPICY" to "不吃辣",
    "NO_SEAFOOD" to "不吃海鲜",
    "HALAL" to "清真",
    "NO_BEEF_LAMB" to "不吃牛羊",
    "VEGETARIAN" to "素食",
    "NO_ALCOHOL" to "不饮酒",
)

private val TravelModeOptions: List<Pair<String, String>> = listOf(
    "TRANSIT" to "地铁公交",
    "TAXI" to "打车",
    "DRIVING" to "自驾",
)

private val RatingOptions: List<Triple<String, String, WarmPillTone>> = listOf(
    Triple("RECOMMEND", "值得二刷", WarmPillTone.Safe),
    Triple("NORMAL", "中规中矩", WarmPillTone.Subtle),
    Triple("AVOID", "踩雷避坑", WarmPillTone.Danger),
)

@Composable
fun FootprintScreen(
    container: AppContainer,
    onQuickStartSquad: (squadId: String) -> Unit,
    onJumpToPartyLobby: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val footprints by container.dao.observeFootprints().collectAsState(initial = emptyList())
    val squads by container.dao.observeSquads().collectAsState(initial = emptyList())
    val preferences by container.dao.observeMerchantPreferences().collectAsState(initial = emptyList())
    val defaultCity by container.lastCity.collectAsState()
    val isOnline by rememberIsOnline(context)

    var selectedSegment by rememberSaveable { mutableIntStateOf(0) } // 0: 城市足迹, 1: 常聚搭子
    var viewMode by rememberSaveable { mutableIntStateOf(0) } // 0: 聚会手账, 1: 点亮地图

    var editingFootprint by remember { mutableStateOf<PartyFootprintEntity?>(null) }
    var editingSquad by remember { mutableStateOf<SquadProfileEntity?>(null) }
    var showCreateSquadDialog by remember { mutableStateOf(false) }
    var deleteSquadTarget by remember { mutableStateOf<SquadProfileEntity?>(null) }

    LaunchedEffect(Unit) {
        container.autoArchiveCompletedSessions()
    }

    val preferenceByPoiId = remember(preferences) {
        preferences.associateBy { it.poiId }
    }
    val blacklistCount = remember(preferences) {
        preferences.count { it.verdict.equals("BLACKLIST", ignoreCase = true) }
    }
    val topHubName = remember(footprints) {
        footprints
            .map { it.hubName.trim() }
            .filter { it.isNotEmpty() }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
            ?: "暂无"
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
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            TwoWaySegmentBar(
                leftLabel = "城市足迹",
                rightLabel = "常聚搭子",
                selectedIndex = selectedSegment,
                onSelect = { selectedSegment = it },
            )
        }

        if (selectedSegment == 0) {
            FootprintHistoryContent(
                footprints = footprints,
                preferences = preferences,
                preferenceByPoiId = preferenceByPoiId,
                topHubName = topHubName,
                blacklistCount = blacklistCount,
                isOnline = isOnline,
                viewMode = viewMode,
                onViewModeChange = { viewMode = it },
                onJumpToPartyLobby = onJumpToPartyLobby,
                onEditFootprint = { editingFootprint = it },
                onRemovePreference = { poiId ->
                    scope.launch {
                        container.dao.deleteMerchantPreference(poiId)
                        Toast.makeText(context, "已移出名单", Toast.LENGTH_SHORT).show()
                    }
                },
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
            )
        }
    }

    editingFootprint?.let { footprint ->
        EditFootprintSheet(
            footprint = footprint,
            existingPreference = preferenceByPoiId[footprint.diningPoiId],
            onDismiss = { editingFootprint = null },
            onSave = { attended, actualCost, photoUris, ratingLevel, note, verdict ->
                scope.launch {
                    container.dao.updateFootprintDetails(
                        footprintId = footprint.footprintId,
                        attendedMembersJson = GatherPointJson.encodeToString(attended),
                        actualCostPerPerson = actualCost,
                        photoUrisJson = GatherPointJson.encodeToString(photoUris),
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

    if (showCreateSquadDialog || editingSquad != null) {
        SquadEditorDialog(
            container = container,
            defaultCity = defaultCity,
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

    deleteSquadTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteSquadTarget = null },
            containerColor = BgSurface,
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
private fun TwoWaySegmentBar(
    leftLabel: String,
    rightLabel: String,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(BgSubtle)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf(leftLabel, rightLabel).forEachIndexed { index, label ->
            val selected = selectedIndex == index
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (selected) BgSurface else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(index) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) BrandPrimary else TextSecondary,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FootprintHistoryContent(
    footprints: List<PartyFootprintEntity>,
    preferences: List<MerchantPreferenceEntity>,
    preferenceByPoiId: Map<String, MerchantPreferenceEntity>,
    topHubName: String,
    blacklistCount: Int,
    isOnline: Boolean,
    viewMode: Int,
    onViewModeChange: (Int) -> Unit,
    onJumpToPartyLobby: () -> Unit,
    onEditFootprint: (PartyFootprintEntity) -> Unit,
    onRemovePreference: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Offline badge when device has no internet
        if (!isOnline) {
            item(key = "offline_banner") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(BgSubtle)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "当前处于离线状态 · 展示已保存的定案与足迹",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        // Minimal 3-number summary strip (no annual charts or complex profiling)
        item(key = "summary_strip") {
            PorcelainCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SummaryStatCell(
                        value = "${footprints.size} 局",
                        label = "累计聚会",
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(GatherPointThemeTokens.extendedColors.dividerSubtle),
                    )
                    SummaryStatCell(
                        value = topHubName,
                        label = "常去商圈",
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(GatherPointThemeTokens.extendedColors.dividerSubtle),
                    )
                    SummaryStatCell(
                        value = "$blacklistCount 店",
                        label = "避雷名单",
                    )
                }
            }
        }

        // Toggle between 聚会手账 and 点亮地图
        item(key = "view_mode_toggle") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ModeChip(
                    text = "聚会手账",
                    icon = Icons.Rounded.Book,
                    selected = viewMode == 0,
                    onClick = { onViewModeChange(0) },
                    modifier = Modifier.weight(1f),
                )
                ModeChip(
                    text = "点亮地图",
                    icon = Icons.Rounded.Map,
                    selected = viewMode == 1,
                    onClick = { onViewModeChange(1) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (viewMode == 1) {
            item(key = "footprint_map") {
                FootprintMapCard(
                    footprints = footprints,
                    preferenceByPoiId = preferenceByPoiId,
                )
            }

            if (preferences.isNotEmpty()) {
                item(key = "preferences_list") {
                    PreferenceTagListCard(
                        preferences = preferences,
                        onRemove = onRemovePreference,
                    )
                }
            }
        } else if (footprints.isEmpty()) {
            // Cold-start zero-data warm guide card
            item(key = "cold_start_empty") {
                PorcelainCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MissingPhotoPlaceholder(
                            icon = Icons.Rounded.LocationOn,
                            size = 56.dp,
                            iconSize = 26.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "还没有聚会足迹",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "定案超过 12 小时或手动结束的聚会自动存放在这里，离线也能回看。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    PrimaryActionButton(
                        text = "去发起第一场聚会",
                        onClick = onJumpToPartyLobby,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            items(
                items = footprints,
                key = { it.footprintId },
            ) { footprint ->
                FootprintJournalCard(
                    footprint = footprint,
                    preference = preferenceByPoiId[footprint.diningPoiId],
                    onEdit = { onEditFootprint(footprint) },
                )
            }
        }

        item(key = "bottom_space") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SummaryStatCell(
    value: String,
    label: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(min = 76.dp, max = 112.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.tabularNums(),
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun ModeChip(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick),
        color = if (selected) BrandTint else BgSurface,
        shape = RoundedCornerShape(12.dp),
        shadowElevation = if (selected) 0.dp else 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) BrandPrimary else TextSecondary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) BrandPrimary else TextSecondary,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FootprintJournalCard(
    footprint: PartyFootprintEntity,
    preference: MerchantPreferenceEntity?,
    onEdit: () -> Unit,
) {
    val summaryMap = remember(footprint.planSummaryJson) { decodeStringMap(footprint.planSummaryJson) }
    val participants = remember(footprint.participantsJson) { decodeStringList(footprint.participantsJson) }
    val attended = remember(footprint.attendedMembersJson) { decodeStringList(footprint.attendedMembersJson) }
    val photoUris = remember(footprint.photoUrisJson) { decodeStringList(footprint.photoUrisJson) }

    val planSummaryText = remember(footprint, summaryMap) {
        buildList {
            add(summaryMap["dining_name"]?.takeIf { it.isNotBlank() } ?: footprint.diningPoiName)
            val afterName = summaryMap["after_name"]?.takeIf { it.isNotBlank() } ?: footprint.afterPoiName
            if (!afterName.isNullOrBlank()) {
                add(afterName)
            }
        }.joinToString(" + ")
    }
    val timeText = remember(footprint.visitedAt) {
        NativeHelpers.formatIsoTimeShort(footprint.visitedAt).ifBlank { "时间待补" }
    }
    val budgetLabel = footprint.budgetPerPerson?.let { "预算约 ¥${it.roundToInt()}/人" } ?: "人均待定"
    val actualLabel = footprint.actualCostPerPerson?.let { "实付 ¥${it.roundToInt()}/人" } ?: "未记实付"
    val ratingDisplay = RatingOptions.firstOrNull { it.first == footprint.ratingLevel }

    PorcelainCard(onClick = onEdit) {
        // Header: Title + rating/preference badge + edit button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = footprint.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                // 1. Plan summary
                Text(
                    text = planSummaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = BrandPrimary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "编辑手账",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 2. Time & 3. Venue/Hub
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = TextSecondary,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = listOf(footprint.city, footprint.hubName)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                        .ifBlank { "地点未填" },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 4. Participants & 5. Actual attendance
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.People,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(15.dp),
            )
            val peopleText = if (participants.isNotEmpty()) {
                "参与：${participants.joinToString("、")}"
            } else {
                "参与：未记录成员"
            }
            val attendSuffix = if (attended.isNotEmpty()) {
                "  ·  实到 ${attended.size} 人"
            } else {
                "  ·  待标实到"
            }
            Text(
                text = peopleText + attendSuffix,
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 6. Budget vs Actual per person
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Wallet,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "$budgetLabel  ·  $actualLabel",
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = TextPrimary,
            )
        }

        // 7. Local-only photo collage (never uploaded)
        if (photoUris.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                photoUris.forEach { rawUri ->
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(BrandTint),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = Uri.parse(rawUri),
                            contentDescription = "本机聚会合照",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        // 8. Personal rating, list status & notes
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (ratingDisplay != null) {
                WarmPill(
                    text = ratingDisplay.second,
                    tone = ratingDisplay.third,
                    leadingIcon = Icons.Rounded.Star,
                )
            } else {
                WarmPill(
                    text = "待评价",
                    tone = WarmPillTone.Subtle,
                )
            }

            when (preference?.verdict?.uppercase()) {
                "WHITELIST" -> WarmPill(
                    text = "红榜收藏",
                    tone = WarmPillTone.Safe,
                    leadingIcon = Icons.Rounded.ThumbUp,
                )
                "BLACKLIST" -> WarmPill(
                    text = "避雷拉黑",
                    tone = WarmPillTone.Danger,
                    leadingIcon = Icons.Rounded.Block,
                )
            }

            if (photoUris.isEmpty()) {
                WarmPill(
                    text = "仅存本机 · 可补合照",
                    tone = WarmPillTone.Subtle,
                    leadingIcon = Icons.Rounded.AddPhotoAlternate,
                )
            } else {
                WarmPill(
                    text = "合照仅存本机",
                    tone = WarmPillTone.Subtle,
                )
            }
        }

        val noteText = footprint.summaryNote?.trim().orEmpty()
        val highlight = summaryMap["highlight"]?.trim().orEmpty()
        val displayNote = noteText.ifBlank { highlight }
        if (displayNote.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = displayNote,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FootprintMapCard(
    footprints: List<PartyFootprintEntity>,
    preferenceByPoiId: Map<String, MerchantPreferenceEntity>,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember { MapView(context) }

    val validFootprints = remember(footprints) {
        footprints.filter { it.diningGcj02Lat != 0.0 && it.diningGcj02Lng != 0.0 }
    }
    val goldMarkerBitmap = remember { createDotMarkerBitmap(0xFFD97706.toInt()) }
    val grayMarkerBitmap = remember { createDotMarkerBitmap(0xFF6B6560.toInt()) }

    DisposableEffect(lifecycleOwner, mapView) {
        mapView.onCreate(null)
        var destroyed = false
        val destroyOnce = {
            if (!destroyed) {
                destroyed = true
                mapView.onDestroy()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_DESTROY -> destroyOnce()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!destroyed) {
                mapView.onPause()
            }
            destroyOnce()
            goldMarkerBitmap.recycle()
            grayMarkerBitmap.recycle()
        }
    }

    PorcelainCard(contentPadding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "已点亮 ${validFootprints.size} 处足迹",
                style = MaterialTheme.typography.titleSmall.tabularNums(),
                color = TextPrimary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LegendDot(color = Color(0xFFD97706), label = "红榜/足迹")
                LegendDot(color = Color(0xFF6B6560), label = "避雷灰标")
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(BgSubtle),
        ) {
            AndroidView(
                factory = {
                    mapView.apply {
                        setOnTouchListener { v, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                                    v.parent?.requestDisallowInterceptTouchEvent(true)
                                }
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                    v.parent?.requestDisallowInterceptTouchEvent(false)
                                }
                            }
                            false
                        }
                        map?.uiSettings?.apply {
                            isZoomControlsEnabled = false
                            isCompassEnabled = false
                            isScaleControlsEnabled = true
                        }
                    }
                },
                update = { view ->
                    val aMap = view.map ?: return@AndroidView
                    aMap.clear()
                    if (validFootprints.isEmpty()) {
                        aMap.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(30.2741, 120.1551), 11f))
                    } else {
                        val boundsBuilder = LatLngBounds.builder()
                        validFootprints.forEach { fp ->
                            val latLng = LatLng(fp.diningGcj02Lat, fp.diningGcj02Lng)
                            val isBlack = preferenceByPoiId[fp.diningPoiId]
                                ?.verdict
                                ?.equals("BLACKLIST", ignoreCase = true) == true
                            aMap.addMarker(
                                MarkerOptions()
                                    .position(latLng)
                                    .title(fp.diningPoiName)
                                    .snippet(if (isBlack) "避雷名单 · ${fp.hubName}" else "${fp.hubName} · ${NativeHelpers.formatIsoTimeShort(fp.visitedAt)}")
                                    .icon(
                                        BitmapDescriptorFactory.fromBitmap(
                                            if (isBlack) grayMarkerBitmap else goldMarkerBitmap,
                                        ),
                                    ),
                            )
                            boundsBuilder.include(latLng)
                        }
                        if (validFootprints.size == 1) {
                            val single = validFootprints.first()
                            aMap.moveCamera(
                                CameraUpdateFactory.newLatLngZoom(
                                    LatLng(single.diningGcj02Lat, single.diningGcj02Lng),
                                    13.5f,
                                ),
                            )
                        } else {
                            runCatching {
                                aMap.moveCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 96))
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
        )
    }
}

@Composable
private fun PreferenceTagListCard(
    preferences: List<MerchantPreferenceEntity>,
    onRemove: (String) -> Unit,
) {
    PorcelainCard {
        Text(
            text = "红黑榜门店（${preferences.size}）",
            style = MaterialTheme.typography.titleSmall.tabularNums(),
            color = TextPrimary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        preferences.forEachIndexed { idx, pref ->
            if (idx > 0) {
                HorizontalDivider(
                    color = GatherPointThemeTokens.extendedColors.dividerSubtle,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
            val isBlack = pref.verdict.equals("BLACKLIST", ignoreCase = true)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        WarmPill(
                            text = if (isBlack) "避雷" else "红榜",
                            tone = if (isBlack) WarmPillTone.Danger else WarmPillTone.Safe,
                        )
                        Text(
                            text = pref.poiName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    pref.note?.takeIf { it.isNotBlank() }?.let { note ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = { onRemove(pref.poiId) },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "移除",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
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
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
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
                    leadingIcon = Icons.Rounded.Add,
                )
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
                            icon = Icons.Rounded.Groups,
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
                                text = "保存常聚朋友的出发地与忌口，下次点「1 秒开局」直接带入征集大厅。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    PrimaryActionButton(
                        text = "创建第一组搭子",
                        onClick = onCreateSquad,
                        leadingIcon = Icons.Rounded.Add,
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

        item(key = "squad_bottom_space") {
            Spacer(modifier = Modifier.height(16.dp))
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
                    text = "本次参与 $activeCount / ${members.size} 人（点击姓名切换参与或临时缺席）",
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = TextSecondary,
                )
            }
            Row {
                IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "编辑搭子",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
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
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else {
                            null
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BrandTint,
                            selectedLabelColor = BrandPrimary,
                            selectedLeadingIconColor = BrandPrimary,
                            containerColor = BgSubtle,
                            labelColor = TextMuted,
                        ),
                        border = null,
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                    )
                }
            }
        }

        if (missingCoordCount > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            WarmPill(
                text = "有 $missingCoordCount 位参与成员待确认真实出发地，点右上角编辑",
                tone = WarmPillTone.Danger,
                leadingIcon = Icons.Rounded.LocationOn,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        PrimaryActionButton(
            text = if (activeCount > 0) "1 秒开局（$activeCount 人）" else "1 秒开局",
            onClick = onQuickStart,
            enabled = activeCount > 0,
            leadingIcon = Icons.Rounded.FlashOn,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EditFootprintSheet(
    footprint: PartyFootprintEntity,
    existingPreference: MerchantPreferenceEntity?,
    onDismiss: () -> Unit,
    onSave: (
        attended: List<String>,
        actualCost: Double?,
        photoUris: List<String>,
        ratingLevel: String?,
        note: String?,
        verdict: String?,
    ) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val initialParticipants = remember(footprint.participantsJson) { decodeStringList(footprint.participantsJson) }
    val initialAttended = remember(footprint.attendedMembersJson) { decodeStringList(footprint.attendedMembersJson) }
    val initialPhotos = remember(footprint.photoUrisJson) { decodeStringList(footprint.photoUrisJson) }

    var allMembers by remember(footprint.footprintId) {
        mutableStateOf((initialParticipants + initialAttended).distinct())
    }
    var selectedAttended by remember(footprint.footprintId) {
        mutableStateOf(
            if (initialAttended.isNotEmpty()) initialAttended.toSet() else initialParticipants.toSet(),
        )
    }
    var newAttendeeName by remember { mutableStateOf("") }
    var actualCostText by remember(footprint.footprintId) {
        mutableStateOf(footprint.actualCostPerPerson?.roundToInt()?.toString().orEmpty())
    }
    var photoUris by remember(footprint.footprintId) { mutableStateOf(initialPhotos) }
    var selectedRating by remember(footprint.footprintId) { mutableStateOf(footprint.ratingLevel) }
    var noteText by remember(footprint.footprintId) { mutableStateOf(footprint.summaryNote.orEmpty()) }
    var selectedVerdict by remember(footprint.footprintId, existingPreference) {
        mutableStateOf(existingPreference?.verdict?.uppercase())
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6),
    ) { uris ->
        if (uris.isNotEmpty()) {
            val newStrings = uris.map { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                uri.toString()
            }
            photoUris = (photoUris + newStrings).distinct()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "编辑手账 · ${footprint.title}",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            // Local photos section
            Text(
                text = "合照（仅保存在本机，不会上传）",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    color = BrandTint,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = "添加合照",
                            tint = BrandPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "加图",
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandPrimary,
                        )
                    }
                }

                photoUris.forEach { rawUri ->
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BgSubtle),
                    ) {
                        AsyncImage(
                            model = Uri.parse(rawUri),
                            contentDescription = "本机合照",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(36.dp)
                                .clickable { photoUris = photoUris - rawUri },
                            contentAlignment = Alignment.TopEnd,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xB31C1917)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "移除照片",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Actual attendance
            Text(
                text = "实到成员（${selectedAttended.size} 人）",
                style = MaterialTheme.typography.labelLarge.tabularNums(),
                color = TextPrimary,
            )
            if (allMembers.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    allMembers.forEach { name ->
                        val checked = name in selectedAttended
                        FilterChip(
                            selected = checked,
                            onClick = {
                                selectedAttended = if (checked) {
                                    selectedAttended - name
                                } else {
                                    selectedAttended + name
                                }
                            },
                            label = { Text(name, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SafeBg,
                                selectedLabelColor = SafeFg,
                                containerColor = BgSubtle,
                                labelColor = TextSecondary,
                            ),
                            border = null,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = newAttendeeName,
                    onValueChange = { newAttendeeName = it },
                    placeholder = { Text("补录实到成员昵称") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = warmFieldColors(),
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = "添加",
                    onClick = {
                        val clean = newAttendeeName.trim()
                        if (clean.isNotEmpty()) {
                            allMembers = (allMembers + clean).distinct()
                            selectedAttended = selectedAttended + clean
                            newAttendeeName = ""
                        }
                    },
                )
            }

            // Actual cost per person
            OutlinedTextField(
                value = actualCostText,
                onValueChange = { input -> actualCostText = input.filter { it.isDigit() || it == '.' } },
                label = { Text("实付人均（元，可留空）") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                colors = warmFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            // Rating level
            Text(
                text = "个人评价",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RatingOptions.forEach { (code, label, tone) ->
                    val isSelected = selectedRating == code
                    val (selectedBg, selectedFg) = when (tone) {
                        WarmPillTone.Safe -> SafeBg to SafeFg
                        WarmPillTone.Danger -> DangerBg to DangerFg
                        else -> BrandTint to BrandPrimary
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedRating = if (isSelected) null else code
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = selectedBg,
                            selectedLabelColor = selectedFg,
                            containerColor = BgSubtle,
                            labelColor = TextSecondary,
                        ),
                        border = null,
                    )
                }
            }

            // Local Red / Black list toggle
            if (footprint.diningPoiId.isNotBlank()) {
                Text(
                    text = "红黑榜标记（${footprint.diningPoiName}）",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedVerdict == "WHITELIST",
                        onClick = {
                            selectedVerdict = if (selectedVerdict == "WHITELIST") null else "WHITELIST"
                        },
                        label = { Text("加入红榜", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(Icons.Rounded.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SafeBg,
                            selectedLabelColor = SafeFg,
                            selectedLeadingIconColor = SafeFg,
                            containerColor = BgSubtle,
                            labelColor = TextSecondary,
                        ),
                        border = null,
                    )
                    FilterChip(
                        selected = selectedVerdict == "BLACKLIST",
                        onClick = {
                            selectedVerdict = if (selectedVerdict == "BLACKLIST") null else "BLACKLIST"
                        },
                        label = { Text("避雷拉黑", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(Icons.Rounded.ThumbDown, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DangerBg,
                            selectedLabelColor = DangerFg,
                            selectedLeadingIconColor = DangerFg,
                            containerColor = BgSubtle,
                            labelColor = TextSecondary,
                        ),
                        border = null,
                    )
                }
            }

            // Personal notes
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("一句话备注（推荐菜、包厢体验或避坑点）") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(12.dp),
                colors = warmFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                PrimaryActionButton(
                    text = "保存手账",
                    onClick = {
                        onSave(
                            selectedAttended.toList(),
                            actualCostText.toDoubleOrNull(),
                            photoUris,
                            selectedRating,
                            noteText,
                            selectedVerdict,
                        )
                    },
                    modifier = Modifier.weight(1.4f),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SquadEditorDialog(
    container: AppContainer,
    defaultCity: String,
    initialSquad: SquadProfileEntity?,
    onDismiss: () -> Unit,
    onSave: (String, List<SquadMemberProfile>) -> Unit,
) {
    var squadName by remember(initialSquad) { mutableStateOf(initialSquad?.squadName.orEmpty()) }
    var members by remember(initialSquad) {
        mutableStateOf(
            initialSquad?.let { decodeSquadMembers(it.membersJson) } ?: emptyList(),
        )
    }
    var editorCity by remember(initialSquad, defaultCity) {
        mutableStateOf(
            resolveSquadSessionCity(
                members = initialSquad?.let { decodeSquadMembers(it.membersJson) } ?: emptyList(),
                fallbackCity = defaultCity,
            ),
        )
    }
    var draftNickname by remember { mutableStateOf("") }
    var draftOriginName by remember { mutableStateOf("") }
    var draftOriginLat by remember { mutableStateOf<Double?>(null) }
    var draftOriginLng by remember { mutableStateOf<Double?>(null) }
    var draftOriginCity by remember { mutableStateOf<String?>(null) }
    var draftTravelMode by remember { mutableStateOf("TRANSIT") }
    var draftBudget by remember { mutableStateOf("120") }
    var draftAvoids by remember { mutableStateOf(setOf<String>()) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showLandmarkSearchDialog by remember { mutableStateOf(false) }
    var showMapPickerDialog by remember { mutableStateOf(false) }

    val normalizedEditorCity = editorCity.trim().ifBlank { defaultCity.trim().ifBlank { "杭州市" } }
    val draftHasValidCoords = isValidCoordinatePair(draftOriginLat, draftOriginLng) &&
        draftOriginName.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = {
            Text(
                text = if (initialSquad == null) "新建常聚搭子" else "编辑常聚搭子",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = squadName,
                    onValueChange = {
                        squadName = it
                        errorText = null
                    },
                    label = { Text("搭子名称") },
                    placeholder = { Text("如：周五老友局") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = warmFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "搭子所在城市（搜索地标与地图选点会锁定该城市）",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                )
                OutlinedTextField(
                    value = editorCity,
                    onValueChange = {
                        editorCity = it
                        errorText = null
                    },
                    placeholder = { Text("例如：北京市、上海市") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = warmFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SquadCityPresets.forEach { presetCity ->
                        FilterChip(
                            selected = normalizedEditorCity == presetCity,
                            onClick = {
                                editorCity = presetCity
                                errorText = null
                            },
                            label = { Text(presetCity, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandTint,
                                selectedLabelColor = BrandPrimary,
                                containerColor = BgSubtle,
                                labelColor = TextSecondary,
                            ),
                            border = null,
                        )
                    }
                }

                if (members.isNotEmpty()) {
                    Text(
                        text = "已加入成员（${members.size} 人）",
                        style = MaterialTheme.typography.labelLarge.tabularNums(),
                        color = TextPrimary,
                    )
                    members.forEachIndexed { idx, member ->
                        val memberHasCoords = isValidCoordinatePair(member.originLat, member.originLng)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(BgSubtle)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = listOfNotNull(
                                        member.nickname,
                                        member.originName.takeIf { it.isNotBlank() } ?: "未确认出发地",
                                        member.originCity?.takeIf { it.isNotBlank() },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val modeText = TravelModeOptions.firstOrNull { it.first == member.travelMode }?.second ?: "地铁公交"
                                val avoidsText = member.hardAvoids.mapNotNull { code ->
                                    HardAvoidOptions.firstOrNull { it.first == code }?.second
                                }.joinToString("、")
                                Text(
                                    text = listOfNotNull(
                                        modeText,
                                        "预算 ¥${member.budgetMax}",
                                        avoidsText.takeIf { it.isNotBlank() },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (memberHasCoords) {
                                    Text(
                                        text = "已确认坐标",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SafeFg,
                                    )
                                } else {
                                    Text(
                                        text = "缺少真实坐标，请移除后重新搜索或选点",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DangerFg,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { members = members.toMutableList().apply { removeAt(idx) } },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "删除成员",
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = GatherPointThemeTokens.extendedColors.dividerSubtle)

                Text(
                    text = "添加成员",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = draftNickname,
                        onValueChange = {
                            draftNickname = it
                            errorText = null
                        },
                        placeholder = { Text("昵称（如：阿哲）") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = warmFieldColors(),
                        modifier = Modifier.weight(1.4f),
                    )
                    OutlinedTextField(
                        value = draftBudget,
                        onValueChange = { draftBudget = it.filter(Char::isDigit) },
                        placeholder = { Text("预算") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        colors = warmFieldColors(),
                        modifier = Modifier.weight(0.9f),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (draftHasValidCoords) SafeBg else BgSubtle,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (draftHasValidCoords) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = draftOriginName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                WarmPill(
                                    text = "已确认坐标",
                                    tone = WarmPillTone.Safe,
                                    leadingIcon = Icons.Rounded.CheckCircle,
                                )
                            }
                            Text(
                                text = listOfNotNull(
                                    draftOriginCity?.takeIf { it.isNotBlank() },
                                    String.format(
                                        Locale.US,
                                        "%.4f, %.4f",
                                        draftOriginLat,
                                        draftOriginLng,
                                    ),
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall.tabularNums(),
                                color = SafeFg,
                            )
                        } else {
                            Text(
                                text = "出发地未确认",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "请通过下方「搜索地标」或「地图选点」获取真实位置坐标",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryActionButton(
                        text = "搜索地标",
                        onClick = { showLandmarkSearchDialog = true },
                        leadingIcon = Icons.Rounded.Search,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    )
                    SecondaryActionButton(
                        text = "地图选点",
                        onClick = { showMapPickerDialog = true },
                        leadingIcon = Icons.Rounded.MyLocation,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TravelModeOptions.forEach { (code, label) ->
                        FilterChip(
                            selected = draftTravelMode == code,
                            onClick = { draftTravelMode = code },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandTint,
                                selectedLabelColor = BrandPrimary,
                                containerColor = BgSubtle,
                                labelColor = TextSecondary,
                            ),
                            border = null,
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HardAvoidOptions.forEach { (code, label) ->
                        val picked = code in draftAvoids
                        FilterChip(
                            selected = picked,
                            onClick = {
                                draftAvoids = if (picked) draftAvoids - code else draftAvoids + code
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DangerBg,
                                selectedLabelColor = DangerFg,
                                containerColor = BgSubtle,
                                labelColor = TextSecondary,
                            ),
                            border = null,
                        )
                    }
                }

                SecondaryActionButton(
                    text = "加入这位成员",
                    onClick = {
                        if (members.size >= 8) {
                            errorText = "每组搭子最多 8 人"
                            return@SecondaryActionButton
                        }
                        val validationError = validateSquadMemberDraft(
                            nickname = draftNickname,
                            originName = draftOriginName,
                            originLat = draftOriginLat,
                            originLng = draftOriginLng,
                        )
                        if (validationError != null) {
                            errorText = validationError
                            return@SecondaryActionButton
                        }
                        members = members + SquadMemberProfile(
                            nickname = draftNickname.trim(),
                            originName = draftOriginName.trim(),
                            originLat = requireNotNull(draftOriginLat),
                            originLng = requireNotNull(draftOriginLng),
                            originCity = draftOriginCity?.takeIf { it.isNotBlank() } ?: normalizedEditorCity,
                            travelMode = draftTravelMode,
                            budgetMax = draftBudget.toIntOrNull()?.coerceIn(20, 2000) ?: 120,
                            hardAvoids = draftAvoids.toList(),
                            isActive = true,
                        )
                        draftNickname = ""
                        draftOriginName = ""
                        draftOriginLat = null
                        draftOriginLng = null
                        draftOriginCity = null
                        draftAvoids = emptySet()
                        errorText = null
                    },
                    leadingIcon = Icons.Rounded.Add,
                    modifier = Modifier.fillMaxWidth(),
                )

                errorText?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = DangerFg,
                    )
                }
            }
        },
        confirmButton = {
            PrimaryActionButton(
                text = "保存搭子",
                onClick = {
                    if (squadName.isBlank()) {
                        errorText = "请先填写搭子名称"
                        return@PrimaryActionButton
                    }
                    val hasPendingDraft = draftNickname.isNotBlank() ||
                        draftOriginName.isNotBlank() ||
                        draftOriginLat != null ||
                        draftOriginLng != null
                    val finalMembers = if (hasPendingDraft) {
                        if (members.size >= 8) {
                            errorText = "每组搭子最多 8 人"
                            return@PrimaryActionButton
                        }
                        val validationError = validateSquadMemberDraft(
                            nickname = draftNickname,
                            originName = draftOriginName,
                            originLat = draftOriginLat,
                            originLng = draftOriginLng,
                        )
                        if (validationError != null) {
                            errorText = validationError
                            return@PrimaryActionButton
                        }
                        members + SquadMemberProfile(
                            nickname = draftNickname.trim(),
                            originName = draftOriginName.trim(),
                            originLat = requireNotNull(draftOriginLat),
                            originLng = requireNotNull(draftOriginLng),
                            originCity = draftOriginCity?.takeIf { it.isNotBlank() } ?: normalizedEditorCity,
                            travelMode = draftTravelMode,
                            budgetMax = draftBudget.toIntOrNull()?.coerceIn(20, 2000) ?: 120,
                            hardAvoids = draftAvoids.toList(),
                            isActive = true,
                        )
                    } else {
                        members
                    }
                    if (finalMembers.isEmpty()) {
                        errorText = "请至少添加 1 位成员"
                        return@PrimaryActionButton
                    }
                    val invalidExisting = finalMembers.firstOrNull { member ->
                        validateSquadMemberDraft(
                            nickname = member.nickname,
                            originName = member.originName,
                            originLat = member.originLat,
                            originLng = member.originLng,
                        ) != null
                    }
                    if (invalidExisting != null) {
                        errorText = "成员「${invalidExisting.nickname}」缺少真实坐标，请移除后重新搜索或选点"
                        return@PrimaryActionButton
                    }
                    onSave(squadName, finalMembers)
                },
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("取消", color = TextSecondary)
            }
        },
    )

    if (showLandmarkSearchDialog) {
        LandmarkSearchDialog(
            container = container,
            city = normalizedEditorCity,
            initialKeyword = draftOriginName,
            onDismiss = { showLandmarkSearchDialog = false },
            onSelect = { cand ->
                draftOriginName = cand.name
                draftOriginLat = cand.gcj02Lat
                draftOriginLng = cand.gcj02Lng
                draftOriginCity = normalizedEditorCity
                errorText = null
                showLandmarkSearchDialog = false
            },
        )
    }

    if (showMapPickerDialog) {
        MapPickerDialog(
            city = normalizedEditorCity,
            initialLat = draftOriginLat,
            initialLng = draftOriginLng,
            title = "地图选点（$normalizedEditorCity）",
            onDismiss = { showMapPickerDialog = false },
            onConfirm = { cand ->
                draftOriginName = cand.name
                draftOriginLat = cand.gcj02Lat
                draftOriginLng = cand.gcj02Lng
                draftOriginCity = normalizedEditorCity
                errorText = null
                showMapPickerDialog = false
            },
        )
    }
}

@Composable
private fun warmFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = BgSubtle,
    unfocusedContainerColor = BgSubtle,
    focusedBorderColor = BrandPrimary,
    unfocusedBorderColor = Color.Transparent,
)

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

private fun createDotMarkerBitmap(fillColor: Int): Bitmap {
    val size = 48
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 20f, borderPaint)
    canvas.drawCircle(cx, cy, 15f, fillPaint)
    return bitmap
}

fun isValidCoordinatePair(lat: Double?, lng: Double?): Boolean {
    if (lat == null || lng == null) return false
    if (!lat.isFinite() || !lng.isFinite()) return false
    if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return false
    if (lat == 0.0 && lng == 0.0) return false
    return true
}

fun validateSquadMemberDraft(
    nickname: String,
    originName: String,
    originLat: Double?,
    originLng: Double?,
): String? {
    if (nickname.trim().isEmpty()) {
        return "请先填写成员昵称"
    }
    if (originName.trim().isEmpty() || !isValidCoordinatePair(originLat, originLng)) {
        return "请先通过搜索地标或地图选点确认出发地位置"
    }
    return null
}

fun buildSquadBatchParticipants(
    members: List<SquadMemberProfile>,
): Result<List<ParticipantUpsertRequest>> {
    val activeMembers = members.filter { it.isActive }
    if (activeMembers.isEmpty()) {
        return Result.failure(IllegalStateException("请先勾选至少 1 位参与成员"))
    }
    val missingCoordMember = activeMembers.firstOrNull { !isValidCoordinatePair(it.originLat, it.originLng) }
    if (missingCoordMember != null) {
        return Result.failure(
            IllegalStateException("成员「${missingCoordMember.nickname}」缺少真实坐标，请先编辑搭子确认出发地"),
        )
    }
    val participants = activeMembers.map { member ->
        val mode = runCatching {
            TravelMode.valueOf(member.travelMode)
        }.getOrDefault(TravelMode.TRANSIT)
        val avoids = member.hardAvoids.mapNotNull { raw ->
            runCatching { HardAvoidTag.valueOf(raw) }.getOrNull()
        }
        ParticipantUpsertRequest(
            nickname = member.nickname.trim(),
            originName = member.originName.trim().ifBlank { "已确认地点" },
            originGcj02Lat = requireNotNull(member.originLat),
            originGcj02Lng = requireNotNull(member.originLng),
            travelMode = mode,
            budgetMax = member.budgetMax,
            hardAvoidTags = avoids,
            isActive = true,
            source = ParticipantSource.MANUAL,
        )
    }
    return Result.success(participants)
}

fun resolveSquadSessionCity(
    members: List<SquadMemberProfile>,
    fallbackCity: String,
): String {
    val majorityCity = members
        .asSequence()
        .filter { it.isActive }
        .mapNotNull { it.originCity?.trim()?.takeIf(String::isNotEmpty) }
        .groupingBy { it }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key
    return majorityCity ?: fallbackCity.trim().ifBlank { "杭州市" }
}

internal fun decodeSquadMembers(raw: String): List<SquadMemberProfile> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        GatherPointJson.decodeFromString<List<SquadMemberProfile>>(raw)
    }.recoverCatching {
        GatherPointJson.decodeFromString<List<String>>(raw).map { name ->
            SquadMemberProfile(nickname = name)
        }
    }.getOrDefault(emptyList())
}

internal fun encodeSquadMembers(members: List<SquadMemberProfile>): String {
    return GatherPointJson.encodeToString(members)
}

private fun decodeStringList(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        GatherPointJson.decodeFromString<List<String>>(raw)
    }.getOrDefault(emptyList())
}

private fun decodeStringMap(raw: String): Map<String, String> {
    if (raw.isBlank()) return emptyMap()
    return runCatching {
        GatherPointJson.decodeFromString<Map<String, String>>(raw)
    }.getOrDefault(emptyMap())
}
