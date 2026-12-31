package com.gatherpoint.mvp

import com.gatherpoint.mvp.feature.party.computePosterCanvasHeight
import com.gatherpoint.mvp.feature.party.formatPosterOrderNo
import com.gatherpoint.mvp.feature.party.resolvePosterBarcodeSeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PartyReceiptPosterFormattingTest {

    @Test
    fun resolvePosterBarcodeSeedPrefersTrimmedShareCodeThenSessionIdThenFallback() {
        assertEquals("AB12CD34", resolvePosterBarcodeSeed("  AB12CD34  ", "session-99"))
        assertEquals("session-99", resolvePosterBarcodeSeed("", "  session-99  "))
        assertEquals("session-99", resolvePosterBarcodeSeed("   ", "session-99"))
        assertEquals("GP-PARTY", resolvePosterBarcodeSeed("", ""))
        assertEquals("GP-PARTY", resolvePosterBarcodeSeed("   ", "\t\n"))
    }

    @Test
    fun formatPosterOrderNoIsDeterministicUppercaseAndFreeOfDevJargon() {
        val code = formatPosterOrderNo("  ab12_cd34ef  ", "sess-001")
        assertEquals(code, formatPosterOrderNo("ab12_cd34ef", "sess-001"))
        assertTrue(code.startsWith("NO."))
        assertEquals("NO.AB12CD34", code)
        assertTrue(code.length <= 11)

        val fallback = formatPosterOrderNo("", "")
        assertEquals("NO.GP-PARTY", fallback)

        val forbidden = listOf("H5", "API", "STUB", "NULL", "DEBUG")
        listOf(code, fallback, formatPosterOrderNo("  ", "s_99887766")).forEach { formatted ->
            forbidden.forEach { token ->
                assertFalse("order number '$formatted' must not contain '$token'", formatted.contains(token))
            }
        }
    }

    @Test
    fun computePosterCanvasHeightIsMonotonicAndSafeForEmptyMembers() {
        val zeroMembers = computePosterCanvasHeight(
            hasAfterParty = false,
            memberCount = 0,
            hasVenuePhoto = false,
        )
        val negativeMembers = computePosterCanvasHeight(
            hasAfterParty = false,
            memberCount = -3,
            hasVenuePhoto = false,
        )
        val oneMember = computePosterCanvasHeight(
            hasAfterParty = false,
            memberCount = 1,
            hasVenuePhoto = false,
        )
        val fourMembers = computePosterCanvasHeight(
            hasAfterParty = false,
            memberCount = 4,
            hasVenuePhoto = false,
        )
        val withAfterParty = computePosterCanvasHeight(
            hasAfterParty = true,
            memberCount = 4,
            hasVenuePhoto = false,
        )
        val withVenuePhoto = computePosterCanvasHeight(
            hasAfterParty = false,
            memberCount = 4,
            hasVenuePhoto = true,
        )
        val fullMax = computePosterCanvasHeight(
            hasAfterParty = true,
            memberCount = 8,
            hasVenuePhoto = true,
        )

        assertTrue("base poster height must be positive and generous", zeroMembers >= 1000)
        assertEquals(oneMember, zeroMembers)
        assertEquals(oneMember, negativeMembers)
        assertTrue(fourMembers > oneMember)
        assertTrue(withAfterParty > fourMembers)
        assertTrue(withVenuePhoto > fourMembers)
        assertTrue(fullMax > withAfterParty)
        assertTrue(fullMax > withVenuePhoto)
    }
}
