package com.musadabwe.formatfactory.data.ffmpeg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimecodeTest {

    @Test
    fun parsesHmsAndSeconds() {
        assertEquals(90.0, Timecode.parse("01:30"))
        assertEquals(90.5, Timecode.parse("01:30.5"))
        assertEquals(3723.0, Timecode.parse("01:02:03"))
        assertEquals(60.0, Timecode.parse("60"))
    }

    @Test
    fun formatsBackToColonClock() {
        assertEquals("00:05:00.0", Timecode.format(300.0))
        assertEquals("00:01:30.5", Timecode.format(90.5))
        assertEquals("01:02:03.0", Timecode.format(3723.0))
    }

    @Test
    fun formatsWholeSecondClock() {
        assertEquals("00:00:00", Timecode.formatClock(0.0))
        assertEquals("00:05:00", Timecode.formatClock(300.9))
        assertEquals("01:02:03", Timecode.formatClock(3723.0))
        assertEquals("00:00:00", Timecode.formatClock(-4.0))
    }

    @Test
    fun rejectsGarbage() {
        assertNull(Timecode.parse(""))
        assertNull(Timecode.parse("abc"))
        assertNull(Timecode.parse("12:xx"))
    }
}