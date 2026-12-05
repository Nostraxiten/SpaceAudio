package com.spaceaudio.app.di

import android.content.Context
import com.spaceaudio.app.core.source.AudioSourceManager
import com.spaceaudio.app.core.source.BatchDownloadManager
import com.spaceaudio.app.core.source.direct.DirectAudioUrlSourceProvider
import com.spaceaudio.app.core.source.tiktok.TikTokAudioSourceProvider
import com.spaceaudio.app.core.source.youtube.YouTubeAudioSourceProvider
import com.spaceaudio.app.core.source.youtube.YouTubeClientsConfigRepository
import com.spaceaudio.app.core.source.youtube.YouTubePlaylistExtractor
import com.spaceaudio.app.data.settings.AppSettingsRepository
import com.spaceaudio.app.core.update.AppUpdateManager
import com.spaceaudio.app.core.source.spotify.SpotifyImportManager
import com.spaceaudio.app.data.local.SpaceAudioDatabase
import com.spaceaudio.app.data.local.entity.PlaybackStateEntity
import com.spaceaudio.app.data.repository.AudioRepository
import com.spaceaudio.app.data.repository.AudioRepositoryImpl
import com.spaceaudio.app.data.storage.LocalStorageManager
import com.spaceaudio.app.data.storage.ProfileManager
import com.spaceaudio.app.player.PlayerController
import com.spaceaudio.app.player.RepeatMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class AppContainer(private val context: Context) {

    val appSettings: AppSettingsRepository by lazy { AppSettingsRepository(context) }
    val updateManager: AppUpdateManager by lazy { AppUpdateManager(context, appSettings) }
    val youtubeClientsConfigRepository: YouTubeClientsConfigRepository by lazy { YouTubeClientsConfigRepository(context) }
    val youtubePlaylistExtractor: YouTubePlaylistExtractor by lazy { YouTubePlaylistExtractor(context) }
    val spotifyImportManager: SpotifyImportManager by lazy { SpotifyImportManager(context) }

    val database: SpaceAudioDatabase by lazy {
        SpaceAudioDatabase.getInstance(context)
    }

    val localStorageManager: LocalStorageManager by lazy {
        LocalStorageManager(context)
    }

    val profileManager: ProfileManager by lazy {
        ProfileManager(context)
    }

    val audioSourceManager: AudioSourceManager by lazy {
        AudioSourceManager(
            providers = listOf(
                YouTubeAudioSourceProvider(context),
                TikTokAudioSourceProvider(context),
                DirectAudioUrlSourceProvider()
            )
        )
    }

    val audioRepository: AudioRepository by lazy {
        AudioRepositoryImpl(
            audioSourceManager = audioSourceManager,
            localStorageManager = localStorageManager,
            trackDao = database.trackDao(),
            folderDao = database.folderDao(),
            playlistDao = database.playlistDao()
        )
    }

    val batchDownloadManager: BatchDownloadManager by lazy {
        BatchDownloadManager(context, audioRepository)
    }

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val playerController: PlayerController by lazy {
        PlayerController(context).apply {
            onTrackDurationDiscovered = { trackId, durationMs ->
                ioScope.launch {
                    audioRepository.updateTrackDuration(trackId, durationMs)
                }
            }
            onPersistPlaybackState = { trackId, positionMs, queueTrackIds, isShuffleEnabled, repeatMode ->
                ioScope.launch {
                    database.playbackStateDao().savePlaybackState(
                        PlaybackStateEntity(
                            trackId = trackId,
                            positionMs = positionMs,
                            queueTrackIds = queueTrackIds.joinToString(","),
                            isShuffleEnabled = isShuffleEnabled,
                            repeatModeName = repeatMode.name,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
            restoreLastPlayback(this)
        }
    }

    private fun restoreLastPlayback(controller: PlayerController) {
        ioScope.launch {
            val saved = database.playbackStateDao().getPlaybackState() ?: return@launch
            val track = database.trackDao().getTrackById(saved.trackId) ?: return@launch
            if (!File(track.filePath).exists()) return@launch
            val allTracks = database.trackDao().getAllTracksOnce()
            val tracksById = allTracks.associateBy { it.id }
            val queueIds = saved.queueTrackIds.split(",")
                .mapNotNull { it.trim().toLongOrNull() }
            val queue = queueIds.mapNotNull { tracksById[it] }
                .ifEmpty { listOf(track) }
            val repeatMode = runCatching { RepeatMode.valueOf(saved.repeatModeName) }
                .getOrDefault(RepeatMode.OFF)
            withContext(Dispatchers.Main) {
                controller.restoreTrackAtPosition(
                    track = track,
                    trackList = queue,
                    positionMs = saved.positionMs,
                    isShuffleEnabled = saved.isShuffleEnabled,
                    repeatMode = repeatMode
                )
            }
        }
    }
}
