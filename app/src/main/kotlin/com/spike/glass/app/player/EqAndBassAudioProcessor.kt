package com.spike.glass.app.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.spike.glass.design.player.BassEnergyTracker
import com.spike.glass.design.player.FiveBandEqProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Media3 `BaseAudioProcessor` routing decoded 16-bit PCM frames from local files through per-channel
 * `FiveBandEqProcessor` (`60Hz..14kHz`) and mono-downmixed `BassEnergyTracker` (`20–140 Hz`) before
 * Media3's `SonicAudioProcessor` (`speed` / `pitch`). Zero per-block allocations after `onConfigure`.
 */
@OptIn(UnstableApi::class)
class EqAndBassAudioProcessor(
    private val bassTrackerProvider: () -> BassEnergyTracker,
    private val onTrackerSampleRateChanged: (Int) -> Unit,
) : BaseAudioProcessor() {

    @Volatile
    private var eqEnabled: Boolean = false

    @Volatile
    private var eqBandsDb: FloatArray = FloatArray(5)

    @Volatile
    private var activePlayback: Boolean = false

    private var channelProcessors: Array<FiveBandEqProcessor> = emptyArray()
    private var channelScratch: Array<FloatArray> = emptyArray()
    private var monoScratch: FloatArray = FloatArray(0)

    fun setEqualizer(enabled: Boolean, bandsDb: List<Float>) {
        eqEnabled = enabled
        val arr = FloatArray(5) { idx -> (bandsDb.getOrElse(idx) { 0f }).coerceIn(-12f, 12f) }
        eqBandsDb = arr
        for (proc in channelProcessors) {
            proc.enabled = enabled
            proc.setGains(arr)
        }
    }

    fun setPlaybackActive(playing: Boolean) {
        activePlayback = playing
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.sampleRate <= 0 ||
            inputAudioFormat.channelCount <= 0
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val ch = inputAudioFormat.channelCount
        val sr = inputAudioFormat.sampleRate
        onTrackerSampleRateChanged(sr)
        channelProcessors = Array(ch) {
            FiveBandEqProcessor(sr).apply {
                enabled = eqEnabled
                setGains(eqBandsDb)
            }
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val bytesPerFrame = inputAudioFormat.bytesPerFrame.coerceAtLeast(2 * channels)
        val frameCount = remaining / bytesPerFrame
        if (frameCount <= 0) return

        ensureScratchCapacity(channels, frameCount)
        val out = replaceOutputBuffer(frameCount * bytesPerFrame)
        val inRo = inputBuffer.asReadOnlyBuffer().order(ByteOrder.nativeOrder())

        for (f in 0 until frameCount) {
            var monoSum = 0f
            for (c in 0 until channels) {
                val sample = inRo.short / 32768f
                channelScratch[c][f] = sample
                monoSum += sample
            }
            monoScratch[f] = monoSum / channels
        }
        inputBuffer.position(inputBuffer.position() + frameCount * bytesPerFrame)

        if (eqEnabled) {
            for (c in 0 until channels) {
                channelProcessors[c].enabled = true
                channelProcessors[c].processBlock(channelScratch[c], frameCount)
            }
        }

        if (activePlayback) {
            bassTrackerProvider().pushSamples(monoScratch, frameCount)
        }

        val scaleOut = 32767f
        for (f in 0 until frameCount) {
            for (c in 0 until channels) {
                val pcm = (channelScratch[c][f] * scaleOut).toInt().coerceIn(-32767, 32767).toShort()
                out.putShort(pcm)
            }
        }
        out.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        for (proc in channelProcessors) {
            proc.resetState()
        }
    }

    override fun onReset() {
        channelProcessors = emptyArray()
        channelScratch = emptyArray()
        monoScratch = FloatArray(0)
    }

    private fun ensureScratchCapacity(channels: Int, frames: Int) {
        if (channelScratch.size != channels || (channelScratch.isNotEmpty() && channelScratch[0].size < frames)) {
            val alloc = maxOf(frames, 1024)
            channelScratch = Array(channels) { FloatArray(alloc) }
            monoScratch = FloatArray(alloc)
        }
    }
}
