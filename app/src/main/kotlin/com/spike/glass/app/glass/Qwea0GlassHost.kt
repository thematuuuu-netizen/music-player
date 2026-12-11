package com.spike.glass.app.glass

import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.MotionEvent
import android.view.View
import com.example.liquidglass.BlurMethod
import com.example.liquidglass.GlassAccessibilityMode
import com.example.liquidglass.GlassMaterial
import com.example.liquidglass.LiquidGlassView

/**
 * [LiquidGlassView] wrapper configured for zero background battery drain and Compose gesture
 * pass-through:
 * - On API 33+, filters ONLY `com.example.liquidglass.BackdropLuminanceMeter` `postDelayed`
 *   runnables (`BackdropLuminanceMeter.kt:81,88`) so the 350 ms idle `parent.draw(24x24)` polling
 *   loop never wakes the CPU while GPU `GlassLensRenderer` still runs full `adaptiveTint`.
 * - Disables QWEA0 built-in `enableShadow` BlurMaskFilter clip box (rendered via unclipped
 *   hardware outline shadow in Compose) and delegates all touch gestures to Compose `pointerInput`.
 */
class BatterySafeLiquidGlassView(context: Context) : LiquidGlassView(context) {

    var suppressIdleLuminancePolling: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /**
     * `KNOWN-BUGS.md` §24: Compose `update` blocks run on every recomposition; re-applying an
     * unchanged QWEA0 config and force-invalidating would multiply the glass backdrop-capture
     * passes (each pass live-draws the shared backdrop). Callers gate apply+invalidate on a
     * config key change; same-key re-application is a provable no-op because every QWEA0 setter
     * is same-value idempotent and only invalidates on real change.
     */
    var appliedConfigKey: Int = Int.MIN_VALUE

    init {
        isClickable = false
        isFocusable = false
        isFocusableInTouchMode = false
        clipChildren = false
        clipToPadding = false
        enablePressEffect = false
        enableSensorHighlight = false
        enableShadow = false
    }

    override fun postDelayed(action: Runnable?, delayMillis: Long): Boolean {
        if (suppressIdleLuminancePolling && action != null &&
            action.javaClass.name.startsWith("com.example.liquidglass.BackdropLuminanceMeter")
        ) {
            return false
        }
        return super.postDelayed(action, delayMillis)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean = false
}

object Qwea0GlassConfigs {

    /** Stable key over every parameter that affects a glass config application (§24 gate). */
    fun configKey(
        shortSidePx: Float,
        isDark: Boolean,
        reduceTransparency: Boolean,
        isForeground: Boolean,
        isDynamic: Boolean,
        backdropSource: View?,
    ): Int {
        var key = shortSidePx.toBits()
        key = key * 31 + if (isDark) 1 else 0
        key = key * 31 + if (reduceTransparency) 1 else 0
        key = key * 31 + if (isForeground) 1 else 0
        key = key * 31 + if (isDynamic) 1 else 0
        key = key * 31 + System.identityHashCode(backdropSource)
        return key
    }

    /**
     * Configures a `REGULAR` QWEA0 glass capsule (Tab Bar, Mini-Player, Now Playing capsule) with
     * exact §3 parameters (`blur=60`, `bevel=0.02`, `refr=0.41`, `disp=0.32`, `spec=0.94`,
     * `sat=207`, `tint=#fff@41`, `BlurMethod.SMART`, `globalDownsampleFactor=1.0`).
     */
    fun applyRegularCapsule(
        view: BatterySafeLiquidGlassView,
        shortSidePx: Float,
        isDark: Boolean,
        reduceTransparency: Boolean,
        isForeground: Boolean,
        isDynamic: Boolean,
        backdropSource: View?,
    ) {
        val safeShort = shortSidePx.coerceAtLeast(32f)
        view.useShaderPipeline = true
        view.useHardwareBlurWhenPossible = true
        view.blurMethod = BlurMethod.SMART
        view.highQualityBlur = true
        view.globalDownsampleFactor = 1.0f
        view.aberrationDownsample = 1.0f
        view.dispersionDownsample = 1.0f
        view.aberrationUseBilinearInterpolation = true

        view.material = GlassMaterial.REGULAR
        view.overLight = !isDark
        // QWEA0 `LiquidGlassView.kt:1322`: blurRadius = blurAmount * 32 + (overLight ? 12 : 4) => 60px
        view.blurAmount = (60f - (if (!isDark) 12f else 4f)) / 32f
        view.adaptiveLensScale = true
        view.bevelWidth = (safeShort * 0.02f).coerceIn(2f, 200f)
        view.refractionHeight = (safeShort * 0.41f).coerceIn(0f, 300f)
        view.refractionFalloff = 2f
        view.refractionNoFold = false
        view.refractionOutward = false
        view.enableBackdropBlur = true

        view.enableChromaticAberration = true
        view.aberrationIntensity = 2f
        view.enableChromaticDispersion = false
        view.dispersionStrength = 0.32f

        view.enableEdgeHighlight = true
        view.edgeHighlightOpacity = 94f
        view.enableShadow = false
        view.saturation = 207f
        view.setGlassTint(AndroidColor.WHITE, 0.41f)
        view.cornerRadius = 999f

        view.enableAdaptiveTint = isForeground && !reduceTransparency
        view.enableSensorHighlight = false
        view.enableDynamicBackground = false
        view.enablePressEffect = false
        view.accessibilityMode = if (reduceTransparency) {
            GlassAccessibilityMode.FORCE_OPAQUE
        } else {
            GlassAccessibilityMode.AUTO
        }
        view.backdropSource = backdropSource
    }

    /**
     * Configures one of the 5 `CLEAR` QWEA0 buttons (top Search, top Menu/Settings, NP Exit,
     * NP Lyrics, NP Music Settings) with very low blur so icons & backdrop remain crisp.
     */
    fun applyClearButton(
        view: BatterySafeLiquidGlassView,
        shortSidePx: Float,
        isDark: Boolean,
        reduceTransparency: Boolean,
        isForeground: Boolean,
        isDynamic: Boolean,
        backdropSource: View?,
    ) {
        val safeShort = shortSidePx.coerceAtLeast(32f)
        view.useShaderPipeline = true
        view.useHardwareBlurWhenPossible = true
        view.blurMethod = BlurMethod.SMART
        view.highQualityBlur = true
        view.globalDownsampleFactor = 1.0f
        view.aberrationDownsample = 1.0f
        view.dispersionDownsample = 1.0f
        view.aberrationUseBilinearInterpolation = true

        view.material = GlassMaterial.CLEAR
        view.overLight = !isDark
        // CLEAR scales blur by 0.35f; blurAmount=0.25f produces ~1.4-4.2px low-blur clear refraction
        view.blurAmount = 0.25f
        view.adaptiveLensScale = true
        view.bevelWidth = (safeShort * 0.02f).coerceIn(2f, 200f)
        view.refractionHeight = (safeShort * 0.41f).coerceIn(0f, 300f)
        view.refractionFalloff = 2f
        view.refractionNoFold = false
        view.refractionOutward = false
        view.enableBackdropBlur = true

        view.enableChromaticAberration = true
        view.aberrationIntensity = 2f
        view.enableChromaticDispersion = false
        view.dispersionStrength = 0.32f

        view.enableEdgeHighlight = true
        view.edgeHighlightOpacity = 94f
        view.enableShadow = false
        view.saturation = 207f
        view.setGlassTint(AndroidColor.WHITE, if (isDark) 0.14f else 0.24f)
        view.cornerRadius = 999f

        view.enableAdaptiveTint = false
        view.enableSensorHighlight = false
        view.enableDynamicBackground = false
        view.enablePressEffect = false
        view.accessibilityMode = if (reduceTransparency) {
            GlassAccessibilityMode.FORCE_OPAQUE
        } else {
            GlassAccessibilityMode.AUTO
        }
        view.backdropSource = backdropSource
    }

    /**
     * Clear refracting `droplet` over crisp tab icons while dragging/lifting inside Tab Bar.
     */
    fun applyTabDroplet(
        view: BatterySafeLiquidGlassView,
        shortSidePx: Float,
        isDark: Boolean,
        reduceTransparency: Boolean,
        isForeground: Boolean,
        backdropSource: View?,
    ) {
        val safeShort = shortSidePx.coerceAtLeast(24f)
        view.useShaderPipeline = true
        view.useHardwareBlurWhenPossible = true
        view.blurMethod = BlurMethod.SMART
        view.highQualityBlur = true
        view.globalDownsampleFactor = 1.0f
        view.aberrationDownsample = 1.0f
        view.dispersionDownsample = 1.0f
        view.aberrationUseBilinearInterpolation = true

        view.material = GlassMaterial.CLEAR
        view.overLight = !isDark
        view.enableBackdropBlur = false
        view.blurAmount = 0f
        view.adaptiveLensScale = true
        view.bevelWidth = (safeShort * 0.14f).coerceIn(6f, 32f)
        view.refractionHeight = (safeShort * 0.22f).coerceIn(4f, 48f)
        view.refractionFalloff = 2f
        view.refractionNoFold = false
        view.refractionOutward = false

        view.enableChromaticAberration = true
        view.aberrationIntensity = 1.6f
        view.enableChromaticDispersion = false
        view.dispersionStrength = 0.12f

        view.enableEdgeHighlight = true
        view.edgeHighlightOpacity = 94f
        view.enableShadow = false
        view.saturation = 115f
        view.setGlassTint(AndroidColor.WHITE, if (isDark) 0.08f else 0.14f)
        view.cornerRadius = 999f

        view.enableAdaptiveTint = false
        view.enableSensorHighlight = false
        view.enableDynamicBackground = false
        view.enablePressEffect = false
        view.accessibilityMode = if (reduceTransparency) {
            GlassAccessibilityMode.FORCE_OPAQUE
        } else {
            GlassAccessibilityMode.AUTO
        }
        view.backdropSource = backdropSource
    }
}
