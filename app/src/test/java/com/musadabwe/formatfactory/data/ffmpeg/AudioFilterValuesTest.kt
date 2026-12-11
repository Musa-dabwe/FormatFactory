package com.musadabwe.formatfactory.data.ffmpeg

import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.AudioFilterSet
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioFilterValuesTest {

    @Test
    fun volume_roundsContinuousSliderToWholeDb() {
        assertEquals(-4f, AudioFilterValues.snapDb(-4.2666664f), 0f)
    }

    @Test
    fun volume_clampsToTwelveDb() {
        assertEquals(12f, AudioFilterValues.snapDb(20f), 0f)
        assertEquals(-12f, AudioFilterValues.snapDb(-20f), 0f)
    }

    @Test
    fun decibelGrid_roundsHalvesToNearestWholeDb() {
        assertEquals(0f, AudioFilterValues.snapDb(-0.5f), 0f)
        assertEquals(1f, AudioFilterValues.snapDb(0.5f), 0f)
        assertEquals(-1f, AudioFilterValues.snapDb(-1.5f), 0f)
    }

    @Test
    fun equalizerBand_roundsToWholeDb() {
        assertEquals(10f, AudioFilterValues.snapDb(10.4f), 0f)
        assertEquals(11f, AudioFilterValues.snapDb(11.026667f), 0f)
        assertEquals(-4f, AudioFilterValues.snapDb(-4.1086666f), 0f)
    }

    @Test
    fun tempo_snapsToQuarterSteps() {
        assertEquals(0.75f, AudioFilterValues.snapTempo(0.8433336f), 0f)
        assertEquals(1f, AudioFilterValues.snapTempo(0.9f), 0f)
    }

    @Test
    fun tempo_snapsTiesToTheHigherStop() {
        assertEquals(0.75f, AudioFilterValues.snapTempo(0.625f), 0f)
        assertEquals(1.5f, AudioFilterValues.snapTempo(1.375f), 0f)
    }

    @Test
    fun tempo_keepsExactQuarterStops() {
        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { stop ->
            assertEquals(stop, AudioFilterValues.snapTempo(stop), 0f)
        }
    }

    @Test
    fun tempo_clampsToAtempoRange() {
        assertEquals(0.5f, AudioFilterValues.snapTempo(0.1f), 0f)
        assertEquals(2f, AudioFilterValues.snapTempo(2.4f), 0f)
    }

    @Test
    fun filterUpdates_snapToGrids_andBuildTheExpectedChain() {
        val set = AudioFilterSet()
            .withVolumeDb(3.6f)
            .withEqBand(0, 10.4f)
            .withTempo(0.8433336f)

        assertEquals(4f, set.volumeDb, 0f)
        assertEquals(10f, set.eqGainsDb[0], 0f)
        assertEquals(0.75f, set.tempo, 0f)
        assertEquals(
            "equalizer=f=60:t=q:w=1:g=10,volume=4dB,atempo=0.75",
            FFmpegCommandBuilder.buildAudioFilterChain(set, 44100)
        )
    }
}
