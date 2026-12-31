package com.gatherpoint.mvp.feature.travel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EvStation
import androidx.compose.material.icons.outlined.LocalParking
import androidx.compose.material.icons.outlined.LocalPharmacy
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Wc
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.NearbyAnchorType
import com.gatherpoint.mvp.core.network.NearbyCategory
import com.gatherpoint.mvp.core.network.NearbyFacilityItem
import com.gatherpoint.mvp.core.network.TravelNearbyResponse
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GpSegmentedSwitch
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.ReceiptDashedDivider
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.monoTabularNums
import com.gatherpoint.mvp.core.ui.tabularNums
import kotlin.math.max
import kotlin.math.roundToInt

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
internal fun NearbyAmenitiesSection(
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

        // 4-column equal-width grid — warm canvas tint lifts cleanly against white PorcelainCard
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
                        .defaultMinSize(minHeight = 54.dp)
                        .clip(tileShape)
                        .clickable { onSelectCategory(meta.category) },
                    color = if (isSelected) InkPrimary else BgCanvas,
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
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp),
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
                                .defaultMinSize(minHeight = 36.dp),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = formatDistance(item.distanceMeters),
                        style = MaterialTheme.typography.bodySmall.monoTabularNums(),
                        color = BrandPrimary,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = "· 步行 ${max(1, (item.walkSeconds / 60f).roundToInt())} 分钟",
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = TextSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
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
                .defaultMinSize(minWidth = 52.dp, minHeight = 34.dp)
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
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Navigation,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "导航",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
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
