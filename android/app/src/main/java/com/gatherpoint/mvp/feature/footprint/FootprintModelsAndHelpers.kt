package com.gatherpoint.mvp.feature.footprint

import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.database.PartyFootprintEntity
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.HardAvoidTag
import com.gatherpoint.mvp.core.network.ParticipantSource
import com.gatherpoint.mvp.core.network.ParticipantUpsertRequest
import com.gatherpoint.mvp.core.network.TravelMode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.util.Locale
import java.util.UUID

/**
 * Local-only squad member profile stored inside `SquadProfileEntity.membersJson`.
 * Never hardcode city fallback coordinates here; null means the member has not confirmed a real landmark yet.
 */
@Serializable
data class SquadMemberProfile(
    @SerialName("nickname") val nickname: String,
    @SerialName("origin_name") val originName: String = "",
    @SerialName("origin_lat") val originLat: Double? = null,
    @SerialName("origin_lng") val originLng: Double? = null,
    @SerialName("origin_city") val originCity: String? = null,
    @SerialName("travel_mode") val travelMode: String = "TRANSIT",
    @SerialName("budget_max") val budgetMax: Int = 120,
    @SerialName("hard_avoids") val hardAvoids: List<String> = emptyList(),
    @SerialName("is_active") val isActive: Boolean = true,
)

const val VERDICT_WHITELIST = "WHITELIST"
const val VERDICT_WISHLIST = "WISHLIST"
const val VERDICT_BLACKLIST = "BLACKLIST"

data class MerchantListSummary(
    val whitelistCount: Int,
    val wishlistCount: Int,
    val blacklistCount: Int,
)

internal val HardAvoidOptions: List<Pair<String, String>> = listOf(
    "NO_SPICY" to "不吃辣",
    "NO_SEAFOOD" to "不吃海鲜",
    "HALAL" to "清真",
    "NO_BEEF_LAMB" to "不吃牛羊",
    "VEGETARIAN" to "素食",
    "NO_ALCOHOL" to "不喝酒",
)

internal val TravelModeOptions: List<Pair<String, String>> = listOf(
    "TRANSIT" to "地铁公交",
    "TAXI" to "打车",
    "DRIVING" to "自驾",
    "WALKING" to "步行",
)

fun summarizeMerchantPreferences(items: List<MerchantPreferenceEntity>): MerchantListSummary {
    var whitelistCount = 0
    var wishlistCount = 0
    var blacklistCount = 0
    items.forEach { item ->
        when (item.verdict.trim().uppercase(Locale.US)) {
            VERDICT_WHITELIST -> whitelistCount++
            VERDICT_WISHLIST -> wishlistCount++
            VERDICT_BLACKLIST -> blacklistCount++
        }
    }
    return MerchantListSummary(
        whitelistCount = whitelistCount,
        wishlistCount = wishlistCount,
        blacklistCount = blacklistCount,
    )
}

fun validateManualFootprintDraft(
    title: String,
    venueName: String,
    lat: Double?,
    lng: Double?,
): String? {
    if (title.trim().isEmpty()) {
        return "请填写聚会名称"
    }
    if (venueName.trim().isEmpty() || !isValidCoordinatePair(lat, lng)) {
        return "请先通过搜索门店或地图选点确认真实地点与坐标"
    }
    return null
}

fun buildManualFootprintEntity(
    title: String,
    city: String,
    venuePoiId: String?,
    venueName: String,
    hubName: String?,
    lat: Double,
    lng: Double,
    visitedAtIso: String,
    participants: List<String> = emptyList(),
    actualCostPerPerson: Double? = null,
    photoUris: List<String> = emptyList(),
    ratingLevel: String? = null,
    summaryNote: String? = null,
    nowIso: String = visitedAtIso,
    uniqueSuffix: String = UUID.randomUUID().toString().replace("-", "").take(12),
): PartyFootprintEntity {
    val validationError = validateManualFootprintDraft(
        title = title,
        venueName = venueName,
        lat = lat,
        lng = lng,
    )
    require(validationError == null) { validationError ?: "手动足迹参数无效" }

    val cleanSuffix = uniqueSuffix.trim()
        .removePrefix("manual_")
        .ifBlank { UUID.randomUUID().toString().replace("-", "").take(12) }
    val sessionId = "manual_$cleanSuffix"
    val cleanVenueName = venueName.trim()
    val cleanHubName = hubName?.trim()?.takeIf { it.isNotEmpty() } ?: cleanVenueName
    val cleanPoiId = venuePoiId?.trim()?.takeIf { it.isNotEmpty() } ?: "manual_poi_$cleanSuffix"
    val cleanParticipants = participants.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val cleanPhotos = photoUris.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val cleanNote = summaryNote?.trim()?.takeIf { it.isNotEmpty() }

    val summaryMap = buildMap<String, String> {
        put("hub_name", cleanHubName)
        put("dining_name", cleanVenueName)
        if (cleanNote != null) {
            put("highlight", cleanNote)
        }
    }

    return PartyFootprintEntity(
        footprintId = "fp_$sessionId",
        sessionId = sessionId,
        title = title.trim(),
        city = city.trim(),
        visitedAt = visitedAtIso.trim().ifBlank { nowIso },
        hubName = cleanHubName,
        diningPoiId = cleanPoiId,
        diningPoiName = cleanVenueName,
        diningGcj02Lat = lat,
        diningGcj02Lng = lng,
        afterPoiId = null,
        afterPoiName = null,
        planSummaryJson = GatherPointJson.encodeToString(summaryMap),
        participantsJson = GatherPointJson.encodeToString(cleanParticipants),
        attendedMembersJson = GatherPointJson.encodeToString(cleanParticipants),
        budgetPerPerson = null,
        actualCostPerPerson = actualCostPerPerson?.takeIf { it.isFinite() && it >= 0.0 },
        photoUrisJson = GatherPointJson.encodeToString(cleanPhotos),
        ratingLevel = ratingLevel?.trim()?.takeIf { it.isNotEmpty() },
        summaryNote = cleanNote,
        createdAt = nowIso,
    )
}

fun isValidCoordinatePair(lat: Double?, lng: Double?): Boolean {
    if (lat == null || lng == null) return false
    if (!lat.isFinite() || !lng.isFinite()) return false
    if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return false
    if (lat == 0.0 && lng == 0.0) return false
    return true
}

fun validateSquadMemberDraft(
    nickname: String,
    originName: String,
    originLat: Double?,
    originLng: Double?,
): String? {
    if (nickname.trim().isEmpty()) {
        return "请先填写成员昵称"
    }
    if (originName.trim().isEmpty() || !isValidCoordinatePair(originLat, originLng)) {
        return "请先通过搜索地标或地图选点确认出发地位置"
    }
    return null
}

fun buildSquadBatchParticipants(
    members: List<SquadMemberProfile>,
): Result<List<ParticipantUpsertRequest>> {
    val activeMembers = members.filter { it.isActive }
    if (activeMembers.isEmpty()) {
        return Result.failure(IllegalStateException("请先勾选至少 1 位参与成员"))
    }
    val missingCoordMember = activeMembers.firstOrNull { !isValidCoordinatePair(it.originLat, it.originLng) }
    if (missingCoordMember != null) {
        return Result.failure(
            IllegalStateException("成员「${missingCoordMember.nickname}」缺少真实坐标，请先编辑搭子确认出发地"),
        )
    }
    val participants = activeMembers.map { member ->
        val mode = runCatching {
            TravelMode.valueOf(member.travelMode)
        }.getOrDefault(TravelMode.TRANSIT)
        val avoids = member.hardAvoids.mapNotNull { raw ->
            runCatching { HardAvoidTag.valueOf(raw) }.getOrNull()
        }
        ParticipantUpsertRequest(
            nickname = member.nickname.trim(),
            originName = member.originName.trim().ifBlank { "已确认地点" },
            originGcj02Lat = requireNotNull(member.originLat),
            originGcj02Lng = requireNotNull(member.originLng),
            travelMode = mode,
            budgetMax = member.budgetMax,
            hardAvoidTags = avoids,
            isActive = true,
            source = ParticipantSource.MANUAL,
        )
    }
    return Result.success(participants)
}

fun resolveSquadSessionCity(
    members: List<SquadMemberProfile>,
    fallbackCity: String,
): String {
    val majorityCity = members
        .asSequence()
        .filter { it.isActive }
        .mapNotNull { it.originCity?.trim()?.takeIf(String::isNotEmpty) }
        .groupingBy { it }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key
    return majorityCity ?: fallbackCity.trim().ifBlank { "杭州市" }
}

internal fun decodeSquadMembers(raw: String): List<SquadMemberProfile> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        GatherPointJson.decodeFromString<List<SquadMemberProfile>>(raw)
    }.recoverCatching {
        GatherPointJson.decodeFromString<List<String>>(raw).map { name ->
            SquadMemberProfile(nickname = name)
        }
    }.getOrDefault(emptyList())
}

internal fun encodeSquadMembers(members: List<SquadMemberProfile>): String {
    return GatherPointJson.encodeToString(members)
}

internal fun decodeStringList(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        GatherPointJson.decodeFromString<List<String>>(raw)
    }.getOrDefault(emptyList())
}

internal fun decodeStringMap(raw: String): Map<String, String> {
    if (raw.isBlank()) return emptyMap()
    return runCatching {
        GatherPointJson.decodeFromString<Map<String, String>>(raw)
    }.getOrDefault(emptyMap())
}
