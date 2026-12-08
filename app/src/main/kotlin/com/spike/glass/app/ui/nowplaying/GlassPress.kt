package com.spike.glass.app.ui.nowplaying

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.sqrt

/**
 * QWEA0/liquidum glass press feel, ported as **values** from
 * `liquidum/lib/src/glass_press.dart` (`_GlassPress`), not approximated.
 *
 * The laws (UIKit `_UIFlexInteractionSettings`, as liquidum transcribes them):
 *  - glass whose longest side is ≤ 115 pt is "ultra small": a 16 pt swell;
 *    longer glass moves toward "large" with its short side between 44 and
 *    160 pt, the swell falling from 16 to 4 pt;
 *  - the swell ratio is `(longestSide + lift) / longestSide`;
 *  - the rise uses the lift spring (541.54, 29.09), the fall uses the scale
 *    spring (246.74, 11.78) at small, (304.62, 20.94) at large, interpolated
 *    by largeness;
 *  - springs are converted to Compose's (stiffness, dampingRatio) with
 *    mass 1: stiffness = k, dampingRatio = c / (2 · √k);
 *  - the glow rises over 0.095 s and falls over 0.499 s, critically damped,
 *    peaking at 1.0 (ultra small), else 0.3 − 0.1 · largeness.
 *
 * Our transport buttons are 52–80 dp (~27–43 pt), so they sit in the
 * ultra-small band: 16 pt swell, glow at full strength. That is a deliberate
 * consequence of the laws, not a choice.
 */
@Immutable
data class GlassPressFeel(
    val riseStiffness: Float,
    val riseDamping: Float,
    val fallStiffness: Float,
    val fallDamping: Float,
    val swellRatio: Float,
    val glowOpacity: Float,
) {
    /** Compose spring for the press-in: liquidum's lift spring. */
    fun riseSpec() = spring<Float>(dampingRatio = riseDamping, stiffness = riseStiffness)

    /** Compose spring for the release: the scale spring for this size. */
    fun fallSpec() = spring<Float>(dampingRatio = fallDamping, stiffness = fallStiffness)
}

/** Builds the feel for a control of [size] (Compose dp ≈ pt). */
fun glassPressFeel(size: Dp): GlassPressFeel {
    val longest = size.value
    val shortest = size.value
    fun largeness(): Float =
        if (longest <= ULTRA_SMALL_LENGTH) 0f
        else ((shortest - 44f) / 116f).coerceIn(0f, 1f)

    val t = largeness()
    val lift = 16f - 12f * t
    val swell = if (longest <= 0f) 1f else (longest + lift) / longest
    val fallK = SMALL_SPRING_K + (LARGE_SPRING_K - SMALL_SPRING_K) * t
    val fallC = SMALL_SPRING_C + (LARGE_SPRING_C - SMALL_SPRING_C) * t
    val glow = if (longest <= ULTRA_SMALL_LENGTH) 1f else 0.3f - 0.1f * t
    return GlassPressFeel(
        riseStiffness = LIFT_SPRING_K,
        riseDamping = dampingRatio(LIFT_SPRING_K, LIFT_SPRING_C),
        fallStiffness = fallK,
        fallDamping = dampingRatio(fallK, fallC),
        swellRatio = swell,
        glowOpacity = glow,
    )
}

/**
 * Press state for one glass control: swell on the way in, scale-spring
 * release. Reads nothing in composition except the two animated floats via
 * `graphicsLayer`, so pressing a button does not recompose the row.
 */
@Composable
fun rememberGlassPressScale(size: Dp, pressed: Boolean): Pair<Float, Float> {
    val feel = remember(size) { glassPressFeel(size) }
    val swell by animateFloatAsState(
        targetValue = if (pressed) feel.swellRatio else 1f,
        animationSpec = if (pressed) feel.riseSpec() else feel.fallSpec(),
        label = "glassSwell",
    )
    val wash by animateFloatAsState(
        targetValue = if (pressed) feel.glowOpacity else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = stiffnessForResponse(if (pressed) PRESS_RISE_RESPONSE else PRESS_FALL_RESPONSE),
        ),
        label = "glassWash",
    )
    return swell to wash
}

private fun dampingRatio(stiffness: Float, damping: Float): Float =
    (damping / (2f * sqrt(stiffness))).coerceIn(0.05f, 1f)

/** Compose stiffness for a critically damped spring of the given response. */
private fun stiffnessForResponse(responseSeconds: Float): Float {
    val omega = 2f * PI.toFloat() / responseSeconds
    return omega * omega
}

// liquidum `_GlassPress` constants, verbatim.
private const val ULTRA_SMALL_LENGTH = 115f
private const val LIFT_SPRING_K = 541.54f
private const val LIFT_SPRING_C = 29.09f
private const val SMALL_SPRING_K = 246.74f
private const val SMALL_SPRING_C = 11.78f
private const val LARGE_SPRING_K = 304.62f
private const val LARGE_SPRING_C = 20.94f
private const val PRESS_RISE_RESPONSE = 0.095f
private const val PRESS_FALL_RESPONSE = 0.499f
