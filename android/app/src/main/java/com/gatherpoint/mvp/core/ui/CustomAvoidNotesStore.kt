package com.gatherpoint.mvp.core.ui

import android.content.Context
import com.gatherpoint.mvp.core.network.GatherPointJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

/**
 * Local persistent store for free-text dietary avoid notes (e.g. "不吃香菜", "花生过敏").
 * Shared reactively between Tab 2 (Add Member) and Tab 3 (Waiter Avoid Big Card).
 */
class CustomAvoidNotesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    init {
        synchronized(LOCK) {
            if (!initialized) {
                sharedNotesFlow.value = decodeNotes(prefs.getString(KEY_NOTES_JSON, null))
                initialized = true
            }
        }
    }

    val notesFlow: StateFlow<List<String>> = sharedNotesFlow.asStateFlow()

    fun loadNotes(): List<String> = synchronized(LOCK) {
        val loaded = decodeNotes(prefs.getString(KEY_NOTES_JSON, null))
        sharedNotesFlow.value = loaded
        loaded
    }

    fun addNote(raw: String): List<String> = synchronized(LOCK) {
        val cleaned = raw.trim().take(MAX_NOTE_LENGTH)
        if (cleaned.isEmpty()) return sharedNotesFlow.value
        val current = decodeNotes(prefs.getString(KEY_NOTES_JSON, null))
        val updated = (listOf(cleaned) + current.filterNot { it == cleaned }).take(MAX_NOTES)
        persistLocked(updated)
        updated
    }

    fun removeNote(note: String): List<String> = synchronized(LOCK) {
        val current = decodeNotes(prefs.getString(KEY_NOTES_JSON, null))
        val updated = current.filterNot { it == note }
        persistLocked(updated)
        updated
    }

    fun saveNotes(notes: List<String>) = synchronized(LOCK) {
        val normalized = notes
            .map { it.trim().take(MAX_NOTE_LENGTH) }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_NOTES)
        persistLocked(normalized)
    }

    fun clear() = synchronized(LOCK) {
        persistLocked(emptyList())
    }

    private fun persistLocked(notes: List<String>) {
        prefs.edit().putString(KEY_NOTES_JSON, GatherPointJson.encodeToString(notes)).apply()
        sharedNotesFlow.value = notes
    }

    private fun decodeNotes(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            GatherPointJson.decodeFromString<List<String>>(raw)
                .map { it.trim().take(MAX_NOTE_LENGTH) }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(MAX_NOTES)
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val PREFS_NAME = "gatherpoint_custom_avoid_notes"
        const val KEY_NOTES_JSON = "notes_json"
        const val MAX_NOTE_LENGTH = 30
        const val MAX_NOTES = 20

        val LOCK = Any()
        var initialized = false
        val sharedNotesFlow = MutableStateFlow<List<String>>(emptyList())
    }
}
