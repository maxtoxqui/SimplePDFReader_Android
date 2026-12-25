package com.simpleopen.reader.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.LruCache
import com.simpleopen.reader.domain.model.PdfOpenResult
import com.simpleopen.reader.domain.model.SearchMatch
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class PdfDocumentEngine(private val context: Context) : Closeable {

    private val appContext: Context = context.applicationContext

    // Serializes coroutine access to PdfRenderer (only one open Page allowed at a time).
    private val renderMutex = Mutex()
    private val rendererSyncLock = Any()

    // Serializes coroutine access to PDFBox PDDocument / PDFTextStripper.
    private val textMutex = Mutex()
    private val pdDocSyncLock = Any()

    private val cacheSizeKb: Int =
        ((Runtime.getRuntime().maxMemory() / 1024L) / 8L)
            .toInt()
            .coerceAtLeast(4 * 1024)

    private val bitmapCache = object : LruCache<String, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    private val aspectRatioCache = ConcurrentHashMap<Int, Float>()
    private val pageTextCache = ConcurrentHashMap<Int, String>()

    @Volatile
    private var isClosed: Boolean = false

    @Volatile
    private var _pageCount: Int = 0

    val pageCount: Int
        get() = _pageCount

    private var currentUri: Uri? = null
    private var currentPassword: String? = null

    private var pdfRenderer: PdfRenderer? = null
    private var parcelFileDescriptor: ParcelFileDescriptor? = null
    private var decryptedTempFile: File? = null
    private var streamFallbackTempFile: File? = null
    private var pdDocument: PDDocument? = null

    suspend fun open(uri: Uri, password: String? = null): PdfOpenResult = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            textMutex.withLock {
                releaseResourcesInternal()
                isClosed = false
                currentUri = uri
                currentPassword = password

                runCatching {
                    PDFBoxResourceLoader.init(appContext)
                }

                if (password == null) {
                    openUnencryptedOrDetectPassword(uri)
                } else {
                    openWithPassword(uri, password)
                }
            }
        }
    }

    private fun openUnencryptedOrDetectPassword(uri: Uri): PdfOpenResult {
        var pfd: ParcelFileDescriptor? = null
        var fallbackFile: File? = null
        return try {
            pfd = openSeekableDescriptor(uri) { temp -> fallbackFile = temp }
                ?: return PdfOpenResult.Error("Unable to open PDF file descriptor.")

            val renderer = try {
                PdfRenderer(pfd)
            } catch (ioe: Exception) {
                if (ioe is SecurityException) throw ioe
                // Some content providers return a non-seekable pipe FD; copy to temp cache file and retry.
                runCatching { pfd.close() }
                val copied = copyStreamToTempFile(uri, "pdf_src_")
                    ?: return PdfOpenResult.Error(ioe.localizedMessage ?: "Unable to read PDF file.")
                fallbackFile = copied
                pfd = ParcelFileDescriptor.open(copied, ParcelFileDescriptor.MODE_READ_ONLY)
                PdfRenderer(pfd)
            }

            synchronized(rendererSyncLock) {
                parcelFileDescriptor = pfd
                streamFallbackTempFile = fallbackFile
                pdfRenderer = renderer
                _pageCount = renderer.pageCount
                primeInitialAspectRatiosLocked(renderer)
            }

            PdfOpenResult.Success(pageCount = _pageCount, title = null)
        } catch (_: SecurityException) {
            runCatching { pfd?.close() }
            runCatching { fallbackFile?.delete() }
            PdfOpenResult.PasswordRequired
        } catch (t: Throwable) {
            runCatching { pfd?.close() }
            runCatching { fallbackFile?.delete() }
            PdfOpenResult.Error(t.localizedMessage ?: "Failed to open PDF document.")
        }
    }

    private fun openWithPassword(uri: Uri, password: String): PdfOpenResult {
        var decTemp: File? = null
        var pfd: ParcelFileDescriptor? = null
        var loadedPdDoc: PDDocument? = null
        return try {
            val stream = openUriInputStream(uri)
                ?: return PdfOpenResult.Error("Unable to open PDF stream.")

            loadedPdDoc = stream.use { input ->
                PDDocument.load(input, password)
            }

            val docTitle = loadedPdDoc.documentInformation
                ?.title
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            loadedPdDoc.isAllSecurityToBeRemoved = true
            decTemp = File.createTempFile("pdf_dec_", ".pdf", appContext.cacheDir)
            loadedPdDoc.save(decTemp)
            loadedPdDoc.close()
            loadedPdDoc = null

            pfd = ParcelFileDescriptor.open(decTemp, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)

            synchronized(rendererSyncLock) {
                decryptedTempFile = decTemp
                parcelFileDescriptor = pfd
                pdfRenderer = renderer
                _pageCount = renderer.pageCount
                primeInitialAspectRatiosLocked(renderer)
            }

            PdfOpenResult.Success(pageCount = _pageCount, title = docTitle)
        } catch (_: InvalidPasswordException) {
            runCatching { loadedPdDoc?.close() }
            runCatching { pfd?.close() }
            runCatching { decTemp?.delete() }
            PdfOpenResult.PasswordRequired
        } catch (_: SecurityException) {
            runCatching { loadedPdDoc?.close() }
            runCatching { pfd?.close() }
            runCatching { decTemp?.delete() }
            PdfOpenResult.PasswordRequired
        } catch (t: Throwable) {
            runCatching { loadedPdDoc?.close() }
            runCatching { pfd?.close() }
            runCatching { decTemp?.delete() }
            PdfOpenResult.Error(t.localizedMessage ?: "Failed to decrypt PDF document.")
        }
    }

    private fun primeInitialAspectRatiosLocked(renderer: PdfRenderer) {
        val total = renderer.pageCount
        if (total <= 0) return
        val maxPreloadPages = total.coerceAtMost(24)
        val deadlineMs = SystemClock.uptimeMillis() + 90L
        for (index in 0 until maxPreloadPages) {
            if (index > 0 && SystemClock.uptimeMillis() > deadlineMs) break
            runCatching {
                val page = renderer.openPage(index)
                try {
                    if (page.width > 0 && page.height > 0) {
                        aspectRatioCache[index] = page.width.toFloat() / page.height.toFloat()
                    }
                } finally {
                    page.close()
                }
            }
        }
    }

    fun getPageAspectRatio(pageIndex: Int): Float {
        if (pageIndex < 0 || (pageCount > 0 && pageIndex >= pageCount)) {
            return DEFAULT_ASPECT_RATIO
        }
        return aspectRatioCache[pageIndex]
            ?: aspectRatioCache[0]
            ?: DEFAULT_ASPECT_RATIO
    }

    suspend fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int,
        highQuality: Boolean = true
    ): Bitmap? {
        if (isClosed || pageIndex < 0 || targetWidthPx <= 0) return null
        val count = _pageCount
        if (count <= 0 || pageIndex >= count) return null

        val requestedWidth = if (highQuality) {
            targetWidthPx
        } else {
            (targetWidthPx / 2).coerceAtLeast(240)
        }

        // Fast cache check if aspect ratio is already known.
        aspectRatioCache[pageIndex]?.let { knownAspect ->
            val (estW, estH) = computeClampedDimensions(requestedWidth, knownAspect)
            val key = cacheKey(pageIndex, estW, estH, highQuality)
            val cached = synchronized(bitmapCache) { bitmapCache.get(key) }
            if (cached != null && !cached.isRecycled) {
                return cached
            }
        }

        return withContext(Dispatchers.IO) {
            renderMutex.withLock {
                if (isClosed) return@withLock null
                coroutineContext.ensureActive()

                synchronized(rendererSyncLock) {
                    if (isClosed) return@synchronized null
                    val renderer = pdfRenderer ?: return@synchronized null
                    if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@synchronized null

                    runCatching {
                        val page = renderer.openPage(pageIndex)
                        try {
                            val aspect = if (page.width > 0 && page.height > 0) {
                                page.width.toFloat() / page.height.toFloat()
                            } else {
                                DEFAULT_ASPECT_RATIO
                            }
                            aspectRatioCache[pageIndex] = aspect

                            val (width, height) = computeClampedDimensions(requestedWidth, aspect)
                            val key = cacheKey(pageIndex, width, height, highQuality)

                            val existing = synchronized(bitmapCache) { bitmapCache.get(key) }
                            if (existing != null && !existing.isRecycled) {
                                return@runCatching existing
                            }

                            // Android's PdfRenderer.Page.render strictly requires ARGB_8888.
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            // Paint opaque white background first so transparent PDFs don't render black on dark themes.
                            Canvas(bitmap).drawColor(Color.WHITE)
                            page.render(
                                bitmap,
                                null,
                                null,
                                PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                            )

                            synchronized(bitmapCache) {
                                bitmapCache.put(key, bitmap)
                            }
                            bitmap
                        } finally {
                            page.close()
                        }
                    }.getOrNull()
                }
            }
        }
    }

    suspend fun extractPageText(pageIndex: Int): String {
        if (isClosed || pageIndex < 0) return ""
        val count = _pageCount
        if (count > 0 && pageIndex >= count) return ""

        pageTextCache[pageIndex]?.let { return it }

        return withContext(Dispatchers.IO) {
            textMutex.withLock {
                if (isClosed) return@withLock ""
                coroutineContext.ensureActive()

                pageTextCache[pageIndex]?.let { return@withLock it }

                synchronized(pdDocSyncLock) {
                    if (isClosed) return@synchronized ""
                    val doc = ensurePdDocumentLocked() ?: return@synchronized ""
                    if (pageIndex < 0 || pageIndex >= doc.numberOfPages) return@synchronized ""

                    val extracted = runCatching {
                        val stripper = PDFTextStripper().apply {
                            startPage = pageIndex + 1
                            endPage = pageIndex + 1
                        }
                        stripper.getText(doc)
                            .replace("\r\n", "\n")
                            .replace('\r', '\n')
                            .trim()
                    }.getOrDefault("")

                    pageTextCache[pageIndex] = extracted
                    extracted
                }
            }
        }
    }

    suspend fun search(query: String): List<SearchMatch> {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty() || isClosed) return emptyList()

        val totalPages = _pageCount
        if (totalPages <= 0) return emptyList()

        return withContext(Dispatchers.IO) {
            val matches = mutableListOf<SearchMatch>()
            var globalMatchIndex = 0

            for (pageIdx in 0 until totalPages) {
                coroutineContext.ensureActive()
                if (isClosed) break

                val pageText = extractPageText(pageIdx)
                if (pageText.isEmpty()) continue

                var searchFrom = 0
                while (searchFrom < pageText.length) {
                    val foundAt = pageText.indexOf(trimmedQuery, searchFrom, ignoreCase = true)
                    if (foundAt < 0) break

                    val snippet = buildContextSnippet(
                        text = pageText,
                        matchStart = foundAt,
                        matchLength = trimmedQuery.length
                    )
                    matches.add(
                        SearchMatch(
                            index = globalMatchIndex++,
                            pageIndex = pageIdx,
                            snippet = snippet,
                            matchStartInPage = foundAt,
                            matchLength = trimmedQuery.length
                        )
                    )
                    searchFrom = foundAt + trimmedQuery.length.coerceAtLeast(1)
                }
            }
            matches
        }
    }

    override fun close() {
        isClosed = true
        releaseResourcesInternal()
    }

    private fun releaseResourcesInternal() {
        synchronized(bitmapCache) {
            bitmapCache.evictAll()
        }
        aspectRatioCache.clear()
        pageTextCache.clear()
        _pageCount = 0

        synchronized(rendererSyncLock) {
            runCatching { pdfRenderer?.close() }
            pdfRenderer = null

            runCatching { parcelFileDescriptor?.close() }
            parcelFileDescriptor = null
        }

        synchronized(pdDocSyncLock) {
            runCatching { pdDocument?.close() }
            pdDocument = null

            decryptedTempFile?.let { file ->
                runCatching {
                    if (file.exists()) file.delete()
                }
            }
            decryptedTempFile = null

            streamFallbackTempFile?.let { file ->
                runCatching {
                    if (file.exists()) file.delete()
                }
            }
            streamFallbackTempFile = null
        }
    }

    private fun ensurePdDocumentLocked(): PDDocument? {
        pdDocument?.let { return it }

        runCatching { PDFBoxResourceLoader.init(appContext) }

        val opened = runCatching {
            val decFile = decryptedTempFile
            val fallbackFile = streamFallbackTempFile
            val uri = currentUri
            val pwd = currentPassword

            when {
                decFile != null && decFile.exists() -> PDDocument.load(decFile)
                fallbackFile != null && fallbackFile.exists() -> {
                    if (pwd != null) PDDocument.load(fallbackFile, pwd) else PDDocument.load(fallbackFile)
                }
                uri != null -> {
                    val stream = openUriInputStream(uri) ?: return@runCatching null
                    stream.use { input ->
                        if (pwd != null) PDDocument.load(input, pwd) else PDDocument.load(input)
                    }
                }
                else -> null
            }
        }.getOrNull()

        pdDocument = opened
        return opened
    }

    private fun computeClampedDimensions(requestedWidth: Int, aspect: Float): Pair<Int, Int> {
        val safeAspect = if (aspect.isFinite() && aspect > 0.05f) aspect else DEFAULT_ASPECT_RATIO
        var width = requestedWidth.coerceIn(MIN_BITMAP_SIDE, MAX_BITMAP_SIDE)
        var height = (width / safeAspect).roundToInt().coerceAtLeast(MIN_BITMAP_SIDE)
        if (height > MAX_BITMAP_SIDE) {
            height = MAX_BITMAP_SIDE
            width = (height * safeAspect).roundToInt().coerceIn(MIN_BITMAP_SIDE, MAX_BITMAP_SIDE)
        }
        return width to height
    }

    private fun cacheKey(pageIndex: Int, width: Int, height: Int, highQuality: Boolean): String {
        return "$pageIndex:${width}x${height}:$highQuality"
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
        if (direct != null) {
            return direct
        }
        val assetFd = runCatching {
            appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.parcelFileDescriptor
        }.getOrNull()
        if (assetFd != null) {
            return assetFd
        }
        val temp = copyStreamToTempFile(uri, "pdf_src_") ?: return null
        onTempCreated(temp)
        return ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun copyStreamToTempFile(uri: Uri, prefix: String): File? {
        val stream = openUriInputStream(uri) ?: return null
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

    private fun openUriInputStream(uri: Uri): InputStream? {
        return runCatching {
            if (uri.scheme == "file" && uri.path != null) {
                File(uri.path!!).inputStream()
            } else {
                appContext.contentResolver.openInputStream(uri)
            }
        }.getOrNull()
    }

    companion object {
        private const val DEFAULT_ASPECT_RATIO = 0.707f
        private const val MIN_BITMAP_SIDE = 64
        private const val MAX_BITMAP_SIDE = 3840

        internal fun buildContextSnippet(
            text: String,
            matchStart: Int,
            matchLength: Int,
            targetWindowChars: Int = 70
        ): String {
            if (text.isEmpty()) return ""
            val radius = ((targetWindowChars - matchLength).coerceAtLeast(24)) / 2
            val start = (matchStart - radius).coerceAtLeast(0)
            val end = (matchStart + matchLength + radius).coerceAtMost(text.length)
            val core = text.substring(start, end)
                .replace(Regex("\\s+"), " ")
                .trim()
            val prefix = if (start > 0) "…" else ""
            val suffix = if (end < text.length) "…" else ""
            return "$prefix$core$suffix"
        }
    }
}
