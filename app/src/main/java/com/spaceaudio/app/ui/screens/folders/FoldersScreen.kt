package com.spaceaudio.app.ui.screens.folders

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.widget.Toast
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spaceaudio.app.data.local.entity.FolderEntity
import com.spaceaudio.app.data.local.entity.TrackEntity
import com.spaceaudio.app.data.repository.AudioRepository
import com.spaceaudio.app.data.storage.LocalStorageManager
import com.spaceaudio.app.data.storage.ProfileManager
import com.spaceaudio.app.data.storage.ZipBackupManager
import com.spaceaudio.app.player.PlayerState
import com.spaceaudio.app.ui.components.NeonButton
import com.spaceaudio.app.ui.components.TrackItem
import com.spaceaudio.app.ui.theme.ElectricEmerald
import com.spaceaudio.app.ui.theme.LaserPink
import com.spaceaudio.app.ui.theme.NebulaViolet
import com.spaceaudio.app.ui.theme.NeonCyan
import com.spaceaudio.app.ui.theme.SpaceBlack
import com.spaceaudio.app.ui.theme.SpaceCardBg
import com.spaceaudio.app.ui.theme.SpaceCardBorder
import com.spaceaudio.app.ui.theme.SpaceDarkBg
import com.spaceaudio.app.ui.theme.SpaceBackgroundBrush
import com.spaceaudio.app.ui.theme.SpaceSurfaceSubtle
import com.spaceaudio.app.ui.theme.TextMuted
import com.spaceaudio.app.ui.theme.TextPrimary
import com.spaceaudio.app.ui.theme.TextSecondary
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import java.io.File

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FoldersScreen(
    audioRepository: AudioRepository,
    playerState: PlayerState,
    onTrackClick: (TrackEntity, List<TrackEntity>) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onDeleteTrack: (TrackEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val folders by audioRepository.getAllFolders().collectAsState(initial = emptyList())
    val libraryTracks by audioRepository.getAllTracks().collectAsState(initial = emptyList())
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var folderToDelete by remember { mutableStateOf<FolderEntity?>(null) }
    var isZipBusy by remember { mutableStateOf(false) }
    // Multi-select state for folder detail view
    var selectedTrackIds by remember { mutableStateOf(emptySet<Long>()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var showMoveToFolderDialog by remember { mutableStateOf(false) }
    var singleTrackToMove by remember { mutableStateOf<TrackEntity?>(null) }
    val isSelectionMode = selectedTrackIds.isNotEmpty()
    var zipProgressCurrent by remember { mutableStateOf(0) }
    var zipProgressTotal by remember { mutableStateOf(0) }
    var zipProgressLabel by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val localStorageManager = remember { LocalStorageManager(context) }
    val profileManager = remember {
        (context.applicationContext as com.spaceaudio.app.SpaceAudioApplication).appContainer.profileManager
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isZipBusy = true
                zipProgressCurrent = 0
                zipProgressTotal = 0
                zipProgressLabel = "Preparando archivos..."
                val tracks = audioRepository.getAllTracksOnce()
                val playlists = audioRepository.getAllPlaylists().first()
                val playlistContents = playlists.associate { playlist ->
                    playlist.id to audioRepository.getTracksForPlaylist(playlist.id).first()
                }
                val res = context.contentResolver.openOutputStream(uri)?.use { out ->
                    ZipBackupManager.exportToZip(
                        outputStream = out,
                        tracks = tracks,
                        profileManager = profileManager,
                        playlists = playlists,
                        playlistContents = playlistContents
                    ) { current, total, name ->
                        zipProgressCurrent = current
                        zipProgressTotal = total
                        zipProgressLabel = name
                    }
                } ?: Result.failure(IllegalStateException("No se pudo abrir el archivo de destino"))
                isZipBusy = false
                res.onSuccess { count ->
                    Toast.makeText(context, "Exportadas $count canciones, listas y perfil a .zip", Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    Toast.makeText(context, "Error al exportar: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val importZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isZipBusy = true
                val res = context.contentResolver.openInputStream(uri)?.use { input ->
                    ZipBackupManager.importFromZip(
                        inputStream = input,
                        audioRepository = audioRepository,
                        localStorageManager = localStorageManager,
                        cacheDir = context.cacheDir,
                        profileManager = profileManager
                    )
                } ?: Result.failure(IllegalStateException("No se pudo leer el archivo .zip"))
                isZipBusy = false
                res.onSuccess { count ->
                    Toast.makeText(context, "Restauradas $count canciones y las listas incluidas en el .zip", Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    Toast.makeText(context, "Error al importar .zip: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val displayFolders = if (folders.isNotEmpty()) {
        val hasDownloads = folders.any { it.name.equals("Downloads", ignoreCase = true) }
        if (hasDownloads) folders else listOf(
            FolderEntity(name = "Downloads", path = "Default Download Storage")
        ) + folders
    } else {
        listOf(
            FolderEntity(name = "Downloads", path = "Default Download Storage")
        )
    }

    if (selectedFolder != null) {
        // Folder Detail View
        val currentFolder = selectedFolder!!
        val folderTracks by audioRepository.getTracksByFolder(currentFolder).collectAsState(initial = emptyList())
        val selectedTracks = folderTracks.filter { it.id in selectedTrackIds }
        val allFavorites = selectedTracks.isNotEmpty() && selectedTracks.all { it.isFavorite }

        // Reset selection when navigating to another folder
        BackHandler(enabled = isSelectionMode) { selectedTrackIds = emptySet() }
        BackHandler(enabled = !isSelectionMode && selectedFolder != null) {
            selectedFolder = null
        }

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(SpaceBackgroundBrush)
                .padding(top = 20.dp, start = 16.dp, end = 16.dp)
        ) {
            // Header: either selection action bar or normal header
            if (isSelectionMode) {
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
                        // Select all
                        IconButton(onClick = {
                            selectedTrackIds = if (selectedTrackIds.size == folderTracks.size) {
                                emptySet()
                            } else {
                                folderTracks.map { it.id }.toSet()
                            }
                        }) {
                            Icon(imageVector = Icons.Default.SelectAll, contentDescription = "Seleccionar todas", tint = NeonCyan)
                        }
                        // Move to folder
                        IconButton(onClick = {
                            singleTrackToMove = null
                            showMoveToFolderDialog = true
                        }) {
                            Icon(imageVector = Icons.Default.DriveFileMove, contentDescription = "Mover a carpeta", tint = NeonCyan)
                        }
                        // Toggle favorite
                        IconButton(onClick = {
                            scope.launch {
                                selectedTracks.forEach {
                                    audioRepository.setFavorite(it.id, !allFavorites)
                                }
                                selectedTrackIds = emptySet()
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = if (allFavorites) "Quitar favoritas" else "Marcar favoritas",
                                tint = LaserPink
                            )
                        }
                        // Delete
                        IconButton(onClick = { showBulkDeleteConfirm = true }) {
                            Icon(imageVector = Icons.Default.DeleteOutline, contentDescription = "Borrar seleccionadas", tint = LaserPink)
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(onClick = { selectedFolder = null }) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentFolder,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        )
                        Text(
                            text = "${folderTracks.size} canciones en esta carpeta",
                            style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary)
                        )
                    }
                    IconButton(
                        onClick = { openFolderInSystem(context, currentFolder) }
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = "Abrir carpeta en archivos",
                            tint = NeonCyan
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (folderTracks.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(imageVector = Icons.Default.MusicOff, contentDescription = null, tint = TextMuted, modifier = Modifier.size(56.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("No hay canciones en esta carpeta", color = TextSecondary, fontSize = 15.sp)
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 100.dp)
                ) {
                    items(folderTracks, key = { it.id }) { track ->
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
                                    selectedTrackIds = if (isSelected) selectedTrackIds - track.id else selectedTrackIds + track.id
                                } else {
                                    onTrackClick(track, folderTracks)
                                }
                            },
                            onLongClick = { selectedTrackIds = selectedTrackIds + track.id },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onMoveToFolder = {
                                singleTrackToMove = track
                                showMoveToFolderDialog = true
                            },
                            onDelete = { onDeleteTrack(track) }
                        )
                    }
                }
            }
        }

        // --- Bulk delete confirmation ---
        if (showBulkDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showBulkDeleteConfirm = false },
                containerColor = SpaceCardBg,
                title = { Text("Borrar ${selectedTracks.size} canciones", color = TextPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "Se eliminarán ${selectedTracks.size} canciones de la biblioteca y del almacenamiento local.",
                        color = TextSecondary, fontSize = 13.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        scope.launch {
                            selectedTracks.forEach { onDeleteTrack(it) }
                            selectedTrackIds = emptySet()
                            showBulkDeleteConfirm = false
                        }
                    }) {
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

        // --- Move to folder dialog ---
        if (showMoveToFolderDialog) {
            val availableFolders = folders.filter { f ->
                f.name != currentFolder
            }
            AlertDialog(
                onDismissRequest = {
                    showMoveToFolderDialog = false
                    singleTrackToMove = null
                },
                containerColor = SpaceCardBg,
                title = {
                    val n = singleTrackToMove?.let { 1 } ?: selectedTrackIds.size
                    Text(
                        "Mover ${if (n == 1) "canción" else "$n canciones"} a...",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (availableFolders.isEmpty()) {
                            Text("No hay otras carpetas disponibles.", color = TextSecondary, fontSize = 13.sp)
                        }
                        availableFolders.forEach { folder ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SpaceSurfaceSubtle)
                                    .clickable {
                                        scope.launch {
                                            val tracksToMove = singleTrackToMove?.let { listOf(it) }
                                                ?: folderTracks.filter { it.id in selectedTrackIds }
                                            tracksToMove.forEach { t ->
                                                audioRepository.moveTrackToFolder(t.id, folder.name)
                                            }
                                            showMoveToFolderDialog = false
                                            singleTrackToMove = null
                                            selectedTrackIds = emptySet()
                                            Toast.makeText(
                                                context,
                                                "${tracksToMove.size} ${if (tracksToMove.size == 1) "canción movida" else "canciones movidas"} a ${folder.name}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = NeonCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(folder.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = {
                        showMoveToFolderDialog = false
                        singleTrackToMove = null
                    }) {
                        Text("Cancelar", color = TextSecondary)
                    }
                }
            )
        }
    } else {
        // Main Folders View
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(SpaceBackgroundBrush)
                .padding(top = 20.dp, start = 16.dp, end = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Carpetas",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    )
                    Text(
                        text = "Organiza tu música local en carpetas",
                        style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = { openFolderInSystem(context, "Downloads") }
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = "Abrir carpeta de descargas",
                            tint = NeonCyan
                        )
                    }
                    ElevatedButton(
                        onClick = {
                            newFolderName = ""
                            showCreateDialog = true
                        },
                        colors = ButtonDefaults.elevatedButtonColors(
                            containerColor = NeonCyan,
                            contentColor = com.spaceaudio.app.ui.theme.textColorOn(NeonCyan)
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Nueva", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Quick Actions: Export ZIP, Import ZIP, Save Favorites Folder
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ElevatedButton(
                    onClick = {
                        exportZipLauncher.launch("SpaceAudio_Backup_${System.currentTimeMillis() / 1000}.zip")
                    },
                    enabled = !isZipBusy,
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = SpaceCardBg,
                        contentColor = NeonCyan
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(imageVector = Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Exportar .zip", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }

                ElevatedButton(
                    onClick = {
                        importZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                    },
                    enabled = !isZipBusy,
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = SpaceCardBg,
                        contentColor = ElectricEmerald
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(imageVector = Icons.Default.Unarchive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Importar .zip", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            ElevatedButton(
                onClick = {
                    scope.launch {
                        val savedCount = audioRepository.saveFavoritesToFolder("Favoritas")
                        val msg = if (savedCount > 0) {
                            "$savedCount favoritas guardadas en carpeta Favoritas"
                        } else {
                            "No tienes canciones marcadas como favoritas"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                },
                colors = ButtonDefaults.elevatedButtonColors(
                    containerColor = LaserPink.copy(alpha = 0.15f),
                    contentColor = LaserPink
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(imageVector = Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Guardar Favoritas en carpeta", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (isZipBusy) {
                val pct = if (zipProgressTotal > 0) (zipProgressCurrent.toFloat() / zipProgressTotal.toFloat()) else 0f
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SpaceCardBg)
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (zipProgressTotal > 0) {
                                "Comprimiendo $zipProgressCurrent / $zipProgressTotal..."
                            } else {
                                "Procesando .zip..."
                            },
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (zipProgressTotal > 0) {
                            Text(
                                text = "${(pct * 100).toInt()}%",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    if (zipProgressTotal > 0) {
                        LinearProgressIndicator(
                            progress = { pct },
                            color = NeonCyan,
                            trackColor = SpaceSurfaceSubtle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    } else {
                        LinearProgressIndicator(
                            color = NeonCyan,
                            trackColor = SpaceSurfaceSubtle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                    if (zipProgressLabel.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = zipProgressLabel,
                            color = TextMuted,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 100.dp)
            ) {
                items(displayFolders) { folder ->
                    FolderCard(
                        folder = folder,
                        trackCount = libraryTracks.count { it.folderName.equals(folder.name, ignoreCase = true) },
                        artworkUris = libraryTracks.asSequence()
                            .filter { it.folderName.equals(folder.name, ignoreCase = true) }
                            .mapNotNull { it.thumbnailUri?.takeIf(String::isNotBlank) }
                            .distinct()
                            .take(4)
                            .toList(),
                        onClick = {
                            selectedTrackIds = emptySet()
                            selectedFolder = folder.name
                        },
                        onDelete = if (!folder.name.equals("Downloads", ignoreCase = true)) {
                            { folderToDelete = folder }
                        } else null
                    )
                }
            }
        }
    }

    // Create Folder Dialog
    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = SpaceCardBg,
            title = {
                Text("Crear Nueva Carpeta", color = TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Column {
                    Text("Introduce el nombre para la carpeta de música:", color = TextSecondary, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        placeholder = { Text("Ej: Rock, Gym, Favoritos 2026...", color = TextMuted) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SpaceSurfaceSubtle,
                            unfocusedContainerColor = SpaceSurfaceSubtle,
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = SpaceCardBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newFolderName.isNotBlank()) {
                            scope.launch {
                                audioRepository.createFolder(newFolderName.trim())
                                showCreateDialog = false
                            }
                        }
                    }
                ) {
                    Text("Crear", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }
    // Delete Folder Confirmation Dialog
    folderToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { folderToDelete = null },
            containerColor = SpaceCardBg,
            title = {
                Text("Eliminar carpeta", color = TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "¿Eliminar la carpeta \"${target.name}\"? Sus canciones se moverán a Downloads para no perderlas.",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            audioRepository.deleteFolder(target.name)
                            folderToDelete = null
                        }
                    }
                ) {
                    Text("Eliminar", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { folderToDelete = null }) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
fun FolderCard(
    folder: FolderEntity,
    trackCount: Int = folder.trackCount,
    artworkUris: List<String> = emptyList(),
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDownloads = folder.name.equals("Downloads", ignoreCase = true)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SpaceCardBg)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isDownloads) ElectricEmerald.copy(alpha = 0.2f) else NebulaViolet.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            when {
                artworkUris.size >= 4 -> Column {
                    Row { artworkUris.take(2).forEach { uri -> AsyncImage(uri, null, contentScale = ContentScale.Crop, modifier = Modifier.size(31.dp)) } }
                    Row { artworkUris.drop(2).take(2).forEach { uri -> AsyncImage(uri, null, contentScale = ContentScale.Crop, modifier = Modifier.size(31.dp)) } }
                }
                artworkUris.isNotEmpty() -> AsyncImage(
                    model = artworkUris.first(), contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                )
                else -> Icon(
                    imageVector = if (isDownloads) Icons.Default.Download else Icons.Default.Folder,
                    contentDescription = null,
                    tint = if (isDownloads) ElectricEmerald else NebulaViolet,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.name,
                color = TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (isDownloads) "$trackCount canciones · tu colección local" else "$trackCount canciones · colección",
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 1
            )
        }

        if (onDelete != null) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Eliminar carpeta",
                    tint = LaserPink,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = TextMuted
        )
    }
}

private fun openFolderInSystem(context: Context, folderName: String) {
    val dir = if (folderName.equals("Downloads", ignoreCase = true)) {
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "downloads")
    } else {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        File(base, folderName)
    }
    if (!dir.exists()) dir.mkdirs()

    val absPath = dir.absolutePath
    val primaryMarker = "/storage/emulated/0/"
    val relativePath = if (absPath.startsWith(primaryMarker)) {
        absPath.removePrefix(primaryMarker)
    } else {
        "Android/data/${context.packageName}/files/${if (folderName.equals("Downloads", true)) Environment.DIRECTORY_DOWNLOADS else folderName}"
    }

    // Try Android system Files app via DocumentsContract first
    val opened = runCatching {
        val docUri = DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            "primary:$relativePath"
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(docUri, "vnd.android.document/directory")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
        true
    }.getOrElse { false }

    if (opened) return

    // Fallback: try generic folder intent (supported by some file managers like MIUI / Solid Explorer)
    val openedFallback = runCatching {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(absPath), "resource/folder")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrElse { false }

    if (!openedFallback) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("SpaceAudio Folder", absPath))
        Toast.makeText(
            context,
            "Ruta copiada al portapapeles:\n$absPath",
            Toast.LENGTH_LONG
        ).show()
    }
}
