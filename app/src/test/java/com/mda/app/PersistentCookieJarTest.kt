package com.mda.app

import android.content.SharedPreferences
import com.mda.app.data.network.PersistentCookieJar
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersistentCookieJarTest {

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private val removals = mutableSetOf<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply {
                if (key != null) pending[key] = values?.toSet()
            }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
            override fun remove(key: String?) = apply { if (key != null) removals.add(key) }
            override fun clear() = apply { clearAll = true }
            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearAll) data.clear()
                removals.forEach { data.remove(it) }
                data.putAll(pending)
            }
        }
    }

    @Test
    fun persistsSessionCookieAcrossInstances() {
        val prefs = InMemorySharedPreferences()
        val url = "http://192.168.0.222:5050/api/auth/login".toHttpUrl()
        val expiresAt = System.currentTimeMillis() + 86_400_000L

        val jar1 = PersistentCookieJar(prefs)
        val cookie = Cookie.Builder()
            .name("mda_session")
            .value("signed.token123")
            .domain("192.168.0.222")
            .path("/")
            .httpOnly()
            .expiresAt(expiresAt)
            .build()
        jar1.saveFromResponse(url, listOf(cookie))

        val jar2 = PersistentCookieJar(prefs)
        val loaded = jar2.loadForRequest("http://192.168.0.222:5050/api/episodes/10/audio".toHttpUrl())
        assertEquals(1, loaded.size)
        assertEquals("mda_session", loaded[0].name)
        assertEquals("signed.token123", loaded[0].value)
    }

    @Test
    fun ignoresExpiredCookieAndClearsOnLogout() {
        val prefs = InMemorySharedPreferences()
        val url = "http://192.168.0.222:5050/api/auth/login".toHttpUrl()
        val jar = PersistentCookieJar(prefs)

        val valid = Cookie.Builder()
            .name("mda_session")
            .value("valid")
            .domain("192.168.0.222")
            .path("/")
            .expiresAt(System.currentTimeMillis() + 60_000L)
            .build()
        val expired = Cookie.Builder()
            .name("old_cookie")
            .value("stale")
            .domain("192.168.0.222")
            .path("/")
            .expiresAt(System.currentTimeMillis() - 10_000L)
            .build()
        jar.saveFromResponse(url, listOf(valid, expired))
        assertEquals(listOf("mda_session"), jar.loadForRequest(url).map { it.name })

        jar.clear()
        assertTrue(jar.loadForRequest(url).isEmpty())
        assertTrue(PersistentCookieJar(prefs).loadForRequest(url).isEmpty())
    }

    @Test
    fun doesNotLeakCookieToDifferentHost() {
        val prefs = InMemorySharedPreferences()
        val jar = PersistentCookieJar(prefs)
        val cookie = Cookie.Builder()
            .name("mda_session")
            .value("secret")
            .domain("192.168.0.222")
            .path("/")
            .expiresAt(System.currentTimeMillis() + 60_000L)
            .build()
        jar.saveFromResponse("http://192.168.0.222:5050/api/auth/login".toHttpUrl(), listOf(cookie))

        assertTrue(jar.loadForRequest("http://example.com/api/test".toHttpUrl()).isEmpty())
    }

    @Test
    fun emptyCookieValueRemovesStoredCookie() {
        val prefs = InMemorySharedPreferences()
        val url = "http://192.168.0.222:5050/api/auth/logout".toHttpUrl()
        val jar = PersistentCookieJar(prefs)
        val setCookie = Cookie.Builder()
            .name("mda_session")
            .value("abc")
            .domain("192.168.0.222")
            .path("/")
            .expiresAt(System.currentTimeMillis() + 60_000L)
            .build()
        jar.saveFromResponse(url, listOf(setCookie))
        assertEquals(1, jar.loadForRequest(url).size)

        val cleared = Cookie.Builder()
            .name("mda_session")
            .value("")
            .domain("192.168.0.222")
            .path("/")
            .expiresAt(System.currentTimeMillis() + 60_000L)
            .build()
        jar.saveFromResponse(url, listOf(cleared))
        assertTrue(jar.loadForRequest(url).isEmpty())
    }
}
