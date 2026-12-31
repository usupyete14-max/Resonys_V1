package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppSurfaceStyle
import com.example.model.AppThemeMode
import com.example.model.GlassIntensity
import com.example.model.RepeatModeState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.resonysDataStore: DataStore<Preferences> by preferencesDataStore(name = "resonys_prefs")

class ThemePreferences(private val context: Context) {

    private val themeKey = stringPreferencesKey("theme_mode")
    private val surfaceStyleKey = stringPreferencesKey("surface_style")
    private val glassIntensityKey = stringPreferencesKey("glass_intensity")
    private val ambientGlowKey = booleanPreferencesKey("ambient_glow_enabled")
    private val magneticTabKey = booleanPreferencesKey("magnetic_tab_enabled")
    private val shuffleKey = booleanPreferencesKey("shuffle_enabled")
    private val repeatKey = stringPreferencesKey("repeat_mode")

    val themeModeFlow: Flow<AppThemeMode> = context.resonysDataStore.data.map { prefs ->
        val raw = prefs[themeKey]
        runCatching { if (raw != null) AppThemeMode.valueOf(raw) else AppThemeMode.LIGHT_CLEAN }
            .getOrDefault(AppThemeMode.LIGHT_CLEAN)
    }

    val surfaceStyleFlow: Flow<AppSurfaceStyle> = context.resonysDataStore.data.map { prefs ->
        val raw = prefs[surfaceStyleKey]
        runCatching { if (raw != null) AppSurfaceStyle.valueOf(raw) else AppSurfaceStyle.LIQUID_GLASS }
            .getOrDefault(AppSurfaceStyle.LIQUID_GLASS)
    }

    val glassIntensityFlow: Flow<GlassIntensity> = context.resonysDataStore.data.map { prefs ->
        val raw = prefs[glassIntensityKey]
        runCatching { if (raw != null) GlassIntensity.valueOf(raw) else GlassIntensity.SOFT_TRANSLUCENT }
            .getOrDefault(GlassIntensity.SOFT_TRANSLUCENT)
    }

    val ambientGlowFlow: Flow<Boolean> = context.resonysDataStore.data.map { prefs ->
        prefs[ambientGlowKey] ?: true
    }

    val magneticTabFlow: Flow<Boolean> = context.resonysDataStore.data.map { prefs ->
        prefs[magneticTabKey] ?: true
    }

    val shuffleFlow: Flow<Boolean> = context.resonysDataStore.data.map { prefs ->
        prefs[shuffleKey] ?: false
    }

    val repeatFlow: Flow<RepeatModeState> = context.resonysDataStore.data.map { prefs ->
        val raw = prefs[repeatKey]
        runCatching { if (raw != null) RepeatModeState.valueOf(raw) else RepeatModeState.OFF }
            .getOrDefault(RepeatModeState.OFF)
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.resonysDataStore.edit { prefs ->
            prefs[themeKey] = mode.name
        }
    }

    suspend fun setSurfaceStyle(style: AppSurfaceStyle) {
        context.resonysDataStore.edit { prefs ->
            prefs[surfaceStyleKey] = style.name
        }
    }

    suspend fun setGlassIntensity(intensity: GlassIntensity) {
        context.resonysDataStore.edit { prefs ->
            prefs[glassIntensityKey] = intensity.name
        }
    }

    suspend fun setAmbientGlowEnabled(enabled: Boolean) {
        context.resonysDataStore.edit { prefs ->
            prefs[ambientGlowKey] = enabled
        }
    }

    suspend fun setMagneticTabEnabled(enabled: Boolean) {
        context.resonysDataStore.edit { prefs ->
            prefs[magneticTabKey] = enabled
        }
    }

    suspend fun setShuffle(enabled: Boolean) {
        context.resonysDataStore.edit { prefs ->
            prefs[shuffleKey] = enabled
        }
    }

    suspend fun setRepeatMode(mode: RepeatModeState) {
        context.resonysDataStore.edit { prefs ->
            prefs[repeatKey] = mode.name
        }
    }
}
