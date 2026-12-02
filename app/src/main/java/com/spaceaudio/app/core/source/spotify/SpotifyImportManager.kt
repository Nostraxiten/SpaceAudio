package com.spaceaudio.app.core.source.spotify

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.chaquo.python.Python
import com.spaceaudio.app.BuildConfig
import com.spaceaudio.app.core.PythonRuntime
import com.spaceaudio.app.data.settings.AppSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.Normalizer
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import java.util.concurrent.atomic.AtomicBoolean

data class SongMetadata(
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long?,
    val coverUrl: String?
)

data class YouTubeCandidate(
    val url: String,
    val title: String,
    val artist: String,
    val durationMs: Long?,
    val uploader: String = "",
    val thumbnailUrl: String? = null
)

data class SpotifyImportResolution(
    val spotifyUrl: String,
    val metadata: SongMetadata,
    val youtubeCandidate: YouTubeCandidate,
    val metadataSource: String,
    val confidence: Double,
    val youtubeCandidates: List<YouTubeCandidate> = listOf(youtubeCandidate)
)

interface MetadataProvider {
    val providerName: String
    suspend fun getTrackMetadata(trackUrl: String): Result<SongMetadata>
}

class SpotifyMetadataProvider(
    private val clientId: String,
    private val clientSecret: String,
    private val http: OkHttpClient = defaultClient()
) : MetadataProvider {
    override val providerName = "Spotify"
    private val tokenMutex = Mutex()
    private var accessToken: String? = null
    private var tokenExpiresAtMs: Long = 0L

    override suspend fun getTrackMetadata(trackUrl: String): Result<SongMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            require(clientId.isNotBlank() && clientSecret.isNotBlank()) { "Spotify API credentials are not configured" }
            val trackId = extractSpotifyTrackId(trackUrl) ?: error("La URL no es una canción de Spotify válida")
            val token = tokenMutex.withLock { getAccessToken() }
            val request = Request.Builder()
                .url("https://api.spotify.com/v1/tracks/" + trackId)
                .header("Authorization", "Bearer " + token)
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Spotify API HTTP " + response.code)
                val json = JSONObject(response.body?.string().orEmpty())
                val artists = json.optJSONArray("artists") ?: JSONArray()
                val artist = (0 until artists.length()).mapNotNull { artists.optJSONObject(it)?.optString("name")?.takeIf(String::isNotBlank) }.joinToString(", ")
                val album = json.optJSONObject("album")
                val images = album?.optJSONArray("images")
                SongMetadata(
                    title = json.optString("name").takeIf(String::isNotBlank) ?: error("Spotify no devolvió el título"),
                    artist = artist.ifBlank { "Artista desconocido" },
                    album = album?.optString("name")?.takeIf(String::isNotBlank),
                    durationMs = json.optLong("duration_ms").takeIf { it > 0L },
                    coverUrl = images?.optJSONObject(0)?.optString("url")?.takeIf(String::isNotBlank)
                )
            }
        }
    }

    private fun getAccessToken(): String {
        if (!accessToken.isNullOrBlank() && System.currentTimeMillis() < tokenExpiresAtMs) return accessToken!!
        val credentials = Base64.encodeToString("$clientId:$clientSecret".toByteArray(), Base64.NO_WRAP)
        val request = Request.Builder()
            .url("https://accounts.spotify.com/api/token")
            .header("Authorization", "Basic " + credentials)
            .post(FormBody.Builder().add("grant_type", "client_credentials").build())
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Spotify OAuth HTTP " + response.code)
            val json = JSONObject(response.body?.string().orEmpty())
            val token = json.optString("access_token").takeIf(String::isNotBlank) ?: error("Spotify no devolvió un token")
            val lifetime = json.optLong("expires_in", 3600L).coerceAtLeast(60L)
            accessToken = token
            tokenExpiresAtMs = System.currentTimeMillis() + lifetime * 1000L - 30_000L
            return token
        }
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()

        fun extractSpotifyTrackId(url: String): String? {
            val clean = url.trim()
            if (clean.startsWith("spotify:track:")) return clean.removePrefix("spotify:track:").takeIf { it.matches(Regex("[A-Za-z0-9]{10,32}")) }
            val uri = runCatching { Uri.parse(clean) }.getOrNull() ?: return null
            if (uri.scheme !in setOf("https", "http") || uri.host?.lowercase() !in setOf("open.spotify.com", "www.open.spotify.com")) return null
            val segments = uri.pathSegments
            if (segments.size < 2 || segments[0] != "track") return null
            return segments[1].takeIf { it.matches(Regex("[A-Za-z0-9]{10,32}")) }
        }
    }
}

class OdesliMetadataProvider(
    private val http: OkHttpClient = SpotifyMetadataProvider.defaultClient()
) : MetadataProvider {
    override val providerName = "song.link"

    override suspend fun getTrackMetadata(trackUrl: String): Result<SongMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            require(SpotifyMetadataProvider.extractSpotifyTrackId(trackUrl) != null) { "La URL debe apuntar a una canción de Spotify" }
            val encodedUrl = URLEncoder.encode(trackUrl, Charsets.UTF_8.name())
            val request = Request.Builder().url("https://api.song.link/v1-alpha.1/links?url=" + encodedUrl).build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("song.link HTTP " + response.code)
                val root = JSONObject(response.body?.string().orEmpty())
                val platform = root.optJSONObject("linksByPlatform")?.optJSONObject("spotify")
                val entityId = platform?.optString("entityUniqueId")?.takeIf(String::isNotBlank)
                    ?: root.optString("entityUniqueId").takeIf(String::isNotBlank)
                    ?: error("song.link no encontró la canción")
                val entity = root.optJSONObject("entitiesByUniqueId")?.optJSONObject(entityId)
                    ?: error("song.link devolvió una respuesta sin metadatos de canción")
                SongMetadata(
                    title = entity.optString("title").takeIf(String::isNotBlank) ?: error("Falta el título"),
                    artist = entity.optString("artistName").ifBlank { "Artista desconocido" },
                    album = entity.optString("albumName").takeIf(String::isNotBlank),
                    durationMs = readDurationMs(entity),
                    coverUrl = entity.optString("thumbnailUrl").takeIf(String::isNotBlank)
                )
            }
        }
    }
}

object YouTubeMatchScorer {
    data class Score(
        val candidate: YouTubeCandidate,
        val total: Double,
        val durationDeltaMs: Long?,
        val titleSimilarity: Double,
        val artistSimilarity: Double
    )

    fun rank(metadata: SongMetadata, candidates: List<YouTubeCandidate>): List<Score> = candidates.mapNotNull { candidate ->
        val titleScore = similarity(metadata.title, candidate.title)
        // Artist/channel data is inconsistent on gameplay uploads and Shorts, so it
        // only nudges a close tie. Track title and duration drive the match.
        val artistScore = if (metadata.artist.isBlank() || candidate.artist.isBlank()) 0.5 else similarity(metadata.artist, candidate.artist)
        val delta = if (metadata.durationMs != null && candidate.durationMs != null) abs(metadata.durationMs - candidate.durationMs) else null
        // Never allow an artist/channel name to rescue a different song title.
        val titleMatches = titleScore >= 0.36
        val durationMatches = delta == null || metadata.durationMs == null ||
            delta <= maxOf(10_000L, (metadata.durationMs * 0.12).toLong())
        if (!titleMatches || !durationMatches) return@mapNotNull null

        val durationScore = delta?.let { (1.0 - it.toDouble() / maxOf(10_000L, (metadata.durationMs!! * 0.12).toLong())).coerceIn(0.0, 1.0) }
        val score = if (durationScore != null) {
            titleScore * 0.60 + durationScore * 0.36 + artistScore * 0.04
        } else {
            titleScore * 0.92 + artistScore * 0.08
        }
        Score(candidate, score, delta, titleScore, artistScore)
    }.sortedByDescending { it.total }

    private fun similarity(a: String, b: String): Double {
        val left = tokens(a)
        val right = tokens(b)
        if (left.isEmpty() || right.isEmpty()) return 0.0
        val overlap = left.intersect(right).size.toDouble()
        val tokenScore = overlap / left.union(right).size
        val containment = if (normalize(b).contains(normalize(a)) || normalize(a).contains(normalize(b))) 0.25 else 0.0
        return (tokenScore + containment).coerceAtMost(1.0)
    }

    private fun tokens(value: String): Set<String> = normalize(value)
        .split(Regex("[^a-z0-9]+"))
        .filter { it.length > 1 && it !in setOf("official", "audio", "video", "lyrics", "visualizer", "topic") }
        .toSet()

    private fun normalize(value: String): String = Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
}

private fun readDurationMs(entity: JSONObject): Long? {
    listOf("durationMs", "duration_ms", "trackDurationMs").forEach { key ->
        entity.optLong(key, 0L).takeIf { it > 0L }?.let { return it }
    }
    listOf("duration", "durationSeconds", "trackDuration").forEach { key ->
        val value = entity.optDouble(key, 0.0)
        if (value > 0.0) return if (value >= 100_000.0) value.toLong() else (value * 1000.0).toLong()
    }
    return null
}

class SpotifyImportManager(context: Context) {
    private val cancelled = AtomicBoolean(false)
    fun cancelCurrent() { cancelled.set(true) }
    private val appContext = context.applicationContext
    private val settings = AppSettingsRepository(appContext)
    private val fallbackHttp = SpotifyMetadataProvider.defaultClient()
    private val metadataProviders: List<MetadataProvider> = listOf(
        SpotifyMetadataProvider(BuildConfig.SPOTIFY_CLIENT_ID, BuildConfig.SPOTIFY_CLIENT_SECRET),
        OdesliMetadataProvider()
    )

    suspend fun resolve(trackUrl: String): Result<SpotifyImportResolution> = withContext(Dispatchers.IO) {
        cancelled.set(false)
        if (SpotifyMetadataProvider.extractSpotifyTrackId(trackUrl) == null) {
            return@withContext Result.failure(IllegalArgumentException("Pega una URL de una canción de Spotify."))
        }
        var metadata: SongMetadata? = null
        var source = ""
        val providerErrors = mutableListOf<String>()
        for (provider in metadataProviders) {
            val result = provider.getTrackMetadata(trackUrl)
            if (result.isSuccess) {
                metadata = result.getOrThrow()
                source = provider.providerName
                break
            }
            providerErrors += provider.providerName + ": " + (result.exceptionOrNull()?.message ?: "error desconocido")
        }
        if (metadata == null) {
            val oembed = fetchSpotifyOEmbed(trackUrl)
            if (oembed != null) {
                metadata = oembed
                source = "YouTube metadata fallback"
            }
        }
        val song = metadata ?: return@withContext Result.failure(
            IllegalStateException("No se pudieron leer los metadatos de Spotify ni recuperar el título para buscar en YouTube. ${providerErrors.joinToString(" · ")}")
        )
        try {
            PythonRuntime.ensureStarted(appContext)
            val clients = settings.youtubeClients()
            // Search by exact song title first; artist is only a final scoring tie-breaker.
            val query = song.title
            val searchJson = Python.getInstance().getModule("youtube_downloader")
                .callAttr("search_youtube", query, clients, 5, cancelled).toString()
            if (cancelled.get()) throw kotlinx.coroutines.CancellationException("Búsqueda cancelada")
            val candidates = parseCandidates(searchJson)
            val ranked = YouTubeMatchScorer.rank(song, candidates)
            val best = ranked.firstOrNull()
                ?: error("YouTube no encontró resultados para esta canción")
            val match = best.candidate
            val finalMetadata = song.copy(
                artist = song.artist.ifBlank { match.artist.ifBlank { "Artista desconocido" } }
            )
            Result.success(SpotifyImportResolution(trackUrl, finalMetadata, match, source, best.total, ranked.map { it.candidate }))
        } catch (error: Exception) {
            if (cancelled.get()) throw kotlinx.coroutines.CancellationException("Búsqueda cancelada")
            Result.failure(IllegalStateException("Se encontraron los metadatos con $source, pero no se pudo localizar el audio en YouTube: ${error.message}", error))
        }
    }

    private suspend fun fetchSpotifyOEmbed(trackUrl: String): SongMetadata? = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(trackUrl, Charsets.UTF_8.name())
            val request = Request.Builder().url("https://open.spotify.com/oembed?url=" + encoded).build()
            fallbackHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val json = JSONObject(response.body?.string().orEmpty())
                val title = json.optString("title").takeIf(String::isNotBlank) ?: return@use null
                SongMetadata(
                    title = title,
                    artist = "",
                    album = null,
                    durationMs = null,
                    coverUrl = json.optString("thumbnail_url").takeIf(String::isNotBlank)
                )
            }
        }.getOrNull()
    }

    private fun parseCandidates(json: String): List<YouTubeCandidate> {
        val array = JSONArray(json)
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id")
            val url = item.optString("url").ifBlank { id.takeIf(String::isNotBlank)?.let { "https://www.youtube.com/watch?v=" + it }.orEmpty() }
            if (!url.startsWith("https://www.youtube.com/") || item.optString("title").isBlank()) return@mapNotNull null
            YouTubeCandidate(url, item.optString("title"), item.optString("artist"), item.optLong("durationMs").takeIf { it > 0L },
                item.optString("uploader"), item.optString("thumbnailUrl").takeIf(String::isNotBlank))
        }.take(5)
    }
}
