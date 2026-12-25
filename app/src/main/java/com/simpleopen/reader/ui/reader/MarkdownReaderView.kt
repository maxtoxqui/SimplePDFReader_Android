package com.simpleopen.reader.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simpleopen.reader.engine.MarkdownEngine
import com.simpleopen.reader.domain.model.DocumentHighlight
import com.simpleopen.reader.domain.model.ScrollMode
import com.simpleopen.reader.domain.model.SearchMatch
import kotlin.math.abs
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(FlowPreview::class)
@Composable
fun MarkdownReaderView(
    blocks: List<MarkdownEngine.MdBlock>,
    initialBlockIndex: Int,
    scrollMode: ScrollMode,
    fontScale: Float,
    palette: ReaderPalette,
    strings: ReaderStrings,
    searchQuery: String,
    activeMatch: SearchMatch?,
    highlights: List<DocumentHighlight>,
    annotationToolMode: AnnotationToolMode,
    scrollCommands: SharedFlow<ScrollJumpCommand>,
    onBlockChanged: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    onStartEditing: () -> Unit,
    onRequestAnnotatePassage: (Int, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val highlightsByBlock = remember(highlights) { highlights.groupBy { it.pageIndex } }
    val isAnnotating = annotationToolMode != AnnotationToolMode.NONE

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.pageBackground)
            .pointerInput(isAnnotating) {
                detectTapGestures(onTap = { if (!isAnnotating) onToggleChrome() })
            }
    ) {
        if (blocks.isEmpty()) {
            EmptyMarkdownCard(
                palette = palette,
                strings = strings,
                onStartEditing = onStartEditing,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            )
            return@Box
        }

        val clampedInitial = initialBlockIndex.coerceIn(0, blocks.lastIndex)

        when (scrollMode) {
            ScrollMode.VERTICAL_CONTINUOUS -> {
                val listState = rememberLazyListState(initialFirstVisibleItemIndex = clampedInitial)

                LaunchedEffect(listState, blocks.size) {
                    snapshotFlow { listState.firstVisibleItemIndex }
                        .distinctUntilChanged()
                        .debounce(150L)
                        .collect { idx ->
                            onBlockChanged(idx.coerceIn(0, blocks.lastIndex))
                        }
                }

                LaunchedEffect(scrollCommands, blocks.size) {
                    scrollCommands.collect { cmd ->
                        val target = cmd.targetIndex.coerceIn(0, blocks.lastIndex)
                        if (cmd.animate && abs(listState.firstVisibleItemIndex - target) <= 12) {
                            listState.animateScrollToItem(target)
                        } else {
                            listState.scrollToItem(target)
                        }
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 76.dp,
                        bottom = 112.dp,
                        start = 20.dp,
                        end = 20.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy((12f * fontScale).coerceIn(8f, 22f).dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    itemsIndexed(
                        items = blocks,
                        key = { index, _ -> index },
                        contentType = { _, block -> block.javaClass.name }
                    ) { index, block ->
                        val plainText = remember(block) { extractPlainTextFromBlock(block) }
                        val blockTapMod = if (plainText.isNotEmpty()) {
                            Modifier.pointerInput(index, plainText, isAnnotating) {
                                detectTapGestures(
                                    onTap = {
                                        if (isAnnotating) {
                                            onRequestAnnotatePassage(index, plainText)
                                        } else {
                                            onToggleChrome()
                                        }
                                    },
                                    onLongPress = {
                                        onRequestAnnotatePassage(index, plainText)
                                    }
                                )
                            }
                        } else {
                            Modifier
                        }
                        MarkdownBlockView(
                            block = block,
                            fontScale = fontScale,
                            palette = palette,
                            searchQuery = searchQuery,
                            isActiveMatchBlock = activeMatch?.pageIndex == index,
                            savedHighlights = highlightsByBlock[index].orEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp)
                                .then(blockTapMod)
                        )
                    }
                }
            }

            ScrollMode.HORIZONTAL_PAGER -> {
                // Chunk Markdown blocks into comfortable book-flip chapters/pages
                val pages = remember(blocks) { chunkMarkdownBlocksIntoPages(blocks) }
                val initialPagerPage = remember(pages, clampedInitial) {
                    pages.indexOfFirst { clampedInitial in it }.coerceAtLeast(0)
                }
                val pagerState = rememberPagerState(
                    initialPage = initialPagerPage,
                    pageCount = { pages.size.coerceAtLeast(1) }
                )

                LaunchedEffect(pagerState, pages) {
                    snapshotFlow { pagerState.currentPage }
                        .distinctUntilChanged()
                        .debounce(120L)
                        .collect { pageIdx ->
                            val range = pages.getOrNull(pageIdx) ?: return@collect
                            onBlockChanged(range.first.coerceIn(0, blocks.lastIndex))
                        }
                }

                LaunchedEffect(scrollCommands, pages) {
                    scrollCommands.collect { cmd ->
                        val targetBlock = cmd.targetIndex.coerceIn(0, blocks.lastIndex)
                        val targetPage = pages.indexOfFirst { targetBlock in it }.coerceAtLeast(0)
                        if (cmd.animate && abs(pagerState.currentPage - targetPage) <= 2) {
                            pagerState.animateScrollToPage(targetPage)
                        } else {
                            pagerState.scrollToPage(targetPage)
                        }
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1
                ) { pageIdx ->
                    val range = pages.getOrNull(pageIdx) ?: IntRange.EMPTY
                    val pageBlocks = remember(blocks, range) {
                        if (range.isEmpty()) emptyList()
                        else blocks.subList(
                            range.first.coerceIn(0, blocks.size),
                            (range.last + 1).coerceIn(0, blocks.size)
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = 76.dp,
                            bottom = 112.dp,
                            start = 20.dp,
                            end = 20.dp
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(
                            (12f * fontScale).coerceIn(8f, 22f).dp
                        )
                    ) {
                        itemsIndexed(
                            items = pageBlocks,
                            key = { offset, _ -> range.first + offset },
                            contentType = { _, block -> block.javaClass.name }
                        ) { offset, block ->
                            val blockIdx = range.first + offset
                            val plainText = remember(block) { extractPlainTextFromBlock(block) }
                            val blockTapMod = if (plainText.isNotEmpty()) {
                                Modifier.pointerInput(blockIdx, plainText, isAnnotating) {
                                    detectTapGestures(
                                        onTap = {
                                            if (isAnnotating) {
                                                onRequestAnnotatePassage(blockIdx, plainText)
                                            } else {
                                                onToggleChrome()
                                            }
                                        },
                                        onLongPress = {
                                            onRequestAnnotatePassage(blockIdx, plainText)
                                        }
                                    )
                                }
                            } else {
                                Modifier
                            }
                            MarkdownBlockView(
                                block = block,
                                fontScale = fontScale,
                                palette = palette,
                                searchQuery = searchQuery,
                                isActiveMatchBlock = activeMatch?.pageIndex == blockIdx,
                                savedHighlights = highlightsByBlock[blockIdx].orEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 720.dp)
                                    .then(blockTapMod)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun extractPlainTextFromBlock(block: MarkdownEngine.MdBlock): String = when (block) {
    is MarkdownEngine.MdBlock.Heading -> block.text.trim()
    is MarkdownEngine.MdBlock.Paragraph -> block.text.trim()
    is MarkdownEngine.MdBlock.BulletItem -> block.text.trim()
    is MarkdownEngine.MdBlock.NumberedItem -> block.text.trim()
    is MarkdownEngine.MdBlock.Quote -> block.text.trim()
    is MarkdownEngine.MdBlock.CodeBlock -> block.code.trim()
    is MarkdownEngine.MdBlock.Table -> (block.headers + block.rows.flatten()).joinToString(" ").trim()
    MarkdownEngine.MdBlock.ThematicBreak -> ""
}

@Composable
private fun MarkdownBlockView(
    block: MarkdownEngine.MdBlock,
    fontScale: Float,
    palette: ReaderPalette,
    searchQuery: String,
    isActiveMatchBlock: Boolean,
    savedHighlights: List<DocumentHighlight>,
    modifier: Modifier = Modifier
) {
    val bodySp = (16.5f * fontScale).coerceIn(12f, 35f)
    val bodyLineHeightSp = bodySp * 1.6f

    val activeBorderModifier = if (isActiveMatchBlock && searchQuery.isNotBlank()) {
        Modifier
            .border(
                width = 1.dp,
                color = palette.accent.copy(alpha = 0.65f),
                shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 6.dp, vertical = 4.dp)
    } else {
        Modifier
    }

    when (block) {
        is MarkdownEngine.MdBlock.Heading -> {
            val baseSp = when (block.level) {
                1 -> 27f
                2 -> 22.5f
                3 -> 19.5f
                4 -> 17.5f
                5 -> 16f
                else -> 15f
            }
            val scaledSp = (baseSp * fontScale).coerceIn(14f, 52f)
            val topPad = when (block.level) {
                1 -> 12.dp
                2 -> 10.dp
                else -> 6.dp
            }
            val annotated = remember(block.text, searchQuery, palette.theme, isActiveMatchBlock, savedHighlights) {
                ReaderTextHighlighter.buildMarkdownAnnotatedText(
                    rawInline = block.text,
                    query = searchQuery,
                    palette = palette,
                    emphasizeFirstMatch = isActiveMatchBlock,
                    savedHighlights = savedHighlights
                )
            }

            Column(
                modifier = modifier
                    .padding(top = topPad)
                    .then(activeBorderModifier)
            ) {
                Text(
                    text = annotated,
                    softWrap = true,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontWeight = if (block.level <= 2) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = scaledSp.sp,
                        lineHeight = (scaledSp * 1.3f).sp,
                        letterSpacing = (-0.15).sp,
                        color = palette.primaryInk
                    )
                )
                if (block.level == 1) {
                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(thickness = 0.8.dp, color = palette.hairline)
                }
            }
        }

        is MarkdownEngine.MdBlock.Paragraph -> {
            val annotated = remember(block.text, searchQuery, palette.theme, isActiveMatchBlock, savedHighlights) {
                ReaderTextHighlighter.buildMarkdownAnnotatedText(
                    rawInline = block.text,
                    query = searchQuery,
                    palette = palette,
                    emphasizeFirstMatch = isActiveMatchBlock,
                    savedHighlights = savedHighlights
                )
            }

            Text(
                text = annotated,
                softWrap = true,
                modifier = modifier.then(activeBorderModifier),
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Normal,
                    fontSize = bodySp.sp,
                    lineHeight = bodyLineHeightSp.sp,
                    letterSpacing = 0.12.sp,
                    color = palette.primaryInk
                )
            )
        }

        is MarkdownEngine.MdBlock.BulletItem -> {
            val indentDp = ((block.indent / 2).coerceIn(0, 5) * 14).dp
            val bulletSymbol = when ((block.indent / 2) % 3) {
                0 -> "•"
                1 -> "◦"
                else -> "▪"
            }
            val annotated = remember(block.text, searchQuery, palette.theme, isActiveMatchBlock, savedHighlights) {
                ReaderTextHighlighter.buildMarkdownAnnotatedText(
                    rawInline = block.text,
                    query = searchQuery,
                    palette = palette,
                    emphasizeFirstMatch = isActiveMatchBlock,
                    savedHighlights = savedHighlights
                )
            }

            Row(
                modifier = modifier
                    .padding(start = indentDp)
                    .then(activeBorderModifier),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = "$bulletSymbol  ",
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = bodySp.sp,
                        lineHeight = bodyLineHeightSp.sp,
                        color = palette.accent
                    )
                )
                Text(
                    text = annotated,
                    softWrap = true,
                    modifier = Modifier.weight(1f),
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = bodySp.sp,
                        lineHeight = bodyLineHeightSp.sp,
                        color = palette.primaryInk
                    )
                )
            }
        }

        is MarkdownEngine.MdBlock.NumberedItem -> {
            val annotated = remember(block.text, searchQuery, palette.theme, isActiveMatchBlock, savedHighlights) {
                ReaderTextHighlighter.buildMarkdownAnnotatedText(
                    rawInline = block.text,
                    query = searchQuery,
                    palette = palette,
                    emphasizeFirstMatch = isActiveMatchBlock,
                    savedHighlights = savedHighlights
                )
            }

            Row(
                modifier = modifier.then(activeBorderModifier),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = "${block.number}. ",
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                        fontSize = bodySp.sp,
                        lineHeight = bodyLineHeightSp.sp,
                        color = palette.accent
                    )
                )
                Text(
                    text = annotated,
                    softWrap = true,
                    modifier = Modifier.weight(1f),
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = bodySp.sp,
                        lineHeight = bodyLineHeightSp.sp,
                        color = palette.primaryInk
                    )
                )
            }
        }

        is MarkdownEngine.MdBlock.Quote -> {
            val annotated = remember(block.text, searchQuery, palette.theme, isActiveMatchBlock, savedHighlights) {
                ReaderTextHighlighter.buildMarkdownAnnotatedText(
                    rawInline = block.text,
                    query = searchQuery,
                    palette = palette,
                    emphasizeFirstMatch = isActiveMatchBlock,
                    savedHighlights = savedHighlights
                )
            }

            Row(
                modifier = modifier
                    .height(IntrinsicSize.Min)
                    .background(
                        color = palette.elevatedSurface.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp)
                    )
                    .then(activeBorderModifier)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(palette.quoteBar)
                )
                Text(
                    text = annotated,
                    softWrap = true,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        fontSize = bodySp.sp,
                        lineHeight = bodyLineHeightSp.sp,
                        color = palette.secondaryInk
                    )
                )
            }
        }

        is MarkdownEngine.MdBlock.CodeBlock -> {
            val codeSp = (13.5f * fontScale).coerceIn(10.5f, 28f)
            val annotated = remember(block.code, searchQuery, palette.theme, isActiveMatchBlock, savedHighlights) {
                ReaderTextHighlighter.buildHighlightedPlainText(
                    text = block.code,
                    query = searchQuery,
                    palette = palette,
                    emphasizeFirstMatch = isActiveMatchBlock,
                    savedHighlights = savedHighlights
                )
            }

            Surface(
                modifier = modifier.then(activeBorderModifier),
                shape = RoundedCornerShape(8.dp),
                color = palette.codeBackground,
                border = BorderStroke(1.dp, palette.hairline)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    if (!block.language.isNullOrBlank()) {
                        Text(
                            text = block.language.uppercase(),
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                letterSpacing = 0.9.sp,
                                color = palette.secondaryInk
                            )
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    // Soft-wrapped monospace so A-/A+ scales cleanly with zero clipped code
                    Text(
                        text = annotated,
                        softWrap = true,
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = codeSp.sp,
                            lineHeight = (codeSp * 1.48f).sp,
                            color = palette.primaryInk
                        )
                    )
                }
            }
        }

        is MarkdownEngine.MdBlock.Table -> {
            MarkdownTableBlock(
                table = block,
                fontScale = fontScale,
                palette = palette,
                searchQuery = searchQuery,
                isActiveMatchBlock = isActiveMatchBlock,
                modifier = modifier.then(activeBorderModifier)
            )
        }

        MarkdownEngine.MdBlock.ThematicBreak -> {
            Box(
                modifier = modifier.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                HorizontalDivider(thickness = 1.dp, color = palette.hairline)
            }
        }
    }
}

@Composable
private fun MarkdownTableBlock(
    table: MarkdownEngine.MdBlock.Table,
    fontScale: Float,
    palette: ReaderPalette,
    searchQuery: String,
    isActiveMatchBlock: Boolean,
    modifier: Modifier = Modifier
) {
    val colCount = maxOf(
        table.headers.size,
        table.rows.maxOfOrNull { it.size } ?: 0
    ).coerceAtLeast(1)

    val cellSp = (14f * fontScale).coerceIn(11f, 28f)
    // For narrow 2-3 column tables, fill width with word-wrapping; for wide 4+ col tables,
    // allow gentle horizontal scroll only when needed while word-wrapping within each column.
    val useEqualWeights = colCount <= 3 && fontScale <= 1.45f

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = palette.pageBackground,
        border = BorderStroke(1.dp, palette.hairline)
    ) {
        val tableContainerModifier = if (useEqualWeights) {
            Modifier.fillMaxWidth()
        } else {
            Modifier.horizontalScroll(rememberScrollState())
        }

        Column(modifier = tableContainerModifier) {
            // Header row
            Row(
                modifier = Modifier
                    .background(palette.elevatedSurface)
                    .height(IntrinsicSize.Min)
            ) {
                for (c in 0 until colCount) {
                    val headerText = table.headers.getOrElse(c) { "" }
                    val annotated = remember(headerText, searchQuery, palette.theme) {
                        ReaderTextHighlighter.buildMarkdownAnnotatedText(
                            rawInline = headerText,
                            query = searchQuery,
                            palette = palette,
                            emphasizeFirstMatch = isActiveMatchBlock
                        )
                    }
                    val cellMod = if (useEqualWeights) {
                        Modifier.weight(1f)
                    } else {
                        Modifier.width((136f * fontScale.coerceAtMost(1.35f)).dp)
                    }
                    Box(
                        modifier = cellMod
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = annotated,
                            softWrap = true,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = cellSp.sp,
                                lineHeight = (cellSp * 1.38f).sp,
                                color = palette.primaryInk
                            )
                        )
                    }
                }
            }

            // Data rows
            table.rows.forEach { row ->
                HorizontalDivider(thickness = 0.75.dp, color = palette.hairline)
                Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                    for (c in 0 until colCount) {
                        val cellText = row.getOrElse(c) { "" }
                        val annotated = remember(cellText, searchQuery, palette.theme) {
                            ReaderTextHighlighter.buildMarkdownAnnotatedText(
                                rawInline = cellText,
                                query = searchQuery,
                                palette = palette,
                                emphasizeFirstMatch = isActiveMatchBlock
                            )
                        }
                        val cellMod = if (useEqualWeights) {
                            Modifier.weight(1f)
                        } else {
                            Modifier.width((136f * fontScale.coerceAtMost(1.35f)).dp)
                        }
                        Box(
                            modifier = cellMod
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = annotated,
                                softWrap = true,
                                style = TextStyle(
                                    fontFamily = FontFamily.Serif,
                                    fontSize = cellSp.sp,
                                    lineHeight = (cellSp * 1.42f).sp,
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

@Composable
private fun EmptyMarkdownCard(
    palette: ReaderPalette,
    strings: ReaderStrings,
    onStartEditing: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.widthIn(max = 420.dp),
        shape = RoundedCornerShape(12.dp),
        color = palette.elevatedSurface,
        border = BorderStroke(1.dp, palette.hairline)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Outlined.EditNote,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = strings.emptyMarkdownNotice,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = palette.secondaryInk
                )
            )
            OutlinedButton(
                onClick = onStartEditing,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, palette.accent),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.accent)
            ) {
                Text(text = strings.editMarkdown)
            }
        }
    }
}

/**
 * Full-screen distraction-free Markdown Quick Editor themed in the active [ReaderPalette].
 */
@Composable
fun MarkdownQuickEditorOverlay(
    documentTitle: String,
    initialContent: String,
    fontScale: Float,
    isSaving: Boolean,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onSave: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draftText by rememberSaveable(initialContent) { mutableStateOf(initialContent) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    val hasUnsavedChanges = draftText != initialContent

    val handleCloseAttempt = {
        if (hasUnsavedChanges && !isSaving) {
            showDiscardConfirm = true
        } else if (!isSaving) {
            onCancel()
        }
    }

    BackHandler(onBack = handleCloseAttempt)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.pageBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Sleek editorial editor top bar
        Surface(
            color = palette.chromeBackground,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = handleCloseAttempt,
                        enabled = !isSaving
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = strings.cancelAction,
                            tint = palette.primaryInk
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = strings.editMarkdownTitle,
                            style = TextStyle(
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Medium,
                                fontSize = 16.sp,
                                color = palette.primaryInk
                            )
                        )
                        val lineCount = remember(draftText) {
                            if (draftText.isEmpty()) 1 else draftText.count { it == '\n' } + 1
                        }
                        Text(
                            text = "$documentTitle • ${
                                strings.charactersAndLines(draftText.length, lineCount)
                            }",
                            maxLines = 1,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 11.sp,
                                color = palette.secondaryInk
                            )
                        )
                    }

                    TextButton(
                        onClick = handleCloseAttempt,
                        enabled = !isSaving
                    ) {
                        Text(
                            text = strings.cancelAction,
                            color = palette.secondaryInk
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    Button(
                        onClick = { onSave(draftText) },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent
                        )
                    ) {
                        Text(
                            text = if (isSaving) strings.savingLabel else strings.saveAction,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.5.sp
                            )
                        )
                    }
                }
                HorizontalDivider(thickness = 0.8.dp, color = palette.hairline)
            }
        }

        val editorSp = (15f * fontScale).coerceIn(12f, 26f)
        val scrollState = rememberScrollState()

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            BasicTextField(
                value = draftText,
                onValueChange = { draftText = it },
                enabled = !isSaving,
                cursorBrush = SolidColor(palette.accent),
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = editorSp.sp,
                    lineHeight = (editorSp * 1.55f).sp,
                    color = palette.primaryInk
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            )
        }
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            containerColor = palette.elevatedSurface,
            titleContentColor = palette.primaryInk,
            textContentColor = palette.secondaryInk,
            title = {
                Text(
                    text = strings.discardChangesTitle,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Medium,
                        fontSize = 19.sp
                    )
                )
            },
            text = {
                Text(text = strings.discardChangesBody)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardConfirm = false
                        onCancel()
                    }
                ) {
                    Text(text = strings.discardAction, color = palette.errorColor)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) {
                    Text(text = strings.keepEditingAction, color = palette.accent)
                }
            }
        )
    }
}

/**
 * Splits Markdown blocks into balanced book-flip pages (~8 blocks per page or breaking cleanly
 * before H1/H2 headings once a page has content).
 */
private fun chunkMarkdownBlocksIntoPages(blocks: List<MarkdownEngine.MdBlock>): List<IntRange> {
    if (blocks.isEmpty()) return listOf(0..0)
    val pages = ArrayList<IntRange>()
    var pageStart = 0
    var countInPage = 0

    for (idx in blocks.indices) {
        val block = blocks[idx]
        val isMajorHeading = block is MarkdownEngine.MdBlock.Heading && block.level <= 2
        if (countInPage > 0 && ((isMajorHeading && countInPage >= 3) || countInPage >= 9)) {
            pages.add(pageStart until idx)
            pageStart = idx
            countInPage = 0
        }
        countInPage++
    }
    if (pageStart <= blocks.lastIndex) {
        pages.add(pageStart..blocks.lastIndex)
    }
    return pages
}
