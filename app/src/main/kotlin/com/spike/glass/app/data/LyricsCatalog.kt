package com.spike.glass.app.data

import com.spike.glass.design.player.PlaybackTimeFormat

data class LyricLine(
    val timeMs: Long,
    val text: String,
)

/**
 * Deterministic time-synced lyrics for every track in `SyntheticLibrary`, aligned cleanly with
 * each track's real duration so lyrics scroll and highlight in real time during playback.
 */
object LyricsCatalog {
    fun linesFor(song: Song): List<LyricLine> {
        val totalMs = PlaybackTimeFormat.parseDurationMs(song.duration)
        val words = song.title.split(' ')
        val motifA = words.getOrElse(0) { "Quiet" }.lowercase()
        val motifB = words.getOrElse(1) { "light" }.lowercase()

        val stanzas = listOf(
            "City lines soften beneath ${song.album}",
            "Hold on to the $motifA glow before it fades",
            "${song.artist} hums through the late radio static",
            "Every step keeps time with the slow $motifB",
            "Salt air drifts across the open window pane",
            "Low chords gather where the night road bends",
            "Breathe in the echo between the first and second beat",
            "Shadows trace the glass while we let the signal run",
            "Far harbor lights flicker through the evening rain",
            "Nothing left to hurry when the tide turns calm",
            "Keep the $motifA $motifB spinning till the dawn breaks through",
            "Fading out softly on the last warm chord",
        )
        val count = stanzas.size
        val startOffset = 2_500L
        val usable = (totalMs - 8_000L).coerceAtLeast(count * 4_000L)
        return stanzas.mapIndexed { idx, line ->
            val t = startOffset + (usable * idx) / count
            LyricLine(timeMs = t, text = line)
        }
    }

    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var idx = 0
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs) idx = i else break
        }
        return idx
    }
}
