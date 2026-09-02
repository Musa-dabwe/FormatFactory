package com.musadabwe.formatfactory.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musadabwe.formatfactory.data.db.FormatFactoryDb
import com.musadabwe.formatfactory.data.export.ExportHelper
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegRepository
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.media.ExportCategory
import com.musadabwe.formatfactory.data.media.MediaDuration
import com.musadabwe.formatfactory.data.model.HistoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class SubtitleMode { SOFT, HARD, EXTRACT, REMOVE }

data class SubtitleUiState(
    val inputUri: Uri? = null,
    val inputName: String? = null,
    val mode: SubtitleMode = SubtitleMode.SOFT,
    val subtitleUri: Uri? = null,
    val subtitleName: String? = null,
    val jobState: FfJobState = FfJobState.Idle,
    val message: String? = null
)

class SubtitleViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FFmpegRepository.instance
    private val _uiState = MutableStateFlow(SubtitleUiState())
    val uiState: StateFlow<SubtitleUiState> = _uiState.asStateFlow()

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

    fun pickFile(uri: Uri) = _uiState.update {
        it.copy(inputUri = uri, inputName = displayName(uri) ?: uri.lastPathSegment, message = null)
    }

    fun pickSubtitle(uri: Uri) = _uiState.update {
        it.copy(subtitleUri = uri, subtitleName = displayName(uri) ?: uri.lastPathSegment, message = null)
    }

    fun removeSubtitle() = _uiState.update { it.copy(subtitleUri = null, subtitleName = null) }

    fun setMode(mode: SubtitleMode) = _uiState.update { it.copy(mode = mode) }

    fun apply() {
        val state = _uiState.value
        if (state.inputUri == null) {
            _uiState.update { it.copy(message = "SELECT A VIDEO FILE FIRST") }
            return
        }
        if ((state.mode == SubtitleMode.SOFT || state.mode == SubtitleMode.HARD) && state.subtitleUri == null) {
            _uiState.update { it.copy(message = "SELECT A SUBTITLE FILE") }
            return
        }
        if (state.jobState is FfJobState.Running) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runApply(state) }
            if (result != null) _uiState.update { it.copy(message = result) }
        }
    }

    fun cancel() = repository.cancel()

    private fun runApply(state: SubtitleUiState): String? {
        val app = getApplication<Application>()
        val cacheDir = app.cacheDir
        val stamp = System.currentTimeMillis()
        val inputFile = File(cacheDir, "sub_in_$stamp.src")
        app.contentResolver.openInputStream(state.inputUri!!)?.use { input ->
            inputFile.outputStream().use { out -> input.copyTo(out) }
        } ?: return "CANNOT READ SELECTED FILE"

        val isMp4 = state.inputName?.substringAfterLast(".", "")?.equals("mp4", ignoreCase = true) == true
        val subtitleFile = if (state.mode == SubtitleMode.SOFT || state.mode == SubtitleMode.HARD) {
            File(cacheDir, "sub_src_$stamp.srt")
        } else null
        if (subtitleFile != null) {
            app.contentResolver.openInputStream(state.subtitleUri!!)?.use { input ->
                subtitleFile.outputStream().use { out -> input.copyTo(out) }
            } ?: return "CANNOT READ SUBTITLE FILE"
        }

        val outputFile: File
        val command: String
        when (state.mode) {
            SubtitleMode.SOFT -> {
                outputFile = File(cacheDir, "sub_out_$stamp.mp4")
                command = FFmpegCommandBuilder.buildSubtitleEmbed(
                    videoPath = inputFile.absolutePath,
                    subtitlePath = subtitleFile!!.absolutePath,
                    outputPath = outputFile.absolutePath,
                    outputIsMp4 = true
                )
            }

            SubtitleMode.HARD -> {
                outputFile = File(cacheDir, "sub_out_$stamp.mp4")
                command = FFmpegCommandBuilder.buildSubtitleBurnIn(
                    videoPath = inputFile.absolutePath,
                    subtitlePath = subtitleFile!!.absolutePath,
                    outputPath = outputFile.absolutePath
                )
            }

            SubtitleMode.EXTRACT -> {
                outputFile = File(cacheDir, "sub_extract_$stamp.srt")
                command = FFmpegCommandBuilder.buildSubtitleExtract(
                    videoPath = inputFile.absolutePath,
                    outputPath = outputFile.absolutePath
                )
            }

            SubtitleMode.REMOVE -> {
                outputFile = File(cacheDir, "sub_out_$stamp.mp4")
                command = FFmpegCommandBuilder.buildSubtitleRemove(
                    videoPath = inputFile.absolutePath,
                    outputPath = outputFile.absolutePath
                )
            }
        }
        repository.execute(command, outputFile.absolutePath, MediaDuration.ofUri(app, state.inputUri))
        return null
    }

    private suspend fun export(sourcePath: String) {
        val state = _uiState.value
        val isSrt = sourcePath.endsWith(".srt", ignoreCase = true)
        val done = withContext(Dispatchers.IO) {
            val app = getApplication<Application>()
            val base = state.inputName?.substringBeforeLast(".") ?: "formatfactory"
            if (isSrt) {
                // MediaStore has no subtitle collection; write the SRT into the app's external files dir.
                val dir = app.getExternalFilesDir(null) ?: return@withContext false
                val target = File(dir, "${base}_extracted_${System.currentTimeMillis()}.srt")
                runCatching { File(sourcePath).copyTo(target, overwrite = true) }.isSuccess
            } else {
                val display = "${base}_subtitle_${System.currentTimeMillis()}.mp4"
                ExportHelper.exportToMediaStore(
                    app = app, source = File(sourcePath), displayName = display, category = ExportCategory.VIDEO
                )
            }
        }
        recordHistory(if (done) "DONE" else "EXPORT FAILED", output = sourcePath)
        _uiState.update {
            it.copy(
                jobState = FfJobState.Idle,
                message = if (done) (if (isSrt) "SRT SAVED TO APP FILES" else "DONE") else "EXPORT FAILED"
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
            // history must never break an operation
        }
    }

    private fun displayName(uri: Uri): String? =
        try {
            getApplication<Application>().contentResolver.query(
                uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        } catch (_: Exception) {
            null
        }
}
