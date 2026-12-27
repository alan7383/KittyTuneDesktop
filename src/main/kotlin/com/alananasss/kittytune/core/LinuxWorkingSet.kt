package com.alananasss.kittytune.core

import com.alananasss.kittytune.utils.Logger
import com.alananasss.kittytune.utils.NativeMemoryManager
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile

/**
 * What Windows does with `SetProcessWorkingSetSize`, for Linux (native build only).
 *
 * System monitors charge an app for every page of its executable and libraries it has ever touched. Starting
 * touches some 250 MB of them (the image, LLVM and Mesa, GTK, Skia), most of it never used again. [release]
 * unmaps the clean ones: they stay in the system's file cache, and one that is needed again comes back in a
 * minor fault, without reading the disk.
 *
 * [refuseHugePages] is about private memory. Some distributions (CachyOS, Arch) set transparent huge pages to
 * `always`: touching one byte then commits 2 MB. It is asked per mapping, not with `prctl(PR_SET_THP_DISABLE)`,
 * which every program started from the app (the browser, demucs) would inherit.
 *
 * [pageOut] is the other half of the Windows call: what is private and idle leaves RAM for the swap. Nothing is lost,
 * whatever is running meanwhile: a page that is touched again is read back by the kernel. It is only done when swap
 * is itself compressed memory (zram, zswap), where that takes microseconds. On a disk it could be heard.
 */
internal object LinuxWorkingSet {
    private const val MADV_DONTNEED = 4
    private const val MADV_REMOVE = 9
    private const val MADV_NOHUGEPAGE = 15
    private const val MADV_PAGEOUT = 21
    private const val HUGE_PAGE_BYTES = 2L * 1024 * 1024
    private const val PAGE_BYTES = 4096L
    private const val SETTLE_MS = 500L

    /** One request to the kernel, a few milliseconds of work: how fast [pageOut] stops once it is no longer wanted. */
    private const val PAGE_OUT_STEP_BYTES = 4L * 1024 * 1024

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

    /** Processor time this process has used, all threads together, to within 10 ms. */
    fun cpuTimeMs(): Long = parseCpuTimeMs(File("/proc/self/stat").readText())

    /** The name, second field, may hold spaces and parentheses. Ticks are 1/100 s on every Linux we build for. */
    internal fun parseCpuTimeMs(stat: String): Long {
        val fields = stat.substringAfterLast(')').trim().split(' ')
        return (fields[11].toLong() + fields[12].toLong()) * 10
    }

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

    /** UI thread only. */
    private var windowBuffersErased = false

    /**
     * Frees what is in those buffers for good (34 MB for a maximised window on a high density screen), when [wanted]
     * still says so. The compositor has made its own copy, so nothing changes on screen, but GTK may reuse parts of the
     * old picture in its next one: [repaintWindows] has it draw everything again once the window is back in use.
     */
    fun eraseWindowBuffers(wanted: () -> Boolean) {
        if (!active) return
        UiThread.post {
            if (!wanted()) return@post
            for (range in File("/proc/self/maps").inputStream().use(::windowBuffers)) {
                if (NativeMemoryManager.madvise(range.first, range.last + 1 - range.first, MADV_REMOVE)) windowBuffersErased = true
            }
        }
    }

    /** UI thread only. Cheap when nothing was erased. */
    fun repaintWindows() {
        if (!windowBuffersErased) return
        windowBuffersErased = false
        runCatching {
            // By name rather than through a JNA interface, which the native image would have to be told about.
            val gtk = NativeLibrary.getInstance("libgtk-3.so.0")
            val redraw = gtk.getFunction("gtk_widget_queue_draw")
            val list = gtk.getFunction("gtk_window_list_toplevels").invokePointer(emptyArray())
            var node = list
            while (node != null) { // a GList: data, next, previous
                node.getPointer(0)?.let { redraw.invokeVoid(arrayOf(it)) }
                node = node.getPointer(Native.POINTER_SIZE.toLong())
            }
            if (list != null) NativeLibrary.getInstance("libglib-2.0.so.0").getFunction("g_list_free").invokeVoid(arrayOf(list))
        }.onFailure { Logger.w("MemoryTrim", "Could not repaint the windows: ${it.message}") }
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

    /**
     * Moves private memory (Java heap, native allocations, static data) to compressed swap, as long as [wanted] says so.
     * Needs Linux 5.4; an older kernel refuses the advice, and nothing happens.
     */
    @Synchronized
    fun pageOut(wanted: () -> Boolean) {
        if (!active || !swapIsMemory()) return
        runCatching {
            val before = residentPrivateBytes()
            val from = System.nanoTime()
            val mappings = File("/proc/self/maps").inputStream().use(::pageOutCandidates)
            RandomAccessFile("/proc/self/pagemap", "r").use { pagemap ->
                for (mapping in mappings) {
                    var start = mapping.range.first
                    while (start <= mapping.range.last) {
                        if (!wanted()) return
                        val end = minOf(start + PAGE_OUT_STEP_BYTES, mapping.range.last + 1)
                        // The clean pages of a file would leave the system's cache too, and come back from the disk.
                        val ranges = if (mapping.fromFile) privatePages(pagemap, start, end) else listOf(start until end)
                        for (range in ranges) {
                            NativeMemoryManager.madvise(range.first, range.last + 1 - range.first, MADV_PAGEOUT)
                        }
                        start = end
                    }
                }
            }
            val tookMs = (System.nanoTime() - from) / 1_000_000
            Logger.i("MemoryTrim", "Private memory: ${before shr 20} -> ${residentPrivateBytes() shr 20} MB in $tookMs ms")
        }.onFailure { Logger.w("MemoryTrim", "Could not page out: ${it.message}") }
    }

    private fun swapIsMemory(): Boolean = runCatching {
        val zswap = runCatching { File("/sys/module/zswap/parameters/enabled").readText().trim() == "Y" }.getOrDefault(false)
        swapIsMemory(File("/proc/swaps").readText(), zswap)
    }.getOrDefault(false)

    /** [swaps] is `/proc/swaps`: a title, then a line for each device in use. */
    internal fun swapIsMemory(swaps: String, zswap: Boolean): Boolean {
        val devices = swaps.lines().drop(1).filter { it.isNotBlank() }
        return devices.isNotEmpty() && (zswap || devices.all { it.startsWith("/dev/zram") })
    }

    internal class Candidate(val range: LongRange, val fromFile: Boolean)

    /** Private memory that can hold pages of our own. Code is never written, and devices are not ours to page out. */
    internal fun pageOutCandidates(maps: InputStream): List<Candidate> {
        val found = ArrayList<Candidate>()
        forEachLine(maps) { line ->
            val mapping = line.asMapping() ?: return@forEachLine
            if (!mapping.permissions.startsWith("r") || !mapping.permissions.endsWith("-p")) return@forEachLine
            val path = mapping.path
            when {
                path.isEmpty() || path == "[heap]" || path.startsWith("[anon:") -> found += Candidate(mapping.range, false)
                path.startsWith("/") && !path.startsWith("/dev/") -> found += Candidate(mapping.range, true)
            }
        }
        return found
    }

    private fun privatePages(pagemap: RandomAccessFile, start: Long, end: Long): List<LongRange> {
        val entries = ByteArray(((end - start) / PAGE_BYTES * Long.SIZE_BYTES).toInt())
        pagemap.seek(start / PAGE_BYTES * Long.SIZE_BYTES)
        pagemap.readFully(entries)
        return privatePages(entries, start)
    }

    /** Runs of pages that are in RAM (bit 63 of their `pagemap` entry) and not those of a file (bit 61). */
    internal fun privatePages(entries: ByteArray, start: Long): List<LongRange> {
        val found = ArrayList<LongRange>()
        var runStart = -1L
        val count = entries.size / Long.SIZE_BYTES
        for (i in 0..count) {
            val top = if (i < count) entries[i * Long.SIZE_BYTES + 7].toInt() else 0 // little-endian: bits 56 to 63
            val address = start + i * PAGE_BYTES
            if (top and 0xA0 == 0x80) {
                if (runStart < 0) runStart = address
            } else if (runStart >= 0) {
                found += runStart until address
                runStart = -1L
            }
        }
        return found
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
