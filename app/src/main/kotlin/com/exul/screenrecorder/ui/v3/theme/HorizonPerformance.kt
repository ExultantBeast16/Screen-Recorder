package com.exul.screenrecorder.ui.v3.theme

import android.app.ActivityManager
import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * Gestor de Rendimiento Adaptativo 2026.
 * Detecta automáticamente si el dispositivo es de gama baja (`isLowRamDevice`),
 * si está en modo de ahorro de batería (`isPowerSaveMode`), o si tiene animaciones reducidas en accesibilidad.
 */
@Immutable
data class HorizonPerformanceConfig(
    val isLowRamDevice: Boolean = false,
    val isPowerSaveMode: Boolean = false,
    val isAnimationsDisabled: Boolean = false,
) {
    /**
     * Indica si se deben desactivar automáticamente los efectos gráficos pesados
     * (blur de sistema, auras neón multicapa, partículas y pulso continuo).
     */
    val disableHeavyEffects: Boolean
        get() = isLowRamDevice || isPowerSaveMode
}

val LocalHorizonPerformance = staticCompositionLocalOf {
    HorizonPerformanceConfig()
}

@Composable
fun rememberHorizonPerformanceConfig(): HorizonPerformanceConfig {
    val context = LocalContext.current
    return remember(context) {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

        val isLowRam = activityManager?.isLowRamDevice == true
        val isPowerSave = powerManager?.isPowerSaveMode == true
        val animScale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.TRANSITION_ANIMATION_SCALE,
                1.0f
            )
        }.getOrDefault(1.0f)

        HorizonPerformanceConfig(
            isLowRamDevice = isLowRam,
            isPowerSaveMode = isPowerSave,
            isAnimationsDisabled = animScale == 0f,
        )
    }
}

@Composable
fun HorizonPerformanceProvider(
    content: @Composable () -> Unit,
) {
    val config = rememberHorizonPerformanceConfig()
    CompositionLocalProvider(
        LocalHorizonPerformance provides config,
        content = content,
    )
}
