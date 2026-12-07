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
import com.spike.glass.app.theme.AppLook
import com.spike.glass.app.theme.LocalLook

/** لیست ساده: هیچ شیشه، سایه یا افکتی روی ردیف‌ها نیست. */
@Composable
fun SongsScreen(
    state: LazyListState,
    query: String,
    onQueryChange: (String) -> Unit,
    covers: CoverPool,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    val all = SyntheticLibrary.songs
    val songs = remember(query) {
        if (query.isBlank()) all
        else all.filter { it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true) }
    }
    LazyColumn(
        state = state,
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize().testTag("songs_list"),
    ) {
        item(key = "title", contentType = "title") { PageHeader("Songs") }
        item(key = "search", contentType = "search") {
            SearchField(query, onQueryChange, Modifier.padding(horizontal = 16.dp))
        }
        if (songs.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                BasicText("No songs", style = look.rowSub, modifier = Modifier.padding(16.dp))
            }
        }
        items(songs, key = { it.id }, contentType = { "song" }) { song ->
            SongRow(song, covers.covers[song.coverIndex % covers.covers.size], look)
        }
    }
}

@Composable
private fun SongRow(song: Song, cover: ImageBitmap, look: AppLook) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .semantics(mergeDescendants = true) {}
            .drawBehind {
                val inset = 76.dp.toPx()
                drawRect(look.separator, Offset(inset, size.height - 1f), Size(size.width - inset, 1f))
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(bitmap = cover, contentDescription = null, modifier = Modifier.size(48.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            BasicText(song.title, style = look.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(song.artist, style = look.rowSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        BasicText(song.duration, style = look.rowSub)
    }
}
