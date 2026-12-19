package com.spike.glass.app.glass

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.ui.LocalAppFontFamily
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.GlassTab
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest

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
    val compactProgress: State<Float> = object : State<Float> {
        override val value: Float get() = compactAnimation.value
    }

    internal var scrollHintAnimation: State<Float> = mutableFloatStateOf(0f)
    val scrollHintProgress: State<Float> = object : State<Float> {
        override val value: Float get() = scrollHintAnimation.value
    }

    private var enabled = true
    private var viewportProvider: () -> DockViewportMetrics? = { null }
    private var minimizeDeltaPx = 36f
    private var expandDeltaPx = 28f
    private var minMinimizeOffsetPx = 48f
    private var expandTopOffsetPx = 16f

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
            processVerticalDelta(deltaY = dy, distanceFromStartPx = distance)
            return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            val vp = viewportProvider()
            if (compactTarget && vp != null && vp.distanceToStartPx.isFinite() && vp.distanceToStartPx <= expandTopOffsetPx) {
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
        val distance = viewportProvider()?.distanceToStartPx ?: Float.POSITIVE_INFINITY
        if (compactTarget && distance.isFinite() && distance <= expandTopOffsetPx) {
            compactTarget = false
            lastFlipNanos = System.nanoTime()
        }
    }

    fun onDirectScroll(deltaY: Float, atStart: Boolean = false) {
        if (!enabled || deltaY == 0f) return
        val distance = if (atStart) 0f else Float.POSITIVE_INFINITY
        processVerticalDelta(deltaY = deltaY, distanceFromStartPx = distance)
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

    private fun processVerticalDelta(deltaY: Float, distanceFromStartPx: Float) {
        val nearTop = distanceFromStartPx.isFinite() && distanceFromStartPx <= expandTopOffsetPx
        if (nearTop && compactTarget) {
            trySetCompact(false)
            return
        }
        if (deltaY > 0f) {
            upAccumPx = 0f
            downAccumPx += deltaY
            val pastMinOffset = !distanceFromStartPx.isFinite() || distanceFromStartPx > minMinimizeOffsetPx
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
        private const val MINIMIZE_DELTA_DP = 36f
        private const val MINIMIZE_MIN_OFFSET_DP = 48f
        private const val EXPAND_DELTA_DP = 28f
        private const val EXPAND_TOP_OFFSET_DP = 16f
        private const val COOLDOWN_NANOS = 180_000_000L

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
        snapshotFlow { viewportProvider() }.collectLatest { viewport ->
            state.updateEnabled(enabled && viewport != null)
            state.resetAccumulators()
        }
    }
    state.compactAnimation = animateFloatAsState(
        targetValue = if (state.compactTarget) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(MORPH_DURATION_MS, easing = EaseOutCubic),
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

private const val OUTER_HORIZONTAL_INSET_DP = 16f
private const val MIN_BOTTOM_SAFE_INSET_DP = 12f
private const val LIST_CLEARANCE_PADDING_DP = 16f

private const val EXPANDED_GAP_H_DP = 10f
private const val EXPANDED_GAP_V_DP = 8f
private const val MINIMIZED_GAP_H_DP = 8f

private const val EXPANDED_MINI_HEIGHT_DP = 56f
private const val EXPANDED_BAR_HEIGHT_DP = 60f
private const val EXPANDED_GEAR_SIZE_DP = 60f
private const val EXPANDED_TOTAL_HEIGHT_DP = EXPANDED_MINI_HEIGHT_DP + EXPANDED_GAP_V_DP + EXPANDED_BAR_HEIGHT_DP

private const val MINIMIZED_HEIGHT_DP = 48f
private const val MINIMIZED_ACTIVE_PILL_WIDTH_DP = 52f
private const val NARROW_SCREEN_WIDTH_DP = 340f

private const val MORPH_DURATION_MS = 260
private const val FADE_DURATION_MS = 180
private const val INDICATOR_DURATION_MS = 220

private val EaseOutCubic = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)
private val EaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

private val VISIBLE_DOCK_TABS: List<GlassTab> = listOf(
    GlassTab.HOME,
    GlassTab.SONGS,
    GlassTab.PLAYLISTS,
    GlassTab.FAVORITES,
)

private data class DockPalette(
    val barFill: Color,
    val barBorder: Color,
    val barTopHighlight: Color?,
    val barShadow: Color,
    val miniFill: Color,
    val miniBorder: Color,
    val miniShadow: Color,
    val indicatorFill: Color,
    val accent: Color,
    val unselectedInk: Color,
    val titleInk: Color,
    val artistInk: Color,
    val progressTrack: Color,
    val artPlaceholder: Color,
)

private fun dockPalette(isDark: Boolean, reduceTransparency: Boolean): DockPalette = if (isDark) {
    DockPalette(
        barFill = if (reduceTransparency) Color(0xFA1C1C1E) else Color(0xEB1C1C1E),
        barBorder = if (reduceTransparency) Color(0x3DFFFFFF) else Color(0x24FFFFFF),
        barTopHighlight = null,
        barShadow = Color(0x52000000),
        miniFill = if (reduceTransparency) Color(0xFA242426) else Color(0xF0242426),
        miniBorder = if (reduceTransparency) Color(0x3DFFFFFF) else Color(0x1FFFFFFF),
        miniShadow = Color(0x47000000),
        indicatorFill = Color(0x29FFFFFF),
        accent = Color(0xFF0A84FF),
        unselectedInk = Color(0xA6EBEBF5),
        titleInk = Color(0xFFF5F5F7),
        artistInk = Color(0xA6EBEBF5),
        progressTrack = Color(0x33FFFFFF),
        artPlaceholder = Color(0xFF3A3A3C),
    )
} else {
    DockPalette(
        barFill = if (reduceTransparency) Color(0xFAF5F5F7) else Color(0xEBF5F5F7),
        barBorder = if (reduceTransparency) Color(0x2E000000) else Color(0x1A000000),
        barTopHighlight = Color(0xB3FFFFFF),
        barShadow = Color(0x1A000000),
        miniFill = if (reduceTransparency) Color(0xFAF7F7F9) else Color(0xF0F7F7F9),
        miniBorder = if (reduceTransparency) Color(0x2E000000) else Color(0x14000000),
        miniShadow = Color(0x14000000),
        indicatorFill = Color(0x24007AFF),
        accent = Color(0xFF007AFF),
        unselectedInk = Color(0xA63C3C43),
        titleInk = Color(0xFF1C1C1E),
        artistInk = Color(0xA63C3C43),
        progressTrack = Color(0x1F000000),
        artPlaceholder = Color(0xFFE5E5EA),
    )
}

private fun titleCaseLabel(tab: GlassTab): String = when (tab) {
    GlassTab.HOME -> "Home"
    GlassTab.SONGS -> "Songs"
    GlassTab.PLAYLISTS -> "Playlists"
    GlassTab.FAVORITES -> "Favorites"
    GlassTab.ARTISTS -> "Artists"
    GlassTab.ALBUMS -> "Albums"
}

private fun iconForTab(tab: GlassTab): ImageVector = when (tab) {
    GlassTab.ARTISTS -> AppIcons.Artists
    GlassTab.ALBUMS -> AppIcons.Albums
    GlassTab.HOME -> AppIcons.Home
    GlassTab.SONGS -> AppIcons.Songs
    GlassTab.PLAYLISTS -> AppIcons.Playlists
    GlassTab.FAVORITES -> AppIcons.Favorite
}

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

private fun lerpF(start: Float, stop: Float, t: Float): Float = start + (stop - start) * t

private fun DrawScope.drawPaintedGlassPill(
    fill: Color,
    outerBorder: Color,
    topHighlight: Color?,
    radiusPx: Float,
) {
    val corner = CornerRadius(radiusPx, radiusPx)
    drawRoundRect(
        color = fill,
        topLeft = Offset.Zero,
        size = size,
        cornerRadius = corner,
    )
    if (topHighlight != null && size.width > 4f && size.height > 4f) {
        val highlightPx = 0.5.dp.toPx()
        val inset = highlightPx * 0.5f
        clipRect(
            left = 0f,
            top = 0f,
            right = size.width,
            bottom = minOf(size.height * 0.45f, radiusPx),
        ) {
            drawRoundRect(
                color = topHighlight,
                topLeft = Offset(inset, inset),
                size = Size((size.width - highlightPx).coerceAtLeast(0f), (size.height - highlightPx).coerceAtLeast(0f)),
                cornerRadius = CornerRadius((radiusPx - inset).coerceAtLeast(0f)),
                style = Stroke(width = highlightPx),
            )
        }
    }
    val borderPx = 1.dp.toPx()
    val borderInset = borderPx * 0.5f
    drawRoundRect(
        color = outerBorder,
        topLeft = Offset(borderInset, borderInset),
        size = Size((size.width - borderPx).coerceAtLeast(0f), (size.height - borderPx).coerceAtLeast(0f)),
        cornerRadius = CornerRadius((radiusPx - borderInset).coerceAtLeast(0f)),
        style = Stroke(width = borderPx),
    )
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
    onMenuClick: (() -> Unit)? = null,
    compactState: DockScrollCompactState? = null,
) {
    val themeEnv = LocalGlassThemeEnv.current
    val appFont = LocalAppFontFamily.current
    val density = LocalDensity.current

    val fallbackAppearance = remember { GlassAppearance(initialDark = false) }
    val isDark = themeEnv?.appearanceSnapshot?.isDark ?: fallbackAppearance.snapshot().isDark
    val reduceMotion = themeEnv?.reduceMotion ?: false
    val reduceTransparency = themeEnv?.reduceTransparency ?: false

    val palette = remember(isDark, reduceTransparency) { dockPalette(isDark, reduceTransparency) }
    val tabs = remember { VISIBLE_DOCK_TABS }
    val painters = tabs.map { rememberVectorPainter(iconForTab(it)) }

    val activeCompactState = compactState ?: DockScrollBridge.activeState
    val isMinimized = activeCompactState?.compactTarget == true
    val hasActiveTrack = miniPlayer.hasLoadedTrack && miniPlayer.song != null

    LaunchedEffect(selectedTab, activeCompactState) {
        activeCompactState?.onTabSwitched()
    }

    val morphProgress by animateFloatAsState(
        targetValue = if (isMinimized) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(MORPH_DURATION_MS, easing = EaseOutCubic),
        label = "UnifiedDockMorph",
    )

    val fadeProgress by animateFloatAsState(
        targetValue = if (isMinimized) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(FADE_DURATION_MS, easing = EaseOut),
        label = "UnifiedDockFade",
    )

    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val indicatorIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (reduceMotion) snap() else tween(INDICATOR_DURATION_MS, easing = EaseOutCubic),
        label = "UnifiedDockIndicator",
    )

    val navBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().value
    val bottomSafeInsetDp = max(navBottomDp, MIN_BOTTOM_SAFE_INSET_DP)

    LaunchedEffect(hasActiveTrack, bottomSafeInsetDp) {
        val dockHeightDp = if (hasActiveTrack) EXPANDED_TOTAL_HEIGHT_DP else EXPANDED_BAR_HEIGHT_DP
        onBottomInsetDpChanged(dockHeightDp + bottomSafeInsetDp + LIST_CLEARANCE_PADDING_DP)
    }

    val settingsCallback: () -> Unit = {
        (onMenuClick ?: GlassDockChromeBridge.onMenuClick)?.invoke()
    }

    // Two-phase strictly non-overlapping interpolation driven by the single morphProgress controller:
    // Phase 1 (0.00 -> 0.45): tab pill narrows to 52dp while mini capsule narrows & aligns inline above.
    // Phase 2 (0.45 -> 1.00): mini capsule glides straight down into the open slot between pill & gear.
    val shrinkP = (morphProgress / 0.45f).coerceIn(0f, 1f)
    val dropP = ((morphProgress - 0.45f) / 0.55f).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = OUTER_HORIZONTAL_INSET_DP.dp,
                end = OUTER_HORIZONTAL_INSET_DP.dp,
                bottom = bottomSafeInsetDp.dp,
            )
            .graphicsLayer {},
    ) {
        val totalWidthDp = maxWidth.value
        val screenWidthDp = totalWidthDp + OUTER_HORIZONTAL_INSET_DP * 2f
        val isNarrowScreen = screenWidthDp < NARROW_SCREEN_WIDTH_DP

        val containerHeightDp = if (hasActiveTrack) {
            lerpF(EXPANDED_TOTAL_HEIGHT_DP, MINIMIZED_HEIGHT_DP, dropP)
        } else {
            lerpF(EXPANDED_BAR_HEIGHT_DP, MINIMIZED_HEIGHT_DP, morphProgress)
        }

        val barHeightDp = lerpF(EXPANDED_BAR_HEIGHT_DP, MINIMIZED_HEIGHT_DP, morphProgress)
        val gearSizeDp = lerpF(EXPANDED_GEAR_SIZE_DP, MINIMIZED_HEIGHT_DP, morphProgress)
        val expandedBarWidthDp = (totalWidthDp - EXPANDED_GEAR_SIZE_DP - EXPANDED_GAP_H_DP).coerceAtLeast(192f)
        val barWidthDp = lerpF(expandedBarWidthDp, MINIMIZED_ACTIVE_PILL_WIDTH_DP, shrinkP)
        val barTopDp = containerHeightDp - barHeightDp

        val gearLeftDp = totalWidthDp - gearSizeDp
        val gearTopDp = containerHeightDp - gearSizeDp

        val inlineMiniLeftDp = MINIMIZED_ACTIVE_PILL_WIDTH_DP + MINIMIZED_GAP_H_DP
        val inlineMiniWidthDp = (totalWidthDp - inlineMiniLeftDp - MINIMIZED_GAP_H_DP - MINIMIZED_HEIGHT_DP)
            .coerceAtLeast(0f)
        val miniLeftDp = lerpF(0f, inlineMiniLeftDp, shrinkP)
        val miniWidthDp = lerpF(totalWidthDp, inlineMiniWidthDp, shrinkP)
        val miniHeightDp = lerpF(EXPANDED_MINI_HEIGHT_DP, MINIMIZED_HEIGHT_DP, morphProgress)
        val miniTopDp = lerpF(0f, containerHeightDp - miniHeightDp, dropP)

        val expandedTabsAlpha = (1f - fadeProgress * 1.35f).coerceIn(0f, 1f)
        val minimizedIconAlpha = ((fadeProgress - 0.35f) / 0.65f).coerceIn(0f, 1f)
        val artistAlpha = (1f - fadeProgress * 1.45f).coerceIn(0f, 1f)
        val showNextButton = !isNarrowScreen || morphProgress < 0.5f

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(containerHeightDp.dp),
        ) {
            // 1. Mini Now Playing Capsule (owned by the same layout container as tabs & gear)
            val activeSong = miniPlayer.song
            if (hasActiveTrack && activeSong != null) {
                val miniShape = RoundedCornerShape((miniHeightDp * 0.5f).dp)
                val coverSizeDp = lerpF(40f, 32f, morphProgress)
                val coverRadiusDp = lerpF(8f, 6f, morphProgress)
                val titleSizeSp = lerpF(14f, 13f, morphProgress)
                val playHitDp = lerpF(40f, 36f, morphProgress)
                val playIconDp = lerpF(20f, 18f, morphProgress)
                val nextHitDp = lerpF(40f, 36f, morphProgress)
                val nextIconDp = lerpF(18f, 16f, morphProgress)
                val coverBitmap = CoverLoader.rememberCoverBitmap(miniPlayer.coverSource, 128)
                val titleText = miniPlayer.resolvedTitle.ifBlank { activeSong.title }
                val artistText = miniPlayer.resolvedArtist.ifBlank { activeSong.artist }
                val miniStartPadDp = lerpF(8f, 8f, morphProgress)
                val miniEndPadDp = lerpF(8f, 6f, morphProgress)

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (miniLeftDp * density.density).roundToInt(),
                                y = (miniTopDp * density.density).roundToInt(),
                            )
                        }
                        .width(miniWidthDp.dp)
                        .height(miniHeightDp.dp)
                        .shadow(
                            elevation = 10.dp,
                            shape = miniShape,
                            clip = false,
                            ambientColor = palette.miniShadow,
                            spotColor = palette.miniShadow,
                        )
                        .clip(miniShape)
                        .drawBehind {
                            drawPaintedGlassPill(
                                fill = palette.miniFill,
                                outerBorder = palette.miniBorder,
                                topHighlight = palette.barTopHighlight,
                                radiusPx = size.height * 0.5f,
                            )
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenNowPlaying,
                        ),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = miniStartPadDp.dp, end = miniEndPadDp.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(coverSizeDp.dp)
                                .graphicsLayer {}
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
                            Image(
                                imageVector = if (miniPlayer.isPlaying) AppIcons.Pause else AppIcons.Play,
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(palette.titleInk),
                                modifier = Modifier.size(playIconDp.dp),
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
                                Image(
                                    imageVector = AppIcons.Next,
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(palette.titleInk),
                                    modifier = Modifier.size(nextIconDp.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 2. Main Tab Pill (4 tabs expanded <-> 52x48dp active tab pill minimized)
            val barShape = RoundedCornerShape((barHeightDp * 0.5f).dp)
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = 0,
                            y = (barTopDp * density.density).roundToInt(),
                        )
                    }
                    .width(barWidthDp.dp)
                    .height(barHeightDp.dp)
                    .shadow(
                        elevation = 12.dp,
                        shape = barShape,
                        clip = false,
                        ambientColor = palette.barShadow,
                        spotColor = palette.barShadow,
                    )
                    .clip(barShape)
                    .drawBehind {
                        drawPaintedGlassPill(
                            fill = palette.barFill,
                            outerBorder = palette.barBorder,
                            topHighlight = palette.barTopHighlight,
                            radiusPx = size.height * 0.5f,
                        )
                    },
            ) {
                if (expandedTabsAlpha > 0.01f) {
                    val slotWidthDp = expandedBarWidthDp / tabs.size
                    val insetPx = 4.dp.toPx(density.density)
                    val pillLeftDp = indicatorIndex * slotWidthDp
                    val indicatorHeightDp = (barHeightDp - 8f).coerceAtLeast(36f)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = expandedTabsAlpha },
                    ) {
                        // Single painted selection indicator pill (no border, no shadow, no refraction).
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        x = (pillLeftDp * density.density + insetPx).roundToInt(),
                                        y = (4f * density.density).roundToInt(),
                                    )
                                }
                                .width((slotWidthDp - 8f).coerceAtLeast(36f).dp)
                                .height(indicatorHeightDp.dp)
                                .clip(RoundedCornerShape((indicatorHeightDp * 0.5f).dp))
                                .background(palette.indicatorFill),
                        )

                        Row(modifier = Modifier.fillMaxSize()) {
                            tabs.forEachIndexed { idx, tab ->
                                val isActive = idx == selectedIndex
                                val tint = lerp(palette.unselectedInk, palette.accent, if (isActive) 1f else 0f)
                                val label = titleCaseLabel(tab)

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .semantics {
                                            role = Role.Tab
                                            selected = isActive
                                            contentDescription = label
                                        }
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            enabled = !isMinimized,
                                            onClick = { onTabSelected(tab) },
                                        ),
                                ) {
                                    Image(
                                        painter = painters[idx],
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(tint),
                                        modifier = Modifier.size(if (showTabLabels) 20.dp else 22.dp),
                                    )
                                    if (showTabLabels) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        BasicText(
                                            text = label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(
                                                fontFamily = appFont,
                                                color = tint,
                                                fontSize = 10.sp,
                                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (minimizedIconAlpha > 0.01f) {
                    val activeLabel = titleCaseLabel(tabs[selectedIndex])
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = minimizedIconAlpha }
                            .semantics {
                                role = Role.Button
                                contentDescription = "$activeLabel, expand navigation bar"
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { activeCompactState?.expand() },
                            ),
                    ) {
                        Image(
                            painter = painters[selectedIndex],
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(palette.accent),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            // 3. Detached Settings Gear Circle (60x60dp expanded <-> 48x48dp minimized)
            val gearShape = CircleShape
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (gearLeftDp * density.density).roundToInt(),
                            y = (gearTopDp * density.density).roundToInt(),
                        )
                    }
                    .size(gearSizeDp.dp)
                    .shadow(
                        elevation = 12.dp,
                        shape = gearShape,
                        clip = false,
                        ambientColor = palette.barShadow,
                        spotColor = palette.barShadow,
                    )
                    .clip(gearShape)
                    .drawBehind {
                        drawPaintedGlassPill(
                            fill = palette.barFill,
                            outerBorder = palette.barBorder,
                            topHighlight = palette.barTopHighlight,
                            radiusPx = size.minDimension * 0.5f,
                        )
                    }
                    .semantics {
                        role = Role.Button
                        contentDescription = "Settings"
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = settingsCallback,
                    ),
            ) {
                Image(
                    imageVector = SettingsGearIcon,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(palette.titleInk),
                    modifier = Modifier.size(lerpF(22f, 20f, morphProgress).dp),
                )
            }
        }
    }
}

private fun Dp.toPx(density: Float): Float = value * density
