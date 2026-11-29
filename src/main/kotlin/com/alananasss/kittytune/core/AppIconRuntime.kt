package com.alananasss.kittytune.core

import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import kotlin.math.roundToInt

/**
 * The part of the icon switch that applies to the process while it runs, as opposed to what
 * [AppIconInstaller] writes to disk for launchers.
 *
 * The windows take their icon from Nucleus' `icon` parameter. The macOS Dock does not read window icons:
 * it shows the application image, set here through AppKit (`NSApplication.applicationIconImage`), since
 * AWT's `Taskbar` is not there to do it any more.
 */
object AppIconRuntime {

    private val isMacOs = System.getProperty("os.name").startsWith("Mac", ignoreCase = true)

    fun applyMacDockIcon(variantKey: String) {
        if (!isMacOs) return
        val source = load(variantKey) ?: return
        runCatching {
            val image = IconEncoders.macOsIcon(source, maxOf(source.width, source.height).coerceAtMost(512))
            val png = java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(image, "png", it) }.toByteArray()
            MacDockIcon.set(png)
        }.onFailure { com.alananasss.kittytune.utils.Logger.w("AppIconRuntime", "Dock icon failed: $it") }
    }

    fun loadAppPainter(variantKey: String): androidx.compose.ui.graphics.painter.Painter? =
        load(variantKey)?.let { source ->
            val image = if (isMacOs) IconEncoders.macOsIcon(source, 256) else source
            androidx.compose.ui.graphics.painter.BitmapPainter(image.toComposeImageBitmap())
    }

    private fun load(variantKey: String): BufferedImage? = runCatching {
        (Thread.currentThread().contextClassLoader ?: AppIconRuntime::class.java.classLoader)
            ?.getResourceAsStream(AppIconVariants.resourcePath(variantKey))
            ?.use { IconEncoders.decode(it.readBytes()) }
    }.getOrNull()

    fun loadPreviewPainter(variantKey: String): androidx.compose.ui.graphics.painter.Painter? =
        load(variantKey)?.let { androidx.compose.ui.graphics.painter.BitmapPainter(it.toComposeImageBitmap()) }

    /**
     * Loads a variant icon specially prepared for the system tray (Linux/Windows/macOS).
     *
     * System tray icons on Linux (AWT XTrayIconPeer / XEmbed) do not support true alpha transparency
     * and fill any transparent corner pixels with the default AWT window background (light gray/white
     * #dfdedd), creating ugly white triangle artifacts around rounded squircle icons.
     * Furthermore, single-step downscaling from 256px to 22px causes severe aliasing artifacts.
     *
     * This method:
     * 1. Detects and fills transparent/semi-transparent squircle corners using edge ray-marching,
     *    ensuring the tray icon has solid, matching corner colors without white edges.
     * 2. Pre-scales the icon to a clean 48x48 tray resolution using high-quality progressive
     *    bicubic downsampling (IconEncoders.scaled), preserving fine logo details.
     */
    fun loadTrayPainter(variantKey: String): androidx.compose.ui.graphics.painter.Painter? = runCatching {
        val source = load(variantKey) ?: return@runCatching null
        val os = System.getProperty("os.name").lowercase()
        val filled = if (os.contains("linux") || os.contains("nix")) fillTransparentCorners(source) else source
        val scaled = if (isMacOs) IconEncoders.macOsIcon(filled, 48) else IconEncoders.scaled(filled, 48)
        androidx.compose.ui.graphics.painter.BitmapPainter(
            scaled.toComposeImageBitmap()
        )
    }.getOrNull()

    /**
     * Fills any transparent pixels (e.g. rounded squircle corners from Android adaptive icons)
     * by ray-marching towards the center to find the nearest opaque pixel.
     */
    fun fillTransparentCorners(source: BufferedImage): BufferedImage {
        val w = source.width
        val h = source.height
        // Quick check: if the 4 extreme corners are already fully opaque, nothing to fill
        if ((source.getRGB(0, 0) ushr 24) == 255 &&
            (source.getRGB(w - 1, 0) ushr 24) == 255 &&
            (source.getRGB(0, h - 1) ushr 24) == 255 &&
            (source.getRGB(w - 1, h - 1) ushr 24) == 255
        ) {
            return source
        }

        val result = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val pixels = IntArray(w * h)
        source.getRGB(0, 0, w, h, pixels, 0, w)

        val cx = w / 2.0
        val cy = h / 2.0

        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val argb = pixels[idx]
                val alpha = (argb ushr 24) and 0xff
                if (alpha < 255) {
                    val dx = cx - x
                    val dy = cy - y
                    val dist = kotlin.math.hypot(dx, dy)
                    if (dist > 0.0) {
                        val ux = dx / dist
                        val uy = dy / dist
                        var nearestRgb = argb and 0x00ffffff
                        var step = 1
                        val maxSteps = dist.toInt()
                        while (step <= maxSteps) {
                            val nx = (x + ux * step).roundToInt().coerceIn(0, w - 1)
                            val ny = (y + uy * step).roundToInt().coerceIn(0, h - 1)
                            val nArgb = pixels[ny * w + nx]
                            val nAlpha = (nArgb ushr 24) and 0xff
                            if (nAlpha >= 250) {
                                nearestRgb = nArgb and 0x00ffffff
                                break
                            }
                            step++
                        }
                        pixels[idx] = (0xff shl 24) or nearestRgb
                    } else {
                        pixels[idx] = (0xff shl 24) or (argb and 0x00ffffff)
                    }
                }
            }
        }

        result.setRGB(0, 0, w, h, pixels, 0, w)
        return result
    }
}

/** `[NSApp setApplicationIconImage:]` through the Objective-C runtime. Call on the main thread. */
private object MacDockIcon {
    private interface ObjC : com.sun.jna.Library {
        fun objc_getClass(name: String): com.sun.jna.Pointer?
        fun sel_registerName(name: String): com.sun.jna.Pointer
        fun objc_msgSend(receiver: com.sun.jna.Pointer?, selector: com.sun.jna.Pointer): com.sun.jna.Pointer?
        fun objc_msgSend(receiver: com.sun.jna.Pointer?, selector: com.sun.jna.Pointer, arg: com.sun.jna.Pointer?): com.sun.jna.Pointer?
        fun objc_msgSend(receiver: com.sun.jna.Pointer?, selector: com.sun.jna.Pointer, bytes: com.sun.jna.Pointer, length: Long): com.sun.jna.Pointer?
    }

    private val objc: ObjC by lazy { com.sun.jna.Native.load("objc", ObjC::class.java) }

    fun set(png: ByteArray) {
        val bytes = com.sun.jna.Memory(png.size.toLong()).apply { write(0, png, 0, png.size) }
        val data = objc.objc_msgSend(objc.objc_getClass("NSData"), objc.sel_registerName("dataWithBytes:length:"), bytes, png.size.toLong())
            ?: return
        val allocated = objc.objc_msgSend(objc.objc_getClass("NSImage"), objc.sel_registerName("alloc")) ?: return
        val image = objc.objc_msgSend(allocated, objc.sel_registerName("initWithData:"), data) ?: return
        val app = objc.objc_msgSend(objc.objc_getClass("NSApplication"), objc.sel_registerName("sharedApplication")) ?: return
        objc.objc_msgSend(app, objc.sel_registerName("setApplicationIconImage:"), image)
    }
}
