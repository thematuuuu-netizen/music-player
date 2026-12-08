package com.spike.glass.design.palette

import androidx.compose.ui.graphics.Color

/**
 * A colour as a plain ARGB int. `:design`'s palette math uses this instead of
 * `androidx.compose.ui.graphics.Color` so the extractor is pure Kotlin and its
 * tests run in the design module's unit-test task.
 */
@JvmInline
value class ArgbColor(val argb: Int) {
    companion object {
        fun of(red: Float, green: Float, blue: Float, alpha: Float = 1f): ArgbColor {
            val a = (alpha * 255f + 0.5f).toInt() shl 24
            val r = (red * 255f + 0.5f).toInt() shl 16
            val g = (green * 255f + 0.5f).toInt() shl 8
            val b = (blue * 255f + 0.5f).toInt()
            return ArgbColor(a or r or g or b)
        }
    }

    fun toColor(): Color = Color(argb)

    val alpha: Float get() = ((argb ushr 24) and 0xFF) / 255f
    val red: Float get() = ((argb shr 16) and 0xFF) / 255f
    val green: Float get() = ((argb shr 8) and 0xFF) / 255f
    val blue: Float get() = (argb and 0xFF) / 255f
}
