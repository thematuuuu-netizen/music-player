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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.spike.glass.design.player.PaletteColorMath
import com.spike.glass.design.tokens.CoverlessGradient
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
    // Byte-sized (32 MB): the old entry-count cap of 48 allowed 48 x 768px bitmaps
    // (~113 MB) to accumulate while scrolling a large library.
    private val bitmapCache = object : LruCache<String, ImageBitmap>(32 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.asAndroidBitmap().byteCount / 1024).coerceAtLeast(1)
    }
    private val missingArtCache = LruCache<String, Boolean>(256)

    /**
     * Bumped whenever an artwork load terminally misses (or caches are invalidated).
     * Composables classifying cover-vs-coverless read this so a terminal miss flips them
     * to the coverless path on recomposition — a local file with no embedded art stops
     * being treated as covered (round-2 fix; previously nothing signalled the flip).
     */
    val coverMissingVersion = mutableIntStateOf(0)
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

    /**
     * Canonical artwork key for gradient/palette effects (user rule 2026-12-23): a real
     * cover keeps its identity; a coverless source — no art at all OR terminally-missing
     * art — collapses to the single [CoverlessGradient.COVERLESS_KEY]. Placeholder or
     * generated art never counts as a cover here: only a decodable real source identity
     * (asset index / uri pair that is not known-missing) produces a cover key.
     */
    fun artworkKey(source: CoverSource): String {
        val identity = when {
            source.coverIndex != null -> "asset:${source.coverIndex.coerceIn(0, COVER_COUNT - 1)}"
            source.hasArt -> "uri:${source.artUri.orEmpty()}|${source.fallbackContentUri.orEmpty()}"
            else -> null
        }
        // Delegates to the pure design classifier (unit-tested there): URI existence
        // alone is not artwork — terminally-missing art is coverless.
        return CoverlessGradient.artworkKey(source.hasArt, isKnownMissing(source), identity)
    }

    /** Usable real art right now: has a source AND it is not terminally missing. */
    fun hasUsableArt(source: CoverSource): Boolean =
        source.hasArt && !isKnownMissing(source)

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
            coverMissingVersion.intValue++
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
        // Coverless discipline: terminally-missing art never reaches decode/palette.
        if (isKnownMissing(source)) return null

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

    private val capsulePaletteCache =
        android.util.LruCache<String, List<PaletteColorMath.CapsuleHueFamily>>(64)

    /**
     * Extracts population-weighted OKLCH hue families strictly for inner capsule harmony.
     * Separate from [extractArtworkPaletteArgb] so background gradients remain unchanged.
     */
    fun extractCapsuleHueFamilies(
        context: Context,
        source: CoverSource,
    ): List<PaletteColorMath.CapsuleHueFamily>? {
        if (source.coverIndex != null) return extractCapsuleHueFamilies(context, source.coverIndex)
        val uriIdentity = "${source.artUri.orEmpty()}|${source.fallbackContentUri.orEmpty()}"
        if (uriIdentity == "|") return null
        val cacheKey = "uri:$uriIdentity"
        capsulePaletteCache.get(cacheKey)?.let { return it }
        // Coverless discipline: terminally-missing art never reaches decode/palette.
        if (isKnownMissing(source)) return null

        val bmp = decodeUriBitmap(context, source.artUri, source.fallbackContentUri, 128) ?: return null
        val families = computeCapsuleHueFamiliesFromBitmap(bmp)
        capsulePaletteCache.put(cacheKey, families)
        return families
    }

    fun extractCapsuleHueFamilies(
        context: Context,
        coverIndex: Int,
    ): List<PaletteColorMath.CapsuleHueFamily> {
        val idx = coverIndex.coerceIn(0, COVER_COUNT - 1)
        val cacheKey = "asset:$idx"
        capsulePaletteCache.get(cacheKey)?.let { return it }

        val bmp = decodeAssetBitmap(context, idx, 64) ?: return emptyList()
        val families = computeCapsuleHueFamiliesFromBitmap(bmp)
        capsulePaletteCache.put(cacheKey, families)
        return families
    }

    fun invalidateCaches() {
        bitmapCache.evictAll()
        missingArtCache.evictAll()
        coverMissingVersion.intValue++
        paletteCache.evictAll()
        capsulePaletteCache.evictAll()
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

    /**
     * Builds a 24-bin (15-degree) OKLCH hue histogram weighted by perceptual chroma x pixel area.
     * Ignores near-grey (C < 0.04), near-black (L < 0.14), and near-white (L > 0.92).
     * Merges adjacent bins (+/-15 deg) around each peak so split hues form one family.
     */
    private fun computeCapsuleHueFamiliesFromBitmap(bmp: Bitmap): List<PaletteColorMath.CapsuleHueFamily> {
        val binCount = 24
        val binWeight = FloatArray(binCount)
        val binR = DoubleArray(binCount)
        val binG = DoubleArray(binCount)
        val binB = DoubleArray(binCount)

        val w = bmp.width
        val h = bmp.height
        val stepX = max(1, w / 24)
        val stepY = max(1, h / 24)
        val invHalfW = 2f / max(1, w).toFloat()
        val invHalfH = 2f / max(1, h).toFloat()
        var y = 0
        while (y < h) {
            val ny = (y + stepY * 0.5f) * invHalfH - 1f
            val ny2 = ny * ny
            val absNy = if (ny < 0f) -ny else ny
            var x = 0
            while (x < w) {
                val p = bmp.getPixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val maxC = if (r >= g) (if (r >= b) r else b) else (if (g >= b) g else b)
                val minC = if (r <= g) (if (r <= b) r else b) else (if (g <= b) g else b)
                val isTypographyExtreme = maxC < 26 || (minC > 228 && (maxC - minC) < 18)
                if (!isTypographyExtreme) {
                    val argb = 0xFF000000L or (p.toLong() and 0xFFFFFFL)
                    val oklch = PaletteColorMath.argbToOklch(argb)
                    val hue = oklch.hueDegrees
                    val isCool = hue in 180f..305f
                    val minChroma = if (isCool) 0.02f else 0.035f
                    if (oklch.lightness in 0.16f..0.88f && oklch.chroma >= minChroma) {
                        val nx = (x + stepX * 0.5f) * invHalfW - 1f
                        val absNx = if (nx < 0f) -nx else nx
                        val r2 = nx * nx + ny2
                        val inCenterBox = absNx <= 0.45f && absNy <= 0.50f
                        val spatialWeight = when {
                            inCenterBox -> 0.30f
                            r2 >= 0.90f -> 1.80f
                            r2 >= 0.55f -> 1.45f
                            else -> 0.85f
                        }
                        val isVividWarm = (hue <= 68f || hue >= 325f) && oklch.chroma >= 0.09f
                        val chromaWeight = when {
                            isVividWarm -> oklch.chroma * 1.25f
                            isCool -> oklch.chroma * 1.15f + 0.015f
                            else -> oklch.chroma
                        }
                        val bin = (hue / 15f).toInt().coerceIn(0, binCount - 1)
                        val pxWeight = chromaWeight * spatialWeight
                        val pxWeightD = pxWeight.toDouble()
                        binWeight[bin] += pxWeight
                        binR[bin] += r * pxWeightD
                        binG[bin] += g * pxWeightD
                        binB[bin] += b * pxWeightD
                    }
                }
                x += stepX
            }
            y += stepY
        }

        val totalWeight = binWeight.sum()
        if (totalWeight <= 1e-5f) return emptyList()

        val active = BooleanArray(binCount) { binWeight[it] > 0f }
        val families = ArrayList<PaletteColorMath.CapsuleHueFamily>(4)
        repeat(4) {
            var peak = -1
            var peakWeight = 0f
            for (i in 0 until binCount) {
                if (active[i] && binWeight[i] > peakWeight) {
                    peakWeight = binWeight[i]
                    peak = i
                }
            }
            if (peak < 0) return@repeat
            val prev = (peak + binCount - 1) % binCount
            val next = (peak + 1) % binCount
            var famWeight = 0f
            var rSum = 0.0
            var gSum = 0.0
            var bSum = 0.0
            for (idx in intArrayOf(prev, peak, next)) {
                if (active[idx]) {
                    famWeight += binWeight[idx]
                    rSum += binR[idx]
                    gSum += binG[idx]
                    bSum += binB[idx]
                    active[idx] = false
                }
            }
            if (famWeight > 0f) {
                val avgR = (rSum / famWeight).toInt().coerceIn(0, 255)
                val avgG = (gSum / famWeight).toInt().coerceIn(0, 255)
                val avgB = (bSum / famWeight).toInt().coerceIn(0, 255)
                val repArgb = (0xFFL shl 24) or (avgR.toLong() shl 16) or (avgG.toLong() shl 8) or avgB.toLong()
                families.add(
                    PaletteColorMath.CapsuleHueFamily(
                        representativeArgb = repArgb,
                        weight = famWeight / totalWeight,
                    ),
                )
            }
        }
        return families.sortedByDescending { it.weight }
    }

    /**
     * Fixed coverless thumb gradient (user rule 2026-12-23): ONE pair for every coverless
     * song — the previous seeded-by-songId hues (`hueFromSeed(songId, 47)`, +42) made each
     * coverless song's gradient slightly different, which is exactly the regression being
     * removed. Same HSL->Color math and sat/light pairs as before; hues are now the fixed
     * [CoverlessGradient] constants (47 / 89). No seed parameter exists anymore.
     */
    fun coverlessGradient(): Pair<Color, Color> {
        val spec = CoverlessGradient.spec
        val first = PaletteColorMath.clampHsl(spec.thumbHueA, spec.thumbSatA, spec.thumbLightA)
        val second = PaletteColorMath.clampHsl(spec.thumbHueB, spec.thumbSatB, spec.thumbLightB)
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

    @Composable
    fun rememberCapsulePalette(
        source: CoverSource,
        enabled: Boolean,
    ): List<PaletteColorMath.CapsuleHueFamily>? {
        val context = LocalContext.current
        val initial = remember(source, enabled) {
            if (!enabled) null
            else if (source.coverIndex != null) extractCapsuleHueFamilies(context, source.coverIndex)
            else {
                val uriIdentity = "${source.artUri.orEmpty()}|${source.fallbackContentUri.orEmpty()}"
                if (uriIdentity == "|") null else capsulePaletteCache.get("uri:$uriIdentity")
            }
        }
        var families by remember(source, enabled) { mutableStateOf(initial) }
        LaunchedEffect(source, enabled) {
            if (enabled && families == null && source.hasArt) {
                families = withContext(Dispatchers.IO) {
                    extractCapsuleHueFamilies(context, source)
                }
            }
        }
        return families
    }
}
