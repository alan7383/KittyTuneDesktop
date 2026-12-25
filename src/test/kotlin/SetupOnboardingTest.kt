import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.ImageComposeScene
import com.alananasss.kittytune.AppState
import com.alananasss.kittytune.core.DesktopBackDispatcher
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.*
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.initialAppState
import com.alananasss.kittytune.ui.login.SoundCloudLoginStatus
import com.alananasss.kittytune.ui.pet.PetWindowState
import com.alananasss.kittytune.ui.setup.SetupScreen
import com.alananasss.kittytune.ui.setup.SetupStep
import com.alananasss.kittytune.ui.theme.KittyTuneTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeFalse
import org.junit.Test
import kotlin.test.*

class SetupOnboardingTest {
    /** The saved settings, without the counter that telemetry moves on its own in the background. */
    private fun choices() = Prefs.flow.value - "sc_telemetry_sent"

    /** Runs [test] in French on Ocean, and puts every setting back afterwards. */
    private fun withSettings(test: suspend (PlayerPreferences) -> Unit): Unit = runBlocking(Dispatchers.Main) {
        val saved = Prefs.flow.value
        val language = Strings.appLanguage
        val wasGuest = TokenManager.isGuestMode()
        val known = TokenManager.accounts.value.map { it.id }
        try {
            val prefs = PlayerPreferences()
            prefs.setAppLanguage(AppLanguage.FRENCH)
            prefs.setThemeMode(AppThemeMode.DARK)
            prefs.setKeyColor(0xFF1565C0.toInt())
            prefs.setColorStyle("TonalSpot")
            test(prefs)
        } finally {
            Prefs.restore(saved)
            Strings.appLanguage = language
            // The logins played here must not stay behind for the tests that need a computer without accounts.
            TokenManager.accounts.value.filter { it.id !in known }.forEach { TokenManager.forgetAccount(it.id) }
            TokenManager.setGuestMode(wasGuest)
        }
    }

    private fun setup(
        step: SetupStep = SetupStep.HELLO, width: Int = 1280, height: Int = 900,
        onComplete: () -> Unit = { error("Must remain in setup") }, onCancel: (() -> Unit)? = null,
        login: (@androidx.compose.runtime.Composable (() -> Unit, () -> Unit) -> Unit)? = null,
        profile: suspend () -> User = { User(1, "Compte", null) },
        test: SceneDriver.() -> Unit,
    ) {
        val scene = ImageComposeScene(width = width, height = height, coroutineContext = Dispatchers.Main.immediate) {
            KittyTuneTheme {
                SetupScreen(onComplete, onCancel, step.ordinal, login ?: { _, _ -> }, profile)
            }
        }
        try { SceneDriver(scene).apply { settle() }.test() } finally { scene.close() }
    }

    @Test fun `first launch opens setup and later sign outs only ask for an account`() {
        assertEquals(AppState.SETUP, initialAppState(false, false))
        assertEquals(AppState.SETUP, initialAppState(false, true))
        assertEquals(AppState.ACCOUNT, initialAppState(true, false))
        assertEquals(AppState.MAIN, initialAppState(true, true))
    }

    @Test fun `all pages render in desktop and compact layouts without changing preferences`() = withSettings {
        val before = choices()
        for ((width, height) in listOf(1920 to 1080, 1280 to 900, 1280 to 720, 760 to 600)) {
            for (step in SetupStep.entries) setup(step, width, height) { save("setup-${step.ordinal}-$width-$height") }
        }
        assertEquals(before, choices(), "Visiting any step must not write defaults or install extras")
    }

    @Test fun `all pages render in light and in black`() = withSettings { prefs ->
        prefs.setThemeMode(AppThemeMode.LIGHT)
        for (step in SetupStep.entries) setup(step) { save("setup-${step.ordinal}-light") }
        prefs.setThemeMode(AppThemeMode.DARK)
        prefs.setPureBlack(true)
        for (step in SetupStep.entries) setup(step) { save("setup-${step.ordinal}-amoled") }
    }

    @Test fun `the pages render in the themes whose accents are close to their containers`() = withSettings { prefs ->
        prefs.setPureBlack(true)
        for ((style, seed) in listOf("Vibrant" to 0xFF2962FF, "Fidelity" to 0xFF8080FF, "Expressive" to 0xFFD81B60)) {
            prefs.setKeyColor(seed.toInt())
            prefs.setColorStyle(style)
            for (step in listOf(SetupStep.ACCOUNT, SetupStep.SOUND, SetupStep.DISCORD, SetupStep.LIBRARY)) setup(step) { save("setup-close-$style-${step.ordinal}") }
        }
    }

    @Test fun `the staged pages render in the languages with the longest words`() = withSettings { prefs ->
        for (language in listOf(AppLanguage.GERMAN, AppLanguage.RUSSIAN)) {
            prefs.setAppLanguage(language)
            Strings.appLanguage = language.code
            for (step in listOf(SetupStep.LOOK, SetupStep.ACCOUNT, SetupStep.SOUND, SetupStep.DESKTOP, SetupStep.LIBRARY, SetupStep.DISCORD, SetupStep.PROTECTED, SetupStep.FINISH)) {
                setup(step, 760, 600) { save("setup-${step.ordinal}-long-${language.code}") }
            }
        }
    }

    @Test fun `styles, palettes and brightness can be picked in narrow and wide windows`() = withSettings { prefs ->
        for (width in listOf(1280, 620)) {
            prefs.setThemeMode(AppThemeMode.DARK)
            prefs.setKeyColor(0xFF7E57C2.toInt())
            prefs.setTrackDynamicTheme(true)
            setup(SetupStep.LOOK, width) {
                for ((name, style) in listOf("Fruit Salad" to "FruitSalad", "Content" to "Content")) {
                    val swatch = checkNotNull(described(name)) { "$name is missing at width $width" }
                    assertTrue(swatch.boundsInRoot.right <= width, "$name must fit at width $width")
                    click(swatch)
                    assertEquals(style, prefs.getColorStyle())
                    assertFalse(prefs.getTrackDynamicTheme(), "A style picked here must not stay hidden under the cover's colours")
                }
                val palette = com.alananasss.kittytune.data.theme.ThemePalettes.all.first { it.has(true) }
                click(checkNotNull(described(palette.name)))
                assertEquals(palette.id, prefs.getThemePalette())
                click(checkNotNull(described("Neutral")))
                assertNull(prefs.getThemePalette(), "A style must take over from the palette")
                click(checkNotNull(described(Strings.get("theme_light"))))
                assertEquals(AppThemeMode.LIGHT, prefs.getThemeMode())
            }
        }
    }

    @Test fun `every staged choice is saved, and can be taken back`() = withSettings { prefs ->
        val cat = PetWindowState.visible
        try {
            for ((width, height) in listOf(1280 to 900, 760 to 600)) {
                fun SceneDriver.flips(vararg choices: Pair<String, () -> Boolean>) = choices.forEach { (tag, read) ->
                    val before = read()
                    click(tag)
                    assertEquals(!before, read(), tag)
                    click(tag)
                    assertEquals(before, read(), tag)
                }
                prefs.setMiniPlayerEnabled(true)
                if (!PetWindowState.visible) PetWindowState.show(true)
                prefs.setStopOnTaskClear(false)
                prefs.setCrossfadeEnabled(false)
                setup(SetupStep.DESKTOP, width, height) {
                    settle(140)
                    save("setup-desk-on-$width")
                    flips("deskBackground" to { !prefs.getStopOnTaskClear() }, "deskMini" to prefs::getMiniPlayerEnabled, "deskCat" to { PetWindowState.visible })
                    listOf("deskBackground", "deskMini", "deskCat").forEach(::click)
                    save("setup-desk-off-$width")
                }
                setup(SetupStep.SOUND, width, height) {
                    for ((tag, wanted) in listOf("mixFade" to true, "mixCut" to false)) {
                        click(tag)
                        assertEquals(wanted, prefs.getCrossfadeEnabled(), tag)
                        settle(40)
                        save("setup-sound-$tag-$width")
                    }
                    flips("soundLevel" to { prefs.getLastEffects().isNormalizationEnabled }, "soundEndless" to prefs::getAutoplayEnabled)
                    click("soundLevel")
                    click("soundEndless")
                    save("setup-sound-flipped-$width")
                    click("soundLevel")
                    click("soundEndless")
                }
                setup(SetupStep.LOOK, width, height) {
                    flips("lookCover" to prefs::getTrackDynamicTheme)
                }
                setup(SetupStep.DISCORD, width, height) {
                    click("discordQuiet")
                    assertFalse(prefs.getDiscordRpcEnabled())
                    save("setup-discord-quiet-$width")
                    click("discordShare")
                    assertTrue(prefs.getDiscordRpcEnabled())
                    save("setup-discord-share-$width")
                }
            }
        } finally { if (PetWindowState.visible != cat) PetWindowState.show(cat) }
    }

    @Test fun `the transfer is offered to an account and opens where it is asked for`() = withSettings {
        assumeFalse(TokenManager.hasAccessToken())
        TokenManager.setGuestMode(true)
        setup(SetupStep.LIBRARY) { assertNull(tagged("libraryImport"), "A guest has nowhere to move songs to") }
        for ((width, height) in listOf(1280 to 900, 1280 to 720, 580 to 760)) {
            TokenManager.setGuestMode(true)
            var success = {}
            setup(SetupStep.ACCOUNT, width, height, login = { onSuccess, _ -> success = onSuccess }) {
                click("setupSoundCloud")
                success()
                settle()
                while (tagged("libraryAdd") == null) click("setupNext")
                save("setup-library-account-$width-$height")
                click("libraryImport")
                assertNotNull(tagged("setupImport"), "A click opens the transfer at once")
                save("setup-library-import-$width-$height")
                assertTrue(DesktopBackDispatcher.onBack())
                settle(90)
                assertNull(tagged("setupImport"))
                assertNotNull(tagged("libraryImport"), "Closing it comes back to the page it was opened from")
            }
        }
    }

    @Test fun `folders already added can be hidden and removed`() = withSettings { prefs ->
        val folders = listOf("/home/kitty/Musique/Vinyles", "/home/kitty/Téléchargements/Concerts", "/mnt/disque/Albums")
        for (width in listOf(1280, 580)) {
            folders.forEach(prefs::addLocalMediaUri)
            prefs.setLocalMediaEnabled(true)
            setup(SetupStep.LIBRARY, width, 720) {
                save("setup-library-folders-$width")
                click("libraryShow")
                assertFalse(prefs.getLocalMediaEnabled())
                repeat(folders.size) { click("libraryRemove-0") }
                assertTrue(prefs.getLocalMediaUris().isEmpty())
                assertNull(tagged("libraryShow"), "Without a folder there is nothing to show or hide")
            }
        }
    }

    @Test fun `the staged pages answer to the pointer`() = withSettings {
        for ((step, tag) in listOf(SetupStep.LIBRARY to "libraryAdd", SetupStep.PROTECTED to "setupProtected", SetupStep.LANGUAGE to "language-hu")) {
            setup(step) {
                val still = png()
                hover(tag)
                assertFalse(still.contentEquals(png()), "$step")
                save("setup-hover-${step.ordinal}")
            }
        }
        assumeFalse(TokenManager.hasAccessToken())
        setup(SetupStep.ACCOUNT) { hover("setupGuest"); save("setup-hover-3") }
    }

    @Test fun `the entrances and the journey between two pages can be watched`() = withSettings {
        val scene = ImageComposeScene(1280, 900, coroutineContext = Dispatchers.Main.immediate) {
            KittyTuneTheme { SetupScreen({}, null, SetupStep.HELLO.ordinal, { _, _ -> }, { User(1, "Compte", null) }) }
        }
        try {
            val driver = SceneDriver(scene)
            repeat(4) { driver.play(10); driver.save("motion-hello-$it") }
            driver.settle()
            val from = driver.png()
            driver.press("setupNext")
            repeat(4) { driver.play(7); driver.save("motion-step-$it") }
            assertFalse(from.contentEquals(driver.png()))
        } finally { scene.close() }
        val end = ImageComposeScene(1280, 900, coroutineContext = Dispatchers.Main.immediate) {
            KittyTuneTheme { SetupScreen({}, null, SetupStep.FINISH.ordinal, { _, _ -> }, { User(1, "Compte", null) }) }
        }
        try { SceneDriver(end).run { repeat(4) { play(18); save("motion-finish-$it") } } } finally { end.close() }
    }

    @Test fun `changing language updates the visible setup without reopening it`() = withSettings { prefs ->
        prefs.setAppLanguage(AppLanguage.ENGLISH)
        setup(SetupStep.LANGUAGE) {
            var previous = png()
            for (language in AppLanguage.entries - AppLanguage.SYSTEM - AppLanguage.ENGLISH) {
                click("language-${language.code}")
                assertEquals(language.code, Strings.resolvedLanguage)
                assertEquals(language, prefs.getAppLanguage())
                save("setup-language-${language.code}")
                val now = png()
                assertFalse(previous.contentEquals(now), "Setup must update to ${language.code}")
                previous = now
            }
        }
    }

    @Test fun `guest selection moves on inside setup and preserves previous choices`() = withSettings { prefs ->
        assumeFalse(TokenManager.hasAccessToken())
        TokenManager.setGuestMode(false)
        prefs.setHasCompletedSetup(true)
        val before = choices()
        setup {
            repeat(3) { click("setupNext") }
            assertNotNull(tagged("setupGuest"), "Hello, the language and the look lead to the account")
            click("setupNext")
            assertNotNull(tagged("setupGuest"), "Nobody gets past the account without choosing")
            click("setupGuest")
            assertNull(tagged("setupGuest"))
            assertTrue(TokenManager.isGuestMode())
            assertEquals(before, choices())
        }
    }

    @Test fun `SoundCloud browser wait stays inside setup and cancellation returns to account choices`() = withSettings {
        assumeFalse(TokenManager.hasAccessToken())
        var active = false
        var opened = 0
        var cancelLogin = {}
        setup(SetupStep.ACCOUNT, login = { _, cancel ->
            cancelLogin = cancel
            DisposableEffect(Unit) { active = true; opened++; onDispose { active = false } }
            SoundCloudLoginStatus(null, false, true, {}, {}, cancel)
        }) {
            click("setupSoundCloud")
            assertTrue(active)
            save("setup-soundcloud-wait")
            cancelLogin()
            settle()
            assertFalse(active, "Cancelling must restore the account choices")
            click("setupSoundCloud")
            assertTrue(active)
            click("setupBack")
            assertFalse(active, "Back must cancel login without navigating away from Account")
            assertNotNull(tagged("setupSoundCloud"))
            assertEquals(2, opened)
        }
    }

    @Test fun `successful login confirms profile and permits switching before continuing setup`() = withSettings { prefs ->
        assumeFalse(TokenManager.hasAccessToken())
        TokenManager.setGuestMode(false)
        prefs.setHasCompletedSetup(true)
        var logoutEvents = 0
        val observer = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        observer.launch { TokenManager.logoutFlow.collect { logoutEvents++ } }
        var profiles = 0
        var opened = 0
        var success = {}
        var cancel = {}
        try {
            setup(SetupStep.ACCOUNT, profile = { profiles++; User(profiles.toLong(), "Compte $profiles", null) }, login = { onSuccess, onCancel ->
                success = onSuccess
                cancel = onCancel
                DisposableEffect(Unit) { opened++; onDispose {} }
            }) {
                click("setupSoundCloud")
                success()
                settle()
                assertEquals(1, profiles, "The connected user's profile must be loaded")
                save("setup-account-confirmation")
                click("setupSwitch")
                assertEquals(2, opened, "The confirmation must offer another login")
                cancel()
                settle()
                assertNotNull(tagged("setupSwitch"), "Cancelling must restore the account confirmation")
                click("setupSwitch")
                val before = profiles
                success()
                settle()
                assertEquals(before + 1, profiles, "Another successful login must reload the profile")
                click("setupLeave")
                assertTrue(TokenManager.isGuestMode())
                assertFalse(TokenManager.hasAccessToken())
                assertEquals(0, logoutEvents, "Guest selection must not redirect the router out of setup")
                assertNotNull(tagged("setupGuest"), "Leaving the account must remain in the account step")
                click("setupNext")
                assertNull(tagged("setupGuest"), "Continue must advance one setup step, not exit")
            }
        } finally { observer.cancel() }
    }

    @Test fun `closing a replay preserves completion and previous choices`() = withSettings { prefs ->
        prefs.setHasCompletedSetup(true)
        val before = choices()
        var cancelled = 0
        setup(onCancel = { cancelled++ }) {
            assertNull(tagged("setupRestore"), "A replay must not offer to overwrite everything with a backup")
            click("setupClose")
            assertEquals(1, cancelled)
            assertEquals(before, choices())
        }
    }

    @Test fun `finishing saves completion and skips extras without installing them`() = withSettings { prefs ->
        val playerBarSeedKeys = setOf(
            "player_bar_buttons",
            "player_bar_devices_migrated",
            "player_bar_pet_migrated",
            "player_bar_together_migrated",
            "player_bar_together_reactions_migrated",
            "player_bar_automix_migrated",
        )
        prefs.setHasCompletedSetup(false)
        playerBarSeedKeys.forEach(Prefs::remove)
        if (!TokenManager.hasAccessToken()) TokenManager.setGuestMode(true)
        var completed = 0
        val before = choices()
        setup(onComplete = { completed++ }) {
            assertNotNull(tagged("setupRestore"))
            for (step in SetupStep.entries) {
                assertEquals(0, completed)
                assertEquals(step.canSkip, tagged("setupSkip") != null, "$step")
                click(if (step.canSkip) "setupSkip" else "setupNext")
            }
            assertEquals(1, completed)
        }
        assertTrue(prefs.getHasCompletedSetup())
        assertEquals(PlayerPreferences.PLAYER_BAR_BUTTONS_DEFAULT, prefs.getPlayerBarButtons())
        val allowedKeys = playerBarSeedKeys + "has_completed_setup"
        assertEquals(before - allowedKeys, choices() - allowedKeys)
    }
}
