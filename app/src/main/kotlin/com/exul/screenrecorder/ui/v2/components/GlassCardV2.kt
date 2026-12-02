package com.exul.screenrecorder.ui.v2.components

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
 * Contenedor visual de estética Glassmorphic 2026.
 * Incorpora bordes luminosos sutiles y Blur decorativo (en API 31+).
 * Compatible con Android 10+ (API 29) mediante fallbacks de opacidad y capas sólidas.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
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
                    glowColor.copy(alpha = 0.8f),
                    borderColor,
                    glowColor.copy(alpha = 0.3f),
                )
            )
        )
    } else {
        BorderStroke(1.dp, borderColor)
    }

    Surface(
        modifier = baseModifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        border = borderStroke,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            content = content,
        )
    }
}

/**
 * Banner decorativo o tarjeta destacada con gradiente ambiental.
 * Totalmente compatible con API 29+.
 */
@Composable
fun AmbientHighlightCard(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    shape: Shape = MaterialTheme.shapes.large,
    content: @Composable BoxScope.() -> Unit,
) {
    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            accentColor.copy(alpha = 0.18f),
            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.95f),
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
                        accentColor.copy(alpha = 0.6f),
                        accentColor.copy(alpha = 0.1f)
                    )
                ),
                shape
            )
            .padding(18.dp),
        content = content,
    )
}

/**
 * Blur decorativo seguro por versión de API.
 */
fun Modifier.apiSafeBlur(radius: Dp): Modifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    this.blur(radius)
} else {
    this
}
