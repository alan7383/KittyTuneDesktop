package com.alananasss.kittytune.data.together

import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.AtomicFiles
import com.alananasss.kittytune.core.Prefs
import java.io.File

/**
 * The saved Together rooms, in a file of their own (`together_saved.json`).
 *
 * They used to be one string in `prefs.json`: with a few rooms and their playlists that string was 1.5 of the
 * file's 1.6 MB. It was kept in RAM a second time, as that string, next to the rooms Together had parsed out of
 * it, and since `prefs.json` is rewritten whole after every change (and copied to its backup first), flipping
 * any setting re-encoded and wrote the rooms twice over.
 *
 * Backups still carry them under the old preference key: [BackupManager] asks [exportJson] and hands a restored
 * value to [importJson].
 */
internal object TogetherSavedStore {
    /** The preference key the rooms used to live under, and still travel under in backups. */
    const val LEGACY_PREF_KEY = "together_saved"

    private val file: File get() = File(AppDirs.dataDir, "together_saved.json")

    /** The stored JSON (a list of [Together.Saved]), moving it out of `prefs.json` the first time. */
    @Synchronized
    fun read(): String? {
        val legacy = Prefs.getString(LEGACY_PREF_KEY, null)
        if (legacy != null) {
            // Still (or again, after an older backup was restored) in prefs.json: that copy is the newer one.
            // Written before the key is dropped, so a crash in between loses nothing.
            write(legacy)
            Prefs.remove(LEGACY_PREF_KEY)
            if (!file.exists()) return legacy
        }
        return runCatching { file.takeIf { it.exists() }?.readText() }.getOrNull()
    }

    @Synchronized
    fun write(json: String) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "together_saved.json.tmp")
            tmp.writeText(json)
            AtomicFiles.replace(tmp, file)
        }.onFailure { println("TogetherSavedStore: write failed: ${it.message}") }
    }

    @Synchronized
    fun clear() {
        Prefs.remove(LEGACY_PREF_KEY)
        runCatching { file.delete() }
    }

    fun exportJson(): String? = read()

    fun importJson(json: String) = write(json)
}
