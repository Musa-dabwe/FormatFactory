package com.musadabwe.formatfactory.data.ffmpeg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FFmpegResultLogTest {

    @Test
    fun shortOutputUnchanged() {
        assertEquals("hello", FFmpegResultLog.truncateForLog("hello"))
        assertEquals("hello", FFmpegResultLog.truncateForLog("hello", keepTail = true))
        assertEquals("hello", FFmpegResultLog.truncateForLog("  hello  "))
    }

    @Test
    fun exactlyAtLimitUnchanged() {
        val atLimit = "a".repeat(10)
        assertEquals(atLimit, FFmpegResultLog.truncateForLog(atLimit, limit = 10))
        assertEquals(atLimit, FFmpegResultLog.truncateForLog(atLimit, limit = 10, keepTail = true))
    }

    @Test
    fun longSuccessKeepsHeadAndAppendsMarker() {
        // keepTail = false is the success/cancelled path.
        val raw = "0123456789ABCDEFGHIJ"
        assertEquals(
            "0123456789...[truncated]",
            FFmpegResultLog.truncateForLog(raw, limit = 10)
        )
        assertEquals(
            "0123456789...[truncated]",
            FFmpegResultLog.truncateForLog(raw, limit = 10, keepTail = false)
        )
    }

    @Test
    fun longFailureKeepsTailAndPrefixesMarker() {
        // keepTail = true is the failed-session-output path.
        val raw = "0123456789ABCDEFGHIJ"
        assertEquals(
            "...[truncated] ABCDEFGHIJ",
            FFmpegResultLog.truncateForLog(raw, limit = 10, keepTail = true)
        )
    }

    @Test
    fun longFailureTailContainsErrorAtEndAndDropsBanner() {
        val banner = "ffmpeg version n6.1.6 configuration: --enable-gpl " +
            "--enable-libx264 --disable-doc --disable-ffplay "
        val error = "Error: Invalid argument\nConversion failed!"
        val raw = banner.repeat(40) + error

        val failed = FFmpegResultLog.truncateForLog(raw, limit = 120)
        // Default (head) behaviour would be all banner...
        assertTrue(failed.startsWith("ffmpeg version"))
        assertFalse(failed.contains("Conversion failed!"))

        val failedTail = FFmpegResultLog.truncateForLog(raw, limit = 120, keepTail = true)
        assertTrue(failedTail.startsWith("...[truncated] "))
        assertTrue(failedTail.contains("Error: Invalid argument"))
        assertTrue(failedTail.contains("Conversion failed!"))
        assertFalse(failedTail.startsWith("...[truncated] ffmpeg version"))
        assertTrue(failedTail.endsWith("Conversion failed!"))
    }

    @Test
    fun defaultLimitKeeps1200CharsPlusMarker() {
        val raw = "b".repeat(2000) + "z".repeat(10)

        val head = FFmpegResultLog.truncateForLog(raw)
        assertEquals("b".repeat(1200) + "...[truncated]", head)

        val tail = FFmpegResultLog.truncateForLog(raw, keepTail = true)
        assertEquals("...[truncated] " + "b".repeat(1190) + "z".repeat(10), tail)
    }

    @Test
    fun newlinesFlattenedToPipeSeparator() {
        assertEquals(
            "line1 | line2 | line3 | line4",
            FFmpegResultLog.truncateForLog("line1\nline2\r\nline3\rline4")
        )
        assertEquals(
            "line1 | line2 | line3 | line4",
            FFmpegResultLog.truncateForLog("line1\nline2\r\nline3\rline4", keepTail = true)
        )
    }

    @Test
    fun nullAndBlankReturnEmptyString() {
        assertEquals("", FFmpegResultLog.truncateForLog(null))
        assertEquals("", FFmpegResultLog.truncateForLog(null, keepTail = true))
        assertEquals("", FFmpegResultLog.truncateForLog(""))
        assertEquals("", FFmpegResultLog.truncateForLog("   "))
        assertEquals("", FFmpegResultLog.truncateForLog(" \n\r\n "))
        assertEquals("", FFmpegResultLog.truncateForLog(" \n ", keepTail = true))
    }
}
