package com.spike.glass.design.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class GlassVariant { V0, V1, V2, V3, V4 }

/** blurRadius == 0.dp → همه بک‌اندها مسیر مات (بدون node افکت) را می‌کشند. */
@Immutable
data class DockSurfaceSpec(
    val blurRadius: Dp,
    val tint: Color,     // روی بلور کشیده می‌شود (V1–V3). ثابت است؛ هرگز از پس‌زمینه نمونه نمی‌گیرد.
    val flat: Color,     // کاملاً مات (V0 و مسیر Matte)
    val frosted: Color,  // نیمه‌شفاف مات (V4)
    val edge: Color,     // خط لبه بالای داک
)

@Immutable
data class PillSpec(
    val shape: Shape,
    val fill: Color,
    val edge: Color,
    val blurRadius: Dp,  // فقط برای pillActive
    /**
     * Lens lift progress: 0 = resting pill, 1 = fully lifted clear lens.
     * Read inside the backend's effect chain (no recomposition per frame).
     * liquidum: `physics.liftProgress` / `clear` (physics.dart).
     */
    val lift: State<Float> = RestLift,
    /**
     * Pre-rendered tab content in the **selected** style (the liquidum
     * content atlas), recorded once in row coordinates. Drawn inside the
     * lens so it warps with the glass; at rest it draws over the fill.
     */
    val atlas: GraphicsLayer? = null,
    /**
     * Translation taking the row-coordinate atlas into the pill's local
     * space, in row dp: `(-lens.left, -lens.top)` — already negated by its
     * owner; apply it as-is at the draw site (never negate twice).
     * Read in the draw phase (moves with the lens; no recomposition).
     */
    val atlasOffset: State<Offset> = RestAtlasOffset,
) {
    companion object {
        /** Never written; default read for callers without a lens. */
        val RestLift: State<Float> = mutableFloatStateOf(0f)
        val RestAtlasOffset: State<Offset> = mutableStateOf(Offset.Zero)
    }
}

/**
 * قرارداد مشترک. هیچ تایپی از Haze/Backdrop از اینجا بیرون نمی‌آید.
 * Modifierهای برگشتی را در caller با remember(backend, spec) نگه دار.
 */
@Stable
interface GlassBackend {
    val variant: GlassVariant
    val usesBlur: Boolean

    /** روی ظرف صفحه‌ها (یک بار) بگذار. پس‌زمینه صفحه باید «بعد از» این Modifier بیاید تا capture شود. */
    fun glassSource(): Modifier

    /** پایه مشترک داک (مینی‌پلیر + تب‌بار). */
    fun dockSurface(spec: DockSurfaceSpec): Modifier

    /** قرص در حالت سکون: ساده، بدون شیدر. */
    fun pillRest(spec: PillSpec): Modifier

    /** قرص حین لمس/درگ/انتقال با لنز؛ null یعنی این بک‌اند لنز ندارد یا API < 33. */
    fun pillActive(spec: PillSpec): Modifier?

    /**
     * True when [pillActive] draws [PillSpec.atlas] itself (inside the
     * effect layer, so the lens warps it). Backends that don't must let the
     * caller draw the atlas as a child over the active pill.
     */
    val pillRendersAtlas: Boolean get() = false
}

/**
 * The ONE shared backdrop capture of the page behind the floating layer.
 *
 * The shell records the page into [bitmap] once per content change (never per
 * capsule, never per frame). QWEA0's capsule material samples this bitmap; the
 * QWEA0 port therefore needs no capture of its own, which is the performance
 * law's "one shared capture" in code.
 *
 * Not Compose state on purpose: writing a bitmap into state would schedule
 * recomposition; consumers read it inside the draw phase only.
 */
@Stable
class SharedCapture {
    @Volatile
    var bitmap: android.graphics.Bitmap? = null
        private set

    /** Device-pixel rect of the page region currently in [bitmap]. */
    @Volatile
    var scale: Float = 1f
        private set

    fun publish(source: android.graphics.Bitmap, captureScale: Float) {
        bitmap = source
        scale = captureScale
    }

    fun release() {
        bitmap = null
    }
}

/**
 * گرم‌کردن شیدر بلور و لنز: چند فریم، با alpha تقریباً صفر و در ناحیه داک.
 * اثر واقعی را با FrameTimingMetric اولین تعامل (با و بدون این) بسنج.
 */
@Composable
fun GlassWarmup(
    backend: GlassBackend,
    dock: DockSurfaceSpec,
    pill: PillSpec,
    frames: Int = 3,
    modifier: Modifier = Modifier,
) {
    if (!backend.usesBlur) return
    var remaining by remember { mutableIntStateOf(frames) }
    LaunchedEffect(Unit) {
        repeat(frames) {
            androidx.compose.runtime.withFrameNanos { }
            remaining -= 1
        }
    }
    if (remaining > 0) {
        Box(modifier.size(96.dp, 56.dp).graphicsLayer { alpha = 0.02f }) {
            Box(Modifier.matchParentSize().then(backend.dockSurface(dock)))
            backend.pillActive(pill)?.let { Box(Modifier.size(56.dp, 40.dp).then(it)) }
        }
    }
}
