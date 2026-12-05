package com.alananasss.kittytune.ui.library

import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.utils.Logger
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.util.UUID

/** An ordered, disk-backed cache shared by the library screen and the sidebar. */
internal object LibraryUploadsCache {
    private const val SESSION_KEY = "uploads_cache_session"
    private const val LEGACY_KEY = "cached_user_uploads"
    private val cache by lazy {
        val store = StoredLibraryUploads(
            File(AppDirs.dataDir, "cached_user_uploads_v1.json"), Gson(),
            readLegacy = { Prefs.getString(LEGACY_KEY, null) },
            removeLegacy = { Prefs.remove(LEGACY_KEY) },
            onMigrationFailure = { Logger.w("LibraryVM", "Uploads cache migration deferred", it) },
            currentSession = { currentId().orEmpty() },
        )
        OrderedLibraryCache(
            CoroutineScope(SupervisorJob() + Dispatchers.IO),
            read = store::read,
            write = store::write,
            onWriteFailure = { Logger.w("LibraryVM", "Failed to write uploads cache", it) },
        )
    }

    private fun currentId() = Prefs.getString(SESSION_KEY, null)

    @Synchronized
    fun session(): Session? {
        if (!TokenManager.hasAccessToken() || TokenManager.isGuestMode()) return null
        val id = currentId() ?: UUID.randomUUID().toString().also { Prefs.putString(SESSION_KEY, it) }
        return Session(id)
    }

    @Synchronized
    fun clear() {
        Prefs.remove(SESSION_KEY)
        Prefs.remove(LEGACY_KEY)
        cache.write(LibraryUploadsSnapshot("", emptyList()))
    }

    data class Session internal constructor(private val id: String) {
        fun isCurrent() = currentId() == id && TokenManager.hasAccessToken() && !TokenManager.isGuestMode()

        suspend fun read(): List<Track> {
            if (!isCurrent()) return emptyList()
            val snapshot = cache.read()
            return if (isCurrent() && snapshot.session == id) snapshot.tracks else emptyList()
        }

        fun write(tracks: List<Track>) = synchronized(LibraryUploadsCache) {
            if (isCurrent()) cache.write(LibraryUploadsSnapshot(id, tracks))
        }
    }
}
