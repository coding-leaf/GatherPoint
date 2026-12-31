package com.gatherpoint.mvp.feature.travel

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
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.DirectionsBike
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.DirectionsTransit
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.ElectricBike
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalTaxi
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.network.CommuteMode
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.TravelCommuteOption
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.DangerBg
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.HeroAccent
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.QUICK_PLACE_SLOTS
import com.gatherpoint.mvp.core.ui.QUICK_SLOT_HOME
import com.gatherpoint.mvp.core.ui.QUICK_SLOT_SCHOOL
import com.gatherpoint.mvp.core.ui.QUICK_SLOT_WORK
import com.gatherpoint.mvp.core.ui.QuickPlaceSlot
import com.gatherpoint.mvp.core.ui.RadiusCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.ReceiptDashedDivider
import com.gatherpoint.mvp.core.ui.SafeBg
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.SavedQuickPlace
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.WarnFg
import com.gatherpoint.mvp.core.ui.monoTabularNums
import com.gatherpoint.mvp.core.ui.tabularNums
import kotlin.math.max

@Composable
internal fun InvitePartyPillButton(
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
internal fun CommuteInputCard(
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
    val canCompare = originPlace != null && destinationPlace != null

    PorcelainCard(
        contentPadding = PaddingValues(12.dp),
    ) {
        QuickPlacesBar(
            currentCity = currentCity,
            pinnedPlaces = pinnedPlaces,
            onQuickPlaceClick = onQuickPlaceClick,
            onQuickPlaceManage = onQuickPlaceManage,
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Crisp A→B route box with explicit 8.dp gap before exact-sized swap Surface (zero overlap)
        val routeCardShape = RoundedCornerShape(RadiusCard)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(routeCardShape)
                .background(BgCanvas)
                .border(1.dp, BorderHairline, routeCardShape)
                .padding(start = 10.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
            ) {
                RouteEndpointRow(
                    dotColor = SafeFg,
                    showConnectorAbove = false,
                    showConnectorBelow = true,
                    value = originPlace?.name,
                    placeholder = if (isLocating) "正在定位…" else "输入出发地/商圈",
                    placeholderTint = if (locationFailed && !isLocating) WarnFg else TextMuted,
                    onRowClick = onPickOrigin,
                    trailingIcon = Icons.Outlined.MyLocation,
                    trailingLabel = if (isLocating) "定位中" else "定位",
                    trailingLoading = isLocating,
                    trailingContentDescription = "定位当前位置",
                    onTrailingClick = onLocateOrigin,
                )
                ReceiptDashedDivider(
                    modifier = Modifier.padding(start = 20.dp, end = 2.dp),
                )
                RouteEndpointRow(
                    dotColor = HeroAccent,
                    showConnectorAbove = true,
                    showConnectorBelow = false,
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

            // Explicit fixed Surface (avoids M3 IconButton 48.dp min-size leftward overflow)
            val swapShape = RoundedCornerShape(RadiusControl)
            Surface(
                modifier = Modifier
                    .size(width = 36.dp, height = 56.dp)
                    .clip(swapShape)
                    .clickable(enabled = canSwap, role = Role.Button, onClick = onSwap),
                shape = swapShape,
                color = if (canSwap) BgSurface else BgSubtle.copy(alpha = 0.6f),
                border = BorderStroke(
                    1.dp,
                    if (canSwap) BorderHairline else BorderHairline.copy(alpha = 0.55f),
                ),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.SwapVert,
                        contentDescription = "互换起终点",
                        tint = if (canSwap) TextSecondary else TextMuted.copy(alpha = 0.45f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (canCompare || isComparing) {
            PrimaryActionButton(
                text = if (isComparing) "路线比价中…" else "查路线与估价",
                onClick = onCompare,
                enabled = canCompare && !isComparing,
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = if (isComparing) null else Icons.Outlined.Search,
            )
        } else {
            val guideShape = RoundedCornerShape(RadiusControl)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 42.dp),
                shape = guideShape,
                color = BgCanvas,
                border = BorderStroke(1.dp, BorderHairline),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "选好起终点，查看路线与估价",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun RouteEndpointRow(
    dotColor: Color,
    showConnectorAbove: Boolean,
    showConnectorBelow: Boolean,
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
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 42.dp)
                .clip(RoundedCornerShape(RadiusControl))
                .clickable(onClick = onRowClick)
                .padding(end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .width(9.dp)
                    .height(42.dp),
            ) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val dotRadius = 4.dp.toPx()
                val gap = 3.dp.toPx()
                val dashEffect = PathEffect.dashPathEffect(
                    floatArrayOf(2.5.dp.toPx(), 2.dp.toPx()),
                    0f,
                )
                val lineColor = BorderHairline
                val lineStroke = 1.2.dp.toPx()

                if (showConnectorAbove) {
                    drawLine(
                        color = lineColor,
                        start = Offset(cx, 0f),
                        end = Offset(cx, cy - dotRadius - gap),
                        strokeWidth = lineStroke,
                        pathEffect = dashEffect,
                    )
                }
                if (showConnectorBelow) {
                    drawLine(
                        color = lineColor,
                        start = Offset(cx, cy + dotRadius + gap),
                        end = Offset(cx, size.height),
                        strokeWidth = lineStroke,
                        pathEffect = dashEffect,
                    )
                }
                drawCircle(
                    color = dotColor,
                    radius = dotRadius,
                    center = Offset(cx, cy),
                )
            }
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
        }

        val trailingShape = RoundedCornerShape(RadiusControl)
        Surface(
            modifier = Modifier
                .defaultMinSize(minHeight = 28.dp)
                .clip(trailingShape)
                .clickable(enabled = !trailingLoading, onClick = onTrailingClick),
            color = BgSurface,
            border = BorderStroke(1.dp, BorderHairline),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            shape = trailingShape,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (trailingLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.6.dp,
                        color = InkPrimary,
                    )
                } else {
                    Icon(
                        imageVector = trailingIcon,
                        contentDescription = trailingContentDescription,
                        tint = TextPrimary,
                        modifier = Modifier.size(13.dp),
                    )
                }
                Text(
                    text = trailingLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "常用",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                        .defaultMinSize(minHeight = 34.dp)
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
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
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
                            modifier = Modifier.size(13.dp),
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
internal fun RecommendedCommuteCard(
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
internal fun CompactAlternativeRow(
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
internal fun InlineNoticeCard(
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

private fun TextStyle.metricNums(text: String): TextStyle {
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
