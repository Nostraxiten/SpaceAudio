package com.spaceaudio.app.ui.theme

import android.app.Activity
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.spaceaudio.app.data.storage.AppThemeState

@Composable
fun SpaceAudioTheme(
    darkTheme: Boolean = AppThemeState.isDarkTheme,
    content: @Composable () -> Unit
) {
    val monochrome = AppThemeState.blackWhiteThemeEnabled
    val colorScheme = if (darkTheme || monochrome) darkColorScheme(
        primary = if (monochrome) Color.White else NeonCyan,
        onPrimary = textColorOn(NeonCyan), secondary = if (monochrome) Color.White else NebulaViolet,
        onSecondary = TextPrimary,
        secondaryContainer = if (monochrome) Color.White else NeonCyanSubtle,
        onSecondaryContainer = if (monochrome) Color.Black else TextPrimary,
        tertiary = ElectricEmerald, background = SpaceBlack,
        onBackground = TextPrimary, surface = SpaceCardBg, onSurface = TextPrimary,
        surfaceVariant = SpaceSurfaceSubtle, onSurfaceVariant = TextSecondary, outline = SpaceCardBorder,
        surfaceTint = if (monochrome) Color.White else NeonCyan
    ) else lightColorScheme(
        primary = NeonCyan, onPrimary = textColorOn(NeonCyan), secondary = NebulaViolet,
        onSecondary = TextPrimary,
        secondaryContainer = NeonCyanSubtle, onSecondaryContainer = TextPrimary,
        tertiary = ElectricEmerald, background = SpaceDarkBg,
        onBackground = TextPrimary, surface = SpaceCardBg, onSurface = TextPrimary,
        surfaceVariant = SpaceSurfaceSubtle, onSurfaceVariant = TextSecondary, outline = SpaceCardBorder
    )
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.statusBarColor = (if (monochrome) Color.Black else SpaceDarkBg).toArgb()
                window.navigationBarColor = (if (monochrome) Color.Black else SpaceDarkBg).toArgb()
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme && !monochrome
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme && !monochrome
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SpaceTypography
    ) {
        CompositionLocalProvider(LocalContentColor provides TextPrimary) {
            content()
        }
    }
}
