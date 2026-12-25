package com.simpleopen.reader.engine

import android.content.Context
import android.net.Uri
import android.util.LruCache
import com.simpleopen.reader.domain.model.AnnotationColor
import com.simpleopen.reader.domain.model.DocumentChapter
import com.simpleopen.reader.domain.model.DocumentComment
import com.simpleopen.reader.domain.model.DocumentFlag
import com.simpleopen.reader.domain.model.DocumentHighlight
import com.simpleopen.reader.domain.model.HighlightKind
import com.simpleopen.reader.domain.model.NormalizedRect
import com.simpleopen.reader.domain.model.PdfWordBox
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.Writer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PdfAnnotationEngine(private val context: Context) {

    private val appContext: Context = context.applicationContext

    private val wordBoxCache = LruCache<String, List<PdfWordBox>>(WORD_BOX_CACHE_PAGES)

    init {
        runCatching { PDFBoxResourceLoader.init(appContext) }
    }

    fun clearCache() {
        synchronized(wordBoxCache) {
            wordBoxCache.evictAll()
        }
    }

    suspend fun extractChapters(
        uri: Uri,
        password: String? = null
    ): List<DocumentChapter> = withContext(Dispatchers.IO) {
        try {
            ensurePdfBoxInitialized()
            withDocument(uri, password) { doc ->
                val outline = doc.documentCatalog?.documentOutline ?: return@withDocument emptyList()
                val totalPages = doc.numberOfPages
                if (totalPages <= 0) return@withDocument emptyList()

                val chapters = mutableListOf<DocumentChapter>()
                val visited = HashSet<COSDictionary>()

                fun walk(firstItem: PDOutlineItem?, level: Int) {
                    if (level > MAX_OUTLINE_DEPTH || chapters.size >= MAX_OUTLINE_ITEMS) return
                    var current = firstItem
                    while (current != null && chapters.size < MAX_OUTLINE_ITEMS) {
                        val cosObj = current.cosObject
                        if (cosObj != null && !visited.add(cosObj)) {
                            current = current.nextSibling
                            continue
                        }

                        val title = current.title?.trim().orEmpty()
                        if (title.isNotEmpty()) {
                            val pageIndex = resolveOutlinePageIndex(doc, current)
                            if (pageIndex in 0 until totalPages) {
                                chapters.add(
                                    DocumentChapter(
                                        title = title,
                                        pageIndex = pageIndex,
                                        level = level
                                    )
                                )
                            }
                        }

                        if (level < MAX_OUTLINE_DEPTH && chapters.size < MAX_OUTLINE_ITEMS) {
                            walk(current.firstChild, level + 1)
                        }
                        current = current.nextSibling
                    }
                }

                walk(outline.firstChild, level = 0)
                chapters
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun extractPageWordBoxes(
        uri: Uri,
        pageIndex: Int,
        password: String? = null
    ): List<PdfWordBox> {
        if (pageIndex < 0) return emptyList()

        val cacheKey = "$uri:$pageIndex"
        synchronized(wordBoxCache) {
            wordBoxCache.get(cacheKey)?.let { return it }
        }

        return withContext(Dispatchers.IO) {
            try {
                ensurePdfBoxInitialized()
                val extracted = withDocument(uri, password) { doc ->
                    if (pageIndex >= doc.numberOfPages) return@withDocument emptyList()

                    val page = doc.getPage(pageIndex)
                    val box = page.cropBox ?: page.mediaBox
                    val rotation = ((page.rotation % 360) + 360) % 360
                    val visualPageWidth = if (rotation == 90 || rotation == 270) box.height else box.width
                    val visualPageHeight = if (rotation == 90 || rotation == 270) box.width else box.height

                    val stripper = WordBoxTextStripper(
                        visualPageWidth = visualPageWidth,
                        visualPageHeight = visualPageHeight
                    ).apply {
                        sortByPosition = true
                        startPage = pageIndex + 1
                        endPage = pageIndex + 1
                    }
                    stripper.writeText(doc, NO_OP_WRITER)
                    stripper.wordBoxes
                }

                synchronized(wordBoxCache) {
                    wordBoxCache.put(cacheKey, extracted)
                }
                extracted
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            }
        }
    }

    suspend fun exportAnnotatedPdf(
        sourceUri: Uri,
        targetUri: Uri,
        highlights: List<DocumentHighlight>,
        flags: List<DocumentFlag>,
        comments: List<DocumentComment>,
        password: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            ensurePdfBoxInitialized()
            withDocument(sourceUri, password) { doc ->
                if (doc.isEncrypted) {
                    doc.isAllSecurityToBeRemoved = true
                }

                val totalPages = doc.numberOfPages
                val highlightsByPage = highlights.groupBy { it.pageIndex }
                val flagsByPage = flags.groupBy { it.pageIndex }
                val commentsByPage = comments.groupBy { it.pageIndex }

                val annotatedPages = (highlightsByPage.keys + flagsByPage.keys + commentsByPage.keys)
                    .filter { it in 0 until totalPages }
                    .sorted()

                for (pageIndex in annotatedPages) {
                    val page = doc.getPage(pageIndex)
                    val mediaBox = page.cropBox ?: page.mediaBox
                    val pw = mediaBox.width
                    val ph = mediaBox.height
                    val ox = mediaBox.lowerLeftX
                    val oy = mediaBox.lowerLeftY
                    if (!pw.isFinite() || !ph.isFinite() || pw <= 0f || ph <= 0f) continue

                    val rotation = ((page.rotation % 360) + 360) % 360
                    val visualWidth = if (rotation == 90 || rotation == 270) ph else pw

                    // Maps visual top-left normalized (0..1) coordinates to unrotated PDF user-space (x, y)
                    fun toPdfPoint(normX: Float, normY: Float): Pair<Float, Float> {
                        val nx = normX.coerceIn(0f, 1f)
                        val ny = normY.coerceIn(0f, 1f)
                        return when (rotation) {
                            90 -> (ox + ny * pw) to (oy + nx * ph)
                            180 -> (ox + (1f - nx) * pw) to (oy + ny * ph)
                            270 -> (ox + (1f - ny) * pw) to (oy + (1f - nx) * ph)
                            else -> (ox + nx * pw) to (oy + (1f - ny) * ph)
                        }
                    }

                    val pageHighlights = highlightsByPage[pageIndex].orEmpty()
                    val pageFlags = flagsByPage[pageIndex].orEmpty()
                    val pageComments = commentsByPage[pageIndex].orEmpty()

                    val drawableHighlights = pageHighlights.filter { h ->
                        (h.kind == HighlightKind.PDF_WORD_BOXES && h.rects.isNotEmpty()) ||
                            (h.kind == HighlightKind.PDF_FREEHAND && h.freehandPath.any { it.x.isFinite() && it.y.isFinite() })
                    }

                    if (drawableHighlights.isNotEmpty()) {
                        PDPageContentStream(
                            doc,
                            page,
                            PDPageContentStream.AppendMode.APPEND,
                            true,
                            true
                        ).use { cs ->
                            val gs = PDExtendedGraphicsState().apply {
                                nonStrokingAlphaConstant = HIGHLIGHT_FILL_ALPHA
                                strokingAlphaConstant = HIGHLIGHT_STROKE_ALPHA
                            }
                            cs.setGraphicsStateParameters(gs)

                            for (highlight in drawableHighlights) {
                                val (r, g, b) = colorToRgbFloats(highlight.color)
                                when (highlight.kind) {
                                    HighlightKind.PDF_WORD_BOXES -> {
                                        cs.setNonStrokingColor(r, g, b)
                                        for (rect in highlight.rects) {
                                            if (!rect.left.isFinite() || !rect.right.isFinite() ||
                                                !rect.top.isFinite() || !rect.bottom.isFinite()
                                            ) continue
                                            val left = minOf(rect.left, rect.right).coerceIn(0f, 1f)
                                            val right = maxOf(rect.left, rect.right).coerceIn(0f, 1f)
                                            val top = minOf(rect.top, rect.bottom).coerceIn(0f, 1f)
                                            val bottom = maxOf(rect.top, rect.bottom).coerceIn(0f, 1f)
                                            val (x1, y1) = toPdfPoint(left, top)
                                            val (x2, y2) = toPdfPoint(right, bottom)
                                            val rx = minOf(x1, x2)
                                            val ry = minOf(y1, y2)
                                            val width = kotlin.math.abs(x2 - x1)
                                            val height = kotlin.math.abs(y2 - y1)
                                            if (width > 0.1f && height > 0.1f) {
                                                cs.addRect(rx, ry, width, height)
                                                cs.fill()
                                            }
                                        }
                                    }

                                    HighlightKind.PDF_FREEHAND -> {
                                        val points = highlight.freehandPath.filter {
                                            it.x.isFinite() && it.y.isFinite()
                                        }
                                        if (points.isNotEmpty()) {
                                            val strokeRatio = highlight.strokeWidthRatio
                                                .takeIf { it.isFinite() && it > 0f }
                                                ?: 0.024f
                                            cs.setStrokingColor(r, g, b)
                                            cs.setLineCapStyle(1)
                                            cs.setLineJoinStyle(1)
                                            cs.setLineWidth((strokeRatio * visualWidth).coerceIn(4f, 36f))
                                            val start = points.first()
                                            val (startX, startY) = toPdfPoint(start.x, start.y)
                                            cs.moveTo(startX, startY)
                                            if (points.size == 1) {
                                                cs.lineTo(startX + 0.5f, startY)
                                            } else {
                                                for (i in 1 until points.size) {
                                                    val pt = points[i]
                                                    val (px, py) = toPdfPoint(pt.x, pt.y)
                                                    cs.lineTo(px, py)
                                                }
                                            }
                                            cs.stroke()
                                        }
                                    }

                                    HighlightKind.TEXT_RANGE -> Unit
                                }
                            }
                        }
                    }

                    val pageAnnotations = page.annotations
                    val highlightsById = pageHighlights.associateBy { it.id }
                    var marginNoteSlot = 0

                    fun nextMarginAnchor(): Pair<Float, Float> {
                        val normX = 0.94f
                        val normY = (0.04f + marginNoteSlot * 0.055f).coerceIn(0.02f, 0.94f)
                        marginNoteSlot++
                        return toPdfPoint(normX, normY)
                    }

                    fun highlightAnchor(highlight: DocumentHighlight): Pair<Float, Float>? {
                        return when {
                            highlight.rects.isNotEmpty() -> {
                                val finiteRects = highlight.rects.filter {
                                    it.right.isFinite() && it.top.isFinite()
                                }
                                if (finiteRects.isEmpty()) return null
                                val normX = finiteRects.maxOf { it.right }
                                val normY = finiteRects.minOf { it.top }
                                toPdfPoint(normX, normY)
                            }
                            highlight.freehandPath.isNotEmpty() -> {
                                val finitePts = highlight.freehandPath.filter {
                                    it.x.isFinite() && it.y.isFinite()
                                }
                                if (finitePts.isEmpty()) return null
                                val normX = finitePts.maxOf { it.x }
                                val normY = finitePts.minOf { it.y }
                                toPdfPoint(normX, normY)
                            }
                            else -> null
                        }
                    }

                    fun addStickyNote(
                        anchorX: Float,
                        anchorY: Float,
                        title: String,
                        contents: String,
                        color: AnnotationColor,
                        iconName: String
                    ) {
                        val rectX = anchorX.coerceIn(
                            ox + 4f,
                            (ox + pw - STICKY_NOTE_SIZE - 4f).coerceAtLeast(ox + 4f)
                        )
                        val rectY = (anchorY - STICKY_NOTE_SIZE).coerceIn(
                            oy + 4f,
                            (oy + ph - STICKY_NOTE_SIZE - 4f).coerceAtLeast(oy + 4f)
                        )
                        val note = PDAnnotationText().apply {
                            rectangle = PDRectangle(rectX, rectY, STICKY_NOTE_SIZE, STICKY_NOTE_SIZE)
                            name = iconName
                            titlePopup = title
                            this.contents = contents
                            this.color = toPdColor(color)
                        }
                        pageAnnotations.add(note)
                    }

                    for (highlight in pageHighlights) {
                        val commentText = highlight.comment?.trim().orEmpty()
                        if (commentText.isEmpty()) continue
                        val (ax, ay) = highlightAnchor(highlight) ?: nextMarginAnchor()
                        val body = if (highlight.quotedText.isNotBlank()) {
                            "\"${highlight.quotedText.trim()}\"\n\n$commentText"
                        } else {
                            commentText
                        }
                        addStickyNote(
                            anchorX = ax,
                            anchorY = ay,
                            title = "Highlight Note",
                            contents = body,
                            color = highlight.color,
                            iconName = PDAnnotationText.NAME_COMMENT
                        )
                    }

                    for (comment in pageComments) {
                        val commentBody = comment.body.trim()
                        if (commentBody.isEmpty()) continue
                        val linkedHighlight = comment.highlightId?.let { highlightsById[it] }
                        val (ax, ay) = linkedHighlight?.let { highlightAnchor(it) } ?: nextMarginAnchor()
                        val body = if (comment.excerpt.isNotBlank()) {
                            "\"${comment.excerpt.trim()}\"\n\n$commentBody"
                        } else {
                            commentBody
                        }
                        addStickyNote(
                            anchorX = ax,
                            anchorY = ay,
                            title = "Comment",
                            contents = body,
                            color = linkedHighlight?.color ?: AnnotationColor.GOLD,
                            iconName = PDAnnotationText.NAME_COMMENT
                        )
                    }

                    for (flag in pageFlags) {
                        val (ax, ay) = nextMarginAnchor()
                        val label = flag.label.trim().ifEmpty { "Flag" }
                        val body = if (flag.excerpt.isNotBlank()) {
                            "$label\n\n${flag.excerpt.trim()}"
                        } else {
                            label
                        }
                        addStickyNote(
                            anchorX = ax,
                            anchorY = ay,
                            title = "Flag: $label",
                            contents = body,
                            color = flag.color,
                            iconName = PDAnnotationText.NAME_NOTE
                        )
                    }
                }

                val outputStream = openOutputStream(targetUri)
                    ?: throw IOException("Unable to open output stream for $targetUri")
                outputStream.use { out ->
                    runCatching {
                        (out as? FileOutputStream)?.channel?.truncate(0L)
                    }
                    doc.save(out)
                    out.flush()
                }
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun ensurePdfBoxInitialized() {
        runCatching { PDFBoxResourceLoader.init(appContext) }
    }

    private inline fun <T> withDocument(
        uri: Uri,
        password: String?,
        block: (PDDocument) -> T
    ): T {
        val stream = openInputStream(uri)
            ?: throw IOException("Unable to open input stream for $uri")
        val doc = stream.use { input ->
            if (password != null) {
                PDDocument.load(input, password)
            } else {
                PDDocument.load(input)
            }
        }
        return try {
            block(doc)
        } finally {
            runCatching { doc.close() }
        }
    }

    private fun openInputStream(uri: Uri): InputStream? {
        if (uri.scheme == "file" && uri.path != null) {
            val file = File(uri.path!!)
            if (file.exists() && file.canRead()) {
                return file.inputStream()
            }
        }
        return appContext.contentResolver.openInputStream(uri)
    }

    private fun openOutputStream(uri: Uri): java.io.OutputStream? {
        if (uri.scheme == "file" && uri.path != null) {
            return FileOutputStream(File(uri.path!!))
        }
        val resolver = appContext.contentResolver
        return runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: runCatching { resolver.openOutputStream(uri, "w") }.getOrNull()
            ?: resolver.openOutputStream(uri)
    }

    private fun resolveOutlinePageIndex(doc: PDDocument, item: PDOutlineItem): Int {
        runCatching { item.findDestinationPage(doc) }
            .getOrNull()
            ?.let { page ->
                val idx = doc.pages.indexOf(page)
                if (idx >= 0) return idx
            }

        val actionDest = runCatching { (item.action as? PDActionGoTo)?.destination }.getOrNull()
        resolveDestinationPageIndex(doc, actionDest).let { idx ->
            if (idx >= 0) return idx
        }

        val itemDest = runCatching { item.destination }.getOrNull()
        return resolveDestinationPageIndex(doc, itemDest)
    }

    private fun resolveDestinationPageIndex(doc: PDDocument, destination: PDDestination?): Int {
        if (destination == null) return -1
        return when (destination) {
            is PDPageDestination -> {
                destination.page?.let { page ->
                    val idx = doc.pages.indexOf(page)
                    if (idx >= 0) return idx
                }
                runCatching { destination.retrievePageNumber() }.getOrDefault(-1)
            }

            is PDNamedDestination -> {
                val resolved = runCatching {
                    doc.documentCatalog?.findNamedDestinationPage(destination)
                }.getOrNull() ?: return -1
                resolved.page?.let { page ->
                    val idx = doc.pages.indexOf(page)
                    if (idx >= 0) return idx
                }
                runCatching { resolved.retrievePageNumber() }.getOrDefault(-1)
            }

            else -> -1
        }
    }

    private fun colorToRgbFloats(color: AnnotationColor): Triple<Float, Float, Float> {
        val r = ((color.argb shr 16) and 0xFFL).toFloat() / 255f
        val g = ((color.argb shr 8) and 0xFFL).toFloat() / 255f
        val b = (color.argb and 0xFFL).toFloat() / 255f
        return Triple(r, g, b)
    }

    private fun toPdColor(color: AnnotationColor): PDColor {
        val (r, g, b) = colorToRgbFloats(color)
        return PDColor(floatArrayOf(r, g, b), PDDeviceRGB.INSTANCE)
    }

    private class WordBoxTextStripper(
        private val visualPageWidth: Float,
        private val visualPageHeight: Float
    ) : PDFTextStripper() {

        val wordBoxes: MutableList<PdfWordBox> = mutableListOf()

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            if (textPositions.isNullOrEmpty()) return

            val currentWord = mutableListOf<TextPosition>()

            fun flushWord() {
                if (currentWord.isEmpty()) return

                val wordText = buildString(currentWord.size) {
                    for (tp in currentWord) {
                        append(tp.unicode ?: "")
                    }
                }.trim()

                if (wordText.isNotEmpty()) {
                    val sample = currentWord.first()
                    val pageWidth = visualPageWidth.takeIf { it.isFinite() && it > 0f }
                        ?: sample.pageWidth.takeIf { it.isFinite() && it > 0f }
                        ?: 0f
                    val pageHeight = visualPageHeight.takeIf { it.isFinite() && it > 0f }
                        ?: sample.pageHeight.takeIf { it.isFinite() && it > 0f }
                        ?: 0f

                    if (pageWidth > 0f && pageHeight > 0f) {
                        var minX = Float.MAX_VALUE
                        var maxX = -Float.MAX_VALUE
                        var minTop = Float.MAX_VALUE
                        var maxBottom = -Float.MAX_VALUE

                        for (tp in currentWord) {
                            val rawX = tp.x
                            val rawWidth = tp.width
                            val rawYBaseline = tp.y
                            if (!rawX.isFinite() || !rawWidth.isFinite() || !rawYBaseline.isFinite()) {
                                continue
                            }
                            val xStart = minOf(rawX, rawX + rawWidth)
                            val xEnd = maxOf(rawX, rawX + rawWidth)
                            val rawHeight = tp.height.takeIf { it.isFinite() && it > 0f }
                                ?: tp.heightDir.takeIf { it.isFinite() && it > 0f }
                                ?: 0f
                            val glyphHeight = when {
                                rawHeight > 0f -> rawHeight
                                tp.fontSizeInPt.isFinite() && tp.fontSizeInPt > 0f -> tp.fontSizeInPt
                                else -> 10f
                            }
                            val rawTop = rawYBaseline - glyphHeight
                            val rawBottom = rawYBaseline + (glyphHeight * DESCENT_PADDING_RATIO)
                            val top = minOf(rawTop, rawBottom)
                            val bottom = maxOf(rawTop, rawBottom)

                            if (xStart < minX) minX = xStart
                            if (xEnd > maxX) maxX = xEnd
                            if (top < minTop) minTop = top
                            if (bottom > maxBottom) maxBottom = bottom
                        }

                        if (minX < maxX && minTop < maxBottom) {
                            val normLeft = (minX / pageWidth).coerceIn(0f, 1f)
                            val normRight = (maxX / pageWidth).coerceIn(0f, 1f)
                            val normTop = (minTop / pageHeight).coerceIn(0f, 1f)
                            val normBottom = (maxBottom / pageHeight).coerceIn(0f, 1f)

                            if (normRight > normLeft + 1e-4f && normBottom > normTop + 1e-4f) {
                                wordBoxes.add(
                                    PdfWordBox(
                                        text = wordText,
                                        rect = NormalizedRect(
                                            left = normLeft,
                                            top = normTop,
                                            right = normRight,
                                            bottom = normBottom
                                        )
                                    )
                                )
                            }
                        }
                    }
                }
                currentWord.clear()
            }

            for (tp in textPositions) {
                val unicode = tp.unicode
                if (unicode.isNullOrEmpty() || unicode.all { it.isWhitespace() }) {
                    flushWord()
                } else {
                    currentWord.add(tp)
                }
            }
            flushWord()
        }
    }

    private companion object {
        private const val MAX_OUTLINE_DEPTH = 3
        private const val MAX_OUTLINE_ITEMS = 400
        private const val WORD_BOX_CACHE_PAGES = 24
        private const val HIGHLIGHT_FILL_ALPHA = 0.34f
        private const val HIGHLIGHT_STROKE_ALPHA = 0.42f
        private const val STICKY_NOTE_SIZE = 20f
        private const val STICKY_NOTE_MARGIN = 14f
        private const val DESCENT_PADDING_RATIO = 0.20f

        private val NO_OP_WRITER = object : Writer() {
            override fun write(cbuf: CharArray, off: Int, len: Int) = Unit
            override fun flush() = Unit
            override fun close() = Unit
        }
    }
}
