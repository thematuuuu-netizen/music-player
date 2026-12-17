package com.spike.glass.app.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import java.io.IOException
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Routes synthetic fallback URIs through a small PCM WAV stream; real content URIs use Android's normal source. */
@OptIn(UnstableApi::class)
class SyntheticMediaDataSourceFactory(context: Context) : DataSource.Factory {
    private val fallbackFactory = DefaultDataSource.Factory(context.applicationContext)

    override fun createDataSource(): DataSource = RoutedDataSource(fallbackFactory.createDataSource())

    private class RoutedDataSource(private val fallback: DataSource) : DataSource {
        private var active: DataSource? = null
        private val synthetic = SyntheticWavDataSource()

        override fun addTransferListener(transferListener: TransferListener) {
            fallback.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val isSynthetic = dataSpec.uri.scheme == SYNTHETIC_SCHEME
            val source = if (isSynthetic) synthetic else fallback
            active = source
            return source.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

        override fun getUri(): Uri? = active?.uri

        override fun close() {
            active?.close()
            active = null
        }
    }

    private class SyntheticWavDataSource : DataSource {
        private var sourceUri: Uri? = null
        private var cursor = 0L
        private var remaining = 0L
        private var songId = 0
        private var lastFrame = -1L
        private var lastSample = 0.toShort()
        private val header = ByteArray(HEADER_BYTES).apply { writeWavHeader(this) }

        override fun addTransferListener(transferListener: TransferListener) = Unit

        override fun open(dataSpec: DataSpec): Long {
            sourceUri = dataSpec.uri
            songId = dataSpec.uri.lastPathSegment?.toIntOrNull() ?: 0
            cursor = dataSpec.position
            if (cursor !in 0L..TOTAL_BYTES) throw IOException("Synthetic WAV position out of range")
            val available = TOTAL_BYTES - cursor
            remaining = if (dataSpec.length == C.LENGTH_UNSET.toLong()) available else min(dataSpec.length, available)
            lastFrame = -1L
            return remaining
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (remaining <= 0L || cursor >= TOTAL_BYTES) return C.RESULT_END_OF_INPUT
            val count = min(length.toLong(), min(remaining, TOTAL_BYTES - cursor)).toInt()
            var written = 0
            while (written < count) {
                if (cursor < HEADER_BYTES) {
                    buffer[offset + written] = header[cursor.toInt()]
                } else {
                    val pcmOffset = cursor - HEADER_BYTES
                    val frame = pcmOffset / BYTES_PER_SAMPLE
                    if (frame != lastFrame) {
                        lastSample = synthSample(songId, frame)
                        lastFrame = frame
                    }
                    val sampleBits = lastSample.toInt() and 0xFFFF
                    val byteInSample = (pcmOffset % BYTES_PER_SAMPLE).toInt()
                    buffer[offset + written] = if (byteInSample == 0) {
                        (sampleBits and 0xFF).toByte()
                    } else {
                        (sampleBits ushr 8).toByte()
                    }
                }
                cursor++
                remaining--
                written++
            }
            return written
        }

        override fun getUri(): Uri? = sourceUri

        override fun close() {
            sourceUri = null
            remaining = 0L
        }
    }

    companion object {
        const val SYNTHETIC_SCHEME = "synthetic"
        private const val SAMPLE_RATE = 22_050
        private const val CHANNELS = 1
        private const val BITS_PER_SAMPLE = 16
        private const val BYTES_PER_SAMPLE = BITS_PER_SAMPLE / 8
        private const val HEADER_BYTES = 44
        private const val DURATION_MS = 180_000L
        private const val TOTAL_FRAMES = SAMPLE_RATE * DURATION_MS / 1000L
        private const val DATA_BYTES = TOTAL_FRAMES * BYTES_PER_SAMPLE
        private const val TOTAL_BYTES = HEADER_BYTES.toLong() + DATA_BYTES
        private val LEAD_INTERVALS = intArrayOf(0, 3, 7, 10, 12, 10, 7, 3)

        private fun writeWavHeader(out: ByteArray) {
            fun ascii(offset: Int, value: String) = value.forEachIndexed { i, ch -> out[offset + i] = ch.code.toByte() }
            fun u16(offset: Int, value: Int) {
                out[offset] = value.toByte()
                out[offset + 1] = (value ushr 8).toByte()
            }
            fun u32(offset: Int, value: Long) {
                repeat(4) { i -> out[offset + i] = (value ushr (8 * i)).toByte() }
            }
            ascii(0, "RIFF")
            u32(4, TOTAL_BYTES - 8)
            ascii(8, "WAVE")
            ascii(12, "fmt ")
            u32(16, 16)
            u16(20, 1)
            u16(22, CHANNELS)
            u32(24, SAMPLE_RATE.toLong())
            u32(28, SAMPLE_RATE.toLong() * CHANNELS * BYTES_PER_SAMPLE)
            u16(32, CHANNELS * BYTES_PER_SAMPLE)
            u16(34, BITS_PER_SAMPLE)
            ascii(36, "data")
            u32(40, DATA_BYTES)
        }

        private fun synthSample(id: Int, frame: Long): Short {
            val time = frame.toDouble() / SAMPLE_RATE
            val rootMidi = 45 + (id.and(0xFF) % 11)
            val bpm = 78.0 + (id.and(0xFF) % 7) * 6.0
            val beatPeriod = 60.0 / bpm
            val beatTime = time / beatPeriod
            val beatPhase = beatTime - beatTime.toInt()
            val barIndex = (beatTime.toInt() / 4) % 4
            val stepIndex = (beatTime * 2.0).toInt() % 8
            val chordOffset = when (barIndex) {
                0 -> 0
                1 -> 5
                2 -> 7
                else -> 3
            }
            fun midiToHz(midi: Int) = 440.0 * 2.0.pow((midi - 69) / 12.0)
            val root = midiToHz(rootMidi + chordOffset)
            val third = root * 1.1892
            val lead = midiToHz(rootMidi + 12 + chordOffset + LEAD_INTERVALS[stepIndex])
            val kickFrequency = 48.0 + 68.0 * exp(-beatPhase * 22.0)
            val kickEnvelope = if (beatTime.toInt() % 2 == 0) exp(-beatPhase * 9.5) else exp(-beatPhase * 4.5) * 0.25
            val arpEnvelope = exp(-((beatPhase * 2.0) - (beatPhase * 2.0).toInt()) * 5.0)
            val bass = sin(2.0 * PI * kickFrequency * time) * kickEnvelope * 0.42
            val pad = (sin(2.0 * PI * root * time) * 0.55 + sin(2.0 * PI * third * time) * 0.35 + sin(2.0 * PI * root * 1.498 * time) * 0.25) * 0.22
            val melody = sin(2.0 * PI * lead * time) * arpEnvelope * 0.16
            val pcm = ((bass + pad + melody).coerceIn(-0.92, 0.92) * 18_000.0).toInt()
            return pcm.coerceIn(-32767, 32767).toShort()
        }
    }
}
