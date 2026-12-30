package com.alananasss.kittytune.ui.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.data.AutoDownloadReport
import com.alananasss.kittytune.data.AutoDownloadStatus
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import com.alananasss.kittytune.utils.Config
import java.io.File
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoDownloadSettingsRenderTest {
    @Test
    fun everyStateButOffSaysSomething() {
        AutoDownloadStatus.entries.forEach { status ->
            val line = autoDownloadState(AutoDownloadReport(status, left = 12))
            if (status == AutoDownloadStatus.OFF) assertNull(line) else assertNotNull(line)
        }
    }

    @Test
    fun limitsAreWrittenAsWholeNumbers() {
        assertEquals("2 GB", "2.00 GB".withoutDecimals())
        assertEquals("20 Go", "20,00 Go".withoutDecimals())
        assertEquals("100 GB", "100 GB".withoutDecimals())
    }

    @Test
    fun theSettingsDrawInTheDark() = draw("dark", AppThemeMode.DARK)

    @Test
    fun theSettingsDrawInTheLight() = draw("light", AppThemeMode.LIGHT)

    private fun draw(name: String, theme: AppThemeMode) {
        Config.init()
        AppDatabase.init()
        LikeRepository.init()
        DownloadManager.init()
        val scene = ImageComposeScene(width = 1200, height = 760, density = Density(2f)) {
            SoundTuneTheme(themeMode = theme, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(16.dp)) { AutoDownloadSettings { "$it B" } }
                }
            }
        }
        try {
            repeat(30) { scene.render(it * 16_000_000L).close() }
            val png = scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
            assertTrue(png.size > 5_000)
            System.getenv("KT_SHOTS")?.let { File(it, "auto-settings-$name.png").writeBytes(png) }
        } finally {
            scene.close()
        }
    }
}
