package com.musadabwe.formatfactory.ui.viewmodel

import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.VideoCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The effective codec is derived state: the UI row, the resolution lock and the
 * conversion request all read it, so its AUTO/COPY behaviour is pinned here.
 */
class ConvertUiStateTest {

    @Test
    fun defaults_toAutoForTheCurrentContainer() {
        val state = ConvertUiState()
        assertTrue(state.videoCodecAuto)
        assertEquals(VideoCodec.H264, state.effectiveVideoCodec)
        assertFalse(state.resolutionLocked)
    }

    @Test
    fun auto_followsTheOutputContainer() {
        assertEquals(VideoCodec.VP9, ConvertUiState(outputFormat = "WEBM").effectiveVideoCodec)
        assertEquals(VideoCodec.H264, ConvertUiState(outputFormat = "MKV").effectiveVideoCodec)
        assertEquals(VideoCodec.H264, ConvertUiState(outputFormat = "AVI").effectiveVideoCodec)
        // A manual pick is ignored while AUTO is on.
        assertEquals(
            VideoCodec.VP9,
            ConvertUiState(outputFormat = "WEBM", videoCodec = VideoCodec.COPY).effectiveVideoCodec
        )
    }

    @Test
    fun auto_isNullWhenNoEncoderFitsTheContainer() {
        val state = ConvertUiState(
            outputFormat = "WEBM",
            availableVideoCodecs = listOf(VideoCodec.H264, VideoCodec.COPY)
        )
        assertNull(state.effectiveVideoCodec)
        assertFalse("null codec is not COPY, so the row stays editable", state.resolutionLocked)
    }

    @Test
    fun manualCodec_overridesAuto() {
        val state = ConvertUiState(videoCodec = VideoCodec.AV1, videoCodecAuto = false)
        assertEquals(VideoCodec.AV1, state.effectiveVideoCodec)
    }

    @Test
    fun copyCodec_locksResolution() {
        val state = ConvertUiState(videoCodec = VideoCodec.COPY, videoCodecAuto = false)
        assertEquals(VideoCodec.COPY, state.effectiveVideoCodec)
        assertTrue(state.resolutionLocked)
    }

    @Test
    fun autoLabel_showsTheEncoderWhenKnown() {
        val map = mapOf(VideoCodec.H264 to "libopenh264")
        assertEquals("AUTO (H.264)", VideoCodec.H264.autoLabel(emptyMap()))
        assertEquals("AUTO (H.264 · LIBOPENH264)", VideoCodec.H264.autoLabel(map))
        assertEquals("AUTO (COPY)", VideoCodec.COPY.autoLabel(map))
    }
}
