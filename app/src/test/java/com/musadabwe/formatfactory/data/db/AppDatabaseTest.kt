package com.musadabwe.formatfactory.data.db

import com.musadabwe.formatfactory.data.model.ConvertPreset
import com.musadabwe.formatfactory.data.model.HistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppDatabaseTest {

    @Test
    fun builtinPreset_hasNameAndSpec_falseBuiltinFlag() {
        val preset = ConvertPreset(name = "WhatsApp Video", specJson = "{}", isBuiltIn = true)
        assertTrue(preset.name.isNotBlank())
        assertTrue(preset.specJson.isNotEmpty())
        assertTrue(preset.isBuiltIn)
        assertEquals(0L, preset.id)
    }

    @Test
    fun customPreset_defaultsToNonBuiltin() {
        val preset = ConvertPreset(name = "My Settings", specJson = "{\"crf\":23}")
        assertFalse(preset.isBuiltIn)
    }

    @Test
    fun historyEntry_keepsFields() {
        val entry = HistoryEntry(
            timestamp = 1_700_000_000_000,
            inputPath = "/in.mp4",
            outputPath = "/out.mp3",
            status = "DONE",
            durationMs = 12_345
        )
        assertEquals("/in.mp4", entry.inputPath)
        assertEquals("DONE", entry.status)
        assertEquals(12_345L, entry.durationMs)
        assertEquals(0L, entry.id)
    }
}