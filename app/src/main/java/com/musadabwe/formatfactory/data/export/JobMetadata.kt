package com.musadabwe.formatfactory.data.export

import com.musadabwe.formatfactory.data.media.ExportCategory

/** Where the finished output of a job is written. */
enum class ExportTarget {
    MEDIA_STORE,
    APP_FILES
}

/**
 * Immutable snapshot of everything needed to export and history-log a job.
 *
 * This is captured at the moment the job is started, so the single completion
 * owner never has to read a (possibly stale) ViewModel UI state.
 */
data class JobMetadata(
    val inputName: String,
    val outputExtension: String,
    val category: ExportCategory,
    val nameSuffix: String? = null,
    val target: ExportTarget = ExportTarget.MEDIA_STORE,
    val durationMs: Long = 0L
)
