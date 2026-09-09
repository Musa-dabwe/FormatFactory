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
import com.musadabwe.formatfactory.data.media.ProbeResult
import com.musadabwe.formatfactory.data.media.StreamProbe
import com.arthenica.ffmpegkit.FFmpegKit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class ConvertMode { VIDEO, AUDIO }

enum class Resolution(val display: String, private val landscapeScale: String?) {
    SOURCE("SOURCE", null),
    RES_1080("1080P (1920X1080)", "1920:1080"),
    RES_720("720P (1280X720)", "1280:720"),
    RES_480("480P (854X480)", "854:480"),
    RES_360("360P (640X360)", "640:360");

    val scale: String? get() = landscapeScale

    fun displayForPortrait(): String {
        if (landscapeScale == null) return display
        val parts = landscapeScale.split(":")
        if (parts.size != 2) return display
        val maxDim = parts[0].toIntOrNull() ?: return display
        return "P ${maxDim}P (${parts[1]}X${parts[0]})"
    }

    fun scaleForPortrait(): String? {
        if (landscapeScale == null) return null
        val parts = landscapeScale.split(":")
        if (parts.size != 2) return landscapeScale
        return "${parts[1]}:${parts[0]}"
    }
}

val VideoCodec.display: String get() = when (this) {
    VideoCodec.H264 -> "H.264 (LIBX264)"
    VideoCodec.H265 -> "H.265 (LIBX265)"
    VideoCodec.VP9 -> "VP9"
    VideoCodec.AV1 -> "AV1 (LIBSVTAV1)"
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
    val message: String? = null,
    val probeResult: ProbeResult? = null,
    val rotationDegrees: Int = 0,
    val isPortrait: Boolean = false,
    val availableVideoCodecs: List<VideoCodec> = listOf(VideoCodec.H264, VideoCodec.H265, VideoCodec.VP9, VideoCodec.AV1, VideoCodec.COPY),
    val codecEncoderMap: Map<VideoCodec, String> = emptyMap()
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
                            it.copy(jobState = FfJobState.Idle, message = "ERROR: ${job.message}")
                        }
                    }

                    is FfJobState.Cancelled -> _uiState.update { it.copy(jobState = FfJobState.Idle) }
                    else -> _uiState.update { it.copy(jobState = job) }
                }
            }
        }
        viewModelScope.launch {
            val (codecs, encoderMap) = withContext(Dispatchers.IO) { detectAvailableVideoCodecs() }
            _uiState.update { it.copy(availableVideoCodecs = codecs, codecEncoderMap = encoderMap) }
        }
    }

    fun pickFile(uri: Uri) {
        val name = displayName(uri) ?: uri.lastPathSegment
        _uiState.update { it.copy(inputUri = uri, inputName = name, message = null, probeResult = null) }
        viewModelScope.launch {
            val probe = withContext(Dispatchers.IO) { probeCached(uri) }
            if (probe != null) {
                val rot = probe.video?.rotationDegrees ?: 0
                _uiState.update { state ->
                    state.copy(
                        probeResult = probe,
                        rotationDegrees = rot,
                        isPortrait = probe.isPortrait,
                        videoCodec = mapSourceCodec(probe.video?.codec),
                        resolution = mapSourceResolution(probe.video?.width, probe.video?.height),
                        bitrateKbps = mapSourceBitrate(probe.bitrate),
                        sampleRate = probe.audio?.sampleRate?.toInt() ?: 44100,
                        outputFormat = mapSourceFormat(probe.format, state.outputFormat)
                    )
                }
            }
        }
    }

    fun clearFile() {
        _uiState.update {
            it.copy(
                inputUri = null,
                inputName = null,
                message = null,
                probeResult = null,
                videoCodec = VideoCodec.H264,
                resolution = Resolution.SOURCE,
                crf = 23,
                bitrateKbps = 2000,
                sampleRate = 44100,
                outputFormat = "MP4",
                mode = ConvertMode.VIDEO,
                twoPass = false,
                hardwareAccel = true,
                audioFilters = AudioFilterSet(),
                rotationDegrees = 0,
                isPortrait = false
            )
        }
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
            ConvertMode.VIDEO -> {
                var videoCodec = state.videoCodec
                val isWebm = state.outputFormat.equals("WEBM", ignoreCase = true)
                if (isWebm && videoCodec != VideoCodec.VP9 && videoCodec != VideoCodec.AV1) {
                    videoCodec = VideoCodec.VP9
                }
                val encoderOverride = state.codecEncoderMap[videoCodec]
                val isHardwareEncoder = encoderOverride?.contains("mediacodec") == true ||
                    encoderOverride?.contains("v4l2m2m") == true
                val isCodecReEncodable = videoCodec == VideoCodec.H264 ||
                    videoCodec == VideoCodec.H265 ||
                    videoCodec == VideoCodec.AV1 ||
                    videoCodec == VideoCodec.VP9
                val useCrf = isCodecReEncodable && !isHardwareEncoder
                val useBitrate = state.bitrateKbps > 0 && (!useCrf || isHardwareEncoder)
                val audioCodec = audioCodecFor(state.outputFormat)
                android.util.Log.d("FFmpegConvert", "codec=${videoCodec.name} encoderOverride=$encoderOverride isHW=$isHardwareEncoder crf=${if (useCrf) state.crf else null} bitrate=${if (useBitrate) state.bitrateKbps else null} twoPass=${state.twoPass} audioCodec=${audioCodec?.name} rotation=${state.rotationDegrees} portrait=${state.isPortrait}")
                val scaleStr = if (state.isPortrait) state.resolution.scaleForPortrait() else state.resolution.scale
                FFmpegCommandBuilder.Request(
                    inputPath = inputFile.absolutePath,
                    outputPath = outputFile.absolutePath,
                    videoCodec = videoCodec,
                    videoEncoderOverride = encoderOverride,
                    audioCodec = audioCodec,
                    scale = scaleStr,
                    crf = if (useCrf) state.crf else null,
                    bitrateKbps = if (useBitrate) state.bitrateKbps else null,
                    twoPass = state.twoPass,
                    hardwareAccel = state.hardwareAccel,
                    passLogDir = cacheDir.absolutePath,
                    rotationDegrees = state.rotationDegrees
                )
            }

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

    private fun audioCodecFor(format: String): AudioCodec? = when (format.uppercase()) {
        "MP3" -> AudioCodec.MP3
        "AAC", "M4A" -> AudioCodec.AAC
        "OGG" -> AudioCodec.VORBIS
        "FLAC" -> AudioCodec.FLAC
        "WAV" -> AudioCodec.WAV
        "OPUS" -> AudioCodec.OPUS
        "WEBM" -> AudioCodec.VORBIS
        else -> null
    }

    private fun mediaDurationSec(uri: Uri): Double? = MediaDuration.ofUri(getApplication(), uri)

    private fun detectAvailableVideoCodecs(): Pair<List<VideoCodec>, Map<VideoCodec, String>> {
        return try {
            val session = FFmpegKit.execute("-encoders")
            val output = session.output ?: return defaultVideoCodecsWithMap()
            android.util.Log.d("FFmpegCodec", "Raw output length: ${output.length}")
            val availableEncoderNames = mutableSetOf<String>()
            for (line in output.lines()) {
                val trimmed = line.trim()
                if (!trimmed.startsWith("V")) continue
                val parts = trimmed.split("\\s+".toRegex())
                if (parts.size >= 2) {
                    availableEncoderNames.add(parts[1].lowercase())
                }
            }
            android.util.Log.d("FFmpegCodec", "Available encoders: $availableEncoderNames")
            val detected = mutableListOf(VideoCodec.COPY)
            val encoderMap = mutableMapOf<VideoCodec, String>()
            for (codec in VideoCodec.entries) {
                if (codec == VideoCodec.COPY) continue
                val allNames = listOf(codec.ffmpegName) + codec.altNames
                val softwareMatch = allNames.firstOrNull {
                    !it.contains("mediacodec") && !it.contains("v4l2m2m") &&
                        availableEncoderNames.contains(it.lowercase())
                }
                val hwMatch = allNames.firstOrNull {
                    (it.contains("mediacodec") || it.contains("v4l2m2m")) &&
                        availableEncoderNames.contains(it.lowercase())
                }
                val match = softwareMatch ?: hwMatch
                if (match != null) {
                    detected.add(codec)
                    encoderMap[codec] = match
                    android.util.Log.d("FFmpegCodec", "${codec.name} -> $match (software=${softwareMatch != null})")
                }
            }
            android.util.Log.d("FFmpegCodec", "Detected: ${detected.map { it.name }}, map: ${encoderMap.map { "${it.key.name}->${it.value}" }}")
            if (detected.size <= 1) defaultVideoCodecsWithMap() else detected to encoderMap
        } catch (e: Exception) {
            android.util.Log.e("FFmpegCodec", "Detection failed", e)
            defaultVideoCodecsWithMap()
        }
    }

    private fun defaultVideoCodecsWithMap(): Pair<List<VideoCodec>, Map<VideoCodec, String>> =
        listOf(VideoCodec.H264, VideoCodec.VP9, VideoCodec.AV1, VideoCodec.COPY) to emptyMap()

    private fun probeCached(uri: Uri): ProbeResult? {
        return try {
            val app = getApplication<Application>()
            val cached = File(app.cacheDir, "convert_probe_${System.currentTimeMillis()}.src")
            app.contentResolver.openInputStream(uri)?.use { input ->
                cached.outputStream().use { out -> input.copyTo(out) }
            } ?: return null
            val result = StreamProbe.probe(cached.absolutePath)
            cached.delete()
            result
        } catch (_: Exception) {
            null
        }
    }

    private fun mapSourceCodec(codecName: String?): VideoCodec {
        val available = _uiState.value.availableVideoCodecs
        val preferred = when {
            codecName == null -> VideoCodec.H264
            codecName.contains("h264", ignoreCase = true) -> VideoCodec.H264
            codecName.contains("h265", ignoreCase = true) || codecName.contains("hevc", ignoreCase = true) -> VideoCodec.H265
            codecName.contains("vp9", ignoreCase = true) -> VideoCodec.VP9
            codecName.contains("av1", ignoreCase = true) -> VideoCodec.AV1
            else -> VideoCodec.H264
        }
        if (available.contains(preferred)) return preferred
        return available.firstOrNull { it != VideoCodec.COPY } ?: VideoCodec.COPY
    }

    private fun mapSourceResolution(width: Long?, height: Long?): Resolution {
        if (width == null || height == null) return Resolution.SOURCE
        val h = maxOf(width, height)
        return when {
            h >= 1080 -> Resolution.RES_1080
            h >= 720 -> Resolution.RES_720
            h >= 480 -> Resolution.RES_480
            h >= 360 -> Resolution.RES_360
            else -> Resolution.SOURCE
        }
    }

    private fun mapSourceBitrate(bitrateStr: String?): Int {
        if (bitrateStr == null) return 2000
        return try {
            val bps = bitrateStr.toLong()
            (bps / 1000).toInt().coerceIn(100, 20_000)
        } catch (_: Exception) {
            2000
        }
    }

    private fun mapSourceFormat(format: String?, currentFormat: String): String {
        if (format == null) return currentFormat
        return when {
            format.contains("mp4", ignoreCase = true) -> "MP4"
            format.contains("matroska", ignoreCase = true) || format.contains("mkv", ignoreCase = true) -> "MKV"
            format.contains("avi", ignoreCase = true) -> "AVI"
            format.contains("mov", ignoreCase = true) -> "MOV"
            format.contains("webm", ignoreCase = true) -> "WEBM"
            format.contains("mpeg", ignoreCase = true) || format.contains("mp3", ignoreCase = true) -> "MP3"
            format.contains("ogg", ignoreCase = true) -> "OGG"
            format.contains("flac", ignoreCase = true) -> "FLAC"
            format.contains("wav", ignoreCase = true) -> "WAV"
            else -> currentFormat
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