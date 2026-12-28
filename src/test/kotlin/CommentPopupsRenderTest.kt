import com.alananasss.kittytune.ui.player.PassingMomentRow
import com.alananasss.kittytune.ui.player.PassingComment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.ui.main.CommentAction
import com.alananasss.kittytune.ui.main.CommentActionGroups
import com.alananasss.kittytune.ui.main.ConfirmCommentAction
import com.alananasss.kittytune.ui.main.ReactionPeople
import com.alananasss.kittytune.ui.main.TrackReactionButton
import com.alananasss.kittytune.ui.main.RepostEmojiRow
import com.alananasss.kittytune.ui.player.RepostEmoji
import com.alananasss.kittytune.ui.player.TrackReaction
import com.alananasss.kittytune.ui.player.TrackReactions
import com.alananasss.kittytune.ui.profile.RightPanelSettingsPage
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import java.io.File
import javax.swing.SwingUtilities
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test
import kotlin.test.assertEquals

/** The pop-ups of a comment, drawn with made-up data: pressing them for real would act on somebody's account. */
class CommentPopupsRenderTest {
    private val output = File("build/previews").apply { mkdirs() }

    private fun draw(name: String, language: String, click: Offset? = null, content: @Composable () -> Unit) = SwingUtilities.invokeAndWait {
        val previous = Strings.appLanguage
        Strings.appLanguage = language
        val scene = ImageComposeScene(width = 640, height = 680, density = Density(1f)) {
            SoundTuneTheme(themeMode = AppThemeMode.DARK) { Surface(Modifier.fillMaxSize()) { content() } }
        }
        try {
            repeat(60) { scene.render(it * 16_000_000L).close() }
            scene.render(1_000_000_000L).use { image ->
                File(output, "comment-$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
            if (click != null) {
                scene.sendPointerEvent(PointerEventType.Press, click)
                scene.sendPointerEvent(PointerEventType.Release, click)
                scene.render(1_100_000_000L).close()
            }
        } finally {
            scene.close()
            Strings.appLanguage = previous
        }
    }

    @Test
    fun `the right panel settings offer to hide the reactions`() = draw("panel-settings", "fr") {
        Column(Modifier.verticalScroll(rememberScrollState(Int.MAX_VALUE)).padding(16.dp)) { RightPanelSettingsPage() }
    }

    @Test
    fun `the menu groups what goes together`() = draw("menu", "fr") {
        Box(Modifier.padding(40.dp)) {
            DropdownMenuPopup(expanded = true, onDismissRequest = {}) {
                CommentActionGroups(
                    listOf(
                        listOf(
                            CommentAction(str("comment_play_from", "0:26"), Icons.AutoMirrored.Rounded.PlaylistPlay) {},
                            CommentAction(str("messages_view_profile"), Icons.Rounded.Person) {},
                            CommentAction(str("comment_copy"), Icons.Rounded.ContentCopy) {},
                        ),
                        listOf(
                            CommentAction(str("comment_report"), Icons.Rounded.Flag) {},
                            CommentAction(str("comment_report_delete"), Icons.Rounded.Report) {},
                            CommentAction(str("comment_block_user"), Icons.Rounded.Block) {},
                        ),
                        listOf(CommentAction(str("btn_delete"), Icons.Rounded.DeleteOutline, danger = true) {}),
                    ),
                ) {}
            }
        }
    }

    @Test
    fun `an emoji flies off at every click`() = SwingUtilities.invokeAndWait {
        var clicks = 0
        val scene = ImageComposeScene(width = 320, height = 140, density = Density(2f)) {
            SoundTuneTheme(themeMode = AppThemeMode.DARK) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.padding(start = 30.dp, top = 28.dp)) { TrackReactionButton("🔥", 4) { clicks++; true } }
                }
            }
        }
        fun frame(ms: Long) = scene.render(ms * 1_000_000L).use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes }
        try {
            var last = frame(0)
            for (ms in 16L..1_000L step 16) {
                if (ms == 160L || ms == 320L || ms == 480L) {
                    scene.sendPointerEvent(PointerEventType.Press, Offset(110f, 92f))
                    scene.sendPointerEvent(PointerEventType.Release, Offset(110f, 92f))
                }
                last = frame(ms)
                if (ms == 608L) File(output, "reaction-flying.png").writeBytes(last)
            }
            assertEquals(3, clicks)
            for (ms in 1_016L..4_000L step 16) last = frame(ms)
            File(output, "reaction-after.png").writeBytes(last)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `cancelling a deletion deletes nothing, confirming it does`() {
        val calls = mutableListOf<String>()
        @Composable
        fun Ask() = ConfirmCommentAction(
            Icons.Rounded.DeleteOutline, str("dialog_delete_comment_title"), str("dialog_delete_comment_msg"), str("btn_delete"),
            onConfirm = { calls += "confirm" }, onClose = { calls += "close" },
        )
        draw("delete", "fr", CANCEL) { Ask() }
        assertEquals(listOf("close"), calls)
        calls.clear()
        draw("delete", "fr", CONFIRM) { Ask() }
        assertEquals(listOf("close", "confirm"), calls)
        draw("report-de", "de") {
            ConfirmCommentAction(Icons.Rounded.Report, str("comment_report_delete"), str("comment_report_delete_msg"), str("comment_report_delete"), {}, {})
        }
    }

    @Test
    fun `reactions tell who and when`() {
        val people = listOf("smokeditall" to 54L, "1cartman23" to 30L, "zooblades" to 54L, "moi" to 19L)
            .mapIndexed { i, (name, second) -> TrackReaction(i + 1L, name, null, second) }
        draw("reactions", "fr") { ReactionPeople("🥹", {}, mapOf("🔥" to 5, "🥹" to 4), people, 4L, {}, {}, {}) }
        draw("reactions-none", "fr") { ReactionPeople("👏", {}, mapOf("🔥" to 5), emptyList(), 4L, {}, {}, {}) }
    }

    @Test
    fun `reactions of a repost, and emoji there is no artwork for`() {
        val people = listOf("smokeditall", "moi").mapIndexed { i, name -> TrackReaction(i + 1L, name, null, 0) }
        draw("reactions-more", "fr") {
            ReactionPeople("💸", {}, mapOf("🔥" to 5, "🥹" to 14, "🐸" to 3, "💸" to 2), people, 2L, {}, {}, {}, options = TrackReactions.EMOJIS + "🐸" + "💸", onProfile = {})
        }
        draw("reactions-all", "fr") {
            ReactionPeople("", {}, mapOf("🔥" to 1, "🥹" to 1), people.zip(listOf("🔥", "🥹")) { p, e -> p.copy(emoji = e) }, 2L, {}, {}, {}, options = listOf("") + TrackReactions.EMOJIS, onProfile = {})
        }
        draw("reactions-repost", "fr") {
            Column(Modifier.padding(40.dp).width(212.dp)) {
                RepostEmojiRow(RepostEmoji(), {}, {})
                RepostEmojiRow(RepostEmoji(mapOf("🔥" to 12, "👏" to 3, "🥹" to 104), setOf("🔥")), {}, {}, Modifier.padding(top = 20.dp))
            }
        }
    }

    @Test
    fun `a comment and an emoji pass over the cover`() = draw("passing", "fr") {
        Box(Modifier.padding(40.dp).size(420.dp).background(Color(0xFF7A4A2A)), contentAlignment = Alignment.BottomCenter) {
            PassingMomentRow(
                PassingComment(1, 1, "cette transition est vraiment incroyable, je l’écoute en boucle depuis ce matin", 5, null),
                remember { mutableStateListOf(0 to "🔥") }, {}, Modifier.fillMaxWidth().padding(14.dp),
            )
        }
    }

    @Test
    fun `how much to give an artist`() = draw("support", "fr") {
        com.alananasss.kittytune.ui.main.SupportArtistDialog(
            "Mitski", com.alananasss.kittytune.ui.player.SupportOffer("EUR", listOf(500, 1000, 2500, 5000, 10000), 100, 10000), opening = false, onPay = {}, onClose = {}, onEmojiOnly = {},
        )
    }

    private companion object {
        val CONFIRM = Offset(320f, 415f)
        val CANCEL = Offset(320f, 475f)
    }
}
