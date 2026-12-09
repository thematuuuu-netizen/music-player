package com.spike.glass.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.max

/**
 * Downsampled asset cover loader for the 7 bundled covers (`covers/cover-01..07.jpg`).
 * Keeps memory bounded (`LruCache`), caches extracted artwork palettes (`§6`: derived strictly
 * from cover pixels), and resolves user cover overrides consistently across Songs/Albums/Dock.
 */
object CoverLoader {
    private val cache = LruCache<String, ImageBitmap>(28)
    private val paletteCache = LruCache<Int, Triple<Long, Long, Long>>(16)

    const val COVERLESS_OVERRIDE = -1

    fun assetPath(coverIndex: Int): String {
        val clamped = coverIndex.coerceIn(0, COVER_COUNT - 1) + 1
        return "covers/cover-${clamped.toString().padStart(2, '0')}.jpg"
    }

    /** Resolves effective cover index honoring user per-song overrides (`-1` = forced coverless Halo). */
    fun resolvedCoverIndex(song: Song, overrides: Map<Int, Int>): Int? {
        val ov = overrides[song.id]
        return when {
            ov == null -> song.coverIndex
            ov == COVERLESS_OVERRIDE -> null
            ov in 0 until COVER_COUNT -> ov
            else -> song.coverIndex
        }
    }

    /** Keeps album cover consistent with its first covered track override. */
    fun resolvedAlbumCoverIndex(album: Album, songs: List<Song>, overrides: Map<Int, Int>): Int? {
        for (sid in album.songIds) {
            val song = songs.getOrNull(sid) ?: continue
            val cov = resolvedCoverIndex(song, overrides)
            if (cov != null) return cov
        }
        return null
    }

    fun loadBitmap(context: Context, coverIndex: Int, targetPx: Int = 192): ImageBitmap? {
        val bucket = if (targetPx <= 256) 256 else 768
        val key = "${coverIndex.coerceIn(0, COVER_COUNT - 1)}@$bucket"
        cache.get(key)?.let { return it }

        val bmp = decodeAndroidBitmap(context, coverIndex, bucket) ?: return null
        val img = bmp.asImageBitmap()
        cache.put(key, img)
        return img
    }

    fun loadAndroidBitmap(context: Context, coverIndex: Int, targetPx: Int = 256): Bitmap? =
        decodeAndroidBitmap(context, coverIndex, if (targetPx <= 256) 256 else 768)

    private fun decodeAndroidBitmap(context: Context, coverIndex: Int, bucket: Int): Bitmap? {
        val path = assetPath(coverIndex)
        val appCtx = context.applicationContext
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appCtx.assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }

            var sample = 1
            val minDim = minOf(bounds.outWidth, bounds.outHeight)
            while (minDim / (sample * 2) >= bucket) {
                sample *= 2
            }

            val opts = BitmapFactory.Options().apply { inSampleSize = max(1, sample) }
            appCtx.assets.open(path).use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
    }

    /**
     * Extracts 3 representative colors (dominant, vibrant, muted) strictly from cover artwork pixels.
     * Computed once per cover and cached (`§6` / `KNOWN-BUGS §6`).
     */
    fun extractArtworkPaletteArgb(context: Context, coverIndex: Int): Triple<Long, Long, Long> {
        val idx = coverIndex.coerceIn(0, COVER_COUNT - 1)
        paletteCache.get(idx)?.let { return it }

        val bmp = decodeAndroidBitmap(context, idx, 64)
            ?: return Triple(0xFF3A3A3CL, 0xFF5A5A60L, 0xFF222226L)

        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L
        var maxSat = -1f
        var vibrantPixel = 0xFF5A5A60.toInt()
        var darkLum = 999f
        var mutedPixel = 0xFF222226.toInt()

        val w = bmp.width
        val h = bmp.height
        val stepX = max(1, w / 16)
        val stepY = max(1, h / 16)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val p = bmp.getPixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                rSum += r
                gSum += g
                bSum += b
                count++

                val maxC = maxOf(r, g, b) / 255f
                val minC = minOf(r, g, b) / 255f
                val sat = if (maxC > 0.01f) (maxC - minC) / maxC else 0f
                val lum = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
                if (sat > maxSat && lum in 0.14f..0.85f) {
                    maxSat = sat
                    vibrantPixel = p
                }
                if (lum in 0.08f..0.38f && lum < darkLum) {
                    darkLum = lum
                    mutedPixel = p
                }
                x += stepX
            }
            y += stepY
        }

        val avgR = if (count > 0) (rSum / count).toInt().coerceIn(0, 255) else 48
        val avgG = if (count > 0) (gSum / count).toInt().coerceIn(0, 255) else 48
        val avgB = if (count > 0) (bSum / count).toInt().coerceIn(0, 255) else 52
        val dominant = (0xFFL shl 24) or (avgR.toLong() shl 16) or (avgG.toLong() shl 8) or avgB.toLong()
        val vibrant = 0xFF000000L or (vibrantPixel.toLong() and 0xFFFFFFL)
        val muted = 0xFF000000L or (mutedPixel.toLong() and 0xFFFFFFL)
        val triple = Triple(dominant, vibrant, muted)
        paletteCache.put(idx, triple)
        return triple
    }

    /** Deterministic rich gradient colors for coverless songs (used for crisp album/song placeholders). */
    fun coverlessGradient(songId: Int): Pair<Color, Color> {
        val hueA = ((songId * 47) % 360).toFloat()
        val hueB = (hueA + 42f) % 360f
        return Color.hsl(hueA, 0.42f, 0.36f) to Color.hsl(hueB, 0.50f, 0.24f)
    }
}
