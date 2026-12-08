package com.spike.glass.app.ui.glass

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import com.spike.glass.design.glass.SharedCapture

/**
 * Records the page container into the shared capture.
 *
 * This is the only capture in the app. It runs once per recorded layer update
 * (Compose re-records the layer only when its content changes), then the bitmap
 * is handed to [SharedCapture] and the QWEA0 capsule pass samples it.
 *
 * Scale: the capture is recorded at [CAPTURE_SCALE] × the view. The capsule
 * shows it blurred, so half resolution is invisible and the sampling cost falls
 * by 4× — the "downsampled blur where the design allows" rule.
 */
@Composable
fun rememberPageCapture(shared: SharedCapture, scale: Float = CAPTURE_SCALE): PageCapture {
    val layer = rememberGraphicsLayer()
    return remember(layer, shared, scale) { PageCapture(layer, shared, scale) }
}

/** How much of the view is recorded (0.5 = quarter the pixels). */
const val CAPTURE_SCALE = 0.5f

class PageCapture internal constructor(
    val layer: GraphicsLayer,
    private val shared: SharedCapture,
    private val scale: Float,
) {
    /**
     * Apply to the page container, before its background so the background is
     * inside the capture.
     */
    fun modifier(): Modifier = Modifier.drawWithContent {
        layer.record(size.width.toInt(), size.height.toInt()) {
            // Re-drawing the content into the layer IS the capture; there is
            // no second draw pass and no extra saveLayer beyond the layer.
            //noinspection SuspiciousIndentAfterControlStatement
            this@drawWithContent.drawContent()
        }
        drawLayer(layer)
        publishIfPossible()
    }

    private var lastW = -1
    private var lastH = -1
    private var cached: Bitmap? = null

    private fun publishIfPossible() {
        val w = (layer.size.width * scale).toInt().coerceAtLeast(1)
        val h = (layer.size.height * scale).toInt().coerceAtLeast(1)
        if (layer.size.width == 0 || layer.size.height == 0) return
        if (w == lastW && h == lastH && cached != null) {
            shared.publish(cached!!, scale)
            return
        }
        val source = layer.toImageBitmap().asAndroidBitmap()
        val scaled = Bitmap.createScaledBitmap(source, w, h, true)
        if (scaled !== source) source.recycle()
        cached?.recycle()
        cached = scaled
        lastW = w
        lastH = h
        shared.publish(scaled, scale)
    }
}
