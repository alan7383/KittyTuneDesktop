package com.alananasss.kittytune.ui.theme

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.platformTypefacesLoader
import com.alananasss.kittytune.core.UiThread
import java.lang.ref.WeakReference
import org.jetbrains.skia.Graphics
import org.jetbrains.skia.paragraph.FontCollection

/** The texts Skia has laid out and the glyphs it has drawn lately, kept in case they are drawn again. */
object TextCaches {
    @Volatile
    private var fonts = WeakReference<FontCollection>(null)

    fun attach(resolver: FontFamily.Resolver) {
        fonts = WeakReference(runCatching { collectionOf(resolver) }.getOrNull())
    }

    @OptIn(InternalComposeUiApi::class)
    internal fun collectionOf(resolver: FontFamily.Resolver): FontCollection? =
        resolver.platformTypefacesLoader()?.fontCollection as? FontCollection

    /** What is on screen holds its own copy. On the UI thread, the only one to lay out text. */
    fun release() = UiThread.post {
        fonts.get()?.paragraphCache?.reset()
        Graphics.purgeAllCaches()
    }
}
