package com.alananasss.kittytune.data.sections

import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.home.HomeLayout
import com.alananasss.kittytune.ui.home.SectionType
import com.google.gson.JsonParser
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The shapes below are cut down from a real `homeSdui` answer (2026-12), with made-up names and ids: one section of
 * each kind the page draws, plus their upsell placeholder, which must be dropped.
 */
class HomeSduiParsingTest {

    private var previousLanguage: String? = null

    @Before
    fun english() {
        previousLanguage = Strings.appLanguage
        Strings.appLanguage = "en"
    }

    @After
    fun restore() {
        Strings.appLanguage = previousLanguage ?: "en"
    }

    private val user = """{"__typename":"User","urn":"soundcloud:users:42","username":"someone","avatarUrl":"https://i1.sndcdn.com/avatars-a-large.jpg","userAvatarUrlTemplate":"https://i1.sndcdn.com/avatars-a-{size}.jpg","verified":false,"followersCount":12,"tracksCount":3}"""
    private fun track(id: Long) = """{"__typename":"Track","urn":"soundcloud:tracks:$id","trackTitle":"Song $id","fullDuration":120000,"trackArtworkUrlTemplate":"https://i1.sndcdn.com/artworks-x-{size}.jpg","counts":{"plays":1500,"likes":20},"trackUser":$user}"""
    private fun systemPlaylist(feature: String) = """{"__typename":"Playlist","urn":"soundcloud:system-playlists:$feature:42","playlistTitle":"$feature","playlistArtworkUrlTemplate":"https://al.sndcdn.com/labs-1-{size}.jpg?q=x","trackCount":50,"playlistType":"RECOMMENDATIONS","featureName":"$feature","playlistUser":$user}"""
    private val album = """{"__typename":"Playlist","urn":"soundcloud:playlists:777","playlistTitle":"An album","playlistArtworkUrlTemplate":"https://i1.sndcdn.com/artworks-y-{size}.jpg","trackCount":9,"playlistType":"ALBUM","releaseDate":"2013-05-14","playlistUser":$user}"""

    private val page = """
    {"sections":[
      {"__typename":"ShortcutsSection","urn":"soundcloud:sections:home-get-back","title":null,"rows":2,"columns":2,
       "results":[$album,${systemPlaylist("track-stations")}],
       "action":{"__typename":"ShortcutAction","caption":"Your likes","operation":{"__typename":"LinkOperation","url":"soundcloud://direct/likes"},"icon":"https://i1.sndcdn.com/icon.png"}},
      {"__typename":"ContentWallSection","urn":"soundcloud:sections:home-trending-by-genre","title":"Trending by genre","itemsPerColumn":3,
       "results":[{"result":${track(1)}},{"result":${track(2)}}],
       "filters":[{"__typename":"FilterAction","caption":"Electronic","selected":true,"color":"violet","operation":{"__typename":"ReplaceOperation","target":"SINGLE_SECTION","params":"AAA"}},
                  {"__typename":"FilterAction","caption":"Hip Hop","selected":false,"color":"violet","operation":{"__typename":"ReplaceOperation","target":"SINGLE_SECTION","params":"BBB"}}]},
      {"__typename":"PlaceholderSection","urn":"soundcloud:sections:home-upsell-banner"},
      {"__typename":"CarouselSection","urn":"soundcloud:sections:home-artist-stations","title":"Discover with Stations","carouselStyle":"CLASSIC",
       "results":[{"metadata":{"description":"Based on someone"},"result":${systemPlaylist("artist-stations")}}]},
      {"__typename":"RepostCarouselSection","urn":"soundcloud:sections:home-reposts","title":"Reposts by people you follow",
       "results":[{"urn":"soundcloud:reposts:1","createdAt":"2026/12/11 22:49:40 +0000","caption":"listen","target":${track(3)},"user":$user,
                   "reactions":{"reactionCounts":[{"reactionTypeValueUrn":"sc:interactiontypevalue:1f525","count":2},{"reactionTypeValueUrn":"sc:interactiontypevalue:1f44f","count":0}],"userInteractions":["sc:interactiontypevalue:1f525"]}},
                  {"urn":"soundcloud:reposts:2","createdAt":"2026/12/10 10:00:00 +0000","caption":null,"target":$album,"user":$user}]},
      {"__typename":"PairSection","urn":"soundcloud:sections:home-your-discoveries","title":"Your Discoveries",
       "results":[{"metadata":{"description":"Hidden gems from the archive","backgroundImage":"https://i1.sndcdn.com/bg.png"},"result":${systemPlaylist("deep-cuts")}},
                  {"metadata":{"description":"Something new they wrote","backgroundImage":null},"result":${systemPlaylist("something-new")}}]},
      {"__typename":"SuggestionsSection","urn":"soundcloud:sections:home-hot-for-you","title":"Hot For You 🔥","subtitle":"TODAY'S PICK",
       "results":[{"metadata":{"reason":{"description":"80 people just shared this track","icon":"https://i1.sndcdn.com/r.png"}},"result":${track(4)}}]},
      {"__typename":"UpdateCarouselSection","urn":"soundcloud:sections:home-artists-shortcuts","title":"Latest from artists you follow",
       "results":[{"result":${track(5)},"metadata":{"caption":"NEW TRACK","actor":$user}},{"result":$album,"metadata":{"caption":"NEW ALBUM","actor":$user}}]},
      {"__typename":"PromoCarouselSection","urn":"soundcloud:sections:home-promo-campaign-x","title":null,
       "header":{"text":null,"image":"https://i1.sndcdn.com/logo.png"},"backgroundImage":{"landscape":null},
       "mainResult":$album,"mainImage":"https://i1.sndcdn.com/main.png","description":"An editorial show","results":[$album,$user]},
      {"__typename":"ContentWallSection","urn":"soundcloud:sections:home-liked-by-your-crew","title":"Liked by people you follow","itemsPerColumn":3,
       "results":[{"result":${track(6)}}],"filters":[]}
    ]}
    """.trimIndent()

    private val sections by lazy { HomeSdui.parsePage(JsonParser.parseString(page).asJsonObject) }

    @Test
    fun `a repost knows the emoji left on it`() {
        val (first, second) = sections.first { it.layout == HomeLayout.REPOSTS }.notes!!.map { it!! }
        assertEquals(listOf("soundcloud:reposts:1", "soundcloud:tracks:3"), listOf(first.repostUrn, first.repostOf))
        assertEquals(mapOf("🔥" to 2), first.reactions)
        assertEquals(listOf("🔥"), first.myReactions)
        assertEquals(emptyMap<String, Int>(), second.reactions)
        assertEquals("👏", com.alananasss.kittytune.data.notifications.reactionEmoji("sc:interactiontypevalue:1f44f"))
    }

    @Test
    fun `every drawable section is kept in order and the upsell placeholder is dropped`() {
        assertEquals(
            listOf(
                HomeLayout.SHORTCUTS, HomeLayout.CONTENT_WALL, HomeLayout.CAROUSEL, HomeLayout.REPOSTS, HomeLayout.PAIR,
                HomeLayout.SPOTLIGHT, HomeLayout.UPDATES, HomeLayout.PROMO, HomeLayout.CONTENT_WALL,
            ),
            sections.map { it.layout },
        )
        assertTrue(sections.none { it.urn!!.contains("upsell") })
        // Keys are what the page's list is keyed on: they must not collide.
        assertEquals(sections.size, sections.map { it.key }.toSet().size)
    }

    @Test
    fun `the genre wall keeps its chips and their replace params`() {
        val wall = sections[1]
        assertEquals(SectionType.TRACKS_ROW, wall.type)
        assertEquals(3, wall.rows)
        assertEquals(listOf("Electronic", "Hip Hop"), wall.filters!!.map { it.caption })
        assertEquals(listOf(true, false), wall.filters!!.map { it.selected })
        assertEquals("BBB", wall.filters!![1].params)
        val first = wall.content.first() as Track
        assertEquals(1L, first.id)
        assertEquals(120000L, first.durationMs)
        assertEquals(1500, first.playbackCount)
        // The {size} template becomes the api-v2 "large" the rest of the app upgrades.
        assertEquals("https://i1.sndcdn.com/artworks-x-large.jpg", first.artworkUrl)
        assertEquals("someone", first.user!!.username)
    }

    @Test
    fun `system playlists keep their urn so they open as system playlists`() {
        val station = sections[2].content.single() as Playlist
        assertEquals("soundcloud:system-playlists:artist-stations:42", station.urn)
        assertEquals("system-playlist", station.kind)
        assertEquals("system_playlist:soundcloud:system-playlists:artist-stations:42", com.alananasss.kittytune.ui.main.getStationNavId(station))
        assertEquals("Based on someone", sections[2].notes!!.single()!!.text)
    }

    @Test
    fun `albums are albums`() {
        val album = sections[0].content.first() as Playlist
        assertTrue(album.isRealAlbum)
        assertEquals(777L, album.id)
        assertEquals("2013-05-14", album.releaseDate)
    }

    @Test
    fun `reposts carry who reposted, when and what they said, one note per item`() {
        val reposts = sections[3]
        assertEquals(2, reposts.content.size)
        assertEquals(reposts.content.size, reposts.notes!!.size)
        val note = reposts.notes!![0]!!
        assertEquals("listen", note.text)
        assertEquals("someone", note.actor!!.username)
        assertEquals("2026/12/11 22:49:40 +0000", note.date)
        assertNull(reposts.notes!![1]!!.text)
        assertTrue(reposts.content[1] is Playlist)
    }

    @Test
    fun `known system playlists get our description, unknown ones keep theirs`() {
        val pair = sections[4]
        assertEquals("Hidden gems from the archive", pair.notes!![0]!!.text)
        assertEquals("https://i1.sndcdn.com/bg.png", pair.notes!![0]!!.image)
        assertEquals("Something new they wrote", pair.notes!![1]!!.text)
    }

    @Test
    fun `the pick of the day keeps its reason and gets our subtitle`() {
        val pick = sections[5]
        assertEquals("Today's pick", pick.subtitle)
        assertEquals("80 people just shared this track", pick.notes!!.single()!!.text)
        assertEquals("Hot for you", pick.title)
    }

    @Test
    fun `updates translate their caption and keep the artist`() {
        val updates = sections[6]
        assertEquals(listOf("New track", "New album"), updates.notes!!.map { it!!.text })
        assertEquals("someone", updates.notes!![0]!!.actor!!.username)
    }

    @Test
    fun `a promo puts its main result first without repeating it`() {
        val promo = sections[7]
        assertNotNull(promo.promo)
        assertTrue(promo.promo!!.hasMain)
        assertEquals("An editorial show", promo.promo!!.description)
        assertEquals(2, promo.content.size)
        assertTrue(promo.content[0] is Playlist)
        assertTrue(promo.content[1] is User)
    }

    @Test
    fun `shortcuts keep the likes action`() {
        val shortcuts = sections[0]
        assertEquals("soundcloud://direct/likes", shortcuts.action!!.url)
        assertEquals(2, shortcuts.columns)
    }

    @Test
    fun `the crew wall is not given the liked-by subtitle`() {
        val crew = sections[8]
        assertEquals("Liked by people you follow", crew.title)
        assertNull(crew.subtitle)
        assertFalse(crew.filters?.isNotEmpty() == true)
    }
}
