package com.spike.glass.app.data

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap

/**
 * The single artwork source the screens read: the seven bundled covers plus
 * artist portraits, already square-cropped and display-sized by [CoverArt].
 *
 * This replaces the old procedural gradient stubs — the app now shows the
 * user's real default covers, and a song either has one of the seven or no
 * artwork at all (in which case the Halo gradient takes the slot).
 */
@Immutable
class CoverPool(
    val covers: List<ImageBitmap>,
    val avatars: List<ImageBitmap>,
) {
    /**
     * Cover by index. `null` and the `-1` sentinel both mean "no bundled
     * cover"; other values wrap into range.
     */
    fun cover(index: Int?): ImageBitmap? {
        if (index == null || index < 0 || covers.isEmpty()) return null
        return covers[index % covers.size]
    }

    /** Avatar by index; never null when the pool has images (it always does). */
    fun avatar(index: Int): ImageBitmap {
        val safe = if (avatars.isEmpty()) covers else avatars
        return safe[((index % safe.size) + safe.size) % safe.size]
    }
}

/**
 * Builds the pool once per process-wide asset set: the 7 bundled covers at
 * [displayPx], and artist portraits at the same decode (they are only shown as
 * small avatars).
 */
@androidx.compose.runtime.Composable
fun rememberCoverPool(displayPx: Int = DEFAULT_DISPLAY_PX): CoverPool {
    val art = rememberCoverArt(displayPx)
    return androidx.compose.runtime.remember(art) {
        CoverPool(covers = art.squares, avatars = art.squares)
    }
}
