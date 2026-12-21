package com.example.glimpse.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Motion specs. Springs are used for anything the user can interrupt (sheets, presses, toggles)
 * so animations stay fluid when retargeted; tweens only for fades.
 */
object GlimpseMotion {
    const val Fast = 120
    const val Standard = 220
    const val Slow = 360

    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    fun <T> spatial(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)

    fun <T> press(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessHigh)

    fun <T> fade(): FiniteAnimationSpec<T> = tween(Standard, easing = Emphasized)
    fun <T> fadeFast(): FiniteAnimationSpec<T> = tween(Fast, easing = Emphasized)
}
