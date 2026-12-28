package com.alananasss.kittytune.data.sections

import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.SoundCloudSelectionLabels
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.home.HomeFilter
import com.alananasss.kittytune.ui.home.HomeItemNote
import com.alananasss.kittytune.ui.player.emojiCounts
import com.alananasss.kittytune.ui.player.emojiOfReaction
import com.alananasss.kittytune.ui.home.HomeLayout
import com.alananasss.kittytune.ui.home.HomeLink
import com.alananasss.kittytune.ui.home.HomePromo
import com.alananasss.kittytune.ui.home.HomeSection
import com.alananasss.kittytune.ui.home.SectionType
import com.alananasss.kittytune.utils.Logger
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * SoundCloud's own home page, as their Android app asks for it.
 *
 * Their app stopped building the home from `api-v2/mixed-selections` a while ago: the 2026.12 client asks
 * `graph.soundcloud.com/graphql` for `homeSdui`, a server-driven page of typed sections (decompiled from
 * `com.soundcloud.android.sdui`, query `SduiHome.graphql`). That page has shelves `mixed-selections` never
 * returns — reposts from the people followed, "Hot for you", "Your discoveries", "Your favorites", the tracks
 * the people followed have liked, the latest uploads of followed artists with what each one is — and gives the
 * genre chart as songs with genre chips instead of a row of playlists.
 *
 * The query is our own, cut down from theirs: same sections, same entity fragments, without the stream
 * transcodings and the dozens of fields a shelf never draws (their full query answers 500 KB, this one a third of
 * that). The player fetches a track's streams itself when they are missing, as it does for every shelf.
 *
 * Signed-in only: the endpoint answers an anonymous client with an auth error, so the caller keeps the old
 * `mixed-selections` path as the fallback and the guest path as it was.
 */
object HomeSdui {

    private const val ENDPOINT = "https://graph.soundcloud.com/graphql"

    /** How many sections to ask for per page; we also follow `pageInfo.nextCursor` up to [MAX_PAGES]. */
    private const val PAGE_SIZE = 30
    private const val MAX_PAGES = 3

    private val baseClient by lazy {
        com.alananasss.kittytune.data.network.ProxyManager.getOkHttpClient().newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    private val client: OkHttpClient
        get() = com.alananasss.kittytune.data.network.ProxyManager
            .configureOkHttpClient(baseClient.newBuilder()).build()

    /** @return all pages' sections in their order, or null when the first page could not be had. */
    suspend fun fetch(): List<HomeSection>? = withContext(Dispatchers.IO) {
        val all = mutableListOf<HomeSection>()
        val seenCursors = HashSet<String>()
        var cursor: String? = null
        var page = 0
        while (page < MAX_PAGES) {
            val data = post(actionParams = null, after = cursor) ?: if (page == 0) return@withContext null else break
            all += parsePage(data)
            val pageInfo = data.obj("pageInfo")
            val next = pageInfo?.str("nextCursor")?.takeIf { it.isNotBlank() }
            if (pageInfo?.bool("hasNextPage") != true || next == null || !seenCursors.add(next)) break
            cursor = next
            page++
        }
        all.distinctBy { it.key }.takeIf { it.isNotEmpty() }
    }

    /** The sections of a `homeSdui` answer, those this app can draw, in their order. */
    internal fun parsePage(homeSdui: JsonObject): List<HomeSection> =
        homeSdui.arr("sections").orEmpty().mapNotNull { runCatching { parseSection(it.asJsonObject) }.getOrNull() }

    /**
     * One section again, with a filter applied: what a genre chip does. Their chips carry an opaque
     * `ReplaceOperation` whose params go back as `actionParams`, and the answer is the one section, redrawn.
     */
    suspend fun replace(params: String): HomeSection? = withContext(Dispatchers.IO) {
        val data = post(actionParams = params) ?: return@withContext null
        data.arr("sections")?.firstNotNullOfOrNull { runCatching { parseSection(it.asJsonObject) }.getOrNull() }
    }

    private fun post(actionParams: String?, after: String? = null): JsonObject? = runCatching {
        val token = TokenManager.getAccessToken()
        if (token.isNullOrBlank()) return null
        val input = JsonObject().apply {
            addProperty("useLiteLayout", true)
            addProperty("first", PAGE_SIZE)
            if (actionParams != null) addProperty("actionParams", actionParams)
            if (after != null) addProperty("after", after)
        }
        val body = JsonObject().apply {
            addProperty("operationName", "HomeSduiQuery")
            addProperty("query", QUERY)
            add("variables", JsonObject().apply { add("input", input) })
        }
        val request = Request.Builder()
            .url(ENDPOINT)
            .header("Accept", "application/json; charset=utf-8")
            .header("Authorization", "OAuth $token")
            .header("User-Agent", "SoundCloud-Android/2026.12.04-beta")
            .header("Accept-Language", Strings.getAcceptLanguage())
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code != 200) {
                Logger.e("HomeSdui", "homeSdui answered ${response.code}")
                return null
            }
            val root = JsonParser.parseString(response.body?.string() ?: return null).asJsonObject
            root.obj("data")?.obj("homeSdui")
        }
    }.onFailure { Logger.e("HomeSdui", "homeSdui failed: ${it.message}") }.getOrNull()

    // ── Parsing ────────────────────────────────────────────────────────────────────────────────

    private fun parseSection(s: JsonObject): HomeSection? {
        val typename = s.str("__typename") ?: return null
        val urn = s.str("urn")
        val rawTitle = s.str("title")
        // "Mixed for alan" keeps the listener's name, as on their app; the label table would make it "Your moods".
        val labelled = if (rawTitle?.startsWith("Mixed for", ignoreCase = true) == true) rawTitle
        else SoundCloudSelectionLabels.title(urn, rawTitle)
        val title = labelled
            ?.let { com.alananasss.kittytune.utils.SoundCloudLocalizationUtils.localizeSectionTitle(it) }
            .orEmpty()
        val subtitle = localizeSubtitle(s.str("subtitle"))
            ?: SoundCloudSelectionLabels.subtitle(urn, null)

        return when (typename) {
            "CarouselSection" -> {
                val pairs = s.arr("results").orEmpty().mapNotNull { r ->
                    val o = r.asJsonObject
                    val item = entity(o.obj("result")) ?: return@mapNotNull null
                    item to HomeItemNote(text = localizeDescription(o.obj("metadata")?.str("description")))
                }
                build(title, subtitle, urn, HomeLayout.CAROUSEL, pairs)
            }
            "ContentWallSection" -> {
                val pairs = s.arr("results").orEmpty().mapNotNull { r -> entity(r.asJsonObject.obj("result"))?.let { it to null } }
                val filters = s.arr("filters").orEmpty().mapNotNull { f ->
                    val o = f.asJsonObject
                    val params = o.obj("operation")?.str("params") ?: return@mapNotNull null
                    HomeFilter(o.str("caption").orEmpty(), o.bool("selected"), params, o.str("color"))
                }
                build(title, subtitle, urn, HomeLayout.CONTENT_WALL, pairs)?.copy(
                    rows = s.int("itemsPerColumn") ?: 3,
                    filters = filters.takeIf { it.isNotEmpty() },
                )
            }
            "PairSection" -> {
                val pairs = s.arr("results").orEmpty().mapNotNull { r ->
                    val o = r.asJsonObject
                    val item = entity(o.obj("result")) ?: return@mapNotNull null
                    val meta = o.obj("metadata")
                    val feature = (item as? Playlist)?.let { featureOf(it.urn) }
                    item to HomeItemNote(
                        text = feature?.let(::describeFeature) ?: meta?.str("description"),
                        image = meta?.str("backgroundImage"),
                    )
                }
                build(title, subtitle, urn, HomeLayout.PAIR, pairs)
            }
            "SuggestionsSection" -> {
                val pairs = s.arr("results").orEmpty().mapNotNull { r ->
                    val o = r.asJsonObject
                    val item = entity(o.obj("result")) ?: return@mapNotNull null
                    val reason = o.obj("metadata")?.obj("reason")
                    item to HomeItemNote(text = reason?.str("description"), image = reason?.str("icon"))
                }
                build(title, subtitle, urn, HomeLayout.SPOTLIGHT, pairs)
            }
            "RepostCarouselSection" -> {
                val pairs = s.arr("results").orEmpty().mapNotNull { r ->
                    val o = r.asJsonObject
                    val item = entity(o.obj("target")) ?: return@mapNotNull null
                    item to HomeItemNote(
                        text = o.str("caption")?.takeIf { it.isNotBlank() },
                        actor = user(o.obj("user")),
                        date = o.str("createdAt"),
                        repostUrn = o.str("urn"),
                        repostOf = o.obj("target")?.str("urn"),
                        reactions = o.obj("reactions")?.arr("reactionCounts").orEmpty().filter { it.isJsonObject }
                            .map { it.asJsonObject }.emojiCounts("reactionTypeValueUrn"),
                        myReactions = o.obj("reactions")?.arr("userInteractions").orEmpty()
                            .mapNotNull { emojiOfReaction(it.takeIf { v -> v.isJsonPrimitive }?.asString) },
                    )
                }
                build(title, subtitle, urn, HomeLayout.REPOSTS, pairs)
            }
            "UpdateCarouselSection" -> {
                val pairs = s.arr("results").orEmpty().mapNotNull { r ->
                    val o = r.asJsonObject
                    val item = entity(o.obj("result")) ?: return@mapNotNull null
                    val meta = o.obj("metadata")
                    item to HomeItemNote(text = localizeCaption(meta?.str("caption")), actor = user(meta?.obj("actor")))
                }
                build(title, subtitle, urn, HomeLayout.UPDATES, pairs)
            }
            "PromoCarouselSection" -> {
                val main = entity(s.obj("mainResult"))
                val rest = s.arr("results").orEmpty().mapNotNull { entity(it.asJsonObject) }
                val items = (listOfNotNull(main) + rest).distinctBy(::entityKey)
                val header = s.obj("header")
                build(title, subtitle, urn, HomeLayout.PROMO, items.map { it to null })?.copy(
                    promo = HomePromo(
                        headerImage = header?.str("image"),
                        headerText = header?.str("text"),
                        description = s.str("description"),
                        mainImage = s.str("mainImage"),
                        background = s.obj("backgroundImage")?.str("landscape"),
                        hasMain = main != null,
                    ),
                )
            }
            "ShortcutsSection" -> {
                val pairs = s.arr("results").orEmpty().mapNotNull { entity(it.asJsonObject)?.let { e -> e to null } }
                val action = s.obj("action")?.let { a ->
                    HomeLink(
                        caption = a.str("caption"),
                        url = a.obj("operation")?.str("url"),
                        icon = a.str("icon"),
                    )
                }
                build(title, subtitle, urn, HomeLayout.SHORTCUTS, pairs)?.copy(
                    rows = s.int("rows") ?: 2,
                    columns = s.int("columns") ?: 2,
                    action = action,
                )
            }
            "ListPreviewSection" -> {
                val main = entity(s.obj("main"))
                val tracks = s.arr("results").orEmpty().mapNotNull { entity(it.asJsonObject) }
                val items = (listOfNotNull(main) + tracks).distinctBy(::entityKey)
                build(title, subtitle, urn, HomeLayout.LIST_PREVIEW, items.map { it to null })
            }
            "SingleSection" -> build(title, subtitle, urn, HomeLayout.SPOTLIGHT, listOfNotNull(entity(s.obj("result"))?.let { it to null }))
            "GallerySection", "SimpleListSection" ->
                build(title, subtitle, urn, HomeLayout.CAROUSEL, s.arr("results").orEmpty().mapNotNull { entity(it.asJsonObject)?.let { e -> e to null } })
            // PlaceholderSection holds upsell/ad slots (plus home-artist-uploads creator card, covered by FromYourArtistsSection);
            // BannerSection, ImageBannerSection, TextSection are promotional/upsell banners.
            else -> null
        }
    }

    private fun build(
        title: String,
        subtitle: String?,
        urn: String?,
        layout: HomeLayout,
        pairs: List<Pair<Any, HomeItemNote?>>,
    ): HomeSection? {
        if (pairs.isEmpty()) return null
        val content = pairs.map { it.first }
        val notes = pairs.map { it.second }.takeIf { list -> list.any { it != null } }
        val type = when {
            content.all { it is Track } -> SectionType.TRACKS_ROW
            content.all { it is User } -> SectionType.ARTISTS_ROW
            else -> SectionType.STATIONS_ROW
        }
        return HomeSection(title, subtitle, content, type, urn = urn, layout = layout, notes = notes)
    }

    private fun entityKey(any: Any): String = when (any) {
        is Track -> "t${any.id}"
        is Playlist -> "p${any.urn ?: any.id}"
        is User -> "u${any.id}"
        else -> any.toString()
    }

    private fun entity(o: JsonObject?): Any? = when (o?.str("__typename")) {
        "Track" -> track(o)
        "Playlist" -> playlist(o)
        "User" -> user(o)
        else -> null
    }

    private fun track(o: JsonObject): Track? {
        val urn = o.str("urn") ?: return null
        val id = urn.substringAfterLast(':').toLongOrNull() ?: return null
        val counts = o.obj("counts")
        val auth = o.obj("authorization")
        return Track(
            id = id,
            title = o.str("trackTitle"),
            artworkUrl = sized(o.str("trackArtworkUrlTemplate")),
            durationMs = o.long("fullDuration"),
            user = user(o.obj("trackUser")),
            genre = o.str("genre")?.takeIf { it.isNotBlank() },
            permalinkUrl = o.str("trackPermalinkUrl"),
            createdAt = o.str("trackCreatedAt"),
            playbackCount = counts?.long("plays")?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0,
            likesCount = counts?.long("likes")?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0,
            monetizationModel = auth?.str("monetizationModel"),
            kind = "track",
        )
    }

    private fun playlist(o: JsonObject): Playlist? {
        val urn = o.str("urn") ?: return null
        val system = urn.startsWith("soundcloud:system-playlists:")
        val id = if (system) urn.hashCode().toLong() and 0x7fffffffL else urn.substringAfterLast(':').toLongOrNull() ?: return null
        val type = o.str("playlistType")
        val setType = type?.lowercase()?.takeIf { it in setOf("album", "ep", "single", "compilation") }
        return Playlist(
            id = id,
            title = o.str("playlistTitle"),
            artworkUrl = sized(o.str("playlistArtworkUrlTemplate")),
            calculatedArtworkUrl = null,
            trackCount = o.int("trackCount"),
            user = user(o.obj("playlistUser")),
            isAlbum = setType != null,
            permalinkUrl = o.str("playlistPermalinkUrl"),
            urn = urn,
            setType = setType,
            playlistType = setType,
            releaseDate = o.str("releaseDate")?.takeIf { it.isNotBlank() },
            likesCount = o.int("likesCount") ?: 0,
            kind = if (system) "system-playlist" else "playlist",
        )
    }

    private fun user(o: JsonObject?): User? {
        o ?: return null
        val urn = o.str("urn") ?: return null
        val id = urn.substringAfterLast(':').toLongOrNull() ?: return null
        return User(
            id = id,
            username = o.str("username"),
            avatarUrl = sized(o.str("userAvatarUrlTemplate")) ?: o.str("avatarUrl"),
            city = o.str("city")?.takeIf { it.isNotBlank() },
            country = o.str("country")?.takeIf { it.isNotBlank() },
            followersCount = o.int("followersCount") ?: 0,
            trackCount = o.int("tracksCount") ?: 0,
            permalinkUrl = o.str("userPermalinkUrl"),
            verified = o.bool("verified"),
            urn = urn,
        )
    }

    /**
     * Their artwork comes as a template with `{size}` where api-v2 has `large`. Filled with `large` so every place
     * that already upgrades `large` to `t500x500` (and picks thumbnails from it) treats these like any other cover.
     */
    private fun sized(template: String?): String? =
        template?.takeIf { it.isNotBlank() }?.replace("{size}", "large")

    // ── Localization ─────────────────────────────────────────────────────────────────────────

    /** Their system playlists' kind, from the urn: `soundcloud:system-playlists:deep-cuts:123` → `deep-cuts`. */
    private fun featureOf(urn: String?): String? =
        urn?.takeIf { it.startsWith("soundcloud:system-playlists:") }?.removePrefix("soundcloud:system-playlists:")?.substringBefore(':')

    /** Their descriptions are English whatever the language; the ones we know get ours. */
    private fun describeFeature(feature: String): String? = when (feature) {
        "deep-cuts" -> str("sc_desc_deep_cuts")
        "forgotten-faves" -> str("sc_desc_forgotten_faves")
        "heavy-rotation" -> str("sc_desc_heavy_rotation")
        "always-on" -> str("sc_desc_always_on")
        "new-for-you" -> str("sc_desc_daily_drops")
        "weekly" -> str("sc_desc_weekly_wave")
        "left-on-liked" -> str("sc_desc_left_on_liked")
        "your-ride-or-dies" -> str("sc_desc_ride_or_dies")
        else -> null
    }

    private fun localizeDescription(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val based = Regex("(?i)^Based on\\s+(.+)$").matchEntire(text.trim())
        return if (based != null) str("sc_based_on", based.groupValues[1]) else text
    }

    private fun localizeSubtitle(text: String?): String? = when {
        text.isNullOrBlank() -> null
        text.equals("today's pick", ignoreCase = true) -> str("sc_selection_todays_pick")
        else -> text
    }

    private fun localizeCaption(text: String?): String? = when (text?.uppercase()) {
        null -> null
        "NEW TRACK" -> str("sc_update_new_track")
        "NEW PLAYLIST" -> str("sc_update_new_playlist")
        "NEW ALBUM", "NEW EP" -> str("sc_update_new_album")
        else -> text
    }

    // ── Json helpers ─────────────────────────────────────────────────────────────────────────

    private fun JsonObject.el(name: String): JsonElement? = get(name)?.takeUnless { it.isJsonNull }
    private fun JsonObject.obj(name: String): JsonObject? = el(name)?.takeIf { it.isJsonObject }?.asJsonObject
    private fun JsonObject.arr(name: String): JsonArray? = el(name)?.takeIf { it.isJsonArray }?.asJsonArray
    private fun JsonObject.str(name: String): String? = el(name)?.takeIf { it.isJsonPrimitive }?.asString
    private fun JsonObject.int(name: String): Int? = el(name)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asInt }.getOrNull() }
    private fun JsonObject.long(name: String): Long? = el(name)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asLong }.getOrNull() }
    private fun JsonObject.bool(name: String): Boolean = el(name)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asBoolean }.getOrNull() } ?: false
    private fun JsonArray?.orEmpty(): List<JsonElement> = this?.filter { !it.isJsonNull } ?: emptyList()

    private val QUERY = """
query HomeSduiQuery(${'$'}input: HomeSduiInput!) {
  homeSdui(input: ${'$'}input) {
    pageInfo { hasNextPage nextCursor }
    sections {
      __typename
      ... on BaseSection { urn title subtitle }
      ... on CarouselSection { carouselStyle results { metadata { description } result { ...Res } } }
      ... on UpdateCarouselSection { results { result { ...Res } metadata { caption actor { ...U } } } }
      ... on RepostCarouselSection { results { urn createdAt caption target { ...T ...P } user { ...U } reactions { reactionCounts { reactionTypeValueUrn count } userInteractions } } }
      ... on ContentWallSection { itemsPerColumn results { result { ...Res } } filters { ...Act color selected } }
      ... on ShortcutsSection { rows columns results { ...Res } action { ...Act icon } }
      ... on PairSection { results { metadata { description backgroundImage } result { ...Res } } }
      ... on PromoCarouselSection { header { text image } backgroundImage { landscape } mainResult { ...Res } mainImage description results { ...Res } }
      ... on ListPreviewSection { main { __typename ...P ...U } results { __typename ...T } }
      ... on SingleSection { result { ...Res } }
      ... on SuggestionsSection { results { metadata { reason { description icon } } result { ...Res } } }
      ... on GallerySection { results { ...Res } }
      ... on SimpleListSection { results { ...Res } }
    }
  }
}
fragment Act on BaseAction { __typename id caption operation { __typename ... on LinkOperation { url } ... on SduiNavigateOperation { params } ... on ReplaceOperation { target params } } }
fragment Res on SectionResult { __typename ...T ...P ...U }
fragment T on Track { __typename urn trackTitle: title genre fullDuration trackArtworkUrlTemplate: artworkUrlTemplate trackPermalinkUrl: permalinkUrl trackCreatedAt: createdAt counts { plays likes } authorization { policy monetizationModel snipped } trackUser: user { ...U } }
fragment P on Playlist { __typename urn playlistTitle: title playlistArtworkUrlTemplate: artworkUrlTemplate trackCount playlistType featureName releaseDate likesCount playlistPermalinkUrl: permalinkUrl playlistUser: user { ...U } }
fragment U on User { __typename urn username avatarUrl userAvatarUrlTemplate: avatarUrlTemplate userPermalinkUrl: permalinkUrl verified followersCount tracksCount city country }
""".trimIndent()
}
