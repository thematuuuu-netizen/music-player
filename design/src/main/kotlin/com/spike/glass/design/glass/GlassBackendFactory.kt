package com.spike.glass.design.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dev.chrisbanes.haze.rememberHazeState

/**
 * سوییچ واریانت. فقط state کتابخانه‌ی همان واریانت ساخته می‌شود؛
 * دو کتابخانه هرگز روی یک سطح ترکیب نمی‌شوند.
 */
@Composable
fun rememberGlassBackend(variant: GlassVariant): GlassBackend = when (variant) {
    GlassVariant.V0 -> FlatBackend
    GlassVariant.V4 -> FrostedBackend
    GlassVariant.V1, GlassVariant.V2 -> {
        val hazeState = rememberHazeState()
        remember(variant, hazeState) { HazeBackend(variant, hazeState) }
    }
    GlassVariant.V3 -> {
        val backdrop = rememberLayerBackdrop { drawContent() }
        // Pass 2's shared capture: the dock's frosted output, recorded once
        // per frame by dockSurface and read by the lens pill.
        val dockExport = rememberLayerBackdrop()
        remember(backdrop, dockExport) { BackdropBackend(backdrop, dockExport) }
    }
}
