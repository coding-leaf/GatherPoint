package com.gatherpoint.mvp.feature.party

import com.gatherpoint.mvp.core.network.CheckinItem
import com.gatherpoint.mvp.core.network.CheckinStatus
import com.gatherpoint.mvp.core.network.SessionMode
import com.gatherpoint.mvp.core.network.TimeSlot
import java.time.Instant
import java.time.OffsetDateTime

const val MIN_PARTICIPANTS_FOR_PLANNING = 3

data class PartyQuickTemplate(
    val id: String,
    val badge: String,
    val title: String,
    val subtitle: String,
    val timeSlot: TimeSlot,
    val mode: SessionMode,
    val presetTimeIndex: Int,
)

val PARTY_QUICK_TEMPLATES: List<PartyQuickTemplate> = listOf(
    PartyQuickTemplate(
        id = "friday_after_work",
        badge = "周五下班",
        title = "周五下班小聚",
        subtitle = "晚餐 · 正餐+室内续摊",
        timeSlot = TimeSlot.DINNER,
        mode = SessionMode.COMBO,
        presetTimeIndex = 0,
    ),
    PartyQuickTemplate(
        id = "rainy_indoor",
        badge = "雨天室内",
        title = "周末室内桌游局",
        subtitle = "下午茶/晚餐 · 正餐+室内续摊",
        timeSlot = TimeSlot.AFTERNOON_TEA,
        mode = SessionMode.COMBO,
        presetTimeIndex = 2,
    ),
    PartyQuickTemplate(
        id = "budget_dorm",
        badge = "平价实惠",
        title = "老友平价聚餐",
        subtitle = "晚餐 · 只吃正餐",
        timeSlot = TimeSlot.DINNER,
        mode = SessionMode.DINING_ONLY,
        presetTimeIndex = 0,
    ),
    PartyQuickTemplate(
        id = "late_night_snack",
        badge = "深夜宵夜",
        title = "深夜宵夜小酌",
        subtitle = "夜宵 · 只吃正餐",
        timeSlot = TimeSlot.LATE_NIGHT,
        mode = SessionMode.DINING_ONLY,
        presetTimeIndex = 0,
    ),
)

fun buildWeChatInviteCopy(
    title: String,
    city: String,
    formattedTime: String,
    joinedCount: Int,
    joinUrl: String,
): String {
    val cleanTitle = title.trim().ifBlank { "朋友小聚" }
    val cleanCity = city.trim()
    val cleanTime = formattedTime.trim().ifBlank { "时间待定" }
    val safeCount = joinedCount.coerceAtLeast(0)
    val timeLine = if (cleanCity.isNotBlank()) "$cleanCity · $cleanTime" else cleanTime
    val countLine = if (safeCount > 0) {
        "目前已有 $safeCount 人填好，就差你的出发地、预算和忌口～"
    } else {
        "大家快来填一下出发地、预算和忌口（目前 0 人）～"
    }
    return buildString {
        appendLine("「$cleanTitle」约饭啦")
        appendLine("时间：$timeLine")
        appendLine(countLine)
        appendLine("点下面链接 10 秒免装填表，不用下软件：")
        appendLine(joinUrl.trim())
        append("（若微信打不开，复制链接到手机浏览器打开即可）")
    }
}

fun canStartPlanGeneration(activeCount: Int): Boolean =
    activeCount >= MIN_PARTICIPANTS_FOR_PLANNING

fun startPlanButtonLabel(activeCount: Int, isGenerating: Boolean): String {
    if (isGenerating) return "正在计算公平方案…"
    val safeCount = activeCount.coerceAtLeast(0)
    return if (safeCount < MIN_PARTICIPANTS_FOR_PLANNING) {
        val missing = MIN_PARTICIPANTS_FOR_PLANNING - safeCount
        "还差 $missing 位同伴才能算公平方案（当前 $safeCount/$MIN_PARTICIPANTS_FOR_PLANNING）"
    } else {
        "开始算公平方案（${safeCount}人）"
    }
}

fun resolveSyncedCheckinStatus(
    checkins: List<CheckinItem>,
    preferredNickname: String,
    fallback: CheckinStatus,
): CheckinStatus {
    val target = preferredNickname.trim()
    if (target.isEmpty() || checkins.isEmpty()) return fallback

    val matches = checkins.withIndex().filter { (_, item) ->
        item.nickname.trim().equals(target, ignoreCase = true)
    }
    if (matches.isEmpty()) return fallback

    val latest = matches.maxWithOrNull(
        compareBy<IndexedValue<CheckinItem>>(
            { parseCheckinEpochMillis(it.value.updatedAt) ?: Long.MIN_VALUE },
            { it.index },
        ),
    ) ?: return fallback
    return latest.value.status
}

private fun parseCheckinEpochMillis(raw: String): Long? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    return runCatching { OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { Instant.parse(trimmed).toEpochMilli() }.getOrNull()
}
