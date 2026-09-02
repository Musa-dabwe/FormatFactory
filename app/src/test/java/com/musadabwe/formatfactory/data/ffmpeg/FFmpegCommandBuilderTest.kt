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
}