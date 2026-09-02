package com.musadabwe.formatfactory.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegRepository
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.db.FormatFactoryDb
import com.musadabwe.formatfactory.data.model.HistoryEntry
import com.musadabwe.formatfactory.data.media.MediaDuration
import com.musadabwe.formatfactory.data.export.ExportHelper
import com.musadabwe.formatfactory.data.media.ExportCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class TrimUiState(
    val inputUri: Uri? = null,
    val inputName: String? = null,
    val durationSec: Double = 0.0,
    val startSec: Double = 0.0,
    val endSec: Double = 0.0,
    val precise: Boolean = false,
    val jobState: FfJobState = FfJobState.Idle,
    val message: String? = null
)

class TrimViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FFmpegRepository.instance

    private val _uiState = MutableStateFlow(TrimUiState())
    val uiState: StateFlow<TrimUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.state.collect { job ->
                when (job) {
                    is FfJobState.Completed -> export(job.outputPath)
                    is FfJobState.Failed -> {
                        recordHistory("ERROR", output = null)
                        _uiState.update {
                            it.copy(jobState = FfJobState.Idle, message = "ERROR: ${job.message.take(120)}")
                        }
                    }

                    is FfJobState.Cancelled -> _uiState.update { it.copy(jobState = FfJobState.Idle) }
                    else -> _uiState.update { it.copy(jobState = job) }
                }
            }
        }
    }

    fun pickFile(uri: Uri) {
        val name = displayName(uri) ?: uri.lastPathSegment
        val duration = MediaDuration.ofUri(getApplication(), uri) ?: 0.0
        _uiState.update {
            it.copy(
                inputUri = uri,
                inputName = name,
                durationSec = duration,
                startSec = 0.0,
                endSec = duration,
                message = null
            )
        }
    }

    fun setStartSec(seconds: Double) {
        val state = _uiState.value
        _uiState.update {
            it.copy(startSec = seconds.coerceIn(0.0, maxOf(0.0, state.endSec)).coerceAtMost(state.durationSec))
        }
    }

    fun setEndSec(seconds: Double) {
        val state = _uiState.value
        _uiState.update {
            it.copy(endSec = seconds.coerceIn(state.startSec, state.durationSec.coerceAtLeast(state.startSec)))
        }
    }

    fun setPrecise(precise: Boolean) {
        _uiState.update { it.copy(precise = precise) }
    }

    fun trim() {
        val state = _uiState.value
        val uri = state.inputUri ?: run {
            _uiState.update { it.copy(message = "SELECT A FILE FIRST") }
            return
        }
        val clipSec = state.endSec - state.startSec
        if (clipSec <= 0) {
            _uiState.update { it.copy(message = "RANGE MUST BE POSITIVE") }
            return
        }
        if (state.jobState is FfJobState.Running) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runTrim(state, uri, clipSec) }
            if (result != null) _uiState.update { it.copy(message = result) }
        }
    }

    fun cancel() = repository.cancel()

    private fun runTrim(state: TrimUiState, uri: Uri, clipSec: Double): String? {
        val app = getApplication<Application>()
        val cacheDir = app.cacheDir
        val stamp = System.currentTimeMillis()
        val inputFile = File(cacheDir, "trim_in_$stamp.src")
        app.contentResolver.openInputStream(uri)?.use { input ->
            inputFile.outputStream().use { out -> input.copyTo(out) }
        } ?: return "CANNOT READ SELECTED FILE"

        val ext = state.inputName?.substringAfterLast(".", "mp4") ?: "mp4"
        val outputFile = File(cacheDir, "trim_out_$stamp.$ext")
        repository.execute(
            FFmpegCommandBuilder.Request(
                inputPath = inputFile.absolutePath,
                outputPath = outputFile.absolutePath,
                clipStartSec = state.startSec,
                clipDurationSec = clipSec,
                precise = state.precise
            ),
            totalDurationSec = clipSec
        )
        return null
    }

    private suspend fun export(sourcePath: String) {
        val state = _uiState.value
        val done = withContext(Dispatchers.IO) {
            val app = getApplication<Application>()
            val source = File(sourcePath)
            val base = state.inputName?.substringBeforeLast(".") ?: "clip"
            val ext = state.inputName?.substringAfterLast(".", "mp4") ?: "mp4"
            val isAudio = AudioExtensions.contains(ext.lowercase())
            ExportHelper.exportToMediaStore(
                app = app,
                source = source,
                displayName = "${base}_cut_${System.currentTimeMillis()}.$ext",
                category = if (isAudio) ExportCategory.AUDIO else ExportCategory.VIDEO
            )
        }
        recordHistory(if (done) "DONE" else "EXPORT FAILED", output = sourcePath)
        _uiState.update {
            it.copy(
                jobState = FfJobState.Idle,
                message = if (done) "DONE" else "EXPORT FAILED"
            )
        }
    }

    private suspend fun recordHistory(state: String, output: String?) {
        try {
            val current = _uiState.value
            FormatFactoryDb.historyDao().insert(
                HistoryEntry(
                    timestamp = System.currentTimeMillis(),
                    inputPath = current.inputName ?: "UNKNOWN",
                    outputPath = output?.substringAfterLast('/') ?: current.inputName ?: "",
                    status = state,
                    durationMs = 0L
                )
            )
        } catch (_: Exception) {
            // history must never break a trim
        }
    }

    private fun displayName(uri: Uri): String? {
        return try {
            getApplication<Application>().contentResolver.query(
                uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private val AudioExtensions = setOf("mp3", "aac", "m4a", "ogg", "flac", "wav", "opus", "wma")
    }
}