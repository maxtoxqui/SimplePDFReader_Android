package com.simpleopen.reader.ui.home

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.simpleopen.reader.data.DocumentRepository
import com.simpleopen.reader.model.DocumentType
import com.simpleopen.reader.model.ReadingTheme
import com.simpleopen.reader.model.RecentDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class FormatFilter {
    ALL,
    PDF,
    MARKDOWN
}

enum class LibraryViewMode {
    LIST,
    GRID
}

data class HomeUiState(
    val isLoading: Boolean = true,
    val isOpeningDocument: Boolean = false,
    val totalDocumentCount: Int = 0,
    val pinnedDocuments: List<RecentDocument> = emptyList(),
    val recentDocuments: List<RecentDocument> = emptyList(),
    val searchQuery: String = "",
    val formatFilter: FormatFilter = FormatFilter.ALL,
    val viewMode: LibraryViewMode = LibraryViewMode.LIST,
    val defaultReadingTheme: ReadingTheme = ReadingTheme.NORMAL
) {
    val isLibraryEmpty: Boolean
        get() = !isLoading && totalDocumentCount == 0

    val hasActiveFilter: Boolean
        get() = searchQuery.isNotBlank() || formatFilter != FormatFilter.ALL

    val isFilterResultEmpty: Boolean
        get() = !isLoading && totalDocumentCount > 0 && recentDocuments.isEmpty()
}

private data class LocalControlsState(
    val searchQuery: String = "",
    val formatFilter: FormatFilter = FormatFilter.ALL,
    val viewMode: LibraryViewMode = LibraryViewMode.LIST,
    val defaultReadingTheme: ReadingTheme = ReadingTheme.NORMAL,
    val isOpeningDocument: Boolean = false
)

class HomeViewModel(
    private val repository: DocumentRepository
) : ViewModel() {

    private val controlsState = MutableStateFlow(
        LocalControlsState(
            defaultReadingTheme = repository.getDefaultReadingTheme()
        )
    )

    val uiState: StateFlow<HomeUiState> = combine(
        repository.recentDocuments,
        controlsState
    ) { allDocs, controls ->
        val trimmedQuery = controls.searchQuery.trim()
        val matchingDocs = allDocs.filter { doc ->
            val matchesFormat = when (controls.formatFilter) {
                FormatFilter.ALL -> true
                FormatFilter.PDF -> doc.docType == DocumentType.PDF
                FormatFilter.MARKDOWN -> doc.docType == DocumentType.MARKDOWN
            }
            val matchesQuery = if (trimmedQuery.isEmpty()) {
                true
            } else {
                doc.displayName.contains(trimmedQuery, ignoreCase = true)
            }
            matchesFormat && matchesQuery
        }

        val pinned = matchingDocs
            .filter { it.isPinned }
            .sortedByDescending { it.lastOpenedEpochMs }

        val chronologicalRecent = matchingDocs
            .sortedByDescending { it.lastOpenedEpochMs }

        HomeUiState(
            isLoading = false,
            isOpeningDocument = controls.isOpeningDocument,
            totalDocumentCount = allDocs.size,
            pinnedDocuments = pinned,
            recentDocuments = chronologicalRecent,
            searchQuery = controls.searchQuery,
            formatFilter = controls.formatFilter,
            viewMode = controls.viewMode,
            defaultReadingTheme = controls.defaultReadingTheme
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState(
            isLoading = true,
            defaultReadingTheme = repository.getDefaultReadingTheme()
        )
    )

    fun onSearchQueryChange(query: String) {
        controlsState.update { it.copy(searchQuery = query) }
    }

    fun onFormatFilterChange(filter: FormatFilter) {
        controlsState.update { it.copy(formatFilter = filter) }
    }

    fun clearFilters() {
        controlsState.update {
            it.copy(
                searchQuery = "",
                formatFilter = FormatFilter.ALL
            )
        }
    }

    fun onSetViewMode(mode: LibraryViewMode) {
        controlsState.update { it.copy(viewMode = mode) }
    }

    fun onTogglePin(uriString: String) {
        viewModelScope.launch {
            runCatching { repository.togglePin(uriString) }
        }
    }

    fun onRemoveDocument(uriString: String) {
        viewModelScope.launch {
            runCatching { repository.removeDocument(uriString) }
        }
    }

    fun onSetDefaultReadingTheme(theme: ReadingTheme) {
        repository.setDefaultReadingTheme(theme)
        controlsState.update { it.copy(defaultReadingTheme = theme) }
    }

    fun refreshDefaultReadingTheme() {
        controlsState.update { it.copy(defaultReadingTheme = repository.getDefaultReadingTheme()) }
    }

    fun onExistingDocumentOpened(uri: Uri) {
        viewModelScope.launch {
            runCatching { repository.openAndRecordDocument(uri) }
        }
    }

    fun onDocumentPicked(
        context: Context,
        uri: Uri,
        onReadyToNavigate: (Uri) -> Unit,
        onUnsupportedFile: () -> Unit,
        onOpenError: () -> Unit
    ) {
        viewModelScope.launch {
            controlsState.update { it.copy(isOpeningDocument = true) }
            try {
                val appCtx = context.applicationContext
                val supported = withContext(Dispatchers.IO) {
                    isSupportedDocumentUri(appCtx, uri)
                }
                if (!supported) {
                    onUnsupportedFile()
                    return@launch
                }

                val recorded = runCatching {
                    repository.openAndRecordDocument(uri)
                }
                if (recorded.isSuccess) {
                    onReadyToNavigate(uri)
                } else {
                    onOpenError()
                }
            } finally {
                controlsState.update { it.copy(isOpeningDocument = false) }
            }
        }
    }

    private fun isSupportedDocumentUri(context: Context, uri: Uri): Boolean {
        val resolver = context.contentResolver
        val mimeType = runCatching {
            resolver.getType(uri)?.lowercase(Locale.ROOT)?.trim()
        }.getOrNull().orEmpty()

        val displayName = queryDisplayName(context, uri)
            .ifBlank {
                Uri.decode(uri.lastPathSegment ?: uri.path ?: "")
                    .substringAfterLast('/')
            }
            .lowercase(Locale.ROOT)
            .trim()

        val hasSupportedExtension =
            displayName.endsWith(".pdf") ||
                displayName.endsWith(".md") ||
                displayName.endsWith(".markdown")

        if (hasSupportedExtension) return true

        val hasExplicitSupportedMime =
            mimeType == "application/pdf" ||
                mimeType == "text/markdown" ||
                mimeType == "text/x-markdown"

        if (hasExplicitSupportedMime) return true

        // Fallback when a document provider hides file extension and reports generic binary/null MIME:
        // inspect magic header bytes for %PDF-
        val hasAnotherExplicitExtension = displayName.contains('.') &&
            displayName.substringAfterLast('.').length in 1..6
        if (!hasAnotherExplicitExtension && (mimeType.isEmpty() || mimeType == "application/octet-stream")) {
            val isPdfMagic = runCatching {
                resolver.openInputStream(uri)?.use { stream ->
                    val header = ByteArray(5)
                    val read = stream.read(header)
                    read == 5 &&
                        header[0] == '%'.code.toByte() &&
                        header[1] == 'P'.code.toByte() &&
                        header[2] == 'D'.code.toByte() &&
                        header[3] == 'F'.code.toByte() &&
                        header[4] == '-'.code.toByte()
                } ?: false
            }.getOrDefault(false)
            if (isPdfMagic) return true
        }

        return false
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        var name = ""
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !cursor.isNull(idx)) {
                        name = cursor.getString(idx).orEmpty().trim()
                    }
                }
            }
        }
        return name
    }

    companion object {
        fun provideFactory(repository: DocumentRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(repository) as T
                }
            }
    }
}
