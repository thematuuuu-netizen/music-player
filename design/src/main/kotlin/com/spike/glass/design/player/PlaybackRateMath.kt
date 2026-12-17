package com.spike.glass.design.player

import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** Shared bounds and semitone mapping for independent playback speed and pitch controls. */
object PlaybackRateMath {
    const val MIN_RATIO = 0.5f
    const val MAX_RATIO = 2f
    private const val SEMITONES_PER_OCTAVE = 12
    private const val LN_2 = 0.6931471805599453

    /** Invalid persisted values safely return to neutral instead of propagating NaN to the player. */
    fun coerceRatio(ratio: Float): Float =
        if (ratio.isFinite()) ratio.coerceIn(MIN_RATIO, MAX_RATIO) else 1f

    /** Maps the pitch multiplier to the nearest equal-tempered semitone in the supported range. */
    fun semitonesFromRatio(ratio: Float): Int {
        val safeRatio = coerceRatio(ratio).toDouble()
        return (SEMITONES_PER_OCTAVE * ln(safeRatio) / LN_2)
            .roundToInt()
            .coerceIn(-SEMITONES_PER_OCTAVE, SEMITONES_PER_OCTAVE)
    }

    /** Converts a signed semitone offset to the independent pitch multiplier used by Media3. */
    fun ratioForSemitones(semitones: Int): Float =
        2.0.pow(semitones.coerceIn(-SEMITONES_PER_OCTAVE, SEMITONES_PER_OCTAVE) / 12.0).toFloat()

    /** Steps in musical semitones and quantizes any legacy non-semitone value on first edit. */
    fun stepPitchBySemitone(ratio: Float, direction: Int): Float =
        ratioForSemitones(semitonesFromRatio(ratio) + direction.coerceIn(-1, 1))

    fun formatSemitones(ratio: Float): String {
        val semitones = semitonesFromRatio(ratio)
        return when {
            semitones > 0 -> "+$semitones st"
            semitones < 0 -> "$semitones st"
            else -> "0 st"
        }
    }
}
