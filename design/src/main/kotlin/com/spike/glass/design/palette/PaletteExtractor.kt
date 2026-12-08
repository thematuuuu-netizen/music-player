package com.spike.glass.design.palette


/**
 * Pure palette extraction over a coarse subsample of artwork pixels.
 *
 * Design constraints (master prompt, Phase 4):
 *  - runs **once per song** on a small subsample (the caller downsamples the
 *    cover); it never touches full-resolution bitmaps;
 *  - deterministic: same pixels → same palette, so caching is trivial;
 *  - no Android types: the input is ARGB ints, so this is unit tested off
 *    device in `:design`.
 */
object PaletteExtractor {

    /**
     * @param argb a row-major subsample of the artwork (≤ 32×32 is plenty).
     */
    fun extract(argb: IntArray): AmbientPalette {
        if (argb.isEmpty()) return AmbientPalette.fallback(0)

        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var lumaSum = 0f

        // 12 hue buckets × 3 lightness bands keeps memory constant and gives
        // a stable "dominant" and "vibrant" without k-means iterations.
        val counts = IntArray(HUE_BUCKETS * LIGHT_BANDS)
        val hueSum = FloatArray(HUE_BUCKETS * LIGHT_BANDS)
        val satSum = FloatArray(HUE_BUCKETS * LIGHT_BANDS)
        val lightSum = FloatArray(HUE_BUCKETS * LIGHT_BANDS)

        for (p in argb) {
            if ((p ushr 24) < 8) continue // skip nearly transparent pixels
            val c = ArgbColor(p)
            sumR += (c.red * 255f).toLong()
            sumG += (c.green * 255f).toLong()
            sumB += (c.blue * 255f).toLong()
            val hsl = rgbToHsl(c)
            lumaSum += 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue

            val band = when {
                hsl[2] < 0.33f -> 0
                hsl[2] < 0.68f -> 1
                else -> 2
            }
            // Very desaturated pixels all land in bucket 0's hue = 0 but with
            // saturation ~0; the vibrant pick ignores them anyway.
            if (hsl[1] < 0.08f && band == 1) continue
            val bucket = (hsl[0] / 360f * HUE_BUCKETS).toInt().coerceIn(0, HUE_BUCKETS - 1) * LIGHT_BANDS + band
            counts[bucket]++
            hueSum[bucket] += hsl[0]
            satSum[bucket] += hsl[1]
            lightSum[bucket] += hsl[2]
        }

        val total = argb.size.coerceAtLeast(1)
        val meanLuma = (lumaSum / total).coerceIn(0f, 1f)
        if (counts.all { it == 0 }) return AmbientPalette.fallback(0)

        fun colorAt(bucket: Int, satScale: Float, lightTarget: Float?): ArgbColor {
            val n = counts[bucket].coerceAtLeast(1)
            val h = hueSum[bucket] / n
            val s = (satSum[bucket] / n * satScale).coerceIn(0.08f, 0.9f)
            val l = lightTarget ?: (lightSum[bucket] / n)
            return hsl(h, s, l)
        }

        // Dominant: the most populated bucket, pulled toward a mid tone so
        // large black/white areas do not dominate the gradient.
        val dominantBucket = counts.indices.maxByOrNull { counts[it] } ?: 0
        val dominant = colorAt(dominantBucket, satScale = 0.85f, lightTarget = 0.34f)

        // Vibrant: highest count × saturation², i.e. colourful AND present.
        val vibrantBucket = counts.indices.maxByOrNull { i ->
            counts[i] * (satSum[i] / counts[i].coerceAtLeast(1)).let { it * it } * 100f
        } ?: dominantBucket
        val vibrant = colorAt(vibrantBucket, satScale = 1.05f, lightTarget = 0.52f)

        // Muted: the artwork's average tone, desaturated and darkened.
        val avgR = (sumR / total).toFloat() / 255f
        val avgG = (sumG / total).toFloat() / 255f
        val avgB = (sumB / total).toFloat() / 255f
        val avgHsl = rgbToHsl(ArgbColor.of(avgR, avgG, avgB))
        val muted = hsl(avgHsl[0], (avgHsl[1] * 0.35f).coerceIn(0.05f, 0.3f), 0.30f)

        return AmbientPalette(
            dominant = dominant.toColor(),
            vibrant = vibrant.toColor(),
            muted = muted.toColor(),
            meanLuma = meanLuma,
        )
    }

    private const val HUE_BUCKETS = 12
    private const val LIGHT_BANDS = 3
}
