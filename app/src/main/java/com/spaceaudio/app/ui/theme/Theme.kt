package com.spaceaudio.app.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.spaceaudio.app.data.storage.AppThemeState

@Composable
fun SpaceAudioTheme(
    darkTheme: Boolean = AppThemeState.isDarkTheme,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) darkColorScheme(
        primary = NeonCyan, onPrimary = SpaceBlack, secondary = NebulaViolet,
        onSecondary = TextPrimary, tertiary = ElectricEmerald, background = SpaceBlack,
        onBackground = TextPrimary, surface = SpaceCardBg, onSurface = TextPrimary,
        surfaceVariant = SpaceSurfaceSubtle, onSurfaceVariant = TextSecondary, outline = SpaceCardBorder
    ) else lightColorScheme(
        primary = NeonCyan, onPrimary = SpaceBlack, secondary = NebulaViolet,
        onSecondary = TextPrimary, tertiary = ElectricEmerald, background = SpaceDarkBg,
        onBackground = TextPrimary, surface = SpaceCardBg, onSurface = TextPrimary,
        surfaceVariant = SpaceSurfaceSubtle, onSurfaceVariant = TextSecondary, outline = SpaceCardBorder
    )
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.statusBarColor = SpaceDarkBg.toArgb()
                window.navigationBarColor = SpaceDarkBg.toArgb()
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SpaceTypography,
        content = content
    )
}
