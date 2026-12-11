package com.spike.glass.design.player

import com.spike.glass.design.tokens.DesignTokens

/** Visual tuning points for the phone-verdict Now Playing fixes. */
object NowPlayingVisualTokens {
    /** Open user decision: safe default that dims without deleting any page content. */
    const val PAUSED_PAGE_DIM_ALPHA: Float = 0.75f

    /** Critically damped Liquidum-style dim spring; settles in about 0.4 seconds at 60 Hz. */
    const val PAUSE_DIM_RESPONSE_SECONDS: Double = 0.20
    const val PAUSE_DIM_DAMPING_RATIO: Double = 1.15

    // Existing spacing-scale tokens; these reposition only and do not resize/re-style the artwork.
    const val TITLE_BLOCK_TOP_PADDING_DP: Float = DesignTokens.SPACE_MD_DP
    const val COVER_CARD_LIFT_DP: Float = DesignTokens.SPACE_SM_DP
    const val CAPSULE_TO_BOTTOM_BUTTONS_GAP_DP: Float = DesignTokens.SPACE_LG_DP
}

object NowPlayingVisualMath {
    const val NOW_PLAYING_VISIBLE_THRESHOLD: Float = 0.001f

    fun isMiniPlayerHaloActive(transitionProgress: Float): Boolean =
        transitionProgress <= NOW_PLAYING_VISIBLE_THRESHOLD

    fun pauseDimOverlayAlpha(dimFactor: Float, transitionProgress: Float): Float =
        dimFactor.coerceIn(0f, NowPlayingVisualTokens.PAUSED_PAGE_DIM_ALPHA) *
            transitionProgress.coerceIn(0f, 1f)

    fun shouldAnimateHalo(
        hasHaloBackdrop: Boolean,
        isPlaying: Boolean,
        reduceMotion: Boolean,
        isForeground: Boolean,
        transitionProgress: Float,
    ): Boolean = hasHaloBackdrop && isPlaying && !reduceMotion && isForeground &&
        transitionProgress > NOW_PLAYING_VISIBLE_THRESHOLD
}
