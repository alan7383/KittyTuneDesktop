package com.alananasss.kittytune.data.network

import com.google.gson.JsonParser
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * The `datadome` cookie SoundCloud's mobile API demands on writes (comments, playlists, ...).
 *
 * The official Android app (SoundCloud 2026.12.04-beta) ships DataDome SDK 3.0.14. Besides the
 * WebView challenge, that SDK has a purely HTTP path which is what it uses on every ordinary
 * response: `DataDomeSDK.Builder.k()` posts the app's legacy device signals to DataDome's
 * `api-sdk.datadome.co/sdk/` endpoint and stores the `datadome=...` cookie from its JSON reply.
 * Turning the normal request into that cookie is what lets a fresh install comment without ever
 * showing a captcha. This object is a JVM port of that flow (same endpoint, client key, form
 * fields and values), so KittyTune can obtain and refresh the cookie without a WebView.
 *
 * The client key below is the public `datadome_client_key` string resource of the official APK.
 * The signal values describe the same virtual Pixel 8 the SoundCloud requests already claim to
 * come from (see the User-Agent in [RetrofitClient]).
 */
object DataDomeCookie {
    internal const val SDK_URL = "https://api-sdk.datadome.co/sdk/"
    internal const val CLIENT_KEY = "7FC6D561817844F25B65CDD97F28A1"
    internal const val SDK_VERSION = "3.0.14"
    internal const val INTEGRATION = "android-java-okhttp"

    private const val FALLBACK_MAX_AGE_SECONDS = 365L * 24 * 3600
    private const val REFRESH_MARGIN_MS = 24L * 3600 * 1000
    private const val SDK_TIMEOUT_SECONDS = 10L

    /** The cookie from one SDK reply plus the lifetime its attributes ask for. */
    data class IssuedCookie(val value: String, val maxAgeSeconds: Long)

    private val lock = Any()

    @Volatile
    private var sdkClient: OkHttpClient? = null

    /**
     * A DataDome SDK response says what cookie was issued: either just the value or the whole
     * `datadome=...; Max-Age=...; Domain=.soundcloud.com; Path=/; Secure; SameSite=Lax` string.
     */
    internal fun parseIssuedCookie(raw: String?): IssuedCookie? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val parts = text.split(';')
        val first = parts.first().trim()
        val value = if (first.startsWith("datadome=", ignoreCase = true)) {
            first.substringAfter('=').trim()
        } else {
            first
        }
        if (value.isEmpty()) return null
        val maxAge = parts.drop(1).firstNotNullOfOrNull { part ->
            val key = part.substringBefore('=', "").trim()
            if (!key.equals("Max-Age", ignoreCase = true)) null
            else part.substringAfter('=', "").trim().toLongOrNull()
        }?.coerceAtLeast(0L) ?: FALLBACK_MAX_AGE_SECONDS
        return IssuedCookie(value, maxAge)
    }

    /** Parses the JSON body of `api-sdk.datadome.co/sdk/`: `{"status":200,"cookie":"..."}`. */
    internal fun parseSdkResponse(body: String): IssuedCookie? = runCatching {
        val root = JsonParser.parseString(body).asJsonObject
        val raw = root.get("cookie")?.takeIf { !it.isJsonNull }?.asString
        parseIssuedCookie(raw)
    }.getOrNull()

    /**
     * The legacy device signals of DataDome SDK 3.0.14, in the same names and format the SDK's
     * LegacySignalProvider sends. They describe the Pixel 8 / Android 14 identity KittyTune puts
     * in its SoundCloud User-Agent, so both sides of the request agree.
     */
    internal fun legacySignals(
        deviceId: String = com.alananasss.kittytune.utils.Config.getOrCreateSoundCloudDeviceId().take(16),
    ): Map<String, String> = linkedMapOf(
        "ddv" to SDK_VERSION,
        "ddvc" to RetrofitClient.SOUNDCLOUD_APP_VERSION,
        "os" to "Android",
        "osr" to "14",
        "osn" to "UPSIDE_DOWN_CAKE",
        "osv" to "34",
        "screen_x" to "1080",
        "screen_y" to "2400",
        "screen_d" to "2.625",
        "camera" to "{\"auth\":\"false\", \"info\":\"{}\"}",
        "mdl" to "Pixel 8",
        "prd" to "shiba",
        "mnf" to "Google",
        "dev" to "shiba",
        "hrd" to "google",
        "fgp" to "google/shiba/shiba:14/AP2A.240805.005/12025142:user/release-keys",
        "tgs" to "release-keys",
        "d_ifv" to deviceId,
    )

    /** The form body of the SDK's cookie call: its own fields first, then the legacy signals. */
    internal fun formFields(
        host: String,
        cookieValue: String?,
        signals: Map<String, String> = legacySignals(),
        userAgent: String = RetrofitClient.soundCloudUserAgent(),
    ): LinkedHashMap<String, String> {
        val fields = linkedMapOf(
            "cid" to cookieValue.orEmpty(),
            "ddk" to CLIENT_KEY,
            "request" to host.lowercase(Locale.US),
            "ua" to userAgent,
            "events" to "[]",
            "inte" to INTEGRATION,
        )
        fields.putAll(signals)
        return fields
    }

    /**
     * True for a DataDome refusal, as opposed to SoundCloud's own "forbidden" answers (a private
     * track, a comment section closed, an account whose e-mail is not confirmed). Both are 403;
     * only DataDome sets `X-DD-B` / `X-DataDome-Cid` or links to captcha-delivery.com. The
     * official SDK's response validation keys off exactly these `X-DD-B` headers.
     */
    internal fun isChallenge(code: Int, xDdB: String?, xDatadomeCid: String?, body: String): Boolean {
        // The official SDK treats any response carrying X-DD-B / X-SF-CC-X-dd-b as a challenge,
        // whatever its status; only a plain body has to be an actual 403 captcha answer.
        if (!xDdB.isNullOrBlank() || !xDatadomeCid.isNullOrBlank()) return true
        return code == 403 && body.contains("captcha-delivery.com")
    }

    private fun client(): OkHttpClient = sdkClient ?: synchronized(this) {
        sdkClient ?: ProxyManager.configureOkHttpClient(
            OkHttpClient.Builder()
                .connectTimeout(SDK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(SDK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(SDK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        ).build().also { sdkClient = it }
    }

    /** Calls the SDK endpoint once. Returns the freshly issued cookie, or null on any failure. */
    internal fun requestCookie(host: String, cookieValue: String?): IssuedCookie? {
        val builder = FormBody.Builder()
        formFields(host, cookieValue).forEach { (name, value) -> builder.add(name, value) }
        val request = Request.Builder().url(SDK_URL).post(builder.build()).build()
        return runCatching {
            client().newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body.string()
                parseSdkResponse(body)
            }
        }.getOrNull()
    }

    /**
     * Makes sure [host] has a usable `datadome` cookie, asking DataDome's SDK endpoint for one
     * when it has none, its lifetime is nearly over, or [force] is set after a refused write.
     *
     * @param staleValue the cookie that was just refused (or the challenge cookie DataDome sent
     * with that refusal). If another request already replaced it while this one waited for the
     * lock, there is nothing to do: that newer cookie is the one the retry should carry.
     */
    fun ensureCookie(host: String, force: Boolean = false, staleValue: String? = null): Boolean {
        val normalizedHost = host.lowercase(Locale.US)
        val now = System.currentTimeMillis()
        val existing = CookieStore.dataDomeCookie(normalizedHost)
        if (!force && existing != null && existing.expiresAt - now > REFRESH_MARGIN_MS) return true

        synchronized(lock) {
            val current = CookieStore.dataDomeCookie(normalizedHost)
            val at = System.currentTimeMillis()
            if (!force && current != null && current.expiresAt - at > REFRESH_MARGIN_MS) return true
            if (force && current != null && staleValue != null && current.value != staleValue) return true

            val issued = requestCookie(normalizedHost, current?.value ?: staleValue) ?: return current != null
            CookieStore.putDataDome(normalizedHost, issued.value, at + issued.maxAgeSeconds * 1000L)
            return true
        }
    }
}
