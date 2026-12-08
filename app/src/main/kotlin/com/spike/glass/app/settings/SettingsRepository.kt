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

private val Context.spikeDataStore: DataStore<Preferences> by preferencesDataStore(name = "spike_settings")

@Immutable
data class SpikeSettings(
    val quality: GlassQualitySetting = GlassQualitySetting.Auto,
    val showTabLabels: Boolean = false,
    // FIX 1 (test-only default): launch the liquidum V3 path. The Settings
    // variant picker still overrides this once the user picks a value.
    val variant: GlassVariant = GlassVariant.V3,
)

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.spikeDataStore

    val settings: Flow<SpikeSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { p ->
            SpikeSettings(
                quality = p[QUALITY].toEnum(GlassQualitySetting.Auto),
                showTabLabels = p[SHOW_LABELS] ?: false,
                variant = p[VARIANT].toEnum(GlassVariant.V3),  // FIX 1 test default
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

    private companion object {
        val QUALITY = stringPreferencesKey("glass_quality")
        val SHOW_LABELS = booleanPreferencesKey("show_tab_labels")
        val VARIANT = stringPreferencesKey("glass_variant")
    }
}

private inline fun <reified E : Enum<E>> String?.toEnum(default: E): E =
    enumValues<E>().firstOrNull { it.name == this } ?: default
