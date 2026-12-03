package com.exul.screenrecorder.ui.v3.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Esquema de Movimiento Expresivo "Horizon Motion Scheme 2026".
 * Define las curvas físicas spring y easing de Material 3 Expressive.
 */
object HorizonMotion {
    // Easing Curves Material 3 Expressive
    val EmphasizedEasing: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

    // Spring Specifications para componentes interactivos y transiciones
    val ExpressiveSpring: AnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    val TactileSpring: AnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )

    val SmoothFadeTween: AnimationSpec<Float> = tween(
        durationMillis = 220,
        easing = EmphasizedDecelerate
    )
}
