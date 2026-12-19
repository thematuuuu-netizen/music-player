package com.spike.glass.app.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.Song
import com.spike.glass.app.ui.LocalAppFontFamily
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.GlassTab
import io.github.neoruaa.glasmio.core.*
import io.github.neoruaa.glasmio.glass.*
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.icons.*
import io.github.neoruaa.glasmio.scaffold.*
import io.github.neoruaa.glasmio.ui.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

object GlassDockChromeBridge {
    var onMenuClick: (() -> Unit)? by mutableStateOf(null)
}

@Stable
interface DockViewportMetrics {
    val rangePx: Float
    val distanceToStartPx: Float
    val atStart: Boolean
    val atEnd: Boolean
    val isScrolling: Boolean
}

@Stable
class DockScrollCompactState internal constructor(initialCompact: Boolean) {
    var compactTarget by mutableStateOf(initialCompact)
        private set

    internal var compactAnimation: State<Float> = mutableFloatStateOf(if (initialCompact) 1f else 0f)
    /** Unclamped so GlasmioNavigationBar retains spring overshoot for material geometry. */
    val compactProgress: State<Float> = object : State<Float> {
        override val value: Float get() = compactAnimation.value
    }

    internal var scrollHintAnimation: State<Float> = mutableFloatStateOf(0f)
    val scrollHintProgress: State<Float> = object : State<Float> {
        override val value: Float get() = scrollHintAnimation.value
    }

    private var enabled = true
    private var viewportProvider: () -> DockViewportMetrics? = { null }
    private var minimizeDeltaPx = 24f
    private var expandDeltaPx = 18f
    private var minMinimizeOffsetPx = 24f
    private var expandTopOffsetPx = 12f

    private var downAccumPx = 0f
    private var upAccumPx = 0f
    private var lastFlipNanos = 0L

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            if (!enabled) return Offset.Zero
            val dy = -consumed.y
            if (dy == 0f) return Offset.Zero
            val vp = viewportProvider()
            val distance = vp?.distanceToStartPx ?: Float.POSITIVE_INFINITY
            val atStart = vp?.atStart ?: false
            processVerticalDelta(deltaY = dy, distanceFromStartPx = distance, atStart = atStart)
            return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            val vp = viewportProvider()
            if (
                compactTarget &&
                vp != null &&
                (vp.atStart || (vp.distanceToStartPx.isFinite() && vp.distanceToStartPx <= expandTopOffsetPx))
            ) {
                trySetCompact(false)
            }
            return Velocity.Zero
        }
    }

    fun expand() {
        downAccumPx = 0f
        upAccumPx = 0f
        compactTarget = false
        lastFlipNanos = System.nanoTime()
    }

    fun setCompact(compact: Boolean) {
        downAccumPx = 0f
        upAccumPx = 0f
        if (compactTarget != compact) {
            compactTarget = compact
            lastFlipNanos = System.nanoTime()
        }
    }

    fun onTabSwitched() {
        downAccumPx = 0f
        upAccumPx = 0f
        val vp = viewportProvider()
        val distance = vp?.distanceToStartPx ?: Float.POSITIVE_INFINITY
        if (compactTarget && ((vp?.atStart == true) || (distance.isFinite() && distance <= expandTopOffsetPx))) {
            compactTarget = false
            lastFlipNanos = System.nanoTime()
        }
    }

    fun onDirectScroll(deltaY: Float, atStart: Boolean = false) {
        if (!enabled || deltaY == 0f) return
        val distance = if (atStart) 0f else Float.POSITIVE_INFINITY
        processVerticalDelta(deltaY = deltaY, distanceFromStartPx = distance, atStart = atStart)
    }

    internal fun bind(
        enabled: Boolean,
        densityPx: Float,
        viewportProvider: () -> DockViewportMetrics?,
    ) {
        this.enabled = enabled
        this.viewportProvider = viewportProvider
        this.minimizeDeltaPx = MINIMIZE_DELTA_DP * densityPx
        this.expandDeltaPx = EXPAND_DELTA_DP * densityPx
        this.minMinimizeOffsetPx = MINIMIZE_MIN_OFFSET_DP * densityPx
        this.expandTopOffsetPx = EXPAND_TOP_OFFSET_DP * densityPx
    }

    internal fun updateEnabled(enabled: Boolean) {
        this.enabled = enabled
        if (!enabled) {
            downAccumPx = 0f
            upAccumPx = 0f
        }
    }

    internal fun resetAccumulators() {
        downAccumPx = 0f
        upAccumPx = 0f
    }

    private fun processVerticalDelta(
        deltaY: Float,
        distanceFromStartPx: Float,
        atStart: Boolean,
    ) {
        val nearTop = atStart && distanceFromStartPx.isFinite() && distanceFromStartPx <= expandTopOffsetPx
        if (nearTop && compactTarget) {
            trySetCompact(false)
            return
        }
        if (deltaY > 0f) {
            upAccumPx = 0f
            downAccumPx += deltaY
            val pastMinOffset =
                !atStart || !distanceFromStartPx.isFinite() || distanceFromStartPx > minMinimizeOffsetPx
            if (!compactTarget && pastMinOffset && downAccumPx >= minimizeDeltaPx) {
                trySetCompact(true)
            }
        } else {
            downAccumPx = 0f
            upAccumPx += -deltaY
            if (compactTarget && upAccumPx >= expandDeltaPx) {
                trySetCompact(false)
            }
        }
    }

    private fun trySetCompact(target: Boolean) {
        if (compactTarget == target) {
            downAccumPx = 0f
            upAccumPx = 0f
            return
        }
        val now = System.nanoTime()
        if (lastFlipNanos != 0L && now - lastFlipNanos < COOLDOWN_NANOS) {
            return
        }
        downAccumPx = 0f
        upAccumPx = 0f
        compactTarget = target
        lastFlipNanos = now
    }

    companion object {
        private const val MINIMIZE_DELTA_DP = 24f
        private const val MINIMIZE_MIN_OFFSET_DP = 24f
        private const val EXPAND_DELTA_DP = 18f
        private const val EXPAND_TOP_OFFSET_DP = 12f
        private const val COOLDOWN_NANOS = 120_000_000L

        val Saver: Saver<DockScrollCompactState, Boolean> = Saver(
            save = { it.compactTarget },
            restore = { DockScrollCompactState(it) },
        )
    }
}

object DockScrollBridge {
    var activeState: DockScrollCompactState? by mutableStateOf(null)
}

@Composable
fun rememberDockScrollCompactState(
    viewportProvider: () -> DockViewportMetrics?,
    enabled: Boolean = true,
): DockScrollCompactState {
    val state = rememberSaveable(saver = DockScrollCompactState.Saver) {
        DockScrollCompactState(initialCompact = false)
    }
    val densityPx = LocalDensity.current.density
    val reduceMotion = LocalGlassThemeEnv.current?.reduceMotion ?: false
    SideEffect { state.bind(enabled, densityPx, viewportProvider) }
    DisposableEffect(state) {
        DockScrollBridge.activeState = state
        onDispose {
            if (DockScrollBridge.activeState === state) DockScrollBridge.activeState = null
        }
    }
    LaunchedEffect(state, viewportProvider, enabled) {
        var previousActive: Boolean? = null
        snapshotFlow { enabled && (viewportProvider() != null) }.collectLatest { isActive ->
            state.updateEnabled(isActive)
            if (previousActive == true && !isActive) {
                state.resetAccumulators()
            }
            previousActive = isActive
        }
    }
    // Match Glasmio's native 0.8 damping / 0.3 s response compact spring.
    state.compactAnimation = animateFloatAsState(
        targetValue = if (state.compactTarget) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else NAV_COMPACT_SPRING,
        label = "DockCompactProgress",
    )
    return state
}

data class MiniPlayerDisplayState(
    val song: Song?,
    val playbackState: PlaybackUiState,
    val resolvedCoverIndex: Int? = song?.coverIndex,
    val coverSource: CoverLoader.CoverSource = song?.let {
        CoverLoader.CoverSource(
            coverIndex = resolvedCoverIndex,
            artUri = it.albumArtUri,
            fallbackContentUri = it.contentUri,
        )
    } ?: CoverLoader.CoverSource(),
    val resolvedTitle: String = song?.title.orEmpty(),
    val resolvedArtist: String = song?.artist.orEmpty(),
    val haloPhase: Float = 0f,
    val haloBrightness: Float = 1.3f,
    val haloBassLift: Float = 0f,
) {
    val isPlaying: Boolean get() = playbackState == PlaybackUiState.PLAYING
    val hasLoadedTrack: Boolean get() = song != null
}

/**
 * Vector glyph identifiers for dock media controls that are rendered directly via Canvas
 * without depending on optional `SfSymbol` enum entries.
 */
enum class DockControlGlyph {
    Settings,
    Play,
    Pause,
    Next,
}

/**
 * Native Glasmio SF-style symbols and Canvas-rendered control glyphs for the non-tab dock controls.
 */
data class DockSymbols(
    val settings: SfSymbol = SfSymbol.Gearshape,
    val play: DockControlGlyph = DockControlGlyph.Play,
    val pause: DockControlGlyph = DockControlGlyph.Pause,
    val next: DockControlGlyph = DockControlGlyph.Next,
)

private const val OUTER_HORIZONTAL_INSET_DP = 16f
private const val LIST_CLEARANCE_PADDING_DP = 16f

private const val EXPANDED_GAP_H_DP = 10f
private const val EXPANDED_GAP_V_DP = 8f
private const val MINIMIZED_GAP_H_DP = 8f

private const val EXPANDED_MINI_HEIGHT_DP = 56f
private const val MINIMIZED_HEIGHT_DP = 48f
private const val NARROW_SCREEN_WIDTH_DP = 340f

private const val HALO_CYCLE_DURATION_MS = 6500

// Glasmio native compact spring: dampingRatio = 0.8, response = 0.3s -> k = (2*pi / 0.3)^2 ~= 438.65f
private val NAV_COMPACT_SPRING = spring<Float>(
    dampingRatio = 0.8f,
    stiffness = 438.65f,
    visibilityThreshold = 0.001f,
)

private val VISIBLE_DOCK_TABS: List<GlassTab> = listOf(
    GlassTab.HOME,
    GlassTab.SONGS,
    GlassTab.PLAYLISTS,
    GlassTab.FAVORITES,
)

private fun buildDockTabItems(): List<GlasmioTabItem<GlassTab>> = VISIBLE_DOCK_TABS.map { tab ->
    when (tab) {
        GlassTab.HOME -> GlasmioTabItem(
            key = GlassTab.HOME,
            label = "Home",
            symbol = SfSymbol.House,
        )
        GlassTab.SONGS -> GlasmioTabItem(
            key = GlassTab.SONGS,
            label = "Songs",
            symbol = SfSymbol.MusicNote,
        )
        GlassTab.PLAYLISTS -> GlasmioTabItem(
            key = GlassTab.PLAYLISTS,
            label = "Playlists",
            symbol = SfSymbol.MusicNoteList,
        )
        GlassTab.FAVORITES -> GlasmioTabItem(
            key = GlassTab.FAVORITES,
            label = "Favorites",
            symbol = SfSymbol.Heart,
        )
        GlassTab.ARTISTS -> error("Hidden tab: $tab")
        GlassTab.ALBUMS -> error("Hidden tab: $tab")
    }
}

/**
 * Foreground-only tokens for non-glass dock chrome (text, progress arc, art placeholder,
 * optional music-reactive outer halo). All glass faces, rims, refraction and shadows come
 * exclusively from Glasmio native `GlassSurface` / `GlasmioNavigationBar`.
 * Icon ink uses `strictIconInk(isDark)` from `LiquidumGlassButton.kt`.
 */
private data class DockForegroundPalette(
    val iconInk: Color,
    val titleInk: Color,
    val artistInk: Color,
    val accent: Color,
    val progressTrack: Color,
    val artPlaceholder: Color,
    val artShadowAmbient: Color,
    val artShadowSpot: Color,
    val haloColors: List<Color>,
)

private fun dockForegroundPalette(isDark: Boolean): DockForegroundPalette {
    val iconInk = strictIconInk(isDark)
    return if (isDark) {
        DockForegroundPalette(
            iconInk = iconInk,
            titleInk = iconInk,
            artistInk = Color(0xBDDDE3F0),
            accent = Color(0xFF4BA3FF),
            progressTrack = Color(0x3DFFFFFF),
            artPlaceholder = Color(0xFF2B3242),
            artShadowAmbient = Color(0x5C000000),
            artShadowSpot = Color(0x48000000),
            haloColors = listOf(
                Color(0xFF3A9CFF),
                Color(0xFF00E5FF),
                Color(0xFFA56EFF),
                Color(0xFFFF5EA8),
                Color(0xFF3A9CFF),
            ),
        )
    } else {
        DockForegroundPalette(
            iconInk = iconInk,
            titleInk = iconInk,
            artistInk = Color(0xBC2E3442),
            accent = Color(0xFF007AFF),
            progressTrack = Color(0x29000000),
            artPlaceholder = Color(0xFFD9E2EF),
            artShadowAmbient = Color(0x221B2B45),
            artShadowSpot = Color(0x1A0D1B33),
            haloColors = listOf(
                Color(0xFF2B84FF),
                Color(0xFF00CCF5),
                Color(0xFF9361FF),
                Color(0xFFFF59A4),
                Color(0xFF2B84FF),
            ),
        )
    }
}

private fun lerpF(start: Float, stop: Float, t: Float): Float = start + (stop - start) * t

/**
 * Renders crisp SF-proportioned dock control glyphs for `SfSymbol` without relying on
 * an internal font codepoint property.
 */
@Composable
private fun GlasmioNativeSymbol(
    symbol: SfSymbol,
    size: Dp,
    tint: Color,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Medium,
) {
    if (symbol == SfSymbol.Gearshape) {
        GlasmioNativeSymbol(
            glyph = DockControlGlyph.Settings,
            size = size,
            tint = tint,
            modifier = modifier,
            weight = weight,
        )
    } else {
        Canvas(modifier = modifier.size(size)) {
            val s = this.size.minDimension
            val cx = this.size.width * 0.5f
            val cy = this.size.height * 0.5f
            val strokeScale = if (weight >= FontWeight.SemiBold) 0.105f else 0.085f
            drawCircle(
                color = tint,
                radius = s * 0.34f,
                center = Offset(cx, cy),
                style = Stroke(width = s * strokeScale),
            )
        }
    }
}

@Composable
private fun GlasmioNativeSymbol(
    glyph: DockControlGlyph,
    size: Dp,
    tint: Color,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Medium,
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension
        val cx = this.size.width * 0.5f
        val cy = this.size.height * 0.5f
        val strokeScale = if (weight >= FontWeight.SemiBold) 0.105f else 0.085f

        when (glyph) {
            DockControlGlyph.Play -> {
                val strokeW = s * 0.16f
                val path = Path().apply {
                    moveTo(cx - s * 0.20f, cy - s * 0.30f)
                    lineTo(cx + s * 0.31f, cy)
                    lineTo(cx - s * 0.20f, cy + s * 0.30f)
                    close()
                }
                drawPath(path = path, color = tint)
                drawPath(
                    path = path,
                    color = tint,
                    style = Stroke(
                        width = strokeW,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }

            DockControlGlyph.Pause -> {
                val barW = s * 0.21f
                val barH = s * 0.72f
                val gap = s * 0.17f
                val corner = CornerRadius(barW * 0.36f, barW * 0.36f)
                val top = cy - barH * 0.5f
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(cx - gap * 0.5f - barW, top),
                    size = Size(barW, barH),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(cx + gap * 0.5f, top),
                    size = Size(barW, barH),
                    cornerRadius = corner,
                )
            }

            DockControlGlyph.Next -> {
                val strokeW = s * 0.11f
                val path = Path().apply {
                    moveTo(cx - s * 0.31f, cy - s * 0.25f)
                    lineTo(cx + s * 0.10f, cy)
                    lineTo(cx - s * 0.31f, cy + s * 0.25f)
                    close()
                }
                drawPath(path = path, color = tint)
                drawPath(
                    path = path,
                    color = tint,
                    style = Stroke(
                        width = strokeW,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
                val barW = s * 0.125f
                val barH = s * 0.58f
                val corner = CornerRadius(barW * 0.45f, barW * 0.45f)
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(cx + s * 0.215f, cy - barH * 0.5f),
                    size = Size(barW, barH),
                    cornerRadius = corner,
                )
            }

            DockControlGlyph.Settings -> {
                val strokeW = s * strokeScale
                val outerR = s * 0.42f
                val innerR = s * 0.305f
                val holeR = s * 0.145f
                val teeth = 6
                val tipHalf = 0.16
                val baseHalf = 0.25
                val path = Path().apply {
                    for (i in 0 until teeth) {
                        val a = i * (2.0 * PI / teeth) - PI * 0.5
                        val x1 = cx + cos(a - baseHalf).toFloat() * innerR
                        val y1 = cy + sin(a - baseHalf).toFloat() * innerR
                        val x2 = cx + cos(a - tipHalf).toFloat() * outerR
                        val y2 = cy + sin(a - tipHalf).toFloat() * outerR
                        val x3 = cx + cos(a + tipHalf).toFloat() * outerR
                        val y3 = cy + sin(a + tipHalf).toFloat() * outerR
                        val x4 = cx + cos(a + baseHalf).toFloat() * innerR
                        val y4 = cy + sin(a + baseHalf).toFloat() * innerR
                        if (i == 0) moveTo(x1, y1) else lineTo(x1, y1)
                        lineTo(x2, y2)
                        lineTo(x3, y3)
                        lineTo(x4, y4)
                    }
                    close()
                }
                drawPath(
                    path = path,
                    color = tint,
                    style = Stroke(
                        width = strokeW,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
                drawCircle(
                    color = tint,
                    radius = holeR,
                    center = Offset(cx, cy),
                    style = Stroke(width = strokeW),
                )
            }
        }
    }
}

/**
 * Delegates to Glasmio's native `GlassSurface` without referencing the app package's
 * shadowing `LocalGlassBackdrop` (`GlassBackdropState`).
 */
@Composable
private fun DockGlassSurface(
    shape: Shape,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (backdrop != null) {
        GlassSurface(
            material = NavigationGlassMaterial.RegularSmall,
            shape = shape,
            backdrop = backdrop,
            modifier = modifier,
        ) {
            content()
        }
    } else {
        GlassSurface(
            material = NavigationGlassMaterial.RegularSmall,
            shape = shape,
            modifier = modifier,
        ) {
            content()
        }
    }
}

/**
 * Music-reactive outer halo drawn strictly underneath the mini-player's native `GlassSurface`.
 * Never paints over or alters the Glasmio glass refraction plane.
 */
@Composable
private fun MiniPlayerHaloLayer(
    palette: DockForegroundPalette,
    isPlaying: Boolean,
    isDark: Boolean,
    phase: Float,
    brightness: Float,
    bassLift: Float,
    modifier: Modifier = Modifier,
) {
    val safeBrightness = brightness.coerceIn(0.35f, 2.0f)
    val safeBass = bassLift.coerceIn(0f, 1f)
    val baseAlpha = if (isPlaying) {
        (if (isDark) 0.42f else 0.30f) * (safeBrightness / 1.3f).coerceIn(0.45f, 1.35f)
    } else {
        if (isDark) 0.16f else 0.12f
    }
    val spreadDp = 4.dp + (safeBass * 3f).dp

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas
        val rad = phase * (2.0 * PI).toFloat()
        val cx = w * 0.5f
        val cy = h * 0.5f
        val rx = w * 0.55f
        val ry = h * 0.9f
        val start = Offset(cx + cos(rad) * rx, cy + sin(rad) * ry)
        val end = Offset(cx - cos(rad) * rx, cy - sin(rad) * ry)
        val haloBrush = Brush.linearGradient(
            colors = palette.haloColors.map { it.copy(alpha = baseAlpha.coerceIn(0f, 0.85f)) },
            start = start,
            end = end,
        )
        val spreadPx = spreadDp.toPx()
        val cornerRadius = (h * 0.5f) + spreadPx * 0.4f

        drawRoundRect(
            brush = haloBrush,
            topLeft = Offset(-spreadPx * 0.45f, -spreadPx * 0.35f),
            size = Size(w + spreadPx * 0.9f, h + spreadPx * 0.7f),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            style = Stroke(width = spreadPx * 1.15f),
        )
        drawRoundRect(
            brush = haloBrush,
            topLeft = Offset(-spreadPx * 0.8f, -spreadPx * 0.6f),
            size = Size(w + spreadPx * 1.6f, h + spreadPx * 1.2f),
            cornerRadius = CornerRadius(cornerRadius + spreadPx * 0.35f),
            alpha = 0.28f,
        )
    }
}

@Composable
fun FloatingGlassDock(
    selectedTab: GlassTab,
    onTabSelected: (GlassTab) -> Unit,
    @Suppress("UNUSED_PARAMETER") showTabLabels: Boolean,
    miniPlayer: MiniPlayerDisplayState,
    progressProvider: () -> Float,
    onTogglePlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onBottomInsetDpChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    tabItems: List<GlasmioTabItem<GlassTab>> = remember { buildDockTabItems() },
    symbols: DockSymbols = remember { DockSymbols() },
    onMenuClick: (() -> Unit)? = null,
    onExpandOverride: (() -> Unit)? = null,
    compactState: DockScrollCompactState? = null,
    compactProgress: Float? = null,
    compactProgressState: State<Float>? = null,
    scrollHintProgress: State<Float>? = null,
) {
    val themeEnv = LocalGlassThemeEnv.current
    val systemDark = isSystemInDarkTheme()
    val appFont = LocalAppFontFamily.current
    val density = LocalDensity.current
    val pxPerDp = density.density
    val pressScope = rememberCoroutineScope()

    val isDark = themeEnv?.appearanceSnapshot?.isDark ?: systemDark
    val reduceMotion = themeEnv?.reduceMotion ?: false
    val currentReduceMotion by rememberUpdatedState(reduceMotion)

    val palette = remember(isDark) { dockForegroundPalette(isDark) }

    val navBarStyle = glasmioNavigationBarStyle()
    val bottomSafeInsets = WindowInsets.navigationBars.union(
        WindowInsets.displayCutout.only(WindowInsetsSides.Bottom),
    )
    val bottomBarInsets = if (navBarStyle == GlasmioNavigationBarStyle.Horizontal) {
        bottomSafeInsets.only(WindowInsetsSides.Bottom)
    } else {
        bottomSafeInsets
    }
    val bottomBarMargin = glasmioNavigationBarBottomMargin(bottomBarInsets)
    val bottomSafeInsetDp = bottomBarInsets.asPaddingValues().calculateBottomPadding().value +
        bottomBarMargin.value

    val activeCompactState = compactState ?: DockScrollBridge.activeState
    val hasActiveTrack = miniPlayer.hasLoadedTrack && miniPlayer.song != null

    LaunchedEffect(selectedTab, activeCompactState) {
        activeCompactState?.onTabSwitched()
    }

    // Preserve spring overshoot for GlasmioNavigationBar's native material geometry.
    val providedCompactState = compactProgress?.let { rememberUpdatedState(it) }
    val resolvedCompactState: State<Float> =
        compactProgressState ?: providedCompactState ?: activeCompactState?.compactProgress
            ?: remember { mutableFloatStateOf(0f) }
    val zeroCompactState = remember { mutableFloatStateOf(0f) }
    val zeroHintState = remember { mutableFloatStateOf(0f) }

    val barCompactState: State<Float> = if (hasActiveTrack) resolvedCompactState else zeroCompactState
    val resolvedScrollHint: State<Float> =
        scrollHintProgress ?: activeCompactState?.scrollHintProgress ?: zeroHintState

    // Local linear clamping only for sibling layout interpolation.
    val morphProgress = barCompactState.value.coerceIn(0f, 1f)

    val expandAction: () -> Unit = {
        onExpandOverride?.invoke() ?: activeCompactState?.expand()
    }
    val currentSettingsCallback by rememberUpdatedState<() -> Unit> {
        (onMenuClick ?: GlassDockChromeBridge.onMenuClick)?.invoke()
    }
    val currentOpenNowPlaying by rememberUpdatedState(onOpenNowPlaying)

    // Interactive press-light renderers from LiquidumGlassButton.kt (draw nothing at rest).
    val gearHaloRenderer = remember { CapsulePressHaloRenderer() }
    val gearLightProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    var gearLightPos by remember { mutableStateOf(Offset.Zero) }
    var gearLightDrag by remember { mutableFloatStateOf(0f) }

    val miniHaloRenderer = remember { CapsulePressHaloRenderer() }
    val miniLightProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    var miniLightPos by remember { mutableStateOf(Offset.Zero) }
    var miniLightDrag by remember { mutableFloatStateOf(0f) }

    val ambientPhase = if (miniPlayer.isPlaying && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "DockHaloTransition")
        val drift by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = HALO_CYCLE_DURATION_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "DockHaloPhase",
        )
        drift
    } else {
        0f
    }
    val effectiveHaloPhase = if (miniPlayer.haloPhase != 0f) miniPlayer.haloPhase else ambientPhase

    val barExpandedHeightDp = navBarStyle.surfaceHeight.value
    val expandedTotalHeightDp = EXPANDED_MINI_HEIGHT_DP + EXPANDED_GAP_V_DP + barExpandedHeightDp

    LaunchedEffect(hasActiveTrack, barExpandedHeightDp, bottomSafeInsetDp) {
        val dockHeightDp = if (hasActiveTrack) expandedTotalHeightDp else barExpandedHeightDp
        onBottomInsetDpChanged(dockHeightDp + bottomSafeInsetDp + LIST_CLEARANCE_PADDING_DP)
    }

    val shrinkP = (morphProgress / 0.45f).coerceIn(0f, 1f)
    val dropP = ((morphProgress - 0.45f) / 0.55f).coerceIn(0f, 1f)

    // Doc contract: outer margins OUTSIDE glasmioNavigationScrollHint, bottom inset AFTER it.
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = OUTER_HORIZONTAL_INSET_DP.dp)
            .glasmioNavigationScrollHint(resolvedScrollHint)
            .padding(bottom = bottomSafeInsetDp.dp),
    ) {
        val totalWidthDp = maxWidth.value
        val screenWidthDp = totalWidthDp + OUTER_HORIZONTAL_INSET_DP * 2f
        val isNarrowScreen = screenWidthDp < NARROW_SCREEN_WIDTH_DP

        val containerHeightDp = if (hasActiveTrack) {
            lerpF(expandedTotalHeightDp, max(barExpandedHeightDp, MINIMIZED_HEIGHT_DP), dropP)
        } else {
            barExpandedHeightDp
        }

        val compactSizeDp = MINIMIZED_HEIGHT_DP.dp
        val gearSizeDp = if (hasActiveTrack) {
            lerpF(barExpandedHeightDp, MINIMIZED_HEIGHT_DP, morphProgress)
        } else {
            barExpandedHeightDp
        }
        val expandedBarWidthDp = (totalWidthDp - barExpandedHeightDp - EXPANDED_GAP_H_DP)
            .coerceAtLeast(192f)

        val compactVerticalCenterOffsetDp =
            ((barExpandedHeightDp - MINIMIZED_HEIGHT_DP) * 0.5f).coerceAtLeast(0f) * morphProgress

        val gearLeftDp = totalWidthDp - gearSizeDp
        val gearTopDp = containerHeightDp - gearSizeDp - compactVerticalCenterOffsetDp

        val inlineMiniLeftDp = MINIMIZED_HEIGHT_DP + MINIMIZED_GAP_H_DP
        val inlineMiniWidthDp = (totalWidthDp - inlineMiniLeftDp - MINIMIZED_GAP_H_DP - MINIMIZED_HEIGHT_DP)
            .coerceAtLeast(0f)
        val miniLeftDp = lerpF(0f, inlineMiniLeftDp, shrinkP)
        val miniWidthDp = lerpF(totalWidthDp, inlineMiniWidthDp, shrinkP)
        val miniHeightDp = lerpF(EXPANDED_MINI_HEIGHT_DP, MINIMIZED_HEIGHT_DP, morphProgress)
        val miniTopDp = lerpF(
            0f,
            containerHeightDp - miniHeightDp - compactVerticalCenterOffsetDp,
            dropP,
        )

        val artistAlpha = (1f - morphProgress * 1.45f).coerceIn(0f, 1f)
        val showNextButton = !isNarrowScreen || morphProgress < 0.5f

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(containerHeightDp.dp),
        ) {
            // Native Glasmio tab bar (selection lens + material + symbols all owned by Glasmio).
            // compactItem = null preserves the real selected tab state through compact/expand transitions.
            if (backdrop != null) {
                GlasmioNavigationBar(
                    items = tabItems,
                    selectedKey = selectedTab,
                    onSelected = onTabSelected,
                    onExpand = expandAction,
                    compactProgress = barCompactState,
                    compactSize = compactSizeDp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .width(expandedBarWidthDp.dp),
                    backdrop = backdrop,
                    compactItem = null,
                    style = navBarStyle,
                    equalHorizontalTabs = navBarStyle == GlasmioNavigationBarStyle.Horizontal,
                )
            } else {
                GlasmioNavigationBar(
                    items = tabItems,
                    selectedKey = selectedTab,
                    onSelected = onTabSelected,
                    onExpand = expandAction,
                    compactProgress = barCompactState,
                    compactSize = compactSizeDp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .width(expandedBarWidthDp.dp),
                    compactItem = null,
                    style = navBarStyle,
                    equalHorizontalTabs = navBarStyle == GlasmioNavigationBarStyle.Horizontal,
                )
            }

            // Native Glasmio glass Settings button + press-light shader + SfSymbol icon.
            val gearScale = 1f + 0.04f * gearLightProgress.value
            DockGlassSurface(
                shape = CircleShape,
                backdrop = backdrop,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (gearLeftDp * pxPerDp).roundToInt(),
                            y = (gearTopDp * pxPerDp).roundToInt(),
                        )
                    }
                    .size(gearSizeDp.dp)
                    .graphicsLayer {
                        scaleX = if (reduceMotion) 1f else gearScale
                        scaleY = if (reduceMotion) 1f else gearScale
                    }
                    .semantics {
                        role = Role.Button
                        contentDescription = "Settings"
                        onClick(label = "Settings") {
                            currentSettingsCallback()
                            true
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downPos = down.position
                            gearLightPos = downPos
                            gearLightDrag = 0f
                            pressScope.launch {
                                if (currentReduceMotion) gearLightProgress.snapTo(1f)
                                else gearLightProgress.animateTo(1f, CAPSULE_HALO_IN_SPRING)
                            }
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    pressScope.launch {
                                        if (currentReduceMotion) gearLightProgress.snapTo(0f)
                                        else gearLightProgress.animateTo(0f, CAPSULE_HALO_OUT_SPRING)
                                        if (gearLightProgress.value <= 0.001f) gearLightDrag = 0f
                                    }
                                    val hit = change != null &&
                                        change.position.x in -12f..(size.width + 12f) &&
                                        change.position.y in -12f..(size.height + 12f)
                                    if (hit && change.changedToUp()) {
                                        currentSettingsCallback()
                                    }
                                    break
                                } else {
                                    gearLightPos = change.position
                                    val drag = change.position - downPos
                                    gearLightDrag = hypot(drag.x, drag.y)
                                }
                            }
                        }
                    },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val p = gearLightProgress.value.coerceIn(0f, 1f)
                            if (p > 0.001f) {
                                gearHaloRenderer.draw(
                                    scope = this,
                                    cornerRadiusPx = size.minDimension * 0.5f,
                                    position = gearLightPos,
                                    dragDistancePx = gearLightDrag,
                                    isDark = isDark,
                                    progress = p,
                                    haloOnly = false,
                                    densityPx = pxPerDp,
                                )
                            }
                        },
                ) {
                    GlasmioNativeSymbol(
                        symbol = symbols.settings,
                        size = lerpF(21f, 19f, morphProgress).dp,
                        tint = palette.iconInk,
                        weight = FontWeight.Medium,
                    )
                }
            }

            // Native Glasmio glass Mini-Player capsule + press-light halo + Canvas control glyphs.
            val activeSong = miniPlayer.song
            if (hasActiveTrack && activeSong != null) {
                val miniCornerDp = (miniHeightDp * 0.5f).dp
                val miniShape = RoundedCornerShape(miniCornerDp)
                val coverSizeDp = lerpF(40f, 32f, morphProgress)
                val coverRadiusDp = lerpF(8f, 6f, morphProgress)
                val titleSizeSp = lerpF(14f, 13f, morphProgress)
                val playHitDp = lerpF(40f, 36f, morphProgress)
                val playIconDp = lerpF(19f, 17f, morphProgress)
                val nextHitDp = lerpF(40f, 36f, morphProgress)
                val nextIconDp = lerpF(17f, 15f, morphProgress)
                val coverBitmap = CoverLoader.rememberCoverBitmap(miniPlayer.coverSource, 128)
                val titleText = miniPlayer.resolvedTitle.ifBlank { activeSong.title }
                val artistText = miniPlayer.resolvedArtist.ifBlank { activeSong.artist }
                val miniStartPadDp = 8f
                val miniEndPadDp = lerpF(8f, 6f, morphProgress)
                val miniScale = 1f + 0.018f * miniLightProgress.value

                MiniPlayerHaloLayer(
                    palette = palette,
                    isPlaying = miniPlayer.isPlaying,
                    isDark = isDark,
                    phase = effectiveHaloPhase,
                    brightness = miniPlayer.haloBrightness,
                    bassLift = miniPlayer.haloBassLift,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (miniLeftDp * pxPerDp).roundToInt(),
                                y = (miniTopDp * pxPerDp).roundToInt(),
                            )
                        }
                        .width(miniWidthDp.dp)
                        .height(miniHeightDp.dp),
                )

                DockGlassSurface(
                    shape = miniShape,
                    backdrop = backdrop,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (miniLeftDp * pxPerDp).roundToInt(),
                                y = (miniTopDp * pxPerDp).roundToInt(),
                            )
                        }
                        .width(miniWidthDp.dp)
                        .height(miniHeightDp.dp)
                        .graphicsLayer {
                            scaleX = if (reduceMotion) 1f else miniScale
                            scaleY = if (reduceMotion) 1f else miniScale
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downPos = down.position
                                miniLightPos = downPos
                                miniLightDrag = 0f
                                pressScope.launch {
                                    if (currentReduceMotion) miniLightProgress.snapTo(1f)
                                    else miniLightProgress.animateTo(1f, CAPSULE_HALO_IN_SPRING)
                                }
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        pressScope.launch {
                                            if (currentReduceMotion) miniLightProgress.snapTo(0f)
                                            else miniLightProgress.animateTo(0f, CAPSULE_HALO_OUT_SPRING)
                                            if (miniLightProgress.value <= 0.001f) miniLightDrag = 0f
                                        }
                                        val hit = change != null &&
                                            change.position.x in -12f..(size.width + 12f) &&
                                            change.position.y in -12f..(size.height + 12f)
                                        if (hit && !change.isConsumed && change.changedToUp()) {
                                            currentOpenNowPlaying()
                                        }
                                        break
                                    } else {
                                        miniLightPos = change.position
                                        val drag = change.position - downPos
                                        miniLightDrag = hypot(drag.x, drag.y)
                                    }
                                }
                            }
                        },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                val p = miniLightProgress.value.coerceIn(0f, 1f)
                                if (p > 0.001f) {
                                    miniHaloRenderer.draw(
                                        scope = this,
                                        cornerRadiusPx = size.height * 0.5f,
                                        position = miniLightPos,
                                        dragDistancePx = miniLightDrag,
                                        isDark = isDark,
                                        progress = p,
                                        haloOnly = true,
                                        densityPx = pxPerDp,
                                    )
                                }
                            }
                            .padding(start = miniStartPadDp.dp, end = miniEndPadDp.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(coverSizeDp.dp)
                                .shadow(
                                    elevation = 4.dp,
                                    shape = RoundedCornerShape(coverRadiusDp.dp),
                                    clip = false,
                                    ambientColor = palette.artShadowAmbient,
                                    spotColor = palette.artShadowSpot,
                                )
                                .clip(RoundedCornerShape(coverRadiusDp.dp))
                                .background(palette.artPlaceholder),
                        ) {
                            if (coverBitmap != null) {
                                Image(
                                    bitmap = coverBitmap,
                                    contentDescription = activeSong.album,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(lerpF(10f, 8f, morphProgress).dp))

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            BasicText(
                                text = titleText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    fontFamily = appFont,
                                    color = palette.titleInk,
                                    fontSize = titleSizeSp.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                            if (artistAlpha > 0.01f && artistText.isNotBlank()) {
                                BasicText(
                                    text = artistText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(
                                        fontFamily = appFont,
                                        color = palette.artistInk,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Normal,
                                    ),
                                    modifier = Modifier.graphicsLayer { alpha = artistAlpha },
                                )
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(playHitDp.dp)
                                .clip(CircleShape)
                                .semantics {
                                    role = Role.Button
                                    contentDescription = if (miniPlayer.isPlaying) "Pause" else "Play"
                                }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onTogglePlayPause,
                                ),
                        ) {
                            Canvas(modifier = Modifier.size((playHitDp - 6f).dp)) {
                                val strokePx = 2.dp.toPx()
                                val p = progressProvider().coerceIn(0f, 1f)
                                drawArc(
                                    color = palette.progressTrack,
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                )
                                if (p > 0.002f) {
                                    drawArc(
                                        color = palette.accent,
                                        startAngle = -90f,
                                        sweepAngle = 360f * p,
                                        useCenter = false,
                                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                    )
                                }
                            }
                            GlasmioNativeSymbol(
                                glyph = if (miniPlayer.isPlaying) symbols.pause else symbols.play,
                                size = playIconDp.dp,
                                tint = palette.iconInk,
                                weight = FontWeight.SemiBold,
                            )
                        }

                        if (showNextButton) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(nextHitDp.dp)
                                    .clip(CircleShape)
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Next track"
                                    }
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onNextTrack,
                                    ),
                            ) {
                                GlasmioNativeSymbol(
                                    glyph = symbols.next,
                                    size = nextIconDp.dp,
                                    tint = palette.iconInk,
                                    weight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
