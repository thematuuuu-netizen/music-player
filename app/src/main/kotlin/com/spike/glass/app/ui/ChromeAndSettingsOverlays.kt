package com.spike.glass.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spike.glass.app.data.Album
import com.spike.glass.app.data.AppSettingsState
import com.spike.glass.app.data.Artist
import com.spike.glass.app.data.COVER_COUNT
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.Song
import com.spike.glass.app.glass.LiquidumGlassButton
import com.spike.glass.app.glass.LiquidumPressIconButton
import com.spike.glass.app.glass.LiquidumSwitch
import com.spike.glass.app.glass.LocalGlassBackdrop
import com.spike.glass.app.glass.LocalGlassThemeEnv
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
import kotlin.math.roundToInt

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
            .padding(top = DesignTokens.SPACE_SM_MD_DP.dp, end = DesignTokens.SPACE_MD_DP.dp)
            .graphicsLayer {
                scaleX = animScale
                scaleY = animScale
                alpha = animAlpha.coerceIn(0f, 1f)
            },
    ) {
        LiquidumGlassButton(
            icon = AppIcons.Search,
            contentDescription = "Search",
            enabled = visible,
            onClick = onSearchClick,
        )
        LiquidumGlassButton(
            icon = AppIcons.Menu,
            contentDescription = "Settings and navigation menu",
            enabled = visible,
            onClick = onMenuClick,
        )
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
) {
    val backdrop = LocalGlassBackdrop.current
    val openProgress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.78f, stiffness = 438.6f),
        label = "searchOpen",
    )
    val fadeProgress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.86f, stiffness = 607.1f),
        label = "searchFade",
    )
    val focusScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.92f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.80f, stiffness = 438.6f),
        label = "searchFocus",
    )

    val isTransitioning = (visible && fadeProgress < 0.999f) || (!visible && fadeProgress > 0.002f)
    DisposableEffect(backdrop, isTransitioning) {
        val endMotion = if (isTransitioning) backdrop?.beginAnimationMotion() else null
        onDispose { endMotion?.invoke() }
    }

    if (!visible && fadeProgress <= 0.002f && openProgress <= 0.002f) return

    val font = LocalAppFontFamily.current
    val bg = Color(tokens.backgroundArgb)
    val surface = Color(tokens.surfaceArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val divider = Color(tokens.dividerArgb)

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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.92f, 0.05f)
                val s = 0.88f + 0.12f * openProgress
                scaleX = s
                scaleY = s
                translationY = (1f - openProgress) * 14.dp.toPx()
                alpha = fadeProgress.coerceIn(0f, 1f)
            }
            .background(bg)
            .clickable(
                interactionSource = searchInteractionSource,
                indication = null,
                enabled = visible,
                onClick = {},
            )
            .statusBarsPadding()
            .padding(top = DesignTokens.SPACE_SM_DP.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(1f, 0.5f)
                    scaleX = focusScale
                },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                    .clip(RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
                    .background(surface)
                    .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
                    .padding(horizontal = DesignTokens.SPACE_SM_MD_DP.dp),
            ) {
                val iconInk = strictIconInk(LocalGlassThemeEnv.current?.appearanceSnapshot?.isDark ?: false)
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
            Spacer(modifier = Modifier.width(DesignTokens.SPACE_SM_DP.dp))
            PrimaryActionPill(
                label = "Done",
                container = surface,
                contentColor = accent,
                onClick = onDismiss,
            )
        }

        val resultChevronInk = strictIconInk(LocalGlassThemeEnv.current?.appearanceSnapshot?.isDark ?: false)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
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
 * Tab Labels toggle [OFF default], Theme/Palette, Whole-app Font, Music Pitch/Speed/EQ).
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
    onSetSpeed: (Float) -> Unit,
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
                    if (matchesFilter("speed", "tempo", "audio", "playback")) {
                        AudioParameterStepperCard(
                            title = "Playback Speed",
                            valueText = "${((settings.playbackSpeed * 100).roundToInt() / 100f)}x",
                            tokens = tokens,
                            onDecrease = { onSetSpeed((settings.playbackSpeed - 0.05f).coerceIn(0.5f, 2.0f)) },
                            onReset = { onSetSpeed(1.0f) },
                            onIncrease = { onSetSpeed((settings.playbackSpeed + 0.05f).coerceIn(0.5f, 2.0f)) },
                        )
                    }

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
