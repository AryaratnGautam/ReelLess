package com.example

import android.content.Context
import android.webkit.WebView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.browser.BrowserError
import com.example.browser.BrowserUiState
import com.example.diagnostics.DiagnosticsState
import com.example.diagnostics.FilterInitStatus
import com.example.diagnostics.OriginStatus
import com.example.settings.FilterSettings
import com.example.ui.browser.BrowserScreenContent
import com.example.ui.disclosure.FirstLaunchDisclosure
import com.example.ui.privacy.PrivacyScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.ReelLessTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ReelLessUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun firstLaunchDisclosure_explainsAffiliationAndTriggersContinue() {
        var continued = false
        composeRule.setContent {
            ReelLessTheme {
                FirstLaunchDisclosure(onContinue = { continued = true })
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("first_launch_disclosure").assertIsDisplayed()
        composeRule.onNodeWithTag("disclosure_continue_button").performScrollTo().performClick()
        assertTrue(continued)
    }

    @Test
    fun settingsScreen_displaysAllRequiredControlsAndDialogs() {
        var masterEnabled = true
        var reloadCalled = false
        var cacheCleared = false
        var sessionCleared = false
        var privacyOpened = false

        composeRule.setContent {
            ReelLessTheme {
                SettingsScreen(
                    settings = FilterSettings(
                        hasCompletedOnboarding = true,
                        filteringEnabled = masterEnabled,
                    ),
                    diagnostics = DiagnosticsState(
                        originStatus = OriginStatus.AllowedInstagram("www.instagram.com"),
                        filterInitStatus = FilterInitStatus.DocumentStartActive,
                        sessionHiddenElementsCount = 4,
                        sessionRedirectedRoutesCount = 1,
                        filterEngineVersion = "1.1.0",
                    ),
                    statusMessage = null,
                    onConsumeStatusMessage = {},
                    onFilteringEnabledChanged = { masterEnabled = it },
                    onHideNavChanged = {},
                    onHideCardsChanged = {},
                    onBlockRoutesChanged = {},
                    onShowNoticeChanged = {},
                    onReloadInstagram = { reloadCalled = true },
                    onClearCache = { cacheCleared = true },
                    onClearCookiesAndSession = { sessionCleared = true },
                    onOpenPrivacy = { privacyOpened = true },
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("switch_filtering_enabled").assertIsOn()
        composeRule.onNodeWithTag("switch_hide_navigation").assertIsOn()
        composeRule.onNodeWithTag("settings_filtering_status").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("settings_reload_button").performScrollTo().performClick()
        assertTrue(reloadCalled)

        composeRule.onNodeWithTag("settings_clear_cache_button").performScrollTo().performClick()
        assertTrue(cacheCleared)

        composeRule.onNodeWithTag("clear_data_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("clear_data_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_clear_data_button").performClick()
        assertTrue(sessionCleared)

        composeRule.onNodeWithTag("settings_privacy_button").performScrollTo().performClick()
        assertTrue(privacyOpened)

        composeRule.onNodeWithTag("settings_app_version").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("switch_filtering_enabled").performScrollTo().performClick()
        assertEquals(false, masterEnabled)
    }

    @Test
    fun settingsScreen_reflectsDisabledFilteringState() {
        composeRule.setContent {
            ReelLessTheme {
                SettingsScreen(
                    settings = FilterSettings(
                        hasCompletedOnboarding = true,
                        filteringEnabled = false,
                    ),
                    diagnostics = DiagnosticsState(),
                    statusMessage = null,
                    onConsumeStatusMessage = {},
                    onFilteringEnabledChanged = {},
                    onHideNavChanged = {},
                    onHideCardsChanged = {},
                    onBlockRoutesChanged = {},
                    onShowNoticeChanged = {},
                    onReloadInstagram = {},
                    onClearCache = {},
                    onClearCookiesAndSession = {},
                    onOpenPrivacy = {},
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("switch_filtering_enabled").assertIsOff()
        composeRule.onNodeWithText("Filtering disabled").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun browserScreen_showsRetryOnErrorNoticesAndSettingsTrigger() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var retried = false
        var openedSettings = false
        composeRule.setContent {
            ReelLessTheme {
                BrowserScreenContent(
                    uiState = BrowserUiState(
                        isLoading = false,
                        error = BrowserError.Timeout,
                        filterWarning = false,
                        showBlockedNoticeBanner = true,
                        pendingExternalUrl = null,
                    ),
                    onRetryClick = { retried = true },
                    onOpenSettings = { openedSettings = true },
                    onDismissBlockedNotice = {},
                    onConfirmExternalUrl = {},
                    onDismissExternalUrl = {},
                    onOpenInstagramExternalFallback = {},
                    webViewFactory = { WebView(context) },
                    webViewRelease = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("browser_error_state").assertIsDisplayed()
        composeRule.onNodeWithTag("blocked_reels_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("browser_retry_button").performClick()
        assertTrue(retried)
        composeRule.onNodeWithTag("open_settings_button").performClick()
        assertTrue(openedSettings)
    }

    @Test
    fun browserScreen_showsExternalLinkDialogWhenPendingUrlPresent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var confirmedUrl: String? = null
        composeRule.setContent {
            ReelLessTheme {
                BrowserScreenContent(
                    uiState = BrowserUiState(
                        isLoading = false,
                        error = BrowserError.Timeout,
                        pendingExternalUrl = "https://example.com/",
                    ),
                    onRetryClick = {},
                    onOpenSettings = {},
                    onDismissBlockedNotice = {},
                    onConfirmExternalUrl = { confirmedUrl = it },
                    onDismissExternalUrl = {},
                    onOpenInstagramExternalFallback = {},
                    webViewFactory = { WebView(context) },
                    webViewRelease = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("external_link_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Open in browser").performClick()
        assertEquals("https://example.com/", confirmedUrl)
    }

    @Test
    fun privacyScreen_rendersAllPrivacyCards() {
        composeRule.setContent {
            ReelLessTheme {
                PrivacyScreen(onBack = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Local-only preferences").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Instagram handles your account").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Zero tracking & minimal permissions").performScrollTo().assertIsDisplayed()
    }
}
