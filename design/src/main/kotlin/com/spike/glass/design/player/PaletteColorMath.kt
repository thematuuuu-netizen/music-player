package com.spike.glass.design.player

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Bounded HSL components at the boundary to Compose's HSL/HSV color constructors. */
data class HslComponents(
    val hueDegrees: Float,
    val saturation: Float,
    val lightness: Float,
)

data class HsvComponents(
    val hueDegrees: Float,
    val saturation: Float,
    val value: Float,
)

object PaletteColorMath {
    /** The only modulo implementation used for computed and externally derived palette hues. */
    private fun normalizedHue(hueDegrees: Double): Float {
        if (!hueDegrees.isFinite()) return 0f
        val remainder = hueDegrees % 360.0
        val wrapped = if (remainder < 0.0) remainder + 360.0 else remainder
        // A value just below 360 can round up to 360f when converted for Compose.
        val asFloat = wrapped.toFloat()
        return when {
            asFloat >= 360f -> 0f
            asFloat <= 0f -> 0f // Canonicalize IEEE negative zero to Compose's positive zero.
            else -> asFloat
        }
    }

    fun wrapHueDegrees(hueDegrees: Double): Float = normalizedHue(hueDegrees)

    /** Multiplies in Double so MediaStore-derived Int song IDs cannot overflow before wrapping. */
    fun hueFromSeed(seed: Int, multiplier: Int): Float =
        normalizedHue(seed.toDouble() * multiplier.toDouble())

    fun clampHsl(hueDegrees: Float, saturation: Float, lightness: Float): HslComponents =
        HslComponents(
            hueDegrees = normalizedHue(hueDegrees.toDouble()),
            saturation = clampUnit(saturation),
            lightness = clampUnit(lightness),
        )

    fun clampHsv(hueDegrees: Float, saturation: Float, value: Float): HsvComponents =
        HsvComponents(
            hueDegrees = normalizedHue(hueDegrees.toDouble()),
            saturation = clampUnit(saturation),
            value = clampUnit(value),
        )

    private fun clampUnit(value: Float): Float =
        if (value.isFinite()) value.coerceIn(0f, 1f) else 0f

    private const val AUTO_FALLBACK_HUE = 194f
    private const val ACHROMATIC_SAT_THRESHOLD = 0.10f
    private const val SKIN_BAND_MIN = 12f
    private const val SKIN_BAND_MAX = 44f
    private const val MUDDY_BAND_MIN = 55f
    private const val MUDDY_BAND_MAX = 105f

    /** Shortest unsigned angular distance between two hues in [0, 180]. */
    fun hueDistanceDegrees(a: Float, b: Float): Float {
        val na = normalizedHue(a.toDouble())
        val nb = normalizedHue(b.toDouble())
        val diff = abs(na - nb)
        return if (diff > 180f) 360f - diff else diff
    }

    /** Low-saturation fallback used when all palette candidates are achromatic or unloaded. */
    fun capsuleAchromaticFallbackHsl(isDark: Boolean): HslComponents =
        clampHsl(
            hueDegrees = AUTO_FALLBACK_HUE,
            saturation = if (isDark) 0.18f else 0.16f,
            lightness = if (isDark) 0.54f else 0.42f,
        )

    /**
     * Deterministic, analogous-first harmony HSL derived from `(dominant, vibrant, muted)`.
     * Penalises achromatic, crushed-dark, blown-white, skin-tone (12-44), and muddy olive/brown
     * (55-105) candidates. Never averages hues across the colour wheel.
     */
    fun computeCapsuleHarmonyHsl(
        dominantArgb: Long,
        vibrantArgb: Long,
        mutedArgb: Long,
        isDark: Boolean,
    ): HslComponents {
        val dominant = argbToHsl(dominantArgb)
        val vibrant = argbToHsl(vibrantArgb)
        val muted = argbToHsl(mutedArgb)

        val candidates = listOf(
            Triple(dominant, 0.0f, true),
            Triple(vibrant, 0.12f, false),
            Triple(muted, 0.02f, false),
        )
        val chromatic = candidates.filter { it.first.saturation >= ACHROMATIC_SAT_THRESHOLD }
        if (chromatic.isEmpty()) {
            return capsuleAchromaticFallbackHsl(isDark)
        }

        val chosen = chromatic.maxByOrNull { (hsl, roleBonus, _) ->
            scoreCandidate(hsl, roleBonus)
        }!!.first

        val hasChromaticDominant = dominant.saturation >= ACHROMATIC_SAT_THRESHOLD &&
            dominant.lightness > 0.08f && dominant.lightness < 0.94f

        var hue = chosen.hueDegrees
        if (hasChromaticDominant) {
            val distFromDom = hueDistanceDegrees(chosen.hueDegrees, dominant.hueDegrees)
            if (distFromDom < 20f) {
                val plusH = normalizedHue((dominant.hueDegrees + 30f).toDouble())
                val minusH = normalizedHue((dominant.hueDegrees - 30f).toDouble())
                val plusClear = min(
                    distanceToBand(plusH, MUDDY_BAND_MIN, MUDDY_BAND_MAX),
                    distanceToBand(plusH, SKIN_BAND_MIN, SKIN_BAND_MAX),
                )
                val minusClear = min(
                    distanceToBand(minusH, MUDDY_BAND_MIN, MUDDY_BAND_MAX),
                    distanceToBand(minusH, SKIN_BAND_MIN, SKIN_BAND_MAX),
                )
                hue = when {
                    plusClear > minusClear + 2f -> plusH
                    minusClear > plusClear + 2f -> minusH
                    hueDistanceDegrees(plusH, AUTO_FALLBACK_HUE) <=
                        hueDistanceDegrees(minusH, AUTO_FALLBACK_HUE) -> plusH
                    else -> minusH
                }
            }
        }

        var sat = chosen.saturation
        // Muddy olive/brown band guard (55-105): nudge cleanly out of the band.
        if (hue in MUDDY_BAND_MIN..MUDDY_BAND_MAX) {
            hue = if (hue < 72f) 48f else 115f
            sat *= 0.88f
        }

        val minSat = if (isDark) 0.32f else 0.24f
        val maxSat = if (isDark) 0.72f else 0.58f
        val minLight = if (isDark) 0.46f else 0.32f
        val maxLight = if (isDark) 0.64f else 0.50f

        sat = sat.coerceIn(minSat, maxSat)
        var light = chosen.lightness.coerceIn(minLight, maxLight)

        // Luminance cap so strict white (dark mode) / black (light mode) ink stays readable.
        if (isDark) {
            var guard = 0
            while (relativeLuminance(hslToRgb(hue, sat, light)) > 0.42f && light > 0.28f && guard < 16) {
                light -= 0.02f
                guard++
            }
        } else {
            var guard = 0
            while (relativeLuminance(hslToRgb(hue, sat, light)) < 0.08f && light < 0.62f && guard < 16) {
                light += 0.02f
                guard++
            }
            guard = 0
            while (relativeLuminance(hslToRgb(hue, sat, light)) > 0.45f && light > 0.24f && guard < 16) {
                light -= 0.02f
                guard++
            }
        }

        return clampHsl(hue, sat, light)
    }

    private fun scoreCandidate(hsl: HslComponents, roleBonus: Float): Float {
        var score = 1.0f + roleBonus + hsl.saturation.coerceIn(0f, 1f) * 0.45f
        if (hsl.saturation < ACHROMATIC_SAT_THRESHOLD) score -= 2.0f
        if (hsl.lightness < 0.12f) score -= 1.2f else if (hsl.lightness < 0.20f) score -= 0.45f
        if (hsl.lightness > 0.90f) score -= 1.2f else if (hsl.lightness > 0.82f) score -= 0.35f
        if (hsl.hueDegrees in SKIN_BAND_MIN..SKIN_BAND_MAX) score -= 0.75f
        if (hsl.hueDegrees in MUDDY_BAND_MIN..MUDDY_BAND_MAX) score -= 0.55f
        return score
    }

    private fun distanceToBand(hue: Float, minH: Float, maxH: Float): Float {
        val h = normalizedHue(hue.toDouble())
        if (h in minH..maxH) return 0f
        return min(hueDistanceDegrees(h, minH), hueDistanceDegrees(h, maxH))
    }

    private fun argbToHsl(argb: Long): HslComponents {
        val bits = argb.toInt()
        val r = ((bits shr 16) and 0xFF) / 255f
        val g = ((bits shr 8) and 0xFF) / 255f
        val b = (bits and 0xFF) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) * 0.5f
        if (delta <= 1e-5f) {
            return HslComponents(0f, 0f, clampUnit(l))
        }
        val s = if (l > 0.5f) delta / (2f - maxC - minC) else delta / (maxC + minC)
        val rawHue = when (maxC) {
            r -> ((g - b) / delta) + (if (g < b) 6f else 0f)
            g -> ((b - r) / delta) + 2f
            else -> ((r - g) / delta) + 4f
        } * 60f
        return clampHsl(rawHue, s, l)
    }

    private fun hslToRgb(hue: Float, sat: Float, light: Float): Triple<Float, Float, Float> {
        val h = normalizedHue(hue.toDouble())
        val s = clampUnit(sat)
        val l = clampUnit(light)
        if (s <= 1e-5f) return Triple(l, l, l)
        val c = (1f - abs(2f * l - 1f)) * s
        val hPrime = h / 60f
        val x = c * (1f - abs((hPrime % 2f) - 1f))
        val (r1, g1, b1) = when {
            hPrime < 1f -> Triple(c, x, 0f)
            hPrime < 2f -> Triple(x, c, 0f)
            hPrime < 3f -> Triple(0f, c, x)
            hPrime < 4f -> Triple(0f, x, c)
            hPrime < 5f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val m = l - c * 0.5f
        return Triple(r1 + m, g1 + m, b1 + m)
    }

    private fun srgbToLinear(channel: Float): Float {
        val v = channel.coerceIn(0f, 1f)
        return if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
    }

    private fun relativeLuminance(rgb: Triple<Float, Float, Float>): Float =
        0.2126f * srgbToLinear(rgb.first) +
            0.7152f * srgbToLinear(rgb.second) +
            0.0722f * srgbToLinear(rgb.third)
}
