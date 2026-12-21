package com.spike.glass.app.glass

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Velocity
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.optics.GlassAppearanceSnapshot
import com.spike.glass.design.tokens.AppColorTokens
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.GlassMatteTokens
import java.lang.ref.WeakReference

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

    private val scrollIdleReset = Runnable {
        if (scrollActive) {
            scrollActive = false
            invalidateAllGlassViews()
        }
    }

    val scrollInvalidator: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            if (consumed.x != 0f || consumed.y != 0f) {
                if (!scrollActive) {
                    scrollActive = true
                }
                hostView.removeCallbacks(scrollIdleReset)
                hostView.postDelayed(scrollIdleReset, 140L)
                notifySceneChanged()
            }
            return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            hostView.removeCallbacks(scrollIdleReset)
            if (scrollActive) {
                scrollActive = false
                invalidateAllGlassViews()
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

    fun beginAnimationMotion(): () -> Unit {
        var active = true
        activeMotionCount++
        invalidateAllGlassViews()
        return {
            if (active) {
                active = false
                activeMotionCount = (activeMotionCount - 1).coerceAtLeast(0)
                invalidateAllGlassViews()
            }
        }
    }

    fun updateForeground(foreground: Boolean) {
        if (isForeground != foreground) {
            isForeground = foreground
            if (!foreground) {
                hostView.removeCallbacks(scrollIdleReset)
                scrollActive = false
            }
            invalidateAllGlassViews()
        }
    }

    fun invalidateAllGlassViews() {
        val it = registeredGlassViews.iterator()
        while (it.hasNext()) {
            val view = it.next().get()
            if (view == null) {
                it.remove()
            } else if (view.isAttachedToWindow && view.visibility == View.VISIBLE) {
                view.invalidate()
            }
        }
    }

    /** Refreshes the shared backdrop and a glass view transitioning from hidden to visible. */
    fun requestRevealRefresh(view: BatterySafeLiquidGlassView) {
        if (!isForeground) return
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

    fun notifySceneChanged() {
        sceneDrawTick.intValue = sceneDrawTick.intValue + 1
        backdropView?.invalidate()
        invalidateAllGlassViews()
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

@Composable
fun rememberGlassBackdropState(
    shaderHost: HardwareShaderHost = remember { HardwareShaderHost() },
): GlassBackdropState {
    val frameVersion = remember { mutableIntStateOf(0) }
    val sceneDrawTick = remember { mutableIntStateOf(0) }
    val view = LocalView.current
    return remember(shaderHost, view) {
        GlassBackdropState(
            shaderHost = shaderHost,
            frameVersion = frameVersion,
            sceneDrawTick = sceneDrawTick,
            hostView = view,
        )
    }
}

internal fun tabIconColor(snapshot: GlassAppearanceSnapshot, selected: Boolean, accentColor: Color): Color {
    return if (selected) {
        accentColor
    } else if (snapshot.isDark) {
        Color(GlassMatteTokens.TAB_INK_DARK_ARGB).copy(alpha = 0.85f)
    } else {
        Color(GlassMatteTokens.TAB_INK_LIGHT_ARGB).copy(alpha = 0.85f)
    }
}

internal fun backdropLumaEstimate(tokens: AppColorTokens): Double {
    val bg = tokens.backgroundArgb
    val r = ((bg shr 16) and 0xFF) / 255.0
    val g = ((bg shr 8) and 0xFF) / 255.0
    val b = (bg and 0xFF) / 255.0
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

internal fun checkTouchTargetDp(sizeDp: Float): Float =
    sizeDp.coerceAtLeast(DesignTokens.MIN_TOUCH_TARGET_DP)
