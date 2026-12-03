package com.musadabwe.formatfactory.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musadabwe.formatfactory.data.ffmpeg.ContainerPolicy
import com.musadabwe.formatfactory.data.ffmpeg.EncodeDefaults
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.AudioCodec
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.AudioFilterSet
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.VideoCodec
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegRepository
import com.musadabwe.formatfactory.data.export.JobMetadata
import com.musadabwe.formatfactory.data.media.DisplaySize
import com.musadabwe.formatfactory.data.media.ExportCategory
import com.musadabwe.formatfactory.data.media.MediaDuration
import com.musadabwe.formatfactory.data.media.ProbeResult
import com.musadabwe.formatfactory.data.media.ResolutionMath
import com.musadabwe.formatfactory.data.media.StreamProbe
import com.arthenica.ffmpegkit.FFmpegKit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

enum class ConvertMode { VIDEO, AUDIO }

enum class Resolution(val shortSide: Int?) {
    SOURCE(null),
    RES_1080(1080),
    RES_720(720),
    RES_480(480),
    RES_360(360);

    /** Output dimensions for [source], or null when the preset is unusable. */
    fun targetSize(source: DisplaySize?): DisplaySize? {
        val short = shortSide ?: return null
        if (source == null) return null
        return ResolutionMath.scaledSize(source, short)
    }

    fun label(source: DisplaySize?): String {
        val short = shortSide ?: return "SOURCE"
        val size = targetSize(source) ?: return "${short}P"
        return "${short}P (${size.width}X${size.height})"
    }
}

fun VideoCodec.display(encoderMap: Map<VideoCodec, String>): String {
    val base = when (this) {
        VideoCodec.H264 -> "H.264"
        VideoCodec.H265 -> "H.265"
        VideoCodec.VP9 -> "VP9"
        VideoCodec.AV1 -> "AV1"
        VideoCodec.COPY -> "COPY"
    }
    if (this == VideoCodec.COPY) return base
    val encoder = encoderMap[this]?.uppercase() ?: return base
    return "$base ($encoder)"
}

/**
 * Label for the automatic codec option, e.g. `AUTO (H.264 · LIBOPENH264)`.
 * The encoder is appended with a middot so the AUTO prefix stays readable.
 */
fun VideoCodec.autoLabel(encoderMap: Map<VideoCodec, String>): String {
    val base = display(emptyMap())
    val encoder = encoderMap[this]?.uppercase() ?: return "AUTO ($base)"
    return "AUTO ($base · $encoder)"
}

data class ConvertUiState(
    val inputUri: Uri? = null,
    val inputName: String? = null,
    val inputSizeBytes: Long? = null,
    val inputDurationSec: Double? = null,
    val outputDirUri: Uri? = null,
    val mode: ConvertMode = ConvertMode.VIDEO,
    val outputFormat: String = "MP4",
    val videoCodec: VideoCodec = VideoCodec.H264,
    val videoCodecAuto: Boolean = true,
    val resolution: Resolution = Resolution.SOURCE,
    val crf: Int = EncodeDefaults.CRF,
    val hardwareAccel: Boolean = true,
    val sampleRate: Int = 44100,
    val audioFilters: AudioFilterSet = AudioFilterSet(),
    val jobState: FfJobState = FfJobState.Idle,
    val message: String? = null,
    val probeResult: ProbeResult? = null,
    val rotationDegrees: Int = 0,
    val isPortrait: Boolean = false,
    val sourceSize: DisplaySize? = null,
    val availableVideoCodecs: List<VideoCodec> = listOf(VideoCodec.H264, VideoCodec.H265, VideoCodec.VP9, VideoCodec.AV1, VideoCodec.COPY),
    val codecEncoderMap: Map<VideoCodec, String> = emptyMap()
) {
    /**
     * Codec that will actually be requested. In AUTO mode it is derived from
     * the output container and the encoders this device has; null means the
     * container has no codec the device can encode.
     */
    val effectiveVideoCodec: VideoCodec?
        get() = if (videoCodecAuto) {
            ContainerPolicy.autoVideo(outputFormat, availableVideoCodecs)
        } else {
            videoCodec
        }

    /** COPY carries the source stream, so its geometry cannot be changed. */
    val resolutionLocked: Boolean
        get() = effectiveVideoCodec == VideoCodec.COPY
}

class ConvertViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FFmpegRepository.instance

    private val _uiState = MutableStateFlow(ConvertUiState())
    val uiState: StateFlow<ConvertUiState> = _uiState.asStateFlow()

    // The staging coroutine (cache copy + job start). While it is active a
    // second CONVERT NOW press must never launch another copy.
    private var conversionJob: Job? = null

    // Cache files owned by the conversion in flight. They are deleted when the
    // job reaches a terminal state, so a multi-GB staged input cannot stay in
    // the cache after the conversion finishes, fails or is cancelled.
    @Volatile private var activeInputFile: File? = null
    @Volatile private var activeOutputFile: File? = null

    init {
        viewModelScope.launch {
            // Export + history are owned by the application-scoped
            // JobCompletionCoordinator. The only side effect here is deleting
            // this screen's own cache files once the job is over.
            repository.state.collect { job ->
                when (job) {
                    is FfJobState.Completed -> {
                        _uiState.update {
                            it.copy(jobState = FfJobState.Idle, message = "DONE")
                        }
                        // The coordinator still needs the output for export.
                        cleanupActiveCacheFiles(keepOutput = true)
                    }

                    is FfJobState.Failed -> {
                        _uiState.update {
                            it.copy(jobState = FfJobState.Idle, message = "ERROR: ${job.message.take(120)}")
                        }
                        cleanupActiveCacheFiles(keepOutput = false)
                    }

                    is FfJobState.Cancelled -> {
                        _uiState.update { it.copy(jobState = FfJobState.Idle) }
                        cleanupActiveCacheFiles(keepOutput = false)
                    }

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
        val wasPreparing = cancelPreparing()
        val (name, size) = displayNameAndSize(uri)
        _uiState.update {
            it.copy(
                inputUri = uri,
                inputName = name ?: uri.lastPathSegment,
                inputSizeBytes = size,
                inputDurationSec = null,
                message = null,
                probeResult = null,
                rotationDegrees = 0,
                isPortrait = false,
                sourceSize = null,
                // No geometry yet: presets derived from the old source must not
                // survive a new pick, or a failed probe would send no scale.
                resolution = Resolution.SOURCE,
                videoCodecAuto = true,
                jobState = if (wasPreparing) FfJobState.Idle else it.jobState
            )
        }
        viewModelScope.launch {
            // Surface size/duration promptly; the full probe below may take a
            // while on large files and must not gate the ready indicator.
            val duration = withContext(Dispatchers.IO) { MediaDuration.ofUri(getApplication(), uri) }
            _uiState.update { if (it.inputUri == uri) it.copy(inputDurationSec = duration) else it }
            val probe = withContext(Dispatchers.IO) { probeCached(uri) }
            if (probe != null) {
                val rot = probe.video?.rotationDegrees ?: 0
                val video = probe.video
                val sourceSize = if (video?.width != null && video.height != null) {
                    ResolutionMath.displayedSize(video.width, video.height, rot)
                } else {
                    null
                }
                _uiState.update { state ->
                    if (state.inputUri != uri) return@update state
                    state.copy(
                        probeResult = probe,
                        inputDurationSec = state.inputDurationSec ?: probe.durationSec,
                        rotationDegrees = rot,
                        isPortrait = sourceSize?.isPortrait ?: false,
                        sourceSize = sourceSize,
                        videoCodec = mapSourceCodec(probe.video?.codec),
                        videoCodecAuto = true,
                        resolution = mapSourceResolution(sourceSize),
                        sampleRate = probe.audio?.sampleRate?.toInt() ?: 44100,
                        outputFormat = mapSourceFormat(probe.format, state.outputFormat)
                    )
                }
            }
        }
    }

    fun clearFile() {
        val wasPreparing = cancelPreparing()
        _uiState.update {
            it.copy(
                inputUri = null,
                inputName = null,
                inputSizeBytes = null,
                inputDurationSec = null,
                message = null,
                probeResult = null,
                jobState = if (wasPreparing) FfJobState.Idle else it.jobState,
                videoCodec = VideoCodec.H264,
                videoCodecAuto = true,
                resolution = Resolution.SOURCE,
                crf = EncodeDefaults.CRF,
                sampleRate = 44100,
                outputFormat = "MP4",
                mode = ConvertMode.VIDEO,
                hardwareAccel = true,
                audioFilters = AudioFilterSet(),
                rotationDegrees = 0,
                isPortrait = false,
                sourceSize = null
            )
        }
    }

    fun pickOutputDir(uri: Uri) {
        _uiState.update { it.copy(outputDirUri = uri) }
    }

    fun setMode(mode: ConvertMode) {
        _uiState.update { state ->
            val format = if (mode == ConvertMode.VIDEO) "MP4" else "MP3"
            applyOutputFormat(state.copy(mode = mode), format)
        }
    }

    fun setOutputFormat(format: String) {
        _uiState.update { applyOutputFormat(it, format) }
    }

    /**
     * Applies a container change to the video settings. A manually chosen codec
     * that the new container cannot carry falls back to AUTO with a message,
     * instead of producing an unplayable file.
     */
    private fun applyOutputFormat(state: ConvertUiState, format: String): ConvertUiState {
        val next = state.copy(outputFormat = format)
        // The AUDIO tab derives its codec from the format alone.
        if (state.mode != ConvertMode.VIDEO) return next
        val manualAllowed = state.videoCodecAuto ||
            state.videoCodec == VideoCodec.COPY ||
            ContainerPolicy.allowedVideo(format).contains(state.videoCodec)
        if (manualAllowed) return next.withCopyResolutionLock()
        return next.copy(
            videoCodecAuto = true,
            message = "${state.videoCodec.display(emptyMap())} NOT AVAILABLE FOR ${format.uppercase()} – AUTO"
        ).withCopyResolutionLock()
    }

    fun setVideoCodec(codec: VideoCodec) {
        _uiState.update { it.copy(videoCodec = codec, videoCodecAuto = false).withCopyResolutionLock() }
    }

    fun setAutoCodec() {
        _uiState.update { it.copy(videoCodecAuto = true).withCopyResolutionLock() }
    }

    fun setResolution(resolution: Resolution) {
        _uiState.update { state ->
            // COPY cannot rescale: the row is disabled and any request is ignored.
            if (state.resolutionLocked) return@update state.copy(resolution = Resolution.SOURCE)
            val usable = resolution == Resolution.SOURCE ||
                resolution.targetSize(state.sourceSize) != null
            state.copy(resolution = if (usable) resolution else Resolution.SOURCE)
        }
    }

    /** COPY keeps the original frame size, so the preset is forced to SOURCE. */
    private fun ConvertUiState.withCopyResolutionLock(): ConvertUiState {
        if (effectiveVideoCodec != VideoCodec.COPY || resolution == Resolution.SOURCE) return this
        android.util.Log.d("FFmpegCopy", "resolution forced to SOURCE")
        return copy(resolution = Resolution.SOURCE)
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
        // Re-entry guard: while preparing OR running, further presses must not
        // start another cache copy or job. The state is set synchronously so
        // even back-to-back presses on the main thread are blocked.
        if (!FfJobState.canStartConversion(state.jobState, conversionJob?.isActive == true)) return
        val videoCodec = if (state.mode == ConvertMode.VIDEO) resolveVideoCodec(state) else null
        if (state.mode == ConvertMode.VIDEO && videoCodec == null) {
            // Resolved before staging, so an impossible combination never copies
            // a multi-GB input into the cache just to fail.
            _uiState.update {
                it.copy(message = "NO VIDEO ENCODER FOR ${state.outputFormat.uppercase()} – PICK ANOTHER FORMAT")
            }
            return
        }
        // A manually chosen COPY must not reach FFmpeg when the container cannot
        // carry the source stream (e.g. H.264 into WEBM).
        if (videoCodec == VideoCodec.COPY) {
            val reason = ContainerPolicy.copyBlockReason(
                state.outputFormat,
                state.probeResult?.video?.codec
            )
            if (reason != null) {
                _uiState.update { it.copy(message = reason) }
                return
            }
        }
        _uiState.update {
            it.copy(jobState = FfJobState.Preparing(0L, it.inputSizeBytes), message = null)
        }
        conversionJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runConversion(state, uri, videoCodec)
            }
            if (result != null) {
                _uiState.update { it.copy(jobState = FfJobState.Idle, message = result) }
            }
        }
    }

    /**
     * Effective codec for the request. AUTO normally resolves through the
     * container policy; when this device has no encoder for any allowed codec
     * the source video is stream-copied instead, but only if the container can
     * actually carry it. Null means the conversion cannot be built.
     */
    private fun resolveVideoCodec(state: ConvertUiState): VideoCodec? {
        state.effectiveVideoCodec?.let { return it }
        if (ContainerPolicy.canCopyVideo(state.outputFormat, state.probeResult?.video?.codec)) {
            return VideoCodec.COPY
        }
        return null
    }

    fun cancel() {
        if (cancelPreparing()) {
            _uiState.update { it.copy(jobState = FfJobState.Idle, message = "CANCELLED") }
        }
        repository.cancel()
    }

    /**
     * Cancels an in-flight staging copy only; its partial file is deleted by
     * runConversion. A live FFmpeg session is owned by the repository and must
     * be stopped through [cancel] so its output/export handling still runs.
     */
    private fun cancelPreparing(): Boolean {
        val job = conversionJob ?: return false
        if (!job.isActive) return false
        if (_uiState.value.jobState !is FfJobState.Preparing) return false
        job.cancel()
        conversionJob = null
        return true
    }

    private suspend fun runConversion(state: ConvertUiState, uri: Uri, videoCodec: VideoCodec?): String? {
        val app = getApplication<Application>()
        val cacheDir = app.cacheDir
        val stamp = System.currentTimeMillis()
        val inputFile = File(cacheDir, "in_$stamp.src")
        try {
            val copied = copyInput(uri, inputFile, state.inputSizeBytes)
            if (!copied) {
                inputFile.delete()
                return "CANNOT READ SELECTED FILE"
            }
            // Cancelled between copy completion and job start: the file is not
            // yet a live job's source, so the abandoned copy must be removed.
            coroutineContext.ensureActive()
        } catch (e: CancellationException) {
            inputFile.delete()
            throw e
        } catch (e: Exception) {
            // e.g. ENOSPC mid-copy: never leave a partial in_*.src behind.
            inputFile.delete()
            val detail = e.message?.take(80) ?: e.javaClass.simpleName
            return "ERROR: COPY FAILED: $detail".uppercase()
        }

        val ext = state.outputFormat.lowercase()
        val outputFile = File(cacheDir, "out_$stamp.$ext")
        val request = when (state.mode) {
            ConvertMode.VIDEO -> {
                val codec = videoCodec ?: return "NO COMPATIBLE VIDEO ENCODER"
                val isCopy = codec == VideoCodec.COPY
                val encoderOverride = if (isCopy) null else state.codecEncoderMap[codec]
                val isHardwareEncoder = encoderOverride?.contains("mediacodec") == true ||
                    encoderOverride?.contains("v4l2m2m") == true
                val isCodecReEncodable = codec == VideoCodec.H264 ||
                    codec == VideoCodec.H265 ||
                    codec == VideoCodec.AV1 ||
                    codec == VideoCodec.VP9
                val encoderName = encoderOverride ?: codec.ffmpegName
                // CRF is only passed to encoders that honour it; the
                // libopenh264/libkvazaar/hardware fallbacks get a
                // resolution-derived bitrate instead of their own default.
                val useCrf = isCodecReEncodable && EncodeDefaults.encoderSupportsCrf(encoderName)
                val useBitrate = !useCrf && (isCodecReEncodable || isHardwareEncoder)
                val outputShortSide = state.resolution.targetSize(state.sourceSize)?.shortSide
                    ?: state.sourceSize?.shortSide
                    ?: 720
                val targetBitrate = if (useBitrate) EncodeDefaults.bitrateKbps(outputShortSide) else null
                val audioCodec = resolveVideoAudio(state)
                // COPY carries the source frames untouched, so any scale must go.
                if (isCopy && state.resolution != Resolution.SOURCE) {
                    android.util.Log.d("FFmpegCopy", "resolution forced to SOURCE")
                }
                val scaleStr = if (isCopy) {
                    null
                } else {
                    state.resolution.targetSize(state.sourceSize)
                        ?.let { "${it.width}:${it.height}" }
                }
                android.util.Log.d("FFmpegConvert", "codec=${codec.name} auto=${state.videoCodecAuto} encoderOverride=$encoderOverride isHW=$isHardwareEncoder crf=${if (useCrf) EncodeDefaults.CRF else null} bitrate=$targetBitrate twoPass=false audioCodec=${audioCodec?.name ?: "COPY"} rotation=${state.rotationDegrees} portrait=${state.isPortrait}")
                logAspect(state, scaleStr)
                FFmpegCommandBuilder.Request(
                    inputPath = inputFile.absolutePath,
                    outputPath = outputFile.absolutePath,
                    videoCodec = codec,
                    videoEncoderOverride = encoderOverride,
                    audioCodec = audioCodec,
                    scale = scaleStr,
                    crf = if (useCrf) EncodeDefaults.CRF else null,
                    bitrateKbps = targetBitrate,
                    twoPass = false,
                    hardwareAccel = state.hardwareAccel,
                    passLogDir = cacheDir.absolutePath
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
        activeInputFile = inputFile
        activeOutputFile = outputFile
        repository.execute(
            request,
            metadata = JobMetadata(
                inputName = state.inputName ?: "UNKNOWN",
                outputExtension = ext,
                category = if (state.mode == ConvertMode.AUDIO) ExportCategory.AUDIO else ExportCategory.VIDEO
            ),
            totalDurationSec = state.inputDurationSec ?: mediaDurationSec(uri),
            stage = "CONVERTING"
        )
        return null
    }

    /**
     * Chunked, cancellable cache copy with live progress. Reports at most every
     * [COPY_PROGRESS_INTERVAL_MS] so a multi-GB copy cannot flood recomposition.
     * Returns false when the provider cannot open the stream; throws
     * CancellationException on cancel and IOException on failure so the caller
     * can delete the partial file.
     */
    private suspend fun copyInput(uri: Uri, target: File, totalBytes: Long?): Boolean {
        val app = getApplication<Application>()
        val input = app.contentResolver.openInputStream(uri) ?: return false
        input.use { src ->
            target.outputStream().use { out ->
                val buffer = ByteArray(COPY_BUFFER_BYTES)
                var copied = 0L
                var lastReportAtMs = 0L
                while (true) {
                    coroutineContext.ensureActive()
                    val read = src.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    copied += read
                    val now = System.currentTimeMillis()
                    if (now - lastReportAtMs >= COPY_PROGRESS_INTERVAL_MS) {
                        lastReportAtMs = now
                        reportPreparing(copied, totalBytes)
                    }
                }
                out.flush()
                reportPreparing(copied, totalBytes)
            }
        }
        return true
    }

    private fun reportPreparing(bytesCopied: Long, totalBytes: Long?) {
        _uiState.update { it.copy(jobState = FfJobState.Preparing(bytesCopied, totalBytes)) }
    }

    /**
     * Deletes this conversion's staged input once the job is over, and its
     * output too unless a successful export still needs it. Prevents a large
     * input copy from occupying the cache indefinitely.
     */
    private fun cleanupActiveCacheFiles(keepOutput: Boolean) {
        activeInputFile?.delete()
        activeInputFile = null
        if (!keepOutput) {
            activeOutputFile?.delete()
        }
        activeOutputFile = null
    }

    /**
     * Audio codec for the video path. Null means "stream-copy the source
     * audio"; ContainerPolicy decides that from the probe, so Opus/Vorbis can
     * no longer be copied into MP4/MOV.
     */
    private fun resolveVideoAudio(state: ConvertUiState): AudioCodec? {
        val probe = state.probeResult
        return when {
            // Probe failed: source audio is unknown, so encode a safe codec.
            probe == null -> ContainerPolicy.autoAudio(state.outputFormat)
            // Probed and there is no audio stream: nothing to encode.
            probe.audio?.codec == null -> null
            else -> ContainerPolicy.audioForConversion(state.outputFormat, probe.audio.codec)
        }
    }

    /** Output-format to codec mapping for the AUDIO tab only. */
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

    /**
     * Probes through the provider's file descriptor so a multi-GB input is
     * never copied into the cache just to read its header. Falls back to a
     * cache copy only when the descriptor path cannot be probed.
     */
    private fun probeCached(uri: Uri): ProbeResult? {
        val viaDescriptor = probeViaDescriptor(uri)
        android.util.Log.d(
            "FFmpegProbe",
            if (viaDescriptor == null) "fd probe unavailable, falling back to cache copy"
            else "fd probe ok (no cache copy)"
        )
        if (viaDescriptor != null) return viaDescriptor
        return probeViaCacheCopy(uri)
    }

    private fun probeViaDescriptor(uri: Uri): ProbeResult? {
        return try {
            getApplication<Application>().contentResolver
                .openFileDescriptor(uri, "r")?.use { pfd ->
                    StreamProbe.probe("/proc/self/fd/${pfd.fd}")
                }
        } catch (_: Exception) {
            null
        }
    }

    private fun probeViaCacheCopy(uri: Uri): ProbeResult? {
        val app = getApplication<Application>()
        val cached = File(app.cacheDir, "convert_probe_${System.currentTimeMillis()}.src")
        return try {
            app.contentResolver.openInputStream(uri)?.use { input ->
                cached.outputStream().use { out -> input.copyTo(out) }
            } ?: return null
            StreamProbe.probe(cached.absolutePath)
        } catch (_: Exception) {
            null
        } finally {
            // Always remove the probe copy, including on failure/cancellation,
            // so abandoned probe files cannot accumulate in the cache.
            cached.delete()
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

    private fun mapSourceResolution(source: DisplaySize?): Resolution {
        if (source == null) return Resolution.SOURCE
        val best = ResolutionMath.bestShortSide(
            source,
            Resolution.entries.mapNotNull { it.shortSide }
        ) ?: return Resolution.SOURCE
        return Resolution.entries.firstOrNull { it.shortSide == best } ?: Resolution.SOURCE
    }

    /**
     * One line per conversion describing the source geometry and the derived
     * output size, so a stretched or upscaled output is diagnosable from logcat.
     * Emitted before the request is built.
     */
    private fun logAspect(state: ConvertUiState, scaleStr: String?) {
        val source = state.sourceSize
        val sourceLabel = if (source == null) "unknown" else "${source.width}x${source.height}"
        val aspect = if (source == null) "?" else ResolutionMath.aspectLabel(source)
        android.util.Log.d(
            "FFmpegAspect",
            "source=$sourceLabel rot=${state.rotationDegrees} portrait=${source?.isPortrait ?: false} " +
                "aspect=$aspect preset=${state.resolution.name} scale=${scaleStr ?: "none"}"
        )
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

    private fun displayNameAndSize(uri: Uri): Pair<String?, Long?> {
        return try {
            getApplication<Application>().contentResolver.query(
                uri,
                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val size = if (cursor.isNull(1)) null else cursor.getLong(1)
                    cursor.getString(0) to size
                } else {
                    null to null
                }
            } ?: (null to null)
        } catch (_: Exception) {
            null to null
        }
    }

    companion object {
        private const val COPY_BUFFER_BYTES = 256 * 1024
        private const val COPY_PROGRESS_INTERVAL_MS = 100L
    }
}