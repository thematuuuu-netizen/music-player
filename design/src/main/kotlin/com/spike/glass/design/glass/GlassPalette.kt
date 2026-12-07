package com.spike.glass.design.glass

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp

/** رنگ‌ها ثابت‌اند؛ هیچ‌چیز هر فریم از پس‌زمینه محاسبه نمی‌شود. */
@Immutable
data class GlassPalette(
    val tint: Color,
    val flat: Color,
    val frosted: Color,
    val edge: Color,
    val pillFill: Color,
    val pillEdge: Color,
) {
    companion object {
        val Dark = GlassPalette(
            tint = Color(0x8C1C1C1E), flat = Color(0xFF1C1C1E), frosted = Color(0xE61C1C1E),
            edge = Color(0x1FFFFFFF), pillFill = Color(0x29FFFFFF), pillEdge = Color(0x33FFFFFF),
        )
        val Light = GlassPalette(
            tint = Color(0x8CF2F2F7), flat = Color(0xFFF2F2F7), frosted = Color(0xE6F2F2F7),
            edge = Color(0x1A000000), pillFill = Color(0x14000000), pillEdge = Color(0x1F000000),
        )
    }
}

/** matte ∈ [0,1]: برای محو شدن نرم به مات، tint به سمت flat می‌رود (بدون پرش ظاهری). */
fun GlassPalette.dockSpec(blurRadius: Dp, matte: Float = 0f): DockSurfaceSpec = DockSurfaceSpec(
    blurRadius = blurRadius,
    tint = lerp(tint, flat, matte.coerceIn(0f, 1f)),
    flat = flat,
    frosted = frosted,
    edge = edge,
)

fun GlassPalette.pillSpec(shape: Shape, blurRadius: Dp): PillSpec =
    PillSpec(shape = shape, fill = pillFill, edge = pillEdge, blurRadius = blurRadius)
