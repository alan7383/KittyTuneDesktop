package com.alananasss.kittytune.core

import com.alananasss.kittytune.utils.Logger
import com.alananasss.kittytune.utils.NativeMemoryManager
import java.io.File
import java.io.InputStream

/**
 * What Windows does with `SetProcessWorkingSetSize`, for Linux (native build only).
 *
 * System monitors charge an app for every page of its executable and libraries it has ever touched. Starting
 * touches some 250 MB of them (the image, LLVM and Mesa, GTK, Skia), most of it never used again. [release]
 * unmaps the clean ones: they stay in the system's file cache, and one that is needed again comes back in a
 * minor fault, without reading the disk.
 *
 * [refuseHugePages] is about private memory. Some distributions (CachyOS, Arch) set transparent huge pages to
 * `always`: touching one byte then commits 2 MB. Widevine alone has 62 MB of static data, of which 56 MB became
 * resident that way. It is asked per mapping, not with `prctl(PR_SET_THP_DISABLE)`, which every program started
 * from the app (the browser, demucs) would inherit.
 */
internal object LinuxWorkingSet {
    private const val MADV_DONTNEED = 4
    private const val MADV_NOHUGEPAGE = 15
    private const val HUGE_PAGE_BYTES = 2L * 1024 * 1024
    private const val PAGE_BYTES = 4096L
    private const val SETTLE_MS = 500L

    /**
     * System libraries whose pages may be dropped, besides our own. All are loaded for the whole run: a library
     * that could be unloaded meanwhile (an ALSA or GTK plugin, the CDM) must not be here, since its addresses
     * could belong to something else by the time they are advised.
     */
    private val SYSTEM_LIBRARIES = listOf(
        "libLLVM", "libgallium-", "libgtk-3.", "libgdk-3.", "libgio-2.", "libglib-2.", "libstdc++.", "libc.so", "libm.so",
    )

    private val active: Boolean get() = NativeImageFlag.ACTIVE && isLinuxPlatform()

    /** File-backed resident memory, in bytes: cheap enough to poll. */
    fun residentFileBytes(): Long = runCatching {
        File("/proc/self/statm").readText().split(' ')[2].toLong() * PAGE_BYTES
    }.getOrDefault(0L)

    /** Resident memory that is only ours (heap, native allocations), in bytes. */
    fun residentPrivateBytes(): Long = runCatching {
        val fields = File("/proc/self/statm").readText().split(' ')
        (fields[1].toLong() - fields[2].toLong()) * PAGE_BYTES
    }.getOrDefault(0L)

    /**
     * Drops the resident pages of the executable and its libraries that are identical to their file.
     *
     * Not on the UI thread: it reads the mappings twice, [SETTLE_MS] apart, and touches only those found the same.
     * A library being loaded is mapped read-only as a whole, then its data is mapped over and relocated: advised from
     * a reading taken in between, that data would go back to what the file says and the app would crash.
     */
    @Synchronized
    fun release() {
        if (!active) return
        runCatching {
            val appDir = NativeRuntime.appDir?.path ?: return
            val before = residentFileBytes()
            val first = readDroppable(appDir).toHashSet()
            Thread.sleep(SETTLE_MS)
            val ranges = readDroppable(appDir).filter { it in first }
            for (range in ranges) {
                NativeMemoryManager.madvise(range.first, range.last + 1 - range.first, MADV_DONTNEED)
            }
            // The window's buffers belong to GTK, which adds and removes them on this thread only.
            UiThread.post(::releaseWindowBuffers)
            Logger.i("MemoryTrim", "File pages: ${before shr 20} -> ${residentFileBytes() shr 20} MB (${ranges.size} mappings)")
        }.onFailure { Logger.w("MemoryTrim", "Could not release file pages: ${it.message}") }
    }

    private fun readDroppable(appDir: String): List<LongRange> =
        File("/proc/self/smaps").inputStream().use { droppableRanges(it) { path -> isPermanent(path, appDir) } }

    /**
     * GTK paints each toplevel into two shared buffers of the window's size, under the surface the app draws on, and
     * hardly touches them again. They are a file shared with the compositor: unmapping the pages loses nothing.
     */
    private fun releaseWindowBuffers() {
        val ranges = File("/proc/self/maps").inputStream().use(::windowBuffers)
        for (range in ranges) {
            NativeMemoryManager.madvise(range.first, range.last + 1 - range.first, MADV_DONTNEED)
        }
    }

    internal fun windowBuffers(maps: InputStream): List<LongRange> {
        val found = ArrayList<LongRange>()
        forEachLine(maps) { line ->
            val mapping = line.asMapping() ?: return@forEachLine
            if (mapping.permissions == "rw-s" && mapping.path.startsWith("/memfd:gdk-wayland")) found += mapping.range
        }
        return found
    }

    /** Keeps the anonymous mappings that exist now from being backed by huge pages. Harmless to repeat. */
    @Synchronized
    fun refuseHugePages() {
        if (!active) return
        runCatching {
            val ranges = File("/proc/self/maps").inputStream().use(::hugePageCandidates)
            for (range in ranges) {
                NativeMemoryManager.madvise(range.first, range.last + 1 - range.first, MADV_NOHUGEPAGE)
            }
        }.onFailure { Logger.w("MemoryTrim", "Could not refuse huge pages: ${it.message}") }
    }

    internal fun isPermanent(path: String, appDir: String): Boolean {
        val name = path.substringAfterLast('/')
        if (path.startsWith("$appDir/")) return name == "KittyTune" || name.contains(".so")
        return SYSTEM_LIBRARIES.any(name::startsWith)
    }

    /**
     * The read-only private file mappings of an `smaps` listing with nothing of their own in them.
     *
     * A page that was ever written (relocations, made read-only afterwards) exists nowhere but here, and dropping
     * it would bring back the file's version. Such pages count as `Anonymous`, or as `Swap` once swapped out:
     * a mapping with either is left alone entirely.
     */
    internal fun droppableRanges(smaps: InputStream, accept: (String) -> Boolean): List<LongRange> {
        val found = ArrayList<LongRange>()
        var candidate: LongRange? = null
        var anonymousSeen = false
        var swapSeen = false
        var resident = false
        fun finish() {
            // Both counters must have been read: without them nothing is known of the mapping.
            candidate?.takeIf { anonymousSeen && swapSeen && resident }?.let(found::add)
            candidate = null
        }
        forEachLine(smaps) { line ->
            val mapping = line.asMapping()
            if (mapping != null) {
                finish()
                anonymousSeen = false
                swapSeen = false
                resident = false
                candidate = mapping.range.takeIf {
                    mapping.permissions.startsWith("r-") && mapping.permissions.endsWith("p") &&
                        mapping.path.startsWith("/") && accept(mapping.path)
                }
            } else if (candidate != null) {
                when {
                    line.startsWith("Rss:") -> resident = line.kilobytes() != 0L
                    line.startsWith("Anonymous:") -> if (line.kilobytes() == 0L) anonymousSeen = true else candidate = null
                    line.startsWith("Swap:") -> if (line.kilobytes() == 0L) swapSeen = true else candidate = null
                }
            }
        }
        finish()
        return found
    }

    /** Writable private anonymous mappings (heaps, static data) long enough to hold a huge page. */
    internal fun hugePageCandidates(maps: InputStream): List<LongRange> {
        val found = ArrayList<LongRange>()
        forEachLine(maps) { line ->
            val mapping = line.asMapping() ?: return@forEachLine
            if (mapping.permissions == "rw-p" && (mapping.path.isEmpty() || mapping.path == "[heap]") &&
                mapping.range.last + 1 - mapping.range.first >= HUGE_PAGE_BYTES
            ) found += mapping.range
        }
        return found
    }

    private class Mapping(val range: LongRange, val permissions: String, val path: String)

    private fun String.kilobytes(): Long? = substringAfter(':').trim().substringBefore(' ').toLongOrNull()

    /** `start-end perms offset dev inode path`, or null for the counters that follow it in `smaps`. */
    private fun String.asMapping(): Mapping? {
        val dash = indexOf('-')
        val space = indexOf(' ')
        if (dash <= 0 || space < dash) return null
        val start = substring(0, dash).toLongOrNull(16) ?: return null
        val end = substring(dash + 1, space).toLongOrNull(16) ?: return null
        val fields = split(' ', limit = 6)
        if (end <= start || fields.size < 5) return null
        return Mapping(start until end, fields[1], fields.getOrElse(5) { "" }.trim())
    }

    /** Only the lines that matter become strings: `smaps` is megabytes long, and this runs to save memory. */
    private fun forEachLine(input: InputStream, action: (String) -> Unit) {
        val line = ByteArray(8192)
        var length = 0
        val buffer = ByteArray(32 * 1024)
        fun flush() {
            if (length > 0 && isWanted(line[0].toInt().toChar(), line[1].toInt().toChar())) {
                action(String(line, 0, length, Charsets.UTF_8))
            }
            length = 0
        }
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            for (i in 0 until read) {
                val byte = buffer[i]
                if (byte == '\n'.code.toByte()) flush() else if (length < line.size) line[length++] = byte
            }
        }
        flush()
    }

    /** Addresses start with a lowercase hex digit; the counters read here are Rss, Anonymous and Swap. */
    private fun isWanted(first: Char, second: Char): Boolean =
        first in '0'..'9' || first in 'a'..'f' ||
            (first == 'R' && second == 's') || (first == 'A' && second == 'n') || (first == 'S' && second == 'w')
}
