package com.alananasss.kittytune.ui.yearlyplayback

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.GraphicsInUse
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.yearlyplayback.ArtBoardTextRun
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackRepository
import com.alananasss.kittytune.utils.Logger
import dev.nucleusframework.window.tao.TaoGpuRenderContext
import dev.nucleusframework.window.tao.TaoMetalRenderContext
import dev.nucleusframework.window.tao.TaoOpenGlRenderContext
import dev.nucleusframework.window.tao.rememberTaoGpuRenderContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jetbrains.skia.BackendRenderTarget
import org.jetbrains.skia.BackendTexture
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ContentChangeMode
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import org.jetbrains.skia.SurfaceColorFormat
import org.jetbrains.skia.SurfaceOrigin
import kotlin.math.roundToInt

private const val TAG = "NativeRiveCanvas"
private const val GL_TEXTURE_2D = 0x0DE1
private const val GL_RGBA8 = 0x8058

private fun TaoGpuRenderContext.supportsZeroCopyRive(): Boolean =
    this is TaoOpenGlRenderContext || (this is TaoMetalRenderContext && metalDevicePtr != 0L)

/**
 * Holds all GPU/native Rive resources for a single Tao GPU context (OpenGL/ANGLE or Metal).
 * All native handle + GPU texture operations run strictly inside the Tao render context thread.
 */
private class ZeroCopyRiveHolder(
    val renderContext: TaoGpuRenderContext,
) {
    val isMetal: Boolean = renderContext is TaoMetalRenderContext
    var handle: Long = 0L
    var skiaImage: Image? = null
    var metalBackendRt: BackendRenderTarget? = null
    var metalSurface: Surface? = null
    var targetWidth: Int = 0
    var targetHeight: Int = 0
    var rivLoaded: Boolean = false
    var artboardReady: Boolean = false
    var disposed: Boolean = false

    inline fun <T> withGpu(crossinline block: (DirectContext) -> T): T? {
        if (disposed) return null
        return runCatching {
            when (renderContext) {
                is TaoOpenGlRenderContext -> renderContext.withContextCurrent {
                    if (disposed) return@withContextCurrent null
                    block(renderContext.skiaContext)
                }
                is TaoMetalRenderContext -> renderContext.runOnGpuThread {
                    if (disposed) return@runOnGpuThread null
                    block(renderContext.skiaContext)
                }
                else -> null
            }
        }.getOrNull()
    }

    fun refreshMetalSnapshot(skia: DirectContext) {
        val surface = metalSurface ?: return
        surface.notifyContentWillChange(ContentChangeMode.RETAIN)
        val snap = runCatching { surface.makeImageSnapshot() }.getOrNull() ?: return
        skiaImage?.let { old -> runCatching { old.close() } }
        skiaImage = snap
        skia.flush()
    }

    fun renderToTargetLocked(skia: DirectContext, dtSeconds: Float): String {
        val fired = NativeRiveBridge.nativeRenderToTarget(handle, dtSeconds)
        if (isMetal) {
            refreshMetalSnapshot(skia)
        }
        skia.resetAll()
        return fired
    }

    fun releaseTargetTexture(skia: DirectContext) {
        skiaImage?.let { img ->
            runCatching { img.close() }
        }
        skiaImage = null
        metalSurface?.let { surf ->
            runCatching { surf.close() }
        }
        metalSurface = null
        metalBackendRt?.let { rt ->
            runCatching { rt.close() }
        }
        metalBackendRt = null
        targetWidth = 0
        targetHeight = 0
        skia.resetAll()
    }

    /**
     * Captures the currently displayed Rive GPU texture into PNG bytes on demand (Share flow only,
     * never on the per-frame render loop).
     */
    fun captureCurrentFramePng(): ByteArray? = withGpu { skia ->
        val img = skiaImage ?: return@withGpu null
        if (!artboardReady || handle == 0L || img.isClosed) return@withGpu null
        val w = img.width
        val h = img.height
        if (w <= 0 || h <= 0) return@withGpu null
        val info = ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
        Bitmap().use { bmp ->
            if (!bmp.allocPixels(info)) return@withGpu null
            if (!img.readPixels(skia, bmp)) return@withGpu null
            skia.resetAll()
            Image.makeFromBitmap(bmp).use { raster ->
                raster.encodeToData(EncodedImageFormat.PNG)?.use { data -> data.bytes }
            }
        }
    }
}

/**
 * Checks whether the current window can render Rive via zero-copy OpenGL/ANGLE or Metal texture sharing.
 */
@Composable
fun rememberCanUseZeroCopyRive(): Boolean {
    val renderContext = rememberTaoGpuRenderContext()
    val software = GraphicsInUse.current().software
    return remember(renderContext, software) {
        renderContext != null &&
            renderContext.supportsZeroCopyRive() &&
            !software &&
            NativeRiveBridge.ensureLoaded()
    }
}

/**
 * Native 100% zero-copy GPU Rive surface sharing a GL/ANGLE or Metal texture directly with Compose Skia.
 *
 * If hardware GPU context initialization or `.riv` import fails, invokes [onFallback] so
 * the caller can cleanly display the Compose Expressive slide fallback.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ZeroCopyNativeRiveView(
    rivBytes: ByteArray,
    artboardName: String,
    artboardResetKey: Int = 0,
    isArtboardSlide: Boolean = true,
    isStageVisible: Boolean = true,
    textRuns: List<ArtBoardTextRun>,
    booleanStates: Map<String, Boolean>,
    imageAssets: Map<String, String>,
    isPaused: Boolean,
    onTriggerFired: (String) -> Unit,
    onFirstFrameReady: () -> Unit = {},
    onRegisterSlideCapture: ((() -> ByteArray?)?) -> Unit = {},
    onFallback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val renderContext = rememberTaoGpuRenderContext()
    if (renderContext == null ||
        !renderContext.supportsZeroCopyRive() ||
        GraphicsInUse.current().software ||
        !NativeRiveBridge.ensureLoaded()
    ) {
        LaunchedEffect(Unit) { onFallback() }
        return
    }

    val holder = remember(renderContext) { ZeroCopyRiveHolder(renderContext) }
    var nativeReady by remember(holder) { mutableStateOf(false) }
    var firstFrameRendered by remember(holder) { mutableStateOf(false) }
    var viewW by remember { mutableIntStateOf(0) }
    var viewH by remember { mutableIntStateOf(0) }
    var frameCounter by remember { mutableLongStateOf(0L) }
    var rivRevision by remember { mutableIntStateOf(0) }

    val latestOnTriggerFired by rememberUpdatedState(onTriggerFired)
    val latestOnFirstFrameReady by rememberUpdatedState(onFirstFrameReady)
    val latestOnRegisterSlideCapture by rememberUpdatedState(onRegisterSlideCapture)
    val latestOnFallback by rememberUpdatedState(onFallback)

    fun dispatchTriggers(raw: String?) {
        if (raw.isNullOrBlank()) return
        raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { latestOnTriggerFired(it) }
    }

    // 1. Paint an initial loading frame first so the UI never freezes on navigation, then
    // initialize Rive inside Tao's active GPU context (GL/ANGLE or Metal).
    DisposableEffect(holder) {
        latestOnRegisterSlideCapture { holder.captureCurrentFramePng() }
        onDispose {
            latestOnRegisterSlideCapture(null)
            holder.disposed = true
            val disposeBlock: () -> Unit = {
                val skia = renderContext.skiaContext
                holder.releaseTargetTexture(skia)
                val h = holder.handle
                holder.handle = 0L
                if (h != 0L) {
                    NativeRiveBridge.nativeDestroy(h)
                }
                skia.resetAll()
            }
            runCatching {
                when (renderContext) {
                    is TaoOpenGlRenderContext -> renderContext.withContextCurrent(disposeBlock)
                    is TaoMetalRenderContext -> renderContext.runOnGpuThread(disposeBlock)
                    else -> Unit
                }
            }
        }
    }

    LaunchedEffect(holder) {
        // Yield two frames so the studio loading spinner is visible immediately without hitching navigation.
        withFrameNanos { }
        withFrameNanos { }
        if (holder.disposed) return@LaunchedEffect

        val created = holder.withGpu { skia ->
            val h = when (renderContext) {
                is TaoMetalRenderContext -> NativeRiveBridge.nativeCreateOnMetalDevice(renderContext.metalDevicePtr)
                else -> NativeRiveBridge.nativeCreateOnCurrentGlContext()
            }
            skia.resetAll()
            h
        } ?: 0L

        if (created == 0L) {
            Logger.e(TAG, "Rive GPU context unsupported on current driver; falling back to Compose")
            latestOnFallback()
        } else {
            holder.handle = created
            NativeRiveBridge.registerBundledFallbackFontOnce()
            nativeReady = true
        }
    }

    // 2. Load `.riv` file bytes and inject external image assets (track covers, avatars) in parallel.
    LaunchedEffect(nativeReady, rivBytes) {
        if (!nativeReady || holder.handle == 0L) return@LaunchedEffect
        val loaded = holder.withGpu { skia ->
            val ok = NativeRiveBridge.nativeLoadRivBytes(holder.handle, rivBytes)
            skia.resetAll()
            ok
        } ?: false

        if (!loaded) {
            Logger.e(TAG, "Failed importing .riv payload; falling back to Compose")
            latestOnFallback()
            return@LaunchedEffect
        }
        holder.rivLoaded = true
        rivRevision++
    }

    LaunchedEffect(rivRevision, imageAssets) {
        if (!nativeReady || !holder.rivLoaded || holder.handle == 0L || imageAssets.isEmpty()) return@LaunchedEffect
        val assetNamesRaw = holder.withGpu {
            NativeRiveBridge.nativeListImageAssetNames(holder.handle)
        }.orEmpty()
        val requiredAssets = assetNamesRaw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { imageAssets[it] != null }
            .toList()
        if (requiredAssets.isEmpty()) return@LaunchedEffect

        val decodedAssets = coroutineScope {
            requiredAssets.map { assetName ->
                async(Dispatchers.IO) {
                    val url = imageAssets[assetName] ?: return@async null
                    val rawBytes = YearlyPlaybackRepository.fetchBinaryUrl(url) ?: return@async null
                    val decoded = decodeToPremulRgba(rawBytes) ?: return@async null
                    assetName to decoded
                }
            }.awaitAll().filterNotNull()
        }

        if (decodedAssets.isNotEmpty() && !holder.disposed) {
            holder.withGpu { skia ->
                for ((assetName, decoded) in decodedAssets) {
                    val (imgW, imgH, rgba) = decoded
                    NativeRiveBridge.nativeSetImagePixelsRgba(holder.handle, assetName, imgW, imgH, rgba)
                }
                if (isArtboardSlide && holder.artboardReady && holder.skiaImage != null) {
                    holder.renderToTargetLocked(skia, 0f)
                } else {
                    skia.resetAll()
                }
            }
            frameCounter++
        }
    }

    // 3. Allocate or resize the shared GPU texture adopted by Skia (zero CPU copy).
    val targetPxW = remember(viewW, viewH) {
        if (viewW <= 0 || viewH <= 0) 0 else viewW.coerceIn(320, 1080)
    }
    val targetPxH = remember(viewW, viewH) {
        if (viewW <= 0 || viewH <= 0) 0 else ((targetPxW * (viewH.toFloat() / viewW.toFloat())).roundToInt()).coerceIn(560, 1920)
    }

    LaunchedEffect(nativeReady, targetPxW, targetPxH) {
        if (!nativeReady || holder.handle == 0L || targetPxW <= 0 || targetPxH <= 0) return@LaunchedEffect
        if (holder.targetWidth == targetPxW && holder.targetHeight == targetPxH && holder.skiaImage != null) {
            return@LaunchedEffect
        }

        holder.withGpu { skia ->
            holder.releaseTargetTexture(skia)
            if (holder.isMetal) {
                val mtlTexPtr = NativeRiveBridge.nativeResizeMetalTargetTexture(holder.handle, targetPxW, targetPxH)
                if (mtlTexPtr != 0L) {
                    val rt = BackendRenderTarget.makeMetal(targetPxW, targetPxH, mtlTexPtr)
                    val surface = runCatching {
                        Surface.makeFromBackendRenderTarget(
                            context = skia,
                            rt = rt,
                            origin = SurfaceOrigin.TOP_LEFT,
                            colorFormat = SurfaceColorFormat.BGRA_8888,
                            colorSpace = ColorSpace.sRGB,
                        )
                    }.getOrNull()
                    if (surface != null) {
                        holder.metalBackendRt = rt
                        holder.metalSurface = surface
                        holder.targetWidth = targetPxW
                        holder.targetHeight = targetPxH
                        holder.refreshMetalSnapshot(skia)
                        if (holder.artboardReady) {
                            holder.renderToTargetLocked(skia, 0f)
                            if (!firstFrameRendered) {
                                firstFrameRendered = true
                                latestOnFirstFrameReady()
                            }
                        }
                    } else {
                        runCatching { rt.close() }
                    }
                }
            } else {
                val texId = NativeRiveBridge.nativeResizeTargetTexture(holder.handle, targetPxW, targetPxH)
                skia.resetAll()
                if (texId != 0) {
                    BackendTexture.makeGL(
                        width = targetPxW,
                        height = targetPxH,
                        isMipmapped = false,
                        textureId = texId,
                        textureTarget = GL_TEXTURE_2D,
                        textureFormat = GL_RGBA8,
                    ).use { backendTex ->
                        holder.skiaImage = Image.adoptTextureFrom(
                            context = skia,
                            backendTexture = backendTex,
                            origin = SurfaceOrigin.TOP_LEFT,
                            colorType = ColorType.RGBA_8888,
                        )
                    }
                    holder.targetWidth = targetPxW
                    holder.targetHeight = targetPxH
                    if (holder.artboardReady) {
                        holder.renderToTargetLocked(skia, 0f)
                        if (!firstFrameRendered) {
                            firstFrameRendered = true
                            latestOnFirstFrameReady()
                        }
                    }
                }
            }
            skia.resetAll()
        }
        frameCounter++
    }

    // 4. Select artboard + apply textRuns + initial ViewModel booleans whenever slide changes
    // or is explicitly restarted (e.g. re-selecting a slide from Bento overview).
    LaunchedEffect(nativeReady, rivRevision, artboardName, textRuns, artboardResetKey, isArtboardSlide) {
        if (!nativeReady || !holder.rivLoaded || holder.handle == 0L || !isArtboardSlide) return@LaunchedEffect
        val selected = holder.withGpu { skia ->
            val ok = NativeRiveBridge.nativeSelectArtboard(holder.handle, artboardName)
            if (ok) {
                for (run in textRuns) {
                    NativeRiveBridge.nativeSetTextRun(holder.handle, run.key, run.value)
                }
                for ((k, v) in booleanStates) {
                    NativeRiveBridge.nativeSetBoolean(holder.handle, k, v)
                }
                if (holder.skiaImage != null) {
                    holder.renderToTargetLocked(skia, 0f)
                    if (!firstFrameRendered) {
                        firstFrameRendered = true
                        latestOnFirstFrameReady()
                    }
                }
            }
            skia.resetAll()
            ok
        } ?: false
        holder.artboardReady = selected
        frameCounter++
    }

    // Keep ViewModel boolean bindings (e.g. playlist like state) synchronized reactively.
    LaunchedEffect(nativeReady, rivRevision, artboardName, booleanStates, isArtboardSlide) {
        if (!nativeReady || !holder.artboardReady || holder.handle == 0L || !isArtboardSlide || booleanStates.isEmpty()) return@LaunchedEffect
        holder.withGpu { skia ->
            for ((k, v) in booleanStates) {
                NativeRiveBridge.nativeSetBoolean(holder.handle, k, v)
            }
            if (holder.skiaImage != null) {
                holder.renderToTargetLocked(skia, 0f)
            } else {
                skia.resetAll()
            }
        }
        frameCounter++
    }

    // 5. Render loop synchronized with display vsync while visible and active.
    LaunchedEffect(nativeReady, rivRevision, artboardName, isPaused, isStageVisible, isArtboardSlide, targetPxW, targetPxH, artboardResetKey) {
        if (!nativeReady || !holder.rivLoaded || holder.handle == 0L || !isArtboardSlide) return@LaunchedEffect
        var lastNanos = 0L
        if (isPaused || !isStageVisible) {
            holder.withGpu { skia ->
                if (holder.artboardReady && holder.skiaImage != null) {
                    val fired = holder.renderToTargetLocked(skia, 0f)
                    dispatchTriggers(fired)
                    if (!firstFrameRendered) {
                        firstFrameRendered = true
                        latestOnFirstFrameReady()
                    }
                }
            }
            frameCounter++
            return@LaunchedEffect
        }

        while (true) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) 0f else ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = frameNanos
                if (holder.artboardReady && holder.skiaImage != null) {
                    val fired = holder.withGpu { skia ->
                        holder.renderToTargetLocked(skia, dt)
                    }
                    dispatchTriggers(fired)
                    if (!firstFrameRendered) {
                        firstFrameRendered = true
                        latestOnFirstFrameReady()
                    }
                    frameCounter++
                }
            }
        }
    }

    val gestureModifier = if (isStageVisible && isArtboardSlide) {
        Modifier.pointerInput(holder, nativeReady) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.coerceAtLeast(1).toFloat()
                val h = size.height.coerceAtLeast(1).toFloat()
                val downNx = (down.position.x / w).coerceIn(0f, 1f)
                val downNy = (down.position.y / h).coerceIn(0f, 1f)

                if (nativeReady && holder.handle != 0L && holder.artboardReady) {
                    val res = holder.withGpu { skia ->
                        NativeRiveBridge.nativePointerEvent(holder.handle, 0, downNx, downNy).also {
                            skia.resetAll()
                        }
                    }.orEmpty()
                    val lines = res.lineSequence().toList()
                    if (lines.size > 1) {
                        lines.drop(1).forEach { latestOnTriggerFired(it) }
                    }
                }

                var lastPos = down.position
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.pressed) {
                        if (change.position != lastPos && nativeReady && holder.handle != 0L && holder.artboardReady) {
                            lastPos = change.position
                            val mx = (lastPos.x / w).coerceIn(0f, 1f)
                            val my = (lastPos.y / h).coerceIn(0f, 1f)
                            holder.withGpu { skia ->
                                NativeRiveBridge.nativePointerEvent(holder.handle, 1, mx, my)
                                skia.resetAll()
                            }
                        }
                    } else {
                        val upNx = (change.position.x / w).coerceIn(0f, 1f)
                        val upNy = (change.position.y / h).coerceIn(0f, 1f)
                        if (nativeReady && holder.handle != 0L && holder.artboardReady) {
                            val res = holder.withGpu { skia ->
                                NativeRiveBridge.nativePointerEvent(holder.handle, 2, upNx, upNy).also {
                                    skia.resetAll()
                                }
                            }.orEmpty()
                            val lines = res.lineSequence().toList()
                            if (lines.size > 1) {
                                lines.drop(1).forEach { latestOnTriggerFired(it) }
                            }
                        }
                        frameCounter++
                        break
                    }
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .onSizeChanged { sz ->
                viewW = sz.width
                viewH = sz.height
            }
            .then(gestureModifier),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // Recompose/redraw only the draw phase on each GPU render frame while visible.
            val tick = frameCounter
            val img = holder.skiaImage
            if (isStageVisible && tick >= 0L && img != null && !img.isClosed && firstFrameRendered) {
                drawIntoCanvas { canvas ->
                    canvas.skiaCanvas.drawImageRect(
                        img,
                        Rect.makeWH(img.width.toFloat(), img.height.toFloat()),
                        Rect.makeWH(size.width, size.height),
                        SamplingMode.LINEAR,
                        null,
                        true,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = isStageVisible && !firstFrameRendered,
            exit = fadeOut(tween(240)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF111217)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    ContainedLoadingIndicator(modifier = Modifier.size(56.dp))
                    Text(
                        text = str("yearly_playback_loading_title"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF4F4F6),
                    )
                }
            }
        }
    }
}

private fun decodeToPremulRgba(encoded: ByteArray): Triple<Int, Int, ByteArray>? = runCatching {
    Image.makeFromEncoded(encoded).use { src ->
        val maxDim = 1024
        val scale = minOf(1f, maxDim.toFloat() / maxOf(src.width, src.height).coerceAtLeast(1))
        val w = (src.width * scale).roundToInt().coerceIn(1, maxDim)
        val h = (src.height * scale).roundToInt().coerceIn(1, maxDim)
        val info = ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
        Bitmap().use { bmp ->
            if (!bmp.allocPixels(info)) return@runCatching null
            org.jetbrains.skia.Canvas(bmp).use { canvas ->
                canvas.clear(0)
                canvas.drawImageRect(
                    src,
                    Rect.makeWH(src.width.toFloat(), src.height.toFloat()),
                    Rect.makeWH(w.toFloat(), h.toFloat()),
                    SamplingMode.LINEAR,
                    null,
                    true,
                )
            }
            val pixels = bmp.readPixels(info, w * 4, 0, 0) ?: return@runCatching null
            Triple(w, h, pixels)
        }
    }
}.getOrNull()
