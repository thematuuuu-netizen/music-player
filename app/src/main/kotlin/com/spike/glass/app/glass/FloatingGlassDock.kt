package com.spike.glass.app.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import androidx.compose.ui.semantics.selected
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

    internal var animationBoundExternally = false
    internal var compactAnimation: State<Float> = mutableFloatStateOf(if (initialCompact) 1f else 0f)
    /** Unclamped spring progress for smooth overshoot. */
    val compactProgress: State<Float> = object : State<Float> {
        override val value: Float get() = compactAnimation.value
    }

    internal var scrollHintAnimation: State<Float> = mutableFloatStateOf(0f)
    val scrollHintProgress: State<Float> = object : State<Float> {
        override val value: Float get() = scrollHintAnimation.value
    }

    private var enabled = true
    private var viewportProvider: () -> DockViewportMetrics? = { null }
    private var minimizeDeltaPx = 22f
    private var expandDeltaPx = 16f
    private var minMinimizeOffsetPx = 20f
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
            // Expand immediately when user scrolls up against the very top of a list.
            if (available.y > 0f && consumed.y == 0f && compactTarget) {
                trySetCompact(false)
                return Offset.Zero
            }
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
                (
                    (vp != null && (vp.atStart || (vp.distanceToStartPx.isFinite() && vp.distanceToStartPx <= expandTopOffsetPx))) ||
                        (available.y > 0f && consumed.y == 0f)
                    )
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
        val shouldExpand = vp == null || vp.atStart || (distance.isFinite() && distance <= expandTopOffsetPx)
        if (compactTarget && shouldExpand) {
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
        private const val MINIMIZE_DELTA_DP = 22f
        private const val MINIMIZE_MIN_OFFSET_DP = 20f
        private const val EXPAND_DELTA_DP = 16f
        private const val EXPAND_TOP_OFFSET_DP = 12f
        private const val COOLDOWN_NANOS = 90_000_000L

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
    SideEffect {
        state.animationBoundExternally = true
        state.bind(enabled, densityPx, viewportProvider)
    }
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
 * Vector glyph identifiers for dock media controls rendered directly via Canvas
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
private const val EXPANDED_GAP_V_DP = 12f
private const val MINIMIZED_GAP_H_DP = 8f

private const val EXPANDED_MINI_HEIGHT_DP = 56f
private const val MINIMIZED_HEIGHT_DP = 48f
private const val MIN_EXPANDED_BAR_HEIGHT_DP = 56f
private const val NARROW_SCREEN_WIDTH_DP = 340f

// Lighter, faster spring (response ~0.225s) so compact/expand feels crisp and immediate.
private val NAV_COMPACT_SPRING = spring<Float>(
    dampingRatio = 0.86f,
    stiffness = 780f,
    visibilityThreshold = 0.002f,
)

private val VISIBLE_DOCK_TABS: List<GlassTab> = listOf(
    GlassTab.HOME,
    GlassTab.SONGS,
    GlassTab.PLAYLISTS,
    GlassTab.FAVORITES,
)

private fun buildDockTabItems(showLabels: Boolean): List<GlasmioTabItem<GlassTab>> =
    VISIBLE_DOCK_TABS.map { tab ->
        when (tab) {
            GlassTab.HOME -> GlasmioTabItem(
                key = GlassTab.HOME,
                label = if (showLabels) "Home" else "",
                symbol = SfSymbol.House,
            )
            GlassTab.SONGS -> GlasmioTabItem(
                key = GlassTab.SONGS,
                label = if (showLabels) "Songs" else "",
                symbol = SfSymbol.MusicNote,
            )
            GlassTab.PLAYLISTS -> GlasmioTabItem(
                key = GlassTab.PLAYLISTS,
                label = if (showLabels) "Playlists" else "",
                symbol = SfSymbol.MusicNoteList,
            )
            GlassTab.FAVORITES -> GlasmioTabItem(
                key = GlassTab.FAVORITES,
                label = if (showLabels) "Favorites" else "",
                symbol = SfSymbol.Heart,
            )
            GlassTab.ARTISTS -> error("Hidden tab: $tab")
            GlassTab.ALBUMS -> error("Hidden tab: $tab")
        }
    }

/**
 * Foreground-only tokens for non-glass dock chrome (text, progress arc, art shadows).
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
)

private fun dockForegroundPalette(isDark: Boolean): DockForegroundPalette {
    val iconInk = strictIconInk(isDark)
    return if (isDark) {
        DockForegroundPalette(
            iconInk = iconInk,
            titleInk = iconInk,
            artistInk = Color(0xC8DDE3F0),
            accent = Color(0xFF4BA3FF),
            progressTrack = Color(0x3DFFFFFF),
            artPlaceholder = Color(0xFF2B3242),
            artShadowAmbient = Color(0x5C000000),
            artShadowSpot = Color(0x48000000),
        )
    } else {
        DockForegroundPalette(
            iconInk = iconInk,
            titleInk = iconInk,
            artistInk = Color(0xD41F242E),
            accent = Color(0xFF007AFF),
            progressTrack = Color(0x2E000000),
            artPlaceholder = Color(0xFFD9E2EF),
            artShadowAmbient = Color(0x221B2B45),
            artShadowSpot = Color(0x1A0D1B33),
        )
    }
}

private fun lerpF(start: Float, stop: Float, t: Float): Float = start + (stop - start) * t

private fun tabLabel(tab: GlassTab): String = when (tab) {
    GlassTab.HOME -> "Home"
    GlassTab.SONGS -> "Songs"
    GlassTab.PLAYLISTS -> "Playlists"
    GlassTab.FAVORITES -> "Favorites"
    GlassTab.ARTISTS -> "Artists"
    GlassTab.ALBUMS -> "Albums"
}

/**
 * Restored animated mesh gradient for coverless songs in the mini-player circle,
 * matching the soft cool-periwinkle / warm-peach / rose aesthetic used in track rows.
 */
@Composable
private fun CoverlessGradientArt(
    phase: Float,
    brightness: Float,
    bassLift: Float,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val p = phase
    val glow = brightness.coerceIn(0.85f, 1.55f)
    val lift = bassLift.coerceIn(0f, 1f)
    val scale = 1f + lift * 0.06f

    Canvas(
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        val w = size.width
        val h = size.height
        val r = size.minDimension

        // Base diagonal gradient (cool slate-blue -> warm blush/peach -> soft dusty sand)
        val baseColors = if (isDark) {
            listOf(
                Color(0xFF475778),
                Color(0xFF9F6B64),
                Color(0xFF6B5C77),
            )
        } else {
            listOf(
                Color(0xFF6C85A8),
                Color(0xFFD99782),
                Color(0xFFE7BFA8),
            )
        }
        drawRect(
            brush = Brush.linearGradient(
                colors = baseColors,
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
        )

        // Orbiting warm peach highlight driven by haloPhase
        val warmCx = w * (0.58f + 0.22f * cos(p).toFloat())
        val warmCy = h * (0.42f + 0.22f * sin(p * 0.85f).toFloat())
        val warmAlpha = (0.72f * (glow / 1.25f)).coerceIn(0.35f, 0.90f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (isDark) Color(0xFFE39B7E) else Color(0xFFF3B796)).copy(alpha = warmAlpha),
                    Color.Transparent,
                ),
                center = Offset(warmCx, warmCy),
                radius = r * (0.85f + lift * 0.14f),
            ),
            center = Offset(warmCx, warmCy),
            radius = r * (0.85f + lift * 0.14f),
        )

        // Counter-orbiting cool periwinkle pool for depth
        val coolCx = w * (0.28f + 0.18f * cos(p + PI.toFloat() * 0.9f).toFloat())
        val coolCy = h * (0.64f + 0.18f * sin(p * 1.1f + 1.2f).toFloat())
        val coolAlpha = (0.58f + lift * 0.12f).coerceIn(0.35f, 0.78f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (isDark) Color(0xFF6B85B8) else Color(0xFF7B98BF)).copy(alpha = coolAlpha),
                    Color.Transparent,
                ),
                center = Offset(coolCx, coolCy),
                radius = r * 0.78f,
            ),
            center = Offset(coolCx, coolCy),
            radius = r * 0.78f,
        )

        // Soft upper specular sheen
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isDark) 0.14f else 0.24f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.34f, h * 0.24f),
                radius = r * 0.62f,
            ),
            center = Offset(w * 0.34f, h * 0.24f),
            radius = r * 0.62f,
        )
    }
}

/**
 * Single crisp tab icon balanced around exact vertical center (`cy`).
 */
@Composable
private fun GlasmioTabGlyph(
    tab: GlassTab,
    size: Dp,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension
        val cx = this.size.width * 0.5f
        val cy = this.size.height * 0.5f
        val strokeW = s * 0.088f

        when (tab) {
            GlassTab.HOME -> {
                val house = Path().apply {
                    moveTo(cx, cy - s * 0.34f)
                    lineTo(cx + s * 0.38f, cy - s * 0.025f)
                    lineTo(cx + s * 0.28f, cy - s * 0.025f)
                    lineTo(cx + s * 0.28f, cy + s * 0.34f)
                    lineTo(cx + s * 0.09f, cy + s * 0.34f)
                    lineTo(cx + s * 0.09f, cy + s * 0.12f)
                    lineTo(cx - s * 0.09f, cy + s * 0.12f)
                    lineTo(cx - s * 0.09f, cy + s * 0.34f)
                    lineTo(cx - s * 0.28f, cy + s * 0.34f)
                    lineTo(cx - s * 0.28f, cy - s * 0.025f)
                    lineTo(cx - s * 0.38f, cy - s * 0.025f)
                    close()
                }
                drawPath(
                    path = house,
                    color = tint,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            GlassTab.SONGS -> {
                val stemX = cx + s * 0.08f
                val headCx = cx - s * 0.07f
                val headCy = cy + s * 0.21f
                drawOval(
                    color = tint,
                    topLeft = Offset(headCx - s * 0.16f, headCy - s * 0.115f),
                    size = Size(s * 0.31f, s * 0.23f),
                )
                drawLine(
                    color = tint,
                    start = Offset(stemX, headCy - s * 0.03f),
                    end = Offset(stemX, cy - s * 0.325f),
                    strokeWidth = strokeW * 1.1f,
                    cap = StrokeCap.Round,
                )
                val flag = Path().apply {
                    moveTo(stemX, cy - s * 0.325f)
                    quadraticTo(
                        stemX + s * 0.26f,
                        cy - s * 0.235f,
                        stemX + s * 0.22f,
                        cy - s * 0.055f,
                    )
                }
                drawPath(
                    path = flag,
                    color = tint,
                    style = Stroke(width = strokeW * 1.05f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            GlassTab.PLAYLISTS -> {
                val yShift = -s * 0.03f
                val lineLeft = cx - s * 0.34f
                val lineRight = cx + s * 0.02f
                drawLine(
                    color = tint,
                    start = Offset(lineLeft, cy + yShift - s * 0.22f),
                    end = Offset(lineRight + s * 0.08f, cy + yShift - s * 0.22f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(lineLeft, cy + yShift),
                    end = Offset(lineRight, cy + yShift),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(lineLeft, cy + yShift + s * 0.22f),
                    end = Offset(lineRight - s * 0.06f, cy + yShift + s * 0.22f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )
                val stemX = cx + s * 0.27f
                drawCircle(
                    color = tint,
                    radius = s * 0.105f,
                    center = Offset(stemX - s * 0.08f, cy + yShift + s * 0.22f),
                )
                drawLine(
                    color = tint,
                    start = Offset(stemX, cy + yShift + s * 0.22f),
                    end = Offset(stemX, cy + yShift - s * 0.22f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(stemX, cy + yShift - s * 0.22f),
                    end = Offset(stemX + s * 0.14f, cy + yShift - s * 0.16f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )
            }

            GlassTab.FAVORITES -> {
                val yShift = -s * 0.02f
                val heart = Path().apply {
                    moveTo(cx, cy + yShift + s * 0.34f)
                    cubicTo(
                        cx - s * 0.42f, cy + yShift + s * 0.06f,
                        cx - s * 0.46f, cy + yShift - s * 0.31f,
                        cx - s * 0.19f, cy + yShift - s * 0.32f,
                    )
                    cubicTo(
                        cx - s * 0.07f, cy + yShift - s * 0.33f,
                        cx, cy + yShift - s * 0.22f,
                        cx, cy + yShift - s * 0.16f,
                    )
                    cubicTo(
                        cx, cy + yShift - s * 0.22f,
                        cx + s * 0.07f, cy + yShift - s * 0.33f,
                        cx + s * 0.19f, cy + yShift - s * 0.32f,
                    )
                    cubicTo(
                        cx + s * 0.46f, cy + yShift - s * 0.31f,
                        cx + s * 0.42f, cy + yShift + s * 0.06f,
                        cx, cy + yShift + s * 0.34f,
                    )
                    close()
                }
                drawPath(
                    path = heart,
                    color = tint,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            GlassTab.ARTISTS,
            GlassTab.ALBUMS,
            -> {
                drawCircle(
                    color = tint,
                    radius = s * 0.32f,
                    center = Offset(cx, cy),
                    style = Stroke(width = strokeW),
                )
            }
        }
    }
}

/**
 * Renders crisp SF-proportioned dock control glyphs for `SfSymbol`.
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
 * Draws the cool-neutral QWEA0 smoky translucent glass tint and crisp hairline rim
 * over Glasmio's live blurred `GlassSurface` backdrop.
 */
private fun DrawScope.drawSmokyGlassFinish(
    isDark: Boolean,
    cornerRadiusPx: Float,
) {
    val inset = 0.45.dp.toPx()
    val strokeW = 0.9.dp.toPx()
    val rectSize = Size(
        width = (size.width - inset * 2f).coerceAtLeast(0f),
        height = (size.height - inset * 2f).coerceAtLeast(0f),
    )
    val outerCorner = CornerRadius(cornerRadiusPx, cornerRadiusPx)
    val bodyBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF1E222A).copy(alpha = 0.34f),
                Color(0xFF14171E).copy(alpha = 0.42f),
                Color(0xFF0E1116).copy(alpha = 0.48f),
            ),
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF5A6270).copy(alpha = 0.16f),
                Color(0xFF4B5360).copy(alpha = 0.19f),
                Color(0xFF3E4652).copy(alpha = 0.24f),
            ),
        )
    }
    drawRoundRect(
        brush = bodyBrush,
        topLeft = Offset.Zero,
        size = size,
        cornerRadius = outerCorner,
    )

    val rimBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.08f),
                Color.White.copy(alpha = 0.14f),
            ),
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.56f),
                Color.White.copy(alpha = 0.18f),
                Color(0x28000000),
            ),
        )
    }
    drawRoundRect(
        brush = rimBrush,
        topLeft = Offset(inset, inset),
        size = rectSize,
        cornerRadius = CornerRadius(
            (cornerRadiusPx - inset).coerceAtLeast(0f),
            (cornerRadiusPx - inset).coerceAtLeast(0f),
        ),
        style = Stroke(width = strokeW),
    )
}

/**
 * Delegates to Glasmio's native `GlassSurface` without referencing the app package's
 * shadowing `LocalGlassBackdrop` (`GlassBackdropState`), finished with QWEA0 smoky glass.
 */
@Composable
private fun DockGlassSurface(
    shape: Shape,
    backdrop: Backdrop?,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val smokyContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawSmokyGlassFinish(
                        isDark = isDark,
                        cornerRadiusPx = size.minDimension * 0.5f,
                    )
                },
        ) {
            content()
        }
    }
    if (backdrop != null) {
        GlassSurface(
            material = NavigationGlassMaterial.RegularSmall,
            shape = shape,
            backdrop = backdrop,
            modifier = modifier,
            content = { smokyContent() },
        )
    } else {
        GlassSurface(
            material = NavigationGlassMaterial.RegularSmall,
            shape = shape,
            modifier = modifier,
            content = { smokyContent() },
        )
    }
}

@Composable
fun FloatingGlassDock(
    selectedTab: GlassTab,
    onTabSelected: (GlassTab) -> Unit,
    showTabLabels: Boolean,
    miniPlayer: MiniPlayerDisplayState,
    progressProvider: () -> Float,
    onTogglePlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onBottomInsetDpChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    tabItems: List<GlasmioTabItem<GlassTab>> = remember(showTabLabels) { buildDockTabItems(showTabLabels) },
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
    val effectiveTabItems = remember(tabItems, showTabLabels) {
        if (showTabLabels) {
            tabItems
        } else {
            tabItems.map { it.copy(label = "") }
        }
    }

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

    if (activeCompactState != null && !activeCompactState.animationBoundExternally) {
        SideEffect {
            activeCompactState.bind(
                enabled = true,
                densityPx = pxPerDp,
                viewportProvider = { null },
            )
        }
        activeCompactState.compactAnimation = animateFloatAsState(
            targetValue = if (activeCompactState.compactTarget) 1f else 0f,
            animationSpec = if (reduceMotion) snap() else NAV_COMPACT_SPRING,
            label = "DockCompactProgressLocal",
        )
    }

    LaunchedEffect(selectedTab, activeCompactState) {
        activeCompactState?.onTabSwitched()
    }

    val providedCompactState = compactProgress?.let { rememberUpdatedState(it) }
    val resolvedCompactState: State<Float> =
        compactProgressState ?: providedCompactState ?: activeCompactState?.compactProgress
            ?: remember { mutableFloatStateOf(0f) }
    val zeroCompactState = remember { mutableFloatStateOf(0f) }
    val zeroHintState = remember { mutableFloatStateOf(0f) }

    val effectiveCompactState: State<Float> = if (hasActiveTrack) resolvedCompactState else zeroCompactState
    val resolvedScrollHint: State<Float> =
        scrollHintProgress ?: activeCompactState?.scrollHintProgress ?: zeroHintState

    val morphProgress = effectiveCompactState.value.coerceIn(0f, 1f)

    val expandAction: () -> Unit = {
        onExpandOverride?.invoke() ?: activeCompactState?.expand()
    }
    val currentExpandAction by rememberUpdatedState(expandAction)
    val currentSettingsCallback by rememberUpdatedState<() -> Unit> {
        (onMenuClick ?: GlassDockChromeBridge.onMenuClick)?.invoke()
    }
    val currentOpenNowPlaying by rememberUpdatedState(onOpenNowPlaying)

    // Interactive press-light renderers (draw nothing at rest).
    val compactHaloRenderer = remember { CapsulePressHaloRenderer() }
    val compactLightProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    var compactLightPos by remember { mutableStateOf(Offset.Zero) }
    var compactLightDrag by remember { mutableFloatStateOf(0f) }

    val gearHaloRenderer = remember { CapsulePressHaloRenderer() }
    val gearLightProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    var gearLightPos by remember { mutableStateOf(Offset.Zero) }
    var gearLightDrag by remember { mutableFloatStateOf(0f) }

    val miniHaloRenderer = remember { CapsulePressHaloRenderer() }
    val miniLightProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    var miniLightPos by remember { mutableStateOf(Offset.Zero) }
    var miniLightDrag by remember { mutableFloatStateOf(0f) }

    val barExpandedHeightDp = max(navBarStyle.surfaceHeight.value, MIN_EXPANDED_BAR_HEIGHT_DP)
    val expandedTotalHeightDp = EXPANDED_MINI_HEIGHT_DP + EXPANDED_GAP_V_DP + barExpandedHeightDp

    LaunchedEffect(hasActiveTrack, barExpandedHeightDp, bottomSafeInsetDp) {
        val dockHeightDp = if (hasActiveTrack) expandedTotalHeightDp else barExpandedHeightDp
        onBottomInsetDpChanged(dockHeightDp + bottomSafeInsetDp + LIST_CLEARANCE_PADDING_DP)
    }

    // Smooth overlapping curves (lighter & faster than the previous split 0.45 / 0.55 delay).
    val shrinkP = (morphProgress / 0.65f).coerceIn(0f, 1f)
    val dropP = ((morphProgress - 0.12f) / 0.88f).coerceIn(0f, 1f)

    // Crossfade expanded tab bar out quickly while compact left circle fades in—zero icon overlap.
    val navBarAlpha = (1f - morphProgress * 2.4f).coerceIn(0f, 1f)
    val navBarScale = lerpF(1f, 0.72f, (morphProgress / 0.5f).coerceIn(0f, 1f))
    val compactCircleAlpha = ((morphProgress - 0.08f) / 0.34f).coerceIn(0f, 1f)
    val compactCircleScale = lerpF(0.86f, 1f, compactCircleAlpha)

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

        val compactSizeDp = if (hasActiveTrack) {
            lerpF(barExpandedHeightDp, MINIMIZED_HEIGHT_DP, morphProgress)
        } else {
            barExpandedHeightDp
        }
        val gearSizeDp = compactSizeDp
        val expandedBarWidthDp = (totalWidthDp - barExpandedHeightDp - EXPANDED_GAP_H_DP)
            .coerceAtLeast(192f)

        val compactVerticalCenterOffsetDp =
            ((barExpandedHeightDp - MINIMIZED_HEIGHT_DP) * 0.5f).coerceAtLeast(0f) * morphProgress

        val compactCircleTopDp = containerHeightDp - compactSizeDp - compactVerticalCenterOffsetDp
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

        val artistAlpha = (1f - morphProgress * 1.6f).coerceIn(0f, 1f)
        val showNextButton = !isNarrowScreen || morphProgress < 0.5f

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(containerHeightDp.dp),
        ) {
            // 1) Smoky glass tab bar with exact-centered icons and a flat matte selection pill
            //    (zero backdrop/reflection under selection). Skips composition when settled compact.
            if (navBarAlpha > 0.01f) {
                val navBarModifier = Modifier
                    .align(Alignment.BottomStart)
                    .width(expandedBarWidthDp.dp)
                    .height(barExpandedHeightDp.dp)
                    .graphicsLayer {
                        alpha = navBarAlpha
                        if (!reduceMotion) {
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            scaleX = navBarScale
                            scaleY = navBarScale
                        }
                    }

                val tabCount = effectiveTabItems.size.coerceAtLeast(1)
                val selectedIndex = effectiveTabItems
                    .indexOfFirst { it.key == selectedTab }
                    .coerceAtLeast(0)
                val animatedIndex by animateFloatAsState(
                    targetValue = selectedIndex.toFloat(),
                    animationSpec = if (reduceMotion) snap() else NAV_COMPACT_SPRING,
                    label = "DockTabSelectionIndex",
                )
                val selectionPillColor = if (isDark) Color(0x2AFFFFFF) else Color(0x18000000)

                DockGlassSurface(
                    shape = CircleShape,
                    backdrop = backdrop,
                    isDark = isDark,
                    modifier = navBarModifier,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                            .drawBehind {
                                // Flat, matte selection pill only — no backdrop or reflection under selection.
                                val slotWidth = size.width / tabCount.toFloat()
                                val pillLeft = slotWidth * animatedIndex
                                drawRoundRect(
                                    color = selectionPillColor,
                                    topLeft = Offset(pillLeft, 0f),
                                    size = Size(slotWidth, size.height),
                                    cornerRadius = CornerRadius(size.height * 0.5f, size.height * 0.5f),
                                )
                            },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            effectiveTabItems.forEach { item ->
                                val tab = item.key
                                val isSelected = tab == selectedTab
                                val iconTint = if (isSelected) palette.accent else palette.iconInk
                                val hasLabel = showTabLabels && item.label.isNotEmpty()
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .semantics {
                                            role = Role.Tab
                                            selected = isSelected
                                            contentDescription = tabLabel(tab)
                                        }
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = { onTabSelected(tab) },
                                        ),
                                ) {
                                    if (hasLabel) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier.fillMaxSize(),
                                        ) {
                                            GlasmioTabGlyph(
                                                tab = tab,
                                                size = 19.dp,
                                                tint = iconTint,
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            BasicText(
                                                text = item.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = TextStyle(
                                                    fontFamily = appFont,
                                                    color = iconTint,
                                                    fontSize = 10.sp,
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                ),
                                            )
                                        }
                                    } else {
                                        GlasmioTabGlyph(
                                            tab = tab,
                                            size = 21.dp,
                                            tint = iconTint,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2) Compact left glass circle showing ONLY the current page icon (zero overlap).
            if (hasActiveTrack && compactCircleAlpha > 0.01f) {
                val pressScale = 1f + 0.04f * compactLightProgress.value
                val activeLabel = tabLabel(selectedTab)
                DockGlassSurface(
                    shape = CircleShape,
                    backdrop = backdrop,
                    isDark = isDark,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = 0,
                                y = (compactCircleTopDp * pxPerDp).roundToInt(),
                            )
                        }
                        .size(compactSizeDp.dp)
                        .graphicsLayer {
                            alpha = compactCircleAlpha
                            val s = if (reduceMotion) 1f else compactCircleScale * pressScale
                            scaleX = s
                            scaleY = s
                        }
                        .semantics {
                            role = Role.Button
                            contentDescription = "Expand tabs ($activeLabel)"
                            onClick(label = "Expand tabs") {
                                currentExpandAction()
                                true
                            }
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downPos = down.position
                                compactLightPos = downPos
                                compactLightDrag = 0f
                                pressScope.launch {
                                    if (currentReduceMotion) compactLightProgress.snapTo(1f)
                                    else compactLightProgress.animateTo(1f, CAPSULE_HALO_IN_SPRING)
                                }
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        pressScope.launch {
                                            if (currentReduceMotion) compactLightProgress.snapTo(0f)
                                            else compactLightProgress.animateTo(0f, CAPSULE_HALO_OUT_SPRING)
                                            if (compactLightProgress.value <= 0.001f) compactLightDrag = 0f
                                        }
                                        val hit = change != null &&
                                            change.position.x in -12f..(size.width + 12f) &&
                                            change.position.y in -12f..(size.height + 12f)
                                        if (hit && change.changedToUp()) {
                                            currentExpandAction()
                                        }
                                        break
                                    } else {
                                        compactLightPos = change.position
                                        val drag = change.position - downPos
                                        compactLightDrag = hypot(drag.x, drag.y)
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
                                val p = compactLightProgress.value.coerceIn(0f, 1f)
                                if (p > 0.001f) {
                                    compactHaloRenderer.draw(
                                        scope = this,
                                        cornerRadiusPx = size.minDimension * 0.5f,
                                        position = compactLightPos,
                                        dragDistancePx = compactLightDrag,
                                        isDark = isDark,
                                        progress = p,
                                        haloOnly = false,
                                        densityPx = pxPerDp,
                                    )
                                }
                            },
                    ) {
                        GlasmioTabGlyph(
                            tab = selectedTab,
                            size = 21.dp,
                            tint = palette.accent,
                        )
                    }
                }
            }

            // 3) Smoky glass Settings button + press-light halo + gear glyph.
            val gearScale = 1f + 0.04f * gearLightProgress.value
            DockGlassSurface(
                shape = CircleShape,
                backdrop = backdrop,
                isDark = isDark,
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

            // 4) Smoky glass Mini-Player capsule (circular cover + restored coverless gradient).
            val activeSong = miniPlayer.song
            if (hasActiveTrack && activeSong != null) {
                val coverSizeDp = lerpF(40f, 32f, morphProgress)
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
                val miniScale = 1f + 0.015f * miniLightProgress.value

                DockGlassSurface(
                    shape = CircleShape,
                    backdrop = backdrop,
                    isDark = isDark,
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
                        // Circular album art with restored animated gradient when coverless.
                        Box(
                            modifier = Modifier
                                .size(coverSizeDp.dp)
                                .shadow(
                                    elevation = 3.dp,
                                    shape = CircleShape,
                                    clip = false,
                                    ambientColor = palette.artShadowAmbient,
                                    spotColor = palette.artShadowSpot,
                                )
                                .clip(CircleShape),
                        ) {
                            if (coverBitmap != null) {
                                Image(
                                    bitmap = coverBitmap,
                                    contentDescription = activeSong.album,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                CoverlessGradientArt(
                                    phase = miniPlayer.haloPhase,
                                    brightness = miniPlayer.haloBrightness,
                                    bassLift = miniPlayer.haloBassLift,
                                    isDark = isDark,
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
                                val strokePx = 1.75.dp.toPx()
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
