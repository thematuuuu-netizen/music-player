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
 * Single centralized hardware-only shader gate & factory (`KNOWN-BUGS.md` §1) for app-owned
 * AGSL effects (currently `HALO_AGSL`; glass chrome uses QWEA0 `:liquidglass`).
 * No other file in `:app` constructs `RuntimeShader` or `RenderEffect.createRuntimeShaderEffect`.
 */
class HardwareShaderHost(
    private val policy: HardwareShaderPolicy = HardwareShaderPolicy(),
) {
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
        fun buildCoverAmbientEffect(shader: RuntimeShader, u: CoverAmbientUniforms): AndroidRenderEffect {
            shader.setFloatUniform("uSize", u.widthPx, u.heightPx)
            shader.setFloatUniform("uCoverSize", u.coverWidthPx, u.coverHeightPx, 0f, 0f)
            shader.setFloatUniform("uStyle", u.saturation, u.lumaGain, u.twistRadians, u.seed)
            val ambient = AndroidRenderEffect.createRuntimeShaderEffect(shader, "uCover")
            val sigma = u.blurSigmaPx.coerceAtLeast(1f)
            val blur = AndroidRenderEffect.createBlurEffect(sigma, sigma, Shader.TileMode.CLAMP)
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
