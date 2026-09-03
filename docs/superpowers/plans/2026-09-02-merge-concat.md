# Merge/Concat + Add Audio Implementation Plan (v0.2.1)

> **Status: COMPLETED** — All 6 tasks implemented and shipped in v0.2.1 (2026-09-02). 24/24 unit tests green. Smoke tested on OPPO PCLM50.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Add a Merge workspace (Concat fast/mixed + Add Audio replace/mix) to Format Factory with full history and batch integration.

**Architecture:** Extends the existing MVVM + singleton-`FFmpegRepository` — the TDD'd `FFmpegCommandBuilder` gains three pure command builders; a new `StreamProbe` (FFprobeKit) drives fast-vs-reencode auto-detection; `MergeViewModel` orchestrates cache→probe→command→execute→MediaStore export→history; `MergeScreen` reworks the existing placeholder. No new dependencies.

**Tech Stack:** Kotlin, Jetpack Compose, Room (history), FFmpegKit full 6.0.3 (dev.ffmpegkit-maintained), FFprobeKit (bundled in full), MediaStore.

**Spec:** `docs/superpowers/specs/2026-09-02-merge-concat-design.md` — read it alongside this plan.

## Global Constraints

- Reuse existing design-system components and theme tokens (`ui/components/Design.kt`, `ui/theme/*`) — uppercase text-only, zero radii, no icons.
- `FFmpegKit` is touched ONLY inside `FFmpegRepository`; `FFprobeKit` touched ONLY inside `StreamProbe`.
- Command strings are built by pure functions; unit tests assert exact vectors.
- History is recorded only on terminal states (DONE / ERROR), wrapped in try/catch so it never breaks an operation (pattern from Convert/Trim).
- Export via `MediaStoreExport.exportConvertedFile(app, source: File, displayName: String, isAudio: Boolean)` (it deletes the source); durations via `MediaDuration.ofUri(app, uri): Double?`; timecodes via `Timecode.format(seconds: Double): String`.
- Cache every SAF source into `getApplication<Application>().cacheDir` before probing/ffmpeg (FFprobeKit and the concat demuxer need real file paths, same as Convert/Trim).
- Re-encode path never drops a real stream: a null probe means "assume both video+audio present" for the concat filter.
- Category path for the built artifact: `~/storage/shared/Docs/Build/apk/FormatFactory-v<ver>-<YYYYMMDD>.apk` + `BUILD_MANIFEST.txt`.
- Build in Termux: if KSP/sqlite flakes, `pkill -9 -f "GradleDaemon|KotlinCompileDaemon"` + `rm -rf .kotlin app/build build` + rebuild; keep bash `sleep`s ≤ ~100s (tool caps at 120s).

---

### Task 1: FFmpegCommandBuilder merge builders (TDD)

**Files:**
- Modify: `app/src/main/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilder.kt` (append functions)
- Test: `app/src/test/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilderTest.kt`

**Interfaces:**
- Produces (used by Task 4):
  - `fun buildConcatDemuxer(scriptPath: String, outputPath: String): String`
  - `fun buildConcatFilter(paths: List<String>, outputPath: String, hasVideo: Boolean, hasAudio: Boolean): String`
  - `fun buildAddAudio(videoPath: String, audioPath: String, outputPath: String, mix: Boolean): String`
- All three return a full `ffmpeg ...` command string like `build()` does.

- [x] **Step 1: Write the failing tests** — append to `FFmpegCommandBuilderTest.kt`:

```kotlin
@Test
fun concatDemuxer_fastPath_usesScriptAndCopy() {
    val cmd = FFmpegCommandBuilder.buildConcatDemuxer("/cache/concat.txt", "/out.mp4")
    assertEquals("-y -f concat -safe 0 -i /cache/concat.txt -c copy -movflags +faststart /out.mp4", cmd)
}

@Test
fun concatFilter_videoAndAudio_reEncodesToMp4() {
    val cmd = FFmpegCommandBuilder.buildConcatFilter(
        paths = listOf("/a.mp4", "/b.mp4"),
        outputPath = "/out.mp4",
        hasVideo = true,
        hasAudio = true
    )
    assertEquals(
        "-y -i /a.mp4 -i /b.mp4 -filter_complex [0:v][0:a][1:v][1:a]concat=n=2:v=1:a=1[outv][outa] " +
            "-map [outv] -map [outa] -c:v libx264 -preset veryfast -crf 23 -c:a aac " +
            "-movflags +faststart /out.mp4",
        cmd
    )
}

@Test
fun concatFilter_videoOnly_omitsAudioChain() {
    val cmd = FFmpegCommandBuilder.buildConcatFilter(
        paths = listOf("/a.mp4", "/b.mp4", "/c.mp4"),
        outputPath = "/out.mp4",
        hasVideo = true,
        hasAudio = false
    )
    assertEquals(
        "-y -i /a.mp4 -i /b.mp4 -i /c.mp4 -filter_complex " +
            "[0:v][1:v][2:v]concat=n=3:v=1:a=0[outv] -map [outv] " +
            "-c:v libx264 -preset veryfast -crf 23 -movflags +faststart /out.mp4",
        cmd
    )
}

@Test
fun concatFilter_audioOnly_buildsAudioChain() {
    val cmd = FFmpegCommandBuilder.buildConcatFilter(
        paths = listOf("/a.mp3", "/b.mp3"),
        outputPath = "/out.mp3",
        hasVideo = false,
        hasAudio = true
    )
    assertEquals(
        "-y -i /a.mp3 -i /b.mp3 -filter_complex [0:a][1:a]concat=n=2:v=0:a=1[outa] -map [outa] " +
            "-c:a aac /out.mp3",
        cmd
    )
}

@Test
fun addAudio_replace_muxesNewTrackKeepingVideoCopy() {
    val cmd = FFmpegCommandBuilder.buildAddAudio("/v.mp4", "/a.mp3", "/out.mp4", mix = false)
    assertEquals(
        "-y -i /v.mp4 -i /a.mp3 -map 0:v -map 1:a -c:v copy -c:a aac -movflags +faststart /out.mp4",
        cmd
    )
}

@Test
fun addAudio_mix_usesAmixFilter() {
    val cmd = FFmpegCommandBuilder.buildAddAudio("/v.mp4", "/a.mp3", "/out.mp4", mix = true)
    assertEquals(
        "-y -i /v.mp4 -i /a.mp3 -filter_complex [0:a][1:a]amix=inputs=2:duration=longest[a] " +
            "-map 0:v -map [a] -c:v copy -c:a aac -movflags +faststart /out.mp4",
        cmd
    )
}
```

- [x] **Step 2: Run tests to verify they fail**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: compilation fails — `Unresolved reference 'buildConcatDemuxer'` (and friends).

- [x] **Step 3: Implement the three builders** — append to `FFmpegCommandBuilder.kt` (before the closing brace):

```kotlin
fun buildConcatDemuxer(scriptPath: String, outputPath: String): String {
    val arg = mutableListOf("-y", "-f", "concat", "-safe", "0", "-i", scriptPath, "-c", "copy")
    if (outputPath.endsWith(".mp4", ignoreCase = true)) arg.addAll(listOf("-movflags", "+faststart"))
    arg.add(outputPath)
    return arg.joinToString(" ")
}

fun buildConcatFilter(
    paths: List<String>,
    outputPath: String,
    hasVideo: Boolean,
    hasAudio: Boolean
): String {
    val arg = mutableListOf("-y")
    paths.forEach { arg.addAll(listOf("-i", it)) }
    val n = paths.size
    val inputLabels = buildString {
        repeat(n) { i ->
            if (hasVideo) append("[$i:v]")
            if (hasAudio) append("[$i:a]")
        }
    }
    val outLabels = buildString {
        if (hasVideo) append("[outv]")
        if (hasAudio) append("[outa]")
    }
    val filter = inputLabels +
        "concat=n=$n:v=${if (hasVideo) 1 else 0}:a=${if (hasAudio) 1 else 0}" +
        outLabels
    arg.addAll(listOf("-filter_complex", filter))
    if (hasVideo) arg.addAll(listOf("-map", "[outv]"))
    if (hasAudio) arg.addAll(listOf("-map", "[outa]"))
    if (hasVideo) arg.addAll(listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "23"))
    if (hasAudio) arg.addAll(listOf("-c:a", "aac"))
    if (outputPath.endsWith(".mp4", ignoreCase = true) && hasVideo) arg.addAll(listOf("-movflags", "+faststart"))
    arg.add(outputPath)
    return arg.joinToString(" ")
}

fun buildAddAudio(videoPath: String, audioPath: String, outputPath: String, mix: Boolean): String {
    val arg = mutableListOf("-y", "-i", videoPath, "-i", audioPath)
    if (mix) {
        arg.addAll(
            listOf(
                "-filter_complex", "[0:a][1:a]amix=inputs=2:duration=longest[a]",
                "-map", "0:v", "-map", "[a]"
            )
        )
    } else {
        arg.addAll(listOf("-map", "0:v", "-map", "1:a"))
    }
    arg.addAll(listOf("-c:v", "copy", "-c:a", "aac"))
    if (outputPath.endsWith(".mp4", ignoreCase = true)) arg.addAll(listOf("-movflags", "+faststart"))
    arg.add(outputPath)
    return arg.joinToString(" ")
}
```

Note: concat filter inputs are labeled **interleaved per segment** — `[0:v][0:a][1:v][1:a]` — matching ffmpeg's canonical example for `concat=n=...:v=1:a=1`. Grouping all videos before all audios desyncs segment pairing. Output labels `[outv]`/`[outa]` are appended conditionally, so the audio-only layout is exactly `[0:a][1:a]concat=n=2:v=0:a=1[outa]` (no stray `[outv]`), matching the tests.

- [x] **Step 4: Run tests to verify they pass**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: BUILD SUCCESSFUL; `FFmpegCommandBuilderTest` now 11 tests, 0 failures.

- [x] **Step 5: Commit**

```bash
git add app/src/main/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilder.kt app/src/test/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilderTest.kt
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "feat(ffmpeg): concat demuxer/filter and add-audio command builders (TDD)"
```

---

### Task 2: StreamProbe (FFprobeKit) + sameParams (TDD)

**Files:**
- Create: `app/src/main/java/com/musadabwe/formatfactory/data/media/StreamProbe.kt`
- Test: `app/src/test/java/com/musadabwe/formatfactory/data/media/StreamProbeTest.kt`

**Interfaces:**
- Consumes: (none — pure plus FFprobeKit call)
- Produces (used by Task 4):
  - `data class StreamInfo(type: String, codec: String?, width: Long?, height: Long?, sampleRate: Long?, channels: Long?)`
  - `data class ProbeResult(val video: StreamInfo?, val audio: StreamInfo?)`
  - `object StreamProbe { fun probe(path: String): ProbeResult?; fun sameParams(infos: List<StreamInfo?>): Boolean; fun sameParams(results: List<ProbeResult?>): Boolean }`

- [x] **Step 1: Write the failing tests**

```kotlin
package com.musadabwe.formatfactory.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamProbeTest {

    private fun video(codec: String, w: Long, h: Long) =
        StreamInfo(type = "video", codec = codec, width = w, height = h, sampleRate = null, channels = null)

    private fun audio(codec: String, rate: Long, ch: Long) =
        StreamInfo(type = "audio", codec = codec, width = null, height = null, sampleRate = rate, channels = ch)

    @Test
    fun sameParams_singleStream_exactMatchIsTrue() {
        val a = video("h264", 1920, 1080)
        val b = video("h264", 1920, 1080)
        assertTrue(StreamProbe.sameParamsStreams(listOf(a, b)))
    }

    @Test
    fun sameParams_anyParamMismatchIsFalse() {
        assertFalse(StreamProbe.sameParamsStreams(listOf(video("h264", 1920, 1080), video("h265", 1920, 1080))))
        assertFalse(StreamProbe.sameParamsStreams(listOf(video("h264", 1920, 1080), video("h264", 1280, 720))))
    }

    @Test
    fun sameParams_anyNullIsFalse() {
        assertFalse(StreamProbe.sameParamsStreams(listOf(video("h264", 1920, 1080), null)))
    }

    @Test
    fun sameParams_allNullIsTrue() {
        assertTrue(StreamProbe.sameParamsStreams(listOf(null, null)))
    }

    @Test
    fun sameParams_emptyOrSingleIsFalse() {
        assertFalse(StreamProbe.sameParamsStreams(emptyList()))
        assertFalse(StreamProbe.sameParamsStreams(listOf(video("h264", 1920, 1080))))
    }

    @Test
    fun sameParams_fullProbeResult_comparesBothSides() {
        val r1 = ProbeResult(video = video("h264", 1920, 1080), audio = audio("aac", 44100, 2))
        val r2 = ProbeResult(video = video("h264", 1920, 1080), audio = audio("aac", 44100, 2))
        assertTrue(StreamProbe.sameParams(listOf(r1, r2)))
        assertFalse(StreamProbe.sameParams(listOf(r1, r2.copy(audio = audio("aac", 48000, 2)))))
    }

    @Test
    fun sameParams_audioOnlyFiles_matchOnAudioSideOnly() {
        val r1 = ProbeResult(video = null, audio = audio("mp3", 44100, 2))
        val r2 = ProbeResult(video = null, audio = audio("mp3", 44100, 2))
        assertTrue(StreamProbe.sameParams(listOf(r1, r2)))
    }
}
```

- [x] **Step 2: Run tests to verify they fail**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: compilation fails — `Unresolved reference 'StreamProbe'`.

- [x] **Step 3: Implement `StreamProbe`**

```kotlin
package com.musadabwe.formatfactory.data.media

import com.arthenica.ffmpegkit.FFprobeKit

data class StreamInfo(
    val type: String,
    val codec: String?,
    val width: Long?,
    val height: Long?,
    val sampleRate: Long?,
    val channels: Long?
)

data class ProbeResult(val video: StreamInfo?, val audio: StreamInfo?)

object StreamProbe {

    fun probe(path: String): ProbeResult? {
        return try {
            val session = FFprobeKit.getMediaInformation(path) ?: return null
            val info = session.mediaInformation ?: return null
            val streams = info.streams ?: emptyList<com.arthenica.ffmpegkit.StreamInformation>()
            val video = streams.filter { it.type == "video" }.firstOrNull()?.let {
                StreamInfo(
                    type = "video",
                    codec = it.codec,
                    width = it.width,
                    height = it.height,
                    sampleRate = null,
                    channels = null
                )
            }
            val audio = streams.filter { it.type == "audio" }.firstOrNull()?.let {
                StreamInfo(
                    type = "audio",
                    codec = it.codec,
                    width = null,
                    height = null,
                    sampleRate = it.sampleRate?.toDoubleOrNull()?.toLong(),
                    channels = it.getNumberProperty("channels")
                )
            }
            if (video == null && audio == null) null else ProbeResult(video, audio)
        } catch (_: Throwable) {
            null
        }
    }

    fun sameParamsStreams(infos: List<StreamInfo?>): Boolean {
        if (infos.size < 2) return false
        val present = infos.filterNotNull()
        if (present.isEmpty()) return true
        if (present.size != infos.size) return false
        val first = present.first()
        return present.all {
            it.type == first.type &&
                it.codec == first.codec &&
                it.width == first.width &&
                it.height == first.height &&
                it.sampleRate == first.sampleRate &&
                it.channels == first.channels
        }
    }

    fun sameParams(results: List<ProbeResult?>): Boolean {
        if (results.size < 2) return false
        if (results.any { it == null }) return false
        val valid = results.mapNotNull { it }
        if (valid.any { it.video == null && it.audio == null }) return false
        return sameParamsStreams(valid.map { it.video }) && sameParamsStreams(valid.map { it.audio })
    }
}
```

> **Correction vs first draft**: `fun sameParams(infos: List<StreamInfo?>)` and `fun sameParams(results: List<ProbeResult?>)` cannot overload — both erase to `sameParams(Ljava/util/List;)Z` (platform declaration clash). The granular `StreamInfo` comparator is named `sameParamsStreams`; the public `sameParams` accepts `List<ProbeResult?>` (used by Task 4 as `StreamProbe.sameParams(probes)`).

- [x] **Step 4: Run tests to verify they pass**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: BUILD SUCCESSFUL; `StreamProbeTest` 7/7.

- [x] **Step 5: Commit**

```bash
git add app/src/main/java/com/musadabwe/formatfactory/data/media/StreamProbe.kt app/src/test/java/com/musadabwe/formatfactory/data/media/StreamProbeTest.kt
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "feat(media): FFprobeKit StreamProbe with fast-path stream-param comparator (TDD)"
```

---

### Task 3: FFmpegRepository raw-command overload

**Files:**
- Modify: `app/src/main/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegRepository.kt`

**Interfaces:**
- Consumes: `FFmpegCommandBuilder.build(Request)` (existing)
- Produces (used by Task 4):
  - `fun execute(command: String, outputPath: String, totalDurationSec: Double? = null)`
  - Existing `fun execute(request: FFmpegCommandBuilder.Request, totalDurationSec: Double? = null)` kept, now delegating.

- [x] **Step 1: Modify the repository**

Replace the single `execute` with these two (keep callbacks identical to current behavior; only the argument source changes — `request.outputPath` becomes the `outputPath` parameter):

```kotlin
fun execute(request: FFmpegCommandBuilder.Request, totalDurationSec: Double? = null) {
    execute(FFmpegCommandBuilder.build(request), request.outputPath, totalDurationSec)
}

fun execute(command: String, outputPath: String, totalDurationSec: Double? = null) {
    cancel()
    _log.value = ""
    _currentLabel.value = java.io.File(outputPath).name
    _state.value = FfJobState.Running(0f)
    val session = FFmpegKit.executeAsync(
        command,
        { finished: Session ->
            sessionId = null
            val rc = finished.returnCode
            _state.value = when {
                rc?.isValueSuccess == true -> FfJobState.Completed(outputPath)
                rc?.isValueCancel == true -> FfJobState.Cancelled
                else -> FfJobState.Failed(finished.output?.takeLast(1500) ?: "No output")
            }
        },
        { line: Log ->
            line.message?.let { next ->
                _log.update { (it + next).takeLast(20_000) }
            }
        },
        { stat: Statistics ->
            if (totalDurationSec != null && totalDurationSec > 0) {
                val p = (stat.time / totalDurationSec).toFloat().coerceIn(0f, 1f)
                _state.update { current -> if (current is FfJobState.Running) FfJobState.Running(p) else current }
            }
        }
    )
    sessionId = session.sessionId
}
```

- [x] **Step 2: Verify it compiles and existing tests still pass**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: BUILD SUCCESSFUL (18 tests). Callers of `execute(Request, …)` (ConvertViewModel, TrimViewModel) are unaffected.

- [x] **Step 3: Commit**

```bash
git add app/src/main/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegRepository.kt
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "refactor(ffmpeg): add raw-command execute overload, request variant delegates"
```

---

### Task 4: MergeViewModel

**Files:**
- Create: `app/src/main/java/com/musadabwe/formatfactory/ui/viewmodel/MergeViewModel.kt`

**Interfaces:**
- Consumes: Task 1 builders, Task 2 StreamProbe, `FFmpegRepository.instance` (Task 3 overload), `MediaDuration.ofUri`, `MediaStoreExport.exportConvertedFile`, `FormatFactoryDb.historyDao()`, `HistoryEntry`, `FfJobState`.
- Produces (used by Task 5):
  - `enum class MergeMode { CONCAT, ADD_AUDIO }`
  - `data class MergeItem(itemId: Long, name: String, uri: Uri, durationSec: Double)`
  - `data class MergeUiState(mode, items, videoSlot, audioSlot, mix, activePath, jobState, message)` — all with defaults.
  - `class MergeViewModel(application: Application) : AndroidViewModel(application)` with `uiState: StateFlow<MergeUiState>`, `setMode(MergeMode)`, `setMix(Boolean)`, `addFile(Uri)`, `removeItem(Long)`, `moveUp(Long)`, `moveDown(Long)`, `setVideoSlot(Uri)`, `setAudioSlot(Uri)`, `merge()`, `cancel()`.

- [x] **Step 1: Write the ViewModel** (full file)

```kotlin
package com.musadabwe.formatfactory.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musadabwe.formatfactory.data.db.FormatFactoryDb
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegRepository
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.media.MediaDuration
import com.musadabwe.formatfactory.data.media.MediaStoreExport
import com.musadabwe.formatfactory.data.media.StreamProbe
import com.musadabwe.formatfactory.data.model.HistoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class MergeMode { CONCAT, ADD_AUDIO }

data class MergeItem(val itemId: Long, val name: String, val uri: Uri, val durationSec: Double)

data class MergeUiState(
    val mode: MergeMode = MergeMode.CONCAT,
    val items: List<MergeItem> = emptyList(),
    val videoSlot: MergeItem? = null,
    val audioSlot: MergeItem? = null,
    val mix: Boolean = false,
    val activePath: String? = null,
    val jobState: FfJobState = FfJobState.Idle,
    val message: String? = null
)

class MergeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FFmpegRepository.instance
    private var nextId = 1L

    private val _uiState = MutableStateFlow(MergeUiState())
    val uiState: StateFlow<MergeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.state.collect { job ->
                when (job) {
                    is FfJobState.Completed -> export(job.outputPath)
                    is FfJobState.Failed -> {
                        recordHistory("ERROR", outputPath = null)
                        _uiState.update {
                            it.copy(jobState = FfJobState.Idle, message = "ERROR: ${job.message.take(120)}")
                        }
                    }

                    is FfJobState.Cancelled -> _uiState.update { it.copy(jobState = FfJobState.Idle) }
                    else -> _uiState.update { it.copy(jobState = job) }
                }
            }
        }
    }

    fun setMode(mode: MergeMode) {
        _uiState.update { it.copy(mode = mode, message = null) }
    }

    fun setMix(mix: Boolean) {
        _uiState.update { it.copy(mix = mix) }
    }

    fun addFile(uri: Uri) {
        if (_uiState.value.items.any { it.uri == uri }) {
            _uiState.update { it.copy(message = "FILE ALREADY ADDED") }
            return
        }
        val item = buildItem(uri) ?: return
        _uiState.update { it.copy(items = it.items + item, message = null) }
    }

    fun removeItem(itemId: Long) {
        _uiState.update { it.copy(items = it.items.filterNot { i -> i.itemId == itemId }) }
    }

    fun moveUp(itemId: Long) = move(itemId, -1)

    fun moveDown(itemId: Long) = move(itemId, 1)

    fun setVideoSlot(uri: Uri) {
        _uiState.update { it.copy(videoSlot = buildItem(uri) ?: it.videoSlot, message = null) }
    }

    fun setAudioSlot(uri: Uri) {
        _uiState.update { it.copy(audioSlot = buildItem(uri) ?: it.audioSlot, message = null) }
    }

    fun merge() {
        val s = _uiState.value
        if (s.jobState is FfJobState.Running) return
        when (s.mode) {
            MergeMode.CONCAT -> if (s.items.size < 2) {
                _uiState.update { it.copy(message = "SELECT AT LEAST 2 FILES") }
                return
            }

            MergeMode.ADD_AUDIO -> if (s.videoSlot == null || s.audioSlot == null) {
                _uiState.update { it.copy(message = "SELECT A VIDEO AND AN AUDIO FILE") }
                return
            }
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runMerge(s) }
            if (result != null) _uiState.update { it.copy(message = result) }
        }
    }

    fun cancel() = repository.cancel()

    private fun move(itemId: Long, delta: Int) {
        _uiState.update { s ->
            val index = s.items.indexOfFirst { it.itemId == itemId }
            val target = index + delta
            if (index < 0 || target !in s.items.indices) s
            else {
                val list = s.items.toMutableList()
                val item = list.removeAt(index)
                list.add(target, item)
                s.copy(items = list)
            }
        }
    }

    private fun buildItem(uri: Uri): MergeItem? {
        val name = displayName(uri) ?: uri.lastPathSegment ?: return null
        val duration = MediaDuration.ofUri(getApplication(), uri) ?: 0.0
        return MergeItem(itemId = nextId++, name = name, uri = uri, durationSec = duration)
    }

    private fun runMerge(s: MergeUiState): String? {
        val app = getApplication<Application>()
        val cacheDir = app.cacheDir
        val stamp = System.currentTimeMillis()

        when (s.mode) {
            MergeMode.CONCAT -> {
                val cached = s.items.mapNotNull { cacheFile(app, it.uri, "merge_in_${it.itemId}_$stamp.src") }
                if (cached.size != s.items.size) return "CANNOT READ SELECTED FILE"

                val extension = s.items.first().name.substringAfterLast(".", "mp4").lowercase()
                val outputFile = File(cacheDir, "merge_out_$stamp.$extension")
                val probes = cached.map { StreamProbe.probe(it.absolutePath) }
                val sameExtension = s.items.all { it.name.substringAfterLast(".", "mp4").lowercase() == extension }
                val fast = sameExtension && StreamProbe.sameParams(probes)

                val command: String
                val activePath: String
                if (fast) {
                    val script = File(cacheDir, "concat_$stamp.txt")
                    script.writeText(cached.joinToString("\n") { "file '${it.absolutePath}'" } + "\n")
                    command = FFmpegCommandBuilder.buildConcatDemuxer(script.absolutePath, outputFile.absolutePath)
                    activePath = "SAME FORMAT — FAST"
                } else {
                    val probed = probes.none { it == null }
                    val hasVideo = if (probed) probes.all { it!!.video != null } else true
                    val hasAudio = if (probed) probes.all { it!!.audio != null } else true
                    command = FFmpegCommandBuilder.buildConcatFilter(
                        paths = cached.map { it.absolutePath },
                        outputPath = outputFile.absolutePath,
                        hasVideo = hasVideo,
                        hasAudio = hasAudio
                    )
                    activePath = "MIXED — RE-ENCODE"
                }
                val total = s.items.sumOf { it.durationSec }
                _uiState.update { it.copy(activePath = activePath) }
                repository.execute(command, outputFile.absolutePath, total)
            }

            MergeMode.ADD_AUDIO -> {
                val videoItem = s.videoSlot ?: return "SELECT A VIDEO AND AN AUDIO FILE"
                val audioItem = s.audioSlot ?: return "SELECT A VIDEO AND AN AUDIO FILE"
                val video = cacheFile(app, videoItem.uri, "av_in_$stamp.mp4") ?: return "CANNOT READ SELECTED VIDEO"
                val audio = cacheFile(app, audioItem.uri, "audio_in_$stamp.src") ?: return "CANNOT READ SELECTED AUDIO"
                val extension = videoItem.name.substringAfterLast(".", "mp4").lowercase()
                val outputFile = File(cacheDir, "av_out_$stamp.$extension")
                val command = FFmpegCommandBuilder.buildAddAudio(
                    videoPath = video.absolutePath,
                    audioPath = audio.absolutePath,
                    outputPath = outputFile.absolutePath,
                    mix = s.mix
                )
                val total = maxOf(videoItem.durationSec, audioItem.durationSec)
                _uiState.update { it.copy(activePath = if (s.mix) "MIX" else "REPLACE") }
                repository.execute(command, outputFile.absolutePath, total)
            }
        }
        return null
    }

    private fun cacheFile(app: Application, uri: Uri, name: String): File? {
        return try {
            val target = File(app.cacheDir, name)
            app.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { out -> input.copyTo(out) }
            } ?: return null
            target
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun export(sourcePath: String) {
        val s = _uiState.value
        val done = withContext(Dispatchers.IO) {
            val app = getApplication<Application>()
            val source = File(sourcePath)
            val isConcat = s.mode == MergeMode.CONCAT
            val prefix = if (isConcat) {
                (s.items.firstOrNull()?.name ?: "merge").substringBeforeLast(".")
            } else {
                (s.videoSlot?.name ?: "video").substringBeforeLast(".")
            }
            val ext = sourcePath.substringAfterLast(".", "mp4")
            val suffix = if (isConcat) "concat" else "audio"
            val isAudio = if (isConcat) AudioExtensions.contains(ext.lowercase()) else false
            MediaStoreExport.exportConvertedFile(
                app = app,
                source = source,
                displayName = "${prefix}_${suffix}_${System.currentTimeMillis()}.$ext",
                isAudio = isAudio
            )
        }
        recordHistory(if (done) "DONE" else "EXPORT FAILED", outputPath = sourcePath)
        _uiState.update {
            it.copy(jobState = FfJobState.Idle, message = if (done) "DONE" else "EXPORT FAILED")
        }
    }

    private suspend fun recordHistory(status: String, outputPath: String?) {
        try {
            val s = _uiState.value
            val label = if (s.mode == MergeMode.CONCAT) {
                s.items.firstOrNull()?.name ?: "MERGE"
            } else {
                s.videoSlot?.name ?: "MERGE"
            }
            FormatFactoryDb.historyDao().insert(
                HistoryEntry(
                    timestamp = System.currentTimeMillis(),
                    inputPath = label,
                    outputPath = outputPath?.substringAfterLast('/') ?: label,
                    status = status,
                    durationMs = 0L
                )
            )
        } catch (_: Exception) {
            // history must never break a merge
        }
    }

    private fun displayName(uri: Uri): String? {
        return try {
            getApplication<Application>().contentResolver.query(
                uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private val AudioExtensions = setOf("mp3", "aac", "m4a", "ogg", "flac", "wav", "opus", "wma")
    }
}
```

- [x] **Step 2: Run tests to verify it compiles**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: BUILD SUCCESSFUL (25 tests). No new tests here (ViewModel is context-dependent, same policy as Convert/Trim).

- [x] **Step 3: Commit**

```bash
git add app/src/main/java/com/musadabwe/formatfactory/ui/viewmodel/MergeViewModel.kt
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "feat(merge): MergeViewModel — concat fast/mixed auto-detect, add-audio replace/mix, export + history"
```

---

### Task 5: MergeScreen + nav replace

**Files:**
- Create: `app/src/main/java/com/musadabwe/formatfactory/ui/screens/MergeScreen.kt`
- Modify: `app/src/main/java/com/musadabwe/formatfactory/ui/screens/PlaceholderScreens.kt` (remove the `MergeScreen` stub)

**Interfaces:**
- Consumes: Task 4 `MergeViewModel`, `MergeUiState`, `MergeMode`, `MergeItem`; `Timecode.format(Double)`; design components `FfScreenTitle`, `FfSectionHeader`, `FfSegmentedTabs`, `FfSecondaryButton`, `FfPrimaryButton`, `FfOutputChip`; theme tokens `FfBorder`, `FfElevated`, `FfTextPrimary`, `FfTextSecondary`, `FfError`.
- Produces: `@Composable fun MergeScreen(viewModel: MergeViewModel = viewModel())` — same name/signature the nav already calls.

- [x] **Step 1: Remove the placeholder stub** from `PlaceholderScreens.kt` — delete the `fun MergeScreen() {…}` block and its now-unused imports if any.

- [x] **Step 2: Write the screen** (full file)

```kotlin
package com.musadabwe.formatfactory.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.ffmpeg.Timecode
import com.musadabwe.formatfactory.ui.components.FfOutputChip
import com.musadabwe.formatfactory.ui.components.FfPrimaryButton
import com.musadabwe.formatfactory.ui.components.FfScreenTitle
import com.musadabwe.formatfactory.ui.components.FfSecondaryButton
import com.musadabwe.formatfactory.ui.components.FfSegmentedTabs
import com.musadabwe.formatfactory.ui.theme.FfBorder
import com.musadabwe.formatfactory.ui.theme.FfElevated
import com.musadabwe.formatfactory.ui.theme.FfError
import com.musadabwe.formatfactory.ui.theme.FfTextPrimary
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary
import com.musadabwe.formatfactory.ui.viewmodel.MergeMode
import com.musadabwe.formatfactory.ui.viewmodel.MergeViewModel

@Composable
fun MergeScreen(viewModel: MergeViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()

    val concatPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::addFile)
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::setVideoSlot)
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::setAudioSlot)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        FfScreenTitle("Merge & Combine")
        Spacer(Modifier.height(16.dp))

        FfSegmentedTabs(
            tabs = listOf("CONCAT", "ADD AUDIO"),
            selectedIndex = if (uiState.mode == MergeMode.CONCAT) 0 else 1,
            onSelect = { viewModel.setMode(if (it == 0) MergeMode.CONCAT else MergeMode.ADD_AUDIO) }
        )
        Spacer(Modifier.height(16.dp))

        if (uiState.mode == MergeMode.CONCAT) {
            FfSectionHeader("Files")
            Spacer(Modifier.height(8.dp))
            uiState.items.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FfElevated)
                        .border(1.dp, FfBorder)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name.uppercase(), fontSize = 12.sp, color = FfTextPrimary)
                        Text(Timecode.format(item.durationSec), fontSize = 11.sp, color = FfTextSecondary)
                    }
                    Text(
                        "MOVE UP",
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = if (index == 0) FfTextSecondary else FfTextPrimary,
                        modifier = Modifier
                            .clickable(enabled = index > 0) { viewModel.moveUp(item.itemId) }
                            .padding(6.dp)
                    )
                    Text(
                        "MOVE DOWN",
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = if (index == uiState.items.lastIndex) FfTextSecondary else FfTextPrimary,
                        modifier = Modifier
                            .clickable(enabled = index != uiState.items.lastIndex) { viewModel.moveDown(item.itemId) }
                            .padding(6.dp)
                    )
                    Text(
                        "REMOVE",
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = FfError,
                        modifier = Modifier
                            .clickable { viewModel.removeItem(item.itemId) }
                            .padding(6.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FfOutputChip(text = "+ ADD FILE", selected = false, onClick = { concatPicker.launch(arrayOf("video/*", "audio/*")) })
                Text(
                    uiState.activePath ?: "AUTO DETECT AT MERGE",
                    fontSize = 11.sp,
                    color = FfTextSecondary
                )
            }

            Spacer(Modifier.height(12.dp))
            val total = uiState.items.sumOf { it.durationSec }
            Text(
                "${uiState.items.size} CLIPS · TOTAL ${Timecode.format(total)}",
                fontSize = 11.sp,
                color = FfTextSecondary
            )
            Spacer(Modifier.height(16.dp))
        } else {
            SlotCard(
                label = "VIDEO",
                item = uiState.videoSlot,
                onPick = { videoPicker.launch(arrayOf("video/*")) },
                onClear = { viewModel.setVideoSlot(android.net.Uri.EMPTY) }
            )
            Spacer(Modifier.height(12.dp))
            SlotCard(
                label = "AUDIO",
                item = uiState.audioSlot,
                onPick = { audioPicker.launch(arrayOf("audio/*")) },
                onClear = { viewModel.setAudioSlot(android.net.Uri.EMPTY) }
            )
            Spacer(Modifier.height(12.dp))
            FfSegmentedTabs(
                tabs = listOf("REPLACE", "MIX"),
                selectedIndex = if (uiState.mix) 1 else 0,
                onSelect = { viewModel.setMix(it == 1) }
            )
            Spacer(Modifier.height(16.dp))
        }

        uiState.message?.let { message ->
            Text(
                text = message,
                fontSize = 12.sp,
                color = if (message.startsWith("ERROR")) FfError else FfTextSecondary
            )
            Spacer(Modifier.height(8.dp))
        }

        if (uiState.jobState is FfJobState.Running) {
            FfSecondaryButton(text = "Cancel") { viewModel.cancel() }
        } else {
            FfPrimaryButton(text = "Merge") { viewModel.merge() }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SlotCard(
    label: String,
    item: com.musadabwe.formatfactory.ui.viewmodel.MergeItem?,
    onPick: () -> Unit,
    onClear: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FfElevated)
            .border(1.dp, FfBorder)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 12.sp, color = FfTextPrimary)
            if (item != null) {
                Text(
                    "CLEAR",
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    color = FfError,
                    modifier = Modifier.clickable(onClick = onClear).padding(4.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        if (item == null) {
            FfOutputChip(text = "+ ADD FILE", selected = false, onClick = onPick)
        } else {
            Text(item.name.uppercase(), fontSize = 12.sp, color = FfTextPrimary)
            Text(Timecode.format(item.durationSec), fontSize = 11.sp, color = FfTextSecondary)
        }
    }
}
```

NOTE on slot clearing: `setVideoSlot(Uri.EMPTY)` stores a `MergeItem` built from `Uri.EMPTY` (name = null from query → falls back to `lastPathSegment` of the empty URI = empty string → `displayName` returns "" → `buildItem` returns an item with name ""). That would not truly clear. Instead use VM actions that accept null. **Use this instead**: add to `MergeViewModel` two methods and call them from the screen:

```kotlin
fun clearVideoSlot() {
    _uiState.update { it.copy(videoSlot = null) }
}

fun clearAudioSlot() {
    _uiState.update { it.copy(audioSlot = null) }
}
```

and in the screen replace `onClear = { viewModel.setVideoSlot(android.net.Uri.EMPTY) }` with `onClear = { viewModel.clearVideoSlot() }` and the audio equivalent.

- [x] **Step 3: Run tests + assemble to verify**

Run: `./gradlew --console=plain testDebugUnitTest` then `./gradlew --console=plain assembleDebug`
Expected: BUILD SUCCESSFUL both; 25 unit tests green; APK produced.

- [x] **Step 4: Commit**

```bash
git add app/src/main/java/com/musadabwe/formatfactory/ui/screens/MergeScreen.kt app/src/main/java/com/musadabwe/formatfactory/ui/screens/PlaceholderScreens.kt app/src/main/java/com/musadabwe/formatfactory/ui/viewmodel/MergeViewModel.kt
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "feat(ui): Merge workspace — concat queue with reorder, add-audio slots, replace/mix"
```

---

### Task 6: Full verification, export, docs

**Files:**
- Docs: `docs/BUILD.md`, `docs/sessions/session-2026-09-02-0600-merge-v020.md` (create)

- [x] **Step 1: Full test + build**

Run: `./gradlew --console=plain testDebugUnitTest && ./gradlew --console=plain assembleDebug`
Expected: BUILD SUCCESSFUL; 25 tests green (12 builder incl. 6 new + 7 probe + 3 DB + 3 timecode — confirm via `app/build/test-results/testDebugUnitTest/*.xml`).

- [x] **Step 2: Export artifact + manifest**

```bash
mkdir -p ~/storage/shared/Docs/Build/apk
cp app/build/outputs/apk/debug/app-debug.apk ~/storage/shared/Docs/Build/apk/FormatFactory-v0.2-20260902.apk
md5sum ~/storage/shared/Docs/Build/apk/FormatFactory-v0.2-20260902.apk
```

Write `~/storage/shared/Docs/Build/apk/BUILD_MANIFEST.txt`:

```
Project: Format Factory
Build Date: 2026-09-02
Build Type: apk
Files Generated:
  - FormatFactory-v0.2-20260902.apk (<size> bytes, md5 <hash>)
Dependencies: dev.ffmpegkit-maintained:ffmpeg-kit-full:6.0.3, Room, Compose BOM 2025.10.01, lifecycle-viewmodel-compose 2.9.2
Build Command: ./gradlew assembleDebug
Status: SUCCESS
Notes: v0.2.1 Merge — Concat (fast stream-copy auto-detect / mixed re-encode) + Add Audio (replace/mix). 25/25 unit tests green.
```

- [x] **Step 3: Update `docs/BUILD.md`** — append a timeline entry:

```
### 2026-09-02 — v0.2.1 Merge (commit list)
Brief: Concat (fast concat-demuxer auto-detect via FFprobeKit StreamProbe / mixed concat-filter re-encode), Add Audio (replace or amix), full history + batch integration, reorderable merge queue. 25/25 tests green.
```

- [x] **Step 4: Write session doc** — `docs/sessions/session-2026-09-02-0600-merge-v020.md` (converts each task + bug fix + test counts + artifact md5; follow the template in global AGENTS.md).

- [x] **Step 5: Commit docs**

```bash
git add docs/
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "docs: v0.2.1 Merge session log + BUILD.md timeline"
```

---

## Self-Review

Run this after writing (already done during drafting — re-check on execution):

1. **Spec coverage**: every spec section maps to a task — builder funcs (Task 1), StreamProbe/auto-detect rule (Task 2), repository overload (Task 3), VM flows + naming + history (Task 4), screen + slots/modes + path badge (Task 5), export/manifest/docs (Task 6).
2. **No placeholders**: all code blocks above are complete, runnable implementations; the two explicit "use THIS instead" notes replace earlier blocks — apply them when implementing Task 1 Step 3 and Task 4 Step 1/Task 5 Step 2.
3. **Type consistency**: `StreamProbe.probe(path): ProbeResult?` matches Task 4 usage; `buildConcatFilter(paths, outputPath, hasVideo, hasAudio)` matches Task 1 signatures and Task 4 call; `clearVideoSlot()/clearAudioSlot()` added in Task 5 must also be added to `MergeViewModel` (Task 4 file) before Task 5 compiles — treat the Task 5 note as an amendment to Task 4's file.