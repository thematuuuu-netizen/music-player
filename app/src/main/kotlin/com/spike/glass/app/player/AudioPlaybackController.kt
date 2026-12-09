package com.spike.glass.app.player

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.spike.glass.app.data.Song
import com.spike.glass.app.data.SyntheticLibrary
import com.spike.glass.design.player.BassEnergyTracker
import com.spike.glass.design.player.FiveBandEqProcessor
import com.spike.glass.design.player.PlaybackTimeFormat
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.RepeatMode
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Live synthesized PCM audio + playback transport controller (`§5`).
 *
 * - Advances real playback position cleanly at active `speed` (`0.50x..2.00x`).
 * - Applies live `pitch` multiplier (`0.50x..2.00x`) and `FiveBandEqProcessor` (`60Hz..14kHz`)
 *   directly on rendered audio samples before `AudioTrack.write(...)`.
 * - Feeds `BassEnergyTracker` (20–140 Hz, `0.85` smoothing, `+8%` cap) exclusively from our own
 *   playback stream (no microphone permission).
 * - Spawns audio thread ONLY while playing; zero CPU/audio work when paused or stopped.
 */
class AudioPlaybackController(
    initialSpeed: Float = 1.0f,
    initialPitch: Float = 1.0f,
    initialEqEnabled: Boolean = false,
    initialEqBandsDb: List<Float> = List(5) { 0f },
) {
    val queue = mutableStateListOf<Song>()
    var currentIndex by mutableIntStateOf(-1)
        private set

    var playbackState by mutableStateOf(PlaybackUiState.IDLE)
        private set

    var positionMs by mutableLongStateOf(0L)
        private set

    var durationMs by mutableLongStateOf(180_000L)
        private set

    var repeatMode by mutableStateOf(RepeatMode.OFF)
    var shuffleEnabled by mutableStateOf(false)

    var speed by mutableFloatStateOf(initialSpeed.coerceIn(0.5f, 2.0f))
        private set

    var pitch by mutableFloatStateOf(initialPitch.coerceIn(0.5f, 2.0f))
        private set

    var eqEnabled by mutableStateOf(initialEqEnabled)
        private set

    var eqBandsDb by mutableStateOf(initialEqBandsDb)
        private set

    var bassBrightnessMultiplier by mutableFloatStateOf(1.3f)
        private set

    var bassEnergyNormalized by mutableFloatStateOf(0f)
        private set

    var haloPhase by mutableFloatStateOf(0f)
        private set

    private var haloSongSeededId: Int = -1

    var sleepTimerRemainingMs by mutableLongStateOf(0L)
        private set
    var sleepStopAfterCurrentTrack by mutableStateOf(false)
        private set

    val currentSong: Song?
        get() = queue.getOrNull(currentIndex)

    private val eqProcessor = FiveBandEqProcessor(SAMPLE_RATE_HZ).apply {
        enabled = initialEqEnabled
        setGains(initialEqBandsDb)
    }
    private val bassTracker = BassEnergyTracker(SAMPLE_RATE_HZ)

    @Volatile
    private var audioWorkerRunning = false
    private var audioWorkerThread: Thread? = null

    fun playQueue(songs: List<Song>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        queue.clear()
        queue.addAll(songs)
        val idx = startIndex.coerceIn(0, songs.lastIndex)
        selectIndexAndPlay(idx)
    }

    fun playSong(song: Song, libraryContext: List<Song> = SyntheticLibrary.songs) {
        val existingIdx = queue.indexOfFirst { it.id == song.id }
        if (existingIdx >= 0) {
            selectIndexAndPlay(existingIdx)
        } else {
            val idxInLib = libraryContext.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
            playQueue(libraryContext, idxInLib)
        }
    }

    fun playNext(song: Song) {
        if (queue.isEmpty()) {
            playSong(song)
            return
        }
        val insertAt = (currentIndex + 1).coerceIn(0, queue.size)
        queue.add(insertAt, song)
    }

    fun addToQueue(song: Song) {
        if (queue.isEmpty()) {
            playSong(song)
        } else {
            queue.add(song)
        }
    }

    fun removeFromQueue(index: Int) {
        if (index !in queue.indices) return
        if (index == currentIndex) {
            queue.removeAt(index)
            if (queue.isEmpty()) {
                stopAndClear()
            } else {
                val nextIdx = index.coerceIn(0, queue.lastIndex)
                selectIndexAndPlay(nextIdx)
            }
        } else {
            queue.removeAt(index)
            if (index < currentIndex) {
                currentIndex -= 1
            }
        }
    }

    fun moveQueueItem(from: Int, to: Int) {
        if (from !in queue.indices || to !in queue.indices || from == to) return
        val currentId = currentSong?.id
        val item = queue.removeAt(from)
        queue.add(to, item)
        if (currentId != null) {
            currentIndex = queue.indexOfFirst { it.id == currentId }
        }
    }

    fun togglePlayPause(fallbackLibrary: List<Song> = SyntheticLibrary.songs) {
        when {
            currentSong == null && fallbackLibrary.isNotEmpty() -> playQueue(fallbackLibrary, 0)
            playbackState == PlaybackUiState.PLAYING -> pause()
            currentSong != null -> resume()
        }
    }

    fun pause() {
        if (playbackState == PlaybackUiState.PLAYING) {
            playbackState = PlaybackUiState.PAUSED
            stopAudioWorker()
        }
    }

    fun resume() {
        if (currentSong != null && playbackState != PlaybackUiState.PLAYING) {
            playbackState = PlaybackUiState.PLAYING
            startAudioWorkerIfNeeded()
        }
    }

    fun stopAndClear() {
        stopAudioWorker()
        playbackState = PlaybackUiState.STOPPED
        queue.clear()
        currentIndex = -1
        positionMs = 0L
        sleepTimerRemainingMs = 0L
        sleepStopAfterCurrentTrack = false
        bassTracker.reset()
        bassEnergyNormalized = 0f
        bassBrightnessMultiplier = 1.3f
    }

    fun seekTo(ms: Long) {
        positionMs = ms.coerceIn(0L, durationMs)
    }

    fun skipNext(fromAutoAdvance: Boolean = false) {
        if (queue.isEmpty()) return
        if (fromAutoAdvance && sleepStopAfterCurrentTrack) {
            sleepStopAfterCurrentTrack = false
            pause()
            positionMs = 0L
            return
        }
        if (fromAutoAdvance && repeatMode == RepeatMode.ONE) {
            positionMs = 0L
            return
        }
        val nextIdx = when {
            shuffleEnabled && queue.size > 1 -> {
                var candidate = ((currentIndex * 7 + 3 + (positionMs / 100L).toInt()) % queue.size)
                if (candidate == currentIndex) candidate = (candidate + 1) % queue.size
                candidate
            }
            currentIndex + 1 < queue.size -> currentIndex + 1
            repeatMode == RepeatMode.ALL -> 0
            fromAutoAdvance -> {
                pause()
                positionMs = durationMs
                return
            }
            else -> 0
        }
        selectIndexAndPlay(nextIdx)
    }

    fun skipPrevious() {
        if (queue.isEmpty()) return
        if (positionMs > 3_500L) {
            positionMs = 0L
            return
        }
        val prevIdx = if (currentIndex - 1 >= 0) currentIndex - 1 else queue.lastIndex
        selectIndexAndPlay(prevIdx)
    }

    fun setAudioSpeed(newSpeed: Float) {
        speed = newSpeed.coerceIn(0.5f, 2.0f)
    }

    fun setAudioPitch(newPitch: Float) {
        pitch = newPitch.coerceIn(0.5f, 2.0f)
    }

    fun setEqualizer(enabled: Boolean, bandsDb: List<Float>) {
        eqEnabled = enabled
        eqBandsDb = bandsDb
        eqProcessor.enabled = enabled
        eqProcessor.setGains(bandsDb)
    }

    fun startSleepTimerMinutes(minutes: Int) {
        sleepStopAfterCurrentTrack = false
        sleepTimerRemainingMs = minutes.coerceAtLeast(1) * 60_000L
    }

    fun setSleepEndOfTrack() {
        sleepTimerRemainingMs = 0L
        sleepStopAfterCurrentTrack = true
    }

    fun cancelSleepTimer() {
        sleepTimerRemainingMs = 0L
        sleepStopAfterCurrentTrack = false
    }

    /**
     * Advances playback position & sleep timer by `dtMs` when playing; called by UI frame clock
     * ONLY while `playbackState == PLAYING`.
     */
    fun stepClock(dtMs: Long) {
        if (playbackState != PlaybackUiState.PLAYING || currentSong == null) return

        val clampedDt = dtMs.coerceIn(0L, 250L)
        if (sleepTimerRemainingMs > 0L) {
            val rem = sleepTimerRemainingMs - clampedDt
            if (rem <= 0L) {
                sleepTimerRemainingMs = 0L
                pause()
                return
            }
            sleepTimerRemainingMs = rem
        }

        val nextPos = positionMs + (clampedDt * speed).toLong()
        if (nextPos >= durationMs) {
            skipNext(fromAutoAdvance = true)
        } else {
            positionMs = nextPos
        }
    }

    /**
     * Steps Halo phase (`<= 30 fps` caller) and smoothed 20–140 Hz bass brightness lift (`+8%` cap).
     * Never resets phase when paused/hidden (`KNOWN-BUGS §6`).
     */
    fun stepHaloFrame(dtSec: Double, uSpeed: Float, rangeMin: Float, rangeMax: Float, reduceMotion: Boolean) {
        val active = playbackState == PlaybackUiState.PLAYING && !reduceMotion
        if (active) {
            val span = (rangeMax - rangeMin).coerceAtLeast(1f)
            haloPhase = ((haloPhase + (dtSec * uSpeed * 2.5).toFloat()) % span)
        }
        bassBrightnessMultiplier = bassTracker.stepAnalysisFrame(isPlaying = active, reduceMotion = reduceMotion)
        bassEnergyNormalized = bassTracker.smoothedLevel
    }

    fun release() {
        stopAudioWorker()
    }

    private fun selectIndexAndPlay(index: Int) {
        currentIndex = index
        val song = queue[index]
        if (haloSongSeededId != song.id) {
            haloSongSeededId = song.id
            haloPhase = (song.id * 1.37f) % 20f
        }
        durationMs = PlaybackTimeFormat.parseDurationMs(song.duration)
        positionMs = 0L
        playbackState = PlaybackUiState.PLAYING
        eqProcessor.resetState()
        startAudioWorkerIfNeeded()
    }

    private fun startAudioWorkerIfNeeded() {
        if (audioWorkerRunning) return
        audioWorkerRunning = true
        audioWorkerThread = thread(start = true, isDaemon = true, name = "SpikeAudioSynth") {
            runAudioSynthesisLoop()
        }
    }

    private fun stopAudioWorker() {
        audioWorkerRunning = false
        val t = audioWorkerThread
        audioWorkerThread = null
        if (t != null && t !== Thread.currentThread()) {
            runCatching { t.join(120) }
        }
    }

    private fun runAudioSynthesisLoop() {
        val minBufBytes = runCatching {
            AudioTrack.getMinBufferSize(
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
        }.getOrDefault(2048).coerceAtLeast(2048)

        val audioTrack = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE_HZ)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(minBufBytes * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also { it.play() }
        }.getOrNull()

        val blockFrames = 512
        val floatBuf = FloatArray(blockFrames)
        val pcmBuf = ShortArray(blockFrames)

        var phaseBass = 0.0
        var phasePadA = 0.0
        var phasePadB = 0.0
        var phaseLead = 0.0
        var musicalClockSec = 0.0

        try {
            while (audioWorkerRunning && playbackState == PlaybackUiState.PLAYING) {
                val songId = currentSong?.id ?: 0
                val rootMidi = 45 + (songId % 11) // A2..G#3 root per track
                val bpm = 78.0 + (songId % 7) * 6.0
                val beatPeriodSec = 60.0 / bpm
                val curSpeed = speed.toDouble()
                val curPitch = pitch.toDouble()
                val dtPerSample = curSpeed / SAMPLE_RATE_HZ

                for (i in 0 until blockFrames) {
                    val beatTime = musicalClockSec / beatPeriodSec
                    val barIndex = (beatTime.toInt() / 4) % 4
                    val beatPhase = beatTime - beatTime.toInt()
                    val stepIdx = (beatTime * 2.0).toInt() % 8

                    val chordRootOffset = when (barIndex) {
                        0 -> 0
                        1 -> 5
                        2 -> 7
                        else -> 3
                    }
                    val rootFreq = midiToHz(rootMidi + chordRootOffset) * curPitch
                    val fifthFreq = rootFreq * 1.4983
                    val thirdFreq = rootFreq * 1.1892
                    val leadIntervals = intArrayOf(0, 3, 7, 10, 12, 10, 7, 3)
                    val leadFreq = midiToHz(rootMidi + 12 + chordRootOffset + leadIntervals[stepIdx]) * curPitch

                    // Warm soft kick envelope on beats 0 and 2 so 20-140 Hz BassEnergyTracker detects real kicks
                    val kickActive = (beatTime.toInt() % 2 == 0)
                    val kickEnv = if (kickActive) exp(-beatPhase * 9.5) else exp(-beatPhase * 4.5) * 0.25
                    val kickFreq = (48.0 + 68.0 * exp(-beatPhase * 22.0)) * curPitch

                    phaseBass = (phaseBass + 2.0 * PI * kickFreq / SAMPLE_RATE_HZ) % (2.0 * PI)
                    phasePadA = (phasePadA + 2.0 * PI * rootFreq / SAMPLE_RATE_HZ) % (2.0 * PI)
                    phasePadB = (phasePadB + 2.0 * PI * thirdFreq / SAMPLE_RATE_HZ) % (2.0 * PI)
                    phaseLead = (phaseLead + 2.0 * PI * leadFreq / SAMPLE_RATE_HZ) % (2.0 * PI)

                    val subBass = sin(phaseBass) * kickEnv * 0.42
                    val pad = (sin(phasePadA) * 0.55 + sin(phasePadB) * 0.35 + sin(phasePadA * 1.498) * 0.25) * 0.22
                    val arpEnv = exp(-(beatPhase * 2.0 - (beatPhase * 2.0).toInt()) * 5.0)
                    val lead = sin(phaseLead) * arpEnv * 0.16

                    floatBuf[i] = (subBass + pad + lead).toFloat().coerceIn(-0.92f, 0.92f)
                    musicalClockSec += dtPerSample
                }

                eqProcessor.processBlock(floatBuf, blockFrames)
                bassTracker.pushSamples(floatBuf, blockFrames)

                if (audioTrack != null) {
                    for (i in 0 until blockFrames) {
                        pcmBuf[i] = (floatBuf[i] * 18000f).toInt().coerceIn(-32767, 32767).toShort()
                    }
                    val written = runCatching {
                        audioTrack.write(pcmBuf, 0, blockFrames, AudioTrack.WRITE_BLOCKING)
                    }.getOrDefault(-1)
                    if (written < 0) break
                } else {
                    Thread.sleep(16)
                }
            }
        } finally {
            runCatching {
                audioTrack?.pause()
                audioTrack?.flush()
                audioTrack?.release()
            }
        }
    }

    private fun midiToHz(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

    companion object {
        private const val SAMPLE_RATE_HZ = 22050
    }
}
