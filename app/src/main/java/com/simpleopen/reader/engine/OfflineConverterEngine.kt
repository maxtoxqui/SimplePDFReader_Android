package com.simpleopen.reader.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.util.Xml
import com.simpleopen.reader.domain.model.ConversionResult
import com.simpleopen.reader.domain.model.ImageExportFormat
import com.simpleopen.reader.domain.model.ImageToPdfFitMode
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * 100% offline conversion engine supporting bidirectional conversions between PDF and:
 * - Images (PNG / JPG)
 * - Markdown (.md)
 * - Plain Text (.txt)
 * - Word OpenXML (.docx)
 *
 * Uses only Android SDK APIs + existing PDFBox and MarkdownEngine.
 */
class OfflineConverterEngine(private val context: Context) {

    private val appContext: Context = context.applicationContext

    init {
        ensurePdfBoxInitialized()
    }

    // -------------------------------------------------------------------------
    // 1. Images -> PDF
    // -------------------------------------------------------------------------

    suspend fun imagesToPdf(
        imageUris: List<Uri>,
        targetPdfUri: Uri,
        fitMode: ImageToPdfFitMode = ImageToPdfFitMode.A4_FIT
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        if (imageUris.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("At least one image is required.")
            )
        }

        val pdfDocument = PdfDocument()
        try {
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            var pageNumber = 0

            for (imageUri in imageUris) {
                coroutineContext.ensureActive()
                val bitmap = decodeDownsampledBitmap(imageUri, MAX_IMAGE_DECODE_SIDE)
                    ?: throw IOException("Unable to decode image: $imageUri")

                try {
                    pageNumber++
                    val bmpW = bitmap.width.coerceAtLeast(1)
                    val bmpH = bitmap.height.coerceAtLeast(1)

                    val (pageW, pageH, destRect) = when (fitMode) {
                        ImageToPdfFitMode.A4_FIT -> {
                            val pw = A4_WIDTH_PT
                            val ph = A4_HEIGHT_PT
                            val availW = pw - (IMAGE_A4_MARGIN_PT * 2f)
                            val availH = ph - (IMAGE_A4_MARGIN_PT * 2f)
                            val scale = min(availW / bmpW.toFloat(), availH / bmpH.toFloat())
                            val drawW = bmpW * scale
                            val drawH = bmpH * scale
                            val left = (pw - drawW) / 2f
                            val top = (ph - drawH) / 2f
                            Triple(pw, ph, RectF(left, top, left + drawW, top + drawH))
                        }

                        ImageToPdfFitMode.ORIGINAL_SIZE -> {
                            val maxSide = max(bmpW, bmpH)
                            val scale = if (maxSide > MAX_ORIGINAL_PDF_SIDE_PT) {
                                MAX_ORIGINAL_PDF_SIDE_PT.toFloat() / maxSide.toFloat()
                            } else {
                                1f
                            }
                            val pw = (bmpW * scale).roundToInt().coerceAtLeast(72)
                            val ph = (bmpH * scale).roundToInt().coerceAtLeast(72)
                            Triple(pw, ph, RectF(0f, 0f, pw.toFloat(), ph.toFloat()))
                        }
                    }

                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber).create()
                    val page = pdfDocument.startPage(pageInfo)
                    page.canvas.drawColor(Color.WHITE)
                    page.canvas.drawBitmap(bitmap, null, destRect, bitmapPaint)
                    pdfDocument.finishPage(page)
                } finally {
                    bitmap.recycle()
                }
            }

            writePdfDocument(pdfDocument, targetPdfUri)
            Result.success(
                ConversionResult(
                    outputUri = targetPdfUri,
                    outputCount = pageNumber,
                    summaryDetail = "$pageNumber pages"
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            runCatching { pdfDocument.close() }
        }
    }

    // -------------------------------------------------------------------------
    // 2. PDF -> Images
    // -------------------------------------------------------------------------

    suspend fun pdfToImages(
        sourcePdfUri: Uri,
        targetTreeUri: Uri,
        pageIndices: List<Int>?,
        format: ImageExportFormat,
        baseName: String
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        var pfd: ParcelFileDescriptor? = null
        var tempFile: File? = null
        var renderer: PdfRenderer? = null

        try {
            pfd = openSeekableDescriptor(sourcePdfUri) { temp -> tempFile = temp }
                ?: throw IOException("Unable to open PDF descriptor for $sourcePdfUri")
            renderer = try {
                PdfRenderer(pfd)
            } catch (e: Exception) {
                if (e is SecurityException) throw e
                runCatching { pfd?.close() }
                val copied = copyStreamToTempFile(sourcePdfUri, "conv_img_") ?: throw e
                tempFile = copied
                pfd = ParcelFileDescriptor.open(copied, ParcelFileDescriptor.MODE_READ_ONLY)
                PdfRenderer(pfd)
            }

            val totalPages = renderer.pageCount
            if (totalPages <= 0) {
                throw IllegalStateException("PDF document has no pages.")
            }

            val targetPages = pageIndices ?: (0 until totalPages).toList()
            if (targetPages.isEmpty()) {
                throw IllegalArgumentException("No pages selected for image export.")
            }
            for (idx in targetPages) {
                if (idx !in 0 until totalPages) {
                    throw IndexOutOfBoundsException(
                        "Page index $idx out of bounds for $totalPages pages."
                    )
                }
            }

            val treeDocId = DocumentsContract.getTreeDocumentId(targetTreeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(targetTreeUri, treeDocId)
            val safeBase = sanitizeBaseFileName(baseName)
            val compressFormat = when (format) {
                ImageExportFormat.PNG -> Bitmap.CompressFormat.PNG
                ImageExportFormat.JPG -> Bitmap.CompressFormat.JPEG
            }
            val compressQuality = when (format) {
                ImageExportFormat.PNG -> 100
                ImageExportFormat.JPG -> 92
            }

            var exportedCount = 0
            for (pageIndex in targetPages) {
                coroutineContext.ensureActive()
                val page = renderer.openPage(pageIndex)
                var bitmap: Bitmap? = null
                try {
                    val pageW = page.width.coerceAtLeast(1)
                    val pageH = page.height.coerceAtLeast(1)
                    val aspect = pageW.toFloat() / pageH.toFloat()

                    var outW = PDF_TO_IMAGE_TARGET_WIDTH_PX
                    var outH = (outW / aspect).roundToInt().coerceAtLeast(64)
                    if (outH > PDF_TO_IMAGE_MAX_HEIGHT_PX) {
                        outH = PDF_TO_IMAGE_MAX_HEIGHT_PX
                        outW = (outH * aspect).roundToInt().coerceIn(64, PDF_TO_IMAGE_TARGET_WIDTH_PX)
                    }

                    bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                    Canvas(bitmap).drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                    val fileName = "${safeBase}_page_${pageIndex + 1}.${format.extension}"
                    val docUri = DocumentsContract.createDocument(
                        appContext.contentResolver,
                        parentDocUri,
                        format.mimeType,
                        fileName
                    ) ?: throw IOException("Unable to create document $fileName in selected folder.")

                    val outStream = openOutputStream(docUri)
                        ?: throw IOException("Unable to open output stream for $fileName.")
                    outStream.use { out ->
                        runCatching { (out as? FileOutputStream)?.channel?.truncate(0L) }
                        if (!bitmap.compress(compressFormat, compressQuality, out)) {
                            throw IOException("Failed to encode image $fileName.")
                        }
                        out.flush()
                    }
                    exportedCount++
                } finally {
                    bitmap?.recycle()
                    page.close()
                }
            }

            Result.success(
                ConversionResult(
                    outputUri = targetTreeUri,
                    outputCount = exportedCount,
                    summaryDetail = "$exportedCount ${format.extension.uppercase(Locale.US)} images"
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
            runCatching { tempFile?.delete() }
        }
    }

    // -------------------------------------------------------------------------
    // 3. Markdown -> PDF
    // -------------------------------------------------------------------------

    suspend fun markdownToPdf(
        sourceMdUri: Uri,
        targetPdfUri: Uri
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        try {
            val rawMarkdown = MarkdownEngine.loadMarkdown(appContext, sourceMdUri).getOrThrow()
            val blocks = MarkdownEngine.parseBlocks(rawMarkdown)

            val pdfDocument = PdfDocument()
            try {
                val paginator = EditorialA4Paginator(pdfDocument)
                if (blocks.isEmpty()) {
                    paginator.ensurePageStarted()
                } else {
                    for (block in blocks) {
                        coroutineContext.ensureActive()
                        when (block) {
                            is MarkdownEngine.MdBlock.Heading -> {
                                paginator.drawHeading(
                                    level = block.level,
                                    text = parseMarkdownInlineSpans(block.text)
                                )
                            }

                            is MarkdownEngine.MdBlock.Paragraph -> {
                                paginator.drawParagraph(
                                    text = parseMarkdownInlineSpans(block.text)
                                )
                            }

                            is MarkdownEngine.MdBlock.BulletItem -> {
                                paginator.drawListItem(
                                    marker = "•",
                                    indentLevel = block.indent,
                                    text = parseMarkdownInlineSpans(block.text)
                                )
                            }

                            is MarkdownEngine.MdBlock.NumberedItem -> {
                                paginator.drawListItem(
                                    marker = "${block.number}.",
                                    indentLevel = 0,
                                    text = parseMarkdownInlineSpans(block.text)
                                )
                            }

                            is MarkdownEngine.MdBlock.Quote -> {
                                paginator.drawQuote(
                                    text = parseMarkdownInlineSpans(block.text)
                                )
                            }

                            is MarkdownEngine.MdBlock.CodeBlock -> {
                                paginator.drawCodeBlock(block.code)
                            }

                            is MarkdownEngine.MdBlock.Table -> {
                                val tableRows = buildList {
                                    if (block.headers.isNotEmpty()) {
                                        add(block.headers.map { stripMarkdownInline(it) })
                                    }
                                    block.rows.forEach { row ->
                                        add(row.map { stripMarkdownInline(it) })
                                    }
                                }
                                paginator.drawTable(
                                    rows = tableRows,
                                    hasHeaderRow = block.headers.isNotEmpty()
                                )
                            }

                            MarkdownEngine.MdBlock.ThematicBreak -> {
                                paginator.drawThematicBreak()
                            }
                        }
                    }
                }
                val pageCount = paginator.finish()
                writePdfDocument(pdfDocument, targetPdfUri)
                Result.success(
                    ConversionResult(
                        outputUri = targetPdfUri,
                        outputCount = pageCount,
                        summaryDetail = "$pageCount pages"
                    )
                )
            } finally {
                runCatching { pdfDocument.close() }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    // -------------------------------------------------------------------------
    // 4. PDF -> Markdown
    // -------------------------------------------------------------------------

    suspend fun pdfToMarkdown(
        sourcePdfUri: Uri,
        targetMdUri: Uri
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        try {
            val pages = extractPdfPagesText(sourcePdfUri)
            val markdown = buildString {
                pages.forEachIndexed { idx, rawPageText ->
                    if (idx > 0) append("\n\n")
                    append("## Page ${idx + 1}\n\n")
                    val normalized = normalizeExtractedParagraphs(rawPageText)
                    if (normalized.isNotEmpty()) {
                        append(normalized)
                    }
                }
            }
            writeUtf8Text(targetMdUri, markdown)
            Result.success(
                ConversionResult(
                    outputUri = targetMdUri,
                    outputCount = pages.size,
                    summaryDetail = "${pages.size} pages"
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    // -------------------------------------------------------------------------
    // 5. Text (.txt) -> PDF
    // -------------------------------------------------------------------------

    suspend fun textToPdf(
        sourceTxtUri: Uri,
        targetPdfUri: Uri
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        try {
            val rawText = readUtf8Text(sourceTxtUri)
            val normalized = rawText
                .removePrefix("\uFEFF")
                .replace("\r\n", "\n")
                .replace('\r', '\n')

            val pdfDocument = PdfDocument()
            try {
                val paginator = EditorialA4Paginator(pdfDocument)
                val paragraphs = normalized.split(Regex("\n{2,}"))
                var wroteAny = false
                for (para in paragraphs) {
                    coroutineContext.ensureActive()
                    val trimmed = para.trimEnd()
                    if (trimmed.isBlank()) continue
                    paginator.drawParagraph(trimmed)
                    wroteAny = true
                }
                if (!wroteAny) {
                    paginator.ensurePageStarted()
                }
                val pageCount = paginator.finish()
                writePdfDocument(pdfDocument, targetPdfUri)
                Result.success(
                    ConversionResult(
                        outputUri = targetPdfUri,
                        outputCount = pageCount,
                        summaryDetail = "$pageCount pages"
                    )
                )
            } finally {
                runCatching { pdfDocument.close() }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    // -------------------------------------------------------------------------
    // 6. PDF -> Text (.txt)
    // -------------------------------------------------------------------------

    suspend fun pdfToText(
        sourcePdfUri: Uri,
        targetTxtUri: Uri
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        try {
            val pages = extractPdfPagesText(sourcePdfUri)
            val plainText = pages.joinToString(separator = "\n\n") { it.trim() }
            writeUtf8Text(targetTxtUri, plainText)
            Result.success(
                ConversionResult(
                    outputUri = targetTxtUri,
                    outputCount = pages.size,
                    summaryDetail = "${pages.size} pages"
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    // -------------------------------------------------------------------------
    // 7. Word (.docx) -> PDF
    // -------------------------------------------------------------------------

    suspend fun docxToPdf(
        sourceDocxUri: Uri,
        targetPdfUri: Uri
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        try {
            val zipBytes = readBoundedBytes(sourceDocxUri, MAX_DOCX_ZIP_BYTES)
            val parsed = parseDocxBlocksFromZip(zipBytes)

            val pdfDocument = PdfDocument()
            try {
                val paginator = EditorialA4Paginator(pdfDocument)
                if (parsed.blocks.isEmpty()) {
                    paginator.ensurePageStarted()
                } else {
                    for (block in parsed.blocks) {
                        coroutineContext.ensureActive()
                        when (block) {
                            is DocxBlock.Heading -> {
                                paginator.drawHeading(
                                    level = block.level,
                                    text = runsToSpannable(block.runs)
                                )
                            }

                            is DocxBlock.Paragraph -> {
                                if (block.runs.isEmpty()) {
                                    paginator.addVerticalSpace(8f)
                                } else {
                                    paginator.drawParagraph(runsToSpannable(block.runs))
                                }
                            }

                            is DocxBlock.ListItem -> {
                                paginator.drawListItem(
                                    marker = "•",
                                    indentLevel = block.level,
                                    text = runsToSpannable(block.runs)
                                )
                            }

                            is DocxBlock.Table -> {
                                paginator.drawTable(
                                    rows = block.rows,
                                    hasHeaderRow = block.rows.size > 1
                                )
                            }

                            is DocxBlock.Image -> {
                                val imageBytes = parsed.media[block.mediaPath]
                                if (imageBytes != null && imageBytes.isNotEmpty()) {
                                    val bitmap = decodeDownsampledBitmapFromBytes(
                                        imageBytes,
                                        MAX_DOCX_EMBEDDED_IMAGE_SIDE
                                    )
                                    if (bitmap != null) {
                                        try {
                                            paginator.drawBitmap(bitmap)
                                        } finally {
                                            bitmap.recycle()
                                        }
                                    }
                                }
                            }

                            DocxBlock.PageBreak -> {
                                paginator.forceNewPage()
                            }
                        }
                    }
                }
                val pageCount = paginator.finish()
                writePdfDocument(pdfDocument, targetPdfUri)
                Result.success(
                    ConversionResult(
                        outputUri = targetPdfUri,
                        outputCount = pageCount,
                        summaryDetail = "$pageCount pages"
                    )
                )
            } finally {
                runCatching { pdfDocument.close() }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    // -------------------------------------------------------------------------
    // 8. PDF -> Word (.docx)
    // -------------------------------------------------------------------------

    suspend fun pdfToDocx(
        sourcePdfUri: Uri,
        targetDocxUri: Uri
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        try {
            val pages = extractPdfPagesText(sourcePdfUri)
            val docxBytes = buildDocxBytes(pages)
            writeBytes(targetDocxUri, docxBytes)
            Result.success(
                ConversionResult(
                    outputUri = targetDocxUri,
                    outputCount = pages.size,
                    summaryDetail = "${pages.size} pages"
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    // -------------------------------------------------------------------------
    // PDFBox Text Extraction
    // -------------------------------------------------------------------------

    private suspend fun extractPdfPagesText(sourcePdfUri: Uri): List<String> {
        ensurePdfBoxInitialized()
        val input = openInputStream(sourcePdfUri)
            ?: throw IOException("Unable to open PDF input stream: $sourcePdfUri")

        return input.use { stream ->
            PDDocument.load(stream, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                val totalPages = doc.numberOfPages
                if (totalPages <= 0) {
                    throw IllegalStateException("PDF document has no pages.")
                }
                val result = ArrayList<String>(totalPages)
                for (pageNum in 1..totalPages) {
                    kotlin.coroutines.coroutineContext.ensureActive()
                    val stripper = PDFTextStripper().apply {
                        sortByPosition = true
                        startPage = pageNum
                        endPage = pageNum
                    }
                    val text = runCatching { stripper.getText(doc) }
                        .getOrDefault("")
                        .replace("\r\n", "\n")
                        .replace('\r', '\n')
                    result.add(text)
                }
                result
            }
        }
    }

    // -------------------------------------------------------------------------
    // Bitmap Decoding Helpers
    // -------------------------------------------------------------------------

    private fun decodeDownsampledBitmap(uri: Uri, maxSidePx: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: return null

        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(srcW, srcH, maxSidePx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val rawBitmap = openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val exifOrientation = runCatching {
            openInputStream(uri)?.use { stream ->
                android.media.ExifInterface(stream).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: android.media.ExifInterface.ORIENTATION_NORMAL

        return applyExifOrientation(rawBitmap, exifOrientation)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = android.graphics.Matrix()
        when (orientation) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            android.media.ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            android.media.ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) {
                bitmap.recycle()
            }
            rotated
        }.getOrDefault(bitmap)
    }

    private fun decodeDownsampledBitmapFromBytes(bytes: ByteArray, maxSidePx: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(srcW, srcH, maxSidePx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }

    private fun computeInSampleSize(width: Int, height: Int, maxSidePx: Int): Int {
        var sampleSize = 1
        var longest = max(width, height)
        while (longest / sampleSize > maxSidePx) {
            sampleSize *= 2
        }
        return sampleSize.coerceAtLeast(1)
    }

    // -------------------------------------------------------------------------
    // Inline Text Span Builders
    // -------------------------------------------------------------------------

    private fun runsToSpannable(runs: List<DocxRun>): CharSequence {
        val ssb = SpannableStringBuilder()
        for (run in runs) {
            if (run.text.isEmpty()) continue
            val start = ssb.length
            ssb.append(run.text)
            val end = ssb.length
            val style = when {
                run.bold && run.italic -> Typeface.BOLD_ITALIC
                run.bold -> Typeface.BOLD
                run.italic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            if (style != Typeface.NORMAL) {
                ssb.setSpan(StyleSpan(style), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return ssb
    }

    private fun parseMarkdownInlineSpans(raw: String): CharSequence {
        val ssb = SpannableStringBuilder()
        var idx = 0
        val len = raw.length
        while (idx < len) {
            // Inline code `code`
            if (raw[idx] == '`') {
                val close = raw.indexOf('`', idx + 1)
                if (close > idx + 1) {
                    val start = ssb.length
                    ssb.append(raw, idx + 1, close)
                    ssb.setSpan(
                        TypefaceSpan("monospace"),
                        start,
                        ssb.length,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    idx = close + 1
                    continue
                }
            }
            // Bold **text** or __text__
            if (idx + 3 < len &&
                ((raw[idx] == '*' && raw[idx + 1] == '*') ||
                    (raw[idx] == '_' && raw[idx + 1] == '_'))
            ) {
                val marker = raw.substring(idx, idx + 2)
                val close = raw.indexOf(marker, idx + 2)
                if (close > idx + 2) {
                    val start = ssb.length
                    ssb.append(raw, idx + 2, close)
                    ssb.setSpan(
                        StyleSpan(Typeface.BOLD),
                        start,
                        ssb.length,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    idx = close + 2
                    continue
                }
            }
            // Italic *text*
            if (raw[idx] == '*' && idx + 2 < len && raw[idx + 1] != ' ') {
                val close = raw.indexOf('*', idx + 1)
                if (close > idx + 1) {
                    val start = ssb.length
                    ssb.append(raw, idx + 1, close)
                    ssb.setSpan(
                        StyleSpan(Typeface.ITALIC),
                        start,
                        ssb.length,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    idx = close + 1
                    continue
                }
            }
            // Link [label](url)
            if (raw[idx] == '[') {
                val closeBracket = raw.indexOf(']', idx + 1)
                if (closeBracket > idx + 1 &&
                    closeBracket + 1 < len &&
                    raw[closeBracket + 1] == '('
                ) {
                    val closeParen = raw.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 1) {
                        ssb.append(raw, idx + 1, closeBracket)
                        idx = closeParen + 1
                        continue
                    }
                }
            }
            ssb.append(raw[idx])
            idx++
        }
        return ssb
    }

    private fun stripMarkdownInline(raw: String): String {
        return parseMarkdownInlineSpans(raw).toString()
    }

    // -------------------------------------------------------------------------
    // Editorial A4 Paginator (Android PdfDocument + StaticLayout)
    // -------------------------------------------------------------------------

    private class EditorialA4Paginator(private val pdfDocument: PdfDocument) {
        private var currentPage: PdfDocument.Page? = null
        private var currentPageNumber: Int = 0
        private var cursorY: Float = MARGIN_TOP

        private val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 34, 40)
            textSize = 11f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }

        private val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 22, 28)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        private val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(74, 82, 92)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        }

        private val codePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(34, 40, 49)
            textSize = 9.2f
            typeface = Typeface.MONOSPACE
        }

        private val tableHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(22, 26, 32)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        private val tableCellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(36, 40, 48)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        private val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(130, 136, 145)
            textSize = 8.5f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(208, 213, 221)
            strokeWidth = 0.8f
        }

        private val quoteBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(120, 132, 150)
            style = Paint.Style.FILL
        }

        private val codeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(245, 246, 248)
            style = Paint.Style.FILL
        }

        private val tableHeaderBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(238, 241, 246)
            style = Paint.Style.FILL
        }

        private val tableBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(198, 204, 214)
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }

        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        fun ensurePageStarted() {
            if (currentPage == null) {
                startNewPage()
            }
        }

        fun forceNewPage() {
            if (currentPage != null) {
                startNewPage()
            } else {
                startNewPage()
            }
        }

        fun addVerticalSpace(points: Float) {
            ensurePageStarted()
            cursorY += points
            if (cursorY > CONTENT_BOTTOM) {
                startNewPage()
            }
        }

        fun drawHeading(level: Int, text: CharSequence) {
            if (text.isBlank()) return
            ensurePageStarted()
            val clampedLevel = level.coerceIn(1, 6)
            val fontSize = when (clampedLevel) {
                1 -> 20f
                2 -> 16.5f
                3 -> 14f
                4 -> 12.5f
                else -> 11.5f
            }
            val topSpace = if (cursorY > MARGIN_TOP + 2f) {
                when (clampedLevel) {
                    1 -> 14f
                    2 -> 12f
                    else -> 9f
                }
            } else {
                0f
            }

            headingPaint.textSize = fontSize
            val layout = buildStaticLayout(text, headingPaint, CONTENT_WIDTH.toInt(), 1.18f)

            // Avoid orphaned heading at the bottom of a page.
            if (cursorY + topSpace + layout.height + 28f > CONTENT_BOTTOM && cursorY > MARGIN_TOP + 2f) {
                startNewPage()
            } else {
                cursorY += topSpace
            }

            drawPaginatedLayout(layout, MARGIN_LEFT)

            if (clampedLevel <= 2) {
                val canvas = currentPage!!.canvas
                cursorY += 3f
                canvas.drawLine(MARGIN_LEFT, cursorY, A4_WIDTH_PT - MARGIN_RIGHT, cursorY, dividerPaint)
                cursorY += 7f
            } else {
                cursorY += 6f
            }
        }

        fun drawParagraph(text: CharSequence) {
            if (text.isBlank()) return
            ensurePageStarted()
            val layout = buildStaticLayout(text, bodyPaint, CONTENT_WIDTH.toInt(), 1.32f)
            drawPaginatedLayout(layout, MARGIN_LEFT)
            cursorY += 8f
        }

        fun drawListItem(marker: String, indentLevel: Int, text: CharSequence) {
            if (text.isBlank()) return
            ensurePageStarted()
            val extraIndent = (indentLevel.coerceIn(0, 4) * 14f)
            val markerX = MARGIN_LEFT + 8f + extraIndent
            val markerWidth = max(14f, bodyPaint.measureText(marker) + 6f)
            val textX = markerX + markerWidth
            val availWidth = (A4_WIDTH_PT - MARGIN_RIGHT - textX).toInt().coerceAtLeast(80)
            val layout = buildStaticLayout(text, bodyPaint, availWidth, 1.28f)

            if (cursorY + layout.getLineBottom(0) > CONTENT_BOTTOM) {
                startNewPage()
            }

            val firstBaseline = cursorY + layout.getLineBaseline(0)
            currentPage!!.canvas.drawText(marker, markerX, firstBaseline, bodyPaint)
            drawPaginatedLayout(layout, textX)
            cursorY += 4.5f
        }

        fun drawQuote(text: CharSequence) {
            if (text.isBlank()) return
            ensurePageStarted()
            val quoteLeft = MARGIN_LEFT + 14f
            val availWidth = (CONTENT_WIDTH - 18f).toInt().coerceAtLeast(80)
            val layout = buildStaticLayout(text, quotePaint, availWidth, 1.28f)

            drawPaginatedLayout(
                layout = layout,
                leftX = quoteLeft,
                onSliceDrawn = { canvas, topY, sliceHeight ->
                    canvas.drawRect(
                        MARGIN_LEFT + 4f,
                        topY + 1f,
                        MARGIN_LEFT + 7f,
                        topY + sliceHeight - 1f,
                        quoteBarPaint
                    )
                }
            )
            cursorY += 8f
        }

        fun drawCodeBlock(code: String) {
            ensurePageStarted()
            val text = code.ifEmpty { " " }
            val padding = 8f
            val availWidth = (CONTENT_WIDTH - padding * 2f).toInt().coerceAtLeast(80)
            val layout = buildStaticLayout(text, codePaint, availWidth, 1.22f)

            drawPaginatedLayout(
                layout = layout,
                leftX = MARGIN_LEFT + padding,
                preSliceDraw = { canvas, topY, sliceHeight ->
                    val rect = RectF(
                        MARGIN_LEFT,
                        topY - 3f,
                        A4_WIDTH_PT - MARGIN_RIGHT,
                        topY + sliceHeight + 3f
                    )
                    canvas.drawRoundRect(rect, 4f, 4f, codeBgPaint)
                }
            )
            cursorY += 10f
        }

        fun drawTable(rows: List<List<String>>, hasHeaderRow: Boolean) {
            if (rows.isEmpty()) return
            ensurePageStarted()
            val colCount = rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: return
            val colWidth = CONTENT_WIDTH / colCount.toFloat()
            val cellPadH = 5f
            val cellPadV = 4f
            val textWidth = (colWidth - cellPadH * 2f).toInt().coerceAtLeast(24)

            rows.forEachIndexed { rowIdx, rawRow ->
                val isHeader = hasHeaderRow && rowIdx == 0
                val paint = if (isHeader) tableHeaderPaint else tableCellPaint
                val cellLayouts = List(colCount) { colIdx ->
                    val cellText = rawRow.getOrNull(colIdx).orEmpty()
                    buildStaticLayout(cellText, paint, textWidth, 1.15f)
                }
                val rowHeight = (cellLayouts.maxOfOrNull { it.height } ?: 12) + (cellPadV * 2f)

                if (cursorY + rowHeight > CONTENT_BOTTOM && cursorY > MARGIN_TOP + 2f) {
                    startNewPage()
                }

                val canvas = currentPage!!.canvas
                val top = cursorY
                val bottom = top + rowHeight

                if (isHeader) {
                    canvas.drawRect(MARGIN_LEFT, top, A4_WIDTH_PT - MARGIN_RIGHT, bottom, tableHeaderBgPaint)
                }

                for (colIdx in 0 until colCount) {
                    val cellLeft = MARGIN_LEFT + (colIdx * colWidth)
                    val cellRight = cellLeft + colWidth
                    canvas.drawRect(cellLeft, top, cellRight, bottom, tableBorderPaint)

                    val layout = cellLayouts[colIdx]
                    canvas.save()
                    canvas.clipRect(cellLeft + cellPadH, top + cellPadV, cellRight - cellPadH, bottom - cellPadV)
                    canvas.translate(cellLeft + cellPadH, top + cellPadV)
                    layout.draw(canvas)
                    canvas.restore()
                }

                cursorY = bottom
            }
            cursorY += 10f
        }

        fun drawThematicBreak() {
            ensurePageStarted()
            if (cursorY + 14f > CONTENT_BOTTOM) {
                startNewPage()
            }
            cursorY += 6f
            currentPage!!.canvas.drawLine(
                MARGIN_LEFT,
                cursorY,
                A4_WIDTH_PT - MARGIN_RIGHT,
                cursorY,
                dividerPaint
            )
            cursorY += 10f
        }

        fun drawBitmap(bitmap: Bitmap) {
            ensurePageStarted()
            val bmpW = bitmap.width.coerceAtLeast(1).toFloat()
            val bmpH = bitmap.height.coerceAtLeast(1).toFloat()
            val maxW = CONTENT_WIDTH
            val maxH = (CONTENT_BOTTOM - MARGIN_TOP) * 0.72f
            val scale = min(1f, min(maxW / bmpW, maxH / bmpH))
            val drawW = bmpW * scale
            val drawH = bmpH * scale

            if (cursorY + drawH > CONTENT_BOTTOM && cursorY > MARGIN_TOP + 2f) {
                startNewPage()
            }

            val left = MARGIN_LEFT + (CONTENT_WIDTH - drawW) / 2f
            val dest = RectF(left, cursorY, left + drawW, cursorY + drawH)
            currentPage!!.canvas.drawBitmap(bitmap, null, dest, bitmapPaint)
            cursorY += drawH + 10f
        }

        fun finish(): Int {
            currentPage?.let { page ->
                drawFooter(page.canvas, currentPageNumber)
                pdfDocument.finishPage(page)
                currentPage = null
            }
            return currentPageNumber
        }

        private fun startNewPage() {
            currentPage?.let { prev ->
                drawFooter(prev.canvas, currentPageNumber)
                pdfDocument.finishPage(prev)
            }
            currentPageNumber++
            val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, currentPageNumber).create()
            currentPage = pdfDocument.startPage(pageInfo).apply {
                canvas.drawColor(Color.WHITE)
            }
            cursorY = MARGIN_TOP
        }

        private fun drawFooter(canvas: Canvas, pageNum: Int) {
            canvas.drawText(
                pageNum.toString(),
                A4_WIDTH_PT / 2f,
                A4_HEIGHT_PT - 22f,
                footerPaint
            )
        }

        private fun drawPaginatedLayout(
            layout: StaticLayout,
            leftX: Float,
            preSliceDraw: ((Canvas, Float, Float) -> Unit)? = null,
            onSliceDrawn: ((Canvas, Float, Float) -> Unit)? = null
        ) {
            val totalLines = layout.lineCount
            if (totalLines <= 0) return

            var startLine = 0
            while (startLine < totalLines) {
                val sliceTopInLayout = layout.getLineTop(startLine).toFloat()
                val availableHeight = CONTENT_BOTTOM - cursorY

                var endLine = startLine
                while (endLine < totalLines) {
                    val candidateHeight = layout.getLineBottom(endLine) - sliceTopInLayout
                    if (candidateHeight <= availableHeight) {
                        endLine++
                    } else {
                        break
                    }
                }

                if (endLine == startLine) {
                    if (cursorY > MARGIN_TOP + 2f) {
                        startNewPage()
                        continue
                    } else {
                        // Single line taller than entire page: force draw at least 1 line.
                        endLine = startLine + 1
                    }
                }

                val sliceBottomInLayout = layout.getLineBottom(endLine - 1).toFloat()
                val sliceHeight = (sliceBottomInLayout - sliceTopInLayout).coerceAtLeast(1f)
                val canvas = currentPage!!.canvas

                preSliceDraw?.invoke(canvas, cursorY, sliceHeight)

                canvas.save()
                canvas.clipRect(
                    leftX - 2f,
                    cursorY,
                    A4_WIDTH_PT - MARGIN_RIGHT + 2f,
                    cursorY + sliceHeight
                )
                canvas.translate(leftX, cursorY - sliceTopInLayout)
                layout.draw(canvas)
                canvas.restore()

                onSliceDrawn?.invoke(canvas, cursorY, sliceHeight)

                cursorY += sliceHeight
                startLine = endLine

                if (startLine < totalLines) {
                    startNewPage()
                }
            }
        }

        private fun buildStaticLayout(
            text: CharSequence,
            paint: TextPaint,
            widthPx: Int,
            lineSpacingMult: Float
        ): StaticLayout {
            return StaticLayout.Builder
                .obtain(text, 0, text.length, paint, widthPx.coerceAtLeast(16))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, lineSpacingMult)
                .setIncludePad(false)
                .build()
        }

        private companion object {
            const val MARGIN_LEFT = 48f
            const val MARGIN_RIGHT = 48f
            const val MARGIN_TOP = 50f
            const val MARGIN_BOTTOM = 48f
            const val CONTENT_WIDTH = A4_WIDTH_PT - MARGIN_LEFT - MARGIN_RIGHT
            const val CONTENT_BOTTOM = A4_HEIGHT_PT - MARGIN_BOTTOM
        }
    }

    // -------------------------------------------------------------------------
    // Stream & File Helpers
    // -------------------------------------------------------------------------

    private fun ensurePdfBoxInitialized() {
        runCatching { PDFBoxResourceLoader.init(appContext) }
    }

    private fun writePdfDocument(pdfDocument: PdfDocument, targetUri: Uri) {
        val outputStream = openOutputStream(targetUri)
            ?: throw IOException("Unable to open output stream for $targetUri")
        outputStream.use { out ->
            runCatching { (out as? FileOutputStream)?.channel?.truncate(0L) }
            pdfDocument.writeTo(out)
            out.flush()
        }
    }

    private fun readUtf8Text(uri: Uri): String {
        val input = openInputStream(uri)
            ?: throw IOException("Unable to open input stream for $uri")
        return input.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun writeUtf8Text(uri: Uri, content: String) {
        writeBytes(uri, content.toByteArray(Charsets.UTF_8))
    }

    private fun readBoundedBytes(uri: Uri, maxBytes: Int): ByteArray {
        val input = openInputStream(uri)
            ?: throw IOException("Unable to open input stream for $uri")
        return input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) {
                    throw IOException("File exceeds maximum supported offline size (${maxBytes / (1024 * 1024)} MB).")
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
    }

    private fun writeBytes(uri: Uri, bytes: ByteArray) {
        val outputStream = openOutputStream(uri)
            ?: throw IOException("Unable to open output stream for $uri")
        outputStream.use { out ->
            runCatching { (out as? FileOutputStream)?.channel?.truncate(0L) }
            out.write(bytes)
            out.flush()
        }
    }

    private fun openSeekableDescriptor(
        uri: Uri,
        onTempCreated: (File) -> Unit
    ): ParcelFileDescriptor? {
        if (uri.scheme == "file" && uri.path != null) {
            val file = File(uri.path!!)
            if (file.exists()) {
                return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            }
        }
        val direct = runCatching {
            appContext.contentResolver.openFileDescriptor(uri, "r")
        }.getOrNull()
        if (direct != null) return direct

        val assetFd = runCatching {
            appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.parcelFileDescriptor
        }.getOrNull()
        if (assetFd != null) return assetFd

        val temp = copyStreamToTempFile(uri, "conv_src_") ?: return null
        onTempCreated(temp)
        return ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun copyStreamToTempFile(uri: Uri, prefix: String): File? {
        val stream = openInputStream(uri) ?: return null
        val temp = File.createTempFile(prefix, ".pdf", appContext.cacheDir)
        return try {
            stream.use { input ->
                FileOutputStream(temp).use { output ->
                    input.copyTo(output)
                }
            }
            temp
        } catch (_: Throwable) {
            runCatching { temp.delete() }
            null
        }
    }

    private fun openInputStream(uri: Uri): InputStream? {
        return runCatching {
            if (uri.scheme == "file" && uri.path != null) {
                File(uri.path!!).inputStream()
            } else {
                appContext.contentResolver.openInputStream(uri)
            }
        }.getOrNull()
    }

    private fun openOutputStream(uri: Uri): OutputStream? {
        if (uri.scheme == "file" && uri.path != null) {
            return FileOutputStream(File(uri.path!!))
        }
        val resolver = appContext.contentResolver
        return runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: runCatching { resolver.openOutputStream(uri, "w") }.getOrNull()
            ?: resolver.openOutputStream(uri)
    }

    // -------------------------------------------------------------------------
    // Pure-Kotlin OpenXML (.docx) Models, Builder & Parser (JVM-testable!)
    // -------------------------------------------------------------------------

    internal data class DocxRun(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false
    )

    internal sealed class DocxBlock {
        data class Heading(val level: Int, val runs: List<DocxRun>) : DocxBlock()
        data class Paragraph(val runs: List<DocxRun>) : DocxBlock()
        data class ListItem(val level: Int, val runs: List<DocxRun>) : DocxBlock()
        data class Table(val rows: List<List<String>>) : DocxBlock()
        data class Image(val mediaPath: String) : DocxBlock()
        data object PageBreak : DocxBlock()
    }

    internal data class ParsedDocxDocument(
        val blocks: List<DocxBlock>,
        val media: Map<String, ByteArray>
    )

    companion object {
        private const val A4_WIDTH_PT = 595
        private const val A4_HEIGHT_PT = 842
        private const val IMAGE_A4_MARGIN_PT = 24f
        private const val MAX_ORIGINAL_PDF_SIDE_PT = 1440
        private const val MAX_IMAGE_DECODE_SIDE = 2048
        private const val MAX_DOCX_EMBEDDED_IMAGE_SIDE = 1600
        private const val PDF_TO_IMAGE_TARGET_WIDTH_PX = 1240
        private const val PDF_TO_IMAGE_MAX_HEIGHT_PX = 2480

        private const val MAX_DOCX_ZIP_BYTES = 40 * 1024 * 1024
        private const val MAX_DOCX_XML_BYTES = 12 * 1024 * 1024
        private const val MAX_DOCX_SINGLE_MEDIA_BYTES = 8 * 1024 * 1024
        private const val MAX_DOCX_TOTAL_MEDIA_BYTES = 24 * 1024 * 1024

        internal fun sanitizeBaseFileName(raw: String): String {
            val withoutExt = raw.trim().substringBeforeLast('.', raw.trim())
            val cleaned = withoutExt
                .replace(Regex("""[\\/:*?"<>|\s]+"""), "_")
                .trim('_')
            return cleaned.ifEmpty { "document" }
        }

        internal fun normalizeExtractedParagraphs(rawPageText: String): String {
            if (rawPageText.isBlank()) return ""
            val lines = rawPageText
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .split('\n')

            val paragraphs = mutableListOf<String>()
            val current = StringBuilder()

            for (rawLine in lines) {
                val trimmed = rawLine.trim()
                if (trimmed.isEmpty()) {
                    if (current.isNotEmpty()) {
                        paragraphs.add(current.toString().trim())
                        current.setLength(0)
                    }
                } else {
                    if (current.isNotEmpty()) {
                        current.append(' ')
                    }
                    current.append(trimmed)
                }
            }
            if (current.isNotEmpty()) {
                paragraphs.add(current.toString().trim())
            }
            return paragraphs.joinToString("\n\n")
        }

        /**
         * Generates a standards-compliant OpenXML (.docx) ZIP archive in memory from
         * per-page extracted text, with proper XML escaping and page breaks between pages.
         */
        internal fun buildDocxBytes(pages: List<String>): ByteArray {
            val out = ByteArrayOutputStream()
            ZipOutputStream(out).use { zip ->
                writeZipTextEntry(zip, "[Content_Types].xml", CONTENT_TYPES_XML)
                writeZipTextEntry(zip, "_rels/.rels", ROOT_RELS_XML)
                writeZipTextEntry(zip, "word/_rels/document.xml.rels", DOCUMENT_RELS_XML)
                writeZipTextEntry(zip, "word/styles.xml", STYLES_XML)
                writeZipTextEntry(zip, "word/document.xml", buildDocumentXml(pages))
            }
            return out.toByteArray()
        }

        /**
         * Parses a .docx ZIP archive into structured blocks (headings, paragraphs, lists,
         * tables, embedded image references, and page breaks) plus bounded media blobs.
         */
        internal fun parseDocxBlocksFromZip(bytes: ByteArray): ParsedDocxDocument {
            var documentXmlBytes: ByteArray? = null
            var relsXmlBytes: ByteArray? = null
            val media = LinkedHashMap<String, ByteArray>()
            var totalMediaBytes = 0

            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (!entry.isDirectory) {
                        val name = entry.name.replace('\\', '/').trimStart('/')
                        when {
                            name.equals("word/document.xml", ignoreCase = true) -> {
                                documentXmlBytes = readZipEntryBounded(zis, MAX_DOCX_XML_BYTES)
                            }

                            name.equals("word/_rels/document.xml.rels", ignoreCase = true) -> {
                                relsXmlBytes = readZipEntryBounded(zis, MAX_DOCX_XML_BYTES)
                            }

                            name.startsWith("word/media/", ignoreCase = true) -> {
                                val remaining = MAX_DOCX_TOTAL_MEDIA_BYTES - totalMediaBytes
                                val cap = min(MAX_DOCX_SINGLE_MEDIA_BYTES, remaining)
                                if (cap > 0) {
                                    val blob = readZipEntryBoundedOrNull(zis, cap)
                                    if (blob != null) {
                                        media[name.lowercase(Locale.US)] = blob
                                        totalMediaBytes += blob.size
                                    }
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }

            val docXml = documentXmlBytes
                ?: throw IOException("Invalid .docx archive: missing word/document.xml.")
            val relsMap = relsXmlBytes?.let { parseDocumentRels(it) } ?: emptyMap()
            val blocks = parseDocumentXml(docXml, relsMap)

            return ParsedDocxDocument(blocks = blocks, media = media)
        }

        private fun buildDocumentXml(pages: List<String>): String {
            val sb = StringBuilder(4096)
            sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            sb.append("\n")
            sb.append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")
            sb.append("<w:body>")

            val effectivePages = if (pages.isEmpty()) listOf("") else pages
            effectivePages.forEachIndexed { pageIdx, rawPage ->
                if (pageIdx > 0) {
                    sb.append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
                }
                val normalized = rawPage
                    .replace("\r\n", "\n")
                    .replace('\r', '\n')
                val lines = normalized.split('\n')
                var wroteParagraph = false
                for (line in lines) {
                    val safeText = escapeXml(line)
                    sb.append("<w:p><w:r>")
                    sb.append("""<w:t xml:space="preserve">""")
                    sb.append(safeText)
                    sb.append("</w:t></w:r></w:p>")
                    wroteParagraph = true
                }
                if (!wroteParagraph) {
                    sb.append("<w:p/>")
                }
            }

            sb.append(
                """<w:sectPr><w:pgSz w:w="11906" w:h="16838"/>""" +
                    """<w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr>"""
            )
            sb.append("</w:body></w:document>")
            return sb.toString()
        }

        internal fun escapeXml(input: String): String {
            val sb = StringBuilder(input.length + 16)
            for (ch in input) {
                val code = ch.code
                // Filter illegal XML 1.0 control characters while preserving tab, LF, CR.
                if (code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r') {
                    continue
                }
                when (ch) {
                    '&' -> sb.append("&amp;")
                    '<' -> sb.append("&lt;")
                    '>' -> sb.append("&gt;")
                    '"' -> sb.append("&quot;")
                    '\'' -> sb.append("&apos;")
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun writeZipTextEntry(zip: ZipOutputStream, entryName: String, content: String) {
            zip.putNextEntry(ZipEntry(entryName))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        private fun readZipEntryBounded(zis: ZipInputStream, maxBytes: Int): ByteArray {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = zis.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) {
                    throw IOException("DOCX entry exceeds maximum allowed size.")
                }
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }

        private fun readZipEntryBoundedOrNull(zis: ZipInputStream, maxBytes: Int): ByteArray? {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = zis.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) {
                    return null
                }
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }

        private fun createPullParserOrNull(): XmlPullParser? {
            val androidParser = runCatching { Xml.newPullParser() }.getOrNull()
            if (androidParser != null) return androidParser
            return runCatching {
                XmlPullParserFactory.newInstance().apply {
                    isNamespaceAware = true
                }.newPullParser()
            }.getOrNull()
        }

        private fun parseDocumentRels(relsBytes: ByteArray): Map<String, String> {
            val parser = createPullParserOrNull()
            if (parser != null) {
                return parseDocumentRelsWithPullParser(parser, relsBytes)
            }
            return parseDocumentRelsWithDom(relsBytes)
        }

        private fun parseDocumentRelsWithPullParser(
            parser: XmlPullParser,
            relsBytes: ByteArray
        ): Map<String, String> {
            val map = HashMap<String, String>()
            parser.setInput(ByteArrayInputStream(relsBytes), "UTF-8")
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && localName(parser.name) == "Relationship") {
                    val id = getAttrIgnoreNamespace(parser, "Id")
                    val target = getAttrIgnoreNamespace(parser, "Target")
                    if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                        map[id] = normalizeMediaTarget(target)
                    }
                }
                event = parser.next()
            }
            return map
        }

        private fun parseDocumentRelsWithDom(relsBytes: ByteArray): Map<String, String> {
            val map = HashMap<String, String>()
            val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(relsBytes))
            val nodes = doc.getElementsByTagName("*")
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                if (localName(el.localName ?: el.tagName) == "Relationship") {
                    val id = el.getAttribute("Id")
                    val target = el.getAttribute("Target")
                    if (id.isNotBlank() && target.isNotBlank()) {
                        map[id] = normalizeMediaTarget(target)
                    }
                }
            }
            return map
        }

        private fun normalizeMediaTarget(target: String): String {
            val cleaned = target.replace('\\', '/').trimStart('/')
            val normalized = when {
                cleaned.startsWith("../") -> cleaned.removePrefix("../")
                cleaned.startsWith("word/", ignoreCase = true) -> cleaned
                else -> "word/$cleaned"
            }
            return normalized.lowercase(Locale.US)
        }

        private fun parseDocumentXml(
            docBytes: ByteArray,
            relsMap: Map<String, String>
        ): List<DocxBlock> {
            val parser = createPullParserOrNull()
            if (parser != null) {
                return parseDocumentXmlWithPullParser(parser, docBytes, relsMap)
            }
            return parseDocumentXmlWithDom(docBytes, relsMap)
        }

        private fun parseDocumentXmlWithPullParser(
            parser: XmlPullParser,
            docBytes: ByteArray,
            relsMap: Map<String, String>
        ): List<DocxBlock> {
            val blocks = mutableListOf<DocxBlock>()
            parser.setInput(ByteArrayInputStream(docBytes), "UTF-8")

            var inTable = false
            var currentTableRows: MutableList<MutableList<String>>? = null
            var currentRow: MutableList<String>? = null
            var currentCellText: StringBuilder? = null

            var inParagraph = false
            var pStyle: String? = null
            var isListItem = false
            var listLevel = 0
            var currentRuns = mutableListOf<DocxRun>()
            var pendingImages = mutableListOf<String>()
            var hasPageBreak = false

            var inRun = false
            var runBold = false
            var runItalic = false

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        when (localName(parser.name)) {
                            "tbl" -> {
                                inTable = true
                                currentTableRows = mutableListOf()
                            }

                            "tr" -> {
                                if (inTable) {
                                    currentRow = mutableListOf()
                                }
                            }

                            "tc" -> {
                                if (inTable) {
                                    currentCellText = StringBuilder()
                                }
                            }

                            "p" -> {
                                inParagraph = true
                                pStyle = null
                                isListItem = false
                                listLevel = 0
                                currentRuns = mutableListOf()
                                pendingImages = mutableListOf()
                                hasPageBreak = false
                            }

                            "pStyle" -> {
                                if (inParagraph) {
                                    pStyle = getAttrIgnoreNamespace(parser, "val")
                                }
                            }

                            "numPr" -> {
                                if (inParagraph) {
                                    isListItem = true
                                }
                            }

                            "ilvl" -> {
                                if (inParagraph && isListItem) {
                                    listLevel = getAttrIgnoreNamespace(parser, "val")?.toIntOrNull() ?: 0
                                }
                            }

                            "r" -> {
                                if (inParagraph) {
                                    inRun = true
                                    runBold = false
                                    runItalic = false
                                }
                            }

                            "b" -> {
                                if (inRun) {
                                    val v = getAttrIgnoreNamespace(parser, "val")
                                    runBold = v == null || (!v.equals("0", true) && !v.equals("false", true))
                                }
                            }

                            "i" -> {
                                if (inRun) {
                                    val v = getAttrIgnoreNamespace(parser, "val")
                                    runItalic = v == null || (!v.equals("0", true) && !v.equals("false", true))
                                }
                            }

                            "t" -> {
                                if (inRun) {
                                    val text = parser.nextText()
                                    if (text.isNotEmpty()) {
                                        if (inTable) {
                                            currentCellText?.append(text)
                                        } else {
                                            currentRuns.add(DocxRun(text, runBold, runItalic))
                                        }
                                    }
                                }
                            }

                            "tab" -> {
                                if (inRun) {
                                    if (inTable) {
                                        currentCellText?.append(" ")
                                    } else {
                                        currentRuns.add(DocxRun("    ", runBold, runItalic))
                                    }
                                }
                            }

                            "br" -> {
                                if (inRun) {
                                    val brType = getAttrIgnoreNamespace(parser, "type")
                                    if (brType.equals("page", ignoreCase = true) && !inTable) {
                                        hasPageBreak = true
                                    } else if (inTable) {
                                        currentCellText?.append("\n")
                                    } else {
                                        currentRuns.add(DocxRun("\n", runBold, runItalic))
                                    }
                                }
                            }

                            "blip" -> {
                                val embedId = getAttrIgnoreNamespace(parser, "embed")
                                    ?: getAttrIgnoreNamespace(parser, "link")
                                val mediaPath = embedId?.let { relsMap[it] }
                                if (mediaPath != null && !inTable) {
                                    pendingImages.add(mediaPath)
                                }
                            }

                            "imagedata" -> {
                                val rId = getAttrIgnoreNamespace(parser, "id")
                                val mediaPath = rId?.let { relsMap[it] }
                                if (mediaPath != null && !inTable) {
                                    pendingImages.add(mediaPath)
                                }
                            }
                        }
                    }

                    XmlPullParser.END_TAG -> {
                        when (localName(parser.name)) {
                            "r" -> {
                                inRun = false
                            }

                            "p" -> {
                                if (inTable) {
                                    if (currentCellText != null && currentCellText.isNotEmpty()) {
                                        currentCellText.append("\n")
                                    }
                                } else {
                                    emitParagraphBlocks(
                                        blocks = blocks,
                                        pStyle = pStyle,
                                        isListItem = isListItem,
                                        listLevel = listLevel,
                                        runs = currentRuns,
                                        imagePaths = pendingImages,
                                        hasPageBreak = hasPageBreak
                                    )
                                }
                                inParagraph = false
                            }

                            "tc" -> {
                                if (inTable) {
                                    currentRow?.add(currentCellText?.toString()?.trim().orEmpty())
                                    currentCellText = null
                                }
                            }

                            "tr" -> {
                                if (inTable && currentRow != null && currentRow.isNotEmpty()) {
                                    currentTableRows?.add(currentRow)
                                }
                                currentRow = null
                            }

                            "tbl" -> {
                                val rows = currentTableRows
                                if (!rows.isNullOrEmpty()) {
                                    blocks.add(DocxBlock.Table(rows))
                                }
                                currentTableRows = null
                                inTable = false
                            }
                        }
                    }
                }
                event = parser.next()
            }

            return blocks
        }

        private fun parseDocumentXmlWithDom(
            docBytes: ByteArray,
            relsMap: Map<String, String>
        ): List<DocxBlock> {
            val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(docBytes))
            val blocks = mutableListOf<DocxBlock>()

            val bodies = doc.getElementsByTagName("*")
            var bodyElement: Element? = null
            for (i in 0 until bodies.length) {
                val el = bodies.item(i) as? Element ?: continue
                if (localName(el.localName ?: el.tagName) == "body") {
                    bodyElement = el
                    break
                }
            }
            val root = bodyElement ?: doc.documentElement ?: return emptyList()

            val children = root.childNodes
            for (i in 0 until children.length) {
                val node = children.item(i)
                if (node.nodeType != Node.ELEMENT_NODE) continue
                val el = node as Element
                when (localName(el.localName ?: el.tagName)) {
                    "p" -> parseDomParagraph(el, relsMap, blocks)
                    "tbl" -> parseDomTable(el)?.let { blocks.add(it) }
                }
            }
            return blocks
        }

        private fun parseDomParagraph(
            pEl: Element,
            relsMap: Map<String, String>,
            outBlocks: MutableList<DocxBlock>
        ) {
            var pStyle: String? = null
            var isListItem = false
            var listLevel = 0
            val runs = mutableListOf<DocxRun>()
            val imagePaths = mutableListOf<String>()
            var hasPageBreak = false

            val children = pEl.childNodes
            for (i in 0 until children.length) {
                val child = children.item(i) as? Element ?: continue
                when (localName(child.localName ?: child.tagName)) {
                    "pPr" -> {
                        val prNodes = child.getElementsByTagName("*")
                        for (j in 0 until prNodes.length) {
                            val prEl = prNodes.item(j) as? Element ?: continue
                            when (localName(prEl.localName ?: prEl.tagName)) {
                                "pStyle" -> pStyle = getDomAttrIgnoreNamespace(prEl, "val")
                                "numPr" -> isListItem = true
                                "ilvl" -> listLevel = getDomAttrIgnoreNamespace(prEl, "val")?.toIntOrNull() ?: 0
                            }
                        }
                    }

                    "r" -> {
                        var bold = false
                        var italic = false
                        val rChildren = child.childNodes
                        for (j in 0 until rChildren.length) {
                            val rChild = rChildren.item(j) as? Element ?: continue
                            when (localName(rChild.localName ?: rChild.tagName)) {
                                "rPr" -> {
                                    val rPrNodes = rChild.getElementsByTagName("*")
                                    for (k in 0 until rPrNodes.length) {
                                        val prop = rPrNodes.item(k) as? Element ?: continue
                                        when (localName(prop.localName ?: prop.tagName)) {
                                            "b" -> {
                                                val v = getDomAttrIgnoreNamespace(prop, "val")
                                                bold = v == null || (!v.equals("0", true) && !v.equals("false", true))
                                            }
                                            "i" -> {
                                                val v = getDomAttrIgnoreNamespace(prop, "val")
                                                italic = v == null || (!v.equals("0", true) && !v.equals("false", true))
                                            }
                                        }
                                    }
                                }

                                "t" -> {
                                    val text = rChild.textContent.orEmpty()
                                    if (text.isNotEmpty()) {
                                        runs.add(DocxRun(text, bold, italic))
                                    }
                                }

                                "tab" -> runs.add(DocxRun("    ", bold, italic))

                                "br" -> {
                                    val brType = getDomAttrIgnoreNamespace(rChild, "type")
                                    if (brType.equals("page", ignoreCase = true)) {
                                        hasPageBreak = true
                                    } else {
                                        runs.add(DocxRun("\n", bold, italic))
                                    }
                                }

                                "drawing", "pict" -> {
                                    val nested = rChild.getElementsByTagName("*")
                                    for (k in 0 until nested.length) {
                                        val nEl = nested.item(k) as? Element ?: continue
                                        val name = localName(nEl.localName ?: nEl.tagName)
                                        if (name == "blip") {
                                            val id = getDomAttrIgnoreNamespace(nEl, "embed")
                                                ?: getDomAttrIgnoreNamespace(nEl, "link")
                                            id?.let { relsMap[it] }?.let { imagePaths.add(it) }
                                        } else if (name == "imagedata") {
                                            val id = getDomAttrIgnoreNamespace(nEl, "id")
                                            id?.let { relsMap[it] }?.let { imagePaths.add(it) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            emitParagraphBlocks(
                blocks = outBlocks,
                pStyle = pStyle,
                isListItem = isListItem,
                listLevel = listLevel,
                runs = runs,
                imagePaths = imagePaths,
                hasPageBreak = hasPageBreak
            )
        }

        private fun parseDomTable(tblEl: Element): DocxBlock.Table? {
            val rows = mutableListOf<List<String>>()
            val tblChildren = tblEl.childNodes
            for (i in 0 until tblChildren.length) {
                val trEl = tblChildren.item(i) as? Element ?: continue
                if (localName(trEl.localName ?: trEl.tagName) != "tr") continue
                val cells = mutableListOf<String>()
                val trChildren = trEl.childNodes
                for (j in 0 until trChildren.length) {
                    val tcEl = trChildren.item(j) as? Element ?: continue
                    if (localName(tcEl.localName ?: tcEl.tagName) != "tc") continue
                    val cellText = StringBuilder()
                    val tNodes = tcEl.getElementsByTagName("*")
                    for (k in 0 until tNodes.length) {
                        val tEl = tNodes.item(k) as? Element ?: continue
                        if (localName(tEl.localName ?: tEl.tagName) == "t") {
                            cellText.append(tEl.textContent.orEmpty())
                        }
                    }
                    cells.add(cellText.toString().trim())
                }
                if (cells.isNotEmpty()) {
                    rows.add(cells)
                }
            }
            return rows.takeIf { it.isNotEmpty() }?.let { DocxBlock.Table(it) }
        }

        private fun emitParagraphBlocks(
            blocks: MutableList<DocxBlock>,
            pStyle: String?,
            isListItem: Boolean,
            listLevel: Int,
            runs: List<DocxRun>,
            imagePaths: List<String>,
            hasPageBreak: Boolean
        ) {
            if (hasPageBreak && runs.isEmpty() && imagePaths.isEmpty()) {
                blocks.add(DocxBlock.PageBreak)
                return
            }

            val headingLevel = resolveHeadingLevel(pStyle)
            val hasText = runs.any { it.text.isNotEmpty() }

            if (hasText) {
                when {
                    headingLevel != null -> blocks.add(DocxBlock.Heading(headingLevel, runs))
                    isListItem -> blocks.add(DocxBlock.ListItem(listLevel, runs))
                    else -> blocks.add(DocxBlock.Paragraph(runs))
                }
            } else if (imagePaths.isEmpty() && !hasPageBreak) {
                blocks.add(DocxBlock.Paragraph(emptyList()))
            }

            for (imgPath in imagePaths) {
                blocks.add(DocxBlock.Image(imgPath))
            }

            if (hasPageBreak) {
                blocks.add(DocxBlock.PageBreak)
            }
        }

        private fun resolveHeadingLevel(style: String?): Int? {
            val s = style?.trim()?.lowercase(Locale.US) ?: return null
            return when {
                s == "title" || s == "heading1" || s == "heading 1" || s == "titulo1" || s == "ttulo1" -> 1
                s == "subtitle" || s == "heading2" || s == "heading 2" || s == "titulo2" || s == "ttulo2" -> 2
                s == "heading3" || s == "heading 3" || s == "titulo3" || s == "ttulo3" -> 3
                s.startsWith("heading") -> s.removePrefix("heading").trim().toIntOrNull()?.coerceIn(1, 6)
                else -> null
            }
        }

        private fun localName(rawName: String?): String {
            if (rawName.isNullOrEmpty()) return ""
            val colon = rawName.indexOf(':')
            return if (colon >= 0) rawName.substring(colon + 1) else rawName
        }

        private fun getAttrIgnoreNamespace(parser: XmlPullParser, localAttr: String): String? {
            for (i in 0 until parser.attributeCount) {
                val attrName = localName(parser.getAttributeName(i))
                if (attrName.equals(localAttr, ignoreCase = true)) {
                    return parser.getAttributeValue(i)
                }
            }
            return null
        }

        private fun getDomAttrIgnoreNamespace(el: Element, localAttr: String): String? {
            val attrs = el.attributes
            for (i in 0 until attrs.length) {
                val attr = attrs.item(i)
                val name = localName(attr.localName ?: attr.nodeName)
                if (name.equals(localAttr, ignoreCase = true)) {
                    return attr.nodeValue
                }
            }
            return null
        }

        private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

        private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        private const val DOCUMENT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

        private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults>
    <w:rPrDefault>
      <w:rPr>
        <w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Calibri"/>
        <w:sz w:val="22"/>
        <w:szCs w:val="22"/>
      </w:rPr>
    </w:rPrDefault>
  </w:docDefaults>
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
  </w:style>
</w:styles>"""
    }
}
