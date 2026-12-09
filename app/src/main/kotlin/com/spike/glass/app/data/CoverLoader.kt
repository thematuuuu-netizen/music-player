package com.spike.glass.app.data

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.max

/**
 * Downsampled asset cover loader for the 7 bundled covers (`covers/cover-01..07.jpg`).
 * Keeps memory bounded (`LruCache`) and ensures thumbnails never decode full multi-MB images.
 */
object CoverLoader {
    private val cache = LruCache<String, ImageBitmap>(28)

    fun assetPath(coverIndex: Int): String {
        val clamped = coverIndex.coerceIn(0, COVER_COUNT - 1) + 1
        return "covers/cover-${clamped.toString().padStart(2, '0')}.jpg"
    }

    fun loadBitmap(context: Context, coverIndex: Int, targetPx: Int = 192): ImageBitmap? {
        val bucket = if (targetPx <= 256) 256 else 768
        val key = "${coverIndex.coerceIn(0, COVER_COUNT - 1)}@$bucket"
        cache.get(key)?.let { return it }

        val path = assetPath(coverIndex)
        val appCtx = context.applicationContext
        val decoded = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appCtx.assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }

            var sample = 1
            val minDim = minOf(bounds.outWidth, bounds.outHeight)
            while (minDim / (sample * 2) >= bucket) {
                sample *= 2
            }

            val opts = BitmapFactory.Options().apply { inSampleSize = max(1, sample) }
            appCtx.assets.open(path).use { BitmapFactory.decodeStream(it, null, opts) }
                ?.asImageBitmap()
        }.getOrNull()

        if (decoded != null) {
            cache.put(key, decoded)
        }
        return decoded
    }

    /** Deterministic rich gradient colors for coverless songs (used for crisp album/song placeholders). */
    fun coverlessGradient(songId: Int): Pair<Color, Color> {
        val hueA = ((songId * 47) % 360).toFloat()
        val hueB = (hueA + 42f) % 360f
        return Color.hsl(hueA, 0.42f, 0.36f) to Color.hsl(hueB, 0.50f, 0.24f)
    }
}
