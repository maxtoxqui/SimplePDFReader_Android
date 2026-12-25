package com.simpleopen.reader.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cash.turbine.test
import com.simpleopen.reader.domain.model.ReadingTheme
import com.simpleopen.reader.simpleopen.i18n.AppLanguage
import com.simpleopen.reader.simpleopen.theme.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    private fun createRepository(scope: TestScope): SettingsRepository {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope.backgroundScope,
            produceFile = { tempFolder.newFile("test_settings.preferences_pb") }
        )
        return SettingsRepository(dataStore)
    }

    @Test
    fun defaults_matchSimpleOpenSpec() = runTest(UnconfinedTestDispatcher()) {
        val repo = createRepository(this)
        repo.settings.test {
            val initial = awaitItem()
            assertEquals(ThemeMode.SYSTEM, initial.themeMode)
            assertFalse(initial.dynamicColor)
            assertEquals(AppLanguage.SYSTEM, initial.language)
            assertEquals(ReadingTheme.NORMAL, initial.defaultReadingTheme)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun updates_persistAndEmitAcrossAllSettings() = runTest(UnconfinedTestDispatcher()) {
        val repo = createRepository(this)

        repo.setThemeMode(ThemeMode.AMOLED)
        repo.setDynamicColor(true)
        repo.setLanguage(AppLanguage.SPANISH)
        repo.setDefaultReadingTheme(ReadingTheme.SEPIA)

        repo.settings.test {
            val updated = awaitItem()
            assertEquals(ThemeMode.AMOLED, updated.themeMode)
            assertTrue(updated.dynamicColor)
            assertEquals(AppLanguage.SPANISH, updated.language)
            assertEquals(ReadingTheme.SEPIA, updated.defaultReadingTheme)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun ioExceptionOnRead_fallsBackToDefaults() = runTest(UnconfinedTestDispatcher()) {
        val failingDataStore = object : androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
            override val data = kotlinx.coroutines.flow.flow<androidx.datastore.preferences.core.Preferences> {
                throw java.io.IOException("Simulated disk read error")
            }

            override suspend fun updateData(
                transform: suspend (t: androidx.datastore.preferences.core.Preferences) -> androidx.datastore.preferences.core.Preferences
            ): androidx.datastore.preferences.core.Preferences {
                throw java.io.IOException("Simulated disk write error")
            }
        }
        val repo = SettingsRepository(failingDataStore)
        repo.settings.test {
            val fallback = awaitItem()
            assertEquals(ThemeMode.SYSTEM, fallback.themeMode)
            assertFalse(fallback.dynamicColor)
            assertEquals(AppLanguage.SYSTEM, fallback.language)
            assertEquals(ReadingTheme.NORMAL, fallback.defaultReadingTheme)
            awaitComplete()
        }
    }
}
