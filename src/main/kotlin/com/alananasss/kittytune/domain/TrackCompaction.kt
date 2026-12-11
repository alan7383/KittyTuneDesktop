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
        val pool = Pool()
        return tracks.map(pool::share)
    }

    /** What the tracks seen so far have in common. Lives as long as the load that fills it, not longer. */
    class Pool {
        private val strings = HashMap<String, String>()
        private val users = HashMap<User, User>()
        private val publishers = HashMap<TrackPublisherMetadata, TrackPublisherMetadata>()

        private fun s(v: String?): String? = v?.let { strings.getOrPut(it) { it } }

        /**
         * The publisher block without its `id` and `urn`: they repeat the track's own id, nothing reads them, and
         * being different on every track they kept otherwise identical blocks from being shared.
         */
        private fun publisher(t: Track): TrackPublisherMetadata? = t.publisherMetadata?.let { full ->
            val own = full.id != null && full.id == t.id.toString()
            val plain = if (own) full.copy(id = null, urn = null) else full
            publishers.getOrPut(plain) { plain }
        }

        fun share(t: Track): Track {
            val user = t.user?.let { users.getOrPut(it) { it } }
            val publisher = publisher(t)
            val policy = s(t.policy)
            val monetization = s(t.monetizationModel)
            val sharing = s(t.sharing)
            val kind = s(t.kind)
            val license = s(t.license)
            val genre = s(t.genre)
            val source = s(t.source)
            val setType = s(t.setType)
            return if (user === t.user && publisher === t.publisherMetadata && policy === t.policy &&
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
