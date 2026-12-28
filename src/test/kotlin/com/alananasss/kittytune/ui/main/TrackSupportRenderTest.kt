package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.ui.player.ArtistLink
import com.alananasss.kittytune.ui.player.ListedTrack
import com.alananasss.kittytune.ui.player.SoldFormat
import com.alananasss.kittytune.ui.player.SoldTrack
import com.alananasss.kittytune.ui.player.SupportWays
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import java.io.File
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackSupportRenderTest {
    private val formats = listOf(SoldFormat("standard", "MP3 128kbps", 4_800_000), SoldFormat("original", "wav", 42_000_000))
    private val shop = ArtistLink("https://godski.bandcamp.com/track/devil", "GODSKI - DEVIL", "BUY", "The first record of the label, on vinyl with a poster.", "12 EUR", null, "VINYL")
    private var opened: String? = null
    private var gave = false
    private var offline = false
    private var paid: Int? = null
    private var file: SoldFormat? = null

    private fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)

    private fun page(name: String, theme: AppThemeMode, ways: SupportWays, gift: Boolean, height: Int = 960, restricted: Boolean = false, others: List<ListedTrack> = emptyList(), check: (shows: (String) -> Boolean, press: (String) -> Unit) -> Unit) {
        val scene = ImageComposeScene(800, height * 2, Density(2f)) {
            SoundTuneTheme(themeMode = theme, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Box(Modifier.padding(20.dp)) {
                        TrackSupportContent("Godski", ways, gift, if (ways.sold?.owned == true) formats else emptyList(), others, Offline(fromSoundCloud = !restricted), false, null, { opened = it }, { gave = true }, { paid = it }, { file = it }, { offline = true }, {})
                    }
                }
            }
        }
        try {
            var time = 0L
            repeat(40) { time += 16_000_000; scene.render(time) }
            System.getenv("KT_SHOTS")?.let { File(it, "support-$name.png").writeBytes(scene.render(time).encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            val all = scene.semanticsOwners.flatMap { nodes(it.rootSemanticsNode) }
            fun SemanticsNode.says(text: String) = config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            check({ text -> all.any { it.says(text) } }, { text -> all.first { it.says(text) && it.config.getOrNull(SemanticsActions.OnClick) != null }.config[SemanticsActions.OnClick].action!!() })
        } finally {
            scene.close()
        }
    }

    @Test
    fun `a shop and gifts`() = page("shop-dark", AppThemeMode.DARK, SupportWays(shop, null), gift = true) { shows, press ->
        assertTrue(shows("${str("storefront_type_vinyl")} · 12 EUR · godski.bandcamp.com"))
        assertFalse(shows(str("support_buy_title")))
        press("BUY")
        assertEquals(shop.url, opened)
        press(str("support_gift_button"))
        assertTrue(gave)
    }

    @Test
    fun `a plain link says where it leads`() = page("link-light", AppThemeMode.LIGHT, SupportWays(ArtistLink("https://lnk.to/Rockabye"), null), gift = false, height = 460, restricted = true) { shows, press ->
        assertTrue(shows(str("support_offline_elsewhere")))
        assertTrue(shows(str("btn_download")))
        assertFalse(shows(str("support_offline_sub")))
        assertTrue(shows("lnk.to"))
        press(str("support_open_link"))
        assertEquals("https://lnk.to/Rockabye", opened)
    }

    @Test
    fun `a track for sale`() {
        val sold = SoldTrack(199, "EUR", false, 2000, formats)
        page("sold-light", AppThemeMode.LIGHT, SupportWays(null, sold), gift = false, others = listOf(ListedTrack(1, "Fire", "Godski", null, "2 €"), ListedTrack(2, "Water", "Godski", null, "2 €"))) { _, press ->
            press(str("support_buy_button", sold.written(199)))
            assertEquals(0, paid)
            press(str("support_offline_button"))
            assertTrue(offline)
        }
    }

    @Test
    fun `a track already bought`() = page("owned-dark", AppThemeMode.DARK, SupportWays(null, SoldTrack(199, "EUR", true, 0, formats)), gift = false, height = 460) { shows, press ->
        assertFalse(shows(str("support_buy_title")))
        assertFalse(shows(str("support_offline_button")))
        press("${str("support_format_standard")} · MP3 128kbps · ${"%.1f MB".format(4.8)}")
        assertEquals("standard", file?.label)
    }

    @Test
    fun `a quiet mark on rows and a short shelf on the artist's page`() {
        val sold = (1L..5L).map { ListedTrack(it, "Track $it", "Godski", null, "2 €") }
        val scene = ImageComposeScene(1000, 860, Density(2f)) {
            SoundTuneTheme(themeMode = AppThemeMode.DARK, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    androidx.compose.foundation.layout.Column {
                        for (label in com.alananasss.kittytune.data.SaleLabel.entries) androidx.compose.foundation.layout.Row(Modifier.padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            androidx.compose.material3.Text("Godski", style = MaterialTheme.typography.bodySmall)
                            com.alananasss.kittytune.ui.common.SaleMark(label)
                        }
                        ArtistSalesShelf(str("sales_title"), sold, Modifier.padding(horizontal = 16.dp), {}, {}) { name, onAll ->
                            com.alananasss.kittytune.ui.profile.ArtistSectionTitle(name, onOpen = onAll)
                        }
                    }
                }
            }
        }
        try {
            var time = 0L
            repeat(40) { time += 16_000_000; scene.render(time) }
            System.getenv("KT_SHOTS")?.let { File(it, "support-sales-dark.png").writeBytes(scene.render(time).encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            val nodes = scene.semanticsOwners.flatMap { nodes(it.rootSemanticsNode) }
            fun shows(text: String) = nodes.any { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }
            fun marked(text: String) = nodes.any { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true }
            assertTrue(marked(str("sale_available")) && marked(str("sale_owned")))
            assertTrue(shows("Track 3"))
            assertFalse(shows("Track 4"))
        } finally {
            scene.close()
        }
    }
}
