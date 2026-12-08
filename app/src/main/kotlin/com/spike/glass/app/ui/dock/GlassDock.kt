package com.spike.glass.app.ui.dock

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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

object DockMetrics {
    val MiniPlayerHeight = 56.dp
    val TabBarHeight = 56.dp

    /** Visible gap between the two floating capsules (prototype: 7). */
    val CapsuleGap = 7.dp

    /**
     * Capsule widths from the chosen prototype, expressed as fractions of the
     * viewport so they hold on every phone: the 5-tab capsule was 284 dp on a
     * 407 dp viewport (0.698), the mini-player 333 dp (0.818).
     */
    const val TabBarWidthFraction = 0.698f
    const val MiniPlayerWidthFraction = 0.818f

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
    modifier: Modifier = Modifier,
) {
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
            MiniPlayerCapsule(backend, runtime, covers, playback, onExpand, ambient, ambientEnabled)
            Box(Modifier.height(DockMetrics.CapsuleGap))
            TabBarCapsule(backend, runtime, selected, showLabels, onSelect)
        }
    }
}

/**
 * One capsule surface. Blur animates toward the tier's value; the tint is
 * fixed from the palette and only moves to matte when blur is off. The
 * recomposition during that tween is bounded to this Box.
 */
@Composable
private fun CapsuleSurface(
    backend: GlassBackend,
    runtime: GlassRuntime,
    modifier: Modifier,
) {
    val look = LocalLook.current
    val tier by runtime.tier
    val target = runtime.paramsFor(tier).blurRadius.value
    val blur by animateFloatAsState(target, tween(300), label = "capsuleBlur")
    val matte by animateFloatAsState(if (target <= 0f) 1f else 0f, tween(300), label = "capsuleMatte")
    val spec = look.glass.dockSpec(blur.dp, matte)
    val surface = remember(backend, spec) { backend.dockSurface(spec) }
    Box(modifier.then(surface))
}

@Composable
private fun MiniPlayerCapsule(
    backend: GlassBackend,
    runtime: GlassRuntime,
    covers: CoverPool,
    playback: PlaybackState,
    onExpand: () -> Unit,
    ambient: com.spike.glass.app.ambient.AmbientState,
    ambientEnabled: Boolean,
) {
    Box(
        Modifier
            .fillMaxWidth(DockMetrics.MiniPlayerWidthFraction)
            .height(DockMetrics.MiniPlayerHeight)
            .clipPill(),
    ) {
        CapsuleSurface(backend, runtime, Modifier.matchParentSize())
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
    selected: AppTab?,
    showLabels: Boolean,
    onSelect: (AppTab) -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth(DockMetrics.TabBarWidthFraction)
            .height(DockMetrics.TabBarHeight)
            .clipPill(),
    ) {
        CapsuleSurface(backend, runtime, Modifier.matchParentSize())
        TabBar(
            backend = backend,
            runtime = runtime,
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
