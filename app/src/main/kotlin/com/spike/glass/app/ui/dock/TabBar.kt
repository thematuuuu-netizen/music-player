package com.spike.glass.app.ui.dock

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativePaint
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.spike.glass.app.theme.AppLook
import com.spike.glass.app.theme.LocalLook
import com.spike.glass.app.ui.AppTab
import com.spike.glass.design.glass.GlassBackend
import com.spike.glass.design.glass.pillSpec
import com.spike.glass.design.quality.GlassRuntime
import com.spike.glass.design.quality.TierParams
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * تب‌بار آیکونی با سیستم انتخاب liquidum (MIT — `docs/liquidum-selection-values.md`):
 *
 *  - **فیزیک**: [TabSelectionPhysics] — فینگر → لنز با فنرهای دقیق UIKit؛
 *    حلقه‌ی فریم فقط هنگام فعالیت می‌چرخد و با سکون کامل متوقف می‌شود.
 *  - **آتلس پیش‌رندرشده**: محتوای تب‌ها دو بار رندر می‌شود (استایل عادی +
 *    استایل انتخاب) و فقط هنگام تغییر تب‌ها/اندازه/تم بازسازی می‌شود؛ بیرون
 *    لنز = عادی، داخل پاس لنز = انتخاب (رنگ با «رسیدن انتخاب» عوض می‌شود).
 *  - **قرص**: در استراحت fill+border روی یخ واقعی داک؛ حین لمس/درگ/تسکین
 *    پاس لنز Backdrop روی همان capture خروجی داک (دو پاس، یک capture).
 *  - **گلو/وش**: دیسک سفید گاوسی و wash فشار، روی آیکن‌ها زیر لنز.
 *
 * قراردادهای بنچمارک دست نخورده: testTagها، semantics (Role.Tab/selected/
 * onClick)، ارتفاع ردیف، رفتار انتخاب/ری‌سلکت.
 */
@Composable
fun TabBar(
    backend: GlassBackend,
    runtime: GlassRuntime,
    selected: AppTab,
    showLabels: Boolean,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    val density = LocalDensity.current
    val tabs = AppTab.entries
    val count = tabs.size
    val scope = rememberCoroutineScope()
    val selection = remember(count) { TabSelection(selected.ordinal, count, scope) }
    val currentOnSelect by rememberUpdatedState(onSelect)

    val tier by runtime.tier
    val params = runtime.paramsFor(tier)

    // ---- pre-rendered atlases: rebuilt only when layout/content change ----
    val normalAtlas = rememberGraphicsLayer()
    val selectedAtlas = rememberGraphicsLayer()
    val textMeasurer = rememberTextMeasurer()
    val painters = tabs.map { rememberVectorPainter(it.icon) }
    var atlasKey by remember { mutableStateOf(0) }
    var rowSize by remember { mutableStateOf(IntSize.Zero) }

    fun recordAtlases(widthPx: Int, heightPx: Int, labels: Boolean, dark: Boolean) {
        val size = IntSize(widthPx, heightPx)
        val pxPerDp = density.density
        fun DrawScope.drawAtlas(selectedStyle: Boolean) {
            val centers = List(count) { i ->
                (selection.physics.tabCenter(i) * pxPerDp).toFloat()
            }
            drawTabAtlas(
                tabs = tabs,
                look = look,
                selectedStyle = selectedStyle,
                labels = labels,
                centers = centers,
                painters = painters,
                textMeasurer = textMeasurer,
                pxPerDp = pxPerDp,
            )
        }
        val recordDensity = Density(pxPerDp, density.fontScale)
        normalAtlas.record(recordDensity, LayoutDirection.Ltr, size) {
            drawAtlas(selectedStyle = false)
        }
        selectedAtlas.record(recordDensity, LayoutDirection.Ltr, size) {
            drawAtlas(selectedStyle = true)
        }
    }

    LaunchedEffect(selected) { selection.select(selected.ordinal) }

    // Atlases rebuild only when their inputs change (liquidum's contract).
    LaunchedEffect(rowSize, showLabels, look.dark) {
        if (rowSize == IntSize.Zero) return@LaunchedEffect
        val key =
            ((rowSize.width * 31 + rowSize.height) * 31 +
                (if (showLabels) 7 else 0) * 13 +
                (if (look.dark) 1 else 0))
        if (key != atlasKey) {
            atlasKey = key
            recordAtlases(rowSize.width, rowSize.height, showLabels, look.dark)
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(DockMetrics.TabBarHeight)
            .onSizeChanged { px ->
                selection.layout(
                    px.width / density.density.toDouble(),
                    px.height / density.density.toDouble(),
                )
                rowSize = IntSize(px.width, px.height)
            }
            .selectableGroup()
            .pointerInput(count) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val slop = viewConfiguration.touchSlop
                    val px = density.density
                    selection.pointerDown(
                        (down.position.x / px).toDouble(),
                        (down.position.y / px).toDouble(),
                    )
                    var dragged = false
                    while (true) {
                        val change = awaitPointerEvent().changes
                            .firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val x = change.position.x
                        if (!dragged && abs(x - down.position.x) > slop) dragged = true
                        if (dragged) {
                            change.consume()
                            selection.pointerMove((x / px).toDouble(), (change.position.y / px).toDouble())
                        }
                    }
                    val target = selection.pointerUp()
                    currentOnSelect(tabs[target])
                }
            },
    ) {
        // 1 — normal-style icons, clipped outside the lens (liquidum pass 0).
        IconsOutsideLens(selection, normalAtlas)

        // 2 — press wash + fingertip glow: over the icons, under the lens.
        PressWashAndGlow(selection)

        // 3 — the selection pill / lens.
        SelectionPill(selection, backend, params, look, selectedAtlas)

        // 4 — semantics + testTags (invisible; pixels come from the atlases).
        Row(Modifier.fillMaxSize()) {
            tabs.forEach { tab ->
                SemanticTab(tab, tab == selected) { currentOnSelect(it) }
            }
        }
    }
}

/** آیکن‌های استایل عادی، فقط بیرون مستطیل لنز (even-odd). */
@Composable
private fun IconsOutsideLens(selection: TabSelection, atlas: GraphicsLayer) {
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val lens = selection.lens
                val d = density
                val path = Path().apply {
                    addRect(Rect(0f, 0f, size.width, size.height))
                    fillType = PathFillType.EvenOdd
                    val w = lens.width * d
                    val h = lens.height * d
                    addRoundRect(
                        RoundRect(
                            lens.left * d,
                            lens.top * d,
                            lens.right * d,
                            lens.bottom * d,
                            min(w, h) / 2f,
                            min(w, h) / 2f,
                        ),
                    )
                }
                // FIX 2: the EvenOdd path IS the outside-lens region
                // (row − lens), so the default Intersect clip keeps the
                // atlas only there. The old ClipOp.Difference inverted it
                // and drew the atlas ONLY under the pill.
                clipPath(path) {
                    drawLayer(atlas)
                }
            },
    )
}

/**
 * wash فشار + گلوی نوک انگشت (liquidum `_paintGlow`: دیسک سفید σ≈۴۶٫۵pt،
 * سایز ۹۳pt · سیگنال، اوپاسیتی ۰٫۲۸۴۵·رسیدن؛ روی پلاستر، زیر لنز).
 */
@Composable
private fun PressWashAndGlow(selection: TabSelection) {
    val glowPaint = remember { Paint().apply { color = Color.White } }
    val lastSigma = remember { floatArrayOf(0f) }
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .drawBehind {
                val press = selection.press.floatValue
                if (press > 0.004f) {
                    // kWash ≈ 0.8448 · 0.05 (نوردهی کامل) + افزایش کنتراست.
                    drawRect(Color.White.copy(alpha = 0.042f * press))
                }
                val alpha = selection.glowAlpha
                val center = selection.glowCenter
                if (alpha >= 1f / 512 && center != null) {
                    val sigma = selection.glowSigma * density
                    if (abs(sigma - lastSigma[0]) > 0.01f) {
                        lastSigma[0] = sigma
                        glowPaint.nativePaint.maskFilter =
                            android.graphics.BlurMaskFilter(
                                sigma,
                                android.graphics.BlurMaskFilter.Blur.NORMAL,
                            )
                    }
                    glowPaint.color = Color.White.copy(alpha = alpha)
                    val radius = selection.glowSize * density / 2f
                    val at = Offset(center.x * density, center.y * density)
                    drawIntoCanvas { canvas -> canvas.drawCircle(at, radius, glowPaint) }
                }
            },
    )
}

/** قرص انتخاب: استراحت = fill+border؛ فعال = پاس لنز + آتلس انتخاب داخل افکت. */
@Composable
private fun SelectionPill(
    selection: TabSelection,
    backend: GlassBackend,
    params: TierParams,
    look: AppLook,
    selectedAtlas: GraphicsLayer,
) {
    val spec = remember(look, params.blurRadius, selectedAtlas) {
        look.glass.pillSpec(PillShape, params.blurRadius * 0.5f).copy(
            lift = selection.lift,
            atlas = selectedAtlas,
            atlasOffset = selection.atlasOffsetState,
        )
    }
    // فعال‌شدن فقط با تغییر active/params (نه هر فریم — lift از State می‌خواند).
    val activeGlass = if (selection.active && params.lens) backend.pillActive(spec) else null
    val glass = activeGlass ?: backend.pillRest(spec)
    val atlasInEffect = activeGlass != null && backend.pillRendersAtlas

    Box(
        Modifier
            .layout { measurable, _ ->
                val r = selection.lens
                val w = (r.width * density).roundToInt().coerceAtLeast(0)
                val h = (r.height * density).roundToInt().coerceAtLeast(0)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) {
                    placeable.place(
                        (r.left * density).roundToInt(),
                        (r.top * density).roundToInt(),
                    )
                }
            }
            .then(glass),
    ) {
        if (!atlasInEffect) {
            // آتلس انتخاب روی قرص استراحت؛ پاس لنز خودش داخل افکت رسم می‌کند.
            Box(
                Modifier
                    .matchParentSize()
                    .clip(PillShape)
                    .drawBehind {
                        val o = selection.atlasOffset
                        // FIX 3: atlasOffset is already the row→pill
                        // translation — apply it as-is (no second negation).
                        translate(o.x * density, o.y * density) {
                            drawLayer(selectedAtlas)
                        }
                    },
            )
        }
    }
}

/** جعبه‌ی نامرئیِ semantics/testTag برای هر تب (قرارداد بنچمارک). */
@Composable
private fun RowScope.SemanticTab(tab: AppTab, selected: Boolean, onSelect: (AppTab) -> Unit) {
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .testTag(tab.tag)
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = selected
                contentDescription = tab.label
                onClick(label = tab.label) { onSelect(tab); true }
            },
    )
}

/**
 * رسم محتوای تب‌ها در آتلس: آیکن ۲۶dp وسط‌چین و لیبل ۱۰sp زیرش (وقتی
 * روشن است) — همان چیدمان تب‌بار، با رنگ استایل [selectedStyle].
 */
private fun DrawScope.drawTabAtlas(
    tabs: List<AppTab>,
    look: AppLook,
    selectedStyle: Boolean,
    labels: Boolean,
    centers: List<Float>,
    painters: List<Painter>,
    textMeasurer: TextMeasurer,
    pxPerDp: Float,
) {
    val tint = if (selectedStyle) look.accent else look.secondary
    val labelStyle = if (selectedStyle) look.tabLabelSelected else look.tabLabel
    val iconPx = 26f * pxPerDp
    tabs.forEachIndexed { i, tab ->
        val cx = centers[i]
        val label = if (labels) textMeasurer.measure(tab.label, labelStyle) else null
        val labelH = (label?.size?.height ?: 0).toFloat()
        val top = (size.height - iconPx - labelH) / 2f
        translate(cx - iconPx / 2f, top) {
            // Painter.draw is a member-extension: needs both receivers.
            with(painters[i]) {
                draw(Size(iconPx, iconPx), colorFilter = ColorFilter.tint(tint))
            }
        }
        if (label != null) {
            drawText(
                label,
                topLeft = Offset(cx - label.size.width / 2f, top + iconPx),
            )
        }
    }
}
