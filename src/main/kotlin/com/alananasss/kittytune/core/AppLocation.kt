package com.alananasss.kittytune.core

import java.io.File

/**
 * Where the running KittyTune is installed.
 *
 * KittyTune ships as a GraalVM native executable on every system: there is no bundled JVM, no jpackage
 * launcher and no `jpackage.app-path` any more. The executable is the process itself, and everything else
 * (the libraries in `bin/` / `lib/`, the macOS bundle around it) is found from there.
 *
 * A development run (`./gradlew run`) is a plain JVM: then there is no installation, and the callers that
 * would touch one (updates, protocol registration, launcher icons) leave it alone.
 */
object AppLocation {
    private val os = System.getProperty("os.name").lowercase()

    /** True for `./gradlew run` and the tests: a JVM, not the shipped executable. */
    val isDevRun: Boolean get() = !NativeRuntime.isNativeImage

    /** The KittyTune executable, or null in a development run. */
    val executable: File? by lazy {
        if (isDevRun) return@lazy null
        runCatching { ProcessHandle.current().info().command().orElse(null) }.getOrNull()
            ?.let { File(it).absoluteFile }
            ?.takeIf { it.isFile }
    }

    /** The directory of the executable: the installation root on Windows and Linux, `Contents/MacOS` on macOS. */
    val appDir: File? get() = executable?.parentFile

    /** The `.app` bundle on macOS (`/Applications/KittyTune.app`), or null elsewhere and in a development run. */
    val macBundle: File? by lazy {
        if (!os.contains("mac")) return@lazy null
        generateSequence(executable) { it.parentFile }.firstOrNull { it.name.endsWith(".app") && File(it, "Contents/Info.plist").isFile }
    }

    /** Whether the installation lives in the read-only Nix store, where updates are declarative. */
    val isInNixStore: Boolean get() = executable?.path?.contains("/nix/store") == true
}
