package com.alananasss.kittytune.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.search.LibraryHit
import com.alananasss.kittytune.data.search.LibraryIndex
import com.alananasss.kittytune.data.search.SearchSuggester
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class SearchSuggestionsRenderTest {
    private val index = LibraryIndex(
        listOf(User(1, "Daft Punk", null)),
        listOf(Track(10, "Daft Punk Is Playing at My House", null, 1000, User(3, "LCD Soundsystem", null))),
        listOf(Playlist(20, "Daft & friends", null, null, 3, user = null)),
    )
    private val proposed = listOf("daft punk", "daft punk one more time", "daft punk remix", "daft punk alive 2007", "daft punk set")

    private fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)

    private fun draw(name: String, width: Int, theme: AppThemeMode, down: Int, press: String?): List<String> = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())
        val opened = mutableListOf<String>()
        val suggester = SearchSuggester(scope, { index }) { proposed }
        suggester.typed("daft")
        withTimeout(5_000) { while (suggester.proposals.isEmpty() || suggester.hits.size < 3) delay(5) }
        repeat(down) { suggester.move(1) }
        val scene = ImageComposeScene(width * 2, 260, Density(2f)) {
            SoundTuneTheme(themeMode = theme, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                Surface(Modifier.fillMaxSize()) { Column { SearchSuggestions(suggester, 16.dp, { opened += it.key }, { opened += it }) } }
            }
        }
        repeat(60) { scene.render(it * 16_000_000L).close() }
        val image = scene.render(61 * 16_000_000L)
        System.getenv("KT_SHOTS")?.let { File(it, "$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
        if (press != null) scene.semanticsOwners.flatMap { nodes(it.rootSemanticsNode) }.first { node ->
            node.config.getOrNull(SemanticsActions.OnClick) != null && node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == press } == true
        }.config[SemanticsActions.OnClick].action!!()
        scene.close(); scope.cancel()
        opened
    }

    @Test
    fun aCardOpensAndAProposalSearches() {
        assertEquals(listOf("artist_1"), draw("suggest-wide", 860, AppThemeMode.DARK, down = 0, press = "Daft Punk"))
        assertEquals(listOf("daft punk remix"), draw("suggest-wide-light", 860, AppThemeMode.LIGHT, down = 5, press = "daft punk remix"))
        draw("suggest-phone", 380, AppThemeMode.DARK, down = 0, press = null)
        draw("suggest-phone-light", 380, AppThemeMode.LIGHT, down = 0, press = null)
    }
}
