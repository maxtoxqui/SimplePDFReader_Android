package com.simplepdf.reader.ui.reader

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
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
import com.simplepdf.reader.model.FitMode
import com.simplepdf.reader.model.ScrollMode
import com.simplepdf.reader.model.SearchMatch
import kotlin.math.abs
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
    scrollCommands: SharedFlow<ScrollJumpCommand>,
    getPageAspectRatio: (Int) -> Float,
    renderPdfPage: suspend (Int, Int, Boolean) -> Bitmap?,
    onPageChanged: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    onGestureZoomChanged: (Float) -> Unit,
    onDoubleTapZoom: () -> Unit,
    onPanXRatioChanged: (Float) -> Unit,
    onPreviousMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onOpenMatchList: () -> Unit,
    onStepPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val safePageCount = pageCount.coerceAtLeast(1)
    val clampedInitialPage = currentPage.coerceIn(0, safePageCount - 1)
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val flingDecay = rememberSplineBasedDecay<Float>()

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

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { onToggleChrome() },
                                onDoubleTap = { tapOffset ->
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
                            val fastRenderBaseWidthPx = (viewportWidthPx * 0.85f)
                                .roundToInt()
                                .coerceIn(320, 960)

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
                                    renderPdfPage = renderPdfPage,
                                    onExactAspectRatio = { exact ->
                                        if (abs(exact - measuredAspect) > 0.01f) {
                                            measuredAspect = exact
                                        }
                                    },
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

                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = zoomScale <= 1.02f,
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
                                    onTap = { onToggleChrome() },
                                    onDoubleTap = { tapOffset ->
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
                                        } else if (pressedCount == 1 && currentZoomState > 1.02f) {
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

                        val fastRenderBaseWidthPx = (viewportWidthPx * 0.85f)
                            .roundToInt()
                            .coerceIn(320, 960)

                        PdfRenderedPageItem(
                            pageIndex = pageIndex,
                            renderBaseWidthPx = fastRenderBaseWidthPx,
                            zoomScale = zoomScale,
                            stretchToBounds = stretchZoomToScreen,
                            palette = palette,
                            renderPdfPage = renderPdfPage,
                            onExactAspectRatio = { exact ->
                                if (abs(exact - measuredAspect) > 0.01f) {
                                    measuredAspect = exact
                                }
                            },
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
    renderPdfPage: suspend (Int, Int, Boolean) -> Bitmap?,
    onExactAspectRatio: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeBaseWidth = renderBaseWidthPx.coerceAtLeast(240)
    var baseBitmap by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }
    var hiResBitmap by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }
    var hiResRenderedWidth by remember(pageIndex) { mutableIntStateOf(0) }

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

    // Tier 2: Debounced (180ms) crisp high-resolution re-render after zoom settles
    LaunchedEffect(pageIndex, safeBaseWidth) {
        snapshotFlow { zoomScale }
            .collectLatest { scale ->
                if (scale <= 1.08f) {
                    hiResBitmap = null
                    hiResRenderedWidth = 0
                    return@collectLatest
                }
                delay(180)
                val targetWidth = (safeBaseWidth * scale.coerceAtMost(2.5f)).roundToInt()
                if (abs(targetWidth - hiResRenderedWidth) < (safeBaseWidth * 0.14f).roundToInt()) {
                    return@collectLatest
                }
                val crisp = renderPdfPage(pageIndex, targetWidth, true)
                if (crisp != null && !crisp.isRecycled) {
                    hiResBitmap = crisp
                    hiResRenderedWidth = targetWidth
                }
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

    Box(
        modifier = modifier
            .background(palette.pageBackground)
            .border(width = 0.75.dp, color = palette.hairline),
        contentAlignment = Alignment.Center
    ) {
        if (activeBitmap != null) {
            val imageBitmap = remember(activeBitmap) { activeBitmap.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = "PDF Page ${pageIndex + 1}",
                contentScale = if (stretchToBounds) ContentScale.FillBounds else ContentScale.Fit,
                colorFilter = palette.pdfColorFilter,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = palette.accent.copy(alpha = 0.7f)
            )
        }
    }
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
