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
        // Without the limit Skia's GPU cache keeps ~90 MB more of Direct3D memory while playing.
        default("skiko.gpu.resourceCacheLimit", (64L * 1024 * 1024).toString())
        default("compose.application.configure.swing.globals", "true")
        default("ORT_DISABLE_TELEMETRY", "1")
        // The resources directory of the packaged build, so BundledFontFile finds shipped files beside the
        // binary (Nucleus puts appResources under the executable dir or Contents/Resources on macOS, while
        // standalone/jpackage builds place them under resources/).
        default("compose.application.resources.dir", resolveResourcesDir(rootDir).absolutePath)
    }

    @Volatile private var heapDumped = false

    /**
     * Writes a heap dump the first time an [OutOfMemoryError] reaches a crash handler, to see what filled the
     * heap. GraalVM's own -XX:+HeapDumpOnOutOfMemoryError cannot be used: its path is fixed before `main`
     * runs (immutable option), and the working directory may be the read-only install directory. Only the
     * newest dump is kept, as each can be as large as the heap. Needs `--enable-monitoring=heapdump`.
     */
    fun dumpHeapOnOutOfMemory(throwable: Throwable) {
        if (!isNativeImage || heapDumped) return
        if (generateSequence(throwable) { it.cause }.take(16).none { it is OutOfMemoryError }) return
        heapDumped = true
        try {
            val dir = File(AppDirs.cacheDir, "heapdumps").apply { mkdirs() }
            dir.listFiles { file -> file.isFile && file.name.endsWith(".hprof") }?.forEach { it.delete() }
            val file = File(dir, "kittytune-oom-${System.currentTimeMillis()}.hprof")
            org.graalvm.nativeimage.VMRuntime.dumpHeap(file.absolutePath, true)
            System.err.println("KittyTune: heap dump written to ${file.absolutePath}")
        } catch (_: Throwable) {
            // Out of memory: nothing more to try.
        }
    }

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
