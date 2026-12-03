package com.exul.screenrecorder.ui.v3.components

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.tooling.preview.Preview
import com.exul.screenrecorder.data.ThemeMode
import com.exul.screenrecorder.ui.v3.theme.HorizonPalette
import com.exul.screenrecorder.ui.v3.theme.HorizonTheme
import com.exul.screenrecorder.ui.v3.theme.LocalHorizonPerformance
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fondo Animado "Horizon Mesh Gradient 2026".
 * Genera un ambiente fluido y vivo con gradientes pulsantes radiales/mesh.
 * Se adapta automáticamente desactivando animaciones pesadas en dispositivos de gama baja o ahorro de energía.
 */
@Composable
fun HorizonAnimatedBackground(
    modifier: Modifier = Modifier,
    isRecording: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val perf = LocalHorizonPerformance.current
    val disableHeavy = perf.disableHeavyEffects
    val isDark = isSystemInDarkTheme()

    val transition = rememberInfiniteTransition(label = "horizon_bg_anim")
    val time by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "time"
    )

    val primaryColor = if (isRecording) HorizonPalette.PlasmaRed else MaterialTheme.colorScheme.primary
    val secondaryColor = HorizonPalette.QuantumCyan
    val backgroundColor = MaterialTheme.colorScheme.background

    Box(modifier = modifier.fillMaxSize()) {
        if (!disableHeavy) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height

                val x1 = width * (0.3f + 0.15f * cos(time))
                val y1 = height * (0.25f + 0.12f * sin(time * 0.8f))

                val x2 = width * (0.7f + 0.18f * sin(time * 0.7f))
                val y2 = height * (0.65f + 0.15f * cos(time * 0.9f))

                // Fondo base
                drawRect(color = backgroundColor)

                // Círculo fluido 1 (Primario)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = if (isDark) 0.18f else 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(x1, y1),
                        radius = width.coerceAtLeast(height) * 0.65f
                    ),
                    center = Offset(x1, y1),
                    radius = width.coerceAtLeast(height) * 0.65f
                )

                // Círculo fluido 2 (Secundario)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            secondaryColor.copy(alpha = if (isDark) 0.14f else 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(x2, y2),
                        radius = width.coerceAtLeast(height) * 0.55f
                    ),
                    center = Offset(x2, y2),
                    radius = width.coerceAtLeast(height) * 0.55f
                )
            }
        } else {
            // Fondo estático económico para gama baja / ahorro de batería
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(color = backgroundColor)
            }
        }

        content()
    }
}

@Preview(name = "Horizon Background Dark", showBackground = true)
@Composable
private fun HorizonAnimatedBackgroundDarkPreview() {
    HorizonTheme(themeMode = ThemeMode.DARK) {
        HorizonAnimatedBackground(isRecording = false) {}
    }
}

@Preview(name = "Horizon Background Light", showBackground = true)
@Composable
private fun HorizonAnimatedBackgroundLightPreview() {
    HorizonTheme(themeMode = ThemeMode.LIGHT) {
        HorizonAnimatedBackground(isRecording = true) {}
    }
}
