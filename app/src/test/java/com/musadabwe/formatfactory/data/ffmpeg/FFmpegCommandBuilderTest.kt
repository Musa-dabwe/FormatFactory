package com.musadabwe.formatfactory.data.ffmpeg

import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.AudioCodec
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.Request
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.VideoCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FFmpegCommandBuilderTest {

    @Test
    fun videoConvert_reEncodesVideo_carriesAudio() {
        val cmd = FFmpegCommandBuilder.build(
            Request(inputPath = "/in.mp4", outputPath = "/out.mp4", videoCodec = VideoCodec.H264)
        )
        assertEquals("-y -i /in.mp4 -c:v libx264 -c:a copy -movflags +faststart /out.mp4", cmd)
    }

    @Test
    fun audioExtraction_stripsVideo() {
        val cmd = FFmpegCommandBuilder.build(
            Request(inputPath = "/in.mp4", outputPath = "/out.mp3", audioCodec = AudioCodec.MP3)
        )
        assertEquals("-y -i /in.mp4 -c:a libmp3lame -vn /out.mp3", cmd)
    }

    @Test
    fun trimFast_usesStreamCopyWithInputSeek() {
        val cmd = FFmpegCommandBuilder.build(
            Request(inputPath = "/in.mp4", outputPath = "/out.mp4", clipStartSec = 10.0, clipDurationSec = 5.0)
        )
        assertEquals("-y -ss 10 -i /in.mp4 -t 5 -c copy /out.mp4", cmd)
    }

    @Test
    fun trimPrecise_reEncodesWithOutputSeek() {
        val cmd = FFmpegCommandBuilder.build(
            Request(inputPath = "/in.mp4", outputPath = "/out.mp4", clipStartSec = 90.5, clipDurationSec = 15.0, precise = true)
        )
        assertEquals("-y -i /in.mp4 -ss 90.5 -t 15 -c:v libx264 -c:a aac -movflags +faststart /out.mp4", cmd)
    }

    @Test
    fun scaleFpsAndCrf_areAppliedAsFilters() {
        val cmd = FFmpegCommandBuilder.build(
            Request(
                inputPath = "/in.mp4",
                outputPath = "/out.mp4",
                videoCodec = VideoCodec.H264,
                scale = "1280:720",
                frameRate = 30,
                crf = 23
            )
        )
        assertEquals(
            "-y -i /in.mp4 -vf scale=1280:720,fps=30 -c:v libx264 -c:a copy -crf 23 -movflags +faststart /out.mp4",
            cmd
        )
    }

    @Test
    fun rotatedSource_reliesOnAutorotateAndScalesToDisplayedSize() {
        // Rotation must come from FFmpeg's autorotate, which runs before the
        // filter chain; an explicit transpose would rotate twice.
        val cmd = FFmpegCommandBuilder.build(
            Request(
                inputPath = "/in.mp4",
                outputPath = "/out.mp4",
                videoCodec = VideoCodec.H264,
                scale = "1080:1920"
            )
        )
        assertEquals(
            "-y -i /in.mp4 -vf scale=1080:1920 -c:v libx264 -c:a copy -movflags +faststart /out.mp4",
            cmd
        )
        assertFalse("command must not bake rotation again: $cmd", cmd.contains("transpose"))
    }

    @Test
    fun concatDemuxer_fastPath_usesScriptAndCopy() {
        val cmd = FFmpegCommandBuilder.buildConcatDemuxer("/cache/concat.txt", "/out.mp4")
        assertEquals("-y -f concat -safe 0 -i /cache/concat.txt -c copy -movflags +faststart /out.mp4", cmd)
    }

    @Test
    fun concatFilter_videoAndAudio_reEncodesToMp4() {
        val cmd = FFmpegCommandBuilder.buildConcatFilter(
            paths = listOf("/a.mp4", "/b.mp4"),
            outputPath = "/out.mp4",
            hasVideo = true,
            hasAudio = true
        )
        assertEquals(
            "-y -i /a.mp4 -i /b.mp4 -filter_complex [0:v][0:a][1:v][1:a]concat=n=2:v=1:a=1[outv][outa] " +
                "-map [outv] -map [outa] -c:v libx264 -preset veryfast -crf 23 -c:a aac -ar 44100 " +
                "-movflags +faststart /out.mp4",
            cmd
        )
    }

    @Test
    fun concatFilter_videoOnly_omitsAudioChain() {
        val cmd = FFmpegCommandBuilder.buildConcatFilter(
            paths = listOf("/a.mp4", "/b.mp4", "/c.mp4"),
            outputPath = "/out.mp4",
            hasVideo = true,
            hasAudio = false
        )
        assertEquals(
            "-y -i /a.mp4 -i /b.mp4 -i /c.mp4 -filter_complex " +
                "[0:v][1:v][2:v]concat=n=3:v=1:a=0[outv] -map [outv] " +
                "-c:v libx264 -preset veryfast -crf 23 -movflags +faststart /out.mp4",
            cmd
        )
    }

    @Test
    fun concatFilter_audioOnly_buildsAudioChain() {
        val cmd = FFmpegCommandBuilder.buildConcatFilter(
            paths = listOf("/a.mp3", "/b.mp3"),
            outputPath = "/out.mp3",
            hasVideo = false,
            hasAudio = true
        )
        assertEquals(
            "-y -i /a.mp3 -i /b.mp3 -filter_complex [0:a][1:a]concat=n=2:v=0:a=1[outa] -map [outa] " +
                "-c:a aac -ar 44100 /out.mp3",
            cmd
        )
    }

    @Test
    fun addAudio_replace_muxesNewTrackKeepingVideoCopy() {
        val cmd = FFmpegCommandBuilder.buildAddAudio("/v.mp4", "/a.mp3", "/out.mp4", mix = false)
        assertEquals(
            "-y -i /v.mp4 -i /a.mp3 -map 0:v -map 1:a -c:v copy -c:a aac -movflags +faststart /out.mp4",
            cmd
        )
    }

    @Test
    fun addAudio_mix_usesAmixFilter() {
        val cmd = FFmpegCommandBuilder.buildAddAudio("/v.mp4", "/a.mp3", "/out.mp4", mix = true)
        assertEquals(
            "-y -i /v.mp4 -i /a.mp3 -filter_complex [0:a][1:a]amix=inputs=2:duration=first[a] " +
                "-map 0:v -map [a] -c:v copy -c:a aac -movflags +faststart /out.mp4",
            cmd
        )
    }

    @Test
    fun gif_infiniteLoop_buildsPalettePipeline() {
        val cmd = FFmpegCommandBuilder.buildGif(
            inputPath = "/in.mp4",
            outputPath = "/out.gif",
            width = 480,
            fps = 10,
            loopCount = 0
        )
        assertEquals(
            "-y -i /in.mp4 -filter_complex \"fps=10,scale=480:-1:flags=lanczos," +
                "split[s0][s1];[s0]palettegen[p];[s1][p]paletteuse=dither=bayer:bayer_scale=5\" " +
                "-loop 0 /out.gif",
            cmd
        )
    }

    @Test
    fun gif_playOnce_loop1() {
        val cmd = FFmpegCommandBuilder.buildGif(
            inputPath = "/in.mp4",
            outputPath = "/out.gif",
            width = 480,
            fps = 10,
            loopCount = 1
        )
        assertEquals(
            "-y -i /in.mp4 -filter_complex \"fps=10,scale=480:-1:flags=lanczos," +
                "split[s0][s1];[s0]palettegen[p];[s1][p]paletteuse=dither=bayer:bayer_scale=5\" " +
                "-loop 1 /out.gif",
            cmd
        )
    }

    @Test
    fun gif_fixedCount_loopN() {
        val cmd = FFmpegCommandBuilder.buildGif(
            inputPath = "/in.mp4",
            outputPath = "/out.gif",
            width = 480,
            fps = 10,
            loopCount = 5
        )
        assertEquals(
            "-y -i /in.mp4 -filter_complex \"fps=10,scale=480:-1:flags=lanczos," +
                "split[s0][s1];[s0]palettegen[p];[s1][p]paletteuse=dither=bayer:bayer_scale=5\" " +
                "-loop 5 /out.gif",
            cmd
        )
    }

    @Test
    fun gif_widthAndFps_emitScaleAndFps() {
        val cmd = FFmpegCommandBuilder.buildGif(
            inputPath = "/in.mp4",
            outputPath = "/out.gif",
            width = 320,
            fps = 24,
            loopCount = 0
        )
        assertEquals(
            "-y -i /in.mp4 -filter_complex \"fps=24,scale=320:-1:flags=lanczos," +
                "split[s0][s1];[s0]palettegen[p];[s1][p]paletteuse=dither=bayer:bayer_scale=5\" " +
                "-loop 0 /out.gif",
            cmd
        )
    }

    @Test
    fun gif_sourceWidth_omitsScale() {
        val cmd = FFmpegCommandBuilder.buildGif(
            inputPath = "/in.mp4",
            outputPath = "/out.gif",
            width = null,
            fps = 10,
            loopCount = 0
        )
        assertEquals(
            "-y -i /in.mp4 -filter_complex \"fps=10," +
                "split[s0][s1];[s0]palettegen[p];[s1][p]paletteuse=dither=bayer:bayer_scale=5\" " +
                "-loop 0 /out.gif",
            cmd
        )
    }

    @Test
    fun watermarkImage_overlayCentered_reEncodes() {
        val cmd = FFmpegCommandBuilder.buildWatermarkImage(
            videoPath = "/v.mp4",
            imagePath = "/wm.png",
            outputPath = "/out.mp4",
            position = FFmpegCommandBuilder.WatermarkPosition.CENTER
        )
        assertEquals(
            "-y -i /v.mp4 -i /wm.png -filter_complex " +
                "[0:v][1:v]overlay=(main_w-overlay_w)/2:(main_h-overlay_h)/2:format=auto " +
                "-c:v libx264 -crf 23 -c:a copy -movflags +faststart /out.mp4",
            cmd
        )
    }

    @Test
    fun watermarkImage_bottomRight_positionExpressions() {
        val cmd = FFmpegCommandBuilder.buildWatermarkImage(
            videoPath = "/v.mp4", imagePath = "/wm.png", outputPath = "/out.mp4",
            position = FFmpegCommandBuilder.WatermarkPosition.BOTTOM_RIGHT
        )
        assertEquals(
            "-y -i /v.mp4 -i /wm.png -filter_complex " +
                "[0:v][1:v]overlay=main_w-overlay_w-10:main_h-overlay_h-10:format=auto " +
                "-c:v libx264 -crf 23 -c:a copy -movflags +faststart /out.mp4",
            cmd
        )
    }

    @Test
    fun watermarkText_escapesCharsAndPosition() {
        val cmd = FFmpegCommandBuilder.buildWatermarkText(
            videoPath = "/v.mp4", outputPath = "/out.mp4",
            text = "Hello, World: 100%", fontSize = 24,
            color = FFmpegCommandBuilder.WatermarkColor.WHITE,
            position = FFmpegCommandBuilder.WatermarkPosition.TOP_LEFT,
            opacity = 0.7f
        )
        assertEquals(
            "-y -i /v.mp4 -vf \"drawtext=text='Hello, World\\: 100%%':fontsize=24:" +
                "fontcolor=white:x=10:y=10:alpha=0.7\" " +
                "-c:v libx264 -crf 23 -c:a copy -movflags +faststart /out.mp4",
            cmd
        )
    }

    @Test
    fun watermarkText_stripsNewlinesToSpaces() {
        val cmd = FFmpegCommandBuilder.buildWatermarkText(
            videoPath = "/v.mp4", outputPath = "/out.mp4",
            text = "line1\nline2", fontSize = 24,
            color = FFmpegCommandBuilder.WatermarkColor.RED,
            position = FFmpegCommandBuilder.WatermarkPosition.CENTER,
            opacity = 1f
        )
        assertEquals(
            "-y -i /v.mp4 -vf \"drawtext=text='line1 line2':fontsize=24:" +
                "fontcolor=red:x=(main_w-overlay_w)/2:y=(main_h-overlay_h)/2:alpha=1\" " +
                "-c:v libx264 -crf 23 -c:a copy -movflags +faststart /out.mp4",
            cmd
        )
    }

    @Test
    fun watermarkTimestamp_hmsBody() {
        val cmd = FFmpegCommandBuilder.buildWatermarkTimestamp(
            videoPath = "/v.mp4", outputPath = "/out.mp4",
            timeFormat = "hms", fontSize = 20,
            position = FFmpegCommandBuilder.WatermarkPosition.TOP_CENTER,
            opacity = 0.5f
        )
        assertEquals(
            "-y -i /v.mp4 -vf \"drawtext=text='%{pts\\:hms}':fontsize=20:fontcolor=white:" +
                "x=(main_w-overlay_w)/2:y=10:alpha=0.5\" " +
                "-c:v libx264 -crf 23 -c:a copy -movflags +faststart /out.mp4",
            cmd
        )
    }

    @Test
    fun subtitleEmbed_mp4_usesMovText() {
        val cmd = FFmpegCommandBuilder.buildSubtitleEmbed(
            videoPath = "/v.mp4", subtitlePath = "/sub.srt",
            outputPath = "/out.mp4", outputIsMp4 = true
        )
        assertEquals(
            "-y -i /v.mp4 -i /sub.srt -map 0:v -map 0:a -map 1:s -c copy " +
                "-c:s mov_text -movflags +faststart /out.mp4",
            cmd
        )
    }

    @Test
    fun subtitleEmbed_mkv_usesSrtCodec() {
        val cmd = FFmpegCommandBuilder.buildSubtitleEmbed(
            videoPath = "/v.mkv", subtitlePath = "/sub.srt",
            outputPath = "/out.mkv", outputIsMp4 = false
        )
        assertEquals(
            "-y -i /v.mkv -i /sub.srt -map 0:v -map 0:a -map 1:s -c copy -c:s srt /out.mkv",
            cmd
        )
    }

    @Test
    fun subtitleBurnIn_escapesSpaceAndColonPath() {
        val cmd = FFmpegCommandBuilder.buildSubtitleBurnIn(
            videoPath = "/v.mp4",
            subtitlePath = "/data/user/cache/out:dir/sub title (1).srt",
            outputPath = "/out.mp4"
        )
        assertEquals(
            "-y -i /v.mp4 -vf \"subtitles=/data/user/cache/out\\:dir/sub title (1).srt\" " +
                "-c:v libx264 -crf 23 -c:a copy -movflags +faststart /out.mp4",
            cmd
        )
    }

    @Test
    fun subtitleBurnIn_escapesBrackets() {
        val cmd = FFmpegCommandBuilder.buildSubtitleBurnIn(
            videoPath = "/v.mp4",
            subtitlePath = "/cache/My [Track] file.srt",
            outputPath = "/out.mp4"
        )
        assertEquals(
            "-y -i /v.mp4 -vf \"subtitles=/cache/My \\[Track\\] file.srt\" " +
                "-c:v libx264 -crf 23 -c:a copy -movflags +faststart /out.mp4",
            cmd
        )
    }

    @Test
    fun subtitleExtract_enforcesSrtExtension() {
        val cmd = FFmpegCommandBuilder.buildSubtitleExtract("/v.mkv", "/out")
        assertEquals("-y -i /v.mkv -map 0:s:0 /out.srt", cmd)
    }

    @Test
    fun subtitleExtract_keepsSrtExtensionWhenAlreadySrt() {
        val cmd = FFmpegCommandBuilder.buildSubtitleExtract("/v.mkv", "/out.srt")
        assertEquals("-y -i /v.mkv -map 0:s:0 /out.srt", cmd)
    }

    @Test
    fun subtitleRemove_stripsSubtitleStreams() {
        val cmd = FFmpegCommandBuilder.buildSubtitleRemove("/v.mp4", "/out.mp4")
        assertEquals("-y -i /v.mp4 -sn -c copy -movflags +faststart /out.mp4", cmd)
    }

    @Test
    fun metadataEdit_emitsNonNullFieldsOmitsNulls() {
        val cmd = FFmpegCommandBuilder.buildMetadataEdit(
            inputPath = "/in.mp3", outputPath = "/out.mp3",
            metadata = FFmpegCommandBuilder.MetadataSet(
                title = "My Title", artist = "Artist", album = "Album",
                genre = "Rock", comment = "Comment", track = "7"
            )
        )
        assertEquals(
            "-y -i /in.mp3 -metadata title=\"My Title\" -metadata artist=\"Artist\" " +
                "-metadata album=\"Album\" -metadata genre=\"Rock\" " +
                "-metadata comment=\"Comment\" -metadata track=\"7\" -c copy /out.mp3",
            cmd
        )
    }

    @Test
    fun metadataEdit_yearMapsToDateKey() {
        val cmd = FFmpegCommandBuilder.buildMetadataEdit(
            inputPath = "/in.mp3", outputPath = "/out.mp3",
            metadata = FFmpegCommandBuilder.MetadataSet(year = "2024")
        )
        assertEquals("-y -i /in.mp3 -metadata date=\"2024\" -c copy /out.mp3", cmd)
    }

    @Test
    fun metadataEdit_stripAllEmitsMapMetadata() {
        val cmd = FFmpegCommandBuilder.buildMetadataEdit(
            inputPath = "/in.mp3", outputPath = "/out.mp3",
            metadata = FFmpegCommandBuilder.MetadataSet(stripAll = true)
        )
        assertEquals("-y -i /in.mp3 -map_metadata -1 -c copy /out.mp3", cmd)
    }

    @Test
    fun metadataEdit_stripAllIgnoresOtherFields() {
        val cmd = FFmpegCommandBuilder.buildMetadataEdit(
            inputPath = "/in.mp3", outputPath = "/out.mp3",
            metadata = FFmpegCommandBuilder.MetadataSet(title = "X", stripAll = true)
        )
        assertEquals("-y -i /in.mp3 -map_metadata -1 -c copy /out.mp3", cmd)
    }

    @Test
    fun metadataEdit_withCoverArt_mapsAudioAndCoverOnly() {
        val cmd = FFmpegCommandBuilder.buildMetadataEdit(
            inputPath = "/in.mp4", outputPath = "/out.mp4",
            metadata = FFmpegCommandBuilder.MetadataSet(title = "T", coverArtPath = "/cover.jpg")
        )
        assertEquals(
            "-y -i /in.mp4 -i /cover.jpg -map 0:a -map 1:v " +
                "-metadata title=\"T\" -metadata:s:v:0 title=\"Album Cover\" " +
                "-metadata:s:v:0 comment=\"Cover (front)\" -c copy /out.mp4",
            cmd
        )
    }

    @Test
    fun metadataEdit_allEmpty_isCopyReMux() {
        val cmd = FFmpegCommandBuilder.buildMetadataEdit(
            inputPath = "/in.mp3", outputPath = "/out.mp3",
            metadata = FFmpegCommandBuilder.MetadataSet()
        )
        assertEquals("-y -i /in.mp3 -c copy /out.mp3", cmd)
    }

    @Test
    fun videoConvert_av1Codec_usesLibSvtav1() {
        val cmd = FFmpegCommandBuilder.build(
            Request(inputPath = "/in.mp4", outputPath = "/out.mp4", videoCodec = VideoCodec.AV1)
        )
        assertEquals("-y -i /in.mp4 -c:v libsvtav1 -c:a copy -movflags +faststart /out.mp4", cmd)
    }

    @Test
    fun videoConvert_av1CodecWithCrf_emitsCrfFlag() {
        val cmd = FFmpegCommandBuilder.build(
            Request(inputPath = "/in.mp4", outputPath = "/out.mp4", videoCodec = VideoCodec.AV1, crf = 30)
        )
        assertEquals("-y -i /in.mp4 -c:v libsvtav1 -c:a copy -crf 30 -movflags +faststart /out.mp4", cmd)
    }

    @Test
    fun videoConvert_bitrateOnly_emitsBitrateFlag() {
        val cmd = FFmpegCommandBuilder.build(
            Request(inputPath = "/in.mp4", outputPath = "/out.mp4", videoCodec = VideoCodec.H264, bitrateKbps = 5000)
        )
        assertEquals("-y -i /in.mp4 -c:v libx264 -c:a copy -b:v 5000k -movflags +faststart /out.mp4", cmd)
    }

    @Test
    fun videoConvert_crfAndBitrate_crfTakesPrecedence() {
        val cmd = FFmpegCommandBuilder.build(
            Request(inputPath = "/in.mp4", outputPath = "/out.mp4", videoCodec = VideoCodec.H264, crf = 23, bitrateKbps = 5000)
        )
        assertEquals("-y -i /in.mp4 -c:v libx264 -c:a copy -crf 23 -movflags +faststart /out.mp4", cmd)
    }

    @Test
    fun videoConvert_hardwareAccel_prependsHwaccel() {
        val cmd = FFmpegCommandBuilder.build(
            Request(inputPath = "/in.mp4", outputPath = "/out.mp4", videoCodec = VideoCodec.H264, hardwareAccel = true)
        )
        assertEquals("-y -hwaccel auto -i /in.mp4 -c:v libx264 -c:a copy -movflags +faststart /out.mp4", cmd)
    }

    @Test
    fun videoConvert_hardwareAccelDisabled_omitsHwaccel() {
        val cmd = FFmpegCommandBuilder.build(
            Request(inputPath = "/in.mp4", outputPath = "/out.mp4", videoCodec = VideoCodec.H264, hardwareAccel = false)
        )
        assertEquals("-y -i /in.mp4 -c:v libx264 -c:a copy -movflags +faststart /out.mp4", cmd)
    }

    @Test
    fun videoConvert_twoPass_returnsChainedCommands() {
        val cmd = FFmpegCommandBuilder.build(
            Request(inputPath = "/in.mp4", outputPath = "/out.mp4", videoCodec = VideoCodec.H264, crf = 23, twoPass = true)
        )
        assert(cmd.contains("&&"))
        assert(cmd.contains("-pass 1"))
        assert(cmd.contains("-pass 2"))
        assert(cmd.contains("-f null /dev/null"))
    }

    @Test
    fun videoConvert_twoPassWithBitrate_usesBitrateInPass2() {
        val cmd = FFmpegCommandBuilder.build(
            Request(inputPath = "/in.mp4", outputPath = "/out.mp4", videoCodec = VideoCodec.H264, bitrateKbps = 8000, twoPass = true)
        )
        assert(cmd.contains("&&"))
        assert(cmd.contains("-b:v 8000k"))
    }

    @Test
    fun videoConvert_scaleAndBitrate_combined() {
        val cmd = FFmpegCommandBuilder.build(
            Request(inputPath = "/in.mp4", outputPath = "/out.mp4", videoCodec = VideoCodec.H264, scale = "1280:720", bitrateKbps = 3000)
        )
        assertEquals(
            "-y -i /in.mp4 -vf scale=1280:720 -c:v libx264 -c:a copy -b:v 3000k -movflags +faststart /out.mp4",
            cmd
        )
    }

    @Test
    fun webmWithVp9AndOpus_usesContainerSafeCodecs() {
        val cmd = FFmpegCommandBuilder.build(
            Request(
                inputPath = "/in.mkv",
                outputPath = "/out.webm",
                videoCodec = VideoCodec.VP9,
                audioCodec = AudioCodec.OPUS
            )
        )
        assertEquals("-y -i /in.mkv -c:v libvpx-vp9 -c:a libopus /out.webm", cmd)
    }

    @Test
    fun copyVideo_isEmittedExplicitly() {
        // Without an explicit -c:v copy FFmpeg re-encodes with the container
        // default, so COPY would silently change the stream.
        val cmd = FFmpegCommandBuilder.build(
            Request(inputPath = "/in.mp4", outputPath = "/out.mp4", videoCodec = VideoCodec.COPY)
        )
        assertEquals("-y -i /in.mp4 -c:v copy -c:a copy -movflags +faststart /out.mp4", cmd)
        assertFalse("COPY must not add filters: $cmd", cmd.contains("-vf"))
    }

    @Test
    fun copyVideo_withReEncodedAudio_keepsVideoUntouched() {
        val cmd = FFmpegCommandBuilder.build(
            Request(
                inputPath = "/in.mkv",
                outputPath = "/out.mp4",
                videoCodec = VideoCodec.COPY,
                audioCodec = AudioCodec.AAC
            )
        )
        assertEquals("-y -i /in.mkv -c:v copy -c:a aac -movflags +faststart /out.mp4", cmd)
    }
}