package com.simpleopen.reader.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.simpleopen.reader.domain.model.AnnotationColor
import com.simpleopen.reader.domain.model.DocumentComment
import com.simpleopen.reader.domain.model.DocumentFlag
import com.simpleopen.reader.domain.model.DocumentHighlight
import com.simpleopen.reader.domain.model.HighlightKind
import com.simpleopen.reader.domain.model.NormalizedPoint
import com.simpleopen.reader.domain.model.NormalizedRect

@Entity(
    tableName = "document_highlights",
    indices = [Index(value = ["document_uri"])]
)
data class HighlightEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "document_uri")
    val documentUri: String,
    @ColumnInfo(name = "page_index")
    val pageIndex: Int,
    @ColumnInfo(name = "kind")
    val kind: String,
    @ColumnInfo(name = "color")
    val color: String,
    @ColumnInfo(name = "quoted_text")
    val quotedText: String,
    @ColumnInfo(name = "rects_json")
    val rectsJson: String,
    @ColumnInfo(name = "freehand_path_json")
    val freehandPathJson: String,
    @ColumnInfo(name = "stroke_width_ratio")
    val strokeWidthRatio: Float,
    @ColumnInfo(name = "start_char_offset")
    val startCharOffset: Int,
    @ColumnInfo(name = "end_char_offset")
    val endCharOffset: Int,
    @ColumnInfo(name = "comment")
    val comment: String?,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long
) {
    fun toDomain(): DocumentHighlight {
        return DocumentHighlight(
            id = id,
            documentUri = documentUri,
            pageIndex = pageIndex,
            kind = runCatching { HighlightKind.valueOf(kind) }.getOrDefault(HighlightKind.PDF_WORD_BOXES),
            color = runCatching { AnnotationColor.valueOf(color) }.getOrDefault(AnnotationColor.GOLD),
            quotedText = quotedText,
            rects = GeometryCodec.decodeRects(rectsJson),
            freehandPath = GeometryCodec.decodePoints(freehandPathJson),
            strokeWidthRatio = strokeWidthRatio,
            startCharOffset = startCharOffset,
            endCharOffset = endCharOffset,
            comment = comment,
            createdAtEpochMs = createdAtEpochMs
        )
    }

    companion object {
        fun fromDomain(highlight: DocumentHighlight): HighlightEntity {
            return HighlightEntity(
                id = highlight.id,
                documentUri = highlight.documentUri,
                pageIndex = highlight.pageIndex,
                kind = highlight.kind.name,
                color = highlight.color.name,
                quotedText = highlight.quotedText,
                rectsJson = GeometryCodec.encodeRects(highlight.rects),
                freehandPathJson = GeometryCodec.encodePoints(highlight.freehandPath),
                strokeWidthRatio = highlight.strokeWidthRatio,
                startCharOffset = highlight.startCharOffset,
                endCharOffset = highlight.endCharOffset,
                comment = highlight.comment,
                createdAtEpochMs = highlight.createdAtEpochMs
            )
        }
    }
}

@Entity(
    tableName = "document_flags",
    indices = [Index(value = ["document_uri"])]
)
data class FlagEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "document_uri")
    val documentUri: String,
    @ColumnInfo(name = "page_index")
    val pageIndex: Int,
    @ColumnInfo(name = "label")
    val label: String,
    @ColumnInfo(name = "color")
    val color: String,
    @ColumnInfo(name = "excerpt")
    val excerpt: String,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long
) {
    fun toDomain(): DocumentFlag {
        return DocumentFlag(
            id = id,
            documentUri = documentUri,
            pageIndex = pageIndex,
            label = label,
            color = runCatching { AnnotationColor.valueOf(color) }.getOrDefault(AnnotationColor.GOLD),
            excerpt = excerpt,
            createdAtEpochMs = createdAtEpochMs
        )
    }

    companion object {
        fun fromDomain(flag: DocumentFlag): FlagEntity {
            return FlagEntity(
                id = flag.id,
                documentUri = flag.documentUri,
                pageIndex = flag.pageIndex,
                label = flag.label,
                color = flag.color.name,
                excerpt = flag.excerpt,
                createdAtEpochMs = flag.createdAtEpochMs
            )
        }
    }
}

@Entity(
    tableName = "document_comments",
    indices = [Index(value = ["document_uri"])]
)
data class CommentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "document_uri")
    val documentUri: String,
    @ColumnInfo(name = "page_index")
    val pageIndex: Int,
    @ColumnInfo(name = "highlight_id")
    val highlightId: Long?,
    @ColumnInfo(name = "body")
    val body: String,
    @ColumnInfo(name = "excerpt")
    val excerpt: String,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long
) {
    fun toDomain(): DocumentComment {
        return DocumentComment(
            id = id,
            documentUri = documentUri,
            pageIndex = pageIndex,
            highlightId = highlightId,
            body = body,
            excerpt = excerpt,
            createdAtEpochMs = createdAtEpochMs
        )
    }

    companion object {
        fun fromDomain(comment: DocumentComment): CommentEntity {
            return CommentEntity(
                id = comment.id,
                documentUri = comment.documentUri,
                pageIndex = comment.pageIndex,
                highlightId = comment.highlightId,
                body = comment.body,
                excerpt = comment.excerpt,
                createdAtEpochMs = comment.createdAtEpochMs
            )
        }
    }
}

internal object GeometryCodec {
    fun encodeRects(rects: List<NormalizedRect>): String {
        if (rects.isEmpty()) return "[]"
        return buildString {
            append('[')
            rects.forEachIndexed { index, rect ->
                if (index > 0) append(',')
                append('[')
                append(rect.left)
                append(',')
                append(rect.top)
                append(',')
                append(rect.right)
                append(',')
                append(rect.bottom)
                append(']')
            }
            append(']')
        }
    }

    fun decodeRects(raw: String): List<NormalizedRect> {
        val trimmed = raw.trim()
        if (trimmed.length < 4 || trimmed == "[]") return emptyList()
        val result = ArrayList<NormalizedRect>()
        val inner = trimmed.removePrefix("[").removeSuffix("]").trim()
        if (inner.isEmpty()) return emptyList()
        var idx = 0
        while (idx < inner.length) {
            val start = inner.indexOf('[', idx)
            if (start < 0) break
            val end = inner.indexOf(']', start + 1)
            if (end < 0) break
            val parts = inner.substring(start + 1, end).split(',')
            if (parts.size == 4) {
                val l = parts[0].trim().toFloatOrNull()
                val t = parts[1].trim().toFloatOrNull()
                val r = parts[2].trim().toFloatOrNull()
                val b = parts[3].trim().toFloatOrNull()
                if (l != null && t != null && r != null && b != null) {
                    result.add(NormalizedRect(l, t, r, b))
                }
            }
            idx = end + 1
        }
        return result
    }

    fun encodePoints(points: List<NormalizedPoint>): String {
        if (points.isEmpty()) return "[]"
        return buildString {
            append('[')
            points.forEachIndexed { index, point ->
                if (index > 0) append(',')
                append('[')
                append(point.x)
                append(',')
                append(point.y)
                append(']')
            }
            append(']')
        }
    }

    fun decodePoints(raw: String): List<NormalizedPoint> {
        val trimmed = raw.trim()
        if (trimmed.length < 4 || trimmed == "[]") return emptyList()
        val result = ArrayList<NormalizedPoint>()
        val inner = trimmed.removePrefix("[").removeSuffix("]").trim()
        if (inner.isEmpty()) return emptyList()
        var idx = 0
        while (idx < inner.length) {
            val start = inner.indexOf('[', idx)
            if (start < 0) break
            val end = inner.indexOf(']', start + 1)
            if (end < 0) break
            val parts = inner.substring(start + 1, end).split(',')
            if (parts.size == 2) {
                val x = parts[0].trim().toFloatOrNull()
                val y = parts[1].trim().toFloatOrNull()
                if (x != null && y != null) {
                    result.add(NormalizedPoint(x, y))
                }
            }
            idx = end + 1
        }
        return result
    }
}
