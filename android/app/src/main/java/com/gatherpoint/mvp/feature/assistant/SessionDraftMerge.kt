package com.gatherpoint.mvp.feature.assistant

import com.gatherpoint.mvp.core.network.ParticipantItem
import com.gatherpoint.mvp.core.network.ParticipantPatchRequest
import com.gatherpoint.mvp.core.network.ParticipantSource
import com.gatherpoint.mvp.core.network.ParticipantUpsertRequest
import java.util.Locale

enum class DraftUpdateMergeMode {
    SMART_MERGE,
    REPLACE_NON_WEB,
}

data class DraftParticipantPatchOp(
    val participantId: String,
    val originalNickname: String,
    val request: ParticipantPatchRequest,
    val matchedAsOrganizer: Boolean = false,
)

data class DraftParticipantMergePlan(
    val mode: DraftUpdateMergeMode,
    val toDelete: List<ParticipantItem>,
    val toPatch: List<DraftParticipantPatchOp>,
    val toAdd: List<ParticipantUpsertRequest>,
    val protectedWebFormNicknames: List<String>,
    val overflowCount: Int,
    val projectedTotalCount: Int,
    val preservedOrganizerNickname: String?,
) {
    val hasOverflow: Boolean get() = overflowCount > 0
}

private const val ORGANIZER_SELF_ALIAS = "我"
private const val DEFAULT_ORGANIZER_ALIAS = "团长"

private fun String.normalizeNickKey(): String = trim().lowercase(Locale.ROOT)

/**
 * Pure JVM planner for updating a session's participant list from an AI draft card.
 *
 * Hard invariants:
 * - `WEB_FORM` rows are NEVER overwritten or deleted (protects H5 `idempotency_key` & 8/8 self-edit).
 * - Incoming `"我"` (or matching `myNickname`) maps onto the existing organizer row rather than
 *   creating a duplicate self entry.
 * - Never exceeds [maxParticipants] (8); callers must abort before mutating if [DraftParticipantMergePlan.hasOverflow].
 */
fun planDraftParticipantUpdate(
    existing: List<ParticipantItem>,
    incoming: List<ParticipantUpsertRequest>,
    myNickname: String?,
    mode: DraftUpdateMergeMode,
    maxParticipants: Int = 8,
): DraftParticipantMergePlan {
    val cleanMyNickname = myNickname?.trim()?.takeIf { it.isNotEmpty() }
    val myNickKey = cleanMyNickname?.normalizeNickKey()
    val defaultOrgKey = DEFAULT_ORGANIZER_ALIAS.normalizeNickKey()

    // Locate the organizer's existing row (prefer explicit myNickname, fallback to "团长").
    val existingOrganizer = existing.firstOrNull { row ->
        myNickKey != null && row.nickname.normalizeNickKey() == myNickKey
    } ?: existing.firstOrNull { row ->
        row.nickname.normalizeNickKey() == defaultOrgKey
    }

    val claimedExistingIds = mutableSetOf<String>()
    val seenIncomingKeys = mutableSetOf<String>()
    val toPatch = mutableListOf<DraftParticipantPatchOp>()
    val toAdd = mutableListOf<ParticipantUpsertRequest>()
    val protectedWebForm = linkedSetOf<String>()
    var preservedOrganizerNickname: String? = null

    for (rawIncoming in incoming) {
        val trimmedName = rawIncoming.nickname.trim().ifBlank { "朋友" }
        val incomingKey = trimmedName.normalizeNickKey()
        val isSelfToken = incomingKey == ORGANIZER_SELF_ALIAS.normalizeNickKey() ||
            (myNickKey != null && incomingKey == myNickKey)

        val matchedRow = when {
            isSelfToken && existingOrganizer != null && existingOrganizer.id !in claimedExistingIds -> {
                existingOrganizer
            }
            else -> existing.firstOrNull { row ->
                row.id !in claimedExistingIds && row.nickname.normalizeNickKey() == incomingKey
            }
        }

        if (matchedRow != null) {
            claimedExistingIds.add(matchedRow.id)
            seenIncomingKeys.add(matchedRow.nickname.normalizeNickKey())
            seenIncomingKeys.add(incomingKey)
            if (isSelfToken && matchedRow.id == existingOrganizer?.id) {
                preservedOrganizerNickname = matchedRow.nickname
            }

            if (matchedRow.source == ParticipantSource.WEB_FORM) {
                protectedWebForm.add(matchedRow.nickname)
                continue
            }

            val resolvedNickname = if (isSelfToken && matchedRow.id == existingOrganizer?.id) {
                // Keep organizer's stored display name ("团长" / custom name) intact instead of "我".
                matchedRow.nickname
            } else {
                trimmedName
            }
            toPatch.add(
                DraftParticipantPatchOp(
                    participantId = matchedRow.id,
                    originalNickname = matchedRow.nickname,
                    matchedAsOrganizer = isSelfToken && matchedRow.id == existingOrganizer?.id,
                    request = ParticipantPatchRequest(
                        nickname = resolvedNickname,
                        originName = rawIncoming.originName,
                        originGcj02Lat = rawIncoming.originGcj02Lat,
                        originGcj02Lng = rawIncoming.originGcj02Lng,
                        travelMode = rawIncoming.travelMode,
                        budgetMax = rawIncoming.budgetMax,
                        hardAvoidTags = rawIncoming.hardAvoidTags,
                        preferCategories = rawIncoming.preferCategories,
                        isActive = true,
                    ),
                ),
            )
        } else {
            val dedupKey = if (isSelfToken && cleanMyNickname != null) {
                myNickKey!!
            } else {
                incomingKey
            }
            if (!seenIncomingKeys.add(dedupKey)) {
                continue
            }
            val addNickname = if (isSelfToken && cleanMyNickname != null && trimmedName == ORGANIZER_SELF_ALIAS) {
                cleanMyNickname
            } else {
                trimmedName
            }
            toAdd.add(rawIncoming.copy(nickname = addNickname))
        }
    }

    val toDelete = if (mode == DraftUpdateMergeMode.REPLACE_NON_WEB) {
        existing.filter { row ->
            row.id !in claimedExistingIds && row.source != ParticipantSource.WEB_FORM
        }
    } else {
        emptyList()
    }

    // In REPLACE_NON_WEB, record every retained WEB_FORM companion so the toast explains why they stayed.
    if (mode == DraftUpdateMergeMode.REPLACE_NON_WEB) {
        existing.forEach { row ->
            if (row.source == ParticipantSource.WEB_FORM) {
                protectedWebForm.add(row.nickname)
            }
        }
    }

    // If the organizer row survived (was neither deleted nor already recorded), preserve its nickname.
    if (preservedOrganizerNickname == null && existingOrganizer != null) {
        val wasDeleted = toDelete.any { it.id == existingOrganizer.id }
        if (!wasDeleted) {
            preservedOrganizerNickname = existingOrganizer.nickname
        }
    }

    val retainedExistingCount = existing.size - toDelete.size
    val projectedTotalCount = retainedExistingCount + toAdd.size
    val overflowCount = (projectedTotalCount - maxParticipants).coerceAtLeast(0)

    return DraftParticipantMergePlan(
        mode = mode,
        toDelete = toDelete,
        toPatch = toPatch,
        toAdd = toAdd,
        protectedWebFormNicknames = protectedWebForm.toList(),
        overflowCount = overflowCount,
        projectedTotalCount = projectedTotalCount,
        preservedOrganizerNickname = preservedOrganizerNickname,
    )
}

internal fun formatDraftMergeResultToast(
    plan: DraftParticipantMergePlan,
    skippedCount: Int,
): String {
    val parts = buildList {
        if (plan.toPatch.isNotEmpty()) add("更新 ${plan.toPatch.size} 人")
        if (plan.toAdd.isNotEmpty()) add("新增 ${plan.toAdd.size} 人")
        if (plan.toDelete.isNotEmpty()) add("移除 ${plan.toDelete.size} 人")
        if (plan.protectedWebFormNicknames.isNotEmpty()) {
            add("已保留填表同伴 ${plan.protectedWebFormNicknames.size} 人")
        }
        if (skippedCount > 0) add("跳过 ${skippedCount} 位待补定位")
    }
    return if (parts.isEmpty()) {
        "已更新聚会信息"
    } else {
        "已更新聚会（${parts.joinToString("，")}）"
    }
}
