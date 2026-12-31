package com.gatherpoint.mvp.feature.travel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.GeoSearchRequest
import com.gatherpoint.mvp.core.network.WeatherAlertItem
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.QuickPlaceSlot
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusDialog
import com.gatherpoint.mvp.core.ui.ReceiptDashedDivider
import com.gatherpoint.mvp.core.ui.SavedQuickPlace
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun hotKeywordsForCity(city: String): List<String> {
    return when (normalizeCityKey(city)) {
        "杭州" -> listOf("湖滨银泰", "武林广场", "城西银泰", "滨江天街")
        "上海" -> listOf("人民广场", "陆家嘴", "静安寺", "徐家汇")
        "北京" -> listOf("三里屯", "国贸", "中关村", "西单")
        else -> listOf("市中心", "万达广场", "火车站", "地铁站")
    }
}

@Composable
internal fun ManageQuickPlaceDialog(
    slot: QuickPlaceSlot,
    saved: SavedQuickPlace,
    onSetAsDestination: () -> Unit,
    onSearchReplace: () -> Unit,
    onMapReplace: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dialogShape = RoundedCornerShape(RadiusDialog)
    AlertDialog(
        onDismissRequest = onDismiss,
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
                    onClick = onSetAsDestination,
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = Icons.Outlined.LocationOn,
                )
                SecondaryActionButton(
                    text = "搜索更换位置",
                    onClick = onSearchReplace,
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = Icons.Outlined.Search,
                )
                SecondaryActionButton(
                    text = "地图重选位置",
                    onClick = onMapReplace,
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = Icons.Outlined.Map,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onClear,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(text = "清除", color = DangerFg)
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(text = "完成", color = BrandPrimary)
            }
        },
    )
}

@Composable
internal fun WeatherAlertDetailDialog(
    alert: WeatherAlertItem,
    onDismiss: () -> Unit,
) {
    val dialogShape = RoundedCornerShape(RadiusDialog)
    AlertDialog(
        onDismissRequest = onDismiss,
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
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(text = "知道了", color = BrandPrimary)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LandmarkSearchDialog(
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
