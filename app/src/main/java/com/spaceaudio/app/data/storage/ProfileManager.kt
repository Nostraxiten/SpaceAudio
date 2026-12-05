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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.time.LocalTime

data class AccentPreset(
    val id: String,
    val name: String,
    val colorLong: Long
) {
    val color: Color get() = Color(colorLong)
}

data class BackgroundStyle(
    val id: String,
    val name: String,
    val darkColors: List<Long>,
    val lightColors: List<Long>
)

data class PersonalColor(val id: String, val name: String, val colorLong: Long) {
    val color: Color get() = Color(colorLong)
}

data class UserProfile(
    val name: String = "Mi Perfil",
    val avatarPath: String? = null,
    val accentId: String = "spotify_green",
    val description: String = "",
    val bannerPath: String? = null,
    val gradientEndId: String = "nebula_violet",
    val isDarkTheme: Boolean = true,
    val blackWhiteThemeEnabled: Boolean = false,
    val username: String = "",
    val backgroundStyleId: String = "deep_space",
    val textColorId: String = "auto",
    val borderColorId: String = "auto",
    val avatarBorderColorId: String = "accent",
    val autoThemeByTime: Boolean = false,
    val visualizerMode: String = "bars",
    val coverFrameStyleId: String = "accent",
    val ambientMotionEnabled: Boolean = true,
    val miniPlayerCompact: Boolean = true,
    val miniPlayerTransparency: Float = 0.92f,
    val miniPlayerShowArtwork: Boolean = true,
    val miniPlayerShowNext: Boolean = true,
    val pinnedTrackIds: List<Long> = emptyList(),
    val containerBackgroundStyles: Map<String, String> = emptyMap()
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

    val backgroundStyles = listOf(
        BackgroundStyle("deep_space", "Espacio", listOf(0xFF10121E, 0xFF25203C, 0xFF102A35), listOf(0xFFF4F0FF, 0xFFE8E0FF, 0xFFE1F5F8)),
        BackgroundStyle("aurora", "Aurora", listOf(0xFF0D2026, 0xFF17493E, 0xFF182845), listOf(0xFFE3F8EF, 0xFFDDF3E9, 0xFFE2EAFE)),
        BackgroundStyle("ocean", "Océano", listOf(0xFF0C1D32, 0xFF123F60, 0xFF1A3151), listOf(0xFFE4F4FC, 0xFFDDEEFF, 0xFFE6E8FB)),
        BackgroundStyle("sunset", "Atardecer", listOf(0xFF29182D, 0xFF60304B, 0xFF342447), listOf(0xFFFFEBE4, 0xFFFBE2E8, 0xFFEFE5FA)),
        BackgroundStyle("lavender", "Lavanda", listOf(0xFF201A33, 0xFF453367, 0xFF29314D), listOf(0xFFF1EAFE, 0xFFE7E0FA, 0xFFE3EAF8)),
        BackgroundStyle("mint", "Menta", listOf(0xFF102521, 0xFF1E493E, 0xFF1C3540), listOf(0xFFE5F8EF, 0xFFDDF2E8, 0xFFE0F1F4)),
        BackgroundStyle("berry", "Frutos rojos", listOf(0xFF291726, 0xFF562342, 0xFF302341), listOf(0xFFFFEAF4, 0xFFF8E1EE, 0xFFEEE5F8)),
        BackgroundStyle("ember", "Brasa", listOf(0xFF291D17, 0xFF563421, 0xFF33263B), listOf(0xFFFFF0E0, 0xFFF9E6D5, 0xFFF0E5F7)),
        BackgroundStyle("glacier", "Glaciar", listOf(0xFF101F2B, 0xFF244554, 0xFF27334D), listOf(0xFFE6F7FA, 0xFFDFEFF5, 0xFFE4E9FA)),
        BackgroundStyle("neon", "Neón", listOf(0xFF10161C, 0xFF183B3B, 0xFF342344), listOf(0xFFE4F8F4, 0xFFDCF2F1, 0xFFF2E5F8))
    )

    val personalColors = listOf(
        PersonalColor("auto", "Automático", 0x00000000),
        PersonalColor("snow", "Nieve", 0xFFF7F8FF),
        PersonalColor("ink", "Tinta", 0xFF202127),
        PersonalColor("lavender", "Lavanda", 0xFFDCCBFF),
        PersonalColor("mint", "Menta", 0xFFBFF5D8),
        PersonalColor("sky", "Cielo", 0xFFBEEAFF),
        PersonalColor("rose", "Rosa", 0xFFFFC9DD),
        PersonalColor("amber", "Ámbar", 0xFFFFD58A),
        PersonalColor("coral", "Coral", 0xFFFFB9A7)
    )

    var accentColor by mutableStateOf(Color(0xFF1DB954))
        private set
    var isDarkTheme by mutableStateOf(true)
        private set
    var blackWhiteThemeEnabled by mutableStateOf(false)
        private set
    var backgroundStyleId by mutableStateOf("deep_space")
        private set
    var textColorId by mutableStateOf("auto")
        private set
    var borderColorId by mutableStateOf("auto")
        private set
    var avatarBorderColorId by mutableStateOf("accent")
        private set
    var autoThemeByTime by mutableStateOf(false)
        private set
    var visualizerMode by mutableStateOf("bars")
        private set
    var coverFrameStyleId by mutableStateOf("accent")
        private set
    var ambientMotionEnabled by mutableStateOf(true)
        private set
    var miniPlayerCompact by mutableStateOf(true)
        private set
    var miniPlayerTransparency by mutableStateOf(0.92f)
        private set
    var miniPlayerShowArtwork by mutableStateOf(true)
        private set
    var miniPlayerShowNext by mutableStateOf(true)
        private set
    var pinnedTrackIds by mutableStateOf<List<Long>>(emptyList())
        private set
    var containerStyleOverride by mutableStateOf<String?>(null)
        private set
    private val themeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var autoThemeJob: Job? = null

    fun applyPreset(accentId: String) {
        val found = presets.firstOrNull { it.id == accentId } ?: presets.first()
        accentColor = found.color
    }

    fun applyTheme(isDark: Boolean, automatic: Boolean = false) {
        autoThemeByTime = automatic
        autoThemeJob?.cancel()
        if (automatic) {
            fun updateForTime() {
                val hour = LocalTime.now().hour
                isDarkTheme = hour < 7 || hour >= 19
            }
            updateForTime()
            autoThemeJob = themeScope.launch {
                while (isActive) {
                    delay(60_000L)
                    updateForTime()
                }
            }
        } else {
            isDarkTheme = isDark
        }
    }

    fun applyPersonalization(background: String, text: String, border: String, avatarBorder: String) {
        backgroundStyleId = backgroundStyles.firstOrNull { it.id == background }?.id ?: "deep_space"
        textColorId = personalColors.firstOrNull { it.id == text }?.id ?: "auto"
        borderColorId = personalColors.firstOrNull { it.id == border }?.id ?: "auto"
        avatarBorderColorId = if (avatarBorder == "accent" || presets.any { it.id == avatarBorder }) avatarBorder else "accent"
    }

    fun backgroundGradientColors(): List<Color> {
        if (blackWhiteThemeEnabled) return listOf(Color(0xFF000000), Color(0xFF000000))
        val style = backgroundStyles.firstOrNull { it.id == (containerStyleOverride ?: backgroundStyleId) } ?: backgroundStyles.first()
        return (if (isDarkTheme) style.darkColors else style.lightColors).map(::Color)
    }

    fun applyBlackWhiteTheme(enabled: Boolean) { blackWhiteThemeEnabled = enabled }

    fun setContainerStyle(styleId: String?) {
        containerStyleOverride = styleId?.takeIf { id -> backgroundStyles.any { it.id == id } }
    }

    fun applyAdvancedAppearance(
        visualizer: String, coverFrame: String, ambient: Boolean,
        miniCompact: Boolean, miniTransparency: Float, miniArtwork: Boolean, miniNext: Boolean,
        pinned: List<Long>
    ) {
        visualizerMode = visualizer.takeIf { it in setOf("off", "bars", "wave", "ring") } ?: "bars"
        coverFrameStyleId = coverFrame.takeIf { it in setOf("none", "accent", "glow", "cover") } ?: "accent"
        ambientMotionEnabled = ambient
        miniPlayerCompact = miniCompact
        miniPlayerTransparency = miniTransparency.coerceIn(0.55f, 1f)
        miniPlayerShowArtwork = miniArtwork
        miniPlayerShowNext = miniNext
        pinnedTrackIds = pinned.distinct().take(5)
    }

    fun selectedTextColor(): Color? = personalColors.firstOrNull { it.id == textColorId && it.id != "auto" }?.color

    fun selectedBorderColor(): Color? = personalColors.firstOrNull { it.id == borderColorId && it.id != "auto" }?.color

    fun selectedAvatarBorderColor(): Color = if (blackWhiteThemeEnabled) Color.White else when (avatarBorderColorId) {
        "accent" -> accentColor
        else -> presets.firstOrNull { it.id == avatarBorderColorId }?.color ?: accentColor
    }
}

class ProfileManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("space_audio_profile", Context.MODE_PRIVATE)
    private val avatarFile = File(appContext.filesDir, "profile_avatar.jpg")
    private val bannerFile = File(appContext.filesDir, "profile_banner.jpg")

    fun applyContainerBackgroundStyle(containerKey: String?) {
        val styles = runCatching { JSONObject(prefs.getString("container_background_styles", "{}")) }.getOrDefault(JSONObject())
        val styleId = containerKey?.let { styles.optString(it).takeIf(String::isNotBlank) }
        AppThemeState.setContainerStyle(styleId)
    }

    fun saveContainerBackgroundStyle(containerKey: String, styleId: String) {
        if (AppThemeState.backgroundStyles.none { it.id == styleId }) return
        val styles = runCatching { JSONObject(prefs.getString("container_background_styles", "{}")) }.getOrDefault(JSONObject())
        styles.put(containerKey, styleId)
        prefs.edit().putString("container_background_styles", styles.toString()).apply()
        AppThemeState.setContainerStyle(styleId)
    }

    private val _profile = MutableStateFlow(loadProfile())
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    init {
        AppThemeState.applyPreset(_profile.value.accentId)
        AppThemeState.applyTheme(_profile.value.isDarkTheme, _profile.value.autoThemeByTime)
        AppThemeState.applyBlackWhiteTheme(_profile.value.blackWhiteThemeEnabled)
        AppThemeState.applyPersonalization(_profile.value.backgroundStyleId, _profile.value.textColorId, _profile.value.borderColorId, _profile.value.avatarBorderColorId)
        AppThemeState.applyAdvancedAppearance(_profile.value.visualizerMode, _profile.value.coverFrameStyleId, _profile.value.ambientMotionEnabled, _profile.value.miniPlayerCompact, _profile.value.miniPlayerTransparency, _profile.value.miniPlayerShowArtwork, _profile.value.miniPlayerShowNext, _profile.value.pinnedTrackIds)
    }

    private fun loadProfile(): UserProfile {
        val name = prefs.getString("name", "Mi Perfil") ?: "Mi Perfil"
        val accentId = prefs.getString("accent_id", "spotify_green") ?: "spotify_green"
        val avatarPath = if (avatarFile.isFile && avatarFile.length() > 0L) avatarFile.absolutePath else null
        val bannerPath = if (bannerFile.isFile && bannerFile.length() > 0L) bannerFile.absolutePath else null
        return UserProfile(
            name = name,
            avatarPath = avatarPath,
            accentId = accentId,
            description = prefs.getString("description", "") ?: "",
            bannerPath = bannerPath,
            gradientEndId = prefs.getString("gradient_end_id", "nebula_violet") ?: "nebula_violet",
            isDarkTheme = prefs.getBoolean("dark_theme", true),
            blackWhiteThemeEnabled = prefs.getBoolean("black_white_theme", false),
            username = prefs.getString("username", "") ?: "",
            backgroundStyleId = prefs.getString("background_style_id", "deep_space") ?: "deep_space",
            textColorId = prefs.getString("text_color_id", "auto") ?: "auto",
            borderColorId = prefs.getString("border_color_id", "auto") ?: "auto",
            avatarBorderColorId = prefs.getString("avatar_border_color_id", "accent") ?: "accent",
            autoThemeByTime = prefs.getBoolean("auto_theme", false),
            visualizerMode = prefs.getString("visualizer_mode", "bars") ?: "bars",
            coverFrameStyleId = prefs.getString("cover_frame_style", "accent") ?: "accent",
            ambientMotionEnabled = prefs.getBoolean("ambient_motion", true),
            miniPlayerCompact = prefs.getBoolean("mini_compact", true),
            miniPlayerTransparency = prefs.getFloat("mini_transparency", 0.92f),
            miniPlayerShowArtwork = prefs.getBoolean("mini_artwork", true),
            miniPlayerShowNext = prefs.getBoolean("mini_next", true),
            pinnedTrackIds = runCatching { org.json.JSONArray(prefs.getString("pinned_track_ids", "[]")).let { arr -> (0 until arr.length()).map { arr.getLong(it) } } }.getOrDefault(emptyList())
        )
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

    fun updateDescription(description: String) {
        val clean = description.take(160)
        prefs.edit().putString("description", clean).apply()
        _profile.value = _profile.value.copy(description = clean)
    }

    fun updateGradientEnd(accentId: String) {
        val found = AppThemeState.presets.firstOrNull { it.id == accentId } ?: AppThemeState.presets[1]
        prefs.edit().putString("gradient_end_id", found.id).apply()
        _profile.value = _profile.value.copy(gradientEndId = found.id)
    }

    fun updateTheme(isDark: Boolean) {
        prefs.edit().putBoolean("dark_theme", isDark).apply()
        AppThemeState.applyTheme(isDark)
        _profile.value = _profile.value.copy(isDarkTheme = isDark)
    }

    fun saveProfile(
        name: String,
        description: String,
        accentId: String,
        gradientEndId: String,
        isDarkTheme: Boolean,
        avatarUri: Uri? = null,
        bannerUri: Uri? = null,
        username: String = "",
        backgroundStyleId: String = "deep_space",
        textColorId: String = "auto",
        borderColorId: String = "auto",
        avatarBorderColorId: String = "accent"
        ,autoThemeByTime: Boolean = false,
        visualizerMode: String = "bars",
        coverFrameStyleId: String = "accent",
        ambientMotionEnabled: Boolean = true,
        miniPlayerCompact: Boolean = true,
        miniPlayerTransparency: Float = 0.92f,
        miniPlayerShowArtwork: Boolean = true,
        miniPlayerShowNext: Boolean = true,
        pinnedTrackIds: List<Long> = emptyList()
        ,blackWhiteThemeEnabled: Boolean = false
    ): Boolean {
        val avatarSaved = avatarUri?.let { copyImage(it, avatarFile) {} } ?: true
        val bannerSaved = bannerUri?.let { copyImage(it, bannerFile) {} } ?: true
        if (!avatarSaved || !bannerSaved) return false
        val cleanName = name.trim().ifBlank { "Mi Perfil" }
        val cleanDescription = description.trim().take(160)
        val cleanAccent = AppThemeState.presets.firstOrNull { it.id == accentId }?.id ?: "spotify_green"
        val cleanGradient = AppThemeState.presets.firstOrNull { it.id == gradientEndId }?.id ?: "nebula_violet"
        val cleanUsername = username.trim().removePrefix("@").replace(" ", "_").take(24)
        prefs.edit()
            .putString("name", cleanName)
            .putString("description", cleanDescription)
            .putString("accent_id", cleanAccent)
            .putString("gradient_end_id", cleanGradient)
            .putBoolean("dark_theme", isDarkTheme)
            .putBoolean("black_white_theme", blackWhiteThemeEnabled)
            .putString("username", cleanUsername)
            .putString("background_style_id", backgroundStyleId)
            .putString("text_color_id", textColorId)
            .putString("border_color_id", borderColorId)
            .putString("avatar_border_color_id", avatarBorderColorId)
            .putBoolean("auto_theme", autoThemeByTime)
            .putString("visualizer_mode", visualizerMode)
            .putString("cover_frame_style", coverFrameStyleId)
            .putBoolean("ambient_motion", ambientMotionEnabled)
            .putBoolean("mini_compact", miniPlayerCompact)
            .putFloat("mini_transparency", miniPlayerTransparency)
            .putBoolean("mini_artwork", miniPlayerShowArtwork)
            .putBoolean("mini_next", miniPlayerShowNext)
            .putString("pinned_track_ids", org.json.JSONArray(pinnedTrackIds).toString())
            .apply()
        AppThemeState.applyPreset(cleanAccent)
        AppThemeState.applyTheme(isDarkTheme, autoThemeByTime)
        AppThemeState.applyBlackWhiteTheme(blackWhiteThemeEnabled)
        AppThemeState.applyPersonalization(backgroundStyleId, textColorId, borderColorId, avatarBorderColorId)
        AppThemeState.applyAdvancedAppearance(visualizerMode, coverFrameStyleId, ambientMotionEnabled, miniPlayerCompact, miniPlayerTransparency, miniPlayerShowArtwork, miniPlayerShowNext, pinnedTrackIds)
        _profile.value = UserProfile(
            name = cleanName,
            avatarPath = avatarFile.takeIf { it.isFile && it.length() > 0L }?.absolutePath,
            accentId = cleanAccent,
            description = cleanDescription,
            bannerPath = bannerFile.takeIf { it.isFile && it.length() > 0L }?.absolutePath,
            gradientEndId = cleanGradient,
            isDarkTheme = isDarkTheme,
            blackWhiteThemeEnabled = blackWhiteThemeEnabled,
            username = cleanUsername,
            backgroundStyleId = AppThemeState.backgroundStyleId,
            textColorId = AppThemeState.textColorId,
            borderColorId = AppThemeState.borderColorId,
            avatarBorderColorId = AppThemeState.avatarBorderColorId
            ,autoThemeByTime = autoThemeByTime
            ,visualizerMode = AppThemeState.visualizerMode
            ,coverFrameStyleId = AppThemeState.coverFrameStyleId
            ,ambientMotionEnabled = ambientMotionEnabled
            ,miniPlayerCompact = miniPlayerCompact
            ,miniPlayerTransparency = AppThemeState.miniPlayerTransparency
            ,miniPlayerShowArtwork = miniPlayerShowArtwork
            ,miniPlayerShowNext = miniPlayerShowNext
            ,pinnedTrackIds = AppThemeState.pinnedTrackIds
        )
        return true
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

    fun updateBannerFromUri(uri: Uri): Boolean = copyImage(uri, bannerFile) {
        _profile.value = _profile.value.copy(bannerPath = bannerFile.absolutePath)
    }

    fun updateBannerBytes(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        bannerFile.writeBytes(bytes)
        _profile.value = _profile.value.copy(bannerPath = bannerFile.absolutePath)
    }

    private fun copyImage(uri: Uri, destination: File, onSuccess: () -> Unit): Boolean = runCatching {
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            destination.outputStream().use { output -> input.copyTo(output) }
        } ?: error("No se pudo abrir la imagen")
        onSuccess()
    }.isSuccess

    fun getAvatarFile(): File? = if (avatarFile.isFile && avatarFile.length() > 0L) avatarFile else null
    fun getBannerFile(): File? = if (bannerFile.isFile && bannerFile.length() > 0L) bannerFile else null

    fun toJson(): JSONObject = JSONObject().apply {
        put("name", _profile.value.name)
        put("accentId", _profile.value.accentId)
        put("description", _profile.value.description)
        put("gradientEndId", _profile.value.gradientEndId)
        put("isDarkTheme", _profile.value.isDarkTheme)
        put("blackWhiteThemeEnabled", _profile.value.blackWhiteThemeEnabled)
        put("username", _profile.value.username)
        put("backgroundStyleId", _profile.value.backgroundStyleId)
        put("textColorId", _profile.value.textColorId)
        put("borderColorId", _profile.value.borderColorId)
        put("avatarBorderColorId", _profile.value.avatarBorderColorId)
        put("autoThemeByTime", _profile.value.autoThemeByTime)
        put("visualizerMode", _profile.value.visualizerMode)
        put("coverFrameStyleId", _profile.value.coverFrameStyleId)
        put("ambientMotionEnabled", _profile.value.ambientMotionEnabled)
        put("miniPlayerCompact", _profile.value.miniPlayerCompact)
        put("miniPlayerTransparency", _profile.value.miniPlayerTransparency.toDouble())
        put("miniPlayerShowArtwork", _profile.value.miniPlayerShowArtwork)
        put("miniPlayerShowNext", _profile.value.miniPlayerShowNext)
        put("pinnedTrackIds", org.json.JSONArray(_profile.value.pinnedTrackIds))
        put("containerBackgroundStyles", runCatching { JSONObject(prefs.getString("container_background_styles", "{}")) }.getOrDefault(JSONObject()))
    }

    fun restoreFromJson(json: JSONObject) {
        val name = json.optString("name", "").ifBlank { null }
        val accentId = json.optString("accentId", "").ifBlank { null }
        val description = json.optString("description", "")
        val gradientEndId = json.optString("gradientEndId", "").ifBlank { null }
        val isDarkTheme = json.optBoolean("isDarkTheme", _profile.value.isDarkTheme)
        val blackWhiteThemeEnabled = json.optBoolean("blackWhiteThemeEnabled", _profile.value.blackWhiteThemeEnabled)
        val username = json.optString("username", _profile.value.username)
        val backgroundStyleId = json.optString("backgroundStyleId", _profile.value.backgroundStyleId)
        val textColorId = json.optString("textColorId", _profile.value.textColorId)
        val borderColorId = json.optString("borderColorId", _profile.value.borderColorId)
        val avatarBorderColorId = json.optString("avatarBorderColorId", _profile.value.avatarBorderColorId)
        val autoTheme = json.optBoolean("autoThemeByTime", _profile.value.autoThemeByTime)
        val visualizer = json.optString("visualizerMode", _profile.value.visualizerMode)
        val coverFrame = json.optString("coverFrameStyleId", _profile.value.coverFrameStyleId)
        val ambient = json.optBoolean("ambientMotionEnabled", _profile.value.ambientMotionEnabled)
        val miniCompact = json.optBoolean("miniPlayerCompact", _profile.value.miniPlayerCompact)
        val miniTransparency = json.optDouble("miniPlayerTransparency", _profile.value.miniPlayerTransparency.toDouble()).toFloat()
        val miniArtwork = json.optBoolean("miniPlayerShowArtwork", _profile.value.miniPlayerShowArtwork)
        val miniNext = json.optBoolean("miniPlayerShowNext", _profile.value.miniPlayerShowNext)
        val pinned = json.optJSONArray("pinnedTrackIds")?.let { array -> (0 until array.length()).map { array.getLong(it) } } ?: _profile.value.pinnedTrackIds
        val containerStyles = json.optJSONObject("containerBackgroundStyles") ?: JSONObject()
        if (name != null) updateName(name)
        if (accentId != null) updateAccent(accentId)
        updateDescription(description)
        if (gradientEndId != null) updateGradientEnd(gradientEndId)
        updateTheme(isDarkTheme)
        _profile.value = _profile.value.copy(username = username, blackWhiteThemeEnabled = blackWhiteThemeEnabled, backgroundStyleId = backgroundStyleId, textColorId = textColorId, borderColorId = borderColorId, avatarBorderColorId = avatarBorderColorId, autoThemeByTime = autoTheme, visualizerMode = visualizer, coverFrameStyleId = coverFrame, ambientMotionEnabled = ambient, miniPlayerCompact = miniCompact, miniPlayerTransparency = miniTransparency, miniPlayerShowArtwork = miniArtwork, miniPlayerShowNext = miniNext, pinnedTrackIds = pinned)
        prefs.edit().putString("username", username).putString("background_style_id", backgroundStyleId).putString("text_color_id", textColorId).putString("border_color_id", borderColorId).putString("avatar_border_color_id", avatarBorderColorId).apply()
        AppThemeState.applyPersonalization(backgroundStyleId, textColorId, borderColorId, avatarBorderColorId)
        AppThemeState.applyTheme(isDarkTheme, autoTheme)
        AppThemeState.applyBlackWhiteTheme(blackWhiteThemeEnabled)
        AppThemeState.applyAdvancedAppearance(visualizer, coverFrame, ambient, miniCompact, miniTransparency, miniArtwork, miniNext, pinned)
        prefs.edit().putBoolean("black_white_theme", blackWhiteThemeEnabled).putBoolean("auto_theme", autoTheme).putString("visualizer_mode", visualizer).putString("cover_frame_style", coverFrame).putBoolean("ambient_motion", ambient).putBoolean("mini_compact", miniCompact).putFloat("mini_transparency", miniTransparency).putBoolean("mini_artwork", miniArtwork).putBoolean("mini_next", miniNext).putString("pinned_track_ids", org.json.JSONArray(pinned).toString()).putString("container_background_styles", containerStyles.toString()).apply()
    }
}
