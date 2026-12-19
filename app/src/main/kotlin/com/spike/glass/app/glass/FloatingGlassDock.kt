package com.spike.glass.app.glass

import android.graphics.RectF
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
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
import com.spike.glass.design.tokens.AppColorPalettes
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.GlassTab
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import io.github.neoruaa.glasmio.icons.SfSymbol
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
 * Two-clock scroll-away driver mirroring glasmio's navigation scroll behavior:
 * - Active scroll distance: 64.dp, minimum scrollable range: 96.dp (1.5x).
 * - Target spring: damping=0.8 / response=0.3s, visibilityThreshold=0.0001f.
 * - Independent hint clock (Animatable): response 0.1s tracking / 0.5s settling / 0.3s reset,
 *   driving up to 5% platter/mini-player shrinkage while actively scrolling.
 * - Scrolling down compacts the bar & mini-player; scrolling up restores them.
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

    /** Manually expand the navigation bar and mini-player back to full resting geometry. */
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

private fun dockCompactSpring(response: Float) = spring<Float>(
    dampingRatio = 0.8f,
    stiffness = ((2.0 * PI / response) * (2.0 * PI / response)).toFloat(),
    visibilityThreshold = 0.0001f,
)

private const val DOCK_CIRCLE_GAP_DP = 10f
private const val COMPACT_MINI_HEIGHT_RATIO = 0.72f
private const val COMPACT_MINI_WIDTH_RATIO = 0.76f
private const val COMPACT_MIN_HEIGHT_DP = 42f

private val DEFAULT_DOCK_TAB_ITEMS: List<GlasmioTabItem<GlassTab>> by lazy {
    listOf(
        GlasmioTabItem(
            key = GlassTab.HOME,
            label = "Home",
            symbol = SfSymbol.House,
        ),
        GlasmioTabItem(
            key = GlassTab.SONGS,
            label = "Songs",
            symbol = SfSymbol.MusicNote,
        ),
        GlasmioTabItem(
            key = GlassTab.PLAYLISTS,
            label = "Playlists",
            symbol = SfSymbol.MusicNoteList,
        ),
        GlasmioTabItem(
            key = GlassTab.FAVORITES,
            label = "Favorites",
            symbol = SfSymbol.Heart,
        ),
    )
}

/** Crisp SF-Symbols-style 8-tooth outlined settings gear icon. */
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

/**
 * Floating dock composed of:
 * 1. Dynamic Mini-Player capsule stacked above with guaranteed zero overlap.
 * 2. Real [GlasmioNavigationBar] (4 tabs, defaulting to Home/Songs/Playlists/Favorites) paired
 *    with a separate trailing Settings gear glass circle invoking [onMenuClick] (or
 *    [GlassDockChromeBridge.onMenuClick]).
 *
 * [GlasmioNavigationBar] uses its default `io.github.neoruaa.glasmio.ui.LocalGlassBackdrop.current`;
 * [compactProgress] is wired directly through as a `State<Float>` (falling back to [compactState]
 * or [DockScrollBridge.activeState]).
 */
@Composable
fun FloatingGlassDock(
    tabItems: List<GlasmioTabItem<GlassTab>> = DEFAULT_DOCK_TAB_ITEMS,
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
    compactProgress: State<Float>? = null,
) {
    require(tabItems.size == 4) { "FloatingGlassDock expects exactly 4 GlasmioTabItem entries" }

    @Suppress("UNUSED_VARIABLE")
    val ignoredShowTabLabels = showTabLabels

    val backdrop = LocalGlassBackdrop.current
    val themeEnv = LocalGlassThemeEnv.current
    val density = LocalDensity.current
    val appFont = LocalAppFontFamily.current
    val pxPerDp = density.density

    val currentOnTabSelected by rememberUpdatedState(onTabSelected)
    val currentOnOpenNowPlaying by rememberUpdatedState(onOpenNowPlaying)
    val currentOnMenuClick by rememberUpdatedState(onMenuClick)
    val resolvedTabItems = remember(tabItems) { tabItems.toList() }

    val reduceMotion = themeEnv?.reduceMotion ?: false
    val reduceTransparency = themeEnv?.reduceTransparency ?: false
    val currentReduceMotion by rememberUpdatedState(reduceMotion)
    val haloScope = rememberCoroutineScope()

    val miniHaloProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    val miniHaloRenderer = remember { CapsulePressHaloRenderer() }
    var miniHaloDownPos by remember { mutableStateOf(Offset.Zero) }
    var miniHaloPos by remember { mutableStateOf(Offset.Zero) }
    var miniHaloDragDist by remember { mutableFloatStateOf(0f) }

    val menuHaloProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    val menuHaloRenderer = remember { CapsulePressHaloRenderer() }
    var menuHaloDownPos by remember { mutableStateOf(Offset.Zero) }
    var menuHaloPos by remember { mutableStateOf(Offset.Zero) }
    var menuHaloDragDist by remember { mutableFloatStateOf(0f) }

    val fallbackAppearance = remember { GlassAppearance(initialDark = false) }
    val snap = themeEnv?.appearanceSnapshot ?: fallbackAppearance.snapshot()
    val tokens = themeEnv?.tokens ?: AppColorPalettes.tokensFor(snap.isDark)

    val miniPhysics = remember {
        MiniPlayerVisibilityPhysics(
            initialVisible = MiniPlayerVisibilityPhysics.shouldShowMiniPlayer(
                miniPlayer.hasLoadedTrack,
                miniPlayer.playbackState,
            ),
        )
    }
    val capsuleHeightDp = DesignTokens.CAPSULE_HEIGHT_DP
    val capsuleHeightPx = capsuleHeightDp * pxPerDp
    val miniPressPhysics = remember { GlassPressPhysics(360.0, capsuleHeightDp.toDouble()) }
    val menuPressPhysics = remember {
        GlassPressPhysics(capsuleHeightDp.toDouble(), capsuleHeightDp.toDouble())
    }
    miniPhysics.reduceMotion = reduceMotion
    miniPressPhysics.reduceMotion = reduceMotion
    menuPressPhysics.reduceMotion = reduceMotion

    // Resolve external compactProgress State<Float>, explicit compactState, or bridged scroll state.
    val effectiveCompactState = compactState ?: DockScrollBridge.activeState
    val fallbackCompactProgress = remember { mutableFloatStateOf(0f) }
    val rawCompactProgressState: State<Float> = compactProgress
        ?: effectiveCompactState?.compactProgress
        ?: fallbackCompactProgress

    // Clamped State<Float> wired directly to GlasmioNavigationBar (zero unnecessary recomposition).
    val navCompactProgress: State<Float> = remember(
        rawCompactProgressState,
        reduceMotion,
        compactProgress,
        effectiveCompactState,
    ) {
        derivedStateOf {
            if (reduceMotion) {
                when {
                    compactProgress != null -> if (compactProgress.value >= 0.5f) 1f else 0f
                    effectiveCompactState != null -> if (effectiveCompactState.compactTarget) 1f else 0f
                    else -> if (rawCompactProgressState.value >= 0.5f) 1f else 0f
                }
            } else {
                rawCompactProgressState.value.coerceIn(0f, 1f)
            }
        }
    }

    val compactP = navCompactProgress.value
    val rawScrollHint = effectiveCompactState?.scrollHintProgress?.value ?: 0f
    val hintP = if (reduceMotion) 0f else rawScrollHint.coerceIn(0f, 1f)
    val platterHintScale = 1f - 0.05f * hintP

    var runningTicker by remember { mutableStateOf(false) }
    var animTick by remember { mutableIntStateOf(0) }
    var miniWidthPx by remember { mutableIntStateOf(0) }
    var miniHeightPx by remember { mutableIntStateOf(0) }
    var glasmioBarHeightPx by remember { mutableIntStateOf(0) }

    val effectiveNavBarHeightDp = if (glasmioBarHeightPx > 0) {
        glasmioBarHeightPx / pxPerDp
    } else {
        capsuleHeightDp
    }
    val effectiveNavBarHeightPx = effectiveNavBarHeightDp * pxPerDp

    SideEffect {
        menuPressPhysics.setSize(effectiveNavBarHeightDp.toDouble(), effectiveNavBarHeightDp.toDouble())
    }

    var lastRetainedSong by remember { mutableStateOf(miniPlayer.song) }
    if (miniPlayer.song != null) {
        lastRetainedSong = miniPlayer.song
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
    val compactMiniHeightDp = (capsuleHeightDp * COMPACT_MINI_HEIGHT_RATIO)
        .coerceAtLeast(COMPACT_MIN_HEIGHT_DP)
    val miniCurrentHeightDp = capsuleHeightDp + (compactMiniHeightDp - capsuleHeightDp) * compactP

    LaunchedEffect(isMiniMounted, miniPhysics.extraBottomInsetDp, compactP, effectiveNavBarHeightDp) {
        val compactSavingsDp = if (isMiniMounted) {
            (capsuleHeightDp - compactMiniHeightDp) * compactP
        } else {
            0f
        }
        onBottomInsetDpChanged(
            dockBottomPadDp +
                effectiveNavBarHeightDp +
                (miniPhysics.extraBottomInsetDp - compactSavingsDp).coerceAtLeast(0f),
        )
    }

    val isCompactTransitioning by remember(rawCompactProgressState) {
        derivedStateOf {
            val v = rawCompactProgressState.value
            v > 0.002f && v < 0.998f
        }
    }
    DisposableEffect(backdrop, runningTicker, isCompactTransitioning) {
        val endMotion = if (runningTicker || isCompactTransitioning) {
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
                lastNs = ns
                val mActive = miniPhysics.tick(dt)
                val pActive = miniPressPhysics.tick(dt)
                val menuActive = menuPressPhysics.tick(dt)
                animTick++
                if (!mActive && !pActive && !menuActive) {
                    runningTicker = false
                    if (!miniPhysics.isMounted && !miniPhysics.targetVisible) {
                        lastRetainedSong = null
                    }
                }
            }
        }
    }

    var miniGlassRef by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }
    var menuGlassRef by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }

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

    @Suppress("UNUSED_VARIABLE")
    val tickVal = animTick
    @Suppress("UNUSED_VARIABLE")
    val sceneVer = backdrop?.sceneDrawTick?.intValue ?: 0

    val isDark = snap.isDark
    val isDynamic = (backdrop?.isDynamicActive ?: false) || isCompactTransitioning
    val isForeground = backdrop?.isForeground ?: true
    val dockFraction = DesignTokens.CAPSULE_WIDTH_FRACTION
    val miniWidthFraction = 1f - (1f - COMPACT_MINI_WIDTH_RATIO) * compactP

    // Column layout guarantees zero vertical overlap between Mini-Player and GlasmioNavigationBar
    // regardless of GlasmioNavigationBarStyle.surfaceHeight or compactProgress.
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = dockBottomPadDp.dp),
    ) {
        // 1. Mini-Player Capsule stacked cleanly above the tab bar row.
        val displaySong = lastRetainedSong
        if (isMiniMounted && displaySong != null) {
            val miniTyPx = miniPhysics.translationYDp.coerceAtLeast(0f) * pxPerDp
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
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier
                    .fillMaxWidth(dockFraction)
                    .height(miniCurrentHeightDp.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(miniWidthFraction)
                        .height(miniCurrentHeightDp.dp)
                        .offset { IntOffset(0, miniTyPx.roundToInt()) }
                        .onSizeChanged {
                            miniWidthPx = it.width
                            miniHeightPx = it.height
                            if (it.width > 0 && it.height > 0) {
                                miniPressPhysics.setSize(
                                    it.width.toDouble() / pxPerDp,
                                    it.height.toDouble() / pxPerDp,
                                )
                            }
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

            Spacer(modifier = Modifier.height(miniGapDp.dp))
        }

        // 2. Bottom Row: Real GlasmioNavigationBar (4 tabs) + separate trailing Settings gear circle.
        val menuSx = menuPressPhysics.scaleX * platterHintScale
        val menuSy = menuPressPhysics.scaleY * platterHintScale
        val menuDx = menuPressPhysics.driftXDp * pxPerDp
        val menuDy = menuPressPhysics.driftYDp * pxPerDp
        val menuLightValue = menuHaloProgress.value.coerceIn(0f, 1f)
        val menuIconInk = strictIconInk(isDark)

        Row(
            modifier = Modifier.fillMaxWidth(dockFraction),
            horizontalArrangement = Arrangement.spacedBy(DOCK_CIRCLE_GAP_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlasmioNavigationBar(
                items = resolvedTabItems,
                selectedKey = selectedTab,
                onSelected = { tab -> currentOnTabSelected(tab) },
                onExpand = { effectiveCompactState?.expand() },
                compactProgress = navCompactProgress,
                compactSize = effectiveNavBarHeightDp.dp,
                modifier = Modifier
                    .weight(1f)
                    .onSizeChanged { glasmioBarHeightPx = it.height },
            )

            // Separate Settings gear trailing glass circle opening the menu.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(effectiveNavBarHeightDp.dp)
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
                            shortSidePx = effectiveNavBarHeightPx,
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
                                shortSidePx = effectiveNavBarHeightPx,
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
