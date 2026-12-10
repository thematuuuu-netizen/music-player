package com.spike.glass.app.glass

import android.graphics.Canvas
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import com.spike.glass.design.glass.AgslShaders
import com.spike.glass.design.glass.HardwareShaderPolicy
import com.spike.glass.design.glass.ShaderRenderMode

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
 * AGSL effects (`HALO_AGSL`; glass chrome uses QWEA0 `:liquidglass`).
 * No other file in `:app` constructs `RuntimeShader` or `RenderEffect.createRuntimeShaderEffect`.
 */
class HardwareShaderHost(
    private val policy: HardwareShaderPolicy = HardwareShaderPolicy(),
) {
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
    private fun getOrCreateHaloShader(): RuntimeShader =
        (haloShader as? RuntimeShader) ?: RuntimeShader(AgslShaders.HALO_AGSL).also { haloShader = it }

    @RequiresApi(33)
    private object Api33Impl {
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
