package com.spike.glass.design

import com.spike.glass.design.physics.GlassPressPhysics
import com.spike.glass.design.physics.rubberBand
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * REDO §7 regression tests:
 * (a) [rubberBand] is the prompt's iOS function exactly (0→0, monotonic, always less than raw
 *     pull, asymptote below dimension, sign preserved);
 * (b) the mini-player press is liquidum's swell behaviour (never compression) with liquidum's
 *     scale and spring values (`glass_press.dart`).
 */
class OverScrollAndPressTest {

    private fun repoRoot(): File = generateSequence(File(".").absoluteFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle.kts").exists() }
        ?: error("repo root not found")

    // ---- §7a rubberBand (pure) ----

    @Test
    fun rubberBandZeroIsZero() {
        assertEquals(0f, rubberBand(0f, 1000f))
        assertEquals(0f, rubberBand(120f, 0f))
        assertEquals(0f, rubberBand(120f, -5f))
    }

    @Test
    fun rubberBandMonotonic() {
        val d = 800f
        var prev = 0f
        for (x in listOf(1f, 10f, 50f, 120f, 300f, 900f, 5000f)) {
            val y = rubberBand(x, d)
            assertTrue(y >= prev, "must not decrease as raw pull rises ($x -> $y < $prev)")
            prev = y
        }
    }

    @Test
    fun rubberBandAlwaysLessThanRawPull() {
        val d = 800f
        for (x in listOf(0.5f, 1f, 10f, 120f, 500f, 2000f, 100000f)) {
            assertTrue(abs(rubberBand(x, d)) < x, "damped must stay below raw pull ($x)")
            assertTrue(abs(rubberBand(-x, d)) < x, "sign-mirrored too ($x)")
        }
    }

    @Test
    fun rubberBandAsymptoteBelowDimension() {
        val d = 640f
        assertTrue(rubberBand(1e9f, d) < d, "asymptote must stay below the viewport")
        assertTrue(rubberBand(-1e9f, d) > -d)
    }

    @Test
    fun rubberBandSignPreservedAndExactFormula() {
        assertEquals(-rubberBand(250f, 700f), rubberBand(-250f, 700f))
        // Exact value of the prompt's function (c = 0.55): (1 - 1/(x*c/d + 1)) * d.
        val x = 250f; val d = 700f
        val expected = (1f - 1f / (x * 0.55f / d + 1f)) * d
        assertEquals(expected, rubberBand(x, d))
    }

    // ---- §7b press = liquidum's swell, never compression ----

    @Test
    fun pressSwellIsNeverCompression() {
        val press = GlassPressPhysics(340.0, 62.0)
        press.pointerDown(170.0, 31.0)
        repeat(40) { press.tick(0.016) }
        assertTrue(press.scaleX >= 1.0f, "liquidum press SWELLS (scale >= 1), never compresses")
        assertTrue(press.scaleY >= 0.9999f, "no compression on either axis")
        press.pointerUp()
        repeat(200) { press.tick(0.016) }
        assertTrue(!press.isActive, "fully at rest after the gesture")
        assertTrue(kotlin.math.abs(press.scaleX - 1f) < 1e-3f, "springs back to identity")
    }

    @Test
    fun pressDragIsClampedAndSpringsBack() {
        val press = GlassPressPhysics(340.0, 62.0)
        press.pointerDown(170.0, 31.0)
        press.pointerMove(400.0, 31.0) // far drag
        repeat(60) { press.tick(0.016) }
        assertTrue(kotlin.math.abs(press.driftXDp) <= 3.0f, "drift clamped at 3pt (glass_press.dart:93)")
        press.pointerUp()
        repeat(200) { press.tick(0.016) }
        assertTrue(!press.isActive, "drag springs back and stops completely")
    }

    @Test
    fun pressValuesAreLiquidums() {
        val src = File(
            repoRoot(),
            "design/src/main/kotlin/com/spike/glass/design/physics/GlassControlsPhysics.kt",
        ).readText()
        // Scale and spring values, each matching `lib/src/glass_press.dart`.
        assertTrue(src.contains("541.54, 29.09"), "lift spring (glass_press.dart:67)")
        assertTrue(src.contains("246.74"), src.let { "small fall spring (glass_press.dart:38)" })
        assertTrue(src.contains("304.62"), "large fall spring (glass_press.dart:39)")
        assertTrue(src.contains("11.78") && src.contains("20.94"), "fall damping (glass_press.dart:38-40)")
        assertTrue(src.contains("16.0 - 12.0 * largeness"), "lift law (glass_press.dart:57-58)")
        assertTrue(src.contains("(longSide + liftDp) / longSide"), "swell scale (glass_press.dart:187-188)")
        assertTrue(src.contains("STRETCH_LIMIT * tanhSq"), "tanh stretch law (glass_press.dart:203)")
        assertTrue(src.contains("0.025") && src.contains("3.0"), "drift 0.025pt/pt cap 3 (glass_press.dart:91-93)")
    }

    @Test
    fun libraryOverscrollAndTabTransitionsCoverAllScrollPages() {
        val screens = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/ui/LibraryScreens.kt",
        ).readText()
        val overScroll = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/ui/SongListOverScroll.kt",
        ).readText()
        // A single parent connection handles all descendant library tabs and detail lists.
        assertEquals(1, Regex("SongListOverScrollState\\(").findAll(screens).count())
        assertTrue(screens.contains(".nestedScroll(overscroll)"))
        assertTrue(screens.contains("LocalOverscrollFactory provides null"), "disable platform stretch/glow")
        assertTrue(screens.contains("translationY = overscroll.displayOffsetPx.y"), "one-piece vertical translation")
        assertTrue(screens.contains("translationX = overscroll.displayOffsetPx.x"), "one-piece horizontal translation")
        assertTrue(overScroll.contains("0.55f / dimensionDp"), "Cupertino 0.55 rubber-band coefficient")
        assertTrue(overScroll.contains("override fun onPostScroll"), "nested-scroll edge capture")
        assertTrue(overScroll.contains("override fun onPreScroll"), "unwind-first on reverse movement")
        val sideEffect = overScroll.substringAfter("if (source == NestedScrollSource.SideEffect)")
            .substringBefore("return Offset.Zero")
        assertTrue(sideEffect.contains("edgeImpactStretch(available.x, viewport.x)"), "use the approved cap at first edge contact")
        assertTrue(sideEffect.contains("rawOffsetPx = flingStretchPx"), "show the capped stretch at edge contact")
        assertTrue(sideEffect.contains("flingEdgeReleaseStarted = true"), "mark the one-shot release path")
        assertTrue(sideEffect.contains("settle(Offset.Zero, bouncy = false)"), "start the direct-pull spring at edge contact")
        assertTrue(overScroll.contains("FLING_STRETCH_VIEWPORT_FRACTION = 0.12f"), "preserve the approved stretch cap")
        assertTrue(overScroll.contains("private fun edgeImpactStretch(deltaPx: Float, dimensionPx: Float)"), "cap each edge impact by viewport")
        val postFling = overScroll.substringAfter("override suspend fun onPostFling")
            .substringBefore("private fun unwind")
        val edgeReleaseComplete = postFling.substringAfter("if (flingEdgeReleaseStarted)")
            .substringBefore("if (rawOffsetPx != Offset.Zero)")
        assertTrue(edgeReleaseComplete.contains("return available"), "consume remaining fling after immediate release")
        assertTrue(!edgeReleaseComplete.contains("settle("), "do not defer spring start until fling completion")
        assertTrue(postFling.contains("settle(Offset(available.x, available.y), bouncy = false)"), "keep the direct-pull release path unchanged")
        assertTrue(overScroll.contains("Spring.DampingRatioLowBouncy"), "fling edge bounce spring")
        assertTrue(overScroll.contains("else 200f"), "settle spring")
        assertTrue(screens.contains("AnimatedContent("), "tab page switch uses a bounded transition")
        assertTrue(screens.contains("rememberSaveableStateHolder()"), "per-tab scroll state survives switching")
        val overlays = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/ui/ChromeAndSettingsOverlays.kt",
        ).readText()
        val searchPanel = overlays.substringAfter("fun SearchOverlayPanel(")
            .substringBefore("private fun SearchGroupLabel")
        val searchChrome = searchPanel.substringBefore("val resultChevronInk")
        val searchListParameters = searchPanel.substringAfter("LazyColumn(").substringBefore(") {")
        assertTrue(searchListParameters.contains(".nestedScroll(overscroll)"), "search results participate in the same rubber band")
        assertTrue(searchListParameters.contains("translationY = overscroll.displayOffsetPx.y"), "only the search list displays the fling stretch")
        assertTrue(searchPanel.contains("LocalOverscrollFactory provides null"), "disable competing platform stretch on search")
        assertTrue(!searchChrome.contains("overscroll.displayOffsetPx"), "search field and page remain stationary")
        assertTrue(screens.contains("dampingRatio = 0.86f, stiffness = 610f"), "UIKit fade spring response 0.255 / damping 0.86")
        assertTrue(screens.contains("translationY = overscroll.displayOffsetPx.y"), "tab transition leaves dock outside LibraryScreenHost")
    }
}
