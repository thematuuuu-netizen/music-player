package com.spike.glass.app

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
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
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.PrefsStore
import com.spike.glass.app.data.Song
import com.spike.glass.app.data.SyntheticLibrary
import com.spike.glass.app.glass.FloatingGlassDock
import com.spike.glass.app.glass.GlassThemeEnv
import com.spike.glass.app.glass.LiquidumGlassButton
import com.spike.glass.app.glass.LiquidumSwitch
import com.spike.glass.app.glass.LocalGlassBackdrop
import com.spike.glass.app.glass.LocalGlassThemeEnv
import com.spike.glass.app.glass.MiniPlayerDisplayState
import com.spike.glass.app.glass.backdropLumaEstimate
import com.spike.glass.app.glass.captureGlassBackdrop
import com.spike.glass.app.glass.rememberGlassBackdropState
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.AppColorPalettes
import com.spike.glass.design.tokens.AppColorTokens
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.GlassTab

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // Capture failures before Activity, Compose, or shader initialization.
        CrashCapture.install(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Phase2GlassRoot(
                onSystemBarsTheme = { dark ->
                    enableEdgeToEdge(
                        statusBarStyle = if (dark) {
                            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                        },
                        navigationBarStyle = if (dark) {
                            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                        },
                    )
                },
            )
        }
    }
}

@Composable
private fun Phase2GlassRoot(
    onSystemBarsTheme: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val prefsStore = remember(context) { PrefsStore(context) }
    var settings by remember { mutableStateOf(prefsStore.load()) }

    val systemDark = isSystemInDarkTheme()
    val systemReduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    val isDark = settings.darkModeOverride ?: systemDark
    val reduceMotion = settings.reduceMotionOverride ?: systemReduceMotion
    val tokens = remember(isDark, settings.palette) {
        AppColorPalettes.tokensFor(isDark, settings.palette)
    }

    LaunchedEffect(isDark) {
        onSystemBarsTheme(isDark)
    }

    val appearance = remember {
        GlassAppearance(initialDark = isDark, heightDp = DesignTokens.CAPSULE_HEIGHT_DP.toDouble())
    }
    appearance.setSystemDark(isDark)
    appearance.reduceTransparency = settings.reduceTransparency
    appearance.contrast = settings.highContrast
    appearance.sample(backdropLumaEstimate(tokens), snapImmediately = true)
    val appearanceSnap = appearance.snapshot()

    val themeEnv = GlassThemeEnv(
        tokens = tokens,
        appearance = appearance,
        appearanceSnapshot = appearanceSnap,
        reduceMotion = reduceMotion,
        reduceTransparency = settings.reduceTransparency,
        highContrast = settings.highContrast,
    )

    val backdropState = rememberGlassBackdropState()

    var selectedTab by remember { mutableStateOf(GlassTab.HOME) }
    var searchOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var loadedSong by remember { mutableStateOf<Song?>(null) }
    var playbackState by remember { mutableStateOf(PlaybackUiState.IDLE) }
    var bottomInsetDp by remember {
        mutableFloatStateOf(DesignTokens.BOTTOM_OFFSET_DP + DesignTokens.CAPSULE_HEIGHT_DP)
    }

    val songs = remember { SyntheticLibrary.songs }
    val filteredSongs = remember(songs, searchOpen, searchQuery, selectedTab) {
        val base = when (selectedTab) {
            GlassTab.ALBUMS -> songs.sortedBy { it.album }
            GlassTab.ARTISTS -> songs.sortedBy { it.artist }
            GlassTab.FAVORITES -> songs.filter { it.hasCover || it.id % 4 == 0 }
            GlassTab.PLAYLISTS -> songs.filterIndexed { i, _ -> i % 2 == 0 }
            GlassTab.HOME, GlassTab.SONGS -> songs
        }
        val q = searchQuery.trim()
        if (!searchOpen || q.isEmpty()) {
            base
        } else {
            base.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            }
        }
    }

    SideEffect {
        backdropState.notifySceneChanged()
    }

    CompositionLocalProvider(
        LocalGlassBackdrop provides backdropState,
        LocalGlassThemeEnv provides themeEnv,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(tokens.backgroundArgb)),
        ) {
            // Layer 1: Opaque scrollable library content captured once into sceneLayer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(backdropState.scrollInvalidator)
                    .captureGlassBackdrop(backdropState),
            ) {
                LibrarySampleContent(
                    selectedTab = selectedTab,
                    songs = filteredSongs,
                    loadedSong = loadedSong,
                    playbackState = playbackState,
                    bottomInsetDp = bottomInsetDp,
                    tokens = tokens,
                    searchOpen = searchOpen,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    onCloseSearch = {
                        searchOpen = false
                        searchQuery = ""
                    },
                    onPlaySong = { song ->
                        loadedSong = song
                        playbackState = PlaybackUiState.PLAYING
                    },
                    onTogglePlayPause = {
                        if (loadedSong == null) {
                            loadedSong = songs.first()
                            playbackState = PlaybackUiState.PLAYING
                        } else {
                            playbackState = if (playbackState == PlaybackUiState.PLAYING) {
                                PlaybackUiState.PAUSED
                            } else {
                                PlaybackUiState.PLAYING
                            }
                        }
                    },
                    onStopAndClear = {
                        playbackState = PlaybackUiState.STOPPED
                        loadedSong = null
                    },
                )
            }

            // Layer 2: Persistent top-right Search & Settings circular Liquidum buttons on all 6 tabs
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.MIN_TOUCH_SPACING_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 12.dp, end = DesignTokens.SPACE_MD_DP.dp),
            ) {
                LiquidumGlassButton(
                    icon = AppIcons.Search,
                    contentDescription = "Search",
                    onClick = {
                        searchOpen = !searchOpen
                        if (!searchOpen) searchQuery = ""
                        settingsOpen = false
                    },
                )
                LiquidumGlassButton(
                    icon = AppIcons.Menu,
                    contentDescription = "Settings",
                    onClick = {
                        settingsOpen = !settingsOpen
                    },
                )
            }

            // Quick Settings panel using LiquidumSwitch controls
            if (settingsOpen) {
                Phase2SettingsCard(
                    tokens = tokens,
                    showTabLabels = settings.showTabLabels,
                    onToggleShowTabLabels = { v ->
                        prefsStore.setShowTabLabels(v)
                        settings = settings.copy(showTabLabels = v)
                    },
                    isDark = isDark,
                    onToggleDark = { v ->
                        prefsStore.setDarkModeOverride(v)
                        settings = settings.copy(darkModeOverride = v)
                    },
                    reduceTransparency = settings.reduceTransparency,
                    onToggleReduceTransparency = { v ->
                        prefsStore.setReduceTransparency(v)
                        settings = settings.copy(reduceTransparency = v)
                    },
                    reduceMotion = reduceMotion,
                    onToggleReduceMotion = { v ->
                        prefsStore.setReduceMotionOverride(v)
                        settings = settings.copy(reduceMotionOverride = v)
                    },
                    onDismiss = { settingsOpen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 74.dp, end = 16.dp, start = 16.dp),
                )
            }

            // Layer 3: Floating 6-tab capsule + Addition 2 dynamic mini-player capsule
            FloatingGlassDock(
                selectedTab = selectedTab,
                onTabSelected = { tab ->
                    selectedTab = tab
                    settingsOpen = false
                },
                showTabLabels = settings.showTabLabels,
                miniPlayer = MiniPlayerDisplayState(
                    song = loadedSong,
                    playbackState = playbackState,
                ),
                onTogglePlayPause = {
                    if (loadedSong != null) {
                        playbackState = if (playbackState == PlaybackUiState.PLAYING) {
                            PlaybackUiState.PAUSED
                        } else {
                            PlaybackUiState.PLAYING
                        }
                    }
                },
                onNextTrack = {
                    val cur = loadedSong
                    val nextIdx = if (cur == null) 0 else (songs.indexOfFirst { it.id == cur.id } + 1) % songs.size
                    loadedSong = songs[nextIdx]
                    playbackState = PlaybackUiState.PLAYING
                },
                onOpenNowPlaying = {
                    // Phase 4 connects full Now Playing; toggle play/pause cleanly in Phase 2
                    if (loadedSong != null) {
                        playbackState = if (playbackState == PlaybackUiState.PLAYING) {
                            PlaybackUiState.PAUSED
                        } else {
                            PlaybackUiState.PLAYING
                        }
                    }
                },
                onBottomInsetDpChanged = { bottomInsetDp = it },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun LibrarySampleContent(
    selectedTab: GlassTab,
    songs: List<Song>,
    loadedSong: Song?,
    playbackState: PlaybackUiState,
    bottomInsetDp: Float,
    tokens: AppColorTokens,
    searchOpen: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onPlaySong: (Song) -> Unit,
    onTogglePlayPause: () -> Unit,
    onStopAndClear: () -> Unit,
) {
    val context = LocalContext.current
    val bg = Color(tokens.backgroundArgb)
    val surface = Color(tokens.surfaceArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val divider = Color(tokens.dividerArgb)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(bg),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = (bottomInsetDp + DesignTokens.SPACE_MD_DP).dp,
        ),
    ) {
        item(key = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = DesignTokens.SPACE_MD_DP.dp, end = 132.dp, top = 8.dp, bottom = 12.dp),
            ) {
                BasicText(
                    text = selectedTab.label,
                    style = TextStyle(
                        color = textPrimary,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = Modifier.height(4.dp))
                BasicText(
                    text = "${songs.size} tracks • Glass & Dock Preview",
                    style = TextStyle(
                        color = textSecondary,
                        fontSize = 14.sp,
                    ),
                )
            }
        }

        if (searchOpen) {
            item(key = "search_bar") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(surface)
                        .border(1.dp, divider, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                ) {
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(color = textPrimary, fontSize = 16.sp),
                        cursorBrush = SolidColor(accent),
                        decorationBox = { inner ->
                            Box(modifier = Modifier.weight(1f).padding(vertical = 10.dp)) {
                                if (searchQuery.isEmpty()) {
                                    BasicText(
                                        text = "Search songs, artists, albums...",
                                        style = TextStyle(color = textSecondary, fontSize = 16.sp),
                                    )
                                }
                                inner()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                            .clip(CircleShape)
                            .semantics {
                                role = Role.Button
                                contentDescription = "Close search"
                            }
                            .clickable(onClick = onCloseSearch),
                    ) {
                        Image(
                            imageVector = AppIcons.Close,
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(textSecondary),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Quick playback state actions verifying Addition 2 mini-player appear / pause / stop
        item(key = "playback_bar") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                ActionChip(
                    label = if (playbackState == PlaybackUiState.PLAYING) "Pause" else "Play Sample",
                    container = accent,
                    contentColor = onAccent,
                    onClick = onTogglePlayPause,
                )
                ActionChip(
                    label = "Stop & Clear",
                    container = surface,
                    contentColor = textPrimary,
                    onClick = onStopAndClear,
                )
            }
        }

        items(songs, key = { it.id }) { song ->
            val isCurrent = loadedSong?.id == song.id
            val coverBmp = remember(song.coverIndex) {
                song.coverIndex?.let { CoverLoader.loadBitmap(context, it, 160) }
            }
            val grad = remember(song.id) { CoverLoader.coverlessGradient(song.id) }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp)
                    .clickable { onPlaySong(song) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (coverBmp != null) {
                        Image(
                            bitmap = coverBmp,
                            contentDescription = song.album,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.linearGradient(listOf(grad.first, grad.second))),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = song.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = if (isCurrent) accent else textPrimary,
                            fontSize = 16.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        ),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    BasicText(
                        text = "${song.artist} · ${song.album}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = textSecondary,
                            fontSize = 13.sp,
                        ),
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                BasicText(
                    text = song.duration,
                    style = TextStyle(
                        color = if (isCurrent) accent else textSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 76.dp, end = 16.dp)
                    .height(1.dp)
                    .background(divider),
            )
        }
    }
}

@Composable
private fun ActionChip(
    label: String,
    container: Color,
    contentColor: Color,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .defaultMinSize(minWidth = 88.dp, minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(container)
            .semantics { role = Role.Button }
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = contentColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

@Composable
private fun Phase2SettingsCard(
    tokens: AppColorTokens,
    showTabLabels: Boolean,
    onToggleShowTabLabels: (Boolean) -> Unit,
    isDark: Boolean,
    onToggleDark: (Boolean) -> Unit,
    reduceTransparency: Boolean,
    onToggleReduceTransparency: (Boolean) -> Unit,
    reduceMotion: Boolean,
    onToggleReduceMotion: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val surface = Color(tokens.surfaceElevatedArgb)
    val border = Color(tokens.dividerArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(surface)
            .border(1.dp, border, RoundedCornerShape(24.dp))
            .padding(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            BasicText(
                text = "Appearance & Accessibility",
                style = TextStyle(
                    color = textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                modifier = Modifier.weight(1f),
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                    .clip(CircleShape)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Close settings"
                    }
                    .clickable(onClick = onDismiss),
            ) {
                Image(
                    imageVector = AppIcons.Close,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(textSecondary),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        SwitchSettingRow(
            title = "Show Tab Labels",
            subtitle = "Default off for icon-first capsule",
            checked = showTabLabels,
            onCheckedChange = onToggleShowTabLabels,
            accent = accent,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
        )
        SwitchSettingRow(
            title = "Dark Theme",
            subtitle = "Switch light/dark adaptive glass",
            checked = isDark,
            onCheckedChange = onToggleDark,
            accent = accent,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
        )
        SwitchSettingRow(
            title = "Reduce Transparency",
            subtitle = "Heavy 20dp blur, zero refraction",
            checked = reduceTransparency,
            onCheckedChange = onToggleReduceTransparency,
            accent = accent,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
        )
        SwitchSettingRow(
            title = "Reduce Motion",
            subtitle = "Disable swell, flex & lens lift",
            checked = reduceMotion,
            onCheckedChange = onToggleReduceMotion,
            accent = accent,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
        )
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accent: Color,
    textPrimary: Color,
    textSecondary: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
            BasicText(
                text = subtitle,
                style = TextStyle(
                    color = textSecondary,
                    fontSize = 12.sp,
                ),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        LiquidumSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            labelDescription = title,
            activeColor = accent,
        )
    }
}
