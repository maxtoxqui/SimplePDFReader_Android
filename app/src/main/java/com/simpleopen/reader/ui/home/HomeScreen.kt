package com.simpleopen.reader.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simpleopen.reader.data.BackupManager
import com.simpleopen.reader.data.DocumentRepository
import kotlinx.coroutines.launch
import java.time.LocalDate

private val SupportedPickerMimeTypes = arrayOf(
    "application/pdf",
    "text/markdown",
    "text/x-markdown",
    "text/plain",
    "application/octet-stream",
    "*/*"
)

private val BackupPickerMimeTypes = arrayOf(
    "application/json",
    "text/plain",
    "application/octet-stream",
    "*/*"
)

@Composable
fun HomeScreen(
    repository: DocumentRepository,
    onOpenDocument: (android.net.Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.provideFactory(repository)
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var currentLanguageOption by remember {
        mutableStateOf(resolveCurrentLanguageOption())
    }
    // Keep synced when system/per-app configuration updates
    LaunchedEffect(configuration) {
        currentLanguageOption = resolveCurrentLanguageOption()
    }

    val strings = rememberHomeStrings(currentLanguageOption)
    var showPreferencesSheet by rememberSaveable { mutableStateOf(false) }
    var isExportingBackup by remember { mutableStateOf(false) }
    var isRestoringBackup by remember { mutableStateOf(false) }
    val isBackupBusy = isExportingBackup || isRestoringBackup

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { targetUri: Uri? ->
        if (targetUri != null) {
            coroutineScope.launch {
                isExportingBackup = true
                val result = try {
                    BackupManager.getInstance(context.applicationContext)
                        .exportBackupToUri(targetUri)
                } finally {
                    isExportingBackup = false
                }
                showPreferencesSheet = false
                val message = result.fold(
                    onSuccess = { summary -> strings.formatBackupSaved(summary) },
                    onFailure = { strings.backupExportFailedMessage }
                )
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                    message = message,
                    duration = SnackbarDuration.Long
                )
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { sourceUri: Uri? ->
        if (sourceUri != null) {
            coroutineScope.launch {
                isRestoringBackup = true
                val result = try {
                    BackupManager.getInstance(context.applicationContext)
                        .importBackupFromUri(sourceUri)
                } finally {
                    isRestoringBackup = false
                }
                if (result.isSuccess) {
                    viewModel.refreshDefaultReadingTheme()
                }
                showPreferencesSheet = false
                val message = result.fold(
                    onSuccess = { summary -> strings.formatBackupRestored(summary) },
                    onFailure = { strings.backupRestoreFailedMessage }
                )
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                    message = message,
                    duration = SnackbarDuration.Long
                )
            }
        }
    }

    val launchExportBackup: () -> Unit = {
        if (!isBackupBusy) {
            val suggestedFilename = "SimpleReader-Backup-${LocalDate.now()}.json"
            runCatching {
                exportBackupLauncher.launch(suggestedFilename)
            }.onFailure {
                coroutineScope.launch {
                    showPreferencesSheet = false
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = strings.backupExportFailedMessage,
                        duration = SnackbarDuration.Short
                    )
                }
            }
        }
    }

    val launchRestoreBackup: () -> Unit = {
        if (!isBackupBusy) {
            runCatching {
                restoreBackupLauncher.launch(BackupPickerMimeTypes)
            }.onFailure {
                runCatching { restoreBackupLauncher.launch(arrayOf("*/*")) }
            }
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            viewModel.onDocumentPicked(
                context = context,
                uri = pickedUri,
                onReadyToNavigate = { validUri ->
                    onOpenDocument(validUri)
                },
                onUnsupportedFile = {
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            message = strings.unsupportedFileMessage,
                            duration = SnackbarDuration.Short
                        )
                    }
                },
                onOpenError = {
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            message = strings.errorOpeningFileMessage,
                            duration = SnackbarDuration.Short
                        )
                    }
                }
            )
        }
    }

    val launchFilePicker: () -> Unit = {
        runCatching {
            openDocumentLauncher.launch(SupportedPickerMimeTypes)
        }.onFailure {
            // Fallback for OEM document pickers that reject multi-MIME arrays
            runCatching { openDocumentLauncher.launch(arrayOf("*/*")) }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(10.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        },
        floatingActionButton = {
            if (!uiState.isLoading && !uiState.isLibraryEmpty) {
                Surface(
                    onClick = launchFilePicker,
                    enabled = !uiState.isOpeningDocument,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    border = BorderStroke(
                        width = 0.75.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
                    ),
                    tonalElevation = 0.dp,
                    shadowElevation = 2.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 13.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (uiState.isOpeningDocument) {
                                strings.openingDocumentStatus
                            } else {
                                strings.openDocument
                            },
                            style = MaterialTheme.typography.labelLarge,
                            letterSpacing = 0.2.sp
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            EditorialMasthead(
                strings = strings,
                totalDocumentCount = uiState.totalDocumentCount,
                onOpenSettings = {
                    viewModel.refreshDefaultReadingTheme()
                    showPreferencesSheet = true
                }
            )

            when {
                uiState.isLoading -> {
                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    )
                    Box(modifier = Modifier.fillMaxSize())
                }

                uiState.isLibraryEmpty -> {
                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EditorialEmptyLibraryCard(
                            strings = strings,
                            onOpenDocumentClick = launchFilePicker,
                            isOpening = uiState.isOpeningDocument
                        )
                    }
                }

                else -> {
                    LibrarySearchAndFilterBar(
                        strings = strings,
                        searchQuery = uiState.searchQuery,
                        onSearchQueryChange = viewModel::onSearchQueryChange,
                        selectedFilter = uiState.formatFilter,
                        onFilterChange = viewModel::onFormatFilterChange,
                        viewMode = uiState.viewMode,
                        onViewModeChange = viewModel::onSetViewMode
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    )

                    if (uiState.isFilterResultEmpty) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp, vertical = 28.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            NoFilterMatchesCard(
                                strings = strings,
                                onClearFilters = viewModel::clearFilters
                            )
                        }
                    } else {
                        val gridColumns = if (uiState.viewMode == LibraryViewMode.LIST) {
                            GridCells.Fixed(1)
                        } else {
                            GridCells.Adaptive(minSize = 152.dp)
                        }

                        LazyVerticalGrid(
                            columns = gridColumns,
                            contentPadding = PaddingValues(
                                start = 20.dp,
                                end = 20.dp,
                                top = 16.dp,
                                bottom = 96.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (uiState.pinnedDocuments.isNotEmpty()) {
                                item(
                                    key = "pinned_section_header",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    EditorialSectionHeader(
                                        title = strings.sectionPinned,
                                        count = uiState.pinnedDocuments.size
                                    )
                                }

                                item(
                                    key = "pinned_section_row",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    PinnedDocumentsShelf(
                                        pinnedDocuments = uiState.pinnedDocuments,
                                        strings = strings,
                                        onOpenDocument = { pinnedDoc ->
                                            val uri = Uri.parse(pinnedDoc.uriString)
                                            viewModel.onExistingDocumentOpened(uri)
                                            onOpenDocument(uri)
                                        },
                                        onTogglePin = { pinnedDoc ->
                                            viewModel.onTogglePin(pinnedDoc.uriString)
                                        }
                                    )
                                }

                                item(
                                    key = "pinned_section_spacer",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                            }

                            item(
                                key = "recent_section_header",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                EditorialSectionHeader(
                                    title = strings.sectionRecent,
                                    count = uiState.recentDocuments.size
                                )
                            }

                            items(
                                items = uiState.recentDocuments,
                                key = { "recent_${it.uriString}" }
                            ) { doc ->
                                val openAction = {
                                    val uri = Uri.parse(doc.uriString)
                                    viewModel.onExistingDocumentOpened(uri)
                                    onOpenDocument(uri)
                                }
                                val pinAction = {
                                    viewModel.onTogglePin(doc.uriString)
                                }
                                val removeAction = {
                                    viewModel.onRemoveDocument(doc.uriString)
                                }

                                if (uiState.viewMode == LibraryViewMode.LIST) {
                                    RecentDocumentListCard(
                                        doc = doc,
                                        strings = strings,
                                        onOpen = openAction,
                                        onTogglePin = pinAction,
                                        onRemove = removeAction
                                    )
                                } else {
                                    RecentDocumentGridCard(
                                        doc = doc,
                                        strings = strings,
                                        onOpen = openAction,
                                        onTogglePin = pinAction,
                                        onRemove = removeAction
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPreferencesSheet) {
        PreferencesBottomSheet(
            strings = strings,
            currentLanguage = currentLanguageOption,
            onSelectLanguage = { selectedOption ->
                currentLanguageOption = selectedOption
                applyApplicationLanguage(selectedOption)
            },
            defaultReadingTheme = uiState.defaultReadingTheme,
            onSelectDefaultTheme = { theme ->
                viewModel.onSetDefaultReadingTheme(theme)
            },
            isExportingBackup = isExportingBackup,
            isRestoringBackup = isRestoringBackup,
            onExportBackup = launchExportBackup,
            onRestoreBackup = launchRestoreBackup,
            onDismiss = { showPreferencesSheet = false }
        )
    }
}
