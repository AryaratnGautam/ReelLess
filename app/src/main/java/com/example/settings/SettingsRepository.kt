package com.example.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.reelLessDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "reelless_settings"
)

interface SettingsStore {
    val settingsFlow: Flow<FilterSettings>
    suspend fun completeOnboarding()
    suspend fun setFilteringEnabled(enabled: Boolean)
    suspend fun setHideReelsNavigation(enabled: Boolean)
    suspend fun setHideReelsCards(enabled: Boolean)
    suspend fun setBlockDirectReelsRoutes(enabled: Boolean)
    suspend fun setShowBlockedNotice(enabled: Boolean)
    suspend fun resetFilterSettings()
}

class SettingsRepository(private val dataStore: DataStore<Preferences>) : SettingsStore {

    constructor(context: Context) : this(context.applicationContext.reelLessDataStore)

    private object Keys {
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
        val FILTERING_ENABLED = booleanPreferencesKey("filtering_enabled")
        val HIDE_REELS_NAVIGATION = booleanPreferencesKey("hide_reels_navigation")
        val HIDE_REELS_CARDS = booleanPreferencesKey("hide_reels_cards")
        val BLOCK_DIRECT_REELS_ROUTES = booleanPreferencesKey("block_direct_reels_routes")
        val SHOW_BLOCKED_NOTICE = booleanPreferencesKey("show_blocked_notice")
    }

    override val settingsFlow: Flow<FilterSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            FilterSettings(
                hasCompletedOnboarding = prefs[Keys.HAS_COMPLETED_ONBOARDING] ?: false,
                filteringEnabled = prefs[Keys.FILTERING_ENABLED] ?: true,
                hideReelsNavigation = prefs[Keys.HIDE_REELS_NAVIGATION] ?: true,
                hideReelsCards = prefs[Keys.HIDE_REELS_CARDS] ?: true,
                blockDirectReelsRoutes = prefs[Keys.BLOCK_DIRECT_REELS_ROUTES] ?: true,
                showBlockedNotice = prefs[Keys.SHOW_BLOCKED_NOTICE] ?: true,
            )
        }

    override suspend fun completeOnboarding() {
        dataStore.edit { prefs ->
            prefs[Keys.HAS_COMPLETED_ONBOARDING] = true
        }
    }

    override suspend fun setFilteringEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.FILTERING_ENABLED] = enabled
        }
    }

    override suspend fun setHideReelsNavigation(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.HIDE_REELS_NAVIGATION] = enabled
        }
    }

    override suspend fun setHideReelsCards(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.HIDE_REELS_CARDS] = enabled
        }
    }

    override suspend fun setBlockDirectReelsRoutes(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.BLOCK_DIRECT_REELS_ROUTES] = enabled
        }
    }

    override suspend fun setShowBlockedNotice(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.SHOW_BLOCKED_NOTICE] = enabled
        }
    }

    override suspend fun resetFilterSettings() {
        dataStore.edit { prefs ->
            prefs[Keys.FILTERING_ENABLED] = true
            prefs[Keys.HIDE_REELS_NAVIGATION] = true
            prefs[Keys.HIDE_REELS_CARDS] = true
            prefs[Keys.BLOCK_DIRECT_REELS_ROUTES] = true
            prefs[Keys.SHOW_BLOCKED_NOTICE] = true
        }
    }
}
