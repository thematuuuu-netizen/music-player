package com.spike.glass.app.ui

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import com.spike.glass.design.player.PlaybackTimeFormat
import com.spike.glass.design.physics.GlassPressPhysics
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.AppColorTokens
import com.spike.glass.design.tokens.ArtworkScrimTokens
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.LyricsAnimStyle
import com.spike.glass.design.tokens.RepeatMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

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
 * Each real gradient is independently wired to its own floating bubble section:
 * - `NP_COVER_BG`: cover-palette vertical gradient
 * - `NP_COVERLESS_BG`: coverless NP backdrop halo/gradient (separate from lyrics & capsule)
 * - `NP_COVERLESS_CARD`: coverless square artwork card halo/gradient
 * - `NP_LYRICS_BG`: lyrics-open backdrop halo/gradient
 * - `NP_TOP_SCRIM`: top contrast scrim
 * - `NP_BOTTOM_SCRIM`: bottom contrast scrim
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
    gradientController: GradientTuningController? = LocalGradientTuningController.current,
) {
    val backdrop = LocalGlassBackdrop.current
    val themeEnv = LocalGlassThemeEnv.current
    val isDark = themeEnv?.appearanceSnapshot?.isDark ?: true
    val isForeground = backdrop?.isForeground != false
    val isPlaying = player.playbackState == PlaybackUiState.PLAYING

    // Observe live tuning updates and refresh glass refraction
    val gradVersion = gradientController?.renderVersion ?: 0
    LaunchedEffect(backdrop, gradVersion) {
        backdrop?.invalidateAllGlassViews()
    }

    val coverBgCfg = gradientController?.configOf(GradientSectionId.NP_COVER_BG)
        ?: remember { GradientSectionConfig.defaultFor(GradientSectionId.NP_COVER_BG, 1) }
    val coverlessBgCfg = gradientController?.configOf(GradientSectionId.NP_COVERLESS_BG)
        ?: remember { GradientSectionConfig.defaultFor(GradientSectionId.NP_COVERLESS_BG, 2) }
    val coverlessCardCfg = gradientController?.configOf(GradientSectionId.NP_COVERLESS_CARD)
        ?: remember { GradientSectionConfig.defaultFor(GradientSectionId.NP_COVERLESS_CARD, 3) }
    val lyricsBgCfg = gradientController?.configOf(GradientSectionId.NP_LYRICS_BG)
        ?: remember { GradientSectionConfig.defaultFor(GradientSectionId.NP_LYRICS_BG, 4) }
    val topScrimCfg = gradientController?.configOf(GradientSectionId.NP_TOP_SCRIM)
        ?: remember { GradientSectionConfig.defaultFor(GradientSectionId.NP_TOP_SCRIM, 5) }
    val bottomScrimCfg = gradientController?.configOf(GradientSectionId.NP_BOTTOM_SCRIM)
        ?: remember { GradientSectionConfig.defaultFor(GradientSectionId.NP_BOTTOM_SCRIM, 6) }

    val coverSrc = remember(song.id, resolvedCoverIndex, settings.songCoverOverrides) {
        CoverLoader.resolvedCoverSource(song, settings.songCoverOverrides).let { src ->
            if (resolvedCoverIndex != null) src.copy(coverIndex = resolvedCoverIndex) else src
        }
    }
    val coverBitmap = CoverLoader.rememberCoverBitmap(coverSrc, 768)
    val coverPalette = CoverLoader.rememberCoverPalette(coverSrc, coverBitmap != null)
    val showHaloBackdrop = showLyrics || coverBitmap == null
    val activeHaloCfg = if (showLyrics) lyricsBgCfg else coverlessBgCfg

    val animateHalo = showHaloBackdrop && activeHaloCfg.enabled && isPlaying && !reduceMotion && isForeground && transitionProgress > 0.001f
    DisposableEffect(backdrop, animateHalo) {
        val endMotion = if (animateHalo) backdrop?.beginAnimationMotion() else null
        onDispose { endMotion?.invoke() }
    }

    HaloFrameStepper(
        active = showHaloBackdrop && activeHaloCfg.enabled && isForeground && transitionProgress > 0.001f,
        player = player,
        reduceMotion = reduceMotion,
        onTicked = { backdrop?.invalidateAllGlassViews() },
    )

    val bgBase = Color(tokens.backgroundArgb)
    val strictInk = strictIconInk(isDark)
    val textInk = strictInk
    val subtextInk = strictInk.copy(alpha = 0.72f)
    val accent = Color(tokens.accentArgb)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = (1f - transitionProgress) * size.height
                alpha = transitionProgress.coerceIn(0f, 1f)
            }
            .background(bgBase),
    ) {
        if (!showHaloBackdrop && coverBitmap != null && coverPalette != null) {
            if (coverBgCfg.enabled && coverBgCfg.intensity > 0.004f) {
                val baseTop = if (isDark) {
                    lerp(Color(coverPalette.second), bgBase, 0.22f)
                } else {
                    lerp(Color(coverPalette.second), bgBase, 0.42f)
                }
                val baseMid = if (isDark) {
                    lerp(Color(coverPalette.first), bgBase, 0.36f)
                } else {
                    lerp(Color(coverPalette.first), bgBase, 0.58f)
                }
                val bottomFade = coverBgCfg.softness.coerceIn(0.10f, 1.0f)
                val baseBottom = lerp(Color(coverPalette.third), bgBase, bottomFade)

                val tintColor = gradientSectionColor(coverBgCfg, isDark, alphaOverride = 1f)
                val tintMix = (coverBgCfg.saturation * 0.65f).coerceIn(0f, 1f)

                val topTinted = if (tintMix > 0.005f) lerp(baseTop, tintColor, tintMix) else baseTop
                val midTinted = if (tintMix > 0.005f) lerp(baseMid, tintColor, tintMix * 0.85f) else baseMid
                val bottomTinted = if (tintMix > 0.005f) lerp(baseBottom, tintColor, tintMix * 0.55f) else baseBottom

                val strength = coverBgCfg.intensity.coerceIn(0f, 1f)
                val topColor = lerp(bgBase, topTinted, strength)
                val midColor = lerp(bgBase, midTinted, strength)
                val bottomColor = lerp(bgBase, bottomTinted, strength)
                val midStop = coverBgCfg.spread.coerceIn(0.15f, 0.85f)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to topColor,
                                    midStop to midColor,
                                    1f to bottomColor,
                                ),
                            ),
                        ),
                )
            }
        } else if (activeHaloCfg.enabled && activeHaloCfg.intensity > 0.004f) {
            val liftScale = (activeHaloCfg.spread / 0.65f).coerceIn(0f, 2.2f)
            AnimatedHaloSurface(
                phase = player.haloPhase,
                brightness = player.bassBrightnessMultiplier * activeHaloCfg.intensity.coerceIn(0f, 1.5f),
                bassLift = player.bassEnergyNormalized * liftScale,
                reduceMotion = reduceMotion,
                maxBufferPx = 128,
                modifier = Modifier.fillMaxSize(),
            )
            // Optional tint gradient overlay for independent coverless / lyrics NP grading
            if (activeHaloCfg.saturation > 0.01f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val cx = w * activeHaloCfg.centerX
                    val cy = h * activeHaloCfg.centerY
                    val radius = (maxOf(w, h) * 0.82f * activeHaloCfg.spread).coerceAtLeast(1f)
                    val overlayAlpha = (activeHaloCfg.saturation * 0.72f * activeHaloCfg.intensity).coerceIn(0f, 0.90f)
                    val midStop = (0.28f + activeHaloCfg.softness * 0.42f).coerceIn(0.15f, 0.90f)
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0f to gradientSectionColor(activeHaloCfg, isDark, overlayAlpha),
                                midStop to gradientSectionColor(activeHaloCfg, isDark, overlayAlpha * 0.42f),
                                1f to gradientSectionColor(activeHaloCfg, isDark, 0f),
                            ),
                            center = Offset(cx, cy),
                            radius = radius,
                        ),
                    )
                }
            }
        }

        // Separate Top & Bottom protective contrast scrims
        Canvas(modifier = Modifier.fillMaxSize()) {
            val h = size.height
            if (h <= 1f) return@Canvas

            if (topScrimCfg.enabled && topScrimCfg.intensity > 0.004f) {
                val baseTopScrim = if (isDark) Color(ArtworkScrimTokens.SCRIM_TOP_ARGB) else bgBase
                val topTinted = if (topScrimCfg.saturation > 0.01f) {
                    lerp(baseTopScrim, gradientSectionColor(topScrimCfg, isDark, 1f), topScrimCfg.saturation * 0.75f)
                } else {
                    baseTopScrim
                }
                val topAlpha = if (isDark) {
                    if (showHaloBackdrop) (topScrimCfg.intensity * 2.0f).coerceIn(0f, 1f) else topScrimCfg.intensity.coerceIn(0f, 1f)
                } else {
                    if (showHaloBackdrop) (topScrimCfg.intensity * 1.1f).coerceIn(0f, 1f) else (topScrimCfg.intensity * 0.52f).coerceIn(0f, 1f)
                }
                val topEnd = (h * topScrimCfg.spread.coerceIn(0.15f, 1.0f)).coerceAtLeast(1f)
                val midStop = (0.30f + topScrimCfg.softness * 0.45f).coerceIn(0.15f, 0.90f)
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to topTinted.copy(alpha = topAlpha),
                            midStop to topTinted.copy(alpha = topAlpha * 0.36f * topScrimCfg.softness),
                            1f to Color.Transparent,
                        ),
                        startY = 0f,
                        endY = topEnd,
                    ),
                )
            }

            if (bottomScrimCfg.enabled && bottomScrimCfg.intensity > 0.004f) {
                val baseBottomScrim = if (isDark) Color(ArtworkScrimTokens.SCRIM_BOTTOM_ARGB) else bgBase
                val bottomTinted = if (bottomScrimCfg.saturation > 0.01f) {
                    lerp(baseBottomScrim, gradientSectionColor(bottomScrimCfg, isDark, 1f), bottomScrimCfg.saturation * 0.75f)
                } else {
                    baseBottomScrim
                }
                val bottomAlpha = if (isDark) {
                    if (showHaloBackdrop) (bottomScrimCfg.intensity * 1.83f).coerceIn(0f, 1f) else bottomScrimCfg.intensity.coerceIn(0f, 1f)
                } else {
                    if (showHaloBackdrop) (bottomScrimCfg.intensity * 1.08f).coerceIn(0f, 1f) else (bottomScrimCfg.intensity * 0.54f).coerceIn(0f, 1f)
                }
                val bottomSpan = (h * bottomScrimCfg.spread.coerceIn(0.15f, 1.0f)).coerceAtLeast(1f)
                val startY = (h - bottomSpan).coerceAtLeast(0f)
                val midStop = (0.10f + (1f - bottomScrimCfg.softness) * 0.45f).coerceIn(0.08f, 0.85f)
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            midStop to bottomTinted.copy(alpha = bottomAlpha * 0.36f * bottomScrimCfg.softness),
                            1f to bottomTinted.copy(alpha = bottomAlpha),
                        ),
                        startY = startY,
                        endY = h,
                    ),
                )
            }
        }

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
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .fillMaxSize(),
                )
            } else {
                val cardSideDp = min(maxWidth.value * 0.88f, maxHeight.value)
                Box(
                    modifier = Modifier
                        .size(cardSideDp.dp)
                        .aspectRatio(1f)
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
                    } else if (coverlessCardCfg.enabled && coverlessCardCfg.intensity > 0.004f) {
                        val cardLiftScale = (coverlessCardCfg.spread / 0.70f).coerceIn(0f, 2.2f)
                        AnimatedHaloSurface(
                            phase = player.haloPhase,
                            brightness = player.bassBrightnessMultiplier * coverlessCardCfg.intensity.coerceIn(0f, 1.5f),
                            bassLift = player.bassEnergyNormalized * cardLiftScale,
                            reduceMotion = reduceMotion,
                            maxBufferPx = 128,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (coverlessCardCfg.saturation > 0.01f) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                val cx = w * coverlessCardCfg.centerX
                                val cy = h * coverlessCardCfg.centerY
                                val radius = (maxOf(w, h) * 0.85f * coverlessCardCfg.spread).coerceAtLeast(1f)
                                val overlayAlpha = (coverlessCardCfg.saturation * 0.75f * coverlessCardCfg.intensity).coerceIn(0f, 0.92f)
                                val midStop = (0.28f + coverlessCardCfg.softness * 0.40f).coerceIn(0.15f, 0.88f)
                                drawRect(
                                    brush = Brush.radialGradient(
                                        colorStops = arrayOf(
                                            0f to gradientSectionColor(coverlessCardCfg, isDark, overlayAlpha),
                                            midStop to gradientSectionColor(coverlessCardCfg, isDark, overlayAlpha * 0.45f),
                                            1f to gradientSectionColor(coverlessCardCfg, isDark, 0f),
                                        ),
                                        center = Offset(cx, cy),
                                        radius = radius,
                                    ),
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(strictInk.copy(alpha = if (isDark) 0.08f else 0.05f)),
                        )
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
 * - 88%-width `REGULAR` QWEA0 glass capsule with its own separate `NP_CAPSULE` gradient overlay:
 *   optional synced lyric line, top-right Heart, flanking-times Seekbar,
 *   5 non-disc transport buttons (Shuffle, Prev, Play/Pause, Next, Repeat)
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
    onCollapse: () -> Unit,
    onToggleFavorite: () -> Unit,
    gradientController: GradientTuningController? = LocalGradientTuningController.current,
) {
    val density = LocalDensity.current
    val font = LocalAppFontFamily.current
    val backdrop = LocalGlassBackdrop.current
    val themeEnv = LocalGlassThemeEnv.current
    val reduceTransparency = themeEnv?.reduceTransparency ?: false
    val isDark = themeEnv?.appearanceSnapshot?.isDark ?: true

    // Observe separate NP capsule gradient section
    @Suppress("UNUSED_VARIABLE")
    val gradVersion = gradientController?.renderVersion ?: 0
    val capsuleGradCfg = gradientController?.configOf(GradientSectionId.NP_CAPSULE)
        ?: remember { GradientSectionConfig.defaultFor(GradientSectionId.NP_CAPSULE, 7) }

    val strictInk = strictIconInk(isDark)
    val primaryInk = strictInk
    val secondaryInk = strictInk.copy(alpha = 0.74f)

    val isPlaying = player.playbackState == PlaybackUiState.PLAYING
    var scrubbingProgress by remember { mutableStateOf<Float?>(null) }

    val lyricsLines = remember(song.id) { LyricsCatalog.linesFor(song) }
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
                    glassView.scaleX = pressSx
                    glassView.scaleY = pressSy
                    glassView.translationX = pressDx
                    glassView.translationY = pressDy
                    glassView.invalidate()
                },
                modifier = Modifier.matchParentSize(),
            )

            // Separate tunable NP Capsule gradient layer (moves with capsule press physics)
            if (capsuleGradCfg.enabled && capsuleGradCfg.intensity > 0.004f) {
                Canvas(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            scaleX = pressSx
                            scaleY = pressSy
                            translationX = pressDx
                            translationY = pressDy
                        }
                        .clip(RoundedCornerShape(28.dp)),
                ) {
                    val w = size.width
                    val h = size.height
                    if (w <= 1f || h <= 1f) return@Canvas
                    val rad = capsuleGradCfg.angleDeg.toDouble() * PI / 180.0
                    val dx = cos(rad).toFloat()
                    val dy = sin(rad).toFloat()
                    val halfDiag = sqrt(w * w + h * h) * 0.5f * capsuleGradCfg.spread.coerceAtLeast(0.2f)
                    val center = Offset(w * 0.5f, h * 0.5f)
                    val start = Offset(center.x - dx * halfDiag, center.y - dy * halfDiag)
                    val end = Offset(center.x + dx * halfDiag, center.y + dy * halfDiag)
                    val midStop = (0.30f + capsuleGradCfg.softness * 0.40f).coerceIn(0.15f, 0.88f)
                    drawRect(
                        brush = Brush.linearGradient(
                            colorStops = arrayOf(
                                0f to gradientSectionColor(capsuleGradCfg, isDark, capsuleGradCfg.intensity),
                                midStop to gradientSectionColor(capsuleGradCfg, isDark, capsuleGradCfg.intensity * (0.34f + capsuleGradCfg.softness * 0.24f)),
                                1f to gradientSectionColor(capsuleGradCfg, isDark, 0f),
                            ),
                            start = start,
                            end = end,
                        ),
                    )
                    // Subtle sheen along top capsule rim tied to softness
                    val sheenAlpha = (capsuleGradCfg.intensity * capsuleGradCfg.softness * 0.35f).coerceIn(0f, 0.35f)
                    if (sheenAlpha > 0.005f) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to Color.White.copy(alpha = sheenAlpha),
                                    0.38f to Color.Transparent,
                                ),
                            ),
                        )
                    }
                }
            }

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
                        BasicText(
                            text = activeLyricLine,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = font,
                                color = primaryInk,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                lineHeight = 19.sp,
                            ),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 46.dp),
                        )
                    }
                    Box(modifier = Modifier.align(Alignment.TopEnd)) {
                        LiquidumPressIconButton(
                            icon = if (isFavorite) AppIcons.Heart else AppIcons.HeartOutline,
                            contentDescription = if (isFavorite) "Unlike" else "Like",
                            buttonWidth = 44.dp,
                            buttonHeight = 44.dp,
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
                        LiquidumPressIconButton(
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
