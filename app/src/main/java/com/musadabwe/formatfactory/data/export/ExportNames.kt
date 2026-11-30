package com.musadabwe.formatfactory.data.export

/** Pure helpers for deriving exported filenames from a job's real output path. */
object ExportNames {

    /** Lower-case extension of a path, or an empty string when there is none. */
    fun extensionOf(path: String?): String {
        if (path.isNullOrBlank()) return ""
        val name = path.substringAfterLast('/', path)
        val base = name.substringAfterLast('\\', name)
        val dot = base.lastIndexOf('.')
        if (dot <= 0 || dot == base.length - 1) return ""
        return base.substring(dot + 1).lowercase()
    }

    /**
     * Builds the exported MediaStore / app-files filename.
     * The extension comes from the real output path (via [extensionOf]), never
     * from a ViewModel's UI state.
     */
    fun displayName(
        inputName: String?,
        suffix: String?,
        extension: String,
        timestampMillis: Long
    ): String {
        val base = inputName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "formatfactory"
        val ext = extension.lowercase().ifBlank { "mp4" }
        val s = suffix?.takeIf { it.isNotBlank() }
        return if (s == null) "${base}_$timestampMillis.$ext" else "${base}_${s}_$timestampMillis.$ext"
    }
}
