package com.spike.glass.app.ui.dock

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs

/**
 * وضعیت قرص انتخاب. موقعیت = اندیس کسری تب. همه خواندن‌های موقعیت در فاز draw (graphicsLayer) است.
 * lensActive فقط توسط خود قرص در composition خوانده می‌شود، نه داک یا تب‌بار.
 */
@Stable
class PillState(initialIndex: Int) {
    val position = Animatable(initialIndex.toFloat())

    var widthPx by mutableFloatStateOf(0f)

    var pressed by mutableStateOf(false)

    var dragging by mutableStateOf(false)
        private set

    var dragPosition by mutableFloatStateOf(initialIndex.toFloat())
        private set

    private var moves by mutableIntStateOf(0)

    val lensActive: Boolean get() = pressed || dragging || moves > 0

    val displayPosition: Float get() = if (dragging) dragPosition else position.value

    fun drag(fraction: Float, maxIndex: Int) {
        dragPosition = fraction.coerceIn(0f, maxIndex.toFloat())
        dragging = true
    }

    /** شمارنده moves اجازه می‌دهد انیمیشن‌های هم‌پوشان بدون خاموش شدن زودهنگام لنز لغو شوند. */
    suspend fun moveTo(index: Int) {
        if (dragging) {
            position.snapTo(dragPosition)
            dragging = false
        }
        if (abs(position.value - index) < 0.001f) return
        moves++
        try {
            position.animateTo(
                index.toFloat(),
                spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
            )
        } finally {
            moves--
        }
    }
}
