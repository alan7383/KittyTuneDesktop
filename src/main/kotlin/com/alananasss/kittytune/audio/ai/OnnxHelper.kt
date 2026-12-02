package com.alananasss.kittytune.audio.ai

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.util.Locale

/**
 * Manages native ONNX Runtime library execution provider dispatch.
 * DirectML on Windows provides out-of-the-box hardware acceleration via DirectX 12.
 * On Linux, ONNX Runtime runs via the bundled high-performance SIMD multi-threaded CPU engine
 * (100% autonomous, zero external package installations required).
 */
object OnnxHelper {

    private val lock = Any()
    @Volatile
    private var nativeLoaded = false
    @Volatile
    private var sharedEnv: OrtEnvironment? = null

    /**
     * Returns whether a native ONNX Runtime binary is available for the current OS/architecture
     * (either via `onnxruntime.native.path` or bundled in `onnxruntime` JAR resources) without
     * loading `OrtEnvironment`. Notably, `onnxruntime` 1.31.1 omits `osx-x64` (Intel macOS).
     */
    fun isNativeRuntimeAvailable(): Boolean {
        val nativePath = System.getProperty("onnxruntime.native.path")
        val jniLibName = System.mapLibraryName("onnxruntime4j_jni")
        val coreLibName = System.mapLibraryName("onnxruntime")
        if (!nativePath.isNullOrEmpty() &&
            File(nativePath, jniLibName).isFile &&
            File(nativePath, coreLibName).isFile
        ) {
            return true
        }
        val platformDir = currentOrtPlatformDir() ?: return false
        val loader = OnnxHelper::class.java.classLoader ?: Thread.currentThread().contextClassLoader
        return loader?.getResource("ai/onnxruntime/native/$platformDir/$jniLibName") != null
    }

    private fun currentOrtPlatformDir(): String? {
        val os = System.getProperty("os.name", "").lowercase(Locale.ROOT)
        val ortOs = when {
            os.contains("win") -> "win"
            os.contains("mac") || os.contains("darwin") -> "osx"
            os.contains("nux") || os.contains("nix") -> "linux"
            else -> return null
        }
        val arch = System.getProperty("os.arch", "").lowercase(Locale.ROOT)
        val ortArch = when {
            arch.startsWith("amd64") || arch.startsWith("x86_64") -> "x64"
            arch.startsWith("aarch64") || arch.startsWith("arm64") -> "aarch64"
            arch.startsWith("x86") -> "x86"
            else -> arch
        }
        return "$ortOs-$ortArch"
    }

    // No `init { ensureNativeLibrariesLoaded() }` here, and no eager call from the bootstrap: main()
    // touches this object at launch for disableNativeTelemetry(), and an init block turned that into
    // extracting onnxruntime.dll and creating an OrtEnvironment in every session, for a model most
    // installs have never downloaded. Every path that runs a model goes through
    // getOrInitEnvironment() or ensureNativeLibrariesLoaded(), which load the runtime on first use.

    private interface LibC : com.sun.jna.Library {
        fun setenv(name: String, value: String, overwrite: Int): Int
    }

    private interface Kernel32 : com.sun.jna.win32.StdCallLibrary {
        fun SetEnvironmentVariableW(lpName: com.sun.jna.WString, lpValue: com.sun.jna.WString): Boolean
    }

    /**
     * Disables ONNX Runtime's internal client telemetry.
     * On Linux, ONNX Runtime's telemetry attempts to parse /proc/self/cmdline using a C++ std::regex
     * ((.*)[ ]*.*[\n]*). In libstdc++, recursive backtracking on command lines exceeding 3,928 characters
     * (such as the JVM desktop classpath with 100+ JARs) recurses unbounded until thread stack overflow
     * (SIGSEGV 139).
     * Setting ORT_DISABLE_TELEMETRY=1 in the native C environment completely disables this routine.
     */
    fun disableNativeTelemetry() {
        runCatching {
            System.setProperty("ORT_DISABLE_TELEMETRY", "1")
            val os = System.getProperty("os.name", "").lowercase(Locale.ROOT)
            if (os.contains("win")) {
                val kernel32 = com.sun.jna.Native.load("kernel32", Kernel32::class.java)
                kernel32.SetEnvironmentVariableW(com.sun.jna.WString("ORT_DISABLE_TELEMETRY"), com.sun.jna.WString("1"))
            } else {
                val libc = com.sun.jna.Native.load("c", LibC::class.java)
                libc.setenv("ORT_DISABLE_TELEMETRY", "1", 1)
            }
        }
    }

    /**
     * Thread-safe global OrtEnvironment singleton. Guarantees single-instance initialization
     * and prevents concurrent CreateEnv race conditions in native ONNX Runtime.
     */
    fun getOrInitEnvironment(): OrtEnvironment {
        sharedEnv?.let { return it }
        return synchronized(lock) {
            sharedEnv ?: run {
                check(isNativeRuntimeAvailable()) {
                    "ONNX Runtime native library is not available for ${currentOrtPlatformDir() ?: "this platform"}"
                }
                disableNativeTelemetry()
                ensureNativeLibrariesLoaded()
                OrtEnvironment.getEnvironment().also {
                    runCatching { it.setTelemetry(false) }
                    sharedEnv = it
                }
            }
        }
    }

    /** Returns the shared [OrtEnvironment], or null cleanly when this platform lacks ONNX natives. */
    fun getOrNullEnvironment(): OrtEnvironment? {
        if (!isNativeRuntimeAvailable()) return null
        return runCatching { getOrInitEnvironment() }.getOrNull()
    }

    /**
     * Loads the ONNX Runtime native engine bundled in the `onnxruntime` jar and pre-warms its
     * environment.
     *
     * Never preload a distro `libonnxruntime.so` first: the Java JNI library is built against the
     * exact runtime version shipped in the jar. A system library with the same SONAME but another
     * version wins the dynamic-linker lookup and makes the JNI fail with errors such as
     * `version 'VERS_1.31.0' not found` (seen with a distro package providing 1.29.0). Letting the
     * ORT loader extract and load its own core and JNI libraries keeps the pair in sync.
     */
    fun ensureNativeLibrariesLoaded() {
        if (nativeLoaded) return
        synchronized(lock) {
            if (nativeLoaded) return
            disableNativeTelemetry()
            val nativePath = System.getProperty("onnxruntime.native.path")
            // The JNI library's platform file name: onnxruntime4j_jni.dll on Windows, lib…so on Linux.
            if (!nativePath.isNullOrEmpty() && !File(nativePath, System.mapLibraryName("onnxruntime4j_jni")).exists()) {
                System.clearProperty("onnxruntime.native.path")
            }
            if (!isNativeRuntimeAvailable()) return
            nativeLoaded = true
            // Pre-warm the environment safely on the caller thread under the lock
            runCatching {
                if (sharedEnv == null) {
                    sharedEnv = OrtEnvironment.getEnvironment().also {
                        runCatching { it.setTelemetry(false) }
                    }
                }
            }
        }
    }

    /**
     * Configures GPU acceleration on [sessionOpts] for the given [targetGpu].
     * DirectML is used on Windows (DirectX 12).
     *
     * @return The descriptive name of the acceleration provider attached, or null if CPU should be used.
     */
    fun applyGpuProvider(
        sessionOpts: OrtSession.SessionOptions,
        targetGpu: GpuDevice,
        gpuIndex: Int = 0,
        allowMigraphx: Boolean = false
    ): String? {
        val os = System.getProperty("os.name", "").lowercase(Locale.ROOT)

        if (os.contains("win")) {
            return try {
                sessionOpts.addDirectML(gpuIndex)
                "DirectML (GPU: ${targetGpu.name})"
            } catch (_: Throwable) {
                null
            }
        }

        return null
    }

    /**
     * MIGraphX is disabled on Linux to ensure 100% out-of-the-box compatibility
     * without multi-gigabyte ROCm dependencies or JIT kernel compilation freezes.
     */
    fun isMigraphxAvailable(): Boolean = false

    /**
     * DirectML is available natively on Windows via DirectX 12 out of the box.
     */
    fun isDirectMlAvailable(): Boolean {
        val os = System.getProperty("os.name", "").lowercase(Locale.ROOT)
        return os.contains("win")
    }
}
