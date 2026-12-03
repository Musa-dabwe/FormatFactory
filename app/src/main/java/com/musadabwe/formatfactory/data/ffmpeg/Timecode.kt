package com.musadabwe.formatfactory.data.ffmpeg

object Timecode {

    fun parse(input: String): Double? {
        val clean = input.trim()
        if (clean.isEmpty()) return null
        val parts = clean.split(":")
        val secs = parts.lastOrNull()?.toDoubleOrNull() ?: return null
        var total = secs
        if (parts.size >= 2) {
            total += (parts[parts.size - 2].toDoubleOrNull() ?: return null) * 60
        }
        if (parts.size >= 3) {
            total += (parts[parts.size - 3].toDoubleOrNull() ?: return null) * 3600
        }
        return total
    }

    fun format(seconds: Double): String {
        val total = seconds.toLong().coerceAtLeast(0)
        val frac = ((seconds - total) * 10).toInt().coerceIn(0, 9)
        return "${formatClock(seconds)}.$frac"
    }

    /** Whole-second clock (HH:MM:SS) for compact readouts such as file duration. */
    fun formatClock(seconds: Double): String {
        val total = seconds.toLong().coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return String.format("%02d:%02d:%02d", h, m, s)
    }
}