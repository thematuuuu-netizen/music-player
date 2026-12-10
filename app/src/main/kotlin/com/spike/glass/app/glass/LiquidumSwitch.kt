package com.spike.glass.app.glass

import android.graphics.Color as AndroidColor
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.physics.SwitchPhysics
import com.spike.glass.design.tokens.AppColorPalettes
import com.spike.glass.design.tokens.DesignTokens
import kotlin.math.abs
import kotlin.math.roundToInt

private data class SwitchTrackSnapshot(
    val cardSurfaceColor: Color,
    val trackColor: Color,
    val alphaMult: Float,
    val thumbCxPx: Float,
    val thumbWpx: Float,
    val thumbHpx: Float,
    val lift: Float,
)

private class SwitchHostViews(
    val rootFrame: FrameLayout,
    val trackCompose: ComposeView,
    val liftedThumbGlass: BatterySafeLiquidGlassView,
)

/**
 * Liquidum toggle switch (`lib/src/controls/switch.dart`), 63x28dp capsule track inside a
 * `>= 48dp` tall interactive hit area, with a `37x24dp -> 58x38.33dp` clear QWEA0 thumb lens
 * isolated strictly to the switch's own [ComposeView] track backdrop (never scene list behind drawer).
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
    val reduceTransparency = themeEnv?.reduceTransparency ?: false
    val isDark = themeEnv?.appearanceSnapshot?.isDark ?: false
    val fallbackAppearance = remember { GlassAppearance(initialDark = isDark) }
    val snap = themeEnv?.appearanceSnapshot ?: fallbackAppearance.snapshot()

    val switchPhysics = remember { SwitchPhysics(initialChecked = checked) }
    switchPhysics.reduceMotion = reduceMotion

    var runningTicker by remember { mutableStateOf(false) }
    var animTick by remember { mutableIntStateOf(0) }
    var clockSec by remember { mutableStateOf(0.0) }
    var switchHosts by remember { mutableStateOf<SwitchHostViews?>(null) }

    LaunchedEffect(checked) {
        if (switchPhysics.checked != checked) {
            switchPhysics.setChecked(checked, snap = false)
            runningTicker = true
        }
    }

    DisposableEffect(backdrop, switchHosts) {
        val hosts = switchHosts
        if (backdrop != null && hosts != null) {
            backdrop.registerGlassView(hosts.liftedThumbGlass)
        }
        onDispose {
            if (backdrop != null && hosts != null) {
                backdrop.unregisterGlassView(hosts.liftedThumbGlass)
            }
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

    val hitWidthDp = SwitchPhysics.TRACK_WIDTH_DP.dp
    val hitHeightDp = DesignTokens.MIN_TOUCH_TARGET_DP.dp

    val pxPerDp = density.density
    val cardSurfaceColor = Color(
        themeEnv?.tokens?.surfaceArgb ?: AppColorPalettes.tokensFor(isDark).surfaceArgb,
    )
    val offColor = Color(if (isDark) SwitchPhysics.OFF_DARK_ARGB else SwitchPhysics.OFF_LIGHT_ARGB)
    val onColor = activeColor ?: Color(if (isDark) SwitchPhysics.ON_DARK_ARGB else SwitchPhysics.ON_LIGHT_ARGB)

    @Suppress("UNUSED_VARIABLE")
    val tickRead = animTick
    val trackColor = lerp(offColor, onColor, switchPhysics.sweepProgress)
    val alphaMult = if (enabled) 1f else SwitchPhysics.DISABLED_ALPHA
    val lift = switchPhysics.liftProgress
    val thumbWpx = switchPhysics.thumbWidthDp * pxPerDp
    val thumbHpx = switchPhysics.thumbHeightDp * pxPerDp
    val trackWpx = (SwitchPhysics.TRACK_WIDTH_DP * pxPerDp).toFloat()
    val minRestingCxPx = (SwitchPhysics.MIN_THUMB_CENTER_X_DP * pxPerDp).toFloat()
    val maxRestingCxPx = (SwitchPhysics.MAX_THUMB_CENTER_X_DP * pxPerDp).toFloat()
    val clampedThumbCxPx = (switchPhysics.thumbCenterXDp * pxPerDp).coerceIn(minRestingCxPx, maxRestingCxPx)
    val minGlassCxPx = (thumbWpx * 0.5f).coerceAtMost(trackWpx * 0.5f)
    val maxGlassCxPx = (trackWpx - thumbWpx * 0.5f).coerceAtLeast(trackWpx * 0.5f)
    val clampedGlassCxPx = clampedThumbCxPx.coerceIn(minGlassCxPx, maxGlassCxPx)

    val trackState: MutableState<SwitchTrackSnapshot> = remember {
        mutableStateOf(
            SwitchTrackSnapshot(
                cardSurfaceColor = cardSurfaceColor,
                trackColor = trackColor,
                alphaMult = alphaMult,
                thumbCxPx = clampedThumbCxPx,
                thumbWpx = thumbWpx,
                thumbHpx = thumbHpx,
                lift = lift,
            ),
        )
    }
    trackState.value = SwitchTrackSnapshot(
        cardSurfaceColor = cardSurfaceColor,
        trackColor = trackColor,
        alphaMult = alphaMult,
        thumbCxPx = clampedThumbCxPx,
        thumbWpx = thumbWpx,
        thumbHpx = thumbHpx,
        lift = lift,
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = hitWidthDp, height = hitHeightDp)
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
        AndroidView(
            factory = { ctx ->
                val container = object : FrameLayout(ctx) {
                    override fun onTouchEvent(event: MotionEvent): Boolean = false
                }.apply {
                    clipChildren = false
                    clipToPadding = false
                }
                val trackCompose = ComposeView(ctx).apply {
                    isClickable = false
                    isFocusable = false
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    setContent {
                        SwitchTrackCanvas(trackState.value)
                    }
                }
                val thumbGlass = BatterySafeLiquidGlassView(ctx).apply {
                    visibility = View.GONE
                }
                container.addView(
                    trackCompose,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
                container.addView(thumbGlass, FrameLayout.LayoutParams(1, 1))
                SwitchHostViews(container, trackCompose, thumbGlass).also { switchHosts = it }
                container
            },
            update = { _ ->
                val hosts = switchHosts ?: return@AndroidView
                val thumbGlass = hosts.liftedThumbGlass
                if (lift > 0.002f) {
                    val wPx = thumbWpx.roundToInt().coerceAtLeast(2)
                    val hPx = thumbHpx.roundToInt().coerceAtLeast(2)
                    val lp = thumbGlass.layoutParams as FrameLayout.LayoutParams
                    if (lp.width != wPx || lp.height != hPx) {
                        lp.width = wPx
                        lp.height = hPx
                        thumbGlass.layoutParams = lp
                    }
                    Qwea0GlassConfigs.applyTabDroplet(
                        view = thumbGlass,
                        shortSidePx = hPx.toFloat(),
                        isDark = snap.isDark,
                        reduceTransparency = reduceTransparency,
                        isForeground = backdrop?.isForeground ?: true,
                        backdropSource = hosts.trackCompose,
                    )
                    val boxHpx = DesignTokens.MIN_TOUCH_TARGET_DP * pxPerDp
                    thumbGlass.visibility = View.VISIBLE
                    thumbGlass.translationX = clampedGlassCxPx - wPx * 0.5f
                    thumbGlass.translationY = (boxHpx * 0.5f - hPx * 0.5f).coerceIn(0f, (boxHpx - hPx).coerceAtLeast(0f))
                    thumbGlass.alpha = (lift * 4f).coerceIn(0f, 1f) * alphaMult
                    hosts.trackCompose.invalidate()
                    thumbGlass.invalidate()
                } else if (thumbGlass.visibility != View.GONE) {
                    thumbGlass.visibility = View.GONE
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun SwitchTrackCanvas(state: SwitchTrackSnapshot) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        // Opaque isolation backing prevents any underlying drawer/library text (e.g. ":30")
        // from bleeding into QWEA0's lifted CLEAR lens capture (`KNOWN-BUGS.md` §19).
        drawRect(
            color = state.cardSurfaceColor,
            topLeft = Offset.Zero,
            size = size,
        )

        val pxPerDp = density
        val trackW = (SwitchPhysics.TRACK_WIDTH_DP * pxPerDp).toFloat()
        val trackH = (SwitchPhysics.TRACK_HEIGHT_DP * pxPerDp).toFloat()
        val trackTop = (size.height - trackH) * 0.5f
        val trackRadius = trackH * 0.5f

        drawRoundRect(
            color = state.trackColor.copy(alpha = state.trackColor.alpha * state.alphaMult),
            topLeft = Offset(0f, trackTop),
            size = Size(trackW, trackH),
            cornerRadius = CornerRadius(trackRadius, trackRadius),
        )

        val solidThumbAlpha = (1f - state.lift).coerceIn(0f, 1f) * state.alphaMult
        if (solidThumbAlpha > 0.01f) {
            val thumbCy = size.height * 0.5f
            val thumbColor = Color(SwitchPhysics.THUMB_ARGB)
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.14f * solidThumbAlpha),
                topLeft = Offset(
                    state.thumbCxPx - state.thumbWpx * 0.5f,
                    thumbCy - state.thumbHpx * 0.5f + 1.5.dp.toPx(),
                ),
                size = Size(state.thumbWpx, state.thumbHpx),
                cornerRadius = CornerRadius(state.thumbHpx * 0.5f, state.thumbHpx * 0.5f),
            )
            drawRoundRect(
                color = thumbColor.copy(alpha = solidThumbAlpha),
                topLeft = Offset(state.thumbCxPx - state.thumbWpx * 0.5f, thumbCy - state.thumbHpx * 0.5f),
                size = Size(state.thumbWpx, state.thumbHpx),
                cornerRadius = CornerRadius(state.thumbHpx * 0.5f, state.thumbHpx * 0.5f),
            )
        }
    }
}
