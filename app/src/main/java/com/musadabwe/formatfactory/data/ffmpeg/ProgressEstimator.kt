package com.musadabwe.formatfactory.data.ffmpeg

import kotlin.math.ceil
import kotlin.math.max

/**
 * Pure progress/ETA calculation shared by every FFmpeg-backed job.
 *
 * FFmpegKit 6.x Statistics.getTime() is the processed media time in
 * MILLISECONDS (as a Double), while the duration supplied by the viewmodels
 * (MediaDuration.ofUri) is in SECONDS. The conversion happens exactly here so
 * no caller has to remember the unit mismatch.
 */
object ProgressEstimator {

    private const val MILLIS_PER_SECOND = 1000.0
    private const val MIN_ETA_ELAPSED_MS = 500L
    private const val MIN_FALLBACK_PROGRESS = 0.02f
    private const val MAX_ETA_SECONDS = 24L * 60 * 60

    data class Sample(
        val timeMs: Double,
        val speed: Double,
        val elapsedMs: Long,
        val totalDurationSec: Double?
    )

    data class Estimate(
        val progress: Float,
        val etaSeconds: Long?,
        val indeterminate: Boolean
    )

    fun estimate(sample: Sample): Estimate {
        val total = sample.totalDurationSec
        if (total == null || !total.isFinite() || total <= 0.0) {
            return Estimate(progress = 0f, etaSeconds = null, indeterminate = true)
        }

        val rawTimeMs = sample.timeMs
        val timeSec = if (rawTimeMs.isFinite() && rawTimeMs > 0.0) {
            rawTimeMs / MILLIS_PER_SECOND
        } else {
            0.0
        }
        val progress = (timeSec / total).toFloat().coerceIn(0f, 1f)
        val remainingSec = max(0.0, total - timeSec)
        if (remainingSec <= 0.0) {
            return Estimate(progress = 1f, etaSeconds = 0L, indeterminate = false)
        }

        val eta = when {
            sample.speed.isFinite() && sample.speed > 0.0 -> remainingSec / sample.speed

            // Early statistics often report speed=0. Once enough media has been
            // processed, extrapolate from how fast that media was produced.
            sample.elapsedMs >= MIN_ETA_ELAPSED_MS && progress >= MIN_FALLBACK_PROGRESS -> {
                val elapsedSec = sample.elapsedMs / MILLIS_PER_SECOND
                val throughput = timeSec / elapsedSec
                if (throughput.isFinite() && throughput > 0.0) remainingSec / throughput else null
            }

            else -> null
        }
        val etaSeconds = eta
            ?.takeIf { it.isFinite() && it >= 0.0 && it <= MAX_ETA_SECONDS }
            ?.let { max(1L, ceil(it).toLong()) }

        return Estimate(progress = progress, etaSeconds = etaSeconds, indeterminate = false)
    }

    fun formatRemainingTime(etaSeconds: Long?): String = when {
        etaSeconds == null -> "ESTIMATING..."
        etaSeconds <= 0L -> "FINISHING..."
        etaSeconds < 60L -> "ABOUT ${etaSeconds}s LEFT"
        else -> "ABOUT ${etaSeconds / 60L}m ${etaSeconds % 60L}s LEFT"
    }
}
