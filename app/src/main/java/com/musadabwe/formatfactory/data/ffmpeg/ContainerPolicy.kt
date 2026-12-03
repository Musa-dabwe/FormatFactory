package com.musadabwe.formatfactory.data.ffmpeg

import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.AudioCodec
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.VideoCodec

/**
 * Which codecs each output container can actually carry.
 *
 * The Convert screen lets the user pick a codec independently of the output
 * format, which can produce combinations no demuxer accepts (H.264 in WEBM,
 * Opus in MP4, ...). Every list below is ordered: the first entry is the
 * automatic choice for that container.
 *
 * Pure JVM: no Android imports, so the whole table is unit-testable.
 */
object ContainerPolicy {

    private val MP4_VIDEO = listOf(VideoCodec.H264, VideoCodec.H265, VideoCodec.AV1)
    private val MP4_AUDIO = listOf(AudioCodec.AAC, AudioCodec.MP3)

    private val MOV_VIDEO = listOf(VideoCodec.H264, VideoCodec.H265)
    private val MOV_AUDIO = listOf(AudioCodec.AAC)

    private val MKV_VIDEO = listOf(VideoCodec.H264, VideoCodec.H265, VideoCodec.VP9, VideoCodec.AV1)
    private val MKV_AUDIO = listOf(
        AudioCodec.AAC, AudioCodec.OPUS, AudioCodec.VORBIS, AudioCodec.FLAC, AudioCodec.MP3
    )

    private val WEBM_VIDEO = listOf(VideoCodec.VP9, VideoCodec.AV1)
    private val WEBM_AUDIO = listOf(AudioCodec.OPUS, AudioCodec.VORBIS)

    private val AVI_VIDEO = listOf(VideoCodec.H264)
    private val AVI_AUDIO = listOf(AudioCodec.MP3)

    /** Uppercase output-format string, e.g. "MP4". Unknown values use MP4 rules. */
    private fun normalize(container: String): String = container.trim().uppercase()

    /** Ordered video codecs the container accepts. Never contains [VideoCodec.COPY]. */
    fun allowedVideo(container: String): List<VideoCodec> = when (normalize(container)) {
        "MOV" -> MOV_VIDEO
        "MKV" -> MKV_VIDEO
        "WEBM" -> WEBM_VIDEO
        "AVI" -> AVI_VIDEO
        else -> MP4_VIDEO
    }

    /** Ordered audio codecs the container accepts. */
    fun allowedAudio(container: String): List<AudioCodec> = when (normalize(container)) {
        "MOV" -> MOV_AUDIO
        "MKV" -> MKV_AUDIO
        "WEBM" -> WEBM_AUDIO
        "AVI" -> AVI_AUDIO
        else -> MP4_AUDIO
    }

    /**
     * First policy-preferred codec that this device can actually encode.
     * [available] is the detected encoder list, so the order of the policy —
     * not the order of [available] — decides the result. COPY is never returned.
     */
    fun autoVideo(container: String, available: Collection<VideoCodec>): VideoCodec? =
        allowedVideo(container).firstOrNull { it in available }

    /** First allowed audio codec, optionally restricted to [available]. */
    fun autoAudio(
        container: String,
        available: Collection<AudioCodec> = AudioCodec.entries
    ): AudioCodec? = allowedAudio(container).firstOrNull { it in available }

    /**
     * Whether the container can hold this codec combination.
     *
     * [VideoCodec.COPY] is accepted for every container (the source stream is
     * carried over untouched) and a null [audio] means "no audio constraint".
     * [AudioCodec.COPY] is likewise treated as source-dependent; callers that
     * can see the source stream should use [audioForConversion] instead.
     */
    fun isSupported(container: String, video: VideoCodec, audio: AudioCodec?): Boolean {
        val videoOk = video == VideoCodec.COPY || video in allowedVideo(container)
        val audioOk = audio == null || audio == AudioCodec.COPY || audio in allowedAudio(container)
        return videoOk && audioOk
    }

    /**
     * Audio codec to request for a video conversion, given the probe's audio
     * codec name.
     *
     * Returns null when the source audio can be stream-copied (the builder then
     * emits `-c:a copy`); otherwise the container's automatic codec, which
     * fixes Opus/Vorbis being copied into MP4.
     */
    fun audioForConversion(container: String, sourceAudioCodec: String?): AudioCodec? {
        val source = audioCodecForName(sourceAudioCodec)
        if (source != null && source in allowedAudio(container)) return null
        return autoAudio(container)
    }

    /**
     * Whether the source video can be stream-copied into [container]. Used as
     * the fallback when the device has no encoder for any allowed codec.
     */
    fun canCopyVideo(container: String, sourceVideoCodec: String?): Boolean {
        val source = videoCodecForName(sourceVideoCodec) ?: return false
        return source in allowedVideo(container)
    }

    /**
     * Uppercase, user-facing reason why COPY cannot be used for [container]
     * with this source video codec, or null when the stream can be copied.
     * An unknown source codec is never assumed copyable.
     */
    fun copyBlockReason(container: String, sourceVideoCodec: String?): String? {
        val format = normalize(container)
        val source = videoCodecForName(sourceVideoCodec)
        if (source != null && source in allowedVideo(format)) return null
        val sourceLabel = source?.name ?: "SOURCE CODEC"
        return "ERROR: COPY NOT SUPPORTED FOR $sourceLabel IN $format"
    }

    /** Maps an ffprobe codec name to a [VideoCodec], or null when unknown. */
    fun videoCodecForName(name: String?): VideoCodec? {
        val n = name?.trim()?.lowercase() ?: return null
        if (n.isEmpty()) return null
        return when {
            n.contains("h264") || n.contains("avc") -> VideoCodec.H264
            n.contains("h265") || n.contains("hevc") -> VideoCodec.H265
            n.contains("vp9") -> VideoCodec.VP9
            n.contains("av1") -> VideoCodec.AV1
            else -> null
        }
    }

    /** Maps an ffprobe codec name to an [AudioCodec], or null when unknown. */
    fun audioCodecForName(name: String?): AudioCodec? {
        val n = name?.trim()?.lowercase() ?: return null
        if (n.isEmpty()) return null
        return when {
            n.contains("aac") -> AudioCodec.AAC
            n.contains("mp3") -> AudioCodec.MP3
            n.contains("opus") -> AudioCodec.OPUS
            n.contains("vorbis") -> AudioCodec.VORBIS
            n.contains("flac") -> AudioCodec.FLAC
            n.contains("pcm") || n.contains("wav") -> AudioCodec.WAV
            else -> null
        }
    }
}
