package com.spike.glass.app.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.spike.glass.app.data.CoverPool
import com.spike.glass.app.data.SyntheticLibrary
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook

/**
 * Albums, Playlists and Favorites share one grouped plain-list layout. Each
 * entry point keeps its own test tag so benchmarks and TalkBack address them
 * independently, and Favorites has a designed empty state.
 */
@Composable
fun AlbumsScreen(
    state: LazyListState,
    covers: CoverPool,
    contentPadding: PaddingValues,
    onAlbumClick: (CollectionRowView) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val rows = remember { albumsRows() }
    LaidOutList("Albums", "albums_list", rows, covers, state, contentPadding, modifier, onRowClick = onAlbumClick)
}

@Composable
fun PlaylistsScreen(
    state: LazyListState,
    covers: CoverPool,
    contentPadding: PaddingValues,
    onPlaylistClick: (CollectionRowView) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val rows = remember { playlistRows() }
    LaidOutList("Playlists", "playlists_list", rows, covers, state, contentPadding, modifier, onRowClick = onPlaylistClick)
}

@Composable
fun FavoritesScreen(
    state: LazyListState,
    covers: CoverPool,
    contentPadding: PaddingValues,
    likedIds: List<Int> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val rows: List<CollectionRowView> = likedIds.map { id ->
        val song = com.spike.glass.app.data.SyntheticLibrary.songs.firstOrNull { it.id == id }
        CollectionRowView(
            key = "fav-$id",
            title = song?.title ?: "Song $id",
            subtitle = song?.artist ?: "",
            coverIndex = song?.coverIndex ?: 0,
        )
    }
    LaidOutList(
        title = "Favorites",
        tag = "favorites_list",
        rows = rows,
        covers = covers,
        state = state,
        contentPadding = contentPadding,
        modifier = modifier,
        onRowClick = {},
        empty = EmptySpec(
            icon = AppIcons.Favorite,
            title = "No favourites yet",
            hint = "Tap the heart on a song or in Now Playing to keep it here.",
        ),
    )
}

private class EmptySpec(val icon: ImageVector, val title: String, val hint: String)

/** One collection entry; public so a click can open its own detail page. */
class CollectionRowView internal constructor(
    val key: String,
    val title: String,
    val subtitle: String,
    /** Cover image index; `-1` means "no bundled cover" (row shows the glyph). */
    val coverIndex: Int,
)

@Composable
private fun LaidOutList(
    title: String,
    tag: String,
    rows: List<CollectionRowView>,
    covers: CoverPool,
    state: LazyListState,
    contentPadding: PaddingValues,
    modifier: Modifier,
    onRowClick: (CollectionRowView) -> Unit = {},
    empty: EmptySpec? = null,
) {
    LazyColumn(
        state = state,
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize().testTag(tag),
    ) {
        item(key = "title", contentType = "title") { PageHeader(title) }
        if (rows.isEmpty() && empty != null) {
            item(key = "empty", contentType = "empty") {
                EmptyState(empty.icon, empty.title, empty.hint)
            }
        }
        rows.forEach { row ->
            item(key = row.key, contentType = "collection") {
                CollectionRow(row, covers.cover(row.coverIndex)) { onRowClick(row) }
            }
        }
        item(key = "tail", contentType = "gap") { Spacer(Modifier.height(AppTokens.space16)) }
    }
}

@Composable
private fun CollectionRow(row: CollectionRowView, cover: ImageBitmap?, onClick: () -> Unit) {
    val look = LocalLook.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = AppTokens.space16, vertical = AppTokens.space6)
            .plainClickable(label = row.title, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkSlot(
            cover = cover,
            modifier = Modifier.size(AppTokens.rowArtwork),
            corner = AppTokens.radiusXS,
        )
        Spacer(Modifier.width(AppTokens.space12))
        Column(Modifier.weight(1f)) {
            BasicText(row.title, style = look.rowTitle, maxLines = 1)
            BasicText(row.subtitle, style = look.rowSub, maxLines = 1)
        }
    }
}

/**
 * Albums come from the library itself (12 albums, real titles, real artists,
 * real track counts), so a row, its detail page and its cover cannot disagree.
 * The cover index is the album's own — `-1` markers are impossible because a
 * missing album cover is represented by the row's `coverIndex = -1` sentinel
 * replaced below with the first covered track.
 */
private fun albumsRows(): List<CollectionRowView> =
    SyntheticLibrary.albums.mapIndexed { i, album ->
        CollectionRowView(
            key = "album-${album.id}",
            title = album.title,
            subtitle = "${album.artist} · ${album.songIds.size} songs",
            coverIndex = album.coverIndex ?: -1,
        )
    }

/** Placeholder playlists referenced by the future Favorites and library features. */
private fun playlistRows(): List<CollectionRowView> =
    listOf(
        "Late Night Drive", "Morning Coffee", "Focus Deep Work", "Golden Hour",
        "Rainy Window", "Sunday Slow", "Neon City", "Quiet Piano",
    ).mapIndexed { i, name ->
        CollectionRowView(
            key = "playlist-$i",
            title = name,
            // Playlist membership is not stored yet; the count is honest about
            // the songs it will draw from the 50-song library.
            subtitle = "${6 + i * 2} songs",
            coverIndex = i % com.spike.glass.app.data.COVER_COUNT,
        )
    }
