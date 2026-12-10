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
 * Line icons on a 24×24 grid with round caps, one 1.75 dp stroke. All are
 * custom ImageVectors tinted with ColorFilter at the call site — no icon
 * fonts, no Material icons, no emoji.
 */
object AppIcons {
    val Home: ImageVector by lazy {
        icon("Home") {
            inkPath {
                moveTo(3.5f, 10.5f); lineTo(12f, 3.5f); lineTo(20.5f, 10.5f)
            }
            inkPath {
                moveTo(5.5f, 9.5f); lineTo(5.5f, 20f); lineTo(18.5f, 20f); lineTo(18.5f, 9.5f)
            }
        }
    }

    val Albums: ImageVector by lazy {
        icon("Albums") {
            inkPath { circle(12f, 12f, 8.5f) }
            inkPath { circle(12f, 12f, 3f) }
        }
    }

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

    val Playlists: ImageVector by lazy {
        icon("Playlists") {
            inkPath {
                moveTo(4f, 7f); lineTo(16f, 7f)
                moveTo(4f, 12f); lineTo(16f, 12f)
                moveTo(4f, 17f); lineTo(11f, 17f)
            }
            inkPath(width = 1.9f) { moveTo(18.5f, 13f); lineTo(18.5f, 21f) }
            inkPath { circle(16f, 21f, 2.4f) }
        }
    }

    val Favorite: ImageVector by lazy {
        icon("Favorite") {
            inkPath {
                moveTo(12f, 20f)
                curveTo(12f, 20f, 4f, 14.6f, 4f, 9.6f)
                curveTo(4f, 7f, 6f, 5f, 8.5f, 5f)
                curveTo(10f, 5f, 11.2f, 5.8f, 12f, 7f)
                curveTo(12.8f, 5.8f, 14f, 5f, 15.5f, 5f)
                curveTo(18f, 5f, 20f, 7f, 20f, 9.6f)
                curveTo(20f, 14.6f, 12f, 20f, 12f, 20f)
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

    val Previous: ImageVector by lazy {
        icon("Previous") {
            path(
                fill = Ink, stroke = Ink, strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(18.5f, 6.5f); lineTo(8.5f, 12f); lineTo(18.5f, 17.5f); close()
            }
            inkPath(width = 2.2f) { moveTo(5.5f, 6f); lineTo(5.5f, 18f) }
        }
    }

    val Shuffle: ImageVector by lazy {
        icon("Shuffle") {
            inkPath {
                moveTo(4f, 7f); lineTo(7f, 7f); curveTo(10f, 7f, 12f, 17f, 15f, 17f); lineTo(19f, 17f)
            }
            inkPath {
                moveTo(4f, 17f); lineTo(6f, 17f); curveTo(7.6f, 17f, 8.4f, 15.4f, 9.4f, 13.4f)
            }
            inkPath {
                moveTo(12.6f, 10.6f); curveTo(13.6f, 8.6f, 14.4f, 7f, 16f, 7f); lineTo(19f, 7f)
            }
            inkPath(width = 1.9f) {
                moveTo(16.5f, 4.5f); lineTo(19f, 7f); lineTo(16.5f, 9.5f)
                moveTo(16.5f, 14.5f); lineTo(19f, 17f); lineTo(16.5f, 19.5f)
            }
        }
    }

    val Repeat: ImageVector by lazy {
        icon("Repeat") {
            inkPath {
                moveTo(17f, 3.5f); lineTo(20f, 6.5f); lineTo(17f, 9.5f)
            }
            inkPath {
                moveTo(20f, 6.5f); lineTo(7f, 6.5f)
                curveTo(5f, 6.5f, 4f, 8f, 4f, 10f); lineTo(4f, 11f)
            }
            inkPath {
                moveTo(7f, 20.5f); lineTo(4f, 17.5f); lineTo(7f, 14.5f)
            }
            inkPath {
                moveTo(4f, 17.5f); lineTo(17f, 17.5f)
                curveTo(19f, 17.5f, 20f, 16f, 20f, 14f); lineTo(20f, 13f)
            }
        }
    }

    val Lyrics: ImageVector by lazy {
        icon("Lyrics") {
            inkPath {
                moveTo(4f, 6f); lineTo(20f, 6f)
                moveTo(4f, 11f); lineTo(15f, 11f)
                moveTo(4f, 16f); lineTo(12f, 16f)
            }
        }
    }

    val Sleep: ImageVector by lazy {
        icon("Sleep") {
            inkPath { circle(11f, 13f, 7.5f) }
            inkPath {
                moveTo(13f, 5f); lineTo(17.5f, 5f); lineTo(13f, 9.5f); lineTo(17.5f, 9.5f)
            }
            inkPath(width = 1.6f) { moveTo(16.5f, 15f); lineTo(19.5f, 15f); lineTo(16.5f, 18f); lineTo(19.5f, 18f) }
        }
    }

    val Queue: ImageVector by lazy {
        icon("Queue") {
            inkPath {
                moveTo(4f, 6f); lineTo(15f, 6f)
                moveTo(4f, 11f); lineTo(15f, 11f)
                moveTo(4f, 16f); lineTo(11f, 16f)
            }
            inkPath(width = 1.9f) { moveTo(19f, 12f); lineTo(19f, 20f) }
            inkPath { circle(16.6f, 20f, 2.4f) }
        }
    }

    val More: ImageVector by lazy {
        icon("More") {
            inkPath(width = 2.4f) {
                circle(5f, 12f, 1.2f)
                circle(12f, 12f, 1.2f)
                circle(19f, 12f, 1.2f)
            }
        }
    }

    val Share: ImageVector by lazy {
        icon("Share") {
            inkPath {
                moveTo(12f, 15f); lineTo(12f, 3.5f)
                moveTo(8.5f, 7f); lineTo(12f, 3.5f); lineTo(15.5f, 7f)
            }
            inkPath {
                moveTo(7f, 11f); lineTo(5.5f, 11f); lineTo(5.5f, 20.5f); lineTo(18.5f, 20.5f); lineTo(18.5f, 11f); lineTo(17f, 11f)
            }
        }
    }

    val Heart: ImageVector by lazy {
        icon("Heart") {
            path(
                fill = Ink, stroke = Ink, strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 20f)
                curveTo(12f, 20f, 4f, 14.6f, 4f, 9.6f)
                curveTo(4f, 7f, 6f, 5f, 8.5f, 5f)
                curveTo(10f, 5f, 11.2f, 5.8f, 12f, 7f)
                curveTo(12.8f, 5.8f, 14f, 5f, 15.5f, 5f)
                curveTo(18f, 5f, 20f, 7f, 20f, 9.6f)
                curveTo(20f, 14.6f, 12f, 20f, 12f, 20f)
            }
        }
    }

    val HeartOutline: ImageVector get() = Favorite

    val Menu: ImageVector by lazy {
        icon("Menu") {
            inkPath {
                moveTo(4f, 7f); lineTo(20f, 7f)
                moveTo(4f, 12f); lineTo(20f, 12f)
                moveTo(4f, 17f); lineTo(20f, 17f)
            }
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            inkPath { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
        }
    }

    val ChevronDown: ImageVector by lazy {
        icon("ChevronDown") {
            inkPath(width = 2f) { moveTo(6f, 9.5f); lineTo(12f, 15.5f); lineTo(18f, 9.5f) }
        }
    }

    val ChevronLeft: ImageVector by lazy {
        icon("ChevronLeft") {
            inkPath(width = 2f) { moveTo(14.5f, 6f); lineTo(8.5f, 12f); lineTo(14.5f, 18f) }
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("ChevronRight") {
            inkPath(width = 2f) { moveTo(9.5f, 6f); lineTo(15.5f, 12f); lineTo(9.5f, 18f) }
        }
    }

    val Folder: ImageVector by lazy {
        icon("Folder") {
            inkPath {
                moveTo(3.5f, 7f); lineTo(9f, 7f); lineTo(11f, 9.5f); lineTo(20.5f, 9.5f); lineTo(20.5f, 19f); lineTo(3.5f, 19f); close()
            }
        }
    }

    val Equalizer: ImageVector by lazy {
        icon("Equalizer") {
            inkPath {
                moveTo(5f, 20f); lineTo(5f, 13f)
                moveTo(12f, 20f); lineTo(12f, 7f)
                moveTo(19f, 20f); lineTo(19f, 10f)
            }
            inkPath(width = 2.2f) {
                moveTo(3f, 13f); lineTo(7f, 13f)
                moveTo(10f, 7f); lineTo(14f, 7f)
                moveTo(17f, 10f); lineTo(21f, 10f)
            }
        }
    }

    val Stats: ImageVector by lazy {
        icon("Stats") {
            inkPath {
                moveTo(4f, 20f); lineTo(20f, 20f)
                moveTo(7f, 20f); lineTo(7f, 13f)
                moveTo(12f, 20f); lineTo(12f, 8f)
                moveTo(17f, 20f); lineTo(17f, 4.5f)
            }
        }
    }

    val Scan: ImageVector by lazy {
        icon("Scan") {
            inkPath {
                moveTo(4f, 9f); lineTo(4f, 4f); lineTo(9f, 4f)
                moveTo(15f, 4f); lineTo(20f, 4f); lineTo(20f, 9f)
                moveTo(20f, 15f); lineTo(20f, 20f); lineTo(15f, 20f)
                moveTo(9f, 20f); lineTo(4f, 20f); lineTo(4f, 15f)
            }
            inkPath { circle(12f, 12f, 3f) }
        }
    }

    val Info: ImageVector by lazy {
        icon("Info") {
            inkPath { circle(12f, 12f, 8.5f) }
            inkPath {
                moveTo(12f, 11f); lineTo(12f, 16.5f)
                moveTo(12f, 7.5f); lineTo(12f, 7.6f)
            }
        }
    }

    val Donate: ImageVector by lazy {
        icon("Donate") {
            inkPath {
                moveTo(12f, 4f); lineTo(12f, 13f)
                moveTo(8.5f, 9.5f); lineTo(12f, 13f); lineTo(15.5f, 9.5f)
            }
            inkPath {
                moveTo(4.5f, 15f); lineTo(4.5f, 19.5f); lineTo(19.5f, 19.5f); lineTo(19.5f, 15f)
            }
        }
    }

    val Playing: ImageVector by lazy {
        icon("Playing") {
            inkPath(width = 2.4f) {
                moveTo(5f, 14f); lineTo(5f, 10f)
                moveTo(9.5f, 17f); lineTo(9.5f, 7f)
                moveTo(14f, 19f); lineTo(14f, 5f)
                moveTo(18.5f, 16f); lineTo(18.5f, 8f)
            }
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
