package com.alananasss.kittytune.data.alarm

import com.alananasss.kittytune.core.AppLocation
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.utils.Logger
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Asks the system to wake the computer, and to open KittyTune if it was closed, a little before the next alarm.
 * The alarm itself always rings from the app: a timer that starts it while it is already running changes nothing.
 *
 * systemd (user timer) on Linux and the Task Scheduler on Windows wake a sleeping computer by themselves, unless its
 * settings forbid it. macOS keeps that for administrators: a launch agent opens the app, and the wake-ups are given to
 * `pmset` once the user has allowed it. None of them helps a computer that is switched off, which would stop at its
 * login screen anyway. [state] tells the alarms page, since a computer that will not wake is worth knowing the night before.
 */
internal object AlarmWakeTimer {
    /** What the timers start the app with: no window until the alarm rings, and nothing at all if it is running. */
    const val ARGUMENT = "--alarm-wake"
    const val LEAD_MS = 60_000L
    private const val NAME = "kittytune-alarm"
    private const val WINDOWS_TASK = "KittyTune Alarm"

    private val os = System.getProperty("os.name").lowercase()
    private var scheduled: Long? = null

    enum class State {
        /** Nothing to wake for, or not known. */
        IDLE,
        READY,
        /** It would work if the user said so: [allow]. */
        NEEDS_PERMISSION,
        REFUSED,
    }

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state.asStateFlow()

    private var known = false

    /** Sets the only timer there is to [ringAt], or removes it. Blocking; does nothing in a development run. */
    @Synchronized
    fun schedule(ringAt: Long?) {
        val exe = AppLocation.executable ?: return
        val at = ringAt?.minus(LEAD_MS)?.takeIf { it > System.currentTimeMillis() + 5_000 }
        if (known && at == scheduled) return
        val result = runCatching {
            when {
                os.contains("win") -> windows(exe, at)
                os.contains("mac") -> mac(exe, at)
                else -> linux(exe, at)
            }
        }.onFailure { Logger.w("AlarmWakeTimer", "No wake-up timer: $it") }.getOrDefault(State.REFUSED)
        _state.value = if (at == null) State.IDLE else result
        known = true
        scheduled = at
    }

    /**
     * Lifts what [State.NEEDS_PERMISSION] stands for: wake timers switched off in the Windows power plan, or the
     * administrator's password macOS wants. [rings] are the times to come. Blocking, for as long as the user thinks.
     */
    fun allow(rings: List<Long>) {
        runCatching {
            if (os.contains("win")) {
                for (power in listOf("/setacvalueindex", "/setdcvalueindex")) run("powercfg", power, "SCHEME_CURRENT", "SUB_SLEEP", "RTCWAKE", "1")
                run("powercfg", "/setactive", "SCHEME_CURRENT")
            } else if (os.contains("mac")) {
                val wakes = rings.map { it - LEAD_MS }.filter { it > System.currentTimeMillis() }
                val allowed = run("osascript", "-e", macPermission(macWakes(), wakes), timeoutSeconds = 180)
                if (allowed) Prefs.putString(PREF_MAC_WAKES, wakes.joinToString(","))
            }
        }.onFailure { Logger.w("AlarmWakeTimer", "Not allowed: $it") }
        synchronized(this) { known = false }
        schedule(rings.minOrNull())
    }

    // --- Linux -------------------------------------------------------------------------------

    internal fun systemdTimer(at: Long, wake: Boolean) = """
        |[Unit]
        |Description=KittyTune alarm
        |
        |[Timer]
        |OnCalendar=@${at / 1000}
        |AccuracySec=1s
        |${if (wake) "WakeSystem=true\n" else ""}
        |[Install]
        |WantedBy=timers.target
        |""".trimMargin()

    // systemd reads %, $ and backslashes in a command: doubled or escaped, they are themselves.
    private fun quoted(text: String) = text.replace("\\", "\\\\").replace("\"", "\\\"").replace("%", "%%")

    /** [environment]: the session's screen, which not every desktop passes on to systemd. */
    internal fun systemdService(exe: String, environment: Map<String, String> = emptyMap()) = """
        |[Unit]
        |Description=KittyTune alarm
        |
        |[Service]
        |Type=exec
        |${environment.entries.joinToString("") { "Environment=\"${it.key}=${quoted(it.value)}\"\n" }}ExecStart="${quoted(exe).replace("$", "$$")}" $ARGUMENT
        |""".trimMargin()

    private fun linux(exe: File, at: Long?): State {
        val config = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() } ?: "${System.getProperty("user.home")}/.config"
        val folder = File(config, "systemd/user")
        val timer = File(folder, "$NAME.timer")
        val service = File(folder, "$NAME.service")
        if (at == null) {
            if (!timer.exists()) return State.IDLE
            run("systemctl", "--user", "disable", "--now", "$NAME.timer")
            timer.delete()
            service.delete()
            run("systemctl", "--user", "daemon-reload")
            return State.IDLE
        }
        folder.mkdirs()
        // An AppImage runs from a mount that is gone once it closes; the file itself is what can be started again.
        val command = System.getenv("APPIMAGE")?.takeIf { File(it).isFile } ?: exe.path
        service.writeText(systemdService(command, SESSION.mapNotNull { name -> System.getenv(name)?.takeIf { it.isNotBlank() }?.let { name to it } }.toMap()))
        // Waking the machine needs a right that older user managers do not have: a timer without it still opens the app.
        for (wake in listOf(true, false)) {
            timer.writeText(systemdTimer(at, wake))
            run("systemctl", "--user", "daemon-reload")
            run("systemctl", "--user", "enable", "$NAME.timer")
            if (run("systemctl", "--user", "restart", "$NAME.timer")) return if (wake) State.READY else State.REFUSED
        }
        return State.REFUSED
    }

    // --- Windows -----------------------------------------------------------------------------

    internal fun windowsTask(exe: String, at: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val start = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss").format(Instant.ofEpochMilli(at).atZone(zone))
        val command = exe.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        return """<?xml version="1.0" encoding="UTF-16"?>
            |<Task version="1.2" xmlns="http://schemas.microsoft.com/windows/2004/02/mit/task">
            |  <Triggers><TimeTrigger><StartBoundary>$start</StartBoundary><Enabled>true</Enabled></TimeTrigger></Triggers>
            |  <Principals><Principal id="Author"><LogonType>InteractiveToken</LogonType><RunLevel>LeastPrivilege</RunLevel></Principal></Principals>
            |  <Settings>
            |    <MultipleInstancesPolicy>IgnoreNew</MultipleInstancesPolicy>
            |    <DisallowStartIfOnBatteries>false</DisallowStartIfOnBatteries>
            |    <StopIfGoingOnBatteries>false</StopIfGoingOnBatteries>
            |    <StartWhenAvailable>true</StartWhenAvailable>
            |    <WakeToRun>true</WakeToRun>
            |    <ExecutionTimeLimit>PT0S</ExecutionTimeLimit>
            |    <Enabled>true</Enabled>
            |  </Settings>
            |  <Actions Context="Author"><Exec><Command>$command</Command><Arguments>$ARGUMENT</Arguments></Exec></Actions>
            |</Task>""".trimMargin()
    }

    /**
     * Whether the power plan lets timers wake the computer, from `powercfg /query`. The words are translated, the
     * two last values (plugged in, on battery) are not: 0 is never, 2 is only for Windows itself.
     */
    internal fun wakeTimersAllowed(query: String): Boolean {
        val values = Regex("0x([0-9a-fA-F]{8})").findAll(query).map { it.groupValues[1].toLong(16) }.toList().takeLast(2)
        return values.size < 2 || values.all { it == 1L }
    }

    private fun windows(exe: File, at: Long?): State {
        if (at == null) {
            run("schtasks", "/Delete", "/TN", WINDOWS_TASK, "/F")
            return State.IDLE
        }
        val file = File.createTempFile("kittytune-alarm", ".xml")
        try {
            file.writeText(windowsTask(exe.path, at), Charsets.UTF_16)
            if (!run("schtasks", "/Create", "/TN", WINDOWS_TASK, "/XML", file.path, "/F")) return State.REFUSED
        } finally {
            file.delete()
        }
        val plan = output("powercfg", "/query", "SCHEME_CURRENT", "SUB_SLEEP", "RTCWAKE").orEmpty()
        return if (wakeTimersAllowed(plan)) State.READY else State.NEEDS_PERMISSION
    }

    // --- macOS -------------------------------------------------------------------------------

    internal fun launchAgent(exe: String, at: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val time = Instant.ofEpochMilli(at).atZone(zone)
        val command = exe.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        return """<?xml version="1.0" encoding="UTF-8"?>
            |<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
            |<plist version="1.0"><dict>
            |  <key>Label</key><string>com.alananasss.$NAME</string>
            |  <key>ProgramArguments</key><array><string>$command</string><string>$ARGUMENT</string></array>
            |  <key>StartCalendarInterval</key><dict>
            |    <key>Month</key><integer>${time.monthValue}</integer>
            |    <key>Day</key><integer>${time.dayOfMonth}</integer>
            |    <key>Hour</key><integer>${time.hour}</integer>
            |    <key>Minute</key><integer>${time.minute}</integer>
            |  </dict>
            |</dict></plist>
            |""".trimMargin()
    }

    private fun macWakes(): List<Long> =
        Prefs.getString(PREF_MAC_WAKES, null).orEmpty().split(',').mapNotNull { it.toLongOrNull() }.filter { it > System.currentTimeMillis() }

    /** Replaces the wake-ups given to `pmset` earlier, and only ours: other apps have theirs in the same list. */
    internal fun macPermission(old: List<Long>, new: List<Long>, zone: ZoneId = ZoneId.systemDefault()): String {
        val format = DateTimeFormatter.ofPattern("MM/dd/yy HH:mm:ss", java.util.Locale.ROOT)
        fun event(at: Long) = "wake '${format.format(Instant.ofEpochMilli(at).atZone(zone))}' KittyTune"
        val commands = old.map { "/usr/bin/pmset schedule cancel ${event(it)}" } + new.map { "/usr/bin/pmset schedule ${event(it)}" }
        return "do shell script \"${commands.joinToString("; ").ifEmpty { "true" }}\" with administrator privileges"
    }

    private fun mac(exe: File, at: Long?): State {
        val agent = File(System.getProperty("user.home"), "Library/LaunchAgents/com.alananasss.$NAME.plist")
        if (agent.exists()) run("launchctl", "unload", agent.path)
        if (at == null) {
            agent.delete()
            return State.IDLE
        }
        agent.parentFile.mkdirs()
        agent.writeText(launchAgent(exe.path, at))
        if (!run("launchctl", "load", agent.path)) return State.REFUSED
        return if (at in macWakes()) State.READY else State.NEEDS_PERMISSION
    }

    private const val PREF_MAC_WAKES = "music_alarm_mac_wakes"
    private val SESSION = listOf("DISPLAY", "WAYLAND_DISPLAY", "XAUTHORITY", "XDG_CURRENT_DESKTOP", "XDG_SESSION_TYPE", "HYPRLAND_INSTANCE_SIGNATURE")

    private fun output(vararg command: String): String? = runCatching {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        process.inputStream.bufferedReader().readText().also { process.waitFor(10, TimeUnit.SECONDS) }
    }.getOrNull()

    private fun run(vararg command: String, timeoutSeconds: Long = 10): Boolean {
        val process = ProcessBuilder(*command)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start()
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return false
        }
        return process.exitValue() == 0
    }
}
