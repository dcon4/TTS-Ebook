package com.dcon4.ttsebook.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackTextChunkerTest {

    @Test
    fun `short sentence is unchanged`() {
        val text = "One two three."

        assertEquals(
            listOf(text),
            PlaybackTextChunker.splitIntoWordBlocks(text, maxWords = 3)
        )
    }

    @Test
    fun `long sentence is split at the word limit`() {
        assertEquals(
            listOf("one two three. ", "four five six. ", "seven"),
            PlaybackTextChunker.splitIntoWordBlocks(
                "one two three four five six seven",
                maxWords = 3
            )
        )
    }

    @Test
    fun `existing sentence punctuation is not duplicated`() {
        assertEquals(
            listOf("one two! ", "three four. ", "five"),
            PlaybackTextChunker.splitIntoWordBlocks(
                "one two! three four five",
                maxWords = 2
            )
        )
    }

    @Test
    fun `whitespace between words is normalized when splitting`() {
        assertEquals(
            listOf("one two. ", "three four. ", "five"),
            PlaybackTextChunker.splitIntoWordBlocks(
                "one   two\nthree\tfour  five",
                maxWords = 2
            )
        )
    }

    @Test
    fun `blank text produces no blocks`() {
        assertTrue(PlaybackTextChunker.splitIntoWordBlocks(" \n ", maxWords = 10).isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `word limit must be positive`() {
        PlaybackTextChunker.splitIntoWordBlocks("one two", maxWords = 0)
    }
}
