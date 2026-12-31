    package com.alananasss.kittytune.domain
    
    import androidx.compose.runtime.Immutable
    import com.alananasss.kittytune.data.network.LongIdAdapter
    import com.google.gson.annotations.JsonAdapter
    import com.google.gson.annotations.SerializedName
    
    // collections
    data class LikerCollection(val collection: List<User>, val next_href: String?)
    data class ReposterCollection(val collection: List<User>, val next_href: String?)
    data class InPlaylistCollection(
        @JsonAdapter(ListedPlaylistsAdapter::class) val collection: List<Playlist>,
        val next_href: String?,
    )
    
    // home / stream
    data class ChartsResponse(val collection: List<ChartItem>, val next_href: String?)
    data class ChartItem(val track: Track?, val score: Double?)
    data class StreamResponse(val collection: List<StreamItem>, val next_href: String?)
    data class StreamItem(
        val type: String,
        val track: Track?,
        val playlist: Playlist?,
        val user: User?,
        @SerializedName("created_at") val createdAt: String?,
        val caption: String? = null,
    )
    
    // comments
    data class CommentCollection(val collection: List<Comment>, val next_href: String?)
    
    data class Comment(
        val id: Long,
        val body: String,
        @SerializedName("created_at") val createdAt: String,
        @SerializedName("timestamp") val trackTimestamp: Long?,
        val user: User?,
    
        val track: Track? = null,
    
        // likes
        @SerializedName("likes_count", alternate = ["favoritings_count"]) val _likesCount: Int? = null,
        @SerializedName("reaction_stats") val reactionStats: ReactionStats? = null,
        @SerializedName("user_favorite") val isLiked: Boolean = false,
    
        // nested replies (threaded=1)
        @SerializedName("replies") val replies: List<Comment>? = null,
        val isLikedByCreator: Boolean = false,
        val creatorArtworkUrl: String? = null,
        val creatorUsername: String? = null,

        /** Removed by the signed-in person, but kept in the list because others answered it. */
        val isDeleted: Boolean = false,
        val repliesTotal: Int = 0,
        /** Where the next page of replies starts: null when there is none, empty for the first page. */
        val repliesCursor: String? = null
    ) {
        val likesCount: Int
            get() {
                if (_likesCount != null) return _likesCount
                return reactionStats?.counts?.sumOf { it.count } ?: 0
            }
    
        // modified copy for optimistic updates
        fun copy(
            isLiked: Boolean = this.isLiked,
            likesCount: Int = this.likesCount,
            replies: List<Comment>? = this.replies,
            isLikedByCreator: Boolean = this.isLikedByCreator,
            creatorArtworkUrl: String? = this.creatorArtworkUrl,
            creatorUsername: String? = this.creatorUsername,
            isDeleted: Boolean = this.isDeleted,
            repliesTotal: Int = this.repliesTotal,
            repliesCursor: String? = this.repliesCursor,
        ): Comment {
            return Comment(
                id = this.id,
                body = this.body,
                createdAt = this.createdAt,
                trackTimestamp = this.trackTimestamp,
                user = this.user,
                track = this.track,
                _likesCount = likesCount,
                reactionStats = null,
                isLiked = isLiked,
                replies = replies,
                isLikedByCreator = isLikedByCreator,
                creatorArtworkUrl = creatorArtworkUrl,
                creatorUsername = creatorUsername,
                isDeleted = isDeleted,
                repliesTotal = repliesTotal,
                repliesCursor = repliesCursor,
            )
        }
    }
    
    data class MeResponse(
        val user: User
    )

    
    // interactions
    data class GraphQlRequest(
        @SerializedName("operationName") val operationName: String,
        @SerializedName("query") val query: String,
        @SerializedName("variables") val variables: Any
    )
    
    data class GraphQlVariablesInteraction(
        @SerializedName("input") val input: InteractionInput
    )

    data class GraphQlVariablesMusicImport(
        @SerializedName("input") val input: Any
    )
    
    data class GraphQlVariablesUserCheck(
        @SerializedName("parentUrn") val parentUrn: String,
        @SerializedName("interactionTypeUrn") val interactionTypeUrn: String = "sc:interactiontype:reaction",
        @SerializedName("targetUrns") val targetUrns: List<String>
    )
    
    data class InteractionInput(
        @SerializedName("parentUrn") val parentUrn: String,
        @SerializedName("targetUrn") val targetUrn: String,
        @SerializedName("interactionTypeUrn") val interactionTypeUrn: String = "sc:interactiontype:reaction",
        @SerializedName("interactionTypeValueUrn") val interactionTypeValueUrn: String = "sc:interactiontypevalue:like"
    )
    
    data class GraphQlResponseUserInteractions(
        @SerializedName("data") val data: UserInteractionsData?
    )
    
    data class UserInteractionsData(
        @SerializedName("user") val user: List<UserInteractionNode>?
    )
    
    data class UserInteractionNode(
        @SerializedName("targetUrn") val targetUrn: String,
        @SerializedName("userInteraction") val userInteraction: Any?,
        @SerializedName("interactionCounts") val interactionCounts: List<InteractionCountNode>?
    )
    
    data class InteractionCountNode(
        @SerializedName("count") val count: Int,
        @SerializedName("interactionTypeValueUrn") val type: String
    )
    
    data class ReactionStats(val counts: List<ReactionCount>?)
    data class ReactionCount(val count: Int, @SerializedName("interaction_type_urn") val urn: String?)
    
    // GraphQL Follows Data Models
    data class GraphQlFollowsRequest(
        @SerializedName("operationName") val operationName: String,
        @SerializedName("query") val query: String,
        @SerializedName("variables") val variables: GraphQlFollowsVariables
    )

    data class GraphQlFollowsVariables(
        @SerializedName("input") val input: GraphQlFollowsInput
    )

    data class GraphQlFollowsInput(
        @SerializedName("urn") val urn: String,
        @SerializedName("first") val first: Int = 30,
        @SerializedName("after") val after: String? = null
    )

    data class GraphQlUserFollowersResponse(
        @SerializedName("data") val data: GraphQlUserFollowersData?
    )

    data class GraphQlUserFollowersData(
        @SerializedName("userFollowers") val userFollowers: GraphQlFollowsResult?
    )

    data class GraphQlUserFollowingsResponse(
        @SerializedName("data") val data: GraphQlUserFollowingsData?
    )

    data class GraphQlUserFollowingsData(
        @SerializedName("userFollowings") val userFollowings: GraphQlFollowsResult?
    )

    data class GraphQlFollowsResult(
        @SerializedName("total") val total: Int,
        @SerializedName("pageInfo") val pageInfo: GraphQlPageInfo?,
        @SerializedName("items") val items: List<GraphQlFollowsItem>?
    )

    data class GraphQlPageInfo(
        @SerializedName("endCursor") val endCursor: String?,
        @SerializedName("hasNextPage") val hasNextPage: Boolean? = null
    ) {
        fun nextCursor(): String? = endCursor?.takeIf { hasNextPage == true && it.isNotBlank() }
    }

    data class GraphQlFollowsItem(
        @SerializedName("user") val user: User?
    )

    // Featured playlists ("Appears in", most popular first) — what the official app shows.
    // GraphQL: query FeaturedPlaylists($input: FeaturedPlaylistsInput!)
    //   { featuredPlaylists(input: $input) { urn } }
    // with variables {"input": {"trackUrn": "soundcloud:tracks:<id>", "filter": "PLAYLIST", "limit": N}}.
    // The server returns playlist URNs already ordered by popularity, so no client-side
    // fetching of dozens of /playlists pages + sorting by likes is needed.
    data class FeaturedPlaylistsGraphQlRequest(
        @SerializedName("operationName") val operationName: String = "FeaturedPlaylists",
        @SerializedName("query") val query: String = "query FeaturedPlaylists(\$input: FeaturedPlaylistsInput!) { featuredPlaylists(input: \$input) { urn } }",
        @SerializedName("variables") val variables: FeaturedPlaylistsVariables
    )

    data class FeaturedPlaylistsVariables(
        @SerializedName("input") val input: FeaturedPlaylistsInput
    )

    data class FeaturedPlaylistsInput(
        @SerializedName("trackUrn") val trackUrn: String,
        @SerializedName("filter") val filter: String = "PLAYLIST",
        @SerializedName("limit") val limit: Int = 100
    )

    data class FeaturedPlaylistsGraphQlResponse(
        @SerializedName("data") val data: FeaturedPlaylistsData?
    )

    data class FeaturedPlaylistsData(
        @SerializedName("featuredPlaylists") val featuredPlaylists: List<FeaturedPlaylistUrn>?
    )

    data class FeaturedPlaylistUrn(
        @SerializedName("urn") val urn: String?
    )

    data class GraphQlUserProfileResponse(
        @SerializedName("data") val data: GraphQlUserProfileData?
    )

    data class GraphQlUserProfileData(
        @SerializedName("user") val user: User?
    )
    
    data class TrackPublisherMetadata(
        @SerializedName("artist") val artist: String? = null,
        @SerializedName("album_title") val albumTitle: String? = null,
        @SerializedName("contains_music") val containsMusic: Boolean? = true,
        @SerializedName("publisher") val publisher: String? = null,
        @SerializedName("isrc") val isrc: String? = null,
        @SerializedName("iswc") val iswc: String? = null,
        @SerializedName("upc_or_ean") val upcOrEan: String? = null,
        @SerializedName("explicit") val explicit: Boolean? = false,
        @SerializedName("c_line") val cLine: String? = null,
        @SerializedName("p_line") val pLine: String? = null,
        @SerializedName("writer_composer") val composer: String? = null,
        @SerializedName("release_title") val releaseTitle: String? = null,
        @SerializedName("album_id") val albumId: String? = null,
        val id: String? = null,
        val urn: String? = null
    )

    typealias PublisherMetadata = TrackPublisherMetadata

    // track
    @Immutable
    data class Track(
        val id: Long,
        val title: String?,
        @SerializedName("artwork_url") val artworkUrl: String?,
        @SerializedName("duration") val durationMs: Long?,
        val user: User?,
        val media: Media? = null,
        @SerializedName("user_favorite") val isLiked: Boolean = false,
        @SerializedName("user_reposted") val userReposted: Boolean = false,
        @SerializedName("genre") val genre: String? = null,
        @SerializedName("permalink_url") val permalinkUrl: String? = null,
        @SerializedName("description") val description: String? = null,
        @SerializedName("tag_list") val tagList: String? = null,
        @SerializedName("created_at") val createdAt: String? = null,
        @SerializedName("release_date") val releaseDate: String? = null,
        @SerializedName("playback_count") val playbackCount: Int = 0,
        @SerializedName("likes_count") val likesCount: Int = 0,
        @SerializedName("reposts_count") val repostsCount: Int = 0,
        @SerializedName("comment_count") val commentCount: Int = 0,
    
        // fields to detect soundcloud go restrictions
        @SerializedName("policy") val policy: String? = null,
        @SerializedName("monetization_model") val monetizationModel: String? = null,
        @SerializedName("sharing") val sharing: String? = null,
        @SerializedName("full_duration") val fullDurationMs: Long? = null,
    
        // fixed: source is now nullable to prevent gson crashes
        val source: String? = "soundcloud",
        val likedAt: Long? = null,
        @SerializedName("publisher_metadata") val publisherMetadata: TrackPublisherMetadata? = null,
        @SerializedName("set_type") val setType: String? = null,
        @SerializedName("kind") val kind: String? = null,
        val permalink: String? = null,
        @SerializedName("caption") val caption: String? = null,
        @SerializedName("label_name") val labelName: String? = null,
        @SerializedName("license") val license: String? = null,
        @SerializedName("purchase_title") val purchaseTitle: String? = null,
        @SerializedName("purchase_url") val purchaseUrl: String? = null,
        @SerializedName("waveform_url") val waveformUrl: String? = null,
        @SerializedName("secret_token") val secretToken: String? = null,
        @SerializedName("downloadable") val downloadable: Boolean? = null,
        @SerializedName("feedable") val feedable: Boolean? = null,
        @SerializedName("embeddable") val embeddable: Boolean? = null,
        @SerializedName("streamable") val streamable: Boolean? = null,
        @SerializedName("commentable") val commentable: Boolean? = null,
        @SerializedName("reveal_comments") val revealComments: Boolean? = null,
        @SerializedName("display_stats") val displayStats: Boolean? = null,
        val playCount: Long? = null,
        val artists: List<com.alananasss.kittytune.data.spotify.SpotifyArtistRef>? = null,
        @Transient val localArtworkUri: String? = null
    ) {
        companion object {
            fun PublisherMetadata(
                artist: String? = null,
                albumTitle: String? = null,
                containsMusic: Boolean? = true,
                publisher: String? = null,
                isrc: String? = null,
                iswc: String? = null,
                upc_or_ean: String? = null,
                explicit: Boolean? = false,
                cLine: String? = null,
                pLine: String? = null,
                composer: String? = null,
                releaseTitle: String? = null,
                albumId: String? = null,
                id: String? = null,
                urn: String? = null
            ): TrackPublisherMetadata = TrackPublisherMetadata(
                artist = artist,
                albumTitle = albumTitle,
                containsMusic = containsMusic,
                publisher = publisher,
                isrc = isrc,
                iswc = iswc,
                upcOrEan = upc_or_ean,
                explicit = explicit,
                cLine = cLine,
                pLine = pLine,
                composer = composer,
                releaseTitle = releaseTitle,
                albumId = albumId,
                id = id,
                urn = urn
            )
        }

        val displayArtist: String
            get() = artists?.takeIf { it.isNotEmpty() }
                ?.distinctBy { it.id.ifBlank { it.name } }
                ?.joinToString(", ") { it.name }?.takeIf { it.isNotBlank() }
                ?: publisherMetadata?.artist?.takeIf { it.isNotBlank() }
                ?: user?.username?.takeIf { it.isNotBlank() }
                ?: ""

        val isSnipped: Boolean
            get() = policy.equals("SNIP", ignoreCase = true) ||
                monetizationModel.equals("SUB_HIGH_TIER", ignoreCase = true) ||
                media?.transcodings?.any { it.snipped == true } == true ||
                (fullDurationMs != null && durationMs != null && durationMs <= 45_000L && (fullDurationMs - durationMs) > 15_000L)

        val isGoPlus: Boolean
            get() = (source == null || source == "soundcloud") &&
                (monetizationModel.equals("SUB_HIGH_TIER", ignoreCase = true) ||
                 policy.equals("SNIP", ignoreCase = true) ||
                 isSnipped ||
                 media?.transcodings?.any { it.snipped == true } == true)

        val effectiveFullDurationMs: Long?
            get() = fullDurationMs?.takeIf { it > 0L } ?: durationMs

        val fullResArtwork: String
            get() = localArtworkUri ?: catalogArtwork

        internal val catalogArtwork: String
            get() {
                if (artworkUrl != null) {
                    return if (artworkUrl.startsWith("http://") || artworkUrl.startsWith("https://")) {
                        artworkUrl.replace("large", "t500x500")
                    } else artworkUrl
                }
                return user?.avatarUrl.getHighResAvatarUrl() ?: "https://picsum.photos/200"
            }

        val thumbnailUrl: String
            get() {
                localArtworkUri?.let { return it }
                val base = artworkUrl?.takeIf { it.isNotBlank() }
                    ?: user?.avatarUrl?.takeIf { it.isNotBlank() }
                return resolveThumbnailUrl(base)
            }
    }

    fun resolveThumbnailUrl(rawUrl: String?): String {
        val base = rawUrl?.takeIf { it.isNotBlank() } ?: return "https://picsum.photos/200"
        if (base.startsWith("/") || base.startsWith("file://") || base.startsWith("content://")) {
            return base
        }
        return when {
            base.contains("googleusercontent.com") -> {
                if (base.contains("=w") || base.contains("=s")) {
                    base.replace(Regex("=w\\d+-h\\d+.*"), "=w300-h300")
                        .replace(Regex("=s\\d+.*"), "=s300")
                } else {
                    "$base=w300-h300"
                }
            }
            base.contains("i.ytimg.com") -> {
                base.replace("maxresdefault.jpg", "hqdefault.jpg")
                    .replace("sddefault.jpg", "hqdefault.jpg")
            }
            base.contains("sndcdn.com") -> {
                if (base.contains("default_avatar")) {
                    base
                } else {
                    base.replace(Regex("-(?:t500x500|crop|original|large)(\\.[a-zA-Z0-9]+)"), "-t300x300$1")
                }
            }
            base.contains("i.scdn.co") -> {
                base.replace("ab67616d0000b273", "ab67616d00001e02")
                    .replace("ab6761610000e5eb", "ab67616100005174")
            }
            else -> base
        }
    }
    
    // misc responses
    data class TrackLikesResponse(val collection: List<TrackLikeItem>, val next_href: String?)
    data class TrackLikeItem(
        /**
         * Nullable whatever the endpoint implies (issue #33).
         *
         * A like whose track has since been deleted, gone private or been blocked comes back as an
         * entry with no track. Gson fills a non-null Kotlin field with null anyway, so declaring it
         * non-null bought nothing and cost everything: the first such entry threw an NPE inside the
         * page mapping, the whole hydration aborted, and the liked list silently stayed at whatever
         * had been cached before. That is likes going missing with nothing on screen to say so.
         */
        val track: Track?,
        @SerializedName("created_at") val createdAt: String?
    )
    data class PlaylistLikesResponse(val collection: List<PlaylistLikeItem>, val next_href: String?)
    data class PlaylistLikeItem(val playlist: Playlist?, @SerializedName("system_playlist") val systemPlaylist: SystemPlaylist?, @SerializedName("created_at") val likedAt: String?)
    data class UserPlaylistsResponse(val collection: List<Playlist>, val next_href: String?)
    data class UserCollection(val collection: List<User>, val next_href: String?)
    data class BasicTrackCollection(val collection: List<Track>, val next_href: String?)
    /** SoundCloud's app's list of a user's reposts, read only for the words they wrote with each (see getUserRepostCaptions). */
    data class MobileRepostCollection(val collection: List<MobileRepostItem> = emptyList())
    data class MobileRepostItem(@SerializedName("target_urn") val targetUrn: String? = null, val caption: String? = null)
    data class RepostCollection(val collection: List<RepostItem>, val next_href: String?)
    data class RepostItem(val type: String, @SerializedName("created_at") val createdAt: String?, val track: Track?, val playlist: Playlist?, val caption: String? = null)
    data class StationLibraryResponse(val collection: List<StationLibraryItem>, val next_href: String?)
    data class StationLibraryItem(
        @SerializedName("created_at") val createdAt: String?,
        val type: String?,
        @SerializedName("system_playlist") val systemPlaylist: SystemPlaylist?,
        @SerializedName("playlist") val playlist: Playlist? = null
    )
    data class SystemPlaylist(
        val urn: String?,
        val permalink: String?,
        @SerializedName("permalink_url") val permalinkUrl: String?,
        val title: String?,
        val description: String?,
        @SerializedName("short_title") val shortTitle: String?,
        @SerializedName("artwork_url") val artworkUrl: String?,
        @SerializedName("calculated_artwork_url") val calculatedArtworkUrl: String?,
        @SerializedName("likes_count") val likesCount: Int?,
        val tracks: List<Track>? = null,
        val user: User? = null,
        val id: String? = null
    ) {
        val numericId: Long
            get() {
                val parts = (urn ?: permalinkUrl ?: id ?: "").split(":", "/")
                return parts.lastOrNull()?.toLongOrNull() ?: 0L
            }
        val isArtistStation: Boolean get() = (urn ?: permalinkUrl ?: id ?: "").contains("artist-stations")
        val isTrackStation: Boolean get() = (urn ?: permalinkUrl ?: id ?: "").contains("track-stations")
        val fullResArtwork: String
            get() {
                if (!artworkUrl.isNullOrEmpty()) return artworkUrl.replace("large", "t500x500")
                if (!calculatedArtworkUrl.isNullOrEmpty()) return calculatedArtworkUrl.replace("large", "t500x500")
                // First track that actually has a cover, not blindly tracks[0] — its artwork can
                // itself be a placeholder or an avatar.
                tracks?.firstOrNull { usablePlaylistCover(it.fullResArtwork) }
                    ?.let { return it.fullResArtwork }
                // Deliberately no owner-avatar fallback. A playlist cover is not a person, and
                // that step is why an uncovered playlist showed the user's face in the library
                // grid while opening it revealed the real first-track cover. Every code path that
                // built a Playlist had to remember to blank the avatar to avoid it; now none has to.
                return "https://picsum.photos/200"
            }

        val thumbnailUrl: String
            get() {
                val base = artworkUrl?.takeIf { it.isNotBlank() }
                    ?: calculatedArtworkUrl?.takeIf { it.isNotBlank() }
                    ?: tracks?.firstOrNull { usablePlaylistCover(it.fullResArtwork) }?.fullResArtwork
                return resolveThumbnailUrl(base)
            }
    }
    data class UpdateProfileRequest(val username: String?, val description: String?, val city: String?, @SerializedName("country_code") val countryCode: String?, @SerializedName("first_name") val firstName: String? = null, @SerializedName("last_name") val lastName: String? = null)
    data class AvatarUpdateRequest(@SerializedName("image_data") val imageData: String)
    
    // banner upload body — mobile API: {"image_data": base64 JPEG}
    data class BannerUploadRequest(@SerializedName("image_data") val imageData: String)
    data class ArtworkUploadRequest(@SerializedName("image_data") val imageData: String)
    
    // Mixed Selections
    data class MixedSelectionsResponse(
        val collection: List<SelectionItem>,
        val next_href: String? = null
    )
    
    data class SelectionItem(
        val urn: String?,
        val id: String?,
        val title: String?,
        val description: String?,
        val items: SelectionItems?,
        val kind: String?,
        @SerializedName("tracking_feature_name") val trackingFeatureName: String?
    )

    data class TagSuggestionResponse(
        val suggestions: List<TagSuggestion>?
    )

    data class TagSuggestion(
        val query: String,
        val id: String
    )

    data class PlaylistCreateRequest(
        val playlist: PlaylistCreatePayload,
        @SerializedName("track_urns") val trackUrns: List<String> = emptyList()
    )

    data class PlaylistCreatePayload(
        val title: String,
        @SerializedName("public") val isPublic: Boolean
    )

    data class PlaylistCopyRequest(
        val title: String,
        @SerializedName("public") val isPublic: Boolean
    )

    data class PlaylistUpdateRequest(
        @SerializedName("track_urns") val trackUrns: List<String> = emptyList(),
        val description: String = "",
        val title: String = "",
        val genre: String = "",
        @SerializedName("public") val isPublic: Boolean = false,
        @SerializedName("tag_list") val tagList: String = "",
        @SerializedName("set_type") val setType: String? = null,
        @SerializedName("release_date") val releaseDate: String? = null,
        val permalink: String? = null
    )
    
    data class SelectionItems(
        val collection: List<com.google.gson.JsonElement>?
    )
    
    // playlist
    @Immutable
    data class Playlist(
        @JsonAdapter(LongIdAdapter::class) val id: Long,
        val title: String?,
        @SerializedName("artwork_url") val artworkUrl: String?,
        @SerializedName("calculated_artwork_url") val calculatedArtworkUrl: String?,
        @SerializedName("track_count") val trackCount: Int?,
        val user: User?,
        @JsonAdapter(PlaylistTracksAdapter::class) val tracks: List<Track>? = null,
        @SerializedName("is_album") val isAlbum: Boolean = false,
        @SerializedName("permalink_url") val permalinkUrl: String? = null,
        @SerializedName("permalink") val permalink: String? = null,
        @SerializedName("created_at") val createdAt: String? = null,
        @SerializedName("urn") val urn: String? = null,
        @SerializedName("last_modified") val lastModified: String? = null,
        @SerializedName("tag_list") val tagList: String? = null,
        @SerializedName("genre") val genre: String? = null,
        @SerializedName("description") val description: String? = null,
        @SerializedName("sharing") val sharing: String? = null,
        @SerializedName("secret_token") val secretToken: String? = null,
        @SerializedName("set_type") val setType: String? = null,
        @SerializedName("playlist_type") val playlistType: String? = null,
        @SerializedName("release_date") val releaseDate: String? = null,
        @SerializedName("likes_count") val likesCount: Int? = 0,
        @SerializedName("kind") val kind: String? = null,
        @SerializedName("reposts_count") val repostsCount: Int? = null,
        /** In seconds: when an announced album comes out. */
        @SerializedName("release_time_for_countdown") val releaseCountdown: Long? = null,
    ) {
        val isRealAlbum: Boolean
            get() = isAlbum ||
                    setType?.equals("album", ignoreCase = true) == true ||
                    setType?.equals("ep", ignoreCase = true) == true ||
                    setType?.equals("single", ignoreCase = true) == true ||
                    setType?.equals("compilation", ignoreCase = true) == true ||
                    playlistType?.equals("album", ignoreCase = true) == true ||
                    playlistType?.equals("ep", ignoreCase = true) == true ||
                    playlistType?.equals("single", ignoreCase = true) == true ||
                    playlistType?.equals("compilation", ignoreCase = true) == true

        val numericId: Long
            get() {
                val parts = (urn ?: permalinkUrl ?: id.toString()).split(":", "/")
                return parts.lastOrNull()?.toLongOrNull() ?: id
            }
        val isArtistStation: Boolean get() = (urn ?: permalinkUrl ?: id.toString()).contains("artist-stations")
        val isTrackStation: Boolean get() = (urn ?: permalinkUrl ?: id.toString()).contains("track-stations")

        /**
         * The cover we actually have, or null when all we hold is a placeholder.
         *
         * Unlike [fullResArtwork] this never invents one: no random picsum image (which
         * Coil caches per URL, so every coverless playlist ended up showing the very same
         * photo), and every candidate goes through [usablePlaylistCover] — including
         * artworkUrl and calculatedArtworkUrl, which SoundCloud happily fills with the
         * owner's avatar. Callers that want a real cover for a playlist whose tracks
         * aren't loaded yet should pair this with PlaylistCoverResolver.
         */
        val usableArtwork: String?
            get() {
                artworkUrl?.replace("large", "t500x500")
                    ?.takeIf { usablePlaylistCover(it) }
                    ?.let { return it }
                calculatedArtworkUrl?.replace("large", "t500x500")
                    ?.takeIf { usablePlaylistCover(it) }
                    ?.let { return it }
                tracks?.firstOrNull { usablePlaylistCover(it.fullResArtwork) }
                    ?.let { return it.fullResArtwork }
                return null
            }

        val fullResArtwork: String
            get() {
                if (!artworkUrl.isNullOrEmpty()) return artworkUrl.replace("large", "t500x500")
                if (!calculatedArtworkUrl.isNullOrEmpty()) return calculatedArtworkUrl.replace("large", "t500x500")
                // First track that actually has a cover, not blindly tracks[0] — its artwork can
                // itself be a placeholder or an avatar.
                tracks?.firstOrNull { usablePlaylistCover(it.fullResArtwork) }
                    ?.let { return it.fullResArtwork }
                // Deliberately no owner-avatar fallback. A playlist cover is not a person, and
                // that step is why an uncovered playlist showed the user's face in the library
                // grid while opening it revealed the real first-track cover. Every code path that
                // built a Playlist had to remember to blank the avatar to avoid it; now none has to.
                return "https://picsum.photos/200"
            }

        val thumbnailUrl: String
            get() {
                val base = usableArtwork ?: artworkUrl ?: calculatedArtworkUrl
                return resolveThumbnailUrl(base)
            }
    }
    
    // user
    @Immutable
    data class ProfileSocialLink(
        val title: String? = null,
        val network: String = "other",
        val url: String,
    )

    @Immutable
    data class User(
        val id: Long,
        val username: String?,
        @SerializedName("avatar_url", alternate = ["avatarUrl"]) val avatarUrl: String?,
        val city: String? = null,
        val country: String? = null,
        @SerializedName("country_code", alternate = ["countryCode"]) val countryCode: String? = null,
        @SerializedName("first_name", alternate = ["firstName"]) val firstName: String? = null,
        @SerializedName("last_name", alternate = ["lastName"]) val lastName: String? = null,
        @SerializedName("followers_count", alternate = ["followersCount"]) val followersCount: Int = 0,
        @SerializedName("followings_count", alternate = ["followingsCount"]) val followingsCount: Int = 0,
        @SerializedName("track_count", alternate = ["tracksCount", "trackCount", "tracks_count"]) val trackCount: Int = 0,
        @SerializedName("playlist_count", alternate = ["playlistCount", "public_playlists_count", "publicPlaylistsCount", "playlists_count"]) val playlistCount: Int = 0,
        @SerializedName("description") val description: String? = null,
        @SerializedName("permalink_url", alternate = ["permalinkUrl"]) val permalinkUrl: String? = null,
        @SerializedName("permalink") val permalink: String? = null,
        val visuals: Visuals? = null,
        @SerializedName("verified") val verified: Boolean = false,
        @SerializedName("is_pro", alternate = ["isPro"]) val isPro: Boolean = false,
        @SerializedName("created_at", alternate = ["createdAt"]) val createdAt: String? = null,
        @SerializedName("public_favorites_count") private val _publicFavoritesCount: Int? = 0,
        @SerializedName("likes_count") private val _likesCount: Int? = 0,
        @SerializedName("favorites_count") private val _favoritesCount: Int? = 0,
        @SerializedName("user_avatar_url_template", alternate = ["userAvatarUrlTemplate", "avatar_url_template"]) val userAvatarUrlTemplate: String? = null,
        @SerializedName("visual_url_template", alternate = ["visualUrlTemplate"]) val visualUrlTemplate: String? = null,
        @SerializedName("urn") val urn: String? = null
    ) {
        val isArtist: Boolean
            get() = verified || trackCount > 0 || urn?.startsWith("spotify:artist:") == true

        val likesCount: Int
            get() = when {
                (_publicFavoritesCount ?: 0) > 0 -> _publicFavoritesCount!!
                (_likesCount ?: 0) > 0 -> _likesCount!!
                (_favoritesCount ?: 0) > 0 -> _favoritesCount!!
                else -> 0
            }
        val bannerUrl: String?
            get() = visuals?.visuals?.firstOrNull()?.visualUrl?.takeIf { it.isNotBlank() }
                ?: visualUrlTemplate?.takeIf { it.isNotBlank() }?.replace("{size}", "t2480x520")
        
        // Helper to get ID from URN if ID is 0
        val numericId: Long
            get() {
                if (id != 0L) return id
                return urn?.split(":")?.lastOrNull()?.toLongOrNull() ?: 0L
            }

        val profileNavId: String
            get() = when {
                urn?.startsWith("deezer:") == true -> urn!!
                urn?.startsWith("tidal:") == true -> urn!!
                urn?.startsWith("qobuz:") == true -> urn!!
                permalinkUrl?.startsWith("deezer:") == true -> permalinkUrl!!
                permalinkUrl?.startsWith("tidal:") == true -> permalinkUrl!!
                permalinkUrl?.startsWith("qobuz:") == true -> permalinkUrl!!
                urn?.startsWith("vk:artist:") == true -> "profile:$urn"
                urn?.startsWith("vk:user:") == true -> "profile:$urn"
                urn?.startsWith("vk:") == true -> "profile:$urn"
                permalinkUrl?.startsWith("vk:artist:") == true -> "profile:$permalinkUrl"
                permalinkUrl?.startsWith("vk:user:") == true -> "profile:$permalinkUrl"
                permalinkUrl?.startsWith("vk:") == true -> "profile:$permalinkUrl"
                urn?.startsWith("spotify:artist:") == true -> "spotify_artist:${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(urn)}"
                urn?.contains("spotify") == true -> "spotify_artist:${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(urn)}"
                permalinkUrl?.contains("spotify") == true -> "spotify_artist:${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(permalinkUrl)}"
                !permalink.isNullOrBlank() && id == 0L -> "spotify_artist:${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(permalink)}"
                id > 0L -> "profile:$id"
                !permalink.isNullOrBlank() -> "profile:$permalink"
                !username.isNullOrBlank() -> "profile:$username"
                else -> "profile:$id"
            }
    }
    
    data class Visuals(val visuals: List<VisualItem>?)
    data class VisualItem(@SerializedName("visual_url") val visualUrl: String)
    data class Media(val transcodings: List<Transcoding>?)
    data class Transcoding(
        val url: String,
        val preset: String,
        val format: Format?,
        val snipped: Boolean? = null,
        val duration: Long? = null,
        /** "sq" or "hq", as the official app reports it in its audio events. */
        val quality: String? = null
    )
    data class Format(val protocol: String?, @SerializedName("mime_type") val mimeType: String?)
    data class StreamUrlResponse(
        val url: String?,
        @SerializedName("licenseAuthToken") val licenseAuthToken: String? = null
    )
    
// Helper to safely check if avatar is a default placeholder
fun String?.isDefaultAvatar(): Boolean {
    if (this.isNullOrBlank()) return true
    if (this.contains("default_avatar", ignoreCase = true)) return true
    if (this.startsWith("https://a1.sndcdn.com/images/default_avatar_")) return true
    return false
}

// Helper to safely get high-res avatar without breaking default avatars
fun String?.getHighResAvatarUrl(): String? {
    if (this == null || this.isDefaultAvatar()) return null
    return this.replace("large", "t500x500")
}

/**
 * Whether a track's artwork is fit to stand in as a playlist cover: a real image, not a
 * placeholder and not somebody's profile picture.
 */
internal fun usablePlaylistCover(url: String?): Boolean =
    !url.isNullOrBlank() &&
        !url.contains("picsum") &&
        !url.contains("avatars") &&
        !url.contains("default_avatar")

data class GraphQlCommentsVariables(
    @SerializedName("trackUrn") val trackUrn: String,
    @SerializedName("creatorUrn") val creatorUrn: String?,
    @SerializedName("options") val options: GraphQlCommentsOptionsInput
)

data class GraphQlRepliesVariables(
    @SerializedName("trackUrn") val trackUrn: String,
    @SerializedName("commentUrn") val commentUrn: String,
    @SerializedName("creatorUrn") val creatorUrn: String?,
    @SerializedName("options") val options: GraphQlRepliesOptionsInput
)

data class GraphQlRepliesOptionsInput(
    @SerializedName("sort") val sort: String = "DESCENDING",
    @SerializedName("first") val first: Int = 10,
    @SerializedName("after") val after: String? = null,
    @SerializedName("token") val token: String? = null
)

data class GraphQlCommentsOptionsInput(
    @SerializedName("sort") val sort: String?,
    @SerializedName("first") val first: Int = 20,
    @SerializedName("repliesSort") val repliesSort: String = "DESCENDING",
    @SerializedName("repliesFirst") val repliesFirst: Int = 5,
    @SerializedName("after") val after: String? = null,
    @SerializedName("token") val token: String? = null
)

data class GraphQlErrorExtensions(
    @SerializedName("code") val code: String? = null
)

data class GraphQlError(
    @SerializedName("message") val message: String? = null,
    @SerializedName("extensions") val extensions: GraphQlErrorExtensions? = null
)

data class GraphQlCommentsResponse(
    @SerializedName("data") val data: GraphQlCommentsData? = null,
    @SerializedName("errors") val errors: List<GraphQlError>? = null
)

data class GraphQlCommentsData(
    @SerializedName("trackComments") val trackComments: GraphQlTrackComments? = null,
    @SerializedName("trackCommentReplies") val trackCommentReplies: GraphQlTrackComments? = null
)

data class GraphQlTrackComments(
    @SerializedName("comments") val comments: List<GraphQlApiComment>? = null,
    @SerializedName("pageInfo") val pageInfo: GraphQlPageInfo? = null
)

data class GraphQlCommentUser(
    @SerializedName("urn") val urn: String? = null,
    @SerializedName("username") val username: String? = null,
    @SerializedName("permalink") val permalink: String? = null,
    @SerializedName("userAvatarUrlTemplate") val userAvatarUrlTemplate: String? = null,
    @SerializedName("verified") val verified: Boolean = false
) {
    fun toDomainUser(): User? {
        val resolvedId = com.alananasss.kittytune.data.network.parseSoundCloudUrnId(urn)
        if (resolvedId <= 0L && username.isNullOrBlank()) return null
        val avatar = com.alananasss.kittytune.data.network.resolveSoundCloudImageTemplate(userAvatarUrlTemplate, "t500x500")
            ?: userAvatarUrlTemplate
        return User(
            id = resolvedId,
            username = username,
            avatarUrl = avatar,
            permalink = permalink,
            verified = verified,
            userAvatarUrlTemplate = userAvatarUrlTemplate,
            urn = urn
        )
    }
}

data class GraphQlReactionCount(
    @SerializedName("reactionTypeValueUrn") val reactionTypeValueUrn: String? = null,
    @SerializedName("count") val count: Int = 0
)

data class GraphQlCommentReactions(
    @SerializedName("creatorReaction") val creatorReaction: String? = null,
    @SerializedName("reactionCounts") val reactionCounts: List<GraphQlReactionCount>? = null,
    @SerializedName("userReaction") val userReaction: String? = null
)

data class GraphQlCommentReplies(
    @SerializedName("comments") val comments: List<GraphQlApiComment>? = null,
    @SerializedName("total") val total: Int? = null,
    @SerializedName("pageInfo") val pageInfo: GraphQlPageInfo? = null
)

data class GraphQlApiComment(
    @SerializedName("body") val body: String? = null,
    @SerializedName("trackTime") val trackTime: Long? = null,
    @SerializedName("createdAtTimestamp") val createdAtTimestamp: String? = null,
    @SerializedName("urn") val urn: String? = null,
    @SerializedName("user") val user: GraphQlCommentUser? = null,
    @SerializedName("reactions") val reactions: GraphQlCommentReactions? = null,
    @SerializedName("replies") val replies: GraphQlCommentReplies? = null
) {
    fun toComment(creatorArtworkUrl: String? = null, creatorUsername: String? = null): Comment {
        val id = com.alananasss.kittytune.data.network.parseSoundCloudUrnId(urn)
        val createdAt = parseGraphQlCreatedAt(createdAtTimestamp)
        val isCreatorLiked = !reactions?.creatorReaction.isNullOrBlank()
        val isLikedByMe = !reactions?.userReaction.isNullOrBlank()
        val likesCount = reactions?.reactionCounts
            ?.firstOrNull { it.reactionTypeValueUrn == "sc:interactiontypevalue:like" }
            ?.count
            ?: reactions?.reactionCounts?.sumOf { it.count }
            ?: 0
        val mappedReplies = replies?.comments.orEmpty().map {
            it.toComment(creatorArtworkUrl, creatorUsername)
        }
        return Comment(
            id = id,
            body = body.orEmpty(),
            createdAt = createdAt,
            trackTimestamp = trackTime,
            user = user?.toDomainUser(),
            _likesCount = likesCount,
            isLiked = isLikedByMe,
            replies = mappedReplies,
            isLikedByCreator = isCreatorLiked,
            creatorArtworkUrl = if (isCreatorLiked) creatorArtworkUrl else null,
            creatorUsername = if (isCreatorLiked) creatorUsername else null,
            repliesTotal = replies?.total?.toInt() ?: 0,
            repliesCursor = replies?.pageInfo?.nextCursor()
        )
    }

    private fun parseGraphQlCreatedAt(raw: String?): String {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return ""
        val numeric = text.toLongOrNull()
        if (numeric != null && numeric > 0L) {
            val epochMs = if (numeric < 100_000_000_000L) numeric * 1000L else numeric
            return java.time.Instant.ofEpochMilli(epochMs).toString()
        }
        val parsedMs = com.alananasss.kittytune.data.network.parseSoundCloudTimestampMs(text)
        return if (parsedMs > 0L) java.time.Instant.ofEpochMilli(parsedMs).toString() else text
    }
}

data class GraphQlLikesCollectionsRequest(
    @SerializedName("query") val query: String = "query MyLikesCollectionsQuery {\n  myLikesCollections {\n    collections {\n      color\n      displayName\n      id\n      size\n      tracks {\n        urn\n      }\n    }\n  }\n}"
)

data class GraphQlLikesCollectionsResponse(
    @SerializedName("data") val data: GraphQlLikesCollectionsData?,
    @SerializedName("errors") val errors: List<GraphQlError>? = null
)

data class GraphQlLikesCollectionsData(
    @SerializedName("myLikesCollections") val myLikesCollections: GraphQlMyLikesCollections?
)

data class GraphQlMyLikesCollections(
    @SerializedName("collections") val collections: List<GraphQlLikesCollection>?
)

data class GraphQlLikesCollection(
    @SerializedName("id") val id: String?,
    @SerializedName("displayName") val displayName: String?,
    @SerializedName("color") val color: String?,
    @SerializedName("size") val size: Int?,
    @SerializedName("tracks") val tracks: List<GraphQlLikesTrackUrn>?
)

data class GraphQlLikesTrackUrn(
    @SerializedName("urn") val urn: String?
)

/** A genre or a mood SoundCloud sorted some of the likes into. */
data class Vibe(
    val id: String,
    val displayName: String,
    val trackIds: Set<Long> = emptySet()
)

/** "Hip Hop", "Hip-Hop" and "hiphop" are one vibe: SoundCloud writes its ids in several ways. */
internal fun vibeKey(id: String): String = id.lowercase().replace("&", "n").filter { it in 'a'..'z' }
