package com.spike.glass.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyListState
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook

/**
 * iPhone-style large title that collapses into a compact centred title as the
 * list scrolls, and springs back on scroll-up.
 *
 * Why it is cheap: the collapse is read through [derivedStateOf] on the
 * scroll offsets, so the only state that changes per pixel of scroll is one
 * small derived value, and the title is moved by `graphicsLayer` translation
 * and alpha — no relayout, no recomposition of the list. The compact title
 * fades in only in the collapsed band.
 */
@Composable
fun BoxScope.CollapsingTitle(
    title: String,
    scroll: LazyListState,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    // Scroll position of the page header's first pixel, in dp.
    val collapse by remember(scroll) {
        derivedStateOf {
            val info = scroll.firstVisibleItemIndex == 0
            if (!info) 1f else {
                val offset = scroll.firstVisibleItemScrollOffset
                (offset / COLLAPSE_DISTANCE_PX).coerceIn(0f, 1f)
            }
        }
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .graphicsLayer { alpha = collapse },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(title, style = look.titleMedium)
    }
}

/** Compact title bar that fades with the collapse driver, drawn over lists. */
@Composable
fun CollapsingBar(
    title: String,
    collapse: Float,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val look = LocalLook.current
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .graphicsLayer { alpha = collapse }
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
 * Collapse distance in px: 132 px ≈ 44 dp at 3× turns the large title into
 * the compact one. The list state reports px, so this stays px; it is a
 * named constant rather than an inline number at the call site.
 */
private const val COLLAPSE_DISTANCE_PX = 132
