package com.spaceaudio.app.ui.screens.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spaceaudio.app.data.local.entity.TrackEntity
import com.spaceaudio.app.data.local.entity.PlaylistEntity
import com.spaceaudio.app.data.repository.AudioRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryFilter {
    ALL,
    DOWNLOADS,
    FAVORITES
}

enum class LibrarySortOrder(val label: String) {
    NEWEST_FIRST("Más recientes"),
    OLDEST_FIRST("Más antiguas"),
    TITLE_ASC("A → Z"),
    TITLE_DESC("Z → A")
}

data class LibraryUiState(
    val searchQuery: String = "",
    val selectedFilter: LibraryFilter = LibraryFilter.ALL,
    val sortOrder: LibrarySortOrder = LibrarySortOrder.NEWEST_FIRST,
    val folderList: List<String> = emptyList(),
    val selectedPlaylistId: Long? = null
)

class LibraryViewModel(
    private val audioRepository: AudioRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    val folderNames: StateFlow<List<String>> = audioRepository.getAllFolderNames().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val playlists: StateFlow<List<PlaylistEntity>> = audioRepository.getAllPlaylists().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val downloadQueue: StateFlow<List<TrackEntity>> = audioRepository.getTracksByFolder("Downloads").stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val baseTracks = _uiState.flatMapLatest { state ->
        when {
            state.selectedPlaylistId != null -> audioRepository.getTracksForPlaylist(state.selectedPlaylistId)
            state.selectedFilter == LibraryFilter.DOWNLOADS -> audioRepository.getTracksByFolder("Downloads").map { downloads ->
                val query = state.searchQuery.trim()
                if (query.isBlank()) downloads else downloads.filter { track ->
                    track.title.contains(query, ignoreCase = true) || track.artist.contains(query, ignoreCase = true) ||
                        track.album.contains(query, ignoreCase = true)
                }
            }
            state.searchQuery.isNotBlank() -> audioRepository.searchTracks(state.searchQuery)
            state.selectedFilter == LibraryFilter.FAVORITES -> audioRepository.getFavoriteTracks()
            else -> audioRepository.getAllTracks()
        }
    }

    val tracks: StateFlow<List<TrackEntity>> = combine(baseTracks, _uiState) { list, state ->
        when (state.sortOrder) {
            LibrarySortOrder.NEWEST_FIRST -> list.sortedByDescending { it.addedTimestamp }
            LibrarySortOrder.OLDEST_FIRST -> list.sortedBy { it.addedTimestamp }
            LibrarySortOrder.TITLE_ASC -> list.sortedBy { it.title.lowercase() }
            LibrarySortOrder.TITLE_DESC -> list.sortedByDescending { it.title.lowercase() }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query, selectedPlaylistId = if (query.isNotBlank()) null else it.selectedPlaylistId) }
    }

    fun onPlaylistSelected(playlistId: Long?) {
        _uiState.update { it.copy(selectedPlaylistId = playlistId, searchQuery = "") }
    }

    fun onFilterSelected(filter: LibraryFilter) {
        _uiState.update { it.copy(selectedFilter = filter, selectedPlaylistId = null) }
    }

    fun onSortOrderSelected(sortOrder: LibrarySortOrder) {
        _uiState.update { it.copy(sortOrder = sortOrder) }
    }

    fun toggleFavorite(track: TrackEntity) {
        viewModelScope.launch {
            audioRepository.setFavorite(track.id, !track.isFavorite)
        }
    }

    fun deleteTrack(track: TrackEntity) {
        viewModelScope.launch {
            audioRepository.deleteTrack(track, deleteLocalFile = true)
        }
    }

    fun deleteTracks(tracks: List<TrackEntity>) {
        viewModelScope.launch {
            tracks.forEach { audioRepository.deleteTrack(it, deleteLocalFile = true) }
        }
    }

    fun setFavorites(tracks: List<TrackEntity>, isFavorite: Boolean) {
        viewModelScope.launch {
            tracks.forEach { audioRepository.setFavorite(it.id, isFavorite) }
        }
    }

    fun moveTracksToFolder(tracks: List<TrackEntity>, folderName: String) {
        viewModelScope.launch {
            tracks.forEach { audioRepository.moveTrackToFolder(it.id, folderName) }
        }
    }

    fun createPlaylistWithTracks(name: String, tracks: List<TrackEntity>) {
        viewModelScope.launch {
            val cleanName = name.trim()
            if (cleanName.isBlank() || tracks.isEmpty()) return@launch
            val playlistId = audioRepository.createPlaylist(cleanName)
            audioRepository.addTracksToPlaylist(playlistId, tracks)
        }
    }

    fun updateTrackMetadata(trackId: Long, title: String, artist: String) {
        viewModelScope.launch {
            audioRepository.updateTrackMetadata(trackId, title, artist)
        }
    }

    fun updateTrackArtwork(trackId: Long, uri: String) {
        viewModelScope.launch { audioRepository.updateTrackArtwork(trackId, uri) }
    }
}
