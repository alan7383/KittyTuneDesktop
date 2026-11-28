package com.alananasss.kittytune.core

import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import java.util.concurrent.CancellationException

internal enum class StartupCacheStage { OFF, WAITING, RECORDING, ASSEMBLING, VERIFYING, READY, FAILED, UNAVAILABLE }

internal interface CacheProcessRunner : AutoCloseable {
    fun run(executable: Path, environment: Map<String, String>, directory: Path,
            stdout: Path, stderr: Path, cancelled: () -> Boolean): Int
}

internal class PreparedStartupCache(val archive: Path, val directory: Path, private val profileRoot: Path? = null,
    private val cacheOwner: Path = directory.parent, private val profileOwner: Path? = profileRoot?.parent) : AutoCloseable {
    override fun close() {
        removeStartupScratch(directory, cacheOwner, "prepare-")
        profileRoot?.let { removeStartupScratch(it, requireNotNull(profileOwner), "kt-startup-") }
    }
}

private fun removeStartupScratch(directory: Path, owner: Path, prefix: String) {
    val target = directory.toAbsolutePath().normalize()
    require(target.parent == owner.toAbsolutePath().normalize() &&
        target.fileName.toString().startsWith(prefix) && !Files.isSymbolicLink(target))
    repeat(3) { attempt ->
        val result = runCatching {
            if (Files.exists(target)) Files.walk(target).use { files ->
                files.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
            }
        }
        if (result.isSuccess) return
        if (attempt < 2) Thread.sleep(100)
        else System.err.println("Startup cache cleanup: ${result.exceptionOrNull()?.message}")
    }
}

internal class StartupCachePreparer(
    private val runtime: StartupCacheRuntime,
    private val runner: () -> CacheProcessRunner,
    private val inheritedEnvironment: Map<String, String> = System.getenv(),
    private val tempRoot: Path = Path.of(System.getProperty("java.io.tmpdir")),
) {
    fun prepare(cancelled: () -> Boolean, stage: (StartupCacheStage) -> Unit): PreparedStartupCache {
        fun checkCancelled() { if (cancelled() || Thread.currentThread().isInterrupted) throw CancellationException() }
        checkCancelled()
        val directory = Files.createTempDirectory(runtime.archive.parent, "prepare-")
        val scratch = Files.createTempDirectory(tempRoot, "kt-startup-")
        val candidate = directory.resolve("startup.aot")
        val configuration = directory.resolve("recording.aotconfig")
        val prepared = PreparedStartupCache(candidate, directory, scratch, runtime.archive.parent, tempRoot)
        val log = runtime.archive.parent.resolve("preparation.log")
        var complete = false
        try {
            Files.writeString(log, "")
            runner().use { process ->
                for ((mode, progress) in listOf("record" to StartupCacheStage.RECORDING,
                    "create" to StartupCacheStage.ASSEMBLING, "on" to StartupCacheStage.VERIFYING)) {
                    checkCancelled()
                    stage(progress)
                    val folder = Files.createDirectory(directory.resolve(mode))
                    val profile = Files.createDirectory(scratch.resolve(mode))
                    val environment = workerEnvironment(profile)
                    val flags = mutableListOf("-XX:AOTMode=$mode", "-Dkittytune.trainStartupCache=true", "-Xlog:aot=info",
                        "-Duser.home=${profile.resolve("home")}", "-Djava.io.tmpdir=${profile.resolve("temp")}")
                    if (mode != "on") flags += "-XX:AOTConfiguration=$configuration"
                    if (mode != "record") flags += "-XX:AOTCache=$candidate"
                    require(flags.none { '"' in it }) { "A JVM option contains an unsupported quote" }
                    environment["JAVA_TOOL_OPTIONS"] = flags.joinToString(" ") { "\"$it\"" }
                    val stdout = folder.resolve("stdout.log")
                    val stderr = folder.resolve("stderr.log")
                    val code = process.run(runtime.helper, environment, folder, stdout, stderr, cancelled)
                    val output = listOf(stdout, stderr).joinToString("\n") { if (Files.exists(it)) Files.readString(it) else "" }
                    Files.writeString(log, "\n=== $mode ===\n${output.takeLast(128 * 1024)}", java.nio.file.StandardOpenOption.APPEND)
                    checkCancelled()
                    check(code == 0) { "$mode exited with code $code" }
                    if (mode != "create") check("KittyTune startup cache training finished" in output) { "Training window did not finish" }
                    if (mode == "on") {
                        val normalized = output.replace('\\', '/')
                        check("Opened AOT cache ${candidate.toString().replace('\\', '/')}." in normalized &&
                            "Using AOT-linked classes: true" in output) { "The candidate cache was not loaded" }
                    }
                }
            }
            checkCancelled()
            check(Files.isRegularFile(candidate) && Files.size(candidate) > 0) { "No archive was produced" }
            complete = true
            return prepared
        } finally {
            if (!complete) prepared.close()
        }
    }

    private fun workerEnvironment(profile: Path): MutableMap<String, String> {
        val allowed = setOf("PATH", "SystemRoot", "SYSTEMROOT", "WINDIR", "SystemDrive", "SYSTEMDRIVE", "COMSPEC", "ComSpec",
            "PATHEXT", "OS", "NUMBER_OF_PROCESSORS", "PROCESSOR_ARCHITECTURE", "LANG", "TZ", "LD_LIBRARY_PATH", "LD_PRELOAD",
            "FONTCONFIG_FILE", "FONTCONFIG_PATH", "XDG_DATA_DIRS", "GSETTINGS_SCHEMA_DIR", "NIX_LD", "NIX_LD_LIBRARY_PATH")
        val windows = System.getProperty("os.name").startsWith("Windows")
        val windowsAllowed = allowed.map { it.uppercase(java.util.Locale.ROOT) }.toSet()
        val environment = inheritedEnvironment.filterKeys {
            (if (windows) it.uppercase(java.util.Locale.ROOT) in windowsAllowed else it in allowed) || it.startsWith("LC_")
        }.toMutableMap()
        val locations = mapOf("APPDATA" to "roaming", "LOCALAPPDATA" to "local", "HOME" to "home", "USERPROFILE" to "home",
            "TEMP" to "temp", "TMP" to "temp", "TMPDIR" to "temp", "XDG_CONFIG_HOME" to "config", "XDG_CACHE_HOME" to "cache",
            "XDG_DATA_HOME" to "data", "XDG_RUNTIME_DIR" to "runtime", "ProgramData" to "program-data",
            "ALLUSERSPROFILE" to "program-data", "PUBLIC" to "public", "OneDrive" to "home", "ProgramFiles" to "program-files")
        locations.forEach { (key, relative) ->
            val target = profile.resolve(relative)
            Files.createDirectories(target)
            environment[key] = target.toString()
        }
        if (!System.getProperty("os.name").startsWith("Windows")) {
            Files.setPosixFilePermissions(profile.resolve("runtime"), java.nio.file.attribute.PosixFilePermissions.fromString("rwx------"))
        }
        val data = profile.resolve("roaming/KittyTune")
        Files.createDirectories(data)
        Files.writeString(data.resolve("prefs.json"), """{"has_completed_setup":true,"protected_tracks_announced":true,"audio_cache_remux_version":2,"background_playback_shortcuts":false,"discord_rpc_enabled":false,"startup_cache_enabled":false,"proxy_enabled":true,"proxy_host":"127.0.0.1","proxy_port":9,"proxy_type":"HTTP"}""")
        Files.writeString(data.resolve("soundtune_auth.json"), """{"is_guest_mode":true}""")
        Files.writeString(data.resolve("kitty_pet.json"), """{"announced":true}""")
        Files.writeString(data.resolve("whats_new.json"), """{"seen":"2026-11-together"}""")
        return environment
    }
}
