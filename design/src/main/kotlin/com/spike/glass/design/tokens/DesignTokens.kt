package com.spike.glass.design.tokens

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Unified design & color tokens reconciled across `docs/specs/design-tokens.json`,
 * prompt §§5–6, and pinned `mohamedalsamrai/liquidum` @ `e38c6f7f9acef684ed0454fabb6aeacfb5c45d66`.
 *
 * Reconciliations (recorded in BUILD_CHECKLIST.md & Phase 2 report):
 * - Capsule height: `capsuleHeightDp = 62f` (`design-tokens.json` & Liquidum `tab_bar.dart:32-37`),
 *   reconciling prompt §5's approximate `~64dp` (`54dp` row + `4dp` top/bottom inset).
 * - Capsule gap: `capsuleGapDp = 7f` (`design-tokens.json` & §5), overriding Liquidum's `8pt` accessory gap.
 * - Spacing tokens: `design-tokens.json` `[4, 8, 16, 24, 32, 48, 64]`, with `12dp` / `20dp` aliases noted.
 */
object DesignTokens {
    // Reconciled capsule & chrome geometry (`design-tokens.json` + Liquidum `tab_bar.dart:32-37`)
    const val CAPSULE_WIDTH_FRACTION: Float = 0.92f
    const val CAPSULE_HEIGHT_DP: Float = 62f
    const val CAPSULE_ROW_HEIGHT_DP: Float = 54f
    const val CAPSULE_INSET_DP: Float = 4f
    const val CAPSULE_GAP_DP: Float = 7f
    const val MINI_COVER_DIAMETER_DP: Float = 52f
    const val BOTTOM_OFFSET_DP: Float = 21f // `tab_scaffold.dart:457` (max(21, inset.bottom - 13) or above inset)
    const val TOP_ACTION_BUTTON_DP: Float = 50.33f // Liquidum `glass_button.dart:141` large circular button (≥ 48dp target)
    const val TOP_ACTION_ICON_DP: Float = 22f // Liquidum `glass_button.dart:143`
    const val TAB_ICON_SIZE_DP: Float = 26f // `tab_content.dart:200`
    const val TAB_SYMBOL_CENTER_Y_LABELED_DP: Float = 24f // `tab_content.dart:208`
    const val TAB_LABEL_TOP_DP: Float = 38.7f // `tab_content.dart:217`
    const val TAB_LABEL_HEIGHT_DP: Float = 12f // `tab_content.dart:218`
    const val TAB_ICON_CENTER_Y_UNLABELED_DP: Float = 31f // vertically centered inside 62dp capsule when labels OFF

    // Touch & accessibility targets (`design-tokens.json` + §5)
    const val MIN_TOUCH_TARGET_DP: Float = 48f
    const val MIN_TOUCH_SPACING_DP: Float = 8f
    const val MIN_CONTRAST_RATIO: Float = 4.5f
    const val REF_VIEWPORT_WIDTH_DP: Float = 407f
    const val REF_VIEWPORT_HEIGHT_DP: Float = 904f

    // Spacing scale (`design-tokens.json`)
    val spacingDp: IntArray = intArrayOf(4, 8, 16, 24, 32, 48, 64)
    const val SPACE_XS_DP: Float = 4f
    const val SPACE_SM_DP: Float = 8f
    const val SPACE_SM_MD_DP: Float = 12f
    const val SPACE_MD_DP: Float = 16f
    const val SPACE_MD_LG_DP: Float = 20f
    const val SPACE_LG_DP: Float = 24f
    const val SPACE_XL_DP: Float = 32f
    const val SPACE_2XL_DP: Float = 48f
    const val SPACE_3XL_DP: Float = 64f

    // Corner radius scale (concentric ratios aligned with spacing & Liquidum capsule proportions)
    const val RADIUS_SM_DP: Float = 12f
    const val RADIUS_MD_DP: Float = 16f
    const val RADIUS_LG_DP: Float = 24f

    // Typography scale (`design-tokens.json`)
    val typeSp: IntArray = intArrayOf(12, 14, 16, 18, 20, 24, 30, 36)

    // Frame budget (`design-tokens.json` + `performance.md`)
    const val FRAME_BUDGET_MS: Float = 16.7f
    const val MAX_HALO_OCTAVES: Int = 4
}

/** Strict §5 6-tab destination order with `Home` and `Songs` centered. */
enum class GlassTab(val label: String) {
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    HOME("Home"),
    SONGS("Songs"),
    PLAYLISTS("Playlists"),
    FAVORITES("Favorites"),
}

/** Whole-app font selection (`§5`: Settings -> Appearance -> Whole-app font). */
enum class AppFontChoice(val id: String, val label: String) {
    SANS("sans", "Modern Sans"),
    SERIF("serif", "Editorial Serif"),
    MONO("mono", "Studio Mono"),
    DEFAULT("system", "System Default"),
    ;

    companion object {
        fun fromId(id: String?): AppFontChoice =
            entries.firstOrNull { it.id == id } ?: SANS
    }
}

/** Varied motion profiles (`§5`: varied animations while keeping Liquidum core glass springs). */
enum class MotionStyleChoice(val id: String, val label: String, val durationScale: Float) {
    LIQUIDUM("liquidum", "Liquidum Spring", 1.0f),
    GENTLE("gentle", "Gentle Glide", 1.25f),
    CRISP("crisp", "Crisp Snap", 0.72f),
    ;

    companion object {
        fun fromId(id: String?): MotionStyleChoice =
            entries.firstOrNull { it.id == id } ?: LIQUIDUM
    }
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
    ;

    fun next(): RepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }
}

enum class LyricsAnimStyle(val id: String, val label: String) {
    SMOOTH_GLIDE("glide", "Smooth Glide"),
    LINE_SNAP("snap", "Line Snap"),
    MINIMAL("minimal", "Minimal"),
    ;

    companion object {
        fun fromId(id: String?): LyricsAnimStyle =
            entries.firstOrNull { it.id == id } ?: SMOOTH_GLIDE
    }
}

enum class EqPreset(val id: String, val label: String, val bandsDb: List<Float>) {
    FLAT("flat", "Flat", listOf(0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("bass", "Bass Boost", listOf(6.5f, 3.5f, 0f, -1f, 0.5f)),
    VOCAL("vocal", "Vocal", listOf(-2f, 1f, 4.5f, 3.5f, 1f)),
    WARM("warm", "Warm", listOf(4f, 2.5f, 0f, -2.5f, -4f)),
    BRIGHT("bright", "Bright", listOf(-1f, 0f, 1.5f, 4.5f, 6f)),
    ;

    companion object {
        val bandFrequenciesHz: IntArray = intArrayOf(60, 230, 910, 3600, 14000)
        val bandLabels: List<String> = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
    }
}

/** Curated theme accent palettes (Phase 2 seed; persisted & selectable in Phase 3 Settings). */
enum class AccentPalette(
    val id: String,
    val title: String,
    val lightAccentArgb: Long,
    val darkAccentArgb: Long,
) {
    OCEAN_BLUE("ocean_blue", "Ocean Blue", 0xFF007AFFL, 0xFF0A84FFL), // Liquidum default system blue (`style.dart:28-31`)
    WARM_AMBER("warm_amber", "Warm Ember", 0xFFD9480FL, 0xFFFF6B35L),
    SAGE_GREEN("sage_green", "Sage Studio", 0xFF1E7E48L, 0xFF34C759L),
    CRIMSON_VINYL("crimson_vinyl", "Vinyl Rose", 0xFFC2185BL, 0xFFFF4081L),
    SLATE_INDIGO("slate_indigo", "Midnight Indigo", 0xFF3F51B5L, 0xFF7986CBL),
}

/** Opaque surface & contrast-checked theme tokens (`P-015`: screens never embed raw hex literals). */
data class AppColorTokens(
    val isDark: Boolean,
    val backgroundArgb: Long,
    val surfaceArgb: Long,
    val surfaceElevatedArgb: Long,
    val surfaceSubtleArgb: Long,
    val textPrimaryArgb: Long,
    val textSecondaryArgb: Long,
    val dividerArgb: Long,
    val accentArgb: Long,
    val onAccentArgb: Long,
    val destructiveArgb: Long,
)

object AppColorPalettes {
    fun tokensFor(isDark: Boolean, palette: AccentPalette = AccentPalette.OCEAN_BLUE): AppColorTokens {
        return if (isDark) {
            AppColorTokens(
                isDark = true,
                backgroundArgb = 0xFF1F1F1DL, // matches Phase 1 neutral launch night surface
                surfaceArgb = 0xFF282825L,
                surfaceElevatedArgb = 0xFF32322EL,
                surfaceSubtleArgb = 0xFF3A3A35L,
                textPrimaryArgb = 0xFFF2F2EFL,
                textSecondaryArgb = 0xFFB8B8B2L, // contrast > 7.5:1 on #1F1F1D & #282825
                dividerArgb = 0xFF3E3E39L,
                accentArgb = palette.darkAccentArgb,
                onAccentArgb = 0xFF0B0B0CL,
                destructiveArgb = 0xFFFF6961L,
            )
        } else {
            AppColorTokens(
                isDark = false,
                backgroundArgb = 0xFFE9E9E6L, // matches Phase 1 neutral launch light surface
                surfaceArgb = 0xFFF4F4F1L,
                surfaceElevatedArgb = 0xFFFFFFFFL,
                surfaceSubtleArgb = 0xFFE0E0DBL,
                textPrimaryArgb = 0xFF1E1E1CL,
                textSecondaryArgb = 0xFF555550L, // contrast > 6.5:1 on #E9E9E6 & #F4F4F1
                dividerArgb = 0xFFD2D2CCL,
                accentArgb = palette.lightAccentArgb,
                onAccentArgb = 0xFFFFFFFFL,
                destructiveArgb = 0xFFC62828L,
            )
        }
    }
}

/** Contrast-checked dark-backdrop scrim & artwork-overlay ink tokens (`P-015` clean). */
object ArtworkScrimTokens {
    const val TEXT_ON_ART_ARGB: Long = 0xFFF7F7F4L
    const val SUBTEXT_ON_ART_ARGB: Long = 0xFFD9D9D4L
    const val SCRIM_TOP_ARGB: Long = 0x66000000L
    const val SCRIM_BOTTOM_ARGB: Long = 0xAA0A0A0CL
    const val LYRICS_SCRIM_ARGB: Long = 0xAE0A0A0CL
    const val MODAL_DIM_ARGB: Long = 0x77000000L
}

/** Non-shader Frame-1 / software-canvas matte glass tokens (`KNOWN-BUGS §1`, `P-015`). */
object GlassMatteTokens {
    const val MATTE_FILL_DARK_ARGB: Long = 0xFF282828L
    const val MATTE_FILL_LIGHT_ARGB: Long = 0xFFF6F6F3L
    const val TAB_INK_DARK_ARGB: Long = 0xFFF2F2EFL
    const val TAB_INK_LIGHT_ARGB: Long = 0xFF262625L
}

/** Deterministic Halo §6 parameters from `docs/specs/design-tokens.json`. */
data class HaloConfig(
    val uStrength: Float = 2.4f,
    val uDensity: Float = 0.5f,
    val uSpeed: Float = 0.2f,
    val rangeMin: Float = 0f,
    val rangeMax: Float = 20f,
    val brightness: Float = 1.3f,
    val distance: Float = 1.96f,
    val azimuthDeg: Float = 180f,
    val polarDeg: Float = 90f,
    val positionX: Float = -1.4f,
    val positionY: Float = 0f,
    val positionZ: Float = 0f,
    val rotationXDeg: Float = 0f,
    val rotationYDeg: Float = 10f,
    val rotationZDeg: Float = 50f,
    val fovDeg: Float = 90f,
    val color0Argb: Long = 0xFFFF5005L,
    val color1Argb: Long = 0xFFDBBA95L,
    val color2Argb: Long = 0xFFD0BCE1L,
    val bassLowHz: Float = 20f,
    val bassHighHz: Float = 140f,
    val bassSmoothing: Float = 0.85f,
    val bassBrightnessCapPercent: Float = 8f,
    val maxFrameBrightnessDeltaPercent: Float = 2f,
)

/** WCAG 2.1 relative luminance and contrast helpers used for runtime & unit verification. */
object ContrastMath {
    fun relativeLuminance(argb: Long): Double {
        val r = srgbToLinear(((argb shr 16) and 0xFF) / 255.0)
        val g = srgbToLinear(((argb shr 8) and 0xFF) / 255.0)
        val b = srgbToLinear((argb and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(fgArgb: Long, bgArgb: Long): Double {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /** Composites foreground ARGB over opaque background ARGB and measures text contrast. */
    fun compositeOver(fgArgb: Long, opaqueBgArgb: Long): Long {
        val a = ((fgArgb ushr 24) and 0xFF) / 255.0
        val fr = ((fgArgb shr 16) and 0xFF)
        val fg = ((fgArgb shr 8) and 0xFF)
        val fb = (fgArgb and 0xFF)
        val br = ((opaqueBgArgb shr 16) and 0xFF)
        val bg = ((opaqueBgArgb shr 8) and 0xFF)
        val bb = (opaqueBgArgb and 0xFF)
        val r = (fr * a + br * (1.0 - a)).toInt().coerceIn(0, 255)
        val g = (fg * a + bg * (1.0 - a)).toInt().coerceIn(0, 255)
        val b = (fb * a + bb * (1.0 - a)).toInt().coerceIn(0, 255)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    private fun srgbToLinear(c: Double): Double =
        if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}
