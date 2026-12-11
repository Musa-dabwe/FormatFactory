package com.musadabwe.formatfactory.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class SliderProgressTest {

    @Test
    fun continuousProgress_isClampedButNotQuantized() {
        assertEquals(0.373f, snapSliderProgress(0.373f, steps = 0), 0f)
        assertEquals(0f, snapSliderProgress(-0.1f, steps = 0), 0f)
        assertEquals(1f, snapSliderProgress(1.1f, steps = 0), 0f)
    }

    @Test
    fun twentyFivePositionGrid_snapsToNearestTwentyFourth() {
        assertEquals(0.25f, snapSliderProgress(0.26f, steps = 23), 0f)
        assertEquals(7f / 24f, snapSliderProgress(0.28f, steps = 23), 0f)
    }

    @Test
    fun sevenPositionGrid_snapsToNearestSixth() {
        assertEquals(1f / 6f, snapSliderProgress(0.24f, steps = 5), 0f)
        assertEquals(2f / 6f, snapSliderProgress(0.26f, steps = 5), 0f)
    }

    @Test
    fun discreteProgress_snapsTiesToTheHigherDetent() {
        assertEquals(0.5f, snapSliderProgress(0.25f, steps = 1), 0f)
        assertEquals(1f, snapSliderProgress(0.75f, steps = 1), 0f)
    }

    @Test
    fun discreteProgress_keepsEndpointsAndExactDetents() {
        assertEquals(0f, snapSliderProgress(0f, steps = 23), 0f)
        assertEquals(0.5f, snapSliderProgress(0.5f, steps = 23), 0f)
        assertEquals(1f, snapSliderProgress(1f, steps = 23), 0f)
    }

    @Test
    fun discreteProgress_clampsBeforeSnapping() {
        assertEquals(0f, snapSliderProgress(-0.1f, steps = 23), 0f)
        assertEquals(1f, snapSliderProgress(1.1f, steps = 23), 0f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeSteps_areRejected() {
        snapSliderProgress(0.5f, steps = -1)
    }
}
