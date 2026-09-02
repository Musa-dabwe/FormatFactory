package com.musadabwe.formatfactory.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musadabwe.formatfactory.data.db.FormatFactoryDb
import com.musadabwe.formatfactory.data.export.ExportHelper
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.WatermarkColor
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.WatermarkPosition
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

enum class WatermarkMode { IMAGE, TEXT, TIMESTAMP }

data class WatermarkUiState(
    val inputUri: Uri? = null,
    val inputName: String? = null,
    val mode: WatermarkMode = WatermarkMode.IMAGE,
    val imageUri: Uri? = null,
    val imageName: String? = null,
    val text: String = "",
    val fontSize: Int = 24,
    val textColor: WatermarkColor = WatermarkColor.WHITE,
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
    val opacity: Float = 0.7f,
    val timeFormat: String = "hms",
    val timestampFontSize: Int = 20,
    val jobState: FfJobState = FfJobState.Idle,
    val message: String? = null
)

class WatermarkViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FFmpegRepository.instance
    private val _uiState = MutableStateFlow(WatermarkUiState())
    val uiState: StateFlow<WatermarkUiState> = _uiState.asStateFlow()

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

    fun pickImage(uri: Uri) = _uiState.update {
        it.copy(imageUri = uri, imageName = displayName(uri) ?: uri.lastPathSegment, message = null)
    }

    fun setMode(mode: WatermarkMode) = _uiState.update { it.copy(mode = mode) }
    fun setText(text: String) = _uiState.update { it.copy(text = text) }
    fun setFontSize(size: Int) = _uiState.update { it.copy(fontSize = size.coerceIn(12, 72)) }
    fun setTimestampFontSize(size: Int) = _uiState.update { it.copy(timestampFontSize = size.coerceIn(12, 72)) }
    fun setTextColor(color: WatermarkColor) = _uiState.update { it.copy(textColor = color) }
    fun setPosition(position: WatermarkPosition) = _uiState.update { it.copy(position = position) }
    fun setOpacity(opacity: Float) = _uiState.update { it.copy(opacity = opacity.coerceIn(0f, 1f)) }
    fun setTimeFormat(fmt: String) = _uiState.update { it.copy(timeFormat = fmt) }

    fun apply() {
        val state = _uiState.value
        if (state.inputUri == null) {
            _uiState.update { it.copy(message = "SELECT A VIDEO FILE FIRST") }
            return
        }
        when (state.mode) {
            WatermarkMode.IMAGE -> if (state.imageUri == null) {
                _uiState.update { it.copy(message = "SELECT AN IMAGE TO OVERLAY") }
                return
            }

            WatermarkMode.TEXT -> if (state.text.isBlank()) {
                _uiState.update { it.copy(message = "ENTER WATERMARK TEXT") }
                return
            }

            WatermarkMode.TIMESTAMP -> Unit
        }
        if (state.jobState is FfJobState.Running) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runApply(state) }
            if (result != null) _uiState.update { it.copy(message = result) }
        }
    }

    fun cancel() = repository.cancel()

    private fun runApply(state: WatermarkUiState): String? {
        val app = getApplication<Application>()
        val cacheDir = app.cacheDir
        val stamp = System.currentTimeMillis()
        val inputFile = File(cacheDir, "wm_in_$stamp.src")
        app.contentResolver.openInputStream(state.inputUri!!)?.use { input ->
            inputFile.outputStream().use { out -> input.copyTo(out) }
        } ?: return "CANNOT READ SELECTED FILE"

        val outputFile = File(cacheDir, "wm_out_$stamp.mp4")
        val command: String = when (state.mode) {
            WatermarkMode.IMAGE -> {
                val imageFile = File(cacheDir, "wm_img_$stamp.src")
                app.contentResolver.openInputStream(state.imageUri!!)?.use { input ->
                    imageFile.outputStream().use { out -> input.copyTo(out) }
                } ?: return "CANNOT READ SELECTED IMAGE"
                FFmpegCommandBuilder.buildWatermarkImage(
                    videoPath = inputFile.absolutePath,
                    imagePath = imageFile.absolutePath,
                    outputPath = outputFile.absolutePath,
                    position = state.position
                )
            }

            WatermarkMode.TEXT -> FFmpegCommandBuilder.buildWatermarkText(
                videoPath = inputFile.absolutePath,
                outputPath = outputFile.absolutePath,
                text = state.text,
                fontSize = state.fontSize,
                color = state.textColor,
                position = state.position,
                opacity = state.opacity
            )

            WatermarkMode.TIMESTAMP -> FFmpegCommandBuilder.buildWatermarkTimestamp(
                videoPath = inputFile.absolutePath,
                outputPath = outputFile.absolutePath,
                timeFormat = state.timeFormat,
                fontSize = state.timestampFontSize,
                position = state.position,
                opacity = state.opacity
            )
        }
        repository.execute(command, outputFile.absolutePath, MediaDuration.ofUri(app, state.inputUri))
        return null
    }

    private suspend fun export(sourcePath: String) {
        val state = _uiState.value
        val done = withContext(Dispatchers.IO) {
            val app = getApplication<Application>()
            val base = state.inputName?.substringBeforeLast(".") ?: "formatfactory"
            val display = "${base}_watermark_${System.currentTimeMillis()}.mp4"
            ExportHelper.exportToMediaStore(
                app = app, source = File(sourcePath), displayName = display, category = ExportCategory.VIDEO
            )
        }
        recordHistory(if (done) "DONE" else "EXPORT FAILED", output = sourcePath)
        _uiState.update {
            it.copy(jobState = FfJobState.Idle, message = if (done) "DONE" else "EXPORT FAILED")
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
            // history must never break a conversion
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
