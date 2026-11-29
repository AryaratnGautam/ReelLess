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
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.browser.BrowserViewModel
import com.example.browser.InstagramWebViewHost
import com.example.diagnostics.DiagnosticsRepository
import com.example.navigation.InstagramRoute
import com.example.navigation.PrivacyRoute
import com.example.navigation.SettingsRoute
import com.example.settings.SettingsLoadState
import com.example.settings.SettingsRepository
import com.example.settings.SettingsViewModel
import com.example.ui.browser.BrowserScreen
import com.example.ui.disclosure.FirstLaunchDisclosure
import com.example.ui.privacy.PrivacyScreen
import com.example.ui.settings.SettingsScreen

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
    val diagnosticsState by container.diagnosticsRepository.state.collectAsStateWithLifecycle()
    val settingsStatusMessage by settingsViewModel.statusMessage.collectAsStateWithLifecycle()

    when (val readyState = loadState) {
        is SettingsLoadState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            )
        }

        is SettingsLoadState.Ready -> {
            if (!readyState.settings.hasCompletedOnboarding) {
                FirstLaunchDisclosure(
                    onContinue = { settingsViewModel.completeOnboarding() },
                )
            } else {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = InstagramRoute,
                ) {
                    composable<InstagramRoute> {
                        BrowserScreen(
                            viewModel = browserViewModel,
                            onOpenSettings = {
                                navController.navigate(SettingsRoute) {
                                    launchSingleTop = true
                                }
                            },
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            settings = readyState.settings,
                            diagnostics = diagnosticsState,
                            statusMessage = settingsStatusMessage,
                            onConsumeStatusMessage = settingsViewModel::consumeStatusMessage,
                            onFilteringEnabledChanged = settingsViewModel::setFilteringEnabled,
                            onHideNavChanged = settingsViewModel::setHideReelsNavigation,
                            onHideCardsChanged = settingsViewModel::setHideReelsCards,
                            onBlockRoutesChanged = settingsViewModel::setBlockDirectReelsRoutes,
                            onShowNoticeChanged = settingsViewModel::setShowBlockedNotice,
                            onReloadInstagram = {
                                settingsViewModel.reloadInstagram()
                                navController.popBackStack(InstagramRoute, inclusive = false)
                            },
                            onClearCache = settingsViewModel::clearWebsiteCache,
                            onClearCookiesAndSession = settingsViewModel::clearWebsiteCookiesAndSession,
                            onOpenPrivacy = {
                                navController.navigate(PrivacyRoute) {
                                    launchSingleTop = true
                                }
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable<PrivacyRoute> {
                        PrivacyScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}
