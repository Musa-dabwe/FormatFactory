package com.musadabwe.formatfactory.data.ffmpeg

import java.util.Locale

/**
 * Pure progress/readout math for the input-staging (cache copy) phase.
 *
 * The total size comes from the content provider and may be unknown; an
 * unknown or invalid total means indeterminate progress, never a divide by
 * zero and never a misleading percentage.
 */
object CopyProgress {

    private const val UNIT = 1024.0

    /** Copied/total clamped to 0..1; 0 when the total is unknown or invalid. */
    fun fraction(bytesCopied: Long, totalBytes: Long?): Float {
        if (totalBytes == null || totalBytes <= 0L) return 0f
        return (bytesCopied.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    /** Human-readable size: whole B/KB/MB, one decimal for GB/TB. */
    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        if (safe < UNIT) return "$safe B"
        val kb = safe / UNIT
        if (kb < UNIT) return "${kb.toLong()} KB"
        val mb = kb / UNIT
        if (mb < UNIT) return "${mb.toLong()} MB"
        val gb = mb / UNIT
        if (gb < UNIT) return String.format(Locale.US, "%.1f GB", gb)
        return String.format(Locale.US, "%.1f TB", gb / UNIT)
    }

    /** Detail line for the preparing readout, e.g. "1.2 GB / 11.0 GB". */
    fun readout(bytesCopied: Long, totalBytes: Long?): String =
        if (totalBytes == null || totalBytes <= 0L) {
            "${formatBytes(bytesCopied)} COPIED"
        } else {
            "${formatBytes(bytesCopied)} / ${formatBytes(totalBytes)}"
        }
}
