package com.alananasss.kittytune.ui.messages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.messages.MessageUser
import com.alananasss.kittytune.ui.common.BlockedAccountRow
import com.alananasss.kittytune.ui.common.BlockedConversationNotice
import com.alananasss.kittytune.ui.common.BlockedProfileNotice
import com.alananasss.kittytune.ui.common.FirstMessageNotice
import com.alananasss.kittytune.ui.profile.artistGroupShape
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BlockedPeopleRenderTest {
    @Test
    fun everyNoticeIsDrawnWithItsButtons() {
        for ((name, width, theme) in listOf(Triple("wide-dark", 900, AppThemeMode.DARK), Triple("narrow-light", 380, AppThemeMode.LIGHT))) {
            val scene = ImageComposeScene(width, 1050) {
                SoundTuneTheme(themeMode = theme, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            val nils = MessageUser(7, "Nils", null, "nils", true, 1200)
                            ConversationHeader(nils, {}, blocked = false, onBlock = {}, onReport = {}, onProfile = {})
                            FirstMessageNotice("Nils", {}, {}, {})
                            BlockedConversationNotice({})
                            BlockedProfileNotice("Nils", {})
                            Column {
                                BlockedAccountRow("Nils", null, true, artistGroupShape(0, 2), {}, {})
                                BlockedAccountRow("Somebody with a rather long name", null, false, artistGroupShape(1, 2), {}, {})
                            }
                        }
                    }
                }
            }
            try {
                var image = scene.render(0)
                repeat(6) { image = scene.render(it * 100_000_000L) }
                System.getenv("KT_SHOTS")?.let { File(it, "blocked-$name.png").writeBytes(image.encodeToData()!!.bytes) }
                val words = scene.semanticsOwners.flatMap { owner ->
                    fun all(n: androidx.compose.ui.semantics.SemanticsNode): List<String> =
                        n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.children.flatMap(::all)
                    all(owner.unmergedRootSemanticsNode)
                }
                for (key in listOf("messages_blocked", "btn_block", "menu_report", "comment_unblock_user", "blocked_profile_msg")) {
                    assertTrue("$name: $key", str(key) in words)
                }
            } finally {
                scene.close()
            }
        }
    }
}
