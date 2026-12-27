package com.alananasss.kittytune.utils

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Platform
import com.sun.jna.Pointer

/**
 * Manages off-heap C/C++ native allocator state across operating systems (glibc on Linux,
 * libSystem malloc zones on macOS, Windows heap).
 *
 * Prevents native memory drift (issue #66) where native allocators keep freed buffers mapped
 * across dozens of threads and never return them to the OS, or where JavaCPP / FFmpeg / Skiko
 * hold uncollected native buffers because the JVM heap has plenty of free headroom.
 */
object NativeMemoryManager {

    private interface LibC : Library {
        fun malloc_trim(pad: Long): Int
        fun mallopt(param: Int, value: Int): Int
        fun malloc_zone_pressure_relief(zone: Pointer?, goal: NativeLong): NativeLong
        fun madvise(address: Pointer, length: NativeLong, advice: Int): Int
    }

    private interface WinUcrt : Library {
        fun _heapmin(): Int
    }

    private val libc: LibC? = runCatching {
        if (Platform.isLinux() || Platform.isMac()) {
            Native.load("c", LibC::class.java)
        } else null
    }.getOrNull()

    private val winUcrt: WinUcrt? = runCatching {
        if (Platform.isWindows()) {
            Native.load("ucrtbase", WinUcrt::class.java)
        } else null
    }.getOrNull()

    /**
     * One-shot native allocator tuning at application startup.
     * Restricts glibc to 2 arenas (M_ARENA_MAX = -8), preventing multi-gigabyte virtual
     * and physical memory fragmentation across 100+ threads.
     */
    fun init() {
        if (Platform.isLinux()) {
            runCatching {
                // M_ARENA_MAX is -8 in glibc malloc.h: limit to 2 arenas
                libc?.mallopt(-8, 2)
                // M_MMAP_THRESHOLD is -3 in glibc: allocate large buffers (>64KB) via mmap so they unmap instantly on free
                libc?.mallopt(-3, 65536)
                // M_TRIM_THRESHOLD is -1 in glibc: release free pages back to kernel when 128KB top of heap is free
                libc?.mallopt(-1, 131072)
            }
        }
    }

    /**
     * Linux native build: ends the process as soon as the shutdown hooks are done, without the C libraries' own
     * cleanup. `exit` runs it while the other threads go on: a track being cached at that moment opened its stream
     * with an OpenSSL already taken apart, and quitting ended in a segfault. What must be saved is, by the hooks.
     */
    internal fun skipNativeCleanupOnExit() {
        if (!com.alananasss.kittytune.core.NativeImageFlag.ACTIVE || !com.alananasss.kittytune.core.isLinuxPlatform()) return
        Runtime.getRuntime().addShutdownHook(Thread {
            runCatching {
                val c = com.sun.jna.NativeLibrary.getInstance("c")
                // Registered last, so called first, with the exit status.
                c.getFunction("on_exit").invokeInt(arrayOf(c.getFunction("_exit"), Pointer.NULL))
            }
        })
    }

    /** `madvise(2)` on [length] bytes at [address]. Linux only; false when the kernel refused or there is no libc. */
    internal fun madvise(address: Long, length: Long, advice: Int): Boolean =
        libc?.madvise(Pointer(address), NativeLong(length), advice) == 0

    /**
     * Immediately reclaims native memory back to the operating system:
     * 1. Forces JavaCPP to deallocate unreferenced native pointers (FFmpeg / LiteRT).
     * 2. Runs JavaCPP Pointer.trimMemory() (calls malloc_trim(0) on Linux, HeapCompact on Windows).
     * 3. On Linux/macOS: invokes `malloc_trim(0)` or `malloc_zone_pressure_relief(NULL, 0)` to
     *    release purgeable arena/zone pages back to the kernel.
     */
    fun trim() {
        runCatching {
            org.bytedeco.javacpp.Pointer.deallocateReferences()
        }
        runCatching {
            org.bytedeco.javacpp.Pointer.trimMemory()
        }
        if (Platform.isLinux()) {
            runCatching {
                libc?.malloc_trim(0L)
            }
        } else if (Platform.isMac()) {
            runCatching {
                libc?.malloc_zone_pressure_relief(null, NativeLong(0L))
            }
        } else if (Platform.isWindows()) {
            runCatching {
                winUcrt?._heapmin()
            }
        }
    }
}
