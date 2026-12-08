package com.spike.glass.design.glass

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.spike.glass.design.selection.SelectionValues

/**
 * A liquidum platter: the dock capsules' material.
 *
 * Replaces the QWEA0 capsule. Same contract shape — a [Modifier] over one
 * shared capture, no third-party type in the public surface — but the optic
 * chain is liquidum's, transcribed in `docs/specs/liquidum-mapping.md` §2:
 *
 *   1. **Frost** — a heavy blur of the capture at σ [SelectionValues.FROST_HEAVY_SIGMA].
 *   2. **Inner refraction** — the capture pulled inward near the edge by
 *      `sag(depth, height)`, which is Kyant's `circleMap`: algebraically the same
 *      function (mapping doc §2.1), fed liquidum's warp constants.
 *   3. **Rim** — a 1 pt highlight from 45°.
 *
 * **This is a different look from QWEA0, by instruction.** QWEA0 blurred at a
 * 60 px radius (≈20 dp); liquidum frosts at σ 2.9. The capsule is therefore much
 * clearer than it was. That is the intended consequence of "QWEA0 is OUT", not a
 * regression to be quietly tuned back, and it is recorded in the cycle report.
 *
 * Call shape mirrors the proven `dockSurface` call in this same package, so no
 * API is assumed beyond what already compiles.
 *
 * On API < 33, or with no capture, the same geometry draws as a flat frosted
 * fill — never a hole, never a second shape, nothing that can throw (P-020/21).
 */
@Immutable
data class CapsuleGlassSpec(
    val tint: Color = Color.White,
    /** True when this device may run the refraction shader. */
    val lens: Boolean = true,
    /**
     * Extra frost on top of liquidum's σ, in dp. 0 is liquidum exactly; the
     * quality governor may raise it on a weak GPU. The material never changes
     * this itself.
     */
    val extraFrostDp: Float = 0f,
    /** Hairline rim drawn in the flat fallback (the shader path lights its own). */
    val edge: Color = Color.White.copy(alpha = 0.10f),
)

/** The capsule's outline. A pill; the refraction follows it. */
val CapsuleShape: Shape = RoundedCornerShape(percent = 50)

/**
 * The capsule material over the shared [capture].
 *
 * @param capture the ONE shared page capture. Never a per-element copy.
 */
fun Modifier.liquidumCapsule(
    spec: CapsuleGlassSpec,
    capture: LayerBackdrop?,
    shape: Shape = CapsuleShape,
): Modifier {
    val lensSupported = spec.lens && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    if (capture == null || !lensSupported) {
        // Honest fallback: same outline, flat frosted tint, no shader.
        return Modifier
            .background(spec.tint, shape)
            .topEdge(spec.edge)
    }
    return Modifier
        .drawBackdrop(
            backdrop = capture,
            shape = { shape },
            effects = {
                // 1. Frost, then 2. refraction: liquidum frosts the capture and
                // refracts the frost (glass.frag header comment).
                val px = density
                blur(radius = (SelectionValues.FROST_HEAVY_SIGMA.toFloat() + spec.extraFrostDp) * px)
                lens(
                    refractionHeight = SelectionValues.WARP_HEIGHT.toFloat() * px,
                    refractionAmount = SelectionValues.WARP.toFloat() * px,
                    chromaticAberration = true,
                )
            },
            highlight = {
                // 3. Rim: liquidum kRimHeight = 1 pt, kLight = (0.7071, 0.7071)
                // → 45°. One band, the resting strength.
                Highlight(width = 1.dp, alpha = 1f, style = HighlightStyle.Default(angle = 45f, falloff = 1f))
            },
            onDrawSurface = {
                // The app's tint, at its own alpha — the only colour in the
                // material; frost and refraction are colourless.
                drawRect(spec.tint)
            },
        )
}

/**
 * The flat fill for a device with no capture. A caller always has a real
 * surface to draw, never an invisible hole.
 */
fun frostedCapsuleFill(tint: Color = Color.White): Modifier = Modifier.background(tint, CapsuleShape)
