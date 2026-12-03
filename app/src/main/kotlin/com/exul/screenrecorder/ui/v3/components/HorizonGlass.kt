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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Contenedor futurista de cristal translúcido "Horizon Glass 2026".
 * Soporta bordes luminosos neón, elevación sutil de sombra y retrocompatibilidad API 29+.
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
    val baseModifier = if (onClick != null) {
        modifier
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        modifier.clip(shape)
    }

    val borderStroke = if (glowColor != null) {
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
        BorderStroke(1.dp, borderColor)
    }

    Surface(
        modifier = baseModifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f),
        tonalElevation = 8.dp,
        shadowElevation = 6.dp,
        border = borderStroke,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            content = content,
        )
    }
}

/**
 * Tarjeta destacada con gradiente ambiental hiper-luminoso para banners y alertas.
 */
@Composable
fun HorizonAmbientCard(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    shape: Shape = MaterialTheme.shapes.extraLarge,
    content: @Composable BoxScope.() -> Unit,
) {
    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            accentColor.copy(alpha = 0.20f),
            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
        )
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundBrush)
            .border(
                1.dp,
                Brush.horizontalGradient(
                    listOf(
                        accentColor.copy(alpha = 0.7f),
                        accentColor.copy(alpha = 0.15f)
                    )
                ),
                shape
            )
            .padding(20.dp),
        content = content,
    )
}

/**
 * Blur decorativo seguro para APIs Android.
 */
fun Modifier.horizonSafeBlur(radius: Dp): Modifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    this.blur(radius)
} else {
    this
}
