package com.spike.glass.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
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
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook

/** Artists grid: pre-masked circular avatars, no glass, no clip at draw time. */
@Composable
fun ArtistsScreen(
    state: LazyGridState,
    covers: CoverPool,
    contentPadding: PaddingValues,
    onArtistClick: (Artist) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(AppTokens.gridMin),
        state = state,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(AppTokens.space8),
        verticalArrangement = Arrangement.spacedBy(AppTokens.space16),
        modifier = modifier.fillMaxSize().testTag("artists_grid"),
    ) {
        item(key = "title", span = { GridItemSpan(maxLineSpan) }, contentType = "title") {
            PageHeader("Artists")
        }
        items(SyntheticLibrary.artists, key = { it.id }, contentType = { "artist" }) { artist ->
            ArtistCell(artist, covers, onClick = { onArtistClick(artist) })
        }
    }
}

@Composable
private fun ArtistCell(artist: Artist, covers: CoverPool, onClick: () -> Unit) {
    val look = LocalLook.current
    Column(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .plainClickable(label = artist.name, onClick = onClick)
            .padding(horizontal = AppTokens.space4),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(AppTokens.artistAvatar)
                .clip(RoundedCornerShape(percent = 50))
                .background(look.group),
        ) {
            Image(
                bitmap = covers.avatar(artist.coverIndex),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
        BasicText(
            text = artist.name,
            style = look.artistName,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = AppTokens.space8),
        )
    }
}
