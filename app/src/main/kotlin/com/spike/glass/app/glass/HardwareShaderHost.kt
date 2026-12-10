package com.spike.glass.app.glass

import android.graphics.Canvas
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import com.spike.glass.design.glass.AgslShaders
import com.spike.glass.design.glass.HardwareShaderPolicy
import com.spike.glass.design.glass.ShaderRenderMode

data class PlatterUniforms(
    val widthPx: Float,
    val heightPx: Float,
    val density: Float,
    val refraction: Float,
    val chromaGain: Float,
    val platterCx: Float,
    val platterCy: Float,
    val platterHw: Float,
    val platterHh: Float,
    val miniCx: Float,
    val miniCy: Float,
    val miniHw: Float,
    val miniHh: Float,
    val miniAlpha: Float,
    val platterInnerDp: Float,
    val platterInnerHeightDp: Float,
    val pillCx: Float,
    val pillCy: Float,
    val pillHw: Float,
    val pillHh: Float,
    val pillChroma: Float,
    val pillLuma: Float,
    val pillLift: Float,
    val restingWeight: Float,
    val faceBlack: Float,
    val faceWhite: Float,
    val faceFillAlpha: Float,
    val faceFillGray: Float,
    val rimChroma: Float,
    val rimLuma: Float,
    val rimLift: Float,
    val shadowStrength: Float,
    val glowCx: Float,
    val glowCy: Float,
    val glowInv2Var: Float,
    val glowAlpha: Float,
    val washAmount: Float,
)

data class LensUniforms(
    val widthPx: Float,
    val heightPx: Float,
    val density: Float,
    val refraction: Float,
    val lensCx: Float,
    val lensCy: Float,
    val lensHw: Float,
    val lensHh: Float,
    val liftProgress: Float,
    val fade: Float,
    val lensScale: Float,
    val warpDp: Float,
    val innerDp: Float,
    val innerHeightDp: Float,
    val saturation: Float,
    val faceBlack: Float,
    val topShade: Float,
    val rimStrength: Float,
    val rimShade: Float,
    val dispersionScale: Float,
    val rimChroma: Float,
    val rimLuma: Float,
    val rimLift: Float,
    val shadowStrength: Float,
    val warpHeightDp: Float,
    val aberrationDepthDp: Float,
)

data class GlassButtonUniforms(
    val widthPx: Float,
    val heightPx: Float,
    val density: Float,
    val refraction: Float,
    val chromaGain: Float,
    val shapeCx: Float,
    val shapeCy: Float,
    val shapeHw: Float,
    val shapeHh: Float,
    val innerDp: Float,
    val innerHeightDp: Float,
    val washAmount: Float,
    val shadowStrength: Float,
    val faceBlack: Float,
    val faceWhite: Float,
    val faceFillAlpha: Float,
    val faceFillGray: Float,
    val rimChroma: Float,
    val rimLuma: Float,
    val rimLift: Float,
    val glowCx: Float,
    val glowCy: Float,
    val glowInv2Var: Float,
    val glowAlpha: Float,
)

data class CoverAmbientUniforms(
    val widthPx: Float,
    val heightPx: Float,
    val coverWidthPx: Float,
    val coverHeightPx: Float,
    val blurSigmaPx: Float,
    val saturation: Float = 1.72f,
    val lumaGain: Float = 0.72f,
    val twistRadians: Float = 1.15f,
    val seed: Float = 0f,
)

data class FeatherCoverUniforms(
    val widthPx: Float,
    val heightPx: Float,
    val cornerRadiusPx: Float,
    val featherPx: Float,
)

data class HaloUniforms(
    val widthPx: Float,
    val heightPx: Float,
    val color0Argb: Long,
    val color1Argb: Long,
    val color2Argb: Long,
    val uStrength: Float,
    val uDensity: Float,
    val phase: Float,
    val uSpeed: Float,
    val distance: Float,
    val fovDeg: Float,
    val posX: Float,
    val rotZDeg: Float,
    val brightness: Float,
    val grainAmt: Float,
    val envAmt: Float,
    val bassLift: Float,
)

/**
 * Single centralized hardware-only shader gate & factory (`KNOWN-BUGS.md` §1).
 * No other file constructs `RuntimeShader` or `RenderEffect.createRuntimeShaderEffect`.
 *
 * Frame 1 across the entire window renders shader-free (`MATTE_FALLBACK`); once a hardware
 * canvas has been observed, [onFrame2ScheduledTick] promotes Frame 2+ to hardware-accelerated
 * `RuntimeShader` (API 33+) or `RenderEffect.createBlurEffect` (API 31–32), while any
 * software-backed canvas always receives `MATTE_FALLBACK`.
 */
class HardwareShaderHost(
    private val policy: HardwareShaderPolicy = HardwareShaderPolicy(),
) {
    private var platterShader: Any? = null
    private var lensShader: Any? = null
    private var buttonShader: Any? = null
    private var coverAmbientShader: Any? = null
    private var featherCoverShader: Any? = null
    private var haloShader: Any? = null
    private var frame2Unlocked: Boolean = false
    private var promotionScheduled: Boolean = false

    fun onFrame2ScheduledTick() {
        frame2Unlocked = true
    }

    fun evaluateMode(
        nativeCanvas: Canvas,
        onScheduleFrame2: (() -> Unit)? = null,
    ): ShaderRenderMode {
        if (!nativeCanvas.isHardwareAccelerated) {
            return ShaderRenderMode.MATTE_FALLBACK
        }
        if (!frame2Unlocked) {
            val decision = if (!policy.hardwareObserved) {
                policy.evaluate(Build.VERSION.SDK_INT, true)
            } else {
                null
            }
            if (!promotionScheduled && (decision?.shouldRequestNextFrame == true || Build.VERSION.SDK_INT >= 31)) {
                promotionScheduled = true
                onScheduleFrame2?.invoke()
            }
            return ShaderRenderMode.MATTE_FALLBACK
        }
        return policy.evaluate(Build.VERSION.SDK_INT, true).mode
    }

    fun buildPlatterEffect(
        nativeCanvas: Canvas,
        heavySigmaPx: Float,
        uniforms: PlatterUniforms,
        onScheduleFrame2: () -> Unit,
    ): Pair<ShaderRenderMode, RenderEffect?> {
        val mode = evaluateMode(nativeCanvas, onScheduleFrame2)
        return when (mode) {
            ShaderRenderMode.MATTE_FALLBACK -> mode to null
            ShaderRenderMode.BLUR_ONLY_FALLBACK -> {
                val fx = if (Build.VERSION.SDK_INT >= 31 && heavySigmaPx > 0.5f) {
                    BlurCompat.createBlur(heavySigmaPx).asComposeRenderEffect()
                } else {
                    null
                }
                mode to fx
            }
            ShaderRenderMode.RUNTIME_SHADER -> {
                if (Build.VERSION.SDK_INT >= 33 && nativeCanvas.isHardwareAccelerated) {
                    val fx = Api33Impl.buildPlatterEffect(
                        getOrCreatePlatterShader(),
                        heavySigmaPx,
                        uniforms,
                    )
                    mode to fx.asComposeRenderEffect()
                } else {
                    ShaderRenderMode.MATTE_FALLBACK to null
                }
            }
        }
    }

    fun buildLensEffect(
        nativeCanvas: Canvas,
        uniforms: LensUniforms,
        onScheduleFrame2: () -> Unit,
    ): Pair<ShaderRenderMode, RenderEffect?> {
        val mode = evaluateMode(nativeCanvas, onScheduleFrame2)
        if (mode != ShaderRenderMode.RUNTIME_SHADER || !nativeCanvas.isHardwareAccelerated) {
            return ShaderRenderMode.MATTE_FALLBACK to null
        }
        if (Build.VERSION.SDK_INT < 33 || uniforms.fade <= 0.001f) {
            return ShaderRenderMode.MATTE_FALLBACK to null
        }
        val fx = Api33Impl.buildLensEffect(getOrCreateLensShader(), uniforms)
        return ShaderRenderMode.RUNTIME_SHADER to fx.asComposeRenderEffect()
    }

    fun buildGlassButtonEffect(
        nativeCanvas: Canvas,
        heavySigmaPx: Float,
        uniforms: GlassButtonUniforms,
        onScheduleFrame2: () -> Unit,
    ): Pair<ShaderRenderMode, RenderEffect?> {
        val mode = evaluateMode(nativeCanvas, onScheduleFrame2)
        return when (mode) {
            ShaderRenderMode.MATTE_FALLBACK -> mode to null
            ShaderRenderMode.BLUR_ONLY_FALLBACK -> {
                val fx = if (Build.VERSION.SDK_INT >= 31 && heavySigmaPx > 0.5f) {
                    BlurCompat.createBlur(heavySigmaPx).asComposeRenderEffect()
                } else {
                    null
                }
                mode to fx
            }
            ShaderRenderMode.RUNTIME_SHADER -> {
                if (Build.VERSION.SDK_INT >= 33 && nativeCanvas.isHardwareAccelerated) {
                    val fx = Api33Impl.buildGlassButtonEffect(
                        getOrCreateButtonShader(),
                        heavySigmaPx,
                        uniforms,
                    )
                    mode to fx.asComposeRenderEffect()
                } else {
                    ShaderRenderMode.MATTE_FALLBACK to null
                }
            }
        }
    }

    fun buildCoverAmbientEffect(
        nativeCanvas: Canvas,
        uniforms: CoverAmbientUniforms,
        onScheduleFrame2: () -> Unit,
    ): Pair<ShaderRenderMode, RenderEffect?> {
        val mode = evaluateMode(nativeCanvas, onScheduleFrame2)
        return when (mode) {
            ShaderRenderMode.MATTE_FALLBACK -> mode to null
            ShaderRenderMode.BLUR_ONLY_FALLBACK -> {
                val fx = if (Build.VERSION.SDK_INT >= 31 && uniforms.blurSigmaPx > 0.5f) {
                    BlurCompat.createBlur(uniforms.blurSigmaPx).asComposeRenderEffect()
                } else {
                    null
                }
                mode to fx
            }
            ShaderRenderMode.RUNTIME_SHADER -> {
                if (Build.VERSION.SDK_INT >= 33 && nativeCanvas.isHardwareAccelerated) {
                    val fx = Api33Impl.buildCoverAmbientEffect(getOrCreateCoverAmbientShader(), uniforms)
                    mode to fx.asComposeRenderEffect()
                } else {
                    ShaderRenderMode.MATTE_FALLBACK to null
                }
            }
        }
    }

    fun buildFeatheredCoverEffect(
        nativeCanvas: Canvas,
        uniforms: FeatherCoverUniforms,
        onScheduleFrame2: () -> Unit,
    ): Pair<ShaderRenderMode, RenderEffect?> {
        val mode = evaluateMode(nativeCanvas, onScheduleFrame2)
        if (mode != ShaderRenderMode.RUNTIME_SHADER || !nativeCanvas.isHardwareAccelerated || Build.VERSION.SDK_INT < 33) {
            return ShaderRenderMode.MATTE_FALLBACK to null
        }
        val fx = Api33Impl.buildFeatherCoverEffect(getOrCreateFeatherCoverShader(), uniforms)
        return ShaderRenderMode.RUNTIME_SHADER to fx.asComposeRenderEffect()
    }

    fun buildHaloEffect(
        nativeCanvas: Canvas,
        uniforms: HaloUniforms,
        onScheduleFrame2: () -> Unit,
    ): Pair<ShaderRenderMode, RenderEffect?> {
        val mode = evaluateMode(nativeCanvas, onScheduleFrame2)
        if (mode != ShaderRenderMode.RUNTIME_SHADER || !nativeCanvas.isHardwareAccelerated || Build.VERSION.SDK_INT < 33) {
            return ShaderRenderMode.MATTE_FALLBACK to null
        }
        val fx = Api33Impl.buildHaloEffect(getOrCreateHaloShader(), uniforms)
        return ShaderRenderMode.RUNTIME_SHADER to fx.asComposeRenderEffect()
    }

    @RequiresApi(33)
    private fun getOrCreatePlatterShader(): RuntimeShader =
        (platterShader as? RuntimeShader) ?: RuntimeShader(AgslShaders.PLATTER_AGSL).also { platterShader = it }

    @RequiresApi(33)
    private fun getOrCreateLensShader(): RuntimeShader =
        (lensShader as? RuntimeShader) ?: RuntimeShader(AgslShaders.LENS_AGSL).also { lensShader = it }

    @RequiresApi(33)
    private fun getOrCreateButtonShader(): RuntimeShader =
        (buttonShader as? RuntimeShader) ?: RuntimeShader(AgslShaders.GLASS_BUTTON_AGSL).also { buttonShader = it }

    @RequiresApi(33)
    private fun getOrCreateCoverAmbientShader(): RuntimeShader =
        (coverAmbientShader as? RuntimeShader) ?: RuntimeShader(AgslShaders.COVER_AMBIENT_AGSL).also { coverAmbientShader = it }

    @RequiresApi(33)
    private fun getOrCreateFeatherCoverShader(): RuntimeShader =
        (featherCoverShader as? RuntimeShader) ?: RuntimeShader(AgslShaders.FEATHER_COVER_AGSL).also { featherCoverShader = it }

    @RequiresApi(33)
    private fun getOrCreateHaloShader(): RuntimeShader =
        (haloShader as? RuntimeShader) ?: RuntimeShader(AgslShaders.HALO_AGSL).also { haloShader = it }

    @RequiresApi(31)
    private object BlurCompat {
        fun createBlur(sigmaPx: Float): AndroidRenderEffect =
            AndroidRenderEffect.createBlurEffect(
                sigmaPx.coerceAtLeast(0.5f),
                sigmaPx.coerceAtLeast(0.5f),
                Shader.TileMode.CLAMP,
            )
    }

    @RequiresApi(33)
    private object Api33Impl {
        fun buildPlatterEffect(
            shader: RuntimeShader,
            heavySigmaPx: Float,
            u: PlatterUniforms,
        ): AndroidRenderEffect {
            shader.setFloatUniform("uSize", u.widthPx, u.heightPx)
            shader.setFloatUniform("uPass", u.density, 0f, u.refraction, u.chromaGain)
            shader.setFloatUniform("uPlatter", u.platterCx, u.platterCy, u.platterHw, u.platterHh)
            shader.setFloatUniform("uMini", u.miniCx, u.miniCy, u.miniHw, u.miniHh)
            shader.setFloatUniform("uMiniAnim", u.miniAlpha, u.platterInnerDp, u.platterInnerHeightDp, 0f)
            shader.setFloatUniform("uPill", u.pillCx, u.pillCy, u.pillHw, u.pillHh)
            shader.setFloatUniform("uPillMat", u.pillChroma, u.pillLuma, u.pillLift, u.restingWeight)
            shader.setFloatUniform("uFace", u.faceBlack, u.faceWhite, u.faceFillAlpha, u.faceFillGray)
            shader.setFloatUniform("uRim", u.rimChroma, u.rimLuma, u.rimLift, u.shadowStrength)
            shader.setFloatUniform("uTouch", u.glowCx, u.glowCy, u.glowInv2Var, u.glowAlpha)
            shader.setFloatUniform("uWash", u.washAmount, 0f, 0f, 0f)

            val blur = AndroidRenderEffect.createBlurEffect(
                heavySigmaPx.coerceAtLeast(0.5f),
                heavySigmaPx.coerceAtLeast(0.5f),
                Shader.TileMode.CLAMP,
            )
            val platterEffect = AndroidRenderEffect.createRuntimeShaderEffect(shader, "uFrosted")
            return AndroidRenderEffect.createChainEffect(platterEffect, blur)
        }

        fun buildLensEffect(shader: RuntimeShader, u: LensUniforms): AndroidRenderEffect {
            shader.setFloatUniform("uSize", u.widthPx, u.heightPx)
            shader.setFloatUniform("uPass", u.density, 0f, u.refraction, 0f)
            shader.setFloatUniform("uLens", u.lensCx, u.lensCy, u.lensHw, u.lensHh)
            shader.setFloatUniform("uOptics", u.liftProgress, u.fade, u.lensScale, u.warpDp)
            shader.setFloatUniform("uLensOpts", u.innerDp, u.innerHeightDp, u.saturation, u.faceBlack)
            shader.setFloatUniform("uLensExtra", u.topShade, u.rimStrength, u.rimShade, u.dispersionScale)
            shader.setFloatUniform("uLensRim", u.rimChroma, u.rimLuma, u.rimLift, u.shadowStrength)
            shader.setFloatUniform("uWarpCfg", u.warpHeightDp, u.aberrationDepthDp, 0f, 0f)
            return AndroidRenderEffect.createRuntimeShaderEffect(shader, "uScene")
        }

        fun buildGlassButtonEffect(
            shader: RuntimeShader,
            heavySigmaPx: Float,
            u: GlassButtonUniforms,
        ): AndroidRenderEffect {
            shader.setFloatUniform("uSize", u.widthPx, u.heightPx)
            shader.setFloatUniform("uPass", u.density, 0f, u.refraction, u.chromaGain)
            shader.setFloatUniform("uShape", u.shapeCx, u.shapeCy, u.shapeHw, u.shapeHh)
            shader.setFloatUniform("uOptics", u.innerDp, u.innerHeightDp, u.washAmount, u.shadowStrength)
            shader.setFloatUniform("uFace", u.faceBlack, u.faceWhite, u.faceFillAlpha, u.faceFillGray)
            shader.setFloatUniform("uRim", u.rimChroma, u.rimLuma, u.rimLift, 0f)
            shader.setFloatUniform("uTouch", u.glowCx, u.glowCy, u.glowInv2Var, u.glowAlpha)

            val blur = AndroidRenderEffect.createBlurEffect(
                heavySigmaPx.coerceAtLeast(0.5f),
                heavySigmaPx.coerceAtLeast(0.5f),
                Shader.TileMode.CLAMP,
            )
            val buttonEffect = AndroidRenderEffect.createRuntimeShaderEffect(shader, "uFrosted")
            return AndroidRenderEffect.createChainEffect(buttonEffect, blur)
        }

        fun buildCoverAmbientEffect(shader: RuntimeShader, u: CoverAmbientUniforms): AndroidRenderEffect {
            shader.setFloatUniform("uSize", u.widthPx, u.heightPx)
            shader.setFloatUniform("uCoverSize", u.coverWidthPx, u.coverHeightPx, 0f, 0f)
            shader.setFloatUniform("uStyle", u.saturation, u.lumaGain, u.twistRadians, u.seed)
            val ambient = AndroidRenderEffect.createRuntimeShaderEffect(shader, "uCover")
            val sigma = u.blurSigmaPx.coerceAtLeast(1f)
            val blur = AndroidRenderEffect.createBlurEffect(sigma, sigma, Shader.TileMode.CLAMP)
            // Stack & twist cover copies first, then Gaussian blur over the stack (`ambient-artwork`)
            return AndroidRenderEffect.createChainEffect(blur, ambient)
        }

        fun buildFeatherCoverEffect(shader: RuntimeShader, u: FeatherCoverUniforms): AndroidRenderEffect {
            shader.setFloatUniform("uSize", u.widthPx, u.heightPx)
            shader.setFloatUniform("uFeather", u.cornerRadiusPx, u.featherPx, 0f, 0f)
            return AndroidRenderEffect.createRuntimeShaderEffect(shader, "uScene")
        }

        fun buildHaloEffect(shader: RuntimeShader, u: HaloUniforms): AndroidRenderEffect {
            fun setRgb(name: String, argb: Long) {
                shader.setFloatUniform(
                    name,
                    ((argb shr 16) and 0xFF) / 255f,
                    ((argb shr 8) and 0xFF) / 255f,
                    (argb and 0xFF) / 255f,
                    1f,
                )
            }
            shader.setFloatUniform("uSize", u.widthPx, u.heightPx)
            setRgb("uColor0", u.color0Argb)
            setRgb("uColor1", u.color1Argb)
            setRgb("uColor2", u.color2Argb)
            shader.setFloatUniform("uParams", u.uStrength, u.uDensity, u.phase, u.uSpeed)
            shader.setFloatUniform(
                "uView",
                u.distance,
                Math.toRadians(u.fovDeg.toDouble()).toFloat(),
                u.posX,
                Math.toRadians(u.rotZDeg.toDouble()).toFloat(),
            )
            shader.setFloatUniform("uLight", u.brightness, u.grainAmt, u.envAmt, u.bassLift)
            return AndroidRenderEffect.createRuntimeShaderEffect(shader, "uBase")
        }
    }
}
