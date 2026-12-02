package com.spaceaudio.app.di

import android.content.Context
import com.spaceaudio.app.core.source.AudioSourceManager
import com.spaceaudio.app.core.source.BatchDownloadManager
import com.spaceaudio.app.core.source.direct.DirectAudioUrlSourceProvider
import com.spaceaudio.app.core.source.tiktok.TikTokAudioSourceProvider
import com.spaceaudio.app.core.source.youtube.YouTubeAudioSourceProvider
import com.spaceaudio.app.core.source.youtube.YouTubeClientsConfigRepository
import com.spaceaudio.app.data.settings.AppSettingsRepository
import com.spaceaudio.app.core.update.AppUpdateManager
import com.spaceaudio.app.core.source.spotify.SpotifyImportManager
import com.spaceaudio.app.data.local.SpaceAudioDatabase
import com.spaceaudio.app.data.repository.AudioRepository
import com.spaceaudio.app.data.repository.AudioRepositoryImpl
import com.spaceaudio.app.data.storage.LocalStorageManager
import com.spaceaudio.app.data.storage.ProfileManager
import com.spaceaudio.app.player.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AppContainer(private val context: Context) {

    val appSettings: AppSettingsRepository by lazy { AppSettingsRepository(context) }
    val updateManager: AppUpdateManager by lazy { AppUpdateManager(context, appSettings) }
    val youtubeClientsConfigRepository: YouTubeClientsConfigRepository by lazy { YouTubeClientsConfigRepository(context) }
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

    val playerController: PlayerController by lazy {
        PlayerController(context).apply {
            onTrackDurationDiscovered = { trackId, durationMs ->
                CoroutineScope(Dispatchers.IO).launch {
                    audioRepository.updateTrackDuration(trackId, durationMs)
                }
            }
        }
    }
}
