package com.spike.glass.app.ui

import androidx.compose.ui.graphics.vector.ImageVector
import com.spike.glass.app.icons.AppIcons

/**
 * The five icon-only tabs, left to right. Songs is exactly in the centre
 * (index 2 of 5), per the product decision; Settings lives in the drawer,
 * never in the tab bar.
 */
enum class AppTab(val label: String, val tag: String) {
    Artists("Artists", "tab_artists"),
    Albums("Albums", "tab_albums"),
    Songs("Songs", "tab_songs"),
    Playlists("Playlists", "tab_playlists"),
    Favorites("Favorites", "tab_favorites");

    val icon: ImageVector
        get() = when (this) {
            Artists -> AppIcons.Artists
            Albums -> AppIcons.Albums
            Songs -> AppIcons.Songs
            Playlists -> AppIcons.Playlists
            Favorites -> AppIcons.Favorite
        }

    companion object {
        fun from(name: String?): AppTab? =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}
