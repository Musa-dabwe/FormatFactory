package com.musadabwe.formatfactory.data.media

import com.musadabwe.formatfactory.ui.viewmodel.Resolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolutionMathTest {

    private fun size(w: Int, h: Int) = DisplaySize(w, h)

    // --- displayedSize -----------------------------------------------------

    @Test
    fun displayedSize_landscape_noRotation_isUnchanged() {
        assertEquals(size(1920, 1080), ResolutionMath.displayedSize(1920, 1080, 0))
    }

    @Test
    fun displayedSize_rot90_swapsDimensions() {
        assertEquals(size(1080, 1920), ResolutionMath.displayedSize(1920, 1080, 90))
    }

    @Test
    fun displayedSize_rot180_keepsDimensions() {
        assertEquals(size(1920, 1080), ResolutionMath.displayedSize(1920, 1080, 180))
    }

    @Test
    fun displayedSize_rot270_swapsDimensions() {
        assertEquals(size(1080, 1920), ResolutionMath.displayedSize(1920, 1080, 270))
    }

    @Test
    fun displayedSize_rotNeg90_swapsDimensions() {
        assertEquals(size(1080, 1920), ResolutionMath.displayedSize(1920, 1080, -90))
    }

    @Test
    fun displayedSize_negativeInputs_clampToZero() {
        assertEquals(size(0, 0), ResolutionMath.displayedSize(-5, -9, 0))
    }

    // --- isPortrait --------------------------------------------------------

    @Test
    fun isPortrait_ultrawideLandscape_isFalse() {
        assertFalse(size(2408, 1080).isPortrait)
    }

    @Test
    fun isPortrait_tall_isTrue() {
        assertTrue(size(1080, 1920).isPortrait)
    }

    @Test
    fun isPortrait_square_isFalse() {
        assertFalse(size(1080, 1080).isPortrait)
    }

    // --- scaledSize: 16:9 --------------------------------------------------

    @Test
    fun scaledSize_16by9_1080_is1920x1080() {
        assertEquals(size(1920, 1080), ResolutionMath.scaledSize(size(1920, 1080), 1080))
    }

    @Test
    fun scaledSize_16by9_720_is1280x720() {
        assertEquals(size(1280, 720), ResolutionMath.scaledSize(size(1920, 1080), 720))
    }

    @Test
    fun scaledSize_16by9_480_is854x480() {
        assertEquals(size(854, 480), ResolutionMath.scaledSize(size(1920, 1080), 480))
    }

    @Test
    fun scaledSize_16by9_360_is640x360() {
        assertEquals(size(640, 360), ResolutionMath.scaledSize(size(1920, 1080), 360))
    }

    // --- scaledSize: 2.23:1 (the 2408x1080 test video) ---------------------

    @Test
    fun scaledSize_ultrawide_1080_keepsSourceAspect() {
        assertEquals(size(2408, 1080), ResolutionMath.scaledSize(size(2408, 1080), 1080))
    }

    @Test
    fun scaledSize_ultrawide_720_is1606x720() {
        assertEquals(size(1606, 720), ResolutionMath.scaledSize(size(2408, 1080), 720))
    }

    @Test
    fun scaledSize_ultrawide_480_is1070x480() {
        assertEquals(size(1070, 480), ResolutionMath.scaledSize(size(2408, 1080), 480))
    }

    @Test
    fun scaledSize_ultrawide_360_is802x360() {
        assertEquals(size(802, 360), ResolutionMath.scaledSize(size(2408, 1080), 360))
    }

    // --- scaledSize: portrait ---------------------------------------------

    @Test
    fun scaledSize_portrait_1080_is1080x1920() {
        assertEquals(size(1080, 1920), ResolutionMath.scaledSize(size(1080, 1920), 1080))
    }

    @Test
    fun scaledSize_portrait_720_is720x1280() {
        assertEquals(size(720, 1280), ResolutionMath.scaledSize(size(1080, 1920), 720))
    }

    // --- no upscale --------------------------------------------------------

    @Test
    fun scaledSize_largerThanSource_isNull() {
        assertNull(ResolutionMath.scaledSize(size(640, 360), 1080))
        assertNull(ResolutionMath.scaledSize(size(640, 360), 480))
    }

    @Test
    fun scaledSize_exactlySourceShortSide_isAllowed() {
        assertEquals(size(640, 360), ResolutionMath.scaledSize(size(640, 360), 360))
    }

    // --- even rounding / degenerate inputs ---------------------------------

    @Test
    fun even_roundsOddUpAndFloorsAtTwo() {
        assertEquals(2, ResolutionMath.even(0))
        assertEquals(2, ResolutionMath.even(-10))
        assertEquals(2, ResolutionMath.even(1))
        assertEquals(16, ResolutionMath.even(15))
        assertEquals(16, ResolutionMath.even(16))
    }

    @Test
    fun scaledSize_oddSource_returnsEvenDimensions() {
        val out = ResolutionMath.scaledSize(size(1001, 601), 600)
        assertEquals(0, out!!.width % 2)
        assertEquals(0, out.height % 2)
    }

    @Test
    fun scaledSize_roundingUpDoesNotExceedSource() {
        // 1071x480 at 480 would round the long side up to 1072.
        val out = ResolutionMath.scaledSize(size(1071, 480), 480)
        assertEquals(size(1070, 480), out)
        assertTrue(out!!.longSide <= 1071)
    }

    @Test
    fun scaledSize_rotatedSource_usesDisplayedOrientation() {
        val displayed = ResolutionMath.displayedSize(1920, 1080, 90)
        assertEquals(size(1080, 1920), displayed)
        assertEquals(size(1080, 1920), ResolutionMath.scaledSize(displayed, 1080))
        assertEquals(size(720, 1280), ResolutionMath.scaledSize(displayed, 720))
    }

    @Test
    fun displayedSize_hugeValue_clampsInsteadOfWrapping() {
        val out = ResolutionMath.displayedSize(5_000_000_000L, 1080, 0)
        assertEquals(Int.MAX_VALUE, out.width)
        assertEquals(1080, out.height)
    }

    // --- auto-select -------------------------------------------------------

    @Test
    fun bestShortSide_picksLargestFittingPreset() {
        val presets = listOf(1080, 720, 480, 360)
        assertEquals(1080, ResolutionMath.bestShortSide(size(2408, 1080), presets))
        assertEquals(720, ResolutionMath.bestShortSide(size(1280, 720), presets))
        assertEquals(480, ResolutionMath.bestShortSide(size(854, 480), presets))
        assertEquals(360, ResolutionMath.bestShortSide(size(640, 360), presets))
    }

    @Test
    fun bestShortSide_smallerThanEveryPreset_isNull() {
        assertNull(ResolutionMath.bestShortSide(size(320, 180), listOf(1080, 720, 480, 360)))
    }

    @Test
    fun bestShortSide_ignoresOrder() {
        val presets = listOf(360, 1080, 480, 720)
        assertEquals(1080, ResolutionMath.bestShortSide(size(1920, 1080), presets))
    }

    @Test
    fun bestShortSide_degenerateSource_isNull() {
        assertNull(ResolutionMath.bestShortSide(size(0, 0), listOf(1080)))
    }

    @Test
    fun scaledSize_zeroOrNegative_isNull() {
        assertNull(ResolutionMath.scaledSize(size(0, 0), 480))
        assertNull(ResolutionMath.scaledSize(size(-1920, 1080), 480))
        assertNull(ResolutionMath.scaledSize(size(1920, 1080), 0))
        assertNull(ResolutionMath.scaledSize(size(1920, 1080), -720))
    }

    // --- aspectLabel -------------------------------------------------------

    @Test
    fun aspectLabel_16by9() {
        assertEquals("16:9", ResolutionMath.aspectLabel(size(1920, 1080)))
    }

    @Test
    fun aspectLabel_portrait_isInverted() {
        assertEquals("9:16", ResolutionMath.aspectLabel(size(1080, 1920)))
    }

    @Test
    fun aspectLabel_ultrawide_usesDecimal() {
        assertEquals("2.23:1", ResolutionMath.aspectLabel(size(2408, 1080)))
    }

    // --- Resolution presets ------------------------------------------------

    @Test
    fun resolution_1080_onUltrawide_labelsComputedSize() {
        assertEquals("1080P (2408X1080)", Resolution.RES_1080.label(size(2408, 1080)))
    }

    @Test
    fun resolution_source_labelIsSource() {
        assertEquals("SOURCE", Resolution.SOURCE.label(size(2408, 1080)))
    }

    @Test
    fun resolution_unavailablePreset_fallsBackToNameOnly() {
        assertEquals("1080P", Resolution.RES_1080.label(size(640, 360)))
    }

    @Test
    fun resolution_label_nullSource_onlySourceIsUsable() {
        assertEquals("SOURCE", Resolution.SOURCE.label(null))
        assertEquals("720P", Resolution.RES_720.label(null))
        Resolution.entries.filter { it != Resolution.SOURCE }.forEach {
            assertNull(it.targetSize(null))
        }
    }

    @Test
    fun resolution_targetSize_sourceIsUnscaled() {
        assertNull(Resolution.SOURCE.targetSize(size(2408, 1080)))
        assertNull(Resolution.SOURCE.targetSize(null))
    }

    @Test
    fun resolution_labels_forPortraitSource() {
        assertEquals("1080P (1080X1920)", Resolution.RES_1080.label(size(1080, 1920)))
    }
}
