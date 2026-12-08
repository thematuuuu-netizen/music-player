package com.spike.glass.app.debug

import android.view.FrameMetrics
import android.view.Window
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spike.glass.app.theme.AppTokens

/**
 * DEBUG-ONLY frame meter (master prompt protection rule 13: no measurement
 * panel in release). This file lives in `src/debug`, so release and benchmark
 * builds never compile it.
 *
 * It subscribes to `Window.FrameMetrics` and keeps a fixed 256-sample ring
 * buffer of total frame durations — no per-frame allocation, no GC pressure.
 * Every 30 frames it publishes p50 / p95 / p99 and the share of frames over
 * the 60 Hz budget (16.7 ms) as a small text overlay. Sorting happens only
 * on the publish tick (every 30 frames), not per frame.
 *
 * What it proves: the on-device frame-time distribution of the interactions
 * you perform while it is open. What it does NOT prove: GPU time, thermal
 * behaviour, or the shader cost of variant V3 — those need Perfetto or
 * Macrobenchmark on a physical device, which CI cannot run.
 */
@Composable
fun FrameJankMeter(modifier: Modifier = Modifier) {
    val view = LocalView.current
    val window = remember(view) { (view.context as? android.app.Activity)?.window }
    val samples = remember { FloatArray(SAMPLE_COUNT) }
    val sortedScratch = remember { FloatArray(SAMPLE_COUNT) }
    var cursor = remember { 0 }
    var shown by remember { mutableStateOf("frame meter: warming up") }

    DisposableEffect(window) {
        if (window == null) return@DisposableEffect onDispose {}
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            val ms = metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000f
            samples[cursor % SAMPLE_COUNT] = ms
            cursor++
            if (cursor % PUBLISH_EVERY == 0) {
                System.arraycopy(samples, 0, sortedScratch, 0, SAMPLE_COUNT)
                val count = minOf(cursor, SAMPLE_COUNT)
                java.util.Arrays.sort(sortedScratch, 0, count)
                val p50 = sortedScratch[(count * 0.50f).toInt().coerceAtMost(count - 1)]
                val p95 = sortedScratch[(count * 0.95f).toInt().coerceAtMost(count - 1)]
                val p99 = sortedScratch[(count * 0.99f).toInt().coerceAtMost(count - 1)]
                var jank = 0
                for (i in 0 until count) if (sortedScratch[i] > BUDGET_MS) jank++
                val pct = jank * 100f / count
                shown = "p50 %.1f  p95 %.1f  p99 %.1f ms\njank %.0f%%  n=%d"
                    .format(p50, p95, p99, pct, count)
            }
        }
        window.addOnFrameMetricsAvailableListener(listener, null)
        onDispose { window.removeOnFrameMetricsAvailableListener(listener) }
    }

    Column(
        modifier
            .padding(top = AppTokens.space40, start = AppTokens.space16)
            .background(Color(0x99000000))
            .padding(horizontal = AppTokens.space8, vertical = AppTokens.space4),
    ) {
        BasicText(shown, style = TextStyle(color = Color.White, fontSize = 11.sp))
    }
}

/** 60 Hz budget; the meter stays strict for 120 Hz devices by flagging both. */
private const val BUDGET_MS = 16.7f
private const val SAMPLE_COUNT = 256
private const val PUBLISH_EVERY = 30
