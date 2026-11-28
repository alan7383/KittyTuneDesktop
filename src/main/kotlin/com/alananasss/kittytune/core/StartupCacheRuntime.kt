package com.alananasss.kittytune.core

import java.nio.file.Path
import java.nio.file.Files
import java.io.File
import java.lang.management.ManagementFactory
import java.security.MessageDigest
import java.util.HexFormat

internal fun managedStartupCachePath(): Path? = runCatching {
    val windows = System.getProperty("os.name").startsWith("Windows", true)
    val base = if (windows) Path.of(System.getenv("LOCALAPPDATA") ?: return null)
        else Path.of(System.getenv("HOME") ?: return null, ".cache")
    base.resolve("KittyTuneCache/startup-cache/current.aot").toAbsolutePath().normalize()
}.getOrNull()

internal fun startupCacheIdentity(
    jars: List<Path>, runtime: String, os: String, arch: String, options: List<String>,
): String {
    val digest = MessageDigest.getInstance("SHA-256")
    fun add(value: String) { digest.update(value.toByteArray(Charsets.UTF_8)); digest.update(0.toByte()) }
    listOf(runtime, os, arch).forEach(::add)
    for (jar in jars) {
        require(Files.isRegularFile(jar)) { "Expected a packaged JAR: $jar" }
        add(jar.fileName.toString())
        add(Files.size(jar).toString())
        add(Files.getLastModifiedTime(jar).toMillis().toString())
    }
    options.filter { (it.startsWith("-X") || it.startsWith("--")) &&
        !it.startsWith("-XX:AOT") && !it.startsWith("-Xlog:") }.forEach(::add)
    return HexFormat.of().formatHex(digest.digest())
}

internal data class StartupCacheRuntime(
    val helper: Path,
    val archive: Path,
    val identity: String,
    val linuxCommands: List<String> = emptyList(),
) {
    companion object {
        fun current(): StartupCacheRuntime? = runCatching {
            val os = System.getProperty("os.name")
            val windows = os.startsWith("Windows", true)
            if (!windows && !os.startsWith("Linux", true)) return null
            if (Runtime.version().feature() < 25 || java.lang.Boolean.getBoolean("kittytune.trainStartupCache")) return null
            if (listOf("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS").any { !System.getenv(it).isNullOrBlank() }) return null
            val options = ManagementFactory.getRuntimeMXBean().inputArguments
            val configured = options.lastOrNull { it.startsWith("-XX:AOTCache=") }?.substringAfter('=') ?: return null
            val archive = Path.of(configured).toAbsolutePath().normalize()
            val expected = managedStartupCachePath() ?: return null
            if (archive != expected) return null
            val app = Path.of(System.getProperty("jpackage.app-path") ?: return null)
            val helper = app.resolveSibling(if (windows) "KittyTuneCache.exe" else "KittyTuneCache")
            if (!Files.isExecutable(helper)) return null
            val commands = if (windows) emptyList() else listOf("setsid", "nice", "xvfb-run", "dbus-run-session").map { command ->
                System.getenv("PATH").orEmpty().split(File.pathSeparator).asSequence()
                    .map { Path.of(it).resolve(command) }.firstOrNull { Files.isExecutable(it) }?.toAbsolutePath()?.toString()
                    ?: return null
            }
            val home = Path.of(System.getProperty("java.home"))
            val modules = home.resolve("lib/modules")
            val runtime = listOf(System.getProperty("java.runtime.version"), System.getProperty("java.vm.version"),
                System.getProperty("java.vendor"), Files.size(modules).toString(), Files.getLastModifiedTime(modules).toMillis().toString()).joinToString("|")
            val jars = System.getProperty("java.class.path").split(File.pathSeparator).map(Path::of)
            StartupCacheRuntime(helper, archive, startupCacheIdentity(jars, runtime, os, System.getProperty("os.arch"), options), commands)
        }.getOrNull()
    }
}
