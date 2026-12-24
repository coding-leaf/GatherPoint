package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.ui.QUICK_SLOT_HOME
import com.gatherpoint.mvp.core.ui.QUICK_SLOT_RECENT
import com.gatherpoint.mvp.core.ui.QUICK_SLOT_SCHOOL
import com.gatherpoint.mvp.core.ui.QUICK_SLOT_WORK
import com.gatherpoint.mvp.core.ui.SavedQuickPlace
import com.gatherpoint.mvp.core.ui.decodeSavedQuickPlaces
import com.gatherpoint.mvp.core.ui.encodeSavedQuickPlaces
import com.gatherpoint.mvp.core.ui.isGooglePlusCode
import com.gatherpoint.mvp.core.ui.recordRecentPlace
import com.gatherpoint.mvp.core.ui.removeQuickPlace
import com.gatherpoint.mvp.core.ui.upsertQuickPlace
import com.gatherpoint.mvp.feature.travel.hotKeywordsForCity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickPlacesAndLocationPolishTest {

    private companion object {
        const val EPS = 1e-6
    }

    @Test
    fun ensureCitySuffixFormatsChineseCitiesAndPreservesOverseasNames() {
        assertEquals("上海市", LocationHelper.ensureCitySuffix("上海"))
        assertEquals("北京市", LocationHelper.ensureCitySuffix("  北京  "))
        assertEquals("杭州市", LocationHelper.ensureCitySuffix("杭州市"))
        assertEquals("延边朝鲜族自治州", LocationHelper.ensureCitySuffix("延边朝鲜族自治州"))
        assertEquals("锡林郭勒盟", LocationHelper.ensureCitySuffix("锡林郭勒盟"))
        assertEquals("朝阳区", LocationHelper.ensureCitySuffix("朝阳区"))
        assertEquals("阳朔县", LocationHelper.ensureCitySuffix("阳朔县"))
        assertEquals("香港特别行政区", LocationHelper.ensureCitySuffix("香港特别行政区"))
        assertEquals("阿勒泰地区", LocationHelper.ensureCitySuffix("阿勒泰地区"))

        // Overseas English names must stay untouched (never append "市")
        assertEquals("Mountain View", LocationHelper.ensureCitySuffix("Mountain View"))
        assertEquals("Tokyo", LocationHelper.ensureCitySuffix("Tokyo"))
        assertEquals("New York", LocationHelper.ensureCitySuffix("  New York  "))
        assertEquals("", LocationHelper.ensureCitySuffix(""))
    }

    @Test
    fun isGooglePlusCodeDetectsShortAndFullCodesWithoutFalsePositives() {
        assertTrue(isGooglePlusCode("6G79+VFM"))
        assertTrue(isGooglePlusCode("8Q7X6G79+VF"))
        assertTrue(isGooglePlusCode("  849vcwc8+r9  "))
        assertTrue(isGooglePlusCode("8Q7X0000+"))

        assertFalse(isGooglePlusCode("上海ifc商场"))
        assertFalse(isGooglePlusCode("延安东路"))
        assertFalse(isGooglePlusCode("正餐+续摊"))
        assertFalse(isGooglePlusCode("西湖文化广场"))
        assertFalse(isGooglePlusCode("1234+567"))
        assertFalse(isGooglePlusCode(""))
    }

    @Test
    fun upsertAndRemoveQuickPlaceReplaceBySlotWithoutDuplicates() {
        val homeV1 = SavedQuickPlace(
            slotId = QUICK_SLOT_HOME,
            label = "家",
            name = "西溪北苑",
            address = "杭州市 · 西湖区",
            city = "杭州市",
            gcj02Lat = 30.2891,
            gcj02Lng = 120.0712,
        )
        val work = SavedQuickPlace(
            slotId = QUICK_SLOT_WORK,
            label = "公司",
            name = "黄龙万科中心",
            address = "杭州市 · 西湖区学院路",
            city = "杭州市",
            gcj02Lat = 30.2788,
            gcj02Lng = 120.1235,
        )
        val homeV2 = homeV1.copy(
            name = "城西银泰城旁",
            gcj02Lat = 30.3012,
            gcj02Lng = 120.1104,
        )

        val step1 = upsertQuickPlace(emptyList(), homeV1)
        val step2 = upsertQuickPlace(step1, work)
        assertEquals(2, step2.size)

        val step3 = upsertQuickPlace(step2, homeV2)
        assertEquals(2, step3.size)
        assertEquals("城西银泰城旁", step3[0].name)
        assertEquals(30.3012, step3[0].gcj02Lat, EPS)
        assertEquals(QUICK_SLOT_WORK, step3[1].slotId)

        val afterRemove = removeQuickPlace(step3, QUICK_SLOT_HOME)
        assertEquals(1, afterRemove.size)
        assertEquals(QUICK_SLOT_WORK, afterRemove[0].slotId)
    }

    @Test
    fun recordRecentPlaceDeduplicatesMovesToTopAndCapsAtSix() {
        val items = (1..8).map { idx ->
            SavedQuickPlace(
                slotId = QUICK_SLOT_RECENT,
                label = "最近",
                name = "商圈$idx",
                address = "杭州市 · 地址$idx",
                city = "杭州市",
                gcj02Lat = 30.25 + idx * 0.005,
                gcj02Lng = 120.15 + idx * 0.005,
            )
        }

        var history: List<SavedQuickPlace> = emptyList()
        items.forEach { history = recordRecentPlace(history, it) }

        assertEquals(6, history.size)
        assertEquals(
            listOf("商圈8", "商圈7", "商圈6", "商圈5", "商圈4", "商圈3"),
            history.map { it.name },
        )

        // Duplicate entry (same city + trimmed name) moves to top and keeps max 6
        val revisit = items[4].copy(
            name = " 商圈5 ",
            city = " 杭州市 ",
            address = "杭州市 · 更新地址",
        )
        history = recordRecentPlace(history, revisit)
        assertEquals(6, history.size)
        assertEquals("商圈5", history.first().name)
        assertEquals("杭州市", history.first().city)
        assertEquals(
            listOf("商圈5", "商圈8", "商圈7", "商圈6", "商圈4", "商圈3"),
            history.map { it.name },
        )

        // Same name in a different city is NOT deduplicated
        val beijingSameName = items[4].copy(city = "北京市")
        history = recordRecentPlace(history, beijingSameName)
        assertEquals(6, history.size)
        assertEquals("北京市", history[0].city)
        assertEquals("杭州市", history[1].city)
    }

    @Test
    fun savedQuickPlacesJsonRoundTripAndCorruptInputSafety() {
        val sample = listOf(
            SavedQuickPlace(
                slotId = QUICK_SLOT_HOME,
                label = "家",
                name = "人民广场附近",
                address = "上海市 · 黄浦区",
                city = "上海市",
                gcj02Lat = 31.230416,
                gcj02Lng = 121.473701,
            ),
            SavedQuickPlace(
                slotId = QUICK_SLOT_SCHOOL,
                label = "学校",
                name = "五道口校区",
                address = "北京市 · 海淀区",
                city = "北京市",
                gcj02Lat = 39.9927,
                gcj02Lng = 116.3382,
            ),
        )

        val encoded = encodeSavedQuickPlaces(sample)
        val decoded = decodeSavedQuickPlaces(encoded)

        assertEquals(2, decoded.size)
        assertEquals(sample[0].slotId, decoded[0].slotId)
        assertEquals(sample[0].label, decoded[0].label)
        assertEquals(sample[0].name, decoded[0].name)
        assertEquals(sample[0].address, decoded[0].address)
        assertEquals(sample[0].city, decoded[0].city)
        assertEquals(sample[0].gcj02Lat, decoded[0].gcj02Lat, EPS)
        assertEquals(sample[0].gcj02Lng, decoded[0].gcj02Lng, EPS)
        assertEquals(sample[1], decoded[1])

        assertTrue(decodeSavedQuickPlaces(null).isEmpty())
        assertTrue(decodeSavedQuickPlaces("   ").isEmpty())
        assertTrue(decodeSavedQuickPlaces("{not-valid-json").isEmpty())
    }

    @Test
    fun hotKeywordsForCityProvidesExpectedDistrictsAndDefaultFallback() {
        assertEquals(listOf("湖滨银泰", "武林广场", "城西银泰", "滨江天街"), hotKeywordsForCity("杭州市"))
        assertEquals(listOf("人民广场", "陆家嘴", "静安寺", "徐家汇"), hotKeywordsForCity("上海市"))
        assertEquals(listOf("三里屯", "国贸", "中关村", "西单"), hotKeywordsForCity("北京市"))
        assertEquals(listOf("市中心", "万达广场", "火车站", "地铁站"), hotKeywordsForCity("成都市"))
    }
}
