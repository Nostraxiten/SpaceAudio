package com.spaceaudio.app.ui.screens.import_audio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.spaceaudio.app.data.local.entity.TrackEntity
import com.spaceaudio.app.core.source.UrlListParser
import com.spaceaudio.app.ui.components.GlassmorphicCard
import com.spaceaudio.app.ui.components.NeonButton
import com.spaceaudio.app.ui.theme.ElectricEmerald
import com.spaceaudio.app.ui.theme.LaserPink
import com.spaceaudio.app.ui.theme.NebulaViolet
import com.spaceaudio.app.ui.theme.NeonCyan
import com.spaceaudio.app.ui.theme.SpaceCardBorder
import com.spaceaudio.app.ui.theme.SpaceDarkBg
import com.spaceaudio.app.ui.theme.SpaceBackgroundBrush
import com.spaceaudio.app.ui.theme.SpaceSurfaceSubtle
import com.spaceaudio.app.ui.theme.TextMuted
import com.spaceaudio.app.ui.theme.TextPrimary
import com.spaceaudio.app.ui.theme.TextSecondary
import com.spaceaudio.app.ui.theme.textColorOn

@Composable
fun ImportAudioScreen(
    viewModel: ImportAudioViewModel,
    onPlayTrack: (TrackEntity) -> Unit,
    onNavigateToLibrary: () -> Unit = {},
    onPlayBatch: (List<TrackEntity>) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    LaunchedEffect(uiState.noticeMessage) {
        uiState.noticeMessage?.let { message ->
            onShowMessage(message)
            viewModel.clearNotice()
        }
    }
    var showBatchEditor by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var batchEditorText by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                viewModel.onBatchTextChanged(content)
                batchEditorText = content
                showBatchEditor = true
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(SpaceBackgroundBrush)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ── Header ────────────────────────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Importar Audio",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                )
                Text(
                    text = "YouTube, TikTok y enlaces de audio · individual o en lote",
                    style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(NeonCyan.copy(alpha = 0.15f))
                    .border(1.dp, NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "YT • TT",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ── Mode Switcher: URL vs Lista (.txt) ────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SpaceSurfaceSubtle)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val singleSelected = uiState.importMode == ImportMode.SINGLE_URL
            val batchSelected = uiState.importMode == ImportMode.BATCH_LIST

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (singleSelected) NeonCyan else Color.Transparent)
                    .clickable { viewModel.setImportMode(ImportMode.SINGLE_URL) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "URL Individual",
                    color = if (singleSelected) textColorOn(NeonCyan) else TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (batchSelected) NeonCyan else Color.Transparent)
                    .clickable { viewModel.setImportMode(ImportMode.BATCH_LIST) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Varias URLs",
                    color = if (batchSelected) textColorOn(NeonCyan) else TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        if (uiState.isRestoredBatchDraft && uiState.importMode != ImportMode.BATCH_LIST) {
            GlassmorphicCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Borrador de URLs guardado", color = TextPrimary, fontWeight = FontWeight.Bold)
                        Text("${uiState.parsedBatchUrls.size} enlaces por importar", color = TextSecondary, fontSize = 12.sp)
                    }
                    TextButton(onClick = {
                        viewModel.setImportMode(ImportMode.BATCH_LIST)
                        batchEditorText = uiState.batchTextInput
                        showBatchEditor = true
                    }) { Text("Recuperar", color = TextPrimary) }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (uiState.importMode == ImportMode.BATCH_LIST) {
            // ── Batch ("Lista") Card ──────────────────────────────────────
            GlassmorphicCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "LISTA DE URLS (EN ORDEN)",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        if (uiState.parsedBatchUrls.isNotEmpty()) {
                            Text(
                                text = "${uiState.parsedBatchUrls.size} URLs",
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (uiState.isRestoredBatchDraft && uiState.parsedBatchUrls.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("Borrador recuperado: ${uiState.parsedBatchUrls.size} URLs pendientes", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NeonButton(
                            text = if (uiState.parsedBatchUrls.isEmpty()) "Añadir o pegar URLs" else "Editar URLs (${uiState.parsedBatchUrls.size})",
                            onClick = {
                                batchEditorText = uiState.batchTextInput
                                showBatchEditor = true
                            },
                            icon = Icons.Default.ContentPaste,
                            enabled = !uiState.isBatchDownloading,
                            accentColor = NeonCyan,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { filePickerLauncher.launch(arrayOf("text/plain", "application/json", "*/*")) },
                            enabled = !uiState.isBatchDownloading,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(SpaceSurfaceSubtle)
                        ) {
                            Icon(Icons.Default.Description, contentDescription = "Importar un archivo de texto existente", tint = TextSecondary)
                        }
                    }
                    if (uiState.parsedBatchUrls.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            uiState.parsedBatchUrls.take(3).joinToString("\n") + if (uiState.parsedBatchUrls.size > 3) "\n… y ${uiState.parsedBatchUrls.size - 3} más" else "",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (uiState.parsedBatchUrls.isNotEmpty() && !uiState.isBatchDownloading) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            NeonButton(
                                text = "Descargar lista (${uiState.parsedBatchUrls.size})",
                                onClick = {
                                    keyboardController?.hide()
                                    viewModel.startBatchImport()
                                },
                                icon = Icons.Default.PlaylistPlay,
                                accentColor = NeonCyan,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { viewModel.clearBatch() },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SpaceSurfaceSubtle)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Limpiar lista",
                                    tint = TextSecondary
                                )
                            }
                        }
                    }

                    // Batch live progress
                    if (uiState.isBatchDownloading) {
                        Spacer(modifier = Modifier.height(16.dp))
                        val progressRatio = if (uiState.batchTotalCount > 0) {
                            uiState.batchCurrentIndex.toFloat() / uiState.batchTotalCount.toFloat()
                        } else 0f
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Descargando ${uiState.batchCurrentIndex} de ${uiState.batchTotalCount}...",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${(progressRatio * 100).toInt()}%",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { progressRatio },
                            color = NeonCyan,
                            trackColor = SpaceSurfaceSubtle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = uiState.batchCurrentUrl,
                            color = TextMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        // ── Live "ya puedes escuchar" banner ──────────────
                        if (uiState.batchSucceededTracks.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(NeonCyan.copy(alpha = 0.10f))
                                    .border(1.dp, NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "✓ ${uiState.batchSucceededTracks.size} canciones listas",
                                            color = TextPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Puedes escucharlas mientras continúa la descarga",
                                            color = TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        // Reproducir la primera guardada
                                        IconButton(
                                            onClick = {
                                                onPlayBatch(uiState.batchSucceededTracks)
                                            },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(NeonCyan)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = "Reproducir canciones descargadas",
                                                tint = Color.Black,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        // Ir a la biblioteca
                                        IconButton(
                                            onClick = { onNavigateToLibrary() },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(SpaceSurfaceSubtle)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.LibraryMusic,
                                                contentDescription = "Ver en biblioteca",
                                                tint = NeonCyan,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Batch completed summary
                    if (uiState.batchCompleted || uiState.batchFailedItems.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ElectricEmerald.copy(alpha = 0.12f))
                                .border(1.dp, ElectricEmerald.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(14.dp)
                        ) {
                            Column {
                                Text(
                                    text = buildString {
                                        if (uiState.batchCompleted) {
                                            append("Lista completada: ${uiState.batchSucceededTracks.size} nuevas")
                                        } else {
                                            append("${uiState.batchFailedItems.size} canciones pendientes de reintento")
                                        }
                                        if (uiState.batchSkippedCount > 0) {
                                            append(", ${uiState.batchSkippedCount} saltadas")
                                        }
                                        if (uiState.batchFailedItems.isNotEmpty()) {
                                            append(", ${uiState.batchFailedItems.size} fallidas")
                                        }
                                    },
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (uiState.batchSucceededTracks.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        NeonButton(
                                            text = "▶ Reproducir todas",
                                            onClick = { onPlayBatch(uiState.batchSucceededTracks) },
                                            icon = Icons.Default.PlayArrow,
                                            accentColor = NeonCyan,
                                            modifier = Modifier.weight(1f)
                                        )
                                        NeonButton(
                                            text = "Biblioteca",
                                            onClick = { onNavigateToLibrary() },
                                            icon = Icons.Default.LibraryMusic,
                                            accentColor = ElectricEmerald,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                // ── Retry failed button ─────────────────────
                                if (uiState.batchFailedItems.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    NeonButton(
                                        text = "🔄 Reintentar ${uiState.batchFailedItems.size} fallidas",
                                        onClick = { viewModel.retryFailed() },
                                        icon = Icons.Default.Refresh,
                                        accentColor = LaserPink,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    // Show list of failed URLs
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "URLs fallidas:",
                                            color = TextSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        uiState.batchFailedItems.forEach { failure ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(LaserPink.copy(alpha = 0.08f))
                                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.Top,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Warning,
                                                    contentDescription = null,
                                                    tint = LaserPink,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Column {
                                                    Text(
                                                        text = failure.url,
                                                        color = TextSecondary,
                                                        fontSize = 10.sp,
                                                        maxLines = 1,
                                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = failure.reason,
                                                        color = TextPrimary,
                                                        fontSize = 10.sp,
                                                        maxLines = 2,
                                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(80.dp))
            return@Column
        }

        // ── URL Input Card ────────────────────────────────────────────────
        GlassmorphicCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "URL (YOUTUBE / TIKTOK / AUDIO)",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    // Live provider badge
                    if (uiState.detectedProvider != null) {
                        val badgeColor = when (uiState.detectedProvider) {
                            "YouTube"      -> LaserPink
                            "TikTok"       -> NeonCyan
                            "Direct Audio" -> ElectricEmerald
                            else           -> NeonCyan
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeColor.copy(alpha = 0.15f))
                                .border(1.dp, badgeColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "✓ ${uiState.detectedProvider}",
                                color = TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = uiState.urlInput,
                    onValueChange = { viewModel.onUrlChanged(it) },
                    placeholder = {
                        Text(
                            "YouTube, Spotify o URL directa…",
                            color = TextMuted,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (uiState.urlInput.isNotEmpty()) {
                                IconButton(
                                    onClick = { viewModel.onUrlChanged("") },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear URL",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            // Paste button
                            IconButton(
                                onClick = {
                                    clipboardManager.getText()?.text?.let { clip ->
                                        viewModel.onUrlChanged(clip)
                                        keyboardController?.hide()
                                    }
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentPaste,
                                    contentDescription = "Paste from clipboard",
                                    tint = NeonCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    },
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = {
                        keyboardController?.hide()
                        viewModel.analyzeUrl()
                    }),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SpaceSurfaceSubtle,
                        unfocusedContainerColor = SpaceSurfaceSubtle,
                        focusedBorderColor = if (uiState.isValidUrl) NeonCyan else SpaceCardBorder,
                        unfocusedBorderColor = if (uiState.isValidUrl) NeonCyan.copy(alpha = 0.5f) else SpaceCardBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = NeonCyan
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Show analyze button only when no auto-analysis happened (non-YouTube/TikTok or manual re-check)
                val showAnalyzeButton = uiState.urlInput.isNotBlank() &&
                    uiState.detectedProvider != "YouTube" &&
                    uiState.detectedProvider != "YouTube Playlist" &&
                    uiState.detectedProvider != "TikTok" &&
                    !uiState.isAnalyzing &&
                    !uiState.isDownloading &&
                    uiState.importedTrack == null

                if (uiState.detectedPlaylistIdForVideoUrl != null && !uiState.isAnalyzing && !uiState.isDownloading && uiState.youtubePlaylist == null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(onClick = { keyboardController?.hide(); viewModel.loadYouTubePlaylist() }) {
                        Icon(Icons.Default.PlaylistPlay, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Esta URL incluye una lista de YouTube · Cargar lista completa", color = TextPrimary, fontSize = 12.sp)
                    }
                }

                AnimatedVisibility(visible = showAnalyzeButton) {
                    Column {
                        Spacer(modifier = Modifier.height(12.dp))
                        NeonButton(
                            text = "Analyze URL",
                            onClick = { keyboardController?.hide(); viewModel.analyzeUrl() },
                            isLoading = uiState.isAnalyzing,
                            enabled = !uiState.isDownloading,
                            accentColor = NeonCyan
                        )
                    }
                }

                // Inline analyzing indicator
                AnimatedVisibility(visible = uiState.isAnalyzing) {
                    Column {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CircularProgressIndicator(
                                color = NeonCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Fetching track info...",
                                color = TextPrimary,
                                fontSize = 13.sp
                            )
                            TextButton(onClick = { viewModel.cancelCurrentWork() }) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Parar búsqueda")
                            }
                        }
                    }
                }
            }
        }

        // ── Error Banner ──────────────────────────────────────────────────
        AnimatedVisibility(
            visible = uiState.errorMessage != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            uiState.errorMessage?.let { errorMsg ->
                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(LaserPink.copy(alpha = 0.12f))
                        .border(1.dp, LaserPink.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = LaserPink,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (uiState.detectedProvider == "Spotify") "Spotify import unavailable" else "Download failed",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = errorMsg,
                                color = TextPrimary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                        IconButton(
                            onClick = { viewModel.dismissError() },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Dismiss error",
                                tint = LaserPink.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // ── YouTube Playlist Preview & Selection ──────────────────────────
        AnimatedVisibility(
            visible = uiState.youtubePlaylist != null && !uiState.isAnalyzing && !uiState.isDownloading,
            enter = fadeIn(tween(300)) + expandVertically(tween(300)),
            exit = fadeOut() + shrinkVertically()
        ) {
            uiState.youtubePlaylist?.let { playlist ->
                val selectedCount = playlist.items.count { it.url in uiState.selectedPlaylistItemUrls }
                Column {
                    Spacer(modifier = Modifier.height(18.dp))
                    GlassmorphicCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = NeonCyan.copy(alpha = 0.5f)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "LISTA DE YOUTUBE",
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = "$selectedCount / ${playlist.items.size} seleccionadas",
                                    color = TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = playlist.title,
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = playlist.author,
                                color = TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextButton(onClick = { viewModel.selectAllPlaylistItems() }) {
                                    Text("Marcar todas", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                TextButton(onClick = { viewModel.deselectAllPlaylistItems() }) {
                                    Text("Desmarcar todas", color = TextSecondary, fontSize = 12.sp)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                playlist.items.forEach { item ->
                                    val isSelected = item.url in uiState.selectedPlaylistItemUrls
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isSelected) NeonCyan.copy(alpha = 0.12f) else SpaceSurfaceSubtle)
                                            .border(
                                                width = 1.dp,
                                                color = if (isSelected) NeonCyan.copy(alpha = 0.55f) else SpaceCardBorder,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable { viewModel.togglePlaylistItem(item.url) }
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = { viewModel.togglePlaylistItem(item.url) },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = NeonCyan,
                                                checkmarkColor = textColorOn(NeonCyan),
                                                uncheckedColor = TextSecondary
                                            )
                                        )
                                        AsyncImage(
                                            model = item.thumbnailUrl,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(SpaceSurfaceSubtle)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                color = TextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val durationLabel = if (item.durationMs > 0L) {
                                                " · %d:%02d".format(item.durationMs / 60_000L, (item.durationMs % 60_000L) / 1_000L)
                                            } else ""
                                            Text(
                                                text = "${item.author}$durationLabel",
                                                color = TextSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = item.url,
                                                color = TextMuted,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            NeonButton(
                                text = "Descargar seleccionadas ($selectedCount)",
                                onClick = {
                                    keyboardController?.hide()
                                    viewModel.downloadSelectedPlaylistItems()
                                },
                                icon = Icons.Default.Download,
                                enabled = selectedCount > 0,
                                accentColor = NeonCyan
                            )
                        }
                    }
                }
            }
        }

        // ── Metadata Preview Card ─────────────────────────────────────────
        AnimatedVisibility(
            visible = uiState.previewMetadata != null && !uiState.isDownloading && uiState.importedTrack == null,
            enter = fadeIn(tween(300)) + expandVertically(tween(300)),
            exit = fadeOut() + shrinkVertically()
        ) {
            uiState.previewMetadata?.let { meta ->
                Column {
                    Spacer(modifier = Modifier.height(20.dp))
                    GlassmorphicCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = NeonCyan.copy(alpha = 0.5f)
                    ) {
                        Column {
                            // Section header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (uiState.detectedProvider == "Spotify") "SPOTIFY TRACK PREVIEW" else "TRACK PREVIEW",
                                    color = TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                )
                                // Re-analyze button
                                IconButton(
                                    onClick = { viewModel.analyzeUrl() },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Re-analyze",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Thumbnail + basic info
                            Row(modifier = Modifier.fillMaxWidth()) {
                                if (!meta.thumbnailUrl.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .size(90.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(SpaceSurfaceSubtle)
                                            .border(1.dp, NeonCyan.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                                    ) {
                                        AsyncImage(
                                            model = meta.thumbnailUrl,
                                            contentDescription = "Track thumbnail",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        // YouTube play icon overlay
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .size(28.dp)
                                                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .align(Alignment.Center)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = meta.author,
                                        color = TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = meta.title,
                                        color = TextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        lineHeight = 20.sp
                                    )
                                    if (meta.durationMs > 0L) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        val mins = meta.durationMs / 60000
                                        val secs = (meta.durationMs % 60000) / 1000
                                        Text(
                                            text = "%d:%02d".format(mins, secs),
                                            color = TextMuted,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }

                            uiState.spotifyResolution?.let { match ->
                                Spacer(Modifier.height(10.dp))
                                val spotifyDuration = match.metadata.durationMs?.let { duration ->
                                    "%d:%02d".format(duration / 60_000L, (duration % 60_000L) / 1_000L)
                                } ?: "no disponible"
                                Text(
                                    "Elige la versión de YouTube · Spotify dura $spotifyDuration",
                                    color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(7.dp))
                                match.youtubeCandidates.forEachIndexed { index, candidate ->
                                    val selected = (uiState.selectedYouTubeUrl ?: match.youtubeCandidate.url) == candidate.url
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) NebulaViolet.copy(alpha = 0.18f) else SpaceSurfaceSubtle)
                                            .border(1.dp, if (selected) NebulaViolet else SpaceCardBorder, RoundedCornerShape(10.dp))
                                            .clickable { viewModel.onYouTubeCandidateSelected(candidate.url) }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = candidate.thumbnailUrl,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(7.dp))
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("${index + 1}. ${candidate.title}", color = TextPrimary, fontSize = 12.sp,
                                                maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                            val channel = candidate.uploader.ifBlank { candidate.artist }.ifBlank { "Canal desconocido" }
                                            val duration = candidate.durationMs?.let { "%d:%02d".format(it / 60_000L, (it % 60_000L) / 1000L) } ?: "duración no disponible"
                                            Text("$channel · $duration", color = TextSecondary, fontSize = 10.sp,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        if (selected) Icon(Icons.Default.CheckCircle, contentDescription = "Seleccionada", tint = NebulaViolet)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))

                            // Editable song title
                            Text(
                                text = "SONG TITLE",
                                color = TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                            Spacer(modifier = Modifier.height(5.dp))
                            OutlinedTextField(
                                value = uiState.customTitle,
                                onValueChange = { viewModel.onCustomTitleChanged(it) },
                                singleLine = true,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = NeonCyan.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = SpaceSurfaceSubtle,
                                    unfocusedContainerColor = SpaceSurfaceSubtle,
                                    focusedBorderColor = NeonCyan,
                                    unfocusedBorderColor = SpaceCardBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    cursorColor = NeonCyan
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            // Editable artist name
                            Text(
                                text = "ARTIST",
                                color = TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                            Spacer(modifier = Modifier.height(5.dp))
                            OutlinedTextField(
                                value = uiState.customArtist,
                                onValueChange = { viewModel.onCustomArtistChanged(it) },
                                singleLine = true,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = NebulaViolet.copy(alpha = 0.8f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = SpaceSurfaceSubtle,
                                    unfocusedContainerColor = SpaceSurfaceSubtle,
                                    focusedBorderColor = NebulaViolet,
                                    unfocusedBorderColor = SpaceCardBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    cursorColor = NebulaViolet
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(20.dp))

                            // Import button
                            NeonButton(
                                text = "Download & Save as MP3",
                                onClick = { viewModel.importAudio() },
                                icon = Icons.Default.Download,
                                accentColor = ElectricEmerald,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // ── Progress Card ─────────────────────────────────────────────────
        AnimatedVisibility(
            visible = uiState.isDownloading,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            uiState.downloadProgress?.let { prog ->
                Column {
                    Spacer(modifier = Modifier.height(20.dp))
                    GlassmorphicCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = NeonCyan.copy(alpha = 0.7f)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        color = NeonCyan,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = prog.message,
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val pctInt = (prog.progressPercent * 100).toInt()
                                Text(
                                    text = "$pctInt%",
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            val animatedProgress by animateFloatAsState(
                                targetValue = prog.progressPercent,
                                animationSpec = tween(400),
                                label = "download_progress"
                            )
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                color = NeonCyan,
                                trackColor = SpaceSurfaceSubtle,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )

                            // Byte progress hint
                            if (prog.totalBytes > 0L) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "${prog.bytesRead / 1024} KB / ${prog.totalBytes / 1024} KB",
                                    color = TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            TextButton(onClick = { viewModel.cancelCurrentWork() }, modifier = Modifier.align(Alignment.End)) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Cancelar descarga")
                            }
                        }
                    }
                }
            }
        }

        // ── Success Card ──────────────────────────────────────────────────
        AnimatedVisibility(
            visible = uiState.importedTrack != null,
            enter = fadeIn(tween(400)) + expandVertically(tween(400)),
            exit = fadeOut()
        ) {
            uiState.importedTrack?.let { track ->
                Column {
                    Spacer(modifier = Modifier.height(20.dp))
                    GlassmorphicCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = ElectricEmerald.copy(alpha = 0.7f)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            // Success icon with glow ring
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(64.dp)
                                    .background(ElectricEmerald.copy(alpha = 0.1f), CircleShape)
                                    .border(1.dp, ElectricEmerald.copy(alpha = 0.4f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = ElectricEmerald,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Saved to Downloads!",
                                color = TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${track.artist} — ${track.title}",
                                color = TextSecondary,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(ElectricEmerald.copy(alpha = 0.15f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "NEW",
                                    color = TextPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                NeonButton(
                                    text = "Play Now",
                                    onClick = { onPlayTrack(track) },
                                    icon = Icons.Default.PlayArrow,
                                    accentColor = NeonCyan,
                                     modifier = Modifier.weight(1f)
                                )
                                NeonButton(
                                    text = "Import Another",
                                    onClick = { viewModel.clearImport() },
                                    accentColor = NebulaViolet,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(80.dp))
    }

    if (showBatchEditor) {
        AlertDialog(
            onDismissRequest = { showBatchEditor = false },
            containerColor = SpaceDarkBg,
            title = { Text("Lista de URLs", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Pega o escribe una URL por línea. Admite YouTube, TikTok y enlaces directos de audio.", color = TextSecondary, fontSize = 13.sp)
                    TextButton(onClick = {
                        val pasted = clipboardManager.getText()?.text.orEmpty()
                        if (pasted.isNotBlank()) {
                            batchEditorText = listOf(batchEditorText.trimEnd(), pasted.trim()).filter { it.isNotBlank() }.joinToString("\n")
                        }
                    }) { Text("Pegar desde el portapapeles", color = TextPrimary) }
                    OutlinedTextField(
                        value = batchEditorText,
                        onValueChange = { batchEditorText = it },
                        placeholder = { Text("https://youtube.com/watch?v=…\nhttps://www.tiktok.com/@…/video/…", color = TextMuted, fontSize = 12.sp) },
                        minLines = 7,
                        maxLines = 12,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SpaceSurfaceSubtle,
                            unfocusedContainerColor = SpaceSurfaceSubtle,
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = SpaceCardBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = NeonCyan
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("${UrlListParser.parseUrls(batchEditorText).size} enlaces válidos detectados", color = TextSecondary, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.onBatchTextChanged(batchEditorText)
                    showBatchEditor = false
                }) { Text("Guardar borrador", color = TextPrimary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showBatchEditor = false }) { Text("Cancelar", color = TextSecondary) }
            }
        )
    }
}
