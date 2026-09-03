# Design: Merge/Concat + Add Audio (v0.2.1)

Date: 2026-09-02
Status: **IMPLEMENTED** — Shipped in v0.2.1 (2026-09-02). 24/24 unit tests green.

## Context

v0.2 of Format Factory is Merge/concat, audio filters, and GIF export (milestone table, `Docs/format-factory-spec.md`). This is the first sub-project: **Merge**, scoped by the user to **Concat + Add Audio** modes (wireframe 3A, `Docs/format-factory-wireframe.html`). Side-by-Side, PiP, and crossfade are deferred to v0.3.

The app is MVVM + a singleton `FFmpegRepository`, Jetpack Compose + Material3 with the format factory design system (dark, zero corner radius, uppercase text-only controls), Room history already wired (`HistoryEntry`, `FormatFactoryDb`), MediaStore export helpers (`MediaStoreExport`, `MediaDuration`), and a TDD'd `FFmpegCommandBuilder`. The Batch screen already renders live job state, progress, and a log box because the repository is a shared singleton.

## Goals

- Concatenate 2+ media files into one output.
  - Fast path: same container + identical stream parameters → `concat` demuxer, `-c copy` (no re-encode).
  - Fallback: mixed formats or mismatched streams → `concat` filter, re-encode.
  - Path selection is **auto-detected by probing** each input; the active path is surfaced in the UI.
- Add an audio track onto a video: **Replace** (drop video's audio, mux new audio) or **Mix** (amix video audio + new audio, keep video stream copy).
- Full history integration, shared job progress (Batch screen), MediaStore export, cancel support.

## Non-Goals (v0.2.1)

- No stack (hstack/vstack), PiP overlay, or crossfade transitions.
- No GIF export, no audio filters (separate v0.2 sub-projects).
- No drag-to-reorder — reorder via text buttons only (design system has no icons).
- No replacing the existing conversion/trim command surface.

## Architecture

All new/mutated modules follow existing patterns (MVVM; single FFmpegKit caller).

### 1. Command layer — `FFmpegCommandBuilder` (extend)

Three new pure functions returning a full command string (same style as `build()`):

- `buildConcatDemuxer(scriptPath: String, outputPath: String): String`
  - `ffmpeg -y -f concat -safe 0 -i <scriptPath> -c copy <outputPath>`
  - The `concat.txt` script (one `file '<abs path>'` line per input) is written by the caller.
  - Works for matching video clips and for audio-only sources (all params equal) alike.
- `buildConcatFilter(paths: List<String>, outputPath: String, hasVideo: Boolean, hasAudio: Boolean): String`
  - `n = paths.size`. Stream presence flags come from the probes: `hasVideo` = **every** item has a video stream, `hasAudio` = **every** item has an audio stream (null probe → assume both true so re-encode never drops a real stream).
  - Composite filter per layout:
    - v+a (`hasVideo && hasAudio`): `[0:v][0:a]…[<n-1>:v][<n-1>:a]concat=n=<n>:v=1:a=1[outv][outa]`, map `[outv]` and `[outa]`.
    - v only: `[0:v]…[<n-1>:v]concat=n=<n>:v=1:a=0[outv]`, map `[outv]`.
    - a only: `[0:a]…[<n-1>:a]concat=n=<n>:v=0:a=1[outa]`, map `[outa]`.
  - Re-encodes video with libx264, audio with aac (defaults; no quality sliders in v0.2.1).
- `buildAddAudio(videoPath: String, audioPath: String, outputPath: String, mix: Boolean): String`
  - Replace: `-i video -i audio -map 0:v -map 1:a -c:v copy -c:a aac`
  - Mix: `-filter_complex "[0:a][1:a]amix=inputs=2:duration=longest[a]" -map 0:v -map "[a]" -c:v copy -c:a aac`

### 2. `data/media/StreamProbe.kt` (new)

- `data class StreamInfo(type: String, codec: String?, width: Int?, height: Int?, sampleRate: Long?, channels: Int?)`
- `data class ProbeResult(val video: StreamInfo?, val audio: StreamInfo?)`
- `fun probe(context: Context, uri: Uri): ProbeResult` — once per source, via `FFprobeKit.getMediaInformation` (FFmpegKit full already includes FFprobeKit). Returns the first video stream's info and the first audio stream's info (nulls with no throw on any failure).
- `fun sameParams(infos: List<StreamInfo?>): Boolean` — null-safe pure comparison over (type, codec, width, height, sampleRate, channels). Empty/single lists return false.
- Fast-path rule (in MergeViewModel): **all items share one lowercase file extension AND `sameParams(videoInfos)` AND `sameParams(audioInfos)`** → `buildConcatDemuxer`; otherwise `buildConcatFilter`. Any null probe → re-encode fallback (never fast-path on uncertain data; re-encode always produces a valid result for concat).

### 3. `FFmpegRepository` (extend)

- Add `execute(command: String, outputPath: String, totalDurationSec: Double? = null)`.
- Refactor existing `execute(request, totalDurationSec)` to build the command then delegate to the new overload. Behavior, callbacks, log box, `currentLabel` (output filename), cancel — unchanged. Repository remains the only class that touches FFmpegKit.

### 4. `ui/viewmodel/MergeViewModel.kt` (new)

State (`MergeUiState`):
- `mode: MergeMode` — `CONCAT`, `ADD_AUDIO`.
- `items: List<MergeItem>` — `itemId: Long, name: String, uri: Uri, durationSec: Double`. Ordered, concat input list.
- `videoSlot: MergeItem?`, `audioSlot: MergeItem?` — required pair for Add Audio.
- `mix: Boolean` — Add Audio mode; default `false` (Replace).
- `activePath: String?` — after a merge run (or probing on add), `"SAME FORMAT — FAST"` or `"MIXED — RE-ENCODE"`; shown as a badge in Concat mode.
- `jobState: FfJobState`, `message: String?`.

Actions:
- `setMode`, `setMix`.
- `addFile(uri)` — append to `items` (dedupe by lastPathSegment), probe `durationSec` via `MediaDuration.ofUri`; refresh `activePath` estimation when feasible (probe all via StreamProbe; cheap enough for ≤ handful of clips).
- `removeItem(itemId)`, `moveUp(itemId)`, `moveDown(itemId)` — bounded index swaps; `moveUp` disabled at index 0 etc.
- `setVideoSlot(uri)`, `setAudioSlot(uri)`.
- `merge()`:
  1. Validate: CONCAT needs ≥2 items; ADD_AUDIO needs video+audio. Set message otherwise.
  2. Guard against double-run (`jobState is Running`).
  3. Cache every source into `app.cacheDir` (copy via contentResolver, same as Convert/Trim).
  4. Probe streams; compute concat path (demuxer vs filter); build command; sum durations for `totalDurationSec`.
  5. `repository.execute(command, outputPath, totalDurationSec)`.
  6. Collect repo state: `Completed` → export via `MediaStoreExport.exportConvertedFile` → history DONE + "DONE" message; `Failed` → history ERROR + truncated message; `Cancelled` → silent Idle.
- `cancel() = repository.cancel()`.

Output naming (cache + export display): `{first}_concat_{timestamp}` / `{video}_audio_{timestamp}`, extension = first item's extension (concat) or video's extension (add audio); default `mp4`.

### 5. `ui/screens/MergeScreen.kt` (rework placeholder)

- `FfScreenTitle("Merge & Combine")`.
- Mode: `FfSegmentedTabs(listOf("CONCAT", "ADD AUDIO"))`.
- Concat mode:
  - File card: one row per item — `MOVE UP`, `MOVE DOWN`, `NAME — DURATION`, `REMOVE` (text-only buttons; disabled states honored).
  - `ADD FILE` secondary button → `OpenDocument` multi-select `arrayOf("video/*", "audio/*")`.
  - Info row: `X CLIPS · TOTAL <Timecode.format(sum)>`.
  - Active-path badge text under the file card (`SAME FORMAT — FAST` / `MIXED — RE-ENCODE`), refreshed on add/remove.
- Add Audio mode:
  - Two slots rendered as fixed cards: `VIDEO` and `AUDIO`, each with own `ADD FILE` (`video/*` and `audio/*` respectively) and a `REMOVE`; shown selected name + duration.
  - `FfSegmentedTabs(listOf("REPLACE", "MIX"))`.
- `MESSAGE` line (secondary color; `FfError` when it starts with `ERROR`).
- `MERGE` primary button; when Running show `CANCEL` secondary instead.
- Follows design system: uppercase, no icons, zero radii, exact palette tokens.

### 6. History, Batch, manifest — reuse

- `recordHistory(state, output)` identical to Convert/Trim (`FormatFactoryDb.historyDao().insert`), wrapped in try/catch.
- Batch screen picks up merge jobs automatically (shared singleton + history flow already wired).
- Build artifact exported to `~/storage/shared/Docs/Build/apk/` + `BUILD_MANIFEST.txt`.

## Data Flow

```
MergeScreen ——> MergeViewModel.merge()
    ├─ cache each source (contentResolver copy to cacheDir)
    ├─ StreamProbe.probe(each)  → sameParams ? demuxer : filter
    ├─ FFmpegCommandBuilder.buildConcat* / buildAddAudio
    └─ FFmpegRepository.execute(command, outputPath, totalDurationSec=Σ)
         └─ (callbacks) state/log/currentLabel flows
              ├─ Batch screen (live progress + log)
              └─ MergeViewModel collect → Completed → MediaStoreExport +
                                            HistoryEntry(DONE|ERROR)
```

## Error Handling

| Condition | Behavior |
|---|---|
| CONCAT with <2 items | message `SELECT AT LEAST 2 FILES`, no run |
| ADD_AUDIO missing a slot | message `SELECT A VIDEO AND AN AUDIO FILE` |
| Probe returns null for any input | treat as mixed → re-encode path (never fail) |
| Source unreadable at cache time | message `CANNOT READ SELECTED FILE`, no run |
| FFmpegKit failure | repo `Failed` → history ERROR + `ERROR: <120 chars>` |
| Export failure | history `EXPORT FAILED`, message `EXPORT FAILED` |
| Cache/DB exceptions | caught; operation continues or fails with message only |

## Testing

- **Unit (TDD first)**: command vector tests in `FFmpegCommandBuilderTest` for all three new functions (demuxer script+args, concat filter with audio / video-only / audio-only, add-audio replace / mix).
- **Unit**: `StreamInfo.sameParams` — exact match true; any stream-param mismatch false; any null false; empty/single false. Probe-result video/audio split.
- **Full build**: `testDebugUnitTest` all green (existing 11 + new), `assembleDebug` SUCCESS.
- **Manual on-device** (deferred to device test session): 2 mp4 clips same params → fast path; mixed mkv+mp4 → re-encode; add-audio replace and mix.

## Success Criteria

- Two same-extension mp4 clips merge into one playable mp4 without visual re-encode artifacts.
- Mixed inputs produce a valid merged file via re-encode.
- Adding audio to a video yields a file with the new audio (Replace) or original+new mixed (Mix), video stream intact.
- Merge activity appears in Batch queue (progress/log) and writes a history row.
- All unit tests green; APK export + `BUILD_MANIFEST.txt`; commit.

## Out of Scope (next round)

- hstack/vstack, PiP, crossfade (`xfade`), concat progress ETA, quality controls for the re-encode path, drag-to-reorder, GIF, audio filters.