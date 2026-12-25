package com.simpleopen.reader.domain.model

enum class DocumentType { PDF, MARKDOWN }
enum class ReadingTheme { NORMAL, DARK, SEPIA }
enum class ScrollMode { VERTICAL_CONTINUOUS, HORIZONTAL_PAGER }
enum class FitMode { FIT_WIDTH, FIT_PAGE, CUSTOM }

data class RecentDocument(
    val uriString: String,
    val displayName: String,
    val docType: DocumentType,
    val pageCount: Int,
    val lastPage: Int,
    val progressPercent: Int,
    val zoomScale: Float,
    val fitMode: FitMode,
    val scrollMode: ScrollMode,
    val readingTheme: ReadingTheme,
    val isReflowMode: Boolean,
    val reflowFontScale: Float,
    val horizontalLock: Boolean,
    val isPinned: Boolean,
    val thumbnailPath: String?,
    val fileSizeBytes: Long,
    val lastOpenedEpochMs: Long
)

data class SearchMatch(
    val index: Int,
    val pageIndex: Int,
    val snippet: String,
    val matchStartInPage: Int,
    val matchLength: Int
)

sealed class PdfOpenResult {
    data class Success(val pageCount: Int, val title: String? = null) : PdfOpenResult()
    data object PasswordRequired : PdfOpenResult()
    data class Error(val message: String) : PdfOpenResult()
}
