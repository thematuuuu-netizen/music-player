package com.spike.glass.design

import com.spike.glass.design.physics.MiniPlayerDragAction
import com.spike.glass.design.physics.MiniPlayerDragPhysics
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MiniPlayerDragPhysicsTest {

    private fun repoRoot(): File = generateSequence(File(".").absoluteFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle.kts").exists() }
        ?: error("Could not locate repository root")

    @Test
    fun dragIsDampedBoundedAndReturnsMonotonicallyWithinThreeHundredMilliseconds() {
        val drag = MiniPlayerDragPhysics()
        drag.begin()
        val samples = listOf(3.0, 4.0, 7.0, 10.0, 20.0, 1000.0).map(drag::dragBy)
        assertTrue(samples.zipWithNext().all { (a, b) -> b >= a }, "Downward pointer samples must move monotonically")
        assertTrue(samples.first() < 3.0, "Pointer follow should be damped")
        assertEquals(MiniPlayerDragPhysics.MAX_DISPLACEMENT_DP, drag.offsetDp)
        assertTrue(abs(drag.offsetDp) <= MiniPlayerDragPhysics.MAX_DISPLACEMENT_DP)
        assertEquals(MiniPlayerDragAction.DISMISS_MINI_PLAYER, drag.release())

        var previous = drag.offsetDp
        var frames = 0
        var active: Boolean
        do {
            active = drag.tick(1.0 / 60.0)
            val next = drag.offsetDp
            assertTrue(next <= previous + 1e-7, "Return spring must not reverse direction: $previous → $next")
            assertTrue(next >= -1e-7, "Positive drag must not cross the rest slot")
            previous = next
            frames++
        } while (active && frames < 60)

        assertFalse(active)
        assertTrue(drag.isSettled)
        assertTrue(frames / 60.0 < 0.300, "Spring took ${frames / 60.0}s")
        assertEquals(0.0, drag.offsetDp, 0.05)
        assertFalse(drag.tick(1.0 / 60.0), "A settled drag must not keep a ticker alive")
    }

    @Test
    fun directionAndShortDragActionsAreDistinct() {
        val up = MiniPlayerDragPhysics().apply { begin(); dragBy(-40.0) }
        assertEquals(MiniPlayerDragAction.OPEN_NOW_PLAYING, up.release())

        val short = MiniPlayerDragPhysics().apply { begin(); dragBy(10.0) }
        assertEquals(MiniPlayerDragAction.NONE, short.release())
        repeat(60) { short.tick(1.0 / 60.0) }
        assertEquals(0.0, short.offsetDp, 0.05)

        val cancelled = MiniPlayerDragPhysics().apply { begin(); dragBy(-100.0); cancel() }
        var frames = 0
        var active: Boolean
        do {
            active = cancelled.tick(1.0 / 60.0)
            frames++
        } while (active && frames < 60)
        assertTrue(frames / 60.0 < 0.300)
        assertEquals(0.0, cancelled.offsetDp, 0.05)

        val reduced = MiniPlayerDragPhysics().apply {
            reduceMotion = true
            begin()
            dragBy(-40.0)
        }
        assertEquals(MiniPlayerDragAction.OPEN_NOW_PLAYING, reduced.release())
        assertEquals(0.0, reduced.offsetDp)
        assertFalse(reduced.tick(1.0 / 60.0))
    }

    @Test
    fun dockUsesExistingSharedBackdropForClearLensAndKeepsGlassPhysicsSourceUntouched() {
        val root = repoRoot()
        val dock = File(root, "app/src/main/kotlin/com/spike/glass/app/glass/FloatingGlassDock.kt").readText()
        val main = File(root, "app/src/main/kotlin/com/spike/glass/app/MainActivity.kt").readText()
        val qwea = File(root, "app/src/main/kotlin/com/spike/glass/app/glass/Qwea0GlassHost.kt").readText()
        val tabPhysics = File(root, "design/src/main/kotlin/com/spike/glass/design/physics/TabBarPhysics.kt").readText()
        val lensConfig = qwea.substringAfter("fun applyTabDroplet(").substringBefore("\n    }\n}")

        assertTrue(dock.contains("backdropSource = backdrop?.backdropView"))
        assertFalse(dock.contains("backdropSource = hosts.contentView"), "A transparent icon-only view is not a backdrop")
        assertTrue(lensConfig.contains("view.material = GlassMaterial.CLEAR"))
        assertTrue(lensConfig.contains("view.enableBackdropBlur = false"))
        assertTrue(lensConfig.contains("view.blurAmount = 0f"), "No additional lens blur is introduced")
        assertTrue(dock.contains("val tabPhysics = remember {"))
        assertTrue(dock.contains("TabBarPhysics("))
        assertTrue(tabPhysics.contains("private val liftSpring = GlassSpring.physical(631.654682, 50.265482"))

        assertTrue(dock.contains("MiniPlayerDragPhysics()"))
        assertTrue(dock.contains("MiniPlayerDragAction.OPEN_NOW_PLAYING"))
        assertTrue(dock.contains("MiniPlayerDragAction.DISMISS_MINI_PLAYER"))
        assertTrue(dock.contains("miniDragPhysics.offsetDp.toFloat()"))
        assertTrue(dock.contains("val dActive = miniDragPhysics.tick(dt)"))
        assertTrue(dock.contains("if (!tActive && !mActive && !dActive && !pActive)"))
        assertTrue(dock.contains("DisposableEffect(backdrop, runningTicker)"))
        assertTrue(main.contains("if (npProgress < 0.99f)"), "Dock must leave composition behind Now Playing")
        assertTrue(main.contains("FloatingGlassDock("))
        assertTrue(main.contains("onDismissMiniPlayer ="))
        assertTrue(main.contains("state.dismissedMiniPlayerSongId = dismissedSongId"))
    }
}
