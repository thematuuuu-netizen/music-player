package com.spike.glass.app.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.spike.glass.design.glass.ShaderRenderMode
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.optics.LensOptics
import com.spike.glass.design.physics.SwitchPhysics
import com.spike.glass.design.tokens.DesignTokens
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Liquidum toggle switch (`lib/src/controls/switch.dart`), 63x28dp capsule track inside a
 * `>= 48dp` tall interactive hit area, with a `37x24dp -> 58x38.33dp` clear `LENS_AGSL` thumb.
 */
@Composable
fun LiquidumSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    labelDescription: String = "Toggle",
    activeColor: Color? = null,
    enabled: Boolean = true,
) {
    val backdrop = LocalGlassBackdrop.current
    val themeEnv = LocalGlassThemeEnv.current
    val density = LocalDensity.current
    val currentChecked by rememberUpdatedState(checked)
    val currentOnChanged by rememberUpdatedState(onCheckedChange)
    val currentEnabled by rememberUpdatedState(enabled)

    val reduceMotion = themeEnv?.reduceMotion ?: false
    val isDark = themeEnv?.appearanceSnapshot?.isDark ?: false
    val fallbackAppearance = remember { GlassAppearance(initialDark = isDark) }
    val snap = themeEnv?.appearanceSnapshot ?: fallbackAppearance.snapshot()

    val switchPhysics = remember { SwitchPhysics(initialChecked = checked) }
    switchPhysics.reduceMotion = reduceMotion

    var runningTicker by remember { mutableStateOf(false) }
    var animTick by remember { mutableIntStateOf(0) }
    var posInRoot by remember { mutableStateOf(Offset.Zero) }
    var clockSec by remember { mutableStateOf(0.0) }

    LaunchedEffect(checked) {
        if (switchPhysics.checked != checked) {
            switchPhysics.setChecked(checked, snap = false)
            runningTicker = true
        }
    }

    LaunchedEffect(runningTicker) {
        if (!runningTicker) return@LaunchedEffect
        var lastNs = 0L
        while (runningTicker) {
            withFrameNanos { ns ->
                if (lastNs == 0L) {
                    lastNs = ns
                } else {
                    clockSec += ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                    lastNs = ns
                }
                val active = switchPhysics.tick(clockSec)
                animTick++
                if (!active) {
                    runningTicker = false
                }
            }
        }
    }

    val trackAndBackdropLayer = rememberGraphicsLayer()
    val lensLayer = rememberGraphicsLayer()
    val smallOptics = remember { LensOptics.small(SwitchPhysics.LIFTED_HEIGHT_DP) }

    val hitWidthDp = SwitchPhysics.TRACK_WIDTH_DP.dp
    val hitHeightDp = DesignTokens.MIN_TOUCH_TARGET_DP.dp

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = hitWidthDp, height = hitHeightDp)
            .onGloballyPositioned { coords -> posInRoot = coords.positionInRoot() }
            .semantics {
                role = Role.Switch
                contentDescription = labelDescription
                toggleableState = ToggleableState(currentChecked)
                if (currentEnabled) {
                    onClick(label = labelDescription) {
                        val next = !currentChecked
                        switchPhysics.setChecked(next)
                        runningTicker = true
                        currentOnChanged(next)
                        true
                    }
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled) return@awaitEachGesture
                    val d = density.density
                    switchPhysics.pointerDown(clockSec)
                    runningTicker = true
                    var lastX = down.position.x
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            val next = switchPhysics.pointerUp(clockSec)
                            if (next != currentChecked) {
                                currentOnChanged(next)
                            }
                            break
                        } else {
                            val dx = (change.position.x - lastX) / d.toDouble()
                            lastX = change.position.x
                            if (abs(dx) > 0.01) {
                                switchPhysics.dragBy(dx, clockSec)
                            }
                        }
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            @Suppress("UNUSED_VARIABLE")
            val frameVer = backdrop?.frameVersion?.intValue ?: 0
            @Suppress("UNUSED_VARIABLE")
            val sceneVer = backdrop?.sceneDrawTick?.intValue ?: 0
            @Suppress("UNUSED_VARIABLE")
            val tickVal = animTick

            val pxPerDp = density.density
            val marginPx = ceil(22f * pxPerDp).toInt()
            val cropW = ceil(size.width + 2f * marginPx).toInt().coerceAtLeast(2)
            val cropH = ceil(size.height + 2f * marginPx).toInt().coerceAtLeast(2)
            val cropSize = IntSize(cropW, cropH)

            val trackW = (SwitchPhysics.TRACK_WIDTH_DP * pxPerDp).toFloat()
            val trackH = (SwitchPhysics.TRACK_HEIGHT_DP * pxPerDp).toFloat()
            val trackTop = (size.height - trackH) * 0.5f
            val trackRadius = trackH * 0.5f

            val offColor = Color(if (isDark) SwitchPhysics.OFF_DARK_ARGB else SwitchPhysics.OFF_LIGHT_ARGB)
            val onColor = activeColor ?: Color(if (isDark) SwitchPhysics.ON_DARK_ARGB else SwitchPhysics.ON_LIGHT_ARGB)
            val trackColor = lerp(offColor, onColor, switchPhysics.sweepProgress)
            val alphaMult = if (enabled) 1f else SwitchPhysics.DISABLED_ALPHA

            val lift = switchPhysics.liftProgress
            val thumbCx = switchPhysics.thumbCenterXDp * pxPerDp
            val thumbCy = size.height * 0.5f
            val thumbW = switchPhysics.thumbWidthDp * pxPerDp
            val thumbH = switchPhysics.thumbHeightDp * pxPerDp
            val thumbColor = Color(SwitchPhysics.THUMB_ARGB)

            if (lift > 0.002f && backdrop != null) {
                val relX = posInRoot.x - backdrop.scenePositionInRoot.x
                val relY = posInRoot.y - backdrop.scenePositionInRoot.y
                trackAndBackdropLayer.clip = true
                trackAndBackdropLayer.record(this, layoutDirection, cropSize) {
                    translate(left = -(relX - marginPx), top = -(relY - marginPx)) {
                        drawLayer(backdrop.sceneLayer)
                    }
                    drawRoundRect(
                        color = trackColor.copy(alpha = trackColor.alpha * alphaMult),
                        topLeft = Offset(marginPx.toFloat(), marginPx + trackTop),
                        size = Size(trackW, trackH),
                        cornerRadius = CornerRadius(trackRadius, trackRadius),
                    )
                    if (lift < 1f) {
                        drawRoundRect(
                            color = thumbColor.copy(alpha = (1f - lift) * alphaMult),
                            topLeft = Offset(marginPx + thumbCx - thumbW * 0.5f, marginPx + thumbCy - thumbH * 0.5f),
                            size = Size(thumbW, thumbH),
                            cornerRadius = CornerRadius(thumbH * 0.5f, thumbH * 0.5f),
                        )
                    }
                }

                val fade = (4f * lift).coerceIn(0f, 1f)
                val lensUniforms = LensUniforms(
                    widthPx = cropW.toFloat(),
                    heightPx = cropH.toFloat(),
                    density = pxPerDp,
                    refraction = snap.refraction,
                    lensCx = marginPx + thumbCx,
                    lensCy = marginPx + thumbCy,
                    lensHw = thumbW * 0.5f,
                    lensHh = thumbH * 0.5f,
                    liftProgress = lift,
                    fade = fade,
                    lensScale = 1f,
                    warpDp = smallOptics.warpDp.toFloat(),
                    innerDp = smallOptics.innerDp.toFloat(),
                    innerHeightDp = smallOptics.innerHeightDp.toFloat(),
                    saturation = smallOptics.saturation.toFloat(),
                    faceBlack = smallOptics.faceBlack.toFloat(),
                    topShade = smallOptics.topShade.toFloat(),
                    rimStrength = smallOptics.rimStrength.toFloat(),
                    rimShade = smallOptics.rimShade.toFloat(),
                    dispersionScale = smallOptics.dispersionScale.toFloat(),
                    rimChroma = snap.lensRimChroma,
                    rimLuma = snap.lensRimLuma,
                    rimLift = snap.lensRimLift,
                    shadowStrength = smallOptics.shadowStrength.toFloat(),
                    warpHeightDp = smallOptics.warpHeightDp.toFloat(),
                    aberrationDepthDp = smallOptics.aberrationDepthDp.toFloat(),
                )
                val (mode, fx) = backdrop.shaderHost.buildLensEffect(
                    nativeCanvas = drawContext.canvas.nativeCanvas,
                    uniforms = lensUniforms,
                    onScheduleFrame2 = { backdrop.scheduleFrame2IfNeeded() },
                )

                // Draw track on canvas
                drawRoundRect(
                    color = trackColor.copy(alpha = trackColor.alpha * alphaMult),
                    topLeft = Offset(0f, trackTop),
                    size = Size(trackW, trackH),
                    cornerRadius = CornerRadius(trackRadius, trackRadius),
                )

                if (mode == ShaderRenderMode.RUNTIME_SHADER && fx != null) {
                    lensLayer.clip = false
                    lensLayer.renderEffect = fx
                    lensLayer.alpha = alphaMult
                    lensLayer.record(this, layoutDirection, cropSize) {
                        drawLayer(trackAndBackdropLayer)
                    }
                    translate(left = -marginPx.toFloat(), top = -marginPx.toFloat()) {
                        drawLayer(lensLayer)
                    }
                } else {
                    // Matte lifted thumb fallback
                    drawRoundRect(
                        color = thumbColor.copy(alpha = 0.85f * alphaMult),
                        topLeft = Offset(thumbCx - thumbW * 0.5f, thumbCy - thumbH * 0.5f),
                        size = Size(thumbW, thumbH),
                        cornerRadius = CornerRadius(thumbH * 0.5f, thumbH * 0.5f),
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.9f * alphaMult),
                        topLeft = Offset(thumbCx - thumbW * 0.5f, thumbCy - thumbH * 0.5f),
                        size = Size(thumbW, thumbH),
                        cornerRadius = CornerRadius(thumbH * 0.5f, thumbH * 0.5f),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            } else {
                // Resting state: zero shader passes, crisp track + soft shadow + white pill
                lensLayer.renderEffect = null
                drawRoundRect(
                    color = trackColor.copy(alpha = trackColor.alpha * alphaMult),
                    topLeft = Offset(0f, trackTop),
                    size = Size(trackW, trackH),
                    cornerRadius = CornerRadius(trackRadius, trackRadius),
                )
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.14f * alphaMult),
                    topLeft = Offset(thumbCx - thumbW * 0.5f, thumbCy - thumbH * 0.5f + 1.5.dp.toPx()),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(thumbH * 0.5f, thumbH * 0.5f),
                )
                drawRoundRect(
                    color = thumbColor.copy(alpha = alphaMult),
                    topLeft = Offset(thumbCx - thumbW * 0.5f, thumbCy - thumbH * 0.5f),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(thumbH * 0.5f, thumbH * 0.5f),
                )
            }
        }
    }
}
