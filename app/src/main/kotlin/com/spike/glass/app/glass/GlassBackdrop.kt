package com.spike.glass.app.glass

import android.view.View
import androidx.tracing.trace
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.optics.GlassAppearanceSnapshot
import com.spike.glass.design.tokens.AppColorTokens
import java.lang.ref.WeakReference

/** Phase 9: which lens family an invalidation targets. NP-sheet lenses (prepared-source
 * scope) are excluded from library scroll/dock invalidations and vice versa. */
enum class LensScope { LIBRARY, ENTRY, ALL }

/**
 * Coordinates sibling backdrop capture (`MainActivity`'s `backdropContentView` -> `glassOverlayView`),
 * scroll/animation dynamic-capture activation, and foreground lifecycle gating so QWEA0 glass uses
 * zero CPU/GPU capture timers when idle (`KNOWN-BUGS.md` §§17, 19).
 */
@Stable
class GlassBackdropState(
    val shaderHost: HardwareShaderHost,
    val frameVersion: MutableIntState,
    val sceneDrawTick: MutableIntState,
    private val hostView: View,
) {
    var backdropView: View? by mutableStateOf(null)
    var isForeground: Boolean by mutableStateOf(true)
    private var activeMotionCount by mutableIntStateOf(0)
    private var scrollActive by mutableStateOf(false)

    val isDynamicActive: Boolean
        get() = isForeground && (activeMotionCount > 0 || scrollActive)

    private val registeredGlassViews = ArrayList<WeakReference<BatterySafeLiquidGlassView>>()

    /**
     * Phase 6 lens freeze: while true, every lens-invalidation entry point is a no-op and
     * lenses keep showing their last recorded image (QWEA0 v2.0.11 replays the per-lens
     * RenderNode until its next onDraw; no self-invalidation runs under this app's configs
     * because enableDynamicBackground=false — LiquidGlassView.kt drawGlassEffect). The app
     * controls ALL lens invalidations through this class, so gating here freezes every lens
     * (NP capsule + buttons + dock) for the transition; endLensFreeze refreshes once.
     * Plain field: written/read on the main thread only (tap handlers, snapshot collectors).
     */
    var lensFreezeActive: Boolean = false
        private set

    /**
     * Phase 8: while non-null, NP overlay lenses capture from this prepared source — an
     * offscreen view holding the static NP background in RESTING sheet coordinates —
     * instead of the live backdropContentView. QWEA0 accepts any backdrop source view
     * (LiquidGlassView.backdropSource; GlassLensRenderer draws it live via
     * BackdropCapture with screen-offset math, cross-hierarchy safe).
     *
     * Lifecycle (Phase 8 deferral): set at tap (nowPlayingOpen setter), held through the
     * whole NP session — NEVER cleared at entry settle, because the QWEA0 backdropSource
     * setter invalidates on identity change (LiquidGlassView.kt:789), so a settle-time
     * swap forces a redraw round with pixel-identical content anyway. The prepared view
     * tracks the current song (npPreparedSong), so its pixels always equal the live
     * settled backdrop. Cleared when NP closes (setter false edge) so exit captures use
     * the descending live sheet. Snapshot state: hosts read it in composition so the
     * close-edge clear recomposes them into their updates.
     */
    var entryLensSource: View? by mutableStateOf(null)

    /** Phase 6 debug proof (dark-band correlation): debuggable-only invalidateAll timestamps. */
    var debugLogging: Boolean = false
    private var motionStartNs: Long = 0L

    private val scrollIdleReset = Runnable {
        if (scrollActive) {
            scrollActive = false
            invalidateLibraryLenses("scrollIdle")
        }
    }

    val scrollInvalidator: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            trace("scroll.post") {
            if (consumed.x != 0f || consumed.y != 0f) {
                if (!scrollActive) {
                    scrollActive = true
                }
                hostView.removeCallbacks(scrollIdleReset)
                hostView.postDelayed(scrollIdleReset, 140L)
                notifySceneChanged()
            }
            }
            return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            hostView.removeCallbacks(scrollIdleReset)
            if (scrollActive) {
                scrollActive = false
                invalidateLibraryLenses("scrollFling")
            }
            return Velocity.Zero
        }
    }

    fun registerGlassView(view: BatterySafeLiquidGlassView) {
        if (registeredGlassViews.none { it.get() === view }) {
            registeredGlassViews.add(WeakReference(view))
        }
    }

    fun unregisterGlassView(view: BatterySafeLiquidGlassView) {
        registeredGlassViews.removeAll { it.get() == null || it.get() === view }
    }

    fun beginAnimationMotion(
        invalidateOnEnd: Boolean = true,
        scope: LensScope = LensScope.LIBRARY,
    ): () -> Unit {
        var active = true
        activeMotionCount++
        motionStartNs = System.nanoTime()
        invalidateScoped(scope, "motionBegin")
        return {
            if (active) {
                active = false
                activeMotionCount = (activeMotionCount - 1).coerceAtLeast(0)
                // Phase 8: entry settle passes false — the prepared-source handoff is
                // pixel-identical and the freeze lift must not fire a settle recapture.
                // Exit-to-library passes true (default) so the library refreshes.
                if (invalidateOnEnd) invalidateScoped(scope, "motionEnd")
            }
        }
    }

    private fun invalidateScoped(scope: LensScope, reason: String) {
        when (scope) {
            LensScope.LIBRARY -> invalidateLibraryLenses(reason)
            LensScope.ENTRY -> invalidateEntryLenses(reason)
            LensScope.ALL -> invalidateAllGlassViews(reason)
        }
    }

    /** Phase 9 NP_CAPTURE enqueue proof (debuggable only): every invalidation names its
     *  scope + reason + time since motion start, so settle triggers are identifiable. */
    private fun logCapture(scope: LensScope, reason: String) {
        if (!debugLogging) return
        val relMs = if (motionStartNs > 0L) (System.nanoTime() - motionStartNs) / 1_000_000L else -1L
        android.util.Log.d("NpCapture", "enqueue scope=$scope reason=$reason relMotionMs=$relMs frozen=$lensFreezeActive")
    }

    fun updateForeground(foreground: Boolean) {
        if (isForeground != foreground) {
            isForeground = foreground
            if (!foreground) {
                hostView.removeCallbacks(scrollIdleReset)
                scrollActive = false
            }
            invalidateAllGlassViews("foreground")
        }
    }

    fun beginLensFreeze() {
        lensFreezeActive = true
    }

    /** Lifts the freeze; [refresh] re-invalidates every lens once (the settle capture). */
    fun endLensFreeze(refresh: Boolean) {
        if (!lensFreezeActive) return
        lensFreezeActive = false
        if (refresh) invalidateAllGlassViews("freezeLift")
    }

    fun invalidateAllGlassViews(reason: String = "global") {
        // Frozen: no trace section either — skipped work must not count as a capture.
        if (lensFreezeActive) return
        logCapture(LensScope.ALL, reason)
        trace("backdrop.invalidateAll") {
            invalidateWhere({ true })
        }
    }

    /** Phase 9: NP-sheet lenses only (prepared/co-moving source scope). */
    fun invalidateEntryLenses(reason: String) {
        if (lensFreezeActive) return
        logCapture(LensScope.ENTRY, reason)
        trace("backdrop.invalidateEntry") {
            invalidateWhere({ it.lensScopeEntry })
        }
    }

    /** Phase 9: library-sourced lenses only (dock, chrome, modals on the live backdrop). */
    fun invalidateLibraryLenses(reason: String) {
        if (lensFreezeActive) return
        logCapture(LensScope.LIBRARY, reason)
        trace("backdrop.invalidateAll") {
            invalidateWhere({ !it.lensScopeEntry })
        }
    }

    private fun invalidateWhere(predicate: (BatterySafeLiquidGlassView) -> Boolean) {
        val it = registeredGlassViews.iterator()
        while (it.hasNext()) {
            val view = it.next().get()
            if (view == null) {
                it.remove()
            } else if (predicate(view) && view.isAttachedToWindow && view.visibility == View.VISIBLE) {
                view.invalidate()
            }
        }
    }

    /** Refreshes the shared backdrop and a glass view transitioning from hidden to visible. */
    fun requestRevealRefresh(view: BatterySafeLiquidGlassView) {
        // Library/dock reveal only; NP-scope lenses refresh on NP key changes, never here.
        if (!isForeground || lensFreezeActive || view.lensScopeEntry) return
        backdropView?.invalidate()
        if (view.isAttachedToWindow && view.visibility == View.VISIBLE) {
            view.invalidate()
            view.postOnAnimation {
                if (isForeground && view.isAttachedToWindow && view.visibility == View.VISIBLE) {
                    view.invalidate()
                }
            }
        }
    }

    fun notifySceneChanged(reason: String = "notifyScene") {
        sceneDrawTick.intValue = sceneDrawTick.intValue + 1
        // Phase 6: while frozen, backdrop/lens redraws are suppressed (sheet motion still
        // redraws backdropContentView through Compose's own progress reads). The scene tick
        // still bumps so glass content re-evaluates without capturing.
        if (lensFreezeActive) return
        backdropView?.invalidate()
        // Phase 9 source-scoped: library lenses always; NP lenses only while an NP session
        // is active (entryLensSource armed) — theme/settings/song changes must recapture
        // the co-moving NP background too, library scroll must not touch NP lenses.
        invalidateLibraryLenses(reason)
        if (entryLensSource != null) invalidateEntryLenses(reason)
    }

    fun scheduleFrame2IfNeeded() {
        hostView.postOnAnimation {
            shaderHost.onFrame2ScheduledTick()
            frameVersion.intValue = frameVersion.intValue + 1
        }
    }

    fun dispose() {
        hostView.removeCallbacks(scrollIdleReset)
        registeredGlassViews.clear()
    }
}

@Immutable
data class GlassThemeEnv(
    val tokens: AppColorTokens,
    val appearance: GlassAppearance,
    val appearanceSnapshot: GlassAppearanceSnapshot,
    val reduceMotion: Boolean,
    val reduceTransparency: Boolean,
    val highContrast: Boolean,
)

val LocalGlassBackdrop = compositionLocalOf<GlassBackdropState?> { null }
val LocalGlassThemeEnv = compositionLocalOf<GlassThemeEnv?> { null }

internal fun backdropLumaEstimate(tokens: AppColorTokens): Double {
    val bg = tokens.backgroundArgb
    val r = ((bg shr 16) and 0xFF) / 255.0
    val g = ((bg shr 8) and 0xFF) / 255.0
    val b = (bg and 0xFF) / 255.0
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}
