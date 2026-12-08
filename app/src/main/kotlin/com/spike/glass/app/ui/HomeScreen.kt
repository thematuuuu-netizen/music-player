package com.spike.glass.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spike.glass.app.data.Album
import com.spike.glass.app.data.CoverPool
import com.spike.glass.app.data.Song
import com.spike.glass.app.data.SyntheticLibrary
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook

/**
 * Home: an Apple Music-style shelf page — recently played, top picks, an
 * artist row. Opaque, plain, keyed rows; no glass anywhere near it.
 */
@Composable
fun HomeScreen(
    state: LazyListState,
    covers: CoverPool,
    contentPadding: PaddingValues,
    onSongClick: (Song) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onMenu: () -> Unit,
    onSearch: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    // Shelves read the library's own albums and artists (12 and 18), never
    // ad-hoc slices of a longer list.
    val recent = remember { SyntheticLibrary.albums }
    val picks = remember { SyntheticLibrary.albums.reversed() }
    val artists = remember { SyntheticLibrary.artists }
    LazyColumn(
        state = state,
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize().testTag("home_list"),
    ) {
        item(key = "header", contentType = "header") {
            PageHeader(
                title = "Home",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        imageVector = AppIcons.Search,
                        contentDescription = "Search",
                        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(look.primary),
                        modifier = Modifier
                            .size(AppTokens.minTouch)
                            .padding(AppTokens.space12)
                            .plainClickable(label = "Search", onClick = onSearch),
                    )
                    Image(
                        imageVector = AppIcons.Menu,
                        contentDescription = "Menu",
                        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(look.primary),
                        modifier = Modifier
                            .size(AppTokens.minTouch)
                            .padding(AppTokens.space12)
                            .plainClickable(label = "Menu", onClick = onMenu),
                    )
                    }
                },
            )
        }
        item(key = "recent-title", contentType = "section") {
            SectionLabel("Recently played", Modifier.padding(top = AppTokens.space4))
        }
        item(key = "recent", contentType = "shelf") {
            Shelf {
                items(recent, key = { it.id }) { album ->
                    AlbumTile(album, covers.cover(album.coverIndex)) { onAlbumClick(album) }
                }
            }
        }
        item(key = "picks-title", contentType = "section") { SectionLabel("Made for you") }
        item(key = "picks", contentType = "shelf") {
            Shelf {
                items(picks, key = { it.id }) { album ->
                    AlbumTile(album, covers.cover(album.coverIndex)) { onAlbumClick(album) }
                }
            }
        }
        item(key = "artists-title", contentType = "section") { SectionLabel("Artists") }
        item(key = "artists", contentType = "shelf") {
            Shelf {
                items(artists, key = { it.id }) { artist ->
                    ArtistTile(artist.name, covers.avatar(artist.coverIndex))
                }
            }
        }
        item(key = "tail", contentType = "gap") { Spacer(Modifier.height(AppTokens.space16)) }
    }
}

@Composable
private fun Shelf(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = AppTokens.space16),
        horizontalArrangement = Arrangement.spacedBy(AppTokens.space12),
        content = content,
    )
}

@Composable
private fun AlbumTile(album: Album, cover: ImageBitmap?, onClick: () -> Unit) {
    val look = LocalLook.current
    Column(
        Modifier
            .width(AppTokens.shelfTile)
            .plainClickable(label = album.title, onClick = onClick),
    ) {
        ArtworkSlot(
            cover = cover,
            modifier = Modifier
                .size(AppTokens.shelfTile)
                .clip(RoundedCornerShape(AppTokens.radiusS)),
        )
        BasicText(
            album.title,
            style = look.rowTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = AppTokens.space6),
        )
        BasicText(
            album.artist,
            style = look.rowSub,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ArtistTile(name: String, avatar: ImageBitmap?) {
    val look = LocalLook.current
    Column(
        Modifier.width(AppTokens.artistAvatar).plainClickable(label = name) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(AppTokens.artistAvatar).clip(RoundedCornerShape(percent = 50)).background(look.group),
        ) {
            if (avatar != null) {
                Image(
                    bitmap = avatar,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(percent = 50)),
                )
            }
        }
        BasicText(
            name,
            style = look.artistName,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = AppTokens.space6),
        )
    }
}

/** Small menu affordance reused by tab pages without their own header action. */
@Composable
fun MenuButton(onMenu: () -> Unit, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    Box(
        modifier
            .size(AppTokens.minTouch)
            .plainClickable(label = "Menu", onClick = onMenu),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = AppIcons.Menu,
            contentDescription = null,
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(look.primary),
            modifier = Modifier.size(AppTokens.glyph),
        )
    }
}
