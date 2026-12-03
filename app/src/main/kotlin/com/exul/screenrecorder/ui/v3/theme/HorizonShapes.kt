package com.exul.screenrecorder.ui.v3.theme

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Sistema de Formas Expresivas Material 3 "Horizon Shapes 2026".
 * Define asimetrías orgánicas, squircles y formas poligonales regulares.
 */
val HorizonShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small      = RoundedCornerShape(16.dp),
    medium     = RoundedCornerShape(22.dp),
    large      = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

/**
 * Forma asimétrica expresiva Studio Card.
 */
val StudioAsymmetricCardShape = RoundedCornerShape(
    topStart = CornerSize(28.dp),
    topEnd = CornerSize(12.dp),
    bottomEnd = CornerSize(28.dp),
    bottomStart = CornerSize(28.dp),
)

/**
 * Crea una forma poligonal regular con 'vertices' lados para botones e indicadores distintivos.
 */
fun createRegularPolygonShape(vertices: Int = 6): Shape = GenericShape { size, _ ->
    val radius = size.minDimension / 2f
    val centerX = size.width / 2f
    val centerY = size.height / 2f
    val angleStep = (2.0 * Math.PI) / vertices
    val startAngle = -Math.PI / 2.0

    reset()
    for (i in 0 until vertices) {
        val angle = startAngle + (i * angleStep)
        val x = centerX + (radius * cos(angle)).toFloat()
        val y = centerY + (radius * sin(angle)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/**
 * Hexágono estilizado para insignias y botones técnicos.
 */
val HexagonShape: Shape = createRegularPolygonShape(vertices = 6)

/**
 * Octágono para badges de advertencia / cámara.
 */
val OctagonShape: Shape = createRegularPolygonShape(vertices = 8)
