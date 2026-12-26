package com.gatherpoint.mvp.core.work

import com.gatherpoint.mvp.core.database.ConfirmedPlanSnapshotEntity
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.network.PublicMemberCommute
import com.gatherpoint.mvp.core.network.SessionStatus
import com.gatherpoint.mvp.core.network.TravelMode
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val DEFAULT_BUFFER_MINUTES = 10
private const val FALLBACK_LEAD_MINUTES = 35L
private const val MIN_DYNAMIC_LEAD_MINUTES = 15
private const val MAX_DYNAMIC_LEAD_MINUTES = 180
private const val MAX_PAST_ACTIVE_WINDOW_MS = 12L * 60L * 60L * 1000L

private val clockFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

data class MemberDepartureItem(
    val nickname: String,
    val travelModeLabel: String,
    val durationMinutes: Int,
    val departAtLabel: String,
    val isMe: Boolean,
    val isEarliest: Boolean,
)

data class StaggeredDeparturePlan(
    val targetTimeLabel: String,
    val bufferMinutes: Int,
    val items: List<MemberDepartureItem>,
    val myDeparture: MemberDepartureItem?,
    val mySuggestedLeadMinutes: Long,
    val summaryCopyText: String,
)

data class ActiveUpcomingParty(
    val session: LocalSessionEntity,
    val snapshot: ConfirmedPlanSnapshotEntity,
)

enum class ShortcutTargetTab {
    TRAVEL,
    PARTY,
    MENU_SCANNER,
    DECISION_WHEEL,
}

data class ShortcutRoute(
    val target: ShortcutTargetTab,
    val sessionId: String? = null,
)

/**
 * Pure JVM parser for App Shortcuts and desktop widget launch extras.
 */
fun parseShortcutTarget(
    rawTarget: String?,
    sessionId: String? = null,
): ShortcutRoute? {
    val cleanSessionId = sessionId?.trim()?.takeIf { it.isNotEmpty() }
    return when (rawTarget?.trim()?.lowercase()) {
        "travel" -> ShortcutRoute(ShortcutTargetTab.TRAVEL, null)
        "party" -> ShortcutRoute(ShortcutTargetTab.PARTY, cleanSessionId)
        "menu_scanner" -> ShortcutRoute(ShortcutTargetTab.MENU_SCANNER, cleanSessionId)
        "decision_wheel" -> ShortcutRoute(ShortcutTargetTab.DECISION_WHEEL, cleanSessionId)
        else -> null
    }
}

/**
 * Computes each participant's suggested absolute departure time (`targetTime - (duration + buffer)`)
 * sorted earliest departure first, plus a personalized reminder lead time for the bound user.
 */
fun computeStaggeredDeparturePlan(
    targetTimeIso: String,
    commutes: List<PublicMemberCommute>,
    myNickname: String?,
    title: String = "",
    diningName: String = "",
    bufferMinutes: Int = DEFAULT_BUFFER_MINUTES,
    zoneId: ZoneId = ZoneId.systemDefault(),
): StaggeredDeparturePlan? {
    val targetMillis = parseIsoEpochMillis(targetTimeIso) ?: return null
    val safeBuffer = bufferMinutes.coerceIn(0, 45)
    val targetClock = Instant.ofEpochMilli(targetMillis).atZone(zoneId).format(clockFormatter)

    val cleanedMyName = myNickname?.trim()?.takeIf { it.isNotEmpty() }
    val sorted = commutes
        .filter { it.nickname.isNotBlank() && it.durationMinutes > 0 }
        .sortedWith(
            compareByDescending<PublicMemberCommute> { it.durationMinutes }
                .thenBy { it.nickname },
        )

    if (sorted.isEmpty()) {
        val fallbackDepart = Instant.ofEpochMilli(targetMillis - FALLBACK_LEAD_MINUTES * 60_000L)
            .atZone(zoneId)
            .format(clockFormatter)
        val header = listOf(title.trim(), diningName.trim()).filter { it.isNotEmpty() }.joinToString(" · ")
        val copy = buildString {
            if (header.isNotEmpty()) appendLine("【聚点出发提醒】$header")
            append("约定 $targetClock 碰头，建议最晚 $fallbackDepart 出发。")
        }
        return StaggeredDeparturePlan(
            targetTimeLabel = targetClock,
            bufferMinutes = safeBuffer,
            items = emptyList(),
            myDeparture = null,
            mySuggestedLeadMinutes = FALLBACK_LEAD_MINUTES,
            summaryCopyText = copy,
        )
    }

    val maxDuration = sorted.first().durationMinutes
    val items = sorted.map { commute ->
        val totalLeadMin = commute.durationMinutes + safeBuffer
        val departMillis = targetMillis - totalLeadMin * 60_000L
        val departClock = Instant.ofEpochMilli(departMillis).atZone(zoneId).format(clockFormatter)
        val trimmedName = commute.nickname.trim()
        MemberDepartureItem(
            nickname = trimmedName,
            travelModeLabel = departureTravelModeLabel(commute.travelMode),
            durationMinutes = commute.durationMinutes,
            departAtLabel = departClock,
            isMe = cleanedMyName != null && trimmedName == cleanedMyName,
            isEarliest = commute.durationMinutes == maxDuration,
        )
    }

    val myItem = items.firstOrNull { it.isMe }
    val myLeadMinutes = if (myItem != null) {
        (myItem.durationMinutes + safeBuffer)
            .coerceIn(MIN_DYNAMIC_LEAD_MINUTES, MAX_DYNAMIC_LEAD_MINUTES)
            .toLong()
    } else {
        FALLBACK_LEAD_MINUTES
    }

    val copyText = buildString {
        val heading = listOf(title.trim(), diningName.trim()).filter { it.isNotEmpty() }.joinToString(" · ")
        if (heading.isNotEmpty()) {
            appendLine("【错峰出发时刻表】$heading")
        } else {
            appendLine("【错峰出发时刻表】")
        }
        appendLine("约定 $targetClock 汇合（已预留 ${safeBuffer} 分钟缓冲）：")
        items.forEach { item ->
            val tag = if (item.isEarliest) "（路程最远）" else ""
            appendLine("• ${item.departAtLabel} 前出发｜${item.nickname}（${item.travelModeLabel}约 ${item.durationMinutes} 分钟）$tag")
        }
        append("大家按各自时间错峰出门，刚好准点碰头～")
    }

    return StaggeredDeparturePlan(
        targetTimeLabel = targetClock,
        bufferMinutes = safeBuffer,
        items = items,
        myDeparture = myItem,
        mySuggestedLeadMinutes = myLeadMinutes,
        summaryCopyText = copyText,
    )
}

/**
 * Selects the best active `CONFIRMED` party session with a local snapshot for the Travel banner
 * and desktop widget. Completed sessions or sessions > 12h past target time are excluded.
 */
fun resolveActiveUpcomingParty(
    sessions: List<LocalSessionEntity>,
    snapshots: List<ConfirmedPlanSnapshotEntity>,
    nowMillis: Long = System.currentTimeMillis(),
): ActiveUpcomingParty? {
    val snapshotsById = snapshots.associateBy { it.sessionId }
    val candidates = sessions.mapNotNull { session ->
        if (session.status != SessionStatus.CONFIRMED.name) return@mapNotNull null
        val snapshot = snapshotsById[session.sessionId] ?: return@mapNotNull null
        val targetMillis = parseIsoEpochMillis(snapshot.targetTime)
            ?: parseIsoEpochMillis(session.targetTime)
        if (targetMillis != null && nowMillis - targetMillis > MAX_PAST_ACTIVE_WINDOW_MS) {
            return@mapNotNull null
        }
        Triple(session, snapshot, targetMillis ?: Long.MAX_VALUE)
    }

    if (candidates.isEmpty()) return null

    // Prefer the nearest upcoming (or recently started) confirmed party.
    val chosen = candidates.minByOrNull { (_, _, targetMillis) ->
        if (targetMillis >= nowMillis) {
            targetMillis - nowMillis
        } else {
            // Recently started within 12h stays valid, ranked just after imminent future parties
            (nowMillis - targetMillis) + 24L * 60L * 60L * 1000L
        }
    } ?: return null

    return ActiveUpcomingParty(session = chosen.first, snapshot = chosen.second)
}

/**
 * Formats an absolute departure clock label (`HH:mm`) from a target ISO timestamp and lead minutes.
 */
fun formatSuggestedDepartClock(
    targetTimeIso: String,
    leadMinutes: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String? {
    val targetMillis = parseIsoEpochMillis(targetTimeIso) ?: return null
    val departMillis = targetMillis - leadMinutes.coerceAtLeast(0L) * 60_000L
    return Instant.ofEpochMilli(departMillis).atZone(zoneId).format(clockFormatter)
}

fun formatClockLabel(
    isoTimestamp: String,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String? {
    val millis = parseIsoEpochMillis(isoTimestamp) ?: return null
    return Instant.ofEpochMilli(millis).atZone(zoneId).format(clockFormatter)
}

private fun parseIsoEpochMillis(raw: String): Long? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    return runCatching {
        OffsetDateTime.parse(trimmed).toInstant().toEpochMilli()
    }.recoverCatching {
        Instant.parse(trimmed).toEpochMilli()
    }.getOrNull()
}

private fun departureTravelModeLabel(mode: TravelMode): String = when (mode) {
    TravelMode.TRANSIT -> "地铁公交"
    TravelMode.TAXI -> "打车"
    TravelMode.DRIVING -> "自驾"
    TravelMode.WALKING -> "步行"
}
