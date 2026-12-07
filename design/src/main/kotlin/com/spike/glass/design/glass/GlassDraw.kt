package com.spike.glass.design.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

internal fun Modifier.solidFill(color: Color): Modifier = drawBehind { drawRect(color) }

/** خط لبه بالا با ضخامت یک پیکسل (hairline)، روی محتوا. */
internal fun Modifier.topEdge(color: Color): Modifier = drawWithContent {
    drawContent()
    drawRect(color, size = Size(size.width, 1f))
}

/** قرص ساده سکون: فیل شفاف + لبه نازک؛ فقط draw، بدون شیدر. */
internal fun pillRestModifier(spec: PillSpec): Modifier =
    Modifier
        .background(spec.fill, spec.shape)
        .border(Dp.Hairline, spec.edge, spec.shape)
