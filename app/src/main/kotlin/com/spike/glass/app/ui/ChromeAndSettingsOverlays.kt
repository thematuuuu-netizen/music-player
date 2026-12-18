package com.spike.glass.app.ui

import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spike.glass.app.data.Album
import com.spike.glass.app.data.AppSettingsState
import com.spike.glass.app.data.Artist
import com.spike.glass.app.data.COVER_COUNT
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.Song
import com.spike.glass.app.glass.BatterySafeLiquidGlassView
import com.spike.glass.app.glass.LiquidumGlassButton
import com.spike.glass.app.glass.LiquidumPressIconButton
import com.spike.glass.app.glass.LiquidumSwitch
import com.spike.glass.app.glass.LocalGlassBackdrop
import com.spike.glass.app.glass.LocalGlassThemeEnv
import com.spike.glass.app.glass.Qwea0GlassConfigs
import com.spike.glass.app.glass.strictIconInk
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.design.player.PlaybackRateMath
import com.spike.glass.design.player.UserPlaylist
import com.spike.glass.design.tokens.AccentPalette
import com.spike.glass.design.tokens.AppColorTokens
import com.spike.glass.design.tokens.AppFontChoice
import com.spike.glass.design.tokens.ArtworkScrimTokens
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.EqPreset
import com.spike.glass.design.tokens.GlassTab
import com.spike.glass.design.tokens.MotionStyleChoice
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import java.util.Locale

enum class SettingsSectionTab(val label: String) {
    ALL("All"),
    APPEARANCE("Appearance"),
    AUDIO("Audio & EQ"),
    ACCESSIBILITY("Accessibility"),
}

/**
 * Persistent top-right Search & Settings `CLEAR` glass buttons with Liquidum `_BarMotion`
 * enter/exit springs (`lib/src/bars/transition.dart`: emerge omega=20 zeta=0.7, fade omega=13.5).
 */
private object SearchMorphAnchor {
    var buttonWindowRect: Rect? by mutableStateOf(null)
    var morphActive: Boolean by mutableStateOf(false)
    var capsuleReady: Boolean by mutableStateOf(false)
}

private fun morphLerp(a: Float, b: Float, f: Float): Float = a + (b - a) * f

@Composable
fun TopRightPersistentChrome(
    visible: Boolean,
    reduceMotion: Boolean,
    onSearchClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backdrop = LocalGlassBackdrop.current
    val targetScale = if (visible) 1f else 0.5f
    val targetAlpha = if (visible) 1f else 0f

    val animScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (reduceMotion) snap() else if (visible) {
            spring(dampingRatio = 0.7f, stiffness = 400f)
        } else {
            spring(dampingRatio = 0.93f, stiffness = 829f)
        },
        label = "topBarScale",
    )
    val animAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = if (reduceMotion) snap() else if (visible) {
            spring(dampingRatio = 1f, stiffness = 182f)
        } else {
            spring(dampingRatio = 1f, stiffness = 900f)
        },
        label = "topBarAlpha",
    )

    val isTransitioning = (visible && animAlpha < 0.999f) || (!visible && animAlpha > 0.002f)
    DisposableEffect(backdrop, isTransitioning) {
        val endMotion = if (isTransitioning) backdrop?.beginAnimationMotion() else null
        onDispose { endMotion?.invoke() }
    }

    if (!visible && animAlpha <= 0.002f) return

    Row(
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.MIN_TOUCH_SPACING_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .statusBarsPadding()
            .padding(top = DesignTokens.SPACE_SM_MD_DP.dp, end = DesignTokens.SPACE_MD_DP.dp),
    ) {
        Box(
            modifier = Modifier
                .onGloballyPositioned { coords ->
                    if (visible && animScale >= 0.999f) {
                        SearchMorphAnchor.buttonWindowRect = coords.boundsInWindow()
                    }
                }
                .graphicsLayer {
                    val hideForMerge = SearchMorphAnchor.morphActive &&
                        SearchMorphAnchor.buttonWindowRect != null &&
                        SearchMorphAnchor.capsuleReady &&
                        !reduceMotion &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    if (hideForMerge) {
                        alpha = 0f
                    } else {
                        scaleX = animScale
                        scaleY = animScale
                        alpha = animAlpha.coerceIn(0f, 1f)
                    }
                },
        ) {
            LiquidumGlassButton(
                icon = AppIcons.Search,
                contentDescription = "Search",
                enabled = visible,
                onClick = onSearchClick,
                pressLight = true,
            )
        }
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = animScale
                scaleY = animScale
                alpha = animAlpha.coerceIn(0f, 1f)
            },
        ) {
            LiquidumGlassButton(
                pressLight = true,
                icon = AppIcons.Menu,
                contentDescription = "Settings and navigation menu",
                enabled = visible,
                onClick = onMenuClick,
            )
        }
    }
}

@Composable
fun SearchOverlayPanel(
    visible: Boolean,
    queryState: TextFieldState,
    listState: LazyListState,
    reduceMotion: Boolean,
    songs: List<Song>,
    albums: List<Album>,
    artists: List<Artist>,
    playlists: List<UserPlaylist>,
    coverOverrides: Map<Int, Int>,
    titleOverrides: Map<Int, String> = emptyMap(),
    artistOverrides: Map<Int, String> = emptyMap(),
    favoriteSongIds: Set<Int>,
    loadedSongId: Int?,
    isPlaying: Boolean,
    bottomInsetDp: Float,
    tokens: AppColorTokens,
    onDismiss: () -> Unit,
    onPlaySong: (Song, List<Song>) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onOpenPlaylist: (UserPlaylist) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onOpenSongMore: (Song) -> Unit,
    backdropSource: View? = null,
    reduceTransparency: Boolean = false,
) {
    val backdrop = LocalGlassBackdrop.current
    val glassTheme = LocalGlassThemeEnv.current
    val openProgress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else if (visible) {
            spring(dampingRatio = 0.80f, stiffness = 438.6f)
        } else {
            spring(dampingRatio = 1f, stiffness = 520f)
        },
        label = "searchOpen",
    )
    val fadeProgress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else if (visible) {
            spring(dampingRatio = 1f, stiffness = 620f)
        } else {
            spring(dampingRatio = 1f, stiffness = 750f)
        },
        label = "searchFade",
    )
    val focusScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.92f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 438.6f),
        label = "searchFocus",
    )

    val useLiquidMerge = !reduceMotion && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val isTransitioning = (visible && (fadeProgress < 0.999f || openProgress < 0.999f)) ||
        (!visible && (fadeProgress > 0.002f || openProgress > 0.002f))
    val isMergeActive = useLiquidMerge && (visible || openProgress > 0.002f || fadeProgress > 0.002f)

    var morphGlassView by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }
    var restGlassView by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }

    DisposableEffect(isMergeActive) {
        SearchMorphAnchor.morphActive = isMergeActive
        if (!isMergeActive) {
            SearchMorphAnchor.capsuleReady = false
        }
        onDispose {
            if (isMergeActive) {
                SearchMorphAnchor.morphActive = false
                SearchMorphAnchor.capsuleReady = false
            }
        }
    }
    DisposableEffect(backdrop, isTransitioning) {
        val endMotion = if (isTransitioning) backdrop?.beginAnimationMotion() else null
        onDispose { endMotion?.invoke() }
    }
    DisposableEffect(backdrop, morphGlassView) {
        val view = morphGlassView
        if (backdrop != null && view != null) backdrop.registerGlassView(view)
        onDispose { if (backdrop != null && view != null) backdrop.unregisterGlassView(view) }
    }
    DisposableEffect(backdrop, restGlassView) {
        val view = restGlassView
        if (backdrop != null && view != null) backdrop.registerGlassView(view)
        onDispose { if (backdrop != null && view != null) backdrop.unregisterGlassView(view) }
    }

    if (!visible && fadeProgress <= 0.002f && openProgress <= 0.002f) return

    val font = LocalAppFontFamily.current
    val bg = Color(tokens.backgroundArgb)
    val surface = Color(tokens.surfaceArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)

    val query = queryState.text.toString().trim()

    val matchedSongs = remember(query, songs, titleOverrides, artistOverrides) {
        if (query.isEmpty()) songs.take(12)
        else songs.filter {
            val t = CoverLoader.resolvedTitle(it, titleOverrides)
            val a = CoverLoader.resolvedArtist(it, artistOverrides)
            t.contains(query, ignoreCase = true) ||
                a.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true)
        }
    }
    val matchedAlbums = remember(query, albums) {
        if (query.isEmpty()) emptyList()
        else albums.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true)
        }
    }
    val matchedArtists = remember(query, artists) {
        if (query.isEmpty()) emptyList()
        else artists.filter { it.name.contains(query, ignoreCase = true) }
    }
    val matchedPlaylists = remember(query, playlists) {
        if (query.isEmpty()) emptyList()
        else playlists.filter { it.name.contains(query, ignoreCase = true) }
    }

    val searchInteractionSource = remember { MutableInteractionSource() }
    val overscrollDensity = LocalDensity.current.density
    val overscrollScope = rememberCoroutineScope()
    val overscroll = remember(overscrollDensity) {
        SongListOverScrollState(overscrollScope, overscrollDensity)
    }
    val density = LocalDensity.current
    val densityPx = density.density
    val isDark = glassTheme?.appearanceSnapshot?.isDark ?: false
    val effectiveReduceTransparency = reduceTransparency || (glassTheme?.reduceTransparency ?: false)
    val radiusMdPx = with(density) { DesignTokens.RADIUS_MD_DP.dp.toPx() }
    var morphOriginX by remember { mutableStateOf(0f) }
    var morphOriginY by remember { mutableStateOf(0f) }
    var capsuleWindowRect by remember { mutableStateOf<Rect?>(null) }
    var headerHeightPx by remember { mutableStateOf(0) }

    val tClamped = openProgress.coerceIn(0f, 1f)
    val scrimAlpha = fadeProgress.coerceIn(0f, 1f)
    val resultsAlpha = if (useLiquidMerge) {
        ((scrimAlpha - 0.55f) / 0.45f).coerceIn(0f, 1f)
    } else {
        scrimAlpha
    }
    val capsuleTextAlpha = if (useLiquidMerge) {
        ((tClamped - 0.55f) / 0.30f).coerceIn(0f, 1f)
    } else {
        1f
    }

    val capWin = capsuleWindowRect
    val btnWin = SearchMorphAnchor.buttonWindowRect
    val capLocal = capWin?.let {
        Rect(it.left - morphOriginX, it.top - morphOriginY, it.right - morphOriginX, it.bottom - morphOriginY)
    }
    val btnLocal = btnWin?.let {
        Rect(it.left - morphOriginX, it.top - morphOriginY, it.right - morphOriginX, it.bottom - morphOriginY)
    }

    val hasMorphRects = btnLocal != null && capLocal != null
    val fallbackNoBtnAnchor = useLiquidMerge && btnLocal == null && capLocal != null
    val isAtRest = visible && openProgress >= 0.995f
    val showMorphOverlay = useLiquidMerge &&
        isMergeActive &&
        !isAtRest &&
        hasMorphRects
    val capsuleRestAlpha = if (!useLiquidMerge || isAtRest || fallbackNoBtnAnchor) 1f else 0f
    val morphAlpha = if (showMorphOverlay) 1f else 0f

    DisposableEffect(isMergeActive, hasMorphRects) {
        SearchMorphAnchor.capsuleReady = isMergeActive && hasMorphRects
        onDispose {}
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val pos = coords.positionInWindow()
                morphOriginX = pos.x
                morphOriginY = pos.y
            },
    ) {
        // Layer 1: background scrim & tap blocker
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = scrimAlpha
                }
                .background(bg)
                .clickable(
                    interactionSource = searchInteractionSource,
                    indication = null,
                    enabled = visible,
                    onClick = {},
                ),
        )

        // Layer 2: results list positioned below the measured search header
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!useLiquidMerge) {
                        transformOrigin = TransformOrigin(0.92f, 0.05f)
                        val s = 0.88f + 0.12f * openProgress
                        scaleX = s
                        scaleY = s
                    }
                    translationY = (1f - tClamped) * 14.dp.toPx()
                    alpha = resultsAlpha
                },
        ) {
            Spacer(modifier = Modifier.padding(top = with(density) { headerHeightPx.toDp() }))
            val resultChevronInk = strictIconInk(isDark)
            CompositionLocalProvider(LocalOverscrollFactory provides null) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { overscroll.setViewport(it.width, it.height) }
                        .nestedScroll(overscroll)
                        .clipToBounds()
                        .graphicsLayer {
                            translationX = overscroll.displayOffsetPx.x
                            translationY = overscroll.displayOffsetPx.y
                        },
                    contentPadding = PaddingValues(bottom = (bottomInsetDp + DesignTokens.SPACE_MD_DP).dp),
                ) {
                    item(key = "sr_songs_lbl") {
                        SearchGroupLabel(if (query.isEmpty()) "Quick Songs" else "Songs (${matchedSongs.size})", tokens)
                    }
                    items(matchedSongs, key = { "sr_s_${it.id}" }) { song ->
                        OpaqueSongRow(
                            song = song,
                            coverIndex = CoverLoader.resolvedCoverIndex(song, coverOverrides),
                            coverSource = CoverLoader.resolvedCoverSource(song, coverOverrides),
                            titleText = CoverLoader.resolvedTitle(song, titleOverrides),
                            artistText = CoverLoader.resolvedArtist(song, artistOverrides),
                            isCurrent = loadedSongId == song.id,
                            isPlaying = isPlaying && loadedSongId == song.id,
                            isFavorite = song.id in favoriteSongIds,
                            tokens = tokens,
                            onClick = { onPlaySong(song, songs) },
                            onToggleFavorite = { onToggleFavorite(song.id) },
                            onMoreClick = { onOpenSongMore(song) },
                        )
                    }
                    if (matchedAlbums.isNotEmpty()) {
                        item(key = "sr_albums_lbl") {
                            SearchGroupLabel("Albums", tokens)
                        }
                        items(matchedAlbums, key = { "sr_al_${it.id}" }) { album ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                                    .clickable {
                                        onOpenAlbum(album)
                                        onDismiss()
                                    }
                                    .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = 10.dp),
                            ) {
                                BasicText(
                                    text = "${album.title} — ${album.artist}",
                                    style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 16.sp),
                                    modifier = Modifier.weight(1f),
                                )
                                Image(
                                    imageVector = AppIcons.ChevronRight,
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(resultChevronInk),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    if (matchedArtists.isNotEmpty()) {
                        item(key = "sr_artists_lbl") {
                            SearchGroupLabel("Artists", tokens)
                        }
                        items(matchedArtists, key = { "sr_ar_${it.id}" }) { artist ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                                    .clickable {
                                        onOpenArtist(artist)
                                        onDismiss()
                                    }
                                    .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = 10.dp),
                            ) {
                                BasicText(
                                    text = artist.name,
                                    style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 16.sp),
                                    modifier = Modifier.weight(1f),
                                )
                                Image(
                                    imageVector = AppIcons.ChevronRight,
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(resultChevronInk),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    if (matchedPlaylists.isNotEmpty()) {
                        item(key = "sr_pl_lbl") {
                            SearchGroupLabel("Playlists", tokens)
                        }
                        items(matchedPlaylists, key = { "sr_pl_${it.id}" }) { pl ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                                    .clickable {
                                        onOpenPlaylist(pl)
                                        onDismiss()
                                    }
                                    .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = 10.dp),
                            ) {
                                BasicText(
                                    text = "${pl.name} (${pl.songIds.size})",
                                    style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 16.sp),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Layer 3: true QWEA0 Liquid Merge (setPrimaryShape + setSecondaryShape smin blend, API 33+)
        if (showMorphOverlay) {
            val btn = btnLocal!!
            val cap = capLocal!!
            val morphHeightPx = (maxOf(cap.bottom, btn.bottom) + 40f * densityPx)
                .coerceAtLeast(120f * densityPx)
            val isFg = backdrop?.isForeground ?: true
            val configKey = Qwea0GlassConfigs.configKey(
                shortSidePx = btn.height,
                isDark = isDark,
                reduceTransparency = effectiveReduceTransparency,
                isForeground = isFg,
                isDynamic = true,
                backdropSource = backdropSource,
            )

            AndroidView(
                factory = { ctx ->
                    BatterySafeLiquidGlassView(ctx).also { view ->
                        Qwea0GlassConfigs.applyClearButton(
                            view = view,
                            shortSidePx = btn.height,
                            isDark = isDark,
                            reduceTransparency = effectiveReduceTransparency,
                            isForeground = isFg,
                            isDynamic = true,
                            backdropSource = backdropSource,
                        )
                        view.appliedConfigKey = configKey
                        morphGlassView = view
                    }
                },
                update = { view ->
                    morphGlassView = view
                    if (view.appliedConfigKey != configKey) {
                        Qwea0GlassConfigs.applyClearButton(
                            view = view,
                            shortSidePx = btn.height,
                            isDark = isDark,
                            reduceTransparency = effectiveReduceTransparency,
                            isForeground = isFg,
                            isDynamic = true,
                            backdropSource = backdropSource,
                        )
                        view.appliedConfigKey = configKey
                    }
                    view.alpha = morphAlpha

                    val p = openProgress
                    val rawLeft = morphLerp(btn.left, cap.left, p)
                    val rawRight = morphLerp(btn.right, cap.right, p)
                    val left = rawLeft.coerceAtMost(rawRight - 2f)
                    val right = rawRight.coerceAtLeast(left + 2f)
                    val rawTop = morphLerp(btn.top, cap.top, p)
                    val rawBottom = morphLerp(btn.bottom, cap.bottom, p)
                    val bottom = rawBottom.coerceAtLeast(rawTop + 2f)
                    val btnRadius = minOf(btn.width, btn.height) / 2f
                    val capRadius = minOf(cap.height / 2f, radiusMdPx)
                    val primaryCorner = morphLerp(btnRadius, capRadius, tClamped)

                    view.setPrimaryShape(RectF(left, rawTop, right, bottom), primaryCorner)

                    if (tClamped > 0.005f && tClamped < 0.995f) {
                        val btnCx = (btn.left + btn.right) / 2f
                        val btnCy = (btn.top + btn.bottom) / 2f
                        val secCx = morphLerp(btnCx, cap.right - btnRadius, (tClamped * 0.45f).coerceIn(0f, 1f))
                        val secHalf = btnRadius * (1f - tClamped * 0.72f).coerceAtLeast(0.08f)
                        val smoothingPx = (sin(tClamped * PI.toFloat()) * 28f * densityPx).coerceIn(0f, 200f)
                        view.setSecondaryShape(
                            rect = RectF(secCx - secHalf, btnCy - secHalf, secCx + secHalf, btnCy + secHalf),
                            cornerRadiusPx = 999f,
                            smoothing = smoothingPx,
                        )
                    } else {
                        view.setSecondaryShape(null, 999f, 0f)
                    }
                },
                onRelease = { view ->
                    if (morphGlassView === view) morphGlassView = null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(with(density) { morphHeightPx.toDp() }),
            )
        }

        // Layer 4: unscaled search bar header (exact focus, query, clear, Done behavior)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { headerHeightPx = it.height }
                .statusBarsPadding()
                .padding(top = DesignTokens.SPACE_SM_DP.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp)
                    .graphicsLayer {
                        if (!useLiquidMerge) {
                            transformOrigin = TransformOrigin(1f, 0.5f)
                            scaleX = focusScale
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                        .onGloballyPositioned { coords ->
                            capsuleWindowRect = coords.boundsInWindow()
                        },
                ) {
                    // Resting search capsule uses the exact same QWEA0 glass material as the Home button.
                    // Always composed so onGloballyPositioned measures frame 0; hard handoff via alpha 0f/1f.
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer { alpha = capsuleRestAlpha },
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                FrameLayout(ctx).apply {
                                    val surfaceView = View(ctx).apply {
                                        val color = bg.toArgb()
                                        setBackgroundColor(color)
                                        tag = color
                                        visibility = if (backdropSource != null) View.GONE else View.VISIBLE
                                    }
                                    addView(
                                        surfaceView,
                                        FrameLayout.LayoutParams(
                                            FrameLayout.LayoutParams.MATCH_PARENT,
                                            FrameLayout.LayoutParams.MATCH_PARENT,
                                        ),
                                    )
                                    val glassView = BatterySafeLiquidGlassView(ctx)
                                    val effectiveSource = backdropSource ?: surfaceView
                                    val initShortSidePx = with(density) { DesignTokens.MIN_TOUCH_TARGET_DP.dp.toPx() }
                                    val isFg = backdrop?.isForeground ?: true
                                    val isDyn = backdrop?.isDynamicActive ?: false
                                    val initKey = Qwea0GlassConfigs.configKey(
                                        shortSidePx = initShortSidePx,
                                        isDark = isDark,
                                        reduceTransparency = effectiveReduceTransparency,
                                        isForeground = isFg,
                                        isDynamic = isDyn,
                                        backdropSource = effectiveSource,
                                    )
                                    Qwea0GlassConfigs.applyClearButton(
                                        view = glassView,
                                        shortSidePx = initShortSidePx,
                                        isDark = isDark,
                                        reduceTransparency = effectiveReduceTransparency,
                                        isForeground = isFg,
                                        isDynamic = isDyn,
                                        backdropSource = effectiveSource,
                                    )
                                    glassView.appliedConfigKey = initKey
                                    addView(
                                        glassView,
                                        FrameLayout.LayoutParams(
                                            FrameLayout.LayoutParams.MATCH_PARENT,
                                            FrameLayout.LayoutParams.MATCH_PARENT,
                                        ),
                                    )
                                    restGlassView = glassView
                                }
                            },
                            update = { host ->
                                val surfaceView = host.getChildAt(0)
                                val glassView = host.getChildAt(1) as? BatterySafeLiquidGlassView
                                    ?: return@AndroidView
                                restGlassView = glassView
                                val bgColor = bg.toArgb()
                                if (surfaceView.tag != bgColor) {
                                    surfaceView.setBackgroundColor(bgColor)
                                    surfaceView.tag = bgColor
                                }
                                val desiredVis = if (backdropSource == null) View.VISIBLE else View.GONE
                                if (surfaceView.visibility != desiredVis) {
                                    surfaceView.visibility = desiredVis
                                }
                                val effectiveSource = backdropSource ?: surfaceView
                                if (glassView.backdropSource !== effectiveSource) {
                                    glassView.backdropSource = effectiveSource
                                }
                                val measuredW = if (host.width > 0) host.width.toFloat() else (capsuleWindowRect?.width ?: 0f)
                                val measuredH = if (host.height > 0) host.height.toFloat() else (capsuleWindowRect?.height ?: 0f)
                                val shortSidePx = (if (measuredH > 1f) measuredH else with(density) { DesignTokens.MIN_TOUCH_TARGET_DP.dp.toPx() })
                                val isFg = backdrop?.isForeground ?: true
                                val isDyn = backdrop?.isDynamicActive ?: false
                                val cfg = Qwea0GlassConfigs.configKey(
                                    shortSidePx = shortSidePx,
                                    isDark = isDark,
                                    reduceTransparency = effectiveReduceTransparency,
                                    isForeground = isFg,
                                    isDynamic = isDyn,
                                    backdropSource = effectiveSource,
                                )
                                if (glassView.appliedConfigKey != cfg) {
                                    Qwea0GlassConfigs.applyClearButton(
                                        view = glassView,
                                        shortSidePx = shortSidePx,
                                        isDark = isDark,
                                        reduceTransparency = effectiveReduceTransparency,
                                        isForeground = isFg,
                                        isDynamic = isDyn,
                                        backdropSource = effectiveSource,
                                    )
                                    glassView.appliedConfigKey = cfg
                                    glassView.invalidate()
                                }
                                if (measuredW > 1f && measuredH > 1f) {
                                    val capRadius = minOf(measuredH / 2f, radiusMdPx)
                                    glassView.setPrimaryShape(RectF(0f, 0f, measuredW, measuredH), capRadius)
                                    glassView.setSecondaryShape(null, 999f, 0f)
                                }
                            },
                            onRelease = { host ->
                                val glassView = host.getChildAt(1) as? BatterySafeLiquidGlassView
                                if (glassView != null && restGlassView === glassView) restGlassView = null
                            },
                            modifier = Modifier.matchParentSize(),
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                            .graphicsLayer { alpha = capsuleTextAlpha }
                            .padding(horizontal = DesignTokens.SPACE_SM_MD_DP.dp),
                    ) {
                        val iconInk = strictIconInk(isDark)
                        Image(
                            imageVector = AppIcons.Search,
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(iconInk),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(DesignTokens.SPACE_SM_DP.dp))
                        BasicTextField(
                            state = queryState,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            textStyle = TextStyle(fontFamily = font, color = textPrimary, fontSize = 16.sp),
                            cursorBrush = SolidColor(accent),
                            decorator = TextFieldDecorator { inner ->
                                Box(modifier = Modifier.padding(vertical = 10.dp)) {
                                    if (queryState.text.isEmpty()) {
                                        BasicText(
                                            text = "Search songs, albums, artists...",
                                            style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 16.sp),
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (query.isNotEmpty()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                                    .clip(CircleShape)
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Clear search"
                                    }
                                    .clickable { queryState.clearText() },
                            ) {
                                Image(
                                    imageVector = AppIcons.Close,
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(iconInk),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.width(DesignTokens.SPACE_SM_DP.dp))
                Box(
                    modifier = Modifier.graphicsLayer {
                        alpha = capsuleTextAlpha
                        if (useLiquidMerge) {
                            transformOrigin = TransformOrigin(1f, 0.5f)
                            scaleX = focusScale
                        }
                    },
                ) {
                    PrimaryActionPill(
                        label = "Done",
                        container = surface,
                        contentColor = accent,
                        onClick = onDismiss,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchGroupLabel(title: String, tokens: AppColorTokens) {
    val font = LocalAppFontFamily.current
    BasicText(
        text = title,
        style = TextStyle(
            fontFamily = font,
            color = Color(tokens.textSecondaryArgb),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        modifier = Modifier.padding(
            start = DesignTokens.SPACE_MD_DP.dp,
            end = DesignTokens.SPACE_MD_DP.dp,
            top = DesignTokens.SPACE_SM_MD_DP.dp,
            bottom = DesignTokens.SPACE_XS_DP.dp,
        ),
    )
}

/**
 * Combined Navigation Drawer + Searchable Settings Panel (`§5`: hamburger drawer + Appearance,
 * Tab Labels toggle [OFF default], Theme/Palette, Whole-app Font, Music Pitch/EQ).
 * Every toggle uses `LiquidumSwitch` — zero Material switches anywhere.
 */
@Composable
fun DrawerAndSettingsPanel(
    settings: AppSettingsState,
    effectiveDark: Boolean,
    effectiveReduceMotion: Boolean,
    tokens: AppColorTokens,
    onSelectTab: (GlassTab) -> Unit,
    onToggleTabLabels: (Boolean) -> Unit,
    onSetDarkOverride: (Boolean?) -> Unit,
    onSetPalette: (AccentPalette) -> Unit,
    onSetFontChoice: (String) -> Unit,
    onSetMotionStyle: (String) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onSetEqBands: (List<Float>) -> Unit,
    onSetReduceTransparency: (Boolean) -> Unit,
    onSetReduceMotion: (Boolean?) -> Unit,
    onSetHighContrast: (Boolean) -> Unit,
    onOpenNowPlaying: () -> Unit,
    hasActiveTrack: Boolean,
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

    var activeSection by remember { mutableStateOf(SettingsSectionTab.ALL) }
    val searchState = rememberTextFieldState()
    val filter = searchState.text.toString().trim().lowercase()

    fun matchesFilter(vararg keywords: String): Boolean =
        filter.isEmpty() || keywords.any { it.lowercase().contains(filter) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(ArtworkScrimTokens.MODAL_DIM_ARGB))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth(0.92f)
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(DesignTokens.SPACE_SM_MD_DP.dp)
                .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .background(surface)
                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .clickable(enabled = false) {}
                .padding(DesignTokens.SPACE_MD_DP.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BasicText(
                    text = "Drawer & Settings",
                    style = TextStyle(
                        fontFamily = font,
                        color = textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.weight(1f),
                )
                LiquidumPressIconButton(
                    icon = AppIcons.Close,
                    contentDescription = "Close Settings",
                    onClick = onDismiss,
                )
            }

            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_DP.dp))

            // Drawer quick-navigation strip across all 6 tabs + Now Playing
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                if (hasActiveTrack) {
                    PrimaryActionPill(
                        label = "Now Playing",
                        container = accent,
                        contentColor = onAccent,
                        onClick = {
                            onDismiss()
                            onOpenNowPlaying()
                        },
                    )
                }
                GlassTab.entries.forEach { tab ->
                    PrimaryActionPill(
                        label = tab.label,
                        container = cardBg,
                        contentColor = textPrimary,
                        onClick = {
                            onSelectTab(tab)
                            onDismiss()
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_MD_DP.dp))

            // Searchable settings filter (`levyra-reference.md`)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                    .clip(RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
                    .background(cardBg)
                    .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                BasicTextField(
                    state = searchState,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = TextStyle(fontFamily = font, color = textPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(accent),
                    decorator = TextFieldDecorator { inner ->
                        Box {
                            if (searchState.text.isEmpty()) {
                                BasicText(
                                    text = "Search settings (labels, theme, font, pitch, eq)...",
                                    style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 14.sp),
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_DP.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                SettingsSectionTab.entries.forEach { sec ->
                    val sel = activeSection == sec
                    PrimaryActionPill(
                        label = sec.label,
                        container = if (sel) accent else cardBg,
                        contentColor = if (sel) onAccent else textPrimary,
                        onClick = { activeSection = sec },
                    )
                }
            }

            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_MD_DP.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_MD_DP.dp),
            ) {
                val showAppearance = activeSection == SettingsSectionTab.ALL || activeSection == SettingsSectionTab.APPEARANCE
                val showAudio = activeSection == SettingsSectionTab.ALL || activeSection == SettingsSectionTab.AUDIO
                val showA11y = activeSection == SettingsSectionTab.ALL || activeSection == SettingsSectionTab.ACCESSIBILITY

                if (showAppearance) {
                    if (matchesFilter("tab", "label", "dock", "appearance")) {
                        SettingsSwitchRow(
                            title = "Show tab labels",
                            subtitle = "Display text under bottom dock icons (off by default)",
                            checked = settings.showTabLabels,
                            onCheckedChange = onToggleTabLabels,
                            tokens = tokens,
                        )
                    }

                    if (matchesFilter("theme", "dark", "light", "system", "appearance")) {
                        SettingsGroupCard(title = "Theme", tokens = tokens) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                            ) {
                                listOf(
                                    null to "System",
                                    false to "Light",
                                    true to "Dark",
                                ).forEach { (overrideVal, label) ->
                                    val selected = settings.darkModeOverride == overrideVal
                                    PrimaryActionPill(
                                        label = label,
                                        container = if (selected) accent else Color(tokens.surfaceSubtleArgb),
                                        contentColor = if (selected) onAccent else textPrimary,
                                        onClick = { onSetDarkOverride(overrideVal) },
                                    )
                                }
                            }
                        }
                    }

                    if (matchesFilter("palette", "color", "theme", "accent")) {
                        SettingsGroupCard(title = "Color Palette", tokens = tokens) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                            ) {
                                AccentPalette.entries.forEach { pal ->
                                    val selected = settings.palette == pal
                                    val swatchColor = Color(if (effectiveDark) pal.darkAccentArgb else pal.lightAccentArgb)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                                            .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                                            .background(if (selected) accent else Color(tokens.surfaceSubtleArgb))
                                            .clickable { onSetPalette(pal) }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(swatchColor)
                                                .border(1.dp, divider, CircleShape),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        BasicText(
                                            text = pal.title,
                                            style = TextStyle(
                                                fontFamily = font,
                                                color = if (selected) onAccent else textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (matchesFilter("font", "typography", "text", "appearance")) {
                        SettingsGroupCard(title = "Whole-App Font", tokens = tokens) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                            ) {
                                AppFontChoice.entries.forEach { choice ->
                                    val selected = settings.fontChoiceId == choice.id
                                    PrimaryActionPill(
                                        label = choice.label,
                                        container = if (selected) accent else Color(tokens.surfaceSubtleArgb),
                                        contentColor = if (selected) onAccent else textPrimary,
                                        onClick = { onSetFontChoice(choice.id) },
                                    )
                                }
                            }
                        }
                    }

                    if (matchesFilter("animation", "motion", "spring", "feel")) {
                        SettingsGroupCard(title = "Animation Feel", tokens = tokens) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                            ) {
                                MotionStyleChoice.entries.forEach { choice ->
                                    val selected = settings.motionStyleId == choice.id
                                    PrimaryActionPill(
                                        label = choice.label,
                                        container = if (selected) accent else Color(tokens.surfaceSubtleArgb),
                                        contentColor = if (selected) onAccent else textPrimary,
                                        onClick = { onSetMotionStyle(choice.id) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (showAudio) {
                    if (matchesFilter("pitch", "tone", "audio", "playback")) {
                        AudioParameterStepperCard(
                            title = "Pitch Shift",
                            valueText = PlaybackRateMath.formatSemitones(settings.playbackPitch),
                            tokens = tokens,
                            onDecrease = { onSetPitch(PlaybackRateMath.stepPitchBySemitone(settings.playbackPitch, -1)) },
                            onReset = { onSetPitch(1.0f) },
                            onIncrease = { onSetPitch(PlaybackRateMath.stepPitchBySemitone(settings.playbackPitch, 1)) },
                            decreaseLabel = "− 1 st",
                            resetLabel = "0 st Reset",
                            increaseLabel = "+ 1 st",
                        )
                    }

                    if (matchesFilter("eq", "equalizer", "bass", "audio")) {
                        SettingsSwitchRow(
                            title = "Simple 5-Band Equalizer",
                            subtitle = "Live biquad filter on playback PCM stream",
                            checked = settings.eqEnabled,
                            onCheckedChange = onSetEqEnabled,
                            tokens = tokens,
                        )
                        SettingsGroupCard(title = "EQ Presets & Bands", tokens = tokens) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                            ) {
                                EqPreset.entries.forEach { preset ->
                                    val matches = settings.eqBandsDb == preset.bandsDb
                                    PrimaryActionPill(
                                        label = preset.label,
                                        container = if (matches) accent else Color(tokens.surfaceSubtleArgb),
                                        contentColor = if (matches) onAccent else textPrimary,
                                        onClick = {
                                            if (!settings.eqEnabled) onSetEqEnabled(true)
                                            onSetEqBands(preset.bandsDb)
                                        },
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_MD_DP.dp))
                            EqBandControls(
                                bandsDb = settings.eqBandsDb,
                                enabled = settings.eqEnabled,
                                tokens = tokens,
                                onUpdateBand = { bandIdx, newGain ->
                                    val next = settings.eqBandsDb.toMutableList()
                                    while (next.size < 5) next.add(0f)
                                    next[bandIdx] = newGain.coerceIn(-12f, 12f)
                                    onSetEqBands(next)
                                },
                            )
                        }
                    }
                }

                if (showA11y) {
                    if (matchesFilter("transparency", "reduce", "accessibility", "glass")) {
                        SettingsSwitchRow(
                            title = "Reduce transparency",
                            subtitle = "High-frost solid backing (`20dp` sigma, zero refraction)",
                            checked = settings.reduceTransparency,
                            onCheckedChange = onSetReduceTransparency,
                            tokens = tokens,
                        )
                    }
                    if (matchesFilter("motion", "reduce", "accessibility")) {
                        SettingsSwitchRow(
                            title = "Reduce motion",
                            subtitle = "Disables swell/tilt springs and Halo animation",
                            checked = effectiveReduceMotion,
                            onCheckedChange = { onSetReduceMotion(it) },
                            tokens = tokens,
                        )
                    }
                    if (matchesFilter("contrast", "accessibility", "high")) {
                        SettingsSwitchRow(
                            title = "High contrast",
                            subtitle = "Stronger hairline rims and text legibility",
                            checked = settings.highContrast,
                            onCheckedChange = onSetHighContrast,
                            tokens = tokens,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tokens: AppColorTokens,
) {
    val font = LocalAppFontFamily.current
    val cardBg = Color(tokens.surfaceArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val divider = Color(tokens.dividerArgb)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
            .background(cardBg)
            .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
            .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = 10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = TextStyle(
                    fontFamily = font,
                    color = textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
            BasicText(
                text = subtitle,
                style = TextStyle(
                    fontFamily = font,
                    color = textSecondary,
                    fontSize = 12.sp,
                ),
            )
        }
        Spacer(modifier = Modifier.width(DesignTokens.SPACE_SM_DP.dp))
        LiquidumSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            labelDescription = title,
        )
    }
}

@Composable
fun SettingsGroupCard(
    title: String,
    tokens: AppColorTokens,
    content: @Composable () -> Unit,
) {
    val font = LocalAppFontFamily.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
            .background(Color(tokens.surfaceArgb))
            .border(1.dp, Color(tokens.dividerArgb), RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
            .padding(DesignTokens.SPACE_MD_DP.dp),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                fontFamily = font,
                color = Color(tokens.textPrimaryArgb),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_DP.dp))
        content()
    }
}

@Composable
fun PlaybackSpeedRulerCard(
    value: Float,
    tokens: AppColorTokens,
    onValueChange: (Float) -> Unit,
    onReset: () -> Unit,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val currentValue = rememberUpdatedState(value)
    val currentOnValueChange = rememberUpdatedState(onValueChange)
    val display = String.format(Locale.ROOT, "%.2fx", value)
    val primary = Color(tokens.textPrimaryArgb)
    val secondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val backdrop = LocalGlassBackdrop.current
    val bubbleSurfaceColor = Color(tokens.surfaceArgb)
    val glassTheme = LocalGlassThemeEnv.current
    val fontFamily = LocalAppFontFamily.current
    val bubbleTypeface = remember(fontFamily) {
        val familyTypeface = when (fontFamily) {
            FontFamily.Serif -> Typeface.SERIF
            FontFamily.Monospace -> Typeface.MONOSPACE
            FontFamily.SansSerif -> Typeface.SANS_SERIF
            else -> Typeface.DEFAULT
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(familyTypeface, 600, false)
        } else {
            Typeface.create(familyTypeface, Typeface.BOLD)
        }
    }
    var qweaBubble by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }

    DisposableEffect(backdrop, qweaBubble) {
        val view = qweaBubble
        if (backdrop != null && view != null) backdrop.registerGlassView(view)
        onDispose { if (backdrop != null && view != null) backdrop.unregisterGlassView(view) }
    }

    SettingsGroupCard(title = "Playback Speed ($display)", tokens = tokens) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(94.dp)
                .pointerInput(density.density) {
                    val widthPx = size.width.toFloat()
                    val tickSpacingPx = with(density) { 10.dp.toPx() }
                    var dragStartValue = 1f
                    var accumulatedDragPx = 0f
                    detectDragGestures(
                        onDragStart = { offset ->
                            accumulatedDragPx = 0f
                            dragStartValue = currentValue.value +
                                (offset.x - widthPx / 2f) / tickSpacingPx * SPEED_RULER_VALUE_PER_TICK
                        },
                        onDragEnd = {},
                        onDragCancel = {},
                    ) { change, dragAmount ->
                        change.consume()
                        accumulatedDragPx += dragAmount.x
                        val next = dragStartValue -
                            accumulatedDragPx / tickSpacingPx * SPEED_RULER_VALUE_PER_TICK
                        currentOnValueChange.value(PlaybackRateMath.coerceSpeedRatio(next))
                    }
                },
        ) {
            // QWEA0 v2.0.11 LiquidGlassButton.kt:48-60 keeps content inside the glass view;
            // LiquidGlassView.kt:756-768,772-805 captures an explicitly supplied View and documents
            // the source/host relationship. Keep the
            // source a same-sheet sibling surface, never the modal host or global page backdrop.
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        val surfaceView = View(ctx).apply {
                            val color = bubbleSurfaceColor.toArgb()
                            setBackgroundColor(color)
                            tag = color
                        }
                        addView(
                            surfaceView,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT,
                            ),
                        )
                        val glassView = BatterySafeLiquidGlassView(ctx).apply {
                            backdropSource = surfaceView
                        }
                        val valueText = TextView(ctx).apply {
                            gravity = Gravity.CENTER
                            textAlignment = View.TEXT_ALIGNMENT_CENTER
                            includeFontPadding = false
                            maxLines = 1
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                            typeface = bubbleTypeface
                            setTextColor(primary.toArgb())
                            text = display
                        }
                        glassView.addView(
                            valueText,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                Gravity.CENTER,
                            ),
                        )
                        addView(
                            glassView,
                            FrameLayout.LayoutParams(
                                with(density) { 72.dp.roundToPx() },
                                with(density) { 32.dp.roundToPx() },
                                Gravity.TOP or Gravity.CENTER_HORIZONTAL,
                            ),
                        )
                        qweaBubble = glassView
                    }
                },
                update = { host ->
                    val surfaceView = host.getChildAt(0)
                    val glassView = host.getChildAt(1) as? BatterySafeLiquidGlassView
                        ?: return@AndroidView
                    qweaBubble = glassView
                    val color = bubbleSurfaceColor.toArgb()
                    if (surfaceView.tag != color) {
                        surfaceView.setBackgroundColor(color)
                        surfaceView.tag = color
                    }
                    (glassView.getChildAt(0) as? TextView)?.apply {
                        text = display
                        setTextColor(primary.toArgb())
                    }
                    if (glassView.backdropSource !== surfaceView) glassView.backdropSource = surfaceView
                    val isDark = glassTheme?.appearanceSnapshot?.isDark ?: false
                    val reduced = glassTheme?.reduceTransparency ?: false
                    val shortSidePx = with(density) { 32.dp.toPx() }
                    val cfg = Qwea0GlassConfigs.configKey(
                        shortSidePx = shortSidePx,
                        isDark = isDark,
                        reduceTransparency = reduced,
                        isForeground = backdrop?.isForeground ?: true,
                        isDynamic = backdrop?.isDynamicActive ?: false,
                        backdropSource = surfaceView,
                    )
                    if (glassView.appliedConfigKey != cfg) {
                        glassView.appliedConfigKey = cfg
                        Qwea0GlassConfigs.applyClearButton(
                            view = glassView,
                            shortSidePx = shortSidePx,
                            isDark = isDark,
                            reduceTransparency = reduced,
                            isForeground = backdrop?.isForeground ?: true,
                            isDynamic = backdrop?.isDynamicActive ?: false,
                            backdropSource = surfaceView,
                        )
                        glassView.invalidate()
                    }
                },
                modifier = Modifier.matchParentSize(),
            )

            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(64.dp),
            ) {
                val tickSpacing = with(density) { 10.dp.toPx() }
                val valuePerTick = SPEED_RULER_VALUE_PER_TICK
                val tickCount = ((PlaybackRateMath.MAX_SPEED_RATIO - PlaybackRateMath.MIN_SPEED_RATIO) / valuePerTick)
                    .roundToInt()
                val centerValueIndex = (value - PlaybackRateMath.MIN_SPEED_RATIO) / valuePerTick
                val centerX = size.width / 2f
                val halfSpan = size.width / 2f
                val first = ((centerValueIndex - halfSpan / tickSpacing).toInt() - 1).coerceAtLeast(0)
                val last = ((centerValueIndex + halfSpan / tickSpacing).toInt() + 1).coerceAtMost(tickCount)
                for (index in first..last) {
                    val x = centerX + (index - centerValueIndex) * tickSpacing
                    if (x < 0f || x > size.width) continue
                    val major = index % SPEED_RULER_MAJOR_EVERY == 0
                    val maxHeight = with(density) { (if (major) 24.dp else 14.dp).toPx() }
                    val distance = (abs(x - centerX) / halfSpan.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val height = with(density) { 5.dp.toPx() } + (maxHeight - with(density) { 5.dp.toPx() }) * (1f - distance)
                    val y = size.height - with(density) { 5.dp.toPx() }
                    drawLine(
                        color = secondary.copy(alpha = if (major) 0.72f else 0.42f),
                        start = Offset(x, y - height),
                        end = Offset(x, y),
                        strokeWidth = with(density) { 1.5.dp.toPx() },
                        cap = StrokeCap.Round,
                    )
                }
                drawLine(
                    color = accent,
                    start = Offset(centerX, with(density) { 2.dp.toPx() }),
                    end = Offset(centerX, size.height),
                    strokeWidth = with(density) { 2.dp.toPx() },
                    cap = StrokeCap.Round,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            PrimaryActionPill(
                label = "1.00x Reset",
                container = accent,
                contentColor = Color(tokens.onAccentArgb),
                onClick = onReset,
            )
        }
    }
}

private const val SPEED_RULER_VALUE_PER_TICK = 0.01f
private const val SPEED_RULER_MAJOR_EVERY = 5

@Composable
fun AudioParameterStepperCard(
    title: String,
    valueText: String,
    tokens: AppColorTokens,
    onDecrease: () -> Unit,
    onReset: () -> Unit,
    onIncrease: () -> Unit,
    decreaseLabel: String = "− 0.05x",
    resetLabel: String = "1.00x Reset",
    increaseLabel: String = "+ 0.05x",
) {
    val font = LocalAppFontFamily.current
    val textPrimary = Color(tokens.textPrimaryArgb)
    val subtle = Color(tokens.surfaceSubtleArgb)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)

    SettingsGroupCard(title = "$title ($valueText)", tokens = tokens) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            PrimaryActionPill(
                label = decreaseLabel,
                container = subtle,
                contentColor = textPrimary,
                onClick = onDecrease,
            )
            PrimaryActionPill(
                label = resetLabel,
                container = accent,
                contentColor = onAccent,
                onClick = onReset,
            )
            PrimaryActionPill(
                label = increaseLabel,
                container = subtle,
                contentColor = textPrimary,
                onClick = onIncrease,
            )
        }
    }
}

@Composable
fun EqBandControls(
    bandsDb: List<Float>,
    enabled: Boolean,
    tokens: AppColorTokens,
    onUpdateBand: (Int, Float) -> Unit,
) {
    val font = LocalAppFontFamily.current
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val subtle = Color(tokens.surfaceSubtleArgb)

    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp)) {
        EqPreset.bandLabels.forEachIndexed { idx, label ->
            val gain = bandsDb.getOrElse(idx) { 0f }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BasicText(
                    text = "$label (${if (gain >= 0f) "+" else ""}${gain.roundToInt()}dB)",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = font,
                        color = if (enabled) textPrimary else textSecondary,
                        fontSize = 11.sp,
                    ),
                    modifier = Modifier.width(96.dp),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                        .clip(CircleShape)
                        .background(subtle)
                        .clickable { onUpdateBand(idx, gain - 2f) },
                ) {
                    BasicText(
                        text = "−",
                        style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp),
                    )
                }
                val norm = ((gain + 12f) / 24f).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(subtle),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(norm)
                            .height(8.dp)
                            .background(if (enabled) accent else textSecondary),
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                        .clip(CircleShape)
                        .background(subtle)
                        .clickable { onUpdateBand(idx, gain + 2f) },
                ) {
                    BasicText(
                        text = "+",
                        style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp),
                    )
                }
            }
        }
    }
}

@Composable
fun SongMoreActionsSheet(
    song: Song,
    isFavorite: Boolean,
    tokens: AppColorTokens,
    onPlayNow: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onChangeCover: () -> Unit,
    onShare: () -> Unit,
    onGoToAlbum: () -> Unit,
    onGoToArtist: () -> Unit,
    onOpenAudioSettings: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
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
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                text = song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            BasicText(
                text = "${song.artist} • ${song.album}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 12.sp),
            )
            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_DP.dp))

            val rows = buildList {
                add("Play Now" to onPlayNow)
                add("Play Next" to onPlayNext)
                add("Add to Queue" to onAddToQueue)
                add((if (isFavorite) "Remove from Favorites" else "Add to Favorites") to onToggleFavorite)
                add("Add to Playlist..." to onAddToPlaylist)
                add("Change Cover Artwork..." to onChangeCover)
                add("Share Track" to onShare)
                if (onOpenAudioSettings != null) {
                    add("Audio EQ, Pitch & Speed..." to onOpenAudioSettings)
                }
                add("Go to Album" to onGoToAlbum)
                add("Go to Artist" to onGoToArtist)
            }
            rows.forEach { (label, action) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                        .clip(RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                        .clickable {
                            action()
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    BasicText(
                        text = label,
                        style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 16.sp),
                    )
                }
            }
        }
    }
}

@Composable
fun ChangeCoverSheet(
    song: Song,
    currentCoverIndex: Int?,
    tokens: AppColorTokens,
    onSelectCover: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val accent = Color(tokens.accentArgb)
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
        ) {
            BasicText(
                text = "Change Cover — ${song.title}",
                style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_MD_DP.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                (0 until COVER_COUNT).forEach { idx ->
                    val sel = currentCoverIndex == idx
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                            .border(if (sel) 2.dp else 1.dp, if (sel) accent else divider, RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                            .clickable {
                                onSelectCover(idx)
                                onDismiss()
                            }
                            .padding(6.dp),
                    ) {
                        SongArtworkBox(
                            songId = song.id,
                            coverIndex = idx,
                            size = 72.dp,
                            cornerRadius = DesignTokens.RADIUS_SM_DP.dp,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        BasicText(
                            text = "Cover ${idx + 1}",
                            style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 12.sp),
                        )
                    }
                }
                val isHalo = currentCoverIndex == null
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                        .border(if (isHalo) 2.dp else 1.dp, if (isHalo) accent else divider, RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                        .clickable {
                            onSelectCover(null)
                            onDismiss()
                        }
                        .padding(6.dp),
                ) {
                    SongArtworkBox(
                        songId = song.id,
                        coverIndex = null,
                        size = 72.dp,
                        cornerRadius = DesignTokens.RADIUS_SM_DP.dp,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    BasicText(
                        text = "Halo Only",
                        style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 12.sp),
                    )
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistModal(
    song: Song,
    playlists: List<UserPlaylist>,
    tokens: AppColorTokens,
    onAddToPlaylist: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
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
        ) {
            BasicText(
                text = "Add \"${song.title}\" to Playlist",
                style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_DP.dp))
            playlists.forEach { pl ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                        .clickable {
                            onAddToPlaylist(pl.id)
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    BasicText(
                        text = pl.name,
                        style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 16.sp),
                        modifier = Modifier.weight(1f),
                    )
                    BasicText(
                        text = "${pl.songIds.size} tracks",
                        style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 12.sp),
                    )
                }
            }
        }
    }
}

@Composable
fun AddTracksToPlaylistModal(
    playlist: UserPlaylist,
    allSongs: List<Song>,
    coverOverrides: Map<Int, Int>,
    titleOverrides: Map<Int, String> = emptyMap(),
    artistOverrides: Map<Int, String> = emptyMap(),
    tokens: AppColorTokens,
    onAddSong: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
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
                .fillMaxSize(0.75f)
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
                    text = "Add Tracks to ${playlist.name}",
                    style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                PrimaryActionPill(
                    label = "Done",
                    container = Color(tokens.surfaceArgb),
                    contentColor = accent,
                    onClick = onDismiss,
                )
            }
            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_DP.dp))
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(allSongs, key = { "add_pick_${it.id}" }) { song ->
                    val already = song.id in playlist.songIds
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                            .clickable(enabled = !already) { onAddSong(song.id) }
                            .padding(vertical = 6.dp),
                    ) {
                        val covSrc = CoverLoader.resolvedCoverSource(song, coverOverrides)
                        SongArtworkBox(
                            songId = song.id,
                            coverIndex = covSrc.coverIndex,
                            coverSource = covSrc,
                            size = 44.dp,
                            cornerRadius = 8.dp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            BasicText(
                                text = CoverLoader.resolvedTitle(song, titleOverrides),
                                style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 14.sp),
                            )
                            BasicText(
                                text = CoverLoader.resolvedArtist(song, artistOverrides),
                                style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 12.sp),
                            )
                        }
                        BasicText(
                            text = if (already) "Added" else "+ Add",
                            style = TextStyle(
                                fontFamily = font,
                                color = if (already) textSecondary else accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AudioPermissionRationaleModal(
    tokens: AppColorTokens,
    onContinue: () -> Unit,
    onNotNow: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val divider = Color(tokens.dividerArgb)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(ArtworkScrimTokens.MODAL_DIM_ARGB))
            .clickable(onClick = onNotNow),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DesignTokens.SPACE_LG_DP.dp)
                .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .background(surface)
                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .clickable(enabled = false) {}
                .padding(DesignTokens.SPACE_LG_DP.dp),
        ) {
            BasicText(
                text = "Access your local music",
                style = TextStyle(
                    fontFamily = font,
                    color = textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_DP.dp))
            BasicText(
                text = "Spike Music scans audio files stored on your phone using Android MediaStore so you can browse and play your local songs, albums, and artists with live EQ, pitch, and speed controls.",
                style = TextStyle(
                    fontFamily = font,
                    color = textSecondary,
                    fontSize = 14.sp,
                ),
            )
            Spacer(modifier = Modifier.height(DesignTokens.SPACE_MD_DP.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                PrimaryActionPill(
                    label = "Not Now",
                    container = Color(tokens.surfaceArgb),
                    contentColor = textPrimary,
                    onClick = onNotNow,
                )
                PrimaryActionPill(
                    label = "Allow Audio Access",
                    container = accent,
                    contentColor = onAccent,
                    onClick = onContinue,
                )
            }
        }
    }
}