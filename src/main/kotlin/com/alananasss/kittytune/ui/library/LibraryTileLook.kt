package com.alananasss.kittytune.ui.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.materialkolor.hct.Hct

internal class LibraryTileLook(
    val key: String,
    val labelKey: String,
    val icon: ImageVector,
    val gradient: List<Color>,
    val flat: Color,
    val onFlat: Color,
)

private val SharedPlaylistGradient = listOf(Color(0xFF51478C), Color(0xFF7F6BB0))

internal fun sharedPlaylistTileLook(scheme: ColorScheme): LibraryTileLook {
    val primaryContainer = Hct.fromInt(scheme.primaryContainer.toArgb())
    val mutedContainer = primaryContainer.withChroma(primaryContainer.chroma * 0.6)
    return LibraryTileLook(
        key = PlayerPreferences.LIBRARY_TILE_TOGETHER,
        labelKey = "together_title",
        icon = Icons.Rounded.Group,
        gradient = SharedPlaylistGradient,
        flat = Color(mutedContainer.toInt()).copy(alpha = scheme.primaryContainer.alpha),
        onFlat = scheme.onPrimaryContainer,
    )
}
