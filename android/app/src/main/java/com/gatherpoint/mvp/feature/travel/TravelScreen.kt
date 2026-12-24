package com.gatherpoint.mvp.feature.travel

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.ElectricBike
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.LocalTaxi
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wc
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.DangerBg
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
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
import com.gatherpoint.mvp.core.ui.SafeBg
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.SavedQuickPlace
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmOutlineVariant
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.WarnBg
import com.gatherpoint.mvp.core.ui.WarnFg
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.core.ui.toSavedQuickPlace
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private val COMMON_CITIES = listOf(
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
    NearbyCategoryMeta(NearbyCategory.PARKING, "停车场", Icons.Rounded.LocalParking),
    NearbyCategoryMeta(NearbyCategory.PHARMACY_24H, "24h 药店", Icons.Rounded.LocalPharmacy),
    NearbyCategoryMeta(NearbyCategory.EV_CHARGER, "充电桩", Icons.Rounded.EvStation),
    NearbyCategoryMeta(NearbyCategory.RESTROOM, "公厕", Icons.Rounded.Wc),
)

@Composable
fun TravelScreen(
    container: AppContainer,
    onInviteToParty: (city: String, destName: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val city by container.lastCity.collectAsState()

    // Briefing & real local cache state
    var briefing by remember { mutableStateOf<TravelBriefingResponse?>(null) }
    var isBriefingLoading by remember { mutableStateOf(false) }
    var isUsingCachedBriefing by remember { mutableStateOf(false) }
    var cachedTimeText by remember { mutableStateOf("") }
    var briefingError by remember { mutableStateOf<String?>(null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var isIndicesExpanded by remember { mutableStateOf(false) }
    var activeAlertDialog by remember { mutableStateOf<WeatherAlertItem?>(null) }

    // City selector dialog state
    var showCityDialog by remember { mutableStateOf(false) }

    // Origin / destination commute comparison state
    var originPlace by remember { mutableStateOf<GeoCandidate?>(null) }
    var destinationPlace by remember { mutableStateOf<GeoCandidate?>(null) }
    var activeLandmarkTarget by remember { mutableStateOf<LandmarkPickerTarget?>(null) }
    var mapPickerTarget by remember { mutableStateOf<LandmarkPickerTarget?>(null) }
    var pendingSearchKeyword by remember { mutableStateOf("") }
    var pendingAutoSearch by remember { mutableStateOf(false) }
    var commuteResult by remember { mutableStateOf<TravelCommuteResponse?>(null) }
    var isCommuteLoading by remember { mutableStateOf(false) }
    var commuteError by remember { mutableStateOf<String?>(null) }

    // Saved quick places (家 / 公司 / 学校) & recent searches (real local persistence)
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
    var isLocating by remember { mutableStateOf(false) }
    var isLocationDenied by remember { mutableStateOf(false) }
    var locationHint by remember { mutableStateOf<String?>(null) }
    var skipNextCityReset by remember { mutableStateOf(false) }

    // Dual-anchor nearby facilities state (lazy on-tap fetch)
    var nearbyAnchorType by remember { mutableStateOf(NearbyAnchorType.CURRENT_LOCATION) }
    var selectedNearbyCategory by remember { mutableStateOf<NearbyCategory?>(null) }
    var isNearbyLoading by remember { mutableStateOf(false) }
    var nearbyError by remember { mutableStateOf<String?>(null) }
    var nearbyResult by remember { mutableStateOf<TravelNearbyResponse?>(null) }
    val nearbySessionCache = remember { mutableStateMapOf<String, TravelNearbyResponse>() }
    var showAllNearby by remember { mutableStateOf(false) }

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
                nearbyResult = null
                nearbyError = null
                showAllNearby = false
            } else {
                originPlace = null
                destinationPlace = null
                commuteResult = null
                commuteError = null
                selectedNearbyCategory = null
                nearbyResult = null
                nearbyError = null
                nearbyAnchorType = NearbyAnchorType.CURRENT_LOCATION
                showAllNearby = false
            }
        }
    }

    suspend fun fetchAndApplyCurrentLocation() {
        isLocating = true
        val fetched = LocationHelper.fetchCurrentLocation(
            context = context,
            fallbackCity = city,
        )
        isLocating = false
        val lat = fetched.gcj02Lat
        val lng = fetched.gcj02Lng
        if (fetched.isFromRealLocation && lat != null && lng != null) {
            isLocationDenied = false
            locationHint = null
            val detectedCity = fetched.detectedCity?.takeIf { it.isNotBlank() }
            val resolvedName = fetched.displayName.ifBlank { "当前位置" }
            originPlace = GeoCandidate(
                poiId = null,
                name = resolvedName,
                address = detectedCity ?: city,
                district = detectedCity.orEmpty(),
                gcj02Lat = lat,
                gcj02Lng = lng,
            )
            commuteResult = null
            commuteError = null
            if (detectedCity != null && detectedCity != city) {
                skipNextCityReset = true
                container.setLastCity(detectedCity)
            } else {
                refreshTrigger += 1
            }
        } else {
            val isPermissionIssue = !LocationHelper.hasLocationPermission(context)
            isLocationDenied = isPermissionIssue
            locationHint = if (isPermissionIssue) {
                "未授予定位权限，可点此重新授权、手动搜索或地图选点"
            } else {
                fetched.fallbackReason ?: "暂时无法获取定位，请手动搜索或地图选点"
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            isLocationDenied = false
            locationHint = null
            scope.launch {
                fetchAndApplyCurrentLocation()
            }
        } else {
            val fallback = LocationHelper.resolvePermissionDeniedFallback(city)
            isLocationDenied = true
            locationHint = "未授予定位权限，可点此重新授权、手动搜索或地图选点"
            if (fallback.detectedCity != null && fallback.detectedCity != city) {
                refreshTrigger += 1
            }
        }
    }

    fun requestOrFetchCurrentLocation() {
        if (isLocating) return
        if (LocationHelper.hasLocationPermission(context)) {
            scope.launch {
                fetchAndApplyCurrentLocation()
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

    LaunchedEffect(Unit) {
        if (LocationHelper.hasLocationPermission(context)) {
            if (originPlace == null) {
                fetchAndApplyCurrentLocation()
            }
        } else if (!hasRequestedLocationOnce) {
            hasRequestedLocationOnce = true
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        } else {
            isLocationDenied = true
            locationHint = "未授予定位权限，可点此重新授权、手动搜索或地图选点"
        }
    }

    // Load briefing with real-cache replay (Room persistence, zero fake weather)
    LaunchedEffect(city, refreshTrigger) {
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
            briefing = response
            isUsingCachedBriefing = staleFlag
            cachedTimeText = formatHourMinute(cachedAt)
            briefingError = null
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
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
                briefingError = "暂无法获取天气与出行提示，请检查网络或服务连接后重试"
            }
        } finally {
            isBriefingLoading = false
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
            } catch (_: Throwable) {
                commuteError = "暂时无法计算路线比价，请稍后重试"
            } finally {
                isCommuteLoading = false
            }
        }
    }

    fun activeAnchorPlace(anchorType: NearbyAnchorType): GeoCandidate? {
        return when (anchorType) {
            NearbyAnchorType.DESTINATION -> destinationPlace
            NearbyAnchorType.CURRENT_LOCATION -> originPlace
        }
    }

    fun fetchNearbyFor(anchorType: NearbyAnchorType, category: NearbyCategory) {
        val anchor = activeAnchorPlace(anchorType)
        if (anchor == null) {
            nearbyResult = null
            nearbyError = null
            return
        }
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
            } catch (_: Throwable) {
                if (selectedNearbyCategory == category && nearbyAnchorType == anchorType) {
                    nearbyError = "周边查询暂不可用，请稍后重试"
                }
            } finally {
                if (selectedNearbyCategory == category && nearbyAnchorType == anchorType) {
                    isNearbyLoading = false
                }
            }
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
                locationHint = null
                commuteResult = null
                commuteError = null
                if (nearbyAnchorType == NearbyAnchorType.CURRENT_LOCATION && selectedNearbyCategory != null) {
                    fetchNearbyFor(nearbyAnchorType, selectedNearbyCategory!!)
                }
                refreshTrigger += 1
            }
            LandmarkPickerTarget.DESTINATION -> {
                destinationPlace = candidate
                commuteResult = null
                commuteError = null
                // Default to destination anchor once a destination is selected
                nearbyAnchorType = NearbyAnchorType.DESTINATION
                if (selectedNearbyCategory != null) {
                    fetchNearbyFor(NearbyAnchorType.DESTINATION, selectedNearbyCategory!!)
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
            commuteError = "「${saved.label}」位于${savedCity}，请先切换城市或更新位置"
            return
        }
        val candidate = saved.toGeoCandidate()
        destinationPlace = candidate
        commuteResult = null
        commuteError = null
        nearbyAnchorType = NearbyAnchorType.DESTINATION
        if (selectedNearbyCategory != null) {
            fetchNearbyFor(NearbyAnchorType.DESTINATION, selectedNearbyCategory!!)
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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Top Bar: City Selector + Concise Holiday Pill + Refresh
        item(key = "top_bar") {
            TravelTopBar(
                city = city,
                holidayBadgeText = briefing?.holiday?.badgeText,
                isRefreshing = isBriefingLoading,
                onCityClick = { showCityDialog = true },
                onRefreshClick = { refreshTrigger += 1 },
            )
        }

        // Real-cache replay muted banner
        if (isUsingCachedBriefing && briefing != null) {
            item(key = "cache_banner") {
                val bannerText = if (cachedTimeText.isNotBlank()) {
                    "展示缓存数据 · 更新于 $cachedTimeText"
                } else {
                    "展示缓存数据"
                }
                CacheReplayBanner(
                    text = bannerText,
                    onRetryClick = { refreshTrigger += 1 },
                )
            }
        }

        // 2. Compact Outing Decision Card (~136.dp density)
        item(key = "decision_card") {
            OutingDecisionCard(
                briefing = briefing,
                isLoading = isBriefingLoading && briefing == null,
                errorMessage = briefingError,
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
                    onClick = {
                        onInviteToParty(city, destinationPlace?.name.orEmpty())
                    },
                )
            }
        }

        item(key = "commute_inputs") {
            CommuteInputCard(
                originPlace = originPlace,
                destinationPlace = destinationPlace,
                pinnedPlaces = pinnedQuickPlaces,
                isComparing = isCommuteLoading,
                isLocating = isLocating,
                locationHint = locationHint,
                isLocationDenied = isLocationDenied,
                onPickOrigin = {
                    pendingSearchKeyword = ""
                    pendingAutoSearch = false
                    activeLandmarkTarget = LandmarkPickerTarget.ORIGIN
                },
                onPickDestination = {
                    pendingSearchKeyword = ""
                    pendingAutoSearch = false
                    activeLandmarkTarget = LandmarkPickerTarget.DESTINATION
                },
                onLocateOrigin = ::requestOrFetchCurrentLocation,
                onMapPickOrigin = { mapPickerTarget = LandmarkPickerTarget.ORIGIN },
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

        // 4. Dual-Anchor Nearby Amenities
        item(key = "nearby_section") {
            Spacer(modifier = Modifier.height(4.dp))
            NearbyAmenitiesSection(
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
                    val currentCat = selectedNearbyCategory
                    if (currentCat != null) {
                        if (activeAnchorPlace(target) != null) {
                            fetchNearbyFor(target, currentCat)
                        } else {
                            nearbyResult = null
                            nearbyError = null
                        }
                    }
                },
                onPickMissingAnchor = { target ->
                    pendingSearchKeyword = ""
                    pendingAutoSearch = false
                    activeLandmarkTarget = when (target) {
                        NearbyAnchorType.DESTINATION -> LandmarkPickerTarget.DESTINATION
                        NearbyAnchorType.CURRENT_LOCATION -> LandmarkPickerTarget.ORIGIN
                    }
                },
                onSelectCategory = { cat ->
                    selectedNearbyCategory = cat
                    fetchNearbyFor(nearbyAnchorType, cat)
                },
                onRetry = {
                    val cat = selectedNearbyCategory ?: return@NearbyAmenitiesSection
                    fetchNearbyFor(nearbyAnchorType, cat)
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

        // 5. Compact Today's Travel Inspiration card (real weather + city driven)
        item(key = "today_inspiration") {
            val inspiration = remember(city, briefing) {
                resolveTodayTravelInspiration(city = city, briefing = briefing)
            }
            TodayTravelInspirationCard(
                inspiration = inspiration,
                onSearchClick = {
                    pendingSearchKeyword = inspiration.searchKeyword
                    pendingAutoSearch = true
                    activeLandmarkTarget = LandmarkPickerTarget.DESTINATION
                },
                onInviteClick = {
                    onInviteToParty(city, destinationPlace?.name.orEmpty())
                },
            )
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    // City Picker Dialog
    if (showCityDialog) {
        CityPickerDialog(
            currentCity = city,
            onDismiss = { showCityDialog = false },
            onSelectCity = { selected ->
                showCityDialog = false
                scope.launch {
                    container.setLastCity(selected)
                    refreshTrigger += 1
                }
            },
        )
    }

    // Click-to-Search Landmark Dialog (NO typeahead on every keystroke!)
    activeLandmarkTarget?.let { target ->
        val cityRecentPlaces = remember(recentPlaces, city) {
            val key = normalizeCityKey(city)
            recentPlaces.filter { it.city.isBlank() || normalizeCityKey(it.city) == key }
        }
        LandmarkSearchDialog(
            city = city,
            title = if (target == LandmarkPickerTarget.ORIGIN) "选择出发地" else "选择目的地",
            placeholder = if (target == LandmarkPickerTarget.ORIGIN) {
                "输入地铁站、小区或商圈"
            } else {
                "输入商圈、景点或门店名"
            },
            container = container,
            recentPlaces = cityRecentPlaces,
            initialKeyword = pendingSearchKeyword,
            autoSearchOnOpen = pendingAutoSearch,
            onDismiss = {
                activeLandmarkTarget = null
                pendingSearchKeyword = ""
                pendingAutoSearch = false
            },
            onSelect = { candidate ->
                activeLandmarkTarget = null
                pendingSearchKeyword = ""
                pendingAutoSearch = false
                applySelectedPlace(target, candidate)
            },
            onOpenMapPicker = {
                activeLandmarkTarget = null
                pendingSearchKeyword = ""
                pendingAutoSearch = false
                mapPickerTarget = target
            },
            onUseCurrentLocation = if (target == LandmarkPickerTarget.ORIGIN) {
                {
                    activeLandmarkTarget = null
                    pendingSearchKeyword = ""
                    pendingAutoSearch = false
                    requestOrFetchCurrentLocation()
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

    // Manage saved quick place dialog (set destination / update / map pick / remove)
    manageQuickPlaceDialog?.let { (slot, saved) ->
        AlertDialog(
            onDismissRequest = { manageQuickPlaceDialog = null },
            containerColor = BgSurface,
            shape = RoundedCornerShape(16.dp),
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
                        leadingIcon = Icons.Rounded.LocationOn,
                    )
                    SecondaryActionButton(
                        text = "搜索更换位置",
                        onClick = {
                            manageQuickPlaceDialog = null
                            quickPlaceSearchSlot = slot
                        },
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = Icons.Rounded.Search,
                    )
                    SecondaryActionButton(
                        text = "地图重选位置",
                        onClick = {
                            manageQuickPlaceDialog = null
                            quickPlaceMapSlot = slot
                        },
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = Icons.Rounded.Map,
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
        AlertDialog(
            onDismissRequest = { activeAlertDialog = null },
            containerColor = BgSurface,
            shape = RoundedCornerShape(16.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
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
    isRefreshing: Boolean,
    onCityClick: () -> Unit,
    onRefreshClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Surface(
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onCityClick),
            color = BgSurface,
            shadowElevation = 1.dp,
            shape = RoundedCornerShape(999.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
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
                    imageVector = Icons.Rounded.KeyboardArrowDown,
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
            if (!holidayBadgeText.isNullOrBlank()) {
                WarmPill(
                    text = holidayBadgeText,
                    tone = WarmPillTone.Subtle,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            IconButton(
                onClick = onRefreshClick,
                enabled = !isRefreshing,
                modifier = Modifier.size(48.dp),
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = BrandPrimary,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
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
private fun CacheReplayBanner(
    text: String,
    onRetryClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BgSubtle)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(
            onClick = onRetryClick,
            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) {
            Text(
                text = "重试",
                style = MaterialTheme.typography.labelMedium,
                color = BrandPrimary,
            )
        }
    }
}

@Composable
private fun OutingDecisionCard(
    briefing: TravelBriefingResponse?,
    isLoading: Boolean,
    errorMessage: String?,
    isIndicesExpanded: Boolean,
    onToggleIndices: () -> Unit,
    onAlertClick: (WeatherAlertItem) -> Unit,
    onRetry: () -> Unit,
) {
    val ext = GatherPointThemeTokens.extendedColors

    PorcelainCard(
        contentPadding = PaddingValues(0.dp),
    ) {
        if (briefing == null && isLoading) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = BrandPrimary,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "正在获取实时天气…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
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
                        imageVector = Icons.Rounded.ErrorOutline,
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
                    leadingIcon = Icons.Rounded.Refresh,
                )
            }
            return@PorcelainCard
        }

        if (briefing == null) return@PorcelainCard

        // Top crimson alert strip ONLY when alerts is non-empty
        if (briefing.alerts.isNotEmpty()) {
            val primaryAlert = briefing.alerts.first()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DangerBg)
                    .clickable { onAlertClick(primaryAlert) }
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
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

        // Main compact body (~90.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Left: 32.sp current temp + AQI pill
            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val tempDisplay = briefing.current?.tempC?.let { "${it.roundToInt()}°" } ?: "--"
                Text(
                    text = tempDisplay,
                    style = MaterialTheme.typography.displayLarge.tabularNums(),
                    color = TextPrimary,
                    maxLines = 1,
                )
                AqiCompactPill(aqi = briefing.aqi)
            }

            // Right: 1-line action conclusion + compact 2h 5m precipitation mini bar sparkline
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val conclusion = briefing.actionHeadline?.takeIf { it.isNotBlank() }
                    ?: briefing.minutelySummary?.takeIf { it.isNotBlank() }
                    ?: briefing.current?.let {
                        buildString {
                            append(it.text)
                            if (!it.windScale.isNullOrBlank()) {
                                append(" · 风力${it.windScale}级")
                            }
                        }
                    }
                    ?: "实时天气暂不可用"

                Text(
                    text = conclusion,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (briefing.minutelyBars.isNotEmpty()) {
                    PrecipitationSparkline(bars = briefing.minutelyBars)
                } else {
                    val subMeta = buildList {
                        briefing.current?.feelsLikeC?.let { add("体感 ${it.roundToInt()}°") }
                        briefing.current?.humidityPercent?.let { add("湿度 $it%") }
                        briefing.current?.windScale?.takeIf { it.isNotBlank() }?.let { add("${it}级风") }
                    }.joinToString(" · ")
                    if (subMeta.isNotBlank()) {
                        Text(
                            text = subMeta,
                            style = MaterialTheme.typography.bodySmall.tabularNums(),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Collapsible single-line footer: living indices & sunset
        val hasFooterData = briefing.indices.isNotEmpty() || !briefing.sunsetTime.isNullOrBlank()
        if (hasFooterData) {
            HorizontalDivider(color = ext.dividerSubtle, thickness = 1.dp)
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
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable(onClick = onToggleIndices)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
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
                            Icons.Rounded.KeyboardArrowUp
                        } else {
                            Icons.Rounded.KeyboardArrowDown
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
                    sunsetTime = briefing.sunsetTime,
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
private fun AqiCompactPill(aqi: AirQualitySummary?) {
    if (aqi == null) {
        WarmPill(text = "空气待定", tone = WarmPillTone.Subtle)
        return
    }
    val tone = when {
        aqi.aqi <= 50 -> WarmPillTone.Safe
        aqi.aqi <= 100 -> WarmPillTone.Subtle
        aqi.aqi <= 150 -> WarmPillTone.Warn
        else -> WarmPillTone.Danger
    }
    Row(
        modifier = Modifier
            .background(
                color = when (tone) {
                    WarmPillTone.Safe -> SafeBg
                    WarmPillTone.Warn -> GatherPointThemeTokens.extendedColors.warnBg
                    WarmPillTone.Danger -> DangerBg
                    else -> BgSubtle
                },
                shape = RoundedCornerShape(999.dp),
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Air,
            contentDescription = null,
            tint = when (tone) {
                WarmPillTone.Safe -> SafeFg
                WarmPillTone.Warn -> GatherPointThemeTokens.extendedColors.warnFg
                WarmPillTone.Danger -> DangerFg
                else -> TextSecondary
            },
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = "${aqi.category} ${aqi.aqi}",
            style = MaterialTheme.typography.labelMedium.tabularNums(),
            color = when (tone) {
                WarmPillTone.Safe -> SafeFg
                WarmPillTone.Warn -> GatherPointThemeTokens.extendedColors.warnFg
                WarmPillTone.Danger -> DangerFg
                else -> TextSecondary
            },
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
                .height(28.dp),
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
                    bar.precipMm <= 0.0 && bar.level == 0 -> 3.dp.toPx()
                    else -> max(6.dp.toPx(), normalized * (size.height - 2.dp.toPx()))
                }
                val color = when {
                    bar.precipMm <= 0.0 && bar.level == 0 -> WarmOutlineVariant.copy(alpha = 0.7f)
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
    sunsetTime: String?,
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
        val weatherDetails = buildList {
            feelsLikeC?.let { add("体感 ${it.roundToInt()}°") }
            humidityPercent?.let { add("湿度 $it%") }
            if (!windDir.isNullOrBlank() || !windScale.isNullOrBlank()) {
                add("${windDir.orEmpty()}${windScale?.let { "${it}级" }.orEmpty()}")
            }
            sunsetTime?.takeIf { it.isNotBlank() }?.let { add("日落 $it") }
        }
        if (weatherDetails.isNotEmpty()) {
            Text(
                text = weatherDetails.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = TextSecondary,
            )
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
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        color = BrandTint,
        shape = RoundedCornerShape(999.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "约人去这",
                style = MaterialTheme.typography.labelLarge,
                color = BrandPrimary,
            )
            Icon(
                imageVector = Icons.Rounded.ArrowForward,
                contentDescription = null,
                tint = BrandPrimary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun CommuteInputCard(
    originPlace: GeoCandidate?,
    destinationPlace: GeoCandidate?,
    pinnedPlaces: List<SavedQuickPlace>,
    isComparing: Boolean,
    isLocating: Boolean,
    locationHint: String?,
    isLocationDenied: Boolean,
    onPickOrigin: () -> Unit,
    onPickDestination: () -> Unit,
    onLocateOrigin: () -> Unit,
    onMapPickOrigin: () -> Unit,
    onMapPickDestination: () -> Unit,
    onQuickPlaceClick: (QuickPlaceSlot, SavedQuickPlace?) -> Unit,
    onQuickPlaceManage: (QuickPlaceSlot, SavedQuickPlace) -> Unit,
    onSwap: () -> Unit,
    onCompare: () -> Unit,
) {
    val ext = GatherPointThemeTokens.extendedColors

    PorcelainCard(
        contentPadding = PaddingValues(14.dp),
    ) {
        // Horizontal quick-places strip: 家 / 公司 / 学校
        QuickPlacesBar(
            pinnedPlaces = pinnedPlaces,
            onQuickPlaceClick = onQuickPlaceClick,
            onQuickPlaceManage = onQuickPlaceManage,
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
            ) {
                PlaceSelectorRow(
                    dotColor = SafeFg,
                    label = "从",
                    value = originPlace?.name,
                    placeholder = if (isLocating) "正在获取当前位置…" else "点击搜索出发地",
                    onClick = onPickOrigin,
                    onMapPick = onMapPickOrigin,
                    mapPickContentDescription = "在地图上选出发地",
                )
                HorizontalDivider(
                    color = ext.dividerSubtle,
                    thickness = 1.dp,
                    modifier = Modifier.padding(start = 24.dp),
                )
                PlaceSelectorRow(
                    dotColor = BrandPrimary,
                    label = "到",
                    value = destinationPlace?.name,
                    placeholder = "点击搜索目的地",
                    onClick = onPickDestination,
                    onMapPick = onMapPickDestination,
                    mapPickContentDescription = "在地图上选目的地",
                )
            }

            if (originPlace != null && destinationPlace != null) {
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = onSwap,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(BgSubtle),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapVert,
                        contentDescription = "互换起终点",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        if (!locationHint.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isLocationDenied) WarnBg else BgSubtle)
                    .clickable(onClick = onLocateOrigin)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = null,
                    tint = if (isLocationDenied) WarnFg else TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = locationHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isLocationDenied) WarnFg else TextSecondary,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QuickActionChip(
                label = if (isLocating) "定位中…" else if (isLocationDenied) "重新定位" else "定位当前位置",
                icon = Icons.Rounded.MyLocation,
                isLoading = isLocating,
                onClick = onLocateOrigin,
                modifier = Modifier.weight(1f),
            )
            QuickActionChip(
                label = "地图选点",
                icon = Icons.Rounded.Map,
                isLoading = false,
                onClick = {
                    if (originPlace == null) onMapPickOrigin() else onMapPickDestination()
                },
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        PrimaryActionButton(
            text = if (isComparing) "正在比价…" else "比价查询",
            onClick = onCompare,
            enabled = originPlace != null && destinationPlace != null && !isComparing,
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = if (isComparing) null else Icons.Rounded.Search,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickPlacesBar(
    pinnedPlaces: List<SavedQuickPlace>,
    onQuickPlaceClick: (QuickPlaceSlot, SavedQuickPlace?) -> Unit,
    onQuickPlaceManage: (QuickPlaceSlot, SavedQuickPlace) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QUICK_PLACE_SLOTS.forEach { slot ->
            val saved = pinnedPlaces.firstOrNull { it.slotId == slot.slotId }
            val slotIcon = when (slot.slotId) {
                QUICK_SLOT_HOME -> Icons.Rounded.Home
                QUICK_SLOT_WORK -> Icons.Rounded.Work
                QUICK_SLOT_SCHOOL -> Icons.Rounded.School
                else -> Icons.Rounded.LocationOn
            }
            if (saved == null) {
                Surface(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onQuickPlaceClick(slot, null) },
                    shape = RoundedCornerShape(999.dp),
                    color = BgSubtle,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = slotIcon,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "设置${slot.label}",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            } else {
                Surface(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    shape = RoundedCornerShape(999.dp),
                    color = BrandTint,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .combinedClickable(
                                    onClick = { onQuickPlaceClick(slot, saved) },
                                    onLongClick = { onQuickPlaceManage(slot, saved) },
                                )
                                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = slotIcon,
                                contentDescription = null,
                                tint = BrandPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "${slot.label} · ${saved.name}",
                                style = MaterialTheme.typography.labelLarge,
                                color = BrandPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 160.dp),
                            )
                        }
                        IconButton(
                            onClick = { onQuickPlaceManage(slot, saved) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = "管理${slot.label}",
                                tint = BrandPrimary.copy(alpha = 0.8f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayTravelInspirationCard(
    inspiration: TodayTravelInspiration,
    onSearchClick: () -> Unit,
    onInviteClick: () -> Unit,
) {
    PorcelainCard(
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BrandTint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when (inspiration.mood) {
                        TravelInspirationMood.RAINY -> Icons.Rounded.Umbrella
                        TravelInspirationMood.SUNNY -> Icons.Rounded.WbSunny
                        TravelInspirationMood.COLD,
                        TravelInspirationMood.HOT,
                        TravelInspirationMood.DEFAULT -> Icons.Rounded.Explore
                    },
                    contentDescription = null,
                    tint = BrandPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "今日出行灵感",
                    style = MaterialTheme.typography.labelMedium,
                    color = BrandPrimary,
                )
                Text(
                    text = inspiration.headline,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = inspiration.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onSearchClick),
                shape = RoundedCornerShape(12.dp),
                color = BgSubtle,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = BrandPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = inspiration.searchChipLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onInviteClick),
                shape = RoundedCornerShape(12.dp),
                color = BrandTint,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = BrandPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = inspiration.inviteChipLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = BrandPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionChip(
    label: String,
    icon: ImageVector,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = !isLoading, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = BgSubtle,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = BrandPrimary,
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = BrandPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlaceSelectorRow(
    dotColor: Color,
    label: String,
    value: String?,
    placeholder: String,
    onClick: () -> Unit,
    onMapPick: () -> Unit,
    mapPickContentDescription: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
            )
            Text(
                text = value ?: placeholder,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (value != null) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (value != null) TextPrimary else TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(
            onClick = onMapPick,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Map,
                contentDescription = mapPickContentDescription,
                tint = BrandPrimary,
                modifier = Modifier.size(20.dp),
            )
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
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(BrandTint),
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
                Text(
                    text = formatDuration(option.durationMinutes),
                    style = MaterialTheme.typography.titleMedium.tabularNums(),
                    color = BrandPrimary,
                )
                Text(
                    text = option.costDisplay,
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = TextSecondary,
                )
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
            leadingIcon = Icons.Rounded.Navigation,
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
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(BgSubtle),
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
                    Text(
                        text = formatDuration(option.durationMinutes),
                        style = MaterialTheme.typography.bodyMedium.tabularNums(),
                        color = TextPrimary,
                    )
                    Text(
                        text = option.costDisplay,
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = option.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Surface(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onNavigate),
                color = BgSubtle,
                shape = RoundedCornerShape(10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
    val activePlace = when (anchorType) {
        NearbyAnchorType.DESTINATION -> destinationPlace
        NearbyAnchorType.CURRENT_LOCATION -> originPlace
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "周边便民",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
        )

        PorcelainCard(
            contentPadding = PaddingValues(14.dp),
        ) {
            // Explicit 2-way segmented toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(BgSubtle)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SegmentedAnchorTab(
                    label = "目的地周边",
                    selected = anchorType == NearbyAnchorType.DESTINATION,
                    onClick = { onSelectAnchor(NearbyAnchorType.DESTINATION) },
                    modifier = Modifier.weight(1f),
                )
                SegmentedAnchorTab(
                    label = "我当前附近",
                    selected = anchorType == NearbyAnchorType.CURRENT_LOCATION,
                    onClick = { onSelectAnchor(NearbyAnchorType.CURRENT_LOCATION) },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Explicit anchor subtitle line
            if (activePlace != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (anchorType == NearbyAnchorType.DESTINATION) {
                            Icons.Rounded.LocationOn
                        } else {
                            Icons.Rounded.MyLocation
                        },
                        contentDescription = null,
                        tint = BrandPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "当前参考：${activePlace.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (anchorType == NearbyAnchorType.DESTINATION) {
                            "先选择目的地，才能查周边便民"
                        } else {
                            "先选择当前位置，才能查附近便民"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { onPickMissingAnchor(anchorType) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(
                            text = if (anchorType == NearbyAnchorType.DESTINATION) "选目的地" else "选位置",
                            style = MaterialTheme.typography.labelLarge,
                            color = BrandPrimary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Horizontal filter chips (lazy on-tap fetch)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NEARBY_CATEGORIES.forEach { meta ->
                    val isSelected = selectedCategory == meta.category
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectCategory(meta.category) },
                        color = if (isSelected) BrandTint else BgSubtle,
                        shape = RoundedCornerShape(12.dp),
                        border = if (isSelected) {
                            androidx.compose.foundation.BorderStroke(1.5.dp, BrandPrimary)
                        } else {
                            null
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = meta.icon,
                                contentDescription = null,
                                tint = if (isSelected) BrandPrimary else TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = meta.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) BrandPrimary else TextPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when {
                selectedCategory == null -> {
                    Text(
                        text = "点上方分类按需查询最近点位",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
                activePlace == null -> Unit
                isLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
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
                            onClick = onRetry,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text("重试", color = BrandPrimary)
                        }
                    }
                }
                nearbyResult != null && nearbyResult.items.isEmpty() -> {
                    Text(
                        text = "附近 1.5 公里内暂未查到相关设施",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
                nearbyResult != null -> {
                    val itemsToShow = if (showAll) {
                        nearbyResult.items.take(5)
                    } else {
                        nearbyResult.items.take(1)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsToShow.forEachIndexed { idx, item ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = GatherPointThemeTokens.extendedColors.dividerSubtle,
                                    thickness = 1.dp,
                                )
                            }
                            NearbyFacilityRow(
                                item = item,
                                onNavigate = { onNavigateToFacility(item) },
                            )
                        }
                        if (nearbyResult.items.size > 1) {
                            TextButton(
                                onClick = onToggleShowAll,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .defaultMinSize(minHeight = 48.dp),
                            ) {
                                Text(
                                    text = if (showAll) {
                                        "收起其余结果"
                                    } else {
                                        "查看另外 ${nearbyResult.items.size - 1} 处"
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
}

@Composable
private fun SegmentedAnchorTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        color = if (selected) BgSurface else Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp,
        shape = RoundedCornerShape(999.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = item.opentimeDisplay.ifBlank { "营业时间建议致电确认" },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Surface(
            modifier = Modifier
                .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onNavigate),
            color = BrandPrimary,
            shape = RoundedCornerShape(10.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    text = "导航",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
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
    val (bg, fg) = when (tone) {
        WarmPillTone.Danger -> DangerBg to DangerFg
        WarmPillTone.Warn -> ext.warnBg to ext.warnFg
        WarmPillTone.Safe -> SafeBg to SafeFg
        else -> BgSubtle to TextSecondary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.ErrorOutline,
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
private fun CityPickerDialog(
    currentCity: String,
    onDismiss: () -> Unit,
    onSelectCity: (String) -> Unit,
) {
    var customCity by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(16.dp),
            color = BgSurface,
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "切换城市",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = TextSecondary,
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    COMMON_CITIES.forEach { option ->
                        val isSelected = option == currentCity
                        Surface(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectCity(option) },
                            color = if (isSelected) BrandTint else BgSubtle,
                            shape = RoundedCornerShape(12.dp),
                            border = if (isSelected) {
                                androidx.compose.foundation.BorderStroke(1.5.dp, BrandPrimary)
                            } else {
                                null
                            },
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = option,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) BrandPrimary else TextPrimary,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = customCity,
                        onValueChange = { customCity = it },
                        placeholder = { Text("其他城市名，如宁波市") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BrandPrimary,
                            unfocusedBorderColor = WarmOutlineVariant,
                            focusedContainerColor = BgSurface,
                            unfocusedContainerColor = BgSubtle.copy(alpha = 0.5f),
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                val normalized = normalizeCityInput(customCity)
                                if (normalized != null) onSelectCity(normalized)
                            },
                        ),
                    )
                    PrimaryActionButton(
                        text = "确定",
                        enabled = customCity.trim().length >= 2,
                        onClick = {
                            val normalized = normalizeCityInput(customCity)
                            if (normalized != null) onSelectCity(normalized)
                        },
                    )
                }
            }
        }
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
    initialKeyword: String = "",
    autoSearchOnOpen: Boolean = false,
    onDismiss: () -> Unit,
    onSelect: (GeoCandidate) -> Unit,
    onOpenMapPicker: () -> Unit,
    onUseCurrentLocation: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var keyword by remember(initialKeyword) { mutableStateOf(initialKeyword) }
    var isSearching by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var candidates by remember { mutableStateOf<List<GeoCandidate>>(emptyList()) }
    val hotKeywords = remember(city) { hotKeywordsForCity(city) }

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
            } catch (_: Throwable) {
                candidates = emptyList()
                errorMessage = "地点搜索暂不可用，请稍后重试"
            } finally {
                isSearching = false
            }
        }
    }

    LaunchedEffect(initialKeyword, autoSearchOnOpen) {
        if (autoSearchOnOpen && initialKeyword.isNotBlank()) {
            executeSearch(initialKeyword)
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
            shape = RoundedCornerShape(16.dp),
            color = BgSurface,
            shadowElevation = 6.dp,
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
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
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
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { next ->
                            keyword = next
                            if (next.isBlank()) {
                                hasSearched = false
                                errorMessage = null
                                candidates = emptyList()
                            }
                        },
                        placeholder = {
                            Text(
                                text = placeholder,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BrandPrimary,
                            unfocusedBorderColor = WarmOutlineVariant,
                            focusedContainerColor = BgSurface,
                            unfocusedContainerColor = BgSubtle.copy(alpha = 0.5f),
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { executeSearch() }),
                    )
                    PrimaryActionButton(
                        text = "搜索",
                        enabled = keyword.trim().isNotEmpty() && !isSearching,
                        onClick = { executeSearch() },
                    )
                }

                // Quick actions: real GPS location (origin only) & visual map picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onUseCurrentLocation != null) {
                        QuickActionChip(
                            label = "定位当前位置",
                            icon = Icons.Rounded.MyLocation,
                            isLoading = false,
                            onClick = onUseCurrentLocation,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    QuickActionChip(
                        label = "地图选点",
                        icon = Icons.Rounded.Map,
                        isLoading = false,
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
                                        .defaultMinSize(minHeight = 56.dp)
                                        .clip(RoundedCornerShape(10.dp))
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
                                HorizontalDivider(
                                    color = GatherPointThemeTokens.extendedColors.dividerSubtle,
                                    thickness = 1.dp,
                                )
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
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onSelect(recent.toGeoCandidate()) }
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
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
                                        text = "热门商圈快选",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextSecondary,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        hotKeywords.forEach { kw ->
                                            Surface(
                                                modifier = Modifier
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { executeSearch(kw) },
                                                color = BgSubtle,
                                                shape = RoundedCornerShape(12.dp),
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                                ) {
                                                    Text(
                                                        text = kw,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = TextPrimary,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = "点击热门词或输入关键词后点击搜索",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted,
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

private fun commuteModeIcon(mode: CommuteMode): ImageVector = when (mode) {
    CommuteMode.TRANSIT -> Icons.Rounded.DirectionsTransit
    CommuteMode.TAXI -> Icons.Rounded.LocalTaxi
    CommuteMode.DRIVING -> Icons.Rounded.DirectionsCar
    CommuteMode.BICYCLING -> Icons.Rounded.DirectionsBike
    CommuteMode.EBIKE -> Icons.Rounded.ElectricBike
    CommuteMode.WALKING -> Icons.Rounded.DirectionsWalk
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

private enum class TravelInspirationMood {
    RAINY,
    COLD,
    HOT,
    SUNNY,
    DEFAULT,
}

private data class TodayTravelInspiration(
    val mood: TravelInspirationMood,
    val headline: String,
    val subtitle: String,
    val searchChipLabel: String,
    val searchKeyword: String,
    val inviteChipLabel: String,
)

internal fun hotKeywordsForCity(city: String): List<String> {
    return when (normalizeCityKey(city)) {
        "杭州" -> listOf("湖滨银泰", "武林广场", "城西银泰", "滨江天街")
        "上海" -> listOf("人民广场", "陆家嘴", "静安寺", "徐家汇")
        "北京" -> listOf("三里屯", "国贸", "中关村", "西单")
        else -> listOf("市中心", "万达广场", "火车站", "地铁站")
    }
}

private fun resolveTodayTravelInspiration(
    city: String,
    briefing: TravelBriefingResponse?,
): TodayTravelInspiration {
    val shortCity = normalizeCityKey(city).ifBlank { city.trim().ifBlank { "同城" } }
    val current = briefing?.current
    val weatherText = current?.text.orEmpty()
    val headlineText = briefing?.actionHeadline.orEmpty()
    val hasRain = (current?.precipMm ?: 0.0) > 0.0 ||
        weatherText.contains("雨") ||
        weatherText.contains("雷") ||
        weatherText.contains("雪") ||
        briefing?.minutelyBars?.any { it.precipMm > 0.0 } == true ||
        briefing?.alerts?.any { it.title.contains("雨") || it.title.contains("暴雨") || it.title.contains("雷电") } == true
    val isCold = (current?.tempC != null && current.tempC <= 10.0) ||
        headlineText.contains("降温") ||
        headlineText.contains("偏冷")
    val isHot = current?.tempC != null && current.tempC >= 32.0
    val isSunny = weatherText.contains("晴") || weatherText.contains("多云")
    val primaryHotKeyword = hotKeywordsForCity(city).firstOrNull() ?: "市中心"

    return when {
        hasRain -> TodayTravelInspiration(
            mood = TravelInspirationMood.RAINY,
            headline = "${shortCity}有降水，适合室内逛吃",
            subtitle = briefing?.minutelySummary?.takeIf { it.isNotBlank() }
                ?: "减少户外久留，选个地铁直达的室内商圈更舒适",
            searchChipLabel = "查室内商场商圈",
            searchKeyword = "商场",
            inviteChipLabel = "约朋友去室内小聚",
        )
        isCold -> TodayTravelInspiration(
            mood = TravelInspirationMood.COLD,
            headline = "${shortCity}偏凉降温，注意保暖",
            subtitle = "优先挑室内商圈或热门聚餐点，出门更省心",
            searchChipLabel = "逛热门商圈",
            searchKeyword = primaryHotKeyword,
            inviteChipLabel = "约人去这聚餐",
        )
        isHot -> TodayTravelInspiration(
            mood = TravelInspirationMood.HOT,
            headline = "${shortCity}气温偏高，室内避暑更舒服",
            subtitle = "避开午后暴晒，直奔空调商圈逛吃聊聊天",
            searchChipLabel = "查室内商场商圈",
            searchKeyword = "商场",
            inviteChipLabel = "约朋友去室内小聚",
        )
        isSunny -> TodayTravelInspiration(
            mood = TravelInspirationMood.SUNNY,
            headline = "${shortCity}${weatherText}，适合出门逛逛",
            subtitle = "点选热门商圈实时搜地点，或叫上熟人开一局",
            searchChipLabel = "逛热门商圈",
            searchKeyword = primaryHotKeyword,
            inviteChipLabel = "约人去这聚餐",
        )
        else -> TodayTravelInspiration(
            mood = TravelInspirationMood.DEFAULT,
            headline = "探索${shortCity}今日好去处",
            subtitle = "一键搜索热门商圈，或直接叫上朋友约一顿",
            searchChipLabel = "逛热门商圈",
            searchKeyword = primaryHotKeyword,
            inviteChipLabel = "约人去这聚餐",
        )
    }
}

private fun normalizeCityKey(raw: String): String {
    return raw.trim()
        .removeSuffix("特别行政区")
        .removeSuffix("市")
        .removeSuffix("省")
        .trim()
}

private fun normalizeCityInput(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.length < 2) return null
    return if (trimmed.endsWith("市") || trimmed.endsWith("州") || trimmed.endsWith("盟")) {
        trimmed
    } else {
        "${trimmed}市"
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
        DegradationCode.AMAP_QUOTA_CIRCUIT_OPEN in codes -> "路线查询额度受限，部分方式暂不可用"
        DegradationCode.AMAP_TRANSIT_UNAVAILABLE in codes -> "公交线路暂不可用，已展示其他出行方式"
        DegradationCode.AMAP_BICYCLING_UNAVAILABLE in codes -> "骑行路线暂不可用，已展示其他出行方式"
        else -> null
    }
}
