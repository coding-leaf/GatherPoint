package com.gatherpoint.mvp.feature.travel

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.database.TravelBriefingCacheEntity
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.network.DegradationCode
import com.gatherpoint.mvp.core.network.Gcj02Point
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.NearbyAnchorType
import com.gatherpoint.mvp.core.network.NearbyCategory
import com.gatherpoint.mvp.core.network.TravelBriefingResponse
import com.gatherpoint.mvp.core.network.TravelCommuteRequest
import com.gatherpoint.mvp.core.network.TravelCommuteResponse
import com.gatherpoint.mvp.core.network.TravelNearbyRequest
import com.gatherpoint.mvp.core.network.TravelNearbyResponse
import com.gatherpoint.mvp.core.network.WeatherAlertItem
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.CityPickerSheet
import com.gatherpoint.mvp.core.ui.MapPickerDialog
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.QUICK_SLOT_RECENT
import com.gatherpoint.mvp.core.ui.QuickPlaceSlot
import com.gatherpoint.mvp.core.ui.QuickPlacesStore
import com.gatherpoint.mvp.core.ui.SavedQuickPlace
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.toSavedQuickPlace
import com.gatherpoint.mvp.core.widget.GatherPointWidgetState
import com.gatherpoint.mvp.core.widget.buildWidgetSnapshotState
import com.gatherpoint.mvp.core.widget.refreshGatherPointWidgets
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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

private val HOUR_MINUTE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private enum class LandmarkPickerTarget {
    ORIGIN,
    DESTINATION,
}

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
    var pinnedQuickPlaces by remember(quickPlacesStore) { mutableStateOf(quickPlacesStore.loadPinnedPlaces()) }
    var recentPlaces by remember(quickPlacesStore) { mutableStateOf(quickPlacesStore.loadRecentPlaces()) }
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

    fun activeAnchorPlace(anchorType: NearbyAnchorType): GeoCandidate? = when (anchorType) {
        NearbyAnchorType.DESTINATION -> destinationPlace
        NearbyAnchorType.CURRENT_LOCATION -> originPlace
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
            isNearbyLoading = true; nearbyError = null; showAllNearby = false
            try {
                val deviceId = container.getOrEnsureDeviceId()
                val resp = container.api.searchNearbyFacilities(
                    request = TravelNearbyRequest(city, anchorType, Gcj02Point(anchor.gcj02Lat, anchor.gcj02Lng), anchor.name, category, radiusMeters = 1500, limit = 5),
                    deviceId = deviceId,
                )
                nearbySessionCache[key] = resp
                if (selectedNearbyCategory == category && nearbyAnchorType == anchorType) nearbyResult = resp
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                if (selectedNearbyCategory == category && nearbyAnchorType == anchorType) {
                    nearbyError = readableTravelError(err, "周边查询暂不可用，请重试")
                }
            } finally {
                if (selectedNearbyCategory == category && nearbyAnchorType == anchorType) isNearbyLoading = false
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
            isCommuteLoading = true; commuteError = null
            try {
                val deviceId = container.getOrEnsureDeviceId()
                commuteResult = container.api.compareCommuteOptions(
                    deviceId = deviceId,
                    request = TravelCommuteRequest(city, Gcj02Point(origin.gcj02Lat, origin.gcj02Lng), origin.name, Gcj02Point(dest.gcj02Lat, dest.gcj02Lng), dest.name),
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                commuteError = readableTravelError(err, "暂时无法计算路线与估价，请稍后重试")
            } finally {
                isCommuteLoading = false
            }
        }
    }

    fun clearCityScopedSelections(keepOrigin: Boolean) {
        if (!keepOrigin) {
            originPlace = null
            nearbyAnchorType = NearbyAnchorType.CURRENT_LOCATION
        }
        destinationPlace = null; commuteResult = null; commuteError = null
        selectedNearbyCategory = null; pendingNearbyCategory = null
        nearbyResult = null; nearbyError = null; showAllNearby = false
    }

    // Reset city-scoped selections when switching cities manually
    var previousCity by remember { mutableStateOf(city) }
    LaunchedEffect(city) {
        if (previousCity != city) {
            previousCity = city
            clearCityScopedSelections(keepOrigin = skipNextCityReset)
            if (skipNextCityReset) skipNextCityReset = false
        }
    }

    suspend fun fetchAndApplyCurrentLocation(allowSwitchCity: Boolean) {
        isLocating = true
        val fetched = LocationHelper.fetchCurrentLocation(context = context, fallbackCity = city)
        isLocating = false
        val lat = fetched.gcj02Lat
        val lng = fetched.gcj02Lng
        if (fetched.isFromRealLocation && lat != null && lng != null) {
            locationFailed = false
            val detectedCity = fetched.detectedCity?.takeIf { it.isNotBlank() }?.let(LocationHelper::ensureCitySuffix)
            if (detectedCity != null) lastGpsCity = detectedCity
            val resolvedOrigin = GeoCandidate(null, fetched.displayName.ifBlank { "当前位置" }, detectedCity ?: city, detectedCity.orEmpty(), lat, lng)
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
            if (allowSwitchCity) hasManuallySelectedCity = false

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
            scope.launch { fetchAndApplyCurrentLocation(allowSwitchCity = pendingLocateAllowSwitchCity) }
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
            scope.launch { fetchAndApplyCurrentLocation(allowSwitchCity = allowSwitchCity) }
        } else {
            locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    fun handleMissingOriginForNearby(cat: NearbyCategory) {
        val isBrowsingOtherCity = (lastGpsCity != null && normalizeCityKey(lastGpsCity!!) != normalizeCityKey(city)) || hasManuallySelectedCity
        pendingNearbyCategory = NearbyAnchorType.CURRENT_LOCATION to cat
        nearbyError = null
        if (isBrowsingOtherCity) activeLandmarkTarget = LandmarkPickerTarget.ORIGIN else requestOrFetchCurrentLocation(allowSwitchCity = false)
    }

    LaunchedEffect(prefsLoaded) {
        if (!prefsLoaded) return@LaunchedEffect
        if (LocationHelper.hasLocationPermission(context)) {
            if (originPlace == null) fetchAndApplyCurrentLocation(allowSwitchCity = true)
        } else if (!hasRequestedLocationOnce) {
            hasRequestedLocationOnce = true; pendingLocateAllowSwitchCity = true
            locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else {
            locationFailed = true
        }
    }

    // Load briefing after DataStore prefs load; also auto-refresh on connection recovery / URL change
    LaunchedEffect(prefsLoaded, city, refreshTrigger, connectionRecoveryEpoch) {
        if (!prefsLoaded) return@LaunchedEffect
        val cacheKey = "travel_briefing:${city.trim()}"
        isBriefingLoading = true; briefingError = null

        val localCached = withContext(Dispatchers.IO) { container.dao.getLatestTravelBriefing(cacheKey) }
        val decodedLocal = localCached?.let(::decodeBriefingOrNull)
        if (decodedLocal != null && briefing?.city != city) {
            briefing = decodedLocal; isUsingCachedBriefing = localCached.isStale; cachedTimeText = formatHourMinute(localCached.cachedAt)
        }

        try {
            val deviceId = container.getOrEnsureDeviceId()
            val response = container.api.getTravelBriefing(deviceId, city, originPlace?.gcj02Lat, originPlace?.gcj02Lng)
            val encoded = withContext(Dispatchers.IO) { GatherPointJson.encodeToString(response) }
            val cachedAt = response.cache.cachedAt
            val staleFlag = response.cache.isStale || DegradationCode.STALE_CACHE_FALLBACK in response.degradations
            withContext(Dispatchers.IO) {
                container.dao.upsertTravelBriefing(TravelBriefingCacheEntity(cacheKey, encoded, cachedAt, staleFlag))
            }
            scope.launch(Dispatchers.IO) { refreshGatherPointWidgets(context) }
            briefing = response; isUsingCachedBriefing = staleFlag; cachedTimeText = formatHourMinute(cachedAt); briefingError = null
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            val fallbackEntity = withContext(Dispatchers.IO) { container.dao.getLatestTravelBriefing(cacheKey) }
            val fallbackData = fallbackEntity?.let(::decodeBriefingOrNull)
            if (fallbackData != null) {
                withContext(Dispatchers.IO) { container.dao.markTravelBriefingStale(cacheKey, true) }
                briefing = fallbackData; isUsingCachedBriefing = true; cachedTimeText = formatHourMinute(fallbackEntity.cachedAt); briefingError = null
            } else {
                briefing = null; isUsingCachedBriefing = false; cachedTimeText = ""
                briefingError = readableTravelError(err, "暂无法获取天气，请稍后重试")
            }
        } finally {
            isBriefingLoading = false
        }
    }

    fun recordRecentCandidate(candidate: GeoCandidate, placeCity: String = city) {
        if (candidate.name.isBlank()) return
        recentPlaces = quickPlacesStore.recordRecent(
            candidate.toSavedQuickPlace(slotId = QUICK_SLOT_RECENT, label = "最近", city = placeCity),
        )
    }

    fun applySelectedPlace(
        target: LandmarkPickerTarget,
        candidate: GeoCandidate,
        recordInRecent: Boolean = true,
    ) {
        if (recordInRecent) recordRecentCandidate(candidate)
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
        val saved = candidate.toSavedQuickPlace(slotId = slot.slotId, label = slot.label, city = city)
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
        modifier = Modifier.fillMaxSize().background(BgCanvas),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 1. Single compact top bar (no duplicate shell header)
        item(key = "top_bar") {
            TravelTopBar(city, briefing?.holiday?.badgeText, briefing?.upcomingWindows?.isNotEmpty() == true, isBriefingLoading, { showCityPicker = true }, { showHolidaySheet = true }, { refreshTrigger += 1 })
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
            val freshnessLabel = when {
                isUsingCachedBriefing && cachedTimeText.isNotBlank() -> "更新于 $cachedTimeText"
                isUsingCachedBriefing -> "当前为离线天气"
                else -> null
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
            Row(modifier = Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(text = "去哪 · 出行比价", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                InvitePartyPillButton(hasDestination = destinationPlace != null) { onInviteToParty(city, destinationPlace?.name.orEmpty()) }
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
                    if (saved == null) quickPlaceSearchSlot = slot else applySavedQuickPlaceAsDestination(saved)
                },
                onQuickPlaceManage = { slot, saved -> manageQuickPlaceDialog = slot to saved },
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
                InlineNoticeCard(text = commuteError.orEmpty(), tone = WarmPillTone.Danger)
            }
        }

        commuteResult?.let { result ->
            val commuteDegradation = formatCommuteDegradation(result.degradations)
            if (commuteDegradation != null) {
                item(key = "commute_degradation") {
                    InlineNoticeCard(text = commuteDegradation, tone = WarmPillTone.Subtle)
                }
            }

            item(key = "commute_recommended") {
                val destName = destinationPlace?.name ?: "目的地"
                RecommendedCommuteCard(result.recommended) {
                    NativeHelpers.openAmapNavigation(context, result.recommended.amapNavUri, destName, result.destination.gcj02Lat, result.destination.gcj02Lng)
                }
            }

            items(items = result.alternatives.take(2), key = { opt -> "alt_${opt.mode.name}_${opt.durationMinutes}" }) { option ->
                val destName = destinationPlace?.name ?: "目的地"
                CompactAlternativeRow(option) {
                    NativeHelpers.openAmapNavigation(context, option.amapNavUri, destName, result.destination.gcj02Lat, result.destination.gcj02Lng)
                }
            }
        }

        // 4. Dual-Anchor Nearby Amenities (4-column equal-width grid, zero truncation)
        item(key = "nearby_section") {
            Spacer(modifier = Modifier.height(2.dp))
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
                    NativeHelpers.openAmapNavigation(context, item.amapNavUri, item.name, item.location.gcj02Lat, item.location.gcj02Lng)
                },
            )
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(4.dp))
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
                if (normalizeCityKey(normalized) != normalizeCityKey(city)) hasManuallySelectedCity = true
                scope.launch { container.setLastCity(normalized); refreshTrigger += 1 }
            },
        )
    }

    if (showHolidaySheet) {
        UpcomingHolidaySheet(city, briefing?.upcomingWindows.orEmpty(), { isoDate, label -> onInviteForDate(city, isoDate, label) }) { showHolidaySheet = false }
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
            placeholder = if (target == LandmarkPickerTarget.ORIGIN) "输入地铁站、小区或商圈" else "输入商圈、景点或门店名",
            container = container,
            recentPlaces = cityRecentPlaces,
            onDismiss = {
                activeLandmarkTarget = null
                if (pendingNearbyCategory != null && activeAnchorPlace(nearbyAnchorType) == null) {
                    pendingNearbyCategory = null; nearbyError = "请先在${city}内选择具体位置再查询周边"
                }
            },
            onSelect = { activeLandmarkTarget = null; applySelectedPlace(target, it) },
            onOpenMapPicker = { activeLandmarkTarget = null; mapPickerTarget = target },
            onUseCurrentLocation = if (target == LandmarkPickerTarget.ORIGIN) {
                { activeLandmarkTarget = null; requestOrFetchCurrentLocation(allowSwitchCity = true) }
            } else null,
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
            onSelect = { quickPlaceSearchSlot = null; saveQuickPlace(slot, it) },
            onOpenMapPicker = { quickPlaceSearchSlot = null; quickPlaceMapSlot = slot },
            onUseCurrentLocation = null,
        )
    }

    // Visual Map Picker Dialog
    mapPickerTarget?.let { target ->
        val existingPlace = if (target == LandmarkPickerTarget.ORIGIN) originPlace else destinationPlace
        MapPickerDialog(
            city = city,
            initialLat = existingPlace?.gcj02Lat,
            initialLng = existingPlace?.gcj02Lng,
            title = if (target == LandmarkPickerTarget.ORIGIN) "地图选出发地" else "地图选目的地",
            onDismiss = { mapPickerTarget = null },
            onConfirm = { mapPickerTarget = null; applySelectedPlace(target, it) },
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
            onConfirm = { quickPlaceMapSlot = null; saveQuickPlace(slot, it) },
        )
    }

    // Manage saved quick place dialog
    manageQuickPlaceDialog?.let { (slot, saved) ->
        ManageQuickPlaceDialog(
            slot = slot,
            saved = saved,
            onSetAsDestination = { manageQuickPlaceDialog = null; applySavedQuickPlaceAsDestination(saved) },
            onSearchReplace = { manageQuickPlaceDialog = null; quickPlaceSearchSlot = slot },
            onMapReplace = { manageQuickPlaceDialog = null; quickPlaceMapSlot = slot },
            onClear = { manageQuickPlaceDialog = null; pinnedQuickPlaces = quickPlacesStore.removePinned(slot.slotId) },
            onDismiss = { manageQuickPlaceDialog = null },
        )
    }

    // Weather Alert Detail Dialog
    activeAlertDialog?.let { alert ->
        WeatherAlertDetailDialog(alert = alert, onDismiss = { activeAlertDialog = null })
    }
}

internal fun formatDistance(meters: Int): String = if (meters < 1000) {
    "${meters}m"
} else {
    String.format(Locale.US, "%.1fkm", meters / 1000f)
}

private fun formatCoordKey(value: Double): String = String.format(Locale.US, "%.4f", value)

internal fun normalizeCityKey(raw: String): String = raw.trim()
    .removeSuffix("特别行政区")
    .removeSuffix("市")
    .removeSuffix("省")
    .trim()

internal fun readableTravelError(err: Throwable, fallback: String): String = when (err) {
    is SocketTimeoutException -> "请求超时，请检查网络后重试"
    is UnknownHostException, is ConnectException -> "暂无法连接网络，请稍后重试"
    is HttpException -> when (err.code()) {
        429 -> "操作太频繁，请稍后再试"
        in 500..599 -> "服务暂时繁忙，请稍后重试"
        else -> fallback
    }
    else -> fallback
}

private fun decodeBriefingOrNull(entity: TravelBriefingCacheEntity): TravelBriefingResponse? =
    runCatching { GatherPointJson.decodeFromString<TravelBriefingResponse>(entity.payloadJson) }.getOrNull()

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

private fun formatCommuteDegradation(codes: List<DegradationCode>): String? = when {
    DegradationCode.AMAP_QUOTA_CIRCUIT_OPEN in codes -> "部分出行方式暂不可用，已展示其余方案"
    DegradationCode.AMAP_TRANSIT_UNAVAILABLE in codes -> "公交线路暂不可用，已展示其他出行方式"
    DegradationCode.AMAP_BICYCLING_UNAVAILABLE in codes -> "骑行路线暂不可用，已展示其他出行方式"
    else -> null
}
