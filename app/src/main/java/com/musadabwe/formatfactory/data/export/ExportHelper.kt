package com.musadabwe.formatfactory.data.export

import android.app.Application
import com.musadabwe.formatfactory.data.media.ExportCategory
import com.musadabwe.formatfactory.data.media.MediaStoreExport
import java.io.File

object ExportHelper {

    fun exportToMediaStore(
        app: Application,
        source: File,
        displayName: String,
        category: ExportCategory
    ): Boolean = MediaStoreExport.exportConvertedFile(
        app = app,
        source = source,
        displayName = displayName,
        category = category
    )
}
