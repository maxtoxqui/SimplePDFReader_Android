package com.simpleopen.reader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simpleopen.reader.domain.model.AnnotationColor
import com.simpleopen.reader.domain.model.DocumentChapter
import com.simpleopen.reader.domain.model.DocumentComment
import com.simpleopen.reader.domain.model.DocumentFlag
import com.simpleopen.reader.domain.model.DocumentHighlight
import com.simpleopen.reader.domain.model.DocumentType
import com.simpleopen.reader.domain.model.HighlightKind

/**
 * Editorial slide-out Document Drawer with 4 tabs:
 * Chapters | Highlights | Flags | Comments
 * plus Export Annotated PDF Copy for PDF documents.
 */
@Composable
fun DocumentDrawerOverlay(
    visible: Boolean,
    uiState: ReaderUiState,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onDismiss: () -> Unit,
    onSelectTab: (DocumentDrawerTab) -> Unit,
    onJumpToPage: (Int) -> Unit,
    onExportAnnotatedPdf: () -> Unit,
    onSelectHighlightForEdit: (DocumentHighlight) -> Unit,
    onDeleteHighlight: (Long) -> Unit,
    onOpenAddFlag: () -> Unit,
    onEditFlag: (DocumentFlag) -> Unit,
    onDeleteFlag: (Long) -> Unit,
    onOpenAddComment: () -> Unit,
    onEditComment: (DocumentComment) -> Unit,
    onDeleteComment: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        // Dimmed backdrop scrim
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        // Slide-out editorial drawer panel
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .fillMaxWidth(0.88f)
                .widthIn(max = 380.dp)
        ) {
            Surface(
                color = palette.chromeBackground,
                shape = RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp),
                border = BorderStroke(0.8.dp, palette.hairline),
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    // Header: Document title + Close + Export Annotated PDF
                    DrawerHeader(
                        uiState = uiState,
                        palette = palette,
                        strings = strings,
                        onDismiss = onDismiss,
                        onExportAnnotatedPdf = onExportAnnotatedPdf
                    )

                    // 4 clean tabs with subtle count badges
                    val highlightAttachedComments = remember(uiState.highlights) {
                        uiState.highlights.filter { !it.comment.isNullOrBlank() }
                    }
                    val totalCommentsCount = uiState.comments.size + highlightAttachedComments.size

                    DrawerTabBar(
                        activeTab = uiState.activeDrawerTab,
                        chaptersCount = uiState.chapters.size,
                        highlightsCount = uiState.highlights.size,
                        flagsCount = uiState.flags.size,
                        commentsCount = totalCommentsCount,
                        palette = palette,
                        strings = strings,
                        onSelectTab = onSelectTab
                    )

                    HorizontalDivider(thickness = 0.8.dp, color = palette.hairline)

                    // Tab Content
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        when (uiState.activeDrawerTab) {
                            DocumentDrawerTab.CHAPTERS -> {
                                ChaptersTabContent(
                                    chapters = uiState.chapters,
                                    docType = uiState.docType,
                                    currentPage = uiState.currentPage,
                                    palette = palette,
                                    strings = strings,
                                    onJumpToPage = { page ->
                                        onJumpToPage(page)
                                        onDismiss()
                                    }
                                )
                            }

                            DocumentDrawerTab.HIGHLIGHTS -> {
                                HighlightsTabContent(
                                    highlights = uiState.highlights,
                                    docType = uiState.docType,
                                    palette = palette,
                                    strings = strings,
                                    onJumpToPage = { page ->
                                        onJumpToPage(page)
                                        onDismiss()
                                    },
                                    onEditHighlight = { highlight ->
                                        onSelectHighlightForEdit(highlight)
                                    },
                                    onDeleteHighlight = onDeleteHighlight
                                )
                            }

                            DocumentDrawerTab.FLAGS -> {
                                FlagsTabContent(
                                    flags = uiState.flags,
                                    docType = uiState.docType,
                                    palette = palette,
                                    strings = strings,
                                    onJumpToPage = { page ->
                                        onJumpToPage(page)
                                        onDismiss()
                                    },
                                    onOpenAddFlag = onOpenAddFlag,
                                    onEditFlag = onEditFlag,
                                    onDeleteFlag = onDeleteFlag
                                )
                            }

                            DocumentDrawerTab.COMMENTS -> {
                                CommentsTabContent(
                                    comments = uiState.comments,
                                    highlightNotes = highlightAttachedComments,
                                    docType = uiState.docType,
                                    palette = palette,
                                    strings = strings,
                                    onJumpToPage = { page ->
                                        onJumpToPage(page)
                                        onDismiss()
                                    },
                                    onOpenAddComment = onOpenAddComment,
                                    onEditComment = onEditComment,
                                    onDeleteComment = onDeleteComment,
                                    onEditHighlightNote = { highlight ->
                                        onSelectHighlightForEdit(highlight)
                                    }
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
private fun DrawerHeader(
    uiState: ReaderUiState,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onDismiss: () -> Unit,
    onExportAnnotatedPdf: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.drawerTitle.uppercase(),
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        letterSpacing = 1.0.sp,
                        color = palette.accent
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = uiState.displayName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Medium,
                        fontSize = 17.sp,
                        color = palette.primaryInk
                    )
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = strings.closeAction,
                    tint = palette.secondaryInk
                )
            }
        }

        if (uiState.docType == DocumentType.PDF) {
            OutlinedButton(
                onClick = onExportAnnotatedPdf,
                enabled = !uiState.isExportingAnnotatedPdf,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp)
            ) {
                if (uiState.isExportingAnnotatedPdf) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = palette.accent
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.exportingAnnotatedPdf,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.5.sp,
                            color = palette.accent
                        )
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.FileDownload,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = strings.exportAnnotatedPdf,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.5.sp,
                            color = palette.accent
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerTabBar(
    activeTab: DocumentDrawerTab,
    chaptersCount: Int,
    highlightsCount: Int,
    flagsCount: Int,
    commentsCount: Int,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onSelectTab: (DocumentDrawerTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        DrawerTabPill(
            label = strings.tabChapters,
            count = chaptersCount,
            selected = activeTab == DocumentDrawerTab.CHAPTERS,
            palette = palette,
            onClick = { onSelectTab(DocumentDrawerTab.CHAPTERS) }
        )
        DrawerTabPill(
            label = strings.tabHighlights,
            count = highlightsCount,
            selected = activeTab == DocumentDrawerTab.HIGHLIGHTS,
            palette = palette,
            onClick = { onSelectTab(DocumentDrawerTab.HIGHLIGHTS) }
        )
        DrawerTabPill(
            label = strings.tabFlags,
            count = flagsCount,
            selected = activeTab == DocumentDrawerTab.FLAGS,
            palette = palette,
            onClick = { onSelectTab(DocumentDrawerTab.FLAGS) }
        )
        DrawerTabPill(
            label = strings.tabComments,
            count = commentsCount,
            selected = activeTab == DocumentDrawerTab.COMMENTS,
            palette = palette,
            onClick = { onSelectTab(DocumentDrawerTab.COMMENTS) }
        )
    }
}

@Composable
private fun DrawerTabPill(
    label: String,
    count: Int,
    selected: Boolean,
    palette: ReaderPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) palette.accent else palette.elevatedSurface,
        border = BorderStroke(0.8.dp, if (selected) palette.accent else palette.hairline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 12.sp,
                    color = if (selected) palette.onAccent else palette.primaryInk
                )
            )
            if (count > 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) palette.onAccent.copy(alpha = 0.22f)
                            else palette.accent.copy(alpha = 0.14f)
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = count.toString(),
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            color = if (selected) palette.onAccent else palette.accent
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun ChaptersTabContent(
    chapters: List<DocumentChapter>,
    docType: DocumentType,
    currentPage: Int,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onJumpToPage: (Int) -> Unit
) {
    if (chapters.isEmpty()) {
        DrawerEmptyState(
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            title = strings.noChaptersTitle,
            body = strings.noChaptersBody,
            palette = palette
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(chapters) { chapter ->
            val indentDp = (chapter.level.coerceIn(0, 4) * 14).dp
            val isCurrent = chapter.pageIndex == currentPage
            val pageLabel = if (docType == DocumentType.MARKDOWN) {
                strings.matchInSection(chapter.pageIndex + 1)
            } else {
                strings.matchOnPage(chapter.pageIndex + 1)
            }
            Surface(
                onClick = { onJumpToPage(chapter.pageIndex) },
                shape = RoundedCornerShape(10.dp),
                color = if (isCurrent) palette.accentContainer.copy(alpha = 0.65f) else Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp + indentDp, end = 10.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = chapter.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontWeight = if (chapter.level == 0 || isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = if (chapter.level == 0) 14.5.sp else 13.5.sp,
                            color = if (isCurrent) palette.accent else palette.primaryInk
                        )
                    )
                    Text(
                        text = pageLabel,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            color = palette.secondaryInk
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun HighlightsTabContent(
    highlights: List<DocumentHighlight>,
    docType: DocumentType,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onJumpToPage: (Int) -> Unit,
    onEditHighlight: (DocumentHighlight) -> Unit,
    onDeleteHighlight: (Long) -> Unit
) {
    var selectedColor by remember { mutableStateOf<AnnotationColor?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        if (highlights.isNotEmpty()) {
            ColorFilterStrip(
                selectedColor = selectedColor,
                palette = palette,
                strings = strings,
                onSelectColor = { selectedColor = it }
            )
        }

        val filtered = remember(highlights, selectedColor) {
            if (selectedColor == null) highlights else highlights.filter { it.color == selectedColor }
        }

        if (filtered.isEmpty()) {
            DrawerEmptyState(
                icon = Icons.Outlined.BorderColor,
                title = strings.noHighlightsTitle,
                body = strings.noHighlightsBody,
                palette = palette
            )
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { highlight ->
                val pageLabel = if (docType == DocumentType.MARKDOWN) {
                    strings.matchInSection(highlight.pageIndex + 1)
                } else {
                    strings.matchOnPage(highlight.pageIndex + 1)
                }
                val displayText = when {
                    highlight.quotedText.isNotBlank() -> highlight.quotedText
                    highlight.kind == HighlightKind.PDF_FREEHAND ->
                        strings.freehandHighlightLabel(highlight.pageIndex + 1)
                    else -> pageLabel
                }

                Surface(
                    onClick = { onJumpToPage(highlight.pageIndex) },
                    shape = RoundedCornerShape(10.dp),
                    color = palette.elevatedSurface,
                    border = BorderStroke(0.8.dp, palette.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(46.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(highlight.color.argb))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$pageLabel • ${strings.colorLabel(highlight.color)}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        color = palette.secondaryInk
                                    )
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    IconButton(
                                        onClick = { onEditHighlight(highlight) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = strings.editNoteAction,
                                            tint = palette.secondaryInk,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteHighlight(highlight.id) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = strings.deleteAction,
                                            tint = palette.errorColor.copy(alpha = 0.85f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = displayText,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    fontFamily = FontFamily.Serif,
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.sp,
                                    color = palette.primaryInk
                                )
                            )
                            if (!highlight.comment.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = palette.pageBackground.copy(alpha = 0.7f),
                                    border = BorderStroke(0.6.dp, palette.hairline)
                                ) {
                                    Text(
                                        text = highlight.comment,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        style = TextStyle(
                                            fontFamily = FontFamily.SansSerif,
                                            fontStyle = FontStyle.Italic,
                                            fontSize = 12.sp,
                                            color = palette.secondaryInk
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
}

@Composable
private fun FlagsTabContent(
    flags: List<DocumentFlag>,
    docType: DocumentType,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onJumpToPage: (Int) -> Unit,
    onOpenAddFlag: () -> Unit,
    onEditFlag: (DocumentFlag) -> Unit,
    onDeleteFlag: (Long) -> Unit
) {
    var selectedColor by remember { mutableStateOf<AnnotationColor?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Button(
                onClick = onOpenAddFlag,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = strings.addFlagTitle,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp
                    )
                )
            }
        }

        if (flags.isNotEmpty()) {
            ColorFilterStrip(
                selectedColor = selectedColor,
                palette = palette,
                strings = strings,
                onSelectColor = { selectedColor = it }
            )
        }

        val filtered = remember(flags, selectedColor) {
            if (selectedColor == null) flags else flags.filter { it.color == selectedColor }
        }

        if (filtered.isEmpty()) {
            DrawerEmptyState(
                icon = Icons.Outlined.Flag,
                title = strings.noFlagsTitle,
                body = strings.noFlagsBody,
                palette = palette
            )
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { flag ->
                val pageLabel = if (docType == DocumentType.MARKDOWN) {
                    strings.matchInSection(flag.pageIndex + 1)
                } else {
                    strings.matchOnPage(flag.pageIndex + 1)
                }

                Surface(
                    onClick = { onJumpToPage(flag.pageIndex) },
                    shape = RoundedCornerShape(10.dp),
                    color = palette.elevatedSurface,
                    border = BorderStroke(0.8.dp, palette.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(flag.color.argb).copy(alpha = 0.24f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Flag,
                                contentDescription = null,
                                tint = Color(flag.color.argb),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = flag.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                    color = palette.primaryInk
                                )
                            )
                            Text(
                                text = pageLabel,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 11.sp,
                                    color = palette.secondaryInk
                                )
                            )
                            if (flag.excerpt.isNotBlank()) {
                                Text(
                                    text = flag.excerpt,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(
                                        fontFamily = FontFamily.Serif,
                                        fontSize = 12.sp,
                                        color = palette.secondaryInk
                                    )
                                )
                            }
                        }
                        IconButton(
                            onClick = { onEditFlag(flag) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = strings.editFlagTitle,
                                tint = palette.secondaryInk,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDeleteFlag(flag.id) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = strings.deleteAction,
                                tint = palette.errorColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentsTabContent(
    comments: List<DocumentComment>,
    highlightNotes: List<DocumentHighlight>,
    docType: DocumentType,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onJumpToPage: (Int) -> Unit,
    onOpenAddComment: () -> Unit,
    onEditComment: (DocumentComment) -> Unit,
    onDeleteComment: (Long) -> Unit,
    onEditHighlightNote: (DocumentHighlight) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Button(
                onClick = onOpenAddComment,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = strings.addCommentTitle,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp
                    )
                )
            }
        }

        if (comments.isEmpty() && highlightNotes.isEmpty()) {
            DrawerEmptyState(
                icon = Icons.AutoMirrored.Outlined.Comment,
                title = strings.noCommentsTitle,
                body = strings.noCommentsBody,
                palette = palette
            )
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Standalone comments
            items(comments, key = { "c_${it.id}" }) { comment ->
                val pageLabel = if (docType == DocumentType.MARKDOWN) {
                    strings.matchInSection(comment.pageIndex + 1)
                } else {
                    strings.matchOnPage(comment.pageIndex + 1)
                }

                Surface(
                    onClick = { onJumpToPage(comment.pageIndex) },
                    shape = RoundedCornerShape(10.dp),
                    color = palette.elevatedSurface,
                    border = BorderStroke(0.8.dp, palette.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = pageLabel,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    color = palette.accent
                                )
                            )
                            Row {
                                IconButton(
                                    onClick = { onEditComment(comment) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = strings.editCommentTitle,
                                        tint = palette.secondaryInk,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteComment(comment.id) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = strings.deleteAction,
                                        tint = palette.errorColor.copy(alpha = 0.85f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = comment.body,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                                color = palette.primaryInk
                            )
                        )
                        if (comment.excerpt.isNotBlank()) {
                            Text(
                                text = "“${comment.excerpt}”",
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    fontFamily = FontFamily.Serif,
                                    fontStyle = FontStyle.Italic,
                                    fontSize = 12.sp,
                                    color = palette.secondaryInk
                                )
                            )
                        }
                    }
                }
            }

            // Highlight-attached comments
            items(highlightNotes, key = { "h_${it.id}" }) { highlight ->
                val pageLabel = if (docType == DocumentType.MARKDOWN) {
                    strings.matchInSection(highlight.pageIndex + 1)
                } else {
                    strings.matchOnPage(highlight.pageIndex + 1)
                }

                Surface(
                    onClick = { onJumpToPage(highlight.pageIndex) },
                    shape = RoundedCornerShape(10.dp),
                    color = palette.elevatedSurface,
                    border = BorderStroke(0.8.dp, palette.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(42.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(highlight.color.argb))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$pageLabel • ${strings.attachedToHighlightLabel}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        color = palette.secondaryInk
                                    )
                                )
                                IconButton(
                                    onClick = { onEditHighlightNote(highlight) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = strings.editNoteAction,
                                        tint = palette.secondaryInk,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = highlight.comment.orEmpty(),
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.sp,
                                    color = palette.primaryInk
                                )
                            )
                            if (highlight.quotedText.isNotBlank()) {
                                Text(
                                    text = "“${highlight.quotedText}”",
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(
                                        fontFamily = FontFamily.Serif,
                                        fontStyle = FontStyle.Italic,
                                        fontSize = 12.sp,
                                        color = palette.secondaryInk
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
private fun ColorFilterStrip(
    selectedColor: AnnotationColor?,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onSelectColor: (AnnotationColor?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = { onSelectColor(null) },
            shape = RoundedCornerShape(16.dp),
            color = if (selectedColor == null) palette.accentContainer else palette.elevatedSurface,
            border = BorderStroke(
                0.8.dp,
                if (selectedColor == null) palette.accent else palette.hairline
            )
        ) {
            Text(
                text = strings.filterAll,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = if (selectedColor == null) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 11.5.sp,
                    color = if (selectedColor == null) palette.onAccentContainer else palette.primaryInk
                )
            )
        }

        AnnotationColor.entries.forEach { color ->
            val isSelected = selectedColor == color
            Surface(
                onClick = { onSelectColor(if (isSelected) null else color) },
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) Color(color.argb).copy(alpha = 0.24f) else palette.elevatedSurface,
                border = BorderStroke(
                    1.dp,
                    if (isSelected) Color(color.argb) else palette.hairline
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(color.argb))
                            .border(0.6.dp, palette.primaryInk.copy(alpha = 0.2f), CircleShape)
                    )
                    Text(
                        text = strings.colorLabel(color),
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 11.5.sp,
                            color = palette.primaryInk
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerEmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    palette: ReaderPalette
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.secondaryInk.copy(alpha = 0.6f),
                modifier = Modifier.size(30.dp)
            )
            Text(
                text = title,
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 16.sp,
                    color = palette.primaryInk
                )
            )
            Text(
                text = body,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = palette.secondaryInk
                ),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}
