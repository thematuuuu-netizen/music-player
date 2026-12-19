package com.spike.glass.app.ui

import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.spike.glass.app.data.Album
import com.spike.glass.app.data.AppSettingsState
import com.spike.glass.app.data.Artist
import com.spike.glass.app.data.COVER_COUNT
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.Song
import com.spike.glass.app.glass.BatterySafeLiquidGlassView
import com.spike.glass.app.glass.CAPSULE_HALO_IN_SPRING
import com.spike.glass.app.glass.CAPSULE_HALO_OUT_SPRING
import com.spike.glass.app.glass.CapsulePressHaloRenderer
import com.spike.glass.app.glass.LiquidumGlassButton
import com.spike.glass.app.glass.LiquidumPressIconButton
import com.spike.glass.app.glass.LiquidumSwitch
import com.spike.glass.app.glass.LocalGlassBackdrop
import com.spike.glass.app.glass.LocalGlassThemeEnv
import com.spike.glass.app.glass.Qwea0GlassConfigs
import com.spike.glass.app.glass.SEARCH_PRESS_LIGHT_IN_SPRING
import com.spike.glass.app.glass.SEARCH_PRESS_LIGHT_OUT_SPRING
import com.spike.glass.app.glass.computeDissolveMetrics
import com.spike.glass.app.glass.strictIconInk
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.design.physics.GlassPressPhysics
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
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

enum class SettingsSectionTab(val label: String) {
    ALL("All"),
    APPEARANCE("Appearance"),
    AUDIO("Audio & EQ"),
    ACCESSIBILITY("Accessibility"),
}

/**
 * Shared window-space anchors so the persistent top-right Search & Menu buttons
 * hand off directly to the unified QWEA0 Liquid Merge surface in [SearchOverlayPanel]
 * and reverse cleanly back to their exact coordinates on dismiss.
 */
private object SearchMorphAnchor {
    var searchButtonWindowRect: Rect? by mutableStateOf(null)
    var menuButtonWindowRect: Rect? by mutableStateOf(null)
    var morphActive: Boolean by mutableStateOf(false)
    var capsuleReady: Boolean by mutableStateOf(false)
}

private fun morphLerp(a: Float, b: Float, f: Float): Float = a + (b - a) * f

private fun morphSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val span = (edge1 - edge0).coerceAtLeast(0.0001f)
    val t = ((x - edge0) / span).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun applyUnifiedSearchGlass(
    view: BatterySafeLiquidGlassView,
    shortSidePx: Float,
    isDark: Boolean,
    reduceTransparency: Boolean,
    isForeground: Boolean,
    isDynamic: Boolean,
    backdropSource: View?,
) {
    val key = Qwea0GlassConfigs.configKey(
        shortSidePx = shortSidePx,
        isDark = isDark,
        reduceTransparency = reduceTransparency,
        isForeground = isForeground,
        isDynamic = isDynamic,
        backdropSource = backdropSource,
    )
    if (view.appliedConfigKey != key) {
        Qwea0GlassConfigs.applyClearButton(
            view = view,
            shortSidePx = shortSidePx,
            isDark = isDark,
            reduceTransparency = reduceTransparency,
            isForeground = isForeground,
            isDynamic = isDynamic,
            backdropSource = backdropSource,
        )
        view.appliedConfigKey = key
        view.invalidate()
    }
}

/**
 * Persistent top-right Search & Settings `CLEAR` glass buttons with Liquidum `_BarMotion`
 * enter/exit springs (`lib/src/bars/transition.dart`: emerge omega=20 zeta=0.7, fade omega=13.5).
 */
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

    val hideSearchForMerge = SearchMorphAnchor.morphActive &&
        SearchMorphAnchor.searchButtonWindowRect != null &&
        SearchMorphAnchor.capsuleReady &&
        !reduceMotion &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val hideMenuForMerge = hideSearchForMerge &&
        SearchMorphAnchor.menuButtonWindowRect != null

    if (!visible && animAlpha <= 0.002f && !hideSearchForMerge) return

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
                    if (visible && animScale >= 0.99f && !hideSearchForMerge) {
                        SearchMorphAnchor.searchButtonWindowRect = coords.boundsInWindow()
                    }
                }
                .graphicsLayer {
                    if (hideSearchForMerge) {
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
                enabled = visible && !hideSearchForMerge,
                onClick = onSearchClick,
                pressLight = true,
            )
        }
        Box(
            modifier = Modifier
                .onGloballyPositioned { coords ->
                    if (visible && animScale >= 0.99f && !hideMenuForMerge) {
                        SearchMorphAnchor.menuButtonWindowRect = coords.boundsInWindow()
                    }
                }
                .graphicsLayer {
                    if (hideMenuForMerge) {
                        alpha = 0f
                    } else {
                        scaleX = animScale
                        scaleY = animScale
                        alpha = animAlpha.coerceIn(0f, 1f)
                    }
                },
        ) {
            LiquidumGlassButton(
                pressLight = true,
                icon = AppIcons.Menu,
                contentDescription = "Settings and navigation menu",
                enabled = visible && !hideMenuForMerge,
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
    val font = LocalAppFontFamily.current
    val density = LocalDensity.current
    val densityPx = density.density
    val interactionScope = rememberCoroutineScope()
    val currentVisible by rememberUpdatedState(visible)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentReduceMotion by rememberUpdatedState(reduceMotion)

    val openProgress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else if (visible) {
            spring(dampingRatio = 0.80f, stiffness = 400f)
        } else {
            spring(dampingRatio = 0.94f, stiffness = 460f)
        },
        label = "searchOpen",
    )

    val useLiquidMerge = !reduceMotion && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val isListScrolling = listState.isScrollInProgress
    val isTransitioning = (visible && openProgress < 0.998f) || (!visible && openProgress > 0.002f)
    val isMergeActive = useLiquidMerge && (visible || openProgress > 0.015f)

    var unifiedGlassView by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }
    var quickSongsBackdropView by remember { mutableStateOf<FrameLayout?>(null) }

    // Done button immediate micro-interaction state (button-level press light + swell/stretch/drag)
    val donePressPhysics = remember { GlassPressPhysics(76.0, DesignTokens.MIN_TOUCH_TARGET_DP.toDouble()) }.apply {
        this.reduceMotion = reduceMotion
    }
    var doneTickerRunning by remember { mutableStateOf(false) }
    var doneAnimTick by remember { mutableIntStateOf(0) }
    val doneLightProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    val doneLightRenderer = remember { CapsulePressHaloRenderer() }
    var doneLightDownPos by remember { mutableStateOf(Offset.Zero) }
    var doneLightPos by remember { mutableStateOf(Offset.Zero) }
    var doneLightDragVec by remember { mutableStateOf(Offset.Zero) }
    var doneLightDragDist by remember { mutableFloatStateOf(0f) }

    // Search capsule halo/rim-only interaction state (observes without consuming field/clear taps)
    val searchPressPhysics = remember { GlassPressPhysics(260.0, DesignTokens.MIN_TOUCH_TARGET_DP.toDouble()) }.apply {
        this.reduceMotion = reduceMotion
    }
    var searchTickerRunning by remember { mutableStateOf(false) }
    var searchAnimTick by remember { mutableIntStateOf(0) }
    val searchHaloProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    val searchHaloRenderer = remember { CapsulePressHaloRenderer() }
    var searchLightDownPos by remember { mutableStateOf(Offset.Zero) }
    var searchLightPos by remember { mutableStateOf(Offset.Zero) }
    var searchLightDragVec by remember { mutableStateOf(Offset.Zero) }
    var searchLightDragDist by remember { mutableFloatStateOf(0f) }

    val anyPressTicker = doneTickerRunning || searchTickerRunning

    LaunchedEffect(doneTickerRunning) {
        if (!doneTickerRunning) return@LaunchedEffect
        var lastNs = 0L
        while (doneTickerRunning) {
            withFrameNanos { ns ->
                val dt = if (lastNs == 0L) 1.0 / 60.0 else ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                lastNs = ns
                val active = donePressPhysics.tick(dt)
                doneAnimTick++
                if (!active) doneTickerRunning = false
            }
        }
    }

    LaunchedEffect(searchTickerRunning) {
        if (!searchTickerRunning) return@LaunchedEffect
        var lastNs = 0L
        while (searchTickerRunning) {
            withFrameNanos { ns ->
                val dt = if (lastNs == 0L) 1.0 / 60.0 else ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                lastNs = ns
                val active = searchPressPhysics.tick(dt)
                searchAnimTick++
                if (!active) searchTickerRunning = false
            }
        }
    }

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
    DisposableEffect(backdrop, isTransitioning, isListScrolling, anyPressTicker) {
        val endMotion = if (isTransitioning || isListScrolling || anyPressTicker) {
            backdrop?.beginAnimationMotion()
        } else {
            null
        }
        onDispose { endMotion?.invoke() }
    }
    DisposableEffect(backdrop, unifiedGlassView) {
        val view = unifiedGlassView
        if (backdrop != null && view != null) backdrop.registerGlassView(view)
        onDispose { if (backdrop != null && view != null) backdrop.unregisterGlassView(view) }
    }

    val shouldKeepOverlay = visible || openProgress > 0.0005f || (useLiquidMerge && SearchMorphAnchor.morphActive)
    if (!shouldKeepOverlay) return

    val bg = Color(tokens.backgroundArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val isDark = glassTheme?.appearanceSnapshot?.isDark ?: false
    val effectiveReduceTransparency = reduceTransparency || (glassTheme?.reduceTransparency ?: false)
    val iconInk = strictIconInk(isDark)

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
    val overscrollScope = rememberCoroutineScope()
    val overscroll = remember(densityPx) {
        SongListOverScrollState(overscrollScope, densityPx)
    }

    var morphOriginX by remember { mutableFloatStateOf(0f) }
    var morphOriginY by remember { mutableFloatStateOf(0f) }
    var capsuleWindowRect by remember { mutableStateOf<Rect?>(null) }
    var doneWindowRect by remember { mutableStateOf<Rect?>(null) }
    var headerHeightPx by remember { mutableIntStateOf(0) }

    val tClamped = openProgress.coerceIn(0f, 1f)

    // Strict non-overlapping phase separation so Home and Quick Songs NEVER ghost over each other:
    //   0.00..0.38: Home fades out behind opaque bg scrim while glass stretches & bridges.
    //   0.38..0.84: Scrim is 100% opaque; Quick Songs rises/settles cleanly beneath the glass console.
    //   Close (1->0) plays the exact reverse: Quick Songs retracts/hides before Home reveals.
    val scrimAlpha = if (reduceMotion) {
        if (visible) 1f else 0f
    } else {
        morphSmoothstep(0f, 0.38f, tClamped)
    }
    val resultsAlpha = if (reduceMotion) {
        if (visible) 1f else 0f
    } else {
        morphSmoothstep(0.38f, 0.84f, tClamped)
    }
    val resultsSettle = if (reduceMotion) {
        if (visible) 1f else 0f
    } else {
        morphSmoothstep(0.32f, 1f, tClamped)
    }

    val capsuleTextAlpha = if (useLiquidMerge) {
        morphSmoothstep(0.46f, 0.86f, tClamped)
    } else {
        scrimAlpha
    }
    val menuIconAlpha = if (useLiquidMerge) {
        1f - morphSmoothstep(0.06f, 0.42f, tClamped)
    } else {
        0f
    }
    val doneTextAlpha = if (useLiquidMerge) {
        morphSmoothstep(0.42f, 0.88f, tClamped)
    } else {
        scrimAlpha
    }
    val morphMidPulse = if (useLiquidMerge) {
        sin(tClamped * PI.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val capWin = capsuleWindowRect
    val doneWin = doneWindowRect
    val searchBtnWin = SearchMorphAnchor.searchButtonWindowRect
    val menuBtnWin = SearchMorphAnchor.menuButtonWindowRect

    val capLocal = capWin?.let {
        Rect(it.left - morphOriginX, it.top - morphOriginY, it.right - morphOriginX, it.bottom - morphOriginY)
    }
    val doneLocal = doneWin?.let {
        Rect(it.left - morphOriginX, it.top - morphOriginY, it.right - morphOriginX, it.bottom - morphOriginY)
    }
    val searchBtnLocal = searchBtnWin?.let {
        Rect(it.left - morphOriginX, it.top - morphOriginY, it.right - morphOriginX, it.bottom - morphOriginY)
    }
    val menuBtnLocal = menuBtnWin?.let {
        Rect(it.left - morphOriginX, it.top - morphOriginY, it.right - morphOriginX, it.bottom - morphOriginY)
    }

    val hasSearchMorph = searchBtnLocal != null && capLocal != null
    val hasMenuMorph = menuBtnLocal != null && doneLocal != null
    val hasRestRects = capLocal != null && doneLocal != null

    DisposableEffect(isMergeActive, hasSearchMorph, hasMenuMorph) {
        SearchMorphAnchor.capsuleReady = isMergeActive && hasSearchMorph && hasMenuMorph
        onDispose {}
    }

    // Updated State references for the live sibling ComposeView hosting Quick Songs + bg scrim.
    val latestBg by rememberUpdatedState(bg)
    val latestFont by rememberUpdatedState(font)
    val latestTokens by rememberUpdatedState(tokens)
    val latestQuery by rememberUpdatedState(query)
    val latestSongs by rememberUpdatedState(songs)
    val latestMatchedSongs by rememberUpdatedState(matchedSongs)
    val latestMatchedAlbums by rememberUpdatedState(matchedAlbums)
    val latestMatchedArtists by rememberUpdatedState(matchedArtists)
    val latestMatchedPlaylists by rememberUpdatedState(matchedPlaylists)
    val latestCoverOverrides by rememberUpdatedState(coverOverrides)
    val latestTitleOverrides by rememberUpdatedState(titleOverrides)
    val latestArtistOverrides by rememberUpdatedState(artistOverrides)
    val latestFavoriteIds by rememberUpdatedState(favoriteSongIds)
    val latestLoadedSongId by rememberUpdatedState(loadedSongId)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestIsDark by rememberUpdatedState(isDark)
    val latestGlassTheme by rememberUpdatedState(glassTheme)
    val latestHeaderHeightDp by rememberUpdatedState(with(density) { headerHeightPx.toDp() })
    val latestBottomInsetDp by rememberUpdatedState(bottomInsetDp)
    val latestResultsAlpha by rememberUpdatedState(resultsAlpha)
    val latestResultsSettle by rememberUpdatedState(resultsSettle)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOnPlaySong by rememberUpdatedState(onPlaySong)
    val latestOnOpenAlbum by rememberUpdatedState(onOpenAlbum)
    val latestOnOpenArtist by rememberUpdatedState(onOpenArtist)
    val latestOnOpenPlaylist by rememberUpdatedState(onOpenPlaylist)
    val latestOnToggleFavorite by rememberUpdatedState(onToggleFavorite)
    val latestOnOpenSongMore by rememberUpdatedState(onOpenSongMore)

    // Keep one stable backdrop source throughout the overlay transition so QWEA0 never
    // rebinds/flashes mid-morph when scrimAlpha crosses 0.99f.
    val effectiveGlassBackdrop = quickSongsBackdropView ?: backdropSource
    val isForeground = backdrop?.isForeground ?: true
    val isDynamicGlass = isMergeActive || isListScrolling || anyPressTicker || (backdrop?.isDynamicActive ?: false)

    // Read animated press ticks so Layer 3 QWEA0 shapes update live on every press/drag frame
    @Suppress("UNUSED_VARIABLE")
    val doneTickRead = doneAnimTick
    @Suppress("UNUSED_VARIABLE")
    val searchTickRead = searchAnimTick

    val doneSX = donePressPhysics.scaleX
    val doneSY = donePressPhysics.scaleY
    val doneDriftXPx = donePressPhysics.driftXDp * densityPx
    val doneDriftYPx = donePressPhysics.driftYDp * densityPx

    val capSX = 1f + (searchPressPhysics.scaleX - 1f) * 0.40f
    val capSY = 1f + (searchPressPhysics.scaleY - 1f) * 0.65f
    val capDriftXPx = searchPressPhysics.driftXDp * densityPx * 0.65f
    val capDriftYPx = searchPressPhysics.driftYDp * densityPx * 0.70f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val pos = coords.positionInWindow()
                morphOriginX = pos.x
                morphOriginY = pos.y
            },
    ) {
        // Layer 1: tap blocker below Quick Songs so taps never leak to Home behind the overlay.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = searchInteractionSource,
                    indication = null,
                    enabled = visible,
                    onClick = {},
                ),
        )

        // Layer 2: full-screen live sibling backing (opaque bg + Quick Songs LazyColumn) that
        // scrolls directly underneath the floating glass console so QWEA0 refracts & blurs real
        // song artwork and rows with no separate white header sheet.
        AndroidView(
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    val compose = ComposeView(ctx).apply {
                        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                        setContent {
                            CompositionLocalProvider(
                                LocalAppFontFamily provides latestFont,
                                LocalOverscrollFactory provides null,
                                LocalGlassThemeEnv provides latestGlassTheme,
                            ) {
                                val currentTokens = latestTokens
                                val currentFont = latestFont
                                val currentPrimary = Color(currentTokens.textPrimaryArgb)
                                val chevronInk = strictIconInk(latestIsDark)

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(latestBg),
                                ) {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .onSizeChanged { overscroll.setViewport(it.width, it.height) }
                                            .nestedScroll(overscroll)
                                            .clipToBounds()
                                            .graphicsLayer {
                                                val risePx = (1f - latestResultsSettle) * 44.dp.toPx()
                                                val scale = 0.965f + 0.035f * latestResultsSettle
                                                transformOrigin = TransformOrigin(0.5f, 0.08f)
                                                scaleX = scale
                                                scaleY = scale
                                                translationX = overscroll.displayOffsetPx.x
                                                translationY = overscroll.displayOffsetPx.y + risePx
                                                alpha = latestResultsAlpha
                                            },
                                        contentPadding = PaddingValues(
                                            top = latestHeaderHeightDp,
                                            bottom = (latestBottomInsetDp + DesignTokens.SPACE_MD_DP).dp,
                                        ),
                                    ) {
                                        item(key = "sr_songs_lbl") {
                                            val q = latestQuery
                                            SearchGroupLabel(
                                                if (q.isEmpty()) "Quick Songs" else "Songs (${latestMatchedSongs.size})",
                                                currentTokens,
                                            )
                                        }
                                        items(latestMatchedSongs, key = { "sr_s_${it.id}" }) { song ->
                                            OpaqueSongRow(
                                                song = song,
                                                coverIndex = CoverLoader.resolvedCoverIndex(song, latestCoverOverrides),
                                                coverSource = CoverLoader.resolvedCoverSource(song, latestCoverOverrides),
                                                titleText = CoverLoader.resolvedTitle(song, latestTitleOverrides),
                                                artistText = CoverLoader.resolvedArtist(song, latestArtistOverrides),
                                                isCurrent = latestLoadedSongId == song.id,
                                                isPlaying = latestIsPlaying && latestLoadedSongId == song.id,
                                                isFavorite = song.id in latestFavoriteIds,
                                                tokens = currentTokens,
                                                onClick = { latestOnPlaySong(song, latestSongs) },
                                                onToggleFavorite = { latestOnToggleFavorite(song.id) },
                                                onMoreClick = { latestOnOpenSongMore(song) },
                                            )
                                        }
                                        if (latestMatchedAlbums.isNotEmpty()) {
                                            item(key = "sr_albums_lbl") {
                                                SearchGroupLabel("Albums", currentTokens)
                                            }
                                            items(latestMatchedAlbums, key = { "sr_al_${it.id}" }) { album ->
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                                                        .clickable {
                                                            latestOnOpenAlbum(album)
                                                            latestOnDismiss()
                                                        }
                                                        .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = 10.dp),
                                                ) {
                                                    BasicText(
                                                        text = "${album.title} — ${album.artist}",
                                                        style = TextStyle(fontFamily = currentFont, color = currentPrimary, fontSize = 16.sp),
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Image(
                                                        imageVector = AppIcons.ChevronRight,
                                                        contentDescription = null,
                                                        colorFilter = ColorFilter.tint(chevronInk),
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                        if (latestMatchedArtists.isNotEmpty()) {
                                            item(key = "sr_artists_lbl") {
                                                SearchGroupLabel("Artists", currentTokens)
                                            }
                                            items(latestMatchedArtists, key = { "sr_ar_${it.id}" }) { artist ->
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                                                        .clickable {
                                                            latestOnOpenArtist(artist)
                                                            latestOnDismiss()
                                                        }
                                                        .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = 10.dp),
                                                ) {
                                                    BasicText(
                                                        text = artist.name,
                                                        style = TextStyle(fontFamily = currentFont, color = currentPrimary, fontSize = 16.sp),
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Image(
                                                        imageVector = AppIcons.ChevronRight,
                                                        contentDescription = null,
                                                        colorFilter = ColorFilter.tint(chevronInk),
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                        if (latestMatchedPlaylists.isNotEmpty()) {
                                            item(key = "sr_pl_lbl") {
                                                SearchGroupLabel("Playlists", currentTokens)
                                            }
                                            items(latestMatchedPlaylists, key = { "sr_pl_${it.id}" }) { pl ->
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                                                        .clickable {
                                                            latestOnOpenPlaylist(pl)
                                                            latestOnDismiss()
                                                        }
                                                        .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = 10.dp),
                                                ) {
                                                    BasicText(
                                                        text = "${pl.name} (${pl.songIds.size})",
                                                        style = TextStyle(fontFamily = currentFont, color = currentPrimary, fontSize = 16.sp),
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    addView(
                        compose,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        ),
                    )
                    quickSongsBackdropView = this
                }
            },
            update = { host ->
                quickSongsBackdropView = host
            },
            onRelease = { host ->
                host.removeAllViews()
                if (quickSongsBackdropView === host) quickSongsBackdropView = null
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = scrimAlpha
                },
        )

        // Layer 3: ONE unified QWEA0 Liquid Merge glass surface owning BOTH shapes at all times
        // (opening, at rest with live press deformation, and closing) so there is zero crossfade,
        // zero rest/morph seam, and identical white frosted matte QWEA0 material on both shapes.
        val maxBottom = maxOf(
            capLocal?.bottom ?: 0f,
            doneLocal?.bottom ?: 0f,
            searchBtnLocal?.bottom ?: 0f,
            menuBtnLocal?.bottom ?: 0f,
            with(density) { (DesignTokens.MIN_TOUCH_TARGET_DP.dp + DesignTokens.SPACE_LG_DP.dp).toPx() },
        )
        val glassSurfaceHeightPx = (maxBottom + 48f * densityPx).coerceAtLeast(140f * densityPx)
        val defaultShortSidePx = with(density) { DesignTokens.MIN_TOUCH_TARGET_DP.dp.toPx() }
        val glassShortSidePx = capLocal?.height?.takeIf { it > 1f } ?: defaultShortSidePx

        AndroidView(
            factory = { ctx ->
                BatterySafeLiquidGlassView(ctx).also { view ->
                    view.isClickable = false
                    view.isFocusable = false
                    applyUnifiedSearchGlass(
                        view = view,
                        shortSidePx = glassShortSidePx,
                        isDark = isDark,
                        reduceTransparency = effectiveReduceTransparency,
                        isForeground = isForeground,
                        isDynamic = isDynamicGlass,
                        backdropSource = effectiveGlassBackdrop,
                    )
                    unifiedGlassView = view
                }
            },
            update = { view ->
                unifiedGlassView = view
                applyUnifiedSearchGlass(
                    view = view,
                    shortSidePx = glassShortSidePx,
                    isDark = isDark,
                    reduceTransparency = effectiveReduceTransparency,
                    isForeground = isForeground,
                    isDynamic = isDynamicGlass,
                    backdropSource = effectiveGlassBackdrop,
                )

                val glassAlpha = if (useLiquidMerge && hasSearchMorph) {
                    if (SearchMorphAnchor.morphActive) 1f else 0f
                } else {
                    scrimAlpha
                }
                view.alpha = glassAlpha

                // Slight vertical plumpness mid-morph (Video 3 elastic liquid droplet feel)
                val midPlumpPx = morphMidPulse * 1.6f * densityPx

                // Primary shape: Search button circle -> Search capsule (+ live press swell/drift)
                when {
                    useLiquidMerge && hasSearchMorph -> {
                        val b = searchBtnLocal!!
                        val c = capLocal!!
                        // Left edge reaches smoothly outward while right edge lingers briefly near
                        // the Menu/Done body so both shapes form one molten body before separating.
                        val leftP = morphLerp(openProgress, morphSmoothstep(0f, 0.78f, tClamped), 0.38f)
                        val rightP = morphSmoothstep(0.14f, 0.90f, tClamped)
                        val vertP = morphLerp(openProgress, morphSmoothstep(0f, 0.85f, tClamped), 0.4f)

                        var rawLeft = morphLerp(b.left, c.left, leftP)
                        var rawRight = morphLerp(b.right, c.right, rightP)
                        var rawTop = morphLerp(b.top, c.top, vertP) - midPlumpPx
                        var rawBottom = morphLerp(b.bottom, c.bottom, vertP) + midPlumpPx

                        // Apply Search capsule press/drag deformation smoothly around its center
                        val cx = (rawLeft + rawRight) * 0.5f + capDriftXPx
                        val cy = (rawTop + rawBottom) * 0.5f + capDriftYPx
                        val hw = ((rawRight - rawLeft) * 0.5f).coerceAtLeast(1f) * capSX
                        val hh = ((rawBottom - rawTop) * 0.5f).coerceAtLeast(1f) * capSY
                        rawLeft = cx - hw
                        rawRight = cx + hw
                        rawTop = cy - hh
                        rawBottom = cy + hh

                        val left = rawLeft.coerceAtMost(rawRight - 2f)
                        val right = rawRight.coerceAtLeast(left + 2f)
                        val top = rawTop.coerceAtMost(rawBottom - 2f)
                        val bottom = rawBottom.coerceAtLeast(top + 2f)
                        val corner = minOf(right - left, bottom - top) / 2f
                        view.setPrimaryShape(RectF(left, top, right, bottom), corner)
                    }
                    capLocal != null -> {
                        val cx = (capLocal.left + capLocal.right) * 0.5f + capDriftXPx
                        val cy = (capLocal.top + capLocal.bottom) * 0.5f + capDriftYPx
                        val hw = (capLocal.width * 0.5f).coerceAtLeast(1f) * capSX
                        val hh = (capLocal.height * 0.5f).coerceAtLeast(1f) * capSY
                        val corner = minOf(hw, hh)
                        view.setPrimaryShape(
                            RectF(cx - hw, cy - hh, cx + hw, cy + hh),
                            corner,
                        )
                    }
                    else -> {
                        view.setPrimaryShape(RectF(0f, 0f, 1f, 1f), 1f)
                    }
                }

                // Secondary shape: Menu/Hamburger circle -> Done glass capsule (+ live press swell/drift)
                when {
                    useLiquidMerge && hasMenuMorph -> {
                        val m = menuBtnLocal!!
                        val d = doneLocal!!
                        val doneLeftP = morphSmoothstep(0.16f, 0.92f, tClamped)
                        val doneRightP = morphSmoothstep(0f, 0.85f, tClamped)
                        val vertP = morphLerp(openProgress, morphSmoothstep(0f, 0.85f, tClamped), 0.4f)

                        var rawLeft = morphLerp(m.left, d.left, doneLeftP)
                        var rawRight = morphLerp(m.right, d.right, doneRightP)
                        var rawTop = morphLerp(m.top, d.top, vertP) - midPlumpPx * 0.8f
                        var rawBottom = morphLerp(m.bottom, d.bottom, vertP) + midPlumpPx * 0.8f

                        // Apply Done button immediate press/drag deformation around its center
                        val cx = (rawLeft + rawRight) * 0.5f + doneDriftXPx
                        val cy = (rawTop + rawBottom) * 0.5f + doneDriftYPx
                        val hw = ((rawRight - rawLeft) * 0.5f).coerceAtLeast(1f) * doneSX
                        val hh = ((rawBottom - rawTop) * 0.5f).coerceAtLeast(1f) * doneSY
                        rawLeft = cx - hw
                        rawRight = cx + hw
                        rawTop = cy - hh
                        rawBottom = cy + hh

                        val left = rawLeft.coerceAtMost(rawRight - 2f)
                        val right = rawRight.coerceAtLeast(left + 2f)
                        val top = rawTop.coerceAtMost(rawBottom - 2f)
                        val bottom = rawBottom.coerceAtLeast(top + 2f)
                        val corner = minOf(right - left, bottom - top) / 2f

                        // Strong viscous metaball bridge peaking mid-morph, zero at both rest ends
                        val bridgePeak = sin((tClamped / 0.88f).coerceIn(0f, 1f) * PI.toFloat()).coerceIn(0f, 1f)
                        val smoothingPx = if (hasSearchMorph && tClamped > 0.004f && tClamped < 0.90f) {
                            (bridgePeak * (0.65f + 0.35f * bridgePeak) * 36f * densityPx).coerceIn(0f, 180f)
                        } else {
                            0f
                        }
                        view.setSecondaryShape(
                            rect = RectF(left, top, right, bottom),
                            cornerRadiusPx = corner,
                            smoothing = smoothingPx,
                        )
                    }
                    doneLocal != null -> {
                        val cx = (doneLocal.left + doneLocal.right) * 0.5f + doneDriftXPx
                        val cy = (doneLocal.top + doneLocal.bottom) * 0.5f + doneDriftYPx
                        val hw = (doneLocal.width * 0.5f).coerceAtLeast(1f) * doneSX
                        val hh = (doneLocal.height * 0.5f).coerceAtLeast(1f) * doneSY
                        val corner = minOf(hw, hh)
                        view.setSecondaryShape(
                            rect = RectF(cx - hw, cy - hh, cx + hw, cy + hh),
                            cornerRadiusPx = corner,
                            smoothing = 0f,
                        )
                    }
                    else -> {
                        view.setSecondaryShape(null, 999f, 0f)
                    }
                }

                if (hasRestRects || hasSearchMorph) {
                    view.invalidate()
                }
            },
            onRelease = { view ->
                if (unifiedGlassView === view) unifiedGlassView = null
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(with(density) { glassSurfaceHeightPx.toDp() }),
        )

        // Layer 4: interactive header row measured at exact resting bounds (unscaled so morph
        // anchors match frame 0). All visible frosted matte glass comes exclusively from Layer 3.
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
                    .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp),
            ) {
                // Search capsule: halo/rim-only glow (less light than buttons) + icon dissolve on drag/morph
                val searchHaloValue = searchHaloProgress.value.coerceIn(0f, 1f)
                val searchDissolve = computeDissolveMetrics(
                    dragVec = searchLightDragVec,
                    dragDistancePx = searchLightDragDist,
                    referenceRadiusPx = (capLocal?.height ?: defaultShortSidePx) * 0.5f,
                    pressProgress = searchHaloValue,
                    densityPx = densityPx,
                    extraMorphDissolve = morphMidPulse * 0.65f,
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                        .onGloballyPositioned { coords ->
                            capsuleWindowRect = coords.boundsInWindow()
                            val d = density.density
                            searchPressPhysics.setSize(
                                (coords.size.width / d).toDouble(),
                                (coords.size.height / d).toDouble(),
                            )
                        }
                        .pointerInput(Unit) {
                            // Observe on Initial pass without consuming so BasicTextField focus & Clear button work unchanged
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial,
                                )
                                if (!currentVisible) return@awaitEachGesture
                                val d = density.density
                                searchPressPhysics.pointerDown(
                                    down.position.x.toDouble() / d,
                                    down.position.y.toDouble() / d,
                                )
                                searchTickerRunning = true
                                searchLightDownPos = down.position
                                searchLightPos = down.position
                                searchLightDragVec = Offset.Zero
                                searchLightDragDist = 0f
                                interactionScope.launch {
                                    if (currentReduceMotion) searchHaloProgress.snapTo(1f)
                                    else searchHaloProgress.animateTo(1f, CAPSULE_HALO_IN_SPRING)
                                }
                                while (true) {
                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        searchPressPhysics.pointerUp()
                                        interactionScope.launch {
                                            try {
                                                if (currentReduceMotion) searchHaloProgress.snapTo(0f)
                                                else searchHaloProgress.animateTo(0f, CAPSULE_HALO_OUT_SPRING)
                                            } finally {
                                                if (searchHaloProgress.value <= 0.002f) {
                                                    searchLightDragVec = Offset.Zero
                                                    searchLightDragDist = 0f
                                                }
                                            }
                                        }
                                        break
                                    } else {
                                        searchPressPhysics.pointerMove(
                                            change.position.x.toDouble() / d,
                                            change.position.y.toDouble() / d,
                                        )
                                        searchLightPos = change.position
                                        searchLightDragVec = change.position - searchLightDownPos
                                        searchLightDragDist = hypot(searchLightDragVec.x, searchLightDragVec.y)
                                    }
                                }
                            }
                        },
                ) {
                    // Subtle elevation shadow matching floating QWEA0 capsule (no white background fill)
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                alpha = if (useLiquidMerge && hasSearchMorph) morphSmoothstep(0.18f, 0.72f, tClamped) else scrimAlpha
                                scaleX = capSX
                                scaleY = capSY
                                translationX = capDriftXPx
                                translationY = capDriftYPx
                            }
                            .shadow(
                                elevation = (8f + 3f * searchHaloValue).dp,
                                shape = CircleShape,
                                clip = false,
                                ambientColor = Color.Black.copy(alpha = if (isDark) 0.24f else 0.11f),
                                spotColor = Color.Black.copy(alpha = if (isDark) 0.30f else 0.16f),
                            ),
                    )

                    // Capsule halo/rim-only overlay (less light than buttons; NO body wash)
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                scaleX = capSX
                                scaleY = capSY
                                translationX = capDriftXPx
                                translationY = capDriftYPx
                                shape = CircleShape
                                clip = true
                            }
                            .drawBehind {
                                val p = searchHaloProgress.value.coerceIn(0f, 1f)
                                if (p > 0.001f) {
                                    searchHaloRenderer.draw(
                                        scope = this,
                                        cornerRadiusPx = size.minDimension * 0.5f,
                                        position = searchLightPos,
                                        dragDistancePx = searchLightDragDist,
                                        isDark = isDark,
                                        progress = p,
                                        haloOnly = true,
                                        densityPx = densityPx,
                                    )
                                }
                            },
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                            .graphicsLayer {
                                translationX = capDriftXPx
                                translationY = capDriftYPx
                            }
                            .padding(horizontal = DesignTokens.SPACE_SM_MD_DP.dp),
                    ) {
                        val iconGlideX = if (useLiquidMerge && hasSearchMorph) {
                            val startCx = (searchBtnLocal!!.left + searchBtnLocal.right) / 2f
                            val endCx = capLocal!!.left + with(density) { (DesignTokens.SPACE_SM_MD_DP.dp + 9.dp).toPx() }
                            (startCx - endCx) * (1f - openProgress)
                        } else {
                            0f
                        }
                        val iconGlideY = if (useLiquidMerge && hasSearchMorph) {
                            val startCy = (searchBtnLocal!!.top + searchBtnLocal.bottom) / 2f
                            val endCy = (capLocal!!.top + capLocal.bottom) / 2f
                            (startCy - endCy) * (1f - openProgress)
                        } else {
                            0f
                        }
                        val baseSearchIconAlpha = if (useLiquidMerge && hasSearchMorph) 1f else scrimAlpha
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer {
                                    translationX = iconGlideX
                                    translationY = iconGlideY
                                },
                        ) {
                            if (searchDissolve.echoAlpha > 0.01f && baseSearchIconAlpha > 0.01f) {
                                Image(
                                    imageVector = AppIcons.Search,
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(iconInk),
                                    modifier = Modifier
                                        .size(18.dp)
                                        .graphicsLayer {
                                            scaleX = searchDissolve.echoScaleX
                                            scaleY = searchDissolve.echoScaleY
                                            alpha = searchDissolve.echoAlpha * baseSearchIconAlpha
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                renderEffect = if (searchDissolve.blurXPx > 0.25f || searchDissolve.blurYPx > 0.25f) {
                                                    BlurEffect(
                                                        radiusX = searchDissolve.blurXPx.coerceAtLeast(0.25f) * 1.45f,
                                                        radiusY = searchDissolve.blurYPx.coerceAtLeast(0.25f) * 1.45f,
                                                        edgeTreatment = TileMode.Decal,
                                                    )
                                                } else {
                                                    null
                                                }
                                            }
                                        },
                                )
                            }
                            Image(
                                imageVector = AppIcons.Search,
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(iconInk),
                                modifier = Modifier
                                    .size(18.dp)
                                    .graphicsLayer {
                                        scaleX = searchDissolve.primaryScaleX
                                        scaleY = searchDissolve.primaryScaleY
                                        alpha = searchDissolve.primaryAlpha * baseSearchIconAlpha
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            renderEffect = if (searchDissolve.blurXPx > 0.25f || searchDissolve.blurYPx > 0.25f) {
                                                BlurEffect(
                                                    radiusX = searchDissolve.blurXPx.coerceAtLeast(0.25f),
                                                    radiusY = searchDissolve.blurYPx.coerceAtLeast(0.25f),
                                                    edgeTreatment = TileMode.Decal,
                                                )
                                            } else {
                                                null
                                            }
                                        }
                                    },
                            )
                        }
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
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 16.sp),
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer { alpha = capsuleTextAlpha },
                        )
                        if (query.isNotEmpty()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                                    .clip(CircleShape)
                                    .graphicsLayer { alpha = capsuleTextAlpha }
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Clear search"
                                    }
                                    .clickable(enabled = visible) { queryState.clearText() },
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

                // Done glass capsule button: immediate micro-interaction (press light, swell,
                // stretch, drag, label dissolve & spread) identical to other glass buttons.
                val doneLightValue = doneLightProgress.value.coerceIn(0f, 1f)
                val doneRefRadiusPx = (doneLocal?.height ?: defaultShortSidePx) * 0.5f
                val doneLabelDissolve = computeDissolveMetrics(
                    dragVec = doneLightDragVec,
                    dragDistancePx = doneLightDragDist,
                    referenceRadiusPx = doneRefRadiusPx,
                    pressProgress = doneLightValue,
                    densityPx = densityPx,
                    extraMorphDissolve = if (useLiquidMerge) {
                        (1f - morphSmoothstep(0.42f, 0.92f, tClamped)) * 0.95f
                    } else {
                        0f
                    },
                )
                val menuMorphDissolve = computeDissolveMetrics(
                    dragVec = Offset(1f, 0f),
                    dragDistancePx = 0f,
                    referenceRadiusPx = doneRefRadiusPx,
                    pressProgress = 0f,
                    densityPx = densityPx,
                    extraMorphDissolve = if (useLiquidMerge) {
                        morphSmoothstep(0.04f, 0.42f, tClamped) * 0.95f
                    } else {
                        0f
                    },
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = DesignTokens.MIN_TOUCH_TARGET_DP.dp,
                            minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp,
                        )
                        .onGloballyPositioned { coords ->
                            doneWindowRect = coords.boundsInWindow()
                            val d = density.density
                            donePressPhysics.setSize(
                                (coords.size.width / d).toDouble(),
                                (coords.size.height / d).toDouble(),
                            )
                        }
                        .semantics {
                            role = Role.Button
                            contentDescription = "Done"
                            if (currentVisible) {
                                onClick(label = "Done") {
                                    currentOnDismiss()
                                    true
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (!currentVisible) return@awaitEachGesture
                                down.consume()
                                val d = density.density
                                val hitMarginPx = with(density) { 24.dp.toPx() }
                                donePressPhysics.pointerDown(
                                    down.position.x.toDouble() / d,
                                    down.position.y.toDouble() / d,
                                )
                                doneTickerRunning = true
                                doneLightDownPos = down.position
                                doneLightPos = down.position
                                doneLightDragVec = Offset.Zero
                                doneLightDragDist = 0f
                                interactionScope.launch {
                                    if (currentReduceMotion) doneLightProgress.snapTo(1f)
                                    else doneLightProgress.animateTo(1f, SEARCH_PRESS_LIGHT_IN_SPRING)
                                }
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        change?.consume()
                                        donePressPhysics.pointerUp()
                                        interactionScope.launch {
                                            try {
                                                if (currentReduceMotion) doneLightProgress.snapTo(0f)
                                                else doneLightProgress.animateTo(0f, SEARCH_PRESS_LIGHT_OUT_SPRING)
                                            } finally {
                                                if (doneLightProgress.value <= 0.002f) {
                                                    doneLightDragVec = Offset.Zero
                                                    doneLightDragDist = 0f
                                                }
                                            }
                                        }
                                        val hit = change != null &&
                                            change.position.x in -hitMarginPx..(size.width + hitMarginPx) &&
                                            change.position.y in -hitMarginPx..(size.height + hitMarginPx)
                                        if (hit && change.changedToUpIgnoreConsumed() && currentVisible) {
                                            currentOnDismiss()
                                        }
                                        break
                                    } else {
                                        change.consume()
                                        donePressPhysics.pointerMove(
                                            change.position.x.toDouble() / d,
                                            change.position.y.toDouble() / d,
                                        )
                                        doneLightPos = change.position
                                        doneLightDragVec = change.position - doneLightDownPos
                                        doneLightDragDist = hypot(doneLightDragVec.x, doneLightDragVec.y)
                                    }
                                }
                            }
                        },
                ) {
                    // Elevation shadow matching LiquidumGlassButton (lifts immediately on press)
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                alpha = if (useLiquidMerge && hasMenuMorph) morphSmoothstep(0.18f, 0.72f, tClamped) else scrimAlpha
                                scaleX = doneSX
                                scaleY = doneSY
                                translationX = doneDriftXPx
                                translationY = doneDriftYPx
                            }
                            .shadow(
                                elevation = (10f + 4.5f * doneLightValue).dp,
                                shape = CircleShape,
                                clip = false,
                                ambientColor = Color.Black.copy(
                                    alpha = if (isDark) 0.28f + 0.10f * doneLightValue else 0.14f + 0.06f * doneLightValue,
                                ),
                                spotColor = Color.Black.copy(
                                    alpha = if (isDark) 0.36f + 0.12f * doneLightValue else 0.20f + 0.08f * doneLightValue,
                                ),
                            ),
                    )

                    // Button-level press light (inset 3px rim highlight + inset 6px glow + soft sheen, NO white dot)
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                scaleX = doneSX
                                scaleY = doneSY
                                translationX = doneDriftXPx
                                translationY = doneDriftYPx
                                shape = CircleShape
                                clip = true
                            }
                            .drawBehind {
                                val p = doneLightProgress.value.coerceIn(0f, 1f)
                                if (p > 0.001f) {
                                    doneLightRenderer.draw(
                                        scope = this,
                                        cornerRadiusPx = size.minDimension * 0.5f,
                                        position = doneLightPos,
                                        dragDistancePx = doneLightDragDist,
                                        isDark = isDark,
                                        progress = p,
                                        haloOnly = false,
                                        densityPx = densityPx,
                                    )
                                }
                            },
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .graphicsLayer {
                                val labelSwellX = (1f + 0.14f * (doneSX - 1f)).coerceIn(0.95f, 1.18f)
                                val labelSwellY = (1f + 0.14f * (doneSY - 1f)).coerceIn(0.95f, 1.18f)
                                scaleX = labelSwellX
                                scaleY = labelSwellY
                                translationX = doneDriftXPx
                                translationY = doneDriftYPx
                            }
                            .padding(horizontal = 18.dp),
                    ) {
                        val menuGlideX = if (useLiquidMerge && hasMenuMorph) {
                            val startCx = (menuBtnLocal!!.left + menuBtnLocal.right) / 2f
                            val endCx = (doneLocal!!.left + doneLocal.right) / 2f
                            (startCx - endCx) * (1f - openProgress)
                        } else {
                            0f
                        }
                        val menuGlideY = if (useLiquidMerge && hasMenuMorph) {
                            val startCy = (menuBtnLocal!!.top + menuBtnLocal.bottom) / 2f
                            val endCy = (doneLocal!!.top + doneLocal.bottom) / 2f
                            (startCy - endCy) * (1f - openProgress)
                        } else {
                            0f
                        }

                        if (menuIconAlpha > 0.01f) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.graphicsLayer {
                                    val s = 0.80f + 0.20f * menuIconAlpha
                                    translationX = menuGlideX
                                    translationY = menuGlideY
                                    scaleX = s
                                    scaleY = s
                                },
                            ) {
                                if (menuMorphDissolve.echoAlpha > 0.01f) {
                                    Image(
                                        imageVector = AppIcons.Menu,
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(iconInk),
                                        modifier = Modifier
                                            .size(22.dp)
                                            .graphicsLayer {
                                                scaleX = menuMorphDissolve.echoScaleX
                                                scaleY = menuMorphDissolve.echoScaleY
                                                alpha = menuMorphDissolve.echoAlpha * menuIconAlpha
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                    renderEffect = if (menuMorphDissolve.blurXPx > 0.25f || menuMorphDissolve.blurYPx > 0.25f) {
                                                        BlurEffect(
                                                            radiusX = menuMorphDissolve.blurXPx.coerceAtLeast(0.25f) * 1.4f,
                                                            radiusY = menuMorphDissolve.blurYPx.coerceAtLeast(0.25f) * 1.4f,
                                                            edgeTreatment = TileMode.Decal,
                                                        )
                                                    } else {
                                                        null
                                                    }
                                                }
                                            },
                                    )
                                }
                                Image(
                                    imageVector = AppIcons.Menu,
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(iconInk),
                                    modifier = Modifier
                                        .size(22.dp)
                                        .graphicsLayer {
                                            scaleX = menuMorphDissolve.primaryScaleX
                                            scaleY = menuMorphDissolve.primaryScaleY
                                            alpha = menuMorphDissolve.primaryAlpha * menuIconAlpha
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                renderEffect = if (menuMorphDissolve.blurXPx > 0.25f || menuMorphDissolve.blurYPx > 0.25f) {
                                                    BlurEffect(
                                                        radiusX = menuMorphDissolve.blurXPx.coerceAtLeast(0.25f),
                                                        radiusY = menuMorphDissolve.blurYPx.coerceAtLeast(0.25f),
                                                        edgeTreatment = TileMode.Decal,
                                                    )
                                                } else {
                                                    null
                                                }
                                            }
                                        },
                                )
                            }
                        }

                        if (doneTextAlpha > 0.01f) {
                            Box(contentAlignment = Alignment.Center) {
                                if (doneLabelDissolve.echoAlpha > 0.01f) {
                                    BasicText(
                                        text = "Done",
                                        maxLines = 1,
                                        style = TextStyle(
                                            fontFamily = font,
                                            color = accent,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        modifier = Modifier.graphicsLayer {
                                            scaleX = doneLabelDissolve.echoScaleX
                                            scaleY = doneLabelDissolve.echoScaleY
                                            alpha = doneLabelDissolve.echoAlpha * doneTextAlpha
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                renderEffect = if (doneLabelDissolve.blurXPx > 0.25f || doneLabelDissolve.blurYPx > 0.25f) {
                                                    BlurEffect(
                                                        radiusX = doneLabelDissolve.blurXPx.coerceAtLeast(0.25f) * 1.4f,
                                                        radiusY = doneLabelDissolve.blurYPx.coerceAtLeast(0.25f) * 1.4f,
                                                        edgeTreatment = TileMode.Decal,
                                                    )
                                                } else {
                                                    null
                                                }
                                            }
                                        },
                                    )
                                }
                                BasicText(
                                    text = "Done",
                                    maxLines = 1,
                                    style = TextStyle(
                                        fontFamily = font,
                                        color = accent,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    modifier = Modifier.graphicsLayer {
                                        val s = 0.88f + 0.12f * doneTextAlpha
                                        scaleX = s * doneLabelDissolve.primaryScaleX
                                        scaleY = s * doneLabelDissolve.primaryScaleY
                                        alpha = doneLabelDissolve.primaryAlpha * doneTextAlpha
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            renderEffect = if (doneLabelDissolve.blurXPx > 0.25f || doneLabelDissolve.blurYPx > 0.25f) {
                                                BlurEffect(
                                                    radiusX = doneLabelDissolve.blurXPx.coerceAtLeast(0.25f),
                                                    radiusY = doneLabelDissolve.blurYPx.coerceAtLeast(0.25f),
                                                    edgeTreatment = TileMode.Decal,
                                                )
                                            } else {
                                                null
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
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
