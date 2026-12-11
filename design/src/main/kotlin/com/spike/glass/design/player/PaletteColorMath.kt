package com.spike.glass.design.player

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
}
