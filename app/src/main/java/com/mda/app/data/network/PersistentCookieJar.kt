package com.mda.app.data.network

import android.content.SharedPreferences
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

class PersistentCookieJar(
    private val prefs: SharedPreferences,
) : CookieJar {

    private val cookieStore = ConcurrentHashMap<String, MutableMap<String, Cookie>>()

    init {
        loadFromPrefs()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val hostCookies = cookieStore.getOrPut(url.host) { ConcurrentHashMap() }
        val now = System.currentTimeMillis()
        for (cookie in cookies) {
            if (cookie.expiresAt < now || cookie.value.isEmpty()) {
                hostCookies.remove(cookieKey(cookie))
            } else {
                hostCookies[cookieKey(cookie)] = cookie
            }
        }
        persistToPrefs()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val result = mutableListOf<Cookie>()
        var changed = false
        for ((host, cookiesMap) in cookieStore) {
            if (!url.host.equals(host, ignoreCase = true) &&
                !url.host.endsWith(".$host", ignoreCase = true)
            ) {
                continue
            }
            val iterator = cookiesMap.entries.iterator()
            while (iterator.hasNext()) {
                val cookie = iterator.next().value
                if (cookie.expiresAt < now) {
                    iterator.remove()
                    changed = true
                } else if (cookie.matches(url)) {
                    result.add(cookie)
                }
            }
        }
        if (changed) {
            persistToPrefs()
        }
        return result
    }

    fun clear() {
        cookieStore.clear()
        prefs.edit().remove(KEY_COOKIES).apply()
    }

    private fun cookieKey(cookie: Cookie): String = "${cookie.name}|${cookie.domain}|${cookie.path}"

    private fun persistToPrefs() {
        val serialized = buildSet {
            for ((host, cookiesMap) in cookieStore) {
                for (cookie in cookiesMap.values) {
                    add(
                        listOf(
                            host,
                            cookie.name,
                            cookie.value,
                            cookie.domain,
                            cookie.path,
                            cookie.expiresAt.toString(),
                            cookie.secure.toString(),
                            cookie.httpOnly.toString(),
                        ).joinToString(SEP),
                    )
                }
            }
        }
        prefs.edit().putStringSet(KEY_COOKIES, serialized).apply()
    }

    private fun loadFromPrefs() {
        val entries = prefs.getStringSet(KEY_COOKIES, emptySet()).orEmpty()
        val now = System.currentTimeMillis()
        for (raw in entries) {
            val parts = raw.split(SEP)
            if (parts.size < 8) continue
            val host = parts[0]
            val expiresAt = parts[5].toLongOrNull() ?: continue
            if (expiresAt < now) continue
            val builder = Cookie.Builder()
                .name(parts[1])
                .value(parts[2])
                .domain(parts[3])
                .path(parts[4])
                .expiresAt(expiresAt)
            if (parts[6].toBooleanStrictOrNull() == true) builder.secure()
            if (parts[7].toBooleanStrictOrNull() == true) builder.httpOnly()
            val cookie = runCatching { builder.build() }.getOrNull() ?: continue
            cookieStore.getOrPut(host) { ConcurrentHashMap() }[cookieKey(cookie)] = cookie
        }
    }

    companion object {
        private const val KEY_COOKIES = "mda_session_cookies"
        private const val SEP = "\u001F"
    }
}
