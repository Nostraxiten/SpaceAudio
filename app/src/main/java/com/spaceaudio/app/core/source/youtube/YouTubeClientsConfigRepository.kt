package com.spaceaudio.app.core.source.youtube

import android.content.Context
import android.util.Log
import com.spaceaudio.app.data.settings.AppSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class YouTubeClientsConfigRepository(context: Context) {
    private val appContext = context.applicationContext
    private val settings = AppSettingsRepository(appContext)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()

    suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(CONFIG_URL)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "YouTube hotfix config HTTP ${response.code}; cached/default config remains active")
                    return@withContext false
                }
                val json = response.body?.string().orEmpty()
                val saved = settings.cacheYouTubeClients(json)
                if (!saved) Log.w(TAG, "Rejected invalid YouTube hotfix config; cached/default config remains active")
                saved
            }
        } catch (error: Exception) {
            Log.i(TAG, "YouTube hotfix config unavailable; using cached/default clients", error)
            false
        }
    }

    companion object {
        private const val TAG = "YtClientsConfig"
        const val CONFIG_URL = "https://raw.githubusercontent.com/Nostraxiten/SpaceAudio/main/config/youtube_clients.json"
    }
}
