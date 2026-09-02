package com.musadabwe.formatfactory.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamProbeTest {

    private fun video(codec: String, w: Long, h: Long) =
        StreamInfo(type = "video", codec = codec, width = w, height = h, sampleRate = null, channels = null)

    private fun audio(codec: String, rate: Long, ch: Long) =
        StreamInfo(type = "audio", codec = codec, width = null, height = null, sampleRate = rate, channels = ch)

    @Test
    fun sameParams_singleStream_exactMatchIsTrue() {
        val a = video("h264", 1920, 1080)
        val b = video("h264", 1920, 1080)
        assertTrue(StreamProbe.sameParamsStreams(listOf(a, b)))
    }

    @Test
    fun sameParams_anyParamMismatchIsFalse() {
        assertFalse(StreamProbe.sameParamsStreams(listOf(video("h264", 1920, 1080), video("h265", 1920, 1080))))
        assertFalse(StreamProbe.sameParamsStreams(listOf(video("h264", 1920, 1080), video("h264", 1280, 720))))
    }

    @Test
    fun sameParams_anyNullIsFalse() {
        assertFalse(StreamProbe.sameParamsStreams(listOf(video("h264", 1920, 1080), null)))
    }

    @Test
    fun sameParams_allNullIsTrue() {
        assertTrue(StreamProbe.sameParamsStreams(listOf(null, null)))
    }

    @Test
    fun sameParams_emptyOrSingleIsFalse() {
        assertFalse(StreamProbe.sameParamsStreams(emptyList()))
        assertFalse(StreamProbe.sameParamsStreams(listOf(video("h264", 1920, 1080))))
    }

    @Test
    fun sameParams_fullProbeResult_comparesBothSides() {
        val r1 = ProbeResult(video = video("h264", 1920, 1080), audio = audio("aac", 44100, 2))
        val r2 = ProbeResult(video = video("h264", 1920, 1080), audio = audio("aac", 44100, 2))
        assertTrue(StreamProbe.sameParams(listOf(r1, r2)))
        assertFalse(StreamProbe.sameParams(listOf(r1, r2.copy(audio = audio("aac", 48000, 2)))))
    }

    @Test
    fun sameParams_audioOnlyFiles_matchOnAudioSideOnly() {
        val r1 = ProbeResult(video = null, audio = audio("mp3", 44100, 2))
        val r2 = ProbeResult(video = null, audio = audio("mp3", 44100, 2))
        assertTrue(StreamProbe.sameParams(listOf(r1, r2)))
    }

    @Test
    fun sameParams_ignoresMetadataOnlyDifferences() {
        val r1 = ProbeResult(
            video = video("h264", 1920, 1080), audio = audio("aac", 48000, 2),
            format = "mov,mp4,m4a,3gp,3g2,mj2", bitrate = "1000000", durationSec = 10.0
        )
        val r2 = ProbeResult(video = video("h264", 1920, 1080), audio = audio("aac", 48000, 2))
        assertTrue(StreamProbe.sameParams(listOf(r1, r2)))
    }

    @Test
    fun probeResult_defaults_areNull() {
        val r = ProbeResult(video = video("h264", 1920, 1080), audio = audio("aac", 48000, 2))
        assertEquals(null, r.format)
        assertEquals(null, r.bitrate)
        assertEquals(null, r.durationSec)
    }
}