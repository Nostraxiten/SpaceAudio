package com.spaceaudio.app.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.spaceaudio.app.data.local.entity.TrackEntity
import com.spaceaudio.app.player.service.MusicService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class PlayerController(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Main + Job()),
    val exoPlayer: ExoPlayer = buildDefaultExoPlayer(context)
) {

    private val _playerState = MutableStateFlow(PlayerState())
    val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    private var originalQueue: List<TrackEntity> = emptyList()
    private val shuffleNavigator = ShuffleNavigator()
    private var positionTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var crossfadeJob: Job? = null
    private var outgoingFadeJob: Job? = null
    private var crossfadeGeneration = 0L
    private var isRestoring = false
    private var lastPersistAtMs = 0L
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioDeviceCallback: AudioDeviceCallback? = null
    var onTrackDurationDiscovered: ((trackId: Long, durationMs: Long) -> Unit)? = null
    var onPersistPlaybackState: ((
        trackId: Long,
        positionMs: Long,
        queueTrackIds: List<Long>,
        isShuffleEnabled: Boolean,
        repeatMode: RepeatMode
    ) -> Unit)? = null

    init {
        setupPlayerListener()
        registerHeadphoneDisconnectCallback()
        connectMediaSessionService()
    }

    private fun registerHeadphoneDisconnectCallback() {
        val manager = audioManager ?: return
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                val removedExternalAudio = removedDevices.any { isExternalHeadphoneDevice(it) }
                if (!removedExternalAudio) return
                val stillHasExternalAudio = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                    .any { isExternalHeadphoneDevice(it) }
                if (!stillHasExternalAudio && exoPlayer.isPlaying) {
                    exoPlayer.pause()
                }
            }
        }
        audioDeviceCallback = callback
        manager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
    }

    private fun isExternalHeadphoneDevice(device: AudioDeviceInfo): Boolean {
        return when (device.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_USB_HEADSET -> true
            else -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (
                device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                )
        }
    }

    private fun connectMediaSessionService() {
        try {
            val sessionToken = SessionToken(context, ComponentName(context, MusicService::class.java))
            controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        } catch (e: Exception) {
            Log.w("PlayerController", "Could not bind MediaController to MusicService: ${e.message}")
        }
    }

    private fun setupPlayerListener() {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _playerState.update { it.copy(isPlaying = isPlaying) }
                if (isPlaying) {
                    checkAndUpdateDuration()
                    startPositionTicker()
                } else {
                    stopPositionTicker()
                    persistPlaybackState(force = true)
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                    val state = _playerState.value
                    if (state.stopAfterCurrentTrack) {
                        restoreFullVolume()
                        exoPlayer.seekTo(0L)
                        _playerState.update {
                            it.copy(
                                currentPositionMs = 0L,
                                stopAfterCurrentTrack = false,
                                sleepTimerMinutes = null,
                                isPlaying = false
                            )
                        }
                        sleepTimerJob?.cancel()
                        syncPauseAtEndOfMediaItems()
                        persistPlaybackState(force = true)
                        return
                    }
                    if (state.isShuffleEnabled) {
                        skipToNext(fromAutoEnd = true)
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val isBuffering = playbackState == Player.STATE_BUFFERING
                _playerState.update { it.copy(isBuffering = isBuffering) }
                checkAndUpdateDuration()

                if (playbackState == Player.STATE_ENDED) {
                    handleTrackEnded()
                }
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                checkAndUpdateDuration()
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.contains(Player.EVENT_TIMELINE_CHANGED) ||
                    events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) ||
                    events.contains(Player.EVENT_IS_PLAYING_CHANGED)
                ) {
                    checkAndUpdateDuration()
                }
            }

            /**
             * Called by ExoPlayer when it auto-advances to the next item in the playlist
             * (e.g. sequential gapless) or when seekToMediaItem() completes.
             * We sync our PlayerState so the UI always shows the right track.
             */
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (isRestoring) return
                val mediaId = mediaItem?.mediaId?.toLongOrNull() ?: return
                val state = _playerState.value
                val newIndex = state.queue.indexOfFirst { it.id == mediaId }
                if (state.stopAfterCurrentTrack && (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)) {
                    exoPlayer.pause()
                    outgoingFadeJob?.cancel()
                    crossfadeGeneration++
                    crossfadeJob?.cancel()
                    exoPlayer.volume = 1f
                    if (newIndex >= 0) exoPlayer.seekTo(findExoIndexForTrack(mediaId, newIndex), 0L)
                    _playerState.update {
                        it.copy(
                            currentTrack = state.queue.getOrNull(newIndex) ?: it.currentTrack,
                            currentIndex = newIndex.takeIf { index -> index >= 0 } ?: it.currentIndex,
                            currentPositionMs = 0L,
                            stopAfterCurrentTrack = false,
                            sleepTimerMinutes = null,
                            isPlaying = false
                        )
                    }
                    sleepTimerJob?.cancel()
                    syncPauseAtEndOfMediaItems()
                    persistPlaybackState(force = true)
                    return
                }
                if (newIndex >= 0 && (newIndex != state.currentIndex || state.currentTrack?.id != mediaId)) {
                    val newTrack = state.queue[newIndex]
                    _playerState.update {
                        it.copy(
                            currentTrack = newTrack,
                            currentIndex = newIndex,
                            durationMs = newTrack.durationMs
                        )
                    }
                }
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    outgoingFadeJob?.cancel()
                    outgoingFadeJob = null
                    startCrossfadeIn()
                    persistPlaybackState(force = true)
                } else if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
                    restoreFullVolume()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("PlayerController", "ExoPlayer error: ${error.message}", error)
                _playerState.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false
                    )
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (isRestoring) return
                _playerState.update { it.copy(currentPositionMs = newPosition.positionMs) }
                checkAndUpdateDuration()
            }
        })
    }

    private fun syncPauseAtEndOfMediaItems() {
        val state = _playerState.value
        exoPlayer.pauseAtEndOfMediaItems =
            (state.isShuffleEnabled && state.repeatMode != RepeatMode.ONE) || state.stopAfterCurrentTrack
    }

    private fun findExoIndexForTrack(trackId: Long, fallbackIndex: Int): Int {
        val count = exoPlayer.mediaItemCount
        if (count <= 0) return 0
        for (i in 0 until count) {
            if (exoPlayer.getMediaItemAt(i).mediaId == trackId.toString()) {
                return i
            }
        }
        return fallbackIndex.coerceIn(0, count - 1)
    }

    private fun checkAndUpdateDuration() {
        val actualDuration = exoPlayer.duration
        if (actualDuration > 0) {
            val state = _playerState.value
            val currentTrack = state.currentTrack
            if (currentTrack != null && (currentTrack.durationMs != actualDuration || state.durationMs != actualDuration)) {
                val updatedTrack = currentTrack.copy(durationMs = actualDuration)
                val updatedQueue = state.queue.map { if (it.id == currentTrack.id) updatedTrack else it }
                _playerState.update {
                    it.copy(
                        durationMs = actualDuration,
                        currentTrack = updatedTrack,
                        queue = updatedQueue
                    )
                }
                onTrackDurationDiscovered?.invoke(currentTrack.id, actualDuration)
            } else if (state.durationMs != actualDuration) {
                _playerState.update { it.copy(durationMs = actualDuration) }
            }
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            while (isActive) {
                if (exoPlayer.isPlaying) {
                    checkAndUpdateDuration()
                    val pos = exoPlayer.currentPosition
                    val dur = exoPlayer.duration.takeIf { it > 0 } ?: _playerState.value.durationMs
                    _playerState.update { it.copy(currentPositionMs = pos, durationMs = dur) }
                    val fadeMs = _playerState.value.crossfadeDurationMs
                    updateOutgoingFade(fadeMs, pos, dur)
                    persistPlaybackState(force = false)
                }
                delay(250)
            }
        }
    }

    fun persistPlaybackState(force: Boolean = true) {
        if (isRestoring) return
        val state = _playerState.value
        val track = state.currentTrack ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastPersistAtMs < 2000L) return
        lastPersistAtMs = now
        val pos = exoPlayer.currentPosition.takeIf { it >= 0L } ?: state.currentPositionMs.coerceAtLeast(0L)
        onPersistPlaybackState?.invoke(
            track.id,
            pos,
            state.queue.map { it.id },
            state.isShuffleEnabled,
            state.repeatMode
        )
    }

    private fun updateOutgoingFade(configuredDurationMs: Long, positionMs: Long, durationMs: Long) {
        if (configuredDurationMs <= 0L || durationMs <= 0L || crossfadeJob?.isActive == true) {
            if (configuredDurationMs <= 0L || crossfadeJob?.isActive == true) {
                outgoingFadeJob?.cancel()
                outgoingFadeJob = null
                if (crossfadeJob?.isActive != true) exoPlayer.volume = 1f
            }
            return
        }

        // A fade may never consume more than half of a short track. This keeps
        // the opening of that track at full volume, even with a 10-second setting.
        val fadeDurationMs = CrossfadeMath.effectiveDuration(configuredDurationMs, durationMs) ?: return
        val remainingMs = durationMs - positionMs
        if (remainingMs > fadeDurationMs) {
            if (outgoingFadeJob?.isActive == true) {
                outgoingFadeJob?.cancel()
                outgoingFadeJob = null
                exoPlayer.volume = 1f
            } else if (positionMs < fadeDurationMs) {
                // Seeking back out of the fade range restores the original gain.
                exoPlayer.volume = 1f
            }
            return
        }
        if (outgoingFadeJob?.isActive == true) return

        val trackId = _playerState.value.currentTrack?.id ?: return
        outgoingFadeJob = scope.launch {
            try {
                while (isActive && _playerState.value.currentTrack?.id == trackId && crossfadeJob?.isActive != true) {
                    val liveDuration = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
                    val liveFadeDuration = CrossfadeMath.effectiveDuration(configuredDurationMs, liveDuration) ?: break
                    val left = liveDuration - exoPlayer.currentPosition
                    if (left > liveFadeDuration) {
                        exoPlayer.volume = 1f
                        break
                    }
                    exoPlayer.volume = CrossfadeMath.fadeOutVolume(left, liveFadeDuration)
                    if (left <= 0L) break
                    delay(40L)
                }
            } finally {
                if (_playerState.value.currentTrack?.id == trackId && crossfadeJob?.isActive != true) {
                    exoPlayer.volume = 1f
                }
            }
        }
    }

    private fun stopPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = null
    }

    private fun restoreFullVolume() {
        crossfadeGeneration++
        outgoingFadeJob?.cancel()
        outgoingFadeJob = null
        crossfadeJob?.cancel()
        crossfadeJob = null
        exoPlayer.volume = 1f
    }

    // ---------------------------------------------------------------------------
    // MediaItem builder — single place, no code duplication
    // ---------------------------------------------------------------------------

    private fun buildMediaItem(track: TrackEntity): MediaItem {
        val metaBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
        if (!track.thumbnailUri.isNullOrBlank()) {
            runCatching { metaBuilder.setArtworkUri(Uri.parse(track.thumbnailUri)) }
        }
        return MediaItem.Builder()
            .setUri(Uri.fromFile(File(track.filePath)))
            .setMediaId(track.id.toString())
            .setMediaMetadata(metaBuilder.build())
            .build()
    }

    // ---------------------------------------------------------------------------
    // Playback core
    // ---------------------------------------------------------------------------

    fun playTrack(track: TrackEntity, trackList: List<TrackEntity> = listOf(track)) {
        restoreFullVolume()
        val playableQueue = trackList.filter { File(it.filePath).exists() }
            .ifEmpty { if (File(track.filePath).exists()) listOf(track) else emptyList() }
        if (playableQueue.isEmpty()) return

        originalQueue = playableQueue
        val targetIndex = playableQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val activeTrack = playableQueue[targetIndex]
        shuffleNavigator.reset(targetIndex, playableQueue.size)

        _playerState.update {
            it.copy(
                currentTrack = activeTrack,
                queue = playableQueue,
                currentIndex = targetIndex,
                currentPositionMs = 0L,
                durationMs = activeTrack.durationMs
            )
        }

        // Load the full queue as a native ExoPlayer playlist.
        // ExoPlayer pre-buffers adjacent tracks → skips are instantaneous.
        loadQueueIntoPlayer(playableQueue, targetIndex, startPositionMs = 0L, autoPlay = true)
        syncPauseAtEndOfMediaItems()
        ensureServiceRunning()
        persistPlaybackState(force = true)
    }

    /**
     * Restores the last played track and position from the database without auto-playing.
     */
    fun restoreTrackAtPosition(
        track: TrackEntity,
        trackList: List<TrackEntity>,
        positionMs: Long,
        isShuffleEnabled: Boolean,
        repeatMode: RepeatMode
    ) {
        if (_playerState.value.currentTrack != null) return
        val playableQueue = trackList.filter { File(it.filePath).exists() }
            .ifEmpty { if (File(track.filePath).exists()) listOf(track) else emptyList() }
        if (playableQueue.isEmpty()) return

        val targetIndex = playableQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val activeTrack = playableQueue[targetIndex]
        val maxDuration = activeTrack.durationMs
        val safePositionMs = if (maxDuration > 0L) {
            positionMs.coerceIn(0L, maxDuration)
        } else {
            positionMs.coerceAtLeast(0L)
        }

        isRestoring = true
        try {
            originalQueue = playableQueue
            shuffleNavigator.reset(if (isShuffleEnabled) targetIndex else null, playableQueue.size)
            _playerState.update {
                it.copy(
                    currentTrack = activeTrack,
                    queue = playableQueue,
                    currentIndex = targetIndex,
                    currentPositionMs = safePositionMs,
                    durationMs = activeTrack.durationMs,
                    isPlaying = false,
                    isShuffleEnabled = isShuffleEnabled,
                    repeatMode = repeatMode
                )
            }
            exoPlayer.repeatMode = when (repeatMode) {
                RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                RepeatMode.ONE -> Player.REPEAT_MODE_ONE
                RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            }
            syncPauseAtEndOfMediaItems()
            loadQueueIntoPlayer(playableQueue, targetIndex, startPositionMs = safePositionMs, autoPlay = false)
        } finally {
            isRestoring = false
        }
    }

    /**
     * Replace the entire ExoPlayer playlist with [queue] and jump to [startIndex].
     * Only called when the queue itself changes (new playlist, shuffle toggle, reorder, etc.).
     * For simple index-only skips within the same queue, use seekToQueueIndex() instead.
     */
    private fun loadQueueIntoPlayer(
        queue: List<TrackEntity>,
        startIndex: Int,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true
    ) {
        val mediaItems = queue.mapNotNull { t ->
            if (!File(t.filePath).exists()) {
                Log.w("PlayerController", "File missing, skipping: ${t.filePath}")
                null
            } else {
                buildMediaItem(t)
            }
        }
        if (mediaItems.isEmpty()) return

        val safeStartIndex = startIndex.coerceIn(0, mediaItems.lastIndex)
        exoPlayer.playWhenReady = autoPlay
        exoPlayer.setMediaItems(mediaItems, safeStartIndex, startPositionMs)
        exoPlayer.prepare()
    }

    /**
     * Jump to a different index within the already-loaded ExoPlayer playlist.
     * Zero-latency: no stop/prepare cycle. ExoPlayer just seeks to the item,
     * which was already pre-buffered.
     * Uses seekTo(mediaItemIndex, positionMs) — stable API in all Media3 versions.
     */
    private fun seekToQueueIndex(index: Int, trackId: Long? = null) {
        val targetExoIndex = if (trackId != null) findExoIndexForTrack(trackId, index) else index
        exoPlayer.seekTo(targetExoIndex, 0L)
        exoPlayer.play()
    }

    private fun ensureServiceRunning() {
        if (controllerFuture == null) connectMediaSessionService()
        try {
            val serviceIntent = Intent(context, MusicService::class.java)
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (e: Exception) {
            Log.e("PlayerController", "Could not start MusicService: ${e.message}", e)
        }
    }

    // ---------------------------------------------------------------------------
    // Transport controls
    // ---------------------------------------------------------------------------

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            if (_playerState.value.currentTrack != null) {
                exoPlayer.play()
            } else if (_playerState.value.queue.isNotEmpty()) {
                val firstTrack = _playerState.value.queue.first()
                playTrack(firstTrack, _playerState.value.queue)
            }
        }
    }

    fun pause() {
        exoPlayer.pause()
        persistPlaybackState(force = true)
    }

    fun play() { exoPlayer.play() }

    fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs)
        _playerState.update { it.copy(currentPositionMs = positionMs) }
        persistPlaybackState(force = true)
    }

    fun skipToNext(fromAutoEnd: Boolean = false) {
        val state = _playerState.value
        if (state.queue.isEmpty()) return

        if (state.queue.size == 1) {
            restoreFullVolume()
            seekTo(0)
            play()
            return
        }

        val nextIndex = if (state.isShuffleEnabled) {
            shuffleNavigator.next(state.currentIndex, state.queue) ?: return
        } else {
            if (state.repeatMode == RepeatMode.ONE) {
                state.currentIndex
            } else {
                // Infinite sequential loop
                (state.currentIndex + 1) % state.queue.size
            }
        }

        val nextTrack = state.queue.getOrNull(nextIndex) ?: return
        // Update state immediately so the UI reflects the new track without waiting for ExoPlayer
        _playerState.update {
            it.copy(
                currentTrack = nextTrack,
                currentIndex = nextIndex,
                currentPositionMs = 0L,
                durationMs = nextTrack.durationMs
            )
        }
        restoreFullVolume()
        // Fast seek — no stop/prepare cycle, ExoPlayer already has the item buffered
        seekToQueueIndex(nextIndex, nextTrack.id)
        if (fromAutoEnd) startCrossfadeIn()
        persistPlaybackState(force = true)
    }

    fun skipToPrevious() {
        val state = _playerState.value
        if (exoPlayer.currentPosition > 3000) {
            seekTo(0)
            return
        }
        if (state.queue.isEmpty()) return

        if (state.queue.size == 1) {
            restoreFullVolume()
            seekTo(0)
            play()
            return
        }

        val prevIndex = if (state.isShuffleEnabled) {
            shuffleNavigator.previous(state.currentIndex, state.queue) ?: return
        } else {
            if (state.repeatMode == RepeatMode.ONE) {
                state.currentIndex
            } else {
                // Infinite backward loop
                if (state.currentIndex > 0) state.currentIndex - 1 else state.queue.size - 1
            }
        }

        val prevTrack = state.queue.getOrNull(prevIndex) ?: return
        _playerState.update {
            it.copy(
                currentTrack = prevTrack,
                currentIndex = prevIndex,
                currentPositionMs = 0L,
                durationMs = prevTrack.durationMs
            )
        }
        restoreFullVolume()
        seekToQueueIndex(prevIndex, prevTrack.id)
        persistPlaybackState(force = true)
    }

    fun toggleShuffle() {
        val state = _playerState.value
        val newState = !state.isShuffleEnabled
        shuffleNavigator.reset(if (newState) state.currentIndex else null, state.queue.size)
        _playerState.update { it.copy(isShuffleEnabled = newState) }
        syncPauseAtEndOfMediaItems()
        persistPlaybackState(force = true)
    }

    fun playRandomTrack() {
        val state = _playerState.value
        if (state.queue.isEmpty()) return
        if (state.queue.size == 1) {
            seekTo(0)
            play()
            return
        }
        val randomIndex = shuffleNavigator.jumpToNewRandom(state.currentIndex, state.queue) ?: return
        val randomTrack = state.queue.getOrNull(randomIndex) ?: return
        _playerState.update {
            it.copy(
                currentTrack = randomTrack,
                currentIndex = randomIndex,
                currentPositionMs = 0L,
                durationMs = randomTrack.durationMs,
                isShuffleEnabled = true
            )
        }
        syncPauseAtEndOfMediaItems()
        seekToQueueIndex(randomIndex, randomTrack.id)
        persistPlaybackState(force = true)
    }

    fun cycleRepeatMode() {
        val nextMode = _playerState.value.repeatMode.next()
        _playerState.update { it.copy(repeatMode = nextMode) }
        // Sync ExoPlayer's native repeat so auto-advance works correctly
        exoPlayer.repeatMode = when (nextMode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        }
        syncPauseAtEndOfMediaItems()
        persistPlaybackState(force = true)
    }

    // ---------------------------------------------------------------------------
    // Queue management — all mutations also sync the ExoPlayer playlist
    // ---------------------------------------------------------------------------

    fun addToQueue(track: TrackEntity) {
        if (File(track.filePath).exists()) {
            exoPlayer.addMediaItem(buildMediaItem(track))
        }
        _playerState.update { state -> state.copy(queue = state.queue + track) }
    }

    fun playNext(track: TrackEntity) {
        val insertPos = (_playerState.value.currentIndex + 1).coerceAtMost(_playerState.value.queue.size)
        if (File(track.filePath).exists()) {
            val exoInsertPos = insertPos.coerceAtMost(exoPlayer.mediaItemCount)
            exoPlayer.addMediaItem(exoInsertPos, buildMediaItem(track))
        }
        _playerState.update { state ->
            val mutable = state.queue.toMutableList()
            mutable.add(insertPos, track)
            state.copy(queue = mutable)
        }
    }

    fun removeFromQueue(index: Int) {
        _playerState.update { state ->
            if (index in state.queue.indices) {
                val mutable = state.queue.toMutableList()
                mutable.removeAt(index)
                val newIndex = when {
                    index < state.currentIndex -> state.currentIndex - 1
                    index == state.currentIndex -> state.currentIndex.coerceAtMost(mutable.size - 1)
                    else -> state.currentIndex
                }
                if (state.isShuffleEnabled) {
                    shuffleNavigator.reset(newIndex, mutable.size)
                }
                state.copy(queue = mutable, currentIndex = newIndex)
            } else state
        }
    }

    fun reorderQueue(from: Int, to: Int) {
        _playerState.update { state ->
            if (from in state.queue.indices && to in state.queue.indices) {
                val mutable = state.queue.toMutableList()
                val item = mutable.removeAt(from)
                mutable.add(to, item)
                val currentTrack = state.currentTrack
                val newIndex = currentTrack?.let { track -> mutable.indexOfFirst { it.id == track.id } } ?: state.currentIndex
                if (state.isShuffleEnabled) {
                    shuffleNavigator.reset(newIndex, mutable.size)
                }
                state.copy(queue = mutable, currentIndex = newIndex)
            } else state
        }
        // Reload ExoPlayer playlist to match the new order, keeping the current track playing
        val state = _playerState.value
        loadQueueIntoPlayer(state.queue, state.currentIndex)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        exoPlayer.playbackParameters = PlaybackParameters(clamped)
        _playerState.update { it.copy(playbackSpeed = clamped) }
    }

    fun setCrossfadeDuration(durationMs: Long) {
        val valid = if (durationMs <= 0L) 0L else durationMs.coerceIn(1000L, 10_000L)
        _playerState.update { it.copy(crossfadeDurationMs = valid) }
        if (valid == 0L) {
            restoreFullVolume()
        }
    }

    private fun startCrossfadeIn() {
        val duration = _playerState.value.crossfadeDurationMs
        if (duration <= 0) return
        crossfadeGeneration++
        val generation = crossfadeGeneration
        crossfadeJob?.cancel()
        outgoingFadeJob?.cancel()
        outgoingFadeJob = null
        exoPlayer.volume = 0f
        crossfadeJob = scope.launch {
            try {
                repeat(40) { step ->
                    if (generation != crossfadeGeneration) return@launch
                    exoPlayer.volume = (step + 1).toFloat() / 40f
                    delay((duration / 40).coerceAtLeast(1L))
                }
            } finally {
                if (generation == crossfadeGeneration) {
                    exoPlayer.volume = 1f
                    crossfadeJob = null
                }
            }
        }
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _playerState.update { it.copy(sleepTimerMinutes = null) }
            return
        }
        _playerState.update { it.copy(sleepTimerMinutes = minutes, stopAfterCurrentTrack = false) }
        sleepTimerJob = scope.launch {
            delay(minutes * 60_000L)
            pause()
            _playerState.update { it.copy(sleepTimerMinutes = null) }
        }
    }

    fun setStopAfterCurrentTrack(enabled: Boolean) {
        sleepTimerJob?.cancel()
        _playerState.update { it.copy(stopAfterCurrentTrack = enabled, sleepTimerMinutes = null) }
        syncPauseAtEndOfMediaItems()
    }

    // ---------------------------------------------------------------------------
    // Internal auto-advance logic
    // ---------------------------------------------------------------------------

    private fun handleTrackEnded() {
        if (_playerState.value.stopAfterCurrentTrack) {
            restoreFullVolume()
            _playerState.update { it.copy(stopAfterCurrentTrack = false, isPlaying = false) }
            exoPlayer.pause()
            exoPlayer.seekTo(0)
            return
        }
        when (_playerState.value.repeatMode) {
            RepeatMode.ONE -> {
                restoreFullVolume()
                seekTo(0)
                play()
            }
            RepeatMode.ALL -> skipToNext()
            RepeatMode.OFF -> {
                val state = _playerState.value
                if (state.isShuffleEnabled || state.currentIndex < state.queue.size - 1) {
                    skipToNext()
                } else {
                    restoreFullVolume()
                    _playerState.update { it.copy(currentIndex = 0, currentTrack = it.queue.firstOrNull()) }
                    pause()
                    seekTo(0)
                }
            }
        }
    }

    fun release() {
        persistPlaybackState(force = true)
        stopPositionTicker()
        restoreFullVolume()
        audioDeviceCallback?.let { audioManager?.unregisterAudioDeviceCallback(it) }
        audioDeviceCallback = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        exoPlayer.release()
    }

    companion object {
        private fun buildDefaultExoPlayer(context: Context): ExoPlayer =
            ExoPlayer.Builder(context)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    true
                )
                .setHandleAudioBecomingNoisy(true)
                .build()
    }
}
