package com.spaceaudio.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.spaceaudio.app.data.storage.AppThemeState

// Spotify-inspired dark palette
val SpaceBlack = Color(0xFF000000)
val SpaceDarkBg = Color(0xFF121212)
val SpaceCardBg = Color(0xFF181818)
val SpaceCardBorder = Color(0xFF282828)
val SpaceSurfaceSubtle = Color(0xFF242424)

val NeonCyan: Color
    get() = AppThemeState.accentColor
val NeonCyanSubtle: Color
    get() = AppThemeState.accentColor.copy(alpha = 0.20f)
val NebulaViolet = Color(0xFF535353)    // Neutral dark accent
val NebulaVioletSubtle = Color(0x33535353)
val ElectricEmerald = Color(0xFF1ED760) // Spotify Bright Green
val PlasmaAmber = Color(0xFFFFB74D)
val LaserPink = Color(0xFFE91E63)

val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFB3B3B3)
val TextMuted = Color(0xFF727272)

val NewBadgeBg: Color
    get() = AppThemeState.accentColor
val NewBadgeText = Color(0xFF000000)
val NewBadgeGlow: Color
    get() = AppThemeState.accentColor.copy(alpha = 0.40f)
