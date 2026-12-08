package com.spike.glass.app.data

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext

/**
 * The seven default covers, decoded from `assets/covers/cover-01…07.jpg`.
 *
 * Bitmaps are decoded **once** at first use and kept in [images]. Each image is
 * square-cropped with a centre `Rect` source (cover-fit, never stretched) and
 * scaled to the display size the caller asks for, capped by
 * [MAX_DECODE_PX] so a 2.1 MB source never lands in memory at full size.
 *
 * Cost: 7 decodes and 7 square crops for the app's lifetime; nothing per
 * scroll, nothing per frame.
 */
@Stable
class CoverArt internal constructor(
    /** Square, display-sized versions, index 0..6 → cover-01..07. */
    val squares: List<ImageBitmap>,
) {
    val size: Int get() = squares.size

    fun square(index: Int?): ImageBitmap? =
        index?.let { squares[((it % squares.size) + squares.size) % squares.size] }
}

/**
 * Decodes the bundled covers lazily (first composition that needs them) and
 * caches by `displayPx` so the same size is never decoded twice.
 */
@Composable
fun rememberCoverArt(displayPx: Int = DEFAULT_DISPLAY_PX): CoverArt {
    val assets = LocalContext.current.assets
    return remember(assets, displayPx) { loadCoverArt(assets, displayPx) }
}

/** Default decode edge: enough for the 300 dp Now Playing slot at 3× (≈900 px). */
const val DEFAULT_DISPLAY_PX = 900

/** Never decode wider than this; the largest cover is 2.1 MB at full size. */
const val MAX_DECODE_PX = 1024

fun loadCoverArt(assets: AssetManager, displayPx: Int): CoverArt {
    val edge = displayPx.coerceIn(64, MAX_DECODE_PX)
    val squares = (1..COVER_COUNT).mapNotNull { n ->
        val name = "covers/cover-%02d.jpg".format(n)
        val bitmap = runCatching { assets.open(name).use { BitmapFactory.decodeStream(it) } }.getOrNull()
            ?: return@mapNotNull null
        squareCrop(bitmap, edge).asImageBitmap().also { bitmap.recycle() }
    }
    return CoverArt(squares)
}

/**
 * Centre cover-fit crop to a square of [edge] px. The source rect is square
 * (min(w,h) on the short side, centred on the long side), so the result never
 * stretches; the destination is a plain scale.
 */
private fun squareCrop(source: Bitmap, edge: Int): Bitmap {
    val side = minOf(source.width, source.height)
    val left = (source.width - side) / 2
    val top = (source.height - side) / 2
    val out = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888)
    Canvas(out).drawBitmap(source, Rect(left, top, left + side, top + side), Rect(0, 0, edge, edge), null)
    return out
}

const val COVER_COUNT = 7
