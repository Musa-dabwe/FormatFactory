package com.musadabwe.formatfactory.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musadabwe.formatfactory.data.db.FormatFactoryDb
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegRepository
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.model.HistoryEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BatchUiState(
    val jobState: FfJobState = FfJobState.Idle,
    val progressLog: String = "",
    val currentLabel: String? = null,
    val recentHistory: List<HistoryEntry> = emptyList()
)

class BatchViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FFmpegRepository.instance

    private val _uiState = MutableStateFlow(BatchUiState())
    val uiState: StateFlow<BatchUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.state.collect { job ->
                _uiState.value = _uiState.value.copy(jobState = job)
            }
        }
        viewModelScope.launch {
            repository.log.collect { log -> _uiState.value = _uiState.value.copy(progressLog = log) }
        }
        viewModelScope.launch {
            repository.currentLabel.collect { label -> _uiState.value = _uiState.value.copy(currentLabel = label) }
        }
        viewModelScope.launch {
            FormatFactoryDb.historyDao().observeRecent().collect { history ->
                _uiState.value = _uiState.value.copy(recentHistory = history)
            }
        }
    }

    fun cancel() = repository.cancel()

    fun clearHistory() {
        viewModelScope.launch { FormatFactoryDb.historyDao().clearAll() }
    }
}