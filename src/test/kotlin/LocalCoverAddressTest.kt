import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.alananasss.kittytune.ui.ImageLoaderFactory
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.awt.image.BufferedImage
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.assertTrue

/** A saved cover is named by its file address, whatever the folder is called ("Application Support", "Jean Édouard"). */
class LocalCoverAddressTest {
    @Test
    fun `a cover is read from a folder with a space and an accent`() = runBlocking<Unit> {
        val folder = Files.createTempDirectory("Jean Édouard 100%").toFile()
        try {
            val cover = folder.resolve("my cover.png")
            ImageIO.write(BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", cover)
            val loader = ImageLoaderFactory.create()
            for (address in listOf(cover.toPath().toUri().toString(), cover.toURI().toString(), cover.absolutePath)) {
                val result = loader.execute(ImageRequest.Builder(PlatformContext.INSTANCE).data(address).build())
                assertTrue(result is SuccessResult, "$address: $result")
            }
        } finally {
            folder.deleteRecursively()
        }
    }
}
