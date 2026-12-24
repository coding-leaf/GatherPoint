package com.gatherpoint.mvp.core.ui

import android.content.Context
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.GeoCandidate
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

const val QUICK_SLOT_HOME = "home"
const val QUICK_SLOT_WORK = "work"
const val QUICK_SLOT_SCHOOL = "school"
const val QUICK_SLOT_RECENT = "recent"
const val DEFAULT_MAX_RECENT_PLACES = 6

data class QuickPlaceSlot(
    val slotId: String,
    val label: String,
)

val QUICK_PLACE_SLOTS: List<QuickPlaceSlot> = listOf(
    QuickPlaceSlot(slotId = QUICK_SLOT_HOME, label = "家"),
    QuickPlaceSlot(slotId = QUICK_SLOT_WORK, label = "公司"),
    QuickPlaceSlot(slotId = QUICK_SLOT_SCHOOL, label = "学校"),
)

@Serializable
data class SavedQuickPlace(
    val slotId: String,
    val label: String,
    val name: String,
    val address: String,
    val city: String,
    val gcj02Lat: Double,
    val gcj02Lng: Double,
) {
    fun toGeoCandidate(): GeoCandidate {
        return GeoCandidate(
            poiId = null,
            name = name,
            address = address,
            district = city,
            gcj02Lat = gcj02Lat,
            gcj02Lng = gcj02Lng,
        )
    }
}

fun GeoCandidate.toSavedQuickPlace(
    slotId: String,
    label: String,
    city: String,
): SavedQuickPlace {
    val resolvedCity = city.trim().ifBlank { district.trim() }
    val resolvedAddress = address.trim().ifBlank {
        listOf(district.trim(), name.trim()).filter { it.isNotBlank() }.distinct().joinToString(" · ")
    }
    return SavedQuickPlace(
        slotId = slotId,
        label = label,
        name = name.trim(),
        address = resolvedAddress,
        city = resolvedCity,
        gcj02Lat = gcj02Lat,
        gcj02Lng = gcj02Lng,
    )
}

fun upsertQuickPlace(
    list: List<SavedQuickPlace>,
    item: SavedQuickPlace,
): List<SavedQuickPlace> {
    val existingIndex = list.indexOfFirst { it.slotId == item.slotId }
    return if (existingIndex >= 0) {
        list.toMutableList().apply { set(existingIndex, item) }
    } else {
        list + item
    }
}

fun removeQuickPlace(
    list: List<SavedQuickPlace>,
    slotId: String,
): List<SavedQuickPlace> {
    return list.filterNot { it.slotId == slotId }
}

fun recordRecentPlace(
    list: List<SavedQuickPlace>,
    item: SavedQuickPlace,
    maxItems: Int = DEFAULT_MAX_RECENT_PLACES,
): List<SavedQuickPlace> {
    if (maxItems <= 0) return emptyList()
    val normalizedItem = item.copy(
        name = item.name.trim(),
        city = item.city.trim(),
        address = item.address.trim(),
    )
    val targetCity = normalizedItem.city.lowercase()
    val targetName = normalizedItem.name.lowercase()
    if (targetName.isEmpty()) return list.take(maxItems)
    val deduplicated = list.filterNot { existing ->
        existing.city.trim().lowercase() == targetCity &&
            existing.name.trim().lowercase() == targetName
    }
    return (listOf(normalizedItem) + deduplicated).take(maxItems)
}

fun encodeSavedQuickPlaces(list: List<SavedQuickPlace>): String {
    return GatherPointJson.encodeToString(list)
}

fun decodeSavedQuickPlaces(raw: String?): List<SavedQuickPlace> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        GatherPointJson.decodeFromString<List<SavedQuickPlace>>(raw)
    }.getOrDefault(emptyList())
}

class QuickPlacesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun loadPinnedPlaces(): List<SavedQuickPlace> {
        return decodeSavedQuickPlaces(prefs.getString(KEY_PINNED_PLACES, null))
    }

    fun savePinnedPlaces(items: List<SavedQuickPlace>) {
        prefs.edit().putString(KEY_PINNED_PLACES, encodeSavedQuickPlaces(items)).apply()
    }

    fun upsertPinned(item: SavedQuickPlace): List<SavedQuickPlace> {
        val updated = upsertQuickPlace(loadPinnedPlaces(), item)
        savePinnedPlaces(updated)
        return updated
    }

    fun removePinned(slotId: String): List<SavedQuickPlace> {
        val updated = removeQuickPlace(loadPinnedPlaces(), slotId)
        savePinnedPlaces(updated)
        return updated
    }

    fun loadRecentPlaces(): List<SavedQuickPlace> {
        return decodeSavedQuickPlaces(prefs.getString(KEY_RECENT_PLACES, null))
    }

    fun saveRecentPlaces(items: List<SavedQuickPlace>) {
        prefs.edit().putString(KEY_RECENT_PLACES, encodeSavedQuickPlaces(items)).apply()
    }

    fun recordRecent(
        item: SavedQuickPlace,
        maxItems: Int = DEFAULT_MAX_RECENT_PLACES,
    ): List<SavedQuickPlace> {
        val updated = recordRecentPlace(loadRecentPlaces(), item, maxItems)
        saveRecentPlaces(updated)
        return updated
    }

    private companion object {
        const val PREFS_NAME = "gatherpoint_quick_places"
        const val KEY_PINNED_PLACES = "pinned_places_json"
        const val KEY_RECENT_PLACES = "recent_places_json"
    }
}
