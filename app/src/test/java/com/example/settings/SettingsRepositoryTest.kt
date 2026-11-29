package com.example.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `defaults have master filtering enabled and disclosure incomplete`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = TestScope(UnconfinedTestDispatcher(testScheduler)),
            produceFile = { tempFolder.newFile("test_defaults.preferences_pb") },
        )
        val repo = SettingsRepository(dataStore)

        val initial = repo.settingsFlow.first()
        assertFalse(initial.hasCompletedOnboarding)
        assertTrue(initial.filteringEnabled)
        assertTrue(initial.hideReelsNavigation)
        assertTrue(initial.hideReelsCards)
        assertTrue(initial.blockDirectReelsRoutes)
        assertTrue(initial.showBlockedNotice)
    }

    @Test
    fun `persists switch updates and resets filter switches while keeping disclosure acknowledged`() = runTest {
        val file = tempFolder.newFile("test_persist.preferences_pb")
        val scope = TestScope(UnconfinedTestDispatcher(testScheduler))
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file },
        )
        val repo = SettingsRepository(dataStore)

        repo.completeOnboarding()
        repo.setFilteringEnabled(false)
        repo.setHideReelsNavigation(false)
        repo.setHideReelsCards(false)
        repo.setBlockDirectReelsRoutes(false)
        repo.setShowBlockedNotice(false)

        val updated = repo.settingsFlow.first()
        assertEquals(
            FilterSettings(
                hasCompletedOnboarding = true,
                filteringEnabled = false,
                hideReelsNavigation = false,
                hideReelsCards = false,
                blockDirectReelsRoutes = false,
                showBlockedNotice = false,
            ),
            updated,
        )

        repo.resetFilterSettings()
        val afterReset = repo.settingsFlow.first()
        assertTrue(afterReset.hasCompletedOnboarding)
        assertTrue(afterReset.filteringEnabled)
        assertTrue(afterReset.hideReelsNavigation)
        assertTrue(afterReset.hideReelsCards)
        assertTrue(afterReset.blockDirectReelsRoutes)
        assertTrue(afterReset.showBlockedNotice)
    }
}
