package com.alananasss.kittytune.data.mix

import com.alananasss.kittytune.core.Prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Mix mode on the listener's own playlists: each row shows its tempo and Camelot key, a transition sits between rows
 * and the harmonic sort is offered. It was a toggle in each playlist's toolbar that reset on every visit; it is now
 * one setting, in the Automix card of the effects (tester's list, 70).
 */
object MixModePref {
    private const val KEY = "mix_mode_playlists"

    private val _enabled = MutableStateFlow(Prefs.getBoolean(KEY, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun set(on: Boolean) {
        _enabled.value = on
        Prefs.putBoolean(KEY, on)
    }
}
