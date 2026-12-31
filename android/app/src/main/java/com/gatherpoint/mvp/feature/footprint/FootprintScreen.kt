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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.LocalTaxi
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Subway
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.LatLngBounds
import com.amap.api.maps.model.MarkerOptions
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.database.PartyFootprintEntity
import com.gatherpoint.mvp.core.database.SquadProfileEntity
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.GeoSearchRequest
import com.gatherpoint.mvp.core.network.HardAvoidTag
import com.gatherpoint.mvp.core.network.ParticipantSource
import com.gatherpoint.mvp.core.network.ParticipantUpsertRequest
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.CityPickerSheet
import com.gatherpoint.mvp.core.ui.DangerBg
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.DeveloperServerAddressDialog
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.GpSegmentedSwitch
import com.gatherpoint.mvp.core.ui.GpSheetActionBar
import com.gatherpoint.mvp.core.ui.GpSheetHeader
import com.gatherpoint.mvp.core.ui.HeroAccent
import com.gatherpoint.mvp.core.ui.HeroActionButton
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.LocalFootprintPhotoStore
import com.gatherpoint.mvp.core.ui.MapPickerDialog
import com.gatherpoint.mvp.core.ui.MissingPhotoPlaceholder
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusDialog
import com.gatherpoint.mvp.core.ui.RadiusSheet
import com.gatherpoint.mvp.core.ui.ReceiptCard
import com.gatherpoint.mvp.core.ui.ReceiptLedgerBox
import com.gatherpoint.mvp.core.ui.ReceiptLedgerRow
import com.gatherpoint.mvp.core.ui.ReceiptStampBadge
import com.gatherpoint.mvp.core.ui.SafeBg
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.monoTabularNums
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

private val HardAvoidOptions: List<Pair<String, String>> = listOf(
    "NO_SPICY" to "不吃辣",
    "NO_SEAFOOD" to "不吃海鲜",
    "HALAL" to "清真",
    "NO_BEEF_LAMB" to "不吃牛羊",
    "VEGETARIAN" to "素食",
    "NO_ALCOHOL" to "不喝酒",
)

private val TravelModeOptions: List<Pair<String, String>> = listOf(
    "TRANSIT" to "地铁公交",
    "TAXI" to "打车",
    "DRIVING" to "自驾",
    "WALKING" to "步行",
)

private fun travelModeIcon(code: String) = when (code) {
    "TAXI" -> Icons.Outlined.LocalTaxi
    "DRIVING" -> Icons.Outlined.DirectionsCar
    "WALKING" -> Icons.Outlined.DirectionsWalk
    else -> Icons.Outlined.Subway
}

private val RatingOptions: List<Triple<String, String, WarmPillTone>> = listOf(
    Triple("RECOMMEND", "值得二刷", WarmPillTone.Safe),
    Triple("NORMAL", "中规中矩", WarmPillTone.Subtle),
    Triple("AVOID", "踩雷避坑", WarmPillTone.Danger),
)

const val VERDICT_WHITELIST = "WHITELIST"
const val VERDICT_WISHLIST = "WISHLIST"
const val VERDICT_BLACKLIST = "BLACKLIST"

data class MerchantListSummary(
    val whitelistCount: Int,
    val wishlistCount: Int,
    val blacklistCount: Int,
)

private val MerchantVerdictOptions: List<Triple<String, String, WarmPillTone>> = listOf(
    Triple(VERDICT_WISHLIST, "想去", WarmPillTone.Brand),
    Triple(VERDICT_WHITELIST, "常去", WarmPillTone.Safe),
    Triple(VERDICT_BLACKLIST, "避雷", WarmPillTone.Danger),
)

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
                .padding(horizontal = 16.dp, vertical = 4.dp),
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
private fun FootprintHistoryContent(
    footprints: List<PartyFootprintEntity>,
    preferences: List<MerchantPreferenceEntity>,
    preferenceByPoiId: Map<String, MerchantPreferenceEntity>,
    localSessionById: Map<String, LocalSessionEntity>,
    serverBaseUrl: String,
    syncingFootprintId: String?,
    merchantSummary: MerchantListSummary,
    defaultCity: String,
    isOnline: Boolean,
    viewMode: Int,
    selectedVerdictFilter: String,
    onVerdictFilterChange: (String) -> Unit,
    onViewModeChange: (Int) -> Unit,
    onOpenManualFootprint: () -> Unit,
    onOpenAddPreference: (initialVerdict: String) -> Unit,
    onInvitePlaceToParty: (MerchantPreferenceEntity) -> Unit,
    onChangePreferenceVerdict: (MerchantPreferenceEntity, String) -> Unit,
    onJumpToPartyLobby: () -> Unit,
    onEditFootprint: (PartyFootprintEntity) -> Unit,
    onOpenRecap: (PartyFootprintEntity) -> Unit,
    onSyncSharedAlbum: (PartyFootprintEntity, LocalSessionEntity) -> Unit,
    onRemovePreference: (String) -> Unit,
    onTriggerDeveloperDialog: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Offline badge when device has no internet
        if (!isOnline) {
            item(key = "offline_banner") {
                val bannerShape = RoundedCornerShape(RadiusControl)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(bannerShape)
                        .background(BgSubtle)
                        .border(1.dp, BorderHairline, bannerShape)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "当前离线 · 展示已保存的聚会与足迹",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        // Minimal 3-number summary strip
        item(key = "summary_strip") {
            PorcelainCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SummaryStatCell(
                        number = "${footprints.size}",
                        unit = "局",
                        label = "累计聚会",
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(GatherPointThemeTokens.extendedColors.dividerSubtle),
                    )
                    SummaryStatCell(
                        number = "${merchantSummary.wishlistCount + merchantSummary.whitelistCount}",
                        unit = "店",
                        label = "想去 / 常去",
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(GatherPointThemeTokens.extendedColors.dividerSubtle),
                    )
                    SummaryStatCell(
                        number = "${merchantSummary.blacklistCount}",
                        unit = "店",
                        label = "避雷",
                    )
                }
            }
        }

        if (footprints.isNotEmpty()) {
            item(key = "city_badge_strip") {
                CityBadgeStrip(footprints = footprints)
            }
        }

        // Single clean quick action row (no duplicate add buttons below)
        item(key = "quick_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HeroActionButton(
                    text = "记一笔足迹",
                    leadingIcon = Icons.Outlined.Add,
                    onClick = onOpenManualFootprint,
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = "添加门店",
                    leadingIcon = Icons.Outlined.BookmarkAdd,
                    onClick = { onOpenAddPreference(selectedVerdictFilter) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Only show archive card when user has saved stores (avoids cold-start stacked empty boxes)
        if (preferences.isNotEmpty()) {
            item(key = "merchant_archive_card") {
                MerchantListArchiveCard(
                    preferences = preferences,
                    summary = merchantSummary,
                    selectedVerdict = selectedVerdictFilter,
                    onSelectVerdict = onVerdictFilterChange,
                    onInvitePlaceToParty = onInvitePlaceToParty,
                    onChangeVerdict = onChangePreferenceVerdict,
                    onRemove = onRemovePreference,
                )
            }
        }

        // Show 聚会手账 / 点亮地图 toggle only when footprints exist (or map is active)
        if (footprints.isNotEmpty() || viewMode == 1) {
            item(key = "view_mode_toggle") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ModeChip(
                        text = "聚会手账",
                        icon = Icons.Outlined.Book,
                        selected = viewMode == 0,
                        onClick = { onViewModeChange(0) },
                        modifier = Modifier.weight(1f),
                    )
                    ModeChip(
                        text = "点亮地图",
                        icon = Icons.Outlined.Map,
                        selected = viewMode == 1,
                        onClick = { onViewModeChange(1) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (viewMode == 1) {
            item(key = "footprint_map") {
                FootprintMapCard(
                    footprints = footprints,
                    defaultCity = defaultCity,
                    preferenceByPoiId = preferenceByPoiId,
                )
            }
        }

        if (viewMode == 0) {
            if (footprints.isEmpty()) {
                item(key = "cold_start_empty") {
                    PorcelainCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MissingPhotoPlaceholder(
                                icon = Icons.Outlined.LocationOn,
                                size = 48.dp,
                                iconSize = 22.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "暂无聚会手账",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "聚会完成后会自动归档到这里",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        SecondaryActionButton(
                            text = "去发起聚会",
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
                    val linkedSession = footprint.sessionId?.let { localSessionById[it] }
                    FootprintJournalCard(
                        footprint = footprint,
                        preference = preferenceByPoiId[footprint.diningPoiId],
                        serverBaseUrl = serverBaseUrl,
                        canSyncSharedAlbum = linkedSession != null,
                        isSyncingSharedAlbum = syncingFootprintId == footprint.footprintId,
                        onEdit = { onEditFootprint(footprint) },
                        onOpenRecap = { onOpenRecap(footprint) },
                        onSyncSharedAlbum = {
                            if (linkedSession != null) {
                                onSyncSharedAlbum(footprint, linkedSession)
                            }
                        },
                    )
                }
            }
        }

        item(key = "hidden_version_footer") {
            HiddenVersionFooter(onTriggerDeveloperDialog = onTriggerDeveloperDialog)
        }
    }
}

@Composable
private fun HiddenVersionFooter(
    onTriggerDeveloperDialog: () -> Unit,
) {
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "聚点 · v1.0",
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted,
            modifier = Modifier
                .clip(RoundedCornerShape(RadiusControl))
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                ) {
                    val now = System.currentTimeMillis()
                    if (now - lastTapMs > 2000L) {
                        tapCount = 1
                    } else {
                        tapCount += 1
                    }
                    lastTapMs = now
                    if (tapCount >= 5) {
                        tapCount = 0
                        onTriggerDeveloperDialog()
                    }
                }
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun SummaryStatCell(
    number: String,
    unit: String,
    label: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(min = 76.dp, max = 112.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.titleMedium.monoTabularNums(),
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                modifier = Modifier.padding(bottom = 1.dp),
            )
        }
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
    val shape = RoundedCornerShape(RadiusControl)
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 46.dp)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick),
        color = if (selected) BgSubtle else BgSurface,
        shape = shape,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) InkPrimary else BorderHairline,
        ),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) InkPrimary else TextSecondary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) InkPrimary else TextSecondary,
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
    serverBaseUrl: String,
    canSyncSharedAlbum: Boolean,
    isSyncingSharedAlbum: Boolean,
    onEdit: () -> Unit,
    onOpenRecap: () -> Unit,
    onSyncSharedAlbum: () -> Unit,
) {
    val context = LocalContext.current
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
        NativeHelpers.formatIsoTimeShort(footprint.visitedAt).takeIf { it.isNotBlank() && it != "--" }.orEmpty()
    }
    val locationText = remember(footprint.city, footprint.hubName) {
        listOf(footprint.city, footprint.hubName)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
    }
    val peopleCount = if (attended.isNotEmpty()) attended.size else participants.size
    val peopleCountText = if (peopleCount > 0) "$peopleCount 人" else ""
    val actualCostText = footprint.actualCostPerPerson?.takeIf { it >= 0.0 }?.let { "¥${it.roundToInt()}" }.orEmpty()
    val budgetCostText = footprint.budgetPerPerson?.takeIf { it >= 0.0 }?.let { "¥${it.roundToInt()}" }.orEmpty()
    val hasLedgerRows = timeText.isNotBlank() ||
        locationText.isNotBlank() ||
        peopleCountText.isNotBlank() ||
        actualCostText.isNotBlank() ||
        budgetCostText.isNotBlank()

    val ratingDisplay = RatingOptions.firstOrNull { it.first == footprint.ratingLevel }
    val verdictCode = preference?.verdict?.uppercase()
    val stampSpec: Pair<String, Color> = when {
        ratingDisplay?.first == "RECOMMEND" -> "值得二刷" to SafeFg
        ratingDisplay?.first == "AVOID" -> "踩雷避坑" to DangerFg
        verdictCode == VERDICT_WHITELIST -> "常去门店" to SafeFg
        verdictCode == VERDICT_BLACKLIST -> "已避雷" to DangerFg
        verdictCode == VERDICT_WISHLIST -> "想去打卡" to HeroAccent
        ratingDisplay?.first == "NORMAL" -> "中规中矩" to TextSecondary
        else -> "已成行" to InkPrimary
    }
    val hasSecondaryVerdictPill = ratingDisplay != null &&
        verdictCode in setOf(VERDICT_WISHLIST, VERDICT_WHITELIST, VERDICT_BLACKLIST)
    val allPhotosSynced = photoUris.isNotEmpty() && photoUris.all { isSharedCloudPhotoUri(it) }
    val photoShape = RoundedCornerShape(RadiusControl)
    val stubBtnShape = RoundedCornerShape(RadiusControl)

    ReceiptCard(
        showTopTeeth = true,
        showBottomTeeth = true,
        tearLabel = "聚会备忘",
        contentPadding = PaddingValues(14.dp),
        stubContent = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (canSyncSharedAlbum && photoUris.isNotEmpty()) {
                    Surface(
                        shape = stubBtnShape,
                        color = if (allPhotosSynced) SafeBg else BgSurface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (allPhotosSynced) SafeFg.copy(alpha = 0.4f) else BorderHairline,
                        ),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clip(stubBtnShape)
                            .clickable(
                                enabled = !isSyncingSharedAlbum,
                                role = Role.Button,
                                onClick = {
                                    if (allPhotosSynced) {
                                        Toast.makeText(
                                            context,
                                            "合照已同步，同伴打开聚会链接即可查看",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        onSyncSharedAlbum()
                                    }
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (isSyncingSharedAlbum) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 1.8.dp,
                                    color = BrandPrimary,
                                )
                                Text(
                                    text = "同步中…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            } else {
                                Icon(
                                    imageVector = if (allPhotosSynced) Icons.Outlined.CloudDone else Icons.Outlined.CloudUpload,
                                    contentDescription = null,
                                    tint = if (allPhotosSynced) SafeFg else TextPrimary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (allPhotosSynced) "已同步云相册" else "同步共享相册",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (allPhotosSynced) SafeFg else TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
                Surface(
                    shape = stubBtnShape,
                    color = BgSurface,
                    border = BorderStroke(1.dp, BorderHairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(stubBtnShape)
                        .clickable(role = Role.Button, onClick = onOpenRecap),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = HeroAccent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "AI 复盘文案",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onEdit),
        ) {
            // Header: Title + plan summary + rubber stamp + edit button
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
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = planSummaryText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = HeroAccent,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ReceiptStampBadge(
                        text = stampSpec.first,
                        tint = stampSpec.second,
                        rotationDegrees = -6f,
                    )
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "编辑手账",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Receipt ledger box (时间、地点、同行人数、实际花费)
            if (hasLedgerRows) {
                Spacer(modifier = Modifier.height(10.dp))
                ReceiptLedgerBox {
                    if (timeText.isNotBlank()) {
                        ReceiptLedgerRow(
                            label = "时间",
                            value = timeText,
                            isMonoValue = true,
                        )
                    }
                    if (locationText.isNotBlank()) {
                        ReceiptLedgerRow(
                            label = "地点",
                            value = locationText,
                            isMonoValue = false,
                        )
                    }
                    if (peopleCountText.isNotBlank()) {
                        ReceiptLedgerRow(
                            label = "同行人数",
                            value = peopleCountText,
                            isMonoValue = false,
                        )
                    }
                    if (actualCostText.isNotBlank()) {
                        ReceiptLedgerRow(
                            label = "实际花费/人",
                            value = actualCostText,
                            isMonoValue = true,
                            showTopDivider = budgetCostText.isNotBlank() || timeText.isNotBlank() || locationText.isNotBlank() || peopleCountText.isNotBlank(),
                        )
                    } else if (budgetCostText.isNotBlank()) {
                        ReceiptLedgerRow(
                            label = "预算人均",
                            value = budgetCostText,
                            isMonoValue = true,
                            showTopDivider = timeText.isNotBlank() || locationText.isNotBlank() || peopleCountText.isNotBlank(),
                        )
                    }
                }
            }

            if (participants.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "同行：${participants.joinToString("、")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Local sandbox photo strip (crisp 4.dp bordered tiles)
            if (photoUris.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    photoUris.forEach { rawUri ->
                        val resolvedPhoto = remember(rawUri, serverBaseUrl) {
                            resolveFootprintPhotoUrl(rawUri, serverBaseUrl)
                        }
                        val coilModel: Any = remember(resolvedPhoto) {
                            if (resolvedPhoto.startsWith("http://", true) || resolvedPhoto.startsWith("https://", true)) {
                                resolvedPhoto
                            } else {
                                Uri.parse(resolvedPhoto)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(photoShape)
                                .background(BgSubtle)
                                .border(1.dp, BorderHairline, photoShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            SubcomposeAsyncImage(
                                model = coilModel,
                                contentDescription = "本机聚会合照",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                error = {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(BgSubtle),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Image,
                                            contentDescription = "合照暂不可读",
                                            tint = TextMuted,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }

            if (hasSecondaryVerdictPill) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    when (verdictCode) {
                        VERDICT_WISHLIST -> WarmPill(
                            text = "想去",
                            tone = WarmPillTone.Brand,
                            leadingIcon = Icons.Outlined.Bookmark,
                        )
                        VERDICT_WHITELIST -> WarmPill(
                            text = "常去",
                            tone = WarmPillTone.Safe,
                            leadingIcon = Icons.Outlined.ThumbUp,
                        )
                        VERDICT_BLACKLIST -> WarmPill(
                            text = "避雷",
                            tone = WarmPillTone.Danger,
                            leadingIcon = Icons.Outlined.Block,
                        )
                    }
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
}

@Composable
private fun FootprintMapCard(
    footprints: List<PartyFootprintEntity>,
    defaultCity: String,
    preferenceByPoiId: Map<String, MerchantPreferenceEntity>,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember { MapView(context) }

    val validFootprints = remember(footprints) {
        footprints.filter { it.diningGcj02Lat != 0.0 && it.diningGcj02Lng != 0.0 }
    }
    val emptyCenter = remember(defaultCity) {
        LocationHelper.cityCenterGcj02(defaultCity)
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
                LegendDot(color = Color(0xFFD97706), label = "常去 / 足迹")
                LegendDot(color = Color(0xFF6B6560), label = "避雷")
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        val mapShape = RoundedCornerShape(RadiusControl)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .clip(mapShape)
                .background(BgSubtle)
                .border(1.dp, BorderHairline, mapShape),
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
                        aMap.moveCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(emptyCenter.first, emptyCenter.second),
                                11.5f,
                            ),
                        )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MerchantListArchiveCard(
    preferences: List<MerchantPreferenceEntity>,
    summary: MerchantListSummary,
    selectedVerdict: String,
    onSelectVerdict: (String) -> Unit,
    onInvitePlaceToParty: (MerchantPreferenceEntity) -> Unit,
    onChangeVerdict: (MerchantPreferenceEntity, String) -> Unit,
    onRemove: (String) -> Unit,
) {
    val filtered = remember(preferences, selectedVerdict) {
        preferences.filter { it.verdict.equals(selectedVerdict, ignoreCase = true) }
    }

    PorcelainCard {
        Text(
            text = "我的门店清单",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val filters = listOf(
                Triple(VERDICT_WISHLIST, "想去 ${summary.wishlistCount}", Triple(BrandTint, BrandPrimary, BrandPrimary)),
                Triple(VERDICT_WHITELIST, "常去 ${summary.whitelistCount}", Triple(SafeBg, SafeFg, SafeFg)),
                Triple(VERDICT_BLACKLIST, "避雷 ${summary.blacklistCount}", Triple(DangerBg, DangerFg, DangerFg)),
            )
            filters.forEach { (code, label, colors) ->
                val selected = selectedVerdict.equals(code, ignoreCase = true)
                GpChoiceChip(
                    text = label,
                    selected = selected,
                    onClick = { onSelectVerdict(code) },
                    selectedContainerColor = colors.first,
                    selectedBorderColor = colors.second,
                    selectedContentColor = colors.third,
                    minHeight = 38.dp,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            val emptyHint = when (selectedVerdict.uppercase()) {
                VERDICT_WISHLIST -> "暂无想去门店"
                VERDICT_WHITELIST -> "暂无常去门店"
                else -> "暂无避雷门店"
            }
            Text(
                text = emptyHint,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            filtered.forEachIndexed { idx, pref ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = GatherPointThemeTokens.extendedColors.dividerSubtle,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pref.poiName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            pref.note?.takeIf { it.isNotBlank() }?.let { note ->
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(
                            onClick = { onRemove(pref.poiId) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "移除门店",
                                tint = TextMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        val hasCoords = pref.gcj02Lat != null &&
                            pref.gcj02Lng != null &&
                            pref.gcj02Lat.isFinite() &&
                            pref.gcj02Lng.isFinite() &&
                            (pref.gcj02Lat != 0.0 || pref.gcj02Lng != 0.0)
                        val actionShape = RoundedCornerShape(RadiusControl)
                        if (!pref.verdict.equals(VERDICT_BLACKLIST, ignoreCase = true) && hasCoords) {
                            val navContext = LocalContext.current
                            Surface(
                                shape = actionShape,
                                color = BgSurface,
                                border = BorderStroke(1.dp, BorderHairline),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .clip(actionShape)
                                    .clickable(role = Role.Button) {
                                        NativeHelpers.openAmapNavigation(
                                            context = navContext,
                                            navUri = null,
                                            name = pref.poiName,
                                            lat = pref.gcj02Lat,
                                            lng = pref.gcj02Lng,
                                        )
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Navigation,
                                        contentDescription = null,
                                        tint = TextPrimary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "导航",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                        if (!pref.verdict.equals(VERDICT_BLACKLIST, ignoreCase = true)) {
                            Surface(
                                shape = actionShape,
                                color = BrandTint,
                                border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.35f)),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .clip(actionShape)
                                    .clickable(role = Role.Button) { onInvitePlaceToParty(pref) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Groups,
                                        contentDescription = null,
                                        tint = BrandPrimary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "约人去这",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = BrandPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                        MerchantVerdictOptions
                            .filterNot { it.first.equals(pref.verdict, ignoreCase = true) }
                            .forEach { (targetCode, _, _) ->
                                val shortLabel = when (targetCode) {
                                    VERDICT_WISHLIST -> "转想去"
                                    VERDICT_WHITELIST -> "转常去"
                                    else -> "转避雷"
                                }
                                Surface(
                                    shape = actionShape,
                                    color = BgSurface,
                                    border = BorderStroke(1.dp, BorderHairline),
                                    shadowElevation = 0.dp,
                                    tonalElevation = 0.dp,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 36.dp)
                                        .clip(actionShape)
                                        .clickable(role = Role.Button) {
                                            onChangeVerdict(pref, targetCode)
                                        },
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = shortLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TextSecondary,
                                        )
                                    }
                                }
                            }
                    }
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EditFootprintSheet(
    footprint: PartyFootprintEntity,
    existingPreference: MerchantPreferenceEntity?,
    serverBaseUrl: String,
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
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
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
                text = "合照（默认仅存本机，可手动同步至本局共享相册）",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
            val editPhotoShape = RoundedCornerShape(RadiusControl)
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
                        .clip(editPhotoShape)
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    color = BrandTint,
                    shape = editPhotoShape,
                    border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.35f)),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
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
                    val resolvedEditPhoto = remember(rawUri, serverBaseUrl) {
                        resolveFootprintPhotoUrl(rawUri, serverBaseUrl)
                    }
                    val editModel: Any = remember(resolvedEditPhoto) {
                        if (resolvedEditPhoto.startsWith("http://", true) || resolvedEditPhoto.startsWith("https://", true)) {
                            resolvedEditPhoto
                        } else {
                            Uri.parse(resolvedEditPhoto)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(editPhotoShape)
                            .background(BgSubtle)
                            .border(1.dp, BorderHairline, editPhotoShape),
                    ) {
                        AsyncImage(
                            model = editModel,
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
                                    imageVector = Icons.Outlined.Close,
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
                            shape = RoundedCornerShape(RadiusControl),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SafeBg,
                                selectedLabelColor = SafeFg,
                                containerColor = BgSurface,
                                labelColor = TextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = checked,
                                borderColor = BorderHairline,
                                selectedBorderColor = SafeFg,
                                borderWidth = 1.dp,
                                selectedBorderWidth = 1.2.dp,
                            ),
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
                    shape = RoundedCornerShape(RadiusControl),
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
                shape = RoundedCornerShape(RadiusControl),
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
                        shape = RoundedCornerShape(RadiusControl),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = selectedBg,
                            selectedLabelColor = selectedFg,
                            containerColor = BgSurface,
                            labelColor = TextSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = BorderHairline,
                            selectedBorderColor = selectedFg,
                            borderWidth = 1.dp,
                            selectedBorderWidth = 1.2.dp,
                        ),
                    )
                }
            }

            // Local Wishlist / Red / Black list toggle
            if (footprint.diningPoiId.isNotBlank()) {
                Text(
                    text = "门店清单标记（${footprint.diningPoiName}）",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = selectedVerdict == VERDICT_WISHLIST,
                        onClick = {
                            selectedVerdict = if (selectedVerdict == VERDICT_WISHLIST) null else VERDICT_WISHLIST
                        },
                        label = { Text("想去", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(Icons.Outlined.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        shape = RoundedCornerShape(RadiusControl),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BrandTint,
                            selectedLabelColor = BrandPrimary,
                            selectedLeadingIconColor = BrandPrimary,
                            containerColor = BgSurface,
                            labelColor = TextSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selectedVerdict == VERDICT_WISHLIST,
                            borderColor = BorderHairline,
                            selectedBorderColor = BrandPrimary,
                            borderWidth = 1.dp,
                            selectedBorderWidth = 1.2.dp,
                        ),
                    )
                    FilterChip(
                        selected = selectedVerdict == VERDICT_WHITELIST,
                        onClick = {
                            selectedVerdict = if (selectedVerdict == VERDICT_WHITELIST) null else VERDICT_WHITELIST
                        },
                        label = { Text("常去", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(Icons.Outlined.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        shape = RoundedCornerShape(RadiusControl),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SafeBg,
                            selectedLabelColor = SafeFg,
                            selectedLeadingIconColor = SafeFg,
                            containerColor = BgSurface,
                            labelColor = TextSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selectedVerdict == VERDICT_WHITELIST,
                            borderColor = BorderHairline,
                            selectedBorderColor = SafeFg,
                            borderWidth = 1.dp,
                            selectedBorderWidth = 1.2.dp,
                        ),
                    )
                    FilterChip(
                        selected = selectedVerdict == VERDICT_BLACKLIST,
                        onClick = {
                            selectedVerdict = if (selectedVerdict == VERDICT_BLACKLIST) null else VERDICT_BLACKLIST
                        },
                        label = { Text("避雷", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(Icons.Outlined.ThumbDown, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        shape = RoundedCornerShape(RadiusControl),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DangerBg,
                            selectedLabelColor = DangerFg,
                            selectedLeadingIconColor = DangerFg,
                            containerColor = BgSurface,
                            labelColor = TextSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selectedVerdict == VERDICT_BLACKLIST,
                            borderColor = BorderHairline,
                            selectedBorderColor = DangerFg,
                            borderWidth = 1.dp,
                            selectedBorderWidth = 1.2.dp,
                        ),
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
                shape = RoundedCornerShape(RadiusControl),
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ManualFootprintSheet(
    container: AppContainer,
    defaultCity: String,
    onDismiss: () -> Unit,
    onSave: (entity: PartyFootprintEntity, optionalVerdict: String?) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember { mutableStateOf("") }
    var city by remember(defaultCity) { mutableStateOf(defaultCity) }
    var venuePoiId by remember { mutableStateOf<String?>(null) }
    var venueName by remember { mutableStateOf("") }
    var hubName by remember { mutableStateOf<String?>(null) }
    var venueLat by remember { mutableStateOf<Double?>(null) }
    var venueLng by remember { mutableStateOf<Double?>(null) }
    var actualCostText by remember { mutableStateOf("") }
    var selectedRating by remember { mutableStateOf<String?>("RECOMMEND") }
    var selectedVerdict by remember { mutableStateOf<String?>(null) }
    var attendees by remember { mutableStateOf<List<String>>(emptyList()) }
    var newAttendeeName by remember { mutableStateOf("") }
    var photoUris by remember { mutableStateOf<List<String>>(emptyList()) }
    var noteText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showVenueSearchDialog by remember { mutableStateOf(false) }
    var showMapPickerDialog by remember { mutableStateOf(false) }
    var showCityPicker by remember { mutableStateOf(false) }

    val normalizedCity = LocationHelper.ensureCitySuffix(city.trim().ifBlank { defaultCity.trim().ifBlank { "杭州市" } })
    val hasValidCoords = isValidCoordinatePair(venueLat, venueLng) && venueName.isNotBlank()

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
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "记一笔聚会足迹",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    errorText = null
                },
                label = { Text("聚会名称") },
                placeholder = { Text("如：周五火锅局") },
                singleLine = true,
                shape = RoundedCornerShape(RadiusControl),
                colors = warmFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            GpInputField(
                value = normalizedCity,
                onValueChange = {},
                label = "所在城市",
                readOnly = true,
                showClearButton = false,
                leadingIcon = Icons.Outlined.LocationOn,
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = TextMuted,
                    )
                },
                onClick = { showCityPicker = true },
            )

            Surface(
                shape = RoundedCornerShape(RadiusControl),
                color = if (hasValidCoords) SafeBg else BgSubtle,
                border = BorderStroke(1.dp, if (hasValidCoords) SafeFg.copy(alpha = 0.35f) else BorderHairline),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (hasValidCoords) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = venueName,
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
                                leadingIcon = Icons.Outlined.CheckCircle,
                            )
                        }
                        Text(
                            text = listOfNotNull(
                                hubName?.takeIf { it.isNotBlank() && it != venueName },
                                String.format(Locale.US, "%.4f, %.4f", venueLat, venueLng),
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall.tabularNums(),
                            color = SafeFg,
                        )
                    } else {
                        Text(
                            text = "尚未确认真实门店",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "通过下方搜店或地图选点拿到真实坐标，保存后即可点亮地图",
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
                    text = "搜索门店",
                    onClick = { showVenueSearchDialog = true },
                    leadingIcon = Icons.Outlined.Search,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
                )
                SecondaryActionButton(
                    text = "地图选点",
                    onClick = { showMapPickerDialog = true },
                    leadingIcon = Icons.Outlined.MyLocation,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
                )
            }

            OutlinedTextField(
                value = actualCostText,
                onValueChange = { input -> actualCostText = input.filter { it.isDigit() || it == '.' } },
                label = { Text("实付人均（元，选填）") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(RadiusControl),
                colors = warmFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "评价",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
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
                        onClick = { selectedRating = if (isSelected) null else code },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        shape = RoundedCornerShape(RadiusControl),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = selectedBg,
                            selectedLabelColor = selectedFg,
                            containerColor = BgSurface,
                            labelColor = TextSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = BorderHairline,
                            selectedBorderColor = selectedFg,
                            borderWidth = 1.dp,
                            selectedBorderWidth = 1.2.dp,
                        ),
                    )
                }
            }

            Text(
                text = "同步到我的门店清单（选填）",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MerchantVerdictOptions.forEach { (code, label, tone) ->
                    val isSelected = selectedVerdict == code
                    val (selectedBg, selectedFg) = when (tone) {
                        WarmPillTone.Safe -> SafeBg to SafeFg
                        WarmPillTone.Danger -> DangerBg to DangerFg
                        else -> BrandTint to BrandPrimary
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedVerdict = if (isSelected) null else code },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        shape = RoundedCornerShape(RadiusControl),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = selectedBg,
                            selectedLabelColor = selectedFg,
                            containerColor = BgSurface,
                            labelColor = TextSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = BorderHairline,
                            selectedBorderColor = selectedFg,
                            borderWidth = 1.dp,
                            selectedBorderWidth = 1.2.dp,
                        ),
                    )
                }
            }

            Text(
                text = "同行成员（选填）",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
            if (attendees.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    attendees.forEach { name ->
                        FilterChip(
                            selected = true,
                            onClick = { attendees = attendees - name },
                            label = { Text("$name ×", style = MaterialTheme.typography.labelMedium) },
                            shape = RoundedCornerShape(RadiusControl),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SafeBg,
                                selectedLabelColor = SafeFg,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = true,
                                borderColor = BorderHairline,
                                selectedBorderColor = SafeFg,
                                borderWidth = 1.dp,
                                selectedBorderWidth = 1.2.dp,
                            ),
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
                    placeholder = { Text("输入同行朋友昵称") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusControl),
                    colors = warmFieldColors(),
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = "添加",
                    onClick = {
                        val clean = newAttendeeName.trim()
                        if (clean.isNotEmpty()) {
                            attendees = (attendees + clean).distinct()
                            newAttendeeName = ""
                        }
                    },
                )
            }

            Text(
                text = "合照（仅存本机，不会上传）",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
            val manualPhotoShape = RoundedCornerShape(RadiusControl)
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
                        .clip(manualPhotoShape)
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    color = BrandTint,
                    shape = manualPhotoShape,
                    border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.35f)),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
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
                            .clip(manualPhotoShape)
                            .background(BgSubtle)
                            .border(1.dp, BorderHairline, manualPhotoShape),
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
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "移除照片",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("一句话备注（推荐菜、座位体验或避坑点）") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(RadiusControl),
                colors = warmFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            errorText?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = DangerFg,
                )
            }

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
                    text = "保存足迹",
                    onClick = {
                        val validationErr = validateManualFootprintDraft(
                            title = title,
                            venueName = venueName,
                            lat = venueLat,
                            lng = venueLng,
                        )
                        if (validationErr != null) {
                            errorText = validationErr
                            return@PrimaryActionButton
                        }
                        val nowIso = OffsetDateTime.now().toString()
                        val entity = buildManualFootprintEntity(
                            title = title,
                            city = normalizedCity,
                            venuePoiId = venuePoiId,
                            venueName = venueName,
                            hubName = hubName,
                            lat = requireNotNull(venueLat),
                            lng = requireNotNull(venueLng),
                            visitedAtIso = nowIso,
                            participants = attendees,
                            actualCostPerPerson = actualCostText.toDoubleOrNull(),
                            photoUris = photoUris,
                            ratingLevel = selectedRating,
                            summaryNote = noteText,
                            nowIso = nowIso,
                        )
                        onSave(entity, selectedVerdict)
                    },
                    modifier = Modifier.weight(1.4f),
                )
            }
        }
    }

    if (showVenueSearchDialog) {
        PlaceSearchDialog(
            container = container,
            city = normalizedCity,
            dialogTitle = "搜索门店（$normalizedCity）",
            initialKeyword = venueName,
            onDismiss = { showVenueSearchDialog = false },
            onSelect = { cand ->
                venuePoiId = cand.poiId
                venueName = cand.name
                hubName = cand.district.ifBlank { cand.name }
                venueLat = cand.gcj02Lat
                venueLng = cand.gcj02Lng
                errorText = null
                showVenueSearchDialog = false
            },
        )
    }

    if (showCityPicker) {
        CityPickerSheet(
            currentCity = normalizedCity,
            onSelectCity = { picked ->
                city = LocationHelper.ensureCitySuffix(picked)
                errorText = null
                showCityPicker = false
            },
            onDismiss = { showCityPicker = false },
            title = "选择城市",
        )
    }

    if (showMapPickerDialog) {
        MapPickerDialog(
            city = normalizedCity,
            initialLat = venueLat,
            initialLng = venueLng,
            title = "地图选点（$normalizedCity）",
            onDismiss = { showMapPickerDialog = false },
            onConfirm = { cand ->
                venuePoiId = cand.poiId
                venueName = cand.name
                hubName = cand.district.ifBlank { cand.name }
                venueLat = cand.gcj02Lat
                venueLng = cand.gcj02Lng
                errorText = null
                showMapPickerDialog = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddMerchantPreferenceSheet(
    container: AppContainer,
    defaultCity: String,
    initialVerdict: String,
    onDismiss: () -> Unit,
    onSave: (MerchantPreferenceEntity) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var city by remember(defaultCity) { mutableStateOf(LocationHelper.ensureCitySuffix(defaultCity)) }
    var keyword by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<GeoCandidate>>(emptyList()) }
    var selectedCandidate by remember { mutableStateOf<GeoCandidate?>(null) }
    var selectedVerdict by remember(initialVerdict) {
        mutableStateOf(
            when (initialVerdict.uppercase()) {
                VERDICT_WHITELIST -> VERDICT_WHITELIST
                VERDICT_BLACKLIST -> VERDICT_BLACKLIST
                else -> VERDICT_WISHLIST
            },
        )
    }
    var noteText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showCityPicker by remember { mutableStateOf(false) }

    val normalizedCity = LocationHelper.ensureCitySuffix(city.trim().ifBlank { defaultCity.trim().ifBlank { "杭州市" } })

    fun runSearch() {
        val kw = keyword.trim()
        if (kw.isBlank()) {
            errorText = "请先输入门店关键词"
            return
        }
        scope.launch {
            isSearching = true
            errorText = null
            selectedCandidate = null
            runCatching {
                val deviceId = container.getOrEnsureDeviceId()
                container.api.searchGeoLandmarks(
                    request = GeoSearchRequest(city = normalizedCity, keyword = kw),
                    deviceId = deviceId,
                )
            }.onSuccess { resp ->
                searchResults = resp.candidates
                if (resp.candidates.isEmpty()) {
                    errorText = "未找到匹配门店，换个关键词试试"
                }
            }.onFailure {
                errorText = "门店搜索暂不可用，请稍后重试"
            }
            isSearching = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgSurface,
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
        dragHandle = null,
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            GpSheetHeader(
                title = "添加门店",
                subtitle = "标记为想去、常去或避雷",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GpInputField(
                    value = normalizedCity,
                    onValueChange = {},
                    label = "所在城市",
                    readOnly = true,
                    showClearButton = false,
                    leadingIcon = Icons.Outlined.LocationOn,
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = TextMuted,
                        )
                    },
                    onClick = { showCityPicker = true },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    GpInputField(
                        value = keyword,
                        onValueChange = {
                            keyword = it
                            errorText = null
                        },
                        label = "搜索门店",
                        placeholder = "输入店名或商圈关键词",
                        leadingIcon = Icons.Outlined.Search,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryActionButton(
                        text = if (isSearching) "搜索中" else "搜索",
                        enabled = !isSearching,
                        onClick = ::runSearch,
                    )
                }

                if (isSearching) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = BrandPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                if (searchResults.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        searchResults.take(8).forEach { cand ->
                            val isPicked = selectedCandidate == cand
                            val resultShape = RoundedCornerShape(RadiusControl)
                            Surface(
                                shape = resultShape,
                                color = if (isPicked) SafeBg else BgSubtle,
                                border = BorderStroke(1.dp, if (isPicked) SafeFg else BorderHairline),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(resultShape)
                                    .clickable {
                                        selectedCandidate = cand
                                        errorText = null
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cand.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = listOf(cand.district, cand.address)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (isPicked) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = "已选中",
                                            tint = SafeFg,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                selectedCandidate?.let { picked ->
                    WarmPill(
                        text = "已选：${picked.name}",
                        tone = WarmPillTone.Safe,
                        leadingIcon = Icons.Outlined.CheckCircle,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "标记类型",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MerchantVerdictOptions.forEach { (code, label, tone) ->
                            val isSelected = selectedVerdict == code
                            val (selectedBg, selectedFg) = when (tone) {
                                WarmPillTone.Safe -> SafeBg to SafeFg
                                WarmPillTone.Danger -> DangerBg to DangerFg
                                else -> BrandTint to BrandPrimary
                            }
                            GpChoiceChip(
                                text = label,
                                selected = isSelected,
                                onClick = { selectedVerdict = code },
                                selectedContainerColor = selectedBg,
                                selectedBorderColor = selectedFg,
                                selectedContentColor = selectedFg,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                GpInputField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = "一句话备注（选填）",
                    placeholder = "推荐菜、环境或避坑点",
                    singleLine = true,
                )
            }

            GpSheetActionBar(
                primaryText = "保存",
                onPrimaryClick = {
                    val picked = selectedCandidate
                    if (picked == null || !isValidCoordinatePair(picked.gcj02Lat, picked.gcj02Lng)) {
                        errorText = "请先搜索并选中一家真实门店"
                        return@GpSheetActionBar
                    }
                    val poiId = picked.poiId?.trim()?.takeIf { it.isNotEmpty() }
                        ?: "manual_poi_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    onSave(
                        MerchantPreferenceEntity(
                            poiId = poiId,
                            poiName = picked.name.trim(),
                            categoryGroup = "DINING",
                            verdict = selectedVerdict,
                            note = noteText.trim().takeIf { it.isNotEmpty() },
                            updatedAt = OffsetDateTime.now().toString(),
                        ),
                    )
                },
                secondaryText = "取消",
                onSecondaryClick = onDismiss,
                topContent = errorText?.let { err ->
                    {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerFg,
                        )
                    }
                },
            )
        }
    }

    if (showCityPicker) {
        CityPickerSheet(
            currentCity = normalizedCity,
            onSelectCity = { picked ->
                city = LocationHelper.ensureCitySuffix(picked)
                selectedCandidate = null
                searchResults = emptyList()
                errorText = null
                showCityPicker = false
            },
            onDismiss = { showCityPicker = false },
            title = "选择城市",
        )
    }
}

@Composable
private fun PlaceSearchDialog(
    container: AppContainer,
    city: String,
    dialogTitle: String,
    initialKeyword: String,
    onDismiss: () -> Unit,
    onSelect: (GeoCandidate) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var keyword by remember { mutableStateOf(initialKeyword) }
    var results by remember { mutableStateOf<List<GeoCandidate>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun runSearch() {
        val kw = keyword.trim()
        if (kw.isBlank()) {
            errorMsg = "请先输入关键词"
            return
        }
        scope.launch {
            isSearching = true
            errorMsg = null
            runCatching {
                val deviceId = container.getOrEnsureDeviceId()
                container.api.searchGeoLandmarks(
                    request = GeoSearchRequest(city = city, keyword = kw),
                    deviceId = deviceId,
                )
            }.onSuccess { resp ->
                results = resp.candidates
                if (results.isEmpty()) errorMsg = "没找到匹配门店，换个关键词试试"
            }.onFailure {
                errorMsg = "地点搜索暂不可用，请稍后重试"
            }
            isSearching = false
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(RadiusDialog),
            color = BgSurface,
            border = BorderStroke(1.dp, BorderHairline),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(dialogTitle, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GpInputField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        placeholder = "输入店名、商圈或地标",
                        leadingIcon = Icons.Outlined.Search,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryActionButton(
                        text = if (isSearching) "搜索中" else "搜索",
                        enabled = !isSearching,
                        onClick = ::runSearch,
                    )
                }

                if (isSearching) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = BrandPrimary, modifier = Modifier.size(24.dp))
                    }
                }

                errorMsg?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = DangerFg)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val dialogResultShape = RoundedCornerShape(RadiusControl)
                    results.forEach { cand ->
                        Surface(
                            shape = dialogResultShape,
                            color = BgSubtle,
                            border = BorderStroke(1.dp, BorderHairline),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(dialogResultShape)
                                .clickable { onSelect(cand) },
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(
                                    text = cand.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = listOf(cand.district, cand.address)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text("关闭", color = TextSecondary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SquadEditorSheet(
    container: AppContainer,
    defaultCity: String,
    initialSquad: SquadProfileEntity?,
    onDismiss: () -> Unit,
    onSave: (String, List<SquadMemberProfile>) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var squadName by remember(initialSquad) { mutableStateOf(initialSquad?.squadName.orEmpty()) }
    var members by remember(initialSquad) {
        mutableStateOf(
            initialSquad?.let { decodeSquadMembers(it.membersJson) } ?: emptyList(),
        )
    }
    var editorCity by remember(initialSquad, defaultCity) {
        mutableStateOf(
            LocationHelper.ensureCitySuffix(
                resolveSquadSessionCity(
                    members = initialSquad?.let { decodeSquadMembers(it.membersJson) } ?: emptyList(),
                    fallbackCity = defaultCity,
                ),
            ),
        )
    }
    var editingMemberIndex by remember(initialSquad) { mutableStateOf<Int?>(null) }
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
    var showCityPicker by remember { mutableStateOf(false) }

    val normalizedEditorCity = LocationHelper.ensureCitySuffix(
        editorCity.trim().ifBlank { defaultCity.trim().ifBlank { "杭州市" } },
    )
    val draftHasValidCoords = isValidCoordinatePair(draftOriginLat, draftOriginLng) &&
        draftOriginName.isNotBlank()

    fun clearMemberDraft() {
        editingMemberIndex = null
        draftNickname = ""
        draftOriginName = ""
        draftOriginLat = null
        draftOriginLng = null
        draftOriginCity = null
        draftTravelMode = "TRANSIT"
        draftBudget = "120"
        draftAvoids = emptySet()
        errorText = null
    }

    fun startEditMember(index: Int, member: SquadMemberProfile) {
        editingMemberIndex = index
        draftNickname = member.nickname
        draftOriginName = member.originName
        draftOriginLat = member.originLat
        draftOriginLng = member.originLng
        draftOriginCity = member.originCity
        draftTravelMode = member.travelMode
        draftBudget = member.budgetMax.toString()
        draftAvoids = member.hardAvoids.toSet()
        errorText = null
    }

    fun buildDraftMember(): SquadMemberProfile {
        val parsedBudget = draftBudget.toIntOrNull()?.coerceIn(10, 5000) ?: 120
        val existingActive = editingMemberIndex?.let { members.getOrNull(it)?.isActive } ?: true
        return SquadMemberProfile(
            nickname = draftNickname.trim(),
            originName = draftOriginName.trim(),
            originLat = requireNotNull(draftOriginLat),
            originLng = requireNotNull(draftOriginLng),
            originCity = draftOriginCity?.takeIf { it.isNotBlank() } ?: normalizedEditorCity,
            travelMode = draftTravelMode,
            budgetMax = parsedBudget,
            hardAvoids = draftAvoids.toList(),
            isActive = existingActive,
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgSurface,
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
        dragHandle = null,
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            GpSheetHeader(
                title = if (initialSquad == null) "新建常聚搭子" else "编辑常聚搭子",
                subtitle = "保存成员出发地、方式与忌口，下次一键发起",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GpInputField(
                    value = squadName,
                    onValueChange = {
                        squadName = it
                        errorText = null
                    },
                    label = "搭子名称",
                    placeholder = "如：周五老友局",
                    singleLine = true,
                )

                GpInputField(
                    value = normalizedEditorCity,
                    onValueChange = {},
                    label = "所在城市",
                    readOnly = true,
                    showClearButton = false,
                    leadingIcon = Icons.Outlined.LocationOn,
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = TextMuted,
                        )
                    },
                    onClick = { showCityPicker = true },
                )

                if (members.isNotEmpty()) {
                    Text(
                        text = "已加入成员（${members.size} 人）",
                        style = MaterialTheme.typography.labelLarge.tabularNums(),
                        color = TextPrimary,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        members.forEachIndexed { idx, member ->
                            val memberHasCoords = isValidCoordinatePair(member.originLat, member.originLng)
                            val isBeingEdited = editingMemberIndex == idx
                            Surface(
                                shape = RoundedCornerShape(RadiusControl),
                                color = if (isBeingEdited) BrandTint else BgSubtle,
                                border = BorderStroke(1.dp, if (isBeingEdited) BrandPrimary else BorderHairline),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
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
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.bodyMedium,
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
                                        if (!memberHasCoords) {
                                            Text(
                                                text = "缺少真实坐标，点右侧编辑补充",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = DangerFg,
                                            )
                                        }
                                    }
                                    Row {
                                        IconButton(
                                            onClick = { startEditMember(idx, member) },
                                            modifier = Modifier.size(44.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Edit,
                                                contentDescription = "编辑成员",
                                                tint = if (isBeingEdited) BrandPrimary else TextSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                members = members.toMutableList().apply { removeAt(idx) }
                                                when {
                                                    editingMemberIndex == idx -> clearMemberDraft()
                                                    editingMemberIndex != null && idx < editingMemberIndex!! -> {
                                                        editingMemberIndex = editingMemberIndex!! - 1
                                                    }
                                                }
                                            },
                                            modifier = Modifier.size(44.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "删除成员",
                                                tint = TextMuted,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = GatherPointThemeTokens.extendedColors.dividerSubtle)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (editingMemberIndex != null) "编辑成员" else "添加成员",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (editingMemberIndex != null) BrandPrimary else TextPrimary,
                    )
                    if (editingMemberIndex != null) {
                        TextButton(
                            onClick = ::clearMemberDraft,
                            modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                        ) {
                            Text("取消编辑", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GpInputField(
                        value = draftNickname,
                        onValueChange = {
                            draftNickname = it
                            errorText = null
                        },
                        label = "昵称",
                        placeholder = "如：阿哲",
                        singleLine = true,
                        modifier = Modifier.weight(1.4f),
                    )
                    GpInputField(
                        value = draftBudget,
                        onValueChange = { draftBudget = it.filter(Char::isDigit).take(4) },
                        label = "预算（元）",
                        placeholder = "10–5000",
                        singleLine = true,
                        showClearButton = false,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(RadiusControl),
                    color = if (draftHasValidCoords) SafeBg else BgSubtle,
                    border = BorderStroke(1.dp, if (draftHasValidCoords) SafeFg.copy(alpha = 0.35f) else BorderHairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (draftHasValidCoords) draftOriginName else "出发地未确认",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (draftHasValidCoords) {
                                    draftOriginCity?.takeIf { it.isNotBlank() } ?: normalizedEditorCity
                                } else {
                                    "请通过下方搜地标或地图选点指定"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (draftHasValidCoords) SafeFg else TextSecondary,
                            )
                        }
                        if (draftHasValidCoords) {
                            WarmPill(
                                text = "已选定",
                                tone = WarmPillTone.Safe,
                                leadingIcon = Icons.Outlined.CheckCircle,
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
                        leadingIcon = Icons.Outlined.Search,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryActionButton(
                        text = "地图选点",
                        onClick = { showMapPickerDialog = true },
                        leadingIcon = Icons.Outlined.MyLocation,
                        modifier = Modifier.weight(1f),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "出行方式",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TravelModeOptions.forEach { (code, label) ->
                            GpChoiceChip(
                                text = label,
                                selected = draftTravelMode == code,
                                leadingIcon = travelModeIcon(code),
                                onClick = { draftTravelMode = code },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 9.dp),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "饮食忌口",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HardAvoidOptions.forEach { (code, label) ->
                            val picked = code in draftAvoids
                            GpChoiceChip(
                                text = label,
                                selected = picked,
                                onClick = {
                                    draftAvoids = if (picked) draftAvoids - code else draftAvoids + code
                                },
                                selectedContainerColor = DangerBg,
                                selectedBorderColor = DangerFg,
                                selectedContentColor = DangerFg,
                            )
                        }
                    }
                }

                SecondaryActionButton(
                    text = if (editingMemberIndex != null) "保存这位成员" else "加入这位成员",
                    leadingIcon = if (editingMemberIndex != null) Icons.Outlined.Check else Icons.Outlined.Add,
                    onClick = {
                        val editIdx = editingMemberIndex
                        if (editIdx == null && members.size >= 8) {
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
                        val updatedMember = buildDraftMember()
                        members = if (editIdx != null && editIdx in members.indices) {
                            members.toMutableList().apply { set(editIdx, updatedMember) }
                        } else {
                            members + updatedMember
                        }
                        clearMemberDraft()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            GpSheetActionBar(
                primaryText = "保存搭子",
                onPrimaryClick = {
                    if (squadName.isBlank()) {
                        errorText = "请先填写搭子名称"
                        return@GpSheetActionBar
                    }
                    val hasPendingDraft = draftNickname.isNotBlank() ||
                        draftOriginName.isNotBlank() ||
                        draftOriginLat != null ||
                        draftOriginLng != null
                    val finalMembers = if (hasPendingDraft) {
                        val editIdx = editingMemberIndex
                        if (editIdx == null && members.size >= 8) {
                            errorText = "每组搭子最多 8 人"
                            return@GpSheetActionBar
                        }
                        val validationError = validateSquadMemberDraft(
                            nickname = draftNickname,
                            originName = draftOriginName,
                            originLat = draftOriginLat,
                            originLng = draftOriginLng,
                        )
                        if (validationError != null) {
                            errorText = validationError
                            return@GpSheetActionBar
                        }
                        val updatedMember = buildDraftMember()
                        if (editIdx != null && editIdx in members.indices) {
                            members.toMutableList().apply { set(editIdx, updatedMember) }
                        } else {
                            members + updatedMember
                        }
                    } else {
                        members
                    }
                    if (finalMembers.isEmpty()) {
                        errorText = "请至少添加 1 位成员"
                        return@GpSheetActionBar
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
                        errorText = "成员「${invalidExisting.nickname}」缺少真实坐标，请点编辑补充"
                        return@GpSheetActionBar
                    }
                    onSave(squadName, finalMembers)
                },
                secondaryText = "取消",
                onSecondaryClick = onDismiss,
                topContent = errorText?.let { err ->
                    {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerFg,
                        )
                    }
                },
            )
        }
    }

    if (showCityPicker) {
        CityPickerSheet(
            currentCity = normalizedEditorCity,
            onSelectCity = { picked ->
                editorCity = LocationHelper.ensureCitySuffix(picked)
                errorText = null
                showCityPicker = false
            },
            onDismiss = { showCityPicker = false },
            title = "选择城市",
        )
    }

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
    focusedContainerColor = BgSurface,
    unfocusedContainerColor = BgSubtle,
    focusedBorderColor = InkPrimary,
    unfocusedBorderColor = BorderHairline,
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

fun summarizeMerchantPreferences(items: List<MerchantPreferenceEntity>): MerchantListSummary {
    var whitelistCount = 0
    var wishlistCount = 0
    var blacklistCount = 0
    items.forEach { item ->
        when (item.verdict.trim().uppercase(Locale.US)) {
            VERDICT_WHITELIST -> whitelistCount++
            VERDICT_WISHLIST -> wishlistCount++
            VERDICT_BLACKLIST -> blacklistCount++
        }
    }
    return MerchantListSummary(
        whitelistCount = whitelistCount,
        wishlistCount = wishlistCount,
        blacklistCount = blacklistCount,
    )
}

fun validateManualFootprintDraft(
    title: String,
    venueName: String,
    lat: Double?,
    lng: Double?,
): String? {
    if (title.trim().isEmpty()) {
        return "请填写聚会名称"
    }
    if (venueName.trim().isEmpty() || !isValidCoordinatePair(lat, lng)) {
        return "请先通过搜索门店或地图选点确认真实地点与坐标"
    }
    return null
}

fun buildManualFootprintEntity(
    title: String,
    city: String,
    venuePoiId: String?,
    venueName: String,
    hubName: String?,
    lat: Double,
    lng: Double,
    visitedAtIso: String,
    participants: List<String> = emptyList(),
    actualCostPerPerson: Double? = null,
    photoUris: List<String> = emptyList(),
    ratingLevel: String? = null,
    summaryNote: String? = null,
    nowIso: String = visitedAtIso,
    uniqueSuffix: String = UUID.randomUUID().toString().replace("-", "").take(12),
): PartyFootprintEntity {
    val validationError = validateManualFootprintDraft(
        title = title,
        venueName = venueName,
        lat = lat,
        lng = lng,
    )
    require(validationError == null) { validationError ?: "手动足迹参数无效" }

    val cleanSuffix = uniqueSuffix.trim()
        .removePrefix("manual_")
        .ifBlank { UUID.randomUUID().toString().replace("-", "").take(12) }
    val sessionId = "manual_$cleanSuffix"
    val cleanVenueName = venueName.trim()
    val cleanHubName = hubName?.trim()?.takeIf { it.isNotEmpty() } ?: cleanVenueName
    val cleanPoiId = venuePoiId?.trim()?.takeIf { it.isNotEmpty() } ?: "manual_poi_$cleanSuffix"
    val cleanParticipants = participants.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val cleanPhotos = photoUris.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val cleanNote = summaryNote?.trim()?.takeIf { it.isNotEmpty() }

    val summaryMap = buildMap<String, String> {
        put("hub_name", cleanHubName)
        put("dining_name", cleanVenueName)
        if (cleanNote != null) {
            put("highlight", cleanNote)
        }
    }

    return PartyFootprintEntity(
        footprintId = "fp_$sessionId",
        sessionId = sessionId,
        title = title.trim(),
        city = city.trim(),
        visitedAt = visitedAtIso.trim().ifBlank { nowIso },
        hubName = cleanHubName,
        diningPoiId = cleanPoiId,
        diningPoiName = cleanVenueName,
        diningGcj02Lat = lat,
        diningGcj02Lng = lng,
        afterPoiId = null,
        afterPoiName = null,
        planSummaryJson = GatherPointJson.encodeToString(summaryMap),
        participantsJson = GatherPointJson.encodeToString(cleanParticipants),
        attendedMembersJson = GatherPointJson.encodeToString(cleanParticipants),
        budgetPerPerson = null,
        actualCostPerPerson = actualCostPerPerson?.takeIf { it.isFinite() && it >= 0.0 },
        photoUrisJson = GatherPointJson.encodeToString(cleanPhotos),
        ratingLevel = ratingLevel?.trim()?.takeIf { it.isNotEmpty() },
        summaryNote = cleanNote,
        createdAt = nowIso,
    )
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
