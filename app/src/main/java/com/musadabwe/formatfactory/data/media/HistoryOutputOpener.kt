package com.musadabwe.formatfactory.data.media

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore

/**
 * Resolves a history [displayName] (the exported file's display name, which is
 * what `HistoryEntry.outputPath` stores) against MediaStore at tap time and
 * opens it in the device's default media player. Never throws to the caller.
 */
object HistoryOutputOpener {

    enum class Result { OPENED, NOT_FOUND, NO_APP }

    fun open(context: Context, displayName: String): Result {
        if (displayName.isBlank()) return Result.NOT_FOUND

        val collections: List<Pair<Uri, String>> = listOf(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "audio/*",
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "video/*",
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "image/*"
        )

        var resolvedUri: Uri? = null
        var resolvedMime: String? = null
        for ((collection, mime) in collections) {
            try {
                context.contentResolver.query(
                    collection,
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
                    arrayOf(displayName),
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idIndex = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                        if (idIndex >= 0) {
                            val id = cursor.getLong(idIndex)
                            resolvedUri = ContentUris.withAppendedId(collection, id)
                            resolvedMime = mime
                        }
                    }
                }
            } catch (_: Exception) {
                // Defensive: skip this collection and try the next one.
            }
            if (resolvedUri != null) break
        }

        val uri = resolvedUri ?: return Result.NOT_FOUND
        val mime = resolvedMime ?: "*/*"

        return try {
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Result.OPENED
        } catch (_: ActivityNotFoundException) {
            Result.NO_APP
        } catch (_: SecurityException) {
            Result.NO_APP
        } catch (_: Exception) {
            Result.NO_APP
        }
    }
}
