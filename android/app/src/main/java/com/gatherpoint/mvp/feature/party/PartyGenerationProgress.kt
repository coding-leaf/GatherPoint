package com.gatherpoint.mvp.feature.party

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.network.JobStage
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.RadiusTag
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.monoTabularNums
import kotlinx.coroutines.delay
import kotlin.math.exp
import kotlin.math.roundToInt

internal const val GENERATION_INITIAL_PROGRESS = 0.03f
internal const val GENERATION_SLOW_PHASE_END_MS = 8_000L
internal const val GENERATION_SLOW_PHASE_END_PROGRESS = 0.42f
internal const val GENERATION_MAX_RUNNING_PROGRESS = 0.92f
internal const val GENERATION_FINISH_RAMP_MS = 380L
internal const val GENERATION_COPY_ROTATION_MS = 4_000L
private const val GENERATION_ROTATE_AFTER_MS = 6_000L
private const val GENERATION_ASYMPTOTE_TAU_SECONDS = 16.0
private const val GENERATION_TICK_MS = 120L

private val GENERATION_LIVE_COPY = listOf(
    "正在核对忌口与适合聚餐的店…",
    "正在筛选高口碑聚餐门店…",
    "正在匹配顺路续摊组合…",
    "正在整理最优方案细节…",
)

/**
 * Pure Kotlin slow-first, fast-finish progress curve for plan generation.
 *
 * Intentionally paces the display bar by elapsed time rather than spiking immediately
 * when the backend reports early 50%/75% milestones, keeping the bar alive up to 92%
 * until completion triggers the fast ramp to 100%.
 */
internal fun computeGenerationProgress(
    elapsedMs: Long,
    backendStage: JobStage? = null,
    backendProgressPercent: Int = 0,
    isFinishing: Boolean = false,
    previousProgress: Float = 0f,
): Float {
    if (isFinishing) return 1f

    val safeElapsedMs = elapsedMs.coerceAtLeast(0L)
    val curve = if (safeElapsedMs <= GENERATION_SLOW_PHASE_END_MS) {
        val u = safeElapsedMs.toDouble() / GENERATION_SLOW_PHASE_END_MS.toDouble()
        val gentleEase = 0.65 * u + 0.35 * (1.0 - (1.0 - u) * (1.0 - u))
        GENERATION_INITIAL_PROGRESS.toDouble() +
            (GENERATION_SLOW_PHASE_END_PROGRESS - GENERATION_INITIAL_PROGRESS).toDouble() * gentleEase
    } else {
        val extraSeconds = (safeElapsedMs - GENERATION_SLOW_PHASE_END_MS).toDouble() / 1000.0
        val span = (GENERATION_MAX_RUNNING_PROGRESS - GENERATION_SLOW_PHASE_END_PROGRESS).toDouble()
        GENERATION_SLOW_PHASE_END_PROGRESS.toDouble() + span * (1.0 - exp(-extraSeconds / GENERATION_ASYMPTOTE_TAU_SECONDS))
    }

    val floor = previousProgress.coerceIn(0f, GENERATION_MAX_RUNNING_PROGRESS)
    return maxOf(floor, curve.toFloat()).coerceIn(GENERATION_INITIAL_PROGRESS, GENERATION_MAX_RUNNING_PROGRESS)
}

internal fun computeGenerationStatusMessage(
    elapsedMs: Long,
    backendStage: JobStage?,
    backendStageMessage: String? = null,
    isFinishing: Boolean = false,
): String {
    if (isFinishing || backendStage == JobStage.DONE) {
        return "方案已算好，即将呈现…"
    }
    val safeElapsedMs = elapsedMs.coerceAtLeast(0L)
    if (backendStage == JobStage.AI_TAGGING || safeElapsedMs >= GENERATION_ROTATE_AFTER_MS) {
        val index = ((safeElapsedMs / GENERATION_COPY_ROTATION_MS) % GENERATION_LIVE_COPY.size).toInt()
        return GENERATION_LIVE_COPY[index]
    }
    if (!backendStageMessage.isNullOrBlank()) {
        return backendStageMessage
    }
    return generationStageLabel(backendStage)
}

internal fun generationStageLabel(stage: JobStage?): String = when (stage) {
    null, JobStage.INIT -> "正在准备聚会信息…"
    JobStage.CALC_HUB -> "正在计算对大家都公平的商圈…"
    JobStage.FETCH_WEATHER_AND_POI -> "正在查天气和周边真实好店…"
    JobStage.AI_TAGGING -> GENERATION_LIVE_COPY.first()
    JobStage.RANKING -> "正在按公平度、预算与口碑排序…"
    JobStage.DONE -> "方案已算好，即将呈现…"
}

@Composable
internal fun PartyGenerationProgressCard(
    backendStage: JobStage?,
    backendStageMessage: String?,
    backendProgressPercent: Int,
    isFinishing: Boolean,
    startedAtMs: Long,
    modifier: Modifier = Modifier,
) {
    val effectiveStartMs = remember(startedAtMs) {
        if (startedAtMs > 0L) startedAtMs else System.nanoTime() / 1_000_000L
    }
    var elapsedMs by remember(effectiveStartMs) {
        mutableLongStateOf(((System.nanoTime() / 1_000_000L) - effectiveStartMs).coerceAtLeast(0L))
    }
    var peakProgress by remember(effectiveStartMs) {
        mutableFloatStateOf(GENERATION_INITIAL_PROGRESS)
    }

    LaunchedEffect(effectiveStartMs, isFinishing) {
        if (isFinishing) return@LaunchedEffect
        while (true) {
            elapsedMs = ((System.nanoTime() / 1_000_000L) - effectiveStartMs).coerceAtLeast(0L)
            delay(GENERATION_TICK_MS)
        }
    }

    val targetProgress = computeGenerationProgress(
        elapsedMs = elapsedMs,
        backendStage = backendStage,
        backendProgressPercent = backendProgressPercent,
        isFinishing = isFinishing,
        previousProgress = peakProgress,
    )
    SideEffect {
        if (!isFinishing && targetProgress > peakProgress) {
            peakProgress = targetProgress
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = if (isFinishing) {
            tween(durationMillis = GENERATION_FINISH_RAMP_MS.toInt(), easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 280, easing = LinearEasing)
        },
        label = "party_generation_progress",
    )

    val statusMessage = computeGenerationStatusMessage(
        elapsedMs = elapsedMs,
        backendStage = backendStage,
        backendStageMessage = backendStageMessage,
        isFinishing = isFinishing,
    )
    val displayPercent = (animatedProgress * 100f).roundToInt().coerceIn(3, 100)

    PorcelainCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "$displayPercent%",
                    style = MaterialTheme.typography.titleMedium.monoTabularNums(),
                    color = BrandPrimary,
                )
            }
            LinearProgressIndicator(
                progress = { animatedProgress.coerceIn(GENERATION_INITIAL_PROGRESS, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(RadiusTag)),
                color = BrandPrimary,
                trackColor = BgSubtle,
            )
        }
    }
}
