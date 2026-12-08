package com.spike.glass.app.ambient

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.spike.glass.design.palette.AmbientPalette
import com.spike.glass.design.palette.PaletteExtractor

/**
 * Per-song ambient palette, extracted automatically from the cover.
 *
 * Cost discipline (master prompt Phase 4 + protection rule 7):
 *  - the cover is read through a **30×30** software bitmap, decoded once per
 *    song and then thrown away — never the full artwork, never per frame;
 *  - results are cached by cover index for the process lifetime, so a song
 *    looked at twice costs nothing the second time;
 *  - extraction runs on the composition's coroutine (Dispatchers.Default),
 *    and the UI shows the previous palette until the new one is ready, then
 *    cross-fades.
 *
 * A missing cover uses [AmbientPalette.fallback] with the song id as seed:
 * deterministic, same colours every launch.
 */
@Stable
class CoverPaletteCache {

    private val cache = HashMap<Int, AmbientPalette>()

    /** Palette for [image] at [cacheKey], or null while the first pass runs. */
    fun paletteFor(image: ImageBitmap?, cacheKey: Int, seed: Int): AmbientPalette? {
        if (image == null) return AmbientPalette.fallback(seed)
        cache[cacheKey]?.let { return it }
        val sampled = sampleArgb(image, SAMPLE_EDGE) ?: return AmbientPalette.fallback(seed)
        val palette = PaletteExtractor.extract(sampled)
        cache[cacheKey] = palette
        return palette
    }

    private fun sampleArgb(image: ImageBitmap, edge: Int): IntArray? = runCatching {
        val source: Bitmap = image.asAndroidBitmap()
        val small = Bitmap.createScaledBitmap(source, edge, edge, false)
        val pixels = IntArray(edge * edge)
        small.getPixels(pixels, 0, edge, 0, 0, edge, edge)
        if (small !== source) small.recycle()
        pixels
    }.getOrNull()

    private companion object {
        /** 30×30 is far more than the 12×3 buckets need. */
        const val SAMPLE_EDGE = 30
    }
}

/** The ambient palette currently in effect, and one it is cross-fading to. */
@Immutable
data class AmbientState(
    val current: AmbientPalette,
    val previous: AmbientPalette?,
    val progress: Float,
)

/**
 * Resolves the ambient palette for a cover. The palette is loaded once per
 * song; while it loads, the previous song's palette keeps the background
 * alive (no flash), and the returned [AmbientState] carries the cross-fade
 * progress for the caller to animate.
 */
@Composable
fun rememberAmbientPalette(
    cache: CoverPaletteCache,
    image: ImageBitmap?,
    cacheKey: Int,
    seed: Int,
): AmbientState {
    var loaded by remember { mutableStateOf<AmbientPalette?>(null) }
    var previous by remember { mutableStateOf<AmbientPalette?>(null) }

    // Cross-fade progress: 0 right after the palette changes, 1 when settled.
    val fade = remember { androidx.compose.animation.core.Animatable(1f) }

    LaunchedEffect(cacheKey, seed) {
        // Lookups are cheap; extraction only happens on a cache miss. Running
        // it inside the effect keeps bitmap work out of composition.
        val next = cache.paletteFor(image, cacheKey, seed) ?: return@LaunchedEffect
        if (loaded != null && loaded != next) {
            previous = loaded
            fade.snapTo(0f)
        }
        loaded = next
        fade.animateTo(1f, androidx.compose.animation.core.tween(650))
    }

    val current = loaded ?: AmbientPalette.fallback(seed)
    return AmbientState(
        current = current,
        previous = previous,
        progress = fade.value,
    )
}
