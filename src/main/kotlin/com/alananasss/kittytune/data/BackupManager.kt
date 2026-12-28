package com.alananasss.kittytune.data

import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.HistoryItem
import com.alananasss.kittytune.data.local.LibraryFolder
import com.alananasss.kittytune.data.local.LibraryItemMeta
import com.alananasss.kittytune.data.local.ListeningStatsEvent
import com.alananasss.kittytune.data.local.LocalArtist
import com.alananasss.kittytune.data.local.LocalPlaylist
import com.alananasss.kittytune.data.local.LocalTrack
import com.alananasss.kittytune.data.local.LyricsOffsetRow
import com.alananasss.kittytune.data.local.PlaylistTrackCrossRef
import com.alananasss.kittytune.data.local.TrackTrimRow
import com.alananasss.kittytune.domain.Track
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Desktop port of the Android BackupManager.
 * Same Gson FullBackupData format & preference type preservation, so a backup
 * exported from Android imports on desktop and vice-versa.
 */
data class FullBackupData(
    val version: Int = 2,
    val timestamp: Long = System.currentTimeMillis(),
    val localTracks: List<LocalTrack>,
    val localPlaylists: List<LocalPlaylist>,
    val playlistRefs: List<PlaylistTrackCrossRef>,
    val savedArtists: List<LocalArtist>,
    val history: List<HistoryItem>,
    val likedTracks: List<Track>,
    val achievements: Map<String, Any?>? = emptyMap(),
    val playerPrefs: Map<String, Any?>,
    val listeningStats: List<ListeningStatsEvent>? = emptyList(),
    val preferenceTypes: Map<String, Map<String, String>>? = null,
    val folders: List<LibraryFolder>? = null,
    val itemMetas: List<LibraryItemMeta>? = null,
    val trims: List<TrackTrimRow>? = null,
    val lyricsOffsets: Map<String, String>? = null,
    val likedPlaylistIds: Set<Long>? = null,
)

object BackupManager {
    private val gson = Gson()
    private val dao get() = AppDatabase.downloadDao
    private val folderDao get() = AppDatabase.folderDao

    suspend fun createBackup(file: File) {
        withContext(Dispatchers.IO) {
            val tracks = dao.getAllStoredTracksList()
            val playlists = dao.getAllPlaylists().first()
            val allRefs = dao.getAllRefs()

            val artists = dao.getAllSavedArtists().first()
            val history = dao.getHistory().first()
            val stats = dao.getEventsAfter(0L)
            val likes = LikeRepository.likedTracks.value
            val snapshot = Prefs.snapshot()
            // The saved Together rooms left prefs.json for a file of their own; backups keep the old key.
            val playerPrefsMap = BackupPreferenceValues.snapshotToPlainMap(snapshot) +
                listOfNotNull(com.alananasss.kittytune.data.together.TogetherSavedStore.exportJson()?.let {
                    com.alananasss.kittytune.data.together.TogetherSavedStore.LEGACY_PREF_KEY to it
                })
            val playerPrefTypes = BackupPreferenceValues.types(snapshot)
            val lyricsOffsets = dao.getAllLyricsOffsets().associate { row ->
                row.trackId.toString() to "${row.offsetMs},${row.anchorMs},${row.endAtMs ?: ""},${row.endOffsetMs ?: ""}"
            }

            val backupData = FullBackupData(
                localTracks = tracks,
                localPlaylists = playlists,
                playlistRefs = allRefs,
                savedArtists = artists,
                history = history,
                likedTracks = likes,
                achievements = emptyMap(),
                playerPrefs = playerPrefsMap,
                listeningStats = stats,
                preferenceTypes = mapOf("player_state" to playerPrefTypes),
                folders = folderDao.getAllFoldersSync(),
                itemMetas = folderDao.getAllItemMetasSync(),
                trims = dao.getAllTrackTrims(),
                lyricsOffsets = lyricsOffsets,
                likedPlaylistIds = LikeRepository.likedPlaylists.value,
            )

            file.writeText(gson.toJson(backupData))
        }
    }

    suspend fun restoreBackup(file: File) {
        withContext(Dispatchers.IO) {
            val jsonString = file.takeIf { it.exists() }?.readText()
                ?: throw Exception(str("error_backup_read"))

            val root = JsonParser.parseString(jsonString).takeIf { it.isJsonObject }?.asJsonObject?.let(::withFieldNames)
                ?: throw Exception(str("error_backup_read"))
            validateBackupStructure(root)
            val data: FullBackupData = gson.fromJson(root, FullBackupData::class.java)
                ?: throw Exception(str("error_backup_read"))

            val now = System.currentTimeMillis()
            val parsedLyricsOffsets = data.lyricsOffsets.orEmpty().mapNotNull { (key, raw) ->
                val trackId = key.toLongOrNull() ?: return@mapNotNull null
                val parts = raw.split(",")
                val offsetMs = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
                val anchorMs = parts.getOrNull(1)?.toLongOrNull() ?: 0L
                val endAtMs = parts.getOrNull(2)?.takeIf { it.isNotBlank() }?.toLongOrNull()
                val endOffsetMs = parts.getOrNull(3)?.takeIf { it.isNotBlank() }?.toLongOrNull()
                LyricsOffsetRow(
                    trackId = trackId,
                    offsetMs = offsetMs,
                    updatedAt = now,
                    anchorMs = anchorMs,
                    endAtMs = endAtMs,
                    endOffsetMs = endOffsetMs,
                )
            }

            val statsChanged = dao.restoreBackup(
                tracks = data.localTracks.orEmpty(),
                playlists = data.localPlaylists.orEmpty(),
                refs = data.playlistRefs.orEmpty(),
                artists = data.savedArtists.orEmpty(),
                history = data.history.orEmpty(),
                stats = data.listeningStats.orEmpty(),
                folders = data.folders.orEmpty(),
                itemMetas = data.itemMetas.orEmpty(),
                trims = data.trims.orEmpty(),
                lyricsOffsets = parsedLyricsOffsets,
            )
            if (statsChanged) ListeningStatsRepository.onStatsChanged()

            LikeRepository.replaceAllLikes(data.likedTracks.orEmpty())
            TrackTrimRepository.invalidate()
            LyricsOffsetRepository.invalidate()
            data.likedPlaylistIds?.let { LikeRepository.restorePlaylistLikes(it) }

            val prefsObject = root.getAsJsonObject("playerPrefs")
            val savedKey = com.alananasss.kittytune.data.together.TogetherSavedStore.LEGACY_PREF_KEY
            prefsObject.get(savedKey)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString?.let {
                com.alananasss.kittytune.data.together.TogetherSavedStore.importJson(it)
            }
            val prefEntries = BackupPreferenceValues.decodeToPrefs(
                values = prefsObject,
                types = data.preferenceTypes?.get("player_state").orEmpty(),
                excludedKeys = setOf(savedKey),
            )
            Prefs.restore(prefEntries)
            com.alananasss.kittytune.data.translation.TranslationSettings.reload()
            DownloadManager.notifyLibraryUpdated()
        }
    }

    fun getBackupFileName(): String {
        val date = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
        return "KittyTune_Backup_$date.backup"
    }
}
