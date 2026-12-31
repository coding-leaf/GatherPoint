package com.gatherpoint.mvp

import com.gatherpoint.mvp.feature.assistant.formatKitchenAvoidIndex
import com.gatherpoint.mvp.feature.assistant.formatKitchenNoteGuestBadge
import com.gatherpoint.mvp.feature.assistant.formatKitchenNoteHeadline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class KitchenWaiterNoteFormattingTest {

    @Test
    fun formatKitchenNoteGuestBadgeFormatsCountAndClampsNonPositive() {
        assertEquals("本桌 4 位", formatKitchenNoteGuestBadge(4))
        assertEquals("本桌 1 位", formatKitchenNoteGuestBadge(1))
        assertEquals("本桌 1 位", formatKitchenNoteGuestBadge(0))
        assertEquals("本桌 1 位", formatKitchenNoteGuestBadge(-3))
    }

    @Test
    fun formatKitchenNoteHeadlineFallsBackPolitelyAndTrimsWithoutDevJargon() {
        val defaultHeadline = formatKitchenNoteHeadline("")
        assertEquals("您好，烦请后厨特别留意", defaultHeadline)
        assertEquals(defaultHeadline, formatKitchenNoteHeadline("   \t\n  "))

        val trimmed = formatKitchenNoteHeadline("  请特别留意花生与海鲜忌口  ")
        assertEquals("请特别留意花生与海鲜忌口", trimmed)

        val forbidden = listOf("KITCHEN NOTE", "H5", "API")
        listOf(defaultHeadline, trimmed).forEach { headline ->
            forbidden.forEach { token ->
                assertFalse(
                    "headline '$headline' must not contain '$token'",
                    headline.contains(token, ignoreCase = true),
                )
            }
        }
    }

    @Test
    fun formatKitchenAvoidIndexPadsTwoDigitsAndGuardsNegative() {
        assertEquals("01", formatKitchenAvoidIndex(0))
        assertEquals("09", formatKitchenAvoidIndex(8))
        assertEquals("10", formatKitchenAvoidIndex(9))
        assertEquals("01", formatKitchenAvoidIndex(-1))
        assertEquals("01", formatKitchenAvoidIndex(-42))
    }
}
