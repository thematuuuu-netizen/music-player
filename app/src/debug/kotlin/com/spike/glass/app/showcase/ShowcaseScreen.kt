package com.spike.glass.app.showcase

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.dp
import com.spike.glass.app.data.CoverPool
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.player.PlaybackState
import com.spike.glass.app.theme.AppLook
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook
import com.spike.glass.app.ui.ActionRow
import com.spike.glass.app.ui.AppTab
import com.spike.glass.app.ui.EmptyState
import com.spike.glass.app.ui.MenuButton
import com.spike.glass.app.ui.OptionRow
import com.spike.glass.app.ui.SectionLabel
import com.spike.glass.app.ui.SettingsGroup
import com.spike.glass.app.ui.SkeletonRows
import com.spike.glass.app.ui.ToggleRow
import com.spike.glass.app.ui.nowplaying.NowPlayingLayout
import com.spike.glass.app.ui.nowplaying.glassButtonSpec
import com.spike.glass.app.ui.progressRing
import com.spike.glass.app.ui.seekTrack
import com.spike.glass.app.ui.trackColor

/**
 * Every component in one scrollable page, light and dark, with the three
 * viewport widths drawn at their real sizes (compact 320 / reference 407 /
 * large 412) so proportions are directly comparable. Debug source set only.
 */
@Composable
fun ShowcaseScreen(covers: CoverPool) {
    val look = LocalLook.current
    Column(
        Modifier
            .fillMaxSize()
            .background(look.background)
            .verticalScroll(rememberScrollState())
            .padding(AppTokens.space16),
        verticalArrangement = Arrangement.spacedBy(AppTokens.space20),
    ) {
        BasicText("Design system showcase (debug only)", style = look.titleLarge)
        listOf(true, false).forEach { dark ->
            com.spike.glass.app.theme.ProvideLook(dark = dark) {
                val rowLook = LocalLook.current
                Column(verticalArrangement = Arrangement.spacedBy(AppTokens.space12)) {
                    BasicText(if (dark) "Dark" else "Light", style = rowLook.section)
                    ComponentSection(covers, rowLook)
                    StatesSection(rowLook)
                }
            }
        }
        TokenSection()
        ViewportSection(covers, look)
        PlaybackSection(covers, look)
    }
}

@Composable
private fun TokenSection() {
    val look = LocalLook.current
    Column(verticalArrangement = Arrangement.spacedBy(AppTokens.space8)) {
        BasicText("Spacing scale 4 / 8 / 12 / 16 / 20 / 24 / 32 / 40", style = look.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(AppTokens.space6), verticalAlignment = Alignment.Bottom) {
            listOf(4, 8, 12, 16, 20, 24, 32, 40).forEach { dp ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(dp.dp, 24.dp).background(look.accent.copy(alpha = 0.35f)))
                    BasicText("$dp", style = look.micro, modifier = Modifier.padding(top = AppTokens.space2))
                }
            }
        }
        BasicText("Radius 6 / 10 / 12 / 20 and concentric(12, 8) = 4", style = look.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(AppTokens.space8)) {
            listOf(6, 10, 12, 20).forEach { r ->
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(r.dp)).background(look.group))
            }
            Box(
                Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(AppTokens.radiusM))
                    .background(look.group)
                    .padding(AppTokens.space8),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(AppTokens.concentric(AppTokens.radiusM, AppTokens.space8)))
                        .background(look.accent.copy(alpha = 0.25f)),
                )
            }
        }
        BasicText(
            "Type: display 34 / title 22 / body 16 / caption 13 / micro 11",
            style = look.micro,
        )
    }
}

@Composable
private fun ComponentSection(covers: CoverPool, look: AppLook) {
    Column(verticalArrangement = Arrangement.spacedBy(AppTokens.space8)) {
        BasicText("Rows, fields, states", style = look.titleMedium)
        SearchPreview(look)
        SectionLabel("Grouped rows")
        SettingsGroup {
            ToggleRow("Show tab labels", true, showDivider = true, onCheckedChange = {})
            ToggleRow("Ambient gradient", false, showDivider = true, onCheckedChange = {})
            OptionRow("Balanced", "Medium frost", selected = true, showDivider = true, onClick = {})
            OptionRow("Lite", "Small frost", selected = false, showDivider = true, onClick = {})
            ActionRow("Folders", AppIcons.Folder, showDivider = true, onClick = {}, trailing = "Soon", enabled = false)
            ActionRow("Settings", AppIcons.Settings, showDivider = false, onClick = {})
        }
        Row(horizontalArrangement = Arrangement.spacedBy(AppTokens.space12), verticalAlignment = Alignment.CenterVertically) {
            listOf(0, 4, 9).forEach { i ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(covers.covers[i], null, modifier = Modifier.size(56.dp))
                    BasicText("Cover $i", style = look.micro)
                }
            }
            MenuButton(onMenu = {})
        }
    }
}

@Composable
private fun SearchPreview(look: AppLook) {
    Box(
        Modifier
            .width(240.dp)
            .height(40.dp)
            .clip(RoundedCornerShape(AppTokens.radiusS))
            .background(look.fieldBg)
            .padding(horizontal = AppTokens.space12),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                imageVector = AppIcons.Search,
                contentDescription = null,
                colorFilter = ColorFilter.tint(look.secondary),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(AppTokens.space8))
            BasicText("Artists, songs, albums", style = look.placeholder)
        }
    }
}

@Composable
private fun ViewportSection(covers: CoverPool, look: AppLook) {
    Column(verticalArrangement = Arrangement.spacedBy(AppTokens.space12)) {
        BasicText("Viewports 320 / 407 / 412 — same proportions", style = look.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(AppTokens.space8), verticalAlignment = Alignment.Top) {
            listOf(320, 407, 412).forEach { width -> ViewportColumn(width, covers, look) }
        }
    }
}

@Composable
private fun ViewportColumn(width: Int, covers: CoverPool, look: AppLook) {
    val layout = remember(width) { nowPlayingPreview(width) }
    Column(verticalArrangement = Arrangement.spacedBy(AppTokens.space4)) {
        BasicText("$width dp", style = look.micro)
        Column(
            Modifier
                .width(width.dp)
                .clip(RoundedCornerShape(AppTokens.radiusS))
                .background(look.background)
                .border(1.dp, look.separator, RoundedCornerShape(AppTokens.radiusS))
                .padding(AppTokens.space8),
            verticalArrangement = Arrangement.spacedBy(AppTokens.space6),
        ) {
            BasicText("Songs", style = look.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(covers.covers[3], null, modifier = Modifier.size(40.dp))
                Spacer(Modifier.width(AppTokens.space8))
                Column {
                    BasicText("Neon Harbor", style = look.rowSub)
                    BasicText("Aster Vale", style = look.micro)
                }
            }
            // Now Playing proportions at this width: cover / play button.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(layout.cover / 3f)
                        .clip(RoundedCornerShape(AppTokens.radiusXS))
                        .background(look.group),
                )
                Spacer(Modifier.width(AppTokens.space8))
                Box(
                    Modifier
                        .size(layout.play / 2f)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(look.accent.copy(alpha = 0.3f)),
                )
                Spacer(Modifier.width(AppTokens.space8))
                BasicText(
                    "cover ${layout.cover.value.toInt()} · play ${layout.play.value.toInt()}",
                    style = look.micro,
                )
            }
            TabStripPreview(look)
        }
    }
}

/** Cover/play proportions for a viewport height about 2.2× its width. */
private fun nowPlayingPreview(width: Int): NowPlayingLayout =
    NowPlayingLayout.forViewport(width.dp, (width * 2.22f).dp)

/** Non-glass five-tab proportions (the real dock is the liquidum lens). */
@Composable
private fun TabStripPreview(look: AppLook) {
    Row(
        Modifier
            .fillMaxSize(0.9f)
            .height(44.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(look.group)
            .padding(horizontal = AppTokens.space8),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppTab.entries.forEach { tab ->
            Image(
                imageVector = tab.icon,
                contentDescription = null,
                colorFilter = ColorFilter.tint(if (tab == AppTab.Songs) look.accent else look.secondary),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun PlaybackSection(covers: CoverPool, look: AppLook) {
    val state = remember { PlaybackState() }
    LaunchedEffect(Unit) { state.seekTo(0.42f) }
    Column(verticalArrangement = Arrangement.spacedBy(AppTokens.space8)) {
        BasicText("Transport (plain previews)", style = look.titleMedium)
        Box(Modifier.fillMaxSize(0.7f).height(24.dp).drawBehind {
            seekTrack(trackColor(look.dark), look.accent, state.progress.floatValue)
        })
        Row(horizontalArrangement = Arrangement.spacedBy(AppTokens.space8)) {
            val spec = glassButtonSpec(look.dark, 48.dp, 24.dp)
            listOf(AppIcons.Repeat, AppIcons.Previous, AppIcons.Play, AppIcons.Next, AppIcons.Shuffle)
                .forEach { icon ->
                    Box(
                        Modifier
                            .size(spec.size)
                            .clip(spec.shape)
                            .background(spec.fill, spec.shape)
                            .border(1.dp, spec.rim, spec.shape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            imageVector = icon,
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(look.primary),
                            modifier = Modifier.size(spec.iconSize),
                        )
                    }
                }
        }
        Box(Modifier.size(72.dp)) {
            Box(Modifier.fillMaxSize().drawBehind {
                progressRing(trackColor(look.dark), look.accent, state.progress.floatValue)
            })
        }
        Image(covers.covers[5], null, modifier = Modifier.size(64.dp))
    }
}

@Composable
private fun StatesSection(look: AppLook) {
    Column(verticalArrangement = Arrangement.spacedBy(AppTokens.space8)) {
        BasicText("Designed states", style = look.titleMedium)
        SettingsGroup {
            EmptyState(
                icon = AppIcons.Favorite,
                title = "No favourites yet",
                hint = "Tap the heart on a song to keep it here.",
            )
        }
        SectionLabel("Loading")
        SkeletonRows(count = 3)
    }
}
