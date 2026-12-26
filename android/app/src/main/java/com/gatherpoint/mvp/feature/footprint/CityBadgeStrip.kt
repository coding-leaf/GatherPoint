package com.gatherpoint.mvp.feature.footprint

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.database.PartyFootprintEntity
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.tabularNums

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

@Composable
internal fun CityBadgeStrip(
    footprints: List<PartyFootprintEntity>,
    modifier: Modifier = Modifier,
) {
    if (footprints.isEmpty()) return
    val summary = remember(footprints) { buildFootprintExplorationSummary(footprints) }

    Surface(
        color = BrandTint.copy(alpha = 0.55f),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
                        imageVector = Icons.Rounded.Explore,
                        contentDescription = null,
                        tint = BrandPrimary,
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ExplorationMetricChip("点亮商圈", "${summary.hubCount} 个", Modifier.weight(1f))
                ExplorationMetricChip("覆盖城市", "${summary.cityCount} 城", Modifier.weight(1f))
                ExplorationMetricChip("累计同行", "${summary.totalAttendances} 人次", Modifier.weight(1f))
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
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = BgSubtle.copy(alpha = 0.85f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.tabularNums(),
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
        }
    }
}
