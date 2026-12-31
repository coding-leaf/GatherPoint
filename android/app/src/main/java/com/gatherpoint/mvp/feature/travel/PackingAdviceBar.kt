package com.gatherpoint.mvp.feature.travel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.network.TravelBriefingResponse
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.RadiusTag
import com.gatherpoint.mvp.core.ui.SafeBg
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarnBg
import com.gatherpoint.mvp.core.ui.WarnFg

enum class PackingChipKind {
    UMBRELLA,
    COAT,
    WIND,
    SUNSCREEN,
    LIGHT,
}

data class PackingAdviceChip(
    val id: String,
    val kind: PackingChipKind,
    val label: String,
    val detail: String,
    val isWarning: Boolean,
)

/**
 * Pure JVM deterministic rule engine deriving outing/packing chips strictly from real
 * available fields (`current`, `minutelyBars`, `hourlySummary`, `alerts`, `indices`).
 * Never depends on hardcoded-null `aqi` or `sunsetTime`.
 */
fun buildPackingAdviceChips(briefing: TravelBriefingResponse?): List<PackingAdviceChip> {
    if (briefing == null) return emptyList()
    val current = briefing.current
    val hourly = briefing.hourlySummary
    if (current == null && hourly == null && briefing.alerts.isEmpty() && briefing.minutelyBars.isEmpty()) {
        return emptyList()
    }

    val chips = mutableListOf<PackingAdviceChip>()

    // 1. Umbrella / rain gear
    val minutelyRain = briefing.minutelyBars.any { it.precipMm > 0.0 }
    val currentRain = current != null && (
        current.precipMm > 0.0 ||
            current.text.contains("雨") ||
            current.text.contains("雪")
        )
    val hourlyRain = (hourly?.rainHoursCount ?: 0) > 0
    if (currentRain || minutelyRain || hourlyRain) {
        val detail = when {
            currentRain -> "当前有${current?.text ?: "降水"}，出门记得带伞"
            minutelyRain -> briefing.minutelySummary?.takeIf { it.isNotBlank() } ?: "未来 2 小时局部有降水，建议带折叠伞"
            hourly?.firstRainTime != null -> "预计 ${hourly.firstRainTime} 起有降水，晚归建议备伞"
            else -> "未来 12 小时局部有降水，建议随身带伞"
        }
        chips.add(
            PackingAdviceChip(
                id = "umbrella",
                kind = PackingChipKind.UMBRELLA,
                label = "带折叠伞",
                detail = detail,
                isWarning = true,
            ),
        )
    }

    // 2. Temperature swing / chilly coat
    val swing = hourly?.tempSwingC ?: 0.0
    val minTemp = hourly?.minTempC ?: current?.tempC
    if (minTemp != null && minTemp <= 10.0) {
        val detail = if (hourly != null) {
            "未来 12 小时最低 ${hourly.minTempC.toInt()}°C（温差 ${hourly.tempSwingC.toInt()}°C），建议穿厚外套保暖"
        } else {
            "体感偏冷（约 ${minTemp.toInt()}°C），注意添衣保暖"
        }
        chips.add(
            PackingAdviceChip(
                id = "coat_warm",
                kind = PackingChipKind.COAT,
                label = "穿厚外套",
                detail = detail,
                isWarning = false,
            ),
        )
    } else if (swing >= 6.0) {
        chips.add(
            PackingAdviceChip(
                id = "coat_swing",
                kind = PackingChipKind.COAT,
                label = "温差大备外套",
                detail = "未来 12 小时温差约 ${swing.toInt()}°C（${hourly!!.minTempC.toInt()}~${hourly.maxTempC.toInt()}°C），早晚偏凉建议带薄外套",
                isWarning = false,
            ),
        )
    }

    // 3. Wind / active weather alert
    val maxWindScale = current?.windScale
        ?.let { raw -> Regex("\\d+").findAll(raw).mapNotNull { it.value.toIntOrNull() }.maxOrNull() }
        ?: 0
    val windAlert = briefing.alerts.firstOrNull {
        it.title.contains("风") || (it.typeName?.contains("风") == true)
    }
    if (windAlert != null || maxWindScale >= 5) {
        val detail = if (windAlert != null) {
            windAlert.title + "，尽量避开高空广告牌与临江风口"
        } else {
            "当前风力约 ${current?.windScale} 级，骑行或户外散步注意防风"
        }
        chips.add(
            PackingAdviceChip(
                id = "wind",
                kind = PackingChipKind.WIND,
                label = "注意防风",
                detail = detail,
                isWarning = true,
            ),
        )
    }

    // 4. UV / sunscreen
    val uvIndex = briefing.indices.firstOrNull {
        it.name.contains("紫外线") || it.typeCode == "5"
    }
    if (uvIndex != null && (uvIndex.category.contains("强") || uvIndex.category.contains("中等"))) {
        chips.add(
            PackingAdviceChip(
                id = "sunscreen",
                kind = PackingChipKind.SUNSCREEN,
                label = "注意防晒",
                detail = uvIndex.text?.takeIf { it.isNotBlank() } ?: "紫外线${uvIndex.category}，户外建议涂防晒或戴遮阳帽",
                isWarning = false,
            ),
        )
    }

    // 5. Clear & mild fallback
    if (chips.isEmpty() && current != null) {
        val detail = hourly?.summaryText ?: "当前${current.text} ${current.tempC.toInt()}°C，适宜轻装出门"
        chips.add(
            PackingAdviceChip(
                id = "light",
                kind = PackingChipKind.LIGHT,
                label = "轻装出行",
                detail = detail,
                isWarning = false,
            ),
        )
    }

    return chips.take(4)
}

@Composable
internal fun PackingAdviceBar(
    briefing: TravelBriefingResponse?,
    modifier: Modifier = Modifier,
) {
    val chips = remember(briefing) { buildPackingAdviceChips(briefing) }
    if (chips.isEmpty()) return

    var selectedId by remember(chips) { mutableStateOf<String?>(null) }
    val selectedChip = chips.firstOrNull { it.id == selectedId }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            chips.forEach { chip ->
                val isSelected = chip.id == selectedId
                val bg = when {
                    isSelected -> BrandTint
                    chip.isWarning -> WarnBg
                    chip.kind == PackingChipKind.LIGHT -> SafeBg
                    else -> BgSubtle
                }
                val fg = when {
                    isSelected -> BrandPrimary
                    chip.isWarning -> WarnFg
                    chip.kind == PackingChipKind.LIGHT -> SafeFg
                    else -> TextSecondary
                }
                val borderColor = when {
                    isSelected -> BrandPrimary.copy(alpha = 0.40f)
                    chip.isWarning -> WarnFg.copy(alpha = 0.25f)
                    chip.kind == PackingChipKind.LIGHT -> SafeFg.copy(alpha = 0.25f)
                    else -> BorderHairline
                }
                val chipShape = RoundedCornerShape(RadiusTag)
                Surface(
                    shape = chipShape,
                    color = bg,
                    border = BorderStroke(1.dp, borderColor),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .clip(chipShape)
                        .clickable(role = Role.Button) {
                            selectedId = if (isSelected) null else chip.id
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = chipIcon(chip.kind),
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = chip.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = fg,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        val summaryLine = selectedChip?.detail ?: briefing?.hourlySummary?.summaryText
        if (!summaryLine.isNullOrBlank()) {
            Text(
                text = summaryLine,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

private fun chipIcon(kind: PackingChipKind): ImageVector = when (kind) {
    PackingChipKind.UMBRELLA -> Icons.Outlined.Umbrella
    PackingChipKind.COAT -> Icons.Outlined.Checkroom
    PackingChipKind.WIND -> Icons.Outlined.Air
    PackingChipKind.SUNSCREEN -> Icons.Outlined.WbSunny
    PackingChipKind.LIGHT -> Icons.Outlined.CheckCircle
}
