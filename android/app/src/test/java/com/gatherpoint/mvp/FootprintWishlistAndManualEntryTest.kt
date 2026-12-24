package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.feature.footprint.VERDICT_BLACKLIST
import com.gatherpoint.mvp.feature.footprint.VERDICT_WHITELIST
import com.gatherpoint.mvp.feature.footprint.VERDICT_WISHLIST
import com.gatherpoint.mvp.feature.footprint.buildManualFootprintEntity
import com.gatherpoint.mvp.feature.footprint.summarizeMerchantPreferences
import com.gatherpoint.mvp.feature.footprint.validateManualFootprintDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FootprintWishlistAndManualEntryTest {

    private companion object {
        const val HANGZHOU_LAT = 30.2741
        const val HANGZHOU_LNG = 120.1551
        const val SHANGHAI_LAT = 31.230416
        const val SHANGHAI_LNG = 121.473701
        const val BEIJING_LAT = 39.908722
        const val BEIJING_LNG = 116.397499
        const val EPS = 1e-6
    }

    @Test
    fun summarizeMerchantPreferencesCountsCaseInsensitivelyWithoutCrossTalk() {
        val emptySummary = summarizeMerchantPreferences(emptyList())
        assertEquals(0, emptySummary.whitelistCount)
        assertEquals(0, emptySummary.wishlistCount)
        assertEquals(0, emptySummary.blacklistCount)

        val items = listOf(
            MerchantPreferenceEntity("p1", "红榜店A", "DINING", "WHITELIST", updatedAt = "2026-12-24T10:00:00+08:00"),
            MerchantPreferenceEntity("p2", "红榜店B", "DINING", "whitelist", updatedAt = "2026-12-24T10:01:00+08:00"),
            MerchantPreferenceEntity("p3", "想去店A", "DINING", "Wishlist", updatedAt = "2026-12-24T10:02:00+08:00"),
            MerchantPreferenceEntity("p4", "想去店B", "DINING", " WISHLIST ", updatedAt = "2026-12-24T10:03:00+08:00"),
            MerchantPreferenceEntity("p5", "想去店C", "DINING", VERDICT_WISHLIST, updatedAt = "2026-12-24T10:04:00+08:00"),
            MerchantPreferenceEntity("p6", "避雷店A", "DINING", "blacklist", updatedAt = "2026-12-24T10:05:00+08:00"),
            MerchantPreferenceEntity("p7", "未知状态", "DINING", "NEUTRAL", updatedAt = "2026-12-24T10:06:00+08:00"),
        )

        val summary = summarizeMerchantPreferences(items)
        assertEquals(2, summary.whitelistCount)
        assertEquals(3, summary.wishlistCount)
        assertEquals(1, summary.blacklistCount)
        assertEquals("WHITELIST", VERDICT_WHITELIST)
        assertEquals("WISHLIST", VERDICT_WISHLIST)
        assertEquals("BLACKLIST", VERDICT_BLACKLIST)
    }

    @Test
    fun validateManualFootprintDraftRejectsMissingOrFakeCoordsAndAcceptsRealCities() {
        assertNotNull(validateManualFootprintDraft("", "鼎泰丰", SHANGHAI_LAT, SHANGHAI_LNG))
        assertNotNull(validateManualFootprintDraft("   ", "鼎泰丰", SHANGHAI_LAT, SHANGHAI_LNG))
        assertNotNull(validateManualFootprintDraft("周末聚餐", "", SHANGHAI_LAT, SHANGHAI_LNG))
        assertNotNull(validateManualFootprintDraft("周末聚餐", "   ", BEIJING_LAT, BEIJING_LNG))
        assertNotNull(validateManualFootprintDraft("周末聚餐", "鼎泰丰", null, null))
        assertNotNull(validateManualFootprintDraft("周末聚餐", "鼎泰丰", SHANGHAI_LAT, null))
        assertNotNull(validateManualFootprintDraft("周末聚餐", "鼎泰丰", null, SHANGHAI_LNG))
        assertNotNull(validateManualFootprintDraft("周末聚餐", "鼎泰丰", 0.0, 0.0))
        assertNotNull(validateManualFootprintDraft("周末聚餐", "鼎泰丰", Double.NaN, SHANGHAI_LNG))
        assertNotNull(validateManualFootprintDraft("周末聚餐", "鼎泰丰", SHANGHAI_LAT, Double.POSITIVE_INFINITY))
        assertNotNull(validateManualFootprintDraft("周末聚餐", "鼎泰丰", 95.0, SHANGHAI_LNG))
        assertNotNull(validateManualFootprintDraft("周末聚餐", "鼎泰丰", BEIJING_LAT, -190.0))

        assertNull(validateManualFootprintDraft("外滩老友局", "南麓浙里", SHANGHAI_LAT, SHANGHAI_LNG))
        assertNull(validateManualFootprintDraft("国贸晚餐局", "四季民福", BEIJING_LAT, BEIJING_LNG))
    }

    @Test
    fun buildManualFootprintEntityCreatesUniqueManualSessionIdFullJsonAndRealCoords() {
        val shanghaiEntity = buildManualFootprintEntity(
            title = "  外滩晚餐局  ",
            city = "上海市",
            venuePoiId = "B00155ABCD",
            venueName = "南麓浙里（外滩店）",
            hubName = "黄浦区",
            lat = SHANGHAI_LAT,
            lng = SHANGHAI_LNG,
            visitedAtIso = "2026-12-24T19:30:00+08:00",
            participants = listOf("小周", "阿哲", "小周", "  "),
            actualCostPerPerson = 168.0,
            photoUris = listOf("content://media/picker/101", "content://media/picker/102", "content://media/picker/101"),
            ratingLevel = "RECOMMEND",
            summaryNote = "  金牌脆皮鸡很赞  ",
            nowIso = "2026-12-24T21:00:00+08:00",
        )

        val beijingEntity = buildManualFootprintEntity(
            title = "北京火锅局",
            city = "北京市",
            venuePoiId = null,
            venueName = "南门涮肉",
            hubName = null,
            lat = BEIJING_LAT,
            lng = BEIJING_LNG,
            visitedAtIso = "2026-12-24T20:00:00+08:00",
            participants = listOf("小北"),
            actualCostPerPerson = 135.0,
            photoUris = emptyList(),
            ratingLevel = "NORMAL",
            summaryNote = null,
            nowIso = "2026-12-24T22:00:00+08:00",
        )

        assertTrue(shanghaiEntity.sessionId.startsWith("manual_"))
        assertTrue(beijingEntity.sessionId.startsWith("manual_"))
        assertNotEquals(shanghaiEntity.sessionId, beijingEntity.sessionId)
        assertEquals("fp_${shanghaiEntity.sessionId}", shanghaiEntity.footprintId)
        assertEquals("fp_${beijingEntity.sessionId}", beijingEntity.footprintId)

        assertEquals("外滩晚餐局", shanghaiEntity.title)
        assertEquals("上海市", shanghaiEntity.city)
        assertEquals("黄浦区", shanghaiEntity.hubName)
        assertEquals("B00155ABCD", shanghaiEntity.diningPoiId)
        assertEquals("南麓浙里（外滩店）", shanghaiEntity.diningPoiName)
        assertEquals(SHANGHAI_LAT, shanghaiEntity.diningGcj02Lat, EPS)
        assertEquals(SHANGHAI_LNG, shanghaiEntity.diningGcj02Lng, EPS)
        assertNotEquals(HANGZHOU_LAT, shanghaiEntity.diningGcj02Lat, 0.1)
        assertNotEquals(HANGZHOU_LNG, shanghaiEntity.diningGcj02Lng, 0.1)
        assertEquals("2026-12-24T19:30:00+08:00", shanghaiEntity.visitedAt)
        assertEquals(168.0, shanghaiEntity.actualCostPerPerson!!, EPS)
        assertEquals("RECOMMEND", shanghaiEntity.ratingLevel)
        assertEquals("金牌脆皮鸡很赞", shanghaiEntity.summaryNote)

        val summaryMap = GatherPointJson.decodeFromString<Map<String, String>>(shanghaiEntity.planSummaryJson)
        assertEquals("黄浦区", summaryMap["hub_name"])
        assertEquals("南麓浙里（外滩店）", summaryMap["dining_name"])
        assertEquals("金牌脆皮鸡很赞", summaryMap["highlight"])

        val participants = GatherPointJson.decodeFromString<List<String>>(shanghaiEntity.participantsJson)
        val attended = GatherPointJson.decodeFromString<List<String>>(shanghaiEntity.attendedMembersJson)
        val photos = GatherPointJson.decodeFromString<List<String>>(shanghaiEntity.photoUrisJson)
        assertEquals(listOf("小周", "阿哲"), participants)
        assertEquals(listOf("小周", "阿哲"), attended)
        assertEquals(listOf("content://media/picker/101", "content://media/picker/102"), photos)

        // Beijing fallback hubName and generated non-empty poiId
        assertEquals("南门涮肉", beijingEntity.hubName)
        assertTrue(beijingEntity.diningPoiId.startsWith("manual_poi_"))
        assertEquals(BEIJING_LAT, beijingEntity.diningGcj02Lat, EPS)
        assertEquals(BEIJING_LNG, beijingEntity.diningGcj02Lng, EPS)
        assertNotEquals(HANGZHOU_LAT, beijingEntity.diningGcj02Lat, 0.1)
        assertNotEquals(HANGZHOU_LNG, beijingEntity.diningGcj02Lng, 0.1)

        // Avoid double "manual_manual_" prefix when caller passes prefixed suffix
        val prefixed = buildManualFootprintEntity(
            title = "前缀检查",
            city = "北京市",
            venuePoiId = "p99",
            venueName = "聚宝源",
            hubName = "西城区",
            lat = BEIJING_LAT,
            lng = BEIJING_LNG,
            visitedAtIso = "2026-12-24T18:00:00+08:00",
            uniqueSuffix = "manual_fixed123",
        )
        assertEquals("manual_fixed123", prefixed.sessionId)
    }

    @Test(expected = IllegalArgumentException::class)
    fun buildManualFootprintEntityThrowsOnZeroCoordinates() {
        buildManualFootprintEntity(
            title = "非法坐标",
            city = "北京市",
            venuePoiId = null,
            venueName = "测试店",
            hubName = null,
            lat = 0.0,
            lng = 0.0,
            visitedAtIso = "2026-12-24T19:00:00+08:00",
        )
    }
}
