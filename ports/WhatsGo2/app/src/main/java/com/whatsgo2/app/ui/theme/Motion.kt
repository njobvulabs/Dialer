package com.whatsgo2.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp

/**
 * Shared M3 Expressive motion + shape tokens, used by BOTH home and chat.
 * spatial = position / size / shape (may overshoot). effects = color / alpha (never overshoot).
 */
val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

fun <T> spatialFast() = spring<T>(dampingRatio = 0.6f, stiffness = 800f)
fun <T> spatialDefault() = spring<T>(dampingRatio = 0.8f, stiffness = 380f)
fun <T> spatialSlow() = spring<T>(dampingRatio = 0.8f, stiffness = 200f)

/** Layout growth (e.g. a new bubble opening up): no overshoot, so neighbours never wobble. */
fun <T> spatialSettle() = spring<T>(dampingRatio = 1f, stiffness = 450f)

/** Full-screen slides: bounce would expose a gap at the screen edge, so critically damped. */
fun <T> spatialNoBounce() = spring<T>(dampingRatio = 1f, stiffness = 700f)

fun <T> effectsFast() = spring<T>(dampingRatio = 1f, stiffness = 3800f)
fun <T> effectsDefault() = spring<T>(dampingRatio = 1f, stiffness = 1600f)
fun <T> effectsSlow() = spring<T>(dampingRatio = 1f, stiffness = 800f)

/** Corner tokens (dp) shared by bubbles, rows, buttons and sheets. */
object Corner {
    val Tail = 4.dp
    val Tight = 6.dp
    val Medium = 12.dp
    val Large = 20.dp
    val ExtraLarge = 28.dp
}