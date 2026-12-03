package com.musadabwe.formatfactory.data.ffmpeg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Re-entry guard and preparing-phase math. The guard is what stops repeated
 * CONVERT NOW presses from spawning duplicate multi-GB cache copies.
 */
class FfJobStateTest {

    @Test
    fun idleAndTerminalStatesAllowNewConversion() {
        val terminal = listOf(
            FfJobState.Idle,
            FfJobState.Completed("/cache/out.mp4"),
            FfJobState.Failed("boom"),
            FfJobState.Cancelled
        )
        terminal.forEach { state ->
            assertTrue(FfJobState.canStartConversion(state, copyInFlight = false))
            assertFalse(FfJobState.isBusy(state))
        }
    }

    @Test
    fun preparingOrRunningBlocksReEntry() {
        val busy = listOf(
            FfJobState.Preparing(0L, 11_000_000_000L),
            FfJobState.Preparing(5_000_000_000L, null),
            FfJobState.Running(progress = 0f),
            FfJobState.Running(progress = 0.9f, stage = "CONVERTING")
        )
        busy.forEach { state ->
            assertFalse(FfJobState.canStartConversion(state, copyInFlight = false))
            assertTrue(FfJobState.isBusy(state))
        }
    }

    @Test
    fun inFlightCopyBlocksEvenIfObservedStateLooksIdle() {
        // Another screen's job can overwrite the observed state mid-copy; the
        // live staging coroutine must still block a second copy.
        assertFalse(FfJobState.canStartConversion(FfJobState.Idle, copyInFlight = true))
        assertFalse(FfJobState.canStartConversion(FfJobState.Completed("x"), copyInFlight = true))
    }

    @Test
    fun preparingProgressTracksBytesCopied() {
        val start = FfJobState.Preparing(bytesCopied = 0L, totalBytes = 1000L)
        val mid = FfJobState.Preparing(bytesCopied = 250L, totalBytes = 1000L)
        val done = FfJobState.Preparing(bytesCopied = 1000L, totalBytes = 1000L)

        assertEquals(0f, start.progress, 0f)
        assertEquals(0.25f, mid.progress, 0.0001f)
        assertEquals(1f, done.progress, 0f)
        assertFalse(start.indeterminate)
        assertFalse(mid.indeterminate)
        assertFalse(done.indeterminate)
    }

    @Test
    fun preparingWithUnknownSizeIsIndeterminate() {
        listOf(null, 0L, -5L).forEach { total ->
            val state = FfJobState.Preparing(bytesCopied = 123L, totalBytes = total)
            assertTrue(state.indeterminate)
            assertEquals(0f, state.progress, 0f)
        }
    }
}
