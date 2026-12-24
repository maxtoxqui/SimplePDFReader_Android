package com.simpleopen.reader.model

import androidx.compose.runtime.Immutable

enum class AnnotationColor(val argb: Long, val labelEn: String, val labelEs: String) {
    GOLD(0xFFE8C547L, "Gold", "Dorado"),
    SAGE(0xFF7CB37AL, "Sage", "Salvia"),
    SKY(0xFF6EA5D4L, "Sky", "Cielo"),
    ROSE(0xFFDF8A95L, "Rose", "Rosa"),
    LAVENDER(0xFFA98FD3L, "Lavender", "Lavanda")
}

enum class HighlightKind {
    PDF_WORD_BOXES,
    PDF_FREEHAND,
    TEXT_RANGE
}

@Immutable
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

@Immutable
data class NormalizedPoint(
    val x: Float,
    val y: Float
)

@Immutable
data class DocumentHighlight(
    val id: Long = 0L,
    val documentUri: String,
    val pageIndex: Int,
    val kind: HighlightKind,
    val color: AnnotationColor,
    val quotedText: String,
    val rects: List<NormalizedRect> = emptyList(),
    val freehandPath: List<NormalizedPoint> = emptyList(),
    val strokeWidthRatio: Float = 0.025f,
    val startCharOffset: Int = -1,
    val endCharOffset: Int = -1,
    val comment: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Immutable
data class DocumentFlag(
    val id: Long = 0L,
    val documentUri: String,
    val pageIndex: Int,
    val label: String,
    val color: AnnotationColor,
    val excerpt: String = "",
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Immutable
data class DocumentComment(
    val id: Long = 0L,
    val documentUri: String,
    val pageIndex: Int,
    val highlightId: Long? = null,
    val body: String,
    val excerpt: String = "",
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Immutable
data class DocumentChapter(
    val title: String,
    val pageIndex: Int,
    val level: Int = 0
)

@Immutable
data class PdfWordBox(
    val text: String,
    val rect: NormalizedRect
)

@Immutable
data class BackupSummary(
    val documentsCount: Int,
    val highlightsCount: Int,
    val flagsCount: Int,
    val commentsCount: Int
)
