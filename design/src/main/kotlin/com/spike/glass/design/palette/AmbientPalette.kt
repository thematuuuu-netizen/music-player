package com.spike.glass.design.palette

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * The three colours an artwork contributes to the interface, plus the
 * artwork's mean luminance (used to protect text contrast).
 *
 * Extracted **automatically** from the cover's own pixels — nothing here is
 * hand-picked. The extraction is pure math over ARGB ints so it is unit
 * tested in `:design` and never allocates Android graphics objects.
 */
@Immutable
data class AmbientPalette(
    /** The colour that covers the most area. */
    val dominant: Color,
    /** The most saturated colour with enough presence (drives the glow). */
    val vibrant: Color,
    /** A desaturated companion that keeps the gradient from shouting. */
    val muted: Color,
    /** Rec.709 mean luminance of the artwork, 0…1. */
    val meanLuma: Float,
) {
    /** Text tone that keeps contrast on this palette (WCAG-ish threshold). */
    val prefersDarkText: Boolean get() = meanLuma > 0.55f

    companion object {
        /**
         * Deterministic palette for artwork that does not exist (no-cover
         * songs). Same seed → same colours on every launch; the hue walks by
         * the golden angle so neighbouring songs look related but distinct.
         */
        fun fallback(seed: Int): AmbientPalette {
            val hue = ((seed * 137.508f) % 360f + 360f) % 360f
            return AmbientPalette(
                dominant = hsl(hue, 0.42f, 0.38f).toColor(),
                vibrant = hsl((hue + 28f) % 360f, 0.62f, 0.52f).toColor(),
                muted = hsl((hue - 24f + 360f) % 360f, 0.20f, 0.44f).toColor(),
                meanLuma = 0.38f,
            )
        }
    }
}

/** HSL → RGB with s and l in 0…1 (plain floats: the core stays Compose-free). */
fun hsl(h: Float, s: Float, l: Float): ArgbColor {
    val hh = ((h % 360f) + 360f) % 360f / 60f
    val ss = s.coerceIn(0f, 1f)
    val ll = l.coerceIn(0f, 1f)
    val c = (1f - kotlin.math.abs(2f * ll - 1f)) * ss
    val x = c * (1f - kotlin.math.abs(hh % 2f - 1f))
    val m = ll - c / 2f
    val (r, g, b) = when (hh.toInt()) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return ArgbColor.of(
        red = (r + m).coerceIn(0f, 1f),
        green = (g + m).coerceIn(0f, 1f),
        blue = (b + m).coerceIn(0f, 1f),
    )
}

/** RGB → HSL; returns hue in 0…360, saturation and lightness in 0…1. */
fun rgbToHsl(color: ArgbColor): FloatArray {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val l = (max + min) / 2f
    if (max == min) return floatArrayOf(0f, 0f, l)
    val d = max - min
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = when (max) {
        r -> ((g - b) / d + if (g < b) 6f else 0f)
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    } * 60f
    return floatArrayOf(h, s, l)
}

/** Rec.709 luminance of one ARGB int, 0…1 (alpha ignored). */
fun lumaOf(argb: Int): Float {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    return 0.2126f * r + 0.7152f * g + 0.0722f * b
}
