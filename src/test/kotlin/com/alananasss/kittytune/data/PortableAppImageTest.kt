package com.alananasss.kittytune.data
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PortableAppImageTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun onlyTheRunningMountedKittyTuneQualifies() {
        val mount = tmp.newFolder("AppDir")
        val actual = File(mount, "opt/kitty-tune/KittyTune").apply { parentFile.mkdirs(); writeText("bin") }
        val target = tmp.newFile("My Player.AppImage")
        assertEquals(target.canonicalFile, runningAppImage(target.path, mount.path, actual))
        assertNull(runningAppImage(target.path, mount.path, tmp.newFile("other")))
        assertNull(runningAppImage(null, mount.path, actual))
    }

    @Test fun replacementPreservesPathAndExecutePermission() {
        val target = tmp.newFile("My Player.AppImage").apply { writeText("old"); setExecutable(true) }
        val update = tmp.newFile("download.AppImage").apply { writeText("new bytes") }
        org.junit.Assume.assumeTrue(target.canExecute() && java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix"))
        replacePortableImage(target, update, update.length())
        assertEquals("new bytes", target.readText())
        assertTrue(target.canExecute())
        assertEquals("new bytes", update.readText())
    }

    @Test fun incompleteCopyLeavesOriginalAlone() {
        val target = tmp.newFile("Original.AppImage").apply { writeText("old"); setExecutable(true) }
        val update = tmp.newFile("download.AppImage").apply { writeText("short") }
        assertTrue(runCatching { replacePortableImage(target, update, 100L) }.isFailure)
        assertEquals("old", target.readText())
    }
}
