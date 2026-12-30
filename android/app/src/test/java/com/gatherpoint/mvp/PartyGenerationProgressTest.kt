package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.network.JobStage
import com.gatherpoint.mvp.feature.party.GENERATION_COPY_ROTATION_MS
import com.gatherpoint.mvp.feature.party.GENERATION_FINISH_RAMP_MS
import com.gatherpoint.mvp.feature.party.GENERATION_INITIAL_PROGRESS
import com.gatherpoint.mvp.feature.party.GENERATION_MAX_RUNNING_PROGRESS
import com.gatherpoint.mvp.feature.party.GENERATION_SLOW_PHASE_END_MS
import com.gatherpoint.mvp.feature.party.computeGenerationProgress
import com.gatherpoint.mvp.feature.party.computeGenerationStatusMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PartyGenerationProgressTest {

    @Test
    fun startsAtThreePercentImmediatelyBeforeJobExists() {
        val progress = computeGenerationProgress(
            elapsedMs = 0L,
            backendStage = null,
            backendProgressPercent = 0,
            isFinishing = false,
        )
        assertEquals(0.03f, progress, 0.0001f)
        assertEquals(GENERATION_INITIAL_PROGRESS, progress, 0.0001f)
    }

    @Test
    fun progressesMonotonicallyFromZeroToSixtySeconds() {
        var previous = computeGenerationProgress(elapsedMs = 0L)
        for (elapsedMs in 500L..60_000L step 500L) {
            val current = computeGenerationProgress(
                elapsedMs = elapsedMs,
                backendStage = JobStage.AI_TAGGING,
                backendProgressPercent = 75,
                previousProgress = previous,
            )
            assertTrue(
                "Progress regressed at ${elapsedMs}ms: $previous -> $current",
                current >= previous,
            )
            assertTrue(
                "Progress exceeded ceiling at ${elapsedMs}ms: $current",
                current <= GENERATION_MAX_RUNNING_PROGRESS,
            )
            previous = current
        }
        assertTrue("Progress at 60s should feel alive (>80%), got $previous", previous > 0.80f)
    }

    @Test
    fun slowFirstAndFastFinishWithoutPrematureSeventyFivePercentSpike() {
        val at0s = computeGenerationProgress(elapsedMs = 0L)
        val at4s = computeGenerationProgress(
            elapsedMs = 4_000L,
            backendStage = JobStage.AI_TAGGING,
            backendProgressPercent = 75,
        )
        val at8s = computeGenerationProgress(
            elapsedMs = GENERATION_SLOW_PHASE_END_MS,
            backendStage = JobStage.AI_TAGGING,
            backendProgressPercent = 75,
        )
        val finishing = computeGenerationProgress(
            elapsedMs = GENERATION_SLOW_PHASE_END_MS,
            backendStage = JobStage.DONE,
            backendProgressPercent = 100,
            isFinishing = true,
            previousProgress = at8s,
        )

        assertTrue("Premature backend 75% at 4s must not spike bar (got $at4s)", at4s < 0.35f)
        assertTrue("Progress at 8s should stay gentle (~42%), got $at8s", at8s in 0.40f..0.44f)
        assertEquals(1.0f, finishing, 0.0001f)

        val slowPhaseSpeedPerSec = (at8s - at0s) / (GENERATION_SLOW_PHASE_END_MS / 1000f)
        val finishSprintSpeedPerSec = (finishing - at8s) / (GENERATION_FINISH_RAMP_MS / 1000f)
        assertTrue(
            "Finish sprint ($finishSprintSpeedPerSec/s) must be much faster than slow start ($slowPhaseSpeedPerSec/s)",
            finishSprintSpeedPerSec > slowPhaseSpeedPerSec * 10f,
        )
    }

    @Test
    fun hardCapsAtNinetyTwoPercentEvenAfterTwoMinutes() {
        val at120s = computeGenerationProgress(
            elapsedMs = 120_000L,
            backendStage = JobStage.RANKING,
            backendProgressPercent = 99,
            isFinishing = false,
        )
        assertTrue("Running progress must never exceed 92%, got $at120s", at120s <= 0.92f)
        assertTrue("Running progress at 120s should approach ceiling (>90%), got $at120s", at120s > 0.90f)
    }

    @Test
    fun rotatesStatusCopyDeterministicallyDuringAiTaggingAndShowsFinishCopy() {
        val msg0 = computeGenerationStatusMessage(elapsedMs = 0L, backendStage = JobStage.AI_TAGGING)
        val msg4 = computeGenerationStatusMessage(elapsedMs = GENERATION_COPY_ROTATION_MS, backendStage = JobStage.AI_TAGGING)
        val msg8 = computeGenerationStatusMessage(elapsedMs = GENERATION_COPY_ROTATION_MS * 2, backendStage = JobStage.AI_TAGGING)
        val msg12 = computeGenerationStatusMessage(elapsedMs = GENERATION_COPY_ROTATION_MS * 3, backendStage = JobStage.AI_TAGGING)
        val msg16 = computeGenerationStatusMessage(elapsedMs = GENERATION_COPY_ROTATION_MS * 4, backendStage = JobStage.AI_TAGGING)

        assertNotEquals(msg0, msg4)
        assertNotEquals(msg4, msg8)
        assertNotEquals(msg8, msg12)
        assertEquals(msg0, msg16)

        val finishMsg = computeGenerationStatusMessage(
            elapsedMs = 12_000L,
            backendStage = JobStage.AI_TAGGING,
            isFinishing = true,
        )
        assertTrue("Finish copy should signal readiness, got: $finishMsg", finishMsg.contains("算好"))

        val earlyCalcHubMsg = computeGenerationStatusMessage(
            elapsedMs = 1_500L,
            backendStage = JobStage.CALC_HUB,
            backendStageMessage = "正在测算折中商圈…",
        )
        assertEquals("正在测算折中商圈…", earlyCalcHubMsg)

        val lateCalcHubMsg = computeGenerationStatusMessage(
            elapsedMs = 6_500L,
            backendStage = JobStage.CALC_HUB,
            backendStageMessage = "正在测算折中商圈…",
        )
        assertNotEquals("After 6s, live rotating copy should take over", "正在测算折中商圈…", lateCalcHubMsg)
    }
}
