package com.spike.glass.design.selection

/**
 * Every constant of the liquidum selection system, with its source.
 *
 * Extracted from `.spike-refs/liquidum` (MIT © 2026 Mohammed AL-Samarraie)
 * — full table with line citations: `docs/liquidum-selection-values.md`.
 * **Nothing here is invented**; each value names the liquidum file it comes
 * from. Values not found in liquidum are reported in the doc's §10, not here.
 */
internal object SelectionValues {

    // ---- Geometry (liquidum physics.dart:37,41,49; tab_bar.dart:32-36) ----

    /** UIKit's gap between the platter's edge and its tabs' resting pills. */
    const val INSET = 4.0

    /** Lens outgrows the pill by this much on each side when lifted. */
    const val LIFT_OUTSET = 8.0

    /** Pressed platter swell: 3.55 % (physics.dart:185). */
    const val PRESSED_SCALE = 1.0355

    /** Area-preserving stretch coefficients (physics.dart:205-207). */
    const val STRETCH_PER_POINT = 2.77e-5
    const val STRETCH_PER_OUTSIDE_POINT = 8.2e-5
    const val DRIFT_PER_STRETCH = 1.075

    // ---- Springs: response (s) / damping ratio (physics.dart, spring.dart) ----

    /** Lens catch-up and settle (fitted to UIKit) — physics.dart:224-226. */
    const val CATCH_UP_RESPONSE = 0.405
    const val CATCH_UP_DAMPING = 0.85

    /** Trailing anchor used for flex velocity — physics.dart:232-233. */
    const val TRAIL_RESPONSE = 0.2618
    const val TRAIL_DAMPING = 0.75
    const val TRAIL_DELAY_SEC = 0.008

    /** Platter swell (up) / unswell (down) — physics.dart:186-193. */
    const val SWELL_STIFFNESS = 541.54208
    const val SWELL_DAMPING = 29.088821
    const val UNSWELL_STIFFNESS = 304.61742
    const val UNSWELL_DAMPING = 20.943951
    const val SPRING_TOLERANCE_SCALE = 1e-5

    /** Stretch follow — physics.dart:208-217. */
    const val STRETCH_RESPONSE = 0.314
    const val STRETCH_DAMPING = 1.0

    /** Lift (clear optics) — physics.dart:276-284 (response 0.25 s, critical). */
    const val LIFT_STIFFNESS = 631.654682
    const val LIFT_DAMPING = 50.265482

    /** Lens growth while hanging after a quick tap — physics.dart:290. */
    const val HANG_GROWTH_STIFFNESS = 157.91367

    // ---- Per-icon enlargement (Phase 2, liquidum behaviour) ----------------

    /**
     * How far the lens's influence reaches, in pill widths. An icon whose centre
     * is closer than this to the lens centre grows; past it the icon is at rest.
     *
     * Neighbours are **not** inside the falloff at rest: a five-tab row at
     * 360–420 dp has `spacing / pillWidth ≈ 0.87`, above 0.75, so only the tab
     * under the lens can grow, and the two neighbours join in only while a drag
     * carries the lens between them. That is the intended read — the wave has a
     * single crest, not a swell over half the row — but the earlier wording
     * claimed the opposite; corrected in the Phase-2 audit.
     */
    const val ICON_FALLOFF = 0.75

    /**
     * How much the capsule gives way when an icon is fully enlarged. 0.06 is
     * small on purpose: the pair must be visible as a counter-motion, but the
     * capsule is glass over a moving page and must not pulse like a button.
     */
    const val ICON_VS_CAPSULE = 0.06

    /** Press wash/glow rise & fall — physics.dart:313-314. */
    const val PRESS_RISE_RESPONSE = 0.181
    const val PRESS_RISE_DAMPING = 0.865
    const val PRESS_FALL_RESPONSE = 0.499
    const val PRESS_FALL_DAMPING = 1.0

    /** Glow spread — physics.dart:315. */
    const val SPREAD_RESPONSE = 0.53
    const val SPREAD_DAMPING = 0.96

    // ---- Timing (physics.dart) ----

    /** Lift starts this long after touch-down. */
    const val LIFT_DELAY_SEC = 0.015

    /** Lens waits this long before moving to a touch. */
    const val CATCH_UP_DELAY_SEC = 0.024

    /** A quick tap keeps the lens lifted this long after the finger leaves. */
    const val LENS_HANG_TIME_SEC = 0.22

    /** First step when the bar starts moving from rest. */
    const val FIRST_STEP_SEC = 1.0 / 120.0

    /** Spring stepping is split into slices of at most this long while flexing. */
    const val MAX_SLICE_SEC = 0.004

    /** Finger-velocity sample window (physics.dart tick). */
    const val VELOCITY_WINDOW_SEC = 0.05

    /** Touch times outside [now − this, now + 0.05] are dropped. */
    const val TOUCH_TIME_PAST_SEC = 0.1

    // ---- Fingertip glow (physics.dart:318-324) ----

    const val GLOW_DIAMETER = 93.0
    const val GLOW_BLUR = 46.5
    const val GLOW_OPACITY = 0.2845

    // ---- Soft-body flex (lens_flex.dart) ----

    /** Drift per unit m for the tab bar's lens (−14.8). */
    const val FLEX_DRIFT = -14.8

    // ---- Optics constants (shaders/backdrop.frag, lens_material.glsl) ----

    /** Lens warp displacement at full lift, and its height (pt). */
    const val WARP = 9.0
    const val WARP_HEIGHT = 36.0

    /** Material fade-in at 4× lift progress (kMaterialFade). */
    const val MATERIAL_FADE = 4.0

    /** Resting selection's extra blur (kRestBlur — radius 2 at quarter scale). */
    const val REST_BLUR = 2.22

    /** Frost: heavy sigma (tab_bar.dart:2111) + light ramp (backdrop.frag). */
    const val FROST_HEAVY_SIGMA = 2.9
    const val FROST_LIGHT_SIGMA = 0.46
    const val FROST_FULL_DEPTH = 31.0
    const val FROST_RAMP = 0.72
    const val FROST_INSET_PX = 2.0

    /** Reduce Transparency's heavy frost (tab_bar.dart:2116) — not used here. */
    const val REDUCED_FROST_SIGMA = 20.0

    // ---- Capsule / ovalization (tab_bar.dart:2409; field.dart) ----

    /** Blend of SDF normal toward the inscribed-ellipse normal. */
    const val OVALIZATION = 0.5
}
