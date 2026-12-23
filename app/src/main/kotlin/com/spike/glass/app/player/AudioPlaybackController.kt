package com.spike.glass.app.player

import android.content.ComponentName
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.tracing.trace
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executor
import com.spike.glass.app.data.Song
import com.spike.glass.app.data.SyntheticLibrary
import com.spike.glass.design.player.BassEnergyTracker
import com.spike.glass.design.player.FiveBandEqProcessor
import com.spike.glass.design.player.HaloPhaseMotion
import com.spike.glass.design.player.PlaybackRateMath
import com.spike.glass.design.player.PlaybackTimeFormat
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.RepeatMode
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

data class PlaybackSnapshot(
    val song: Song? = null,
    val playbackState: PlaybackUiState = PlaybackUiState.IDLE,
)

/**
 * App-facing state/controller for the service-owned Media3 player and the existing synthetic PCM fallback.
 *
 * - Real device tracks (`song.contentUri != null`): decoded via the service's Media3 `ExoPlayer` with live
 *   `PlaybackParameters(speed, pitch)` and `EqAndBassAudioProcessor` (`FiveBandEqProcessor` +
 *   20–140 Hz `BassEnergyTracker` with `+8%` cap and zero microphone permission).
 * - Synthetic fallback tracks (`song.contentUri == null`): streamed as bounded PCM WAV through the same service-owned
 *   Media3 session, so system media controls remain available; the legacy AudioTrack generator remains a connection fallback.
 * - Zero background audio workers, zero bass analysis, zero timers when paused, stopped, or idle.
 */
@OptIn(UnstableApi::class)
class AudioPlaybackController(
    initialSpeed: Float = 1.0f,
    initialPitch: Float = 1.0f,
    initialEqEnabled: Boolean = false,
    initialEqBandsDb: List<Float> = List(5) { 0f },
    context: Context? = null,
) {
    private val appContext: Context? = context?.applicationContext

    val queue = mutableStateListOf<Song>()
    var currentIndex by mutableIntStateOf(-1)
        private set

    var playbackSnapshot by mutableStateOf(PlaybackSnapshot())
        private set

    val playbackState: PlaybackUiState
        get() = playbackSnapshot.playbackState

    /** Atomic single-source-of-truth snapshot so mini-player & Now Playing never disagree (`§7`). */
    val currentSong: Song?
        get() = playbackSnapshot.song

    var positionMs by mutableLongStateOf(0L)
        private set

    var durationMs by mutableLongStateOf(180_000L)
        private set

    private val repeatModeState = mutableStateOf(RepeatMode.OFF)
    var repeatMode: RepeatMode
        get() = repeatModeState.value
        set(value) {
            repeatModeState.value = value
            mediaController?.repeatMode = value.toMedia3RepeatMode()
        }

    private val shuffleEnabledState = mutableStateOf(false)
    var shuffleEnabled: Boolean
        get() = shuffleEnabledState.value
        set(value) {
            shuffleEnabledState.value = value
            mediaController?.shuffleModeEnabled = value
        }

    var speed by mutableFloatStateOf(PlaybackRateMath.coerceSpeedRatio(initialSpeed))
        private set

    var pitch by mutableFloatStateOf(PlaybackRateMath.coercePitchRatio(initialPitch))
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

    private var haloRateFactor: Float = 0f

    var lastPlaybackError by mutableStateOf<String?>(null)
        private set

    var onPlaybackRequested: (() -> Unit)? = null


    var sleepTimerRemainingMs by mutableLongStateOf(0L)
        private set
    var sleepStopAfterCurrentTrack by mutableStateOf(false)
        private set

    private val eqProcessor = FiveBandEqProcessor(SAMPLE_RATE_HZ).apply {
        enabled = initialEqEnabled
        setGains(initialEqBandsDb)
    }

    private var mediaBassTracker: BassEnergyTracker
        get() = PlaybackSessionService.sharedBassTracker
        set(value) {
            PlaybackSessionService.sharedBassTracker = value
        }
    private val syntheticBassTracker = BassEnergyTracker(SAMPLE_RATE_HZ)

    private val mediaAudioProcessor = EqAndBassAudioProcessor(
        bassTrackerProvider = { mediaBassTracker },
        onTrackerSampleRateChanged = { sr ->
            if (sr > 0) {
                mediaBassTracker = BassEnergyTracker(sr)
            }
        },
    ).apply {
        setEqualizer(initialEqEnabled, initialEqBandsDb)
    }

    private var mediaController: MediaController? = null
    private var mediaControllerFuture: ListenableFuture<MediaController>? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    init {
        context?.let(::connectToPlaybackService)
    }

    @Volatile
    private var audioWorkerRunning = false
    private var audioWorkerThread: Thread? = null

    fun playQueue(songs: List<Song>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        // Trace label only (round-2 attribution): brackets queue replacement + selection.
        trace("click.setQueue") {
            queue.clear()
            queue.addAll(songs)
            val idx = startIndex.coerceIn(0, songs.lastIndex)
            selectIndexAndPlay(idx)
        }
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
            playbackSnapshot = PlaybackSnapshot(queue.getOrNull(currentIndex), playbackState)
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
        playbackSnapshot = PlaybackSnapshot(queue.getOrNull(currentIndex), playbackState)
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
            playbackSnapshot = playbackSnapshot.copy(playbackState = PlaybackUiState.PAUSED)
            mediaAudioProcessor.setPlaybackActive(false)
            mediaController?.pause()
            stopAudioWorker()
        }
    }

    fun resume() {
        val song = currentSong ?: return
        if (playbackState != PlaybackUiState.PLAYING) {
            playbackSnapshot = PlaybackSnapshot(song = song, playbackState = PlaybackUiState.PLAYING)
            if (hasServiceItem(song)) {
                mediaAudioProcessor.setPlaybackActive(true)
                mediaController?.let { player ->
                    player.playbackParameters = PlaybackParameters(speed, pitch)
                    player.play()
                }
            } else {
                startAudioWorkerIfNeeded()
            }
        }
    }

    fun stopAndClear() {
        stopAudioWorker()
        mediaAudioProcessor.setPlaybackActive(false)
        mediaController?.stop()
        mediaController?.clearMediaItems()
        queue.clear()
        currentIndex = -1
        positionMs = 0L
        playbackSnapshot = PlaybackSnapshot(song = null, playbackState = PlaybackUiState.STOPPED)
        sleepTimerRemainingMs = 0L
        sleepStopAfterCurrentTrack = false
        lastPlaybackError = null
        syntheticBassTracker.reset()
        mediaBassTracker.reset()
        bassEnergyNormalized = 0f
        bassBrightnessMultiplier = 1.3f
    }

    fun seekTo(ms: Long) {
        val clamped = ms.coerceIn(0L, durationMs)
        positionMs = clamped
        if (currentSong?.let(::hasServiceItem) == true) {
            mediaController?.seekTo(clamped)
        }
    }

    fun skipNext(fromAutoAdvance: Boolean = false) {
        if (queue.isEmpty()) return
        if (fromAutoAdvance && sleepStopAfterCurrentTrack) {
            sleepStopAfterCurrentTrack = false
            pause()
            positionMs = 0L
            if (currentSong?.let(::hasServiceItem) == true) mediaController?.seekTo(0L)
            return
        }
        if (fromAutoAdvance && repeatMode == RepeatMode.ONE) {
            positionMs = 0L
            if (currentSong?.let(::hasServiceItem) == true) {
                mediaController?.seekTo(0L)
                mediaController?.play()
            }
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
            seekTo(0L)
            return
        }
        val prevIdx = if (currentIndex - 1 >= 0) currentIndex - 1 else queue.lastIndex
        selectIndexAndPlay(prevIdx)
    }

    fun setAudioSpeed(newSpeed: Float) {
        speed = PlaybackRateMath.coerceSpeedRatio(newSpeed)
        mediaController?.playbackParameters = PlaybackParameters(speed, pitch)
    }

    fun setAudioPitch(newPitch: Float) {
        pitch = PlaybackRateMath.coercePitchRatio(newPitch)
        mediaController?.playbackParameters = PlaybackParameters(speed, pitch)
    }

    fun setEqualizer(enabled: Boolean, bandsDb: List<Float>) {
        eqEnabled = enabled
        eqBandsDb = bandsDb
        eqProcessor.enabled = enabled
        eqProcessor.setGains(bandsDb)
        mediaAudioProcessor.setEqualizer(enabled, bandsDb)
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
     * Advances playback position (or syncs real Media3 ExoPlayer position) & sleep timer ONLY
     * while `playbackState == PLAYING`.
     */
    fun stepClock(dtMs: Long) {
        val song = currentSong ?: return
        if (playbackState != PlaybackUiState.PLAYING) return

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

        val player = mediaController
        if (hasServiceItem(song) && player != null) {
            val dur = player.duration
            if (dur != C.TIME_UNSET && dur > 0L) {
                durationMs = dur
            }
            positionMs = player.currentPosition.coerceIn(0L, durationMs)
        } else {
            val nextPos = positionMs + (clampedDt * speed).toLong()
            if (nextPos >= durationMs) {
                skipNext(fromAutoAdvance = true)
            } else {
                positionMs = nextPos
            }
        }
    }

    /**
     * Advances the one shared Halo phase (`<= 30 fps` caller) and eases its velocity to rest on
     * pause. Track selection never seeds or resets this phase; only playback position changes.
     */
    fun stepHaloFrame(dtSec: Double, uSpeed: Float, rangeMin: Float, rangeMax: Float, reduceMotion: Boolean): Boolean {
        val song = currentSong
        val targetRate = if (song != null && playbackState == PlaybackUiState.PLAYING && !reduceMotion) 1f else 0f
        haloRateFactor = HaloPhaseMotion.approachRate(
            current = haloRateFactor,
            target = targetRate,
            dtSeconds = dtSec,
            reduceMotion = reduceMotion,
        )
        if (haloRateFactor > HaloPhaseMotion.RATE_EPSILON) {
            val span = (rangeMax - rangeMin).coerceAtLeast(1f)
            haloPhase = (haloPhase + HaloPhaseMotion.phaseDelta(dtSec, uSpeed, haloRateFactor)) % span
        }
        val isPlaying = targetRate > 0f
        val tracker = if (song?.let(::hasServiceItem) == true) mediaBassTracker else syntheticBassTracker
        bassBrightnessMultiplier = tracker.stepAnalysisFrame(isPlaying = isPlaying, reduceMotion = reduceMotion)
        bassEnergyNormalized = tracker.smoothedLevel
        return haloRateFactor > HaloPhaseMotion.RATE_EPSILON
    }

    fun stopHaloMotion() {
        haloRateFactor = 0f
    }

    fun release() {
        stopAudioWorker()
        val future = mediaControllerFuture
        mediaControllerFuture = null
        mediaController = null
        if (future != null) {
            runCatching { MediaController.releaseFuture(future) }
        }
    }

    private fun selectIndexAndPlay(index: Int) {
        onPlaybackRequested?.invoke()
        currentIndex = index
        val song = queue[index]
        lastPlaybackError = null
        durationMs = if (song.durationMs > 0L) song.durationMs else PlaybackTimeFormat.parseDurationMs(song.duration)
        positionMs = 0L
        playbackSnapshot = PlaybackSnapshot(song = song, playbackState = PlaybackUiState.PLAYING)
        eqProcessor.resetState()

        if (appContext != null && mediaController != null) {
            stopAudioWorker()
            mediaAudioProcessor.setPlaybackActive(true)
            mediaController?.let(::setServiceQueueAndPlay)
            return
        }

        // Keep the legacy local fallback active only until the service connection is available.
        mediaAudioProcessor.setPlaybackActive(false)
        mediaController?.let { it.stop(); it.clearMediaItems() }
        if (song.contentUri == null) startAudioWorkerIfNeeded()
    }

    private fun restoreQueueFromSession(player: MediaController) {
        if (queue.isNotEmpty() || player.mediaItemCount == 0) return
        for (index in 0 until player.mediaItemCount) {
            val item = player.getMediaItemAt(index)
            val id = item.mediaId.toIntOrNull() ?: continue
            val metadata = item.mediaMetadata
            val duration = metadata.durationMs ?: 0L
            queue.add(
                Song(
                    id = id,
                    title = metadata.title?.toString().orEmpty().ifBlank { "Untitled Track" },
                    artist = metadata.artist?.toString().orEmpty().ifBlank { "Unknown Artist" },
                    album = metadata.albumTitle?.toString().orEmpty().ifBlank { "Single" },
                    duration = PlaybackTimeFormat.formatDurationMs(duration),
                    coverIndex = null,
                    contentUri = item.localConfiguration?.uri?.toString()
                        ?.takeUnless { Uri.parse(it).scheme == SyntheticMediaDataSourceFactory.SYNTHETIC_SCHEME },
                    albumArtUri = metadata.artworkUri?.toString(),
                    isLocal = true,
                    durationMs = duration,
                ),
            )
        }
        if (queue.isNotEmpty()) {
            currentIndex = player.currentMediaItemIndex.coerceIn(0, queue.lastIndex)
            val song = queue[currentIndex]
            positionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                ?: song.durationMs.takeIf { it > 0L }
                ?: durationMs
            playbackSnapshot = PlaybackSnapshot(
                song,
                if (player.playWhenReady) PlaybackUiState.PLAYING else PlaybackUiState.PAUSED,
            )
        }
    }

    private fun connectToPlaybackService(context: Context) {
        PlaybackSessionService.installAudioProcessor(mediaAudioProcessor)
        val token = SessionToken(
            context,
            ComponentName(context, PlaybackSessionService::class.java),
        )
        val connectionHints = Bundle().apply {
            putBoolean(PlaybackSessionService.OWN_CONTROLLER_CONNECTION_HINT_KEY, true)
        }
        val future = MediaController.Builder(context, token)
            .setConnectionHints(connectionHints)
            .buildAsync()
        mediaControllerFuture = future
        future.addListener(
            {
                val connected = try {
                    future.get()
                } catch (error: Exception) {
                    lastPlaybackError = error.cause?.localizedMessage ?: error.localizedMessage
                    currentSong?.takeIf { it.contentUri != null }?.let { song ->
                        playbackSnapshot = PlaybackSnapshot(song, PlaybackUiState.PAUSED)
                    }
                    return@addListener
                }
                if (mediaControllerFuture !== future) {
                    connected.release()
                    return@addListener
                }
                mediaController = connected
                val hasExistingSessionQueue = connected.mediaItemCount > 0
                restoreQueueFromSession(connected)
                if (hasExistingSessionQueue) {
                    repeatModeState.value = when (connected.repeatMode) {
                        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                        else -> RepeatMode.OFF
                    }
                    shuffleEnabledState.value = connected.shuffleModeEnabled
                }
                connected.addListener(object : Player.Listener {
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val id = mediaItem?.mediaId?.toIntOrNull() ?: return
                        val index = queue.indexOfFirst { it.id == id }
                        if (index >= 0) {
                            currentIndex = index
                            val song = queue[index]
                            playbackSnapshot = PlaybackSnapshot(song, playbackState)
                            positionMs = connected.currentPosition.coerceAtLeast(0L)
                            durationMs = connected.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                                ?: song.durationMs.takeIf { it > 0L }
                                ?: durationMs
                        }
                    }

                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_READY) {
                            connected.duration.takeIf { it > 0L && it != C.TIME_UNSET }?.let { durationMs = it }
                        } else if (state == Player.STATE_ENDED && currentSong?.let(::hasServiceItem) == true) {
                            skipNext(fromAutoAdvance = true)
                        }
                    }

                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        val song = currentSong ?: return
                        playbackSnapshot = PlaybackSnapshot(
                            song,
                            if (playWhenReady) PlaybackUiState.PLAYING else PlaybackUiState.PAUSED,
                        )
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        lastPlaybackError = error.localizedMessage ?: "Audio playback error"
                        if (playbackState == PlaybackUiState.PLAYING) pause()
                    }
                })
                connected.playbackParameters = PlaybackParameters(speed, pitch)
                connected.repeatMode = repeatMode.toMedia3RepeatMode()
                connected.shuffleModeEnabled = shuffleEnabled
                if (!hasExistingSessionQueue && currentSong != null) {
                    stopAudioWorker()
                    setServiceQueueAndPlay(connected)
                }
            },
            Executor { runnable -> mainHandler.post(runnable) },
        )
    }

    private fun setServiceQueueAndPlay(player: MediaController) {
        if (queue.isEmpty()) return
        val currentId = currentSong?.id
        val startIndex = queue.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
        val items = queue.map { song ->
            val metadata = MediaMetadata.Builder()
                .setTitle(song.title)
                .setArtist(song.artist)
                .setAlbumTitle(song.album)
                .setDurationMs(song.durationMs.takeIf { it > 0L })
                .apply { song.albumArtUri?.let { setArtworkUri(Uri.parse(it)) } }
                .build()
            MediaItem.Builder()
                .setMediaId(song.id.toString())
                .setUri(song.contentUri?.let { Uri.parse(it) } ?: Uri.parse("${SyntheticMediaDataSourceFactory.SYNTHETIC_SCHEME}://track/${song.id}"))
                .setMediaMetadata(metadata)
                .build()
        }
        player.setMediaItems(items, startIndex, 0L)
        player.playbackParameters = PlaybackParameters(speed, pitch)
        player.repeatMode = repeatMode.toMedia3RepeatMode()
        player.shuffleModeEnabled = shuffleEnabled
        player.prepare()
        player.play()
    }

    private fun hasServiceItem(song: Song): Boolean {
        val player = mediaController ?: return false
        val index = player.currentMediaItemIndex
        return index in 0 until player.mediaItemCount && player.getMediaItemAt(index).mediaId == song.id.toString()
    }

    private fun RepeatMode.toMedia3RepeatMode(): Int = when (this) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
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
                val rootMidi = 45 + (songId.and(0xFF) % 11)
                val bpm = 78.0 + (songId.and(0xFF) % 7) * 6.0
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
                    val thirdFreq = rootFreq * 1.1892
                    val leadFreq = midiToHz(rootMidi + 12 + chordRootOffset + LEAD_INTERVALS[stepIdx]) * curPitch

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
                syntheticBassTracker.pushSamples(floatBuf, blockFrames)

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

        // Hoisted out of the per-sample synthesis loop: allocating this array for every
        // sample (22,050/sec while a synthetic track plays) was pure GC churn.
        private val LEAD_INTERVALS = intArrayOf(0, 3, 7, 10, 12, 10, 7, 3)
    }
}
