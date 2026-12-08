package com.spike.glass.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.spike.glass.app.settings.SpikeSettings
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook
import com.spike.glass.design.glass.GlassVariant
import com.spike.glass.design.quality.GlassQualitySetting

private val qualityOptions = listOf(
    GlassQualitySetting.Auto to ("Auto" to "Adapts to this device"),
    GlassQualitySetting.High to ("High" to "Largest frost, lens while touching"),
    GlassQualitySetting.Balanced to ("Balanced" to "Medium frost"),
    GlassQualitySetting.Lite to ("Lite" to "Small frost, no lens"),
    GlassQualitySetting.Matte to ("Matte" to "Opaque surface, no blur"),
)

private val variantOptions = listOf(
    GlassVariant.V0 to ("V0 · No glass" to "Plain surface, baseline"),
    GlassVariant.V1 to ("V1 · Haze blur" to "Simple selection pill"),
    GlassVariant.V2 to ("V2 · Haze blur + Haze Glass" to "Glass pill while touching"),
    GlassVariant.V3 to ("V3 · Backdrop blur + lens" to "Lens pill while touching"),
    GlassVariant.V4 to ("V4 · Frosted surface" to "Translucent, no blur"),
)

/**
 * Settings (reached from the drawer, never from the tab bar). Sections follow
 * the product order: Appearance first, then the diagnostic glass controls.
 */
@Composable
fun SettingsScreen(
    settings: SpikeSettings,
    activeVariant: GlassVariant,
    variantLockedByIntent: Boolean,
    scroll: ScrollState,
    contentPadding: PaddingValues,
    onQuality: (GlassQualitySetting) -> Unit,
    onShowTabLabels: (Boolean) -> Unit,
    onVariant: (GlassVariant) -> Unit,
    onAmbientGradient: (Boolean) -> Unit = {},
    variantSwitchNeedsRestart: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    Column(
        modifier
            .fillMaxSize()
            .testTag("settings_list")
            .verticalScroll(scroll)
            .padding(contentPadding),
    ) {
        PageHeader("Settings")

        SectionLabel("Appearance")
        SettingsGroup {
            ToggleRow(
                title = "Show tab labels",
                checked = settings.showTabLabels,
                showDivider = true,
                onCheckedChange = onShowTabLabels,
            )
            ToggleRow(
                title = "Ambient gradient",
                subtitle = "Colours from the current cover",
                checked = settings.ambientGradient,
                showDivider = false,
                onCheckedChange = onAmbientGradient,
            )
        }

        SectionLabel("Glass quality")
        SettingsGroup {
            Column(Modifier.selectableGroup()) {
                qualityOptions.forEachIndexed { i, (value, text) ->
                    OptionRow(
                        title = text.first,
                        subtitle = text.second,
                        selected = settings.quality == value,
                        showDivider = i != qualityOptions.lastIndex,
                        onClick = { onQuality(value) },
                    )
                }
            }
        }

        SectionLabel("Spike · glass variant")
        SettingsGroup {
            Column(Modifier.selectableGroup()) {
                variantOptions.forEachIndexed { i, (value, text) ->
                    OptionRow(
                        title = text.first,
                        subtitle = text.second,
                        selected = activeVariant == value,
                        showDivider = i != variantOptions.lastIndex,
                        onClick = { onVariant(value) },
                    )
                }
            }
        }
        if (variantSwitchNeedsRestart) {
            BasicText(
                "Changing the glass variant applies on the next launch.",
                style = look.rowSub,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppTokens.space32, vertical = AppTokens.space6),
            )
        }
        if (variantLockedByIntent) {
            BasicText(
                "Variant is currently set by the launch intent.",
                style = look.rowSub,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppTokens.space32, vertical = AppTokens.space8),
            )
        }
        Spacer(Modifier.height(AppTokens.space24))
    }
}

@Composable
fun rememberSettingsScroll(): ScrollState = rememberScrollState()
