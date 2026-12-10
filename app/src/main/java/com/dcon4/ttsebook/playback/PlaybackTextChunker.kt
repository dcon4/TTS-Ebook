package com.dcon4.ttsebook.playback

/** Splits unusually long sentences into smaller spoken blocks without changing the book. */
object PlaybackTextChunker {

    fun splitIntoWordBlocks(text: String, maxWords: Int): List<String> {
        require(maxWords > 0) { "maxWords must be positive" }
        if (text.isBlank()) return emptyList()

        val words = text.trim().split(Regex("\\s+"))
        if (words.size <= maxWords) return listOf(text)

        val blocks = words.chunked(maxWords)
        return blocks.mapIndexed { index, blockWords ->
            val block = blockWords.joinToString(" ")
            if (index == blocks.lastIndex) block else block.withArtificialSentenceEnding()
        }
    }

    private fun String.withArtificialSentenceEnding(): String {
        val last = lastOrNull()
        return if (last == '.' || last == '!' || last == '?') "$this " else "$this. "
    }
}
