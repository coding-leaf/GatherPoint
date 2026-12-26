package com.gatherpoint.mvp.core.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gatherpoint.mvp.core.ui.NativeHelpers
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

private const val ESCORT_LOG_TAG = "GatherPointEscort"
private const val DEFAULT_LEAD_MINUTES = 35L
private const val ACTION_ON_THE_WAY = "ON_THE_WAY"
private const val DEFAULT_ESCORT_NICKNAME = "团长"

private val reminderTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

data class EscortReminderSchedule(
    val delayMillis: Long,
    val fireImmediately: Boolean,
    val scheduledLabel: String,
)

data class EscortActionPayload(
    val action: String,
    val sessionId: String?,
)

/**
 * Pure JVM helper computing when an escort departure reminder should fire.
 *
 * Parses timezone-aware ISO-8601 timestamps. When `targetMillis - leadMinutes` is still in
 * the future relative to [nowMillis], returns the exact delay and a localized `"预计 HH:mm 提醒"`
 * label; otherwise (inside lead window, already past, or unparseable) degrades to immediate fire.
 */
fun computeEscortReminderDelay(
    targetTimeIso: String,
    nowMillis: Long,
    leadMinutes: Long = DEFAULT_LEAD_MINUTES,
): EscortReminderSchedule {
    val targetMillis = parseIsoWithZoneToEpochMillis(targetTimeIso)
        ?: return EscortReminderSchedule(
            delayMillis = 0L,
            fireImmediately = true,
            scheduledLabel = "立即提醒",
        )

    val safeLeadMillis = leadMinutes.coerceAtLeast(0L) * 60_000L
    val reminderMillis = targetMillis - safeLeadMillis
    val delayMillis = reminderMillis - nowMillis

    return if (delayMillis > 0L) {
        val labelTime = Instant.ofEpochMilli(reminderMillis)
            .atZone(ZoneId.systemDefault())
            .format(reminderTimeFormatter)
        EscortReminderSchedule(
            delayMillis = delayMillis,
            fireImmediately = false,
            scheduledLabel = "预计 $labelTime 提醒",
        )
    } else {
        EscortReminderSchedule(
            delayMillis = 0L,
            fireImmediately = true,
            scheduledLabel = "立即提醒",
        )
    }
}

/**
 * Pure JVM parser for notification action extras delivered to `MainActivity`.
 * Only recognizes `"ON_THE_WAY"` and normalizes blank `sessionId` values to `null`.
 */
fun parseEscortActionExtras(
    action: String?,
    sessionId: String?,
): EscortActionPayload? {
    val normalizedAction = action?.trim().orEmpty()
    if (normalizedAction != ACTION_ON_THE_WAY) return null
    val normalizedSessionId = sessionId?.trim()?.takeIf { it.isNotEmpty() }
    return EscortActionPayload(
        action = ACTION_ON_THE_WAY,
        sessionId = normalizedSessionId,
    )
}

private fun parseIsoWithZoneToEpochMillis(raw: String): Long? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    return runCatching {
        OffsetDateTime.parse(trimmed).toInstant().toEpochMilli()
    }.recoverCatching {
        Instant.parse(trimmed).toEpochMilli()
    }.getOrNull()
}

/**
 * Background worker that posts the escort reminder notification when the scheduled window arrives.
 */
class EscortReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val sessionId = inputData.getString(KEY_SESSION_ID)?.trim()?.takeIf { it.isNotEmpty() }
        val title = inputData.getString(KEY_TITLE).orEmpty()
        val subtitle = inputData.getString(KEY_SUBTITLE).orEmpty()
        val navUri = inputData.getString(KEY_NAV_URI)?.trim()?.takeIf { it.isNotEmpty() }

        val posted = NativeHelpers.showEscortReminderNotification(
            context = applicationContext,
            title = title,
            subtitle = subtitle,
            navUri = navUri,
            sessionId = sessionId,
        )
        Log.i(ESCORT_LOG_TAG, "worker_fired session=$sessionId posted=$posted")
        return Result.success()
    }

    companion object {
        const val KEY_SESSION_ID = "session_id"
        const val KEY_TITLE = "title"
        const val KEY_SUBTITLE = "subtitle"
        const val KEY_NAV_URI = "nav_uri"
    }
}

/**
 * Returns `true` only when a future WorkManager job should be enqueued.
 * Immediate reminders must NOT be enqueued as `delay=0` work because callers post them
 * synchronously, avoiding duplicate notifications.
 */
fun shouldEnqueueEscortWork(schedule: EscortReminderSchedule): Boolean {
    return !schedule.fireImmediately && schedule.delayMillis > 0L
}

/**
 * Resolves the local user's check-in nickname for a session, falling back to `"团长"` only when
 * no member identity has been bound yet.
 */
fun resolveEscortCheckinNickname(
    savedNickname: String?,
    fallback: String = DEFAULT_ESCORT_NICKNAME,
): String {
    return savedNickname?.trim()?.takeIf { it.isNotEmpty() } ?: fallback
}

/**
 * Enqueues a unique WorkManager reminder job for [sessionId] using `ExistingWorkPolicy.REPLACE`
 * when the reminder is in the future; cancels any stale queued work and skips enqueue when
 * [EscortReminderSchedule.fireImmediately] is `true` so callers can post once without double-firing.
 */
fun scheduleEscortReminder(
    context: Context,
    sessionId: String,
    title: String,
    subtitle: String,
    navUri: String?,
    targetTimeIso: String,
    nowMillis: Long = System.currentTimeMillis(),
    leadMinutes: Long = DEFAULT_LEAD_MINUTES,
): EscortReminderSchedule {
    val schedule = computeEscortReminderDelay(
        targetTimeIso = targetTimeIso,
        nowMillis = nowMillis,
        leadMinutes = leadMinutes,
    )
    val workName = "escort_reminder_$sessionId"
    val workManager = WorkManager.getInstance(context)

    if (!shouldEnqueueEscortWork(schedule)) {
        workManager.cancelUniqueWork(workName)
        Log.i(
            ESCORT_LOG_TAG,
            "scheduled_reminder session=$sessionId delayMs=0 immediate=true enqueued=false",
        )
        return schedule
    }

    val inputData = Data.Builder()
        .putString(EscortReminderWorker.KEY_SESSION_ID, sessionId)
        .putString(EscortReminderWorker.KEY_TITLE, title)
        .putString(EscortReminderWorker.KEY_SUBTITLE, subtitle)
        .putString(EscortReminderWorker.KEY_NAV_URI, navUri.orEmpty())
        .build()

    val request = OneTimeWorkRequestBuilder<EscortReminderWorker>()
        .setInitialDelay(schedule.delayMillis, TimeUnit.MILLISECONDS)
        .setInputData(inputData)
        .build()

    workManager.enqueueUniqueWork(
        workName,
        ExistingWorkPolicy.REPLACE,
        request,
    )
    Log.i(
        ESCORT_LOG_TAG,
        "scheduled_reminder session=$sessionId delayMs=${schedule.delayMillis} immediate=false enqueued=true",
    )
    return schedule
}
