package com.musadabwe.formatfactory.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.AudioCodec
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.AudioFilterSet
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.VideoCodec
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegRepository
import com.musadabwe.formatfactory.data.db.FormatFactoryDb
import com.musadabwe.formatfactory.data.model.HistoryEntry
import com.musadabwe.formatfactory.data.export.ExportHelper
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

enum class ConvertMode { VIDEO, AUDIO }

enum class Resolution(val display: String, val scale: String?) {
    SOURCE("SOURCE", null),
    RES_1080("1080P (1920X1080)", "1920:1080"),
    RES_720("720P (1280X720)", "1280:720"),
    RES_480("480P (854X480)", "854:480"),
    RES_360("360P (640X360)", "640:360")
}

val VideoCodec.display: String get() = when (this) {
    VideoCodec.H264 -> "H.264 (LIBX264)"
    VideoCodec.H265 -> "H.265 (LIBX265)"
    VideoCodec.VP9 -> "VP9"
    VideoCodec.COPY -> "COPY"
}

data class ConvertUiState(
    val inputUri: Uri? = null,
    val inputName: String? = null,
    val outputDirUri: Uri? = null,
    val mode: ConvertMode = ConvertMode.VIDEO,
    val outputFormat: String = "MP4",
    val videoCodec: VideoCodec = VideoCodec.H264,
    val resolution: Resolution = Resolution.SOURCE,
    val crf: Int = 23,
    val bitrateKbps: Int = 2000,
    val twoPass: Boolean = false,
    val hardwareAccel: Boolean = true,
    val sampleRate: Int = 44100,
    val audioFilters: AudioFilterSet = AudioFilterSet(),
    val jobState: FfJobState = FfJobState.Idle,
    val message: String? = null
)

class ConvertViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FFmpegRepository.instance

    private val _uiState = MutableStateFlow(ConvertUiState())
    val uiState: StateFlow<ConvertUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.state.collect { job ->
                when (job) {
                    is FfJobState.Completed -> export(job.outputPath).let { ok ->
                        recordHistory(state = if (ok) "DONE" else "EXPORT FAILED", output = job.outputPath)
                        _uiState.update { it.copy(jobState = FfJobState.Idle, message = if (ok) "DONE" else null) }
                    }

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
    }

    fun pickOutputDir(uri: Uri) {
        _uiState.update { it.copy(outputDirUri = uri) }
    }

    fun setMode(mode: ConvertMode) {
        _uiState.update { it.copy(mode = mode, outputFormat = if (mode == ConvertMode.VIDEO) "MP4" else "MP3") }
    }

    fun setOutputFormat(format: String) {
        _uiState.update { it.copy(outputFormat = format) }
    }

    fun setVideoCodec(codec: VideoCodec) {
        _uiState.update { it.copy(videoCodec = codec) }
    }

    fun setResolution(resolution: Resolution) {
        _uiState.update { it.copy(resolution = resolution) }
    }

    fun setCrf(crf: Int) {
        _uiState.update { it.copy(crf = crf.coerceIn(0, 51)) }
    }

    fun setBitrate(bitrateKbps: Int) {
        _uiState.update { it.copy(bitrateKbps = bitrateKbps.coerceIn(0, 20_000)) }
    }

    fun setTwoPass(enabled: Boolean) {
        _uiState.update { it.copy(twoPass = enabled) }
    }

    fun setHardwareAccel(enabled: Boolean) {
        _uiState.update { it.copy(hardwareAccel = enabled) }
    }

    fun setSampleRate(sampleRate: Int) {
        _uiState.update { it.copy(sampleRate = sampleRate) }
    }

    fun setFilterVolume(volumeDb: Float) {
        _uiState.update { s -> s.copy(audioFilters = s.audioFilters.copy(volumeDb = volumeDb.coerceIn(-20f, 20f))) }
    }

    fun setFilterNormalize(enabled: Boolean) {
        _uiState.update { s -> s.copy(audioFilters = s.audioFilters.copy(normalize = enabled)) }
    }

    fun setFilterNoiseReduce(enabled: Boolean) {
        _uiState.update { s -> s.copy(audioFilters = s.audioFilters.copy(noiseReduce = enabled)) }
    }

    fun setFilterTempo(tempo: Float) {
        _uiState.update { s -> s.copy(audioFilters = s.audioFilters.copy(tempo = tempo.coerceIn(0.5f, 2f))) }
    }

    fun setFilterPitch(semitones: Int) {
        _uiState.update { s -> s.copy(audioFilters = s.audioFilters.copy(pitchSemitones = semitones.coerceIn(-12, 12))) }
    }

    fun setFilterEqBand(index: Int, gainDb: Float) {
        _uiState.update { s ->
            val bands = s.audioFilters.eqGainsDb.toMutableList()
            if (index in bands.indices) bands[index] = gainDb.coerceIn(-12f, 12f)
            s.copy(audioFilters = s.audioFilters.copy(eqGainsDb = bands))
        }
    }

    fun convert() {
        val state = _uiState.value
        val uri = state.inputUri ?: run {
            _uiState.update { it.copy(message = "SELECT A FILE FIRST") }
            return
        }
        if (state.jobState is FfJobState.Running) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runConversion(state, uri)
            }
            if (result != null) {
                _uiState.update { it.copy(message = result) }
            }
        }
    }

    fun cancel() = repository.cancel()

    private fun runConversion(state: ConvertUiState, uri: Uri): String? {
        val app = getApplication<Application>()
        val cacheDir = app.cacheDir
        val stamp = System.currentTimeMillis()
        val inputFile = File(cacheDir, "in_$stamp.src")
        app.contentResolver.openInputStream(uri)?.use { input ->
            inputFile.outputStream().use { out -> input.copyTo(out) }
        } ?: return "CANNOT READ SELECTED FILE"

        val ext = state.outputFormat.lowercase()
        val outputFile = File(cacheDir, "out_$stamp.$ext")
        val request = when (state.mode) {
            ConvertMode.VIDEO -> FFmpegCommandBuilder.Request(
                inputPath = inputFile.absolutePath,
                outputPath = outputFile.absolutePath,
                videoCodec = state.videoCodec,
                scale = state.resolution.scale,
                crf = if (state.videoCodec == VideoCodec.H264 || state.videoCodec == VideoCodec.H265) state.crf else null
            )

            ConvertMode.AUDIO -> FFmpegCommandBuilder.Request(
                inputPath = inputFile.absolutePath,
                outputPath = outputFile.absolutePath,
                audioCodec = audioCodecFor(state.outputFormat),
                audioFilterSet = state.audioFilters,
                audioSampleRate = state.sampleRate
            )
        }
        repository.execute(request, totalDurationSec = mediaDurationSec(uri))
        return null
    }

    private fun audioCodecFor(format: String): AudioCodec = when (format.uppercase()) {
        "MP3" -> AudioCodec.MP3
        "AAC", "M4A" -> AudioCodec.AAC
        "OGG" -> AudioCodec.VORBIS
        "FLAC" -> AudioCodec.FLAC
        "WAV" -> AudioCodec.WAV
        "OPUS" -> AudioCodec.OPUS
        else -> AudioCodec.COPY
    }

    private fun mediaDurationSec(uri: Uri): Double? = MediaDuration.ofUri(getApplication(), uri)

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

    private suspend fun export(sourcePath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val app = getApplication<Application>()
            val state = _uiState.value
            val source = File(sourcePath)
            val display = state.inputName?.substringBeforeLast(".") ?: "formatfactory"
            val name = "${display}_${System.currentTimeMillis()}.${state.outputFormat.lowercase()}"
            val category = when (state.mode) {
                ConvertMode.AUDIO -> ExportCategory.AUDIO
                ConvertMode.VIDEO -> ExportCategory.VIDEO
            }
            ExportHelper.exportToMediaStore(
                app = app,
                source = source,
                displayName = name,
                category = category
            )
        } catch (_: Exception) {
            false
        }
    }
}