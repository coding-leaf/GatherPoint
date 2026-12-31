package com.gatherpoint.mvp.feature.travel

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gatherpoint.mvp.core.network.AirQualitySummary
import com.gatherpoint.mvp.core.network.HourlyWeatherSummary
import com.gatherpoint.mvp.core.network.LifeIndexItem
import com.gatherpoint.mvp.core.network.MinutelyPrecipBar
import com.gatherpoint.mvp.core.network.TravelBriefingResponse
import com.gatherpoint.mvp.core.network.WeatherAlertItem
import com.gatherpoint.mvp.core.network.WeatherAlertSeverity
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.DangerBg
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.HeroAccent
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusTag
import com.gatherpoint.mvp.core.ui.ReceiptDashedDivider
import com.gatherpoint.mvp.core.ui.SafeBg
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarnBg
import com.gatherpoint.mvp.core.ui.WarnFg
import com.gatherpoint.mvp.core.ui.monoTabularNums
import com.gatherpoint.mvp.core.ui.tabularNums
import kotlin.math.max
import kotlin.math.roundToInt

private val HolidayBlushBg = Color(0xFFFFF7F2)
private val ControlHeight = 40.dp

internal fun formatTravelBriefTempRange(hourly: HourlyWeatherSummary?): String? {
    if (hourly == null || !hourly.minTempC.isFinite() || !hourly.maxTempC.isFinite()) return null
    return "${hourly.minTempC.roundToInt()}°~${hourly.maxTempC.roundToInt()}°"
}

internal fun formatTravelConditionMeta(
    feelsLikeC: Int?,
    humidityPct: Int?,
    windDir: String?,
    windScale: String?,
): String = buildList {
    feelsLikeC?.let { add("体感 ${it}°") }
    humidityPct?.let { add("湿度 ${it}%") }
    val dir = windDir?.trim().orEmpty()
    val scale = windScale?.trim().orEmpty()
    val scaleText = when {
        scale.isEmpty() -> ""
        scale.endsWith("级") -> scale
        else -> "${scale}级"
    }
    when {
        dir.isNotEmpty() && scaleText.isNotEmpty() -> add("${dir}${scaleText}")
        scaleText.isNotEmpty() -> add("${scaleText}风")
        dir.isNotEmpty() -> add(dir)
    }
}.joinToString(" · ")

@Composable
internal fun TravelTopBar(
    city: String,
    holidayBadgeText: String?,
    hasUpcomingWindows: Boolean,
    isRefreshing: Boolean,
    onCityClick: () -> Unit,
    onHolidayClick: () -> Unit,
    onRefreshClick: () -> Unit,
) {
    val controlShape = RoundedCornerShape(RadiusControl)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Surface(
            modifier = Modifier.height(ControlHeight).weight(1f, fill = false).clip(controlShape).clickable(onClick = onCityClick),
            color = BgSurface,
            border = BorderStroke(1.dp, BorderHairline),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            shape = controlShape,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = HeroAccent, modifier = Modifier.size(16.dp))
                Text(city, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "切换城市", tint = TextSecondary, modifier = Modifier.size(16.dp))
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val isNoteworthy = isNoteworthyHolidayBadge(holidayBadgeText)
            val holidayChipText = when {
                isNoteworthy -> holidayBadgeText!!.trim()
                hasUpcomingWindows -> "近14天休假"
                else -> null
            }
            if (holidayChipText != null) {
                val holidayBg = if (isNoteworthy) HolidayBlushBg else BgSurface
                val holidayBorder = if (isNoteworthy) HeroAccent.copy(alpha = 0.40f) else BorderHairline
                val holidayFg = if (isNoteworthy) HeroAccent else TextSecondary
                Surface(
                    shape = controlShape,
                    color = holidayBg,
                    border = BorderStroke(1.dp, holidayBorder),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier.height(ControlHeight).clip(controlShape).clickable(onClick = onHolidayClick),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                        Text(
                            text = "$holidayChipText ▾",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isNoteworthy) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = holidayFg,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.size(ControlHeight).clip(controlShape).clickable(enabled = !isRefreshing, onClick = onRefreshClick),
                color = BgSurface,
                border = BorderStroke(1.dp, BorderHairline),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                shape = controlShape,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isRefreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = HeroAccent)
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = "刷新天气", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun OutingDecisionCard(
    briefing: TravelBriefingResponse?,
    isLoading: Boolean,
    errorMessage: String?,
    freshnessLabel: String?,
    isIndicesExpanded: Boolean,
    onToggleIndices: () -> Unit,
    onAlertClick: (WeatherAlertItem) -> Unit,
    onRetry: () -> Unit,
) {
    PorcelainCard(contentPadding = PaddingValues(0.dp)) {
        if (briefing == null && isLoading) {
            WeatherLoadingSkeleton()
            return@PorcelainCard
        }

        if (briefing == null && errorMessage != null) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = TextMuted, modifier = Modifier.size(20.dp))
                    Text(errorMessage, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                SecondaryActionButton(text = "重新加载", onClick = onRetry, leadingIcon = Icons.Outlined.Refresh)
            }
            return@PorcelainCard
        }

        if (briefing == null) {
            WeatherLoadingSkeleton()
            return@PorcelainCard
        }

        val tempRangeText = remember(briefing.hourlySummary) { formatTravelBriefTempRange(briefing.hourlySummary) }
        val compactDateText = remember(briefing.queryDate) { formatShortQueryDate(briefing.queryDate) }
        val headerSubLabel = remember(compactDateText, freshnessLabel) {
            buildList {
                if (compactDateText.isNotEmpty()) add(compactDateText)
                freshnessLabel?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            }.joinToString(" · ")
        }

        // 1. Top micro-header strip ("今日出行单")
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "今日出行单",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
                if (headerSubLabel.isNotEmpty()) {
                    Text(
                        text = headerSubLabel,
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (tempRangeText != null) {
                    Text(
                        text = tempRangeText,
                        style = MaterialTheme.typography.labelMedium.monoTabularNums(),
                        color = TextSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                briefing.aqi?.let { AqiCompactPill(aqi = it) }
            }
        }
        ReceiptDashedDivider(modifier = Modifier.padding(horizontal = 14.dp))

        val primaryAlert = briefing.alerts.firstOrNull()
        val hasPrecipBars = briefing.minutelyBars.isNotEmpty()
        val hasAnyRain = remember(briefing.minutelyBars) { briefing.minutelyBars.any { it.precipMm > 0.0 || it.level > 0 } }
        val headlineCandidate = briefing.actionHeadline?.takeIf { it.isNotBlank() && !isDuplicateAlertHeadline(it, primaryAlert?.title) }
        val summaryCandidate = briefing.minutelySummary?.takeIf { it.isNotBlank() && !isDuplicateAlertHeadline(it, primaryAlert?.title) }
        val currentText = briefing.current?.text?.trim().orEmpty()
        val primaryConclusion = headlineCandidate ?: summaryCandidate ?: currentText.takeIf { it.isNotEmpty() } ?: "实时天气暂不可用"
        val secondaryHeadline = when {
            currentText.isEmpty() || primaryConclusion == currentText -> null
            isNoRainSummary(primaryConclusion) && hasPrecipBars && !hasAnyRain -> null
            else -> primaryConclusion
        }
        val showNoRainCheck = hasPrecipBars && !hasAnyRain
        val showSparkline = hasPrecipBars && hasAnyRain
        val conditionMeta = remember(briefing.current) {
            formatTravelConditionMeta(
                feelsLikeC = briefing.current?.feelsLikeC?.roundToInt(),
                humidityPct = briefing.current?.humidityPercent,
                windDir = briefing.current?.windDir,
                windScale = briefing.current?.windScale,
            )
        }

        // 2. Hero weather readout row
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val tempDisplay = briefing.current?.tempC?.let { "${it.roundToInt()}°" } ?: "--"
            Text(
                text = tempDisplay,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 36.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-1.1).sp,
                ).monoTabularNums(),
                color = TextPrimary,
                maxLines = 1,
                softWrap = false,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (currentText.isNotEmpty()) currentText else primaryConclusion,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!secondaryHeadline.isNullOrBlank()) {
                    Text(
                        text = secondaryHeadline,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 3. Always-visible telemetry + 2h rain row (feels-like/humidity/wind never suppressed)
        if (conditionMeta.isNotEmpty() || showNoRainCheck || showSparkline) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showSparkline) {
                    if (conditionMeta.isNotEmpty()) {
                        Text(conditionMeta, style = MaterialTheme.typography.bodySmall.tabularNums(), color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    PrecipitationSparkline(bars = briefing.minutelyBars)
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        if (conditionMeta.isNotEmpty()) {
                            Text(
                                text = conditionMeta,
                                style = MaterialTheme.typography.bodySmall.tabularNums(),
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                        if (showNoRainCheck) {
                            Spacer(modifier = Modifier.width(8.dp))
                            val rainShape = RoundedCornerShape(RadiusTag)
                            Row(
                                modifier = Modifier
                                    .background(SafeBg, rainShape)
                                    .border(1.dp, SafeFg.copy(alpha = 0.25f), rainShape)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = SafeFg, modifier = Modifier.size(12.dp))
                                Text(
                                    text = "未来2小时无雨",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = SafeFg,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Compact bordered alert strip (only when active warning exists)
        if (primaryAlert != null) {
            val isSevere = primaryAlert.severity == WeatherAlertSeverity.SEVERE || primaryAlert.severity == WeatherAlertSeverity.EXTREME
            val alertBg = if (isSevere) DangerBg else WarnBg
            val alertFg = if (isSevere) DangerFg else WarnFg
            val alertShape = RoundedCornerShape(RadiusControl)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
                    .clip(alertShape)
                    .background(alertBg, alertShape)
                    .border(1.dp, alertFg.copy(alpha = 0.28f), alertShape)
                    .clickable { onAlertClick(primaryAlert) }
                    .defaultMinSize(minHeight = 36.dp)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = alertFg, modifier = Modifier.size(15.dp))
                Text(
                    text = if (briefing.alerts.size > 1) "${primaryAlert.title}（共${briefing.alerts.size}条）" else primaryAlert.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = alertFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text("详情", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = alertFg, maxLines = 1, softWrap = false)
            }
        }

        // 5. Packing advice bar (deduped against top micro-header 12h temp range)
        val packingBriefing = remember(briefing, tempRangeText) {
            dedupedPackingBriefing(briefing, hasHeaderTempRange = tempRangeText != null)
        }
        ReceiptDashedDivider(modifier = Modifier.padding(horizontal = 14.dp))
        PackingAdviceBar(briefing = packingBriefing)

        // 6. Compact 38dp expandable indices footer
        val hasFooterData = briefing.indices.isNotEmpty() || !briefing.sunsetTime.isNullOrBlank()
        if (hasFooterData) {
            ReceiptDashedDivider(modifier = Modifier.padding(horizontal = 14.dp))
            val collapsedSummary = buildList {
                briefing.indices.take(2).forEach { add("${it.name}${it.category}") }
                briefing.sunsetTime?.takeIf { it.isNotBlank() }?.let { add("日落 $it") }
            }.joinToString(" · ")

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 38.dp)
                    .clickable(onClick = onToggleIndices)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (isIndicesExpanded) "收起" else "更多指数", style = MaterialTheme.typography.labelMedium, color = BrandPrimary)
                    Icon(
                        imageVector = if (isIndicesExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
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
                    showExtraMetrics = conditionMeta.isEmpty(),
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
        modifier = Modifier.fillMaxWidth().heightIn(min = 104.dp).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(modifier = Modifier.size(width = 64.dp, height = 40.dp).clip(RoundedCornerShape(RadiusControl)).background(BgSubtle))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.fillMaxWidth(0.75f).height(16.dp).clip(RoundedCornerShape(RadiusTag)).background(BgSubtle))
            Box(modifier = Modifier.fillMaxWidth(0.45f).height(12.dp).clip(RoundedCornerShape(RadiusTag)).background(BgSubtle))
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
        modifier = Modifier.background(bg, shape).border(1.dp, borderColor, shape).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(Icons.Outlined.Air, contentDescription = null, tint = fg, modifier = Modifier.size(11.dp))
        Text("${aqi.category} ${aqi.aqi}", style = MaterialTheme.typography.labelMedium.tabularNums(), color = fg, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun PrecipitationSparkline(bars: List<MinutelyPrecipBar>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val sample = remember(bars) { bars.take(25) }
        val maxPrecip = remember(sample) { max(0.5, sample.maxOfOrNull { it.precipMm } ?: 0.5) }
        Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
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
                drawRoundRect(color, Offset(x, baseLineY - barHeight), Size(barWidth, barHeight), CornerRadius(2.dp.toPx(), 2.dp.toPx()))
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("现在", style = MaterialTheme.typography.bodySmall.tabularNums(), color = TextMuted)
            Text("1小时后", style = MaterialTheme.typography.bodySmall.tabularNums(), color = TextMuted)
            Text("2小时后", style = MaterialTheme.typography.bodySmall.tabularNums(), color = TextMuted)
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
        modifier = Modifier.fillMaxWidth().background(BgSubtle.copy(alpha = 0.55f)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showExtraMetrics) {
            val metrics = formatTravelConditionMeta(feelsLikeC?.roundToInt(), humidityPercent, windDir, windScale)
            if (metrics.isNotEmpty()) {
                Text(metrics, style = MaterialTheme.typography.bodySmall.tabularNums(), color = TextSecondary)
            }
        }
        indices.forEach { item ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Text(item.name, style = MaterialTheme.typography.labelMedium, color = TextPrimary, modifier = Modifier.width(68.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.category, style = MaterialTheme.typography.labelMedium, color = BrandPrimary)
                    if (!item.text.isNullOrBlank()) {
                        Text(item.text, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }
    }
}

private fun dedupedPackingBriefing(
    briefing: TravelBriefingResponse,
    hasHeaderTempRange: Boolean,
): TravelBriefingResponse {
    val hourly = briefing.hourlySummary ?: return briefing
    if (!hasHeaderTempRange) return briefing
    val filteredSummary = hourly.summaryText
        .split(" · ")
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("未来12小时 ") }
        .joinToString(" · ")
    return briefing.copy(hourlySummary = hourly.copy(summaryText = filteredSummary))
}

private fun formatShortQueryDate(raw: String): String {
    val trimmed = raw.trim()
    val match = Regex("^\\d{4}-(\\d{2}-\\d{2})$").matchEntire(trimmed)
    return match?.groupValues?.get(1) ?: trimmed
}

private fun isNoteworthyHolidayBadge(text: String?): Boolean {
    val trimmed = text?.trim().orEmpty()
    if (trimmed.isEmpty()) return false
    return !trimmed.contains("正常上班") && !trimmed.contains("常规工作日")
}

private fun isNoRainSummary(text: String): Boolean = text.contains("无降水") || text.contains("无雨")

private fun isDuplicateAlertHeadline(headline: String, alertTitle: String?): Boolean {
    if (alertTitle.isNullOrBlank()) return false
    val normHeadline = headline.replace(Regex("[\\s，。；、！!.,;()（）]"), "")
    val normAlert = alertTitle.replace(Regex("[\\s，。；、！!.,;()（）]"), "")
    if (normHeadline.isEmpty() || normAlert.isEmpty()) return false
    return normHeadline == normAlert || normHeadline.contains(normAlert) || normAlert.contains(normHeadline)
}
