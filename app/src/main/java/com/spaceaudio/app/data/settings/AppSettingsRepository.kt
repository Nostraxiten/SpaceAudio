package com.spaceaudio.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.spaceAudioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "spaceaudio_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

enum class UpdateCheckFrequency { EVERY_OPEN, EVERY_24_HOURS }

data class UpdateSettings(
    val autoCheck: Boolean = true,
    val frequency: UpdateCheckFrequency = UpdateCheckFrequency.EVERY_24_HOURS,
    val lastCheckEpochMs: Long = 0L
)

object YouTubeClientsConfig {
    val defaults = listOf("ios", "mweb", "web_creator", "android_creator", "android_vr", "android")
    private val allowed = defaults.toSet()

    fun parse(json: String?): List<String>? = runCatching {
        val root = JSONObject(json ?: return null)
        val raw = root.optJSONArray("clients") ?: return null
        val parsed = (0 until raw.length()).map { raw.optString(it).trim().lowercase() }
        if (parsed.isEmpty() || parsed.any { it !in allowed }) return null
        parsed.distinct().takeIf { it.isNotEmpty() }
    }.getOrNull()
}

class AppSettingsRepository(context: Context) {
    private val store = context.applicationContext.spaceAudioDataStore
    private val autoCheckKey = booleanPreferencesKey("update_auto_check")
    private val frequencyKey = stringPreferencesKey("update_frequency")
    private val lastCheckKey = longPreferencesKey("update_last_check")
    private val youtubeClientsKey = stringPreferencesKey("youtube_clients_json")
    private val downloadIdKey = longPreferencesKey("update_download_id")
    private val pendingReleaseKey = stringPreferencesKey("update_pending_release")

    val updateSettings: Flow<UpdateSettings> = store.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { preferences ->
            UpdateSettings(
                autoCheck = preferences[autoCheckKey] ?: true,
                frequency = runCatching { UpdateCheckFrequency.valueOf(preferences[frequencyKey] ?: "EVERY_24_HOURS") }
                    .getOrDefault(UpdateCheckFrequency.EVERY_24_HOURS),
                lastCheckEpochMs = preferences[lastCheckKey] ?: 0L
            )
        }

    suspend fun currentUpdateSettings(): UpdateSettings = updateSettings.first()

    suspend fun updateAutoCheck(enabled: Boolean) {
        store.edit { it[autoCheckKey] = enabled }
    }

    suspend fun updateFrequency(frequency: UpdateCheckFrequency) {
        store.edit { it[frequencyKey] = frequency.name }
    }

    suspend fun markUpdateCheck(timeMs: Long = System.currentTimeMillis()) {
        store.edit { it[lastCheckKey] = timeMs }
    }

    suspend fun youtubeClients(): List<String> {
        val cached = store.data.catch { emit(emptyPreferences()) }.map { YouTubeClientsConfig.parse(it[youtubeClientsKey]) }.first()
        return cached ?: YouTubeClientsConfig.defaults
    }

    suspend fun cacheYouTubeClients(json: String): Boolean {
        val valid = YouTubeClientsConfig.parse(json) ?: return false
        val normalized = JSONObject().put("clients", JSONArray(valid)).toString()
        store.edit { it[youtubeClientsKey] = normalized }
        return true
    }

    suspend fun pendingDownloadId(): Long? = store.data.catch { emit(emptyPreferences()) }.map { it[downloadIdKey] }.first()

    suspend fun setPendingDownloadId(id: Long?) {
        store.edit { preferences ->
            if (id == null) {
                preferences.remove(downloadIdKey)
                preferences.remove(pendingReleaseKey)
            } else preferences[downloadIdKey] = id
        }
    }

    suspend fun setPendingRelease(json: String?) {
        store.edit { preferences -> if (json == null) preferences.remove(pendingReleaseKey) else preferences[pendingReleaseKey] = json }
    }

    suspend fun pendingReleaseJson(): String? = store.data.catch { emit(emptyPreferences()) }.map { it[pendingReleaseKey] }.first()
}
