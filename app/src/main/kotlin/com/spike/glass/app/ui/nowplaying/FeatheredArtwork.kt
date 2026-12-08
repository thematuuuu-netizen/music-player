package com.spike.glass.app.ui.nowplaying

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale

/**
 * The large cover with feathered edges: the artwork melts into the ambient
 * background instead of ending in a hard rectangle.
 *
 * Mechanism: ONE static mask — a vertical gradient for the top/bottom fade
 * and a horizontal gradient for the left/right fade, both used as
 * destination-in alpha. No shader, no per-frame work: the same [Image] is
 * drawn and masked each frame it is visible, and its contents never change
 * unless the track changes.
 */
@Composable
fun FeatheredArtwork(
    bitmap: ImageBitmap,
    modifier: Modifier = Modifier,
) {
    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val keep = Color.Black       // opaque mask = keep the pixel
                val fade = Color.Transparent // keeps nothing at the very edge
                // Edges: 0 → 12 % in is a fade, the rest is fully kept.
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to fade,
                        0.10f to keep,
                        0.88f to keep,
                        1f to fade,
                    ),
                    blendMode = BlendMode.DstIn,
                )
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to fade,
                        0.08f to keep,
                        0.92f to keep,
                        1f to fade,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
    )
}
