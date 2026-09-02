package com.musadabwe.formatfactory.data.media

import android.app.Application
import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import java.io.File

enum class ExportCategory(val relativePath: String) {
    VIDEO("Movies/FormatFactory"),
    AUDIO("Music/FormatFactory"),
    IMAGE("Pictures/FormatFactory")
}

object MediaStoreExport {

    fun exportConvertedFile(
        app: Application,
        source: File,
        displayName: String,
        isAudio: Boolean
    ): Boolean = exportConvertedFile(
        app = app,
        source = source,
        displayName = displayName,
        category = if (isAudio) ExportCategory.AUDIO else ExportCategory.VIDEO
    )

    fun exportConvertedFile(
        app: Application,
        source: File,
        displayName: String,
        category: ExportCategory
    ): Boolean {
        return try {
            val mime = when (category) {
                ExportCategory.VIDEO -> "video/*"
                ExportCategory.AUDIO -> "audio/*"
                ExportCategory.IMAGE -> "image/*"
            }
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                when (category) {
                    ExportCategory.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    ExportCategory.AUDIO -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    ExportCategory.IMAGE -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
            } else {
                when (category) {
                    ExportCategory.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    ExportCategory.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                    ExportCategory.IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, category.relativePath)
                }
            }
            val resolver = app.contentResolver
            val uri = resolver.insert(collection, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                source.inputStream().use { it.copyTo(out) }
                out.flush()
            } ?: return false
            source.delete()
            true
        } catch (_: Exception) {
            false
        }
    }
}
