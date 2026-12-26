package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.network.CacheMeta
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.HourlyWeatherSummary
import com.gatherpoint.mvp.core.network.LifeIndexItem
import com.gatherpoint.mvp.core.network.TravelBriefingResponse
import com.gatherpoint.mvp.core.network.TravelCurrentWeather
import com.gatherpoint.mvp.core.network.WeatherAlertItem
import com.gatherpoint.mvp.core.network.WeatherAlertSeverity
import com.gatherpoint.mvp.core.work.ShortcutRoute
import com.gatherpoint.mvp.core.work.ShortcutTargetTab
import com.gatherpoint.mvp.core.work.parseShortcutTarget
import com.gatherpoint.mvp.feature.party.BuiltInCuisineWheelOptions
import com.gatherpoint.mvp.feature.party.WheelPoolSource
import com.gatherpoint.mvp.feature.party.buildDecisionWheelPool
import com.gatherpoint.mvp.feature.party.resolveDefaultWheelSource
import com.gatherpoint.mvp.feature.party.resolveWheelWinnerIndex
import com.gatherpoint.mvp.feature.travel.PackingChipKind
import com.gatherpoint.mvp.feature.travel.buildPackingAdviceChips
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HolidayPackingAndWheelTest {

    @Test
    fun packingAdviceUsesRealWeatherFieldsWithoutDependingOnNullAqi() {
        val rainySwingBriefing = TravelBriefingResponse(
            city = "杭州市",
            queryDate = "2026-12-26",
            alerts = listOf(
                WeatherAlertItem(
                    alertId = "a1",
                    title = "大风蓝色预警",
                    severity = WeatherAlertSeverity.MINOR,
                    typeName = "大风",
                    text = "阵风6-7级",
                ),
            ),
            current = TravelCurrentWeather(
                tempC = 14.0,
                text = "多云",
                precipMm = 0.0,
                windScale = "3-4",
            ),
            hourlySummary = HourlyWeatherSummary(
                minTempC = 8.0,
                maxTempC = 17.0,
                tempSwingC = 9.0,
                rainHoursCount = 2,
                firstRainTime = "19:00",
                summaryText = "未来12小时 8~17°C · 19:00起有降水",
            ),
            aqi = null,
            sunsetTime = null,
            indices = listOf(
                LifeIndexItem(
                    typeCode = "5",
                    name = "紫外线指数",
                    category = "强",
                    text = "户外注意防晒",
                ),
            ),
            cache = sampleCacheMeta(),
        )

        val chips = buildPackingAdviceChips(rainySwingBriefing)
        assertEquals(4, chips.size)
        assertEquals(
            listOf(
                PackingChipKind.UMBRELLA,
                PackingChipKind.COAT,
                PackingChipKind.WIND,
                PackingChipKind.SUNSCREEN,
            ),
            chips.map { it.kind },
        )
        assertTrue(chips[0].detail.contains("19:00"))
        assertTrue(chips[1].detail.contains("8°C"))

        val mildBriefing = TravelBriefingResponse(
            city = "杭州市",
            queryDate = "2026-12-26",
            current = TravelCurrentWeather(tempC = 21.0, text = "晴", precipMm = 0.0, windScale = "2"),
            hourlySummary = HourlyWeatherSummary(
                minTempC = 18.0,
                maxTempC = 22.0,
                tempSwingC = 4.0,
                rainHoursCount = 0,
                firstRainTime = null,
                summaryText = "未来12小时 18~22°C",
            ),
            cache = sampleCacheMeta(),
        )
        val mildChips = buildPackingAdviceChips(mildBriefing)
        assertEquals(listOf(PackingChipKind.LIGHT), mildChips.map { it.kind })

        assertTrue(buildPackingAdviceChips(null).isEmpty())
    }

    @Test
    fun legacyBriefingCacheJsonWithoutNewFieldsDecodesCleanly() {
        val legacyJson = """
            {
              "city": "杭州市",
              "query_date": "2026-12-25",
              "alerts": [],
              "minutely_bars": [],
              "indices": [],
              "cache": {
                "cache_hit": true,
                "cache_bucket": "geohash5",
                "cached_at": "2026-12-25T10:00:00+08:00",
                "ttl_seconds_remaining": 300,
                "is_stale": false
              },
              "degradations": []
            }
        """.trimIndent()

        val decoded = GatherPointJson.decodeFromString<TravelBriefingResponse>(legacyJson)
        assertEquals("杭州市", decoded.city)
        assertTrue(decoded.upcomingWindows.isEmpty())
        assertNull(decoded.hourlySummary)
    }

    @Test
    fun decisionWheelPoolColdStartFallbackCoordsAndWinnerGeometry() {
        // Cold start empty device defaults cleanly to 8 built-in cuisine presets
        assertEquals(
            WheelPoolSource.CUISINE_PRESETS,
            resolveDefaultWheelSource(emptyList(), emptyList()),
        )
        val presets = buildDecisionWheelPool(
            WheelPoolSource.CUISINE_PRESETS,
            emptyList(),
            emptyList(),
            "杭州市",
        )
        assertEquals(8, presets.size)
        assertEquals(BuiltInCuisineWheelOptions.size, presets.size)

        // Saved wishlist & whitelist (ignoring blacklist) preserve v2 coordinates & handle legacy null coords
        val prefs = listOf(
            MerchantPreferenceEntity(
                poiId = "p1",
                poiName = "潮汕牛肉锅",
                categoryGroup = "DINING",
                verdict = "WISHLIST",
                updatedAt = "2026-12-26T12:00:00+08:00",
                city = "杭州市",
                address = "湖滨银泰",
                gcj02Lat = 30.256,
                gcj02Lng = 120.163,
            ),
            MerchantPreferenceEntity(
                poiId = "p2",
                poiName = "老数据无坐标店",
                categoryGroup = "DINING",
                verdict = "WHITELIST",
                updatedAt = "2026-12-26T11:00:00+08:00",
            ),
            MerchantPreferenceEntity(
                poiId = "p3",
                poiName = "避雷黑店",
                categoryGroup = "DINING",
                verdict = "BLACKLIST",
                updatedAt = "2026-12-26T10:00:00+08:00",
            ),
        )
        assertEquals(
            WheelPoolSource.SAVED_PLACES,
            resolveDefaultWheelSource(emptyList(), prefs),
        )
        val savedPool = buildDecisionWheelPool(WheelPoolSource.SAVED_PLACES, emptyList(), prefs, "杭州市")
        assertEquals(listOf("潮汕牛肉锅", "老数据无坐标店"), savedPool.map { it.label })
        assertTrue(savedPool[0].hasValidCoords)
        assertFalse(savedPool[1].hasValidCoords)

        // Exact wheel winner geometry for 4 sectors (90 deg each):
        // rotation = 10 deg clockwise -> pointer at -90 deg sits inside sector 3 (270..360 -> 350 deg)
        assertEquals(0, resolveWheelWinnerIndex(0f, 4))
        assertEquals(3, resolveWheelWinnerIndex(10f, 4))
        assertEquals(2, resolveWheelWinnerIndex(100f, 4))
        assertEquals(1, resolveWheelWinnerIndex(200f, 4))
        assertEquals(0, resolveWheelWinnerIndex(720f, 4))

        // Shortcut route for decision_wheel
        assertEquals(
            ShortcutRoute(ShortcutTargetTab.DECISION_WHEEL, null),
            parseShortcutTarget("decision_wheel", null),
        )
    }

    private fun sampleCacheMeta() = CacheMeta(
        cacheHit = true,
        cacheBucket = "geohash5",
        cachedAt = "2026-12-26T12:00:00+08:00",
        ttlSecondsRemaining = 600,
        isStale = false,
    )
}
