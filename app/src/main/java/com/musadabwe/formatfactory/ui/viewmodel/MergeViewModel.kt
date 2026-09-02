package com.musadabwe.formatfactory.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musadabwe.formatfactory.data.db.FormatFactoryDb
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegRepository
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.media.MediaDuration
import com.musadabwe.formatfactory.data.media.MediaStoreExport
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

enum class MergeMode { CONCAT, ADD_AUDIO }

data class MergeItem(val itemId: Long, val name: String, val uri: Uri, val durationSec: Double)

data class MergeUiState(
    val mode: MergeMode = MergeMode.CONCAT,
    val items: List<MergeItem> = emptyList(),
    val videoSlot: MergeItem? = null,
    val audioSlot: MergeItem? = null,
    val mix: Boolean = false,
    val activePath: String? = null,
    val jobState: FfJobState = FfJobState.Idle,
    val message: String? = null
)

class MergeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FFmpegRepository.instance
    private var nextId = 1L

    private data class ReencodeRetry(
        val command: String,
        val outputPath: String,
        val totalDurationSec: Double
    )

    private var pendingReencode: ReencodeRetry? = null

    private val _uiState = MutableStateFlow(MergeUiState())
    val uiState: StateFlow<MergeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.state.collect { job ->
                when (job) {
                    is FfJobState.Completed -> {
                        pendingReencode = null
                        export(job.outputPath)
                    }

                    is FfJobState.Failed -> {
                        val fallback = pendingReencode
                        val wasFast = _uiState.value.activePath == "SAME FORMAT — FAST"
                        if (wasFast && fallback != null) {
                            pendingReencode = null
                            _uiState.update {
                                it.copy(
                                    activePath = "MIXED — RE-ENCODE",
                                    message = "RETRYING WITH RE-ENCODE..."
                                )
                            }
                            repository.execute(
                                fallback.command,
                                fallback.outputPath,
                                fallback.totalDurationSec
                            )
                        } else {
                            recordHistory("ERROR", outputPath = null)
                            _uiState.update {
                                it.copy(jobState = FfJobState.Idle, message = "ERROR: ${job.message.take(120)}")
                            }
                        }
                    }

                    is FfJobState.Cancelled -> {
                        pendingReencode = null
                        _uiState.update { it.copy(jobState = FfJobState.Idle) }
                    }

                    else -> _uiState.update { it.copy(jobState = job) }
                }
            }
        }
    }

    fun setMode(mode: MergeMode) {
        _uiState.update { it.copy(mode = mode, message = null) }
    }

    fun setMix(mix: Boolean) {
        _uiState.update { it.copy(mix = mix) }
    }

    fun addFile(uri: Uri) {
        if (_uiState.value.items.any { it.uri == uri }) {
            _uiState.update { it.copy(message = "FILE ALREADY ADDED") }
            return
        }
        val item = buildItem(uri) ?: return
        _uiState.update { it.copy(items = it.items + item, message = null) }
    }

    fun removeItem(itemId: Long) {
        _uiState.update { it.copy(items = it.items.filterNot { i -> i.itemId == itemId }) }
    }

    fun moveUp(itemId: Long) = move(itemId, -1)

    fun moveDown(itemId: Long) = move(itemId, 1)

    fun setVideoSlot(uri: Uri) {
        _uiState.update { it.copy(videoSlot = buildItem(uri) ?: it.videoSlot, message = null) }
    }

    fun setAudioSlot(uri: Uri) {
        _uiState.update { it.copy(audioSlot = buildItem(uri) ?: it.audioSlot, message = null) }
    }

    fun clearVideoSlot() {
        _uiState.update { it.copy(videoSlot = null) }
    }

    fun clearAudioSlot() {
        _uiState.update { it.copy(audioSlot = null) }
    }

    fun merge() {
        val s = _uiState.value
        if (s.jobState is FfJobState.Running) return
        when (s.mode) {
            MergeMode.CONCAT -> if (s.items.size < 2) {
                _uiState.update { it.copy(message = "SELECT AT LEAST 2 FILES") }
                return
            }

            MergeMode.ADD_AUDIO -> if (s.videoSlot == null || s.audioSlot == null) {
                _uiState.update { it.copy(message = "SELECT A VIDEO AND AN AUDIO FILE") }
                return
            }
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runMerge(s) }
            if (result != null) _uiState.update { it.copy(message = result) }
        }
    }

    fun cancel() = repository.cancel()

    private fun move(itemId: Long, delta: Int) {
        _uiState.update { s ->
            val index = s.items.indexOfFirst { it.itemId == itemId }
            val target = index + delta
            if (index < 0 || target !in s.items.indices) s
            else {
                val list = s.items.toMutableList()
                val item = list.removeAt(index)
                list.add(target, item)
                s.copy(items = list)
            }
        }
    }

    private fun buildItem(uri: Uri): MergeItem? {
        val name = displayName(uri) ?: uri.lastPathSegment ?: return null
        val duration = MediaDuration.ofUri(getApplication(), uri) ?: 0.0
        return MergeItem(itemId = nextId++, name = name, uri = uri, durationSec = duration)
    }

    private fun runMerge(s: MergeUiState): String? {
        val app = getApplication<Application>()
        val cacheDir = app.cacheDir
        val stamp = System.currentTimeMillis()

        when (s.mode) {
            MergeMode.CONCAT -> {
                val cached = s.items.mapNotNull { cacheFile(app, it.uri, "merge_in_${it.itemId}_$stamp.src") }
                if (cached.size != s.items.size) return "CANNOT READ SELECTED FILE"

                val extension = s.items.first().name.substringAfterLast(".", "mp4").lowercase()
                val outputFile = File(cacheDir, "merge_out_$stamp.$extension")
                val probes = cached.map { StreamProbe.probe(it.absolutePath) }
                val sameExtension = s.items.all { it.name.substringAfterLast(".", "mp4").lowercase() == extension }
                val fast = sameExtension && StreamProbe.sameParams(probes)

                val command: String
                val activePath: String
                val probesNoneNull = probes.none { it == null }
                val hasVideo = if (probesNoneNull) probes.all { it!!.video != null } else true
                val hasAudio = if (probesNoneNull) probes.all { it!!.audio != null } else true
                if (fast) {
                    val script = File(cacheDir, "concat_$stamp.txt")
                    script.writeText(cached.joinToString("\n") { "file '${it.absolutePath}'" } + "\n")
                    command = FFmpegCommandBuilder.buildConcatDemuxer(script.absolutePath, outputFile.absolutePath)
                    activePath = "SAME FORMAT — FAST"
                    pendingReencode = ReencodeRetry(
                        command = FFmpegCommandBuilder.buildConcatFilter(
                            paths = cached.map { it.absolutePath },
                            outputPath = outputFile.absolutePath,
                            hasVideo = hasVideo,
                            hasAudio = hasAudio
                        ),
                        outputPath = outputFile.absolutePath,
                        totalDurationSec = s.items.sumOf { it.durationSec }
                    )
                } else {
                    command = FFmpegCommandBuilder.buildConcatFilter(
                        paths = cached.map { it.absolutePath },
                        outputPath = outputFile.absolutePath,
                        hasVideo = hasVideo,
                        hasAudio = hasAudio
                    )
                    activePath = "MIXED — RE-ENCODE"
                }
                val total = s.items.sumOf { it.durationSec }
                _uiState.update { it.copy(activePath = activePath) }
                repository.execute(command, outputFile.absolutePath, total)
            }

            MergeMode.ADD_AUDIO -> {
                val videoItem = s.videoSlot ?: return "SELECT A VIDEO AND AN AUDIO FILE"
                val audioItem = s.audioSlot ?: return "SELECT A VIDEO AND AN AUDIO FILE"
                val video = cacheFile(app, videoItem.uri, "av_in_$stamp.mp4") ?: return "CANNOT READ SELECTED VIDEO"
                val audio = cacheFile(app, audioItem.uri, "audio_in_$stamp.src") ?: return "CANNOT READ SELECTED AUDIO"
                val outputFile = File(cacheDir, "av_out_$stamp.mp4")
                val command = FFmpegCommandBuilder.buildAddAudio(
                    videoPath = video.absolutePath,
                    audioPath = audio.absolutePath,
                    outputPath = outputFile.absolutePath,
                    mix = s.mix
                )
                val total = maxOf(videoItem.durationSec, audioItem.durationSec)
                _uiState.update { it.copy(activePath = if (s.mix) "MIX" else "REPLACE") }
                repository.execute(command, outputFile.absolutePath, total)
            }
        }
        return null
    }

    private fun cacheFile(app: Application, uri: Uri, name: String): File? {
        return try {
            val target = File(app.cacheDir, name)
            app.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { out -> input.copyTo(out) }
            } ?: return null
            target
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun export(sourcePath: String) {
        val s = _uiState.value
        val done = withContext(Dispatchers.IO) {
            val app = getApplication<Application>()
            val source = File(sourcePath)
            val isConcat = s.mode == MergeMode.CONCAT
            val prefix = if (isConcat) {
                (s.items.firstOrNull()?.name ?: "merge").substringBeforeLast(".")
            } else {
                (s.videoSlot?.name ?: "video").substringBeforeLast(".")
            }
            val ext = sourcePath.substringAfterLast(".", "mp4")
            val suffix = if (isConcat) "concat" else "audio"
            val isAudio = if (isConcat) AudioExtensions.contains(ext.lowercase()) else false
            MediaStoreExport.exportConvertedFile(
                app = app,
                source = source,
                displayName = "${prefix}_${suffix}_${System.currentTimeMillis()}.$ext",
                isAudio = isAudio
            )
        }
        recordHistory(if (done) "DONE" else "EXPORT FAILED", outputPath = sourcePath)
        _uiState.update {
            it.copy(jobState = FfJobState.Idle, message = if (done) "DONE" else "EXPORT FAILED")
        }
    }

    private suspend fun recordHistory(status: String, outputPath: String?) {
        try {
            val s = _uiState.value
            val label = if (s.mode == MergeMode.CONCAT) {
                s.items.firstOrNull()?.name ?: "MERGE"
            } else {
                s.videoSlot?.name ?: "MERGE"
            }
            FormatFactoryDb.historyDao().insert(
                HistoryEntry(
                    timestamp = System.currentTimeMillis(),
                    inputPath = label,
                    outputPath = outputPath?.substringAfterLast('/') ?: label,
                    status = status,
                    durationMs = 0L
                )
            )
        } catch (_: Exception) {
            // history must never break a merge
        }
    }

    private fun displayName(uri: Uri): String? {
        return try {
            getApplication<Application>().contentResolver.query(
                uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private val AudioExtensions = setOf("mp3", "aac", "m4a", "ogg", "flac", "wav", "opus", "wma")
    }
}