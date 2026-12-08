package com.spike.glass.app.ui.dock

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.spike.glass.app.data.CoverPool
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.player.PlaybackState
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook
import com.spike.glass.app.ui.ArtworkSlot
import com.spike.glass.app.ui.plainClickable
import com.spike.glass.app.ui.progressRing
import com.spike.glass.app.ui.trackColor

/**
 * Mini-player content on the capsule's glass: cover, title/artist, a compact
 * play control and next. The play control's ring shows the mock progress so
 * the capsule carries state without a second progress element.
 */
@Composable
fun MiniPlayer(
    covers: CoverPool,
    playback: PlaybackState,
    onExpand: () -> Unit,
    ambient: com.spike.glass.app.ambient.AmbientState,
    ambientEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    val song = playback.song
    Row(
        modifier
            .semantics { contentDescription = "Open Now Playing" }
            .plainClickable(label = "Open Now Playing", onClick = onExpand)
            .padding(horizontal = AppTokens.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Circular cover, `miniCoverDiameterDp` across. Without a cover the
        // same circle holds the animated Halo gradient, deliberately small
        // (capped at 128 px) so the shader stays cheap at dock size.
        MiniCover(
            cover = song.coverIndex?.let { covers.cover(it) },
            ambient = ambient,
            ambientEnabled = ambientEnabled,
            size = DockMetrics.MiniCoverDiameter,
        )
        Spacer(Modifier.width(AppTokens.space12))
        Column(Modifier.weight(1f)) {
            BasicText(song.title, style = look.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(song.artist, style = look.rowSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier
                .size(AppTokens.minTouch)
                .semantics { contentDescription = if (playback.playing) "Pause" else "Play" }
                .plainClickable(label = if (playback.playing) "Pause" else "Play") { playback.togglePlay() },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .drawBehind { progressRing(trackColor(look.dark), look.accent, playback.progress.floatValue, 2.5.dp.toPx()) },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    imageVector = if (playback.playing) AppIcons.Pause else AppIcons.Play,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(look.primary),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Box(
            Modifier
                .size(AppTokens.minTouch)
                .semantics { contentDescription = "Next" }
                .plainClickable(label = "Next") { playback.next() },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                imageVector = AppIcons.Next,
                contentDescription = null,
                colorFilter = ColorFilter.tint(look.primary),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * The mini-player's circular artwork.
 *
 * With a cover: the square cover-fit bitmap clipped to a circle — the bitmap is
 * already a centre crop, so the circle never distorts it.
 *
 * Without a cover: the same circle holds the Halo gradient. It renders at
 * **display size capped at [HALO_MAX_PX]**, i.e. pixel density
 * `min(1, 128 / (52 dp · density))`. On a 3× phone 52 dp = 156 px, so the
 * shader runs at 128 px and is upscaled — 0.67× linear, invisible at this size
 * and ~40 % of the pixels of a full-density render.
 */
@Composable
private fun MiniCover(
    cover: ImageBitmap?,
    ambient: com.spike.glass.app.ambient.AmbientState,
    ambientEnabled: Boolean,
    size: Dp,
) {
    if (cover != null) {
        Image(
            bitmap = cover,
            contentDescription = null,
            modifier = Modifier.size(size).clip(CircleShape),
        )
        return
    }
    Box(Modifier.size(size).clip(CircleShape)) {
        com.spike.glass.app.ambient.AmbientGradient(
            palette = ambient,
            enabled = ambientEnabled,
            modifier = Modifier.fillMaxSize(),
            pixelDensityCap = HALO_MAX_PX,
        )
    }
}

/** Halo render cap for the dock-sized circle (device px per axis). */
private const val HALO_MAX_PX = 128
