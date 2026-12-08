package com.spike.glass.app.ui.nowplaying

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * The responsive Now Playing formula (master prompt: "Responsive layout
 * formula"). Everything is a clamped fraction of the **available viewport**,
 * so compact, 407×904 and large phones keep the same proportions; nothing is
 * positioned against the POCO reference numbers.
 *
 * Anchors are two groups: the cover zone at the top and the controls stack at
 * the bottom above the safe inset. The space between them is what is left.
 */
@Immutable
data class NowPlayingLayout(
    /** Feathered artwork square, full-bleed width, clamped. */
    val cover: Dp,
    /** The glass play button's diameter. */
    val play: Dp,
    /** Secondary transport glyph size. */
    val transportIcon: Dp,
    /** Touch target around every transport glyph. */
    val touchTarget: Dp,
    /** Bottom glass row glyph size. */
    val rowIcon: Dp,
    /** Seek bar thumb diameter. */
    val seekThumb: Dp,
    /** Space between the cover zone and the title block. */
    val coverToTitle: Dp,
    /** Space between stacked control groups. */
    val groupGap: Dp,
    /** Horizontal margin of text and the bottom row. */
    val margin: Dp,
    /** Cover radius for the feathered mask (soft corners, not a hard square). */
    val coverRadius: Dp,
) {
    companion object {
        /**
         * Formula, evaluated against the real viewport (dp):
         *
         *  cover   = clamp(min(width, height·0.46), 240, width)      // ~46 % height
         *  play    = clamp(width·0.197, 64, 88)                       // 80 at 407 dp
         *  icons   = clamp(play·0.35, 22, 30)
         *  touch   = max(48, play·0.6)
         *  row     = clamp(play·0.30, 20, 26)
         *  thumb   = clamp(play·0.09, 6, 9)
         *  margin  = clamp(width·0.055, 16, 32)
         *
         * Vertical gaps use the token scale, clamped so short phones compress
         * first. The play button is 80 dp at the 407×904 reference, matching
         * the budget in the master prompt.
         */
        fun forViewport(width: Dp, height: Dp): NowPlayingLayout {
            val w = width.value
            val h = height.value
            val cover = min(min(w, h * 0.46f), w).coerceAtLeast(240f).dp
            val play = (w * 0.197f).coerceIn(64f, 88f).dp
            return NowPlayingLayout(
                cover = cover,
                play = play,
                transportIcon = (play.value * 0.35f).coerceIn(22f, 30f).dp,
                touchTarget = maxOf(48f, play.value * 0.6f).dp,
                rowIcon = (play.value * 0.30f).coerceIn(20f, 26f).dp,
                seekThumb = (play.value * 0.09f).coerceIn(6f, 9f).dp,
                coverToTitle = if (h < 700f) 12.dp else 20.dp,
                groupGap = if (h < 700f) 12.dp else 20.dp,
                margin = (w * 0.055f).coerceIn(16f, 32f).dp,
                coverRadius = (w * 0.06f).coerceIn(18f, 40f).dp,
            )
        }
    }
}
