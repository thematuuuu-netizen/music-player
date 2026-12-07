package com.spike.glass.app

import android.content.Intent
import androidx.compose.runtime.Immutable
import com.spike.glass.app.ui.AppTab
import com.spike.glass.design.glass.GlassVariant
import com.spike.glass.design.quality.GlassTier

/**
 * کنترل از بیرون برای بنچمارک (بخش ۳):
 *   adb shell am start -n com.spike.glass/.MainActivity \
 *       -e glass_variant V3 -e glass_tier High -e start_tab Songs
 * مقدارها به حروف بزرگ/کوچک حساس نیستند. extra غایب یعنی «از تنظیمات ذخیره‌شده».
 */
@Immutable
data class SpikeLaunchConfig(
    val variant: GlassVariant? = null,
    val forcedTier: GlassTier? = null,
    val startTab: AppTab? = null,
) {
    companion object {
        const val EXTRA_VARIANT = "glass_variant"   // V0..V4
        const val EXTRA_TIER = "glass_tier"         // High | Balanced | Lite | Matte
        const val EXTRA_TAB = "start_tab"           // Songs | Artists | Settings

        val EMPTY = SpikeLaunchConfig()

        fun from(intent: Intent?): SpikeLaunchConfig {
            if (intent == null) return EMPTY
            val variant = intent.getStringExtra(EXTRA_VARIANT)
            val tier = intent.getStringExtra(EXTRA_TIER)
            return SpikeLaunchConfig(
                variant = GlassVariant.entries.firstOrNull { it.name.equals(variant, ignoreCase = true) },
                forcedTier = GlassTier.entries.firstOrNull { it.name.equals(tier, ignoreCase = true) },
                startTab = AppTab.from(intent.getStringExtra(EXTRA_TAB)),
            )
        }
    }
}
