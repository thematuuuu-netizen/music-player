package com.spike.glass.app.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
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
            if (compactTarget && vp != null && (vp.atStart || (vp.distanceToStartPx.isFinite() && vp.distanceToStartPx <= expandTopOffsetPx))) {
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
            val pastMinOffset = !atStart || !distanceFromStartPx.isFinite() || distanceFromStartPx > minMinimizeOffsetPx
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

private const val MORPH_DURATION_MS = 280
private const val FADE_DURATION_MS = 180
private const val HALO_CYCLE_DURATION_MS = 6500

private val EaseOutCubic = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)
private val EaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

private val VISIBLE_DOCK_TABS: List<GlassTab> = listOf(
    GlassTab.HOME,
    GlassTab.SONGS,
    GlassTab.PLAYLISTS,
    GlassTab.FAVORITES,
)

private data class DockPalette(
    val glassTop: Color,
    val glassMid: Color,
    val glassBottom: Color,
    val miniGlassTop: Color,
    val miniGlassMid: Color,
    val miniGlassBottom: Color,
    val glassInnerGlow: Color,
    val glassInnerDepth: Color,
    val causticPrimary: Color,
    val causticSecondary: Color,
    val specularBandTop: Color,
    val rimTopLeft: Color,
    val rimMid: Color,
    val rimBottom: Color,
    val rimOuterHairline: Color,
    val iridescentStart: Color,
    val iridescentMid: Color,
    val iridescentEnd: Color,
    val barShadowAmbient: Color,
    val barShadowSpot: Color,
    val miniShadowAmbient: Color,
    val miniShadowSpot: Color,
    val indicatorTop: Color,
    val indicatorMid: Color,
    val indicatorBottom: Color,
    val indicatorRim: Color,
    val indicatorEdge: Color,
    val indicatorGlow: Color,
    val haloColors: List<Color>,
    val accent: Color,
    val unselectedInk: Color,
    val titleInk: Color,
    val artistInk: Color,
    val progressTrack: Color,
    val artPlaceholder: Color,
)

private fun dockPalette(isDark: Boolean, reduceTransparency: Boolean): DockPalette = if (isDark) {
    DockPalette(
        glassTop = if (reduceTransparency) Color(0xF02A303E) else Color(0x52FFFFFF),
        glassMid = if (reduceTransparency) Color(0xF21B202C) else Color(0x62151B28),
        glassBottom = if (reduceTransparency) Color(0xF6131722) else Color(0x880C1018),
        miniGlassTop = if (reduceTransparency) Color(0xF02F3646) else Color(0x5CFFFFFF),
        miniGlassMid = if (reduceTransparency) Color(0xF21E2432) else Color(0x6C181F2E),
        miniGlassBottom = if (reduceTransparency) Color(0xF6151926) else Color(0x900E131D),
        glassInnerGlow = Color(0x2EFFFFFF),
        glassInnerDepth = Color(0x3D000000),
        causticPrimary = Color(0x2856A8FF),
        causticSecondary = Color(0x229B72FF),
        specularBandTop = Color(0x3DFFFFFF),
        rimTopLeft = Color(0xB8FFFFFF),
        rimMid = Color(0x42A8CCFF),
        rimBottom = Color(0x6482B2FF),
        rimOuterHairline = Color(0x42FFFFFF),
        iridescentStart = Color(0x334EA3FF),
        iridescentMid = Color(0x269D6BFF),
        iridescentEnd = Color(0x2BFF70B8),
        barShadowAmbient = Color(0x6B000000),
        barShadowSpot = Color(0x58000000),
        miniShadowAmbient = Color(0x5C000000),
        miniShadowSpot = Color(0x48000000),
        indicatorTop = Color(0x5AFFFFFF),
        indicatorMid = Color(0x424CA3FF),
        indicatorBottom = Color(0x302868D8),
        indicatorRim = Color(0xB3FFFFFF),
        indicatorEdge = Color(0x544DA3FF),
        indicatorGlow = Color(0x520A84FF),
        haloColors = listOf(
            Color(0xFF3A9CFF),
            Color(0xFF00E5FF),
            Color(0xFFA56EFF),
            Color(0xFFFF5EA8),
            Color(0xFF3A9CFF),
        ),
        accent = Color(0xFF4BA3FF),
        unselectedInk = Color(0xCBEBEBF5),
        titleInk = Color(0xFFF6F8FF),
        artistInk = Color(0xBDDDE3F0),
        progressTrack = Color(0x3DFFFFFF),
        artPlaceholder = Color(0xFF2B3242),
    )
} else {
    DockPalette(
        glassTop = if (reduceTransparency) Color(0xF5FFFFFF) else Color(0xC2FFFFFF),
        glassMid = if (reduceTransparency) Color(0xF2EEF3FA) else Color(0x70E7F0FD),
        glassBottom = if (reduceTransparency) Color(0xF5E3EBF6) else Color(0x94D6E4F8),
        miniGlassTop = if (reduceTransparency) Color(0xF7FFFFFF) else Color(0xCCFFFFFF),
        miniGlassMid = if (reduceTransparency) Color(0xF4EFF4FC) else Color(0x7AEAF2FF),
        miniGlassBottom = if (reduceTransparency) Color(0xF7E6EEF9) else Color(0x9CD9E6FA),
        glassInnerGlow = Color(0x66FFFFFF),
        glassInnerDepth = Color(0x1C22406E),
        causticPrimary = Color(0x3063B3FF),
        causticSecondary = Color(0x24A88BFF),
        specularBandTop = Color(0x78FFFFFF),
        rimTopLeft = Color(0xFCFFFFFF),
        rimMid = Color(0x94E6F2FF),
        rimBottom = Color(0xBDC0D8F7),
        rimOuterHairline = Color(0x301A2B4C),
        iridescentStart = Color(0x2B5CB0FF),
        iridescentMid = Color(0x1CAE84FF),
        iridescentEnd = Color(0x26FF8AC4),
        barShadowAmbient = Color(0x261B2B45),
        barShadowSpot = Color(0x1F0D1B33),
        miniShadowAmbient = Color(0x221B2B45),
        miniShadowSpot = Color(0x1A0D1B33),
        indicatorTop = Color(0xE8FFFFFF),
        indicatorMid = Color(0x8AC9E4FF),
        indicatorBottom = Color(0xA89ECBFF),
        indicatorRim = Color(0xF5FFFFFF),
        indicatorEdge = Color(0x3B007AFF),
        indicatorGlow = Color(0x3D007AFF),
        haloColors = listOf(
            Color(0xFF2B84FF),
            Color(0xFF00CCF5),
            Color(0xFF9361FF),
            Color(0xFFFF59A4),
            Color(0xFF2B84FF),
        ),
        accent = Color(0xFF007AFF),
        unselectedInk = Color(0xC2282C36),
        titleInk = Color(0xFF10131A),
        artistInk = Color(0xBC2E3442),
        progressTrack = Color(0x29000000),
        artPlaceholder = Color(0xFFD9E2EF),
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

private fun Modifier.optionalBlurLayer(radiusDp: Dp): Modifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.graphicsLayer {
            val rPx = (radiusDp.toPx()).coerceAtLeast(0.5f)
            renderEffect = AndroidRenderEffect
                .createBlurEffect(rPx, rPx, Shader.TileMode.DECAL)
                .asComposeRenderEffect()
        }
    } else {
        this
    }

private fun DrawScope.drawLiquidGlassCapsule(
    topColor: Color,
    midColor: Color,
    bottomColor: Color,
    palette: DockPalette,
    radiusPx: Float,
    isDark: Boolean,
) {
    val w = size.width
    val h = size.height
    if (w <= 2f || h <= 2f) return
    val corner = CornerRadius(radiusPx, radiusPx)

    // 1. Multi-stop translucent liquid glass body.
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to topColor,
            0.46f to midColor,
            1f to bottomColor,
            startY = 0f,
            endY = h,
        ),
        topLeft = Offset.Zero,
        size = size,
        cornerRadius = corner,
    )

    // 2. Iridescent prismatic rim wash across the glass curve.
    drawRoundRect(
        brush = Brush.linearGradient(
            0f to palette.iridescentStart,
            0.5f to palette.iridescentMid,
            1f to palette.iridescentEnd,
            start = Offset.Zero,
            end = Offset(w, h),
        ),
        topLeft = Offset.Zero,
        size = size,
        cornerRadius = corner,
    )

    // 3. Soft radial lens caustics (top-left crown + bottom-right bounce).
    drawRoundRect(
        brush = Brush.radialGradient(
            colors = listOf(palette.glassInnerGlow, Color.Transparent),
            center = Offset(w * 0.22f, h * 0.08f),
            radius = max(w * 0.55f, h * 1.15f),
        ),
        topLeft = Offset.Zero,
        size = size,
        cornerRadius = corner,
    )
    drawRoundRect(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.causticPrimary.copy(alpha = if (isDark) 0.16f else 0.14f),
                Color.Transparent,
            ),
            center = Offset(w * 0.84f, h * 0.94f),
            radius = max(w * 0.48f, h * 1.05f),
        ),
        topLeft = Offset.Zero,
        size = size,
        cornerRadius = corner,
    )

    // 4. Curved upper glossy specular meniscus sheen.
    clipRect(left = 0f, top = 0f, right = w, bottom = h * 0.50f) {
        drawRoundRect(
            brush = Brush.verticalGradient(
                0f to palette.specularBandTop,
                0.65f to palette.specularBandTop.copy(alpha = palette.specularBandTop.alpha * 0.22f),
                1f to Color.Transparent,
                startY = 0f,
                endY = h * 0.50f,
            ),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = corner,
        )
    }

    // 5. Concave inner-edge meniscus thickness stroke (3D rounded pill depth).
    val depthPx = 2.2.dp.toPx()
    val depthInset = depthPx * 0.5f
    drawRoundRect(
        color = palette.glassInnerDepth,
        topLeft = Offset(depthInset, depthInset),
        size = Size((w - depthPx).coerceAtLeast(0f), (h - depthPx).coerceAtLeast(0f)),
        cornerRadius = CornerRadius((radiusPx - depthInset).coerceAtLeast(0f)),
        style = Stroke(width = depthPx),
    )

    // 6. Specular rim highlight (bright crown -> airy side -> refracted bounce bottom).
    val rimPx = 1.25.dp.toPx()
    val rimInset = rimPx * 0.5f
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to palette.rimTopLeft,
            0.48f to palette.rimMid,
            1f to palette.rimBottom,
            startY = 0f,
            endY = h,
        ),
        topLeft = Offset(rimInset, rimInset),
        size = Size((w - rimPx).coerceAtLeast(0f), (h - rimPx).coerceAtLeast(0f)),
        cornerRadius = CornerRadius((radiusPx - rimInset).coerceAtLeast(0f)),
        style = Stroke(width = rimPx),
    )

    // 7. Crisp outer hairline definition border so glass reads clearly on white surfaces.
    val hairlinePx = 0.65.dp.toPx()
    val hairlineInset = hairlinePx * 0.5f
    drawRoundRect(
        color = palette.rimOuterHairline,
        topLeft = Offset(hairlineInset, hairlineInset),
        size = Size((w - hairlinePx).coerceAtLeast(0f), (h - hairlinePx).coerceAtLeast(0f)),
        cornerRadius = CornerRadius((radiusPx - hairlineInset).coerceAtLeast(0f)),
        style = Stroke(width = hairlinePx),
    )
}

@Composable
private fun GlassCausticBackdrop(
    palette: DockPalette,
    phase: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier.optionalBlurLayer(radiusDp = 16.dp),
    ) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        val rad = phase * (2.0 * PI).toFloat()
        val c1 = Offset(
            x = w * (0.28f + 0.14f * cos(rad)),
            y = h * (0.45f + 0.20f * sin(rad)),
        )
        val c2 = Offset(
            x = w * (0.74f - 0.14f * cos(rad)),
            y = h * (0.55f - 0.18f * sin(rad)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.causticPrimary, Color.Transparent),
                center = c1,
                radius = max(w * 0.34f, h * 0.9f),
            ),
            center = c1,
            radius = max(w * 0.34f, h * 0.9f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.causticSecondary, Color.Transparent),
                center = c2,
                radius = max(w * 0.32f, h * 0.85f),
            ),
            center = c2,
            radius = max(w * 0.32f, h * 0.85f),
        )
    }
}

@Composable
private fun MiniPlayerHaloLayer(
    palette: DockPalette,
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
        (if (isDark) 0.56f else 0.44f) * (safeBrightness / 1.3f).coerceIn(0.45f, 1.35f)
    } else {
        if (isDark) 0.24f else 0.18f
    }

    val spreadDp = 5.dp + (safeBass * 3.5f).dp
    val hasHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Canvas(
        modifier = modifier
            .optionalBlurLayer(radiusDp = if (isPlaying) 14.dp + (safeBass * 4f).dp else 10.dp),
    ) {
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
            colors = palette.haloColors.map { it.copy(alpha = baseAlpha.coerceIn(0f, 0.92f)) },
            start = start,
            end = end,
        )
        val spreadPx = spreadDp.toPx()
        val cornerRadius = (h * 0.5f) + spreadPx * 0.4f

        if (hasHardwareBlur) {
            drawRoundRect(
                brush = haloBrush,
                topLeft = Offset(-spreadPx * 0.35f, -spreadPx * 0.3f),
                size = Size(w + spreadPx * 0.7f, h + spreadPx * 0.6f),
                cornerRadius = CornerRadius(cornerRadius, cornerRadius),
                style = Stroke(width = spreadPx * 1.15f),
            )
            // Soft outer wash.
            drawRoundRect(
                brush = haloBrush,
                topLeft = Offset(-spreadPx * 0.6f, -spreadPx * 0.45f),
                size = Size(w + spreadPx * 1.2f, h + spreadPx * 0.9f),
                cornerRadius = CornerRadius(cornerRadius + spreadPx * 0.25f),
                alpha = 0.42f,
            )
        } else {
            // Smooth layered multi-stroke bloom fallback for API < 31.
            for (layer in 3 downTo 1) {
                val factor = layer / 3f
                val strokeWidth = spreadPx * (0.7f + layer * 0.95f)
                val layerAlpha = (0.38f / layer) * (if (isPlaying) 1.15f else 0.75f)
                val expand = strokeWidth * 0.38f
                drawRoundRect(
                    brush = haloBrush,
                    topLeft = Offset(-expand, -expand * 0.8f),
                    size = Size(w + expand * 2f, h + expand * 1.6f),
                    cornerRadius = CornerRadius(h * 0.5f + expand * factor),
                    style = Stroke(width = strokeWidth),
                    alpha = layerAlpha.coerceIn(0f, 1f),
                )
            }
        }
    }
}

@Composable
private fun SelectionFrostCapsule(
    palette: DockPalette,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val hasHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Box(modifier = modifier) {
        // Soft frosted blur cushion beneath the raised glass tab lens.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 1.dp, vertical = 2.dp)
                .optionalBlurLayer(radiusDp = 8.dp)
                .drawBehind {
                    val corner = CornerRadius(size.height * 0.5f, size.height * 0.5f)
                    if (hasHardwareBlur) {
                        drawRoundRect(
                            color = palette.indicatorGlow,
                            topLeft = Offset.Zero,
                            size = size,
                            cornerRadius = corner,
                        )
                    } else {
                        for (i in 2 downTo 1) {
                            val expand = (i * 2.5f).dp.toPx()
                            drawRoundRect(
                                color = palette.indicatorGlow.copy(alpha = palette.indicatorGlow.alpha / (i * 1.4f)),
                                topLeft = Offset(-expand, -expand * 0.7f),
                                size = Size(size.width + expand * 2f, size.height + expand * 1.4f),
                                cornerRadius = CornerRadius(size.height * 0.5f + expand),
                            )
                        }
                    }
                },
        )

        // Crisp frosted glass selection lens.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    if (w <= 2f || h <= 2f) return@drawBehind
                    val r = h * 0.5f
                    val corner = CornerRadius(r, r)

                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            0f to palette.indicatorTop,
                            0.5f to palette.indicatorMid,
                            1f to palette.indicatorBottom,
                            startY = 0f,
                            endY = h,
                        ),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = corner,
                    )

                    // Curved frost upper specular sheen.
                    clipRect(left = 0f, top = 0f, right = w, bottom = h * 0.52f) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                0f to Color.White.copy(alpha = if (isDark) 0.28f else 0.62f),
                                1f to Color.Transparent,
                                startY = 0f,
                                endY = h * 0.52f,
                            ),
                            topLeft = Offset.Zero,
                            size = size,
                            cornerRadius = corner,
                        )
                    }

                    // Specular lens rim.
                    val strokePx = 1.dp.toPx()
                    val inset = strokePx * 0.5f
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            0f to palette.indicatorRim,
                            0.55f to palette.indicatorRim.copy(alpha = 0.28f),
                            1f to palette.indicatorEdge,
                            startY = 0f,
                            endY = h,
                        ),
                        topLeft = Offset(inset, inset),
                        size = Size((w - strokePx).coerceAtLeast(0f), (h - strokePx).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius((r - inset).coerceAtLeast(0f)),
                        style = Stroke(width = strokePx),
                    )
                },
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
    onMenuClick: (() -> Unit)? = null,
    compactState: DockScrollCompactState? = null,
    compactProgress: Float? = null,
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
    val hasActiveTrack = miniPlayer.hasLoadedTrack && miniPlayer.song != null

    LaunchedEffect(selectedTab, activeCompactState) {
        activeCompactState?.onTabSwitched()
    }

    val animatedMorph by animateFloatAsState(
        targetValue = if (activeCompactState?.compactTarget == true) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(MORPH_DURATION_MS, easing = EaseOutCubic),
        label = "UnifiedDockMorph",
    )
    val animatedFade by animateFloatAsState(
        targetValue = if (activeCompactState?.compactTarget == true) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(FADE_DURATION_MS, easing = EaseOut),
        label = "UnifiedDockFade",
    )

    val morphProgress = compactProgress?.coerceIn(0f, 1f) ?: animatedMorph
    val fadeProgress = compactProgress?.coerceIn(0f, 1f) ?: animatedFade
    val isMinimized = morphProgress > 0.5f

    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val indicatorIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            spring(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMediumLow,
            )
        },
        label = "UnifiedDockIndicator",
    )

    // Smooth ambient drift for glass caustics and playing halo.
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

    val navBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().value
    val bottomSafeInsetDp = max(navBottomDp, MIN_BOTTOM_SAFE_INSET_DP)

    LaunchedEffect(hasActiveTrack, bottomSafeInsetDp) {
        val dockHeightDp = if (hasActiveTrack) EXPANDED_TOTAL_HEIGHT_DP else EXPANDED_BAR_HEIGHT_DP
        onBottomInsetDpChanged(dockHeightDp + bottomSafeInsetDp + LIST_CLEARANCE_PADDING_DP)
    }

    val settingsCallback: () -> Unit = {
        (onMenuClick ?: GlassDockChromeBridge.onMenuClick)?.invoke()
    }

    // Two-phase strictly non-overlapping interpolation driven by morphProgress:
    // Phase 1 (0.00 -> 0.45): tab pill narrows to 52dp while mini capsule narrows inline above.
    // Phase 2 (0.45 -> 1.00): mini capsule glides straight down into the slot between pill & gear.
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
        val barWidthDp = if (hasActiveTrack) {
            lerpF(expandedBarWidthDp, MINIMIZED_ACTIVE_PILL_WIDTH_DP, shrinkP)
        } else {
            // Without an active track keep the full tab bar nicely sized while compacting height.
            (totalWidthDp - gearSizeDp - lerpF(EXPANDED_GAP_H_DP, MINIMIZED_GAP_H_DP, morphProgress)).coerceAtLeast(192f)
        }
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

        val expandedTabsAlpha = if (hasActiveTrack) (1f - fadeProgress * 1.35f).coerceIn(0f, 1f) else 1f
        val minimizedIconAlpha = if (hasActiveTrack) ((fadeProgress - 0.35f) / 0.65f).coerceIn(0f, 1f) else 0f
        val artistAlpha = (1f - fadeProgress * 1.45f).coerceIn(0f, 1f)
        val showNextButton = !isNarrowScreen || morphProgress < 0.5f

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(containerHeightDp.dp),
        ) {
            // 1. Mini Now Playing Liquid Glass Capsule + Chromatic Halo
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
                val miniStartPadDp = 8f
                val miniEndPadDp = lerpF(8f, 6f, morphProgress)

                // Soft chromatic halo blooming behind the mini player capsule.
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
                                x = (miniLeftDp * density.density).roundToInt(),
                                y = (miniTopDp * density.density).roundToInt(),
                            )
                        }
                        .width(miniWidthDp.dp)
                        .height(miniHeightDp.dp),
                )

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
                            elevation = 14.dp,
                            shape = miniShape,
                            clip = false,
                            ambientColor = palette.miniShadowAmbient,
                            spotColor = palette.miniShadowSpot,
                        )
                        .clip(miniShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenNowPlaying,
                        ),
                ) {
                    // Blurred internal glass caustics behind sharp foreground content.
                    if (!reduceTransparency) {
                        GlassCausticBackdrop(
                            palette = palette,
                            phase = effectiveHaloPhase,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Multi-layer liquid glass body + specular rim + meniscus depth.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                drawLiquidGlassCapsule(
                                    topColor = palette.miniGlassTop,
                                    midColor = palette.miniGlassMid,
                                    bottomColor = palette.miniGlassBottom,
                                    palette = palette,
                                    radiusPx = size.height * 0.5f,
                                    isDark = isDark,
                                )
                            },
                    )

                    // Sharp foreground mini player controls & metadata.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = miniStartPadDp.dp, end = miniEndPadDp.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(coverSizeDp.dp)
                                .shadow(
                                    elevation = 4.dp,
                                    shape = RoundedCornerShape(coverRadiusDp.dp),
                                    clip = false,
                                    ambientColor = palette.miniShadowAmbient,
                                    spotColor = palette.miniShadowSpot,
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

            // 2. Main Tab Liquid Glass Pill (4 tabs expanded <-> 52x48dp active tab pill minimized)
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
                        elevation = 16.dp,
                        shape = barShape,
                        clip = false,
                        ambientColor = palette.barShadowAmbient,
                        spotColor = palette.barShadowSpot,
                    )
                    .clip(barShape),
            ) {
                if (!reduceTransparency) {
                    GlassCausticBackdrop(
                        palette = palette,
                        phase = effectiveHaloPhase,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawLiquidGlassCapsule(
                                topColor = palette.glassTop,
                                midColor = palette.glassMid,
                                bottomColor = palette.glassBottom,
                                palette = palette,
                                radiusPx = size.height * 0.5f,
                                isDark = isDark,
                            )
                        },
                )

                if (expandedTabsAlpha > 0.01f) {
                    val slotWidthDp = (if (hasActiveTrack) expandedBarWidthDp else barWidthDp) / tabs.size
                    val insetPx = 4.dp.toPx(density.density)
                    val pillLeftDp = indicatorIndex * slotWidthDp
                    val indicatorHeightDp = (barHeightDp - 8f).coerceAtLeast(36f)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = expandedTabsAlpha },
                    ) {
                        // Frosted blurred selection glass lens capsule.
                        SelectionFrostCapsule(
                            palette = palette,
                            isDark = isDark,
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        x = (pillLeftDp * density.density + insetPx).roundToInt(),
                                        y = (4f * density.density).roundToInt(),
                                    )
                                }
                                .width((slotWidthDp - 8f).coerceAtLeast(36f).dp)
                                .height(indicatorHeightDp.dp),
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
                                            enabled = !isMinimized || !hasActiveTrack,
                                            onClick = { onTabSelected(tab) },
                                        ),
                                ) {
                                    Image(
                                        painter = painters[idx],
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(tint),
                                        modifier = Modifier.size(if (showTabLabels) 20.dp else 22.dp),
                                    )
                                    if (showTabLabels && barHeightDp >= 52f) {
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

            // 3. Detached Settings Gear Liquid Glass Circle (60x60dp expanded <-> 48x48dp minimized)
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
                        elevation = 16.dp,
                        shape = gearShape,
                        clip = false,
                        ambientColor = palette.barShadowAmbient,
                        spotColor = palette.barShadowSpot,
                    )
                    .clip(gearShape)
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
                if (!reduceTransparency) {
                    GlassCausticBackdrop(
                        palette = palette,
                        phase = effectiveHaloPhase,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawLiquidGlassCapsule(
                                topColor = palette.glassTop,
                                midColor = palette.glassMid,
                                bottomColor = palette.glassBottom,
                                palette = palette,
                                radiusPx = size.minDimension * 0.5f,
                                isDark = isDark,
                            )
                        },
                )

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
