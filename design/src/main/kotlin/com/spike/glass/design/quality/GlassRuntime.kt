package com.spike.glass.design.quality

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

private const val TAG = "GlassRuntime"

/**
 * یک منبع حقیقت برای tier فعلی.
 * اولویت: بلور ناپشتیبانی (API<31) → forcedTier (بنچمارک) → انتخاب صریح کاربر
 *         → صرفه‌جویی باتری (فقط در Auto) → governor (فریم + حرارت).
 * تغییر tier فقط یک State<GlassTier> را عوض می‌کند؛ صفحه‌ها دوباره ساخته نمی‌شوند.
 */
@Stable
class GlassRuntime internal constructor(
    val profile: DeviceProfile,
    setting: GlassQualitySetting,
    forcedTier: GlassTier?,
    governorConfig: GovernorConfig,
    private val refreshRateProvider: () -> Float,
) {
    private val lock = Any()
    private val governor = QualityGovernor(initialTier(profile), governorConfig)
        .also { it.onThermalStatus(profile.thermalStatus) }
    private var setting = setting
    private var forcedTier = forcedTier
    private var powerSave = profile.powerSave
    private var budgetNanos = profile.frameBudgetNanos
    private var frameCounter = 0

    private val _tier = mutableStateOf(resolve())
    val tier: State<GlassTier> get() = _tier

    fun paramsFor(tier: GlassTier): TierParams = tier.params(profile.lensSupported)

    internal fun setInputs(setting: GlassQualitySetting, forced: GlassTier?) {
        synchronized(lock) {
            this.setting = setting
            this.forcedTier = forced
        }
        recompute("inputs")
    }

    internal fun onPowerSave(on: Boolean) {
        synchronized(lock) { powerSave = on }
        recompute("powerSave=$on")
    }

    internal fun onThermal(status: Int) {
        synchronized(lock) { governor.onThermalStatus(status) }
        recompute("thermal=$status")
    }

    internal fun onFrame(totalNanos: Long) {
        synchronized(lock) {
            if (setting != GlassQualitySetting.Auto || forcedTier != null || powerSave) return
            if (++frameCounter % 30 == 0) {
                budgetNanos = (1_000_000_000f / refreshRateProvider().coerceAtLeast(30f)).toLong()
            }
            governor.onFrame(totalNanos, budgetNanos)
        }
        recompute("frames")
    }

    // فقط داخل lock یا هنگام ساخت صدا زده می‌شود.
    private fun resolve(): GlassTier {
        val forced = forcedTier
        val fixed = setting.fixedTierOrNull()
        return when {
            !profile.blurSupported -> GlassTier.Matte
            forced != null -> forced
            fixed != null -> fixed
            powerSave -> GlassTier.Matte
            else -> governor.effective
        }
    }

    private fun recompute(reason: String) {
        val next = synchronized(lock) { resolve() }
        val prev = _tier.value
        if (next != prev) {
            _tier.value = next
            Log.i(TAG, "tier $prev -> $next ($reason) budget=${"%.1f".format(budgetNanos / 1_000_000.0)}ms")
        }
    }
}

@Composable
fun rememberGlassRuntime(
    setting: GlassQualitySetting,
    forcedTier: GlassTier? = null,
    governorConfig: GovernorConfig = GovernorConfig(),
): GlassRuntime {
    val view = LocalView.current
    val context = view.context
    val runtime = remember(view) {
        val profile = DeviceProfile.probe(context, view.display)
        Log.i(TAG, "profile=$profile initial=${initialTier(profile)}")
        GlassRuntime(profile, setting, forcedTier, governorConfig) { view.display?.refreshRate ?: 60f }
    }
    SideEffect { runtime.setInputs(setting, forcedTier) }

    val window = remember(context) { context.findActivity()?.window }
    DisposableEffect(runtime, window) {
        val pm = context.getSystemService(PowerManager::class.java)
        val thread = HandlerThread("glass-frames").apply { start() }
        var frameListener: Window.OnFrameMetricsAvailableListener? = null
        if (window != null) {
            frameListener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
                if (metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 0L) {
                    runtime.onFrame(metrics.getMetric(FrameMetrics.TOTAL_DURATION))
                }
            }
            window.addOnFrameMetricsAvailableListener(frameListener, Handler(thread.looper))
        } else {
            Log.w(TAG, "no Activity window: governor frame feed disabled")
        }

        var thermalListener: PowerManager.OnThermalStatusChangedListener? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            thermalListener = PowerManager.OnThermalStatusChangedListener { runtime.onThermal(it) }
            pm.addThermalStatusListener(thermalListener)
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                runtime.onPowerSave(pm?.isPowerSaveMode ?: false)
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        @Suppress("UnspecifiedRegisterReceiverFlag")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }

        onDispose {
            frameListener?.let { window?.removeOnFrameMetricsAvailableListener(it) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                thermalListener?.let { pm?.removeThermalStatusListener(it) }
            }
            context.unregisterReceiver(receiver)
            thread.quitSafely()
        }
    }
    return runtime
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
