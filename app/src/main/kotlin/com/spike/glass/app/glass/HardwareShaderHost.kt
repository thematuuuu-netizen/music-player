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

/**
 * Reusable Halo uniform holder (`KNOWN-BUGS.md` §24 fix: zero per-draw allocation).
 * One instance lives per [AnimatedHaloSurface]; fields are overwritten in place each draw.
 */
class HaloUniforms(
    var widthPx: Float = 1f,
    var heightPx: Float = 1f,
    var color0Argb: Long = 0L,
    var color1Argb: Long = 0L,
    var color2Argb: Long = 0L,
    var uStrength: Float = 0f,
    var uDensity: Float = 0f,
    var phase: Float = 0f,
    var uSpeed: Float = 0f,
    var distance: Float = 0f,
    var fovDeg: Float = 0f,
    var posX: Float = 0f,
    var rotZDeg: Float = 0f,
    var brightness: Float = 0f,
    var grainAmt: Float = 0f,
    var envAmt: Float = 0f,
    var bassLift: Float = 0f,
    var uAlpha: Float = 1f,
) {
    fun copyFrom(other: HaloUniforms) {
        widthPx = other.widthPx
        heightPx = other.heightPx
        color0Argb = other.color0Argb
        color1Argb = other.color1Argb
        color2Argb = other.color2Argb
        uStrength = other.uStrength
        uDensity = other.uDensity
        phase = other.phase
        uSpeed = other.uSpeed
        distance = other.distance
        fovDeg = other.fovDeg
        posX = other.posX
        rotZDeg = other.rotZDeg
        brightness = other.brightness
        grainAmt = other.grainAmt
        envAmt = other.envAmt
        bassLift = other.bassLift
        uAlpha = other.uAlpha
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HaloUniforms) return false
        return widthPx == other.widthPx &&
            heightPx == other.heightPx &&
            color0Argb == other.color0Argb &&
            color1Argb == other.color1Argb &&
            color2Argb == other.color2Argb &&
            uStrength == other.uStrength &&
            uDensity == other.uDensity &&
            phase == other.phase &&
            uSpeed == other.uSpeed &&
            distance == other.distance &&
            fovDeg == other.fovDeg &&
            posX == other.posX &&
            rotZDeg == other.rotZDeg &&
            brightness == other.brightness &&
            grainAmt == other.grainAmt &&
            envAmt == other.envAmt &&
            bassLift == other.bassLift &&
            uAlpha == other.uAlpha
    }

    override fun hashCode(): Int {
        var result = widthPx.hashCode()
        result = 31 * result + heightPx.hashCode()
        result = 31 * result + color0Argb.hashCode()
        result = 31 * result + color1Argb.hashCode()
        result = 31 * result + color2Argb.hashCode()
        result = 31 * result + uStrength.hashCode()
        result = 31 * result + uDensity.hashCode()
        result = 31 * result + phase.hashCode()
        result = 31 * result + uSpeed.hashCode()
        result = 31 * result + distance.hashCode()
        result = 31 * result + fovDeg.hashCode()
        result = 31 * result + posX.hashCode()
        result = 31 * result + rotZDeg.hashCode()
        result = 31 * result + brightness.hashCode()
        result = 31 * result + grainAmt.hashCode()
        result = 31 * result + envAmt.hashCode()
        result = 31 * result + bassLift.hashCode()
        result = 31 * result + uAlpha.hashCode()
        return result
    }
}

/**
 * Single centralized hardware-only shader gate & factory (`KNOWN-BUGS.md` §1) for app-owned
 * AGSL effects (`HALO_AGSL`; glass chrome uses QWEA0 `:liquidglass`).
 * No other file in `:app` constructs `RuntimeShader` or `RenderEffect.createRuntimeShaderEffect`.
 *
 * `KNOWN-BUGS.md` §24 fix: Halo effects are memoized per surface key and rebuilt only when the
 * uniform set actually changes. Skia snapshots uniforms into the image filter at creation
 * (`SkRuntimeImageFilter` copy-constructs `fRuntimeEffectBuilder`), so a cached effect is safe to
 * reuse across draw passes — including QWEA0 glass backdrop-capture passes — and no RenderEffect
 * is allocated per frame or per pass.
 */
class HardwareShaderHost(
    private val policy: HardwareShaderPolicy = HardwareShaderPolicy(),
) {
    private var haloShader: Any? = null
    private var frame2Unlocked: Boolean = false
    private var promotionScheduled: Boolean = false

    private class HaloFxCacheEntry {
        val uniforms: HaloUniforms = HaloUniforms()
        var fx: RenderEffect? = null
    }

    private val haloFxCache = HashMap<Any, HaloFxCacheEntry>()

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
        surfaceKey: Any,
        nativeCanvas: Canvas,
        uniforms: HaloUniforms,
        onScheduleFrame2: () -> Unit,
    ): Pair<ShaderRenderMode, RenderEffect?> {
        val mode = evaluateMode(nativeCanvas, onScheduleFrame2)
        if (mode != ShaderRenderMode.RUNTIME_SHADER || !nativeCanvas.isHardwareAccelerated || Build.VERSION.SDK_INT < 33) {
            return ShaderRenderMode.MATTE_FALLBACK to null
        }
        val entry = haloFxCache.getOrPut(surfaceKey) { HaloFxCacheEntry() }
        val cached = entry.fx
        if (cached != null && entry.uniforms == uniforms) {
            return ShaderRenderMode.RUNTIME_SHADER to cached
        }
        val fx = Api33Impl.buildHaloEffect(getOrCreateHaloShader(), uniforms)
        val composeFx = fx.asComposeRenderEffect()
        entry.uniforms.copyFrom(uniforms)
        entry.fx = composeFx
        return ShaderRenderMode.RUNTIME_SHADER to composeFx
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
            shader.setFloatUniform("uAlpha", u.uAlpha)
            return AndroidRenderEffect.createRuntimeShaderEffect(shader, "uBase")
        }
    }
}
