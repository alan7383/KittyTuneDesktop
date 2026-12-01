package com.alananasss.kittytune.domain

/**
 * Shares what a large list of tracks repeats, without changing a single value.
 *
 * A library read from the database gives every track its own copy of everything: each liked song of an artist
 * carries its own [User], and every track its own "ALLOW", "track", "public", "all-rights-reserved" strings. Across
 * a few thousand likes that came to several megabytes of identical objects. Only objects that are `equals` are
 * merged (data classes), so nothing a screen shows can differ from before.
 */
object TrackCompaction {
    fun compact(tracks: List<Track>): List<Track> {
        if (tracks.size < 2) return tracks
        val strings = HashMap<String, String>()
        val users = HashMap<User, User>()
        val publishers = HashMap<TrackPublisherMetadata, TrackPublisherMetadata>()
        fun s(v: String?): String? = v?.let { strings.getOrPut(it) { it } }
        return tracks.map { t ->
            val user = t.user?.let { users.getOrPut(it) { it } }
            val publisher = t.publisherMetadata?.let { publishers.getOrPut(it) { it } }
            val policy = s(t.policy)
            val monetization = s(t.monetizationModel)
            val sharing = s(t.sharing)
            val kind = s(t.kind)
            val license = s(t.license)
            val genre = s(t.genre)
            val source = s(t.source)
            val setType = s(t.setType)
            if (user === t.user && publisher === t.publisherMetadata && policy === t.policy &&
                monetization === t.monetizationModel && sharing === t.sharing && kind === t.kind &&
                license === t.license && genre === t.genre && source === t.source && setType === t.setType
            ) {
                t
            } else {
                t.copy(
                    user = user, publisherMetadata = publisher, policy = policy, monetizationModel = monetization,
                    sharing = sharing, kind = kind, license = license, genre = genre, source = source, setType = setType,
                )
            }
        }
    }
}
