package com.simpleopen.reader.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRangeParserTest {

    @Test
    fun parseSinglePage_returnsZeroBasedIndex() {
        val result = PageRangeParser.parse("7", totalPages = 10)
        assertTrue(result.isSuccess)
        assertEquals(listOf(6), result.getOrThrow())
    }

    @Test
    fun parseMixedRangesAndSingles_returnsOrderedZeroBasedIndices() {
        val result = PageRangeParser.parse("1-3, 5, 8-10", totalPages = 10)
        assertTrue(result.isSuccess)
        assertEquals(listOf(0, 1, 2, 4, 7, 8, 9), result.getOrThrow())
    }

    @Test
    fun parseReversedRange_preservesDescendingOrder() {
        val result = PageRangeParser.parse("5-3", totalPages = 10)
        assertTrue(result.isSuccess)
        assertEquals(listOf(4, 3, 2), result.getOrThrow())
    }

    @Test
    fun parseDuplicateAndOverlappingRanges_deduplicatesPreservingFirstSeenOrder() {
        val result = PageRangeParser.parse("3, 1-4, 2, 4-2", totalPages = 10)
        assertTrue(result.isSuccess)
        assertEquals(listOf(2, 0, 1, 3), result.getOrThrow())
    }

    @Test
    fun parseWithWhitespaceAndTrailingCommas_succeeds() {
        val result = PageRangeParser.parse("  1 - 3 ,  5 , , ", totalPages = 10)
        assertTrue(result.isSuccess)
        assertEquals(listOf(0, 1, 2, 4), result.getOrThrow())
    }

    @Test
    fun parseWithEnDash_succeeds() {
        val result = PageRangeParser.parse("2\u20134", totalPages = 5)
        assertTrue(result.isSuccess)
        assertEquals(listOf(1, 2, 3), result.getOrThrow())
    }

    @Test
    fun parseEmptyOrBlankInput_failsWithIllegalArgument() {
        assertTrue(PageRangeParser.parse("", 10).exceptionOrNull() is IllegalArgumentException)
        assertTrue(PageRangeParser.parse("   ", 10).exceptionOrNull() is IllegalArgumentException)
        assertTrue(PageRangeParser.parse(",,,", 10).exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun parseEmptyInnerSegment_failsWithIllegalArgument() {
        val result = PageRangeParser.parse("1, , 3", totalPages = 10)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun parseOutOfRangePages_failsWithIllegalArgument() {
        assertTrue(PageRangeParser.parse("0", 10).exceptionOrNull() is IllegalArgumentException)
        assertTrue(PageRangeParser.parse("11", 10).exceptionOrNull() is IllegalArgumentException)
        assertTrue(PageRangeParser.parse("8-11", 10).exceptionOrNull() is IllegalArgumentException)
        assertTrue(PageRangeParser.parse("1-1", 0).exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun parseMalformedTokens_failsWithIllegalArgument() {
        assertTrue(PageRangeParser.parse("abc", 10).exceptionOrNull() is IllegalArgumentException)
        assertTrue(PageRangeParser.parse("1-a", 10).exceptionOrNull() is IllegalArgumentException)
        assertTrue(PageRangeParser.parse("-3", 10).exceptionOrNull() is IllegalArgumentException)
        assertTrue(PageRangeParser.parse("3-", 10).exceptionOrNull() is IllegalArgumentException)
        assertTrue(PageRangeParser.parse("1-2-3", 10).exceptionOrNull() is IllegalArgumentException)
        assertTrue(PageRangeParser.parse("+2", 10).exceptionOrNull() is IllegalArgumentException)
    }
}
