package com.spaceaudio.app.core.source.tiktok

import android.content.Context
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import com.spaceaudio.app.core.source.AudioMetadata
import com.spaceaudio.app.core.source.AudioResult
import com.spaceaudio.app.core.source.AudioSourceProvider
import com.spaceaudio.app.core.source.DownloadProgress
import com.spaceaudio.app.core.source.DownloadStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * TikTok audio source provider.
 *
 * Downloads the raw TikTok CDN stream via yt-dlp (which does not contain
 * the TikTok app's end-card watermark sound) and strips any video track
 * with FFmpegKit to produce a clean local MP3 file.
 */
class TikTokAudioSourceProvider(
    private val context: Context
) : AudioSourceProvider {

    override val providerId: String = "tiktok"
    override val displayName: String = "TikTok"

    private val applicationContext = context.applicationContext

    override fun canHandle(url: String): Boolean {
        return TikTokUrlParser.isTikTokUrl(url)
    }

    override fun normalizeUrl(url: String): String {
        return TikTokUrlParser.normalize(url)
    }

    private fun ensurePythonStarted() {
        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(applicationContext))
        }
    }

    override suspend fun analyze(url: String): Result<AudioMetadata> = withContext(Dispatchers.IO) {
        if (!canHandle(url)) {
            return@withContext Result.failure(IllegalArgumentException("Not a valid TikTok URL"))
        }

        val normalized = normalizeUrl(url)
        try {
            ensurePythonStarted()
            val resultJson = Python.getInstance()
                .getModule("youtube_downloader")
                .callAttr("analyze_url", normalized)
                .toString()

            val json = JSONObject(resultJson)
            val title = json.optString("title", "").ifBlank { "TikTok Audio" }
            val author = json.optString("author", "").ifBlank { "TikTok Creator" }
            val durationMs = json.optLong("durationMs", 0L)
            val thumbnailUrl = json.optString("thumbnailUrl", "").ifBlank { null }

            Result.success(
                AudioMetadata(
                    title = title,
                    author = author,
                    durationMs = durationMs,
                    thumbnailUrl = thumbnailUrl,
                    originalUrl = normalized,
                    sourceProvider = providerId,
                    mimeType = "audio/mpeg"
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "No se pudo analizar el enlace de TikTok: ${e.message?.take(180)}",
                    e
                )
            )
        }
    }

    override suspend fun obtainAudio(
        url: String,
        customTitle: String?,
        destinationDirectory: File,
        onProgress: (DownloadProgress) -> Unit
    ): Result<AudioResult> = withContext(Dispatchers.IO) {
        if (!canHandle(url)) {
            return@withContext Result.failure(IllegalArgumentException("Not a valid TikTok URL"))
        }

        val normalized = normalizeUrl(url)
        try {
            ensurePythonStarted()

            onProgress(
                DownloadProgress(
                    stage = DownloadStage.DOWNLOADING_AUDIO,
                    progressPercent = 0.2f,
                    message = "Descargando audio de TikTok (sin marca de agua)..."
                )
            )

            val temporaryDirectory = File(destinationDirectory, ".yt-dlp")
            temporaryDirectory.mkdirs()

            val resultJson = Python.getInstance()
                .getModule("youtube_downloader")
                .callAttr("download_audio", normalized, temporaryDirectory.absolutePath)
                .toString()

            val result = JSONObject(resultJson)
            val sourceFile = File(result.getString("path"))
            if (!sourceFile.isFile || sourceFile.length() == 0L) {
                throw IllegalStateException("TikTok devolvió un archivo vacío o inaccesible.")
            }

            val title = customTitle?.takeIf { it.isNotBlank() }
                ?: result.optString("title", "").ifBlank { "TikTok Audio" }
            val author = result.optString("author", "").ifBlank { "TikTok Creator" }
            val durationMs = result.optLong("durationMs", 0L)
            val thumbnailUrl = result.optString("thumbnailUrl", "").ifBlank { null }

            val outputFile = uniqueOutputFile(
                destinationDirectory,
                AudioMetadata.sanitizeFilename("$author - $title.mp3")
            )

            onProgress(
                DownloadProgress(
                    stage = DownloadStage.FINALIZING,
                    progressPercent = 0.75f,
                    message = "Extrayendo audio MP3 limpio..."
                )
            )

            val ffmpegCmd = buildString {
                append("-y ")
                append("-i ${quote(sourceFile)} ")
                append("-vn ")
                append("-codec:a libmp3lame ")
                append("-qscale:a 2 ")
                append("-id3v2_version 3 ")
                append("-metadata title=${quoteValue(title)} ")
                append("-metadata artist=${quoteValue(author)} ")
                append("-metadata album=SpaceAudio ")
                append(quote(outputFile))
            }

            val session = FFmpegKit.execute(ffmpegCmd)
            if (!ReturnCode.isSuccess(session.returnCode) || !outputFile.isFile || outputFile.length() == 0L) {
                throw IllegalStateException(
                    "FFmpeg no pudo convertir el audio de TikTok a MP3 (código ${session.returnCode})."
                )
            }

            sourceFile.delete()

            val metadata = AudioMetadata(
                title = title,
                author = author,
                durationMs = durationMs,
                thumbnailUrl = thumbnailUrl,
                originalUrl = normalized,
                sourceProvider = providerId,
                mimeType = "audio/mpeg"
            )

            Result.success(
                AudioResult(
                    file = outputFile,
                    metadata = metadata,
                    durationMs = durationMs,
                    sizeBytes = outputFile.length(),
                    mimeType = "audio/mpeg"
                )
            )
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private fun uniqueOutputFile(directory: File, filename: String): File {
        val candidate = File(directory, filename)
        if (!candidate.exists()) return candidate
        val base = filename.removeSuffix(".mp3")
        var index = 1
        while (true) {
            val next = File(directory, "${base}_$index.mp3")
            if (!next.exists()) return next
            index++
        }
    }

    private fun quote(file: File): String = "'${file.absolutePath.replace("'", "'\\''")}'"

    private fun quoteValue(value: String): String = "'${value.replace("'", "'\\''")}'"
}
