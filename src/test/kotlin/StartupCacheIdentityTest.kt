package com.alananasss.kittytune.core

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime

class StartupCacheIdentityTest {
    @get:Rule val temp = TemporaryFolder()
    private fun input(name: String): Path = temp.newFolder(name).toPath().resolve("app.jar").also {
        Files.writeString(it, "same app")
        Files.setLastModifiedTime(it, FileTime.fromMillis(1_700_000_000_000))
    }
    private fun identity(jar: Path, version: String = "25.0.5.1", flags: List<String> = listOf("-Xmx512m")) =
        startupCacheIdentity(listOf(jar), version, "Linux", "amd64", flags)

    @Test fun relocationPreservingJarsDoesNotInvalidateTheCache() {
        assertEquals(identity(input("first")), identity(input("second")))
    }

    @Test fun replacedOrRetimestampedJarsInvalidateTheCache() {
        val jar = input("image")
        val old = identity(jar)
        Files.setLastModifiedTime(jar, FileTime.fromMillis(1_700_000_060_000))
        assertNotEquals(old, identity(jar))
    }

    @Test fun runtimeAndVmCompatibilityFlagsInvalidateTheCache() {
        val jar = input("image")
        val old = identity(jar)
        assertNotEquals(old, identity(jar, version = "26"))
        assertNotEquals(old, identity(jar, flags = listOf("-Xmx1024m")))
    }

    @Test fun productionAndTemporaryWorkerOptionsShareAnIdentity() {
        val jar = input("image")
        assertEquals(
            identity(jar, flags = listOf("-Xmx512m", "-XX:AOTMode=auto", "-XX:AOTCache=/cache/current.aot")),
            identity(jar, flags = listOf("-Xmx512m", "-XX:AOTMode=record", "-XX:AOTConfiguration=/tmp/config",
                "-Duser.home=/tmp/guest", "-Dkittytune.trainStartupCache=true", "-Xlog:aot=info")),
        )
    }
}
