package com.musadabwe.formatfactory.data.ffmpeg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressEstimatorTest {

    private fun sample(
        timeMs: Double,
        speed: Double = 0.0,
        elapsedMs: Long = 10_000L,
        totalDurationSec: Double? = 60.0
    ) = ProgressEstimator.Sample(timeMs, speed, elapsedMs, totalDurationSec)

    @Test
    fun statisticsTimeIsMillisecondsNotSeconds() {
        val estimate = ProgressEstimator.estimate(sample(timeMs = 30_000.0, speed = 1.0, elapsedMs = 30_000L))

        // 30,000 ms of a 60 s source is exactly half, not 500x over.
        assertEquals(0.5f, estimate.progress, 0.0001f)
        assertEquals(30L, estimate.etaSeconds)
        assertFalse(estimate.indeterminate)
    }

    @Test
    fun positiveSpeedDrivesEta() {
        val estimate = ProgressEstimator.estimate(
            sample(timeMs = 5_000.0, speed = 2.0, elapsedMs = 2_500L, totalDurationSec = 25.0)
        )

        assertEquals(0.2f, estimate.progress, 0.0001f)
        assertEquals(10L, estimate.etaSeconds) // 20 s remaining / 2x
    }

    @Test
    fun zeroSpeedFallsBackToElapsedTimeExtrapolation() {
        val estimate = ProgressEstimator.estimate(sample(timeMs = 10_000.0, speed = 0.0, elapsedMs = 20_000L))

        assertEquals(1f / 6f, estimate.progress, 0.0001f)
        // 10 s of media in 20 s wall => 0.5x, 50 s remaining => 100 s.
        assertEquals(100L, estimate.etaSeconds)
    }

    @Test
    fun earlyStatsWithZeroSpeedHaveNoEta() {
        val estimate = ProgressEstimator.estimate(sample(timeMs = 100.0, speed = 0.0, elapsedMs = 200L))

        assertTrue(estimate.progress > 0f)
        assertNull(estimate.etaSeconds)
        assertFalse(estimate.indeterminate)
    }

    @Test
    fun missingOrInvalidDurationIsIndeterminate() {
        listOf(null, 0.0, -5.0, Double.NaN, Double.POSITIVE_INFINITY).forEach { total ->
            val estimate = ProgressEstimator.estimate(sample(timeMs = 10_000.0, speed = 4.0, totalDurationSec = total))

            assertEquals(0f, estimate.progress, 0f)
            assertNull(estimate.etaSeconds)
            assertTrue(estimate.indeterminate)
        }
    }

    @Test
    fun clampsProgressAndNeverEmitsInvalidEta() {
        val overshoot = ProgressEstimator.estimate(sample(timeMs = 120_000.0, speed = 1.0))
        assertEquals(1f, overshoot.progress, 0f)
        assertEquals(0L, overshoot.etaSeconds)

        val negativeTime = ProgressEstimator.estimate(sample(timeMs = -1.0, speed = Double.NaN))
        assertEquals(0f, negativeTime.progress, 0f)
        assertNull(negativeTime.etaSeconds)

        val nanTime = ProgressEstimator.estimate(sample(timeMs = Double.NaN, speed = Double.NaN))
        assertEquals(0f, nanTime.progress, 0f)
        assertNull(nanTime.etaSeconds)

        val infiniteSpeed = ProgressEstimator.estimate(sample(timeMs = 2_000.0, speed = Double.POSITIVE_INFINITY))
        // Infinite speed is ignored; the elapsed-time fallback yields 58 / (2/10) = 290 s.
        assertEquals(290L, infiniteSpeed.etaSeconds)
    }

    @Test
    fun absurdlyLongEstimateIsWithheld() {
        val estimate = ProgressEstimator.estimate(
            sample(timeMs = 500.0, speed = 0.00001, elapsedMs = 1_000L, totalDurationSec = 10_000.0)
        )

        assertNull(estimate.etaSeconds)
        assertFalse(estimate.indeterminate)
    }

    @Test
    fun shortAndLongJobsBothStaySensible() {
        val short = ProgressEstimator.estimate(
            sample(timeMs = 2_000.0, speed = 4.0, elapsedMs = 500L, totalDurationSec = 5.0)
        )
        assertEquals(0.4f, short.progress, 0.0001f)
        assertEquals(1L, short.etaSeconds)

        val long = ProgressEstimator.estimate(
            sample(timeMs = 40_000.0, speed = 0.5, elapsedMs = 80_000L, totalDurationSec = 160.0)
        )
        assertEquals(0.25f, long.progress, 0.0001f)
        assertEquals(240L, long.etaSeconds)
    }

    @Test
    fun formatsRemainingTimeText() {
        assertEquals("ESTIMATING...", ProgressEstimator.formatRemainingTime(null))
        assertEquals("FINISHING...", ProgressEstimator.formatRemainingTime(0L))
        assertEquals("ABOUT 5s LEFT", ProgressEstimator.formatRemainingTime(5L))
        assertEquals("ABOUT 1m 0s LEFT", ProgressEstimator.formatRemainingTime(60L))
        assertEquals("ABOUT 2m 40s LEFT", ProgressEstimator.formatRemainingTime(160L))
    }
}
