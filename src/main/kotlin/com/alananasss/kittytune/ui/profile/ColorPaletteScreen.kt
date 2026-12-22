package com.alananasss.kittytune.ui.profile

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.common.SettingsScaffold

@Composable
fun ColorPaletteScreen(onBackClick: () -> Unit) {
    SettingsScaffold(
        title = str("color_palette_screen_title"),
        onBackClick = onBackClick
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            com.alananasss.kittytune.ui.customize.ThemeColorsPage()
            Spacer(Modifier.height(80.dp))
        }
    }
}

internal fun Int.toHsv(): FloatArray {
    val r = (this shr 16) and 0xFF
    val g = (this shr 8) and 0xFF
    val b = this and 0xFF
    val hsb = FloatArray(3)
    com.alananasss.kittytune.core.Hsb.fromRgb(r, g, b, hsb)
    return floatArrayOf(hsb[0] * 360f, hsb[1], hsb[2])
}

internal fun hsvToSeedArgb(hue: Float, saturation: Float, value: Float): Int =
    com.alananasss.kittytune.core.Hsb.toRgb(
        (if (hue >= 360f) 0f else hue.coerceIn(0f, 360f)) / 360f,
        saturation.coerceIn(0f, 1f),
        value.coerceIn(0f, 1f)
    )
