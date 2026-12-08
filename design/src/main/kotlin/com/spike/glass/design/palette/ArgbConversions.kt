package com.spike.glass.design.palette

import androidx.compose.ui.graphics.Color

/** Compose Color → ARGB int (used when the app hands artwork into the core). */
fun Color.toArgbInt(): Int {
    val a = (alpha * 255f + 0.5f).toInt() shl 24
    val r = (red * 255f + 0.5f).toInt() shl 16
    val g = (green * 255f + 0.5f).toInt() shl 8
    val b = (blue * 255f + 0.5f).toInt()
    return a or r or g or b
}
