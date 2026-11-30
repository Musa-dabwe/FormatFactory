package com.musadabwe.formatfactory.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musadabwe.formatfactory.data.export.JobMetadata
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegRepository
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.media.ExportCategory
import com.musadabwe.formatfactory.data.media.MediaDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class GifWidth(val display: String, val px: Int?) {
    SOURCE("SOURCE", null),
    W320("320PX", 320),
    W480("480PX", 480),
    W720("720PX", 720)
}

enum class GifFps(val display: String, val fps: Int) {
    F10("10 FPS", 10),
    F15("15 FPS", 15),
    F24("24 FPS", 24),
    F30("30 FPS", 30)
}

enum class GifLoopMode(val display: String) {
    INFINITE("INFINITE"),
    ONCE("ONCE"),
    COUNT("COUNT")
}

data class GifUiState(
    val inputUri: Uri? = null,
    val inputName: String? = null,
    val width: GifWidth = GifWidth.SOURCE,
    val fps: GifFps = GifFps.F15,
    val loopMode: GifLoopMode = GifLoopMode.INFINITE,
    val loopCount: Int = 3,
    val jobState: FfJobState = FfJobState.Idle,
    val message: String? = null
)

class GifViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FFmpegRepository.instance

    private val _uiState = MutableStateFlow(GifUiState())
    val uiState: StateFlow<GifUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            // UI only — export/history are handled by JobCompletionCoordinator.
            repository.state.collect { job ->
                when (job) {
                    is FfJobState.Completed -> _uiState.update {
                        it.copy(jobState = FfJobState.Idle, message = "DONE")
                    }

                    is FfJobState.Failed -> _uiState.update {
                        it.copy(jobState = FfJobState.Idle, message = "ERROR: ${job.message.take(120)}")
                    }

                    is FfJobState.Cancelled -> _uiState.update { it.copy(jobState = FfJobState.Idle) }
                    else -> _uiState.update { it.copy(jobState = job) }
                }
            }
        }
    }

    fun pickFile(uri: Uri) {
        val name = displayName(uri) ?: uri.lastPathSegment
        _uiState.update {
            it.copy(
                inputUri = uri,
                inputName = name,
                message = null
            )
        }
    }

    fun setWidth(width: GifWidth) = _uiState.update { it.copy(width = width) }

    fun setFps(fps: GifFps) = _uiState.update { it.copy(fps = fps) }

    fun setLoopMode(mode: GifLoopMode) = _uiState.update { it.copy(loopMode = mode) }

    fun setLoopCount(count: Int) = _uiState.update {
        it.copy(loopCount = count.coerceIn(2, 65535))
    }

    fun convert() {
        val state = _uiState.value
        val uri = state.inputUri ?: run {
            _uiState.update { it.copy(message = "SELECT A FILE FIRST") }
            return
        }
        if (state.jobState is FfJobState.Running) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runConversion(state, uri) }
            if (result != null) _uiState.update { it.copy(message = result) }
        }
    }

    fun cancel() = repository.cancel()

    private fun runConversion(state: GifUiState, uri: Uri): String? {
        val app = getApplication<Application>()
        val cacheDir = app.cacheDir
        val stamp = System.currentTimeMillis()
        val inputFile = File(cacheDir, "gif_in_$stamp.src")
        app.contentResolver.openInputStream(uri)?.use { input ->
            inputFile.outputStream().use { out -> input.copyTo(out) }
        } ?: return "CANNOT READ SELECTED FILE"

        val outputFile = File(cacheDir, "gif_out_$stamp.gif")
        val loopCount = when (state.loopMode) {
            GifLoopMode.INFINITE -> 0
            GifLoopMode.ONCE -> 1
            GifLoopMode.COUNT -> state.loopCount
        }
        val durationSec = MediaDuration.ofUri(app, uri) ?: 0.0
        val command = FFmpegCommandBuilder.buildGif(
            inputPath = inputFile.absolutePath,
            outputPath = outputFile.absolutePath,
            width = state.width.px,
            fps = state.fps.fps,
            loopCount = loopCount
        )
        repository.execute(
            command,
            outputFile.absolutePath,
            JobMetadata(
                inputName = state.inputName ?: "UNKNOWN",
                outputExtension = "gif",
                category = ExportCategory.IMAGE
            ),
            durationSec,
            stage = "CREATING GIF"
        )
        return null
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
