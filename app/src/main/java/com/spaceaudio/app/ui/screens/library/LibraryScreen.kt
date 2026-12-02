package com.spaceaudio.app.ui.screens.library

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spaceaudio.app.data.local.entity.TrackEntity
import com.spaceaudio.app.data.storage.ProfileManager
import com.spaceaudio.app.data.storage.AppThemeState
import com.spaceaudio.app.player.PlayerState
import com.spaceaudio.app.ui.components.NeonButton
import com.spaceaudio.app.ui.components.TrackItem
import com.spaceaudio.app.ui.theme.ElectricEmerald
import com.spaceaudio.app.ui.theme.LaserPink
import com.spaceaudio.app.ui.theme.NebulaViolet
import com.spaceaudio.app.ui.theme.NeonCyan
import com.spaceaudio.app.ui.theme.SpaceCardBg
import com.spaceaudio.app.ui.theme.SpaceCardBorder
import com.spaceaudio.app.ui.theme.SpaceDarkBg
import com.spaceaudio.app.ui.theme.SpaceBackgroundBrush
import com.spaceaudio.app.ui.theme.SpaceSurfaceSubtle
import com.spaceaudio.app.ui.theme.TextMuted
import com.spaceaudio.app.ui.theme.TextPrimary
import com.spaceaudio.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    playerState: PlayerState,
    onTrackClick: (TrackEntity, List<TrackEntity>) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onMoveToFolder: (TrackEntity) -> Unit,
    onNavigateToImport: () -> Unit,
    profileManager: ProfileManager? = null,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val tracks by viewModel.tracks.collectAsState()
    val downloadQueue by viewModel.downloadQueue.collectAsState()
    val folderNames by viewModel.folderNames.collectAsState()
    val playlists by viewModel.playlists.collectAsState()

    // 1-second ticker to re-evaluate the 5-minute [NEW] badge expiration dynamically
    var currentTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            currentTime = System.currentTimeMillis()
        }
    }

    var trackToEdit by remember { mutableStateOf<TrackEntity?>(null) }
    var selectedTrackIds by remember { mutableStateOf(emptySet<Long>()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var showBulkMoveDialog by remember { mutableStateOf(false) }
    var showBulkPlaylistDialog by remember { mutableStateOf(false) }
    var bulkPlaylistName by remember { mutableStateOf("") }
    var stylePlaylistId by remember { mutableStateOf<Long?>(null) }
    val context = LocalContext.current
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val editing = trackToEdit
        if (uri != null && editing != null) runCatching {
            val artworkDir = File(context.filesDir, "track_artwork").apply { mkdirs() }
            val suffix = when (context.contentResolver.getType(uri)) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                else -> "jpg"
            }
            val artwork = File(artworkDir, "track_${editing.id}_${System.currentTimeMillis()}.$suffix")
            context.contentResolver.openInputStream(uri)?.use { input -> artwork.outputStream().use(input::copyTo) }
                ?: error("No se pudo leer la imagen")
            viewModel.updateTrackArtwork(editing.id, Uri.fromFile(artwork).toString())
        }
    }
    val isSelectionMode = selectedTrackIds.isNotEmpty()

    BackHandler(enabled = isSelectionMode) {
        selectedTrackIds = emptySet()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(SpaceBackgroundBrush)
            .padding(top = 20.dp, start = 16.dp, end = 16.dp)
    ) {
        // Header (Spotify-style or Multi-Selection Action Bar)
        if (isSelectionMode) {
            val selectedTracks = tracks.filter { it.id in selectedTrackIds }
            val allFavorites = selectedTracks.isNotEmpty() && selectedTracks.all { it.isFavorite }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SpaceCardBg)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { selectedTrackIds = emptySet() }) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Cancelar", tint = TextPrimary)
                    }
                    Text(
                        text = "${selectedTrackIds.size} selec.",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        selectedTrackIds = if (selectedTrackIds.size == tracks.size) {
                            emptySet()
                        } else {
                            tracks.map { it.id }.toSet()
                        }
                    }) {
                        Icon(imageVector = Icons.Default.SelectAll, contentDescription = "Seleccionar todas", tint = NeonCyan)
                    }
                    IconButton(onClick = {
                        viewModel.setFavorites(selectedTracks, !allFavorites)
                        selectedTrackIds = emptySet()
                    }) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = if (allFavorites) "Quitar favoritas" else "Marcar favoritas",
                            tint = LaserPink
                        )
                    }
                    IconButton(onClick = { showBulkPlaylistDialog = true }) {
                        Icon(Icons.Default.PlaylistAdd, contentDescription = "Crear lista con seleccionadas", tint = NeonCyan)
                    }
                    IconButton(onClick = { showBulkMoveDialog = true }) {
                        Icon(Icons.Default.DriveFileMove, contentDescription = "Mover seleccionadas", tint = NeonCyan)
                    }
                    IconButton(onClick = { showBulkDeleteConfirm = true }) {
                        Icon(imageVector = Icons.Default.DeleteOutline, contentDescription = "Borrar seleccionadas", tint = LaserPink)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tu Biblioteca",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    )
                    Text(
                        text = "${tracks.size} canciones offline",
                        style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary)
                    )
                }
                if (tracks.isNotEmpty()) {
                    Button(
                        onClick = { onTrackClick(tracks.first(), if (uiState.selectedFilter == LibraryFilter.DOWNLOADS) downloadQueue else tracks) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = com.spaceaudio.app.ui.theme.textColorOn(NeonCyan)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Reproducir",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Search Bar
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = { viewModel.onSearchQueryChanged(it) },
            placeholder = { Text("Search songs, artists, albums...", color = TextMuted, fontSize = 13.sp) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = NeonCyan
                )
            },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                        Icon(imageVector = Icons.Default.Clear, contentDescription = "Clear", tint = TextSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SpaceSurfaceSubtle,
                unfocusedContainerColor = SpaceSurfaceSubtle,
                focusedBorderColor = NeonCyan,
                unfocusedBorderColor = SpaceCardBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Filter Chips (All, Downloads, Favorites)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 6.dp)
        ) {
            item {
                FilterChip(
                    selected = uiState.selectedFilter == LibraryFilter.ALL,
                    onClick = { viewModel.onFilterSelected(LibraryFilter.ALL) },
                    label = { Text("All Tracks") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.LibraryMusic,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeonCyan.copy(alpha = 0.2f),
                        selectedLabelColor = NeonCyan,
                        selectedLeadingIconColor = NeonCyan,
                        containerColor = SpaceCardBg,
                        labelColor = TextSecondary,
                        iconColor = TextMuted
                    )
                )
            }
            item {
                FilterChip(
                    selected = uiState.selectedFilter == LibraryFilter.DOWNLOADS,
                    onClick = { viewModel.onFilterSelected(LibraryFilter.DOWNLOADS) },
                    label = { Text("Downloads") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricEmerald.copy(alpha = 0.2f),
                        selectedLabelColor = ElectricEmerald,
                        selectedLeadingIconColor = ElectricEmerald,
                        containerColor = SpaceCardBg,
                        labelColor = TextSecondary,
                        iconColor = TextMuted
                    )
                )
            }
            item {
                FilterChip(
                    selected = uiState.selectedFilter == LibraryFilter.FAVORITES,
                    onClick = { viewModel.onFilterSelected(LibraryFilter.FAVORITES) },
                    label = { Text("Favorites") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LaserPink.copy(alpha = 0.2f),
                        selectedLabelColor = LaserPink,
                        selectedLeadingIconColor = LaserPink,
                        containerColor = SpaceCardBg,
                        labelColor = TextSecondary,
                        iconColor = TextMuted
                    )
                )
            }
        }

        if (playlists.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 6.dp)
            ) {
                item {
                    FilterChip(
                        selected = uiState.selectedPlaylistId == null,
                        onClick = { viewModel.onPlaylistSelected(null); profileManager?.applyContainerBackgroundStyle(null) },
                        label = { Text("Todas") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NebulaViolet.copy(alpha = 0.25f),
                            selectedLabelColor = NeonCyan,
                            containerColor = SpaceCardBg,
                            labelColor = TextSecondary
                        )
                    )
                }
                items(playlists, key = { "playlist-${it.id}" }) { playlist ->
                    FilterChip(
                        selected = uiState.selectedPlaylistId == playlist.id,
                        onClick = { viewModel.onPlaylistSelected(playlist.id); profileManager?.applyContainerBackgroundStyle("playlist:${playlist.id}") },
                        label = { Text(playlist.name) },
                        trailingIcon = { Text("✦", color = TextPrimary, modifier = Modifier.clickable { stylePlaylistId = playlist.id }.padding(start = 4.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NebulaViolet.copy(alpha = 0.25f),
                            selectedLabelColor = NeonCyan,
                            containerColor = SpaceCardBg,
                            labelColor = TextSecondary
                        )
                    )
                }
            }
        }

        // Sort Order Chips (Recientes, Antiguas, A-Z, Z-A)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            items(LibrarySortOrder.entries) { order ->
                val selected = uiState.sortOrder == order
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.onSortOrderSelected(order) },
                    label = { Text(order.label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeonCyan.copy(alpha = 0.18f),
                        selectedLabelColor = NeonCyan,
                        containerColor = SpaceSurfaceSubtle,
                        labelColor = TextMuted
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Track List / Empty State
        if (tracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 80.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicOff,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (uiState.searchQuery.isNotEmpty()) "No matching tracks found" else "Your library is empty",
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (uiState.searchQuery.isNotEmpty()) "Try searching for a different title or artist"
                        else "Paste a YouTube or Audio link to download your first song",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    if (uiState.searchQuery.isEmpty()) {
                        Spacer(modifier = Modifier.height(20.dp))
                        NeonButton(
                            text = "Import Audio Now",
                            onClick = onNavigateToImport,
                            icon = Icons.Default.Download,
                            accentColor = NeonCyan,
                            modifier = Modifier.width(220.dp)
                        )
                    }
                }
            }
        } else {
            AnimatedContent(
                targetState = uiState.selectedPlaylistId,
                transitionSpec = {
                    (slideInHorizontally(initialOffsetX = { it / 12 }, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
                        fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))) togetherWith
                        (slideOutHorizontally(targetOffsetX = { -it / 12 }, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
                            fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)))
                },
                label = "playlist-track-list"
            ) { _ ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 100.dp)
                ) {
                    items(tracks, key = { it.id }) { track ->
                        val isCurrent = playerState.currentTrack?.id == track.id
                        val isSelected = track.id in selectedTrackIds
                        TrackItem(
                        track = track,
                        isCurrentTrack = isCurrent,
                        isPlaying = isCurrent && playerState.isPlaying,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        onClick = {
                            if (isSelectionMode) {
                                selectedTrackIds = if (isSelected) {
                                    selectedTrackIds - track.id
                                } else {
                                    selectedTrackIds + track.id
                                }
                            } else {
                                onTrackClick(track, if (uiState.selectedFilter == LibraryFilter.DOWNLOADS) downloadQueue else tracks)
                            }
                        },
                        onLongClick = {
                            selectedTrackIds = selectedTrackIds + track.id
                        },
                        onToggleFavorite = { viewModel.toggleFavorite(track) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onMoveToFolder = { onMoveToFolder(track) },
                        onEditTrack = { trackToEdit = track },
                            onDelete = { viewModel.deleteTrack(track) },
                        )
                    }
                }
            }
        }
    }

    trackToEdit?.let { editing ->
        var titleInput by remember(editing.id) { mutableStateOf(editing.title) }
        var artistInput by remember(editing.id) { mutableStateOf(editing.artist) }

        AlertDialog(
            onDismissRequest = { trackToEdit = null },
            containerColor = SpaceCardBg,
            title = {
                Text("Editar canción", color = TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = { coverPicker.launch("image/*") }) {
                        Text("Cambiar portada", color = TextPrimary)
                    }
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Título", color = TextSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = SpaceCardBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = artistInput,
                        onValueChange = { artistInput = it },
                        label = { Text("Artista", color = TextSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = SpaceCardBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateTrackMetadata(editing.id, titleInput, artistInput)
                        trackToEdit = null
                    }
                ) {
                    Text("Guardar", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { trackToEdit = null }) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }

    if (showBulkDeleteConfirm) {
        val toDelete = tracks.filter { it.id in selectedTrackIds }
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            containerColor = SpaceCardBg,
            title = {
                Text("Borrar ${toDelete.size} canciones", color = TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "Se eliminarán ${toDelete.size} canciones de la biblioteca y del almacenamiento local.",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteTracks(toDelete)
                        selectedTrackIds = emptySet()
                        showBulkDeleteConfirm = false
                    }
                ) {
                    Text("Borrar", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }

    if (showBulkMoveDialog) {
        val selectedTracks = tracks.filter { it.id in selectedTrackIds }
        AlertDialog(
            onDismissRequest = { showBulkMoveDialog = false },
            containerColor = SpaceCardBg,
            title = { Text("Mover ${selectedTracks.size} canciones", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (listOf("Downloads") + folderNames).distinct().forEach { folder ->
                        TextButton(onClick = {
                            viewModel.moveTracksToFolder(selectedTracks, folder)
                            selectedTrackIds = emptySet()
                            showBulkMoveDialog = false
                        }) { Text(folder, color = TextPrimary) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showBulkMoveDialog = false }) { Text("Cancelar", color = TextSecondary) } }
        )
    }

    if (showBulkPlaylistDialog) {
        val selectedTracks = tracks.filter { it.id in selectedTrackIds }
        AlertDialog(
            onDismissRequest = { showBulkPlaylistDialog = false },
            containerColor = SpaceCardBg,
            title = { Text("Crear lista", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Añadir ${selectedTracks.size} canciones en el orden actual.", color = TextSecondary, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = bulkPlaylistName,
                        onValueChange = { bulkPlaylistName = it },
                        label = { Text("Nombre de la lista") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.createPlaylistWithTracks(bulkPlaylistName, selectedTracks)
                    selectedTrackIds = emptySet()
                    bulkPlaylistName = ""
                    showBulkPlaylistDialog = false
                }, enabled = bulkPlaylistName.isNotBlank()) { Text("Crear", color = TextPrimary) }
            },
            dismissButton = { TextButton(onClick = { showBulkPlaylistDialog = false }) { Text("Cancelar", color = TextSecondary) } }
        )
    }

    stylePlaylistId?.let { playlistId ->
        AlertDialog(
            onDismissRequest = { stylePlaylistId = null },
            containerColor = SpaceCardBg,
            title = { Text("Fondo de ${playlists.firstOrNull { it.id == playlistId }?.name.orEmpty()}", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Elige un degradado para esta lista; se aplicará al seleccionarla.", color = TextSecondary, fontSize = 12.sp)
                    AppThemeState.backgroundStyles.forEach { style ->
                        TextButton(onClick = { profileManager?.saveContainerBackgroundStyle("playlist:$playlistId", style.id); stylePlaylistId = null }) {
                            Text(style.name, color = TextPrimary)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { stylePlaylistId = null }) { Text("Cerrar", color = TextSecondary) } }
        )
    }
}
