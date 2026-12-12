package com.rovian.capture.wrap

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Frozen in Time's motion is driven by the card's own clock (seconds since the card arrived), not by separate
 * animators: everything on a card is a function of that one number. Pausing (hold), going back and recording the
 * film are then exact, and nothing drifts out of step.
 */

/** A spring from 0 to 1 that starts [delay] seconds in: [period] is how long one swing takes, [damping] < 1 overshoots. */
fun spring01(t: Float, delay: Float = 0f, period: Float = 0.55f, damping: Float = 0.62f): Float {
    val x = t - delay
    if (x <= 0f) return 0f
    val w = 2 * PI.toFloat() / period
    val z = damping.coerceIn(0.05f, 0.999f)
    val wd = w * sqrt(1 - z * z)
    return 1f - exp(-z * w * x) * (cos(wd * x) + (z * w / wd) * sin(wd * x))
}

/** 0 → 1 between [from] and [from]+[dur] seconds, eased out (cubic). */
fun ease(t: Float, from: Float, dur: Float): Float {
    val p = ((t - from) / dur).coerceIn(0f, 1f)
    val q = 1 - p
    return 1 - q * q * q
}

/** 0 → 1 → 0 bump, for flashes and pulses. */
fun bump(t: Float, at: Float, dur: Float): Float {
    val p = ((t - at) / dur).coerceIn(0f, 1f)
    return sin(p * PI.toFloat())
}

fun lerpF(a: Float, b: Float, k: Float) = a + (b - a) * k

/** The palettes the cards wear, Wrapped-style: one loud ground, one ink. */
object WrapColors {
    val Night = Color(0xFF0E0B0B)
    val Ember = Color(0xFF8E2A1C)
    val Lime = Color(0xFFC8F56A)
    val Orange = Color(0xFFFF6B2C)
    val Cream = Color(0xFFF6EEE4)
    val Violet = Color(0xFF7B5CFF)
    val Pink = Color(0xFFFF4F7B)
    val Ink = Color(0xFF111111)
    val Sun = Color(0xFFFFC93C)
}
