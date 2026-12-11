package com.musadabwe.formatfactory.data.ffmpeg

/**
 * Pure formatting for the `FFmpegResult` logcat line in [FFmpegRepository].
 *
 * Kept free of Android and FFmpegKit references so the truncation logic can
 * be unit-tested directly.
 *
 * FFmpeg output starts with a long version/configuration banner, so:
 * - successful/cancelled sessions keep the HEAD (the banner is fine there), and
 * - failed sessions keep the TAIL, where the real error lines live.
 *
 * Callers pass `keepTail = true` only for failed sessions whose text came
 * from `session.output`. When the text is the `failStackTrace` fallback,
 * callers keep the head instead, because a stack trace carries the
 * exception in its first lines.
 */
object FFmpegResultLog {

    /**
     * Flattens [raw] onto one line (`\r\n`, `\n`, `\r` become `" | "`, then
     * trims) and caps it at roughly [limit] characters.
     *
     * Over-long input keeps the first [limit] characters with a trailing
     * `"...[truncated]"` marker, or — with [keepTail] — the last [limit]
     * characters with a leading `"...[truncated] "` marker. Null or blank
     * input (including whitespace-only) returns an empty string.
     */
    fun truncateForLog(raw: String?, limit: Int = 1200, keepTail: Boolean = false): String {
        if (raw.isNullOrBlank()) return ""
        val flattened = raw
            .replace("\r\n", " | ")
            .replace("\n", " | ")
            .replace("\r", " | ")
            .trim()
        val safeLimit = limit.coerceAtLeast(0)
        return when {
            flattened.length <= safeLimit -> flattened
            keepTail -> "...[truncated] " + flattened.takeLast(safeLimit)
            else -> flattened.take(safeLimit) + "...[truncated]"
        }
    }
}
