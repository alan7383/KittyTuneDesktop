import com.alananasss.kittytune.data.artist.ArtistClips
import com.alananasss.kittytune.data.artist.Clip
import com.alananasss.kittytune.ui.profile.ArtistOrder
import org.junit.Test
import kotlin.test.assertEquals

/** Which search results count as the artist's own music videos (tester's list, 5.5). */
class ArtistClipsTest {

    private fun clip(title: String, uploader: String, durationSec: Long = 220L) =
        Clip("https://youtube.com/watch?v=" + title.hashCode(), title, uploader, null, durationSec, 1_000L)

    @Test
    fun `paired rendition falls back within the chosen resolution cap`() {
        val fourK = ArtistClips.ClipStream("4k", 2160, "separate-audio", mimeType = "video/mp4; codecs=\"avc1.640028\"")
        val hdAv1 = ArtistClips.ClipStream("hd-av1", 720, "separate-audio", mimeType = "video/mp4; codecs=\"av01.0.05M.08\"")
        val hdH264 = ArtistClips.ClipStream("hd-h264", 720, "separate-audio", mimeType = "video/mp4; codecs=\"avc1.64001f\"")
        val muxed = ArtistClips.ClipStream("muxed", 360, mimeType = "video/mp4; codecs=\"avc1.42001E\"")
        val streams = listOf(muxed, fourK, hdAv1, hdH264, hdH264)
        assertEquals(listOf(fourK, hdH264, hdAv1, muxed), ArtistClips.playbackOrder(streams, 2160))
        assertEquals(listOf(hdH264, hdAv1, muxed), ArtistClips.playbackOrder(streams, 720))
    }

    @Test
    fun `keeps the artist's own videos and drops everyone else's`() {
        val found = listOf(
            clip("Rihanna - Umbrella (Official Music Video) ft. JAY-Z", "Rihanna"),
            clip("Shakira - Can't Remember to Forget You ft. Rihanna", "Shakira"),
            clip("Rihanna - Diamonds", "RihannaVEVO"),
            clip("Rihanna - Stay (Lyrics)", "Lyrics Channel"),
            clip("Umbrella", "Rihanna - Topic"),
            clip("Rihanna - Work (Teaser)", "Rihanna", durationSec = 30L),
            clip("Rihanna - Umbrella (Orange Version)", "Rihanna"),
        )
        assertEquals(
            listOf("Rihanna - Umbrella (Official Music Video) ft. JAY-Z", "Rihanna - Diamonds"),
            ArtistClips.pickClips(ArtistClips.namesOf("Rihanna"), found).map { it.title },
        )
    }

    @Test
    fun `a title starting with the artist counts even from another channel`() {
        val found = listOf(clip("9mice - NEW-YORK (клип)", "Some Label"), clip("NEW-YORK", "Some Label"))
        assertEquals(listOf("9mice - NEW-YORK (клип)"), ArtistClips.pickClips(ArtistClips.namesOf("9mice"), found).map { it.title })
    }

    @Test
    fun `a duo is looked for as each member, whatever joins their names`() {
        assertEquals(listOf("Kai Angel & 9mice", "Kai Angel", "9mice"), ArtistClips.namesOf("Kai Angel & 9mice"))
        assertEquals(listOf("A / B", "A", "B"), ArtistClips.namesOf("A / B"))
        assertEquals(listOf("A + B", "A", "B"), ArtistClips.namesOf("A + B"))
        assertEquals(listOf("A, B", "A", "B"), ArtistClips.namesOf("A, B"))
        assertEquals(listOf("Rihanna"), ArtistClips.namesOf("Rihanna"))
    }

    @Test
    fun `a duo keeps each member's own videos, not only the ones they made together`() {
        val found = listOf(
            clip("Kai Angel & 9mice - TV (Official Video)", "kai angel"),
            clip("Kai Angel - gladiator (Official Music Video)", "kai angel"),
            clip("9mice - u+me (official music video)", "9mice"),
            clip("Kai Angel - jennifer's body (текст)", "Blademp3"),
            clip("Kai Angel - PRADA PARTY (Official Music Video)", "viperrviperrviperr"),
            clip("Kai Angel - gladiator (slowed + reverb)", "Some Channel"),
            clip("Kai Angel & 9mice - Pitch Black (Visualizer)", "kai angel"),
            clip("Someone Else - Kai Angel type beat", "Beats"),
        )
        val titles = ArtistClips.pickClips(ArtistClips.namesOf("Kai Angel & 9mice"), found).map { it.title }
        assertEquals(
            listOf(
                "Kai Angel & 9mice - TV (Official Video)",
                "Kai Angel - gladiator (Official Music Video)",
                "9mice - u+me (official music video)",
                "Kai Angel - PRADA PARTY (Official Music Video)",
            ),
            titles,
        )
    }

    @Test
    fun `a video marked as one comes before a bare title`() {
        val found = listOf(clip("Rihanna - Diamonds", "Rihanna"), clip("Rihanna - Umbrella (Official Music Video)", "Rihanna"))
        assertEquals(
            listOf("Rihanna - Umbrella (Official Music Video)", "Rihanna - Diamonds"),
            ArtistClips.pickClips(listOf("Rihanna"), found).map { it.title },
        )
    }

    @Test
    fun `homeClips retains clips in state flow and returns empty for empty likes`() = kotlinx.coroutines.runBlocking {
        val testClips = listOf(clip("Rihanna - Umbrella (Official Music Video)", "Rihanna"))
        ArtistClips.setHomeClipsForTesting(testClips)
        assertEquals(testClips, ArtistClips.homeClips.value)

        val emptyResult = ArtistClips.loadHomeClips(emptyList())
        assertEquals(emptyList(), emptyResult)
    }

    @Test
    fun `homeClips order puts newest clip on the left and oldest on the right`() {
        val older = Clip("url-old", "Old Clip", "Artist", null, 200L, 100L, publishedAtMs = 1_000_000L)
        val mid = Clip("url-mid", "Mid Clip", "Artist", null, 200L, 100L, publishedAtMs = 5_000_000L)
        val newest = Clip("url-new", "New Clip", "Artist", null, 200L, 100L, publishedAtMs = 9_000_000L)
        val undated = Clip("url-none", "Undated Clip", "Artist", null, 200L, 100L, publishedAtMs = 0L)
        val ordered = ArtistClips.orderHomeClipsByDate(listOf(older, undated, mid, newest))
        assertEquals(listOf(newest, mid, older, undated), ordered)
    }

    @Test
    fun `textual upload dates parse relative and ISO timestamps for clip sorting`() {
        val now = 1_800_000_000_000L
        val recent = ArtistClips.parseTextualUploadDateMs("2 days ago", now)!!
        val older = ArtistClips.parseTextualUploadDateMs("3 weeks ago", now)!!
        val iso = ArtistClips.parseTextualUploadDateMs("2025-11-15", now)!!
        assert(recent > older)
        assert(iso > 0L)
    }

    @Test
    fun `previewOrder prefers H264 video-only compact streams before heavier or slower codecs`() {
        val av1 = ArtistClips.ClipStream("av1-240", 240, "audio", mimeType = "video/mp4; codecs=\"av01.0.00M.08\"", bitrate = 120_000)
        val vp9 = ArtistClips.ClipStream("vp9-240", 240, "audio", mimeType = "video/webm; codecs=\"vp9\"", bitrate = 180_000)
        val p2160 = ArtistClips.ClipStream("2160", 2160, "audio", mimeType = "video/mp4; codecs=\"avc1.640028\"", bitrate = 8_000_000)
        val p1080 = ArtistClips.ClipStream("1080", 1080, "audio", mimeType = "video/mp4; codecs=\"avc1.640028\"", bitrate = 3_000_000)
        val p480 = ArtistClips.ClipStream("480", 480, "audio", mimeType = "video/mp4; codecs=\"avc1.4d401e\"", bitrate = 600_000)
        val p360Muxed = ArtistClips.ClipStream("360-muxed", 360, null, mimeType = "video/mp4; codecs=\"avc1.42001E\"", bitrate = 500_000)
        val p360Dash = ArtistClips.ClipStream("360-dash", 360, "audio", mimeType = "video/mp4; codecs=\"avc1.4d401e\"", bitrate = 350_000)
        val p240Dash = ArtistClips.ClipStream("240-dash", 240, "audio", mimeType = "video/mp4; codecs=\"avc1.4d4015\"", bitrate = 200_000)
        val p144Dash = ArtistClips.ClipStream("144-dash", 144, "audio", mimeType = "video/mp4; codecs=\"avc1.4d400c\"", bitrate = 100_000)
        val ordered = ArtistClips.previewOrder(listOf(av1, vp9, p2160, p1080, p480, p144Dash, p360Muxed, p360Dash, p240Dash))
        assertEquals(listOf(p240Dash, p360Dash, p144Dash, p480, p1080, p2160, p360Muxed, vp9, av1), ordered)
    }

    @Test
    fun `pickClips honors an expanded limit for the all clips screen`() {
        val found = (1..20).map { i ->
            clip("Rihanna - Song $i (Official Video)", "Rihanna")
        }
        assertEquals(10, ArtistClips.pickClips(listOf("Rihanna"), found).size)
        assertEquals(20, ArtistClips.pickClips(listOf("Rihanna"), found, limit = 60).size)
    }

    @Test
    fun `clip sorting orders by newest, popular, oldest, and title`() {
        val oldest = Clip("u1", "Zebra (Official Video)", "Artist", null, 200L, viewCount = 5_000L, publishedAtMs = 1_000L)
        val newest = Clip("u2", "Alpha (Official Video)", "Artist", null, 200L, viewCount = 1_000L, publishedAtMs = 9_000L)
        val popular = Clip("u3", "Middle (Official Video)", "Artist", null, 200L, viewCount = 99_000L, publishedAtMs = 5_000L)
        val undated = Clip("u4", "Beta (Official Video)", "Artist", null, 200L, viewCount = 2_000L, publishedAtMs = 0L)
        val clips = listOf(oldest, undated, newest, popular)

        assertEquals(listOf(newest, popular, oldest, undated), ArtistOrder.sortClips(ArtistOrder.ClipSort.NEWEST, clips))
        assertEquals(listOf(popular, oldest, undated, newest), ArtistOrder.sortClips(ArtistOrder.ClipSort.POPULAR, clips))
        assertEquals(listOf(oldest, popular, newest, undated), ArtistOrder.sortClips(ArtistOrder.ClipSort.OLDEST, clips))
        assertEquals(listOf(newest, undated, popular, oldest), ArtistOrder.sortClips(ArtistOrder.ClipSort.TITLE, clips))
    }
}

