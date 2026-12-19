package com.spike.glass.app

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.spike.glass.app.data.AppSettingsState
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.LocalLibrarySnapshot
import com.spike.glass.app.data.LocalMusicRepository
import com.spike.glass.app.data.LyricsCatalog
import com.spike.glass.app.data.PrefsStore
import com.spike.glass.app.data.Song
import com.spike.glass.app.data.SyntheticLibrary
import com.spike.glass.app.glass.BatterySafeLiquidGlassView
import com.spike.glass.app.glass.CAPSULE_HALO_IN_SPRING
import com.spike.glass.app.glass.CAPSULE_HALO_OUT_SPRING
import com.spike.glass.app.glass.CapsulePressHaloRenderer
import com.spike.glass.app.glass.DockScrollCompactState
import com.spike.glass.app.glass.FloatingGlassDock
import com.spike.glass.app.glass.GlassBackdropState
import com.spike.glass.app.glass.GlassDockChromeBridge
import com.spike.glass.app.glass.GlassThemeEnv
import com.spike.glass.app.glass.HaloFrameStepper
import com.spike.glass.app.glass.HaloRenderDebug
import com.spike.glass.app.glass.HardwareShaderHost
import com.spike.glass.app.glass.LocalGlassBackdrop
import com.spike.glass.app.glass.LocalGlassThemeEnv
import com.spike.glass.app.glass.MiniPlayerDisplayState
import com.spike.glass.app.glass.Qwea0GlassConfigs
import com.spike.glass.app.glass.backdropLumaEstimate
import com.spike.glass.app.glass.strictIconInk
import com.spike.glass.app.player.AudioPlaybackController
import com.spike.glass.app.player.PlaybackSessionService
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
import com.spike.glass.app.ui.NowPlayingBackdropLayer
import com.spike.glass.app.ui.NowPlayingGlassOverlay
import com.spike.glass.app.ui.NowPlayingSheet
import com.spike.glass.app.ui.NowPlayingSheetHost
import com.spike.glass.app.ui.SearchOverlayPanel
import com.spike.glass.app.ui.SongMoreActionsSheet
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.permission.AudioPermissionAction
import com.spike.glass.design.permission.AudioPermissionFlow
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.player.PlaylistOperations
import com.spike.glass.design.player.UserPlaylist
import com.spike.glass.design.tokens.AppColorPalettes
import com.spike.glass.design.tokens.AppColorTokens
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.GlassTab
import com.spike.glass.design.tokens.MotionStyleChoice
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
private class MusicPlayerAppState(
    val prefsStore: PrefsStore,
    val player: AudioPlaybackController,
    val backdropState: GlassBackdropState,
    val mainFrameVersion: MutableIntState,
    val mainSceneDrawTick: MutableIntState,
    val npBackdropState: GlassBackdropState,
    initialSettings: AppSettingsState,
    initialPermission: Boolean,
    initialSystemDark: Boolean,
    initialSystemReduceMotion: Boolean,
) {
    var settings by mutableStateOf(initialSettings)
    var systemDark by mutableStateOf(initialSystemDark)
    var systemReduceMotion by mutableStateOf(initialSystemReduceMotion)

    var hasAudioPermission by mutableStateOf(initialPermission)
    var rescanNonce by mutableIntStateOf(0)
    var localSnapshot by mutableStateOf<LocalLibrarySnapshot?>(null)
    var hasCompletedInitialLocalScan by mutableStateOf(!initialPermission)
    var showAudioRationale by mutableStateOf(!initialPermission && !initialSettings.hasDismissedAudioRationale)

    var selectedTab by mutableStateOf(GlassTab.HOME)
    var detailRoute by mutableStateOf<DetailRoute>(DetailRoute.None)
    var searchOpen by mutableStateOf(false)
    var searchOriginDetailRoute by mutableStateOf<DetailRoute?>(null)
    var detailOpenedFromSearch by mutableStateOf(false)
    var drawerSettingsOpen by mutableStateOf(false)
    var nowPlayingOpen by mutableStateOf(false)
    var nowPlayingShowLyrics by mutableStateOf(false)
    var nowPlayingSheet by mutableStateOf(NowPlayingSheet.NONE)

    var actionSheetSong by mutableStateOf<Song?>(null)
    var addToPlaylistSong by mutableStateOf<Song?>(null)
    var changeCoverSong by mutableStateOf<Song?>(null)
    var addTracksPlaylistId by mutableStateOf<String?>(null)
    var audioSettingsModalOpen by mutableStateOf(false)

    var bottomInsetDp by mutableStateOf(DesignTokens.BOTTOM_OFFSET_DP + DesignTokens.CAPSULE_HEIGHT_DP)

    val npAnimatable = Animatable(0f)
    val dockCompactState = DockScrollCompactState(initialCompact = false)

    val appearance = GlassAppearance(
        initialDark = initialSettings.darkModeOverride ?: initialSystemDark,
        heightDp = DesignTokens.CAPSULE_HEIGHT_DP.toDouble(),
    )

    val isDark: Boolean
        get() = settings.darkModeOverride ?: systemDark

    val reduceMotion: Boolean
        get() = settings.reduceMotionOverride ?: systemReduceMotion

    val tokens: AppColorTokens
        get() = AppColorPalettes.tokensFor(isDark, settings.palette)

    val hasRealLocalTracks: Boolean
        get() = hasAudioPermission && (localSnapshot?.isRealLibrary == true)

    val waitingInitialLocalScan: Boolean
        get() = hasAudioPermission && !hasCompletedInitialLocalScan

    val songs: List<Song>
        get() = when {
            hasRealLocalTracks -> localSnapshot!!.songs
            waitingInitialLocalScan -> emptyList()
            else -> SyntheticLibrary.songs
        }

    val albums
        get() = when {
            hasRealLocalTracks -> localSnapshot!!.albums
            waitingInitialLocalScan -> emptyList()
            else -> SyntheticLibrary.albums
        }

    val artists
        get() = when {
            hasRealLocalTracks -> localSnapshot!!.artists
            waitingInitialLocalScan -> emptyList()
            else -> SyntheticLibrary.artists
        }

    val isRealLibraryDisplay: Boolean
        get() = hasRealLocalTracks || waitingInitialLocalScan

    var onSystemBarsChanged: ((Boolean) -> Unit)? = null

    /**
     * Synchronously aligns appearance tokens, system bars, `backdropContentView`, and every
     * registered QWEA0 glass view in the exact frame a theme/palette/accessibility setting flips
     * (`KNOWN-BUGS.md` §19, zero 1-frame lag).
     */
    fun syncThemeAndGlassImmediate() {
        val darkNow = isDark
        val tokensNow = tokens
        appearance.setSystemDark(darkNow)
        appearance.reduceTransparency = settings.reduceTransparency
        appearance.contrast = settings.highContrast
        appearance.sample(backdropLumaEstimate(tokensNow), snapImmediately = true)
        onSystemBarsChanged?.invoke(darkNow)
        backdropState.notifySceneChanged()
        npBackdropState.notifySceneChanged()
    }
}

class MainActivity : ComponentActivity() {

    private var appState: MusicPlayerAppState? = null
    private var unregisterObserver: (() -> Unit)? = null
    private lateinit var audioPermissionLauncher: ActivityResultLauncher<String>
    private lateinit var notificationPermissionLauncher: ActivityResultLauncher<String>
    private var notificationPermissionRequested = false

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !notificationPermissionRequested &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionRequested = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == PlaybackSessionService.ACTION_OPEN_NOW_PLAYING) {
            appState?.nowPlayingOpen = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Capture failures before Activity, Compose, or shader initialization (`KNOWN-BUGS.md` §1).
        CrashCapture.install(this)
        // §24 flicker instrumentation: counters run only in debuggable builds, never in release.
        HaloRenderDebug.debuggable =
            (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        // §5 real lyrics: the app's music lyrics folders (user places .lrc files there).
        LyricsCatalog.attachRoots(
            listOfNotNull(
                java.io.File(filesDir, "lyrics"),
                getExternalFilesDir("lyrics"),
            ),
        )
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val rootFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            clipChildren = false
            clipToPadding = false
        }

        // Layer 0: Dedicated main screen backdrop view (NO overlay glass inside -> zero feedback loop).
        val mainBackdropComposeView = ComposeView(this).apply { id = View.generateViewId() }
        rootFrame.addView(
            mainBackdropComposeView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )

        // Layer 1: QWEA0 glass chrome overlay sampling mainBackdropComposeView directly.
        val mainOverlayComposeView = ComposeView(this).apply { id = View.generateViewId() }
        rootFrame.addView(
            mainOverlayComposeView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )

        // Layer 2: Dedicated Now Playing backdrop view (no overlay glass inside -> zero feedback loop).
        val npBackdropComposeView = ComposeView(this).apply {
            id = View.generateViewId()
            visibility = View.GONE
        }
        rootFrame.addView(
            npBackdropComposeView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )

        // Layer 3: Now Playing glass overlay sampling npBackdropComposeView directly.
        val npOverlayComposeView = ComposeView(this).apply {
            id = View.generateViewId()
            visibility = View.GONE
        }
        rootFrame.addView(
            npOverlayComposeView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )

        // Layer 4: Modals and sheets always render above Now Playing and the tab bar.
        val modalComposeView = ComposeView(this).apply { id = View.generateViewId() }
        rootFrame.addView(
            modalComposeView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )

        notificationPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { }

        val prefsStore = PrefsStore(this)
        val initialSettings = prefsStore.load()
        val initialPermission = LocalMusicRepository.hasAudioPermission(this)
        val systemDarkNow =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val systemReduceMotionNow = runCatching {
            Settings.Global.getFloat(
                contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)

        val player = AudioPlaybackController(
            initialSpeed = initialSettings.playbackSpeed,
            initialPitch = initialSettings.playbackPitch,
            initialEqEnabled = initialSettings.eqEnabled,
            initialEqBandsDb = initialSettings.eqBandsDb,
            context = this,
        ).apply { onPlaybackRequested = ::requestNotificationPermission }

        val mainFrameVersion = mutableIntStateOf(0)
        val mainSceneDrawTick = mutableIntStateOf(0)
        val backdropState = GlassBackdropState(
            shaderHost = HardwareShaderHost(),
            frameVersion = mainFrameVersion,
            sceneDrawTick = mainSceneDrawTick,
            hostView = mainBackdropComposeView,
        ).apply {
            backdropView = mainBackdropComposeView
        }

        // Dedicated Now Playing backdrop state backed strictly by npBackdropComposeView.
        val npBackdropState = GlassBackdropState(
            shaderHost = HardwareShaderHost(),
            frameVersion = mutableIntStateOf(0),
            sceneDrawTick = mutableIntStateOf(0),
            hostView = npBackdropComposeView,
        ).apply {
            backdropView = npBackdropComposeView
        }

        val state = MusicPlayerAppState(
            prefsStore = prefsStore,
            player = player,
            backdropState = backdropState,
            mainFrameVersion = mainFrameVersion,
            mainSceneDrawTick = mainSceneDrawTick,
            npBackdropState = npBackdropState,
            initialSettings = initialSettings,
            initialPermission = initialPermission,
            initialSystemDark = systemDarkNow,
            initialSystemReduceMotion = systemReduceMotionNow,
        ).apply {
            onSystemBarsChanged = { dark -> applySystemBarsTheme(dark) }
        }
        appState = state
        if (intent?.action == PlaybackSessionService.ACTION_OPEN_NOW_PLAYING) {
            state.nowPlayingOpen = true
        }

        audioPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            state.hasAudioPermission = granted
            prefsStore.setHasRequestedAudioPermission(true)
            state.settings = state.settings.copy(hasRequestedAudioPermission = true)
            if (granted) {
                state.hasCompletedInitialLocalScan = false
                state.rescanNonce++
            } else {
                state.hasCompletedInitialLocalScan = true
            }
        }

        val requestPermissionFromBanner: () -> Unit = {
            val perm = LocalMusicRepository.requiredAudioPermission()
            val grantedNow = LocalMusicRepository.hasAudioPermission(this)
            when (
                AudioPermissionFlow.action(
                    permissionGranted = grantedNow,
                    hasRequestedBefore = state.settings.hasRequestedAudioPermission,
                    shouldShowSystemRationale = ActivityCompat.shouldShowRequestPermissionRationale(this, perm),
                )
            ) {
                AudioPermissionAction.ALREADY_GRANTED -> {
                    state.hasAudioPermission = true
                    state.showAudioRationale = false
                    state.hasCompletedInitialLocalScan = false
                    state.rescanNonce++
                }
                AudioPermissionAction.REQUEST_SYSTEM_DIALOG -> {
                    prefsStore.setHasRequestedAudioPermission(true)
                    state.settings = state.settings.copy(hasRequestedAudioPermission = true)
                    audioPermissionLauncher.launch(perm)
                }
                AudioPermissionAction.OPEN_APP_SETTINGS -> {
                    runCatching {
                        startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", packageName, null),
                            ),
                        )
                    }
                }
            }
        }

        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        state.backdropState.updateForeground(true)
                        state.npBackdropState.updateForeground(true)
                        val grantedNow = LocalMusicRepository.hasAudioPermission(this)
                        if (grantedNow != state.hasAudioPermission) {
                            state.hasAudioPermission = grantedNow
                            if (grantedNow) {
                                state.showAudioRationale = false
                                state.hasCompletedInitialLocalScan = false
                                state.rescanNonce++
                            }
                        }
                        if (grantedNow && unregisterObserver == null) {
                            unregisterObserver = LocalMusicRepository.registerObserver(this) {
                                state.rescanNonce++
                            }
                        }
                    }
                    Lifecycle.Event.ON_STOP -> {
                        state.backdropState.updateForeground(false)
                        state.npBackdropState.updateForeground(false)
                        unregisterObserver?.invoke()
                        unregisterObserver = null
                    }
                    Lifecycle.Event.ON_DESTROY -> {
                        unregisterObserver?.invoke()
                        unregisterObserver = null
                        state.backdropState.dispose()
                        state.npBackdropState.dispose()
                        state.player.release()
                    }
                    else -> Unit
                }
            },
        )

        setContentView(rootFrame)

        mainBackdropComposeView.setContent {
            BackdropCoordinatorAndContent(
                state = state,
                onSystemBarsTheme = { dark -> applySystemBarsTheme(dark) },
                onGrantAudioPermission = requestPermissionFromBanner,
            )
        }

        mainOverlayComposeView.setContent {
            GlassChromeLayer(
                state = state,
                backdropSourceView = mainBackdropComposeView,
            )
        }

        npBackdropComposeView.setContent {
            NowPlayingBackdropHost(
                state = state,
                hostView = npBackdropComposeView,
            )
        }

        npOverlayComposeView.setContent {
            NowPlayingOverlayHost(
                state = state,
                hostView = npOverlayComposeView,
            )
        }

        modalComposeView.setContent {
            ModalOverlayLayer(
                state = state,
                onGrantAudioPermission = requestPermissionFromBanner,
            )
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val night = (newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        appState?.let {
            it.systemDark = night
            it.syncThemeAndGlassImmediate()
        }
    }

    private fun applySystemBarsTheme(dark: Boolean) {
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
    }
}

@Composable
private fun ProvideAppLocals(
    state: MusicPlayerAppState,
    backdropOverride: GlassBackdropState = state.backdropState,
    content: @Composable () -> Unit,
) {
    val isDark = state.isDark
    val reduceMotion = state.reduceMotion
    val tokens = state.tokens
    val appFontFamily = remember(state.settings.fontChoiceId) {
        AppThemeSupport.fontFamilyFor(state.settings.fontChoiceId)
    }
    val motionStyle = remember(state.settings.motionStyleId) {
        MotionStyleChoice.fromId(state.settings.motionStyleId)
    }

    val appearance = state.appearance
    appearance.setSystemDark(isDark)
    appearance.reduceTransparency = state.settings.reduceTransparency
    appearance.contrast = state.settings.highContrast
    appearance.sample(backdropLumaEstimate(tokens), snapImmediately = true)
    val appearanceSnap = appearance.snapshot()

    val themeEnv = GlassThemeEnv(
        tokens = tokens,
        appearance = appearance,
        appearanceSnapshot = appearanceSnap,
        reduceMotion = reduceMotion,
        reduceTransparency = state.settings.reduceTransparency,
        highContrast = state.settings.highContrast,
    )

    CompositionLocalProvider(
        LocalGlassBackdrop provides backdropOverride,
        LocalGlassThemeEnv provides themeEnv,
        LocalAppFontFamily provides appFontFamily,
        LocalMotionStyle provides motionStyle,
        content = content,
    )
}

@Composable
private fun BackdropCoordinatorAndContent(
    state: MusicPlayerAppState,
    onSystemBarsTheme: (Boolean) -> Unit,
    onGrantAudioPermission: () -> Unit,
) {
    val searchQueryState = rememberTextFieldState()
    val searchListState = rememberLazyListState()
    val densityPx = LocalDensity.current.density
    val systemDark = isSystemInDarkTheme()

    SideEffect {
        state.dockCompactState.bind(
            enabled = true,
            densityPx = densityPx,
            viewportProvider = { null },
        )
    }

    LaunchedEffect(systemDark) {
        if (state.systemDark != systemDark) {
            state.systemDark = systemDark
            state.syncThemeAndGlassImmediate()
        }
    }

    val isDark = state.isDark
    LaunchedEffect(isDark) {
        onSystemBarsTheme(isDark)
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(state.hasAudioPermission, state.rescanNonce) {
        if (state.hasAudioPermission) {
            val prevIsReal = state.localSnapshot?.isRealLibrary == true
            val scanned = withContext(Dispatchers.IO) {
                LocalMusicRepository.scanDeviceMusic(context)
            }
            state.localSnapshot = scanned
            state.hasCompletedInitialLocalScan = true
            if (scanned.isRealLibrary && !prevIsReal) {
                state.detailRoute = DetailRoute.None
            }
        } else {
            state.localSnapshot = null
            state.hasCompletedInitialLocalScan = true
        }
    }

    val loadedSong = state.player.currentSong
    val isPlaying = state.player.playbackState == PlaybackUiState.PLAYING

    LaunchedEffect(loadedSong) {
        if (loadedSong == null) {
            state.nowPlayingOpen = false
            state.nowPlayingSheet = NowPlayingSheet.NONE
        }
    }

    val npTarget = if (state.nowPlayingOpen && loadedSong != null) 1f else 0f
    val motionStyle = remember(state.settings.motionStyleId) {
        MotionStyleChoice.fromId(state.settings.motionStyleId)
    }
    LaunchedEffect(npTarget, state.reduceMotion, motionStyle) {
        val endMotion = state.backdropState.beginAnimationMotion()
        val endNpMotion = state.npBackdropState.beginAnimationMotion()
        try {
            if (state.reduceMotion) {
                state.npAnimatable.snapTo(npTarget)
            } else {
                val stiffness = (if (npTarget > 0.5f) 327.6f else 560f) / motionStyle.durationScale.coerceAtLeast(0.5f)
                state.npAnimatable.animateTo(
                    targetValue = npTarget,
                    animationSpec = spring(dampingRatio = 0.96f, stiffness = stiffness),
                )
            }
        } finally {
            endNpMotion()
            endMotion()
        }
    }

    val runUiClock = isPlaying && state.backdropState.isForeground
    LaunchedEffect(runUiClock) {
        if (!runUiClock) return@LaunchedEffect
        var lastNs = 0L
        while (runUiClock) {
            withFrameNanos { ns ->
                val dtMs = if (lastNs == 0L) 16L else ((ns - lastNs) / 1_000_000L).coerceIn(0L, 200L)
                lastNs = ns
                state.player.stepClock(dtMs)
            }
        }
    }

    val lastScreenPhase = remember(
        state.selectedTab,
        state.detailRoute,
        state.nowPlayingOpen,
        state.searchOpen,
        state.drawerSettingsOpen,
    ) {
        when {
            state.nowPlayingOpen -> "now_playing"
            state.drawerSettingsOpen -> "drawer_settings"
            state.searchOpen -> "search"
            state.detailRoute != DetailRoute.None -> state.detailRoute.toString()
            else -> "tab_${state.selectedTab.name.lowercase()}"
        }
    }
    LaunchedEffect(lastScreenPhase) {
        CrashCapture.recordPhase(lastScreenPhase)
    }

    val npProgress = state.npAnimatable.value

    // Trigger immediate QWEA0 glass invalidation whenever visible scene / theme / route changes.
    LaunchedEffect(
        state.selectedTab,
        state.detailRoute,
        state.searchOpen,
        state.drawerSettingsOpen,
        state.settings,
        isDark,
        loadedSong?.id,
        state.nowPlayingShowLyrics,
        npProgress < 0.99f,
    ) {
        state.backdropState.notifySceneChanged()
        state.npBackdropState.notifySceneChanged()
    }

    ProvideAppLocals(state) {
        val tokens = state.tokens
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(tokens.backgroundArgb)),
        ) {
            if (npProgress < 0.99f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = (1f - npProgress * 0.45f).coerceIn(0f, 1f) }
                        .nestedScroll(state.backdropState.scrollInvalidator)
                        .nestedScroll(state.dockCompactState.nestedScrollConnection),
                ) {
                    LibraryScreenHost(
                        selectedTab = state.selectedTab,
                        detailRoute = state.detailRoute,
                        onOpenDetail = { state.detailRoute = it },
                        onCloseDetail = { state.detailRoute = DetailRoute.None },
                        songs = state.songs,
                        albums = state.albums,
                        artists = state.artists,
                        playlists = state.settings.playlists,
                        favoriteSongIds = state.settings.favoriteSongIds,
                        coverOverrides = state.settings.songCoverOverrides,
                        loadedSongId = loadedSong?.id,
                        isPlaying = isPlaying,
                        bottomInsetDp = state.bottomInsetDp,
                        tokens = tokens,
                        onPlaySong = { song, list ->
                            val idx = list.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                            state.player.playQueue(list, idx)
                        },
                        onShuffleSongs = { list ->
                            if (list.isNotEmpty()) {
                                state.player.shuffleEnabled = true
                                state.player.playQueue(list.shuffled(), 0)
                            }
                        },
                        onToggleFavorite = { songId ->
                            val next = if (songId in state.settings.favoriteSongIds) {
                                state.settings.favoriteSongIds - songId
                            } else {
                                state.settings.favoriteSongIds + songId
                            }
                            state.prefsStore.setFavorites(next)
                            state.settings = state.settings.copy(favoriteSongIds = next)
                        },
                        onOpenSongMore = { state.actionSheetSong = it },
                        onCreatePlaylist = { name ->
                            val newPl = UserPlaylist(
                                id = "pl_${System.currentTimeMillis()}",
                                name = name,
                                songIds = emptyList(),
                            )
                            val next = listOf(newPl) + state.settings.playlists
                            state.prefsStore.setPlaylists(next)
                            state.settings = state.settings.copy(playlists = next)
                        },
                        onDeletePlaylist = { plId ->
                            val next = state.settings.playlists.filterNot { it.id == plId }
                            state.prefsStore.setPlaylists(next)
                            state.settings = state.settings.copy(playlists = next)
                        },
                        onRemoveFromPlaylist = { plId, idx ->
                            val next = PlaylistOperations.removeSongAt(state.settings.playlists, plId, idx)
                            state.prefsStore.setPlaylists(next)
                            state.settings = state.settings.copy(playlists = next)
                        },
                        onMovePlaylistSong = { plId, from, to ->
                            val next = PlaylistOperations.moveSong(state.settings.playlists, plId, from, to)
                            state.prefsStore.setPlaylists(next)
                            state.settings = state.settings.copy(playlists = next)
                        },
                        onOpenAddTrackToPlaylist = { state.addTracksPlaylistId = it },
                        isRealLibrary = state.isRealLibraryDisplay,
                        hasAudioPermission = state.hasAudioPermission,
                        onGrantAudioPermission = onGrantAudioPermission,
                        onRescanLibrary = { state.rescanNonce++ },
                        titleOverrides = state.settings.songTitleOverrides,
                        artistOverrides = state.settings.songArtistOverrides,
                    )

                    SearchOverlayPanel(
                        visible = state.searchOpen,
                        queryState = searchQueryState,
                        listState = searchListState,
                        reduceMotion = state.reduceMotion,
                        songs = state.songs,
                        albums = state.albums,
                        artists = state.artists,
                        playlists = state.settings.playlists,
                        coverOverrides = state.settings.songCoverOverrides,
                        titleOverrides = state.settings.songTitleOverrides,
                        artistOverrides = state.settings.songArtistOverrides,
                        favoriteSongIds = state.settings.favoriteSongIds,
                        loadedSongId = loadedSong?.id,
                        isPlaying = isPlaying,
                        bottomInsetDp = state.bottomInsetDp,
                        tokens = tokens,
                        onDismiss = {
                            state.searchOpen = false
                            if (!state.detailOpenedFromSearch) state.searchOriginDetailRoute = null
                        },
                        onPlaySong = { song, list ->
                            val idx = list.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                            state.player.playQueue(list, idx)
                        },
                        onOpenAlbum = {
                            state.detailOpenedFromSearch = true
                            state.detailRoute = DetailRoute.AlbumDetail(it.id)
                        },
                        onOpenArtist = {
                            state.detailOpenedFromSearch = true
                            state.detailRoute = DetailRoute.ArtistDetail(it.id)
                        },
                        onOpenPlaylist = {
                            state.detailOpenedFromSearch = true
                            state.detailRoute = DetailRoute.PlaylistDetail(it.id)
                        },
                        onToggleFavorite = { songId ->
                            val next = if (songId in state.settings.favoriteSongIds) {
                                state.settings.favoriteSongIds - songId
                            } else {
                                state.settings.favoriteSongIds + songId
                            }
                            state.prefsStore.setFavorites(next)
                            state.settings = state.settings.copy(favoriteSongIds = next)
                        },
                        onOpenSongMore = { state.actionSheetSong = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun NowPlayingBackdropHost(
    state: MusicPlayerAppState,
    hostView: ComposeView,
) {
    val loadedSong = state.player.currentSong
    val npProgress = state.npAnimatable.value
    val showNp = npProgress > 0.001f && loadedSong != null

    LaunchedEffect(showNp) {
        hostView.visibility = if (showNp) View.VISIBLE else View.GONE
    }

    LaunchedEffect(npProgress, loadedSong?.id, state.nowPlayingShowLyrics, state.isDark, state.settings) {
        if (showNp) {
            state.npBackdropState.notifySceneChanged()
        }
    }

    if (!showNp || loadedSong == null) return

    ProvideAppLocals(state, backdropOverride = state.npBackdropState) {
        NowPlayingBackdropLayer(
            song = loadedSong,
            resolvedCoverIndex = CoverLoader.resolvedCoverIndex(loadedSong, state.settings.songCoverOverrides),
            showLyrics = state.nowPlayingShowLyrics,
            player = state.player,
            settings = state.settings,
            reduceMotion = state.reduceMotion,
            tokens = state.tokens,
            transitionProgress = npProgress,
        )
    }
}

@Composable
private fun NowPlayingOverlayHost(
    state: MusicPlayerAppState,
    hostView: ComposeView,
) {
    val loadedSong = state.player.currentSong
    val npProgress = state.npAnimatable.value
    val showNp = npProgress > 0.001f && loadedSong != null

    LaunchedEffect(showNp) {
        hostView.visibility = if (showNp) View.VISIBLE else View.GONE
    }

    if (!showNp || loadedSong == null) return

    ProvideAppLocals(state, backdropOverride = state.npBackdropState) {
        NowPlayingGlassOverlay(
            song = loadedSong,
            resolvedTitle = CoverLoader.resolvedTitle(loadedSong, state.settings.songTitleOverrides),
            resolvedArtist = CoverLoader.resolvedArtist(loadedSong, state.settings.songArtistOverrides),
            isFavorite = loadedSong.id in state.settings.favoriteSongIds,
            showLyrics = state.nowPlayingShowLyrics,
            onToggleLyrics = { state.nowPlayingShowLyrics = !state.nowPlayingShowLyrics },
            onOpenSheet = { state.nowPlayingSheet = it },
            player = state.player,
            reduceMotion = state.reduceMotion,
            tokens = state.tokens,
            transitionProgress = npProgress,
            onCollapse = { state.nowPlayingOpen = false },
            onToggleFavorite = {
                val next = if (loadedSong.id in state.settings.favoriteSongIds) {
                    state.settings.favoriteSongIds - loadedSong.id
                } else {
                    state.settings.favoriteSongIds + loadedSong.id
                }
                state.prefsStore.setFavorites(next)
                state.settings = state.settings.copy(favoriteSongIds = next)
            },
        )
    }
}

private class SearchGlassTickHolder(var lastTick: Int = Int.MIN_VALUE)

/**
 * QWEA0 `CLEAR` Search button (exact §3 config matching Now Playing buttons),
 * sampling `mainBackdropComposeView` directly with zero feedback loop.
 */
@Composable
private fun Qwea0TopSearchButton(
    visible: Boolean,
    isDark: Boolean,
    reduceMotion: Boolean,
    reduceTransparency: Boolean,
    isForeground: Boolean,
    backdropSourceView: View?,
    backdropTick: Int,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibilityProgress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.86f, stiffness = 780f),
        label = "TopSearchGlassVisibility",
    )
    if (visibilityProgress <= 0.01f) return

    val pressScope = rememberCoroutineScope()
    val pxPerDp = LocalDensity.current.density
    val currentReduceMotion by rememberUpdatedState(reduceMotion)
    val currentOnClick by rememberUpdatedState(onSearchClick)

    val haloRenderer = remember { CapsulePressHaloRenderer() }
    val lightProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    var lightPos by remember { mutableStateOf(Offset.Zero) }
    var lightDrag by remember { mutableFloatStateOf(0f) }
    val tickHolder = remember { SearchGlassTickHolder() }

    val iconTint = strictIconInk(isDark)
    val pressScale = 1f + 0.045f * lightProgress.value
    val buttonSizeDp = 44.dp
    val buttonSizePx = 44f * pxPerDp
    val shadowAmbient = if (isDark) Color(0x55000000) else Color(0x18000000)
    val shadowSpot = if (isDark) Color(0x66000000) else Color(0x20000000)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 12.dp, end = 16.dp)
            .size(buttonSizeDp)
            .graphicsLayer {
                alpha = visibilityProgress
                val visScale = 0.85f + 0.15f * visibilityProgress
                val s = if (reduceMotion) 1f else visScale * pressScale
                scaleX = s
                scaleY = s
            }
            .shadow(
                elevation = if (isDark) 10.dp else 7.dp,
                shape = CircleShape,
                clip = false,
                ambientColor = shadowAmbient,
                spotColor = shadowSpot,
            )
            .semantics {
                role = Role.Button
                contentDescription = "Search"
                onClick(label = "Search") {
                    currentOnClick()
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    lightPos = downPos
                    lightDrag = 0f
                    pressScope.launch {
                        if (currentReduceMotion) lightProgress.snapTo(1f)
                        else lightProgress.animateTo(1f, CAPSULE_HALO_IN_SPRING)
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            pressScope.launch {
                                if (currentReduceMotion) lightProgress.snapTo(0f)
                                else lightProgress.animateTo(0f, CAPSULE_HALO_OUT_SPRING)
                                if (lightProgress.value <= 0.001f) lightDrag = 0f
                            }
                            val hit = change != null &&
                                change.position.x in -12f..(size.width + 12f) &&
                                change.position.y in -12f..(size.height + 12f)
                            if (hit && change.changedToUp()) {
                                currentOnClick()
                            }
                            break
                        } else {
                            lightPos = change.position
                            val drag = change.position - downPos
                            lightDrag = hypot(drag.x, drag.y)
                        }
                    }
                }
            },
    ) {
        AndroidView(
            factory = { ctx ->
                BatterySafeLiquidGlassView(ctx).apply {
                    clipChildren = false
                    clipToPadding = false
                }
            },
            update = { view ->
                val key = Qwea0GlassConfigs.configKey(
                    shortSidePx = buttonSizePx,
                    isDark = isDark,
                    reduceTransparency = reduceTransparency,
                    isForeground = isForeground,
                    isDynamic = false,
                    backdropSource = backdropSourceView,
                )
                if (view.appliedConfigKey != key) {
                    Qwea0GlassConfigs.applyClearButton(
                        view = view,
                        shortSidePx = buttonSizePx,
                        isDark = isDark,
                        reduceTransparency = reduceTransparency,
                        isForeground = isForeground,
                        isDynamic = false,
                        backdropSource = backdropSourceView,
                    )
                    view.appliedConfigKey = key
                    tickHolder.lastTick = backdropTick
                    view.invalidate()
                } else if (tickHolder.lastTick != backdropTick) {
                    tickHolder.lastTick = backdropTick
                    view.invalidate()
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val p = lightProgress.value.coerceIn(0f, 1f)
                    if (p > 0.001f) {
                        haloRenderer.draw(
                            scope = this,
                            cornerRadiusPx = size.minDimension * 0.5f,
                            position = lightPos,
                            dragDistancePx = lightDrag,
                            isDark = isDark,
                            progress = p,
                            haloOnly = false,
                            densityPx = pxPerDp,
                        )
                    }
                },
        ) {
            Canvas(modifier = Modifier.size(19.dp)) {
                val s = this.size.minDimension
                val strokeW = s * 0.115f
                val lensCenter = Offset(this.size.width * 0.43f, this.size.height * 0.43f)
                val lensRadius = s * 0.285f
                drawCircle(
                    color = iconTint,
                    radius = lensRadius,
                    center = lensCenter,
                    style = Stroke(width = strokeW),
                )
                drawLine(
                    color = iconTint,
                    start = Offset(
                        lensCenter.x + lensRadius * 0.72f,
                        lensCenter.y + lensRadius * 0.72f,
                    ),
                    end = Offset(this.size.width * 0.84f, this.size.height * 0.84f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun GlassChromeLayer(
    state: MusicPlayerAppState,
    backdropSourceView: View,
) {
    ProvideAppLocals(state) {
        val loadedSong = state.player.currentSong
        val npProgress = state.npAnimatable.value
        val backdropTick = state.mainFrameVersion.intValue + state.mainSceneDrawTick.intValue

        SideEffect {
            GlassDockChromeBridge.onMenuClick = {
                state.drawerSettingsOpen = !state.drawerSettingsOpen
            }
        }

        val miniCoverSource = remember(loadedSong?.id, state.settings.songCoverOverrides) {
            loadedSong?.let { CoverLoader.resolvedCoverSource(it, state.settings.songCoverOverrides) }
                ?: CoverLoader.CoverSource()
        }
        val miniCoverBitmap = CoverLoader.rememberCoverBitmap(miniCoverSource, 160)
        val miniCoverlessActive = loadedSong != null &&
            miniCoverBitmap == null &&
            npProgress < 0.05f &&
            state.backdropState.isForeground

        HaloFrameStepper(
            active = miniCoverlessActive,
            player = state.player,
            reduceMotion = state.reduceMotion,
        )

        Box(modifier = Modifier.fillMaxSize()) {
            if (npProgress < 0.99f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = (1f - npProgress * 0.65f).coerceIn(0f, 1f) },
                ) {
                    Qwea0TopSearchButton(
                        visible = !state.searchOpen,
                        isDark = state.isDark,
                        reduceMotion = state.reduceMotion,
                        reduceTransparency = state.settings.reduceTransparency,
                        isForeground = state.backdropState.isForeground,
                        backdropSourceView = backdropSourceView,
                        backdropTick = backdropTick,
                        onSearchClick = {
                            state.searchOriginDetailRoute = state.detailRoute
                            state.detailOpenedFromSearch = false
                            state.searchOpen = true
                            state.drawerSettingsOpen = false
                        },
                        modifier = Modifier.align(Alignment.TopEnd),
                    )

                    FloatingGlassDock(
                        selectedTab = state.selectedTab,
                        onTabSelected = { tab ->
                            state.selectedTab = tab
                            state.detailRoute = DetailRoute.None
                            state.detailOpenedFromSearch = false
                            state.searchOriginDetailRoute = null
                            state.drawerSettingsOpen = false
                            state.searchOpen = false
                            state.dockCompactState.onTabSwitched()
                        },
                        showTabLabels = state.settings.showTabLabels,
                        miniPlayer = MiniPlayerDisplayState(
                            song = loadedSong,
                            playbackState = state.player.playbackState,
                            resolvedCoverIndex = loadedSong?.let {
                                CoverLoader.resolvedCoverIndex(it, state.settings.songCoverOverrides)
                            },
                            coverSource = miniCoverSource,
                            resolvedTitle = loadedSong?.let {
                                CoverLoader.resolvedTitle(it, state.settings.songTitleOverrides)
                            }.orEmpty(),
                            resolvedArtist = loadedSong?.let {
                                CoverLoader.resolvedArtist(it, state.settings.songArtistOverrides)
                            }.orEmpty(),
                            haloPhase = state.player.haloPhase,
                            haloBrightness = state.player.bassBrightnessMultiplier,
                            haloBassLift = state.player.bassEnergyNormalized,
                        ),
                        progressProvider = {
                            val d = state.player.durationMs
                            if (d > 0L) (state.player.positionMs.toFloat() / d.toFloat()).coerceIn(0f, 1f) else 0f
                        },
                        onTogglePlayPause = { state.player.togglePlayPause(state.songs) },
                        onNextTrack = { state.player.skipNext() },
                        onOpenNowPlaying = {
                            if (loadedSong != null) state.nowPlayingOpen = true
                        },
                        onBottomInsetDpChanged = { state.bottomInsetDp = it },
                        onMenuClick = {
                            state.drawerSettingsOpen = !state.drawerSettingsOpen
                        },
                        compactState = state.dockCompactState,
                        backdropSourceView = backdropSourceView,
                        backdropTick = backdropTick,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModalOverlayLayer(
    state: MusicPlayerAppState,
    onGrantAudioPermission: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current

    BackHandler(
        enabled = state.showAudioRationale || state.audioSettingsModalOpen ||
            state.nowPlayingSheet != NowPlayingSheet.NONE || state.actionSheetSong != null ||
            state.addToPlaylistSong != null || state.changeCoverSong != null ||
            state.addTracksPlaylistId != null || state.drawerSettingsOpen ||
            state.searchOpen || state.nowPlayingOpen || state.detailRoute != DetailRoute.None,
    ) {
        when {
            state.showAudioRationale -> {
                state.showAudioRationale = false
                state.prefsStore.setHasDismissedAudioRationale(true)
                state.settings = state.settings.copy(hasDismissedAudioRationale = true)
            }
            state.audioSettingsModalOpen -> state.audioSettingsModalOpen = false
            state.nowPlayingSheet != NowPlayingSheet.NONE -> state.nowPlayingSheet = NowPlayingSheet.NONE
            state.changeCoverSong != null -> state.changeCoverSong = null
            state.addToPlaylistSong != null -> state.addToPlaylistSong = null
            state.addTracksPlaylistId != null -> state.addTracksPlaylistId = null
            state.actionSheetSong != null -> state.actionSheetSong = null
            state.drawerSettingsOpen -> state.drawerSettingsOpen = false
            state.nowPlayingOpen -> state.nowPlayingOpen = false
            state.searchOpen -> {
                state.searchOpen = false
                state.searchOriginDetailRoute = null
            }
            state.detailRoute != DetailRoute.None && state.detailOpenedFromSearch -> {
                state.detailRoute = state.searchOriginDetailRoute ?: DetailRoute.None
                state.detailOpenedFromSearch = false
                state.searchOpen = true
            }
            state.detailRoute != DetailRoute.None -> state.detailRoute = DetailRoute.None
        }
    }

    val anyModalOpen = state.drawerSettingsOpen || state.nowPlayingSheet != NowPlayingSheet.NONE ||
        state.actionSheetSong != null || state.audioSettingsModalOpen ||
        state.addToPlaylistSong != null || state.changeCoverSong != null ||
        state.addTracksPlaylistId != null || state.showAudioRationale
    if (!anyModalOpen) return

    val activeBackdrop = if (state.npAnimatable.value > 0.001f && state.player.currentSong != null) {
        state.npBackdropState
    } else {
        state.backdropState
    }

    ProvideAppLocals(state, backdropOverride = activeBackdrop) {
        val tokens = state.tokens
        val loadedSong = state.player.currentSong

        Box(modifier = Modifier.fillMaxSize()) {
            if (state.drawerSettingsOpen) {
                DrawerAndSettingsPanel(
                    settings = state.settings,
                    effectiveDark = state.isDark,
                    effectiveReduceMotion = state.reduceMotion,
                    tokens = tokens,
                    onSelectTab = { tab ->
                        state.selectedTab = tab
                        state.detailRoute = DetailRoute.None
                    },
                    onToggleTabLabels = { v ->
                        state.prefsStore.setShowTabLabels(v)
                        state.settings = state.settings.copy(showTabLabels = v)
                        state.syncThemeAndGlassImmediate()
                    },
                    onSetDarkOverride = { v ->
                        state.prefsStore.setDarkModeOverride(v)
                        state.settings = state.settings.copy(darkModeOverride = v)
                        state.syncThemeAndGlassImmediate()
                    },
                    onSetPalette = { pal ->
                        state.prefsStore.setPalette(pal)
                        state.settings = state.settings.copy(palette = pal)
                        state.syncThemeAndGlassImmediate()
                    },
                    onSetFontChoice = { f ->
                        state.prefsStore.setFontChoice(f)
                        state.settings = state.settings.copy(fontChoiceId = f)
                        state.syncThemeAndGlassImmediate()
                    },
                    onSetMotionStyle = { m ->
                        state.prefsStore.setMotionStyle(m)
                        state.settings = state.settings.copy(motionStyleId = m)
                    },
                    onSetPitch = { pt ->
                        state.prefsStore.setPlaybackPitch(pt)
                        state.player.setAudioPitch(pt)
                        state.settings = state.settings.copy(playbackPitch = pt)
                    },
                    onSetEqEnabled = { en ->
                        state.prefsStore.setEqEnabled(en)
                        state.player.setEqualizer(en, state.settings.eqBandsDb)
                        state.settings = state.settings.copy(eqEnabled = en)
                    },
                    onSetEqBands = { bands ->
                        state.prefsStore.setEqBands(bands)
                        state.player.setEqualizer(state.settings.eqEnabled, bands)
                        state.settings = state.settings.copy(eqBandsDb = bands)
                    },
                    onSetReduceTransparency = { v ->
                        state.prefsStore.setReduceTransparency(v)
                        state.settings = state.settings.copy(reduceTransparency = v)
                        state.syncThemeAndGlassImmediate()
                    },
                    onSetReduceMotion = { v ->
                        state.prefsStore.setReduceMotionOverride(v)
                        state.settings = state.settings.copy(reduceMotionOverride = v)
                        state.syncThemeAndGlassImmediate()
                    },
                    onSetHighContrast = { v ->
                        state.prefsStore.setHighContrast(v)
                        state.settings = state.settings.copy(highContrast = v)
                        state.syncThemeAndGlassImmediate()
                    },
                    onOpenNowPlaying = {
                        if (loadedSong != null) state.nowPlayingOpen = true
                    },
                    hasActiveTrack = loadedSong != null,
                    onDismiss = { state.drawerSettingsOpen = false },
                )
            }

            if (state.nowPlayingSheet != NowPlayingSheet.NONE) {
                NowPlayingSheetHost(
                    activeSheet = state.nowPlayingSheet,
                    currentSong = loadedSong,
                    player = state.player,
                    settings = state.settings,
                    tokens = tokens,
                    onSetSpeed = { sp ->
                        state.prefsStore.setPlaybackSpeed(sp)
                        state.player.setAudioSpeed(sp)
                        state.settings = state.settings.copy(playbackSpeed = sp)
                    },
                    onSetPitch = { pt ->
                        state.prefsStore.setPlaybackPitch(pt)
                        state.player.setAudioPitch(pt)
                        state.settings = state.settings.copy(playbackPitch = pt)
                    },
                    onSetEqEnabled = { en ->
                        state.prefsStore.setEqEnabled(en)
                        state.player.setEqualizer(en, state.settings.eqBandsDb)
                        state.settings = state.settings.copy(eqEnabled = en)
                    },
                    onSetEqBands = { bands ->
                        state.prefsStore.setEqBands(bands)
                        state.player.setEqualizer(state.settings.eqEnabled, bands)
                        state.settings = state.settings.copy(eqBandsDb = bands)
                    },
                    onSetLyricsFontScale = { sc ->
                        state.prefsStore.setLyricsFontScale(sc)
                        state.settings = state.settings.copy(lyricsFontScale = sc)
                    },
                    onSetLyricsAnimStyle = { st ->
                        state.prefsStore.setLyricsAnimStyle(st)
                        state.settings = state.settings.copy(lyricsAnimStyleId = st)
                    },
                    onSaveSongTags = { songId, title, artist ->
                        val nextTitles = state.settings.songTitleOverrides.toMutableMap()
                        val cleanTitle = title.trim()
                        if (cleanTitle.isNotEmpty()) {
                            nextTitles[songId] = cleanTitle
                        } else {
                            nextTitles.remove(songId)
                        }
                        val nextArtists = state.settings.songArtistOverrides.toMutableMap()
                        val cleanArtist = artist.trim()
                        if (cleanArtist.isNotEmpty()) {
                            nextArtists[songId] = cleanArtist
                        } else {
                            nextArtists.remove(songId)
                        }
                        state.prefsStore.setTitleOverrides(nextTitles)
                        state.prefsStore.setArtistOverrides(nextArtists)
                        state.settings = state.settings.copy(
                            songTitleOverrides = nextTitles,
                            songArtistOverrides = nextArtists,
                        )
                    },
                    onResetSongTags = { songId ->
                        val nextTitles = state.settings.songTitleOverrides - songId
                        val nextArtists = state.settings.songArtistOverrides - songId
                        state.prefsStore.setTitleOverrides(nextTitles)
                        state.prefsStore.setArtistOverrides(nextArtists)
                        state.settings = state.settings.copy(
                            songTitleOverrides = nextTitles,
                            songArtistOverrides = nextArtists,
                        )
                    },
                    onOpenChangeCover = { song -> state.changeCoverSong = song },
                    onSwitchSheet = { nextSheet -> state.nowPlayingSheet = nextSheet },
                    onDismiss = { state.nowPlayingSheet = NowPlayingSheet.NONE },
                )
            }

            state.actionSheetSong?.let { song ->
                SongMoreActionsSheet(
                    song = song,
                    isFavorite = song.id in state.settings.favoriteSongIds,
                    tokens = tokens,
                    onPlayNow = { state.player.playSong(song, state.songs) },
                    onPlayNext = { state.player.playNext(song) },
                    onAddToQueue = { state.player.addToQueue(song) },
                    onToggleFavorite = {
                        val next = if (song.id in state.settings.favoriteSongIds) {
                            state.settings.favoriteSongIds - song.id
                        } else {
                            state.settings.favoriteSongIds + song.id
                        }
                        state.prefsStore.setFavorites(next)
                        state.settings = state.settings.copy(favoriteSongIds = next)
                    },
                    onAddToPlaylist = { state.addToPlaylistSong = song },
                    onChangeCover = { state.changeCoverSong = song },
                    onShare = { AppThemeSupport.shareSong(context, song) },
                    onGoToAlbum = {
                        val album = state.albums.firstOrNull { it.title == song.album }
                        if (album != null) {
                            state.nowPlayingOpen = false
                            state.detailRoute = DetailRoute.AlbumDetail(album.id)
                        }
                    },
                    onGoToArtist = {
                        val artist = state.artists.firstOrNull { it.name == song.artist }
                        if (artist != null) {
                            state.nowPlayingOpen = false
                            state.detailRoute = DetailRoute.ArtistDetail(artist.id)
                        }
                    },
                    onOpenAudioSettings = { state.audioSettingsModalOpen = true },
                    onDismiss = { state.actionSheetSong = null },
                )
            }

            if (state.audioSettingsModalOpen) {
                NowPlayingAudioSheet(
                    settings = state.settings,
                    tokens = tokens,
                    onSetPitch = { pt ->
                        state.prefsStore.setPlaybackPitch(pt)
                        state.player.setAudioPitch(pt)
                        state.settings = state.settings.copy(playbackPitch = pt)
                    },
                    onSetEqEnabled = { en ->
                        state.prefsStore.setEqEnabled(en)
                        state.player.setEqualizer(en, state.settings.eqBandsDb)
                        state.settings = state.settings.copy(eqEnabled = en)
                    },
                    onSetEqBands = { bands ->
                        state.prefsStore.setEqBands(bands)
                        state.player.setEqualizer(state.settings.eqEnabled, bands)
                        state.settings = state.settings.copy(eqBandsDb = bands)
                    },
                    onDismiss = { state.audioSettingsModalOpen = false },
                )
            }

            state.addToPlaylistSong?.let { song ->
                AddToPlaylistModal(
                    song = song,
                    playlists = state.settings.playlists,
                    tokens = tokens,
                    onAddToPlaylist = { plId ->
                        val next = PlaylistOperations.addSong(state.settings.playlists, plId, song.id)
                        state.prefsStore.setPlaylists(next)
                        state.settings = state.settings.copy(playlists = next)
                    },
                    onDismiss = { state.addToPlaylistSong = null },
                )
            }

            state.changeCoverSong?.let { song ->
                ChangeCoverSheet(
                    song = song,
                    currentCoverIndex = CoverLoader.resolvedCoverIndex(song, state.settings.songCoverOverrides),
                    tokens = tokens,
                    onSelectCover = { covOrNull ->
                        val next = state.settings.songCoverOverrides.toMutableMap()
                        next[song.id] = covOrNull ?: CoverLoader.COVERLESS_OVERRIDE
                        state.prefsStore.setCoverOverrides(next)
                        state.settings = state.settings.copy(songCoverOverrides = next)
                    },
                    onDismiss = { state.changeCoverSong = null },
                )
            }

            state.addTracksPlaylistId?.let { plId ->
                val target = state.settings.playlists.firstOrNull { it.id == plId }
                if (target != null) {
                    AddTracksToPlaylistModal(
                        playlist = target,
                        allSongs = state.songs,
                        coverOverrides = state.settings.songCoverOverrides,
                        titleOverrides = state.settings.songTitleOverrides,
                        artistOverrides = state.settings.songArtistOverrides,
                        tokens = tokens,
                        onAddSong = { songId ->
                            val next = PlaylistOperations.addSong(state.settings.playlists, plId, songId)
                            state.prefsStore.setPlaylists(next)
                            state.settings = state.settings.copy(playlists = next)
                        },
                        onDismiss = { state.addTracksPlaylistId = null },
                    )
                }
            }

            if (state.showAudioRationale) {
                AudioPermissionRationaleModal(
                    tokens = tokens,
                    onContinue = {
                        state.showAudioRationale = false
                        state.prefsStore.setHasDismissedAudioRationale(true)
                        state.settings = state.settings.copy(hasDismissedAudioRationale = true)
                        onGrantAudioPermission()
                    },
                    onNotNow = {
                        state.showAudioRationale = false
                        state.prefsStore.setHasDismissedAudioRationale(true)
                        state.settings = state.settings.copy(hasDismissedAudioRationale = true)
                    },
                )
            }
        }
    }
}
