package com.spike.glass.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.spike.glass.app.data.AppSettingsState
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.LyricsCatalog
import com.spike.glass.app.data.Song
import com.spike.glass.app.glass.BatterySafeLiquidGlassView
import com.spike.glass.app.glass.CoverAmbientUniforms
import com.spike.glass.app.glass.FeatherCoverUniforms
import com.spike.glass.app.glass.HaloUniforms
import com.spike.glass.app.glass.LiquidumGlassButton
import com.spike.glass.app.glass.LiquidumPressIconButton
import com.spike.glass.app.glass.LocalGlassBackdrop
import com.spike.glass.app.glass.LocalGlassThemeEnv
import com.spike.glass.app.glass.Qwea0GlassConfigs
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.player.AudioPlaybackController
import com.spike.glass.design.glass.ShaderRenderMode
import com.spike.glass.design.player.PlaybackTimeFormat
import com.spike.glass.design.physics.GlassPressPhysics
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.AppColorTokens
import com.spike.glass.design.tokens.ArtworkScrimTokens
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.HaloConfig
import com.spike.glass.design.tokens.LyricsAnimStyle
import com.spike.glass.design.tokens.RepeatMode
import kotlin.math.ceil
import kotlin.math.min

enum class NowPlayingSheet {
    NONE,
    QUEUE,
    SLEEP_TIMER,
    AUDIO_SETTINGS,
    LYRICS_OPTIONS,
}

/**
 * Layer 0 (`backdropContentView`) backdrop & artwork/lyrics stage for Now Playing so that
 * Layer 1 (`glassOverlayView`) QWEA0 glass controls refract live Halo / cover colors cleanly.
 */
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
) {
    val density = LocalDensity.current
    val backdrop = LocalGlassBackdrop.current
    val isPlaying = player.playbackState == PlaybackUiState.PLAYING

    val haloCfg = remember { HaloConfig() }
    val coverSrc = remember(song.id, resolvedCoverIndex, settings.songCoverOverrides) {
        CoverLoader.resolvedCoverSource(song, settings.songCoverOverrides).let { src ->
            if (resolvedCoverIndex != null) src.copy(coverIndex = resolvedCoverIndex) else src
        }
    }
    val coverBitmap = CoverLoader.rememberCoverBitmap(coverSrc, 768)
    val coverPalette = CoverLoader.rememberCoverPalette(coverSrc, coverBitmap != null)
    val showHaloBackdrop = showLyrics || coverBitmap == null

    val animateHalo = showHaloBackdrop && isPlaying && !reduceMotion && transitionProgress > 0.001f
    DisposableEffect(backdrop, animateHalo) {
        val endMotion = if (animateHalo) backdrop?.beginAnimationMotion() else null
        onDispose { endMotion?.invoke() }
    }

    LaunchedEffect(animateHalo) {
        if (!animateHalo) return@LaunchedEffect
        var lastNs = 0L
        var accumSec = 0.0
        while (animateHalo) {
            withFrameNanos { ns ->
                if (lastNs == 0L) {
                    lastNs = ns
                } else {
                    val dt = ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                    lastNs = ns
                    accumSec += dt
                    if (accumSec >= 1.0 / 30.0) {
                        player.stepHaloFrame(
                            dtSec = accumSec,
                            uSpeed = haloCfg.uSpeed,
                            rangeMin = haloCfg.rangeMin,
                            rangeMax = haloCfg.rangeMax,
                            reduceMotion = reduceMotion,
                        )
                        backdrop?.invalidateAllGlassViews()
                        accumSec = 0.0
                    }
                }
            }
        }
    }

    val haloBaseLayer = rememberGraphicsLayer()
    val haloEffectLayer = rememberGraphicsLayer()
    val ambientSrcLayer = rememberGraphicsLayer()
    val ambientOutLayer = rememberGraphicsLayer()

    val textOnArt = Color(ArtworkScrimTokens.TEXT_ON_ART_ARGB)
    val subtextOnArt = Color(ArtworkScrimTokens.SUBTEXT_ON_ART_ARGB)
    val accent = Color(tokens.accentArgb)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = (1f - transitionProgress) * size.height
                alpha = transitionProgress.coerceIn(0f, 1f)
            }
            .background(Color(tokens.backgroundArgb)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE")
            val frameVer = backdrop?.frameVersion?.intValue ?: 0
            val pxPerDp = density.density

            if (!showHaloBackdrop && coverBitmap != null && coverPalette != null) {
                val ambW = ceil(size.width * 0.4f).toInt().coerceAtLeast(32)
                val ambH = ceil(size.height * 0.4f).toInt().coerceAtLeast(32)
                val coverDraw = min(ambW, ambH).coerceAtLeast(32)
                var shaderUsed = false

                if (backdrop != null) {
                    ambientSrcLayer.clip = true
                    ambientSrcLayer.record(this, layoutDirection, IntSize(ambW, ambH)) {
                        drawImage(
                            image = coverBitmap,
                            dstSize = IntSize(coverDraw, coverDraw),
                        )
                    }
                    val uniforms = CoverAmbientUniforms(
                        widthPx = ambW.toFloat(),
                        heightPx = ambH.toFloat(),
                        coverWidthPx = coverDraw.toFloat(),
                        coverHeightPx = coverDraw.toFloat(),
                        blurSigmaPx = 42f * pxPerDp * 0.4f,
                        seed = (song.id % 11) * 0.31f,
                    )
                    val (mode, fx) = backdrop.shaderHost.buildCoverAmbientEffect(
                        nativeCanvas = drawContext.canvas.nativeCanvas,
                        uniforms = uniforms,
                        onScheduleFrame2 = { backdrop.scheduleFrame2IfNeeded() },
                    )
                    if (mode == ShaderRenderMode.RUNTIME_SHADER && fx != null) {
                        ambientOutLayer.clip = false
                        ambientOutLayer.renderEffect = fx
                        ambientOutLayer.record(this, layoutDirection, IntSize(ambW, ambH)) {
                            drawLayer(ambientSrcLayer)
                        }
                        scale(
                            scaleX = size.width / ambW.toFloat(),
                            scaleY = size.height / ambH.toFloat(),
                            pivot = Offset.Zero,
                        ) {
                            drawLayer(ambientOutLayer)
                        }
                        shaderUsed = true
                    }
                }
                if (!shaderUsed) {
                    ambientOutLayer.renderEffect = null
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(
                                Color(coverPalette.second),
                                Color(coverPalette.first),
                                Color(coverPalette.third),
                            ),
                        ),
                    )
                }
            } else {
                val haloW = ceil(size.width * 0.4f).toInt().coerceAtLeast(32)
                val haloH = ceil(size.height * 0.4f).toInt().coerceAtLeast(32)
                var shaderUsed = false

                if (backdrop != null) {
                    haloBaseLayer.clip = false
                    haloBaseLayer.record(this, layoutDirection, IntSize(haloW, haloH)) {
                        drawRect(Color.Black, size = Size(haloW.toFloat(), haloH.toFloat()))
                    }
                    val uniforms = HaloUniforms(
                        widthPx = haloW.toFloat(),
                        heightPx = haloH.toFloat(),
                        color0Argb = haloCfg.color0Argb,
                        color1Argb = haloCfg.color1Argb,
                        color2Argb = haloCfg.color2Argb,
                        uStrength = haloCfg.uStrength,
                        uDensity = haloCfg.uDensity,
                        phase = player.haloPhase,
                        uSpeed = haloCfg.uSpeed,
                        distance = haloCfg.distance,
                        fovDeg = haloCfg.fovDeg,
                        posX = haloCfg.positionX,
                        rotZDeg = haloCfg.rotationZDeg,
                        brightness = if (reduceMotion) haloCfg.brightness else player.bassBrightnessMultiplier,
                        grainAmt = 0.032f,
                        envAmt = 0.28f,
                        bassLift = if (reduceMotion) 0f else player.bassEnergyNormalized,
                    )
                    val (mode, fx) = backdrop.shaderHost.buildHaloEffect(
                        nativeCanvas = drawContext.canvas.nativeCanvas,
                        uniforms = uniforms,
                        onScheduleFrame2 = { backdrop.scheduleFrame2IfNeeded() },
                    )
                    if (mode == ShaderRenderMode.RUNTIME_SHADER && fx != null) {
                        haloEffectLayer.clip = false
                        haloEffectLayer.renderEffect = fx
                        haloEffectLayer.record(this, layoutDirection, IntSize(haloW, haloH)) {
                            drawLayer(haloBaseLayer)
                        }
                        scale(
                            scaleX = size.width / haloW.toFloat(),
                            scaleY = size.height / haloH.toFloat(),
                            pivot = Offset.Zero,
                        ) {
                            drawLayer(haloEffectLayer)
                        }
                        shaderUsed = true
                    }
                }
                if (!shaderUsed) {
                    haloEffectLayer.renderEffect = null
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(haloCfg.color0Argb),
                                Color(haloCfg.color1Argb),
                                Color(haloCfg.color2Argb),
                            ),
                            center = Offset(size.width * 0.28f, size.height * 0.36f),
                            radius = size.maxDimension * 0.95f,
                        ),
                    )
                }
            }

            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(ArtworkScrimTokens.SCRIM_TOP_ARGB),
                        Color.Transparent,
                        Color(ArtworkScrimTokens.SCRIM_BOTTOM_ARGB),
                    ),
                ),
            )
        }

        // Artwork / Lyrics stage inside Layer 0 above the scrim (leaving bottom zone free for Layer 1 glass capsule)
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 64.dp, bottom = 264.dp, start = 24.dp, end = 24.dp),
        ) {
            if (showLyrics) {
                SyncedLyricsStage(
                    song = song,
                    positionMsProvider = { player.positionMs },
                    fontScale = settings.lyricsFontScale,
                    animStyle = LyricsAnimStyle.fromId(settings.lyricsAnimStyleId),
                    reduceMotion = reduceMotion,
                    accent = accent,
                    textColor = textOnArt,
                    subtextColor = subtextOnArt,
                    onSeekTo = { player.seekTo(it) },
                )
            } else if (coverBitmap != null) {
                val stageSideDp = min(maxWidth.value, maxHeight.value) * 0.94f
                FeatheredArtworkStage(
                    coverBitmap = coverBitmap,
                    sideDp = stageSideDp,
                )
            }
        }
    }
}

/**
 * Layer 1 (`glassOverlayView`) Now Playing chrome:
 * - Top `CLEAR` QWEA0 buttons: `Exit`, `Lyrics`, `Music Settings` with Liquidum `_BarMotion` enter/exit springs
 * - Bottom `REGULAR` QWEA0 glass capsule with Liquidum `GlassPressPhysics` and glass-less [LiquidumPressIconButton]s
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
    onCollapse: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenSongMore: () -> Unit,
) {
    val density = LocalDensity.current
    val font = LocalAppFontFamily.current
    val backdrop = LocalGlassBackdrop.current
    val themeEnv = LocalGlassThemeEnv.current
    val reduceTransparency = themeEnv?.reduceTransparency ?: false
    val isDark = themeEnv?.appearanceSnapshot?.isDark ?: true

    val isPlaying = player.playbackState == PlaybackUiState.PLAYING
    var scrubbingProgress by remember { mutableStateOf<Float?>(null) }

    val textOnArt = Color(ArtworkScrimTokens.TEXT_ON_ART_ARGB)
    val subtextOnArt = Color(ArtworkScrimTokens.SUBTEXT_ON_ART_ARGB)
    val accent = Color(tokens.accentArgb)

    // Liquidum `_BarMotion` emerge spring for the 3 top CLEAR glass buttons
    val topBarScale by animateFloatAsState(
        targetValue = if (transitionProgress > 0.25f) 1f else 0.2f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.7f, stiffness = 400f),
        label = "npTopBarScale",
    )
    val topBarAlpha by animateFloatAsState(
        targetValue = if (transitionProgress > 0.25f) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.91f, stiffness = 182f),
        label = "npTopBarAlpha",
    )

    // Liquidum `GlassPressPhysics` on the Now Playing REGULAR capsule
    val capsulePress = remember { GlassPressPhysics(360.0, 220.0) }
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
            .graphicsLayer {
                translationY = (1f - transitionProgress) * size.height
                alpha = transitionProgress.coerceIn(0f, 1f)
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 1. Top Header Bar (`Exit`, `Lyrics`, `Music Settings` CLEAR QWEA0 glass buttons)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = topBarScale
                    scaleY = topBarScale
                    alpha = topBarAlpha.coerceIn(0f, 1f)
                },
        ) {
            LiquidumGlassButton(
                icon = AppIcons.ChevronDown,
                contentDescription = "Exit Now Playing",
                buttonWidth = 48.dp,
                buttonHeight = 48.dp,
                iconSize = 20.dp,
                tintOverride = textOnArt,
                onClick = onCollapse,
            )
            BasicText(
                text = if (showLyrics) "LYRICS" else song.album.uppercase(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = font,
                    color = subtextOnArt,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    letterSpacing = 0.8.sp,
                ),
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.MIN_TOUCH_SPACING_DP.dp)) {
                LiquidumGlassButton(
                    icon = AppIcons.Lyrics,
                    contentDescription = if (showLyrics) "Hide lyrics" else "Show lyrics",
                    buttonWidth = 48.dp,
                    buttonHeight = 48.dp,
                    iconSize = 20.dp,
                    tintOverride = if (showLyrics) accent else textOnArt,
                    onClick = onToggleLyrics,
                )
                LiquidumGlassButton(
                    icon = AppIcons.Settings,
                    contentDescription = if (showLyrics) "Lyrics and Music Settings" else "Music Settings",
                    buttonWidth = 48.dp,
                    buttonHeight = 48.dp,
                    iconSize = 20.dp,
                    tintOverride = textOnArt,
                    onClick = {
                        onOpenSheet(if (showLyrics) NowPlayingSheet.LYRICS_OPTIONS else NowPlayingSheet.AUDIO_SETTINGS)
                    },
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // 2. Bottom REGULAR QWEA0 Glass Capsule hosting metadata + seek + transport + secondary actions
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
                .fillMaxWidth()
                .padding(bottom = DesignTokens.SPACE_SM_DP.dp)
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
                        shape = RoundedCornerShape(34.dp),
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.34f),
                        spotColor = Color.Black.copy(alpha = 0.42f),
                    ),
            )

            AndroidView(
                factory = { ctx ->
                    BatterySafeLiquidGlassView(ctx).also { npCapsuleGlassRef = it }
                },
                update = { glassView ->
                    npCapsuleGlassRef = glassView
                    Qwea0GlassConfigs.applyRegularCapsule(
                        view = glassView,
                        shortSidePx = capsuleHeightPx.toFloat().coerceAtLeast(120f),
                        isDark = isDark,
                        reduceTransparency = reduceTransparency,
                        isForeground = backdrop?.isForeground ?: true,
                        isDynamic = backdrop?.isDynamicActive ?: false,
                        backdropSource = backdrop?.backdropView,
                    )
                    glassView.cornerRadius = 34f * pxPerDp
                    glassView.scaleX = pressSx
                    glassView.scaleY = pressSy
                    glassView.translationX = pressDx
                    glassView.translationY = pressDy
                    glassView.invalidate()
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
                    .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_MD_DP.dp),
            ) {
                BasicText(
                    text = resolvedTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = font,
                        color = textOnArt,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                BasicText(
                    text = "$resolvedArtist — ${song.album}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = font,
                        color = subtextOnArt,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                )

                Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_DP.dp))

                val durationMs = player.durationMs.coerceAtLeast(1L)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(DesignTokens.MIN_TOUCH_TARGET_DP.dp)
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
                            color = subtextOnArt.copy(alpha = 0.35f),
                            topLeft = Offset(0f, trackY - trackH * 0.5f),
                            size = Size(size.width, trackH),
                            cornerRadius = CornerRadius(trackH * 0.5f),
                        )
                        val activeW = size.width * shownProgress
                        drawRoundRect(
                            color = textOnArt,
                            topLeft = Offset(0f, trackY - trackH * 0.5f),
                            size = Size(activeW, trackH),
                            cornerRadius = CornerRadius(trackH * 0.5f),
                        )
                        val thumbR = if (scrubbingProgress != null) 7.dp.toPx() else 5.dp.toPx()
                        drawCircle(
                            color = textOnArt,
                            radius = thumbR,
                            center = Offset(activeW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR)), trackY),
                        )
                    }
                }

                NowPlayingTimeRow(
                    durationMs = durationMs,
                    scrubbingProgress = scrubbingProgress,
                    positionSecondsProvider = { (player.positionMs / 1000L) },
                    color = subtextOnArt,
                )

                Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_DP.dp))

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    LiquidumPressIconButton(
                        icon = AppIcons.Repeat,
                        contentDescription = when (player.repeatMode) {
                            RepeatMode.OFF -> "Repeat off"
                            RepeatMode.ALL -> "Repeat all"
                            RepeatMode.ONE -> "Repeat one"
                        },
                        buttonWidth = 48.dp,
                        buttonHeight = 48.dp,
                        iconSize = 20.dp,
                        tintOverride = if (player.repeatMode == RepeatMode.OFF) subtextOnArt else accent,
                        onClick = { player.repeatMode = player.repeatMode.next() },
                    )
                    LiquidumPressIconButton(
                        icon = AppIcons.Previous,
                        contentDescription = "Previous track",
                        buttonWidth = 52.dp,
                        buttonHeight = 52.dp,
                        iconSize = 24.dp,
                        tintOverride = textOnArt,
                        onClick = { player.skipPrevious() },
                    )
                    LiquidumPressIconButton(
                        icon = if (isPlaying) AppIcons.Pause else AppIcons.Play,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        buttonWidth = 60.dp,
                        buttonHeight = 60.dp,
                        iconSize = 28.dp,
                        tintOverride = textOnArt,
                        onClick = { player.togglePlayPause() },
                    )
                    LiquidumPressIconButton(
                        icon = AppIcons.Next,
                        contentDescription = "Next track",
                        buttonWidth = 52.dp,
                        buttonHeight = 52.dp,
                        iconSize = 24.dp,
                        tintOverride = textOnArt,
                        onClick = { player.skipNext() },
                    )
                    LiquidumPressIconButton(
                        icon = AppIcons.Shuffle,
                        contentDescription = if (player.shuffleEnabled) "Shuffle on" else "Shuffle off",
                        buttonWidth = 48.dp,
                        buttonHeight = 48.dp,
                        iconSize = 20.dp,
                        tintOverride = if (player.shuffleEnabled) accent else subtextOnArt,
                        onClick = { player.shuffleEnabled = !player.shuffleEnabled },
                    )
                }

                Spacer(modifier = Modifier.height(DesignTokens.SPACE_XS_DP.dp))

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    LiquidumPressIconButton(
                        icon = if (isFavorite) AppIcons.Heart else AppIcons.HeartOutline,
                        contentDescription = if (isFavorite) "Unlike" else "Like",
                        buttonWidth = 48.dp,
                        buttonHeight = 48.dp,
                        iconSize = 20.dp,
                        tintOverride = if (isFavorite) accent else textOnArt,
                        onClick = onToggleFavorite,
                    )
                    val sleepActive = player.sleepTimerRemainingMs > 0L || player.sleepStopAfterCurrentTrack
                    LiquidumPressIconButton(
                        icon = AppIcons.Sleep,
                        contentDescription = "Sleep timer",
                        buttonWidth = 48.dp,
                        buttonHeight = 48.dp,
                        iconSize = 20.dp,
                        tintOverride = if (sleepActive) accent else textOnArt,
                        onClick = { onOpenSheet(NowPlayingSheet.SLEEP_TIMER) },
                    )
                    LiquidumPressIconButton(
                        icon = AppIcons.Queue,
                        contentDescription = "Playback queue",
                        buttonWidth = 48.dp,
                        buttonHeight = 48.dp,
                        iconSize = 20.dp,
                        tintOverride = textOnArt,
                        onClick = { onOpenSheet(NowPlayingSheet.QUEUE) },
                    )
                    LiquidumPressIconButton(
                        icon = AppIcons.More,
                        contentDescription = "More track and audio options",
                        buttonWidth = 48.dp,
                        buttonHeight = 48.dp,
                        iconSize = 20.dp,
                        tintOverride = textOnArt,
                        onClick = onOpenSongMore,
                    )
                }
            }
        }
    }
}

@Composable
fun NowPlayingSheetHost(
    activeSheet: NowPlayingSheet,
    player: AudioPlaybackController,
    settings: AppSettingsState,
    tokens: AppColorTokens,
    onSetSpeed: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onSetEqBands: (List<Float>) -> Unit,
    onSetLyricsFontScale: (Float) -> Unit,
    onSetLyricsAnimStyle: (String) -> Unit,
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
        NowPlayingSheet.AUDIO_SETTINGS -> NowPlayingAudioSheet(
            settings = settings,
            tokens = tokens,
            onSetSpeed = onSetSpeed,
            onSetPitch = onSetPitch,
            onSetEqEnabled = onSetEqEnabled,
            onSetEqBands = onSetEqBands,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun FeatheredArtworkStage(
    coverBitmap: androidx.compose.ui.graphics.ImageBitmap,
    sideDp: Float,
) {
    val backdrop = LocalGlassBackdrop.current
    val artSrcLayer = rememberGraphicsLayer()
    val artOutLayer = rememberGraphicsLayer()

    Canvas(
        modifier = Modifier
            .size(sideDp.dp)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
    ) {
        val w = ceil(size.width).toInt().coerceAtLeast(16)
        val h = ceil(size.height).toInt().coerceAtLeast(16)
        val intSize = IntSize(w, h)
        var usedShader = false

        if (backdrop != null) {
            artSrcLayer.clip = false
            artSrcLayer.record(this, layoutDirection, intSize) {
                drawImage(image = coverBitmap, dstSize = intSize)
            }
            val uniforms = FeatherCoverUniforms(
                widthPx = w.toFloat(),
                heightPx = h.toFloat(),
                cornerRadiusPx = min(w, h) * 0.09f,
                // 28% per side feather inside [25%..33%] specification (`ambient-artwork`)
                featherPx = min(w, h) * 0.28f,
            )
            val (mode, fx) = backdrop.shaderHost.buildFeatheredCoverEffect(
                nativeCanvas = drawContext.canvas.nativeCanvas,
                uniforms = uniforms,
                onScheduleFrame2 = { backdrop.scheduleFrame2IfNeeded() },
            )
            if (mode == ShaderRenderMode.RUNTIME_SHADER && fx != null) {
                artOutLayer.clip = false
                artOutLayer.renderEffect = fx
                artOutLayer.record(this, layoutDirection, intSize) {
                    drawLayer(artSrcLayer)
                }
                drawLayer(artOutLayer)
                usedShader = true
            }
        }

        if (!usedShader) {
            artOutLayer.renderEffect = null
            drawImage(image = coverBitmap, dstSize = intSize)
            // Software-safe radial smooth edge dissolve using offscreen DstIn mask (`KNOWN-BUGS §1`)
            drawRect(
                brush = Brush.radialGradient(
                    0.42f to Color.Black,
                    0.76f to Color.Black.copy(alpha = 0.65f),
                    1.0f to Color.Transparent,
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = size.minDimension * 0.52f,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
    }
}

@Composable
private fun NowPlayingTimeRow(
    durationMs: Long,
    scrubbingProgress: Float?,
    positionSecondsProvider: () -> Long,
    color: Color,
) {
    val font = LocalAppFontFamily.current
    val currentSec by remember(durationMs) { derivedStateOf { positionSecondsProvider() } }
    val shownMs = if (scrubbingProgress != null) {
        (scrubbingProgress * durationMs).toLong()
    } else {
        (currentSec * 1000L).coerceAtMost(durationMs)
    }
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        BasicText(
            text = PlaybackTimeFormat.formatDurationMs(shownMs),
            style = TextStyle(fontFamily = font, color = color, fontSize = 12.sp),
        )
        BasicText(
            text = PlaybackTimeFormat.formatDurationMs(durationMs),
            style = TextStyle(fontFamily = font, color = color, fontSize = 12.sp),
        )
    }
}

@Composable
private fun SyncedLyricsStage(
    song: Song,
    positionMsProvider: () -> Long,
    fontScale: Float,
    animStyle: LyricsAnimStyle,
    reduceMotion: Boolean,
    accent: Color,
    textColor: Color,
    subtextColor: Color,
    onSeekTo: (Long) -> Unit,
) {
    val font = LocalAppFontFamily.current
    val lines = remember(song.id) { LyricsCatalog.linesFor(song) }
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

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
            .background(Color(ArtworkScrimTokens.LYRICS_SCRIM_ARGB))
            .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_MD_DP.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(lines, key = { idx, _ -> idx }) { idx, line ->
            val isActive = idx == activeIdx
            val targetAlpha = when {
                isActive -> 1f
                animStyle == LyricsAnimStyle.MINIMAL -> 0.92f
                idx < activeIdx -> 0.90f
                else -> 0.96f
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
                                    colorFilter = ColorFilter.tint(textSecondary),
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
                                colorFilter = ColorFilter.tint(destructive),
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
                Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp)) {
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
                valueText = "${settings.playbackPitch}x",
                tokens = tokens,
                onDecrease = { onSetPitch((settings.playbackPitch - 0.05f).coerceIn(0.5f, 2.0f)) },
                onReset = { onSetPitch(1.0f) },
                onIncrease = { onSetPitch((settings.playbackPitch + 0.05f).coerceIn(0.5f, 2.0f)) },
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
