package com.spike.glass.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/**
 * Liquidum Liquid Morph geometry for the entry-only Now Playing transition. The layer is a
 * precomposed container: geometry is applied by the graphics layer, not by rebuilding its children.
 * The QWEA0 material remains its own existing AndroidView; no QWEA0 shape setter or capture is
 * updated per frame. Exit falls through to the base build's vertical page transition.
 */
internal fun Modifier.nowPlayingLiquidMorph(
    progress: Animatable<Float, *>,
    narrow: Animatable<Float, *>,
    verticalCenter: Animatable<Float, *>,
    sourceWindow: Rect?,
    rootWindow: Rect?,
    entryMorph: Boolean,
): Modifier = graphicsLayer {
    val p = progress.value
    if (!entryMorph || sourceWindow == null || rootWindow == null ||
        rootWindow.width <= 0f || rootWindow.height <= 0f || size.width <= 0f || size.height <= 0f
    ) {
        translationY = (1f - p.coerceIn(0f, 1f)) * size.height
        alpha = p.coerceIn(0f, 1f)
        scaleX = 1f
        scaleY = 1f
        clip = false
        return@graphicsLayer
    }

    val q = narrow.value.coerceIn(0f, 1f)
    val t = p.coerceIn(0f, 1.08f)
    val srcLeft = sourceWindow.left - rootWindow.left
    val srcTop = sourceWindow.top - rootWindow.top
    val srcWidth = sourceWindow.width
    val srcHeight = sourceWindow.height
    val srcCx = srcLeft + srcWidth / 2f
    val srcCy = srcTop + srcHeight / 2f
    val targetCx = size.width / 2f
    val targetCy = size.height / 2f

    // The paired source capsule is transformed by nowPlayingLiquidMorphSource() in the dock
    // layer: it contracts to sourceEnd and narrows with this same independent spring.

    // UIKit's platter begins as a circle half the source's height across, then grows to
    // its measured bounds. The independent vertical spring supplies the opening sag/kick.
    val k0 = (srcHeight / 2f) / size.width
    val menuScale = k0 + (1f - k0) * t
    val menuHeight = size.width + (size.height - size.width) * t
    val menuWidth = max(0f, size.width * menuScale)
    val morphHeight = max(0f, menuHeight * menuScale)
    val centerY = srcCy + (targetCy - srcCy) * verticalCenter.value

    scaleX = (menuWidth / size.width).coerceIn(0f, 1.12f)
    scaleY = (morphHeight / size.height).coerceIn(0f, 1.12f)
    translationX = srcCx + (targetCx - srcCx) * t - targetCx
    translationY = centerY - targetCy
    transformOrigin = TransformOrigin.Center

    // The menu remains circular through the early growth, then resolves to its UIKit corner
    // radius. Clipping is removed at the settled endpoint, restoring the exact base page shape.
    val radiusPx = min(
        min(menuWidth, morphHeight) / 2f,
        menuScale * (size.width / 2f + (34f - size.width / 2f) * t * t),
    ).coerceAtLeast(0f)
    shape = RoundedCornerShape((radiusPx / density).dp)
    clip = t < 0.999f
    alpha = t.coerceIn(0f, 1f)

}

/** Source capsule half of Liquid Morph, kept in the dock layer above the stationary tab bar. */
internal fun Modifier.nowPlayingLiquidMorphSource(
    progress: Animatable<Float, *>,
    narrow: Animatable<Float, *>,
    targetCenter: androidx.compose.ui.geometry.Offset,
    entryMorph: Boolean,
): Modifier = graphicsLayer {
    if (!entryMorph) return@graphicsLayer
    val p = progress.value.coerceIn(0f, 1f)
    val q = narrow.value.coerceIn(0f, 1f)
    val sourceScale = 1f + (0.25f - 1f) * p
    val sourceNarrowing = 1f + ((size.height / size.width.coerceAtLeast(1f)) - 1f) * q
    scaleX = (sourceScale * sourceNarrowing).coerceIn(0.01f, 1f)
    scaleY = sourceScale.coerceIn(0.01f, 1f)
    translationX = targetCenter.x * (0.25f * p)
    translationY = targetCenter.y * (0.25f * p)
    alpha = 1f - p
}
