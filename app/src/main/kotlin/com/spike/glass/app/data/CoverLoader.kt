package com.spike.glass.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.spike.glass.design.player.PaletteColorMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.InputStream
import kotlin.math.max

/**
 * Unified downsampled artwork loader & palette extractor supporting:
 * 1) User per-song overrides (`COVERLESS_OVERRIDE = -1` -> Halo, `0..6` -> bundled covers),
 * 2) Real phone `MediaStore` / embedded audio artwork (`content://` URIs, cached & downsampled to `128/256/768px`),
 * 3) Bundled synthetic covers (`covers/cover-01..07.jpg`).
 *
 * Coverless tracks return `null` so the animated Halo fills their circular/square artwork slots.
 */
object CoverLoader {
    private val bitmapCache = LruCache<String, ImageBitmap>(48)
    private val missingArtCache = LruCache<String, Boolean>(256)
    private val paletteCache = LruCache<String, Triple<Long, Long, Long>>(32)

    const val COVERLESS_OVERRIDE = -1

    /** Resolved artwork descriptor so callers render either a bitmap or the coverless Halo cleanly. */
    data class CoverSource(
        val coverIndex: Int? = null,
        val artUri: String? = null,
        val fallbackContentUri: String? = null,
    ) {
        val hasArt: Boolean get() = coverIndex != null || artUri != null || fallbackContentUri != null
    }

    fun assetPath(coverIndex: Int): String {
        val clamped = coverIndex.coerceIn(0, COVER_COUNT - 1) + 1
        return "covers/cover-${clamped.toString().padStart(2, '0')}.jpg"
    }

    fun resolvedCoverIndex(song: Song, overrides: Map<Int, Int>): Int? {
        val ov = overrides[song.id]
        return when {
            ov == null -> song.coverIndex
            ov == COVERLESS_OVERRIDE -> null
            ov in 0 until COVER_COUNT -> ov
            else -> song.coverIndex
        }
    }

    fun resolvedTitle(song: Song, titleOverrides: Map<Int, String>): String =
        titleOverrides[song.id]?.takeIf { it.isNotBlank() } ?: song.title

    fun resolvedArtist(song: Song, artistOverrides: Map<Int, String>): String =
        artistOverrides[song.id]?.takeIf { it.isNotBlank() } ?: song.artist

    fun resolvedCoverSource(song: Song, overrides: Map<Int, Int>): CoverSource {
        val ov = overrides[song.id]
        if (ov == COVERLESS_OVERRIDE) return CoverSource()
        if (ov != null && ov in 0 until COVER_COUNT) return CoverSource(coverIndex = ov)
        return when {
            song.coverIndex != null -> CoverSource(coverIndex = song.coverIndex)
            song.albumArtUri != null || song.contentUri != null ->
                CoverSource(artUri = song.albumArtUri, fallbackContentUri = song.contentUri)
            else -> CoverSource()
        }
    }

    fun resolvedAlbumCoverSource(album: Album, songs: List<Song>, overrides: Map<Int, Int>): CoverSource {
        for (sid in album.songIds) {
            val song = songs.firstOrNull { it.id == sid } ?: continue
            val src = resolvedCoverSource(song, overrides)
            if (src.hasArt) return src
        }
        if (album.coverIndex != null) return CoverSource(coverIndex = album.coverIndex)
        if (album.albumArtUri != null) return CoverSource(artUri = album.albumArtUri)
        return CoverSource()
    }

    /** Legacy overload kept compatible with existing callers/tests. */
    fun resolvedAlbumCoverIndex(album: Album, songs: List<Song>, overrides: Map<Int, Int>): Int? {
        for (sid in album.songIds) {
            val song = songs.firstOrNull { it.id == sid } ?: continue
            val cov = resolvedCoverIndex(song, overrides)
            if (cov != null) return cov
        }
        return album.coverIndex
    }

    fun peekCachedBitmap(source: CoverSource, targetPx: Int = 192): ImageBitmap? {
        val bucket = bucketFor(targetPx)
        val key = if (source.coverIndex != null) {
            "asset:${source.coverIndex.coerceIn(0, COVER_COUNT - 1)}@$bucket"
        } else {
            val identity = "${source.artUri.orEmpty()}|${source.fallbackContentUri.orEmpty()}"
            if (identity == "|") return null
            "uri:$identity@$bucket"
        }
        return bitmapCache.get(key)
    }

    fun isKnownMissing(source: CoverSource): Boolean {
        if (source.coverIndex != null) return false
        val identity = "${source.artUri.orEmpty()}|${source.fallbackContentUri.orEmpty()}"
        return identity == "|" || missingArtCache.get(identity) == true
    }

    fun loadBitmap(context: Context, coverIndex: Int, targetPx: Int = 192): ImageBitmap? {
        val bucket = bucketFor(targetPx)
        val key = "asset:${coverIndex.coerceIn(0, COVER_COUNT - 1)}@$bucket"
        bitmapCache.get(key)?.let { return it }

        val bmp = decodeAssetBitmap(context, coverIndex, bucket) ?: return null
        val img = bmp.asImageBitmap()
        bitmapCache.put(key, img)
        return img
    }

    fun loadBitmap(context: Context, source: CoverSource, targetPx: Int = 192): ImageBitmap? {
        if (source.coverIndex != null) {
            return loadBitmap(context, source.coverIndex, targetPx)
        }
        if (source.artUri == null && source.fallbackContentUri == null) return null
        val bucket = bucketFor(targetPx)
        val identity = "${source.artUri.orEmpty()}|${source.fallbackContentUri.orEmpty()}"
        if (missingArtCache.get(identity) == true) return null
        val cacheKey = "uri:$identity@$bucket"
        bitmapCache.get(cacheKey)?.let { return it }

        val bmp = decodeUriBitmap(context, source.artUri, source.fallbackContentUri, bucket)
        if (bmp == null) {
            missingArtCache.put(identity, true)
            return null
        }
        val img = bmp.asImageBitmap()
        bitmapCache.put(cacheKey, img)
        return img
    }

    fun loadAndroidBitmap(context: Context, coverIndex: Int, targetPx: Int = 256): Bitmap? =
        decodeAssetBitmap(context, coverIndex, bucketFor(targetPx))

    /**
     * Extracts 3 representative colors (dominant, vibrant, muted) strictly from cover artwork pixels.
     * Computed once per artwork source and cached (`§6` / `§8`).
     */
    fun extractArtworkPaletteArgb(context: Context, source: CoverSource): Triple<Long, Long, Long>? {
        if (source.coverIndex != null) return extractArtworkPaletteArgb(context, source.coverIndex)
        val uriIdentity = "${source.artUri.orEmpty()}|${source.fallbackContentUri.orEmpty()}"
        if (uriIdentity == "|") return null
        val cacheKey = "uri:$uriIdentity"
        paletteCache.get(cacheKey)?.let { return it }

        val bmp = decodeUriBitmap(context, source.artUri, source.fallbackContentUri, 128) ?: return null
        val triple = computePaletteFromBitmap(bmp)
        paletteCache.put(cacheKey, triple)
        return triple
    }

    fun extractArtworkPaletteArgb(context: Context, coverIndex: Int): Triple<Long, Long, Long> {
        val idx = coverIndex.coerceIn(0, COVER_COUNT - 1)
        val cacheKey = "asset:$idx"
        paletteCache.get(cacheKey)?.let { return it }

        val bmp = decodeAssetBitmap(context, idx, 64)
            ?: return Triple(0xFF3A3A3CL, 0xFF5A5A60L, 0xFF222226L)

        val triple = computePaletteFromBitmap(bmp)
        paletteCache.put(cacheKey, triple)
        return triple
    }

    fun invalidateCaches() {
        bitmapCache.evictAll()
        missingArtCache.evictAll()
        paletteCache.evictAll()
    }

    private fun bucketFor(targetPx: Int): Int = when {
        targetPx <= 128 -> 128
        targetPx <= 256 -> 256
        else -> 768
    }

    private fun decodeAssetBitmap(context: Context, coverIndex: Int, bucket: Int): Bitmap? {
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

    private fun decodeUriBitmap(
        context: Context,
        artUriStr: String?,
        contentUriStr: String?,
        bucket: Int,
    ): Bitmap? {
        val appCtx = context.applicationContext
        val resolver = appCtx.contentResolver

        // 1. Prefer API 29+ system audio thumbnail on contentUri (reads embedded cover reliably)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && contentUriStr != null) {
            val thumb = runCatching {
                resolver.loadThumbnail(Uri.parse(contentUriStr), Size(bucket, bucket), null)
            }.getOrNull()
            if (thumb != null) return thumb
        }

        // 2. Try MediaStore albumart URI stream with downsampling
        if (artUriStr != null) {
            val uri = Uri.parse(artUriStr)
            val streamBmp = runCatching {
                decodeDownsampledStream(
                    openStream = { resolver.openInputStream(uri) },
                    bucket = bucket,
                )
            }.getOrNull()
            if (streamBmp != null) return streamBmp
        }

        // 3. Fallback to embedded ID3/MP4/FLAC picture inside audio file via MediaMetadataRetriever
        if (contentUriStr != null) {
            val embeddedBytes = runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(appCtx, Uri.parse(contentUriStr))
                    retriever.embeddedPicture
                } finally {
                    retriever.release()
                }
            }.getOrNull()
            if (embeddedBytes != null && embeddedBytes.isNotEmpty()) {
                return decodeDownsampledStream(
                    openStream = { ByteArrayInputStream(embeddedBytes) },
                    bucket = bucket,
                )
            }
        }
        return null
    }

    private fun decodeDownsampledStream(openStream: () -> InputStream?, bucket: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream()?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        val minDim = minOf(bounds.outWidth, bounds.outHeight)
        while (minDim / (sample * 2) >= bucket) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = max(1, sample) }
        return openStream()?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    private fun computePaletteFromBitmap(bmp: Bitmap): Triple<Long, Long, Long> {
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
        return Triple(dominant, vibrant, muted)
    }

    /** Deterministic rich gradient colors for coverless songs (used for crisp placeholders). */
    fun coverlessGradient(songId: Int): Pair<Color, Color> {
        // MediaStore IDs can be large; multiply in Double, then normalize before Compose HSL.
        val hueA = PaletteColorMath.hueFromSeed(songId, 47)
        val hueB = PaletteColorMath.wrapHueDegrees(hueA.toDouble() + 42.0)
        val first = PaletteColorMath.clampHsl(hueA, 0.42f, 0.36f)
        val second = PaletteColorMath.clampHsl(hueB, 0.50f, 0.24f)
        return Color.hsl(first.hueDegrees, first.saturation, first.lightness) to
            Color.hsl(second.hueDegrees, second.saturation, second.lightness)
    }

    /**
     * Resolves artwork on `Dispatchers.IO` on cache miss so scrolling lists of local files
     * never blocks the UI thread (`§2`), while returning LruCache hits synchronously on Frame 1.
     */
    @Composable
    fun rememberCoverBitmap(source: CoverSource, targetPx: Int = 192): ImageBitmap? {
        val context = LocalContext.current
        val initial = remember(source, targetPx) {
            if (source.hasArt) peekCachedBitmap(source, targetPx) else null
        }
        var resolved by remember(source, targetPx) { mutableStateOf(initial) }
        LaunchedEffect(source, targetPx) {
            if (resolved == null && source.hasArt && !isKnownMissing(source)) {
                resolved = withContext(Dispatchers.IO) {
                    loadBitmap(context, source, targetPx)
                }
            }
        }
        return resolved
    }

    @Composable
    fun rememberCoverPalette(source: CoverSource, enabled: Boolean): Triple<Long, Long, Long>? {
        val context = LocalContext.current
        val initial = remember(source, enabled) {
            if (!enabled) null
            else if (source.coverIndex != null) extractArtworkPaletteArgb(context, source.coverIndex)
            else {
                val uriIdentity = "${source.artUri.orEmpty()}|${source.fallbackContentUri.orEmpty()}"
                if (uriIdentity == "|") null else paletteCache.get("uri:$uriIdentity")
            }
        }
        var palette by remember(source, enabled) { mutableStateOf(initial) }
        LaunchedEffect(source, enabled) {
            if (enabled && palette == null && source.hasArt) {
                palette = withContext(Dispatchers.IO) {
                    extractArtworkPaletteArgb(context, source)
                }
            }
        }
        return palette
    }
}
