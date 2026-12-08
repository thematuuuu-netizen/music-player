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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.spike.glass.app.data.CoverPool
import com.spike.glass.app.player.PlaybackState
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook

/**
 * Playing queue: the current track first, then what follows. Opaque rows.
 * Tapping a row jumps the existing mock transport to that track — no new
 * playback capability is added, only a second entry point to `select()`.
 */
@Composable
fun QueueScreen(
    playback: PlaybackState,
    state: LazyListState,
    covers: CoverPool,
    contentPadding: PaddingValues,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    val songs = com.spike.glass.app.data.SyntheticLibrary.songs
    Box(modifier.fillMaxSize().testTag("queue_page")) {
        LazyColumn(
            state = state,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize().testTag("queue_list"),
        ) {
            item(key = "title", contentType = "title") {
                PageHeader("Playing queue", trailing = {
                    Box(
                        Modifier
                            .size(AppTokens.minTouch)
                            .plainClickable(label = "Close queue", onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.Image(
                            imageVector = AppIcons.ChevronDown,
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(look.primary),
                            modifier = Modifier.size(AppTokens.glyph),
                        )
                    }
                })
            }
            itemsIndexed(songs, contentType = { _, _ -> "queue" }) { index, song ->
                val current = index == playback.index
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(AppTokens.songRowHeight)
                        .plainClickable(label = song.title) { playback.select(index) }
                        .padding(horizontal = AppTokens.space16),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        if (current) "▶" else "${index + 1}",
                        style = look.rowSub.copy(color = if (current) look.accent else look.secondary),
                        modifier = Modifier.width(AppTokens.space24),
                    )
                    Box(Modifier.size(AppTokens.smallArtwork).clip(RoundedCornerShape(AppTokens.radiusXS))) {
                        ArtworkSlot(
                            cover = song.coverIndex?.let { covers.covers[it % covers.covers.size] },
                            modifier = Modifier.fillMaxSize(),
                            corner = AppTokens.radiusXS,
                        )
                    }
                    Spacer(Modifier.width(AppTokens.space12))
                    Column(Modifier.weight(1f)) {
                        BasicText(
                            song.title,
                            style = if (current) look.rowTitle.copy(color = look.accent) else look.rowTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        BasicText(song.artist, style = look.rowSub, maxLines = 1)
                    }
                    BasicText(song.duration, style = look.rowSub)
                }
            }
            item(key = "tail", contentType = "gap") { Spacer(Modifier.height(AppTokens.space16)) }
        }
    }
}
