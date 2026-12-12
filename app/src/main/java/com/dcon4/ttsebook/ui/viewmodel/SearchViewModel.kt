package com.dcon4.ttsebook.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dcon4.ttsebook.data.BookRepository
import com.dcon4.ttsebook.data.EbookChapter
import com.dcon4.ttsebook.search.BooleanSearchEngine
import com.dcon4.ttsebook.search.SearchResult
import com.dcon4.ttsebook.debug.DebugLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val bookRepository: BookRepository
) : ViewModel() {

    private val searchEngine = BooleanSearchEngine()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _results = MutableStateFlow<List<SearchResult>>(emptyList())
    val results: StateFlow<List<SearchResult>> = _results.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private var chapters: List<EbookChapter> = emptyList()
    private var searchJob: Job? = null

    fun loadBook(bookId: String) {
        viewModelScope.launch {
            val entity = bookRepository.getBook(bookId) ?: return@launch
            val ebook = bookRepository.loadBook(entity.filePath) ?: return@launch
            chapters = ebook.chapters
            DebugLogger.log("SearchViewModel", "Search book loaded: ${chapters.size} chapters")
        }
    }

    fun search(query: String) {
        _query.value = query
        searchJob?.cancel()
        DebugLogger.log(
            "SearchViewModel",
            "search() enqueue '$query' chapters=${chapters.size}"
        )
        if (query.isBlank() || chapters.isEmpty()) {
            _results.value = emptyList()
            _isSearching.value = false
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            _isSearching.value = true
            try {
                DebugLogger.log("SearchViewModel", "search() engine start '$query'")
                val distinct = withContext(Dispatchers.Default) {
                    val found = searchEngine.search(query, chapters)
                    found.distinctBy { it.chapterIndex to it.paragraphIndex }
                }
                DebugLogger.log(
                    "SearchViewModel",
                    "search() engine done '$query' distinct=${distinct.size}"
                )
                if (_query.value != query) return@launch
                _results.value = distinct
                val first = distinct.firstOrNull()
                DebugLogger.log(
                    "SearchViewModel",
                    "Query '$query' -> ${distinct.size} results" +
                        (first?.let { ", first=${it.chapterTitle} ch${it.chapterIndex} p${it.paragraphIndex}" } ?: "")
                )
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                DebugLogger.logException("SearchViewModel", "Search failed for '$query'", e)
            } finally {
                if (_query.value == query) _isSearching.value = false
            }
        }
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 300L
    }
}
