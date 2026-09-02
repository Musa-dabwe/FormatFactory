package com.musadabwe.formatfactory.data.ffmpeg

object FFmpegCommandBuilder {

    enum class VideoCodec(val ffmpegName: String) {
        H264("libx264"), H265("libx265"), VP9("vp9"), COPY("copy")
    }

    enum class AudioCodec(val ffmpegName: String) {
        MP3("libmp3lame"), AAC("aac"), VORBIS("libvorbis"), FLAC("flac"), WAV("pcm_s16le"), OPUS("libopus"), COPY("copy")
    }

    data class Request(
        val inputPath: String,
        val outputPath: String,
        val videoCodec: VideoCodec? = null,
        val audioCodec: AudioCodec? = null,
        val scale: String? = null,
        val frameRate: Int? = null,
        val crf: Int? = null,
        val clipStartSec: Double? = null,
        val clipDurationSec: Double? = null,
        val precise: Boolean = false
    )

    fun build(request: Request): String {
        val arg = mutableListOf("-y")
        val fastTrim = request.clipStartSec != null && !request.precise
        if (fastTrim) {
            request.clipStartSec?.let { arg.addAll(listOf("-ss", seconds(it))) }
        }
        arg.addAll(listOf("-i", request.inputPath))
        if (!fastTrim) {
            request.clipStartSec?.let { arg.addAll(listOf("-ss", seconds(it))) }
        }
        request.clipDurationSec?.let { arg.addAll(listOf("-t", seconds(it))) }

        if (fastTrim) {
            arg.addAll(listOf("-c", "copy"))
        } else {
            val filters = buildList {
                request.scale?.let { add("scale=$it") }
                request.frameRate?.let { add("fps=$it") }
            }
            if (filters.isNotEmpty()) arg.addAll(listOf("-vf", filters.joinToString(",")))

            val reEncodesVideo = request.videoCodec != null || request.precise
            when {
                request.videoCodec != null -> arg.addAll(listOf("-c:v", request.videoCodec.ffmpegName))
                request.precise -> arg.addAll(listOf("-c:v", "libx264", "-c:a", "aac"))
                else -> Unit
            }
            if (reEncodesVideo && request.audioCodec == null && !request.precise) {
                arg.addAll(listOf("-c:a", "copy"))
            } else {
                request.audioCodec?.let { arg.addAll(listOf("-c:a", it.ffmpegName)) }
            }
            if (request.videoCodec == null && request.audioCodec != null) {
                arg.addAll(listOf("-vn"))
            }
            request.crf?.let { arg.addAll(listOf("-crf", it.toString())) }
            if (request.outputPath.endsWith(".mp4", ignoreCase = true) && (request.videoCodec != null || request.precise)) {
                arg.addAll(listOf("-movflags", "+faststart"))
            }
        }
        arg.add(request.outputPath)
        return arg.joinToString(" ")
    }

    private fun seconds(value: Double): String {
        val s = value.toString()
        return if (s.endsWith(".0")) s.dropLast(2) else s
    }
}