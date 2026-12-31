package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.feature.footprint.MerchantListSummary
import com.gatherpoint.mvp.feature.footprint.SquadMemberProfile
import com.gatherpoint.mvp.feature.footprint.VERDICT_BLACKLIST
import com.gatherpoint.mvp.feature.footprint.VERDICT_WHITELIST
import com.gatherpoint.mvp.feature.footprint.VERDICT_WISHLIST
import com.gatherpoint.mvp.feature.footprint.decodeStringList
import com.gatherpoint.mvp.feature.footprint.decodeStringMap
import com.gatherpoint.mvp.feature.footprint.formatMerchantArchiveCollapsedSummary
import com.gatherpoint.mvp.feature.footprint.resolveSquadSessionCity
import com.gatherpoint.mvp.feature.footprint.summarizeMerchantPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FootprintArchiveSummaryTest {

    @Test
    fun formatMerchantArchiveCollapsedSummaryHandlesZerosMixedAndLargeCounts() {
        val allZeros = formatMerchantArchiveCollapsedSummary(
            MerchantListSummary(whitelistCount = 0, wishlistCount = 0, blacklistCount = 0),
        )
        assertEquals("想去 0 · 常去 0 · 避雷 0", allZeros)

        val singleWishlist = formatMerchantArchiveCollapsedSummary(
            MerchantListSummary(whitelistCount = 0, wishlistCount = 1, blacklistCount = 0),
        )
        assertEquals("想去 1 · 常去 0 · 避雷 0", singleWishlist)
        assertFalse(singleWishlist.startsWith("·"))
        assertFalse(singleWishlist.endsWith("·"))

        val mixed = formatMerchantArchiveCollapsedSummary(
            MerchantListSummary(whitelistCount = 4, wishlistCount = 7, blacklistCount = 2),
        )
        assertEquals("想去 7 · 常去 4 · 避雷 2", mixed)

        val large = formatMerchantArchiveCollapsedSummary(
            MerchantListSummary(whitelistCount = 128, wishlistCount = 999, blacklistCount = 42),
        )
        assertEquals("想去 999 · 常去 128 · 避雷 42", large)
    }

    @Test
    fun decodeStringListAndMapHandleValidBlankAndMalformedJson() {
        assertEquals(emptyList<String>(), decodeStringList(""))
        assertEquals(emptyList<String>(), decodeStringList("   "))
        assertEquals(emptyList<String>(), decodeStringList("{not-a-list"))
        assertEquals(listOf("小周", "阿哲", "小北"), decodeStringList("""["小周","阿哲","小北"]"""))

        assertEquals(emptyMap<String, String>(), decodeStringMap(""))
        assertEquals(emptyMap<String, String>(), decodeStringMap("  "))
        assertEquals(emptyMap<String, String>(), decodeStringMap("[1, 2, 3]"))
        assertEquals(
            mapOf("dining_name" to "外婆家", "after_name" to "桌游馆"),
            decodeStringMap("""{"dining_name":"外婆家","after_name":"桌游馆"}"""),
        )
    }

    @Test
    fun summarizeMerchantPreferencesRegressionAcrossVerdicts() {
        val summary = summarizeMerchantPreferences(
            listOf(
                MerchantPreferenceEntity("p1", "想去店1", "DINING", VERDICT_WISHLIST, updatedAt = "2026-12-31T10:00:00+08:00"),
                MerchantPreferenceEntity("p2", "想去店2", "DINING", " wishlist ", updatedAt = "2026-12-31T10:01:00+08:00"),
                MerchantPreferenceEntity("p3", "常去店1", "DINING", VERDICT_WHITELIST, updatedAt = "2026-12-31T10:02:00+08:00"),
                MerchantPreferenceEntity("p4", "避雷店1", "DINING", VERDICT_BLACKLIST, updatedAt = "2026-12-31T10:03:00+08:00"),
                MerchantPreferenceEntity("p5", "忽略项", "DINING", "UNKNOWN", updatedAt = "2026-12-31T10:04:00+08:00"),
            ),
        )
        assertEquals(2, summary.wishlistCount)
        assertEquals(1, summary.whitelistCount)
        assertEquals(1, summary.blacklistCount)
        assertEquals("想去 2 · 常去 1 · 避雷 1", formatMerchantArchiveCollapsedSummary(summary))
    }

    @Test
    fun resolveSquadSessionCityPrefersActiveMajorityAndRespectsFallback() {
        val members = listOf(
            SquadMemberProfile(nickname = "阿望", originCity = "北京市", isActive = true),
            SquadMemberProfile(nickname = "小北", originCity = " 北京市 ", isActive = true),
            SquadMemberProfile(nickname = "阿沪", originCity = "上海市", isActive = true),
            SquadMemberProfile(nickname = "离线1", originCity = "上海市", isActive = false),
            SquadMemberProfile(nickname = "离线2", originCity = "上海市", isActive = false),
        )
        assertEquals("北京市", resolveSquadSessionCity(members, fallbackCity = "杭州市"))

        val noActiveCity = listOf(
            SquadMemberProfile(nickname = "无城市", originCity = "  ", isActive = true),
            SquadMemberProfile(nickname = "未选中", originCity = "深圳市", isActive = false),
        )
        assertEquals("成都市", resolveSquadSessionCity(noActiveCity, fallbackCity = " 成都市 "))
        assertEquals("杭州市", resolveSquadSessionCity(noActiveCity, fallbackCity = "   "))
    }
}
