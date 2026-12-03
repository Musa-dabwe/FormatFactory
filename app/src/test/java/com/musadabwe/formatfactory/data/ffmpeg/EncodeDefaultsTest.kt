package com.musadabwe.formatfactory.data.ffmpeg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EncodeDefaultsTest {

    @Test
    fun bitrateKbps_usesResolutionBands() {
        assertEquals(12_000, EncodeDefaults.bitrateKbps(1080))
        assertEquals(6_000, EncodeDefaults.bitrateKbps(720))
        assertEquals(3_000, EncodeDefaults.bitrateKbps(480))
        assertEquals(1_500, EncodeDefaults.bitrateKbps(360))
        assertEquals(1_500, EncodeDefaults.bitrateKbps(1))
    }

    @Test
    fun encoderSupportsCrf_onlyForCrfCapableEncoders() {
        assertTrue(EncodeDefaults.encoderSupportsCrf("libx264"))
        assertTrue(EncodeDefaults.encoderSupportsCrf("libx265"))
        assertTrue(EncodeDefaults.encoderSupportsCrf("libvpx-vp9"))
        assertTrue(EncodeDefaults.encoderSupportsCrf("libsvtav1"))
    }

    @Test
    fun encoderSupportsCrf_falseForIgnoringAndHardwareEncoders() {
        // The device's software fallbacks ignore -crf.
        assertFalse(EncodeDefaults.encoderSupportsCrf("libopenh264"))
        assertFalse(EncodeDefaults.encoderSupportsCrf("libkvazaar"))
        assertFalse(EncodeDefaults.encoderSupportsCrf("h264_mediacodec"))
        assertFalse(EncodeDefaults.encoderSupportsCrf(null))
    }
}
