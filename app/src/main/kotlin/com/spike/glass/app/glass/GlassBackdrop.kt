package com.spike.glass.app.glass

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.optics.GlassAppearanceSnapshot
import com.spike.glass.design.tokens.AppColorTokens
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.GlassMatteTokens

@Stable
class GlassBackdropState(
    val sceneLayer: GraphicsLayer,
    val shaderHost: HardwareShaderHost,
    val frameVersion: MutableIntState,
    val sceneDrawTick: MutableIntState,
    private val hostView: View,
) {
    var scenePositionInRoot: Offset = Offset.Zero
        internal set

    val scrollInvalidator: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (consumed.x != 0f || consumed.y != 0f) {
                notifySceneChanged()
            }
            return Offset.Zero
        }
    }

    fun notifySceneChanged() {
        sceneDrawTick.intValue = sceneDrawTick.intValue + 1
    }

    fun scheduleFrame2IfNeeded() {
        hostView.postOnAnimation {
            shaderHost.onFrame2ScheduledTick()
            frameVersion.intValue = frameVersion.intValue + 1
        }
    }
}

@Immutable
data class GlassThemeEnv(
    val tokens: AppColorTokens,
    val appearance: GlassAppearance,
    val appearanceSnapshot: GlassAppearanceSnapshot,
    val reduceMotion: Boolean,
    val reduceTransparency: Boolean,
    val highContrast: Boolean,
)

val LocalGlassBackdrop = compositionLocalOf<GlassBackdropState?> { null }
val LocalGlassThemeEnv = compositionLocalOf<GlassThemeEnv?> { null }

@Composable
fun rememberGlassBackdropState(
    shaderHost: HardwareShaderHost = remember { HardwareShaderHost() },
): GlassBackdropState {
    val sceneLayer = rememberGraphicsLayer()
    val frameVersion = remember { mutableIntStateOf(0) }
    val sceneDrawTick = remember { mutableIntStateOf(0) }
    val view = LocalView.current
    return remember(sceneLayer, shaderHost, view) {
        GlassBackdropState(
            sceneLayer = sceneLayer,
            shaderHost = shaderHost,
            frameVersion = frameVersion,
            sceneDrawTick = sceneDrawTick,
            hostView = view,
        )
    }
}

/**
 * Single shared scene backdrop capture (`KNOWN-BUGS.md` §10 & `backdrop-SKILL.md`).
 * Records the scrollable/page content once into `state.sceneLayer` and renders it to screen.
 */
fun Modifier.captureGlassBackdrop(state: GlassBackdropState): Modifier =
    this
        .onGloballyPositioned { coords ->
            state.scenePositionInRoot = coords.positionInRoot()
        }
        .drawWithContent {
            @Suppress("UNUSED_VARIABLE")
            val tick = state.sceneDrawTick.intValue
            state.sceneLayer.record {
                this@drawWithContent.drawContent()
            }
            drawLayer(state.sceneLayer)
        }

/** Shared non-shader Liquidum matte fallback capsule (Frame 1, SW canvas, or API < 31). */
internal fun DrawScope.drawMatteGlassCapsule(
    topLeft: Offset,
    size: Size,
    snapshot: GlassAppearanceSnapshot,
    alphaMultiplier: Float = 1f,
) {
    if (size.width <= 1f || size.height <= 1f || alphaMultiplier <= 0.001f) return
    val radius = minOf(size.width, size.height) * 0.5f
    val corner = CornerRadius(radius, radius)

    // Subtle soft shadow below capsule
    val shadowAlpha = (snapshot.platterShadowStrength * 0.55f * alphaMultiplier).coerceIn(0f, 0.25f)
    if (shadowAlpha > 0.001f) {
        drawRoundRect(
            color = Color.Black.copy(alpha = shadowAlpha),
            topLeft = Offset(topLeft.x, topLeft.y + 3.dp.toPx()),
            size = size,
            cornerRadius = corner,
        )
    }

    val fillBase = Color(if (snapshot.isDark) GlassMatteTokens.MATTE_FILL_DARK_ARGB else GlassMatteTokens.MATTE_FILL_LIGHT_ARGB)
    val fillAlpha = ((0.76f + 0.16f * snapshot.faceFillAlpha) * alphaMultiplier).coerceIn(0.60f, 0.94f)
    drawRoundRect(
        color = fillBase.copy(alpha = fillAlpha),
        topLeft = topLeft,
        size = size,
        cornerRadius = corner,
    )

    val rimColor = if (snapshot.isDark) {
        Color.White.copy(alpha = 0.16f * alphaMultiplier)
    } else {
        Color.White.copy(alpha = 0.65f * alphaMultiplier)
    }
    drawRoundRect(
        color = rimColor,
        topLeft = topLeft,
        size = size,
        cornerRadius = corner,
        style = Stroke(width = 1.dp.toPx()),
    )
}

internal fun tabIconColor(snapshot: GlassAppearanceSnapshot, selected: Boolean, accentColor: Color): Color {
    return if (selected) {
        accentColor
    } else if (snapshot.isDark) {
        Color(GlassMatteTokens.TAB_INK_DARK_ARGB).copy(alpha = 0.78f)
    } else {
        Color(GlassMatteTokens.TAB_INK_LIGHT_ARGB).copy(alpha = 0.78f)
    }
}

internal fun backdropLumaEstimate(tokens: AppColorTokens): Double {
    val bg = tokens.backgroundArgb
    val r = ((bg shr 16) and 0xFF) / 255.0
    val g = ((bg shr 8) and 0xFF) / 255.0
    val b = (bg and 0xFF) / 255.0
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

internal fun checkTouchTargetDp(sizeDp: Float): Float =
    sizeDp.coerceAtLeast(DesignTokens.MIN_TOUCH_TARGET_DP)
