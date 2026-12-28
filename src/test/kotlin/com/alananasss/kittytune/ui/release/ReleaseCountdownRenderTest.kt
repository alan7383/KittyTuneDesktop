package com.alananasss.kittytune.ui.release

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicLong

class ReleaseCountdownRenderTest {
    private fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)
    private fun ImageComposeScene.all() = semanticsOwners.flatMap { nodes(it.rootSemanticsNode) }
    private fun ImageComposeScene.has(key: String) = all().any { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == str(key) } }

    private val drop = 1_800_000_000L
    private val album = Playlist(id = 7, title = "Night Drive", artworkUrl = System.getenv("KT_ART"), calculatedArtworkUrl = null, trackCount = 9,
        user = User(id = 3, username = "Ann", avatarUrl = null), releaseCountdown = drop)

    @Test
    fun theCardCountsThenSaysItIsOut() {
        for (theme in listOf(AppThemeMode.DARK, AppThemeMode.LIGHT)) for (width in listOf(360, 560)) {
            val now = AtomicLong(drop * 1000 - (3 * 86_400 + 4 * 3600 + 5 * 60 + 6) * 1000L)
            val asked = mutableListOf<String>()
            val scene = ImageComposeScene(width * 2, 1200, Density(2f)) {
                SoundTuneTheme(themeMode = theme, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            ReleaseCountdown(album, liked = false, onOpen = { asked += "open" }, onLike = { asked += "like $it" }, clock = now::get)
                            AlbumReleaseCountdown(drop, album.artworkUrl, clock = now::get)
                            ReleaseCountdown(album.copy(releaseCountdown = null), liked = true, onOpen = {}, onLike = {}, clock = now::get)
                        }
                    }
                }
            }
            var time = 0L
            // On the real clock too: the wait between two seconds is a real one.
            fun settle(frames: Int, shot: String? = null) {
                repeat(frames) { time += 16_000_000; scene.render(time); Thread.sleep(16) }
                val image = scene.render(time)
                if (shot != null) System.getenv("KT_SHOTS")?.let { File(it, "release-$theme-$width-$shot.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            }
            settle(40, "counting")
            assertEquals(listOf(true, true, true), listOf("release_upcoming", "release_album_in", "release_latest").map { scene.has(it) })
            val spoken = "3 ${str("release_days")} 4 ${str("release_hours")} 5 ${str("release_minutes")}"
            assertEquals(2, scene.all().count { it.config.getOrNull(SemanticsProperties.ContentDescription)?.singleOrNull() == spoken })
            scene.all().first { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(str("player_like_action")) == true }
                .let { node -> generateSequence(node) { it.parent }.first { it.config.getOrNull(SemanticsActions.OnClick) != null } }.config[SemanticsActions.OnClick].action!!()
            assertEquals(listOf("like true"), asked)
            now.set(drop * 1000)
            settle(90, "out")
            assertEquals(listOf(false, false, true), listOf("release_upcoming", "release_album_in", "release_latest").map { scene.has(it) })
            scene.close()
        }
    }
}
