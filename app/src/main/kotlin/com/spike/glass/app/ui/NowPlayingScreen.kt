package com.spike.glass.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.spike.glass.app.data.AppSettingsState
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.LyricsCatalog
import com.spike.glass.app.data.Song
import com.spike.glass.app.glass.AnimatedHaloSurface
import com.spike.glass.app.glass.BatterySafeLiquidGlassView
import com.spike.glass.app.glass.HaloFrameStepper
import com.spike.glass.app.glass.LiquidumGlassButton
import com.spike.glass.app.glass.LiquidumPressIconButton
import com.spike.glass.app.glass.LocalGlassBackdrop
import com.spike.glass.app.glass.LocalGlassThemeEnv
import com.spike.glass.app.glass.Qwea0GlassConfigs
import com.spike.glass.app.glass.strictIconInk
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.player.AudioPlaybackController
import com.spike.glass.design.player.PauseColorMath
import com.spike.glass.design.player.PlaybackRateMath
import com.spike.glass.design.player.PlaybackTimeFormat
import com.spike.glass.design.physics.GlassPressPhysics
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.AppColorTokens
import com.spike.glass.design.tokens.ArtworkScrimTokens
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.LyricsAnimStyle
import com.spike.glass.design.tokens.RepeatMode
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pause-gradient ease duration (`§4`). The prompt mandates an ease but states no duration —
 * 450 ms is a CHOSEN constant, flagged as such; `FastOutSlowInEasing` is the standard ease.
 */
private const val NP_PAUSE_EASE_MS = 450

/** `§4`: eases one gradient palette colour toward dark monochrome as the pause factor rises. */
private fun Color.pauseAdjusted(factor: Float, pausedBrightness: Float = PauseColorMath.PAUSED_BRIGHTNESS): Color =
    if (factor <= 0f) this else Color(PauseColorMath.monoDarkenArgb(toArgb().toLong() and 0xFFFFFFFFL, factor, pausedBrightness).toInt())

enum class NowPlayingSheet {
    NONE,
    QUEUE,
    SLEEP_TIMER,
    AUDIO_SETTINGS,
    LYRICS_OPTIONS,
}

/**
 * Layer 0 (`backdropContentView`) backdrop & artwork/lyrics stage for Now Playing so that
 * Layer 1 (`glassOverlayView`) QWEA0 glass controls refract live Halo or static cover-palette
 * gradient cleanly (`KNOWN-BUGS.md` §18).
 *
 * - Cover present (`!showLyrics`): static blur-free vertical gradient from cover palette + sharp rounded square cover.
 * - Coverless or Lyrics open: animated `HALO_AGSL` (`<= 128px` render buffer, pauses when not playing/foreground).
 */
private fun rectRelativeToRoot(childWindow: Rect?, rootWindow: Rect?): Rect? {
    if (childWindow == null || rootWindow == null || rootWindow.width <= 0f || rootWindow.height <= 0f) return null
    return Rect(
        left = childWindow.left - rootWindow.left,
        top = childWindow.top - rootWindow.top,
        right = childWindow.right - rootWindow.left,
        bottom = childWindow.bottom - rootWindow.top,
    )
}

private fun Modifier.nowPlayingCapsuleMorph(
    progress: Float,
    startBoundsInRoot: Rect?,
    cornerShapes: List<RoundedCornerShape>,
): Modifier = graphicsLayer {
    val p = progress.coerceIn(0f, 1f)
    val start = startBoundsInRoot
    if (start != null && size.width > 0f && size.height > 0f) {
        val startScaleX = (start.width / size.width).coerceIn(0.01f, 1f)
        val startScaleY = (start.height / size.height).coerceIn(0.01f, 1f)
        scaleX = startScaleX + (1f - startScaleX) * p
        scaleY = startScaleY + (1f - startScaleY) * p
        translationX = (start.center.x - size.width / 2f) * (1f - p)
        translationY = (start.center.y - size.height / 2f) * (1f - p)
        val maxCornerIndex = (cornerShapes.size - 1).coerceAtLeast(0)
        val roundedCornerIndex = (maxCornerIndex * (1f - p)).roundToInt().coerceIn(0, maxCornerIndex)
        shape = cornerShapes[roundedCornerIndex]
        clip = true
    } else {
        translationY = (1f - p) * size.height
    }
    alpha = p
}

@Composable
fun NowPlayingBackdropLayer(
    song: Song,
    resolvedCoverIndex: Int?,
    showLyrics: Boolean,
    player: AudioPlaybackController,
    settings: AppSettingsState,
    reduceMotion: Boolean,
    tokens: AppColorTokens,
    transitionProgress: Float,
    miniPlayerBoundsWindow: Rect?,
    onArtworkBoundsChanged: (Rect) -> Unit,
) {
    val backdrop = LocalGlassBackdrop.current
    val themeEnv = LocalGlassThemeEnv.current
    val isDark = themeEnv?.appearanceSnapshot?.isDark ?: true
    val isForeground = backdrop?.isForeground != false
    val isPlaying = player.playbackState == PlaybackUiState.PLAYING

    val coverSrc = remember(song.id, resolvedCoverIndex, settings.songCoverOverrides) {
        CoverLoader.resolvedCoverSource(song, settings.songCoverOverrides).let { src ->
            if (resolvedCoverIndex != null) src.copy(coverIndex = resolvedCoverIndex) else src
        }
    }
    val coverBitmap = CoverLoader.rememberCoverBitmap(coverSrc, 768)
    val coverPalette = CoverLoader.rememberCoverPalette(coverSrc, coverBitmap != null)
    val showHaloBackdrop = showLyrics || coverBitmap == null

    // §4: ONE animated factor at rest when finished — pause eases ONLY the gradient palette
    // colours to dark monochrome and resume eases them back. No overlay exists above the
    // cover/text/icons/capsule; the gradient itself is never removed.
    val pauseFactor by animateFloatAsState(
        targetValue = if (isPlaying) 0f else 1f,
        animationSpec = tween(durationMillis = NP_PAUSE_EASE_MS, easing = FastOutSlowInEasing),
        label = "npPauseFade",
    )

    val animateHalo = showHaloBackdrop && isPlaying && !reduceMotion && isForeground && transitionProgress > 0.001f
    DisposableEffect(backdrop, animateHalo) {
        val endMotion = if (animateHalo) backdrop?.beginAnimationMotion() else null
        onDispose { endMotion?.invoke() }
    }

    HaloFrameStepper(
        active = showHaloBackdrop && isForeground && transitionProgress > 0.001f,
        player = player,
        reduceMotion = reduceMotion,
        onTicked = { backdrop?.invalidateAllGlassViews() },
    )

    val bgBase = Color(tokens.backgroundArgb)
    val strictInk = strictIconInk(isDark)
    val textInk = strictInk
    val subtextInk = strictInk.copy(alpha = 0.72f)
    val accent = Color(tokens.accentArgb)

    var rootBoundsWindow by remember { mutableStateOf<Rect?>(null) }
    val cornerSteps = remember {
        listOf(
            RoundedCornerShape(percent = 50), RoundedCornerShape(percent = 50),
            RoundedCornerShape(percent = 40), RoundedCornerShape(percent = 30),
            RoundedCornerShape(percent = 22), RoundedCornerShape(percent = 15),
            RoundedCornerShape(percent = 9), RoundedCornerShape(percent = 4), RoundedCornerShape(0.dp),
        )
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootBoundsWindow = it.boundsInWindow() },
    ) {
        val miniPlayerBoundsInRoot = rectRelativeToRoot(miniPlayerBoundsWindow, rootBoundsWindow)
        val shapeProgress = transitionProgress.coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nowPlayingCapsuleMorph(shapeProgress, miniPlayerBoundsInRoot, cornerSteps)
                .background(bgBase),
        ) {
        if (!showHaloBackdrop && coverBitmap != null && coverPalette != null) {
            val paletteTuning = settings.gradientTuning.coverPalette
            val topColor = (paletteTuning.topColorOverride?.let { Color(it.toInt()) } ?: lerp(Color(coverPalette.second), bgBase, if (isDark) paletteTuning.topMixDark else paletteTuning.topMixLight)).pauseAdjusted(pauseFactor, paletteTuning.pausedBrightness)
            val midColor = (paletteTuning.middleColorOverride?.let { Color(it.toInt()) } ?: lerp(Color(coverPalette.first), bgBase, if (isDark) paletteTuning.middleMixDark else paletteTuning.middleMixLight)).pauseAdjusted(pauseFactor, paletteTuning.pausedBrightness)
            val bottomColor = (paletteTuning.bottomColorOverride?.let { Color(it.toInt()) } ?: lerp(Color(coverPalette.third), bgBase, if (isDark) paletteTuning.bottomMixDark else paletteTuning.bottomMixLight)).pauseAdjusted(pauseFactor, paletteTuning.pausedBrightness)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TunedLinearBrush(
                        colors = listOf(topColor, midColor, bottomColor),
                        stops = listOf(paletteTuning.topPosition, paletteTuning.middlePosition, paletteTuning.bottomPosition),
                        startX = 0.5f, startY = paletteTuning.startY,
                        endX = 0.5f, endY = paletteTuning.endY,
                    )),
            )
        } else {
            AnimatedHaloSurface(
                phase = player.haloPhase,
                brightness = player.bassBrightnessMultiplier,
                bassLift = player.bassEnergyNormalized,
                reduceMotion = reduceMotion,
                pauseFactor = pauseFactor,
                tuning = settings.gradientTuning.nowPlayingBackdrop,
                maxBufferPx = 128,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Protective contrast scrim for top artist/title & bottom capsule legibility matching active theme
        val scrimTuning = settings.gradientTuning.nowPlayingScrim
        val topScrimBase = (if (isDark) scrimTuning.darkTopColorOverride else scrimTuning.lightTopColorOverride)?.let { Color(it.toInt()) }
            ?: if (isDark) Color(ArtworkScrimTokens.SCRIM_TOP_ARGB) else bgBase
        val bottomScrimBase = (if (isDark) scrimTuning.darkBottomColorOverride else scrimTuning.lightBottomColorOverride)?.let { Color(it.toInt()) }
            ?: if (isDark) Color(ArtworkScrimTokens.SCRIM_BOTTOM_ARGB) else bgBase
        val topAlpha = when { isDark && showHaloBackdrop -> scrimTuning.darkTopHaloAlpha; isDark -> scrimTuning.darkTopCoverAlpha; showHaloBackdrop -> scrimTuning.lightTopHaloAlpha; else -> scrimTuning.lightTopCoverAlpha }
        val bottomAlpha = when { isDark && showHaloBackdrop -> scrimTuning.darkBottomHaloAlpha; isDark -> scrimTuning.darkBottomCoverAlpha; showHaloBackdrop -> scrimTuning.lightBottomHaloAlpha; else -> scrimTuning.lightBottomCoverAlpha }
        val topScrim = topScrimBase.copy(alpha = topAlpha)
        val bottomScrim = bottomScrimBase.copy(alpha = bottomAlpha)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(TunedLinearBrush(
                    colors = listOf(topScrim, Color(scrimTuning.middleColorArgb.toInt()), bottomScrim),
                    stops = listOf(scrimTuning.topPosition, scrimTuning.middlePosition, scrimTuning.bottomPosition),
                    startX = 0.5f, startY = scrimTuning.startY,
                    endX = 0.5f, endY = scrimTuning.endY,
                )),
        )

        // Centered 88%-width artwork card OR synced lyrics stage between top header and bottom capsule
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 84.dp, bottom = 278.dp),
        ) {
            if (showLyrics) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .fillMaxSize()
                        .onGloballyPositioned { onArtworkBoundsChanged(it.boundsInWindow()) },
                ) {
                    AnimatedHaloSurface(
                        phase = player.haloPhase,
                        brightness = player.bassBrightnessMultiplier,
                        bassLift = player.bassEnergyNormalized,
                        reduceMotion = reduceMotion,
                        pauseFactor = pauseFactor,
                        tuning = settings.gradientTuning.nowPlayingArtwork,
                        maxBufferPx = 128,
                        modifier = Modifier.fillMaxSize(),
                    )
                    SyncedLyricsStage(
                        song = song,
                        positionMsProvider = { player.positionMs },
                        fontScale = settings.lyricsFontScale,
                        animStyle = LyricsAnimStyle.fromId(settings.lyricsAnimStyleId),
                        reduceMotion = reduceMotion,
                        isDark = isDark,
                        accent = accent,
                        textColor = textInk,
                        subtextColor = subtextInk,
                        onSeekTo = { player.seekTo(it) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                val cardSideDp = min(maxWidth.value * 0.88f, maxHeight.value)
                Box(
                    modifier = Modifier
                        .size(cardSideDp.dp)
                        .aspectRatio(1f)
                        .onGloballyPositioned { onArtworkBoundsChanged(it.boundsInWindow()) }
                        .shadow(
                            elevation = 16.dp,
                            shape = RoundedCornerShape(22.dp),
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.18f),
                            spotColor = Color.Black.copy(alpha = if (isDark) 0.50f else 0.22f),
                        )
                        .clip(RoundedCornerShape(22.dp))
                        .border(
                            width = 0.75.dp,
                            color = strictInk.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(22.dp),
                        ),
                ) {
                    if (coverBitmap != null) {
                        Image(
                            bitmap = coverBitmap,
                            contentDescription = song.album,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        AnimatedHaloSurface(
                            phase = player.haloPhase,
                            brightness = player.bassBrightnessMultiplier,
                            bassLift = player.bassEnergyNormalized,
                            reduceMotion = reduceMotion,
                            pauseFactor = pauseFactor,
                            tuning = settings.gradientTuning.nowPlayingArtwork,
                            maxBufferPx = 128,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
    }
}

/**
 * Layer 1 (`glassOverlayView`) Now Playing chrome matching reference layout (`IMG_20261210_023205.jpg`
 * & `IMG_20261210_030156.jpg`):
 * - Top-left `CLEAR` Exit circle + top-center Artist & Title
 * - 88%-width `REGULAR` QWEA0 glass capsule: optional synced lyric line, top-right Heart,
 *   flanking-times Seekbar, 5 non-disc transport buttons (Shuffle, Prev, Play/Pause, Next, Repeat)
 * - Bottom-left `CLEAR` Lyrics circle + bottom-right `CLEAR` Music Settings circle
 */
@Composable
fun NowPlayingGlassOverlay(
    song: Song,
    resolvedTitle: String,
    resolvedArtist: String,
    isFavorite: Boolean,
    showLyrics: Boolean,
    onToggleLyrics: () -> Unit,
    onOpenSheet: (NowPlayingSheet) -> Unit,
    player: AudioPlaybackController,
    reduceMotion: Boolean,
    tokens: AppColorTokens,
    transitionProgress: Float,
    artworkBoundsWindow: Rect?,
    onCollapse: () -> Unit,
    onDragProgress: (Float) -> Unit,
    onDragDismiss: () -> Unit,
    onDragCancel: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val density = LocalDensity.current
    val latestTransitionProgress by rememberUpdatedState(transitionProgress)
    val latestOnDragProgress by rememberUpdatedState(onDragProgress)
    val latestOnDragDismiss by rememberUpdatedState(onDragDismiss)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)
    val latestArtworkBoundsWindow by rememberUpdatedState(artworkBoundsWindow)
    var overlayBoundsWindow by remember { mutableStateOf<Rect?>(null) }
    val font = LocalAppFontFamily.current
    val backdrop = LocalGlassBackdrop.current
    val themeEnv = LocalGlassThemeEnv.current
    val reduceTransparency = themeEnv?.reduceTransparency ?: false
    val isDark = themeEnv?.appearanceSnapshot?.isDark ?: true

    val strictInk = strictIconInk(isDark)
    val primaryInk = strictInk
    val secondaryInk = strictInk.copy(alpha = 0.74f)

    val isPlaying = player.playbackState == PlaybackUiState.PLAYING
    var scrubbingProgress by remember { mutableStateOf<Float?>(null) }

    val lyricsLines = LyricsCatalog.rememberLinesFor(song)
    val activeLyricIndex by remember(lyricsLines) {
        derivedStateOf { LyricsCatalog.activeLineIndex(lyricsLines, player.positionMs) }
    }
    val activeLyricLine = if (lyricsLines.isNotEmpty()) {
        lyricsLines.getOrNull(activeLyricIndex.coerceAtLeast(0))?.text
    } else {
        null
    }

    // Liquidum `_BarMotion` emerge spring for the 3 CLEAR glass buttons (top-left Exit, bottom-left Lyrics, bottom-right Music Settings)
    val clearButtonsScale by animateFloatAsState(
        targetValue = if (transitionProgress > 0.25f) 1f else 0.2f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.7f, stiffness = 400f),
        label = "npClearScale",
    )
    val clearButtonsAlpha by animateFloatAsState(
        targetValue = if (transitionProgress > 0.25f) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.91f, stiffness = 182f),
        label = "npClearAlpha",
    )

    // Liquidum `GlassPressPhysics` on the Now Playing REGULAR capsule
    val capsulePress = remember { GlassPressPhysics(360.0, 210.0) }
    capsulePress.reduceMotion = reduceMotion
    var capsuleTicker by remember { mutableStateOf(false) }
    var capsuleTick by remember { mutableIntStateOf(0) }
    var capsuleHeightPx by remember { mutableIntStateOf(0) }
    var npCapsuleGlassRef by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }

    DisposableEffect(backdrop, npCapsuleGlassRef) {
        val view = npCapsuleGlassRef
        if (backdrop != null && view != null) {
            backdrop.registerGlassView(view)
        }
        onDispose {
            if (backdrop != null && view != null) {
                backdrop.unregisterGlassView(view)
            }
        }
    }

    DisposableEffect(backdrop, capsuleTicker) {
        val endMotion = if (capsuleTicker) backdrop?.beginAnimationMotion() else null
        onDispose { endMotion?.invoke() }
    }

    LaunchedEffect(capsuleTicker) {
        if (!capsuleTicker) return@LaunchedEffect
        var lastNs = 0L
        while (capsuleTicker) {
            withFrameNanos { ns ->
                val dt = if (lastNs == 0L) 1.0 / 60.0 else ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                lastNs = ns
                val active = capsulePress.tick(dt)
                capsuleTick++
                if (!active) {
                    capsuleTicker = false
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { overlayBoundsWindow = it.boundsInWindow() }
            .pointerInput(Unit) {
                awaitEachGesture {
                    if (latestTransitionProgress < 0.95f) return@awaitEachGesture
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val topSafePx = 88.dp.toPx()
                    val bottomSafePx = 278.dp.toPx()
                    if (down.position.y < topSafePx || down.position.y > size.height - bottomSafePx) {
                        return@awaitEachGesture
                    }
                    val overlayBounds = overlayBoundsWindow ?: return@awaitEachGesture
                    val artworkBounds = latestArtworkBoundsWindow ?: return@awaitEachGesture
                    val downInWindow = Offset(
                        x = overlayBounds.left + down.position.x,
                        y = overlayBounds.top + down.position.y,
                    )
                    if (artworkBounds.contains(downInWindow)) return@awaitEachGesture

                    var lastY = down.position.y
                    var lastTime = down.uptimeMillis
                    var totalDownPx = 0f
                    var velocityPxPerMs = 0f
                    var dragging = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val dy = change.position.y - lastY
                        val elapsedMs = (change.uptimeMillis - lastTime).coerceAtLeast(1L)
                        if (!change.isConsumed && dy > 0f) {
                            totalDownPx += dy
                            velocityPxPerMs = dy / elapsedMs
                            if (dragging || totalDownPx > viewConfiguration.touchSlop) {
                                dragging = true
                                change.consume()
                                latestOnDragProgress((totalDownPx / size.height).coerceIn(0f, 1f))
                            }
                        } else if (dy < 0f && dragging) {
                            totalDownPx = (totalDownPx + dy).coerceAtLeast(0f)
                            velocityPxPerMs = dy / elapsedMs
                            change.consume()
                            latestOnDragProgress((totalDownPx / size.height).coerceIn(0f, 1f))
                        }
                        lastY = change.position.y
                        lastTime = change.uptimeMillis
                    }
                    if (dragging) {
                        val dismissByDistance = totalDownPx >= size.height * 0.15f
                        val dismissByVelocity = velocityPxPerMs >= 0.9f * density.density
                        if (dismissByDistance || dismissByVelocity) latestOnDragDismiss() else latestOnDragCancel()
                    }
                }
            }
            .graphicsLayer {
                translationY = (1f - transitionProgress) * size.height
                alpha = transitionProgress.coerceIn(0f, 1f)
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 1. Top Region: White Circle (`Exit` CLEAR) + Purple/Blue Ovals (Artist & Title centered)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .graphicsLayer {
                        scaleX = clearButtonsScale
                        scaleY = clearButtonsScale
                        alpha = clearButtonsAlpha.coerceIn(0f, 1f)
                    },
            ) {
                LiquidumGlassButton(
                    icon = AppIcons.ChevronDown,
                    contentDescription = "Exit Now Playing",
                    buttonWidth = 48.dp,
                    buttonHeight = 48.dp,
                    iconSize = 20.dp,
                    tintOverride = strictInk,
                    onClick = onCollapse,
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 58.dp),
            ) {
                BasicText(
                    text = resolvedArtist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = font,
                        color = secondaryInk,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                BasicText(
                    text = resolvedTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = font,
                        color = primaryInk,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // 2. Middle-Bottom 88% Width REGULAR QWEA0 Glass Capsule
        @Suppress("UNUSED_VARIABLE")
        val cTick = capsuleTick
        @Suppress("UNUSED_VARIABLE")
        val sceneVer = backdrop?.sceneDrawTick?.intValue ?: 0
        val pxPerDp = density.density
        val pressSx = capsulePress.scaleX
        val pressSy = capsulePress.scaleY
        val pressDx = capsulePress.driftXDp * pxPerDp
        val pressDy = capsulePress.driftYDp * pxPerDp

        Box(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .onSizeChanged {
                    capsuleHeightPx = it.height
                    capsulePress.setSize((it.width / pxPerDp).toDouble(), (it.height / pxPerDp).toDouble())
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val d = density.density
                        capsulePress.pointerDown(down.position.x.toDouble() / d, down.position.y.toDouble() / d)
                        capsuleTicker = true
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                capsulePress.pointerUp()
                                break
                            } else {
                                capsulePress.pointerMove(
                                    change.position.x.toDouble() / d,
                                    change.position.y.toDouble() / d,
                                )
                            }
                        }
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = pressSx
                        scaleY = pressSy
                        translationX = pressDx
                        translationY = pressDy
                    }
                    .shadow(
                        elevation = 14.dp,
                        shape = RoundedCornerShape(28.dp),
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = if (isDark) 0.34f else 0.16f),
                        spotColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.22f),
                    ),
            )

            AndroidView(
                factory = { ctx ->
                    BatterySafeLiquidGlassView(ctx).also { npCapsuleGlassRef = it }
                },
                update = { glassView ->
                    npCapsuleGlassRef = glassView
                    val cfg = Qwea0GlassConfigs.configKey(
                        shortSidePx = capsuleHeightPx.toFloat().coerceAtLeast(120f),
                        isDark = isDark,
                        reduceTransparency = reduceTransparency,
                        isForeground = backdrop?.isForeground ?: true,
                        isDynamic = backdrop?.isDynamicActive ?: false,
                        backdropSource = backdrop?.backdropView,
                    )
                    if (glassView.appliedConfigKey != cfg) {
                        glassView.appliedConfigKey = cfg
                        Qwea0GlassConfigs.applyRegularCapsule(
                            view = glassView,
                            shortSidePx = capsuleHeightPx.toFloat().coerceAtLeast(120f),
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            isForeground = backdrop?.isForeground ?: true,
                            isDynamic = backdrop?.isDynamicActive ?: false,
                            backdropSource = backdrop?.backdropView,
                        )
                        glassView.cornerRadius = 28f * pxPerDp
                        glassView.invalidate()
                    }
                    glassView.scaleX = pressSx
                    glassView.scaleY = pressSy
                    glassView.translationX = pressDx
                    glassView.translationY = pressDy
                },
                modifier = Modifier.matchParentSize(),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = pressSx
                        scaleY = pressSy
                        translationX = pressDx
                        translationY = pressDy
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                // Capsule Top Row: Teal oval (optional centered synced lyric line) + Yellow circle (Heart top-right)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 44.dp),
                ) {
                    if (activeLyricLine != null) {
                        // §5 compact real lyric: current line only, small, never multi-line fill.
                        BasicText(
                            text = activeLyricLine,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = font,
                                color = primaryInk,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                lineHeight = 15.sp,
                            ),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 46.dp),
                        )
                    }
                    Box(modifier = Modifier.align(Alignment.TopEnd)) {
                        LiquidumGlassButton(
                            icon = if (isFavorite) AppIcons.Heart else AppIcons.HeartOutline,
                            contentDescription = if (isFavorite) "Unlike" else "Like",
                            buttonWidth = 48.dp,
                            buttonHeight = 48.dp,
                            iconSize = 20.dp,
                            tintOverride = strictInk.copy(alpha = if (isFavorite) 1f else 0.70f),
                            onClick = onToggleFavorite,
                        )
                    }
                }

                // Capsule Middle Row: Flanking elapsed time | Interactive Seekbar | Duration
                val durationMs = player.durationMs.coerceAtLeast(1L)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    NowPlayingElapsedTimeText(
                        durationMs = durationMs,
                        scrubbingProgress = scrubbingProgress,
                        positionSecondsProvider = { player.positionMs / 1000L },
                        color = secondaryInk,
                        modifier = Modifier.widthIn(min = 42.dp),
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                            .padding(horizontal = 8.dp)
                            .pointerInput(durationMs) {
                                detectTapGestures { offset ->
                                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    player.seekTo((frac * durationMs).toLong())
                                }
                            }
                            .pointerInput(durationMs) {
                                detectHorizontalDragGestures(
                                    onDragStart = { offset ->
                                        scrubbingProgress = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        scrubbingProgress = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    },
                                    onDragEnd = {
                                        scrubbingProgress?.let { frac -> player.seekTo((frac * durationMs).toLong()) }
                                        scrubbingProgress = null
                                    },
                                    onDragCancel = {
                                        scrubbingProgress = null
                                    },
                                )
                            },
                    ) {
                        Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
                            val liveProgress = (player.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                            val shownProgress = scrubbingProgress ?: liveProgress
                            val trackY = size.height * 0.5f
                            val trackH = 4.dp.toPx()
                            drawRoundRect(
                                color = primaryInk.copy(alpha = 0.28f),
                                topLeft = Offset(0f, trackY - trackH * 0.5f),
                                size = Size(size.width, trackH),
                                cornerRadius = CornerRadius(trackH * 0.5f),
                            )
                            val activeW = size.width * shownProgress
                            drawRoundRect(
                                color = primaryInk,
                                topLeft = Offset(0f, trackY - trackH * 0.5f),
                                size = Size(activeW, trackH),
                                cornerRadius = CornerRadius(trackH * 0.5f),
                            )
                            val thumbR = if (scrubbingProgress != null) 6.5.dp.toPx() else 4.5.dp.toPx()
                            drawCircle(
                                color = primaryInk,
                                radius = thumbR,
                                center = Offset(
                                    activeW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR)),
                                    trackY,
                                ),
                            )
                        }
                    }
                    BasicText(
                        text = PlaybackTimeFormat.formatDurationMs(durationMs),
                        style = TextStyle(
                            fontFamily = font,
                            color = secondaryInk,
                            fontSize = 12.sp,
                            textAlign = TextAlign.End,
                        ),
                        modifier = Modifier.widthIn(min = 42.dp),
                    )
                }

                // Capsule Bottom Row: 5 glass-less transport icons (Red=Shuffle, Prev, Play/Pause, Next, Orange=Repeat)
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TransportStateDotSlot(active = player.shuffleEnabled, dotColor = strictInk) {
                        LiquidumGlassButton(
                            icon = AppIcons.Shuffle,
                            contentDescription = if (player.shuffleEnabled) "Shuffle on" else "Shuffle off",
                            buttonWidth = 48.dp,
                            buttonHeight = 48.dp,
                            iconSize = 20.dp,
                            tintOverride = strictInk.copy(alpha = if (player.shuffleEnabled) 1f else 0.58f),
                            onClick = { player.shuffleEnabled = !player.shuffleEnabled },
                        )
                    }
                    LiquidumPressIconButton(
                        icon = AppIcons.Previous,
                        contentDescription = "Previous track",
                        buttonWidth = 50.dp,
                        buttonHeight = 48.dp,
                        iconSize = 24.dp,
                        tintOverride = strictInk,
                        onClick = { player.skipPrevious() },
                    )
                    LiquidumPressIconButton(
                        icon = if (isPlaying) AppIcons.Pause else AppIcons.Play,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        buttonWidth = 56.dp,
                        buttonHeight = 52.dp,
                        iconSize = 28.dp,
                        tintOverride = strictInk,
                        onClick = { player.togglePlayPause() },
                    )
                    LiquidumPressIconButton(
                        icon = AppIcons.Next,
                        contentDescription = "Next track",
                        buttonWidth = 50.dp,
                        buttonHeight = 48.dp,
                        iconSize = 24.dp,
                        tintOverride = strictInk,
                        onClick = { player.skipNext() },
                    )
                    TransportStateDotSlot(
                        active = player.repeatMode != RepeatMode.OFF,
                        label = if (player.repeatMode == RepeatMode.ONE) "1" else null,
                        dotColor = strictInk,
                    ) {
                        LiquidumGlassButton(
                            icon = AppIcons.Repeat,
                            contentDescription = when (player.repeatMode) {
                                RepeatMode.OFF -> "Repeat off"
                                RepeatMode.ALL -> "Repeat all"
                                RepeatMode.ONE -> "Repeat one"
                            },
                            buttonWidth = 48.dp,
                            buttonHeight = 48.dp,
                            iconSize = 20.dp,
                            tintOverride = strictInk.copy(alpha = if (player.repeatMode != RepeatMode.OFF) 1f else 0.58f),
                            onClick = { player.repeatMode = player.repeatMode.next() },
                        )
                    }
                }
            }
        }

        // 3. Bottom Corner CLEAR Glass Buttons: Green circle (Lyrics) & Pink circle (Music Settings)
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp)
                .graphicsLayer {
                    scaleX = clearButtonsScale
                    scaleY = clearButtonsScale
                    alpha = clearButtonsAlpha.coerceIn(0f, 1f)
                },
        ) {
            LiquidumGlassButton(
                icon = AppIcons.Lyrics,
                contentDescription = if (showLyrics) "Hide lyrics" else "Show lyrics",
                buttonWidth = 50.dp,
                buttonHeight = 50.dp,
                iconSize = 20.dp,
                tintOverride = strictInk.copy(alpha = if (showLyrics) 1f else 0.85f),
                onClick = onToggleLyrics,
            )
            LiquidumGlassButton(
                icon = AppIcons.Settings,
                contentDescription = "Music Settings",
                buttonWidth = 50.dp,
                buttonHeight = 50.dp,
                iconSize = 20.dp,
                tintOverride = strictInk,
                onClick = { onOpenSheet(NowPlayingSheet.AUDIO_SETTINGS) },
            )
        }
    }
}

@Composable
private fun TransportStateDotSlot(
    active: Boolean,
    dotColor: Color,
    label: String? = null,
    content: @Composable () -> Unit,
) {
    val font = LocalAppFontFamily.current
    Box(contentAlignment = Alignment.BottomCenter) {
        content()
        if (active) {
            if (label != null) {
                BasicText(
                    text = label,
                    style = TextStyle(
                        fontFamily = font,
                        color = dotColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
        }
    }
}

@Composable
fun NowPlayingSheetHost(
    activeSheet: NowPlayingSheet,
    currentSong: Song?,
    player: AudioPlaybackController,
    settings: AppSettingsState,
    tokens: AppColorTokens,
    onSetSpeed: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onSetEqBands: (List<Float>) -> Unit,
    onSetLyricsFontScale: (Float) -> Unit,
    onSetLyricsAnimStyle: (String) -> Unit,
    onSetGradientTuning: (com.spike.glass.design.player.GradientTuningSettings) -> Unit,
    onSaveSongTags: (songId: Int, title: String, artist: String) -> Unit,
    onResetSongTags: (songId: Int) -> Unit,
    onOpenChangeCover: (Song) -> Unit,
    onSwitchSheet: (NowPlayingSheet) -> Unit,
    onDismiss: () -> Unit,
) {
    when (activeSheet) {
        NowPlayingSheet.NONE -> Unit
        NowPlayingSheet.QUEUE -> NowPlayingQueueSheet(
            player = player,
            coverOverrides = settings.songCoverOverrides,
            tokens = tokens,
            onDismiss = onDismiss,
        )
        NowPlayingSheet.SLEEP_TIMER -> NowPlayingSleepSheet(
            player = player,
            tokens = tokens,
            onDismiss = onDismiss,
        )
        NowPlayingSheet.LYRICS_OPTIONS -> LyricsOptionsSheet(
            fontScale = settings.lyricsFontScale,
            animStyleId = settings.lyricsAnimStyleId,
            tokens = tokens,
            onSetFontScale = onSetLyricsFontScale,
            onSetAnimStyle = onSetLyricsAnimStyle,
            onDismiss = onDismiss,
        )
        NowPlayingSheet.AUDIO_SETTINGS -> NowPlayingMusicSettingsSheet(
            song = currentSong,
            queueCount = player.queue.size,
            settings = settings,
            tokens = tokens,
            onSetSpeed = onSetSpeed,
            onSetPitch = onSetPitch,
            onSetEqEnabled = onSetEqEnabled,
            onSetEqBands = onSetEqBands,
            onSetGradientTuning = onSetGradientTuning,
            onSaveSongTags = onSaveSongTags,
            onResetSongTags = onResetSongTags,
            onOpenChangeCover = { song ->
                onDismiss()
                onOpenChangeCover(song)
            },
            onOpenQueue = { onSwitchSheet(NowPlayingSheet.QUEUE) },
            onOpenSleepTimer = { onSwitchSheet(NowPlayingSheet.SLEEP_TIMER) },
            onOpenLyricsOptions = { onSwitchSheet(NowPlayingSheet.LYRICS_OPTIONS) },
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun NowPlayingElapsedTimeText(
    durationMs: Long,
    scrubbingProgress: Float?,
    positionSecondsProvider: () -> Long,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val font = LocalAppFontFamily.current
    val currentSec by remember(durationMs) { derivedStateOf { positionSecondsProvider() } }
    val shownMs = if (scrubbingProgress != null) {
        (scrubbingProgress * durationMs).toLong()
    } else {
        (currentSec * 1000L).coerceAtMost(durationMs)
    }
    BasicText(
        text = PlaybackTimeFormat.formatDurationMs(shownMs),
        style = TextStyle(fontFamily = font, color = color, fontSize = 12.sp),
        modifier = modifier,
    )
}

@Composable
private fun SyncedLyricsStage(
    song: Song,
    positionMsProvider: () -> Long,
    fontScale: Float,
    animStyle: LyricsAnimStyle,
    reduceMotion: Boolean,
    isDark: Boolean,
    accent: Color,
    textColor: Color,
    subtextColor: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val font = LocalAppFontFamily.current
    val lines = LyricsCatalog.rememberLinesFor(song)
    val activeIdx by remember(lines) {
        derivedStateOf { LyricsCatalog.activeLineIndex(lines, positionMsProvider()) }
    }
    val listState = rememberLazyListState()

    LaunchedEffect(activeIdx, animStyle, reduceMotion) {
        if (activeIdx >= 0) {
            val target = (activeIdx - 2).coerceAtLeast(0)
            if (reduceMotion || animStyle == LyricsAnimStyle.LINE_SNAP || animStyle == LyricsAnimStyle.MINIMAL) {
                listState.scrollToItem(target)
            } else {
                listState.animateScrollToItem(target)
            }
        }
    }

    val lyricsSurface = if (isDark) {
        Color(ArtworkScrimTokens.LYRICS_SCRIM_ARGB)
    } else {
        Color.White.copy(alpha = 0.56f)
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
            .background(lyricsSurface)
            .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_MD_DP.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(lines, key = { idx, _ -> idx }) { idx, line ->
            val isActive = idx == activeIdx
            val targetAlpha = when {
                isActive -> 1f
                animStyle == LyricsAnimStyle.MINIMAL -> 0.84f
                idx < activeIdx -> 0.72f
                else -> 0.86f
            }
            val animAlpha by animateFloatAsState(
                targetValue = targetAlpha,
                animationSpec = tween(durationMillis = if (reduceMotion) 0 else 220),
                label = "lyricAlpha",
            )
            val baseSp = if (isActive) 22f * fontScale else 17f * fontScale

            BasicText(
                text = line.text,
                style = TextStyle(
                    fontFamily = font,
                    color = if (isActive) textColor else subtextColor,
                    fontSize = baseSp.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    lineHeight = (baseSp * 1.3f).sp,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(animAlpha)
                    .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                    .clip(RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                    .clickable { onSeekTo(line.timeMs) }
                    .padding(vertical = 4.dp, horizontal = 6.dp),
            )
        }
    }
}

@Composable
private fun NowPlayingQueueSheet(
    player: AudioPlaybackController,
    coverOverrides: Map<Int, Int>,
    tokens: AppColorTokens,
    onDismiss: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val isDark = LocalGlassThemeEnv.current?.appearanceSnapshot?.isDark ?: false
    val iconInk = strictIconInk(isDark)
    val surface = Color(tokens.surfaceElevatedArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val destructive = Color(tokens.destructiveArgb)
    val divider = Color(tokens.dividerArgb)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(ArtworkScrimTokens.MODAL_DIM_ARGB))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxSize(0.78f)
                .navigationBarsPadding()
                .padding(DesignTokens.SPACE_MD_DP.dp)
                .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .background(surface)
                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .clickable(enabled = false) {}
                .padding(DesignTokens.SPACE_MD_DP.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                BasicText(
                    text = "Playing Queue (${player.queue.size})",
                    style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                PrimaryActionPill(
                    label = "Clear",
                    container = Color(tokens.surfaceArgb),
                    contentColor = destructive,
                    onClick = {
                        player.stopAndClear()
                        onDismiss()
                    },
                )
            }
            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_DP.dp))
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(player.queue, key = { idx, s -> "q_${idx}_${s.id}" }) { idx, item ->
                    val isCur = idx == player.currentIndex
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .clickable { player.playQueue(player.queue.toList(), idx) }
                            .padding(vertical = 4.dp),
                    ) {
                        SongArtworkBox(
                            songId = item.id,
                            coverIndex = CoverLoader.resolvedCoverIndex(item, coverOverrides),
                            size = 44.dp,
                            cornerRadius = 8.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            BasicText(
                                text = item.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    fontFamily = font,
                                    color = if (isCur) accent else textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = if (isCur) FontWeight.Bold else FontWeight.Medium,
                                ),
                            )
                            BasicText(
                                text = item.artist,
                                maxLines = 1,
                                style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 12.sp),
                            )
                        }
                        if (idx > 0) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable { player.moveQueueItem(idx, idx - 1) },
                            ) {
                                Image(
                                    imageVector = AppIcons.ChevronLeft,
                                    contentDescription = "Move up",
                                    colorFilter = ColorFilter.tint(iconInk),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clickable { player.removeFromQueue(idx) },
                        ) {
                            Image(
                                imageVector = AppIcons.Close,
                                contentDescription = "Remove from queue",
                                colorFilter = ColorFilter.tint(iconInk),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingSleepSheet(
    player: AudioPlaybackController,
    tokens: AppColorTokens,
    onDismiss: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val cardBg = Color(tokens.surfaceArgb)
    val divider = Color(tokens.dividerArgb)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(ArtworkScrimTokens.MODAL_DIM_ARGB))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(DesignTokens.SPACE_MD_DP.dp)
                .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .background(surface)
                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .clickable(enabled = false) {}
                .padding(DesignTokens.SPACE_MD_DP.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
        ) {
            BasicText(
                text = "Sleep Timer",
                style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            if (player.sleepTimerRemainingMs > 0L) {
                BasicText(
                    text = "Remaining: ${PlaybackTimeFormat.formatDurationMs(player.sleepTimerRemainingMs)}",
                    style = TextStyle(fontFamily = font, color = accent, fontSize = 14.sp),
                )
            } else if (player.sleepStopAfterCurrentTrack) {
                BasicText(
                    text = "Will pause at the end of this track",
                    style = TextStyle(fontFamily = font, color = accent, fontSize = 14.sp),
                )
            } else {
                BasicText(
                    text = "Stop playback automatically after:",
                    style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 14.sp),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                listOf(15, 30, 45, 60).forEach { mins ->
                    PrimaryActionPill(
                        label = "${mins}m",
                        container = cardBg,
                        contentColor = textPrimary,
                        onClick = {
                            player.startSleepTimerMinutes(mins)
                            onDismiss()
                        },
                    )
                }
                PrimaryActionPill(
                    label = "End of track",
                    container = cardBg,
                    contentColor = textPrimary,
                    onClick = {
                        player.setSleepEndOfTrack()
                        onDismiss()
                    },
                )
            }
            if (player.sleepTimerRemainingMs > 0L || player.sleepStopAfterCurrentTrack) {
                PrimaryActionPill(
                    label = "Cancel Sleep Timer",
                    container = accent,
                    contentColor = onAccent,
                    onClick = {
                        player.cancelSleepTimer()
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun LyricsOptionsSheet(
    fontScale: Float,
    animStyleId: String,
    tokens: AppColorTokens,
    onSetFontScale: (Float) -> Unit,
    onSetAnimStyle: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val cardBg = Color(tokens.surfaceArgb)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val divider = Color(tokens.dividerArgb)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(ArtworkScrimTokens.MODAL_DIM_ARGB))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(DesignTokens.SPACE_MD_DP.dp)
                .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .background(surface)
                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .clickable(enabled = false) {}
                .padding(DesignTokens.SPACE_MD_DP.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_MD_DP.dp),
        ) {
            BasicText(
                text = "Lyrics Display & Sync",
                style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            SettingsGroupCard(title = "Font Scale (${(fontScale * 100).toInt()}%)", tokens = tokens) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    PrimaryActionPill(
                        label = "Smaller",
                        container = Color(tokens.surfaceSubtleArgb),
                        contentColor = textPrimary,
                        onClick = { onSetFontScale((fontScale - 0.1f).coerceIn(0.8f, 1.6f)) },
                    )
                    PrimaryActionPill(
                        label = "Reset",
                        container = accent,
                        contentColor = onAccent,
                        onClick = { onSetFontScale(1.05f) },
                    )
                    PrimaryActionPill(
                        label = "Larger",
                        container = Color(tokens.surfaceSubtleArgb),
                        contentColor = textPrimary,
                        onClick = { onSetFontScale((fontScale + 0.1f).coerceIn(0.8f, 1.6f)) },
                    )
                }
            }
            SettingsGroupCard(title = "Sync Animation Style", tokens = tokens) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    LyricsAnimStyle.entries.forEach { st ->
                        val sel = st.id == animStyleId
                        PrimaryActionPill(
                            label = st.label,
                            container = if (sel) accent else cardBg,
                            contentColor = if (sel) onAccent else textPrimary,
                            onClick = { onSetAnimStyle(st.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingMusicSettingsSheet(
    song: Song?,
    queueCount: Int,
    settings: AppSettingsState,
    tokens: AppColorTokens,
    onSetSpeed: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onSetEqBands: (List<Float>) -> Unit,
    onSaveSongTags: (songId: Int, title: String, artist: String) -> Unit,
    onResetSongTags: (songId: Int) -> Unit,
    onOpenChangeCover: (Song) -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenLyricsOptions: () -> Unit,
    onSetGradientTuning: (com.spike.glass.design.player.GradientTuningSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb)
    val cardBg = Color(tokens.surfaceArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val divider = Color(tokens.dividerArgb)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(ArtworkScrimTokens.MODAL_DIM_ARGB))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxSize(0.84f)
                .navigationBarsPadding()
                .padding(DesignTokens.SPACE_MD_DP.dp)
                .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .background(surface)
                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .clickable(enabled = false) {}
                .verticalScroll(rememberScrollState())
                .padding(DesignTokens.SPACE_MD_DP.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BasicText(
                    text = "Music Settings",
                    style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                PrimaryActionPill(
                    label = "Done",
                    container = cardBg,
                    contentColor = accent,
                    onClick = onDismiss,
                )
            }

            // Quick Tools: Queue, Sleep Timer, Lyrics Sync
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                PrimaryActionPill(
                    label = "Queue ($queueCount)",
                    container = cardBg,
                    contentColor = textPrimary,
                    onClick = onOpenQueue,
                )
                PrimaryActionPill(
                    label = "Sleep Timer",
                    container = cardBg,
                    contentColor = textPrimary,
                    onClick = onOpenSleepTimer,
                )
                PrimaryActionPill(
                    label = "Lyrics Style",
                    container = cardBg,
                    contentColor = textPrimary,
                    onClick = onOpenLyricsOptions,
                )
            }

            SettingsGroupCard(title = "Gradient Tuning", tokens = tokens) {
                GradientTuningPanel(
                    settings = settings.gradientTuning,
                    tokens = tokens,
                    onChange = onSetGradientTuning,
                )
            }

            // Track Tag & Cover Art Editor
            if (song != null) {
                val curTitle = CoverLoader.resolvedTitle(song, settings.songTitleOverrides)
                val curArtist = CoverLoader.resolvedArtist(song, settings.songArtistOverrides)
                val titleState = androidx.compose.runtime.key(song.id, curTitle) {
                    rememberTextFieldState(curTitle)
                }
                val artistState = androidx.compose.runtime.key(song.id, curArtist) {
                    rememberTextFieldState(curArtist)
                }
                SettingsGroupCard(title = "Track Info & Cover Art", tokens = tokens) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BasicText(
                            text = "Song Title",
                            style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 12.sp),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                                .background(cardBg)
                                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            BasicTextField(
                                state = titleState,
                                lineLimits = TextFieldLineLimits.SingleLine,
                                textStyle = TextStyle(fontFamily = font, color = textPrimary, fontSize = 15.sp),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        BasicText(
                            text = "Artist",
                            style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 12.sp),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                                .background(cardBg)
                                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            BasicTextField(
                                state = artistState,
                                lineLimits = TextFieldLineLimits.SingleLine,
                                textStyle = TextStyle(fontFamily = font, color = textPrimary, fontSize = 15.sp),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        ) {
                            PrimaryActionPill(
                                label = "Save Info",
                                container = accent,
                                contentColor = onAccent,
                                onClick = {
                                    onSaveSongTags(
                                        song.id,
                                        titleState.text.toString(),
                                        artistState.text.toString(),
                                    )
                                },
                            )
                            PrimaryActionPill(
                                label = "Change Cover",
                                container = cardBg,
                                contentColor = textPrimary,
                                onClick = { onOpenChangeCover(song) },
                            )
                            if (song.id in settings.songTitleOverrides || song.id in settings.songArtistOverrides) {
                                PrimaryActionPill(
                                    label = "Reset Info",
                                    container = cardBg,
                                    contentColor = textPrimary,
                                    onClick = { onResetSongTags(song.id) },
                                )
                            }
                        }
                    }
                }
            }

            AudioParameterStepperCard(
                title = "Speed",
                valueText = "${settings.playbackSpeed}x",
                tokens = tokens,
                onDecrease = { onSetSpeed((settings.playbackSpeed - 0.05f).coerceIn(0.5f, 2.0f)) },
                onReset = { onSetSpeed(1.0f) },
                onIncrease = { onSetSpeed((settings.playbackSpeed + 0.05f).coerceIn(0.5f, 2.0f)) },
            )
            AudioParameterStepperCard(
                title = "Pitch",
                valueText = PlaybackRateMath.formatSemitones(settings.playbackPitch),
                tokens = tokens,
                onDecrease = { onSetPitch(PlaybackRateMath.stepPitchBySemitone(settings.playbackPitch, -1)) },
                onReset = { onSetPitch(1.0f) },
                onIncrease = { onSetPitch(PlaybackRateMath.stepPitchBySemitone(settings.playbackPitch, 1)) },
                decreaseLabel = "− 1 st",
                resetLabel = "0 st Reset",
                increaseLabel = "+ 1 st",
            )
            SettingsSwitchRow(
                title = "5-Band Equalizer",
                subtitle = "Live biquad filter",
                checked = settings.eqEnabled,
                onCheckedChange = onSetEqEnabled,
                tokens = tokens,
            )
            EqBandControls(
                bandsDb = settings.eqBandsDb,
                enabled = settings.eqEnabled,
                tokens = tokens,
                onUpdateBand = { idx, gain ->
                    val next = settings.eqBandsDb.toMutableList()
                    while (next.size < 5) next.add(0f)
                    next[idx] = gain.coerceIn(-12f, 12f)
                    onSetEqBands(next)
                },
            )
        }
    }
}

@Composable
fun NowPlayingAudioSheet(
    settings: AppSettingsState,
    tokens: AppColorTokens,
    onSetSpeed: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onSetEqBands: (List<Float>) -> Unit,
    onDismiss: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val divider = Color(tokens.dividerArgb)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(ArtworkScrimTokens.MODAL_DIM_ARGB))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(DesignTokens.SPACE_MD_DP.dp)
                .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .background(surface)
                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .clickable(enabled = false) {}
                .padding(DesignTokens.SPACE_MD_DP.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
        ) {
            BasicText(
                text = "Audio EQ, Pitch & Speed",
                style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            AudioParameterStepperCard(
                title = "Speed",
                valueText = "${settings.playbackSpeed}x",
                tokens = tokens,
                onDecrease = { onSetSpeed((settings.playbackSpeed - 0.05f).coerceIn(0.5f, 2.0f)) },
                onReset = { onSetSpeed(1.0f) },
                onIncrease = { onSetSpeed((settings.playbackSpeed + 0.05f).coerceIn(0.5f, 2.0f)) },
            )
            AudioParameterStepperCard(
                title = "Pitch",
                valueText = PlaybackRateMath.formatSemitones(settings.playbackPitch),
                tokens = tokens,
                onDecrease = { onSetPitch(PlaybackRateMath.stepPitchBySemitone(settings.playbackPitch, -1)) },
                onReset = { onSetPitch(1.0f) },
                onIncrease = { onSetPitch(PlaybackRateMath.stepPitchBySemitone(settings.playbackPitch, 1)) },
                decreaseLabel = "− 1 st",
                resetLabel = "0 st Reset",
                increaseLabel = "+ 1 st",
            )
            SettingsSwitchRow(
                title = "5-Band Equalizer",
                subtitle = "Live biquad filter",
                checked = settings.eqEnabled,
                onCheckedChange = onSetEqEnabled,
                tokens = tokens,
            )
            EqBandControls(
                bandsDb = settings.eqBandsDb,
                enabled = settings.eqEnabled,
                tokens = tokens,
                onUpdateBand = { idx, gain ->
                    val next = settings.eqBandsDb.toMutableList()
                    while (next.size < 5) next.add(0f)
                    next[idx] = gain.coerceIn(-12f, 12f)
                    onSetEqBands(next)
                },
            )
        }
    }
}
