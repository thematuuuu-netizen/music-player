package com.spike.glass.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spike.glass.app.data.Artist
import com.spike.glass.app.data.CoverPool
import com.spike.glass.app.data.SyntheticLibrary
import com.spike.glass.app.theme.LocalLook

/** گرید ساده با آواتار دایره‌ای از پیش‌ماسک‌شده؛ بدون شیشه و بدون clip در زمان draw. */
@Composable
fun ArtistsScreen(
    state: LazyGridState,
    covers: CoverPool,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(112.dp),
        state = state,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize().testTag("artists_grid"),
    ) {
        item(key = "title", span = { GridItemSpan(maxLineSpan) }, contentType = "title") { PageHeader("Artists") }
        items(SyntheticLibrary.artists, key = { it.id }, contentType = { "artist" }) { artist ->
            ArtistCell(artist, covers)
        }
    }
}

@Composable
private fun ArtistCell(artist: Artist, covers: CoverPool) {
    val look = LocalLook.current
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            bitmap = covers.avatars[artist.coverIndex % covers.avatars.size],
            contentDescription = null,
            modifier = Modifier.size(CoverPool.AVATAR_DP.dp),
        )
        BasicText(
            text = artist.name,
            style = look.artistName,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
