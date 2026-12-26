package com.dcon4.ttsebook.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.dcon4.ttsebook.search.SearchResult
import com.dcon4.ttsebook.ui.viewmodel.SearchViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    bookId: String? = null,
    onBack: () -> Unit,
    onResultSelected: (Int, Int) -> Unit,
    viewModel: SearchViewModel = hiltViewModel()
) {
    LaunchedEffect(bookId) {
        if (bookId != null) viewModel.loadBook(bookId)
    }
    val query by viewModel.query.collectAsState()
    val results by viewModel.results.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val focusManager = LocalFocusManager.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Search") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.semantics { contentDescription = "Back" }
                    ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = null)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.search(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Search query" },
                placeholder = { Text("AND, OR, NOT, \"phrases\"") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        viewModel.search(query)
                        focusManager.clearFocus()
                    }
                )
            )
            Spacer(Modifier.height(8.dp))
            if (isSearching) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (results.isEmpty() && query.isNotBlank()) {
                Text(
                    "No results found",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyLarge
                )
            } else {
                Text(
                    "${results.size} result(s) found",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(results, key = { index, result ->
                        "${result.chapterIndex}_${result.paragraphIndex}_$index"
                    }) { _, result ->
                        SearchResultItem(
                            result = result,
                            query = query,
                            onClick = { onResultSelected(result.chapterIndex, result.paragraphIndex) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultItem(
    result: SearchResult,
    query: String,
    onClick: () -> Unit
) {
    val highlightColor = MaterialTheme.colorScheme.primary
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = result.chapterTitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = highlightMatches(result.snippet, query, highlightColor),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun highlightMatches(text: String, query: String, color: Color): AnnotatedString {
    val terms = searchTerms(query)
    if (terms.isEmpty()) return AnnotatedString(text)
    val lower = text.lowercase()
    val ranges = mutableListOf<IntRange>()
    for (term in terms) {
        var from = 0
        while (from < lower.length) {
            val idx = lower.indexOf(term, from)
            if (idx < 0) break
            ranges.add(idx until idx + term.length)
            from = idx + term.length
        }
    }
    if (ranges.isEmpty()) return AnnotatedString(text)
    val merged = ranges.sortedBy { it.first }.fold(mutableListOf<IntRange>()) { acc, range ->
        val last = acc.lastOrNull()
        if (last != null && range.first <= last.last + 1) {
            acc[acc.lastIndex] = last.first..maxOf(last.last, range.last)
        } else {
            acc.add(range)
        }
        acc
    }
    return buildAnnotatedString {
        var pos = 0
        for (range in merged) {
            if (range.first > pos) append(text.substring(pos, range.first))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = color)) {
                append(text.substring(range.first, range.last + 1))
            }
            pos = range.last + 1
        }
        if (pos < text.length) append(text.substring(pos))
    }
}

private fun searchTerms(query: String): List<String> {
    val terms = mutableListOf<String>()
    val s = query.trim()
    var i = 0
    var skipNext = false
    while (i < s.length) {
        when {
            s[i] == '(' || s[i] == ')' || s[i] == ' ' || s[i] == '\t' -> i++
            s[i] == '"' -> {
                val end = s.indexOf('"', i + 1).let { if (it == -1) s.length else it }
                val phrase = s.substring(i + 1, end).lowercase()
                if (skipNext) {
                    skipNext = false
                } else if (phrase.isNotBlank()) {
                    terms.add(phrase)
                }
                i = if (end == s.length) s.length else end + 1
            }
            else -> {
                val end = s.indexOfAny(charArrayOf(' ', '\t', '(', ')'), i)
                    .let { if (it == -1) s.length else it }
                val word = s.substring(i, end).lowercase()
                when (word) {
                    "and", "or" -> {}
                    "not" -> skipNext = true
                    else -> {
                        if (skipNext) skipNext = false else if (word.isNotBlank()) terms.add(word)
                    }
                }
                i = end
            }
        }
    }
    return terms.distinct()
}
