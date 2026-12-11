package com.musadabwe.formatfactory.data.ffmpeg

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.Log
import com.arthenica.ffmpegkit.Session
import com.arthenica.ffmpegkit.Statistics
import com.musadabwe.formatfactory.data.export.JobMetadata
import com.musadabwe.formatfactory.data.export.JobResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

sealed interface FfJobState {
    data object Idle : FfJobState

    /**
     * Input-staging phase (cache copy) before an FFmpeg session exists.
     * Owned by the ViewModel that stages the input; the repository itself
     * never emits it. [totalBytes] is null when the provider reports no size.
     */
    data class Preparing(
        val bytesCopied: Long = 0L,
        val totalBytes: Long? = null
    ) : FfJobState {
        val indeterminate: Boolean get() = totalBytes == null || totalBytes <= 0L
        val progress: Float get() = CopyProgress.fraction(bytesCopied, totalBytes)
    }

    data class Running(
        val progress: Float,
        val etaSeconds: Long? = null,
        val indeterminate: Boolean = false,
        val stage: String = "PROCESSING"
    ) : FfJobState
    data class Completed(val outputPath: String) : FfJobState
    data class Failed(val message: String) : FfJobState
    data object Cancelled : FfJobState

    companion object {
        /** True while input is being staged or an FFmpeg session is live. */
        fun isBusy(state: FfJobState): Boolean = state is Preparing || state is Running

        /**
         * Re-entry gate for starting a new conversion: blocked while preparing
         * or running, and while a staging coroutine is still in flight even if
         * the observed state was overwritten by another screen's job.
         */
        fun canStartConversion(state: FfJobState, copyInFlight: Boolean): Boolean =
            !copyInFlight && !isBusy(state)
    }
}

class FFmpegRepository private constructor() {

    companion object {
        val instance: FFmpegRepository by lazy { FFmpegRepository() }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow<FfJobState>(FfJobState.Idle)
    val state: StateFlow<FfJobState> = _state.asStateFlow()

    // One-shot completion events carrying the job's own metadata. Only the
    // application-scoped coordinator collects this; ViewModels keep using
    // `state` for UI progress/status only.
    private val _results = MutableSharedFlow<JobResult>(extraBufferCapacity = 16)
    val results: SharedFlow<JobResult> = _results.asSharedFlow()

    private val _log = MutableStateFlow("")
    val log: StateFlow<String> = _log.asStateFlow()

    private val _currentLabel = MutableStateFlow<String?>(null)
    val currentLabel: StateFlow<String?> = _currentLabel.asStateFlow()

    private val nextJobId = AtomicLong(1L)

    @Volatile
    private var sessionId: Long? = null

    @Volatile
    private var runningJob: Job? = null

    @Volatile
    private var jobStartedAtMs = 0L

    @Volatile
    private var lastProgress = 0f

    fun execute(
        request: FFmpegCommandBuilder.Request,
        metadata: JobMetadata,
        totalDurationSec: Double? = null,
        stage: String = "PROCESSING"
    ) {
        val command = FFmpegCommandBuilder.build(request)
        android.util.Log.d("FFmpegExec", "Command: $command")
        if (command.contains(" && ")) {
            executeChained(command.split(" && "), request.outputPath, metadata, totalDurationSec, stage)
        } else {
            execute(command, request.outputPath, metadata, totalDurationSec, stage)
        }
    }

    private fun executeChained(
        commands: List<String>,
        outputPath: String,
        metadata: JobMetadata,
        totalDurationSec: Double?,
        stage: String
    ) {
        // executeSync runs without a statistics callback, so there is no honest
        // percentage or ETA for chained (two-pass) jobs.
        val jobId = startJob(outputPath, metadata, statisticsAvailable = false, stage = stage)
        runningJob = scope.launch {
            for ((index, cmd) in commands.withIndex()) {
                if (!isActive) return@launch
                _log.update { it + "\n--- PASS ${index + 1}/${commands.size} ---\n" }
                _state.update { current ->
                    if (current is FfJobState.Running) {
                        current.copy(stage = "$stage PASS ${index + 1}/${commands.size}", indeterminate = true)
                    } else {
                        current
                    }
                }
                val success = executeSync(cmd)
                if (!success) {
                    if (!isActive) return@launch
                    val message = "Pass ${index + 1} failed"
                    _state.update { current ->
                        if (current is FfJobState.Running) FfJobState.Failed(message) else current
                    }
                    publish(JobResult.failed(jobId, message, metadata))
                    return@launch
                }
            }
            _state.value = FfJobState.Completed(outputPath)
            publish(JobResult.completed(jobId, outputPath, metadata))
        }
    }

    private suspend fun executeSync(command: String): Boolean = withContext(Dispatchers.IO) {
        val startedMs = System.currentTimeMillis()
        try {
            val session = FFmpegKit.execute(command)
            val rc = session.returnCode
            val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(0L)
            val isSuccess = rc?.isValueSuccess == true
            val isCancel = rc?.isValueCancel == true
            val status = when {
                isSuccess -> "success"
                isCancel -> "cancel"
                else -> "fail"
            }
            val outputText = session.output?.takeIf { it.isNotBlank() }
            val rawOutput = outputText
                ?: session.failStackTrace?.takeIf { it.isNotBlank() }
            // Failed FFmpeg output buries its errors after the banner, so keep
            // its tail; a failStackTrace fallback keeps its head (exception first).
            val keepTail = status == "fail" && outputText != null
            val msg = "session=${session.sessionId} rc=${rc?.value} status=$status " +
                "elapsedMs=$elapsedMs output=${FFmpegResultLog.truncateForLog(rawOutput, keepTail = keepTail)}"
            if (isSuccess || isCancel) {
                android.util.Log.d("FFmpegResult", msg)
            } else {
                android.util.Log.e("FFmpegResult", msg)
            }
            isSuccess
        } catch (e: Exception) {
            val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(0L)
            android.util.Log.e(
                "FFmpegResult",
                "session=null rc=null status=fail elapsedMs=$elapsedMs exception=${e.message}",
                e
            )
            false
        }
    }

    fun execute(
        command: String,
        outputPath: String,
        metadata: JobMetadata,
        totalDurationSec: Double? = null,
        stage: String = "PROCESSING"
    ) {
        val jobId = startJob(
            outputPath = outputPath,
            metadata = metadata,
            statisticsAvailable = totalDurationSec != null && totalDurationSec > 0.0 && totalDurationSec.isFinite(),
            stage = stage
        )
        val session = FFmpegKit.executeAsync(
            command,
            { finished: Session ->
                sessionId = null
                val rc = finished.returnCode
                val elapsedMs = (System.currentTimeMillis() - jobStartedAtMs).coerceAtLeast(0L)
                val isSuccess = rc?.isValueSuccess == true
                val isCancel = rc?.isValueCancel == true
                val status = when {
                    isSuccess -> "success"
                    isCancel -> "cancel"
                    else -> "fail"
                }
                val outputText = finished.output?.takeIf { it.isNotBlank() }
                val rawOutput = outputText
                    ?: finished.failStackTrace?.takeIf { it.isNotBlank() }
                // Failed FFmpeg output buries its errors after the banner, so
                // keep its tail; a failStackTrace fallback keeps its head.
                val keepTail = status == "fail" && outputText != null
                val resultMsg = "session=${finished.sessionId} rc=${rc?.value} status=$status " +
                    "elapsedMs=$elapsedMs output=${FFmpegResultLog.truncateForLog(rawOutput, keepTail = keepTail)}"
                if (isSuccess || isCancel) {
                    android.util.Log.d("FFmpegResult", resultMsg)
                } else {
                    android.util.Log.e("FFmpegResult", resultMsg)
                }
                when {
                    isSuccess -> {
                        _state.value = FfJobState.Completed(outputPath)
                        publish(JobResult.completed(jobId, outputPath, metadata))
                    }

                    isCancel -> _state.value = FfJobState.Cancelled

                    else -> {
                        val message = (finished.output ?: finished.failStackTrace ?: "No output").take(5000)
                        _state.value = FfJobState.Failed(message)
                        publish(JobResult.failed(jobId, message, metadata))
                    }
                }
            },
            { line: Log ->
                line.message?.let { next ->
                    _log.update { (it + next).takeLast(20_000) }
                }
            },
            { stat: Statistics ->
                val estimate = ProgressEstimator.estimate(
                    ProgressEstimator.Sample(
                        timeMs = stat.time,
                        speed = stat.speed,
                        elapsedMs = (System.currentTimeMillis() - jobStartedAtMs).coerceAtLeast(0L),
                        totalDurationSec = totalDurationSec
                    )
                )
                _state.update { current ->
                    if (current is FfJobState.Running) {
                        // Statistics time can wobble; never let the bar move backwards.
                        lastProgress = maxOf(lastProgress, estimate.progress)
                        current.copy(
                            progress = lastProgress,
                            etaSeconds = estimate.etaSeconds,
                            indeterminate = estimate.indeterminate
                        )
                    } else {
                        current
                    }
                }
            }
        )
        sessionId = session.sessionId
    }

    private fun startJob(
        outputPath: String,
        metadata: JobMetadata,
        statisticsAvailable: Boolean,
        stage: String
    ): Long {
        val jobId = nextJobId.getAndIncrement()
        cancel()
        _log.value = ""
        _currentLabel.value = java.io.File(outputPath).name
        jobStartedAtMs = System.currentTimeMillis()
        lastProgress = 0f
        _state.value = FfJobState.Running(
            progress = 0f,
            etaSeconds = null,
            indeterminate = !statisticsAvailable,
            stage = stage
        )
        return jobId
    }

    private fun publish(result: JobResult) {
        scope.launch { _results.emit(result) }
    }

    fun cancel() {
        sessionId?.let { FFmpegKit.cancel(it) }
        FFmpegKit.cancel()
        runningJob?.cancel()
        runningJob = null
    }
}
