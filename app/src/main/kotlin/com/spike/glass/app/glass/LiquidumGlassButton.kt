package com.spike.glass.app.glass

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.spike.glass.design.tokens.DesignTokens
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.launch

/**
 * Computed directional stretch/blur/dissolve parameters matching Video 2 (icon stretches,
 * blurs, dissolves and spreads outward the more you drag) and Video 3 (mid-morph icon dissolve).
 */
internal data class DissolveMetrics(
    val amount: Float,
    val primaryScaleX: Float,
    val primaryScaleY: Float,
    val primaryAlpha: Float,
    val echoScaleX: Float,
    val echoScaleY: Float,
    val echoAlpha: Float,
    val blurXPx: Float,
    val blurYPx: Float,
)

internal fun computeDissolveMetrics(
    dragVec: Offset,
    dragDistancePx: Float,
    referenceRadiusPx: Float,
    pressProgress: Float,
    densityPx: Float,
    extraMorphDissolve: Float = 0f,
): DissolveMetrics {
    val safeRadius = referenceRadiusPx.coerceAtLeast(1f)
    val dragRatio = (dragDistancePx / (safeRadius * 1.45f)).coerceIn(0f, 1f)
    val dragT = ((dragRatio - 0.04f) / 0.96f).coerceIn(0f, 1f)
    val dragSmooth = dragT * dragT * (3f - 2f * dragT)
    val dragBoost = dragSmooth * 0.60f + dragT * 0.40f

    val pressP = pressProgress.coerceIn(0f, 1f)
    val amount = (dragBoost * pressP + extraMorphDissolve).coerceIn(0f, 1f)
    if (amount <= 0.002f) {
        return DissolveMetrics(
            amount = 0f,
            primaryScaleX = 1f,
            primaryScaleY = 1f,
            primaryAlpha = 1f,
            echoScaleX = 1f,
            echoScaleY = 1f,
            echoAlpha = 0f,
            blurXPx = 0f,
            blurYPx = 0f,
        )
    }

    val vecLen = hypot(dragVec.x, dragVec.y)
    val ux = if (vecLen > 0.5f) abs(dragVec.x / vecLen) else 0.707f
    val uy = if (vecLen > 0.5f) abs(dragVec.y / vecLen) else 0.707f

    val baseBlurPx = (0.30f * pressP + 6.2f * amount) * densityPx.coerceAtLeast(1f)
    val blurXPx = baseBlurPx * (1f + 0.65f * ux * amount)
    val blurYPx = baseBlurPx * (1f + 0.65f * uy * amount)

    val primaryScaleX = 1f + (0.06f + 0.14f * ux) * amount
    val primaryScaleY = 1f + (0.06f + 0.14f * uy) * amount
    val primaryAlpha = (1f - 0.36f * amount).coerceIn(0f, 1f)

    val echoScaleX = 1f + (0.18f + 0.26f * ux) * amount
    val echoScaleY = 1f + (0.18f + 0.26f * uy) * amount
    val echoAlpha = (0.42f * amount).coerceIn(0f, 0.55f)

    return DissolveMetrics(
        amount = amount,
        primaryScaleX = primaryScaleX,
        primaryScaleY = primaryScaleY,
        primaryAlpha = primaryAlpha,
        echoScaleX = echoScaleX,
        echoScaleY = echoScaleY,
        echoAlpha = echoAlpha,
        blurXPx = blurXPx,
        blurYPx = blurYPx,
    )
}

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
    pressLight: Boolean = false,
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
    val currentReduceMotion by rememberUpdatedState(reduceMotion)
    val lightScope = rememberCoroutineScope()
    val lightProgress = remember(pressLight) {
        if (pressLight) Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } else null
    }
    val currentLightProgress by rememberUpdatedState(lightProgress)
    val lightRenderer = remember(pressLight) {
        if (pressLight) SearchPressLightRenderer() else null
    }
    var lightDownPosition by remember(pressLight) { mutableStateOf(Offset.Zero) }
    var lightPosition by remember(pressLight) { mutableStateOf(Offset.Zero) }
    var lightDragVec by remember(pressLight) { mutableStateOf(Offset.Zero) }
    var lightDragDistance by remember(pressLight) { mutableFloatStateOf(0f) }

    val pressPhysics = remember { GlassPressPhysics(widthDp, heightDp) }.apply {
        setSize(widthDp, heightDp)
        this.reduceMotion = reduceMotion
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
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled) return@awaitEachGesture
                    val d = density.density
                    pressPhysics.pointerDown(down.position.x.toDouble() / d, down.position.y.toDouble() / d)
                    runningTicker = true
                    val activeLight = currentLightProgress
                    if (activeLight != null) {
                        lightDownPosition = down.position
                        lightPosition = down.position
                        lightDragVec = Offset.Zero
                        lightDragDistance = 0f
                        lightScope.launch {
                            if (currentReduceMotion) activeLight.snapTo(1f)
                            else activeLight.animateTo(1f, SEARCH_PRESS_LIGHT_IN_SPRING)
                        }
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            pressPhysics.pointerUp()
                            if (activeLight != null) {
                                lightScope.launch {
                                    if (currentReduceMotion) activeLight.snapTo(0f)
                                    else activeLight.animateTo(0f, SEARCH_PRESS_LIGHT_OUT_SPRING)
                                    if (activeLight.value <= 0.001f) {
                                        lightDragVec = Offset.Zero
                                        lightDragDistance = 0f
                                    }
                                }
                            }
                            val hit = change != null &&
                                change.position.x in -12f..(size.width + 12f) &&
                                change.position.y in -12f..(size.height + 12f)
                            if (hit && change.changedToUp()) {
                                currentOnClick()
                            }
                            break
                        } else {
                            pressPhysics.pointerMove(change.position.x.toDouble() / d, change.position.y.toDouble() / d)
                            if (activeLight != null) {
                                lightPosition = change.position
                                lightDragVec = change.position - lightDownPosition
                                lightDragDistance = hypot(lightDragVec.x, lightDragVec.y)
                            }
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
        val shadowLift = lightProgress?.value?.coerceIn(0f, 1f) ?: 0f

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
                        elevation = (10f + 4.5f * shadowLift).dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = Color.Black.copy(
                            alpha = if (isDark) 0.28f + 0.10f * shadowLift else 0.14f + 0.06f * shadowLift,
                        ),
                        spotColor = Color.Black.copy(
                            alpha = if (isDark) 0.36f + 0.12f * shadowLift else 0.20f + 0.08f * shadowLift,
                        ),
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

        if (lightProgress != null && lightRenderer != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = sX
                        scaleY = sY
                        translationX = driftXPx
                        translationY = driftYPx
                        alpha = viewAlpha
                        shape = CircleShape
                        clip = true
                    }
                    .drawBehind {
                        val p = lightProgress.value.coerceIn(0f, 1f)
                        if (p > 0.001f) {
                            lightRenderer.draw(
                                scope = this,
                                position = lightPosition,
                                dragDistancePx = lightDragDistance,
                                isDark = isDark,
                                progress = p,
                                densityPx = pxPerDp,
                            )
                        }
                    },
            )
        }

        val iconColor = (tintOverride ?: strictIconInk(isDark))
            .copy(alpha = viewAlpha)
        val iconDissolve = if (pressLight && !reduceMotion) {
            computeDissolveMetrics(
                dragVec = lightDragVec,
                dragDistancePx = lightDragDistance,
                referenceRadiusPx = shortSidePx * 0.5f,
                pressProgress = shadowLift,
                densityPx = pxPerDp,
            )
        } else {
            null
        }
        val baseIconScaleX = (1f + 0.08f * (sX - 1f)).coerceIn(0.95f, 1.18f)
        val baseIconScaleY = (1f + 0.08f * (sY - 1f)).coerceIn(0.95f, 1.18f)

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    translationX = driftXPx
                    translationY = driftYPx
                },
        ) {
            if (iconDissolve != null && iconDissolve.echoAlpha > 0.01f) {
                Image(
                    imageVector = icon,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(iconColor),
                    modifier = Modifier
                        .size(iconSize)
                        .graphicsLayer {
                            scaleX = baseIconScaleX * iconDissolve.echoScaleX
                            scaleY = baseIconScaleY * iconDissolve.echoScaleY
                            alpha = iconDissolve.echoAlpha
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                (iconDissolve.blurXPx > 0.25f || iconDissolve.blurYPx > 0.25f)
                            ) {
                                renderEffect = BlurEffect(
                                    radiusX = iconDissolve.blurXPx.coerceAtLeast(0.25f) * 1.45f,
                                    radiusY = iconDissolve.blurYPx.coerceAtLeast(0.25f) * 1.45f,
                                    edgeTreatment = TileMode.Decal,
                                )
                            } else {
                                renderEffect = null
                            }
                        },
                )
            }
            Image(
                imageVector = icon,
                contentDescription = null,
                colorFilter = ColorFilter.tint(iconColor),
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        val dx = iconDissolve?.primaryScaleX ?: 1f
                        val dy = iconDissolve?.primaryScaleY ?: 1f
                        scaleX = baseIconScaleX * dx
                        scaleY = baseIconScaleY * dy
                        alpha = iconDissolve?.primaryAlpha ?: 1f
                        if (iconDissolve != null &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            (iconDissolve.blurXPx > 0.25f || iconDissolve.blurYPx > 0.25f)
                        ) {
                            renderEffect = BlurEffect(
                                radiusX = iconDissolve.blurXPx.coerceAtLeast(0.25f),
                                radiusY = iconDissolve.blurYPx.coerceAtLeast(0.25f),
                                edgeTreatment = TileMode.Decal,
                            )
                        } else {
                            renderEffect = null
                        }
                    },
            )
        }
    }
}

internal val SEARCH_PRESS_LIGHT_IN_SPRING = spring<Float>(
    dampingRatio = 0.92f,
    stiffness = 1200f,
    visibilityThreshold = 0.001f,
)

internal val SEARCH_PRESS_LIGHT_OUT_SPRING = spring<Float>(
    dampingRatio = 0.95f,
    stiffness = 200f,
    visibilityThreshold = 0.001f,
)

internal val CAPSULE_HALO_IN_SPRING = spring<Float>(
    dampingRatio = 0.92f,
    stiffness = 1000f,
    visibilityThreshold = 0.001f,
)

internal val CAPSULE_HALO_OUT_SPRING = spring<Float>(
    dampingRatio = 0.95f,
    stiffness = 220f,
    visibilityThreshold = 0.001f,
)

/**
 * Circular glass button press illumination inspired by 21st.dev liquid-glass-button inset values
 * (~3px opposing specular rim highlights + ~6px inner edge glow) with NO bright center dot under
 * the icon — icon dissolve/spread is handled directly on the icon layer (Video 2).
 */
private const val SEARCH_PRESS_LIGHT_AGSL = """
uniform float2 center;
uniform float discRadius;
uniform float2 position;
uniform float glowRadius;
uniform float density;
uniform float bodyAlpha;
uniform float glowAlpha;
uniform float rimAlpha;
uniform float insetGlowAlpha;
uniform float edgeContrastAlpha;

half4 main(float2 coord) {
    float safeDiscR = max(discRadius, 1.0);
    float safeGlowR = max(glowRadius, 1.0);
    float dScale = max(density, 1.0);

    float2 rel = coord - center;
    float relLen = length(rel);
    float rNorm = relLen / safeDiscR;
    if (rNorm > 1.02) {
        return half4(0.0);
    }

    float insetPx = max(safeDiscR - relLen, 0.0);
    float outerAA = 1.0 - smoothstep(safeDiscR - 0.8, safeDiscR + 0.8, relLen);
    float2 rimDir = relLen > 0.001 ? (rel / relLen) : float2(0.0, -1.0);
    float2 touchRel = position - center;
    float touchLen = length(touchRel);
    float2 touchDir = touchLen > 0.5 ? (touchRel / touchLen) : float2(-0.55, -0.84);

    // 1. Broad diffused radial illumination anchored at touch point (no center dot)
    float u = clamp(distance(coord, position) / safeGlowR, 0.0, 1.0);
    float q = 1.0 - u * u;
    float mist = q * sqrt(max(q, 0.0));
    float touchProximity = exp(-u * u * 2.5) * q;
    float glow = clamp(mist * 0.78 + touchProximity * 0.22, 0.0, 1.0);

    // 2. Crisp ~3px inset opposing specular rim highlight (21st.dev inset 3px highlight)
    float rimWidth = clamp(3.0 * dScale, 2.5, 11.0);
    float rimBand = outerAA * (1.0 - smoothstep(rimWidth * 0.30, rimWidth, insetPx));
    float rimAlign = dot(rimDir, touchDir);
    float nearCatch = smoothstep(-0.20, 0.95, rimAlign);
    float farCaustic = smoothstep(-0.15, 0.95, -rimAlign) * 0.55;
    float topLeftKey = smoothstep(-0.2, 0.95, dot(rimDir, float2(-0.55, -0.84))) * 0.42;
    float bottomRightCaustic = smoothstep(-0.2, 0.95, dot(rimDir, float2(0.55, 0.84))) * 0.32;
    float rimProfile = clamp(0.22 + nearCatch * 0.72 + farCaustic + topLeftKey + bottomRightCaustic, 0.0, 1.45);
    float rim = rimBand * rimProfile;

    // 3. Soft ~6px inset perimeter glow (21st.dev inset 0 0 6px glow)
    float insetGlowWidth = clamp(6.0 * dScale, 6.0, 26.0);
    float insetGlow = outerAA * exp(-insetPx / (insetGlowWidth * 0.58)) *
        (0.32 + 0.48 * nearCatch + 0.20 * farCaustic);

    float whiteA = clamp(
        bodyAlpha + glowAlpha * glow + rimAlpha * rim + insetGlowAlpha * insetGlow,
        0.0,
        0.92
    );

    // 4. Outermost subtle glass bevel hairline (keeps frosted matte silhouette crisp on light bg)
    float edgeBand = outerAA * (1.0 - smoothstep(0.0, max(1.6, 0.65 * dScale), insetPx));
    float edgeDarkA = clamp(edgeContrastAlpha * edgeBand, 0.0, 1.0);

    float dither = (fract(sin(dot(coord, float2(12.9898, 78.233))) * 43758.5453) - 0.5) * (1.0 / 255.0);
    float finalWhiteA = clamp(whiteA + dither, 0.0, 1.0);

    float outA = clamp(edgeDarkA + finalWhiteA * (1.0 - edgeDarkA), 0.0, 1.0);
    if (outA <= 0.0005) {
        return half4(0.0);
    }

    float tintMix = clamp(rim * 0.90 + insetGlow * 0.35 + touchProximity * 0.25, 0.0, 1.0);
    float3 whiteColor = mix(float3(0.94, 0.97, 1.0), float3(1.0, 1.0, 1.0), tintMix);
    float3 bevelColor = float3(0.18, 0.20, 0.24);
    float3 outRgb = clamp(
        bevelColor * edgeDarkA + whiteColor * finalWhiteA * (1.0 - edgeDarkA),
        float3(0.0),
        float3(outA)
    );
    return half4(outRgb, outA);
}
"""

/**
 * Capsule press shader shared by Search capsule (`haloOnly = true`, tab-bar/Now-Playing rim-only
 * glow with less light than buttons) and Done capsule (`haloOnly = false`, full button-level
 * press light with ~3px inset highlights & ~6px inset glow, NO center dot).
 */
private const val CAPSULE_HALO_AGSL = """
uniform float2 size;
uniform float cornerRadius;
uniform float2 position;
uniform float glowRadius;
uniform float density;
uniform float bodyAlpha;
uniform float glowAlpha;
uniform float rimAlpha;
uniform float insetGlowAlpha;
uniform float edgeContrastAlpha;

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 coord) {
    float2 halfSize = max(size * 0.5, float2(1.0));
    float maxR = min(halfSize.x, halfSize.y);
    float r = clamp(cornerRadius, 0.0, maxR);
    float dScale = max(density, 1.0);
    float2 center = halfSize;
    float2 rel = coord - center;

    // Negative inside rounded rect, 0 on boundary, positive outside
    float d = sdRoundBox(rel, halfSize, r);
    if (d > 1.5) {
        return half4(0.0);
    }

    float2 q = abs(rel) - (halfSize - r);
    float2 cornerVec = max(q, 0.0);
    float2 rawNormal;
    if (length(cornerVec) > 0.001) {
        rawNormal = normalize(cornerVec) * sign(rel);
    } else if (q.x > q.y) {
        rawNormal = float2(sign(rel.x), 0.0);
    } else {
        rawNormal = float2(0.0, sign(rel.y));
    }
    if (length(rawNormal) < 0.5) {
        rawNormal = float2(0.0, -1.0);
    }

    float2 touchRel = position - center;
    float touchLen = length(touchRel);
    float2 touchDir = touchLen > 0.5 ? (touchRel / touchLen) : float2(-0.55, -0.84);
    float safeGlowR = max(glowRadius, 1.0);
    float u = clamp(distance(coord, position) / safeGlowR, 0.0, 1.0);
    float fq = 1.0 - u * u;
    float mist = fq * sqrt(max(fq, 0.0));
    float touchProximity = exp(-u * u * 2.8);

    float sdIn = -d;
    float insetPx = max(sdIn, 0.0);
    float outerAA = smoothstep(-0.75, 0.75, sdIn);

    // 1. Crisp ~3px inset opposing specular rim highlight (21st.dev inset 3px highlight)
    float rimWidth = clamp(3.0 * dScale, 2.5, 11.0);
    float rimBand = outerAA * (1.0 - smoothstep(rimWidth * 0.30, rimWidth, insetPx));

    float rimAlign = dot(rawNormal, touchDir);
    float nearCatch = smoothstep(-0.15, 0.95, rimAlign) * 0.55 + touchProximity * 0.85;
    float farCaustic = smoothstep(-0.10, 0.95, -rimAlign) * 0.32;
    float topLeftKey = smoothstep(-0.2, 0.95, dot(rawNormal, float2(-0.55, -0.84))) * 0.34;
    float bottomRightCaustic = smoothstep(-0.2, 0.95, dot(rawNormal, float2(0.55, 0.84))) * 0.26;
    float rimProfile = clamp(0.18 + nearCatch * 0.70 + farCaustic + topLeftKey + bottomRightCaustic, 0.0, 1.48);
    float rim = rimBand * rimProfile;

    // 2. Soft ~6px inset perimeter glow (21st.dev inset 0 0 6px glow)
    float insetGlowWidth = clamp(6.0 * dScale, 6.0, 26.0);
    float insetGlow = outerAA * exp(-insetPx / (insetGlowWidth * 0.62)) *
        (0.24 + 0.52 * touchProximity + 0.24 * clamp(nearCatch, 0.0, 1.0));

    // 3. Touch glow (edge-biased when bodyAlpha is 0 for halo-only capsules)
    float edgeBias = bodyAlpha > 0.001 ? 1.0 : (0.18 + 0.82 * exp(-insetPx / (insetGlowWidth * 1.35)));
    float touchGlow = mist * edgeBias;

    float whiteA = clamp(
        bodyAlpha + rimAlpha * rim + insetGlowAlpha * insetGlow + glowAlpha * touchGlow,
        0.0,
        0.88
    );

    // 4. Outermost subtle glass bevel hairline (light mode only)
    float edgeBand = outerAA * (1.0 - smoothstep(0.0, max(1.6, 0.65 * dScale), insetPx));
    float edgeDarkA = clamp(edgeContrastAlpha * edgeBand, 0.0, 1.0);

    float dither = (fract(sin(dot(coord, float2(12.9898, 78.233))) * 43758.5453) - 0.5) * (1.0 / 255.0);
    float finalWhiteA = clamp(whiteA + dither, 0.0, 1.0);

    float outA = clamp(edgeDarkA + finalWhiteA * (1.0 - edgeDarkA), 0.0, 1.0);
    if (outA <= 0.0005) {
        return half4(0.0);
    }

    float tintMix = clamp(rim * 0.88 + touchProximity * 0.32, 0.0, 1.0);
    float3 whiteColor = mix(float3(0.94, 0.97, 1.0), float3(1.0, 1.0, 1.0), tintMix);
    float3 bevelColor = float3(0.18, 0.20, 0.24);
    float3 outRgb = clamp(
        bevelColor * edgeDarkA + whiteColor * finalWhiteA * (1.0 - edgeDarkA),
        float3(0.0),
        float3(outA)
    );
    return half4(outRgb, outA);
}
"""

private class SearchPressLightRenderer {
    private val shader: Any? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(SEARCH_PRESS_LIGHT_AGSL)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }

    fun draw(
        scope: DrawScope,
        position: Offset,
        dragDistancePx: Float,
        isDark: Boolean,
        progress: Float,
        densityPx: Float,
    ) {
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0.001f) return
        val minDim = scope.size.minDimension
        if (minDim <= 1f) return

        val center = Offset(scope.size.width * 0.5f, scope.size.height * 0.5f)
        val discRadius = minDim * 0.5f
        val glowRadius = minDim * 1.15f

        val dx = position.x - center.x
        val dy = position.y - center.y
        val dist = hypot(dx, dy)
        val maxOffset = discRadius * 0.92f
        val clampedPos = if (dist > maxOffset && dist > 0.001f) {
            val scale = maxOffset / dist
            Offset(center.x + dx * scale, center.y + dy * scale)
        } else {
            position
        }

        val dragRatio = (dragDistancePx / (discRadius * 1.65f)).coerceIn(0f, 1f)
        val dragT = ((dragRatio - 0.05f) / 0.95f).coerceIn(0f, 1f)
        val dragSmooth = dragT * dragT * (3f - 2f * dragT)
        val dragBoost = dragSmooth * 0.65f + dragT * 0.35f

        val bodyAlpha = (if (isDark) 0.018f + 0.045f * dragBoost else 0.032f + 0.088f * dragBoost) * p
        val glowAlpha = (if (isDark) 0.055f + 0.195f * dragBoost else 0.075f + 0.215f * dragBoost) * p
        val rimAlpha = (if (isDark) 0.240f + 0.460f * dragBoost else 0.380f + 0.440f * dragBoost) * p
        val insetGlowAlpha = (if (isDark) 0.090f + 0.160f * dragBoost else 0.130f + 0.190f * dragBoost) * p
        val edgeContrastAlpha = (if (isDark) 0f else 0.085f + 0.055f * dragBoost) * p

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val runtimeShader = shader as? RuntimeShader
            if (runtimeShader != null) {
                runtimeShader.setFloatUniform("center", center.x, center.y)
                runtimeShader.setFloatUniform("discRadius", discRadius)
                runtimeShader.setFloatUniform("position", clampedPos.x, clampedPos.y)
                runtimeShader.setFloatUniform("glowRadius", glowRadius)
                runtimeShader.setFloatUniform("density", densityPx)
                runtimeShader.setFloatUniform("bodyAlpha", bodyAlpha)
                runtimeShader.setFloatUniform("glowAlpha", glowAlpha)
                runtimeShader.setFloatUniform("rimAlpha", rimAlpha)
                runtimeShader.setFloatUniform("insetGlowAlpha", insetGlowAlpha)
                runtimeShader.setFloatUniform("edgeContrastAlpha", edgeContrastAlpha)
                scope.drawRect(
                    brush = ShaderBrush(runtimeShader),
                    blendMode = BlendMode.SrcOver,
                )
                return
            }
        }

        // API < 33 fallback: broad body wash + soft touch glow + ~6px inset glow + ~3px rim highlight
        scope.drawCircle(
            color = Color(0xFFF0F7FF).copy(alpha = bodyAlpha),
            radius = discRadius,
            center = center,
        )
        scope.drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = glowAlpha),
                    0.55f to Color(0xFFF0F7FF).copy(alpha = glowAlpha * 0.40f),
                    1.0f to Color.Transparent,
                ),
                center = clampedPos,
                radius = glowRadius,
            ),
            radius = discRadius,
            center = center,
        )
        val insetStrokePx = (6f * densityPx).coerceIn(4f, discRadius * 0.45f)
        scope.drawCircle(
            color = Color(0xFFF4F9FF).copy(alpha = insetGlowAlpha * 0.55f),
            radius = (discRadius - insetStrokePx * 0.5f).coerceAtLeast(1f),
            center = center,
            style = Stroke(width = insetStrokePx),
        )
        val rimStrokePx = (3f * densityPx).coerceIn(2f, 8f)
        scope.drawCircle(
            color = Color.White.copy(alpha = rimAlpha * 0.72f),
            radius = (discRadius - rimStrokePx * 0.5f).coerceAtLeast(1f),
            center = center,
            style = Stroke(width = rimStrokePx),
        )
        if (edgeContrastAlpha > 0.001f) {
            scope.drawCircle(
                color = Color(0xFF2E333D).copy(alpha = edgeContrastAlpha),
                radius = discRadius - 0.75f,
                center = center,
                style = Stroke(width = 1.5f),
            )
        }
    }
}

internal class CapsulePressHaloRenderer {
    private val shader: Any? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(CAPSULE_HALO_AGSL)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }

    fun draw(
        scope: DrawScope,
        cornerRadiusPx: Float,
        position: Offset,
        dragDistancePx: Float,
        isDark: Boolean,
        progress: Float,
        haloOnly: Boolean = true,
        densityPx: Float = 2.75f,
    ) {
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0.001f) return
        val w = scope.size.width
        val h = scope.size.height
        val minDim = min(w, h)
        if (minDim <= 1f) return

        val clampedPos = Offset(
            x = position.x.coerceIn(0f, w),
            y = position.y.coerceIn(0f, h),
        )
        val glowRadius = max(minDim * 1.15f, max(w, h) * 0.42f)

        val dragRatio = (dragDistancePx / (minDim * 0.95f)).coerceIn(0f, 1f)
        val dragT = ((dragRatio - 0.05f) / 0.95f).coerceIn(0f, 1f)
        val dragSmooth = dragT * dragT * (3f - 2f * dragT)
        val dragBoost = dragSmooth * 0.65f + dragT * 0.35f

        val bodyAlpha: Float
        val glowAlpha: Float
        val rimAlpha: Float
        val insetGlowAlpha: Float
        val edgeContrastAlpha: Float

        if (haloOnly) {
            // Tab bar / Now Playing capsule feel: ONLY halo/rim glows, less light than buttons
            bodyAlpha = 0f
            glowAlpha = (if (isDark) 0.038f + 0.038f * dragBoost else 0.052f + 0.048f * dragBoost) * p
            rimAlpha = (if (isDark) 0.20f + 0.24f * dragBoost else 0.32f + 0.28f * dragBoost) * p
            insetGlowAlpha = (if (isDark) 0.055f + 0.065f * dragBoost else 0.085f + 0.080f * dragBoost) * p
            edgeContrastAlpha = (if (isDark) 0f else 0.075f + 0.040f * dragBoost) * p
        } else {
            // Button-level press light for capsule buttons (e.g. Done): no center dot
            bodyAlpha = (if (isDark) 0.018f + 0.045f * dragBoost else 0.032f + 0.088f * dragBoost) * p
            glowAlpha = (if (isDark) 0.055f + 0.195f * dragBoost else 0.075f + 0.215f * dragBoost) * p
            rimAlpha = (if (isDark) 0.240f + 0.460f * dragBoost else 0.380f + 0.440f * dragBoost) * p
            insetGlowAlpha = (if (isDark) 0.090f + 0.160f * dragBoost else 0.130f + 0.190f * dragBoost) * p
            edgeContrastAlpha = (if (isDark) 0f else 0.085f + 0.055f * dragBoost) * p
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val runtimeShader = shader as? RuntimeShader
            if (runtimeShader != null) {
                runtimeShader.setFloatUniform("size", w, h)
                runtimeShader.setFloatUniform("cornerRadius", cornerRadiusPx)
                runtimeShader.setFloatUniform("position", clampedPos.x, clampedPos.y)
                runtimeShader.setFloatUniform("glowRadius", glowRadius)
                runtimeShader.setFloatUniform("density", densityPx)
                runtimeShader.setFloatUniform("bodyAlpha", bodyAlpha)
                runtimeShader.setFloatUniform("glowAlpha", glowAlpha)
                runtimeShader.setFloatUniform("rimAlpha", rimAlpha)
                runtimeShader.setFloatUniform("insetGlowAlpha", insetGlowAlpha)
                runtimeShader.setFloatUniform("edgeContrastAlpha", edgeContrastAlpha)
                scope.drawRect(
                    brush = ShaderBrush(runtimeShader),
                    blendMode = BlendMode.SrcOver,
                )
                return
            }
        }

        // API < 33 fallback: subtle body (button mode only) + touch glow + ~6px inset glow + ~3px rim
        val cr = cornerRadiusPx.coerceIn(0f, minDim * 0.5f)
        val cornerRadius = CornerRadius(cr, cr)
        if (bodyAlpha > 0.001f) {
            scope.drawRoundRect(
                color = Color(0xFFF0F7FF).copy(alpha = bodyAlpha),
                cornerRadius = cornerRadius,
            )
        }
        scope.drawRoundRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = glowAlpha),
                    0.55f to Color(0xFFF0F7FF).copy(alpha = glowAlpha * 0.35f),
                    1.0f to Color.Transparent,
                ),
                center = clampedPos,
                radius = glowRadius,
            ),
            cornerRadius = cornerRadius,
        )
        val insetStroke = (6f * densityPx).coerceIn(5f, minDim * 0.30f)
        scope.drawRoundRect(
            color = Color(0xFFF0F7FF).copy(alpha = insetGlowAlpha * 0.50f),
            topLeft = Offset(insetStroke * 0.5f, insetStroke * 0.5f),
            size = Size(
                (w - insetStroke).coerceAtLeast(1f),
                (h - insetStroke).coerceAtLeast(1f),
            ),
            cornerRadius = CornerRadius((cr - insetStroke * 0.5f).coerceAtLeast(0f)),
            style = Stroke(width = insetStroke),
        )
        val rimStrokePx = (3f * densityPx).coerceIn(2f, 8f)
        scope.drawRoundRect(
            color = Color.White.copy(alpha = rimAlpha * 0.72f),
            topLeft = Offset(rimStrokePx * 0.5f, rimStrokePx * 0.5f),
            size = Size(
                (w - rimStrokePx).coerceAtLeast(1f),
                (h - rimStrokePx).coerceAtLeast(1f),
            ),
            cornerRadius = CornerRadius((cr - rimStrokePx * 0.5f).coerceAtLeast(0f)),
            style = Stroke(width = rimStrokePx),
        )
        if (edgeContrastAlpha > 0.001f) {
            scope.drawRoundRect(
                color = Color(0xFF2E333D).copy(alpha = edgeContrastAlpha),
                topLeft = Offset(0.75f, 0.75f),
                size = Size(
                    (w - 1.5f).coerceAtLeast(1f),
                    (h - 1.5f).coerceAtLeast(1f),
                ),
                cornerRadius = CornerRadius((cr - 0.75f).coerceAtLeast(0f)),
                style = Stroke(width = 1.5f),
            )
        }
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
