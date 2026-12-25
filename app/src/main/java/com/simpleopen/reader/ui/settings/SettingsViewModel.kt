package com.simpleopen.reader.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simpleopen.reader.data.AppSettings
import com.simpleopen.reader.data.BackupManager
import com.simpleopen.reader.data.SettingsRepository
import com.simpleopen.reader.domain.model.BackupSummary
import com.simpleopen.reader.domain.model.ReadingTheme
import com.simpleopen.reader.simpleopen.i18n.AppLanguage
import com.simpleopen.reader.simpleopen.i18n.LocaleManager
import com.simpleopen.reader.simpleopen.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val isExportingBackup: Boolean = false,
    val isRestoringBackup: Boolean = false
) {
    val isBackupBusy: Boolean get() = isExportingBackup || isRestoringBackup
}

/** One-shot results shown as snackbars. */
sealed interface SettingsEvent {
    data class BackupSaved(val summary: BackupSummary) : SettingsEvent
    data class BackupRestored(val summary: BackupSummary) : SettingsEvent
    data object BackupExportFailed : SettingsEvent
    data object BackupRestoreFailed : SettingsEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val backupManager: BackupManager
) : ViewModel() {

    private val backupBusy = MutableStateFlow(BackupBusy())

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        backupBusy
    ) { settings, busy ->
        SettingsUiState(
            settings = settings,
            isExportingBackup = busy.exporting,
            isRestoringBackup = busy.restoring
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(settings = settingsRepository.snapshotBlocking())
    )

    private val eventChannel = Channel<SettingsEvent>(Channel.BUFFERED)
    val events: Flow<SettingsEvent> = eventChannel.receiveAsFlow()

    fun onThemeModeSelected(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun onDynamicColorChanged(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDynamicColor(enabled) }
    }

    fun onLanguageSelected(language: AppLanguage) {
        viewModelScope.launch {
            settingsRepository.setLanguage(language)
            // Applying per-app locales recreates the activity, so persist first.
            LocaleManager.applyLanguage(language)
        }
    }

    fun onDefaultReadingThemeSelected(theme: ReadingTheme) {
        viewModelScope.launch { settingsRepository.setDefaultReadingTheme(theme) }
    }

    fun exportBackup(target: Uri) {
        if (uiState.value.isBackupBusy) return
        viewModelScope.launch {
            backupBusy.update { it.copy(exporting = true) }
            val result = try {
                backupManager.exportBackupToUri(target)
            } finally {
                backupBusy.update { it.copy(exporting = false) }
            }
            eventChannel.send(
                result.fold(
                    onSuccess = { SettingsEvent.BackupSaved(it) },
                    onFailure = { SettingsEvent.BackupExportFailed }
                )
            )
        }
    }

    fun restoreBackup(source: Uri) {
        if (uiState.value.isBackupBusy) return
        viewModelScope.launch {
            backupBusy.update { it.copy(restoring = true) }
            val result = try {
                backupManager.importBackupFromUri(source)
            } finally {
                backupBusy.update { it.copy(restoring = false) }
            }
            eventChannel.send(
                result.fold(
                    onSuccess = { SettingsEvent.BackupRestored(it) },
                    onFailure = { SettingsEvent.BackupRestoreFailed }
                )
            )
        }
    }

    fun onBackupExportLaunchFailed() {
        viewModelScope.launch { eventChannel.send(SettingsEvent.BackupExportFailed) }
    }

    fun onBackupRestoreLaunchFailed() {
        viewModelScope.launch { eventChannel.send(SettingsEvent.BackupRestoreFailed) }
    }

    private data class BackupBusy(val exporting: Boolean = false, val restoring: Boolean = false)
}
