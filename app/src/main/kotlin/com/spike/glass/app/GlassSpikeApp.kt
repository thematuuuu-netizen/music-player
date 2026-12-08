package com.spike.glass.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.spike.glass.app.data.rememberCoverPool
import com.spike.glass.app.player.MockPlayhead
import com.spike.glass.app.player.PlaybackState
import com.spike.glass.app.settings.SettingsRepository
import com.spike.glass.app.settings.SpikeSettings
import com.spike.glass.app.theme.AppTheme
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook
import com.spike.glass.app.ui.AboutScreen
import com.spike.glass.app.ui.AlbumsScreen
import com.spike.glass.app.ui.AppTab
import com.spike.glass.app.ui.ArtistsScreen
import com.spike.glass.app.ui.FavoritesScreen
import com.spike.glass.app.ui.HomeScreen
import com.spike.glass.app.ui.MusicDrawer
import com.spike.glass.app.ui.PlaylistsScreen
import com.spike.glass.app.ui.QueueScreen
import com.spike.glass.app.ui.SettingsScreen
import com.spike.glass.app.ui.SongsScreen
import com.spike.glass.app.ui.TransientMessage
import com.spike.glass.app.ui.plainClickable
import com.spike.glass.app.ui.dock.DockMetrics
import com.spike.glass.app.ui.dock.GlassDock
import com.spike.glass.app.ui.nowplaying.NowPlayingHost
import com.spike.glass.app.ui.nowplaying.NowPlayingScreen
import com.spike.glass.app.ui.nowplaying.SheetScaffold
import com.spike.glass.app.ui.rememberSettingsScroll
import com.spike.glass.app.ui.rememberTransient
import com.spike.glass.design.glass.rememberGlassBackend
import com.spike.glass.design.quality.rememberGlassRuntime
import kotlinx.coroutines.launch

@Composable
fun GlassSpikeApp(repository: SettingsRepository, launch: SpikeLaunchConfig) {
    AppTheme {
        val look = LocalLook.current
        // One-time default migrations run before the first read, so an
        // existing install gets the intended tab-label state exactly once.
        androidx.compose.runtime.LaunchedEffect(repository) { repository.migrate() }
        val flow = remember(repository) { repository.settings }
        val loaded by flow.collectAsState(initial = null)
        val settings = loaded
        if (settings == null) {
            Box(Modifier.fillMaxSize().background(look.background))
        } else {
            AppContent(repository, settings, launch)
        }
    }
}

/** Page state: Home when no tab is selected; Settings opened from the drawer. */
private enum class Page { Home, Settings, Queue, About }

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
private fun AppContent(repository: SettingsRepository, settings: SpikeSettings, launch: SpikeLaunchConfig) {
    val look = LocalLook.current
    val scope = rememberCoroutineScope()

    val variant = launch.variant ?: settings.variant
    val backend = rememberGlassBackend(variant)
    val runtime = rememberGlassRuntime(setting = settings.quality, forcedTier = launch.forcedTier)
    val glassSource = remember(backend) { backend.glassSource() }
    // The ONE shared capture: the page container records into it, the two
    // capsules sample it. Nothing else captures anything.
    val sharedCapture = remember { com.spike.glass.design.glass.SharedCapture() }
    val pageCapture = com.spike.glass.app.ui.glass.rememberPageCapture(sharedCapture)

    var page by rememberSaveable { mutableStateOf(Page.Home) }
    var tab by rememberSaveable { mutableStateOf(launch.startTab) }
    var drawerOpen by rememberSaveable { mutableStateOf(false) }
    var nowPlayingOpen by rememberSaveable { mutableStateOf(false) }
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    var lyricsOpen by rememberSaveable { mutableStateOf(false) }
    // The pushed collection page (album/artist/playlist). Held as plain data
    // so the back handler is a single write of null.
    var detail by remember { mutableStateOf<com.spike.glass.app.ui.DetailTarget?>(null) }
    // Global search replaces the page body; its text lives here so it survives
    // tab switches and is cleared when the surface closes.
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val message = rememberTransient()

    val songsState = rememberLazyListState()
    val artistsState = rememberLazyGridState()
    val homeState = rememberLazyListState()
    val albumsState = rememberLazyListState()
    val playlistsState = rememberLazyListState()
    val favoritesState = rememberLazyListState()
    val searchState = rememberLazyListState()
    val queueState = rememberLazyListState()
    val settingsScroll = rememberSettingsScroll()
    val covers = rememberCoverPool()
    val playback = remember { PlaybackState() }
    val paletteCache = remember { com.spike.glass.app.ambient.CoverPaletteCache() }
    val song = playback.song
    val ambient = com.spike.glass.app.ambient.rememberAmbientPalette(
        cache = paletteCache,
        image = song.coverIndex?.let { covers.cover(it) },
        cacheKey = song.coverIndex ?: NO_COVER_KEY,
        seed = song.id,
    )
    MockPlayhead(playback)

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pagePadding = PaddingValues(
        top = top + AppTokens.space8,
        bottom = DockMetrics.ContentHeight + bottom + AppTokens.space8,
    )

    val openMenu = { drawerOpen = true }
    val openSettings = {
        page = Page.Settings
        drawerOpen = false
    }
    val openQueue = {
        page = Page.Queue
        drawerOpen = false
    }
    val openAbout = {
        page = Page.About
        drawerOpen = false
    }
    val notify: (String) -> Unit = { message.value = it }
    val previousTrack = { playback.previous(); Unit }

    Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        // One glass source: the page container. Its background comes after the
        // source so it is inside the capture; the dock is outside it and reads
        // the same capture (never a second one).
        Box(
            Modifier
                .fillMaxSize()
                .then(pageCapture.modifier())
                .then(glassSource)
                .background(look.background),
        ) {
            when {
                page == Page.Queue -> QueueScreen(
                    playback = playback,
                    state = queueState,
                    covers = covers,
                    contentPadding = pagePadding,
                    onClose = { page = Page.Home },
                )
                page == Page.About -> AboutScreen(
                    contentPadding = pagePadding,
                    onBack = { page = Page.Home },
                )
                page == Page.Settings -> SettingsScreen(
                    settings = settings,
                    activeVariant = variant,
                    variantLockedByIntent = launch.variant != null,
                    scroll = settingsScroll,
                    contentPadding = pagePadding,
                    onQuality = { scope.launch { repository.setQuality(it) } },
                    onShowTabLabels = { scope.launch { repository.setShowTabLabels(it) } },
                    onVariant = { scope.launch { repository.setVariant(it) } },
                    onAmbientGradient = { scope.launch { repository.setAmbientGradient(it) } },
                    variantSwitchNeedsRestart = true,
                )
                tab == null -> HomeScreen(
                    state = homeState,
                    covers = covers,
                    contentPadding = pagePadding,
                    onSongClick = { playback.select(it.id) },
                    onAlbumClick = { album ->
                        detail = com.spike.glass.app.ui.DetailTarget.fromAlbum(album)
                    },
                    onMenu = openMenu,
                    onSearch = { searchOpen = true },
                )
                else -> when (tab) {
                    AppTab.Artists -> ArtistsScreen(
                        state = artistsState,
                        covers = covers,
                        contentPadding = pagePadding,
                        onArtistClick = { artist ->
                            detail = com.spike.glass.app.ui.DetailTarget.artist(artist.name, artist.coverIndex)
                        },
                    )
                    AppTab.Albums -> AlbumsScreen(
                        albumsState,
                        covers,
                        pagePadding,
                        onAlbumClick = { row ->
                            detail = com.spike.glass.app.ui.DetailTarget.album(row.title, row.subtitle, row.coverIndex)
                        },
                    )
                    AppTab.Songs -> SongsScreen(
                        state = songsState,
                        query = "",
                        onSearchOpen = { searchOpen = true },
                        onQueryChange = {},
                        covers = covers,
                        contentPadding = pagePadding,
                        onSongClick = { playback.select(it.id) },
                        showCollapsingTitle = true,
                    )
                    AppTab.Playlists -> PlaylistsScreen(
                        playlistsState,
                        covers,
                        pagePadding,
                        onPlaylistClick = { row ->
                            detail = com.spike.glass.app.ui.DetailTarget.playlist(row.title, row.subtitle, row.coverIndex)
                        },
                    )
                    AppTab.Favorites -> FavoritesScreen(
                        state = favoritesState,
                        covers = covers,
                        contentPadding = pagePadding,
                        likedIds = playback.likedIds.toList(),
                    )
                    null -> Unit
                }
            }
        }

        if (searchOpen) {
            com.spike.glass.app.ui.SearchScreen(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onClose = { searchOpen = false },
                state = searchState,
                covers = covers,
                contentPadding = pagePadding,
                onSongClick = {
                    playback.select(it.id)
                    searchOpen = false
                },
                onArtistClick = { name, cover ->
                    searchOpen = false
                    detail = com.spike.glass.app.ui.DetailTarget.artist(name, cover)
                },
                onAlbumClick = { title, subtitle, cover ->
                    searchOpen = false
                    detail = com.spike.glass.app.ui.DetailTarget.album(title, subtitle, cover)
                },
                modifier = Modifier.background(look.background),
            )
        }

        com.spike.glass.app.ui.DetailHost(target = detail) { target ->
            com.spike.glass.app.ui.DetailScreen(
                target = target,
                covers = covers,
                contentPadding = pagePadding,
                onBack = { detail = null },
                onSongClick = { playback.select(it.id) },
                onPlayAll = {
                    target.songs.firstOrNull()?.let { playback.select(it.id) }
                    playback.togglePlay()
                },
                modifier = Modifier.background(look.background),
                ambient = ambient,
            )
        }

        DrawerOverlay(
            open = drawerOpen,
            onClose = { drawerOpen = false },
            onHome = {
                tab = null
                page = Page.Home
                drawerOpen = false
            },
            onSettings = openSettings,
            onQueue = openQueue,
            onAbout = openAbout,
        )

        // Dock fades out under the Now Playing sheet; it is not removed, so
        // its capture and selection state survive the round trip.
        val dockAlpha by animateFloatAsState(
            targetValue = if (nowPlayingOpen) 0f else 1f,
            animationSpec = spring(dampingRatio = 1f, stiffness = 600f),
            label = "dockVisibility",
        )
        GlassDock(
            backend = backend,
            runtime = runtime,
            covers = covers,
            playback = playback,
            selected = tab,
            showLabels = settings.showTabLabels,
            onSelect = {
                tab = it
                page = Page.Home
            },
            onExpand = { nowPlayingOpen = true },
            ambient = ambient,
            ambientEnabled = settings.ambientGradient,
            sharedCapture = { sharedCapture.bitmap },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer { alpha = dockAlpha },
        )

        NowPlayingHost(visible = nowPlayingOpen, onDismiss = { nowPlayingOpen = false }) {
            NowPlayingScreen(
                playback = playback,
                covers = covers,
                onClose = { nowPlayingOpen = false },
                onShowQueue = { queueOpen = true },
                onShowLyrics = { lyricsOpen = true },
                onMessage = notify,
                ambient = ambient,
                ambientEnabled = settings.ambientGradient,
            )
        }

        QueueSheet(open = queueOpen, onClose = { queueOpen = false }, playback = playback)

        // Lyrics take over the screen with the gradient behind them; the
        // gradient's clock only runs while this is visible.
        if (lyricsOpen) {
            com.spike.glass.app.ui.nowplaying.LyricsView(
                playback = playback,
                ambient = ambient,
                ambientEnabled = settings.ambientGradient,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(top = AppTokens.space40, start = AppTokens.space16),
            ) {
                com.spike.glass.app.ui.nowplaying.LyricsCloseButton { lyricsOpen = false }
            }
        }

        TransientMessage(
            message = message.value,
            onDismiss = { message.value = null },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = DockMetrics.ContentHeight + bottom + AppTokens.space16),
        )
    }

    // The message clears itself after a beat (single place, one ticker only
    // while a message is visible).
    com.spike.glass.app.ui.AutoClearMessage(message)
}

/** Plain list of the surrounding tracks; tapping one selects it. */
@Composable
private fun QueueSheet(
    open: Boolean,
    onClose: () -> Unit,
    playback: PlaybackState,
) {
    SheetScaffold(visible = open, title = "Playing next", onDismiss = onClose) {
        val look = LocalLook.current
        val songs = com.spike.glass.app.data.SyntheticLibrary.songs
        val start = (playback.index + 1) % songs.size
        repeat(QUEUE_PREVIEW) { offset ->
            val song = songs[(start + offset) % songs.size]
            androidx.compose.foundation.layout.Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = AppTokens.space8)
                    .plainClickable(label = song.title) { playback.select((start + offset) % songs.size) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.foundation.text.BasicText(
                    "${offset + 1}",
                    style = look.micro,
                    modifier = Modifier.width(AppTokens.space24),
                )
                androidx.compose.foundation.text.BasicText(song.title, style = look.rowTitle)
            }
        }
    }
}


/**
 * The hamburger drawer: a plain surface (never glass) sliding in from the
 * left. It is translated in the draw phase, so opening or closing it
 * recomposes only the overlay container, never the pages beneath.
 */
@Composable
private fun DrawerOverlay(
    open: Boolean,
    onClose: () -> Unit,
    onHome: () -> Unit,
    onSettings: () -> Unit,
    onQueue: () -> Unit,
    onAbout: () -> Unit,
) {
    val look = LocalLook.current
    val progress by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 380f),
        label = "drawer",
    )
    if (!open && progress <= 0.001f) return
    Box(Modifier.fillMaxSize()) {
        // Scrim: closes the drawer on tap. Plain colour, no blur pass.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress * 0.35f }
                .background(look.primary)
                .pointerInput(Unit) { detectTapGestures(onTap = { onClose() }) },
        )
        Box(
            Modifier
                .fillMaxHeight()
                .width(DRAWER_WIDTH)
                .graphicsLayer { translationX = (progress - 1f) * size.width }
                .background(look.background)
                .pointerInput(Unit) {},
        ) {
            MusicDrawer(
            onHome = onHome,
            onSettings = onSettings,
            onQueue = onQueue,
            onAbout = onAbout,
        )
        }
    }
}

private val DRAWER_WIDTH = 300.dp

private const val QUEUE_PREVIEW = 10


/** Cache slot for songs without artwork; their palette is seed-derived. */
private const val NO_COVER_KEY = -1
