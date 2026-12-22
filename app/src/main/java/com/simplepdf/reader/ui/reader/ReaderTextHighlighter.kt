package com.simplepdf.reader.ui.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

/**
 * Safe, offline inline Markdown & case-insensitive search highlighter.
 * Uses [String.indexOf] with `ignoreCase = true` directly on the rendered string so character
 * indices always remain strictly within bounds for Spanish/Unicode text.
 */
object ReaderTextHighlighter {

    fun buildHighlightedPlainText(
        text: String,
        query: String,
        palette: ReaderPalette,
        emphasizeFirstMatch: Boolean = false
    ): AnnotatedString {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty() || text.isEmpty()) {
            return AnnotatedString(text)
        }

        return buildAnnotatedString {
            append(text)
            applySearchHighlights(
                builder = this,
                renderedText = text,
                query = trimmedQuery,
                palette = palette,
                emphasizeFirstMatch = emphasizeFirstMatch
            )
        }
    }

    /**
     * Parses lightweight inline Markdown (`**bold**`, `__bold__`, `*italic*`, `` `code` ``,
     * `~~strike~~`, and `[label](url)`) and overlays search match highlights on top.
     */
    fun buildMarkdownAnnotatedText(
        rawInline: String,
        query: String,
        palette: ReaderPalette,
        emphasizeFirstMatch: Boolean = false
    ): AnnotatedString {
        if (rawInline.isEmpty()) return AnnotatedString("")

        val trimmedQuery = query.trim()
        val hasInlineSyntax = rawInline.indexOfAny(INLINE_MARKERS) >= 0
        if (!hasInlineSyntax) {
            return if (trimmedQuery.isEmpty()) {
                AnnotatedString(rawInline)
            } else {
                buildHighlightedPlainText(rawInline, trimmedQuery, palette, emphasizeFirstMatch)
            }
        }

        val plainAccumulator = StringBuilder(rawInline.length)

        return buildAnnotatedString {
            var idx = 0
            val len = rawInline.length
            var literalStart = 0

            fun flushLiteral(endExclusive: Int) {
                if (endExclusive > literalStart) {
                    val segment = rawInline.substring(literalStart, endExclusive)
                    plainAccumulator.append(segment)
                    append(segment)
                }
            }

            while (idx < len) {
                // 1. Inline code: `code`
                if (rawInline[idx] == '`') {
                    val closeTick = rawInline.indexOf('`', idx + 1)
                    if (closeTick > idx + 1) {
                        flushLiteral(idx)
                        val codePart = rawInline.substring(idx + 1, closeTick)
                        plainAccumulator.append(codePart)
                        pushStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = palette.codeBackground,
                                color = palette.primaryInk
                            )
                        )
                        append(codePart)
                        pop()
                        idx = closeTick + 1
                        literalStart = idx
                        continue
                    }
                }

                // 2. Bold: **text** or __text__
                if (idx + 3 < len &&
                    ((rawInline[idx] == '*' && rawInline[idx + 1] == '*') ||
                        (rawInline[idx] == '_' && rawInline[idx + 1] == '_'))
                ) {
                    val marker = rawInline.substring(idx, idx + 2)
                    val closeIdx = rawInline.indexOf(marker, idx + 2)
                    if (closeIdx > idx + 2) {
                        flushLiteral(idx)
                        val inner = rawInline.substring(idx + 2, closeIdx)
                        plainAccumulator.append(inner)
                        pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                        append(inner)
                        pop()
                        idx = closeIdx + 2
                        literalStart = idx
                        continue
                    }
                }

                // 3. Strikethrough: ~~text~~
                if (idx + 3 < len && rawInline[idx] == '~' && rawInline[idx + 1] == '~') {
                    val closeIdx = rawInline.indexOf("~~", idx + 2)
                    if (closeIdx > idx + 2) {
                        flushLiteral(idx)
                        val inner = rawInline.substring(idx + 2, closeIdx)
                        plainAccumulator.append(inner)
                        pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                        append(inner)
                        pop()
                        idx = closeIdx + 2
                        literalStart = idx
                        continue
                    }
                }

                // 4. Italic: *text* (single asterisk not followed by space)
                if (rawInline[idx] == '*' && idx + 2 < len && rawInline[idx + 1] != ' ') {
                    val closeIdx = rawInline.indexOf('*', idx + 1)
                    if (closeIdx > idx + 1) {
                        flushLiteral(idx)
                        val inner = rawInline.substring(idx + 1, closeIdx)
                        plainAccumulator.append(inner)
                        pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                        append(inner)
                        pop()
                        idx = closeIdx + 1
                        literalStart = idx
                        continue
                    }
                }

                // 5. Markdown link: [label](url)
                if (rawInline[idx] == '[') {
                    val closeBracket = rawInline.indexOf(']', idx + 1)
                    if (closeBracket > idx + 1 &&
                        closeBracket + 1 < len &&
                        rawInline[closeBracket + 1] == '('
                    ) {
                        val closeParen = rawInline.indexOf(')', closeBracket + 2)
                        if (closeParen > closeBracket + 1) {
                            flushLiteral(idx)
                            val label = rawInline.substring(idx + 1, closeBracket)
                            plainAccumulator.append(label)
                            pushStyle(
                                SpanStyle(
                                    color = palette.accent,
                                    textDecoration = TextDecoration.Underline,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                            append(label)
                            pop()
                            idx = closeParen + 1
                            literalStart = idx
                            continue
                        }
                    }
                }

                idx++
            }
            flushLiteral(len)

            if (trimmedQuery.isNotEmpty()) {
                applySearchHighlights(
                    builder = this,
                    renderedText = plainAccumulator.toString(),
                    query = trimmedQuery,
                    palette = palette,
                    emphasizeFirstMatch = emphasizeFirstMatch
                )
            }
        }
    }

    private val INLINE_MARKERS = charArrayOf('`', '*', '_', '~', '[')

    private fun applySearchHighlights(
        builder: AnnotatedString.Builder,
        renderedText: String,
        query: String,
        palette: ReaderPalette,
        emphasizeFirstMatch: Boolean
    ) {
        if (query.isEmpty() || renderedText.isEmpty()) return
        var cursor = 0
        var isFirst = true
        while (cursor < renderedText.length) {
            val found = renderedText.indexOf(query, startIndex = cursor, ignoreCase = true)
            if (found < 0) break
            val end = (found + query.length).coerceAtMost(renderedText.length)
            if (end > found) {
                val bg: Color = if (emphasizeFirstMatch && isFirst) {
                    palette.searchHighlightActiveBg
                } else {
                    palette.searchHighlightBg
                }
                builder.addStyle(
                    style = SpanStyle(
                        background = bg,
                        color = palette.searchHighlightInk,
                        fontWeight = FontWeight.SemiBold
                    ),
                    start = found,
                    end = end
                )
                isFirst = false
            }
            cursor = found + query.length.coerceAtLeast(1)
        }
    }
}
