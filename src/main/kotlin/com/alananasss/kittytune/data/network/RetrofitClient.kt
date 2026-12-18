package com.alananasss.kittytune.data.network

import com.alananasss.kittytune.data.SessionManager
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.utils.Config
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Desktop port of the Android RetrofitClient.
 * - WebView CookieManager -> [CookieStore] (persistent OkHttp CookieJar) sends cookies automatically.
 * - android.os.Build spoofing -> fixed desktop values in the SoundCloud UA.
 * The 3 interceptors (auth, session-recovery, logging) keep the same behavior.
 */
object RetrofitClient {
    private var okHttpClient: OkHttpClient? = null
    private val tokenManager = TokenManager

    fun create(): SoundCloudApi {
        return Retrofit.Builder()
            .baseUrl(Config.BASE_URL)
            .client(getOkHttpClient())
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SoundCloudApi::class.java)
    }

    fun getOkHttpClient(): OkHttpClient {
        okHttpClient?.let { return it }
        SoundCloudPlaylistRepository.init(com.alananasss.kittytune.core.AppDirs.cacheDir)

        val authInterceptor = Interceptor { chain ->
            val originalRequest = chain.request()
            var token = tokenManager.getAccessToken()

            if (!token.isNullOrEmpty() && !tokenManager.isGuestMode() && tokenManager.shouldRefreshAccessToken()) {
                token = SessionManager.refreshSessionBlocking(
                    staleToken = token,
                    timeoutMs = 6_000L
                ) ?: token
            }

            val targetClientId = resolveClientIdForHost(originalRequest.url.host, !token.isNullOrEmpty())

            val newUrl = originalRequest.url.newBuilder()
                .setQueryParameter("client_id", targetClientId)
                .build()

            val deviceId = Config.getOrCreateSoundCloudDeviceId()
            val buildVersion = "2026.12.04-beta"
            // Android Build.VERSION.RELEASE / MODEL are unavailable on desktop —
            // use stable values matching a generic device (the API only reads the UA loosely).
            val customUserAgent = "SoundCloud/$buildVersion (Android 14; Pixel 8)"

            val requestBuilder = originalRequest.newBuilder()
                .url(newUrl)
                .header("User-Agent", customUserAgent)
                .header("Accept", "application/json")
                .header("Accept-Language", com.alananasss.kittytune.core.Strings.getAcceptLanguage())
                .header("App-Version", "384071")
                .header("UDID", deviceId)

            if (!token.isNullOrEmpty()) {
                requestBuilder.header("Authorization", "OAuth $token")
            } else {
                requestBuilder.removeHeader("Authorization")
            }

            chain.proceed(requestBuilder.build())
        }

        val sessionRecoveryInterceptor = Interceptor { chain ->
            val request = chain.request()
            val response = chain.proceed(request)

            if (!isAuthFailure(response.code) || tokenManager.isGuestMode()) {
                response
            } else {
                val sentToken = request.header("Authorization")
                    ?.removePrefix("OAuth ")
                    ?.takeIf { it.isNotBlank() }
                val currentToken = tokenManager.getAccessToken()

                if (sentToken.isNullOrEmpty() && currentToken.isNullOrEmpty()) {
                    response
                } else {
                    try {
                        val refreshedToken = SessionManager.refreshSessionBlocking(
                            staleToken = sentToken ?: currentToken,
                            timeoutMs = 12_000L
                        )

                        if (refreshedToken.isNullOrEmpty() || refreshedToken == sentToken) {
                            if (!sentToken.isNullOrEmpty() && canRetryWithoutAuth(request)) {
                                response.close()
                                val guestUrl = request.url.newBuilder()
                                    .setQueryParameter("client_id", resolveClientIdForHost(request.url.host, hasToken = false))
                                    .build()
                                val retryAsGuest = request.newBuilder()
                                    .url(guestUrl)
                                    .removeHeader("Authorization")
                                    .build()
                                chain.proceed(retryAsGuest)
                            } else {
                                response
                            }
                        } else {
                            response.close()
                            val retryRequest = request.newBuilder()
                                .header("Authorization", "OAuth $refreshedToken")
                                .build()
                            chain.proceed(retryRequest)
                        }
                    } catch (t: Throwable) {
                        response.close()
                        throw t
                    }
                }
            }
        }

        // Rooted on ProxyManager's shared client so the connection pool and dispatcher are the
        // app's one pool; the cookie jar, interceptors and timeouts below stay this API's own.
        val builder = ProxyManager.getOkHttpClient().newBuilder()
            .retryOnConnectionFailure(true)
            .cookieJar(CookieStore)
            .addInterceptor(authInterceptor)
            .addInterceptor(sessionRecoveryInterceptor)
            .addInterceptor(dataDomeRecoveryInterceptor)
            .addInterceptor(
                HttpLoggingInterceptor().apply {
                    val verboseHttp = System.getProperty("kittytune.httpLog") == "true" ||
                        System.getenv("KITTYTUNE_HTTP_LOG") == "1"
                    level = if (verboseHttp) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
                }
            )
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)

        return ProxyManager.configureOkHttpClient(builder)
            .build()
            .also { okHttpClient = it }
    }

    fun resetClient() {
        okHttpClient = null
    }

    private fun isAuthFailure(code: Int): Boolean = code == 401

    /**
     * DataDome answers a request it distrusts with a 403 whose body is a captcha link. The official app has
     * DataDome's SDK show that captcha; what trips it here is a `datadome` cookie the host no longer accepts
     * from this client, so the cookie is forgotten and the request sent once more without it (the server did
     * nothing with the blocked one, so a write is safe to repeat). The cookie jar runs after this interceptor,
     * so the second attempt carries whatever cookie is left, which is none.
     */
    private val dataDomeRecoveryInterceptor = Interceptor { chain ->
        val request = chain.request()
        val response = chain.proceed(request)
        if (!isDataDomeBlock(response)) {
            response
        } else {
            response.close()
            CookieStore.dropDataDome(request.url.host)
            chain.proceed(request)
        }
    }

    internal fun isDataDomeBlock(response: okhttp3.Response): Boolean =
        response.code == 403 &&
            response.request.url.host.endsWith("soundcloud.com", ignoreCase = true) &&
            runCatching { response.peekBody(8_192).string() }.getOrDefault("").let(::isDataDomeBody)

    internal fun isDataDomeBody(body: String): Boolean = body.contains("captcha-delivery.com")

    private fun canRetryWithoutAuth(request: Request): Boolean =
        canRetryWithoutAuth(request.method, request.url.host, request.url.encodedPath)

    /**
     * Matches the official SoundCloud APK (`ApiUrlFactory`): `api-mobile.soundcloud.com` always
     * requires `client_id` set to the mobile app's `OFFICIAL_CLIENT_ID` (even in guest mode; web
     * client IDs receive 401 on `api-mobile`).
     */
    internal fun resolveClientIdForHost(host: String, hasToken: Boolean): String =
        if (host.equals("api-mobile.soundcloud.com", ignoreCase = true) || hasToken) {
            Config.OFFICIAL_CLIENT_ID
        } else {
            Config.CLIENT_ID
        }

    internal fun canRetryWithoutAuth(method: String, host: String, encodedPath: String): Boolean {
        if (method != "GET") return false
        if (host.equals("api-mobile.soundcloud.com", ignoreCase = true)) {
            return (encodedPath.startsWith("/playlists/") && encodedPath.endsWith("/info")) ||
                encodedPath == "/resolve" ||
                encodedPath.startsWith("/media/") ||
                (encodedPath.startsWith("/tracks/soundcloud:tracks:") &&
                    !encodedPath.endsWith("/editable") &&
                    !encodedPath.endsWith("/metadata")) ||
                encodedPath == "/search/playlists_without_albums" ||
                encodedPath == "/search/albums" ||
                encodedPath.endsWith("/playlists/posted") ||
                encodedPath.endsWith("/albums/posted")
        }
        return encodedPath != "/me" &&
            !encodedPath.startsWith("/me/") &&
            !encodedPath.startsWith("/you/") &&
            !encodedPath.contains("/track_likes") &&
            !encodedPath.contains("/playlist_likes") &&
            !encodedPath.contains("/track_reposts") &&
            !encodedPath.contains("/conversations")
    }
}

