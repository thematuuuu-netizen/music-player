package com.spike.glass.app.perf

import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.util.Log
import android.view.FrameMetrics
import android.view.Window

/**
 * Phase 0 labelling only: debug-build frame-metrics logging.
 *
 * Runs [Window.OnFrameMetricsAvailableListener] on a background-priority
 * [HandlerThread] and logs rolling averages every [LOG_EVERY_FRAMES] frames.
 * No behaviour change: nothing here feeds back into composition, the UI clock
 * or the playback service. In release builds [start] is a no-op and no thread
 * is ever created.
 */
internal class FrameMetricsLogging(
    private val window: Window,
    private val enabled: Boolean,
) {

    private var thread: HandlerThread? = null

    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, dropCount ->
        onFrame(metrics, dropCount)
    }

    private var frames = 0L
    private var totalNs = 0L
    private var drawNs = 0L
    private var commandNs = 0L
    private var dropped = 0L
    private var maxTotalNs = 0L

    fun start() {
        if (!enabled || thread != null) return
        val t = HandlerThread(TAG, Process.THREAD_PRIORITY_BACKGROUND)
        t.start()
        thread = t
        window.addOnFrameMetricsAvailableListener(listener, Handler(t.looper))
        Log.d(TAG, "started (debug only)")
    }

    fun stop() {
        val t = thread ?: return
        thread = null
        window.removeOnFrameMetricsAvailableListener(listener)
        t.quitSafely()
        if (frames > 0L) logSummary("stop")
    }

    private fun onFrame(metrics: FrameMetrics, dropCount: Int) {
        val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        frames++
        totalNs += total
        drawNs += metrics.getMetric(FrameMetrics.DRAW_DURATION)
        commandNs += metrics.getMetric(FrameMetrics.COMMAND_ISSUE_DURATION)
        dropped += dropCount.toLong()
        if (total > maxTotalNs) maxTotalNs = total
        if (frames % LOG_EVERY_FRAMES == 0L) logSummary("tick")
    }

    private fun logSummary(reason: String) {
        if (frames <= 0L) return
        val avgTotalMs = totalNs / 1_000_000.0 / frames
        val avgDrawMs = drawNs / 1_000_000.0 / frames
        val avgCommandMs = commandNs / 1_000_000.0 / frames
        Log.d(
            TAG,
            "[$reason] frames=$frames avgTotalMs=$avgTotalMs avgDrawMs=$avgDrawMs " +
                "avgCommandMs=$avgCommandMs maxTotalMs=${maxTotalNs / 1_000_000.0} dropped=$dropped",
        )
    }

    private companion object {
        const val TAG = "FrameMetrics"
        const val LOG_EVERY_FRAMES = 120L
    }
}
