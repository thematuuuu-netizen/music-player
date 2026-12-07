package com.spike.glass.design.glass

import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop   // ⚠ پکیج تأییدنشده
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens

/**
 * V3: یک LayerBackdrop مشترک (capture صفحه‌ها).
 * داک: drawBackdrop با blur. قرص: فقط حین تعامل drawBackdrop با blur هم‌شعاع + lens روی
 * «همان» backdrop صفحه؛ exportedBackdrop/بک‌دراپ تو در تو عمداً استفاده نشده.
 * vibrancy، highlight و shadow تنظیم نشده‌اند؛ پیش‌فرض‌های کتابخانه می‌مانند.
 */
internal class BackdropBackend(
    private val backdrop: LayerBackdrop,
) : GlassBackend {

    override val variant = GlassVariant.V3
    override val usesBlur = true

    override fun glassSource(): Modifier = Modifier.layerBackdrop(backdrop)

    override fun dockSurface(spec: DockSurfaceSpec): Modifier {
        if (spec.blurRadius <= 0.dp) return Modifier.solidFill(spec.tint).topEdge(spec.edge)
        val radius = spec.blurRadius
        val tint = spec.tint
        return Modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = { blur(radius.toPx()) },
                onDrawSurface = { drawRect(tint) },
            )
            .topEdge(spec.edge)
    }

    override fun pillRest(spec: PillSpec): Modifier = pillRestModifier(spec)

    override fun pillActive(spec: PillSpec): Modifier? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val radius = spec.blurRadius
        val shape = spec.shape
        val fill = spec.fill
        return Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                blur(radius.toPx())
                lens(12.dp.toPx(), 24.dp.toPx())   // نقطه شروع بصری
            },
            onDrawSurface = { drawRect(fill) },
        )
    }
}
