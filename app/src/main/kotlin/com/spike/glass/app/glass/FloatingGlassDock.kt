package com.spike.glass.app.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.Song
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.ui.LocalAppFontFamily
import com.spike.glass.design.glass.ShaderRenderMode
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.optics.GlassOptics
import com.spike.glass.design.optics.LensOptics
import com.spike.glass.design.physics.MiniPlayerVisibilityPhysics
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.physics.TabBarPhysics
import com.spike.glass.design.tokens.AppColorPalettes
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.GlassTab
import com.spike.glass.design.tokens.HaloConfig
import kotlin.math.ceil

data class MiniPlayerDisplayState(
    val song: Song?,
    val playbackState: PlaybackUiState,
    val resolvedCoverIndex: Int? = song?.coverIndex,
    val coverSource: CoverLoader.CoverSource = song?.let {
        CoverLoader.CoverSource(coverIndex = resolvedCoverIndex, artUri = it.albumArtUri, fallbackContentUri = it.contentUri)
    } ?: CoverLoader.CoverSource(),
    val resolvedTitle: String = song?.title.orEmpty(),
    val resolvedArtist: String = song?.artist.orEmpty(),
) {
    val isPlaying: Boolean get() = playbackState == PlaybackUiState.PLAYING
    val hasLoadedTrack: Boolean get() = song != null
}

/**
 * Floating 6-tab Liquidum capsule dock + Addition 2 dynamic mini-player capsule.
 *
 * - Shares ONE `dockBackdropLayer` and ONE `platterLayer` blur pass across both capsules.
 * - Keeps tab capsule stationary and unchanged in size when mini-player appears/disappears.
 * - Unmounts mini-player completely when exit settles (0 capture/shader/ticker cost when absent).
 * - Uses crisp static Compose vector icons + optional labels (labels OFF by default, §5).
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
    val context = LocalContext.current

    val currentOnTabSelected by rememberUpdatedState(onTabSelected)
    val currentOnInsetChanged by rememberUpdatedState(onBottomInsetDpChanged)

    val reduceMotion = themeEnv?.reduceMotion ?: false
    val reduceTransparency = themeEnv?.reduceTransparency ?: false
    val resolvedTokens = themeEnv?.tokens ?: AppColorPalettes.tokensFor(false)
    val fallbackAppearance = remember { GlassAppearance(initialDark = false, heightDp = DesignTokens.CAPSULE_HEIGHT_DP.toDouble()) }
    val appearance = themeEnv?.appearance ?: fallbackAppearance
    val snap = themeEnv?.appearanceSnapshot ?: appearance.snapshot()
    val accentColor = Color(resolvedTokens.accentArgb)
    val appFont = LocalAppFontFamily.current

    val tabs = GlassTab.entries
    val tabPhysics = remember { TabBarPhysics(count = tabs.size, initialSelectedIndex = selectedTab.ordinal) }
    tabPhysics.reduceMotion = reduceMotion

    val miniPhysics = remember {
        MiniPlayerVisibilityPhysics(
            initialVisible = MiniPlayerVisibilityPhysics.shouldShowMiniPlayer(
                miniPlayer.hasLoadedTrack,
                miniPlayer.playbackState,
            ),
        )
    }
    miniPhysics.reduceMotion = reduceMotion

    var runningTicker by remember { mutableStateOf(false) }
    var animTick by remember { mutableIntStateOf(0) }
    var clockSec by remember { mutableStateOf(0.0) }
    var dockPosInRoot by remember { mutableStateOf(Offset.Zero) }
    var lastRetainedSong by remember { mutableStateOf<Song?>(miniPlayer.song) }

    if (miniPlayer.song != null) {
        lastRetainedSong = miniPlayer.song
    }

    LaunchedEffect(selectedTab) {
        if (tabPhysics.selectedIndex != selectedTab.ordinal) {
            tabPhysics.select(selectedTab.ordinal)
            runningTicker = true
        }
    }

    LaunchedEffect(miniPlayer.hasLoadedTrack, miniPlayer.playbackState) {
        miniPhysics.setPlaybackState(miniPlayer.hasLoadedTrack, miniPlayer.playbackState)
        if (!miniPhysics.isSettled || miniPhysics.targetVisible) {
            runningTicker = true
        }
        currentOnInsetChanged(
            DesignTokens.BOTTOM_OFFSET_DP + DesignTokens.CAPSULE_HEIGHT_DP + miniPhysics.extraBottomInsetDp,
        )
    }

    LaunchedEffect(runningTicker) {
        if (!runningTicker) return@LaunchedEffect
        var lastNs = 0L
        while (runningTicker) {
            withFrameNanos { ns ->
                val dt = if (lastNs == 0L) {
                    1.0 / 60.0
                } else {
                    ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                }
                lastNs = ns
                clockSec += dt

                val tabMoving = tabPhysics.tick(clockSec)
                val miniMoving = miniPhysics.tick(dt)
                val appMoving = appearance.tick(dt)
                animTick++

                currentOnInsetChanged(
                    DesignTokens.BOTTOM_OFFSET_DP + DesignTokens.CAPSULE_HEIGHT_DP + miniPhysics.extraBottomInsetDp,
                )

                if (!tabMoving && !miniMoving && !appMoving) {
                    runningTicker = false
                    if (!miniPhysics.isMounted) {
                        lastRetainedSong = null
                    }
                }
            }
        }
    }

    val dockBackdropLayer = rememberGraphicsLayer()
    val platterLayer = rememberGraphicsLayer()
    val lensSceneLayer = rememberGraphicsLayer()
    val lensLayer = rememberGraphicsLayer()

    val tabIcons = remember {
        listOf(
            AppIcons.Artists,
            AppIcons.Albums,
            AppIcons.Home,
            AppIcons.Songs,
            AppIcons.Playlists,
            AppIcons.Favorite,
        )
    }
    val vectorPainters = tabIcons.map { rememberVectorPainter(it) }
    val textMeasurer = rememberTextMeasurer()
    val tabLabelStyle = remember(appFont) {
        TextStyle(
            fontFamily = appFont,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.1.sp,
        )
    }
    val measuredTabLabels = remember(showTabLabels, tabLabelStyle) {
        if (showTabLabels) tabs.map { textMeasurer.measure(it.label, style = tabLabelStyle) } else emptyList()
    }

    val isMiniMounted = miniPhysics.isMounted && lastRetainedSong != null
    val stackHeightDp = if (isMiniMounted) {
        DesignTokens.CAPSULE_HEIGHT_DP * 2f + DesignTokens.CAPSULE_GAP_DP
    } else {
        DesignTokens.CAPSULE_HEIGHT_DP
    }
    val tabTopInStackDp = if (isMiniMounted) {
        DesignTokens.CAPSULE_HEIGHT_DP + DesignTokens.CAPSULE_GAP_DP
    } else {
        0f
    }

    val barOptics = remember(reduceTransparency) {
        GlassOptics.forDimensions(
            smallSideDp = DesignTokens.CAPSULE_HEIGHT_DP.toDouble(),
            largeSideDp = DesignTokens.CAPSULE_HEIGHT_DP.toDouble(),
            reduceTransparency = reduceTransparency,
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = DesignTokens.BOTTOM_OFFSET_DP.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(DesignTokens.CAPSULE_WIDTH_FRACTION)
                .height(stackHeightDp.dp)
                .onGloballyPositioned { coords -> dockPosInRoot = coords.positionInRoot() }
                .onSizeChanged { intSize ->
                    val wDp = intSize.width / density.density.toDouble()
                    tabPhysics.layout(
                        widthDp = wDp,
                        heightDp = DesignTokens.CAPSULE_HEIGHT_DP.toDouble(),
                        tabCount = tabs.size,
                    )
                },
        ) {
            fun DrawScope.drawTabForeground(offsetX: Float, offsetY: Float) {
                val pxPerDp = density.density
                val iconSizePx = DesignTokens.TAB_ICON_SIZE_DP * pxPerDp
                for (i in tabs.indices) {
                    val isSel = i == tabPhysics.selectedIndex
                    val color = tabIconColor(snap, isSel, accentColor)
                    val cxDp = tabPhysics.widthDp / 2.0 + tabPhysics.platterDriftX +
                        (tabPhysics.tabCenterDp(i) - tabPhysics.widthDp / 2.0) * tabPhysics.platterScaleX
                    val centerX = offsetX + (cxDp * pxPerDp).toFloat()

                    val iconYDp = if (showTabLabels) {
                        DesignTokens.TAB_SYMBOL_CENTER_Y_LABELED_DP
                    } else {
                        DesignTokens.TAB_ICON_CENTER_Y_UNLABELED_DP
                    }
                    val cyDp = DesignTokens.CAPSULE_HEIGHT_DP / 2.0 + tabPhysics.platterDriftY +
                        (iconYDp - DesignTokens.CAPSULE_HEIGHT_DP / 2.0) * tabPhysics.platterScaleY
                    val centerY = offsetY + (cyDp * pxPerDp).toFloat()

                    val drawIconW = iconSizePx * tabPhysics.platterScaleX.toFloat()
                    val drawIconH = iconSizePx * tabPhysics.platterScaleY.toFloat()
                    translate(left = centerX - drawIconW * 0.5f, top = centerY - drawIconH * 0.5f) {
                        with(vectorPainters[i]) {
                            draw(
                                size = Size(drawIconW, drawIconH),
                                colorFilter = ColorFilter.tint(color),
                            )
                        }
                    }

                    if (showTabLabels && i < measuredTabLabels.size) {
                        val measured = measuredTabLabels[i]
                        val lyDp = DesignTokens.CAPSULE_HEIGHT_DP / 2.0 + tabPhysics.platterDriftY +
                            (DesignTokens.TAB_LABEL_TOP_DP - DesignTokens.CAPSULE_HEIGHT_DP / 2.0) * tabPhysics.platterScaleY
                        val textTop = offsetY + (lyDp * pxPerDp).toFloat()
                        val textLeft = centerX - measured.size.width * 0.5f
                        drawText(
                            textLayoutResult = measured,
                            color = color,
                            topLeft = Offset(textLeft, textTop),
                        )
                    }
                }
            }

            // Glass backdrop + shared platter/mini-player + clear selection lens Canvas
            Canvas(modifier = Modifier.fillMaxSize()) {
                @Suppress("UNUSED_VARIABLE")
                val frameVer = backdrop?.frameVersion?.intValue ?: 0
                @Suppress("UNUSED_VARIABLE")
                val sceneVer = backdrop?.sceneDrawTick?.intValue ?: 0
                @Suppress("UNUSED_VARIABLE")
                val tickVal = animTick

                val pxPerDp = density.density
                val marginPx = ceil(28f * pxPerDp).toInt()
                val layerW = ceil(size.width + 2f * marginPx).toInt().coerceAtLeast(2)
                val layerH = ceil(size.height + 2f * marginPx).toInt().coerceAtLeast(2)
                val dockIntSize = IntSize(layerW, layerH)

                val tabTopPx = tabTopInStackDp * pxPerDp
                val platterRect = tabPhysics.platterRectDp
                val pillRect = tabPhysics.pillRectDp
                val lensRect = tabPhysics.lensRectDp
                val lift = tabPhysics.liftProgress

                val miniH = DesignTokens.CAPSULE_HEIGHT_DP * pxPerDp
                val miniScale = miniPhysics.scale
                val miniAlpha = if (isMiniMounted) miniPhysics.alpha else 0f
                val miniTransY = miniPhysics.translationYDp * pxPerDp

                val platterCx = marginPx + platterRect.centerX * pxPerDp
                val platterCy = marginPx + tabTopPx + platterRect.centerY * pxPerDp
                val platterHw = platterRect.halfWidth * pxPerDp
                val platterHh = platterRect.halfHeight * pxPerDp

                val miniCx = marginPx + size.width * 0.5f
                val miniCy = marginPx + miniH * 0.5f + miniTransY
                val miniHw = if (isMiniMounted) size.width * 0.5f * miniScale else 0f
                val miniHh = if (isMiniMounted) miniH * 0.5f * miniScale else 0f

                var shaderActive = false
                if (backdrop != null) {
                    val relX = dockPosInRoot.x - backdrop.scenePositionInRoot.x
                    val relY = dockPosInRoot.y - backdrop.scenePositionInRoot.y
                    dockBackdropLayer.clip = true
                    dockBackdropLayer.record(this, layoutDirection, dockIntSize) {
                        translate(left = -(relX - marginPx), top = -(relY - marginPx)) {
                            drawLayer(backdrop.sceneLayer)
                        }
                    }

                    val glowSigmaPx = (tabPhysics.glowSigmaDp * pxPerDp).coerceAtLeast(1f)
                    val glowInv2Var = 0.5f / (glowSigmaPx * glowSigmaPx)
                    val platterUniforms = PlatterUniforms(
                        widthPx = layerW.toFloat(),
                        heightPx = layerH.toFloat(),
                        density = pxPerDp,
                        refraction = snap.refraction,
                        chromaGain = snap.chromaGain,
                        platterCx = platterCx,
                        platterCy = platterCy,
                        platterHw = platterHw,
                        platterHh = platterHh,
                        miniCx = miniCx,
                        miniCy = miniCy,
                        miniHw = miniHw,
                        miniHh = miniHh,
                        miniAlpha = miniAlpha,
                        platterInnerDp = GlassOptics.PLATTER_INNER_DP.toFloat(),
                        platterInnerHeightDp = GlassOptics.PLATTER_INNER_HEIGHT_DP.toFloat(),
                        pillCx = marginPx + pillRect.centerX * pxPerDp,
                        pillCy = marginPx + tabTopPx + pillRect.centerY * pxPerDp,
                        pillHw = pillRect.halfWidth * pxPerDp,
                        pillHh = pillRect.halfHeight * pxPerDp,
                        pillChroma = snap.pillChroma,
                        pillLuma = snap.pillLuma,
                        pillLift = snap.pillLift,
                        restingWeight = (1f - lift).coerceIn(0f, 1f),
                        faceBlack = snap.faceBlack,
                        faceWhite = snap.faceWhite,
                        faceFillAlpha = snap.faceFillAlpha,
                        faceFillGray = snap.faceFillGray,
                        rimChroma = snap.platterRimChroma,
                        rimLuma = snap.platterRimLuma,
                        rimLift = snap.platterRimLift,
                        shadowStrength = snap.platterShadowStrength,
                        glowCx = marginPx + tabPhysics.glowX * pxPerDp,
                        glowCy = marginPx + tabTopPx + tabPhysics.glowY * pxPerDp,
                        glowInv2Var = glowInv2Var,
                        glowAlpha = tabPhysics.glowAlpha,
                        washAmount = (GlassOptics.PRESS_WASH_AMOUNT * tabPhysics.press).toFloat(),
                    )

                    val (mode, platterFx) = backdrop.shaderHost.buildPlatterEffect(
                        nativeCanvas = drawContext.canvas.nativeCanvas,
                        heavySigmaPx = barOptics.heavySigmaDp.toFloat() * pxPerDp,
                        uniforms = platterUniforms,
                        onScheduleFrame2 = { backdrop.scheduleFrame2IfNeeded() },
                    )

                    if (mode != ShaderRenderMode.MATTE_FALLBACK && platterFx != null) {
                        platterLayer.clip = false
                        platterLayer.renderEffect = platterFx
                        platterLayer.record(this, layoutDirection, dockIntSize) {
                            drawLayer(dockBackdropLayer)
                        }
                        translate(left = -marginPx.toFloat(), top = -marginPx.toFloat()) {
                            drawLayer(platterLayer)
                        }
                        shaderActive = true
                    }
                }

                if (!shaderActive) {
                    platterLayer.renderEffect = null
                    if (isMiniMounted) {
                        drawMatteGlassCapsule(
                            topLeft = Offset(miniCx - marginPx - miniHw, miniCy - marginPx - miniHh),
                            size = Size(miniHw * 2f, miniHh * 2f),
                            snapshot = snap,
                            alphaMultiplier = miniAlpha,
                        )
                    }
                    drawMatteGlassCapsule(
                        topLeft = Offset(platterCx - marginPx - platterHw, platterCy - marginPx - platterHh),
                        size = Size(platterHw * 2f, platterHh * 2f),
                        snapshot = snap,
                    )
                    // Matte resting selection pill
                    val pillColor = if (snap.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
                    val pLeft = pillRect.left * pxPerDp
                    val pTop = tabTopPx + pillRect.top * pxPerDp
                    val pW = pillRect.width * pxPerDp
                    val pH = pillRect.height * pxPerDp
                    drawRoundRect(
                        color = pillColor,
                        topLeft = Offset(pLeft, pTop),
                        size = Size(pW, pH),
                        cornerRadius = CornerRadius(pH * 0.5f, pH * 0.5f),
                    )
                }

                // Draw crisp static icons + labels directly on top of platter
                drawTabForeground(offsetX = 0f, offsetY = tabTopPx)

                // Lifted clear liquid glass lens over crisp scene + platter + icons
                if (lift > 0.001f && backdrop != null && shaderActive) {
                    val lensUniforms = LensUniforms(
                        widthPx = layerW.toFloat(),
                        heightPx = layerH.toFloat(),
                        density = pxPerDp,
                        refraction = snap.refraction,
                        lensCx = marginPx + lensRect.centerX * pxPerDp,
                        lensCy = marginPx + tabTopPx + lensRect.centerY * pxPerDp,
                        lensHw = lensRect.halfWidth * pxPerDp,
                        lensHh = lensRect.halfHeight * pxPerDp,
                        liftProgress = lift,
                        fade = (4f * lift).coerceIn(0f, 1f),
                        lensScale = 1f,
                        warpDp = LensOptics.TAB_BAR.warpDp.toFloat(),
                        innerDp = LensOptics.TAB_BAR.innerDp.toFloat(),
                        innerHeightDp = LensOptics.TAB_BAR.innerHeightDp.toFloat(),
                        saturation = LensOptics.TAB_BAR.saturation.toFloat(),
                        faceBlack = LensOptics.TAB_BAR.faceBlack.toFloat(),
                        topShade = LensOptics.TAB_BAR.topShade.toFloat(),
                        rimStrength = LensOptics.TAB_BAR.rimStrength.toFloat(),
                        rimShade = LensOptics.TAB_BAR.rimShade.toFloat(),
                        dispersionScale = LensOptics.TAB_BAR.dispersionScale.toFloat(),
                        rimChroma = snap.lensRimChroma,
                        rimLuma = snap.lensRimLuma,
                        rimLift = snap.lensRimLift,
                        shadowStrength = LensOptics.TAB_BAR.shadowStrength.toFloat(),
                        warpHeightDp = LensOptics.TAB_BAR.warpHeightDp.toFloat(),
                        aberrationDepthDp = LensOptics.TAB_BAR.aberrationDepthDp.toFloat(),
                    )
                    val (lensMode, lensFx) = backdrop.shaderHost.buildLensEffect(
                        nativeCanvas = drawContext.canvas.nativeCanvas,
                        uniforms = lensUniforms,
                        onScheduleFrame2 = { backdrop.scheduleFrame2IfNeeded() },
                    )
                    if (lensMode == ShaderRenderMode.RUNTIME_SHADER && lensFx != null) {
                        lensSceneLayer.clip = false
                        lensSceneLayer.record(this, layoutDirection, dockIntSize) {
                            drawLayer(dockBackdropLayer)
                            drawLayer(platterLayer)
                            drawTabForeground(offsetX = marginPx.toFloat(), offsetY = marginPx + tabTopPx)
                        }
                        lensLayer.clip = false
                        lensLayer.renderEffect = lensFx
                        lensLayer.record(this, layoutDirection, dockIntSize) {
                            drawLayer(lensSceneLayer)
                        }
                        translate(left = -marginPx.toFloat(), top = -marginPx.toFloat()) {
                            drawLayer(lensLayer)
                        }
                    }
                } else {
                    lensLayer.renderEffect = null
                }
            }

            // Addition 2 Mini-Player Capsule Foreground (unmounted completely when settled hidden)
            if (isMiniMounted) {
                val displaySong = lastRetainedSong
                if (displaySong != null) {
                    val activeTokens = AppColorPalettes.tokensFor(snap.isDark)
                    val textPrimary = Color(themeEnv?.tokens?.textPrimaryArgb ?: activeTokens.textPrimaryArgb)
                    val textSecondary = Color(themeEnv?.tokens?.textSecondaryArgb ?: activeTokens.textSecondaryArgb)
                    val dividerTrack = Color(themeEnv?.tokens?.dividerArgb ?: activeTokens.dividerArgb)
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
                    val haloCfg = remember { HaloConfig() }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(DesignTokens.CAPSULE_HEIGHT_DP.dp)
                            .graphicsLayer {
                                translationY = miniPhysics.translationYDp * density.density
                                scaleX = miniPhysics.scale
                                scaleY = miniPhysics.scale
                                alpha = miniPhysics.alpha
                            }
                            .clickable(
                                enabled = miniPhysics.targetVisible,
                                onClick = onOpenNowPlaying,
                            )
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
                                // Coverless mini-player shows the Halo palette inside the 52dp circle (`§5`)
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.sweepGradient(
                                                listOf(
                                                    Color(haloCfg.color0Argb),
                                                    Color(haloCfg.color1Argb),
                                                    Color(haloCfg.color2Argb),
                                                    Color(haloCfg.color0Argb),
                                                ),
                                            ),
                                        ),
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
                                colorFilter = ColorFilter.tint(textPrimary),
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
                                colorFilter = ColorFilter.tint(textPrimary),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Tab bar touch & semantics overlay (stationary at bottom 62dp of dock)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(DesignTokens.CAPSULE_HEIGHT_DP.dp)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val d = density.density
                            tabPhysics.pointerDown(down.position.x.toDouble() / d, down.position.y.toDouble() / d, clockSec)
                            runningTicker = true
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    val chosenIdx = tabPhysics.pointerUp(clockSec)
                                    val chosenTab = tabs[chosenIdx]
                                    currentOnTabSelected(chosenTab)
                                    break
                                } else {
                                    tabPhysics.pointerMove(
                                        change.position.x.toDouble() / d,
                                        change.position.y.toDouble() / d,
                                        clockSec,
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
