package io.github.lenchobel.beatveil.android

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.lenchobel.beatveil.core.Observable
import io.github.lenchobel.beatveil.core.SkipPolicy
import io.github.lenchobel.beatveil.core.SkipStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.IOException

private val Context.skipStatsDataStore: DataStore<Preferences> by preferencesDataStore(name = "beatveil_skip_stats")

/**
 * DataStore-backed store ONLY for BeatVeil v2 Skip Mode preferences and stats
 * (`adsSkipped`, `secondsSaved`, `fallbackMutes`, `skipModeEnabled`).
 * Existing `adsMuted` continues to be read from [StatsStore] to avoid duplicate counting.
 */
class SkipStatsStore(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val statsFlow: Flow<SkipStats> = appContext.skipStatsDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            SkipStats(
                adsSkipped = prefs[KEY_ADS_SKIPPED] ?: 0,
                secondsSaved = prefs[KEY_SECONDS_SAVED] ?: 0L,
                fallbackMutes = prefs[KEY_FALLBACK_MUTES] ?: 0,
            )
        }

    val skipModeEnabledFlow: Flow<Boolean> = appContext.skipStatsDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> prefs[KEY_SKIP_MODE_ENABLED] ?: false }

    val stats = Observable(SkipStats())
    val skipModeEnabled = Observable(false)

    init {
        // Hydrate asynchronously so Application.onCreate() never blocks on disk I/O.
        scope.launch {
            statsFlow.collect { latest ->
                mainScope.launch { stats.set(latest) }
            }
        }
        scope.launch {
            skipModeEnabledFlow.collect { enabled ->
                if (enabled && !skipRequirementsMet()) {
                    mainScope.launch { skipModeEnabled.set(false) }
                    persistSkipMode(false)
                } else {
                    mainScope.launch { skipModeEnabled.set(enabled) }
                }
            }
        }
    }

    private fun skipRequirementsMet(): Boolean = SkipPolicy.requirementsMet(
        listenerAccess = Permissions.hasListenerAccess(appContext),
        permissionError = false,
        batteryExempt = Permissions.isBatteryExempt(appContext),
        notificationsGranted = Permissions.hasNotificationPermission(appContext),
    )

    private fun persistSkipMode(enabled: Boolean) {
        scope.launch {
            appContext.skipStatsDataStore.edit { prefs ->
                prefs[KEY_SKIP_MODE_ENABLED] = enabled
            }
        }
    }

    fun recordSkip(secondsSaved: Long) {
        val safeSeconds = secondsSaved.coerceAtLeast(0L)
        scope.launch {
            appContext.skipStatsDataStore.edit { prefs ->
                prefs[KEY_ADS_SKIPPED] = (prefs[KEY_ADS_SKIPPED] ?: 0) + 1
                prefs[KEY_SECONDS_SAVED] = (prefs[KEY_SECONDS_SAVED] ?: 0L) + safeSeconds
            }
        }
    }

    fun recordFallbackMute() {
        scope.launch {
            appContext.skipStatsDataStore.edit { prefs ->
                prefs[KEY_FALLBACK_MUTES] = (prefs[KEY_FALLBACK_MUTES] ?: 0) + 1
            }
        }
    }

    fun setSkipModeEnabled(enabled: Boolean) {
        if (enabled && !skipRequirementsMet()) {
            if (skipModeEnabled.value) setSkipModeEnabled(false)
            return
        }
        // Update observable immediately for snappy UI, then persist to DataStore.
        skipModeEnabled.set(enabled)
        persistSkipMode(enabled)
    }

    fun resetStats() {
        scope.launch {
            appContext.skipStatsDataStore.edit { prefs ->
                prefs[KEY_ADS_SKIPPED] = 0
                prefs[KEY_SECONDS_SAVED] = 0L
                prefs[KEY_FALLBACK_MUTES] = 0
            }
        }
    }

    private companion object {
        val KEY_ADS_SKIPPED = intPreferencesKey("ads_skipped")
        val KEY_SECONDS_SAVED = longPreferencesKey("seconds_saved")
        val KEY_FALLBACK_MUTES = intPreferencesKey("fallback_mutes")
        val KEY_SKIP_MODE_ENABLED = booleanPreferencesKey("skip_mode_enabled")
    }
}
