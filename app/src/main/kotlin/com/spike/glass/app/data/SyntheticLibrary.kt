package com.spike.glass.app.data

import androidx.compose.runtime.Immutable
import kotlin.random.Random

@Immutable
data class Song(
    val id: Int,
    val title: String,
    val artist: String,
    val duration: String,
    /**
     * Which pool image this song uses. `null` means the song has **no
     * artwork** — the case where the ambient gradient takes the artwork slot
     * (Now Playing and the mini-player) instead of a bitmap.
     */
    val coverIndex: Int?,
) {
    val hasCover: Boolean get() = coverIndex != null
}

@Immutable
data class Artist(val id: Int, val name: String, val coverIndex: Int)

/** داده کاملاً ساختگی و قطعی (seed ثابت) تا هر اجرا یکسان باشد. */
object SyntheticLibrary {
    const val SONG_COUNT = 5000
    const val ARTIST_COUNT = 160

    private val adjectives = listOf(
        "Midnight", "Golden", "Silent", "Electric", "Paper", "Velvet", "Hollow", "Neon",
        "Distant", "Rising", "Faded", "Crystal", "Burning", "Quiet", "Wild", "Lunar",
    )
    private val nouns = listOf(
        "Harbor", "Echo", "Garden", "Signal", "Skyline", "River", "Mirror", "Engine",
        "Thunder", "Letter", "Season", "Orbit", "Window", "Shadow", "Ocean", "Parade",
    )
    private val firstNames = listOf(
        "Nova", "Aster", "Milo", "Iris", "Jules", "Kai", "Lena", "Orion", "Sage", "Tess", "Vera", "Wren",
    )
    private val lastNames = listOf(
        "Reed", "Vale", "Hart", "Lowe", "Frost", "Quinn", "Marsh", "Cole", "Stone", "Blake", "Rowe", "Park",
        "Dune", "Wilde",
    )

    val artists: List<Artist> by lazy {
        List(ARTIST_COUNT) { i ->
            Artist(id = i, name = "${firstNames[i % firstNames.size]} ${lastNames[i / firstNames.size]}", coverIndex = i)
        }
    }

    val songs: List<Song> by lazy {
        val rnd = Random(42)
        val pool = artists
        List(SONG_COUNT) { i ->
            val seconds = 120 + rnd.nextInt(180)
            val s = seconds % 60
            val live = if (i % 7 == 0) " (Live)" else ""
            Song(
                id = i,
                title = "${adjectives[rnd.nextInt(adjectives.size)]} ${nouns[rnd.nextInt(nouns.size)]}$live",
                artist = pool[rnd.nextInt(pool.size)].name,
                duration = "${seconds / 60}:${if (s < 10) "0" else ""}$s",
                // Every 11th song deliberately has no cover.
                coverIndex = if (i % 11 == 0) null else rnd.nextInt(CoverPool.SIZE),
            )
        }
    }
}
