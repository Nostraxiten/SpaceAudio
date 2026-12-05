package com.spaceaudio.app.core.source.youtube

import android.content.Context
import com.chaquo.python.Python
import com.spaceaudio.app.core.PythonRuntime
import com.spaceaudio.app.data.settings.AppSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

data class YouTubePlaylistItem(
    val id: String,
    val url: String,
    val title: String,
    val author: String,
    val durationMs: Long,
    val thumbnailUrl: String
)

data class YouTubePlaylistResult(
    val title: String,
    val author: String,
    val playlistUrl: String,
    val items: List<YouTubePlaylistItem>
)

class YouTubePlaylistExtractor(context: Context) {
    private val appContext = context.applicationContext
    private val appSettings = AppSettingsRepository(appContext)
    private val cancelled = AtomicBoolean(false)

    fun cancel() {
        cancelled.set(true)
    }

    suspend fun extract(url: String, limit: Int = 200): Result<YouTubePlaylistResult> = withContext(Dispatchers.IO) {
        cancelled.set(false)
        try {
            val playlistId = YouTubeUrlParser.extractPlaylistId(url)
            val targetUrl = if (playlistId != null) {
                YouTubeUrlParser.normalizePlaylistUrl(playlistId)
            } else {
                url.trim()
            }

            PythonRuntime.ensureStarted(appContext)
            val youtubeClients = appSettings.youtubeClients()
            val rawJson = Python.getInstance()
                .getModule("youtube_downloader")
                .callAttr("extract_youtube_playlist", targetUrl, youtubeClients, limit, cancelled)
                .toString()

            val root = JSONObject(rawJson)
            val itemsArray = root.optJSONArray("items")
            val items = buildList {
                if (itemsArray != null) {
                    for (i in 0 until itemsArray.length()) {
                        val obj = itemsArray.optJSONObject(i) ?: continue
                        val id = obj.optString("id", "").trim()
                        val itemUrl = obj.optString("url", "").trim()
                        if (id.isBlank() || itemUrl.isBlank()) continue
                        add(
                            YouTubePlaylistItem(
                                id = id,
                                url = itemUrl,
                                title = obj.optString("title", "YouTube Audio ($id)"),
                                author = obj.optString("author", "YouTube"),
                                durationMs = obj.optLong("durationMs", 0L),
                                thumbnailUrl = obj.optString("thumbnailUrl", YouTubeUrlParser.getThumbnailUrl(id))
                            )
                        )
                    }
                }
            }
            if (items.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("La lista de YouTube no contiene canciones disponibles."))
            }
            Result.success(
                YouTubePlaylistResult(
                    title = root.optString("title", "Lista de YouTube"),
                    author = root.optString("author", "YouTube"),
                    playlistUrl = root.optString("playlistUrl", targetUrl),
                    items = items
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (cancelled.get()) {
                Result.failure(CancellationException("Búsqueda cancelada"))
            } else {
                Result.failure(IllegalStateException(e.message ?: "No se pudo leer la lista de YouTube.", e))
            }
        }
    }
}
