package com.spaceaudio.app.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spaceaudio.app.BuildConfig
import com.spaceaudio.app.data.settings.AppSettingsRepository
import com.spaceaudio.app.data.settings.UpdateCheckFrequency
import com.spaceaudio.app.ui.components.GlassmorphicCard
import com.spaceaudio.app.ui.theme.NeonCyan
import com.spaceaudio.app.ui.theme.SpaceBackgroundBrush
import com.spaceaudio.app.ui.theme.SpaceSurfaceSubtle
import com.spaceaudio.app.ui.theme.TextMuted
import com.spaceaudio.app.ui.theme.TextPrimary
import com.spaceaudio.app.ui.theme.TextSecondary
import com.spaceaudio.app.data.local.entity.TrackEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settingsRepository: AppSettingsRepository,
    scope: CoroutineScope,
    onCheckUpdates: () -> Unit,
    onOpenLibraryManagement: () -> Unit,
    onRefreshYouTubeClients: suspend () -> Boolean,
    tracks: List<TrackEntity>,
    modifier: Modifier = Modifier
) {
    val settings by settingsRepository.updateSettings.collectAsState(initial = com.spaceaudio.app.data.settings.UpdateSettings())
    val context = LocalContext.current
    var developerToolsExpanded by remember { mutableStateOf(false) }
    var clientRefreshMessage by remember { mutableStateOf<String?>(null) }
    Column(
        modifier.fillMaxSize().background(SpaceBackgroundBrush).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Ajustes", color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        GlassmorphicCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Actualizaciones", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Versión instalada ${BuildConfig.VERSION_NAME} · código ${BuildConfig.VERSION_CODE}", color = TextSecondary, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Buscar al abrir", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text("La comprobación funciona en segundo plano y falla sin bloquear el inicio.", color = TextMuted, fontSize = 11.sp)
                    }
                    Switch(settings.autoCheck, onCheckedChange = { enabled -> scope.launch { settingsRepository.updateAutoCheck(enabled) } })
                }
                Text("Frecuencia", color = TextSecondary, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.frequency == UpdateCheckFrequency.EVERY_OPEN,
                        onClick = { scope.launch { settingsRepository.updateFrequency(UpdateCheckFrequency.EVERY_OPEN) } },
                        label = { Text("Cada apertura") }
                    )
                    FilterChip(
                        selected = settings.frequency == UpdateCheckFrequency.EVERY_24_HOURS,
                        onClick = { scope.launch { settingsRepository.updateFrequency(UpdateCheckFrequency.EVERY_24_HOURS) } },
                        label = { Text("Cada 24 horas") }
                    )
                }
                Spacer(Modifier.height(2.dp))
                Button(
                    onClick = onCheckUpdates,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = com.spaceaudio.app.ui.theme.textColorOn(NeonCyan)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Buscar actualizaciones", fontWeight = FontWeight.Bold) }
            }
        }
        GlassmorphicCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Biblioteca y datos", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                val libraryBytes = tracks.sumOf { it.fileSize.coerceAtLeast(0L) }
                Text("${tracks.size} canciones · ${formatStorageSize(libraryBytes)} guardadas localmente", color = TextSecondary, fontSize = 13.sp)
                Text("Gestiona colecciones, organiza canciones y crea o restaura una copia ZIP.", color = TextMuted, fontSize = 12.sp)
                Button(
                    onClick = onOpenLibraryManagement,
                    colors = ButtonDefaults.buttonColors(containerColor = SpaceSurfaceSubtle, contentColor = NeonCyan),
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                ) { Text("Abrir biblioteca y copias de seguridad", fontWeight = FontWeight.SemiBold) }
            }
        }
        GlassmorphicCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { developerToolsExpanded = !developerToolsExpanded },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Herramientas de desarrollo", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Diagnóstico local y configuración de fuentes abiertas.", color = TextSecondary, fontSize = 12.sp)
                    }
                    Switch(developerToolsExpanded, onCheckedChange = { developerToolsExpanded = it })
                }
                if (developerToolsExpanded) {
                    Text("${BuildConfig.APPLICATION_ID} · ${BuildConfig.BUILD_TYPE} · Android API ${Build.VERSION.SDK_INT}", color = TextMuted, fontSize = 11.sp)
                    Button(
                        onClick = {
                            scope.launch {
                                clientRefreshMessage = if (onRefreshYouTubeClients()) "Clientes de YouTube actualizados" else "Sin cambios: se conserva la configuración disponible"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SpaceSurfaceSubtle, contentColor = NeonCyan),
                        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                    ) { Text("Actualizar configuración de YouTube") }
                    clientRefreshMessage?.let { Text(it, color = TextSecondary, fontSize = 12.sp) }
                    Button(
                        onClick = {
                            val details = "SpaceAudio ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${BuildConfig.APPLICATION_ID} · Android API ${Build.VERSION.SDK_INT}"
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Diagnóstico SpaceAudio", details))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SpaceSurfaceSubtle, contentColor = TextPrimary),
                        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                    ) { Text("Copiar diagnóstico básico") }
                    Button(
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Nostraxiten/SpaceAudio"))) }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SpaceSurfaceSubtle, contentColor = TextPrimary),
                        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                    ) { Text("Ver código fuente en GitHub") }
                }
            }
        }
    }
}

private fun formatStorageSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> "%.0f MB".format(bytes / (1024.0 * 1024))
    bytes >= 1024L -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
