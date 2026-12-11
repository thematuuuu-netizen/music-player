package com.spike.glass.design

import com.spike.glass.design.permission.AudioPermissionAction
import com.spike.glass.design.permission.AudioPermissionFlow
import com.spike.glass.design.player.PaletteColorMath
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PermissionAndPaletteContractTest {

    private fun repoRoot(): File = generateSequence(File(".").absoluteFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle.kts").exists() }
        ?: error("Could not locate repository root")

    @Test
    fun mediaStoreAndCoverlessHueInputsAlwaysWrapIntoTheComposeRange() {
        assertEquals(17f, PaletteColorMath.wrapHueDegrees(-343.0))
        assertEquals(0f, PaletteColorMath.wrapHueDegrees(-720.0))
        assertEquals(Float.POSITIVE_INFINITY, 1f / PaletteColorMath.wrapHueDegrees(-720.0))
        assertEquals(0f, PaletteColorMath.wrapHueDegrees(360.0))
        assertEquals(0f, PaletteColorMath.wrapHueDegrees(720.0))

        listOf(-343.0, -720.0, 0.0, 359.99999999, 360.0, 720.0, 1.0e300).forEach { hue ->
            val normalized = PaletteColorMath.wrapHueDegrees(hue)
            assertTrue(normalized >= 0f && normalized < 360f, "$hue normalized to $normalized")
        }
        assertEquals(0f, PaletteColorMath.wrapHueDegrees(Double.NaN))
        assertEquals(0f, PaletteColorMath.wrapHueDegrees(Double.POSITIVE_INFINITY))
        val largeMediaStoreId = 1_000_000_000
        val largeMediaHue = PaletteColorMath.hueFromSeed(largeMediaStoreId, 47)
        assertEquals(PaletteColorMath.wrapHueDegrees(largeMediaStoreId.toDouble() * 47.0), largeMediaHue)
        assertTrue(largeMediaHue >= 0f && largeMediaHue < 360f)
    }

    @Test
    fun hslAndHsvBoundariesClampEveryComponentBeforeColorConstruction() {
        val hsl = PaletteColorMath.clampHsl(-343f, -0.2f, 1.4f)
        assertEquals(17f, hsl.hueDegrees)
        assertEquals(0f, hsl.saturation)
        assertEquals(1f, hsl.lightness)

        val hsv = PaletteColorMath.clampHsv(720f, 1.2f, -0.2f)
        assertEquals(0f, hsv.hueDegrees)
        assertEquals(1f, hsv.saturation)
        assertEquals(0f, hsv.value)

        val nonFinite = PaletteColorMath.clampHsl(Float.NaN, Float.POSITIVE_INFINITY, Float.NaN)
        assertEquals(0f, nonFinite.hueDegrees)
        assertEquals(0f, nonFinite.saturation)
        assertEquals(0f, nonFinite.lightness)
    }

    @Test
    fun permissionActionOnlyRequestsFromExplicitUserActionAndRoutesDeniedPermanentStateToSettings() {
        assertEquals(
            AudioPermissionAction.REQUEST_SYSTEM_DIALOG,
            AudioPermissionFlow.action(false, hasRequestedBefore = false, shouldShowSystemRationale = false),
            "First request remains available even after the in-app explanation was dismissed",
        )
        assertEquals(
            AudioPermissionAction.REQUEST_SYSTEM_DIALOG,
            AudioPermissionFlow.action(false, hasRequestedBefore = true, shouldShowSystemRationale = true),
            "A retry is available only when Android says its rationale can be shown",
        )
        assertEquals(
            AudioPermissionAction.OPEN_APP_SETTINGS,
            AudioPermissionFlow.action(false, hasRequestedBefore = true, shouldShowSystemRationale = false),
        )
        assertEquals(
            AudioPermissionAction.ALREADY_GRANTED,
            AudioPermissionFlow.action(true, hasRequestedBefore = true, shouldShowSystemRationale = false),
        )
    }

    @Test
    fun permissionGrantImmediatelyRescansAndAllowsRealCoverPaletteResolution() {
        val root = repoRoot()
        val main = File(root, "app/src/main/kotlin/com/spike/glass/app/MainActivity.kt").readText()
        val prefs = File(root, "app/src/main/kotlin/com/spike/glass/app/data/PrefsStore.kt").readText()
        val repository = File(root, "app/src/main/kotlin/com/spike/glass/app/data/LocalMusicRepository.kt").readText()
        val coverLoader = File(root, "app/src/main/kotlin/com/spike/glass/app/data/CoverLoader.kt").readText()
        val nowPlaying = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt").readText()
        val permissionResult = main.substringAfter("audioPermissionLauncher = registerForActivityResult(")
            .substringBefore("val requestPermissionFromBanner")
        val rationaleActions = main.substringAfter("if (state.showAudioRationale)")
            .substringBefore("\n            }\n        }")
        val initialScan = main.substringAfter("LaunchedEffect(state.hasAudioPermission, state.rescanNonce)")
            .substringBefore("val loadedSong = state.player.currentSong")
        val paletteLoader = coverLoader.substringAfter("fun rememberCoverPalette(")
            .substringBefore("\n    }\n}")

        assertTrue(permissionResult.contains("state.hasAudioPermission = granted"))
        assertTrue(permissionResult.contains("if (granted)"))
        assertTrue(permissionResult.contains("state.hasCompletedInitialLocalScan = false"))
        assertTrue(permissionResult.contains("state.rescanNonce++"))
        assertTrue(initialScan.contains("LocalMusicRepository.scanDeviceMusic(context)"))
        assertTrue(initialScan.contains("state.localSnapshot = scanned"))
        assertTrue(prefs.contains("KEY_AUDIO_RATIONALE_DISMISSED"))
        assertTrue(main.contains("AudioPermissionAction.REQUEST_SYSTEM_DIALOG"))
        assertTrue(main.contains("AudioPermissionAction.OPEN_APP_SETTINGS"))
        assertTrue(main.contains("!initialSettings.hasDismissedAudioRationale"))
        assertTrue(rationaleActions.contains("setHasDismissedAudioRationale(true)"))
        assertFalse(
            rationaleActions.contains("setHasRequestedAudioPermission(true)"),
            "Dismissing the explanation must not skip the first Android permission dialog",
        )

        assertTrue(repository.contains("albumArtUri = artUri"))
        assertTrue(repository.contains("contentUri = contentUri"))
        assertTrue(nowPlaying.contains("CoverLoader.resolvedCoverSource(song, settings.songCoverOverrides)"))
        assertTrue(nowPlaying.contains("CoverLoader.rememberCoverPalette(coverSrc, coverBitmap != null)"))
        assertTrue(paletteLoader.contains("extractArtworkPaletteArgb(context, source)"))
        assertTrue(paletteLoader.contains("withContext(Dispatchers.IO)"))
        assertTrue(coverLoader.contains("PaletteColorMath.clampHsl"))
        assertTrue(coverLoader.contains("Color.hsl(first.hueDegrees, first.saturation, first.lightness)"))
        assertFalse(coverLoader.contains("((songId * 47) % 360)"), "The overflowing Int hue expression must stay removed")
    }
}
