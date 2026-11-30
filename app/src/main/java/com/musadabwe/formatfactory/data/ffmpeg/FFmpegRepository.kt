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
    data class Running(val progress: Float) : FfJobState
    data class Completed(val outputPath: String) : FfJobState
    data class Failed(val message: String) : FfJobState
    data object Cancelled : FfJobState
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

    fun execute(request: FFmpegCommandBuilder.Request, metadata: JobMetadata, totalDurationSec: Double? = null) {
        val command = FFmpegCommandBuilder.build(request)
        android.util.Log.d("FFmpegExec", "Command: $command")
        if (command.contains(" && ")) {
            executeChained(command.split(" && "), request.outputPath, metadata, totalDurationSec)
        } else {
            execute(command, request.outputPath, metadata, totalDurationSec)
        }
    }

    private fun executeChained(
        commands: List<String>,
        outputPath: String,
        metadata: JobMetadata,
        totalDurationSec: Double?
    ) {
        val jobId = startJob(outputPath, metadata)
        runningJob = scope.launch {
            for ((index, cmd) in commands.withIndex()) {
                if (!isActive) return@launch
                _log.update { it + "\n--- PASS ${index + 1}/${commands.size} ---\n" }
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
        try {
            val session = FFmpegKit.execute(command)
            session.returnCode?.isValueSuccess == true
        } catch (_: Exception) {
            false
        }
    }

    fun execute(
        command: String,
        outputPath: String,
        metadata: JobMetadata,
        totalDurationSec: Double? = null
    ) {
        val jobId = startJob(outputPath, metadata)
        val session = FFmpegKit.executeAsync(
            command,
            { finished: Session ->
                sessionId = null
                val rc = finished.returnCode
                when {
                    rc?.isValueSuccess == true -> {
                        _state.value = FfJobState.Completed(outputPath)
                        publish(JobResult.completed(jobId, outputPath, metadata))
                    }

                    rc?.isValueCancel == true -> _state.value = FfJobState.Cancelled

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
                if (totalDurationSec != null && totalDurationSec > 0) {
                    val p = (stat.time / totalDurationSec).toFloat().coerceIn(0f, 1f)
                    _state.update { current -> if (current is FfJobState.Running) FfJobState.Running(p) else current }
                }
            }
        )
        sessionId = session.sessionId
    }

    private fun startJob(outputPath: String, metadata: JobMetadata): Long {
        val jobId = nextJobId.getAndIncrement()
        cancel()
        _log.value = ""
        _currentLabel.value = java.io.File(outputPath).name
        _state.value = FfJobState.Running(0f)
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
