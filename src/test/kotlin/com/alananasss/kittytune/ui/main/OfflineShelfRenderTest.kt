package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.home.HomeSection
import com.alananasss.kittytune.ui.home.SectionType
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OfflineShelfRenderTest {
    private fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)

    @Test
    fun theShelfPlaysAndLeadsToTheDownloads() {
        val store = ViewModelStore()
        try {
            val player = ViewModelProvider.create(store, viewModelFactory { initializer { PlayerViewModel(Application()) } })[PlayerViewModel::class]
            val songs = listOf("Night drive" to "Luna", "Rain on glass" to "Kato", "Slow orbit" to "Mira", "Paper boats" to "Oslo", "Last train" to "Noa", "Low tide" to "Ines")
                .mapIndexed { i, (t, a) -> Track(i + 1L, t, null, 1000L, User(1L, a, null)) }
            for (theme in listOf(AppThemeMode.DARK, AppThemeMode.LIGHT)) for (tracks in listOf(songs, emptyList())) {
                var played = 0
                var opened = 0
                val section = HomeSection("x", content = tracks, type = SectionType.TRACKS_ROW)
                val scene = ImageComposeScene(1400, if (tracks.isEmpty()) 260 else 560, Density(1.4f)) {
                    SoundTuneTheme(themeMode = theme, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                        Surface(Modifier.fillMaxSize()) {
                            Box(Modifier.padding(vertical = 24.dp)) { OfflineShelf(tracks, { played++ }, { opened++ }) { ShelfCard(it, null, section, player) } }
                        }
                    }
                }
                try {
                    repeat(60) { scene.render(it * 16_000_000L).close() }
                    val image = scene.render(60 * 16_000_000L)
                    System.getenv("KT_SHOTS")?.let { File(it, "offline-${theme.name.lowercase()}-${tracks.size}.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
                    val all = scene.semanticsOwners.flatMap { nodes(it.rootSemanticsNode) }
                    fun texts(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
                    fun press(label: String) = all.first { it.config.getOrNull(SemanticsActions.OnClick) != null && label in texts(it) }.config[SemanticsActions.OnClick].action!!()
                    press(str("lib_downloads"))
                    assertEquals(1, opened)
                    if (tracks.isEmpty()) assertTrue(all.any { str("offline_backup_empty") in texts(it) })
                    else {
                        press(str("action_play"))
                        assertEquals(1, played)
                        assertTrue(all.any { "Night drive" in texts(it) })
                    }
                } finally {
                    scene.close()
                }
            }
        } finally {
            store.clear()
        }
    }
}
