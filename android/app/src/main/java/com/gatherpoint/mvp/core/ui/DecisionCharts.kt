package com.gatherpoint.mvp.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.network.MemberCommute
import com.gatherpoint.mvp.core.network.RecommendationPlan
import com.gatherpoint.mvp.core.network.TravelMode
import kotlin.math.roundToInt

data class ScoreDimensionSegment(
    val label: String,
    val score: Int,
    val maxScore: Int,
    val colorHex: Long,
)

data class ScoreBreakdownSummary(
    val segments: List<ScoreDimensionSegment>,
    val rawSum: Int,
    val unknownCostPenalty: Int,
    val finalScore: Int,
)

data class CommuteFairnessStats(
    val ordered: List<MemberCommute>,
    val minMinutes: Int,
    val maxMinutes: Int,
    val avgMinutes: Double,
    val spreadMinutes: Int,
)

/**
 * Pure JVM builder computing exact 35/25/20/15/5 weighted segments and surfacing
 * the server's -15 unknown-cost penalty when `costCompleteFlag == false` so numbers
 * always reconcile 100% with `plan.matchScore`.
 */
fun buildScoreBreakdownSummary(plan: RecommendationPlan): ScoreBreakdownSummary {
    val sb = plan.scoreBreakdown
    val segments = listOf(
        ScoreDimensionSegment("公平度", sb.fairnessScore.coerceIn(0, 35), 35, 0xFFC2410C),
        ScoreDimensionSegment("预算", sb.budgetScore.coerceIn(0, 25), 25, 0xFF0F766E),
        ScoreDimensionSegment("偏好", sb.preferenceScore.coerceIn(0, 20), 20, 0xFFD97706),
        ScoreDimensionSegment("口碑", sb.qualityScore.coerceIn(0, 15), 15, 0xFF1D4ED8),
        ScoreDimensionSegment("加分", sb.bonusScore.coerceIn(0, 5), 5, 0xFF7C3AED),
    )
    val rawSum = segments.sumOf { it.score }
    val penalty = if (!plan.costCompleteFlag && rawSum > plan.matchScore) {
        (rawSum - plan.matchScore).coerceAtLeast(0)
    } else {
        0
    }
    return ScoreBreakdownSummary(
        segments = segments,
        rawSum = rawSum,
        unknownCostPenalty = penalty,
        finalScore = plan.matchScore,
    )
}

/**
 * Pure JVM statistics for the member commute fairness chart.
 * Safe against empty lists, single-member parties, and 0-minute commutes.
 */
fun buildCommuteFairnessStats(commutes: List<MemberCommute>): CommuteFairnessStats {
    if (commutes.isEmpty()) {
        return CommuteFairnessStats(
            ordered = emptyList(),
            minMinutes = 0,
            maxMinutes = 0,
            avgMinutes = 0.0,
            spreadMinutes = 0,
        )
    }
    val ordered = commutes.sortedWith(
        compareByDescending<MemberCommute> { it.durationMinutes }
            .thenBy { it.nickname },
    )
    val minM = ordered.minOf { it.durationMinutes.coerceAtLeast(0) }
    val maxM = ordered.maxOf { it.durationMinutes.coerceAtLeast(0) }
    val avgM = ordered.map { it.durationMinutes.coerceAtLeast(0) }.average()
    return CommuteFairnessStats(
        ordered = ordered,
        minMinutes = minM,
        maxMinutes = maxM,
        avgMinutes = avgM,
        spreadMinutes = (maxM - minM).coerceAtLeast(0),
    )
}

/**
 * Proportional weighted stacked bar (35 / 25 / 20 / 15 / 5) with clean below-bar legend
 * and explicit `-15` unknown-cost penalty callout when applicable.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeightedScoreStackedBar(
    plan: RecommendationPlan,
    modifier: Modifier = Modifier,
) {
    val summary = remember(plan) { buildScoreBreakdownSummary(plan) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "综合匹配构成",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (summary.unknownCostPenalty > 0) {
                    WarmPill(
                        text = "待定均价扣 ${summary.unknownCostPenalty} 分",
                        tone = WarmPillTone.Warn,
                    )
                }
                WarmPill(
                    text = "${summary.finalScore} 分",
                    tone = WarmPillTone.Brand,
                )
            }
        }

        // Compose Canvas stacked bar proportional to real 100-point scale
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(RadiusTag)),
        ) {
            val tagRadius = RadiusTag.toPx()
            drawRoundRect(
                color = BgSubtle,
                size = size,
                cornerRadius = CornerRadius(tagRadius, tagRadius),
            )
            val totalScale = 100f
            var cursorX = 0f
            summary.segments.forEach { seg ->
                if (seg.score <= 0) return@forEach
                val segWidth = (seg.score / totalScale) * size.width
                if (segWidth > 0.5f) {
                    drawRect(
                        color = Color(seg.colorHex),
                        topLeft = Offset(cursorX, 0f),
                        size = Size(segWidth, size.height),
                    )
                    cursorX += segWidth
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            summary.segments.forEach { seg ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(seg.colorHex)),
                    )
                    Text(
                        text = "${seg.label} ${seg.score}/${seg.maxScore}",
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        color = if (seg.score > 0) TextPrimary else TextMuted,
                    )
                }
            }
        }

        if (summary.unknownCostPenalty > 0) {
            Text(
                text = "五项原始合计 ${summary.rawSum} 分，因商家暂缺人均参考扣减 ${summary.unknownCostPenalty} 分后得 ${summary.finalScore} 分",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
        }
    }
}

/**
 * Fused commute fairness distribution chart: preserves every member's origin, distance,
 * and taxi estimate while rendering a proportional Canvas bar with a dashed group-mean marker.
 */
@Composable
fun CommuteFairnessChart(
    commutes: List<MemberCommute>,
    travelModeLabel: (TravelMode) -> String,
    formatDistance: (Int) -> String,
    formatTaxiCost: (TravelMode, Int) -> String,
    modifier: Modifier = Modifier,
) {
    val stats = remember(commutes) { buildCommuteFairnessStats(commutes) }
    if (stats.ordered.isEmpty()) return

    val barDenominator = stats.maxMinutes.coerceAtLeast(1).toFloat()
    val avgRatio = (stats.avgMinutes.toFloat() / barDenominator).coerceIn(0f, 1f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "全员通勤公平分布",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            WarmPill(
                text = if (stats.ordered.size >= 2) {
                    "均值 ${stats.avgMinutes.roundToInt()}分 · 极差 ${stats.spreadMinutes}分"
                } else {
                    "预估 ${stats.maxMinutes} 分钟"
                },
                tone = WarmPillTone.Subtle,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            stats.ordered.forEach { commute ->
                val isBottleneck = stats.ordered.size >= 2 && commute.durationMinutes == stats.maxMinutes && stats.maxMinutes > 0
                val fillRatio = (commute.durationMinutes.coerceAtLeast(0) / barDenominator).coerceIn(0f, 1f)
                val barColor = if (isBottleneck) BrandPrimary else Color(0xFF0F766E)

                Surface(
                    color = if (isBottleneck) BrandTint.copy(alpha = 0.65f) else BgSubtle,
                    shape = RoundedCornerShape(RadiusCard),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "${commute.nickname} · ${travelModeLabel(commute.travelMode)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isBottleneck) {
                                        WarmPill(text = "最远短板", tone = WarmPillTone.Brand)
                                    }
                                }
                                Text(
                                    text = "${commute.originName} · ${formatDistance(commute.distanceMeters)}${formatTaxiCost(commute.travelMode, commute.distanceMeters)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${commute.durationMinutes} 分钟",
                                style = MaterialTheme.typography.titleSmall.tabularNums(),
                                fontWeight = FontWeight.Bold,
                                color = if (isBottleneck) BrandPrimary else TextPrimary,
                            )
                        }

                        // Embedded Canvas bar with group-mean vertical dashed reference line
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp),
                        ) {
                            val tagRadius = RadiusTag.toPx()
                            val trackCorner = CornerRadius(tagRadius, tagRadius)
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.85f),
                                size = size,
                                cornerRadius = trackCorner,
                            )
                            val fillW = (fillRatio * size.width).coerceAtLeast(if (commute.durationMinutes > 0) 6f else 0f)
                            if (fillW > 0f) {
                                drawRoundRect(
                                    color = barColor,
                                    size = Size(fillW, size.height),
                                    cornerRadius = trackCorner,
                                )
                            }
                            if (stats.ordered.size >= 2 && stats.maxMinutes > 0) {
                                val meanX = avgRatio * size.width
                                drawLine(
                                    color = TextSecondary.copy(alpha = 0.75f),
                                    start = Offset(meanX, -2f),
                                    end = Offset(meanX, size.height + 2f),
                                    strokeWidth = 2.5f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
