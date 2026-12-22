package com.simplepdf.reader.engine

import android.content.Context
import android.net.Uri
import android.util.LruCache
import com.simplepdf.reader.model.AnnotationColor
import com.simplepdf.reader.model.DocumentChapter
import com.simplepdf.reader.model.DocumentComment
import com.simplepdf.reader.model.DocumentFlag
import com.simplepdf.reader.model.DocumentHighlight
import com.simplepdf.reader.model.HighlightKind
import com.simplepdf.reader.model.NormalizedRect
import com.simplepdf.reader.model.PdfWordBox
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
                    val fallbackPageWidth = if (rotation == 90 || rotation == 270) box.height else box.width
                    val fallbackPageHeight = if (rotation == 90 || rotation == 270) box.width else box.height

                    val stripper = WordBoxTextStripper(
                        fallbackPageWidth = fallbackPageWidth,
                        fallbackPageHeight = fallbackPageHeight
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
                    if (pw <= 0f || ph <= 0f) continue

                    fun toPdfX(normX: Float): Float = ox + normX.coerceIn(0f, 1f) * pw
                    fun toPdfY(normY: Float): Float = oy + (1f - normY.coerceIn(0f, 1f)) * ph

                    val pageHighlights = highlightsByPage[pageIndex].orEmpty()
                    val pageFlags = flagsByPage[pageIndex].orEmpty()
                    val pageComments = commentsByPage[pageIndex].orEmpty()

                    val drawableHighlights = pageHighlights.filter { h ->
                        (h.kind == HighlightKind.PDF_WORD_BOXES && h.rects.isNotEmpty()) ||
                            (h.kind == HighlightKind.PDF_FREEHAND && h.freehandPath.isNotEmpty())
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
                                            val left = rect.left.coerceIn(0f, 1f)
                                            val right = rect.right.coerceIn(0f, 1f)
                                            val top = rect.top.coerceIn(0f, 1f)
                                            val bottom = rect.bottom.coerceIn(0f, 1f)
                                            val width = (right - left) * pw
                                            val height = (bottom - top) * ph
                                            if (width > 0f && height > 0f) {
                                                cs.addRect(toPdfX(left), toPdfY(bottom), width, height)
                                                cs.fill()
                                            }
                                        }
                                    }

                                    HighlightKind.PDF_FREEHAND -> {
                                        val points = highlight.freehandPath
                                        if (points.isNotEmpty()) {
                                            cs.setStrokingColor(r, g, b)
                                            cs.setLineCapStyle(1)
                                            cs.setLineJoinStyle(1)
                                            cs.setLineWidth((highlight.strokeWidthRatio * pw).coerceIn(4f, 36f))
                                            val start = points.first()
                                            val startX = toPdfX(start.x)
                                            val startY = toPdfY(start.y)
                                            cs.moveTo(startX, startY)
                                            if (points.size == 1) {
                                                cs.lineTo(startX + 0.5f, startY)
                                            } else {
                                                for (i in 1 until points.size) {
                                                    val pt = points[i]
                                                    cs.lineTo(toPdfX(pt.x), toPdfY(pt.y))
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
                        val x = ox + pw - STICKY_NOTE_SIZE - STICKY_NOTE_MARGIN
                        val y = oy + ph - STICKY_NOTE_MARGIN - (marginNoteSlot * (STICKY_NOTE_SIZE + 6f))
                        marginNoteSlot++
                        return x to y
                    }

                    fun highlightAnchor(highlight: DocumentHighlight): Pair<Float, Float>? {
                        return when {
                            highlight.rects.isNotEmpty() -> {
                                val normX = highlight.rects.maxOf { it.right }
                                val normY = highlight.rects.minOf { it.top }
                                toPdfX(normX) to toPdfY(normY)
                            }
                            highlight.freehandPath.isNotEmpty() -> {
                                val normX = highlight.freehandPath.maxOf { it.x }
                                val normY = highlight.freehandPath.minOf { it.y }
                                toPdfX(normX) to toPdfY(normY)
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
        private val fallbackPageWidth: Float,
        private val fallbackPageHeight: Float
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
                    val pageWidth = sample.pageWidth.takeIf { it > 0f } ?: fallbackPageWidth
                    val pageHeight = sample.pageHeight.takeIf { it > 0f } ?: fallbackPageHeight

                    if (pageWidth > 0f && pageHeight > 0f) {
                        var minX = Float.MAX_VALUE
                        var maxX = -Float.MAX_VALUE
                        var minTop = Float.MAX_VALUE
                        var maxBottom = -Float.MAX_VALUE

                        for (tp in currentWord) {
                            val x = tp.xDirAdj
                            val width = tp.widthDirAdj.coerceAtLeast(0f)
                            val yBaseline = tp.yDirAdj
                            val rawHeight = tp.heightDir
                            val glyphHeight = when {
                                rawHeight > 0f -> rawHeight
                                tp.fontSizeInPt > 0f -> tp.fontSizeInPt
                                else -> 10f
                            }
                            val top = yBaseline - glyphHeight
                            val bottom = yBaseline + (glyphHeight * DESCENT_PADDING_RATIO)

                            if (x < minX) minX = x
                            if (x + width > maxX) maxX = x + width
                            if (top < minTop) minTop = top
                            if (bottom > maxBottom) maxBottom = bottom
                        }

                        val normLeft = (minX / pageWidth).coerceIn(0f, 1f)
                        val normRight = (maxX / pageWidth).coerceIn(0f, 1f)
                        val normTop = (minTop / pageHeight).coerceIn(0f, 1f)
                        val normBottom = (maxBottom / pageHeight).coerceIn(0f, 1f)

                        if (normRight > normLeft && normBottom > normTop) {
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
