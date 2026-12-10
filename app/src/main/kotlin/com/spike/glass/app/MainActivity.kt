package com.spike.glass.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.LocalLibrarySnapshot
import com.spike.glass.app.data.LocalMusicRepository
import com.spike.glass.app.data.PrefsStore
import com.spike.glass.app.data.Song
import com.spike.glass.app.data.SyntheticLibrary
import com.spike.glass.app.glass.FloatingGlassDock
import com.spike.glass.app.glass.GlassThemeEnv
import com.spike.glass.app.glass.LocalGlassBackdrop
import com.spike.glass.app.glass.LocalGlassThemeEnv
import com.spike.glass.app.glass.MiniPlayerDisplayState
import com.spike.glass.app.glass.backdropLumaEstimate
import com.spike.glass.app.glass.captureGlassBackdrop
import com.spike.glass.app.glass.rememberGlassBackdropState
import com.spike.glass.app.player.AudioPlaybackController
import com.spike.glass.app.ui.AddToPlaylistModal
import com.spike.glass.app.ui.AddTracksToPlaylistModal
import com.spike.glass.app.ui.AppThemeSupport
import com.spike.glass.app.ui.AudioPermissionRationaleModal
import com.spike.glass.app.ui.ChangeCoverSheet
import com.spike.glass.app.ui.DetailRoute
import com.spike.glass.app.ui.DrawerAndSettingsPanel
import com.spike.glass.app.ui.LibraryScreenHost
import com.spike.glass.app.ui.LocalAppFontFamily
import com.spike.glass.app.ui.LocalMotionStyle
import com.spike.glass.app.ui.NowPlayingAudioSheet
import com.spike.glass.app.ui.NowPlayingOverlay
import com.spike.glass.app.ui.SearchOverlayPanel
import com.spike.glass.app.ui.SongMoreActionsSheet
import com.spike.glass.app.ui.TopRightPersistentChrome
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.player.PlaylistOperations
import com.spike.glass.design.player.UserPlaylist
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.AppColorPalettes
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.GlassTab
import com.spike.glass.design.tokens.MotionStyleChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // Capture failures before Activity, Compose, or shader initialization (`KNOWN-BUGS.md` §1).
        CrashCapture.install(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MusicPlayerRoot(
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
private fun MusicPlayerRoot(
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
    val appFontFamily = remember(settings.fontChoiceId) {
        AppThemeSupport.fontFamilyFor(settings.fontChoiceId)
    }
    val motionStyle = remember(settings.motionStyleId) {
        MotionStyleChoice.fromId(settings.motionStyleId)
    }

    LaunchedEffect(isDark) {
        onSystemBarsTheme(isDark)
    }

    val player = remember {
        AudioPlaybackController(
            initialSpeed = settings.playbackSpeed,
            initialPitch = settings.playbackPitch,
            initialEqEnabled = settings.eqEnabled,
            initialEqBandsDb = settings.eqBandsDb,
            context = context,
        )
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }

    var hasAudioPermission by remember { mutableStateOf(LocalMusicRepository.hasAudioPermission(context)) }
    var rescanNonce by remember { mutableIntStateOf(0) }
    var localSnapshot by remember { mutableStateOf<LocalLibrarySnapshot?>(null) }
    var hasCompletedInitialLocalScan by remember { mutableStateOf(!hasAudioPermission) }
    var showAudioRationale by remember {
        mutableStateOf(!hasAudioPermission && !settings.hasRequestedAudioPermission)
    }

    var selectedTab by remember { mutableStateOf(GlassTab.HOME) }
    var detailRoute by remember { mutableStateOf<DetailRoute>(DetailRoute.None) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasAudioPermission = granted
        prefsStore.setHasRequestedAudioPermission(true)
        settings = settings.copy(hasRequestedAudioPermission = true)
        if (granted) {
            hasCompletedInitialLocalScan = false
            rescanNonce++
        } else {
            hasCompletedInitialLocalScan = true
        }
    }

    // Foreground-scoped MediaStore ContentObserver: attaches on ON_START (or immediate grant while
    // started) and immediately detaches on ON_STOP so background battery draw is zero (`§2`, `§4`).
    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(lifecycleOwner, context, hasAudioPermission) {
        var unregisterObserver: (() -> Unit)? = null
        if (lifecycleOwner != null) {
            if (hasAudioPermission && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                unregisterObserver = LocalMusicRepository.registerObserver(context) {
                    rescanNonce++
                }
            }
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        val grantedNow = LocalMusicRepository.hasAudioPermission(context)
                        if (grantedNow != hasAudioPermission) {
                            hasAudioPermission = grantedNow
                            if (grantedNow) {
                                showAudioRationale = false
                                hasCompletedInitialLocalScan = false
                                rescanNonce++
                            }
                        }
                        if (grantedNow && unregisterObserver == null) {
                            unregisterObserver = LocalMusicRepository.registerObserver(context) {
                                rescanNonce++
                            }
                        }
                    }
                    Lifecycle.Event.ON_STOP -> {
                        unregisterObserver?.invoke()
                        unregisterObserver = null
                    }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                unregisterObserver?.invoke()
                unregisterObserver = null
            }
        } else {
            onDispose { }
        }
    }

    LaunchedEffect(hasAudioPermission, rescanNonce) {
        if (hasAudioPermission) {
            val prevIsReal = localSnapshot?.isRealLibrary == true
            val scanned = withContext(Dispatchers.IO) {
                LocalMusicRepository.scanDeviceMusic(context)
            }
            localSnapshot = scanned
            hasCompletedInitialLocalScan = true
            if (scanned.isRealLibrary && !prevIsReal) {
                detailRoute = DetailRoute.None
            }
        } else {
            localSnapshot = null
            hasCompletedInitialLocalScan = true
        }
    }

    val requestPermissionFromBanner: () -> Unit = {
        val perm = LocalMusicRepository.requiredAudioPermission()
        val grantedNow = LocalMusicRepository.hasAudioPermission(context)
        if (grantedNow) {
            hasAudioPermission = true
            hasCompletedInitialLocalScan = false
            rescanNonce++
        } else {
            val activity = context as? ComponentActivity
            val canShowSystemPrompt = activity != null && (
                !settings.hasRequestedAudioPermission ||
                    ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
                )
            if (canShowSystemPrompt) {
                prefsStore.setHasRequestedAudioPermission(true)
                settings = settings.copy(hasRequestedAudioPermission = true)
                audioPermissionLauncher.launch(perm)
            } else {
                // Permanently denied on Android: open app settings directly without looping
                runCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        ),
                    )
                }
            }
        }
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

    var searchOpen by remember { mutableStateOf(false) }
    var drawerSettingsOpen by remember { mutableStateOf(false) }
    var nowPlayingOpen by remember { mutableStateOf(false) }

    var actionSheetSong by remember { mutableStateOf<Song?>(null) }
    var addToPlaylistSong by remember { mutableStateOf<Song?>(null) }
    var changeCoverSong by remember { mutableStateOf<Song?>(null) }
    var addTracksPlaylistId by remember { mutableStateOf<String?>(null) }
    var audioSettingsModalOpen by remember { mutableStateOf(false) }

    var bottomInsetDp by remember {
        mutableFloatStateOf(DesignTokens.BOTTOM_OFFSET_DP + DesignTokens.CAPSULE_HEIGHT_DP)
    }

    val snap = localSnapshot
    val hasRealLocalTracks = hasAudioPermission && (snap?.isRealLibrary == true)
    val waitingInitialLocalScan = hasAudioPermission && !hasCompletedInitialLocalScan
    val songs = when {
        hasRealLocalTracks -> snap!!.songs
        waitingInitialLocalScan -> emptyList()
        else -> SyntheticLibrary.songs
    }
    val albums = when {
        hasRealLocalTracks -> snap!!.albums
        waitingInitialLocalScan -> emptyList()
        else -> SyntheticLibrary.albums
    }
    val artists = when {
        hasRealLocalTracks -> snap!!.artists
        waitingInitialLocalScan -> emptyList()
        else -> SyntheticLibrary.artists
    }
    val isRealLibraryDisplay = hasRealLocalTracks || waitingInitialLocalScan

    val loadedSong = player.currentSong
    val isPlaying = player.playbackState == PlaybackUiState.PLAYING

    LaunchedEffect(loadedSong) {
        if (loadedSong == null) {
            nowPlayingOpen = false
        }
    }

    val npTarget = if (nowPlayingOpen && loadedSong != null) 1f else 0f
    val npStiffness = (if (nowPlayingOpen) 480f else 680f) / motionStyle.durationScale.coerceAtLeast(0.5f)
    val npProgress by animateFloatAsState(
        targetValue = npTarget,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.92f, stiffness = npStiffness),
        label = "nowPlayingTransition",
    )

    // Advance playback clock ONLY while actually playing (0 tickers at rest)
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var lastNs = 0L
        while (isPlaying) {
            withFrameNanos { ns ->
                val dtMs = if (lastNs == 0L) 16L else ((ns - lastNs) / 1_000_000L).coerceIn(0L, 200L)
                lastNs = ns
                player.stepClock(dtMs)
            }
        }
    }

    val lastScreenPhase = remember(selectedTab, detailRoute, nowPlayingOpen, searchOpen, drawerSettingsOpen) {
        when {
            nowPlayingOpen -> "now_playing"
            drawerSettingsOpen -> "drawer_settings"
            searchOpen -> "search"
            detailRoute != DetailRoute.None -> detailRoute.toString()
            else -> "tab_${selectedTab.name.lowercase()}"
        }
    }
    LaunchedEffect(lastScreenPhase) {
        CrashCapture.recordPhase(lastScreenPhase)
    }

    BackHandler(
        enabled = showAudioRationale || audioSettingsModalOpen || actionSheetSong != null ||
            addToPlaylistSong != null || changeCoverSong != null || addTracksPlaylistId != null ||
            drawerSettingsOpen || searchOpen || nowPlayingOpen || detailRoute != DetailRoute.None,
    ) {
        when {
            showAudioRationale -> {
                showAudioRationale = false
                prefsStore.setHasRequestedAudioPermission(true)
                settings = settings.copy(hasRequestedAudioPermission = true)
            }
            audioSettingsModalOpen -> audioSettingsModalOpen = false
            changeCoverSong != null -> changeCoverSong = null
            addToPlaylistSong != null -> addToPlaylistSong = null
            addTracksPlaylistId != null -> addTracksPlaylistId = null
            actionSheetSong != null -> actionSheetSong = null
            drawerSettingsOpen -> drawerSettingsOpen = false
            searchOpen -> searchOpen = false
            nowPlayingOpen -> nowPlayingOpen = false
            detailRoute != DetailRoute.None -> detailRoute = DetailRoute.None
        }
    }

    // Invalidate shared scene backdrop ONLY when visible scene state changes (never per playback tick)
    LaunchedEffect(
        selectedTab,
        detailRoute,
        searchOpen,
        drawerSettingsOpen,
        settings,
        loadedSong?.id,
        npProgress < 0.99f,
    ) {
        backdropState.notifySceneChanged()
    }

    CompositionLocalProvider(
        LocalGlassBackdrop provides backdropState,
        LocalGlassThemeEnv provides themeEnv,
        LocalAppFontFamily provides appFontFamily,
        LocalMotionStyle provides motionStyle,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(tokens.backgroundArgb)),
        ) {
            // Hide underlying chrome cleanly once Now Playing transition settles (prevents ghosting & idle glass passes)
            if (npProgress < 0.99f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = (1f - npProgress * 0.45f).coerceIn(0f, 1f) },
                ) {
                    // Layer 1: Opaque library/detail content captured once into sceneLayer
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(backdropState.scrollInvalidator)
                            .captureGlassBackdrop(backdropState),
                    ) {
                        LibraryScreenHost(
                            selectedTab = selectedTab,
                            detailRoute = detailRoute,
                            onOpenDetail = { detailRoute = it },
                            onCloseDetail = { detailRoute = DetailRoute.None },
                            songs = songs,
                            albums = albums,
                            artists = artists,
                            playlists = settings.playlists,
                            favoriteSongIds = settings.favoriteSongIds,
                            coverOverrides = settings.songCoverOverrides,
                            loadedSongId = loadedSong?.id,
                            isPlaying = isPlaying,
                            bottomInsetDp = bottomInsetDp,
                            tokens = tokens,
                            onPlaySong = { song, list ->
                                val idx = list.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                                player.playQueue(list, idx)
                            },
                            onShuffleSongs = { list ->
                                if (list.isNotEmpty()) {
                                    player.shuffleEnabled = true
                                    player.playQueue(list.shuffled(), 0)
                                }
                            },
                            onToggleFavorite = { songId ->
                                val next = if (songId in settings.favoriteSongIds) {
                                    settings.favoriteSongIds - songId
                                } else {
                                    settings.favoriteSongIds + songId
                                }
                                prefsStore.setFavorites(next)
                                settings = settings.copy(favoriteSongIds = next)
                            },
                            onOpenSongMore = { actionSheetSong = it },
                            onCreatePlaylist = { name ->
                                val newPl = UserPlaylist(
                                    id = "pl_${System.currentTimeMillis()}",
                                    name = name,
                                    songIds = emptyList(),
                                )
                                val next = listOf(newPl) + settings.playlists
                                prefsStore.setPlaylists(next)
                                settings = settings.copy(playlists = next)
                            },
                            onDeletePlaylist = { plId ->
                                val next = settings.playlists.filterNot { it.id == plId }
                                prefsStore.setPlaylists(next)
                                settings = settings.copy(playlists = next)
                            },
                            onRemoveFromPlaylist = { plId, idx ->
                                val next = PlaylistOperations.removeSongAt(settings.playlists, plId, idx)
                                prefsStore.setPlaylists(next)
                                settings = settings.copy(playlists = next)
                            },
                            onMovePlaylistSong = { plId, from, to ->
                                val next = PlaylistOperations.moveSong(settings.playlists, plId, from, to)
                                prefsStore.setPlaylists(next)
                                settings = settings.copy(playlists = next)
                            },
                            onOpenAddTrackToPlaylist = { addTracksPlaylistId = it },
                            isRealLibrary = isRealLibraryDisplay,
                            hasAudioPermission = hasAudioPermission,
                            onGrantAudioPermission = requestPermissionFromBanner,
                            onRescanLibrary = { rescanNonce++ },
                            titleOverrides = settings.songTitleOverrides,
                            artistOverrides = settings.songArtistOverrides,
                        )
                    }

                    if (searchOpen) {
                        SearchOverlayPanel(
                            songs = songs,
                            albums = albums,
                            artists = artists,
                            playlists = settings.playlists,
                            coverOverrides = settings.songCoverOverrides,
                            titleOverrides = settings.songTitleOverrides,
                            artistOverrides = settings.songArtistOverrides,
                            favoriteSongIds = settings.favoriteSongIds,
                            loadedSongId = loadedSong?.id,
                            isPlaying = isPlaying,
                            bottomInsetDp = bottomInsetDp,
                            tokens = tokens,
                            onDismiss = { searchOpen = false },
                            onPlaySong = { song, list ->
                                val idx = list.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                                player.playQueue(list, idx)
                            },
                            onOpenAlbum = { detailRoute = DetailRoute.AlbumDetail(it.id) },
                            onOpenArtist = { detailRoute = DetailRoute.ArtistDetail(it.id) },
                            onOpenPlaylist = { detailRoute = DetailRoute.PlaylistDetail(it.id) },
                            onToggleFavorite = { songId ->
                                val next = if (songId in settings.favoriteSongIds) {
                                    settings.favoriteSongIds - songId
                                } else {
                                    settings.favoriteSongIds + songId
                                }
                                prefsStore.setFavorites(next)
                                settings = settings.copy(favoriteSongIds = next)
                            },
                            onOpenSongMore = { actionSheetSong = it },
                        )
                    }

                    // Layer 2: Persistent top-right Search & Settings buttons on every screen
                    if (!searchOpen) {
                        TopRightPersistentChrome(
                            onSearchClick = {
                                searchOpen = true
                                drawerSettingsOpen = false
                            },
                            onMenuClick = {
                                drawerSettingsOpen = !drawerSettingsOpen
                            },
                            modifier = Modifier.align(Alignment.TopEnd),
                        )
                    }

                    // Layer 3: Floating 6-tab capsule + dynamic mini-player capsule
                    FloatingGlassDock(
                        selectedTab = selectedTab,
                        onTabSelected = { tab ->
                            selectedTab = tab
                            detailRoute = DetailRoute.None
                            drawerSettingsOpen = false
                            searchOpen = false
                        },
                        showTabLabels = settings.showTabLabels,
                        miniPlayer = MiniPlayerDisplayState(
                            song = loadedSong,
                            playbackState = player.playbackState,
                            resolvedCoverIndex = loadedSong?.let {
                                CoverLoader.resolvedCoverIndex(it, settings.songCoverOverrides)
                            },
                            coverSource = loadedSong?.let {
                                CoverLoader.resolvedCoverSource(it, settings.songCoverOverrides)
                            } ?: CoverLoader.CoverSource(),
                            resolvedTitle = loadedSong?.let {
                                CoverLoader.resolvedTitle(it, settings.songTitleOverrides)
                            }.orEmpty(),
                            resolvedArtist = loadedSong?.let {
                                CoverLoader.resolvedArtist(it, settings.songArtistOverrides)
                            }.orEmpty(),
                        ),
                        progressProvider = {
                            val d = player.durationMs
                            if (d > 0L) (player.positionMs.toFloat() / d.toFloat()).coerceIn(0f, 1f) else 0f
                        },
                        onTogglePlayPause = { player.togglePlayPause(songs) },
                        onNextTrack = { player.skipNext() },
                        onOpenNowPlaying = {
                            if (loadedSong != null) nowPlayingOpen = true
                        },
                        onBottomInsetDpChanged = { bottomInsetDp = it },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }

            // Phase 4: Full-screen Now Playing + Static Cover Ambient / Animated Halo + Synced Lyrics
            if (npProgress > 0.001f && loadedSong != null) {
                NowPlayingOverlay(
                    song = loadedSong,
                    resolvedCoverIndex = CoverLoader.resolvedCoverIndex(loadedSong, settings.songCoverOverrides),
                    isFavorite = loadedSong.id in settings.favoriteSongIds,
                    player = player,
                    settings = settings,
                    reduceMotion = reduceMotion,
                    tokens = tokens,
                    transitionProgress = npProgress,
                    onCollapse = { nowPlayingOpen = false },
                    onToggleFavorite = {
                        val next = if (loadedSong.id in settings.favoriteSongIds) {
                            settings.favoriteSongIds - loadedSong.id
                        } else {
                            settings.favoriteSongIds + loadedSong.id
                        }
                        prefsStore.setFavorites(next)
                        settings = settings.copy(favoriteSongIds = next)
                    },
                    onOpenSongMore = { actionSheetSong = loadedSong },
                    onSetSpeed = { sp ->
                        prefsStore.setPlaybackSpeed(sp)
                        player.setAudioSpeed(sp)
                        settings = settings.copy(playbackSpeed = sp)
                    },
                    onSetPitch = { pt ->
                        prefsStore.setPlaybackPitch(pt)
                        player.setAudioPitch(pt)
                        settings = settings.copy(playbackPitch = pt)
                    },
                    onSetEqEnabled = { en ->
                        prefsStore.setEqEnabled(en)
                        player.setEqualizer(en, settings.eqBandsDb)
                        settings = settings.copy(eqEnabled = en)
                    },
                    onSetEqBands = { bands ->
                        prefsStore.setEqBands(bands)
                        player.setEqualizer(settings.eqEnabled, bands)
                        settings = settings.copy(eqBandsDb = bands)
                    },
                    onSetLyricsFontScale = { sc ->
                        prefsStore.setLyricsFontScale(sc)
                        settings = settings.copy(lyricsFontScale = sc)
                    },
                    onSetLyricsAnimStyle = { st ->
                        prefsStore.setLyricsAnimStyle(st)
                        settings = settings.copy(lyricsAnimStyleId = st)
                    },
                )
            }

            if (drawerSettingsOpen) {
                DrawerAndSettingsPanel(
                    settings = settings,
                    effectiveDark = isDark,
                    effectiveReduceMotion = reduceMotion,
                    tokens = tokens,
                    onSelectTab = { tab ->
                        selectedTab = tab
                        detailRoute = DetailRoute.None
                    },
                    onToggleTabLabels = { v ->
                        prefsStore.setShowTabLabels(v)
                        settings = settings.copy(showTabLabels = v)
                    },
                    onSetDarkOverride = { v ->
                        prefsStore.setDarkModeOverride(v)
                        settings = settings.copy(darkModeOverride = v)
                    },
                    onSetPalette = { pal ->
                        prefsStore.setPalette(pal)
                        settings = settings.copy(palette = pal)
                    },
                    onSetFontChoice = { f ->
                        prefsStore.setFontChoice(f)
                        settings = settings.copy(fontChoiceId = f)
                    },
                    onSetMotionStyle = { m ->
                        prefsStore.setMotionStyle(m)
                        settings = settings.copy(motionStyleId = m)
                    },
                    onSetSpeed = { sp ->
                        prefsStore.setPlaybackSpeed(sp)
                        player.setAudioSpeed(sp)
                        settings = settings.copy(playbackSpeed = sp)
                    },
                    onSetPitch = { pt ->
                        prefsStore.setPlaybackPitch(pt)
                        player.setAudioPitch(pt)
                        settings = settings.copy(playbackPitch = pt)
                    },
                    onSetEqEnabled = { en ->
                        prefsStore.setEqEnabled(en)
                        player.setEqualizer(en, settings.eqBandsDb)
                        settings = settings.copy(eqEnabled = en)
                    },
                    onSetEqBands = { bands ->
                        prefsStore.setEqBands(bands)
                        player.setEqualizer(settings.eqEnabled, bands)
                        settings = settings.copy(eqBandsDb = bands)
                    },
                    onSetReduceTransparency = { v ->
                        prefsStore.setReduceTransparency(v)
                        settings = settings.copy(reduceTransparency = v)
                    },
                    onSetReduceMotion = { v ->
                        prefsStore.setReduceMotionOverride(v)
                        settings = settings.copy(reduceMotionOverride = v)
                    },
                    onSetHighContrast = { v ->
                        prefsStore.setHighContrast(v)
                        settings = settings.copy(highContrast = v)
                    },
                    onOpenNowPlaying = {
                        if (loadedSong != null) nowPlayingOpen = true
                    },
                    hasActiveTrack = loadedSong != null,
                    onDismiss = { drawerSettingsOpen = false },
                )
            }

            // Song Quick Actions Modal
            actionSheetSong?.let { song ->
                SongMoreActionsSheet(
                    song = song,
                    isFavorite = song.id in settings.favoriteSongIds,
                    tokens = tokens,
                    onPlayNow = { player.playSong(song, songs) },
                    onPlayNext = { player.playNext(song) },
                    onAddToQueue = { player.addToQueue(song) },
                    onToggleFavorite = {
                        val next = if (song.id in settings.favoriteSongIds) {
                            settings.favoriteSongIds - song.id
                        } else {
                            settings.favoriteSongIds + song.id
                        }
                        prefsStore.setFavorites(next)
                        settings = settings.copy(favoriteSongIds = next)
                    },
                    onAddToPlaylist = { addToPlaylistSong = song },
                    onChangeCover = { changeCoverSong = song },
                    onShare = { AppThemeSupport.shareSong(context, song) },
                    onGoToAlbum = {
                        val album = albums.firstOrNull { it.title == song.album }
                        if (album != null) {
                            nowPlayingOpen = false
                            detailRoute = DetailRoute.AlbumDetail(album.id)
                        }
                    },
                    onGoToArtist = {
                        val artist = artists.firstOrNull { it.name == song.artist }
                        if (artist != null) {
                            nowPlayingOpen = false
                            detailRoute = DetailRoute.ArtistDetail(artist.id)
                        }
                    },
                    onOpenAudioSettings = { audioSettingsModalOpen = true },
                    onDismiss = { actionSheetSong = null },
                )
            }

            if (audioSettingsModalOpen) {
                NowPlayingAudioSheet(
                    settings = settings,
                    tokens = tokens,
                    onSetSpeed = { sp ->
                        prefsStore.setPlaybackSpeed(sp)
                        player.setAudioSpeed(sp)
                        settings = settings.copy(playbackSpeed = sp)
                    },
                    onSetPitch = { pt ->
                        prefsStore.setPlaybackPitch(pt)
                        player.setAudioPitch(pt)
                        settings = settings.copy(playbackPitch = pt)
                    },
                    onSetEqEnabled = { en ->
                        prefsStore.setEqEnabled(en)
                        player.setEqualizer(en, settings.eqBandsDb)
                        settings = settings.copy(eqEnabled = en)
                    },
                    onSetEqBands = { bands ->
                        prefsStore.setEqBands(bands)
                        player.setEqualizer(settings.eqEnabled, bands)
                        settings = settings.copy(eqBandsDb = bands)
                    },
                    onDismiss = { audioSettingsModalOpen = false },
                )
            }

            addToPlaylistSong?.let { song ->
                AddToPlaylistModal(
                    song = song,
                    playlists = settings.playlists,
                    tokens = tokens,
                    onAddToPlaylist = { plId ->
                        val next = PlaylistOperations.addSong(settings.playlists, plId, song.id)
                        prefsStore.setPlaylists(next)
                        settings = settings.copy(playlists = next)
                    },
                    onDismiss = { addToPlaylistSong = null },
                )
            }

            changeCoverSong?.let { song ->
                ChangeCoverSheet(
                    song = song,
                    currentCoverIndex = CoverLoader.resolvedCoverIndex(song, settings.songCoverOverrides),
                    tokens = tokens,
                    onSelectCover = { covOrNull ->
                        val next = settings.songCoverOverrides.toMutableMap()
                        next[song.id] = covOrNull ?: CoverLoader.COVERLESS_OVERRIDE
                        prefsStore.setCoverOverrides(next)
                        settings = settings.copy(songCoverOverrides = next)
                    },
                    onDismiss = { changeCoverSong = null },
                )
            }

            addTracksPlaylistId?.let { plId ->
                val target = settings.playlists.firstOrNull { it.id == plId }
                if (target != null) {
                    AddTracksToPlaylistModal(
                        playlist = target,
                        allSongs = songs,
                        coverOverrides = settings.songCoverOverrides,
                        titleOverrides = settings.songTitleOverrides,
                        artistOverrides = settings.songArtistOverrides,
                        tokens = tokens,
                        onAddSong = { songId ->
                            val next = PlaylistOperations.addSong(settings.playlists, plId, songId)
                            prefsStore.setPlaylists(next)
                            settings = settings.copy(playlists = next)
                        },
                        onDismiss = { addTracksPlaylistId = null },
                    )
                }
            }

            if (showAudioRationale) {
                AudioPermissionRationaleModal(
                    tokens = tokens,
                    onContinue = {
                        showAudioRationale = false
                        prefsStore.setHasRequestedAudioPermission(true)
                        settings = settings.copy(hasRequestedAudioPermission = true)
                        audioPermissionLauncher.launch(LocalMusicRepository.requiredAudioPermission())
                    },
                    onNotNow = {
                        showAudioRationale = false
                        prefsStore.setHasRequestedAudioPermission(true)
                        settings = settings.copy(hasRequestedAudioPermission = true)
                    },
                )
            }
        }
    }
}
