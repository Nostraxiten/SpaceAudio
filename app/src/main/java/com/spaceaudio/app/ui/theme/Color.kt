package com.spaceaudio.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import com.spaceaudio.app.data.storage.AppThemeState

// Spotify-inspired dark palette
val SpaceBackgroundBrush: Brush get() = Brush.linearGradient(AppThemeState.backgroundGradientColors())
val SpaceDarkBg: Color get() = AppThemeState.backgroundGradientColors().first()
val SpaceBlack: Color get() = if (AppThemeState.blackWhiteThemeEnabled || AppThemeState.isDarkTheme) Color(0xFF000000) else Color(0xFFF4F5F7)
val SpaceCardBg: Color get() = if (AppThemeState.blackWhiteThemeEnabled) Color(0xFF000000) else (if (AppThemeState.isDarkTheme) Color(0xFF181818) else Color(0xFFF7F7FA)).copy(alpha = 0.90f)
val SpaceCardBorder: Color get() = if (AppThemeState.blackWhiteThemeEnabled) Color.White else AppThemeState.selectedBorderColor() ?: (if (AppThemeState.isDarkTheme) Color.White.copy(alpha = 0.22f) else Color(0xFF3E414A).copy(alpha = 0.24f))
val AvatarBorderColor: Color get() = AppThemeState.selectedAvatarBorderColor()
val SpaceSurfaceSubtle: Color get() = if (AppThemeState.blackWhiteThemeEnabled) Color(0xFF000000) else (if (AppThemeState.isDarkTheme) Color(0xFF242424) else Color(0xFFE8EAF0)).copy(alpha = 0.88f)

val NeonCyan: Color
    get() {
        val accent = AppThemeState.accentColor
        if (AppThemeState.blackWhiteThemeEnabled) return Color.White
        if (AppThemeState.isDarkTheme) return accent
        // Bright preset colors lose contrast on white. Darken only the UI accent,
        // while keeping the original swatches for the profile banner and picker.
        return accent.copy(red = accent.red * 0.48f, green = accent.green * 0.48f, blue = accent.blue * 0.48f)
    }
val NeonCyanSubtle: Color
    get() = (if (AppThemeState.blackWhiteThemeEnabled) Color.White else AppThemeState.accentColor).copy(alpha = 0.20f)
val NebulaViolet: Color get() = if (AppThemeState.blackWhiteThemeEnabled) Color.White else Color(0xFF535353)    // Neutral dark accent
val NebulaVioletSubtle = Color(0x33535353)
val ElectricEmerald: Color get() = if (AppThemeState.blackWhiteThemeEnabled) Color.White else Color(0xFF1ED760) // Spotify Bright Green
val PlasmaAmber: Color get() = if (AppThemeState.blackWhiteThemeEnabled) Color.White else Color(0xFFFFB74D)
val LaserPink: Color get() = if (AppThemeState.blackWhiteThemeEnabled) Color.White else Color(0xFFE91E63)

private val readableTextColor: Color
    get() = if (AppThemeState.blackWhiteThemeEnabled) Color.White else {
        val colors = AppThemeState.backgroundGradientColors()
        val averageLuminance = colors.map(Color::luminance).average()
        if (averageLuminance > 0.52) Color.Black else Color.White
    }

fun textColorOn(background: Color): Color = if (background.luminance() > 0.52f) Color.Black else Color.White

// Text colors are deliberately derived from the active surface; profile swatches
// can no longer force unreadable text colors.
val TextPrimary: Color get() = readableTextColor
val TextSecondary: Color get() = readableTextColor.copy(alpha = 0.82f)
val TextMuted: Color get() = readableTextColor.copy(alpha = 0.68f)

val NewBadgeBg: Color
    get() = if (AppThemeState.blackWhiteThemeEnabled) Color.White else AppThemeState.accentColor
val NewBadgeText = Color(0xFF000000)
val NewBadgeGlow: Color
    get() = (if (AppThemeState.blackWhiteThemeEnabled) Color.White else AppThemeState.accentColor).copy(alpha = 0.40f)
