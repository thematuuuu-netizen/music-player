package com.spike.glass.design.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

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

    /** Weighted hue family representative color extracted from cover artwork or Halo palette. */
    data class CapsuleHueFamily(
        val representativeArgb: Long,
        val weight: Float,
    )

    /** Perceptually uniform OKLCH components (L in [0,1], C >= 0, H in [0,360)). */
    data class OklchComponents(
        val lightness: Float,
        val chroma: Float,
        val hueDegrees: Float,
    )

    private const val OKLCH_ACHROMATIC_CHROMA = 0.030f
    // OKLCH blue band (~HSL 190..260) and perceptual blue center for anti-blue-bias rule.
    private const val OKLCH_BLUE_BAND_MIN = 215f
    private const val OKLCH_BLUE_BAND_MAX = 280f
    private const val OKLCH_BLUE_CENTER = 250f
    // OKLCH low-to-mid-chroma skin/hair/beige zone (high-chroma orange/coral/gold are NOT penalized).
    private const val OKLCH_SKIN_MIN = 32f
    private const val OKLCH_SKIN_MAX = 82f
    private const val OKLCH_SKIN_LOW_CHROMA_MAX = 0.135f
    // OKLCH muddy olive/brown zone (~HSL 52..102).
    private const val OKLCH_MUDDY_MIN = 82f
    private const val OKLCH_MUDDY_MAX = 128f

    /** Shortest unsigned angular distance between two hues in [0, 180]. */
    fun hueDistanceDegrees(a: Float, b: Float): Float {
        val na = normalizedHue(a.toDouble())
        val nb = normalizedHue(b.toDouble())
        val diff = abs(na - nb)
        return if (diff > 180f) 360f - diff else diff
    }

    /** Shortest signed angular delta from `from` to `to` in (-180, 180]. */
    private fun signedHueDelta(from: Float, to: Float): Float {
        val raw = normalizedHue(to.toDouble()) - normalizedHue(from.toDouble())
        return when {
            raw > 180f -> raw - 360f
            raw <= -180f -> raw + 360f
            else -> raw
        }
    }

    /**
     * True neutral silver fallback (saturation <= 0.08, no blue 194 bias) used when all
     * palette families are genuinely monochrome or artwork has not loaded yet.
     */
    fun capsuleAchromaticFallbackHsl(isDark: Boolean): HslComponents =
        clampHsl(
            hueDegrees = 0f,
            saturation = if (isDark) 0.04f else 0.05f,
            lightness = if (isDark) 0.56f else 0.42f,
        )

    /**
     * Legacy 3-colour entry point delegated to OKLCH harmony v2 so no caller retains
     * the old HSL blue-biased scoring or 194-degree tie-break.
     */
    fun computeCapsuleHarmonyHsl(
        dominantArgb: Long,
        vibrantArgb: Long,
        mutedArgb: Long,
        isDark: Boolean,
    ): HslComponents = computeCapsuleHarmonyHslV2(
        families = listOf(
            CapsuleHueFamily(dominantArgb, 0.50f),
            CapsuleHueFamily(vibrantArgb, 0.30f),
            CapsuleHueFamily(mutedArgb, 0.20f),
        ),
        backgroundDominantArgb = dominantArgb,
        isDark = isDark,
    )

    private data class WeightedOklchFamily(
        val oklch: OklchComponents,
        val weight: Float,
    )

    private fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun lerpHueDegrees(from: Float, to: Float, t: Float): Float =
        normalizedHue(from.toDouble() + signedHueDelta(from, to).toDouble() * t.toDouble())

    private fun smoothstep(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    /** Keeps black ink readable (~5.8:1+) on darker moody light-mode cover backgrounds. */
    private fun ensureLightBgContrast(lightness: Float, chroma: Float, hueDegrees: Float): Float {
        var l = lightness.coerceIn(0f, 1f)
        var guard = 0
        while (relativeLuminance(oklchToRgbGamutMapped(l, chroma, hueDegrees)) < 0.24f &&
            l < 0.85f && guard < 16
        ) {
            l += 0.015f
            guard++
        }
        return l
    }

    private fun linearToSrgbUnit(value: Double): Double {
        val c = value.coerceIn(0.0, 1.0)
        return if (c <= 0.0031308) 12.92 * c else 1.055 * Math.pow(c, 1.0 / 2.4) - 0.055
    }

    private fun oklchFitsSrgb(l: Double, c: Double, cosH: Double, sinH: Double): Boolean {
        val a = c * cosH
        val b = c * sinH
        val l_ = l + 0.3963377774 * a + 0.2158037573 * b
        val m_ = l - 0.1055613458 * a - 0.0638541728 * b
        val s_ = l - 0.0894841775 * a - 1.2914855480 * b
        val l3 = l_ * l_ * l_
        val m3 = m_ * m_ * m_
        val s3 = s_ * s_ * s_
        val r = +4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3
        val g = -1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3
        val bl = -0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3
        return r in -0.0005..1.0005 && g in -0.0005..1.0005 && bl in -0.0005..1.0005
    }

    /** Binary-search chroma gamut map preserving OKLCH lightness and hue exactly. */
    private fun oklchToArgbGamutMapped(lightness: Float, chroma: Float, hueDegrees: Float): Long {
        val l = lightness.coerceIn(0f, 1f).toDouble()
        val maxC = chroma.coerceAtLeast(0f).toDouble()
        val hRad = normalizedHue(hueDegrees.toDouble()).toDouble() * (Math.PI / 180.0)
        val cosH = Math.cos(hRad)
        val sinH = Math.sin(hRad)
        var c = maxC
        if (c > 0.0 && !oklchFitsSrgb(l, c, cosH, sinH)) {
            var lo = 0.0
            var hi = c
            repeat(10) {
                val mid = (lo + hi) * 0.5
                if (oklchFitsSrgb(l, mid, cosH, sinH)) lo = mid else hi = mid
            }
            c = lo
        }
        val a = c * cosH
        val b = c * sinH
        val l_ = l + 0.3963377774 * a + 0.2158037573 * b
        val m_ = l - 0.1055613458 * a - 0.0638541728 * b
        val s_ = l - 0.0894841775 * a - 1.2914855480 * b
        val l3 = l_ * l_ * l_
        val m3 = m_ * m_ * m_
        val s3 = s_ * s_ * s_
        val r = (linearToSrgbUnit(+4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3) * 255.0)
            .let { Math.round(it).toInt().coerceIn(0, 255) }
        val g = (linearToSrgbUnit(-1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3) * 255.0)
            .let { Math.round(it).toInt().coerceIn(0, 255) }
        val bl = (linearToSrgbUnit(-0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3) * 255.0)
            .let { Math.round(it).toInt().coerceIn(0, 255) }
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or bl.toLong()
    }

    /**
     * Rich OKLCH cover background gradient derived from already-extracted hue families
     * (population × chroma), avoiding pale average-RGB wash and muddy olive/skin zones.
     * Keeps >= ~7:1 contrast with black ink in light mode and white ink in dark mode.
     */
    fun computeCoverBackgroundGradientArgb(
        families: List<CapsuleHueFamily>?,
        fallbackPalette: Triple<Long, Long, Long>?,
        isDark: Boolean,
        richness: Float = 1.0f,
    ): Triple<Long, Long, Long> {
        val sourceFamilies = if (!families.isNullOrEmpty()) {
            families
        } else if (fallbackPalette != null) {
            listOf(
                CapsuleHueFamily(fallbackPalette.first, 0.50f),
                CapsuleHueFamily(fallbackPalette.second, 0.30f),
                CapsuleHueFamily(fallbackPalette.third, 0.20f),
            )
        } else {
            emptyList()
        }

        val parsed = sourceFamilies
            .asSequence()
            .filter { it.weight.isFinite() && it.weight > 0f }
            .map { WeightedOklchFamily(argbToOklch(it.representativeArgb), it.weight) }
            .toList()

        if (parsed.isEmpty()) {
            return if (isDark) {
                Triple(0xFF222226L, 0xFF19191DL, 0xFF111114L)
            } else {
                Triple(0xFFDDDAD6L, 0xFFCFCBC7L, 0xFFE4E1DDL)
            }
        }

        var weightSum = 0f
        var weightedL = 0f
        var maxChroma = 0f
        var darkWeight = 0f
        for (item in parsed) {
            weightSum += item.weight
            weightedL += item.oklch.lightness * item.weight
            if (item.oklch.chroma > maxChroma) maxChroma = item.oklch.chroma
            if (item.oklch.lightness < 0.25f) darkWeight += item.weight
        }
        val meanL = if (weightSum > 0f) weightedL / weightSum else 0.45f
        val darkShare = if (weightSum > 0f) (darkWeight / weightSum).coerceIn(0f, 1f) else 0f
        val chromatic = parsed.filter {
            it.oklch.chroma >= OKLCH_ACHROMATIC_CHROMA &&
                it.oklch.lightness > 0.06f &&
                it.oklch.lightness < 0.97f
        }

        if (chromatic.isEmpty() || maxChroma < 0.045f) {
            return if (isDark) {
                Triple(0xFF222226L, 0xFF19191DL, 0xFF111114L)
            } else {
                Triple(0xFFDDDAD6L, 0xFFCFCBC7L, 0xFFE4E1DDL)
            }
        }

        val totalChromaticWeight = chromatic.fold(0f) { acc, item -> acc + item.weight }
        val nonSkinWeight = chromatic.fold(0f) { acc, item ->
            acc + if (!isSkinLike(item.oklch)) item.weight else 0f
        }
        val hasMeaningfulNonSkin = nonSkinWeight >= totalChromaticWeight * 0.22f

        fun bgScore(item: WeightedOklchFamily): Float {
            val c = item.oklch.chroma.coerceAtLeast(0f)
            var s = item.weight * (0.070f + c * 0.65f)
            if (isSkinLike(item.oklch) && hasMeaningfulNonSkin) s *= 0.38f
            val isMuddyLowC = item.oklch.hueDegrees in OKLCH_MUDDY_MIN..OKLCH_MUDDY_MAX &&
                item.oklch.chroma < 0.10f
            if (isMuddyLowC) s *= 0.60f
            return s
        }

        val ranked = chromatic.sortedByDescending { bgScore(it) }
        val primary = ranked[0]
        val primaryHue = primary.oklch.hueDegrees
        val secondary = ranked.drop(1).firstOrNull {
            hueDistanceDegrees(it.oklch.hueDegrees, primaryHue) >= 12f &&
                (!hasMeaningfulNonSkin || !isSkinLike(it.oklch))
        }
        // Preserve compact warm lamp/wood accents on dark blue covers without leaking skin on bright photos.
        val warmDarkAccent = if (isBlueHue(primaryHue) && meanL < 0.44f) {
            ranked.drop(1).firstOrNull {
                isWarmHue(it.oklch.hueDegrees) &&
                    it.oklch.chroma >= 0.065f &&
                    it.weight >= primary.weight * 0.06f
            }
        } else {
            null
        }
        // Generalize dark secondary accents beyond blue primaries (e.g. deep green + vivid red)
        // while suppressing muted skin-like families on portraits.
        val secondaryDarkAccent = if (warmDarkAccent == null && meanL < 0.44f) {
            ranked.drop(1).firstOrNull {
                hueDistanceDegrees(it.oklch.hueDegrees, primaryHue) >= 28f &&
                    it.oklch.chroma >= 0.085f &&
                    it.weight >= primary.weight * 0.08f &&
                    (!hasMeaningfulNonSkin || !isSkinLike(it.oklch) || it.oklch.chroma >= 0.145f)
            }
        } else {
            null
        }
        val secondaryAccentShare = if (secondaryDarkAccent != null && totalChromaticWeight > 0f) {
            (secondaryDarkAccent.weight / totalChromaticWeight).coerceIn(0f, 0.45f)
        } else {
            0f
        }
        val secondaryAccentStrength = if (secondaryDarkAccent != null) {
            smoothstep(((secondaryAccentShare - 0.05f) / 0.28f).coerceIn(0f, 1f))
        } else {
            0f
        }
        val isWarm = primaryHue in 10f..85f
        val isRedHue = primaryHue <= 42f || primaryHue >= 345f
        val midHue = if (secondary != null) {
            val delta = signedHueDelta(primaryHue, secondary.oklch.hueDegrees)
            if (kotlin.math.abs(delta) > 65f) {
                // Avoid dragging complementary pairs (e.g. green + red) through muddy yellow/olive.
                val plus = normalizedHue(primaryHue.toDouble() + if (isWarm) 12.0 else 16.0)
                val minus = normalizedHue(primaryHue.toDouble() - if (isWarm) 12.0 else 16.0)
                if (distanceToBand(plus, OKLCH_MUDDY_MIN, OKLCH_MUDDY_MAX) >=
                    distanceToBand(minus, OKLCH_MUDDY_MIN, OKLCH_MUDDY_MAX)
                ) plus else minus
            } else {
                val clampedDelta = delta.coerceIn(-42f, 42f)
                normalizedHue(primaryHue.toDouble() + clampedDelta.toDouble() * 0.5)
            }
        } else {
            // Keep deep reds from drifting negative into magenta-pink on single-hue covers.
            val spreadDeg = if (isRedHue) 8.0 else if (isWarm) 16.0 else 20.0
            val plus = normalizedHue(primaryHue.toDouble() + spreadDeg)
            val minus = normalizedHue(primaryHue.toDouble() - spreadDeg)
            if (distanceToBand(plus, OKLCH_MUDDY_MIN, OKLCH_MUDDY_MAX) >=
                distanceToBand(minus, OKLCH_MUDDY_MIN, OKLCH_MUDDY_MAX)
            ) plus else minus
        }
        val bottomHue = if (warmDarkAccent != null) {
            warmDarkAccent.oklch.hueDegrees
        } else if (secondaryDarkAccent != null) {
            secondaryDarkAccent.oklch.hueDegrees
        } else if (secondary != null) {
            lerpHueDegrees(primaryHue, midHue, 0.35f)
        } else {
            val shift = if (isRedHue) -6.0 else if (isWarm) -10.0 else -14.0
            normalizedHue(primaryHue.toDouble() + shift)
        }

        val rich = richness.coerceIn(0.5f, 1.5f)
        val richNorm = ((rich - 0.5f) / 1.0f).coerceIn(0f, 1f)
        val coverBrightT = ((meanL - 0.25f) / 0.50f).coerceIn(0f, 1f)
        val coverDepthT = ((1f - meanL) * 0.65f + darkShare * 0.35f).coerceIn(0f, 1f)
        val chromaT = smoothstep((primary.oklch.chroma - OKLCH_ACHROMATIC_CHROMA) / 0.15f)
        val coverRichT = smoothstep(((primary.oklch.chroma * 0.72f + maxChroma * 0.28f) - OKLCH_ACHROMATIC_CHROMA) / 0.17f)
        val richDepthMix = (smoothstep((coverRichT * rich - 0.32f) / 0.68f) * if (isRedHue) 1f else 0.78f).coerceIn(0f, 1f)

        return if (isDark) {
            val topL = (lerpFloat(0.22f, 0.41f, coverBrightT) * lerpFloat(1.06f, 0.90f, richNorm * coverRichT)).coerceIn(0.16f, 0.46f)
            val midL = (lerpFloat(0.18f, 0.34f, coverBrightT) * lerpFloat(1.06f, 0.88f, richNorm * coverRichT)).coerceIn(0.13f, 0.40f)
            val botL = (lerpFloat(0.13f, 0.27f, coverBrightT) * lerpFloat(1.05f, 0.86f, richNorm * coverRichT)).coerceIn(0.10f, 0.32f)
            val topC = (lerpFloat(0.064f, 0.225f, coverRichT) * rich).coerceIn(0.020f, 0.300f)
            val midC = (lerpFloat(0.058f, 0.205f, coverRichT) * rich).coerceIn(0.018f, 0.280f)
            val botC = if (warmDarkAccent != null) {
                (warmDarkAccent.oklch.chroma.coerceIn(0.052f, 0.095f) * rich).coerceIn(0.020f, 0.145f)
            } else if (secondaryDarkAccent != null) {
                (lerpFloat(0.052f, secondaryDarkAccent.oklch.chroma.coerceIn(0.068f, 0.155f), secondaryAccentStrength) * rich).coerceIn(0.020f, 0.220f)
            } else {
                (lerpFloat(0.050f, 0.155f, chromaT) * rich).coerceIn(0.018f, 0.230f)
            }
            Triple(
                oklchToArgbGamutMapped(topL, topC, primaryHue),
                oklchToArgbGamutMapped(midL, midC, midHue),
                oklchToArgbGamutMapped(botL, botC, bottomHue),
            )
        } else {
            val topC = (lerpFloat(0.062f, 0.225f, coverRichT) * rich).coerceIn(0.015f, 0.300f)
            val midC = (lerpFloat(0.056f, 0.210f, coverRichT) * rich).coerceIn(0.015f, 0.280f)
            val botC = if (warmDarkAccent != null) {
                (warmDarkAccent.oklch.chroma.coerceIn(0.055f, 0.095f) * rich).coerceIn(0.015f, 0.145f)
            } else if (secondaryDarkAccent != null) {
                (lerpFloat(0.055f, secondaryDarkAccent.oklch.chroma.coerceIn(0.072f, 0.155f), secondaryAccentStrength) * rich).coerceIn(0.015f, 0.220f)
            } else {
                (lerpFloat(0.050f, 0.165f, chromaT) * rich).coerceIn(0.015f, 0.240f)
            }
            val baseTopL = ensureLightBgContrast(lerpFloat(0.52f, 0.74f, coverBrightT), topC, primaryHue)
            val baseMidL = ensureLightBgContrast(lerpFloat(0.62f, 0.78f, coverBrightT), midC, midHue)
            val baseBotL = ensureLightBgContrast(lerpFloat(0.66f, 0.83f, coverBrightT), botC, bottomHue)
            // Keep saturated/deep covers near their vivid OKLCH lightness cusp instead of bleaching to pink.
            val deepTopTarget = lerpFloat(0.58f, 0.49f, coverDepthT) * lerpFloat(1.06f, 0.90f, richNorm)
            val deepMidTarget = lerpFloat(0.54f, 0.45f, coverDepthT) * lerpFloat(1.06f, 0.89f, richNorm)
            val deepBotTarget = lerpFloat(0.50f, 0.41f, coverDepthT) * lerpFloat(1.06f, 0.88f, richNorm)
            val topL = lerpFloat(baseTopL, deepTopTarget.coerceIn(0.44f, 0.66f), richDepthMix)
            val midL = lerpFloat(baseMidL, deepMidTarget.coerceIn(0.40f, 0.64f), richDepthMix)
            val botL = lerpFloat(baseBotL, deepBotTarget.coerceIn(0.36f, 0.62f), richDepthMix)
            Triple(
                oklchToArgbGamutMapped(topL, topC, primaryHue),
                oklchToArgbGamutMapped(midL, midC, midHue),
                oklchToArgbGamutMapped(botL, botC, bottomHue),
            )
        }
    }

++ b/app/src/main/kotlin/com/spike/glass/app/ui/ChromeAndSettingsOverlays.kt
    /**
     * OKLCH-based harmony v2 for the inner Now Playing capsule.
     * - Population-weighted hue families (never single-pixel max-HSL or average RGB).
     * - Explicit anti-blue-bias rule: when the top family is blue (OKLCH 215..280, ~HSL 190..260)
     *   and a secondary family has weight >= 55% of top while warmer / farther from blue,
     *   prefer the secondary family.
     * - Warm covers stay warm: skin-tone penalty only applies when skin-like LOW chroma
     *   (OKLCH H 35..72, C < 0.095) AND another non-skin family has weight > 40% of top.
     * - Analogous separation (25..45 deg from background dominant hue; target 34 deg when too close)
     *   moving toward the second family if within 60 deg, else away from muddy/skin bands.
     *   Never breaks ties toward 194 blue.
     * - Tight OKLCH lightness/chroma material clamps with ink contrast guard.
     */
    fun computeCapsuleHarmonyHslV2(
        families: List<CapsuleHueFamily>,
        backgroundDominantArgb: Long?,
        isDark: Boolean,
    ): HslComponents {
        val rawChromatic = families
            .asSequence()
            .filter { it.weight.isFinite() && it.weight > 0f }
            .map { WeightedOklchFamily(argbToOklch(it.representativeArgb), it.weight) }
            .filter {
                it.oklch.chroma >= OKLCH_ACHROMATIC_CHROMA &&
                    it.oklch.lightness > 0.08f &&
                    it.oklch.lightness < 0.96f
            }
            .toList()

        if (rawChromatic.isEmpty()) {
            return capsuleAchromaticFallbackHsl(isDark)
        }

        val totalChromaticWeight = rawChromatic.fold(0f) { acc, item -> acc + item.weight }
        val nonSkinWeight = rawChromatic.fold(0f) { acc, item ->
            acc + if (!isSkinLike(item.oklch)) item.weight else 0f
        }
        val hasMeaningfulNonSkin = nonSkinWeight >= totalChromaticWeight * 0.22f
        val chromatic = rawChromatic.sortedByDescending {
            val base = it.weight * (0.50f + (it.oklch.chroma / 0.16f).coerceIn(0f, 1.3f) * 0.75f)
            if (isSkinLike(it.oklch) && hasMeaningfulNonSkin) base * 0.42f else base
        }

        val top = chromatic[0]
        var chosen = top
        if (isBlueHue(top.oklch.hueDegrees)) {
            val warmerAlt = chromatic.drop(1).firstOrNull {
                !isSkinLike(it.oklch) &&
                    it.weight >= top.weight * 0.55f &&
                    isFartherFromBlueOrWarmer(it.oklch, top.oklch)
            }
            if (warmerAlt != null) {
                chosen = warmerAlt
            }
        }

        if (isSkinLike(chosen.oklch)) {
            val nonSkinAlt = chromatic.firstOrNull {
                it !== chosen && !isSkinLike(it.oklch) && it.weight > chosen.weight * 0.40f
            }
            if (nonSkinAlt != null) {
                chosen = nonSkinAlt
            }
        }

        val secondary = chromatic.firstOrNull { it !== chosen }
        val bgOklch = backgroundDominantArgb?.let { argbToOklch(it) }
        val hasChromaticBg = bgOklch != null &&
            bgOklch.chroma >= OKLCH_ACHROMATIC_CHROMA &&
            bgOklch.lightness in 0.08f..0.94f

        var targetHue = chosen.oklch.hueDegrees
        if (hasChromaticBg) {
            val bgHue = bgOklch!!.hueDegrees
            val distFromBg = hueDistanceDegrees(targetHue, bgHue)
            if (distFromBg < 25f) {
                val secNear = secondary != null &&
                    hueDistanceDegrees(secondary.oklch.hueDegrees, bgHue) <= 60f
                val dir = if (secNear) {
                    if (signedHueDelta(bgHue, secondary!!.oklch.hueDegrees) >= 0f) 1f else -1f
                } else {
                    val plusH = normalizedHue(bgHue.toDouble() + 36.0)
                    val minusH = normalizedHue(bgHue.toDouble() - 36.0)
                    val plusClear = min(
                        distanceToBand(plusH, OKLCH_MUDDY_MIN, OKLCH_MUDDY_MAX),
                        distanceToBand(plusH, OKLCH_SKIN_MIN, OKLCH_SKIN_MAX),
                    )
                    val minusClear = min(
                        distanceToBand(minusH, OKLCH_MUDDY_MIN, OKLCH_MUDDY_MAX),
                        distanceToBand(minusH, OKLCH_SKIN_MIN, OKLCH_SKIN_MAX),
                    )
                    when {
                        plusClear > minusClear + 2f -> 1f
                        minusClear > plusClear + 2f -> -1f
                        hueDistanceDegrees(plusH, OKLCH_BLUE_CENTER) >=
                            hueDistanceDegrees(minusH, OKLCH_BLUE_CENTER) -> 1f
                        else -> -1f
                    }
                }
                targetHue = normalizedHue(bgHue.toDouble() + (dir * 36f).toDouble())
            }
        }

        val chromaT = ((chosen.oklch.chroma - OKLCH_ACHROMATIC_CHROMA).coerceIn(0f, 0.22f) / 0.22f)
        var targetChroma = if (isDark) {
            0.115f + chromaT * 0.155f
        } else {
            0.105f + chromaT * 0.145f
        }

        // Adaptive muddy olive/brown avoidance: keep vivid greens/yellows, gently shift low-mid chroma mud.
        if (targetHue in OKLCH_MUDDY_MIN..OKLCH_MUDDY_MAX && chosen.oklch.chroma < 0.14f) {
            targetHue = if (targetHue < 104f) 74f else 136f
            targetChroma *= 0.90f
        }

        val minLight = if (isDark) 0.56f else 0.44f
        val maxLight = if (isDark) 0.70f else 0.58f
        var targetLight = chosen.oklch.lightness.coerceIn(minLight, maxLight)

        // Luminance guard so white ink (dark mode) / black ink (light mode) stays readable.
        if (isDark) {
            var guard = 0
            while (relativeLuminance(oklchToRgbGamutMapped(targetLight, targetChroma, targetHue)) > 0.42f &&
                targetLight > 0.36f && guard < 16
            ) {
                targetLight -= 0.02f
                guard++
            }
        } else {
            var guard = 0
            while (relativeLuminance(oklchToRgbGamutMapped(targetLight, targetChroma, targetHue)) < 0.08f &&
                targetLight < 0.72f && guard < 16
            ) {
                targetLight += 0.02f
                guard++
            }
            guard = 0
            while (relativeLuminance(oklchToRgbGamutMapped(targetLight, targetChroma, targetHue)) > 0.45f &&
                targetLight > 0.30f && guard < 16
            ) {
                targetLight -= 0.02f
                guard++
            }
        }

        val finalRgb = oklchToRgbGamutMapped(targetLight, targetChroma, targetHue)
        val hsl = rgbToHsl(finalRgb.first, finalRgb.second, finalRgb.third)
        return clampHsl(hsl.hueDegrees, hsl.saturation, hsl.lightness)
    }

    fun argbToOklch(argb: Long): OklchComponents {
        val bits = argb.toInt()
        val r = srgbToLinear(((bits shr 16) and 0xFF) / 255f).toDouble()
        val g = srgbToLinear(((bits shr 8) and 0xFF) / 255f).toDouble()
        val b = srgbToLinear((bits and 0xFF) / 255f).toDouble()

        val l = cbrtSigned(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrtSigned(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrtSigned(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)

        val labL = (0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s).toFloat()
        val labA = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        val labB = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
        val chroma = sqrt(labA * labA + labB * labB).toFloat()
        val hue = normalizedHue(atan2(labB, labA) * (180.0 / PI))
        return OklchComponents(clampUnit(labL), if (chroma.isFinite()) chroma.coerceAtLeast(0f) else 0f, hue)
    }

    private fun oklchToLinearRgb(l: Float, c: Float, hDeg: Float): Triple<Float, Float, Float> {
        val hRad = normalizedHue(hDeg.toDouble()).toDouble() * (PI / 180.0)
        val a = c.toDouble() * cos(hRad)
        val b = c.toDouble() * sin(hRad)

        val l_ = l.toDouble() + 0.3963377774 * a + 0.2158037573 * b
        val m_ = l.toDouble() - 0.1055613458 * a - 0.0638541728 * b
        val s_ = l.toDouble() - 0.0894841775 * a - 1.2914855480 * b

        val l3 = l_ * l_ * l_
        val m3 = m_ * m_ * m_
        val s3 = s_ * s_ * s_

        return Triple(
            (4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3).toFloat(),
            (-1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3).toFloat(),
            (-0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3).toFloat(),
        )
    }

    /** Binary-searches chroma downward to stay inside sRGB gamut without shifting OKLCH hue. */
    private fun oklchToRgbGamutMapped(l: Float, c: Float, hDeg: Float): Triple<Float, Float, Float> {
        val safeL = clampUnit(l)
        val safeC = if (c.isFinite()) c.coerceAtLeast(0f) else 0f
        var lin = oklchToLinearRgb(safeL, safeC, hDeg)
        if (!isInSrgbGamut(lin)) {
            var lo = 0f
            var hi = safeC
            repeat(10) {
                val mid = (lo + hi) * 0.5f
                val probe = oklchToLinearRgb(safeL, mid, hDeg)
                if (isInSrgbGamut(probe)) {
                    lo = mid
                    lin = probe
                } else {
                    hi = mid
                }
            }
        }
        return Triple(linearToSrgb(lin.first), linearToSrgb(lin.second), linearToSrgb(lin.third))
    }

    private fun isInSrgbGamut(rgb: Triple<Float, Float, Float>): Boolean =
        rgb.first in 0f..1f && rgb.second in 0f..1f && rgb.third in 0f..1f

    private fun linearToSrgb(channel: Float): Float {
        val v = channel.coerceIn(0f, 1f)
        return if (v <= 0.0031308f) v * 12.92f else (1.055 * v.toDouble().pow(1.0 / 2.4) - 0.055).toFloat()
    }

    private fun cbrtSigned(v: Double): Double =
        if (v >= 0.0) v.pow(1.0 / 3.0) else -(-v).pow(1.0 / 3.0)

    private fun rgbToHsl(r: Float, g: Float, b: Float): HslComponents {
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) * 0.5f
        if (delta <= 1e-5f) return HslComponents(0f, 0f, clampUnit(l))
        val s = if (l > 0.5f) delta / (2f - maxC - minC) else delta / (maxC + minC)
        val rawHue = when (maxC) {
            r -> ((g - b) / delta) + (if (g < b) 6f else 0f)
            g -> ((b - r) / delta) + 2f
            else -> ((r - g) / delta) + 4f
        } * 60f
        return clampHsl(rawHue, s, l)
    }

    private fun isBlueHue(oklchHue: Float): Boolean =
        oklchHue in OKLCH_BLUE_BAND_MIN..OKLCH_BLUE_BAND_MAX

    private fun isWarmHue(oklchHue: Float): Boolean =
        oklchHue <= 95f || oklchHue >= 330f

    private fun isFartherFromBlueOrWarmer(
        candidate: OklchComponents,
        reference: OklchComponents,
    ): Boolean =
        (isWarmHue(candidate.hueDegrees) && isBlueHue(reference.hueDegrees)) ||
            hueDistanceDegrees(candidate.hueDegrees, OKLCH_BLUE_CENTER) >
            hueDistanceDegrees(reference.hueDegrees, OKLCH_BLUE_CENTER) + 5f

    private fun isSkinLike(oklch: OklchComponents): Boolean =
        oklch.hueDegrees in OKLCH_SKIN_MIN..OKLCH_SKIN_MAX &&
            oklch.chroma < OKLCH_SKIN_LOW_CHROMA_MAX &&
            oklch.lightness in 0.28f..0.86f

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
