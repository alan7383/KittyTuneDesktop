import com.alananasss.kittytune.domain.Comment
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.ui.player.CommentFeed
import com.alananasss.kittytune.ui.player.CommentSort
import org.junit.Assert.*
import org.junit.Test

class CommentFeedTest {
    private val a = Track(1, "A", null, 90000, null)
    private val b = a.copy(id = 2, title = "B")
    private val parent = Comment(4, "hello", "", 100L, null)
    private val mention = Comment(5, "@friend", "", 100L, null)
    private val feed = CommentFeed(a, CommentSort.NEWEST)

    @Test fun panelAndSheetHaveIndependentTargets() {
        val sheet = CommentFeed(b, CommentSort.NEWEST, sheet = true)
        val post = feed.submission("A", null, a, 300)!!
        assertEquals(1L, post.feed.track.id)
        assertEquals(300L, post.timestamp)
        assertFalse(sheet.matches(a))
        assertEquals(0L, sheet.submission("B", null, a, 300)!!.timestamp)
        assertTrue(sheet.matches(b))
        assertFalse(feed.matches(a.copy(source = "youtube")))
    }

    @Test fun latePagesCannotReplaceRowsCursorOrLoading() {
        val stale = feed.begin(true)!!
        val fresh = feed.begin(true)!!
        feed.finish(stale, true)
        assertTrue(feed.loading)
        feed.accept(fresh, listOf(parent), "second")
        feed.finish(fresh, false)
        feed.accept(stale, listOf(mention), "wrong")
        assertEquals(listOf(parent), feed.rows.toList())
        assertEquals("second", feed.next)
        assertNotNull(feed.begin(false))
        assertNull(feed.begin(false))
    }

    @Test fun unsupportedTracksCannotReadOrPost() {
        for (source in listOf("local", "youtube", "spotify", "youtube_music")) {
            val unsupported = CommentFeed(a.copy(source = source), CommentSort.NEWEST)
            assertNull(unsupported.begin(true))
            assertNull(unsupported.submission("test", null, a, 1))
        }
    }

    @Test fun composersKeepExplicitParentsAndRejectDoubleClicks() {
        feed.reply = parent
        assertNull(feed.submission("top", null, a, 42)!!.parentId)
        val post = feed.submission("reply", parent, a, 42)!!
        assertEquals(parent.id, post.parentId)
        assertEquals(100L, post.timestamp)
        assertTrue(feed.beginPost())
        assertFalse(feed.beginPost())
        feed.posting = false
        assertTrue(feed.beginPost())
    }

    @Test fun mentionsAreNotThreadsAndRepliesKeepTheirIdentity() {
        val nested = parent.copy(replies = listOf(mention))
        val other = Comment(6, "@someone", "", 100L, null)
        feed.accept(feed.begin(true)!!, listOf(nested, other, other), null)
        assertEquals(2, feed.rows.size)
        assertEquals(listOf(mention), feed.rows.first().replies)
        feed.reply = nested
        feed.rows[0] = nested.copy(isLiked = true, likesCount = 1)
        assertEquals(feed.reply?.id, feed.rows.first().id)
    }

    @Test fun rejectedLikesAndUnlikesKeepConfirmedState() {
        for (liked in listOf(false, true)) {
            val original = parent.copy(isLiked = liked, likesCount = 7)
            feed.rows.clear()
            feed.rows.add(original)
            val error = com.google.gson.JsonParser.parseString("""{"errors":[{}]}""").asJsonObject
            assertFalse(feed.confirmReaction(original, error))
            assertEquals(original, feed.rows.single())
            val success = com.google.gson.JsonParser.parseString(
                """{"data":{"upsertInteraction":{},"removeInteraction":true}}"""
            ).asJsonObject
            assertTrue(feed.confirmReaction(original, success))
            assertEquals(!liked, feed.rows.single().isLiked)
            assertEquals(if (liked) 6 else 8, feed.rows.single().likesCount)
        }
    }

    @Test fun postAndRefreshCanReturnTheSameRow() {
        feed.rows.add(parent)
        feed.insertPosted(null, parent)
        feed.insertPosted(parent.id, mention)
        feed.insertPosted(parent.id, mention)
        assertEquals(listOf(mention), feed.rows.single().replies)
    }

    @Test fun retryClearsFailureEvenWhenServerReturnsNoComments() {
        feed.finish(feed.begin(true)!!, true)
        assertTrue(feed.failed)
        val retry = feed.begin(true)!!
        feed.accept(retry, emptyList(), null)
        feed.finish(retry, false)
        assertFalse(feed.failed)
        assertFalse(feed.loading)
        assertTrue(feed.rows.isEmpty())
    }
}
