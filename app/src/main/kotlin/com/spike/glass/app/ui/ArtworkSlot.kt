package com.spike.glass.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import com.spike.glass.app.ambient.AmbientGradient
import com.spike.glass.app.ambient.AmbientState
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook

/**
 * One slot that shows artwork or, when the song has none, the **ambient
 * gradient** in its place. This is the only artwork fallback in the app, so
 * the gradient appears exactly where nothing is being copied (master prompt,
 * Phase 4) and never behind rows or the dock.
 */
@Composable
fun ArtworkSlot(
    cover: ImageBitmap?,
    modifier: Modifier = Modifier,
    ambient: AmbientState? = null,
    ambientEnabled: Boolean = true,
    corner: androidx.compose.ui.unit.Dp = AppTokens.radiusXS,
) {
    if (cover != null) {
        Image(
            bitmap = cover,
            contentDescription = null,
            modifier = modifier.clip(RoundedCornerShape(corner)),
        )
        return
    }
    Box(modifier.clip(RoundedCornerShape(corner)), contentAlignment = Alignment.Center) {
        if (ambient != null) {
            AmbientGradient(palette = ambient, enabled = ambientEnabled, modifier = Modifier.fillMaxSize())
        } else {
            // No palette resolved yet (first frame of a fresh screen): a
            // neutral block, never a flash of an unrelated colour.
            Box(Modifier.fillMaxSize().background(LocalLook.current.group))
        }
        Image(
            imageVector = AppIcons.Songs,
            contentDescription = null,
            colorFilter = ColorFilter.tint(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.75f)),
            modifier = Modifier.size(AppTokens.glyphSmall),
        )
    }
}

/** Row-sized artwork: cover or neutral glyph, no gradient ticker in lists. */
@Composable
fun SongArtwork(cover: ImageBitmap?, look: com.spike.glass.app.theme.AppLook) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(AppTokens.radiusXS)).background(look.group),
        contentAlignment = Alignment.Center,
    ) {
        if (cover != null) {
            Image(bitmap = cover, contentDescription = null, modifier = Modifier.fillMaxSize())
        } else {
            Image(
                imageVector = AppIcons.Songs,
                contentDescription = null,
                colorFilter = ColorFilter.tint(look.secondary),
                modifier = Modifier.size(AppTokens.glyphSmall),
            )
        }
    }
}
