package com.alananasss.kittytune.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The official Discord brand glyph as an [ImageVector].
 *
 * Sourced from the official vector path (`drawable/ic_discord.xml` / `icons/discord.svg`).
 */
val Icons.Rounded.Discord: ImageVector by lazy {
    ImageVector.Builder(
        name = "Discord",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = PathParser().parsePathString(
            "M19.27,4.49C17.81,3.82 16.22,3.32 14.54,3.02C14.33,3.39 14.09,3.88 13.92,4.28" +
                "C12.14,4.01 10.38,4.01 8.63,4.28C8.45,3.88 8.21,3.39 8,3.02C6.32,3.32 4.72,3.82 3.27,4.49" +
                "C0.29,8.94 -0.51,13.27 0.1,17.55C2.08,19.01 3.99,19.9 5.86,20.48C6.33,19.85 6.74,19.17 7.08,18.45" +
                "C6.4,18.2 5.76,17.88 5.16,17.49C5.32,17.38 5.48,17.26 5.63,17.14C9.44,18.9 13.59,18.9 17.35,17.14" +
                "C17.51,17.26 17.67,17.38 17.83,17.49C17.23,17.88 16.59,18.2 15.91,18.45C16.25,19.17 16.67,19.85 17.13,20.48" +
                "C19,19.9 20.91,19.01 22.89,17.55C23.6,12.24 21.69,7.96 19.27,4.49ZM8.01,15.11C6.88,15.11 5.95,14.07 5.95,12.79" +
                "C5.95,11.52 6.86,10.47 8.01,10.47C9.17,10.47 10.09,11.52 10.07,12.79C10.07,14.07 9.17,15.11 8.01,15.11ZM15.01,15.11" +
                "C13.88,15.11 12.95,14.07 12.95,12.79C12.95,11.52 13.86,10.47 15.01,10.47C16.17,10.47 17.09,11.52 17.07,12.79" +
                "C17.07,14.07 16.17,15.11 15.01,15.11Z"
        ).toNodes(),
        fill = SolidColor(Color.Black),
    ).build()
}

val DiscordIcon: ImageVector get() = Icons.Rounded.Discord

/**
 * Slashed-out variant of [Icons.Rounded.Discord] shown when Discord Rich Presence is turned off.
 *
 * Uses a symmetric diagonal gap and Material-style rounded bar (`strokeWidth ~ 1.9 dp` on a 24x24
 * viewport) so the disabled state reads unmistakably alongside [Icons.Rounded.VisibilityOff].
 */
val Icons.Rounded.DiscordOff: ImageVector by lazy {
    ImageVector.Builder(
        name = "DiscordOff",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = PathParser().parsePathString(
            "M2.73,5.34C0.19,9.49 -0.47,13.54 0.1,17.55C2.08,19.01 3.99,19.9 5.86,20.48" +
                "C6.33,19.85 6.74,19.17 7.08,18.45C6.4,18.2 5.76,17.88 5.16,17.49" +
                "C5.32,17.38 5.48,17.26 5.63,17.14C8.76,18.59 12.12,18.84 15.3,17.92" +
                "L10.07,12.69C10.07,12.72 10.07,12.76 10.07,12.79C10.07,14.07 9.17,15.11 8.01,15.11" +
                "C6.88,15.11 5.95,14.07 5.95,12.79C5.95,11.58 6.78,10.56 7.86,10.48L2.73,5.34Z" +
                "M15.98,18.6C16.31,19.26 16.7,19.89 17.13,20.48C17.31,20.42 17.5,20.36 17.68,20.3" +
                "L15.98,18.6Z" +
                "M21.26,18.64C21.8,18.32 22.34,17.96 22.89,17.55C23.6,12.24 21.69,7.96 19.27,4.49" +
                "C17.81,3.82 16.22,3.32 14.54,3.02C14.33,3.39 14.09,3.88 13.92,4.28" +
                "C12.14,4.01 10.38,4.01 8.63,4.28C8.45,3.88 8.21,3.39 8,3.02" +
                "C7.35,3.14 6.7,3.28 6.08,3.46L13.66,11.04C14.02,10.69 14.49,10.47 15.01,10.47" +
                "C16.17,10.47 17.09,11.52 17.07,12.79C17.07,13.28 16.94,13.73 16.72,14.1" +
                "L21.26,18.64Z"
        ).toNodes(),
        fill = SolidColor(Color.Black),
    ).addPath(
        pathData = PathParser().parsePathString(
            "M1.82,1.82c-0.37,0.37 -0.37,0.97 0,1.34l18.9,18.9" +
                "c0.37,0.37 0.97,0.37 1.34,0c0.37,-0.37 0.37,-0.97 0,-1.34L3.16,1.82" +
                "c-0.37,-0.37 -0.97,-0.37 -1.34,0Z"
        ).toNodes(),
        fill = SolidColor(Color.Black),
    ).build()
}

val DiscordOffIcon: ImageVector get() = Icons.Rounded.DiscordOff
