package com.spike.glass.app.ui

import androidx.compose.ui.graphics.vector.ImageVector
import com.spike.glass.app.icons.AppIcons

enum class AppTab(val label: String, val tag: String) {
    Songs("Songs", "tab_songs"),
    Artists("Artists", "tab_artists"),
    Settings("Settings", "tab_settings");

    val icon: ImageVector
        get() = when (this) {
            Songs -> AppIcons.Songs
            Artists -> AppIcons.Artists
            Settings -> AppIcons.Settings
        }

    companion object {
        fun from(name: String?): AppTab? = entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}
