package com.musadabwe.formatfactory.ui.components

/** Splits FFmpeg log text into display rows. */
object FfLogLines {
    fun split(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        return text
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .filter { it.isNotBlank() }
        // Preserve leading spaces (FFmpeg indents); only filter blanks.
    }
}
