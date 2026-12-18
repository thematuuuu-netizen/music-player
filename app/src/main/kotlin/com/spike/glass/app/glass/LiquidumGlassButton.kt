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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ShaderBrush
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
import com.spike.glass.design.tokens.AppColorPalettes
import com.spike.glass.design.tokens.DesignTokens
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.launch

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
                                lightDragDistance = hypot(
                                    change.position.x - lightDownPosition.x,
                                    change.position.y - lightDownPosition.y,
                                )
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
                                scalePeak = max(sX, sY),
                            )
                        }
                    },
            )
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

private val SEARCH_PRESS_LIGHT_IN_SPRING = spring<Float>(
    dampingRatio = 0.92f,
    stiffness = 1200f,
    visibilityThreshold = 0.001f,
)

private val SEARCH_PRESS_LIGHT_OUT_SPRING = spring<Float>(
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

private const val SEARCH_PRESS_LIGHT_AGSL = """
uniform float2 center;
uniform float discRadius;
uniform float2 position;
uniform float glowRadius;
uniform float bodyAlpha;
uniform float glowAlpha;
uniform float centerCoreAlpha;
uniform float rimAlpha;
uniform float edgeContrastAlpha;

half4 main(float2 coord) {
    float safeDiscR = max(discRadius, 1.0);
    float safeGlowR = max(glowRadius, 1.0);

    float2 rel = coord - center;
    float relLen = length(rel);
    float rNorm = relLen / safeDiscR;
    if (rNorm > 1.02) {
        return half4(0.0);
    }

    float2 rimDir = relLen > 0.001 ? (rel / relLen) : float2(0.0, -1.0);
    float2 touchRel = position - center;
    float touchLen = length(touchRel);
    float2 touchDir = touchLen > 0.5 ? (touchRel / touchLen) : float2(-0.502, -0.865);

    // 1. Broad diffused radial illumination anchored at touch point
    float u = clamp(distance(coord, position) / safeGlowR, 0.0, 1.0);
    float q = 1.0 - u * u;
    float mist = q * sqrt(max(q, 0.0));
    float core = exp(-u * u * 2.4) * q;
    float glow = clamp(mist * 0.76 + core * 0.24, 0.0, 1.0);

    // 1b. Luminous center core halo around icon (scales with press & drag; 0 at rNorm >= 0.72)
    float coreU = clamp(rNorm / 0.72, 0.0, 1.0);
    float coreQ = 1.0 - coreU * coreU;
    float centerCore = coreQ * coreQ * (0.72 + 0.28 * exp(-coreU * coreU * 2.8));

    // 2. Crisp Fresnel inner rim specular + softer opposite-side internal caustic
    float rimInner = smoothstep(0.78, 0.942, rNorm);
    float rimOuter = 1.0 - smoothstep(0.958, 0.985, rNorm);
    float rimBand = rimInner * rimOuter;
    float rimAlign = dot(rimDir, touchDir);
    float nearCatch = smoothstep(-0.25, 0.95, rimAlign);
    float farCaustic = smoothstep(-0.15, 0.95, -rimAlign) * 0.52;
    float topKey = smoothstep(-0.2, 0.95, dot(rimDir, float2(-0.502, -0.865))) * 0.35;
    float rimProfile = clamp(0.24 + nearCatch * 0.76 + farCaustic + topKey, 0.0, 1.35);
    float rim = rimBand * rimProfile;

    // 3. Soft internal edge meniscus sheen
    float meniscus = smoothstep(0.55, 0.91, rNorm) * (1.0 - smoothstep(0.95, 0.985, rNorm));
    float meniscusLit = meniscus * (0.25 + 0.55 * nearCatch + 0.20 * farCaustic);

    float whiteA = clamp(
        bodyAlpha + glowAlpha * glow + centerCoreAlpha * centerCore + rimAlpha * (rim * 0.85 + meniscusLit * 0.28),
        0.0,
        0.94
    );

    // 4. Outermost subtle glass bevel hairline (keeps silhouette crisp on plain light bg)
    float edgeBand = smoothstep(0.945, 0.978, rNorm) * (1.0 - smoothstep(0.990, 1.002, rNorm));
    float edgeDarkA = clamp(edgeContrastAlpha * edgeBand, 0.0, 1.0);

    float dither = (fract(sin(dot(coord, float2(12.9898, 78.233))) * 43758.5453) - 0.5) * (1.0 / 255.0);
    float finalWhiteA = clamp(whiteA + dither, 0.0, 1.0);

    // Exact Porter-Duff SrcOver: bevel hairline over cool-white glass light
    float outA = clamp(edgeDarkA + finalWhiteA * (1.0 - edgeDarkA), 0.0, 1.0);
    if (outA <= 0.0005) {
        return half4(0.0);
    }

    float tintMix = clamp(rim * 0.9 + core * 0.4 + centerCore * clamp(centerCoreAlpha * 2.5, 0.0, 0.6), 0.0, 1.0);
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

private const val CAPSULE_HALO_AGSL = """
uniform float2 size;
uniform float cornerRadius;
uniform float2 position;
uniform float glowRadius;
uniform float glowAlpha;
uniform float rimAlpha;
uniform float meniscusAlpha;
uniform float edgeContrastAlpha;

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 coord) {
    float2 halfSize = max(size * 0.5, float2(1.0));
    float maxR = min(halfSize.x, halfSize.y);
    float r = clamp(cornerRadius, 0.0, maxR);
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
    float2 touchDir = touchLen > 0.5 ? (touchRel / touchLen) : float2(-0.502, -0.865);
    float safeGlowR = max(glowRadius, 1.0);
    float u = clamp(distance(coord, position) / safeGlowR, 0.0, 1.0);
    float fq = 1.0 - u * u;
    float mist = fq * sqrt(max(fq, 0.0));
    float touchProximity = exp(-u * u * 3.0);

    float sdIn = -d;
    float inset = max(sdIn, 0.0);
    float outerAA = smoothstep(-0.75, 0.75, sdIn);

    // 1. Crisp Fresnel inner rim specular
    float rimWidth = clamp(maxR * 0.075, 2.2, 4.5);
    float rimBand = outerAA * (1.0 - smoothstep(rimWidth * 0.45, rimWidth * 1.45, inset));

    float rimAlign = dot(rawNormal, touchDir);
    float nearCatch = smoothstep(-0.15, 0.95, rimAlign) * 0.55 + touchProximity * 0.85;
    float farCaustic = smoothstep(-0.10, 0.95, -rimAlign) * 0.28;
    float topKey = smoothstep(-0.2, 0.95, dot(rawNormal, float2(-0.502, -0.865))) * 0.24;
    float rimProfile = clamp(0.18 + nearCatch * 0.72 + farCaustic + topKey, 0.0, 1.45);
    float rim = rimBand * rimProfile;

    // 2. Soft internal edge meniscus halo (fades quickly inward so content stays crisp)
    float meniscusWidth = clamp(maxR * 0.42, 16.0, 36.0);
    float meniscus = outerAA * exp(-inset / (meniscusWidth * 0.48)) * (1.0 - smoothstep(meniscusWidth * 0.5, meniscusWidth, inset));
    float meniscusLit = meniscus * (0.20 + 0.55 * touchProximity + 0.25 * clamp(nearCatch, 0.0, 1.0));

    // 3. Subtle edge-biased touch glow
    float edgeMask = 0.22 + 0.78 * exp(-inset / (meniscusWidth * 0.85));
    float touchGlow = mist * edgeMask;

    float whiteA = clamp(
        rimAlpha * rim + meniscusAlpha * meniscusLit + glowAlpha * touchGlow,
        0.0,
        0.82
    );

    // 4. Outermost subtle glass bevel hairline (light mode only)
    float edgeBand = outerAA * (1.0 - smoothstep(0.0, 1.8, inset));
    float edgeDarkA = clamp(edgeContrastAlpha * edgeBand, 0.0, 1.0);

    float dither = (fract(sin(dot(coord, float2(12.9898, 78.233))) * 43758.5453) - 0.5) * (1.0 / 255.0);
    float finalWhiteA = clamp(whiteA + dither, 0.0, 1.0);

    float outA = clamp(edgeDarkA + finalWhiteA * (1.0 - edgeDarkA), 0.0, 1.0);
    if (outA <= 0.0005) {
        return half4(0.0);
    }

    float tintMix = clamp(rim * 0.85 + touchProximity * 0.35, 0.0, 1.0);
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
        scalePeak: Float,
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

        val dragNorm = (dist / (discRadius * 1.35f)).coerceIn(0f, 1f)
        val swellNorm = ((scalePeak - 1f) / 0.12f).coerceIn(0f, 1f)

        // Smoothstep deadzone below 0.25 (~6dp on a 48dp button) preserves approved v3 normal-press look exactly
        val dragRatio = (dragDistancePx / (discRadius * 1.45f)).coerceIn(0f, 1f)
        val dragT = ((dragRatio - 0.25f) / 0.75f).coerceIn(0f, 1f)
        val dragBoost = dragT * dragT * (3f - 2f * dragT)

        val centerCoreAlpha = if (isDark) {
            (0.04f + (0.04f * swellNorm + 0.09f * dragNorm) * p + 0.16f * dragBoost) * p
        } else {
            (0.08f + (0.08f * swellNorm + 0.20f * dragNorm) * p + 0.18f * dragBoost) * p
        }

        val bodyAlpha = (if (isDark) 0.08f else 0.16f) * p
        val glowAlpha = (if (isDark) 0.20f + 0.10f * dragBoost else 0.28f + 0.08f * dragBoost) * p
        val rimAlpha = (if (isDark) 0.50f + 0.30f * dragBoost else 0.80f + 0.16f * dragBoost) * p
        val edgeContrastAlpha = (if (isDark) 0f else 0.16f) * p

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val runtimeShader = shader as? RuntimeShader
            if (runtimeShader != null) {
                runtimeShader.setFloatUniform("center", center.x, center.y)
                runtimeShader.setFloatUniform("discRadius", discRadius)
                runtimeShader.setFloatUniform("position", clampedPos.x, clampedPos.y)
                runtimeShader.setFloatUniform("glowRadius", glowRadius)
                runtimeShader.setFloatUniform("bodyAlpha", bodyAlpha)
                runtimeShader.setFloatUniform("glowAlpha", glowAlpha)
                runtimeShader.setFloatUniform("centerCoreAlpha", centerCoreAlpha)
                runtimeShader.setFloatUniform("rimAlpha", rimAlpha)
                runtimeShader.setFloatUniform("edgeContrastAlpha", edgeContrastAlpha)
                scope.drawRect(
                    brush = ShaderBrush(runtimeShader),
                    blendMode = BlendMode.SrcOver,
                )
                return
            }
        }

        // API < 33 fallback: broad body wash + soft touch glow + center core glow + inner specular rim
        scope.drawCircle(
            color = Color(0xFFF0F7FF).copy(alpha = bodyAlpha),
            radius = discRadius,
            center = center,
        )
        scope.drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = glowAlpha),
                    0.55f to Color(0xFFF0F7FF).copy(alpha = glowAlpha * 0.42f),
                    1.0f to Color.Transparent,
                ),
                center = clampedPos,
                radius = glowRadius,
            ),
            radius = discRadius,
            center = center,
        )
        if (centerCoreAlpha > 0.001f) {
            val coreRadius = discRadius * 0.72f
            scope.drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = centerCoreAlpha),
                        0.48f to Color(0xFFF6FAFF).copy(alpha = centerCoreAlpha * 0.48f),
                        1.0f to Color.Transparent,
                    ),
                    center = center,
                    radius = coreRadius,
                ),
                radius = coreRadius,
                center = center,
            )
        }
        val strokePx = (discRadius * 0.055f).coerceAtLeast(1.5f)
        scope.drawCircle(
            color = Color.White.copy(alpha = rimAlpha * 0.65f),
            radius = discRadius - strokePx * 0.65f,
            center = center,
            style = Stroke(width = strokePx),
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

        val dragRatio = (dragDistancePx / (minDim * 0.90f)).coerceIn(0f, 1f)
        val dragT = ((dragRatio - 0.06f) / 0.94f).coerceIn(0f, 1f)
        val dragBoost = dragT * dragT * (3f - 2f * dragT)

        // Subtle rim/halo + soft edge-biased touch glow (less light than buttons; no body wash / center core)
        val glowAlpha = (if (isDark) 0.045f + 0.040f * dragBoost else 0.06f + 0.05f * dragBoost) * p
        val rimAlpha = (if (isDark) 0.20f + 0.22f * dragBoost else 0.34f + 0.26f * dragBoost) * p
        val meniscusAlpha = (if (isDark) 0.055f + 0.050f * dragBoost else 0.09f + 0.07f * dragBoost) * p
        val edgeContrastAlpha = (if (isDark) 0f else 0.08f + 0.04f * dragBoost) * p

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val runtimeShader = shader as? RuntimeShader
            if (runtimeShader != null) {
                runtimeShader.setFloatUniform("size", w, h)
                runtimeShader.setFloatUniform("cornerRadius", cornerRadiusPx)
                runtimeShader.setFloatUniform("position", clampedPos.x, clampedPos.y)
                runtimeShader.setFloatUniform("glowRadius", glowRadius)
                runtimeShader.setFloatUniform("glowAlpha", glowAlpha)
                runtimeShader.setFloatUniform("rimAlpha", rimAlpha)
                runtimeShader.setFloatUniform("meniscusAlpha", meniscusAlpha)
                runtimeShader.setFloatUniform("edgeContrastAlpha", edgeContrastAlpha)
                scope.drawRect(
                    brush = ShaderBrush(runtimeShader),
                    blendMode = BlendMode.SrcOver,
                )
                return
            }
        }

        // API < 33 fallback: subtle touch glow + edge meniscus + crisp inner specular rim
        val cr = cornerRadiusPx.coerceIn(0f, minDim * 0.5f)
        val cornerRadius = CornerRadius(cr, cr)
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
        val meniscusStroke = (minDim * 0.14f).coerceIn(6f, 22f)
        scope.drawRoundRect(
            color = Color(0xFFF0F7FF).copy(alpha = meniscusAlpha * 0.45f),
            topLeft = Offset(meniscusStroke * 0.5f, meniscusStroke * 0.5f),
            size = Size(
                (w - meniscusStroke).coerceAtLeast(1f),
                (h - meniscusStroke).coerceAtLeast(1f),
            ),
            cornerRadius = CornerRadius((cr - meniscusStroke * 0.5f).coerceAtLeast(0f)),
            style = Stroke(width = meniscusStroke),
        )
        val strokePx = (minDim * 0.03f).coerceIn(1.5f, 3.5f)
        scope.drawRoundRect(
            color = Color.White.copy(alpha = rimAlpha * 0.70f),
            topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
            size = Size(
                (w - strokePx).coerceAtLeast(1f),
                (h - strokePx).coerceAtLeast(1f),
            ),
            cornerRadius = CornerRadius((cr - strokePx * 0.5f).coerceAtLeast(0f)),
            style = Stroke(width = strokePx),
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
