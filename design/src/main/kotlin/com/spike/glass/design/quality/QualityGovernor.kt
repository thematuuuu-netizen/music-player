package com.spike.glass.design.quality

/** همه مقدارها نقطه شروع قابل تنظیم‌اند، نه اندازه‌گیری‌شده. */
data class GovernorConfig(
    val windowFrames: Int = 90,
    val downOverRatio: Float = 0.10f,   // سهم فریم‌های بالای بودجه برای افت
    val upOverRatio: Float = 0.02f,     // حداکثر سهم برای «پنجره پایدار»
    val upStableWindows: Int = 4,       // پنجره پایدار پیاپی لازم برای ارتقا
    val maxUpStableWindows: Int = 64,   // سقف backoff
    val probeGraceWindows: Int = 2,     // افت در این مدت بعد از ارتقا = ارتقای ناموفق
    val survivedWindows: Int = 8,       // ماندن این‌قدر یعنی ارتقا موفق بود
    val settleWindows: Int = 1,         // پنجره بعد از هر تغییر نادیده گرفته می‌شود
)

/**
 * منطق خالص و بدون Android؛ تست‌پذیر. بودجه فریم را caller (از نرخ تازه‌سازی) می‌دهد.
 * خروجی: effective = بدترِ (level فریم‌محور، سقف حرارتی).
 */
internal class QualityGovernor(
    start: GlassTier,
    private val cfg: GovernorConfig = GovernorConfig(),
) {
    var level: GlassTier = start
        private set
    private var thermalCap: GlassTier = GlassTier.High

    val effective: GlassTier get() = GlassTier.worse(level, thermalCap)

    private var frames = 0
    private var over = 0
    private var settle = 0
    private var stable = 0
    private var sinceUp = 0
    private var probing = false
    private var upNeed = cfg.upStableWindows

    fun onFrame(totalNanos: Long, budgetNanos: Long) {
        frames++
        if (totalNanos > budgetNanos) over++
        if (frames >= cfg.windowFrames) {
            val ratio = over.toFloat() / frames
            frames = 0
            over = 0
            endWindow(ratio)
        }
    }

    /** مقادیر PowerManager.THERMAL_STATUS_*: ۲=MODERATE، ۳=SEVERE، ۴+=CRITICAL و بالاتر. */
    fun onThermalStatus(status: Int) {
        thermalCap = when {
            status >= 4 -> GlassTier.Matte
            status >= 3 -> GlassTier.Lite
            status >= 2 -> GlassTier.Balanced
            else -> GlassTier.High
        }
    }

    private fun endWindow(ratio: Float) {
        if (settle > 0) { settle--; return }
        sinceUp = (sinceUp + 1).coerceAtMost(1_000_000)
        when {
            ratio >= cfg.downOverRatio -> {
                if (probing && sinceUp <= cfg.probeGraceWindows) {
                    upNeed = (upNeed * 2).coerceAtMost(cfg.maxUpStableWindows)
                }
                probing = false
                stable = 0
                if (level != GlassTier.Matte) {
                    level = level.lowered()
                    settle = cfg.settleWindows
                }
            }
            ratio <= cfg.upOverRatio -> {
                stable++
                if (probing && sinceUp > cfg.survivedWindows) {
                    probing = false
                    upNeed = cfg.upStableWindows
                }
                val candidate = level.raised()
                if (candidate != level && stable >= upNeed && candidate.ordinal >= thermalCap.ordinal) {
                    level = candidate
                    stable = 0
                    sinceUp = 0
                    probing = true
                    settle = cfg.settleWindows
                }
            }
            else -> stable = 0
        }
    }
}
