package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.network.CategoryGroup
import com.gatherpoint.mvp.core.network.IndoorFlag
import com.gatherpoint.mvp.core.network.PoiDetail
import com.gatherpoint.mvp.core.network.RecommendationPlan
import com.gatherpoint.mvp.core.network.ScoreBreakdown
import com.gatherpoint.mvp.feature.party.PlanFilterState
import com.gatherpoint.mvp.feature.party.buildIsoFromLocalDateTime
import com.gatherpoint.mvp.feature.party.filterRecommendationPlans
import com.gatherpoint.mvp.feature.party.formatFriendlyPartyTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class PartyFilterAndTimeBehaviorTest {

    @Test
    fun buildIsoFromLocalDateTimeProducesValidOffsetIsoString() {
        val shanghai = ZoneId.of("Asia/Shanghai")
        val iso = buildIsoFromLocalDateTime(
            year = 2026,
            month = 12,
            dayOfMonth = 25,
            hour = 18,
            minute = 30,
            zoneId = shanghai,
        )

        assertEquals("2026-12-25T18:30:00+08:00", iso)
        val parsed = OffsetDateTime.parse(iso)
        assertEquals(2026, parsed.year)
        assertEquals(12, parsed.monthValue)
        assertEquals(25, parsed.dayOfMonth)
        assertEquals(18, parsed.hour)
        assertEquals(30, parsed.minute)
        assertEquals(ZoneOffset.ofHours(8), parsed.offset)

        val tokyoIso = buildIsoFromLocalDateTime(
            year = 2026,
            month = 12,
            dayOfMonth = 26,
            hour = 9,
            minute = 5,
            zoneId = ZoneId.of("Asia/Tokyo"),
        )
        assertEquals("2026-12-26T09:05:00+09:00", tokyoIso)
        assertEquals(ZoneOffset.ofHours(9), OffsetDateTime.parse(tokyoIso).offset)
    }

    @Test
    fun formatFriendlyPartyTimeOutputsChineseAndHidesRawIsoTokens() {
        val fridayIso = "2026-12-25T18:30:00+08:00"
        val formattedFriday = formatFriendlyPartyTime(fridayIso)
        assertEquals("12月25日 周五 18:30", formattedFriday)
        assertFalse("Friendly time must not expose 'T'", formattedFriday.contains("T"))
        assertFalse("Friendly time must not expose '+08:00'", formattedFriday.contains("+08:00"))

        val saturdayIso = "2026-12-26T09:05:00+08:00"
        val formattedSaturday = formatFriendlyPartyTime(saturdayIso)
        assertEquals("12月26日 周六 09:05", formattedSaturday)
        assertTrue(formattedSaturday.contains("12月") && formattedSaturday.contains("26日"))
        assertTrue(formattedSaturday.contains("周六") && formattedSaturday.contains("09:05"))

        val invalidFallback = formatFriendlyPartyTime("not-a-date")
        assertFalse(invalidFallback.contains("T"))
        assertFalse(invalidFallback.contains("+08:00"))
    }

    @Test
    fun planFilterStateActiveCountTracksEnabledOptions() {
        assertEquals(0, PlanFilterState().activeCount)
        assertEquals(1, PlanFilterState(indoorOnly = true).activeCount)
        assertEquals(1, PlanFilterState(maxCostPerPerson = 120).activeCount)
        assertEquals(1, PlanFilterState(minRating = 4.5).activeCount)
        assertEquals(2, PlanFilterState(indoorOnly = true, maxCostPerPerson = 80).activeCount)
        assertEquals(3, PlanFilterState(indoorOnly = true, maxCostPerPerson = 200, minRating = 4.0).activeCount)
    }

    @Test
    fun filterRecommendationPlansFiltersIndoorCostRatingAndUnknownCost() {
        val plans = listOf(
            samplePlan(
                planId = "indoor-affordable-high",
                diningIndoor = IndoorFlag.INDOOR,
                afterIndoor = IndoorFlag.INDOOR,
                sameMallComplex = false,
                totalCostEstimate = 110,
                rating = 4.6,
            ),
            samplePlan(
                planId = "same-mall-mid",
                diningIndoor = IndoorFlag.UNKNOWN,
                afterIndoor = IndoorFlag.OUTDOOR,
                sameMallComplex = true,
                totalCostEstimate = 180,
                rating = 4.2,
            ),
            samplePlan(
                planId = "outdoor-cheap-low",
                diningIndoor = IndoorFlag.OUTDOOR,
                afterIndoor = null,
                sameMallComplex = false,
                totalCostEstimate = 75,
                rating = 3.8,
            ),
            samplePlan(
                planId = "indoor-dining-outdoor-after-unknown-cost",
                diningIndoor = IndoorFlag.MALL_COMPLEX,
                afterIndoor = IndoorFlag.OUTDOOR,
                sameMallComplex = false,
                totalCostEstimate = null,
                rating = 4.8,
            ),
            samplePlan(
                planId = "indoor-only-expensive-no-rating",
                diningIndoor = IndoorFlag.INDOOR,
                afterIndoor = null,
                sameMallComplex = false,
                totalCostEstimate = 220,
                rating = null,
            ),
        )

        // Default filter keeps all plans
        assertEquals(
            plans.map { it.planId },
            filterRecommendationPlans(plans, PlanFilterState()).map { it.planId },
        )

        // indoorOnly keeps plans with both dining & after indoor/mall, OR sameMallComplex == true
        assertEquals(
            listOf("indoor-affordable-high", "same-mall-mid", "indoor-only-expensive-no-rating"),
            filterRecommendationPlans(plans, PlanFilterState(indoorOnly = true)).map { it.planId },
        )

        // maxCostPerPerson strictly excludes over-budget AND null (unknown) cost plans
        assertEquals(
            listOf("indoor-affordable-high", "outdoor-cheap-low"),
            filterRecommendationPlans(plans, PlanFilterState(maxCostPerPerson = 120)).map { it.planId },
        )

        // minRating treats null rating as 0.0
        assertEquals(
            listOf("indoor-affordable-high", "indoor-dining-outdoor-after-unknown-cost"),
            filterRecommendationPlans(plans, PlanFilterState(minRating = 4.5)).map { it.planId },
        )
        assertEquals(
            listOf("indoor-affordable-high", "same-mall-mid", "indoor-dining-outdoor-after-unknown-cost"),
            filterRecommendationPlans(plans, PlanFilterState(minRating = 4.0)).map { it.planId },
        )

        // Combined filter
        assertEquals(
            listOf("indoor-affordable-high"),
            filterRecommendationPlans(
                plans,
                PlanFilterState(indoorOnly = true, maxCostPerPerson = 150, minRating = 4.5),
            ).map { it.planId },
        )

        // Unmatchable combination returns empty list cleanly
        assertTrue(
            filterRecommendationPlans(
                plans,
                PlanFilterState(indoorOnly = true, maxCostPerPerson = 80, minRating = 4.5),
            ).isEmpty(),
        )
    }

    private fun samplePlan(
        planId: String,
        diningIndoor: IndoorFlag,
        afterIndoor: IndoorFlag?,
        sameMallComplex: Boolean,
        totalCostEstimate: Int?,
        rating: Double?,
    ): RecommendationPlan = RecommendationPlan(
        planId = planId,
        sessionId = "sess-1",
        hubId = "hub-1",
        hubName = "湖滨商圈",
        hubGcj02Lat = 30.256,
        hubGcj02Lng = 120.163,
        rankOrder = 1,
        diningPoi = samplePoi(
            poiId = "dining-$planId",
            categoryGroup = CategoryGroup.DINING,
            indoorFlag = diningIndoor,
            rating = rating,
        ),
        afterPoi = afterIndoor?.let {
            samplePoi(
                poiId = "after-$planId",
                categoryGroup = CategoryGroup.ENTERTAINMENT,
                indoorFlag = it,
                rating = 4.3,
            )
        },
        sameMallComplex = sameMallComplex,
        walkSecondsBetween = if (afterIndoor != null) 180 else null,
        memberCommutes = emptyList(),
        totalCostEstimate = totalCostEstimate,
        costCompleteFlag = totalCostEstimate != null,
        totalCostDisplay = totalCostEstimate?.let { "人均¥$it" } ?: "人均待定",
        matchScore = 88,
        scoreBreakdown = ScoreBreakdown(
            fairnessScore = 30,
            budgetScore = 20,
            preferenceScore = 16,
            qualityScore = 14,
            bonusScore = 8,
        ),
        explainReasons = listOf("测试方案"),
        diningSwapRemaining = 2,
        afterSwapRemaining = 1,
    )

    private fun samplePoi(
        poiId: String,
        categoryGroup: CategoryGroup,
        indoorFlag: IndoorFlag,
        rating: Double?,
    ): PoiDetail = PoiDetail(
        poiId = poiId,
        name = "测试门店-$poiId",
        categoryGroup = categoryGroup,
        typecode = if (categoryGroup == CategoryGroup.DINING) "050000" else "080000",
        gcj02Lat = 30.256,
        gcj02Lng = 120.163,
        address = "杭州市上城区延安路 100 号",
        rating = rating,
        avgCost = 100,
        costDisplay = "人均¥100",
        opentimeDisplay = "11:00-22:00",
        indoorFlag = indoorFlag,
        amapNavUri = "androidamap://navi?lat=30.256&lon=120.163&dev=0",
    )
}
