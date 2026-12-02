package com.spaceaudio.app.ui.screens.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.spaceaudio.app.data.storage.AppThemeState
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.graphicsLayer
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.platform.LocalContext
import com.spaceaudio.app.data.local.entity.TrackEntity
import com.spaceaudio.app.player.PlayerState
import com.spaceaudio.app.player.RepeatMode
import com.spaceaudio.app.ui.components.NewBadge
import com.spaceaudio.app.ui.components.formatDuration
import com.spaceaudio.app.ui.theme.LaserPink
import com.spaceaudio.app.ui.theme.NebulaViolet
import com.spaceaudio.app.ui.theme.NeonCyan
import com.spaceaudio.app.ui.theme.SpaceBlack
import com.spaceaudio.app.ui.theme.SpaceCardBg
import com.spaceaudio.app.ui.theme.SpaceDarkBg
import com.spaceaudio.app.ui.theme.SpaceBackgroundBrush
import com.spaceaudio.app.ui.theme.SpaceSurfaceSubtle
import com.spaceaudio.app.ui.theme.TextMuted
import com.spaceaudio.app.ui.theme.TextPrimary
import com.spaceaudio.app.ui.theme.TextSecondary

@Composable
fun FullPlayerScreen(
    playerState: PlayerState,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onSleepTimer: (Int?) -> Unit,
    onStopAfterTrack: (Boolean) -> Unit,
    onCrossfadeChange: (Long) -> Unit,
    onTrackSelect: (TrackEntity) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onReorderQueue: (Int, Int) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playerState.currentTrack ?: return
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableFloatStateOf(0f) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showCrossfadeDialog by remember { mutableStateOf(false) }
    var crossfadeSeconds by remember(playerState.crossfadeDurationMs) {
        mutableFloatStateOf(if (playerState.crossfadeDurationMs > 0L) playerState.crossfadeDurationMs / 1000f else 3f)
    }
    val context = LocalContext.current
    var artworkColor by remember { mutableStateOf(AppThemeState.accentColor) }
    val backgroundArtwork = remember(track.thumbnailUri) {
        ImageRequest.Builder(context).data(track.thumbnailUri).size(160, 160).crossfade(false).build()
    }
    val nextArtworkUri = playerState.queue.getOrNull(
        if (playerState.currentIndex in playerState.queue.indices && playerState.queue.size > 1) (playerState.currentIndex + 1) % playerState.queue.size else -1
    )?.thumbnailUri
    LaunchedEffect(nextArtworkUri) {
        if (!nextArtworkUri.isNullOrBlank()) {
            context.imageLoader.enqueue(ImageRequest.Builder(context).data(nextArtworkUri).size(384, 384).build())
        }
    }
    LaunchedEffect(track.thumbnailUri) {
        val uri = track.thumbnailUri
        if (!uri.isNullOrBlank()) {
            val result = runCatching {
                context.imageLoader.execute(ImageRequest.Builder(context).data(uri).size(64, 64).allowHardware(false).build()).drawable as? BitmapDrawable
            }.getOrNull()
            result?.bitmap?.let { bitmap ->
                var red = 0L; var green = 0L; var blue = 0L; var count = 0L
                val xStep = (bitmap.width / 8).coerceAtLeast(1); val yStep = (bitmap.height / 8).coerceAtLeast(1)
                for (y in 0 until bitmap.height step yStep) for (x in 0 until bitmap.width step xStep) {
                    val pixel = bitmap.getPixel(x, y)
                    red += android.graphics.Color.red(pixel); green += android.graphics.Color.green(pixel); blue += android.graphics.Color.blue(pixel); count++
                }
                if (count > 0) artworkColor = Color(android.graphics.Color.rgb((red / count).toInt(), (green / count).toInt(), (blue / count).toInt()))
            }
        } else artworkColor = AppThemeState.accentColor
    }
    // Vinyl rotation animation when playing
    val infiniteTransition = rememberInfiniteTransition(label = "vinyl_rotate")
    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
            repeatMode = AnimRepeatMode.Restart
        ),
        label = "angle"
    )

    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    Box(modifier = modifier.fillMaxSize().background(artworkColor.copy(alpha = if (AppThemeState.ambientMotionEnabled) 0.10f else 0.035f))) {
    if (!track.thumbnailUri.isNullOrBlank() && AppThemeState.ambientMotionEnabled) {
        AsyncImage(
            model = backgroundArtwork,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(42.dp),
            alpha = 0.22f
        )
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragOffsetX = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        dragOffsetX += dragAmount
                    },
                    onDragEnd = {
                        if (dragOffsetX < -80f) {
                            onSkipNext()
                        } else if (dragOffsetX > 80f) {
                            onSkipPrevious()
                        }
                        dragOffsetX = 0f
                    },
                    onDragCancel = { dragOffsetX = 0f }
                )
            }
            .background(
                SpaceBackgroundBrush
            )
            .padding(horizontal = 22.dp)
            .padding(top = 28.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Minimize",
                    tint = TextPrimary,
                    modifier = Modifier.size(32.dp)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "PLAYING FROM",
                    color = TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = track.folderName.uppercase(),
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            IconButton(onClick = { showQueueSheet = true }) {
                Icon(
                    imageVector = Icons.Default.QueueMusic,
                    contentDescription = "Queue",
                    tint = TextPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Center Artwork / Vinyl pulsing animation
        Box(
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .aspectRatio(1f)
                .then(if (AppThemeState.coverFrameStyleId == "glow") Modifier.shadow(
                    elevation = 28.dp,
                    shape = CircleShape,
                    ambientColor = NeonCyan.copy(alpha = 0.4f),
                    spotColor = NebulaViolet.copy(alpha = 0.6f)
                ) else Modifier)
                .clip(CircleShape)
                .background(SpaceDarkBg)
                .then(if (AppThemeState.coverFrameStyleId == "none") Modifier else Modifier.border(if (AppThemeState.coverFrameStyleId == "glow") 3.dp else 2.dp, if (AppThemeState.coverFrameStyleId == "cover") AppThemeState.accentColor else NeonCyan.copy(alpha = 0.55f), CircleShape))
                .graphicsLayer { rotationZ = if (playerState.isPlaying) rotationAngle else 0f },
            contentAlignment = Alignment.Center
        ) {
            key(track.id) {
                Crossfade(targetState = track.thumbnailUri, animationSpec = tween(220), label = "track-cover-${track.id}") { thumbnailUri ->
                    var coverFailed by remember(track.id, thumbnailUri) { mutableStateOf(false) }
                    if (!thumbnailUri.isNullOrBlank() && !coverFailed) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(thumbnailUri).memoryCacheKey("track-cover-${track.id}-$thumbnailUri").crossfade(false).build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            onError = { coverFailed = true }
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(80.dp)
                        )
                    }
                }
            }

            // Center Vinyl Spindle Hole
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(SpaceBlack)
                    .border(2.dp, AppThemeState.accentColor, CircleShape)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Title, Artist and NEW Badge
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start
        ) {
            AnimatedContent(
                targetState = track,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "track-metadata"
            ) { visibleTrack ->
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = visibleTrack.title,
                            color = TextPrimary,
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (visibleTrack.isNew) NewBadge()
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = visibleTrack.artist,
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        PlayerVisualizer(AppThemeState.visualizerMode, playerState.isPlaying, AppThemeState.accentColor)

        // Progress Slider
        val currentPos = if (isDraggingSlider) (dragPosition * playerState.durationMs).toLong() else playerState.currentPositionMs
        val sliderValue = if (playerState.durationMs > 0) {
            (currentPos.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f

        Slider(
            value = sliderValue,
            onValueChange = {
                isDraggingSlider = true
                dragPosition = it
            },
            onValueChangeFinished = {
                isDraggingSlider = false
                val targetMs = (dragPosition * playerState.durationMs).toLong()
                onSeek(targetMs)
            },
            colors = SliderDefaults.colors(
                thumbColor = NeonCyan,
                activeTrackColor = NeonCyan,
                inactiveTrackColor = SpaceSurfaceSubtle
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Canvas(Modifier.fillMaxWidth().height(14.dp).padding(horizontal = 8.dp)) {
            val progressX = size.width * sliderValue
            for (i in 0 until 72) {
                val x = size.width * i / 72f
                val wave = kotlin.math.abs(kotlin.math.sin(i * 1.71f) * kotlin.math.cos(i * 0.23f))
                val h = 2.dp.toPx() + wave * size.height * 0.88f
                drawLine(if (x <= progressX) AppThemeState.accentColor else TextMuted.copy(alpha = 0.45f), androidx.compose.ui.geometry.Offset(x, (size.height - h) / 2), androidx.compose.ui.geometry.Offset(x, (size.height + h) / 2), 2.dp.toPx(), StrokeCap.Round)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(currentPos),
                color = TextMuted,
                fontSize = 12.sp
            )
            Text(
                text = formatDuration(playerState.durationMs),
                color = TextMuted,
                fontSize = 12.sp
            )
        }

        // Main Controls Row (Shuffle, Prev, Play/Pause, Next, Repeat)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Shuffle Button
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    imageVector = Icons.Default.Shuffle,
                    contentDescription = "Shuffle",
                tint = if (playerState.isShuffleEnabled) NeonCyan else TextMuted,
                modifier = Modifier.size(30.dp)
                )
            }

            // Previous Button
            IconButton(
                onClick = onSkipPrevious,
                enabled = playerState.hasPrevious
            ) {
                Icon(
                    imageVector = Icons.Default.SkipPrevious,
                    contentDescription = "Previous",
                    tint = if (playerState.hasPrevious) TextPrimary else TextMuted,
                    modifier = Modifier.size(44.dp)
                )
            }

            // Play / Pause Neon Button
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .shadow(16.dp, CircleShape, spotColor = NeonCyan)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(NeonCyan, Color(0xFF00B0FF))
                        )
                    )
                    .clickable(onClick = onPlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                    tint = SpaceBlack,
                    modifier = Modifier.size(40.dp)
                )
            }

            // Next Button
            IconButton(
                onClick = onSkipNext,
                enabled = playerState.hasNext
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = "Next",
                    tint = if (playerState.hasNext) TextPrimary else TextMuted,
                    modifier = Modifier.size(44.dp)
                )
            }

            // Repeat Mode Button
            IconButton(onClick = onCycleRepeat) {
                Icon(
                    imageVector = when (playerState.repeatMode) {
                        RepeatMode.ONE -> Icons.Default.RepeatOne
                        RepeatMode.ALL -> Icons.Default.Repeat
                        RepeatMode.OFF -> Icons.Default.Repeat
                    },
                    contentDescription = "Repeat",
                    tint = if (playerState.repeatMode != RepeatMode.OFF) NeonCyan else TextMuted,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Secondary Row (Speed, timer, crossfade)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(SpaceSurfaceSubtle)
                    .clickable {
                        val nextSpeed = when (playerState.playbackSpeed) {
                            1.0f -> 1.25f
                            1.25f -> 1.5f
                            1.5f -> 2.0f
                            2.0f -> 0.75f
                            else -> 1.0f
                        }
                        onSpeedChange(nextSpeed)
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Speed,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${playerState.playbackSpeed}x",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(SpaceSurfaceSubtle)
                    .clickable { showSleepTimerDialog = true }.padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = if (playerState.sleepTimerMinutes != null || playerState.stopAfterCurrentTrack) NeonCyan else TextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Temporizador", color = TextPrimary, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(SpaceSurfaceSubtle)
                    .clickable { showCrossfadeDialog = true }.padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = if (playerState.crossfadeDurationMs > 0) NeonCyan else TextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Fundido", color = TextPrimary, fontSize = 13.sp)
                }
            }
        }
    }
    }

    if (showQueueSheet) {
        QueueBottomSheet(
            playerState = playerState,
            onTrackSelect = { selectedTrack ->
                onTrackSelect(selectedTrack)
                showQueueSheet = false
            },
            onRemoveFromQueue = onRemoveFromQueue,
            onReorderQueue = onReorderQueue,
            onDismiss = { showQueueSheet = false }
        )
    }

    if (showSleepTimerDialog) {
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            containerColor = SpaceCardBg,
            title = { Text("Temporizador", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    listOf(15, 30, 45, 60).forEach { minutes ->
                        TextButton(onClick = { onStopAfterTrack(false); onSleepTimer(minutes); showSleepTimerDialog = false }) {
                            Text("Parar en $minutes minutos", color = TextPrimary)
                        }
                    }
                    TextButton(onClick = { onSleepTimer(null); onStopAfterTrack(true); showSleepTimerDialog = false }) {
                        Text("Al terminar esta canción", color = TextPrimary)
                    }
                    if (playerState.sleepTimerMinutes != null || playerState.stopAfterCurrentTrack) {
                        TextButton(onClick = { onSleepTimer(null); onStopAfterTrack(false); showSleepTimerDialog = false }) {
                            Text("Cancelar temporizador", color = TextPrimary)
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }

    if (showCrossfadeDialog) {
        AlertDialog(
            onDismissRequest = { showCrossfadeDialog = false },
            containerColor = SpaceCardBg,
            title = { Text("Fundido entre canciones", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(if (playerState.crossfadeDurationMs == 0L) "Desactivado" else "${crossfadeSeconds.roundToInt()} segundos", color = TextPrimary)
                    Slider(value = crossfadeSeconds, onValueChange = { crossfadeSeconds = it }, valueRange = 1f..10f, steps = 8)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("1 s", color = TextMuted, fontSize = 12.sp)
                        Text("10 s", color = TextMuted, fontSize = 12.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onCrossfadeChange(0L); showCrossfadeDialog = false }) { Text("Desactivar", color = TextSecondary) }
                        TextButton(onClick = { onCrossfadeChange(crossfadeSeconds.roundToInt() * 1000L); showCrossfadeDialog = false }) { Text("Aplicar", color = TextPrimary, fontWeight = FontWeight.Bold) }
                    }
                }
            },
            confirmButton = {}
        )
    }
}

@Composable
private fun PlayerVisualizer(mode: String, isPlaying: Boolean, color: Color) {
    if (mode == "off") return
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, mode) {
        if (isPlaying) {
            while (true) withFrameNanos { phase = it / 1_000_000_000f }
        } else phase = 0f
    }
    Canvas(Modifier.fillMaxWidth().height(20.dp)) {
        val count = 34
        when (mode) {
            "wave" -> {
                val path = Path()
                for (i in 0..count) {
                    val x = size.width * i / count
                    val y = size.height / 2 + kotlin.math.sin(i * 0.44f + phase * 3) * size.height * 0.38f
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color.copy(alpha = 0.8f), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            }
            "ring" -> drawCircle(
                color.copy(alpha = 0.65f),
                radius = 7.dp.toPx() + if (isPlaying) kotlin.math.abs(kotlin.math.sin(phase * 2)) * 4.dp.toPx() else 0f,
                style = Stroke(width = 2.dp.toPx())
            )
            else -> for (i in 0 until count) {
                val x = size.width * (i + 0.5f) / count
                val wave = kotlin.math.abs(kotlin.math.sin(i * 0.71f + phase * 3))
                val barHeight = if (isPlaying) (0.2f + wave * 0.8f) * size.height else 4.dp.toPx()
                drawLine(
                    color.copy(alpha = 0.45f + wave * 0.5f),
                    androidx.compose.ui.geometry.Offset(x, (size.height - barHeight) / 2),
                    androidx.compose.ui.geometry.Offset(x, (size.height + barHeight) / 2),
                    2.dp.toPx(), StrokeCap.Round
                )
            }
        }
    }
}
