package com.alananasss.kittytune.ui

import coil3.disk.DiskCache
import com.alananasss.kittytune.utils.Logger
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Coil's image disk cache with the file system as its index.
 *
 * Coil's own cache keeps every entry in memory for the whole session (two sizes, four paths, a key and a map
 * node each): 5,400 covers held 6.4 MB of heap, for a directory Windows already knows how to look up. Here an
 * entry exists when its files do, the last use is the file's own date, and the directory is only listed when
 * the cache may have outgrown [maxSize].
 *
 * The names are Coil's (`sha256(key).0` for the response headers, `.1` for the image), so the covers already
 * on disk stay valid. The directory is shared with files of ours (`playlist_cover_*.jpg`, `art_*.jpg`): only
 * names of that exact shape are ever listed or deleted.
 */
internal class FileDiskCache(
    private val root: File,
    override val maxSize: Long,
    private val background: (() -> Unit) -> Unit = { task ->
        Thread(task, "image-cache-trim").apply { isDaemon = true; priority = Thread.MIN_PRIORITY; start() }
    },
) : DiskCache {

    override val directory: Path = root.toOkioPath()
    override val fileSystem: FileSystem = FileSystem.SYSTEM

    private val lock = Any()

    /** Entries in use right now, and nothing else: number of open snapshots, or -1 while being written. */
    private val busy = HashMap<String, Int>()

    /** Bytes on disk, or -1 until first needed. Kept up to date by the writes, corrected by every listing. */
    private val total = AtomicLong(-1)
    private val trimming = AtomicBoolean(false)

    init {
        root.mkdirs()
        // Coil's index of the same files, no longer read.
        listOf("journal", "journal.tmp", "journal.bkp").forEach { File(root, it).delete() }
    }

    override val size: Long get() = total.get().takeIf { it >= 0 } ?: measure()

    override fun openSnapshot(key: String): DiskCache.Snapshot? = snapshot(hash(key))

    private fun snapshot(name: String): DiskCache.Snapshot? = synchronized(lock) {
        val users = busy[name] ?: 0
        if (users < 0) return null
        val metadata = file(name, METADATA)
        val data = file(name, DATA)
        if (!metadata.isFile || !data.isFile) return null
        busy[name] = users + 1
        // The date is the LRU order. Once a day is precise enough and spares a write per image shown.
        val now = System.currentTimeMillis()
        if (now - data.lastModified() > TOUCH_AFTER_MS) data.setLastModified(now)
        Snapshot(name)
    }

    override fun openEditor(key: String): DiskCache.Editor? = editor(hash(key))

    private fun editor(name: String): DiskCache.Editor? = synchronized(lock) {
        if (name in busy) return null
        root.mkdirs()
        busy[name] = WRITING
        Editor(name)
    }

    override fun remove(key: String): Boolean = synchronized(lock) {
        val name = hash(key)
        if (name in busy) false else delete(name)
    }

    override fun clear() = synchronized(lock) {
        entries().keys.forEach { if (it !in busy) delete(it) }
        total.set(-1)
    }

    override fun shutdown() = Unit

    private fun file(name: String, kind: String) = File(root, name + kind)

    private fun hash(key: String) = key.encodeUtf8().sha256().hex()

    private fun delete(name: String): Boolean {
        val files = listOf(file(name, METADATA), file(name, DATA))
        val freed = files.sumOf { it.length() }
        val deleted = files.map { it.delete() }.any { it }
        if (deleted && total.get() >= 0) total.addAndGet(-freed)
        return deleted
    }

    private class Usage(var bytes: Long = 0, var usedAt: Long = 0)

    /** Only our own names: the directory also holds covers the user chose. */
    private fun entries(): Map<String, Usage> {
        val found = HashMap<String, Usage>()
        runCatching {
            Files.newDirectoryStream(root.toPath()).use { files ->
                for (path in files) {
                    val fileName = path.fileName.toString()
                    if (!ENTRY_FILE.matches(fileName)) continue
                    val attributes = runCatching {
                        Files.readAttributes(path, java.nio.file.attribute.BasicFileAttributes::class.java)
                    }.getOrNull() ?: continue
                    val usage = found.getOrPut(fileName.substring(0, HASH_LENGTH)) { Usage() }
                    usage.bytes += attributes.size()
                    usage.usedAt = maxOf(usage.usedAt, attributes.lastModifiedTime().toMillis())
                }
            }
        }.onFailure { Logger.w("FileDiskCache", "Could not list the image cache: ${it.message}") }
        return found
    }

    private fun measure(): Long = entries().values.sumOf { it.bytes }.also { total.set(it) }

    private fun written(bytes: Long) {
        val known = total.get()
        val now = if (known >= 0) total.addAndGet(bytes) else -1
        // The first write of a session measures the directory, off the caller's thread.
        if ((now < 0 || now > maxSize) && trimming.compareAndSet(false, true)) {
            background { try { trim() } finally { trimming.set(false) } }
        }
    }

    /** Deletes the least recently used entries, a little below the limit so that this stays rare. */
    private fun trim() {
        val entries = entries()
        var bytes = entries.values.sumOf { it.bytes }
        if (bytes > maxSize) {
            val target = maxSize / 10 * 9
            for ((name, usage) in entries.entries.sortedBy { it.value.usedAt }) {
                if (bytes <= target) break
                synchronized(lock) { if (name !in busy && delete(name)) bytes -= usage.bytes }
            }
        }
        total.set(bytes)
    }

    private inner class Snapshot(private val name: String) : DiskCache.Snapshot {
        private val closed = AtomicBoolean(false)
        override val metadata: Path get() = file(name, METADATA).toOkioPath()
        override val data: Path get() = file(name, DATA).toOkioPath()

        override fun close() {
            if (!closed.compareAndSet(false, true)) return
            synchronized(lock) {
                val users = busy[name] ?: return
                if (users <= 1) busy.remove(name) else busy[name] = users - 1
            }
        }

        override fun closeAndOpenEditor(): DiskCache.Editor? = synchronized(lock) {
            close()
            editor(name)
        }
    }

    private inner class Editor(private val name: String) : DiskCache.Editor {
        private val done = AtomicBoolean(false)
        private val newMetadata = file(name, METADATA + TEMPORARY)
        private val newData = file(name, DATA + TEMPORARY)

        init { newMetadata.delete(); newData.delete() }

        override val metadata: Path get() = newMetadata.toOkioPath()
        override val data: Path get() = newData.toOkioPath()

        override fun commit() { finish(publish = true) }
        override fun abort() { finish(publish = false) }

        override fun commitAndOpenSnapshot(): DiskCache.Snapshot? = synchronized(lock) {
            finish(publish = true)
            snapshot(name)
        }

        private fun finish(publish: Boolean) {
            if (!done.compareAndSet(false, true)) return
            var grown = 0L
            synchronized(lock) {
                try {
                    if (publish) grown = replace(newData, file(name, DATA)) + replace(newMetadata, file(name, METADATA))
                } catch (e: java.io.IOException) {
                    Logger.w("FileDiskCache", "Could not store an image: ${e.message}")
                    delete(name) // Never half an entry: new headers with an old image, or the reverse.
                } finally {
                    newMetadata.delete()
                    newData.delete()
                    busy.remove(name)
                }
            }
            if (grown != 0L) written(grown)
        }

        /** An unwritten half keeps its previous version, as with Coil (headers alone change on a 304). */
        private fun replace(from: File, to: File): Long {
            if (!from.isFile) return 0
            val change = from.length() - to.length()
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
            return change
        }
    }

    private companion object {
        const val METADATA = ".0"
        const val DATA = ".1"
        const val TEMPORARY = ".tmp"
        const val WRITING = -1
        const val HASH_LENGTH = 64
        const val TOUCH_AFTER_MS = 24L * 60 * 60 * 1000
        val ENTRY_FILE = Regex("[0-9a-f]{$HASH_LENGTH}\\.[01](\\.tmp)?")
    }
}
