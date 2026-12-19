// app/src/main/java/com/spike/glass/app/glass/FloatingGlassDock.kt
package com.spike.glass.app.glass

import android.graphics.Color as AndroidColor
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.Song
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.ui.LocalAppFontFamily
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.physics.GlassPressPhysics
import com.spike.glass.design.physics.MiniPlayerVisibilityPhysics
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.physics.TabBarPhysics
import com.spike.glass.design.tokens.AppColorPalettes
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.GlassTab
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Shared chrome bridge so the bottom-right Settings glass circle in [FloatingGlassDock]
 * invokes the drawer/settings callback registered by TopRightPersistentChrome even without
 * changing call-site wiring.
 */
object GlassDockChromeBridge {
    var onMenuClick: (() -> Unit)? by mutableStateOf(null)
}

/**
 * Live scrollable list/grid metrics supplied by the active route to drive the dock's
 * compact-on-scroll behavior.
 */
@Stable
interface DockViewportMetrics {
    val rangePx: Float
    val distanceToStartPx: Float
    val atStart: Boolean
    val atEnd: Boolean
    val isScrolling: Boolean
}

/**
 * Two-clock scroll-away driver mirroring glasmio's GlasmioNavigationScrollState:
 * - Active scroll distance: 64.dp, minimum scrollable range: 96.dp (1.5x).
 * - Target spring: damping=0.8 / response=0.3s, visibilityThreshold=0.0001f.
 * - Independent hint clock (Animatable): response 0.1s tracking / 0.5s settling / 0.3s reset,
 *   driving up to 5% platter/mini-player shrinkage while actively scrolling.
 * - Scrolling down compacts the mini-player downward in place; scrolling up restores it
 *   (both on start/end edge crossing as in glasmio and after sustained upward drag mid-list).
 */
@Stable
class DockScrollCompactState internal constructor(initialCompact: Boolean) {
    var compactTarget by mutableStateOf(initialCompact)
        private set

    internal var compactAnimation: State<Float> = mutableFloatStateOf(if (initialCompact) 1f else 0f)
    val compactProgress: State<Float> = object : State<Float> {
        override val value: Float get() = compactAnimation.value
    }

    internal var scrollHintAnimation: State<Float> = mutableFloatStateOf(0f)
    val scrollHintProgress: State<Float> = object : State<Float> {
        override val value: Float get() = scrollHintAnimation.value
    }

    internal var progress by mutableFloatStateOf(if (initialCompact) 1f else 0f)
        private set
    internal var isTracking by mutableStateOf(false)
        private set

    private var phase = PHASE_INACTIVE
    private var initialProgress = progress
    private var userSession = false
    private var decelerating = false
    private var crossesStart = false
    private var reverseDistancePx = 0f
    private var enabled = true
    private var activeDistancePx = 64f
    private var minimumRangePx = 96f
    private var viewportProvider: () -> DockViewportMetrics? = { null }

    private fun isEffectivelyEnabled(): Boolean = enabled && viewportProvider() != null

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (!isEffectivelyEnabled() || available.y == 0f) return Offset.Zero
            val vp = viewportProvider()
            if (source == NestedScrollSource.UserInput && !isTracking) {
                beginDrag()
                if (available.y < 0f && (vp?.atEnd == true) && (vp.atStart.not() || compactTarget)) {
                    setEndpoint(compact = !compactTarget)
                    phase = PHASE_INACTIVE
                    return Offset.Zero
                }
            }
            if (!accepts(source)) return Offset.Zero
            val startDistance = vp?.distanceToStartPx ?: Float.POSITIVE_INFINITY
            crossesStart = available.y > 0f && startDistance.isFinite() && available.y > startDistance
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            if (!isEffectivelyEnabled() || !accepts(source)) return Offset.Zero
            val vp = viewportProvider()
            if ((crossesStart || available.y > 0f) && (vp?.atStart == true) && compactTarget) {
                setEndpoint(compact = false)
                phase = PHASE_INACTIVE
            } else if (phase == PHASE_AWAITING && progress != 0f && (vp?.atEnd == true) && available.y < 0f) {
                setEndpoint(compact = false)
                phase = PHASE_INACTIVE
            } else {
                advance(-consumed.y)
            }
            crossesStart = false
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (userSession) {
                isTracking = false
                decelerating = available.y != 0f
                if (!decelerating) finishGesture()
            }
            return Velocity.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            finishGesture()
            return Velocity.Zero
        }
    }

    /** Manually expand the mini-player back to full resting geometry. */
    fun expand() {
        setEndpoint(compact = false)
        phase = PHASE_INACTIVE
    }

    /** Programmatically set compact state (e.g. from custom scroll observers). */
    fun setCompact(compact: Boolean) {
        setEndpoint(compact)
        phase = PHASE_INACTIVE
    }

    /** Direct delta feed for screens that do not attach [nestedScrollConnection]. */
    fun onDirectScroll(deltaY: Float, atStart: Boolean = false) {
        if (!enabled || deltaY == 0f) return
        if (atStart && compactTarget && deltaY < 0f) {
            setEndpoint(compact = false)
            phase = PHASE_INACTIVE
            return
        }
        if (compactTarget) {
            if (deltaY < 0f) {
                reverseDistancePx = (reverseDistancePx - deltaY).coerceAtLeast(0f)
                if (reverseDistancePx >= activeDistancePx * 0.5f) {
                    setEndpoint(compact = false)
                    phase = PHASE_INACTIVE
                }
            } else {
                reverseDistancePx = 0f
            }
        } else if (deltaY > 0f) {
            progress = (progress + deltaY / activeDistancePx).coerceIn(0.01f, 1f)
            if (progress >= 1f) {
                setEndpoint(compact = true)
                phase = PHASE_INACTIVE
            }
        } else if (deltaY < 0f && progress > 0f) {
            progress = (progress + deltaY / activeDistancePx).coerceIn(0f, 1f)
        }
    }

    internal fun bind(
        enabled: Boolean,
        activeDistancePx: Float,
        viewportProvider: () -> DockViewportMetrics?,
    ) {
        this.viewportProvider = viewportProvider
        this.enabled = enabled
        this.activeDistancePx = activeDistancePx
        this.minimumRangePx = activeDistancePx * 1.5f
        if (!isEffectivelyEnabled()) finishGesture()
    }

    internal fun updateEnabled(enabled: Boolean, hasViewport: Boolean) {
        this.enabled = enabled
        if (!enabled || !hasViewport) finishGesture()
    }

    internal fun onViewportIdle() {
        finishGesture()
    }

    internal fun finishGesture() {
        if (!userSession) return
        userSession = false
        isTracking = false
        decelerating = false
        phase = PHASE_INACTIVE
        crossesStart = false
        setEndpoint(floor(progress) == 1f)
    }

    private fun accepts(source: NestedScrollSource): Boolean =
        userSession && (source == NestedScrollSource.UserInput || decelerating)

    private fun beginDrag() {
        userSession = true
        isTracking = true
        decelerating = false
        phase = PHASE_AWAITING
        initialProgress = progress
        crossesStart = false
        reverseDistancePx = 0f
    }

    private fun setEndpoint(compact: Boolean) {
        progress = if (compact) 1f else 0f
        compactTarget = compact
        reverseDistancePx = 0f
    }

    private fun advance(signedDelta: Float) {
        if (signedDelta == 0f) return
        val vp = viewportProvider()
        if (phase == PHASE_AWAITING && signedDelta > 0f && (vp?.atEnd == true) && progress != 0f) {
            setEndpoint(compact = false)
            phase = PHASE_INACTIVE
            return
        }
        // Restore cleanly when scrolling back up in long lists as well as at start boundary.
        if (compactTarget) {
            if (signedDelta < 0f) {
                reverseDistancePx = (reverseDistancePx - signedDelta).coerceAtLeast(0f)
                if (reverseDistancePx >= activeDistancePx * 0.5f) {
                    setEndpoint(compact = false)
                    phase = PHASE_INACTIVE
                }
            } else {
                reverseDistancePx = 0f
            }
            return
        }
        if (phase == PHASE_INACTIVE) return
        if (phase == PHASE_AWAITING) {
            val range = vp?.rangePx ?: 0f
            if (signedDelta < 0f || !range.isFinite() || range < minimumRangePx) return
            phase = PHASE_ACTIVE
            initialProgress = progress
        }
        if ((vp?.atStart == true) && signedDelta < 0f && initialProgress != 0f) {
            setEndpoint(compact = false)
            phase = PHASE_INACTIVE
        } else if (progress != 1f) {
            progress = (progress + signedDelta / activeDistancePx).coerceIn(0.01f, 1f)
            if (progress == 1f) {
                setEndpoint(compact = true)
                phase = PHASE_INACTIVE
            }
        }
    }

    companion object {
        private const val PHASE_INACTIVE = 0
        private const val PHASE_AWAITING = 1
        private const val PHASE_ACTIVE = 2
        val Saver: Saver<DockScrollCompactState, Boolean> = Saver(
            save = { it.compactTarget },
            restore = { DockScrollCompactState(it) },
        )
    }
}

/**
 * Shared scroll compact holder so routes can bind scroll state to [FloatingGlassDock]
 * even if the dock composable does not receive an explicit state parameter.
 */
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
    val activeDistancePx = with(LocalDensity.current) { 64.dp.toPx() }
    SideEffect { state.bind(enabled, activeDistancePx, viewportProvider) }
    DisposableEffect(state) {
        DockScrollBridge.activeState = state
        onDispose {
            if (DockScrollBridge.activeState === state) DockScrollBridge.activeState = null
        }
    }
    LaunchedEffect(state, viewportProvider, enabled) {
        snapshotFlow { viewportProvider() }.collectLatest { viewport ->
            state.updateEnabled(enabled, viewport != null)
            state.finishGesture()
            if (viewport != null) {
                snapshotFlow { viewport.isScrolling }.collect { scrolling ->
                    if (!scrolling) state.onViewportIdle()
                }
            }
        }
    }
    state.compactAnimation = animateFloatAsState(
        targetValue = if (state.compactTarget) 1f else 0f,
        animationSpec = dockCompactSpring(response = 0.3f),
        label = "DockCompactProgress",
    )
    // Read the continuous target outside composition so Animatable preserves velocity across deltas
    // (exact pattern from glasmio-GlasmioNavigationScrollState.kt).
    val scrollHint = remember(state) { Animatable(0f) }
    LaunchedEffect(scrollHint) {
        snapshotFlow {
            val progress = state.progress
            if (progress > 0f && progress < 1f) progress else 0f
        }.collect { target ->
            val response = when {
                target == 0f -> 0.3f
                state.isTracking -> 0.1f
                else -> 0.5f
            }
            launch { scrollHint.animateTo(target, dockCompactSpring(response)) }
        }
    }
    state.scrollHintAnimation = scrollHint.asState()
    return state
}

/** Exact recovered UIKit spring adapter from glasmio-GlasmioNavigationScrollState.kt. */
private fun dockCompactSpring(response: Float) = spring<Float>(
    dampingRatio = 0.8f,
    stiffness = ((2.0 * PI / response) * (2.0 * PI / response)).toFloat(),
    visibilityThreshold = 0.0001f,
)

private const val TAB_BAR_INSET_DP = 4f
private const val DOCK_CIRCLE_GAP_DP = 10f
private const val COMPACT_MINI_HEIGHT_RATIO = 0.72f
private const val COMPACT_MINI_WIDTH_RATIO = 0.76f
private const val COMPACT_MIN_HEIGHT_DP = 42f
private val LIGHT_ACTIVE_RED = Color(0xFFFF3B30)
private val DARK_ACTIVE_RED_REFRACT = Color(0xFFFF6961)

private val VISIBLE_DOCK_TABS: List<GlassTab> = listOf(
    GlassTab.HOME,
    GlassTab.SONGS,
    GlassTab.PLAYLISTS,
    GlassTab.FAVORITES,
)

/** Crisp SF-Symbols-style 8-tooth outlined settings gear icon (no external icon dependency risk). */
private val SettingsGearIcon: ImageVector by lazy {
    val cx = 12f
    val cy = 12f
    val teeth = 8
    val sector = (2.0 * PI / teeth)
    val rInner = 6.95f
    val rOuter = 9.45f
    val rHole = 3.15f
    val k = rHole * 0.55228475f

    ImageVector.Builder(
        name = "SettingsGear",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.85f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            for (i in 0 until teeth) {
                val a0 = i * sector - PI / 2.0
                val aRiseBase = a0 - sector * 0.27
                val aRiseTip = a0 - sector * 0.145
                val aFallTip = a0 + sector * 0.145
                val aFallBase = a0 + sector * 0.27

                val x1 = (cx + cos(aRiseBase) * rInner).toFloat()
                val y1 = (cy + sin(aRiseBase) * rInner).toFloat()
                val x2 = (cx + cos(aRiseTip) * rOuter).toFloat()
                val y2 = (cy + sin(aRiseTip) * rOuter).toFloat()
                val x3 = (cx + cos(aFallTip) * rOuter).toFloat()
                val y3 = (cy + sin(aFallTip) * rOuter).toFloat()
                val x4 = (cx + cos(aFallBase) * rInner).toFloat()
                val y4 = (cy + sin(aFallBase) * rInner).toFloat()

                if (i == 0) moveTo(x1, y1) else lineTo(x1, y1)
                lineTo(x2, y2)
                lineTo(x3, y3)
                lineTo(x4, y4)
            }
            close()
        }
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.85f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(cx, cy - rHole)
            curveTo(cx + k, cy - rHole, cx + rHole, cy - k, cx + rHole, cy)
            curveTo(cx + rHole, cy + k, cx + k, cy + rHole, cx, cy + rHole)
            curveTo(cx - k, cy + rHole, cx - rHole, cy + k, cx - rHole, cy)
            curveTo(cx - rHole, cy - k, cx - k, cy - rHole, cx, cy - rHole)
            close()
        }
    }.build()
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

private data class TabContentRenderSnapshot(
    val tabs: List<GlassTab>,
    val selectedIndex: Int,
    val showLabels: Boolean,
    val pillLeftDp: Float,
    val pillRightDp: Float,
    val pillTopDp: Float,
    val pillHeightDp: Float,
    val restingWeight: Float,
    val motionStretch: Float,
    val isDark: Boolean,
    val fontFamily: FontFamily,
    val activeFractions: List<Float>,
)

private class TabBarHostViews(
    val rootGlass: BatterySafeLiquidGlassView,
    val contentView: ComposeView,
    val dropletGlass: BatterySafeLiquidGlassView,
)

/**
 * Floating 4-tab capsule (HOME, SONGS, Playlists, Favorites) + separate right Settings gear glass
 * circle + dynamic Mini-Player capsule powered by real QWEA0 `REGULAR` glass and `CLEAR`
 * selection `droplet` refraction, with glasmio spring/scroll-morph clocks and optical selection pill.
 */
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
    onMenuClick: (() -> Unit)? = null,
    compactState: DockScrollCompactState? = null,
) {
    val backdrop = LocalGlassBackdrop.current
    val themeEnv = LocalGlassThemeEnv.current
    val density = LocalDensity.current
    val appFont = LocalAppFontFamily.current

    val currentOnTabSelected by rememberUpdatedState(onTabSelected)
    val currentOnOpenNowPlaying by rememberUpdatedState(onOpenNowPlaying)
    val currentOnMenuClick by rememberUpdatedState(onMenuClick)
    val tabs = remember { VISIBLE_DOCK_TABS }

    val reduceMotion = themeEnv?.reduceMotion ?: false
    val reduceTransparency = themeEnv?.reduceTransparency ?: false
    val currentReduceMotion by rememberUpdatedState(reduceMotion)
    val haloScope = rememberCoroutineScope()

    val miniHaloProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    val miniHaloRenderer = remember { CapsulePressHaloRenderer() }
    var miniHaloDownPos by remember { mutableStateOf(Offset.Zero) }
    var miniHaloPos by remember { mutableStateOf(Offset.Zero) }
    var miniHaloDragDist by remember { mutableFloatStateOf(0f) }

    val tabHaloProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    val tabHaloRenderer = remember { CapsulePressHaloRenderer() }
    var tabHaloDownPos by remember { mutableStateOf(Offset.Zero) }
    var tabHaloPos by remember { mutableStateOf(Offset.Zero) }
    var tabHaloDragDist by remember { mutableFloatStateOf(0f) }

    val menuHaloProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    val menuHaloRenderer = remember { CapsulePressHaloRenderer() }
    var menuHaloDownPos by remember { mutableStateOf(Offset.Zero) }
    var menuHaloPos by remember { mutableStateOf(Offset.Zero) }
    var menuHaloDragDist by remember { mutableFloatStateOf(0f) }

    val fallbackAppearance = remember { GlassAppearance(initialDark = false) }
    val snap = themeEnv?.appearanceSnapshot ?: fallbackAppearance.snapshot()
    val tokens = themeEnv?.tokens ?: AppColorPalettes.tokensFor(snap.isDark)

    val initialTabIndex = tabs.indexOf(selectedTab).takeIf { it >= 0 } ?: 0
    val tabPhysics = remember {
        TabBarPhysics(
            count = tabs.size,
            initialSelectedIndex = initialTabIndex,
        )
    }
    val miniPhysics = remember {
        MiniPlayerVisibilityPhysics(
            initialVisible = MiniPlayerVisibilityPhysics.shouldShowMiniPlayer(
                miniPlayer.hasLoadedTrack,
                miniPlayer.playbackState,
            ),
        )
    }
    val capsuleHeightDp = DesignTokens.CAPSULE_HEIGHT_DP
    val miniPressPhysics = remember { GlassPressPhysics(360.0, capsuleHeightDp.toDouble()) }
    val menuPressPhysics = remember {
        GlassPressPhysics(capsuleHeightDp.toDouble(), capsuleHeightDp.toDouble())
    }
    tabPhysics.reduceMotion = reduceMotion
    miniPhysics.reduceMotion = reduceMotion
    miniPressPhysics.reduceMotion = reduceMotion
    menuPressPhysics.reduceMotion = reduceMotion

    // Resolve external or bridged scroll compact state.
    val effectiveCompactState = compactState ?: DockScrollBridge.activeState
    val rawCompactProgress = effectiveCompactState?.compactProgress?.value ?: 0f
    val rawScrollHint = effectiveCompactState?.scrollHintProgress?.value ?: 0f
    // Clamp strictly >= 0 so the mini-player NEVER moves upward past its resting top edge.
    val compactP = if (reduceMotion) {
        if (effectiveCompactState?.compactTarget == true) 1f else 0f
    } else {
        rawCompactProgress.coerceIn(0f, 1f)
    }
    val hintP = if (reduceMotion) 0f else rawScrollHint.coerceIn(0f, 1f)
    // Five-percent platter hint while actively scrolling before compact endpoint flips.
    val platterHintScale = 1f - 0.05f * hintP

    var runningTicker by remember { mutableStateOf(false) }
    var animTick by remember { mutableIntStateOf(0) }
    var clockSec by remember { mutableStateOf(0.0) }
    var tabBarWidthPx by remember { mutableIntStateOf(0) }
    var miniWidthPx by remember { mutableIntStateOf(0) }
    var miniHeightPx by remember { mutableIntStateOf(0) }

    // Elastic pill slide driven by glasmio's recovered nativeNavigationSpring formula.
    val pillLeftAnim = remember { Animatable(TAB_BAR_INSET_DP) }
    val pillRightAnim = remember { Animatable(TAB_BAR_INSET_DP + 64f) }
    val tapLensPulse = remember { Animatable(0f) }
    var pillInitialized by remember { mutableStateOf(false) }
    var prevSelectedTabIdx by remember { mutableIntStateOf(initialTabIndex) }
    var activeVisualTabIdx by remember { mutableIntStateOf(initialTabIndex) }

    val activeTabFractions = tabs.indices.map { idx ->
        animateFloatAsState(
            targetValue = if (idx == activeVisualTabIdx) 1f else 0f,
            animationSpec = if (reduceMotion) {
                spring(stiffness = 10_000f)
            } else {
                dockCompactSpring(response = 0.3f)
            },
            label = "tabActiveFrac_$idx",
        ).value
    }

    var lastRetainedSong by remember { mutableStateOf(miniPlayer.song) }
    if (miniPlayer.song != null) {
        lastRetainedSong = miniPlayer.song
    }

    val targetIdx = tabs.indexOf(selectedTab).takeIf { it >= 0 }
    if (targetIdx != null && tabPhysics.selectedIndex != targetIdx && !tabPhysics.isPressed) {
        tabPhysics.select(targetIdx)
        activeVisualTabIdx = targetIdx
        runningTicker = true
    } else if (!tabPhysics.isPressed && activeVisualTabIdx != tabPhysics.selectedIndex) {
        activeVisualTabIdx = tabPhysics.selectedIndex
    }

    val wantMiniVisible = MiniPlayerVisibilityPhysics.shouldShowMiniPlayer(
        miniPlayer.hasLoadedTrack,
        miniPlayer.playbackState,
    )
    if (miniPhysics.targetVisible != wantMiniVisible) {
        miniPhysics.setPlaybackState(
            hasLoadedTrack = miniPlayer.hasLoadedTrack,
            playbackState = miniPlayer.playbackState,
        )
        runningTicker = true
    } else if (!miniPhysics.isSettled) {
        runningTicker = true
    }

    val isMiniMounted = miniPhysics.isMounted && lastRetainedSong != null

    LaunchedEffect(isMiniMounted) {
        if (!isMiniMounted) {
            miniHaloProgress.snapTo(0f)
            miniHaloDragDist = 0f
        }
    }

    val dockBottomPadDp = DesignTokens.BOTTOM_OFFSET_DP
    val miniGapDp = DesignTokens.CAPSULE_GAP_DP
    val compactMiniHeightDp = (capsuleHeightDp * COMPACT_MINI_HEIGHT_RATIO).coerceAtLeast(COMPACT_MIN_HEIGHT_DP)
    val miniCurrentHeightDp = capsuleHeightDp + (compactMiniHeightDp - capsuleHeightDp) * compactP
    val totalHeightDp = if (isMiniMounted) {
        capsuleHeightDp * 2f + miniGapDp
    } else {
        capsuleHeightDp
    }

    LaunchedEffect(isMiniMounted, miniPhysics.extraBottomInsetDp, compactP) {
        val compactSavingsDp = if (isMiniMounted) {
            (capsuleHeightDp - compactMiniHeightDp) * compactP
        } else {
            0f
        }
        onBottomInsetDpChanged(
            dockBottomPadDp + capsuleHeightDp + (miniPhysics.extraBottomInsetDp - compactSavingsDp).coerceAtLeast(0f),
        )
    }

    val isTapLensActive = tapLensPulse.value > 0.008f
    val isCompactTransitioning = rawCompactProgress > 0.002f && rawCompactProgress < 0.998f
    DisposableEffect(backdrop, runningTicker, isCompactTransitioning, isTapLensActive) {
        val endMotion = if (runningTicker || isCompactTransitioning || isTapLensActive) {
            backdrop?.beginAnimationMotion()
        } else {
            null
        }
        onDispose { endMotion?.invoke() }
    }

    LaunchedEffect(runningTicker) {
        if (!runningTicker) return@LaunchedEffect
        var lastNs = 0L
        while (runningTicker) {
            withFrameNanos { ns ->
                val dt = if (lastNs == 0L) 1.0 / 60.0 else ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                if (lastNs == 0L) {
                    lastNs = ns
                } else {
                    clockSec += dt
                    lastNs = ns
                }
                val tActive = tabPhysics.tick(clockSec)
                val mActive = miniPhysics.tick(dt)
                val pActive = miniPressPhysics.tick(dt)
                val menuActive = menuPressPhysics.tick(dt)
                animTick++
                if (!tActive && !mActive && !pActive && !menuActive) {
                    runningTicker = false
                    if (!miniPhysics.isMounted && !miniPhysics.targetVisible) {
                        lastRetainedSong = null
                    }
                }
            }
        }
    }

    val pxPerDp = density.density
    val capsuleHeightPx = capsuleHeightDp * pxPerDp

    // Slide the active optical lens pill using glasmio's damping=0.8 spring formula and pulse
    // the live QWEA0 CLEAR refraction droplet across the icons even on quick taps.
    val tabBarWidthDp = if (tabBarWidthPx > 0) tabBarWidthPx / pxPerDp else 0f
    LaunchedEffect(activeVisualTabIdx, tabBarWidthDp, tabPhysics.isPressed, reduceMotion) {
        if (tabBarWidthDp <= TAB_BAR_INSET_DP * 2f) return@LaunchedEffect
        val usableW = tabBarWidthDp - TAB_BAR_INSET_DP * 2f
        val slotW = usableW / tabs.size.toFloat()
        val destLeft = TAB_BAR_INSET_DP + activeVisualTabIdx * slotW
        val destRight = destLeft + slotW

        if (!pillInitialized || reduceMotion) {
            pillLeftAnim.snapTo(destLeft)
            pillRightAnim.snapTo(destRight)
            tapLensPulse.snapTo(0f)
            pillInitialized = true
            prevSelectedTabIdx = activeVisualTabIdx
            return@LaunchedEffect
        }
        if (tabPhysics.isPressed) return@LaunchedEffect

        val tabChanged = activeVisualTabIdx != prevSelectedTabIdx
        val movingRight = activeVisualTabIdx >= prevSelectedTabIdx
        prevSelectedTabIdx = activeVisualTabIdx
        val leadSpec = dockCompactSpring(response = 0.24f)
        val trailSpec = dockCompactSpring(response = 0.34f)
        launch {
            pillLeftAnim.animateTo(destLeft, if (movingRight) trailSpec else leadSpec)
        }
        launch {
            pillRightAnim.animateTo(destRight, if (movingRight) leadSpec else trailSpec)
        }
        if (tabChanged) {
            launch {
                tapLensPulse.animateTo(1f, dockCompactSpring(response = 0.16f))
                tapLensPulse.animateTo(0f, dockCompactSpring(response = 0.32f))
            }
        }
    }

    var tabHostViews by remember { mutableStateOf<TabBarHostViews?>(null) }
    var miniGlassRef by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }
    var menuGlassRef by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }

    DisposableEffect(backdrop, tabHostViews) {
        val hosts = tabHostViews
        if (backdrop != null && hosts != null) {
            backdrop.registerGlassView(hosts.rootGlass)
            backdrop.registerGlassView(hosts.dropletGlass)
        }
        onDispose {
            if (backdrop != null && hosts != null) {
                backdrop.unregisterGlassView(hosts.rootGlass)
                backdrop.unregisterGlassView(hosts.dropletGlass)
            }
        }
    }

    DisposableEffect(backdrop, miniGlassRef, isMiniMounted) {
        val glass = miniGlassRef
        if (backdrop != null && glass != null && isMiniMounted) {
            backdrop.registerGlassView(glass)
        }
        onDispose {
            if (backdrop != null && glass != null) {
                backdrop.unregisterGlassView(glass)
            }
        }
    }

    DisposableEffect(backdrop, menuGlassRef) {
        val glass = menuGlassRef
        if (backdrop != null && glass != null) {
            backdrop.registerGlassView(glass)
        }
        onDispose {
            if (backdrop != null && glass != null) {
                backdrop.unregisterGlassView(glass)
            }
        }
    }

    val accentColor = Color(tokens.accentArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val dividerTrack = Color(tokens.dividerArgb)

    val tabContentState: MutableState<TabContentRenderSnapshot> = remember {
        mutableStateOf(
            TabContentRenderSnapshot(
                tabs = tabs,
                selectedIndex = tabPhysics.selectedIndex,
                showLabels = showTabLabels,
                pillLeftDp = TAB_BAR_INSET_DP,
                pillRightDp = TAB_BAR_INSET_DP + 64f,
                pillTopDp = TAB_BAR_INSET_DP,
                pillHeightDp = capsuleHeightDp - TAB_BAR_INSET_DP * 2f,
                restingWeight = 1f,
                motionStretch = 0f,
                isDark = snap.isDark,
                fontFamily = appFont,
                activeFractions = tabs.indices.map { if (it == initialTabIndex) 1f else 0f },
            ),
        )
    }

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = dockBottomPadDp.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth(DesignTokens.CAPSULE_WIDTH_FRACTION)
                .height(totalHeightDp.dp),
        ) {
            val dockWidthDp = maxWidth.value
            val expectedTabBarWidthDp = (dockWidthDp - DOCK_CIRCLE_GAP_DP - capsuleHeightDp).coerceAtLeast(160f)
            val effectiveTabBarWidthDp = if (tabBarWidthDp > 1f) tabBarWidthDp else expectedTabBarWidthDp
            tabPhysics.layout(effectiveTabBarWidthDp.toDouble(), capsuleHeightDp.toDouble(), tabs.size)

            val miniWidthFraction = 1f - (1f - COMPACT_MINI_WIDTH_RATIO) * compactP
            val miniWidthDp = dockWidthDp * miniWidthFraction
            miniPressPhysics.setSize(miniWidthDp.toDouble(), miniCurrentHeightDp.toDouble())

            @Suppress("UNUSED_VARIABLE")
            val tickVal = animTick
            @Suppress("UNUSED_VARIABLE")
            val sceneVer = backdrop?.sceneDrawTick?.intValue ?: 0

            val physicsPillDp = tabPhysics.pillRectDp
            val lensRectDp = tabPhysics.lensRectDp
            val lift = tabPhysics.liftProgress
            val tapLens = tapLensPulse.value.coerceIn(0f, 1f)
            val restingWeight = ((1f - lift) * (1f - 0.30f * tapLens)).coerceIn(0f, 1f)
            val isDark = snap.isDark
            val isDynamic = (backdrop?.isDynamicActive ?: false) || isCompactTransitioning || isTapLensActive
            val isForeground = backdrop?.isForeground ?: true

            val usableW = (effectiveTabBarWidthDp - TAB_BAR_INSET_DP * 2f).coerceAtLeast(1f)
            val slotW = usableW / tabs.size.toFloat()

            // During active drag track TabBarPhysics directly; at rest/tap use glasmio spring pill.
            val displayPillLeftDp = if (tabPhysics.isPressed) {
                val center = (physicsPillDp.left + physicsPillDp.right) * 0.5f
                (center - slotW * 0.5f).coerceIn(
                    TAB_BAR_INSET_DP,
                    (effectiveTabBarWidthDp - TAB_BAR_INSET_DP - slotW).coerceAtLeast(TAB_BAR_INSET_DP),
                )
            } else {
                pillLeftAnim.value
            }
            val displayPillRightDp = if (tabPhysics.isPressed) {
                (displayPillLeftDp + slotW).coerceAtMost(effectiveTabBarWidthDp - TAB_BAR_INSET_DP)
            } else {
                pillRightAnim.value
            }
            val motionStretch = (((displayPillRightDp - displayPillLeftDp) - slotW) / slotW)
                .coerceIn(0f, 1f)

            tabContentState.value = TabContentRenderSnapshot(
                tabs = tabs,
                selectedIndex = activeVisualTabIdx,
                showLabels = showTabLabels,
                pillLeftDp = displayPillLeftDp,
                pillRightDp = displayPillRightDp,
                pillTopDp = TAB_BAR_INSET_DP,
                pillHeightDp = (capsuleHeightDp - TAB_BAR_INSET_DP * 2f).coerceAtLeast(24f),
                restingWeight = restingWeight,
                motionStretch = maxOf(motionStretch, tapLens),
                isDark = isDark,
                fontFamily = appFont,
                activeFractions = activeTabFractions,
            )

            // 1. Mini-Player Capsule (`REGULAR` QWEA0 glass) — compacts & moves DOWN in place on scroll.
            val displaySong = lastRetainedSong
            if (isMiniMounted && displaySong != null) {
                // Strictly non-negative downward travel so the morph NEVER moves upward!
                val compactDownDp = (capsuleHeightDp - miniCurrentHeightDp) + (miniGapDp * 0.25f) * compactP
                val miniTyPx = (miniPhysics.translationYDp.coerceAtLeast(0f) + compactDownDp.coerceAtLeast(0f)) * pxPerDp
                val miniScale = miniPhysics.scale
                val miniAlpha = miniPhysics.alpha
                val pressSx = miniPressPhysics.scaleX
                val pressSy = miniPressPhysics.scaleY
                val pressDx = miniPressPhysics.driftXDp * pxPerDp
                val pressDy = miniPressPhysics.driftYDp * pxPerDp
                val totalSx = miniScale * pressSx * platterHintScale
                val totalSy = miniScale * pressSy * platterHintScale

                val artistAlpha = (1f - compactP / 0.45f).coerceIn(0f, 1f)
                val nextButtonAlpha = (1f - (compactP - 0.15f) / 0.45f).coerceIn(0f, 1f)
                val showNextSlot = nextButtonAlpha > 0.02f
                val coverDiameterDp = (DesignTokens.MINI_COVER_DIAMETER_DP +
                    ((compactMiniHeightDp - 8f) - DesignTokens.MINI_COVER_DIAMETER_DP) * compactP)
                    .coerceAtLeast(28f)
                val titleSizeSp = 14f - 1.2f * compactP

                val coverSrc = if (miniPlayer.song?.id == displaySong.id) {
                    miniPlayer.coverSource
                } else {
                    CoverLoader.CoverSource(
                        coverIndex = displaySong.coverIndex,
                        artUri = displaySong.albumArtUri,
                        fallbackContentUri = displaySong.contentUri,
                    )
                }
                val coverBitmap = CoverLoader.rememberCoverBitmap(coverSrc, 128)
                val titleText = if (miniPlayer.song?.id == displaySong.id) {
                    miniPlayer.resolvedTitle.ifBlank { displaySong.title }
                } else {
                    displaySong.title
                }
                val artistText = if (miniPlayer.song?.id == displaySong.id) {
                    miniPlayer.resolvedArtist.ifBlank { displaySong.artist }
                } else {
                    displaySong.artist
                }
                val strictInk = strictIconInk(isDark)

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(miniWidthFraction)
                        .height(miniCurrentHeightDp.dp)
                        .offset { IntOffset(0, miniTyPx.roundToInt()) }
                        .onSizeChanged {
                            miniWidthPx = it.width
                            miniHeightPx = it.height
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = true)
                                if (!miniPhysics.targetVisible) return@awaitEachGesture
                                val d = density.density
                                miniPressPhysics.pointerDown(
                                    down.position.x.toDouble() / d,
                                    down.position.y.toDouble() / d,
                                )
                                runningTicker = true
                                miniHaloDownPos = down.position
                                miniHaloPos = down.position
                                miniHaloDragDist = 0f
                                haloScope.launch {
                                    if (currentReduceMotion) miniHaloProgress.snapTo(1f)
                                    else miniHaloProgress.animateTo(1f, CAPSULE_HALO_IN_SPRING)
                                }
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        miniPressPhysics.pointerUp()
                                        haloScope.launch {
                                            if (currentReduceMotion) miniHaloProgress.snapTo(0f)
                                            else miniHaloProgress.animateTo(0f, CAPSULE_HALO_OUT_SPRING)
                                        }
                                        val hit = change != null &&
                                            change.position.x in -12f..(size.width + 12f) &&
                                            change.position.y in -12f..(size.height + 12f)
                                        if (hit && change.changedToUp()) {
                                            currentOnOpenNowPlaying()
                                        }
                                        break
                                    } else {
                                        miniPressPhysics.pointerMove(
                                            change.position.x.toDouble() / d,
                                            change.position.y.toDouble() / d,
                                        )
                                        miniHaloPos = change.position
                                        miniHaloDragDist = hypot(
                                            change.position.x - miniHaloDownPos.x,
                                            change.position.y - miniHaloDownPos.y,
                                        )
                                    }
                                }
                            }
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0.5f, 1f)
                                scaleX = totalSx
                                scaleY = totalSy
                                translationX = pressDx
                                translationY = pressDy
                                alpha = miniAlpha
                            }
                            .shadow(
                                elevation = (12f - 3f * compactP).dp,
                                shape = CircleShape,
                                clip = false,
                                ambientColor = Color.Black.copy(alpha = if (isDark) 0.34f else 0.16f),
                                spotColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.22f),
                            ),
                    )

                    AndroidView(
                        factory = { ctx ->
                            BatterySafeLiquidGlassView(ctx).also { miniGlassRef = it }
                        },
                        update = { glassView ->
                            miniGlassRef = glassView
                            val cfg = Qwea0GlassConfigs.configKey(
                                shortSidePx = capsuleHeightPx,
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                isForeground = isForeground,
                                isDynamic = isDynamic,
                                backdropSource = backdrop?.backdropView,
                            )
                            if (glassView.appliedConfigKey != cfg) {
                                glassView.appliedConfigKey = cfg
                                Qwea0GlassConfigs.applyRegularCapsule(
                                    view = glassView,
                                    shortSidePx = capsuleHeightPx,
                                    isDark = isDark,
                                    reduceTransparency = reduceTransparency,
                                    isForeground = isForeground,
                                    isDynamic = isDynamic,
                                    backdropSource = backdrop?.backdropView,
                                )
                            }
                            if (miniWidthPx > 0 && miniHeightPx > 0) {
                                glassView.setPrimaryShape(
                                    RectF(0f, 0f, miniWidthPx.toFloat(), miniHeightPx.toFloat()),
                                    miniHeightPx * 0.5f,
                                )
                                glassView.pivotX = miniWidthPx * 0.5f
                                glassView.pivotY = miniHeightPx.toFloat()
                            }
                            glassView.scaleX = totalSx
                            glassView.scaleY = totalSy
                            glassView.translationX = pressDx
                            glassView.translationY = pressDy
                            glassView.alpha = miniAlpha
                            glassView.invalidate()
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0.5f, 1f)
                                scaleX = totalSx
                                scaleY = totalSy
                                translationX = pressDx
                                translationY = pressDy
                                alpha = miniAlpha
                                shape = CircleShape
                                clip = true
                            }
                            .drawBehind {
                                val p = miniHaloProgress.value.coerceIn(0f, 1f)
                                if (p > 0.001f) {
                                    miniHaloRenderer.draw(
                                        scope = this,
                                        cornerRadiusPx = size.height * 0.5f,
                                        position = miniHaloPos,
                                        dragDistancePx = miniHaloDragDist,
                                        isDark = isDark,
                                        progress = p,
                                    )
                                }
                            },
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0.5f, 1f)
                                scaleX = totalSx
                                scaleY = totalSy
                                translationX = pressDx
                                translationY = pressDy
                                alpha = miniAlpha
                            }
                            .padding(start = 5.dp, end = if (showNextSlot) 6.dp else 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(coverDiameterDp.dp)
                                .clip(CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (coverBitmap != null) {
                                Image(
                                    bitmap = coverBitmap,
                                    contentDescription = displaySong.album,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                AnimatedHaloSurface(
                                    phase = miniPlayer.haloPhase,
                                    brightness = miniPlayer.haloBrightness,
                                    bassLift = miniPlayer.haloBassLift,
                                    reduceMotion = reduceMotion,
                                    maxBufferPx = 128,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width((10f - 2f * compactP).dp))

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
                                    color = textPrimary,
                                    fontSize = titleSizeSp.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                            if (artistAlpha > 0.02f) {
                                BasicText(
                                    text = artistText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(
                                        fontFamily = appFont,
                                        color = textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Normal,
                                    ),
                                    modifier = Modifier.graphicsLayer { alpha = artistAlpha },
                                )
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size((DesignTokens.MIN_TOUCH_TARGET_DP - 8f * compactP).dp)
                                .clip(CircleShape)
                                .semantics {
                                    role = Role.Button
                                    contentDescription = if (miniPlayer.isPlaying) "Pause" else "Play"
                                }
                                .clickable(onClick = onTogglePlayPause),
                        ) {
                            Canvas(modifier = Modifier.size((36f - 4f * compactP).dp)) {
                                val strokePx = 2.2.dp.toPx()
                                val clampedProgress = progressProvider().coerceIn(0f, 1f)
                                drawArc(
                                    color = dividerTrack.copy(alpha = 0.55f),
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                )
                                if (clampedProgress > 0.002f) {
                                    drawArc(
                                        color = accentColor,
                                        startAngle = -90f,
                                        sweepAngle = 360f * clampedProgress,
                                        useCenter = false,
                                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                    )
                                }
                            }
                            Image(
                                imageVector = if (miniPlayer.isPlaying) AppIcons.Pause else AppIcons.Play,
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(strictInk),
                                modifier = Modifier.size((18f - 2f * compactP).dp),
                            )
                        }

                        if (showNextSlot) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size((DesignTokens.MIN_TOUCH_TARGET_DP * nextButtonAlpha).dp)
                                    .clip(CircleShape)
                                    .graphicsLayer {
                                        alpha = nextButtonAlpha
                                        scaleX = 0.7f + 0.3f * nextButtonAlpha
                                        scaleY = 0.7f + 0.3f * nextButtonAlpha
                                    }
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Next track"
                                    }
                                    .clickable(onClick = onNextTrack),
                            ) {
                                Image(
                                    imageVector = AppIcons.Next,
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(strictInk),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 2. Bottom Row: 4-tab QWEA0 REGULAR Capsule (left) + separate Settings Gear Glass Circle (right)
            val platterSx = tabPhysics.platterScaleX.toFloat() * platterHintScale
            val platterSy = tabPhysics.platterScaleY.toFloat() * platterHintScale
            val platterDx = (tabPhysics.platterDriftX * pxPerDp).toFloat()
            val platterDy = (tabPhysics.platterDriftY * pxPerDp).toFloat()

            val menuSx = menuPressPhysics.scaleX * platterHintScale
            val menuSy = menuPressPhysics.scaleY * platterHintScale
            val menuDx = menuPressPhysics.driftXDp * pxPerDp
            val menuDy = menuPressPhysics.driftYDp * pxPerDp
            val menuLightValue = menuHaloProgress.value.coerceIn(0f, 1f)
            val menuIconInk = strictIconInk(isDark)

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(capsuleHeightDp.dp),
                horizontalArrangement = Arrangement.spacedBy(DOCK_CIRCLE_GAP_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 2a. 4-Tab Capsule
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onSizeChanged { tabBarWidthPx = it.width },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = platterSx
                                scaleY = platterSy
                                translationX = platterDx
                                translationY = platterDy
                            }
                            .shadow(
                                elevation = 12.dp,
                                shape = CircleShape,
                                clip = false,
                                ambientColor = Color.Black.copy(alpha = if (isDark) 0.34f else 0.16f),
                                spotColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.22f),
                            ),
                    )

                    AndroidView(
                        factory = { ctx ->
                            val rootGlass = BatterySafeLiquidGlassView(ctx)
                            val contentCompose = ComposeView(ctx).apply {
                                isClickable = false
                                isFocusable = false
                                setBackgroundColor(AndroidColor.TRANSPARENT)
                                setContent {
                                    TabBarCrispContent(tabContentState.value)
                                }
                            }
                            val droplet = BatterySafeLiquidGlassView(ctx).apply {
                                visibility = View.GONE
                            }
                            rootGlass.addView(
                                contentCompose,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                            rootGlass.addView(
                                droplet,
                                FrameLayout.LayoutParams(1, 1),
                            )
                            TabBarHostViews(rootGlass, contentCompose, droplet).also {
                                tabHostViews = it
                            }
                            rootGlass
                        },
                        update = { rootGlass ->
                            val hosts = tabHostViews ?: return@AndroidView
                            val cfg = Qwea0GlassConfigs.configKey(
                                shortSidePx = capsuleHeightPx,
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                isForeground = isForeground,
                                isDynamic = isDynamic,
                                backdropSource = backdrop?.backdropView,
                            )
                            if (rootGlass.appliedConfigKey != cfg) {
                                rootGlass.appliedConfigKey = cfg
                                Qwea0GlassConfigs.applyRegularCapsule(
                                    view = rootGlass,
                                    shortSidePx = capsuleHeightPx,
                                    isDark = isDark,
                                    reduceTransparency = reduceTransparency,
                                    isForeground = isForeground,
                                    isDynamic = isDynamic,
                                    backdropSource = backdrop?.backdropView,
                                )
                                rootGlass.invalidate()
                            }
                            rootGlass.scaleX = platterSx
                            rootGlass.scaleY = platterSy
                            rootGlass.translationX = platterDx
                            rootGlass.translationY = platterDy

                            val droplet = hosts.dropletGlass
                            val showLensDroplet = (lift > 0.001f || tapLens > 0.01f) && tabBarWidthPx > 0
                            if (showLensDroplet) {
                                val usePhysicsRect = lift > 0.001f
                                val expandDp = 2.5f * maxOf(lift, tapLens)
                                val lensLeftDp = if (usePhysicsRect) {
                                    lensRectDp.left
                                } else {
                                    displayPillLeftDp - expandDp * 0.6f
                                }
                                val lensTopDp = if (usePhysicsRect) {
                                    lensRectDp.top
                                } else {
                                    TAB_BAR_INSET_DP - expandDp
                                }
                                val lensWidthDp = if (usePhysicsRect) {
                                    lensRectDp.width.toFloat()
                                } else {
                                    (displayPillRightDp - displayPillLeftDp) + expandDp * 1.2f
                                }
                                val lensHeightDp = if (usePhysicsRect) {
                                    lensRectDp.height.toFloat()
                                } else {
                                    (capsuleHeightDp - TAB_BAR_INSET_DP * 2f) + expandDp * 2f
                                }

                                val wPx = (lensWidthDp * pxPerDp).roundToInt().coerceAtLeast(2)
                                val hPx = (lensHeightDp * pxPerDp).roundToInt().coerceAtLeast(2)
                                val lp = droplet.layoutParams as FrameLayout.LayoutParams
                                if (lp.width != wPx || lp.height != hPx) {
                                    lp.width = wPx
                                    lp.height = hPx
                                    droplet.layoutParams = lp
                                }
                                val dropletCfg = Qwea0GlassConfigs.configKey(
                                    shortSidePx = hPx.toFloat(),
                                    isDark = isDark,
                                    reduceTransparency = reduceTransparency,
                                    isForeground = isForeground,
                                    isDynamic = true,
                                    backdropSource = hosts.rootGlass,
                                )
                                if (droplet.appliedConfigKey != dropletCfg) {
                                    droplet.appliedConfigKey = dropletCfg
                                    Qwea0GlassConfigs.applySelectionLens(
                                        view = droplet,
                                        shortSidePx = hPx.toFloat(),
                                        isDark = isDark,
                                        reduceTransparency = reduceTransparency,
                                        isForeground = isForeground,
                                        backdropSource = hosts.rootGlass,
                                    )
                                }
                                droplet.visibility = View.VISIBLE
                                droplet.translationX = lensLeftDp * pxPerDp
                                droplet.translationY = lensTopDp * pxPerDp
                                droplet.alpha = maxOf(
                                    (lift * 4f).coerceIn(0f, 1f),
                                    (tapLens * 0.9f).coerceIn(0f, 1f),
                                )
                                hosts.contentView.invalidate()
                                droplet.invalidate()
                            } else if (droplet.visibility != View.GONE) {
                                droplet.visibility = View.GONE
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Subtle press halo overlay outside rootGlass so droplet capture never self-samples it
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = platterSx
                                scaleY = platterSy
                                translationX = platterDx
                                translationY = platterDy
                                shape = CircleShape
                                clip = true
                            }
                            .drawBehind {
                                val p = tabHaloProgress.value.coerceIn(0f, 1f)
                                if (p > 0.001f) {
                                    tabHaloRenderer.draw(
                                        scope = this,
                                        cornerRadiusPx = size.height * 0.5f,
                                        position = tabHaloPos,
                                        dragDistancePx = tabHaloDragDist,
                                        isDark = isDark,
                                        progress = p,
                                    )
                                }
                            },
                    )

                    // Touch & semantics overlay driving TabBarPhysics + optical lens spring
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val d = density.density
                                    tabPhysics.pointerDown(
                                        down.position.x.toDouble() / d,
                                        down.position.y.toDouble() / d,
                                        clockSec,
                                    )
                                    runningTicker = true
                                    tabHaloDownPos = down.position
                                    tabHaloPos = down.position
                                    tabHaloDragDist = 0f
                                    haloScope.launch {
                                        if (currentReduceMotion) tabHaloProgress.snapTo(1f)
                                        else tabHaloProgress.animateTo(1f, CAPSULE_HALO_IN_SPRING)
                                    }
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) {
                                            val chosenIdx = tabPhysics.pointerUp(clockSec).coerceIn(0, tabs.lastIndex)
                                            val chosenTab = tabs[chosenIdx]
                                            activeVisualTabIdx = chosenIdx
                                            haloScope.launch {
                                                if (currentReduceMotion) tabHaloProgress.snapTo(0f)
                                                else tabHaloProgress.animateTo(0f, CAPSULE_HALO_OUT_SPRING)
                                            }
                                            currentOnTabSelected(chosenTab)
                                            break
                                        } else {
                                            tabPhysics.pointerMove(
                                                change.position.x.toDouble() / d,
                                                change.position.y.toDouble() / d,
                                                clockSec,
                                            )
                                            activeVisualTabIdx = tabPhysics.selectedIndex.coerceIn(0, tabs.lastIndex)
                                            tabHaloPos = change.position
                                            tabHaloDragDist = hypot(
                                                change.position.x - tabHaloDownPos.x,
                                                change.position.y - tabHaloDownPos.y,
                                            )
                                        }
                                    }
                                }
                            },
                    ) {
                        tabs.forEachIndexed { idx, tab ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .semantics {
                                        role = Role.Tab
                                        selected = activeVisualTabIdx == idx
                                        contentDescription = tab.label
                                        onClick(label = tab.label) {
                                            tabPhysics.select(idx)
                                            activeVisualTabIdx = idx
                                            runningTicker = true
                                            currentOnTabSelected(tab)
                                            true
                                        }
                                    },
                            )
                        }
                    }
                }

                // 2b. Separate Settings Gear QWEA0 REGULAR Glass Circle (right beside the tab bar)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(capsuleHeightDp.dp)
                        .semantics {
                            role = Role.Button
                            contentDescription = "Settings"
                            onClick(label = "Settings") {
                                (currentOnMenuClick ?: GlassDockChromeBridge.onMenuClick)?.invoke()
                                true
                            }
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                val d = density.density
                                val hitMarginPx = with(density) { 16.dp.toPx() }
                                menuPressPhysics.pointerDown(
                                    down.position.x.toDouble() / d,
                                    down.position.y.toDouble() / d,
                                )
                                runningTicker = true
                                menuHaloDownPos = down.position
                                menuHaloPos = down.position
                                menuHaloDragDist = 0f
                                haloScope.launch {
                                    if (currentReduceMotion) menuHaloProgress.snapTo(1f)
                                    else menuHaloProgress.animateTo(1f, SEARCH_PRESS_LIGHT_IN_SPRING)
                                }
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        val isUp = change != null && change.changedToUpIgnoreConsumed()
                                        change?.consume()
                                        menuPressPhysics.pointerUp()
                                        haloScope.launch {
                                            if (currentReduceMotion) menuHaloProgress.snapTo(0f)
                                            else menuHaloProgress.animateTo(0f, SEARCH_PRESS_LIGHT_OUT_SPRING)
                                        }
                                        val hit = change != null &&
                                            change.position.x in -hitMarginPx..(size.width + hitMarginPx) &&
                                            change.position.y in -hitMarginPx..(size.height + hitMarginPx)
                                        if (hit && isUp) {
                                            (currentOnMenuClick ?: GlassDockChromeBridge.onMenuClick)?.invoke()
                                        }
                                        break
                                    } else {
                                        change.consume()
                                        menuPressPhysics.pointerMove(
                                            change.position.x.toDouble() / d,
                                            change.position.y.toDouble() / d,
                                        )
                                        menuHaloPos = change.position
                                        menuHaloDragDist = hypot(
                                            change.position.x - menuHaloDownPos.x,
                                            change.position.y - menuHaloDownPos.y,
                                        )
                                    }
                                }
                            }
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = menuSx
                                scaleY = menuSy
                                translationX = menuDx
                                translationY = menuDy
                            }
                            .shadow(
                                elevation = (12f + 3.5f * menuLightValue).dp,
                                shape = CircleShape,
                                clip = false,
                                ambientColor = Color.Black.copy(
                                    alpha = if (isDark) 0.34f + 0.08f * menuLightValue else 0.16f + 0.05f * menuLightValue,
                                ),
                                spotColor = Color.Black.copy(
                                    alpha = if (isDark) 0.42f + 0.10f * menuLightValue else 0.22f + 0.06f * menuLightValue,
                                ),
                            ),
                    )

                    AndroidView(
                        factory = { ctx ->
                            BatterySafeLiquidGlassView(ctx).also { menuGlassRef = it }
                        },
                        update = { glassView ->
                            menuGlassRef = glassView
                            val cfg = Qwea0GlassConfigs.configKey(
                                shortSidePx = capsuleHeightPx,
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                isForeground = isForeground,
                                isDynamic = isDynamic,
                                backdropSource = backdrop?.backdropView,
                            )
                            if (glassView.appliedConfigKey != cfg) {
                                glassView.appliedConfigKey = cfg
                                Qwea0GlassConfigs.applyRegularCapsule(
                                    view = glassView,
                                    shortSidePx = capsuleHeightPx,
                                    isDark = isDark,
                                    reduceTransparency = reduceTransparency,
                                    isForeground = isForeground,
                                    isDynamic = isDynamic,
                                    backdropSource = backdrop?.backdropView,
                                )
                                glassView.invalidate()
                            }
                            glassView.scaleX = menuSx
                            glassView.scaleY = menuSy
                            glassView.translationX = menuDx
                            glassView.translationY = menuDy
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = menuSx
                                scaleY = menuSy
                                translationX = menuDx
                                translationY = menuDy
                                shape = CircleShape
                                clip = true
                            }
                            .drawBehind {
                                val p = menuHaloProgress.value.coerceIn(0f, 1f)
                                if (p > 0.001f) {
                                    menuHaloRenderer.draw(
                                        scope = this,
                                        cornerRadiusPx = size.minDimension * 0.5f,
                                        position = menuHaloPos,
                                        dragDistancePx = menuHaloDragDist,
                                        isDark = isDark,
                                        progress = p,
                                        haloOnly = false,
                                        densityPx = pxPerDp,
                                    )
                                }
                            },
                    )

                    Image(
                        imageVector = SettingsGearIcon,
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(menuIconInk),
                        modifier = Modifier
                            .size(23.dp)
                            .graphicsLayer {
                                val iconScale = (1f + 0.12f * (menuSx - 1f)).coerceIn(0.95f, 1.15f)
                                scaleX = iconScale
                                scaleY = iconScale
                                translationX = menuDx
                                translationY = menuDy
                            },
                    )
                }
            }
        }
    }
}

private fun iconForTab(tab: GlassTab): ImageVector = when (tab) {
    GlassTab.ARTISTS -> AppIcons.Artists
    GlassTab.ALBUMS -> AppIcons.Albums
    GlassTab.HOME -> AppIcons.Home
    GlassTab.SONGS -> AppIcons.Songs
    GlassTab.PLAYLISTS -> AppIcons.Playlists
    GlassTab.FAVORITES -> AppIcons.Favorite
}

@Composable
private fun TabBarCrispContent(snapshot: TabContentRenderSnapshot) {
    val tabs = snapshot.tabs
    val painters = tabs.map { rememberVectorPainter(iconForTab(it)) }
    val inactiveInk = strictIconInk(snapshot.isDark).copy(alpha = if (snapshot.isDark) 0.72f else 0.78f)
    val activeTint = if (snapshot.isDark) DARK_ACTIVE_RED_REFRACT else LIGHT_ACTIVE_RED

    Box(modifier = Modifier.fillMaxSize()) {
        // Multi-layer optical glass lens selection pill: translucent crystal body, colored inner
        // caustic glow, overhead specular reflection, and chromatic Fresnel rim.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pillWidthDp = (snapshot.pillRightDp - snapshot.pillLeftDp).coerceAtLeast(0f)
            if (snapshot.restingWeight > 0.002f && pillWidthDp > 1f && snapshot.pillHeightDp > 1f) {
                val pxPerDp = density
                val stretch = snapshot.motionStretch.coerceIn(0f, 1f)
                val leftPx = snapshot.pillLeftDp * pxPerDp
                val topPx = snapshot.pillTopDp * pxPerDp
                val widthPx = pillWidthDp * pxPerDp
                val heightPx = snapshot.pillHeightDp * pxPerDp
                val radiusPx = heightPx * 0.5f
                val corner = CornerRadius(radiusPx, radiusPx)
                val w = snapshot.restingWeight
                val insetPx = 0.6.dp.toPx()
                val innerLeft = leftPx + insetPx
                val innerTop = topPx + insetPx
                val innerW = (widthPx - insetPx * 2f).coerceAtLeast(0f)
                val innerH = (heightPx - insetPx * 2f).coerceAtLeast(0f)
                val innerR = (radiusPx - insetPx).coerceAtLeast(0f)
                val innerCorner = CornerRadius(innerR, innerR)
                val centerX = leftPx + widthPx * 0.5f

                if (snapshot.isDark) {
                    // Ambient contact shadow
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.30f * w),
                        topLeft = Offset(leftPx, topPx + 1.8.dp.toPx()),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    // Translucent smoked-crystal glass body
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.White.copy(alpha = (0.26f + 0.06f * stretch) * w),
                                0.45f to Color.White.copy(alpha = 0.09f * w),
                                1.0f to Color(0xFFFF453A).copy(alpha = (0.20f + 0.08f * stretch) * w),
                            ),
                            startY = topPx,
                            endY = topPx + heightPx,
                        ),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    // Inner colored caustic glow
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                DARK_ACTIVE_RED_REFRACT.copy(alpha = (0.26f + 0.12f * stretch) * w),
                                Color.Transparent,
                            ),
                            center = Offset(centerX, topPx + heightPx * 0.72f),
                            radius = maxOf(widthPx * 0.58f, heightPx * 0.72f),
                        ),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    // Top specular light reflection band
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.44f * w),
                                Color.Transparent,
                            ),
                            startY = innerTop,
                            endY = innerTop + innerH * 0.46f,
                        ),
                        topLeft = Offset(innerLeft + 1.dp.toPx(), innerTop),
                        size = Size((innerW - 2.dp.toPx()).coerceAtLeast(0f), innerH * 0.46f),
                        cornerRadius = innerCorner,
                    )
                    // Chromatic Fresnel rim
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (0.48f + 0.12f * stretch) * w),
                                Color.White.copy(alpha = 0.16f * w),
                                DARK_ACTIVE_RED_REFRACT.copy(alpha = (0.34f + 0.14f * stretch) * w),
                            ),
                            start = Offset(leftPx, topPx),
                            end = Offset(leftPx + widthPx, topPx + heightPx),
                        ),
                        topLeft = Offset(innerLeft, innerTop),
                        size = Size(innerW, innerH),
                        cornerRadius = innerCorner,
                        style = Stroke(width = (1.0f + 0.2f * stretch).dp.toPx()),
                    )
                } else {
                    // Two-pass ambient lens shadow for physical height above frosted dock
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.09f * w),
                        topLeft = Offset(leftPx, topPx + 2.dp.toPx()),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    drawRoundRect(
                        color = LIGHT_ACTIVE_RED.copy(alpha = (0.06f + 0.05f * stretch) * w),
                        topLeft = Offset(leftPx, topPx + 1.dp.toPx()),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    // Translucent refracted crystal body (not opaque flat white)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.White.copy(alpha = (0.66f + 0.10f * stretch) * w),
                                0.48f to Color.White.copy(alpha = 0.34f * w),
                                1.0f to LIGHT_ACTIVE_RED.copy(alpha = (0.12f + 0.07f * stretch) * w),
                            ),
                            startY = topPx,
                            endY = topPx + heightPx,
                        ),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    // Internal active-color caustic wash
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                LIGHT_ACTIVE_RED.copy(alpha = (0.15f + 0.10f * stretch) * w),
                                Color.Transparent,
                            ),
                            center = Offset(centerX, topPx + heightPx * 0.78f),
                            radius = maxOf(widthPx * 0.56f, heightPx * 0.68f),
                        ),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    // Top overhead specular light reflection
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.86f * w),
                                Color.White.copy(alpha = 0.12f * w),
                                Color.Transparent,
                            ),
                            startY = innerTop,
                            endY = innerTop + innerH * 0.45f,
                        ),
                        topLeft = Offset(innerLeft + 1.dp.toPx(), innerTop),
                        size = Size((innerW - 2.dp.toPx()).coerceAtLeast(0f), innerH * 0.45f),
                        cornerRadius = innerCorner,
                    )
                    // Subtle outer contact hairline
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.065f * w),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                        style = Stroke(width = 0.65.dp.toPx()),
                    )
                    // Chromatic inner Fresnel meniscus rim (bright white top-left -> rose-red bounce bottom-right)
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (0.92f + 0.06f * stretch) * w),
                                Color.White.copy(alpha = 0.36f * w),
                                Color(0xFFFFB4AF).copy(alpha = (0.62f + 0.20f * stretch) * w),
                            ),
                            start = Offset(leftPx, topPx),
                            end = Offset(leftPx + widthPx, topPx + heightPx),
                        ),
                        topLeft = Offset(innerLeft, innerTop),
                        size = Size(innerW, innerH),
                        cornerRadius = innerCorner,
                        style = Stroke(width = (1.05f + 0.25f * stretch).dp.toPx()),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = TAB_BAR_INSET_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { idx, tab ->
                val activeFrac = snapshot.activeFractions.getOrElse(idx) {
                    if (idx == snapshot.selectedIndex) 1f else 0f
                }.coerceIn(0f, 1f)
                val tinted = lerp(inactiveInk, activeTint, activeFrac)
                val iconScale = 1f + 0.06f * activeFrac
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Image(
                        painter = painters[idx],
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(tinted),
                        modifier = Modifier
                            .size(if (snapshot.showLabels) 21.dp else 24.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                    )
                    if (snapshot.showLabels) {
                        Spacer(modifier = Modifier.height(1.dp))
                        BasicText(
                            text = tab.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = snapshot.fontFamily,
                                color = tinted,
                                fontSize = 10.sp,
                                fontWeight = if (activeFrac > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
        }
    }
}
