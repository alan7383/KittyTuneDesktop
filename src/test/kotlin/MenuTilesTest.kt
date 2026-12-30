import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.main.MenuTiles
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The arrangement of the options-menu tiles (issue #33).
 *
 * Worth pinning down because the tricky part is not the drag: it is that a menu only ever shows a
 * subset of the tiles it could show — a local file has no comments, a station has no details — so an
 * arrangement has to be stored over the whole catalogue and applied to whatever happens to be
 * present, without disturbing tiles the reader never touched.
 */
class MenuTilesTest {

    private fun arrange(present: List<String>, order: List<String> = emptyList(), hidden: Set<String> = emptySet()) =
        MenuTiles.arrange(present, order, hidden) { it }

    @Test
    fun `no arrangement leaves the built-in order alone`() {
        val present = listOf("a", "b", "c")
        assertEquals(present, arrange(present))
    }

    @Test
    fun `hidden tiles are dropped`() {
        assertEquals(listOf("a", "c"), arrange(listOf("a", "b", "c"), hidden = setOf("b")))
    }

    @Test
    fun `a moved tile comes first`() {
        assertEquals(listOf("c", "a", "b"), arrange(listOf("a", "b", "c"), order = listOf("c")))
    }

    @Test
    fun `tiles nobody moved keep their built-in sequence`() {
        // Only "d" was arranged; a, b, c must not be reshuffled among themselves.
        assertEquals(
            listOf("d", "a", "b", "c"),
            arrange(listOf("a", "b", "c", "d"), order = listOf("d")),
        )
    }

    @Test
    fun `an order naming tiles this menu does not have is harmless`() {
        assertEquals(listOf("b", "a"), arrange(listOf("a", "b"), order = listOf("zzz", "b")))
    }

    @Test
    fun `a tile added in a later version turns up rather than disappearing`() {
        // A stored order written before "new" existed.
        val stored = listOf("b", "a")
        assertTrue("new" in arrange(listOf("a", "b", "new"), order = stored))
        assertEquals(listOf("b", "a", "new"), arrange(listOf("a", "b", "new"), order = stored))
    }

    @Test
    fun `moving splices into the whole catalogue, not into what was on screen`() {
        val menu = PlayerPreferences.MENU_TRACK
        val catalogue = MenuTiles.TRACK.map { it.id }
        val order = MenuTiles.moved(menu, stored = emptyList(), fromId = "trim", toId = "like")

        assertEquals("trim", order.first())
        // Everything else is still there, still in its built-in relative order.
        assertEquals(catalogue.filterNot { it == "trim" }, order.drop(1))
    }

    @Test
    fun `moving a tile that is not there changes nothing`() {
        val stored = listOf("share")
        assertEquals(stored, MenuTiles.moved(PlayerPreferences.MENU_TRACK, stored, "nope", "like"))
        assertEquals(stored, MenuTiles.moved(PlayerPreferences.MENU_TRACK, stored, "like", "like"))
    }

    @Test
    fun `every catalogue id is unique`() {
        listOf(MenuTiles.TRACK, MenuTiles.PLAYLIST).forEach { tiles ->
            val ids = tiles.map { it.id }
            assertEquals(ids.size, ids.distinct().size, "duplicate ids in $ids")
        }
    }

    /**
     * A tile the menu builds but the catalogue does not list can be neither hidden nor moved: the settings
     * screen and the stored arrangement only know the catalogue. That is how the duet tile ended up stuck.
     */
    @Test
    fun `every tile the options menu builds is in the catalogue`() {
        val source = java.io.File("src/main/kotlin/com/alananasss/kittytune/ui/main/TrackOptionsOverlays.kt").readText()
        val built = Regex("""MenuOptionItem\(\s*"([a-z_]+)"|id = "([a-z_]+)"""")
            .findAll(source)
            .map { it.groupValues[1].ifEmpty { it.groupValues[2] } }
            .toSet()
        val known = (MenuTiles.TRACK + MenuTiles.PLAYLIST).map { it.id }.toSet()
        assertTrue(built.isNotEmpty(), "no tile ids found; the pattern no longer matches the menu code")
        assertEquals(emptySet(), built - known, "tiles missing from MenuTiles")
    }

    @Test
    fun `track menu removes requested items and keeps details, radio and download`() {
        val ids = MenuTiles.TRACK.map { it.id }.toSet()
        val removed = setOf(
            "repeat",
            "shuffle",
            "comments",
            "lyrics",
            "go_artist",
            "duet_lyrics_blacklist",
        )
        removed.forEach { id ->
            assertFalse(id in ids, "Track menu should not include removed tile '$id'")
        }
        assertTrue("details" in ids, "Track menu should keep details tile")
        assertTrue("track_radio" in ids, "Track menu should keep track_radio")
        assertFalse("save_to_downloads" in ids, "Track menu should not include save_to_downloads")
        assertTrue("download" in ids, "Track menu should keep download tile")
        assertTrue("together_live" in ids, "Track menu should keep together_live tile")
    }

    @Test
    fun `track menu strings use hide artist and keep inline live listen along`() {
        val source = java.io.File("src/main/kotlin/com/alananasss/kittytune/ui/main/TrackOptionsOverlays.kt").readText()
        assertFalse(source.contains("viewModel.showLiveListenDialog = true"), "Menu tile must open Live Listen inline, not in center dialog")
        assertTrue(source.contains("TrackMenuPage.LIVE_LISTEN"), "Menu must switch inline to TrackMenuPage.LIVE_LISTEN")
        assertTrue(source.contains("LiveListenContent("), "Inline Live Listen view must reuse LiveListenContent")
        assertEquals("Hide artist", Strings.english("menu_block_artist"))
        assertEquals("Unhide artist", Strings.english("menu_unblock_artist"))
        assertEquals("Download", Strings.english("btn_download"))
    }

    @Test
    fun `report waits in the settings until it is turned on`() {
        val before = com.alananasss.kittytune.core.Prefs.flow.value
        try {
            val prefs = PlayerPreferences()
            val track = PlayerPreferences.MENU_TRACK
            prefs.resetMenuTiles(track)
            assertEquals(setOf("report"), prefs.getHiddenMenuTiles(track))
            assertEquals(emptySet(), prefs.getHiddenMenuTiles(PlayerPreferences.MENU_PLAYLIST))
            // Saved by an older version, which did not know about it.
            com.alananasss.kittytune.core.Prefs.putString("menu_tiles_hidden_$track", "trim")
            assertEquals(setOf("trim", "report"), prefs.getHiddenMenuTiles(track))
            prefs.setHiddenMenuTiles(track, setOf("trim"))
            assertEquals(setOf("trim"), prefs.getHiddenMenuTiles(track))
            prefs.resetMenuTiles(track)
            assertEquals(setOf("report"), prefs.getHiddenMenuTiles(track))
        } finally {
            com.alananasss.kittytune.core.Prefs.restore(before)
        }
    }

    @Test
    fun `a new tile joins a saved arrangement next to its neighbour`() {
        val saved = listOf("download") + MenuTiles.TRACK.map { it.id }.filter { it != "download" && it != "track_insights" }
        val full = MenuTiles.withNewTiles(PlayerPreferences.MENU_TRACK, saved)
        assertEquals(full.indexOf("edit_track") + 1, full.indexOf("track_insights"))
        assertEquals(saved, full - "track_insights")
        assertEquals(emptyList(), MenuTiles.withNewTiles(PlayerPreferences.MENU_TRACK, emptyList()))
    }
}
