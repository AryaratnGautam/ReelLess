package com.example.browser

import android.content.Context
import android.net.Uri
import android.webkit.WebView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.settings.FilterSettings
import com.example.settings.SettingsStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BrowserUiState(
    val isLoading: Boolean = false,
    val loadingProgress: Int = 0,
    val canGoBack: Boolean = false,
    val currentAllowedHost: String? = null,
    val error: BrowserError? = null,
    val filterWarning: Boolean = false,
    val rendererUnresponsive: Boolean = false,
    val filtersEnabled: Boolean = true,
    val showBlockedNoticeBanner: Boolean = false,
    val pendingExternalUrl: String? = null,
    val pendingFileChooser: FileChooserRequest? = null,
)

class BrowserViewModel(
    private val webViewHost: InstagramWebViewHost,
    settingsStore: SettingsStore,
) : ViewModel() {

    private val _noticeVisible = MutableStateFlow(false)
    private var noticeHideJob: Job? = null
    private var loadTimeoutJob: Job? = null

    val settings: StateFlow<FilterSettings> = settingsStore.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = FilterSettings(),
        )

    val uiState: StateFlow<BrowserUiState> = combine(
        webViewHost.snapshot,
        settings,
        _noticeVisible,
    ) { snapshot, currentSettings, noticeVisible ->
        BrowserUiState(
            isLoading = snapshot.isLoading,
            loadingProgress = snapshot.progress,
            canGoBack = snapshot.canGoBack,
            currentAllowedHost = snapshot.currentAllowedHost,
            error = snapshot.error,
            filterWarning = snapshot.filterWarning && currentSettings.filteringEnabled,
            rendererUnresponsive = snapshot.rendererUnresponsive,
            filtersEnabled = currentSettings.hasAnyFilterEnabled,
            showBlockedNoticeBanner = noticeVisible && currentSettings.showBlockedNotice,
            pendingExternalUrl = snapshot.pendingExternalUrl,
            pendingFileChooser = snapshot.pendingFileChooser,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = BrowserUiState(),
    )

    init {
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { updated ->
                webViewHost.updateSettings(updated)
            }
        }
        viewModelScope.launch {
            webViewHost.snapshot
                .map { it.blockedNoticeToken }
                .distinctUntilChanged()
                .collect { token ->
                    if (token != 0L) {
                        triggerTimedBlockedNotice()
                    }
                }
        }
        viewModelScope.launch {
            webViewHost.snapshot
                .map { it.isLoading }
                .distinctUntilChanged()
                .collect { loading ->
                    if (loading) {
                        startLoadTimeoutWatchdog()
                    } else {
                        loadTimeoutJob?.cancel()
                    }
                }
        }
    }

    fun attachWebView(activityContext: Context): WebView? =
        webViewHost.attachActivityContext(activityContext)

    fun detachWebView(view: WebView) {
        webViewHost.detachActivityContext(view)
    }

    fun flushCookies() {
        webViewHost.flushCookies()
    }

    fun onNavigateBack(): Boolean = webViewHost.goBackInWebView()

    fun onRetry() {
        webViewHost.retryLoad()
    }

    fun dismissBlockedNotice() {
        noticeHideJob?.cancel()
        _noticeVisible.value = false
    }

    fun dismissExternalUrlDialog() {
        webViewHost.clearPendingExternalUrl()
    }

    fun deliverFileChooserResult(uris: Array<Uri>?) {
        webViewHost.deliverFileChooserResult(uris)
    }

    private fun startLoadTimeoutWatchdog() {
        loadTimeoutJob?.cancel()
        loadTimeoutJob = viewModelScope.launch {
            delay(LOAD_TIMEOUT_MS)
            if (webViewHost.snapshot.value.isLoading && webViewHost.snapshot.value.progress < 90) {
                webViewHost.markLoadTimedOut()
            }
        }
    }

    private fun triggerTimedBlockedNotice() {
        noticeHideJob?.cancel()
        _noticeVisible.value = true
        noticeHideJob = viewModelScope.launch {
            delay(3_500L)
            _noticeVisible.value = false
        }
    }

    class Factory(
        private val webViewHost: InstagramWebViewHost,
        private val settingsStore: SettingsStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BrowserViewModel(webViewHost, settingsStore) as T
        }
    }

    private companion object {
        const val LOAD_TIMEOUT_MS = 25_000L
    }
}
