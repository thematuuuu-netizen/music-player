package com.spike.glass.app.glass

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.MotionEvent
import android.view.View
import com.example.liquidglass.BlurMethod
import com.example.liquidglass.GlassAccessibilityMode
import com.example.liquidglass.GlassMaterial
import com.example.liquidglass.LiquidGlassView
import androidx.tracing.trace
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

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
     * Phase 2.5 measurement group ("dock" / "np" / "button" / "other"), assigned at factory
     * time. [onDraw] emits a `lens.<group>.draw` trace section so the next Perfetto trace can
     * prove dock lens captures stop while the NP sheet covers the dock, separately from NP
     * capsule/button lens draws. Labelling only; the label is lazy and tracing is a no-cost
     * check when no trace session is recording.
     */
    var lensTraceGroup: String = "other"

    /**
     * Phase 9: source-scope tag for scoped invalidation (NP-sheet lenses only). Set by
     * hosts whose resolved backdropSource is the entry source; default false = library.
     */
    var lensScopeEntry: Boolean = false

    /**
     * Phase 9 capture proof (debuggable only): NP lens hosts set [entryLensKey] +
     * [entryProgressProvider] while capturing against the co-moving NP source; [onDraw]
     * logs the offset math (sampleY vs expectedL in sheet coords — equal at ANY p when
     * source and lens co-move) and rate-limited warnings for bad samples (err>1px or
     * empty source). Never alters drawing: super.onDraw always runs first.
     */
    var entryLensKey: String? = null
    var entryProgressProvider: (() -> Float)? = null
    private var badSampleLogs: Int = 0

    private val debugEntryLog by lazy {
        (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    /**
     * Phase 9-fix(backdrop): final-position reporting for the mini capsule's first
     * appearance — the ONLY defect of the `4fb0e79` cheap-morph baseline. The mini lens
     * view itself is scaled about its center pivot during appear (FloatingGlassDock sets
     * glassView.scaleX/scaleY, no pivot override) and pushed by the entrance translation,
     * so getLocationOnScreen reports a location shifted by +(1-s)*pivotX on X and
     * +(1-s)*pivotY on Y (at s=0.2: ~0.4w on X, ~0.4h on Y) plus own press translation
     * and entrance ty. QWEA0 reads coordinates ONLY via getLocationOnScreen
     * (GlassLensRenderer.kt:380-381 — the real read path), so uncompensated the first
     * capture samples the emerging rect (dark/wrong backdrop, correcting at settle;
     * reduce-motion proof: correct from frame one). While [appearActive] and only
     * during [onDraw], this override subtracts pivot-shift + own translation + entrance
     * ty on BOTH axes (rounded) so the sample lands on the settled rect from frame one.
     * [appearActive] is an EXPLICIT flag set/cleared by the dock before invalidate —
     * never value-derived (ty crosses zero during spring overshoot and compensation
     * must stay on, incl. fade-out while unsettled). All other lenses keep it false.
     * Accepted trade-off (unchanged from `a6d905f`, phone-verified backdrop there):
     * during the ~0.53s appear the glass shows the scaled-down image of the final
     * rect; first backdrop == final backdrop, no settle correction. Pure coordinate
     * math inside the draw window — no RenderEffect/RuntimeShader recreation, no
     * shader/blur parameter variation, no animation/spring/timing change.
     */
    var appearActive: Boolean = false

    /** Entrance translation (miniTyPx) passed by the dock — single source of truth. */
    var appearTyPx: Float = 0f

    /** Separate opt-in for the lens.mini.cap trace label on EVERY mini draw (the "dock"
     *  trace group is shared with tab/gear lenses, so this is its own flag). */
    var emitMiniCapTrace: Boolean = false

    private var inAppearFinalWindow: Boolean = false
    private var lastReportedX: Int = Int.MIN_VALUE
    private var lastReportedY: Int = Int.MIN_VALUE

    override fun getLocationOnScreen(outLocation: IntArray) {
        super.getLocationOnScreen(outLocation)
        if (!inAppearFinalWindow) return
        outLocation[0] -= (pivotX * (1f - scaleX) + translationX).roundToInt()
        outLocation[1] -= (pivotY * (1f - scaleY) + translationY + appearTyPx).roundToInt()
        lastReportedX = outLocation[0]
        lastReportedY = outLocation[1]
    }

    override fun onDraw(canvas: Canvas) {
        val windowActive = appearActive
        if (windowActive) inAppearFinalWindow = true
        try {
            trace(lazyLabel = { "lens.$lensTraceGroup.draw" }) { super.onDraw(canvas) }
        } finally {
            inAppearFinalWindow = false
        }
        if (emitMiniCapTrace) {
            // Proof label on EVERY mini draw: reported x,y (after compensation while
            // appearing; actual location on the settle draw, a=0), view size, scale,
            // entrance ty. Appear-start vs settle must agree <= 1px.
            val repX: Int
            val repY: Int
            if (windowActive && lastReportedX != Int.MIN_VALUE) {
                repX = lastReportedX
                repY = lastReportedY
            } else {
                val loc = IntArray(2)
                super.getLocationOnScreen(loc)
                repX = loc[0]
                repY = loc[1]
            }
            trace(
                lazyLabel = {
                    "lens.mini.cap=$repX,$repY,${width},${height} s=$scaleX " +
                        "ty=${appearTyPx.roundToInt()} a=${if (windowActive) 1 else 0}"
                },
            ) { }
            lastReportedX = Int.MIN_VALUE
            lastReportedY = Int.MIN_VALUE
        }
        val key = entryLensKey
        if (key != null && debugEntryLog) {
            val p = entryProgressProvider?.invoke() ?: -1f
            val loc = IntArray(2)
            getLocationOnScreen(loc)
            val src = backdropSource
            val srcLoc = IntArray(2)
            src?.getLocationOnScreen(srcLoc)
            val sourceY = srcLoc[1].toFloat()
            val lensY = loc[1].toFloat()
            val sampleY = lensY - sourceY
            val srcH = src?.height?.toFloat() ?: 0f
            val dy = (1f - p) * srcH
            val expectedL = lensY - dy - sourceY
            val err = sampleY - expectedL
            val nonEmpty = src != null && src.width > 0 && src.height > 0 && src.isAttachedToWindow
            val bad = !nonEmpty || err.absoluteValue > 1f
            if (bad) {
                // Rate-limited: captures are edge-rate by design, cap anyway (<=5/view).
                if (badSampleLogs < 5) {
                    badSampleLogs++
                    android.util.Log.w(
                        "NpCapture",
                        "BAD lens=$key p=$p lensWindowY=$lensY sourceWindowY=$sourceY sampleY=$sampleY " +
                            "expectedL=$expectedL err=$err dy=$dy sourceNonEmpty=$nonEmpty",
                    )
                }
            } else {
                android.util.Log.d(
                    "NpCapture",
                    "lens=$key p=$p lensWindowY=$lensY sourceWindowY=$sourceY sampleY=$sampleY " +
                        "expectedL=$expectedL err=$err dy=$dy sourceNonEmpty=true",
                )
            }
        }
    }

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
        // `isDynamic` is unused by applyRegularCapsule (`enableDynamicBackground = false`);
        // hashing it triggered redundant setter re-applies on motion/scroll edges (incl. >1s spring
        // tail end) while GlassBackdropState already invalidates visible views on those edges.
        var key = shortSidePx.toBits()
        key = key * 31 + if (isDark) 1 else 0
        key = key * 31 + if (reduceTransparency) 1 else 0
        key = key * 31 + if (isForeground) 1 else 0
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
    /**
     * The settings-switch lifted thumb lens (`LiquidumSwitch`) — the SMALL lens
     * (`LensOptics.small(38.33)`, `LiquidumSourceMap` "Small lens" row). This is NOT the
     * selection lens; its values stay exactly as they are (DO-NOT-TOUCH: toggle).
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

    /**
     * The SELECTION lens (`§6`) — rebuilt from liquidum's original source at pinned commit
     * `e38c6f7f9acef684ed0454fabb6aeacfb5c45d66`, as ONE system, every value cited:
     *
     * Layer truth (§6.3, also in `FloatingGlassDock`): L1 = page (list text); L2 = the QWEA0
     * glass capsule; L3 = crisp tab icons in their slots; L4 = this selection lens ABOVE the
     * capsule, sampling L2 + L3 (the capsule glass and the icon under it), NEVER L1.
     *
     * liquidum values ("Clear lens", `shaders/lens_material.glsl`, `lib/src/lens/lens.dart:122-127`):
     * - inner refraction 17.5pt over a 7pt band (`lens_material.glsl:22-23,134-135`) →
     *   `refractionHeight` = 17.5pt, `bevelWidth` = 7pt (converted pt→px at this one draw
     *   boundary; `LiquidumSourceMap` header).
     * - the lens blurs nothing (`LensOptics.bar` blur = 0, `lens.dart:122-127`) → blur off.
     * - dispersion = aberration amount 3.68 (`lens_material.glsl:30-38`) → `aberrationIntensity`.
     * - saturation 1 (`lens.dart:122-127`) → `saturation = 100`.
     * - rim lit at 1 ("1 being the bar's", `lens.dart:81-82`), curvature 0.8
     *   (`lens_material.glsl:48`) → edge highlight on at full strength.
     * - face black 0 (`lens.dart:122-127`) → no tint lift (`setGlassTint` alpha 0).
     * - radius: capsule = half the short side (`glass_material.glsl:20-25,73-90`) → 999f kept.
     * - lift→material fade 4x (`lens_material.glsl:44`) is applied by the caller's
     *   `droplet.alpha = (lift * 4f)` (`FloatingGlassDock`).
     *
     * Recorded divergences (QWEA0 cannot express these liquidum numbers — never invented here):
     * - liquidum's circular-sag refraction profile (`glass_material.glsl:95-98`) has no QWEA0
     *   equivalent; `refractionFalloff = 2f` is QWEA0's own default profile exponent
     *   (`LiquidGlassView.kt:558`) — the shape differs, the 17.5pt/7pt quantities do not.
     * - the lens-wide warp 9pt/36pt (`lens_material.glsl:18-21`) and the dispersion fade depth
     *   14pt (`lens_material.glsl:36`), SDR tone 0.97 (`lens_material.glsl:27`) and the lens
     *   drop shadow (7/5.49/0.05pt, strength 0.1086, reach 9.21 — `lens_material.glsl:53-55`)
     *   are not QWEA0 parameters; no substitute values are invented for them.
     */
    fun applySelectionLens(
        view: BatterySafeLiquidGlassView,
        shortSidePx: Float,
        isDark: Boolean,
        reduceTransparency: Boolean,
        isForeground: Boolean,
        backdropSource: View?,
    ) {
        val density = view.resources.displayMetrics.density
        // 1pt = density px at the single draw boundary (LiquidumSourceMap header).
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
        // Explicit liquidum quantities must render as given (no QWEA0 auto-capping).
        view.adaptiveLensScale = false
        view.bevelWidth = (7f * density).coerceAtMost(safeShort / 2f)
        view.refractionHeight = 17.5f * density
        view.refractionFalloff = 2f
        view.refractionNoFold = false
        view.refractionOutward = false

        view.enableChromaticAberration = true
        view.aberrationIntensity = 3.68f
        view.enableChromaticDispersion = false
        view.dispersionStrength = 0f

        view.enableEdgeHighlight = true
        view.edgeHighlightOpacity = 100f
        view.enableShadow = false
        view.saturation = 100f
        view.setGlassTint(AndroidColor.WHITE, 0f)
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
