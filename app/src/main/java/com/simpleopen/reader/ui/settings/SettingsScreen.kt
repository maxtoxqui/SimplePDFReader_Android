package com.simpleopen.reader.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simpleopen.reader.BuildConfig
import com.simpleopen.reader.R
import com.simpleopen.reader.domain.model.BackupSummary
import com.simpleopen.reader.domain.model.ReadingTheme
import com.simpleopen.reader.simpleopen.i18n.AppLanguage
import com.simpleopen.reader.simpleopen.theme.ThemeMode
import java.time.LocalDate

private const val SOURCE_REPO_URL = "https://github.com/maxtoxqui/SimpleReader_Android"

private val BackupPickerMimeTypes = arrayOf(
    "application/json",
    "text/plain",
    "application/octet-stream",
    "*/*"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? -> uri?.let(viewModel::exportBackup) }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> uri?.let(viewModel::restoreBackup) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                is SettingsEvent.BackupSaved ->
                    context.getString(R.string.settings_backup_saved, backupCounts(context, event.summary))
                is SettingsEvent.BackupRestored ->
                    context.getString(R.string.settings_backup_restored, backupCounts(context, event.summary))
                SettingsEvent.BackupExportFailed -> context.getString(R.string.settings_backup_export_failed)
                SettingsEvent.BackupRestoreFailed -> context.getString(R.string.settings_backup_restore_failed)
            }
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.settings_title)) }) },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            // Appearance
            SectionHeader(stringResource(R.string.settings_section_appearance))
            Column(Modifier.selectableGroup()) {
                ThemeMode.entries.forEach { mode ->
                    RadioRow(
                        label = stringResource(mode.labelRes()),
                        selected = state.settings.themeMode == mode,
                        onClick = { viewModel.onThemeModeSelected(mode) }
                    )
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ListItem(
                    modifier = Modifier.toggleable(
                        value = state.settings.dynamicColor,
                        role = Role.Switch,
                        onValueChange = viewModel::onDynamicColorChanged
                    ),
                    headlineContent = { Text(stringResource(R.string.settings_dynamic_color)) },
                    supportingContent = { Text(stringResource(R.string.settings_dynamic_color_desc)) },
                    trailingContent = {
                        Switch(
                            checked = state.settings.dynamicColor,
                            onCheckedChange = null
                        )
                    }
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            // Language
            SectionHeader(stringResource(R.string.settings_section_language))
            Column(Modifier.selectableGroup()) {
                AppLanguage.entries.forEach { language ->
                    RadioRow(
                        label = stringResource(language.labelRes()),
                        selected = state.settings.language == language,
                        onClick = { viewModel.onLanguageSelected(language) }
                    )
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            // Reading
            SectionHeader(stringResource(R.string.settings_section_reading))
            Text(
                text = stringResource(R.string.settings_default_reading_theme),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Column(Modifier.selectableGroup()) {
                ReadingTheme.entries.forEach { theme ->
                    RadioRow(
                        label = stringResource(theme.labelRes()),
                        supporting = stringResource(theme.descriptionRes()),
                        selected = state.settings.defaultReadingTheme == theme,
                        onClick = { viewModel.onDefaultReadingThemeSelected(theme) }
                    )
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            // Backup
            SectionHeader(stringResource(R.string.settings_section_backup))
            Text(
                text = stringResource(R.string.settings_backup_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BackupButton(
                    label = stringResource(
                        if (state.isExportingBackup) R.string.settings_backup_exporting
                        else R.string.settings_backup_export
                    ),
                    busy = state.isExportingBackup,
                    enabled = !state.isBackupBusy,
                    primary = true,
                    iconVector = Icons.Outlined.Download,
                    onClick = {
                        runCatching { exportLauncher.launch("SimpleReader-Backup-${LocalDate.now()}.json") }
                            .onFailure { viewModel.onBackupExportLaunchFailed() }
                    },
                    modifier = Modifier.weight(1f)
                )
                BackupButton(
                    label = stringResource(
                        if (state.isRestoringBackup) R.string.settings_backup_restoring
                        else R.string.settings_backup_restore
                    ),
                    busy = state.isRestoringBackup,
                    enabled = !state.isBackupBusy,
                    primary = false,
                    iconVector = Icons.Outlined.Upload,
                    onClick = {
                        runCatching { restoreLauncher.launch(BackupPickerMimeTypes) }
                            .onFailure {
                                runCatching { restoreLauncher.launch(arrayOf("*/*")) }
                                    .onFailure { viewModel.onBackupRestoreLaunchFailed() }
                            }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            // About
            SectionHeader(stringResource(R.string.settings_section_about))
            ListItem(
                headlineContent = {
                    Text(stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME))
                },
                supportingContent = { Text(stringResource(R.string.settings_about_license)) }
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_about_foss_note)) }
            )
            ListItem(
                modifier = Modifier.clickable(
                    role = Role.Button,
                    onClick = {
                        try {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_REPO_URL))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (_: ActivityNotFoundException) {
                            // No browser installed: nothing to open.
                        }
                    }
                ),
                leadingContent = { Icon(Icons.Outlined.Code, contentDescription = null) },
                headlineContent = { Text(stringResource(R.string.settings_about_source)) },
                supportingContent = { Text(SOURCE_REPO_URL.removePrefix("https://")) }
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun RadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    supporting: String? = null
) {
    ListItem(
        modifier = Modifier.selectable(
            selected = selected,
            role = Role.RadioButton,
            onClick = onClick
        ),
        headlineContent = { Text(label) },
        supportingContent = supporting?.let { { Text(it) } },
        leadingContent = { RadioButton(selected = selected, onClick = null) }
    )
}

@Composable
private fun BackupButton(
    label: String,
    busy: Boolean,
    enabled: Boolean,
    primary: Boolean,
    iconVector: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val content: @Composable () -> Unit = {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        } else {
            Icon(iconVector, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        Text(text = label, modifier = Modifier.padding(start = 8.dp), maxLines = 1)
    }
    if (primary) {
        Button(onClick = onClick, enabled = enabled, modifier = modifier) { content() }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier) { content() }
    }
}

private fun backupCounts(context: android.content.Context, summary: BackupSummary): String {
    val res = context.resources
    val notes = summary.flagsCount + summary.commentsCount
    return context.getString(
        R.string.settings_backup_counts,
        res.getQuantityString(R.plurals.settings_backup_docs, summary.documentsCount, summary.documentsCount),
        res.getQuantityString(R.plurals.settings_backup_highlights, summary.highlightsCount, summary.highlightsCount),
        res.getQuantityString(R.plurals.settings_backup_notes, notes, notes)
    )
}

private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.settings_theme_system
    ThemeMode.LIGHT -> R.string.settings_theme_light
    ThemeMode.DARK -> R.string.settings_theme_dark
    ThemeMode.AMOLED -> R.string.settings_theme_amoled
}

private fun AppLanguage.labelRes(): Int = when (this) {
    AppLanguage.SYSTEM -> R.string.settings_language_system
    AppLanguage.ENGLISH -> R.string.settings_language_english
    AppLanguage.SPANISH -> R.string.settings_language_spanish
}

private fun ReadingTheme.labelRes(): Int = when (this) {
    ReadingTheme.NORMAL -> R.string.settings_reading_theme_normal
    ReadingTheme.DARK -> R.string.settings_reading_theme_dark
    ReadingTheme.SEPIA -> R.string.settings_reading_theme_sepia
}

private fun ReadingTheme.descriptionRes(): Int = when (this) {
    ReadingTheme.NORMAL -> R.string.settings_reading_theme_normal_desc
    ReadingTheme.DARK -> R.string.settings_reading_theme_dark_desc
    ReadingTheme.SEPIA -> R.string.settings_reading_theme_sepia_desc
}
