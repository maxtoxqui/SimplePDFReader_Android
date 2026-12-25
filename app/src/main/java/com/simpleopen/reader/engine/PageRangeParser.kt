package com.simpleopen.reader.engine

/**
 * Parses 1-based user page range expressions (e.g. "1-10, 15, 20-25", "5-3", "7")
 * into deduplicated, order-preserving 0-based page indices.
 */
object PageRangeParser {

    fun parse(input: String, totalPages: Int): Result<List<Int>> {
        if (totalPages <= 0) {
            return Result.failure(
                IllegalArgumentException("Document has no pages (totalPages=$totalPages).")
            )
        }

        val normalized = input
            .replace('\u2013', '-') // en-dash
            .replace('\u2014', '-') // em-dash
            .trim()
            .trimEnd { it == ',' || it.isWhitespace() }

        if (normalized.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Page range cannot be empty.")
            )
        }

        val tokens = normalized.split(',')
        val indices = LinkedHashSet<Int>()

        for (rawToken in tokens) {
            val token = rawToken.trim()
            if (token.isEmpty()) {
                return Result.failure(
                    IllegalArgumentException("Empty segment in page range: \"$input\".")
                )
            }

            if (token.contains('-')) {
                val parts = token.split('-')
                if (parts.size != 2) {
                    return Result.failure(
                        IllegalArgumentException("Invalid range token: \"$token\".")
                    )
                }
                val startPage = parsePositivePageNumber(parts[0].trim(), token)
                    ?: return Result.failure(
                        IllegalArgumentException("Invalid start page in range: \"$token\".")
                    )
                val endPage = parsePositivePageNumber(parts[1].trim(), token)
                    ?: return Result.failure(
                        IllegalArgumentException("Invalid end page in range: \"$token\".")
                    )

                if (startPage !in 1..totalPages || endPage !in 1..totalPages) {
                    return Result.failure(
                        IllegalArgumentException(
                            "Range \"$token\" is out of bounds for $totalPages pages."
                        )
                    )
                }

                if (startPage <= endPage) {
                    for (page in startPage..endPage) {
                        indices.add(page - 1)
                    }
                } else {
                    for (page in startPage downTo endPage) {
                        indices.add(page - 1)
                    }
                }
            } else {
                val page = parsePositivePageNumber(token, token)
                    ?: return Result.failure(
                        IllegalArgumentException("Invalid page number: \"$token\".")
                    )

                if (page !in 1..totalPages) {
                    return Result.failure(
                        IllegalArgumentException(
                            "Page $page is out of bounds for $totalPages pages."
                        )
                    )
                }
                indices.add(page - 1)
            }
        }

        if (indices.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("No valid pages found in \"$input\".")
            )
        }

        return Result.success(indices.toList())
    }

    private fun parsePositivePageNumber(raw: String, originalToken: String): Int? {
        if (raw.isEmpty() || !raw.all { it in '0'..'9' }) {
            return null
        }
        val parsed = raw.toIntOrNull() ?: return null
        return parsed.takeIf { it > 0 && originalToken.isNotEmpty() }
    }
}
