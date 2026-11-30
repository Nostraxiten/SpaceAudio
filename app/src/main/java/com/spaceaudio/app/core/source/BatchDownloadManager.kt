package com.spaceaudio.app.core.source

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.spaceaudio.app.core.source.tiktok.TikTokUrlParser
import com.spaceaudio.app.core.source.youtube.YouTubeUrlParser
import com.spaceaudio.app.data.local.entity.TrackEntity
import com.spaceaudio.app.data.repository.AudioRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BatchFailureItem(
    val url: String,
    val reason: String
)

data class BatchDownloadState(
    val isRunning: Boolean = false,
    val totalCount: Int = 0,
    val currentIndex: Int = 0,
    val currentUrl: String = "",
    val succeededTracks: List<TrackEntity> = emptyList(),
    val skippedCount: Int = 0,
    val failedItems: List<BatchFailureItem> = emptyList(),
    val completed: Boolean = false
)

/**
 * Application-scoped manager for sequential batch downloads.
 * Runs independently of any UI screen/ViewModel and keeps a ForegroundService + WakeLock active
 * so downloads continue uninterrupted when the screen turns off or the user switches apps.
 */
class BatchDownloadManager(
    context: Context,
    private val audioRepository: AudioRepository
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    private val _state = MutableStateFlow(BatchDownloadState())
    val state: StateFlow<BatchDownloadState> = _state.asStateFlow()

    fun startBatch(urls: List<String>, targetFolder: String = "Downloads") {
        if (urls.isEmpty() || _state.value.isRunning) return

        val previousFailures = _state.value.failedItems

        _state.value = BatchDownloadState(
            isRunning = true,
            totalCount = urls.size,
            currentIndex = 0,
            currentUrl = "Iniciando descarga en segundo plano...",
            failedItems = previousFailures
        )

        // Start foreground service + WakeLock so Android won't throttle or pause with screen off
        try {
            val intent = Intent(appContext, DownloadForegroundService::class.java)
            ContextCompat.startForegroundService(appContext, intent)
        } catch (_: Exception) {
        }

        activeJob = scope.launch {
            val existingUrls = audioRepository.getExistingOriginalUrls().toMutableSet()
            existingUrls.toList().forEach { existing ->
                normalizeSourceUrl(existing)?.let(existingUrls::add)
            }
            val succeeded = mutableListOf<TrackEntity>()
            val failed = mutableListOf<BatchFailureItem>()
            var skippedCount = 0

            try {
                for ((index, url) in urls.withIndex()) {
                    val normalizedUrl = normalizeSourceUrl(url) ?: url.trim()

                    if (url in existingUrls || normalizedUrl in existingUrls) {
                        skippedCount++
                        _state.update {
                            it.copy(
                                currentIndex = index + 1,
                                currentUrl = "Saltada (ya existe): $url",
                                skippedCount = skippedCount
                            )
                        }
                        continue
                    }

                    _state.update {
                        it.copy(
                            currentIndex = index + 1,
                            currentUrl = url
                        )
                    }

                    val result = audioRepository.importAudio(
                        url = url,
                        customTitle = null,
                        targetFolder = targetFolder,
                        onProgress = {}
                    )

                    result.onSuccess { track ->
                        succeeded.add(track)
                        existingUrls.add(url)
                        existingUrls.add(normalizedUrl)
                        track.originalUrl?.let { existingUrls.add(it) }
                        _state.update { it.copy(succeededTracks = succeeded.toList()) }
                    }.onFailure { error ->
                        failed.add(BatchFailureItem(url = url, reason = error.message ?: "Error desconocido"))
                        _state.update { it.copy(failedItems = failed.toList()) }
                    }
                }
            } finally {
                _state.update {
                    it.copy(
                        isRunning = false,
                        completed = true
                    )
                }
            }
        }
    }

    fun clear() {
        if (_state.value.isRunning) return
        _state.value = BatchDownloadState()
    }

    private fun normalizeSourceUrl(url: String): String? = runCatching {
        when {
            TikTokUrlParser.isTikTokUrl(url) -> TikTokUrlParser.normalize(url)
            YouTubeUrlParser.extractVideoId(url) != null -> YouTubeUrlParser.normalize(url)
            else -> url.trim().takeIf { it.isNotBlank() }
        }
    }.getOrNull()
}
