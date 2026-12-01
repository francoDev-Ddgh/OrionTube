package com.oriontube.app.ui.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.search.SearchDatabase
import com.oriontube.app.data.search.SearchHistoryEntity
import com.oriontube.app.data.settings.AppPreferences
import com.oriontube.app.data.stream.NewPipeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page

data class SearchUiState(
    val query: String = "",
    val items: List<VideoItem> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val nextPage: Page? = null,
    val hasSearched: Boolean = false,
)

class SearchViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = SearchDatabase.get(app).searchHistoryDao()
    private val preferences = AppPreferences(app)
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()
    private var searchJob: Job? = null

    val history: StateFlow<List<SearchHistoryEntity>> = dao.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun search(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        if (!preferences.incognito) {
            viewModelScope.launch {
                dao.upsert(SearchHistoryEntity(query = q, timestamp = System.currentTimeMillis()))
            }
        }
        searchJob?.cancel()
        _state.value = SearchUiState(query = q, loading = true, hasSearched = true)
        searchJob = viewModelScope.launch {
            try {
                val page = NewPipeSource.searchPage(q)
                _state.value = SearchUiState(
                    query = q,
                    items = page.items,
                    nextPage = page.nextPage,
                    hasSearched = true,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = "No se pudo buscar: ${e.localizedMessage ?: "error de red"}") }
            }
        }
    }

    fun loadMore() {
        val current = _state.value
        val next = current.nextPage ?: return
        if (current.loading || current.loadingMore) return
        _state.update { it.copy(loadingMore = true, error = null) }
        viewModelScope.launch {
            try {
                val page = NewPipeSource.searchPage(current.query, next)
                _state.update {
                    it.copy(
                        items = (it.items + page.items).distinctBy { video -> video.id },
                        nextPage = page.nextPage,
                        loadingMore = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadingMore = false, error = "No se pudieron cargar más resultados.") }
            }
        }
    }

    fun resetResults() {
        searchJob?.cancel()
        _state.value = SearchUiState()
    }

    fun save(query: String) {
        if (preferences.incognito) return
        val q = query.trim()
        if (q.isEmpty()) return
        viewModelScope.launch {
            dao.upsert(SearchHistoryEntity(query = q, timestamp = System.currentTimeMillis()))
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch { dao.delete(id) }
    }

    fun clear() {
        viewModelScope.launch { dao.clear() }
    }
}
