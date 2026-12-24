package com.simpleopen.reader.data

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.OpenableColumns
import com.simpleopen.reader.model.DocumentType
import com.simpleopen.reader.model.FitMode
import com.simpleopen.reader.model.ReadingTheme
import com.simpleopen.reader.model.RecentDocument
import com.simpleopen.reader.model.ScrollMode
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class DocumentRepository private constructor(
    private val appContext: Context,
    private val dao: RecentDocumentDao,
    private val prefs: SharedPreferences
) {

    val recentDocuments: Flow<List<RecentDocument>> =
        dao.observeAll().map { entities ->
            entities.map { it.toDomain() }
        }

    suspend fun openAndRecordDocument(uri: Uri): RecentDocument = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver

        // Take persistable permissions separately so read-only providers still retain READ access.
        runCatching {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }

        val (queriedName, queriedSize) = queryDisplayNameAndSize(uri)
        val displayName = queriedName.ifBlank {
            uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
                ?: "Untitled"
        }
        val fileSizeBytes = if (queriedSize > 0L) {
            queriedSize
        } else if (uri.scheme == "file" && uri.path != null) {
            runCatching { File(uri.path!!).takeIf(File::exists)?.length() ?: 0L }.getOrDefault(0L)
        } else {
            0L
        }

        val docType = detectDocumentType(uri, displayName)
        val thumbResult = ThumbnailGenerator.generateIfNeeded(
            context = appContext,
            uri = uri,
            displayName = displayName,
            docType = docType
        )

        val uriString = uri.toString()
        val now = System.currentTimeMillis()
        val existing = dao.getByUri(uriString)

        val updatedEntity = if (existing != null) {
            val resolvedPageCount = if (existing.pageCount > 0) {
                existing.pageCount
            } else {
                thumbResult.detectedPageCount
            }
            existing.copy(
                displayName = displayName,
                docType = docType.name,
                pageCount = resolvedPageCount,
                thumbnailPath = thumbResult.thumbnailPath ?: existing.thumbnailPath,
                fileSizeBytes = if (fileSizeBytes > 0L) fileSizeBytes else existing.fileSizeBytes,
                lastOpenedEpochMs = now
            )
        } else {
            val defaultTheme = getDefaultReadingTheme()
            RecentDocumentEntity(
                uriString = uriString,
                displayName = displayName,
                docType = docType.name,
                pageCount = thumbResult.detectedPageCount,
                lastPage = 0,
                progressPercent = 0,
                zoomScale = 1f,
                fitMode = FitMode.FIT_WIDTH.name,
                scrollMode = ScrollMode.VERTICAL_CONTINUOUS.name,
                readingTheme = defaultTheme.name,
                isReflowMode = false,
                reflowFontScale = 1.0f,
                horizontalLock = false,
                isPinned = false,
                thumbnailPath = thumbResult.thumbnailPath,
                fileSizeBytes = fileSizeBytes,
                lastOpenedEpochMs = now
            )
        }

        dao.upsert(updatedEntity)
        updatedEntity.toDomain()
    }

    suspend fun getDocument(uriString: String): RecentDocument? = withContext(Dispatchers.IO) {
        dao.getByUri(uriString)?.toDomain()
    }

    suspend fun updateReadingState(
        uriString: String,
        pageCount: Int,
        lastPage: Int,
        zoomScale: Float,
        fitMode: FitMode,
        scrollMode: ScrollMode,
        readingTheme: ReadingTheme,
        isReflowMode: Boolean,
        reflowFontScale: Float,
        horizontalLock: Boolean
    ) = withContext(Dispatchers.IO) {
        if (dao.getByUri(uriString) == null) {
            runCatching { openAndRecordDocument(Uri.parse(uriString)) }
        }
        val safeLastPage = if (pageCount > 0) {
            lastPage.coerceIn(0, pageCount - 1)
        } else {
            lastPage.coerceAtLeast(0)
        }
        val progressPercent = if (pageCount <= 0) {
            0
        } else {
            (((safeLastPage + 1) * 100) / pageCount).coerceIn(0, 100)
        }
        dao.updateReadingState(
            uriString = uriString,
            pageCount = pageCount.coerceAtLeast(0),
            lastPage = safeLastPage,
            progressPercent = progressPercent,
            zoomScale = zoomScale,
            fitMode = fitMode.name,
            scrollMode = scrollMode.name,
            readingTheme = readingTheme.name,
            isReflowMode = isReflowMode,
            reflowFontScale = reflowFontScale,
            horizontalLock = horizontalLock
        )
    }

    suspend fun togglePin(uriString: String) = withContext(Dispatchers.IO) {
        dao.togglePin(uriString)
    }

    suspend fun removeDocument(uriString: String) = withContext(Dispatchers.IO) {
        val existing = dao.getByUri(uriString)
        dao.deleteByUri(uriString)

        existing?.thumbnailPath?.let { path ->
            runCatching {
                val file = File(path)
                if (file.exists()) file.delete()
            }
        }
        runCatching {
            val expectedThumb = ThumbnailGenerator.thumbnailFileForUri(appContext, uriString)
            if (expectedThumb.exists()) expectedThumb.delete()
        }
    }

    fun getDefaultReadingTheme(): ReadingTheme {
        val saved = prefs.getString(KEY_DEFAULT_READING_THEME, ReadingTheme.NORMAL.name)
            ?: ReadingTheme.NORMAL.name
        return runCatching { ReadingTheme.valueOf(saved) }.getOrDefault(ReadingTheme.NORMAL)
    }

    fun setDefaultReadingTheme(theme: ReadingTheme) {
        prefs.edit().putString(KEY_DEFAULT_READING_THEME, theme.name).apply()
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = ""
        var size = 0L
        runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                        name = cursor.getString(nameIndex).orEmpty().trim()
                    }
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        size = cursor.getLong(sizeIndex).coerceAtLeast(0L)
                    }
                }
            }
        }
        return name to size
    }

    private fun detectDocumentType(uri: Uri, displayName: String): DocumentType {
        val lowerName = displayName.lowercase(Locale.ROOT)
        val lowerPath = (uri.path ?: "").lowercase(Locale.ROOT)
        val mimeType = runCatching {
            appContext.contentResolver.getType(uri)?.lowercase(Locale.ROOT)
        }.getOrNull().orEmpty()

        return if (
            lowerName.endsWith(".md") ||
            lowerName.endsWith(".markdown") ||
            lowerPath.endsWith(".md") ||
            lowerPath.endsWith(".markdown") ||
            mimeType.contains("markdown") ||
            mimeType.contains("text/")
        ) {
            DocumentType.MARKDOWN
        } else {
            DocumentType.PDF
        }
    }

    companion object {
        private const val PREFS_NAME = "simple_reader_prefs"
        private const val KEY_DEFAULT_READING_THEME = "default_reading_theme"

        @Volatile
        private var INSTANCE: DocumentRepository? = null

        fun getInstance(context: Context): DocumentRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val appCtx = context.applicationContext
                    val db = SimpleReaderDatabase.getInstance(appCtx)
                    val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    DocumentRepository(appCtx, db.recentDocumentDao(), prefs).also { INSTANCE = it }
                }
            }
        }
    }
}
