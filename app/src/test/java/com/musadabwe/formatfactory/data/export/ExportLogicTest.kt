package com.musadabwe.formatfactory.data.export

import com.musadabwe.formatfactory.data.media.ExportCategory
import com.musadabwe.formatfactory.data.media.ExportSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExportLogicTest {

    private fun metadata(
        inputName: String = "screen_recording.mp4",
        extension: String = "avi",
        category: ExportCategory = ExportCategory.VIDEO,
        suffix: String? = null
    ) = JobMetadata(
        inputName = inputName,
        outputExtension = extension,
        category = category,
        nameSuffix = suffix
    )

    @Test
    fun completedResult_carriesJobOwnMetadata() {
        val meta = metadata()
        val result = JobResult.completed(jobId = 42L, outputPath = "/cache/out_1.AVI", metadata = meta)

        assertTrue(result.success)
        assertEquals(42L, result.jobId)
        assertEquals("/cache/out_1.AVI", result.outputPath)
        assertNull(result.errorMessage)
        assertEquals("screen_recording.mp4", result.metadata.inputName)
        assertEquals("avi", result.metadata.outputExtension)
        assertEquals(ExportCategory.VIDEO, result.metadata.category)
    }

    @Test
    fun failedResult_hasNoOutputButKeepsMetadata() {
        val meta = metadata(inputName = "song.mp3", extension = "mp3", category = ExportCategory.AUDIO)
        val result = JobResult.failed(jobId = 7L, message = "boom", metadata = meta)

        assertFalse(result.success)
        assertNull(result.outputPath)
        assertEquals("boom", result.errorMessage)
        assertEquals("song.mp3", result.metadata.inputName)
        assertEquals(ExportCategory.AUDIO, result.metadata.category)
    }

    @Test
    fun extensionOf_readsLowercaseExtensionFromNestedPath() {
        assertEquals("webm", ExportNames.extensionOf("/data/cache/out_123.WEBM"))
        assertEquals("mkv", ExportNames.extensionOf("C:\\cache\\out.mkv"))
        assertEquals("gif", ExportNames.extensionOf("gif_out_9.gif"))
    }

    @Test
    fun extensionOf_returnsEmptyForNoExtensionOrDotfile() {
        assertEquals("", ExportNames.extensionOf(null))
        assertEquals("", ExportNames.extensionOf(""))
        assertEquals("", ExportNames.extensionOf("/cache/no_extension"))
        assertEquals("", ExportNames.extensionOf("/cache/.hidden"))
        assertEquals("", ExportNames.extensionOf("/cache/trailing."))
    }

    @Test
    fun displayName_usesInputBaseSuffixAndRealExtension() {
        assertEquals(
            "screen_recording_concat_1000.avi",
            ExportNames.displayName("screen_recording.mp4", "concat", "AVI", 1000L)
        )
        assertEquals(
            "clip_cut_1000.mp4",
            ExportNames.displayName("clip.mp4", "cut", "mp4", 1000L)
        )
        assertEquals(
            "movie_1000.gif",
            ExportNames.displayName("movie.mp4", null, "gif", 1000L)
        )
        assertEquals(
            "movie_1000.gif",
            ExportNames.displayName("movie.mp4", "  ", "gif", 1000L)
        )
    }

    @Test
    fun displayName_fallsBackWhenInputOrExtensionMissing() {
        assertEquals("formatfactory_1000.mp4", ExportNames.displayName(null, null, "", 1000L))
        assertEquals("formatfactory_1000.mp4", ExportNames.displayName("", "", "", 1000L))
        assertEquals("input_1000.mp4", ExportNames.displayName("input", null, "", 1000L))
    }

    @Test
    fun sourceValidation_requiresExistingNonEmptyRegularFile() {
        val dir = File(System.getProperty("java.io.tmpdir"), "ff-export-test-${System.nanoTime()}")
        dir.mkdirs()
        try {
            assertFalse(ExportSources.isExportable(File(dir, "missing.mp4")))

            val empty = File(dir, "empty.mp4").apply { createNewFile() }
            assertFalse(ExportSources.isExportable(empty))

            val good = File(dir, "good.mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            assertTrue(ExportSources.isExportable(good))

            assertFalse(ExportSources.isExportable(dir))
        } finally {
            dir.listFiles()?.forEach { it.delete() }
            dir.delete()
        }
    }

    @Test
    fun processedJobIds_claimsEachJobOnlyOnce() {
        val ids = ProcessedJobIds()
        assertTrue(ids.claim(11L))
        assertFalse(ids.claim(11L))
        assertFalse(ids.claim(11L))
        assertTrue(ids.claim(12L))
        assertFalse(ids.claim(11L))
    }
}
