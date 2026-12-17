package com.spike.glass.design.player

/**
 * Pause-gradient colour math (`KNOWN-BUGS.md` §23 B / redo prompt §4): when playback pauses,
 * ONLY the gradient palette colours change — they ease toward dark monochrome (desaturate to
 * luma grey and darken). Cover, text, icons and glass stay untouched; no overlay exists here.
 *
 * Pure ARGB Long math so JVM tests verify it without Android/Compose. `PAUSED_BRIGHTNESS` is a
 * chosen constant: §4 requires "dark black-and-white/monochrome" but states no number — the
 * value is flagged as chosen, not specified.
 */
object PauseColorMath {

    /** Residual brightness (0..1) of a fully paused palette colour (chosen; §4 gives no number). */
    const val PAUSED_BRIGHTNESS = 0.32f

    /** Rec.709 luma of an ARGB colour, 0..1. */
    fun luma(argb: Long): Float {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        return (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
    }

    /**
     * Eases one palette colour toward dark monochrome.
     * `factor` 0 = original colour (playing), 1 = luma grey at [PAUSED_BRIGHTNESS] (paused).
     * Alpha is preserved; finite `factor` is clamped to `[0, 1]`, non-finite input is identity;
     * the mapping is monotonic per channel.
     */
    fun monoDarkenArgb(argb: Long, factor: Float): Long = monoDarkenArgb(argb, factor, PAUSED_BRIGHTNESS)

    fun monoDarkenArgb(argb: Long, factor: Float, pausedBrightness: Float): Long {
        val f = if (factor.isFinite()) factor.coerceIn(0f, 1f) else 0f
        if (f <= 0f) return argb
        val target = luma(argb) * (if (pausedBrightness.isFinite()) pausedBrightness.coerceIn(0f, 1f) else PAUSED_BRIGHTNESS)
        val a = (argb shr 24) and 0xFF
        val r0 = ((argb shr 16) and 0xFF) / 255f
        val g0 = ((argb shr 8) and 0xFF) / 255f
        val b0 = (argb and 0xFF) / 255f
        val r = (r0 + (target - r0) * f).coerceIn(0f, 1f)
        val g = (g0 + (target - g0) * f).coerceIn(0f, 1f)
        val b = (b0 + (target - b0) * f).coerceIn(0f, 1f)
        return (a shl 24) or
            ((r * 255f + 0.5f).toLong() shl 16) or
            ((g * 255f + 0.5f).toLong() shl 8) or
            (b * 255f + 0.5f).toLong()
    }
}
