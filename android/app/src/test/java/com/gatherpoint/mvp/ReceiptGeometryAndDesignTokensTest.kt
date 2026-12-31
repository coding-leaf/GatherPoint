package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.HeroAccent
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.PaperReceiptBg
import com.gatherpoint.mvp.core.ui.RadiusCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusDialog
import com.gatherpoint.mvp.core.ui.RadiusSheet
import com.gatherpoint.mvp.core.ui.RadiusTag
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.WarmStone
import com.gatherpoint.mvp.core.ui.actionButtonContainerColor
import com.gatherpoint.mvp.core.ui.computeReceiptBarcodeBars
import com.gatherpoint.mvp.core.ui.computeSawtoothCount
import com.gatherpoint.mvp.core.ui.computeSawtoothVertices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptGeometryAndDesignTokensTest {

    @Test
    fun computeSawtoothCountGuardsInvalidInputsAndFitsWidths() {
        assertEquals(0, computeSawtoothCount(0f, 10f))
        assertEquals(0, computeSawtoothCount(-120f, 10f))
        assertEquals(0, computeSawtoothCount(360f, 0f))
        assertEquals(0, computeSawtoothCount(360f, -8f))
        assertEquals(0, computeSawtoothCount(Float.NaN, 10f))
        assertEquals(0, computeSawtoothCount(360f, Float.NaN))
        assertEquals(0, computeSawtoothCount(Float.POSITIVE_INFINITY, 10f))
        assertEquals(0, computeSawtoothCount(360f, Float.NEGATIVE_INFINITY))

        // Tiny positive widths still produce at least 2 symmetric teeth
        assertEquals(2, computeSawtoothCount(5f, 12f))
        assertEquals(2, computeSawtoothCount(12f, 12f))

        // Phone and wide screens round cleanly to integer counts
        assertEquals(30, computeSawtoothCount(360f, 12f))
        assertEquals(31, computeSawtoothCount(370f, 12f))
        assertEquals(90, computeSawtoothCount(1080f, 12f))
    }

    @Test
    fun computeSawtoothVerticesCoversSpanSymmetricallyForTopAndBottom() {
        assertTrue(computeSawtoothVertices(0f, 6f, 10, isTop = true).isEmpty())
        assertTrue(computeSawtoothVertices(360f, 0f, 10, isTop = true).isEmpty())
        assertTrue(computeSawtoothVertices(360f, 6f, 0, isTop = false).isEmpty())
        assertTrue(computeSawtoothVertices(Float.NaN, 6f, 10, isTop = true).isEmpty())

        val width = 360f
        val toothHeight = 6f
        val count = 12

        val top = computeSawtoothVertices(width, toothHeight, count, isTop = true)
        assertEquals(count * 2 + 1, top.size)
        assertEquals(0f, top.first().first, 1e-6f)
        assertEquals(width, top.last().first, 1e-6f)
        top.forEachIndexed { idx, (x, y) ->
            if (idx > 0) {
                assertTrue("x must strictly increase", x > top[idx - 1].first)
            }
            val expectedY = if (idx % 2 == 0) toothHeight else 0f
            assertEquals("top vertex $idx y mismatch", expectedY, y, 1e-6f)
            val mirror = top[top.lastIndex - idx]
            assertEquals("top symmetry broken at $idx", width, x + mirror.first, 1e-4f)
        }

        val bottom = computeSawtoothVertices(width, toothHeight, count, isTop = false)
        assertEquals(count * 2 + 1, bottom.size)
        assertEquals(0f, bottom.first().first, 1e-6f)
        assertEquals(width, bottom.last().first, 1e-6f)
        bottom.forEachIndexed { idx, (x, y) ->
            if (idx > 0) {
                assertTrue("x must strictly increase", x > bottom[idx - 1].first)
            }
            val expectedY = if (idx % 2 == 0) 0f else toothHeight
            assertEquals("bottom vertex $idx y mismatch", expectedY, y, 1e-6f)
            val mirror = bottom[bottom.lastIndex - idx]
            assertEquals("bottom symmetry broken at $idx", width, x + mirror.first, 1e-4f)
        }
    }

    @Test
    fun computeReceiptBarcodeBarsIsDeterministicDistinctAndSafeForBlankSeed() {
        val firstRun = computeReceiptBarcodeBars("GP-2026-001")
        val secondRun = computeReceiptBarcodeBars("GP-2026-001")
        val trimmedRun = computeReceiptBarcodeBars("  GP-2026-001  ")
        val otherRun = computeReceiptBarcodeBars("GP-2026-002")
        val blankRun = computeReceiptBarcodeBars("   ")

        assertEquals(firstRun, secondRun)
        assertEquals(firstRun, trimmedRun)
        assertNotEquals(firstRun, otherRun)

        listOf(firstRun, otherRun, blankRun).forEach { bars ->
            assertTrue("barcode must not be empty", bars.isNotEmpty())
            assertTrue("barcode must contain drawn bars", bars.any { it.second })
            assertTrue("barcode must contain spaces", bars.any { !it.second })
            assertTrue("all bar widths must be positive", bars.all { it.first > 0 })
            assertTrue("barcode should start with a bar", bars.first().second)
            assertTrue("barcode should end with a bar", bars.last().second)
        }
    }

    @Test
    fun paperReceiptDesignTokenHierarchyAndButtonColorsHold() {
        assertTrue(RadiusTag < RadiusControl)
        assertTrue(RadiusControl < RadiusCard)
        assertTrue(RadiusCard < RadiusDialog)
        assertTrue(RadiusDialog < RadiusSheet)

        assertEquals(WarmStone, BorderHairline)
        assertEquals(TextPrimary, InkPrimary)
        assertEquals(BrandPrimary, HeroAccent)
        assertEquals(BgSurface, PaperReceiptBg)
        assertNotEquals(InkPrimary, HeroAccent)

        assertEquals(InkPrimary, actionButtonContainerColor(isHero = false))
        assertEquals(HeroAccent, actionButtonContainerColor(isHero = true))
    }
}
