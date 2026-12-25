import com.alananasss.kittytune.data.alarm.AlarmLoudness
import com.alananasss.kittytune.data.alarm.AlarmLoudness.Output
import com.alananasss.kittytune.data.alarm.AlarmWakeTimer
import java.time.LocalDateTime
import java.time.ZoneId
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/** The timers handed to each system. They are only written here, never installed. */
class AlarmWakeTimerTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val at = LocalDateTime.parse("2026-12-26T06:59:00").atZone(zone).toInstant().toEpochMilli()

    @Test
    fun systemdWakesAtTheInstant() {
        val timer = AlarmWakeTimer.systemdTimer(at, wake = true)
        assertContains(timer, "OnCalendar=@${at / 1000}\n")
        assertContains(timer, "WakeSystem=true\n")
        assertFalse("WakeSystem" in AlarmWakeTimer.systemdTimer(at, wake = false))
        assertContains(AlarmWakeTimer.systemdService("/opt/100% \$music/kittytune"), "ExecStart=\"/opt/100%% \$\$music/kittytune\" --alarm-wake")
    }

    @Test
    fun windowsTaskIsValidAndWakes() {
        val xml = AlarmWakeTimer.windowsTask("C:\\Users\\A & B\\KittyTune.exe", at, zone)
        val task = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(org.xml.sax.InputSource(xml.reader()))
        fun text(tag: String) = task.getElementsByTagName(tag).item(0).textContent
        assertEquals("2026-12-26T06:59:00", text("StartBoundary"))
        assertEquals("true", text("WakeToRun"))
        assertEquals("C:\\Users\\A & B\\KittyTune.exe", text("Command"))
    }

    @Test
    fun launchAgentOpensTheApp() {
        val plist = AlarmWakeTimer.launchAgent("/Applications/KittyTune.app/Contents/MacOS/KittyTune", at, zone)
        assertContains(plist, "<key>Hour</key><integer>6</integer>")
        assertContains(plist, "<key>Minute</key><integer>59</integer>")
        assertContains(plist, "<string>--alarm-wake</string>")
    }

    @Test
    fun systemdStartsTheAppOnTheUsersScreen() {
        val service = AlarmWakeTimer.systemdService("/usr/bin/kittytune", mapOf("WAYLAND_DISPLAY" to "wayland-1", "DISPLAY" to ":0"))
        assertContains(service, "Environment=\"WAYLAND_DISPLAY=wayland-1\"\nEnvironment=\"DISPLAY=:0\"\nExecStart=")
    }

    @Test
    fun aPowerPlanWithoutWakeTimersIsNoticed() {
        fun plan(plugged: Int, battery: Int) = """
            Subgroup GUID: 238c9fa8-0aad-41ed-83f4-97be242c8f20  (Veille)
                GUID du parametre : bd3b718a-0680-4d9d-8ab2-e1d2b4ac806d  (Autoriser les minuteurs de sortie de veille)
                  Index possible : 000
                Index actuel du parametre CA : 0x0000000$plugged
                Index actuel du parametre CC : 0x0000000$battery
        """
        assertTrue(AlarmWakeTimer.wakeTimersAllowed(plan(1, 1)))
        assertFalse(AlarmWakeTimer.wakeTimersAllowed(plan(0, 0)))
        assertFalse(AlarmWakeTimer.wakeTimersAllowed(plan(1, 0)))
        assertFalse(AlarmWakeTimer.wakeTimersAllowed(plan(2, 1)))
        // Not every computer has the setting: then nothing forbids it.
        assertTrue(AlarmWakeTimer.wakeTimersAllowed(""))
    }

    @Test
    fun macOnlyReplacesItsOwnWakeUps() {
        val script = AlarmWakeTimer.macPermission(old = listOf(at - 86_400_000), new = listOf(at, at + 86_400_000), zone)
        assertEquals(
            "do shell script \"/usr/bin/pmset schedule cancel wake '12/25/26 06:59:00' KittyTune; " +
                "/usr/bin/pmset schedule wake '12/26/26 06:59:00' KittyTune; " +
                "/usr/bin/pmset schedule wake '12/27/26 06:59:00' KittyTune\" with administrator privileges",
            script,
        )
    }

    @Test
    fun aMutedOrQuietComputerIsMadeAudible() {
        assertEquals(Output(0.4f, false), AlarmLoudness.audible(Output(0.1f, false)))
        assertEquals(Output(0.7f, false), AlarmLoudness.audible(Output(0.7f, true)))
        assertNull(AlarmLoudness.audible(Output(0.7f, false)))
        assertEquals(Output(0.45f, true), AlarmLoudness.parsePactl("Volume: front-left: 29491 /  45% / -20.81 dB,   front-right: 0 /  0% / -inf dB\n        balance -1.00", "Mute: yes\n"))
        assertEquals(Output(0.4f, false), AlarmLoudness.parseWpctl("Volume: 0.40\n"))
        assertEquals(Output(0.4f, true), AlarmLoudness.parseWpctl("Volume: 0.40 [MUTED]\n"))
        assertEquals(Output(0.5f, true), AlarmLoudness.parseMac("output volume:50, input volume:75, alert volume:100, output muted:true"))
        assertNull(AlarmLoudness.parseMac("output volume:missing value, input volume:75, alert volume:100, output muted:missing value"))
    }
}
