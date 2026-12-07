package com.spike.glass.design.quality

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** ترتیب enum = از بهترین به ضعیف‌ترین. ordinal بزرگ‌تر یعنی کیفیت کمتر. */
enum class GlassTier {
    High, Balanced, Lite, Matte;

    fun lowered(steps: Int = 1): GlassTier =
        entries[(ordinal + steps).coerceAtMost(entries.lastIndex)]

    fun raised(): GlassTier = entries[(ordinal - 1).coerceAtLeast(0)]

    companion object {
        fun worse(a: GlassTier, b: GlassTier): GlassTier = if (a.ordinal >= b.ordinal) a else b
    }
}

/** گزینه کاربر در Settings → Appearance → Glass quality. پیش‌فرض: Auto. */
enum class GlassQualitySetting {
    Auto, High, Balanced, Lite, Matte;

    fun fixedTierOrNull(): GlassTier? = when (this) {
        Auto -> null
        High -> GlassTier.High
        Balanced -> GlassTier.Balanced
        Lite -> GlassTier.Lite
        Matte -> GlassTier.Matte
    }
}

@Immutable
data class TierParams(val blurRadius: Dp, val lens: Boolean)

/**
 * مقدارهای شروع قابل تنظیم (اندازه‌گیری نشده‌اند). blurRadius == 0.dp یعنی مسیر مات.
 * lens فقط وقتی true است که API >= 33 باشد (lensAllowed).
 */
fun GlassTier.params(lensAllowed: Boolean): TierParams = when (this) {
    GlassTier.High -> TierParams(24.dp, lensAllowed)
    GlassTier.Balanced -> TierParams(16.dp, lensAllowed)
    GlassTier.Lite -> TierParams(10.dp, false)
    GlassTier.Matte -> TierParams(0.dp, false)
}
