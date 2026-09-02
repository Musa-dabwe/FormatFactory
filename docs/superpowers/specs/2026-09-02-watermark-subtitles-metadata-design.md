# Design: v0.3 — Watermark, Subtitles, Metadata

**Date:** 2026-09-02
**Status:** Approved (design in chat) — spec for implementation
**Milestone:** v0.3 (per `docs/format-factory-spec.md` roadmap: "Watermark, subtitles, metadata editor")

---

## 1. Scope & Placement

Three independent subsystems, all video/audio processing features scoped by spec §2.11, §2.9, §2.10 respectively. None change existing Convert, Trim, Merge, GIF, or Batch behavior.

### 1.1 Watermark / Overlay (spec §2.11)

New **EFFECTS** tab on the Convert screen, conditional on VIDEO mode. When video is selected, tabs become `VIDEO | AUDIO | EFFECTS`. IMAGE and GIF tabs remain disabled in EFFECTS mode. Contains two inner sections: Watermark and Subtitles.

**Watermark modes** (inner segmented tabs: `IMAGE | TEXT | TIMESTAMP`):

- **Image** — overlay a user-picked image onto every frame.
  - Controls: image picker (SAF `image/*`), position dropdown (8 positions), opacity slider 0–100%.
- **Text** — burn arbitrary text onto frames.
  - Controls: text input (`FfTextField`), font size slider 12–72, color dropdown (WHITE / BLACK / RED / YELLOW), position dropdown, opacity slider.
- **Timestamp** — burn running timecode.
  - Controls: format dropdown (`HH:MM:SS` / `MM:SS` / `SS`), position dropdown, opacity slider, font size slider.

**Position options** (shared across all modes): TOP-LEFT, TOP-CENTER, TOP-RIGHT, LEFT, CENTER, RIGHT, BOTTOM-LEFT, BOTTOM-CENTER, BOTTOM-RIGHT.

**FFmpeg commands:**

Image mode:
```
ffmpeg -y -i <video> -i <image> -filter_complex "[0:v][1:v]overlay=<x>:<y>:format=auto" -c:v libx264 -crf 23 -c:a copy <output>
```
Where `<x>:<y>` are computed from the position preset using the overlay expression language (e.g. `(main_w-overlay_w)/2:(main_h-overlay_h)/2` for CENTER).

Text mode:
```
ffmpeg -y -i <video> -vf "drawtext=text='<text>':fontsize=<size>:fontcolor=<color>:x=<x>:y=<y>:alpha=<opacity>" -c:v libx264 -crf 23 -c:a copy <output>
```

Timestamp mode:
```
ffmpeg -y -i <video> -vf "drawtext=text='%{pts\\:hms}':fontsize=<size>:fontcolor=white:x=<x>:y=<y>:alpha=<opacity>" -c:v libx264 -crf 23 -c:a copy <output>
```

All watermark modes force video re-encode (no stream-copy path — watermark inherently modifies pixels).

### 1.2 Subtitles (spec §2.9)

Second inner section of the EFFECTS tab, accessed via inner segmented tabs: `WATERMARK | SUBTITLES`.

**Four modes** (inner segmented tabs: `SOFT | HARD | EXTRACT | REMOVE`):

- **Soft (Embed)** — mux subtitle file as a selectable track in the output container.
  - Requires: subtitle file input (SAF picker for `application/x-subrip, text/vtt, application/x-ass`).
  - Output: video with embedded subtitle stream; video + audio streams copied (no re-encode).
- **Hard (Burn-in)** — render subtitles permanently into the video pixels.
  - Requires: subtitle file input.
  - Output: video with burned-in subtitles; video re-encoded, audio copied.
- **Extract** — pull embedded subtitle streams to a standalone SRT file.
  - Requires: a video input that contains subtitle streams.
  - Output: `.srt` file (no video/audio output).
- **Remove** — strip all subtitle streams from the container.
  - Requires: a video input.
  - Output: video with no subtitle streams; streams copied (no re-encode).

**Controls:**
- Subtitle file picker: `FfSecondaryButton` "ADD SUBTITLE FILE" → `OpenDocument` contract for subtitle MIME types.
- File chip showing selected filename + `REMOVE` text button.
- EXTRACT and REMOVE modes: no file picker needed (operates on the input video's embedded subs).

**FFmpeg commands:**

Soft embed:
```
ffmpeg -y -i <video> -i <subtitle.srt> -map 0:v -map 0:a -map 1:s -c copy -c:s mov_text <output.mp4>
```
(For MKV output, `-c:s srt` instead of `mov_text`; auto-detect by output extension.)

Hard burn-in:
```
ffmpeg -y -i <video> -vf "subtitles=<subtitle.srt>" -c:v libx264 -crf 23 -c:a copy <output.mp4>
```

Extract:
```
ffmpeg -y -i <video_with_subs> -map 0:s:0 <output.srt>
```

Remove:
```
ffmpeg -y -i <video> -sn -c copy <output.mp4>
```

### 1.3 Metadata Editor (spec §2.10)

New sub-screen under MORE, reachable from MoreScreen via a card/button labeled "METADATA EDITOR". Navigation route: `metadata`.

**Flow:** User picks a media file → read-only file info displayed (format, bitrate, duration via FFprobeKit) → editable tag fields → SAVE METADATA button → re-mux with new metadata (or strip).

**Editable fields** (each as `FfTextField` inside an `FfCard`):
- Title (`-metadata title="..."`)
- Artist (`-metadata artist="..."`)
- Album (`-metadata album="..."`)
- Year (`-metadata date="..."`)
- Genre (`-metadata genre="..."`)
- Comment (`-metadata comment="..."`)
- Track number (`-metadata track="..."`)

**Cover art** (audio files only, shown conditionally when input has audio + no video):
- "CHANGE" button → SAF image picker (`image/*`)
- "REMOVE" button → clears cover art
- When cover art is set, adds `-i <cover.jpg>` and maps the image stream

**Strip toggle:** "Strip all metadata on export" → adds `-map_metadata -1`.

**FFmpeg commands:**

Edit metadata (no cover art):
```
ffmpeg -y -i <input> -metadata title="My Title" -metadata artist="Artist" ... -c copy <output>
```

Edit metadata with cover art:
```
ffmpeg -y -i <input> -i <cover.jpg> -map 0 -map 1:v -c copy -metadata:s:v:1 title="Album Cover" -metadata:s:v:1 comment="Cover (front)" <output>
```

Strip all metadata:
```
ffmpeg -y -i <input> -map_metadata -1 -c copy <output>
```

---

## 2. Command Layer — `FFmpegCommandBuilder` (extend)

New pure functions added to the existing `FFmpegCommandBuilder` object. No changes to existing builders (`build`, `buildGif`, `buildConcatDemuxer`, `buildConcatFilter`, `buildAddAudio`, `buildAudioFilterChain`).

### 2.1 Watermark builders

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
```

`buildWatermarkImage(videoPath, imagePath, outputPath, position: WatermarkPosition): String`
- Uses `filter_complex` with overlay filter; position expressions from enum.
- Forces `-c:v libx264 -crf 23 -c:a copy`.

`buildWatermarkText(videoPath, outputPath, text, fontSize, color: WatermarkColor, position: WatermarkPosition, opacity: Float): String`
- Uses `-vf "drawtext=text='<escaped>':fontsize=<N>:fontcolor=<color>:x=<x>:y=<y>:alpha=<opacity>"`.
- Text is escaped for FFmpeg drawtext (colons, backslashes, single quotes).
- Forces `-c:v libx264 -crf 23 -c:a copy`.

`buildWatermarkTimestamp(videoPath, outputPath, timeFormat, fontSize, position: WatermarkPosition, opacity: Float): String`
- Uses `drawtext` with `text='%{pts\\:<format>}'` where format is `hms`, `hms\:ms`, or `hh\\:mm\\:ss`.
- Forces `-c:v libx264 -crf 23 -c:a copy`.

### 2.2 Subtitle builders

`buildSubtitleEmbed(videoPath, subtitlePath, outputPath, outputIsMp4: Boolean): String`
- Maps video + audio + subtitle streams; `-c copy -c:s <codec>`.
- Codec: `mov_text` for MP4/M4V, `srt` for MKV/AVI/WEBM.

`buildSubtitleBurnIn(videoPath, subtitlePath, outputPath): String`
- `-vf "subtitles=<subtitlePath>"` with proper escaping.
- Forces `-c:v libx264 -crf 23 -c:a copy`.

`buildSubtitleExtract(videoPath, outputPath): String`
- `-map 0:s:0 <output>` — output path must end in `.srt`.

`buildSubtitleRemove(videoPath, outputPath): String`
- `-sn -c copy <output>`.

### 2.3 Metadata builder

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
```

`buildMetadataEdit(inputPath: String, outputPath: String, metadata: MetadataSet): String`
- If `stripAll`: `-map_metadata -1`.
- Each non-null field emits `-metadata <key>="<value>"`.
- If `coverArtPath` is set: adds second input `-i <coverArtPath>`, maps all streams from input, maps video from cover, sets cover art metadata tags.
- Always `-c copy` (no re-encode — metadata is container-level).

---

## 3. ViewModel Layer

### 3.1 WatermarkViewModel (new)

State (`WatermarkUiState`):
- `inputUri: Uri?`, `inputName: String?`
- `mode: WatermarkMode` — `IMAGE`, `TEXT`, `TIMESTAMP`
- `imageUri: Uri?`, `imageName: String?` — for IMAGE mode
- `text: String` — for TEXT mode (default empty)
- `fontSize: Int` — 24 (TEXT), 20 (TIMESTAMP)
- `textColor: WatermarkColor` — WHITE
- `position: WatermarkPosition` — BOTTOM_RIGHT
- `opacity: Float` — 0.7f (70%)
- `timeFormat: String` — `"hms"` (HH:MM:SS)
- `jobState: FfJobState`, `message: String?`

Actions:
- `pickFile(uri)`, `pickImage(uri)`, `setText(text)`, `setFontSize(size)`, `setTextColor(color)`, `setPosition(pos)`, `setOpacity(opacity)`, `setTimeFormat(fmt)`, `setMode(mode)`
- `apply()` — cache input (+ image if IMAGE mode), build command via `FFmpegCommandBuilder.buildWatermark*`, execute via repository, collect state, export to MediaStore as VIDEO, record history.
- `cancel()` — delegates to `repository.cancel()`.

### 3.2 SubtitleViewModel (new)

State (`SubtitleUiState`):
- `inputUri: Uri?`, `inputName: String?`
- `mode: SubtitleMode` — `SOFT`, `HARD`, `EXTRACT`, `REMOVE`
- `subtitleUri: Uri?`, `subtitleName: String?` — for SOFT/HARD modes
- `jobState: FfJobState`, `message: String?`

Actions:
- `pickFile(uri)`, `pickSubtitle(uri)`, `removeSubtitle()`, `setMode(mode)`
- `apply()` — validate (SOFT/HARD need subtitle file; EXTRACT needs input with subs; REMOVE needs input), cache inputs, build command, execute, export (VIDEO for SOFT/HARD/REMOVE; or just save SRT for EXTRACT), record history.
- `cancel()`.

### 3.3 MetadataViewModel (new)

State (`MetadataUiState`):
- `inputUri: Uri?`, `inputName: String?`
- `fileInfo: ProbeResult?` — read-only from FFprobeKit (format, bitrate, duration)
- `title: String`, `artist: String`, `album: String`, `year: String`, `genre: String`, `comment: String`, `track: String`
- `coverArtUri: Uri?`, `coverArtName: String?`
- `stripAll: Boolean`
- `jobState: FfJobState`, `message: String?`

Actions:
- `pickFile(uri)` — reads file info via FFprobeKit, auto-populates existing tag values if present.
- `pickCoverArt(uri)`, `removeCoverArt()`, `setStripAll(enabled)`
- Setter for each tag field.
- `save()` — cache input (+ cover art if set), build metadata command, execute, export to MediaStore, record history.
- `cancel()`.

### 3.4 ConvertViewModel (extend)

The EFFECTS tab is a thin routing layer. `ConvertScreen` conditionally shows `WatermarkSubtitleScreen` when the EFFECTS tab is active, which internally uses `WatermarkViewModel` and `SubtitleViewModel` (separate from `ConvertViewModel`). `ConvertViewModel` itself is unchanged — the EFFECTS tab is purely additive.

---

## 4. UI Layer

### 4.1 ConvertScreen (modify)

When `mode == VIDEO`, tabs change from `VIDEO | AUDIO | IMAGE | GIF` to `VIDEO | AUDIO | EFFECTS`:
```
FfSegmentedTabs(
    tabs = if (uiState.mode == ConvertMode.VIDEO)
        listOf("VIDEO", "AUDIO", "EFFECTS")
    else
        listOf("VIDEO", "AUDIO", "IMAGE", "GIF"),
    ...
)
```

When EFFECTS tab is selected (index 2 in video mode), show `WatermarkSubtitleScreen` instead of the normal Convert content.

**Tab reset rule:** When the user switches between VIDEO and AUDIO modes via the mode tabs, the selected effects sub-tab resets to index 0. This prevents the EFFECTS tab from staying selected when switching to AUDIO mode (where EFFECTS is not shown) and landing on a stale state when switching back to VIDEO.

### 4.2 WatermarkSubtitleScreen (new)

Full-screen Composable (or nested Column in ConvertScreen's scroll):

```
FfScreenTitle("WATERMARK & SUBTITLES")
Spacer(16.dp)
File picker zone (same pattern as Convert/Trim/Gif)
Spacer(16.dp)

// Section 1: Watermark
FfSectionHeader("WATERMARK")
Spacer(8.dp)
FfSegmentedTabs(tabs = listOf("IMAGE", "TEXT", "TIMESTAMP"), selectedIndex = watermarkMode)
Spacer(8.dp)
FfCard {
    // Mode-specific controls (image picker, text field, time format)
    // Position dropdown
    // Opacity slider
    // Font size (TEXT/TIMESTAMP modes)
    // Color (TEXT mode)
}
Spacer(16.dp)

// Section 2: Subtitles
FfSectionHeader("SUBTITLES")
Spacer(8.dp)
FfSegmentedTabs(tabs = listOf("SOFT", "HARD", "EXTRACT", "REMOVE"), selectedIndex = subtitleMode)
Spacer(8.dp)
FfCard {
    // Subtitle file picker (SOFT/HARD modes)
    // File chip with remove (when subtitle selected)
}
Spacer(16.dp)

// Job state + message + apply/cancel buttons
```

### 4.3 MetadataScreen (new)

Reachable via nav route `"metadata"`, launched from MoreScreen.

```
FfScreenTitle("METADATA")
Spacer(16.dp)
File picker zone
Spacer(16.dp)
FfCard {
    // Read-only file info: Format, Bitrate, Duration (from ProbeResult)
}
Spacer(16.dp)
FfSectionHeader("EDITABLE TAGS")
Spacer(8.dp)
FfCard {
    FfTextField for each field (Title, Artist, Album, Year, Genre, Comment, Track)
}
Spacer(16.dp)
FfSectionHeader("COVER ART")  // only shown for audio files
FfCard {
    // Preview or placeholder
    // CHANGE / REMOVE buttons
}
Spacer(16.dp)
FfToggle("Strip all metadata on export", ...)
Spacer(24.dp)
FfPrimaryButton("Save Metadata") { viewModel.save() }
```

### 4.4 MoreScreen (modify)

Add a card/button: "METADATA EDITOR" → navigates to `metadata` route.

### 4.5 Navigation (modify)

Add route `composable("metadata") { MetadataScreen() }` to `FormatFactoryApp` NavHost.

---

## 5. Data / Files

### New files

| File | Purpose |
|---|---|
| `data/ffmpeg/WatermarkPosition.kt` | Position enum + overlay expressions |
| `data/ffmpeg/WatermarkColor.kt` | Color enum |
| `data/ffmpeg/SubtitleMode.kt` | Subtitle mode enum |
| `data/ffmpeg/MetadataSet.kt` | Metadata value object |
| `ui/viewmodel/WatermarkViewModel.kt` | Watermark state + execution |
| `ui/viewmodel/SubtitleViewModel.kt` | Subtitle state + execution |
| `ui/viewmodel/MetadataViewModel.kt` | Metadata read/write state |
| `ui/screens/WatermarkSubtitleScreen.kt` | Watermark + subtitle UI |
| `ui/screens/MetadataScreen.kt` | Metadata editor UI |

### Modified files

| File | Change |
|---|---|
| `data/ffmpeg/FFmpegCommandBuilder.kt` | Add watermark, subtitle, metadata builder functions + enums/data classes |
| `ui/screens/ConvertScreen.kt` | Conditional EFFECTS tab in video mode; render WatermarkSubtitleScreen |
| `ui/screens/PlaceholderScreens.kt` (MoreScreen) | Add "METADATA EDITOR" card |
| `ui/navigation/FormatFactoryApp.kt` | Add `metadata` nav route + `MetadataScreen` import |

---

## 6. Error Handling

| Condition | Behavior |
|---|---|
| Watermark with no input file | `message = "SELECT A VIDEO FILE FIRST"` |
| Watermark IMAGE mode with no image | `message = "SELECT AN IMAGE TO OVERLAY"` |
| Watermark TEXT mode with empty text | `message = "ENTER WATERMARK TEXT"` |
| Subtitle SOFT/HARD with no subtitle file | `message = "SELECT A SUBTITLE FILE"` |
| Subtitle EXTRACT with no embedded subs | FFmpegKit fails → history ERROR + `ERROR: <120 chars>` |
| Subtitle file unreadable | `message = "CANNOT READ SUBTITLE FILE"` |
| Metadata with no input file | `message = "SELECT A FILE FIRST"` |
| FFmpegKit failure (any) | repo `Failed` → history ERROR + truncated message |
| Export failure | history `EXPORT FAILED`, message `EXPORT FAILED` |
| Cache/DB exceptions | caught; operation continues or fails with message only |

---

## 7. Testing

### Unit (TDD, `app/src/test`)

**Watermark command builder tests** (`FFmpegCommandBuilderTest` additions):
- `buildWatermarkImage`: overlay filter contains correct position expressions; second input is the image; video re-encoded with libx264.
- `buildWatermarkText`: drawtext filter contains escaped text, fontsize, fontcolor, alpha; correct position; video re-encoded.
- `buildWatermarkTimestamp`: drawtext contains `%{pts\\:hms}`; correct position and alpha.
- Position enum: each position produces the expected x/y expressions.

**Subtitle command builder tests:**
- `buildSubtitleEmbed`: maps v+a+s; `-c copy -c:s mov_text` for MP4; `-c:s srt` for MKV.
- `buildSubtitleBurnIn`: `-vf subtitles=...`; video re-encoded.
- `buildSubtitleExtract`: `-map 0:s:0`; no video/audio flags.
- `buildSubtitleRemove`: `-sn -c copy`.

**Metadata command builder tests:**
- `buildMetadataEdit`: non-null fields emit `-metadata key="value"`; null fields omitted.
- `stripAll = true`: emits `-map_metadata -1`.
- Cover art: second `-i` for cover image; maps video from cover; sets cover metadata tags.
- All fields null + no cover + no strip: command is just `-y -i input -c copy output`.

### Full build

- `./gradlew testDebugUnitTest` — all green (existing + new tests).
- `./gradlew assembleDebug` — SUCCESS.
- APK exported to `docs/build/` with `BUILD_MANIFEST.txt`.

---

## 8. Out of Scope (deferred)

- Video filters & effects (spec §2.8 — brightness, contrast, blur, sharpen, vignette, fade, speed, crop, pad, mirror/flip, sepia, grayscale). These are a separate subsystem.
- Subtitle style customization (font family, size, outline color/width, shadow, alignment).
- Multi-language subtitle tracks (only one subtitle input per operation).
- Batch metadata editing (metadata editor is one file at a time).
- Watermark animation (fade in/out, movement).
- Background/foreground service for watermark/subtitle jobs (same as other screens — no foreground service yet).
