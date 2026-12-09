package com.spike.glass.app.data

import android.content.Context
import android.content.SharedPreferences
import com.spike.glass.design.tokens.AccentPalette

data class AppSettingsState(
    val showTabLabels: Boolean = false, // §5: OFF by default even on upgrade
    val darkModeOverride: Boolean? = null, // null = follow system
    val reduceTransparency: Boolean = false,
    val reduceMotionOverride: Boolean? = null, // null = follow system animator scale
    val highContrast: Boolean = false,
    val palette: AccentPalette = AccentPalette.OCEAN_BLUE,
    val fontChoiceId: String = "sans",
)

class PrefsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        migrateIfNeeded()
    }

    private fun migrateIfNeeded() {
        val version = prefs.getInt(KEY_SCHEMA_VERSION, 1)
        if (version < CURRENT_SCHEMA_VERSION) {
            // §5 / KNOWN-BUGS migration: ensure tab labels default to OFF on upgraded installs too.
            prefs.edit()
                .putBoolean(KEY_SHOW_TAB_LABELS, false)
                .putInt(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION)
                .apply()
        }
    }

    fun load(): AppSettingsState {
        val darkPref = if (prefs.contains(KEY_DARK_MODE)) {
            prefs.getBoolean(KEY_DARK_MODE, false)
        } else {
            null
        }
        val rmPref = if (prefs.contains(KEY_REDUCE_MOTION)) {
            prefs.getBoolean(KEY_REDUCE_MOTION, false)
        } else {
            null
        }
        val paletteId = prefs.getString(KEY_PALETTE_ID, AccentPalette.OCEAN_BLUE.id)
        val palette = AccentPalette.entries.firstOrNull { it.id == paletteId } ?: AccentPalette.OCEAN_BLUE
        return AppSettingsState(
            showTabLabels = prefs.getBoolean(KEY_SHOW_TAB_LABELS, false),
            darkModeOverride = darkPref,
            reduceTransparency = prefs.getBoolean(KEY_REDUCE_TRANSPARENCY, false),
            reduceMotionOverride = rmPref,
            highContrast = prefs.getBoolean(KEY_HIGH_CONTRAST, false),
            palette = palette,
            fontChoiceId = prefs.getString(KEY_FONT_CHOICE, "sans") ?: "sans",
        )
    }

    fun setShowTabLabels(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_TAB_LABELS, enabled).apply()
    }

    fun setDarkModeOverride(dark: Boolean?) {
        val ed = prefs.edit()
        if (dark == null) ed.remove(KEY_DARK_MODE) else ed.putBoolean(KEY_DARK_MODE, dark)
        ed.apply()
    }

    fun setReduceTransparency(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REDUCE_TRANSPARENCY, enabled).apply()
    }

    fun setReduceMotionOverride(enabled: Boolean?) {
        val ed = prefs.edit()
        if (enabled == null) ed.remove(KEY_REDUCE_MOTION) else ed.putBoolean(KEY_REDUCE_MOTION, enabled)
        ed.apply()
    }

    fun setHighContrast(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIGH_CONTRAST, enabled).apply()
    }

    fun setPalette(palette: AccentPalette) {
        prefs.edit().putString(KEY_PALETTE_ID, palette.id).apply()
    }

    fun setFontChoice(fontId: String) {
        prefs.edit().putString(KEY_FONT_CHOICE, fontId).apply()
    }

    companion object {
        private const val PREFS_NAME = "glass_spike_prefs"
        private const val CURRENT_SCHEMA_VERSION = 2
        private const val KEY_SCHEMA_VERSION = "schema_version"
        private const val KEY_SHOW_TAB_LABELS = "show_tab_labels"
        private const val KEY_DARK_MODE = "dark_mode_override"
        private const val KEY_REDUCE_TRANSPARENCY = "reduce_transparency"
        private const val KEY_REDUCE_MOTION = "reduce_motion_override"
        private const val KEY_HIGH_CONTRAST = "high_contrast"
        private const val KEY_PALETTE_ID = "palette_id"
        private const val KEY_FONT_CHOICE = "font_choice"
    }
}
