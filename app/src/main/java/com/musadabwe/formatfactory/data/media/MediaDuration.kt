package com.musadabwe.formatfactory.data.media

import android.app.Application
import android.media.MediaMetadataRetriever
import android.net.Uri

object MediaDuration {

    fun ofUri(app: Application, uri: Uri): Double? {
        return try {
            val ms = MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(app, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong()
            }
            ms?.div(1000.0)
        } catch (_: Exception) {
            null
        }
    }
}