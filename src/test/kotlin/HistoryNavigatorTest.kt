import com.alananasss.kittytune.ui.main.HistoryNavigator
import com.alananasss.kittytune.ui.profile.SettingsCategory
import com.alananasss.kittytune.ui.profile.SettingsNavigation
import com.alananasss.kittytune.ui.profile.SettingsPlace
import com.alananasss.kittytune.ui.profile.SettingsSubPage
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Back and forward on the mouse's side buttons (issue #33).
 *
 * Back returns through settings and the app's route stack. The forward list keeps popped routes
 * until the user navigates somewhere new.
 */
class HistoryNavigatorTest {

    /** A stack of routes standing in for the navigation host. */
    private val stack = ArrayDeque(listOf("home"))
    private lateinit var nav: HistoryNavigator

    private fun navigator() = HistoryNavigator(
        currentRoute = { stack.lastOrNull() },
        hasPrevious = { stack.size > 1 },
        pop = { if (stack.size > 1) { stack.removeLast(); true } else false },
        go = { stack.addLast(it) },
    ).also { nav = it }

    /** What the composable does when the route changes, for whatever reason. */
    private fun visit(route: String) {
        stack.addLast(route)
        nav.onRouteChanged()
    }

    @Test
    fun `back walks the stack and forward retraces it`() {
        navigator()
        visit("feed")
        visit("explorer")

        nav.back()
        nav.onRouteChanged()
        assertEquals("feed", stack.last())
        assertTrue(nav.canGoForward)

        nav.back()
        nav.onRouteChanged()
        assertEquals("home", stack.last())

        nav.forward()
        nav.onRouteChanged()
        assertEquals("feed", stack.last())

        nav.forward()
        nav.onRouteChanged()
        assertEquals("explorer", stack.last())
        assertFalse(nav.canGoForward)
    }

    @Test
    fun `back returns from audio subpages to the audio category`() {
        navigator()
        visit("settings")
        val start = SettingsNavigation.current
        val audio = SettingsPlace(SettingsCategory.AUDIO)
        try {
            SettingsNavigation.go(audio)
            for (page in listOf(SettingsSubPage.AUDIO_PLAYBACK, SettingsSubPage.AUDIO_QUALITY)) {
                SettingsNavigation.go(page.place)

                nav.back()

                assertEquals(listOf("home", "settings"), stack.toList())
                assertEquals(audio, SettingsNavigation.current)
                assertFalse(nav.canGoForward)
            }
        } finally {
            SettingsNavigation.go(start)
        }
    }

    @Test
    fun `back leaves settings from a category after browsing several categories`() {
        navigator()
        visit("settings")
        val start = SettingsNavigation.current
        val lastPane = SettingsPlace(SettingsCategory.INTERFACE)
        try {
            SettingsNavigation.go(SettingsPlace(SettingsCategory.AUDIO))
            SettingsNavigation.go(SettingsPlace(SettingsCategory.SYNC))
            SettingsNavigation.go(lastPane)
            nav.back()
            nav.onRouteChanged()
            assertEquals("home", stack.last())
            nav.forward()
            assertEquals("settings", stack.last())
            assertEquals(lastPane, SettingsNavigation.current)
        } finally {
            SettingsNavigation.go(start)
        }
    }

    @Test
    fun `nothing to go back to is not an error`() {
        navigator()
        assertFalse(nav.canGoBack)
        nav.back()
        assertEquals(listOf("home"), stack.toList())
        assertFalse(nav.canGoForward)
    }

    @Test
    fun `nothing to go forward to is not an error`() {
        navigator()
        visit("feed")
        nav.forward()
        assertEquals("feed", stack.last())
    }

    /** The rule worth protecting: going somewhere new abandons the forward trail. */
    @Test
    fun `navigating somewhere else clears the forward trail`() {
        navigator()
        visit("feed")
        nav.back()
        nav.onRouteChanged()
        assertTrue(nav.canGoForward)

        visit("upload")
        assertFalse(nav.canGoForward, "upload was not on the forward trail")

        nav.forward()
        assertEquals("upload", stack.last())
    }

    @Test
    fun `our own moves do not clear the trail`() {
        navigator()
        visit("feed")
        visit("explorer")
        nav.back(); nav.onRouteChanged()
        nav.back(); nav.onRouteChanged()
        // Two entries were popped, and going back twice must not have discarded either of them.
        assertEquals(2, nav.forwardSize)
    }

    @Test
    fun `the forward trail is bounded`() {
        navigator()
        repeat(50) { visit("route$it") }
        repeat(50) { nav.back(); nav.onRouteChanged() }
        assertTrue(nav.forwardSize <= 32, "expected a bound, got ${nav.forwardSize}")
    }
}
