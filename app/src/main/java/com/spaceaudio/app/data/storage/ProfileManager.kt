package com.spaceaudio.app.data.storage

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

data class AccentPreset(
    val id: String,
    val name: String,
    val colorLong: Long
) {
    val color: Color get() = Color(colorLong)
}

data class UserProfile(
    val name: String = "Mi Perfil",
    val avatarPath: String? = null,
    val accentId: String = "spotify_green"
)

object AppThemeState {
    val presets = listOf(
        AccentPreset("spotify_green", "Verde Spotify", 0xFF1DB954),
        AccentPreset("neon_cyan", "Cian Neón", 0xFF00E5FF),
        AccentPreset("nebula_violet", "Morado", 0xFF9D4EDD),
        AccentPreset("laser_pink", "Rosa Láser", 0xFFFF4081),
        AccentPreset("plasma_amber", "Ámbar", 0xFFFF9100),
        AccentPreset("crimson_red", "Rojo", 0xFFE53935),
        AccentPreset("electric_blue", "Azul", 0xFF2979FF)
    )

    var accentColor by mutableStateOf(Color(0xFF1DB954))
        private set

    fun applyPreset(accentId: String) {
        val found = presets.firstOrNull { it.id == accentId } ?: presets.first()
        accentColor = found.color
    }
}

class ProfileManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("space_audio_profile", Context.MODE_PRIVATE)
    private val avatarFile = File(appContext.filesDir, "profile_avatar.jpg")

    private val _profile = MutableStateFlow(loadProfile())
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    init {
        AppThemeState.applyPreset(_profile.value.accentId)
    }

    private fun loadProfile(): UserProfile {
        val name = prefs.getString("name", "Mi Perfil") ?: "Mi Perfil"
        val accentId = prefs.getString("accent_id", "spotify_green") ?: "spotify_green"
        val avatarPath = if (avatarFile.isFile && avatarFile.length() > 0L) avatarFile.absolutePath else null
        return UserProfile(name = name, avatarPath = avatarPath, accentId = accentId)
    }

    fun updateName(newName: String) {
        val clean = newName.trim().ifBlank { "Mi Perfil" }
        prefs.edit().putString("name", clean).apply()
        _profile.value = _profile.value.copy(name = clean)
    }

    fun updateAccent(accentId: String) {
        prefs.edit().putString("accent_id", accentId).apply()
        AppThemeState.applyPreset(accentId)
        _profile.value = _profile.value.copy(accentId = accentId)
    }

    fun updateAvatarFromUri(uri: Uri): Boolean {
        return runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                avatarFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            _profile.value = _profile.value.copy(avatarPath = avatarFile.absolutePath)
            true
        }.getOrDefault(false)
    }

    fun updateAvatarBytes(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        avatarFile.writeBytes(bytes)
        _profile.value = _profile.value.copy(avatarPath = avatarFile.absolutePath)
    }

    fun getAvatarFile(): File? = if (avatarFile.isFile && avatarFile.length() > 0L) avatarFile else null

    fun toJson(): JSONObject = JSONObject().apply {
        put("name", _profile.value.name)
        put("accentId", _profile.value.accentId)
    }

    fun restoreFromJson(json: JSONObject) {
        val name = json.optString("name", "").ifBlank { null }
        val accentId = json.optString("accentId", "").ifBlank { null }
        if (name != null) updateName(name)
        if (accentId != null) updateAccent(accentId)
    }
}
