package com.alananasss.kittytune.data

import com.alananasss.kittytune.core.Prefs
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Files Windows would not delete because the player had them open.
 *
 * Deleting the download of the song being played left its file on disk for good. It is tried again until it goes,
 * after a restart too, unless a new download has taken the same path since.
 */
internal class PendingFileDeletes(
    private val scope: CoroutineScope,
    private val isUsed: suspend (String) -> Boolean,
    private val deleteFile: (File) -> Unit = { Files.deleteIfExists(it.toPath()) },
) {
    private val lock = Any()
    private var retry: Job? = null

    fun delete(file: File) {
        if (tryDelete(file)) return
        synchronized(lock) { save(paths() + file.absolutePath) }
        start()
    }

    /** [file] was just written: a delete still waiting on that path was for what was there before. */
    fun keep(file: File) = synchronized(lock) { save(paths() - file.absolutePath) }

    fun start() = synchronized(lock) {
        if (retry?.isActive == true || paths().isEmpty()) return@synchronized
        retry = scope.launch {
            var wait = FIRST_RETRY_MS
            while (true) {
                // First, so that the row naming the file has been updated by the time it is looked up.
                delay(wait)
                wait = (wait * 2).coerceAtMost(LAST_RETRY_MS)
                paths().forEach { path ->
                    // Asked before the lock, checked again inside it: keep() may have run in between.
                    val used = isUsed(path)
                    synchronized(lock) {
                        if (path in paths() && (used || tryDelete(File(path)))) save(paths() - path)
                    }
                }
                val done = synchronized(lock) { paths().isEmpty().also { if (it) retry = null } }
                if (done) return@launch
            }
        }
    }

    private fun tryDelete(file: File) = runCatching { deleteFile(file) }.isSuccess

    private fun paths(): Set<String> = Prefs.getStringSet(KEY, emptySet())

    private fun save(paths: Set<String>) {
        if (paths == paths()) return
        if (paths.isEmpty()) Prefs.remove(KEY) else Prefs.putStringSet(KEY, paths)
    }

    private companion object {
        const val KEY = "pending_file_deletes"
        const val FIRST_RETRY_MS = 5_000L
        const val LAST_RETRY_MS = 60_000L
    }
}
