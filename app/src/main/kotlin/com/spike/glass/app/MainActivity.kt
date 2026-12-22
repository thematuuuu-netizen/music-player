package com.spike.glass.app

import android.Manifest
import android.content.Intent
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.graphics.Outline
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import androidx.tracing.trace
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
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
import com.spike.glass.app.glass.DockScrollCompactState
import com.spike.glass.app.glass.FloatingGlassDock
import com.spike.glass.app.glass.GlassBackdropState
import com.spike.glass.app.glass.LensScope
import com.spike.glass.app.glass.GlassThemeEnv
import com.spike.glass.app.glass.HaloFrameStepper
import com.spike.glass.app.glass.HaloRenderDebug
import com.spike.glass.app.glass.HardwareShaderHost
import com.spike.glass.app.glass.LocalGlassBackdrop
import com.spike.glass.app.glass.LocalGlassThemeEnv
import com.spike.glass.app.glass.MiniPlayerDisplayState
import com.spike.glass.app.glass.backdropLumaEstimate
import com.spike.glass.app.perf.AmbientClock
import com.spike.glass.app.perf.AmbientClockRunner
import com.spike.glass.app.perf.FrameMetricsLogging
import com.spike.glass.app.perf.rememberAmbientConsumer
import com.spike.glass.app.player.AudioPlaybackController
import com.spike.glass.app.player.PlaybackSessionService
import com.spike.glass.app.ui.AddToPlaylistModal
import com.spike.glass.app.ui.AddTracksToPlaylistModal
import com.spike.glass.app.ui.AppThemeSupport
import com.spike.glass.app.ui.AudioPermissionRationaleModal
import com.spike.glass.app.ui.ChangeCoverSheet
import com.spike.glass.app.ui.DetailRoute
import com.spike.glass.app.ui.DrawerAndSettingsPanel
import com.spike.glass.app.ui.GradientTuningController
import com.spike.glass.app.ui.LibraryScreenHost
import com.spike.glass.app.ui.LocalAppFontFamily
import com.spike.glass.app.ui.LocalGradientTuningController
import com.spike.glass.app.ui.LocalMotionStyle
import com.spike.glass.app.ui.NowPlayingAudioSheet
import com.spike.glass.app.ui.NowPlayingBackdropLayer
import com.spike.glass.app.ui.NowPlayingGlassOverlay
import com.spike.glass.app.ui.NowPlayingSheet
import com.spike.glass.app.ui.NowPlayingSheetHost
import com.spike.glass.app.ui.SearchOverlayPanel
import com.spike.glass.app.ui.SongMoreActionsSheet
import com.spike.glass.app.ui.TopRightPersistentChrome
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.permission.AudioPermissionAction
import com.spike.glass.design.permission.AudioPermissionFlow
import com.spike.glass.design.player.PlaylistOperations
import com.spike.glass.design.player.UserPlaylist
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.AppColorPalettes
import com.spike.glass.design.tokens.AppColorTokens
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.GlassTab
import com.spike.glass.design.tokens.MotionStyleChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext

@Stable
/**
 * Phase 9-fix(scroll): FrameLayout wrapper around the NP backdrop leaf returning ONE
 * stable DETACHED (floating) ViewTreeObserver. QWEA0 v2.0.11 registers its unconditional
 * OnScrollChangedListener { invalidate() } on `backdropSource.viewTreeObserver`
 * (LiquidGlassView.kt:798,822-824) — with this wrapper that registration lands on an
 * observer the window traversal never dispatches to, so library scroll can no longer
 * invalidate/redraw parked NP lenses (trace-proven per-frame draws, 2026-12-22). The
 * observer is obtained from a never-attached dummy View (platform floating observer),
 * created once and returned identically on every call. Geometry is unchanged: the
 * wrapper is MATCH_PARENT at the sheet origin, so its window location equals the
 * leaf's and QWEA0's getLocationOnScreen offset math is identical. Session-time scroll
 * refresh (lyrics) is re-owned app-side by GlassBackdropState's session-gated listener.
 */
private class NpBackdropSourceWrapper(context: android.content.Context) : FrameLayout(context) {
    private val detachedObserver: ViewTreeObserver = View(context).viewTreeObserver

    override fun getViewTreeObserver(): ViewTreeObserver = detachedObserver
}

/** Phase 9(b): preload/parking state machine for the NP sheet. PREPARING builds the
 *  parked sheet (leaf + overlay compose at translationY=+H, lenses capture once);
 *  READY is parked-frozen with valid textures; ENTERING/OPEN/EXITING are live session. */
enum class NpSheetPrepState { IDLE, DEFERRED, PREPARING, READY, ENTERING, OPEN, EXITING }

private class MusicPlayerAppState(
    val prefsStore: PrefsStore,
    val player: AudioPlaybackController,
    val backdropState: GlassBackdropState,
    val gradientController: GradientTuningController,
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
    private var nowPlayingOpenState by mutableStateOf(false)

    /**
     * Phase 6: opening NP synchronously pre-captures the backdrop and freezes every lens
     * BEFORE the spring effect exists — the first capture lands on the tap frame (<= first
     * spring frame), replacing the Phase 5 collector chain that measured 33-45 ms late
     * (layer composition + snapshotFlow hops). Order matters: invalidate first (lenses
     * redraw on the next draw traversal with the tap-time backdrop), then freeze.
     * Clearing the freeze is owned by the coordinator's settle collector (p edge 0/1).
     */
    var nowPlayingOpen: Boolean
        get() = nowPlayingOpenState
        set(value) {
            val was = nowPlayingOpenState
            nowPlayingOpenState = value
            if (value && !was) {
                npTransitioning = true
                // Phase 9(b): honest entry-path proof — parkedReady (textures captured
                // during prepare, zero tap->rest captures) vs fallback (first-frame capture).
                // Phase 9-fix: when READY the tap invalidates NOTHING (zero captures
                // tap->rest); only the fallback path asks lenses to capture.
                val wasReady = npPrepState == NpSheetPrepState.READY
                if (HaloRenderDebug.debuggable) {
                    val path = if (wasReady) "parkedReady" else "fallback"
                    android.util.Log.d("NpCapture", "entryPath=$path prepState=$npPrepState song=${player.currentSong?.id}")
                }
                // Staged preload fast tap (before READY): complete s1+s2 by state BEFORE
                // ENTERING frame 0 — the leaf composes and the entry capture happens in
                // the entry frames (armed below as today), s3 may land frames 1-3. The
                // READY path is already stage 3. No black frame, no jump.
                if (npPrepState == NpSheetPrepState.DEFERRED ||
                    npPrepState == NpSheetPrepState.PREPARING
                ) {
                    if (npPreloadStage < 2) npPreloadStage = 2
                } else if (wasReady || npPrepState == NpSheetPrepState.IDLE) {
                    // READY is already stage 3; IDLE = no preload ran (evicted/aborted) —
                    // keep today's full fallback composition for this entry.
                    npPreloadStage = 3
                }
                npPrepState = NpSheetPrepState.ENTERING
                // Phase 9: NP lenses capture from the CO-MOVING sheet leaf (inside NpSheet,
                // earlier-z sibling of the overlay) — sample = lensY - sourceY = L at ANY
                // p, no swap/hold/deferred clearing ever. armed BEFORE the lenses compose;
                // kept through the whole session incl. exit (leaf descends with the sheet).
                npPreparedSong = player.currentSong
                backdropState.entryLensSource = preparedBackdropView
                if (!wasReady) backdropState.invalidateEntryLenses("tap")
                backdropState.beginLensFreeze()
            } else if (!value && was) {
                // Phase 9: entryLensSource is NEVER cleared (persistent co-moving source);
                // NP lenses keep capturing the leaf during exit too. Only stranding guard:
                // abort at p~0 before the collector's close edge can fire.
                if (npPrepState == NpSheetPrepState.OPEN) {
                    npPrepState = NpSheetPrepState.EXITING
                }
                if (npAnimatable.value <= 0.001f && npTransitioning) {
                    npTransitioning = false
                    backdropState.endLensFreeze(refresh = true)
                    // Phase 9-fix: never strand in ENTERING on abort-before-movement.
                    parkAfterAbort()
                }
            }
        }

    /** Phase 6: true from the tap frame until the entry spring settles (set in the setter
     *  above, cleared by the coordinator collector at p>=0.999 / p<=0.001). Gates the
     *  library-root draw skip + touch block and the persistent-chrome hide. Exit from a
     *  settled NP never sets it, so exit behaves exactly as before. */
    var npTransitioning by mutableStateOf(false)

    /** Phase 7: song whose static NP background the offscreen prepared-source view currently
     *  hosts (set in the nowPlayingOpen setter, cleared at settle). Null outside entries. */
    var npPreparedSong by mutableStateOf<Song?>(null)

    /** Phase 7 offscreen ComposeView (child of the root frame, translated one screen below
     *  the window) hosting [npPreparedSong]'s background in resting sheet coordinates;
     *  NP lenses use it as their QWEA0 backdropSource during the entry freeze. Wired in
     *  onCreate right after state creation, before any tap can fire. */
    var preparedBackdropView: View? = null

    /** Phase 9: the single moving sheet (FrameLayout between glassOverlayView and
     *  modalOverlayView) hosting [preparedBackdropView] (earlier-z) + the NP overlay.
     *  Moved ONLY via synchronous translationY (pre-draw, same-value guarded). */
    var npSheetView: View? = null

    /** Phase 9(b) preload state machine (see [NpSheetPrepState]). Plain snapshot state:
     *  read by the sheet gate, a11y effect, and prep driver only. */
    var npPrepState by mutableStateOf(NpSheetPrepState.IDLE)
    // Staged preload (capsule-first): 0 = deferred (sheet not composed), 1 = s1 compose+
    // measure parked skeleton (NP lenses gated), 2 = s2 backdrop wired + first capture,
    // 3 = s3 NP buttons enabled/drawn + lyrics bound. Read by SheetOverlayGate only.
    var npPreloadStage by mutableIntStateOf(0)
    // Mirror of the mini capsule physics settle edge, written by the dock's existing
    // AndroidView update (no new ticker): the prep driver waits for it so NO parked-sheet
    // composition/capture collides with the capsule appear animation.
    var miniSettled by mutableStateOf(true)
    var npLeafSongId by mutableStateOf<Int?>(null)
    var npLeafReady: Boolean by mutableStateOf(false)
    var npPrepKey: List<Any?>? = null
    var npPrepGen: Int = 0
    var npLyricsFlipPending: Boolean = false

    /** Phase 9-fix: aborted entry (opened+closed before first movement) must never strand
     *  in ENTERING. READY only if the leaf still matches the current song and is verified
     *  ready (prep key current); otherwise IDLE (the prep driver re-prepares). Idempotent
     *  and ENTERING-only; freeze-end behaviour at call sites is unchanged. */
    fun parkAfterAbort() {
        if (npPrepState != NpSheetPrepState.ENTERING) return
        val songId = player.currentSong?.id
        npPrepState = if (songId != null &&
            npPreparedSong?.id == songId &&
            npLeafSongId == songId &&
            npLeafReady &&
            npPrepKey != null
        ) {
            NpSheetPrepState.READY
        } else {
            NpSheetPrepState.IDLE
        }
        // READY re-entry must find buttons already enabled (s3 may not have run yet
        // when a fast tap was aborted mid-entry).
        if (npPrepState == NpSheetPrepState.READY) npPreloadStage = 3
    }

    /** Phase 9(b): release the parked sheet (READY only); re-prepare happens on the next
     *  foreground/key change. Never evicts a live session. */
    fun evictParkedSheet() {
        if (npPrepState != NpSheetPrepState.READY) return
        npPrepGen++
        npPrepState = NpSheetPrepState.IDLE
        npPreparedSong = null
        npPrepKey = null
    }
    var nowPlayingShowLyrics by mutableStateOf(false)
    var nowPlayingSheet by mutableStateOf(NowPlayingSheet.NONE)

    var actionSheetSong by mutableStateOf<Song?>(null)
    var addToPlaylistSong by mutableStateOf<Song?>(null)
    var changeCoverSong by mutableStateOf<Song?>(null)
    var addTracksPlaylistId by mutableStateOf<String?>(null)
    var audioSettingsModalOpen by mutableStateOf(false)

    var bottomInsetDp by mutableStateOf(DesignTokens.BOTTOM_OFFSET_DP + DesignTokens.CAPSULE_HEIGHT_DP)

    val dockCompactState = DockScrollCompactState(initialCompact = false)
    val npAnimatable = Animatable(0f)

    // Phase 3/5: the one shared ambient clock (see perf/AmbientClock.kt). Phase 5 replaced
    // the EMA/divisor + debug override with a fixed 33.333333ms slot gate (AMBIENT_STEP_NANOS).
    val ambientClock = AmbientClock()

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
    }
}

class MainActivity : ComponentActivity() {

    private var appState: MusicPlayerAppState? = null
    private var frameMetricsLogging: FrameMetricsLogging? = null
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
        // Phase 0 labelling only: debug frame-metrics logging (no-op in release).
        frameMetricsLogging = FrameMetricsLogging(
            window = window,
            enabled = HaloRenderDebug.debuggable,
        ).also { it.start() }

        val rootFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            clipChildren = false
            clipToPadding = false
        }

        val backdropContentView = ComposeView(this).apply { id = View.generateViewId() }
        val glassOverlayView = ComposeView(this).apply { id = View.generateViewId() }
        val modalOverlayView = ComposeView(this).apply { id = View.generateViewId() }
        // Phase 9: ONE moving sheet holding [earlier-z static NP background leaf, NP glass
        // overlay]. The leaf contains zero lens/glass views (no recursion/self-capture) and
        // is the backdropSource for every NP lens; source + lenses co-move, so QWEA0's
        // screen-offset sample (lensWindowY - sourceWindowY) is the resting sheet-local L
        // at any sheet translation. npPreparedBackdropView is REUSED as that leaf (never
        // translated itself now — the sheet carries the single translationY). Parked at
        // origin translationY = +H (one screen below the window) outside transitions.
        val npPreparedBackdropView = ComposeView(this).apply { id = View.generateViewId() }
        // Phase 9-fix(scroll): the leaf sits inside a detached-observer wrapper at the
        // sheet origin; the WRAPPER is entryLensSource everywhere (see class doc).
        val npBackdropSourceWrapper = NpBackdropSourceWrapper(this).apply {
            id = View.generateViewId()
            addView(
                npPreparedBackdropView,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
            )
        }
        val npSheetOverlayView = ComposeView(this).apply { id = View.generateViewId() }
        val npSheetCornerRadiusPx = 28f * resources.displayMetrics.density
        val npSheetView = FrameLayout(this).apply {
            id = View.generateViewId()
            isClickable = false
            isFocusable = false
            translationY = resources.displayMetrics.heightPixels.toFloat()
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, npSheetCornerRadiusPx)
                }
            }
            clipToOutline = true
            addView(
                npBackdropSourceWrapper,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
            )
            addView(
                npSheetOverlayView,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
            )
        }

        // Strictly ordered sibling hierarchy:
        // Child 0: backdropContentView (opaque library/search backdrop; 0 glass views)
        // Child 1: glassOverlayView (QWEA0 library/dock/chrome glass, backdropSource = backdropContentView)
        // Child 2: npSheetView (Phase 9 moving sheet: [NP background leaf, NP overlay]) —
        //          translated as ONE unit; modalOverlayView stays strictly ABOVE it.
        // Child 3: modalOverlayView (drawers, action sheets, audio/lyrics/tag modals)
        rootFrame.addView(
            backdropContentView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        rootFrame.addView(
            glassOverlayView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        rootFrame.addView(
            npSheetView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        rootFrame.addView(
            modalOverlayView,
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

        val backdropState = GlassBackdropState(
            shaderHost = HardwareShaderHost(),
            frameVersion = mutableIntStateOf(0),
            sceneDrawTick = mutableIntStateOf(0),
            hostView = rootFrame,
        ).apply {
            backdropView = backdropContentView
            // Phase 6 debug proof: invalidateAll timestamps relative to motion start.
            debugLogging =
                (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        }

        // Single shared instance across backdropContentView, glassOverlayView, and modalOverlayView
        val gradientController = GradientTuningController(this)

        val state = MusicPlayerAppState(
            prefsStore = prefsStore,
            player = player,
            backdropState = backdropState,
            gradientController = gradientController,
            initialSettings = initialSettings,
            initialPermission = initialPermission,
            initialSystemDark = systemDarkNow,
            initialSystemReduceMotion = systemReduceMotionNow,
        ).apply {
            onSystemBarsChanged = { dark -> applySystemBarsTheme(dark) }
        }
        appState = state
        state.preparedBackdropView = npBackdropSourceWrapper
        state.npSheetView = npSheetView
        // Phase 9-fix: arm the co-moving leaf ONCE at startup so parked NP lenses never
        // capture from the library source before the first tap (same identity afterwards;
        // never cleared or swapped).
        backdropState.entryLensSource = npBackdropSourceWrapper
        // Phase 9-fix: session gate reads the REAL npPrepState (single source of truth,
        // no mirrored state): ENTERING/OPEN/EXITING only.
        backdropState.npSessionActiveProvider = {
            state.npPrepState == NpSheetPrepState.ENTERING ||
                state.npPrepState == NpSheetPrepState.OPEN ||
                state.npPrepState == NpSheetPrepState.EXITING
        }
        // Phase 9 sheet motion: translationY is set synchronously in the SAME frame,
        // immediately before draw traversal (NOT snapshotFlow-async, NOT in onDraw).
        // This listener performs NO capture/invalidation — it only positions the sheet;
        // the >0.01px guard keeps steady open/parked frames free of self-invalidation.
        npSheetView.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (npSheetView.height > 0) {
                        val p = state.npAnimatable.value.coerceIn(0f, 1f)
                        val ty = (1f - p) * npSheetView.height
                        if (kotlin.math.abs(npSheetView.translationY - ty) > 0.01f) {
                            npSheetView.translationY = ty
                        }
                    }
                    return true
                }
            },
        )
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
                    // Persist only an actual system-dialog attempt; dismissing our explanation is separate.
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
                    Lifecycle.Event.ON_RESUME -> {
                        state.backdropState.updateForeground(true)
                    }
                    Lifecycle.Event.ON_PAUSE -> {
                        state.backdropState.updateForeground(false)
                    }
                    Lifecycle.Event.ON_STOP -> {
                        state.backdropState.updateForeground(false)
                        unregisterObserver?.invoke()
                        unregisterObserver = null
                    }
                    Lifecycle.Event.ON_DESTROY -> {
                        frameMetricsLogging?.stop()
                        frameMetricsLogging = null
                        unregisterObserver?.invoke()
                        unregisterObserver = null
                        state.backdropState.dispose()
                        state.player.release()
                    }
                    else -> Unit
                }
            },
        )

        // Phase 9 co-moving leaf (earlier-z inside NpSheet): the static NP background in
        // sheet coordinates. Contains ZERO lens/glass views. Progress pinned at 1 (its
        // content is translation-invariant; the SHEET moves it). Reused Phase 7 view.
        npPreparedBackdropView.setContent {
            ProvideAppLocals(state) {
                val preparedSong = state.npPreparedSong
                if (preparedSong != null) {
                    // Phase 9(b): REAL progress provider — the layer collects the settled
                    // edge to freeze halo/lyrics-sync while parked/entering (leafFrozen)
                    // and to time the cover-arrival swap. No composition read of p here.
                    var leafSettled by remember { mutableStateOf(false) }
                    LaunchedEffect(state) {
                        snapshotFlow { state.npAnimatable.value }.collect { p ->
                            leafSettled = p >= 0.999f
                        }
                    }
                    NowPlayingBackdropLayer(
                        song = preparedSong,
                        resolvedCoverIndex = CoverLoader.resolvedCoverIndex(
                            preparedSong,
                            state.settings.songCoverOverrides,
                        ),
                        showLyrics = state.nowPlayingShowLyrics,
                        player = state.player,
                        settings = state.settings,
                        reduceMotion = state.reduceMotion,
                        tokens = state.tokens,
                        transitionProgressProvider = { state.npAnimatable.value },
                        ambientClock = state.ambientClock,
                        leafFrozen = !leafSettled,
                        preloadStage = state.npPreloadStage,
                        onLeafStatus = { songId, ready ->
                            state.npLeafSongId = songId
                            state.npLeafReady = ready
                        },
                    )
                }
            }
        }
        // Phase 9: NP glass overlay hosted INSIDE the sheet (later-z sibling of the leaf).
        npSheetOverlayView.setContent {
            ProvideAppLocals(state) {
                SheetOverlayGate(state)
            }
        }

        setContentView(rootFrame)

        backdropContentView.setContent {
            BackdropCoordinatorAndContent(
                state = state,
                onSystemBarsTheme = { dark -> applySystemBarsTheme(dark) },
                onGrantAudioPermission = requestPermissionFromBanner,
            )
        }

        glassOverlayView.setContent {
            ProvideAppLocals(state) {
                GlassChromeLayer(state = state)
            }
        }

        modalOverlayView.setContent {
            ModalOverlayLayer(
                state = state,
                onGrantAudioPermission = requestPermissionFromBanner,
            )
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Phase 9(b): release the parked sheet under memory pressure (READY only).
        if (level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE) {
            appState?.evictParkedSheet()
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
    val reduceTransparency = state.settings.reduceTransparency
    val highContrast = state.settings.highContrast
    val themeEnv = remember(appearance, isDark, tokens, reduceMotion, reduceTransparency, highContrast) {
        appearance.setSystemDark(isDark)
        appearance.reduceTransparency = reduceTransparency
        appearance.contrast = highContrast
        appearance.sample(backdropLumaEstimate(tokens), snapImmediately = true)
        val appearanceSnap = appearance.snapshot()
        GlassThemeEnv(
            tokens = tokens,
            appearance = appearance,
            appearanceSnapshot = appearanceSnap,
            reduceMotion = reduceMotion,
            reduceTransparency = reduceTransparency,
            highContrast = highContrast,
        )
    }

    CompositionLocalProvider(
        LocalGlassBackdrop provides state.backdropState,
        LocalGlassThemeEnv provides themeEnv,
        LocalAppFontFamily provides appFontFamily,
        LocalMotionStyle provides motionStyle,
        LocalGradientTuningController provides state.gradientController,
        content = content,
    )
}

@Composable
private fun BackdropCoordinatorAndContent(
    state: MusicPlayerAppState,
    onSystemBarsTheme: (Boolean) -> Unit,
    onGrantAudioPermission: () -> Unit,
) {
    // Search state lives above the library/Now Playing composition boundary so exact return
    // preserves the query and grouped-result scroll position.
    val searchQueryState = rememberTextFieldState()
    val searchListState = rememberLazyListState()
    val systemDark = isSystemInDarkTheme()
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
    val densityPx = LocalDensity.current.density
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

    SideEffect {
        state.dockCompactState.bind(
            enabled = !state.searchOpen && loadedSong != null,
            densityPx = densityPx,
        )
    }

    LaunchedEffect(loadedSong) {
        if (loadedSong == null) {
            state.nowPlayingOpen = false
            state.nowPlayingSheet = NowPlayingSheet.NONE
            state.dockCompactState.expand()
        }
    }

    // Phase 9(b) preload/parking driver: debounced (300 ms), latest-only (effect keys +
    // generation guard), never while backgrounded or while the library is flinging.
    // PREPARING composes the parked sheet at +H (leaf + overlay; lenses capture once,
    // cover decode is async off-main in CoverLoader); READY publishes atomically after
    // a non-empty verify + one parked ENTRY recapture. While a session is active this
    // only tracks the current song into the leaf (swaps are scoped invalidations).
    val npPrepKeyInputs = listOf<Any?>(
        loadedSong?.id,
        loadedSong?.let { CoverLoader.resolvedCoverIndex(it, state.settings.songCoverOverrides) },
        state.settings.songCoverOverrides.hashCode(),
        state.settings.hashCode(),
        state.gradientController.renderVersion,
        state.isDark,
        state.reduceMotion,
        LocalConfiguration.current.screenWidthDp,
        LocalConfiguration.current.screenHeightDp,
        LocalConfiguration.current.densityDpi,
    )
    LaunchedEffect(npPrepKeyInputs, state.backdropState.isForeground) {
        val song = loadedSong
        val sessionActive = state.npPrepState == NpSheetPrepState.ENTERING ||
            state.npPrepState == NpSheetPrepState.OPEN ||
            state.npPrepState == NpSheetPrepState.EXITING
        if (song == null) {
            if (!sessionActive) {
                state.npPrepGen++
                state.npPrepState = NpSheetPrepState.IDLE
                state.npPreloadStage = 0
                state.npPreparedSong = null
                state.npPrepKey = null
            }
            return@LaunchedEffect
        }
        if (sessionActive) {
            state.npPreparedSong = song
            state.npPrepKey = npPrepKeyInputs
            // A tap that beat the driver to its first run left stage at 2 (s1+s2 by state);
            // the staged driver will not run again this session, so finish s3 here.
            if (state.npPreloadStage < 3) state.npPreloadStage = 3
            return@LaunchedEffect
        }
        if (!state.backdropState.isForeground) return@LaunchedEffect
        if (state.npPrepState == NpSheetPrepState.READY && state.npPrepKey == npPrepKeyInputs) {
            return@LaunchedEffect // already parked-ready for this key (re-enter: 0 rebuild)
        }
        // Staged preload (capsule-first; replaces the old delay(300)+fling-wait gate):
        // from song select the state is DEFERRED — the parked sheet does NOT compose,
        // wire its backdrop, or capture while the mini capsule is still appearing (the
        // baseline trace showed exactly that first-composition + first-capture collision
        // costing a ~27 ms appear frame). On the capsule settle edge the stages run on
        // SEPARATE frames via the existing frame clock (no new timer):
        //   s1 compose+measure the parked sheet background/static skeleton (NP lenses
        //      gated off in the overlay), s2 wire backdrop + first lens.np capture/draw,
        //      s3 enable/draw NP buttons + bind lyrics, then the leaf-ready verify.
        // Song/theme change while DEFERRED/PREPARING restarts this effect on the new key
        // (stage reset below, gen bumped) — a previous song's READY is never published.
        // A fast tap before READY completes s1+s2 by state (nowPlayingOpen setter).
        val gen = ++state.npPrepGen
        state.npPrepKey = npPrepKeyInputs
        // npPreparedSong deliberately NOT set yet: the parked leaf composes off it, and
        // during DEFERRED the sheet must not compose at all (capsule-first). It is set
        // at stage 1 below (or by the entry setter on a fast tap).
        state.npPreloadStage = 0
        state.npPrepState = NpSheetPrepState.DEFERRED
        if (HaloRenderDebug.debuggable) {
            android.util.Log.d("NpCapture", "np.preload.defer song=${song.id}")
        }
        snapshotFlow { state.miniSettled || state.npPreloadStage >= 2 }.first { it }
        if (gen != state.npPrepGen || state.npPrepKey != npPrepKeyInputs) {
            return@LaunchedEffect
        }
        // 5 s timeout budget starts HERE (stage 1), not at song select.
        val prepStartNs = System.nanoTime()
        if (state.npPrepState == NpSheetPrepState.DEFERRED) {
            state.npPrepState = NpSheetPrepState.PREPARING
        }
        // Stage 1 trigger: the leaf's first composition happens now (own frame).
        state.npPreparedSong = song
        withTimeoutOrNull(5_000L) {
            // s1: compose + measure parked sheet (static skeleton; lenses gated).
            if (state.npPreloadStage < 1) state.npPreloadStage = 1
            if (HaloRenderDebug.debuggable) {
                android.util.Log.d("NpCapture", "np.preload.s1_compose song=${song.id}")
            }
            withFrameNanos { }
            withFrameNanos { }
            if (gen == state.npPrepGen && state.npPrepKey == npPrepKeyInputs) {
                // s2: wire backdrop + first capture/draw. Skipped when a fast tap already
                // completed s1+s2 by state (its tap invalidate is the entry capture).
                val alreadyWired = state.npPreloadStage >= 2
                if (!alreadyWired) {
                    state.npPreloadStage = 2
                    if (HaloRenderDebug.debuggable) {
                        android.util.Log.d("NpCapture", "np.preload.s2_backdrop song=${song.id}")
                    }
                    state.backdropState.invalidateEntryLenses("np.preload.s2")
                    withFrameNanos { }
                    withFrameNanos { }
                }
                if (gen == state.npPrepGen && state.npPrepKey == npPrepKeyInputs) {
                    // s3: enable/draw NP buttons + bind lyrics (own frame).
                    if (state.npPreloadStage < 3) state.npPreloadStage = 3
                    if (HaloRenderDebug.debuggable) {
                        android.util.Log.d("NpCapture", "np.preload.s3_buttons song=${song.id}")
                    }
                    // Non-empty verify: the leaf reports (songId, ready) once final.
                    snapshotFlow { state.npLeafSongId == song.id && state.npLeafReady }.first { it }
                }
            }
        }
        if (gen == state.npPrepGen &&
            state.npPrepKey == npPrepKeyInputs &&
            state.npPrepState == NpSheetPrepState.PREPARING
        ) {
            // One parked recapture: lens textures equal final leaf pixels even if a lens
            // first drew against the palette fallback while the cover decoded.
            state.backdropState.invalidateEntryLenses("prepare")
            state.npPrepState = NpSheetPrepState.READY
            if (HaloRenderDebug.debuggable) {
                android.util.Log.d(
                    "NpCapture",
                    "prepareReady song=${song.id} ms=${(System.nanoTime() - prepStartNs) / 1_000_000L}",
                )
            }
        }
    }
    // Phase 9(b): parked sheets are touch/Back/TalkBack inert; live sessions are normal.
    // The sheet view itself stays VISIBLE at all times (never INVISIBLE/GONE).
    LaunchedEffect(state.npPrepState) {
        val sheet = state.npSheetView ?: return@LaunchedEffect
        val parked = state.npPrepState == NpSheetPrepState.IDLE ||
            state.npPrepState == NpSheetPrepState.DEFERRED ||
            state.npPrepState == NpSheetPrepState.PREPARING ||
            state.npPrepState == NpSheetPrepState.READY
        sheet.isClickable = !parked
        sheet.importantForAccessibility =
            if (parked) {
                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            } else {
                View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            }
    }
    // Phase 9(b): backgrounded >60 s while parked-ready -> evict to IDLE.
    LaunchedEffect(state.backdropState.isForeground, state.npPrepState) {
        if (!state.backdropState.isForeground && state.npPrepState == NpSheetPrepState.READY) {
            delay(60_000L)
            if (!state.backdropState.isForeground && state.npPrepState == NpSheetPrepState.READY) {
                state.evictParkedSheet()
            }
        }
    }
    // Phase 9(b): lyrics content/geometry flip is content-only (leaf recomposes in place);
    // OPEN recaptures ENTRY once, ENTERING defers to settle. Zero rebuilds, zero recaptures
    // for pure geometry that does not change leaf pixels beyond this flip.
    LaunchedEffect(state.nowPlayingShowLyrics) {
        when (state.npPrepState) {
            NpSheetPrepState.OPEN -> state.backdropState.invalidateEntryLenses("lyricsFlip")
            NpSheetPrepState.ENTERING -> state.npLyricsFlipPending = true
            else -> Unit
        }
    }
    // Phase 9-fix(scroll): session-gated app scroll listener on the REAL window observer
    // (npSheetView's — the same instance the leaf dispatches on). Replacement for QWEA0's
    // internal listener, detached by NpBackdropSourceWrapper. DisposableEffect guarantees
    // unregistration on EVERY exit path (session end, abort, back/gesture, config change,
    // composition disposal); never registered while parked — the provider reads the real
    // npPrepState, the same session gate npSceneTick uses.
    DisposableEffect(state.npPrepState) {
        if (state.backdropState.npSessionActiveProvider()) {
            val observer = state.npSheetView?.viewTreeObserver
            if (observer != null) {
                state.backdropState.registerNpScrollListener(observer)
            }
        }
        onDispose { state.backdropState.unregisterNpScrollListener() }
    }

    val npTarget = if (state.nowPlayingOpen && loadedSong != null) 1f else 0f
    val motionStyle = remember(state.settings.motionStyleId) {
        MotionStyleChoice.fromId(state.settings.motionStyleId)
    }
    LaunchedEffect(npTarget, state.reduceMotion, motionStyle) {
        // Phase 9: NO p=0 hold, NO settle recapture. Entry begin/end invalidations are
        // ENTRY-scoped (and suppressed by the tap-time freeze anyway — lenses capture
        // once against the co-moving leaf and hold that texture to settle). Exit keeps
        // the LIBRARY-scoped end invalidate so library/dock glass refreshes on return.
        val endMotion = state.backdropState.beginAnimationMotion(
            invalidateOnEnd = npTarget <= 0.5f,
            scope = if (npTarget > 0.5f) LensScope.ENTRY else LensScope.LIBRARY,
        )
        try {
            if (state.reduceMotion) {
                trace("np.spring.snap") { state.npAnimatable.snapTo(npTarget) }
            } else {
                // Liquidum sheet show/dismiss spring (`glass_sheet.dart`: omega 18.1 / dismiss)
                val stiffness = (if (npTarget > 0.5f) 327.6f else 560f) / motionStyle.durationScale.coerceAtLeast(0.5f)
                // Phase 9: visibilityThreshold so the final resting step is <=1px (was the
                // Compose default 0.01 ~= 27px snap on a 2712px sheet — the visible jump).
                val sheetHeightPx = (state.npSheetView?.height ?: 0).coerceAtLeast(1)
                val visibilityThreshold = minOf(0.5f / sheetHeightPx.toFloat(), 0.0005f)
                // Phase 2.5: section spans the whole spring so p(t) settle time is in the trace.
                trace(lazyLabel = { "np.spring.to${npTarget.toInt()}" }) {
                    state.npAnimatable.animateTo(
                        targetValue = npTarget,
                        animationSpec = spring(
                            dampingRatio = 0.96f,
                            stiffness = stiffness,
                            visibilityThreshold = visibilityThreshold,
                        ),
                    )
                }
            }
        } finally {
            endMotion()
        }
    }

    // Phase 3: the player position sampler rides the shared ambient tick (60 Hz at 120 Hz
    // display) instead of owning a 120 Hz frame loop. Registered only while playing +
    // foreground, so paused/Recents emit zero ticks. stepClock self-guards song/playing.
    val runUiClock = isPlaying && state.backdropState.isForeground
    rememberAmbientConsumer(state.ambientClock, "playerClock", runUiClock)
    val ambientDebugLogging = remember {
        (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }
    AmbientClockRunner(
        clock = state.ambientClock,
        debugLogging = ambientDebugLogging,
        onTicked = { dtMs -> state.player.stepClock(dtMs) },
    )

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

    // Phase 5: the NP spring value is consumed via a stable draw-phase provider plus
    // collected edge booleans. Reading npAnimatable.value in composition here recomposed
    // the whole library/chrome/layer subtree on every entry frame (entry jank driver);
    // draw blocks that clip at the sheet edge already read it in draw phase.
    val npProgressProvider = remember(state) { { state.npAnimatable.value } }
    var npLayerVisible by remember { mutableStateOf(false) }
    var npChromeBelow99 by remember { mutableStateOf(true) }
    LaunchedEffect(state) {
        snapshotFlow { state.npAnimatable.value }.collect { p ->
            npLayerVisible = p > 0.001f
            npChromeBelow99 = p < 0.99f
            // Phase 6+7: settle edges lift the freeze and clear the transitioning flag
            // (library/chrome restore). p<=0.001 lifts only when NP is closing (entry
            // aborted mid-flight) — the !nowPlayingOpen guard keeps a cold start via
            // notification (open=true before composition, initial p=0 emission) from
            // lifting the freeze before the spring even moves.
            // Phase 9: NO settle recapture — endMotion(invalidateOnEnd=false) on entry,
            // no notify on the 0.99 edge, entryLensSource never swapped (persistent
            // co-moving leaf). Freeze simply lifts; nothing recaptures.
            if (state.npTransitioning && p >= 0.999f) {
                state.npTransitioning = false
                state.backdropState.endLensFreeze(refresh = false)
                if (state.npPrepState == NpSheetPrepState.ENTERING) {
                    state.npPrepState = NpSheetPrepState.OPEN
                }
                // Lyrics flipped mid-entry: one clean ENTRY recapture now that the
                // freeze has lifted (content-only, no sheet rebuild).
                if (state.npLyricsFlipPending) {
                    state.npLyricsFlipPending = false
                    state.backdropState.invalidateEntryLenses("settleLyrics")
                }
            } else if (state.npTransitioning && p <= 0.001f && !state.nowPlayingOpen) {
                // Aborted entry: refresh once so the restored library/dock glass is correct.
                state.npTransitioning = false
                state.backdropState.endLensFreeze(refresh = true)
                // Phase 9-fix: abort edge re-parks via the shared guard (READY only if the
                // prep key/leaf still match the current song, else IDLE) — never ENTERING.
                state.parkAfterAbort()
            } else if (p <= 0.001f && !state.nowPlayingOpen &&
                state.npPrepState == NpSheetPrepState.EXITING
            ) {
                // Normal exit settle (npTransitioning is entry-only): park again with the
                // same leaf — re-enter is 0 rebuild.
                state.npPrepState = if (state.npPreparedSong != null) {
                    NpSheetPrepState.READY
                } else {
                    NpSheetPrepState.IDLE
                }
            }
        }
    }
    val gradientRenderVersion = state.gradientController.renderVersion

    // Trigger immediate QWEA0 glass invalidation whenever visible scene / theme / route / gradient changes
    LaunchedEffect(
        state.selectedTab,
        state.detailRoute,
        state.searchOpen,
        state.drawerSettingsOpen,
        state.settings,
        isDark,
        loadedSong?.id,
        state.nowPlayingShowLyrics,
        npLayerVisible,
        gradientRenderVersion,
    ) {
        state.backdropState.notifySceneChanged()
    }

    ProvideAppLocals(state) {
        val tokens = state.tokens
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(tokens.backgroundArgb)),
        ) {
            if (npChromeBelow99) {
                // Phase 2.5: outgoing library is clipped in the DRAW phase to the region
                // above the rising sheet (sheetTop + 28dp overlap), reading npAnimatable
                // there - content below the sheet edge is not drawn into capture passes
                // and the library subtree does not recompose from npProgress changes.
                // No dimming in this phase (chrome scrim removal proved the darkness bug).
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // Phase 6: while the entry transition owns the screen, the (not drawn)
                        // library must not receive touches — consume in the Initial pass by
                        // reading the flag inside the gesture coroutine (no recomposition).
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (state.npTransitioning) {
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                        .nestedScroll(state.dockCompactState.nestedScrollConnection)
                        .nestedScroll(state.backdropState.scrollInvalidator)
                        .drawWithContent {
                            trace("np.lib.draw") {
                                val p = state.npAnimatable.value.coerceIn(0f, 1f)
                                // Phase 6: hidden from the tap frame once the sheet moves —
                                // draw nothing at all (alpha-0 equivalent, but the subtree's
                                // draw lambdas never execute under the sheet). The p>0.001
                                // condition keeps the tap frame's pre-capture drawing the
                                // library (the frozen lens image source) exactly once.
                                if (state.npTransitioning && p > 0.001f) {
                                    // intentionally blank
                                } else {
                                    val bottom = (1f - p) * size.height + 28.dp.toPx()
                                    if (bottom > 0f) {
                                        clipRect(bottom = bottom) { this@drawWithContent.drawContent() }
                                    }
                                }
                            }
                        },
                ) {
                    LibraryScreenHost(
                        selectedTab = state.selectedTab,
                        detailRoute = state.detailRoute,
                        onOpenDetail = { state.detailRoute = it },
                        onCloseDetail = {
                            state.detailRoute = DetailRoute.None
                            state.dockCompactState.expand()
                        },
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

            // Phase 9: NP background now lives in the sheet leaf (npPreparedBackdropView).

        }
    }
}

@Composable
private fun GlassChromeLayer(state: MusicPlayerAppState) {
    val loadedSong = state.player.currentSong
    // Phase 5: same collected-edge-boolean pattern as the coordinator — the raw spring
    // value is read in composition nowhere in chrome; draw blocks read it in draw phase.
    var chromeVisible by remember { mutableStateOf(true) }
    var npCovering by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        snapshotFlow { state.npAnimatable.value }.collect { p ->
            chromeVisible = p < 0.99f
            npCovering = p >= 0.05f
        }
    }
    val tokens = state.tokens
    // Phase 2.5 draw-phase measurements (written from layout callbacks, read only inside
    // drawWithContent): root height + dock top in window coords for the covered gate.
    val rootHeightPx = remember { mutableIntStateOf(0) }
    val dockTopPx = remember { mutableIntStateOf(0) }

    val miniCoverSource = remember(loadedSong?.id, state.settings.songCoverOverrides) {
        loadedSong?.let { CoverLoader.resolvedCoverSource(it, state.settings.songCoverOverrides) }
            ?: CoverLoader.CoverSource()
    }
    val miniCoverBitmap = CoverLoader.rememberCoverBitmap(miniCoverSource, 160)
    val miniCoverlessActive = loadedSong != null &&
        miniCoverBitmap == null &&
        !npCovering &&
        state.backdropState.isForeground

    // Phase 3: mini coverless halo rides the shared tick; NP covering (npProgress >= 0.05
    // inside miniCoverlessActive) unregisters ONLY this library consumer.
    rememberAmbientConsumer(
        state.ambientClock,
        "libraryHalo",
        miniCoverlessActive &&
            !state.reduceMotion &&
            state.player.playbackState == PlaybackUiState.PLAYING,
    )
    HaloFrameStepper(
        active = miniCoverlessActive,
        player = state.player,
        reduceMotion = state.reduceMotion,
        clock = state.ambientClock,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { rootHeightPx.intValue = it.height },
    ) {
        if (chromeVisible) {
            // Phase 2.5: the 0.65 scrim is DELETED (it lived in glassOverlayView, above
            // backdropContentView, so it darkened the rising NP sheet itself). Chrome is
            // now physically clipped at the sheet edge in the draw phase, exactly like
            // the library; the dock additionally stops drawing (and its lenses stop
            // capturing) once covered - see the dock wrapper below.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        trace("np.chrome.draw") {
                            val p = state.npAnimatable.value.coerceIn(0f, 1f)
                            val bottom = (1f - p) * size.height + 28.dp.toPx()
                            if (bottom > 0f) {
                                clipRect(bottom = bottom) { this@drawWithContent.drawContent() }
                            }
                        }
                    },
            ) {
                // Phase 6: persistent chrome (Search/Menu) hides from the TAP frame while
                // the entry transition runs — the Phase 5 chromeVisible gate (p<0.99) left
                // the top-right buttons drawn over the risen sheet for p in [~0.94, 0.99)
                // because this overlay view sits above the backdrop sheet. Draw-phase skip
                // makes the hide instant on the tap frame; visible=false disables touches
                // (alpha-0 alone would still receive clicks) and runs the existing fade.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .drawWithContent {
                            if (!state.npTransitioning) drawContent()
                        },
                ) {
                    TopRightPersistentChrome(
                        visible = !state.searchOpen && !state.npTransitioning,
                        reduceMotion = state.reduceMotion,
                        onSearchClick = {
                            state.searchOriginDetailRoute = state.detailRoute
                            state.detailOpenedFromSearch = false
                            state.searchOpen = true
                            state.drawerSettingsOpen = false
                        },
                        onMenuClick = {
                            state.drawerSettingsOpen = !state.drawerSettingsOpen
                        },
                    )
                }

                // Phase 2.5 covered gate: dock stays mounted/composed, but once the sheet
                // edge (sheetTop + 28dp) reaches the dock top, its drawContent is skipped
                // entirely - dock pixels AND dock lens backdrop captures stop. On exit the
                // same comparison resumes drawing in the first frame the sheet uncovers
                // the dock top, so no stale-glass frame can appear. No alpha tricks.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .onGloballyPositioned { dockTopPx.intValue = it.positionInWindow().y.toInt() }
                        .drawWithContent {
                            val p = state.npAnimatable.value.coerceIn(0f, 1f)
                            val sheetBottom = (1f - p) * rootHeightPx.intValue + 28.dp.toPx()
                            if (sheetBottom <= dockTopPx.intValue && rootHeightPx.intValue > 0) {
                                trace("np.dock.covered") { }
                            } else {
                                drawContent()
                            }
                        },
                ) {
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
                    onMenuClick = {
                        state.drawerSettingsOpen = !state.drawerSettingsOpen
                    },
                    compactState = state.dockCompactState,
                    onMiniSettledChanged = { state.miniSettled = it },
                    onBottomInsetDpChanged = { state.bottomInsetDp = it },
                )
                }
            }
        }

        // Phase 9: NP overlay lives inside npSheetView (SheetOverlayGate).

    }
}


/** Phase 9: NP glass overlay gate hosted inside the moving sheet. Visibility edge is
 *  collected off-composition from the spring value; the sheet itself is positioned by
 *  the pre-draw translationY listener, so nothing here reads progress in composition. */
@Composable
private fun SheetOverlayGate(state: MusicPlayerAppState) {
    var visible by remember { mutableStateOf(false) }
    val npProgressProvider = remember(state) { { state.npAnimatable.value } }
    LaunchedEffect(state) {
        snapshotFlow { state.npAnimatable.value }.collect { p ->
            visible = p > 0.001f
        }
    }
    val tokens = state.tokens
    val loadedSong = state.player.currentSong
    // Phase 9(b): while PREPARING/READY the overlay is materialized PARKED at +H (lenses
    // capture during prepare; live leaves frozen so parked draws stay 0/s). ENTERING
    // frame 0 unfreezes live leaves via `parked` going false.
    val prepState = state.npPrepState
    val materialized = prepState == NpSheetPrepState.PREPARING || prepState == NpSheetPrepState.READY
    val parked = materialized && !visible && !state.npTransitioning
        if ((visible || state.npTransitioning || materialized) && loadedSong != null) {
            NowPlayingGlassOverlay(
                song = loadedSong,
                resolvedTitle = CoverLoader.resolvedTitle(loadedSong, state.settings.songTitleOverrides),
                resolvedArtist = CoverLoader.resolvedArtist(loadedSong, state.settings.songArtistOverrides),
                resolvedCoverIndex = CoverLoader.resolvedCoverIndex(loadedSong, state.settings.songCoverOverrides),
                songCoverOverrides = state.settings.songCoverOverrides,
                isFavorite = loadedSong.id in state.settings.favoriteSongIds,
                showLyrics = state.nowPlayingShowLyrics,
                onToggleLyrics = { state.nowPlayingShowLyrics = !state.nowPlayingShowLyrics },
                onOpenSheet = { state.nowPlayingSheet = it },
                player = state.player,
                reduceMotion = state.reduceMotion,
                tokens = tokens,
                transitionProgressProvider = npProgressProvider,
                ambientClock = state.ambientClock,
                frozenLiveLeaves = parked,
                preloadStage = state.npPreloadStage,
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
            // Collapse Now Playing first; search remains mounted in state and is restored underneath.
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
            state.detailRoute != DetailRoute.None -> {
                state.detailRoute = DetailRoute.None
                state.dockCompactState.expand()
            }
        }
    }

    val anyModalOpen = state.drawerSettingsOpen || state.nowPlayingSheet != NowPlayingSheet.NONE ||
        state.actionSheetSong != null || state.audioSettingsModalOpen ||
        state.addToPlaylistSong != null || state.changeCoverSong != null ||
        state.addTracksPlaylistId != null || state.showAudioRationale
    if (!anyModalOpen) return

    ProvideAppLocals(state) {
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
                        state.dockCompactState.onTabSwitched()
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
