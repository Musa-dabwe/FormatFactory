package com.musadabwe.formatfactory.data.ffmpeg

import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.AudioCodec
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.VideoCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContainerPolicyTest {

    @Test
    fun webm_excludesH264_includesVp9() {
        val allowed = ContainerPolicy.allowedVideo("WEBM")
        assertFalse("H.264 is not legal in WEBM: $allowed", allowed.contains(VideoCodec.H264))
        assertTrue("VP9 must be legal in WEBM: $allowed", allowed.contains(VideoCodec.VP9))
        assertFalse("COPY is never part of the ordered list: $allowed", allowed.contains(VideoCodec.COPY))
    }

    @Test
    fun mp4_prefersH264() {
        assertEquals(
            VideoCodec.H264,
            ContainerPolicy.autoVideo("MP4", listOf(VideoCodec.H264, VideoCodec.H265, VideoCodec.VP9))
        )
        assertEquals(VideoCodec.H264, ContainerPolicy.allowedVideo("MP4").first())
    }

    @Test
    fun autoVideo_webm_picksVp9() {
        assertEquals(
            VideoCodec.VP9,
            ContainerPolicy.autoVideo("WEBM", listOf(VideoCodec.H264, VideoCodec.VP9))
        )
    }

    @Test
    fun autoVideo_webm_withOnlyH264_isNull() {
        assertNull(ContainerPolicy.autoVideo("WEBM", listOf(VideoCodec.H264)))
    }

    @Test
    fun autoVideo_usesPolicyOrderNotAvailableOrder() {
        assertEquals(
            VideoCodec.H264,
            ContainerPolicy.autoVideo("MP4", listOf(VideoCodec.VP9, VideoCodec.H264))
        )
    }

    @Test
    fun autoVideo_neverReturnsCopy() {
        for (container in listOf("MP4", "MOV", "MKV", "WEBM", "AVI", "XYZ")) {
            val auto = ContainerPolicy.autoVideo(container, listOf(VideoCodec.COPY))
            assertNull("$container must not auto-select COPY", auto)
        }
    }

    @Test
    fun isSupported_webm_rejectsH264() {
        assertFalse(ContainerPolicy.isSupported("WEBM", VideoCodec.H264, null))
        assertFalse(ContainerPolicy.isSupported("WEBM", VideoCodec.H264, AudioCodec.OPUS))
    }

    @Test
    fun isSupported_webm_acceptsVp9WithOpusOrVorbis() {
        assertTrue(ContainerPolicy.isSupported("WEBM", VideoCodec.VP9, AudioCodec.OPUS))
        assertTrue(ContainerPolicy.isSupported("WEBM", VideoCodec.VP9, AudioCodec.VORBIS))
        assertTrue(ContainerPolicy.isSupported("WEBM", VideoCodec.AV1, AudioCodec.OPUS))
    }

    @Test
    fun isSupported_webm_rejectsAac() {
        assertFalse(ContainerPolicy.isSupported("WEBM", VideoCodec.VP9, AudioCodec.AAC))
    }

    @Test
    fun isSupported_mp4_acceptsCopyVideo() {
        assertTrue(ContainerPolicy.isSupported("MP4", VideoCodec.COPY, AudioCodec.AAC))
        assertTrue(ContainerPolicy.isSupported("MP4", VideoCodec.COPY, null))
    }

    @Test
    fun isSupported_rejectsOpusInMp4() {
        assertFalse(ContainerPolicy.isSupported("MP4", VideoCodec.H264, AudioCodec.OPUS))
    }

    @Test
    fun allowedAudio_mp4_excludesOpus() {
        val allowed = ContainerPolicy.allowedAudio("MP4")
        assertFalse("Opus is not legal in MP4: $allowed", allowed.contains(AudioCodec.OPUS))
        assertEquals(AudioCodec.AAC, allowed.first())
    }

    @Test
    fun unknownContainer_behavesLikeMp4() {
        assertEquals(ContainerPolicy.allowedVideo("MP4"), ContainerPolicy.allowedVideo("XYZ"))
        assertEquals(ContainerPolicy.allowedAudio("MP4"), ContainerPolicy.allowedAudio("XYZ"))
        assertEquals(
            VideoCodec.H264,
            ContainerPolicy.autoVideo("XYZ", listOf(VideoCodec.VP9, VideoCodec.H264))
        )
        assertFalse(ContainerPolicy.isSupported("XYZ", VideoCodec.VP9, AudioCodec.AAC))
    }

    @Test
    fun containerNames_areCaseInsensitive() {
        assertEquals(ContainerPolicy.allowedVideo("WEBM"), ContainerPolicy.allowedVideo("webm"))
        assertEquals(ContainerPolicy.allowedAudio("Mkv"), ContainerPolicy.allowedAudio("MKV"))
    }

    @Test
    fun audioForConversion_copiesWhenSourceIsAllowed() {
        // AAC in MP4: no re-encode needed, null means `-c:a copy`.
        assertNull(ContainerPolicy.audioForConversion("MP4", "aac"))
        assertNull(ContainerPolicy.audioForConversion("MP4", "mp3"))
        assertNull(ContainerPolicy.audioForConversion("WEBM", "opus"))
    }

    @Test
    fun audioForConversion_reEncodesWhenSourceIsNotAllowed() {
        // The Opus-in-MP4 bug: re-encode to the container default instead.
        assertEquals(AudioCodec.AAC, ContainerPolicy.audioForConversion("MP4", "opus"))
        assertEquals(AudioCodec.AAC, ContainerPolicy.audioForConversion("MP4", "vorbis"))
        assertEquals(AudioCodec.OPUS, ContainerPolicy.audioForConversion("WEBM", "aac"))
        assertEquals(AudioCodec.MP3, ContainerPolicy.audioForConversion("AVI", "aac"))
        assertEquals(AudioCodec.AAC, ContainerPolicy.audioForConversion("MOV", "opus"))
    }

    @Test
    fun audioForConversion_reEncodesWhenSourceIsUnknown() {
        assertEquals(AudioCodec.AAC, ContainerPolicy.audioForConversion("MP4", null))
        assertEquals(AudioCodec.AAC, ContainerPolicy.audioForConversion("MP4", "mystery"))
    }

    @Test
    fun copyBlockReason_blocksCodecTheContainerCannotCarry() {
        val reason = ContainerPolicy.copyBlockReason("WEBM", "h264")
        assertEquals("ERROR: COPY NOT SUPPORTED FOR H264 IN WEBM", reason)
        assertEquals(
            "ERROR: COPY NOT SUPPORTED FOR VP9 IN MOV",
            ContainerPolicy.copyBlockReason("MOV", "vp9")
        )
    }

    @Test
    fun copyBlockReason_allowsMatchingContainerAndSource() {
        assertNull(ContainerPolicy.copyBlockReason("WEBM", "vp9"))
        assertNull(ContainerPolicy.copyBlockReason("MP4", "h264"))
        assertNull(ContainerPolicy.copyBlockReason("MKV", "av1"))
        assertNull(ContainerPolicy.copyBlockReason("AVI", "h264"))
    }

    @Test
    fun copyBlockReason_blocksUnknownSourceCodec() {
        assertEquals(
            "ERROR: COPY NOT SUPPORTED FOR SOURCE CODEC IN WEBM",
            ContainerPolicy.copyBlockReason("WEBM", null)
        )
        assertEquals(
            "ERROR: COPY NOT SUPPORTED FOR SOURCE CODEC IN MP4",
            ContainerPolicy.copyBlockReason("MP4", "mystery")
        )
    }

    @Test
    fun canCopyVideo_onlyForAllowedSourceCodecs() {
        assertTrue(ContainerPolicy.canCopyVideo("WEBM", "vp9"))
        assertTrue(ContainerPolicy.canCopyVideo("MP4", "h264"))
        assertTrue(ContainerPolicy.canCopyVideo("MKV", "hevc"))
        assertFalse(ContainerPolicy.canCopyVideo("WEBM", "h264"))
        assertFalse(ContainerPolicy.canCopyVideo("MOV", "vp9"))
        assertFalse(ContainerPolicy.canCopyVideo("MP4", null))
    }

    @Test
    fun codecNameMapping_handlesFfprobeNames() {
        assertEquals(VideoCodec.H264, ContainerPolicy.videoCodecForName("h264"))
        assertEquals(VideoCodec.H264, ContainerPolicy.videoCodecForName("avc1"))
        assertEquals(VideoCodec.H265, ContainerPolicy.videoCodecForName("hevc"))
        assertEquals(VideoCodec.VP9, ContainerPolicy.videoCodecForName("vp9"))
        assertEquals(VideoCodec.AV1, ContainerPolicy.videoCodecForName("av1"))
        assertNull(ContainerPolicy.videoCodecForName("mpeg4"))

        assertEquals(AudioCodec.AAC, ContainerPolicy.audioCodecForName("aac"))
        assertEquals(AudioCodec.MP3, ContainerPolicy.audioCodecForName("mp3"))
        assertEquals(AudioCodec.OPUS, ContainerPolicy.audioCodecForName("opus"))
        assertEquals(AudioCodec.VORBIS, ContainerPolicy.audioCodecForName("vorbis"))
        assertEquals(AudioCodec.FLAC, ContainerPolicy.audioCodecForName("flac"))
        assertEquals(AudioCodec.WAV, ContainerPolicy.audioCodecForName("pcm_s16le"))
        assertNull(ContainerPolicy.audioCodecForName(""))
    }

    @Test
    fun autoAudio_returnsFirstAllowed() {
        assertEquals(AudioCodec.AAC, ContainerPolicy.autoAudio("MP4"))
        assertEquals(AudioCodec.OPUS, ContainerPolicy.autoAudio("WEBM"))
        assertEquals(AudioCodec.MP3, ContainerPolicy.autoAudio("AVI"))
        assertEquals(AudioCodec.AAC, ContainerPolicy.autoAudio("XYZ"))
        // Policy order decides, not the order of the available list.
        assertEquals(AudioCodec.AAC, ContainerPolicy.autoAudio("MOV", listOf(AudioCodec.MP3, AudioCodec.AAC)))
        assertEquals(AudioCodec.AAC, ContainerPolicy.autoAudio("MKV", listOf(AudioCodec.MP3, AudioCodec.AAC)))
        assertNull(ContainerPolicy.autoAudio("MOV", listOf(AudioCodec.OPUS)))
    }
}
