package com.exul.screenrecorder.ui.v2.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.exul.screenrecorder.data.ThemeMode

private val CyberDarkColorScheme = darkColorScheme(
    primary                 = CyberPalette.NeonRed,
    onPrimary               = Color.White,
    primaryContainer        = CyberPalette.DarkRedContainer,
    onPrimaryContainer      = CyberPalette.OnRedContainer,
    secondary               = CyberPalette.ElectricCyan,
    onSecondary             = Color(0xFF00363D),
    secondaryContainer      = CyberPalette.DarkCyanContainer,
    onSecondaryContainer    = CyberPalette.OnCyanContainer,
    tertiary                = CyberPalette.EmeraldGreen,
    onTertiary              = Color(0xFF003819),
    tertiaryContainer       = CyberPalette.DarkEmeraldContainer,
    onTertiaryContainer     = CyberPalette.OnEmeraldContainer,
    background              = CyberPalette.DeepBackground,
    onBackground            = CyberPalette.OnDeepText,
    surface                 = CyberPalette.DeepSurface,
    onSurface               = CyberPalette.OnDeepText,
    surfaceVariant          = CyberPalette.DeepSurfaceVariant,
    onSurfaceVariant        = CyberPalette.OnDeepTextMuted,
    surfaceContainerLow     = CyberPalette.DeepSurface,
    surfaceContainer        = CyberPalette.DeepSurfaceVariant,
    surfaceContainerHigh    = CyberPalette.DeepSurfaceContainerHigh,
    surfaceContainerHighest = CyberPalette.DeepSurfaceContainerHighest,
    outline                 = CyberPalette.DeepOutline,
    outlineVariant          = CyberPalette.DeepOutlineVariant,
    error                   = CyberPalette.NeonRed,
    onError                 = Color.White,
)

private val CyberLightColorScheme = lightColorScheme(
    primary                 = Color(0xFFD32F2F),
    onPrimary               = Color.White,
    primaryContainer        = Color(0xFFFFDAD6),
    onPrimaryContainer      = Color(0xFF410002),
    secondary               = Color(0xFF006875),
    onSecondary             = Color.White,
    secondaryContainer      = Color(0xFF97F0FF),
    onSecondaryContainer    = Color(0xFF001F24),
    tertiary                = Color(0xFF006C38),
    onTertiary              = Color.White,
    tertiaryContainer       = Color(0xFF89F8B3),
    onTertiaryContainer    = Color(0xFF00210D),
    background              = CyberPalette.PureBackground,
    onBackground            = CyberPalette.OnPureText,
    surface                 = CyberPalette.PureSurface,
    onSurface               = CyberPalette.OnPureText,
    surfaceVariant          = CyberPalette.PureSurfaceVariant,
    onSurfaceVariant        = CyberPalette.OnPureTextMuted,
    surfaceContainerLow     = CyberPalette.PureSurface,
    surfaceContainer        = CyberPalette.PureSurfaceVariant,
    surfaceContainerHigh    = CyberPalette.PureSurfaceContainerHigh,
    surfaceContainerHighest = CyberPalette.PureSurfaceContainerHighest,
    outline                 = CyberPalette.PureOutline,
    outlineVariant          = CyberPalette.PureOutlineVariant,
    error                   = Color(0xFFBA1A1A),
    onError                 = Color.White,
)

val Modern2026Shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small      = RoundedCornerShape(14.dp),
    medium     = RoundedCornerShape(20.dp),
    large      = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun NewAppTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT  -> false
        ThemeMode.DARK   -> true
    }

    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> CyberDarkColorScheme
        else   -> CyberLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        shapes      = Modern2026Shapes,
        content     = content,
    )
}
