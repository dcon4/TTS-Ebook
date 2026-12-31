package com.dcon4.ttsebook.search

import com.dcon4.ttsebook.data.EbookChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BooleanSearchEngineTest {

    private val engine = BooleanSearchEngine()

    private fun searchIn(content: String, query: String): SearchResult {
        val chapter = EbookChapter(index = 0, title = "Chapter 1", content = content)
        val results = engine.search(query, listOf(chapter))
        assertEquals(1, results.size)
        return results.first()
    }

    @Test
    fun `snippet centers the match in a long paragraph`() {
        val filler = "alpha beta gamma delta ".repeat(30)
        val result = searchIn(filler + "needle " + filler, "needle")

        assertTrue(result.snippet.contains("needle"))
        val index = result.snippet.indexOf("needle")
        assertTrue("match at $index in snippet: ${result.snippet}", index in 40..120)
        assertTrue(result.snippet.length <= 170)
    }

    @Test
    fun `match near the end of a long paragraph stays inside the snippet`() {
        val filler = "alpha beta gamma delta ".repeat(40)
        val result = searchIn(filler + "needle", "needle")

        assertTrue(result.snippet.contains("needle"))
        assertTrue(result.snippet.length <= 170)
        assertTrue(result.snippet.endsWith("needle"))
    }

    @Test
    fun `match near the start of a long paragraph stays inside the snippet`() {
        val filler = "alpha beta gamma delta ".repeat(40)
        val result = searchIn("needle " + filler, "needle")

        assertTrue(result.snippet.contains("needle"))
        assertTrue(result.snippet.length <= 170)
        assertTrue(result.snippet.startsWith("needle"))
    }

    @Test
    fun `short paragraph is returned whole`() {
        val result = searchIn("A short paragraph with needle inside.", "needle")
        assertEquals("A short paragraph with needle inside.", result.snippet)
    }

    @Test
    fun `quoted phrase match is centered`() {
        val filler = "alpha beta gamma delta ".repeat(30)
        val result = searchIn(filler + "the lost city " + filler, "\"lost city\"")

        assertTrue(result.snippet.contains("lost city"))
        val index = result.snippet.indexOf("lost city")
        assertTrue("match at $index in snippet: ${result.snippet}", index in 40..120)
    }

    @Test
    fun `multi word query centers on the densest cluster of terms`() {
        val longFiller = "alpha beta gamma delta ".repeat(30)
        val content = "cat " + longFiller + "cat and dog together " + longFiller
        val result = searchIn(content, "cat AND dog")

        assertTrue(result.snippet.contains("cat"))
        assertTrue(result.snippet.contains("dog"))
    }

    @Test
    fun `result paragraph index points to the sentence containing the match`() {
        val content = "First sentence. Second sentence.\n\nThird sentence. " +
            "The match needle sits here. Fifth sentence."
        val result = searchIn(content, "needle")

        assertEquals(3, result.paragraphIndex)
    }
}
