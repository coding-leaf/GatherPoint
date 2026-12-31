package com.gatherpoint.mvp.feature.assistant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DirectionsBike
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.DirectionsSubway
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gatherpoint.mvp.core.network.AiCommuteCardEventData
import com.gatherpoint.mvp.core.network.AiCommuteOptionItem
import com.gatherpoint.mvp.core.network.AiWeatherCardEventData
import com.gatherpoint.mvp.core.network.AiWeatherForecastDay
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BorderTintedSubtle
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.DangerBg
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.RadiusCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusTag
import com.gatherpoint.mvp.core.ui.ReceiptDashedDivider
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.monoTabularNums
import com.gatherpoint.mvp.core.ui.tabularNums
import java.util.Locale

// =========================================================================
// Pure JVM formatting helpers
// =========================================================================

internal fun formatCommuteDistance(meters: Int): String {
    if (meters <= 0) return ""
    return if (meters < 1000) {
        "${meters}m"
    } else {
        String.format(Locale.US, "%.1fkm", meters / 1000.0)
    }
}

internal fun formatCommuteCost(costYuan: Double?): String? {
    if (costYuan == null || !costYuan.isFinite() || costYuan <= 0.0) return null
    return if (costYuan % 1.0 == 0.0) {
        "¥${costYuan.toInt()}"
    } else {
        String.format(Locale.US, "¥%.1f", costYuan)
    }
}

internal fun formatForecastShortDate(rawDate: String): String {
    val trimmed = rawDate.trim()
    val parts = trimmed.split("-")
    return if (parts.size == 3 && parts[1].length == 2 && parts[2].length == 2) {
        "${parts[1]}-${parts[2]}"
    } else {
        trimmed
    }
}

internal fun hasValidCommuteCoords(lat: Double?, lng: Double?): Boolean {
    if (lat == null || lng == null) return false
    if (!lat.isFinite() || !lng.isFinite()) return false
    if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return false
    return lat != 0.0 || lng != 0.0
}

internal fun canNavigateCommuteCard(card: AiCommuteCardEventData): Boolean {
    return hasValidCommuteCoords(card.destGcj02Lat, card.destGcj02Lng) || !card.amapNavUri.isNullOrBlank()
}

// =========================================================================
// Weather Rich Card (Current + Alerts + Advice + 7-Day Forecast Strip)
// =========================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantWeatherCard(
    card: AiWeatherCardEventData,
    modifier: Modifier = Modifier,
) {
    val ext = GatherPointThemeTokens.extendedColors
    val borderColor = when {
        card.alerts.isNotEmpty() -> DangerFg.copy(alpha = 0.28f)
        card.isRainyOrExtreme -> ext.warnFg.copy(alpha = 0.28f)
        else -> BorderHairline
    }

    Surface(
        shape = RoundedCornerShape(RadiusCard),
        color = BgCanvas,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Header row: icon + city/condition + big tabular temp
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(RadiusControl))
                        .background(if (card.isRainyOrExtreme) ext.warnBg else BrandTint)
                        .border(1.dp, BorderTintedSubtle, RoundedCornerShape(RadiusControl)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = weatherIconFor(card.text, card.isRainyOrExtreme),
                        contentDescription = null,
                        tint = if (card.isRainyOrExtreme) ext.warnFg else BrandPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = card.city,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (card.isStale) {
                            WarmPill(text = "缓存", tone = WarmPillTone.Subtle)
                        }
                    }
                    Text(
                        text = card.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = "${card.tempC}°C",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 24.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                    ).monoTabularNums(),
                    color = TextPrimary,
                )
            }

            // Wind / Precip / Rainy chips
            val hasWind = !card.windScale.isNullOrBlank()
            val hasPrecip = card.precipMm > 0.0
            if (hasWind || hasPrecip || card.isRainyOrExtreme) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (hasWind) {
                        val rawWind = card.windScale!!.trim()
                        val windLabel = if (rawWind.contains("级") || rawWind.contains("风")) rawWind else "${rawWind}级风"
                        WarmPill(
                            text = windLabel,
                            tone = WarmPillTone.Subtle,
                            leadingIcon = Icons.Outlined.Air,
                        )
                    }
                    if (hasPrecip) {
                        WarmPill(
                            text = String.format(Locale.US, "降水 %.1fmm", card.precipMm),
                            tone = WarmPillTone.Warn,
                            leadingIcon = Icons.Outlined.Grain,
                        )
                    }
                    if (card.isRainyOrExtreme && !hasPrecip) {
                        WarmPill(
                            text = "留意降水或天气变化",
                            tone = WarmPillTone.Warn,
                            leadingIcon = Icons.Outlined.Umbrella,
                        )
                    }
                }
            }

            // Active alerts warning bar
            if (card.alerts.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(RadiusControl))
                        .background(DangerBg)
                        .border(1.dp, BorderTintedSubtle, RoundedCornerShape(RadiusControl))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Warning,
                        contentDescription = null,
                        tint = DangerFg,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(15.dp),
                    )
                    Text(
                        text = card.alerts.joinToString("；"),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = DangerFg,
                    )
                }
            }

            // Clothing / umbrella advice
            if (card.advice.isNotBlank()) {
                Text(
                    text = card.advice,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                )
            }

            // Horizontal 7-day forecast chips
            if (card.dailyForecast.isNotEmpty()) {
                ReceiptDashedDivider()
                Text(
                    text = "未来 ${card.dailyForecast.size} 天预报",
                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                    color = TextSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    card.dailyForecast.forEach { day ->
                        ForecastDayChip(day = day)
                    }
                }
            }
        }
    }
}

@Composable
private fun ForecastDayChip(day: AiWeatherForecastDay) {
    val ext = GatherPointThemeTokens.extendedColors
    val chipBg = if (day.isRainy) Color(0xFFFFFBF2) else BgSurface
    val chipBorder = if (day.isRainy) ext.warnFg.copy(alpha = 0.35f) else BorderHairline

    Surface(
        shape = RoundedCornerShape(RadiusControl),
        color = chipBg,
        border = BorderStroke(1.dp, chipBorder),
        modifier = Modifier.width(80.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = formatForecastShortDate(day.date),
                style = MaterialTheme.typography.labelSmall.monoTabularNums(),
                color = TextMuted,
                maxLines = 1,
            )
            Text(
                text = day.weekdayLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                maxLines = 1,
            )

            val tag = day.dayTag?.trim()?.takeIf { it.isNotEmpty() }
            if (tag != null) {
                val (tagBg, tagFg) = when {
                    tag.contains("班") -> ext.warnBg to ext.warnFg
                    tag.contains("假") || tag.contains("休") -> ext.safeBg to ext.safeFg
                    else -> BrandTint to BrandPrimary
                }
                Box(
                    modifier = Modifier
                        .background(tagBg, RoundedCornerShape(RadiusTag))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 13.sp),
                        color = tagFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(2.dp))
            }

            Icon(
                imageVector = weatherIconFor(day.textDay, day.isRainy),
                contentDescription = null,
                tint = if (day.isRainy) ext.warnFg else BrandPrimary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = day.textDay,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${day.tempMin}°~${day.tempMax}°",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold).monoTabularNums(),
                color = TextPrimary,
                maxLines = 1,
            )
            if (day.precipMm > 0.0) {
                Text(
                    text = String.format(Locale.US, "%.1fmm", day.precipMm),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp).monoTabularNums(),
                    color = ext.warnFg,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun weatherIconFor(text: String, isRainy: Boolean): ImageVector {
    val clean = text.trim()
    return when {
        clean.contains("雨") || clean.contains("雷") || isRainy -> Icons.Outlined.Umbrella
        clean.contains("云") || clean.contains("阴") || clean.contains("雾") || clean.contains("霾") -> Icons.Outlined.Cloud
        else -> Icons.Outlined.WbSunny
    }
}

// =========================================================================
// Commute Comparison & One-Tap Navigation Rich Card
// =========================================================================

@Composable
fun AssistantCommuteCard(
    card: AiCommuteCardEventData,
    onNavigate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = GatherPointThemeTokens.extendedColors
    val isNavOnly = card.navigationOnly || card.originName.isNullOrBlank()
    val headerOverline = if (isNavOnly) "目的地 · ${card.city}" else "路线对比 · ${card.city}"
    val headerTitle = if (isNavOnly) card.destName else "${card.originName} → ${card.destName}"
    val navEnabled = canNavigateCommuteCard(card)

    Surface(
        shape = RoundedCornerShape(RadiusCard),
        color = BgCanvas,
        border = BorderStroke(1.dp, BorderHairline),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(RadiusControl))
                        .background(BrandTint)
                        .border(1.dp, BorderTintedSubtle, RoundedCornerShape(RadiusControl)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isNavOnly) Icons.Outlined.Place else Icons.Outlined.Navigation,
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
                        text = headerOverline,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (card.options.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(RadiusControl),
                    color = BgSurface,
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        card.options.forEachIndexed { index, option ->
                            if (index > 0) {
                                ReceiptDashedDivider(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                )
                            }
                            CommuteOptionRow(option = option)
                        }
                    }
                }
            }

            PrimaryActionButton(
                text = "一键导航",
                leadingIcon = Icons.Outlined.Navigation,
                enabled = navEnabled,
                onClick = onNavigate,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CommuteOptionRow(option: AiCommuteOptionItem) {
    val icon = when (option.mode.uppercase(Locale.US)) {
        "DRIVING", "TAXI" -> Icons.Outlined.DirectionsCar
        "TRANSIT" -> Icons.Outlined.DirectionsSubway
        "BICYCLING", "EBIKE" -> Icons.Outlined.DirectionsBike
        "WALKING" -> Icons.Outlined.DirectionsWalk
        else -> Icons.Outlined.Navigation
    }
    val distanceText = formatCommuteDistance(option.distanceMeters)
    val costText = formatCommuteCost(option.costYuan)
    val metaLine = buildList {
        if (distanceText.isNotEmpty()) add(distanceText)
        if (costText != null) add(costText)
    }.joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(RadiusControl))
                .background(BgSubtle)
                .border(1.dp, BorderHairline, RoundedCornerShape(RadiusControl)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(16.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = option.modeLabel,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!option.summary.isNullOrBlank()) {
                Text(
                    text = option.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${option.durationMinutes} 分钟",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold).tabularNums(),
                color = BrandPrimary,
                maxLines = 1,
            )
            if (metaLine.isNotEmpty()) {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelSmall.monoTabularNums(),
                    color = TextMuted,
                    maxLines = 1,
                )
            }
        }
    }
}
