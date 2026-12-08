package com.spike.glass.app.ui.nowplaying

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.spike.glass.app.theme.LocalLook

/**
 * The expand/collapse presentation of Now Playing.
 *
 * The screen slides up from the mini-player's position with the liquidum
 * motion language: a slight upward translation plus a scale from the dock
 * size, on a spring (response ≈ 0.42 s, damping 0.86 — the selection's
 * catch-up spring, `docs/liquidum-selection-values.md` §4). Opening and
 * closing animate the same property, so an interrupted transition continues
 * from where it is instead of jumping.
 *
 * The translation/scale is read in `graphicsLayer`, so the transition does
 * not recompose the Now Playing content; only this wrapper re-evaluates.
 */
@Composable
fun NowPlayingHost(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val look = LocalLook.current
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (visible) {
            spring(dampingRatio = 0.86f, stiffness = 380f)
        } else {
            spring(dampingRatio = 1f, stiffness = 520f)
        },
        label = "nowPlayingOpen",
    )
    if (!visible && progress <= 0.001f) return

    Box(Modifier.fillMaxSize()) {
        // Scrim: plain colour, no blur pass, fades with the sheet.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress * 0.35f }
                .background(look.primary)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Collapse Now Playing",
                    onClick = onDismiss,
                ),
        )
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = (1f - progress) * 72.dp.toPx()
                    val s = 0.94f + 0.06f * progress
                    scaleX = s
                    scaleY = s
                    alpha = progress
                },
        ) {
            content()
        }
    }
}
