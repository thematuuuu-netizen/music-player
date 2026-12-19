package com.spike.glass.app.ui

import android.content.Context
import android.content.SharedPreferences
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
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
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch

enum class SettingsSectionTab(val label: String) {
    ALL("All"),
    APPEARANCE("Appearance"),
    AUDIO("Audio & EQ"),
    ACCESSIBILITY("Accessibility"),
}

// ================================================================================================
// Floating Gradient Tuning Bubbles (completely outside Settings)
// Each real app gradient & ambient FX layer owns its own independent floating bubble/panel with:
//   - small explicit ON/OFF button (not a toggle switch)
//   - explicit Hide button
//   - precise +/- steppers with selectable step resolution (0.5% / 1% / 5%)
//   - generous spacing & multi-page hub/panels
//   - live QWEA0 backdrop refraction invalidation
// ================================================================================================

enum class GradientCategory(val label: String) {
    NOW_PLAYING("Now Playing"),
    AMBIENT_FX("Ambient FX"),
}

enum class GradientSectionId(
    val key: String,
    val label: String,
    val shortLabel: String,
    val category: GradientCategory,
    val defaultEnabled: Boolean,
    val defaultIntensity: Float,
    val defaultSpread: Float,
    val defaultCenterX: Float,
    val defaultCenterY: Float,
    val defaultAngleDeg: Float,
    val defaultHue: Float,
    val defaultSaturation: Float,
    val defaultSoftness: Float,
    val defaultBubbleX: Float,
    val defaultBubbleY: Float,
    val hasAngle: Boolean,
    val hasPosition: Boolean,
    val intensityLabel: String = "Intensity",
    val spreadLabel: String = "Spread",
    val softnessLabel: String = "Softness",
    val saturationLabel: String = "Saturation",
    val hueLabel: String = "Hue",
) {
    // --- Real Now Playing Gradients (NowPlaying.kt) ---
    NP_COVER_BG(
        key = "np_cover_bg",
        label = "NP Cover BG",
        shortLabel = "NP Cover",
        category = GradientCategory.NOW_PLAYING,
        defaultEnabled = true,
        defaultIntensity = 1.00f,
        defaultSpread = 0.50f,
        defaultCenterX = 0.50f,
        defaultCenterY = 0.50f,
        defaultAngleDeg = 90f,
        defaultHue = 220f,
        defaultSaturation = 0.00f,
        defaultSoftness = 0.74f,
        defaultBubbleX = 0.03f,
        defaultBubbleY = 0.14f,
        hasAngle = false,
        hasPosition = false,
        intensityLabel = "Strength",
        spreadLabel = "Mid Stop",
        softnessLabel = "Bottom Fade",
        saturationLabel = "Tint Mix",
        hueLabel = "Tint Hue",
    ),
    NP_COVERLESS_BG(
        key = "np_coverless_bg",
        label = "NP Coverless BG",
        shortLabel = "Coverless",
        category = GradientCategory.NOW_PLAYING,
        defaultEnabled = true,
        defaultIntensity = 1.00f,
        defaultSpread = 0.65f,
        defaultCenterX = 0.50f,
        defaultCenterY = 0.48f,
        defaultAngleDeg = 90f,
        defaultHue = 262f,
        defaultSaturation = 0.00f,
        defaultSoftness = 0.42f,
        defaultBubbleX = 0.03f,
        defaultBubbleY = 0.22f,
        hasAngle = false,
        hasPosition = true,
        intensityLabel = "Brightness",
        spreadLabel = "Bass Lift",
        softnessLabel = "Tint Softness",
        saturationLabel = "Tint Overlay",
        hueLabel = "Tint Hue",
    ),
    NP_COVERLESS_CARD(
        key = "np_coverless_card",
        label = "NP Art Card (Coverless)",
        shortLabel = "Art Card",
        category = GradientCategory.NOW_PLAYING,
        defaultEnabled = true,
        defaultIntensity = 1.00f,
        defaultSpread = 0.70f,
        defaultCenterX = 0.50f,
        defaultCenterY = 0.50f,
        defaultAngleDeg = 135f,
        defaultHue = 212f,
        defaultSaturation = 0.00f,
        defaultSoftness = 0.48f,
        defaultBubbleX = 0.03f,
        defaultBubbleY = 0.30f,
        hasAngle = false,
        hasPosition = true,
        intensityLabel = "Brightness",
        spreadLabel = "Bass Lift",
        softnessLabel = "Tint Softness",
        saturationLabel = "Tint Overlay",
        hueLabel = "Tint Hue",
    ),
    NP_LYRICS_BG(
        key = "np_lyrics_bg",
        label = "NP Lyrics BG",
        shortLabel = "Lyrics BG",
        category = GradientCategory.NOW_PLAYING,
        defaultEnabled = true,
        defaultIntensity = 1.00f,
        defaultSpread = 0.65f,
        defaultCenterX = 0.50f,
        defaultCenterY = 0.50f,
        defaultAngleDeg = 90f,
        defaultHue = 240f,
        defaultSaturation = 0.00f,
        defaultSoftness = 0.45f,
        defaultBubbleX = 0.03f,
        defaultBubbleY = 0.38f,
        hasAngle = false,
        hasPosition = true,
        intensityLabel = "Brightness",
        spreadLabel = "Bass Lift",
        softnessLabel = "Tint Softness",
        saturationLabel = "Tint Overlay",
        hueLabel = "Tint Hue",
    ),
    NP_TOP_SCRIM(
        key = "np_top_scrim",
        label = "NP Top Scrim",
        shortLabel = "Top Scrim",
        category = GradientCategory.NOW_PLAYING,
        defaultEnabled = true,
        defaultIntensity = 0.42f,
        defaultSpread = 0.50f,
        defaultCenterX = 0.50f,
        defaultCenterY = 0.00f,
        defaultAngleDeg = 90f,
        defaultHue = 220f,
        defaultSaturation = 0.00f,
        defaultSoftness = 0.55f,
        defaultBubbleX = 0.03f,
        defaultBubbleY = 0.46f,
        hasAngle = false,
        hasPosition = false,
        intensityLabel = "Opacity",
        spreadLabel = "Height",
        softnessLabel = "Falloff",
        saturationLabel = "Tint Mix",
        hueLabel = "Tint Hue",
    ),
    NP_BOTTOM_SCRIM(
        key = "np_bottom_scrim",
        label = "NP Bottom Scrim",
        shortLabel = "Bot Scrim",
        category = GradientCategory.NOW_PLAYING,
        defaultEnabled = true,
        defaultIntensity = 0.48f,
        defaultSpread = 0.50f,
        defaultCenterX = 0.50f,
        defaultCenterY = 1.00f,
        defaultAngleDeg = 270f,
        defaultHue = 220f,
        defaultSaturation = 0.00f,
        defaultSoftness = 0.55f,
        defaultBubbleX = 0.03f,
        defaultBubbleY = 0.54f,
        hasAngle = false,
        hasPosition = false,
        intensityLabel = "Opacity",
        spreadLabel = "Height",
        softnessLabel = "Falloff",
        saturationLabel = "Tint Mix",
        hueLabel = "Tint Hue",
    ),
    NP_CAPSULE(
        key = "np_capsule",
        label = "NP Capsule Gradient",
        shortLabel = "Capsule",
        category = GradientCategory.NOW_PLAYING,
        defaultEnabled = false,
        defaultIntensity = 0.22f,
        defaultSpread = 0.85f,
        defaultCenterX = 0.50f,
        defaultCenterY = 0.50f,
        defaultAngleDeg = 135f,
        defaultHue = 212f,
        defaultSaturation = 0.38f,
        defaultSoftness = 0.72f,
        defaultBubbleX = 0.03f,
        defaultBubbleY = 0.62f,
        hasAngle = true,
        hasPosition = false,
        intensityLabel = "Opacity",
        spreadLabel = "Span",
        softnessLabel = "Sheen",
        saturationLabel = "Saturation",
        hueLabel = "Hue",
    ),

    // --- Ambient FX Backdrop Gradients (Chrome.kt) ---
    TOP_AMBIENT(
        key = "top_ambient",
        label = "Top Ambient",
        shortLabel = "Top FX",
        category = GradientCategory.AMBIENT_FX,
        defaultEnabled = false,
        defaultIntensity = 0.42f,
        defaultSpread = 0.72f,
        defaultCenterX = 0.50f,
        defaultCenterY = 0.00f,
        defaultAngleDeg = 90f,
        defaultHue = 214f,
        defaultSaturation = 0.74f,
        defaultSoftness = 0.85f,
        defaultBubbleX = 0.03f,
        defaultBubbleY = 0.16f,
        hasAngle = false,
        hasPosition = true,
    ),
    BOTTOM_AMBIENT(
        key = "bottom_ambient",
        label = "Bottom Glow",
        shortLabel = "Bottom FX",
        category = GradientCategory.AMBIENT_FX,
        defaultEnabled = false,
        defaultIntensity = 0.38f,
        defaultSpread = 0.78f,
        defaultCenterX = 0.50f,
        defaultCenterY = 1.00f,
        defaultAngleDeg = 270f,
        defaultHue = 282f,
        defaultSaturation = 0.68f,
        defaultSoftness = 0.88f,
        defaultBubbleX = 0.03f,
        defaultBubbleY = 0.25f,
        hasAngle = false,
        hasPosition = true,
    ),
    MID_GLOW(
        key = "mid_glow",
        label = "Center Spot",
        shortLabel = "Spot FX",
        category = GradientCategory.AMBIENT_FX,
        defaultEnabled = false,
        defaultIntensity = 0.30f,
        defaultSpread = 0.60f,
        defaultCenterX = 0.50f,
        defaultCenterY = 0.46f,
        defaultAngleDeg = 0f,
        defaultHue = 330f,
        defaultSaturation = 0.64f,
        defaultSoftness = 0.90f,
        defaultBubbleX = 0.03f,
        defaultBubbleY = 0.34f,
        hasAngle = false,
        hasPosition = true,
    ),
    COLOR_WASH(
        key = "color_wash",
        label = "Linear Wash",
        shortLabel = "Wash FX",
        category = GradientCategory.AMBIENT_FX,
        defaultEnabled = false,
        defaultIntensity = 0.24f,
        defaultSpread = 1.00f,
        defaultCenterX = 0.50f,
        defaultCenterY = 0.50f,
        defaultAngleDeg = 135f,
        defaultHue = 176f,
        defaultSaturation = 0.62f,
        defaultSoftness = 0.75f,
        defaultBubbleX = 0.03f,
        defaultBubbleY = 0.43f,
        hasAngle = true,
        hasPosition = false,
    ),
    EDGE_VIGNETTE(
        key = "edge_vignette",
        label = "Edge Vignette",
        shortLabel = "Vignette",
        category = GradientCategory.AMBIENT_FX,
        defaultEnabled = false,
        defaultIntensity = 0.36f,
        defaultSpread = 0.92f,
        defaultCenterX = 0.50f,
        defaultCenterY = 0.50f,
        defaultAngleDeg = 0f,
        defaultHue = 228f,
        defaultSaturation = 0.48f,
        defaultSoftness = 0.80f,
        defaultBubbleX = 0.03f,
        defaultBubbleY = 0.52f,
        hasAngle = false,
        hasPosition = true,
    );
}

data class GradientSectionConfig(
    val id: GradientSectionId,
    val enabled: Boolean,
    val intensity: Float,
    val spread: Float,
    val centerX: Float,
    val centerY: Float,
    val angleDeg: Float,
    val hue: Float,
    val saturation: Float,
    val softness: Float,
    val bubbleOpen: Boolean,
    val expanded: Boolean,
    val bubbleXFraction: Float,
    val bubbleYFraction: Float,
    val zOrder: Int,
) {
    companion object {
        fun defaultFor(id: GradientSectionId, zOrder: Int): GradientSectionConfig =
            GradientSectionConfig(
                id = id,
                enabled = id.defaultEnabled,
                intensity = id.defaultIntensity,
                spread = id.defaultSpread,
                centerX = id.defaultCenterX,
                centerY = id.defaultCenterY,
                angleDeg = id.defaultAngleDeg,
                hue = id.defaultHue,
                saturation = id.defaultSaturation,
                softness = id.defaultSoftness,
                bubbleOpen = false,
                expanded = false,
                bubbleXFraction = id.defaultBubbleX,
                bubbleYFraction = id.defaultBubbleY,
                zOrder = zOrder,
            )
    }
}

val LocalGradientTuningController = staticCompositionLocalOf<GradientTuningController?> { null }

internal fun normalizeHue(hue: Float): Float = ((hue % 360f) + 360f) % 360f

internal fun gradientSectionColor(
    cfg: GradientSectionConfig,
    isDark: Boolean,
    alphaOverride: Float? = null,
): Color {
    val value = if (isDark) 0.90f else 0.78f
    val a = (alphaOverride ?: cfg.intensity).coerceIn(0f, 1f)
    return Color.hsv(
        hue = normalizeHue(cfg.hue),
        saturation = cfg.saturation.coerceIn(0f, 1f),
        value = value,
        alpha = a,
    )
}

private val GRADIENT_PRESET_HUES = listOf(
    208f, // Sky
    238f, // Indigo
    280f, // Violet
    330f, // Rose
    12f,  // Coral
    38f,  // Amber
    158f, // Mint
    186f, // Cyan
)

private val GRADIENT_STEP_OPTIONS = listOf(0.005f, 0.01f, 0.05f)

@Stable
class GradientTuningController(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val sectionsMap = mutableStateMapOf<GradientSectionId, GradientSectionConfig>()
    private var nextZOrder = GradientSectionId.entries.size + 1
    private var activeInteractionCount by mutableIntStateOf(0)

    var renderVersion by mutableIntStateOf(0)
        private set

    var hubMenuOpen by mutableStateOf(false)
        private set

    var hubPageIndex by mutableIntStateOf(
        prefs.getInt(KEY_HUB_PAGE, 0).coerceIn(0, GradientCategory.entries.lastIndex),
    )
        private set

    var hubXFraction by mutableFloatStateOf(
        prefs.getFloat(KEY_HUB_X, DEFAULT_HUB_X).coerceIn(0f, 1f),
    )
        private set

    var hubYFraction by mutableFloatStateOf(
        prefs.getFloat(KEY_HUB_Y, DEFAULT_HUB_Y).coerceIn(0f, 1f),
    )
        private set

    val isInteracting: Boolean
        get() = activeInteractionCount > 0

    val hasAnyEnabled: Boolean
        get() = GradientSectionId.entries.any { sectionsMap[it]?.enabled == true }

    val activeEnabledCount: Int
        get() = GradientSectionId.entries.count { sectionsMap[it]?.enabled == true }

    val openBubbleCount: Int
        get() = GradientSectionId.entries.count { sectionsMap[it]?.bubbleOpen == true }

    val hasExpandedPanel: Boolean
        get() = GradientSectionId.entries.any {
            val c = sectionsMap[it]
            c?.bubbleOpen == true && c.expanded
        }

    init {
        GradientSectionId.entries.forEachIndexed { idx, id ->
            val p = id.key
            val loaded = GradientSectionConfig(
                id = id,
                enabled = prefs.getBoolean("${p}_enabled", id.defaultEnabled),
                intensity = prefs.getFloat("${p}_intensity", id.defaultIntensity).coerceIn(0f, 1f),
                spread = prefs.getFloat("${p}_spread", id.defaultSpread).coerceIn(0.15f, 1.5f),
                centerX = prefs.getFloat("${p}_cx", id.defaultCenterX).coerceIn(0f, 1f),
                centerY = prefs.getFloat("${p}_cy", id.defaultCenterY).coerceIn(0f, 1f),
                angleDeg = normalizeHue(prefs.getFloat("${p}_angle", id.defaultAngleDeg)),
                hue = normalizeHue(prefs.getFloat("${p}_hue", id.defaultHue)),
                saturation = prefs.getFloat("${p}_sat", id.defaultSaturation).coerceIn(0f, 1f),
                softness = prefs.getFloat("${p}_soft", id.defaultSoftness).coerceIn(0.1f, 1f),
                bubbleOpen = prefs.getBoolean("${p}_open", false),
                expanded = prefs.getBoolean("${p}_exp", false),
                bubbleXFraction = prefs.getFloat("${p}_bx", id.defaultBubbleX).coerceIn(0f, 1f),
                bubbleYFraction = prefs.getFloat("${p}_by", id.defaultBubbleY).coerceIn(0f, 1f),
                zOrder = idx + 1,
            )
            sectionsMap[id] = loaded
        }
    }

    fun configOf(id: GradientSectionId): GradientSectionConfig =
        sectionsMap[id] ?: GradientSectionConfig.defaultFor(id, 1)

    fun allConfigs(): List<GradientSectionConfig> =
        GradientSectionId.entries.map { configOf(it) }

    fun configsForCategory(category: GradientCategory): List<GradientSectionConfig> =
        GradientSectionId.entries.filter { it.category == category }.map { configOf(it) }

    fun setHubPage(index: Int) {
        val clamped = index.coerceIn(0, GradientCategory.entries.lastIndex)
        if (clamped == hubPageIndex) return
        hubPageIndex = clamped
        prefs.edit().putInt(KEY_HUB_PAGE, clamped).apply()
    }

    fun beginInteraction() {
        activeInteractionCount++
    }

    fun endInteraction() {
        activeInteractionCount = (activeInteractionCount - 1).coerceAtLeast(0)
    }

    fun toggleHubMenu() {
        hubMenuOpen = !hubMenuOpen
    }

    fun closeHubMenu() {
        hubMenuOpen = false
    }

    fun setHubPosition(xFraction: Float, yFraction: Float, persist: Boolean) {
        hubXFraction = xFraction.coerceIn(0f, 1f)
        hubYFraction = yFraction.coerceIn(0f, 1f)
        if (persist) persistHubPosition()
    }

    fun persistHubPosition() {
        prefs.edit()
            .putFloat(KEY_HUB_X, hubXFraction)
            .putFloat(KEY_HUB_Y, hubYFraction)
            .apply()
    }

    fun bringToFront(id: GradientSectionId) {
        val current = configOf(id)
        if (current.zOrder < nextZOrder - 1) {
            sectionsMap[id] = current.copy(zOrder = nextZOrder++)
        }
    }

    fun setSectionEnabled(id: GradientSectionId, enabled: Boolean) {
        updateSection(id, affectsRender = true, persist = true) { it.copy(enabled = enabled) }
    }

    fun toggleSectionBubble(id: GradientSectionId) {
        val cur = configOf(id)
        if (cur.bubbleOpen) {
            closeSectionBubble(id)
        } else {
            openSectionBubble(id, expanded = false)
        }
    }

    fun openSectionBubble(id: GradientSectionId, expanded: Boolean = false) {
        updateSection(id, affectsRender = false, persist = true) {
            it.copy(
                bubbleOpen = true,
                expanded = expanded,
                zOrder = nextZOrder++,
            )
        }
    }

    fun closeSectionBubble(id: GradientSectionId) {
        updateSection(id, affectsRender = false, persist = true) {
            it.copy(bubbleOpen = false, expanded = false)
        }
    }

    fun setSectionExpanded(id: GradientSectionId, expanded: Boolean) {
        updateSection(id, affectsRender = false, persist = true) {
            it.copy(
                bubbleOpen = true,
                expanded = expanded,
                zOrder = if (expanded) nextZOrder++ else it.zOrder,
            )
        }
    }

    fun collapseTopExpandedPanel() {
        val top = allConfigs()
            .filter { it.bubbleOpen && it.expanded }
            .maxByOrNull { it.zOrder }
            ?: return
        setSectionExpanded(top.id, false)
    }

    fun openAllBubblesCollapsed() {
        val editor = prefs.edit()
        GradientSectionId.entries.forEach { id ->
            val cur = configOf(id)
            val next = cur.copy(bubbleOpen = true, expanded = false, zOrder = nextZOrder++)
            sectionsMap[id] = next
            writeSectionToEditor(editor, next)
        }
        editor.apply()
    }

    fun openPageBubblesCollapsed(category: GradientCategory) {
        val editor = prefs.edit()
        GradientSectionId.entries.filter { it.category == category }.forEach { id ->
            val cur = configOf(id)
            val next = cur.copy(bubbleOpen = true, expanded = false, zOrder = nextZOrder++)
            sectionsMap[id] = next
            writeSectionToEditor(editor, next)
        }
        editor.apply()
    }

    fun closeAllBubbles() {
        val editor = prefs.edit()
        GradientSectionId.entries.forEach { id ->
            val cur = configOf(id)
            val next = cur.copy(bubbleOpen = false, expanded = false)
            sectionsMap[id] = next
            writeSectionToEditor(editor, next)
        }
        editor.apply()
    }

    fun setBubblePosition(
        id: GradientSectionId,
        xFraction: Float,
        yFraction: Float,
        persist: Boolean,
    ) {
        updateSection(id, affectsRender = false, persist = persist) {
            it.copy(
                bubbleXFraction = xFraction.coerceIn(0f, 1f),
                bubbleYFraction = yFraction.coerceIn(0f, 1f),
            )
        }
    }

    fun updateParameters(
        id: GradientSectionId,
        persist: Boolean = false,
        transform: (GradientSectionConfig) -> GradientSectionConfig,
    ) {
        updateSection(id, affectsRender = true, persist = persist, transform = transform)
    }

    fun persistSection(id: GradientSectionId) {
        val cfg = configOf(id)
        prefs.edit().also { writeSectionToEditor(it, cfg) }.apply()
    }

    fun resetSectionParameters(id: GradientSectionId) {
        updateSection(id, affectsRender = true, persist = true) { cur ->
            GradientSectionConfig.defaultFor(id, cur.zOrder).copy(
                enabled = cur.enabled,
                bubbleOpen = cur.bubbleOpen,
                expanded = cur.expanded,
                bubbleXFraction = cur.bubbleXFraction,
                bubbleYFraction = cur.bubbleYFraction,
            )
        }
    }

    fun resetPageSections(category: GradientCategory) {
        val editor = prefs.edit()
        GradientSectionId.entries.filter { it.category == category }.forEachIndexed { idx, id ->
            val cur = configOf(id)
            val next = GradientSectionConfig.defaultFor(id, idx + 1).copy(
                bubbleOpen = cur.bubbleOpen,
                expanded = false,
                bubbleXFraction = id.defaultBubbleX,
                bubbleYFraction = id.defaultBubbleY,
            )
            sectionsMap[id] = next
            writeSectionToEditor(editor, next)
        }
        editor.apply()
        renderVersion++
    }

    fun resetAllSections() {
        val editor = prefs.edit()
        GradientSectionId.entries.forEachIndexed { idx, id ->
            val cur = configOf(id)
            val next = GradientSectionConfig.defaultFor(id, idx + 1).copy(
                bubbleOpen = cur.bubbleOpen,
                expanded = false,
                bubbleXFraction = id.defaultBubbleX,
                bubbleYFraction = id.defaultBubbleY,
            )
            sectionsMap[id] = next
            writeSectionToEditor(editor, next)
        }
        editor.apply()
        renderVersion++
    }

    private fun updateSection(
        id: GradientSectionId,
        affectsRender: Boolean,
        persist: Boolean,
        transform: (GradientSectionConfig) -> GradientSectionConfig,
    ) {
        val current = configOf(id)
        val next = transform(current).let {
            it.copy(
                intensity = it.intensity.coerceIn(0f, 1f),
                spread = it.spread.coerceIn(0.15f, 1.5f),
                centerX = it.centerX.coerceIn(0f, 1f),
                centerY = it.centerY.coerceIn(0f, 1f),
                angleDeg = normalizeHue(it.angleDeg),
                hue = normalizeHue(it.hue),
                saturation = it.saturation.coerceIn(0f, 1f),
                softness = it.softness.coerceIn(0.1f, 1f),
                bubbleXFraction = it.bubbleXFraction.coerceIn(0f, 1f),
                bubbleYFraction = it.bubbleYFraction.coerceIn(0f, 1f),
            )
        }
        if (next == current) return
        sectionsMap[id] = next
        if (affectsRender) renderVersion++
        if (persist) {
            prefs.edit().also { writeSectionToEditor(it, next) }.apply()
        }
    }

    private fun writeSectionToEditor(editor: SharedPreferences.Editor, cfg: GradientSectionConfig) {
        val p = cfg.id.key
        editor
            .putBoolean("${p}_enabled", cfg.enabled)
            .putFloat("${p}_intensity", cfg.intensity)
            .putFloat("${p}_spread", cfg.spread)
            .putFloat("${p}_cx", cfg.centerX)
            .putFloat("${p}_cy", cfg.centerY)
            .putFloat("${p}_angle", cfg.angleDeg)
            .putFloat("${p}_hue", cfg.hue)
            .putFloat("${p}_sat", cfg.saturation)
            .putFloat("${p}_soft", cfg.softness)
            .putBoolean("${p}_open", cfg.bubbleOpen)
            .putBoolean("${p}_exp", cfg.expanded)
            .putFloat("${p}_bx", cfg.bubbleXFraction)
            .putFloat("${p}_by", cfg.bubbleYFraction)
    }

    companion object {
        private const val PREFS_NAME = "spike_glass_gradient_tuning_v1"
        private const val KEY_HUB_X = "hub_x"
        private const val KEY_HUB_Y = "hub_y"
        private const val KEY_HUB_PAGE = "hub_page"
        private const val DEFAULT_HUB_X = 1.0f
        private const val DEFAULT_HUB_Y = 0.14f
    }
}

/**
 * Renders every enabled Ambient FX gradient section directly onto `backdropContentView`.
 * Real Now Playing gradients are rendered strictly inside `NowPlaying.kt`.
 * Pure non-interactive `Canvas` so touches pass straight through and QWEA0 glass refracts it live.
 */
@Composable
fun GradientTuningBackdropLayer(
    controller: GradientTuningController,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val backdrop = LocalGlassBackdrop.current
    val versionRead = controller.renderVersion
    LaunchedEffect(backdrop, versionRead) {
        backdrop?.invalidateAllGlassViews()
    }

    val activeConfigs = controller.configsForCategory(GradientCategory.AMBIENT_FX)
        .filter { it.enabled && it.intensity > 0.004f }
    if (activeConfigs.isEmpty()) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        activeConfigs.forEach { cfg ->
            when (cfg.id) {
                GradientSectionId.TOP_AMBIENT -> {
                    val cx = w * cfg.centerX
                    val cy = h * cfg.centerY
                    val radius = (max(w, h) * 0.72f * cfg.spread).coerceAtLeast(1f)
                    val midStop = (0.35f + cfg.softness * 0.35f).coerceIn(0.15f, 0.90f)
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0f to gradientSectionColor(cfg, isDark, cfg.intensity),
                                midStop to gradientSectionColor(cfg, isDark, cfg.intensity * (0.36f + cfg.softness * 0.22f)),
                                1f to gradientSectionColor(cfg, isDark, 0f),
                            ),
                            center = Offset(cx, cy),
                            radius = radius,
                        ),
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to gradientSectionColor(cfg, isDark, cfg.intensity * 0.32f),
                                (0.28f * cfg.spread).coerceIn(0.12f, 0.65f) to gradientSectionColor(cfg, isDark, 0f),
                            ),
                        ),
                    )
                }

                GradientSectionId.BOTTOM_AMBIENT -> {
                    val cx = w * cfg.centerX
                    val cy = h * cfg.centerY
                    val radius = (max(w, h) * 0.76f * cfg.spread).coerceAtLeast(1f)
                    val midStop = (0.35f + cfg.softness * 0.35f).coerceIn(0.15f, 0.90f)
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0f to gradientSectionColor(cfg, isDark, cfg.intensity),
                                midStop to gradientSectionColor(cfg, isDark, cfg.intensity * (0.36f + cfg.softness * 0.22f)),
                                1f to gradientSectionColor(cfg, isDark, 0f),
                            ),
                            center = Offset(cx, cy),
                            radius = radius,
                        ),
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                (1f - 0.30f * cfg.spread).coerceIn(0.35f, 0.88f) to gradientSectionColor(cfg, isDark, 0f),
                                1f to gradientSectionColor(cfg, isDark, cfg.intensity * 0.30f),
                            ),
                        ),
                    )
                }

                GradientSectionId.MID_GLOW -> {
                    val cx = w * cfg.centerX
                    val cy = h * cfg.centerY
                    val radius = (max(w, h) * 0.60f * cfg.spread).coerceAtLeast(1f)
                    val mid1 = (0.28f + cfg.softness * 0.22f).coerceIn(0.12f, 0.62f)
                    val mid2 = (0.62f + cfg.softness * 0.20f).coerceIn(mid1 + 0.06f, 0.95f)
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0f to gradientSectionColor(cfg, isDark, cfg.intensity),
                                mid1 to gradientSectionColor(cfg, isDark, cfg.intensity * (0.48f + cfg.softness * 0.16f)),
                                mid2 to gradientSectionColor(cfg, isDark, cfg.intensity * 0.16f * cfg.softness),
                                1f to gradientSectionColor(cfg, isDark, 0f),
                            ),
                            center = Offset(cx, cy),
                            radius = radius,
                        ),
                    )
                }

                GradientSectionId.COLOR_WASH -> {
                    val rad = cfg.angleDeg.toDouble() * PI / 180.0
                    val dx = cos(rad).toFloat()
                    val dy = sin(rad).toFloat()
                    val halfDiag = sqrt(w * w + h * h) * 0.5f * cfg.spread.coerceAtLeast(0.2f)
                    val center = Offset(w * 0.5f, h * 0.5f)
                    val start = Offset(center.x - dx * halfDiag, center.y - dy * halfDiag)
                    val end = Offset(center.x + dx * halfDiag, center.y + dy * halfDiag)
                    val midStop = (0.34f + cfg.softness * 0.36f).coerceIn(0.15f, 0.88f)
                    drawRect(
                        brush = Brush.linearGradient(
                            colorStops = arrayOf(
                                0f to gradientSectionColor(cfg, isDark, cfg.intensity),
                                midStop to gradientSectionColor(cfg, isDark, cfg.intensity * (0.32f + cfg.softness * 0.20f)),
                                1f to gradientSectionColor(cfg, isDark, 0f),
                            ),
                            start = start,
                            end = end,
                        ),
                    )
                }

                GradientSectionId.EDGE_VIGNETTE -> {
                    val cx = w * cfg.centerX
                    val cy = h * cfg.centerY
                    val maxCornerDist = maxOf(
                        hypot(cx, cy),
                        hypot(w - cx, cy),
                        hypot(cx, h - cy),
                        hypot(w - cx, h - cy),
                    ).coerceAtLeast(1f)
                    val innerClear = (0.14f + cfg.spread * 0.46f).coerceIn(0.05f, 0.82f)
                    val midStop = (innerClear + (1f - innerClear) * (0.40f + (1f - cfg.softness) * 0.30f))
                        .coerceIn(innerClear + 0.03f, 0.98f)
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0f to gradientSectionColor(cfg, isDark, 0f),
                                innerClear to gradientSectionColor(cfg, isDark, 0f),
                                midStop to gradientSectionColor(cfg, isDark, cfg.intensity * (0.36f + cfg.softness * 0.14f)),
                                1f to gradientSectionColor(cfg, isDark, cfg.intensity),
                            ),
                            center = Offset(cx, cy),
                            radius = maxCornerDist,
                        ),
                    )
                }

                else -> Unit
            }
        }
    }
}

/**
 * Non-blocking overlay hosting:
 *  - A compact draggable floating `FX` hub pill with multi-page section picker.
 *  - One independent floating bubble or expanded multi-page tuning panel per open gradient section.
 */
@Composable
fun GradientTuningBubblesOverlay(
    controller: GradientTuningController,
    isDark: Boolean,
    tokens: AppColorTokens,
    showHubPill: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val openConfigs = controller.allConfigs()
        .filter { it.bubbleOpen }
        .sortedBy { it.zOrder }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        val density = LocalDensity.current
        val padPx = with(density) { 10.dp.toPx() }
        val containerW = constraints.maxWidth.toFloat()
        val containerH = constraints.maxHeight.toFloat()

        openConfigs.forEach { cfg ->
            GradientFloatingSectionItem(
                config = cfg,
                controller = controller,
                isDark = isDark,
                tokens = tokens,
                containerWidthPx = containerW,
                containerHeightPx = containerH,
                edgePadPx = padPx,
                modifier = Modifier.zIndex(cfg.zOrder.toFloat()),
            )
        }

        if (showHubPill) {
            GradientHubLauncher(
                controller = controller,
                isDark = isDark,
                tokens = tokens,
                containerWidthPx = containerW,
                containerHeightPx = containerH,
                edgePadPx = padPx,
                modifier = Modifier.zIndex(10000f),
            )
        }
    }
}

@Composable
private fun GradientPowerButton(
    enabled: Boolean,
    swatch: Color,
    isDark: Boolean,
    textSecondary: Color,
    subtleBg: Color,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val font = LocalAppFontFamily.current
    val bg = if (enabled) swatch.copy(alpha = if (isDark) 0.28f else 0.18f) else subtleBg
    val borderColor = if (enabled) swatch.copy(alpha = 0.85f) else textSecondary.copy(alpha = 0.30f)
    val labelColor = if (enabled) (if (isDark) Color.White else swatch) else textSecondary

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(24.dp)
            .widthIn(min = 36.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(7.dp))
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp),
    ) {
        BasicText(
            text = if (enabled) "ON" else "OFF",
            maxLines = 1,
            style = TextStyle(
                fontFamily = font,
                color = labelColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

@Composable
private fun GradientHubLauncher(
    controller: GradientTuningController,
    isDark: Boolean,
    tokens: AppColorTokens,
    containerWidthPx: Float,
    containerHeightPx: Float,
    edgePadPx: Float,
    modifier: Modifier = Modifier,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb).copy(alpha = if (isDark) 0.95f else 0.97f)
    val cardSubtle = Color(tokens.surfaceArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val divider = Color(tokens.dividerArgb)

    var anchorSize by remember { mutableStateOf(IntSize.Zero) }
    val availW = (containerWidthPx - anchorSize.width - edgePadPx * 2f).coerceAtLeast(0f)
    val availH = (containerHeightPx - anchorSize.height - edgePadPx * 2f).coerceAtLeast(0f)
    val offsetX = (edgePadPx + controller.hubXFraction * availW).roundToInt()
    val offsetY = (edgePadPx + controller.hubYFraction * availH).roundToInt()

    val latestAvailW by rememberUpdatedState(availW)
    val latestAvailH by rememberUpdatedState(availH)

    val allConfigs = controller.allConfigs()
    val enabledConfigs = allConfigs.filter { it.enabled }
    val expandLeft = controller.hubXFraction > 0.45f
    val expandUp = controller.hubYFraction > 0.62f

    Column(
        horizontalAlignment = if (expandLeft) Alignment.End else Alignment.Start,
        modifier = modifier
            .offset { IntOffset(offsetX, offsetY) }
            .onSizeChanged { anchorSize = it },
    ) {
        if (expandUp && controller.hubMenuOpen) {
            GradientHubStripCard(
                controller = controller,
                isDark = isDark,
                tokens = tokens,
                surface = surface,
                cardSubtle = cardSubtle,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                accent = accent,
                onAccent = onAccent,
                divider = divider,
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier
                .shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.40f else 0.16f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.46f else 0.22f),
                )
                .clip(CircleShape)
                .background(surface)
                .border(
                    width = 1.dp,
                    color = if (controller.hubMenuOpen || enabledConfigs.isNotEmpty()) accent.copy(alpha = 0.55f) else divider,
                    shape = CircleShape,
                )
                .pointerInput(controller) {
                    detectDragGestures(
                        onDragStart = { controller.beginInteraction() },
                        onDragEnd = {
                            controller.persistHubPosition()
                            controller.endInteraction()
                        },
                        onDragCancel = {
                            controller.persistHubPosition()
                            controller.endInteraction()
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        val maxW = latestAvailW
                        val maxH = latestAvailH
                        val nextX = if (maxW > 1f) {
                            ((controller.hubXFraction * maxW + dragAmount.x) / maxW).coerceIn(0f, 1f)
                        } else {
                            controller.hubXFraction
                        }
                        val nextY = if (maxH > 1f) {
                            ((controller.hubYFraction * maxH + dragAmount.y) / maxH).coerceIn(0f, 1f)
                        } else {
                            controller.hubYFraction
                        }
                        controller.setHubPosition(nextX, nextY, persist = false)
                    }
                }
                .clickable { controller.toggleHubMenu() }
                .padding(horizontal = 13.dp, vertical = 9.dp),
        ) {
            Canvas(modifier = Modifier.size(12.dp)) {
                val stroke = 1.7.dp.toPx()
                drawCircle(
                    color = textSecondary,
                    radius = size.minDimension * 0.44f,
                    style = Stroke(width = stroke),
                )
                drawCircle(
                    color = if (enabledConfigs.isNotEmpty()) accent else textSecondary,
                    radius = size.minDimension * 0.18f,
                )
            }
            BasicText(
                text = "FX ${enabledConfigs.size}",
                maxLines = 1,
                style = TextStyle(
                    fontFamily = font,
                    color = textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }

        if (!expandUp && controller.hubMenuOpen) {
            Spacer(modifier = Modifier.height(10.dp))
            GradientHubStripCard(
                controller = controller,
                isDark = isDark,
                tokens = tokens,
                surface = surface,
                cardSubtle = cardSubtle,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                accent = accent,
                onAccent = onAccent,
                divider = divider,
            )
        }
    }
}

@Composable
private fun GradientHubStripCard(
    controller: GradientTuningController,
    isDark: Boolean,
    tokens: AppColorTokens,
    surface: Color,
    cardSubtle: Color,
    textPrimary: Color,
    textSecondary: Color,
    accent: Color,
    onAccent: Color,
    divider: Color,
) {
    val font = LocalAppFontFamily.current
    val categories = GradientCategory.entries
    val pageIdx = controller.hubPageIndex.coerceIn(0, categories.lastIndex)
    val currentCategory = categories[pageIdx]
    val pageConfigs = controller.configsForCategory(currentCategory)
    val subtle = Color(tokens.surfaceSubtleArgb)

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .width(288.dp)
            .shadow(
                elevation = 14.dp,
                shape = RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp),
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.46f else 0.18f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.54f else 0.24f),
            )
            .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
            .background(surface)
            .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
            .padding(14.dp),
    ) {
        // Header with page count & Hide button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            BasicText(
                text = "Gradients",
                style = TextStyle(
                    fontFamily = font,
                    color = textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = "${pageIdx + 1}/${categories.size}",
                style = TextStyle(
                    fontFamily = font,
                    color = textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
            MiniBubbleActionChip(
                label = "Hide",
                container = cardSubtle,
                contentColor = textSecondary,
                onClick = { controller.closeHubMenu() },
            )
        }

        // Multi-page category switcher
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            categories.forEachIndexed { idx, cat ->
                val selected = idx == pageIdx
                MiniBubbleActionChip(
                    label = cat.label,
                    container = if (selected) accent else cardSubtle,
                    contentColor = if (selected) onAccent else textSecondary,
                    modifier = Modifier.weight(1f),
                    onClick = { controller.setHubPage(idx) },
                )
            }
        }

        // Gradient rows for the active page
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            pageConfigs.forEach { cfg ->
                val swatch = gradientSectionColor(cfg, isDark, 1f).let {
                    if (cfg.saturation < 0.05f) accent else it
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (cfg.bubbleOpen) accent.copy(alpha = if (isDark) 0.16f else 0.09f)
                            else cardSubtle,
                        )
                        .border(
                            width = 1.dp,
                            color = if (cfg.bubbleOpen) accent.copy(alpha = 0.42f) else Color.Transparent,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { controller.toggleSectionBubble(cfg.id) }
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                ) {
                    GradientPowerButton(
                        enabled = cfg.enabled,
                        swatch = swatch,
                        isDark = isDark,
                        textSecondary = textSecondary,
                        subtleBg = subtle,
                        contentDescription = "Turn ${cfg.id.label} ${if (cfg.enabled) "off" else "on"}",
                        onClick = { controller.setSectionEnabled(cfg.id, !cfg.enabled) },
                    )
                    BasicText(
                        text = cfg.id.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = font,
                            color = textPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (cfg.bubbleOpen) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    BasicText(
                        text = if (cfg.bubbleOpen) "Hide" else "Tune",
                        style = TextStyle(
                            fontFamily = font,
                            color = if (cfg.bubbleOpen) accent else textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }

        // Page navigation & batch controls
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            MiniBubbleActionChip(
                label = "Show Pg",
                container = accent,
                contentColor = onAccent,
                modifier = Modifier.weight(1f),
                onClick = { controller.openPageBubblesCollapsed(currentCategory) },
            )
            MiniBubbleActionChip(
                label = "Hide All",
                container = cardSubtle,
                contentColor = textPrimary,
                modifier = Modifier.weight(1f),
                onClick = { controller.closeAllBubbles() },
            )
            MiniBubbleActionChip(
                label = "Reset Pg",
                container = cardSubtle,
                contentColor = textSecondary,
                modifier = Modifier.weight(1f),
                onClick = { controller.resetPageSections(currentCategory) },
            )
        }
    }
}

@Composable
private fun GradientFloatingSectionItem(
    config: GradientSectionConfig,
    controller: GradientTuningController,
    isDark: Boolean,
    tokens: AppColorTokens,
    containerWidthPx: Float,
    containerHeightPx: Float,
    edgePadPx: Float,
    modifier: Modifier = Modifier,
) {
    var itemSize by remember { mutableStateOf(IntSize.Zero) }
    val availW = (containerWidthPx - itemSize.width - edgePadPx * 2f).coerceAtLeast(0f)
    val availH = (containerHeightPx - itemSize.height - edgePadPx * 2f).coerceAtLeast(0f)
    val offsetX = (edgePadPx + config.bubbleXFraction * availW).roundToInt()
    val offsetY = (edgePadPx + config.bubbleYFraction * availH).roundToInt()

    val latestConfig by rememberUpdatedState(config)
    val latestAvailW by rememberUpdatedState(availW)
    val latestAvailH by rememberUpdatedState(availH)

    val onDragStart = {
        controller.bringToFront(config.id)
        controller.beginInteraction()
    }
    val onDragEndOrCancel = {
        controller.persistSection(config.id)
        controller.endInteraction()
    }
    val onDragDelta: (Offset) -> Unit = { dragAmount ->
        val maxW = latestAvailW
        val maxH = latestAvailH
        val cur = latestConfig
        val nextX = if (maxW > 1f) {
            ((cur.bubbleXFraction * maxW + dragAmount.x) / maxW).coerceIn(0f, 1f)
        } else {
            cur.bubbleXFraction
        }
        val nextY = if (maxH > 1f) {
            ((cur.bubbleYFraction * maxH + dragAmount.y) / maxH).coerceIn(0f, 1f)
        } else {
            cur.bubbleYFraction
        }
        controller.setBubblePosition(config.id, nextX, nextY, persist = false)
    }

    val boxModifier = modifier
        .offset { IntOffset(offsetX, offsetY) }
        .onSizeChanged { itemSize = it }

    if (!config.expanded) {
        GradientCollapsedBubble(
            config = config,
            isDark = isDark,
            tokens = tokens,
            onDragStart = onDragStart,
            onDragDelta = onDragDelta,
            onDragEndOrCancel = onDragEndOrCancel,
            onExpand = { controller.setSectionExpanded(config.id, true) },
            onToggleEnabled = {
                controller.bringToFront(config.id)
                controller.setSectionEnabled(config.id, !config.enabled)
            },
            onHide = { controller.closeSectionBubble(config.id) },
            modifier = boxModifier,
        )
    } else {
        val density = LocalDensity.current
        val maxPanelWidthDp = with(density) { (containerWidthPx - edgePadPx * 2f).coerceAtLeast(220f).toDp() }
        val maxPanelHeightDp = with(density) { (containerHeightPx - edgePadPx * 2f).coerceAtLeast(240f).toDp() }
        GradientExpandedPanel(
            config = config,
            controller = controller,
            isDark = isDark,
            tokens = tokens,
            maxWidthDp = minOf(312.dp, maxPanelWidthDp),
            maxHeightDp = minOf(520.dp, maxPanelHeightDp),
            onDragStart = onDragStart,
            onDragDelta = onDragDelta,
            onDragEndOrCancel = onDragEndOrCancel,
            onMinimize = { controller.setSectionExpanded(config.id, false) },
            onHide = { controller.closeSectionBubble(config.id) },
            modifier = boxModifier,
        )
    }
}

@Composable
private fun GradientCollapsedBubble(
    config: GradientSectionConfig,
    isDark: Boolean,
    tokens: AppColorTokens,
    onDragStart: () -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragEndOrCancel: () -> Unit,
    onExpand: () -> Unit,
    onToggleEnabled: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb).copy(alpha = if (isDark) 0.94f else 0.97f)
    val subtle = Color(tokens.surfaceSubtleArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val divider = Color(tokens.dividerArgb)
    val accent = Color(tokens.accentArgb)
    val swatch = gradientSectionColor(config, isDark, 1f).let {
        if (config.saturation < 0.05f) accent else it
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = modifier
            .shadow(
                elevation = 10.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.16f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.48f else 0.22f),
            )
            .clip(CircleShape)
            .background(surface)
            .border(
                width = if (config.enabled) 1.5.dp else 1.dp,
                color = if (config.enabled) swatch.copy(alpha = 0.72f) else divider,
                shape = CircleShape,
            )
            .pointerInput(config.id) {
                detectDragGestures(
                    onDragStart = { onDragStart() },
                    onDragEnd = onDragEndOrCancel,
                    onDragCancel = onDragEndOrCancel,
                ) { change, dragAmount ->
                    change.consume()
                    onDragDelta(dragAmount)
                }
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        GradientPowerButton(
            enabled = config.enabled,
            swatch = swatch,
            isDark = isDark,
            textSecondary = textSecondary,
            subtleBg = subtle,
            contentDescription = "Turn ${config.id.label} ${if (config.enabled) "off" else "on"}",
            onClick = onToggleEnabled,
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onExpand)
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            BasicText(
                text = config.id.shortLabel,
                maxLines = 1,
                style = TextStyle(
                    fontFamily = font,
                    color = if (config.enabled) textPrimary else textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = "${(config.intensity * 100f).roundToInt()}%",
                maxLines = 1,
                style = TextStyle(
                    fontFamily = font,
                    color = if (config.enabled) swatch else textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .height(24.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(subtle)
                .semantics {
                    role = Role.Button
                    contentDescription = "Hide ${config.id.label} bubble"
                }
                .clickable(onClick = onHide)
                .padding(horizontal = 7.dp),
        ) {
            BasicText(
                text = "Hide",
                maxLines = 1,
                style = TextStyle(
                    fontFamily = font,
                    color = textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}

@Composable
private fun GradientExpandedPanel(
    config: GradientSectionConfig,
    controller: GradientTuningController,
    isDark: Boolean,
    tokens: AppColorTokens,
    maxWidthDp: Dp,
    maxHeightDp: Dp,
    onDragStart: () -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragEndOrCancel: () -> Unit,
    onMinimize: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb).copy(alpha = if (isDark) 0.96f else 0.98f)
    val subtle = Color(tokens.surfaceSubtleArgb)
    val cardBg = Color(tokens.surfaceArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val divider = Color(tokens.dividerArgb)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val swatch = gradientSectionColor(config, isDark, 1f).let {
        if (config.saturation < 0.05f) accent else it
    }

    var pageIndex by remember(config.id) { mutableIntStateOf(0) } // 0 = Core, 1 = Color / Pos
    var stepAmount by remember(config.id) { mutableFloatStateOf(0.01f) } // 0.5% / 1% / 5%
    val degStep = if (stepAmount >= 0.05f) 5f else 1f

    val rainbowBrush = remember(isDark) {
        val v = if (isDark) 0.92f else 0.84f
        Brush.horizontalGradient(
            listOf(
                Color.hsv(0f, 0.88f, v),
                Color.hsv(60f, 0.88f, v),
                Color.hsv(120f, 0.88f, v),
                Color.hsv(180f, 0.88f, v),
                Color.hsv(240f, 0.88f, v),
                Color.hsv(300f, 0.88f, v),
                Color.hsv(359f, 0.88f, v),
            ),
        )
    }

    val satBrush = remember(config.hue, isDark) {
        val v = if (isDark) 0.90f else 0.78f
        val h = normalizeHue(config.hue)
        Brush.horizontalGradient(
            listOf(
                Color.hsv(h, 0f, v),
                Color.hsv(h, 1f, v),
            ),
        )
    }

    fun formatPct(value: Float): String =
        if (stepAmount < 0.01f) {
            String.format(Locale.US, "%.1f%%", value * 100f)
        } else {
            "${(value * 100f).roundToInt()}%"
        }

    Column(
        modifier = modifier
            .widthIn(min = 256.dp, max = maxWidthDp)
            .heightIn(max = maxHeightDp)
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp),
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.48f else 0.20f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.56f else 0.26f),
            )
            .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
            .background(surface)
            .border(
                width = 1.dp,
                color = if (config.enabled) swatch.copy(alpha = 0.58f) else divider,
                shape = RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp),
            )
            .pointerInput(config.id) {
                detectTapGestures(onPress = {
                    controller.bringToFront(config.id)
                    tryAwaitRelease()
                })
            },
    ) {
        // Draggable header with swatch, title, ON/OFF button, Min, and Hide
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBg)
                .pointerInput(config.id) {
                    detectDragGestures(
                        onDragStart = { onDragStart() },
                        onDragEnd = onDragEndOrCancel,
                        onDragCancel = onDragEndOrCancel,
                    ) { change, dragAmount ->
                        change.consume()
                        onDragDelta(dragAmount)
                    }
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(if (config.enabled) swatch else Color.Transparent)
                    .border(
                        width = if (config.enabled) 1.dp else 2.dp,
                        color = swatch,
                        shape = CircleShape,
                    ),
            )
            Column(modifier = Modifier.weight(1f)) {
                BasicText(
                    text = config.id.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = font,
                        color = textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                BasicText(
                    text = config.id.category.label,
                    maxLines = 1,
                    style = TextStyle(
                        fontFamily = font,
                        color = textSecondary,
                        fontSize = 10.sp,
                    ),
                )
            }
            GradientPowerButton(
                enabled = config.enabled,
                swatch = swatch,
                isDark = isDark,
                textSecondary = textSecondary,
                subtleBg = subtle,
                contentDescription = "Turn ${config.id.label} ${if (config.enabled) "off" else "on"}",
                onClick = { controller.setSectionEnabled(config.id, !config.enabled) },
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(24.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(subtle)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Hide ${config.id.label} panel"
                    }
                    .clickable(onClick = onHide)
                    .padding(horizontal = 8.dp),
            ) {
                BasicText(
                    text = "Hide",
                    style = TextStyle(
                        fontFamily = font,
                        color = textSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
        }

        // Scrollable body with generous spacing & multi-page tabs
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
        ) {
            // Page switcher: Core vs Color / Pos
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                MiniBubbleActionChip(
                    label = "Core (1/2)",
                    container = if (pageIndex == 0) accent else subtle,
                    contentColor = if (pageIndex == 0) onAccent else textSecondary,
                    modifier = Modifier.weight(1f),
                    onClick = { pageIndex = 0 },
                )
                MiniBubbleActionChip(
                    label = "Color / Pos (2/2)",
                    container = if (pageIndex == 1) accent else subtle,
                    contentColor = if (pageIndex == 1) onAccent else textSecondary,
                    modifier = Modifier.weight(1f),
                    onClick = { pageIndex = 1 },
                )
            }

            // Step precision selector for +/- buttons
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                BasicText(
                    text = "Step",
                    style = TextStyle(
                        fontFamily = font,
                        color = textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier.weight(1f),
                )
                GRADIENT_STEP_OPTIONS.forEach { opt ->
                    val label = if (opt < 0.01f) "0.5%" else "${(opt * 100f).roundToInt()}%"
                    val selected = abs(stepAmount - opt) < 0.0005f
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) swatch.copy(alpha = if (isDark) 0.28f else 0.18f) else subtle)
                            .border(
                                width = 1.dp,
                                color = if (selected) swatch.copy(alpha = 0.72f) else Color.Transparent,
                                shape = RoundedCornerShape(6.dp),
                            )
                            .clickable { stepAmount = opt }
                            .padding(horizontal = 8.dp),
                    ) {
                        BasicText(
                            text = label,
                            style = TextStyle(
                                fontFamily = font,
                                color = if (selected) textPrimary else textSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                }
            }

            if (pageIndex == 0) {
                GradientPreciseStepperRow(
                    label = config.id.intensityLabel,
                    valueText = formatPct(config.intensity),
                    value = config.intensity,
                    valueRange = 0f..1f,
                    step = stepAmount,
                    accentColor = swatch,
                    trackBg = subtle,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onInteractionStart = { controller.beginInteraction() },
                    onInteractionEnd = {
                        controller.persistSection(config.id)
                        controller.endInteraction()
                    },
                    onStepChange = { next ->
                        controller.updateParameters(config.id, persist = true) { it.copy(intensity = next) }
                    },
                    onValueChange = { v ->
                        controller.updateParameters(config.id) { it.copy(intensity = v) }
                    },
                )

                GradientPreciseStepperRow(
                    label = config.id.spreadLabel,
                    valueText = formatPct(config.spread),
                    value = config.spread,
                    valueRange = 0.15f..1.5f,
                    step = stepAmount,
                    accentColor = swatch,
                    trackBg = subtle,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onInteractionStart = { controller.beginInteraction() },
                    onInteractionEnd = {
                        controller.persistSection(config.id)
                        controller.endInteraction()
                    },
                    onStepChange = { next ->
                        controller.updateParameters(config.id, persist = true) { it.copy(spread = next) }
                    },
                    onValueChange = { v ->
                        controller.updateParameters(config.id) { it.copy(spread = v) }
                    },
                )

                GradientPreciseStepperRow(
                    label = config.id.softnessLabel,
                    valueText = formatPct(config.softness),
                    value = config.softness,
                    valueRange = 0.1f..1f,
                    step = stepAmount,
                    accentColor = swatch,
                    trackBg = subtle,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onInteractionStart = { controller.beginInteraction() },
                    onInteractionEnd = {
                        controller.persistSection(config.id)
                        controller.endInteraction()
                    },
                    onStepChange = { next ->
                        controller.updateParameters(config.id, persist = true) { it.copy(softness = next) }
                    },
                    onValueChange = { v ->
                        controller.updateParameters(config.id) { it.copy(softness = v) }
                    },
                )
            } else {
                // Quick preset swatches
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    GRADIENT_PRESET_HUES.forEach { presetHue ->
                        val presetColor = Color.hsv(
                            hue = presetHue,
                            saturation = 0.72f,
                            value = if (isDark) 0.90f else 0.78f,
                        )
                        val selected = abs(normalizeHue(config.hue) - presetHue) < 12f
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(presetColor)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) textPrimary else Color.White.copy(alpha = 0.35f),
                                    shape = CircleShape,
                                )
                                .clickable {
                                    controller.updateParameters(config.id, persist = true) {
                                        it.copy(hue = presetHue, saturation = max(it.saturation, 0.45f))
                                    }
                                },
                        )
                    }
                }

                GradientPreciseStepperRow(
                    label = config.id.hueLabel,
                    valueText = "${config.hue.roundToInt()}°",
                    value = config.hue,
                    valueRange = 0f..359f,
                    step = degStep,
                    wrapAround = true,
                    accentColor = swatch,
                    trackBg = subtle,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    customTrackBrush = rainbowBrush,
                    onInteractionStart = { controller.beginInteraction() },
                    onInteractionEnd = {
                        controller.persistSection(config.id)
                        controller.endInteraction()
                    },
                    onStepChange = { next ->
                        controller.updateParameters(config.id, persist = true) { it.copy(hue = next) }
                    },
                    onValueChange = { v ->
                        controller.updateParameters(config.id) { it.copy(hue = v) }
                    },
                )

                GradientPreciseStepperRow(
                    label = config.id.saturationLabel,
                    valueText = formatPct(config.saturation),
                    value = config.saturation,
                    valueRange = 0f..1f,
                    step = stepAmount,
                    accentColor = swatch,
                    trackBg = subtle,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    customTrackBrush = satBrush,
                    onInteractionStart = { controller.beginInteraction() },
                    onInteractionEnd = {
                        controller.persistSection(config.id)
                        controller.endInteraction()
                    },
                    onStepChange = { next ->
                        controller.updateParameters(config.id, persist = true) { it.copy(saturation = next) }
                    },
                    onValueChange = { v ->
                        controller.updateParameters(config.id) { it.copy(saturation = v) }
                    },
                )

                if (config.id.hasAngle) {
                    GradientPreciseStepperRow(
                        label = "Angle",
                        valueText = "${config.angleDeg.roundToInt()}°",
                        value = config.angleDeg,
                        valueRange = 0f..359f,
                        step = degStep,
                        wrapAround = true,
                        accentColor = swatch,
                        trackBg = subtle,
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        onInteractionStart = { controller.beginInteraction() },
                        onInteractionEnd = {
                            controller.persistSection(config.id)
                            controller.endInteraction()
                        },
                        onStepChange = { next ->
                            controller.updateParameters(config.id, persist = true) { it.copy(angleDeg = next) }
                        },
                        onValueChange = { v ->
                            controller.updateParameters(config.id) { it.copy(angleDeg = v) }
                        },
                    )
                }

                if (config.id.hasPosition) {
                    GradientPreciseStepperRow(
                        label = "Focal X",
                        valueText = formatPct(config.centerX),
                        value = config.centerX,
                        valueRange = 0f..1f,
                        step = stepAmount,
                        accentColor = swatch,
                        trackBg = subtle,
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        onInteractionStart = { controller.beginInteraction() },
                        onInteractionEnd = {
                            controller.persistSection(config.id)
                            controller.endInteraction()
                        },
                        onStepChange = { next ->
                            controller.updateParameters(config.id, persist = true) { it.copy(centerX = next) }
                        },
                        onValueChange = { v ->
                            controller.updateParameters(config.id) { it.copy(centerX = v) }
                        },
                    )

                    GradientPreciseStepperRow(
                        label = "Focal Y",
                        valueText = formatPct(config.centerY),
                        value = config.centerY,
                        valueRange = 0f..1f,
                        step = stepAmount,
                        accentColor = swatch,
                        trackBg = subtle,
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        onInteractionStart = { controller.beginInteraction() },
                        onInteractionEnd = {
                            controller.persistSection(config.id)
                            controller.endInteraction()
                        },
                        onStepChange = { next ->
                            controller.updateParameters(config.id, persist = true) { it.copy(centerY = next) }
                        },
                        onValueChange = { v ->
                            controller.updateParameters(config.id) { it.copy(centerY = v) }
                        },
                    )
                }
            }

            // Footer actions
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
            ) {
                MiniBubbleActionChip(
                    label = "Reset",
                    container = subtle,
                    contentColor = textPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = { controller.resetSectionParameters(config.id) },
                )
                MiniBubbleActionChip(
                    label = "Bubble",
                    container = cardBg,
                    contentColor = textPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = onMinimize,
                )
                MiniBubbleActionChip(
                    label = "Hide",
                    container = subtle,
                    contentColor = textSecondary,
                    modifier = Modifier.weight(1f),
                    onClick = onHide,
                )
            }
        }
    }
}

@Composable
private fun GradientPreciseStepperRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    step: Float,
    accentColor: Color,
    trackBg: Color,
    textPrimary: Color,
    textSecondary: Color,
    onInteractionStart: () -> Unit,
    onInteractionEnd: () -> Unit,
    onStepChange: (Float) -> Unit,
    onValueChange: (Float) -> Unit,
    wrapAround: Boolean = false,
    customTrackBrush: Brush? = null,
) {
    val font = LocalAppFontFamily.current
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val norm = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnStart by rememberUpdatedState(onInteractionStart)
    val latestOnEnd by rememberUpdatedState(onInteractionEnd)
    val latestRange by rememberUpdatedState(valueRange)

    fun dispatchX(xPx: Float, widthPx: Float) {
        if (widthPx <= 1f) return
        val frac = (xPx / widthPx).coerceIn(0f, 1f)
        val r = latestRange
        latestOnValueChange(r.start + frac * (r.endInclusive - r.start))
    }

    fun stepBy(delta: Float) {
        val next = if (wrapAround) {
            normalizeHue(value + delta)
        } else {
            (value + delta).coerceIn(valueRange.start, valueRange.endInclusive)
        }
        onStepChange(next)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            BasicText(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = font,
                    color = textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier.weight(1f),
            )
            // Precise minus button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 28.dp, height = 24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(trackBg)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Decrease $label"
                    }
                    .clickable { stepBy(-step) },
            ) {
                BasicText(
                    text = "−",
                    style = TextStyle(
                        fontFamily = font,
                        color = textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
            BasicText(
                text = valueText,
                maxLines = 1,
                style = TextStyle(
                    fontFamily = font,
                    color = textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                modifier = Modifier.widthIn(min = 42.dp),
            )
            // Precise plus button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 28.dp, height = 24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(trackBg)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Increase $label"
                    }
                    .clickable { stepBy(step) },
            ) {
                BasicText(
                    text = "+",
                    style = TextStyle(
                        fontFamily = font,
                        color = textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .pointerInput(label) {
                    detectTapGestures { offset ->
                        latestOnStart()
                        dispatchX(offset.x, size.width.toFloat())
                        latestOnEnd()
                    }
                }
                .pointerInput(label + "_drag") {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            latestOnStart()
                            dispatchX(offset.x, size.width.toFloat())
                        },
                        onDragEnd = { latestOnEnd() },
                        onDragCancel = { latestOnEnd() },
                    ) { change, _ ->
                        change.consume()
                        dispatchX(change.position.x, size.width.toFloat())
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(18.dp)) {
                val trackH = 7.dp.toPx()
                val cy = size.height * 0.5f
                val corner = CornerRadius(trackH * 0.5f, trackH * 0.5f)
                val trackTop = cy - trackH * 0.5f
                if (customTrackBrush != null) {
                    drawRoundRect(
                        brush = customTrackBrush,
                        topLeft = Offset(0f, trackTop),
                        size = Size(size.width, trackH),
                        cornerRadius = corner,
                    )
                } else {
                    drawRoundRect(
                        color = trackBg,
                        topLeft = Offset(0f, trackTop),
                        size = Size(size.width, trackH),
                        cornerRadius = corner,
                    )
                    drawRoundRect(
                        color = accentColor,
                        topLeft = Offset(0f, trackTop),
                        size = Size((size.width * norm).coerceAtLeast(0f), trackH),
                        cornerRadius = corner,
                    )
                }

                val thumbR = 7.5.dp.toPx()
                val thumbX = norm * (size.width - thumbR * 2f) + thumbR
                drawCircle(
                    color = Color.Black.copy(alpha = 0.22f),
                    radius = thumbR + 1.dp.toPx(),
                    center = Offset(thumbX, cy + 0.8.dp.toPx()),
                )
                drawCircle(
                    color = Color.White,
                    radius = thumbR,
                    center = Offset(thumbX, cy),
                )
                drawCircle(
                    color = accentColor,
                    radius = thumbR * 0.52f,
                    center = Offset(thumbX, cy),
                )
            }
        }
    }
}

@Composable
private fun MiniBubbleActionChip(
    label: String,
    container: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
    ) {
        BasicText(
            text = label,
            maxLines = 1,
            style = TextStyle(
                fontFamily = font,
                color = contentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

/**
 * Shared window-space anchor so the persistent top-right Search button hands off directly
 * to the unified QWEA0 Liquid Merge surface in [SearchOverlayPanel] (splitting into the
 * search capsule + Done pill) and merges cleanly back to its exact coordinates on dismiss.
 */
private object SearchMorphAnchor {
    var searchButtonWindowRect: Rect? by mutableStateOf(null)
    var morphActive: Boolean by mutableStateOf(false)
    var capsuleReady: Boolean by mutableStateOf(false)
}

private fun morphLerp(a: Float, b: Float, f: Float): Float = a + (b - a) * f

private fun morphSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val span = (edge1 - edge0).coerceAtLeast(0.0001f)
    val t = ((x - edge0) / span).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun markGlassViewPassThrough(view: BatterySafeLiquidGlassView) {
    view.isClickable = false
    view.isFocusable = false
    view.isFocusableInTouchMode = false
    view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    view.setOnTouchListener { _, _ -> false }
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
    markGlassViewPassThrough(view)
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
