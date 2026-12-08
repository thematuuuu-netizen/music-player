package com.spike.glass.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.testTag
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook

/**
 * About: what the app is, which build it is, and the honest list of what is
 * still synthetic. No invented version numbers — the strings below are
 * literals that CI cannot derive, so they say only things that are true.
 */
@Composable
fun AboutScreen(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    Column(
        modifier
            .fillMaxSize()
            .testTag("about_page")
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = AppTokens.space20),
    ) {
        Spacer(Modifier.height(AppTokens.space8))
        PageHeader("About", trailing = {
            Box(
                Modifier
                    .size(AppTokens.minTouch)
                    .plainClickable(label = "Back", onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.Image(
                    imageVector = AppIcons.ChevronDown,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(look.primary),
                    modifier = Modifier.size(AppTokens.glyph),
                )
            }
        })
        Spacer(Modifier.height(AppTokens.space12))
        BasicText(
            "A native Kotlin + Jetpack Compose music player built around one " +
                "idea: glass is a material on the floating layer, never a " +
                "decoration on the content layer.",
            style = look.rowTitle,
        )
        Spacer(Modifier.height(AppTokens.space20))
        SectionLabel("State of this build")
        SettingsGroup {
            ActionRow("Playback", AppIcons.Play, showDivider = true, onClick = {}, trailing = "Mock playhead", enabled = false)
            ActionRow("Library", AppIcons.Songs, showDivider = true, onClick = {}, trailing = "Synthetic", enabled = false)
            ActionRow("Cover art", AppIcons.Albums, showDivider = false, onClick = {}, trailing = "Generated", enabled = false)
        }
        Spacer(Modifier.height(AppTokens.space20))
        SectionLabel("Credits")
        BasicText(
            "Selection lens, springs and press feel ported from liquidum (MIT). " +
                "Capsule glass material values from QWEA0 Liquid-Glass-Android (MIT). " +
                "Gradient composition inspired by shadergradient; no code copied.",
            style = look.rowSub,
        )
        Spacer(Modifier.height(AppTokens.space40))
    }
}
