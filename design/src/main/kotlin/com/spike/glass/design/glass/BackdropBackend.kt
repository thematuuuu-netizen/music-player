package com.spike.glass.design.glass

import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop   // ⚠ پکیج تأییدنشده
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.spike.glass.design.glass.qwea0.qwea0Capsule
import com.spike.glass.design.selection.SelectionValues

/**
 * V3 — the pinned Backdrop path, now carrying the **liquidum selection
 * system** (values from `docs/liquidum-selection-values.md`, MIT source
 * `.spike-refs/liquidum`):
 *
 *  - **Pass 1 (bar)**: the dock strip draws ONE shared capture of the page
 *    through liquidum's two-blur frost — a quarter-scale (UIKit-style)
 *    heavy blur σ 2.9 pt over one capture, plus the light σ 0.46 pt blur
 *    ramped `0.5 − 0.5·((depth−1)/30)^0.72` (half at the edge, none 31 pt
 *    in; `backdrop.frag:568`, `tab_bar.dart:2111`) — then the palette tint.
 *    The composited result is **exported** once (`exportedBackdrop`) so the
 *    lens reads the bar's own frosted output instead of capturing again:
 *    exactly two passes over one capture family, no extra blur passes.
 *
 *  - **Pass 2 (lens)**: while pressed/dragging/settling the pill reads that
 *    same export through Backdrop's refraction `lens()` — whose sag profile
 *    (`circleMap`) is mathematically liquidum's `sag()` — with liquidum's
 *    warp constants: height 36 pt, amount 9 pt · lift
 *    (`lens_material.glsl:18-19`), chromatic dispersion on (7 taps, like
 *    liquidum's aberration). The resting fill fades at 4× lift
 *    (`kMaterialFade`), the rim is a 1 pt highlight from 45°
 *    (`kLight = (0.7071, 0.7071)`, `kRimHeight = 1`), the lens shadow is
 *    `kLensShadow` (offset 7 pt, σ 5.49 pt, strength 0.1086), and the
 *    pre-rendered tab atlas is drawn *inside* the effect layer so icons
 *    bend with the glass (`kContentLens` territory — see §11 of the doc).
 *
 * Other variants (Haze/Flat/Frosted) keep their own paths untouched.
 */
internal class BackdropBackend(
    private val backdrop: LayerBackdrop,
    private val dockExport: LayerBackdrop,
) : GlassBackend {

    override val variant = GlassVariant.V3
    override val usesBlur = true

    /** The active path draws the tab atlas inside the effect layer. */
    override val pillRendersAtlas: Boolean = true

    override fun glassSource(): Modifier = Modifier.layerBackdrop(backdrop)

    /**
     * The QWEA0 material over the one shared capture. `dockExport` is not used
     * here: the capsule reads the page capture directly, exactly like the bar
     * pass, so both capsules and the dock frost share one recording.
     */
    override fun capsuleMaterial(
        spec: com.spike.glass.design.glass.qwea0.CapsuleGlassSpec,
    ): Modifier = Modifier.qwea0Capsule(spec = spec, capture = backdrop)

    override fun dockSurface(spec: DockSurfaceSpec): Modifier {
        if (spec.blurRadius <= 0.dp) return Modifier.solidFill(spec.tint).topEdge(spec.edge)
        val tint = spec.tint
        return Modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = {
                    // One capture, two blurs, quarter-scale heavy — liquidum
                    // frost (values cited in SelectionValues).
                    runtimeShaderEffect(
                        key = "dockFrost",
                        shaderString = DockFrostShader,
                        uniformShaderName = "content",
                    ) {
                        setFloatUniform("size", size.width, size.height)
                        setFloatUniform("density", density)
                        setFloatUniform("heavySigma", SelectionValues.FROST_HEAVY_SIGMA.toFloat())
                        setFloatUniform("lightSigma", SelectionValues.FROST_LIGHT_SIGMA.toFloat())
                        setFloatUniform("fullDepth", SelectionValues.FROST_FULL_DEPTH.toFloat())
                        setFloatUniform("rampPower", SelectionValues.FROST_RAMP.toFloat())
                        setFloatUniform("insetPx", SelectionValues.FROST_INSET_PX.toFloat())
                    }
                },
                // Pass 2 reads this: the bar's frosted output, recorded once.
                exportedBackdrop = dockExport,
                onDrawSurface = { drawRect(tint) },
            )
            .topEdge(spec.edge)
    }

    override fun pillRest(spec: PillSpec): Modifier = pillRestModifier(spec)

    override fun pillActive(spec: PillSpec): Modifier? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val shape = spec.shape
        val fill = spec.fill
        val atlas = spec.atlas
        val offsetState = spec.atlasOffset
        val liftState = spec.lift
        return Modifier.drawBackdrop(
            backdrop = dockExport,
            shape = { shape },
            effects = {
                // P-002: the lens is ALWAYS here. Rest is the same material at
                // rest parameters, not a different drawing — so the refraction
                // exists at rest (weak, resting pill) and grows with lift; the
                // pass never disappears. `lift` only scales displacement.
                val lift = liftState.value.coerceIn(0f, 1f)
                // liquidum warp: sag(depth, 36 pt) · 9 pt · lift —
                // Backdrop's lens uses the identical circleMap sag. The
                // displacement lerps REST_REFRACTION → 1.0, so rest is the same
                // lens at a quiet amount, never a missing pass.
                val amount = REST_REFRACTION + (1f - REST_REFRACTION) * lift
                // liquidum's resting selection re-blurs what it covers:
                // `kRestBlur = 2.22` (lens_material.glsl:36), a gaussian radius 2
                // at quarter scale. Without it the rest state is a flat tint,
                // however much the lens underneath refracts — the blur is what
                // makes the selected pill read as frosted glass rather than a
                // drawn rectangle. The constant existed in SelectionValues and
                // was applied nowhere.
                blur(radius = SelectionValues.REST_BLUR.toFloat() * density * (1f - lift))
                lens(
                    refractionHeight = SelectionValues.WARP_HEIGHT.toFloat() * density,
                    refractionAmount = SelectionValues.WARP.toFloat() * density * amount,
                    chromaticAberration = true,
                )
            },
            highlight = {
                // Rim: 1 pt band, key light from up-left (45°) — kRimHeight,
                // kLight, lens curvature 0.8 ≈ falloff 1 (doc §11 deltas).
                // P-002: the rim is part of the one material, so it is present
                // at rest at REST_RIM and brightens with lift.
                val fade = REST_RIM + (1f - REST_RIM) * materialFade(liftState.value)
                Highlight(
                    width = 1.dp,
                    alpha = fade,
                    style = com.kyant.backdrop.highlight.HighlightStyle.Default(
                        angle = 45f,
                        falloff = 1f,
                    ),
                )
            },
            shadow = {
                // kLensShadow = (7.0, 5.49, 0.05), strength 0.1086 (lens_material.glsl:49-50).
                val fade = REST_RIM + (1f - REST_RIM) * materialFade(liftState.value)
                Shadow(
                    radius = 5.49.dp,
                    offset = DpOffset(0.dp, 7.dp),
                    color = Color.Black,
                    alpha = 0.1086f * fade,
                )
            },
            onDrawSurface = {
                // P-002: ONE fill, always drawn. Lift modulates its alpha
                // between the resting tint and the lifted tint; it never swaps
                // the material or removes the fill, which is what produced the
                // "flat pill at rest" defect.
                val lift = liftState.value.coerceIn(0f, 1f)
                drawRect(fill.copy(alpha = fill.alpha * (1f - LIFTED_FILL_DROP * lift)))
            },
            onDrawBackdrop = { draw ->
                draw()
                // The tabs' atlas, inside the effect layer: the lens warps
                // it with the glass (icons bend while passing — doc §7/§11).
                if (atlas != null) {
                    // FIX 3: atlasOffset already carries the negation —
                    // apply as-is so the icon lands centred in the pill.
                    val o = offsetState.value
                    translate(o.x * density, o.y * density) { drawLayer(atlas) }
                }
            },
        )
    }

    private fun materialFade(lift: Float): Float =
        (SelectionValues.MATERIAL_FADE.toFloat() * lift).coerceIn(0f, 1f)

    private companion object {
        /**
         * P-002 rest parameters. The resting pill is the same lens and the same
         * fill as the lifted one, just quieter: a third of the displacement and
         * a rim at half strength. No value here is a drawing of its own.
         */
        const val REST_REFRACTION = 0.34f
        const val REST_RIM = 0.5f
        /** How far the resting fill fades toward the lifted tint at full lift. */
        const val LIFTED_FILL_DROP = 0.45f

        /**
         * Two blurs of ONE capture, quarter-scale heavy — a direct port of
         * liquidum's frost (`tab_bar.dart:_paintFrost`, `backdrop.frag`
         * pass 3 + `glass_material.glsl:lightFrost`):
         *
         *  - heavy: Vogel spiral to 2.5 σ, σ = 2.9 pt, taps snapped to the
         *    quarter grid (UIKit blurs its capture at quarter scale);
         *  - light: 5×5 diamond gaussian, σ = 0.46 pt, mixed in by
         *    `0.5 − 0.5·((depth−1)/(31−1))^0.72` — half at the edge, none
         *    31 pt in;
         *  - samples are kept `kFrostInset = 2 px` inside the outline.
         *
         * Everything reads the same `content` shader (one capture).
         */
        val DockFrostShader: String = """
            uniform shader content;
            uniform float2 size;
            uniform float density;
            uniform float heavySigma;
            uniform float lightSigma;
            uniform float fullDepth;
            uniform float rampPower;
            uniform float insetPx;

            float2 quarter(float2 p) {
                return (floor(p * 0.25) + 0.5) * 4.0;
            }

            half4 main(float2 coord) {
                float dx = min(coord.x, size.x - coord.x);
                float dy = min(coord.y, size.y - coord.y);
                float depthPx = max(min(dx, dy), 0.0);

                // Keep samples insetPx inside the outline (kFrostInset).
                float2 p = coord;
                float over = (insetPx + 0.5) - depthPx;
                if (over > 0.0) {
                    if (dx <= dy) {
                        p.x += (coord.x < size.x * 0.5) ? over : -over;
                    } else {
                        p.y += (coord.y < size.y * 0.5) ? over : -over;
                    }
                }

                // Heavy blur on the quarter-scale grid (Vogel, 16 taps, 2.5σ).
                float2 snap = quarter(p);
                float sigma = heavySigma * density;
                vec3 sum = vec3(0.0);
                float total = 0.0;
                for (int i = 0; i < 16; i++) {
                    float t = (float(i) + 0.5) / 16.0;
                    float r = sqrt(t) * 2.5;
                    float a = float(i) * 2.39996323;
                    float w = exp(-0.5 * r * r);
                    float2 at = snap + vec2(cos(a), sin(a)) * r * sigma;
                    sum += content.eval(quarter(at)).rgb * w;
                    total += w;
                }
                vec3 heavy = sum / total;

                // Light blur, full-res, mixed by the depth ramp.
                float depthDp = depthPx / density;
                float light = 0.5 - 0.5 * pow(
                    clamp((depthDp - 1.0) / (fullDepth - 1.0), 0.0, 1.0),
                    rampPower
                );
                vec3 c = heavy;
                if (light > 0.002) {
                    float ls = max(lightSigma * density, 0.5);
                    float e = -0.5 / (ls * ls);
                    vec3 lsum = vec3(0.0);
                    float lt = 0.0;
                    for (int y = -2; y <= 2; y++) {
                        for (int x = -2; x <= 2; x++) {
                            if (abs(float(x)) + abs(float(y)) <= 3.0) {
                                float w = exp(float(x * x + y * y) * e);
                                lsum += content.eval(p + vec2(float(x), float(y))).rgb * w;
                                lt += w;
                            }
                        }
                    }
                    c = mix(heavy, lsum / lt, light);
                }
                return half4(c, 1.0);
            }
        """.trimIndent()
    }
}
