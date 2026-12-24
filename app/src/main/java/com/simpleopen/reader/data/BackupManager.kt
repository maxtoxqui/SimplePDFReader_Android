package com.simpleopen.reader.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.simpleopen.reader.model.AnnotationColor
import com.simpleopen.reader.model.BackupSummary
import com.simpleopen.reader.model.DocumentComment
import com.simpleopen.reader.model.DocumentFlag
import com.simpleopen.reader.model.DocumentHighlight
import com.simpleopen.reader.model.DocumentType
import com.simpleopen.reader.model.FitMode
import com.simpleopen.reader.model.HighlightKind
import com.simpleopen.reader.model.NormalizedPoint
import com.simpleopen.reader.model.NormalizedRect
import com.simpleopen.reader.model.ReadingTheme
import com.simpleopen.reader.model.RecentDocument
import com.simpleopen.reader.model.ScrollMode
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal data class BackupPayload(
    val schemaVersion: Int,
    val exportedAtEpochMs: Long,
    val documents: List<RecentDocument>,
    val highlights: List<DocumentHighlight>,
    val flags: List<DocumentFlag>,
    val comments: List<DocumentComment>
)

class BackupManager private constructor(
    private val appContext: Context,
    private val database: SimpleReaderDatabase
) {

    suspend fun exportBackupToUri(targetUri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val recentDao = database.recentDocumentDao()
            val annotationDao = database.annotationDao()

            val documents = recentDao.observeAll().first().map { it.toDomain() }
            val highlights = annotationDao.getAllHighlights().map { it.toDomain() }
            val flags = annotationDao.getAllFlags().map { it.toDomain() }
            val comments = annotationDao.getAllComments().map { it.toDomain() }

            val json = serializeBackupJson(
                documents = documents,
                highlights = highlights,
                flags = flags,
                comments = comments
            )

            openTruncatingOutputStream(targetUri).use { stream ->
                runCatching {
                    (stream as? java.io.FileOutputStream)?.channel?.truncate(0L)
                }
                stream.write(json.toByteArray(Charsets.UTF_8))
                stream.flush()
            }

            BackupSummary(
                documentsCount = documents.size,
                highlightsCount = highlights.size,
                flagsCount = flags.size,
                commentsCount = comments.size
            )
        }
    }

    suspend fun importBackupFromUri(sourceUri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val json = appContext.contentResolver.openInputStream(sourceUri)?.use { stream ->
                stream.readBytes().toString(Charsets.UTF_8)
            } ?: throw IOException("Unable to open backup file for reading.")

            val payload = parseBackupJson(json)
            val recentDao = database.recentDocumentDao()
            val annotationDao = database.annotationDao()

            database.withTransaction {
                for (doc in payload.documents) {
                    val existing = recentDao.getByUri(doc.uriString)
                    val merged = if (existing != null && doc.thumbnailPath.isNullOrBlank()) {
                        doc.copy(thumbnailPath = existing.thumbnailPath)
                    } else {
                        doc
                    }
                    recentDao.upsert(RecentDocumentEntity.fromDomain(merged))
                }

                val existingHighlights = annotationDao.getAllHighlights().map { it.toDomain() }
                val highlightKeyToId = LinkedHashMap<HighlightNaturalKey, Long>(existingHighlights.size)
                for (existing in existingHighlights) {
                    highlightKeyToId[existing.toNaturalKey()] = existing.id
                }

                val importedHighlightIdMap = HashMap<Long, Long>()
                for (highlight in payload.highlights) {
                    val key = highlight.toNaturalKey()
                    val existingId = highlightKeyToId[key]
                    val resolvedId = if (existingId != null) {
                        existingId
                    } else {
                        val insertedId = annotationDao.insertHighlight(
                            HighlightEntity.fromDomain(highlight.copy(id = 0L))
                        )
                        highlightKeyToId[key] = insertedId
                        insertedId
                    }
                    if (highlight.id != 0L) {
                        importedHighlightIdMap[highlight.id] = resolvedId
                    }
                }

                val existingFlags = annotationDao.getAllFlags().map { it.toDomain().toNaturalKey() }.toMutableSet()
                for (flag in payload.flags) {
                    val key = flag.toNaturalKey()
                    if (existingFlags.add(key)) {
                        annotationDao.insertFlag(FlagEntity.fromDomain(flag.copy(id = 0L)))
                    }
                }

                val existingComments = annotationDao.getAllComments().map { it.toDomain().toNaturalKey() }.toMutableSet()
                for (comment in payload.comments) {
                    val remappedHighlightId = comment.highlightId?.let { oldId ->
                        importedHighlightIdMap[oldId] ?: oldId
                    }
                    val normalizedComment = comment.copy(id = 0L, highlightId = remappedHighlightId)
                    val key = normalizedComment.toNaturalKey()
                    if (existingComments.add(key)) {
                        annotationDao.insertComment(CommentEntity.fromDomain(normalizedComment))
                    }
                }
            }

            BackupSummary(
                documentsCount = payload.documents.size,
                highlightsCount = payload.highlights.size,
                flagsCount = payload.flags.size,
                commentsCount = payload.comments.size
            )
        }
    }

    private fun openTruncatingOutputStream(targetUri: Uri): OutputStream {
        val resolver = appContext.contentResolver
        val stream = runCatching { resolver.openOutputStream(targetUri, "wt") }.getOrNull()
            ?: resolver.openOutputStream(targetUri, "w")
        return stream ?: throw IOException("Unable to open backup destination for writing.")
    }

    private data class HighlightNaturalKey(
        val documentUri: String,
        val pageIndex: Int,
        val kind: HighlightKind,
        val color: AnnotationColor,
        val quotedText: String,
        val rectsJson: String,
        val freehandPathJson: String,
        val startCharOffset: Int,
        val endCharOffset: Int,
        val comment: String?,
        val createdAtEpochMs: Long
    )

    private data class FlagNaturalKey(
        val documentUri: String,
        val pageIndex: Int,
        val label: String,
        val color: AnnotationColor,
        val excerpt: String,
        val createdAtEpochMs: Long
    )

    private data class CommentNaturalKey(
        val documentUri: String,
        val pageIndex: Int,
        val highlightId: Long?,
        val body: String,
        val excerpt: String,
        val createdAtEpochMs: Long
    )

    private fun DocumentHighlight.toNaturalKey(): HighlightNaturalKey = HighlightNaturalKey(
        documentUri = documentUri,
        pageIndex = pageIndex,
        kind = kind,
        color = color,
        quotedText = quotedText,
        rectsJson = GeometryCodec.encodeRects(rects),
        freehandPathJson = GeometryCodec.encodePoints(freehandPath),
        startCharOffset = startCharOffset,
        endCharOffset = endCharOffset,
        comment = comment,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun DocumentFlag.toNaturalKey(): FlagNaturalKey = FlagNaturalKey(
        documentUri = documentUri,
        pageIndex = pageIndex,
        label = label,
        color = color,
        excerpt = excerpt,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun DocumentComment.toNaturalKey(): CommentNaturalKey = CommentNaturalKey(
        documentUri = documentUri,
        pageIndex = pageIndex,
        highlightId = highlightId,
        body = body,
        excerpt = excerpt,
        createdAtEpochMs = createdAtEpochMs
    )

    companion object {
        const val BACKUP_SCHEMA_VERSION = 1
        private const val APP_IDENTIFIER = "SimpleReader"

        @Volatile
        private var INSTANCE: BackupManager? = null

        fun getInstance(context: Context): BackupManager {
            return INSTANCE ?: synchronized(this) {
                val appContext = context.applicationContext
                INSTANCE ?: BackupManager(
                    appContext = appContext,
                    database = SimpleReaderDatabase.getInstance(appContext)
                ).also { INSTANCE = it }
            }
        }

        internal fun serializeBackupJson(
            documents: List<RecentDocument>,
            highlights: List<DocumentHighlight>,
            flags: List<DocumentFlag>,
            comments: List<DocumentComment>,
            exportedAtEpochMs: Long = System.currentTimeMillis()
        ): String {
            val root = linkedMapOf<String, Any?>(
                "app" to APP_IDENTIFIER,
                "schemaVersion" to BACKUP_SCHEMA_VERSION,
                "exportedAtEpochMs" to exportedAtEpochMs,
                "documents" to documents.map { doc ->
                    linkedMapOf<String, Any?>(
                        "uriString" to doc.uriString,
                        "displayName" to doc.displayName,
                        "docType" to doc.docType.name,
                        "pageCount" to doc.pageCount,
                        "lastPage" to doc.lastPage,
                        "progressPercent" to doc.progressPercent,
                        "zoomScale" to doc.zoomScale,
                        "fitMode" to doc.fitMode.name,
                        "scrollMode" to doc.scrollMode.name,
                        "readingTheme" to doc.readingTheme.name,
                        "isReflowMode" to doc.isReflowMode,
                        "reflowFontScale" to doc.reflowFontScale,
                        "horizontalLock" to doc.horizontalLock,
                        "isPinned" to doc.isPinned,
                        "thumbnailPath" to doc.thumbnailPath,
                        "fileSizeBytes" to doc.fileSizeBytes,
                        "lastOpenedEpochMs" to doc.lastOpenedEpochMs
                    )
                },
                "highlights" to highlights.map { h ->
                    linkedMapOf<String, Any?>(
                        "id" to h.id,
                        "documentUri" to h.documentUri,
                        "pageIndex" to h.pageIndex,
                        "kind" to h.kind.name,
                        "color" to h.color.name,
                        "quotedText" to h.quotedText,
                        "rects" to h.rects.map { r ->
                            linkedMapOf<String, Any?>(
                                "left" to r.left,
                                "top" to r.top,
                                "right" to r.right,
                                "bottom" to r.bottom
                            )
                        },
                        "freehandPath" to h.freehandPath.map { p ->
                            linkedMapOf<String, Any?>(
                                "x" to p.x,
                                "y" to p.y
                            )
                        },
                        "strokeWidthRatio" to h.strokeWidthRatio,
                        "startCharOffset" to h.startCharOffset,
                        "endCharOffset" to h.endCharOffset,
                        "comment" to h.comment,
                        "createdAtEpochMs" to h.createdAtEpochMs
                    )
                },
                "flags" to flags.map { f ->
                    linkedMapOf<String, Any?>(
                        "id" to f.id,
                        "documentUri" to f.documentUri,
                        "pageIndex" to f.pageIndex,
                        "label" to f.label,
                        "color" to f.color.name,
                        "excerpt" to f.excerpt,
                        "createdAtEpochMs" to f.createdAtEpochMs
                    )
                },
                "comments" to comments.map { c ->
                    linkedMapOf<String, Any?>(
                        "id" to c.id,
                        "documentUri" to c.documentUri,
                        "pageIndex" to c.pageIndex,
                        "highlightId" to c.highlightId,
                        "body" to c.body,
                        "excerpt" to c.excerpt,
                        "createdAtEpochMs" to c.createdAtEpochMs
                    )
                }
            )
            return JsonCodec.stringify(root)
        }

        internal fun parseBackupJson(json: String): BackupPayload {
            if (json.isBlank()) {
                throw IllegalArgumentException("Backup JSON is empty.")
            }
            val parsed = JsonCodec.parse(json)
            val root = parsed as? Map<*, *>
                ?: throw IllegalArgumentException("Backup root must be a JSON object.")

            val schemaVersion = root.requireInt("schemaVersion")
            if (schemaVersion != BACKUP_SCHEMA_VERSION) {
                throw IllegalArgumentException(
                    "Unsupported backup schemaVersion: $schemaVersion (expected $BACKUP_SCHEMA_VERSION)."
                )
            }

            val exportedAtEpochMs = root.optLong("exportedAtEpochMs", 0L)
            val documents = root.optArray("documents").map { item ->
                val obj = item as? Map<*, *>
                    ?: throw IllegalArgumentException("Document entry must be a JSON object.")
                RecentDocument(
                    uriString = obj.requireString("uriString"),
                    displayName = obj.optString("displayName", "Untitled"),
                    docType = runCatching {
                        DocumentType.valueOf(obj.optString("docType", DocumentType.PDF.name))
                    }.getOrDefault(DocumentType.PDF),
                    pageCount = obj.optInt("pageCount", 0),
                    lastPage = obj.optInt("lastPage", 0),
                    progressPercent = obj.optInt("progressPercent", 0),
                    zoomScale = obj.optFloat("zoomScale", 1f),
                    fitMode = runCatching {
                        FitMode.valueOf(obj.optString("fitMode", FitMode.FIT_WIDTH.name))
                    }.getOrDefault(FitMode.FIT_WIDTH),
                    scrollMode = runCatching {
                        ScrollMode.valueOf(obj.optString("scrollMode", ScrollMode.VERTICAL_CONTINUOUS.name))
                    }.getOrDefault(ScrollMode.VERTICAL_CONTINUOUS),
                    readingTheme = runCatching {
                        ReadingTheme.valueOf(obj.optString("readingTheme", ReadingTheme.NORMAL.name))
                    }.getOrDefault(ReadingTheme.NORMAL),
                    isReflowMode = obj.optBoolean("isReflowMode", false),
                    reflowFontScale = obj.optFloat("reflowFontScale", 1.0f),
                    horizontalLock = obj.optBoolean("horizontalLock", false),
                    isPinned = obj.optBoolean("isPinned", false),
                    thumbnailPath = obj.optNullableString("thumbnailPath"),
                    fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
                    lastOpenedEpochMs = obj.optLong("lastOpenedEpochMs", 0L)
                )
            }

            val highlights = root.optArray("highlights").map { item ->
                val obj = item as? Map<*, *>
                    ?: throw IllegalArgumentException("Highlight entry must be a JSON object.")
                val rects = obj.optArray("rects").mapNotNull { rItem ->
                    val rObj = rItem as? Map<*, *> ?: return@mapNotNull null
                    NormalizedRect(
                        left = rObj.optFloat("left", 0f),
                        top = rObj.optFloat("top", 0f),
                        right = rObj.optFloat("right", 0f),
                        bottom = rObj.optFloat("bottom", 0f)
                    )
                }
                val freehandPath = obj.optArray("freehandPath").mapNotNull { pItem ->
                    val pObj = pItem as? Map<*, *> ?: return@mapNotNull null
                    NormalizedPoint(
                        x = pObj.optFloat("x", 0f),
                        y = pObj.optFloat("y", 0f)
                    )
                }
                DocumentHighlight(
                    id = obj.optLong("id", 0L),
                    documentUri = obj.requireString("documentUri"),
                    pageIndex = obj.optInt("pageIndex", 0),
                    kind = runCatching {
                        HighlightKind.valueOf(obj.optString("kind", HighlightKind.PDF_WORD_BOXES.name))
                    }.getOrDefault(HighlightKind.PDF_WORD_BOXES),
                    color = runCatching {
                        AnnotationColor.valueOf(obj.optString("color", AnnotationColor.GOLD.name))
                    }.getOrDefault(AnnotationColor.GOLD),
                    quotedText = obj.optString("quotedText", ""),
                    rects = rects,
                    freehandPath = freehandPath,
                    strokeWidthRatio = obj.optFloat("strokeWidthRatio", 0.025f),
                    startCharOffset = obj.optInt("startCharOffset", -1),
                    endCharOffset = obj.optInt("endCharOffset", -1),
                    comment = obj.optNullableString("comment"),
                    createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L)
                )
            }

            val flags = root.optArray("flags").map { item ->
                val obj = item as? Map<*, *>
                    ?: throw IllegalArgumentException("Flag entry must be a JSON object.")
                DocumentFlag(
                    id = obj.optLong("id", 0L),
                    documentUri = obj.requireString("documentUri"),
                    pageIndex = obj.optInt("pageIndex", 0),
                    label = obj.optString("label", ""),
                    color = runCatching {
                        AnnotationColor.valueOf(obj.optString("color", AnnotationColor.GOLD.name))
                    }.getOrDefault(AnnotationColor.GOLD),
                    excerpt = obj.optString("excerpt", ""),
                    createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L)
                )
            }

            val comments = root.optArray("comments").map { item ->
                val obj = item as? Map<*, *>
                    ?: throw IllegalArgumentException("Comment entry must be a JSON object.")
                DocumentComment(
                    id = obj.optLong("id", 0L),
                    documentUri = obj.requireString("documentUri"),
                    pageIndex = obj.optInt("pageIndex", 0),
                    highlightId = obj.optNullableLong("highlightId"),
                    body = obj.optString("body", ""),
                    excerpt = obj.optString("excerpt", ""),
                    createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L)
                )
            }

            return BackupPayload(
                schemaVersion = schemaVersion,
                exportedAtEpochMs = exportedAtEpochMs,
                documents = documents,
                highlights = highlights,
                flags = flags,
                comments = comments
            )
        }

        private fun Map<*, *>.requireString(key: String): String {
            val value = this[key] as? String
            if (value.isNullOrBlank()) {
                throw IllegalArgumentException("Missing required string field '$key'.")
            }
            return value
        }

        private fun Map<*, *>.requireInt(key: String): Int {
            val number = this[key] as? Number
                ?: throw IllegalArgumentException("Missing required integer field '$key'.")
            return number.toInt()
        }

        private fun Map<*, *>.optString(key: String, default: String): String =
            (this[key] as? String) ?: default

        private fun Map<*, *>.optNullableString(key: String): String? =
            this[key] as? String

        private fun Map<*, *>.optInt(key: String, default: Int): Int =
            (this[key] as? Number)?.toInt() ?: default

        private fun Map<*, *>.optLong(key: String, default: Long): Long =
            (this[key] as? Number)?.toLong() ?: default

        private fun Map<*, *>.optNullableLong(key: String): Long? =
            (this[key] as? Number)?.toLong()

        private fun Map<*, *>.optFloat(key: String, default: Float): Float =
            (this[key] as? Number)?.toFloat() ?: default

        private fun Map<*, *>.optBoolean(key: String, default: Boolean): Boolean =
            (this[key] as? Boolean) ?: default

        private fun Map<*, *>.optArray(key: String): List<Any?> {
            val raw = this[key] ?: return emptyList()
            @Suppress("UNCHECKED_CAST")
            return raw as? List<Any?>
                ?: throw IllegalArgumentException("Field '$key' must be a JSON array.")
        }
    }
}

/**
 * Pure-Kotlin RFC 8259 JSON serializer and parser with zero external dependencies,
 * usable identically on Android runtime and local JVM unit tests.
 */
private object JsonCodec {

    fun stringify(value: Any?): String {
        val sb = StringBuilder()
        writeValue(sb, value, indent = 0)
        return sb.toString()
    }

    private fun writeValue(sb: StringBuilder, value: Any?, indent: Int) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(if (value) "true" else "false")
            is Int, is Long, is Short, is Byte -> sb.append(value.toString())
            is Float -> {
                if (value.isNaN() || value.isInfinite()) sb.append("0.0") else sb.append(value.toString())
            }
            is Double -> {
                if (value.isNaN() || value.isInfinite()) sb.append("0.0") else sb.append(value.toString())
            }
            is String -> writeString(sb, value)
            is Map<*, *> -> {
                if (value.isEmpty()) {
                    sb.append("{}")
                    return
                }
                sb.append("{\n")
                val entries = value.entries.toList()
                entries.forEachIndexed { idx, (k, v) ->
                    appendIndent(sb, indent + 2)
                    writeString(sb, k.toString())
                    sb.append(": ")
                    writeValue(sb, v, indent + 2)
                    if (idx < entries.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                appendIndent(sb, indent)
                sb.append('}')
            }
            is List<*> -> {
                if (value.isEmpty()) {
                    sb.append("[]")
                    return
                }
                sb.append("[\n")
                value.forEachIndexed { idx, item ->
                    appendIndent(sb, indent + 2)
                    writeValue(sb, item, indent + 2)
                    if (idx < value.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                appendIndent(sb, indent)
                sb.append(']')
            }
            else -> writeString(sb, value.toString())
        }
    }

    private fun appendIndent(sb: StringBuilder, spaces: Int) {
        repeat(spaces) { sb.append(' ') }
    }

    private fun writeString(sb: StringBuilder, s: String) {
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u")
                        sb.append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    fun parse(input: String): Any? {
        val parser = Parser(input)
        val result = parser.parseValue()
        parser.skipWhitespace()
        if (!parser.isAtEnd()) {
            throw IllegalArgumentException("Unexpected trailing character at index ${parser.pos}.")
        }
        return result
    }

    private class Parser(private val src: String) {
        var pos: Int = 0

        fun isAtEnd(): Boolean = pos >= src.length

        fun skipWhitespace() {
            while (pos < src.length && src[pos] in charArrayOf(' ', '\t', '\r', '\n')) {
                pos++
            }
        }

        fun parseValue(): Any? {
            skipWhitespace()
            if (isAtEnd()) throw IllegalArgumentException("Unexpected end of JSON input.")
            return when (val ch = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected character '$ch' at index $pos.")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            expect('{')
            skipWhitespace()
            val map = LinkedHashMap<String, Any?>()
            if (!isAtEnd() && src[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (isAtEnd() || src[pos] != '"') {
                    throw IllegalArgumentException("Expected string key at index $pos.")
                }
                val key = parseString()
                skipWhitespace()
                expect(':')
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (isAtEnd()) throw IllegalArgumentException("Unterminated JSON object.")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at index $pos.")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            expect('[')
            skipWhitespace()
            val list = ArrayList<Any?>()
            if (!isAtEnd() && src[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (isAtEnd()) throw IllegalArgumentException("Unterminated JSON array.")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at index $pos.")
                }
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (!isAtEnd()) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (isAtEnd()) throw IllegalArgumentException("Unterminated escape sequence.")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) {
                                    throw IllegalArgumentException("Incomplete unicode escape at index $pos.")
                                }
                                val hex = src.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("Invalid unicode escape '\\u$hex'.")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc' at index $pos.")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string.")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            if (isAtEnd() || src[pos] !in '0'..'9') {
                throw IllegalArgumentException("Invalid number at index $start.")
            }
            while (!isAtEnd() && src[pos] in '0'..'9') pos++
            var isFloating = false
            if (!isAtEnd() && src[pos] == '.') {
                isFloating = true
                pos++
                if (isAtEnd() || src[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid fractional number at index $start.")
                }
                while (!isAtEnd() && src[pos] in '0'..'9') pos++
            }
            if (!isAtEnd() && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloating = true
                pos++
                if (!isAtEnd() && (src[pos] == '+' || src[pos] == '-')) pos++
                if (isAtEnd() || src[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid exponent at index $start.")
                }
                while (!isAtEnd() && src[pos] in '0'..'9') pos++
            }
            val token = src.substring(start, pos)
            return if (isFloating) {
                token.toDoubleOrNull()
                    ?: throw IllegalArgumentException("Invalid floating-point number '$token'.")
            } else {
                token.toLongOrNull()
                    ?: token.toDoubleOrNull()
                    ?: throw IllegalArgumentException("Invalid integer '$token'.")
            }
        }

        private fun parseLiteral(expected: String, value: Any?): Any? {
            if (!src.startsWith(expected, pos)) {
                throw IllegalArgumentException("Expected '$expected' at index $pos.")
            }
            pos += expected.length
            return value
        }

        private fun expect(ch: Char) {
            if (isAtEnd() || src[pos] != ch) {
                throw IllegalArgumentException("Expected '$ch' at index $pos.")
            }
            pos++
        }
    }
}
