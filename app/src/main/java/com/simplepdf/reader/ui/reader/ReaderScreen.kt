package com.simplepdf.reader.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplepdf.reader.data.DocumentRepository
import com.simplepdf.reader.model.DocumentType

@Composable
fun ReaderScreen(
    uriString: String,
    repository: DocumentRepository,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val viewModel: ReaderViewModel = viewModel(
        key = uriString,
        factory = ReaderViewModel.factory(
            appContext = context.applicationContext,
            uriString = uriString,
            repository = repository
        )
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = rememberReaderStrings()
    val palette = ReaderThemeSpec.paletteFor(uiState.readingTheme)

    DisposableEffect(viewModel) {
        onDispose {
            viewModel.flushReadingStateNow()
        }
    }

    val navigateBackSafely = {
        viewModel.flushReadingStateNow()
        onNavigateBack()
    }

    // Intercept Back press cleanly for open control panels or active search bar
    BackHandler(
        enabled = !uiState.isEditingMarkdown && (
            uiState.activeSheet != ReaderActiveSheet.NONE ||
                uiState.isSearchVisible
            )
    ) {
        when {
            uiState.activeSheet != ReaderActiveSheet.NONE -> viewModel.dismissSheet()
            uiState.isSearchVisible -> viewModel.closeSearch()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBackground)
    ) {
        when {
            uiState.isLoading -> {
                ReaderLoadingState(
                    palette = palette,
                    strings = strings,
                    onNavigateBack = navigateBackSafely
                )
            }

            uiState.errorMessage != null -> {
                ReaderErrorState(
                    errorMessage = uiState.errorMessage.orEmpty(),
                    palette = palette,
                    strings = strings,
                    onRetry = { viewModel.retryOpen() },
                    onNavigateBack = navigateBackSafely
                )
            }

            uiState.isReady -> {
                val initialIndex = androidx.compose.runtime.remember(uriString, uiState.isReady) {
                    uiState.currentPage
                }
                when {
                    uiState.docType == DocumentType.MARKDOWN -> {
                        MarkdownReaderView(
                            blocks = uiState.mdBlocks,
                            initialBlockIndex = initialIndex,
                            scrollMode = uiState.scrollMode,
                            fontScale = uiState.reflowFontScale,
                            palette = palette,
                            strings = strings,
                            searchQuery = uiState.searchQuery,
                            activeMatch = uiState.activeSearchMatch,
                            scrollCommands = viewModel.scrollCommands,
                            onBlockChanged = { viewModel.onViewportPageChanged(it) },
                            onToggleChrome = { viewModel.toggleChrome() },
                            onStartEditing = { viewModel.setEditingMarkdown(true) }
                        )
                    }

                    uiState.isReflowMode -> {
                        PdfReflowView(
                            pageCount = uiState.pageCount,
                            initialPage = initialIndex,
                            scrollMode = uiState.scrollMode,
                            fontScale = uiState.reflowFontScale,
                            palette = palette,
                            strings = strings,
                            searchQuery = uiState.searchQuery,
                            activeMatch = uiState.activeSearchMatch,
                            scrollCommands = viewModel.scrollCommands,
                            extractPageText = { pageIdx -> viewModel.getExtractedPageText(pageIdx) },
                            onPageChanged = { viewModel.onViewportPageChanged(it) },
                            onToggleChrome = { viewModel.toggleChrome() },
                            onSwitchToOriginalLayout = { viewModel.setReflowMode(false) }
                        )
                    }

                    else -> {
                        PdfReaderCanvas(
                            pageCount = uiState.pageCount,
                            currentPage = uiState.currentPage,
                            zoomScale = uiState.zoomScale,
                            fitMode = uiState.fitMode,
                            scrollMode = uiState.scrollMode,
                            horizontalLock = uiState.horizontalLock,
                            lockedPanXRatio = uiState.lockedPanXRatio,
                            stretchZoomToScreen = uiState.stretchZoomToScreen,
                            isChromeVisible = uiState.isChromeVisible,
                            palette = palette,
                            strings = strings,
                            searchQuery = uiState.searchQuery,
                            searchMatches = uiState.searchMatches,
                            currentMatchIndex = uiState.currentMatchIndex,
                            scrollCommands = viewModel.scrollCommands,
                            getPageAspectRatio = { idx -> viewModel.getPageAspectRatio(idx) },
                            renderPdfPage = { idx, widthPx, hiQuality ->
                                viewModel.renderPdfPage(idx, widthPx, hiQuality)
                            },
                            onPageChanged = { viewModel.onViewportPageChanged(it) },
                            onToggleChrome = { viewModel.toggleChrome() },
                            onGestureZoomChanged = { viewModel.onGestureZoomChanged(it) },
                            onDoubleTapZoom = { viewModel.toggleDoubleTapZoom() },
                            onPanXRatioChanged = { ratio -> viewModel.updateLockedPanXRatio(ratio) },
                            onPreviousMatch = { viewModel.previousSearchMatch() },
                            onNextMatch = { viewModel.nextSearchMatch() },
                            onOpenMatchList = {
                                viewModel.setActiveSheet(ReaderActiveSheet.MATCH_LIST)
                            },
                            onStepPage = { delta ->
                                viewModel.jumpToPage(
                                    pageIndex = uiState.currentPage + delta,
                                    animate = true
                                )
                            }
                        )
                    }
                }

                // Editorial Top & Bottom Chrome + Floating Control Sheets
                if (!uiState.isEditingMarkdown) {
                    ReaderTopToolbar(
                        uiState = uiState,
                        palette = palette,
                        strings = strings,
                        onNavigateBack = navigateBackSafely,
                        onOpenSearch = { viewModel.openSearch() },
                        onToggleSheet = { sheet -> viewModel.setActiveSheet(sheet) },
                        onStartMarkdownEdit = { viewModel.setEditingMarkdown(true) },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )

                    ReaderSearchBar(
                        visible = uiState.isSearchVisible,
                        query = uiState.searchQuery,
                        isSearching = uiState.isSearching,
                        matchCount = uiState.searchMatches.size,
                        currentMatchIndex = uiState.currentMatchIndex,
                        palette = palette,
                        strings = strings,
                        onQueryChanged = { viewModel.onSearchQueryChanged(it) },
                        onPreviousMatch = { viewModel.previousSearchMatch() },
                        onNextMatch = { viewModel.nextSearchMatch() },
                        onOpenMatchList = {
                            viewModel.setActiveSheet(ReaderActiveSheet.MATCH_LIST)
                        },
                        onCloseSearch = { viewModel.closeSearch() },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )

                    ReaderFloatingControlPanel(
                        uiState = uiState,
                        palette = palette,
                        strings = strings,
                        onDismiss = { viewModel.dismissSheet() },
                        onSelectTheme = { viewModel.setReadingTheme(it) },
                        onSelectScrollMode = { viewModel.setScrollMode(it) },
                        onFitWidth = { viewModel.setFitWidth() },
                        onFitPage = { viewModel.setFitPage() },
                        onStepZoom = { delta -> viewModel.stepZoom(delta) },
                        onSetCustomZoomPercent = { pct -> viewModel.setCustomZoomPercent(pct) },
                        onSetHorizontalLock = { locked -> viewModel.setHorizontalLock(locked) },
                        onNudgeLockedPanX = { delta -> viewModel.nudgeLockedPanX(delta) },
                        onCenterLockedPanX = { viewModel.updateLockedPanXRatio(0f) },
                        onSetStretchZoomToScreen = { enabled -> viewModel.setStretchZoomToScreen(enabled) },
                        onSetReflowMode = { enabled -> viewModel.setReflowMode(enabled) },
                        onDecreaseTextSize = { viewModel.decreaseTextSize() },
                        onIncreaseTextSize = { viewModel.increaseTextSize() },
                        onSetReflowFontScale = { scale -> viewModel.setReflowFontScale(scale) },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(
                                bottom = if (uiState.pageCount > 1) 96.dp else 68.dp
                            )
                    )

                    ReaderBottomToolbar(
                        uiState = uiState,
                        palette = palette,
                        strings = strings,
                        onSelectTheme = { viewModel.setReadingTheme(it) },
                        onScrubToPage = { page -> viewModel.jumpToPage(page, animate = false) },
                        onOpenGoToPage = { viewModel.setGoToPageDialogOpen(true) },
                        onToggleSheet = { sheet -> viewModel.setActiveSheet(sheet) },
                        onDecreaseTextSize = { viewModel.decreaseTextSize() },
                        onIncreaseTextSize = { viewModel.increaseTextSize() },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }

                // Subtle notice toast (e.g. Markdown saved)
                AnimatedVisibility(
                    visible = uiState.notice != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 68.dp)
                ) {
                    val noticeLabel = when (uiState.notice) {
                        ReaderNotice.MARKDOWN_SAVED -> strings.markdownSavedMessage
                        ReaderNotice.MARKDOWN_SAVE_FAILED -> strings.markdownSaveErrorMessage
                        null -> ""
                    }
                    val isErrorNotice = uiState.notice == ReaderNotice.MARKDOWN_SAVE_FAILED
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = palette.chromeBackground,
                        border = BorderStroke(
                            1.dp,
                            if (isErrorNotice) palette.errorColor else palette.accent
                        ),
                        shadowElevation = 4.dp
                    ) {
                        Text(
                            text = noticeLabel,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                color = if (isErrorNotice) palette.errorColor else palette.primaryInk
                            )
                        )
                    }
                }
            }
        }

        // Full-screen Markdown Quick Editor modal
        if (uiState.isEditingMarkdown && uiState.docType == DocumentType.MARKDOWN) {
            MarkdownQuickEditorOverlay(
                documentTitle = uiState.displayName,
                initialContent = uiState.mdRawContent,
                fontScale = uiState.reflowFontScale,
                isSaving = uiState.isSavingMarkdown,
                palette = palette,
                strings = strings,
                onSave = { edited -> viewModel.saveMarkdownEdits(edited) },
                onCancel = { viewModel.setEditingMarkdown(false) }
            )
        }

        // Password-Protected PDF modal dialog
        if (uiState.isPasswordRequired) {
            PasswordPdfDialog(
                documentName = uiState.displayName,
                isError = uiState.isPasswordError,
                isSubmitting = uiState.isPasswordSubmitting,
                palette = palette,
                strings = strings,
                onSubmitPassword = { pwd -> viewModel.submitPassword(pwd) },
                onCancel = navigateBackSafely
            )
        }

        // Go-to-Page dialog
        if (uiState.isGoToPageDialogOpen && uiState.isReady) {
            GoToPageDialog(
                currentPageZeroBased = uiState.currentPage,
                pageCount = uiState.pageCount,
                palette = palette,
                strings = strings,
                onJumpToPageZeroBased = { target ->
                    viewModel.jumpToPage(target, animate = true)
                },
                onDismiss = { viewModel.setGoToPageDialogOpen(false) }
            )
        }

        // All Search Matches modal list
        if (uiState.activeSheet == ReaderActiveSheet.MATCH_LIST &&
            uiState.searchMatches.isNotEmpty()
        ) {
            SearchMatchesListDialog(
                docType = uiState.docType,
                query = uiState.searchQuery,
                matches = uiState.searchMatches,
                currentMatchIndex = uiState.currentMatchIndex,
                palette = palette,
                strings = strings,
                onSelectMatch = { index -> viewModel.selectSearchMatch(index) },
                onDismiss = { viewModel.dismissSheet() }
            )
        }
    }
}

@Composable
private fun ReaderLoadingState(
    palette: ReaderPalette,
    strings: ReaderStrings,
    onNavigateBack: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        IconButton(
            onClick = onNavigateBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(8.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = strings.navigateBack,
                tint = palette.primaryInk
            )
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 2.2.dp,
                color = palette.accent
            )
            Text(
                text = strings.openingDocument,
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontSize = 15.sp,
                    color = palette.secondaryInk
                )
            )
        }
    }
}

@Composable
private fun ReaderErrorState(
    errorMessage: String,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onRetry: () -> Unit,
    onNavigateBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.chromeBackground,
            border = BorderStroke(1.dp, palette.hairline),
            modifier = Modifier.widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = palette.errorColor,
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = strings.failedToOpenTitle,
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Medium,
                        fontSize = 19.sp,
                        color = palette.primaryInk
                    )
                )
                if (errorMessage.isNotBlank()) {
                    Text(
                        text = errorMessage,
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = palette.secondaryInk
                        )
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = onNavigateBack,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, palette.hairline)
                    ) {
                        Text(text = strings.navigateBack, color = palette.primaryInk)
                    }
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent
                        )
                    ) {
                        Text(text = strings.retryAction)
                    }
                }
            }
        }
    }
}
