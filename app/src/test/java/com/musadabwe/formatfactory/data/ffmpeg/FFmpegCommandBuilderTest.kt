package com.musadabwe.formatfactory.data.ffmpeg

import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.AudioCodec
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.Request
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.VideoCodec
import org.junit.Assert.assertEquals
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
}