package com.alananasss.kittytune.data

import com.google.gson.JsonNull
import com.google.gson.JsonParser
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupStructureTest {
    private fun root() = JsonParser.parseString(
        """{"version":1,"localTracks":[],"localPlaylists":[],"playlistRefs":[],"savedArtists":[],"history":[],"likedTracks":[],"achievements":{},"playerPrefs":{}}"""
    ).asJsonObject

    @Test
    fun acceptsEmptyLegacyBackup() {
        validateBackupStructure(root())
    }

    @Test
    fun acceptsVersion2Backup() {
        val r = root()
        r.addProperty("version", 2)
        validateBackupStructure(r)
    }

    @Test
    fun rejectsNullLateCollectionBeforeRestore() {
        val r = root()
        r.add("likedTracks", JsonNull.INSTANCE)
        assertThrows(IllegalArgumentException::class.java) { validateBackupStructure(r) }
    }

    @Test
    fun rejectsMalformedRows() {
        val r = root()
        r.getAsJsonArray("playlistRefs").add(42)
        assertThrows(IllegalArgumentException::class.java) { validateBackupStructure(r) }
    }

    @Test
    fun rejectsUnknownVersion() {
        val r = root()
        r.addProperty("version", 99)
        assertThrows(IllegalArgumentException::class.java) { validateBackupStructure(r) }
    }
}
