package com.gatherpoint.mvp.feature.footprint

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.database.PartyFootprintEntity
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.HeroAccent
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.monoTabularNums

data class FootprintExplorationSummary(
    val cityCount: Int,
    val hubCount: Int,
    val totalAttendances: Int,
    val badgeTitle: String,
    val nextMilestoneHint: String,
)

/**
 * Pure JVM exploration badge aggregator focused strictly on incremental dimensions
 * (lit hubs, cities, cumulative companion attendances, exploration rank) without
 * duplicating existing wishlist/whitelist/blacklist summary counts.
 */
fun buildFootprintExplorationSummary(
    footprints: List<PartyFootprintEntity>,
): FootprintExplorationSummary {
    val cities = footprints
        .map { it.city.trim() }
        .filter { it.isNotEmpty() }
        .toSet()

    val hubs = footprints
        .mapNotNull { fp ->
            val hub = fp.hubName.trim()
            if (hub.isEmpty()) null else "${fp.city.trim()}::$hub"
        }
        .toSet()

    val totalAttendances = footprints.sumOf { fp ->
        val attended = decodeStringListSafe(fp.attendedMembersJson)
        val fallback = decodeStringListSafe(fp.participantsJson)
        val count = if (attended.isNotEmpty()) attended.size else fallback.size
        count.coerceAtLeast(1)
    }

    val hubCount = hubs.size
    val (title, hint) = when {
        hubCount >= 8 -> "聚点老饕" to "已点亮 $hubCount 个商圈，真正的同城美食活地图"
        hubCount >= 4 -> "同城领队" to "再点亮 ${8 - hubCount} 个新商圈解锁「聚点老饕」"
        hubCount >= 2 -> "商圈熟客" to "再点亮 ${4 - hubCount} 个新商圈解锁「同城领队」"
        hubCount == 1 -> "初探城隅" to "再去 1 个新商圈小聚即可升级「商圈熟客」"
        else -> "待启程" to "完成首场聚会即可点亮你的第一个商圈徽章"
    }

    return FootprintExplorationSummary(
        cityCount = cities.size,
        hubCount = hubCount,
        totalAttendances = totalAttendances,
        badgeTitle = title,
        nextMilestoneHint = hint,
    )
}

private fun decodeStringListSafe(rawJson: String): List<String> {
    if (rawJson.isBlank()) return emptyList()
    return runCatching {
        GatherPointJson.decodeFromString<List<String>>(rawJson)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }.getOrDefault(emptyList())
}

private val StampPaperTint = Color(0xFFFFFBF7)

@Composable
internal fun CityBadgeStrip(
    footprints: List<PartyFootprintEntity>,
    modifier: Modifier = Modifier,
) {
    if (footprints.isEmpty()) return
    val summary = remember(footprints) { buildFootprintExplorationSummary(footprints) }

    PorcelainCard(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Explore,
                        contentDescription = null,
                        tint = HeroAccent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "同城探索徽章",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                }
                WarmPill(text = summary.badgeTitle, tone = WarmPillTone.Brand)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExplorationMetricChip(
                    label = "点亮商圈",
                    count = "${summary.hubCount}",
                    unit = "个",
                    accentColor = HeroAccent,
                    fillColor = StampPaperTint,
                    rotationDegrees = -1.8f,
                    modifier = Modifier.weight(1f),
                )
                ExplorationMetricChip(
                    label = "覆盖城市",
                    count = "${summary.cityCount}",
                    unit = "城",
                    accentColor = InkPrimary,
                    fillColor = BgSurface,
                    rotationDegrees = 1.4f,
                    modifier = Modifier.weight(1f),
                )
                ExplorationMetricChip(
                    label = "累计同行",
                    count = "${summary.totalAttendances}",
                    unit = "人次",
                    accentColor = HeroAccent,
                    fillColor = StampPaperTint,
                    rotationDegrees = -1.2f,
                    modifier = Modifier.weight(1f),
                )
            }

            Text(
                text = summary.nextMilestoneHint,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun ExplorationMetricChip(
    label: String,
    count: String,
    unit: String,
    accentColor: Color,
    fillColor: Color,
    rotationDegrees: Float,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .graphicsLayer { rotationZ = rotationDegrees }
            .drawBehind {
                val strokePx = 1.2.dp.toPx()
                val hs = strokePx * 0.5f
                val cornerPx = RadiusControl.toPx()
                drawRoundRect(
                    color = fillColor,
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                )
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.72f),
                    topLeft = Offset(hs, hs),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = Stroke(
                        width = strokePx,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(4.dp.toPx(), 2.5.dp.toPx()),
                            0f,
                        ),
                    ),
                )
            }
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = count,
                style = MaterialTheme.typography.titleSmall.monoTabularNums(),
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                modifier = Modifier.padding(bottom = 1.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
        )
    }
}
