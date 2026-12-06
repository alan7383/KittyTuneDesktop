import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.ui.main.SidebarMorph
import com.alananasss.kittytune.ui.main.pushedBack
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The number every part of the sidebar's collapse is keyed to (issue #33).
 *
 * "I also noticed that the 'Favorites' folder and so on are positioned lower when collapsed than when
 * expanded. […] Right now, there's no animation — the text doesn't shrink, it's just removed, and the
 * icons are moved to the centre."
 *
 * The answer to all of it is one progress value read from the panel's real width, so this covers the
 * arithmetic and the geometry that the layout then trusts.
 */
class SidebarMorphTest {

    @Test
    fun `progress is zero at full width and one at the rail`() {
        assertEquals(0f, SidebarMorph.progressFor(expanded = 300.dp, actual = 300.dp))
        assertEquals(1f, SidebarMorph.progressFor(expanded = 300.dp, actual = SidebarMorph.RAIL_WIDTH))
    }

    @Test
    fun `progress is linear in the width between them`() {
        // 300 down to 72 is 228 dp of travel; 186 dp is half of it.
        assertEquals(0.5f, SidebarMorph.progressFor(expanded = 300.dp, actual = 186.dp))
    }

    /** A spring can overshoot either end, and neither end may report more than it means. */
    @Test
    fun `progress is clamped past both ends`() {
        assertEquals(0f, SidebarMorph.progressFor(expanded = 300.dp, actual = 320.dp))
        assertEquals(1f, SidebarMorph.progressFor(expanded = 300.dp, actual = 40.dp))
    }

    /**
     * Only reachable if the stored width is ever allowed down to the rail's own. It is not — the drag
     * clamps to `SIDEBAR_MIN_WIDTH` — but a division by zero here would take the whole panel with it.
     */
    @Test
    fun `a degenerate travel does not divide by zero`() {
        assertEquals(1f, SidebarMorph.progressFor(expanded = SidebarMorph.RAIL_WIDTH, actual = SidebarMorph.RAIL_WIDTH))
        assertEquals(0f, SidebarMorph.progressFor(expanded = SidebarMorph.RAIL_WIDTH, actual = 300.dp))
    }

    /**
     * The whole of "make sure that all icons are in the same place when collapsed and expanded": an
     * expanded row insets its icon, a rail centres it, and the two agree only for this one inset.
     */
    @Test
    fun `the icon inset puts an icon on the centre of the rail`() {
        val centreOfIcon = SidebarMorph.ICON_INSET + SidebarMorph.ICON_SIZE / 2
        assertEquals(SidebarMorph.RAIL_WIDTH / 2, centreOfIcon)
    }

    /**
     * What leaves and what arrives must not overlap: the search field and the two rail actions share one
     * row, and a moment where both are legible is a moment where the row holds two things.
     */
    @Test
    fun `the rail's own actions start arriving only once everything else has gone`() {
        assertEquals(0f, SidebarMorph.arrivalOf(SidebarMorph.FADE_DONE_AT))
        assertEquals(1f, SidebarMorph.arrivalOf(1f))
        assertEquals(0f, SidebarMorph.arrivalOf(0f))
        assertTrue(SidebarMorph.arrivalOf(0.8f) in 0f..1f)
    }

    /**
     * When a label is longer than the expanded sidebar, opening the panel from collapsed must keep
     * the same ellipsis during the spring instead of showing the full untruncated text and snapping
     * to "..." once the animation finishes.
     */
    @Test
    fun `pushedBack keeps resting ellipsis while opening when expanded maxWidth is given`() {
        val longLabel = "A very long label that cannot fit inside the sidebar width"
        var latestLayout: TextLayoutResult? = null
        var currentProgress by mutableFloatStateOf(0.25f)

        val scene = ImageComposeScene(width = 300, height = 60, density = Density(1f)) {
            MaterialTheme {
                Box(Modifier.width(140.dp)) {
                    Box(Modifier.pushedBack(currentProgress, maxWidth = 140.dp)) {
                        Text(
                            text = longLabel,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { latestLayout = it },
                        )
                    }
                }
            }
        }
        try {
            scene.render(0L).close()
            val animatingLayout = requireNotNull(latestLayout)

            currentProgress = 0f
            scene.render(16_000_000L).close()
            val settledLayout = requireNotNull(latestLayout)

            assertTrue(animatingLayout.hasVisualOverflow, "Animating label should already be ellipsized")
            assertTrue(settledLayout.hasVisualOverflow, "Settled label should be ellipsized")
            assertEquals(settledLayout.size.width, animatingLayout.size.width)
            assertEquals(
                settledLayout.getLineEnd(0, visibleEnd = true),
                animatingLayout.getLineEnd(0, visibleEnd = true),
            )
        } finally {
            scene.close()
        }
    }
}
