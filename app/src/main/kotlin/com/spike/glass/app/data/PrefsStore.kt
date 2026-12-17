package com.spike.glass.app.data

import android.content.Context
import android.content.SharedPreferences
import com.spike.glass.design.player.PlaybackRateMath
import com.spike.glass.design.player.GradientTuningSettings
import com.spike.glass.design.player.UserPlaylist
import com.spike.glass.design.tokens.AccentPalette
import com.spike.glass.design.tokens.AppFontChoice
import com.spike.glass.design.tokens.EqPreset
import com.spike.glass.design.tokens.LyricsAnimStyle
import com.spike.glass.design.tokens.MotionStyleChoice

data class AppSettingsState(
    val showTabLabels: Boolean = false, // §5: OFF by default even on upgrade
    val darkModeOverride: Boolean? = null, // null = follow system
    val reduceTransparency: Boolean = false,
    val reduceMotionOverride: Boolean? = null, // null = follow system animator scale
    val highContrast: Boolean = false,
    val palette: AccentPalette = AccentPalette.OCEAN_BLUE,
    val fontChoiceId: String = AppFontChoice.SANS.id,
    val motionStyleId: String = MotionStyleChoice.LIQUIDUM.id,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val eqEnabled: Boolean = false,
    val eqBandsDb: List<Float> = EqPreset.FLAT.bandsDb,
    val lyricsFontScale: Float = 1.05f,
    val lyricsAnimStyleId: String = LyricsAnimStyle.SMOOTH_GLIDE.id,
    val favoriteSongIds: Set<Int> = DEFAULT_FAVORITE_IDS,
    val playlists: List<UserPlaylist> = DEFAULT_PLAYLISTS,
    val songCoverOverrides: Map<Int, Int> = emptyMap(),
    val songTitleOverrides: Map<Int, String> = emptyMap(),
    val songArtistOverrides: Map<Int, String> = emptyMap(),
    val hasRequestedAudioPermission: Boolean = false,
    val hasDismissedAudioRationale: Boolean = false,
    val gradientTuning: GradientTuningSettings = GradientTuningSettings(),
) {
    companion object {
        val DEFAULT_FAVORITE_IDS: Set<Int> = setOf(3, 9, 16, 22, 30)
        val DEFAULT_PLAYLISTS: List<UserPlaylist> = listOf(
            UserPlaylist("late_night", "Late Night", listOf(0, 3, 9, 14, 22, 30)),
            UserPlaylist("focus_mix", "Focus Mix", listOf(1, 5, 16, 24, 38, 45)),
        )
    }
}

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

        val favRaw = prefs.getString(KEY_FAVORITES, null)
        val favIds = if (favRaw == null) {
            AppSettingsState.DEFAULT_FAVORITE_IDS
        } else {
            favRaw.split(',').mapNotNull { it.toIntOrNull() }.toSet()
        }

        val eqBandsRaw = prefs.getString(KEY_EQ_BANDS, null)
        val eqBands = if (eqBandsRaw.isNullOrBlank()) {
            EqPreset.FLAT.bandsDb
        } else {
            val parsed = eqBandsRaw.split(',').mapNotNull { it.toFloatOrNull()?.coerceIn(-12f, 12f) }
            if (parsed.size == 5) parsed else EqPreset.FLAT.bandsDb
        }

        val playlistsRaw = prefs.getString(KEY_PLAYLISTS, null)
        val playlists = if (playlistsRaw == null) {
            AppSettingsState.DEFAULT_PLAYLISTS
        } else {
            decodePlaylists(playlistsRaw)
        }

        val overridesRaw = prefs.getString(KEY_COVER_OVERRIDES, null)
        val overrides = if (overridesRaw.isNullOrBlank()) emptyMap() else decodeCoverOverrides(overridesRaw)

        val titleRaw = prefs.getString(KEY_TITLE_OVERRIDES, null)
        val titleOverrides = if (titleRaw.isNullOrBlank()) emptyMap() else decodeStringMap(titleRaw)

        val artistRaw = prefs.getString(KEY_ARTIST_OVERRIDES, null)
        val artistOverrides = if (artistRaw.isNullOrBlank()) emptyMap() else decodeStringMap(artistRaw)

        return AppSettingsState(
            showTabLabels = prefs.getBoolean(KEY_SHOW_TAB_LABELS, false),
            darkModeOverride = darkPref,
            reduceTransparency = prefs.getBoolean(KEY_REDUCE_TRANSPARENCY, false),
            reduceMotionOverride = rmPref,
            highContrast = prefs.getBoolean(KEY_HIGH_CONTRAST, false),
            palette = palette,
            fontChoiceId = AppFontChoice.fromId(prefs.getString(KEY_FONT_CHOICE, AppFontChoice.SANS.id)).id,
            motionStyleId = MotionStyleChoice.fromId(prefs.getString(KEY_MOTION_STYLE, MotionStyleChoice.LIQUIDUM.id)).id,
            playbackSpeed = PlaybackRateMath.coerceSpeedRatio(prefs.getFloat(KEY_PLAYBACK_SPEED, 1.0f)),
            playbackPitch = PlaybackRateMath.coercePitchRatio(prefs.getFloat(KEY_PLAYBACK_PITCH, 1.0f)),
            eqEnabled = prefs.getBoolean(KEY_EQ_ENABLED, false),
            eqBandsDb = eqBands,
            lyricsFontScale = prefs.getFloat(KEY_LYRICS_FONT_SCALE, 1.05f).coerceIn(0.8f, 1.6f),
            lyricsAnimStyleId = LyricsAnimStyle.fromId(prefs.getString(KEY_LYRICS_ANIM, LyricsAnimStyle.SMOOTH_GLIDE.id)).id,
            favoriteSongIds = favIds,
            playlists = playlists,
            songCoverOverrides = overrides,
            songTitleOverrides = titleOverrides,
            songArtistOverrides = artistOverrides,
            hasRequestedAudioPermission = prefs.getBoolean(KEY_AUDIO_PERMISSION_REQUESTED, false),
            // Preserve existing installs where the old flag also recorded rationale dismissal.
            hasDismissedAudioRationale = prefs.getBoolean(
                KEY_AUDIO_RATIONALE_DISMISSED,
                prefs.getBoolean(KEY_AUDIO_PERMISSION_REQUESTED, false),
            ),
            gradientTuning = GradientTuningSettings.decode(prefs.getString(KEY_GRADIENT_TUNING, null)),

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

    fun setMotionStyle(motionId: String) {
        prefs.edit().putString(KEY_MOTION_STYLE, motionId).apply()
    }

    fun setPlaybackSpeed(speed: Float) {
        prefs.edit().putFloat(KEY_PLAYBACK_SPEED, PlaybackRateMath.coerceSpeedRatio(speed)).apply()
    }

    fun setPlaybackPitch(pitch: Float) {
        prefs.edit().putFloat(KEY_PLAYBACK_PITCH, PlaybackRateMath.coercePitchRatio(pitch)).apply()
    }

    fun setEqEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EQ_ENABLED, enabled).apply()
    }

    fun setEqBands(bandsDb: List<Float>) {
        prefs.edit().putString(KEY_EQ_BANDS, bandsDb.joinToString(",")).apply()
    }

    fun setLyricsFontScale(scale: Float) {
        prefs.edit().putFloat(KEY_LYRICS_FONT_SCALE, scale.coerceIn(0.8f, 1.6f)).apply()
    }

    fun setLyricsAnimStyle(styleId: String) {
        prefs.edit().putString(KEY_LYRICS_ANIM, styleId).apply()
    }

    fun setGradientTuning(tuning: GradientTuningSettings) {
        prefs.edit().putString(KEY_GRADIENT_TUNING, tuning.sanitized().encode()).apply()
    }

    fun setFavorites(ids: Set<Int>) {
        prefs.edit().putString(KEY_FAVORITES, ids.sorted().joinToString(",")).apply()
    }

    fun setPlaylists(playlists: List<UserPlaylist>) {
        prefs.edit().putString(KEY_PLAYLISTS, encodePlaylists(playlists)).apply()
    }

    fun setCoverOverrides(overrides: Map<Int, Int>) {
        val raw = overrides.entries.joinToString(";") { "${it.key}:${it.value}" }
        prefs.edit().putString(KEY_COVER_OVERRIDES, raw).apply()
    }

    fun setTitleOverrides(overrides: Map<Int, String>) {
        prefs.edit().putString(KEY_TITLE_OVERRIDES, encodeStringMap(overrides)).apply()
    }

    fun setArtistOverrides(overrides: Map<Int, String>) {
        prefs.edit().putString(KEY_ARTIST_OVERRIDES, encodeStringMap(overrides)).apply()
    }

    fun setHasRequestedAudioPermission(requested: Boolean) {
        prefs.edit().putBoolean(KEY_AUDIO_PERMISSION_REQUESTED, requested).apply()
    }

    fun setHasDismissedAudioRationale(dismissed: Boolean) {
        prefs.edit().putBoolean(KEY_AUDIO_RATIONALE_DISMISSED, dismissed).apply()
    }

    private fun encodeStringMap(map: Map<Int, String>): String =
        map.entries.joinToString("\n") { (k, v) ->
            val encoded = java.net.URLEncoder.encode(v, "UTF-8")
            "$k=$encoded"
        }

    private fun decodeStringMap(raw: String): Map<Int, String> =
        raw.lineSequence().mapNotNull { line ->
            val idx = line.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val k = line.substring(0, idx).toIntOrNull() ?: return@mapNotNull null
            val v = runCatching {
                java.net.URLDecoder.decode(line.substring(idx + 1), "UTF-8")
            }.getOrNull() ?: return@mapNotNull null
            k to v
        }.toMap()

    private fun encodePlaylists(list: List<UserPlaylist>): String =
        list.joinToString("\n") { pl ->
            val safeName = pl.name.replace("|", "/").replace("\n", " ")
            "${pl.id}|$safeName|${pl.songIds.joinToString(",")}"
        }

    private fun decodePlaylists(raw: String): List<UserPlaylist> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split('|', limit = 3)
            if (parts.size < 3 || parts[0].isBlank() || parts[1].isBlank()) {
                null
            } else {
                val ids = parts[2].split(',').mapNotNull { it.toIntOrNull() }
                UserPlaylist(id = parts[0], name = parts[1], songIds = ids)
            }
        }.toList()
    }

    private fun decodeCoverOverrides(raw: String): Map<Int, Int> =
        raw.split(';').mapNotNull { entry ->
            val kv = entry.split(':')
            if (kv.size == 2) {
                val k = kv[0].toIntOrNull()
                val v = kv[1].toIntOrNull()
                if (k != null && v != null) k to v else null
            } else {
                null
            }
        }.toMap()

    companion object {
        private const val PREFS_NAME = "glass_spike_prefs"
        private const val CURRENT_SCHEMA_VERSION = 2
        private const val KEY_SCHEMA_VERSION = "schema_version"
        private const val KEY_GRADIENT_TUNING = "gradient_tuning_v1"
        private const val KEY_SHOW_TAB_LABELS = "show_tab_labels"
        private const val KEY_DARK_MODE = "dark_mode_override"
        private const val KEY_REDUCE_TRANSPARENCY = "reduce_transparency"
        private const val KEY_REDUCE_MOTION = "reduce_motion_override"
        private const val KEY_HIGH_CONTRAST = "high_contrast"
        private const val KEY_PALETTE_ID = "palette_id"
        private const val KEY_FONT_CHOICE = "font_choice"
        private const val KEY_MOTION_STYLE = "motion_style"
        private const val KEY_PLAYBACK_SPEED = "playback_speed"
        private const val KEY_PLAYBACK_PITCH = "playback_pitch"
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_BANDS = "eq_bands"
        private const val KEY_LYRICS_FONT_SCALE = "lyrics_font_scale"
        private const val KEY_LYRICS_ANIM = "lyrics_anim"
        private const val KEY_FAVORITES = "favorite_song_ids"
        private const val KEY_PLAYLISTS = "user_playlists"
        private const val KEY_COVER_OVERRIDES = "song_cover_overrides"
        private const val KEY_TITLE_OVERRIDES = "song_title_overrides"
        private const val KEY_ARTIST_OVERRIDES = "song_artist_overrides"
        private const val KEY_AUDIO_PERMISSION_REQUESTED = "audio_permission_requested"
        private const val KEY_AUDIO_RATIONALE_DISMISSED = "audio_rationale_dismissed"
    }
}
