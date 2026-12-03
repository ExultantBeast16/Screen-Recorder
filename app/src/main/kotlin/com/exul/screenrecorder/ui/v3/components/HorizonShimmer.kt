package com.exul.screenrecorder.ui.v3.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.exul.screenrecorder.data.ThemeMode
import com.exul.screenrecorder.ui.v3.theme.HorizonTheme
import com.exul.screenrecorder.ui.v3.theme.LocalHorizonPerformance

/**
 * Efecto Shimmer de carga adaptativo "Horizon Shimmer 2026".
 * Desactiva la animación continua en modo de ahorro de energía o dispositivos de gama baja.
 */
fun Modifier.horizonShimmer(
    shape: Shape = RoundedCornerShape(12.dp),
): Modifier = composed {
    val perf = LocalHorizonPerformance.current
    val disableHeavy = perf.disableHeavyEffects

    if (disableHeavy) {
        this.background(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = shape
        )
    } else {
        val transition = rememberInfiniteTransition(label = "shimmer")
        val translateAnim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1000f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmerTranslation"
        )

        val baseColor = MaterialTheme.colorScheme.surfaceContainerHigh
        val highlightColor = MaterialTheme.colorScheme.surfaceContainerHighest

        val brush = Brush.linearGradient(
            colors = listOf(
                baseColor,
                highlightColor,
                baseColor,
            ),
            start = Offset(translateAnim - 200f, translateAnim - 200f),
            end = Offset(translateAnim, translateAnim)
        )

        this.background(brush = brush, shape = shape)
    }
}

/**
 * Skeleton Loader para tarjetas de configuración y diagnósticos.
 */
@Composable
fun HorizonSkeletonCard(
    modifier: Modifier = Modifier,
) {
    HorizonGlassCard(modifier = modifier.fillMaxWidth()) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.5f)
                    .height(20.dp)
                    .horizonShimmer()
            )
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(14.dp)
                    .horizonShimmer()
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .height(14.dp)
                    .horizonShimmer()
            )
        }
    }
}

@Preview(name = "Horizon Skeleton Dark", showBackground = true)
@Composable
private fun HorizonSkeletonDarkPreview() {
    HorizonTheme(themeMode = ThemeMode.DARK) {
        Box(modifier = Modifier.padding(16.dp)) {
            HorizonSkeletonCard()
        }
    }
}

@Preview(name = "Horizon Skeleton Light", showBackground = true)
@Composable
private fun HorizonSkeletonLightPreview() {
    HorizonTheme(themeMode = ThemeMode.LIGHT) {
        Box(modifier = Modifier.padding(16.dp)) {
            HorizonSkeletonCard()
        }
    }
}
