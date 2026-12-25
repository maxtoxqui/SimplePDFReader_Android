package com.simpleopen.reader.ui.settings

import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cash.turbine.test
import com.simpleopen.reader.data.BackupManager
import com.simpleopen.reader.data.SettingsRepository
import com.simpleopen.reader.domain.model.BackupSummary
import com.simpleopen.reader.domain.model.ReadingTheme
import com.simpleopen.reader.simpleopen.theme.ThemeMode
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        scope: TestScope,
        backupManager: BackupManager = mockk(relaxed = true)
    ): SettingsViewModel {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope.backgroundScope,
            produceFile = { tempFolder.newFile("vm_settings_${System.nanoTime()}.preferences_pb") }
        )
        return SettingsViewModel(SettingsRepository(dataStore), backupManager)
    }

    @Test
    fun appearanceAndReadingUpdates_flowIntoUiState() = runTest(testDispatcher) {
        val vm = createViewModel(this)

        vm.onThemeModeSelected(ThemeMode.AMOLED)
        vm.onDynamicColorChanged(true)
        vm.onDefaultReadingThemeSelected(ReadingTheme.DARK)

        vm.uiState.test {
            val latest = awaitItem()
            assertEquals(ThemeMode.AMOLED, latest.settings.themeMode)
            assertTrue(latest.settings.dynamicColor)
            assertEquals(ReadingTheme.DARK, latest.settings.defaultReadingTheme)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun exportAndRestoreBackup_emitSuccessAndFailureEvents() = runTest(testDispatcher) {
        val summary = BackupSummary(
            documentsCount = 2,
            highlightsCount = 5,
            flagsCount = 1,
            commentsCount = 3
        )
        val uri = mockk<Uri>()
        val backupManager = mockk<BackupManager>()
        coEvery { backupManager.exportBackupToUri(uri) } returns Result.success(summary)
        coEvery { backupManager.importBackupFromUri(uri) } returns Result.failure(IllegalStateException("bad file"))

        val vm = createViewModel(this, backupManager)

        vm.events.test {
            vm.exportBackup(uri)
            assertEquals(SettingsEvent.BackupSaved(summary), awaitItem())

            vm.restoreBackup(uri)
            assertEquals(SettingsEvent.BackupRestoreFailed, awaitItem())

            vm.onBackupExportLaunchFailed()
            assertEquals(SettingsEvent.BackupExportFailed, awaitItem())

            vm.onBackupRestoreLaunchFailed()
            assertEquals(SettingsEvent.BackupRestoreFailed, awaitItem())

            cancelAndIgnoreRemainingEvents()
        }
    }
}
