package com.spike.glass.design.glass

import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
// امضاها با سورس tag 2.2.0 از chrisbanes/haze تطبیق داده شده‌اند (2026-12-07):
// HazeStyle در 2.2.0 وجود ندارد؛ HazeBlurStyle (DSL بلوک) جایگزین آن است.
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource

/**
 * V1: داک = hazeBlur مشترک؛ قرص = ساده.
 * V2: داک = همان hazeBlur مشترک؛ قرص = ساده در سکون و hazeGlass فقط حین تعامل (API 33+).
 * تفسیر V2 «Haze blur + Haze Glass» تصمیم من است و فرض می‌کند hazeGlass روی شیشه قرص کوچک
 * (نه کل داک) است تا پاس اضافه بزرگ نشود. هزینه‌اش را با بنچمارک بسنج.
 * رنگ tint را خودمان روی افکت می‌کشیم (HazeTint به‌کار نمی‌رود) تا ثابت بماند.
 */
internal class HazeBackend(
    override val variant: GlassVariant,
    private val state: HazeState,
) : GlassBackend {

    override val usesBlur = true

    override fun glassSource(): Modifier = Modifier.hazeSource(state)

    override fun dockSurface(spec: DockSurfaceSpec): Modifier {
        if (spec.blurRadius <= 0.dp) return Modifier.solidFill(spec.tint).topEdge(spec.edge)
        return Modifier
            .hazeBlur(
                input = HazeInput.Backdrop(state),
                // سبک باید remember/hoist شود؛ caller با remember(backend, spec) نگه می‌دارد.
                style = HazeBlurStyle {
                    blurRadius(spec.blurRadius)
                    noiseFactor(0f)
                },
                performanceMode = HazePerformanceMode.Default,
                expandLayerBounds = true,
            )
            .solidFill(spec.tint)   // بعد از افکت = روی بلور
            .topEdge(spec.edge)
    }

    override fun pillRest(spec: PillSpec): Modifier = pillRestModifier(spec)

    override fun pillActive(spec: PillSpec): Modifier? {
        if (variant != GlassVariant.V2 || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return Modifier
            .clip(spec.shape)
            .hazeGlass(input = HazeInput.Backdrop(state))
            .border(Dp.Hairline, spec.edge, spec.shape)
    }
}
