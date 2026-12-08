package com.spike.glass.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.spike.glass.app.theme.AppTokens

/** Small figures drawn by hand; no Material components, no allocations per frame. */

/** Track colour of the seek bar and the progress ring. */
internal fun trackColor(dark: Boolean): Color =
    if (dark) Color(0x66FFFFFF) else Color(0x33000000)

internal fun thumbColor(primary: Color): Color = primary

/** A rounded horizontal track with an optional filled prefix. */
internal fun DrawScope.seekTrack(
    track: Color,
    fill: Color,
    progress: Float,
    thickness: Float = AppTokens.trackThickness.toPx(),
    thumbRadius: Float = AppTokens.seekThumb.toPx(),
) {
    val h = size.height
    val cy = h / 2f
    val inset = thumbRadius
    val w = (size.width - inset * 2f).coerceAtLeast(0f)
    drawLine(track, Offset(inset, cy), Offset(inset + w, cy), thickness, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    if (progress > 0f) {
        drawLine(fill, Offset(inset, cy), Offset(inset + w * progress.coerceIn(0f, 1f), cy), thickness, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawCircle(fill, thumbRadius, Offset(inset + w * progress.coerceIn(0f, 1f), cy))
    }
}

/** An open circular ring showing [progress] 0…1 starting at 12 o'clock. */
internal fun DrawScope.progressRing(
    track: Color,
    fill: Color,
    progress: Float,
    strokeWidth: Float = AppTokens.ringStroke.toPx(),
) {
    val inset = strokeWidth / 2f
    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
    drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(strokeWidth))
    if (progress > 0f) {
        drawArc(fill, -90f, 360f * progress.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize, style = Stroke(strokeWidth))
    }
}
