package com.simpleopen.reader.engine

import com.simpleopen.reader.engine.MarkdownEngine.MdBlock
import com.simpleopen.reader.domain.model.DocumentChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownChapterExtractorTest {

    @Test
    fun extractChapters_emptyList_returnsEmpty() {
        assertTrue(MarkdownChapterExtractor.extractChapters(emptyList()).isEmpty())
    }

    @Test
    fun extractChapters_noHeadings_returnsEmpty() {
        val blocks = listOf(
            MdBlock.Paragraph("Intro paragraph"),
            MdBlock.BulletItem(0, "Bullet item"),
            MdBlock.NumberedItem(1, "Numbered item"),
            MdBlock.CodeBlock("kotlin", "# Not a heading"),
            MdBlock.Quote("Quoted text"),
            MdBlock.Table(listOf("Col"), listOf(listOf("Val"))),
            MdBlock.ThematicBreak
        )

        assertTrue(MarkdownChapterExtractor.extractChapters(blocks).isEmpty())
    }

    @Test
    fun extractChapters_preservesBlockIndicesAndNormalizedLevels() {
        val blocks = listOf(
            MdBlock.Heading(1, "  Title  "),
            MdBlock.Paragraph("Some body text"),
            MdBlock.Heading(2, "Section One"),
            MdBlock.CodeBlock("bash", "# comment inside code"),
            MdBlock.Heading(3, "Subsection A"),
            MdBlock.Heading(6, "Deep Heading")
        )

        val chapters = MarkdownChapterExtractor.extractChapters(blocks)

        assertEquals(
            listOf(
                DocumentChapter(title = "Title", pageIndex = 0, level = 0),
                DocumentChapter(title = "Section One", pageIndex = 2, level = 1),
                DocumentChapter(title = "Subsection A", pageIndex = 4, level = 2),
                DocumentChapter(title = "Deep Heading", pageIndex = 5, level = 5)
            ),
            chapters
        )
    }

    @Test
    fun extractChapters_clampsOutOfRangeHeadingLevels() {
        val blocks = listOf(
            MdBlock.Heading(0, "Zero Level"),
            MdBlock.Heading(-3, "Negative Level"),
            MdBlock.Heading(9, "Oversized Level")
        )

        val chapters = MarkdownChapterExtractor.extractChapters(blocks)

        assertEquals(
            listOf(
                DocumentChapter(title = "Zero Level", pageIndex = 0, level = 0),
                DocumentChapter(title = "Negative Level", pageIndex = 1, level = 0),
                DocumentChapter(title = "Oversized Level", pageIndex = 2, level = 5)
            ),
            chapters
        )
    }

    @Test
    fun extractChapters_skipsBlankHeadings() {
        val blocks = listOf(
            MdBlock.Heading(1, ""),
            MdBlock.Heading(2, "   \t  "),
            MdBlock.Heading(2, "Real Chapter")
        )

        val chapters = MarkdownChapterExtractor.extractChapters(blocks)

        assertEquals(
            listOf(DocumentChapter(title = "Real Chapter", pageIndex = 2, level = 1)),
            chapters
        )
    }

    @Test
    fun extractChapters_integratesWithMarkdownEngineParseBlocks() {
        val rawMarkdown = """
            # Book Title

            Welcome paragraph.

            ## Chapter 1 ##

            - Point A
            - Point B

            ```markdown
            # Heading Inside Code Fence
            ```

            ### Section 1.1

            Final paragraph.
        """.trimIndent()

        val blocks = MarkdownEngine.parseBlocks(rawMarkdown)
        val chapters = MarkdownChapterExtractor.extractChapters(blocks)

        assertEquals(3, chapters.size)
        assertEquals(DocumentChapter(title = "Book Title", pageIndex = 0, level = 0), chapters[0])
        assertEquals(DocumentChapter(title = "Chapter 1", pageIndex = 2, level = 1), chapters[1])
        assertEquals(DocumentChapter(title = "Section 1.1", pageIndex = 6, level = 2), chapters[2])
    }
}
