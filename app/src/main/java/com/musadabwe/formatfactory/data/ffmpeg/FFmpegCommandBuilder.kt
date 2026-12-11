package com.musadabwe.formatfactory.data.ffmpeg

object FFmpegCommandBuilder {

    enum class VideoCodec(val ffmpegName: String, val altNames: List<String> = emptyList()) {
        H264("libx264", listOf("libopenh264", "h264_mediacodec", "h264_v4l2m2m")),
        H265("libx265", listOf("hevc_mediacodec", "hevc_v4l2m2m", "libkvazaar")),
        VP9("libvpx-vp9", listOf("vp9_mediacodec")),
        AV1("libsvtav1", listOf("libaom-av1", "av1_mediacodec")),
        COPY("copy")
    }

    enum class AudioCodec(val ffmpegName: String) {
        MP3("libmp3lame"), AAC("aac"), VORBIS("libvorbis"), FLAC("flac"), WAV("pcm_s16le"), OPUS("libopus"), COPY("copy")
    }

    val EQ_FREQUENCIES_HZ = listOf(60L, 250L, 1000L, 4000L, 8000L, 12000L, 16000L, 20000L)

    data class AudioFilterSet(
        val volumeDb: Float = 0f,
        val normalize: Boolean = false,
        val noiseReduce: Boolean = false,
        val tempo: Float = 1f,
        val pitchSemitones: Int = 0,
        val eqGainsDb: List<Float> = List(EQ_FREQUENCIES_HZ.size) { 0f }
    )

    data class Request(
        val inputPath: String,
        val outputPath: String,
        val videoCodec: VideoCodec? = null,
        val videoEncoderOverride: String? = null,
        val audioCodec: AudioCodec? = null,
        val scale: String? = null,
        val frameRate: Int? = null,
        val crf: Int? = null,
        val bitrateKbps: Int? = null,
        val twoPass: Boolean = false,
        val hardwareAccel: Boolean = false,
        val clipStartSec: Double? = null,
        val clipDurationSec: Double? = null,
        val precise: Boolean = false,
        val audioFilterSet: AudioFilterSet? = null,
        val audioSampleRate: Int = 44100,
        val passLogDir: String? = null
    )

    fun build(request: Request): String {
        if (request.twoPass && request.videoCodec != null && request.videoCodec != VideoCodec.COPY) {
            return buildTwoPass(request)
        }
        return buildSinglePass(request)
    }

    private fun buildTwoPass(request: Request): String {
        val pass1 = buildSinglePass(request, pass = 1)
        val pass2 = buildSinglePass(request, pass = 2)
        return "$pass1 && $pass2"
    }

    private fun buildSinglePass(request: Request, pass: Int = 0): String {
        val arg = mutableListOf("-y")
        if (request.hardwareAccel) {
            arg.addAll(listOf("-hwaccel", "auto"))
        }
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
            val encoderName = request.videoEncoderOverride ?: request.videoCodec?.ffmpegName
            val isCopy = encoderName == "copy"

            if (!isCopy) {
                val needsMul8 = encoderName == "libkvazaar"
                val filters = buildList {
                    // Rotation is left to FFmpeg's autorotate: it runs before
                    // the filter chain, so `scale` must use displayed (post
                    // rotation) dimensions. An explicit transpose here would
                    // rotate twice and leave stale rotation metadata behind.
                    request.scale?.let { add("scale=$it") }
                    if (needsMul8) add("pad=ceil(iw/8)*8:ceil(ih/8)*8:0:0:black")
                    request.frameRate?.let { add("fps=$it") }
                }
                if (filters.isNotEmpty()) arg.addAll(listOf("-vf", filters.joinToString(",")))
            }

            val reEncodesVideo = request.videoCodec != null || request.precise
            when {
                encoderName != null && !isCopy -> arg.addAll(listOf("-c:v", encoderName))
                // COPY must be emitted explicitly: without it FFmpeg falls back
                // to the container's default encoder and silently re-encodes.
                isCopy -> arg.addAll(listOf("-c:v", "copy"))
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
            if (!isCopy) {
                request.crf?.let { arg.addAll(listOf("-crf", it.toString())) }
                request.bitrateKbps?.let { kbps ->
                    if (request.crf == null) {
                        arg.addAll(listOf("-b:v", "${kbps}k"))
                    }
                }
            }
            if (request.twoPass && pass > 0 && request.videoCodec != null && request.videoCodec != VideoCodec.COPY) {
                request.passLogDir?.let { dir ->
                    arg.addAll(listOf("-passlogfile", "$dir/ffmpeg2pass"))
                }
                arg.addAll(listOf("-pass", pass.toString()))
                if (pass == 1) {
                    arg.addAll(listOf("-f", "null"))
                    arg.add("/dev/null")
                    return arg.joinToString(" ")
                }
            }
            request.audioFilterSet?.let { set ->
                buildAudioFilterChain(set, request.audioSampleRate)?.let { chain ->
                    arg.addAll(listOf("-af", chain))
                }
            }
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

    fun buildAudioFilterChain(set: AudioFilterSet, selectedSampleRate: Int): String? {
        val fragments = mutableListOf<String>()

        if (set.noiseReduce) fragments.add("anlmdn")

        if (set.eqGainsDb.isNotEmpty() && set.eqGainsDb.any { it != 0f }) {
            set.eqGainsDb.forEachIndexed { index, gain ->
                if (gain != 0f && index < EQ_FREQUENCIES_HZ.size) {
                    fragments.add("equalizer=f=${EQ_FREQUENCIES_HZ[index]}:t=q:w=1:g=${trimmed(gain)}")
                }
            }
        }

        if (set.volumeDb != 0f) fragments.add("volume=${trimmed(set.volumeDb)}dB")

        if (set.tempo != 1f) fragments.add("atempo=${trimmed(set.tempo)}")

        if (set.pitchSemitones != 0) {
            fragments.add("asetrate=$selectedSampleRate*2^(${set.pitchSemitones}/12)")
        }

        // loudnorm resamples to 192 kHz, so it must follow asetrate and be
        // followed by an explicit aresample back to the selected rate.
        if (set.normalize) fragments.add("loudnorm")

        if (set.pitchSemitones != 0 || set.normalize) {
            fragments.add("aresample=$selectedSampleRate")
        }

        if (fragments.isEmpty()) return null
        return fragments.joinToString(",")
    }

    private fun trimmed(value: Float): String {
        val s = if (value == value.toLong().toFloat()) value.toLong().toString() else value.toString()
        return s
    }

    fun buildConcatDemuxer(scriptPath: String, outputPath: String): String {
        val arg = mutableListOf("-y", "-f", "concat", "-safe", "0", "-i", scriptPath, "-c", "copy")
        if (outputPath.endsWith(".mp4", ignoreCase = true)) arg.addAll(listOf("-movflags", "+faststart"))
        arg.add(outputPath)
        return arg.joinToString(" ")
    }

    fun buildConcatFilter(
        paths: List<String>,
        outputPath: String,
        hasVideo: Boolean,
        hasAudio: Boolean
    ): String {
        val arg = mutableListOf("-y")
        paths.forEach { arg.addAll(listOf("-i", it)) }
        val n = paths.size
        val inputLabels = buildString {
            repeat(n) { i ->
                if (hasVideo) append("[$i:v]")
                if (hasAudio) append("[$i:a]")
            }
        }
        val outLabels = buildString {
            if (hasVideo) append("[outv]")
            if (hasAudio) append("[outa]")
        }
        val filter = inputLabels +
            "concat=n=$n:v=${if (hasVideo) 1 else 0}:a=${if (hasAudio) 1 else 0}" +
            outLabels
        arg.addAll(listOf("-filter_complex", filter))
        if (hasVideo) arg.addAll(listOf("-map", "[outv]"))
        if (hasAudio) arg.addAll(listOf("-map", "[outa]"))
        if (hasVideo) arg.addAll(listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "23"))
        if (hasAudio) arg.addAll(listOf("-c:a", "aac", "-ar", "44100"))
        if (outputPath.endsWith(".mp4", ignoreCase = true) && hasVideo) arg.addAll(listOf("-movflags", "+faststart"))
        arg.add(outputPath)
        return arg.joinToString(" ")
    }

    fun buildAddAudio(videoPath: String, audioPath: String, outputPath: String, mix: Boolean): String {
        val arg = mutableListOf("-y", "-i", videoPath, "-i", audioPath)
        if (mix) {
            arg.addAll(
                listOf(
                    "-filter_complex", "[0:a][1:a]amix=inputs=2:duration=first[a]",
                    "-map", "0:v", "-map", "[a]"
                )
            )
        } else {
            arg.addAll(listOf("-map", "0:v", "-map", "1:a"))
        }
        arg.addAll(listOf("-c:v", "copy", "-c:a", "aac"))
        if (outputPath.endsWith(".mp4", ignoreCase = true)) arg.addAll(listOf("-movflags", "+faststart"))
        arg.add(outputPath)
        return arg.joinToString(" ")
    }

    fun buildGif(
        inputPath: String,
        outputPath: String,
        width: Int?,
        fps: Int,
        loopCount: Int
    ): String {
        val pre = buildString {
            append("fps=$fps")
            width?.let { append(",scale=$it:-1:flags=lanczos") }
        }
        val filter = "\"$pre,split[s0][s1];[s0]palettegen[p];[s1][p]paletteuse=dither=bayer:bayer_scale=5\""
        val arg = mutableListOf("-y", "-i", inputPath, "-filter_complex", filter, "-loop", loopCount.toString())
        arg.add(outputPath)
        return arg.joinToString(" ")
    }

    enum class WatermarkPosition(val overlayX: String, val overlayY: String) {
        TOP_LEFT("10", "10"),
        TOP_CENTER("(main_w-overlay_w)/2", "10"),
        TOP_RIGHT("main_w-overlay_w-10", "10"),
        LEFT("10", "(main_h-overlay_h)/2"),
        CENTER("(main_w-overlay_w)/2", "(main_h-overlay_h)/2"),
        RIGHT("main_w-overlay_w-10", "(main_h-overlay_h)/2"),
        BOTTOM_LEFT("10", "main_h-overlay_h-10"),
        BOTTOM_CENTER("(main_w-overlay_w)/2", "main_h-overlay_h-10"),
        BOTTOM_RIGHT("main_w-overlay_w-10", "main_h-overlay_h-10")
    }

    enum class WatermarkColor(val ffmpegName: String) {
        WHITE("white"), BLACK("black"), RED("red"), YELLOW("yellow")
    }

    fun buildWatermarkImage(
        videoPath: String,
        imagePath: String,
        outputPath: String,
        position: WatermarkPosition
    ): String {
        val filter = "[0:v][1:v]overlay=${position.overlayX}:${position.overlayY}:format=auto"
        val arg = mutableListOf(
            "-y", "-i", videoPath, "-i", imagePath,
            "-filter_complex", filter,
            "-c:v", "libx264", "-crf", "23", "-c:a", "copy"
        )
        if (outputPath.endsWith(".mp4", ignoreCase = true)) arg.addAll(listOf("-movflags", "+faststart"))
        arg.add(outputPath)
        return arg.joinToString(" ")
    }

    fun buildWatermarkText(
        videoPath: String,
        outputPath: String,
        text: String,
        fontSize: Int,
        color: WatermarkColor,
        position: WatermarkPosition,
        opacity: Float
    ): String {
        val escaped = escapeDrawtext(text)
        val filter = "drawtext=text='$escaped':fontsize=$fontSize:fontcolor=${color.ffmpegName}" +
            ":x=${position.overlayX}:y=${position.overlayY}:alpha=${trimmed(opacity)}"
        val arg = mutableListOf(
            "-y", "-i", videoPath,
            "-vf", "\"$filter\"",
            "-c:v", "libx264", "-crf", "23", "-c:a", "copy"
        )
        if (outputPath.endsWith(".mp4", ignoreCase = true)) arg.addAll(listOf("-movflags", "+faststart"))
        arg.add(outputPath)
        return arg.joinToString(" ")
    }

    fun buildWatermarkTimestamp(
        videoPath: String,
        outputPath: String,
        timeFormat: String,
        fontSize: Int,
        position: WatermarkPosition,
        opacity: Float
    ): String {
        val filter = "drawtext=text='%{pts\\:$timeFormat}':fontsize=$fontSize:fontcolor=white" +
            ":x=${position.overlayX}:y=${position.overlayY}:alpha=${trimmed(opacity)}"
        val arg = mutableListOf(
            "-y", "-i", videoPath,
            "-vf", "\"$filter\"",
            "-c:v", "libx264", "-crf", "23", "-c:a", "copy"
        )
        if (outputPath.endsWith(".mp4", ignoreCase = true)) arg.addAll(listOf("-movflags", "+faststart"))
        arg.add(outputPath)
        return arg.joinToString(" ")
    }

    private fun escapeDrawtext(text: String): String {
        return text
            .replace("\r", " ")
            .replace("\n", " ")
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace(":", "\\:")
            .replace("%", "%%")
    }

    fun buildSubtitleEmbed(
        videoPath: String,
        subtitlePath: String,
        outputPath: String,
        outputIsMp4: Boolean
    ): String {
        val srtCodec = if (outputIsMp4) "mov_text" else "srt"
        val arg = mutableListOf(
            "-y", "-i", videoPath, "-i", subtitlePath,
            "-map", "0:v", "-map", "0:a", "-map", "1:s",
            "-c", "copy", "-c:s", srtCodec
        )
        if (outputIsMp4) arg.addAll(listOf("-movflags", "+faststart"))
        arg.add(outputPath)
        return arg.joinToString(" ")
    }

    fun buildSubtitleBurnIn(videoPath: String, subtitlePath: String, outputPath: String): String {
        val escaped = escapeSubtitlePath(subtitlePath)
        val arg = mutableListOf(
            "-y", "-i", videoPath,
            "-vf", "\"subtitles=$escaped\"",
            "-c:v", "libx264", "-crf", "23", "-c:a", "copy"
        )
        if (outputPath.endsWith(".mp4", ignoreCase = true)) arg.addAll(listOf("-movflags", "+faststart"))
        arg.add(outputPath)
        return arg.joinToString(" ")
    }

    fun buildSubtitleExtract(videoPath: String, outputPath: String): String {
        val srtOut = if (outputPath.endsWith(".srt", ignoreCase = true)) outputPath else "$outputPath.srt"
        return "-y -i $videoPath -map 0:s:0 $srtOut"
    }

    fun buildSubtitleRemove(videoPath: String, outputPath: String): String {
        val arg = mutableListOf("-y", "-i", videoPath, "-sn", "-c", "copy")
        if (outputPath.endsWith(".mp4", ignoreCase = true)) arg.addAll(listOf("-movflags", "+faststart"))
        arg.add(outputPath)
        return arg.joinToString(" ")
    }

    private fun escapeSubtitlePath(path: String): String {
        return path
            .replace("\\", "\\\\")
            .replace(":", "\\:")
            .replace("[", "\\[")
            .replace("]", "\\]")
    }

    data class MetadataSet(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val year: String? = null,
        val genre: String? = null,
        val comment: String? = null,
        val track: String? = null,
        val coverArtPath: String? = null,
        val stripAll: Boolean = false
    )

    fun buildMetadataEdit(inputPath: String, outputPath: String, metadata: MetadataSet): String {
        val arg = mutableListOf("-y", "-i", inputPath)
        if (metadata.stripAll) {
            arg.addAll(listOf("-map_metadata", "-1"))
        } else {
            metadata.coverArtPath?.let {
                arg.addAll(listOf("-i", it, "-map", "0:a", "-map", "1:v"))
            }
            val pairs = mutableListOf<Pair<String, String>>()
            metadata.title?.let { pairs += "title" to it }
            metadata.artist?.let { pairs += "artist" to it }
            metadata.album?.let { pairs += "album" to it }
            // FFmpeg's tag key for year is "date" (ID3 TDRC).
            metadata.year?.let { pairs += "date" to it }
            metadata.genre?.let { pairs += "genre" to it }
            metadata.comment?.let { pairs += "comment" to it }
            metadata.track?.let { pairs += "track" to it }
            pairs.forEach { (key, value) -> arg.addAll(listOf("-metadata", "$key=\"$value\"")) }
            if (metadata.coverArtPath != null) {
                arg.addAll(
                    listOf(
                        "-metadata:s:v:0", "title=\"Album Cover\"",
                        "-metadata:s:v:0", "comment=\"Cover (front)\""
                    )
                )
            }
        }
        arg.addAll(listOf("-c", "copy"))
        arg.add(outputPath)
        return arg.joinToString(" ")
    }
}