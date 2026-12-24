package com.simpleopen.reader.ui.reader

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.simpleopen.reader.data.AnnotationRepository
import com.simpleopen.reader.data.DocumentRepository
import com.simpleopen.reader.engine.MarkdownChapterExtractor
import com.simpleopen.reader.engine.MarkdownEngine
import com.simpleopen.reader.engine.PdfAnnotationEngine
import com.simpleopen.reader.engine.PdfDocumentEngine
import com.simpleopen.reader.model.AnnotationColor
import com.simpleopen.reader.model.DocumentChapter
import com.simpleopen.reader.model.DocumentComment
import com.simpleopen.reader.model.DocumentFlag
import com.simpleopen.reader.model.DocumentHighlight
import com.simpleopen.reader.model.DocumentType
import com.simpleopen.reader.model.FitMode
import com.simpleopen.reader.model.HighlightKind
import com.simpleopen.reader.model.NormalizedPoint
import com.simpleopen.reader.model.NormalizedRect
import com.simpleopen.reader.model.PdfOpenResult
import com.simpleopen.reader.model.PdfWordBox
import com.simpleopen.reader.model.ReadingTheme
import com.simpleopen.reader.model.SearchMatch
import com.simpleopen.reader.model.ScrollMode
import java.util.Collections
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ReaderActiveSheet {
    NONE,
    THEME_AND_FLOW,
    ZOOM_AND_LOCK,
    TYPOGRAPHY,
    MATCH_LIST
}

enum class AnnotationToolMode {
    NONE,
    WORD_HIGHLIGHT,
    FREEHAND_MARKER
}

enum class DocumentDrawerTab {
    CHAPTERS,
    HIGHLIGHTS,
    FLAGS,
    COMMENTS
}

enum class ReaderNotice {
    MARKDOWN_SAVED,
    MARKDOWN_SAVE_FAILED,
    ANNOTATED_PDF_EXPORTED,
    ANNOTATED_PDF_EXPORT_FAILED
}

@Immutable
data class ScrollJumpCommand(
    val targetIndex: Int,
    val animate: Boolean = false,
    val token: Long = System.nanoTime()
)

@Immutable
data class ReaderUiState(
    val uriString: String,
    val displayName: String = "",
    val docType: DocumentType = DocumentType.PDF,
    val isLoading: Boolean = true,
    val isReady: Boolean = false,
    val errorMessage: String? = null,
    val isPasswordRequired: Boolean = false,
    val isPasswordError: Boolean = false,
    val isPasswordSubmitting: Boolean = false,
    val pageCount: Int = 0,
    val currentPage: Int = 0,
    val zoomScale: Float = 1.0f,
    val fitMode: FitMode = FitMode.FIT_WIDTH,
    val scrollMode: ScrollMode = ScrollMode.VERTICAL_CONTINUOUS,
    val readingTheme: ReadingTheme = ReadingTheme.NORMAL,
    val isReflowMode: Boolean = false,
    val reflowFontScale: Float = 1.0f,
    val horizontalLock: Boolean = false,
    val lockedPanXRatio: Float = 0.0f,
    val stretchZoomToScreen: Boolean = false,
    val isChromeVisible: Boolean = true,
    val activeSheet: ReaderActiveSheet = ReaderActiveSheet.NONE,
    val isGoToPageDialogOpen: Boolean = false,
    val isSearchVisible: Boolean = false,
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchMatches: List<SearchMatch> = emptyList(),
    val currentMatchIndex: Int = -1,
    val mdRawContent: String = "",
    val mdBlocks: List<MarkdownEngine.MdBlock> = emptyList(),
    val isEditingMarkdown: Boolean = false,
    val isSavingMarkdown: Boolean = false,
    val notice: ReaderNotice? = null,
    // Milestone 2: Annotations, Chapters, Drawer & Export
    val highlights: List<DocumentHighlight> = emptyList(),
    val flags: List<DocumentFlag> = emptyList(),
    val comments: List<DocumentComment> = emptyList(),
    val chapters: List<DocumentChapter> = emptyList(),
    val annotationToolMode: AnnotationToolMode = AnnotationToolMode.NONE,
    val activeHighlightColor: AnnotationColor = AnnotationColor.GOLD,
    val isDrawerOpen: Boolean = false,
    val activeDrawerTab: DocumentDrawerTab = DocumentDrawerTab.CHAPTERS,
    val selectedHighlightForEdit: DocumentHighlight? = null,
    val isAddFlagDialogOpen: Boolean = false,
    val isAddCommentDialogOpen: Boolean = false,
    val editingFlag: DocumentFlag? = null,
    val editingComment: DocumentComment? = null,
    val pendingFlagPageIndex: Int? = null,
    val pendingFlagExcerpt: String = "",
    val pendingCommentPageIndex: Int? = null,
    val pendingCommentExcerpt: String = "",
    val isExportingAnnotatedPdf: Boolean = false,
    val showScannedHighlightHint: Boolean = false
) {
    val activeSearchMatch: SearchMatch?
        get() = if (currentMatchIndex in searchMatches.indices) {
            searchMatches[currentMatchIndex]
        } else {
            null
        }
}

class ReaderViewModel(
    private val appContext: Context,
    private val uriString: String,
    private val repository: DocumentRepository
) : ViewModel() {

    private val pdfEngine = PdfDocumentEngine(appContext)
    private val pdfAnnotationEngine = PdfAnnotationEngine(appContext)
    private val annotationRepository = AnnotationRepository.getInstance(appContext)
    private val extractedPageTextCache = Collections.synchronizedMap(HashMap<Int, String>())
    private val wordBoxesCache = android.util.LruCache<Int, List<PdfWordBox>>(24)

    private var currentPassword: String? = null

    private val _uiState = MutableStateFlow(
        ReaderUiState(
            uriString = uriString,
            readingTheme = repository.getDefaultReadingTheme()
        )
    )
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val _scrollCommands = MutableSharedFlow<ScrollJumpCommand>(
        replay = 1,
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val scrollCommands: SharedFlow<ScrollJumpCommand> = _scrollCommands.asSharedFlow()

    private var persistJob: Job? = null
    private var searchJob: Job? = null
    private var noticeJob: Job? = null
    private var chaptersJob: Job? = null

    init {
        observeAnnotations()
        loadDocument(password = null)
    }

    private fun observeAnnotations() {
        viewModelScope.launch {
            annotationRepository.observeHighlights(uriString).collect { list ->
                _uiState.update { state ->
                    val refreshedSelected = state.selectedHighlightForEdit?.let { sel ->
                        list.firstOrNull { it.id == sel.id }
                    }
                    state.copy(
                        highlights = list,
                        selectedHighlightForEdit = refreshedSelected
                    )
                }
            }
        }
        viewModelScope.launch {
            annotationRepository.observeFlags(uriString).collect { list ->
                _uiState.update { it.copy(flags = list) }
            }
        }
        viewModelScope.launch {
            annotationRepository.observeComments(uriString).collect { list ->
                _uiState.update { it.copy(comments = list) }
            }
        }
    }

    fun retryOpen() {
        loadDocument(password = null)
    }

    fun submitPassword(password: String) {
        if (password.isEmpty() || _uiState.value.isPasswordSubmitting) return
        _uiState.update {
            it.copy(
                isPasswordSubmitting = true,
                isPasswordError = false
            )
        }
        loadDocument(password = password)
    }

    private fun loadDocument(password: String?) {
        viewModelScope.launch {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            if (uri == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isReady = false,
                        isPasswordSubmitting = false,
                        errorMessage = "Invalid document URI"
                    )
                }
                return@launch
            }

            if (password == null) {
                _uiState.update {
                    it.copy(
                        isLoading = true,
                        errorMessage = null
                    )
                }
            }

            // Restore saved metadata & preferences (or record if launched directly via external intent)
            val savedDoc = runCatching {
                repository.getDocument(uriString) ?: repository.openAndRecordDocument(uri)
            }.getOrNull()

            val fallbackName = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
                ?: "Document"

            val docType = savedDoc?.docType ?: detectFallbackDocType(uri, fallbackName)
            val displayName = savedDoc?.displayName ?: fallbackName
            val restoredPage = (savedDoc?.lastPage ?: 0).coerceAtLeast(0)
            val restoredZoom = (savedDoc?.zoomScale ?: 1.0f).coerceIn(0.5f, 4.0f)
            val restoredFit = savedDoc?.fitMode ?: FitMode.FIT_WIDTH
            val restoredScroll = savedDoc?.scrollMode ?: ScrollMode.VERTICAL_CONTINUOUS
            val restoredTheme = savedDoc?.readingTheme ?: repository.getDefaultReadingTheme()
            val restoredReflow = savedDoc?.isReflowMode ?: false
            val restoredFontScale = (savedDoc?.reflowFontScale ?: 1.0f).coerceIn(0.75f, 2.0f)
            val restoredHLock = savedDoc?.horizontalLock ?: false

            _uiState.update { state ->
                state.copy(
                    displayName = displayName,
                    docType = docType,
                    zoomScale = if (password == null) restoredZoom else state.zoomScale,
                    fitMode = if (password == null) restoredFit else state.fitMode,
                    scrollMode = if (password == null) restoredScroll else state.scrollMode,
                    readingTheme = if (password == null) restoredTheme else state.readingTheme,
                    isReflowMode = if (password == null) restoredReflow else state.isReflowMode,
                    reflowFontScale = if (password == null) restoredFontScale else state.reflowFontScale,
                    horizontalLock = if (password == null) restoredHLock else state.horizontalLock
                )
            }

            when (docType) {
                DocumentType.PDF -> openPdfInternal(uri, password, restoredPage)
                DocumentType.MARKDOWN -> openMarkdownInternal(uri, restoredPage)
            }
        }
    }

    private suspend fun openPdfInternal(uri: Uri, password: String?, restoredPage: Int) {
        extractedPageTextCache.clear()
        synchronized(wordBoxesCache) { wordBoxesCache.evictAll() }
        pdfAnnotationEngine.clearCache()
        when (val result = pdfEngine.open(uri, password)) {
            is PdfOpenResult.PasswordRequired -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isReady = false,
                        isPasswordRequired = true,
                        isPasswordError = password != null,
                        isPasswordSubmitting = false,
                        errorMessage = null
                    )
                }
            }

            is PdfOpenResult.Error -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isReady = false,
                        isPasswordRequired = false,
                        isPasswordError = false,
                        isPasswordSubmitting = false,
                        errorMessage = result.message
                    )
                }
            }

            is PdfOpenResult.Success -> {
                currentPassword = password
                val count = result.pageCount.coerceAtLeast(1)
                val targetPage = restoredPage.coerceIn(0, count - 1)
                _uiState.update { state ->
                    state.copy(
                        displayName = state.displayName.ifBlank { result.title ?: "PDF" },
                        isLoading = false,
                        isReady = true,
                        isPasswordRequired = false,
                        isPasswordError = false,
                        isPasswordSubmitting = false,
                        errorMessage = null,
                        pageCount = count,
                        currentPage = targetPage
                    )
                }
                _scrollCommands.tryEmit(ScrollJumpCommand(targetIndex = targetPage, animate = false))
                scheduleReadingStateSave(immediate = true)

                // Extract PDF outline chapters asynchronously so initial render is instant
                chaptersJob?.cancel()
                chaptersJob = viewModelScope.launch {
                    val extracted = runCatching {
                        pdfAnnotationEngine.extractChapters(uri, password)
                    }.getOrDefault(emptyList())
                    _uiState.update { it.copy(chapters = extracted) }
                }
            }
        }
    }

    private suspend fun openMarkdownInternal(uri: Uri, restoredPage: Int) {
        val result = MarkdownEngine.loadMarkdown(appContext, uri)
        result.fold(
            onSuccess = { raw ->
                val (blocks, chapters) = withContext(Dispatchers.Default) {
                    val parsed = MarkdownEngine.parseBlocks(raw)
                    parsed to MarkdownChapterExtractor.extractChapters(parsed)
                }
                val count = blocks.size.coerceAtLeast(1)
                val targetIndex = restoredPage.coerceIn(0, count - 1)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isReady = true,
                        isPasswordRequired = false,
                        errorMessage = null,
                        mdRawContent = raw,
                        mdBlocks = blocks,
                        chapters = chapters,
                        pageCount = count,
                        currentPage = targetIndex
                    )
                }
                _scrollCommands.tryEmit(ScrollJumpCommand(targetIndex = targetIndex, animate = false))
                scheduleReadingStateSave(immediate = true)
            },
            onFailure = { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isReady = false,
                        errorMessage = err.localizedMessage ?: "Unable to read Markdown document"
                    )
                }
            }
        )
    }

    // --- PDF Rendering & Reflow Extraction ---

    fun getPageAspectRatio(pageIndex: Int): Float {
        return pdfEngine.getPageAspectRatio(pageIndex).takeIf { it > 0.05f } ?: 0.707f
    }

    suspend fun renderPdfPage(
        pageIndex: Int,
        targetWidthPx: Int,
        highQuality: Boolean = true
    ): Bitmap? {
        if (!_uiState.value.isReady) return null
        return pdfEngine.renderPage(
            pageIndex = pageIndex,
            targetWidthPx = targetWidthPx.coerceAtLeast(120),
            highQuality = highQuality
        )
    }

    suspend fun getExtractedPageText(pageIndex: Int): String {
        extractedPageTextCache[pageIndex]?.let { return it }
        val extracted = pdfEngine.extractPageText(pageIndex)
        extractedPageTextCache[pageIndex] = extracted
        return extracted
    }

    // --- Chrome & Sheets ---

    fun toggleChrome() {
        _uiState.update { state ->
            if (state.activeSheet != ReaderActiveSheet.NONE) {
                state.copy(activeSheet = ReaderActiveSheet.NONE)
            } else {
                state.copy(isChromeVisible = !state.isChromeVisible)
            }
        }
    }

    fun setActiveSheet(sheet: ReaderActiveSheet) {
        _uiState.update { state ->
            val next = if (state.activeSheet == sheet) ReaderActiveSheet.NONE else sheet
            state.copy(activeSheet = next, isChromeVisible = true)
        }
    }

    fun dismissSheet() {
        _uiState.update { it.copy(activeSheet = ReaderActiveSheet.NONE) }
    }

    // --- Page Tracking & Go-to-Page ---

    fun onViewportPageChanged(pageIndex: Int) {
        val state = _uiState.value
        if (!state.isReady || state.pageCount <= 0) return
        val clamped = pageIndex.coerceIn(0, state.pageCount - 1)
        if (clamped != state.currentPage) {
            _uiState.update { it.copy(currentPage = clamped) }
            scheduleReadingStateSave(immediate = false)
        }
    }

    fun jumpToPage(pageIndex: Int, animate: Boolean = false) {
        val state = _uiState.value
        if (!state.isReady || state.pageCount <= 0) return
        val clamped = pageIndex.coerceIn(0, state.pageCount - 1)
        _uiState.update {
            it.copy(
                currentPage = clamped,
                isGoToPageDialogOpen = false
            )
        }
        _scrollCommands.tryEmit(ScrollJumpCommand(targetIndex = clamped, animate = animate))
        scheduleReadingStateSave(immediate = false)
    }

    fun setGoToPageDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isGoToPageDialogOpen = open) }
    }

    // --- Reading Themes & Scroll Modes ---

    fun setReadingTheme(theme: ReadingTheme) {
        if (_uiState.value.readingTheme == theme) return
        _uiState.update { it.copy(readingTheme = theme) }
        scheduleReadingStateSave(immediate = true)
    }

    fun setScrollMode(mode: ScrollMode) {
        val current = _uiState.value
        if (current.scrollMode == mode) return
        val anchorPage = current.currentPage
        _uiState.update { it.copy(scrollMode = mode) }
        _scrollCommands.tryEmit(ScrollJumpCommand(targetIndex = anchorPage, animate = false))
        scheduleReadingStateSave(immediate = true)
    }

    // --- Zoom, Fit & Horizontal Drift Lock ---

    fun setFitWidth() {
        _uiState.update {
            it.copy(
                fitMode = FitMode.FIT_WIDTH,
                zoomScale = 1.0f,
                lockedPanXRatio = 0f
            )
        }
        scheduleReadingStateSave(immediate = true)
    }

    fun setFitPage() {
        _uiState.update {
            it.copy(
                fitMode = FitMode.FIT_PAGE,
                zoomScale = 1.0f,
                lockedPanXRatio = 0f
            )
        }
        scheduleReadingStateSave(immediate = true)
    }

    fun setStretchZoomToScreen(enabled: Boolean) {
        _uiState.update {
            it.copy(
                stretchZoomToScreen = enabled,
                lockedPanXRatio = if (enabled) 0f else it.lockedPanXRatio
            )
        }
    }

    fun stepZoom(deltaPercentPoints: Int) {
        val currentPercent = (_uiState.value.zoomScale * 100f).roundToInt()
        val nextPercent = (currentPercent + deltaPercentPoints).coerceIn(50, 400)
        val nextScale = nextPercent / 100f
        _uiState.update {
            it.copy(
                zoomScale = nextScale,
                fitMode = FitMode.CUSTOM
            )
        }
        scheduleReadingStateSave(immediate = false)
    }

    fun setCustomZoomPercent(percent: Int) {
        val clampedScale = (percent.coerceIn(50, 400)) / 100f
        _uiState.update {
            it.copy(
                zoomScale = clampedScale,
                fitMode = FitMode.CUSTOM
            )
        }
        scheduleReadingStateSave(immediate = false)
    }

    fun onGestureZoomChanged(newScale: Float) {
        val clamped = newScale.coerceIn(1.0f, 4.0f)
        val current = _uiState.value
        if (abs(current.zoomScale - clamped) < 0.004f) return
        val nextFitMode = if (abs(clamped - 1.0f) <= 0.02f && current.fitMode != FitMode.CUSTOM) {
            current.fitMode
        } else {
            FitMode.CUSTOM
        }
        _uiState.update {
            it.copy(
                zoomScale = clamped,
                fitMode = nextFitMode
            )
        }
        scheduleReadingStateSave(immediate = false)
    }

    fun toggleDoubleTapZoom() {
        val current = _uiState.value
        val targetScale = if (abs(current.zoomScale - 1.0f) > 0.08f) 1.0f else 2.0f
        val targetFit = if (targetScale == 1.0f && current.fitMode == FitMode.FIT_PAGE) {
            FitMode.FIT_PAGE
        } else if (targetScale == 1.0f) {
            FitMode.FIT_WIDTH
        } else {
            FitMode.CUSTOM
        }
        _uiState.update {
            it.copy(
                zoomScale = targetScale,
                fitMode = targetFit
            )
        }
        scheduleReadingStateSave(immediate = true)
    }

    fun setHorizontalLock(enabled: Boolean, currentPanXRatio: Float? = null) {
        _uiState.update { state ->
            state.copy(
                horizontalLock = enabled,
                lockedPanXRatio = (currentPanXRatio ?: state.lockedPanXRatio).coerceIn(-1f, 1f)
            )
        }
        scheduleReadingStateSave(immediate = true)
    }

    fun updateLockedPanXRatio(ratio: Float) {
        _uiState.update {
            it.copy(lockedPanXRatio = ratio.coerceIn(-1f, 1f))
        }
    }

    fun nudgeLockedPanX(delta: Float) {
        _uiState.update {
            it.copy(lockedPanXRatio = (it.lockedPanXRatio + delta).coerceIn(-1f, 1f))
        }
    }

    // --- Make Text Bigger (A- / A+ & PDF Reflow Reader Mode) ---

    fun setReflowMode(enabled: Boolean) {
        val current = _uiState.value
        if (current.docType != DocumentType.PDF || current.isReflowMode == enabled) return
        val anchorPage = current.currentPage
        _uiState.update { it.copy(isReflowMode = enabled) }
        _scrollCommands.tryEmit(ScrollJumpCommand(targetIndex = anchorPage, animate = false))
        scheduleReadingStateSave(immediate = true)
    }

    fun increaseTextSize() {
        val current = _uiState.value
        val enteringPdfReflow = current.docType == DocumentType.PDF && !current.isReflowMode
        val currentPercent = (current.reflowFontScale * 100f).roundToInt()
        val nextPercent = if (enteringPdfReflow && currentPercent == 100) {
            115
        } else {
            (currentPercent + 15).coerceIn(75, 200)
        }
        _uiState.update {
            it.copy(
                isReflowMode = if (it.docType == DocumentType.PDF) true else it.isReflowMode,
                reflowFontScale = nextPercent / 100f
            )
        }
        if (enteringPdfReflow) {
            _scrollCommands.tryEmit(
                ScrollJumpCommand(targetIndex = current.currentPage, animate = false)
            )
        }
        scheduleReadingStateSave(immediate = false)
    }

    fun decreaseTextSize() {
        val current = _uiState.value
        val enteringPdfReflow = current.docType == DocumentType.PDF && !current.isReflowMode
        val currentPercent = (current.reflowFontScale * 100f).roundToInt()
        val nextPercent = (currentPercent - 15).coerceIn(75, 200)
        _uiState.update {
            it.copy(
                isReflowMode = if (it.docType == DocumentType.PDF) true else it.isReflowMode,
                reflowFontScale = nextPercent / 100f
            )
        }
        if (enteringPdfReflow) {
            _scrollCommands.tryEmit(
                ScrollJumpCommand(targetIndex = current.currentPage, animate = false)
            )
        }
        scheduleReadingStateSave(immediate = false)
    }

    fun setReflowFontScale(scale: Float) {
        val clamped = ((scale * 100f).roundToInt().coerceIn(75, 200)) / 100f
        _uiState.update { it.copy(reflowFontScale = clamped) }
        scheduleReadingStateSave(immediate = false)
    }

    // --- Full-Document Word Search ---

    fun openSearch() {
        _uiState.update {
            it.copy(
                isSearchVisible = true,
                isChromeVisible = true,
                activeSheet = ReaderActiveSheet.NONE
            )
        }
    }

    fun closeSearch() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                isSearchVisible = false,
                searchQuery = "",
                isSearching = false,
                searchMatches = emptyList(),
                currentMatchIndex = -1,
                activeSheet = if (it.activeSheet == ReaderActiveSheet.MATCH_LIST) {
                    ReaderActiveSheet.NONE
                } else {
                    it.activeSheet
                }
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()

        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(
                    isSearching = false,
                    searchMatches = emptyList(),
                    currentMatchIndex = -1
                )
            }
            return
        }

        _uiState.update { it.copy(isSearching = true) }
        searchJob = viewModelScope.launch {
            delay(220)
            val snapshot = _uiState.value
            val matches = when (snapshot.docType) {
                DocumentType.PDF -> pdfEngine.search(trimmed)
                DocumentType.MARKDOWN -> withContext(Dispatchers.Default) {
                    MarkdownEngine.search(snapshot.mdRawContent, trimmed)
                }
            }

            // Pick the first match at or after the user's current page so search feels immediate
            val initialIdx = if (matches.isEmpty()) {
                -1
            } else {
                val atOrAfter = matches.indexOfFirst { it.pageIndex >= snapshot.currentPage }
                if (atOrAfter >= 0) atOrAfter else 0
            }

            _uiState.update {
                it.copy(
                    isSearching = false,
                    searchMatches = matches,
                    currentMatchIndex = initialIdx
                )
            }

            if (initialIdx >= 0) {
                val matchPage = matches[initialIdx].pageIndex
                jumpToPage(matchPage, animate = true)
            }
        }
    }

    fun nextSearchMatch() {
        val matches = _uiState.value.searchMatches
        if (matches.isEmpty()) return
        val nextIndex = (_uiState.value.currentMatchIndex + 1).mod(matches.size)
        selectSearchMatch(nextIndex)
    }

    fun previousSearchMatch() {
        val matches = _uiState.value.searchMatches
        if (matches.isEmpty()) return
        val prevIndex = (_uiState.value.currentMatchIndex - 1).mod(matches.size)
        selectSearchMatch(prevIndex)
    }

    fun selectSearchMatch(index: Int) {
        val matches = _uiState.value.searchMatches
        if (index !in matches.indices) return
        val match = matches[index]
        _uiState.update {
            it.copy(
                currentMatchIndex = index,
                activeSheet = if (it.activeSheet == ReaderActiveSheet.MATCH_LIST) {
                    ReaderActiveSheet.NONE
                } else {
                    it.activeSheet
                }
            )
        }
        jumpToPage(match.pageIndex, animate = true)
    }

    // --- Markdown Quick Edit ---

    fun setEditingMarkdown(editing: Boolean) {
        if (_uiState.value.docType != DocumentType.MARKDOWN) return
        _uiState.update {
            it.copy(
                isEditingMarkdown = editing,
                activeSheet = ReaderActiveSheet.NONE
            )
        }
    }

    fun saveMarkdownEdits(updatedContent: String) {
        val state = _uiState.value
        if (state.docType != DocumentType.MARKDOWN || state.isSavingMarkdown) return

        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return
        _uiState.update { it.copy(isSavingMarkdown = true) }

        viewModelScope.launch {
            val saveResult = MarkdownEngine.saveMarkdown(appContext, uri, updatedContent)
            saveResult.fold(
                onSuccess = {
                    val (blocks, chapters) = withContext(Dispatchers.Default) {
                        val parsed = MarkdownEngine.parseBlocks(updatedContent)
                        parsed to MarkdownChapterExtractor.extractChapters(parsed)
                    }
                    val count = blocks.size.coerceAtLeast(1)
                    val clampedPage = _uiState.value.currentPage.coerceIn(0, count - 1)
                    val activeQuery = _uiState.value.searchQuery.trim()
                    val refreshedMatches = if (activeQuery.isNotEmpty()) {
                        withContext(Dispatchers.Default) {
                            MarkdownEngine.search(updatedContent, activeQuery)
                        }
                    } else {
                        emptyList()
                    }
                    _uiState.update {
                        it.copy(
                            isSavingMarkdown = false,
                            isEditingMarkdown = false,
                            mdRawContent = updatedContent,
                            mdBlocks = blocks,
                            chapters = chapters,
                            pageCount = count,
                            currentPage = clampedPage,
                            searchMatches = refreshedMatches,
                            currentMatchIndex = if (refreshedMatches.isEmpty()) -1 else 0
                        )
                    }
                    postNotice(ReaderNotice.MARKDOWN_SAVED)
                    scheduleReadingStateSave(immediate = true)
                },
                onFailure = {
                    _uiState.update { it.copy(isSavingMarkdown = false) }
                    postNotice(ReaderNotice.MARKDOWN_SAVE_FAILED)
                }
            )
        }
    }

    // --- Milestone 2: Smart Highlighting, Flags, Comments, Drawer & Export ---

    suspend fun getPageWordBoxes(pageIndex: Int): List<PdfWordBox> {
        if (!_uiState.value.isReady || _uiState.value.docType != DocumentType.PDF) {
            return emptyList()
        }
        synchronized(wordBoxesCache) {
            wordBoxesCache.get(pageIndex)?.let { return it }
        }
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return emptyList()
        val boxes = runCatching {
            pdfAnnotationEngine.extractPageWordBoxes(uri, pageIndex, currentPassword)
        }.getOrDefault(emptyList())
        synchronized(wordBoxesCache) {
            wordBoxesCache.put(pageIndex, boxes)
        }
        return boxes
    }

    fun toggleAnnotationTool() {
        _uiState.update { state ->
            if (state.annotationToolMode == AnnotationToolMode.NONE) {
                state.copy(
                    annotationToolMode = AnnotationToolMode.WORD_HIGHLIGHT,
                    isChromeVisible = true,
                    activeSheet = ReaderActiveSheet.NONE,
                    showScannedHighlightHint = false
                )
            } else {
                state.copy(
                    annotationToolMode = AnnotationToolMode.NONE,
                    showScannedHighlightHint = false
                )
            }
        }
    }

    fun setAnnotationToolMode(mode: AnnotationToolMode) {
        _uiState.update { state ->
            state.copy(
                annotationToolMode = mode,
                activeSheet = ReaderActiveSheet.NONE,
                showScannedHighlightHint = if (mode != AnnotationToolMode.WORD_HIGHLIGHT) {
                    false
                } else {
                    state.showScannedHighlightHint
                }
            )
        }
    }

    fun setActiveHighlightColor(color: AnnotationColor) {
        _uiState.update { it.copy(activeHighlightColor = color) }
    }

    fun showScannedPageHighlightHint() {
        _uiState.update { it.copy(showScannedHighlightHint = true) }
    }

    fun dismissScannedPageHighlightHint() {
        _uiState.update { it.copy(showScannedHighlightHint = false) }
    }

    fun openDrawer(tab: DocumentDrawerTab? = null) {
        _uiState.update { state ->
            state.copy(
                isDrawerOpen = true,
                activeDrawerTab = tab ?: state.activeDrawerTab,
                activeSheet = ReaderActiveSheet.NONE
            )
        }
    }

    fun closeDrawer() {
        _uiState.update { it.copy(isDrawerOpen = false) }
    }

    fun setDrawerTab(tab: DocumentDrawerTab) {
        _uiState.update { it.copy(activeDrawerTab = tab) }
    }

    fun addPdfWordHighlight(
        pageIndex: Int,
        quotedText: String,
        rects: List<NormalizedRect>,
        color: AnnotationColor = _uiState.value.activeHighlightColor
    ) {
        if (rects.isEmpty()) return
        val highlight = DocumentHighlight(
            documentUri = uriString,
            pageIndex = pageIndex,
            kind = HighlightKind.PDF_WORD_BOXES,
            color = color,
            quotedText = quotedText.trim(),
            rects = rects
        )
        viewModelScope.launch {
            runCatching { annotationRepository.addHighlight(highlight) }
        }
    }

    fun addPdfFreehandHighlight(
        pageIndex: Int,
        path: List<NormalizedPoint>,
        strokeWidthRatio: Float = 0.024f,
        color: AnnotationColor = _uiState.value.activeHighlightColor
    ) {
        if (path.size < 2) return
        val highlight = DocumentHighlight(
            documentUri = uriString,
            pageIndex = pageIndex,
            kind = HighlightKind.PDF_FREEHAND,
            color = color,
            quotedText = "",
            freehandPath = path,
            strokeWidthRatio = strokeWidthRatio
        )
        viewModelScope.launch {
            runCatching { annotationRepository.addHighlight(highlight) }
        }
    }

    fun addTextRangeHighlight(
        pageIndex: Int,
        quotedText: String,
        startCharOffset: Int,
        endCharOffset: Int,
        color: AnnotationColor = _uiState.value.activeHighlightColor
    ) {
        val trimmed = quotedText.trim()
        if (trimmed.isEmpty()) return
        val highlight = DocumentHighlight(
            documentUri = uriString,
            pageIndex = pageIndex,
            kind = HighlightKind.TEXT_RANGE,
            color = color,
            quotedText = trimmed,
            startCharOffset = startCharOffset,
            endCharOffset = endCharOffset
        )
        viewModelScope.launch {
            runCatching { annotationRepository.addHighlight(highlight) }
        }
    }

    fun selectHighlightForEdit(highlight: DocumentHighlight?) {
        _uiState.update { it.copy(selectedHighlightForEdit = highlight) }
    }

    fun updateHighlightColor(id: Long, color: AnnotationColor) {
        viewModelScope.launch {
            runCatching { annotationRepository.updateHighlightColor(id, color) }
        }
    }

    fun updateHighlightComment(id: Long, comment: String?) {
        val cleaned = comment?.trim()?.takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            runCatching { annotationRepository.updateHighlightComment(id, cleaned) }
        }
    }

    fun deleteHighlight(id: Long) {
        _uiState.update { state ->
            if (state.selectedHighlightForEdit?.id == id) {
                state.copy(selectedHighlightForEdit = null)
            } else {
                state
            }
        }
        viewModelScope.launch {
            runCatching { annotationRepository.deleteHighlight(id) }
        }
    }

    fun openAddFlagDialog(
        pageIndex: Int = _uiState.value.currentPage,
        excerpt: String = ""
    ) {
        _uiState.update {
            it.copy(
                isAddFlagDialogOpen = true,
                editingFlag = null,
                pendingFlagPageIndex = pageIndex,
                pendingFlagExcerpt = excerpt.trim()
            )
        }
    }

    fun openEditFlagDialog(flag: DocumentFlag) {
        _uiState.update {
            it.copy(
                isAddFlagDialogOpen = true,
                editingFlag = flag,
                pendingFlagPageIndex = flag.pageIndex,
                pendingFlagExcerpt = flag.excerpt
            )
        }
    }

    fun dismissFlagDialog() {
        _uiState.update {
            it.copy(
                isAddFlagDialogOpen = false,
                editingFlag = null,
                pendingFlagPageIndex = null,
                pendingFlagExcerpt = ""
            )
        }
    }

    fun saveFlag(label: String, color: AnnotationColor) {
        val cleaned = label.trim()
        if (cleaned.isEmpty()) return
        val snapshot = _uiState.value
        val existing = snapshot.editingFlag
        val targetPage = (snapshot.pendingFlagPageIndex ?: snapshot.currentPage)
            .coerceIn(0, (snapshot.pageCount - 1).coerceAtLeast(0))
        val excerpt = snapshot.pendingFlagExcerpt

        dismissFlagDialog()
        viewModelScope.launch {
            runCatching {
                if (existing != null) {
                    annotationRepository.updateFlag(existing.id, cleaned, color)
                } else {
                    annotationRepository.addFlag(
                        DocumentFlag(
                            documentUri = uriString,
                            pageIndex = targetPage,
                            label = cleaned,
                            color = color,
                            excerpt = excerpt
                        )
                    )
                }
            }
        }
    }

    fun deleteFlag(id: Long) {
        viewModelScope.launch {
            runCatching { annotationRepository.deleteFlag(id) }
        }
    }

    fun openAddCommentDialog(
        pageIndex: Int = _uiState.value.currentPage,
        excerpt: String = ""
    ) {
        _uiState.update {
            it.copy(
                isAddCommentDialogOpen = true,
                editingComment = null,
                pendingCommentPageIndex = pageIndex,
                pendingCommentExcerpt = excerpt.trim()
            )
        }
    }

    fun openEditCommentDialog(comment: DocumentComment) {
        _uiState.update {
            it.copy(
                isAddCommentDialogOpen = true,
                editingComment = comment,
                pendingCommentPageIndex = comment.pageIndex,
                pendingCommentExcerpt = comment.excerpt
            )
        }
    }

    fun dismissCommentDialog() {
        _uiState.update {
            it.copy(
                isAddCommentDialogOpen = false,
                editingComment = null,
                pendingCommentPageIndex = null,
                pendingCommentExcerpt = ""
            )
        }
    }

    fun saveComment(body: String) {
        val cleaned = body.trim()
        if (cleaned.isEmpty()) return
        val snapshot = _uiState.value
        val existing = snapshot.editingComment
        val targetPage = (snapshot.pendingCommentPageIndex ?: snapshot.currentPage)
            .coerceIn(0, (snapshot.pageCount - 1).coerceAtLeast(0))
        val excerpt = snapshot.pendingCommentExcerpt

        dismissCommentDialog()
        viewModelScope.launch {
            runCatching {
                if (existing != null) {
                    annotationRepository.updateComment(existing.id, cleaned)
                } else {
                    annotationRepository.addComment(
                        DocumentComment(
                            documentUri = uriString,
                            pageIndex = targetPage,
                            body = cleaned,
                            excerpt = excerpt
                        )
                    )
                }
            }
        }
    }

    fun deleteComment(id: Long) {
        viewModelScope.launch {
            runCatching { annotationRepository.deleteComment(id) }
        }
    }

    fun exportAnnotatedPdf(targetUri: Uri) {
        val snapshot = _uiState.value
        if (snapshot.docType != DocumentType.PDF || snapshot.isExportingAnnotatedPdf) return
        val sourceUri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return

        _uiState.update { it.copy(isExportingAnnotatedPdf = true) }
        viewModelScope.launch {
            val result = pdfAnnotationEngine.exportAnnotatedPdf(
                sourceUri = sourceUri,
                targetUri = targetUri,
                highlights = snapshot.highlights,
                flags = snapshot.flags,
                comments = snapshot.comments,
                password = currentPassword
            )
            _uiState.update { it.copy(isExportingAnnotatedPdf = false) }
            if (result.isSuccess) {
                postNotice(ReaderNotice.ANNOTATED_PDF_EXPORTED)
            } else {
                postNotice(ReaderNotice.ANNOTATED_PDF_EXPORT_FAILED)
            }
        }
    }

    private fun postNotice(notice: ReaderNotice) {
        noticeJob?.cancel()
        _uiState.update { it.copy(notice = notice) }
        noticeJob = viewModelScope.launch {
            delay(2400)
            _uiState.update { state ->
                if (state.notice == notice) state.copy(notice = null) else state
            }
        }
    }

    // --- Persistence ---

    private fun scheduleReadingStateSave(immediate: Boolean) {
        val snapshot = _uiState.value
        if (!snapshot.isReady) return

        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            if (!immediate) {
                delay(240)
            }
            persistSnapshot( _uiState.value)
        }
    }

    fun flushReadingStateNow() {
        val snapshot = _uiState.value
        if (!snapshot.isReady) return
        persistFlushScope.launch {
            persistSnapshot(snapshot)
        }
    }

    private suspend fun persistSnapshot(snapshot: ReaderUiState) {
        if (!snapshot.isReady) return
        runCatching {
            repository.updateReadingState(
                uriString = snapshot.uriString,
                pageCount = snapshot.pageCount,
                lastPage = snapshot.currentPage,
                zoomScale = snapshot.zoomScale,
                fitMode = snapshot.fitMode,
                scrollMode = snapshot.scrollMode,
                readingTheme = snapshot.readingTheme,
                isReflowMode = snapshot.isReflowMode,
                reflowFontScale = snapshot.reflowFontScale,
                horizontalLock = snapshot.horizontalLock
            )
        }
    }

    private fun detectFallbackDocType(uri: Uri, name: String): DocumentType {
        val lower = name.lowercase()
        val pathLower = (uri.path ?: "").lowercase()
        return if (
            lower.endsWith(".md") ||
            lower.endsWith(".markdown") ||
            pathLower.endsWith(".md") ||
            pathLower.endsWith(".markdown")
        ) {
            DocumentType.MARKDOWN
        } else {
            DocumentType.PDF
        }
    }

    override fun onCleared() {
        flushReadingStateNow()
        extractedPageTextCache.clear()
        synchronized(wordBoxesCache) { wordBoxesCache.evictAll() }
        runCatching { pdfAnnotationEngine.clearCache() }
        runCatching { pdfEngine.close() }
        super.onCleared()
    }

    companion object {
        private val persistFlushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun factory(
            appContext: Context,
            uriString: String,
            repository: DocumentRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ReaderViewModel(
                    appContext = appContext.applicationContext,
                    uriString = uriString,
                    repository = repository
                ) as T
            }
        }
    }
}
