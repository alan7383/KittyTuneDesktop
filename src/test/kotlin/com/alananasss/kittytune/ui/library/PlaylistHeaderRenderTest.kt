package com.alananasss.kittytune.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class PlaylistHeaderRenderTest {

    private fun testCoverPath(): String {
        val out = File("build/previews/test-playlist-cover.png").apply { parentFile.mkdirs() }
        if (!out.exists()) {
            org.jetbrains.skia.Surface.makeRasterN32Premul(320, 320).use { s ->
                s.canvas.clear(0xFF10131C.toInt())
                Paint().use { p ->
                    p.color = 0xFF7B9CFF.toInt()
                    s.canvas.drawOval(Rect.makeXYWH(48f, 48f, 224f, 224f), p)
                    p.color = 0xFFE3ECFF.toInt()
                    s.canvas.drawOval(Rect.makeXYWH(112f, 112f, 96f, 96f), p)
                }
                val bytes = s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
                out.writeBytes(bytes)
            }
        }
        return out.toURI().toString()
    }

    @Test
    fun richPlaylistHeaderPlacesDetailsBelowActionsAndKeepsCoverStableAcrossWidths() {
        val coverUri = testCoverPath()
        val longDesc = "Line 1 — dnb/jungle/breakcore playlist curated late-night cuts from 1994 through 2026.\n" +
            "Line 2 — clean breaks, chopping patterns, heavy sub-bass lines, classic rollers.\n" +
            "Line 3 — atmospheric pads spanning London, Bristol, Tokyo, and Berlin archives.\n" +
            "Line 4 — expanded archive notes: lossless masterings, live bootlegs, dubplates and VIP mixes."

        renderRichHeader(width = 640, height = 460, outName = "playlist-hero-rich-narrow.png", cover = coverUri, desc = "dnb/jungle/breakcore playlist")
        renderRichHeader(width = 960, height = 560, outName = "playlist-hero-rich-wide.png", cover = coverUri, desc = longDesc, verifyExpand = true)
        renderMinimalHeader(width = 760, height = 300, outName = "playlist-hero-minimal.png")
    }

    private fun renderRichHeader(
        width: Int,
        height: Int,
        outName: String,
        cover: String?,
        desc: String,
        verifyExpand: Boolean = false,
    ) {
        var likesClicked = 0
        var repostsClicked = 0
        val scene = ImageComposeScene(width = width, height = height) {
            SoundTuneTheme(
                themeMode = AppThemeMode.DARK,
                dynamicColor = false,
                keyColor = 0xFF6382FF.toInt(),
                colorStyle = "Expressive",
            ) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize()) {
                    PlaylistHeroFrame(
                        cover = cover,
                        defaultIcon = Icons.Rounded.MusicNote,
                        isArtistView = false,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        identityContent = { compact ->
                            Text(
                                text = "amen break",
                                style = if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = str("playlist_by_user", "Felix"),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "470 tracks • 1d 2h",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            )
                        },
                        actionsContent = {
                            Button(shapes = ButtonDefaults.shapes(), onClick = {}, modifier = Modifier.height(44.dp)) {
                                Icon(Icons.Default.PlayArrow, null)
                                Spacer(Modifier.width(8.dp))
                                Text(str("btn_play"), fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            FilledTonalButton(shapes = ButtonDefaults.shapes(), onClick = {}, modifier = Modifier.height(44.dp)) {
                                Icon(Icons.Default.Shuffle, null)
                                Spacer(Modifier.width(8.dp))
                                Text(str("btn_shuffle"), fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            FilledTonalIconButton(shapes = IconButtonDefaults.shapes(), onClick = {}, modifier = Modifier.size(44.dp)) {
                                Icon(Icons.Outlined.FavoriteBorder, str("menu_add_playlist"))
                            }
                            FilledTonalIconButton(shapes = IconButtonDefaults.shapes(), onClick = {}, modifier = Modifier.size(44.dp)) {
                                Icon(Icons.Default.MoreVert, str("btn_options"))
                            }
                        },
                        detailsContent = {
                            PlaylistHeaderDetails(
                                likes = 441,
                                reposts = 11,
                                updated = "2026-11-15T12:00:00Z",
                                releaseDate = null,
                                description = desc,
                                genre = "Breakcore",
                                tagList = "Electronic Breakbeat dnb break drums",
                                onTag = {},
                                onLikesClick = { likesClicked++ },
                                onRepostsClick = { repostsClicked++ },
                            )
                        },
                    )
                    }
                }
            }
        }
        try {
            repeat(40) { scene.render(it * 16_000_000L).close() }
            val titleBefore = scene.findLabel("amen break").boundsInRoot
            val playBefore = scene.findLabel(str("btn_play")).boundsInRoot
            val descNode = scene.findLabel(desc)
            val tagBefore = scene.findLabel("#Breakcore").boundsInRoot

            // Description is selectable (no dead click modifier on the text itself).
            assertNull(descNode.config.getOrNull(SemanticsActions.OnClick))

            // Likes & reposts pills are clickable and route independently.
            val likesLabel = com.alananasss.kittytune.core.pluralStr("playlist_likes_count", 441, "441")
            val repostsLabel = com.alananasss.kittytune.core.pluralStr("playlist_reposts_count", 11, "11")
            assertTrue(scene.findLabel(likesLabel).config[SemanticsActions.OnClick].action?.invoke() == true)
            assertTrue(scene.findLabel(repostsLabel).config[SemanticsActions.OnClick].action?.invoke() == true)
            assertEquals(1, likesClicked)
            assertEquals(1, repostsClicked)

            // Shelf sits strictly below primary actions so cover + title + buttons remain aligned at top.
            assertTrue(
                "Details shelf (${descNode.boundsInRoot.top}) should start below Play (${playBefore.bottom})",
                descNode.boundsInRoot.top > playBefore.bottom,
            )
            scene.render(1_000_000_000L).use { it.save(outName) }

            if (verifyExpand) {
                val showMoreNode = scene.findLabel(str("detail_show_more"))
                assertTrue(showMoreNode.config[SemanticsActions.OnClick].action?.invoke() == true)
                repeat(40) { scene.render((40 + it) * 16_000_000L).close() }
                val titleAfter = scene.findLabel("amen break").boundsInRoot
                val playAfter = scene.findLabel(str("btn_play")).boundsInRoot
                val tagAfter = scene.findLabel("#Breakcore").boundsInRoot
                assertEquals(titleBefore.top, titleAfter.top, 0.5f)
                assertEquals(playBefore.bottom, playAfter.bottom, 0.5f)
                assertTrue(
                    "Expanded shelf should push tags lower (${tagAfter.top} > ${tagBefore.top})",
                    tagAfter.top > tagBefore.top,
                )
                scene.render(2_000_000_000L).use { it.save("playlist-hero-rich-expanded.png") }
            } else {
                // Short descriptions stay selectable without showing an empty "Show more" toggle.
                assertNull(scene.findNode { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == str("detail_show_more") } == true })
            }
        } finally {
            scene.close()
        }
    }

    private fun renderMinimalHeader(width: Int, height: Int, outName: String) {
        val scene = ImageComposeScene(width = width, height = height) {
            SoundTuneTheme(
                themeMode = AppThemeMode.DARK,
                dynamicColor = false,
                keyColor = 0xFF6382FF.toInt(),
                colorStyle = "Expressive",
            ) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize()) {
                    PlaylistHeroFrame(
                        cover = null,
                        defaultIcon = Icons.Rounded.Favorite,
                        isArtistView = false,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        identityContent = { compact ->
                            Text(
                                text = str("lib_liked_tracks"),
                                style = if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "184 tracks • 9h 14m",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            )
                        },
                        actionsContent = {
                            Button(shapes = ButtonDefaults.shapes(), onClick = {}, modifier = Modifier.height(44.dp)) {
                                Icon(Icons.Default.PlayArrow, null)
                                Spacer(Modifier.width(8.dp))
                                Text(str("btn_play"), fontWeight = FontWeight.Bold)
                            }
                            FilledTonalButton(shapes = ButtonDefaults.shapes(), onClick = {}, modifier = Modifier.height(44.dp)) {
                                Icon(Icons.Default.Shuffle, null)
                                Spacer(Modifier.width(8.dp))
                                Text(str("btn_shuffle"), fontWeight = FontWeight.Bold)
                            }
                        },
                        detailsContent = {
                            PlaylistHeaderDetails(
                                likes = null,
                                reposts = null,
                                updated = null,
                                releaseDate = null,
                                description = null,
                                genre = null,
                                tagList = null,
                                onTag = {},
                            )
                        },
                    )
                    }
                }
            }
        }
        try {
            repeat(20) { scene.render(it * 16_000_000L).close() }
            scene.render(500_000_000L).use { it.save(outName) }
        } finally {
            scene.close()
        }
    }

    @Test
    fun epochUpdatedTimestampIsOmittedFromHeaderDetailsAndRelativeTime() {
        assertNull(com.alananasss.kittytune.ui.profile.agoLabel(null))
        assertNull(com.alananasss.kittytune.ui.profile.agoLabel(0L))
        assertNull(com.alananasss.kittytune.ui.profile.agoLabel(-60_000L))
        assertEquals("", com.alananasss.kittytune.ui.profile.getRelativeTime(null))
        assertEquals("", com.alananasss.kittytune.ui.profile.getRelativeTime("1970-01-01T00:00:00Z"))
        assertEquals("", com.alananasss.kittytune.ui.profile.getRelativeTime("1970/01/01 00:00:00 +0000"))
        assertEquals("", com.alananasss.kittytune.ui.profile.getRelativeTime("1970-01-01"))
        assertFalse(com.alananasss.kittytune.ui.profile.getRelativeTime("2026-10-25T18:20:44Z").isEmpty())

        for (epochUpdated in listOf("1970/01/01 00:00:00 +0000", "1970-01-01T00:00:00Z", "1970-01-01")) {
            val scene = ImageComposeScene(width = 640, height = 220) {
                SoundTuneTheme(
                    themeMode = AppThemeMode.DARK,
                    dynamicColor = false,
                    keyColor = 0xFF6382FF.toInt(),
                    colorStyle = "Expressive",
                ) {
                    Surface(Modifier.fillMaxSize()) {
                        PlaylistHeaderDetails(
                            likes = 42,
                            reposts = null,
                            updated = epochUpdated,
                            releaseDate = null,
                            description = null,
                            genre = null,
                            tagList = null,
                            onTag = {},
                        )
                    }
                }
            }
            try {
                repeat(10) { scene.render(it * 16_000_000L).close() }
                val sentinel = "__EPOCH_SENTINEL__"
                val updatedTemplateParts = str("playlist_updated", sentinel)
                    .split(sentinel)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                val badNode = scene.findNode { node ->
                    val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
                    texts.any { text ->
                        text.contains("57") ||
                            (updatedTemplateParts.isNotEmpty() && updatedTemplateParts.all { part -> text.contains(part, ignoreCase = true) })
                    }
                }
                assertNull("Epoch timestamp '$epochUpdated' must not render an updated fact", badNode)
            } finally {
                scene.close()
            }
        }
    }

    private fun org.jetbrains.skia.Image.save(name: String) {
        val preview = File("build/previews/$name").apply { parentFile.mkdirs() }
        encodeToData(EncodedImageFormat.PNG)!!.use { preview.writeBytes(it.bytes) }
    }

    private fun ImageComposeScene.findLabel(label: String): SemanticsNode =
        findNode { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true }
            ?: error("Missing label: $label")

    private fun ImageComposeScene.findNode(matches: (SemanticsNode) -> Boolean): SemanticsNode? =
        semanticsOwners.firstNotNullOfOrNull { it.rootSemanticsNode.findNode(matches) }

    private fun SemanticsNode.findNode(matches: (SemanticsNode) -> Boolean): SemanticsNode? =
        if (matches(this)) this else children.firstNotNullOfOrNull { it.findNode(matches) }
}
