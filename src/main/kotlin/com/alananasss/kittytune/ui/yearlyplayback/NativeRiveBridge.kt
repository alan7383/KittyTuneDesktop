package com.alananasss.kittytune.ui.yearlyplayback

import com.alananasss.kittytune.core.NativeRuntime
import com.alananasss.kittytune.ui.theme.BundledFontFile
import com.alananasss.kittytune.utils.Logger
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Minimal JNI bridge to `libkittytune_rive` (Rive C++ runtime + OpenGL/ANGLE on Windows/Linux
 * and Metal on macOS).
 *
 * Designed for zero-copy rendering directly inside Nucleus Tao's active GPU render context
 * via `TaoOpenGlRenderContext.withContextCurrent` or `TaoMetalRenderContext.runOnGpuThread`,
 * without creating a secondary display context or reading pixels back through the CPU.
 */
object NativeRiveBridge {
    private const val TAG = "NativeRiveBridge"

    private val loadAttempted = AtomicBoolean(false)
    private val fontRegistered = AtomicBoolean(false)
    private val systemFontsPreloaded = AtomicBoolean(false)

    @Volatile
    var isAvailable: Boolean = false
        private set

    fun ensureLoaded(): Boolean {
        if (isAvailable) return true
        if (!loadAttempted.compareAndSet(false, true)) return isAvailable

        val osName = System.getProperty("os.name").orEmpty().lowercase()
        val mappedName = System.mapLibraryName("kittytune_rive")
        val platformCandidate = when {
            osName.contains("win") -> "libkittytune_rive.dll"
            osName.contains("mac") || osName.contains("darwin") -> "libkittytune_rive.dylib"
            else -> "libkittytune_rive.so"
        }
        val candidates = listOf(mappedName, platformCandidate).distinct()

        // 1. Standard java.library.path (e.g. packaged app directory beside executable).
        runCatching {
            System.loadLibrary("kittytune_rive")
            isAvailable = true
            return true
        }

        // 2. Packaged native directories and local build outputs.
        val localPaths = buildList {
            for (name in candidates) {
                NativeRuntime.appDir?.let { appDir ->
                    add(File(appDir, name))
                    add(File(File(appDir, "lib"), name))
                    add(File(File(appDir, "bin"), name))
                }
                add(File(name))
                add(File("native", name))
                add(File("build/native-rive-win", name))
                add(File("build/native-rive-linux", name))
                add(File("build/native-rive-mac", name))
                add(File("build/generated/native-resources/native", name))
            }
        }
        for (file in localPaths) {
            if (file.isFile && runCatching { System.load(file.absolutePath) }.isSuccess) {
                isAvailable = true
                return true
            }
        }

        // 3. Bundled classpath resource `/native/libkittytune_rive.*` (matches AudioProcessors.kt).
        for (name in candidates) {
            val stream = NativeRiveBridge::class.java.getResourceAsStream("/native/$name") ?: continue
            val loaded = runCatching {
                val tempDir = File(System.getProperty("java.io.tmpdir"), "kittytune-rive-native").apply {
                    mkdirs()
                }
                val outFile = File(tempDir, name)
                val bytes = stream.use { it.readBytes() }
                val needsWrite = !outFile.exists() ||
                    outFile.length() != bytes.size.toLong() ||
                    !runCatching { outFile.readBytes().contentEquals(bytes) }.getOrDefault(false)
                if (needsWrite) {
                    runCatching { Files.write(outFile.toPath(), bytes) }
                }
                System.load(outFile.absolutePath)
                true
            }.getOrDefault(false)
            if (loaded) {
                isAvailable = true
                return true
            }
        }

        Logger.e(TAG, "libkittytune_rive native library not found; falling back to Compose stage")
        return false
    }

    fun registerBundledFallbackFontOnce() {
        if (!isAvailable || !fontRegistered.compareAndSet(false, true)) return
        runCatching {
            val bytes = BundledFontFile.kittyTuneFlex?.takeIf { it.isFile }?.readBytes() ?: return
            nativeRegisterFallbackFont(bytes)
        }
    }

    fun preloadSystemFallbackFontsOnce() {
        if (!isAvailable || !systemFontsPreloaded.compareAndSet(false, true)) return
        runCatching { nativePreloadSystemFallbackFonts() }
    }

    external fun nativeCreateOnCurrentGlContext(): Long

    external fun nativeCreateOnMetalDevice(metalDevicePtr: Long): Long

    external fun nativePreloadSystemFallbackFonts()

    external fun nativeRegisterFallbackFont(fontBytes: ByteArray): Boolean

    external fun nativeResizeTargetTexture(handle: Long, width: Int, height: Int): Int

    external fun nativeResizeMetalTargetTexture(handle: Long, width: Int, height: Int): Long

    external fun nativeLoadRivBytes(handle: Long, rivBytes: ByteArray): Boolean

    external fun nativeListImageAssetNames(handle: Long): String

    external fun nativeSetImagePixelsRgba(
        handle: Long,
        assetName: String,
        width: Int,
        height: Int,
        rgbaPremulBytes: ByteArray,
    ): Boolean

    external fun nativeSelectArtboard(handle: Long, artboardName: String): Boolean

    external fun nativeSetTextRun(handle: Long, key: String, value: String)

    external fun nativeSetBoolean(handle: Long, name: String, value: Boolean)

    external fun nativePointerEvent(handle: Long, action: Int, normX: Float, normY: Float): String

    external fun nativeRenderToTarget(handle: Long, dtSeconds: Float): String

    external fun nativeDestroy(handle: Long)
}
