package com.spike.glass.app.glass
import com.spike.glass.app.ui.GradientSectionConfig
import com.spike.glass.app.ui.GradientSectionId
import com.spike.glass.app.ui.LocalGradientTuningController

import android.graphics.Color as AndroidColor
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.changedToUp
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
import androidx.compose.ui.zIndex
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

private const val OUTER_HORIZONTAL_INSET_DP = 16f
private const val EXPANDED_GAP_H_DP = 10f
private const val EXPANDED_GAP_V_DP = 12f
private const val MINIMIZED_GAP_H_DP = 8f
private const val EXPANDED_MINI_HEIGHT_DP = 56f
private const val MINIMIZED_HEIGHT_DP = 48f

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

private fun lerpF(start: Float, stop: Float, t: Float): Float = start + (stop - start) * t

@Stable
interface DockViewportMetrics {
    val rangePx: Float
    val distanceToStartPx: Float
    val atStart: Boolean
    val atEnd: Boolean
    val isScrolling: Boolean
}

/**
 * Scroll-driven compact/expand state for the morphing dock capsule.
 * Independent of any third-party library.
 */
@Stable
class DockScrollCompactState(initialCompact: Boolean = false) {
    var compactTarget by mutableStateOf(initialCompact)
        private set

    private var enabled = true
    private var viewportProvider: () -> DockViewportMetrics? = { null }
    private var minimizeDeltaPx = MINIMIZE_DELTA_DP
    private var expandDeltaPx = EXPAND_DELTA_DP
    private var minMinimizeOffsetPx = MINIMIZE_MIN_OFFSET_DP
    private var expandTopOffsetPx = EXPAND_TOP_OFFSET_DP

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
            // Expand immediately when pulling down at the very top of a list.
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

    fun bind(
        enabled: Boolean,
        densityPx: Float,
        viewportProvider: () -> DockViewportMetrics? = { null },
    ) {
        this.enabled = enabled
        this.viewportProvider = viewportProvider
        this.minimizeDeltaPx = MINIMIZE_DELTA_DP * densityPx
        this.expandDeltaPx = EXPAND_DELTA_DP * densityPx
        this.minMinimizeOffsetPx = MINIMIZE_MIN_OFFSET_DP * densityPx
        this.expandTopOffsetPx = EXPAND_TOP_OFFSET_DP * densityPx
        if (!enabled) {
            downAccumPx = 0f
            upAccumPx = 0f
        }
    }

    fun expand() {
        downAccumPx = 0f
        upAccumPx = 0f
        if (compactTarget) {
            compactTarget = false
            lastFlipNanos = System.nanoTime()
        }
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
    }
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
    val pillTopDp: Float,
    val pillWidthDp: Float,
    val pillHeightDp: Float,
    val restingWeight: Float,
    val isDark: Boolean,
    val accentColor: Color,
    val fontFamily: FontFamily,
)

private class TabBarHostViews(
    val rootGlass: BatterySafeLiquidGlassView,
    val contentView: ComposeView,
    val dropletGlass: BatterySafeLiquidGlassView,
)

private class MorphGeomTracker(
    var lastMiniW: Float = -1f,
    var lastMiniH: Float = -1f,
    var lastMiniTop: Float = -1f,
    var lastGearSize: Float = -1f,
)

/**
 * Floating 4-tab capsule + settings gear circle beside bar + morphing Mini-Player capsule,
 * powered strictly by STABLE e2b422e QWEA0 `REGULAR` glass (`GlassMaterial.REGULAR`, exact §3 optics),
 * `droplet` selection lens (`§6.3`), [CapsulePressHaloRenderer] press light,
 * [TabBarPhysics], [MiniPlayerVisibilityPhysics], and [GlassPressPhysics].
 *
 * Gradient bubble tuning:
 * - Coverless mini-player capsule gradient reads `LocalGradientTuningController.current?.configOf(NP_CAPSULE)`.
 *   OFF = not composed/drawn; ON = drawn with live blur/pixel/speed/intensity/softness.
 * - Tab-bar capsule halo gradient (and dock press halos) read `LocalGradientTuningController.current?.configOf(NP_CAPSULE)`.
 *   OFF = not drawn; ON = drawn with live blur/speed/intensity/softness.
 * - No Ambient FX sections are rendered.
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
    // Staged NP preload: mirror of miniPhysics.isSettled, reported from the existing
    // AndroidView update below (no new ticker) so the prep driver can defer parked-sheet
    // composition/capture until the capsule appear has settled.
    onMiniSettledChanged: (Boolean) -> Unit = {},
) {
    val backdrop = LocalGlassBackdrop.current
    val themeEnv = LocalGlassThemeEnv.current
    val gradientTuning = LocalGradientTuningController.current
    val density = LocalDensity.current
    val appFont = LocalAppFontFamily.current

    val npCapsuleCfg = gradientTuning?.configOf(GradientSectionId.NP_CAPSULE)
    val tabBarHaloCfg = gradientTuning?.configOf(GradientSectionId.TAB_BAR_HALO)

    val npCapsuleGradientEnabled = npCapsuleCfg?.enabled ?: true
    val tabBarHaloEnabled = tabBarHaloCfg?.enabled ?: true
    val tabBarHaloBlurDp = (tabBarHaloCfg?.blurAmount ?: 0f).coerceAtLeast(0f)
    val tabBarHaloSoftness = (tabBarHaloCfg?.softness ?: 0.5f).coerceIn(0f, 1f)
    val tabBarHaloIntensity = (tabBarHaloCfg?.intensity ?: 1f).coerceAtLeast(0f)
    val tabBarHaloSpeed = (tabBarHaloCfg?.speed ?: 1f).coerceAtLeast(0f)
    val currentTabBarHaloEnabled by rememberUpdatedState(tabBarHaloEnabled)
    val currentTabBarHaloSpeed by rememberUpdatedState(tabBarHaloSpeed)

    val tabBarHaloEffectiveBlurPx = with(density) {
        (tabBarHaloBlurDp + (tabBarHaloSoftness - 0.5f).coerceAtLeast(0f) * 12f).dp.toPx()
    }
    val tabBarHaloBlurEffect = remember(tabBarHaloEffectiveBlurPx) {
        if (tabBarHaloEffectiveBlurPx > 0.5f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AndroidRenderEffect
                .createBlurEffect(
                    tabBarHaloEffectiveBlurPx,
                    tabBarHaloEffectiveBlurPx,
                    Shader.TileMode.CLAMP,
                )
                .asComposeRenderEffect()
        } else {
            null
        }
    }
    val tabBarHaloAlpha = tabBarHaloIntensity.coerceIn(0f, 1f)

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

    val gearHaloProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    val gearHaloRenderer = remember { CapsulePressHaloRenderer() }
    var gearHaloDownPos by remember { mutableStateOf(Offset.Zero) }
    var gearHaloPos by remember { mutableStateOf(Offset.Zero) }
    var gearHaloDragDist by remember { mutableFloatStateOf(0f) }

    val compactHaloProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    val compactHaloRenderer = remember { CapsulePressHaloRenderer() }
    var compactHaloDownPos by remember { mutableStateOf(Offset.Zero) }
    var compactHaloPos by remember { mutableStateOf(Offset.Zero) }
    var compactHaloDragDist by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(tabBarHaloEnabled) {
        if (!tabBarHaloEnabled) {
            miniHaloProgress.snapTo(0f)
            tabHaloProgress.snapTo(0f)
            gearHaloProgress.snapTo(0f)
            compactHaloProgress.snapTo(0f)
        }
    }

    val haloInSpec = remember(tabBarHaloSpeed) {
        if (abs(tabBarHaloSpeed - 1f) < 0.02f) {
            CAPSULE_HALO_IN_SPRING
        } else {
            val s = tabBarHaloSpeed.coerceIn(0.15f, 4f)
            spring(dampingRatio = 0.85f, stiffness = 900f * s * s, visibilityThreshold = 0.001f)
        }
    }
    val haloOutSpec = remember(tabBarHaloSpeed) {
        if (abs(tabBarHaloSpeed - 1f) < 0.02f) {
            CAPSULE_HALO_OUT_SPRING
        } else {
            val s = tabBarHaloSpeed.coerceIn(0.15f, 4f)
            spring(dampingRatio = 0.90f, stiffness = 360f * s * s, visibilityThreshold = 0.001f)
        }
    }

    val fallbackAppearance = remember { GlassAppearance(initialDark = false) }
    val snap = themeEnv?.appearanceSnapshot ?: fallbackAppearance.snapshot()
    val tokens = themeEnv?.tokens ?: AppColorPalettes.tokensFor(snap.isDark)

    val tabPhysics = remember {
        TabBarPhysics(
            count = tabs.size,
            initialSelectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0),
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
    val miniPressPhysics = remember { GlassPressPhysics(320.0, EXPANDED_MINI_HEIGHT_DP.toDouble()) }
    val gearPressPhysics = remember {
        GlassPressPhysics(
            DesignTokens.CAPSULE_HEIGHT_DP.toDouble(),
            DesignTokens.CAPSULE_HEIGHT_DP.toDouble(),
        )
    }
    val compactPressPhysics = remember {
        GlassPressPhysics(
            MINIMIZED_HEIGHT_DP.toDouble(),
            MINIMIZED_HEIGHT_DP.toDouble(),
        )
    }

    tabPhysics.reduceMotion = reduceMotion
    miniPhysics.reduceMotion = reduceMotion
    miniPressPhysics.reduceMotion = reduceMotion
    gearPressPhysics.reduceMotion = reduceMotion
    compactPressPhysics.reduceMotion = reduceMotion

    var runningTicker by remember { mutableStateOf(false) }
    var animTick by remember { mutableIntStateOf(0) }
    var clockSec by remember { mutableStateOf(0.0) }
    var barWidthPx by remember { mutableIntStateOf(0) }

    var lastRetainedSong by remember { mutableStateOf(miniPlayer.song) }
    if (miniPlayer.song != null) {
        lastRetainedSong = miniPlayer.song
    }

    val targetIdx = tabs.indexOf(selectedTab).coerceAtLeast(0)
    if (tabPhysics.selectedIndex != targetIdx && !tabPhysics.isPressed) {
        tabPhysics.select(targetIdx)
        runningTicker = true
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
            compactHaloProgress.snapTo(0f)
            compactHaloDragDist = 0f
            compactState?.expand()
        }
    }

    val compactTarget = isMiniMounted && (compactState?.compactTarget == true)
    val rawMorphProgress by animateFloatAsState(
        targetValue = if (compactTarget) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else NAV_COMPACT_SPRING,
        label = "DockCapsuleMorph",
    )
    val morphProgress = rawMorphProgress.coerceIn(0f, 1f)

    // Smooth overlapping curves (taken from LATEST dock).
    val shrinkP = (morphProgress / 0.65f).coerceIn(0f, 1f)
    val dropP = ((morphProgress - 0.12f) / 0.88f).coerceIn(0f, 1f)

    val navBarAlpha = (1f - morphProgress * 2.4f).coerceIn(0f, 1f)
    val navBarScale = lerpF(1f, 0.72f, (morphProgress / 0.5f).coerceIn(0f, 1f))
    val compactCircleAlpha = ((morphProgress - 0.08f) / 0.34f).coerceIn(0f, 1f)
    val compactCircleScale = lerpF(0.86f, 1f, compactCircleAlpha)
    val navBarMounted = !isMiniMounted || navBarAlpha > 0.005f
    val navBarInteractive = !isMiniMounted || morphProgress < 0.30f
    val compactCircleInteractive = isMiniMounted && morphProgress >= 0.30f

    val dockBottomPadDp = DesignTokens.BOTTOM_OFFSET_DP
    val barExpandedHeightDp = DesignTokens.CAPSULE_HEIGHT_DP
    val totalHeightDp = if (isMiniMounted) {
        EXPANDED_MINI_HEIGHT_DP + EXPANDED_GAP_V_DP + barExpandedHeightDp
    } else {
        barExpandedHeightDp
    }

    LaunchedEffect(isMiniMounted, barExpandedHeightDp, dockBottomPadDp) {
        val dockHeightDp = if (isMiniMounted) {
            EXPANDED_MINI_HEIGHT_DP + EXPANDED_GAP_V_DP + barExpandedHeightDp
        } else {
            barExpandedHeightDp
        }
        onBottomInsetDpChanged(dockBottomPadDp + dockHeightDp)
    }

    val isMorphAnimating = morphProgress > 0.001f && morphProgress < 0.999f
    val isAnyMotion = runningTicker || isMorphAnimating
    DisposableEffect(backdrop, isAnyMotion) {
        val endMotion = if (isAnyMotion) backdrop?.beginAnimationMotion() else null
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
                val gActive = gearPressPhysics.tick(dt)
                val cActive = compactPressPhysics.tick(dt)
                animTick++
                if (!tActive && !mActive && !pActive && !gActive && !cActive) {
                    runningTicker = false
                    if (!miniPhysics.isMounted && !miniPhysics.targetVisible) {
                        lastRetainedSong = null
                    }
                }
            }
        }
    }

    var tabHostViews by remember { mutableStateOf<TabBarHostViews?>(null) }
    var miniGlassRef by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }
    // Phase 9-fix(capsule): settle-edge latch for the mini lens's final-position reporting.
    var miniWasAppearing by remember { mutableStateOf(false) }
    var gearGlassRef by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }
    var compactGlassRef by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }
    val morphGeomTracker = remember { MorphGeomTracker() }
    // [0..3] = last captured (scaleX, scaleY, tx, ty), [4] = 1f once visual-rest capture fired.
    val glassMorphCaptureState = remember { FloatArray(5) { Float.NaN } }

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

    DisposableEffect(backdrop, gearGlassRef) {
        val glass = gearGlassRef
        if (backdrop != null && glass != null) {
            backdrop.registerGlassView(glass)
        }
        onDispose {
            if (backdrop != null && glass != null) {
                backdrop.unregisterGlassView(glass)
            }
        }
    }

    DisposableEffect(backdrop, compactGlassRef, isMiniMounted) {
        val glass = compactGlassRef
        if (backdrop != null && glass != null && isMiniMounted) {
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

    val pxPerDp = density.density
    val expandedBarHeightPx = barExpandedHeightDp * pxPerDp
    val expandedMiniHeightPx = EXPANDED_MINI_HEIGHT_DP * pxPerDp
    val minimizedHeightPx = MINIMIZED_HEIGHT_DP * pxPerDp

    val tabContentState: MutableState<TabContentRenderSnapshot> = remember {
        mutableStateOf(
            TabContentRenderSnapshot(
                tabs = tabs,
                selectedIndex = tabPhysics.selectedIndex,
                showLabels = showTabLabels,
                pillLeftDp = 0f,
                pillTopDp = 0f,
                pillWidthDp = 0f,
                pillHeightDp = 0f,
                restingWeight = 1f,
                isDark = snap.isDark,
                accentColor = accentColor,
                fontFamily = appFont,
            ),
        )
    }

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = OUTER_HORIZONTAL_INSET_DP.dp)
            .padding(bottom = dockBottomPadDp.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeightDp.dp),
        ) {
            val dockWidthDp = maxWidth.value
            val expandedBarWidthDp = (dockWidthDp - barExpandedHeightDp - EXPANDED_GAP_H_DP)
                .coerceAtLeast(160f)

            val gearSizeDp = lerpF(barExpandedHeightDp, MINIMIZED_HEIGHT_DP, dropP)
            val gearLeftDp = dockWidthDp - gearSizeDp
            val gearTopDp = totalHeightDp - gearSizeDp

            val compactMiniLeftDp = MINIMIZED_HEIGHT_DP + MINIMIZED_GAP_H_DP
            val compactMiniWidthDp = (dockWidthDp - 2f * (MINIMIZED_HEIGHT_DP + MINIMIZED_GAP_H_DP))
                .coerceAtLeast(120f)
            val miniLeftDp = lerpF(0f, compactMiniLeftDp, shrinkP)
            val miniWidthDp = lerpF(dockWidthDp, compactMiniWidthDp, shrinkP)
            val miniHeightDp = lerpF(EXPANDED_MINI_HEIGHT_DP, MINIMIZED_HEIGHT_DP, shrinkP)
            val miniTopDp = lerpF(0f, totalHeightDp - MINIMIZED_HEIGHT_DP, dropP)

            tabPhysics.layout(expandedBarWidthDp.toDouble(), barExpandedHeightDp.toDouble(), tabs.size)
            miniPressPhysics.setSize(miniWidthDp.toDouble(), miniHeightDp.toDouble())
            gearPressPhysics.setSize(gearSizeDp.toDouble(), gearSizeDp.toDouble())
            compactPressPhysics.setSize(MINIMIZED_HEIGHT_DP.toDouble(), MINIMIZED_HEIGHT_DP.toDouble())

            @Suppress("UNUSED_VARIABLE")
            val tickVal = animTick
            @Suppress("UNUSED_VARIABLE")
            val sceneVer = backdrop?.sceneDrawTick?.intValue ?: 0

            val pillRectDp = tabPhysics.pillRectDp
            val lensRectDp = tabPhysics.lensRectDp
            val lift = tabPhysics.liftProgress
            val restingWeight = (1f - lift).coerceIn(0f, 1f)
            val isDark = snap.isDark
            val isDynamic = backdrop?.isDynamicActive ?: false
            val isForeground = backdrop?.isForeground ?: true
            val strictInk = strictIconInk(isDark)

            // Endpoint-snapped config short-sides prevent shader/config thrashing during morph (§24).
            val miniConfigShortSidePx = if (morphProgress > 0.5f) minimizedHeightPx else expandedMiniHeightPx
            val gearConfigShortSidePx = if (morphProgress > 0.5f) minimizedHeightPx else expandedBarHeightPx

            tabContentState.value = TabContentRenderSnapshot(
                tabs = tabs,
                selectedIndex = tabPhysics.selectedIndex,
                showLabels = showTabLabels,
                pillLeftDp = pillRectDp.left,
                pillTopDp = pillRectDp.top,
                pillWidthDp = pillRectDp.width,
                pillHeightDp = pillRectDp.height,
                restingWeight = restingWeight,
                isDark = isDark,
                accentColor = accentColor,
                fontFamily = appFont,
            )

            // 1. Mini-Player Capsule (morphs smoothly between full top capsule and compact center capsule)
            val displaySong = lastRetainedSong
            if (isMiniMounted && displaySong != null) {
                val miniTyPx = miniPhysics.translationYDp * pxPerDp
                val miniScale = miniPhysics.scale
                val miniAlpha = miniPhysics.alpha
                val pressSx = miniPressPhysics.scaleX
                val pressSy = miniPressPhysics.scaleY
                val pressDx = miniPressPhysics.driftXDp * pxPerDp
                val pressDy = miniPressPhysics.driftYDp * pxPerDp
                val totalSx = miniScale * pressSx
                val totalSy = miniScale * pressSy

                val geomChanged = abs(morphGeomTracker.lastMiniW - miniWidthDp) > 0.05f ||
                    abs(morphGeomTracker.lastMiniH - miniHeightDp) > 0.05f ||
                    abs(morphGeomTracker.lastMiniTop - miniTopDp) > 0.05f
                if (geomChanged) {
                    morphGeomTracker.lastMiniW = miniWidthDp
                    morphGeomTracker.lastMiniH = miniHeightDp
                    morphGeomTracker.lastMiniTop = miniTopDp
                }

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

                val coverSizeDp = lerpF(DesignTokens.MINI_COVER_DIAMETER_DP, 36f, shrinkP)
                val startPadDp = lerpF(5f, 5f, shrinkP)
                val endPadDp = lerpF(6f, 4f, shrinkP)
                val titleGapDp = lerpF(10f, 7f, shrinkP)
                val titleSizeSp = lerpF(14f, 13f, shrinkP)
                val artistSizeSp = lerpF(12f, 11f, shrinkP)
                val showCompactNext = compactMiniWidthDp >= 235f
                val nextButtonFactor = if (showCompactNext) 1f else (1f - shrinkP * 1.45f).coerceIn(0f, 1f)
                val playTargetSizeDp = lerpF(DesignTokens.MIN_TOUCH_TARGET_DP, 38f, shrinkP)

                Box(
                    modifier = Modifier
                        .zIndex(1f)
                        .align(Alignment.TopStart)
                        .offset {
                            IntOffset(
                                (miniLeftDp * pxPerDp).roundToInt(),
                                ((miniTopDp * pxPerDp) + miniTyPx).roundToInt(),
                            )
                        }
                        .width(miniWidthDp.dp)
                        .height(miniHeightDp.dp)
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
                                if (currentTabBarHaloEnabled) {
                                    haloScope.launch {
                                        if (currentReduceMotion || currentTabBarHaloSpeed <= 0.001f) {
                                            miniHaloProgress.snapTo(1f)
                                        } else {
                                            miniHaloProgress.animateTo(1f, haloInSpec)
                                        }
                                    }
                                }
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        miniPressPhysics.pointerUp()
                                        if (currentTabBarHaloEnabled) {
                                            haloScope.launch {
                                                if (currentReduceMotion || currentTabBarHaloSpeed <= 0.001f) {
                                                    miniHaloProgress.snapTo(0f)
                                                } else {
                                                    miniHaloProgress.animateTo(0f, haloOutSpec)
                                                }
                                            }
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
                                scaleX = totalSx
                                scaleY = totalSy
                                translationX = pressDx
                                translationY = pressDy
                                alpha = miniAlpha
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
                            BatterySafeLiquidGlassView(ctx).also {
                                it.lensTraceGroup = "dock"
                                it.emitMiniCapTrace = true
                                miniGlassRef = it
                            }
                        },
                        update = { glassView ->
                            miniGlassRef = glassView
                            onMiniSettledChanged(miniPhysics.isSettled)
                            // Phase 9-fix(capsule): while appearing, the lens reports its
                            // FINAL position during onDraw (pivot+press+entrance compensation
                            // in Qwea0GlassHost) so the first capture samples the settled
                            // rect. appearActive is EXPLICIT (never value-derived: ty crosses
                            // zero in overshoot and compensation must stay on, incl. fade-out
                            // while unsettled). Set BEFORE any invalidate below; settle edge
                            // clears it + exactly one sync invalidate (same-frame invalidates
                            // coalesce into one draw; cfg/geom paths below unchanged).
                            if (!miniPhysics.isSettled) {
                                miniWasAppearing = true
                                glassView.appearActive = true
                                glassView.appearTyPx = miniTyPx
                            } else if (miniWasAppearing) {
                                miniWasAppearing = false
                                glassView.appearActive = false
                                glassView.appearTyPx = 0f
                                glassView.invalidate()
                            } else {
                                glassView.appearActive = false
                                glassView.appearTyPx = 0f
                            }
                            val cfg = Qwea0GlassConfigs.configKey(
                                shortSidePx = miniConfigShortSidePx,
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
                                    shortSidePx = miniConfigShortSidePx,
                                    isDark = isDark,
                                    reduceTransparency = reduceTransparency,
                                    isForeground = isForeground,
                                    isDynamic = isDynamic,
                                    backdropSource = backdrop?.backdropView,
                                )
                                glassView.invalidate()
                            } else if (geomChanged) {
                                glassView.invalidate()
                            }
                            glassView.scaleX = totalSx
                            glassView.scaleY = totalSy
                            glassView.translationX = pressDx
                            glassView.translationY = pressDy
                            glassView.alpha = miniAlpha
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    if (tabBarHaloEnabled && tabBarHaloAlpha > 0.001f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = totalSx
                                    scaleY = totalSy
                                    translationX = pressDx
                                    translationY = pressDy
                                    alpha = miniAlpha * tabBarHaloAlpha
                                    renderEffect = tabBarHaloBlurEffect
                                    shape = CircleShape
                                    clip = true
                                }
                                .drawBehind {
                                    val p = (miniHaloProgress.value * tabBarHaloIntensity).coerceIn(0f, 1f)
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
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = totalSx
                                scaleY = totalSy
                                translationX = pressDx
                                translationY = pressDy
                                alpha = miniAlpha
                            }
                            .padding(start = startPadDp.dp, end = endPadDp.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(coverSizeDp.dp)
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
                            } else if (npCapsuleGradientEnabled) {
                                AnimatedHaloSurface(
                                    phase = miniPlayer.haloPhase,
                                    brightness = miniPlayer.haloBrightness,
                                    bassLift = miniPlayer.haloBassLift,
                                    reduceMotion = reduceMotion,
                                    maxBufferPx = 128,
                                    section = GradientSectionId.NP_CAPSULE,
                                    configOverride = npCapsuleCfg,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(titleGapDp.dp))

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
                            if (artistText.isNotEmpty()) {
                                BasicText(
                                    text = artistText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(
                                        fontFamily = appFont,
                                        color = textSecondary,
                                        fontSize = artistSizeSp.sp,
                                        fontWeight = FontWeight.Normal,
                                    ),
                                )
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(playTargetSizeDp.dp)
                                .clip(CircleShape)
                                .semantics {
                                    role = Role.Button
                                    contentDescription = if (miniPlayer.isPlaying) "Pause" else "Play"
                                }
                                .clickable(onClick = onTogglePlayPause),
                        ) {
                            Canvas(modifier = Modifier.size(lerpF(36f, 32f, shrinkP).dp)) {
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
                                modifier = Modifier.size(lerpF(18f, 16f, shrinkP).dp),
                            )
                        }

                        if (nextButtonFactor > 0.02f) {
                            val nextWidthDp = DesignTokens.MIN_TOUCH_TARGET_DP * nextButtonFactor
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .width(nextWidthDp.dp)
                                    .height(DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                                    .graphicsLayer { alpha = nextButtonFactor }
                                    .clip(CircleShape)
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Next track"
                                    }
                                    .clickable(enabled = nextButtonFactor > 0.35f, onClick = onNextTrack),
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

            // 2. Expanded 4-Tab QWEA0 REGULAR Capsule + CLEAR Drag Droplet (sits beside settings gear circle)
            val platterSx = tabPhysics.platterScaleX.toFloat() * navBarScale
            val platterSy = tabPhysics.platterScaleY.toFloat() * navBarScale
            val platterDx = (tabPhysics.platterDriftX * pxPerDp).toFloat()
            val platterDy = (tabPhysics.platterDriftY * pxPerDp).toFloat()

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .width(expandedBarWidthDp.dp)
                    .height(barExpandedHeightDp.dp)
                    .onSizeChanged { barWidthPx = it.width }
                    .graphicsLayer { alpha = navBarAlpha },
            ) {
                if (navBarMounted) {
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
                }

                // Keep glass host mounted across compact/expand morphs so backdrop registration,
                // glass config, and contentCompose stay warm (eliminates tap-expand remount glitch).
                AndroidView(
                    factory = { ctx ->
                        val initialVis = if (navBarAlpha > 0.005f) View.VISIBLE else View.INVISIBLE
                        val rootGlass = BatterySafeLiquidGlassView(ctx).apply {
                            lensTraceGroup = "dock"
                            isClickable = false
                            isLongClickable = false
                            isFocusable = false
                            isFocusableInTouchMode = false
                            isEnabled = navBarInteractive
                            visibility = initialVis
                        }
                        val contentCompose = ComposeView(ctx).apply {
                            isClickable = false
                            isLongClickable = false
                            isFocusable = false
                            isFocusableInTouchMode = false
                            isEnabled = navBarInteractive
                            visibility = initialVis
                            setBackgroundColor(AndroidColor.TRANSPARENT)
                            setContent {
                                TabBarCrispContent(tabContentState.value)
                            }
                        }
                        val droplet = BatterySafeLiquidGlassView(ctx).apply {
                            lensTraceGroup = "dock"
                            isClickable = false
                            isLongClickable = false
                            isFocusable = false
                            isFocusableInTouchMode = false
                            isEnabled = navBarInteractive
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
                        val targetVis = if (navBarAlpha > 0.005f) View.VISIBLE else View.INVISIBLE
                        val wasHidden = rootGlass.visibility != View.VISIBLE
                        val targetA11y = if (navBarInteractive) {
                            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                        } else {
                            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                        }
                        if (rootGlass.importantForAccessibility != targetA11y) {
                            rootGlass.importantForAccessibility = targetA11y
                        }
                        if (hosts.contentView.importantForAccessibility != targetA11y) {
                            hosts.contentView.importantForAccessibility = targetA11y
                        }
                        if (rootGlass.isEnabled != navBarInteractive) {
                            rootGlass.isEnabled = navBarInteractive
                        }
                        if (hosts.contentView.isEnabled != navBarInteractive) {
                            hosts.contentView.isEnabled = navBarInteractive
                        }
                        if (hosts.dropletGlass.isEnabled != navBarInteractive) {
                            hosts.dropletGlass.isEnabled = navBarInteractive
                        }
                        val cfg = Qwea0GlassConfigs.configKey(
                            shortSidePx = expandedBarHeightPx,
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            isForeground = isForeground,
                            isDynamic = isDynamic,
                            backdropSource = backdrop?.backdropView,
                        )
                        val configChanged = rootGlass.appliedConfigKey != cfg
                        if (configChanged) {
                            rootGlass.appliedConfigKey = cfg
                            Qwea0GlassConfigs.applyRegularCapsule(
                                view = rootGlass,
                                shortSidePx = expandedBarHeightPx,
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                isForeground = isForeground,
                                isDynamic = isDynamic,
                                backdropSource = backdrop?.backdropView,
                            )
                        }
                        // Apply morph transforms before revealing or invalidating so first visible frame matches spring geometry.
                        rootGlass.scaleX = platterSx
                        rootGlass.scaleY = platterSy
                        rootGlass.translationX = platterDx
                        rootGlass.translationY = platterDy
                        if (hosts.contentView.visibility != targetVis) {
                            hosts.contentView.visibility = targetVis
                        }
                        if (rootGlass.visibility != targetVis) {
                            rootGlass.visibility = targetVis
                        }
                        val becameVisible = wasHidden && targetVis == View.VISIBLE
                        if (targetVis != View.VISIBLE) {
                            glassMorphCaptureState[0] = Float.NaN
                            glassMorphCaptureState[4] = 0f
                        } else if (becameVisible) {
                            if (backdrop != null) {
                                backdrop.requestRevealRefresh(rootGlass)
                            } else {
                                rootGlass.invalidate()
                            }
                            hosts.contentView.invalidate()
                            miniGlassRef?.invalidate()
                            glassMorphCaptureState[0] = platterSx
                            glassMorphCaptureState[1] = platterSy
                            glassMorphCaptureState[2] = platterDx
                            glassMorphCaptureState[3] = platterDy
                            glassMorphCaptureState[4] = 0f
                        } else if (configChanged) {
                            rootGlass.invalidate()
                            glassMorphCaptureState[0] = platterSx
                            glassMorphCaptureState[1] = platterSy
                            glassMorphCaptureState[2] = platterDx
                            glassMorphCaptureState[3] = platterDy
                            glassMorphCaptureState[4] = 0f
                        } else if (isMorphAnimating) {
                            val geomMoved = glassMorphCaptureState[0].isNaN() ||
                                kotlin.math.abs(platterSx - glassMorphCaptureState[0]) > 0.004f ||
                                kotlin.math.abs(platterSy - glassMorphCaptureState[1]) > 0.004f ||
                                kotlin.math.abs(platterDx - glassMorphCaptureState[2]) > 0.5f ||
                                kotlin.math.abs(platterDy - glassMorphCaptureState[3]) > 0.5f
                            val atVisualRest = kotlin.math.abs(platterSx - 1f) <= 0.004f &&
                                kotlin.math.abs(platterSy - 1f) <= 0.004f &&
                                kotlin.math.abs(platterDx) <= 0.5f &&
                                kotlin.math.abs(platterDy) <= 0.5f
                            val needsSettledCapture = atVisualRest && glassMorphCaptureState[4] < 0.5f
                            if (geomMoved || needsSettledCapture) {
                                rootGlass.invalidate()
                                glassMorphCaptureState[0] = platterSx
                                glassMorphCaptureState[1] = platterSy
                                glassMorphCaptureState[2] = platterDx
                                glassMorphCaptureState[3] = platterDy
                                if (atVisualRest) {
                                    glassMorphCaptureState[4] = 1f
                                }
                            }
                        }

                        val droplet = hosts.dropletGlass
                        if (lift > 0.001f && barWidthPx > 0 && navBarAlpha > 0.005f) {
                            val wPx = (lensRectDp.width * pxPerDp).roundToInt().coerceAtLeast(2)
                            val hPx = (lensRectDp.height * pxPerDp).roundToInt().coerceAtLeast(2)
                            val lp = droplet.layoutParams as FrameLayout.LayoutParams
                            if (lp.width != wPx || lp.height != hPx) {
                                lp.width = wPx
                                lp.height = hPx
                                droplet.layoutParams = lp
                            }
                            Qwea0GlassConfigs.applySelectionLens(
                                view = droplet,
                                shortSidePx = hPx.toFloat(),
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                isForeground = isForeground,
                                backdropSource = hosts.rootGlass,
                            )
                            droplet.visibility = View.VISIBLE
                            droplet.translationX = lensRectDp.left * pxPerDp
                            droplet.translationY = lensRectDp.top * pxPerDp
                            droplet.alpha = (lift * 4f).coerceIn(0f, 1f)
                            hosts.contentView.invalidate()
                            droplet.invalidate()
                        } else if (droplet.visibility != View.GONE) {
                            droplet.visibility = View.GONE
                        }
                    },
                    onRelease = { view ->
                        if (tabHostViews?.rootGlass === view) {
                            tabHostViews = null
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // Purely visual subtle halo overlay kept outside rootGlass so droplet capture never self-samples it
                if (navBarMounted && tabBarHaloEnabled && tabBarHaloAlpha > 0.001f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = platterSx
                                scaleY = platterSy
                                translationX = platterDx
                                translationY = platterDy
                                alpha = tabBarHaloAlpha
                                renderEffect = tabBarHaloBlurEffect
                                shape = CircleShape
                                clip = true
                            }
                            .drawBehind {
                                val p = (tabHaloProgress.value * tabBarHaloIntensity).coerceIn(0f, 1f)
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
                }

                if (navBarInteractive) {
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
                                    if (currentTabBarHaloEnabled) {
                                        haloScope.launch {
                                            if (currentReduceMotion || currentTabBarHaloSpeed <= 0.001f) {
                                                tabHaloProgress.snapTo(1f)
                                            } else {
                                                tabHaloProgress.animateTo(1f, haloInSpec)
                                            }
                                        }
                                    }
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) {
                                            val chosenIdx = tabPhysics.pointerUp(clockSec)
                                            val chosenTab = tabs[chosenIdx]
                                            if (currentTabBarHaloEnabled) {
                                                haloScope.launch {
                                                    if (currentReduceMotion || currentTabBarHaloSpeed <= 0.001f) {
                                                        tabHaloProgress.snapTo(0f)
                                                    } else {
                                                        tabHaloProgress.animateTo(0f, haloOutSpec)
                                                    }
                                                }
                                            }
                                            currentOnTabSelected(chosenTab)
                                            break
                                        } else {
                                            tabPhysics.pointerMove(
                                                change.position.x.toDouble() / d,
                                                change.position.y.toDouble() / d,
                                                clockSec,
                                            )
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
                                        selected = tabPhysics.selectedIndex == idx
                                        contentDescription = tab.label
                                        onClick(label = tab.label) {
                                            tabPhysics.select(idx)
                                            runningTicker = true
                                            currentOnTabSelected(tab)
                                            true
                                        }
                                    },
                            )
                        }
                    }
                }
            }

            // 3. Compact Left Active-Tab Circle (fades in when dock morphs down on scroll; tap expands)
            if (isMiniMounted) {
                val compactSx = compactPressPhysics.scaleX * compactCircleScale
                val compactSy = compactPressPhysics.scaleY * compactCircleScale
                val compactDx = compactPressPhysics.driftXDp * pxPerDp
                val compactDy = compactPressPhysics.driftYDp * pxPerDp
                val activeTab = tabs[tabPhysics.selectedIndex.coerceIn(0, tabs.lastIndex)]
                val activePainter = rememberVectorPainter(iconForTab(activeTab))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .zIndex(2f)
                        .align(Alignment.BottomStart)
                        .size(MINIMIZED_HEIGHT_DP.dp)
                        .graphicsLayer { alpha = compactCircleAlpha }
                        .then(
                            if (compactCircleInteractive) {
                                Modifier
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Expand navigation bar"
                                    }
                                    .pointerInput(Unit) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = true)
                                            val d = density.density
                                            compactPressPhysics.pointerDown(
                                                down.position.x.toDouble() / d,
                                                down.position.y.toDouble() / d,
                                            )
                                            runningTicker = true
                                            compactHaloDownPos = down.position
                                            compactHaloPos = down.position
                                            compactHaloDragDist = 0f
                                            if (currentTabBarHaloEnabled) {
                                                haloScope.launch {
                                                    if (currentReduceMotion || currentTabBarHaloSpeed <= 0.001f) {
                                                        compactHaloProgress.snapTo(1f)
                                                    } else {
                                                        compactHaloProgress.animateTo(1f, haloInSpec)
                                                    }
                                                }
                                            }
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id }
                                                if (change == null || !change.pressed) {
                                                    compactPressPhysics.pointerUp()
                                                    if (currentTabBarHaloEnabled) {
                                                        haloScope.launch {
                                                            if (currentReduceMotion || currentTabBarHaloSpeed <= 0.001f) {
                                                                compactHaloProgress.snapTo(0f)
                                                            } else {
                                                                compactHaloProgress.animateTo(0f, haloOutSpec)
                                                            }
                                                        }
                                                    }
                                                    val hit = change != null &&
                                                        change.position.x in -12f..(size.width + 12f) &&
                                                        change.position.y in -12f..(size.height + 12f)
                                                    if (hit && change.changedToUp()) {
                                                        compactState?.expand()
                                                    }
                                                    break
                                                } else {
                                                    compactPressPhysics.pointerMove(
                                                        change.position.x.toDouble() / d,
                                                        change.position.y.toDouble() / d,
                                                    )
                                                    compactHaloPos = change.position
                                                    compactHaloDragDist = hypot(
                                                        change.position.x - compactHaloDownPos.x,
                                                        change.position.y - compactHaloDownPos.y,
                                                    )
                                                }
                                            }
                                        }
                                    }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = compactSx
                                scaleY = compactSy
                                translationX = compactDx
                                translationY = compactDy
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
                            BatterySafeLiquidGlassView(ctx).also { it.lensTraceGroup = "dock"; compactGlassRef = it }
                        },
                        update = { glassView ->
                            compactGlassRef = glassView
                            val targetVis = if (compactCircleAlpha > 0.005f) View.VISIBLE else View.INVISIBLE
                            if (glassView.visibility != targetVis) {
                                glassView.visibility = targetVis
                            }
                            val cfg = Qwea0GlassConfigs.configKey(
                                shortSidePx = minimizedHeightPx,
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
                                    shortSidePx = minimizedHeightPx,
                                    isDark = isDark,
                                    reduceTransparency = reduceTransparency,
                                    isForeground = isForeground,
                                    isDynamic = isDynamic,
                                    backdropSource = backdrop?.backdropView,
                                )
                                glassView.invalidate()
                            } else if (compactCircleAlpha > 0.005f && isMorphAnimating) {
                                glassView.invalidate()
                            }
                            glassView.scaleX = compactSx
                            glassView.scaleY = compactSy
                            glassView.translationX = compactDx
                            glassView.translationY = compactDy
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    if (tabBarHaloEnabled && tabBarHaloAlpha > 0.001f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = compactSx
                                    scaleY = compactSy
                                    translationX = compactDx
                                    translationY = compactDy
                                    alpha = tabBarHaloAlpha
                                    renderEffect = tabBarHaloBlurEffect
                                    shape = CircleShape
                                    clip = true
                                }
                                .drawBehind {
                                    val p = (compactHaloProgress.value * tabBarHaloIntensity).coerceIn(0f, 1f)
                                    if (p > 0.001f) {
                                        compactHaloRenderer.draw(
                                            scope = this,
                                            cornerRadiusPx = size.height * 0.5f,
                                            position = compactHaloPos,
                                            dragDistancePx = compactHaloDragDist,
                                            isDark = isDark,
                                            progress = p,
                                        )
                                    }
                                },
                        )
                    }

                    Image(
                        painter = activePainter,
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(strictInk),
                        modifier = Modifier
                            .size(21.dp)
                            .graphicsLayer {
                                scaleX = compactSx
                                scaleY = compactSy
                                translationX = compactDx
                                translationY = compactDy
                            },
                    )
                }
            }

            // 4. Settings Gear Circle beside tab bar (shrinks smoothly with dock morph)
            val gearGeomChanged = abs(morphGeomTracker.lastGearSize - gearSizeDp) > 0.05f
            if (gearGeomChanged) {
                morphGeomTracker.lastGearSize = gearSizeDp
            }
            val gearSx = gearPressPhysics.scaleX
            val gearSy = gearPressPhysics.scaleY
            val gearDx = gearPressPhysics.driftXDp * pxPerDp
            val gearDy = gearPressPhysics.driftYDp * pxPerDp

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            (gearLeftDp * pxPerDp).roundToInt(),
                            (gearTopDp * pxPerDp).roundToInt(),
                        )
                    }
                    .size(gearSizeDp.dp)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Settings"
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            val d = density.density
                            gearPressPhysics.pointerDown(
                                down.position.x.toDouble() / d,
                                down.position.y.toDouble() / d,
                            )
                            runningTicker = true
                            gearHaloDownPos = down.position
                            gearHaloPos = down.position
                            gearHaloDragDist = 0f
                            if (currentTabBarHaloEnabled) {
                                haloScope.launch {
                                    if (currentReduceMotion || currentTabBarHaloSpeed <= 0.001f) {
                                        gearHaloProgress.snapTo(1f)
                                    } else {
                                        gearHaloProgress.animateTo(1f, haloInSpec)
                                    }
                                }
                            }
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    gearPressPhysics.pointerUp()
                                    if (currentTabBarHaloEnabled) {
                                        haloScope.launch {
                                            if (currentReduceMotion || currentTabBarHaloSpeed <= 0.001f) {
                                                gearHaloProgress.snapTo(0f)
                                            } else {
                                                gearHaloProgress.animateTo(0f, haloOutSpec)
                                            }
                                        }
                                    }
                                    val hit = change != null &&
                                        change.position.x in -12f..(size.width + 12f) &&
                                        change.position.y in -12f..(size.height + 12f)
                                    if (hit && change.changedToUp()) {
                                        currentOnMenuClick?.invoke()
                                    }
                                    break
                                } else {
                                    gearPressPhysics.pointerMove(
                                        change.position.x.toDouble() / d,
                                        change.position.y.toDouble() / d,
                                    )
                                    gearHaloPos = change.position
                                    gearHaloDragDist = hypot(
                                        change.position.x - gearHaloDownPos.x,
                                        change.position.y - gearHaloDownPos.y,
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
                            scaleX = gearSx
                            scaleY = gearSy
                            translationX = gearDx
                            translationY = gearDy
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
                        BatterySafeLiquidGlassView(ctx).also { it.lensTraceGroup = "dock"; gearGlassRef = it }
                    },
                    update = { glassView ->
                        gearGlassRef = glassView
                        val cfg = Qwea0GlassConfigs.configKey(
                            shortSidePx = gearConfigShortSidePx,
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
                                shortSidePx = gearConfigShortSidePx,
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                isForeground = isForeground,
                                isDynamic = isDynamic,
                                backdropSource = backdrop?.backdropView,
                            )
                            glassView.invalidate()
                        } else if (gearGeomChanged) {
                            glassView.invalidate()
                        }
                        glassView.scaleX = gearSx
                        glassView.scaleY = gearSy
                        glassView.translationX = gearDx
                        glassView.translationY = gearDy
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                if (tabBarHaloEnabled && tabBarHaloAlpha > 0.001f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = gearSx
                                scaleY = gearSy
                                translationX = gearDx
                                translationY = gearDy
                                alpha = tabBarHaloAlpha
                                renderEffect = tabBarHaloBlurEffect
                                shape = CircleShape
                                clip = true
                            }
                            .drawBehind {
                                val p = (gearHaloProgress.value * tabBarHaloIntensity).coerceIn(0f, 1f)
                                if (p > 0.001f) {
                                    gearHaloRenderer.draw(
                                        scope = this,
                                        cornerRadiusPx = size.height * 0.5f,
                                        position = gearHaloPos,
                                        dragDistancePx = gearHaloDragDist,
                                        isDark = isDark,
                                        progress = p,
                                    )
                                }
                            },
                    )
                }

                SettingsGearIcon(
                    tint = strictInk,
                    modifier = Modifier
                        .size(lerpF(22f, 20f, dropP).dp)
                        .graphicsLayer {
                            scaleX = gearSx
                            scaleY = gearSy
                            translationX = gearDx
                            translationY = gearDy
                        },
                )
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
private fun SettingsGearIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val s = size.minDimension
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val strokeW = s * 0.088f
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

@Composable
private fun TabBarCrispContent(snapshot: TabContentRenderSnapshot) {
    val tabs = snapshot.tabs
    val painters = tabs.map { rememberVectorPainter(iconForTab(it)) }
    val inkColor = strictIconInk(snapshot.isDark)

    Box(modifier = Modifier.fillMaxSize()) {
        // Resting indicator pill (drawn beneath crisp icons while resting; crossfades out when lens lifts)
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (snapshot.restingWeight > 0.002f && snapshot.pillWidthDp > 0f && snapshot.pillHeightDp > 0f) {
                val pxPerDp = density
                val pillFill = if (snapshot.isDark) {
                    Color.White.copy(alpha = 0.16f * snapshot.restingWeight)
                } else {
                    Color.Black.copy(alpha = 0.10f * snapshot.restingWeight)
                }
                val r = (snapshot.pillHeightDp * pxPerDp) * 0.5f
                drawRoundRect(
                    color = pillFill,
                    topLeft = Offset(snapshot.pillLeftDp * pxPerDp, snapshot.pillTopDp * pxPerDp),
                    size = Size(snapshot.pillWidthDp * pxPerDp, snapshot.pillHeightDp * pxPerDp),
                    cornerRadius = CornerRadius(r, r),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = TabBarPhysics.INSET_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { idx, tab ->
                val isSelected = idx == snapshot.selectedIndex
                val iconAlpha = if (isSelected) 1f else 0.72f
                val tinted = inkColor.copy(alpha = iconAlpha)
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
                        modifier = Modifier.size(if (snapshot.showLabels) 20.dp else 23.dp),
                    )
                    if (snapshot.showLabels) {
                        Spacer(modifier = Modifier.height(1.dp))
                        BasicText(
                            text = tab.label,
                            maxLines = 1,
                            style = TextStyle(
                                fontFamily = snapshot.fontFamily,
                                color = tinted,
                                fontSize = 9.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
        }
    }
}
