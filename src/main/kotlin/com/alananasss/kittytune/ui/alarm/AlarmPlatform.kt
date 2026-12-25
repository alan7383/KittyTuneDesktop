package com.alananasss.kittytune.ui.alarm

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.trackTextInput as guardTyping
import com.alananasss.kittytune.data.BlockManager
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.data.alarm.AlarmMusic
import com.alananasss.kittytune.data.alarm.AlarmMusic.toTrack
import com.alananasss.kittytune.data.alarm.AlarmSource
import com.alananasss.kittytune.data.alarm.AlarmSourceKind
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.domain.Track
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** What the alarm screens need from the desktop. Android has a file of the same name. */
internal const val ALARM_CAN_VIBRATE = false

internal fun alarmLocale(): Locale = Strings.locale()

/** Where the listener lives, which is what the first day of the week depends on; a language alone does not say. */
internal fun alarmRegion(): Locale =
    Locale.getDefault(Locale.Category.FORMAT).takeIf { it.country.isNotEmpty() } ?: Locale.FRANCE

/** As the system writes the time, whatever language the app is in. */
internal fun alarmIs24Hour(): Boolean = systemUses24Hours

private val systemUses24Hours by lazy {
    val pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(
        null, FormatStyle.SHORT, java.time.chrono.IsoChronology.INSTANCE, Locale.getDefault(Locale.Category.FORMAT),
    )
    'a' !in pattern && 'B' !in pattern
}

@Composable
internal fun AlarmArtwork(url: String, modifier: Modifier) {
    AsyncImage(url, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
}

/** A decoration that never ends, at the app's own ambient rate rather than the screen's. */
@Composable
internal fun alarmLoop(periodMs: Int, from: Float, to: Float, reverse: Boolean): androidx.compose.runtime.State<Float> =
    com.alananasss.kittytune.ui.common.rememberAmbientLoop(
        periodMs, from, to,
        if (reverse) androidx.compose.animation.core.RepeatMode.Reverse else androidx.compose.animation.core.RepeatMode.Restart,
        if (reverse) androidx.compose.animation.core.FastOutSlowInEasing else androidx.compose.animation.core.LinearEasing,
    )

internal fun Modifier.trackTextInput(): Modifier = guardTyping()

/** The surface the alarm editor opens on: a dialog here, a bottom sheet on a phone. */
@Composable
internal fun AlarmSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.padding(24.dp).widthIn(max = 600.dp).heightIn(max = 860.dp),
            shape = RoundedCornerShape(36.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            content = content,
        )
    }
}

internal object AlarmLibrary {
    suspend fun playlists(): List<AlarmSource> = withContext(Dispatchers.IO) {
        runCatching { DownloadManager.getAllPlaylistsFlow().first() }.getOrDefault(emptyList()).map { playlist ->
            AlarmSource(
                kind = AlarmSourceKind.PLAYLIST,
                id = playlist.id,
                title = playlist.title,
                subtitle = playlist.artist,
                artwork = playlist.localCoverPath?.takeIf { it.isNotBlank() } ?: playlist.artworkUrl,
            )
        }
    }

    /** Liked and downloaded songs that match, then what the search finds online. */
    suspend fun songs(query: String): List<AlarmSource> = withContext(Dispatchers.IO) {
        val mine = LikeRepository.likedTracks.value +
            runCatching { AppDatabase.downloadDao.getAllTracksList().map { it.toTrack() } }.getOrDefault(emptyList())
        if (query.isBlank()) return@withContext mine.distinctBy { it.id }.take(60).map(::source)
        val here = mine.filter { it.title.orEmpty().contains(query, true) || it.displayArtist.contains(query, true) }
        val online = try {
            RetrofitClient.create().searchTracks(query, limit = 20).collection
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
        BlockManager.filterBlocked(here.take(20) + online).distinctBy { it.id }.map(::source)
    }

    fun source(track: Track) = AlarmSource(
        kind = AlarmSourceKind.TRACK,
        id = track.id,
        title = track.title.orEmpty(),
        subtitle = track.displayArtist.ifBlank { track.user?.username.orEmpty() },
        artwork = track.localArtworkUri ?: track.artworkUrl.orEmpty(),
        track = AlarmMusic.encodeTrack(track),
    )
}
