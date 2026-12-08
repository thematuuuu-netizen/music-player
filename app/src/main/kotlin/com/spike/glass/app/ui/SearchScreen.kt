package com.spike.glass.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spike.glass.app.data.CoverPool
import com.spike.glass.app.data.Song
import com.spike.glass.app.data.SyntheticLibrary
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook

/**
 * Global search across songs, artists and albums in one list, grouped by
 * section. Opaque rows; the field is the only interactive chrome. Filtering
 * happens in `remember(query)` — one pass per keystroke over a 60-song
 * synthetic library, which is trivial; a real library would move this to a
 * debounced background query, and that is stated as a follow-up rather than
 * silently pretending the dataset is small.
 */
@Composable
fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    state: LazyListState,
    covers: CoverPool,
    contentPadding: PaddingValues,
    onSongClick: (Song) -> Unit,
    onArtistClick: (String, Int) -> Unit,
    onAlbumClick: (String, String, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    val results = remember(query) { search(query) }
    Box(modifier.fillMaxSize().testTag("search_page")) {
        LazyColumn(
            state = state,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize().testTag("search_list"),
        ) {
            item(key = "field", contentType = "search") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = AppTokens.space8, vertical = AppTokens.space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SearchField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = "Artists, songs, albums",
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .size(AppTokens.minTouch)
                            .plainClickable(label = "Close search", onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText("Cancel", style = look.rowTitle.copy(color = look.accent))
                    }
                }
            }
            if (results.isEmpty && query.isNotBlank()) {
                item(key = "empty", contentType = "empty") {
                    EmptyState(AppIcons.Search, "No results", "Try another artist, album or song.")
                }
            }
            if (results.songs.isNotEmpty()) {
                item(key = "songs-label", contentType = "section") { SectionLabel("Songs") }
                items(results.songs, key = { "s-${it.id}" }, contentType = { "song" }) { song ->
                    SongRow(
                        song = song,
                        cover = song.coverIndex?.let { covers.covers[it % covers.covers.size] },
                        look = look,
                        onClick = { onSongClick(song) },
                    )
                }
            }
            if (results.artists.isNotEmpty()) {
                item(key = "artists-label", contentType = "section") { SectionLabel("Artists") }
                items(results.artists, key = { "a-${it.name}" }, contentType = { "artist" }) { artist ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppTokens.space16)
                            .plainClickable(label = artist.name) { onArtistClick(artist.name, artist.coverIndex) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArtworkSlot(
                            cover = covers.covers[artist.coverIndex % covers.covers.size],
                            modifier = Modifier
                                .size(AppTokens.smallArtwork)
                                .clip(RoundedCornerShape(AppTokens.radiusS)),
                            corner = AppTokens.radiusS,
                        )
                        Spacer(Modifier.width(AppTokens.space12))
                        Column(Modifier.padding(vertical = AppTokens.space8)) {
                            BasicText(artist.name, style = look.rowTitle, maxLines = 1)
                            BasicText("Artist", style = look.rowSub, maxLines = 1)
                        }
                    }
                }
            }
            if (results.albums.isNotEmpty()) {
                item(key = "albums-label", contentType = "section") { SectionLabel("Albums") }
                items(results.albums, key = { "b-${it.first}" }, contentType = { "album" }) { album ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppTokens.space16)
                            .plainClickable(label = album.first) {
                                onAlbumClick(album.first, album.second, album.third)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArtworkSlot(
                            cover = covers.covers[album.third % covers.covers.size],
                            modifier = Modifier
                                .size(AppTokens.smallArtwork)
                                .clip(RoundedCornerShape(AppTokens.radiusS)),
                            corner = AppTokens.radiusS,
                        )
                        Spacer(Modifier.width(AppTokens.space12))
                        Column(Modifier.padding(vertical = AppTokens.space8)) {
                            BasicText(album.first, style = look.rowTitle, maxLines = 1)
                            BasicText(album.second, style = look.rowSub, maxLines = 1)
                        }
                    }
                }
            }
            item(key = "tail", contentType = "gap") { Spacer(Modifier.height(AppTokens.space16)) }
        }
        // Close affordance that does not require the keyboard row.
        Box(Modifier.padding(start = AppTokens.space8, top = AppTokens.space8)) {
            Box(
                Modifier
                    .size(AppTokens.minTouch)
                    .plainClickable(label = "Close search", onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.Image(
                    imageVector = AppIcons.ChevronLeft,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(look.primary),
                    modifier = Modifier.size(AppTokens.glyph),
                )
            }
        }
    }
}

private data class SearchResults(
    val songs: List<Song>,
    val artists: List<com.spike.glass.app.data.Artist>,
    val albums: List<Triple<String, String, Int>>,
) {
    val isEmpty: Boolean get() = songs.isEmpty() && artists.isEmpty() && albums.isEmpty()
}

private fun search(query: String): SearchResults {
    if (query.isBlank()) return SearchResults(emptyList(), emptyList(), emptyList())
    fun hit(text: String) = text.contains(query, ignoreCase = true)
    val songs = SyntheticLibrary.songs.filter { hit(it.title) || hit(it.artist) }.take(20)
    val artists = SyntheticLibrary.artists.filter { hit(it.name) }.take(10)
    // Album names are derived from songs so searching a track also finds its album.
    val albums = SyntheticLibrary.songs
        .filter { hit(it.title) || hit(it.artist) }
        .map { Triple(it.title, it.artist, it.coverIndex ?: 0) }
        .distinctBy { it.first }
        .take(10)
    return SearchResults(songs, artists, albums)
}
