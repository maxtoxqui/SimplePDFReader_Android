package com.simpleopen.reader.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simpleopen.reader.domain.model.DocumentHighlight
import com.simpleopen.reader.domain.model.ScrollMode
import com.simpleopen.reader.domain.model.SearchMatch
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(FlowPreview::class)
@Composable
fun PdfReflowView(
    pageCount: Int,
    initialPage: Int,
    scrollMode: ScrollMode,
    fontScale: Float,
    palette: ReaderPalette,
    strings: ReaderStrings,
    searchQuery: String,
    activeMatch: SearchMatch?,
    highlights: List<DocumentHighlight>,
    annotationToolMode: AnnotationToolMode,
    scrollCommands: SharedFlow<ScrollJumpCommand>,
    extractPageText: suspend (Int) -> String,
    onPageChanged: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    onSwitchToOriginalLayout: () -> Unit,
    onRequestAnnotatePassage: (Int, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val safePageCount = pageCount.coerceAtLeast(1)
    val clampedInitial = initialPage.coerceIn(0, safePageCount - 1)
    val highlightsByPage = remember(highlights) { highlights.groupBy { it.pageIndex } }
    val isAnnotating = annotationToolMode != AnnotationToolMode.NONE

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.pageBackground)
            .pointerInput(isAnnotating) {
                detectTapGestures(onTap = { if (!isAnnotating) onToggleChrome() })
            }
    ) {
        when (scrollMode) {
            ScrollMode.VERTICAL_CONTINUOUS -> {
                val listState = rememberLazyListState(initialFirstVisibleItemIndex = clampedInitial)

                LaunchedEffect(listState, safePageCount) {
                    snapshotFlow {
                        val layoutInfo = listState.layoutInfo
                        val visible = layoutInfo.visibleItemsInfo
                        if (visible.isEmpty()) {
                            listState.firstVisibleItemIndex
                        } else {
                            val viewportCenter =
                                (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                            visible.minByOrNull { item ->
                                val itemCenter = item.offset + item.size / 2
                                kotlin.math.abs(itemCenter - viewportCenter)
                            }?.index ?: listState.firstVisibleItemIndex
                        }
                    }
                        .distinctUntilChanged()
                        .debounce(150L)
                        .collect { page ->
                            onPageChanged(page.coerceIn(0, safePageCount - 1))
                        }
                }

                LaunchedEffect(scrollCommands, safePageCount) {
                    scrollCommands.collect { cmd ->
                        val target = cmd.targetIndex.coerceIn(0, safePageCount - 1)
                        if (cmd.animate && kotlin.math.abs(listState.firstVisibleItemIndex - target) <= 4) {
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
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    items(
                        count = safePageCount,
                        key = { index -> index }
                    ) { pageIndex ->
                        ReflowPageBlock(
                            pageIndex = pageIndex,
                            pageCount = safePageCount,
                            fontScale = fontScale,
                            palette = palette,
                            strings = strings,
                            searchQuery = searchQuery,
                            isCurrentMatchPage = activeMatch?.pageIndex == pageIndex,
                            pageHighlights = highlightsByPage[pageIndex].orEmpty(),
                            isAnnotating = isAnnotating,
                            extractPageText = extractPageText,
                            onToggleChrome = onToggleChrome,
                            onSwitchToOriginalLayout = onSwitchToOriginalLayout,
                            onRequestAnnotatePassage = { text ->
                                onRequestAnnotatePassage(pageIndex, text)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 700.dp)
                        )
                    }
                }
            }

            ScrollMode.HORIZONTAL_PAGER -> {
                val pagerState = rememberPagerState(
                    initialPage = clampedInitial,
                    pageCount = { safePageCount }
                )

                LaunchedEffect(pagerState) {
                    snapshotFlow { pagerState.currentPage }
                        .distinctUntilChanged()
                        .collect { page ->
                            onPageChanged(page.coerceIn(0, safePageCount - 1))
                        }
                }

                LaunchedEffect(scrollCommands, safePageCount) {
                    scrollCommands.collect { cmd ->
                        val target = cmd.targetIndex.coerceIn(0, safePageCount - 1)
                        if (cmd.animate && kotlin.math.abs(pagerState.currentPage - target) <= 2) {
                            pagerState.animateScrollToPage(target)
                        } else {
                            pagerState.scrollToPage(target)
                        }
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1
                ) { pageIndex ->
                    val pageScroll = rememberScrollState()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(pageScroll)
                            .padding(
                                top = 76.dp,
                                bottom = 112.dp,
                                start = 20.dp,
                                end = 20.dp
                            ),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        ReflowPageBlock(
                            pageIndex = pageIndex,
                            pageCount = safePageCount,
                            fontScale = fontScale,
                            palette = palette,
                            strings = strings,
                            searchQuery = searchQuery,
                            isCurrentMatchPage = activeMatch?.pageIndex == pageIndex,
                            pageHighlights = highlightsByPage[pageIndex].orEmpty(),
                            isAnnotating = isAnnotating,
                            extractPageText = extractPageText,
                            onToggleChrome = onToggleChrome,
                            onSwitchToOriginalLayout = onSwitchToOriginalLayout,
                            onRequestAnnotatePassage = { text ->
                                onRequestAnnotatePassage(pageIndex, text)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 700.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReflowPageBlock(
    pageIndex: Int,
    pageCount: Int,
    fontScale: Float,
    palette: ReaderPalette,
    strings: ReaderStrings,
    searchQuery: String,
    isCurrentMatchPage: Boolean,
    pageHighlights: List<DocumentHighlight>,
    isAnnotating: Boolean,
    extractPageText: suspend (Int) -> String,
    onToggleChrome: () -> Unit,
    onSwitchToOriginalLayout: () -> Unit,
    onRequestAnnotatePassage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var isLoading by remember(pageIndex) { mutableStateOf(true) }
    var rawText by remember(pageIndex) { mutableStateOf("") }

    LaunchedEffect(pageIndex) {
        isLoading = true
        rawText = runCatching { extractPageText(pageIndex) }.getOrDefault("")
        isLoading = false
    }

    val paragraphs = remember(rawText) {
        formatExtractedPdfParagraphs(rawText)
    }

    Column(modifier = modifier) {
        // Editorial folio header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.pageOfTotal(pageIndex + 1, pageCount),
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    color = palette.secondaryInk
                )
            )
            Text(
                text = strings.reflowBadge,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 1.0.sp,
                    color = palette.accent
                )
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(thickness = 0.8.dp, color = palette.hairline)
        Spacer(modifier = Modifier.height(18.dp))

        when {
            isLoading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = palette.accent
                    )
                    Text(
                        text = strings.extractingText,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 14.sp,
                            color = palette.secondaryInk
                        )
                    )
                }
            }

            paragraphs.isEmpty() -> {
                ScannedPageFallbackCard(
                    palette = palette,
                    strings = strings,
                    onSwitchToOriginalLayout = onSwitchToOriginalLayout
                )
            }

            else -> {
                val bodySizeSp = (17f * fontScale).coerceIn(12f, 36f)
                val lineHeightSp = bodySizeSp * 1.62f

                Column(
                    verticalArrangement = Arrangement.spacedBy((12f * fontScale).coerceIn(10f, 24f).dp)
                ) {
                    paragraphs.forEachIndexed { idx, paragraph ->
                        val annotated = remember(
                            paragraph,
                            searchQuery,
                            palette.theme,
                            isCurrentMatchPage,
                            pageHighlights,
                            idx
                        ) {
                            ReaderTextHighlighter.buildHighlightedPlainText(
                                text = paragraph,
                                query = searchQuery,
                                palette = palette,
                                emphasizeFirstMatch = isCurrentMatchPage,
                                savedHighlights = pageHighlights
                            )
                        }

                        Text(
                            text = annotated,
                            softWrap = true,
                            modifier = Modifier.pointerInput(pageIndex, idx, paragraph, isAnnotating) {
                                detectTapGestures(
                                    onTap = {
                                        if (isAnnotating) {
                                            onRequestAnnotatePassage(paragraph)
                                        } else {
                                            onToggleChrome()
                                        }
                                    },
                                    onLongPress = {
                                        onRequestAnnotatePassage(paragraph)
                                    }
                                )
                            },
                            style = TextStyle(
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Normal,
                                fontSize = bodySizeSp.sp,
                                lineHeight = lineHeightSp.sp,
                                letterSpacing = 0.12.sp,
                                color = palette.primaryInk
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannedPageFallbackCard(
    palette: ReaderPalette,
    strings: ReaderStrings,
    onSwitchToOriginalLayout: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = palette.elevatedSurface,
        border = BorderStroke(1.dp, palette.hairline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ImageSearch,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = strings.scannedPageTitle,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Medium,
                        fontSize = 17.sp,
                        color = palette.primaryInk
                    )
                )
            }

            Text(
                text = strings.scannedPageNotice,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = palette.secondaryInk
                )
            )

            OutlinedButton(
                onClick = onSwitchToOriginalLayout,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, palette.accent),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = palette.accent
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = strings.originalPdfLayout,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp
                    )
                )
            }
        }
    }
}

/**
 * Normalizes PDFTextStripper raw lines into clean editorial paragraphs so reflowed text wraps
 * naturally across narrow phone viewports without jagged mid-sentence line breaks.
 */
private fun formatExtractedPdfParagraphs(raw: String): List<String> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return emptyList()

    val lines = trimmed.replace("\r\n", "\n").replace('\r', '\n').lines()
    val paragraphs = ArrayList<String>()
    val current = StringBuilder()

    for (rawLine in lines) {
        val line = rawLine.trim()
        if (line.isEmpty()) {
            if (current.isNotEmpty()) {
                paragraphs.add(current.toString().trim())
                current.setLength(0)
            }
            continue
        }

        val startsLikeListItem = line.startsWith("•") ||
            line.startsWith("- ") ||
            line.startsWith("* ") ||
            line.matches(Regex("^\\d+[.)]\\s+.*"))

        if (startsLikeListItem && current.isNotEmpty()) {
            paragraphs.add(current.toString().trim())
            current.setLength(0)
        }

        if (current.isEmpty()) {
            current.append(line)
        } else if (current.endsWith("-") && line.firstOrNull()?.isLowerCase() == true) {
            // Rejoin soft-hyphenated words split across PDF lines
            current.setLength(current.length - 1)
            current.append(line)
        } else {
            current.append(' ').append(line)
        }

        // Flush natural sentence-ending lines that look like standalone headings or short lines
        if (line.length < 48 && (line.endsWith('.') || line.endsWith(':'))) {
            paragraphs.add(current.toString().trim())
            current.setLength(0)
        }
    }

    if (current.isNotEmpty()) {
        paragraphs.add(current.toString().trim())
    }

    return paragraphs.filter { it.isNotBlank() }
}
