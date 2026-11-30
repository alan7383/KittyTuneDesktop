import com.alananasss.kittytune.core.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class GraphicsDevicesTest {
    private val intel = GraphicsDevice("intel-pci", "Intel(R) HD Graphics 530")
    private val nvidia = GraphicsDevice("nvidia-pci", "NVIDIA GeForce GTX 960M")
    private val inventory = GraphicsDevices(listOf(intel, nvidia), intel.id, intel.id, nvidia.id)

    @Test fun namesMapToActualOsPreferenceOrder() {
        assertEquals(PerformanceGpu.INTEGRATED, inventory.preference(intel.id))
        assertEquals(PerformanceGpu.DISCRETE, inventory.preference(nvidia.id))
        assertNull(inventory.preference("removed-card"))
    }

    @Test fun ambiguousOrUnaddressableAdaptersAreNotPresentedAsSelectable() {
        val other = GraphicsDevice("other", "Another NVIDIA card")
        assertNull(inventory.copy(devices = inventory.devices + other).preference(other.id))
        assertNull(inventory.copy(devices = listOf(nvidia, nvidia)).preference(nvidia.id))
    }

    @Test fun namedGpuUsesTheCurrentPreferenceOrder() {
        val options = PerformanceOptions(gpu = PerformanceGpu.DISCRETE, gpuId = nvidia.id)
        val reordered = inventory.copy(automatic = nvidia.id, highPerformance = intel.id)
        val before = PerformanceSettings.startupProperties(options, "Windows 11", resolveWindowsGpu = inventory::preference)
        val after = PerformanceSettings.startupProperties(options, "Windows 11", resolveWindowsGpu = reordered::preference)
        assertEquals("discrete", before["skiko.gpu.priority"])
        assertEquals("auto", after["skiko.gpu.priority"])
    }

    @Test fun unavailableNamedGpuFallsBackToAutomaticOnlyForSupportedRendering() {
        val options = PerformanceOptions(gpu = PerformanceGpu.DISCRETE, gpuId = nvidia.id)
        val removed = inventory.copy(devices = listOf(intel))
        val properties = PerformanceSettings.startupProperties(options, "Windows 11", resolveWindowsGpu = removed::preference)
        assertEquals("auto", properties["skiko.gpu.priority"])

        val software = PerformanceSettings.startupProperties(options.copy(renderer = PerformanceRenderer.SOFTWARE_COMPAT), "Windows 11") {
            error("Software rendering should not enumerate GPUs")
        }
        assertFalse(software.containsKey("skiko.gpu.priority"))
    }

    @Test fun hardwareAndSoftwareStatusAreReadFromTheRenderer() {
        val actual = GraphicsInUse.parse("GraphicsApi: OPENGL\nModel: NVIDIA GeForce GTX 960M/PCIe/SSE2\n")
        assertTrue(actual.matches(nvidia.name))
        assertTrue(GraphicsInUse.parse("Model: GeForce GTX 960M/PCIe/SSE2\n").matches(nvidia.name))
        assertFalse(actual.matches(intel.name))
        assertTrue(GraphicsInUse.parse("GraphicsApi: SOFTWARE_COMPAT\n").software)
        assertTrue(GraphicsInUse.parse("GraphicsApi: SOFTWARE_FAST\r\n").software)
        assertFalse(GraphicsInUse.parse("GraphicsApi: OPENGL\nVendor: Software Inc.\nModel: Graphics Card\n").software)
        assertNull(GraphicsInUse.parse("GraphicsApi: OPENGL\n").name)
        assertNull(GraphicsInUse.parse("GraphicsApi: OPENGL\nModel: \nTotal VRAM: 0 MB\n").name)
        assertNull(GraphicsInUse.parse("GraphicsApi: OPENGL\nModel: null\n").name)
        assertTrue(GraphicsInUse.parse("Video card: Intel(R) HD Graphics 530\n").matches("intel hd graphics 530"))
    }

    @Test fun angleAndGlRendererStringsAreParsedCleanly() {
        val d3dNvidia = GraphicsInUse.parseGlRenderer(
            "ANGLE (NVIDIA, NVIDIA GeForce GTX 960M (0x0000139B) Direct3D11 vs_5_0 ps_5_0, D3D11)"
        )
        assertFalse(d3dNvidia.software)
        assertEquals("NVIDIA GeForce GTX 960M", d3dNvidia.name)
        assertTrue(d3dNvidia.matches(nvidia.name))

        val d3dIntel = GraphicsInUse.parseGlRenderer(
            "ANGLE (Intel, Intel(R) HD Graphics 530 (0x00001912) Direct3D11 vs_5_0 ps_5_0, D3D11)"
        )
        assertFalse(d3dIntel.software)
        assertTrue(d3dIntel.matches(intel.name))

        val warp = GraphicsInUse.parseGlRenderer(
            "ANGLE (Microsoft, Microsoft Basic Render Driver (0x0000008C) Direct3D11 vs_5_0 ps_5_0, D3D11)"
        )
        assertTrue(warp.software)
        assertEquals("Microsoft Basic Render Driver", warp.name)

        val swift = GraphicsInUse.parseGlRenderer(
            "ANGLE (Google, Vulkan 1.3.0 (SwiftShader Device (Subzero) (0x0000C0DE)), SwiftShader driver-5.0.0)"
        )
        assertTrue(swift.software)

        val mesa = GraphicsInUse.parseGlRenderer("llvmpipe (LLVM 15.0.7, 256 bits)")
        assertTrue(mesa.software)
        assertNull(GraphicsInUse.parseGlRenderer(null).name)
    }

    @Test fun selectionPersistsTheNamedDeviceAndResetClearsIt() {
        val before = Prefs.snapshot()
        try {
            PerformanceSettings.selectGpu(nvidia, inventory)
            val saved = PerformanceSettings.read()
            assertEquals(nvidia.id, saved.gpuId)
            assertEquals(nvidia.name, saved.gpuName)
            assertEquals(PerformanceGpu.DISCRETE, saved.gpu)
            PerformanceSettings.selectGpu(null, inventory)
            assertNull(PerformanceSettings.read().gpuId)
            PerformanceSettings.selectGpu(intel, inventory)
            PerformanceSettings.selectGpuPreference(PerformanceGpu.DISCRETE)
            assertNull(PerformanceSettings.read().gpuId)
            assertNull(PerformanceSettings.read().gpuName)
            assertEquals(PerformanceGpu.DISCRETE, PerformanceSettings.read().gpu)
            PerformanceSettings.selectGpu(intel, inventory)
            PerformanceSettings.reset()
            assertNull(PerformanceSettings.read().gpuName)
        } finally { Prefs.restore(before); Prefs.flush() }
    }

    @Test fun windowsInventoryReleasesAndReopensItsNativeHandles() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows", true))
        val first = WindowsGraphicsDevices.read()
        val second = WindowsGraphicsDevices.read()
        assertEquals(first.devices, second.devices)
        assertTrue(first.devices.all { it.name.isNotBlank() && it.id.isNotBlank() })
        val expected = System.getenv("KITTYTUNE_TEST_EXPECTED_GPU")
        if (!expected.isNullOrBlank()) assertTrue("Expected GPU not detected: $expected", first.devices.any { it.name.contains(expected, true) })
        println("Detected GPUs: " + first.devices.joinToString { it.name })
    }
}
