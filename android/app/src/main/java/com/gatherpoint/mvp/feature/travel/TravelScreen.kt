package com.gatherpoint.mvp.feature.travel

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsBike
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.DirectionsTransit
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.ElectricBike
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.EvStation
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LocalParking
import androidx.compose.material.icons.outlined.LocalPharmacy
import androidx.compose.material.icons.outlined.LocalTaxi
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Wc
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gatherpoint.mvp.core.database.TravelBriefingCacheEntity
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.network.AirQualitySummary
import com.gatherpoint.mvp.core.network.CommuteMode
import com.gatherpoint.mvp.core.network.DegradationCode
import com.gatherpoint.mvp.core.network.Gcj02Point
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.GeoSearchRequest
import com.gatherpoint.mvp.core.network.LifeIndexItem
import com.gatherpoint.mvp.core.network.MinutelyPrecipBar
import com.gatherpoint.mvp.core.network.NearbyAnchorType
import com.gatherpoint.mvp.core.network.NearbyCategory
import com.gatherpoint.mvp.core.network.NearbyFacilityItem
import com.gatherpoint.mvp.core.network.TravelBriefingResponse
import com.gatherpoint.mvp.core.network.TravelCommuteOption
import com.gatherpoint.mvp.core.network.TravelCommuteRequest
import com.gatherpoint.mvp.core.network.TravelCommuteResponse
import com.gatherpoint.mvp.core.network.TravelNearbyRequest
import com.gatherpoint.mvp.core.network.TravelNearbyResponse
import com.gatherpoint.mvp.core.network.WeatherAlertItem
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.CityPickerSheet
import com.gatherpoint.mvp.core.ui.DangerBg
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.GpSegmentedSwitch
import com.gatherpoint.mvp.core.ui.HeroAccent
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.MapPickerDialog
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.QUICK_PLACE_SLOTS
import com.gatherpoint.mvp.core.ui.QUICK_SLOT_HOME
import com.gatherpoint.mvp.core.ui.QUICK_SLOT_RECENT
import com.gatherpoint.mvp.core.ui.QUICK_SLOT_SCHOOL
import com.gatherpoint.mvp.core.ui.QUICK_SLOT_WORK
import com.gatherpoint.mvp.core.ui.QuickPlaceSlot
import com.gatherpoint.mvp.core.ui.QuickPlacesStore
import com.gatherpoint.mvp.core.ui.RadiusCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusDialog
import com.gatherpoint.mvp.core.ui.RadiusTag
import com.gatherpoint.mvp.core.ui.ReceiptDashedDivider
import com.gatherpoint.mvp.core.ui.SafeBg
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.SavedQuickPlace
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.widget.GatherPointWidgetState
import com.gatherpoint.mvp.core.widget.buildWidgetSnapshotState
import com.gatherpoint.mvp.core.widget.refreshGatherPointWidgets
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.WarnFg
import com.gatherpoint.mvp.core.ui.monoTabularNums
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.core.ui.toSavedQuickPlace
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import retrofit2.HttpException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private val HOUR_MINUTE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private enum class LandmarkPickerTarget {
    ORIGIN,
    DESTINATION,
}

private data class NearbyCategoryMeta(
    val category: NearbyCategory,
    val label: String,
    val icon: ImageVector,
)

private val NEARBY_CATEGORIES = listOf(
    NearbyCategoryMeta(NearbyCategory.PARKING, "停车场", Icons.Outlined.LocalParking),
    NearbyCategoryMeta(NearbyCategory.PHARMACY_24H, "24h药店", Icons.Outlined.LocalPharmacy),
    NearbyCategoryMeta(NearbyCategory.EV_CHARGER, "充电桩", Icons.Outlined.EvStation),
    NearbyCategoryMeta(NearbyCategory.RESTROOM, "公厕", Icons.Outlined.Wc),
)

@Composable
fun TravelScreen(
    container: AppContainer,
    onInviteToParty: (city: String, destName: String) -> Unit,
    onOpenActiveParty: (sessionId: String) -> Unit = {},
    onInviteForDate: (city: String, isoDate: String, label: String) -> Unit = { c, _, l ->
        onInviteToParty(c, l)
    },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val city by container.lastCity.collectAsState()
    val prefsLoaded by container.prefsLoaded.collectAsState()
    val connectionRecoveryEpoch by container.connectionRecoveryEpoch.collectAsState()
    val localSessions by container.dao.observeLocalSessions().collectAsState(initial = emptyList())
    val confirmedSnapshots by container.dao.observeAllConfirmedSnapshots().collectAsState(initial = emptyList())
    val activeEscortBanner = remember(localSessions, confirmedSnapshots) {
        buildWidgetSnapshotState(
            sessions = localSessions,
            snapshots = confirmedSnapshots,
            latestBriefing = null,
        ) as? GatherPointWidgetState.PartyEscort
    }

    // Briefing & local cache state
    var briefing by remember { mutableStateOf<TravelBriefingResponse?>(null) }
    var isBriefingLoading by remember { mutableStateOf(true) }
    var isUsingCachedBriefing by remember { mutableStateOf(false) }
    var cachedTimeText by remember { mutableStateOf("") }
    var briefingError by remember { mutableStateOf<String?>(null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var isIndicesExpanded by remember { mutableStateOf(false) }
    var activeAlertDialog by remember { mutableStateOf<WeatherAlertItem?>(null) }

    // Shared national city picker sheet & 14-day holiday window sheet
    var showCityPicker by remember { mutableStateOf(false) }
    var showHolidaySheet by remember { mutableStateOf(false) }

    // Origin / destination commute comparison state
    var originPlace by remember { mutableStateOf<GeoCandidate?>(null) }
    var destinationPlace by remember { mutableStateOf<GeoCandidate?>(null) }
    var activeLandmarkTarget by remember { mutableStateOf<LandmarkPickerTarget?>(null) }
    var mapPickerTarget by remember { mutableStateOf<LandmarkPickerTarget?>(null) }
    var commuteResult by remember { mutableStateOf<TravelCommuteResponse?>(null) }
    var isCommuteLoading by remember { mutableStateOf(false) }
    var commuteError by remember { mutableStateOf<String?>(null) }

    // Saved quick places (家 / 公司 / 学校) & recent searches
    val quickPlacesStore = remember(context) { QuickPlacesStore(context) }
    var pinnedQuickPlaces by remember(quickPlacesStore) {
        mutableStateOf(quickPlacesStore.loadPinnedPlaces())
    }
    var recentPlaces by remember(quickPlacesStore) {
        mutableStateOf(quickPlacesStore.loadRecentPlaces())
    }
    var quickPlaceSearchSlot by remember { mutableStateOf<QuickPlaceSlot?>(null) }
    var quickPlaceMapSlot by remember { mutableStateOf<QuickPlaceSlot?>(null) }
    var manageQuickPlaceDialog by remember { mutableStateOf<Pair<QuickPlaceSlot, SavedQuickPlace>?>(null) }

    // Runtime location state (real GPS/Network/Fused only — never fake coords)
    var hasRequestedLocationOnce by rememberSaveable { mutableStateOf(false) }
    var lastGpsCity by rememberSaveable { mutableStateOf<String?>(null) }
    var hasManuallySelectedCity by rememberSaveable { mutableStateOf(false) }
    var pendingLocateAllowSwitchCity by remember { mutableStateOf(true) }
    var isLocating by remember { mutableStateOf(false) }
    var locationFailed by remember { mutableStateOf(false) }
    var skipNextCityReset by remember { mutableStateOf(false) }

    // Dual-anchor nearby facilities state (lazy on-tap fetch)
    var nearbyAnchorType by remember { mutableStateOf(NearbyAnchorType.CURRENT_LOCATION) }
    var selectedNearbyCategory by remember { mutableStateOf<NearbyCategory?>(null) }
    var pendingNearbyCategory by remember { mutableStateOf<Pair<NearbyAnchorType, NearbyCategory>?>(null) }
    var isNearbyLoading by remember { mutableStateOf(false) }
    var nearbyError by remember { mutableStateOf<String?>(null) }
    var nearbyResult by remember { mutableStateOf<TravelNearbyResponse?>(null) }
    val nearbySessionCache = remember { mutableStateMapOf<String, TravelNearbyResponse>() }
    var showAllNearby by remember { mutableStateOf(false) }

    fun activeAnchorPlace(anchorType: NearbyAnchorType): GeoCandidate? {
        return when (anchorType) {
            NearbyAnchorType.DESTINATION -> destinationPlace
            NearbyAnchorType.CURRENT_LOCATION -> originPlace
        }
    }

    fun fetchNearbyFor(
        anchorType: NearbyAnchorType,
        category: NearbyCategory,
        anchorOverride: GeoCandidate? = null,
    ) {
        val anchor = anchorOverride ?: activeAnchorPlace(anchorType) ?: return
        val key = "${city}|${anchorType.name}|${formatCoordKey(anchor.gcj02Lat)},${formatCoordKey(anchor.gcj02Lng)}|${category.name}"
        val cached = nearbySessionCache[key]
        if (cached != null) {
            nearbyResult = cached
            nearbyError = null
            isNearbyLoading = false
            return
        }

        scope.launch {
            isNearbyLoading = true
            nearbyError = null
            showAllNearby = false
            try {
                val deviceId = container.getOrEnsureDeviceId()
                val resp = container.api.searchNearbyFacilities(
                    request = TravelNearbyRequest(
                        city = city,
                        anchorType = anchorType,
                        anchor = Gcj02Point(anchor.gcj02Lat, anchor.gcj02Lng),
                        anchorName = anchor.name,
                        category = category,
                        radiusMeters = 1500,
                        limit = 5,
                    ),
                    deviceId = deviceId,
                )
                nearbySessionCache[key] = resp
                if (selectedNearbyCategory == category && nearbyAnchorType == anchorType) {
                    nearbyResult = resp
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                if (selectedNearbyCategory == category && nearbyAnchorType == anchorType) {
                    nearbyError = readableTravelError(err, "周边查询暂不可用，请重试")
                }
            } finally {
                if (selectedNearbyCategory == category && nearbyAnchorType == anchorType) {
                    isNearbyLoading = false
                }
            }
        }
    }

    fun requestCommuteCompare(
        originOverride: GeoCandidate? = null,
        destOverride: GeoCandidate? = null,
    ) {
        val origin = originOverride ?: originPlace ?: return
        val dest = destOverride ?: destinationPlace ?: return
        scope.launch {
            isCommuteLoading = true
            commuteError = null
            try {
                val deviceId = container.getOrEnsureDeviceId()
                val result = container.api.compareCommuteOptions(
                    deviceId = deviceId,
                    request = TravelCommuteRequest(
                        city = city,
                        origin = Gcj02Point(origin.gcj02Lat, origin.gcj02Lng),
                        originName = origin.name,
                        destination = Gcj02Point(dest.gcj02Lat, dest.gcj02Lng),
                        destinationName = dest.name,
                    ),
                )
                commuteResult = result
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                commuteError = readableTravelError(err, "暂时无法计算路线与估价，请稍后重试")
            } finally {
                isCommuteLoading = false
            }
        }
    }

    // Reset city-scoped selections when switching cities manually
    var previousCity by remember { mutableStateOf(city) }
    LaunchedEffect(city) {
        if (previousCity != city) {
            previousCity = city
            if (skipNextCityReset) {
                skipNextCityReset = false
                destinationPlace = null
                commuteResult = null
                commuteError = null
                selectedNearbyCategory = null
                pendingNearbyCategory = null
                nearbyResult = null
                nearbyError = null
                showAllNearby = false
            } else {
                originPlace = null
                destinationPlace = null
                commuteResult = null
                commuteError = null
                selectedNearbyCategory = null
                pendingNearbyCategory = null
                nearbyResult = null
                nearbyError = null
                nearbyAnchorType = NearbyAnchorType.CURRENT_LOCATION
                showAllNearby = false
            }
        }
    }

    suspend fun fetchAndApplyCurrentLocation(allowSwitchCity: Boolean) {
        isLocating = true
        val fetched = LocationHelper.fetchCurrentLocation(
            context = context,
            fallbackCity = city,
        )
        isLocating = false
        val lat = fetched.gcj02Lat
        val lng = fetched.gcj02Lng
        if (fetched.isFromRealLocation && lat != null && lng != null) {
            locationFailed = false
            val detectedCity = fetched.detectedCity?.takeIf { it.isNotBlank() }?.let(LocationHelper::ensureCitySuffix)
            if (detectedCity != null) {
                lastGpsCity = detectedCity
            }
            val resolvedName = fetched.displayName.ifBlank { "当前位置" }
            val resolvedOrigin = GeoCandidate(
                poiId = null,
                name = resolvedName,
                address = detectedCity ?: city,
                district = detectedCity.orEmpty(),
                gcj02Lat = lat,
                gcj02Lng = lng,
            )
            container.updateLastKnownLocation(resolvedOrigin)

            val isDifferentCity = detectedCity != null && normalizeCityKey(detectedCity) != normalizeCityKey(city)
            if (isDifferentCity && !allowSwitchCity) {
                val pendingNearby = pendingNearbyCategory
                if (pendingNearby != null && pendingNearby.first == NearbyAnchorType.CURRENT_LOCATION) {
                    nearbyError = null
                    activeLandmarkTarget = LandmarkPickerTarget.ORIGIN
                }
                return
            }

            originPlace = resolvedOrigin
            commuteResult = null
            commuteError = null
            if (allowSwitchCity) {
                hasManuallySelectedCity = false
            }

            val pendingNearby = pendingNearbyCategory
            if (pendingNearby != null && pendingNearby.first == NearbyAnchorType.CURRENT_LOCATION) {
                pendingNearbyCategory = null
                nearbyAnchorType = NearbyAnchorType.CURRENT_LOCATION
                selectedNearbyCategory = pendingNearby.second
                fetchNearbyFor(NearbyAnchorType.CURRENT_LOCATION, pendingNearby.second, resolvedOrigin)
            } else if (nearbyAnchorType == NearbyAnchorType.CURRENT_LOCATION && selectedNearbyCategory != null) {
                fetchNearbyFor(NearbyAnchorType.CURRENT_LOCATION, selectedNearbyCategory!!, resolvedOrigin)
            }

            if (isDifferentCity && allowSwitchCity) {
                skipNextCityReset = true
                container.setLastCity(detectedCity!!)
            } else {
                refreshTrigger += 1
            }
        } else {
            locationFailed = true
            val pendingNearby = pendingNearbyCategory
            if (pendingNearby != null && pendingNearby.first == NearbyAnchorType.CURRENT_LOCATION) {
                pendingNearbyCategory = null
                nearbyError = "未获取到定位，请先选出发地"
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            locationFailed = false
            scope.launch {
                fetchAndApplyCurrentLocation(allowSwitchCity = pendingLocateAllowSwitchCity)
            }
        } else {
            locationFailed = true
            val pendingNearby = pendingNearbyCategory
            if (pendingNearby != null && pendingNearby.first == NearbyAnchorType.CURRENT_LOCATION) {
                pendingNearbyCategory = null
                nearbyError = "未授予定位权限，请先选出发地"
            }
            val fallback = LocationHelper.resolvePermissionDeniedFallback(city)
            if (fallback.detectedCity != null && fallback.detectedCity != city) {
                refreshTrigger += 1
            }
        }
    }

    fun requestOrFetchCurrentLocation(allowSwitchCity: Boolean = true) {
        if (isLocating) return
        pendingLocateAllowSwitchCity = allowSwitchCity
        if (LocationHelper.hasLocationPermission(context)) {
            scope.launch {
                fetchAndApplyCurrentLocation(allowSwitchCity = allowSwitchCity)
            }
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    fun handleMissingOriginForNearby(cat: NearbyCategory) {
        val isBrowsingOtherCity =
            (lastGpsCity != null && normalizeCityKey(lastGpsCity!!) != normalizeCityKey(city)) ||
                hasManuallySelectedCity
        pendingNearbyCategory = NearbyAnchorType.CURRENT_LOCATION to cat
        nearbyError = null
        if (isBrowsingOtherCity) {
            activeLandmarkTarget = LandmarkPickerTarget.ORIGIN
        } else {
            requestOrFetchCurrentLocation(allowSwitchCity = false)
        }
    }

    LaunchedEffect(prefsLoaded) {
        if (!prefsLoaded) return@LaunchedEffect
        if (LocationHelper.hasLocationPermission(context)) {
            if (originPlace == null) {
                fetchAndApplyCurrentLocation(allowSwitchCity = true)
            }
        } else if (!hasRequestedLocationOnce) {
            hasRequestedLocationOnce = true
            pendingLocateAllowSwitchCity = true
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        } else {
            locationFailed = true
        }
    }

    // Load briefing after DataStore prefs load; also auto-refresh on connection recovery / URL change
    LaunchedEffect(prefsLoaded, city, refreshTrigger, connectionRecoveryEpoch) {
        if (!prefsLoaded) return@LaunchedEffect
        val cacheKey = "travel_briefing:${city.trim()}"
        isBriefingLoading = true
        briefingError = null

        val localCached = withContext(Dispatchers.IO) {
            container.dao.getLatestTravelBriefing(cacheKey)
        }
        val decodedLocal = localCached?.let(::decodeBriefingOrNull)
        if (decodedLocal != null && briefing?.city != city) {
            briefing = decodedLocal
            isUsingCachedBriefing = localCached.isStale
            cachedTimeText = formatHourMinute(localCached.cachedAt)
        }

        try {
            val deviceId = container.getOrEnsureDeviceId()
            val lat = originPlace?.gcj02Lat
            val lng = originPlace?.gcj02Lng
            val response = container.api.getTravelBriefing(
                deviceId = deviceId,
                city = city,
                gcj02Lat = lat,
                gcj02Lng = lng,
            )
            val encoded = withContext(Dispatchers.IO) {
                GatherPointJson.encodeToString(response)
            }
            val cachedAt = response.cache.cachedAt
            val staleFlag = response.cache.isStale ||
                DegradationCode.STALE_CACHE_FALLBACK in response.degradations
            withContext(Dispatchers.IO) {
                container.dao.upsertTravelBriefing(
                    TravelBriefingCacheEntity(
                        cacheKey = cacheKey,
                        payloadJson = encoded,
                        cachedAt = cachedAt,
                        isStale = staleFlag,
                    ),
                )
            }
            scope.launch(Dispatchers.IO) {
                refreshGatherPointWidgets(context)
            }
            briefing = response
            isUsingCachedBriefing = staleFlag
            cachedTimeText = formatHourMinute(cachedAt)
            briefingError = null
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            val fallbackEntity = withContext(Dispatchers.IO) {
                container.dao.getLatestTravelBriefing(cacheKey)
            }
            val fallbackData = fallbackEntity?.let(::decodeBriefingOrNull)
            if (fallbackData != null) {
                withContext(Dispatchers.IO) {
                    container.dao.markTravelBriefingStale(cacheKey, true)
                }
                briefing = fallbackData
                isUsingCachedBriefing = true
                cachedTimeText = formatHourMinute(fallbackEntity.cachedAt)
                briefingError = null
            } else {
                briefing = null
                isUsingCachedBriefing = false
                cachedTimeText = ""
                briefingError = readableTravelError(err, "暂无法获取天气，请稍后重试")
            }
        } finally {
            isBriefingLoading = false
        }
    }

    fun recordRecentCandidate(candidate: GeoCandidate, placeCity: String = city) {
        if (candidate.name.isBlank()) return
        recentPlaces = quickPlacesStore.recordRecent(
            candidate.toSavedQuickPlace(
                slotId = QUICK_SLOT_RECENT,
                label = "最近",
                city = placeCity,
            ),
        )
    }

    fun applySelectedPlace(
        target: LandmarkPickerTarget,
        candidate: GeoCandidate,
        recordInRecent: Boolean = true,
    ) {
        if (recordInRecent) {
            recordRecentCandidate(candidate)
        }
        when (target) {
            LandmarkPickerTarget.ORIGIN -> {
                originPlace = candidate
                locationFailed = false
                commuteResult = null
                commuteError = null
                val pending = pendingNearbyCategory
                if (pending != null && pending.first == NearbyAnchorType.CURRENT_LOCATION) {
                    pendingNearbyCategory = null
                    nearbyAnchorType = NearbyAnchorType.CURRENT_LOCATION
                    selectedNearbyCategory = pending.second
                    fetchNearbyFor(NearbyAnchorType.CURRENT_LOCATION, pending.second, candidate)
                } else if (nearbyAnchorType == NearbyAnchorType.CURRENT_LOCATION && selectedNearbyCategory != null) {
                    fetchNearbyFor(NearbyAnchorType.CURRENT_LOCATION, selectedNearbyCategory!!, candidate)
                }
                if (destinationPlace != null) {
                    requestCommuteCompare(originOverride = candidate, destOverride = destinationPlace)
                }
                refreshTrigger += 1
            }
            LandmarkPickerTarget.DESTINATION -> {
                destinationPlace = candidate
                commuteResult = null
                commuteError = null
                nearbyAnchorType = NearbyAnchorType.DESTINATION
                val pending = pendingNearbyCategory
                if (pending != null && pending.first == NearbyAnchorType.DESTINATION) {
                    pendingNearbyCategory = null
                    selectedNearbyCategory = pending.second
                    fetchNearbyFor(NearbyAnchorType.DESTINATION, pending.second, candidate)
                } else if (selectedNearbyCategory != null) {
                    fetchNearbyFor(NearbyAnchorType.DESTINATION, selectedNearbyCategory!!, candidate)
                }
                if (originPlace != null) {
                    requestCommuteCompare(originOverride = originPlace, destOverride = candidate)
                }
            }
        }
    }

    fun saveQuickPlace(slot: QuickPlaceSlot, candidate: GeoCandidate) {
        val saved = candidate.toSavedQuickPlace(
            slotId = slot.slotId,
            label = slot.label,
            city = city,
        )
        pinnedQuickPlaces = quickPlacesStore.upsertPinned(saved)
        recordRecentCandidate(candidate, saved.city)
    }

    fun applySavedQuickPlaceAsDestination(saved: SavedQuickPlace) {
        val savedCity = saved.city.trim()
        if (savedCity.isNotEmpty() && normalizeCityKey(savedCity) != normalizeCityKey(city)) {
            commuteError = "「${saved.label}」在${savedCity}，请先切换城市或更新位置"
            return
        }
        val candidate = saved.toGeoCandidate()
        destinationPlace = candidate
        commuteResult = null
        commuteError = null
        nearbyAnchorType = NearbyAnchorType.DESTINATION
        if (selectedNearbyCategory != null) {
            fetchNearbyFor(NearbyAnchorType.DESTINATION, selectedNearbyCategory!!, candidate)
        }
        val currentOrigin = originPlace
        if (currentOrigin != null) {
            requestCommuteCompare(originOverride = currentOrigin, destOverride = candidate)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgCanvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Single compact top bar (no duplicate shell header)
        item(key = "top_bar") {
            TravelTopBar(
                city = city,
                holidayBadgeText = briefing?.holiday?.badgeText,
                hasUpcomingWindows = briefing?.upcomingWindows?.isNotEmpty() == true,
                isRefreshing = isBriefingLoading,
                onCityClick = { showCityPicker = true },
                onHolidayClick = { showHolidaySheet = true },
                onRefreshClick = { refreshTrigger += 1 },
            )
        }

        if (activeEscortBanner != null) {
            item(key = "upcoming_party_banner") {
                UpcomingPartyBanner(
                    diningName = activeEscortBanner.diningName,
                    targetClock = activeEscortBanner.targetClock,
                    suggestedDepartClock = activeEscortBanner.suggestedDepartClock,
                    onClick = { onOpenActiveParty(activeEscortBanner.sessionId) },
                )
            }
        }

        // 2. Outing Weather Decision Card (never flashes blank, never shows "空气待定")
        item(key = "decision_card") {
            val freshnessLabel = if (isUsingCachedBriefing && cachedTimeText.isNotBlank()) {
                "更新于 $cachedTimeText"
            } else if (isUsingCachedBriefing) {
                "当前为离线天气"
            } else {
                null
            }
            OutingDecisionCard(
                briefing = briefing,
                isLoading = isBriefingLoading || (briefing == null && briefingError == null),
                errorMessage = briefingError,
                freshnessLabel = freshnessLabel,
                isIndicesExpanded = isIndicesExpanded,
                onToggleIndices = { isIndicesExpanded = !isIndicesExpanded },
                onAlertClick = { activeAlertDialog = it },
                onRetry = { refreshTrigger += 1 },
            )
        }

        // 3. Origin -> Destination Commute Comparison
        item(key = "commute_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "去哪 · 出行比价",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                InvitePartyPillButton(
                    hasDestination = destinationPlace != null,
                    onClick = {
                        onInviteToParty(city, destinationPlace?.name.orEmpty())
                    },
                )
            }
        }

        item(key = "commute_inputs") {
            CommuteInputCard(
                currentCity = city,
                originPlace = originPlace,
                destinationPlace = destinationPlace,
                pinnedPlaces = pinnedQuickPlaces,
                isComparing = isCommuteLoading,
                isLocating = isLocating,
                locationFailed = locationFailed,
                onPickOrigin = { activeLandmarkTarget = LandmarkPickerTarget.ORIGIN },
                onPickDestination = { activeLandmarkTarget = LandmarkPickerTarget.DESTINATION },
                onLocateOrigin = { requestOrFetchCurrentLocation(allowSwitchCity = true) },
                onMapPickDestination = { mapPickerTarget = LandmarkPickerTarget.DESTINATION },
                onQuickPlaceClick = { slot, saved ->
                    if (saved == null) {
                        quickPlaceSearchSlot = slot
                    } else {
                        applySavedQuickPlaceAsDestination(saved)
                    }
                },
                onQuickPlaceManage = { slot, saved ->
                    manageQuickPlaceDialog = slot to saved
                },
                onSwap = {
                    val temp = originPlace
                    originPlace = destinationPlace
                    destinationPlace = temp
                    commuteResult = null
                    commuteError = null
                    val newOrigin = originPlace
                    val newDest = destinationPlace
                    if (newOrigin != null && newDest != null) {
                        requestCommuteCompare(originOverride = newOrigin, destOverride = newDest)
                    }
                },
                onCompare = { requestCommuteCompare() },
            )
        }

        if (commuteError != null) {
            item(key = "commute_error") {
                InlineNoticeCard(
                    text = commuteError.orEmpty(),
                    tone = WarmPillTone.Danger,
                )
            }
        }

        commuteResult?.let { result ->
            val commuteDegradation = formatCommuteDegradation(result.degradations)
            if (commuteDegradation != null) {
                item(key = "commute_degradation") {
                    InlineNoticeCard(
                        text = commuteDegradation,
                        tone = WarmPillTone.Subtle,
                    )
                }
            }

            item(key = "commute_recommended") {
                val destName = destinationPlace?.name ?: "目的地"
                RecommendedCommuteCard(
                    option = result.recommended,
                    onNavigate = {
                        NativeHelpers.openAmapNavigation(
                            context = context,
                            navUri = result.recommended.amapNavUri,
                            name = destName,
                            lat = result.destination.gcj02Lat,
                            lng = result.destination.gcj02Lng,
                        )
                    },
                )
            }

            val topAlternatives = result.alternatives.take(2)
            items(
                items = topAlternatives,
                key = { opt -> "alt_${opt.mode.name}_${opt.durationMinutes}" },
            ) { option ->
                val destName = destinationPlace?.name ?: "目的地"
                CompactAlternativeRow(
                    option = option,
                    onNavigate = {
                        NativeHelpers.openAmapNavigation(
                            context = context,
                            navUri = option.amapNavUri,
                            name = destName,
                            lat = result.destination.gcj02Lat,
                            lng = result.destination.gcj02Lng,
                        )
                    },
                )
            }
        }

        // 4. Dual-Anchor Nearby Amenities (4-column equal-width grid, zero truncation)
        item(key = "nearby_section") {
            Spacer(modifier = Modifier.height(4.dp))
            NearbyAmenitiesSection(
                city = city,
                anchorType = nearbyAnchorType,
                destinationPlace = destinationPlace,
                originPlace = originPlace,
                selectedCategory = selectedNearbyCategory,
                isLoading = isNearbyLoading,
                errorMessage = nearbyError,
                nearbyResult = nearbyResult,
                showAll = showAllNearby,
                onSelectAnchor = { target ->
                    nearbyAnchorType = target
                    showAllNearby = false
                    pendingNearbyCategory = null
                    val currentCat = selectedNearbyCategory
                    if (currentCat != null) {
                        if (activeAnchorPlace(target) != null) {
                            fetchNearbyFor(target, currentCat)
                        } else {
                            nearbyResult = null
                            nearbyError = null
                        }
                    } else {
                        nearbyError = null
                    }
                },
                onPickMissingAnchor = { target ->
                    activeLandmarkTarget = when (target) {
                        NearbyAnchorType.DESTINATION -> LandmarkPickerTarget.DESTINATION
                        NearbyAnchorType.CURRENT_LOCATION -> LandmarkPickerTarget.ORIGIN
                    }
                },
                onSelectCategory = { cat ->
                    selectedNearbyCategory = cat
                    nearbyError = null
                    if (activeAnchorPlace(nearbyAnchorType) != null) {
                        pendingNearbyCategory = null
                        fetchNearbyFor(nearbyAnchorType, cat)
                    } else if (nearbyAnchorType == NearbyAnchorType.CURRENT_LOCATION) {
                        handleMissingOriginForNearby(cat)
                    } else {
                        pendingNearbyCategory = NearbyAnchorType.DESTINATION to cat
                        activeLandmarkTarget = LandmarkPickerTarget.DESTINATION
                    }
                },
                onRetry = {
                    val cat = selectedNearbyCategory ?: return@NearbyAmenitiesSection
                    if (activeAnchorPlace(nearbyAnchorType) != null) {
                        fetchNearbyFor(nearbyAnchorType, cat)
                    } else if (nearbyAnchorType == NearbyAnchorType.CURRENT_LOCATION) {
                        handleMissingOriginForNearby(cat)
                    } else {
                        pendingNearbyCategory = NearbyAnchorType.DESTINATION to cat
                        activeLandmarkTarget = LandmarkPickerTarget.DESTINATION
                    }
                },
                onToggleShowAll = { showAllNearby = !showAllNearby },
                onNavigateToFacility = { item ->
                    NativeHelpers.openAmapNavigation(
                        context = context,
                        navUri = item.amapNavUri,
                        name = item.name,
                        lat = item.location.gcj02Lat,
                        lng = item.location.gcj02Lng,
                    )
                },
            )
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    // Shared National City Picker Sheet
    if (showCityPicker) {
        CityPickerSheet(
            currentCity = city,
            onDismiss = { showCityPicker = false },
            onSelectCity = { selected ->
                showCityPicker = false
                val normalized = LocationHelper.ensureCitySuffix(selected)
                if (normalizeCityKey(normalized) != normalizeCityKey(city)) {
                    hasManuallySelectedCity = true
                }
                scope.launch {
                    container.setLastCity(normalized)
                    refreshTrigger += 1
                }
            },
        )
    }

    if (showHolidaySheet) {
        UpcomingHolidaySheet(
            city = city,
            windows = briefing?.upcomingWindows.orEmpty(),
            onSelectDateForParty = { isoDate, label ->
                onInviteForDate(city, isoDate, label)
            },
            onDismiss = { showHolidaySheet = false },
        )
    }

    // Click-to-Search Landmark Dialog (NO typeahead on every keystroke)
    activeLandmarkTarget?.let { target ->
        val cityRecentPlaces = remember(recentPlaces, city) {
            val key = normalizeCityKey(city)
            recentPlaces.filter { it.city.isBlank() || normalizeCityKey(it.city) == key }
        }
        LandmarkSearchDialog(
            city = city,
            title = if (target == LandmarkPickerTarget.ORIGIN) "搜索出发地" else "搜索目的地",
            placeholder = if (target == LandmarkPickerTarget.ORIGIN) {
                "输入地铁站、小区或商圈"
            } else {
                "输入商圈、景点或门店名"
            },
            container = container,
            recentPlaces = cityRecentPlaces,
            onDismiss = {
                activeLandmarkTarget = null
                if (pendingNearbyCategory != null && activeAnchorPlace(nearbyAnchorType) == null) {
                    pendingNearbyCategory = null
                    nearbyError = "请先在${city}内选择具体位置再查询周边"
                }
            },
            onSelect = { candidate ->
                activeLandmarkTarget = null
                applySelectedPlace(target, candidate)
            },
            onOpenMapPicker = {
                activeLandmarkTarget = null
                mapPickerTarget = target
            },
            onUseCurrentLocation = if (target == LandmarkPickerTarget.ORIGIN) {
                {
                    activeLandmarkTarget = null
                    requestOrFetchCurrentLocation(allowSwitchCity = true)
                }
            } else {
                null
            },
        )
    }

    // Landmark search dialog for saving a quick place slot (家 / 公司 / 学校)
    quickPlaceSearchSlot?.let { slot ->
        val cityRecentPlaces = remember(recentPlaces, city) {
            val key = normalizeCityKey(city)
            recentPlaces.filter { it.city.isBlank() || normalizeCityKey(it.city) == key }
        }
        LandmarkSearchDialog(
            city = city,
            title = "设置${slot.label}",
            placeholder = "搜索${slot.label}所在位置或商圈",
            container = container,
            recentPlaces = cityRecentPlaces,
            onDismiss = { quickPlaceSearchSlot = null },
            onSelect = { candidate ->
                quickPlaceSearchSlot = null
                saveQuickPlace(slot, candidate)
            },
            onOpenMapPicker = {
                quickPlaceSearchSlot = null
                quickPlaceMapSlot = slot
            },
            onUseCurrentLocation = null,
        )
    }

    // Visual Map Picker Dialog
    mapPickerTarget?.let { target ->
        val existingPlace = when (target) {
            LandmarkPickerTarget.ORIGIN -> originPlace
            LandmarkPickerTarget.DESTINATION -> destinationPlace
        }
        MapPickerDialog(
            city = city,
            initialLat = existingPlace?.gcj02Lat,
            initialLng = existingPlace?.gcj02Lng,
            title = if (target == LandmarkPickerTarget.ORIGIN) "地图选出发地" else "地图选目的地",
            onDismiss = { mapPickerTarget = null },
            onConfirm = { candidate ->
                mapPickerTarget = null
                applySelectedPlace(target, candidate)
            },
        )
    }

    // Visual Map Picker Dialog for quick place slot
    quickPlaceMapSlot?.let { slot ->
        val existingSaved = pinnedQuickPlaces.firstOrNull { it.slotId == slot.slotId }
        MapPickerDialog(
            city = city,
            initialLat = existingSaved?.gcj02Lat,
            initialLng = existingSaved?.gcj02Lng,
            title = "地图选${slot.label}",
            onDismiss = { quickPlaceMapSlot = null },
            onConfirm = { candidate ->
                quickPlaceMapSlot = null
                saveQuickPlace(slot, candidate)
            },
        )
    }

    // Manage saved quick place dialog
    manageQuickPlaceDialog?.let { (slot, saved) ->
        val dialogShape = RoundedCornerShape(RadiusDialog)
        AlertDialog(
            onDismissRequest = { manageQuickPlaceDialog = null },
            modifier = Modifier.border(1.dp, BorderHairline, dialogShape),
            containerColor = BgSurface,
            shape = dialogShape,
            tonalElevation = 0.dp,
            title = {
                Text(
                    text = "管理「${slot.label}」",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = saved.name,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary,
                    )
                    if (saved.address.isNotBlank()) {
                        Text(
                            text = saved.address,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    SecondaryActionButton(
                        text = "设为目的地",
                        onClick = {
                            manageQuickPlaceDialog = null
                            applySavedQuickPlaceAsDestination(saved)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = Icons.Outlined.LocationOn,
                    )
                    SecondaryActionButton(
                        text = "搜索更换位置",
                        onClick = {
                            manageQuickPlaceDialog = null
                            quickPlaceSearchSlot = slot
                        },
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = Icons.Outlined.Search,
                    )
                    SecondaryActionButton(
                        text = "地图重选位置",
                        onClick = {
                            manageQuickPlaceDialog = null
                            quickPlaceMapSlot = slot
                        },
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = Icons.Outlined.Map,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        manageQuickPlaceDialog = null
                        pinnedQuickPlaces = quickPlacesStore.removePinned(slot.slotId)
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(text = "清除", color = DangerFg)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { manageQuickPlaceDialog = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(text = "完成", color = BrandPrimary)
                }
            },
        )
    }

    // Weather Alert Detail Dialog
    activeAlertDialog?.let { alert ->
        val dialogShape = RoundedCornerShape(RadiusDialog)
        AlertDialog(
            onDismissRequest = { activeAlertDialog = null },
            modifier = Modifier.border(1.dp, BorderHairline, dialogShape),
            containerColor = BgSurface,
            shape = dialogShape,
            tonalElevation = 0.dp,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = DangerFg,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = alert.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = alert.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    val issued = NativeHelpers.formatIsoTimeShort(alert.issuedAt)
                    if (issued.isNotBlank()) {
                        Text(
                            text = "发布时间：$issued",
                            style = MaterialTheme.typography.bodySmall.tabularNums(),
                            color = TextMuted,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { activeAlertDialog = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(text = "知道了", color = BrandPrimary)
                }
            },
        )
    }
}

@Composable
private fun TravelTopBar(
    city: String,
    holidayBadgeText: String?,
    hasUpcomingWindows: Boolean,
    isRefreshing: Boolean,
    onCityClick: () -> Unit,
    onHolidayClick: () -> Unit,
    onRefreshClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val cityShape = RoundedCornerShape(RadiusControl)
        Surface(
            modifier = Modifier
                .defaultMinSize(minHeight = 44.dp)
                .clip(cityShape)
                .clickable(onClick = onCityClick),
            color = BgSurface,
            border = BorderStroke(1.dp, BorderHairline),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            shape = cityShape,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocationOn,
                    contentDescription = null,
                    tint = BrandPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = city,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "切换城市",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            val holidayChipText = when {
                isNoteworthyHolidayBadge(holidayBadgeText) -> holidayBadgeText!!.trim()
                hasUpcomingWindows -> "近14天休假"
                else -> null
            }
            if (holidayChipText != null) {
                val holidayShape = RoundedCornerShape(RadiusTag)
                Surface(
                    shape = holidayShape,
                    color = BgSubtle,
                    border = BorderStroke(1.dp, BorderHairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(holidayShape)
                        .clickable(onClick = onHolidayClick),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "$holidayChipText ▾",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            IconButton(
                onClick = onRefreshClick,
                enabled = !isRefreshing,
                modifier = Modifier.size(44.dp),
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = BrandPrimary,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "刷新天气",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OutingDecisionCard(
    briefing: TravelBriefingResponse?,
    isLoading: Boolean,
    errorMessage: String?,
    freshnessLabel: String?,
    isIndicesExpanded: Boolean,
    onToggleIndices: () -> Unit,
    onAlertClick: (WeatherAlertItem) -> Unit,
    onRetry: () -> Unit,
) {
    PorcelainCard(
        contentPadding = PaddingValues(0.dp),
    ) {
        if (briefing == null && isLoading) {
            WeatherLoadingSkeleton()
            return@PorcelainCard
        }

        if (briefing == null && errorMessage != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
                SecondaryActionButton(
                    text = "重新加载",
                    onClick = onRetry,
                    leadingIcon = Icons.Outlined.Refresh,
                )
            }
            return@PorcelainCard
        }

        if (briefing == null) {
            WeatherLoadingSkeleton()
            return@PorcelainCard
        }

        // Top crimson alert strip ONLY when alerts is non-empty
        val primaryAlert = briefing.alerts.firstOrNull()
        if (primaryAlert != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DangerBg)
                    .clickable { onAlertClick(primaryAlert) }
                    .defaultMinSize(minHeight = 44.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = DangerFg,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (briefing.alerts.size > 1) {
                        "${primaryAlert.title}（共${briefing.alerts.size}条）"
                    } else {
                        primaryAlert.title
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = DangerFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "详情",
                    style = MaterialTheme.typography.labelMedium,
                    color = DangerFg,
                )
            }
        }

        val hasPrecipBars = briefing.minutelyBars.isNotEmpty()
        val hasAnyRain = remember(briefing.minutelyBars) {
            briefing.minutelyBars.any { it.precipMm > 0.0 || it.level > 0 }
        }
        val headlineCandidate = briefing.actionHeadline?.takeIf { candidate ->
            candidate.isNotBlank() && !isDuplicateAlertHeadline(candidate, primaryAlert?.title)
        }
        val summaryCandidate = briefing.minutelySummary?.takeIf { candidate ->
            candidate.isNotBlank() && !isDuplicateAlertHeadline(candidate, primaryAlert?.title)
        }
        val fallbackWeatherText = briefing.current?.let {
            buildString {
                append(it.text)
                if (!it.windScale.isNullOrBlank()) {
                    append(" · 风力${it.windScale}级")
                }
            }
        }
        val conclusion = headlineCandidate
            ?: summaryCandidate
            ?: fallbackWeatherText
            ?: "实时天气暂不可用"
        val showNoRainCheck = hasPrecipBars && !hasAnyRain && !isNoRainSummary(conclusion)
        val showSparkline = hasPrecipBars && hasAnyRain
        val mainSubMeta = remember(briefing.current) {
            buildList {
                briefing.current?.feelsLikeC?.let { add("体感 ${it.roundToInt()}°") }
                briefing.current?.humidityPercent?.let { add("湿度 $it%") }
                briefing.current?.windScale?.takeIf { it.isNotBlank() }?.let { add("${it}级风") }
            }.joinToString(" · ")
        }
        val showsSubMetaOnMain = !showSparkline && !showNoRainCheck && mainSubMeta.isNotBlank()

        // Main compact body
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Left: temperature + AQI pill ONLY when aqi != null (never "空气待定")
            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val tempDisplay = briefing.current?.tempC?.let { "${it.roundToInt()}°" } ?: "--"
                Text(
                    text = tempDisplay,
                    style = MaterialTheme.typography.displayLarge.monoTabularNums(),
                    color = TextPrimary,
                    maxLines = 1,
                )
                briefing.aqi?.let { aqi ->
                    AqiCompactPill(aqi = aqi)
                }
            }

            // Right: deduplicated conclusion + non-duplicate rain line / sparkline / subMeta + subtle cache timestamp
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = conclusion,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                when {
                    showNoRainCheck -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = SafeFg,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "未来 2 小时无雨",
                                style = MaterialTheme.typography.bodySmall,
                                color = SafeFg,
                            )
                        }
                    }
                    showSparkline -> {
                        PrecipitationSparkline(bars = briefing.minutelyBars)
                    }
                    showsSubMetaOnMain -> {
                        Text(
                            text = mainSubMeta,
                            style = MaterialTheme.typography.bodySmall.tabularNums(),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (!freshnessLabel.isNullOrBlank()) {
                    Text(
                        text = freshnessLabel,
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = TextMuted,
                        maxLines = 1,
                    )
                }
            }
        }

        // Real-data outing/packing advice chips (never depends on hardcoded-null aqi)
        ReceiptDashedDivider(modifier = Modifier.padding(horizontal = 14.dp))
        PackingAdviceBar(briefing = briefing)

        // Collapsible single-line footer: living indices & sunset
        val hasFooterData = briefing.indices.isNotEmpty() || !briefing.sunsetTime.isNullOrBlank()
        if (hasFooterData) {
            ReceiptDashedDivider(modifier = Modifier.padding(horizontal = 14.dp))
            val collapsedSummary = buildList {
                briefing.indices.take(2).forEach { idx ->
                    add("${idx.name}${idx.category}")
                }
                briefing.sunsetTime?.takeIf { it.isNotBlank() }?.let {
                    add("日落 $it")
                }
            }.joinToString(" · ")

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
                    .clickable(onClick = onToggleIndices)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = collapsedSummary,
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (isIndicesExpanded) "收起" else "更多指数",
                        style = MaterialTheme.typography.labelMedium,
                        color = BrandPrimary,
                    )
                    Icon(
                        imageVector = if (isIndicesExpanded) {
                            Icons.Outlined.KeyboardArrowUp
                        } else {
                            Icons.Outlined.KeyboardArrowDown
                        },
                        contentDescription = null,
                        tint = BrandPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            AnimatedVisibility(
                visible = isIndicesExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                ExpandedIndicesPanel(
                    indices = briefing.indices,
                    showExtraMetrics = !showsSubMetaOnMain,
                    feelsLikeC = briefing.current?.feelsLikeC,
                    humidityPercent = briefing.current?.humidityPercent,
                    windDir = briefing.current?.windDir,
                    windScale = briefing.current?.windScale,
                )
            }
        }
    }
}

@Composable
private fun WeatherLoadingSkeleton() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 104.dp)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 64.dp, height = 40.dp)
                .clip(RoundedCornerShape(RadiusControl))
                .background(BgSubtle),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(16.dp)
                    .clip(RoundedCornerShape(RadiusTag))
                    .background(BgSubtle),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.45f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(RadiusTag))
                    .background(BgSubtle),
            )
        }
    }
}

@Composable
private fun AqiCompactPill(aqi: AirQualitySummary) {
    val ext = GatherPointThemeTokens.extendedColors
    val (bg, fg, borderColor) = when {
        aqi.aqi <= 50 -> Triple(SafeBg, SafeFg, SafeFg.copy(alpha = 0.25f))
        aqi.aqi <= 100 -> Triple(BgSubtle, TextSecondary, BorderHairline)
        aqi.aqi <= 150 -> Triple(ext.warnBg, ext.warnFg, ext.warnFg.copy(alpha = 0.25f))
        else -> Triple(DangerBg, DangerFg, DangerFg.copy(alpha = 0.25f))
    }
    val shape = RoundedCornerShape(RadiusTag)
    Row(
        modifier = Modifier
            .background(color = bg, shape = shape)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Air,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = "${aqi.category} ${aqi.aqi}",
            style = MaterialTheme.typography.labelMedium.tabularNums(),
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun PrecipitationSparkline(bars: List<MinutelyPrecipBar>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val sample = remember(bars) { bars.take(25) }
        val maxPrecip = remember(sample) {
            max(0.5, sample.maxOfOrNull { it.precipMm } ?: 0.5)
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp),
        ) {
            val count = sample.size
            if (count == 0) return@Canvas
            val gap = 2.dp.toPx()
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
            val baseLineY = size.height

            sample.forEachIndexed { index, bar ->
                val x = index * (barWidth + gap)
                val normalized = (bar.precipMm / maxPrecip).toFloat().coerceIn(0f, 1f)
                val barHeight = when {
                    bar.precipMm <= 0.0 && bar.level == 0 -> 2.dp.toPx()
                    else -> max(6.dp.toPx(), normalized * (size.height - 2.dp.toPx()))
                }
                val color = when {
                    bar.precipMm <= 0.0 && bar.level == 0 -> BgSubtle
                    bar.level >= 3 || bar.precipMm >= 2.5 -> Color(0xFF1D4ED8)
                    bar.level == 2 || bar.precipMm >= 0.5 -> Color(0xFF3B82F6)
                    else -> Color(0xFF93C5FD)
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, baseLineY - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "现在",
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = TextMuted,
            )
            Text(
                text = "1小时后",
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = TextMuted,
            )
            Text(
                text = "2小时后",
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = TextMuted,
            )
        }
    }
}

@Composable
private fun ExpandedIndicesPanel(
    indices: List<LifeIndexItem>,
    showExtraMetrics: Boolean,
    feelsLikeC: Double?,
    humidityPercent: Int?,
    windDir: String?,
    windScale: String?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BgSubtle.copy(alpha = 0.55f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showExtraMetrics) {
            val metrics = buildList {
                feelsLikeC?.let { add("体感 ${it.roundToInt()}°") }
                humidityPercent?.let { add("湿度 $it%") }
                if (!windDir.isNullOrBlank() || !windScale.isNullOrBlank()) {
                    add("${windDir.orEmpty()}${windScale?.let { "${it}级" }.orEmpty()}")
                }
            }
            if (metrics.isNotEmpty()) {
                Text(
                    text = metrics.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = TextSecondary,
                )
            }
        }
        indices.forEach { item ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    modifier = Modifier.width(68.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.category,
                        style = MaterialTheme.typography.labelMedium,
                        color = BrandPrimary,
                    )
                    if (!item.text.isNullOrBlank()) {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InvitePartyPillButton(
    hasDestination: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(RadiusControl)
    Surface(
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        color = HeroAccent,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        shape = shape,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = if (hasDestination) "约人去这" else "发起多人聚会",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
            Icon(
                imageVector = Icons.Outlined.ArrowForward,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun CommuteInputCard(
    currentCity: String,
    originPlace: GeoCandidate?,
    destinationPlace: GeoCandidate?,
    pinnedPlaces: List<SavedQuickPlace>,
    isComparing: Boolean,
    isLocating: Boolean,
    locationFailed: Boolean,
    onPickOrigin: () -> Unit,
    onPickDestination: () -> Unit,
    onLocateOrigin: () -> Unit,
    onMapPickDestination: () -> Unit,
    onQuickPlaceClick: (QuickPlaceSlot, SavedQuickPlace?) -> Unit,
    onQuickPlaceManage: (QuickPlaceSlot, SavedQuickPlace) -> Unit,
    onSwap: () -> Unit,
    onCompare: () -> Unit,
) {
    val canSwap = originPlace != null || destinationPlace != null

    PorcelainCard(
        contentPadding = PaddingValues(14.dp),
    ) {
        // Equal 3-column quick destination shortcuts: 家 / 公司 / 学校
        QuickPlacesBar(
            currentCity = currentCity,
            pinnedPlaces = pinnedPlaces,
            onQuickPlaceClick = onQuickPlaceClick,
            onQuickPlaceManage = onQuickPlaceManage,
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Compact Didi/Amap-style 2-row route card with fixed swap button on right
        val routeCardShape = RoundedCornerShape(RadiusCard)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(routeCardShape)
                .background(BgCanvas)
                .border(1.dp, BorderHairline, routeCardShape)
                .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
            ) {
                RouteEndpointRow(
                    dotColor = SafeFg,
                    value = originPlace?.name,
                    placeholder = when {
                        isLocating -> "正在定位…"
                        else -> "输入出发地/商圈"
                    },
                    placeholderTint = if (locationFailed && !isLocating) WarnFg else TextMuted,
                    onRowClick = onPickOrigin,
                    trailingIcon = Icons.Outlined.MyLocation,
                    trailingLabel = if (isLocating) "定位中" else "定位",
                    trailingLoading = isLocating,
                    trailingContentDescription = "定位当前位置",
                    onTrailingClick = onLocateOrigin,
                )
                ReceiptDashedDivider(
                    modifier = Modifier.padding(start = 22.dp, end = 8.dp),
                )
                RouteEndpointRow(
                    dotColor = BrandPrimary,
                    value = destinationPlace?.name,
                    placeholder = "输入目的地/商圈",
                    placeholderTint = TextMuted,
                    onRowClick = onPickDestination,
                    trailingIcon = Icons.Outlined.Map,
                    trailingLabel = "地图选",
                    trailingLoading = false,
                    trailingContentDescription = "地图选目的地",
                    onTrailingClick = onMapPickDestination,
                )
            }

            // Always reserved fixed slot so layout never jumps
            val swapShape = RoundedCornerShape(RadiusControl)
            IconButton(
                onClick = onSwap,
                enabled = canSwap,
                modifier = Modifier
                    .size(40.dp)
                    .clip(swapShape)
                    .background(if (canSwap) BgSurface else Color.Transparent)
                    .let { base ->
                        if (canSwap) base.border(1.dp, BorderHairline, swapShape) else base
                    },
            ) {
                Icon(
                    imageVector = Icons.Outlined.SwapVert,
                    contentDescription = "互换起终点",
                    tint = if (canSwap) TextSecondary else TextMuted.copy(alpha = 0.45f),
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        PrimaryActionButton(
            text = if (isComparing) "正在查路线…" else "查路线与估价",
            onClick = onCompare,
            enabled = originPlace != null && destinationPlace != null && !isComparing,
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = if (isComparing) null else Icons.Outlined.Search,
        )
    }
}

@Composable
private fun RouteEndpointRow(
    dotColor: Color,
    value: String?,
    placeholder: String,
    placeholderTint: Color,
    onRowClick: () -> Unit,
    trailingIcon: ImageVector,
    trailingLabel: String,
    trailingLoading: Boolean,
    trailingContentDescription: String,
    onTrailingClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 42.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 42.dp)
                .clip(RoundedCornerShape(RadiusControl))
                .clickable(onClick = onRowClick)
                .padding(vertical = 8.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = value ?: placeholder,
                style = if (value != null) {
                    MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                } else {
                    MaterialTheme.typography.bodyMedium
                },
                color = if (value != null) TextPrimary else placeholderTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (value == null) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = "点击输入搜索",
                    tint = TextMuted.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        val trailingShape = RoundedCornerShape(RadiusControl)
        Surface(
            modifier = Modifier
                .defaultMinSize(minHeight = 32.dp)
                .clip(trailingShape)
                .clickable(enabled = !trailingLoading, onClick = onTrailingClick),
            color = BgSurface,
            border = BorderStroke(1.dp, BorderHairline),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            shape = trailingShape,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (trailingLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 1.8.dp,
                        color = InkPrimary,
                    )
                } else {
                    Icon(
                        imageVector = trailingIcon,
                        contentDescription = trailingContentDescription,
                        tint = TextPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = trailingLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickPlacesBar(
    currentCity: String,
    pinnedPlaces: List<SavedQuickPlace>,
    onQuickPlaceClick: (QuickPlaceSlot, SavedQuickPlace?) -> Unit,
    onQuickPlaceManage: (QuickPlaceSlot, SavedQuickPlace) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "常用目的地",
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val currentCityKey = normalizeCityKey(currentCity)
            QUICK_PLACE_SLOTS.forEach { slot ->
                val saved = pinnedPlaces.firstOrNull { it.slotId == slot.slotId }
                val slotIcon = when (slot.slotId) {
                    QUICK_SLOT_HOME -> Icons.Outlined.Home
                    QUICK_SLOT_WORK -> Icons.Outlined.Work
                    QUICK_SLOT_SCHOOL -> Icons.Outlined.School
                    else -> Icons.Outlined.LocationOn
                }
                val isOtherCity = saved != null &&
                    saved.city.isNotBlank() &&
                    normalizeCityKey(saved.city) != currentCityKey
                val labelText = when {
                    saved == null -> "设${slot.label}"
                    isOtherCity -> "${slot.label}(${normalizeCityKey(saved.city)})"
                    else -> "${slot.label}·${compactQuickPlaceName(saved.name, currentCity)}"
                }
                val slotShape = RoundedCornerShape(RadiusControl)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(slotShape)
                        .combinedClickable(
                            onClick = { onQuickPlaceClick(slot, saved) },
                            onLongClick = {
                                if (saved != null) onQuickPlaceManage(slot, saved)
                            },
                        ),
                    shape = slotShape,
                    color = BgCanvas,
                    border = BorderStroke(1.dp, BorderHairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    ) {
                        Icon(
                            imageVector = slotIcon,
                            contentDescription = null,
                            tint = when {
                                saved == null || isOtherCity -> TextMuted
                                else -> TextSecondary
                            },
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = labelText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (saved != null && !isOtherCity) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Medium
                                },
                            ),
                            color = when {
                                saved == null || isOtherCity -> TextMuted
                                else -> TextPrimary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendedCommuteCard(
    option: TravelCommuteOption,
    onNavigate: () -> Unit,
) {
    PorcelainCard(
        selected = true,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                val iconBoxShape = RoundedCornerShape(RadiusControl)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(iconBoxShape)
                        .background(BrandTint)
                        .border(1.dp, BrandPrimary.copy(alpha = 0.25f), iconBoxShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = commuteModeIcon(option.mode),
                        contentDescription = null,
                        tint = BrandPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                WarmPill(text = "推荐", tone = WarmPillTone.Brand)
            }

            Column(horizontalAlignment = Alignment.End) {
                val durationLabel = formatDuration(option.durationMinutes)
                Text(
                    text = durationLabel,
                    style = MaterialTheme.typography.titleMedium.metricNums(durationLabel),
                    color = BrandPrimary,
                )
                cleanCostDisplay(option.costDisplay)?.let { cost ->
                    Text(
                        text = cost,
                        style = MaterialTheme.typography.bodySmall.metricNums(cost),
                        color = TextSecondary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = option.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        val detailChips = buildList {
            if (option.lineNames.isNotEmpty()) {
                add(option.lineNames.take(2).joinToString(" → "))
            }
            if (!option.firstTrain.isNullOrBlank() && !option.lastTrain.isNullOrBlank()) {
                add("首末班 ${option.firstTrain}-${option.lastTrain}")
            }
            option.trafficStatus?.takeIf { it.isNotBlank() }?.let { add(it) }
            option.transferCount?.let { count ->
                add(if (count == 0) "直达免换乘" else "换乘${count}次")
            }
            add(formatDistance(option.distanceMeters))
        }

        if (detailChips.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = detailChips.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (!option.recommendedReason.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = option.recommendedReason,
                style = MaterialTheme.typography.bodySmall,
                color = SafeFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        PrimaryActionButton(
            text = "高德导航",
            onClick = onNavigate,
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = Icons.Outlined.Navigation,
        )
    }
}

@Composable
private fun CompactAlternativeRow(
    option: TravelCommuteOption,
    onNavigate: () -> Unit,
) {
    PorcelainCard(
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val iconBoxShape = RoundedCornerShape(RadiusControl)
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(iconBoxShape)
                    .background(BgSubtle)
                    .border(1.dp, BorderHairline, iconBoxShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = commuteModeIcon(option.mode),
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary,
                        maxLines = 1,
                    )
                    val durationLabel = formatDuration(option.durationMinutes)
                    Text(
                        text = durationLabel,
                        style = MaterialTheme.typography.bodyMedium.metricNums(durationLabel),
                        color = TextPrimary,
                    )
                    cleanCostDisplay(option.costDisplay)?.let { cost ->
                        Text(
                            text = cost,
                            style = MaterialTheme.typography.bodySmall.metricNums(cost),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text = option.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val navShape = RoundedCornerShape(RadiusControl)
            Surface(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                    .clip(navShape)
                    .clickable(onClick = onNavigate),
                color = BgSurface,
                border = BorderStroke(1.dp, BorderHairline),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                shape = navShape,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "导航",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun NearbyAmenitiesSection(
    city: String,
    anchorType: NearbyAnchorType,
    destinationPlace: GeoCandidate?,
    originPlace: GeoCandidate?,
    selectedCategory: NearbyCategory?,
    isLoading: Boolean,
    errorMessage: String?,
    nearbyResult: TravelNearbyResponse?,
    showAll: Boolean,
    onSelectAnchor: (NearbyAnchorType) -> Unit,
    onPickMissingAnchor: (NearbyAnchorType) -> Unit,
    onSelectCategory: (NearbyCategory) -> Unit,
    onRetry: () -> Unit,
    onToggleShowAll: () -> Unit,
    onNavigateToFacility: (NearbyFacilityItem) -> Unit,
) {
    val hasDestination = destinationPlace != null
    val effectiveAnchor = if (hasDestination) anchorType else NearbyAnchorType.CURRENT_LOCATION
    val activePlace = when (effectiveAnchor) {
        NearbyAnchorType.DESTINATION -> destinationPlace
        NearbyAnchorType.CURRENT_LOCATION -> originPlace
    }
    val anchorLabel = remember(activePlace, city, effectiveAnchor) {
        readableNearbyAnchorLabel(activePlace, city, effectiveAnchor)
    }

    PorcelainCard(
        contentPadding = PaddingValues(14.dp),
    ) {
        // Title row: only show anchor switch when a destination is actually chosen
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "周边便民",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            if (hasDestination) {
                GpSegmentedSwitch(
                    options = listOf("出发地附近", "目的地附近"),
                    selectedIndex = if (effectiveAnchor == NearbyAnchorType.CURRENT_LOCATION) 0 else 1,
                    onSelect = { idx ->
                        onSelectAnchor(
                            if (idx == 0) NearbyAnchorType.CURRENT_LOCATION else NearbyAnchorType.DESTINATION,
                        )
                    },
                    compact = true,
                )
            }
        }

        if (anchorLabel.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (effectiveAnchor == NearbyAnchorType.DESTINATION) {
                        Icons.Outlined.LocationOn
                    } else {
                        Icons.Outlined.MyLocation
                    },
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = anchorLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 4-column equal-width grid — never scrolls or clips "公厕"
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NEARBY_CATEGORIES.forEach { meta ->
                val isSelected = selectedCategory == meta.category
                val tileShape = RoundedCornerShape(RadiusControl)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 56.dp)
                        .clip(tileShape)
                        .clickable { onSelectCategory(meta.category) },
                    color = if (isSelected) InkPrimary else BgSurface,
                    shape = tileShape,
                    border = BorderStroke(1.dp, if (isSelected) InkPrimary else BorderHairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    ) {
                        Icon(
                            imageVector = meta.icon,
                            contentDescription = null,
                            tint = if (isSelected) Color.White else TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = meta.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (isSelected) Color.White else TextPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        when {
            isLoading -> {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = BrandPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "正在查找最近点位…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
            }
            errorMessage != null -> {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = DangerFg,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = if (activePlace == null) {
                            { onPickMissingAnchor(anchorType) }
                        } else {
                            onRetry
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                    ) {
                        Text(
                            text = if (activePlace == null) "去选位置" else "重试",
                            color = BrandPrimary,
                        )
                    }
                }
            }
            activePlace != null && nearbyResult != null && nearbyResult.items.isEmpty() -> {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "附近 1.5 公里内暂未找到相关点位",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
            activePlace != null && nearbyResult != null -> {
                Spacer(modifier = Modifier.height(12.dp))
                val itemsToShow = if (showAll) {
                    nearbyResult.items.take(5)
                } else {
                    nearbyResult.items.take(3)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsToShow.forEachIndexed { idx, item ->
                        if (idx > 0) {
                            ReceiptDashedDivider()
                        }
                        NearbyFacilityRow(
                            item = item,
                            onNavigate = { onNavigateToFacility(item) },
                        )
                    }
                    if (nearbyResult.items.size > 3) {
                        TextButton(
                            onClick = onToggleShowAll,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .defaultMinSize(minHeight = 40.dp),
                        ) {
                            Text(
                                text = if (showAll) {
                                    "收起其余结果"
                                } else {
                                    "查看另外 ${nearbyResult.items.size - 3} 处"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = BrandPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NearbyFacilityRow(
    item: NearbyFacilityItem,
    onNavigate: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "${formatDistance(item.distanceMeters)} · 步行 ${max(1, (item.walkSeconds / 60f).roundToInt())} 分钟",
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = BrandPrimary,
                )
                if (!item.parkingSpacesDisplay.isNullOrBlank()) {
                    WarmPill(
                        text = item.parkingSpacesDisplay,
                        tone = WarmPillTone.Safe,
                    )
                }
            }
            val openTime = item.opentimeDisplay.trim()
            if (openTime.isNotEmpty() && !openTime.contains("建议致电确认")) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = openTime,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        val navShape = RoundedCornerShape(RadiusControl)
        Surface(
            modifier = Modifier
                .defaultMinSize(minWidth = 52.dp, minHeight = 40.dp)
                .clip(navShape)
                .clickable(onClick = onNavigate),
            color = BgSurface,
            border = BorderStroke(1.dp, BorderHairline),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            shape = navShape,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Navigation,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "导航",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                )
            }
        }
    }
}

@Composable
private fun InlineNoticeCard(
    text: String,
    tone: WarmPillTone,
) {
    val ext = GatherPointThemeTokens.extendedColors
    val (bg, fg, borderColor) = when (tone) {
        WarmPillTone.Danger -> Triple(DangerBg, DangerFg, DangerFg.copy(alpha = 0.25f))
        WarmPillTone.Warn -> Triple(ext.warnBg, ext.warnFg, ext.warnFg.copy(alpha = 0.25f))
        WarmPillTone.Safe -> Triple(SafeBg, SafeFg, SafeFg.copy(alpha = 0.25f))
        else -> Triple(BgSubtle, TextSecondary, BorderHairline)
    }
    val shape = RoundedCornerShape(RadiusControl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = fg,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LandmarkSearchDialog(
    city: String,
    title: String,
    placeholder: String,
    container: AppContainer,
    recentPlaces: List<SavedQuickPlace> = emptyList(),
    onDismiss: () -> Unit,
    onSelect: (GeoCandidate) -> Unit,
    onOpenMapPicker: () -> Unit,
    onUseCurrentLocation: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var keyword by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var candidates by remember { mutableStateOf<List<GeoCandidate>>(emptyList()) }
    val hotKeywords = remember(city) { hotKeywordsForCity(city) }
    val focusRequester = remember { FocusRequester() }
    var isInputFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(100)
        runCatching { focusRequester.requestFocus() }
    }

    fun executeSearch(explicitKeyword: String = keyword) {
        val kw = explicitKeyword.trim()
        if (kw.isEmpty()) return
        keyword = kw
        scope.launch {
            isSearching = true
            hasSearched = true
            errorMessage = null
            try {
                val deviceId = container.getOrEnsureDeviceId()
                val resp = container.api.searchGeoLandmarks(
                    request = GeoSearchRequest(city = city, keyword = kw),
                    deviceId = deviceId,
                )
                candidates = resp.candidates
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                candidates = emptyList()
                errorMessage = readableTravelError(err, "地点搜索暂不可用，请重试")
            } finally {
                isSearching = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .heightIn(max = 520.dp),
            shape = RoundedCornerShape(RadiusDialog),
            color = BgSurface,
            border = BorderStroke(1.dp, BorderHairline),
            shadowElevation = 2.dp,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "$title · $city",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "关闭",
                            tint = TextSecondary,
                        )
                    }
                }

                // Explicit click-to-search (ZERO typeahead requests on every keystroke)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val inputShape = RoundedCornerShape(RadiusControl)
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(inputShape),
                        shape = inputShape,
                        color = BgSubtle,
                        border = if (isInputFocused) {
                            BorderStroke(1.5.dp, BrandPrimary)
                        } else {
                            BorderStroke(1.dp, BorderHairline)
                        },
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = if (isInputFocused) BrandPrimary else TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (keyword.isEmpty()) {
                                    Text(
                                        text = placeholder,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                BasicTextField(
                                    value = keyword,
                                    onValueChange = { next ->
                                        keyword = next
                                        if (next.isBlank()) {
                                            hasSearched = false
                                            errorMessage = null
                                            candidates = emptyList()
                                        }
                                    },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                                    cursorBrush = SolidColor(BrandPrimary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { executeSearch() }),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester)
                                        .onFocusChanged { isInputFocused = it.isFocused },
                                )
                            }
                            if (keyword.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        keyword = ""
                                        hasSearched = false
                                        errorMessage = null
                                        candidates = emptyList()
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "清除",
                                        tint = TextMuted,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                    PrimaryActionButton(
                        text = "搜索",
                        enabled = keyword.trim().isNotEmpty() && !isSearching,
                        onClick = { executeSearch() },
                    )
                }

                // Subtle inline shortcuts inside the search modal
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onUseCurrentLocation != null) {
                        GpChoiceChip(
                            text = "用当前定位",
                            selected = false,
                            leadingIcon = Icons.Outlined.MyLocation,
                            onClick = onUseCurrentLocation,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    GpChoiceChip(
                        text = "地图选点",
                        selected = false,
                        leadingIcon = Icons.Outlined.Map,
                        onClick = onOpenMapPicker,
                        modifier = Modifier.weight(1f),
                    )
                }

                when {
                    isSearching -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = BrandPrimary,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "正在搜索地点…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                    errorMessage != null -> {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = DangerFg,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                    hasSearched && candidates.isEmpty() -> {
                        Text(
                            text = "未找到匹配地点，换个关键词试试",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                    candidates.isNotEmpty() -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                        ) {
                            items(
                                items = candidates,
                                key = { "${it.poiId ?: it.name}_${it.gcj02Lat}_${it.gcj02Lng}" },
                            ) { candidate ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 52.dp)
                                        .clip(RoundedCornerShape(RadiusControl))
                                        .clickable { onSelect(candidate) }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = candidate.name,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = listOf(candidate.district, candidate.address)
                                        .filter { it.isNotBlank() }
                                        .distinct()
                                        .joinToString(" · ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                ReceiptDashedDivider()
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (recentPlaces.isNotEmpty()) {
                                item(key = "recent_header") {
                                    Text(
                                        text = "最近搜索",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextSecondary,
                                    )
                                }
                                items(
                                    items = recentPlaces,
                                    key = { "recent_${it.city}_${it.name}_${it.gcj02Lat}_${it.gcj02Lng}" },
                                ) { recent ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 46.dp)
                                            .clip(RoundedCornerShape(RadiusControl))
                                            .clickable { onSelect(recent.toGeoCandidate()) }
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.History,
                                            contentDescription = null,
                                            tint = TextMuted,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = recent.name,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontWeight = FontWeight.Medium,
                                                ),
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (recent.address.isNotBlank()) {
                                                Text(
                                                    text = recent.address,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "hot_keywords") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "热门商圈",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextSecondary,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        hotKeywords.forEach { kw ->
                                            GpChoiceChip(
                                                text = kw,
                                                selected = false,
                                                onClick = { executeSearch(kw) },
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
    }
}

private fun androidx.compose.ui.text.TextStyle.metricNums(text: String): androidx.compose.ui.text.TextStyle {
    val hasCjk = text.any { it.code > 0x7F && it != '°' && it != '¥' && it != '·' && it != '—' }
    return if (hasCjk) tabularNums() else monoTabularNums()
}

private fun commuteModeIcon(mode: CommuteMode): ImageVector = when (mode) {
    CommuteMode.TRANSIT -> Icons.Outlined.DirectionsTransit
    CommuteMode.TAXI -> Icons.Outlined.LocalTaxi
    CommuteMode.DRIVING -> Icons.Outlined.DirectionsCar
    CommuteMode.BICYCLING -> Icons.Outlined.DirectionsBike
    CommuteMode.EBIKE -> Icons.Outlined.ElectricBike
    CommuteMode.WALKING -> Icons.Outlined.DirectionsWalk
}

private fun formatDuration(minutes: Int): String {
    if (minutes < 60) return "${max(1, minutes)} 分钟"
    val hours = minutes / 60
    val rem = minutes % 60
    return if (rem == 0) "${hours} 小时" else "${hours} 小时 ${rem} 分"
}

private fun formatDistance(meters: Int): String {
    return if (meters < 1000) {
        "${meters}m"
    } else {
        String.format(Locale.US, "%.1fkm", meters / 1000f)
    }
}

private fun formatCoordKey(value: Double): String = String.format(Locale.US, "%.4f", value)

internal fun hotKeywordsForCity(city: String): List<String> {
    return when (normalizeCityKey(city)) {
        "杭州" -> listOf("湖滨银泰", "武林广场", "城西银泰", "滨江天街")
        "上海" -> listOf("人民广场", "陆家嘴", "静安寺", "徐家汇")
        "北京" -> listOf("三里屯", "国贸", "中关村", "西单")
        else -> listOf("市中心", "万达广场", "火车站", "地铁站")
    }
}

private fun normalizeCityKey(raw: String): String {
    return raw.trim()
        .removeSuffix("特别行政区")
        .removeSuffix("市")
        .removeSuffix("省")
        .trim()
}

private fun isNoteworthyHolidayBadge(text: String?): Boolean {
    val trimmed = text?.trim().orEmpty()
    if (trimmed.isEmpty()) return false
    return !trimmed.contains("正常上班") && !trimmed.contains("常规工作日")
}

private fun cleanCostDisplay(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.contains("待定") || trimmed.contains("未知")) return null
    return trimmed
}

private fun compactQuickPlaceName(name: String, currentCity: String): String {
    val trimmed = name.trim()
    val cityFull = currentCity.trim()
    val cityShort = normalizeCityKey(currentCity)
    return when {
        cityFull.isNotEmpty() && trimmed.startsWith(cityFull) && trimmed.length > cityFull.length ->
            trimmed.removePrefix(cityFull).trim()
        cityShort.isNotEmpty() && trimmed.startsWith(cityShort) && trimmed.length > cityShort.length ->
            trimmed.removePrefix(cityShort).trim()
        else -> trimmed
    }.ifEmpty { trimmed }
}

private fun readableNearbyAnchorLabel(
    place: GeoCandidate?,
    city: String,
    anchorType: NearbyAnchorType,
): String {
    if (place == null) return ""
    val name = place.name.trim()
    if (anchorType == NearbyAnchorType.DESTINATION && name.isNotEmpty()) {
        return "${name}附近"
    }
    if (name.isNotEmpty() && name != "当前位置") {
        return "${name}附近"
    }
    val district = place.district.trim()
    val cityKey = normalizeCityKey(city)
    if (district.isNotEmpty() && normalizeCityKey(district) != cityKey) {
        return "${district}附近"
    }
    return if (cityKey.isNotEmpty()) "${cityKey}已定位点附近" else "已定位点附近"
}

private fun isNoRainSummary(text: String): Boolean {
    return text.contains("无降水") || text.contains("无雨")
}

private fun isDuplicateAlertHeadline(headline: String, alertTitle: String?): Boolean {
    if (alertTitle.isNullOrBlank()) return false
    val normHeadline = headline.replace(Regex("[\\s，。；、！!.,;()（）]"), "")
    val normAlert = alertTitle.replace(Regex("[\\s，。；、！!.,;()（）]"), "")
    if (normHeadline.isEmpty() || normAlert.isEmpty()) return false
    return normHeadline == normAlert ||
        normHeadline.contains(normAlert) ||
        normAlert.contains(normHeadline)
}

private fun readableTravelError(err: Throwable, fallback: String): String {
    return when (err) {
        is SocketTimeoutException -> "请求超时，请检查网络后重试"
        is UnknownHostException, is ConnectException -> "暂无法连接网络，请稍后重试"
        is HttpException -> when (err.code()) {
            429 -> "操作太频繁，请稍后再试"
            in 500..599 -> "服务暂时繁忙，请稍后重试"
            else -> fallback
        }
        else -> fallback
    }
}

private fun decodeBriefingOrNull(entity: TravelBriefingCacheEntity): TravelBriefingResponse? {
    return runCatching {
        GatherPointJson.decodeFromString<TravelBriefingResponse>(entity.payloadJson)
    }.getOrNull()
}

private fun formatHourMinute(iso: String?): String {
    val raw = iso?.trim().orEmpty()
    if (raw.isEmpty()) return ""
    val zone = ZoneId.systemDefault()
    return runCatching {
        OffsetDateTime.parse(raw).atZoneSameInstant(zone).format(HOUR_MINUTE_FORMATTER)
    }.recoverCatching {
        Instant.parse(raw).atZone(zone).format(HOUR_MINUTE_FORMATTER)
    }.recoverCatching {
        LocalDateTime.parse(raw).format(HOUR_MINUTE_FORMATTER)
    }.getOrDefault("")
}

private fun formatCommuteDegradation(codes: List<DegradationCode>): String? {
    return when {
        DegradationCode.AMAP_QUOTA_CIRCUIT_OPEN in codes -> "部分出行方式暂不可用，已展示其余方案"
        DegradationCode.AMAP_TRANSIT_UNAVAILABLE in codes -> "公交线路暂不可用，已展示其他出行方式"
        DegradationCode.AMAP_BICYCLING_UNAVAILABLE in codes -> "骑行路线暂不可用，已展示其他出行方式"
        else -> null
    }
}
