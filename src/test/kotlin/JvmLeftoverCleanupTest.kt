package com.alananasss.kittytune.data

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class JvmLeftoverCleanupTest {
    @Test fun `removes listed leftovers inside javacpp and skiko only, then the list`() {
        val root = kotlin.io.path.createTempDirectory("kitty-cleanup").toFile()
        try {
            val home = File(root, "home")
            val data = File(home, ".config/KittyTune").apply { mkdirs() }
            val ours = File(home, ".javacpp/cache/ffmpeg-7.1-linux-x86_64.jar").apply { mkdirs() }
            val other = File(home, ".javacpp/cache/opencv.jar").apply { mkdirs() }
            val skiko = File(home, ".skiko/skiko-linux-x64-abc").apply { mkdirs() }
            val music = File(home, "Music").apply { mkdirs() }
            val list = File(data, "jvm-leftovers.txt")
            list.writeText(
                """
                rm ${ours.absolutePath}
                rm ${skiko.absolutePath}
                prune ${File(home, ".skiko").absolutePath}
                prune ${File(home, ".javacpp/cache").absolutePath}
                rm ${music.absolutePath}
                rm ${home.absolutePath}/.javacpp/../Music
                rm relative/path
                """.trimIndent()
            )
            JvmLeftoverCleanup.runOnce(dataDir = data, home = home)
            assertFalse(ours.exists())
            assertFalse(skiko.exists())
            assertFalse(File(home, ".skiko").exists(), "emptied .skiko is pruned")
            assertTrue(other.exists(), "unlisted entries stay")
            assertTrue(music.exists(), "nothing outside ~/.javacpp and ~/.skiko is ever removed")
            assertFalse(list.exists())
        } finally { root.deleteRecursively() }
    }
}
