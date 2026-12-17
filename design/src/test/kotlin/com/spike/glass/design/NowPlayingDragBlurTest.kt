package com.spike.glass.design

import com.spike.glass.design.physics.nowPlayingDragBlurRadiusDp
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NowPlayingDragBlurTest {
    @Test
    fun pageBlurIsAbsentAtBothRestingEndpointsAndWhileInactive() {
        assertEquals(0f, nowPlayingDragBlurRadiusDp(0f, isAnimatingOrDragging = true))
        assertEquals(0f, nowPlayingDragBlurRadiusDp(1f, isAnimatingOrDragging = true))
        assertEquals(0f, nowPlayingDragBlurRadiusDp(0.5f, isAnimatingOrDragging = false))
    }

    @Test
    fun pageBlurIsSingleBoundedPassStrengthTiedToSharedDragProgress() {
        val nearOpen = nowPlayingDragBlurRadiusDp(0.9f, isAnimatingOrDragging = true)
        val middle = nowPlayingDragBlurRadiusDp(0.5f, isAnimatingOrDragging = true)
        val nearClosed = nowPlayingDragBlurRadiusDp(0.1f, isAnimatingOrDragging = true)
        assertTrue(nearOpen in 0f..16f)
        assertTrue(nearClosed in 0f..16f)
        assertEquals(16f, middle)
        assertTrue(nearOpen < middle)
        assertTrue(nearClosed < middle)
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
        assertTrue(activity.contains("val transientPageBlur = if (pageBlurRadiusDp > 0.05f) Modifier.blur"))
        assertTrue(activity.contains(".then(transientPageBlur)"))
        assertTrue(!nowPlaying.contains("Modifier.blur("), "do not add per-surface or per-control blur nodes")
    }
}
