package com.alananasss.kittytune.ui.profile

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
import com.alananasss.kittytune.data.account.MutualFriends
import com.alananasss.kittytune.data.account.Subscription
import com.alananasss.kittytune.data.account.subscriptions
import com.alananasss.kittytune.data.musicimport.ImportedLikesOutcome
import com.alananasss.kittytune.data.musicimport.MusicApi
import com.alananasss.kittytune.data.studio.UploadQuota
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.account.SubscriptionGroup
import com.alananasss.kittytune.ui.musicimport.ConnectedService
import com.alananasss.kittytune.ui.musicimport.ImportedLikesContent
import com.alananasss.kittytune.ui.musicimport.ImportedLikesState
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.google.gson.JsonParser
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class ProfileManagementRenderTest {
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

    private val now = CoroutineScope(Dispatchers.Unconfined)
    private fun Stage.texts() = all().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }

    @Test
    fun plansAreRead() {
        fun plans(text: String) = JsonParser.parseString(text).asJsonObject.subscriptions()
        assertEquals(emptyList<Subscription>(), plans("""{"plan":{"id":"none","plan_id":"none","plan_name":"SoundCloud Free"},"creator_plan":{"plan_id":"none"}}"""))
        val both = plans("""{"plan":{"plan_id":"high_tier","plan_name":"Go+","vendor":"google_play"},"creator_plan":{"plan_id":"creator-pro-unlimited","plan_name":"Artist Pro","vendor":"web"}}""")
        assertEquals(listOf("Artist Pro" to true, "Go+" to false), both.map { it.name to it.creator })
        assertEquals("https://play.google.com/store/account/subscriptions", both[1].store)
    }

    @Test
    fun thePiecesAreDrawn() {
        val names = listOf("Ann", "Basile", "Chloe").mapIndexed { i, name -> User(id = i + 1L, username = name, avatarUrl = null) }
        val likes = ImportedLikesState(now, listOf(ConnectedService(MusicApi.SPOTIFY, "Spotify", "a"), ConnectedService(MusicApi.DEEZER, "Deezer", "b")),
            { if (it == "a") 128 else 0 }, { ImportedLikesOutcome.REMOVED }, { ImportedLikesOutcome.MOVED }, {}).also { it.load() }
        for (theme in listOf(AppThemeMode.DARK, AppThemeMode.LIGHT)) {
            val stage = stage("profile-$theme", 520, 900, theme) {
                Column(Modifier.padding(16.dp)) {
                    FollowedByLine(MutualFriends(names, 12, null), {})
                    TrueFriendsRow({})
                    SpotlightInvite({})
                    SubscriptionGroup(emptyList(), UploadQuota(3000, 10800))
                    ImportedLikesContent(likes)
                }
            }
            stage.settle("pieces")
            assertEquals(true, stage.texts().any { it == str("friends_followed_by_more", "Ann, Basile", 10) })
            assertEquals(1, stage.texts().count { it == str("imported_likes_remove") })
            stage.scene.close()
        }
    }

    @Test
    fun theSpotlightIsEdited() {
        fun source(limit: Int) = object : SpotlightSource {
            fun track(id: Int) = SpotlightItem(track = Track(id = id.toLong(), title = "Track number $id", artworkUrl = null, durationMs = 1000, user = null))
            override suspend fun limit() = limit
            override suspend fun pinned() = listOf(track(1), track(2))
            override suspend fun own(tab: SpotlightTab, next: String?) = SpotlightPage((1..6).map(::track), null)
            override suspend fun save(items: List<SpotlightItem>) = true
        }
        for ((name, limit) in listOf("open" to 5, "locked" to 0)) {
            val editor = SpotlightEditor(now, source(limit)).also { it.load() }
            val stage = stage("spotlight", 480, 760, AppThemeMode.DARK) { Column(Modifier.padding(16.dp)) { SpotlightEditorContent(editor) {} } }
            stage.settle(name)
            assertEquals(limit == 0, str("spotlight_locked_title") in stage.texts())
            if (limit > 0) {
                stage.all().first { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Track number 3" } == true }
                    .config[SemanticsActions.OnClick].action!!()
                assertEquals(listOf(1L, 2L, 3L), editor.pinned.map { it.track!!.id })
            }
            stage.scene.close()
        }
    }
}
