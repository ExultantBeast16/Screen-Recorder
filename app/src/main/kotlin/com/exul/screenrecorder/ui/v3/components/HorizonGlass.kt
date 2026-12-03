package com.exul.screenrecorder.ui.v3.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.exul.screenrecorder.data.ThemeMode
import com.exul.screenrecorder.ui.v3.theme.HorizonPalette
import com.exul.screenrecorder.ui.v3.theme.HorizonTheme
import com.exul.screenrecorder.ui.v3.theme.LocalHorizonPerformance

/**
 * Contenedor futurista de cristal translúcido "Horizon Glass 2026".
 * Se adapta automáticamente omitiendo elevación pesada y gradientes complejos en modo de ahorro de energía o gama baja.
 */
@Composable
fun HorizonGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
    glowColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val perf = LocalHorizonPerformance.current
    val disableHeavy = perf.disableHeavyEffects

    val baseModifier = if (onClick != null) {
        modifier
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        modifier.clip(shape)
    }

    val borderStroke = if (glowColor != null && !disableHeavy) {
        BorderStroke(
            1.5.dp,
            Brush.linearGradient(
                colors = listOf(
                    glowColor.copy(alpha = 0.85f),
                    borderColor,
                    glowColor.copy(alpha = 0.25f),
                )
            )
        )
    } else {
        BorderStroke(1.dp, glowColor ?: borderColor)
    }

    Surface(
        modifier = baseModifier,
        shape = shape,
        color = if (disableHeavy) MaterialTheme.colorScheme.surfaceContainerHigh
                else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f),
        tonalElevation = if (disableHeavy) 2.dp else 8.dp,
        shadowElevation = if (disableHeavy) 0.dp else 6.dp,
        border = borderStroke,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            content = content,
        )
    }
}

/**
 * Tarjeta destacada con gradiente ambiental para banners y alertas.
 */
@Composable
fun HorizonAmbientCard(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    shape: Shape = MaterialTheme.shapes.extraLarge,
    content: @Composable BoxScope.() -> Unit,
) {
    val perf = LocalHorizonPerformance.current
    val disableHeavy = perf.disableHeavyEffects

    val backgroundBrush = if (disableHeavy) {
        SolidColor(MaterialTheme.colorScheme.surfaceContainer)
    } else {
        Brush.verticalGradient(
            colors = listOf(
                accentColor.copy(alpha = 0.20f),
                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
            )
        )
    }

    val borderBrush = if (disableHeavy) {
        SolidColor(accentColor)
    } else {
        Brush.horizontalGradient(
            listOf(
                accentColor.copy(alpha = 0.7f),
                accentColor.copy(alpha = 0.15f)
            )
        )
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundBrush)
            .border(1.dp, borderBrush, shape)
            .padding(20.dp),
        content = content,
    )
}

/**
 * Blur decorativo seguro para APIs Android y adaptativo según rendimiento.
 */
@Composable
fun Modifier.horizonSafeBlur(radius: Dp): Modifier {
    val perf = LocalHorizonPerformance.current
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !perf.disableHeavyEffects) {
        this.blur(radius)
    } else {
        this
    }
}

@Preview(name = "Horizon Glass Card Dark", showBackground = true)
@Composable
private fun HorizonGlassCardDarkPreview() {
    HorizonTheme(themeMode = ThemeMode.DARK) {
        HorizonGlassCard(glowColor = HorizonPalette.PlasmaRed) {
            Text("Horizon Glass Card Preview", color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Preview(name = "Horizon Glass Card Light", showBackground = true)
@Composable
private fun HorizonGlassCardLightPreview() {
    HorizonTheme(themeMode = ThemeMode.LIGHT) {
        HorizonGlassCard(glowColor = HorizonPalette.QuantumCyan) {
            Text("Horizon Glass Card Preview Light", color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
