package com.simpleopen.reader.engine

import android.content.Context
import android.net.Uri
import com.simpleopen.reader.domain.model.SearchMatch
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MarkdownEngine {

    sealed class MdBlock {
        data class Heading(val level: Int, val text: String) : MdBlock()
        data class Paragraph(val text: String) : MdBlock()
        data class BulletItem(val indent: Int, val text: String) : MdBlock()
        data class NumberedItem(val number: Int, val text: String) : MdBlock()
        data class CodeBlock(val language: String?, val code: String) : MdBlock()
        data class Quote(val text: String) : MdBlock()
        data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock()
        data object ThematicBreak : MdBlock()
    }

    private val FENCE_OPEN_REGEX = Regex("""^\s{0,3}(`{3,}|~{3,})\s*([^\s`~]*)?.*$""")
    private val HEADING_REGEX = Regex("""^\s{0,3}(#{1,6})(?:\s+(.*?))?\s*$""")
    private val TRAILING_HASHES_REGEX = Regex("""\s+#+\s*$""")
    private val THEMATIC_BREAK_REGEX =
        Regex("""^\s{0,3}(?:(?:-\s*){3,}|(?:\*\s*){3,}|(?:_\s*){3,})$""")
    private val QUOTE_REGEX = Regex("""^\s{0,3}> ?(.*)$""")
    private val BULLET_REGEX = Regex("""^(\s*)([-*+])\s+(.+)$""")
    private val NUMBERED_REGEX = Regex("""^\s*(\d+)[.)]\s+(.+)$""")
    private val TABLE_DELIMITER_CELL_REGEX = Regex("""^:?-{1,}:?$""")

    suspend fun loadMarkdown(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val inputStream = if (uri.scheme == "file" && uri.path != null) {
                    File(uri.path!!).inputStream()
                } else {
                    context.contentResolver.openInputStream(uri)
                        ?: throw IOException("Unable to open input stream for $uri")
                }
                inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    reader.readText().removePrefix("\uFEFF")
                }
            }
        }

    suspend fun saveMarkdown(context: Context, uri: Uri, content: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (uri.scheme == "file" && uri.path != null) {
                    File(uri.path!!).writeText(content, Charsets.UTF_8)
                    return@runCatching
                }

                val resolver = context.contentResolver
                val outputStream = runCatching {
                    resolver.openOutputStream(uri, "wt")
                }.getOrNull()
                    ?: runCatching { resolver.openOutputStream(uri, "w") }.getOrNull()
                    ?: resolver.openOutputStream(uri)
                    ?: throw IOException("Unable to open output stream for $uri")

                outputStream.use { out ->
                    // Ensure underlying FileOutputStream is truncated even when "w" fallback was used.
                    runCatching {
                        (out as? FileOutputStream)?.channel?.truncate(0L)
                    }
                    out.write(content.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
            }
        }

    fun parseBlocks(raw: String): List<MdBlock> {
        if (raw.isBlank()) return emptyList()

        val normalized = raw
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        val lines = normalized.split('\n')
        val blocks = mutableListOf<MdBlock>()

        var i = 0
        while (i < lines.size) {
            val line = lines[i]

            // 1. Blank lines
            if (line.isBlank()) {
                i++
                continue
            }

            // 2. Fenced code block (``` or ~~~)
            val fenceMatch = FENCE_OPEN_REGEX.matchEntire(line)
            if (fenceMatch != null) {
                val fenceToken = fenceMatch.groupValues[1]
                val fenceChar = fenceToken[0]
                val fenceLen = fenceToken.length
                val language = fenceMatch.groupValues[2].trim().takeIf { it.isNotEmpty() }

                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size) {
                    val candidate = lines[i]
                    if (isClosingFence(candidate, fenceChar, fenceLen)) {
                        i++
                        break
                    }
                    codeLines.add(candidate)
                    i++
                }
                blocks.add(
                    MdBlock.CodeBlock(
                        language = language,
                        code = codeLines.joinToString("\n")
                    )
                )
                continue
            }

            // 3. ATX Heading (# .. ######)
            val headingMatch = parseHeading(line)
            if (headingMatch != null) {
                blocks.add(headingMatch)
                i++
                continue
            }

            // 4. Thematic break (---, ***, ___) — evaluated before bullets so `* * *` / `---` isn't a bullet
            if (THEMATIC_BREAK_REGEX.matches(line)) {
                blocks.add(MdBlock.ThematicBreak)
                i++
                continue
            }

            // 5. GFM Table (header row + delimiter row)
            if (i + 1 < lines.size && isGfmTableStart(line, lines[i + 1])) {
                val headers = parseTableCells(line)
                i += 2 // skip header and delimiter rows
                val rows = mutableListOf<List<String>>()
                while (i < lines.size) {
                    val rowLine = lines[i]
                    if (
                        rowLine.isBlank() ||
                        !rowLine.contains('|') ||
                        FENCE_OPEN_REGEX.matches(rowLine) ||
                        parseHeading(rowLine) != null ||
                        THEMATIC_BREAK_REGEX.matches(rowLine) ||
                        QUOTE_REGEX.matches(rowLine)
                    ) {
                        break
                    }
                    val rawCells = parseTableCells(rowLine)
                    val normalizedCells = when {
                        rawCells.size == headers.size -> rawCells
                        rawCells.size < headers.size ->
                            rawCells + List(headers.size - rawCells.size) { "" }
                        else -> rawCells.take(headers.size)
                    }
                    rows.add(normalizedCells)
                    i++
                }
                blocks.add(MdBlock.Table(headers = headers, rows = rows))
                continue
            }

            // 6. Blockquote (> ...)
            val quoteMatch = QUOTE_REGEX.matchEntire(line)
            if (quoteMatch != null) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size) {
                    val qm = QUOTE_REGEX.matchEntire(lines[i]) ?: break
                    quoteLines.add(qm.groupValues[1].trimEnd())
                    i++
                }
                val quoteText = quoteLines.joinToString("\n").trim()
                blocks.add(MdBlock.Quote(text = quoteText))
                continue
            }

            // 7. Bullet list item (- / * / +)
            val bulletMatch = BULLET_REGEX.matchEntire(line)
            if (bulletMatch != null) {
                val leadingWhitespace = bulletMatch.groupValues[1]
                val indentSpaces = leadingWhitespace.fold(0) { acc, ch ->
                    acc + if (ch == '\t') 2 else 1
                }
                val indentLevel = indentSpaces / 2
                val itemParts = mutableListOf(bulletMatch.groupValues[3].trim())
                i++
                // Indented continuation lines belonging to this bullet item
                while (i < lines.size) {
                    val next = lines[i]
                    if (
                        next.isBlank() ||
                        (!next.startsWith("  ") && !next.startsWith("\t")) ||
                        isSpecialBlockStart(lines, i)
                    ) {
                        break
                    }
                    itemParts.add(next.trim())
                    i++
                }
                blocks.add(
                    MdBlock.BulletItem(
                        indent = indentLevel,
                        text = itemParts.joinToString(" ")
                    )
                )
                continue
            }

            // 8. Numbered list item (1. / 1))
            val numberedMatch = NUMBERED_REGEX.matchEntire(line)
            if (numberedMatch != null) {
                val number = numberedMatch.groupValues[1].toIntOrNull() ?: 1
                val itemParts = mutableListOf(numberedMatch.groupValues[2].trim())
                i++
                while (i < lines.size) {
                    val next = lines[i]
                    if (
                        next.isBlank() ||
                        (!next.startsWith("  ") && !next.startsWith("\t")) ||
                        isSpecialBlockStart(lines, i)
                    ) {
                        break
                    }
                    itemParts.add(next.trim())
                    i++
                }
                blocks.add(
                    MdBlock.NumberedItem(
                        number = number,
                        text = itemParts.joinToString(" ")
                    )
                )
                continue
            }

            // 9. Multi-line paragraph
            val paragraphBuilder = StringBuilder()
            while (i < lines.size) {
                val pLine = lines[i]
                if (pLine.isBlank() || (paragraphBuilder.isNotEmpty() && isSpecialBlockStart(lines, i))) {
                    break
                }
                val hasHardBreak = pLine.endsWith("  ") || pLine.endsWith("\\")
                val cleaned = if (pLine.endsWith("\\")) {
                    pLine.dropLast(1).trim()
                } else {
                    pLine.trim()
                }

                if (paragraphBuilder.isEmpty()) {
                    paragraphBuilder.append(cleaned)
                } else {
                    val prevEndedWithNewline = paragraphBuilder.endsWith("\n")
                    if (!prevEndedWithNewline) {
                        paragraphBuilder.append(' ')
                    }
                    paragraphBuilder.append(cleaned)
                }

                if (hasHardBreak) {
                    paragraphBuilder.append('\n')
                }
                i++
            }
            val paragraphText = paragraphBuilder.toString().trim()
            if (paragraphText.isNotEmpty()) {
                blocks.add(MdBlock.Paragraph(text = paragraphText))
            }
        }

        return blocks
    }

    fun search(raw: String, query: String): List<SearchMatch> {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty() || raw.isBlank()) return emptyList()

        val blocks = parseBlocks(raw)
        if (blocks.isEmpty()) return emptyList()

        val matches = mutableListOf<SearchMatch>()
        var globalMatchIndex = 0

        blocks.forEachIndexed { blockIndex, block ->
            val searchableText = extractSearchableText(block)
            if (searchableText.isEmpty()) return@forEachIndexed

            var searchFrom = 0
            while (searchFrom < searchableText.length) {
                val foundAt = searchableText.indexOf(trimmedQuery, searchFrom, ignoreCase = true)
                if (foundAt < 0) break

                val snippet = buildContextSnippet(
                    text = searchableText,
                    matchStart = foundAt,
                    matchLength = trimmedQuery.length
                )
                matches.add(
                    SearchMatch(
                        index = globalMatchIndex++,
                        pageIndex = blockIndex,
                        snippet = snippet,
                        matchStartInPage = foundAt,
                        matchLength = trimmedQuery.length
                    )
                )
                searchFrom = foundAt + trimmedQuery.length.coerceAtLeast(1)
            }
        }

        return matches
    }

    private fun extractSearchableText(block: MdBlock): String {
        return when (block) {
            is MdBlock.Heading -> stripInlineFormatting(block.text)
            is MdBlock.Paragraph -> stripInlineFormatting(block.text)
            is MdBlock.BulletItem -> stripInlineFormatting(block.text)
            is MdBlock.NumberedItem -> stripInlineFormatting(block.text)
            is MdBlock.CodeBlock -> block.code
            is MdBlock.Quote -> stripInlineFormatting(block.text)
            is MdBlock.Table -> {
                buildList {
                    add(block.headers.joinToString(" | ") { stripInlineFormatting(it) })
                    block.rows.forEach { row ->
                        add(row.joinToString(" | ") { stripInlineFormatting(it) })
                    }
                }.joinToString("\n")
            }
            MdBlock.ThematicBreak -> ""
        }
    }

    private fun stripInlineFormatting(rawInline: String): String {
        if (rawInline.isEmpty()) return ""
        val out = StringBuilder(rawInline.length)
        var idx = 0
        val len = rawInline.length
        while (idx < len) {
            if (rawInline[idx] == '`') {
                val closeTick = rawInline.indexOf('`', idx + 1)
                if (closeTick > idx + 1) {
                    out.append(rawInline, idx + 1, closeTick)
                    idx = closeTick + 1
                    continue
                }
            }
            if (idx + 3 < len &&
                ((rawInline[idx] == '*' && rawInline[idx + 1] == '*') ||
                    (rawInline[idx] == '_' && rawInline[idx + 1] == '_'))
            ) {
                val marker = rawInline.substring(idx, idx + 2)
                val closeIdx = rawInline.indexOf(marker, idx + 2)
                if (closeIdx > idx + 2) {
                    out.append(rawInline, idx + 2, closeIdx)
                    idx = closeIdx + 2
                    continue
                }
            }
            if (idx + 3 < len && rawInline[idx] == '~' && rawInline[idx + 1] == '~') {
                val closeIdx = rawInline.indexOf("~~", idx + 2)
                if (closeIdx > idx + 2) {
                    out.append(rawInline, idx + 2, closeIdx)
                    idx = closeIdx + 2
                    continue
                }
            }
            if (rawInline[idx] == '*' && idx + 2 < len && rawInline[idx + 1] != ' ') {
                val closeIdx = rawInline.indexOf('*', idx + 1)
                if (closeIdx > idx + 1) {
                    out.append(rawInline, idx + 1, closeIdx)
                    idx = closeIdx + 1
                    continue
                }
            }
            if (rawInline[idx] == '[') {
                val closeBracket = rawInline.indexOf(']', idx + 1)
                if (closeBracket > idx + 1 &&
                    closeBracket + 1 < len &&
                    rawInline[closeBracket + 1] == '('
                ) {
                    val closeParen = rawInline.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 1) {
                        out.append(rawInline, idx + 1, closeBracket)
                        idx = closeParen + 1
                        continue
                    }
                }
            }
            out.append(rawInline[idx])
            idx++
        }
        return out.toString()
    }

    private fun isClosingFence(line: String, fenceChar: Char, minLen: Int): Boolean {
        val trimmedLead = line.dropWhile { it == ' ' }
        if (line.length - trimmedLead.length > 3) return false
        var count = 0
        var idx = 0
        while (idx < trimmedLead.length && trimmedLead[idx] == fenceChar) {
            count++
            idx++
        }
        if (count < minLen) return false
        return trimmedLead.substring(idx).all { it.isWhitespace() }
    }

    private fun parseHeading(line: String): MdBlock.Heading? {
        // Must have space after hashes (or empty heading like "##") to follow ATX spec.
        val trimmedLead = line.dropWhile { it == ' ' }
        if (line.length - trimmedLead.length > 3) return null
        if (!trimmedLead.startsWith('#')) return null

        val hashes = trimmedLead.takeWhile { it == '#' }
        if (hashes.length !in 1..6) return null

        val rest = trimmedLead.substring(hashes.length)
        if (rest.isNotEmpty() && !rest[0].isWhitespace()) {
            return null
        }

        val match = HEADING_REGEX.matchEntire(line) ?: return null
        val level = match.groupValues[1].length
        val rawTitle = match.groupValues[2]
            .replace(TRAILING_HASHES_REGEX, "")
            .trim()
        return MdBlock.Heading(level = level, text = rawTitle)
    }

    private fun isGfmTableStart(headerLine: String, delimiterLine: String): Boolean {
        if (!headerLine.contains('|') || !delimiterLine.contains('|')) return false
        val headerCells = parseTableCells(headerLine)
        val delimiterCells = parseTableCells(delimiterLine)
        if (headerCells.isEmpty() || delimiterCells.isEmpty()) return false
        if (headerCells.size != delimiterCells.size) return false
        return delimiterCells.all { cell ->
            TABLE_DELIMITER_CELL_REGEX.matches(cell.trim())
        }
    }

    private fun parseTableCells(line: String): List<String> {
        var working = line.trim()
        if (working.startsWith("|")) {
            working = working.substring(1)
        }
        if (working.endsWith("|") && !working.endsWith("\\|")) {
            working = working.dropLast(1)
        }

        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var idx = 0
        while (idx < working.length) {
            val ch = working[idx]
            if (ch == '\\' && idx + 1 < working.length && working[idx + 1] == '|') {
                current.append('|')
                idx += 2
                continue
            }
            if (ch == '|') {
                cells.add(current.toString().trim())
                current.setLength(0)
            } else {
                current.append(ch)
            }
            idx++
        }
        cells.add(current.toString().trim())
        return cells
    }

    private fun isSpecialBlockStart(lines: List<String>, index: Int): Boolean {
        val line = lines[index]
        if (FENCE_OPEN_REGEX.matches(line)) return true
        if (parseHeading(line) != null) return true
        if (THEMATIC_BREAK_REGEX.matches(line)) return true
        if (QUOTE_REGEX.matches(line)) return true
        if (BULLET_REGEX.matches(line)) return true
        if (NUMBERED_REGEX.matches(line)) return true
        if (index + 1 < lines.size && isGfmTableStart(line, lines[index + 1])) return true
        return false
    }

    private fun buildContextSnippet(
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
