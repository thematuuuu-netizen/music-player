package com.spike.glass.design.glass.qwea0

/**
 * QWEA0 (Liquid-Glass-Android) parameter model, mapped to the app.
 *
 * Values and their derivation: `docs/specs/qwea0-mapping.md`. Source checkout
 * `QWEA0/Liquid-Glass-Android`; the panel the user tuned lives on
 * `GlassTextPrototypeView` (`app/.../GlassTextPrototypeView.kt:198-232`).
 *
 * Units: device pixels for lengths (the reference is a 3.0× screen), ratios
 * and multipliers unitless. [atCapsule] produces the resolved pixel values for
 * a given capsule short side, applying QWEA0's own adaptive caps.
 */
object Qwea0Values {

    /** Panel `blur` 60 — QWEA0 `blurRadius`, device px (`:219`). */
    const val BLUR_PX = 60f

    /** Panel `bevel` 0.04 — QWEA0 `bevelFactor`, ratio × short side (`:198`). */
    const val BEVEL_RATIO = 0.04f

    /** Panel `refraction` 0.66 — QWEA0 `refractFactor`, ratio × short side (`:212`). */
    const val REFRACT_RATIO = 0.66f

    /** Panel `dispersion` 0.23 — QWEA0 `dispersion` (`:222`). */
    const val DISPERSION = 0.23f

    /** Panel `specular` 2.49 — QWEA0 `specStrength` (`:224`). */
    const val SPEC = 2.49f

    /** Panel `innerShadow` 2.07 — QWEA0 `innerShadow` (`:228`). */
    const val INNER_SHADOW = 2.07f

    /** Panel `saturationPercent` 167 — QWEA0 `saturation` (`:230`). */
    const val SATURATION = 1.67f

    /** Panel `tintAlphaPercent` 86 — user's chosen tint alpha (`:232`). */
    const val TINT_ALPHA = 0.86f

    /**
     * QWEA0 adaptive caps (`LiquidGlassView.kt:1487-1489`), used verbatim so a
     * small control does not get a panel-sized refraction band:
     * `cap = 0.7 · minDim · min(1, minDim / 110dp)`, and
     * `bevelCap = 0.3 · minDim`.
     */
    private const val REFRACT_CAP_RATIO = 0.7f
    private const val BEVEL_CAP_RATIO = 0.3f
    /**
     * QWEA0's adaptive reference short side, in dp: the size at which the
     * panel's refraction band is used at full strength. Public because it is
     * also the "resolve a token independent of a viewport" argument for the
     * material's non-adaptive terms (blur, tint alpha).
     */
    const val REFERENCE_SHORT_SIDE_DP = 110f

    /** @see REFERENCE_SHORT_SIDE_DP */
    private const val REFERENCE_SHORT_SIDE_PX = REFERENCE_SHORT_SIDE_DP

    /** Resolved values for a capsule whose short side is [shortSidePx] device px. */
    fun atCapsule(shortSidePx: Float): CapsuleMaterial {
        val bevel = minOf(shortSidePx * BEVEL_RATIO, shortSidePx * BEVEL_CAP_RATIO)
            .coerceAtLeast(2f)
        val refractRaw = shortSidePx * REFRACT_RATIO
        val refractCap = REFRACT_CAP_RATIO * shortSidePx *
            minOf(1f, shortSidePx / REFERENCE_SHORT_SIDE_PX)
        return CapsuleMaterial(
            blurPx = BLUR_PX,
            bevelPx = bevel,
            refractPx = minOf(refractRaw, refractCap),
            halfThicknessPx = shortSidePx / 2f,
            dispersion = DISPERSION,
            spec = SPEC,
            innerShadow = INNER_SHADOW,
            saturation = SATURATION,
            tintAlpha = TINT_ALPHA,
        )
    }
}

/**
 * One resolved QWEA0 material state. Plain data so it can be compared and
 * cached; the shader is only rebuilt when a field changes.
 */
data class CapsuleMaterial(
    val blurPx: Float,
    val bevelPx: Float,
    val refractPx: Float,
    /** Half the capsule's short side — the cylinder radius. */
    val halfThicknessPx: Float,
    val dispersion: Float,
    val spec: Float,
    val innerShadow: Float,
    val saturation: Float,
    val tintAlpha: Float,
)
