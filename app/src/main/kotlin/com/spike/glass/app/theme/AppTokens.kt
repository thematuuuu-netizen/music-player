package com.spike.glass.app.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Every dimension in the app UI. Screens use these; a literal `dp` outside a
 * token definition is a defect (`docs/design-tokens.md`).
 *
 * Spacing is a 4 pt base scale, radius is a five-step scale plus the capsule
 * shape, and [concentric] keeps nested corners parallel (inner = outer −
 * padding) so a card and its row never fight each other.
 */
@Immutable
object AppTokens {

    // ---- Spacing (4 pt base) ----
    val space2 = 2.dp
    val space4 = 4.dp
    val space6 = 6.dp
    val space8 = 8.dp
    val space12 = 12.dp
    val space16 = 16.dp
    val space20 = 20.dp
    val space24 = 24.dp
    val space32 = 32.dp
    val space40 = 40.dp

    /** Minimum touch target (Android accessibility). */
    val minTouch = 48.dp

    // ---- Radius ----
    val radiusXS = 6.dp
    val radiusS = 10.dp
    val radiusM = 12.dp
    val radiusL = 20.dp

    // ---- Layout ----
    /** Comfortable reading width on tablets; lists centre inside it. */
    val contentMaxWidth = 700.dp

    /** Compact viewport used by the showcase and the layout tests. */
    val compactWidth = 320.dp
    val compactHeight = 640.dp

    /** The reference viewport (POCO X6 Pro: 407×904 dp). Never hard-coded in screens. */
    val referenceWidth = 407.dp
    val referenceHeight = 904.dp

    /** Large reference viewport for the showcase. */
    val largeWidth = 412.dp
    val largeHeight = 1000.dp

    /**
     * Concentric corner rule: the inner radius of a nested surface is the
     * outer radius minus the padding between them, never below zero.
     */
    fun concentric(outer: Dp, padding: Dp): Dp {
        val inner = outer.value - padding.value
        return if (inner <= 0f) 0.dp else inner.dp
    }
}
