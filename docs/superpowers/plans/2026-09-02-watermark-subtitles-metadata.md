# v0.3 Implementation Plan — Watermark, Subtitles, Metadata

> **Status: COMPLETED** — All 9 tasks implemented and shipped in v0.3 (2026-09-02), with deferred minor cleanup in v0.3.1 (2026-09-03). 60/60 unit tests green. Full device smoke test on OPPO PCLM50 — all 7 screens PASS, zero crashes.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Add three independent video/audio processing features — watermark/overlay, subtitle handling (soft/hard/extract/remove), and a metadata editor — to Format Factory.

**Architecture:** Pure command builders are added to the existing `FFmpegCommandBuilder` object (TDD, exact-vector asserts). `ProbeResult`/`StreamProbe` gains format/bitrate/duration for the metadata editor's read-only info card. Three new ViewModels (`Watermark`, `Subtitle`, `Metadata`) each cache SAF input(s) → build a command → execute via the singleton `FFmpegRepository` raw-command overload → export → record history, mirroring `MergeViewModel`. The Convert screen's tab bar becomes a constant 4-tab `VIDEO | AUDIO | EFFECTS | GIF`; EFFECTS shows a new `WatermarkSubtitleScreen` (video mode only). `MetadataScreen` is a new nav route off MORE.

**Tech Stack:** Kotlin, Jetpack Compose, Material3, Navigation Compose, Room (history), FFmpegKit full 6.0.3 (`dev.ffmpegkit-maintained`), FFprobeKit (bundled), MediaStore.

**Spec:** `docs/superpowers/specs/2026-09-02-watermark-subtitles-metadata-design.md` — read it alongside this plan. The review-fix commit `8c7481f` amended that same spec; those amendments are baked into this plan (burn-in path escaping order, `-map 0:a -map 1:v` cover-art mapping, constant 4-tab EFFECTS bar, drawtext escaping order, `.srt` enforcement in EXTRACT, `year→date` metadata key, shared-input decision).

## Global Constraints

- Reuse existing design-system components and theme tokens (`ui/components/Design.kt`, `ui/theme/*`) — uppercase text-only, zero radii, no icons.
- `FFmpegKit` touched ONLY inside `FFmpegRepository`; `FFprobeKit` touched ONLY inside `StreamProbe`.
- Command strings are built by pure functions; unit tests assert **exact** vectors.
- History recorded only on terminal states (DONE / ERROR), wrapped in try/catch so it never breaks an operation (Convert/Trim/Merge pattern).
- Cache every SAF source into `getApplication<Application>().cacheDir` before ffmpeg (real file paths required, Convert/Trim/Merge pattern).
- Every `execute` call on the repository uses the **raw-command overload** `FFmpegRepository.instance.execute(command, outputPath, totalDurationSec)` (added in v0.2.1, exists today) — the watermark/subtitle/metadata builders return full strings, not `Request`.
- Export via `ExportHelper.exportToMediaStore(app, source: File, displayName: String, category: ExportCategory)`; durations via `MediaDuration.ofUri(app, uri): Double?`; file names via the `displayName(Uri)` content-resolver query pattern.
- All units are **v0.3 defaults from the approved spec** (see each ViewModel task): `WatermarkMode`, `SubtitleMode`, positions, colors, opacity 0.7f, font sizes 24/20, time format `hms`.
- Re-encode outputs add `-movflags +faststart` when the output is `.mp4` (matches `build()` and every merge builder). Exception: the **metadata** builder never adds faststart (spec §2.3: "Always `-c copy`"; cover-art example shows none) — documented deviation.
- Filter values that may contain a space (drawtext with spatial text, subtitles with a spatial path) are wrapped in literal double quotes for FFmpegKit's tokenizer, exactly as `buildGif` wraps its `-filter_complex`. Space-free filters (overlay expressions, subtitle embed/remove paths without spaces) are not quoted.
- Build in Termux via `./gradlew --console=plain ...`. If KSP/sqlite flakes: `pkill -9 -f "GradleDaemon|KotlinCompileDaemon"; rm -rf .kotlin app/build build .gradle` then rebuild (project AGENTS.md). Keep bash `sleep`s ≤ ~100s.
- Artifacts export to `docs/build/` (gitignored) with a `BUILD_MANIFEST.txt`, named `FormatFactory-v0.3-<YYYY-MM-DD>.apk` (canonical location per project AGENTS.md and prior v0.2 APKs).

---

### Task 1: Watermark command builders + position/color enums (TDD)

**Files:**
- Modify: `app/src/main/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilder.kt` (append enums, helpers, builders)
- Test: `app/src/test/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilderTest.kt`

**Interfaces:**
- Produces (used by Task 5):
  - `enum class WatermarkPosition(val overlayX: String, val overlayY: String)` — 8 values per spec §2.1 (TOP_LEFT, TOP_CENTER, TOP_RIGHT, LEFT, CENTER, RIGHT, BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT).
  - `enum class WatermarkColor(val ffmpegName: String)` — WHITE/`white`, BLACK/`black`, RED/`red`, YELLOW/`yellow`.
  - `fun buildWatermarkImage(videoPath: String, imagePath: String, outputPath: String, position: WatermarkPosition): String`
  - `fun buildWatermarkText(videoPath: String, outputPath: String, text: String, fontSize: Int, color: WatermarkColor, position: WatermarkPosition, opacity: Float): String`
  - `fun buildWatermarkTimestamp(videoPath: String, outputPath: String, timeFormat: String, fontSize: Int, position: WatermarkPosition, opacity: Float): String`

- [x] **Step 1: Write the failing tests** — append to `FFmpegCommandBuilderTest.kt`:

```kotlin
@Test
fun watermarkImage_overlayCentered_reEncodes() {
    val cmd = FFmpegCommandBuilder.buildWatermarkImage(
        videoPath = "/v.mp4",
        imagePath = "/wm.png",
        outputPath = "/out.mp4",
        position = FFmpegCommandBuilder.WatermarkPosition.CENTER
    )
    assertEquals(
        "-y -i /v.mp4 -i /wm.png -filter_complex " +
            "[0:v][1:v]overlay=(main_w-overlay_w)/2:(main_h-overlay_h)/2:format=auto " +
            "-c:v libx264 -crf 23 -c:a copy -movflags +faststart /out.mp4",
        cmd
    )
}

@Test
fun watermarkImage_bottomRight_positionExpressions() {
    val cmd = FFmpegCommandBuilder.buildWatermarkImage(
        videoPath = "/v.mp4", imagePath = "/wm.png", outputPath = "/out.mp4",
        position = FFmpegCommandBuilder.WatermarkPosition.BOTTOM_RIGHT
    )
    assertEquals(
        "-y -i /v.mp4 -i /wm.png -filter_complex " +
            "[0:v][1:v]overlay=main_w-overlay_w-10:main_h-overlay_h-10:format=auto " +
            "-c:v libx264 -crf 23 -c:a copy -movflags +faststart /out.mp4",
        cmd
    )
}

@Test
fun watermarkText_escapesCharsAndPosition() {
    val cmd = FFmpegCommandBuilder.buildWatermarkText(
        videoPath = "/v.mp4", outputPath = "/out.mp4",
        text = "Hello, World: 100%", fontSize = 24,
        color = FFmpegCommandBuilder.WatermarkColor.WHITE,
        position = FFmpegCommandBuilder.WatermarkPosition.TOP_LEFT,
        opacity = 0.7f
    )
    assertEquals(
        "-y -i /v.mp4 -vf \"drawtext=text='Hello, World\\: 100%%':fontsize=24:" +
            "fontcolor=white:x=10:y=10:alpha=0.7\" " +
            "-c:v libx264 -crf 23 -c:a copy -movflags +faststart /out.mp4",
        cmd
    )
}

@Test
fun watermarkText_stripsNewlinesToSpaces() {
    val cmd = FFmpegCommandBuilder.buildWatermarkText(
        videoPath = "/v.mp4", outputPath = "/out.mp4",
        text = "line1\nline2", fontSize = 24,
        color = FFmpegCommandBuilder.WatermarkColor.RED,
        position = FFmpegCommandBuilder.WatermarkPosition.CENTER,
        opacity = 1f
    )
    assertEquals(
        "-y -i /v.mp4 -vf \"drawtext=text='line1 line2':fontsize=24:" +
            "fontcolor=red:x=(main_w-overlay_w)/2:y=(main_h-overlay_h)/2:alpha=1\" " +
            "-c:v libx264 -crf 23 -c:a copy -movflags +faststart /out.mp4",
        cmd
    )
}

@Test
fun watermarkTimestamp_hmsBody() {
    val cmd = FFmpegCommandBuilder.buildWatermarkTimestamp(
        videoPath = "/v.mp4", outputPath = "/out.mp4",
        timeFormat = "hms", fontSize = 20,
        position = FFmpegCommandBuilder.WatermarkPosition.TOP_CENTER,
        opacity = 0.5f
    )
    assertEquals(
        "-y -i /v.mp4 -vf \"drawtext=text='%{pts\\:hms}':fontsize=20:fontcolor=white:" +
            "x=(main_w-overlay_w)/2:y=10:alpha=0.5\" " +
            "-c:v libx264 -crf 23 -c:a copy -movflags +faststart /out.mp4",
        cmd
    )
}
```

- [x] **Step 2: Run tests to verify they fail**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: compilation fails — `Unresolved reference 'buildWatermarkImage'` and `WatermarkPosition`.

- [x] **Step 3: Implement the enums, helpers, and builders** — append to `FFmpegCommandBuilder.kt` (before the closing brace):

```kotlin
enum class WatermarkPosition(val overlayX: String, val overlayY: String) {
    TOP_LEFT("10", "10"),
    TOP_CENTER("(main_w-overlay_w)/2", "10"),
    TOP_RIGHT("main_w-overlay_w-10", "10"),
    LEFT("10", "(main_h-overlay_h)/2"),
    CENTER("(main_w-overlay_w)/2", "(main_h-overlay_h)/2"),
    RIGHT("main_w-overlay_w-10", "(main_h-overlay_h)/2"),
    BOTTOM_LEFT("10", "main_h-overlay_h-10"),
    BOTTOM_CENTER("(main_w-overlay_w)/2", "main_h-overlay_h-10"),
    BOTTOM_RIGHT("main_w-overlay_w-10", "main_h-overlay_h-10")
}

enum class WatermarkColor(val ffmpegName: String) {
    WHITE("white"), BLACK("black"), RED("red"), YELLOW("yellow")
}

fun buildWatermarkImage(
    videoPath: String,
    imagePath: String,
    outputPath: String,
    position: WatermarkPosition
): String {
    val filter = "[0:v][1:v]overlay=${position.overlayX}:${position.overlayY}:format=auto"
    val arg = mutableListOf(
        "-y", "-i", videoPath, "-i", imagePath,
        "-filter_complex", filter,
        "-c:v", "libx264", "-crf", "23", "-c:a", "copy"
    )
    if (outputPath.endsWith(".mp4", ignoreCase = true)) arg.addAll(listOf("-movflags", "+faststart"))
    arg.add(outputPath)
    return arg.joinToString(" ")
}

fun buildWatermarkText(
    videoPath: String,
    outputPath: String,
    text: String,
    fontSize: Int,
    color: WatermarkColor,
    position: WatermarkPosition,
    opacity: Float
): String {
    val escaped = escapeDrawtext(text)
    val filter = "drawtext=text='$escaped':fontsize=$fontSize:fontcolor=${color.ffmpegName}" +
        ":x=${position.overlayX}:y=${position.overlayY}:alpha=${trimmed(opacity)}"
    val arg = mutableListOf(
        "-y", "-i", videoPath,
        "-vf", "\"$filter\"",
        "-c:v", "libx264", "-crf", "23", "-c:a", "copy"
    )
    if (outputPath.endsWith(".mp4", ignoreCase = true)) arg.addAll(listOf("-movflags", "+faststart"))
    arg.add(outputPath)
    return arg.joinToString(" ")
}

fun buildWatermarkTimestamp(
    videoPath: String,
    outputPath: String,
    timeFormat: String,
    fontSize: Int,
    position: WatermarkPosition,
    opacity: Float
): String {
    // timeFormat is the body of the pts expansion, e.g. "hms" -> %{pts\:hms}
    val filter = "drawtext=text='%{pts\\:$timeFormat}':fontsize=$fontSize:fontcolor=white" +
        ":x=${position.overlayX}:y=${position.overlayY}:alpha=${trimmed(opacity)}"
    val arg = mutableListOf(
        "-y", "-i", videoPath,
        "-vf", "\"$filter\"",
        "-c:v", "libx264", "-crf", "23", "-c:a", "copy"
    )
    if (outputPath.endsWith(".mp4", ignoreCase = true)) arg.addAll(listOf("-movflags", "+faststart"))
    arg.add(outputPath)
    return arg.joinToString(" ")
}

private fun escapeDrawtext(text: String): String {
    // Order matters: \ first, then ' then : then %. Line breaks compressed to spaces (v0.3).
    return text
        .replace("\r", " ")
        .replace("\n", " ")
        .replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace(":", "\\:")
        .replace("%", "%%")
}
```

> **Drawtext quoting note:** the whole `drawtext=...` filter is wrapped in literal `"` so FFmpegKit's tokenizer keeps escaped text that contains spaces as a single `-vf` argument — the same mechanism `buildGif` already relies on for its `-filter_complex`. The single quotes around `text='...'` are literal drawtext value characters and survive tokenization untouched.

- [x] **Step 4: Run tests to verify they pass**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: BUILD SUCCESSFUL; `FFmpegCommandBuilderTest` now 21 tests (16 existing + 5 new), 0 failures.

- [x] **Step 5: Commit**

```bash
git add app/src/main/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilder.kt app/src/test/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilderTest.kt
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "feat(ffmpeg): watermark image/text/timestamp builders with drawtext escaping (TDD)"
```

---

### Task 2: Subtitle command builders (TDD) — path escaping + .srt enforcement

**Files:**
- Modify: `app/src/main/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilder.kt` (append subtitle builders + path escape helper)
- Test: `app/src/test/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilderTest.kt`

**Interfaces:**
- Consumes: `trimmed(Float)` private helper (already in `build()`, reuse).
- Produces (used by Task 5):
  - `fun buildSubtitleEmbed(videoPath: String, subtitlePath: String, outputPath: String, outputIsMp4: Boolean): String`
  - `fun buildSubtitleBurnIn(videoPath: String, subtitlePath: String, outputPath: String): String`
  - `fun buildSubtitleExtract(videoPath: String, outputPath: String): String` — **enforces `.srt` extension**
  - `fun buildSubtitleRemove(videoPath: String, outputPath: String): String`

- [x] **Step 1: Write the failing tests** — append to `FFmpegCommandBuilderTest.kt`:

```kotlin
@Test
fun subtitleEmbed_mp4_usesMovText() {
    val cmd = FFmpegCommandBuilder.buildSubtitleEmbed(
        videoPath = "/v.mp4", subtitlePath = "/sub.srt",
        outputPath = "/out.mp4", outputIsMp4 = true
    )
    assertEquals(
        "-y -i /v.mp4 -i /sub.srt -map 0:v -map 0:a -map 1:s -c copy " +
            "-c:s mov_text -movflags +faststart /out.mp4",
        cmd
    )
}

@Test
fun subtitleEmbed_mkv_usesSrtCodec() {
    val cmd = FFmpegCommandBuilder.buildSubtitleEmbed(
        videoPath = "/v.mkv", subtitlePath = "/sub.srt",
        outputPath = "/out.mkv", outputIsMp4 = false
    )
    assertEquals(
        "-y -i /v.mkv -i /sub.srt -map 0:v -map 0:a -map 1:s -c copy -c:s srt /out.mkv",
        cmd
    )
}

@Test
fun subtitleBurnIn_escapesSpaceAndColonPath() {
    val cmd = FFmpegCommandBuilder.buildSubtitleBurnIn(
        videoPath = "/v.mp4",
        subtitlePath = "/data/user/cache/out:dir/sub title (1).srt",
        outputPath = "/out.mp4"
    )
    assertEquals(
        "-y -i /v.mp4 -vf \"subtitles=/data/user/cache/out\\:dir/sub title (1).srt\" " +
            "-c:v libx264 -crf 23 -c:a copy -movflags +faststart /out.mp4",
        cmd
    )
}

@Test
fun subtitleBurnIn_escapesBrackets() {
    val cmd = FFmpegCommandBuilder.buildSubtitleBurnIn(
        videoPath = "/v.mp4",
        subtitlePath = "/cache/My [Track] file.srt",
        outputPath = "/out.mp4"
    )
    assertEquals(
        "-y -i /v.mp4 -vf \"subtitles=/cache/My \\[Track\\] file.srt\" " +
            "-c:v libx264 -crf 23 -c:a copy -movflags +faststart /out.mp4",
        cmd
    )
}

@Test
fun subtitleExtract_enforcesSrtExtension() {
    val cmd = FFmpegCommandBuilder.buildSubtitleExtract("/v.mkv", "/out")
    assertEquals("-y -i /v.mkv -map 0:s:0 /out.srt", cmd)
}

@Test
fun subtitleExtract_keepsSrtExtensionWhenAlreadySrt() {
    val cmd = FFmpegCommandBuilder.buildSubtitleExtract("/v.mkv", "/out.srt")
    assertEquals("-y -i /v.mkv -map 0:s:0 /out.srt", cmd)
}

@Test
fun subtitleRemove_stripsSubtitleStreams() {
    val cmd = FFmpegCommandBuilder.buildSubtitleRemove("/v.mp4", "/out.mp4")
    assertEquals("-y -i /v.mp4 -sn -c copy -movflags +faststart /out.mp4", cmd)
}
```

- [x] **Step 2: Run tests to verify they fail**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: compilation fails — `Unresolved reference 'buildSubtitleEmbed'`.

- [x] **Step 3: Implement the subtitle builders** — append to `FFmpegCommandBuilder.kt` (before the closing brace):

```kotlin
fun buildSubtitleEmbed(
    videoPath: String,
    subtitlePath: String,
    outputPath: String,
    outputIsMp4: Boolean
): String {
    val srtCodec = if (outputIsMp4) "mov_text" else "srt"
    val arg = mutableListOf(
        "-y", "-i", videoPath, "-i", subtitlePath,
        "-map", "0:v", "-map", "0:a", "-map", "1:s",
        "-c", "copy", "-c:s", srtCodec
    )
    if (outputIsMp4) arg.addAll(listOf("-movflags", "+faststart"))
    arg.add(outputPath)
    return arg.joinToString(" ")
}

fun buildSubtitleBurnIn(videoPath: String, subtitlePath: String, outputPath: String): String {
    val escaped = escapeSubtitlePath(subtitlePath)
    val arg = mutableListOf(
        "-y", "-i", videoPath,
        "-vf", "\"subtitles=$escaped\"",
        "-c:v", "libx264", "-crf", "23", "-c:a", "copy"
    )
    if (outputPath.endsWith(".mp4", ignoreCase = true)) arg.addAll(listOf("-movflags", "+faststart"))
    arg.add(outputPath)
    return arg.joinToString(" ")
}

fun buildSubtitleExtract(videoPath: String, outputPath: String): String {
    // Extraction is always SubRip; force the .srt extension no matter what the caller passes.
    val srtOut = if (outputPath.endsWith(".srt", ignoreCase = true)) outputPath else "$outputPath.srt"
    return "-y -i $videoPath -map 0:s:0 $srtOut"
}

fun buildSubtitleRemove(videoPath: String, outputPath: String): String {
    val arg = mutableListOf("-y", "-i", videoPath, "-sn", "-c", "copy")
    if (outputPath.endsWith(".mp4", ignoreCase = true)) arg.addAll(listOf("-movflags", "+faststart"))
    arg.add(outputPath)
    return arg.joinToString(" ")
}

private fun escapeSubtitlePath(path: String): String {
    // Order matters: \ first, then : then [ then ].
    return path
        .replace("\\", "\\\\")
        .replace(":", "\\:")
        .replace("[", "\\[")
        .replace("]", "\\]")
}
```

> **Burn-in quoting:** the subtitle filter is wrapped in literal `"` so a space in the escaped path survives FFmpegKit tokenization as one `-vf` argument (same as watermark/drawtext and `buildGif`). The `\:` escaping handles SAF cache paths that contain colons; `\[`/`\]` protect literal brackets from the filter graph parser. A space is preserved as-is (it is not an ffmpeg filter-graph metacharacter; the double quotes contain it).

- [x] **Step 4: Run tests to verify they pass**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: BUILD SUCCESSFUL; `FFmpegCommandBuilderTest` now 28 tests (21 + 7), 0 failures.

- [x] **Step 5: Commit**

```bash
git add app/src/main/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilder.kt app/src/test/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilderTest.kt
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "feat(ffmpeg): subtitle embed/burn/extract/remove builders, path escaping + .srt enforcement (TDD)"
```

---

### Task 3: Metadata command builder + MetadataSet (TDD) — date key + cover-art mapping

**Files:**
- Modify: `app/src/main/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilder.kt` (append `MetadataSet` data class + `buildMetadataEdit`)
- Test: `app/src/test/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilderTest.kt`

**Interfaces:**
- Produces (used by Task 6):
  - `data class MetadataSet(title, artist, album, year, genre, comment, track: String? = null, coverArtPath: String? = null, stripAll: Boolean = false)`
  - `fun buildMetadataEdit(inputPath: String, outputPath: String, metadata: MetadataSet): String`

- [x] **Step 1: Write the failing tests** — append to `FFmpegCommandBuilderTest.kt`:

```kotlin
@Test
fun metadataEdit_emitsNonNullFieldsOmitsNulls() {
    val cmd = FFmpegCommandBuilder.buildMetadataEdit(
        inputPath = "/in.mp3", outputPath = "/out.mp3",
        metadata = FFmpegCommandBuilder.MetadataSet(
            title = "My Title", artist = "Artist", album = "Album",
            genre = "Rock", comment = "Comment", track = "7"
        )
    )
    assertEquals(
        "-y -i /in.mp3 -metadata title=\"My Title\" -metadata artist=\"Artist\" " +
            "-metadata album=\"Album\" -metadata genre=\"Rock\" " +
            "-metadata comment=\"Comment\" -metadata track=\"7\" -c copy /out.mp3",
        cmd
    )
}

@Test
fun metadataEdit_yearMapsToDateKey() {
    val cmd = FFmpegCommandBuilder.buildMetadataEdit(
        inputPath = "/in.mp3", outputPath = "/out.mp3",
        metadata = FFmpegCommandBuilder.MetadataSet(year = "2024")
    )
    assertEquals("-y -i /in.mp3 -metadata date=\"2024\" -c copy /out.mp3", cmd)
}

@Test
fun metadataEdit_stripAllEmitsMapMetadata() {
    val cmd = FFmpegCommandBuilder.buildMetadataEdit(
        inputPath = "/in.mp3", outputPath = "/out.mp3",
        metadata = FFmpegCommandBuilder.MetadataSet(stripAll = true)
    )
    assertEquals("-y -i /in.mp3 -map_metadata -1 -c copy /out.mp3", cmd)
}

@Test
fun metadataEdit_stripAllIgnoresOtherFields() {
    val cmd = FFmpegCommandBuilder.buildMetadataEdit(
        inputPath = "/in.mp3", outputPath = "/out.mp3",
        metadata = FFmpegCommandBuilder.MetadataSet(title = "X", stripAll = true)
    )
    assertEquals("-y -i /in.mp3 -map_metadata -1 -c copy /out.mp3", cmd)
}

@Test
fun metadataEdit_withCoverArt_mapsAudioAndCoverOnly() {
    val cmd = FFmpegCommandBuilder.buildMetadataEdit(
        inputPath = "/in.mp4", outputPath = "/out.mp4",
        metadata = FFmpegCommandBuilder.MetadataSet(title = "T", coverArtPath = "/cover.jpg")
    )
    assertEquals(
        "-y -i /in.mp4 -i /cover.jpg -map 0:a -map 1:v " +
            "-metadata title=\"T\" -metadata:s:v:0 title=\"Album Cover\" " +
            "-metadata:s:v:0 comment=\"Cover (front)\" -c copy /out.mp4",
        cmd
    )
}

@Test
fun metadataEdit_allEmpty_isCopyReMux() {
    val cmd = FFmpegCommandBuilder.buildMetadataEdit(
        inputPath = "/in.mp3", outputPath = "/out.mp3",
        metadata = FFmpegCommandBuilder.MetadataSet()
    )
    assertEquals("-y -i /in.mp3 -c copy /out.mp3", cmd)
}
```

- [x] **Step 2: Run tests to verify they fail**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: compilation fails — `Unresolved reference 'MetadataSet'`.

- [x] **Step 3: Implement `MetadataSet` + `buildMetadataEdit`** — append to `FFmpegCommandBuilder.kt` (before the closing brace):

```kotlin
data class MetadataSet(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val year: String? = null,
    val genre: String? = null,
    val comment: String? = null,
    val track: String? = null,
    val coverArtPath: String? = null,
    val stripAll: Boolean = false
)

fun buildMetadataEdit(inputPath: String, outputPath: String, metadata: MetadataSet): String {
    val arg = mutableListOf("-y", "-i", inputPath)
    if (metadata.stripAll) {
        arg.addAll(listOf("-map_metadata", "-1"))
    } else {
        metadata.coverArtPath?.let {
            arg.addAll(listOf("-i", it, "-map", "0:a", "-map", "1:v"))
        }
        val pairs = mutableListOf<Pair<String, String>>()
        metadata.title?.let { pairs += "title" to it }
        metadata.artist?.let { pairs += "artist" to it }
        metadata.album?.let { pairs += "album" to it }
        // FFmpeg's tag key for year is "date" (ID3 TDRC).
        metadata.year?.let { pairs += "date" to it }
        metadata.genre?.let { pairs += "genre" to it }
        metadata.comment?.let { pairs += "comment" to it }
        metadata.track?.let { pairs += "track" to it }
        pairs.forEach { (key, value) -> arg.addAll(listOf("-metadata", "$key=\"$value\"")) }
        if (metadata.coverArtPath != null) {
            arg.addAll(
                listOf(
                    "-metadata:s:v:0", "title=\"Album Cover\"",
                    "-metadata:s:v:0", "comment=\"Cover (front)\""
                )
            )
        }
    }
    arg.addAll(listOf("-c", "copy"))
    arg.add(outputPath)
    return arg.joinToString(" ")
}
```

> **Cover-art mapping (review fix #2):** the cover path maps `-map 0:a -map 1:v` — only the audio stream from input 0 (never `-map 0`, which would include any pre-existing embedded art and create a duplicate video stream) plus the cover image as the sole video stream. Stream index is `:v:0` (first video in the output), not `:v:1`.
> **Year key (review fix #6):** `-metadata year=` would set a nonstandard tag; FFmpeg uses `date` for year (ID3 TDRC), so `year` emits `-metadata date="..."`.

- [x] **Step 4: Run tests to verify they pass**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: BUILD SUCCESSFUL; `FFmpegCommandBuilderTest` now 34 tests (28 + 6), 0 failures.

- [x] **Step 5: Commit**

```bash
git add app/src/main/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilder.kt app/src/test/java/com/musadabwe/formatfactory/data/ffmpeg/FFmpegCommandBuilderTest.kt
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "feat(ffmpeg): metadata edit builder, year->date key, cover-art stream mapping (TDD)"
```

---

### Task 4: Extend ProbeResult/StreamProbe with format, bitrate, duration (TDD)

**Files:**
- Modify: `app/src/main/java/com/musadabwe/formatfactory/data/media/StreamProbe.kt`
- Modify: `app/src/test/java/com/musadabwe/formatfactory/data/media/StreamProbeTest.kt`

**Interfaces:**
- Consumes: (none — pure extension)
- Produces (used by Task 6):
  - `data class ProbeResult(video: StreamInfo?, audio: StreamInfo?, format: String? = null, bitrate: String? = null, durationSec: Double? = null)`
  - `object StreamProbe.probe(path: String): ProbeResult?` — now also fills `format`, `bitrate`, `durationSec` from FFprobeKit `MediaInformation`.

- [x] **Step 1: Write the failing tests** — extend `StreamProbeTest`:

```kotlin
@Test
fun sameParams_ignoresMetadataOnlyDifferences() {
    val r1 = ProbeResult(
        video = video("h264", 1920, 1080), audio = audio("aac", 48000, 2),
        format = "mov,mp4,m4a,3gp,3g2,mj2", bitrate = "1000000", durationSec = 10.0
    )
    val r2 = ProbeResult(video = video("h264", 1920, 1080), audio = audio("aac", 48000, 2))
    assertTrue(StreamProbe.sameParams(listOf(r1, r2)))
}

@Test
fun probeResult_defaults_areNull() {
    val r = ProbeResult(video = video("h264", 1920, 1080), audio = audio("aac", 48000, 2))
    assertEquals(null, r.format)
    assertEquals(null, r.bitrate)
    assertEquals(null, r.durationSec)
}
```

- [x] **Step 2: Run tests to verify they fail**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: compilation fails — `Unresolved reference 'format'` (ProbeResult has no such constructor param yet).

- [x] **Step 3: Implement the extension** — update `ProbeResult` and `probe`:

```kotlin
data class ProbeResult(
    val video: StreamInfo?,
    val audio: StreamInfo?,
    val format: String? = null,
    val bitrate: String? = null,
    val durationSec: Double? = null
)
```

And inside `StreamProbe.probe`, after building `audio`, before the `if (video == null && audio == null)` return, populate from the raw `MediaInformation`:

```kotlin
val format = info.format
val bitrate = info.bitrate
val durationSec = info.duration?.toDoubleOrNull()
if (video == null && audio == null) null else ProbeResult(video, audio, format, bitrate, durationSec)
```

> Keep the existing `probe` return type `ProbeResult?` and the existing `if (video == null && audio == null) return null` guard. `info.format` and `info.bitrate` are `String?`; on Android `MediaInformation.getDuration()` returns a `String` in **seconds** (e.g. `"31.180000"`), so parse with `toDoubleOrNull()` — do **not** use `getNumberProperty("duration")`, which returns a `Long` on Android. The `sameParams` functions only compare `video`/`audio`, so the added fields never affect concat auto-detection.

- [x] **Step 4: Run tests to verify they pass**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: BUILD SUCCESSFUL; `StreamProbeTest` now 9 tests (7 + 2), all green.

- [x] **Step 5: Commit**

```bash
git add app/src/main/java/com/musadabwe/formatfactory/data/media/StreamProbe.kt app/src/test/java/com/musadabwe/formatfactory/data/media/StreamProbeTest.kt
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "feat(media): ProbeResult exposes format/bitrate/duration for metadata editor"
```

---

### Task 5: WatermarkViewModel + SubtitleViewModel

**Files:**
- Create: `app/src/main/java/com/musadabwe/formatfactory/ui/viewmodel/WatermarkViewModel.kt`
- Create: `app/src/main/java/com/musadabwe/formatfactory/ui/viewmodel/SubtitleViewModel.kt`

**Interfaces:**
- Consumes: Task 1 watermark builders, Task 2 subtitle builders, `FFmpegRepository.instance` raw-command overload, `MediaDuration.ofUri`, `ExportHelper.exportToMediaStore`, `FormatFactoryDb.historyDao()`, `HistoryEntry`, `FfJobState`, `ExportCategory`.
- Produces (used by Task 7):
  - `enum class WatermarkMode { IMAGE, TEXT, TIMESTAMP }`
  - `enum class SubtitleMode { SOFT, HARD, EXTRACT, REMOVE }`
  - `data class WatermarkUiState(inputUri, inputName, mode, imageUri, imageName, text, fontSize, textColor, position, opacity, timeFormat, jobState, message)` — defaults from spec §3.1.
  - `data class SubtitleUiState(inputUri, inputName, mode, subtitleUri, subtitleName, jobState, message)`
  - Both ViewModels expose `uiState: StateFlow<...>` and actions as specified below.

> **Shared input (review fix #7 / spec §3.5):** `WatermarkViewModel` and `SubtitleViewModel` each own their `inputUri`. Switching between the two sub-tabs re-picks a file. This is intentional for v0.3 — watermark and subtitle operations are independent (one pass applies watermark OR subtitles, not both), so sharing state adds complexity without benefit. Do not attempt to share state.

- [x] **Step 1: Write `WatermarkViewModel`** (full file) — following the `GifViewModel`/`MergeViewModel` state collection + cache→command→execute→export→history pattern:

```kotlin
package com.musadabwe.formatfactory.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musadabwe.formatfactory.data.db.FormatFactoryDb
import com.musadabwe.formatfactory.data.export.ExportHelper
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.WatermarkColor
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.WatermarkPosition
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegRepository
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.media.ExportCategory
import com.musadabwe.formatfactory.data.media.MediaDuration
import com.musadabwe.formatfactory.data.model.HistoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class WatermarkMode { IMAGE, TEXT, TIMESTAMP }

data class WatermarkUiState(
    val inputUri: Uri? = null,
    val inputName: String? = null,
    val mode: WatermarkMode = WatermarkMode.IMAGE,
    val imageUri: Uri? = null,
    val imageName: String? = null,
    val text: String = "",
    val fontSize: Int = 24,
    val textColor: WatermarkColor = WatermarkColor.WHITE,
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
    val opacity: Float = 0.7f,
    val timeFormat: String = "hms",
    val timestampFontSize: Int = 20,
    val jobState: FfJobState = FfJobState.Idle,
    val message: String? = null
)

class WatermarkViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FFmpegRepository.instance
    private val _uiState = MutableStateFlow(WatermarkUiState())
    val uiState: StateFlow<WatermarkUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.state.collect { job ->
                when (job) {
                    is FfJobState.Completed -> export(job.outputPath)
                    is FfJobState.Failed -> {
                        recordHistory("ERROR", output = null)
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

    fun pickFile(uri: Uri) = _uiState.update {
        it.copy(inputUri = uri, inputName = displayName(uri) ?: uri.lastPathSegment, message = null)
    }

    fun pickImage(uri: Uri) = _uiState.update {
        it.copy(imageUri = uri, imageName = displayName(uri) ?: uri.lastPathSegment, message = null)
    }

    fun setMode(mode: WatermarkMode) = _uiState.update { it.copy(mode = mode) }
    fun setText(text: String) = _uiState.update { it.copy(text = text) }
    fun setFontSize(size: Int) = _uiState.update { it.copy(fontSize = size.coerceIn(12, 72)) }
    fun setTimestampFontSize(size: Int) = _uiState.update { it.copy(timestampFontSize = size.coerceIn(12, 72)) }
    fun setTextColor(color: WatermarkColor) = _uiState.update { it.copy(textColor = color) }
    fun setPosition(position: WatermarkPosition) = _uiState.update { it.copy(position = position) }
    fun setOpacity(opacity: Float) = _uiState.update { it.copy(opacity = opacity.coerceIn(0f, 1f)) }
    fun setTimeFormat(fmt: String) = _uiState.update { it.copy(timeFormat = fmt) }

    fun apply() {
        val state = _uiState.value
        if (state.inputUri == null) {
            _uiState.update { it.copy(message = "SELECT A VIDEO FILE FIRST") }
            return
        }
        when (state.mode) {
            WatermarkMode.IMAGE -> if (state.imageUri == null) {
                _uiState.update { it.copy(message = "SELECT AN IMAGE TO OVERLAY") }
                return
            }

            WatermarkMode.TEXT -> if (state.text.isBlank()) {
                _uiState.update { it.copy(message = "ENTER WATERMARK TEXT") }
                return
            }

            WatermarkMode.TIMESTAMP -> Unit
        }
        if (state.jobState is FfJobState.Running) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runApply(state) }
            if (result != null) _uiState.update { it.copy(message = result) }
        }
    }

    fun cancel() = repository.cancel()

    private fun runApply(state: WatermarkUiState): String? {
        val app = getApplication<Application>()
        val cacheDir = app.cacheDir
        val stamp = System.currentTimeMillis()
        val inputFile = File(cacheDir, "wm_in_$stamp.src")
        app.contentResolver.openInputStream(state.inputUri!!)?.use { input ->
            inputFile.outputStream().use { out -> input.copyTo(out) }
        } ?: return "CANNOT READ SELECTED FILE"

        val outputFile = File(cacheDir, "wm_out_$stamp.mp4")
        val command: String = when (state.mode) {
            WatermarkMode.IMAGE -> {
                val imageFile = File(cacheDir, "wm_img_$stamp.src")
                app.contentResolver.openInputStream(state.imageUri!!)?.use { input ->
                    imageFile.outputStream().use { out -> input.copyTo(out) }
                } ?: return "CANNOT READ SELECTED IMAGE"
                FFmpegCommandBuilder.buildWatermarkImage(
                    videoPath = inputFile.absolutePath,
                    imagePath = imageFile.absolutePath,
                    outputPath = outputFile.absolutePath,
                    position = state.position
                )
            }

            WatermarkMode.TEXT -> FFmpegCommandBuilder.buildWatermarkText(
                videoPath = inputFile.absolutePath,
                outputPath = outputFile.absolutePath,
                text = state.text,
                fontSize = state.fontSize,
                color = state.textColor,
                position = state.position,
                opacity = state.opacity
            )

            WatermarkMode.TIMESTAMP -> FFmpegCommandBuilder.buildWatermarkTimestamp(
                videoPath = inputFile.absolutePath,
                outputPath = outputFile.absolutePath,
                timeFormat = state.timeFormat,
                fontSize = state.timestampFontSize,
                position = state.position,
                opacity = state.opacity
            )
        }
        repository.execute(command, outputFile.absolutePath, MediaDuration.ofUri(app, state.inputUri))
        return null
    }

    private suspend fun export(sourcePath: String) {
        val state = _uiState.value
        val done = withContext(Dispatchers.IO) {
            val app = getApplication<Application>()
            val base = state.inputName?.substringBeforeLast(".") ?: "formatfactory"
            val display = "${base}_watermark_${System.currentTimeMillis()}.mp4"
            ExportHelper.exportToMediaStore(
                app = app, source = File(sourcePath), displayName = display, category = ExportCategory.VIDEO
            )
        }
        recordHistory(if (done) "DONE" else "EXPORT FAILED", output = sourcePath)
        _uiState.update {
            it.copy(jobState = FfJobState.Idle, message = if (done) "DONE" else "EXPORT FAILED")
        }
    }

    private suspend fun recordHistory(state: String, output: String?) {
        try {
            val current = _uiState.value
            FormatFactoryDb.historyDao().insert(
                HistoryEntry(
                    timestamp = System.currentTimeMillis(),
                    inputPath = current.inputName ?: "UNKNOWN",
                    outputPath = output?.substringAfterLast('/') ?: current.inputName ?: "",
                    status = state,
                    durationMs = 0L
                )
            )
        } catch (_: Exception) {
            // history must never break a conversion
        }
    }

    private fun displayName(uri: Uri): String? =
        try {
            getApplication<Application>().contentResolver.query(
                uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        } catch (_: Exception) {
            null
        }
}
```

- [x] **Step 2: Write `SubtitleViewModel`** (full file):

```kotlin
package com.musadabwe.formatfactory.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musadabwe.formatfactory.data.db.FormatFactoryDb
import com.musadabwe.formatfactory.data.export.ExportHelper
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegRepository
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.media.ExportCategory
import com.musadabwe.formatfactory.data.media.MediaDuration
import com.musadabwe.formatfactory.data.model.HistoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class SubtitleMode { SOFT, HARD, EXTRACT, REMOVE }

data class SubtitleUiState(
    val inputUri: Uri? = null,
    val inputName: String? = null,
    val mode: SubtitleMode = SubtitleMode.SOFT,
    val subtitleUri: Uri? = null,
    val subtitleName: String? = null,
    val jobState: FfJobState = FfJobState.Idle,
    val message: String? = null
)

class SubtitleViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FFmpegRepository.instance
    private val _uiState = MutableStateFlow(SubtitleUiState())
    val uiState: StateFlow<SubtitleUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.state.collect { job ->
                when (job) {
                    is FfJobState.Completed -> export(job.outputPath)
                    is FfJobState.Failed -> {
                        recordHistory("ERROR", output = null)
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

    fun pickFile(uri: Uri) = _uiState.update {
        it.copy(inputUri = uri, inputName = displayName(uri) ?: uri.lastPathSegment, message = null)
    }

    fun pickSubtitle(uri: Uri) = _uiState.update {
        it.copy(subtitleUri = uri, subtitleName = displayName(uri) ?: uri.lastPathSegment, message = null)
    }

    fun removeSubtitle() = _uiState.update { it.copy(subtitleUri = null, subtitleName = null) }

    fun setMode(mode: SubtitleMode) = _uiState.update { it.copy(mode = mode) }

    fun apply() {
        val state = _uiState.value
        if (state.inputUri == null) {
            _uiState.update { it.copy(message = "SELECT A VIDEO FILE FIRST") }
            return
        }
        if ((state.mode == SubtitleMode.SOFT || state.mode == SubtitleMode.HARD) && state.subtitleUri == null) {
            _uiState.update { it.copy(message = "SELECT A SUBTITLE FILE") }
            return
        }
        if (state.jobState is FfJobState.Running) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runApply(state) }
            if (result != null) _uiState.update { it.copy(message = result) }
        }
    }

    fun cancel() = repository.cancel()

    private fun runApply(state: SubtitleUiState): String? {
        val app = getApplication<Application>()
        val cacheDir = app.cacheDir
        val stamp = System.currentTimeMillis()
        val inputFile = File(cacheDir, "sub_in_$stamp.src")
        app.contentResolver.openInputStream(state.inputUri!!)?.use { input ->
            inputFile.outputStream().use { out -> input.copyTo(out) }
        } ?: return "CANNOT READ SELECTED FILE"

        val isMp4 = state.inputName?.substringAfterLast(".", "")?.equals("mp4", ignoreCase = true) == true
        val subtitleFile = if (state.mode == SubtitleMode.SOFT || state.mode == SubtitleMode.HARD) {
            File(cacheDir, "sub_src_$stamp.srt")
        } else null
        if (subtitleFile != null) {
            app.contentResolver.openInputStream(state.subtitleUri!!)?.use { input ->
                subtitleFile.outputStream().use { out -> input.copyTo(out) }
            } ?: return "CANNOT READ SUBTITLE FILE"
        }

        val outputFile: File
        val command: String
        when (state.mode) {
            SubtitleMode.SOFT -> {
                outputFile = File(cacheDir, "sub_out_$stamp.mp4")
                command = FFmpegCommandBuilder.buildSubtitleEmbed(
                    videoPath = inputFile.absolutePath,
                    subtitlePath = subtitleFile!!.absolutePath,
                    outputPath = outputFile.absolutePath,
                    outputIsMp4 = true
                )
            }

            SubtitleMode.HARD -> {
                outputFile = File(cacheDir, "sub_out_$stamp.mp4")
                command = FFmpegCommandBuilder.buildSubtitleBurnIn(
                    videoPath = inputFile.absolutePath,
                    subtitlePath = subtitleFile!!.absolutePath,
                    outputPath = outputFile.absolutePath
                )
            }

            SubtitleMode.EXTRACT -> {
                outputFile = File(cacheDir, "sub_extract_$stamp.srt")
                command = FFmpegCommandBuilder.buildSubtitleExtract(
                    videoPath = inputFile.absolutePath,
                    outputPath = outputFile.absolutePath
                )
            }

            SubtitleMode.REMOVE -> {
                outputFile = File(cacheDir, "sub_out_$stamp.mp4")
                command = FFmpegCommandBuilder.buildSubtitleRemove(
                    videoPath = inputFile.absolutePath,
                    outputPath = outputFile.absolutePath
                )
            }
        }
        repository.execute(command, outputFile.absolutePath, MediaDuration.ofUri(app, state.inputUri))
        return null
    }

    private suspend fun export(sourcePath: String) {
        val state = _uiState.value
        val isSrt = sourcePath.endsWith(".srt", ignoreCase = true)
        val done = withContext(Dispatchers.IO) {
            val app = getApplication<Application>()
            val base = state.inputName?.substringBeforeLast(".") ?: "formatfactory"
            if (isSrt) {
                // MediaStore has no subtitle collection; write the SRT into the app's external files dir.
                val dir = app.getExternalFilesDir(null) ?: return@withContext false
                val target = File(dir, "${base}_extracted_${System.currentTimeMillis()}.srt")
                runCatching { File(sourcePath).copyTo(target, overwrite = true) }.isSuccess
            } else {
                val display = "${base}_subtitle_${System.currentTimeMillis()}.mp4"
                ExportHelper.exportToMediaStore(
                    app = app, source = File(sourcePath), displayName = display, category = ExportCategory.VIDEO
                )
            }
        }
        recordHistory(if (done) "DONE" else "EXPORT FAILED", output = sourcePath)
        _uiState.update {
            it.copy(
                jobState = FfJobState.Idle,
                message = if (done) (if (isSrt) "SRT SAVED TO APP FILES" else "DONE") else "EXPORT FAILED"
            )
        }
    }

    private suspend fun recordHistory(state: String, output: String?) {
        try {
            val current = _uiState.value
            FormatFactoryDb.historyDao().insert(
                HistoryEntry(
                    timestamp = System.currentTimeMillis(),
                    inputPath = current.inputName ?: "UNKNOWN",
                    outputPath = output?.substringAfterLast('/') ?: current.inputName ?: "",
                    status = state,
                    durationMs = 0L
                )
            )
        } catch (_: Exception) {
            // history must never break an operation
        }
    }

    private fun displayName(uri: Uri): String? =
        try {
            getApplication<Application>().contentResolver.query(
                uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        } catch (_: Exception) {
            null
        }
}
```

> **EXTRACT output note:** `buildSubtitleExtract` already forces `.srt`; the cache output file here is named `sub_extract_$stamp.srt` so the repository's `Completed(outputPath)` carries an `.srt` path, which `export` detects and writes into `getExternalFilesDir(null)` (MediaStore has no subtitle collection). EXTRACT with no embedded subs → FFmpegKit fails → history ERROR + truncated message (spec §6).

- [x] **Step 3: Run tests to verify both compile**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: BUILD SUCCESSFUL (ViewModels are context-dependent — no new unit tests, matching Convert/Trim/Merge policy).

- [x] **Step 4: Commit**

```bash
git add app/src/main/java/com/musadabwe/formatfactory/ui/viewmodel/WatermarkViewModel.kt app/src/main/java/com/musadabwe/formatfactory/ui/viewmodel/SubtitleViewModel.kt
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "feat(watermark/subtitles): Watermark + Subtitle ViewModels with export + history"
```

---

### Task 6: MetadataViewModel

**Files:**
- Create: `app/src/main/java/com/musadabwe/formatfactory/ui/viewmodel/MetadataViewModel.kt`

**Interfaces:**
- Consumes: Task 3 `buildMetadataEdit`/`MetadataSet`, Task 4 `ProbeResult`/`StreamProbe`, `FFmpegRepository.instance`, `ExportHelper`, `FormatFactoryDb`, `HistoryEntry`, `ExportCategory`, `MediaDuration`.
- Produces (used by Task 8):
  - `data class MetadataUiState(inputUri, inputName, fileInfo: ProbeResult?, title, artist, album, year, genre, comment, track, coverArtUri, coverArtName, stripAll, jobState, message)`
  - `class MetadataViewModel(application)` with `uiState: StateFlow<MetadataUiState>`, `pickFile(Uri)`, `setTitle/...`, `pickCoverArt(Uri)`, `removeCoverArt()`, `setStripAll(Boolean)`, `save()`, `cancel()`.
  - `val MetadataUiState.isAudioFile: Boolean` — true when the picked file has audio and no video (drives the COVER ART card).

- [x] **Step 1: Write `MetadataViewModel`** (full file):

```kotlin
package com.musadabwe.formatfactory.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musadabwe.formatfactory.data.db.FormatFactoryDb
import com.musadabwe.formatfactory.data.export.ExportHelper
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegRepository
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.media.ExportCategory
import com.musadabwe.formatfactory.data.media.ProbeResult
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

data class MetadataUiState(
    val inputUri: Uri? = null,
    val inputName: String? = null,
    val fileInfo: ProbeResult? = null,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val year: String = "",
    val genre: String = "",
    val comment: String = "",
    val track: String = "",
    val coverArtUri: Uri? = null,
    val coverArtName: String? = null,
    val stripAll: Boolean = false,
    val jobState: FfJobState = FfJobState.Idle,
    val message: String? = null
) {
    val isAudioFile: Boolean get() = fileInfo?.audio != null && fileInfo.video == null
}

class MetadataViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FFmpegRepository.instance
    private val _uiState = MutableStateFlow(MetadataUiState())
    val uiState: StateFlow<MetadataUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.state.collect { job ->
                when (job) {
                    is FfJobState.Completed -> export(job.outputPath)
                    is FfJobState.Failed -> {
                        recordHistory("ERROR", output = null)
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

    fun pickFile(uri: Uri) {
        val name = displayName(uri) ?: uri.lastPathSegment
        _uiState.update { it.copy(inputUri = uri, inputName = name, message = null) }
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { probeCached(uri) }
            _uiState.update { it.copy(fileInfo = info) }
        }
    }

    fun pickCoverArt(uri: Uri) = _uiState.update {
        it.copy(coverArtUri = uri, coverArtName = displayName(uri) ?: uri.lastPathSegment, message = null)
    }

    fun removeCoverArt() = _uiState.update { it.copy(coverArtUri = null, coverArtName = null) }

    fun setStripAll(enabled: Boolean) = _uiState.update { it.copy(stripAll = enabled) }
    fun setTitle(v: String) = _uiState.update { it.copy(title = v) }
    fun setArtist(v: String) = _uiState.update { it.copy(artist = v) }
    fun setAlbum(v: String) = _uiState.update { it.copy(album = v) }
    fun setYear(v: String) = _uiState.update { it.copy(year = v) }
    fun setGenre(v: String) = _uiState.update { it.copy(genre = v) }
    fun setComment(v: String) = _uiState.update { it.copy(comment = v) }
    fun setTrack(v: String) = _uiState.update { it.copy(track = v) }

    fun save() {
        val state = _uiState.value
        if (state.inputUri == null) {
            _uiState.update { it.copy(message = "SELECT A FILE FIRST") }
            return
        }
        if (state.jobState is FfJobState.Running) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runSave(state) }
            if (result != null) _uiState.update { it.copy(message = result) }
        }
    }

    fun cancel() = repository.cancel()

    private fun probeCached(uri: Uri): ProbeResult? {
        return try {
            val app = getApplication<Application>()
            val cached = File(app.cacheDir, "meta_probe_${System.currentTimeMillis()}.src")
            app.contentResolver.openInputStream(uri)?.use { input ->
                cached.outputStream().use { out -> input.copyTo(out) }
            } ?: return null
            StreamProbe.probe(cached.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    private fun runSave(state: MetadataUiState): String? {
        val app = getApplication<Application>()
        val cacheDir = app.cacheDir
        val stamp = System.currentTimeMillis()
        val inputFile = File(cacheDir, "meta_in_$stamp.src")
        app.contentResolver.openInputStream(state.inputUri!!)?.use { input ->
            inputFile.outputStream().use { out -> input.copyTo(out) }
        } ?: return "CANNOT READ SELECTED FILE"

        val ext = state.inputName?.substringAfterLast(".", "mp3")?.lowercase() ?: "mp3"
        val outputFile = File(cacheDir, "meta_out_$stamp.$ext")
        val coverFile = state.coverArtUri?.let {
            val f = File(cacheDir, "meta_cover_$stamp.img")
            app.contentResolver.openInputStream(it)?.use { input ->
                f.outputStream().use { out -> input.copyTo(out) }
            } ?: return "CANNOT READ COVER ART"
            f
        }
        val command = FFmpegCommandBuilder.buildMetadataEdit(
            inputPath = inputFile.absolutePath,
            outputPath = outputFile.absolutePath,
            metadata = FFmpegCommandBuilder.MetadataSet(
                title = state.title.ifBlank { null },
                artist = state.artist.ifBlank { null },
                album = state.album.ifBlank { null },
                year = state.year.ifBlank { null },
                genre = state.genre.ifBlank { null },
                comment = state.comment.ifBlank { null },
                track = state.track.ifBlank { null },
                coverArtPath = coverFile?.absolutePath,
                stripAll = state.stripAll
            )
        )
        repository.execute(command, outputFile.absolutePath)
        return null
    }

    private suspend fun export(sourcePath: String) {
        val state = _uiState.value
        val done = withContext(Dispatchers.IO) {
            val app = getApplication<Application>()
            val base = state.inputName?.substringBeforeLast(".") ?: "formatfactory"
            val ext = sourcePath.substringAfterLast(".", "mp3")
            val display = "${base}_tagged_${System.currentTimeMillis()}.$ext"
            val category = if (ext.equals("mp3", true) || isAudioExt(ext)) ExportCategory.AUDIO else ExportCategory.VIDEO
            ExportHelper.exportToMediaStore(
                app = app, source = File(sourcePath), displayName = display, category = category
            )
        }
        recordHistory(if (done) "DONE" else "EXPORT FAILED", output = sourcePath)
        _uiState.update {
            it.copy(jobState = FfJobState.Idle, message = if (done) "DONE" else "EXPORT FAILED")
        }
    }

    private suspend fun recordHistory(state: String, output: String?) {
        try {
            val current = _uiState.value
            FormatFactoryDb.historyDao().insert(
                HistoryEntry(
                    timestamp = System.currentTimeMillis(),
                    inputPath = current.inputName ?: "UNKNOWN",
                    outputPath = output?.substringAfterLast('/') ?: current.inputName ?: "",
                    status = state,
                    durationMs = 0L
                )
            )
        } catch (_: Exception) {
            // history must never break an operation
        }
    }

    private fun displayName(uri: Uri): String? =
        try {
            getApplication<Application>().contentResolver.query(
                uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        } catch (_: Exception) {
            null
        }

    private fun isAudioExt(ext: String): Boolean =
        setOf("mp3", "aac", "m4a", "ogg", "flac", "wav", "opus", "wma").contains(ext)
}
```

> **Cover-art mapping note:** the metadata editor shows the COVER ART card only for `isAudioFile` (audio present, no video). When cover art is set, `buildMetadataEdit` maps `-map 0:a -map 1:v` per spec — so a video container with cover art intentionally drops its original video stream, keeping audio + the cover image as the only "video". This matches the approved spec's cover-art command exactly.

- [x] **Step 2: Run tests to verify it compiles**

Run: `./gradlew --console=plain testDebugUnitTest`
Expected: BUILD SUCCESSFUL (no new unit tests — ViewModel is context-dependent).

- [x] **Step 3: Commit**

```bash
git add app/src/main/java/com/musadabwe/formatfactory/ui/viewmodel/MetadataViewModel.kt
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "feat(metadata): MetadataViewModel — probe file info, tag fields, cover art, strip, export + history"
```

---

### Task 7: WatermarkSubtitleScreen + ConvertScreen constant tab bar

**Files:**
- Create: `app/src/main/java/com/musadabwe/formatfactory/ui/screens/WatermarkSubtitleScreen.kt`
- Modify: `app/src/main/java/com/musadabwe/formatfactory/ui/screens/ConvertScreen.kt`

**Interfaces:**
- Consumes: Task 5 `WatermarkViewModel`, `SubtitleViewModel`, `WatermarkUiState`, `SubtitleUiState`, `WatermarkMode`, `SubtitleMode`; Task 1 `WatermarkColor`/`WatermarkPosition`; design components + theme tokens.
- Produces:
  - `@Composable fun WatermarkSubtitleScreen()` — self-contained EFFECTS-tab content (video-mode only).
  - `ConvertScreen` shows a constant 4-tab `VIDEO | AUDIO | EFFECTS | GIF` bar and renders `WatermarkSubtitleScreen` when EFFECTS is selected in VIDEO mode.

- [x] **Step 1: Write `WatermarkSubtitleScreen.kt`** (full file) — mirrors GifScreen/MergeScreen picker + dropdown + slider patterns:

```kotlin
package com.musadabwe.formatfactory.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.musadabwe.formatfactory.data.ffmpeg.FfJobState
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.WatermarkColor
import com.musadabwe.formatfactory.data.ffmpeg.FFmpegCommandBuilder.WatermarkPosition
import com.musadabwe.formatfactory.ui.components.FfCard
import com.musadabwe.formatfactory.ui.components.FfDropdownRow
import com.musadabwe.formatfactory.ui.components.FfPrimaryButton
import com.musadabwe.formatfactory.ui.components.FfScreenTitle
import com.musadabwe.formatfactory.ui.components.FfSecondaryButton
import com.musadabwe.formatfactory.ui.components.FfSectionHeader
import com.musadabwe.formatfactory.ui.components.FfSegmentedTabs
import com.musadabwe.formatfactory.ui.components.FfSlider
import com.musadabwe.formatfactory.ui.components.FfTextField
import com.musadabwe.formatfactory.ui.theme.FfBorder
import com.musadabwe.formatfactory.ui.theme.FfElevated
import com.musadabwe.formatfactory.ui.theme.FfError
import com.musadabwe.formatfactory.ui.theme.FfTextPrimary
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary
import com.musadabwe.formatfactory.ui.viewmodel.SubtitleMode
import com.musadabwe.formatfactory.ui.viewmodel.SubtitleViewModel
import com.musadabwe.formatfactory.ui.viewmodel.WatermarkMode
import com.musadabwe.formatfactory.ui.viewmodel.WatermarkViewModel

private val VIDEO_INPUT_MIME = arrayOf("video/*")
private val IMAGE_INPUT_MIME = arrayOf("image/*")
private val SUBTITLE_MIME = arrayOf("application/x-subrip", "text/vtt", "application/x-ass")

@Composable
fun WatermarkSubtitleScreen(
    watermarkViewModel: WatermarkViewModel = viewModel(),
    subtitleViewModel: SubtitleViewModel = viewModel()
) {
    val wm by watermarkViewModel.uiState.collectAsState()
    val sub by subtitleViewModel.uiState.collectAsState()

    val wmFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            // One source video feeds both VMs, but each VM keeps its own inputUri (spec §3.5).
            watermarkViewModel.pickFile(it)
            subtitleViewModel.pickFile(it)
        }
    }
    val wmImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(watermarkViewModel::pickImage)
    }
    val subFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(subtitleViewModel::pickFile)
    }
    val subSrcPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(subtitleViewModel::pickSubtitle)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        FfScreenTitle("WATERMARK & SUBTITLES")
        Spacer(Modifier.height(16.dp))

        FileDropZone(label = "SOURCE VIDEO", name = wm.inputName, picker = { wmFilePicker.launch(VIDEO_INPUT_MIME) })
        Spacer(Modifier.height(16.dp))

        // ---------- Watermark ----------
        FfSectionHeader("Watermark")
        Spacer(Modifier.height(8.dp))
        FfSegmentedTabs(
            tabs = listOf("IMAGE", "TEXT", "TIMESTAMP"),
            selectedIndex = wm.mode.ordinal,
            onSelect = { watermarkViewModel.setMode(WatermarkMode.entries[it]) }
        )
        Spacer(Modifier.height(8.dp))
        FfCard(modifier = Modifier.fillMaxWidth()) {
            when (wm.mode) {
                WatermarkMode.IMAGE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (wm.imageName != null) wm.imageName!!.uppercase() else "NO IMAGE SELECTED",
                            fontSize = 12.sp,
                            color = if (wm.imageName != null) FfTextPrimary else FfTextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "SELECT",
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = FfTextPrimary,
                            modifier = Modifier
                                .clickable { wmImagePicker.launch(IMAGE_INPUT_MIME) }
                                .background(FfElevated)
                                .border(1.dp, FfBorder)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                WatermarkMode.TEXT -> {
                    FfTextField(
                        value = wm.text,
                        onValueChange = watermarkViewModel::setText,
                        placeholder = "WATERMARK TEXT"
                    )
                    Spacer(Modifier.height(12.dp))
                    FfSlider(
                        label = "Font Size",
                        value = ((wm.fontSize - 12) / 60f).coerceIn(0f, 1f),
                        valueText = wm.fontSize.toString(),
                        onValueChange = { watermarkViewModel.setFontSize((it * 60 + 12).toInt()) }
                    )
                    Spacer(Modifier.height(8.dp))
                    ColorDropdown(selected = wm.textColor, onSelect = watermarkViewModel::setTextColor)
                }

                WatermarkMode.TIMESTAMP -> {
                    Spacer(Modifier.height(4.dp))
                    TimestampFormatDropdown(fmt = wm.timeFormat, onSelect = watermarkViewModel::setTimeFormat)
                    Spacer(Modifier.height(8.dp))
                    FfSlider(
                        label = "Font Size",
                        value = ((wm.timestampFontSize - 12) / 60f).coerceIn(0f, 1f),
                        valueText = wm.timestampFontSize.toString(),
                        onValueChange = { watermarkViewModel.setTimestampFontSize((it * 60 + 12).toInt()) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            PositionDropdown(position = wm.position, onSelect = watermarkViewModel::setPosition)
            Spacer(Modifier.height(8.dp))
            FfSlider(
                label = "Opacity",
                value = wm.opacity,
                valueText = "${(wm.opacity * 100).toInt()}%",
                onValueChange = watermarkViewModel::setOpacity
            )
        }
        Spacer(Modifier.height(16.dp))

        // ---------- Subtitles ----------
        FfSectionHeader("Subtitles")
        Spacer(Modifier.height(8.dp))
        FfSegmentedTabs(
            tabs = listOf("SOFT", "HARD", "EXTRACT", "REMOVE"),
            selectedIndex = sub.mode.ordinal,
            onSelect = { subtitleViewModel.setMode(SubtitleMode.entries[it]) }
        )
        Spacer(Modifier.height(8.dp))
        FfCard(modifier = Modifier.fillMaxWidth()) {
            when (sub.mode) {
                SubtitleMode.SOFT, SubtitleMode.HARD -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (sub.subtitleName != null) sub.subtitleName!!.uppercase() else "NO SUBTITLE FILE",
                            fontSize = 12.sp,
                            color = if (sub.subtitleName != null) FfTextPrimary else FfTextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "SELECT",
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = FfTextPrimary,
                            modifier = Modifier
                                .clickable { subSrcPicker.launch(SUBTITLE_MIME) }
                                .background(FfElevated)
                                .border(1.dp, FfBorder)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                        if (sub.subtitleName != null) {
                            Text(
                                "REMOVE",
                                fontSize = 11.sp,
                                letterSpacing = 1.sp,
                                color = FfError,
                                modifier = Modifier
                                    .clickable { subtitleViewModel.removeSubtitle() }
                                    .padding(start = 12.dp)
                            )
                        }
                    }
                }

                SubtitleMode.EXTRACT, SubtitleMode.REMOVE -> {
                    Text(
                        "OPERATES ON THE EMBEDDED SUBS OF THE SOURCE VIDEO",
                        fontSize = 11.sp,
                        color = FfTextSecondary
                    )
                }
            }
        }

        // Shared subtitle source note: EXTRACT/REMOVE use the top video source; SOFT/HARD use it too,
        // plus the chosen subtitle file. Reuse the top FileDropZone input across both (shared video input).
        val message = wm.message ?: sub.message
        message?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                text = it,
                fontSize = 12.sp,
                color = if (it.startsWith("ERROR")) FfError else FfTextSecondary
            )
        }

        Spacer(Modifier.height(24.dp))
        val running = wm.jobState is FfJobState.Running || sub.jobState is FfJobState.Running
        if (running) {
            FfSecondaryButton(text = "Cancel") { watermarkViewModel.cancel(); subtitleViewModel.cancel() }
        } else {
            FfPrimaryButton(text = "Apply & Export") {
                // One pass applies watermark OR subtitles (spec §3.5 — never both, since the shared
                // FFmpegRepository runs a single job at a time). Deterministic rule: if a subtitle
                // file is chosen, apply subtitles; otherwise apply the watermark. This avoids a
                // subtitle-only pass being blocked by an unconfigured default-IMAGE watermark section.
                if (sub.subtitleUri != null) subtitleViewModel.apply() else watermarkViewModel.apply()
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun FileDropZone(label: String, name: String?, picker: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .background(FfElevated)
            .border(1.dp, FfBorder)
            .clickable(onClick = picker)
            .padding(16.dp)
    ) {
        Column(Modifier.align(Alignment.Center).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 11.sp, letterSpacing = 1.sp, color = FfTextSecondary)
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (name != null) name.uppercase() else "TAP TO SELECT FILE",
                fontSize = 12.sp,
                color = if (name != null) FfTextPrimary else FfTextSecondary
            )
        }
    }
}

@Composable
private fun PositionDropdown(position: WatermarkPosition, onSelect: (WatermarkPosition) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FfDropdownRow(label = "Position", value = position.name, onClick = { open = !open })
    if (open) {
        WatermarkPosition.entries.forEach { option ->
            Text(
                text = option.name,
                fontSize = 13.sp,
                color = if (position == option) FfTextPrimary else FfTextSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(option); open = false }
                    .background(FfElevated)
                    .border(1.dp, FfBorder)
                    .padding(vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun ColorDropdown(selected: WatermarkColor, onSelect: (WatermarkColor) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FfDropdownRow(label = "Color", value = selected.name, onClick = { open = !open })
    if (open) {
        WatermarkColor.entries.forEach { option ->
            Text(
                text = option.name,
                fontSize = 13.sp,
                color = if (selected == option) FfTextPrimary else FfTextSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(option); open = false }
                    .background(FfElevated)
                    .border(1.dp, FfBorder)
                    .padding(vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun TimestampFormatDropdown(fmt: String, onSelect: (String) -> Unit) {
    val options = listOf("HH:MM:SS" to "hms", "MM:SS" to "hms\\:ms", "SS" to "hh\\:mm\\:ss")
    var open by remember { mutableStateOf(false) }
    val label = options.firstOrNull { it.second == fmt }?.first ?: "HH:MM:SS"
    FfDropdownRow(label = "Time Format", value = label, onClick = { open = !open })
    if (open) {
        options.forEach { (display, body) ->
            Text(
                text = display,
                fontSize = 13.sp,
                color = if (body == fmt) FfTextPrimary else FfTextSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(body); open = false }
                    .background(FfElevated)
                    .border(1.dp, FfBorder)
                    .padding(vertical = 10.dp)
            )
        }
    }
}
```

> Because the FORMAT FACTORY design system is uppercase text-only (no icons), the standalone pickers and dropdowns above use plain `Text` clickables styled with `FfElevated`/`FfBorder` — matching how `MergeScreen`'s slots and `ConvertScreen`'s dropdown option rows are built. The single top file drop zone feeds BOTH ViewModels with the same source video (each VM still holds its own `inputUri`, per spec §3.5), so whichever operation — watermark or subtitle — you run uses the picked file without a second pick.

- [x] **Step 2: Modify `ConvertScreen`** — change the tab bar to a constant 4-tab bar with an EFFECTS route and a reset rule:

Replace the current `FfSegmentedTabs` block (lines ~115-125) and the body split so that EFFECTS renders `WatermarkSubtitleScreen`. Add a local `selectedTab` state and make the mode buttons reset it:

```kotlin
var selectedTab by remember { mutableIntStateOf(0) }
```

Add this above the `FfSegmentedTabs` call, then replace the `FfSegmentedTabs(...)` block with:

```kotlin
FfSegmentedTabs(
    tabs = listOf("VIDEO", "AUDIO", "EFFECTS", "GIF"),
    selectedIndex = selectedTab,
    disabledIndices = if (uiState.mode == ConvertMode.AUDIO) setOf(2) else emptySet(),
    onSelect = { index ->
        when (index) {
            0 -> { viewModel.setMode(ConvertMode.VIDEO); selectedTab = 0 }
            1 -> { viewModel.setMode(ConvertMode.AUDIO); selectedTab = 1 }
            2 -> if (uiState.mode == ConvertMode.VIDEO) selectedTab = 2
            3 -> onOpenGif()
        }
    }
)
Spacer(Modifier.height(16.dp))

if (selectedTab == 2 && uiState.mode == ConvertMode.VIDEO) {
    WatermarkSubtitleScreen()
} else {
    // existing "Output Format" / settings / audio-filters / buttons body, unchanged
}
```

Add the imports: `androidx.compose.runtime.mutableIntStateOf`, `androidx.compose.runtime.setValue`, `androidx.compose.runtime.getValue` (already imported), and `WatermarkSubtitleScreen` lives in the same package.

> **Tab reset rule (review fix #3):** switching VIDEO↔AUDIO (`onSelect` indices 0/1) resets `selectedTab` to the mode's own index, so EFFECTS never stays selected when the user switches to AUDIO (where it is disabled). The `disabledIndices = setOf(2)` in AUDIO mode greys EFFECTS with `FfBorder` — identical to how the removed IMAGE tab was greyed. GIF (index 3) still navigates to the GIF screen.

- [x] **Step 3: Run tests + assemble to verify**

Run: `./gradlew --console=plain testDebugUnitTest` then `./gradlew --console=plain assembleDebug`
Expected: BUILD SUCCESSFUL; all existing + 20 new unit tests green (5 watermark + 7 subtitle + 6 metadata + 2 StreamProbe format/bitrate/duration) — confirm the exact total via `app/build/test-results/testDebugUnitTest/*.xml`; APK produced.

- [x] **Step 4: Commit**

```bash
git add app/src/main/java/com/musadabwe/formatfactory/ui/screens/WatermarkSubtitleScreen.kt app/src/main/java/com/musadabwe/formatfactory/ui/screens/ConvertScreen.kt app/src/main/java/com/musadabwe/formatfactory/ui/viewmodel/WatermarkViewModel.kt app/src/main/java/com/musadabwe/formatfactory/ui/viewmodel/SubtitleViewModel.kt
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "feat(ui): constant 4-tab EFFECTS bar + WatermarkSubtitleScreen (watermark/subtitles)"
```

---

### Task 8: MetadataScreen + MoreScreen nav + navigation route

**Files:**
- Create: `app/src/main/java/com/musadabwe/formatfactory/ui/screens/MetadataScreen.kt`
- Modify: `app/src/main/java/com/musadabwe/formatfactory/ui/screens/PlaceholderScreens.kt` (MoreScreen — add METADATA EDITOR card)
- Modify: `app/src/main/java/com/musadabwe/formatfactory/ui/navigation/FormatFactoryApp.kt` (add `metadata` route, pass nav callback into MoreScreen)

**Interfaces:**
- Consumes: Task 6 `MetadataViewModel`, `MetadataUiState`, `ProbeResult`; design components + theme tokens.
- Produces:
  - `@Composable fun MetadataScreen()` — full editor screen.
  - `MoreScreen(onOpenMetadata: () -> Unit = {})` — shows a tappable "METADATA EDITOR" card.
  - Nav: `composable("metadata") { MetadataScreen() }`; MORE calls `MoreScreen(onOpenMetadata = { navController.navigate("metadata") })`.

- [x] **Step 1: Write `MetadataScreen.kt`** (full file):

```kotlin
package com.musadabwe.formatfactory.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import com.musadabwe.formatfactory.ui.components.FfCard
import com.musadabwe.formatfactory.ui.components.FfPrimaryButton
import com.musadabwe.formatfactory.ui.components.FfScreenTitle
import com.musadabwe.formatfactory.ui.components.FfSecondaryButton
import com.musadabwe.formatfactory.ui.components.FfSectionHeader
import com.musadabwe.formatfactory.ui.components.FfTextField
import com.musadabwe.formatfactory.ui.components.FfToggle
import com.musadabwe.formatfactory.ui.theme.FfBorder
import com.musadabwe.formatfactory.ui.theme.FfElevated
import com.musadabwe.formatfactory.ui.theme.FfError
import com.musadabwe.formatfactory.ui.theme.FfTextPrimary
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary
import com.musadabwe.formatfactory.ui.viewmodel.MetadataViewModel

private val MEDIA_MIME = arrayOf("video/*", "audio/*")
private val IMAGE_MIME = arrayOf("image/*")

@Composable
fun MetadataScreen(viewModel: MetadataViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::pickFile)
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::pickCoverArt)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        FfScreenTitle("Metadata")
        Spacer(Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .background(FfElevated)
                .border(1.dp, FfBorder)
                .clickable { filePicker.launch(MEDIA_MIME) }
                .padding(16.dp)
        ) {
            Text(
                text = if (uiState.inputName != null) uiState.inputName!!.uppercase() else "TAP TO SELECT FILE",
                fontSize = 12.sp,
                color = if (uiState.inputName != null) FfTextPrimary else FfTextSecondary,
                modifier = Modifier.align(Alignment.Center).fillMaxWidth()
            )
        }

        uiState.fileInfo?.let { info ->
            Spacer(Modifier.height(16.dp))
            FfSectionHeader("File Info")
            Spacer(Modifier.height(8.dp))
            FfCard(modifier = Modifier.fillMaxWidth()) {
                InfoRow("Format", info.format ?: "UNKNOWN")
                InfoRow("Bitrate", info.bitrate ?: "UNKNOWN")
                InfoRow("Duration", info.durationSec?.let { formatSeconds(it) } ?: "UNKNOWN")
            }
        }

        Spacer(Modifier.height(16.dp))
        FfSectionHeader("Editable Tags")
        Spacer(Modifier.height(8.dp))
        FfCard(modifier = Modifier.fillMaxWidth()) {
            FfTextField(uiState.title, viewModel::setTitle, "Title", Modifier.padding(bottom = 10.dp))
            FfTextField(uiState.artist, viewModel::setArtist, "Artist", Modifier.padding(bottom = 10.dp))
            FfTextField(uiState.album, viewModel::setAlbum, "Album", Modifier.padding(bottom = 10.dp))
            FfTextField(uiState.year, viewModel::setYear, "Year", Modifier.padding(bottom = 10.dp))
            FfTextField(uiState.genre, viewModel::setGenre, "Genre", Modifier.padding(bottom = 10.dp))
            FfTextField(uiState.comment, viewModel::setComment, "Comment", Modifier.padding(bottom = 10.dp))
            FfTextField(uiState.track, viewModel::setTrack, "Track Number", Modifier)
        }

        if (uiState.isAudioFile) {
            Spacer(Modifier.height(16.dp))
            FfSectionHeader("Cover Art")
            Spacer(Modifier.height(8.dp))
            FfCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        uiState.coverArtName?.uppercase() ?: "NO COVER ART",
                        fontSize = 12.sp,
                        color = if (uiState.coverArtName != null) FfTextPrimary else FfTextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "CHANGE",
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        color = FfTextPrimary,
                        modifier = Modifier
                            .clickable { coverPicker.launch(IMAGE_MIME) }
                            .background(FfElevated)
                            .border(1.dp, FfBorder)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                    if (uiState.coverArtUri != null) {
                        Text(
                            "REMOVE",
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = FfError,
                            modifier = Modifier
                                .clickable { viewModel.removeCoverArt() }
                                .padding(start = 12.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        FfToggle(label = "Strip all metadata on export", checked = uiState.stripAll, onCheckedChange = viewModel::setStripAll)

        uiState.message?.let { message ->
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                fontSize = 12.sp,
                color = if (message.startsWith("ERROR")) FfError else FfTextSecondary
            )
        }

        Spacer(Modifier.height(24.dp))
        if (uiState.jobState is FfJobState.Running) {
            FfSecondaryButton(text = "Cancel") { viewModel.cancel() }
        } else {
            FfPrimaryButton(text = "Save Metadata") { viewModel.save() }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label.uppercase(), fontSize = 12.sp, color = FfTextSecondary)
        Text(value, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = FfTextPrimary)
    }
}

private fun formatSeconds(sec: Double): String {
    val total = sec.toLong()
    val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
    return "%02d:%02d:%02d".format(h, m, s)
}
```

- [x] **Step 2: Modify `MoreScreen`** in `PlaceholderScreens.kt` to add a tappable METADATA EDITOR card (spec §4.4):

```kotlin
package com.musadabwe.formatfactory.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musadabwe.formatfactory.ui.components.FfScreenTitle
import com.musadabwe.formatfactory.ui.theme.FfBorder
import com.musadabwe.formatfactory.ui.theme.FfElevated
import com.musadabwe.formatfactory.ui.theme.FfTextPrimary
import com.musadabwe.formatfactory.ui.theme.FfTextSecondary

@Composable
fun MoreScreen(onOpenMetadata: () -> Unit = {}) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        FfScreenTitle("More")
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(FfElevated)
                .border(1.dp, FfBorder)
                .clickable(onClick = onOpenMetadata)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("METADATA EDITOR", fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = FfTextPrimary)
            Spacer(Modifier.weight(1f))
            Text(">", fontSize = 13.sp, color = FfTextSecondary)
        }
        Spacer(Modifier.height(12.dp))
        Text("PRESETS / HISTORY / SETTINGS", fontSize = 12.sp, color = FfTextSecondary)
    }
}
```

- [x] **Step 3: Modify `FormatFactoryApp.kt`** — add the `metadata` route and pass the nav callback (spec §4.5):

Add import: `import com.musadabwe.formatfactory.ui.screens.MetadataScreen`

Change the MORE line in the NavHost:

```kotlin
composable(FfDestination.MORE.route) {
    MoreScreen(onOpenMetadata = { navController.navigate("metadata") })
}
```

And add a new composable alongside the `gif` route:

```kotlin
composable("metadata") { MetadataScreen() }
```

- [x] **Step 4: Run tests + assemble to verify**

Run: `./gradlew --console=plain testDebugUnitTest` then `./gradlew --console=plain assembleDebug`
Expected: BUILD SUCCESSFUL; all unit tests green; APK produced.

- [x] **Step 5: Commit**

```bash
git add app/src/main/java/com/musadabwe/formatfactory/ui/screens/MetadataScreen.kt app/src/main/java/com/musadabwe/formatfactory/ui/screens/PlaceholderScreens.kt app/src/main/java/com/musadabwe/formatfactory/ui/navigation/FormatFactoryApp.kt app/src/main/java/com/musadabwe/formatfactory/ui/viewmodel/MetadataViewModel.kt
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "feat(ui): Metadata editor screen + nav route from More, file-info probe display"
```

---

### Task 9: Full verification, export, docs

**Files:**
- Docs: `docs/BUILD.md`, `docs/sessions/session-2026-09-02-0900-watermark-subtitles-metadata.md` (create)
- Build: `docs/build/FormatFactory-v0.3-2026-09-02.apk` + `docs/build/BUILD_MANIFEST.txt`

- [x] **Step 1: Full test + build**

Run: `./gradlew --console=plain testDebugUnitTest && ./gradlew --console=plain assembleDebug`
Expected: BUILD SUCCESSFUL; all existing tests plus the 20 new ones (5 watermark + 7 subtitle + 6 metadata + 2 StreamProbe) green — confirm the exact total via `app/build/test-results/testDebugUnitTest/*.xml`.

- [x] **Step 2: Export artifact + manifest**

```bash
cd /data/data/com.termux/files/home/OpenCode/Projects/FormatFactory
cp app/build/outputs/apk/debug/app-debug.apk docs/build/FormatFactory-v0.3-2026-09-02.apk
md5sum docs/build/FormatFactory-v0.3-2026-09-02.apk
ls -la docs/build/FormatFactory-v0.3-2026-09-02.apk
```

Overwrite `docs/build/BUILD_MANIFEST.txt`:

```
Project: Format Factory
Build Date: 2026-09-02
Build Type: apk
Files Generated:
  - FormatFactory-v0.3-2026-09-02.apk (<size> bytes, md5 <hash>)
Dependencies: dev.ffmpegkit-maintained:ffmpeg-kit-full:6.0.3, Room, Compose BOM 2025.10.01, lifecycle-viewmodel-compose 2.9.2
Build Command: ./gradlew assembleDebug
Status: SUCCESS
Notes: v0.3 Watermark (image/text/timestamp) + Subtitles (soft/hard/extract/remove) + Metadata editor (probe info, editable tags, year->date, cover art, strip-all). Constant 4-tab EFFECTS bar. <TOTAL> unit tests green (report the actual total from test-results XML).
```

- [x] **Step 3: Update `docs/BUILD.md`** — append a timeline entry and the build-output line (see the v0.2 entries for format):

```
### 2026-09-02 — v0.3 Watermark + Subtitles + Metadata
Session: `docs/sessions/session-2026-09-02-0900-watermark-subtitles-metadata.md`
Brief: Watermark (IMAGE option-8-position/TEXT drawtext/TIMESTAMP pts\:hms), Subtitles (SOFT mov_text/srt, HARD burn-in with filter-graph path escaping, EXTRACT .srt-enforced, REMOVE -sn), Metadata editor (FFprobe file info, editable tag fields via -metadata with year->date key, cover art -map 0:a -map 1:v, strip-all -map_metadata -1). Constant 4-tab VIDEO|AUDIO|EFFECTS|GIF bar with EFFECTS disabled in audio mode. <TOTAL> unit tests green (5+7+6+2 new). APK: `docs/build/FormatFactory-v0.3-2026-09-02.apk`.
```

And add to the **Build Outputs** list:
```
- FormatFactory-v0.3-2026-09-02.apk — v0.3 Watermark + Subtitles + Metadata (<size> bytes, md5 <hash>).
```

- [x] **Step 4: Write session doc** — `docs/sessions/session-2026-09-02-0900-watermark-subtitles-metadata.md` per the template in global AGENTS.md (objective, research phase, implementation steps with file:line refs, bugs, testing incl. the drawtext/subtitle-escaping unit tests and the year→date / cover-art-mapping tests, key decisions, build output md5, next priorities).

- [x] **Step 5: Runtime verify** — install on device and smoke-test the three flows:

Run on a connected device (or note as manual): `./gradlew --console=plain installDebug`, then verify:
1. EFFECTS tab shows in VIDEO mode, is greyed in AUDIO mode; switching VIDEO↔AUDIO resets the tab to 0.
2. Watermark TEXT with a path-sourced input and a punctuated string burns correctly; TIMESTAMP shows running timecode.
3. Subtitle HARD with a source whose cached path contains a space/colon burns without filter-graph error; EXTRACT produces `.srt`.
4. Metadata editor on an MP3 shows format/bitrate/duration; editing year writes `date`; adding cover art yields a single cover stream (no duplicate).

- [x] **Step 6: Commit docs**

```bash
git add docs/
git -c user.name=musadabwe -c user.email=musadabwe@localhost commit -m "docs: v0.3 watermark/subtitles/metadata session log + BUILD.md timeline"
```

---

## Self-Review

Run this after writing (already done during drafting — re-check on execution):

1. **Spec coverage**: every spec section maps to a task —
   - §1.1 watermark modes + positions + commands → Task 1.
   - §1.2 subtitles soft/hard/extract/remove + commands → Task 2.
   - §1.3 metadata editor + cover art + strip → Task 3 (builder), Task 6 (VM), Task 8 (screen).
   - §2 command-layer builders/enums/MetadataSet → Tasks 1-3.
   - §3 ViewModels (Watermark §3.1, Subtitle §3.2, Metadata §3.3, shared-input §3.5) → Tasks 5-6.
   - §4 UI (ConvertScreen 4-tab §4.1, WatermarkSubtitleScreen §4.2, MetadataScreen §4.3, MoreScreen §4.4, nav §4.5) → Tasks 7-8.
   - §5 data/files table → new files created in Tasks 5,6,7,8; modified files in Tasks 1-4,7,8.
   - §6 error handling → enforced in Tasks 5,6 (`SELECT A VIDEO FILE FIRST`, `SELECT AN IMAGE TO OVERLAY`, `ENTER WATERMARK TEXT`, `SELECT A SUBTITLE FILE`, `SELECT A FILE FIRST`, `CANNOT READ SUBTITLE FILE`).
   - §7 testing → exact-vector unit tests in Tasks 1-4 (including the mandated space-and-colon burn-in path, `.srt` enforcement, year→date, cover-art mapping).
   - §8 out-of-scope → multi-line text stripped to spaces (Task 1), no shared input state (Task 5).

**Key decisions surfaced during drafting (apply on execution):**
- **One source video, two VMs:** the EFFECTS-tab file drop zone stores the picked URI into BOTH `WatermarkViewModel` and `SubtitleViewModel` (each still holds its own `inputUri` — spec §3.5). Not a state-sharing violation; it simply avoids a useless double-pick of the same file. If you prefer the literal "re-pick per tab" behavior per §3.5, split into two drop zones instead — but the single-zone convenience is recommended.
- **Apply precedence:** because watermark and subtitle share the single `FFmpegRepository` (one job at a time) and spec §3.5 says apply one at a time, the APPLY button runs **subtitle when a subtitle file is chosen, else watermark**. This keeps a subtitle-only pass from being blocked by an untouched default-IMAGE watermark section. Document this in the session log.
- **Faststart consistency:** watermark + subtitle burn/embed/remove add `-movflags +faststart` for `.mp4` (matching `build()`/merge builders); the metadata builder deliberately omits it (spec §2.3).

2. **Placeholder scan**: all code blocks are complete, runnable implementations; no TBD/TODO/"handle edge cases" placeholders. Every type referenced is defined either in this plan or the existing codebase.

3. **Type consistency**:
   - `buildWatermarkText(videoPath, outputPath, text, fontSize, color: WatermarkColor, position: WatermarkPosition, opacity: Float)` (Task 1) identical call in Task 5.
   - `buildSubtitleEmbed(videoPath, subtitlePath, outputPath, outputIsMp4: Boolean)` (Task 2) matches the Task 5 call with `outputIsMp4 = true`.
   - `buildMetadataEdit(inputPath, outputPath, metadata: MetadataSet)` (Task 3) matches Task 6's call with `MetadataSet(title=..., ..., coverArtPath=..., stripAll=...)` — field names align.
   - `ProbeResult(video, audio, format, bitrate, durationSec)` (Task 4) matches Task 6's `fileInfo: ProbeResult?` reads `info.format`/`info.bitrate`/`info.durationSec`.
   - `WatermarkUiState`/`SubtitleUiState` fields referenced by Task 7 (`wm.text`, `wm.fontSize`, `wm.timestampFontSize`, `wm.opacity`, `wm.position`, `wm.textColor`, `wm.timeFormat`, `wm.imageName`, `sub.subtitleName`, `sub.mode`, `sub.jobState`) all exist in Task 5.
   - `MetadataUiState` fields referenced by Task 8 (`fileInfo`, `.isAudioFile`, `title/artist/album/year/genre/comment/track`, `coverArtUri`, `coverArtName`, `stripAll`, `jobState`, `message`) all exist in Task 6.
   - `MoreScreen(onOpenMetadata: () -> Unit = {})` signature in Task 8 Step 2 matches the nav-host call in Step 3.
