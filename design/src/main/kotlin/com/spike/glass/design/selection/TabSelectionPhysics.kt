package com.spike.glass.design.selection

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Everything that moves in the selection system, advanced one frame at a
 * time: the platter (the tab row's glass) and the lens that selects a tab.
 *
 * Direct port of liquidum's `GlassTabBarPhysics`
 * (`.spike-refs/liquidum/lib/src/tab_bar/physics.dart`, MIT) — the model and
 * its numbers come from UIKit's own tab bar on the iOS 26.5 simulator (a
 * 398×62 pt bar, four tabs, measured every frame under scripted touches).
 * The search tab, accessory and minimize paths of the Dart source are not
 * ported (out of scope — see `docs/liquidum-selection-values.md` §10);
 * everything else, including every spring constant and delay, matches.
 *
 * Geometry is in the tab row's logical pixels (dp). The lens and the tab
 * content live inside the platter and share its transform: the platter
 * swells while pressed and stretches and drifts toward the finger.
 *
 * Ticking contract (liquidum `tab_bar.dart` `_tick`): call [tick] every
 * frame while [isActive]; the owner stops when it returns false — nothing
 * runs at rest or idle.
 */
class TabSelectionPhysics(
    count: Int,
    selectedIndex: Int,
) {
    init {
        require(count > 0) { "count > 0 required" }
    }

    var count: Int = count
        private set

    private var selected: Int = selectedIndex.coerceIn(0, count - 1)

    /** The tab the lens rests on when released. */
    val selectedIndex: Int get() = selected

    // ---------------------------------------------------------------- layout

    /** UIKit's gap between the platter's edge and its tabs' resting pills. */
    var inset: Double = SelectionValues.INSET
        private set

    private var width = 0.0
    private var height = 0.0

    /** The platter's size, as last laid out (the tab row). */
    val platterSize: Pair<Double, Double> get() = width to height

    /**
     * Width of the resting pill, as UIKit sizes its tab buttons: wider than the
     * spacing between tabs, so neighbours overlap.
     *
     * Overlap per tab count, transcribed from liquidum `physics.dart:82-89`
     * (`_overlap`, `search = false` — this app has no search tab):
     *
     * | n | liquidum | note |
     * |---|---|---|
     * | 1–3 | `8·(n−1)` | already correct here |
     * | 4 | `40` | |
     * | 5+ | `33` | **was 40 — fixed** |
     *
     * The old code used `40` for every count above three. With five tabs each
     * pill was 1.4 dp too wide, and because [tabCenter] derives from the pill
     * width, every centre was pushed outward from the middle. That is the
     * "pill oversized vs its capsule" the phone verdict named.
     */
    val pillWidth: Double
        get() {
            val overlap = when {
                count <= 3 -> 8.0 * (count - 1)
                count == 4 -> 40.0
                else -> 33.0
            }
            val raw = (width - 2 * inset + overlap) / count
            return raw.coerceIn(0.0, width)
        }

    /** The height of a tab's pill: the row's, less its padding. */
    val pillHeight: Double get() = max(height - 2 * inset, 0.0)

    /** Center of tab [index]: end tabs sit at the padding, others evenly between. */
    fun tabCenter(index: Int): Double {
        val first = inset + pillWidth / 2.0
        val last = width - inset - pillWidth / 2.0
        if (count == 1) return (first + last) / 2.0
        return first + index * (last - first) / (count - 1)
    }

    /** The tabs' vertical center. */
    val tabMiddle: Double get() = inset + pillHeight / 2.0

    /** The tab whose center is nearest [x], in row coordinates. */
    fun nearestTab(x: Double): Int {
        var best = 0
        for (i in 1 until count) {
            if (abs(tabCenter(i) - x) < abs(tabCenter(best) - x)) best = i
        }
        return best
    }

    /** Lays the platter out at ([w], [h]) with [tabCount] tabs. */
    fun layout(w: Double, h: Double, tabCount: Int = count) {
        val first = width == 0.0
        width = w
        height = h
        count = tabCount
        selected = selected.coerceIn(0, count - 1)
        if (first || !isActive) {
            anchor = clampToBar(tabCenter(selected))
            offset.snap(0.0)
            shadow.snap(anchor)
            anchorLog.clear()
            history.clear()
        } else if (touch == null) {
            anchor = tabCenter(selected)
            anchorLog.clear()
        }
    }

    /** The lens may carry the resting pill up to the platter's edge, not past. */
    private fun clampToBar(x: Double): Double {
        val half = pillWidth / 2.0
        if (width <= 2 * half) return width / 2.0
        return x.coerceIn(half, width - half)
    }

    // ---------------------------------------------------------------- springs

    private val scale = GlassSpring(
        // Configured every step (swell up / unswell down — physics.dart:186).
        response = 2.0 * Math.PI / sqrt(SelectionValues.SWELL_STIFFNESS),
        dampingRatio = SelectionValues.SWELL_DAMPING / (2.0 * sqrt(SelectionValues.SWELL_STIFFNESS)),
        value = 1.0,
        tolerance = SelectionValues.SPRING_TOLERANCE_SCALE,
    )
    private val stretchX = GlassSpring(
        SelectionValues.STRETCH_RESPONSE,
        SelectionValues.STRETCH_DAMPING,
        tolerance = 1e-6,
    )
    private val stretchY = GlassSpring(
        SelectionValues.STRETCH_RESPONSE,
        SelectionValues.STRETCH_DAMPING,
        tolerance = 1e-6,
    )

    /** Lens position: an offset from where it belongs, springing to zero. */
    private val offset = GlassSpring(
        SelectionValues.CATCH_UP_RESPONSE,
        SelectionValues.CATCH_UP_DAMPING,
        tolerance = 1e-3,
    )

    /** UIKit's trailing lens position (drives the flex). */
    private val shadow = GlassSpring(
        SelectionValues.CATCH_UP_RESPONSE,
        SelectionValues.CATCH_UP_DAMPING,
        tolerance = 0.02,
    )

    /** Lift progress: the clear optics (0 pill … 1 lens). */
    private val lift = GlassSpring.physical(
        mass = 1.0,
        stiffness = SelectionValues.LIFT_STIFFNESS,
        damping = SelectionValues.LIFT_DAMPING,
        tolerance = 1e-4,
    )

    /** Lens bounds growth, with the lift while held / loupe spring on hang. */
    private val growth = GlassSpring.physical(
        mass = 1.0,
        stiffness = SelectionValues.LIFT_STIFFNESS,
        damping = SelectionValues.LIFT_DAMPING,
        tolerance = 1e-4,
    )

    /** The press (wash + glow): up within 0.18 s, down over half a second. */
    private val press = GlassSpring(
        SelectionValues.PRESS_RISE_RESPONSE,
        SelectionValues.PRESS_RISE_DAMPING,
        tolerance = 1e-3,
    )

    /** Glow spread: ×2 leaving the start tab, ×4 after release. */
    private val spread = GlassSpring(
        SelectionValues.SPREAD_RESPONSE,
        SelectionValues.SPREAD_DAMPING,
        tolerance = 1e-3,
    )

    /** The lens as a soft body. */
    private val flex = LensFlex(SelectionValues.FLEX_DRIFT)

    private val springs: List<GlassSpring>
        get() = listOf(
            scale, stretchX, stretchY, offset, shadow, lift, growth,
            *flex.springs.toTypedArray(),
            press, spread,
        )

    // ------------------------------------------------------------------ touch

    private var touch: Pair<Double, Double>? = null
    private var touchStart = 0.0 to 0.0
    private var pressTime: Double? = null
    private var hangUntil = Double.NEGATIVE_INFINITY
    private val pending = ArrayDeque<TouchEvent>()

    /** The finger as reported so far; the applied state follows within a frame. */
    private var reported: Pair<Double, Double>? = null

    private var now = 0.0
    private var started = false

    /** Reduce Motion, as UIKit's bar honors it (selection slides, nothing lifts). */
    var reduceMotion: Boolean = false

    /** Whether the last frame found nothing moving. */
    private var idle = true

    /** Where the lens belongs: the finger while pressed, else the selected tab. */
    private var anchor = 0.0
    private val anchorLog = ArrayDeque<Pair<Double, Double>>()
    private var anchorVelocity = 0.0
    private val history = ArrayDeque<Pair<Double, Double>>()

    /** Whether a finger is on the bar. */
    val isPressed: Boolean get() = touch != null

    /**
     * Whether anything is still moving (or pressed) — the ticker runs only
     * while this is true (liquidum `isActive`).
     */
    val isActive: Boolean
        get() = isPressed ||
            pending.isNotEmpty() ||
            now < hangUntil ||
            springs.any { !it.isSettled } ||
            !flex.isSettled

    /** The lens's center along the bar, in platter coordinates. */
    val lensX: Double get() = lensAnchor + offset.value

    /**
     * Per-icon enlargement, 0…1 per tab, as liquidum does it.
     *
     * An icon grows only while the **awakened** selection passes over it under
     * a finger: [isPressed] must hold, and the lens's centre must sit within
     * its own pill. A tab that is merely selected — by a tap that ended, by a
     * deep link, by restored state — reads 0 and its icon stays at scale 1
     * (P-013). The value is derived, not sprung: a falloff around the lens, so
     * it moves exactly with the lens and cannot lag it.
     *
     * The capsule gives way as these grow; see [capsuleSwell].
     */
    fun iconEnlargement(tab: Int): Double {
        if (!isPressed || reduceMotion || width <= 0.0) return 0.0
        val d = abs(lensX - tabCenter(tab)) / pillWidth
        if (d >= SelectionValues.ICON_FALLOFF) return 0.0
        val t = 1.0 - d / SelectionValues.ICON_FALLOFF
        return t * t * (3.0 - 2.0 * t)   // smoothstep: growth starts and ends softly
    }

    /** The largest enlargement over all tabs; what the capsule reacts to. */
    val maxIconEnlargement: Double
        get() = (0 until count).maxOfOrNull { iconEnlargement(it) } ?: 0.0

    /**
     * The shared swell the spec asks for: **one** scale for capsule, glass,
     * pill and icons, moving **opposite** the icon enlargement — icons grow
     * while the capsule gives way, liquidum's inverted relationship.
     *
     * At rest this is exactly [platterScale] (1.0, or the pressed value), and
     * the icon term can only be non-zero while a finger is down, so the
     * programmatic path is untouched.
     */
    val capsuleSwell: Double
        get() = platterScale * (1.0 - SelectionValues.ICON_VS_CAPSULE * maxIconEnlargement)

    private val lensVelocity: Double get() = anchorVelocity + offset.velocity

    private val lensAnchor: Double
        get() {
            val t = touch ?: return anchor
            return clampToBar(fromBarX(t.first))
        }

    /** The inverse of [toBar] along the bar. */
    private fun fromBarX(x: Double): Double =
        width / 2.0 + (x - width / 2.0 - platterDrift.first) / platterScaleX

    /** A finger came down at ([x], [y]) in row coordinates at [time] seconds. */
    fun pointerDown(x: Double, y: Double, time: Double) {
        reported = x to y
        pending.addLast(TouchEvent(TouchKind.Down, time, x to y))
    }

    /** The finger moved to ([x], [y]) at [time] seconds. */
    fun pointerMove(x: Double, y: Double, time: Double) {
        if (reported == null) return
        reported = x to y
        pending.addLast(TouchEvent(TouchKind.Move, time, x to y))
    }

    /** Ends the touch and returns the tab it chose: the one nearest the lens. */
    fun pointerUp(time: Double): Int {
        val r = reported ?: return selected
        selected = nearestTab(clampToBar(fromBarX(r.first)))
        reported = null
        pending.addLast(TouchEvent(TouchKind.Up, time, null))
        return selected
    }

    /** Ends the touch without choosing a tab. */
    fun pointerCancel(time: Double) {
        if (reported == null) return
        reported = null
        pending.addLast(TouchEvent(TouchKind.Up, time, null))
    }

    /** The selection changed from outside (or a choice was not taken up). */
    fun select(index: Int) {
        val i = index.coerceIn(0, count - 1)
        if (i == selected) return
        selected = i
        if (touch == null && reported == null) {
            val x = lensX
            val v = lensVelocity
            anchor = tabCenter(selected)
            offset.configure(SelectionValues.CATCH_UP_RESPONSE, SelectionValues.CATCH_UP_DAMPING)
            offset.value = x - anchor
            offset.velocity = v
            offset.target = 0.0
            shadow.configure(SelectionValues.CATCH_UP_RESPONSE, SelectionValues.CATCH_UP_DAMPING)
            logAnchor(now)
        }
    }

    private fun apply(event: TouchEvent, t: Double) {
        when (event.kind) {
            TouchKind.Down -> {
                val x = lensX
                val v = lensVelocity
                val position = event.position!!
                touch = position
                touchStart = position
                pressTime = t
                glowCenter = position
                startTab = nearestTab(clampToBar(position.first))
                leftStartTab = false
                spread.snap(0.0)
                hangUntil = Double.NEGATIVE_INFINITY
                anchor = clampToBar(position.first)
                anchorVelocity = 0.0
                anchorLog.clear()
                offset.configure(SelectionValues.CATCH_UP_RESPONSE, SelectionValues.CATCH_UP_DAMPING)
                offset.value = x - lensAnchor
                offset.velocity = v
                offset.target = 0.0
                shadow.configure(SelectionValues.CATCH_UP_RESPONSE, SelectionValues.CATCH_UP_DAMPING)
                logAnchor(t)
            }

            TouchKind.Move -> {
                if (touch == null) return
                touch = event.position
                glowCenter = event.position
                val position = event.position!!
                val a = clampToBar(position.first)
                if (a != anchor) {
                    shadow.configure(SelectionValues.TRAIL_RESPONSE, SelectionValues.TRAIL_DAMPING)
                }
                anchor = a
                logAnchor(t)
            }

            TouchKind.Up -> {
                if (touch == null) return
                val held = pressTime?.let { t - it } ?: 1.0
                hangUntil = if (held < SelectionValues.LENS_HANG_TIME_SEC) {
                    t + SelectionValues.LENS_HANG_TIME_SEC
                } else {
                    t
                }
                release()
                logAnchor(t)
            }
        }
    }

    private fun release() {
        val x = lensX
        val v = lensVelocity
        touch = null
        val catchingUp = abs(offset.value) > 20.0
        anchor = tabCenter(selected)
        anchorVelocity = 0.0
        anchorLog.clear()
        val (r, z) = if (catchingUp) {
            SelectionValues.CATCH_UP_RESPONSE to SelectionValues.CATCH_UP_DAMPING
        } else {
            SelectionValues.CATCH_UP_RESPONSE to SelectionValues.CATCH_UP_DAMPING
        }
        offset.configure(r, z)
        offset.value = x - anchor
        offset.velocity = v
        offset.target = 0.0
        shadow.configure(r, z)
    }

    private fun logAnchor(t: Double) {
        anchorLog.addLast(t to anchor)
        while (anchorLog.size > 2 && t - anchorLog.elementAt(1).first > 0.1) {
            anchorLog.removeFirst()
        }
    }

    /** Where the lens belonged at [t] (the anchor, as touches moved it). */
    private fun anchorAt(t: Double): Double {
        var earliest = anchor
        for ((time, a) in anchorLog.toList().asReversed()) {
            if (time <= t) return a
            earliest = a
        }
        return earliest
    }

    // ---------------------------------------------------------------- frame

    /**
     * Advances everything to [now] seconds (same clock as touch times).
     * Returns whether anything is still moving.
     */
    fun tick(now: Double): Boolean {
        if (!started) {
            started = true
            this.now = now
        }
        val elapsed = max(now - this.now, 0.0)
        var start = now - (if (idle) min(elapsed, SelectionValues.FIRST_STEP_SEC) else min(elapsed, 0.1))

        fun timeOf(e: TouchEvent): Double? {
            val t = e.time
            return if (t < now - SelectionValues.TOUCH_TIME_PAST_SEC || t > now + 0.05) null else t
        }

        if (idle) {
            for (e in pending) {
                val t = timeOf(e)
                if (t != null) start = min(start, max(t, now - 0.05))
            }
        }
        var t = start
        for (e in pending) {
            val te = (timeOf(e) ?: (start + now) / 2.0).coerceIn(t, now)
            advance(t, te)
            apply(e, te)
            t = te
        }
        pending.clear()
        advance(t, now)
        this.now = now

        // The finger's speed along the bar over the last 50 ms of frames.
        if (touch != null) {
            history.addLast(now to lensAnchor)
            while (history.size > 2 && now - history.first().first > SelectionValues.VELOCITY_WINDOW_SEC) {
                history.removeFirst()
            }
            anchorVelocity = slope(history)
        }

        idle = !isActive
        return !idle
    }

    /** Steps every spring from [t0] to [t1], splitting at the lift/catch-up starts. */
    private fun advance(t0: Double, t1: Double) {
        if (t1 <= t0) return
        val pressed = pressTime
        val splits = mutableListOf<Double>()
        if (pressed != null && touch != null) {
            splits += pressed + SelectionValues.LIFT_DELAY_SEC
            splits += pressed + SelectionValues.CATCH_UP_DELAY_SEC
        }
        splits.removeAll { it <= t0 || it >= t1 }
        splits.sort()
        var a = t0
        for (b in splits + t1) {
            step(a, b - a)
            a = b
        }
    }

    private fun step(t: Double, dt: Double) {
        val down = touch != null
        val since = pressTime?.let { t - it } ?: Double.POSITIVE_INFINITY

        // Platter.
        val (sr, sz) = if (down) {
            swellResponse to swellDamping
        } else {
            unswellResponse to unswellDamping
        }
        scale.configure(sr, sz)
        scale.target = if (down && !reduceMotion) SelectionValues.PRESSED_SCALE else 1.0
        var kx = 0.0
        var ky = 0.0
        if (down && !reduceMotion) {
            val p = touch!!
            val movedX = p.first - touchStart.first
            val movedY = p.second - touchStart.second
            val outX = max(max(-p.first, p.first - width), 0.0)
            val outY = max(max(-p.second, p.second - height), 0.0)
            val sideX = if (movedX != 0.0) sign(movedX) else if (p.first < width / 2.0) -1.0 else 1.0
            val sideY = if (movedY != 0.0) sign(movedY) else if (p.second < height / 2.0) -1.0 else 1.0
            kx = sideX * (SelectionValues.STRETCH_PER_POINT * abs(movedX) +
                SelectionValues.STRETCH_PER_OUTSIDE_POINT * outX)
            ky = sideY * (SelectionValues.STRETCH_PER_POINT * abs(movedY) +
                SelectionValues.STRETCH_PER_OUTSIDE_POINT * outY)
        }
        val (kr, kz) = if (down) {
            SelectionValues.STRETCH_RESPONSE to SelectionValues.STRETCH_DAMPING
        } else {
            unswellResponse to unswellDamping
        }
        stretchX.configure(kr, kz)
        stretchX.target = kx
        stretchY.configure(kr, kz)
        stretchY.target = ky

        // Lift and lens bounds: a frame after a touch, while held or hanging.
        val hanging = !down && t < hangUntil
        val lifted = !reduceMotion && ((down && since >= SelectionValues.LIFT_DELAY_SEC) || hanging)
        lift.target = if (lifted) 1.0 else if (down) lift.target else 0.0
        val (gr, gz) = if (hanging) {
            hangGrowthResponse to 1.0
        } else {
            liftResponse to liftDamping
        }
        growth.configure(gr, gz)
        growth.target = lift.target
        val (pr, pz) = if (down) {
            SelectionValues.PRESS_RISE_RESPONSE to SelectionValues.PRESS_RISE_DAMPING
        } else {
            SelectionValues.PRESS_FALL_RESPONSE to SelectionValues.PRESS_FALL_DAMPING
        }
        press.configure(pr, pz)
        press.target = if (down) 1.0 else 0.0

        // The glow spreads once the (trailing) lens has left the start tab.
        leftStartTab = leftStartTab || (down && nearestTab(shadow.value) != startTab)
        spread.configure(SelectionValues.SPREAD_RESPONSE, SelectionValues.SPREAD_DAMPING)
        spread.target = if (down) (if (leftStartTab) 1.0 else 0.0) else 3.0

        flex.aim()

        shadow.target = anchorAt(t - SelectionValues.TRAIL_DELAY_SEC)

        // The lens waits a moment before moving to a touch; slices ≤ 4 ms so
        // the flex follows the lens's acceleration closely.
        val waiting = down && since < SelectionValues.CATCH_UP_DELAY_SEC
        val slices = max(1, ceil(dt / SelectionValues.MAX_SLICE_SEC).toInt())
        val h = dt / slices
        for (i in 0 until slices) {
            for (s in springs) {
                if (waiting && (s === offset || s === shadow)) continue
                s.step(h)
            }
            flex.kick(shadowScreenVelocity, h, reduceMotion)
        }
    }

    /** How fast UIKit's trailing lens would move on screen (drives the flex). */
    private val shadowScreenVelocity: Double
        get() {
            val kx = abs(stretchX.value)
            val ky = abs(stretchY.value)
            val kxv = sign(stretchX.value) * stretchX.velocity
            val kyv = sign(stretchY.value) * stretchY.velocity
            val l = scale.value
            val lv = scale.velocity
            val sx = l * (1 + kx) / (1 + ky)
            val sxv = lv * (1 + kx) / (1 + ky) +
                l * kxv / (1 + ky) -
                l * (1 + kx) * kyv / ((1 + ky) * (1 + ky))
            val driftV = SelectionValues.DRIFT_PER_STRETCH * width * stretchX.velocity
            return driftV + shadow.velocity * sx + (shadow.value - width / 2.0) * sxv
        }

    private fun slope(samples: Iterable<Pair<Double, Double>>): Double {
        val list = samples.toList()
        val n = list.size
        if (n < 2) return 0.0
        var mt = 0.0
        var mx = 0.0
        for ((t, x) in list) {
            mt += t
            mx += x
        }
        mt /= n
        mx /= n
        var num = 0.0
        var den = 0.0
        for ((t, x) in list) {
            num += (t - mt) * (x - mx)
            den += (t - mt) * (t - mt)
        }
        return if (den == 0.0) 0.0 else num / den
    }

    // ---------------------------------------------------------------- outputs

    /** The platter's swell alone (1 at rest, 1.0355 pressed). */
    val platterScale: Double get() = scale.value

    private val kx: Double get() = abs(stretchX.value)
    private val ky: Double get() = abs(stretchY.value)

    /** The platter's scale along x, with its stretch toward the finger. */
    val platterScaleX: Double get() = scale.value * (1 + kx) / (1 + ky)

    /** The platter's scale along y, with its stretch toward the finger. */
    val platterScaleY: Double get() = scale.value * (1 + ky) / (1 + kx)

    /** The platter's translation toward the finger. */
    val platterDrift: Pair<Double, Double>
        get() = SelectionValues.DRIFT_PER_STRETCH * stretchX.value * width to
            SelectionValues.DRIFT_PER_STRETCH * stretchY.value * height

    /** Maps platter coordinates to where they are drawn. */
    fun toBar(x: Double, y: Double): Pair<Double, Double> {
        val d = platterDrift
        return (width / 2.0 + d.first + (x - width / 2.0) * platterScaleX) to
            (height / 2.0 + d.second + (y - height / 2.0) * platterScaleY)
    }

    /** 0 for the frosted resting pill, 1 for clear glass (UIKit's lift). */
    val liftProgress: Double get() = lift.value.coerceIn(0.0, 1.0)

    /** Same as [liftProgress] (field shader's `clear`). */
    val clear: Double get() = liftProgress

    /** How far the lens's bounds have grown from the pill's (0 to 1). */
    val lensGrowth: Double get() = growth.value

    /** How pressed the bar is, 0 to 1: the wash and glow follow. */
    val pressAmount: Double get() = press.value.coerceIn(0.0, 1.0)

    /** The lens's flex scale (x, y) as drawn. */
    val flexScale: Pair<Double, Double> get() = flex.scale

    /** The lens's flex drift (points) as drawn. */
    val flexDrift: Double get() = flex.drift

    /** The fingertip glow's center in row coordinates (null before any touch). */
    var glowCenter: Pair<Double, Double>? = null
        private set

    private var startTab = 0
    private var leftStartTab = false

    /** The glow's diameter on screen (points). */
    val glowSize: Double
        get() = SelectionValues.GLOW_DIAMETER * (1 + spread.value) * platterScaleX

    /** The glow's blur (gaussian sigma) on screen. */
    val glowSigma: Double get() = SelectionValues.GLOW_BLUR * platterScaleX

    /** The glow's opacity. */
    val glowAlpha: Double
        get() = SelectionValues.GLOW_OPACITY * pressAmount *
            (1 - spread.value.coerceIn(0.0, 1.0) / 2.0)

    /**
     * The lens in platter coordinates: the pill grown by the lift, with the
     * flex scale, drifted by the flex. UIKit's lens grows 8 pt past the pill
     * all round, rising 4 pt out of its 62 pt bar (physics.dart `lensInPlatter`).
     */
    val lensInPlatter: Rect
        get() {
            val g = max(growth.value, -0.25)
            val side = SelectionValues.LIFT_OUTSET * g
            val up = (SelectionValues.LIFT_OUTSET - inset + inset) * g
            val down = (SelectionValues.LIFT_OUTSET - inset + inset) * g
            val (fx, fy) = flex.scale
            val cx = lensX + flex.drift
            val cy = tabMiddle + (down - up) / 2.0
            return Rect(
                cx - (pillWidth + 2 * side) * fx / 2.0,
                cy - (pillHeight + up + down) * fy / 2.0,
                cx + (pillWidth + 2 * side) * fx / 2.0,
                cy + (pillHeight + up + down) * fy / 2.0,
            )
        }

    /** The lens outline, in row coordinates (through the platter's transform). */
    val lensRect: Rect
        get() {
            val r = lensInPlatter
            val c = toBar(r.centerX, r.centerY)
            return Rect(
                c.first - r.width * platterScaleX / 2.0,
                c.second - r.height * platterScaleY / 2.0,
                c.first + r.width * platterScaleX / 2.0,
                c.second + r.height * platterScaleY / 2.0,
            )
        }

    /** The platter's outline, in row coordinates. */
    val platterRect: Rect
        get() {
            val c = toBar(width / 2.0, height / 2.0)
            return Rect(
                c.first - width * platterScaleX / 2.0,
                c.second - height * platterScaleY / 2.0,
                c.first + width * platterScaleX / 2.0,
                c.second + height * platterScaleY / 2.0,
            )
        }

    /** A rectangle in row coordinates. */
    data class Rect(val left: Double, val top: Double, val right: Double, val bottom: Double) {
        val width: Double get() = right - left
        val height: Double get() = bottom - top
        val centerX: Double get() = (left + right) / 2.0
        val centerY: Double get() = (top + bottom) / 2.0
    }

    private enum class TouchKind { Down, Move, Up }

    private class TouchEvent(val kind: TouchKind, val time: Double, val position: Pair<Double, Double>?)

    private companion object {
        // Swell/unswell converted from UIKit's physical springs once
        // (physics.dart:186-193 via `_r`/`_z`): response 0.27 s / z 0.625 up,
        // response 0.405 s-ish / z 0.9 down — recomputed exactly below.
        val swellResponse: Double = 2.0 * Math.PI / sqrt(SelectionValues.SWELL_STIFFNESS)
        val swellDamping: Double = SelectionValues.SWELL_DAMPING /
            (2.0 * sqrt(SelectionValues.SWELL_STIFFNESS))
        val unswellResponse: Double = 2.0 * Math.PI / sqrt(SelectionValues.UNSWELL_STIFFNESS)
        val unswellDamping: Double = SelectionValues.UNSWELL_DAMPING /
            (2.0 * sqrt(SelectionValues.UNSWELL_STIFFNESS))
        val liftResponse: Double = 2.0 * Math.PI / sqrt(SelectionValues.LIFT_STIFFNESS)
        val liftDamping: Double = SelectionValues.LIFT_DAMPING /
            (2.0 * sqrt(SelectionValues.LIFT_STIFFNESS))
        val hangGrowthResponse: Double =
            2.0 * Math.PI / sqrt(SelectionValues.HANG_GROWTH_STIFFNESS)
    }
}
