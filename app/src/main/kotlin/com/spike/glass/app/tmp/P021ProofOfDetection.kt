package com.spike.glass.app.tmp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader

/**
 * TEMPORARY — deleted in the next commit.
 *
 * This file recreates the exact shape of the P-021 launch crash so the guard can
 * be seen failing on it in CI rather than only in a self-test. Nothing calls it;
 * it exists for one CI run.
 */
@Suppress("unused")
internal fun drawShaderIntoSoftwareCanvas() {
    val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint()
    paint.shader = RuntimeShader("half4 main(float2 p) { return half4(1.0); }")
    canvas.drawRect(0f, 0f, 128f, 128f, paint)
}
