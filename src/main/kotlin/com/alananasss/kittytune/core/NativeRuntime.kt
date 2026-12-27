package com.alananasss.kittytune.core

import java.io.File

/**
 * The ahead-of-time compiled build (GraalVM native image), where there is no JDK beside the program and
 * no jar to unpack libraries from.
 *
 * Native libraries (ffmpeg, the JavaCPP runtime, SQLite, JNA, Skia) are shipped next to the executable
 * instead of inside it: embedded, they would sit in the image heap as byte arrays that Windows charges
 * as private memory for the whole run, only to be copied to a cache directory and loaded from there.
 * Every library is told here to load from that directory, before anything has had a chance to look.
 *
 * Does nothing on the JVM.
 */
object NativeRuntime {

    /** True in the native executable, false on the JVM. A constant in the image (see [NativeImageFlag]). */
    val isNativeImage: Boolean get() = NativeImageFlag.ACTIVE

    /** The directory of the executable, which holds the native libraries and the JDK's data files. */
    val appDir: File? by lazy {
        if (!isNativeImage) return@lazy null
        ProcessHandle.current().info().command().orElse(null)?.let { File(it).absoluteFile.parentFile }
    }

    /**
     * First statement of `main`: AWT, Skia, JNA and JavaCPP read these properties once, the first time
     * they are used. Properties passed on the command line keep precedence.
     */
    fun configure() {
        if (!isNativeImage) return
        val rootDir = appDir ?: return
        val dir = rootDir.absolutePath
        fun default(key: String, value: String) {
            if (System.getProperty(key) == null) System.setProperty(key, value)
        }
        // AWT finds its fonts configuration and jawt.dll under java.home, the executable's directory here.
        default("java.home", dir)
        resolveSkikoLibraryDir(rootDir)?.let { default("skiko.library.path", it.absolutePath) }
        // JavaCPP (ffmpeg, onnx, tflite) tries the library path before its jar resources, which are not
        // in the image when extracted alongside the binary. Only then: the library path also holds the
        // system's directories, and on Linux it would pick the distribution's libavutil.so (another
        // ffmpeg major) over the one the image carries, and fail to find its JNI library beside it.
        val libraryDirs = listOf(File(rootDir, "bin"), File(rootDir, "lib"), rootDir)
        if (libraryDirs.any { hasLibraryWithPrefix(it, "jniavutil", "libjniavutil") }) {
            default("org.bytedeco.javacpp.pathsFirst", "true")
        }
        val existingLibraryPath = System.getProperty("java.library.path")
            ?.split(File.pathSeparatorChar)
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        val libraryPath = (listOfNotNull(
            File(rootDir, "bin").takeIf { it.isDirectory }?.absolutePath,
            File(rootDir, "lib").takeIf { it.isDirectory }?.absolutePath,
            dir,
        ) + existingLibraryPath).distinct().joinToString(File.pathSeparator)
        System.setProperty("java.library.path", libraryPath)
        findLibraryDir(libraryDirs, "sqlitejdbc", "libsqlitejdbc")?.let {
            default("org.sqlite.lib.path", it.absolutePath)
            default("org.sqlite.lib.name", System.mapLibraryName("sqlitejdbc"))
        }
        // ONNX Runtime (AI detection) loads onnxruntime and its JNI library from here instead of its jar
        // when extracted alongside the binary.
        findLibraryDir(libraryDirs, "onnxruntime", "libonnxruntime")?.let {
            default("onnxruntime.native.path", it.absolutePath)
        }
        findLibraryDir(libraryDirs, "jnidispatch", "libjnidispatch")?.let {
            default("jna.boot.library.path", it.absolutePath)
            default("jna.nounpack", "true")
        }
        default("jna.nosys", "true")
        // The JVM build passes these as launcher options (build.gradle.kts, compose.desktop jvmArgs). An
        // option given to native-image only applies while the image is built, so they are set here.
        // Without the limit Skia's GPU cache holds onto large Direct3D/ANGLE backing pools while playing.
        // 16 MB was too small: Skia evicted and rebuilt its textures on every frame, so each frame of the playing
        // seek bar cost ~4.5 ms of main-thread CPU instead of ~2.5 (11.7 % -> 6.5 % of a core while playing, the
        // window focused), for no saving in private memory (136 vs 133 MB after 3 minutes). 32 MB holds them.
        default("skiko.gpu.resourceCacheLimit", (32L * 1024 * 1024).toString())
        default("compose.application.configure.swing.globals", "true")
        default("ORT_DISABLE_TELEMETRY", "1")
        // ktor's spare network buffers: a megabyte is kept in any case, this is the second level (4 MB) behind it.
        default("kotlinx.io.pool.size.bytes", "0")
        // The resources directory of the packaged build, so BundledFontFile finds shipped files beside the
        // binary (Nucleus puts appResources under the executable dir or Contents/Resources on macOS, while
        // standalone/jpackage builds place them under resources/).
        default("compose.application.resources.dir", resolveResourcesDir(rootDir).absolutePath)
    }

    @Volatile private var oomDumped = false

    private val heapDumpDir: File get() = File(AppDirs.cacheDir, "heapdumps")

    /**
     * Writes a heap dump the first time an [OutOfMemoryError] reaches a crash handler, to see what filled the
     * heap. GraalVM's own -XX:+HeapDumpOnOutOfMemoryError cannot be used: its path is fixed before `main`
     * runs (immutable option), and the working directory may be the read-only install directory.
     */
    fun dumpHeapOnOutOfMemory(throwable: Throwable) {
        if (!isNativeImage || oomDumped) return
        if (generateSequence(throwable) { it.cause }.take(16).none { it is OutOfMemoryError }) return
        oomDumped = true
        try {
            writeHeapDump("oom")
        } catch (_: Throwable) {
            // Out of memory: nothing more to try.
        }
    }

    /**
     * The live heap normally stays near 70-90 MB. When it stays above [HEAP_WATCH_DEFAULT_MB] after a full
     * collection, something is accumulating: one heap dump is written then, long before the ceiling, so the
     * leak can be found without the app having to crash first. Checked once a minute (one subtraction while
     * below the threshold); stops after the dump. `KITTYTUNE_HEAP_DUMP_MB` changes the threshold, 0 turns
     * it off. Dumps older than two weeks are removed.
     */
    fun startHeapWatch() {
        if (!isNativeImage) return
        val thresholdMb = System.getenv("KITTYTUNE_HEAP_DUMP_MB")?.toLongOrNull() ?: HEAP_WATCH_DEFAULT_MB
        Thread({
            runCatching {
                val cutoff = System.currentTimeMillis() - 14L * 24 * 60 * 60 * 1000
                heapDumpDir.listFiles { file -> file.isFile && file.lastModified() < cutoff }?.forEach { it.delete() }
            }
            if (thresholdMb <= 0) return@Thread
            val threshold = thresholdMb * 1024 * 1024
            val runtime = Runtime.getRuntime()
            fun used() = runtime.totalMemory() - runtime.freeMemory()
            try {
                while (true) {
                    Thread.sleep(60_000)
                    if (used() < threshold) continue
                    System.gc()
                    if (used() < threshold) continue
                    writeHeapDump("large")
                    return@Thread
                }
            } catch (_: InterruptedException) {
            } catch (_: Throwable) {
                // A diagnostic must never take the app down.
            }
        }, "kittytune-heap-watch").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
            start()
        }
    }

    /** One dump per [reason] is kept: each can be as large as the heap. Needs `--enable-monitoring=heapdump`. */
    private fun writeHeapDump(reason: String) {
        val dir = heapDumpDir.apply { mkdirs() }
        dir.listFiles { file -> file.isFile && file.name.startsWith("kittytune-$reason-") }?.forEach { it.delete() }
        val runtime = Runtime.getRuntime()
        val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
        val file = File(dir, "kittytune-$reason-${usedMb}mb-${System.currentTimeMillis()}.hprof")
        org.graalvm.nativeimage.VMRuntime.dumpHeap(file.absolutePath, true)
        System.err.println("KittyTune: heap dump ($reason, $usedMb MB in use) written to ${file.absolutePath}")
    }

    private const val HEAP_WATCH_DEFAULT_MB = 300L

    /**
     * Resolves the directory containing shipped app resources (`fonts/`): checks `resources/` first,
     * then the executable directory itself (used by Nucleus `copyGraalvmAppResources`), then macOS
     * `Contents/Resources`.
     */
    internal fun resolveResourcesDir(rootDir: File): File =
        listOfNotNull(
            File(rootDir, "resources").takeIf { File(it, "fonts").isDirectory },
            rootDir.takeIf { File(it, "fonts").isDirectory },
            rootDir.parentFile?.let { File(it, "Resources") }?.takeIf { File(it, "fonts").isDirectory },
        ).firstOrNull() ?: File(rootDir, "resources")

    /**
     * Returns the directory containing the bundled Skiko shared library for the active layout:
     * Nucleus places Skiko in `bin/` on Windows and `lib/` on Linux/macOS, while standalone builds
     * place it next to the executable.
     */
    internal fun resolveSkikoLibraryDir(rootDir: File): File? =
        listOf(File(rootDir, "bin"), File(rootDir, "lib"), rootDir).firstOrNull { candidate ->
            hasLibraryWithPrefix(candidate, "skiko", "libskiko")
        }

    private fun findLibraryDir(dirs: List<File>, vararg prefixes: String): File? =
        dirs.firstOrNull { hasLibraryWithPrefix(it, *prefixes) }

    internal fun hasLibraryWithPrefix(dir: File, vararg prefixes: String): Boolean =
        dir.isDirectory && dir.listFiles()?.any { file ->
            file.isFile && prefixes.any { prefix -> file.name.startsWith(prefix) }
        } == true
}

/**
 * Initialized while the image is built (`--initialize-at-build-time`, in this jar's
 * `META-INF/native-image`), where GraalVM sets the property: the field is a constant in the executable,
 * so code behind `if (!ACTIVE)` (the JVM-only ways of loading bundled files) is removed from it,
 * together with the resources it names. On the JVM the property is absent and the field false.
 */
object NativeImageFlag {
    @JvmField
    val ACTIVE: Boolean = System.getProperty("org.graalvm.nativeimage.imagecode") != null
}

/** Replaced in the native image with Platform.includedIn(LINUX) so non-Linux targets fold Linux-only services out. */
internal fun isLinuxPlatform(): Boolean = System.getProperty("os.name").lowercase().contains("linux")

/**
 * Creates a bounded daemon thread pool whose idle workers expire after [keepAliveSeconds],
 * releasing per-thread committed stacks (`~1 MB` each on Windows) when background subsystems go idle.
 */
internal fun newBoundedDaemonExecutor(
    name: String,
    maxThreads: Int,
    keepAliveSeconds: Long = 30L,
): java.util.concurrent.ThreadPoolExecutor {
    val seq = java.util.concurrent.atomic.AtomicInteger(1)
    return java.util.concurrent.ThreadPoolExecutor(
        maxThreads,
        maxThreads,
        keepAliveSeconds,
        java.util.concurrent.TimeUnit.SECONDS,
        java.util.concurrent.LinkedBlockingQueue(),
    ) { task ->
        val threadName = if (maxThreads == 1) name else "$name-${seq.getAndIncrement()}"
        Thread(task, threadName).apply { isDaemon = true }
    }.apply {
        allowCoreThreadTimeOut(true)
    }
}
