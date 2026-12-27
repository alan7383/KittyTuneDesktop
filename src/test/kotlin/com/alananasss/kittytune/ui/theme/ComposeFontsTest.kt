package com.alananasss.kittytune.ui.theme

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import androidx.compose.ui.text.font.createFontFamilyResolver
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertSame

@OptIn(InternalComposeUiApi::class)
class ComposeFontsTest {
    /** Compose's internals may move in an update: the text cache would then quietly stop being released. */
    @Test
    fun `the fonts Compose lays text out with are found`() {
        registerSkikoComposeImplementation()
        val resolver = createFontFamilyResolver()
        val fonts = assertNotNull(TextCaches.collectionOf(resolver))
        assertSame(fonts, TextCaches.collectionOf(resolver))
        assertNotNull(fonts.paragraphCache).reset()
    }
}
