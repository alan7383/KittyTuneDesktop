package com.alananasss.kittytune.data.local

import com.alananasss.kittytune.domain.Track
import com.google.gson.Gson
import com.google.gson.JsonParser
import java.io.Reader
import java.io.StringWriter
import java.util.IdentityHashMap

/** The queue file is still an array of tracks. The first object may additionally carry
 * the live permutation. Older versions ignore the extra property. Save the canonical
 * occurrence index as before, so non-queue state writes do not need to rewrite the file. */
internal data class QueueOrderSnapshot(val canonical: List<Track>, val order: List<Int>? = null) {
    fun playback(shuffled:Boolean): List<Track> = if(shuffled && order != null) order.map(canonical::get) else canonical
    fun playbackIndex(canonicalIndex:Int, shuffled:Boolean): Int =
        if(shuffled && order != null) order.indexOf(canonicalIndex) else canonicalIndex

    fun encode(gson:Gson): String {
        if(order == null || canonical.isEmpty()) return gson.toJson(canonical)
        val out=StringWriter()
        gson.newJsonWriter(out).use { writer ->
            writer.beginArray()
            val first=gson.toJsonTree(canonical.first()).asJsonObject
            first.add(KEY,gson.toJsonTree(order))
            gson.toJson(first,writer)
            for (i in 1 until canonical.size) gson.toJson(canonical[i], Track::class.java, writer)
            writer.endArray()
        }
        return out.toString()
    }

    companion object {
        private const val KEY="_kittytunePlayOrder"
        fun permutation(canonical:List<Track>, active:List<Track>): List<Int>? {
            if(canonical.isEmpty() || canonical.size!=active.size) return null
            val byIdentity=IdentityHashMap<Track,ArrayDeque<Int>>()
            canonical.forEachIndexed { index, track -> byIdentity.getOrPut(track){ ArrayDeque() }.addLast(index) }
            return active.map { byIdentity[it]?.removeFirstOrNull() ?: return null }
        }

        fun decode(input:Reader,gson:Gson):QueueOrderSnapshot {
            val tracks=ArrayList<Track>()
            var order:List<Int>?=null
            gson.newJsonReader(input).use { reader ->
                reader.beginArray()
                if(reader.hasNext()) {
                    val first=JsonParser.parseReader(reader).asJsonObject
                    val encoded=first.remove(KEY)
                    order=runCatching { encoded?.asJsonArray?.map { it.asString.toInt() } }.getOrNull()
                    tracks.add(gson.fromJson(first,Track::class.java))
                    while(reader.hasNext()) tracks.add(gson.fromJson(reader,Track::class.java))
                }
                reader.endArray()
            }
            return QueueOrderSnapshot(tracks,order?.takeIf { a ->
                a.size==tracks.size && a.all { it in tracks.indices } && a.toSet().size==tracks.size
            })
        }
    }
}
