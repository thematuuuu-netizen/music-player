package com.spike.glass.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spike.glass.app.data.CoverPool
import com.spike.glass.app.data.Song
import com.spike.glass.app.data.SyntheticLibrary
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook

/** What an album, artist or playlist page shows. One shape for all three. */
@Immutable
data class DetailTarget(
    val kind: Kind,
    val title: String,
    val subtitle: String,
    val coverIndex: Int,
    val songs: List<Song>,
) {
    enum class Kind { Album, Artist, Playlist }

    companion object {
        /** A real library album: its own cover (or none), its own tracks. */
        fun fromAlbum(album: com.spike.glass.app.data.Album): DetailTarget {
            val tracks = album.songIds.mapNotNull { SyntheticLibrary.song(it) }
            return DetailTarget(
                kind = Kind.Album,
                title = album.title,
                subtitle = album.artist,
                coverIndex = album.coverIndex ?: NO_COVER,
                songs = tracks,
            )
        }

        /**
         * Album by title (from the Albums list or a search hit). Resolves to the
         * real library album so tracks and cover agree; an unknown title falls
         * back to the songs that share it, then to an empty page.
         */
        fun album(title: String, subtitle: String, coverIndex: Int): DetailTarget {
            val known = SyntheticLibrary.albums.firstOrNull { it.title == title }
            if (known != null) {
                return fromAlbum(known).copy(subtitle = subtitle.ifBlank { known.artist })
            }
            val tracks = SyntheticLibrary.songs.filter { it.album == title }
            return DetailTarget(
                kind = Kind.Album,
                title = title,
                subtitle = subtitle,
                coverIndex = coverIndex,
                songs = tracks,
            )
        }

        fun artist(name: String, coverIndex: Int): DetailTarget =
            DetailTarget(
                Kind.Artist,
                name,
                "Artist",
                coverIndex,
                SyntheticLibrary.songs.filter { it.artist == name },
            )

        /**
         * A playlist is a deterministic slice of the 50-song library until
         * real playlist storage exists; the order is stable per title so the
         * same playlist always opens with the same songs.
         */
        fun playlist(title: String, subtitle: String, coverIndex: Int): DetailTarget {
            val songs = SyntheticLibrary.songs
            val start = (title.hashCode() and Int.MAX_VALUE) % songs.size
            val count = minOf(10, songs.size)
            val slice = List(count) { i -> songs[(start + i) % songs.size] }
            return DetailTarget(Kind.Playlist, title, subtitle, coverIndex, slice)
        }

        /** Sentinel for "this collection has no bundled cover". */
        const val NO_COVER = -1
    }
}

/**
 * A collection page: a large square header that scrolls away, the title and
 * count, a play action, then the songs. Opaque rows; no glass — the glass
 * layer stays on the dock only.
 */
@Composable
fun DetailScreen(
    target: DetailTarget,
    covers: CoverPool,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onSongClick: (Song) -> Unit,
    onPlayAll: () -> Unit,
    modifier: Modifier = Modifier,
    ambient: com.spike.glass.app.ambient.AmbientState? = null,
) {
    val look = LocalLook.current
    val cover = covers.cover(target.coverIndex)
    Box(modifier.fillMaxSize().testTag("detail_page")) {
        LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
            item(key = "header", contentType = "header") {
                Column(Modifier.padding(horizontal = AppTokens.space16)) {
                    Spacer(Modifier.height(AppTokens.space8))
                    BigArtwork(cover, ambient)
                    Spacer(Modifier.height(AppTokens.space16))
                    BasicText(
                        target.title,
                        style = look.largeTitle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(AppTokens.space4))
                    BasicText(
                        "${target.subtitle} · ${target.songs.size} songs",
                        style = look.rowSub,
                    )
                    Spacer(Modifier.height(AppTokens.space12))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlainButton(
                            label = "Play",
                            onClick = onPlayAll,
                            modifier = Modifier.width(AppTokens.smallArtwork + AppTokens.rowArtwork + AppTokens.space16),
                        )
                        Spacer(Modifier.width(AppTokens.space12))
                        BasicText("Shuffle", style = look.rowTitle.copy(color = look.accent))
                    }
                }
            }
            items(target.songs, key = { it.id }, contentType = { "song" }) { song ->
                DetailSongRow(song, covers, onClick = { onSongClick(song) })
            }
            item(key = "tail", contentType = "gap") { Spacer(Modifier.height(AppTokens.space16)) }
        }
        // Back control, over the header, always reachable.
        Box(
            Modifier
                .padding(start = AppTokens.space8, top = AppTokens.space8)
                .size(AppTokens.minTouch)
                .plainClickable(label = "Back", onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.Image(
                imageVector = AppIcons.ChevronLeft,
                contentDescription = null,
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(look.primary),
                modifier = Modifier.size(AppTokens.glyph),
            )
        }
    }
}

/**
 * Header art. With a cover it is the square-cropped bitmap; without one the
 * same slot shows the ambient gradient (via [ArtworkSlot]), never an empty
 * hole — this is the "no square boundary" rule applied to the page header too.
 */
@Composable
private fun BigArtwork(cover: ImageBitmap?, ambient: com.spike.glass.app.ambient.AmbientState?) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val side = if (maxWidth < AppTokens.detailArtMax) maxWidth else AppTokens.detailArtMax
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            ArtworkSlot(
                cover = cover,
                ambient = ambient,
                corner = AppTokens.radiusM,
                modifier = Modifier.size(side),
            )
        }
    }
}

@Composable
private fun DetailSongRow(song: Song, covers: CoverPool, onClick: () -> Unit) {
    val look = LocalLook.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(AppTokens.rowHeight)
            .plainClickable(label = song.title, onClick = onClick)
            .padding(horizontal = AppTokens.space16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SongArtwork(song.coverIndex?.let { covers.cover(it) }, look)
        Spacer(Modifier.width(AppTokens.space12))
        Column(Modifier.weight(1f)) {
            BasicText(song.title, style = look.rowTitle, maxLines = 1)
            BasicText(song.artist, style = look.rowSub, maxLines = 1)
        }
        BasicText(song.duration, style = look.rowSub)
    }
}

/**
 * The page-level push/pop transition. Pages slide in from the trailing edge
 * on a spring and slide back out on release: the iPhone's feel, expressed
 * with the same spring family as the selection (`docs/liquidum-selection-values.md`
 * — response 0.405 s, damping 0.85 for the soft catch-up).
 *
 * Translation is read in `graphicsLayer`; the incoming page does not
 * recompose while sliding.
 */
@Composable
fun DetailHost(
    target: DetailTarget?,
    content: @Composable (DetailTarget) -> Unit,
) {
    val visible = target != null
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
        label = "pagePush",
    )
    if (!visible && progress <= 0.001f) return
    val current = remember(target) { target } ?: return
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = (1f - progress) * widthPx
                    alpha = 0.4f + 0.6f * progress
                },
        ) {
            content(current)
        }
    }
}
