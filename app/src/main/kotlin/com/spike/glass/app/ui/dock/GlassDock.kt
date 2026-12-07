package com.spike.glass.app.ui.dock

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.spike.glass.app.data.CoverPool
import com.spike.glass.app.theme.LocalLook
import com.spike.glass.app.ui.AppTab
import com.spike.glass.design.glass.GlassBackend
import com.spike.glass.design.glass.GlassWarmup
import com.spike.glass.design.glass.dockSpec
import com.spike.glass.design.glass.pillSpec
import com.spike.glass.design.quality.GlassRuntime
import com.spike.glass.design.quality.GlassTier
import com.spike.glass.design.quality.params

object DockMetrics {
    val MiniPlayerHeight = 56.dp
    val TabBarHeight = 56.dp
    val ContentHeight = MiniPlayerHeight + TabBarHeight   // بدون inset نوار ناوبری
}

internal val PillShape = RoundedCornerShape(percent = 50)

/**
 * داک: یک سطح بلور مشترک (DockSurface) پشت مینی‌پلیر و تب‌بار.
 * آیکن‌ها و متن‌ها روی سطح، شفاف و بدون پردازش جداگانه رسم می‌شوند.
 */
@Composable
fun GlassDock(
    backend: GlassBackend,
    runtime: GlassRuntime,
    covers: CoverPool,
    selected: AppTab,
    showLabels: Boolean,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth()) {
        if (runtime.profile.blurSupported) {
            key(backend) { DockWarmup(backend, Modifier.align(Alignment.BottomStart)) }
        }
        DockSurface(backend, runtime, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            MiniPlayer(covers, Modifier.fillMaxWidth().height(DockMetrics.MiniPlayerHeight))
            TabBar(backend, runtime, selected, showLabels, onSelect)
        }
    }
}

/**
 * تنها جایی که شعاع بلور و مات‌شدن انیمیت می‌شوند. recomposition حین انیمیشن فقط به همین Box محدود است.
 * tint ثابت است (از پالت)، نه از پس‌زمینه؛ فقط هنگام Matte نرم به رنگ مات می‌رود.
 */
@Composable
private fun DockSurface(backend: GlassBackend, runtime: GlassRuntime, modifier: Modifier) {
    val look = LocalLook.current
    val tier by runtime.tier
    val target = runtime.paramsFor(tier).blurRadius.value
    val blur by animateFloatAsState(target, tween(300), label = "dockBlur")
    val matte by animateFloatAsState(if (target <= 0f) 1f else 0f, tween(300), label = "dockMatte")
    val spec = look.glass.dockSpec(blur.dp, matte)
    val surface = remember(backend, spec) { backend.dockSurface(spec) }
    Box(modifier.then(surface))
}

@Composable
private fun DockWarmup(backend: GlassBackend, modifier: Modifier) {
    val look = LocalLook.current
    val warm = GlassTier.High.params(lensAllowed = true)
    val dock = remember(look, warm) { look.glass.dockSpec(warm.blurRadius) }
    // Lift=1 during warmup so V3 compiles the lens RenderEffect up front.
    val warmLift = remember { mutableFloatStateOf(1f) }
    val pill = remember(look, warm) {
        look.glass.pillSpec(PillShape, warm.blurRadius * 0.5f).copy(lift = warmLift)
    }
    GlassWarmup(backend, dock, pill, modifier = modifier)
}
