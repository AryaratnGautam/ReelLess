package com.example.settings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `settings actions update store and trigger cache or session callbacks`() = runTest {
        val fakeStore = FakeSettingsStore()
        var reloaded = false
        var cacheCleared = false
        var sessionCleared = false

        val viewModel = SettingsViewModel(
            settingsStore = fakeStore,
            onReloadInstagram = { reloaded = true },
            onClearCacheOnly = { cacheCleared = true },
            onClearCookiesAndSession = { sessionCleared = true },
        )

        viewModel.completeOnboarding()
        viewModel.setFilteringEnabled(false)
        advanceUntilIdle()

        assertTrue(fakeStore.state.value.hasCompletedOnboarding)
        assertFalse(fakeStore.state.value.filteringEnabled)

        viewModel.reloadInstagram()
        assertTrue(reloaded)

        viewModel.clearWebsiteCache("Cache cleared")
        assertTrue(cacheCleared)
        assertEquals("Cache cleared", viewModel.statusMessage.value)

        viewModel.clearWebsiteCookiesAndSession("Session cleared")
        assertTrue(sessionCleared)
        assertEquals("Session cleared", viewModel.statusMessage.value)

        viewModel.consumeStatusMessage()
        assertEquals(null, viewModel.statusMessage.value)
    }

    private class FakeSettingsStore : SettingsStore {
        val state = MutableStateFlow(FilterSettings())
        override val settingsFlow: Flow<FilterSettings> = state

        override suspend fun completeOnboarding() {
            state.value = state.value.copy(hasCompletedOnboarding = true)
        }

        override suspend fun setFilteringEnabled(enabled: Boolean) {
            state.value = state.value.copy(filteringEnabled = enabled)
        }

        override suspend fun setHideReelsNavigation(enabled: Boolean) {
            state.value = state.value.copy(hideReelsNavigation = enabled)
        }

        override suspend fun setHideReelsCards(enabled: Boolean) {
            state.value = state.value.copy(hideReelsCards = enabled)
        }

        override suspend fun setBlockDirectReelsRoutes(enabled: Boolean) {
            state.value = state.value.copy(blockDirectReelsRoutes = enabled)
        }

        override suspend fun setShowBlockedNotice(enabled: Boolean) {
            state.value = state.value.copy(showBlockedNotice = enabled)
        }

        override suspend fun resetFilterSettings() {
            state.value = state.value.copy(
                filteringEnabled = true,
                hideReelsNavigation = true,
                hideReelsCards = true,
                blockDirectReelsRoutes = true,
                showBlockedNotice = true,
            )
        }
    }
}
