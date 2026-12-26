package com.gatherpoint.mvp.core.ui

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.network.GatherPointJson
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

/**
 * Local persistent store for recently selected cities across the app.
 */
class RecentCitiesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun loadRecentCities(maxItems: Int = DEFAULT_MAX_RECENT): List<String> {
        val raw = prefs.getString(KEY_RECENT_CITIES, null) ?: return emptyList()
        return runCatching {
            GatherPointJson.decodeFromString<List<String>>(raw)
                .map { LocationHelper.ensureCitySuffix(it) }
                .filter { it.isNotBlank() }
                .distinct()
                .take(maxItems)
        }.getOrDefault(emptyList())
    }

    fun recordRecentCity(city: String, maxItems: Int = DEFAULT_MAX_RECENT): List<String> {
        val normalized = LocationHelper.ensureCitySuffix(city)
        if (normalized.isBlank()) return loadRecentCities(maxItems)
        val updated = (listOf(normalized) + loadRecentCities(maxItems).filterNot { it == normalized })
            .take(maxItems)
        prefs.edit().putString(KEY_RECENT_CITIES, GatherPointJson.encodeToString(updated)).apply()
        return updated
    }

    private companion object {
        const val PREFS_NAME = "gatherpoint_recent_cities"
        const val KEY_RECENT_CITIES = "recent_cities_json"
        const val DEFAULT_MAX_RECENT = 8
    }
}

/**
 * Shared nationwide city picker ModalBottomSheet (zero API quota usage).
 * Features instant Chinese/pinyin/initials search, one-tap GPS location,
 * recent + hot 4-column grids, A–Z grouped list, and right-side letter index.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CityPickerSheet(
    currentCity: String,
    onSelectCity: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "选择城市",
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val recentStore = remember(context) { RecentCitiesStore(context) }

    val normalizedCurrent = remember(currentCity) { LocationHelper.ensureCitySuffix(currentCity) }
    var searchQuery by remember { mutableStateOf("") }
    var recentCities by remember(recentStore) { mutableStateOf(recentStore.loadRecentCities()) }

    var isLocating by remember { mutableStateOf(false) }
    var locatedCity by remember { mutableStateOf<String?>(null) }
    var locationMessage by remember { mutableStateOf<String?>(null) }

    val groupedCities = remember { chinaCitiesGroupedByLetter() }
    val searchResults = remember(searchQuery) { searchChinaCities(searchQuery) }
    val listState = rememberLazyListState()

    val selectAndClose: (String) -> Unit = { rawCity ->
        val standard = LocationHelper.ensureCitySuffix(rawCity)
        if (standard.isNotBlank()) {
            recentCities = recentStore.recordRecentCity(standard)
            onSelectCity(standard)
        }
        onDismiss()
    }

    val runAutoLocate: () -> Unit = {
        scope.launch {
            isLocating = true
            locationMessage = null
            val result = LocationHelper.fetchCurrentLocation(
                context = context,
                fallbackCity = normalizedCurrent,
            )
            isLocating = false
            val detected = result.detectedCity
                ?.takeIf { result.isFromRealLocation && it.isNotBlank() }
                ?.let { LocationHelper.ensureCitySuffix(it) }
            if (detected != null) {
                locatedCity = detected
                locationMessage = null
            } else {
                locatedCity = null
                locationMessage = result.fallbackReason ?: "暂未获取到当前位置，请直接搜索或点选"
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants.values.any { it }
        if (granted) {
            runAutoLocate()
        } else {
            locatedCity = null
            locationMessage = "未授予定位权限，可直接搜索或从下方点选"
        }
    }

    // Compute LazyColumn item indices for each A–Z group header when not searching
    val headerItemsCount = 1 + (if (recentCities.isNotEmpty()) 1 else 0) + 1 // locate + recent? + hot
    val letterIndexMap = remember(groupedCities, recentCities.isNotEmpty()) {
        val map = LinkedHashMap<Char, Int>()
        var cursor = headerItemsCount
        for ((letter, cities) in groupedCities) {
            map[letter] = cursor
            cursor += 1 + cities.size // letter header + city rows
        }
        map
    }
    val indexLetters = remember(groupedCities) { groupedCities.map { it.first } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgSurface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = WarmOutlineVariant) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding(),
        ) {
            GpSheetHeader(
                title = title,
                subtitle = if (normalizedCurrent.isNotBlank()) "当前：$normalizedCurrent" else null,
                onDismiss = onDismiss,
            )

            GpInputField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "搜索城市名或拼音（如 宁波 / nb）",
                leadingIcon = Icons.Rounded.Search,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )

            if (searchQuery.isNotBlank()) {
                if (searchResults.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(24.dp),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "未找到「${searchQuery.trim()}」",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary,
                            )
                            Text(
                                text = "可尝试输入简称、全拼或首字母，如 成都 / chengdu / cd",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        items(
                            items = searchResults,
                            key = { "${it.province}_${it.name}" },
                        ) { item ->
                            CityListRow(
                                city = item,
                                isSelected = item.name == normalizedCurrent,
                                onClick = { selectAndClose(item.name) },
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(end = 26.dp, bottom = 20.dp),
                    ) {
                        // 1. One-tap current location card
                        item(key = "section_locate") {
                            CurrentLocationCityCard(
                                locatedCity = locatedCity,
                                currentCity = normalizedCurrent,
                                isLocating = isLocating,
                                message = locationMessage,
                                onLocateClick = {
                                    if (isLocating) return@CurrentLocationCityCard
                                    if (LocationHelper.hasLocationPermission(context)) {
                                        runAutoLocate()
                                    } else {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                            ),
                                        )
                                    }
                                },
                                onSelectLocated = { cityName -> selectAndClose(cityName) },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }

                        // 2. Recent cities 4-column grid
                        if (recentCities.isNotEmpty()) {
                            item(key = "section_recent") {
                                CityGridSection(
                                    sectionTitle = "最近使用",
                                    cities = recentCities,
                                    selectedCity = normalizedCurrent,
                                    onSelect = selectAndClose,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }

                        // 3. Hot cities 4-column grid
                        item(key = "section_hot") {
                            CityGridSection(
                                sectionTitle = "热门城市",
                                cities = HOT_CHINA_CITIES,
                                selectedCity = normalizedCurrent,
                                onSelect = selectAndClose,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }

                        // 4. A–Z nationwide city directory
                        for ((letter, cities) in groupedCities) {
                            item(key = "header_$letter") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(BgCanvas)
                                        .padding(horizontal = 16.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = letter.toString(),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = TextSecondary,
                                    )
                                }
                            }
                            items(
                                items = cities,
                                key = { "${letter}_${it.province}_${it.name}" },
                            ) { item ->
                                CityListRow(
                                    city = item,
                                    isSelected = item.name == normalizedCurrent,
                                    onClick = { selectAndClose(item.name) },
                                )
                            }
                        }
                    }

                    // Right-side A–Z quick index rail
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 2.dp, top = 8.dp, bottom = 8.dp)
                            .width(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        indexLetters.forEach { letter ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .defaultMinSize(minHeight = 16.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        val targetIndex = letterIndexMap[letter] ?: return@clickable
                                        scope.launch {
                                            listState.scrollToItem(targetIndex)
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = letter.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = BrandPrimary,
                                    maxLines = 1,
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
private fun CurrentLocationCityCard(
    locatedCity: String?,
    currentCity: String,
    isLocating: Boolean,
    message: String?,
    onLocateClick: () -> Unit,
    onSelectLocated: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isAlreadyCurrent = !locatedCity.isNullOrBlank() && locatedCity == currentCity
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                enabled = !isLocating && !isAlreadyCurrent,
                role = Role.Button,
                onClick = {
                    if (!locatedCity.isNullOrBlank()) {
                        onSelectLocated(locatedCity)
                    } else {
                        onLocateClick()
                    }
                },
            ),
        shape = RoundedCornerShape(12.dp),
        color = BgCanvas,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (!locatedCity.isNullOrBlank()) SafeBg else BrandTint),
                contentAlignment = Alignment.Center,
            ) {
                if (isLocating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = BrandPrimary,
                    )
                } else {
                    Icon(
                        imageVector = if (!locatedCity.isNullOrBlank()) Icons.Rounded.LocationOn else Icons.Rounded.MyLocation,
                        contentDescription = null,
                        tint = if (!locatedCity.isNullOrBlank()) SafeFg else BrandPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = when {
                        isLocating -> "正在定位当前城市…"
                        !locatedCity.isNullOrBlank() -> locatedCity
                        else -> "定位当前城市"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!message.isNullOrBlank()) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (isAlreadyCurrent) {
                    Text(
                        text = "当前定位 · 已选用",
                        style = MaterialTheme.typography.bodySmall,
                        color = SafeFg,
                        maxLines = 1,
                    )
                } else if (!locatedCity.isNullOrBlank()) {
                    Text(
                        text = "当前定位 · 点击切换",
                        style = MaterialTheme.typography.bodySmall,
                        color = SafeFg,
                        maxLines = 1,
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(enabled = !isLocating, onClick = onLocateClick),
                shape = RoundedCornerShape(999.dp),
                color = BgSurface,
            ) {
                Text(
                    text = if (locatedCity.isNullOrBlank()) "定位" else "重新定位",
                    style = MaterialTheme.typography.labelMedium,
                    color = BrandPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun CityGridSection(
    sectionTitle: String,
    cities: List<String>,
    selectedCity: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = sectionTitle,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
        )
        val rows = remember(cities) { cities.chunked(4) }
        rows.forEach { rowCities ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowCities.forEach { cityName ->
                    val standard = LocationHelper.ensureCitySuffix(cityName)
                    val display = remember(standard) {
                        findChinaCity(standard)?.shortName ?: standard.removeSuffix("市")
                    }
                    GpChoiceChip(
                        text = display,
                        selected = standard == selectedCity,
                        onClick = { onSelect(standard) },
                        modifier = Modifier.weight(1f),
                        minHeight = 40.dp,
                        cornerRadius = 10.dp,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
                repeat(4 - rowCities.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CityListRow(
    city: ChinaCity,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clickable(
                    role = Role.Button,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = BrandPrimary.copy(alpha = 0.08f)),
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = city.name,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (isSelected) BrandPrimary else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = city.province,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "已选中",
                    tint = BrandPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            thickness = 0.5.dp,
            color = GatherPointThemeTokens.extendedColors.dividerSubtle,
        )
    }
}
