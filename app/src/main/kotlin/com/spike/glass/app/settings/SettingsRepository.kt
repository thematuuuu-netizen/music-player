package com.spike.glass.app.settings

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.spike.glass.design.glass.GlassVariant
import com.spike.glass.design.quality.GlassQualitySetting
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * The default tab-label state for this build. Changing it is a **migration**:
 * existing installs get the new value once (see [SettingsRepository.migrate]),
 * because the V4 bug — an upgrade keeping the old labels ON — proved that
 * changing a default is not a migration.
 */
const val DEFAULT_SHOW_TAB_LABELS = false

/**
 * Migration ladder. Each rung is a default-value change that must reach
 * existing installs exactly once (P-005). Never reorder or reuse a number;
 * append only.
 *
 *  2 — tab labels default OFF
 *  3 — glass variant default V3 (the QWEA0/liquidum material path); any
 *      stored V0–V2 value is upgraded, because those variants no longer have a
 *      selection lens and would ship the P-002 active/rest swap
 */
private const val MIGRATION_VERSION = 3

/** First rung: labels off. */
private const val LABELS_MIGRATION_VERSION = 2

/** Second rung: force the V3 material path once. */
private const val VARIANT_MIGRATION_VERSION = 3

private val Context.spikeDataStore: DataStore<Preferences> by preferencesDataStore(name = "spike_settings")

@Immutable
data class SpikeSettings(
    val quality: GlassQualitySetting = GlassQualitySetting.Auto,
    val showTabLabels: Boolean = false,
    // Test default: launch the liquidum V3 path. The Settings variant picker
    // still overrides this once the user picks a value.
    val variant: GlassVariant = GlassVariant.V3,
    /** Navigation bar under the dock; part of the Apple Music layout. */
    val showBottomBar: Boolean = true,
    /** Whether the ambient gradient is drawn behind Now Playing / lyrics. */
    val ambientGradient: Boolean = true,
)

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.spikeDataStore

    /**
     * Applies default-value migrations exactly once per install. Called before
     * the settings flow is first read; the marker key records completion so a
     * user's later choice is never overwritten on the next launch.
     */
    suspend fun migrate() {
        store.edit { p ->
            var done = p[MIGRATIONS] ?: 0
            if (done < LABELS_MIGRATION_VERSION) {
                p[SHOW_LABELS] = DEFAULT_SHOW_TAB_LABELS
                done = LABELS_MIGRATION_VERSION
            }
            if (done < VARIANT_MIGRATION_VERSION) {
                // Rung 3: the old variants (V0–V2) draw no cylindrical lens, so
                // an upgrade that kept them would show the flat-pill defect the
                // user reported. Write V3 once; the user may still pick another
                // value afterwards and it will be respected (marker is set).
                p[VARIANT] = GlassVariant.V3.name
                done = VARIANT_MIGRATION_VERSION
            }
            p[MIGRATIONS] = done
        }
    }

    val settings: Flow<SpikeSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { p ->
            SpikeSettings(
                quality = p[QUALITY].toEnum(GlassQualitySetting.Auto),
                showTabLabels = p[SHOW_LABELS] ?: false,
                variant = p[VARIANT].toEnum(GlassVariant.V3),

                showBottomBar = p[SHOW_BOTTOM_BAR] ?: true,
                ambientGradient = p[AMBIENT_GRADIENT] ?: true,
            )
        }
        .distinctUntilChanged()

    suspend fun setQuality(value: GlassQualitySetting) {
        store.edit { it[QUALITY] = value.name }
    }

    suspend fun setShowTabLabels(value: Boolean) {
        store.edit { it[SHOW_LABELS] = value }
    }

    suspend fun setVariant(value: GlassVariant) {
        store.edit { it[VARIANT] = value.name }
    }

    suspend fun setShowBottomBar(value: Boolean) {
        store.edit { it[SHOW_BOTTOM_BAR] = value }
    }

    suspend fun setAmbientGradient(value: Boolean) {
        store.edit { it[AMBIENT_GRADIENT] = value }
    }

    private companion object {
        val QUALITY = stringPreferencesKey("glass_quality")
        val SHOW_LABELS = booleanPreferencesKey("show_tab_labels")
        val VARIANT = stringPreferencesKey("glass_variant")
        val SHOW_BOTTOM_BAR = booleanPreferencesKey("show_bottom_bar")
        val AMBIENT_GRADIENT = booleanPreferencesKey("ambient_gradient")
        val MIGRATIONS = androidx.datastore.preferences.core.intPreferencesKey("migrations_version")
    }
}

/**
 * Unknown or absent stored values fall back to the default. This is
 * deliberately explicit: changing a default in code is not a migration
 * (the V4 "labels ON / flat pill after update" bug), so defaults here are
 * only read when the key was never written.
 */
private inline fun <reified E : Enum<E>> String?.toEnum(default: E): E =
    enumValues<E>().firstOrNull { it.name == this } ?: default
