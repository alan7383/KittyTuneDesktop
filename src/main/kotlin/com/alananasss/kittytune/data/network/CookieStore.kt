package com.alananasss.kittytune.data.network

import com.alananasss.kittytune.core.AppDirs
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Persistent OkHttp CookieJar, the desktop replacement for the Android WebView
 * CookieManager the app harvested SoundCloud session cookies from.
 *
 * Shared app-wide: OkHttp responses (login flow included) populate it
 * automatically via [saveFromResponse], and the API client sends the cookies
 * back — same behavior as the Android cookie jar.
 *
 * DataDome's `datadome` cookie is the exception. SoundCloud sets it on `.soundcloud.com`, so a plain jar
 * hands the cookie one host earned to every other host. The official app talks to `api-mobile` alone and
 * only ever sends back what `api-mobile` gave it; KittyTune also talks to api-v2, graph and the website
 * with other client ids and user agents, and DataDome answers a mobile write (`POST /playlists`) that
 * carries one of those cookies with a 403 captcha. So each host keeps its own `datadome` cookie.
 */
object CookieStore : CookieJar {

    const val DATADOME = "datadome"

    @Serializable
    private data class StoredCookie(
        val name: String,
        val value: String,
        val domain: String,
        val path: String,
        val expiresAt: Long,
        val secure: Boolean,
        val httpOnly: Boolean,
        val hostOnly: Boolean,
        /** The host that set this cookie and the only one it goes back to; null for ordinary cookies. */
        val scopeHost: String? = null,
    )

    private class Entry(val cookie: Cookie, val scopeHost: String?)

    private val file = File(AppDirs.dataDir, "cookies.json")
    private val json = Json { ignoreUnknownKeys = true }

    // key: "domain|name" (or "@host|name" for a host-scoped cookie) -> cookie
    private val store = ConcurrentHashMap<String, Entry>()

    init {
        load()
    }

    private fun scopeFor(url: HttpUrl, c: Cookie): String? =
        if (c.name.equals(DATADOME, ignoreCase = true)) url.host.lowercase() else null

    private fun keyOf(c: Cookie, scopeHost: String?): String =
        if (scopeHost != null) "@$scopeHost|${c.name}" else "${c.domain}|${c.name}"

    @Synchronized
    private fun load() {
        try {
            if (!file.exists()) return
            val list = json.decodeFromString<List<StoredCookie>>(file.readText())
            val now = System.currentTimeMillis()
            list.filter { it.expiresAt > now }.forEach { s ->
                // A datadome cookie saved before cookies were scoped belongs to no host in particular: it is the
                // shared one that got mobile writes blocked, so it is left behind and each host earns its own.
                if (s.name.equals(DATADOME, ignoreCase = true) && s.scopeHost == null) return@forEach
                val c = Cookie.Builder()
                    .name(s.name)
                    .value(s.value)
                    .path(s.path)
                    .expiresAt(s.expiresAt)
                    .apply {
                        if (s.hostOnly) hostOnlyDomain(s.domain) else domain(s.domain)
                        if (s.secure) secure()
                        if (s.httpOnly) httpOnly()
                    }
                    .build()
                store[keyOf(c, s.scopeHost)] = Entry(c, s.scopeHost)
            }
        } catch (_: Exception) {
        }
    }

    @Synchronized
    private fun persist() {
        try {
            val list = store.values.map { e ->
                val it = e.cookie
                StoredCookie(
                    it.name, it.value, it.domain, it.path,
                    it.expiresAt, it.secure, it.httpOnly, it.hostOnly, e.scopeHost,
                )
            }
            file.writeText(json.encodeToString(list))
        } catch (_: Exception) {
        }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        var changed = false
        cookies.forEach { c ->
            val scope = scopeFor(url, c)
            store[keyOf(c, scope)] = Entry(c, scope)
            changed = true
        }
        if (changed) persist()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val host = url.host.lowercase()
        val matches = store.values
            .filter { it.cookie.expiresAt > now && it.cookie.matches(url) && (it.scopeHost == null || it.scopeHost == host) }
            .map { it.cookie }
        // prune expired lazily
        val expired = store.entries.filter { it.value.cookie.expiresAt <= now }
        if (expired.isNotEmpty()) {
            expired.forEach { store.remove(it.key) }
            persist()
        }
        return matches
    }

    /** Forgets the `datadome` cookie [host] was given, after DataDome answered it with a captcha. */
    fun dropDataDome(host: String) {
        val key = "@${host.lowercase()}|$DATADOME"
        if (store.remove(key) != null) persist()
    }

    /** The unexpired `datadome` cookie [host] currently has, if any. */
    fun dataDomeCookie(host: String): Cookie? =
        store["@${host.lowercase(java.util.Locale.US)}|$DATADOME"]?.cookie
            ?.takeIf { it.expiresAt > System.currentTimeMillis() }

    /**
     * Stores a cookie issued for [host] by DataDome (the SDK endpoint's reply), scoped the same
     * way as one earned from a response from that host.
     */
    fun putDataDome(host: String, value: String, expiresAt: Long) {
        val normalizedHost = host.lowercase(java.util.Locale.US)
        val cookie = Cookie.Builder()
            .name(DATADOME)
            .value(value)
            .domain("soundcloud.com")
            .path("/")
            .expiresAt(expiresAt)
            .secure()
            .build()
        store[keyOf(cookie, normalizedHost)] = Entry(cookie, normalizedHost)
        persist()
    }

    /** Raw cookie string for a URL, like WebView CookieManager.getCookie(url). */
    fun cookieHeader(url: String): String? {
        val httpUrl = url.toHttpUrlOrNull() ?: return null
        return loadForRequest(httpUrl).joinToString("; ") { "${it.name}=${it.value}" }
            .takeIf { it.isNotBlank() }
    }

    fun clear() {
        store.clear()
        persist()
    }
}
