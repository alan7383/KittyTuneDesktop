package com.alananasss.kittytune.ui.utils

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class FadingEdgeStateTest {
    /** Tabs that each scroll on their own: the one opened after a scrolled one starts at its top, with nothing faded there. */
    @Test
    fun anotherScrollStateStartsWithoutTheFadeOfTheLast() {
        var state by mutableStateOf(ScrollState(300))
        val scene = ImageComposeScene(100, 200) {
            Box(Modifier.fillMaxSize().background(Color.Black).fadedVerticalEdges(state).verticalScroll(state)) {
                Box(Modifier.fillMaxWidth().height(1000.dp).background(Color.White))
            }
        }
        fun top(from: Long): Float {
            var image = scene.render(from * 1_000_000)
            for (at in from..from + 1000 step 50) image = scene.render(at * 1_000_000)
            return image.toComposeImageBitmap().toPixelMap()[50, 1].let { it.alpha * it.red }
        }
        try {
            assert(top(0) < 0.5f) { "a scrolled page fades at its top" }
            state = ScrollState(0)
            assertEquals(1f, top(2000), 0.02f)
        } finally {
            scene.close()
        }
    }
}
