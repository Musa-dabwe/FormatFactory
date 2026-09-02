package com.musadabwe.formatfactory.data.media

import com.arthenica.ffmpegkit.FFprobeKit

data class StreamInfo(
    val type: String,
    val codec: String?,
    val width: Long?,
    val height: Long?,
    val sampleRate: Long?,
    val channels: Long?
)

data class ProbeResult(
    val video: StreamInfo?,
    val audio: StreamInfo?,
    val format: String? = null,
    val bitrate: String? = null,
    val durationSec: Double? = null
)

object StreamProbe {

    fun probe(path: String): ProbeResult? {
        return try {
            val session = FFprobeKit.getMediaInformation(path) ?: return null
            val info = session.mediaInformation ?: return null
            val streams = info.streams ?: emptyList<com.arthenica.ffmpegkit.StreamInformation>()
            val video = streams.filter { it.type == "video" }.firstOrNull()?.let {
                StreamInfo(
                    type = "video",
                    codec = it.codec,
                    width = it.width,
                    height = it.height,
                    sampleRate = null,
                    channels = null
                )
            }
            val audio = streams.filter { it.type == "audio" }.firstOrNull()?.let {
                StreamInfo(
                    type = "audio",
                    codec = it.codec,
                    width = null,
                    height = null,
                    sampleRate = it.sampleRate?.toDoubleOrNull()?.toLong(),
                    channels = it.getNumberProperty("channels")
                )
            }
            val format = info.format
            val bitrate = info.bitrate
            val durationSec = info.duration?.toDoubleOrNull()
            if (video == null && audio == null) null else ProbeResult(video, audio, format, bitrate, durationSec)
        } catch (_: Throwable) {
            null
        }
    }

    fun sameParamsStreams(infos: List<StreamInfo?>): Boolean {
        if (infos.size < 2) return false
        val present = infos.filterNotNull()
        if (present.isEmpty()) return true
        if (present.size != infos.size) return false
        val first = present.first()
        return present.all {
            it.type == first.type &&
                it.codec == first.codec &&
                it.width == first.width &&
                it.height == first.height &&
                it.sampleRate == first.sampleRate &&
                it.channels == first.channels
        }
    }

    fun sameParams(results: List<ProbeResult?>): Boolean {
        if (results.size < 2) return false
        if (results.any { it == null }) return false
        val valid = results.mapNotNull { it }
        if (valid.any { it.video == null && it.audio == null }) return false
        return sameParamsStreams(valid.map { it.video }) && sameParamsStreams(valid.map { it.audio })
    }
}