package com.simpleopen.reader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simpleopen.reader.domain.model.AnnotationColor
import com.simpleopen.reader.domain.model.DocumentType
import com.simpleopen.reader.domain.model.FitMode
import com.simpleopen.reader.domain.model.ReadingTheme
import com.simpleopen.reader.domain.model.ScrollMode
import kotlin.math.roundToInt

@Composable
fun ReaderTopToolbar(
    uiState: ReaderUiState,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onNavigateBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onToggleAnnotationTool: () -> Unit,
    onOpenSearch: () -> Unit,
    onToggleSheet: (ReaderActiveSheet) -> Unit,
    onStartMarkdownEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = uiState.isChromeVisible && !uiState.isSearchVisible,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            color = palette.chromeBackground,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = strings.navigateBack,
                            tint = palette.primaryInk
                        )
                    }

                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                            contentDescription = strings.openDocumentDrawer,
                            tint = if (uiState.isDrawerOpen) palette.accent else palette.primaryInk
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = uiState.displayName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.5.sp,
                                color = palette.primaryInk
                            )
                        )
                        val badgeLabel = when {
                            uiState.docType == DocumentType.MARKDOWN -> strings.markdownBadge
                            uiState.isReflowMode -> "${strings.pdfBadge} • ${strings.reflowBadge}"
                            else -> strings.pdfBadge
                        }
                        Text(
                            text = badgeLabel,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                letterSpacing = 0.9.sp,
                                color = palette.secondaryInk
                            )
                        )
                    }

                    // Highlighter / Annotation tool toggle
                    IconButton(
                        onClick = onToggleAnnotationTool,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BorderColor,
                            contentDescription = strings.highlightTool,
                            tint = if (uiState.annotationToolMode != AnnotationToolMode.NONE) {
                                Color(uiState.activeHighlightColor.argb)
                            } else {
                                palette.primaryInk
                            }
                        )
                    }

                    if (uiState.docType == DocumentType.MARKDOWN) {
                        IconButton(
                            onClick = onStartMarkdownEdit,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = strings.editMarkdown,
                                tint = palette.primaryInk
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = strings.searchDocument,
                            tint = palette.primaryInk
                        )
                    }

                    IconButton(
                        onClick = { onToggleSheet(ReaderActiveSheet.TYPOGRAPHY) },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FormatSize,
                            contentDescription = strings.typographyAndReflow,
                            tint = if (uiState.activeSheet == ReaderActiveSheet.TYPOGRAPHY ||
                                (uiState.docType == DocumentType.PDF && uiState.isReflowMode)
                            ) {
                                palette.accent
                            } else {
                                palette.primaryInk
                            }
                        )
                    }

                    if (uiState.docType == DocumentType.PDF && !uiState.isReflowMode) {
                        IconButton(
                            onClick = { onToggleSheet(ReaderActiveSheet.ZOOM_AND_LOCK) },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ZoomIn,
                                contentDescription = strings.zoomAndFit,
                                tint = if (uiState.activeSheet == ReaderActiveSheet.ZOOM_AND_LOCK ||
                                    uiState.horizontalLock
                                ) {
                                    palette.accent
                                } else {
                                    palette.primaryInk
                                }
                            )
                        }
                    }

                    IconButton(
                        onClick = { onToggleSheet(ReaderActiveSheet.THEME_AND_FLOW) },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = strings.displayOptions,
                            tint = if (uiState.activeSheet == ReaderActiveSheet.THEME_AND_FLOW) {
                                palette.accent
                            } else {
                                palette.primaryInk
                            }
                        )
                    }
                }
                HorizontalDivider(thickness = 0.8.dp, color = palette.hairline)
            }
        }
    }
}

/**
 * Slim, floating Milestone 2 Highlight Bar shown above the bottom bar whenever the Highlighter tool
 * is toggled ON: 5 editorial color dots, Word Snap vs Marker Pen mode toggle (for original PDFs),
 * quick + Flag and + Comment buttons, and a Done (✓) pill button.
 */
@Composable
fun ReaderAnnotationBar(
    uiState: ReaderUiState,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onSelectColor: (AnnotationColor) -> Unit,
    onSelectMode: (AnnotationToolMode) -> Unit,
    onAddFlag: () -> Unit,
    onAddComment: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActive = uiState.annotationToolMode != AnnotationToolMode.NONE &&
        uiState.activeSheet == ReaderActiveSheet.NONE
    val isOriginalPdf = uiState.docType == DocumentType.PDF && !uiState.isReflowMode

    AnimatedVisibility(
        visible = isActive,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Inline hint when user drags Word Snap on a scanned PDF page without selectable text
            AnimatedVisibility(visible = isOriginalPdf && uiState.showScannedHighlightHint) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.chromeBackground,
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.scannedPdfHighlightHint,
                            modifier = Modifier.weight(1f),
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                color = palette.primaryInk
                            )
                        )
                        Surface(
                            onClick = { onSelectMode(AnnotationToolMode.FREEHAND_MARKER) },
                            shape = RoundedCornerShape(14.dp),
                            color = palette.accent
                        ) {
                            Text(
                                text = strings.switchToMarkerAction,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp,
                                    color = palette.onAccent
                                )
                            )
                        }
                    }
                }
            }

            // Main floating Highlight Bar
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.chromeBackground,
                border = BorderStroke(1.dp, palette.hairline),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Row 1: 5 color dots + Flag + Comment + Done (✓)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AnnotationColor.entries.forEach { color ->
                                val selected = uiState.activeHighlightColor == color
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(color.argb))
                                        .border(
                                            width = if (selected) 2.2.dp else 1.dp,
                                            color = if (selected) palette.primaryInk else palette.hairline,
                                            shape = CircleShape
                                        )
                                        .clickable { onSelectColor(color) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = strings.colorLabel(color),
                                            tint = Color(0xFF191816),
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onAddFlag,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Flag,
                                    contentDescription = strings.addFlagAction,
                                    tint = palette.primaryInk,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(
                                onClick = onAddComment,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Comment,
                                    contentDescription = strings.addCommentAction,
                                    tint = palette.primaryInk,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Surface(
                                onClick = onDone,
                                shape = RoundedCornerShape(16.dp),
                                color = palette.accent
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = strings.doneAction,
                                        tint = palette.onAccent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = strings.doneAction,
                                        style = TextStyle(
                                            fontFamily = FontFamily.SansSerif,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = palette.onAccent
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // Row 2: PDF mode toggle (Word Snap vs Marker Pen) OR text-mode tap hint
                    if (isOriginalPdf) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val isWordSnap = uiState.annotationToolMode == AnnotationToolMode.WORD_HIGHLIGHT
                            Surface(
                                onClick = { onSelectMode(AnnotationToolMode.WORD_HIGHLIGHT) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isWordSnap) palette.accentContainer else palette.elevatedSurface,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (isWordSnap) palette.accent else palette.hairline
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.TextFields,
                                        contentDescription = null,
                                        tint = if (isWordSnap) palette.onAccentContainer else palette.secondaryInk,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = strings.wordSnapMode,
                                        style = TextStyle(
                                            fontFamily = FontFamily.SansSerif,
                                            fontWeight = if (isWordSnap) FontWeight.SemiBold else FontWeight.Medium,
                                            fontSize = 12.sp,
                                            color = if (isWordSnap) palette.onAccentContainer else palette.primaryInk
                                        )
                                    )
                                }
                            }

                            val isMarker = uiState.annotationToolMode == AnnotationToolMode.FREEHAND_MARKER
                            Surface(
                                onClick = { onSelectMode(AnnotationToolMode.FREEHAND_MARKER) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isMarker) palette.accentContainer else palette.elevatedSurface,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (isMarker) palette.accent else palette.hairline
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Draw,
                                        contentDescription = null,
                                        tint = if (isMarker) palette.onAccentContainer else palette.secondaryInk,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = strings.markerPenMode,
                                        style = TextStyle(
                                            fontFamily = FontFamily.SansSerif,
                                            fontWeight = if (isMarker) FontWeight.SemiBold else FontWeight.Medium,
                                            fontSize = 12.sp,
                                            color = if (isMarker) palette.onAccentContainer else palette.primaryInk
                                        )
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = strings.tapPassageToAnnotateHint,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 11.5.sp,
                                color = palette.secondaryInk
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ReaderSearchBar(
    visible: Boolean,
    query: String,
    isSearching: Boolean,
    matchCount: Int,
    currentMatchIndex: Int,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onQueryChanged: (String) -> Unit,
    onPreviousMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onOpenMatchList: () -> Unit,
    onCloseSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(visible) {
        if (visible) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            color = palette.chromeBackground,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onCloseSearch) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = strings.closeAction,
                            tint = palette.primaryInk
                        )
                    }

                    // Search text input box
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.elevatedSurface)
                            .border(0.8.dp, palette.hairline, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChanged,
                            singleLine = true,
                            cursorBrush = SolidColor(palette.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onNextMatch() }),
                            textStyle = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 14.sp,
                                color = palette.primaryInk
                            ),
                            decorationBox = { innerTextField ->
                                Box {
                                    if (query.isEmpty()) {
                                        Text(
                                            text = strings.searchPlaceholder,
                                            style = TextStyle(
                                                fontFamily = FontFamily.SansSerif,
                                                fontSize = 14.sp,
                                                color = palette.secondaryInk
                                            )
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                        )

                        if (isSearching) {
                            Spacer(modifier = Modifier.width(6.dp))
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.8.dp,
                                color = palette.accent
                            )
                        } else if (query.isNotBlank()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            val counterText = if (matchCount == 0 || currentMatchIndex < 0) {
                                strings.noMatchesLabel
                            } else {
                                strings.matchCounter(currentMatchIndex + 1, matchCount)
                            }
                            Text(
                                text = counterText,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp,
                                    color = if (matchCount > 0) palette.accent else palette.secondaryInk
                                )
                            )
                        }

                        if (query.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = strings.clearSearch,
                                tint = palette.secondaryInk,
                                modifier = Modifier
                                    .size(17.dp)
                                    .clickable { onQueryChanged("") }
                            )
                        }
                    }

                    IconButton(
                        onClick = onPreviousMatch,
                        enabled = matchCount > 0,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowUp,
                            contentDescription = strings.previousMatch,
                            tint = if (matchCount > 0) palette.primaryInk else palette.secondaryInk.copy(alpha = 0.4f)
                        )
                    }

                    IconButton(
                        onClick = onNextMatch,
                        enabled = matchCount > 0,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = strings.nextMatch,
                            tint = if (matchCount > 0) palette.primaryInk else palette.secondaryInk.copy(alpha = 0.4f)
                        )
                    }

                    if (matchCount > 0) {
                        IconButton(
                            onClick = onOpenMatchList,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.FormatListBulleted,
                                contentDescription = strings.viewAllMatches,
                                tint = palette.accent
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 0.8.dp, color = palette.hairline)
            }
        }
    }
}

@Composable
fun ReaderBottomToolbar(
    uiState: ReaderUiState,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onSelectTheme: (ReadingTheme) -> Unit,
    onScrubToPage: (Int) -> Unit,
    onOpenGoToPage: () -> Unit,
    onToggleSheet: (ReaderActiveSheet) -> Unit,
    onDecreaseTextSize: () -> Unit,
    onIncreaseTextSize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safePageCount = uiState.pageCount.coerceAtLeast(1)
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderDraftPage by remember { mutableFloatStateOf(uiState.currentPage.toFloat()) }

    LaunchedEffect(uiState.currentPage, isDraggingSlider) {
        if (!isDraggingSlider) {
            sliderDraftPage = uiState.currentPage.toFloat()
        }
    }

    AnimatedVisibility(
        visible = uiState.isChromeVisible,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            color = palette.chromeBackground,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.navigationBarsPadding()) {
                HorizontalDivider(thickness = 0.8.dp, color = palette.hairline)

                // Draggable Page Scrubber Slider when document has multiple pages/blocks
                if (safePageCount > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Slider(
                            value = sliderDraftPage.coerceIn(0f, (safePageCount - 1).toFloat()),
                            onValueChange = { raw ->
                                isDraggingSlider = true
                                sliderDraftPage = raw
                            },
                            onValueChangeFinished = {
                                val target = sliderDraftPage.roundToInt()
                                    .coerceIn(0, safePageCount - 1)
                                isDraggingSlider = false
                                onScrubToPage(target)
                            },
                            valueRange = 0f..(safePageCount - 1).toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accent,
                                activeTrackColor = palette.accent,
                                inactiveTrackColor = palette.hairline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                        )
                    }
                }

                // Bottom row: Instant 1-Tap 3-Theme Switcher + Clickable Page X / Y + Quick Scale Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Instant 1-tap theme pills (Normal, Dark, Sepia)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QuickThemeChip(
                            label = strings.themeNormal,
                            swatchColor = Color(0xFFFAF8F5),
                            swatchBorder = Color(0xFFC5BEB3),
                            selected = uiState.readingTheme == ReadingTheme.NORMAL,
                            palette = palette,
                            onClick = { onSelectTheme(ReadingTheme.NORMAL) }
                        )
                        QuickThemeChip(
                            label = strings.themeDarkShort,
                            swatchColor = Color(0xFF141413),
                            swatchBorder = Color(0xFF56524B),
                            selected = uiState.readingTheme == ReadingTheme.DARK,
                            palette = palette,
                            onClick = { onSelectTheme(ReadingTheme.DARK) }
                        )
                        QuickThemeChip(
                            label = strings.themeSepia,
                            swatchColor = Color(0xFFF3EAD8),
                            swatchBorder = Color(0xFFBFA988),
                            selected = uiState.readingTheme == ReadingTheme.SEPIA,
                            palette = palette,
                            onClick = { onSelectTheme(ReadingTheme.SEPIA) }
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // Clickable Page X / Y indicator -> opens Go-to-Page dialog
                    val displayedOneBased = if (isDraggingSlider) {
                        sliderDraftPage.roundToInt().coerceIn(0, safePageCount - 1) + 1
                    } else {
                        uiState.currentPage.coerceIn(0, safePageCount - 1) + 1
                    }
                    val pageLabel = if (uiState.docType == DocumentType.MARKDOWN) {
                        strings.sectionOfTotal(displayedOneBased, safePageCount)
                    } else {
                        strings.pageOfTotal(displayedOneBased, safePageCount)
                    }

                    Surface(
                        onClick = onOpenGoToPage,
                        shape = RoundedCornerShape(16.dp),
                        color = palette.elevatedSurface,
                        border = BorderStroke(0.8.dp, palette.hairline)
                    ) {
                        Text(
                            text = pageLabel,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.5.sp,
                                color = palette.primaryInk
                            )
                        )
                    }

                    // Right-hand quick A-/A+ or Zoom % pill
                    if (uiState.docType == DocumentType.MARKDOWN || uiState.isReflowMode) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.elevatedSurface)
                                .border(0.8.dp, palette.hairline, RoundedCornerShape(16.dp))
                        ) {
                            Text(
                                text = "A−",
                                modifier = Modifier
                                    .clickable(onClick = onDecreaseTextSize)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                style = TextStyle(
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = palette.primaryInk
                                )
                            )
                            Text(
                                text = "A+",
                                modifier = Modifier
                                    .clickable(onClick = onIncreaseTextSize)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                style = TextStyle(
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = palette.accent
                                )
                            )
                        }
                    } else {
                        val zoomPercent = (uiState.zoomScale * 100f).roundToInt()
                        Surface(
                            onClick = { onToggleSheet(ReaderActiveSheet.ZOOM_AND_LOCK) },
                            shape = RoundedCornerShape(16.dp),
                            color = palette.elevatedSurface,
                            border = BorderStroke(
                                0.8.dp,
                                if (uiState.horizontalLock) palette.accent else palette.hairline
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                if (uiState.horizontalLock) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                Text(
                                    text = "$zoomPercent%",
                                    maxLines = 1,
                                    softWrap = false,
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.5.sp,
                                        color = palette.primaryInk
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickThemeChip(
    label: String,
    swatchColor: Color,
    swatchBorder: Color,
    selected: Boolean,
    palette: ReaderPalette,
    onClick: () -> Unit
) {
    val borderColor = if (selected) palette.accent else palette.hairline
    val bgColor = if (selected) palette.accentContainer else palette.elevatedSurface
    val textColor = if (selected) palette.onAccentContainer else palette.secondaryInk

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.2.dp else 0.8.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(0.8.dp, swatchBorder, CircleShape)
            )
            Text(
                text = label,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 11.sp,
                    color = textColor
                )
            )
        }
    }
}

/**
 * Floating editorial control panel anchored above the bottom toolbar for:
 * - [ReaderActiveSheet.ZOOM_AND_LOCK]: Fit Width, Fit Page, -/+ 15% steps, custom 50%..400% slider & exact % input, Horizontal Drift Lock + X-nudge
 * - [ReaderActiveSheet.TYPOGRAPHY]: A- / A+ text size (75%..200%) & PDF Reflow Reader Mode switch
 * - [ReaderActiveSheet.THEME_AND_FLOW]: 3 Reading Themes & Continuous Scroll vs Book Pager
 */
@Composable
fun ReaderFloatingControlPanel(
    uiState: ReaderUiState,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onDismiss: () -> Unit,
    onSelectTheme: (ReadingTheme) -> Unit,
    onSelectScrollMode: (ScrollMode) -> Unit,
    onFitWidth: () -> Unit,
    onFitPage: () -> Unit,
    onStepZoom: (Int) -> Unit,
    onSetCustomZoomPercent: (Int) -> Unit,
    onSetHorizontalLock: (Boolean) -> Unit,
    onNudgeLockedPanX: (Float) -> Unit,
    onCenterLockedPanX: () -> Unit,
    onSetStretchZoomToScreen: (Boolean) -> Unit,
    onSetReflowMode: (Boolean) -> Unit,
    onDecreaseTextSize: () -> Unit,
    onIncreaseTextSize: () -> Unit,
    onSetReflowFontScale: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val isPanelOpen = uiState.activeSheet == ReaderActiveSheet.ZOOM_AND_LOCK ||
        uiState.activeSheet == ReaderActiveSheet.TYPOGRAPHY ||
        uiState.activeSheet == ReaderActiveSheet.THEME_AND_FLOW

    AnimatedVisibility(
        visible = isPanelOpen,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.chromeBackground,
            border = BorderStroke(1.dp, palette.hairline),
            shadowElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 14.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
        ) {
            when (uiState.activeSheet) {
                ReaderActiveSheet.ZOOM_AND_LOCK -> {
                    ZoomAndLockPanelContent(
                        uiState = uiState,
                        palette = palette,
                        strings = strings,
                        onClose = onDismiss,
                        onFitWidth = onFitWidth,
                        onFitPage = onFitPage,
                        onStepZoom = onStepZoom,
                        onSetCustomZoomPercent = onSetCustomZoomPercent,
                        onSetHorizontalLock = onSetHorizontalLock,
                        onNudgeLockedPanX = onNudgeLockedPanX,
                        onCenterLockedPanX = onCenterLockedPanX,
                        onSetStretchZoomToScreen = onSetStretchZoomToScreen
                    )
                }

                ReaderActiveSheet.TYPOGRAPHY -> {
                    TypographyAndReflowPanelContent(
                        uiState = uiState,
                        palette = palette,
                        strings = strings,
                        onClose = onDismiss,
                        onSetReflowMode = onSetReflowMode,
                        onDecreaseTextSize = onDecreaseTextSize,
                        onIncreaseTextSize = onIncreaseTextSize,
                        onSetReflowFontScale = onSetReflowFontScale
                    )
                }

                ReaderActiveSheet.THEME_AND_FLOW -> {
                    ThemeAndFlowPanelContent(
                        uiState = uiState,
                        palette = palette,
                        strings = strings,
                        onClose = onDismiss,
                        onSelectTheme = onSelectTheme,
                        onSelectScrollMode = onSelectScrollMode
                    )
                }

                else -> Unit
            }
        }
    }
}

@Composable
private fun ZoomAndLockPanelContent(
    uiState: ReaderUiState,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onClose: () -> Unit,
    onFitWidth: () -> Unit,
    onFitPage: () -> Unit,
    onStepZoom: (Int) -> Unit,
    onSetCustomZoomPercent: (Int) -> Unit,
    onSetHorizontalLock: (Boolean) -> Unit,
    onNudgeLockedPanX: (Float) -> Unit,
    onCenterLockedPanX: () -> Unit,
    onSetStretchZoomToScreen: (Boolean) -> Unit
) {
    val zoomPercent = (uiState.zoomScale * 100f).roundToInt()
    var customPercentText by remember(zoomPercent) { mutableStateOf(zoomPercent.toString()) }

    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PanelHeaderRow(
            title = strings.zoomSectionTitle,
            palette = palette,
            closeDescription = strings.closeAction,
            onClose = onClose
        )

        // Fit Width & Fit Page buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SelectableEditorialButton(
                label = strings.fitWidth,
                selected = uiState.fitMode == FitMode.FIT_WIDTH && zoomPercent == 100,
                palette = palette,
                onClick = onFitWidth,
                modifier = Modifier.weight(1f)
            )
            SelectableEditorialButton(
                label = strings.fitPage,
                selected = uiState.fitMode == FitMode.FIT_PAGE && zoomPercent == 100,
                palette = palette,
                onClick = onFitPage,
                modifier = Modifier.weight(1f)
            )
        }

        // Dedicated - / + buttons (15% steps) + 100% reset + Custom % input
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onStepZoom(-15) },
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, palette.hairline),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Remove,
                    contentDescription = strings.zoomOut,
                    tint = palette.primaryInk,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Direct exact % numeric field
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.elevatedSurface)
                    .border(1.dp, palette.hairline, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                BasicTextField(
                    value = customPercentText,
                    onValueChange = { input ->
                        val digits = input.filter { it.isDigit() }.take(3)
                        customPercentText = digits
                    },
                    singleLine = true,
                    cursorBrush = SolidColor(palette.accent),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            customPercentText.toIntOrNull()?.let { pct ->
                                onSetCustomZoomPercent(pct.coerceIn(50, 400))
                            }
                        }
                    ),
                    textStyle = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = palette.primaryInk
                    ),
                    modifier = Modifier.widthIn(min = 30.dp, max = 48.dp)
                )
                Text(
                    text = "%",
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = palette.secondaryInk
                    )
                )
                Spacer(modifier = Modifier.width(6.dp))
                val typedPct = customPercentText.toIntOrNull()
                if (typedPct != null && typedPct != zoomPercent) {
                    Text(
                        text = strings.applyPercent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                onSetCustomZoomPercent(typedPct.coerceIn(50, 400))
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            color = palette.accent
                        )
                    )
                }
            }

            OutlinedButton(
                onClick = { onStepZoom(15) },
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, palette.hairline),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = strings.zoomIn,
                    tint = palette.primaryInk,
                    modifier = Modifier.size(18.dp)
                )
            }

            TextButton(onClick = { onSetCustomZoomPercent(100) }) {
                Text(
                    text = strings.resetZoom,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = palette.accent
                    )
                )
            }
        }

        // Smooth 50%..400% zoom slider
        Column {
            Text(
                text = strings.customZoomLabel,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    color = palette.secondaryInk
                )
            )
            Slider(
                value = zoomPercent.toFloat().coerceIn(50f, 400f),
                onValueChange = { raw ->
                    onSetCustomZoomPercent(raw.roundToInt().coerceIn(50, 400))
                },
                valueRange = 50f..400f,
                colors = SliderDefaults.colors(
                    thumbColor = palette.accent,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.hairline
                ),
                modifier = Modifier.height(28.dp)
            )
        }

        HorizontalDivider(thickness = 0.8.dp, color = palette.hairline)

        // Horizontal Drift Lock toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (uiState.horizontalLock) {
                        Icons.Outlined.Lock
                    } else {
                        Icons.Outlined.LockOpen
                    },
                    contentDescription = null,
                    tint = if (uiState.horizontalLock) palette.accent else palette.secondaryInk,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(19.dp)
                )
                Column {
                    Text(
                        text = strings.horizontalLockTitle,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            color = palette.primaryInk
                        )
                    )
                    Text(
                        text = strings.horizontalLockSubtitle,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = palette.secondaryInk
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = uiState.horizontalLock,
                onCheckedChange = onSetHorizontalLock,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = palette.onAccent,
                    checkedTrackColor = palette.accent,
                    uncheckedThumbColor = palette.secondaryInk,
                    uncheckedTrackColor = palette.elevatedSurface
                )
            )
        }

        // Fine X-axis alignment buttons when locked & zoomed in
        if (uiState.horizontalLock && uiState.zoomScale > 1.02f) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onNudgeLockedPanX(0.15f) },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, palette.hairline),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                        contentDescription = strings.nudgeLeft,
                        tint = palette.primaryInk,
                        modifier = Modifier.size(18.dp)
                    )
                }
                OutlinedButton(
                    onClick = onCenterLockedPanX,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, palette.hairline),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = strings.centerHorizontally,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = palette.primaryInk
                        )
                    )
                }
                OutlinedButton(
                    onClick = { onNudgeLockedPanX(-0.15f) },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, palette.hairline),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = strings.nudgeRight,
                        tint = palette.primaryInk,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        HorizontalDivider(thickness = 0.8.dp, color = palette.hairline)

        // Alternative Stretch Zoom toggle (fits width to screen while scaling height)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.stretchZoomTitle,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        color = palette.primaryInk
                    )
                )
                Text(
                    text = strings.stretchZoomSubtitle,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = palette.secondaryInk
                    )
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = uiState.stretchZoomToScreen,
                onCheckedChange = onSetStretchZoomToScreen,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = palette.onAccent,
                    checkedTrackColor = palette.accent,
                    uncheckedThumbColor = palette.secondaryInk,
                    uncheckedTrackColor = palette.elevatedSurface
                )
            )
        }
    }
}

@Composable
private fun TypographyAndReflowPanelContent(
    uiState: ReaderUiState,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onClose: () -> Unit,
    onSetReflowMode: (Boolean) -> Unit,
    onDecreaseTextSize: () -> Unit,
    onIncreaseTextSize: () -> Unit,
    onSetReflowFontScale: (Float) -> Unit
) {
    val fontPercent = (uiState.reflowFontScale * 100f).roundToInt()

    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PanelHeaderRow(
            title = strings.textSizeTitle,
            palette = palette,
            closeDescription = strings.closeAction,
            onClose = onClose
        )

        if (uiState.docType == DocumentType.PDF) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.pdfReflowModeTitle,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            color = palette.primaryInk
                        )
                    )
                    Text(
                        text = strings.pdfReflowModeSubtitle,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = palette.secondaryInk
                        )
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = uiState.isReflowMode,
                    onCheckedChange = onSetReflowMode,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.onAccent,
                        checkedTrackColor = palette.accent,
                        uncheckedThumbColor = palette.secondaryInk,
                        uncheckedTrackColor = palette.elevatedSurface
                    )
                )
            }

            HorizontalDivider(thickness = 0.8.dp, color = palette.hairline)
        }

        // A- / 100% / A+ controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDecreaseTextSize,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, palette.hairline),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "A−",
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        color = palette.primaryInk
                    )
                )
            }

            Surface(
                onClick = { onSetReflowFontScale(1.0f) },
                shape = RoundedCornerShape(8.dp),
                color = palette.elevatedSurface,
                border = BorderStroke(1.dp, palette.hairline)
            ) {
                Text(
                    text = "$fontPercent%",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = palette.accent
                    )
                )
            }

            OutlinedButton(
                onClick = onIncreaseTextSize,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, palette.accent),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "A+",
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        color = palette.accent
                    )
                )
            }
        }

        Slider(
            value = uiState.reflowFontScale.coerceIn(0.75f, 2.0f),
            onValueChange = { scale ->
                if (uiState.docType == DocumentType.PDF && !uiState.isReflowMode) {
                    onSetReflowMode(true)
                }
                onSetReflowFontScale(scale)
            },
            valueRange = 0.75f..2.0f,
            colors = SliderDefaults.colors(
                thumbColor = palette.accent,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.hairline
            ),
            modifier = Modifier.height(28.dp)
        )

        if (uiState.docType == DocumentType.PDF && !uiState.isReflowMode) {
            Text(
                text = strings.switchToReflowHint,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.5.sp,
                    color = palette.secondaryInk
                )
            )
        }
    }
}

@Composable
private fun ThemeAndFlowPanelContent(
    uiState: ReaderUiState,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onClose: () -> Unit,
    onSelectTheme: (ReadingTheme) -> Unit,
    onSelectScrollMode: (ScrollMode) -> Unit
) {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PanelHeaderRow(
            title = strings.themeSectionTitle,
            palette = palette,
            closeDescription = strings.closeAction,
            onClose = onClose
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThemeCardOption(
                title = strings.themeNormal,
                bgColor = Color(0xFFFFFFFF),
                fgColor = Color(0xFF191816),
                borderColor = Color(0xFFD5CEC3),
                selected = uiState.readingTheme == ReadingTheme.NORMAL,
                accent = palette.accent,
                onClick = { onSelectTheme(ReadingTheme.NORMAL) },
                modifier = Modifier.weight(1f)
            )
            ThemeCardOption(
                title = strings.themeNaturalDark,
                bgColor = Color(0xFF141413),
                fgColor = Color(0xFFECE8E1),
                borderColor = Color(0xFF423F3A),
                selected = uiState.readingTheme == ReadingTheme.DARK,
                accent = palette.accent,
                onClick = { onSelectTheme(ReadingTheme.DARK) },
                modifier = Modifier.weight(1f)
            )
            ThemeCardOption(
                title = strings.themeSepia,
                bgColor = Color(0xFFF3EAD8),
                fgColor = Color(0xFF2B231A),
                borderColor = Color(0xFFCEBEA3),
                selected = uiState.readingTheme == ReadingTheme.SEPIA,
                accent = palette.accent,
                onClick = { onSelectTheme(ReadingTheme.SEPIA) },
                modifier = Modifier.weight(1f)
            )
        }

        if (uiState.readingTheme == ReadingTheme.DARK) {
            Text(
                text = strings.themeNaturalDarkHint,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = palette.secondaryInk
                )
            )
        }

        HorizontalDivider(thickness = 0.8.dp, color = palette.hairline)

        Text(
            text = strings.scrollModeSectionTitle,
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                color = palette.primaryInk
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SelectableEditorialButton(
                label = strings.scrollVertical,
                selected = uiState.scrollMode == ScrollMode.VERTICAL_CONTINUOUS,
                palette = palette,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.SwapVert,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = { onSelectScrollMode(ScrollMode.VERTICAL_CONTINUOUS) },
                modifier = Modifier.weight(1f)
            )
            SelectableEditorialButton(
                label = strings.scrollHorizontal,
                selected = uiState.scrollMode == ScrollMode.HORIZONTAL_PAGER,
                palette = palette,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = { onSelectScrollMode(ScrollMode.HORIZONTAL_PAGER) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PanelHeaderRow(
    title: String,
    palette: ReaderPalette,
    closeDescription: String,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                color = palette.primaryInk
            )
        )
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = closeDescription,
                tint = palette.secondaryInk,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SelectableEditorialButton(
    label: String,
    selected: Boolean,
    palette: ReaderPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val bg = if (selected) palette.accentContainer else palette.elevatedSurface
    val fg = if (selected) palette.onAccentContainer else palette.primaryInk
    val border = if (selected) palette.accent else palette.hairline

    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(if (selected) 1.3.dp else 0.9.dp, border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = bg,
            contentColor = fg
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
        modifier = modifier
    ) {
        if (leadingIcon != null) {
            leadingIcon()
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 12.5.sp
            )
        )
    }
}

@Composable
private fun ThemeCardOption(
    title: String,
    bgColor: Color,
    fgColor: Color,
    borderColor: Color,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(
            width = if (selected) 1.8.dp else 1.dp,
            color = if (selected) accent else borderColor
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Aa",
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 18.sp,
                    color = fgColor
                )
            )
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 11.5.sp,
                    color = fgColor
                )
            )
        }
    }
}
