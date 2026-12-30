package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.ui.MAX_FONT_SCALE
import com.gatherpoint.mvp.core.ui.MIN_FONT_SCALE
import com.gatherpoint.mvp.core.ui.clampFontScale
import com.gatherpoint.mvp.feature.party.startPlanButtonLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeScalingAndCompactUiTest {

    @Test
    fun clampFontScaleBoundsSystemScalesAndRecoversInvalidValues() {
        assertEquals(0.85f, MIN_FONT_SCALE, 1e-6f)
        assertEquals(1.08f, MAX_FONT_SCALE, 1e-6f)

        assertEquals(0.85f, clampFontScale(0.7f), 1e-6f)
        assertEquals(0.85f, clampFontScale(0.85f), 1e-6f)
        assertEquals(1.0f, clampFontScale(1.0f), 1e-6f)
        assertEquals(1.08f, clampFontScale(1.08f), 1e-6f)
        assertEquals(1.08f, clampFontScale(1.25f), 1e-6f)
        assertEquals(1.08f, clampFontScale(1.5f), 1e-6f)

        assertEquals(1.0f, clampFontScale(0f), 1e-6f)
        assertEquals(1.0f, clampFontScale(-1f), 1e-6f)
        assertEquals(1.0f, clampFontScale(Float.NaN), 1e-6f)
        assertEquals(1.0f, clampFontScale(Float.POSITIVE_INFINITY), 1e-6f)
        assertEquals(1.0f, clampFontScale(Float.NEGATIVE_INFINITY), 1e-6f)
    }

    @Test
    fun startPlanButtonLabelStaysConciseWithoutWrappingOverflow() {
        val label0 = startPlanButtonLabel(activeCount = 0, isGenerating = false)
        val label1 = startPlanButtonLabel(activeCount = 1, isGenerating = false)
        val label2 = startPlanButtonLabel(activeCount = 2, isGenerating = false)
        val label3 = startPlanButtonLabel(activeCount = 3, isGenerating = false)

        assertEquals("再邀 3 人可算公平方案（0/3）", label0)
        assertEquals("再邀 2 人可算公平方案（1/3）", label1)
        assertEquals("再邀 1 人可算公平方案（2/3）", label2)
        assertEquals("开始算公平方案（3人）", label3)

        listOf(label0, label1, label2, label3).forEach { label ->
            assertTrue("Button label too long: '$label' (${label.length})", label.length <= 18)
        }
    }
}
