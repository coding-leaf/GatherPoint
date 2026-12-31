package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.network.HourlyWeatherSummary
import com.gatherpoint.mvp.feature.travel.formatDistance
import com.gatherpoint.mvp.feature.travel.formatTravelBriefTempRange
import com.gatherpoint.mvp.feature.travel.formatTravelConditionMeta
import com.gatherpoint.mvp.feature.travel.hotKeywordsForCity
import com.gatherpoint.mvp.feature.travel.normalizeCityKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TravelWeatherAndCommuteLayoutTest {

    @Test
    fun formatTravelBriefTempRangeFormatsValidBoundsAndRejectsMissingData() {
        val valid = HourlyWeatherSummary(
            minTempC = 14.2,
            maxTempC = 20.4,
            tempSwingC = 6.2,
            rainHoursCount = 0,
            firstRainTime = null,
            summaryText = "未来12小时 14~20°C",
        )
        assertEquals("14°~20°", formatTravelBriefTempRange(valid))

        val rounded = valid.copy(minTempC = 8.6, maxTempC = 16.5)
        assertEquals("9°~17°", formatTravelBriefTempRange(rounded))

        assertNull(formatTravelBriefTempRange(null))
        assertNull(formatTravelBriefTempRange(valid.copy(minTempC = Double.NaN)))
        assertNull(formatTravelBriefTempRange(valid.copy(maxTempC = Double.POSITIVE_INFINITY)))
        assertNull(formatTravelBriefTempRange(valid.copy(minTempC = Double.NEGATIVE_INFINITY)))
    }

    @Test
    fun formatTravelConditionMetaKeepsFeelsLikeHumidityAndWindAlwaysVisible() {
        assertEquals(
            "体感 14° · 湿度 65% · 东北风3级",
            formatTravelConditionMeta(
                feelsLikeC = 14,
                humidityPct = 65,
                windDir = "东北风",
                windScale = "3",
            ),
        )
        assertEquals(
            "体感 18° · 湿度 50% · 南风4级",
            formatTravelConditionMeta(
                feelsLikeC = 18,
                humidityPct = 50,
                windDir = " 南风 ",
                windScale = " 4级 ",
            ),
        )
        assertEquals(
            "体感 11°",
            formatTravelConditionMeta(
                feelsLikeC = 11,
                humidityPct = null,
                windDir = "   ",
                windScale = "",
            ),
        )
        assertEquals(
            "湿度 72% · 2级风",
            formatTravelConditionMeta(
                feelsLikeC = null,
                humidityPct = 72,
                windDir = null,
                windScale = "2",
            ),
        )
        assertEquals(
            "北风",
            formatTravelConditionMeta(
                feelsLikeC = null,
                humidityPct = null,
                windDir = "北风",
                windScale = null,
            ),
        )
        assertEquals(
            "",
            formatTravelConditionMeta(
                feelsLikeC = null,
                humidityPct = null,
                windDir = "  ",
                windScale = "",
            ),
        )
    }

    @Test
    fun sharedTravelHelpersRemainConsistentAfterModularSplit() {
        assertEquals("杭州", normalizeCityKey("杭州市"))
        assertEquals("上海", normalizeCityKey("  上海市  "))
        assertEquals("香港", normalizeCityKey("香港特别行政区"))
        assertEquals("福建", normalizeCityKey("福建省"))
        assertEquals("成都", normalizeCityKey("成都"))

        assertEquals("0m", formatDistance(0))
        assertEquals("350m", formatDistance(350))
        assertEquals("999m", formatDistance(999))
        assertEquals("1.0km", formatDistance(1000))
        assertEquals("1.5km", formatDistance(1450))
        assertEquals("2.0km", formatDistance(2000))

        assertEquals(listOf("湖滨银泰", "武林广场", "城西银泰", "滨江天街"), hotKeywordsForCity("杭州市"))
        assertEquals(listOf("人民广场", "陆家嘴", "静安寺", "徐家汇"), hotKeywordsForCity("上海"))
        assertEquals(listOf("三里屯", "国贸", "中关村", "西单"), hotKeywordsForCity("北京"))
        assertEquals(listOf("市中心", "万达广场", "火车站", "地铁站"), hotKeywordsForCity("福州市"))
    }
}
