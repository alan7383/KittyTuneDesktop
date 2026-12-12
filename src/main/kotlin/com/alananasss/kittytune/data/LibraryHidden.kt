package com.alananasss.kittytune.data

import com.alananasss.kittytune.core.Prefs
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the listener has hidden from their library panel (tester's list, 68): their own uploads, albums, playlists or
 * folders they want out of the way without deleting them.
 *
 * Each entry keeps what it needs to be shown in the manager on its own (title, subtitle, sleeve, kind), so a hidden
 * item can be found and brought back even when the library around it has not loaded. Hiding changes nothing else:
 * the item is still liked, still in its folder, still downloaded; it is only left out of the panel.
 */
object LibraryHidden {

    enum class Kind { UPLOAD, ALBUM, PLAYLIST, FOLDER }

    data class Entry(
        /** The library entry's own key (LibraryItem.key, or "upload_track_<id>" for an upload). */
        val key: String,
        val title: String,
        val subtitle: String?,
        val artworkUrl: String?,
        val kind: Kind,
        val hiddenAt: Long = System.currentTimeMillis(),
    )

    private const val KEY = "library_hidden_v1"
    private val gson = Gson()

    private val _entries = MutableStateFlow(load())

    /** Newest first. */
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    fun isHidden(key: String): Boolean = _entries.value.any { it.key == key }

    fun hide(entry: Entry) {
        _entries.value = listOf(entry) + _entries.value.filterNot { it.key == entry.key }
        save()
    }

    fun show(key: String) {
        _entries.value = _entries.value.filterNot { it.key == key }
        save()
    }

    fun showAll() {
        _entries.value = emptyList()
        save()
    }

    private fun load(): List<Entry> = runCatching {
        val raw = Prefs.getString(KEY, null) ?: return emptyList()
        gson.fromJson<List<Entry>>(raw, object : TypeToken<List<Entry>>() {}.type).orEmpty()
            // Gson builds objects without their constructors: a damaged record could leave a field null.
            .filter { runCatching { it.key.isNotBlank() && it.title != null && it.kind != null }.getOrDefault(false) }
    }.getOrDefault(emptyList())

    private fun save() {
        Prefs.putString(KEY, gson.toJson(_entries.value))
    }
}
