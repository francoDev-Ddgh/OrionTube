package com.oriontube.app.ui.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.oriontube.app.data.search.SearchDatabase
import com.oriontube.app.data.search.SearchHistoryEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SearchViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = SearchDatabase.get(app).searchHistoryDao()

    val history: StateFlow<List<SearchHistoryEntity>> = dao.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(query: String) {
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
