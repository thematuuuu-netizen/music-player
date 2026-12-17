package com.spike.glass.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spike.glass.design.tokens.AppColorTokens
import com.spike.glass.design.player.GradientTuningSettings
import com.spike.glass.design.player.CoverPaletteGradientTuning
import com.spike.glass.design.player.ScrimGradientTuning
import com.spike.glass.design.player.PlaceholderGradientTuning
import com.spike.glass.design.player.GradientTuningRanges
import com.spike.glass.design.player.HaloGradientTuning
import com.spike.glass.design.tokens.HaloConfig
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt

val LocalGradientTuning = compositionLocalOf { GradientTuningSettings() }

@Composable
internal fun GradientTuningPanel(
    settings: GradientTuningSettings,
    tokens: AppColorTokens,
    onChange: (GradientTuningSettings) -> Unit,
) {
    val ink = Color(tokens.textPrimaryArgb)
    val secondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val field = Color(tokens.surfaceArgb)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        BasicText("Temporary Gradient Tuning", style = TextStyle(color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold))
        BasicText("Each section is independent and saved on this device. Reset restores its locked defaults.", style = TextStyle(color = secondary, fontSize = 12.sp))
        HaloTuningSection("Now Playing coverless backdrop", settings.nowPlayingBackdrop, tokens) { onChange(settings.copy(nowPlayingBackdrop = it)) }
        HaloTuningSection("Now Playing lyrics backdrop", settings.nowPlayingArtwork, tokens) { onChange(settings.copy(nowPlayingArtwork = it)) }
        HaloTuningSection("Mini-player coverless circle", settings.miniPlayer, tokens) { onChange(settings.copy(miniPlayer = it)) }
        CoverPaletteSection(settings, tokens, onChange)
        NowPlayingScrimSection(settings, tokens, onChange)
        PlaceholderSection("Song and album coverless gradient", settings.songAlbumPlaceholder, tokens) { onChange(settings.copy(songAlbumPlaceholder = it)) }
        PlaceholderSection("Artist coverless gradient", settings.artistPlaceholder, tokens) { onChange(settings.copy(artistPlaceholder = it)) }
    }
}

@Composable
private fun HaloTuningSection(title: String, value: HaloGradientTuning, tokens: AppColorTokens, onChange: (HaloGradientTuning) -> Unit) {
    val openState = remember(title) { androidx.compose.runtime.mutableStateOf(false) }
    val ink = Color(tokens.textPrimaryArgb)
    val secondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val divider = Color(tokens.dividerArgb)
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(tokens.surfaceArgb))
            .border(1.dp, divider, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            BasicText(title, style = TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
            androidx.compose.foundation.text.BasicText(
                text = if (openState.value) "Reset" else "Tune",
                style = TextStyle(color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { if (openState.value) onChange(HaloGradientTuning()) else openState.value = true }.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        if (openState.value) {
            NumberControl("Strength", value.strength, 2.4f, GradientTuningRanges.STRENGTH_MIN, GradientTuningRanges.STRENGTH_MAX, GradientTuningRanges.STRENGTH_STEP, tokens) { onChange(value.copy(strength = it)) }
            NumberControl("Density", value.density, 0.5f, GradientTuningRanges.DENSITY_MIN, GradientTuningRanges.DENSITY_MAX, GradientTuningRanges.DENSITY_STEP, tokens) { onChange(value.copy(density = it)) }
            NumberControl("Speed", value.speed, 0.2f, GradientTuningRanges.SPEED_MIN, GradientTuningRanges.SPEED_MAX, GradientTuningRanges.SPEED_STEP, tokens) { onChange(value.copy(speed = it)) }
            NumberControl("Distance", value.distance, 1.96f, GradientTuningRanges.DISTANCE_MIN, GradientTuningRanges.DISTANCE_MAX, GradientTuningRanges.DISTANCE_STEP, tokens) { onChange(value.copy(distance = it)) }
            NumberControl("FOV (degrees)", value.fovDeg, 90f, GradientTuningRanges.FOV_MIN, GradientTuningRanges.FOV_MAX, GradientTuningRanges.FOV_STEP, tokens) { onChange(value.copy(fovDeg = it)) }
            NumberControl("Position X", value.positionX, -1.4f, GradientTuningRanges.POSITION_MIN, GradientTuningRanges.POSITION_MAX, GradientTuningRanges.POSITION_STEP, tokens) { onChange(value.copy(positionX = it)) }
            NumberControl("Rotation Z (degrees)", value.rotationZDeg, 50f, GradientTuningRanges.ROTATION_MIN, GradientTuningRanges.ROTATION_MAX, GradientTuningRanges.ROTATION_STEP, tokens) { onChange(value.copy(rotationZDeg = it)) }
            NumberControl("Brightness", value.brightness, 1.3f, GradientTuningRanges.BRIGHTNESS_MIN, GradientTuningRanges.BRIGHTNESS_MAX, GradientTuningRanges.BRIGHTNESS_STEP, tokens) { onChange(value.copy(brightness = it)) }
            NumberControl("Grain amount", value.grainAmount, HaloGradientTuning.DEFAULT_GRAIN_AMOUNT, GradientTuningRanges.GRAIN_MIN, GradientTuningRanges.GRAIN_MAX, GradientTuningRanges.GRAIN_STEP, tokens) { onChange(value.copy(grainAmount = it)) }
            NumberControl("Environment amount", value.environmentAmount, HaloGradientTuning.DEFAULT_ENVIRONMENT_AMOUNT, GradientTuningRanges.ENVIRONMENT_MIN, GradientTuningRanges.ENVIRONMENT_MAX, GradientTuningRanges.ENVIRONMENT_STEP, tokens) { onChange(value.copy(environmentAmount = it)) }
            NumberControl("Bass lift gain", value.bassLiftGain, 1f, GradientTuningRanges.BASS_GAIN_MIN, GradientTuningRanges.BASS_GAIN_MAX, GradientTuningRanges.BASS_GAIN_STEP, tokens) { onChange(value.copy(bassLiftGain = it)) }
            NumberControl("Paused brightness", value.pausedBrightness, 0.32f, 0f, 1f, 0.001f, tokens) { onChange(value.copy(pausedBrightness = it)) }
            ArgbControls("uColor0", value.color0Argb, HaloConfig().color0Argb, tokens) { onChange(value.copy(color0Argb = it)) }
            ArgbControls("uColor1", value.color1Argb, HaloConfig().color1Argb, tokens) { onChange(value.copy(color1Argb = it)) }
            ArgbControls("uColor2", value.color2Argb, HaloConfig().color2Argb, tokens) { onChange(value.copy(color2Argb = it)) }
        }
    }
}

@Composable
private fun CoverPaletteSection(settings: GradientTuningSettings, tokens: AppColorTokens, onChange: (GradientTuningSettings) -> Unit) {
    val v = settings.coverPalette
    StaticSection("Now Playing cover-palette gradient", tokens, { onChange(settings.copy(coverPalette = CoverPaletteGradientTuning())) }) {
        NumberControl("Top blend · dark", v.topMixDark, 0.22f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(coverPalette = v.copy(topMixDark = it))) }
        NumberControl("Top blend · light", v.topMixLight, 0.42f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(coverPalette = v.copy(topMixLight = it))) }
        NumberControl("Middle blend · dark", v.middleMixDark, 0.36f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(coverPalette = v.copy(middleMixDark = it))) }
        NumberControl("Middle blend · light", v.middleMixLight, 0.58f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(coverPalette = v.copy(middleMixLight = it))) }
        NumberControl("Bottom blend · dark", v.bottomMixDark, 0.74f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(coverPalette = v.copy(bottomMixDark = it))) }
        NumberControl("Bottom blend · light", v.bottomMixLight, 0.78f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(coverPalette = v.copy(bottomMixLight = it))) }
        NumberControl("Top stop position", v.topPosition, 0f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(coverPalette = v.copy(topPosition = it))) }
        NumberControl("Middle stop position", v.middlePosition, 0.5f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(coverPalette = v.copy(middlePosition = it))) }
        NumberControl("Bottom stop position", v.bottomPosition, 1f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(coverPalette = v.copy(bottomPosition = it))) }
        NumberControl("Paused brightness", v.pausedBrightness, 0.32f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(coverPalette = v.copy(pausedBrightness = it))) }
        NumberControl("Gradient start Y · size ratio", v.startY, 0f, -20f, 20f, 0.01f, tokens) { onChange(settings.copy(coverPalette = v.copy(startY = it))) }
        NumberControl("Gradient end Y · size ratio", v.endY, 1f, -20f, 20f, 0.01f, tokens) { onChange(settings.copy(coverPalette = v.copy(endY = it))) }
        ArgbControls("Top stop override (unset = artwork palette)", v.topColorOverride ?: HaloConfig().color1Argb, HaloConfig().color1Argb, tokens, "unset · artwork-derived") { onChange(settings.copy(coverPalette = v.copy(topColorOverride = it))) }
        ArgbControls("Middle stop override (unset = artwork palette)", v.middleColorOverride ?: HaloConfig().color0Argb, HaloConfig().color0Argb, tokens, "unset · artwork-derived") { onChange(settings.copy(coverPalette = v.copy(middleColorOverride = it))) }
        ArgbControls("Bottom stop override (unset = artwork palette)", v.bottomColorOverride ?: HaloConfig().color2Argb, HaloConfig().color2Argb, tokens, "unset · artwork-derived") { onChange(settings.copy(coverPalette = v.copy(bottomColorOverride = it))) }
        BasicText("Reset clears overrides to extracted album-art colors.", style = TextStyle(color = Color(tokens.textSecondaryArgb), fontSize = 11.sp))
    }
}

@Composable
private fun NowPlayingScrimSection(settings: GradientTuningSettings, tokens: AppColorTokens, onChange: (GradientTuningSettings) -> Unit) {
    val v = settings.nowPlayingScrim
    StaticSection("Now Playing protective scrim", tokens, { onChange(settings.copy(nowPlayingScrim = ScrimGradientTuning())) }) {
        NumberControl("Dark top · Halo alpha", v.darkTopHaloAlpha, 0.85f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(nowPlayingScrim = v.copy(darkTopHaloAlpha = it))) }
        NumberControl("Dark top · cover alpha", v.darkTopCoverAlpha, 0.42f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(nowPlayingScrim = v.copy(darkTopCoverAlpha = it))) }
        NumberControl("Light top · Halo alpha", v.lightTopHaloAlpha, 0.46f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(nowPlayingScrim = v.copy(lightTopHaloAlpha = it))) }
        NumberControl("Light top · cover alpha", v.lightTopCoverAlpha, 0.22f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(nowPlayingScrim = v.copy(lightTopCoverAlpha = it))) }
        NumberControl("Dark bottom · Halo alpha", v.darkBottomHaloAlpha, 0.88f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(nowPlayingScrim = v.copy(darkBottomHaloAlpha = it))) }
        NumberControl("Dark bottom · cover alpha", v.darkBottomCoverAlpha, 0.48f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(nowPlayingScrim = v.copy(darkBottomCoverAlpha = it))) }
        NumberControl("Light bottom · Halo alpha", v.lightBottomHaloAlpha, 0.52f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(nowPlayingScrim = v.copy(lightBottomHaloAlpha = it))) }
        NumberControl("Light bottom · cover alpha", v.lightBottomCoverAlpha, 0.26f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(nowPlayingScrim = v.copy(lightBottomCoverAlpha = it))) }
        NumberControl("Top position", v.topPosition, 0f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(nowPlayingScrim = v.copy(topPosition = it))) }
        NumberControl("Middle position", v.middlePosition, 0.5f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(nowPlayingScrim = v.copy(middlePosition = it))) }
        NumberControl("Bottom position", v.bottomPosition, 1f, 0f, 1f, 0.001f, tokens) { onChange(settings.copy(nowPlayingScrim = v.copy(bottomPosition = it))) }
        NumberControl("Gradient start Y · size ratio", v.startY, 0f, -20f, 20f, 0.01f, tokens) { onChange(settings.copy(nowPlayingScrim = v.copy(startY = it))) }
        NumberControl("Gradient end Y · size ratio", v.endY, 1f, -20f, 20f, 0.01f, tokens) { onChange(settings.copy(nowPlayingScrim = v.copy(endY = it))) }
        ArgbControls("Dark top color override", v.darkTopColorOverride ?: HaloConfig().color0Argb, HaloConfig().color0Argb, tokens, "unset · dark scrim token") { onChange(settings.copy(nowPlayingScrim = v.copy(darkTopColorOverride = it))) }
        ArgbControls("Light top color override", v.lightTopColorOverride ?: HaloConfig().color0Argb, HaloConfig().color0Argb, tokens, "unset · light background token") { onChange(settings.copy(nowPlayingScrim = v.copy(lightTopColorOverride = it))) }
        ArgbControls("Dark bottom color override", v.darkBottomColorOverride ?: HaloConfig().color2Argb, HaloConfig().color2Argb, tokens, "unset · dark scrim token") { onChange(settings.copy(nowPlayingScrim = v.copy(darkBottomColorOverride = it))) }
        ArgbControls("Light bottom color override", v.lightBottomColorOverride ?: HaloConfig().color2Argb, HaloConfig().color2Argb, tokens, "unset · light background token") { onChange(settings.copy(nowPlayingScrim = v.copy(lightBottomColorOverride = it))) }
        ArgbControls("Middle stop color", v.middleColorArgb, 0x00000000L, tokens) { onChange(settings.copy(nowPlayingScrim = v.copy(middleColorArgb = it))) }
    }
}

@Composable
private fun PlaceholderSection(title: String, value: PlaceholderGradientTuning, tokens: AppColorTokens, onChange: (PlaceholderGradientTuning) -> Unit) {
    StaticSection(title, tokens, { onChange(PlaceholderGradientTuning()) }) {
        NumberControl("Middle stop alpha", value.middleAlpha, 0.45f, 0f, 1f, 0.001f, tokens) { onChange(value.copy(middleAlpha = it)) }
        NumberControl("Start stop position", value.startPosition, 0f, 0f, 1f, 0.001f, tokens) { onChange(value.copy(startPosition = it)) }
        NumberControl("Middle stop position", value.middlePosition, 0.5f, 0f, 1f, 0.001f, tokens) { onChange(value.copy(middlePosition = it)) }
        NumberControl("End stop position", value.endPosition, 1f, 0f, 1f, 0.001f, tokens) { onChange(value.copy(endPosition = it)) }
        NumberControl("Start X · size ratio", value.startX, 0f, -20f, 20f, 0.01f, tokens) { onChange(value.copy(startX = it)) }
        NumberControl("Start Y · size ratio", value.startY, 0f, -20f, 20f, 0.01f, tokens) { onChange(value.copy(startY = it)) }
        NumberControl("End X · size ratio", value.endX, 1f, -20f, 20f, 0.01f, tokens) { onChange(value.copy(endX = it)) }
        NumberControl("End Y · size ratio", value.endY, 1f, -20f, 20f, 0.01f, tokens) { onChange(value.copy(endY = it)) }
        ArgbControls("Start color override (unset = seeded)", value.startColorOverride ?: HaloConfig().color1Argb, HaloConfig().color1Argb, tokens, "unset · seeded item color") { onChange(value.copy(startColorOverride = it)) }
        ArgbControls("Middle color", value.middleColorArgb, HaloConfig().color0Argb, tokens) { onChange(value.copy(middleColorArgb = it)) }
        ArgbControls("End color override (unset = seeded)", value.endColorOverride ?: HaloConfig().color2Argb, HaloConfig().color2Argb, tokens, "unset · seeded item color") { onChange(value.copy(endColorOverride = it)) }
        BasicText("Reset clears endpoint overrides to the seeded per-item colors.", style = TextStyle(color = Color(tokens.textSecondaryArgb), fontSize = 11.sp))
    }
}

@Composable
private fun StaticSection(title: String, tokens: AppColorTokens, onReset: () -> Unit, content: @Composable () -> Unit) {
    val expanded = remember(title) { androidx.compose.runtime.mutableStateOf(false) }
    val accent = Color(tokens.accentArgb)
    val ink = Color(tokens.textPrimaryArgb)
    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(tokens.surfaceArgb)).border(1.dp, Color(tokens.dividerArgb), RoundedCornerShape(12.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            BasicText(title, style = TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f).clickable { expanded.value = !expanded.value })
            BasicText(if (expanded.value) "Reset" else "Tune", style = TextStyle(color = accent, fontSize = 13.sp), modifier = Modifier.clickable { if (expanded.value) onReset() else expanded.value = true }.padding(horizontal = 8.dp, vertical = 4.dp))
        }
        if (expanded.value) content()
    }
}

@Composable
private fun ArgbControls(label: String, argb: Long, baseline: Long, tokens: AppColorTokens, baselineDescription: String? = null, onChange: (Long) -> Unit) {
    fun channel(color: Long, shift: Int) = ((color shr shift) and 0xFF).toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        BasicText("$label · current #${argb.toString(16).uppercase().padStart(8, '0')} · default ${baselineDescription ?: "#${baseline.toString(16).uppercase().padStart(8, '0')}"}",  style = TextStyle(color = Color(tokens.textPrimaryArgb), fontSize = 12.sp, fontWeight = FontWeight.SemiBold))
        listOf("Alpha" to 24, "Red" to 16, "Green" to 8, "Blue" to 0).forEach { (name, shift) ->
            NumberControl("$label $name", channel(argb, shift), channel(baseline, shift), 0f, 255f, 1f, tokens) { next ->
                val mask = 0xFFL shl shift
                val replacement = (next.roundToInt().toLong() and 0xFFL) shl shift
                onChange((argb and mask.inv()) or replacement)
            }
        }
    }
}

@Composable
private fun NumberControl(label: String, value: Float, baseline: Float, min: Float, max: Float, step: Float, tokens: AppColorTokens, onChange: (Float) -> Unit) {
    val ink = Color(tokens.textPrimaryArgb)
    val secondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val textState = rememberTextFieldState(value.toString())
    LaunchedEffect(textState, min, max) {
        snapshotFlow { textState.text.toString() }.distinctUntilChanged().collect { text ->
            text.toFloatOrNull()?.takeIf(Float::isFinite)?.let { onChange(it.coerceIn(min, max)) }
        }
    }
    LaunchedEffect(value) {
        if (textState.text.toString().toFloatOrNull() != value) {
            val replacement = value.toString()
            textState.edit { replace(0, length, replacement) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            BasicText(label, style = TextStyle(color = ink, fontSize = 12.sp), modifier = Modifier.weight(1f))
            BasicText("${value.formatExact()}  ·  default ${baseline.formatExact()}", style = TextStyle(color = secondary, fontSize = 11.sp))
        }
        Canvas(
            modifier = Modifier.fillMaxWidth().height(24.dp)
                .semantics {
                    progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(value, min..max)
                    setProgress { next -> onChange(next.coerceIn(min, max)); true }
                }
                .pointerInput(min, max, step) {
                    fun apply(x: Float) {
                        val raw = min + x / size.width.coerceAtLeast(1) * (max - min)
                        onChange((min + ((raw - min) / step).roundToInt() * step).coerceIn(min, max))
                    }
                    detectTapGestures { apply(it.x.coerceIn(0f, size.width.toFloat())) }
                }
                .pointerInput(min, max, step) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val next = min + (change.position.x / size.width.coerceAtLeast(1) * (max - min))
                        onChange(((next / step).roundToInt() * step).coerceIn(min, max))
                    }
                },
        ) {
            val cy = size.height / 2f
            val ratio = ((value - min) / (max - min)).coerceIn(0f, 1f)
            drawLine(Color(tokens.dividerArgb), Offset(6f, cy), Offset(size.width - 6f, cy), strokeWidth = 5f, cap = StrokeCap.Round)
            drawLine(accent, Offset(6f, cy), Offset(6f + ratio * (size.width - 12f), cy), strokeWidth = 5f, cap = StrokeCap.Round)
            drawCircle(accent, 7f, Offset(6f + ratio * (size.width - 12f), cy))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            BasicText("min ${min.formatExact()} · max ${max.formatExact()} · step ${step.formatExact()}", style = TextStyle(color = secondary, fontSize = 10.sp), modifier = Modifier.weight(1f))
            BasicText("−", style = TextStyle(color = accent, fontSize = 16.sp), modifier = Modifier.clickable { onChange((value - step).coerceAtLeast(min)) }.padding(horizontal = 4.dp))
            BasicTextField(
                state = textState,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = TextStyle(color = ink, fontSize = 12.sp),
                modifier = Modifier.width(76.dp).clip(RoundedCornerShape(4.dp)).background(Color(tokens.surfaceArgb)).padding(horizontal = 4.dp, vertical = 2.dp),
            )
            BasicText("+", style = TextStyle(color = accent, fontSize = 16.sp), modifier = Modifier.clickable { onChange((value + step).coerceAtMost(max)) }.padding(horizontal = 4.dp))
        }
    }
}

private fun Float.formatExact(): String = toString()
