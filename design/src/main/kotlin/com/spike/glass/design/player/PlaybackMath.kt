package com.spike.glass.design.player

import com.spike.glass.design.physics.MiniPlayerVisibilityPhysics
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.EqPreset
import com.spike.glass.design.tokens.HaloConfig
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Atomic queue + playback state snapshot guaranteeing mini-player & Now Playing never observe an
 * empty/null item mid-transition when replacing a library queue with an album queue (`§7`, `§20`).
 */
data class AtomicQueueSnapshot<T>(
    val queue: List<T> = emptyList(),
    val currentIndex: Int = -1,
    val playbackState: PlaybackUiState = PlaybackUiState.IDLE,
) {
    val currentItem: T? get() = queue.getOrNull(currentIndex)
    val shouldShowMiniPlayer: Boolean
        get() = MiniPlayerVisibilityPhysics.shouldShowMiniPlayer(
            hasLoadedTrack = currentItem != null,
            playbackState = playbackState,
        )

    fun playQueue(items: List<T>, startIndex: Int = 0): AtomicQueueSnapshot<T> {
        if (items.isEmpty()) return this
        val copy = items.toList()
        val idx = startIndex.coerceIn(0, copy.lastIndex)
        return AtomicQueueSnapshot(
            queue = copy,
            currentIndex = idx,
            playbackState = PlaybackUiState.PLAYING,
        )
    }

    fun stop(): AtomicQueueSnapshot<T> = AtomicQueueSnapshot(
        queue = emptyList(),
        currentIndex = -1,
        playbackState = PlaybackUiState.STOPPED,
    )
}

data class UserPlaylist(
    val id: String,
    val name: String,
    val songIds: List<Int>,
)

object PlaylistOperations {
    fun addSong(playlists: List<UserPlaylist>, playlistId: String, songId: Int): List<UserPlaylist> =
        playlists.map { pl ->
            if (pl.id == playlistId && songId !in pl.songIds) pl.copy(songIds = pl.songIds + songId) else pl
        }

    fun removeSongAt(playlists: List<UserPlaylist>, playlistId: String, index: Int): List<UserPlaylist> =
        playlists.map { pl ->
            if (pl.id == playlistId && index in pl.songIds.indices) {
                val mutable = pl.songIds.toMutableList()
                mutable.removeAt(index)
                pl.copy(songIds = mutable)
            } else {
                pl
            }
        }

    fun moveSong(playlists: List<UserPlaylist>, playlistId: String, fromIndex: Int, toIndex: Int): List<UserPlaylist> =
        playlists.map { pl ->
            if (pl.id == playlistId && fromIndex in pl.songIds.indices && toIndex in pl.songIds.indices && fromIndex != toIndex) {
                val mutable = pl.songIds.toMutableList()
                val item = mutable.removeAt(fromIndex)
                mutable.add(toIndex, item)
                pl.copy(songIds = mutable)
            } else {
                pl
            }
        }

    fun rename(playlists: List<UserPlaylist>, playlistId: String, newName: String): List<UserPlaylist> {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return playlists
        return playlists.map { if (it.id == playlistId) it.copy(name = trimmed) else it }
    }
}

object PlaybackTimeFormat {
    fun parseDurationMs(mmss: String): Long {
        val parts = mmss.trim().split(':')
        if (parts.size != 2) return 180_000L
        val mins = parts[0].toLongOrNull() ?: 3L
        val secs = parts[1].toLongOrNull() ?: 0L
        return (mins * 60L + secs).coerceAtLeast(1L) * 1000L
    }

    fun formatDurationMs(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val mins = totalSeconds / 60L
        val secs = totalSeconds % 60L
        return "$mins:${if (secs < 10L) "0" else ""}$secs"
    }
}

/**
 * 5-band biquad peaking EQ (`60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz`) operating in-place on float PCM
 * blocks with zero per-sample allocations.
 */
class FiveBandEqProcessor(private val sampleRateHz: Int = 22050) {
    private val bands = EqPreset.bandFrequenciesHz
    private val b0 = FloatArray(bands.size) { 1f }
    private val b1 = FloatArray(bands.size)
    private val b2 = FloatArray(bands.size)
    private val a1 = FloatArray(bands.size)
    private val a2 = FloatArray(bands.size)
    private val z1 = FloatArray(bands.size)
    private val z2 = FloatArray(bands.size)
    private var gainsDb = FloatArray(bands.size)
    var enabled: Boolean = false

    init {
        setGains(FloatArray(bands.size))
    }

    fun setGains(newGainsDb: List<Float>) {
        val arr = FloatArray(bands.size) { i -> (newGainsDb.getOrNull(i) ?: 0f).coerceIn(-12f, 12f) }
        setGains(arr)
    }

    fun setGains(newGainsDb: FloatArray) {
        for (i in bands.indices) {
            val g = (if (i < newGainsDb.size) newGainsDb[i] else 0f).coerceIn(-12f, 12f)
            gainsDb[i] = g
            val fc = min(bands[i].toDouble(), sampleRateHz * 0.42)
            val a = 10.0.pow(g / 40.0)
            val w0 = 2.0 * PI * fc / sampleRateHz.toDouble()
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * 1.1) // Q = 1.1 smooth musical bandwidth

            val a0 = 1.0 + alpha / a
            b0[i] = ((1.0 + alpha * a) / a0).toFloat()
            b1[i] = ((-2.0 * cosW0) / a0).toFloat()
            b2[i] = ((1.0 - alpha * a) / a0).toFloat()
            a1[i] = ((-2.0 * cosW0) / a0).toFloat()
            a2[i] = ((1.0 - alpha / a) / a0).toFloat()
        }
    }

    fun resetState() {
        z1.fill(0f)
        z2.fill(0f)
    }

    fun processBlock(samples: FloatArray, count: Int) {
        if (!enabled) return
        for (s in 0 until count) {
            var x = samples[s]
            for (b in bands.indices) {
                if (gainsDb[b] == 0f) continue
                val y = b0[b] * x + z1[b]
                z1[b] = b1[b] * x - a1[b] * y + z2[b]
                z2[b] = b2[b] * x - a2[b] * y
                x = y
            }
            samples[s] = x.coerceIn(-0.98f, 0.98f)
        }
    }
}

/**
 * Calibrated 20–140 Hz Goertzel bass magnitude extractor & exponential smoother matching
 * `docs/specs/design-tokens.json` (`fftSize = 4096`, `smoothing = 0.85`, `+8%` cap, `<= 2%`/frame).
 */
class BassEnergyTracker(
    private val sampleRateHz: Int = 22050,
    private val config: HaloConfig = HaloConfig(),
) {
    private val windowSize = 4096
    private val ring = FloatArray(windowSize)
    private var ringWritePos = 0

    // Precomputed Goertzel bin coefficients across [20 Hz .. 140 Hz] at 20 Hz spacing
    private val targetFreqsHz = floatArrayOf(32f, 52f, 75f, 100f, 128f)
    private val coeffs = FloatArray(targetFreqsHz.size) { idx ->
        val k = (targetFreqsHz[idx] * windowSize / sampleRateHz).toDouble()
        (2.0 * cos(2.0 * PI * k / windowSize)).toFloat()
    }

    var smoothedLevel: Float = 0f
        private set

    private var appliedBrightnessMultiplier: Float = config.brightness

    fun pushSamples(samples: FloatArray, count: Int) {
        for (i in 0 until count) {
            ring[ringWritePos] = samples[i]
            ringWritePos = (ringWritePos + 1) % windowSize
        }
    }

    /**
     * Computes instantaneous 20–140 Hz RMS energy, normalizes in dB to `0..1`, applies
     * `level = 0.85 * prev + 0.15 * now`, and returns strictly clamped brightness multiplier
     * capped at `+8%` over `config.brightness` with `<= 2%` frame step.
     */
    fun stepAnalysisFrame(isPlaying: Boolean, reduceMotion: Boolean): Float {
        if (!isPlaying || reduceMotion) {
            // Freeze cleanly toward base brightness without flashing
            val target = config.brightness
            val maxStep = config.brightness * (config.maxFrameBrightnessDeltaPercent / 100f)
            appliedBrightnessMultiplier = moveToward(appliedBrightnessMultiplier, target, maxStep)
            return appliedBrightnessMultiplier
        }

        var maxNormPower = 0.0
        for (b in targetFreqsHz.indices) {
            val c = coeffs[b]
            var q1 = 0f
            var q2 = 0f
            var idx = ringWritePos
            for (n in 0 until windowSize) {
                val x = ring[idx]
                val q0 = c * q1 - q2 + x
                q2 = q1
                q1 = q0
                idx++
                if (idx == windowSize) idx = 0
            }
            val magSq = (q1 * q1 + q2 * q2 - c * q1 * q2).toDouble().coerceAtLeast(0.0)
            val normAmp = sqrt(magSq) / (windowSize * 0.5)
            if (normAmp > maxNormPower) maxNormPower = normAmp
        }

        val db = 20.0 * log10(maxNormPower.coerceAtLeast(1e-5))
        // Normalize [-52 dB .. -8 dB] -> [0..1] so quiet bass barely moves and real kick lifts proportionally
        val rawLevel = ((db + 52.0) / 44.0).toFloat().coerceIn(0f, 1f)
        val alpha = config.bassSmoothing.coerceIn(0f, 0.99f)
        smoothedLevel = (alpha * smoothedLevel + (1f - alpha) * rawLevel).coerceIn(0f, 1f)

        val capRatio = config.bassBrightnessCapPercent / 100f
        val targetBrightness = config.brightness * (1f + capRatio * smoothedLevel)
        val maxStep = config.brightness * (config.maxFrameBrightnessDeltaPercent / 100f)
        appliedBrightnessMultiplier = moveToward(appliedBrightnessMultiplier, targetBrightness, maxStep)
        return appliedBrightnessMultiplier
    }

    fun reset() {
        ring.fill(0f)
        ringWritePos = 0
        smoothedLevel = 0f
        appliedBrightnessMultiplier = config.brightness
    }

    private fun moveToward(current: Float, target: Float, maxDelta: Float): Float {
        val diff = target - current
        return when {
            diff > maxDelta -> current + maxDelta
            diff < -maxDelta -> current - maxDelta
            else -> target
        }
    }
}
