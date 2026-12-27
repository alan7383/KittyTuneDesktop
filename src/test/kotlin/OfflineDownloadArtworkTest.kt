import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.LocalTrack
import com.alananasss.kittytune.data.local.savedArtworkUri
import com.alananasss.kittytune.data.sync.SyncPlayback
import com.alananasss.kittytune.domain.Format
import com.alananasss.kittytune.domain.Media
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.Transcoding
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.ImageLoaderFactory
import com.alananasss.kittytune.ui.main.TrackInfoHeader
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.mpatric.mp3agic.ID3v24Tag
import com.mpatric.mp3agic.Mp3File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.javacv.FFmpegFrameRecorder
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import javax.imageio.ImageIO
import kotlin.test.assertContentEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class OfflineDownloadArtworkTest {
    @Test fun catalogQueueDisplaysTheSavedCoverWhenTheServerIsGone() = runBlocking {
        val id = System.currentTimeMillis()
        val audio = File.createTempFile("kittytune-offline-", ".wav")
        val cover = File(AppDirs.imageCacheDir, "art_$id.jpg")
        AppDatabase.init()
        val dao = AppDatabase.downloadDao
        // A closed loopback port fails immediately and never hits an external service.
        val artworkUrl = ServerSocket(0).use { "http://127.0.0.1:" + it.localPort + "/cover.jpg" }
        val track = Track(
            id = id,
            title = "Offline cover test",
            artworkUrl = artworkUrl,
            durationMs = 60_000,
            user = User(116, "KittyTune", null),
            media = Media(listOf(Transcoding(artworkUrl, "mp3_128k", Format("progressive", "audio/mpeg")))),
            playbackCount = 1,
            policy = "ALLOW",
            source = "soundcloud",
        )
        val size = 8_000 * 2 * 60
        audio.writeBytes(ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(8_000).putInt(16_000)
            .putShort(2).putShort(16).put("data".toByteArray()).putInt(size).array())
        writeCover(cover)
        dao.insertTrack(LocalTrack(id, "Offline cover test", "KittyTune", artworkUrl,
            60_000, audio.absolutePath, cover.absolutePath, source = "soundcloud"))

        // Otherwise this track stays behind as the "last played", and once another test has changed the device id the
        // next screens take it for a peer's and load it over their own.
        val wasSyncing = SyncPlayback.enabled
        SyncPlayback.enabled = false
        val store = ViewModelStore()
        val vm = withContext(Dispatchers.Main) {
            val factory = viewModelFactory { initializer { PlayerViewModel(Application()) } }
            ViewModelProvider.create(store, factory)[PlayerViewModel::class]
        }
        try {
            val restoring = PlayerViewModel::class.java.getDeclaredField("isRestoringSession").apply { isAccessible = true }
            withTimeout(15_000) {
                while (withContext(Dispatchers.Main) { restoring.getBoolean(vm) }) delay(25)
            }
            withContext(Dispatchers.Main) { vm.playPlaylist(listOf(track), respectShuffle = false) }
            withTimeout(15_000) {
                while (withContext(Dispatchers.Main) {
                        MusicManager.player.currentMediaItem?.uri != audio.absolutePath ||
                            !MusicManager.player.isPlaying || MusicManager.positionMs < 500L
                    }) delay(30)
            }

            val frame = renderPlayer(vm)
            var pink = 0
            var teal = 0
            for (y in 18 until 380 step 8) {
                for (x in 18 until 362 step 8) {
                    val pixel = Color(frame.getRGB(x, y))
                    if (pixel.red > 185 && pixel.green < 75 && pixel.blue in 92..178) pink++
                    if (pixel.red < 75 && pixel.green > 165 && pixel.blue in 125..212) teal++
                }
            }
            assertTrue(pink > 15 && teal > 15,
                "The stored cover was absent during local playback (pink=$pink, teal=$teal)")
            checkNotNull(SingletonImageLoader.get(PlatformContext.INSTANCE).diskCache).clear()
            assertTrue(cover.isFile, "Clearing the image cache removed an older download's cover")
        } finally {
            withContext(Dispatchers.Main) {
                vm.pause()
                MusicManager.stop()
                store.clear()
                MusicManager.currentTrack = null
                MusicManager.updateContext(null)
            }
            SyncPlayback.enabled = wasSyncing
            dao.deleteTrack(id)
            cover.delete()
            audio.delete()
        }
    }

    @Test fun missingLegacyCoverIsRecoveredFromTheDownloadedMp3() {
        val id = System.currentTimeMillis()
        val cover = File(AppDirs.imageCacheDir, "art_$id.jpg")
        val source = File.createTempFile("kittytune-untagged-", ".mp3")
        val audio = File.createTempFile("kittytune-tagged-", ".mp3")
        try {
            writeCover(cover)
            val expected = cover.readBytes()
            FFmpegFrameRecorder(source, 1).apply {
                format = "mp3"
                audioCodec = avcodec.AV_CODEC_ID_MP3
                sampleRate = 44_100
                audioBitrate = 128_000
                try {
                    start()
                    recordSamples(44_100, 1, ShortBuffer.wrap(ShortArray(44_100)))
                    stop()
                } finally {
                    release()
                }
            }
            Mp3File(source).apply {
                id3v2Tag = ID3v24Tag().apply { setAlbumImage(expected, "image/jpeg") }
                save(audio.absolutePath)
            }
            assertTrue(cover.delete())
            val saved = LocalTrack(id, "Offline cover test", "KittyTune", "", 1_000,
                audio.absolutePath, cover.absolutePath, source = "soundcloud")

            assertNotNull(saved.savedArtworkUri())
            assertContentEquals(expected, cover.readBytes())
        } finally {
            cover.delete()
            source.delete()
            audio.delete()
        }
    }

    private fun writeCover(file: File) {
        val image = BufferedImage(240, 240, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        try {
            graphics.color = Color(0xe5268c)
            graphics.fillRect(0, 0, 240, 240)
            graphics.color = Color(0x22c8ac)
            graphics.fillOval(27, 27, 186, 186)
        } finally {
            graphics.dispose()
        }
        ImageIO.write(image, "jpg", file)
    }

    private suspend fun renderPlayer(vm: PlayerViewModel): BufferedImage {
        // Another test may have drawn an image already, and the loader is the process's.
        @OptIn(coil3.annotation.DelicateCoilApi::class)
        SingletonImageLoader.setUnsafe(ImageLoaderFactory.create())
        val scene = withContext(Dispatchers.Main) {
            ImageComposeScene(width = 380, height = 540) {
                MaterialTheme {
                    Surface {
                        Column(Modifier.padding(18.dp)) {
                            vm.uiCurrentTrack?.let { track ->
                                TrackInfoHeader(vm, track, isSpotifyTrack = false, isCompact = false, isUltraCompact = false)
                            }
                        }
                    }
                }
            }
        }
        try {
            repeat(14) {
                withContext(Dispatchers.Main) { scene.render().close() }
                delay(60)
            }
            return withContext(Dispatchers.Main) {
                scene.render().use { image ->
                    checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { data ->
                        System.getenv("KITTYTUNE_OFFLINE_COVER_SCREENSHOT")?.let { File(it).writeBytes(data.bytes) }
                        ImageIO.read(data.bytes.inputStream())
                    }
                }
            }
        } finally {
            withContext(Dispatchers.Main) { scene.close() }
        }
    }
}
