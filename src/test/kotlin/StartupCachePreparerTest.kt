package com.alananasss.kittytune.core

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CancellationException

class StartupCachePreparerTest {
    @get:Rule val temp = TemporaryFolder()
    private val modes = mutableListOf<String>()
    private val environments = mutableListOf<Map<String, String>>()
    private var closed = false
    private var rejectValidation = false
    private var wrongArchive = false
    private var afterRecord: () -> Unit = {}
    private val runner = object : CacheProcessRunner {
        override fun run(executable: Path, environment: Map<String, String>, directory: Path,
                         stdout: Path, stderr: Path, cancelled: () -> Boolean): Int {
            val flags = environment.getValue("JAVA_TOOL_OPTIONS")
            val mode = Regex("AOTMode=([a-z]+)").find(flags)!!.groupValues[1]
            modes += mode
            environments += environment
            val output = when (mode) {
                "record" -> { afterRecord(); "KittyTune startup cache training finished" }
                "create" -> {
                    val archive = Regex("\"-XX:AOTCache=([^\"]+)\"").find(flags)!!.groupValues[1]
                    Files.writeString(Path.of(archive), "fake cache for protocol test")
                    "assembly completed"
                }
                else -> {
                    val archive = if (wrongArchive) "/some/other/cache.aot" else
                        Regex("\"-XX:AOTCache=([^\"]+)\"").find(flags)!!.groupValues[1]
                    "KittyTune startup cache training finished\nOpened AOT cache $archive.\nUsing AOT-linked classes: true"
                }
            }
            Files.writeString(stdout, output)
            Files.writeString(stderr, "")
            return if (mode == "on" && rejectValidation) 1 else 0
        }
        override fun close() { closed = true }
    }
    private fun preparer(): StartupCachePreparer {
        val cache = temp.newFolder("cache").toPath()
        return StartupCachePreparer(StartupCacheRuntime(cache.resolve("helper"), cache.resolve("current.aot"), "test"),
            { runner }, mapOf("PATH" to "/usr/bin", "SPOTIFY_TOKEN" to "secret", "APPDATA" to "/real/profile"),
            temp.root.toPath())
    }

    @Test fun onlyACompleteStrictlyValidatedCacheIsReturned() {
        preparer().prepare({ false }, {}).use { assertTrue(Files.isRegularFile(it.archive)) }
        assertEquals(listOf("record", "create", "on"), modes)
        assertTrue(closed)
    }

    @Test fun workerProfilesNeverInheritAccountsOrTokens() {
        preparer().prepare({ false }, {}).use {
            assertEquals(3, environments.size)
            for (environment in environments) {
                assertFalse(environment.containsKey("SPOTIFY_TOKEN"))
                assertNotEquals("/real/profile", environment["APPDATA"])
                val auth = Path.of(environment.getValue("APPDATA"), "KittyTune", "soundtune_auth.json")
                assertTrue(Files.readString(auth).contains("\"is_guest_mode\":true"))
                assertTrue(environment.getValue("JAVA_TOOL_OPTIONS").contains("-Dkittytune.trainStartupCache=true"))
            }
        }
    }

    @Test fun cancelledTrainingNeverContinuesToAssembly() {
        var cancelled = false
        afterRecord = { cancelled = true }
        val result = runCatching { preparer().prepare({ cancelled }, {}) }
        assertTrue(result.exceptionOrNull() is CancellationException)
        assertEquals(listOf("record"), modes)
        assertTrue(closed)
    }

    @Test fun failedStrictValidationNeverProducesAReadyCache() {
        rejectValidation = true
        assertTrue(runCatching { preparer().prepare({ false }, {}) }.isFailure)
        assertEquals(listOf("record", "create", "on"), modes)
        assertTrue(closed)
    }

    @Test fun validationOfSomeOtherArchiveDoesNotApproveTheCandidate() {
        wrongArchive = true
        assertTrue(runCatching { preparer().prepare({ false }, {}) }.isFailure)
        assertTrue(closed)
    }
}
