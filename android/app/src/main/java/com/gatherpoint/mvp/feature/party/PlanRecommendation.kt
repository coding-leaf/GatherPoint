package com.gatherpoint.mvp.feature.party

import com.gatherpoint.mvp.core.network.MemberCommute
import com.gatherpoint.mvp.core.network.RecommendationPlan
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class PlanSortMode(val label: String) {
    FAIREST("最公平"),
    CHEAPEST("最省钱"),
    HIGHEST_RATED("高口碑"),
}

data class CommuteSummary(
    val maxMinutes: Int,
    val avgMinutes: Double,
    val stdDevMinutes: Double,
    val fairnessCost: Double,
)

enum class ChecklistTone {
    POSITIVE,
    NEUTRAL,
    CAUTION,
}

data class PlanChecklistItem(
    val label: String,
    val value: String,
    val tone: ChecklistTone,
)

fun computeCommuteSummary(memberCommutes: List<MemberCommute>): CommuteSummary? {
    if (memberCommutes.isEmpty()) return null
    val mins = memberCommutes.map { it.durationMinutes.toDouble() }
    val maxM = mins.max()
    val avgM = mins.average()
    val variance = if (mins.size >= 2) {
        mins.map { (it - avgM) * (it - avgM) }.average()
    } else {
        0.0
    }
    val stdM = sqrt(variance)
    val cost = ((0.5 * maxM + 0.3 * avgM + 0.2 * stdM) * 100.0).roundToInt() / 100.0
    return CommuteSummary(
        maxMinutes = maxM.roundToInt(),
        avgMinutes = (avgM * 10.0).roundToInt() / 10.0,
        stdDevMinutes = (stdM * 10.0).roundToInt() / 10.0,
        fairnessCost = cost,
    )
}

fun hasCompletePlanCost(plan: RecommendationPlan): Boolean {
    val cost = plan.totalCostEstimate
    return plan.costCompleteFlag && cost != null && cost > 0
}

fun validDiningRating(plan: RecommendationPlan): Double? {
    return plan.diningPoi.rating?.takeIf { it > 0.0 }
}

/**
 * Pure deterministic lexicographic ordering with zero cross-dimension weights.
 * Never reads legacy `matchScore` or `scoreBreakdown`.
 */
fun sortRecommendationPlans(
    plans: List<RecommendationPlan>,
    mode: PlanSortMode,
): List<RecommendationPlan> {
    if (plans.size <= 1) return plans.toList()
    return when (mode) {
        PlanSortMode.FAIREST -> plans.sortedWith(
            compareBy<RecommendationPlan>(
                { if (computeCommuteSummary(it.memberCommutes) != null) 0 else 1 },
                { computeCommuteSummary(it.memberCommutes)?.fairnessCost ?: Double.POSITIVE_INFINITY },
                { computeCommuteSummary(it.memberCommutes)?.maxMinutes ?: Int.MAX_VALUE },
                { if (hasCompletePlanCost(it)) 0 else 1 },
                { it.planId },
            ),
        )

        PlanSortMode.CHEAPEST -> plans.sortedWith(
            compareBy<RecommendationPlan>(
                { if (hasCompletePlanCost(it)) 0 else 1 },
                { if (hasCompletePlanCost(it)) (it.totalCostEstimate ?: Int.MAX_VALUE) else Int.MAX_VALUE },
                { if (computeCommuteSummary(it.memberCommutes) != null) 0 else 1 },
                { computeCommuteSummary(it.memberCommutes)?.fairnessCost ?: Double.POSITIVE_INFINITY },
                { it.planId },
            ),
        )

        PlanSortMode.HIGHEST_RATED -> plans.sortedWith(
            compareBy<RecommendationPlan>(
                { if (validDiningRating(it) != null) 0 else 1 },
                { -(validDiningRating(it) ?: Double.NEGATIVE_INFINITY) },
                { if (computeCommuteSummary(it.memberCommutes) != null) 0 else 1 },
                { computeCommuteSummary(it.memberCommutes)?.fairnessCost ?: Double.POSITIVE_INFINITY },
                { it.planId },
            ),
        )
    }
}

/**
 * Build one concise factual line aligned with the active sort mode.
 * Never fabricates superlatives when comparable data is missing or identical.
 */
fun buildPrimaryRecommendationReason(
    plan: RecommendationPlan,
    visiblePlans: List<RecommendationPlan>,
    mode: PlanSortMode,
): String {
    return when (mode) {
        PlanSortMode.FAIREST -> {
            val summary = computeCommuteSummary(plan.memberCommutes)
                ?: return "路程待确认 · ${plan.hubName}"
            val comparableCosts = visiblePlans.mapNotNull { computeCommuteSummary(it.memberCommutes)?.fairnessCost }
            val minCost = comparableCosts.minOrNull()
            val hasSpread = comparableCosts.size >= 2 && comparableCosts.distinct().size >= 2
            if (hasSpread && minCost != null && summary.fairnessCost == minCost) {
                "当前路程最均衡 · 最远 ${summary.maxMinutes} 分钟，均值 ${summary.avgMinutes.roundToInt()} 分钟"
            } else {
                "全员最远约 ${summary.maxMinutes} 分钟，均值 ${summary.avgMinutes.roundToInt()} 分钟"
            }
        }

        PlanSortMode.CHEAPEST -> {
            if (!hasCompletePlanCost(plan)) {
                return "含人均待定门店，出发前建议核实消费"
            }
            val cost = plan.totalCostEstimate!!
            val comparableCosts = visiblePlans
                .filter { hasCompletePlanCost(it) }
                .mapNotNull { it.totalCostEstimate }
            val minCost = comparableCosts.minOrNull()
            val hasSpread = comparableCosts.size >= 2 && comparableCosts.distinct().size >= 2
            val scopeSuffix = if (plan.afterPoi != null) "（含饭后）" else ""
            if (hasSpread && minCost != null && cost == minCost) {
                "当前人均最省 · 约 ¥$cost$scopeSuffix"
            } else {
                "人均约 ¥$cost$scopeSuffix"
            }
        }

        PlanSortMode.HIGHEST_RATED -> {
            val rating = validDiningRating(plan)
                ?: return "暂无商家星级，可点开详情核对门店信息"
            val comparableRatings = visiblePlans.mapNotNull { validDiningRating(it) }
            val maxRating = comparableRatings.maxOrNull()
            val hasSpread = comparableRatings.size >= 2 && comparableRatings.distinct().size >= 2
            val ratingLabel = String.format(Locale.US, "%.1f", rating)
            if (hasSpread && maxRating != null && rating == maxRating) {
                "当前口碑最高 · 原始评分 ${ratingLabel}★"
            } else {
                "商家原始评分 ${ratingLabel}★ · ${plan.hubName}"
            }
        }
    }
}

/**
 * Factual decision checklist for PlanDetailBottomSheet (replaces quantitative score bar).
 */
fun buildPlanDecisionChecklist(plan: RecommendationPlan): List<PlanChecklistItem> {
    val items = mutableListOf<PlanChecklistItem>()

    val commute = computeCommuteSummary(plan.memberCommutes)
    if (commute != null) {
        items.add(
            PlanChecklistItem(
                label = "通勤路程",
                value = "最远约 ${commute.maxMinutes} 分钟 · 全员均值 ${commute.avgMinutes.roundToInt()} 分钟",
                tone = if (commute.maxMinutes <= 35) ChecklistTone.POSITIVE else ChecklistTone.NEUTRAL,
            ),
        )
    } else {
        items.add(
            PlanChecklistItem(
                label = "通勤路程",
                value = "路程数据待确认",
                tone = ChecklistTone.CAUTION,
            ),
        )
    }

    if (hasCompletePlanCost(plan)) {
        val display = plan.totalCostDisplay.takeIf { it.isNotBlank() && !it.contains("待定") }
            ?: "人均约 ¥${plan.totalCostEstimate}"
        items.add(
            PlanChecklistItem(
                label = "预算与消费",
                value = display,
                tone = ChecklistTone.POSITIVE,
            ),
        )
    } else {
        val rawDisplay = plan.totalCostDisplay.ifBlank { "人均待定" }
        val hint = if (rawDisplay.contains("确认")) rawDisplay else "$rawDisplay（建议出发前致电确认）"
        items.add(
            PlanChecklistItem(
                label = "预算与消费",
                value = hint,
                tone = ChecklistTone.CAUTION,
            ),
        )
    }

    val after = plan.afterPoi
    if (after != null) {
        when {
            plan.sameMallComplex -> items.add(
                PlanChecklistItem(
                    label = "两站衔接",
                    value = "正餐与饭后在同一商场，转场不用淋雨",
                    tone = ChecklistTone.POSITIVE,
                ),
            )
            plan.walkSecondsBetween != null -> {
                val walkMin = maxOf(1, (plan.walkSecondsBetween / 60.0).roundToInt())
                items.add(
                    PlanChecklistItem(
                        label = "两站衔接",
                        value = "两站步行约 $walkMin 分钟",
                        tone = if (walkMin <= 10) ChecklistTone.POSITIVE else ChecklistTone.NEUTRAL,
                    ),
                )
            }
            else -> items.add(
                PlanChecklistItem(
                    label = "饭后去处",
                    value = after.name,
                    tone = ChecklistTone.NEUTRAL,
                ),
            )
        }
    }

    val diningRating = validDiningRating(plan)
    val afterRating = after?.rating?.takeIf { it > 0.0 }
    if (diningRating != null) {
        val base = "正餐 ${String.format(Locale.US, "%.1f", diningRating)}★"
        val full = if (afterRating != null) {
            "$base · 饭后 ${String.format(Locale.US, "%.1f", afterRating)}★"
        } else {
            base
        }
        items.add(
            PlanChecklistItem(
                label = "商家原始评分",
                value = full,
                tone = if (diningRating >= 4.4) ChecklistTone.POSITIVE else ChecklistTone.NEUTRAL,
            ),
        )
    } else {
        items.add(
            PlanChecklistItem(
                label = "商家原始评分",
                value = "暂无公开星级",
                tone = ChecklistTone.NEUTRAL,
            ),
        )
    }

    // Preserve extra non-redundant factual notes from server (e.g. dietary avoid, whitelist, indoor rain)
    val redundantKeywords = listOf("最长路程", "人均约", "人均待定", "同一商场", "两站步行", "匹配分", "总分")
    plan.explainReasons
        .map { it.trim() }
        .filter { reason ->
            reason.isNotBlank() && redundantKeywords.none { kw -> reason.contains(kw) }
        }
        .distinct()
        .forEach { extra ->
            items.add(
                PlanChecklistItem(
                    label = "筛选依据",
                    value = extra,
                    tone = ChecklistTone.POSITIVE,
                ),
            )
        }

    return items
}

/**
 * Score-free comparison message for group chat sharing.
 */
fun buildFactualWeChatComparisonText(
    title: String,
    plans: List<RecommendationPlan>,
    mode: PlanSortMode,
): String = buildString {
    appendLine("【$title】聚会备选方案（按${mode.label}排序）：")
    plans.forEachIndexed { idx, plan ->
        val num = idx + 1
        append("$num. ${plan.diningPoi.name}")
        plan.afterPoi?.let { append(" + ${it.name}") }
        appendLine()

        val costPart = when {
            hasCompletePlanCost(plan) -> "人均约¥${plan.totalCostEstimate}"
            plan.totalCostDisplay.isNotBlank() -> plan.totalCostDisplay
            else -> "人均待定"
        }
        val commutePart = computeCommuteSummary(plan.memberCommutes)?.let {
            "最远约${it.maxMinutes}分钟"
        } ?: "路程待确认"
        val extras = buildList {
            if (plan.sameMallComplex) add("同栋不用淋雨")
            validDiningRating(plan)?.let { add("${String.format(Locale.US, "%.1f", it)}★") }
        }
        val extraSuffix = if (extras.isNotEmpty()) " · ${extras.joinToString(" · ")}" else ""
        appendLine("   商圈：${plan.hubName}｜$costPart｜$commutePart$extraSuffix")
    }
    append("大家在群里回复 1 / 2 / 3，我来确定方案发海报！")
}
