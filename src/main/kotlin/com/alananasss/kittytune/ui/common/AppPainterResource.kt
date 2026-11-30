package com.alananasss.kittytune.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.loadSvgPainter
import androidx.compose.ui.res.loadXmlImageVector
import com.alananasss.kittytune.core.AppClassLoader
import org.xml.sax.InputSource
import java.io.InputStream

/**
 * `painterResource(path)` without the thread's context class loader.
 *
 * Compose's version reads resources through `Thread.currentThread().contextClassLoader!!`. On macOS the native
 * build composes and draws from Cocoa's main thread, which enters the program from native code with no context
 * class loader, so the first icon crashed the app at launch with a NullPointerException. This one reads through
 * the app's own class loader and decodes the same three kinds of file (.svg, Android vector .xml, bitmaps).
 */
@Composable
fun appPainterResource(resourcePath: String): Painter =
    when (resourcePath.substringAfterLast('.', "").lowercase()) {
        "svg" -> {
            val density = LocalDensity.current
            remember(resourcePath, density) { openAppResource(resourcePath).use { loadSvgPainter(it, density) } }
        }
        "xml" -> {
            val density = LocalDensity.current
            val vector = remember(resourcePath, density) {
                openAppResource(resourcePath).use { loadXmlImageVector(InputSource(it), density) }
            }
            rememberVectorPainter(vector)
        }
        else -> remember(resourcePath) { BitmapPainter(openAppResource(resourcePath).use(::loadImageBitmap)) }
    }

private fun openAppResource(resourcePath: String): InputStream =
    requireNotNull(AppClassLoader.loader.getResourceAsStream(resourcePath.removePrefix("/"))) {
        "Resource $resourcePath not found"
    }
