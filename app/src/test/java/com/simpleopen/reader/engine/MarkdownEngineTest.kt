package com.simpleopen.reader.engine

import com.simpleopen.reader.engine.MarkdownEngine.MdBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownEngineTest {

    @Test
    fun parseBlocks_emptyOrBlankInput_returnsEmptyList() {
        assertTrue(MarkdownEngine.parseBlocks("").isEmpty())
        assertTrue(MarkdownEngine.parseBlocks("   \n\t\n  ").isEmpty())
    }

    @Test
    fun parseBlocks_atxHeadingsLevels1To6AndHashtagParagraph() {
        val md = """
            # Heading One
            ## Heading Two ##
            ### Heading Three
            #### Heading Four
            ##### Heading Five
            ###### Heading Six
            #hashtagWithoutSpace is a paragraph
        """.trimIndent()

        val blocks = MarkdownEngine.parseBlocks(md)
        assertEquals(7, blocks.size)
        assertEquals(MdBlock.Heading(1, "Heading One"), blocks[0])
        assertEquals(MdBlock.Heading(2, "Heading Two"), blocks[1])
        assertEquals(MdBlock.Heading(3, "Heading Three"), blocks[2])
        assertEquals(MdBlock.Heading(4, "Heading Four"), blocks[3])
        assertEquals(MdBlock.Heading(5, "Heading Five"), blocks[4])
        assertEquals(MdBlock.Heading(6, "Heading Six"), blocks[5])
        assertEquals(MdBlock.Paragraph("#hashtagWithoutSpace is a paragraph"), blocks[6])
    }

    @Test
    fun parseBlocks_fencedCodeBlocks_preservesFormattingAndLanguage() {
        val md = """
            ```kotlin
            fun greet(name: String) {
                // # Not a heading
                println("Hello, ${'$'}name")
            }

            val x = 42
            ```

            ~~~
            plain code fence
            ~~~
        """.trimIndent()

        val blocks = MarkdownEngine.parseBlocks(md)
        assertEquals(2, blocks.size)

        val first = blocks[0] as MdBlock.CodeBlock
        assertEquals("kotlin", first.language)
        assertTrue(first.code.contains("// # Not a heading"))
        assertTrue(first.code.contains("\n\nval x = 42"))

        val second = blocks[1] as MdBlock.CodeBlock
        assertNull(second.language)
        assertEquals("plain code fence", second.code)
    }

    @Test
    fun parseBlocks_unclosedFencedCodeBlock_capturesUntilEof() {
        val md = "```python\ndef add(a, b):\n    return a + b"
        val blocks = MarkdownEngine.parseBlocks(md)
        assertEquals(1, blocks.size)
        assertEquals(
            MdBlock.CodeBlock("python", "def add(a, b):\n    return a + b"),
            blocks[0]
        )
    }

    @Test
    fun parseBlocks_bulletsAndIndentationAndNumberedLists() {
        val md = """
            - Top bullet
              - Nested level 1
                * Nested level 2
            + Another top bullet
              continued on next line

            1. First step
            2. Second step
            10) Tenth step
        """.trimIndent()

        val blocks = MarkdownEngine.parseBlocks(md)
        assertEquals(7, blocks.size)
        assertEquals(MdBlock.BulletItem(0, "Top bullet"), blocks[0])
        assertEquals(MdBlock.BulletItem(1, "Nested level 1"), blocks[1])
        assertEquals(MdBlock.BulletItem(2, "Nested level 2"), blocks[2])
        assertEquals(MdBlock.BulletItem(0, "Another top bullet continued on next line"), blocks[3])
        assertEquals(MdBlock.NumberedItem(1, "First step"), blocks[4])
        assertEquals(MdBlock.NumberedItem(2, "Second step"), blocks[5])
        assertEquals(MdBlock.NumberedItem(10, "Tenth step"), blocks[6])
    }

    @Test
    fun parseBlocks_thematicBreaks_notConfusedWithBullets() {
        val md = """
            Paragraph above

            ---

            ***

            * * *

            ___

            Paragraph below
        """.trimIndent()

        val blocks = MarkdownEngine.parseBlocks(md)
        assertEquals(
            listOf(
                MdBlock.Paragraph("Paragraph above"),
                MdBlock.ThematicBreak,
                MdBlock.ThematicBreak,
                MdBlock.ThematicBreak,
                MdBlock.ThematicBreak,
                MdBlock.Paragraph("Paragraph below")
            ),
            blocks
        )
    }

    @Test
    fun parseBlocks_blockquotes_mergesConsecutiveQuoteLines() {
        val md = """
            > Simplicity is the ultimate sophistication.
            > — Leonardo da Vinci

            Normal text after quote.
        """.trimIndent()

        val blocks = MarkdownEngine.parseBlocks(md)
        assertEquals(2, blocks.size)
        assertEquals(
            MdBlock.Quote("Simplicity is the ultimate sophistication.\n— Leonardo da Vinci"),
            blocks[0]
        )
        assertEquals(MdBlock.Paragraph("Normal text after quote."), blocks[1])
    }

    @Test
    fun parseBlocks_gfmTable_parsesHeadersRowsEscapedPipesAndAlignment() {
        val md = """
            | Feature | Status | Notes |
            | :--- | :---: | ---: |
            | PDF Render | Ready | Clamped to 2560px |
            | Pipe \| Test | Done |
            
            A normal line with a | pipe character is not a table.
        """.trimIndent()

        val blocks = MarkdownEngine.parseBlocks(md)
        assertEquals(2, blocks.size)

        val table = blocks[0] as MdBlock.Table
        assertEquals(listOf("Feature", "Status", "Notes"), table.headers)
        assertEquals(2, table.rows.size)
        assertEquals(listOf("PDF Render", "Ready", "Clamped to 2560px"), table.rows[0])
        // Short row should be padded to header column count
        assertEquals(listOf("Pipe | Test", "Done", ""), table.rows[1])

        assertEquals(
            MdBlock.Paragraph("A normal line with a | pipe character is not a table."),
            blocks[1]
        )
    }

    @Test
    fun parseBlocks_multiLineParagraphsCrlfAndBom() {
        val raw = "\uFEFFFirst line of paragraph\r\nsecond line soft-wrapped\r\nthird line with hard break  \r\nfourth line."
        val blocks = MarkdownEngine.parseBlocks(raw)
        assertEquals(1, blocks.size)
        assertEquals(
            MdBlock.Paragraph(
                "First line of paragraph second line soft-wrapped third line with hard break\nfourth line."
            ),
            blocks[0]
        )
    }

    @Test
    fun search_matchesCaseInsensitivelyAndMapsPageIndexToBlockIndex() {
        val md = """
            # Editorial Reader Overview

            ---

            Simple Reader renders crisp typography on Android devices.
            Every PDF and Markdown note stays offline.

            > Offline reading without distractions or clutter.

            | Module | Engine |
            | --- | --- |
            | Viewer | Simple Reader Engine |
        """.trimIndent()

        val blocks = MarkdownEngine.parseBlocks(md)
        assertEquals(5, blocks.size)
        assertEquals(MdBlock.ThematicBreak, blocks[1])

        // Search "reader" (case-insensitive): 1 match in block 0 (Heading), 1 in block 2 (Paragraph), 1 in block 4 (Table)
        val readerMatches = MarkdownEngine.search(md, "reader")
        assertEquals(3, readerMatches.size)

        assertEquals(0, readerMatches[0].index)
        assertEquals(0, readerMatches[0].pageIndex)
        assertEquals("reader".length, readerMatches[0].matchLength)
        assertTrue(readerMatches[0].snippet.contains("Editorial Reader", ignoreCase = true))

        assertEquals(1, readerMatches[1].index)
        assertEquals(2, readerMatches[1].pageIndex)
        assertTrue(readerMatches[1].snippet.contains("Simple Reader", ignoreCase = true))

        assertEquals(2, readerMatches[2].index)
        assertEquals(4, readerMatches[2].pageIndex)
        assertTrue(readerMatches[2].snippet.contains("Simple Reader Engine"))

        // Search "OFFLINE" -> 1 match in block 2, 1 match in block 3 (Quote)
        val offlineMatches = MarkdownEngine.search(md, "OFFLINE")
        assertEquals(2, offlineMatches.size)
        assertEquals(2, offlineMatches[0].pageIndex)
        assertEquals(3, offlineMatches[1].pageIndex)
    }

    @Test
    fun search_longParagraphSnippetIsTruncatedWithEllipsesAndBlankQueryReturnsEmpty() {
        val longText = "Lorem ipsum dolor sit amet, consectetur adipiscing elit, sed do eiusmod tempor " +
            "incididunt ut labore et dolore magna aliqua. TARGET_KEYWORD appears right in the middle " +
            "of a long editorial paragraph to verify context snippet windowing and ellipsis markers."

        val matches = MarkdownEngine.search(longText, "target_keyword")
        assertEquals(1, matches.size)
        val match = matches[0]
        assertEquals(0, match.index)
        assertEquals(0, match.pageIndex)
        assertEquals("TARGET_KEYWORD".length, match.matchLength)
        assertTrue(match.snippet.startsWith("…"))
        assertTrue(match.snippet.endsWith("…"))
        assertTrue(match.snippet.contains("TARGET_KEYWORD"))

        assertTrue(MarkdownEngine.search(longText, "").isEmpty())
        assertTrue(MarkdownEngine.search(longText, "   ").isEmpty())
        assertTrue(MarkdownEngine.search(longText, "nonexistent_term").isEmpty())
    }

    @Test
    fun search_matchesAcrossInlineFormattedMarkdownSpans() {
        val md = "Welcome to **Simple** *Open* `Reader` — see [User Guide](https://example.com)!"
        val matches = MarkdownEngine.search(md, "Simple Open Reader")
        assertEquals(1, matches.size)
        assertEquals(0, matches[0].pageIndex)
        assertEquals("Welcome to ".length, matches[0].matchStartInPage)

        val linkMatches = MarkdownEngine.search(md, "User Guide")
        assertEquals(1, linkMatches.size)
        assertEquals(0, linkMatches[0].pageIndex)
    }
}
