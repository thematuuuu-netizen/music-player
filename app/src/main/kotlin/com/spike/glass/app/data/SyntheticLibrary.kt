package com.spike.glass.app.data

import androidx.compose.runtime.Immutable
import kotlin.random.Random

@Immutable
data class Song(
    val id: Int,
    val title: String,
    val artist: String,
    val album: String,
    val duration: String,
    /**
     * Which bundled cover (0..6) the song uses, or `null` when the song has
     * **no artwork** — the case where the Halo gradient takes the artwork slot.
     */
    val coverIndex: Int?,
    val contentUri: String? = null,
    val albumArtUri: String? = null,
    val mediaStoreAlbumId: Long? = null,
    val dateAddedSec: Long = 0L,
    val isLocal: Boolean = false,
    val durationMs: Long = 0L,
) {
    val hasCover: Boolean get() = coverIndex != null || albumArtUri != null
}

@Immutable
data class Artist(
    val id: Int,
    val name: String,
    val coverIndex: Int?,
    val albumArtUri: String? = null,
)

/**
 * The library: **exactly 50 songs** across all sections, deterministic from a
 * fixed seed so every run and every screenshot is the same.
 *
 * Covers are assigned to **exactly 7 songs**, one per bundled image, chosen by
 * an explicit index table rather than a modulus so the distribution is obvious
 * and stable. A song's cover and its album's cover always agree, so the album
 * page and its rows cannot disagree.
 */
object SyntheticLibrary {

    /** Exactly 50 songs. Changing this changes the product requirement. */
    const val SONG_COUNT = 50
    const val ARTIST_COUNT = 18
    const val ALBUM_COUNT = 12

    /** Song ids that own a bundled cover (0..6 map to cover-01..07). */
    private val COVERED_SONGS = listOf(3, 9, 16, 22, 30, 38, 45)

    private val adjectives = listOf(
        "Midnight", "Golden", "Silent", "Electric", "Paper", "Velvet", "Hollow", "Neon",
        "Distant", "Rising", "Faded", "Crystal", "Burning", "Quiet", "Wild", "Lunar",
    )
    private val nouns = listOf(
        "Harbor", "Echo", "Garden", "Signal", "Skyline", "River", "Mirror", "Engine",
        "Thunder", "Letter", "Season", "Orbit", "Window", "Shadow", "Ocean", "Parade",
    )
    private val albumNames = listOf(
        "Slow Light", "Northbound", "Paper Weather", "Glass Hours", "Low Tide",
        "After the Rain", "Cardboard Sun", "Quiet Machines", "Salt & Static",
        "Winter Letters", "Open Rooms", "Night Bus",
    )
    private val firstNames = listOf(
        "Nova", "Aster", "Milo", "Iris", "Jules", "Kai", "Lena", "Orion", "Sage", "Tess", "Vera", "Wren",
    )
    private val lastNames = listOf(
        "Reed", "Vale", "Hart", "Lowe", "Frost", "Quinn", "Marsh", "Cole", "Stone", "Blake",
    )

    val artists: List<Artist> by lazy {
        List(ARTIST_COUNT) { i ->
            Artist(
                id = i,
                name = "${firstNames[i % firstNames.size]} ${lastNames[i % lastNames.size]}",
                // Artist portraits reuse the same 7 covers; deterministic.
                coverIndex = i % COVER_COUNT,
            )
        }
    }

    val songs: List<Song> by lazy {
        val rnd = Random(42)
        List(SONG_COUNT) { i ->
            val seconds = 138 + rnd.nextInt(165)
            val s = seconds % 60
            val albumIndex = i % ALBUM_COUNT
            val coverSlot = COVERED_SONGS.indexOf(i)
            Song(
                id = i,
                title = "${adjectives[rnd.nextInt(adjectives.size)]} ${nouns[rnd.nextInt(nouns.size)]}",
                artist = artists[i % ARTIST_COUNT].name,
                album = albumNames[albumIndex],
                duration = "${seconds / 60}:${if (s < 10) "0" else ""}$s",
                // 7 songs get a cover (one each); the other 43 get none.
                coverIndex = if (coverSlot >= 0) coverSlot else null,
            )
        }
    }

    val albums: List<Album> by lazy {
        albumNames.mapIndexed { index, name ->
            val tracks = songs.filter { it.album == name }
            val lead = tracks.firstOrNull { it.hasCover }
            Album(
                id = index,
                title = name,
                artist = tracks.firstOrNull()?.artist ?: artists[index % artists.size].name,
                coverIndex = lead?.coverIndex,
                songIds = tracks.map { it.id },
            )
        }
    }

    fun song(id: Int): Song? = songs.firstOrNull { it.id == id }
}

/**
 * An album: a title, an artist, an optional bundled cover (the cover of its
 * first covered track, so the album page and the track row never disagree) and
 * the ordered track ids.
 */
@Immutable
data class Album(
    val id: Int,
    val title: String,
    val artist: String,
    val coverIndex: Int?,
    val songIds: List<Int>,
    val albumArtUri: String? = null,
) {
    val hasCover: Boolean get() = coverIndex != null || albumArtUri != null
}
