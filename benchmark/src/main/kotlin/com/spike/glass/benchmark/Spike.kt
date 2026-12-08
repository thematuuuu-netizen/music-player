package com.spike.glass.benchmark

import android.os.Build
import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assume
import java.util.regex.Pattern

internal object Spike {
    const val TARGET_PACKAGE = "com.spike.glass"

    const val EXTRA_VARIANT = "glass_variant"
    const val EXTRA_TIER = "glass_tier"
    const val EXTRA_START_TAB = "start_tab"

    const val TAG_SONGS_LIST = "songs_list"
    const val TAG_ARTISTS_GRID = "artists_grid"
    const val TAG_TAB_SONGS = "tab_songs"
    const val TAG_TAB_ARTISTS = "tab_artists"
    // Settings moved to the drawer; the tab row is now the five product tabs.
    const val TAG_TAB_ALBUMS = "tab_albums"
    const val TAG_TAB_PLAYLISTS = "tab_playlists"
    const val TAG_TAB_FAVORITES = "tab_favorites"

    const val WAIT_MS = 10_000L

    const val ITERATIONS = 10
    const val COLD_ITERATIONS = 10
    const val FLING_ROUNDS = 4
    const val TAB_ROUNDS = 3

    const val SOAK_ITERATIONS = 10
    const val SOAK_ITERATION_MS = 60_000L

    val allVariants: List<String> = listOf("V0", "V1", "V2", "V3", "V4")

    private val args get() = InstrumentationRegistry.getArguments()

    val variants: List<String> by lazy {
        val requested = args.getString("glassVariants")
            ?.split(',')
            ?.map { it.trim().uppercase() }
            ?.filter { it.isNotEmpty() }
        if (requested.isNullOrEmpty()) {
            allVariants
        } else {
            val unknown = requested.filter { it !in allVariants }
            require(unknown.isEmpty()) { "Unknown glassVariants: $unknown" }
            requested
        }
    }

    val forcedTier: String? by lazy {
        val raw = args.getString("glassTier")?.trim().orEmpty()
        when (raw.lowercase()) {
            "" -> "High"
            "auto", "none" -> null
            "high" -> "High"
            "balanced" -> "Balanced"
            "lite" -> "Lite"
            "matte" -> "Matte"
            else -> throw IllegalArgumentException("Unknown glassTier: $raw")
        }
    }

    val soakEnabled: Boolean get() = args.getString("soak") == "true"
    val generateProfileEnabled: Boolean get() = args.getString("generateProfile") == "true"

    val compilationMode: CompilationMode = CompilationMode.Partial(
        baselineProfileMode = BaselineProfileMode.UseIfAvailable,
        warmupIterations = 3,
    )

    fun requireApi29() {
        Assume.assumeTrue(
            "Macrobenchmark on a non-rooted device needs API 29+",
            Build.VERSION.SDK_INT >= 29,
        )
    }

    fun tagSelector(tag: String): BySelector =
        By.res(Pattern.compile("(.*[:/])?" + Pattern.quote(tag)))

    @Suppress("DEPRECATION")
    fun batteryTempTenthsC(): Int? {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val out = device.executeShellCommand("dumpsys battery")
        return Regex("""temperature:\s*(-?\d+)""").find(out)?.groupValues?.get(1)?.toIntOrNull()
    }

    fun formatTenths(value: Int?): String =
        if (value == null) "n/a" else "${value / 10}.${Math.abs(value % 10)}"
}

internal fun MacrobenchmarkScope.launchSpike(variant: String, startTab: String) {
    startActivityAndWait { intent ->
        intent.putExtra(Spike.EXTRA_VARIANT, variant)
        Spike.forcedTier?.let { intent.putExtra(Spike.EXTRA_TIER, it) }
        intent.putExtra(Spike.EXTRA_START_TAB, startTab)
    }
}

internal fun MacrobenchmarkScope.awaitTag(tag: String): UiObject2 {
    val selector = Spike.tagSelector(tag)
    check(device.wait(Until.hasObject(selector), Spike.WAIT_MS)) {
        "Element with testTag '$tag' did not appear within ${Spike.WAIT_MS} ms"
    }
    return device.findObject(selector)
        ?: error("Element with testTag '$tag' disappeared before it could be used")
}

internal fun MacrobenchmarkScope.flingSongsOnce(direction: Direction) {
    val list = awaitTag(Spike.TAG_SONGS_LIST)
    list.setGestureMargin(device.displayWidth / 5)
    list.fling(direction)
    device.waitForIdle()
}

internal fun MacrobenchmarkScope.flingSongs(rounds: Int) {
    repeat(rounds) { flingSongsOnce(Direction.DOWN) }
    repeat(rounds) { flingSongsOnce(Direction.UP) }
}

internal fun MacrobenchmarkScope.switchTo(tabTag: String, contentTag: String) {
    awaitTag(tabTag).click()
    awaitTag(contentTag)
    device.waitForIdle()
}

internal fun MacrobenchmarkScope.tabRound() {
    switchTo(Spike.TAG_TAB_ARTISTS, Spike.TAG_ARTISTS_GRID)
    switchTo(Spike.TAG_TAB_SONGS, Spike.TAG_SONGS_LIST)
    switchTo(Spike.TAG_TAB_ALBUMS, "albums_list")
    switchTo(Spike.TAG_TAB_PLAYLISTS, "playlists_list")
    switchTo(Spike.TAG_TAB_FAVORITES, "favorites_list")
    switchTo(Spike.TAG_TAB_SONGS, Spike.TAG_SONGS_LIST)
}
