package com.alananasss.kittytune.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LinuxWorkingSetTest {
    private fun entry(range: String, permissions: String, path: String, rss: Int, anonymous: Int, swap: Int?) = buildString {
        appendLine("$range $permissions 00000000 00:23 665416                     $path")
        appendLine("Size:               1024 kB")
        appendLine("Rss:            %8d kB".format(rss))
        appendLine("Pss:            %8d kB".format(rss))
        appendLine("Anonymous:      %8d kB".format(anonymous))
        appendLine("AnonHugePages:         0 kB")
        if (swap != null) appendLine("Swap:           %8d kB".format(swap))
        appendLine("SwapPss:               0 kB")
        appendLine("VmFlags: rd ex mr mw me sd")
    }

    private fun dropped(smaps: String) =
        LinuxWorkingSet.droppableRanges(smaps.byteInputStream()) { LinuxWorkingSet.isPermanent(it, "/opt/KittyTune") }

    @Test
    fun `clean code and data of the app are dropped`() {
        val smaps = entry("1000-3000", "r-xp", "/opt/KittyTune/KittyTune", 8, 0, 0) +
            entry("5000-6000", "r--p", "/usr/lib/libLLVM.so.23.1", 4, 0, 0)
        assertEquals(listOf(0x1000L..0x2fffL, 0x5000L..0x5fffL), dropped(smaps))
    }

    @Test
    fun `pages that exist only in memory are never dropped`() {
        assertTrue(dropped(entry("1000-3000", "r--p", "/opt/KittyTune/KittyTune", 8, 4, 0)).isEmpty(), "relocated")
        assertTrue(dropped(entry("1000-3000", "r--p", "/opt/KittyTune/KittyTune", 4, 0, 4)).isEmpty(), "swapped out")
        assertTrue(dropped(entry("1000-3000", "r--p", "/opt/KittyTune/KittyTune", 8, 0, null)).isEmpty(), "swap unknown")
    }

    @Test
    fun `writable, shared, anonymous and unloadable mappings are left alone`() {
        val smaps = entry("1000-3000", "rw-p", "/opt/KittyTune/KittyTune", 8, 0, 0) +
            entry("4000-5000", "r--s", "/opt/KittyTune/KittyTune", 4, 0, 0) +
            entry("6000-7000", "r--p", "", 4, 0, 0) +
            entry("8000-9000", "r--p", "/opt/KittyTune/fonts/kittytune_flex.ttf", 4, 0, 0) +
            entry("a000-b000", "r-xp", "/usr/lib/alsa-lib/libasound_module_pcm_pipewire.so", 4, 0, 0) +
            entry("c000-d000", "r-xp", "/home/me/libwidevinecdm.so", 4, 0, 0)
        assertTrue(dropped(smaps).isEmpty())
    }

    @Test
    fun `only the app's own directory counts as the app`() {
        assertTrue(LinuxWorkingSet.isPermanent("/opt/KittyTune/lib/libskiko-linux-x64.so", "/opt/KittyTune"))
        assertFalse(LinuxWorkingSet.isPermanent("/opt/KittyTuneOther/libskiko-linux-x64.so", "/opt/KittyTune"))
    }

    @Test
    fun `huge pages are refused to large writable anonymous mappings`() {
        val maps = """
            7f0000000000-7f0000400000 rw-p 00000000 00:00 0 
            7f0000500000-7f0000501000 rw-p 00000000 00:00 0 
            7f0000600000-7f0000a00000 ---p 00000000 00:00 0 
            55c6c11a5000-55c6c5ee2000 rw-p 00000000 00:00 0                          [heap]
            7f0001000000-7f0002000000 rw-p 00000000 00:23 10 /opt/KittyTune/KittyTune
            ffffffffff600000-ffffffffff601000 --xp 00000000 00:00 0                  [vsyscall]
        """.trimIndent()
        assertEquals(
            listOf(0x7f0000000000L..0x7f00003fffffL, 0x55c6c11a5000L..0x55c6c5ee1fffL),
            LinuxWorkingSet.hugePageCandidates(maps.byteInputStream()),
        )
    }

    @Test
    fun `only shared GTK buffers are window buffers`() {
        val maps = """
            7f0000000000-7f0000400000 rw-s 00000000 00:01 5 /memfd:gdk-wayland (deleted)
            7f0000500000-7f0000900000 rw-p 00000000 00:01 5 /memfd:gdk-wayland (deleted)
            7f0000a00000-7f0000b00000 rw-s 00000000 00:01 6 /memfd:pipewire-memfd (deleted)
        """.trimIndent()
        assertEquals(listOf(0x7f0000000000L..0x7f00003fffffL), LinuxWorkingSet.windowBuffers(maps.byteInputStream()))
    }
}
