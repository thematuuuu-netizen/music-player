package com.spike.glass.design.quality

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.view.Display

/**
 * تصویر لحظه‌ای توان دستگاه؛ فقط سیگنال‌های سیستمی، بدون برند و مدل.
 * performanceClass = Build.VERSION.MEDIA_PERFORMANCE_CLASS (۰ یعنی ادعا نشده).
 */
data class DeviceProfile(
    val sdk: Int,
    val refreshHz: Float,
    val memoryClassMb: Int,
    val lowRam: Boolean,
    val performanceClass: Int,
    val thermalStatus: Int,
    val powerSave: Boolean,
) {
    val blurSupported: Boolean get() = sdk >= Build.VERSION_CODES.S          // RenderEffect blur
    val lensSupported: Boolean get() = sdk >= Build.VERSION_CODES.TIRAMISU   // AGSL RuntimeShader
    val frameBudgetNanos: Long get() = (1_000_000_000f / refreshHz.coerceAtLeast(30f)).toLong()

    companion object {
        fun probe(context: Context, display: Display?): DeviceProfile {
            val am = context.getSystemService(ActivityManager::class.java)
            val pm = context.getSystemService(PowerManager::class.java)
            return DeviceProfile(
                sdk = Build.VERSION.SDK_INT,
                refreshHz = display?.refreshRate ?: 60f,
                memoryClassMb = am?.memoryClass ?: 0,
                lowRam = am?.isLowRamDevice ?: false,
                performanceClass = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                    Build.VERSION.MEDIA_PERFORMANCE_CLASS else 0,
                thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                    (pm?.currentThermalStatus ?: 0) else 0,
                powerSave = pm?.isPowerSaveMode ?: false,
            )
        }
    }
}

/**
 * نقطه شروع governor. عمداً محافظه‌کار: High فقط با پایداری فریم در زمان اجرا به‌دست می‌آید.
 */
fun initialTier(p: DeviceProfile): GlassTier = when {
    !p.blurSupported -> GlassTier.Matte
    p.lowRam -> GlassTier.Lite
    p.performanceClass < Build.VERSION_CODES.S && p.refreshHz >= 90f -> GlassTier.Lite
    else -> GlassTier.Balanced
}
