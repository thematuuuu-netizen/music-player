package com.spike.glass.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook

/**
 * iPhone-style large title that collapses into a compact title as the list
 * scrolls, and comes back on scroll-up.
 *
 * Cost: the caller owns one `derivedStateOf` over the scroll offsets (see
 * [rememberTitleCollapse]); this composable only reads the resulting 0…1
 * value in `graphicsLayer` translation/alpha. No relayout, no list
 * recomposition, no animation ticker — the scroll itself drives it.
 */
@Composable
fun BoxScope.CollapsingTitle(
    title: String,
    collapse: State<Float>,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    val barPx = with(LocalDensity.current) { AppTokens.barHeight.toPx() }
    Box(
        modifier
            .fillMaxWidth()
            .height(AppTokens.barHeight)
            .graphicsLayer {
                alpha = collapse.value
                translationY = (1f - collapse.value) * -barPx
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(title, style = look.rowTitle)
    }
}

/** Compact bar contents (leading/trailing slots keep the 48 dp targets). */
@Composable
fun CollapsingBar(
    title: String,
    collapse: State<Float>,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val look = LocalLook.current
    Row(
        modifier
            .fillMaxWidth()
            .height(AppTokens.barHeight)
            .graphicsLayer { alpha = collapse.value }
            .padding(horizontal = AppTokens.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) leading() else Spacer(Modifier.padding(AppTokens.space8))
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            BasicText(title, style = look.rowTitle)
        }
        if (trailing != null) trailing() else Spacer(Modifier.padding(AppTokens.space8))
    }
}

/**
 * Collapse driver for a list: 0 at the top, 1 once the first item has
 * scrolled by [distanceDp]. `derivedStateOf` means the derived value only
 * changes when the boolean band it reports changes, not on every pixel.
 */
@Composable
fun rememberTitleCollapse(scroll: LazyListState, distanceDp: Int = 44): State<Float> {
    val px = with(LocalDensity.current) { distanceDp.dp.toPx() }
    return androidx.compose.runtime.remember(scroll, px) {
        androidx.compose.runtime.derivedStateOf {
            if (scroll.firstVisibleItemIndex > 0) 1f
            else (scroll.firstVisibleItemScrollOffset / px).coerceIn(0f, 1f)
        }
    }
}
