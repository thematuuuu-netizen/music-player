package com.spike.glass.design.selection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max

/**
 * Verification values are UIKit's (iOS 26.5 simulator), logged every frame
 * from liquidum's own tests — direct port of
 * `.spike-refs/liquidum/test/tab_bar_physics_test.dart` (MIT).
 * The iOS bar: 398×62 pt, four tabs.
 */
class TabSelectionPhysicsTest {

    private fun makePhysics(selected: Int = 0): TabSelectionPhysics =
        TabSelectionPhysics(count = 4, selectedIndex = selected).apply {
            layout(BAR_W, BAR_H, 4)
        }

    /**
     * liquidum sizes a tab's resting pill by overlapping its neighbours, and the
     * overlap depends on the tab count (`physics.dart:82-89`): `8·(n−1)` up to
     * three, `40` at four, `33` at five and above.
     *
     * The old `pillWidth` used `40` for every count above three. For this app's
     * five tabs that made each pill 1.4 dp too wide and pushed every centre
     * outward from the middle — the "pill oversized vs its capsule" the phone
     * verdict named. This pins the five-tab case, which the four-tab
     * [tabLayoutMatchesUITabBar] could not catch.
     */
    @Test
    fun fiveTabOverlapMatchesLiquidum() {
        val p = TabSelectionPhysics(count = 5, selectedIndex = 2).apply {
            layout(BAR_W, BAR_H, 5)
        }
        // (398 - 2·4 + 33) / 5 = 84.6
        assertClose(84.6, p.pillWidth, 1e-9, "5-tab pillWidth")
        // Not the four-tab overlap: using 40 here would give 86.0.
        assertTrue(
            "five tabs must use liquidum's 33pt overlap, not 40 " +
                "(40 would give 86.0, got ${p.pillWidth})",
            abs(p.pillWidth - 86.0) > 0.1,
        )
    }

    /** The four-tab overlap stays liquidum's 40 (regression guard on the fix). */
    @Test
    fun fourTabOverlapStillUses40() {
        val p = makePhysics()
        // (398 - 8 + 40) / 4 = 107.5
        assertClose(107.5, p.pillWidth, 1e-9, "4-tab pillWidth")
    }

    /** Runs [physics] at 120 Hz from [from] for [seconds]; returns the end time. */
    private fun run(physics: TabSelectionPhysics, from: Double, seconds: Double): Double {
        var t = from
        val frames = (seconds * 120).toInt()
        for (i in 0 until frames) {
            t += 1.0 / 120.0
            physics.tick(t)
        }
        return t
    }

    private fun assertClose(expected: Double, actual: Double, epsilon: Double, label: String = "") {
        assertTrue("$label expected=$expected actual=$actual", abs(expected - actual) <= epsilon)
    }

    @Test
    fun tabLayoutMatchesUITabBar() {
        val p = makePhysics()
        assertClose(107.5, p.pillWidth, 1e-9, "pillWidth")
        assertClose(54.0, p.pillHeight, 1e-9, "pillHeight")
        assertClose(57.75, p.tabCenter(0), 0.01, "tab0")
        assertClose(340.25, p.tabCenter(3), 0.01, "tab3")
        assertClose(151.92, p.tabCenter(1), 0.01, "tab1")
    }

    @Test
    fun pressingLiftsThePillIntoALensTheNativeSize() {
        val p = makePhysics()
        p.tick(0.0)
        assertClose(107.5, p.lensRect.width, 1e-9, "rest width")
        assertClose(54.0, p.lensRect.height, 1e-9, "rest height")
        p.pointerDown(57.75, 31.0, 0.0)
        run(p, 0.0, 1.2)
        assertClose(1.0355, p.platterScale, 1e-4, "platterScale")
        // UIKit, settled: 123.5×70 pt bounds in a platter scaled 1.0355,
        // drawn 127.89×72.49 pt.
        assertClose(127.89, p.lensRect.width, 0.05, "lens w")
        assertClose(72.49, p.lensRect.height, 0.05, "lens h")
        assertClose(1.0, p.liftProgress, 1e-3, "lift")
        // Under the finger (liquidum keeps it there; UIKit's swollen platter
        // would carry it to 52.73 — a documented deviation).
        assertClose(57.75, p.lensRect.centerX, 0.01, "lens cx")
    }

    @Test
    fun platterSwellsWithAnOvershootAndSettlesBackUnder() {
        val p = makePhysics()
        p.tick(0.0)
        p.pointerDown(200.0, 31.0, 0.0)
        var t = 0.0
        var peak = 0.0
        for (i in 0 until 60) {
            t += 1.0 / 120.0
            p.tick(t)
            peak = maxOf(peak, p.platterScale)
        }
        // UIKit peaks at 1.0384 about 0.2 s in.
        assertClose(1.0384, peak, 0.0006, "peak")
        t = run(p, t, 0.5)
        p.pointerUp(t)
        var low = 2.0
        for (i in 0 until 60) {
            t += 1.0 / 120.0
            p.tick(t)
            low = minOf(low, p.platterScale)
        }
        // And dips about 9 % of the swell below rest on release.
        assertClose(1 - 0.0355 * 0.094, low, 0.0008, "dip")
    }

    @Test
    fun lensFollowsTheFingerOneToOneOnceItHasCaughtUp() {
        val p = makePhysics()
        p.tick(0.0)
        p.pointerDown(60.0, 31.0, 0.0)
        var t = run(p, 0.0, 1.5)
        var x = 60.0
        while (x <= 250.0) {
            p.pointerMove(x, 31.0, t)
            t += 1.0 / 120.0
            p.tick(t)
            val drawn = p.toBar(p.lensX, 0.0).first
            assertClose(x, drawn, 1e-3, "follow x=$x")
            x += 3.0
        }
    }

    @Test
    fun lensStopsWhereTheRestingPillMeetsThePlatterEdge() {
        val p = makePhysics(selected = 3)
        p.tick(0.0)
        p.pointerDown(340.0, 31.0, 0.0)
        var t = run(p, 0.0, 1.5)
        p.pointerMove(430.0, 31.0, t)
        t = run(p, t, 1.5)
        assertClose(BAR_W - 53.75, p.lensX, 1e-3, "clamped lensX")
        // The platter stretches and drifts after the finger: 90 pt moved,
        // 32 pt of it past the end.
        val k = 2.77e-5 * 90 + 8.2e-5 * 32
        val drift = p.platterDrift.first
        assertClose(1.075 * k * BAR_W, drift, 0.01, "drift")
        assertClose(1.0355 * (1 + k), p.platterScaleX, 1e-4, "scaleX")
        assertClose(1.0355 / (1 + k), p.platterScaleY, 1e-4, "scaleY")
    }

    @Test
    fun tapSelectsTheTappedTabAndStaysClearForTheHangTime() {
        val p = makePhysics()
        p.tick(0.0)
        p.pointerDown(246.0, 31.0, 0.0)
        var t = run(p, 0.0, 0.05)
        assertEquals(2, p.pointerUp(t))
        t = run(p, t, 0.15)
        // Within the hang time the lens is still clear.
        assertTrue("clear=${p.clear}", p.clear > 0.9)
        t = run(p, t, 1.6)
        assertTrue("clear=${p.clear}", p.clear < 0.01)
        assertClose(p.tabCenter(2), p.lensX, 0.05, "settled lensX")
        assertClose(107.5, p.lensInPlatter.width, 0.05, "rest w")
        assertClose(54.0, p.lensInPlatter.height, 0.05, "rest h")
        assertFalse("isActive", p.isActive)
    }

    @Test
    fun releasingADragPicksTheNearestTabAndDropsTheLens() {
        val p = makePhysics()
        p.tick(0.0)
        p.pointerDown(57.75, 31.0, 0.0)
        var t = run(p, 0.0, 0.5)
        p.pointerMove(180.0, 31.0, t)
        t = run(p, t, 0.3)
        assertEquals(1, p.pointerUp(t))
        t = run(p, t, 2.5)
        assertClose(p.tabCenter(1), p.lensRect.centerX, 0.05, "lens cx")
        assertClose(107.5, p.lensRect.width, 0.05, "lens w")
        assertClose(54.0, p.lensRect.height, 0.05, "lens h")
        assertClose(1.0, p.platterScale, 1e-4, "scale")
        assertFalse("isActive", p.isActive)
    }

    @Test
    fun springsStepTheSameAtAnyFrameRate() {
        fun make(): GlassSpring = GlassSpring(response = 0.3, dampingRatio = 0.6).apply { target = 1.0 }
        val a = make()
        val b = make()
        repeat(12) { a.step(1.0 / 120.0) }
        repeat(3) { b.step(1.0 / 30.0) }
        assertClose(a.value, b.value, 1e-9, "value")
        assertClose(a.velocity, b.velocity, 1e-9, "velocity")
        // UIKit's lift spring is critically damped with a 0.25 s response.
        val lift = GlassSpring.physical(
            mass = 1.0,
            stiffness = SelectionValues.LIFT_STIFFNESS,
            damping = SelectionValues.LIFT_DAMPING,
        )
        assertClose(0.25, lift.response, 1e-6, "lift response")
        assertClose(1.0, lift.dampingRatio, 1e-5, "lift z")
    }

    @Test
    fun pressWashesAndGlowsAsUIKitDoesUnderTheFinger() {
        val p = makePhysics()
        p.tick(0.0)
        assertClose(0.0, p.pressAmount, 1e-12, "press at rest")
        p.pointerDown(57.75, 31.0, 0.0)
        // UIKit: up within 0.18 s (0.51 at 50 ms, 0.95 at 100 ms).
        run(p, 0.0, 0.1)
        assertClose(0.93, p.pressAmount, 0.04, "press@100ms")
        var t = run(p, 0.1, 0.5)
        assertClose(1.0, p.pressAmount, 1e-3, "press@600ms")
        assertEquals(57.75, p.glowCenter!!.first, 1e-9)
        // 93 pt in the swollen platter, at 0.2845.
        assertClose(96.3, p.glowSize, 0.05, "glow size")
        assertClose(0.2845, p.glowAlpha, 1e-3, "glow alpha")

        // Leaving the tab spreads it to twice the size, at half the opacity.
        var x = 57.75
        while (x <= 250.0) {
            p.pointerMove(x, 31.0, t)
            t = run(p, t, 1.0 / 60.0)
            x += 2.0
        }
        t = run(p, t, 1.0)
        assertClose(193.6, p.glowSize, 0.5, "spread size")
        assertClose(0.1422, p.glowAlpha, 1e-3, "spread alpha")

        // Let go: it stays where the finger left, spreads to four times and
        // fades over about half a second.
        p.pointerUp(t)
        t = run(p, t, 0.15)
        assertTrue("press=${p.pressAmount}", p.pressAmount in 0.3..0.8)
        t = run(p, t, 1.2)
        assertClose(0.0, p.pressAmount, 1e-3, "press faded")
        assertClose(249.75, p.glowCenter!!.first, 1e-6, "glow stays")
        assertClose(372.0, p.glowSize, 1.0, "final glow size")
    }

    @Test
    fun pressThatStaysOnItsTabKeepsTheGlowSmall() {
        val p = makePhysics()
        p.tick(0.0)
        p.pointerDown(57.75, 31.0, 0.0)
        var t = run(p, 0.0, 0.3)
        p.pointerMove(90.0, 31.0, t)
        t = run(p, t, 1.0)
        // (The platter stretches a little toward the finger.)
        assertClose(96.3, p.glowSize, 0.2, "glow size")
    }

    @Test
    fun movingRightFlattensTheLensStoppingMakesItTall() {
        val p = makePhysics()
        p.tick(0.0)
        p.pointerDown(57.75, 31.0, 0.0)
        var t = run(p, 0.0, 1.2)
        val restHeight = p.lensRect.height
        // 800 pt/s for 0.35 s, sampled at 120 Hz.
        var x = 57.75
        var minHeight = Double.POSITIVE_INFINITY
        for (i in 0 until 42) {
            x += 800.0 / 120.0
            p.pointerMove(x, 31.0, t)
            t += 1.0 / 120.0
            p.tick(t)
            minHeight = minOf(minHeight, p.lensRect.height)
        }
        assertTrue("min=$minHeight rest=$restHeight", minHeight < restHeight - 10)
        var maxHeight = 0.0
        for (i in 0 until 60) {
            t += 1.0 / 120.0
            p.tick(t)
            maxHeight = maxOf(maxHeight, p.lensRect.height)
        }
        assertTrue("max=$maxHeight rest=$restHeight", maxHeight > restHeight + 5)
    }

    private companion object {
        const val BAR_W = 398.0
        const val BAR_H = 62.0
    }

    /**
     * P-013: a selection that arrives from **outside** the tab bar (deep link,
     * restored state, a "next tab" gesture, a programmatic jump) must move the
     * lens without inflating anything. Icons only enlarge while a finger is
     * down and the awakened selection passes over them, exactly as liquidum.
     */
    @Test
    fun programmaticSelectionDoesNotInflateTheSwell() {
        val p = makePhysics(selected = 0)
        // Settle at rest first.
        val t = run(p, 0.0, 1.5)
        assertClose(1.0, p.platterScale, 1e-4, "swell at rest")

        // No pointerDown: this is the programmatic path.
        p.select(3)
        var now = t
        var maxSwell = 1.0
        repeat(240) {
            now += 1.0 / 120.0
            p.tick(now)
            maxSwell = max(maxSwell, p.platterScale)
        }

        assertClose(1.0, maxSwell, 1e-4, "programmatic select must never swell")
        assertClose(0.0, p.pressAmount, 1e-9, "programmatic select must not press")
        assertClose(1.0, p.platterScale, 1e-4, "swell back at rest after the jump")
        assertEquals("the lens must still land on the new tab", 3, p.selectedIndex)
    }

    /** The contrast: with a finger down the same jump DOES swell (touch only). */
    @Test
    fun touchDrivenSelectionIsTheOnlyThingThatSwells() {
        val p = makePhysics(selected = 0)
        var t = run(p, 0.0, 1.0)
        p.pointerDown(50.0, BAR_H / 2.0, t)
        var maxSwell = 1.0
        repeat(120) {
            t += 1.0 / 120.0
            p.tick(t)
            maxSwell = max(maxSwell, p.platterScale)
        }
        assertTrue("a held finger must grow the platter, got $maxSwell", maxSwell > 1.005)
    }

    /**
     * P-013 / P-004: enlargement exists only under a finger, and the capsule
     * moves opposite it.
     */
    @Test
    fun iconEnlargementIsZeroWithoutAFinger() {
        val p = makePhysics(selected = 0)
        run(p, 0.0, 1.0)
        for (i in 0 until 4) assertEquals("tab $i at rest", 0.0, p.iconEnlargement(i), 0.0)
        assertEquals(0.0, p.maxIconEnlargement, 0.0)
    }

    @Test
    fun iconUnderTheAwakenedLensEnlargesAndTheCapsuleGivesWay() {
        val p = makePhysics(selected = 0)
        var t = run(p, 0.0, 1.0)
        p.pointerDown(p.tabCenter(0), BAR_H / 2.0, t)
        t = run(p, t, 0.6)

        val under = p.iconEnlargement(0)
        assertTrue("the icon under the lens must enlarge, got $under", under > 0.5)
        // A far icon is untouched.
        assertEquals("far icon", 0.0, p.iconEnlargement(3), 1e-6)

        // Opposite motion: the capsule at full icon enlargement is smaller than
        // the platter scale alone would put it.
        val alone = p.platterScale
        assertTrue(
            "capsule must give way as icons grow (alone=$alone, combined=${p.capsuleSwell})",
            p.capsuleSwell < alone,
        )
    }

    @Test
    fun iconGrowthFallsOffWithDistance() {
        val p = makePhysics(selected = 0)
        var t = run(p, 0.0, 1.0)
        p.pointerDown(p.tabCenter(0), BAR_H / 2.0, t)
        t = run(p, t, 0.6)
        val near = p.iconEnlargement(0)
        val next = p.iconEnlargement(1)
        assertTrue("neighbour must grow less than the lensed icon ($next < $near)", next < near)
    }

    /** Reduced motion disables enlargement entirely. */
    @Test
    fun reducedMotionDisablesIconEnlargement() {
        val p = makePhysics(selected = 0)
        p.reduceMotion = true
        var t = run(p, 0.0, 0.5)
        p.pointerDown(p.tabCenter(0), BAR_H / 2.0, t)
        t = run(p, t, 0.6)
        assertEquals(0.0, p.iconEnlargement(0), 0.0)
    }
}
