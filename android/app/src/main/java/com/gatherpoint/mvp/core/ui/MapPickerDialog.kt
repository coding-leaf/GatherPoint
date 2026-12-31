package com.gatherpoint.mvp.core.ui

import android.Manifest
import android.content.Context
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.CameraPosition
import com.amap.api.maps.model.LatLng
import com.gatherpoint.mvp.GatherPointApp
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.GeoSearchRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private class InterceptProofMapContainer(
    context: Context,
    val mapView: MapView,
) : FrameLayout(context) {
    init {
        addView(
            mapView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return super.dispatchTouchEvent(ev)
    }
}

@Composable
fun MapPickerDialog(
    city: String,
    initialLat: Double?,
    initialLng: Double?,
    title: String = "地图选点",
    onDismiss: () -> Unit,
    onConfirm: (GeoCandidate) -> Unit,
    onSearch: (suspend (String) -> List<GeoCandidate>)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val hasValidInitial = initialLat != null &&
        initialLng != null &&
        initialLat.isFinite() &&
        initialLng.isFinite() &&
        (initialLat != 0.0 || initialLng != 0.0)

    val (startLat, startLng) = remember(city, initialLat, initialLng) {
        if (hasValidInitial) {
            initialLat!! to initialLng!!
        } else {
            LocationHelper.cityCenterGcj02(city)
        }
    }
    val startZoom = if (hasValidInitial) 15.5f else 12.5f

    var selectedLat by remember(startLat, startLng) { mutableDoubleStateOf(startLat) }
    var selectedLng by remember(startLat, startLng) { mutableDoubleStateOf(startLng) }
    var resolvedPlaceName by remember { mutableStateOf<String?>(null) }
    var resolvedCity by remember { mutableStateOf<String?>(null) }
    var isResolvingName by remember { mutableStateOf(false) }
    var isMoving by remember { mutableStateOf(false) }
    var isLocating by remember { mutableStateOf(false) }
    var aMapRef by remember { mutableStateOf<AMap?>(null) }

    // Manual keyword search state (strictly triggered on button click or IME Search, never live typing)
    var searchKeyword by remember { mutableStateOf("") }
    var lastSearchedKeyword by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var showSearchPanel by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<GeoCandidate>>(emptyList()) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var selectedCandidate by remember { mutableStateOf<GeoCandidate?>(null) }

    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        var destroyed = false
        var resumed = false
        val destroyOnce = {
            if (!destroyed) {
                destroyed = true
                mapView.onDestroy()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (!destroyed && !resumed) {
                        resumed = true
                        mapView.onResume()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (!destroyed && resumed) {
                        resumed = false
                        mapView.onPause()
                    }
                }
                Lifecycle.Event.ON_DESTROY -> destroyOnce()
                else -> Unit
            }
        }
        // addObserver replays ON_RESUME when lifecycle is already RESUMED, preventing double onResume.
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!destroyed && resumed) {
                resumed = false
                mapView.onPause()
            }
            destroyOnce()
        }
    }

    val animateToCurrentLocation: () -> Unit = {
        val aMap = aMapRef
        if (aMap != null && !isLocating) {
            scope.launch {
                isLocating = true
                val fetched = LocationHelper.fetchCurrentLocation(
                    context = context,
                    fallbackCity = city,
                )
                isLocating = false
                if (fetched.isFromRealLocation &&
                    fetched.gcj02Lat != null &&
                    fetched.gcj02Lng != null
                ) {
                    aMap.animateCamera(
                        CameraUpdateFactory.newLatLngZoom(
                            LatLng(fetched.gcj02Lat, fetched.gcj02Lng),
                            15.5f,
                        ),
                    )
                } else {
                    Toast.makeText(
                        context,
                        fetched.fallbackReason ?: "暂未获取到定位，请拖动地图调整定位点",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.any { it }) {
            animateToCurrentLocation()
        } else {
            Toast.makeText(
                context,
                "未授予定位权限，可在系统设置中开启或直接拖动地图选点",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val runKeywordSearch: () -> Unit = {
        val kw = searchKeyword.trim()
        if (kw.isEmpty()) {
            Toast.makeText(context, "请输入地点关键词", Toast.LENGTH_SHORT).show()
        } else if (!isSearching) {
            focusManager.clearFocus()
            keyboardController?.hide()
            scope.launch {
                isSearching = true
                searchError = null
                hasSearched = true
                lastSearchedKeyword = kw
                showSearchPanel = true
                try {
                    val candidates = if (onSearch != null) {
                        onSearch(kw)
                    } else {
                        val appContainer = (context.applicationContext as? GatherPointApp)?.container
                        if (appContainer == null) {
                            throw IllegalStateException("search_unavailable")
                        }
                        appContainer.api.searchGeoLandmarks(
                            request = GeoSearchRequest(
                                city = LocationHelper.ensureCitySuffix(city),
                                keyword = kw,
                            ),
                            deviceId = appContainer.getOrEnsureDeviceId(),
                        ).candidates
                    }
                    searchResults = candidates
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    searchResults = emptyList()
                    searchError = "搜索失败，请检查网络或稍后重试"
                } finally {
                    isSearching = false
                }
            }
        }
    }

    LaunchedEffect(selectedLat, selectedLng, selectedCandidate) {
        if (selectedCandidate != null) {
            isResolvingName = false
            return@LaunchedEffect
        }
        isResolvingName = true
        delay(220L)
        val (place, detectedCity) = LocationHelper.reverseGeocodeDisplayName(
            context = context,
            gcj02Lat = selectedLat,
            gcj02Lng = selectedLng,
        )
        resolvedPlaceName = place?.trim()?.takeIf {
            it.isNotEmpty() && !isGooglePlusCode(it) && !LocationHelper.isPureNumericOrCoords(it)
        }
        resolvedCity = detectedCity?.trim()?.takeIf {
            it.isNotEmpty() && !isGooglePlusCode(it) && !LocationHelper.isPureNumericOrCoords(it)
        }
        isResolvingName = false
    }

    val displayCity = selectedCandidate?.district?.takeIf { it.isNotBlank() }
        ?: resolvedCity
        ?: LocationHelper.ensureCitySuffix(city)
    val displayTitle = when {
        selectedCandidate != null -> selectedCandidate!!.name
        resolvedPlaceName != null -> resolvedPlaceName!!
        isMoving -> "移动中…"
        isResolvingName -> "正在识别位置…"
        else -> "已选地图位置"
    }
    val displaySubtitle = when {
        selectedCandidate != null -> selectedCandidate!!.address.ifBlank { displayCity }
        isMoving -> "松开手指后更新位置"
        isResolvingName -> "正在识别周边地名…"
        !resolvedPlaceName.isNullOrBlank() -> displayCity
        else -> "拖动地图调整定位点 · $displayCity"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(RadiusDialog),
            color = BgCanvas,
            border = BorderStroke(1.dp, BorderHairline),
            shadowElevation = 2.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BgSurface)
                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "可搜地点，也可拖动地图调整定位点",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "关闭",
                            tint = TextSecondary,
                        )
                    }
                }

                // Manual keyword search bar (zero live typing autocomplete)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BgSurface)
                        .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GpInputField(
                        value = searchKeyword,
                        onValueChange = {
                            searchKeyword = it
                            if (it.isBlank()) {
                                showSearchPanel = false
                                searchResults = emptyList()
                                searchError = null
                                hasSearched = false
                            }
                        },
                        placeholder = "输入地标/地铁站/商圈后搜索",
                        leadingIcon = Icons.Outlined.Search,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runKeywordSearch() }),
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 58.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(RadiusControl))
                            .clickable(enabled = !isSearching, onClick = runKeywordSearch),
                        shape = RoundedCornerShape(RadiusControl),
                        color = InkPrimary,
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                            } else {
                                Text(
                                    text = "搜索",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                // Map area with fixed center pin
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val container = InterceptProofMapContainer(ctx, mapView)
                            val aMap = mapView.map
                            aMapRef = aMap
                            aMap.uiSettings?.apply {
                                isZoomControlsEnabled = false
                                isCompassEnabled = false
                                isScaleControlsEnabled = true
                            }
                            aMap.moveCamera(
                                CameraUpdateFactory.newLatLngZoom(
                                    LatLng(startLat, startLng),
                                    startZoom,
                                ),
                            )
                            aMap.setOnCameraChangeListener(
                                object : AMap.OnCameraChangeListener {
                                    override fun onCameraChange(position: CameraPosition?) {
                                        isMoving = true
                                    }

                                    override fun onCameraChangeFinish(position: CameraPosition?) {
                                        isMoving = false
                                        val target = position?.target ?: return
                                        if (target.latitude.isFinite() && target.longitude.isFinite()) {
                                            selectedLat = target.latitude
                                            selectedLng = target.longitude
                                            val currentCandidate = selectedCandidate
                                            if (currentCandidate != null) {
                                                val movedAway =
                                                    abs(target.latitude - currentCandidate.gcj02Lat) > 0.00045 ||
                                                        abs(target.longitude - currentCandidate.gcj02Lng) > 0.00045
                                                if (movedAway) {
                                                    selectedCandidate = null
                                                }
                                            }
                                        }
                                    }
                                },
                            )
                            container
                        },
                    )

                    // Subtle ground dot at exact center
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(TextPrimary.copy(alpha = 0.35f)),
                    )

                    // Fixed crosshair pin whose tip touches exact map center
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = HeroAccent,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = if (isMoving) (-26).dp else (-20).dp)
                            .size(42.dp),
                    )

                    // Floating keyword search results overlay
                    if (showSearchPanel) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .heightIn(max = 220.dp),
                            shape = RoundedCornerShape(RadiusCard),
                            color = BgSurface,
                            border = BorderStroke(1.dp, BorderHairline),
                            shadowElevation = 2.dp,
                        ) {
                            when {
                                isSearching -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = InkPrimary,
                                        )
                                        Text(
                                            text = "正在搜索「$lastSearchedKeyword」…",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                        )
                                    }
                                }
                                searchError != null -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = searchError.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = DangerFg,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(
                                            onClick = { showSearchPanel = false },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "关闭搜索结果",
                                                tint = TextMuted,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                                hasSearched && searchResults.isEmpty() -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "未找到「$lastSearchedKeyword」，可换个关键词或拖动地图",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(
                                            onClick = { showSearchPanel = false },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "关闭搜索结果",
                                                tint = TextMuted,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "搜索结果（点选后移动地图）",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted,
                                                modifier = Modifier.weight(1f),
                                            )
                                            IconButton(
                                                onClick = { showSearchPanel = false },
                                                modifier = Modifier.size(32.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Close,
                                                    contentDescription = "收起结果",
                                                    tint = TextMuted,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                        HorizontalDivider(
                                            thickness = 1.dp,
                                            color = BorderHairline,
                                        )
                                        LazyColumn(modifier = Modifier.fillMaxWidth()) {
                                            items(searchResults) { item ->
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            selectedCandidate = item
                                                            selectedLat = item.gcj02Lat
                                                            selectedLng = item.gcj02Lng
                                                            showSearchPanel = false
                                                            focusManager.clearFocus()
                                                            keyboardController?.hide()
                                                            aMapRef?.animateCamera(
                                                                CameraUpdateFactory.newLatLngZoom(
                                                                    LatLng(item.gcj02Lat, item.gcj02Lng),
                                                                    16f,
                                                                ),
                                                            )
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Text(
                                                        text = item.name,
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            fontWeight = FontWeight.SemiBold,
                                                        ),
                                                        color = TextPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    val sub = item.address.ifBlank { item.district }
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
                                                    modifier = Modifier.padding(horizontal = 12.dp),
                                                    thickness = 1.dp,
                                                    color = BorderHairline,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Floating recenter button
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(14.dp)
                            .size(48.dp),
                        shape = RoundedCornerShape(RadiusControl),
                        color = BgSurface,
                        border = BorderStroke(1.dp, BorderHairline),
                        shadowElevation = 1.dp,
                        tonalElevation = 0.dp,
                    ) {
                        IconButton(
                            onClick = {
                                if (isLocating) return@IconButton
                                if (LocationHelper.hasLocationPermission(context)) {
                                    animateToCurrentLocation()
                                } else {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                        ),
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (isLocating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = InkPrimary,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.MyLocation,
                                    contentDescription = "回到当前位置",
                                    tint = InkPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                // Bottom confirmation bar
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = BgSurface,
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = BorderHairline,
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    modifier = Modifier.size(36.dp),
                                    shape = RoundedCornerShape(RadiusControl),
                                    color = BgSubtle,
                                    border = BorderStroke(1.dp, BorderHairline),
                                    tonalElevation = 0.dp,
                                    shadowElevation = 0.dp,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.LocationOn,
                                            contentDescription = null,
                                            tint = InkPrimary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = displayTitle,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = displaySubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isResolvingName) TextMuted else TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            PrimaryActionButton(
                                text = "确认选点",
                                enabled = !isMoving,
                                onClick = {
                                    val chosen = selectedCandidate
                                    if (chosen != null) {
                                        onConfirm(chosen)
                                    } else {
                                        val finalDistrict = displayCity
                                        val finalName = resolvedPlaceName ?: "${finalDistrict}地图选点"
                                        val finalAddress = if (resolvedPlaceName != null) {
                                            "$finalDistrict · $finalName"
                                        } else {
                                            "$finalDistrict · 地图手动选点"
                                        }
                                        onConfirm(
                                            GeoCandidate(
                                                poiId = null,
                                                name = finalName,
                                                address = finalAddress,
                                                district = finalDistrict,
                                                gcj02Lat = selectedLat,
                                                gcj02Lng = selectedLng,
                                            ),
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp),
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                    }
                }
            }
        }
    }
}

private val FULL_PLUS_CODE_REGEX = Regex(
    "^[23456789CFGHJMPQRVWX]{4,8}\\+[23456789CFGHJMPQRVWX]{2,4}$",
    RegexOption.IGNORE_CASE,
)

private val COARSE_PLUS_CODE_REGEX = Regex(
    "^[23456789CFGHJMPQRVWX]{2,6}0{2,6}\\+$",
    RegexOption.IGNORE_CASE,
)

/**
 * Pure JVM check for Google Open Location Code (Plus Code) short/full strings
 * such as `6G79+VFM` or `8Q7X6G79+VF`, so they never leak as user-facing place names.
 */
internal fun isGooglePlusCode(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || !trimmed.contains('+')) return false
    return FULL_PLUS_CODE_REGEX.matches(trimmed) || COARSE_PLUS_CODE_REGEX.matches(trimmed)
}
