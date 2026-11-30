package com.musadabwe.formatfactory.data.media

import java.io.File

object ExportSources {

    /** True only for an existing, non-empty regular file. */
    fun isExportable(source: File): Boolean =
        source.exists() && source.isFile && source.length() > 0L
}
