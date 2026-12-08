package com.spike.glass.app.ui.nowplaying

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState

import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.spike.glass.app.data.CoverPool
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.player.PlaybackState
import com.spike.glass.app.player.RepeatMode
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook
import com.spike.glass.app.ui.plainClickable
import com.spike.glass.app.ui.seekTrack
import com.spike.glass.app.ui.trackColor

/**
 * Now Playing, laid out from [NowPlayingLayout] (the responsive formula):
 *
 *   top inset → large feathered cover → title/artist → transport row
 *   (repeat · previous · play · next · shuffle) → seek bar with times →
 *   bottom glass row (lyrics · like · sleep · queue · more)
 *
 * No format/quality line (no bitrate, no kHz) — a deliberate product
 * decision. Controls sit low so the cover keeps the larger share of the
 * viewport. Every control is a [GlassIconButton]; the play button is the
 * largest and owns its own press spring.
 */
@Composable
fun NowPlayingScreen(
    playback: PlaybackState,
    covers: CoverPool,
    onClose: () -> Unit,
    onShowQueue: () -> Unit,
    onShowLyrics: () -> Unit,
    onMessage: (String) -> Unit,
    ambient: com.spike.glass.app.ambient.AmbientState,
    ambientEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val song = playback.song
    val length = PlaybackState.songLengthSeconds(song)

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .testTag("now_playing"),
    ) {
        // Ambient background: the cover's own palette, never a hand-picked one.
        com.spike.glass.app.ambient.AmbientGradient(
            palette = ambient,
            enabled = ambientEnabled,
            modifier = Modifier.fillMaxSize(),
        )
        val layout = NowPlayingLayout.forViewport(maxWidth, maxHeight)

        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(top + AppTokens.space4))

            // ---- top bar: collapse + explicit (non-placeholder) actions ----
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(horizontal = layout.margin),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphButton(AppIcons.ChevronDown, "Close Now Playing", onClose)
                Spacer(Modifier.weight(1f))
                BasicText("Now Playing", style = look.micro.copy(fontWeight = FontWeight.SemiBold))
                Spacer(Modifier.weight(1f))
                GlyphButton(AppIcons.More, "More") { onMessage("More is a later phase") }
            }

            // ---- feathered cover zone ----
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(layout.cover),
                contentAlignment = Alignment.Center,
            ) {
                val cover = song.coverIndex?.let { covers.covers[it % covers.covers.size] }
                if (cover != null) {
                    FeatheredArtwork(bitmap = cover, modifier = Modifier.fillMaxSize())
                } else {
                    // No artwork: the gradient itself takes the artwork slot.
                    com.spike.glass.app.ambient.AmbientGradient(
                        palette = ambient,
                        enabled = ambientEnabled,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(layout.margin),
                    )
                }
            }

            Spacer(Modifier.height(layout.coverToTitle))

            // ---- title / artist ----
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = layout.margin),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    song.title,
                    style = look.titleLarge.copy(color = look.accent, textAlign = TextAlign.Center),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                BasicText(
                    song.artist,
                    style = look.rowSub.copy(textAlign = TextAlign.Center),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.weight(1f))

            // ---- transport ----
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = layout.margin),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val small = glassButtonSpec(look.dark, layout.touchTarget, layout.transportIcon)
                GlassIconButton(
                    icon = AppIcons.Repeat,
                    label = "Repeat",
                    spec = small,
                    onClick = { playback.cycleRepeat() },
                    tint = if (playback.repeat == RepeatMode.Off) look.secondary else look.accent,
                )
                GlassIconButton(
                    icon = AppIcons.Previous,
                    label = "Previous",
                    spec = small,
                    onClick = { playback.previous() },
                )
                PlayButton(
                    playback = playback,
                    spec = glassButtonSpec(look.dark, layout.play, layout.play * 0.36f),
                )
                GlassIconButton(
                    icon = AppIcons.Next,
                    label = "Next",
                    spec = small,
                    onClick = { playback.next() },
                )
                GlassIconButton(
                    icon = AppIcons.Shuffle,
                    label = "Shuffle",
                    spec = small,
                    onClick = { playback.toggleShuffle() },
                    tint = if (playback.shuffle) look.accent else look.secondary,
                )
            }

            Spacer(Modifier.height(layout.groupGap))

            SeekBar(
                playback = playback,
                lengthSeconds = length,
                horizontalMargin = layout.margin,
            )

            Spacer(Modifier.height(layout.groupGap))

            // ---- bottom glass row ----
            BottomGlassRow(
                playback = playback,
                layout = layout,
                onShowLyrics = onShowLyrics,
                onShowQueue = onShowQueue,
                onMessage = onMessage,
            )

            Spacer(Modifier.height(bottom + AppTokens.space8))
        }
    }
}

@Composable
private fun GlyphButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val look = LocalLook.current
    Box(
        Modifier
            .size(AppTokens.minTouch)
            .plainClickable(label = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = null,
            colorFilter = ColorFilter.tint(look.primary),
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * Seek bar with a drag-to-seek gesture, elapsed and remaining times. The
 * displayed progress reads the state directly; dragging writes straight to
 * the state (no local copy to keep in sync, one source of truth).
 */
@Composable
private fun SeekBar(
    playback: PlaybackState,
    lengthSeconds: Float,
    horizontalMargin: Dp,
) {
    val look = LocalLook.current
    val widthPx = remember { mutableFloatStateOf(1f) }
    Column(Modifier.fillMaxWidth().padding(horizontal = horizontalMargin)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(24.dp)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { start ->
                            playback.seekTo((start.x / widthPx.floatValue).coerceIn(0f, 1f))
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            playback.seekTo((change.position.x / widthPx.floatValue).coerceIn(0f, 1f))
                        },
                    )
                },
        ) {
            widthPx.floatValue = size.width
            seekTrack(
                track = trackColor(look.dark),
                fill = look.accent,
                progress = playback.progress.floatValue,
                thickness = 4.dp.toPx(),
                thumbRadius = 7.dp.toPx(),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            BasicText(
                PlaybackState.clock(playback.progress.floatValue, lengthSeconds),
                style = look.micro,
            )
            Spacer(Modifier.weight(1f))
            val remaining = 1f - playback.progress.floatValue
            BasicText("-" + PlaybackState.clock(remaining, lengthSeconds), style = look.micro)
        }
    }
}

@Composable
private fun BottomGlassRow(
    playback: PlaybackState,
    layout: NowPlayingLayout,
    onShowLyrics: () -> Unit,
    onShowQueue: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val look = LocalLook.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = layout.margin),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val spec = glassButtonSpec(look.dark, layout.touchTarget, layout.rowIcon)
        GlassIconButton(AppIcons.Lyrics, "Lyrics", spec, onClick = onShowLyrics)
        LikeButton(playback, spec, look)
        GlassIconButton(AppIcons.Sleep, "Sleep timer", spec, onClick = { onMessage("Sleep timer is a later phase") })
        GlassIconButton(AppIcons.Queue, "Playing queue", spec, onClick = onShowQueue)
        GlassIconButton(AppIcons.More, "More", spec, onClick = { onMessage("More is a later phase") })
    }
}

/**
 * The big play button: its own press spring (0.945 in, elastic out) and the
 * Liquid Glass material at the largest size. Progress is shown by the accent
 * fill behind the glyph, not by a ring, so the button stays clean.
 */
@Composable
private fun PlayButton(playback: PlaybackState, spec: GlassButtonSpec) {
    val look = LocalLook.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val (scale, wash) = rememberGlassPressScale(spec.size, pressed)
    val fill by animateColorAsState(
        targetValue = if (pressed) look.accent.copy(alpha = 0.22f) else spec.fill,
        label = "playFill",
    )
    Box(
        Modifier
            .size(spec.size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .drawBehind {
                if (wash > 0.004f) drawCircle(Color.White.copy(alpha = 0.10f * wash))
            }
            .clip(spec.shape)
            .background(fill, spec.shape)
            .border(Dp.Hairline, spec.rim, spec.shape)
            .clickableNoRipple(
                label = if (playback.playing) "Pause" else "Play",
                interaction = interaction,
            ) { playback.togglePlay() },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = if (playback.playing) AppIcons.Pause else AppIcons.Play,
            contentDescription = null,
            colorFilter = ColorFilter.tint(look.primary),
            modifier = Modifier.size(spec.iconSize),
        )
    }
}

private fun Modifier.clickableNoRipple(
    label: String,
    interaction: MutableInteractionSource,
    onClick: () -> Unit,
): Modifier = this.then(
    Modifier.clickable(
        interactionSource = interaction,
        indication = null,
        onClickLabel = label,
        onClick = onClick,
    ),
)

/**
 * Like control with liquidum's like motion: on a flip to *liked* a single
 * ring expands from the glyph and fades (spreading spring 0.53 s / 0.96),
 * while the glyph itself pops on the lift spring. Everything is written into
 * `graphicsLayer`/`drawBehind` — the row never recomposes.
 *
 * Note: liquidum's shipped demo uses a filled heart swap plus a scale pop;
 * the expanding ring is **our** composition of its spreading spring, so this
 * is described as ported spring values with a first-party ring, not as a
 * verified copy of a liquidum widget.
 */
@Composable
private fun LikeButton(
    playback: PlaybackState,
    spec: GlassButtonSpec,
    look: com.spike.glass.app.theme.AppLook,
) {
    val burst = remember { Animatable(0f) }
    val glyphScale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val onToggle = {
        val liked = !playback.liked
        playback.toggleLike()
        if (liked) {
            scope.launch {
                burst.snapTo(0f)
                glyphScale.snapTo(1f)
                launch { burst.animateTo(1f, spring(dampingRatio = 0.96f, stiffness = 352f), initialVelocity = 6f) }
                launch { glyphScale.animateTo(1.14f, spring(dampingRatio = 0.625f, stiffness = 541.54f)) }
                launch { glyphScale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 541.54f)) }
            }
        }
    }
    Box(contentAlignment = Alignment.Center) {
        // Ring: drawn only while the burst is in flight.
        Box(
            Modifier
                .size(spec.size)
                .drawBehind {
                    val t = burst.value
                    if (t <= 0f || t >= 1f) return@drawBehind
                    drawCircle(
                        color = look.accent.copy(alpha = 0.45f * (1f - t)),
                        radius = size.minDimension * (0.5f + 0.55f * t),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                    )
                },
        )
        GlassIconButton(
            icon = if (playback.liked) AppIcons.Heart else AppIcons.Favorite,
            label = if (playback.liked) "Unlike" else "Like",
            spec = spec,
            onClick = onToggle,
            tint = if (playback.liked) look.accent else look.primary,
            glyphScale = glyphScale.asState(),
        )
    }
}
