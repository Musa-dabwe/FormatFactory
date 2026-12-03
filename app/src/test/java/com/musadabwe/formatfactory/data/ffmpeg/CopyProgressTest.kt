package com.musadabwe.formatfactory.data.ffmpeg

import org.junit.Assert.assertEquals
import org.junit.Test

class CopyProgressTest {

    private val gb = 1024L * 1024L * 1024L

    @Test
    fun fractionOfKnownTotal() {
        assertEquals(0.5f, CopyProgress.fraction(5_500_000_000L, 11_000_000_000L), 0.0001f)
        assertEquals(0f, CopyProgress.fraction(0L, 11 * gb), 0f)
        assertEquals(1f, CopyProgress.fraction(11 * gb, 11 * gb), 0f)
    }

    @Test
    fun fractionClampsOvershootAndNegative() {
        // Provider size can be stale; the bar must never exceed 100% or go negative.
        assertEquals(1f, CopyProgress.fraction(12 * gb, 11 * gb), 0f)
        assertEquals(0f, CopyProgress.fraction(-5L, 11 * gb), 0f)
    }

    @Test
    fun unknownOrInvalidTotalIsZeroNotCrash() {
        listOf(null, 0L, -11L).forEach { total ->
            assertEquals(0f, CopyProgress.fraction(5 * gb, total), 0f)
        }
    }

    @Test
    fun formatsBytesAcrossUnits() {
        assertEquals("0 B", CopyProgress.formatBytes(0L))
        assertEquals("512 B", CopyProgress.formatBytes(512L))
        assertEquals("1 KB", CopyProgress.formatBytes(1024L))
        assertEquals("1023 KB", CopyProgress.formatBytes(1023L * 1024L))
        assertEquals("1 MB", CopyProgress.formatBytes(1024L * 1024L))
        assertEquals("860 MB", CopyProgress.formatBytes(860L * 1024L * 1024L))
        assertEquals("1.0 GB", CopyProgress.formatBytes(gb))
        assertEquals("11.0 GB", CopyProgress.formatBytes(11 * gb))
        assertEquals("1.0 TB", CopyProgress.formatBytes(1024L * gb))
        assertEquals("0 B", CopyProgress.formatBytes(-7L))
    }

    @Test
    fun readoutShowsCopiedOverTotal() {
        assertEquals("1.0 GB / 11.0 GB", CopyProgress.readout(gb, 11 * gb))
        assertEquals("0 B / 11.0 GB", CopyProgress.readout(0L, 11 * gb))
    }

    @Test
    fun readoutWithoutTotalShowsCopiedOnly() {
        assertEquals("1.0 GB COPIED", CopyProgress.readout(gb, null))
        assertEquals("0 B COPIED", CopyProgress.readout(0L, null))
        assertEquals("5 MB COPIED", CopyProgress.readout(5L * 1024L * 1024L, 0L))
    }
}
