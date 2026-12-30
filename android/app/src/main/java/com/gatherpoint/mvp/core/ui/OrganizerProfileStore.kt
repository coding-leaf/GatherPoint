package com.gatherpoint.mvp.core.ui

import android.content.Context
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.HardAvoidTag
import com.gatherpoint.mvp.core.network.ParticipantItem
import com.gatherpoint.mvp.core.network.ParticipantSource
import com.gatherpoint.mvp.core.network.ParticipantUpsertRequest
import com.gatherpoint.mvp.core.network.PreferCategory
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.time.OffsetDateTime

const val DEFAULT_ORGANIZER_NICKNAME = "团长"
private const val MIN_BUDGET_MAX = 10
private const val MAX_BUDGET_MAX = 5000
private const val DEFAULT_BUDGET_MAX = 150

@Serializable
data class OrganizerProfile(
    val nickname: String = DEFAULT_ORGANIZER_NICKNAME,
    val originName: String? = null,
    val originAddress: String? = null,
    val originCity: String? = null,
    val originGcj02Lat: Double? = null,
    val originGcj02Lng: Double? = null,
    val travelMode: TravelMode = TravelMode.TRANSIT,
    val budgetMax: Int = DEFAULT_BUDGET_MAX,
    val hardAvoidTags: List<HardAvoidTag> = emptyList(),
    val preferCategories: List<PreferCategory> = emptyList(),
)

fun encodeOrganizerProfile(profile: OrganizerProfile): String {
    val normalized = profile.copy(
        nickname = profile.nickname.trim().ifBlank { DEFAULT_ORGANIZER_NICKNAME },
        budgetMax = profile.budgetMax.coerceIn(MIN_BUDGET_MAX, MAX_BUDGET_MAX),
        hardAvoidTags = profile.hardAvoidTags.distinct(),
        preferCategories = profile.preferCategories.distinct(),
    )
    return GatherPointJson.encodeToString(normalized)
}

fun decodeOrganizerProfile(raw: String?): OrganizerProfile {
    if (raw.isNullOrBlank()) return OrganizerProfile()
    return runCatching {
        val decoded = GatherPointJson.decodeFromString<OrganizerProfile>(raw)
        decoded.copy(
            nickname = decoded.nickname.trim().ifBlank { DEFAULT_ORGANIZER_NICKNAME },
            budgetMax = decoded.budgetMax.coerceIn(MIN_BUDGET_MAX, MAX_BUDGET_MAX),
            hardAvoidTags = decoded.hardAvoidTags.distinct(),
            preferCategories = decoded.preferCategories.distinct(),
        )
    }.getOrDefault(OrganizerProfile())
}

class OrganizerProfileStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun loadProfile(): OrganizerProfile {
        return decodeOrganizerProfile(prefs.getString(KEY_PROFILE_JSON, null))
    }

    fun saveProfile(profile: OrganizerProfile) {
        prefs.edit().putString(KEY_PROFILE_JSON, encodeOrganizerProfile(profile)).apply()
    }

    private companion object {
        const val PREFS_NAME = "gatherpoint_organizer_profile"
        const val KEY_PROFILE_JSON = "organizer_profile_json"
    }
}

internal fun isValidGcj02Coord(lat: Double?, lng: Double?): Boolean {
    if (lat == null || lng == null) return false
    if (!lat.isFinite() || !lng.isFinite()) return false
    if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return false
    return lat != 0.0 && lng != 0.0
}

private fun cityMatchesTarget(rawCity: String?, normalizedTargetCity: String): Boolean {
    val clean = rawCity?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    return LocationHelper.ensureCitySuffix(clean) == normalizedTargetCity
}

/**
 * Resolves the organizer's origin candidate strictly inside [targetCity]:
 * 1) Real-time [lastKnownLocation] matching [targetCity]
 * 2) Saved [profile] origin matching [targetCity]
 * 3) First [pinnedQuickPlaces] item matching [targetCity]
 * Never falls back across cities and never fabricates city-center coordinates.
 */
fun resolveOrganizerOriginForCity(
    targetCity: String,
    lastKnownLocation: GeoCandidate?,
    profile: OrganizerProfile,
    pinnedQuickPlaces: List<SavedQuickPlace>,
): GeoCandidate? {
    val normalizedTarget = targetCity.trim().takeIf { it.isNotEmpty() }
        ?.let(LocationHelper::ensureCitySuffix)
        ?: return null

    if (
        lastKnownLocation != null &&
        lastKnownLocation.name.isNotBlank() &&
        isValidGcj02Coord(lastKnownLocation.gcj02Lat, lastKnownLocation.gcj02Lng) &&
        cityMatchesTarget(lastKnownLocation.district, normalizedTarget)
    ) {
        return lastKnownLocation.copy(
            name = lastKnownLocation.name.trim(),
            address = lastKnownLocation.address.trim().ifBlank { normalizedTarget },
            district = normalizedTarget,
        )
    }

    val profileOriginName = profile.originName?.trim().orEmpty()
    if (
        profileOriginName.isNotEmpty() &&
        isValidGcj02Coord(profile.originGcj02Lat, profile.originGcj02Lng) &&
        cityMatchesTarget(profile.originCity, normalizedTarget)
    ) {
        return GeoCandidate(
            poiId = null,
            name = profileOriginName,
            address = profile.originAddress?.trim().orEmpty().ifBlank { normalizedTarget },
            district = normalizedTarget,
            gcj02Lat = profile.originGcj02Lat!!,
            gcj02Lng = profile.originGcj02Lng!!,
        )
    }

    val matchedQuickPlace = pinnedQuickPlaces.firstOrNull { place ->
        place.name.isNotBlank() &&
            isValidGcj02Coord(place.gcj02Lat, place.gcj02Lng) &&
            cityMatchesTarget(place.city, normalizedTarget)
    }
    return matchedQuickPlace?.toGeoCandidate()?.copy(
        name = matchedQuickPlace.name.trim(),
        address = matchedQuickPlace.address.trim().ifBlank { normalizedTarget },
        district = normalizedTarget,
    )
}

fun buildOrganizerUpsertRequest(
    profile: OrganizerProfile,
    origin: GeoCandidate,
): ParticipantUpsertRequest {
    return ParticipantUpsertRequest(
        nickname = profile.nickname.trim().ifBlank { DEFAULT_ORGANIZER_NICKNAME },
        originName = origin.name.trim(),
        originGcj02Lat = origin.gcj02Lat,
        originGcj02Lng = origin.gcj02Lng,
        travelMode = profile.travelMode,
        budgetMax = profile.budgetMax.coerceIn(MIN_BUDGET_MAX, MAX_BUDGET_MAX),
        hardAvoidTags = profile.hardAvoidTags.distinct(),
        preferCategories = profile.preferCategories.distinct(),
        isActive = true,
        source = ParticipantSource.MANUAL,
    )
}

fun isOrganizerInParticipants(
    participants: List<ParticipantItem>,
    organizerNickname: String?,
): Boolean {
    val target = organizerNickname?.trim().orEmpty()
    if (target.isEmpty()) return false
    return participants.any { it.nickname.trim().equals(target, ignoreCase = true) }
}

sealed interface OrganizerAutoJoinResult {
    data class Joined(val participant: ParticipantItem) : OrganizerAutoJoinResult
    data object AlreadyPresent : OrganizerAutoJoinResult
    data object SkippedNoOrigin : OrganizerAutoJoinResult
    data class Failed(val error: Throwable) : OrganizerAutoJoinResult
}

suspend fun tryAutoJoinOrganizer(
    container: AppContainer,
    sessionId: String,
    organizerToken: String,
    profile: OrganizerProfile,
    origin: GeoCandidate?,
    existingParticipants: List<ParticipantItem> = emptyList(),
): OrganizerAutoJoinResult {
    if (origin == null || origin.name.isBlank() || !isValidGcj02Coord(origin.gcj02Lat, origin.gcj02Lng)) {
        return OrganizerAutoJoinResult.SkippedNoOrigin
    }

    val request = buildOrganizerUpsertRequest(profile, origin)
    val cleanNickname = request.nickname

    if (isOrganizerInParticipants(existingParticipants, cleanNickname)) {
        safeUpdateLocalMyNickname(container, sessionId, cleanNickname)
        return OrganizerAutoJoinResult.AlreadyPresent
    }

    return try {
        val response = container.api.addParticipant(
            sessionId = sessionId,
            organizerToken = organizerToken,
            request = request,
        )
        safeUpdateLocalMyNickname(container, sessionId, cleanNickname)
        OrganizerAutoJoinResult.Joined(response.participant)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Throwable) {
        OrganizerAutoJoinResult.Failed(e)
    }
}

private suspend fun safeUpdateLocalMyNickname(
    container: AppContainer,
    sessionId: String,
    cleanNickname: String,
) {
    try {
        val nowIso = OffsetDateTime.now().toString()
        withContext(Dispatchers.IO) {
            container.dao.updateLocalSessionMyNickname(sessionId, cleanNickname, nowIso)
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        // Server insert already succeeded (or member is already present); keep result intact.
    }
}

fun OrganizerProfile.toDraftParticipantItem(
    sessionId: String,
    city: String,
    originOverride: GeoCandidate? = null,
): ParticipantItem {
    val cleanCity = city.trim().takeIf { it.isNotEmpty() }?.let(LocationHelper::ensureCitySuffix).orEmpty()
    val useOverride = originOverride != null &&
        originOverride.name.isNotBlank() &&
        isValidGcj02Coord(originOverride.gcj02Lat, originOverride.gcj02Lng)
    val profileOriginValid = !originName.isNullOrBlank() &&
        isValidGcj02Coord(originGcj02Lat, originGcj02Lng) &&
        (cleanCity.isEmpty() || cityMatchesTarget(originCity, cleanCity))

    val resolvedOriginName = when {
        useOverride -> originOverride!!.name.trim()
        profileOriginValid -> originName!!.trim()
        else -> ""
    }
    val resolvedLat = when {
        useOverride -> originOverride!!.gcj02Lat
        profileOriginValid -> originGcj02Lat!!
        else -> 0.0
    }
    val resolvedLng = when {
        useOverride -> originOverride!!.gcj02Lng
        profileOriginValid -> originGcj02Lng!!
        else -> 0.0
    }
    val nowIso = OffsetDateTime.now().toString()
    return ParticipantItem(
        id = SELF_PROFILE_DRAFT_ID,
        sessionId = sessionId,
        nickname = nickname.trim().ifBlank { DEFAULT_ORGANIZER_NICKNAME },
        originName = resolvedOriginName,
        originGcj02Lat = resolvedLat,
        originGcj02Lng = resolvedLng,
        travelMode = travelMode,
        budgetMax = budgetMax.coerceIn(MIN_BUDGET_MAX, MAX_BUDGET_MAX),
        hardAvoidTags = hardAvoidTags.distinct(),
        preferCategories = preferCategories.distinct(),
        isActive = true,
        source = ParticipantSource.MANUAL,
        createdAt = nowIso,
        updatedAt = nowIso,
    )
}

const val SELF_PROFILE_DRAFT_ID = "__self_profile__"
