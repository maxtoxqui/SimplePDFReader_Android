package com.simpleopen.reader.data

import com.simpleopen.reader.domain.model.AnnotationColor
import com.simpleopen.reader.domain.model.DocumentComment
import com.simpleopen.reader.domain.model.DocumentFlag
import com.simpleopen.reader.domain.model.DocumentHighlight
import com.simpleopen.reader.domain.model.DocumentType
import com.simpleopen.reader.domain.model.FitMode
import com.simpleopen.reader.domain.model.HighlightKind
import com.simpleopen.reader.domain.model.NormalizedPoint
import com.simpleopen.reader.domain.model.NormalizedRect
import com.simpleopen.reader.domain.model.ReadingTheme
import com.simpleopen.reader.domain.model.RecentDocument
import com.simpleopen.reader.domain.model.ScrollMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupManagerTest {

    @Test
    fun serializeAndParseRoundTripPreservesAllModelsAndUnicode() {
        val docs = listOf(
            RecentDocument(
                uriString = "content://com.android.externalstorage.documents/document/primary%3Anotes.pdf",
                displayName = "Apuntes \"Importantes\" — 2026.pdf",
                docType = DocumentType.PDF,
                pageCount = 42,
                lastPage = 17,
                progressPercent = 40,
                zoomScale = 1.75f,
                fitMode = FitMode.CUSTOM,
                scrollMode = ScrollMode.HORIZONTAL_PAGER,
                readingTheme = ReadingTheme.SEPIA,
                isReflowMode = true,
                reflowFontScale = 1.25f,
                horizontalLock = true,
                isPinned = true,
                thumbnailPath = "/data/user/0/com.simpleopen.reader/cache/thumb_1.png",
                fileSizeBytes = 987654L,
                lastOpenedEpochMs = 1734880000123L
            ),
            RecentDocument(
                uriString = "content://example/readme.md",
                displayName = "README.md",
                docType = DocumentType.MARKDOWN,
                pageCount = 3,
                lastPage = 0,
                progressPercent = 0,
                zoomScale = 1.0f,
                fitMode = FitMode.FIT_WIDTH,
                scrollMode = ScrollMode.VERTICAL_CONTINUOUS,
                readingTheme = ReadingTheme.DARK,
                isReflowMode = false,
                reflowFontScale = 1.0f,
                horizontalLock = false,
                isPinned = false,
                thumbnailPath = null,
                fileSizeBytes = 2048L,
                lastOpenedEpochMs = 1734870000000L
            )
        )

        val highlights = listOf(
            DocumentHighlight(
                id = 10L,
                documentUri = docs[0].uriString,
                pageIndex = 5,
                kind = HighlightKind.PDF_WORD_BOXES,
                color = AnnotationColor.GOLD,
                quotedText = "Line 1\nLine 2\t\"quoted\" \\ slash",
                rects = listOf(
                    NormalizedRect(0.1f, 0.2f, 0.8f, 0.24f),
                    NormalizedRect(0.1f, 0.25f, 0.45f, 0.29f)
                ),
                freehandPath = emptyList(),
                strokeWidthRatio = 0.025f,
                startCharOffset = -1,
                endCharOffset = -1,
                comment = "Revisar ecuación",
                createdAtEpochMs = 1734880001000L
            ),
            DocumentHighlight(
                id = 11L,
                documentUri = docs[0].uriString,
                pageIndex = 6,
                kind = HighlightKind.PDF_FREEHAND,
                color = AnnotationColor.ROSE,
                quotedText = "",
                rects = emptyList(),
                freehandPath = listOf(
                    NormalizedPoint(0.12f, 0.34f),
                    NormalizedPoint(0.25f, 0.35f),
                    NormalizedPoint(0.41f, 0.36f)
                ),
                strokeWidthRatio = 0.032f,
                startCharOffset = -1,
                endCharOffset = -1,
                comment = null,
                createdAtEpochMs = 1734880002000L
            ),
            DocumentHighlight(
                id = 12L,
                documentUri = docs[1].uriString,
                pageIndex = 0,
                kind = HighlightKind.TEXT_RANGE,
                color = AnnotationColor.SAGE,
                quotedText = "Markdown passage",
                rects = emptyList(),
                freehandPath = emptyList(),
                strokeWidthRatio = 0.025f,
                startCharOffset = 14,
                endCharOffset = 30,
                comment = "Key summary",
                createdAtEpochMs = 1734880003000L
            )
        )

        val flags = listOf(
            DocumentFlag(
                id = 20L,
                documentUri = docs[0].uriString,
                pageIndex = 12,
                label = "Capítulo 3",
                color = AnnotationColor.SKY,
                excerpt = "Introducción a sistemas",
                createdAtEpochMs = 1734880004000L
            )
        )

        val comments = listOf(
            DocumentComment(
                id = 30L,
                documentUri = docs[0].uriString,
                pageIndex = 5,
                highlightId = 10L,
                body = "Confirmar referencia bibliográfica.",
                excerpt = "Line 1",
                createdAtEpochMs = 1734880005000L
            ),
            DocumentComment(
                id = 31L,
                documentUri = docs[1].uriString,
                pageIndex = 1,
                highlightId = null,
                body = "Standalone page note",
                excerpt = "",
                createdAtEpochMs = 1734880006000L
            )
        )

        val exportedAt = 1734880009999L
        val json = BackupManager.serializeBackupJson(
            documents = docs,
            highlights = highlights,
            flags = flags,
            comments = comments,
            exportedAtEpochMs = exportedAt
        )

        val parsed = BackupManager.parseBackupJson(json)
        assertEquals(BackupManager.BACKUP_SCHEMA_VERSION, parsed.schemaVersion)
        assertEquals(exportedAt, parsed.exportedAtEpochMs)
        assertEquals(docs, parsed.documents)
        assertEquals(highlights, parsed.highlights)
        assertEquals(flags, parsed.flags)
        assertEquals(comments, parsed.comments)
        assertNull(parsed.documents[1].thumbnailPath)
        assertNull(parsed.highlights[1].comment)
        assertNull(parsed.comments[1].highlightId)
    }

    @Test
    fun serializeAndParseEmptyCollectionsRoundTrip() {
        val json = BackupManager.serializeBackupJson(
            documents = emptyList(),
            highlights = emptyList(),
            flags = emptyList(),
            comments = emptyList(),
            exportedAtEpochMs = 42L
        )

        val parsed = BackupManager.parseBackupJson(json)
        assertEquals(BackupManager.BACKUP_SCHEMA_VERSION, parsed.schemaVersion)
        assertEquals(42L, parsed.exportedAtEpochMs)
        assertTrue(parsed.documents.isEmpty())
        assertTrue(parsed.highlights.isEmpty())
        assertTrue(parsed.flags.isEmpty())
        assertTrue(parsed.comments.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseRejectsUnsupportedSchemaVersion() {
        val json = """{"schemaVersion": 99, "documents": [], "highlights": [], "flags": [], "comments": []}"""
        BackupManager.parseBackupJson(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseRejectsMissingSchemaVersion() {
        val json = """{"documents": []}"""
        BackupManager.parseBackupJson(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseRejectsMalformedJson() {
        BackupManager.parseBackupJson("{not valid json")
    }

    @Test
    fun entityGeometryCodecRoundTrip() {
        val rects = listOf(
            NormalizedRect(0.05f, 0.1f, 0.95f, 0.15f),
            NormalizedRect(0.05f, 0.18f, 0.5f, 0.23f)
        )
        val encodedRects = GeometryCodec.encodeRects(rects)
        assertEquals(rects, GeometryCodec.decodeRects(encodedRects))
        assertTrue(GeometryCodec.decodeRects("[]").isEmpty())

        val points = listOf(
            NormalizedPoint(0.1f, 0.2f),
            NormalizedPoint(0.3f, 0.4f),
            NormalizedPoint(0.5f, 0.6f)
        )
        val encodedPoints = GeometryCodec.encodePoints(points)
        assertEquals(points, GeometryCodec.decodePoints(encodedPoints))
        assertTrue(GeometryCodec.decodePoints("[]").isEmpty())
    }
}
