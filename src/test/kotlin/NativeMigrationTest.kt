package com.alananasss.kittytune.data

import com.alananasss.kittytune.data.network.GithubAsset
import com.alananasss.kittytune.data.network.GithubRelease
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NativeMigrationTest {
    private val asset = GithubAsset("KittyTune-x64.msi", "api", "download", "application/octet-stream", 1)
    private fun release(tag: String, draft: Boolean = false, prerelease: Boolean = false, assets: Boolean = true) =
        GithubRelease(tagName = tag, assets = if (assets) listOf(asset) else emptyList(), draft = draft, prerelease = prerelease)

    private fun newer(current: String, remote: String): Boolean {
        val a = current.split(".").map { it.toIntOrNull() ?: 0 }
        val b = remote.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (y != x) return y > x
        }
        return false
    }

    private val temp = kotlin.io.path.createTempDirectory("kitty-migration").toFile()

    @AfterTest fun cleanup() { temp.deleteRecursively() }

    @Test fun `native line starts at version 2`() {
        assertTrue(NativeMigration.isNativeVersion("v2.0.0"))
        assertTrue(NativeMigration.isNativeVersion("2.1.3"))
        assertFalse(NativeMigration.isNativeVersion("v1.9.0"))
        assertFalse(NativeMigration.isNativeVersion("garbage"))
        assertTrue(NativeMigration.isRunningJvmBuild("1.9.0"))
        assertFalse(NativeMigration.isRunningJvmBuild("2.0.0"))
    }

    @Test fun `picks the highest stable release, not the one flagged latest`() {
        // GitHub lists the bridge (still flagged latest) first; the native release must win anyway.
        val releases = listOf(release("v1.9.0"), release("v2.0.0"), release("v2.1.0", prerelease = true), release("v1.8.0"))
        assertEquals("v2.0.0", NativeMigration.pickNewestRelease(releases, "1.9.0", ::newer)?.versionName)
    }

    @Test fun `skips drafts, pre-releases, empty releases and older versions`() {
        val releases = listOf(release("v3.0.0", draft = true), release("v2.5.0", assets = false), release("v1.2.0"))
        assertNull(NativeMigration.pickNewestRelease(releases, "1.9.0", ::newer))
    }

    @Test fun `lists only this build's javacpp and skiko entries, then prunes their folders`() {
        val home = File(temp, "home")
        val cache = File(home, ".javacpp/cache").apply { mkdirs() }
        val ours = File(cache, "ffmpeg-7.1-1.5.11-linux-x86_64.jar").apply { mkdirs() }
        val oursHashed = File(cache, "ffmpeg-7.1-1.5.11-linux-x86_64-8d2798bd.jar").apply { mkdirs() }
        val foreign = File(cache, "opencv-4.9.0-1.5.10-linux-x86_64.jar").apply { mkdirs() }
        val hash = "a".repeat(64)
        val skiko = File(home, ".skiko").apply { mkdirs() }
        val ourSkiko = File(skiko, "skiko-linux-x64-$hash").apply { mkdirs() }
        val otherSkiko = File(skiko, "skiko-linux-x64-${"b".repeat(64)}").apply { mkdirs() }

        val classPath = listOf("/opt/kitty-tune/lib/app/ffmpeg-7.1-1.5.11-linux-x86_64.jar", "/opt/kitty-tune/lib/app/kittytune.jar")
            .joinToString(File.pathSeparator)
        val leftovers = NativeMigration.leftovers(home = home, classPath = classPath, javacppCacheDir = null, skikoHash = hash)

        val removed = leftovers.filter { !it.onlyIfEmpty }.map { it.path }.toSet()
        assertEquals(setOf(ours, oursHashed, ourSkiko), removed)
        assertEquals(
            listOf(cache, File(home, ".javacpp"), skiko),
            leftovers.filter { it.onlyIfEmpty }.map { it.path },
        )

        NativeMigration.removeNow(leftovers)
        assertFalse(ours.exists())
        assertFalse(ourSkiko.exists())
        assertTrue(foreign.exists(), "another application's JavaCPP cache stays")
        assertTrue(otherSkiko.exists(), "another application's Skiko stays")
        assertTrue(cache.exists() && skiko.exists(), "folders still in use are not pruned")
    }

    @Test fun `lists the platform jars' cache folders before JavaCPP has created them`() {
        val home = File(temp, "fresh")
        val cache = File(home, ".javacpp/cache")
        val classPath = listOf(
            "/opt/kitty-tune/lib/app/ffmpeg-6.1.1-1.5.10-linux-x86_64-8d2798bd.jar",
            "/opt/kitty-tune/lib/app/ffmpeg-6.1.1-1.5.10-b15a6816.jar",
            "/opt/kitty-tune/lib/app/kittytune.jar",
        ).joinToString(File.pathSeparator)
        val removed = NativeMigration.leftovers(home = home, classPath = classPath, javacppCacheDir = null, skikoHash = null)
            .filter { !it.onlyIfEmpty }.map { it.path }
        assertEquals(listOf(File(cache, "ffmpeg-6.1.1-1.5.10-linux-x86_64-8d2798bd.jar")), removed)
    }

    @Test fun `leftover list puts removals before pruning`() {
        val list = NativeMigration.writeLeftoverList(
            File(temp, "list.txt"),
            listOf(NativeMigration.Leftover(File(temp, "a")), NativeMigration.Leftover(File(temp, "b"), onlyIfEmpty = true)),
        )
        assertEquals(listOf("rm ${File(temp, "a").absolutePath}", "prune ${File(temp, "b").absolutePath}"), list.readLines())
    }
}
