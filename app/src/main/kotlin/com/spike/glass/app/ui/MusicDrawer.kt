package com.spike.glass.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook

/**
 * The hamburger drawer. Settings lives here — never in the tab bar. Entries
 * that are not built yet are visible but honestly disabled with a "Soon"
 * trailing label, so the drawer never promises a screen that does not exist.
 */
@Composable
fun MusicDrawer(
    onHome: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    Column(
        modifier
            .fillMaxWidth()
            .testTag("drawer")
            .verticalScroll(rememberScrollState())
            .padding(vertical = AppTokens.space16),
    ) {
        BasicText(
            "Library",
            style = look.largeTitle,
            modifier = Modifier.padding(
                start = AppTokens.space20,
                bottom = AppTokens.space16,
            ),
        )

        SectionLabel("Library")
        SettingsGroup {
            ActionRow("Home", AppIcons.Home, showDivider = true, onClick = onHome)
            ActionRow("Folders", AppIcons.Folder, showDivider = true, onClick = {}, trailing = "Soon", enabled = false)
            ActionRow("Playing queue", AppIcons.Queue, showDivider = true, onClick = {}, trailing = "Soon", enabled = false)
            ActionRow("Equalizer", AppIcons.Equalizer, showDivider = true, onClick = {}, trailing = "Soon", enabled = false)
            ActionRow("Listening stats", AppIcons.Stats, showDivider = false, onClick = {}, trailing = "Soon", enabled = false)
        }

        SectionLabel("Tools")
        SettingsGroup {
            ActionRow("Scan media", AppIcons.Scan, showDivider = true, onClick = {}, trailing = "Soon", enabled = false)
            ActionRow("Settings", AppIcons.Settings, showDivider = true, onClick = onSettings)
            ActionRow("About", AppIcons.Info, showDivider = true, onClick = {}, trailing = "Soon", enabled = false)
            ActionRow("Donate", AppIcons.Donate, showDivider = false, onClick = {}, trailing = "Soon", enabled = false)
        }
        Spacer(Modifier.height(AppTokens.space24))
    }
}
