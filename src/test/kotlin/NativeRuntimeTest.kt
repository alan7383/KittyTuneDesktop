import com.alananasss.kittytune.core.NativeRuntime
import java.nio.file.Files
import kotlin.io.path.createDirectories
import kotlin.io.path.createFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NativeRuntimeTest {
    @Test
    fun resolveSkikoLibraryDirMatchesNucleusAndFlatLayouts() {
        val root = Files.createTempDirectory("kittytune-native-runtime-").toFile()
        try {
            assertNull(NativeRuntime.resolveSkikoLibraryDir(root))

            // Flat standalone layout next to the executable
            root.toPath().resolve("skiko-windows-x64.dll").createFile()
            assertEquals(root, NativeRuntime.resolveSkikoLibraryDir(root))

            // Nucleus Linux/macOS layout under lib/ takes precedence over flat fallback
            val libDir = root.toPath().resolve("lib").createDirectories().toFile()
            libDir.toPath().resolve("libskiko-linux-x64.so").createFile()
            assertEquals(libDir, NativeRuntime.resolveSkikoLibraryDir(root))

            // Nucleus Windows layout under bin/ takes precedence
            val binDir = root.toPath().resolve("bin").createDirectories().toFile()
            binDir.toPath().resolve("skiko-windows-x64.dll").createFile()
            assertEquals(binDir, NativeRuntime.resolveSkikoLibraryDir(root))

            assertTrue(NativeRuntime.hasLibraryWithPrefix(binDir, "skiko", "libskiko"))
            assertFalse(NativeRuntime.hasLibraryWithPrefix(root, "onnxruntime", "libonnxruntime"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun resolveResourcesDirMatchesNucleusJpackageAndMacOsLayouts() {
        val root = Files.createTempDirectory("kittytune-native-res-").toFile()
        try {
            assertEquals(root.resolve("resources"), NativeRuntime.resolveResourcesDir(root))

            // Nucleus GraalVM layout places appResources directly under rootDir (root/fonts)
            root.resolve("fonts").mkdirs()
            assertEquals(root, NativeRuntime.resolveResourcesDir(root))

            // Standalone/explicit resources/fonts takes precedence when present
            val resDir = root.resolve("resources").apply { resolve("fonts").mkdirs() }
            assertEquals(resDir, NativeRuntime.resolveResourcesDir(root))

            // macOS bundle layout: Contents/MacOS executable -> Contents/Resources/fonts
            val macBundle = Files.createTempDirectory("kittytune-macos-bundle-").toFile()
            try {
                val macOsDir = macBundle.resolve("Contents/MacOS").apply { mkdirs() }
                val macResDir = macBundle.resolve("Contents/Resources").apply { resolve("fonts").mkdirs() }
                assertEquals(macResDir, NativeRuntime.resolveResourcesDir(macOsDir))
            } finally {
                macBundle.deleteRecursively()
            }
        } finally {
            root.deleteRecursively()
        }
    }
}
