package com.spike.glass.app.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * آیکن‌های خطی مینیمال (شبکه ۲۴×۲۴، قلم گرد). همه ImageVector سفارشی‌اند؛ رنگ با ColorFilter.tint می‌آید.
 */
object AppIcons {
    val Songs: ImageVector by lazy {
        icon("Songs") {
            inkPath {
                moveTo(9f, 18f); lineTo(9f, 6f); lineTo(19f, 4f); lineTo(19f, 16f)
            }
            inkPath {
                circle(6.5f, 18f, 2.5f)
                circle(16.5f, 16f, 2.5f)
            }
        }
    }

    val Artists: ImageVector by lazy {
        icon("Artists") {
            inkPath { circle(12f, 8f, 3.5f) }
            inkPath {
                moveTo(5f, 19.5f)
                curveTo(5f, 16f, 8f, 14f, 12f, 14f)
                curveTo(16f, 14f, 19f, 16f, 19f, 19.5f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        icon("Settings") {
            inkPath {
                moveTo(4f, 6f); lineTo(6.5f, 6f); circle(9f, 6f, 2.5f); moveTo(11.5f, 6f); lineTo(20f, 6f)
                moveTo(4f, 12f); lineTo(12.5f, 12f); circle(15f, 12f, 2.5f); moveTo(17.5f, 12f); lineTo(20f, 12f)
                moveTo(4f, 18f); lineTo(5.5f, 18f); circle(8f, 18f, 2.5f); moveTo(10.5f, 18f); lineTo(20f, 18f)
            }
        }
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            inkPath { circle(10.5f, 10.5f, 5.5f) }
            inkPath { moveTo(14.5f, 14.5f); lineTo(19.5f, 19.5f) }
        }
    }

    val Check: ImageVector by lazy {
        icon("Check") {
            inkPath(width = 2f) { moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f) }
        }
    }

    val Play: ImageVector by lazy {
        icon("Play") {
            path(
                fill = Ink, stroke = Ink, strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8f, 5.5f); lineTo(19f, 12f); lineTo(8f, 18.5f); close()
            }
        }
    }

    val Pause: ImageVector by lazy {
        icon("Pause") {
            inkPath(width = 3.5f) {
                moveTo(9f, 6f); lineTo(9f, 18f)
                moveTo(15f, 6f); lineTo(15f, 18f)
            }
        }
    }

    val Next: ImageVector by lazy {
        icon("Next") {
            path(
                fill = Ink, stroke = Ink, strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.5f, 6.5f); lineTo(15.5f, 12f); lineTo(5.5f, 17.5f); close()
            }
            inkPath(width = 2.2f) { moveTo(18.5f, 6f); lineTo(18.5f, 18f) }
        }
    }
}

private val Ink = SolidColor(Color.Black)

private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

private fun ImageVector.Builder.inkPath(width: Float = 1.75f, block: PathBuilder.() -> Unit) {
    path(
        stroke = Ink,
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = block,
    )
}

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx - r, cy)
    arcTo(r, r, 0f, false, false, cx + r, cy)
    arcTo(r, r, 0f, false, false, cx - r, cy)
    close()
}
