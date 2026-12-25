package com.simpleopen.reader.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.simpleopen.reader.domain.model.OrganizerPageItem
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Offline PDF organizer engine supporting fast page inspection, memory-safe thumbnail
 * rendering, merging multiple PDFs, reordering/rotating/deleting pages, and splitting.
 */
class PdfOrganizerEngine(private val context: Context) : Closeable {

    private val appContext: Context = context.applicationContext
    private val renderMutex = Mutex()
    private val rendererLock = Any()

    // Bounded cache (~40 thumbnails max) so 200+ page PDFs never cause OOM in the visual grid.
    private val thumbnailCache = LruCache<String, Bitmap>(MAX_CACHED_THUMBNAILS)

    private var activeUri: Uri? = null
    private var activeRenderer: PdfRenderer? = null
    private var activePfd: ParcelFileDescriptor? = null
    private var activeTempFile: File? = null

    init {
        ensurePdfBoxInitialized()
    }

    suspend fun inspectPdfPageCount(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        try {
            ensurePdfBoxInitialized()
            val rendererCount = runCatching {
                var pfd: ParcelFileDescriptor? = null
                var tempFile: File? = null
                var renderer: PdfRenderer? = null
                try {
                    pfd = openSeekableDescriptor(uri) { temp -> tempFile = temp }
                        ?: throw IOException("Unable to open PDF descriptor for $uri")
                    renderer = try {
                        PdfRenderer(pfd)
                    } catch (e: Exception) {
                        if (e is SecurityException) throw e
                        runCatching { pfd?.close() }
                        val copied = copyStreamToTempFile(uri, "org_inspect_")
                            ?: throw e
                        tempFile = copied
                        pfd = ParcelFileDescriptor.open(copied, ParcelFileDescriptor.MODE_READ_ONLY)
                        PdfRenderer(pfd)
                    }
                    renderer.pageCount
                } finally {
                    runCatching { renderer?.close() }
                    runCatching { pfd?.close() }
                    runCatching { tempFile?.delete() }
                }
            }.getOrNull()

            if (rendererCount != null && rendererCount > 0) {
                return@withContext Result.success(rendererCount)
            }

            // Fallback to PDFBox for edge-case streams or metadata-only inspection.
            val stream = openInputStream(uri)
                ?: return@withContext Result.failure(IOException("Unable to open input stream for $uri"))
            val pageCount = stream.use { input ->
                PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    doc.numberOfPages
                }
            }
            if (pageCount <= 0) {
                Result.failure(IllegalStateException("PDF document has no pages."))
            } else {
                Result.success(pageCount)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun renderPageThumbnail(
        uri: Uri,
        pageIndex: Int,
        maxWidthPx: Int = 280
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (pageIndex < 0 || maxWidthPx <= 0) return@withContext null
        val cacheKey = "${uri}_${pageIndex}_$maxWidthPx"
        synchronized(thumbnailCache) {
            thumbnailCache.get(cacheKey)?.takeIf { !it.isRecycled }
        }?.let { return@withContext it }

        renderMutex.withLock {
            coroutineContext.ensureActive()
            synchronized(thumbnailCache) {
                thumbnailCache.get(cacheKey)?.takeIf { !it.isRecycled }
            }?.let { return@withLock it }

            synchronized(rendererLock) {
                val renderer = ensureRendererLocked(uri) ?: return@synchronized null
                if (pageIndex >= renderer.pageCount) return@synchronized null

                runCatching {
                    val page = renderer.openPage(pageIndex)
                    try {
                        val pageW = page.width.coerceAtLeast(1)
                        val pageH = page.height.coerceAtLeast(1)
                        val aspect = pageW.toFloat() / pageH.toFloat()

                        val clampedW = maxWidthPx.coerceIn(MIN_THUMB_SIDE, MAX_THUMB_WIDTH)
                        var targetW = clampedW
                        var targetH = (targetW / aspect).roundToInt().coerceAtLeast(MIN_THUMB_SIDE)
                        if (targetH > MAX_THUMB_HEIGHT) {
                            targetH = MAX_THUMB_HEIGHT
                            targetW = (targetH * aspect).roundToInt()
                                .coerceIn(MIN_THUMB_SIDE, MAX_THUMB_WIDTH)
                        }

                        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        Canvas(bitmap).drawColor(Color.WHITE)
                        page.render(
                            bitmap,
                            null,
                            null,
                            PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                        )
                        synchronized(thumbnailCache) {
                            thumbnailCache.put(cacheKey, bitmap)
                        }
                        bitmap
                    } finally {
                        page.close()
                    }
                }.getOrNull()
            }
        }
    }

    suspend fun mergePdfs(sourceUris: List<Uri>, targetUri: Uri): Result<Int> =
        withContext(Dispatchers.IO) {
            if (sourceUris.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("At least one source PDF is required to merge.")
                )
            }

            // Keep source PDDocuments open until mergedDoc finishes writing so indirect COSStreams stay readable.
            val openedSources = mutableListOf<PDDocument>()
            try {
                ensurePdfBoxInitialized()
                val merger = PDFMergerUtility()
                PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { mergedDoc ->
                    for (srcUri in sourceUris) {
                        coroutineContext.ensureActive()
                        val input = openInputStream(srcUri)
                            ?: throw IOException("Unable to open source PDF: $srcUri")
                        val srcDoc = input.use { stream ->
                            PDDocument.load(stream, MemoryUsageSetting.setupTempFileOnly())
                        }
                        openedSources.add(srcDoc)
                        if (srcDoc.isEncrypted) {
                            srcDoc.isAllSecurityToBeRemoved = true
                        }
                        merger.appendDocument(mergedDoc, srcDoc)
                    }

                    val totalPages = mergedDoc.numberOfPages
                    if (totalPages <= 0) {
                        throw IllegalStateException("Merged PDF contains no pages.")
                    }

                    writePdfDocument(mergedDoc, targetUri)
                    Result.success(totalPages)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            } finally {
                for (src in openedSources) {
                    runCatching { src.close() }
                }
            }
        }

    suspend fun saveOrganizedPdf(
        sourceUri: Uri,
        pages: List<OrganizerPageItem>,
        targetUri: Uri
    ): Result<Int> = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("Cannot save a PDF with zero pages.")
            )
        }

        try {
            ensurePdfBoxInitialized()
            val input = openInputStream(sourceUri)
                ?: throw IOException("Unable to open source PDF: $sourceUri")

            input.use { stream ->
                PDDocument.load(stream, MemoryUsageSetting.setupTempFileOnly()).use { srcDoc ->
                    if (srcDoc.isEncrypted) {
                        srcDoc.isAllSecurityToBeRemoved = true
                    }
                    val sourceCount = srcDoc.numberOfPages
                    PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { outDoc ->
                        for (item in pages) {
                            coroutineContext.ensureActive()
                            if (item.originalPageIndex !in 0 until sourceCount) {
                                throw IndexOutOfBoundsException(
                                    "Page index ${item.originalPageIndex} out of bounds for $sourceCount pages."
                                )
                            }
                            val srcPage = srcDoc.getPage(item.originalPageIndex)
                            val importedPage = outDoc.importPage(srcPage)
                            val normalizedRotation =
                                (((importedPage.rotation + item.rotationDegrees) % 360) + 360) % 360
                            importedPage.rotation = normalizedRotation
                        }

                        val savedCount = outDoc.numberOfPages
                        writePdfDocument(outDoc, targetUri)
                        Result.success(savedCount)
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun splitPdfByIndices(
        sourceUri: Uri,
        zeroBasedIndices: List<Int>,
        targetUri: Uri
    ): Result<Int> {
        if (zeroBasedIndices.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("At least one page index is required to split.")
            )
        }
        val items = zeroBasedIndices.mapIndexed { order, pageIndex ->
            OrganizerPageItem(
                uid = "split_${order}_$pageIndex",
                originalPageIndex = pageIndex,
                rotationDegrees = 0,
                isSelected = false
            )
        }
        return saveOrganizedPdf(
            sourceUri = sourceUri,
            pages = items,
            targetUri = targetUri
        )
    }

    override fun close() {
        synchronized(rendererLock) {
            releaseActiveRendererLocked()
        }
    }

    private fun ensureRendererLocked(uri: Uri): PdfRenderer? {
        if (activeUri == uri && activeRenderer != null) {
            return activeRenderer
        }
        releaseActiveRendererLocked()

        var pfd: ParcelFileDescriptor? = null
        var tempFile: File? = null
        return try {
            pfd = openSeekableDescriptor(uri) { temp -> tempFile = temp } ?: return null
            val renderer = try {
                PdfRenderer(pfd)
            } catch (e: Exception) {
                if (e is SecurityException) throw e
                runCatching { pfd?.close() }
                val copied = copyStreamToTempFile(uri, "org_thumb_") ?: return null
                tempFile = copied
                pfd = ParcelFileDescriptor.open(copied, ParcelFileDescriptor.MODE_READ_ONLY)
                PdfRenderer(pfd)
            }
            activeUri = uri
            activePfd = pfd
            activeTempFile = tempFile
            activeRenderer = renderer
            renderer
        } catch (_: Throwable) {
            runCatching { pfd?.close() }
            runCatching { tempFile?.delete() }
            null
        }
    }

    private fun releaseActiveRendererLocked() {
        runCatching { activeRenderer?.close() }
        activeRenderer = null
        runCatching { activePfd?.close() }
        activePfd = null
        runCatching { activeTempFile?.delete() }
        activeTempFile = null
        activeUri = null
        synchronized(thumbnailCache) {
            thumbnailCache.evictAll()
        }
    }

    private fun ensurePdfBoxInitialized() {
        runCatching { PDFBoxResourceLoader.init(appContext) }
    }

    private fun writePdfDocument(doc: PDDocument, targetUri: Uri) {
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

        val temp = copyStreamToTempFile(uri, "org_src_") ?: return null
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

    private companion object {
        private const val MAX_CACHED_THUMBNAILS = 40
        private const val MIN_THUMB_SIDE = 64
        private const val MAX_THUMB_WIDTH = 1024
        private const val MAX_THUMB_HEIGHT = 1440
    }
}
