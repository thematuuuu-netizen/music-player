package com.spike.glass.design.glass

import androidx.compose.ui.Modifier

/** V4: سطح مات نیمه‌شفاف + خط لبه؛ فال‌بک سبک، بدون هیچ پاس بلور. */
internal object FrostedBackend : GlassBackend {
    override val variant = GlassVariant.V4
    override val usesBlur = false
    override fun glassSource(): Modifier = Modifier
    override fun dockSurface(spec: DockSurfaceSpec): Modifier =
        Modifier.solidFill(spec.frosted).topEdge(spec.edge)
    override fun pillRest(spec: PillSpec): Modifier = pillRestModifier(spec)
    override fun pillActive(spec: PillSpec): Modifier? = null
}
