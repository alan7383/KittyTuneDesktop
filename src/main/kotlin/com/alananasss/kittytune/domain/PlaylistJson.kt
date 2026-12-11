package com.alananasss.kittytune.domain

import com.google.gson.Gson
import com.google.gson.TypeAdapter
import com.google.gson.TypeAdapterFactory
import com.google.gson.reflect.TypeToken
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter

/** How the playlist being read wants its tracks. Set by [ListedPlaylistsAdapter], for its own thread only. */
private class TracksSkipped {
    var cover: String? = null
    var count = 0

    fun reset() {
        cover = null
        count = 0
    }
}

private val skipping = ThreadLocal<TracksSkipped?>()

/** The tracks of a [Playlist], read one by one; null when the server sent something else than a list. */
class PlaylistTracksAdapter : TypeAdapterFactory {
    @Suppress("UNCHECKED_CAST")
    override fun <T> create(gson: Gson, type: TypeToken<T>): TypeAdapter<T> = object : TypeAdapter<List<Track>?>() {
        private val track = gson.getAdapter(Track::class.java)

        override fun write(out: JsonWriter, value: List<Track>?) {
            if (value == null) {
                out.nullValue()
                return
            }
            out.beginArray()
            value.forEach { track.write(out, it) }
            out.endArray()
        }

        override fun read(reader: JsonReader): List<Track>? {
            if (reader.peek() != JsonToken.BEGIN_ARRAY) {
                reader.skipValue()
                return null
            }
            val skipped = skipping.get()
            val tracks = if (skipped == null) ArrayList<Track>() else null
            reader.beginArray()
            while (reader.hasNext()) {
                if (tracks != null) {
                    track.read(reader)?.let(tracks::add)
                } else if (skipped != null) {
                    // SoundCloud fills in the first five tracks and sends the others as bare ids.
                    if (skipped.cover == null && skipped.count < COVER_WITHIN) {
                        skipped.cover = track.read(reader)?.fullResArtwork?.takeIf(::usablePlaylistCover)
                    } else {
                        reader.skipValue()
                    }
                    skipped.count++
                }
            }
            reader.endArray()
            return tracks
        }
    } as TypeAdapter<T>

    private companion object {
        const val COVER_WITHIN = 10
    }
}

/**
 * Playlists that are only listed, such as those a track appears in: read without their tracks.
 *
 * The server sends every track of every playlist. Sorted by popularity, the page of one track lists some 4,000
 * playlists, and keeping them whole held 400,000 tracks in memory to show a cover, a title and a number. What a row
 * takes from the tracks is worked out while they are skipped: the cover of a playlist that has none of its own,
 * and how many there are. Opening or playing one of these playlists asks for it again by id.
 */
class ListedPlaylistsAdapter : TypeAdapterFactory {
    @Suppress("UNCHECKED_CAST")
    override fun <T> create(gson: Gson, type: TypeToken<T>): TypeAdapter<T> = object : TypeAdapter<List<Playlist>?>() {
        private val playlist = gson.getAdapter(Playlist::class.java)

        override fun write(out: JsonWriter, value: List<Playlist>?) {
            if (value == null) {
                out.nullValue()
                return
            }
            out.beginArray()
            value.forEach { playlist.write(out, it) }
            out.endArray()
        }

        override fun read(reader: JsonReader): List<Playlist>? {
            if (reader.peek() == JsonToken.NULL) {
                reader.nextNull()
                return null
            }
            val before = skipping.get()
            val skipped = TracksSkipped()
            skipping.set(skipped)
            try {
                val playlists = ArrayList<Playlist>()
                reader.beginArray()
                while (reader.hasNext()) {
                    skipped.reset()
                    playlist.read(reader)?.let { playlists.add(it.listed(skipped)) }
                }
                reader.endArray()
                return playlists
            } finally {
                if (before == null) skipping.remove() else skipping.set(before)
            }
        }
    } as TypeAdapter<T>

    private fun Playlist.listed(skipped: TracksSkipped): Playlist {
        val cover = skipped.cover.takeIf { artworkUrl.isNullOrEmpty() && calculatedArtworkUrl.isNullOrEmpty() }
        val count = skipped.count.takeIf { trackCount == null && it > 0 }
        return if (cover == null && count == null) this
        else copy(artworkUrl = cover ?: artworkUrl, trackCount = count ?: trackCount)
    }
}
