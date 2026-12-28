package com.alananasss.kittytune.ui

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.intercept.Interceptor
import coil3.map.Mapper
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.SuccessResult
import coil3.size.pxOrElse
import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.PerformanceSettings
import java.io.File
import java.net.URI

object ImageLoaderFactory {

    private const val MISSING_ARTWORK_PREFIX = "https://picsum.photos"

    private val missingArtwork: ByteArray? by lazy {
        ImageLoaderFactory::class.java.getResourceAsStream("/drawable/missing_artwork.webp")?.use { it.readBytes() }
    }

    @Volatile
    var diskCache: DiskCache? = null
        private set

    fun create(): ImageLoader {
        // Route image requests through the proxy when one is configured
        // (same as the Android app wiring Coil to ProxyManager's client).
        val okHttp = com.alananasss.kittytune.data.network.ProxyManager.getOkHttpClient()
        val performance = PerformanceSettings.active
        // Not Coil's own, which keeps an index of every file in memory (see FileDiskCache).
        val builtDiskCache = FileDiskCache(AppDirs.imageCacheDir, performance.diskCacheMiB.toLong() * 1024 * 1024)
        diskCache = builtDiskCache
        return ImageLoader.Builder(PlatformContext.INSTANCE)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { okHttp }))
                add(SvgDecoder.Factory())
                // Coil takes a file address literally: a space, "%20" in it, was looked for under that name and the
                // saved cover was missing. It does not know Java's "file:/C:/" either.
                add(Mapper<String, File> { data, _ ->
                    when {
                        data.startsWith("file:", ignoreCase = true) -> runCatching { File(URI(data)) }.getOrNull()
                        else -> File(data).takeIf { it.isAbsolute }
                    }
                })
                add(Interceptor { chain ->
                    val request = chain.request
                    val url = request.data as? String ?: return@Interceptor chain.proceed()
                    // A track with no cover is given a picsum address by the models, which drew a random photo
                    // from the web. It shows the app's own picture for a missing cover instead, decoded once per
                    // size and kept in memory under one key.
                    if (url.startsWith(MISSING_ARTWORK_PREFIX)) {
                        val bytes = missingArtwork ?: return@Interceptor chain.proceed()
                        val px = maxOf(chain.size.width.pxOrElse { 0 }, chain.size.height.pxOrElse { 0 })
                        return@Interceptor chain.withRequest(
                            request.newBuilder()
                                .data(bytes)
                                .memoryCacheKey("kittytune:missing-artwork:$px")
                                .diskCachePolicy(coil3.request.CachePolicy.DISABLED)
                                .build()
                        ).proceed()
                    }
                    val displayPixels = minOf(
                        chain.size.width.pxOrElse { 0 },
                        chain.size.height.pxOrElse { 0 }
                    )
                    for (candidate in youtubeArtworkUpgrades(url, displayPixels)) {
                        val upgraded = chain.withRequest(request.newBuilder().data(candidate).build()).proceed()
                        if (upgraded is SuccessResult) return@Interceptor upgraded
                    }
                    chain.proceed()
                })
            }
            // Decoded bitmaps are Skia memory, outside the Java heap and invisible to -Xmx, and the
            // GPU keeps its own texture copy of whatever is on screen. The default 32 MB holds a couple of
            // screens of covers — enough that scrolling back a page is a cache hit while the
            // footprint stays flat — and anything evicted comes back from the disk cache below in a
            // few ms (RAM target, issue #33). It was 64 MB, which for the same working set simply
            // kept twice as many covers resident in native memory.
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizeBytes(performance.imageCacheMiB.toLong() * 1024 * 1024)
                    .build()
            }
            .diskCache { builtDiskCache }
            // No global crossfade: it applied to every AsyncImage in the app, including 56-dp
            // thumbnails in fast-scrolling grids, where dozens of 150-300 ms fades read as flicker
            // and waste GPU compositing. Callers that want a crossfade on large artwork (full
            // player, dialog covers, player bar) should add `.crossfade(true)` per-call.
            // (audit Phase 3 CPU gain)
            .build()
    }
}
