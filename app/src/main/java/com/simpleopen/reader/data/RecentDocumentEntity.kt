package com.simpleopen.reader.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.simpleopen.reader.domain.model.DocumentType
import com.simpleopen.reader.domain.model.FitMode
import com.simpleopen.reader.domain.model.ReadingTheme
import com.simpleopen.reader.domain.model.RecentDocument
import com.simpleopen.reader.domain.model.ScrollMode

@Entity(tableName = "recent_documents")
data class RecentDocumentEntity(
    @PrimaryKey
    val uriString: String,
    val displayName: String,
    val docType: String,
    val pageCount: Int,
    val lastPage: Int,
    val progressPercent: Int,
    val zoomScale: Float,
    val fitMode: String,
    val scrollMode: String,
    val readingTheme: String,
    val isReflowMode: Boolean,
    val reflowFontScale: Float,
    val horizontalLock: Boolean,
    val isPinned: Boolean,
    val thumbnailPath: String?,
    val fileSizeBytes: Long,
    val lastOpenedEpochMs: Long
) {
    fun toDomain(): RecentDocument {
        return RecentDocument(
            uriString = uriString,
            displayName = displayName,
            docType = runCatching { DocumentType.valueOf(docType) }.getOrDefault(DocumentType.PDF),
            pageCount = pageCount,
            lastPage = lastPage,
            progressPercent = progressPercent,
            zoomScale = zoomScale,
            fitMode = runCatching { FitMode.valueOf(fitMode) }.getOrDefault(FitMode.FIT_WIDTH),
            scrollMode = runCatching { ScrollMode.valueOf(scrollMode) }.getOrDefault(ScrollMode.VERTICAL_CONTINUOUS),
            readingTheme = runCatching { ReadingTheme.valueOf(readingTheme) }.getOrDefault(ReadingTheme.NORMAL),
            isReflowMode = isReflowMode,
            reflowFontScale = reflowFontScale,
            horizontalLock = horizontalLock,
            isPinned = isPinned,
            thumbnailPath = thumbnailPath,
            fileSizeBytes = fileSizeBytes,
            lastOpenedEpochMs = lastOpenedEpochMs
        )
    }

    companion object {
        fun fromDomain(doc: RecentDocument): RecentDocumentEntity {
            return RecentDocumentEntity(
                uriString = doc.uriString,
                displayName = doc.displayName,
                docType = doc.docType.name,
                pageCount = doc.pageCount,
                lastPage = doc.lastPage,
                progressPercent = doc.progressPercent,
                zoomScale = doc.zoomScale,
                fitMode = doc.fitMode.name,
                scrollMode = doc.scrollMode.name,
                readingTheme = doc.readingTheme.name,
                isReflowMode = doc.isReflowMode,
                reflowFontScale = doc.reflowFontScale,
                horizontalLock = doc.horizontalLock,
                isPinned = doc.isPinned,
                thumbnailPath = doc.thumbnailPath,
                fileSizeBytes = doc.fileSizeBytes,
                lastOpenedEpochMs = doc.lastOpenedEpochMs
            )
        }
    }
}
