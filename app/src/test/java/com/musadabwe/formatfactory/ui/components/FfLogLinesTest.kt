package com.musadabwe.formatfactory.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class FfLogLinesTest {

    @Test
    fun newlineSplitting() {
        assertEquals(
            listOf("line one", "line two", "line three"),
            FfLogLines.split("line one\nline two\nline three")
        )
    }

    @Test
    fun crlfSplitting() {
        assertEquals(
            listOf("line one", "line two"),
            FfLogLines.split("line one\r\nline two")
        )
    }

    @Test
    fun loneCrSplitting_forFfmpegStats() {
        assertEquals(
            listOf("frame=  100", "frame=  200", "frame=  300"),
            FfLogLines.split("frame=  100\rframe=  200\rframe=  300")
        )
    }

    @Test
    fun mixedLineEndings() {
        assertEquals(
            listOf("a", "b", "c", "d"),
            FfLogLines.split("a\nb\r\nc\rd")
        )
    }

    @Test
    fun blankLinesFilteredOut() {
        assertEquals(
            listOf("line one", "line two"),
            FfLogLines.split("\nline one\n\n   \nline two\n")
        )
    }

    @Test
    fun leadingSpacesPreserved() {
        assertEquals(
            listOf("  indented", "\t tabbed"),
            FfLogLines.split("  indented\n\t tabbed")
        )
    }

    @Test
    fun emptyString_returnsEmptyList() {
        assertEquals(emptyList<String>(), FfLogLines.split(""))
    }

    @Test
    fun singleLineUnchanged() {
        assertEquals(listOf("only line"), FfLogLines.split("only line"))
    }
}
