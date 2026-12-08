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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spike.glass.app.data.CoverPool
import com.spike.glass.app.data.Song
import com.spike.glass.app.data.SyntheticLibrary
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.theme.AppLook
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook

/**
 * Songs list: plain rows, one glass layer nowhere near it. Rows carry a
 * stable key and content type, covers come from the prebuilt pool, and the
 * separator is drawn behind the row instead of adding layout nodes.
 */
@Composable
fun SongsScreen(
    state: LazyListState,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchOpen: () -> Unit = {},
    covers: CoverPool,
    contentPadding: PaddingValues,
    onSongClick: (Song) -> Unit,
    showCollapsingTitle: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    val all = SyntheticLibrary.songs
    val songs = remember(query) {
        if (query.isBlank()) all
        else all.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true)
        }
    }
    androidx.compose.foundation.layout.Box(modifier.fillMaxSize()) {
    LazyColumn(
        state = state,
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize().testTag("songs_list"),
    ) {
        item(key = "title", contentType = "title") {
            PageHeader(
                title = "Songs",
                trailing = {
                    androidx.compose.foundation.Image(
                        imageVector = AppIcons.Search,
                        contentDescription = "Search",
                        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(look.primary),
                        modifier = Modifier
                            .size(AppTokens.minTouch)
                            .padding(AppTokens.space12)
                            .plainClickable(label = "Search", onClick = onSearchOpen),
                    )
                },
            )
        }
        item(key = "gap", contentType = "gap") { Spacer(Modifier.height(AppTokens.space8)) }
        if (songs.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                EmptyState(
                    icon = AppIcons.Search,
                    title = "No results",
                    hint = "Try another artist or song name.",
                )
            }
        }
        items(songs, key = { it.id }, contentType = { "song" }) { song ->
            SongRow(
                song = song,
                cover = song.coverIndex?.let { covers.covers[it % covers.covers.size] },
                look = look,
                onClick = { onSongClick(song) },
            )
        }
    }
    if (showCollapsingTitle) {
        CollapsingBar(
            title = "Songs",
            collapse = rememberTitleCollapse(state),
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
    }
}

@Composable
internal fun SongRow(song: Song, cover: ImageBitmap?, look: AppLook, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(AppTokens.songRowHeight)
            .semantics(mergeDescendants = true) {}
            .plainClickable(label = song.title, onClick = onClick)
            .drawBehind {
                val inset = with(density) { (AppTokens.space16 + AppTokens.rowArtwork + AppTokens.space12).toPx() }
                drawRect(look.separator, Offset(inset, size.height - 1f), Size(size.width - inset, 1f))
            }
            .padding(horizontal = AppTokens.space16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SongArtwork(cover, look)
        Spacer(Modifier.width(AppTokens.space12))
        Column(Modifier.weight(1f)) {
            BasicText(song.title, style = look.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(song.artist, style = look.rowSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(AppTokens.space12))
        BasicText(song.duration, style = look.rowSub)
    }
}
