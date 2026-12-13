import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.main.DiscordBarButton
import com.alananasss.kittytune.ui.player.automix.AutomixIcon
import kotlinx.serialization.json.JsonElement
import org.jetbrains.skia.EncodedImageFormat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlayerBarButtonsTest {

    private val prefs = PlayerPreferences()
    private lateinit var previousPrefs: Map<String, JsonElement>

    @Before
    fun setUp() {
        previousPrefs = Prefs.snapshot()
        Prefs.remove("has_completed_setup")
        Prefs.remove("player_bar_buttons")
        Prefs.remove("player_bar_devices_migrated")
        Prefs.remove("player_bar_pet_migrated")
        Prefs.remove("player_bar_together_migrated")
        Prefs.remove("player_bar_together_reactions_migrated")
        Prefs.remove("player_bar_automix_migrated")
        Prefs.remove("now_playing_tabs_hidden")
        Prefs.remove("panel_tab_devices_default_hidden_migrated")
    }

    @After
    fun restorePrefs() = Prefs.restore(previousPrefs)

    @Test
    fun testDevicesConstant() {
        assertEquals("devices", PlayerPreferences.PLAYER_BAR_BUTTON_DEVICES)
    }

    @Test
    fun testNewUserDefaultButtonsAreCuratedSet() {
        val expected = setOf(
            PlayerPreferences.PLAYER_BAR_BUTTON_LIKE,
            PlayerPreferences.PLAYER_BAR_BUTTON_SHUFFLE,
            PlayerPreferences.PLAYER_BAR_BUTTON_REPEAT,
            PlayerPreferences.PLAYER_BAR_BUTTON_LYRICS,
            PlayerPreferences.PLAYER_BAR_BUTTON_PANEL,
            PlayerPreferences.PLAYER_BAR_BUTTON_TOGETHER,
            PlayerPreferences.PLAYER_BAR_BUTTON_TOGETHER_REACTIONS,
            PlayerPreferences.PLAYER_BAR_BUTTON_DISCORD,
        )
        assertEquals(expected, PlayerPreferences.PLAYER_BAR_BUTTONS_DEFAULT)
        assertEquals(expected, prefs.getPlayerBarButtons())
        assertFalse(PlayerPreferences.PLAYER_BAR_BUTTONS_DEFAULT.contains(PlayerPreferences.PLAYER_BAR_BUTTON_DEVICES))
        assertFalse(PlayerPreferences.PLAYER_BAR_BUTTONS_DEFAULT.contains(PlayerPreferences.PLAYER_BAR_BUTTON_QUEUE))
        assertFalse(PlayerPreferences.PLAYER_BAR_BUTTONS_DEFAULT.contains(PlayerPreferences.PLAYER_BAR_BUTTON_MINIPLAYER))
        assertFalse(PlayerPreferences.PLAYER_BAR_BUTTONS_DEFAULT.contains(PlayerPreferences.PLAYER_BAR_BUTTON_PET))
        assertFalse(PlayerPreferences.PLAYER_BAR_BUTTONS_DEFAULT.contains(PlayerPreferences.PLAYER_BAR_BUTTON_AUTOMIX))
        assertFalse(PlayerPreferences.PLAYER_BAR_BUTTONS_DEFAULT.contains(PlayerPreferences.PLAYER_BAR_BUTTON_PRIVATE_SESSION))
    }

    @Test
    fun testExistingUnmodifiedUserKeepsAllLegacyButtons() {
        prefs.setHasCompletedSetup(true)

        val buttons = prefs.getPlayerBarButtons()
        assertEquals(PlayerPreferences.LEGACY_PLAYER_BAR_BUTTONS_DEFAULT, buttons)
        assertTrue(buttons.contains(PlayerPreferences.PLAYER_BAR_BUTTON_QUEUE))
        assertTrue(buttons.contains(PlayerPreferences.PLAYER_BAR_BUTTON_DEVICES))
        assertTrue(buttons.contains(PlayerPreferences.PLAYER_BAR_BUTTON_MINIPLAYER))
        assertTrue(buttons.contains(PlayerPreferences.PLAYER_BAR_BUTTON_PET))
        assertTrue(buttons.contains(PlayerPreferences.PLAYER_BAR_BUTTON_AUTOMIX))
        assertTrue(buttons.contains(PlayerPreferences.PLAYER_BAR_BUTTON_LYRICS))
        assertTrue(buttons.contains(PlayerPreferences.PLAYER_BAR_BUTTON_PANEL))
        assertTrue(buttons.contains(PlayerPreferences.PLAYER_BAR_BUTTON_TOGETHER))
    }

    @Test
    fun testLegacyMigrationAddsDevicesAndAutomix() {
        // User had older preferences without "devices" or "automix"
        Prefs.putString("player_bar_buttons", "like,panel,queue,lyrics,miniplayer,shuffle,repeat")
        Prefs.remove("player_bar_devices_migrated")
        Prefs.remove("player_bar_automix_migrated")

        val buttons = prefs.getPlayerBarButtons()
        assertTrue(
            "Migration should include devices for legacy users",
            buttons.contains(PlayerPreferences.PLAYER_BAR_BUTTON_DEVICES)
        )
        assertTrue(
            "Migration should keep automix for existing users",
            buttons.contains(PlayerPreferences.PLAYER_BAR_BUTTON_AUTOMIX)
        )
        assertTrue(buttons.contains(PlayerPreferences.PLAYER_BAR_BUTTON_LIKE))
        assertTrue(buttons.contains(PlayerPreferences.PLAYER_BAR_BUTTON_QUEUE))
    }

    @Test
    fun testPreDesignProfileGetsNewButtonsOnce() {
        Prefs.putString("player_bar_buttons", "like,queue")

        assertEquals(
            PlayerPreferences.LEGACY_PLAYER_BAR_BUTTONS_DEFAULT - PlayerPreferences.PLAYER_BAR_BUTTON_PANEL,
            prefs.getPlayerBarButtons(),
        )

        prefs.setPlayerBarButtons(emptySet())
        assertEquals(emptySet<String>(), prefs.getPlayerBarButtons())
    }

    @Test
    fun testShuffleAndRepeatVisibilityAreIndependent() {
        val shuffle = PlayerPreferences.PLAYER_BAR_BUTTON_SHUFFLE
        val repeat = PlayerPreferences.PLAYER_BAR_BUTTON_REPEAT
        val pet = PlayerPreferences.PLAYER_BAR_BUTTON_PET

        for (transportButtons in listOf(setOf(repeat), emptySet(), setOf(shuffle), setOf(shuffle, repeat))) {
            val visible = transportButtons + pet
            prefs.setPlayerBarButtons(visible)
            assertEquals(visible, prefs.getPlayerBarButtons())
        }
    }

    @Test
    fun testPetMigrationPreservesHiddenPlayerDesignButtons() {
        Prefs.putString("player_bar_buttons", "")
        Prefs.putBoolean("player_bar_devices_migrated", true)
        Prefs.putBoolean("player_bar_together_migrated", true)
        Prefs.putBoolean("player_bar_together_reactions_migrated", true)
        Prefs.putBoolean("player_bar_automix_migrated", true)

        assertEquals(setOf(PlayerPreferences.PLAYER_BAR_BUTTON_PET), prefs.getPlayerBarButtons())
    }

    @Test
    fun testAutomixMigrationPreservesHiddenButtonsAndDoesNotResurrect() {
        Prefs.putString("player_bar_buttons", PlayerPreferences.PLAYER_BAR_BUTTON_LYRICS)
        Prefs.putBoolean("player_bar_devices_migrated", true)
        Prefs.putBoolean("player_bar_pet_migrated", true)
        Prefs.putBoolean("player_bar_together_migrated", true)
        Prefs.putBoolean("player_bar_together_reactions_migrated", true)

        assertEquals(
            setOf(PlayerPreferences.PLAYER_BAR_BUTTON_LYRICS, PlayerPreferences.PLAYER_BAR_BUTTON_AUTOMIX),
            prefs.getPlayerBarButtons(),
        )

        prefs.setPlayerBarButtons(setOf(PlayerPreferences.PLAYER_BAR_BUTTON_LYRICS))
        assertEquals(setOf(PlayerPreferences.PLAYER_BAR_BUTTON_LYRICS), prefs.getPlayerBarButtons())
    }

    @Test
    fun testCompletedSetupAfterFreshSeedKeepsNewUserDefaults() {
        assertFalse(prefs.hasStoredPlayerBarButtons())
        prefs.setPlayerBarButtons(PlayerPreferences.PLAYER_BAR_BUTTONS_DEFAULT)
        prefs.setHasCompletedSetup(true)

        assertEquals(PlayerPreferences.PLAYER_BAR_BUTTONS_DEFAULT, prefs.getPlayerBarButtons())
    }

    @Test
    fun testAutomixIconBuildsWithoutComposition() {
        assertEquals("Automix", AutomixIcon.name)
        assertTrue(AutomixIcon.root.size == 1)
    }

    @Test
    fun testExplicitlyDisabledDevicesDoesNotResurrect() {
        // User explicitly toggles off devices in settings
        val customized = setOf(
            PlayerPreferences.PLAYER_BAR_BUTTON_LIKE,
            PlayerPreferences.PLAYER_BAR_BUTTON_QUEUE,
        )
        prefs.setPlayerBarButtons(customized)

        val retrieved = prefs.getPlayerBarButtons()
        assertFalse(
            "Disabled devices button should remain disabled",
            retrieved.contains(PlayerPreferences.PLAYER_BAR_BUTTON_DEVICES)
        )
        assertTrue(retrieved.contains(PlayerPreferences.PLAYER_BAR_BUTTON_LIKE))
        assertTrue(retrieved.contains(PlayerPreferences.PLAYER_BAR_BUTTON_QUEUE))
    }

    @Test
    fun testPanelTabDevicesConstantAndHiding() {
        assertEquals("devices", PlayerPreferences.PANEL_TAB_DEVICES)
        val initialHidden = prefs.getHiddenPanelTabs()
        assertTrue(
            "Devices right-panel tab should be disabled by default",
            initialHidden.contains(PlayerPreferences.PANEL_TAB_DEVICES),
        )

        prefs.setHiddenPanelTabs(initialHidden - PlayerPreferences.PANEL_TAB_DEVICES)
        assertFalse(prefs.getHiddenPanelTabs().contains(PlayerPreferences.PANEL_TAB_DEVICES))

        prefs.setHiddenPanelTabs(prefs.getHiddenPanelTabs() + PlayerPreferences.PANEL_TAB_DEVICES)
        assertTrue(prefs.getHiddenPanelTabs().contains(PlayerPreferences.PANEL_TAB_DEVICES))
    }

    @Test
    fun testDiscordButtonConstantAndDefaultOnForNewUsers() {
        assertEquals("discord", PlayerPreferences.PLAYER_BAR_BUTTON_DISCORD)
        assertTrue(prefs.getPlayerBarButtons().contains(PlayerPreferences.PLAYER_BAR_BUTTON_DISCORD))

        prefs.setPlayerBarButtons(prefs.getPlayerBarButtons() - PlayerPreferences.PLAYER_BAR_BUTTON_DISCORD)
        assertFalse(prefs.getPlayerBarButtons().contains(PlayerPreferences.PLAYER_BAR_BUTTON_DISCORD))

        prefs.setPlayerBarButtons(prefs.getPlayerBarButtons() + PlayerPreferences.PLAYER_BAR_BUTTON_DISCORD)
        assertTrue(prefs.getPlayerBarButtons().contains(PlayerPreferences.PLAYER_BAR_BUTTON_DISCORD))
    }

    @Test
    fun testDiscordBarButtonClickTogglesRichPresenceInOneClick() {
        val prevLang = Strings.appLanguage
        Strings.appLanguage = "en"
        try {
            prefs.setDiscordRpcEnabled(true)
            val scene = ImageComposeScene(width = 64, height = 64, density = Density(1f)) {
                DiscordBarButton()
            }
            try {
                scene.render(0L).close()
                assertTrue(prefs.getDiscordRpcEnabled())

                scene.sendPointerEvent(PointerEventType.Press, Offset(32f, 32f))
                scene.sendPointerEvent(PointerEventType.Release, Offset(32f, 32f))
                val offBytes = scene.render(16_000_000L).use {
                    it.encodeToData(EncodedImageFormat.PNG)!!.use { d -> d.bytes.toList() }
                }
                assertFalse(
                    "Clicking the Discord bar button once should disable Discord Rich Presence",
                    prefs.getDiscordRpcEnabled(),
                )

                scene.sendPointerEvent(PointerEventType.Press, Offset(32f, 32f))
                scene.sendPointerEvent(PointerEventType.Release, Offset(32f, 32f))
                val onBytes = scene.render(32_000_000L).use {
                    it.encodeToData(EncodedImageFormat.PNG)!!.use { d -> d.bytes.toList() }
                }
                assertTrue(
                    "Clicking the Discord bar button again should re-enable Discord Rich Presence",
                    prefs.getDiscordRpcEnabled(),
                )
                assertFalse(
                    "Enabled and disabled Discord bar button states must render differently",
                    offBytes == onBytes,
                )
            } finally {
                scene.close()
            }
        } finally {
            Strings.appLanguage = prevLang
        }
    }
}
