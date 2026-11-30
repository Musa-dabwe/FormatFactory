package com.musadabwe.formatfactory.data.export

import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/** A single, immutable completion event emitted once per FFmpeg job. */
data class JobResult(
    val jobId: Long,
    val success: Boolean,
    val outputPath: String?,
    val metadata: JobMetadata,
    val errorMessage: String? = null
) {
    companion object {
        fun completed(jobId: Long, outputPath: String, metadata: JobMetadata) = JobResult(
            jobId = jobId,
            success = true,
            outputPath = outputPath,
            metadata = metadata
        )

        fun failed(jobId: Long, message: String, metadata: JobMetadata) = JobResult(
            jobId = jobId,
            success = false,
            outputPath = null,
            metadata = metadata,
            errorMessage = message
        )
    }
}

/** Guards the single completion owner so a job id can never be handled twice. */
class ProcessedJobIds {
    private val claimed = Collections.newSetFromMap(ConcurrentHashMap<Long, Boolean>())

    /** Returns true only the first time a given job id is seen. */
    fun claim(jobId: Long): Boolean = claimed.add(jobId)

    fun clear() = claimed.clear()
}
