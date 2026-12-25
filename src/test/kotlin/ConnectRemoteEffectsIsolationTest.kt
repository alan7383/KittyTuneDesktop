import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectRemoteEffectsIsolationTest {
    private val player = File("src/main/kotlin/com/alananasss/kittytune/ui/player/PlayerViewModel.kt").readText()

    @Test
    fun remotePlaybackObservationDoesNotChangeLocalEffectsOrPreset() {
        val observer = player.substringAfter("private fun observeConnectPlayer()")
            .substringBefore("val learnedFullDuration")
        assertFalse("Remote state is for display, not for the local audio engine",
            observer.contains("effectsState =") || observer.contains("clearModifiedAudioFxPreset()"))
    }

    @Test
    fun aSpeedCommandForTheRemoteRendererMustReturnBeforeLocalEdits() {
        val customSpeed = player.substringAfter("fun setCustomSpeed(speed: Float)")
            .substringBefore("fun snapRatio")
        assertTrue("A routed command should not change the Desktop preset",
            Regex("""if\s*\(sendSpeed\(speed\)\)\s*return""").containsMatchIn(customSpeed))
    }
}
