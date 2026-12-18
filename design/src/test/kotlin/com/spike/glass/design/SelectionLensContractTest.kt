package com.spike.glass.design

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * REDO §6 regression tests: the selection lens samples ONLY L2 (QWEA0 capsule glass) + L3
 * (crisp tab icons), never L1 (page/list text); its values come from liquidum `e38c6f7f…`
 * with file:line citations; the follow-finger behaviour and capsule radius stay untouched.
 */
class SelectionLensContractTest {

    private fun repoRoot(): File = generateSequence(File(".").absoluteFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle.kts").exists() }
        ?: error("repo root not found")

    private fun qwea0() = File(
        repoRoot(),
        "app/src/main/kotlin/com/spike/glass/app/glass/Qwea0GlassHost.kt",
    ).readText()

    private fun dock() = File(
        repoRoot(),
        "app/src/main/kotlin/com/spike/glass/app/glass/FloatingGlassDock.kt",
    ).readText()

    @Test
    fun selectionLensSamplesCapsuleNotPage() {
        val dock = dock()
        // L4 samples L2 + L3 via its own parent's rendered draw — the capsule glass AND the
        // icon under it — never the page/list text.
        assertTrue(dock.contains("backdropSource = hosts.rootGlass"), "lens must sample the capsule")
        val lensCall = dock
            .substringAfter("Qwea0GlassConfigs.applySelectionLens(")
            .substringBefore("\n                                )")
        assertTrue(lensCall.contains("hosts.rootGlass"), "selection lens source = rootGlass (L2+L3)")
        assertTrue(!lensCall.contains("hosts.contentView"), "must not sample the old transparent-icon source")
        assertTrue(!lensCall.contains("backdrop?.backdropView"), "must never sample L1 (the page)")
    }

    @Test
    fun layerTruthIsWrittenInCode() {
        val dock = dock()
        assertTrue(dock.contains("L1 = page"), "L1 definition in code comments (§6.3)")
        assertTrue(dock.contains("L2 = the QWEA0 glass"), "L2 definition in code comments")
        assertTrue(dock.contains("L3 = crisp tab icons"), "L3 definition in code comments")
        assertTrue(dock.contains("NEVER L1"), "the never-L1 rule in code comments")
    }

    @Test
    fun selectionLensValuesComeFromLiquidum() {
        val q = qwea0()
        val fn = q.substringAfter("fun applySelectionLens(").substringBefore("\n    }\n")
        // Inner refraction 17.5pt over a 7pt band (lens_material.glsl:22-23).
        assertTrue(fn.contains("bevelWidth = (7f * density)"), "7pt band cited to lens_material.glsl:23")
        assertTrue(fn.contains("refractionHeight = 17.5f * density"), "17.5pt inner refraction cited to :22")
        // Dispersion = aberration amount 3.68 (lens_material.glsl:31-32).
        assertTrue(fn.contains("aberrationIntensity = 3.68f"), "aberration amount 3.68")
        // LensOptics.bar: blur 0, saturation 1, face black 0, rim 1 (lens.dart:122-127, 81-82).
        assertTrue(fn.contains("blurAmount = 0f"), "bar lens blurs nothing")
        assertTrue(fn.contains("saturation = 100f"), "bar saturation 1")
        assertTrue(fn.contains("setGlassTint(AndroidColor.WHITE, 0f)"), "face black 0 = no tint lift")
        assertTrue(fn.contains("edgeHighlightOpacity = 100f"), "rim lit at 1")
        // Capsule radius = half the short side (glass_material.glsl:20-25,73-90).
        assertTrue(fn.contains("cornerRadius = 999f"), "radius unchanged")
        // Explicit values must not be silently re-capped by QWEA0.
        assertTrue(fn.contains("adaptiveLensScale = false"), "liquidum values render as given")
        // The pinned commit is cited on the function.
        assertTrue(
            q.contains("e38c6f7f9acef684ed0454fabb6aeacfb5c45d66"),
            "liquidum pin cited on the rebuilt lens",
        )
    }

    @Test
    fun switchKeepsItsOwnLens() {
        // DO-NOT-TOUCH (toggle): the settings switch keeps the original small-lens config.
        val switch = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/glass/LiquidumSwitch.kt",
        ).readText()
        assertTrue(switch.contains("Qwea0GlassConfigs.applyTabDroplet("), "switch keeps its thumb lens")
    }

    @Test
    fun behaviourAndRadiusKept() {
        val dock = dock()
        // Follow-the-finger + lift + radius mechanics untouched (§6: "keep exactly as they are").
        assertTrue(dock.contains("tabPhysics.lensRectDp"), "lens rect from the approved physics")
        assertTrue(dock.contains("tabPhysics.liftProgress"), "lift from the approved physics")
        assertTrue(dock.contains("maxOf(1f - lift, (lift * 4f).coerceIn(0f, 1f))"), "resting and lifted Liquidum selection fades stay represented in clear QWEA0 glass")
        assertTrue(dock.contains("lensRectDp"), "same liquidum geometry drives resting and lifted lens")
        assertTrue(dock.contains("tabPhysics.isActive"), "lens redraws only while physics moves")
        assertTrue(dock.contains("droplet.appliedConfigKey != lensConfigKey"), "stable QWEA config is gated across motion frames")
        assertTrue(!dock.contains("Resting indicator pill"), "no flat gray pill at rest")
        assertTrue(!dock.contains("pillFill"), "selected resting state must not be a tinted oval")
    }

    @Test
    fun lensUsesTwoPassParentSourceAndPrecomposedIconContent() {
        val dock = dock()
        val qwea = qwea0()
        assertTrue(dock.contains("TabBarHostViews(rootGlass, contentCompose, droplet)"))
        assertTrue(dock.contains("backdropSource = hosts.rootGlass"), "lens pass samples the rendered bar and icons")
        assertTrue(dock.contains("TabBarCrispContent(tabContentState.value)"), "icons are composed in one shared host")
        assertTrue(!dock.contains("contentView.invalidate()"), "do not repaint the icon atlas per lens frame")
        assertTrue(!qwea.contains("setCustomBackdropCapture("), "custom capture is not installed on the GPU glass path")
    }

    @Test
    fun searchUsesReversibleQweaLiquidMergeFromMeasuredSearchButton() {
        val chrome = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/ui/ChromeAndSettingsOverlays.kt",
        ).readText()
        val activity = File(repoRoot(), "app/src/main/kotlin/com/spike/glass/app/MainActivity.kt").readText()
        val button = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/glass/LiquidumGlassButton.kt",
        ).readText()
        assertTrue(chrome.contains("onSearchBoundsChanged"), "capture the actual source button bounds")
        assertTrue(chrome.contains("onPressedChanged = { searchPressed = it }"), "track the search-button press")
        assertTrue(chrome.contains("(79f / 62f) / nativePressScale"), "Liquidum search press target 79/62, compensated for shared press swell")
        assertTrue(chrome.contains("spring(dampingRatio = 0.8f, stiffness = 438.6f)"), "Liquidum search-press spring")
        assertTrue(button.contains("currentOnPressedChanged(true)") && button.contains("currentOnPressedChanged(false)"), "button reports down/up without changing other controls")
        assertTrue(chrome.contains("searchOriginBoundsWindow"), "morph origin comes from the tapped top search button")
        assertTrue(chrome.contains("targetValue = if (visible) 1f else 0f"), "same spring reverses on close")
        assertTrue(chrome.contains("spring(dampingRatio = 0.78f, stiffness = 438.6f)"), "Liquidum minimize.dart:53-59 searchOpen spring")
        assertTrue(chrome.contains("glass.setSecondaryShape(morph"), "QWEA0 smooth-min second shape drives the merge")
        assertTrue(chrome.contains("glass.setSecondaryShape(null)"), "drop the secondary shape at rest")
        val searchHeader = chrome.substringAfter("val searchInteractionSource").substringBefore("val resultChevronInk")
        assertTrue(!searchHeader.contains(".background(surface)"), "the search field lets QWEA0 glass remain visible")
        assertTrue(searchHeader.contains("glass.appliedShapeKey != shapeKey"), "steady/text recompositions do not reapply QWEA shapes")
        assertTrue(chrome.contains("LiquidGlassView.kt:1111-15"), "QWEA0 secondary-shape source is cited")
        assertTrue(activity.contains("searchOriginBoundsWindow = state.searchOriginBoundsWindow"), "pass source geometry from chrome to panel")
    }

    @Test
    fun miniPlayerCapsuleGlowAndActionsUseSharedPressPhysicsWithoutGlassCaptures() {
        val dock = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/glass/FloatingGlassDock.kt",
        ).readText()
        val mini = dock.substringAfter("// 1. Mini-Player Capsule").substringBefore("// 2. Stationary Floating")
        assertTrue(mini.contains("drawWithContent"), "mini-player capsule glow is draw-phase only")
        assertTrue(mini.contains("Color.White.copy(alpha = 0.08f * progress)"), "mini-player Prismal flat wash")
        assertTrue(mini.contains("Color.White.copy(alpha = 0.15f * progress)"), "mini-player Prismal radial glow")
        assertTrue(mini.contains("radius = size.minDimension * 1.5f"), "Prismal glow radius")
        assertTrue(mini.contains("LiquidumPressIconButton("), "mini-player actions receive shared press transforms")
        assertTrue(mini.split("BatterySafeLiquidGlassView(ctx)").size - 1 == 1, "one capsule glass remains; no per-action glass view is added")
    }

    @Test
    fun draggableSheetsUseOneStaticBlurSnapshotAndDrawLayerProgress() {
        val screen = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt",
        ).readText()
        val host = screen.substringAfter("fun NowPlayingSheetHost(").substringBefore("@Composable\nprivate fun NowPlayingElapsedTimeText")
        assertTrue(host.contains("source.draw(canvas)"), "capture the backdrop once when a sheet opens")
        assertTrue(host.contains("Bitmap.createBitmap("), "use a pre-captured bitmap, not a live page blur")
        assertTrue(host.contains("val radius = with(density) { 18.dp.toPx() }"), "fixed blur radius is prepared outside drag frames")
        assertTrue(host.contains("renderEffect = fixedBackdropBlur"), "drag layer uses a static pre-blur effect")
        assertTrue(host.contains("alpha = 0.78f * progress"), "preblur visibility follows drag progress")
        assertTrue(host.contains("dragOffsetPx = totalY.coerceIn("), "sheet records clamped vertical drag progress")
        assertTrue(host.contains("translationY = dragOffsetPx"), "sheet layer follows the tracked vertical drag")
        assertTrue(host.contains("scaleX = 1f - 0.018f * progress"), "sheet scale follows drag in graphicsLayer")
        assertTrue(screen.contains(".dragResponsiveScrim(LocalSheetDragProgress.current)"), "modal dim follows drag in draw phase")
        assertTrue(!host.contains("progress.dp.toPx()"), "blur radius is not animated by drag")
    }

    @Test
    fun glassButtonsLayerPrismalPressGlowOnQweaGlass() {
        val button = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/glass/LiquidumGlassButton.kt",
        ).readText()
        assertTrue(button.contains("spring(dampingRatio = 0.5f, stiffness = 300f)"), "Prismal press spring")
        assertTrue(button.contains("Color.White.copy(alpha = 0.08f * progress)"), "Prismal flat wash")
        assertTrue(button.contains("Color.White.copy(alpha = 0.15f * progress)"), "Prismal radial highlight")
        assertTrue(button.contains("radius = size.minDimension * 1.5f"), "Prismal highlight radius")
        assertTrue(button.contains("glowCenter = change.position"), "highlight follows the finger")
        assertTrue(button.contains("Qwea0GlassConfigs.applyClearButton("), "QWEA0 remains the button material")
    }

    @Test
    fun pressTransformsInvalidateLayersWithoutFrameRecomposition() {
        val button = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/glass/LiquidumGlassButton.kt",
        ).readText()
        assertTrue(button.contains("private class PressTransformFrame"))
        assertTrue(button.contains("mutableFloatStateOf"))
        assertTrue(button.contains("transformFrame.update(pressPhysics)"))
        assertTrue(button.contains(".liquidumPressLayer(transformFrame"))
        assertTrue(button.contains("scaleX = 1f + (frame.scaleX - 1f) * factor"), "horizontal scale uses its own physics axis")
        assertTrue(button.contains("scaleY = 1f + (frame.scaleY - 1f) * factor"), "vertical scale uses its own physics axis")
        assertTrue(!button.contains("scaleY = 1f + (frame.scaleX - 1f) * factor"), "do not alias vertical scale to horizontal")
        assertTrue(!button.contains("animTick++"), "frame ticker must not invalidate composition")
        assertTrue(!button.contains("val sceneRead = backdrop?.sceneDrawTick"), "press motion must not force scene-driven recomposition")
    }
}
