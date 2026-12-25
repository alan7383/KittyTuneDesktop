package com.alananasss.kittytune.ui.setup

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

/**
 * What can be drawn on what.
 *
 * A scheme promises that an "on" colour reads on its ground, and nothing about an accent on its own container: with a
 * vivid style they can be all but the same colour, and a logo in one vanishes on the other. So nothing in the setup
 * draws an accent on a container without asking here first.
 */

/** Enough for a logo, a shape or a large word (WCAG). */
internal const val SEEN = 3f

/** Enough for small text (WCAG). */
internal const val READ = 4.5f

internal fun contrast(a: Color, b: Color): Float {
    val one = a.luminance() + 0.05f
    val other = b.luminance() + 0.05f
    return if (one > other) one / other else other / one
}

/** The accents that show on [ground], each with what is drawn on it, and [ink] itself, which always does. */
internal fun ColorScheme.showingOn(ground: Color, ink: Color): List<Pair<Color, Color>> =
    listOf(primary to onPrimary, secondary to onSecondary, tertiary to onTertiary).filter { contrast(it.first, ground) >= SEEN } + (ink to ground)

/** A card, what is written on it, the accent its picture is drawn with, and what goes on that accent. */
internal class Stage(val ground: Color, val ink: Color, val mark: Color, val onMark: Color)

/** The primary card while its accent shows on it, and the secondary one when the two are too close to tell apart. */
internal fun ColorScheme.stage(): Stage {
    if (contrast(primary, primaryContainer) >= SEEN) return Stage(primaryContainer, onPrimaryContainer, primary, onPrimary)
    return secondaryStage()
}

/** The secondary card, with the secondary accent on it whenever it shows. */
internal fun ColorScheme.secondaryStage(): Stage {
    val showing = showingOn(secondaryContainer, onSecondaryContainer)
    val (mark, onMark) = showing.firstOrNull { it.first == secondary } ?: showing.first()
    return Stage(secondaryContainer, onSecondaryContainer, mark, onMark)
}

/** A quieter [ink] for the second line, unless being quieter would make it hard to read on [ground]. */
internal fun quieter(ink: Color, ground: Color): Color = ink.copy(alpha = 0.8f).takeIf { contrast(it.compositeOver(ground), ground) >= READ } ?: ink
