package com.mda.app.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.mda.app.data.model.PendingProgressEntry
import com.mda.app.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "mda_preferences")

@Singleton
class AppPreferences @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gson: Gson,
) {
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val useMiniPlayerKey = booleanPreferencesKey("use_mini_player")
    private val pendingProgressKey = stringPreferencesKey("pending_progress_json")
    private val pendingListType = object : TypeToken<Map<String, PendingProgressEntry>>() {}.type

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        ThemeMode.fromStorage(prefs[themeModeKey])
    }

    val useMiniPlayer: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[useMiniPlayerKey] ?: true
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[themeModeKey] = mode.storageValue
        }
    }

    suspend fun setUseMiniPlayer(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[useMiniPlayerKey] = enabled
        }
    }

    suspend fun getPendingProgress(): Map<String, PendingProgressEntry> {
        val raw = context.dataStore.data.first()[pendingProgressKey] ?: return emptyMap()
        return runCatching {
            gson.fromJson<Map<String, PendingProgressEntry>>(raw, pendingListType)
        }.getOrNull().orEmpty()
    }

    suspend fun putPendingProgress(entry: PendingProgressEntry) {
        context.dataStore.edit { prefs ->
            val current = runCatching {
                gson.fromJson<Map<String, PendingProgressEntry>>(prefs[pendingProgressKey], pendingListType)
            }.getOrNull().orEmpty().toMutableMap()
            current[entry.key] = entry
            prefs[pendingProgressKey] = gson.toJson(current)
        }
    }

    suspend fun removePendingProgress(key: String) {
        context.dataStore.edit { prefs ->
            val current = runCatching {
                gson.fromJson<Map<String, PendingProgressEntry>>(prefs[pendingProgressKey], pendingListType)
            }.getOrNull().orEmpty().toMutableMap()
            if (current.remove(key) != null) {
                prefs[pendingProgressKey] = gson.toJson(current)
            }
        }
    }

    suspend fun clearPendingProgress() {
        context.dataStore.edit { prefs ->
            prefs.remove(pendingProgressKey)
        }
    }
}
