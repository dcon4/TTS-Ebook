package com.dcon4.ttsebook.search

import com.dcon4.ttsebook.data.EbookChapter

data class SearchResult(
    val chapterIndex: Int,
    val chapterTitle: String,
    val paragraphIndex: Int,
    val snippet: String,
    val relevance: Float
)

class BooleanSearchEngine {

    fun search(
        query: String,
        chapters: List<EbookChapter>,
        shouldContinue: () -> Boolean = { true }
    ): List<SearchResult> {
        if (query.isBlank() || chapters.isEmpty()) return emptyList()
        val tokens = tokenize(query)
        val results = mutableListOf<SearchResult>()
        for ((ci, chapter) in chapters.withIndex()) {
            if (!shouldContinue()) return emptyList()
            val content = chapter.content
            val paragraphs = paragraphSpans(content)
            val sentenceBounds = sentenceBounds(content)
            for ((pi, paragraphSpan) in paragraphs.withIndex()) {
                if ((pi and 0x1F) == 0 && !shouldContinue()) return emptyList()
                val paragraph = paragraphSpan.text
                val lowerPara = paragraph.lowercase()
                if (evaluate(tokens, lowerPara)) {
                    val matchOffset = findMatchOffset(lowerPara, tokens)
                    val snippet = buildSnippet(paragraph, matchOffset, SNIPPET_LENGTH)
                    val relevance = computeRelevance(query, paragraph)
                    val absPos = paragraphSpan.start + matchOffset
                    val sentenceIndex = sentenceBounds
                        .indexOfFirst { absPos >= it.first && absPos < it.second }
                        .coerceAtLeast(0)
                    results.add(
                        SearchResult(
                            chapterIndex = ci,
                            chapterTitle = chapter.title,
                            paragraphIndex = sentenceIndex,
                            snippet = snippet,
                            relevance = relevance
                        )
                    )
                }
            }
        }
        return results.sortedByDescending { it.relevance }
    }

    private data class ParagraphSpan(val text: String, val start: Int)

    private fun paragraphSpans(content: String): List<ParagraphSpan> {
        val spans = mutableListOf<ParagraphSpan>()
        val separator = Regex("\\n\\s*\\n")
        var segmentStart = 0
        fun addSegment(from: Int, to: Int) {
            if (to <= from) return
            val raw = content.substring(from, to)
            val first = raw.indexOfFirst { !it.isWhitespace() }
            if (first < 0) return
            val last = raw.indexOfLast { !it.isWhitespace() } + 1
            spans.add(ParagraphSpan(raw.substring(first, last), from + first))
        }
        for (m in separator.findAll(content)) {
            addSegment(segmentStart, m.range.first)
            segmentStart = m.range.last + 1
        }
        if (segmentStart < content.length) {
            addSegment(segmentStart, content.length)
        }
        return spans
    }

    private fun sentenceBounds(content: String): List<Pair<Int, Int>> {
        val regex = Regex("(?<=[.!?])\\s+")
        val bounds = mutableListOf<Pair<Int, Int>>()
        var start = 0
        for (m in regex.findAll(content)) {
            bounds.add(start to m.range.first + 1)
            start = m.range.last + 1
        }
        if (start < content.length) bounds.add(start to content.length)
        return bounds
    }

    private data class Token(
        val type: TokenType,
        val value: String = "",
        val children: List<Token> = emptyList()
    )

    private enum class TokenType { AND, OR, NOT, PHRASE, WORD, LPAREN, RPAREN }

    private fun tokenize(query: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        val s = query.trim()
        while (i < s.length) {
            when {
                s[i] == '(' -> { tokens.add(Token(TokenType.LPAREN)); i++ }
                s[i] == ')' -> { tokens.add(Token(TokenType.RPAREN)); i++ }
                s[i] == '"' -> {
                    val end = s.indexOf('"', i + 1)
                    if (end == -1) { tokens.add(Token(TokenType.PHRASE, s.substring(i + 1).lowercase())); i = s.length }
                    else { tokens.add(Token(TokenType.PHRASE, s.substring(i + 1, end).lowercase())); i = end + 1 }
                }
                s[i] == ' ' || s[i] == '\t' -> i++
                else -> {
                    val end = s.indexOfAny(charArrayOf(' ', '\t', '(', ')'), i).let { if (it == -1) s.length else it }
                    val word = s.substring(i, end).lowercase()
                    when (word.uppercase()) {
                        "AND" -> tokens.add(Token(TokenType.AND))
                        "OR" -> tokens.add(Token(TokenType.OR))
                        "NOT" -> tokens.add(Token(TokenType.NOT))
                        else -> tokens.add(Token(TokenType.WORD, word))
                    }
                    i = end
                }
            }
        }
        return tokens
    }

    private fun evaluate(tokens: List<Token>, text: String): Boolean {
        if (tokens.isEmpty()) return false
        val single = tokens.singleOrNull()
        if (single != null) {
            return when (single.type) {
                TokenType.WORD -> text.contains(single.value)
                TokenType.PHRASE -> text.contains(single.value)
                else -> false
            }
        }
        if (tokens.all { it.type == TokenType.WORD || it.type == TokenType.PHRASE }) {
            return tokens.any { matchToken(it, text) }
        }
        if (tokens.size == 3 && tokens[0].type == TokenType.NOT) {
            return !matchToken(tokens[1], text)
        }
        var hasAnd = tokens.any { it.type == TokenType.AND }
        var hasOr = tokens.any { it.type == TokenType.OR }
        if (hasAnd && !hasOr) {
            val terms = tokens.filter { it.type == TokenType.WORD || it.type == TokenType.PHRASE || it.type == TokenType.NOT }
            var i = 0
            while (i < terms.size) {
                if (terms[i].type == TokenType.NOT && i + 1 < terms.size) {
                    if (matchToken(terms[i + 1], text)) return false
                    i += 2
                } else {
                    if (!matchToken(terms[i], text)) return false
                    i++
                }
            }
            return true
        }
        if (!hasAnd && hasOr) {
            val terms = tokens.filter { it.type == TokenType.WORD || it.type == TokenType.PHRASE }
            return terms.any { matchToken(it, text) }
        }
        return tokens.any { matchToken(it, text) }
    }

    private fun matchToken(token: Token, text: String): Boolean {
        return when (token.type) {
            TokenType.WORD -> text.contains(token.value)
            TokenType.PHRASE -> text.contains(token.value)
            else -> false
        }
    }

    private fun findMatchOffset(lowerPara: String, tokens: List<Token>): Int {
        val terms = positiveTerms(tokens)
        if (terms.isEmpty()) return 0
        val occurrences = terms.flatMap { term ->
            generateSequence(lowerPara.indexOf(term).takeIf { it >= 0 }) { prev ->
                lowerPara.indexOf(term, prev + 1).takeIf { it >= 0 }
            }.toList()
        }
        if (occurrences.isEmpty()) return 0
        val window = SNIPPET_LENGTH / 2
        return occurrences.maxWithOrNull(
            compareBy<Int> { offset ->
                val from = (offset - window).coerceAtLeast(0)
                terms.count { term ->
                    val idx = lowerPara.indexOf(term, from)
                    idx >= 0 && idx <= offset + window
                }
            }.thenByDescending { it }
        ) ?: occurrences.first()
    }

    private fun positiveTerms(tokens: List<Token>): List<String> {
        val terms = mutableListOf<String>()
        var skipNext = false
        for (token in tokens) {
            if (skipNext) {
                skipNext = false
                continue
            }
            when (token.type) {
                TokenType.NOT -> skipNext = true
                TokenType.PHRASE -> terms.add(token.value)
                TokenType.WORD -> terms.add(token.value)
                else -> {}
            }
        }
        return terms.filter { it.isNotBlank() }.distinct()
    }

    private fun buildSnippet(text: String, matchIndex: Int, maxLen: Int): String {
        if (text.length <= maxLen) return text

        val match = matchIndex.coerceIn(0, text.length - 1)
        var start = (match - maxLen / 2).coerceAtLeast(0)
        var end = (start + maxLen).coerceAtMost(text.length)
        start = (end - maxLen).coerceAtLeast(0)

        if (start > 0) {
            val space = text.indexOf(' ', start)
            if (space in start until match) start = space + 1
        }
        if (end < text.length) {
            val space = text.lastIndexOf(' ', end - 1)
            if (space > match) end = space
        }

        val prefix = if (start > 0) "... " else ""
        val suffix = if (end < text.length) " ..." else ""
        return prefix + text.substring(start, end).trim() + suffix
    }

    private fun computeRelevance(query: String, text: String): Float {
        val lower = text.lowercase()
        val words = query.lowercase().split(Regex("\\s+")).filter { it !in setOf("and", "or", "not") }
        val matchCount = words.count { lower.contains(it) }
        return matchCount.toFloat() / words.size.toFloat().coerceAtLeast(1f)
    }

    private companion object {
        const val SNIPPET_LENGTH = 160
    }
}
