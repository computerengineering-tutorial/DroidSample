package com.example.droidsample.persistence

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/**
 * Process-wide Preferences DataStore instance for lightweight app settings.
 */
val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "droidsample_prefs")

/**
 * Supported telemetry export formats stored in [AppPreferencesDataStore].
 */
enum class ExportFormat {
    JSON,
    CSV,
    NDJSON,
}

/**
 * Immutable snapshot of typed user/app preferences for Compose UI consumption.
 */
data class AppPreferencesSnapshot(
    val lastVisitedDomain: String = DEFAULT_DOMAIN,
    val telemetryEnabled: Boolean = true,
    val preferredExportFormat: ExportFormat = ExportFormat.JSON,
    val pinnedFeatures: Set<String> = emptySet(),
) {
    companion object {
        const val DEFAULT_DOMAIN = "system"
    }
}

/**
 * Typed wrapper around Jetpack Preferences DataStore providing reactive reads and atomic writes.
 */
class AppPreferencesDataStore(context: Context) {

    private val appContext = context.applicationContext

    object Keys {
        val LAST_VISITED_DOMAIN: Preferences.Key<String> =
            stringPreferencesKey("last_visited_domain")
        val TELEMETRY_ENABLED: Preferences.Key<Boolean> =
            booleanPreferencesKey("telemetry_enabled")
        val PREFERRED_EXPORT_FORMAT: Preferences.Key<String> =
            stringPreferencesKey("preferred_export_format")
        val PINNED_FEATURES_SET: Preferences.Key<Set<String>> =
            stringSetPreferencesKey("pinned_features_set")
    }

    /**
     * Emits [AppPreferencesSnapshot] whenever any preference changes, falling back to defaults
     * if an [IOException] occurs while reading from disk.
     */
    val preferencesFlow: Flow<AppPreferencesSnapshot> = appContext.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val exportFormatName = prefs[Keys.PREFERRED_EXPORT_FORMAT]
            val exportFormat = exportFormatName
                ?.let { name -> runCatching { ExportFormat.valueOf(name) }.getOrNull() }
                ?: ExportFormat.JSON

            AppPreferencesSnapshot(
                lastVisitedDomain = prefs[Keys.LAST_VISITED_DOMAIN]
                    ?: AppPreferencesSnapshot.DEFAULT_DOMAIN,
                telemetryEnabled = prefs[Keys.TELEMETRY_ENABLED] ?: true,
                preferredExportFormat = exportFormat,
                pinnedFeatures = prefs[Keys.PINNED_FEATURES_SET] ?: emptySet(),
            )
        }

    suspend fun setLastVisitedDomain(domain: String) {
        appContext.dataStore.edit { prefs ->
            prefs[Keys.LAST_VISITED_DOMAIN] = domain
        }
    }

    suspend fun setTelemetryEnabled(enabled: Boolean) {
        appContext.dataStore.edit { prefs ->
            prefs[Keys.TELEMETRY_ENABLED] = enabled
        }
    }

    suspend fun setPreferredExportFormat(format: ExportFormat) {
        appContext.dataStore.edit { prefs ->
            prefs[Keys.PREFERRED_EXPORT_FORMAT] = format.name
        }
    }

    suspend fun togglePinnedFeature(featureId: String) {
        appContext.dataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_FEATURES_SET] ?: emptySet()
            prefs[Keys.PINNED_FEATURES_SET] = if (featureId in current) {
                current - featureId
            } else {
                current + featureId
            }
        }
    }

    suspend fun setPinnedFeatures(features: Set<String>) {
        appContext.dataStore.edit { prefs ->
            prefs[Keys.PINNED_FEATURES_SET] = features
        }
    }

    suspend fun clearAll() {
        appContext.dataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
