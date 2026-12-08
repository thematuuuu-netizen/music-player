package com.spike.glass.app.ui.nowplaying

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import com.spike.glass.app.theme.LocalLook

/**
 * A Liquid Glass control button for Now Playing.
 *
 * - **Material**: QWEA0's REGULAR material reduced to what a static button
 *   needs — the base tint (`0x24FFFFFF`, straight-alpha ARGB, mapped to
 *   Compose colour) and the hairline rim that stands in for the specular
 *   band. No per-button backdrop capture: the screen's single shared capture
 *   is the only backdrop the app hands to glass (protection rule 1).
 * - **Press feel** (the user-approved touch): press-in shrinks to 0.945 with
 *   the rim brightening; release rides an elastic spring (damping 0.62) that
 *   overshoots and settles. QWEA0 expresses the same press with a 180 ms
 *   in / 320 ms out and a refraction boost; the rim brightening is the static
 *   stand-in for that boost because these buttons do not own a lens.
 *
 * The scale is read inside `graphicsLayer`, so the press animates the button's
 * layer; only the button recomposes once when `pressed` flips.
 */
@Immutable
data class GlassButtonSpec(
    val size: Dp,
    val iconSize: Dp,
    val shape: Shape,
    val fill: Color,
    val rim: Color,
    val rimPressed: Color,
)

/**
 * QWEA0 REGULAR: `baseTint = 0x24FFFFFF`, `specBoost = 1.0`. On our neutral
 * surfaces the same alpha reads as a white lift in dark mode and a faint
 * black tint in light mode; the rim is the 1 dp highlight band scaled to a
 * hairline because these buttons are small.
 */
fun glassButtonSpec(dark: Boolean, size: Dp, iconSize: Dp): GlassButtonSpec =
    GlassButtonSpec(
        size = size,
        iconSize = iconSize,
        shape = RoundedCornerShape(percent = 50),
        fill = if (dark) Color(0x2EFFFFFF) else Color(0x0F000000),
        rim = if (dark) Color(0x33FFFFFF) else Color(0x1F000000),
        rimPressed = if (dark) Color(0x80FFFFFF) else Color(0x40000000),
    )

@Composable
fun GlassIconButton(
    icon: ImageVector,
    label: String,
    spec: GlassButtonSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalLook.current.primary,
    /** Optional glyph scale source, read only in graphicsLayer (liquidum like pop). */
    glyphScale: State<Float>? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // QWEA0/liquidum press feel: liquidum's swell + scale springs for this
    // exact size (see GlassPress.kt), read only inside graphicsLayer.
    val (pressScale, wash) = rememberGlassPressScale(spec.size, pressed)
    val rim by animateColorAsState(
        targetValue = if (pressed) spec.rimPressed else spec.rim,
        label = "buttonRim",
    )

    Box(
        modifier
            .size(spec.size)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(spec.shape)
            .background(spec.fill, spec.shape)
            .drawBehind {
                if (wash > 0.004f) drawCircle(Color.White.copy(alpha = 0.10f * wash))
            }
            .border(Dp.Hairline, rim, spec.shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = null,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier
                .size(spec.iconSize)
                .graphicsLayer {
                    val g = glyphScale?.value ?: 1f
                    scaleX = g
                    scaleY = g
                },
        )
    }
}

