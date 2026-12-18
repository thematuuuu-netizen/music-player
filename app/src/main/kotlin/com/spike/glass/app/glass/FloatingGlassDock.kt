package com.spike.glass.app.glass

import android.graphics.Color as AndroidColor
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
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
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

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

/**
 * Floating 6-tab capsule + dynamic Mini-Player capsule powered by real QWEA0 `REGULAR` glass
 * (`GlassMaterial.REGULAR`, exact §3 optics) and `CLEAR` tab-bar selection `droplet`, driven by
 * untouched [TabBarPhysics], [MiniPlayerVisibilityPhysics], and Liquidum [GlassPressPhysics].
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
) {
    val backdrop = LocalGlassBackdrop.current
    val themeEnv = LocalGlassThemeEnv.current
    val density = LocalDensity.current
    val appFont = LocalAppFontFamily.current

    val currentOnTabSelected by rememberUpdatedState(onTabSelected)
    val currentOnOpenNowPlaying by rememberUpdatedState(onOpenNowPlaying)
    val tabs = remember { GlassTab.entries }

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
    val miniPressPhysics = remember { GlassPressPhysics(360.0, DesignTokens.CAPSULE_HEIGHT_DP.toDouble()) }
    tabPhysics.reduceMotion = reduceMotion
    miniPhysics.reduceMotion = reduceMotion
    miniPressPhysics.reduceMotion = reduceMotion

    var runningTicker by remember { mutableStateOf(false) }
    var animTick by remember { mutableIntStateOf(0) }
    var clockSec by remember { mutableStateOf(0.0) }
    var dockWidthPx by remember { mutableIntStateOf(0) }

    var lastRetainedSong by remember { mutableStateOf(miniPlayer.song) }
    if (miniPlayer.song != null) {
        lastRetainedSong = miniPlayer.song
    }

    val targetIdx = tabs.indexOf(selectedTab).coerceAtLeast(0)
    if (tabPhysics.selectedIndex != targetIdx && !tabPhysics.isPressed) {
        tabPhysics.select(targetIdx)
        runningTicker = true
    }

    // Synchronous playback-state sync guarantees Mini-Player Row + Glass mount on the exact
    // frame any track starts playing (no 1-frame LaunchedEffect lag on album/artist taps).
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
    val capsuleHeightDp = DesignTokens.CAPSULE_HEIGHT_DP
    val totalHeightDp = if (isMiniMounted) {
        capsuleHeightDp * 2f + miniGapDp
    } else {
        capsuleHeightDp
    }

    LaunchedEffect(isMiniMounted, miniPhysics.extraBottomInsetDp) {
        onBottomInsetDpChanged(
            dockBottomPadDp + capsuleHeightDp + miniPhysics.extraBottomInsetDp,
        )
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
                if (lastNs == 0L) {
                    lastNs = ns
                } else {
                    clockSec += dt
                    lastNs = ns
                }
                val tActive = tabPhysics.tick(clockSec)
                val mActive = miniPhysics.tick(dt)
                val pActive = miniPressPhysics.tick(dt)
                animTick++
                if (!tActive && !mActive && !pActive) {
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

    val accentColor = Color(tokens.accentArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val dividerTrack = Color(tokens.dividerArgb)

    val pxPerDp = density.density
    val capsuleHeightPx = capsuleHeightDp * pxPerDp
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
            .padding(bottom = dockBottomPadDp.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth(DesignTokens.CAPSULE_WIDTH_FRACTION)
                .height(totalHeightDp.dp)
                .onSizeChanged { dockWidthPx = it.width },
        ) {
            val widthDp = maxWidth.value.toDouble()
            tabPhysics.layout(widthDp, capsuleHeightDp.toDouble(), tabs.size)
            miniPressPhysics.setSize(widthDp, capsuleHeightDp.toDouble())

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

            // 1. Mini-Player Capsule (`REGULAR` QWEA0 glass, mounted only while track loaded or exiting)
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
                        .fillMaxWidth()
                        .height(capsuleHeightDp.dp)
                        .offset { IntOffset(0, miniTyPx.roundToInt()) }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = true)
                                if (!miniPhysics.targetVisible) return@awaitEachGesture
                                val d = density.density
                                miniPressPhysics.pointerDown(down.position.x.toDouble() / d, down.position.y.toDouble() / d)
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

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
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
                                scaleX = totalSx
                                scaleY = totalSy
                                translationX = pressDx
                                translationY = pressDy
                                alpha = miniAlpha
                            }
                            .padding(start = 5.dp, end = 6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(DesignTokens.MINI_COVER_DIAMETER_DP.dp)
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

                        Spacer(modifier = Modifier.width(10.dp))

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
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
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
                            )
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                                .clip(CircleShape)
                                .semantics {
                                    role = Role.Button
                                    contentDescription = if (miniPlayer.isPlaying) "Pause" else "Play"
                                }
                                .clickable(onClick = onTogglePlayPause),
                        ) {
                            Canvas(modifier = Modifier.size(36.dp)) {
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
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                                .clip(CircleShape)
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

            // 2. Stationary Floating 6-Tab QWEA0 REGULAR Capsule + CLEAR Drag Droplet
            val platterSx = tabPhysics.platterScaleX.toFloat()
            val platterSy = tabPhysics.platterScaleY.toFloat()
            val platterDx = (tabPhysics.platterDriftX * pxPerDp).toFloat()
            val platterDy = (tabPhysics.platterDriftY * pxPerDp).toFloat()

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(capsuleHeightDp.dp),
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
                        if (lift > 0.001f && dockWidthPx > 0) {
                            val wPx = (lensRectDp.width.toFloat() * pxPerDp).roundToInt().coerceAtLeast(2)
                            val hPx = (lensRectDp.height.toFloat() * pxPerDp).roundToInt().coerceAtLeast(2)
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
                                // §6.3 layer truth: L1 = page (list text); L2 = the QWEA0 glass
                                // capsule (this rootGlass); L3 = crisp tab icons in their slots
                                // (contentView); L4 = this selection lens ABOVE the capsule,
                                // sampling L2 + L3 (the capsule glass and the icon under it) via
                                // its own parent's rendered draw — NEVER L1. QWEA0's BackdropCapture
                                // hides only the droplet while capturing its direct parent.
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
                    modifier = Modifier.fillMaxSize(),
                )

                // Purely visual subtle halo overlay kept outside rootGlass so droplet capture never self-samples it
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

                // Touch & semantics overlay matching untouched TabBarPhysics
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val d = density.density
                                tabPhysics.pointerDown(down.position.x.toDouble() / d, down.position.y.toDouble() / d, clockSec)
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
                                        val chosenIdx = tabPhysics.pointerUp(clockSec)
                                        val chosenTab = tabs[chosenIdx]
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
