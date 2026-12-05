package com.spaceaudio.app.ui.screens.import_audio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spaceaudio.app.core.source.AudioMetadata
import com.spaceaudio.app.core.source.BatchDownloadManager
import com.spaceaudio.app.core.source.DownloadProgress
import com.spaceaudio.app.core.source.DownloadStage
import com.spaceaudio.app.core.source.spotify.SpotifyImportManager
import com.spaceaudio.app.core.source.spotify.SpotifyImportResolution
import com.spaceaudio.app.core.source.UrlListParser
import com.spaceaudio.app.core.source.tiktok.TikTokUrlParser
import com.spaceaudio.app.core.source.youtube.YouTubePlaylistExtractor
import com.spaceaudio.app.core.source.youtube.YouTubePlaylistResult
import com.spaceaudio.app.core.source.youtube.YouTubeUrlParser
import com.spaceaudio.app.data.local.entity.TrackEntity
import com.spaceaudio.app.data.repository.AudioRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive

enum class ImportMode {
    SINGLE_URL,
    BATCH_LIST
}

data class BatchFailure(
    val url: String,
    val reason: String
)

data class ImportUiState(
    val importMode: ImportMode = ImportMode.SINGLE_URL,
    val urlInput: String = "",
    val isValidUrl: Boolean = false,
    val detectedProvider: String? = null,
    val isAnalyzing: Boolean = false,
    val previewMetadata: AudioMetadata? = null,
    val customTitle: String = "",
    val customArtist: String = "",
    val spotifyResolution: SpotifyImportResolution? = null,
    val selectedYouTubeUrl: String? = null,
    val youtubePlaylist: YouTubePlaylistResult? = null,
    val selectedPlaylistItemUrls: Set<String> = emptySet(),
    val detectedPlaylistIdForVideoUrl: String? = null,
    val noticeMessage: String? = null,
    val selectedFolder: String = "Downloads",
    val downloadProgress: DownloadProgress? = null,
    val isDownloading: Boolean = false,
    val importedTrack: TrackEntity? = null,
    val errorMessage: String? = null,
    // Batch ("Lista") state
    val batchTextInput: String = "",
    val parsedBatchUrls: List<String> = emptyList(),
    val isRestoredBatchDraft: Boolean = false,
    val isBatchDownloading: Boolean = false,
    val batchTotalCount: Int = 0,
    val batchCurrentIndex: Int = 0,
    val batchCurrentUrl: String = "",
    val batchSucceededTracks: List<TrackEntity> = emptyList(),
    val batchSkippedCount: Int = 0,
    val batchFailedItems: List<BatchFailure> = emptyList(),
    val batchCompleted: Boolean = false
)

class ImportAudioViewModel(
    private val audioRepository: AudioRepository,
    private val batchDownloadManager: BatchDownloadManager? = null,
    initialBatchDraft: String = "",
    private val onBatchDraftChanged: (String) -> Unit = {},
    private val spotifyImportManager: SpotifyImportManager? = null,
    private val youtubePlaylistExtractor: YouTubePlaylistExtractor? = null
) : ViewModel() {
    private var analysisJob: Job? = null
    private var downloadJob: Job? = null

    private val _uiState = MutableStateFlow(
        ImportUiState(
            batchTextInput = initialBatchDraft,
            parsedBatchUrls = UrlListParser.parseUrls(initialBatchDraft),
            isRestoredBatchDraft = initialBatchDraft.isNotBlank()
        )
    )
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    init {
        batchDownloadManager?.let { manager ->
            viewModelScope.launch {
                var observedRunningBatch = false
                manager.state.collect { batch ->
                    if (batch.isRunning) observedRunningBatch = true
                    _uiState.update {
                        it.copy(
                            isBatchDownloading = batch.isRunning,
                            batchTotalCount = batch.totalCount,
                            batchCurrentIndex = batch.currentIndex,
                            batchCurrentUrl = batch.currentUrl,
                            batchSucceededTracks = batch.succeededTracks,
                            batchSkippedCount = batch.skippedCount,
                            batchFailedItems = batch.failedItems.map { f -> BatchFailure(f.url, f.reason) },
                            batchCompleted = batch.completed,
                            isRestoredBatchDraft = if (batch.completed && batch.failedItems.isEmpty()) false else it.isRestoredBatchDraft
                        )
                    }
                    if (observedRunningBatch && batch.completed && !batch.isRunning) {
                        if (batch.failedItems.isEmpty()) onBatchDraftChanged("")
                        observedRunningBatch = false
                    }
                }
            }
        }
    }

    fun setImportMode(mode: ImportMode) {
        _uiState.update { it.copy(importMode = mode, errorMessage = null) }
    }

    fun onUrlChanged(newUrl: String) {
        val trimmed = newUrl.trim()
        val isSpotify = com.spaceaudio.app.core.source.spotify.SpotifyMetadataProvider.extractSpotifyTrackId(trimmed) != null
        val playlistId = YouTubeUrlParser.extractPlaylistId(trimmed)
        val isYouTubeVideo = YouTubeUrlParser.extractVideoId(trimmed) != null
        val isYouTubePlaylist = !isYouTubeVideo && playlistId != null
        val isYouTubeAny = isYouTubeVideo || isYouTubePlaylist
        val isTikTok = !isYouTubeAny && TikTokUrlParser.isTikTokUrl(trimmed)
        val isDirect = !isYouTubeAny && !isTikTok && (
            trimmed.endsWith(".mp3", ignoreCase = true) ||
                trimmed.endsWith(".m4a", ignoreCase = true) ||
                trimmed.endsWith(".aac", ignoreCase = true) ||
                trimmed.endsWith(".ogg", ignoreCase = true)
            )
        val isHttp = trimmed.startsWith("http://") || trimmed.startsWith("https://")

        val providerName = when {
            isSpotify -> "Spotify"
            isYouTubePlaylist -> "YouTube Playlist"
            isYouTubeVideo -> "YouTube"
            isTikTok  -> "TikTok"
            isDirect  -> "Direct Audio"
            isHttp    -> "Web Audio"
            else      -> null
        }

        _uiState.update {
            it.copy(
                urlInput = newUrl,
                isValidUrl = providerName != null,
                detectedProvider = providerName,
                errorMessage = null,
                previewMetadata = null,
                spotifyResolution = null,
                selectedYouTubeUrl = null,
                youtubePlaylist = null,
                selectedPlaylistItemUrls = emptySet(),
                detectedPlaylistIdForVideoUrl = if (isYouTubeVideo) playlistId else null,
                noticeMessage = null,
                importedTrack = null
            )
        }

        // Auto-analyze when a valid YouTube, TikTok or Spotify link is pasted
        if ((isYouTubeAny || isTikTok || isSpotify) && trimmed.isNotBlank()) {
            analyzeUrl()
        }
    }

    fun analyzeUrl() {
        val url = _uiState.value.urlInput.trim()
        if (url.isBlank()) return

        if (_uiState.value.detectedProvider == "YouTube Playlist") {
            loadYouTubePlaylist(url)
            return
        }

        analysisJob?.cancel()
        analysisJob = viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true, errorMessage = null, previewMetadata = null, youtubePlaylist = null) }
            if (_uiState.value.detectedProvider == "Spotify") {
                val manager = spotifyImportManager
                if (manager == null) {
                    _uiState.update { it.copy(isAnalyzing = false, errorMessage = "La importación de Spotify no está disponible.") }
                    return@launch
                }
                val resolved = manager.resolve(url)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                resolved.onSuccess { result ->
                    val metadata = AudioMetadata(
                        title = result.metadata.title,
                        author = result.metadata.artist,
                        // Keep the source duration unknown when Spotify/song.link did not provide it;
                        // the YouTube candidate duration is shown separately in the match preview.
                        durationMs = result.metadata.durationMs ?: 0L,
                        thumbnailUrl = result.metadata.coverUrl,
                        originalUrl = result.spotifyUrl,
                        sourceProvider = "spotify",
                        album = result.metadata.album
                    )
                    _uiState.update {
                        it.copy(isAnalyzing = false, previewMetadata = metadata, customTitle = metadata.title,
                            customArtist = metadata.author, spotifyResolution = result, errorMessage = null,
                            selectedYouTubeUrl = result.youtubeCandidate.url,
                            noticeMessage = buildString {
                                if (result.metadataSource == "song.link") append("Spotify no respondió; se usaron metadatos de song.link. ")
                                if (result.metadataSource == "YouTube metadata fallback") append("Spotify y song.link no respondieron; se buscaron título y artista en YouTube. ")
                                append("Coincidencia de YouTube: ").append(result.youtubeCandidate.title)
                                if (result.confidence < 0.42) append(" (revisa el resultado: coincidencia aproximada)")
                            })
                    }
                }.onFailure { error ->
                    val message = error.message ?: "No se pudo resolver el enlace de Spotify."
                    _uiState.update { it.copy(isAnalyzing = false, errorMessage = message, noticeMessage = message) }
                }
                return@launch
            }
            val result = audioRepository.analyzeUrl(url)
            result.onSuccess { metadata ->
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        previewMetadata = metadata,
                        customTitle = metadata.title,
                        customArtist = metadata.author,
                        errorMessage = null
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = error.message ?: "No se pudo obtener información del enlace."
                    )
                }
            }
        }
    }

    fun onCustomTitleChanged(newTitle: String) {
        _uiState.update { it.copy(customTitle = newTitle) }
    }

    fun onCustomArtistChanged(newArtist: String) {
        _uiState.update { it.copy(customArtist = newArtist) }
    }

    fun onFolderChanged(folder: String) {
        _uiState.update { it.copy(selectedFolder = folder) }
    }

    fun importAudio(onSuccess: (TrackEntity) -> Unit = {}) {
        val state = _uiState.value
        val url = state.urlInput.trim()
        if (url.isBlank()) return

        val effectiveTitle = state.customTitle.takeIf { it.isNotBlank() }
        val spotifyResolution = if (state.detectedProvider == "Spotify") state.spotifyResolution else null
        if (state.detectedProvider == "Spotify" && spotifyResolution == null) {
            _uiState.update { it.copy(errorMessage = "Analiza primero la URL de Spotify para encontrar el audio en YouTube.") }
            return
        }
        val selectedUrl = spotifyResolution?.let { result ->
            state.selectedYouTubeUrl?.let { chosen -> result.youtubeCandidates.firstOrNull { it.url == chosen }?.url }
                ?: result.youtubeCandidate.url
        } ?: url
        val selectedCandidate = spotifyResolution?.youtubeCandidates?.firstOrNull { it.url == selectedUrl }
        val metadataOverride = spotifyResolution?.let { result ->
            AudioMetadata(
                title = state.customTitle.ifBlank { result.metadata.title },
                author = state.customArtist.ifBlank { result.metadata.artist },
                durationMs = result.metadata.durationMs ?: selectedCandidate?.durationMs ?: 0L,
                thumbnailUrl = selectedCandidate?.thumbnailUrl ?: result.metadata.coverUrl,
                originalUrl = result.spotifyUrl,
                sourceProvider = "spotify",
                album = result.metadata.album
            )
        }

        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = DownloadProgress(
                        stage = DownloadStage.VALIDATING,
                        message = "Iniciando descarga..."
                    ),
                    errorMessage = null
                )
            }

            val completedResult = try {
                audioRepository.importAudio(
                    url = selectedUrl,
                    customTitle = effectiveTitle,
                    targetFolder = state.selectedFolder,
                    metadataOverride = metadataOverride,
                    onProgress = { progress ->
                        _uiState.update { it.copy(downloadProgress = progress) }
                    }
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            }

            completedResult.onSuccess { track ->
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        importedTrack = track,
                        downloadProgress = null,
                        errorMessage = null
                    )
                }
                onSuccess(track)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = null,
                        errorMessage = buildString {
                            append(error.message ?: "Error al importar el audio. Inténtalo de nuevo.")
                        }
                    )
                }
            }
        }
    }

    fun onYouTubeCandidateSelected(url: String) {
        _uiState.update { it.copy(selectedYouTubeUrl = url) }
    }

    fun loadYouTubePlaylist(playlistUrlOverride: String? = null) {
        val state = _uiState.value
        val targetUrl = playlistUrlOverride?.trim()?.takeIf { it.isNotBlank() }
            ?: state.detectedPlaylistIdForVideoUrl?.let(YouTubeUrlParser::normalizePlaylistUrl)
            ?: state.urlInput.trim()
        if (targetUrl.isBlank()) return

        val extractor = youtubePlaylistExtractor
        if (extractor == null) {
            _uiState.update { it.copy(errorMessage = "La extracción de listas de YouTube no está disponible.") }
            return
        }

        analysisJob?.cancel()
        analysisJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAnalyzing = true,
                    errorMessage = null,
                    previewMetadata = null,
                    spotifyResolution = null,
                    youtubePlaylist = null,
                    selectedPlaylistItemUrls = emptySet()
                )
            }
            val result = extractor.extract(targetUrl)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            result.onSuccess { playlist ->
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        detectedProvider = "YouTube Playlist",
                        youtubePlaylist = playlist,
                        selectedPlaylistItemUrls = playlist.items.map { item -> item.url }.toSet(),
                        errorMessage = null
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = error.message ?: "No se pudo cargar la lista de YouTube."
                    )
                }
            }
        }
    }

    fun togglePlaylistItem(url: String) {
        _uiState.update { state ->
            val updated = if (url in state.selectedPlaylistItemUrls) {
                state.selectedPlaylistItemUrls - url
            } else {
                state.selectedPlaylistItemUrls + url
            }
            state.copy(selectedPlaylistItemUrls = updated)
        }
    }

    fun selectAllPlaylistItems() {
        val items = _uiState.value.youtubePlaylist?.items ?: return
        _uiState.update { it.copy(selectedPlaylistItemUrls = items.map { item -> item.url }.toSet()) }
    }

    fun deselectAllPlaylistItems() {
        _uiState.update { it.copy(selectedPlaylistItemUrls = emptySet()) }
    }

    fun downloadSelectedPlaylistItems() {
        val state = _uiState.value
        val playlist = state.youtubePlaylist ?: return
        val selectedUrls = playlist.items
            .map { it.url }
            .filter { it in state.selectedPlaylistItemUrls }
        if (selectedUrls.isEmpty()) return

        val rawList = selectedUrls.joinToString("\n")
        _uiState.update {
            it.copy(
                importMode = ImportMode.BATCH_LIST,
                batchTextInput = rawList,
                parsedBatchUrls = selectedUrls,
                isRestoredBatchDraft = false,
                batchCompleted = false,
                errorMessage = null
            )
        }
        onBatchDraftChanged(rawList)
        startBatchImport(selectedUrls)
    }

    fun cancelCurrentWork() {
        val state = _uiState.value
        when {
            state.isDownloading -> {
                audioRepository.cancelCurrentImport()
                downloadJob?.cancel(CancellationException("Descarga cancelada"))
                _uiState.update { it.copy(isDownloading = false, downloadProgress = null, errorMessage = null, noticeMessage = "Descarga cancelada") }
            }
            state.isAnalyzing -> {
                spotifyImportManager?.cancelCurrent()
                youtubePlaylistExtractor?.cancel()
                analysisJob?.cancel(CancellationException("Búsqueda cancelada"))
                _uiState.update { it.copy(isAnalyzing = false, errorMessage = null, noticeMessage = "Búsqueda cancelada") }
            }
        }
    }

    fun clearNotice() { _uiState.update { it.copy(noticeMessage = null) } }

    // ── Batch ("Lista") import ────────────────────────────────────────────────

    fun onBatchTextChanged(rawText: String) {
        val urls = UrlListParser.parseUrls(rawText)
        _uiState.update {
            it.copy(
                batchTextInput = rawText,
                parsedBatchUrls = urls,
                isRestoredBatchDraft = false,
                batchCompleted = false,
                errorMessage = null
            )
        }
        onBatchDraftChanged(rawText)
    }

    fun startBatchImport(urlOverride: List<String>? = null) {
        val state = _uiState.value
        val urls = urlOverride ?: state.parsedBatchUrls
        if (urls.isEmpty() || state.isBatchDownloading) return

        if (batchDownloadManager != null) {
            onBatchDraftChanged(state.batchTextInput)
            batchDownloadManager.startBatch(urls, state.selectedFolder)
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBatchDownloading = true,
                    batchTotalCount = urls.size,
                    batchCurrentIndex = 0,
                    batchCurrentUrl = "",
                    batchSucceededTracks = emptyList(),
                    batchSkippedCount = 0,
                    batchFailedItems = emptyList(),
                    batchCompleted = false,
                    errorMessage = null
                )
            }
            val existingUrls = audioRepository.getExistingOriginalUrls().toMutableSet()
            existingUrls.toList().forEach { existing -> normalizeSourceUrl(existing)?.let(existingUrls::add) }
            val succeeded = mutableListOf<TrackEntity>()
            val failed = mutableListOf<BatchFailure>()
            var skippedCount = 0

            for ((index, url) in urls.withIndex()) {
                val normalizedUrl = normalizeSourceUrl(url) ?: url.trim()

                // Skip songs already downloaded in Room (deduplicate by originalUrl)
                if (url in existingUrls || normalizedUrl in existingUrls) {
                    skippedCount++
                    _uiState.update {
                        it.copy(
                            batchCurrentIndex = index + 1,
                            batchCurrentUrl = "Saltada (ya existe): $url",
                            batchSkippedCount = skippedCount
                        )
                    }
                    continue
                }

                _uiState.update {
                    it.copy(
                        batchCurrentIndex = index + 1,
                        batchCurrentUrl = url,
                        downloadProgress = DownloadProgress(
                            stage = DownloadStage.DOWNLOADING_AUDIO,
                            progressPercent = (index.toFloat() / urls.size.toFloat()),
                            message = "Descargando ${index + 1} de ${urls.size}..."
                        )
                    )
                }

                val result = audioRepository.importAudio(
                    url = url,
                    customTitle = null,
                    targetFolder = state.selectedFolder,
                    onProgress = { /* Keep batch progress clean */ }
                )

                result.onSuccess { track ->
                    succeeded.add(track)
                    existingUrls.add(url)
                    existingUrls.add(normalizedUrl)
                    track.originalUrl?.let { existingUrls.add(it) }
                    _uiState.update { it.copy(batchSucceededTracks = succeeded.toList()) }
                }.onFailure { error ->
                    failed.add(BatchFailure(url = url, reason = error.message ?: "Error desconocido"))
                    _uiState.update { it.copy(batchFailedItems = failed.toList()) }
                }
            }

            _uiState.update {
                it.copy(
                    isBatchDownloading = false,
                    batchCompleted = true,
                    downloadProgress = null
                )
            }
            if (failed.isEmpty()) onBatchDraftChanged("")
        }
    }

    fun retryFailed() {
        val failedUrls = _uiState.value.batchFailedItems.map { it.url }
        if (failedUrls.isEmpty()) return
        // Reintenta desde el panel de errores sin alterar la lista original pegada por el usuario.
        startBatchImport(failedUrls)
    }

    fun clearBatch() {
        batchDownloadManager?.clear()
        onBatchDraftChanged("")
        _uiState.update {
            it.copy(
                batchTextInput = "",
                parsedBatchUrls = emptyList(),
                isRestoredBatchDraft = false,
                isBatchDownloading = false,
                batchTotalCount = 0,
                batchCurrentIndex = 0,
                batchCurrentUrl = "",
                batchSucceededTracks = emptyList(),
                batchSkippedCount = 0,
                batchFailedItems = emptyList(),
                batchCompleted = false,
                errorMessage = null
            )
        }
    }

    fun clearImport() {
        _uiState.update { ImportUiState(importMode = it.importMode) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun normalizeSourceUrl(url: String): String? = runCatching {
        when {
            TikTokUrlParser.isTikTokUrl(url) -> TikTokUrlParser.normalize(url)
            YouTubeUrlParser.extractVideoId(url) != null -> YouTubeUrlParser.normalize(url)
            else -> url.trim().takeIf { it.isNotBlank() }
        }
    }.getOrNull()
}
