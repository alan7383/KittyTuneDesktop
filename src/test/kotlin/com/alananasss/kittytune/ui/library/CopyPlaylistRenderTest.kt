package com.alananasss.kittytune.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.PlaylistCopy
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.ui.profile.ArtistFactPill
import com.alananasss.kittytune.ui.profile.LikedByYouSection
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class CopyPlaylistRenderTest {
    private fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)

    private class Stage(width: Int, height: Int, theme: AppThemeMode, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(width * 2, height * 2, Density(2f)) {
            SoundTuneTheme(themeMode = theme, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                Surface(Modifier.fillMaxSize()) { content() }
            }
        }
        private var time = 0L
        fun settle(shot: String? = null) {
            repeat(40) { time += 16_000_000; scene.render(time) }
            if (shot != null) System.getenv("KT_SHOTS")?.let {
                File(it, "$shot.png").writeBytes(scene.render(time).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
        }
    }

    private fun Stage.all() = scene.semanticsOwners.flatMap { nodes(it.rootSemanticsNode) }
    private fun Stage.texts() = all().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
    private fun Stage.click(text: String) {
        val hit = all().last { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && nodes(n).any { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == text } } }
        hit.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }

    @Test
    fun `the copy is private and named after the playlist, and an error keeps the dialog open`() {
        for (theme in listOf(AppThemeMode.DARK, AppThemeMode.LIGHT)) {
            val asked = mutableListOf<Pair<String, Boolean>>()
            var opened = 0L
            val answers = ArrayDeque(listOf(PlaylistCopy.Outcome.Offline, PlaylistCopy.Outcome.Copied(42, "Night")))
            val stage = Stage(520, 480, theme) {
                CopyPlaylistDialog("Night", onSoundCloud = true, onDismiss = {}, onCopied = { opened = it }) { name, public -> asked += name to public; answers.removeFirst() }
            }
            stage.settle("copy-$theme")
            stage.click(str("playlist_copy_action"))
            assertEquals(true, str("playlist_copy_offline") in stage.texts())
            stage.settle("copy-error-$theme")
            assertEquals(0L, opened)
            stage.all().first { it.config.getOrNull(SemanticsActions.SetText) != null }.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("Mine"))
            stage.settle()
            assertEquals(false, str("playlist_copy_offline") in stage.texts())
            stage.click(str("playlist_copy_action"))
            assertEquals(listOf(str("playlist_copy_name", "Night") to false, "Mine" to false), asked)
            assertEquals(42L, opened)
            stage.scene.close()
        }
    }

    @Test
    fun `a guest is not asked who may see the copy`() {
        val stage = Stage(520, 480, AppThemeMode.DARK) {
            CopyPlaylistDialog("Night", onSoundCloud = false, onDismiss = {}, onCopied = {}) { _, _ -> PlaylistCopy.Outcome.Refused }
        }
        stage.settle()
        assertEquals(false, str("lib_playlist_public") in stage.texts())
        stage.scene.close()
    }

    @Test
    fun `liked by you shows only when there is something liked`() {
        for (theme in listOf(AppThemeMode.DARK, AppThemeMode.LIGHT)) {
            var opened = false
            val stage = Stage(620, 110, theme) {
                FlowRow(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                    ArtistFactPill(Icons.Rounded.Group, "12 480 abonnés")
                    ArtistFactPill(Icons.Rounded.MusicNote, "127 titres")
                    LikedByYouSection(12, null) { opened = true }
                    LikedByYouSection(0, null) { error("not shown") }
                }
            }
            stage.settle("liked-$theme")
            val label = "${str("liked_by_you")} · 12"
            assertEquals(1, stage.texts().count { it.startsWith(str("liked_by_you")) })
            stage.click(label)
            assertEquals(true, opened)
            stage.scene.close()
        }
    }
}
