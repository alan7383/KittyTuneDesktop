package com.alananasss.kittytune.core

import com.alananasss.kittytune.domain.Format
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.TypeAdapter
import com.google.gson.TypeAdapterFactory
import com.google.gson.reflect.TypeToken
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter

/**
 * Lets equal strings read from JSON be one object.
 *
 * SoundCloud repeats itself: every track of an artist carries the whole profile, and every stream of every track its
 * own "audio/mpeg", "hls" and "sq". With a few artist pages open, half of the strings in memory were copies.
 *
 * Fixed tables indexed by hash, where a newer string takes the place of an older one: nothing grows, and nothing
 * needs a lock. Threads that race only miss a chance to share.
 */
object SharedStrings {
    private const val SHORT_SLOTS = 4096
    private const val MAX_SHORT = 200

    /** Profile and track descriptions: repeated within a page, so remembering a few is enough. */
    private const val LONG_SLOTS = 64
    private const val MAX_LONG = 4096

    private val short = arrayOfNulls<String>(SHORT_SLOTS)
    private val long = arrayOfNulls<String>(LONG_SLOTS)

    fun share(value: String): String {
        val table = when {
            value.isEmpty() -> return ""
            value.length <= MAX_SHORT -> short
            value.length <= MAX_LONG -> long
            else -> return value
        }
        val hash = value.hashCode()
        val slot = (hash xor (hash ushr 16)) and (table.size - 1)
        table[slot]?.let { if (it == value) return it }
        table[slot] = value
        return value
    }

    /** What Gson does with strings by itself, sharing them on the way in. */
    private object Adapter : TypeAdapter<String>() {
        override fun read(reader: JsonReader): String? = when (reader.peek()) {
            JsonToken.NULL -> { reader.nextNull(); null }
            JsonToken.BOOLEAN -> reader.nextBoolean().toString()
            else -> share(reader.nextString())
        }

        override fun write(writer: JsonWriter, value: String?) {
            writer.value(value)
        }
    }

    /** A track has three to five streams, and all of SoundCloud a handful of formats. */
    private object FormatAdapter : TypeAdapterFactory {
        private val known = arrayOfNulls<Format>(64)

        @Suppress("UNCHECKED_CAST")
        override fun <T> create(gson: Gson, type: TypeToken<T>): TypeAdapter<T>? {
            if (type.rawType != Format::class.java) return null
            val plain = gson.getDelegateAdapter(this, type) as TypeAdapter<Format>
            return object : TypeAdapter<Format>() {
                override fun read(reader: JsonReader): Format? {
                    val format = plain.read(reader) ?: return null
                    val hash = format.hashCode()
                    val slot = (hash xor (hash ushr 16)) and (known.size - 1)
                    known[slot]?.let { if (it == format) return it }
                    known[slot] = format
                    return format
                }

                override fun write(writer: JsonWriter, value: Format?) = plain.write(writer, value)
            } as TypeAdapter<T>
        }
    }

    /** For models kept in memory: tracks, profiles, playlists. */
    val gson: Gson by lazy {
        GsonBuilder().registerTypeAdapter(String::class.java, Adapter)
            .registerTypeAdapterFactory(FormatAdapter).create()
    }
}
