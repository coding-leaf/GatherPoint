package com.gatherpoint.mvp.feature.party

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.SubcomposeAsyncImage
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.LatLngBounds
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.PolylineOptions
import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.network.CategoryGroup
import com.gatherpoint.mvp.core.network.DegradationCode
import com.gatherpoint.mvp.core.network.Gcj02Point
import com.gatherpoint.mvp.core.network.IndoorFlag
import com.gatherpoint.mvp.core.network.MemberCommute
import com.gatherpoint.mvp.core.network.NearbyAnchorType
import com.gatherpoint.mvp.core.network.NearbyCategory
import com.gatherpoint.mvp.core.network.NearbyFacilityItem
import com.gatherpoint.mvp.core.network.ParticipantItem
import com.gatherpoint.mvp.core.network.PlansResultBundle
import com.gatherpoint.mvp.core.network.PoiDetail
import com.gatherpoint.mvp.core.network.RecommendationPlan
import com.gatherpoint.mvp.core.network.SessionSummary
import com.gatherpoint.mvp.core.network.SwapTarget
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.core.network.TravelNearbyRequest
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.GpSheetActionBar
import com.gatherpoint.mvp.core.ui.GpSheetHeader
import com.gatherpoint.mvp.core.ui.MissingPhotoPlaceholder
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmOutlineVariant
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class PlanSortMode(val label: String) {
    FAIREST("最公平"),
    CHEAPEST("最省钱"),
    HIGHEST_RATED("高口碑"),
}

data class PlanFilterState(
    val indoorOnly: Boolean = false,
    val maxCostPerPerson: Int? = null,
    val minRating: Double? = null,
) {
    val activeCount: Int
        get() = (if (indoorOnly) 1 else 0) +
            (if (maxCostPerPerson != null) 1 else 0) +
            (if (minRating != null) 1 else 0)
}

fun filterRecommendationPlans(
    plans: List<RecommendationPlan>,
    filter: PlanFilterState,
): List<RecommendationPlan> {
    val indoorFlags = setOf(IndoorFlag.INDOOR, IndoorFlag.MALL_COMPLEX)
    return plans.filter { plan ->
        val passIndoor = if (filter.indoorOnly) {
            if (plan.sameMallComplex) {
                true
            } else {
                val diningIndoor = plan.diningPoi.indoorFlag in indoorFlags
                val afterIndoor = plan.afterPoi == null || plan.afterPoi.indoorFlag in indoorFlags
                diningIndoor && afterIndoor
            }
        } else {
            true
        }

        val passCost = if (filter.maxCostPerPerson != null) {
            plan.totalCostEstimate != null && plan.totalCostEstimate <= filter.maxCostPerPerson
        } else {
            true
        }

        val passRating = if (filter.minRating != null) {
            (plan.diningPoi.rating ?: 0.0) >= filter.minRating
        } else {
            true
        }

        passIndoor && passCost && passRating
    }
}

private val MemberRouteColors = listOf(
    0xFFC2410C.toInt(),
    0xFF146C4B.toInt(),
    0xFF1D4ED8.toInt(),
    0xFF92400E.toInt(),
    0xFF7C3AED.toInt(),
    0xFF0F766E.toInt(),
    0xFFBE185D.toInt(),
    0xFF475569.toInt(),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PartyMapAndPlanStage(
    container: AppContainer,
    isTabActive: Boolean = true,
    sessionSummary: SessionSummary?,
    organizerToken: String,
    plansBundle: PlansResultBundle,
    selectedPlanId: String?,
    merchantPreferences: List<MerchantPreferenceEntity>,
    isSwapping: Boolean,
    isConfirming: Boolean,
    isRecalculating: Boolean,
    onSelectPlan: (String) -> Unit,
    onBackToLobby: () -> Unit,
    onRecalculate: () -> Unit,
    onSwapPoi: (RecommendationPlan, SwapTarget) -> Unit,
    onConfirmPlan: (RecommendationPlan) -> Unit,
    onOpenDecisionWheel: () -> Unit = {},
    onTogglePreference: (PoiDetail, String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current

    var participants by remember { mutableStateOf<List<ParticipantItem>>(emptyList()) }
    LaunchedEffect(sessionSummary?.sessionId, organizerToken) {
        val sid = sessionSummary?.sessionId ?: return@LaunchedEffect
        runCatching {
            container.api.getSessionDetail(sid, organizerToken).participants
        }.onSuccess { participants = it }
    }

    var sortMode by remember { mutableStateOf(PlanSortMode.FAIREST) }
    var filterState by remember { mutableStateOf(PlanFilterState()) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val filteredPlans = remember(plansBundle.plans, filterState) {
        filterRecommendationPlans(plansBundle.plans, filterState)
    }
    val sortedPlans = remember(filteredPlans, sortMode) {
        when (sortMode) {
            PlanSortMode.FAIREST -> filteredPlans.sortedByDescending { it.scoreBreakdown.fairnessScore * 100 + it.matchScore }
            PlanSortMode.CHEAPEST -> filteredPlans.sortedBy {
                if (it.totalCostEstimate != null) it.totalCostEstimate else Int.MAX_VALUE
            }
            PlanSortMode.HIGHEST_RATED -> filteredPlans.sortedByDescending {
                (it.diningPoi.rating ?: 0.0) * 100 + it.matchScore
            }
        }
    }

    val activePlan = remember(sortedPlans, selectedPlanId) {
        sortedPlans.firstOrNull { it.planId == selectedPlanId } ?: sortedPlans.firstOrNull()
    }

    var clickedMemberTooltip by remember { mutableStateOf<MemberCommute?>(null) }
    var detailPlan by remember { mutableStateOf<RecommendationPlan?>(null) }

    // 3-stop sheet fraction: 0 = 25% peek, 1 = 55% half, 2 = 86% full
    var sheetStopIndex by remember { mutableIntStateOf(1) }
    val sheetFractions = remember { listOf(0.26f, 0.54f, 0.85f) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }

    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
        }
    }
    var aMapRef by remember { mutableStateOf<AMap?>(null) }
    val latestTabActive by rememberUpdatedState(isTabActive)

    LaunchedEffect(isTabActive, mapView) {
        if (isTabActive) {
            mapView.visibility = View.VISIBLE
            mapView.onResume()
        } else {
            mapView.onPause()
            mapView.visibility = View.GONE
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        var destroyed = false
        val destroyOnce = {
            if (!destroyed) {
                destroyed = true
                mapView.onDestroy()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (latestTabActive) {
                    mapView.visibility = View.VISIBLE
                    mapView.onResume()
                }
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
        }
    }

    // Re-draw markers and SINGLE selected plan's dashed member polylines
    LaunchedEffect(aMapRef, activePlan, plansBundle.candidateHubs, participants) {
        val aMap = aMapRef ?: return@LaunchedEffect
        aMap.clear()
        val selected = activePlan ?: return@LaunchedEffect
        val boundsBuilder = LatLngBounds.Builder()
        var pointCount = 0

        // 3 clickable hub markers (highlight currently selected hub)
        plansBundle.candidateHubs.take(3).forEach { hub ->
            val latLng = LatLng(hub.gcj02Lat, hub.gcj02Lng)
            val isSelectedHub = hub.hubId == selected.hubId
            val marker = aMap.addMarker(
                MarkerOptions()
                    .position(latLng)
                    .title(hub.hubName)
                    .icon(
                        BitmapDescriptorFactory.fromBitmap(
                            createHubMarkerBitmap(hub.hubName, isSelectedHub),
                        ),
                    )
                    .anchor(0.5f, 1.0f)
                    .zIndex(if (isSelectedHub) 10f else 4f),
            )
            marker.`object` = "hub:${hub.hubId}"
            if (isSelectedHub) {
                boundsBuilder.include(latLng)
                pointCount += 1
            }
        }

        val hubLatLng = LatLng(selected.hubGcj02Lat, selected.hubGcj02Lng)
        val participantsById = participants.associateBy { it.id }

        // Only plot active member trajectories for the currently selected plan (no spiderweb!)
        selected.memberCommutes.forEachIndexed { idx, commute ->
            val member = participantsById[commute.participantId] ?: return@forEachIndexed
            val origin = LatLng(member.originGcj02Lat, member.originGcj02Lng)
            val color = MemberRouteColors[idx % MemberRouteColors.size]

            aMap.addPolyline(
                PolylineOptions()
                    .add(origin, hubLatLng)
                    .color(color)
                    .width(7f)
                    .setDottedLine(true),
            )

            val m = aMap.addMarker(
                MarkerOptions()
                    .position(origin)
                    .title("${commute.nickname} · ${commute.durationMinutes}分钟")
                    .icon(
                        BitmapDescriptorFactory.fromBitmap(
                            createMemberPinBitmap(
                                initial = commute.nickname.take(1).ifBlank { "友" },
                                minutes = commute.durationMinutes,
                                colorInt = color,
                            ),
                        ),
                    )
                    .anchor(0.5f, 0.5f)
                    .zIndex(6f),
            )
            m.`object` = "member:${commute.participantId}"
            boundsBuilder.include(origin)
            pointCount += 1
        }

        aMap.setOnMarkerClickListener { marker ->
            val tag = marker.`object` as? String ?: return@setOnMarkerClickListener false
            when {
                tag.startsWith("hub:") -> {
                    val hubId = tag.removePrefix("hub:")
                    val target = sortedPlans.firstOrNull { it.hubId == hubId }
                    if (target != null) {
                        onSelectPlan(target.planId)
                        clickedMemberTooltip = null
                    }
                    true
                }
                tag.startsWith("member:") -> {
                    val pid = tag.removePrefix("member:")
                    clickedMemberTooltip = selected.memberCommutes.firstOrNull { it.participantId == pid }
                    true
                }
                else -> false
            }
        }

        runCatching {
            if (pointCount >= 2) {
                val bounds = boundsBuilder.build()
                aMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 140))
            } else {
                aMap.animateCamera(CameraUpdateFactory.newLatLngZoom(hubLatLng, 14.5f))
            }
        }
    }

    val showAiFallback = plansBundle.degradations.any {
        it == DegradationCode.LLM_UNAVAILABLE_FALLBACK_RULES ||
            it == DegradationCode.LLM_TIMEOUT_FALLBACK_RULES
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val totalHeight = maxHeight
        val targetHeight = (totalHeight * sheetFractions[sheetStopIndex]) -
            with(density) { dragOffsetPx.toDp() }
        val clampedTarget = targetHeight.coerceIn(totalHeight * 0.22f, totalHeight * 0.89f)
        val animatedSheetHeight by animateDpAsState(
            targetValue = clampedTarget,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 400f),
            label = "sheetHeight",
        )

        // Fullscreen Amap 3D MapView
        AndroidView(
            factory = {
                mapView.apply {
                    @SuppressLint("ClickableViewAccessibility")
                    setOnTouchListener { v, event ->
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                                v.parent?.requestDisallowInterceptTouchEvent(true)
                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                                v.parent?.requestDisallowInterceptTouchEvent(false)
                        }
                        false
                    }
                    aMapRef = map.apply {
                        uiSettings.isZoomControlsEnabled = false
                        uiSettings.isScaleControlsEnabled = false
                        uiSettings.isRotateGesturesEnabled = false
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Top floating bar: back to lobby + copy comparison text for WeChat group
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = BgSurface.copy(alpha = 0.96f),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onBackToLobby),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowBackIosNew,
                        contentDescription = "返回聚会名单",
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    val memberCount = activePlan?.memberCommutes?.size ?: participants.count { it.isActive }
                    val hubShort = activePlan?.hubName?.take(6).orEmpty()
                    Text(
                        text = if (hubShort.isNotBlank()) "名单（${memberCount}人 · $hubShort）" else "名单（${memberCount}人）",
                        style = MaterialTheme.typography.labelLarge.tabularNums(),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = TextPrimary,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable {
                        val copyText = buildWeChatComparisonText(
                            title = sessionSummary?.title ?: "小聚方案",
                            plans = sortedPlans.take(3),
                        )
                        NativeHelpers.copyToClipboard(context, "聚会备选方案", copyText)
                        Toast.makeText(context, "已复制 1/2/3 对比文案，直接发群里吧", Toast.LENGTH_SHORT).show()
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "复制方案发群",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                }
            }
        }

        // Clicked member commute bubble floating right under top bar
        clickedMemberTooltip?.let { commute ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = BgSurface,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 66.dp, start = 16.dp, end = 16.dp)
                    .clickable { clickedMemberTooltip = null },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "${commute.nickname} · ${commute.originName} → ${travelModeLabel(commute.travelMode)} ${commute.durationMinutes}分钟 (${formatDistanceKm(commute.distanceMeters)})",
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = TextPrimary,
                    )
                }
            }
        }

        // 3-stop interactive bottom sheet
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(animatedSheetHeight),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = BgCanvas,
            shadowElevation = 10.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Drag handle & tap-to-cycle stop
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 36.dp)
                        .clickable {
                            sheetStopIndex = (sheetStopIndex + 1) % sheetFractions.size
                        }
                        .pointerInput(totalHeight) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    val currentFrac = ((totalHeight * sheetFractions[sheetStopIndex]) - with(density) { dragOffsetPx.toDp() }) / totalHeight
                                    sheetStopIndex = sheetFractions.indices.minByOrNull { abs(sheetFractions[it] - currentFrac) } ?: 1
                                    dragOffsetPx = 0f
                                },
                                onDragCancel = { dragOffsetPx = 0f },
                                onVerticalDrag = { _, dragAmount ->
                                    dragOffsetPx += dragAmount
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(GatherPointThemeTokens.extendedColors.grabber),
                    )
                }

                // Banners
                if (plansBundle.isStale) {
                    Surface(
                        color = GatherPointThemeTokens.extendedColors.warnBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isRecalculating, onClick = onRecalculate),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = GatherPointThemeTokens.extendedColors.warnFg,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (isRecalculating) "正在按最新人数重算…" else "成员或偏好有更新 · 点此按最新人数重算",
                                style = MaterialTheme.typography.labelLarge,
                                color = GatherPointThemeTokens.extendedColors.warnFg,
                            )
                        }
                    }
                }

                if (showAiFallback) {
                    Surface(
                        color = BgSubtle,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "当前按常规偏好排序（智能推荐暂不可用）",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                // 3-way segmented sorter (pure local sort) + 48dp filter button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .background(BgSubtle, RoundedCornerShape(999.dp))
                            .padding(4.dp),
                    ) {
                        PlanSortMode.entries.forEach { mode ->
                            val selected = sortMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) BgSurface else Color.Transparent)
                                    .clickable { sortMode = mode },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) TextPrimary else TextSecondary,
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BrandTint,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenDecisionWheel),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Casino,
                                contentDescription = "盲盒帮我抽一家",
                                tint = BrandPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    val activeFilterCount = filterState.activeCount
                    Box(modifier = Modifier.size(48.dp)) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (activeFilterCount > 0) BrandTint else BgSubtle,
                            border = if (activeFilterCount > 0) BorderStroke(1.dp, BrandPrimary) else null,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showFilterSheet = true },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = if (activeFilterCount > 0) "筛选（已启用${activeFilterCount}项）" else "筛选方案",
                                    tint = if (activeFilterCount > 0) BrandPrimary else TextSecondary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        if (activeFilterCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 2.dp, end = 2.dp)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(BrandPrimary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "$activeFilterCount",
                                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }

                // Plan cards (ZERO horizontal swipe-to-dismiss!)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (sortedPlans.isEmpty() && plansBundle.plans.isNotEmpty()) {
                        item(key = "filter_empty_state") {
                            PorcelainCard(
                                backgroundColor = BgSurface,
                                contentPadding = PaddingValues(20.dp),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "当前筛选条件下暂无匹配方案",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                    )
                                    Text(
                                        text = "可以适当放宽预算、口碑或取消仅看室内筛选",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                    SecondaryActionButton(
                                        text = "清空筛选",
                                        onClick = { filterState = PlanFilterState() },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp),
                                    )
                                }
                            }
                        }
                    } else {
                        items(sortedPlans, key = { it.planId }) { plan ->
                            CompactPlanCard(
                                plan = plan,
                                rankIndex = sortedPlans.indexOf(plan) + 1,
                                selected = plan.planId == activePlan?.planId,
                                isSwapping = isSwapping,
                                isConfirming = isConfirming,
                                onSelect = {
                                    onSelectPlan(plan.planId)
                                    clickedMemberTooltip = null
                                },
                                onOpenDetail = {
                                    onSelectPlan(plan.planId)
                                    detailPlan = plan
                                },
                                onSwap = { onSwapPoi(plan, SwapTarget.DINING) },
                                onConfirm = { onConfirmPlan(plan) },
                            )
                        }
                    }
                }
            }
        }
    }

    // 5-dimension detail modal bottom sheet
    detailPlan?.let { current ->
        val freshPlan = sortedPlans.firstOrNull { it.planId == current.planId } ?: current
        PlanDetailBottomSheet(
            container = container,
            plan = freshPlan,
            city = sessionSummary?.city ?: "杭州市",
            organizerToken = organizerToken,
            merchantPreferences = merchantPreferences,
            isSwapping = isSwapping,
            isConfirming = isConfirming,
            onDismiss = { detailPlan = null },
            onSwapAfter = { onSwapPoi(freshPlan, SwapTarget.AFTER) },
            onConfirm = {
                detailPlan = null
                onConfirmPlan(freshPlan)
            },
            onTogglePreference = onTogglePreference,
        )
    }

    // Warm Hearth plan filter bottom sheet
    if (showFilterSheet) {
        PlanFilterBottomSheet(
            initialFilter = filterState,
            onDismiss = { showFilterSheet = false },
            onClear = {
                filterState = PlanFilterState()
            },
            onApply = { updated ->
                filterState = updated
                showFilterSheet = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanFilterBottomSheet(
    initialFilter: PlanFilterState,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onApply: (PlanFilterState) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var indoorOnly by remember(initialFilter) { mutableStateOf(initialFilter.indoorOnly) }
    var maxCost by remember(initialFilter) { mutableStateOf(initialFilter.maxCostPerPerson) }
    var minRating by remember(initialFilter) { mutableStateOf(initialFilter.minRating) }

    val costOptions: List<Pair<Int?, String>> = listOf(
        null to "不限",
        80 to "≤¥80",
        120 to "≤¥120",
        200 to "≤¥200",
    )
    val ratingOptions: List<Pair<Double?, String>> = listOf(
        null to "不限",
        4.0 to "≥4.0分",
        4.5 to "≥4.5分",
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgSurface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = WarmOutlineVariant) },
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            GpSheetHeader(
                title = "筛选方案",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BgSubtle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Umbrella,
                                contentDescription = null,
                                tint = BrandPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column {
                                Text(
                                    text = "仅看室内 / 避雨",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = "正餐与饭后去处都在室内或同一商场",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                        Switch(
                            checked = indoorOnly,
                            onCheckedChange = { indoorOnly = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = BrandPrimary,
                            ),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "人均上限",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        costOptions.forEach { (value, label) ->
                            GpChoiceChip(
                                text = label,
                                selected = maxCost == value,
                                onClick = { maxCost = value },
                                modifier = Modifier.weight(1f),
                                minHeight = 42.dp,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "最低口碑",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ratingOptions.forEach { (value, label) ->
                            GpChoiceChip(
                                text = label,
                                selected = minRating == value,
                                onClick = { minRating = value },
                                modifier = Modifier.weight(1f),
                                minHeight = 42.dp,
                            )
                        }
                    }
                }
            }

            GpSheetActionBar(
                secondaryText = "清空筛选",
                onSecondaryClick = {
                    indoorOnly = false
                    maxCost = null
                    minRating = null
                    onClear()
                },
                primaryText = "完成",
                onPrimaryClick = {
                    onApply(
                        PlanFilterState(
                            indoorOnly = indoorOnly,
                            maxCostPerPerson = maxCost,
                            minRating = minRating,
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun CompactPlanCard(
    plan: RecommendationPlan,
    rankIndex: Int,
    selected: Boolean,
    isSwapping: Boolean,
    isConfirming: Boolean,
    onSelect: () -> Unit,
    onOpenDetail: () -> Unit,
    onSwap: () -> Unit,
    onConfirm: () -> Unit,
) {
    PorcelainCard(
        selected = selected,
        onClick = onOpenDetail,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Full-width title + score badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "$rankIndex. ${plan.diningPoi.name}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                WarmPill(
                    text = "${plan.matchScore}分",
                    tone = WarmPillTone.Brand,
                )
            }

            // Middle row: 56dp Coil thumbnail (warm placeholder fallback) + honest tags + reason
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenDetail),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                PoiThumbnail56(plan.diningPoi)

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val realCost = plan.diningPoi.costDisplay.takeIf { it.isNotBlank() && !it.contains("待定") }
                        if (realCost != null) {
                            WarmPill(
                                text = realCost,
                                tone = WarmPillTone.Subtle,
                            )
                        }
                        if (plan.sameMallComplex) {
                            WarmPill(
                                text = "同栋不用淋雨",
                                tone = WarmPillTone.Safe,
                                leadingIcon = Icons.Rounded.Umbrella,
                            )
                        }
                        plan.diningPoi.rating?.let { rating ->
                            WarmPill(
                                text = String.format("%.1f", rating),
                                tone = WarmPillTone.Warn,
                                leadingIcon = Icons.Rounded.Star,
                            )
                        }
                    }

                    if (plan.afterPoi != null) {
                        Text(
                            text = "饭后：${plan.afterPoi.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val reasonText = plan.explainReasons.firstOrNull()
                        ?: "${plan.hubName} · 点击查看详情"
                    Text(
                        text = reasonText,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Dual explicit 48dp footer buttons (NO horizontal swipe-to-swap!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryActionButton(
                    text = if (plan.diningSwapRemaining > 0) "换一家（${plan.diningSwapRemaining}）" else "暂无备选",
                    enabled = !isSwapping && plan.diningSwapRemaining > 0,
                    leadingIcon = Icons.Rounded.SwapHoriz,
                    onClick = {
                        onSelect()
                        onSwap()
                    },
                    modifier = Modifier.weight(1f),
                )
                PrimaryActionButton(
                    text = if (isConfirming) "确定中…" else "确定方案",
                    enabled = !isConfirming,
                    onClick = onConfirm,
                    modifier = Modifier.weight(1.1f),
                )
            }
        }
    }
}

@Composable
internal fun PoiThumbnail56(
    poi: PoiDetail,
    modifier: Modifier = Modifier,
) {
    val photoUrl = poi.photoUrls.firstOrNull()?.takeIf { it.isNotBlank() }
    val fallbackIcon = if (poi.categoryGroup == CategoryGroup.DINING) {
        Icons.Rounded.Restaurant
    } else {
        Icons.Rounded.SportsEsports
    }
    if (photoUrl == null) {
        MissingPhotoPlaceholder(modifier = modifier, icon = fallbackIcon, size = 56.dp, cornerRadius = 12.dp)
    } else {
        SubcomposeAsyncImage(
            model = photoUrl,
            contentDescription = poi.name,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(56.dp)
                .clip(RoundedCornerShape(12.dp)),
            loading = { MissingPhotoPlaceholder(icon = fallbackIcon, size = 56.dp, cornerRadius = 12.dp) },
            error = { MissingPhotoPlaceholder(icon = fallbackIcon, size = 56.dp, cornerRadius = 12.dp) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanDetailBottomSheet(
    container: AppContainer,
    plan: RecommendationPlan,
    city: String,
    organizerToken: String,
    merchantPreferences: List<MerchantPreferenceEntity>,
    isSwapping: Boolean,
    isConfirming: Boolean,
    onDismiss: () -> Unit,
    onSwapAfter: () -> Unit,
    onConfirm: () -> Unit,
    onTogglePreference: (PoiDetail, String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var parkingItems by remember { mutableStateOf<List<NearbyFacilityItem>>(emptyList()) }
    var isLoadingParking by remember { mutableStateOf(false) }
    var parkingQueried by remember { mutableStateOf(false) }

    val diningPref = merchantPreferences.firstOrNull { it.poiId == plan.diningPoi.poiId }?.verdict

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgSurface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Photo gallery or warm vector cover
            if (plan.diningPoi.photoUrls.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(plan.diningPoi.photoUrls) { url ->
                        SubcomposeAsyncImage(
                            model = url,
                            contentDescription = plan.diningPoi.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(220.dp)
                                .height(132.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            error = {
                                Box(
                                    modifier = Modifier
                                        .width(220.dp)
                                        .height(132.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(BrandTint),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Restaurant,
                                        contentDescription = null,
                                        tint = BrandPrimary,
                                        modifier = Modifier.size(36.dp),
                                    )
                                }
                            },
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(BrandTint),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restaurant,
                        contentDescription = null,
                        tint = BrandPrimary,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }

            // Title & honest metadata
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(plan.diningPoi.name, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                Text(plan.diningPoi.address, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val realCost = plan.diningPoi.costDisplay.takeIf { it.isNotBlank() && !it.contains("待定") }
                    if (realCost != null) {
                        WarmPill(text = realCost, tone = WarmPillTone.Brand)
                    }
                    val realOpenTime = plan.diningPoi.opentimeDisplay.takeIf {
                        it.isNotBlank() && !it.contains("待定") && !it.contains("致电确认")
                    }
                    if (realOpenTime != null) {
                        WarmPill(text = realOpenTime, tone = WarmPillTone.Subtle)
                    }
                    plan.diningPoi.rating?.let {
                        WarmPill(text = String.format("%.1f分", it), tone = WarmPillTone.Warn, leadingIcon = Icons.Rounded.Star)
                    }
                }
                if (!plan.diningPoi.tel.isNullOrBlank()) {
                    SecondaryActionButton(
                        text = "致电商家 ${plan.diningPoi.tel}",
                        leadingIcon = Icons.Rounded.Call,
                        onClick = {
                            runCatching {
                                val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${plan.diningPoi.tel}"))
                                context.startActivity(dial)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Local wishlist / favorite / blacklist preference toggles with full coordinate persistence
            val ext = GatherPointThemeTokens.extendedColors
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val isWish = diningPref == "WISHLIST"
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isWish) BrandTint else BgSubtle,
                    border = if (isWish) BorderStroke(1.5.dp, BrandPrimary) else null,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onTogglePreference(plan.diningPoi, "WISHLIST")
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (isWish) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = null,
                            tint = if (isWish) BrandPrimary else TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isWish) "已想去" else "存想去",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isWish) BrandPrimary else TextPrimary,
                            maxLines = 1,
                        )
                    }
                }

                val isFav = diningPref == "WHITELIST"
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isFav) ext.safeBg else BgSubtle,
                    border = if (isFav) BorderStroke(1.5.dp, ext.safeFg) else null,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onTogglePreference(plan.diningPoi, "WHITELIST")
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null,
                            tint = if (isFav) ext.safeFg else TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isFav) "已常去" else "常去",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isFav) ext.safeFg else TextPrimary,
                            maxLines = 1,
                        )
                    }
                }

                val isBlack = diningPref == "BLACKLIST"
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isBlack) ext.dangerBg else BgSubtle,
                    border = if (isBlack) BorderStroke(1.5.dp, ext.dangerFg) else null,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onTogglePreference(plan.diningPoi, "BLACKLIST")
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Block,
                            contentDescription = null,
                            tint = if (isBlack) ext.dangerFg else TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isBlack) "已避雷" else "避雷",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isBlack) ext.dangerFg else TextPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Score breakdown (fixed bonusScore denominator: 5)
            PorcelainCard(backgroundColor = BgCanvas) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "推荐评分明细（总分 ${plan.matchScore}）",
                        style = MaterialTheme.typography.titleMedium.tabularNums(),
                        color = TextPrimary,
                    )
                    ScoreBarRow("公平度", plan.scoreBreakdown.fairnessScore, 35)
                    ScoreBarRow("预算匹配", plan.scoreBreakdown.budgetScore, 25)
                    ScoreBarRow("偏好契合", plan.scoreBreakdown.preferenceScore, 20)
                    ScoreBarRow("口碑质量", plan.scoreBreakdown.qualityScore, 15)
                    ScoreBarRow("加分项", plan.scoreBreakdown.bonusScore, 5)
                }
            }

            // Per-member commute & taxi breakdown
            PorcelainCard(backgroundColor = BgCanvas) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("大家过去各要多久", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    plan.memberCommutes.forEach { commute ->
                        val taxiEst = estimateTaxiCostLabel(commute.travelMode, commute.distanceMeters)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${commute.nickname} · ${travelModeLabel(commute.travelMode)}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = "${commute.originName}（${formatDistanceKm(commute.distanceMeters)}）$taxiEst",
                                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${commute.durationMinutes} 分钟",
                                style = MaterialTheme.typography.titleMedium.tabularNums(),
                                color = BrandPrimary,
                            )
                        }
                    }
                }
            }

            // Carpool hints
            if (plan.carpoolHints.isNotEmpty()) {
                PorcelainCard(backgroundColor = GatherPointThemeTokens.extendedColors.safeBg) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Rounded.DirectionsCar,
                                contentDescription = null,
                                tint = GatherPointThemeTokens.extendedColors.safeFg,
                            )
                            Text(
                                "顺路拼车提醒",
                                style = MaterialTheme.typography.titleSmall,
                                color = GatherPointThemeTokens.extendedColors.safeFg,
                            )
                        }
                        plan.carpoolHints.forEach { hint ->
                            Text(hint.message, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        }
                    }
                }
            }

            // Combo after-party section
            plan.afterPoi?.let { after ->
                PorcelainCard(backgroundColor = BgCanvas) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("第二场 · ${after.name}", style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                            if (plan.sameMallComplex) {
                                WarmPill("同栋不用淋雨", tone = WarmPillTone.Safe)
                            }
                        }
                        val afterMeta = listOf(
                            after.costDisplay.takeIf { it.isNotBlank() && !it.contains("待定") },
                            after.opentimeDisplay.takeIf { it.isNotBlank() && !it.contains("待定") && !it.contains("致电确认") },
                        ).filterNotNull().joinToString(" · ")
                        if (afterMeta.isNotBlank()) {
                            Text(
                                text = afterMeta,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        SecondaryActionButton(
                            text = if (plan.afterSwapRemaining > 0) "换一家去处（${plan.afterSwapRemaining}）" else "暂无更多去处",
                            enabled = !isSwapping && plan.afterSwapRemaining > 0,
                            leadingIcon = Icons.Rounded.SwapHoriz,
                            onClick = onSwapAfter,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Nearby parking query
            PorcelainCard(backgroundColor = BgCanvas) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.LocalParking, contentDescription = null, tint = BrandPrimary)
                            Text("附近停车场", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                        SecondaryActionButton(
                            text = if (isLoadingParking) "查询中…" else "查询",
                            enabled = !isLoadingParking,
                            onClick = {
                                scope.launch {
                                    isLoadingParking = true
                                    parkingQueried = true
                                    try {
                                        val res = container.api.searchNearbyFacilities(
                                            request = TravelNearbyRequest(
                                                city = city,
                                                anchorType = NearbyAnchorType.DESTINATION,
                                                anchor = Gcj02Point(plan.diningPoi.gcj02Lat, plan.diningPoi.gcj02Lng),
                                                anchorName = plan.diningPoi.name,
                                                category = NearbyCategory.PARKING,
                                                radiusMeters = 800,
                                                limit = 3,
                                            ),
                                            organizerToken = organizerToken,
                                        )
                                        parkingItems = res.items
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "暂时查不到附近停车场", Toast.LENGTH_SHORT).show()
                                    } finally {
                                        isLoadingParking = false
                                    }
                                }
                            },
                        )
                    }
                    if (isLoadingParking) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = BrandPrimary)
                    } else if (parkingQueried && parkingItems.isEmpty()) {
                        Text("附近 800 米内暂无可用停车场数据", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    } else {
                        parkingItems.forEach { lot ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(lot.name, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                                    Text(
                                        "${lot.distanceMeters}米 · ${lot.parkingSpacesDisplay ?: lot.opentimeDisplay}",
                                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                                        color = TextSecondary,
                                    )
                                }
                                SecondaryActionButton(
                                    text = "导航",
                                    onClick = {
                                        NativeHelpers.openAmapNavigation(
                                            context,
                                            lot.amapNavUri,
                                            lot.name,
                                            lot.location.gcj02Lat,
                                            lot.location.gcj02Lng,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = BgSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = "高德导航",
                    leadingIcon = Icons.Rounded.Navigation,
                    onClick = {
                        NativeHelpers.openAmapNavigation(
                            context,
                            plan.diningPoi.amapNavUri,
                            plan.diningPoi.name,
                            plan.diningPoi.gcj02Lat,
                            plan.diningPoi.gcj02Lng,
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
                PrimaryActionButton(
                    text = if (isConfirming) "确定中…" else "确定方案",
                    enabled = !isConfirming,
                    onClick = onConfirm,
                    modifier = Modifier.weight(1.2f),
                )
            }
        }
    }
}

@Composable
private fun ScoreBarRow(label: String, score: Int, maxScore: Int) {
    val ratio = (score.toFloat() / maxScore.coerceAtLeast(1)).coerceIn(0f, 1f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            modifier = Modifier.width(68.dp),
        )
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = BrandPrimary,
            trackColor = BgSubtle,
        )
        Text(
            text = "$score",
            style = MaterialTheme.typography.labelLarge.tabularNums(),
            color = TextPrimary,
            modifier = Modifier.width(28.dp),
        )
    }
}

private fun buildWeChatComparisonText(
    title: String,
    plans: List<RecommendationPlan>,
): String = buildString {
    appendLine("【$title】公平聚会备选方案：")
    plans.forEachIndexed { idx, plan ->
        val num = idx + 1
        append("$num. ${plan.diningPoi.name}")
        plan.afterPoi?.let { append(" + ${it.name}") }
        appendLine("（${plan.matchScore}分）")
        val maxMin = plan.memberCommutes.maxOfOrNull { it.durationMinutes } ?: 0
        val rainTag = if (plan.sameMallComplex) " · 同栋不用淋雨" else ""
        appendLine("   商圈：${plan.hubName}｜${plan.totalCostDisplay}｜最远约${maxMin}分钟$rainTag")
    }
    append("大家在群里回复 1 / 2 / 3，我来确定方案发海报！")
}

private fun formatDistanceKm(meters: Int): String {
    return if (meters >= 1000) String.format("%.1fkm", meters / 1000.0) else "${meters}m"
}

private fun estimateTaxiCostLabel(mode: TravelMode, distanceMeters: Int): String {
    if (mode != TravelMode.TAXI && distanceMeters <= 0) return ""
    if (mode != TravelMode.TAXI) return ""
    val km = distanceMeters / 1000.0
    val yuan = (11 + (km - 3.0).coerceAtLeast(0.0) * 2.5).roundToInt()
    return " · 打车估¥$yuan"
}

private fun createHubMarkerBitmap(hubName: String, selected: Boolean): Bitmap {
    val label = hubName.take(6).ifBlank { "商圈" }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 30f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val textWidth = textPaint.measureText(label)
    val w = (textWidth + 44f).toInt().coerceAtLeast(110)
    val h = 76
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (selected) 0xFFC2410C.toInt() else 0xFF57534E.toInt()
    }
    canvas.drawRoundRect(RectF(4f, 4f, w - 4f, 56f), 26f, 26f, bgPaint)
    val triangle = android.graphics.Path().apply {
        moveTo(w / 2f - 10f, 54f)
        lineTo(w / 2f + 10f, 54f)
        lineTo(w / 2f, 70f)
        close()
    }
    canvas.drawPath(triangle, bgPaint)
    canvas.drawText(label, (w - textWidth) / 2f, 40f, textPaint)
    return bmp
}

private fun createMemberPinBitmap(initial: String, minutes: Int, colorInt: Int): Bitmap {
    val text = "$initial ${minutes}分"
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 26f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val textWidth = textPaint.measureText(text)
    val w = (textWidth + 32f).toInt().coerceAtLeast(92)
    val h = 52
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    val rect = RectF(4f, 4f, w - 4f, h - 4f)
    canvas.drawRoundRect(rect, 24f, 24f, bgPaint)
    canvas.drawRoundRect(rect, 24f, 24f, strokePaint)
    canvas.drawText(text, (w - textWidth) / 2f, 34f, textPaint)
    return bmp
}
