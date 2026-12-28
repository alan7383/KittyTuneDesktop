package com.alananasss.kittytune.ui.account

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.account.AccountSwitch
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class AccountPrivacyRenderTest {
    private fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)

    private class Stage(val scene: ImageComposeScene, val name: String) {
        private var time = 0L
        fun settle(shot: String? = null) {
            repeat(40) { time += 16_000_000; scene.render(time) }
            if (shot == null) return
            val image = scene.render(time)
            System.getenv("KT_SHOTS")?.let { File(it, "$name-$shot.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
        }
    }

    private fun stage(name: String, width: Int, height: Int, theme: AppThemeMode, content: @Composable () -> Unit) =
        Stage(ImageComposeScene(width * 2, height * 2, Density(2f)) {
            SoundTuneTheme(themeMode = theme, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                Surface(Modifier.fillMaxSize()) { content() }
            }
        }, name)

    private fun Stage.all() = scene.semanticsOwners.flatMap { nodes(it.rootSemanticsNode) }

    @Test
    fun theSwitchesFollowTheAccount() {
        val state = AccountSettingsState(CoroutineScope(Dispatchers.Unconfined), { AccountSwitch.entries.associateWith { it != AccountSwitch.FAN } }, { _, on -> on }) {}
        state.load()
        val stage = stage("account", 760, 1100, AppThemeMode.DARK) { Column { AccountPrivacyGroups(state, {}, {}) } }
        stage.settle("page")
        stage.all().first { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == str("scacc_fan") } == true }
            .config[SemanticsActions.OnClick].action!!()
        assertEquals(true, state.values[AccountSwitch.FAN])
        stage.scene.close()
    }

    @Test
    fun theAccountIsOnlyDeletedOnceItsNameIsTyped() {
        var deleted = 0
        val stage = stage("account", 480, 640, AppThemeMode.LIGHT) { DeleteAccountDialog("GODSKI", false, { deleted++ }, {}) }
        stage.settle("delete")
        fun type(text: String) {
            stage.all().first { it.config.getOrNull(SemanticsActions.SetText) != null }.config[SemanticsActions.SetText].action!!(AnnotatedString(text))
            stage.settle()
        }
        fun enabled() = stage.all().first { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == str("scacc_delete_action") } == true }
            .let { it.config.getOrNull(SemanticsProperties.Disabled) == null }
        assertEquals(false, enabled())
        type("godsk")
        assertEquals(false, enabled())
        type("GODSKI")
        assertEquals(true, enabled())
        assertEquals(0, deleted)
        stage.scene.close()
    }

    /** While SoundCloud is being told, the switch must look exactly as it will once told. */
    @Test
    fun aSwitchDoesNotFlickerWhileSending() {
        val answer = kotlinx.coroutines.CompletableDeferred<Boolean?>()
        val state = AccountSettingsState(CoroutineScope(Dispatchers.Unconfined), { AccountSwitch.entries.associateWith { true } }, { _, _ -> answer.await() }) {}
        state.load()
        val stage = stage("account", 760, 1100, AppThemeMode.DARK) { Column { AccountPrivacyGroups(state, {}, {}) } }
        state.set(AccountSwitch.FAN, false)
        stage.settle("sending")
        fun row() = stage.all().first { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == str("scacc_fan") } == true }
        assertEquals(null, row().config.getOrNull(SemanticsProperties.Disabled))
        answer.complete(false)
        stage.settle("sent")
        assertEquals(false, state.values[AccountSwitch.FAN])
        stage.scene.close()
    }

    @Test
    fun theFarewellIsDrawn() {
        val stage = stage("account", 480, 640, AppThemeMode.DARK) { AccountDeletedDialog {} }
        stage.settle("deleted")
        assertEquals(true, stage.all().any { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == str("scacc_deleted_title") } == true })
        stage.scene.close()
    }
}
