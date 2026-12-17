package com.spike.glass.design.player

import com.spike.glass.design.tokens.HaloConfig

/** Current-generation tuner bounds. Recommendations come from shadergradient/SKILL.md. */
object GradientTuningRanges {
    const val STRENGTH_MIN = 0.01f
    const val STRENGTH_MAX = 16f
    const val DENSITY_MIN = 0.01f
    const val DENSITY_MAX = 8f
    const val SPEED_MIN = 0.01f
    const val SPEED_MAX = 0.4f
    const val DISTANCE_MIN = 0.01f
    const val DISTANCE_MAX = 100f
    const val FOV_MIN = 1f
    const val FOV_MAX = 179f
    const val POSITION_MIN = -20f
    const val POSITION_MAX = 20f
    const val ROTATION_MIN = -360f
    const val ROTATION_MAX = 360f
    const val BRIGHTNESS_MIN = 0f
    const val BRIGHTNESS_MAX = 4f
    const val GRAIN_MIN = 0f
    const val GRAIN_MAX = 1f
    const val ENVIRONMENT_MIN = 0f
    const val ENVIRONMENT_MAX = 4f
    const val BASS_GAIN_MIN = 0f
    const val BASS_GAIN_MAX = 4f
    const val UNIT_MIN = 0f
    const val UNIT_MAX = 1f

    const val STRENGTH_STEP = 0.01f
    const val DENSITY_STEP = 0.01f
    const val SPEED_STEP = 0.001f
    const val DISTANCE_STEP = 0.01f
    const val FOV_STEP = 0.1f
    const val POSITION_STEP = 0.01f
    const val ROTATION_STEP = 0.1f
    const val BRIGHTNESS_STEP = 0.01f
    const val GRAIN_STEP = 0.001f
    const val ENVIRONMENT_STEP = 0.01f
    const val BASS_GAIN_STEP = 0.01f
    const val UNIT_STEP = 0.001f
}

/** Values that are specific to one animated Halo canvas. Runtime phase and size remain live inputs. */
data class HaloGradientTuning(
    val color0Argb: Long = HaloConfig().color0Argb,
    val color1Argb: Long = HaloConfig().color1Argb,
    val color2Argb: Long = HaloConfig().color2Argb,
    val strength: Float = HaloConfig().uStrength,
    val density: Float = HaloConfig().uDensity,
    val speed: Float = HaloConfig().uSpeed,
    val distance: Float = HaloConfig().distance,
    val fovDeg: Float = HaloConfig().fovDeg,
    val positionX: Float = HaloConfig().positionX,
    val rotationZDeg: Float = HaloConfig().rotationZDeg,
    val brightness: Float = HaloConfig().brightness,
    val grainAmount: Float = DEFAULT_GRAIN_AMOUNT,
    val environmentAmount: Float = DEFAULT_ENVIRONMENT_AMOUNT,
    val bassLiftGain: Float = 1f,
    val pausedBrightness: Float = PauseColorMath.PAUSED_BRIGHTNESS,
) {
    fun sanitized(): HaloGradientTuning = copy(
        color0Argb = color0Argb and 0xFFFFFFFFL,
        color1Argb = color1Argb and 0xFFFFFFFFL,
        color2Argb = color2Argb and 0xFFFFFFFFL,
        strength = finite(strength, HaloConfig().uStrength).coerceIn(GradientTuningRanges.STRENGTH_MIN, GradientTuningRanges.STRENGTH_MAX),
        density = finite(density, HaloConfig().uDensity).coerceIn(GradientTuningRanges.DENSITY_MIN, GradientTuningRanges.DENSITY_MAX),
        speed = finite(speed, HaloConfig().uSpeed).coerceIn(GradientTuningRanges.SPEED_MIN, GradientTuningRanges.SPEED_MAX),
        distance = finite(distance, HaloConfig().distance).coerceIn(GradientTuningRanges.DISTANCE_MIN, GradientTuningRanges.DISTANCE_MAX),
        fovDeg = finite(fovDeg, HaloConfig().fovDeg).coerceIn(GradientTuningRanges.FOV_MIN, GradientTuningRanges.FOV_MAX),
        positionX = finite(positionX, HaloConfig().positionX).coerceIn(GradientTuningRanges.POSITION_MIN, GradientTuningRanges.POSITION_MAX),
        rotationZDeg = finite(rotationZDeg, HaloConfig().rotationZDeg).coerceIn(GradientTuningRanges.ROTATION_MIN, GradientTuningRanges.ROTATION_MAX),
        brightness = finite(brightness, HaloConfig().brightness).coerceIn(GradientTuningRanges.BRIGHTNESS_MIN, GradientTuningRanges.BRIGHTNESS_MAX),
        grainAmount = finite(grainAmount, DEFAULT_GRAIN_AMOUNT).coerceIn(GradientTuningRanges.GRAIN_MIN, GradientTuningRanges.GRAIN_MAX),
        environmentAmount = finite(environmentAmount, DEFAULT_ENVIRONMENT_AMOUNT).coerceIn(GradientTuningRanges.ENVIRONMENT_MIN, GradientTuningRanges.ENVIRONMENT_MAX),
        bassLiftGain = finite(bassLiftGain, 1f).coerceIn(GradientTuningRanges.BASS_GAIN_MIN, GradientTuningRanges.BASS_GAIN_MAX),
        pausedBrightness = unit(pausedBrightness, PauseColorMath.PAUSED_BRIGHTNESS),
    )

    fun toHaloConfig(): HaloConfig {
        val safe = sanitized()
        return HaloConfig(
            uStrength = safe.strength,
            uDensity = safe.density,
            uSpeed = safe.speed,
            brightness = safe.brightness,
            distance = safe.distance,
            fovDeg = safe.fovDeg,
            positionX = safe.positionX,
            rotationZDeg = safe.rotationZDeg,
            color0Argb = safe.color0Argb,
            color1Argb = safe.color1Argb,
            color2Argb = safe.color2Argb,
        )
    }

    internal fun fields(): List<String> = listOf(
        color0Argb.toString(), color1Argb.toString(), color2Argb.toString(),
        strength.toString(), density.toString(), speed.toString(), distance.toString(), fovDeg.toString(),
        positionX.toString(), rotationZDeg.toString(), brightness.toString(), grainAmount.toString(),
        environmentAmount.toString(), bassLiftGain.toString(), pausedBrightness.toString(),
    )

    companion object {
        const val DEFAULT_GRAIN_AMOUNT = 0.032f
        const val DEFAULT_ENVIRONMENT_AMOUNT = 0.28f

        internal fun fromFields(fields: List<String>): HaloGradientTuning {
            val d = HaloGradientTuning()
            fun fl(i: Int, fallback: Float) = fields.getOrNull(i)?.toFloatOrNull() ?: fallback
            fun lg(i: Int, fallback: Long) = fields.getOrNull(i)?.toLongOrNull() ?: fallback
            return HaloGradientTuning(
                color0Argb = lg(0, d.color0Argb), color1Argb = lg(1, d.color1Argb), color2Argb = lg(2, d.color2Argb),
                strength = fl(3, d.strength), density = fl(4, d.density), speed = fl(5, d.speed),
                distance = fl(6, d.distance), fovDeg = fl(7, d.fovDeg), positionX = fl(8, d.positionX),
                rotationZDeg = fl(9, d.rotationZDeg), brightness = fl(10, d.brightness), grainAmount = fl(11, d.grainAmount),
                environmentAmount = fl(12, d.environmentAmount), bassLiftGain = fl(13, d.bassLiftGain),
                pausedBrightness = fl(14, d.pausedBrightness),
            ).sanitized()
        }
    }
}

/** Cover-derived static background tuning; null color overrides retain extracted artwork colors. */
data class CoverPaletteGradientTuning(
    val topMixDark: Float = 0.22f, val topMixLight: Float = 0.42f,
    val middleMixDark: Float = 0.36f, val middleMixLight: Float = 0.58f,
    val bottomMixDark: Float = 0.74f, val bottomMixLight: Float = 0.78f,
    val topPosition: Float = 0f, val middlePosition: Float = 0.5f, val bottomPosition: Float = 1f,
    val pausedBrightness: Float = PauseColorMath.PAUSED_BRIGHTNESS,
    val startY: Float = 0f, val endY: Float = 1f,
    val topColorOverride: Long? = null, val middleColorOverride: Long? = null, val bottomColorOverride: Long? = null,
) {
    fun sanitized() = copy(
        topMixDark = unit(topMixDark, 0.22f), topMixLight = unit(topMixLight, 0.42f),
        middleMixDark = unit(middleMixDark, 0.36f), middleMixLight = unit(middleMixLight, 0.58f),
        bottomMixDark = unit(bottomMixDark, 0.74f), bottomMixLight = unit(bottomMixLight, 0.78f),
        topPosition = unit(topPosition, 0f), middlePosition = unit(middlePosition, 0.5f), bottomPosition = unit(bottomPosition, 1f),
        pausedBrightness = unit(pausedBrightness, PauseColorMath.PAUSED_BRIGHTNESS),
        startY = finite(startY, 0f).coerceIn(-20f, 20f), endY = finite(endY, 1f).coerceIn(-20f, 20f),
        topColorOverride = topColorOverride?.and(0xFFFFFFFFL),
        middleColorOverride = middleColorOverride?.and(0xFFFFFFFFL),
        bottomColorOverride = bottomColorOverride?.and(0xFFFFFFFFL),
    ).let { p ->
        val (top, middle, bottom) = orderedStops(p.topPosition, p.middlePosition, p.bottomPosition)
        val (_, start, _, end) = safeLine(0.5f, p.startY, 0.5f, p.endY)
        p.copy(topPosition = top, middlePosition = middle, bottomPosition = bottom, startY = start, endY = end)
    }

    internal fun fields() = listOf(
        topMixDark, topMixLight, middleMixDark, middleMixLight, bottomMixDark, bottomMixLight,
        topPosition, middlePosition, bottomPosition, pausedBrightness, startY, endY,
    ).map(Float::toString) + listOf(topColorOverride, middleColorOverride, bottomColorOverride).map(::colorField)

    companion object {
        internal fun fromFields(f: List<String>): CoverPaletteGradientTuning {
            val d = CoverPaletteGradientTuning()
            fun fl(i: Int, def: Float) = f.getOrNull(i)?.toFloatOrNull() ?: def
            return CoverPaletteGradientTuning(
                topMixDark = fl(0, d.topMixDark), topMixLight = fl(1, d.topMixLight),
                middleMixDark = fl(2, d.middleMixDark), middleMixLight = fl(3, d.middleMixLight),
                bottomMixDark = fl(4, d.bottomMixDark), bottomMixLight = fl(5, d.bottomMixLight),
                topPosition = fl(6, d.topPosition), middlePosition = fl(7, d.middlePosition),
                bottomPosition = fl(8, d.bottomPosition), pausedBrightness = fl(9, d.pausedBrightness),
                startY = fl(10, d.startY), endY = fl(11, d.endY),
                topColorOverride = parseColor(f.getOrNull(12)), middleColorOverride = parseColor(f.getOrNull(13)),
                bottomColorOverride = parseColor(f.getOrNull(14)),
            ).sanitized()
        }
    }
}

/** Theme-/state-specific scrim gradient tuning; optional colors preserve the current theme roles. */
data class ScrimGradientTuning(
    val darkTopHaloAlpha: Float = 0.85f, val darkTopCoverAlpha: Float = 0.42f,
    val lightTopHaloAlpha: Float = 0.46f, val lightTopCoverAlpha: Float = 0.22f,
    val darkBottomHaloAlpha: Float = 0.88f, val darkBottomCoverAlpha: Float = 0.48f,
    val lightBottomHaloAlpha: Float = 0.52f, val lightBottomCoverAlpha: Float = 0.26f,
    val topPosition: Float = 0f, val middlePosition: Float = 0.5f, val bottomPosition: Float = 1f,
    val startY: Float = 0f, val endY: Float = 1f,
    val darkTopColorOverride: Long? = null, val lightTopColorOverride: Long? = null,
    val darkBottomColorOverride: Long? = null, val lightBottomColorOverride: Long? = null,
    val middleColorArgb: Long = 0x00000000L,
) {
    fun sanitized() = copy(
        darkTopHaloAlpha = unit(darkTopHaloAlpha, 0.85f), darkTopCoverAlpha = unit(darkTopCoverAlpha, 0.42f),
        lightTopHaloAlpha = unit(lightTopHaloAlpha, 0.46f), lightTopCoverAlpha = unit(lightTopCoverAlpha, 0.22f),
        darkBottomHaloAlpha = unit(darkBottomHaloAlpha, 0.88f), darkBottomCoverAlpha = unit(darkBottomCoverAlpha, 0.48f),
        lightBottomHaloAlpha = unit(lightBottomHaloAlpha, 0.52f), lightBottomCoverAlpha = unit(lightBottomCoverAlpha, 0.26f),
        topPosition = unit(topPosition, 0f), middlePosition = unit(middlePosition, 0.5f), bottomPosition = unit(bottomPosition, 1f),
        startY = finite(startY, 0f).coerceIn(-20f, 20f), endY = finite(endY, 1f).coerceIn(-20f, 20f),
        darkTopColorOverride = darkTopColorOverride?.and(0xFFFFFFFFL), lightTopColorOverride = lightTopColorOverride?.and(0xFFFFFFFFL),
        darkBottomColorOverride = darkBottomColorOverride?.and(0xFFFFFFFFL), lightBottomColorOverride = lightBottomColorOverride?.and(0xFFFFFFFFL),
        middleColorArgb = middleColorArgb and 0xFFFFFFFFL,
    ).let { p ->
        val (top, middle, bottom) = orderedStops(p.topPosition, p.middlePosition, p.bottomPosition)
        val (_, start, _, end) = safeLine(0.5f, p.startY, 0.5f, p.endY)
        p.copy(topPosition = top, middlePosition = middle, bottomPosition = bottom, startY = start, endY = end)
    }

    internal fun fields() = listOf(
        darkTopHaloAlpha, darkTopCoverAlpha, lightTopHaloAlpha, lightTopCoverAlpha,
        darkBottomHaloAlpha, darkBottomCoverAlpha, lightBottomHaloAlpha, lightBottomCoverAlpha,
        topPosition, middlePosition, bottomPosition, startY, endY,
    ).map(Float::toString) + listOf(darkTopColorOverride, lightTopColorOverride, darkBottomColorOverride, lightBottomColorOverride).map(::colorField) + middleColorArgb.toString()

    companion object {
        internal fun fromFields(f: List<String>): ScrimGradientTuning {
            val d = ScrimGradientTuning()
            fun fl(i: Int, def: Float) = f.getOrNull(i)?.toFloatOrNull() ?: def
            return ScrimGradientTuning(
                darkTopHaloAlpha = fl(0, d.darkTopHaloAlpha), darkTopCoverAlpha = fl(1, d.darkTopCoverAlpha),
                lightTopHaloAlpha = fl(2, d.lightTopHaloAlpha), lightTopCoverAlpha = fl(3, d.lightTopCoverAlpha),
                darkBottomHaloAlpha = fl(4, d.darkBottomHaloAlpha), darkBottomCoverAlpha = fl(5, d.darkBottomCoverAlpha),
                lightBottomHaloAlpha = fl(6, d.lightBottomHaloAlpha), lightBottomCoverAlpha = fl(7, d.lightBottomCoverAlpha),
                topPosition = fl(8, d.topPosition), middlePosition = fl(9, d.middlePosition), bottomPosition = fl(10, d.bottomPosition),
                startY = fl(11, d.startY), endY = fl(12, d.endY),
                darkTopColorOverride = parseColor(f.getOrNull(13)), lightTopColorOverride = parseColor(f.getOrNull(14)),
                darkBottomColorOverride = parseColor(f.getOrNull(15)), lightBottomColorOverride = parseColor(f.getOrNull(16)),
                middleColorArgb = f.getOrNull(17)?.toLongOrNull() ?: d.middleColorArgb,
            ).sanitized()
        }
    }
}

/** Static linear placeholders; null endpoint overrides keep per-song/per-artist seeded colours. */
data class PlaceholderGradientTuning(
    val startColorOverride: Long? = null,
    val middleColorArgb: Long = HaloConfig().color0Argb,
    val middleAlpha: Float = 0.45f,
    val endColorOverride: Long? = null,
    val startPosition: Float = 0f, val middlePosition: Float = 0.5f, val endPosition: Float = 1f,
    val startX: Float = 0f, val startY: Float = 0f, val endX: Float = 1f, val endY: Float = 1f,
) {
    fun sanitized() = copy(
        startColorOverride = startColorOverride?.and(0xFFFFFFFFL), middleColorArgb = middleColorArgb and 0xFFFFFFFFL,
        middleAlpha = unit(middleAlpha, 0.45f), endColorOverride = endColorOverride?.and(0xFFFFFFFFL),
        startPosition = unit(startPosition, 0f), middlePosition = unit(middlePosition, 0.5f), endPosition = unit(endPosition, 1f),
        startX = finite(startX, 0f).coerceIn(-20f, 20f), startY = finite(startY, 0f).coerceIn(-20f, 20f),
        endX = finite(endX, 1f).coerceIn(-20f, 20f), endY = finite(endY, 1f).coerceIn(-20f, 20f),
    ).let { p ->
        val (start, middle, end) = orderedStops(p.startPosition, p.middlePosition, p.endPosition)
        val (sx, sy, ex, ey) = safeLine(p.startX, p.startY, p.endX, p.endY)
        p.copy(startPosition = start, middlePosition = middle, endPosition = end, startX = sx, startY = sy, endX = ex, endY = ey)
    }

    internal fun fields() = listOf(
        colorField(startColorOverride), middleColorArgb.toString(), middleAlpha.toString(), colorField(endColorOverride),
        startPosition.toString(), middlePosition.toString(), endPosition.toString(),
        startX.toString(), startY.toString(), endX.toString(), endY.toString(),
    )

    companion object {
        internal fun fromFields(f: List<String>): PlaceholderGradientTuning {
            val d = PlaceholderGradientTuning()
            fun fl(i: Int, def: Float) = f.getOrNull(i)?.toFloatOrNull() ?: def
            return PlaceholderGradientTuning(
                startColorOverride = parseColor(f.getOrNull(0)), middleColorArgb = f.getOrNull(1)?.toLongOrNull() ?: d.middleColorArgb,
                middleAlpha = fl(2, d.middleAlpha), endColorOverride = parseColor(f.getOrNull(3)),
                startPosition = fl(4, d.startPosition), middlePosition = fl(5, d.middlePosition), endPosition = fl(6, d.endPosition),
                startX = fl(7, d.startX), startY = fl(8, d.startY), endX = fl(9, d.endX), endY = fl(10, d.endY),
            ).sanitized()
        }
    }
}

/** Independent settings groups. Every group has its own reset and persistence record. */
data class GradientTuningSettings(
    val nowPlayingBackdrop: HaloGradientTuning = HaloGradientTuning(),
    val nowPlayingArtwork: HaloGradientTuning = HaloGradientTuning(),
    val miniPlayer: HaloGradientTuning = HaloGradientTuning(),
    val coverPalette: CoverPaletteGradientTuning = CoverPaletteGradientTuning(),
    val nowPlayingScrim: ScrimGradientTuning = ScrimGradientTuning(),
    val songAlbumPlaceholder: PlaceholderGradientTuning = PlaceholderGradientTuning(),
    val artistPlaceholder: PlaceholderGradientTuning = PlaceholderGradientTuning(),
) {
    fun sanitized() = copy(
        nowPlayingBackdrop = nowPlayingBackdrop.sanitized(), nowPlayingArtwork = nowPlayingArtwork.sanitized(),
        miniPlayer = miniPlayer.sanitized(), coverPalette = coverPalette.sanitized(),
        nowPlayingScrim = nowPlayingScrim.sanitized(), songAlbumPlaceholder = songAlbumPlaceholder.sanitized(),
        artistPlaceholder = artistPlaceholder.sanitized(),
    )

    fun encode(): String = listOf(
        "npBackdrop=${nowPlayingBackdrop.fields().joinToString(",")}",
        "npArtwork=${nowPlayingArtwork.fields().joinToString(",")}",
        "miniPlayer=${miniPlayer.fields().joinToString(",")}",
        "coverPalette=${coverPalette.fields().joinToString(",")}",
        "npScrim=${nowPlayingScrim.fields().joinToString(",")}",
        "songAlbum=${songAlbumPlaceholder.fields().joinToString(",")}",
        "artist=${artistPlaceholder.fields().joinToString(",")}",
    ).joinToString("\n")

    companion object {
        fun decode(raw: String?): GradientTuningSettings {
            if (raw.isNullOrBlank()) return GradientTuningSettings()
            val entries = raw.lineSequence().mapNotNull { line ->
                val split = line.indexOf('=')
                if (split <= 0) null else line.substring(0, split) to line.substring(split + 1).split(',')
            }.toMap()
            return GradientTuningSettings(
                nowPlayingBackdrop = HaloGradientTuning.fromFields(entries["npBackdrop"].orEmpty()),
                nowPlayingArtwork = HaloGradientTuning.fromFields(entries["npArtwork"].orEmpty()),
                miniPlayer = HaloGradientTuning.fromFields(entries["miniPlayer"].orEmpty()),
                coverPalette = CoverPaletteGradientTuning.fromFields(entries["coverPalette"].orEmpty()),
                nowPlayingScrim = ScrimGradientTuning.fromFields(entries["npScrim"].orEmpty()),
                songAlbumPlaceholder = PlaceholderGradientTuning.fromFields(entries["songAlbum"].orEmpty()),
                artistPlaceholder = PlaceholderGradientTuning.fromFields(entries["artist"].orEmpty()),
            ).sanitized()
        }
    }
}

private fun safeLine(startX: Float, startY: Float, endX: Float, endY: Float): List<Float> {
    if (startX == endX && startY == endY) {
        val adjustedY = if (endY < 20f) (endY + 0.01f).coerceAtMost(20f) else (endY - 0.01f).coerceAtLeast(-20f)
        return listOf(startX, startY, endX, adjustedY)
    }
    return listOf(startX, startY, endX, endY)
}

private fun orderedStops(firstValue: Float, middleValue: Float, lastValue: Float): Triple<Float, Float, Float> {
    val first = minOf(firstValue, lastValue).coerceIn(0f, 0.998f)
    val last = maxOf(firstValue, lastValue).coerceIn(first + 0.002f, 1f)
    val middle = middleValue.coerceIn(first + 0.001f, last - 0.001f)
    return Triple(first, middle, last)
}

private fun finite(value: Float, fallback: Float) = if (value.isFinite()) value else fallback
private fun unit(value: Float, fallback: Float) = finite(value, fallback).coerceIn(0f, 1f)
private fun colorField(value: Long?): String = value?.toString() ?: "-"
private fun parseColor(value: String?): Long? = value?.takeUnless { it == "-" }?.toLongOrNull()?.and(0xFFFFFFFFL)
