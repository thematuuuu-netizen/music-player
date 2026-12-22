package com.spike.glass.design.tokens

import com.spike.glass.design.player.PaletteColorMath

/**
 * The ONE immutable coverless gradient spec (user rule, 2026-12-23): switching between
 * coverless songs must NOT change the gradient at all — zero dependence on song id,
 * title, uri, album, placeholder art, clock or seed. Future varied coverless colors
 * are a separate later phase (smooth, lagging selection); NOT implemented here.
 *
 * Values are the exact current orange values, lifted verbatim from their previous
 * homes so behaviour apart from the per-song variance is unchanged:
 * - shader colors: `HaloConfig` defaults (`DesignTokens.kt` color0/1/2),
 * - capsule families/weights: NowPlayingScreen haloCapsuleFamilies (0.45/0.30/0.25),
 * - background dominant: NowPlayingScreen coverless target (0xFFDBBA95),
 * - thumb hues: CoverLoader.coverlessGradient base hue 47 (+42), sat/light pairs,
 * - NP brightness base 1.3 (`HaloConfig.brightness`, the `baseHaloBrightness` factor),
 * - fixed phase 0 (the halo clock's initial value; NP background halo is static).
 *
 * Real-cover songs never touch this spec: their palette/harmony path is unchanged.
 */
object CoverlessGradient {

    /** Canonical artwork key for every coverless source (single shared identity). */
    const val COVERLESS_KEY = "coverless"

    const val COLOR0_ARGB: Long = 0xFFFF5005L
    const val COLOR1_ARGB: Long = 0xFFDBBA95L
    const val COLOR2_ARGB: Long = 0xFFD0BCE1L

    /** NP capsule/background dominant for coverless (== [COLOR1_ARGB], as before). */
    const val BG_DOMINANT_ARGB: Long = COLOR1_ARGB

    /** Fixed NP-background halo phase — never keyed on song, never a clock read. */
    const val FIXED_PHASE: Float = 0f

    /** NP coverless halo brightness base (multiplied by section intensity at draw). */
    const val NP_BRIGHTNESS_BASE: Float = 1.3f

    /** Thumb gradient hues (the pre-fix seeded base 47 and 47+42), now constants. */
    const val THUMB_HUE_A: Float = 47f
    const val THUMB_HUE_B: Float = 89f
    const val THUMB_SAT_A: Float = 0.42f
    const val THUMB_LIGHT_A: Float = 0.36f
    const val THUMB_SAT_B: Float = 0.50f
    const val THUMB_LIGHT_B: Float = 0.24f

    /** NP capsule harmony families for coverless (exact previous literals/weights). */
    val families: List<PaletteColorMath.CapsuleHueFamily> = listOf(
        PaletteColorMath.CapsuleHueFamily(COLOR0_ARGB, 0.45f),
        PaletteColorMath.CapsuleHueFamily(COLOR1_ARGB, 0.30f),
        PaletteColorMath.CapsuleHueFamily(COLOR2_ARGB, 0.25f),
    )

    /** Immutable spec snapshot — identical for every coverless song, by construction. */
    data class Spec(
        val key: String = COVERLESS_KEY,
        val color0Argb: Long = COLOR0_ARGB,
        val color1Argb: Long = COLOR1_ARGB,
        val color2Argb: Long = COLOR2_ARGB,
        val bgDominantArgb: Long = BG_DOMINANT_ARGB,
        val families: List<PaletteColorMath.CapsuleHueFamily> = CoverlessGradient.families,
        val fixedPhase: Float = FIXED_PHASE,
        val npBrightnessBase: Float = NP_BRIGHTNESS_BASE,
        val thumbHueA: Float = THUMB_HUE_A,
        val thumbHueB: Float = THUMB_HUE_B,
        val thumbSatA: Float = THUMB_SAT_A,
        val thumbLightA: Float = THUMB_LIGHT_A,
        val thumbSatB: Float = THUMB_SAT_B,
        val thumbLightB: Float = THUMB_LIGHT_B,
    )

    val spec: Spec = Spec()

    /**
     * Canonical artwork key: a real cover keeps its own identity; everything coverless
     * (no art, or terminally-missing art) collapses to the single [COVERLESS_KEY].
     * Placeholder/generated art is never a cover identity — callers pass null for it.
     */
    fun canonicalKey(coverIdentity: String?): String = coverIdentity ?: COVERLESS_KEY

    /**
     * Pure artwork classification (the exact function the app's CoverLoader delegates
     * to): no art at all, or terminally-missing art, is coverless — URI existence alone
     * is NOT artwork. A local file with no embedded art therefore takes the fixed
     * coverless path, independent of playback history.
     */
    fun artworkKey(hasArt: Boolean, knownMissing: Boolean, coverIdentity: String?): String =
        if (!hasArt || knownMissing) COVERLESS_KEY else canonicalKey(coverIdentity)

    fun isCoverless(key: String): Boolean = key == COVERLESS_KEY

    /** The fixed spec for a coverless key; null for real-cover keys (palette path). */
    fun specFor(key: String): Spec? = if (isCoverless(key)) spec else null

    /**
     * Palette discipline in one place: coverless returns the fixed [spec] and NEVER
     * invokes [computeCoverPalette]; a real cover invokes it exactly once. Kept pure
     * (no Android types) so the unit test can count palette computations directly.
     */
    fun <T> coverlessOrCompute(key: String, computeCoverPalette: () -> T): Any? =
        if (isCoverless(key)) spec else computeCoverPalette()

    /**
     * Mini-player halo inputs (2026-12-23 round 2): the coverless gradient keeps its
     * phase MOTION (continuous clock, option A) but carries NO per-song bass influence.
     * The previous live inputs (`bassBrightnessMultiplier` / `bassEnergyNormalized`)
     * varied with each song's (synthetic) bass analysis and altered the shader colour
     * spread (`AgslShaders` strengthVal/bandVal) — removed for coverless only. Covered
     * songs pass their live values through byte-for-byte (the halo surface isn't even
     * composed once a cover bitmap exists, so this only matters while art is absent).
     */
    fun miniBrightness(coverless: Boolean, liveBrightness: Float): Float =
        if (coverless) NP_BRIGHTNESS_BASE else liveBrightness

    fun miniBassLift(coverless: Boolean, liveBassLift: Float): Float =
        if (coverless) 0f else liveBassLift
}
