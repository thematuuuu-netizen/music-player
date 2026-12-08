package com.spike.glass.app.ui.nowplaying

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import com.spike.glass.app.ambient.AmbientGradient
import com.spike.glass.app.ambient.AmbientState
import com.spike.glass.app.player.PlaybackState
import androidx.compose.ui.unit.dp
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook
import com.spike.glass.app.ui.plainClickable

/**
 * The full-screen lyrics surface: the **only** place besides artwork slots
 * where the gradient is allowed, exactly as specified — behind lyrics, and
 * paused when hidden (the gradient's ticker lives in its own composition and
 * is cancelled when this view leaves it).
 *
 * The app has no lyrics source yet, so the designed empty state is shown and
 * nothing pretends to be real lyrics.
 */
@Composable
fun LyricsView(
    playback: PlaybackState,
    ambient: AmbientState,
    ambientEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    val song = playback.song
    val onDark = ambient.current.meanLuma < 0.55f
    val text = if (onDark) Color.White else Color.Black

    Box(modifier.fillMaxSize()) {
        AmbientGradient(palette = ambient, enabled = ambientEnabled, modifier = Modifier.fillMaxSize())
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = AppTokens.space24)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(AppTokens.space32))
            BasicText(
                song.title,
                style = look.titleLarge.copy(color = text),
                modifier = Modifier.fillMaxWidth(),
            )
            BasicText(
                song.artist,
                style = look.rowSub.copy(
                    color = text.copy(alpha = 0.7f),
                    textAlign = TextAlign.Start,
                ),
                modifier = Modifier.fillMaxWidth().padding(bottom = AppTokens.space24),
            )
            BasicText(
                "Lyrics are not available for this song yet.",
                style = look.body.copy(color = text.copy(alpha = 0.8f)),
            )
            Spacer(Modifier.height(AppTokens.space8))
            BasicText(
                "When a lyrics source is added, lines will appear here over this gradient.",
                style = look.rowSub.copy(color = text.copy(alpha = 0.6f)),
            )
            Spacer(Modifier.height(AppTokens.space40))
        }
    }
}

/** Plain close button for the full-screen lyrics surface. */
@Composable
fun LyricsCloseButton(onClose: () -> Unit) {
    val look = LocalLook.current
    Box(
        Modifier
            .size(AppTokens.minTouch)
            .plainClickable(label = "Close lyrics", onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Image(
            imageVector = com.spike.glass.app.icons.AppIcons.ChevronDown,
            contentDescription = null,
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(look.primary),
            modifier = Modifier.size(24.dp),
        )
    }
}
