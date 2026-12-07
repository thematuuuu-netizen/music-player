package com.spike.glass.app.ui.dock

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.spike.glass.app.theme.AppLook
import com.spike.glass.app.theme.LocalLook
import com.spike.glass.app.ui.AppTab
import com.spike.glass.design.glass.GlassBackend
import com.spike.glass.design.glass.pillSpec
import com.spike.glass.design.quality.GlassRuntime
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * تب‌بار آیکونی. ارتفاع همیشه TabBarHeight است؛ لیبل فقط داخل همین ارتفاع و وسط‌چین می‌شود.
 * لمس/درگ با یک pointerInput روی کل نوار؛ TalkBack از semantics.onClick هر تب استفاده می‌کند.
 * هر slot حداقل ۴۸dp در ۵۶dp است.
 */
@Composable
fun TabBar(
    backend: GlassBackend,
    runtime: GlassRuntime,
    selected: AppTab,
    showLabels: Boolean,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    val tabs = AppTab.entries
    val count = tabs.size
    val pill = remember { PillState(selected.ordinal) }
    val scope = rememberCoroutineScope()
    val currentOnSelect by rememberUpdatedState(onSelect)

    LaunchedEffect(selected) { pill.moveTo(selected.ordinal) }

    Box(
        modifier
            .fillMaxWidth()
            .height(DockMetrics.TabBarHeight)
            .onSizeChanged { pill.widthPx = it.width.toFloat() }
            .selectableGroup()
            .pointerInput(count) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val slot = size.width.toFloat() / count
                    val slop = viewConfiguration.touchSlop
                    pill.pressed = true
                    var dragged = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        val x = change.position.x
                        if (!change.pressed) break
                        if (!dragged && abs(x - down.position.x) > slop) dragged = true
                        if (dragged) {
                            change.consume()
                            pill.drag(x / slot - 0.5f, count - 1)
                        }
                    }
                    val target = (if (dragged) pill.dragPosition.roundToInt() else (down.position.x / slot).toInt())
                        .coerceIn(0, count - 1)
                    // UNDISPATCHED: انتخاب و شروع انیمیشن در همان فریمِ رها کردن، پس لنز یک‌لحظه هم خاموش نمی‌شود.
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        currentOnSelect(tabs[target])
                        pill.moveTo(target)
                    }
                    pill.pressed = false
                }
            },
    ) {
        SelectionPill(pill, count, backend, runtime)
        Row(Modifier.fillMaxSize()) {
            tabs.forEach { tab ->
                TabItem(tab, tab == selected, showLabels, look) { currentOnSelect(it) }
            }
        }
    }
}

/**
 * قرص شیشه‌ای روی همان بلور مشترک داک. حرکت = فقط translationX در فاز draw.
 * فقط همین composable tier و lensActive را می‌خواند؛ تعویض سکون/لنز فقط Modifier قرص را عوض می‌کند.
 */
@Composable
private fun SelectionPill(pill: PillState, count: Int, backend: GlassBackend, runtime: GlassRuntime) {
    val look = LocalLook.current
    val tier by runtime.tier
    val params = runtime.paramsFor(tier)
    val spec = remember(look, params.blurRadius) { look.glass.pillSpec(PillShape, params.blurRadius * 0.5f) }
    val lensOn = params.lens && pill.lensActive
    val effect = remember(backend, spec, lensOn) {
        if (lensOn) backend.pillActive(spec) ?: backend.pillRest(spec) else backend.pillRest(spec)
    }
    Box(
        Modifier
            .fillMaxWidth(1f / count)
            .fillMaxHeight()
            .graphicsLayer { translationX = pill.displayPosition * (pill.widthPx / count) }
            .padding(horizontal = 6.dp, vertical = 7.dp)
            .then(effect),
    )
}

@Composable
private fun RowScope.TabItem(
    tab: AppTab,
    selected: Boolean,
    showLabels: Boolean,
    look: AppLook,
    onSelect: (AppTab) -> Unit,
) {
    val tint = if (selected) look.accent else look.secondary
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .testTag(tab.tag)
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = selected
                contentDescription = tab.label
                onClick(label = tab.label) { onSelect(tab); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                imageVector = tab.icon,
                contentDescription = null,
                colorFilter = ColorFilter.tint(tint),
                modifier = Modifier.size(26.dp),
            )
            if (showLabels) {
                BasicText(
                    text = tab.label,
                    style = if (selected) look.tabLabelSelected else look.tabLabel,
                    maxLines = 1,
                )
            }
        }
    }
}
