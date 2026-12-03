package com.exul.screenrecorder.ui.v3.theme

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

private val HorizonDarkColorScheme = darkColorScheme(
    primary                 = HorizonPalette.PlasmaRed,
    onPrimary               = Color.White,
    primaryContainer        = HorizonPalette.DarkPlasmaContainer,
    onPrimaryContainer      = HorizonPalette.OnPlasmaContainer,
    secondary               = HorizonPalette.QuantumCyan,
    onSecondary             = Color(0xFF003840),
    secondaryContainer      = HorizonPalette.DarkCyanContainer,
    onSecondaryContainer    = HorizonPalette.OnCyanContainer,
    tertiary                = HorizonPalette.EmeraldPulse,
    onTertiary              = Color(0xFF003B1C),
    tertiaryContainer       = HorizonPalette.DarkEmeraldContainer,
    onTertiaryContainer     = HorizonPalette.OnEmeraldContainer,
    background              = HorizonPalette.ObsidianBackground,
    onBackground            = HorizonPalette.OnObsidianText,
    surface                 = HorizonPalette.ObsidianSurface,
    onSurface               = HorizonPalette.OnObsidianText,
    surfaceVariant          = HorizonPalette.ObsidianSurfaceVariant,
    onSurfaceVariant        = HorizonPalette.OnObsidianMuted,
    surfaceContainerLow     = HorizonPalette.ObsidianSurface,
    surfaceContainer        = HorizonPalette.ObsidianSurfaceVariant,
    surfaceContainerHigh    = HorizonPalette.ObsidianContainerHigh,
    surfaceContainerHighest = HorizonPalette.ObsidianContainerHighest,
    outline                 = HorizonPalette.ObsidianOutline,
    outlineVariant          = HorizonPalette.ObsidianOutlineVariant,
    error                   = HorizonPalette.PlasmaRed,
    onError                 = Color.White,
)

private val HorizonLightColorScheme = lightColorScheme(
    primary                 = Color(0xFFE52E4D),
    onPrimary               = Color.White,
    primaryContainer        = Color(0xFFFFD9DF),
    onPrimaryContainer      = Color(0xFF41000A),
    secondary               = Color(0xFF006875),
    onSecondary             = Color.White,
    secondaryContainer      = Color(0xFFB8F4FF),
    onSecondaryContainer    = Color(0xFF001F24),
    tertiary                = Color(0xFF006C38),
    onTertiary              = Color.White,
    tertiaryContainer       = Color(0xFF90F8B9),
    onTertiaryContainer    = Color(0xFF00210D),
    background              = HorizonPalette.CrystalBackground,
    onBackground            = HorizonPalette.OnCrystalText,
    surface                 = HorizonPalette.CrystalSurface,
    onSurface               = HorizonPalette.OnCrystalText,
    surfaceVariant          = HorizonPalette.CrystalSurfaceVariant,
    onSurfaceVariant        = HorizonPalette.OnCrystalMuted,
    surfaceContainerLow     = HorizonPalette.CrystalSurface,
    surfaceContainer        = HorizonPalette.CrystalSurfaceVariant,
    surfaceContainerHigh    = HorizonPalette.CrystalContainerHigh,
    surfaceContainerHighest = HorizonPalette.CrystalContainerHighest,
    outline                 = HorizonPalette.CrystalOutline,
    outlineVariant          = HorizonPalette.CrystalOutlineVariant,
    error                   = Color(0xFFBA1A1A),
    onError                 = Color.White,
)

val HorizonShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small      = RoundedCornerShape(16.dp),
    medium     = RoundedCornerShape(22.dp),
    large      = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun HorizonTheme(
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
        isDark -> HorizonDarkColorScheme
        else   -> HorizonLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        shapes      = HorizonShapes,
        content     = content,
    )
}
