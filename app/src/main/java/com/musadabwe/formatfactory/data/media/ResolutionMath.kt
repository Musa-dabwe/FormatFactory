package com.musadabwe.formatfactory.data.media

import java.util.Locale

/**
 * Dimensions after rotation is applied, i.e. what the user actually sees.
 */
data class DisplaySize(val width: Int, val height: Int) {
    val isPortrait: Boolean get() = height > width
    val shortSide: Int get() = minOf(width, height)
    val longSide: Int get() = maxOf(width, height)
}

/**
 * Pure geometry for resolution presets. Presets fix the SHORT side and derive
 * the long side from the source aspect ratio, so a 2.23:1 source is never
 * stretched into 16:9. No Android dependencies.
 */
object ResolutionMath {

    fun displayedSize(width: Long, height: Long, rotationDegrees: Int): DisplaySize {
        val w = width.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        val h = height.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        val rot = ((rotationDegrees % 360) + 360) % 360
        return if (rot == 90 || rot == 270) {
            DisplaySize(h, w)
        } else {
            DisplaySize(w, h)
        }
    }

    fun even(value: Int): Int {
        val safe = value.coerceAtLeast(2)
        return if (safe % 2 == 0) safe else safe + 1
    }

    /**
     * Scales [source] so its short side equals [shortSide], preserving aspect.
     * Returns null when the preset would upscale (or the inputs are unusable).
     */
    fun scaledSize(source: DisplaySize, shortSide: Int): DisplaySize? {
        if (source.width <= 0 || source.height <= 0) return null
        if (shortSide <= 0) return null
        if (shortSide > source.shortSide) return null
        val aspect = source.longSide.toDouble() / source.shortSide.toDouble()
        val long = even((shortSide * aspect).toInt())
        val short = even(shortSide)
        // Never exceed the source: rounding the derived long side up can add a
        // pixel, which would technically upscale the picture.
        val maxLong = source.longSide - (source.longSide % 2)
        val clampedLong = long.coerceAtMost(maxLong).coerceAtLeast(short)
        return if (source.isPortrait) DisplaySize(short, clampedLong) else DisplaySize(clampedLong, short)
    }

    /**
     * Largest candidate short side that fits [source] without upscaling.
     * Independent of enum ordering, so presets can be added safely.
     */
    fun bestShortSide(source: DisplaySize, candidates: Collection<Int>): Int? {
        if (source.width <= 0 || source.height <= 0) return null
        return candidates.filter { it in 1..source.shortSide }.maxOrNull()
    }

    fun aspectLabel(source: DisplaySize): String {
        val long = source.longSide
        val short = source.shortSide
        if (long <= 0 || short <= 0) return "0:0"
        val g = gcd(long, short)
        val rl = long / g
        val rs = short / g
        if (source.isPortrait) {
            if (rs <= 32 && rl <= 32) return "$rs:$rl"
        } else {
            if (rl <= 32 && rs <= 32) return "$rl:$rs"
        }
        return String.format(Locale.US, "%.2f:1", long.toDouble() / short.toDouble())
    }

    private fun gcd(a: Int, b: Int): Int {
        var x = a.coerceAtLeast(1)
        var y = b.coerceAtLeast(1)
        while (y != 0) {
            val t = x % y
            x = y
            y = t
        }
        return x
    }
}
