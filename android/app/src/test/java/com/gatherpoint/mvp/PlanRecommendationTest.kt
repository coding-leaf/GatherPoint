package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.network.CategoryGroup
import com.gatherpoint.mvp.core.network.IndoorFlag
import com.gatherpoint.mvp.core.network.MemberCommute
import com.gatherpoint.mvp.core.network.PoiDetail
import com.gatherpoint.mvp.core.network.RecommendationPlan
import com.gatherpoint.mvp.core.network.ScoreBreakdown
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.feature.party.ChecklistTone
import com.gatherpoint.mvp.feature.party.PlanFilterState
import com.gatherpoint.mvp.feature.party.PlanSortMode
import com.gatherpoint.mvp.feature.party.buildFactualWeChatComparisonText
import com.gatherpoint.mvp.feature.party.buildPlanDecisionChecklist
import com.gatherpoint.mvp.feature.party.buildPrimaryRecommendationReason
import com.gatherpoint.mvp.feature.party.computeCommuteSummary
import com.gatherpoint.mvp.feature.party.filterRecommendationPlans
import com.gatherpoint.mvp.feature.party.sortRecommendationPlans
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanRecommendationTest {

    @Test
    fun commuteSummaryMatchesIndependentSlide16HandCalculation() {
        val groupA = listOf(10, 15, 15, 20, 40).mapIndexed { idx, min ->
            MemberCommute("a$idx", "成员$idx", "起点$idx", TravelMode.TRANSIT, min, min * 300)
        }
        val groupB = listOf(16, 18, 20, 22, 24).mapIndexed { idx, min ->
            MemberCommute("b$idx", "成员$idx", "起点$idx", TravelMode.TRANSIT, min, min * 300)
        }

        val summaryA = computeCommuteSummary(groupA)!!
        val summaryB = computeCommuteSummary(groupB)!!

        assertEquals(40, summaryA.maxMinutes)
        assertEquals(20.0, summaryA.avgMinutes, 0.01)
        assertEquals(28.10, summaryA.fairnessCost, 0.05)

        assertEquals(24, summaryB.maxMinutes)
        assertEquals(20.0, summaryB.avgMinutes, 0.01)
        assertEquals(18.57, summaryB.fairnessCost, 0.05)
        assertTrue(summaryB.fairnessCost < summaryA.fairnessCost)
        assertNull(computeCommuteSummary(emptyList()))
    }

    @Test
    fun threeSortModesUsePureLexicographicFactsAndIgnoreLegacyScores() {
        val planFairest = samplePlan(
            planId = "plan_fair",
            diningName = "均衡小馆",
            commuteMinutes = listOf(16, 18, 20, 22, 24),
            totalCost = 92,
            costComplete = true,
            rating = 4.4,
            legacyMatchScore = 0,
            legacyFairnessScore = 0,
        )
        val planCheapest = samplePlan(
            planId = "plan_cheap",
            diningName = "实惠家常菜",
            commuteMinutes = listOf(12, 20, 28, 30, 36),
            totalCost = 68,
            costComplete = true,
            rating = 4.2,
            legacyMatchScore = 10,
            legacyFairnessScore = 5,
        )
        val planTopRated = samplePlan(
            planId = "plan_rated",
            diningName = "口碑私房菜",
            commuteMinutes = listOf(10, 15, 15, 20, 40),
            totalCost = 115,
            costComplete = true,
            rating = 4.9,
            legacyMatchScore = 99,
            legacyFairnessScore = 35,
        )
        val input = listOf(planTopRated, planCheapest, planFairest)

        assertEquals(
            listOf("plan_fair", "plan_cheap", "plan_rated"),
            sortRecommendationPlans(input, PlanSortMode.FAIREST).map { it.planId },
        )
        assertEquals(
            listOf("plan_cheap", "plan_fair", "plan_rated"),
            sortRecommendationPlans(input, PlanSortMode.CHEAPEST).map { it.planId },
        )
        assertEquals(
            listOf("plan_rated", "plan_fair", "plan_cheap"),
            sortRecommendationPlans(input, PlanSortMode.HIGHEST_RATED).map { it.planId },
        )
    }

    @Test
    fun missingValuesRankStrictlyAfterCompleteValuesAndTiesAreDeterministic() {
        val partialLowCost = samplePlan(
            planId = "plan_partial",
            diningName = "缺续摊价门店",
            commuteMinutes = listOf(20, 20),
            totalCost = 55,
            costComplete = false,
            rating = null,
        )
        val unknownAll = samplePlan(
            planId = "plan_unknown",
            diningName = "缺价缺路程门店",
            commuteMinutes = emptyList(),
            totalCost = null,
            costComplete = false,
            rating = null,
        )
        val completeHigherCost = samplePlan(
            planId = "plan_complete_b",
            diningName = "明码标价B",
            commuteMinutes = listOf(22, 22),
            totalCost = 88,
            costComplete = true,
            rating = 4.6,
        )
        val completeTieA = samplePlan(
            planId = "plan_complete_a",
            diningName = "明码标价A",
            commuteMinutes = listOf(22, 22),
            totalCost = 88,
            costComplete = true,
            rating = 4.6,
        )
        val input = listOf(unknownAll, completeHigherCost, partialLowCost, completeTieA)

        // CHEAPEST: complete priced plans beat partial/unknown regardless of partial number; ties break by planId
        assertEquals(
            listOf("plan_complete_a", "plan_complete_b", "plan_partial", "plan_unknown"),
            sortRecommendationPlans(input, PlanSortMode.CHEAPEST).map { it.planId },
        )
        // FAIREST: valid commutes beat empty commute
        assertEquals(
            listOf("plan_partial", "plan_complete_a", "plan_complete_b", "plan_unknown"),
            sortRecommendationPlans(input, PlanSortMode.FAIREST).map { it.planId },
        )
        // HIGHEST_RATED: valid rating beats null; ties break by fairnessCost then planId
        assertEquals(
            listOf("plan_complete_a", "plan_complete_b", "plan_partial", "plan_unknown"),
            sortRecommendationPlans(input, PlanSortMode.HIGHEST_RATED).map { it.planId },
        )
    }

    @Test
    fun primaryReasonAndWeChatTextShowFactsOnlyAndNeverFabricateSuperlativesOrScores() {
        val planA = samplePlan(
            planId = "p1",
            diningName = "西湖杭帮菜",
            afterName = "同楼桌游",
            sameMall = true,
            commuteMinutes = listOf(16, 20, 24),
            totalCost = 78,
            costComplete = true,
            rating = 4.8,
            legacyMatchScore = 94,
        )
        val planB = samplePlan(
            planId = "p2",
            diningName = "滨江小馆",
            commuteMinutes = listOf(12, 25, 38),
            totalCost = null,
            costComplete = false,
            rating = null,
            legacyMatchScore = 61,
        )

        val visible = sortRecommendationPlans(listOf(planB, planA), PlanSortMode.FAIREST)
        val fairReasonA = buildPrimaryRecommendationReason(planA, visible, PlanSortMode.FAIREST)
        val cheapReasonB = buildPrimaryRecommendationReason(planB, visible, PlanSortMode.CHEAPEST)
        val ratingReasonSingle = buildPrimaryRecommendationReason(planA, listOf(planA), PlanSortMode.HIGHEST_RATED)

        assertTrue(fairReasonA.contains("当前路程最均衡"))
        assertTrue(fairReasonA.contains("24 分钟"))
        assertTrue(cheapReasonB.contains("待定"))
        assertFalse(ratingReasonSingle.contains("最高")) // single plan must not claim superlative
        assertTrue(ratingReasonSingle.contains("4.8★"))

        // Identical cost values must not claim "最省"
        val planATie = planA.copy(planId = "p1_tie", totalCostEstimate = 78)
        val tieCheapReason = buildPrimaryRecommendationReason(planA, listOf(planA, planATie), PlanSortMode.CHEAPEST)
        assertFalse(tieCheapReason.contains("最省"))

        val shareText = buildFactualWeChatComparisonText("周五小聚", visible, PlanSortMode.FAIREST)
        assertTrue(shareText.contains("按最公平排序"))
        assertTrue(shareText.contains("西湖杭帮菜 + 同楼桌游"))
        assertTrue(shareText.contains("同栋不用淋雨"))
        assertTrue(shareText.contains("4.8★"))
        assertTrue(shareText.contains("人均待定"))
        assertFalse(shareText.contains("94分"))
        assertFalse(shareText.contains("61分"))
    }

    @Test
    fun decisionChecklistHighlightsUnknownCostAndPreservesNonRedundantServerFacts() {
        val plan = samplePlan(
            planId = "p_check",
            diningName = "城西小馆",
            afterName = "楼上桌游",
            sameMall = true,
            commuteMinutes = listOf(18, 22, 26),
            totalCost = null,
            costComplete = false,
            rating = 4.6,
            explainReasons = listOf(
                "全员最长路程约 26 分钟，平均约 22 分钟",
                "正餐与续摊在同一商场室内，转场不用风吹雨淋",
                "匹配分 88 分，综合总分领先",
                "已按全员忌口严格筛选",
                "命中你的红榜常去好店",
            ),
        )

        val checklist = buildPlanDecisionChecklist(plan)
        val budgetItem = checklist.first { it.label == "预算与消费" }
        assertEquals(ChecklistTone.CAUTION, budgetItem.tone)
        assertTrue(budgetItem.value.contains("确认"))

        val mallItem = checklist.first { it.label == "两站衔接" }
        assertEquals(ChecklistTone.POSITIVE, mallItem.tone)
        assertTrue(mallItem.value.contains("同一商场"))

        val extraValues = checklist.filter { it.label == "筛选依据" }.map { it.value }
        assertEquals(listOf("已按全员忌口严格筛选", "命中你的红榜常去好店"), extraValues)
        assertTrue(checklist.none { it.value.contains("匹配分") || it.value.contains("总分") })

        // Zero cost and zero rating must be treated as missing, never as ¥0 or 0.0★
        val zeroInvalid = samplePlan(
            planId = "p_zero",
            diningName = "零值边界店",
            commuteMinutes = listOf(15, 15),
            totalCost = 0,
            costComplete = true,
            rating = 0.0,
        )
        val validNormal = samplePlan(
            planId = "p_norm",
            diningName = "正常标价店",
            commuteMinutes = listOf(20, 20),
            totalCost = 85,
            costComplete = true,
            rating = 4.2,
        )
        assertEquals(
            listOf("p_norm", "p_zero"),
            sortRecommendationPlans(listOf(zeroInvalid, validNormal), PlanSortMode.CHEAPEST).map { it.planId },
        )
        assertEquals(
            listOf("p_norm", "p_zero"),
            sortRecommendationPlans(listOf(zeroInvalid, validNormal), PlanSortMode.HIGHEST_RATED).map { it.planId },
        )
    }

    @Test
    fun emptySingleFilterAndSwapRerankWorkCleanly() {
        assertTrue(sortRecommendationPlans(emptyList(), PlanSortMode.FAIREST).isEmpty())

        val indoorExpensive = samplePlan(
            planId = "p_in",
            diningName = "商场餐厅",
            indoorFlag = IndoorFlag.MALL_COMPLEX,
            commuteMinutes = listOf(20, 22),
            totalCost = 110,
            costComplete = true,
            rating = 4.5,
        )
        val outdoorCheap = samplePlan(
            planId = "p_out",
            diningName = "露天烧烤",
            indoorFlag = IndoorFlag.OUTDOOR,
            commuteMinutes = listOf(18, 20),
            totalCost = 65,
            costComplete = true,
            rating = 4.3,
        )
        val indoorMid = samplePlan(
            planId = "p_mid",
            diningName = "室内小炒",
            indoorFlag = IndoorFlag.INDOOR,
            commuteMinutes = listOf(25, 28),
            totalCost = 90,
            costComplete = true,
            rating = 4.7,
        )

        val filtered = filterRecommendationPlans(
            listOf(indoorExpensive, outdoorCheap, indoorMid),
            PlanFilterState(indoorOnly = true),
        )
        assertEquals(
            listOf("p_mid", "p_in"),
            sortRecommendationPlans(filtered, PlanSortMode.CHEAPEST).map { it.planId },
        )

        // Simulate swap on p_in reducing cost to ¥72 -> should jump ahead under CHEAPEST
        val swapped = filtered.map {
            if (it.planId == "p_in") it.copy(totalCostEstimate = 72, totalCostDisplay = "人均约 ¥72") else it
        }
        assertEquals(
            listOf("p_in", "p_mid"),
            sortRecommendationPlans(swapped, PlanSortMode.CHEAPEST).map { it.planId },
        )
    }

    private fun samplePlan(
        planId: String,
        diningName: String,
        afterName: String? = null,
        sameMall: Boolean = false,
        indoorFlag: IndoorFlag = IndoorFlag.INDOOR,
        commuteMinutes: List<Int>,
        totalCost: Int?,
        costComplete: Boolean,
        rating: Double?,
        legacyMatchScore: Int = 75,
        legacyFairnessScore: Int = 25,
        explainReasons: List<String> = emptyList(),
    ): RecommendationPlan {
        val dining = PoiDetail(
            poiId = "poi_$planId",
            name = diningName,
            categoryGroup = CategoryGroup.DINING,
            typecode = "050100",
            gcj02Lat = 30.259,
            gcj02Lng = 120.165,
            address = "湖滨路 1 号",
            rating = rating,
            avgCost = totalCost,
            costDisplay = if (totalCost != null) "¥$totalCost/人" else "人均待定",
            opentimeDisplay = "10:00-22:00",
            indoorFlag = indoorFlag,
            amapNavUri = "https://uri.amap.com/navigation?to=120.165,30.259",
        )
        val after = afterName?.let {
            PoiDetail(
                poiId = "after_$planId",
                name = it,
                categoryGroup = CategoryGroup.ENTERTAINMENT,
                typecode = "080306",
                gcj02Lat = 30.259,
                gcj02Lng = 120.165,
                address = "湖滨路 1 号",
                rating = 4.7,
                avgCost = null,
                costDisplay = "人均待定",
                opentimeDisplay = "12:00-24:00",
                indoorFlag = IndoorFlag.MALL_COMPLEX,
                amapNavUri = "https://uri.amap.com/navigation?to=120.165,30.259",
            )
        }
        return RecommendationPlan(
            planId = planId,
            sessionId = "s_1",
            hubId = "hub_1",
            hubName = "湖滨商圈",
            hubGcj02Lat = 30.259,
            hubGcj02Lng = 120.165,
            rankOrder = 1,
            diningPoi = dining,
            afterPoi = after,
            sameMallComplex = sameMall,
            walkSecondsBetween = if (after != null && !sameMall) 300 else null,
            memberCommutes = commuteMinutes.mapIndexed { idx, min ->
                MemberCommute("m$idx", "成员$idx", "起点$idx", TravelMode.TRANSIT, min, min * 300)
            },
            totalCostEstimate = totalCost,
            costCompleteFlag = costComplete,
            totalCostDisplay = if (costComplete && totalCost != null) "人均约 ¥$totalCost" else "人均待定",
            matchScore = legacyMatchScore,
            scoreBreakdown = ScoreBreakdown(
                fairnessScore = legacyFairnessScore,
                budgetScore = 20,
                preferenceScore = 15,
                qualityScore = 10,
                bonusScore = 5,
            ),
            explainReasons = explainReasons,
            diningSwapRemaining = 2,
            afterSwapRemaining = 2,
        )
    }
}
