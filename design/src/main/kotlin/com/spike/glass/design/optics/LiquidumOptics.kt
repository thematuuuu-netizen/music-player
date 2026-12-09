package com.spike.glass.design.optics

import com.spike.glass.design.motion.GlassSpring
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * Glass optical parameters ported from `mohamedalsamrai/liquidum`:
 * - `_GlassOptics` (`lib/src/glass_render.dart:8-149`)
 * - `LensOptics` (`lib/src/lens/lens.dart:30-130`)
 * - `GlassAppearance` (`lib/src/tab_bar/appearance.dart:17-420`)
 */
enum class GlassMaterialStyle {
    REGULAR,
    CLEAR,
}

data class GlassOptics(
    val clear: Boolean,
    val innerDp: Double,
    val innerHeightDp: Double,
    val frostDepthDp: Double,
    val heavySigmaDp: Double,
) {
    companion object {
        const val HEAVY_SIGMA_62_DP: Double = 2.9 // `glass_render.dart:53`
        const val REDUCE_TRANSPARENCY_SIGMA_DP: Double = 20.0 // `tab_bar.dart:2104`
        const val CLEAR_HEAVY_SIGMA_DP: Double = 1.88 // `glass_render.dart:59`
        const val PLATTER_INNER_DP: Double = 49.6 // `backdrop.frag:96`
        const val PLATTER_INNER_HEIGHT_DP: Double = 15.5 // `backdrop.frag:97`
        const val FROST_INSET_PX: Double = 2.0 // `backdrop.frag:98`
        const val PLATTER_RIM_CURVATURE: Double = 0.7 // `backdrop.frag:124`
        const val SHADOW_OFFSET_DP: Double = 8.0 // `backdrop.frag:132`
        const val SHADOW_SIGMA_DP: Double = 16.4 // `backdrop.frag:132`
        const val SHADOW_CENTER_DP: Double = 0.85 // `backdrop.frag:132`
        const val SHADOW_REACH_DP: Double = 39.06 // `backdrop.frag:133`
        const val PRESS_WASH_AMOUNT: Double = 0.8448 // `backdrop.frag:136`
        const val GLASS_TONE: Double = 0.97 // `glass_material.glsl:16`

        private val heavyScaleTable = listOf(
            62.0 to 1.0,
            64.0 to 1.054,
            66.0 to 1.11,
            70.0 to 1.23,
            80.0 to 1.46,
            90.0 to 1.40,
            160.0 to 3.51,
        )

        private fun radiusFactor(h: Double): Double = (h / 2.0 + 4.0) / 21.0 // `glass_render.dart:125`

        private fun heavyScaleAt(h: Double): Double {
            if (h <= 62.0) {
                return max(4.0 / 3.0, radiusFactor(h)) / radiusFactor(62.0)
            }
            if (h >= 160.0) return heavyScaleTable.last().second
            for (i in 1 until heavyScaleTable.size) {
                val (a, fa) = heavyScaleTable[i - 1]
                val (b, fb) = heavyScaleTable[i]
                if (h <= b) return fa + (fb - fa) * (h - a) / (b - a)
            }
            return heavyScaleTable.last().second
        }

        fun forDimensions(
            smallSideDp: Double,
            largeSideDp: Double,
            style: GlassMaterialStyle = GlassMaterialStyle.REGULAR,
            reduceTransparency: Boolean = false,
        ): GlassOptics {
            val isClear = style == GlassMaterialStyle.CLEAR
            val heavy = if (reduceTransparency) {
                REDUCE_TRANSPARENCY_SIGMA_DP
            } else if (isClear) {
                CLEAR_HEAVY_SIGMA_DP
            } else {
                HEAVY_SIGMA_62_DP * heavyScaleAt(largeSideDp)
            }
            return GlassOptics(
                clear = isClear,
                innerDp = if (isClear) min(smallSideDp, 60.0) else min(0.8 * smallSideDp, 60.0),
                innerHeightDp = if (isClear) min(0.36 * smallSideDp, 20.0) else min(0.25 * smallSideDp, 20.0),
                frostDepthDp = max(smallSideDp / 2.0, 1.5),
                heavySigmaDp = heavy,
            )
        }
    }
}

/** `LensOptics` constants ported from `lib/src/lens/lens.dart:30-128` & `shaders/lens_material.glsl:16-57`. */
data class LensOptics(
    val innerDp: Double,
    val innerHeightDp: Double,
    val warpDp: Double,
    val warpHeightDp: Double,
    val aberrationDepthDp: Double,
    val shadowStrength: Double,
    val faceBlack: Double,
    val saturation: Double,
    val topShade: Double,
    val rimStrength: Double,
    val rimShade: Double,
    val dispersionScale: Double,
) {
    companion object {
        const val SHADOW_OFFSET_DP: Double = 7.0 // `lens_material.glsl:49`
        const val SHADOW_SIGMA_DP: Double = 5.49 // `lens_material.glsl:49`
        const val SHADOW_CENTER_DP: Double = 0.05 // `lens_material.glsl:49`
        const val SHADOW_REACH_DP: Double = 9.21 // `lens_material.glsl:50`
        const val RIM_CURVATURE: Double = 0.8 // `lens_material.glsl:45`
        const val LENS_TONE: Double = 0.97 // `lens_material.glsl:38`

        /** Tab bar lens optics (`lens.dart:70-82`, `lens_material.glsl:16-57`). */
        val TAB_BAR = LensOptics(
            innerDp = 17.5,
            innerHeightDp = 7.0,
            warpDp = 9.0,
            warpHeightDp = 36.0,
            aberrationDepthDp = 14.0,
            shadowStrength = 0.1086,
            faceBlack = 0.0,
            saturation = 1.0,
            topShade = 0.06,
            rimStrength = 1.0,
            rimShade = 1.0,
            dispersionScale = 1.0,
        )

        /** Small control lens (`LensOptics.small(38.33)` from `lens.dart:83-120`). */
        fun small(heightDp: Double = 38.33): LensOptics = LensOptics(
            innerDp = heightDp / 2.0,
            innerHeightDp = 0.18 * heightDp,
            warpDp = 9.0,
            warpHeightDp = 36.0,
            aberrationDepthDp = 14.0,
            shadowStrength = 0.1086 * 1.8,
            faceBlack = 0.1,
            saturation = 1.11,
            topShade = 0.0,
            rimStrength = 0.43,
            rimShade = 0.49,
            dispersionScale = heightDp / 70.0,
        )
    }
}

data class GlassAppearanceSnapshot(
    val isDark: Boolean,
    val faceBlack: Float,
    val faceWhite: Float,
    val faceFillAlpha: Float,
    val faceFillGray: Float,
    val platterShadowStrength: Float,
    val platterRimChroma: Float,
    val platterRimLuma: Float,
    val platterRimLift: Float,
    val lensRimChroma: Float,
    val lensRimLuma: Float,
    val lensRimLift: Float,
    val pillChroma: Float,
    val pillLuma: Float,
    val pillLift: Float,
    val symbolLumaWeight: Float,
    val symbolLift: Float,
    val chromaGain: Float,
    val refraction: Float,
)

/**
 * Adaptive glass appearance ported from `mohamedalsamrai/liquidum`
 * (`lib/src/tab_bar/appearance.dart:17-420`).
 */
class GlassAppearance(
    initialDark: Boolean = false,
    heightDp: Double = 62.0,
) {
    private var systemDark: Boolean = initialDark
    private var dark: Boolean = initialDark
    private var luma: Double = if (initialDark) 0.0 else 1.0
    private var sampled: Boolean = false

    var heightDp: Double = heightDp
        set(value) {
            if (value == field) return
            val wasLarge = isLarge
            field = value
            if (isLarge != wasLarge) decide()
            snap()
        }

    val isDark: Boolean get() = dark
    val isLarge: Boolean get() = heightDp > 64.0

    var fixed: Boolean = false
        set(value) {
            if (value == field) return
            field = value
            decide()
            snap()
        }

    var adaptive: Boolean = true
        set(value) {
            if (value == field) return
            field = value
            if (!sampled) {
                dark = systemDark
                snap()
            } else {
                decide()
                aim()
            }
        }

    var contrast: Boolean = false
        set(value) {
            if (value != field) {
                field = value
                snap()
            }
        }

    var reduceTransparency: Boolean = false
        set(value) {
            if (value != field) {
                field = value
                snap()
            }
        }

    private val fixedFace: Boolean get() = fixed || isLarge
    private val steppedLuma: Double get() = round(luma * 32.0) / 32.0 // `appearance.dart:103`
    private val filled: Boolean get() = (contrast || reduceTransparency) && !dark

    val chromaGain: Double
        get() = when {
            reduceTransparency -> 0.9 / 1.1
            contrast -> 0.8 / 1.1
            else -> 1.0
        }

    val refraction: Double get() = if (reduceTransparency) 0.0 else 1.0

    private val glassValues = Array(11) { GlassSpring(0.5, 1.0, tolerance = 1e-4) }
    private val pillValues = Array(3) { GlassSpring(0.24, 1.0, tolerance = 1e-4) }

    init {
        snap()
    }

    fun setSystemDark(isSystemDark: Boolean) {
        if (isSystemDark == systemDark) return
        systemDark = isSystemDark
        if (!sampled) {
            dark = isSystemDark
            snap()
        } else {
            decide()
            aim()
        }
    }

    fun sample(backdropLuma: Double, snapImmediately: Boolean = true) {
        val clamped = backdropLuma.coerceIn(0.0, 1.0)
        if (!sampled && snapImmediately) {
            sampled = true
            luma = clamped
            decide()
            snap()
            return
        }
        sampled = true
        if (clamped == luma) return
        luma = clamped
        decide()
        aim()
    }

    fun tick(dtSeconds: Double): Boolean {
        val dt = dtSeconds.coerceIn(0.0, 0.1)
        var moving = false
        for (s in glassValues) {
            s.step(dt)
            if (!s.isSettled) moving = true
        }
        for (s in pillValues) {
            s.step(dt)
            if (!s.isSettled) moving = true
        }
        return moving
    }

    fun snapshot(): GlassAppearanceSnapshot {
        val sym = if (dark) SYMBOL_DARK else SYMBOL_LIGHT
        return GlassAppearanceSnapshot(
            isDark = dark,
            faceBlack = glassValues[0].value.toFloat(),
            faceWhite = glassValues[1].value.toFloat(),
            faceFillAlpha = glassValues[2].value.toFloat(),
            faceFillGray = glassValues[3].value.toFloat(),
            platterShadowStrength = glassValues[4].value.toFloat(),
            platterRimChroma = glassValues[5].value.toFloat(),
            platterRimLuma = glassValues[6].value.toFloat(),
            platterRimLift = glassValues[7].value.toFloat(),
            lensRimChroma = glassValues[8].value.toFloat(),
            lensRimLuma = glassValues[9].value.toFloat(),
            lensRimLift = glassValues[10].value.toFloat(),
            pillChroma = pillValues[0].value.toFloat(),
            pillLuma = pillValues[1].value.toFloat(),
            pillLift = pillValues[2].value.toFloat(),
            symbolLumaWeight = sym[0].toFloat(),
            symbolLift = sym[1].toFloat(),
            chromaGain = chromaGain.toFloat(),
            refraction = refraction.toFloat(),
        )
    }

    private fun decide() {
        if (!adaptive || fixedFace) {
            dark = systemDark
            return
        }
        val toDark = if (systemDark) TO_DARK_IN_DARK_MODE else TO_DARK
        val toLight = if (systemDark) TO_LIGHT_IN_DARK_MODE else TO_LIGHT
        if (dark && luma > toLight) {
            dark = false
        } else if (!dark && luma < toDark) {
            dark = true
        }
    }

    private fun shadowOpacity(isDark: Boolean): Double {
        val t = (heightDp - 48.0).coerceIn(0.0, 112.0) / 2240.0
        return if (isDark) 0.4 - 3.0 * t else 0.5 - 5.0 * t
    }

    private val shadowVibrancy: Double
        get() = ((heightDp - 64.0) / 96.0).coerceIn(0.0, 1.0)

    private fun shadow(l: Double, isDark: Boolean): Double {
        if (isDark) return shadowOpacity(true) * 0.093
        val fill = if (l > 0.935) 0.05 else 0.3 - 0.224 * (l - 0.385).coerceIn(0.0, 1.0)
        return shadowOpacity(false) * (0.093 + 0.966 * fill)
    }

    private fun glassTargets(): DoubleArray {
        val pRim = if (dark) PLATTER_RIM_DARK else PLATTER_RIM_LIGHT
        val lRim = if (dark) LENS_RIM_DARK else LENS_RIM_LIGHT
        if (fixedFace) {
            val v = if (dark) LARGE_DARK else LARGE_LIGHT
            return doubleArrayOf(
                v[0], v[1], v[2], v[3],
                shadowOpacity(dark) * (0.093 + 0.966 * v[4] + 0.15 * shadowVibrancy),
                pRim[0], pRim[1], pRim[2],
                lRim[0], lRim[1], lRim[2],
            )
        }
        val l = steppedLuma
        val black = if (reduceTransparency && !dark) 0.9 else (1.032 * l - 0.15).coerceIn(0.1, 0.85)
        val white = if (reduceTransparency && !dark) 0.9 else (1.032 * l - 0.15 + 0.6).coerceIn(0.0, if (dark) 0.9 else 1.03)
        val rawFillAlpha = if (dark) (0.25 + 0.367 * l).coerceIn(0.25, 0.5) else (0.75 - 0.517 * l).coerceIn(0.25, 0.6)
        val fillAlpha = if (filled) 1.0 - 0.2 * (1.0 - rawFillAlpha) else rawFillAlpha
        val fillGray = if (dark) 0.0 else 1.0
        val shadowStrength = if (filled) shadowOpacity(false) * (0.093 + 0.966 * 0.12) else shadow(l, dark)
        return doubleArrayOf(
            black, white, fillAlpha, fillGray, shadowStrength,
            pRim[0], pRim[1], pRim[2],
            lRim[0], lRim[1], lRim[2],
        )
    }

    private fun aim() {
        val g = glassTargets()
        for (i in g.indices) glassValues[i].target = g[i]
        val p = if (dark) PILL_DARK else PILL_LIGHT
        for (i in p.indices) pillValues[i].target = p[i]
    }

    private fun snap() {
        val g = glassTargets()
        for (i in g.indices) glassValues[i].snap(g[i])
        val p = if (dark) PILL_DARK else PILL_LIGHT
        for (i in p.indices) pillValues[i].snap(p[i])
    }

    companion object {
        // `lib/src/tab_bar/appearance.dart:50-51,263-282`
        const val TO_DARK: Double = 0.210
        const val TO_LIGHT: Double = 0.492
        const val TO_DARK_IN_DARK_MODE: Double = 0.584
        const val TO_LIGHT_IN_DARK_MODE: Double = 0.867

        private val LARGE_LIGHT = doubleArrayOf(0.5, 1.03, 0.4, 1.0, 0.12)
        private val LARGE_DARK = doubleArrayOf(0.2, 0.6, 0.4, 0.0, 0.0)
        private val PLATTER_RIM_LIGHT = doubleArrayOf(1.5, 0.1, 0.9)
        private val PLATTER_RIM_DARK = doubleArrayOf(3.0, 1.35, 0.15)
        private val LENS_RIM_LIGHT = doubleArrayOf(1.5, 0.4374, 1.125)
        private val LENS_RIM_DARK = doubleArrayOf(1.5, 0.5, 0.75)
        private val PILL_LIGHT = doubleArrayOf(1.2, 1.1294, -0.2)
        private val PILL_DARK = doubleArrayOf(1.116, 0.958, 0.135)
        private val SYMBOL_LIGHT = doubleArrayOf(0.1, 0.0)
        private val SYMBOL_DARK = doubleArrayOf(0.05, 0.95)
    }
}
