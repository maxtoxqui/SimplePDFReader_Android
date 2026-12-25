package com.simpleopen.reader.ui.reader

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simpleopen.reader.domain.model.AnnotationColor
import com.simpleopen.reader.domain.model.DocumentComment
import com.simpleopen.reader.domain.model.DocumentFlag
import com.simpleopen.reader.domain.model.DocumentHighlight
import com.simpleopen.reader.domain.model.FitMode
import com.simpleopen.reader.domain.model.HighlightKind
import com.simpleopen.reader.domain.model.NormalizedPoint
import com.simpleopen.reader.domain.model.NormalizedRect
import com.simpleopen.reader.domain.model.PdfWordBox
import com.simpleopen.reader.domain.model.ScrollMode
import com.simpleopen.reader.domain.model.SearchMatch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
@Composable
fun PdfReaderCanvas(
    pageCount: Int,
    currentPage: Int,
    zoomScale: Float,
    fitMode: FitMode,
    scrollMode: ScrollMode,
    horizontalLock: Boolean,
    lockedPanXRatio: Float,
    stretchZoomToScreen: Boolean,
    isChromeVisible: Boolean,
    palette: ReaderPalette,
    strings: ReaderStrings,
    searchQuery: String,
    searchMatches: List<SearchMatch>,
    currentMatchIndex: Int,
    highlights: List<DocumentHighlight>,
    flags: List<DocumentFlag>,
    comments: List<DocumentComment>,
    annotationToolMode: AnnotationToolMode,
    activeHighlightColor: AnnotationColor,
    scrollCommands: SharedFlow<ScrollJumpCommand>,
    getPageAspectRatio: (Int) -> Float,
    renderPdfPage: suspend (Int, Int, Boolean) -> Bitmap?,
    getPageWordBoxes: suspend (Int) -> List<PdfWordBox>,
    onPageChanged: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    onGestureZoomChanged: (Float) -> Unit,
    onDoubleTapZoom: () -> Unit,
    onPanXRatioChanged: (Float) -> Unit,
    onPreviousMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onOpenMatchList: () -> Unit,
    onStepPage: (Int) -> Unit,
    onAddWordHighlight: (Int, String, List<NormalizedRect>) -> Unit,
    onAddFreehandHighlight: (Int, List<NormalizedPoint>, Float) -> Unit,
    onTapHighlight: (DocumentHighlight) -> Unit,
    onTapPageAnnotationsBadge: (DocumentDrawerTab) -> Unit,
    onScannedPageNoText: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safePageCount = pageCount.coerceAtLeast(1)
    val clampedInitialPage = currentPage.coerceIn(0, safePageCount - 1)
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val flingDecay = rememberSplineBasedDecay<Float>()

    val highlightsByPage = remember(highlights) { highlights.groupBy { it.pageIndex } }
    val flagsByPage = remember(flags) { flags.groupBy { it.pageIndex } }
    val commentsByPage = remember(comments) { comments.groupBy { it.pageIndex } }
    val isAnnotating = annotationToolMode != AnnotationToolMode.NONE

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBackground)
            .clipToBounds()
    ) {
        val viewportWidthDp = maxWidth
        val viewportHeightDp = maxHeight
        val viewportWidthPx = with(density) { viewportWidthDp.toPx() }.coerceAtLeast(1f)
        val viewportHeightPx = with(density) { viewportHeightDp.toPx() }.coerceAtLeast(1f)

        // Horizontal margin around page at 1.0x Fit Width for crisp stationery framing
        val sidePaddingPx = with(density) { 10.dp.toPx() }
        val fitWidthBasePx = (viewportWidthPx - sidePaddingPx * 2f).coerceAtLeast(120f)

        // Compute max horizontal pan excursion for the current zoom level (0 when Stretch Zoom keeps width inside screen)
        val scaledContentWidthPx = if (stretchZoomToScreen) fitWidthBasePx else fitWidthBasePx * zoomScale
        val maxPanXPx = ((scaledContentWidthPx - viewportWidthPx) / 2f).coerceAtLeast(0f)

        // Live horizontal pan offset in pixels; synchronized with lockedPanXRatio when locked
        var panOffsetXPx by remember { mutableFloatStateOf(0f) }

        LaunchedEffect(maxPanXPx, horizontalLock, lockedPanXRatio, stretchZoomToScreen) {
            panOffsetXPx = if (stretchZoomToScreen || maxPanXPx <= 0.5f) {
                0f
            } else if (horizontalLock) {
                (lockedPanXRatio.coerceIn(-1f, 1f) * maxPanXPx)
            } else {
                panOffsetXPx.coerceIn(-maxPanXPx, maxPanXPx)
            }
        }

        val currentZoomState by rememberUpdatedState(zoomScale)
        val currentMaxPanXState by rememberUpdatedState(maxPanXPx)
        val currentHorizontalLockState by rememberUpdatedState(horizontalLock)
        val currentStretchZoomState by rememberUpdatedState(stretchZoomToScreen)

        when (scrollMode) {
            ScrollMode.VERTICAL_CONTINUOUS -> {
                val listState = rememberLazyListState(
                    initialFirstVisibleItemIndex = clampedInitialPage
                )

                // Report active page nearest viewport center (debounced so fast scrolling stays smooth)
                LaunchedEffect(listState, safePageCount) {
                    snapshotFlow {
                        resolveCenteredItemIndex(listState)
                    }
                        .distinctUntilChanged()
                        .debounce(150L)
                        .collect { page ->
                            onPageChanged(page.coerceIn(0, safePageCount - 1))
                        }
                }

                // Respond to Go-to-Page, Search jumps, Scrubber, and initial restore
                LaunchedEffect(scrollCommands, safePageCount) {
                    scrollCommands.collect { cmd ->
                        val target = cmd.targetIndex.coerceIn(0, safePageCount - 1)
                        if (cmd.animate && abs(listState.firstVisibleItemIndex - target) <= 4) {
                            listState.animateScrollToItem(target)
                        } else {
                            listState.scrollToItem(target)
                        }
                    }
                }

                val isAnnotatingState by rememberUpdatedState(isAnnotating)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = {
                                    if (!isAnnotatingState) onToggleChrome()
                                },
                                onDoubleTap = { tapOffset ->
                                    if (isAnnotatingState) return@detectTapGestures
                                    val zoomingIn = abs(currentZoomState - 1.0f) <= 0.08f
                                    onDoubleTapZoom()
                                    if (zoomingIn && !currentHorizontalLockState) {
                                        val futureMaxPan =
                                            ((fitWidthBasePx * 2.0f - viewportWidthPx) / 2f).coerceAtLeast(1f)
                                        val desiredShift = (viewportWidthPx / 2f - tapOffset.x)
                                            .coerceIn(-futureMaxPan, futureMaxPan)
                                        panOffsetXPx = desiredShift
                                        onPanXRatioChanged((desiredShift / futureMaxPan).coerceIn(-1f, 1f))
                                    } else if (!zoomingIn && !currentHorizontalLockState) {
                                        panOffsetXPx = 0f
                                        onPanXRatioChanged(0f)
                                    }
                                }
                            )
                        }
                        .pointerInput(fitWidthBasePx, viewportWidthPx) {
                            val touchSlop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var wasMultiTouch = false
                                var isDragging2D = false
                                var panAccum = Offset.Zero
                                var zoomAccum = 1f
                                val velocityTracker = VelocityTracker()

                                do {
                                    val event = awaitPointerEvent()
                                    val canceled = event.changes.any { it.isConsumed }
                                    val pressedCount = event.changes.count { it.pressed }

                                    if (pressedCount >= 2) {
                                        wasMultiTouch = true
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        val centroid = event.calculateCentroid(useCurrent = false)
                                        val centroidSize =
                                            event.calculateCentroidSize(useCurrent = false)

                                        zoomAccum *= zoomChange
                                        panAccum += panChange

                                        val zoomMotion = abs(1f - zoomAccum) * centroidSize
                                        if (zoomMotion > touchSlop || panAccum.getDistance() > touchSlop) {
                                            val oldZoom = currentZoomState
                                            val newZoom = (oldZoom * zoomChange).coerceIn(1.0f, 4.0f)
                                            val effectiveFactor = if (oldZoom > 0f) newZoom / oldZoom else 1f

                                            if (abs(newZoom - oldZoom) > 0.001f) {
                                                onGestureZoomChanged(newZoom)

                                                // Anchor vertical scroll under pinch centroid
                                                if (centroid != Offset.Unspecified) {
                                                    val anchorIdx = listState.firstVisibleItemIndex
                                                    val oldOffset = listState.firstVisibleItemScrollOffset
                                                    val docY = oldOffset + centroid.y
                                                    val newOffset =
                                                        (docY * effectiveFactor - centroid.y - panChange.y)
                                                            .roundToInt()
                                                            .coerceAtLeast(0)
                                                    scope.launch {
                                                        listState.scrollToItem(anchorIdx, newOffset)
                                                    }
                                                }
                                            } else if (abs(panChange.y) > 0.5f) {
                                                listState.dispatchRawDelta(-panChange.y)
                                            }

                                            val newMaxPanX =
                                                ((fitWidthBasePx * newZoom - viewportWidthPx) / 2f)
                                                    .coerceAtLeast(0f)
                                            if (!currentHorizontalLockState && newMaxPanX > 0.5f) {
                                                val centerOffset = if (centroid != Offset.Unspecified) {
                                                    centroid.x - viewportWidthPx / 2f
                                                } else {
                                                    0f
                                                }
                                                val adjustedPanX =
                                                    ((panOffsetXPx - centerOffset) * effectiveFactor +
                                                        centerOffset + panChange.x)
                                                        .coerceIn(-newMaxPanX, newMaxPanX)
                                                panOffsetXPx = adjustedPanX
                                                onPanXRatioChanged(
                                                    (adjustedPanX / newMaxPanX).coerceIn(-1f, 1f)
                                                )
                                            }

                                            event.changes.forEach { change ->
                                                if (change.positionChanged()) change.consume()
                                            }
                                        }
                                    } else if (pressedCount == 1 && wasMultiTouch) {
                                        // Consume trailing single-finger lift after a pinch gesture
                                        event.changes.forEach { change ->
                                            if (change.positionChanged()) change.consume()
                                        }
                                    } else if (
                                        pressedCount == 1 &&
                                        !canceled &&
                                        !isAnnotatingState &&
                                        currentZoomState > 1.01f &&
                                        !currentHorizontalLockState &&
                                        currentMaxPanXState > 0.5f
                                    ) {
                                        // 2D panning when zoomed in & unlocked (with vertical fling inertia)
                                        val pointerChange = event.changes.firstOrNull { it.pressed }
                                        val panChange = event.calculatePan()
                                        panAccum += panChange

                                        if (!isDragging2D && panAccum.getDistance() > touchSlop) {
                                            isDragging2D = true
                                        }

                                        if (isDragging2D) {
                                            if (pointerChange != null) {
                                                velocityTracker.addPosition(
                                                    pointerChange.uptimeMillis,
                                                    pointerChange.position
                                                )
                                            }
                                            val maxX = currentMaxPanXState
                                            val updatedX = (panOffsetXPx + panChange.x)
                                                .coerceIn(-maxX, maxX)
                                            panOffsetXPx = updatedX
                                            onPanXRatioChanged((updatedX / maxX).coerceIn(-1f, 1f))

                                            if (abs(panChange.y) > 0.1f) {
                                                listState.dispatchRawDelta(-panChange.y)
                                            }

                                            event.changes.forEach { change ->
                                                if (change.positionChanged()) change.consume()
                                            }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })

                                if (isDragging2D && !wasMultiTouch) {
                                    val velocityY = velocityTracker.calculateVelocity().y
                                    if (abs(velocityY) > 120f) {
                                        scope.launch {
                                            var lastVal = 0f
                                            listState.scroll {
                                                AnimationState(0f, -velocityY).animateDecay(flingDecay) {
                                                    val delta = value - lastVal
                                                    lastVal = value
                                                    val consumed = scrollBy(delta)
                                                    if (abs(delta - consumed) > 0.5f) {
                                                        cancelAnimation()
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = !isAnnotating,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = 64.dp,
                            bottom = 104.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        items(
                            count = safePageCount,
                            key = { index -> index }
                        ) { pageIndex ->
                            val initialAspect = remember(pageIndex) {
                                getPageAspectRatio(pageIndex)
                            }
                            var measuredAspect by remember(pageIndex) {
                                mutableFloatStateOf(initialAspect)
                            }

                            val baseWidthPx = remember(
                                fitMode,
                                fitWidthBasePx,
                                viewportHeightPx,
                                measuredAspect
                            ) {
                                when (fitMode) {
                                    FitMode.FIT_PAGE -> minOf(
                                        fitWidthBasePx,
                                        (viewportHeightPx * 0.80f) * measuredAspect
                                    ).coerceAtLeast(120f)

                                    FitMode.FIT_WIDTH, FitMode.CUSTOM -> fitWidthBasePx
                                }
                            }

                            val displayWidthPx = baseWidthPx * zoomScale
                            val displayHeightPx = (displayWidthPx / measuredAspect).coerceAtLeast(120f)
                            val displayWidthDp: Dp = with(density) { displayWidthPx.toDp() }
                            val displayHeightDp: Dp = with(density) { displayHeightPx.toDp() }
                            val fastRenderBaseWidthPx = viewportWidthPx
                                .roundToInt()
                                .coerceIn(480, 1152)

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(displayHeightDp),
                                contentAlignment = Alignment.Center
                            ) {
                                val sizeModifier = if (stretchZoomToScreen) {
                                    Modifier
                                        .width(displayWidthDp)
                                        .height(displayHeightDp)
                                } else {
                                    Modifier
                                        .requiredWidth(displayWidthDp)
                                        .requiredHeight(displayHeightDp)
                                        .graphicsLayer {
                                            translationX = panOffsetXPx
                                        }
                                }

                                PdfRenderedPageItem(
                                    pageIndex = pageIndex,
                                    renderBaseWidthPx = fastRenderBaseWidthPx,
                                    zoomScale = zoomScale,
                                    stretchToBounds = stretchZoomToScreen,
                                    palette = palette,
                                    strings = strings,
                                    pageHighlights = highlightsByPage[pageIndex].orEmpty(),
                                    pageFlags = flagsByPage[pageIndex].orEmpty(),
                                    pageComments = commentsByPage[pageIndex].orEmpty(),
                                    annotationToolMode = annotationToolMode,
                                    activeHighlightColor = activeHighlightColor,
                                    renderPdfPage = renderPdfPage,
                                    getPageWordBoxes = getPageWordBoxes,
                                    onExactAspectRatio = { exact ->
                                        if (abs(exact - measuredAspect) > 0.01f) {
                                            measuredAspect = exact
                                        }
                                    },
                                    onAddWordHighlight = { quoted, rects ->
                                        onAddWordHighlight(pageIndex, quoted, rects)
                                    },
                                    onAddFreehandHighlight = { path, strokeRatio ->
                                        onAddFreehandHighlight(pageIndex, path, strokeRatio)
                                    },
                                    onTapHighlight = onTapHighlight,
                                    onTapPageAnnotationsBadge = onTapPageAnnotationsBadge,
                                    onToggleChrome = onToggleChrome,
                                    onDoubleTapZoom = onDoubleTapZoom,
                                    onScannedPageNoText = onScannedPageNoText,
                                    modifier = sizeModifier
                                )
                            }
                        }
                    }
                }
            }

            ScrollMode.HORIZONTAL_PAGER -> {
                val pagerState = rememberPagerState(
                    initialPage = clampedInitialPage,
                    pageCount = { safePageCount }
                )

                var pagerPanYPx by remember { mutableFloatStateOf(0f) }

                LaunchedEffect(pagerState) {
                    snapshotFlow { pagerState.currentPage }
                        .distinctUntilChanged()
                        .collect { page ->
                            pagerPanYPx = 0f
                            onPageChanged(page.coerceIn(0, safePageCount - 1))
                        }
                }

                LaunchedEffect(zoomScale) {
                    if (zoomScale <= 1.01f) {
                        pagerPanYPx = 0f
                    }
                }

                LaunchedEffect(scrollCommands, safePageCount) {
                    scrollCommands.collect { cmd ->
                        val target = cmd.targetIndex.coerceIn(0, safePageCount - 1)
                        pagerPanYPx = 0f
                        if (cmd.animate && abs(pagerState.currentPage - target) <= 2) {
                            pagerState.animateScrollToPage(target)
                        } else {
                            pagerState.scrollToPage(target)
                        }
                    }
                }

                val isAnnotatingState by rememberUpdatedState(isAnnotating)

                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = zoomScale <= 1.02f && !isAnnotating,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { pageIndex ->
                    val initialAspect = remember(pageIndex) { getPageAspectRatio(pageIndex) }
                    var measuredAspect by remember(pageIndex) { mutableFloatStateOf(initialAspect) }

                    val baseWidthPx = remember(
                        fitMode,
                        fitWidthBasePx,
                        viewportHeightPx,
                        measuredAspect
                    ) {
                        when (fitMode) {
                            FitMode.FIT_PAGE -> minOf(
                                fitWidthBasePx,
                                (viewportHeightPx * 0.82f) * measuredAspect
                            ).coerceAtLeast(120f)

                            FitMode.FIT_WIDTH, FitMode.CUSTOM -> minOf(
                                fitWidthBasePx,
                                (viewportHeightPx * 0.88f) * measuredAspect
                            ).coerceAtLeast(120f)
                        }
                    }

                    val displayWidthPx = baseWidthPx * zoomScale
                    val displayHeightPx = (displayWidthPx / measuredAspect).coerceAtLeast(120f)
                    val pageMaxPanX = ((displayWidthPx - viewportWidthPx) / 2f).coerceAtLeast(0f)
                    val pageMaxPanY = ((displayHeightPx - viewportHeightPx) / 2f).coerceAtLeast(0f)

                    val pageMaxPanXState by rememberUpdatedState(pageMaxPanX)
                    val pageMaxPanYState by rememberUpdatedState(pageMaxPanY)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(pageIndex) {
                                detectTapGestures(
                                    onTap = {
                                        if (!isAnnotatingState) onToggleChrome()
                                    },
                                    onDoubleTap = { tapOffset ->
                                        if (isAnnotatingState) return@detectTapGestures
                                        val zoomingIn = abs(currentZoomState - 1.0f) <= 0.08f
                                        onDoubleTapZoom()
                                        if (!zoomingIn) {
                                            pagerPanYPx = 0f
                                            if (!currentHorizontalLockState) {
                                                panOffsetXPx = 0f
                                                onPanXRatioChanged(0f)
                                            }
                                        } else {
                                            val nextMaxY =
                                                ((baseWidthPx * 2f / measuredAspect - viewportHeightPx) / 2f)
                                                    .coerceAtLeast(0f)
                                            pagerPanYPx = (viewportHeightPx / 2f - tapOffset.y)
                                                .coerceIn(-nextMaxY, nextMaxY)
                                        }
                                    }
                                )
                            }
                            .pointerInput(pageIndex, baseWidthPx, viewportWidthPx, viewportHeightPx) {
                                val touchSlop = viewConfiguration.touchSlop
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    var wasMultiTouch = false
                                    var isPanningPage = false
                                    var panAccum = Offset.Zero
                                    var zoomAccum = 1f

                                    do {
                                        val event = awaitPointerEvent()
                                        val pressedCount = event.changes.count { it.pressed }

                                        if (pressedCount >= 2) {
                                            wasMultiTouch = true
                                            val zoomChange = event.calculateZoom()
                                            val panChange = event.calculatePan()
                                            val centroidSize =
                                                event.calculateCentroidSize(useCurrent = false)

                                            zoomAccum *= zoomChange
                                            panAccum += panChange

                                            if (abs(1f - zoomAccum) * centroidSize > touchSlop ||
                                                panAccum.getDistance() > touchSlop
                                            ) {
                                                val oldZoom = currentZoomState
                                                val newZoom = (oldZoom * zoomChange).coerceIn(1.0f, 4.0f)
                                                onGestureZoomChanged(newZoom)

                                                val newW = baseWidthPx * newZoom
                                                val newH = newW / measuredAspect
                                                val nextMaxX =
                                                    ((newW - viewportWidthPx) / 2f).coerceAtLeast(0f)
                                                val nextMaxY =
                                                    ((newH - viewportHeightPx) / 2f).coerceAtLeast(0f)

                                                if (!currentHorizontalLockState && nextMaxX > 0.5f) {
                                                    val nextX = (panOffsetXPx + panChange.x)
                                                        .coerceIn(-nextMaxX, nextMaxX)
                                                    panOffsetXPx = nextX
                                                    onPanXRatioChanged(
                                                        (nextX / nextMaxX).coerceIn(-1f, 1f)
                                                    )
                                                }
                                                pagerPanYPx = (pagerPanYPx + panChange.y)
                                                    .coerceIn(-nextMaxY, nextMaxY)

                                                event.changes.forEach { ch ->
                                                    if (ch.positionChanged()) ch.consume()
                                                }
                                            }
                                        } else if (pressedCount == 1 && wasMultiTouch) {
                                            event.changes.forEach { ch ->
                                                if (ch.positionChanged()) ch.consume()
                                            }
                                        } else if (
                                            pressedCount == 1 &&
                                            !isAnnotatingState &&
                                            currentZoomState > 1.02f
                                        ) {
                                            val panChange = event.calculatePan()
                                            panAccum += panChange
                                            if (!isPanningPage && panAccum.getDistance() > touchSlop) {
                                                isPanningPage = true
                                            }
                                            if (isPanningPage) {
                                                val maxX = pageMaxPanXState
                                                val maxY = pageMaxPanYState
                                                if (!currentHorizontalLockState && maxX > 0.5f) {
                                                    val nextX = (panOffsetXPx + panChange.x)
                                                        .coerceIn(-maxX, maxX)
                                                    panOffsetXPx = nextX
                                                    onPanXRatioChanged(
                                                        (nextX / maxX).coerceIn(-1f, 1f)
                                                    )
                                                }
                                                pagerPanYPx = (pagerPanYPx + panChange.y)
                                                    .coerceIn(-maxY, maxY)

                                                event.changes.forEach { ch ->
                                                    if (ch.positionChanged()) ch.consume()
                                                }
                                            }
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val baseWidthDp = with(density) { baseWidthPx.toDp() }
                        val baseHeightDp = with(density) { (baseWidthPx / measuredAspect).toDp() }
                        val effectivePanX = if (horizontalLock) {
                            lockedPanXRatio.coerceIn(-1f, 1f) * pageMaxPanX
                        } else {
                            panOffsetXPx.coerceIn(-pageMaxPanX, pageMaxPanX)
                        }

                        val fastRenderBaseWidthPx = viewportWidthPx
                            .roundToInt()
                            .coerceIn(480, 1152)

                        PdfRenderedPageItem(
                            pageIndex = pageIndex,
                            renderBaseWidthPx = fastRenderBaseWidthPx,
                            zoomScale = zoomScale,
                            stretchToBounds = stretchZoomToScreen,
                            palette = palette,
                            strings = strings,
                            pageHighlights = highlightsByPage[pageIndex].orEmpty(),
                            pageFlags = flagsByPage[pageIndex].orEmpty(),
                            pageComments = commentsByPage[pageIndex].orEmpty(),
                            annotationToolMode = annotationToolMode,
                            activeHighlightColor = activeHighlightColor,
                            renderPdfPage = renderPdfPage,
                            getPageWordBoxes = getPageWordBoxes,
                            onExactAspectRatio = { exact ->
                                if (abs(exact - measuredAspect) > 0.01f) {
                                    measuredAspect = exact
                                }
                            },
                            onAddWordHighlight = { quoted, rects ->
                                onAddWordHighlight(pageIndex, quoted, rects)
                            },
                            onAddFreehandHighlight = { path, strokeRatio ->
                                onAddFreehandHighlight(pageIndex, path, strokeRatio)
                            },
                            onTapHighlight = onTapHighlight,
                            onTapPageAnnotationsBadge = onTapPageAnnotationsBadge,
                            onToggleChrome = onToggleChrome,
                            onDoubleTapZoom = onDoubleTapZoom,
                            onScannedPageNoText = onScannedPageNoText,
                            modifier = Modifier
                                .width(baseWidthDp)
                                .height(baseHeightDp)
                                .graphicsLayer {
                                    scaleX = if (stretchZoomToScreen) 1f else zoomScale
                                    scaleY = zoomScale
                                    translationX = if (stretchZoomToScreen) 0f else effectivePanX
                                    translationY = pagerPanYPx.coerceIn(-pageMaxPanY, pageMaxPanY)
                                }
                        )
                    }
                }

                // Subtle Previous / Next page turn buttons when zoomed in during Book Pager mode
                if (zoomScale > 1.02f && isChromeVisible && safePageCount > 1) {
                    if (currentPage > 0) {
                        Surface(
                            onClick = { onStepPage(-1) },
                            shape = CircleShape,
                            color = palette.chromeBackground,
                            border = BorderStroke(1.dp, palette.hairline),
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 10.dp)
                                .size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                    contentDescription = strings.previousPage,
                                    tint = palette.primaryInk
                                )
                            }
                        }
                    }
                    if (currentPage < safePageCount - 1) {
                        Surface(
                            onClick = { onStepPage(1) },
                            shape = CircleShape,
                            color = palette.chromeBackground,
                            border = BorderStroke(1.dp, palette.hairline),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 10.dp)
                                .size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = strings.nextPage,
                                    tint = palette.primaryInk
                                )
                            }
                        }
                    }
                }
            }
        }

        // Subtle Horizontal Drift Lock indicator badge when zoomed in & locked
        AnimatedVisibility(
            visible = horizontalLock && zoomScale > 1.02f && isChromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 74.dp, end = 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.chromeBackground,
                border = BorderStroke(1.dp, palette.hairline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = strings.horizontalLockActivePill,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            color = palette.primaryInk
                        )
                    )
                }
            }
        }

        // Floating Search Match-Context Banner on Original PDF pages
        val activeMatch = if (currentMatchIndex in searchMatches.indices) {
            searchMatches[currentMatchIndex]
        } else {
            null
        }

        AnimatedVisibility(
            visible = searchQuery.isNotBlank() && activeMatch != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = 14.dp,
                    end = 14.dp,
                    bottom = if (isChromeVisible) 104.dp else 20.dp
                )
        ) {
            if (activeMatch != null) {
                PdfMatchContextBanner(
                    match = activeMatch,
                    matchOrdinal = currentMatchIndex + 1,
                    totalMatches = searchMatches.size,
                    query = searchQuery,
                    palette = palette,
                    strings = strings,
                    onPreviousMatch = onPreviousMatch,
                    onNextMatch = onNextMatch,
                    onOpenMatchList = onOpenMatchList
                )
            }
        }
    }
}

/**
 * Two-tier zero-flicker PDF page renderer:
 * 1. Immediately renders a 1x baseline bitmap so pages appear fast while scrolling.
 * 2. When `zoomScale > 1.08f` settles for 180ms (`collectLatest` + `delay(180)`), renders a
 *    crisp hi-res bitmap at `renderBaseWidthPx * zoomScale.coerceAtMost(2.5f)` in the background
 *    while keeping the existing bitmap visible so zooming never flashes or flickers.
 */
@Composable
private fun PdfRenderedPageItem(
    pageIndex: Int,
    renderBaseWidthPx: Int,
    zoomScale: Float,
    stretchToBounds: Boolean,
    palette: ReaderPalette,
    strings: ReaderStrings,
    pageHighlights: List<DocumentHighlight>,
    pageFlags: List<DocumentFlag>,
    pageComments: List<DocumentComment>,
    annotationToolMode: AnnotationToolMode,
    activeHighlightColor: AnnotationColor,
    renderPdfPage: suspend (Int, Int, Boolean) -> Bitmap?,
    getPageWordBoxes: suspend (Int) -> List<PdfWordBox>,
    onExactAspectRatio: (Float) -> Unit,
    onAddWordHighlight: (String, List<NormalizedRect>) -> Unit,
    onAddFreehandHighlight: (List<NormalizedPoint>, Float) -> Unit,
    onTapHighlight: (DocumentHighlight) -> Unit,
    onTapPageAnnotationsBadge: (DocumentDrawerTab) -> Unit,
    onToggleChrome: () -> Unit,
    onDoubleTapZoom: () -> Unit,
    onScannedPageNoText: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeBaseWidth = renderBaseWidthPx.coerceAtLeast(240)
    val itemScope = rememberCoroutineScope()
    var baseBitmap by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }
    var hiResBitmap by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }
    var hiResRenderedWidth by remember(pageIndex) { mutableIntStateOf(0) }
    var wordBoxes by remember(pageIndex) { mutableStateOf<List<PdfWordBox>?>(null) }

    // Live interactive highlighting state
    var dragStartNorm by remember(pageIndex) { mutableStateOf<NormalizedPoint?>(null) }
    var dragEndNorm by remember(pageIndex) { mutableStateOf<NormalizedPoint?>(null) }
    val liveFreehandPoints = remember(pageIndex) { mutableStateListOf<NormalizedPoint>() }

    // Tier 1: Baseline 1x page bitmap
    LaunchedEffect(pageIndex, safeBaseWidth) {
        val rendered = renderPdfPage(pageIndex, safeBaseWidth, true)
        if (rendered != null && !rendered.isRecycled) {
            baseBitmap = rendered
            if (rendered.width > 0 && rendered.height > 0) {
                onExactAspectRatio(rendered.width.toFloat() / rendered.height.toFloat())
            }
        }
    }

    // Tier 2: Debounced (160ms) crisp high-resolution vector re-render after zoom settles.
    // Wrap plain Float parameter in rememberUpdatedState so snapshotFlow actually observes zoom changes.
    val latestZoomState = rememberUpdatedState(zoomScale)
    LaunchedEffect(pageIndex, safeBaseWidth) {
        snapshotFlow { latestZoomState.value }
            .collectLatest { scale ->
                if (scale <= 1.05f) {
                    hiResBitmap = null
                    hiResRenderedWidth = 0
                    return@collectLatest
                }
                delay(160)
                val targetWidth = (safeBaseWidth * scale.coerceAtMost(3.5f)).roundToInt()
                if (abs(targetWidth - hiResRenderedWidth) < (safeBaseWidth * 0.12f).roundToInt()) {
                    return@collectLatest
                }
                val crisp = renderPdfPage(pageIndex, targetWidth, true)
                if (crisp != null && !crisp.isRecycled) {
                    hiResBitmap = crisp
                    hiResRenderedWidth = targetWidth
                }
            }
    }

    // Lazy-load PDF word boxes only when Word-Snap highlighting mode is active
    LaunchedEffect(pageIndex, annotationToolMode) {
        if (annotationToolMode == AnnotationToolMode.WORD_HIGHLIGHT && wordBoxes == null) {
            wordBoxes = getPageWordBoxes(pageIndex)
        }
    }

    val activeBitmap = remember(baseBitmap, hiResBitmap) {
        val hi = hiResBitmap
        val lo = baseBitmap
        when {
            hi != null && !hi.isRecycled -> hi
            lo != null && !lo.isRecycled -> lo
            else -> null
        }
    }

    val latestToolMode by rememberUpdatedState(annotationToolMode)
    val latestWordBoxes by rememberUpdatedState(wordBoxes)
    val latestPageHighlights by rememberUpdatedState(pageHighlights)
    val latestOnAddWordHighlight by rememberUpdatedState(onAddWordHighlight)
    val latestOnScannedPageNoText by rememberUpdatedState(onScannedPageNoText)

    val livePreviewWordRects = remember(dragStartNorm, dragEndNorm, wordBoxes) {
        val s = dragStartNorm
        val e = dragEndNorm
        val boxes = wordBoxes
        if (s != null && e != null && !boxes.isNullOrEmpty()) {
            val matched = selectWordBoxesInDrag(boxes, s, e)
            mergeWordBoxLineRects(matched.map { it.rect })
        } else {
            emptyList()
        }
    }

    val gestureOverlayModifier = when {
        annotationToolMode != AnnotationToolMode.NONE -> {
            Modifier.pointerInput(pageIndex, annotationToolMode) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val norm = NormalizedPoint(
                            x = (startOffset.x / w).coerceIn(0f, 1f),
                            y = (startOffset.y / h).coerceIn(0f, 1f)
                        )
                        when (latestToolMode) {
                            AnnotationToolMode.WORD_HIGHLIGHT -> {
                                dragStartNorm = norm
                                dragEndNorm = norm
                            }
                            AnnotationToolMode.FREEHAND_MARKER -> {
                                liveFreehandPoints.clear()
                                liveFreehandPoints.add(norm)
                            }
                            AnnotationToolMode.NONE -> Unit
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val norm = NormalizedPoint(
                            x = (change.position.x / w).coerceIn(0f, 1f),
                            y = (change.position.y / h).coerceIn(0f, 1f)
                        )
                        when (latestToolMode) {
                            AnnotationToolMode.WORD_HIGHLIGHT -> {
                                dragEndNorm = norm
                            }
                            AnnotationToolMode.FREEHAND_MARKER -> {
                                val last = liveFreehandPoints.lastOrNull()
                                if (last == null || hypot(norm.x - last.x, norm.y - last.y) >= 0.008f) {
                                    liveFreehandPoints.add(norm)
                                }
                            }
                            AnnotationToolMode.NONE -> Unit
                        }
                    },
                    onDragEnd = {
                        when (latestToolMode) {
                            AnnotationToolMode.WORD_HIGHLIGHT -> {
                                val s = dragStartNorm
                                val e = dragEndNorm
                                val boxes = latestWordBoxes
                                if (s != null && e != null) {
                                    if (boxes == null) {
                                        // Word boxes are still loading: await them and apply the highlight cleanly
                                        itemScope.launch {
                                            val loaded = getPageWordBoxes(pageIndex)
                                            wordBoxes = loaded
                                            if (loaded.isEmpty()) {
                                                latestOnScannedPageNoText()
                                            } else {
                                                val matched = selectWordBoxesInDrag(loaded, s, e)
                                                if (matched.isNotEmpty()) {
                                                    val quoted = matched.joinToString(" ") { it.text }.trim()
                                                    val mergedRects = mergeWordBoxLineRects(matched.map { it.rect })
                                                    latestOnAddWordHighlight(quoted, mergedRects)
                                                }
                                            }
                                        }
                                    } else if (boxes.isEmpty()) {
                                        latestOnScannedPageNoText()
                                    } else {
                                        val matched = selectWordBoxesInDrag(boxes, s, e)
                                        if (matched.isNotEmpty()) {
                                            val quoted = matched.joinToString(" ") { it.text }.trim()
                                            val mergedRects = mergeWordBoxLineRects(matched.map { it.rect })
                                            latestOnAddWordHighlight(quoted, mergedRects)
                                        }
                                    }
                                }
                                dragStartNorm = null
                                dragEndNorm = null
                            }
                            AnnotationToolMode.FREEHAND_MARKER -> {
                                if (liveFreehandPoints.size >= 2) {
                                    onAddFreehandHighlight(liveFreehandPoints.toList(), 0.024f)
                                }
                                liveFreehandPoints.clear()
                            }
                            AnnotationToolMode.NONE -> Unit
                        }
                    },
                    onDragCancel = {
                        dragStartNorm = null
                        dragEndNorm = null
                        liveFreehandPoints.clear()
                    }
                )
            }
        }

        pageHighlights.isNotEmpty() -> {
            Modifier.pointerInput(pageIndex, pageHighlights.size) {
                detectTapGestures(
                    onTap = { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val nx = (offset.x / w).coerceIn(0f, 1f)
                        val ny = (offset.y / h).coerceIn(0f, 1f)
                        val hit = findHighlightAtPoint(latestPageHighlights, nx, ny)
                        if (hit != null) {
                            onTapHighlight(hit)
                        } else {
                            onToggleChrome()
                        }
                    },
                    onDoubleTap = { onDoubleTapZoom() }
                )
            }
        }

        else -> Modifier
    }

    Box(
        modifier = modifier
            .background(palette.pageBackground)
            .border(width = 0.75.dp, color = palette.hairline)
            .then(gestureOverlayModifier),
        contentAlignment = Alignment.Center
    ) {
        if (activeBitmap != null) {
            val imageBitmap = remember(activeBitmap) { activeBitmap.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = androidx.compose.ui.res.stringResource(
                    com.simpleopen.reader.R.string.reader_pdf_page_content_desc,
                    pageIndex + 1
                ),
                contentScale = if (stretchToBounds) ContentScale.FillBounds else ContentScale.Fit,
                colorFilter = palette.pdfColorFilter,
                filterQuality = if (zoomScale > 1.05f) FilterQuality.High else FilterQuality.Medium,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = palette.accent.copy(alpha = 0.7f)
            )
        }

        // Saved Highlights + Live Interactive Highlight Preview Overlay (zooms & pans in exact lockstep)
        if (pageHighlights.isNotEmpty() ||
            livePreviewWordRects.isNotEmpty() ||
            liveFreehandPoints.size >= 2 ||
            (dragStartNorm != null && dragEndNorm != null)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // 1. Saved highlights on this page
                for (highlight in pageHighlights) {
                    when (highlight.kind) {
                        HighlightKind.PDF_WORD_BOXES -> {
                            val fill = Color(highlight.color.argb).copy(alpha = 0.36f)
                            for (rect in highlight.rects) {
                                val left = rect.left * w
                                val top = rect.top * h
                                val rw = ((rect.right - rect.left) * w).coerceAtLeast(2f)
                                val rh = ((rect.bottom - rect.top) * h).coerceAtLeast(2f)
                                drawRoundRect(
                                    color = fill,
                                    topLeft = Offset(left, top),
                                    size = Size(rw, rh),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                            }
                        }

                        HighlightKind.PDF_FREEHAND -> {
                            val pts = highlight.freehandPath
                            if (pts.size >= 2) {
                                val strokeColor = Color(highlight.color.argb).copy(alpha = 0.42f)
                                val strokePx = (highlight.strokeWidthRatio * w).coerceIn(6f, 46f)
                                val path = Path().apply {
                                    moveTo(pts[0].x * w, pts[0].y * h)
                                    for (i in 1 until pts.size) {
                                        lineTo(pts[i].x * w, pts[i].y * h)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = strokeColor,
                                    style = Stroke(
                                        width = strokePx,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }

                        HighlightKind.TEXT_RANGE -> Unit
                    }
                }

                // 2. Live Word-Snap selection preview
                val previewColor = Color(activeHighlightColor.argb).copy(alpha = 0.42f)
                if (livePreviewWordRects.isNotEmpty()) {
                    for (rect in livePreviewWordRects) {
                        drawRoundRect(
                            color = previewColor,
                            topLeft = Offset(rect.left * w, rect.top * h),
                            size = Size(
                                ((rect.right - rect.left) * w).coerceAtLeast(2f),
                                ((rect.bottom - rect.top) * h).coerceAtLeast(2f)
                            ),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                } else {
                    val s = dragStartNorm
                    val e = dragEndNorm
                    if (s != null && e != null && annotationToolMode == AnnotationToolMode.WORD_HIGHLIGHT) {
                        val left = min(s.x, e.x) * w
                        val top = min(s.y, e.y) * h
                        val rw = (abs(e.x - s.x) * w).coerceAtLeast(4f)
                        val rh = (abs(e.y - s.y) * h).coerceAtLeast(4f)
                        drawRoundRect(
                            color = previewColor.copy(alpha = 0.22f),
                            topLeft = Offset(left, top),
                            size = Size(rw, rh),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }

                // 3. Live Freehand-Marker stroke preview
                if (liveFreehandPoints.size >= 2) {
                    val strokePx = (0.024f * w).coerceIn(6f, 46f)
                    val path = Path().apply {
                        moveTo(liveFreehandPoints[0].x * w, liveFreehandPoints[0].y * h)
                        for (i in 1 until liveFreehandPoints.size) {
                            lineTo(liveFreehandPoints[i].x * w, liveFreehandPoints[i].y * h)
                        }
                    }
                    drawPath(
                        path = path,
                        color = Color(activeHighlightColor.argb).copy(alpha = 0.46f),
                        style = Stroke(
                            width = strokePx,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }

        // Subtle top-right editorial ribbon badge when page has Flags or Comments
        if (pageFlags.isNotEmpty() || pageComments.isNotEmpty()) {
            val badgeTab = if (pageFlags.isNotEmpty()) DocumentDrawerTab.FLAGS else DocumentDrawerTab.COMMENTS
            val badgeTint = pageFlags.firstOrNull()?.let { Color(it.color.argb) } ?: palette.accent
            Surface(
                onClick = { onTapPageAnnotationsBadge(badgeTab) },
                shape = RoundedCornerShape(bottomStart = 10.dp, topEnd = 2.dp),
                color = palette.chromeBackground.copy(alpha = 0.94f),
                border = BorderStroke(0.8.dp, badgeTint.copy(alpha = 0.65f)),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (pageFlags.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Outlined.Flag,
                            contentDescription = null,
                            tint = badgeTint,
                            modifier = Modifier.size(13.dp)
                        )
                        if (pageFlags.size > 1) {
                            Text(
                                text = pageFlags.size.toString(),
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp,
                                    color = palette.primaryInk
                                )
                            )
                        }
                    }
                    if (pageComments.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Comment,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(13.dp)
                        )
                        if (pageComments.size > 1) {
                            Text(
                                text = pageComments.size.toString(),
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp,
                                    color = palette.primaryInk
                                )
                            )
                        }
                    }
                }
            }
        }

        // Subtle loading pill while Word-Snap text boxes are extracting for this page
        if (annotationToolMode == AnnotationToolMode.WORD_HIGHLIGHT && wordBoxes == null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.chromeBackground.copy(alpha = 0.94f),
                border = BorderStroke(0.8.dp, palette.accent.copy(alpha = 0.55f)),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.6.dp,
                        color = palette.accent
                    )
                    Text(
                        text = strings.preparingWordSnap,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            color = palette.primaryInk
                        )
                    )
                }
            }
        }
    }
}

/**
 * Selects PDF words in reading order between start & end drag points (or intersecting the drag
 * bounding rectangle when dragging diagonally across a paragraph).
 */
private fun selectWordBoxesInDrag(
    wordBoxes: List<PdfWordBox>,
    start: NormalizedPoint,
    end: NormalizedPoint
): List<PdfWordBox> {
    if (wordBoxes.isEmpty()) return emptyList()

    val startIdx = findClosestWordIndex(wordBoxes, start, maxDistance = 0.045f)
    val endIdx = findClosestWordIndex(wordBoxes, end, maxDistance = 0.045f)

    if (startIdx >= 0 && endIdx >= 0) {
        val lo = min(startIdx, endIdx)
        val hi = max(startIdx, endIdx)
        return wordBoxes.subList(lo, hi + 1)
    }

    val minX = min(start.x, end.x)
    val maxX = max(start.x, end.x)
    val minY = min(start.y, end.y)
    val maxY = max(start.y, end.y)

    return wordBoxes.filter { box ->
        val r = box.rect
        r.right >= minX && r.left <= maxX && r.bottom >= minY && r.top <= maxY
    }
}

private fun findClosestWordIndex(
    wordBoxes: List<PdfWordBox>,
    point: NormalizedPoint,
    maxDistance: Float
): Int {
    // First check exact containment
    wordBoxes.forEachIndexed { idx, box ->
        val r = box.rect
        if (point.x in r.left..r.right && point.y in r.top..r.bottom) {
            return idx
        }
    }
    var bestIdx = -1
    var bestDist = maxDistance
    wordBoxes.forEachIndexed { idx, box ->
        val r = box.rect
        val dx = when {
            point.x < r.left -> r.left - point.x
            point.x > r.right -> point.x - r.right
            else -> 0f
        }
        val dy = when {
            point.y < r.top -> r.top - point.y
            point.y > r.bottom -> point.y - r.bottom
            else -> 0f
        }
        val dist = hypot(dx, dy)
        if (dist < bestDist) {
            bestDist = dist
            bestIdx = idx
        }
    }
    return bestIdx
}

/**
 * Merges adjacent word rectangles on the same visual line into clean continuous highlight bars.
 */
private fun mergeWordBoxLineRects(rects: List<NormalizedRect>): List<NormalizedRect> {
    if (rects.size <= 1) return rects
    val merged = ArrayList<NormalizedRect>(rects.size)
    var current = rects.first()
    for (i in 1 until rects.size) {
        val next = rects[i]
        val currentMidY = (current.top + current.bottom) * 0.5f
        val nextMidY = (next.top + next.bottom) * 0.5f
        val lineHeight = max(current.bottom - current.top, next.bottom - next.top).coerceAtLeast(0.008f)
        val sameLine = abs(currentMidY - nextMidY) <= lineHeight * 0.55f &&
            next.left <= current.right + 0.045f &&
            next.right >= current.left - 0.01f

        if (sameLine) {
            current = NormalizedRect(
                left = min(current.left, next.left),
                top = min(current.top, next.top),
                right = max(current.right, next.right),
                bottom = max(current.bottom, next.bottom)
            )
        } else {
            merged.add(current)
            current = next
        }
    }
    merged.add(current)
    return merged
}

private fun findHighlightAtPoint(
    highlights: List<DocumentHighlight>,
    nx: Float,
    ny: Float
): DocumentHighlight? {
    val padding = 0.014f
    for (highlight in highlights.asReversed()) {
        when (highlight.kind) {
            HighlightKind.PDF_WORD_BOXES -> {
                if (highlight.rects.any { r ->
                        nx >= r.left - padding &&
                            nx <= r.right + padding &&
                            ny >= r.top - padding &&
                            ny <= r.bottom + padding
                    }
                ) {
                    return highlight
                }
            }

            HighlightKind.PDF_FREEHAND -> {
                val hitRadius = max(highlight.strokeWidthRatio * 0.9f, 0.025f)
                if (highlight.freehandPath.any { pt ->
                        hypot(nx - pt.x, ny - pt.y) <= hitRadius
                    }
                ) {
                    return highlight
                }
            }

            HighlightKind.TEXT_RANGE -> Unit
        }
    }
    return null
}

@Composable
private fun PdfMatchContextBanner(
    match: SearchMatch,
    matchOrdinal: Int,
    totalMatches: Int,
    query: String,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onPreviousMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onOpenMatchList: () -> Unit
) {
    val highlightedSnippet = remember(match.snippet, query, palette.theme) {
        ReaderTextHighlighter.buildHighlightedPlainText(
            text = match.snippet,
            query = query,
            palette = palette,
            emphasizeFirstMatch = true
        )
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.chromeBackground,
        border = BorderStroke(1.dp, palette.hairline),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${strings.matchOnPage(match.pageIndex + 1)} • ${
                        strings.matchCounter(matchOrdinal, totalMatches)
                    }",
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        letterSpacing = 0.4.sp,
                        color = palette.accent
                    )
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPreviousMatch,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowUp,
                            contentDescription = strings.previousMatch,
                            tint = palette.primaryInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onNextMatch,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = strings.nextMatch,
                            tint = palette.primaryInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    TextButton(
                        onClick = onOpenMatchList,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.FormatListBulleted,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "$totalMatches",
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = palette.accent
                            )
                        )
                    }
                }
            }

            Text(
                text = highlightedSnippet,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = palette.primaryInk
                )
            )
        }
    }
}

private fun resolveCenteredItemIndex(listState: LazyListState): Int {
    val layoutInfo = listState.layoutInfo
    val visible = layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) return listState.firstVisibleItemIndex
    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
    return visible.minByOrNull { item ->
        val itemCenter = item.offset + item.size / 2
        abs(itemCenter - viewportCenter)
    }?.index ?: listState.firstVisibleItemIndex
}
