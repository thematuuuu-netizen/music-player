package com.spike.glass.app.ui.dock

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.spike.glass.app.ui.glass.CapsuleGlassSpec
import com.spike.glass.app.ui.glass.qwea0Capsule
import com.spike.glass.app.ui.glass.Qwea0Values
import androidx.compose.ui.unit.dp
import com.spike.glass.app.data.CoverPool
import com.spike.glass.app.player.PlaybackState
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook
import com.spike.glass.app.ui.AppTab
import com.spike.glass.design.glass.GlassBackend
import com.spike.glass.design.glass.GlassWarmup
import com.spike.glass.design.glass.dockSpec
import com.spike.glass.design.glass.pillSpec
import com.spike.glass.design.quality.GlassRuntime
import com.spike.glass.design.quality.GlassTier
import com.spike.glass.design.quality.params

/**
 * Dock geometry. Every number here is a token from
 * `docs/specs/design-tokens.json`; the Kotlin constants exist only so the
 * layout can be written in dp, and a unit test asserts they match the JSON
 * (`DockMetricsTest`).
 */
object DockMetrics {
    /** `capsuleHeightDp` — both capsules, larger than the old 56 dp. */
    val CapsuleHeight = 64.dp

    val MiniPlayerHeight = CapsuleHeight
    val TabBarHeight = CapsuleHeight

    /** `capsuleGapDp`. */
    val CapsuleGap = 7.dp

    /** `miniCoverDiameterDp` — circular artwork inside the mini capsule. */
    val MiniCoverDiameter = 52.dp

    /**
     * `capsuleWidthFraction` — both capsules are ~92 % of the viewport width,
     * leaving narrow side margins only. Same fraction for both, as specified.
     */
    const val CapsuleWidthFraction = 0.92f

    @Deprecated("renamed: use CapsuleWidthFraction", ReplaceWith("CapsuleWidthFraction"))
    const val TabBarWidthFraction = 0.92f

    @Deprecated("renamed: use CapsuleWidthFraction", ReplaceWith("CapsuleWidthFraction"))
    const val MiniPlayerWidthFraction = 0.92f

    /** Height the dock occupies above the navigation bar. */
    val ContentHeight = MiniPlayerHeight + TabBarHeight + CapsuleGap
}

internal val PillShape = RoundedCornerShape(percent = 50)

/**
 * The floating dock: TWO separate capsules with a visible gap — the
 * mini-player above, the tab bar below. Both are centred, narrower than the
 * screen, and belong to **one shared backdrop capture** (the page container
 * behind them), so neither ever captures per element.
 */
@Composable
fun GlassDock(
    backend: GlassBackend,
    runtime: GlassRuntime,
    covers: CoverPool,
    playback: PlaybackState,
    selected: AppTab?,
    showLabels: Boolean,
    onSelect: (AppTab) -> Unit,
    onExpand: () -> Unit,
    ambient: com.spike.glass.app.ambient.AmbientState,
    ambientEnabled: Boolean,
    /** The ONE shared capture of the page behind the dock (set by the shell). */
    sharedCapture: com.kyant.backdrop.backdrops.LayerBackdrop?,
    modifier: Modifier = Modifier,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val tabCount = AppTab.entries.size
    val selection = remember(tabCount) { TabSelection(selected?.ordinal ?: 0, tabCount, scope) }
    // ONE swell value scales the whole tab capsule (P-004): surface + lens +
    // icons all read selection.platterSwell, so icons can never inflate alone.
    val swell = selection.platterSwell.floatValue

    Box(modifier.fillMaxWidth()) {
        if (runtime.profile.blurSupported) {
            key(backend) { DockWarmup(backend, Modifier.align(Alignment.BottomStart)) }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppTokens.space8)
                .padding(top = AppTokens.space2, bottom = AppTokens.space4),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MiniPlayerCapsule(runtime, covers, playback, onExpand, ambient, ambientEnabled, sharedCapture)
            Box(Modifier.height(DockMetrics.CapsuleGap))
            TabBarCapsule(
                backend = backend,
                runtime = runtime,
                selection = selection,
                swell = swell,
                selected = selected,
                showLabels = showLabels,
                onSelect = onSelect,
                sharedCapture = sharedCapture,
            )
        }
    }
}

/**
 * One capsule surface, QWEA0 material.
 *
 * The material is a draw pass over the **one shared capture** (no per-capsule
 * capture): the QWEA0 pass samples the page capture supplied by
 * [captureProvider] and runs QWEA0's optic chain — SDF, cylindrical thickness,
 * refraction, dispersion, symmetric rim lobes, inner shadow. Both capsules use
 * it, at `capsuleHeightDp = 64`, so the resolved optics are identical.
 *
 * Degradation (P-002 keeps the *material*, not the cost): a device without the
 * lens gets the flat frosted fallback inside the same pass — never a different
 * pill geometry, never a silently disabled selection.
 */
@Composable
private fun CapsuleSurface(
    runtime: GlassRuntime,
    captureProvider: com.kyant.backdrop.backdrops.LayerBackdrop?,
    modifier: Modifier,
) {
    val tier by runtime.tier
    val lensAllowed = runtime.paramsFor(tier).lens
    val shortSidePx = with(LocalDensity.current) { DockMetrics.CapsuleHeight.toPx() }
    val material = remember(shortSidePx) { Qwea0Values.atCapsule(shortSidePx) }
    val spec = remember(material, lensAllowed) {
        CapsuleGlassSpec(material = material, lensEnabled = lensAllowed)
    }
    Box(
        modifier.then(
            if (captureProvider != null) {
                Modifier.qwea0Capsule(spec = spec, capture = captureProvider)
            } else {
                // No backdrop (Flat/Frosted backends): a real frosted fill, so
                // the capsule is never a transparent hole (P-003).
                Modifier.background(spec.tint.copy(alpha = 0.14f), PillShape)
            },
        ),
    )
}

@Composable
private fun MiniPlayerCapsule(
    runtime: GlassRuntime,
    covers: CoverPool,
    playback: PlaybackState,
    onExpand: () -> Unit,
    ambient: com.spike.glass.app.ambient.AmbientState,
    ambientEnabled: Boolean,
    sharedCapture: com.kyant.backdrop.backdrops.LayerBackdrop?,
) {
    Box(
        Modifier
            .fillMaxWidth(DockMetrics.CapsuleWidthFraction)
            .height(DockMetrics.MiniPlayerHeight)
            .clipPill(),
    ) {
        CapsuleSurface(runtime, sharedCapture, Modifier.matchParentSize())
        MiniPlayer(
            covers = covers,
            playback = playback,
            onExpand = onExpand,
            ambient = ambient,
            ambientEnabled = ambientEnabled,
            modifier = Modifier.matchParentSize(),
        )
    }
}

@Composable
private fun TabBarCapsule(
    backend: GlassBackend,
    runtime: GlassRuntime,
    selection: TabSelection,
    swell: Float,
    selected: AppTab?,
    showLabels: Boolean,
    onSelect: (AppTab) -> Unit,
    sharedCapture: com.kyant.backdrop.backdrops.LayerBackdrop?,
) {
    Box(
        Modifier
            .fillMaxWidth(DockMetrics.CapsuleWidthFraction)
            .height(DockMetrics.TabBarHeight)
            .clipPill()
            // P-004: ONE swell value. The capsule, its glass, the lens and the
            // icons are all inside this layer, so they scale together and no
            // part can inflate alone. graphicsLayer = transform only, no
            // recomposition, no layout.
            .graphicsLayer {
                scaleX = swell
                scaleY = swell
            },
    ) {
        CapsuleSurface(runtime, sharedCapture, Modifier.matchParentSize())
        TabBar(
            backend = backend,
            runtime = runtime,
            selection = selection,
            selected = selected,
            showLabels = showLabels,
            onSelect = onSelect,
            modifier = Modifier.matchParentSize(),
        )
    }
}

/** Capsule clip for content above the glass fill. */
private fun Modifier.clipPill(): Modifier = this.clip(PillShape)

@Composable
private fun DockWarmup(backend: GlassBackend, modifier: Modifier) {
    val look = LocalLook.current
    val warm = GlassTier.High.params(lensAllowed = true)
    val dock = remember(look, warm) { look.glass.dockSpec(warm.blurRadius) }
    // Lift = 1 during warmup so V3 compiles its lens shader up front.
    val warmLift = remember { mutableFloatStateOf(1f) }
    val pill = remember(look, warm) {
        look.glass.pillSpec(PillShape, warm.blurRadius * 0.5f).copy(lift = warmLift)
    }
    GlassWarmup(backend, dock, pill, modifier = modifier)
}
