package com.spike.glass.app.ui.dock

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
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
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.spike.glass.app.theme.AppLook
import com.spike.glass.app.theme.LocalLook
import com.spike.glass.app.ui.AppTab
import com.spike.glass.design.glass.GlassBackend
import com.spike.glass.design.glass.pillSpec
import com.spike.glass.design.quality.GlassRuntime
import com.spike.glass.design.quality.TierParams
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Icon-only tab bar with the liquidum selection system
 * (`docs/liquidum-selection-values.md`, `docs/KNOWN-PITFALLS.md` §1).
 *
 * Structural rules this file is built around — each one is a phone-verified
 * defect in the pitfalls doc:
 *
 *  1. **One material.** The pill has exactly ONE drawing: the lens over the
 *     shared dock capture, always on. There is no "flat resting pill" and no
 *     active/rest swap — rest is the same material at lift 0, exactly as
 *     liquidum. (`pillRest` is no longer used by this bar.)
 *  2. **Atlas always clipped to the pill.** The selected-style atlas contains
 *     all five icons in accent colour, so it is drawn *inside the pill's own
 *     clip* in every state — rest, press, drag, release. Drawing it unclipped
 *     turned every icon accent for ~1–2 s after settling.
 *  3. **One swell.** `selection.platterSwell` scales the capsule surface, the
 *     lens and the icons together (the capsule gets the scale via
 *     [SwellScale]); icons that the awakened lens passes over get liquidum's
 *     extra enlargement from the physics, not a second scale chain.
 *
 * Geometry: five tabs, Songs exactly centre (ordinal 2). Settings and Home are
 * not tabs — they live in the drawer — so the physics/atlas/lens contract keeps
 * `count = 5`.
 */
@Composable
fun TabBar(
    backend: GlassBackend,
    runtime: GlassRuntime,
    selection: TabSelection,
    selected: AppTab?,
    showLabels: Boolean,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    val density = LocalDensity.current
    val tabs = AppTab.entries
    val count = tabs.size
    val currentOnSelect by rememberUpdatedState(onSelect)

    val params = runtime.paramsFor(runtime.tier.value)

    // ---- pre-rendered atlases: rebuilt only when layout/content changes ----
    val normalAtlas = rememberGraphicsLayer()
    val selectedAtlas = rememberGraphicsLayer()
    val textMeasurer = rememberTextMeasurer()
    val painters = tabs.map { rememberVectorPainter(it.icon) }
    var atlasKey by remember { mutableStateOf(0) }
    var rowSize by remember { mutableStateOf(IntSize.Zero) }

    fun recordAtlases(widthPx: Int, heightPx: Int, labels: Boolean) {
        val size = IntSize(widthPx, heightPx)
        val pxPerDp = density.density
        fun DrawScope.drawAtlas(selectedStyle: Boolean) {
            val centers = List(count) { i -> (selection.physics.tabCenter(i) * pxPerDp).toFloat() }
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
        normalAtlas.record(recordDensity, LayoutDirection.Ltr, size) { drawAtlas(false) }
        selectedAtlas.record(recordDensity, LayoutDirection.Ltr, size) { drawAtlas(true) }
    }

    LaunchedEffect(selected) { selection.select(selected?.ordinal ?: 0) }

    LaunchedEffect(rowSize, showLabels, look.dark) {
        if (rowSize == IntSize.Zero) return@LaunchedEffect
        val key = ((rowSize.width * 31 + rowSize.height) * 31 +
            (if (showLabels) 7 else 0) * 13 + (if (look.dark) 1 else 0))
        if (key != atlasKey) {
            atlasKey = key
            recordAtlases(rowSize.width, rowSize.height, showLabels)
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .fillMaxHeight()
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
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val x = change.position.x
                        if (!dragged && abs(x - down.position.x) > slop) dragged = true
                        if (dragged) {
                            change.consume()
                            selection.pointerMove((x / px).toDouble(), (change.position.y / px).toDouble())
                        }
                    }
                    currentOnSelect(tabs[selection.pointerUp()])
                }
            },
    ) {
        // 1 — normal-style icons, always outside the lens (liquidum pass 0).
        IconsOutsideLens(selection, normalAtlas)

        // 2 — press wash + fingertip glow: over the icons, under the lens.
        PressWashAndGlow(selection)

        // 3 — THE selection material: lens + clip + selected atlas, one drawing.
        SelectionLens(selection, backend, params, look, selectedAtlas)

        // 4 — semantics + testTags (invisible; pixels come from the atlases).
        Row(Modifier.fillMaxSize()) {
            tabs.forEach { tab ->
                SemanticTab(tab, tab == selected) { currentOnSelect(it) }
            }
        }
    }
}

/**
 * Icons in the normal style, only **outside** the lens rectangle. The clip path
 * is row-minus-lens (even-odd), so whatever the lens covers is drawn by the lens
 * pass instead — one icon, one owner, no double ink.
 */
@Composable
private fun IconsOutsideLens(selection: TabSelection, atlas: GraphicsLayer) {
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val lens = selection.lens
                val d = density
                val path = androidx.compose.ui.graphics.Path().apply {
                    addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                    fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
                    val w = lens.width * d
                    val h = lens.height * d
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            lens.left * d,
                            lens.top * d,
                            lens.right * d,
                            lens.bottom * d,
                            minOf(w, h) / 2f,
                            minOf(w, h) / 2f,
                        ),
                    )
                }
                clipPath(path) { drawLayer(atlas) }
            },
    )
}

/**
 * Press wash + fingertip glow (liquidum `_paintGlow`: white disk σ≈46.5 pt,
 * size 93 pt · signal, opacity 0.2845 · press; over the platter, under lens).
 *
 * The wash is the **platter's** lightening, not a full-row white sheet: it is
 * clipped to nothing and drawn at the liquidum opacity, which is why it reads
 * as the capsule brightening rather than a white bar across the dock.
 */
@Composable
private fun PressWashAndGlow(selection: TabSelection) {
    val glowPaint = remember { Paint().apply { color = Color.White } }
    val lastSigma = remember { floatArrayOf(0f) }
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val alpha = selection.glowAlpha
                val center = selection.glowCenter
                if (alpha >= 1f / 512 && center != null) {
                    val sigma = selection.glowSigma * density
                    if (abs(sigma - lastSigma[0]) > 0.01f) {
                        lastSigma[0] = sigma
                        glowPaint.nativePaint.maskFilter =
                            android.graphics.BlurMaskFilter(sigma, android.graphics.BlurMaskFilter.Blur.NORMAL)
                    }
                    glowPaint.color = Color.White.copy(alpha = alpha)
                    val radius = selection.glowSize * density / 2f
                    val at = Offset(center.x * density, center.y * density)
                    drawIntoCanvas { canvas -> canvas.drawCircle(at, radius, glowPaint) }
                }
            },
    )
}

/**
 * The one selection material.
 *
 * Geometry: a Box laid out at the lens rectangle (so the backend's shape and
 * clip are that pill), clipped to the same pill, with the selected atlas drawn
 * inside the clip at the row→pill translation. Because the atlas is a child of
 * this clipped, translated box, accent icons can only ever appear **inside the
 * pill** — the release-blocking "all icons turn accent" state is structurally
 * impossible, not merely unlikely.
 *
 * The lens is always requested from the backend (`pillActive`), including at
 * rest; liquidum's `lift` only modulates refraction amount and the resting
 * selection fill inside the same pass.
 */
@Composable
private fun SelectionLens(
    selection: TabSelection,
    backend: GlassBackend,
    params: TierParams,
    look: AppLook,
    selectedAtlas: GraphicsLayer,
) {
    val pillShape = remember { androidx.compose.foundation.shape.RoundedCornerShape(percent = 50) }
    val spec = remember(look, params.blurRadius, selectedAtlas) {
        look.glass.pillSpec(pillShape, params.blurRadius * 0.5f).copy(
            lift = selection.lift,
            atlas = selectedAtlas,
            atlasOffset = selection.atlasOffsetState,
        )
    }
    // ALWAYS the lens material. A null (API < 33 or a backend without a lens)
    // falls back to the frosted fill — never to a different geometry.
    val lens = backend.pillActive(spec) ?: backend.pillRest(spec)
    val atlasDrawnByBackend = backend.pillRendersAtlas && backend.pillActive(spec) != null

    Box(
        Modifier
            .layout { measurable, _ ->
                val r = selection.lens
                val d = density
                val w = (r.width * d).roundToInt().coerceAtLeast(1)
                val h = (r.height * d).roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) {
                    placeable.place((r.left * d).roundToInt(), (r.top * d).roundToInt())
                }
            }
            .clip(pillShape)
            .then(lens),
    ) {
        if (!atlasDrawnByBackend) {
            // Atlas in row coordinates shifted into this pill's local space.
            // atlasOffset already carries the negation; apply as-is.
            Box(
                Modifier
                    .matchParentSize()
                    .drawBehind {
                        val o = selection.atlasOffset
                        translate(o.x * density, o.y * density) { drawLayer(selectedAtlas) }
                    },
            )
        }
    }
}

/** Invisible semantics/testTag box for each tab (benchmark contract). */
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
 * Draws tab content into the atlas: a 26 dp icon centred, plus a 10 sp label
 * under it when labels are on. Selected style = accent tint and the heavier
 * label style, exactly what liquidum's content matrix produces.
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
            with(painters[i]) {
                draw(androidx.compose.ui.geometry.Size(iconPx, iconPx), colorFilter = ColorFilter.tint(tint))
            }
        }
        if (label != null) {
            drawText(label, topLeft = Offset(cx - label.size.width / 2f, top + iconPx))
        }
    }
}
