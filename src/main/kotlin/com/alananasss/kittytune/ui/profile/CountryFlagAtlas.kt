package com.alananasss.kittytune.ui.profile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alananasss.kittytune.domain.CountryCatalog
import org.jetbrains.skia.Image as SkiaImage
import java.util.Locale

/**
 * Offline bundled Twemoji sprite atlas (`flags/flags_atlas.png`) for all 249 ISO-3166-1
 * alpha-2 country codes in [CountryCatalog.supportedCodes].
 *
 * Windows' Segoe UI Emoji font intentionally omits country-flag glyphs and renders regional
 * indicator pairs as plain two-letter text ("FR", "AF", ...); drawing from a single bundled
 * sprite atlas guarantees crisp, uniform flags on Windows, Linux, and macOS with zero
 * network requests.
 */
object CountryFlagAtlas {
    const val RESOURCE_PATH = "flags/flags_atlas.png"
    const val CELL_WIDTH = 64
    const val CELL_HEIGHT = 48
    const val COLUMNS = 16

    private val indexByCode: Map<String, Int> = CountryCatalog.supportedCodes
        .mapIndexed { index, code -> code to index }
        .toMap()

    val bitmap: ImageBitmap? by lazy { loadAtlas() }

    private fun loadAtlas(): ImageBitmap? = runCatching {
        val loader = CountryFlagAtlas::class.java.classLoader
            ?: Thread.currentThread().contextClassLoader
            ?: ClassLoader.getSystemClassLoader()
        val bytes = loader?.getResourceAsStream(RESOURCE_PATH)?.use { it.readBytes() } ?: return null
        SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
    }.getOrNull()

    fun cellOffsetFor(code: String?): IntOffset? {
        val normalized = code?.trim()?.uppercase(Locale.US) ?: return null
        val index = indexByCode[normalized] ?: return null
        val row = index / COLUMNS
        val col = index % COLUMNS
        return IntOffset(col * CELL_WIDTH, row * CELL_HEIGHT)
    }
}

@Composable
fun CountryFlagBadge(
    code: String,
    modifier: Modifier = Modifier,
    width: Dp = 26.dp,
    height: Dp = 20.dp,
) {
    val atlas = CountryFlagAtlas.bitmap
    val srcOffset = remember(code) { CountryFlagAtlas.cellOffsetFor(code) }

    if (atlas != null && srcOffset != null) {
        Canvas(modifier = modifier.size(width = width, height = height)) {
            drawImage(
                image = atlas,
                srcOffset = srcOffset,
                srcSize = IntSize(CountryFlagAtlas.CELL_WIDTH, CountryFlagAtlas.CELL_HEIGHT),
                dstSize = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)),
                filterQuality = FilterQuality.High,
            )
        }
    } else {
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = modifier.size(width = width, height = height),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = code.trim().uppercase(Locale.US).take(2),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
