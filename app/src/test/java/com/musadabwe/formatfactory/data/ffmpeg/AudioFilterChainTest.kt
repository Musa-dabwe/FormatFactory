package com.musadabwe.formatfactory.data.ffmpeg

import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.AudioCodec
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.AudioFilterSet
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AudioFilterChainTest {

    @Test
    fun emptySet_returnsNull() {
        assertNull(FFmpegCommandBuilder.buildAudioFilterChain(AudioFilterSet(), 44100))
    }

    @Test
    fun volumeOnly_emitsVolumeDb() {
        val chain = FFmpegCommandBuilder.buildAudioFilterChain(
            AudioFilterSet(volumeDb = 3f),
            44100
        )
        assertEquals("volume=3dB", chain)
    }

    @Test
    fun volumeNegative_emitsVolumeDb() {
        val chain = FFmpegCommandBuilder.buildAudioFilterChain(
            AudioFilterSet(volumeDb = -5f),
            44100
        )
        assertEquals("volume=-5dB", chain)
    }

    @Test
    fun normalizeAndNoise_emitFilters() {
        val chain = FFmpegCommandBuilder.buildAudioFilterChain(
            AudioFilterSet(normalize = true, noiseReduce = true),
            44100
        )
        assertEquals("anlmdn,loudnorm,aresample=44100", chain)
    }

    @Test
    fun normalizeOnly_endsWithSelectedRateResample() {
        val chain = FFmpegCommandBuilder.buildAudioFilterChain(
            AudioFilterSet(normalize = true),
            48000
        )
        assertEquals("loudnorm,aresample=48000", chain)
    }

    @Test
    fun pitchAndNormalize_emitsPitchBeforeLoudnormAndSingleFinalResample() {
        val chain = FFmpegCommandBuilder.buildAudioFilterChain(
            AudioFilterSet(normalize = true, pitchSemitones = 7),
            48000
        )
        assertEquals("asetrate=48000*2^(7/12),loudnorm,aresample=48000", chain)
    }

    @Test
    fun tempo_emitsAtempo() {
        val chain = FFmpegCommandBuilder.buildAudioFilterChain(
            AudioFilterSet(tempo = 1.5f),
            44100
        )
        assertEquals("atempo=1.5", chain)
    }

    @Test
    fun pitch_usesSelectedSampleRate_44100() {
        val chain = FFmpegCommandBuilder.buildAudioFilterChain(
            AudioFilterSet(pitchSemitones = 12),
            44100
        )
        assertEquals("asetrate=44100*2^(12/12),aresample=44100", chain)
    }

    @Test
    fun pitch_usesSelectedSampleRate_48000() {
        val chain = FFmpegCommandBuilder.buildAudioFilterChain(
            AudioFilterSet(pitchSemitones = -12),
            48000
        )
        assertEquals("asetrate=48000*2^(-12/12),aresample=48000", chain)
    }

    @Test
    fun fullChain_usesCorrectOrdering() {
        val chain = FFmpegCommandBuilder.buildAudioFilterChain(
            AudioFilterSet(
                volumeDb = 3f,
                normalize = true,
                noiseReduce = true,
                tempo = 1.5f,
                pitchSemitones = 12,
                eqGainsDb = listOf(3f, 0f, -2f, 0f, 0f, 0f, 0f, 5f)
            ),
            48000
        )
        assertEquals(
            "anlmdn," +
                "equalizer=f=60:t=q:w=1:g=3," +
                "equalizer=f=1000:t=q:w=1:g=-2," +
                "equalizer=f=20000:t=q:w=1:g=5," +
                "volume=3dB,atempo=1.5," +
                "asetrate=48000*2^(12/12),loudnorm,aresample=48000",
            chain
        )
    }

    @Test
    fun eq_emitsOnlyNonZeroBandsInOrder() {
        val chain = FFmpegCommandBuilder.buildAudioFilterChain(
            AudioFilterSet(eqGainsDb = listOf(0f, 0f, -2f, 4f, 0f, 0f, 0f, 6f)),
            44100
        )
        assertEquals(
            "equalizer=f=1000:t=q:w=1:g=-2," +
                "equalizer=f=4000:t=q:w=1:g=4," +
                "equalizer=f=20000:t=q:w=1:g=6",
            chain
        )
    }

    @Test
    fun emptyFilterSetInRequest_commandOmitsAf() {
        val cmd = FFmpegCommandBuilder.build(
            Request(
                inputPath = "/in.mp4",
                outputPath = "/out.mp3",
                audioCodec = AudioCodec.MP3,
                audioFilterSet = AudioFilterSet()
            )
        )
        assertFalse("empty filter set must omit -af", cmd.contains("-af"))
    }

    @Test
    fun activeFilterSetInRequest_emitsAfChain() {
        val cmd = FFmpegCommandBuilder.build(
            Request(
                inputPath = "/in.mp4",
                outputPath = "/out.mp3",
                audioCodec = AudioCodec.MP3,
                audioFilterSet = AudioFilterSet(volumeDb = 3f),
                audioSampleRate = 44100
            )
        )
        assertEquals("-y -i /in.mp4 -c:a libmp3lame -vn -af volume=3dB /out.mp3", cmd)
    }
}
