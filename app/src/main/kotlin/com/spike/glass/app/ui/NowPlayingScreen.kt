package com.spike.glass.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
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
import com.spike.glass.app.data.AppSettingsState
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.LyricsCatalog
import com.spike.glass.app.data.Song
import com.spike.glass.app.glass.CoverAmbientUniforms
import com.spike.glass.app.glass.FeatherCoverUniforms
import com.spike.glass.app.glass.HaloUniforms
import com.spike.glass.app.glass.LiquidumGlassButton
import com.spike.glass.app.glass.LocalGlassBackdrop
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.player.AudioPlaybackController
import com.spike.glass.design.glass.ShaderRenderMode
import com.spike.glass.design.player.PlaybackTimeFormat
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.AppColorTokens
import com.spike.glass.design.tokens.ArtworkScrimTokens
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.HaloConfig
import com.spike.glass.design.tokens.LyricsAnimStyle
import com.spike.glass.design.tokens.RepeatMode
import kotlin.math.ceil
import kotlin.math.min

private enum class NowPlayingSheet {
    NONE,
    QUEUE,
    SLEEP_TIMER,
    AUDIO_SETTINGS,
    LYRICS_OPTIONS,
}

@Composable
fun NowPlayingOverlay(
    song: Song,
    resolvedCoverIndex: Int?,
    isFavorite: Boolean,
    player: AudioPlaybackController,
    settings: AppSettingsState,
    reduceMotion: Boolean,
    tokens: AppColorTokens,
    transitionProgress: Float,
    onCollapse: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenSongMore: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onSetEqBands: (List<Float>) -> Unit,
    onSetLyricsFontScale: (Float) -> Unit,
    onSetLyricsAnimStyle: (String) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val font = LocalAppFontFamily.current
    val backdrop = LocalGlassBackdrop.current

    val isPlaying = player.playbackState == PlaybackUiState.PLAYING
    var showLyrics by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(NowPlayingSheet.NONE) }
    var scrubbingProgress by remember { mutableStateOf<Float?>(null) }

    val haloCfg = remember { HaloConfig() }
    val coverSrc = remember(song.id, resolvedCoverIndex, settings.songCoverOverrides) {
        CoverLoader.resolvedCoverSource(song, settings.songCoverOverrides).let { src ->
            if (resolvedCoverIndex != null) src.copy(coverIndex = resolvedCoverIndex) else src
        }
    }
    val coverBitmap = CoverLoader.rememberCoverBitmap(coverSrc, 768)
    val coverPalette = CoverLoader.rememberCoverPalette(coverSrc, coverBitmap != null)
    val showHaloBackdrop = showLyrics || coverBitmap == null

    // Freeze at current phase when paused or hidden; never reset time (`§6` / `KNOWN-BUGS §6`)
    LaunchedEffect(showHaloBackdrop, isPlaying, reduceMotion) {
        if (!showHaloBackdrop || !isPlaying || reduceMotion) return@LaunchedEffect
        var lastNs = 0L
        var accumSec = 0.0
        while (showHaloBackdrop && isPlaying && !reduceMotion) {
            withFrameNanos { ns ->
                if (lastNs == 0L) {
                    lastNs = ns
                } else {
                    val dt = ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                    lastNs = ns
                    accumSec += dt
                    // Cap Halo shader stepping at ~30 fps (`shadergradient/SKILL.md`)
                    if (accumSec >= 1.0 / 30.0) {
                        player.stepHaloFrame(
                            dtSec = accumSec,
                            uSpeed = haloCfg.uSpeed,
                            rangeMin = haloCfg.rangeMin,
                            rangeMax = haloCfg.rangeMax,
                            reduceMotion = reduceMotion,
                        )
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
        // Layer 1: Background (§6 strict mutual exclusion: Static Cover Ambient vs Animated Halo)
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
                // Animated Halo (§6 exact settings, rendered at Pixel Density 0.4, paused freezes phase)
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

            // Contrast-protecting top/bottom gradient scrim (`KNOWN-BUGS §15`: strong contrast over Halo/ambient)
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

        // Layer 2: No-scroll proportional foreground stack (`§5` exact control order)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = DesignTokens.SPACE_MD_LG_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1. Top Header Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                LiquidumGlassButton(
                    icon = AppIcons.ChevronDown,
                    contentDescription = "Collapse Now Playing",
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
                if (showLyrics) {
                    LiquidumGlassButton(
                        icon = AppIcons.Settings,
                        contentDescription = "Lyrics options",
                        buttonWidth = 48.dp,
                        buttonHeight = 48.dp,
                        iconSize = 20.dp,
                        tintOverride = textOnArt,
                        onClick = { activeSheet = NowPlayingSheet.LYRICS_OPTIONS },
                    )
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }
            }

            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_DP.dp))

            // 2. Flexible Artwork / Lyrics Stage (`weight(1f)` guarantees no-scroll fit on 407x904dp & smaller screens)
            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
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
                } else {
                    // Coverless state: keep stage transparent so the animated Halo shines unobstructed (`§6`)
                    Spacer(modifier = Modifier.fillMaxSize())
                }
            }

            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_MD_DP.dp))

            // 3. Metadata Block (Title + Artist/Album ONLY — NO format/quality line per `§5`)
            Column(
                modifier = Modifier.fillMaxWidth(),
            ) {
                BasicText(
                    text = song.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = font,
                        color = textOnArt,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                BasicText(
                    text = "${song.artist} — ${song.album}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = font,
                        color = subtextOnArt,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_MD_DP.dp))

            // 4. Seek Bar + Times (`>= 48dp` interactive touch height; draw-phase read avoids 60fps recomposition)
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

            // 5. Primary 5-Button Transport Row (`§5` exact LTR order: Repeat / Previous / Play / Next / Shuffle)
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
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
                    tintOverride = if (player.repeatMode == RepeatMode.OFF) subtextOnArt else accent,
                    onClick = { player.repeatMode = player.repeatMode.next() },
                )
                LiquidumGlassButton(
                    icon = AppIcons.Previous,
                    contentDescription = "Previous track",
                    buttonWidth = 52.dp,
                    buttonHeight = 52.dp,
                    iconSize = 24.dp,
                    tintOverride = textOnArt,
                    onClick = { player.skipPrevious() },
                )
                LiquidumGlassButton(
                    icon = if (isPlaying) AppIcons.Pause else AppIcons.Play,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    buttonWidth = 64.dp,
                    buttonHeight = 64.dp,
                    iconSize = 28.dp,
                    tintOverride = textOnArt,
                    onClick = { player.togglePlayPause() },
                )
                LiquidumGlassButton(
                    icon = AppIcons.Next,
                    contentDescription = "Next track",
                    buttonWidth = 52.dp,
                    buttonHeight = 52.dp,
                    iconSize = 24.dp,
                    tintOverride = textOnArt,
                    onClick = { player.skipNext() },
                )
                LiquidumGlassButton(
                    icon = AppIcons.Shuffle,
                    contentDescription = if (player.shuffleEnabled) "Shuffle on" else "Shuffle off",
                    buttonWidth = 48.dp,
                    buttonHeight = 48.dp,
                    iconSize = 20.dp,
                    tintOverride = if (player.shuffleEnabled) accent else subtextOnArt,
                    onClick = { player.shuffleEnabled = !player.shuffleEnabled },
                )
            }

            Spacer(modifier = Modifier.height(DesignTokens.SPACE_MD_DP.dp))

            // 6. Bottom 5-Button Action Row (`§5` exact LTR order: Lyrics / Like / Sleep / Queue / More)
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                LiquidumGlassButton(
                    icon = AppIcons.Lyrics,
                    contentDescription = if (showLyrics) "Hide lyrics" else "Show lyrics",
                    buttonWidth = 48.dp,
                    buttonHeight = 48.dp,
                    iconSize = 20.dp,
                    tintOverride = if (showLyrics) accent else textOnArt,
                    onClick = { showLyrics = !showLyrics },
                )
                LiquidumGlassButton(
                    icon = if (isFavorite) AppIcons.Heart else AppIcons.HeartOutline,
                    contentDescription = if (isFavorite) "Unlike" else "Like",
                    buttonWidth = 48.dp,
                    buttonHeight = 48.dp,
                    iconSize = 20.dp,
                    tintOverride = if (isFavorite) accent else textOnArt,
                    onClick = onToggleFavorite,
                )
                val sleepActive = player.sleepTimerRemainingMs > 0L || player.sleepStopAfterCurrentTrack
                LiquidumGlassButton(
                    icon = AppIcons.Sleep,
                    contentDescription = "Sleep timer",
                    buttonWidth = 48.dp,
                    buttonHeight = 48.dp,
                    iconSize = 20.dp,
                    tintOverride = if (sleepActive) accent else textOnArt,
                    onClick = { activeSheet = NowPlayingSheet.SLEEP_TIMER },
                )
                LiquidumGlassButton(
                    icon = AppIcons.Queue,
                    contentDescription = "Playback queue",
                    buttonWidth = 48.dp,
                    buttonHeight = 48.dp,
                    iconSize = 20.dp,
                    tintOverride = textOnArt,
                    onClick = { activeSheet = NowPlayingSheet.QUEUE },
                )
                LiquidumGlassButton(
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

        when (activeSheet) {
            NowPlayingSheet.NONE -> Unit
            NowPlayingSheet.QUEUE -> NowPlayingQueueSheet(
                player = player,
                coverOverrides = settings.songCoverOverrides,
                tokens = tokens,
                onDismiss = { activeSheet = NowPlayingSheet.NONE },
            )
            NowPlayingSheet.SLEEP_TIMER -> NowPlayingSleepSheet(
                player = player,
                tokens = tokens,
                onDismiss = { activeSheet = NowPlayingSheet.NONE },
            )
            NowPlayingSheet.LYRICS_OPTIONS -> LyricsOptionsSheet(
                fontScale = settings.lyricsFontScale,
                animStyleId = settings.lyricsAnimStyleId,
                tokens = tokens,
                onSetFontScale = onSetLyricsFontScale,
                onSetAnimStyle = onSetLyricsAnimStyle,
                onDismiss = { activeSheet = NowPlayingSheet.NONE },
            )
            NowPlayingSheet.AUDIO_SETTINGS -> NowPlayingAudioSheet(
                settings = settings,
                tokens = tokens,
                onSetSpeed = onSetSpeed,
                onSetPitch = onSetPitch,
                onSetEqEnabled = onSetEqEnabled,
                onSetEqBands = onSetEqBands,
                onDismiss = { activeSheet = NowPlayingSheet.NONE },
            )
        }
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
