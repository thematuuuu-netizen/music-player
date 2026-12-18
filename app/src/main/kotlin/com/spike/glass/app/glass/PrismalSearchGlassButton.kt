package com.spike.glass.app.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.drawPrismalGlass
import com.styropyr0.prismal.drawPrismalGlassTint
import com.styropyr0.prismal.effects.applyPrismalGlassEffects
import com.styropyr0.prismal.interactive.LocalPrismalHapticFeedback
import com.styropyr0.prismal.shapes.PrismalCapsule
import com.styropyr0.prismal.specular.PrismalSpecular
import com.styropyr0.prismal.depth.PrismalDepthShadow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Search-only interaction composition approved for Stage 3F2. Prismal owns the glass rendering;
 * this app-side pointer/light layer replaces only Prismal's fixed full-disc press wash/radius.
 */
@Composable
fun PrismalSearchGlassButton(
    backdrop: PrismalBackdrop,
    isDark: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val animationScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val pressLiftPx = with(density) { 4.dp.toPx() }
    val hapticFeedback = LocalHapticFeedback.current
    val prismalHapticsEnabled = LocalPrismalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    val pressProgress = remember { Animatable(0f, 0.001f) }
    val dragOffset = remember {
        Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)
    }
    var fingerCenter by remember { mutableStateOf(Offset.Zero) }
    val pressSpring = remember { spring<Float>(
        dampingRatio = 0.5f,
        stiffness = 300f,
        visibilityThreshold = 0.001f,
    ) }
    val dragSpring = remember {
        spring(dampingRatio = 0.5f, stiffness = 300f, visibilityThreshold = Offset.VisibilityThreshold)
    }
    val tintAlpha = if (isDark) 0.14f else 0.24f // QWEA0 CLEAR tint in Qwea0GlassHost.kt:182.

    fun invokeClick() {
        if (prismalHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
        currentOnClick()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .drawPrismalGlass(
                backdrop = backdrop,
                shape = { PrismalCapsule() },
                effects = {
                    // Keep PrismalGlassButton v1.0.8's standard blur/vibrancy/lens recipe.
                    applyPrismalGlassEffects(
                        density = density,
                        adaptiveLuminance = false,
                        luminance = 0.5f,
                        blurRadiusPx = with(density) { 8.dp.toPx() },
                        refractionHeightPx = with(density) { 12.dp.toPx() },
                        refractionAmountPx = with(density) { 24.dp.toPx() },
                        saturation = 1.5f,
                        useVibrancy = true,
                    )
                },
                specular = { PrismalSpecular.Default },
                depthShadow = { PrismalDepthShadow.Default },
                layerBlock = {
                    val progress = pressProgress.value
                    val offset = dragOffset.value
                    val width = size.width
                    val height = size.height
                    val scale = lerp(1f, 1f + pressLiftPx / height, progress)

                    val maxOffset = size.minDimension
                    val initialDerivative = 0.05f
                    translationX = maxOffset * tanh(initialDerivative * offset.x / maxOffset)
                    translationY = maxOffset * tanh(initialDerivative * offset.y / maxOffset)

                    val maxDragScale = pressLiftPx / height
                    val offsetAngle = atan2(offset.y, offset.x)
                    scaleX = scale + maxDragScale *
                        abs(cos(offsetAngle) * offset.x / size.maxDimension) *
                        (width / height).coerceAtMost(1f)
                    scaleY = scale + maxDragScale *
                        abs(sin(offsetAngle) * offset.y / size.maxDimension) *
                        (height / width).coerceAtMost(1f)
                },
                onDrawSurface = {
                    // Match the QWEA0 CLEAR button's existing white tint/alpha, not a guessed grey.
                    drawPrismalGlassTint(Color.White, tintAlpha)
                    drawFingerMist(fingerCenter, size, pressProgress.value)
                },
            )
            .pointerInput(enabled, animationScope) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val origin = down.position
                    fingerCenter = origin.clampTo(size.width.toFloat(), size.height.toFloat())
                    animationScope.launch { pressProgress.animateTo(1f, pressSpring) }
                    animationScope.launch { dragOffset.snapTo(Offset.Zero) }

                    var shouldClick = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                fingerCenter = change.position.clampTo(size.width.toFloat(), size.height.toFloat())
                                animationScope.launch { dragOffset.snapTo(change.position - origin) }
                                shouldClick = change.changedToUpIgnoreConsumed() &&
                                    change.position.x in 0f..size.width.toFloat() &&
                                    change.position.y in 0f..size.height.toFloat()
                                break
                            }
                            fingerCenter = change.position.clampTo(size.width.toFloat(), size.height.toFloat())
                            val relative = change.position - origin
                            animationScope.launch { dragOffset.snapTo(relative) }
                        }
                    } finally {
                        // Freeze the light at the last finger point while it fades; only the
                        // press-lift drag offset returns to origin, avoiding a release-position jump.
                        animationScope.launch { pressProgress.animateTo(0f, pressSpring) }
                        animationScope.launch { dragOffset.animateTo(Offset.Zero, dragSpring) }
                    }
                    if (shouldClick) invokeClick()
                }
            }
            .semantics {
                role = Role.Button
                onClick(label = "Search") {
                    if (!enabled) false else {
                        invokeClick()
                        true
                    }
                }
            },
        content = content,
    )
}

private fun Offset.clampTo(width: Float, height: Float): Offset = Offset(
    x = x.coerceIn(0f, width),
    y = y.coerceIn(0f, height),
)

/** Local, transparent-ended mist; no all-over wash and no visible circle edge. */
private fun DrawScope.drawFingerMist(center: Offset, size: Size, progress: Float) {
    if (progress <= 0f) return
    val radius = size.minDimension * 0.6f
    val brush = Brush.radialGradient(
        colorStops = arrayOf(
            0f to Color.White.copy(alpha = 0.20f * progress),
            0.24f to Color.White.copy(alpha = 0.16f * progress),
            0.64f to Color.White.copy(alpha = 0.055f * progress),
            1f to Color.Transparent,
        ),
        center = center,
        radius = radius,
    )
    drawCircle(brush = brush, radius = radius, center = center)
}
