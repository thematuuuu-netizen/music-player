package com.spike.glass.app.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity

/**
 * کاورها یک بار و دقیقاً در اندازه نمایش ساخته می‌شوند (۴۸dp برای ردیف، ۱۰۴dp برای آواتار)،
 * با گوشه‌های گرد/دایره از پیش اعمال‌شده تا هنگام اسکرول نه decode داشته باشیم نه clip.
 * ردیف‌ها از یک استخر ۲۴تایی استفاده می‌کنند.
 */
@Stable
class CoverPool private constructor(
    val covers: List<ImageBitmap>,
    val avatars: List<ImageBitmap>,
) {
    companion object {
        const val SIZE = 24
        const val COVER_DP = 48
        const val AVATAR_DP = 104

        fun create(density: Float): CoverPool = CoverPool(
            covers = List(SIZE) { render(it, (COVER_DP * density).toInt(), 6f * density) },
            avatars = List(SIZE) { render(it + 7, (AVATAR_DP * density).toInt(), AVATAR_DP * density / 2f) },
        )

        private fun render(index: Int, px: Int, radius: Float): ImageBitmap {
            val hue = (index * 15f) % 360f
            val top = AColor.HSVToColor(floatArrayOf(hue, 0.55f, 0.90f))
            val bottom = AColor.HSVToColor(floatArrayOf((hue + 40f) % 360f, 0.75f, 0.45f))
            val size = px.toFloat()
            val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = LinearGradient(0f, 0f, size, size, top, bottom, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(RectF(0f, 0f, size, size), radius, radius, paint)
            // حلقه تزئینی کاملاً داخل شکل تا لبه‌ها بدون clip ناهموار نشوند
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = size * 0.06f
            paint.color = 0x40FFFFFF
            canvas.drawCircle(size / 2f, size / 2f, size * 0.22f, paint)
            return bitmap.asImageBitmap()
        }
    }
}

@Composable
fun rememberCoverPool(): CoverPool {
    val density = LocalDensity.current.density
    return remember(density) { CoverPool.create(density) }
}
