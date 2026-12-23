package com.alananasss.kittytune.data.translation

import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.NamedPrefs
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.network.ProxyManager
import okhttp3.OkHttpClient
import java.io.File
import java.util.UUID

/** What the translation layer needs from the app around it. The only file of this package that differs on Android. */
internal object TranslationPlatform {

    /** Kept out of prefs.json: that file goes into the backups people share, and an API key can cost its owner money. */
    private val secrets by lazy { NamedPrefs("translation_keys") }

    val cacheDir: File get() = File(AppDirs.cacheDir, "translations")

    /** Whether an address without TLS can be reached, for a server at home. */
    const val ALLOWS_HTTP = true

    /** The app's own client, so its proxy settings apply here too. */
    fun httpClient(): OkHttpClient = ProxyManager.getOkHttpClient()

    fun read(key: String): String? = Prefs.getString(key, null)
    fun write(key: String, value: String?) = Prefs.putString(key, value)

    fun readSecret(key: String): String? = secrets.getString(key, null)
    fun writeSecret(key: String, value: String?) = secrets.putString(key, value)

    /**
     * A stable install identity is what DeepL's app sends. The device values describe the Android profile taken from
     * the 26.51(294) APK on platforms that have no Android Build to report.
     */
    fun deepLKeylessProfile(): DeepLKeylessProfile {
        val key = "deepl_keyless_instance_id"
        val instance = read(key) ?: UUID.randomUUID().toString().also { write(key, it) }
        return DeepLKeylessProfile(
            instanceId = instance,
            sessionId = UUID.randomUUID().toString(),
            osVersion = "16",
            deviceModel = "Pixel 9 Pro",
            cpuAbi = "aarch64",
        )
    }
}
