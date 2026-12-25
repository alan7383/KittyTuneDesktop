import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/** Drives a scene the way a person does: frames go by, and things are clicked by what they are, wherever they sit. */
internal class SceneDriver(private val scene: ImageComposeScene) {
    private var frame = 0L

    fun settle(frames: Int = 48) = repeat(frames) { scene.render(frame++ * 16_000_000L).close() }

    fun find(matches: (SemanticsNode) -> Boolean): SemanticsNode? {
        fun search(node: SemanticsNode): SemanticsNode? = node.takeIf(matches) ?: node.children.firstNotNullOfOrNull(::search)
        return scene.semanticsOwners.firstNotNullOfOrNull { search(it.unmergedRootSemanticsNode) }
    }

    fun tagged(tag: String) = find { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    fun described(name: String) = find { name in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }

    /** Clicks [node], scrolled into sight first when it is out of it. */
    fun click(node: SemanticsNode) {
        val scroller = generateSequence(node.parent) { it.parent }.firstOrNull { SemanticsActions.ScrollBy in it.config }
        if (scroller != null) {
            val delta = node.positionInRoot.y + node.size.height / 2f - scroller.boundsInRoot.center.y
            scroller.config[SemanticsActions.ScrollBy].action?.invoke(0f, delta)
            settle()
        }
        click(node.positionInRoot + Offset(node.size.width / 2f, node.size.height / 2f))
    }
    fun click(tag: String) = click(checkNotNull(tagged(tag)) { "$tag is not on screen" })
    fun click(position: Offset) {
        scene.sendPointerEvent(PointerEventType.Move, position)
        scene.sendPointerEvent(PointerEventType.Press, position)
        scene.sendPointerEvent(PointerEventType.Release, position)
        settle()
    }

    /** Lets [frames] frames go by at the pace they would on screen, for what waits on the clock before it moves. */
    fun play(frames: Int) = repeat(frames) { Thread.sleep(16); kotlinx.coroutines.runBlocking { kotlinx.coroutines.yield() }; settle(1) }

    /** Clicks without waiting for what follows, to watch it. */
    fun press(tag: String) {
        val node = checkNotNull(tagged(tag)) { "$tag is not on screen" }
        val at = node.positionInRoot + Offset(node.size.width / 2f, node.size.height / 2f)
        for (type in listOf(PointerEventType.Move, PointerEventType.Press, PointerEventType.Release)) scene.sendPointerEvent(type, at)
    }

    /** Leaves the pointer over the middle of what is tagged [tag], long enough for it to answer. */
    fun hover(tag: String) {
        val node = checkNotNull(tagged(tag)) { "$tag is not on screen" }
        scene.sendPointerEvent(PointerEventType.Move, node.positionInRoot + Offset(node.size.width / 2f, node.size.height / 2f))
        settle(90)
    }

    fun png(): ByteArray = scene.render(frame++ * 16_000_000L).use { image -> image.encodeToData(EncodedImageFormat.PNG)!!.use { it.bytes } }
    fun save(name: String) = File("build/previews/$name.png").apply { parentFile.mkdirs() }.writeBytes(png())
}
