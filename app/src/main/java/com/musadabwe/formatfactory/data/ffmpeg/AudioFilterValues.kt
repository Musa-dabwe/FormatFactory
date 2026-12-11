package com.musadabwe.formatfactory.data.ffmpeg

import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.AudioFilterSet
import kotlin.math.roundToInt

/**
 * Slider grids for the audio filter panel.
 *
 * Volume and equalizer bands are whole decibels within the +/-12 dB range the
 * UI exposes, and tempo snaps to quarter steps across the atempo range, so the
 * stored filters never carry values like -4.2666664 dB or 0.8433336x.
 */
object AudioFilterValues {
    const val DB_LIMIT = 12

    const val TEMPO_MIN = 0.5f
    const val TEMPO_MAX = 2f
    const val TEMPO_STEP = 0.25f

    fun snapDb(valueDb: Float, limitDb: Int = DB_LIMIT): Float =
        valueDb.roundToInt().coerceIn(-limitDb, limitDb).toFloat()

    fun snapTempo(tempo: Float): Float =
        ((tempo / TEMPO_STEP).roundToInt() * TEMPO_STEP)
            .coerceIn(TEMPO_MIN, TEMPO_MAX)
}

/** Applies a volume slider value to the filter set with the whole-dB grid. */
fun AudioFilterSet.withVolumeDb(valueDb: Float): AudioFilterSet =
    copy(volumeDb = AudioFilterValues.snapDb(valueDb))

/** Applies an equalizer slider value to one band with the whole-dB grid. */
fun AudioFilterSet.withEqBand(index: Int, gainDb: Float): AudioFilterSet {
    if (index !in eqGainsDb.indices) return this
    val bands = eqGainsDb.toMutableList()
    bands[index] = AudioFilterValues.snapDb(gainDb)
    return copy(eqGainsDb = bands)
}

/** Applies a tempo slider value with the quarter-step atempo grid. */
fun AudioFilterSet.withTempo(tempo: Float): AudioFilterSet =
    copy(tempo = AudioFilterValues.snapTempo(tempo))
