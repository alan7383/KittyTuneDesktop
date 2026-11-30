package com.alananasss.kittytune.core

import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Guid
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary

internal data class GraphicsDevice(val id: String, val name: String)

internal data class GraphicsDevices(
    val devices: List<GraphicsDevice>,
    val automatic: String?,
    val powerSaving: String?,
    val highPerformance: String?,
) {
    fun preference(id: String): PerformanceGpu? {
        if (devices.count { it.id == id } != 1) return null
        return when (id) {
            highPerformance -> PerformanceGpu.DISCRETE
            powerSaving -> PerformanceGpu.INTEGRATED
            automatic -> PerformanceGpu.AUTO
            else -> null
        }
    }
}

internal object WindowsGraphicsDevices {
    private interface Dxgi : StdCallLibrary {
        fun CreateDXGIFactory1(iid: Guid.GUID, factory: PointerByReference): Int
    }

    private fun call(obj: Pointer, slot: Int, vararg arguments: Any?): Int =
        Function.getFunction(obj.getPointer(0).getPointer(slot.toLong() * Native.POINTER_SIZE), Function.ALT_CONVENTION)
            .invokeInt(arrayOf(obj, *arguments))

    fun read(): GraphicsDevices {
        check(System.getProperty("os.name").startsWith("Windows", true))
        val api = Native.load("dxgi", Dxgi::class.java)
        val output = PointerByReference()
        check(api.CreateDXGIFactory1(Guid.GUID("{C1B6694F-FF09-44A9-B03C-77900A0A1D17}"), output) >= 0) {
            "DXGI adapter enumeration is unavailable"
        }
        val factory = checkNotNull(output.value)
        try {
            fun enumerate(preference: Int): List<GraphicsDevice> = buildList {
                for (index in 0 until 64) {
                    val adapterOutput = PointerByReference()
                    val result = call(factory, 29, index, preference,
                        Guid.GUID("{29038F61-3839-4626-91FD-086879011A05}"), adapterOutput)
                    if (result == 0x887A0002.toInt()) break
                    check(result >= 0) { "DXGI adapter enumeration failed: $result" }
                    val adapter = checkNotNull(adapterOutput.value)
                    try {
                        // DXGI_ADAPTER_DESC1: WCHAR[128], four UINTs, three SIZE_Ts, LUID, flags.
                        Memory(312).use { description ->
                            description.clear()
                            check(call(adapter, 10, description) >= 0)
                            val flags = description.getInt((272 + 3 * Native.POINTER_SIZE + 8).toLong())
                            if (flags and 2 == 0) {
                                val name = description.getWideString(0).trim()
                                if (name.isNotBlank()) {
                                    val pci = (256L..268L step 4).joinToString(":") {
                                        Integer.toUnsignedString(description.getInt(it), 16)
                                    }
                                    add(GraphicsDevice("$pci:$name", name))
                                }
                            }
                        }
                    } finally { call(adapter, 2) }
                }
            }
            val all = enumerate(0)
            return GraphicsDevices(all, all.firstOrNull()?.id, enumerate(1).firstOrNull()?.id,
                enumerate(2).firstOrNull()?.id)
        } finally { call(factory, 2) }
    }
}

internal data class GraphicsInUse(val name: String?, val software: Boolean) {
    fun matches(requested: String): Boolean {
        fun normalized(value: String) = value.substringBefore("/PCIe", value).replace("(R)", "", true)
            .replace("(TM)", "", true).trim().lowercase(java.util.Locale.ROOT).removePrefix("nvidia ").replace(Regex("\\s+"), " ")
        return name != null && normalized(name) == normalized(requested)
    }

    companion object {
        private val modelLine = Regex("(?m)^(?:Model|Video card|Device name|Device|GPU):[ \\t]*([^\\r\\n]*)")
        private val softwareApi = Regex("(?m)^GraphicsApi:[ \\t]*(?:SOFTWARE_FAST|SOFTWARE_COMPAT)[ \\t]*\\r?$")

        fun parse(info: String): GraphicsInUse {
            val name = modelLine.find(info)?.groupValues?.get(1)?.trim()
                ?.takeUnless { it.isEmpty() || it.equals("null", ignoreCase = true) }
            return GraphicsInUse(name, softwareApi.containsMatchIn(info))
        }

        private val angleRenderer = Regex("""^ANGLE\s*\((.+)\)\s*$""", RegexOption.IGNORE_CASE)
        private val angleDriverSuffix = Regex(""",\s*(?:D3D\d+|Direct3D\d*|OpenGL|Vulkan|SwiftShader).*$""", RegexOption.IGNORE_CASE)
        private val d3dShaderSuffix = Regex("""\s+Direct3D.*$""", RegexOption.IGNORE_CASE)
        private val pciDeviceIdSuffix = Regex("""\s*\(0x[0-9a-fA-F]+\)""")
        private val softwareRenderer = Regex("""(?:Microsoft Basic Render|SwiftShader|llvmpipe|softpipe|WARP|Software Rasterizer)""", RegexOption.IGNORE_CASE)

        @Volatile
        private var captured: GraphicsInUse? = null

        fun parseGlRenderer(renderer: String?, vendor: String? = null): GraphicsInUse {
            val isSoftware = renderer?.let { softwareRenderer.containsMatchIn(it) } == true ||
                vendor?.let { softwareRenderer.containsMatchIn(it) } == true
            val raw = renderer?.trim().orEmpty()
            if (raw.isEmpty() || raw.equals("null", ignoreCase = true)) {
                return GraphicsInUse(null, isSoftware)
            }
            val cleaned = angleRenderer.find(raw)?.groupValues?.get(1)?.let { inner ->
                var value = angleDriverSuffix.replace(inner, "")
                value = d3dShaderSuffix.replace(value, "")
                value = pciDeviceIdSuffix.replace(value, "").trim()
                val comma = value.indexOf(',')
                if (comma >= 0) value.substring(comma + 1).trim() else value
            } ?: raw
            val name = cleaned.takeUnless { it.isEmpty() || it.equals("null", ignoreCase = true) }
            return GraphicsInUse(name, isSoftware)
        }

        internal fun captureFromCurrentGlContext(): GraphicsInUse? {
            val renderer = readGlString(0x1F01) ?: return null
            val vendor = readGlString(0x1F00)
            return parseGlRenderer(renderer, vendor).also { captured = it }
        }

        internal fun captureFromMetalDevicePtr(devicePtr: Long): GraphicsInUse? {
            if (devicePtr == 0L) return null
            return runCatching {
                val objc = MacObjC.api
                val namePtr = objc.objc_msgSend(Pointer(devicePtr), objc.sel_registerName("name"))
                val name = MacObjC.nsStringUtf8(namePtr) ?: return null
                GraphicsInUse(name, software = false).also { captured = it }
            }.getOrNull()
        }

        private fun readGlString(enumId: Int): String? {
            val os = System.getProperty("os.name").orEmpty()
            return runCatching {
                when {
                    os.startsWith("Windows", ignoreCase = true) -> {
                        val mod = com.sun.jna.platform.win32.Kernel32.INSTANCE.GetModuleHandle("libGLESv2.dll")
                            ?: com.sun.jna.platform.win32.Kernel32.INSTANCE.GetModuleHandle("libGLESv2")
                            ?: return null
                        val proc = Kernel32Proc.INSTANCE.GetProcAddress(mod, "glGetString") ?: return null
                        com.sun.jna.Function.getFunction(proc).invokePointer(arrayOf(enumId))?.getString(0, "UTF-8")
                    }
                    os.startsWith("Linux", ignoreCase = true) -> {
                        com.sun.jna.NativeLibrary.getInstance("GL").getFunction("glGetString")
                            .invokePointer(arrayOf(enumId))?.getString(0, "UTF-8")
                    }
                    else -> null
                }
            }.getOrNull()
        }

        /**
         * Returns the active renderer/GPU captured from the current window's GL/ANGLE context,
         * or falls back to inspecting the requested Skiko render API when in software mode.
         */
        fun current(): GraphicsInUse {
            captured?.let { return it }
            val api = System.getProperty("skiko.renderApi").orEmpty()
            if (api.startsWith("SOFTWARE", ignoreCase = true)) return GraphicsInUse(null, true)
            return GraphicsInUse(null, false)
        }
    }
}

private interface Kernel32Proc : com.sun.jna.win32.StdCallLibrary {
    fun GetProcAddress(hModule: com.sun.jna.platform.win32.WinDef.HMODULE, lpProcName: String): com.sun.jna.Pointer?
    companion object {
        val INSTANCE: Kernel32Proc by lazy {
            com.sun.jna.Native.load("kernel32", Kernel32Proc::class.java)
        }
    }
}

@androidx.compose.runtime.Composable
internal fun CaptureGraphicsInUseEffect() {
    val renderContext = dev.nucleusframework.window.tao.rememberTaoGpuRenderContext()
    androidx.compose.runtime.LaunchedEffect(renderContext) {
        when (renderContext) {
            is dev.nucleusframework.window.tao.TaoOpenGlRenderContext -> runCatching {
                renderContext.withContextCurrent { GraphicsInUse.captureFromCurrentGlContext() }
            }
            is dev.nucleusframework.window.tao.TaoMetalRenderContext -> runCatching {
                GraphicsInUse.captureFromMetalDevicePtr(renderContext.metalDevicePtr)
            }
            else -> Unit
        }
    }
}
