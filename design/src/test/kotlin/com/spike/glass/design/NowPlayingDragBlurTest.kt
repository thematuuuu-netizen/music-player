package com.spike.glass.design

import com.spike.glass.design.physics.nowPlayingDragBlurRadiusDp
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NowPlayingDragBlurTest {
    @Test
    fun pageBlurIsClearWhenPageHasLeftAndWhileInactive() {
        assertEquals(0f, nowPlayingDragBlurRadiusDp(0f, isAnimatingOrDragging = true))
        assertEquals(0f, nowPlayingDragBlurRadiusDp(1f, isAnimatingOrDragging = false))
        assertEquals(0f, nowPlayingDragBlurRadiusDp(0.5f, isAnimatingOrDragging = false))
        assertEquals(16f, nowPlayingDragBlurRadiusDp(1f, isAnimatingOrDragging = true))
    }

    @Test
    fun blurStartsStrongOnSmallDragThenDecreasesMonotonicallyAsPageLeaves() {
        val dragFractions = listOf(0.02f, 0.1f, 0.25f, 0.5f, 0.75f, 0.9f, 1f)
        val blurByDrag = dragFractions.map { drag ->
            nowPlayingDragBlurRadiusDp(
                remainingPageProgress = 1f - drag,
                isAnimatingOrDragging = true,
            )
        }
        assertEquals(15.68f, blurByDrag.first(), 0.001f)
        assertEquals(0f, blurByDrag.last())
        assertTrue(blurByDrag.all { it in 0f..16f })
        assertTrue(blurByDrag.zipWithNext().all { (earlier, later) -> later <= earlier })
    }

    @Test
    fun invalidMaximumCannotCreateNegativeOrNonFiniteBlurRadius() {
        assertEquals(0f, nowPlayingDragBlurRadiusDp(0.5f, true, maxRadiusDp = -4f))
        assertEquals(0f, nowPlayingDragBlurRadiusDp(0.5f, true, maxRadiusDp = Float.NaN))
    }

    @Test
    fun exactlyOneConditionalBlurNodeIsAttachedToTheSharedLibraryLayer() {
        val root = generateSequence(File(".").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").exists() }
            ?: error("repo root not found")
        val activity = File(root, "app/src/main/kotlin/com/spike/glass/app/MainActivity.kt").readText()
        val nowPlaying = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt").readText()
        assertEquals(1, Regex("Modifier\\.blur\\(").findAll(activity).count())
        assertTrue(activity.contains("val transientPageBlurModifiers = remember"))
        assertTrue(activity.contains("Modifier.blur(radius.dp)"))
        assertTrue(activity.contains(".then(transientPageBlur)"))
        assertTrue(!nowPlaying.contains("Modifier.blur("), "do not add per-surface or per-control blur nodes")
    }

    @Test
    fun dragDismissUsesEmptyGradientAreasAndExcludesArtworkAndControls() {
        val root = generateSequence(File(".").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").exists() }
            ?: error("repo root not found")
        val nowPlaying = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt").readText()
        val activity = File(root, "app/src/main/kotlin/com/spike/glass/app/MainActivity.kt").readText()
        assertTrue(!nowPlaying.contains("size.width * 0.06f"), "drag must not be restricted to narrow side gutters")
        assertTrue(nowPlaying.contains("latestArtworkBoundsWindow"))
        assertTrue(nowPlaying.contains("artworkBounds.contains(downInWindow)"))
        assertTrue(nowPlaying.contains("awaitFirstDown(requireUnconsumed = true)"))
        assertTrue(nowPlaying.contains("val topSafePx = 88.dp.toPx()"))
        assertTrue(nowPlaying.contains("val bottomSafePx = 278.dp.toPx()"))
        assertTrue(nowPlaying.contains("size.height * 0.15f"))
        assertTrue(nowPlaying.contains("0.9f * density.density"))
        assertTrue(nowPlaying.contains("latestTransitionProgress < 0.95f"))
        assertTrue(activity.contains("state.nowPlayingDragProgress = (1f - fraction).coerceIn(0f, 1f)"))
        assertTrue(activity.contains("state.nowPlayingDragActive = true"))
    }

    @Test
    fun capsuleMorphUsesMeasuredDockBoundsAndAnimatesScaleTranslationAndCorners() {
        val root = generateSequence(File(".").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").exists() }
            ?: error("repo root not found")
        val nowPlaying = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt").readText()
        val dock = File(root, "app/src/main/kotlin/com/spike/glass/app/glass/FloatingGlassDock.kt").readText()
        assertTrue(dock.contains("currentOnMiniPlayerBoundsChanged(it.boundsInWindow())"))
        assertTrue(nowPlaying.contains("nowPlayingCapsuleMorph(shapeProgress, miniPlayerBoundsInRoot, cornerSteps)"))
        assertTrue(nowPlaying.contains("scaleX = startScaleX + (1f - startScaleX) * p"))
        assertTrue(nowPlaying.contains("translationX = (start.center.x - size.width / 2f) * (1f - p)"))
        assertTrue(nowPlaying.contains("shape = cornerShapes[roundedCornerIndex]"))
    }
}
