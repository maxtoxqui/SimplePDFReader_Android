package com.simpleopen.reader.ui.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.simpleopen.reader.domain.model.DocumentHighlight

/**
 * Safe, offline inline Markdown, saved highlight, & case-insensitive search highlighter.
 * Uses [String.indexOf] with `ignoreCase = true` directly on the rendered string so character
 * indices always remain strictly within bounds for Spanish/Unicode text.
 */
object ReaderTextHighlighter {

    fun buildHighlightedPlainText(
        text: String,
        query: String,
        palette: ReaderPalette,
        emphasizeFirstMatch: Boolean = false,
        savedHighlights: List<DocumentHighlight> = emptyList()
    ): AnnotatedString {
        val trimmedQuery = query.trim()
        if (text.isEmpty() || (trimmedQuery.isEmpty() && savedHighlights.isEmpty())) {
            return AnnotatedString(text)
        }

        return buildAnnotatedString {
            append(text)
            if (savedHighlights.isNotEmpty()) {
                applySavedHighlights(
                    builder = this,
                    renderedText = text,
                    savedHighlights = savedHighlights
                )
            }
            if (trimmedQuery.isNotEmpty()) {
                applySearchHighlights(
                    builder = this,
                    renderedText = text,
                    query = trimmedQuery,
                    palette = palette,
                    emphasizeFirstMatch = emphasizeFirstMatch
                )
            }
        }
    }

    /**
     * Parses lightweight inline Markdown (`**bold**`, `__bold__`, `*italic*`, `` `code` ``,
     * `~~strike~~`, and `[label](url)`) and overlays saved highlights and search match highlights.
     */
    fun buildMarkdownAnnotatedText(
        rawInline: String,
        query: String,
        palette: ReaderPalette,
        emphasizeFirstMatch: Boolean = false,
        savedHighlights: List<DocumentHighlight> = emptyList()
    ): AnnotatedString {
        if (rawInline.isEmpty()) return AnnotatedString("")

        val trimmedQuery = query.trim()
        val hasInlineSyntax = rawInline.indexOfAny(INLINE_MARKERS) >= 0
        if (!hasInlineSyntax) {
            return if (trimmedQuery.isEmpty() && savedHighlights.isEmpty()) {
                AnnotatedString(rawInline)
            } else {
                buildHighlightedPlainText(
                    text = rawInline,
                    query = trimmedQuery,
                    palette = palette,
                    emphasizeFirstMatch = emphasizeFirstMatch,
                    savedHighlights = savedHighlights
                )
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

            val renderedPlain = plainAccumulator.toString()
            if (savedHighlights.isNotEmpty()) {
                applySavedHighlights(
                    builder = this,
                    renderedText = renderedPlain,
                    savedHighlights = savedHighlights
                )
            }

            if (trimmedQuery.isNotEmpty()) {
                applySearchHighlights(
                    builder = this,
                    renderedText = renderedPlain,
                    query = trimmedQuery,
                    palette = palette,
                    emphasizeFirstMatch = emphasizeFirstMatch
                )
            }
        }
    }

    private val INLINE_MARKERS = charArrayOf('`', '*', '_', '~', '[')

    private fun applySavedHighlights(
        builder: AnnotatedString.Builder,
        renderedText: String,
        savedHighlights: List<DocumentHighlight>
    ) {
        val len = renderedText.length
        if (len == 0) return

        for (highlight in savedHighlights) {
            val bg = Color(highlight.color.argb).copy(alpha = 0.36f)
            val hasValidOffsets = highlight.startCharOffset >= 0 &&
                highlight.endCharOffset > highlight.startCharOffset &&
                highlight.startCharOffset < len

            val quote = highlight.quotedText.trim()
            if (quote.isNotEmpty()) {
                // Prefer exact match at offset if it matches, otherwise search within this rendered block/paragraph
                val matchedAtOffset = if (hasValidOffsets) {
                    val end = highlight.endCharOffset.coerceAtMost(len)
                    renderedText.substring(highlight.startCharOffset, end)
                        .equals(quote, ignoreCase = true)
                } else {
                    false
                }
                if (matchedAtOffset) {
                    val start = highlight.startCharOffset.coerceIn(0, len)
                    val end = highlight.endCharOffset.coerceIn(start, len)
                    if (end > start) {
                        builder.addStyle(SpanStyle(background = bg), start, end)
                    }
                } else {
                    val found = renderedText.indexOf(quote, ignoreCase = true)
                    if (found >= 0) {
                        val end = (found + quote.length).coerceAtMost(len)
                        if (end > found) {
                            builder.addStyle(SpanStyle(background = bg), found, end)
                        }
                    } else if (hasValidOffsets && renderedText.length >= highlight.endCharOffset) {
                        builder.addStyle(
                            SpanStyle(background = bg),
                            highlight.startCharOffset,
                            highlight.endCharOffset
                        )
                    }
                }
            } else if (hasValidOffsets) {
                val start = highlight.startCharOffset.coerceIn(0, len)
                val end = highlight.endCharOffset.coerceIn(start, len)
                if (end > start) {
                    builder.addStyle(SpanStyle(background = bg), start, end)
                }
            }
        }
    }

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
