package com.example

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.browser.BrowserViewModel
import com.example.browser.InstagramWebViewHost
import com.example.diagnostics.DiagnosticsRepository
import com.example.settings.SettingsLoadState
import com.example.settings.SettingsRepository
import com.example.settings.SettingsViewModel
import com.example.ui.browser.BrowserScreen

/**
 * Holds session-scoped dependencies across configuration changes and cleans up the WebView
 * when the application scope clears.
 */
class ReelLessContainerViewModel(application: Application) : AndroidViewModel(application) {
    val settingsRepository = SettingsRepository(application)
    val diagnosticsRepository = DiagnosticsRepository()
    val webViewHost = InstagramWebViewHost(application, diagnosticsRepository)

    override fun onCleared() {
        webViewHost.destroy()
        super.onCleared()
    }
}

@Composable
fun ReelLessApp(
    container: ReelLessContainerViewModel = viewModel(),
) {
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = remember(container) {
            SettingsViewModel.Factory(
                settingsStore = container.settingsRepository,
                onReloadInstagram = { container.webViewHost.reloadInstagramHome() },
                onClearCacheOnly = { container.webViewHost.clearCacheOnly() },
                onClearCookiesAndSession = { container.webViewHost.clearWebsiteCookiesAndSession() },
            )
        }
    )
    val browserViewModel: BrowserViewModel = viewModel(
        factory = remember(container) {
            BrowserViewModel.Factory(
                webViewHost = container.webViewHost,
                settingsStore = container.settingsRepository,
            )
        }
    )

    val loadState by settingsViewModel.loadState.collectAsStateWithLifecycle()

    when (loadState) {
        is SettingsLoadState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            )
        }

        is SettingsLoadState.Ready -> {
            BrowserScreen(
                viewModel = browserViewModel,
                onOpenSettings = {},
            )
        }
    }
}
