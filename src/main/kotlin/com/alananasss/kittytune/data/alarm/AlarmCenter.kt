package com.alananasss.kittytune.data.alarm

import com.alananasss.kittytune.core.DesktopNotifications
import com.alananasss.kittytune.core.MainWindowRaiser
import com.alananasss.kittytune.core.PendingNavigation
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.sync.ConnectManager
import com.alananasss.kittytune.ui.alarm.AlarmFormat
import com.alananasss.kittytune.ui.player.PlayerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The music alarms of the desktop app: the list, the wait for the next one, and the one that is ringing.
 *
 * The wait lives in the app, which knows how to play; [AlarmWakeTimer] gets the computer and the app up in time
 * when either is not.
 */
object AlarmCenter {
    /** The alarm that is ringing. [bell] once the built-in sound has taken over from the music. */
    data class Ringing(val alarm: MusicAlarm, val at: Long, val bell: Boolean)

    private const val PREF_WAKE = "music_alarm_wake_computer"

    /**
     * The clock is looked at again this often, however far the alarm is: it can be changed, and a delay does not
     * advance while the computer sleeps.
     */
    private const val POLL_MS = 10_000L
    private const val WARM_UP_MS = 3 * 60_000L

    /** Held from here on: woken for the alarm, the computer would go back to sleep before it. */
    private const val STAY_AWAKE_MS = 90_000L

    /** While an alarm rings, what it takes to ring again should the app not live to see the end of it. */
    private const val PREF_GUARD = "music_alarm_ringing"
    private const val GUARD_EVERY_MS = 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val alarms: StateFlow<List<MusicAlarm>> = Prefs.stringFlow(MusicAlarms.PREF_KEY, null)
        .map(MusicAlarms::decode)
        .stateIn(scope, SharingStarted.Eagerly, stored())
    val snooze: StateFlow<AlarmSnooze?> = Prefs.stringFlow(MusicAlarms.PREF_SNOOZE_KEY, null)
        .map(MusicAlarms::decodeSnooze)
        .stateIn(scope, SharingStarted.Eagerly, storedSnooze())

    private val _ringing = MutableStateFlow<Ringing?>(null)
    val ringing: StateFlow<Ringing?> = _ringing.asStateFlow()

    private var commands: Channel<AlarmCommand>? = null

    /** An alarm to create with this music, asked for from a song's menu. The alarms page takes it. */
    val draftSource = MutableStateFlow<AlarmSource?>(null)

    var wakesComputer: Boolean
        get() = Prefs.getBoolean(PREF_WAKE, true)
        set(value) = Prefs.putBoolean(PREF_WAKE, value)
    val wakesComputerFlow get() = Prefs.booleanFlow(PREF_WAKE, true)

    private fun stored() = MusicAlarms.decode(Prefs.getString(MusicAlarms.PREF_KEY, null))
    private fun storedSnooze() = MusicAlarms.decodeSnooze(Prefs.getString(MusicAlarms.PREF_SNOOZE_KEY, null))

    /** Whether closing the app would silence an alarm to come: the window then goes to the tray instead. */
    fun hasUpcoming(): Boolean = MusicAlarms.next(stored(), storedSnooze(), System.currentTimeMillis()) != null

    private var trayExplained = false

    /** Said once a session, the first time closing the window left the app in the tray for an alarm. */
    fun explainTray() {
        if (trayExplained) return
        val next = MusicAlarms.next(stored(), storedSnooze(), System.currentTimeMillis()) ?: return
        trayExplained = true
        scope.launch {
            DesktopNotifications.show(str("alarm_tray_title"), str("alarm_tray_text", AlarmFormat.dayAndTime(next.at)), onActivated = { MainWindowRaiser.raise() })
        }
    }

    // --- the list ----------------------------------------------------------------------------

    @Synchronized
    private fun update(change: (List<MusicAlarm>) -> List<MusicAlarm>) {
        Prefs.putString(MusicAlarms.PREF_KEY, MusicAlarms.encode(change(stored())))
    }

    private fun updateOne(id: Long, change: (MusicAlarm) -> MusicAlarm) =
        update { list -> list.map { if (it.id == id) change(it) else it } }

    /** Saves [alarm], new or changed, and switches it on. Its rings up to [skipUntil] are left out. */
    fun save(alarm: MusicAlarm, skipUntil: Long? = null) {
        val armed = alarm.armed(System.currentTimeMillis()).let { if (skipUntil != null) it.copy(skipUntil = maxOf(it.skipUntil, skipUntil)) else it }
        clearSnooze(alarm.id)
        update { list -> if (list.any { it.id == alarm.id }) list.map { if (it.id == alarm.id) armed else it } else list + armed }
        scope.launch { AlarmMusic.warmUp(armed) }
    }

    fun setEnabled(id: Long, enabled: Boolean) {
        if (!enabled) clearSnooze(id)
        updateOne(id) { if (enabled) it.armed(System.currentTimeMillis()) else it.copy(enabled = false) }
    }

    fun delete(id: Long) {
        clearSnooze(id)
        update { list -> list.filterNot { it.id == id } }
    }

    /** Takes back a deletion. */
    fun restore(alarm: MusicAlarm) = update { list -> list.filterNot { it.id == alarm.id } + alarm.restored(System.currentTimeMillis()) }

    private fun clearSnooze(id: Long) {
        if (storedSnooze()?.alarmId == id) Prefs.putString(MusicAlarms.PREF_SNOOZE_KEY, null)
    }

    fun cancelSnooze() = Prefs.putString(MusicAlarms.PREF_SNOOZE_KEY, null)

    /** Every ring of the next month, for a system that has to be asked for each wake-up. */
    private fun ringsToCome(): List<Long> {
        val now = System.currentTimeMillis()
        val list = stored()
        return generateSequence(MusicAlarms.next(list, null, now)?.at) { MusicAlarms.next(list, null, it)?.at }
            .takeWhile { it < now + 31L * 24 * 3_600_000 }.take(40).toList()
    }

    /** Lifts what keeps the computer from being woken. The system may ask the user something. */
    fun allowWaking() { scope.launch(Dispatchers.IO) { AlarmWakeTimer.allow(ringsToCome()) } }

    fun command(command: AlarmCommand) { commands?.trySend(command) }

    // --- waiting and ringing -----------------------------------------------------------------

    /** Runs for as long as the app does. */
    suspend fun run(player: PlayerViewModel) = coroutineScope {
        launch {
            combine(alarms, snooze, wakesComputerFlow) { list, put, wake ->
                if (wake) MusicAlarms.next(list, put, System.currentTimeMillis())?.at else null
            }.collectLatest { at -> withContext(Dispatchers.IO) { AlarmWakeTimer.schedule(at) } }
        }
        var ringJob: Job? = interrupted()?.let { trigger -> launch { ring(trigger, player) } }
        var warmedUp: Long? = null
        combine(alarms, snooze) { list, put -> list to put }.collectLatest { (list, put) ->
            var awake: KeepAwake? = null
            try {
                while (true) {
                    val now = System.currentTimeMillis()
                    val due = MusicAlarms.due(list, put, now)
                    if (due.isNotEmpty()) {
                        val (late, onTime) = due.partition { now - it.at > MusicAlarms.LATE_GRACE_MS }
                        settle(due)
                        late.forEach { notifyMissed(it.alarm, it.at, str("alarm_missed_off")) }
                        // Two alarms for the same minute are one awakening: the last one set for it rings.
                        onTime.lastOrNull()?.let { trigger ->
                            val previous = ringJob
                            ringJob = this@coroutineScope.launch {
                                previous?.let { it.cancel(); it.join() }
                                ring(trigger, player)
                            }
                        }
                        // Settling changed the list, which starts this over; nothing is due twice until then.
                        awaitCancellation()
                    }
                    val next = MusicAlarms.next(list, put, now) ?: awaitCancellation()
                    val left = next.at - now
                    if (left <= WARM_UP_MS && warmedUp != next.at) {
                        warmedUp = next.at
                        scope.launch { AlarmMusic.warmUp(next.alarm) }
                    }
                    if (left <= STAY_AWAKE_MS && awake == null) awake = KeepAwake()
                    delay(left.coerceIn(20L, POLL_MS))
                }
            } finally {
                awake?.close()
            }
        }
    }

    @Synchronized
    private fun settle(due: List<AlarmTrigger>) {
        if (due.any { it.isSnooze }) Prefs.putString(MusicAlarms.PREF_SNOOZE_KEY, null)
        val rang = due.filterNot { it.isSnooze }.associate { it.alarm.id to it.at }
        if (rang.isNotEmpty()) update { list -> list.map { alarm -> rang[alarm.id]?.let(alarm::afterRinging) ?: alarm } }
    }

    /** The alarm that was ringing when the app went down, moments ago. The built-in sound then: the music may be why. */
    private fun interrupted(): AlarmTrigger? {
        val guard = MusicAlarms.decodeSnooze(Prefs.getString(PREF_GUARD, null)) ?: return null
        Prefs.putString(PREF_GUARD, null)
        if (System.currentTimeMillis() - guard.at > MusicAlarms.LATE_GRACE_MS) return null
        val alarm = stored().firstOrNull { it.id == guard.alarmId } ?: return null
        return AlarmTrigger(alarm.copy(source = AlarmSource(AlarmSourceKind.CHIME)), guard.at, false)
    }

    private suspend fun guard(alarm: MusicAlarm) {
        while (true) {
            val now = System.currentTimeMillis()
            Prefs.putString(PREF_GUARD, MusicAlarms.encodeSnooze(AlarmSnooze(alarm.id, now)))
            // Starts the app again two minutes from now; while it runs, that does nothing.
            withContext(Dispatchers.IO) { AlarmWakeTimer.schedule(now + 2 * GUARD_EVERY_MS + AlarmWakeTimer.LEAD_MS) }
            delay(GUARD_EVERY_MS)
        }
    }

    private suspend fun ring(trigger: AlarmTrigger, player: PlayerViewModel) {
        val alarm = trigger.alarm
        val channel = AlarmRinger.commands()
        commands = channel
        _ringing.value = Ringing(alarm, trigger.at, bell = alarm.source.kind == AlarmSourceKind.CHIME)
        val deck = PlayerDeck(player)
        val awake = KeepAwake()
        val guarding = scope.launch { guard(alarm) }
        val loudness = scope.async(Dispatchers.IO) { AlarmLoudness.ensure() }
        var outcome: AlarmOutcome? = null
        try {
            MainWindowRaiser.raise()
            scope.launch {
                DesktopNotifications.show(
                    title = alarm.label.ifBlank { str("alarm_ringing") },
                    message = AlarmFormat.time(alarm.hour, alarm.minute),
                    onActivated = { MainWindowRaiser.raise() },
                )
            }
            outcome = AlarmRinger.ring(
                alarm = alarm,
                deck = deck,
                bell = DesktopAlarmBell(),
                commands = channel,
                onBell = { _ringing.value = _ringing.value?.copy(bell = true) },
                clock = { System.nanoTime() / 1_000_000 },
            )
        } finally {
            deck.release(keepPlaying = outcome == AlarmOutcome.KEPT_PLAYING)
            awake.close()
            withContext(NonCancellable) {
                guarding.cancelAndJoin()
                Prefs.putString(PREF_GUARD, null)
                withContext(Dispatchers.IO) {
                    // Music that goes on goes on as loud: silence is not what was asked for.
                    if (outcome != AlarmOutcome.KEPT_PLAYING) loudness.await()?.restore()
                    AlarmWakeTimer.schedule(if (wakesComputer) MusicAlarms.next(stored(), storedSnooze(), System.currentTimeMillis())?.at else null)
                }
            }
            commands = null
            _ringing.value = null
        }
        when (outcome) {
            AlarmOutcome.SNOOZED -> Prefs.putString(
                MusicAlarms.PREF_SNOOZE_KEY,
                MusicAlarms.encodeSnooze(AlarmSnooze(alarm.id, System.currentTimeMillis() + alarm.snoozeMinutes * 60_000L)),
            )
            AlarmOutcome.SILENCED -> notifyMissed(alarm, trigger.at, str("alarm_missed_unanswered", alarm.silenceMinutes))
            else -> Unit
        }
    }

    private fun notifyMissed(alarm: MusicAlarm, at: Long, why: String) {
        scope.launch {
            DesktopNotifications.show(
                title = str("alarm_missed_title"),
                message = listOf(AlarmFormat.dayAndTime(at), alarm.label).filter { it.isNotBlank() }.joinToString(" · ") + "\n" + why,
                onActivated = { PendingNavigation.go("alarms") },
            )
        }
    }

    private class PlayerDeck(private val player: PlayerViewModel) : AlarmDeck {
        private var music: AlarmMusic.Playable? = null
        private var started = false

        override suspend fun start(alarm: MusicAlarm): Boolean {
            music = AlarmMusic.resolve(alarm) ?: return false
            // On this computer, even if the music was last sent to another device.
            ConnectManager.activateLocalRenderer()
            player.beginAlarmPlayback()
            started = true
            replay()
            return true
        }

        override fun replay() {
            val music = music ?: return
            player.playPlaylist(music.tracks, 0, music.context, maintainPlayerState = true, respectShuffle = false)
        }

        override val state: AlarmDeck.State
            get() = when {
                player.playbackFailed -> AlarmDeck.State.FAILED
                // "Playing" is set before the first sound: only a position that moved proves there is one.
                player.isPlaying && player.currentPosition > 0 -> AlarmDeck.State.PLAYING
                player.isPlaying || player.isLoading -> AlarmDeck.State.LOADING
                player.duration > 0 && player.currentPosition >= player.duration - 1_500 -> AlarmDeck.State.ENDED
                else -> AlarmDeck.State.PAUSED
            }

        override fun setLevel(level: Float) { if (started) player.setAlarmLevel(level) }
        /** Also music that was already on when a chime rings, unless it plays on another device. */
        override fun pause() { if (started || ConnectManager.selectedDevice.value == null) player.pause() }

        fun release(keepPlaying: Boolean) {
            if (!started) return
            if (!keepPlaying) player.pause()
            player.endAlarmPlayback()
        }
    }
}
