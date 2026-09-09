package com.musadabwe.formatfactory.data.media

import com.arthenica.ffmpegkit.FFprobeKit

data class StreamInfo(
    val type: String,
    val codec: String?,
    val width: Long?,
    val height: Long?,
    val sampleRate: Long?,
    val channels: Long?,
    val rotationDegrees: Int = 0
)

data class ProbeResult(
    val video: StreamInfo?,
    val audio: StreamInfo?,
    val format: String? = null,
    val bitrate: String? = null,
    val durationSec: Double? = null
) {
    val isPortrait: Boolean
        get() {
            val v = video ?: return false
            val w = v.width ?: return false
            val h = v.height ?: return false
            val rot = v.rotationDegrees
            return if (rot == 90 || rot == 270) h > w else h < w
        }
}

object StreamProbe {

    fun probe(path: String): ProbeResult? {
        return try {
            val session = FFprobeKit.getMediaInformation(path) ?: return null
            val info = session.mediaInformation ?: return null
            val streams = info.streams ?: emptyList<com.arthenica.ffmpegkit.StreamInformation>()
            val videoStream = streams.filter { it.type == "video" }.firstOrNull()
            val rotation = videoStream?.let { extractRotation(it, path) } ?: 0
            val video = videoStream?.let {
                StreamInfo(
                    type = "video",
                    codec = it.codec,
                    width = it.width,
                    height = it.height,
                    sampleRate = null,
                    channels = null,
                    rotationDegrees = rotation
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

    private fun extractRotation(
        videoStream: com.arthenica.ffmpegkit.StreamInformation,
        path: String
    ): Int {
        val tags = videoStream.tags
        if (tags != null && tags.has("rotate")) {
            val raw = tags.opt("rotate")
            if (raw is Number) {
                val deg = raw.toInt()
                if (deg != 0) return ((deg % 360) + 360) % 360
            }
        }
        val sideData = videoStream.getProperty("side_data_list")
        if (sideData != null) {
            val m = Regex("""\"rotation\"\s*:\s*(-?\d+)""").find(sideData.toString())
            if (m != null) {
                val raw = m.groupValues[1].toIntOrNull() ?: 0
                if (raw != 0) return ((raw % 360) + 360) % 360
            }
        }

        val ffSession = FFprobeKit.executeWithArguments(
            arrayOf(
                "-v", "error", "-select_streams", "v:0",
                "-show_entries", "stream_side_data=rotation",
                "-of", "default=nw=1:nk=1", path
            )
        )
        val out = ffSession.output?.trim() ?: return 0
        val parsed = out.toIntOrNull()
        if (parsed != null && parsed != 0) return ((parsed % 360) + 360) % 360

        return 0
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