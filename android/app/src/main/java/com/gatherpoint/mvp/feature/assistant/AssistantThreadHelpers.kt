package com.gatherpoint.mvp.feature.assistant

import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.network.AiSessionDraftCard
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.ParticipantDraft
import com.gatherpoint.mvp.core.ui.isValidGcj02Coord
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

const val MAX_THREAD_HISTORY_ENTRIES = 10

@Serializable
data class AssistantThreadRecord(
    val threadId: String,
    val title: String,
    val city: String = "",
    val updatedAt: String = "",
)

/**
 * Moves [record] to the front of [existing], deduplicating by `threadId`, preserving an
 * existing non-blank title when the incoming title is blank, and capping at [maxEntries].
 */
fun upsertThreadHistoryIndex(
    existing: List<AssistantThreadRecord>,
    record: AssistantThreadRecord,
    maxEntries: Int = MAX_THREAD_HISTORY_ENTRIES,
): List<AssistantThreadRecord> {
    val cleanId = record.threadId.trim()
    if (cleanId.isEmpty() || maxEntries <= 0) return existing.take(maxEntries.coerceAtLeast(0))

    val previous = existing.firstOrNull { it.threadId == cleanId }
    val resolvedTitle = record.title.trim()
        .ifBlank { previous?.title?.trim().orEmpty() }
        .ifBlank { "新对话" }
        .take(24)
    val resolvedCity = record.city.trim().ifBlank { previous?.city?.trim().orEmpty() }
    val resolvedUpdatedAt = record.updatedAt.trim().ifBlank { previous?.updatedAt?.trim().orEmpty() }

    val merged = AssistantThreadRecord(
        threadId = cleanId,
        title = resolvedTitle,
        city = resolvedCity,
        updatedAt = resolvedUpdatedAt,
    )
    return (listOf(merged) + existing.filterNot { it.threadId == cleanId })
        .take(maxEntries)
}

/**
 * Removes the entry with [threadId] from [existing] while preserving order.
 */
fun removeThreadFromIndex(
    existing: List<AssistantThreadRecord>,
    threadId: String,
): List<AssistantThreadRecord> = existing.filterNot { it.threadId == threadId }

fun encodeThreadHistoryIndex(records: List<AssistantThreadRecord>): String {
    val sanitized = records
        .filter { it.threadId.isNotBlank() }
        .distinctBy { it.threadId }
        .take(MAX_THREAD_HISTORY_ENTRIES)
    return GatherPointJson.encodeToString(sanitized)
}

fun decodeThreadHistoryIndex(raw: String?): List<AssistantThreadRecord> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        GatherPointJson.decodeFromString<List<AssistantThreadRecord>>(raw)
            .filter { it.threadId.isNotBlank() }
            .distinctBy { it.threadId }
            .take(MAX_THREAD_HISTORY_ENTRIES)
    }.getOrDefault(emptyList())
}

/**
 * Returns real GCJ-02 `(lat, lng)` ONLY when [lastKnownLocation] has valid finite non-zero
 * coordinates AND its city matches [targetCity] (after `ensureCitySuffix` normalization).
 */
fun resolveChatGpsForCity(
    targetCity: String,
    lastKnownLocation: GeoCandidate?,
): Pair<Double, Double>? {
    if (lastKnownLocation == null) return null
    val cleanTarget = targetCity.trim().takeIf { it.isNotEmpty() }
        ?.let(LocationHelper::ensureCitySuffix)
        ?: return null
    val cleanLocCity = lastKnownLocation.district.trim().takeIf { it.isNotEmpty() }
        ?.let(LocationHelper::ensureCitySuffix)
        ?: return null
    if (cleanTarget != cleanLocCity) return null
    if (!isValidGcj02Coord(lastKnownLocation.gcj02Lat, lastKnownLocation.gcj02Lng)) return null
    return lastKnownLocation.gcj02Lat to lastKnownLocation.gcj02Lng
}

internal fun hasValidOriginCoords(participant: ParticipantDraft): Boolean =
    isValidGcj02Coord(participant.originGcj02Lat, participant.originGcj02Lng)

internal fun isUpdateDraft(draft: AiSessionDraftCard): Boolean =
    draft.actionType.equals("UPDATE_SESSION", ignoreCase = true)

internal fun draftActionButtonLabel(draft: AiSessionDraftCard, isSubmitting: Boolean): String = when {
    isUpdateDraft(draft) && isSubmitting -> "正在更新聚会…"
    isUpdateDraft(draft) -> "确认更新聚会"
    isSubmitting -> "正在发起聚会…"
    else -> "确认发起聚会"
}

internal fun formatDraftPromptTitle(rawPrompt: String): String {
    val cleaned = rawPrompt.replace('\n', ' ').trim()
    return if (cleaned.length <= 20) cleaned else cleaned.take(20) + "…"
}

internal fun formatDraftConfirmedToast(
    isUpdate: Boolean,
    addedCount: Int,
    skippedCount: Int,
): String {
    val base = if (isUpdate) "已更新聚会" else "已创建聚会"
    return when {
        skippedCount > 0 && addedCount > 0 -> "$base（带入 $addedCount 人，$skippedCount 人暂未带入）"
        skippedCount > 0 -> "$base（$skippedCount 人暂未带入，可在聚点页补充）"
        addedCount > 0 -> "${base}并带入 $addedCount 人"
        else -> "${base}并打开聚会详情"
    }
}
