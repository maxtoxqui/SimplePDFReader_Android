package com.simpleopen.reader.engine

import com.simpleopen.reader.domain.model.DocumentChapter

object MarkdownChapterExtractor {

    fun extractChapters(blocks: List<MarkdownEngine.MdBlock>): List<DocumentChapter> {
        if (blocks.isEmpty()) return emptyList()

        val chapters = mutableListOf<DocumentChapter>()
        blocks.forEachIndexed { blockIndex, block ->
            if (block is MarkdownEngine.MdBlock.Heading) {
                val trimmedTitle = block.text.trim()
                if (trimmedTitle.isNotEmpty()) {
                    chapters.add(
                        DocumentChapter(
                            title = trimmedTitle,
                            pageIndex = blockIndex,
                            level = (block.level - 1).coerceIn(0, 5)
                        )
                    )
                }
            }
        }
        return chapters
    }
}
