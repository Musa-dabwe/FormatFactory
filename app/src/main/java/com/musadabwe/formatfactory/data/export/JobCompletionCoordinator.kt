package com.musadabwe.formatfactory.data.export

import android.app.Application
import com.musadabwe.formatfactory.data.db.HistoryDao
import com.musadabwe.formatfactory.data.media.ExportSources
import com.musadabwe.formatfactory.data.media.MediaStoreExport
import com.musadabwe.formatfactory.data.model.HistoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The single application-scoped owner of all post-job work.
 *
 * It is the ONLY place that writes to MediaStore / app files and inserts a
 * history row. It consumes one [JobResult] per job and de-duplicates by job id,
 * so one conversion can never produce more than one export or history entry.
 */
class JobCompletionCoordinator(
    private val app: Application,
    private val historyDao: HistoryDao,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val processed: ProcessedJobIds = ProcessedJobIds()
) {

    suspend fun handle(result: JobResult) = withContext(Dispatchers.IO) {
        if (!processed.claim(result.jobId)) return@withContext

        if (!result.success || result.outputPath == null) {
            recordHistory(result, exportedName = null, status = "ERROR")
            return@withContext
        }

        // Derive the extension from the real output path, not from any UI state.
        val ext = ExportNames.extensionOf(result.outputPath).ifBlank { result.metadata.outputExtension }
        val stamp = clock()
        val exportedName = when (result.metadata.target) {
            ExportTarget.MEDIA_STORE -> exportToMediaStore(result, ext, stamp)
            ExportTarget.APP_FILES -> copyToAppFiles(result, ext, stamp)
        }
        recordHistory(
            result,
            exportedName,
            if (exportedName != null) "DONE" else "EXPORT FAILED"
        )
    }

    private fun exportToMediaStore(result: JobResult, ext: String, stamp: Long): String? {
        val source = File(result.outputPath ?: return null)
        val name = ExportNames.displayName(result.metadata.inputName, result.metadata.nameSuffix, ext, stamp)
        val ok = MediaStoreExport.exportConvertedFile(
            app = app,
            source = source,
            displayName = name,
            category = result.metadata.category
        )
        return if (ok) name else null
    }

    private fun copyToAppFiles(result: JobResult, ext: String, stamp: Long): String? {
        val source = File(result.outputPath ?: return null)
        if (!ExportSources.isExportable(source)) return null
        val dir = app.getExternalFilesDir(null) ?: return null
        val name = ExportNames.displayName(result.metadata.inputName, result.metadata.nameSuffix, ext, stamp)
        return runCatching {
            source.copyTo(File(dir, name), overwrite = true)
            name
        }.getOrNull()
    }

    private suspend fun recordHistory(result: JobResult, exportedName: String?, status: String) {
        try {
            historyDao.insert(
                HistoryEntry(
                    timestamp = clock(),
                    inputPath = result.metadata.inputName.ifBlank { "UNKNOWN" },
                    outputPath = exportedName ?: "",
                    status = status,
                    durationMs = result.metadata.durationMs
                )
            )
        } catch (_: Exception) {
            // history must never break a conversion
        }
    }
}
