package com.spike.glass.design.player

import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** Shared bounds and semitone mapping for independent playback speed and pitch controls. */
object PlaybackRateMath {
    const val MIN_SPEED_RATIO = 0.25f
    const val MAX_SPEED_RATIO = 1.75f
    const val MIN_PITCH_RATIO = 0.25f
    const val MAX_PITCH_RATIO = 4f
    const val MIN_RATIO = MIN_PITCH_RATIO
    const val MAX_RATIO = MAX_PITCH_RATIO
    private const val MAX_PITCH_SEMITONES = 24
    private const val LN_2 = 0.6931471805599453

    /** Invalid persisted values safely return to neutral instead of propagating NaN to the player. */
    fun coerceRatio(ratio: Float): Float = coercePitchRatio(ratio)

    fun coerceSpeedRatio(ratio: Float): Float =
        if (ratio.isFinite()) ratio.coerceIn(MIN_SPEED_RATIO, MAX_SPEED_RATIO) else 1f

    fun coercePitchRatio(ratio: Float): Float =
        if (ratio.isFinite()) ratio.coerceIn(MIN_PITCH_RATIO, MAX_PITCH_RATIO) else 1f

    /** Maps the pitch multiplier to the nearest equal-tempered semitone in the supported range. */
    fun semitonesFromRatio(ratio: Float): Int {
        val safeRatio = coercePitchRatio(ratio).toDouble()
        return (12 * ln(safeRatio) / LN_2)
            .roundToInt()
            .coerceIn(-MAX_PITCH_SEMITONES, MAX_PITCH_SEMITONES)
    }

    /** Converts a signed semitone offset to the independent pitch multiplier used by Media3. */
    fun ratioForSemitones(semitones: Int): Float =
        2.0.pow(semitones.coerceIn(-MAX_PITCH_SEMITONES, MAX_PITCH_SEMITONES) / 12.0).toFloat()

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
