package com.spike.glass.app.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.physics.GlassPressPhysics
import com.spike.glass.design.tokens.AppColorPalettes
import com.spike.glass.design.tokens.DesignTokens
import kotlin.math.min

/**
 * Real QWEA0 `CLEAR` (low-blur) glass circular/capsule action button with Liquidum
 * `GlassPressPhysics` spring swell/stretch (`lib/src/glass_press.dart`).
 *
 * Reserved for floating CLEAR actions (`Search`, `Menu/Settings`, `NP Exit`, `NP Lyrics`,
 * `NP Music Settings`) and the Now Playing `Like`, `Shuffle`, and `Repeat` controls explicitly
 * authorized in Phase 5. All other icon buttons use [LiquidumPressIconButton].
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
    searchPressLight: Boolean = false,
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
    val searchLight = remember(searchPressLight) {
        if (searchPressLight) SearchPressLightState() else null
    }
    val searchLightSpring = remember(searchPressLight) {
        if (searchPressLight) {
            spring<Float>(dampingRatio = 0.5f, stiffness = 300f, visibilityThreshold = 0.001f)
        } else {
            null
        }
    }
    LaunchedEffect(searchPressLight, searchLight?.pressed) {
        val light = searchLight ?: return@LaunchedEffect
        val springSpec = searchLightSpring ?: return@LaunchedEffect
        light.progress.animateTo(if (light.pressed) 1f else 0f, springSpec)
    }

    val fallbackAppearance = remember { GlassAppearance(initialDark = false, heightDp = heightDp) }
    val snap = themeEnv?.appearanceSnapshot ?: fallbackAppearance.snapshot()
    val isDark = snap.isDark

    var runningTicker by remember { mutableStateOf(false) }
    var animTick by remember { mutableIntStateOf(0) }
    var glassViewRef by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }

    DisposableEffect(backdrop, glassViewRef) {
        val view = glassViewRef
        if (backdrop != null && view != null) {
            backdrop.registerGlassView(view)
        }
        onDispose {
            if (backdrop != null && view != null) {
                backdrop.unregisterGlassView(view)
            }
        }
    }

    DisposableEffect(backdrop, runningTicker) {
        val endMotion = if (runningTicker) backdrop?.beginAnimationMotion() else null
        onDispose { endMotion?.invoke() }
    }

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

    val pxPerDp = density.density
    val shortSidePx = (min(widthDp, heightDp).toFloat() * pxPerDp).coerceAtLeast(32f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(
                minWidth = DesignTokens.MIN_TOUCH_TARGET_DP.dp,
                minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp,
            )
            .size(width = buttonWidth, height = buttonHeight)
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
            .pointerInput(searchPressLight) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled) return@awaitEachGesture
                    val d = density.density
                    pressPhysics.pointerDown(down.position.x.toDouble() / d, down.position.y.toDouble() / d)
                    runningTicker = true
                    searchLight?.let { light ->
                        light.center = down.position.clampTo(size.width, size.height)
                        light.pressed = true
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            searchLight?.let { light ->
                                change?.let { light.center = it.position.clampTo(size.width, size.height) }
                                light.pressed = false
                            }
                            pressPhysics.pointerUp()
                            val hit = change != null &&
                                change.position.x in -12f..(size.width + 12f) &&
                                change.position.y in -12f..(size.height + 12f)
                            if (hit && change.changedToUp()) {
                                currentOnClick()
                            }
                            break
                        } else {
                            searchLight?.let { light ->
                                light.center = change.position.clampTo(size.width, size.height)
                            }
                            pressPhysics.pointerMove(change.position.x.toDouble() / d, change.position.y.toDouble() / d)
                        }
                    }
                }
            },
    ) {
        @Suppress("UNUSED_VARIABLE")
        val tickRead = animTick
        @Suppress("UNUSED_VARIABLE")
        val sceneRead = backdrop?.sceneDrawTick?.intValue ?: 0
        val driftXPx = pressPhysics.driftXDp * pxPerDp
        val driftYPx = pressPhysics.driftYDp * pxPerDp
        val sX = pressPhysics.scaleX
        val sY = pressPhysics.scaleY
        val viewAlpha = if (enabled) 1f else 0.5f

        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = sX
                        scaleY = sY
                        translationX = driftXPx
                        translationY = driftYPx
                    }
                    .shadow(
                        elevation = 10.dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = if (isDark) 0.28f else 0.14f),
                        spotColor = Color.Black.copy(alpha = if (isDark) 0.36f else 0.20f),
                    ),
            )
            AndroidView(
                factory = { ctx ->
                    BatterySafeLiquidGlassView(ctx).also { glassView ->
                        glassViewRef = glassView
                    }
                },
                update = { glassView ->
                    glassViewRef = glassView
                    val cfg = Qwea0GlassConfigs.configKey(
                        shortSidePx = shortSidePx,
                        isDark = isDark,
                        reduceTransparency = reduceTransparency,
                        isForeground = backdrop?.isForeground ?: true,
                        isDynamic = backdrop?.isDynamicActive ?: false,
                        backdropSource = backdrop?.backdropView,
                    )
                    if (glassView.appliedConfigKey != cfg) {
                        glassView.appliedConfigKey = cfg
                        Qwea0GlassConfigs.applyClearButton(
                            view = glassView,
                            shortSidePx = shortSidePx,
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            isForeground = backdrop?.isForeground ?: true,
                            isDynamic = backdrop?.isDynamicActive ?: false,
                            backdropSource = backdrop?.backdropView,
                        )
                        glassView.invalidate()
                    }
                    glassView.scaleX = sX
                    glassView.scaleY = sY
                    glassView.translationX = driftXPx
                    glassView.translationY = driftYPx
                    glassView.alpha = viewAlpha
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        searchLight?.let { light ->
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .graphicsLayer {
                        scaleX = sX
                        scaleY = sY
                        translationX = driftXPx
                        translationY = driftYPx
                    },
            ) {
                drawSearchPressMist(
                    center = light.center,
                    size = size,
                    progress = light.progress.value.coerceIn(0f, 1f),
                    discAlpha = viewAlpha,
                )
            }
        }

        val iconColor = (tintOverride ?: strictIconInk(isDark))
            .copy(alpha = viewAlpha)
        Image(
            imageVector = icon,
            contentDescription = null,
            colorFilter = ColorFilter.tint(iconColor),
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    val iconScale = (1f + 0.08f * (sX - 1f)).coerceIn(0.95f, 1.18f)
                    scaleX = iconScale
                    scaleY = iconScale
                    translationX = driftXPx
                    translationY = driftYPx
                },
        )
    }
}

/**
 * Crisp glass-less action icon button (`>= 48dp` target) driven by Liquidum `GlassPressPhysics`
 * spring swell & stretch, used for transport controls, queue/like/sleep/more, and modal close.
 */
@Composable
fun LiquidumPressIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonWidth: Dp = DesignTokens.MIN_TOUCH_TARGET_DP.dp,
    buttonHeight: Dp = DesignTokens.MIN_TOUCH_TARGET_DP.dp,
    iconSize: Dp = 20.dp,
    tintOverride: Color? = null,
    enabled: Boolean = true,
) {
    val themeEnv = LocalGlassThemeEnv.current
    val density = LocalDensity.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentEnabled by rememberUpdatedState(enabled)

    val widthDp = buttonWidth.value.toDouble()
    val heightDp = buttonHeight.value.toDouble()
    val reduceMotion = themeEnv?.reduceMotion ?: false
    val isDark = themeEnv?.appearanceSnapshot?.isDark ?: false

    val pressPhysics = remember { GlassPressPhysics(widthDp, heightDp) }.apply {
        setSize(widthDp, heightDp)
        this.reduceMotion = reduceMotion
    }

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

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(
                minWidth = DesignTokens.MIN_TOUCH_TARGET_DP.dp,
                minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp,
            )
            .size(width = buttonWidth, height = buttonHeight)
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
        @Suppress("UNUSED_VARIABLE")
        val tickRead = animTick
        val pxPerDp = density.density
        val iconColor = (tintOverride ?: strictIconInk(isDark))
            .copy(alpha = if (enabled) 1f else 0.5f)
        Image(
            imageVector = icon,
            contentDescription = null,
            colorFilter = ColorFilter.tint(iconColor),
            modifier = Modifier
                .size(iconSize)
                .alpha(if (enabled) 1f else 0.5f)
                .graphicsLayer {
                    scaleX = pressPhysics.scaleX
                    scaleY = pressPhysics.scaleY
                    translationX = pressPhysics.driftXDp * pxPerDp
                    translationY = pressPhysics.driftYDp * pxPerDp
                },
        )
    }
}

/** Allocated only for the Search CLEAR disc; other QWEA0 buttons have no added light state. */
private class SearchPressLightState {
    val progress = Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) }
    var center by mutableStateOf(Offset.Zero)
    var pressed by mutableStateOf(false)
}

private fun Offset.clampTo(width: Int, height: Int): Offset = Offset(
    x = x.coerceIn(0f, width.toFloat()),
    y = y.coerceIn(0f, height.toFloat()),
)

/** Search-only QWEA0 disc light: a clipped, Gaussian-shaped radial brush under the icon. */
private fun DrawScope.drawSearchPressMist(
    center: Offset,
    size: androidx.compose.ui.geometry.Size,
    progress: Float,
    discAlpha: Float,
) {
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0f || discAlpha <= 0f) return

    val radius = size.minDimension * 0.55f
    val peakAlpha = 0.22f * p * discAlpha
    val mist = Brush.radialGradient(
        colorStops = arrayOf(
            0f to Color.White.copy(alpha = peakAlpha),
            0.15f to Color.White.copy(alpha = peakAlpha * 0.90f),
            0.32f to Color.White.copy(alpha = peakAlpha * 0.63f),
            0.58f to Color.White.copy(alpha = peakAlpha * 0.22f),
            1f to Color.Transparent,
        ),
        center = center,
        radius = radius,
    )
    drawCircle(brush = mist, center = center, radius = radius)
}
