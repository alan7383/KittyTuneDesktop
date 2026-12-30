package com.alananasss.kittytune.ui.player

internal fun sleepTimerTickMs(remainingMs: Long, fadeDurationMs: Long, fadeIntervalMs: Long): Long {
    if (fadeDurationMs > 0L && remainingMs <= fadeDurationMs) return fadeIntervalMs
    val toFade = if (fadeDurationMs > 0L) remainingMs - fadeDurationMs else remainingMs
    val step = remainingMs % 1000L
    return minOf(toFade, if (step == 0L) 1000L else step).coerceAtLeast(fadeIntervalMs)
}
