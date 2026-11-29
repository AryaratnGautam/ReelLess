package com.example.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SettingsLoadState {
    data object Loading : SettingsLoadState
    data class Ready(val settings: FilterSettings) : SettingsLoadState
}

class SettingsViewModel(
    private val settingsStore: SettingsStore,
    private val onReloadInstagram: (() -> Unit)? = null,
    private val onClearCacheOnly: (() -> Unit)? = null,
    private val onClearCookiesAndSession: (() -> Unit)? = null,
) : ViewModel() {

    val loadState: StateFlow<SettingsLoadState> = settingsStore.settingsFlow
        .map<FilterSettings, SettingsLoadState> { SettingsLoadState.Ready(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = SettingsLoadState.Loading,
        )

    val settings: StateFlow<FilterSettings> = settingsStore.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = FilterSettings(),
        )

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun completeOnboarding() {
        viewModelScope.launch {
            settingsStore.completeOnboarding()
        }
    }

    fun setFilteringEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setFilteringEnabled(enabled)
        }
    }

    fun setHideReelsNavigation(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setHideReelsNavigation(enabled)
        }
    }

    fun setHideReelsCards(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setHideReelsCards(enabled)
        }
    }

    fun setBlockDirectReelsRoutes(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setBlockDirectReelsRoutes(enabled)
        }
    }

    fun setShowBlockedNotice(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setShowBlockedNotice(enabled)
        }
    }

    fun reloadInstagram() {
        onReloadInstagram?.invoke()
    }

    fun clearWebsiteCache(confirmationText: String) {
        onClearCacheOnly?.invoke()
        _statusMessage.value = confirmationText
    }

    fun clearWebsiteCookiesAndSession(confirmationText: String) {
        onClearCookiesAndSession?.invoke()
        _statusMessage.value = confirmationText
    }

    fun consumeStatusMessage() {
        _statusMessage.value = null
    }

    class Factory(
        private val settingsStore: SettingsStore,
        private val onReloadInstagram: () -> Unit,
        private val onClearCacheOnly: () -> Unit,
        private val onClearCookiesAndSession: () -> Unit,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                settingsStore = settingsStore,
                onReloadInstagram = onReloadInstagram,
                onClearCacheOnly = onClearCacheOnly,
                onClearCookiesAndSession = onClearCookiesAndSession,
            ) as T
        }
    }
}
