package com.alananasss.kittytune.ui.player

import com.alananasss.kittytune.audio.automix.AutomixPlan

internal fun canScheduleEarlyTransition(hasSuccessor: Boolean, endOfTrackTimer: Boolean, continuousPlayback: Boolean): Boolean =
    hasSuccessor && !endOfTrackTimer && continuousPlayback

internal fun AutomixPlan.matchesTracks(currentTrackId: Long?, nextTrackId: Long?): Boolean =
    currentTrackId != null && nextTrackId != null && currentId == currentTrackId.toString() && nextId == nextTrackId.toString()
