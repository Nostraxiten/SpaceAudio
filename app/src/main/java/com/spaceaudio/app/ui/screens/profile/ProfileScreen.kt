package com.spaceaudio.app.ui.screens.profile

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.spaceaudio.app.data.storage.AppThemeState
import com.spaceaudio.app.data.storage.ProfileManager
import com.spaceaudio.app.data.storage.UserProfile
import com.spaceaudio.app.data.local.entity.TrackEntity
import com.spaceaudio.app.ui.components.GlassmorphicCard
import com.spaceaudio.app.ui.theme.NeonCyan
import com.spaceaudio.app.ui.theme.AvatarBorderColor
import com.spaceaudio.app.ui.theme.SpaceCardBg
import com.spaceaudio.app.ui.theme.SpaceCardBorder
import com.spaceaudio.app.ui.theme.SpaceDarkBg
import com.spaceaudio.app.ui.theme.SpaceBackgroundBrush
import com.spaceaudio.app.ui.theme.SpaceSurfaceSubtle
import com.spaceaudio.app.ui.theme.TextMuted
import com.spaceaudio.app.ui.theme.TextPrimary
import com.spaceaudio.app.ui.theme.TextSecondary
import com.spaceaudio.app.ui.theme.textColorOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    profileManager: ProfileManager,
    tracks: List<TrackEntity> = emptyList(),
    modifier: Modifier = Modifier
) {
    val profile by profileManager.profile.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isEditing by remember { mutableStateOf(false) }
    var name by remember(profile.name) { mutableStateOf(profile.name) }
    var username by remember(profile.username) { mutableStateOf(profile.username) }
    var description by remember(profile.description) { mutableStateOf(profile.description) }
    var accentId by remember(profile.accentId) { mutableStateOf(profile.accentId) }
    var gradientEndId by remember(profile.gradientEndId) { mutableStateOf(profile.gradientEndId) }
    var isDarkTheme by remember(profile.isDarkTheme) { mutableStateOf(profile.isDarkTheme) }
    var blackWhiteTheme by remember(profile.blackWhiteThemeEnabled) { mutableStateOf(profile.blackWhiteThemeEnabled) }
    var backgroundStyleId by remember(profile.backgroundStyleId) { mutableStateOf(profile.backgroundStyleId) }
    var textColorId by remember(profile.textColorId) { mutableStateOf(profile.textColorId) }
    var borderColorId by remember(profile.borderColorId) { mutableStateOf(profile.borderColorId) }
    var avatarBorderColorId by remember(profile.avatarBorderColorId) { mutableStateOf(profile.avatarBorderColorId) }
    var autoTheme by remember(profile.autoThemeByTime) { mutableStateOf(profile.autoThemeByTime) }
    var visualizer by remember(profile.visualizerMode) { mutableStateOf(profile.visualizerMode) }
    var coverFrame by remember(profile.coverFrameStyleId) { mutableStateOf(profile.coverFrameStyleId) }
    var ambientMotion by remember(profile.ambientMotionEnabled) { mutableStateOf(profile.ambientMotionEnabled) }
    var miniCompact by remember(profile.miniPlayerCompact) { mutableStateOf(profile.miniPlayerCompact) }
    var miniTransparency by remember(profile.miniPlayerTransparency) { mutableFloatStateOf(profile.miniPlayerTransparency) }
    var miniArtwork by remember(profile.miniPlayerShowArtwork) { mutableStateOf(profile.miniPlayerShowArtwork) }
    var miniNext by remember(profile.miniPlayerShowNext) { mutableStateOf(profile.miniPlayerShowNext) }
    var pinnedTracks by remember(profile.pinnedTrackIds) { mutableStateOf(profile.pinnedTrackIds) }
    var avatarUri by remember { mutableStateOf<Uri?>(null) }
    var bannerUri by remember { mutableStateOf<Uri?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { avatarUri = it }
    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { bannerUri = it }

    val previewProfile = profile.copy(
        name = if (isEditing) name else profile.name,
        username = if (isEditing) username else profile.username,
        description = if (isEditing) description else profile.description,
        accentId = if (isEditing) accentId else profile.accentId,
        gradientEndId = if (isEditing) gradientEndId else profile.gradientEndId,
        avatarBorderColorId = if (isEditing) avatarBorderColorId else profile.avatarBorderColorId,
        blackWhiteThemeEnabled = if (isEditing) blackWhiteTheme else (profile.blackWhiteThemeEnabled || AppThemeState.blackWhiteThemeEnabled)
    )

    Column(
        modifier = modifier.fillMaxSize().background(SpaceBackgroundBrush)
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (isEditing) "Editar perfil" else "Perfil",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, color = TextPrimary),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(20.dp))

        ProfilePreview(
            profile = previewProfile,
            avatarModel = avatarUri ?: profile.avatarPath?.let(::File),
            bannerModel = bannerUri ?: profile.bannerPath?.let(::File),
            onChangeAvatar = if (isEditing) { { avatarPicker.launch("image/*") } } else null,
            onChangeBanner = if (isEditing) { { bannerPicker.launch("image/*") } } else null,
            pinnedTracks = tracks.filter { it.id in previewProfile.pinnedTrackIds }
        )

        if (!isEditing) {
            Spacer(Modifier.height(24.dp))
            GlassmorphicCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Tu perfil", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("Personaliza tu espacio, tus colores y el aspecto de la app.", color = TextSecondary, fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (profile.isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode, null, tint = NeonCyan)
                        Spacer(Modifier.size(8.dp))
                        Text("Tema ${if (profile.isDarkTheme) "oscuro" else "claro"}", color = TextSecondary)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    name = profile.name
                    username = profile.username
                    description = profile.description
                    accentId = profile.accentId
                    gradientEndId = profile.gradientEndId
                    isDarkTheme = profile.isDarkTheme
                    blackWhiteTheme = profile.blackWhiteThemeEnabled
                    backgroundStyleId = profile.backgroundStyleId
                    textColorId = profile.textColorId
                    borderColorId = profile.borderColorId
                    avatarBorderColorId = profile.avatarBorderColorId
                    autoTheme = profile.autoThemeByTime
                    visualizer = profile.visualizerMode
                    coverFrame = profile.coverFrameStyleId
                    ambientMotion = profile.ambientMotionEnabled
                    miniCompact = profile.miniPlayerCompact
                    miniTransparency = profile.miniPlayerTransparency
                    miniArtwork = profile.miniPlayerShowArtwork
                    miniNext = profile.miniPlayerShowNext
                    pinnedTracks = profile.pinnedTrackIds
                    avatarUri = null
                    bannerUri = null
                    isEditing = true
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = textColorOn(NeonCyan)),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Editar perfil", fontWeight = FontWeight.Bold) }
        } else {
            Spacer(Modifier.height(26.dp))
            GlassmorphicCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("DATOS DEL PERFIL", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    OutlinedTextField(
                        value = name, onValueChange = { name = it.take(40) }, label = { Text("Nombre") }, singleLine = true,
                        colors = profileFieldColors(), modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it.removePrefix("@").replace(" ", "_").take(24) },
                        label = { Text("Nombre de usuario") }, prefix = { Text("@") }, singleLine = true,
                        colors = profileFieldColors(), modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description, onValueChange = { description = it.take(160) }, label = { Text("Descripción") },
                        minLines = 2, maxLines = 4, colors = profileFieldColors(), modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(onClick = { bannerPicker.launch("image/*") }) {
                            Icon(Icons.Default.Image, null, tint = NeonCyan)
                            Text("Cambiar banner", color = TextPrimary)
                        }
                        TextButton(onClick = { avatarPicker.launch("image/*") }) {
                            Icon(Icons.Default.CameraAlt, null, tint = NeonCyan)
                            Text("Cambiar foto", color = TextPrimary)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            GlassmorphicCard(Modifier.fillMaxWidth()) {
                Column {
                    Text("FONDO DE LA APLICACIÓN", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        AppThemeState.backgroundStyles.forEach { style ->
                            val colors = (if (isDarkTheme) style.darkColors else style.lightColors).map(::Color)
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { backgroundStyleId = style.id }) {
                                Box(Modifier.size(width = 62.dp, height = 38.dp).clip(RoundedCornerShape(9.dp)).background(Brush.linearGradient(colors)).border(if (backgroundStyleId == style.id) 3.dp else 1.dp, if (backgroundStyleId == style.id) NeonCyan else SpaceCardBorder, RoundedCornerShape(9.dp)))
                                Text(style.name, color = if (backgroundStyleId == style.id) TextPrimary else TextMuted, fontSize = 9.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text("BORDES DE TARJETAS Y CONTROLES", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    ColorSwatches(borderColorId) { borderColorId = it }
                    Spacer(Modifier.height(18.dp))
                    Text("ARO DE LA FOTO DE PERFIL", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        ColorChoice("Acento", AppThemeState.presets.firstOrNull { it.id == accentId }?.color ?: NeonCyan, avatarBorderColorId == "accent") { avatarBorderColorId = "accent" }
                        AppThemeState.presets.forEach { preset ->
                            ColorChoice(preset.name, preset.color, avatarBorderColorId == preset.id) { avatarBorderColorId = preset.id }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text("COLOR DEL PERFIL", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        AppThemeState.presets.forEach { preset ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { accentId = preset.id }) {
                                Box(Modifier.size(40.dp).clip(CircleShape).background(preset.color).border(if (accentId == preset.id) 3.dp else 1.dp, if (accentId == preset.id) Color.White else SpaceCardBorder, CircleShape), contentAlignment = Alignment.Center) {
                                    if (accentId == preset.id) Icon(Icons.Default.Check, preset.name, tint = Color.Black, modifier = Modifier.size(20.dp))
                                }
                                Text(preset.name, color = if (accentId == preset.id) TextPrimary else TextMuted, fontSize = 9.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("SEGUNDO COLOR DEL DEGRADADO", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AppThemeState.presets.forEach { preset ->
                            Box(Modifier.size(32.dp).clip(CircleShape).background(preset.color).border(if (gradientEndId == preset.id) 3.dp else 1.dp, Color.White, CircleShape).clickable { gradientEndId = preset.id })
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            GlassmorphicCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode, null, tint = NeonCyan)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text("Tema de la aplicación", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(if (isDarkTheme) "Oscuro" else "Claro", color = TextSecondary, fontSize = 12.sp)
                    }
                    Switch(checked = isDarkTheme, onCheckedChange = { isDarkTheme = it }, colors = SwitchDefaults.colors(checkedTrackColor = NeonCyan))
                }
            }

            Spacer(Modifier.height(14.dp))
            GlassmorphicCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Tema Blanco y negro", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text("Negro puro, texto y bordes blancos. Se aplica a toda la app.", color = TextSecondary, fontSize = 12.sp)
                    }
                    Switch(checked = blackWhiteTheme, onCheckedChange = { blackWhiteTheme = it }, colors = SwitchDefaults.colors(checkedTrackColor = Color.White, checkedThumbColor = Color.Black))
                }
            }

            Spacer(Modifier.height(14.dp))
            GlassmorphicCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("EXPERIENCIA DEL REPRODUCTOR", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    SettingSwitch("Tema automático por hora", "Oscuro de noche y claro de día", autoTheme) { autoTheme = it }
                    SettingSwitch("Fondo ambiental animado", "Movimiento sutil detrás de la portada", ambientMotion) { ambientMotion = it }
                    Text("Visualizador", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    ChoiceChips(listOf("off" to "Ninguno", "bars" to "Barras", "wave" to "Onda", "ring" to "Anillo"), visualizer) { visualizer = it }
                    Text("Marco de portada", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    ChoiceChips(listOf("none" to "Sin marco", "accent" to "Acento", "glow" to "Brillo", "cover" to "Color perfil"), coverFrame) { coverFrame = it }
                }
            }

            Spacer(Modifier.height(14.dp))
            GlassmorphicCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("MINIREPRODUCTOR", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    SettingSwitch("Diseño compacto", "Reduce la altura de la bandeja", miniCompact) { miniCompact = it }
                    SettingSwitch("Mostrar portada", "En la bandeja inferior", miniArtwork) { miniArtwork = it }
                    SettingSwitch("Mostrar botón siguiente", "Acceso rápido a la siguiente pista", miniNext) { miniNext = it }
                    Text("Opacidad · ${(miniTransparency * 100).toInt()}%", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    androidx.compose.material3.Slider(value = miniTransparency, onValueChange = { miniTransparency = it }, valueRange = 0.55f..1f)
                }
            }

            Spacer(Modifier.height(14.dp))
            GlassmorphicCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("FIJADAS EN EL PERFIL", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("Elige hasta 5 canciones para mostrar como favoritas en tu tarjeta de perfil.", color = TextMuted, fontSize = 12.sp)
                    tracks.take(30).forEach { track ->
                        val selected = track.id in pinnedTracks
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (selected) NeonCyan.copy(alpha = 0.15f) else SpaceSurfaceSubtle).clickable {
                            pinnedTracks = if (selected) pinnedTracks - track.id else (pinnedTracks + track.id).takeLast(5)
                        }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (selected) "★" else "☆", color = TextPrimary, fontSize = 18.sp)
                            Spacer(Modifier.size(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(track.title, color = TextPrimary, maxLines = 1)
                                Text(track.artist, color = TextSecondary, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(
                    onClick = { isEditing = false; avatarUri = null; bannerUri = null },
                    modifier = Modifier.weight(1f)
                ) { Text("Cancelar", color = TextSecondary) }
                Button(
                    onClick = {
                        isSaving = true
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                profileManager.saveProfile(name, description, accentId, gradientEndId, isDarkTheme, avatarUri, bannerUri, username, backgroundStyleId, textColorId, borderColorId, avatarBorderColorId, autoTheme, visualizer, coverFrame, ambientMotion, miniCompact, miniTransparency, miniArtwork, miniNext, pinnedTracks, blackWhiteTheme)
                            }
                            isSaving = false
                            if (ok) {
                                isEditing = false
                                avatarUri = null
                                bannerUri = null
                                Toast.makeText(context, "Perfil guardado", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "No se pudieron guardar las imágenes", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = textColorOn(NeonCyan)),
                    modifier = Modifier.weight(1f)
                ) { Text(if (isSaving) "Guardando…" else "Guardar perfil", fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(90.dp))
    }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = TextMuted, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = SwitchDefaults.colors(checkedTrackColor = NeonCyan))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceChips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        options.forEach { (id, label) ->
            Text(label, color = if (selected == id) textColorOn(NeonCyan) else TextPrimary, fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (selected == id) NeonCyan else SpaceSurfaceSubtle).clickable { onSelect(id) }.padding(horizontal = 11.dp, vertical = 7.dp))
        }
    }
}

@Composable
private fun ProfilePreview(
    profile: UserProfile,
    avatarModel: Any?,
    bannerModel: Any?,
    onChangeAvatar: (() -> Unit)?,
    onChangeBanner: (() -> Unit)?,
    pinnedTracks: List<TrackEntity>
) {
    val gradient = Brush.horizontalGradient(
        listOf(
            AppThemeState.presets.firstOrNull { it.id == profile.accentId }?.color ?: NeonCyan,
            AppThemeState.presets.firstOrNull { it.id == profile.gradientEndId }?.color ?: Color(0xFF9D4EDD)
        )
    )
    val monochrome = profile.blackWhiteThemeEnabled
    val cardBorder = if (monochrome) Color.White else SpaceCardBorder
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SpaceCardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
    ) {
        Box(Modifier.fillMaxWidth().height(164.dp).background(gradient).then(if (onChangeBanner != null) Modifier.clickable { onChangeBanner() } else Modifier), contentAlignment = Alignment.BottomEnd) {
            if (bannerModel != null) AsyncImage(model = bannerModel, contentDescription = "Banner del perfil", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (onChangeBanner != null) Text("Cambiar banner", color = textColorOn(Color.Black), fontSize = 12.sp, modifier = Modifier.padding(12.dp).background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(8.dp)).padding(horizontal = 9.dp, vertical = 5.dp))
        }
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
            val avatarBorder = if (monochrome) {
                Color.White
            } else if (profile.avatarBorderColorId == "accent") {
                AppThemeState.presets.firstOrNull { it.id == profile.accentId }?.color ?: NeonCyan
            } else {
                AppThemeState.presets.firstOrNull { it.id == profile.avatarBorderColorId }?.color ?: AvatarBorderColor
            }
            Box(Modifier.offset(y = (-42).dp).size(94.dp).clip(CircleShape).background(SpaceCardBg).border(4.dp, avatarBorder, CircleShape).then(if (onChangeAvatar != null) Modifier.clickable { onChangeAvatar() } else Modifier), contentAlignment = Alignment.Center) {
                if (avatarModel != null) AsyncImage(model = avatarModel, contentDescription = "Avatar del perfil", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
                else Box(Modifier.fillMaxSize().background(SpaceSurfaceSubtle), contentAlignment = Alignment.Center) { Icon(Icons.Default.Person, null, tint = NeonCyan, modifier = Modifier.size(46.dp)) }
                if (onChangeAvatar != null) Icon(Icons.Default.CameraAlt, "Cambiar foto", tint = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(7.dp).size(17.dp))
            }
            Column(Modifier.offset(y = (-32).dp)) {
                Text(profile.name, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                if (profile.username.isNotBlank()) Text("@${profile.username}", color = TextSecondary, fontSize = 12.sp)
                if (profile.description.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(profile.description, color = TextPrimary, fontSize = 14.sp)
                }
                if (pinnedTracks.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("FIJADAS", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    pinnedTracks.take(5).forEach { track ->
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)).background(SpaceSurfaceSubtle), contentAlignment = Alignment.Center) {
                                if (!track.thumbnailUri.isNullOrBlank()) AsyncImage(track.thumbnailUri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                else Text("♫", color = TextPrimary)
                            }
                            Spacer(Modifier.size(8.dp))
                            Column {
                                Text(track.title, color = TextPrimary, fontSize = 12.sp, maxLines = 1)
                                Text(track.artist, color = TextMuted, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun profileFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = SpaceSurfaceSubtle,
    unfocusedContainerColor = SpaceSurfaceSubtle,
    focusedBorderColor = NeonCyan,
    unfocusedBorderColor = SpaceCardBorder,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedLabelColor = NeonCyan,
    unfocusedLabelColor = TextSecondary,
    cursorColor = NeonCyan
)

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun ColorSwatches(selectedId: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppThemeState.personalColors.forEach { choice ->
            val color = if (choice.id == "auto") {
                if (AppThemeState.isDarkTheme) Color(0xFF343744) else Color(0xFFE3E6EC)
            } else choice.color
            ColorChoice(choice.name, color, selectedId == choice.id) { onSelect(choice.id) }
        }
    }
}

@Composable
private fun ColorChoice(name: String, color: Color, selected: Boolean, onSelect: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onSelect)) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(color)
                .border(if (selected) 3.dp else 1.dp, if (selected) NeonCyan else SpaceCardBorder, CircleShape)
        )
        Text(name, color = if (selected) TextPrimary else TextMuted, fontSize = 9.sp, maxLines = 1)
    }
}
