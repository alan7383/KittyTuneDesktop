package com.alananasss.kittytune.data.artist

import com.alananasss.kittytune.core.BoundedCache
import com.alananasss.kittytune.data.LyricsMatcher
import com.alananasss.kittytune.data.spotify.SpotifyArtist
import com.alananasss.kittytune.data.spotify.SpotifyRepository
import com.alananasss.kittytune.domain.User
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * An artist's own profile on a streaming service, found by name: how many people listen to them each month, and
 * the pictures and facts SoundCloud often lacks (issue #66). SoundCloud counts followers of an account, which says
 * little about an artist whose music is mostly uploaded by others; Spotify's monthly listeners is the number
 * listeners know from Spotify and Yandex Music.
 *
 * Only an exact match of the name counts, verified accounts first, so a homonym's numbers are never shown. Answers,
 * misses included, are remembered for the session.
 */
object ArtistReach {

    data class Profile(
        val spotifyId: String,
        val name: String,
        val monthlyListeners: Long?,
        val followers: Long?,
        val avatarUrl: String?,
        val headerImageUrl: String?,
        val biography: String?,
        val isVerified: Boolean,
        val details: SpotifyArtist,
    )

    private val cache = BoundedCache<String, Lookup>(256)
    private val inFlight = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Deferred<Profile?>>()
    private val requests = Semaphore(MAX_PARALLEL)
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    private data class Lookup(val profile: Profile?)

    /** The profile for [artistName], or null when no streaming artist has exactly that name. */
    suspend fun profileOf(artistName: String?): Profile? {
        val name = artistName?.trim().orEmpty()
        if (name.isEmpty()) return null
        val key = keyOf(name)
        cache[key]?.let { return it.profile }
        // One lookup per name however many rows ask for it at once, and a few names at a time: a list of search
        // results asks for twenty at once, and in turn the last waited for all the others.
        val lookup = inFlight.computeIfAbsent(key) {
            scope.async {
                try {
                    val found = requests.withPermit { runCatching { lookUp(name) }.getOrNull() }
                    cache[key] = Lookup(found)
                    found
                } finally {
                    inFlight.remove(key)
                }
            }
        }
        return lookup.await()
    }

    private suspend fun lookUp(name: String): Profile? {
        val key = keyOf(name)
        val candidates = SpotifyRepository.search(name, limit = 8).artists.filter { keyOf(it.name) == key }
        val best = candidates.sortedByDescending { it.verified }.firstOrNull() ?: return null
        val details = SpotifyRepository.getArtist(best.id) ?: return null
        return Profile(
            spotifyId = best.id,
            name = details.name,
            monthlyListeners = details.monthlyListeners?.takeIf { it > 0 },
            followers = details.followers?.takeIf { it > 0 },
            avatarUrl = details.avatarUrl ?: best.avatarUrl,
            headerImageUrl = details.headerImageUrl,
            biography = details.biography,
            isVerified = details.verified || best.verified,
            details = details,
        )
    }

    /**
     * A banner for [artistName]: their own header on the streaming service, or for a duo named for both ("A & B")
     * that of the first member who has one, since a duo has no profile under the joint name.
     */
    suspend fun bannerOf(artistName: String?): String? {
        val name = artistName?.trim().orEmpty()
        if (name.isEmpty()) return null
        profileOf(name)?.headerImageUrl?.let { return it }
        val members = com.alananasss.kittytune.data.lyrics.GeniusVoices.splitNames(name.replace('/', '&')).filter { it.isNotBlank() }
        if (members.size < 2) return null
        return members.firstNotNullOfOrNull { profileOf(it)?.headerImageUrl }
    }

    /**
     * The profile for the SoundCloud account [user], only when it is that account's artist and not a homonym's. A
     * name alone is not enough: "ginius", an unverified account of Russian rap uploads, showed the banner, portrait,
     * biography and listeners of the British singer of that name. The account must be verified on SoundCloud, or one
     * of its [trackTitles] must be among the streaming artist's songs and releases. [trusted] is for a page that
     * already is the streaming artist's.
     */
    suspend fun profileFor(user: User, trackTitles: Collection<String>, trusted: Boolean): Profile? {
        val profile = profileOf(user.username) ?: return null
        return profile.takeIf { trusted || belongsTo(it, user, trackTitles) }
    }

    /** [bannerOf] for the SoundCloud account [user], each profile it could come from checked as in [profileFor]. */
    suspend fun bannerFor(user: User, trackTitles: Collection<String>, trusted: Boolean): String? {
        val name = user.username?.trim().orEmpty()
        if (name.isEmpty()) return null
        profileFor(user, trackTitles, trusted)?.headerImageUrl?.let { return it }
        val members = com.alananasss.kittytune.data.lyrics.GeniusVoices.splitNames(name.replace('/', '&')).filter { it.isNotBlank() }
        if (members.size < 2) return null
        return members.firstNotNullOfOrNull { member ->
            profileOf(member)?.takeIf { trusted || sharesCatalog(it, trackTitles) }?.headerImageUrl
        }
    }

    /**
     * Whether a profile found by name can stand for [user] where there are no tracks to compare, as in a search
     * result: not for an account that never chose its address ("user-782294461"), which no artist keeps.
     */
    fun plausibleFor(user: User): Boolean = user.verified || !isDefaultPermalink(user.permalink)

    internal fun belongsTo(profile: Profile, user: User, trackTitles: Collection<String>): Boolean =
        user.verified || sharesCatalog(profile, trackTitles)

    private fun sharesCatalog(profile: Profile, trackTitles: Collection<String>): Boolean {
        val details = profile.details
        val catalog = (details.topTracks.map { it.name } +
            (details.popularReleases + details.albums + details.singles + details.compilations).map { it.name })
            .map(::keyOf)
            .filter { it.length >= MIN_TITLE_KEY }
            .toSet()
        if (catalog.isEmpty()) return false
        return trackTitles.any { raw ->
            // An upload is often titled "Artist - Song (Remix)": the song is the part after the last dash.
            val keys = listOf(raw, raw.substringAfterLast(" - ")).map(::keyOf).filter { it.length >= MIN_TITLE_KEY }
            keys.any { key -> key in catalog || catalog.any { it.length >= MIN_CONTAINED_KEY && key.contains(it) } }
        }
    }

    private fun isDefaultPermalink(permalink: String?): Boolean =
        permalink != null && DEFAULT_PERMALINK.matches(permalink)

    private val DEFAULT_PERMALINK = Regex("user-?\\d+")
    private const val MIN_TITLE_KEY = 2
    private const val MIN_CONTAINED_KEY = 5

    private fun keyOf(name: String): String = LyricsMatcher.normalize(name).replace(" ", "")

    private const val MAX_PARALLEL = 4
}
