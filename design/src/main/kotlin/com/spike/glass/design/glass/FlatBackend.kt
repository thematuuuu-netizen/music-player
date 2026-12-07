package com.spike.glass.design.glass

import androidx.compose.ui.Modifier

/** V0: بدون شیشه؛ سطح مات ساده. مبنای مقایسه. */
internal object FlatBackend : GlassBackend {
    override val variant = GlassVariant.V0
    override val usesBlur = false
    override fun glassSource(): Modifier = Modifier
    override fun dockSurface(spec: DockSurfaceSpec): Modifier =
        Modifier.solidFill(spec.flat).topEdge(spec.edge)
    override fun pillRest(spec: PillSpec): Modifier = pillRestModifier(spec)
    override fun pillActive(spec: PillSpec): Modifier? = null
}
