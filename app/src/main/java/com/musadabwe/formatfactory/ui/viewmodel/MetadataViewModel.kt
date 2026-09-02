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
import com.musadabwe.formatfactory.data.media.ProbeResult
import com.musadabwe.formatfactory.data.media.StreamProbe
import com.musadabwe.formatfactory.data.model.HistoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class MetadataUiState(
    val inputUri: Uri? = null,
    val inputName: String? = null,
    val fileInfo: ProbeResult? = null,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val year: String = "",
    val genre: String = "",
    val comment: String = "",
    val track: String = "",
    val coverArtUri: Uri? = null,
    val coverArtName: String? = null,
    val stripAll: Boolean = false,
    val jobState: FfJobState = FfJobState.Idle,
    val message: String? = null
) {
    val isAudioFile: Boolean get() = fileInfo?.audio != null && fileInfo.video == null
}

class MetadataViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FFmpegRepository.instance
    private val _uiState = MutableStateFlow(MetadataUiState())
    val uiState: StateFlow<MetadataUiState> = _uiState.asStateFlow()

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
        _uiState.update { it.copy(inputUri = uri, inputName = name, message = null) }
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { probeCached(uri) }
            _uiState.update { it.copy(fileInfo = info) }
        }
    }

    fun pickCoverArt(uri: Uri) = _uiState.update {
        it.copy(coverArtUri = uri, coverArtName = displayName(uri) ?: uri.lastPathSegment, message = null)
    }

    fun removeCoverArt() = _uiState.update { it.copy(coverArtUri = null, coverArtName = null) }

    fun setStripAll(enabled: Boolean) = _uiState.update { it.copy(stripAll = enabled) }
    fun setTitle(v: String) = _uiState.update { it.copy(title = v) }
    fun setArtist(v: String) = _uiState.update { it.copy(artist = v) }
    fun setAlbum(v: String) = _uiState.update { it.copy(album = v) }
    fun setYear(v: String) = _uiState.update { it.copy(year = v) }
    fun setGenre(v: String) = _uiState.update { it.copy(genre = v) }
    fun setComment(v: String) = _uiState.update { it.copy(comment = v) }
    fun setTrack(v: String) = _uiState.update { it.copy(track = v) }

    fun save() {
        val state = _uiState.value
        if (state.inputUri == null) {
            _uiState.update { it.copy(message = "SELECT A FILE FIRST") }
            return
        }
        if (state.jobState is FfJobState.Running) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runSave(state) }
            if (result != null) _uiState.update { it.copy(message = result) }
        }
    }

    fun cancel() = repository.cancel()

    private fun probeCached(uri: Uri): ProbeResult? {
        return try {
            val app = getApplication<Application>()
            val cached = File(app.cacheDir, "meta_probe_${System.currentTimeMillis()}.src")
            app.contentResolver.openInputStream(uri)?.use { input ->
                cached.outputStream().use { out -> input.copyTo(out) }
            } ?: return null
            StreamProbe.probe(cached.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    private fun runSave(state: MetadataUiState): String? {
        val app = getApplication<Application>()
        val cacheDir = app.cacheDir
        val stamp = System.currentTimeMillis()
        val inputFile = File(cacheDir, "meta_in_$stamp.src")
        app.contentResolver.openInputStream(state.inputUri!!)?.use { input ->
            inputFile.outputStream().use { out -> input.copyTo(out) }
        } ?: return "CANNOT READ SELECTED FILE"

        val ext = state.inputName?.substringAfterLast(".", "mp3")?.lowercase() ?: "mp3"
        val outputFile = File(cacheDir, "meta_out_$stamp.$ext")
        val coverFile = state.coverArtUri?.let {
            val f = File(cacheDir, "meta_cover_$stamp.img")
            app.contentResolver.openInputStream(it)?.use { input ->
                f.outputStream().use { out -> input.copyTo(out) }
            } ?: return "CANNOT READ COVER ART"
            f
        }
        val command = FFmpegCommandBuilder.buildMetadataEdit(
            inputPath = inputFile.absolutePath,
            outputPath = outputFile.absolutePath,
            metadata = FFmpegCommandBuilder.MetadataSet(
                title = state.title.ifBlank { null },
                artist = state.artist.ifBlank { null },
                album = state.album.ifBlank { null },
                year = state.year.ifBlank { null },
                genre = state.genre.ifBlank { null },
                comment = state.comment.ifBlank { null },
                track = state.track.ifBlank { null },
                coverArtPath = coverFile?.absolutePath,
                stripAll = state.stripAll
            )
        )
        repository.execute(command, outputFile.absolutePath)
        return null
    }

    private suspend fun export(sourcePath: String) {
        val state = _uiState.value
        val done = withContext(Dispatchers.IO) {
            val app = getApplication<Application>()
            val base = state.inputName?.substringBeforeLast(".") ?: "formatfactory"
            val ext = sourcePath.substringAfterLast(".", "mp3")
            val display = "${base}_tagged_${System.currentTimeMillis()}.$ext"
            val category = if (ext.equals("mp3", true) || isAudioExt(ext)) ExportCategory.AUDIO else ExportCategory.VIDEO
            ExportHelper.exportToMediaStore(
                app = app, source = File(sourcePath), displayName = display, category = category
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

    private fun isAudioExt(ext: String): Boolean =
        setOf("mp3", "aac", "m4a", "ogg", "flac", "wav", "opus", "wma").contains(ext)
}
