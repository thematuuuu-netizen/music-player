package com.spike.glass.app.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.spike.glass.app.data.Song
import com.spike.glass.app.data.SyntheticLibrary

/** Repeat mode of the transport; one value at a time. */
enum class RepeatMode { Off, All, One }

/**
 * The app's single playback source of truth.
 *
 * Keeps the **existing** playback surface alive: the dock's mock
 * play/pause and next/previous behaviour, now shared by the mini-player and
 * Now Playing instead of being private to one composable. No audio engine is
 * added — the app has none, and expanding the engine is out of scope (master
 * prompt: "do not expand the playback engine beyond what exists without
 * reporting first"). [progress] is a mock playhead so the seek bar has
 * something to show; the ticker that advances it lives in the UI and stops
 * when paused.
 */
@Stable
class PlaybackState(initialIndex: Int = 0) {

    private val songs: List<Song> by lazy { SyntheticLibrary.songs }

    var index by mutableStateOf(initialIndex)
        private set

    val song: Song get() = songs[index % songs.size]

    var playing by mutableStateOf(false)
        private set

    var repeat by mutableStateOf(RepeatMode.Off)
        private set

    var shuffle by mutableStateOf(false)
        private set

    /** Whether the *current* track is marked as loved (see [likedIds]). */
    val liked: Boolean get() = song.id in likedIds

    /**
     * Loved tracks, keyed by song id, so a like survives transport moves and
     * the Favorites page has something real to show. In-memory in this build
     * (there is no persistence layer yet — stated, not hidden).
     */
    val likedIds = androidx.compose.runtime.mutableStateListOf<Int>()

    /** Progress within the current song, 0…1 (mock, not audio-backed). */
    val progress = mutableFloatStateOf(0f)

    fun togglePlay() {
        playing = !playing
    }

    fun next() = select((index + 1) % songs.size)

    fun previous() = select((index - 1 + songs.size) % songs.size)

    fun select(newIndex: Int) {
        index = ((newIndex % songs.size) + songs.size) % songs.size
        progress.floatValue = 0f
    }

    fun seekTo(fraction: Float) {
        progress.floatValue = fraction.coerceIn(0f, 1f)
    }

    /** Advances the mock playhead by [seconds] while playing. */
    fun advance(seconds: Float) {
        if (!playing) return
        val length = songLengthSeconds(song)
        if (length <= 0f) return
        val next = progress.floatValue + seconds / length
        if (next < 1f) {
            progress.floatValue = next
            return
        }
        progress.floatValue = 0f
        if (repeat != RepeatMode.One) select((index + 1) % songs.size)
    }

    fun cycleRepeat() {
        repeat = when (repeat) {
            RepeatMode.Off -> RepeatMode.All
            RepeatMode.All -> RepeatMode.One
            RepeatMode.One -> RepeatMode.Off
        }
    }

    fun toggleShuffle() {
        shuffle = !shuffle
    }

    fun toggleLike() {
        val id = song.id
        if (!likedIds.remove(id)) likedIds.add(id)
    }

    companion object {
        /** Fallback mock length when a duration cannot be parsed. */
        private const val DEFAULT_LENGTH_SECONDS = 207f

        /** "3:27" → 207 s; unparsable → the default mock length. */
        fun songLengthSeconds(song: Song): Float {
            val parts = song.duration.split(':')
            if (parts.size != 2) return DEFAULT_LENGTH_SECONDS
            val minutes = parts[0].toIntOrNull() ?: return DEFAULT_LENGTH_SECONDS
            val seconds = parts[1].toIntOrNull() ?: return DEFAULT_LENGTH_SECONDS
            return (minutes * 60 + seconds).toFloat()
        }

        /** "3:27" for a fraction 0…1 of [lengthSeconds]. */
        fun clock(fraction: Float, lengthSeconds: Float): String {
            val total = (lengthSeconds * fraction.coerceIn(0f, 1f)).toInt().coerceAtLeast(0)
            val m = total / 60
            val s = total % 60
            return "$m:${if (s < 10) "0$s" else "$s"}"
        }
    }
}
