package com.alananasss.kittytune.data

import com.google.gson.JsonObject

internal fun validateBackupStructure(root: JsonObject) {
    val version = root.get("version")?.takeIf { it.isJsonPrimitive }?.asInt
    require(version in 1..2) { "Unsupported backup version" }
    for (name in listOf("localTracks", "localPlaylists", "playlistRefs", "savedArtists", "history", "likedTracks")) {
        val rows = root.get(name)
        require(rows?.isJsonArray == true && rows.asJsonArray.all { it.isJsonObject }) { "Invalid backup collection: $name" }
    }
    require(root.get("playerPrefs")?.isJsonObject == true) { "Invalid backup preferences: playerPrefs" }
    root.get("achievements")?.takeUnless { it.isJsonNull }?.let {
        require(it.isJsonObject) { "Invalid backup preferences: achievements" }
    }
    for (name in listOf("folders", "itemMetas", "trims")) {
        val rows = root.get(name)?.takeUnless { it.isJsonNull } ?: continue
        require(rows.isJsonArray && rows.asJsonArray.all { it.isJsonObject }) { "Invalid backup collection: $name" }
    }
    root.get("lyricsOffsets")?.takeUnless { it.isJsonNull }?.let {
        require(it.isJsonObject) { "Invalid backup lyricsOffsets" }
    }
    root.get("likedPlaylistIds")?.takeUnless { it.isJsonNull }?.let {
        require(it.isJsonArray && it.asJsonArray.all { el -> el.isJsonPrimitive }) { "Invalid backup likedPlaylistIds" }
    }
}
