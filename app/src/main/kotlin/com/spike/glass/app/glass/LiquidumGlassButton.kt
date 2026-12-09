package com.spike.glass.app.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.spike.glass.design.glass.ShaderRenderMode
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.optics.GlassAppearanceSnapshot
import com.spike.glass.design.optics.GlassOptics
import com.spike.glass.design.physics.GlassPressPhysics
import com.spike.glass.design.tokens.AppColorPalettes
import com.spike.glass.design.tokens.DesignTokens
import kotlin.math.ceil
import kotlin.math.min

/**
 * Interactive Liquidum circular/capsule glass button (`lib/src/glass_button.dart` +
 * `lib/src/glass_press.dart`), backed by the shared `GlassBackdropState` and guarded by
 * `HardwareShaderHost`. Zero ticker work at rest.
 */
@Composable
fun LiquidumGlassButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonWidth: Dp = DesignTokens.TOP_ACTION_BUTTON_DP.dp,
    buttonHeight: Dp = DesignTokens.TOP_ACTION_BUTTON_DP.dp,
    iconSize: Dp = DesignTokens.TOP_ACTION_ICON_DP.dp,
    tintOverride: Color? = null,
    enabled: Boolean = true,
) {
    val backdrop = LocalGlassBackdrop.current
    val themeEnv = LocalGlassThemeEnv.current
    val density = LocalDensity.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentEnabled by rememberUpdatedState(enabled)

    val widthDp = buttonWidth.value.toDouble()
    val heightDp = buttonHeight.value.toDouble()
    val reduceMotion = themeEnv?.reduceMotion ?: false
    val reduceTransparency = themeEnv?.reduceTransparency ?: false

    val pressPhysics = remember { GlassPressPhysics(widthDp, heightDp) }.apply {
        setSize(widthDp, heightDp)
        this.reduceMotion = reduceMotion
    }

    val fallbackAppearance = remember { GlassAppearance(initialDark = false, heightDp = heightDp) }
    val snap: GlassAppearanceSnapshot = themeEnv?.appearanceSnapshot ?: fallbackAppearance.snapshot()

    val btnBackdropLayer = rememberGraphicsLayer()
    val btnGlassLayer = rememberGraphicsLayer()
    val vectorPainter = rememberVectorPainter(icon)

    var buttonPosInRoot by remember { mutableStateOf(Offset.Zero) }
    var runningTicker by remember { mutableStateOf(false) }
    var animTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(runningTicker) {
        if (!runningTicker) return@LaunchedEffect
        var lastNs = 0L
        while (runningTicker) {
            withFrameNanos { ns ->
                val dt = if (lastNs == 0L) 1.0 / 60.0 else ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                lastNs = ns
                val active = pressPhysics.tick(dt)
                animTick++
                if (!active) {
                    runningTicker = false
                }
            }
        }
    }

    val shortSideDp = min(widthDp, heightDp)
    val longSideDp = maxOf(widthDp, heightDp)
    val glassOptics = remember(shortSideDp, longSideDp, reduceTransparency) {
        GlassOptics.forDimensions(shortSideDp, longSideDp, reduceTransparency = reduceTransparency)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(
                minWidth = DesignTokens.MIN_TOUCH_TARGET_DP.dp,
                minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp,
            )
            .size(width = buttonWidth, height = buttonHeight)
            .onGloballyPositioned { coords ->
                buttonPosInRoot = coords.positionInRoot()
            }
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
                if (currentEnabled) {
                    onClick(label = contentDescription) {
                        currentOnClick()
                        true
                    }
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled) return@awaitEachGesture
                    val d = density.density
                    pressPhysics.pointerDown(down.position.x.toDouble() / d, down.position.y.toDouble() / d)
                    runningTicker = true
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            pressPhysics.pointerUp()
                            val hit = change != null &&
                                change.position.x in -12f..(size.width + 12f) &&
                                change.position.y in -12f..(size.height + 12f)
                            if (hit && change.changedToUp()) {
                                currentOnClick()
                            }
                            break
                        } else {
                            pressPhysics.pointerMove(change.position.x.toDouble() / d, change.position.y.toDouble() / d)
                        }
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            // Observe frameVersion (Frame 1 -> Frame 2 transition), sceneDrawTick (scroll), and animTick
            @Suppress("UNUSED_VARIABLE")
            val frameVer = backdrop?.frameVersion?.intValue ?: 0
            @Suppress("UNUSED_VARIABLE")
            val sceneVer = backdrop?.sceneDrawTick?.intValue ?: 0
            @Suppress("UNUSED_VARIABLE")
            val tickVal = animTick

            val pxPerDp = density.density
            val marginPx = ceil(26f * pxPerDp).toInt()
            val cropW = ceil(size.width + 2f * marginPx).toInt().coerceAtLeast(2)
            val cropH = ceil(size.height + 2f * marginPx).toInt().coerceAtLeast(2)
            val cropIntSize = IntSize(cropW, cropH)

            val driftX = pressPhysics.driftXDp * pxPerDp
            val driftY = pressPhysics.driftYDp * pxPerDp
            val shapeHw = (size.width * 0.5f) * pressPhysics.scaleX
            val shapeHh = (size.height * 0.5f) * pressPhysics.scaleY
            val shapeCx = marginPx + size.width * 0.5f + driftX
            val shapeCy = marginPx + size.height * 0.5f + driftY

            var renderedShader = false
            if (backdrop != null) {
                val relX = buttonPosInRoot.x - backdrop.scenePositionInRoot.x
                val relY = buttonPosInRoot.y - backdrop.scenePositionInRoot.y
                btnBackdropLayer.clip = true
                btnBackdropLayer.record(this, layoutDirection, cropIntSize) {
                    translate(left = -(relX - marginPx), top = -(relY - marginPx)) {
                        drawLayer(backdrop.sceneLayer)
                    }
                }

                val glowRadiusPx = (pressPhysics.glowRadiusDp * pxPerDp).coerceAtLeast(1f)
                val glowSigmaPx = glowRadiusPx * 0.5f
                val glowInv2Var = 0.5f / (glowSigmaPx * glowSigmaPx)

                val uniforms = GlassButtonUniforms(
                    widthPx = cropW.toFloat(),
                    heightPx = cropH.toFloat(),
                    density = pxPerDp,
                    refraction = snap.refraction,
                    chromaGain = snap.chromaGain,
                    shapeCx = shapeCx,
                    shapeCy = shapeCy,
                    shapeHw = shapeHw,
                    shapeHh = shapeHh,
                    innerDp = glassOptics.innerDp.toFloat(),
                    innerHeightDp = glassOptics.innerHeightDp.toFloat(),
                    washAmount = pressPhysics.pressAmount,
                    shadowStrength = snap.platterShadowStrength,
                    faceBlack = snap.faceBlack,
                    faceWhite = snap.faceWhite,
                    faceFillAlpha = snap.faceFillAlpha,
                    faceFillGray = snap.faceFillGray,
                    rimChroma = snap.platterRimChroma,
                    rimLuma = snap.platterRimLuma,
                    rimLift = snap.platterRimLift,
                    glowCx = marginPx + pressPhysics.glowCenterXDp * pxPerDp,
                    glowCy = marginPx + pressPhysics.glowCenterYDp * pxPerDp,
                    glowInv2Var = glowInv2Var,
                    glowAlpha = pressPhysics.glowAlpha,
                )

                val (mode, fx) = backdrop.shaderHost.buildGlassButtonEffect(
                    nativeCanvas = drawContext.canvas.nativeCanvas,
                    heavySigmaPx = glassOptics.heavySigmaDp.toFloat() * pxPerDp,
                    uniforms = uniforms,
                    onScheduleFrame2 = { backdrop.scheduleFrame2IfNeeded() },
                )

                if (mode != ShaderRenderMode.MATTE_FALLBACK && fx != null) {
                    btnGlassLayer.clip = false
                    btnGlassLayer.renderEffect = fx
                    btnGlassLayer.alpha = if (enabled) 1f else 0.5f
                    btnGlassLayer.record(this, layoutDirection, cropIntSize) {
                        drawLayer(btnBackdropLayer)
                    }
                    translate(left = -marginPx.toFloat(), top = -marginPx.toFloat()) {
                        drawLayer(btnGlassLayer)
                    }
                    renderedShader = true
                }
            }

            if (!renderedShader) {
                btnGlassLayer.renderEffect = null
                drawMatteGlassCapsule(
                    topLeft = Offset(shapeCx - marginPx - shapeHw, shapeCy - marginPx - shapeHh),
                    size = Size(shapeHw * 2f, shapeHh * 2f),
                    snapshot = snap,
                    alphaMultiplier = if (enabled) 1f else 0.5f,
                )
            }

            // Crisp vector icon centered on top (never clipped or baked into a bitmap atlas)
            val iconPx = iconSize.toPx() * (1f + 0.08f * (pressPhysics.scaleX - 1f)).coerceIn(0.95f, 1.15f)
            val iconColor = (tintOverride ?: Color(AppColorPalettes.tokensFor(snap.isDark).textPrimaryArgb))
                .copy(alpha = if (enabled) 1f else 0.5f)
            val iconLeft = size.width * 0.5f + driftX - iconPx * 0.5f
            val iconTop = size.height * 0.5f + driftY - iconPx * 0.5f
            translate(left = iconLeft, top = iconTop) {
                with(vectorPainter) {
                    draw(
                        size = Size(iconPx, iconPx),
                        colorFilter = ColorFilter.tint(iconColor),
                    )
                }
            }
        }
    }
}
