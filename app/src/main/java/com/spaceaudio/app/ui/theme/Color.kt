package com.spaceaudio.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import com.spaceaudio.app.data.storage.AppThemeState

// Spotify-inspired dark palette
val SpaceBackgroundBrush: Brush get() = Brush.linearGradient(AppThemeState.backgroundGradientColors())
val SpaceDarkBg: Color get() = AppThemeState.backgroundGradientColors().first()
val SpaceBlack: Color get() = if (AppThemeState.isDarkTheme) Color(0xFF000000) else Color(0xFFF4F5F7)
val SpaceCardBg: Color get() = (if (AppThemeState.isDarkTheme) Color(0xFF181818) else Color(0xFFF7F7FA)).copy(alpha = 0.90f)
val SpaceCardBorder: Color get() = AppThemeState.selectedBorderColor() ?: (if (AppThemeState.isDarkTheme) Color.White.copy(alpha = 0.22f) else Color(0xFF3E414A).copy(alpha = 0.24f))
val AvatarBorderColor: Color get() = AppThemeState.selectedAvatarBorderColor()
val SpaceSurfaceSubtle: Color get() = (if (AppThemeState.isDarkTheme) Color(0xFF242424) else Color(0xFFE8EAF0)).copy(alpha = 0.88f)

val NeonCyan: Color
    get() {
        val accent = AppThemeState.accentColor
        if (AppThemeState.isDarkTheme) return accent
        // Bright preset colors lose contrast on white. Darken only the UI accent,
        // while keeping the original swatches for the profile banner and picker.
        return accent.copy(red = accent.red * 0.48f, green = accent.green * 0.48f, blue = accent.blue * 0.48f)
    }
val NeonCyanSubtle: Color
    get() = AppThemeState.accentColor.copy(alpha = 0.20f)
val NebulaViolet = Color(0xFF535353)    // Neutral dark accent
val NebulaVioletSubtle = Color(0x33535353)
val ElectricEmerald = Color(0xFF1ED760) // Spotify Bright Green
val PlasmaAmber = Color(0xFFFFB74D)
val LaserPink = Color(0xFFE91E63)

val TextPrimary: Color get() = AppThemeState.selectedTextColor() ?: if (AppThemeState.isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF202127)
val TextSecondary: Color get() = AppThemeState.selectedTextColor()?.copy(alpha = 0.78f) ?: if (AppThemeState.isDarkTheme) Color(0xFFB3B3B3) else Color(0xFF4C5059)
val TextMuted: Color get() = AppThemeState.selectedTextColor()?.copy(alpha = 0.58f) ?: if (AppThemeState.isDarkTheme) Color(0xFF727272) else Color(0xFF555A64)

val NewBadgeBg: Color
    get() = AppThemeState.accentColor
val NewBadgeText = Color(0xFF000000)
val NewBadgeGlow: Color
    get() = AppThemeState.accentColor.copy(alpha = 0.40f)
