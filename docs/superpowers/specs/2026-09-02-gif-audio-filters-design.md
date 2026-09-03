# Design: v0.2 — GIF Import/Loop/Export + Audio Filter Tools

**Date:** 2026-09-02
**Status:** **IMPLEMENTED** — Shipped in v0.2 GIF + Audio Filters (2026-09-02). 31/31 unit tests green.
**Milestone:** v0.2 (per `docs/BUILD.md` roadmap: "GIF import/loop/export + audio filter tools")

---

## 1. Scope & Placement

Two feature subsystems, both belong to v0.2. They do not change Merge.

### 1.1 GIF (spec §2.7)
New `GifScreen` reached from a **fourth tab (GIF)** on the Convert screen, matching the
wireframe's `seg-tabs` (Video / Audio / GIF). GIF is intentionally NOT a mode inside the
existing Convert AUDIO/VIDEO flow — it is a distinct screen with its own ViewModel, because
GIF processing has different controls and a two-pass palette pipeline.

Supports:
- **Video → GIF** — two-pass palette (`palettegen` → `paletteuse`) for quality output.
- **GIF → GIF re-encode** — existing GIFs re-run through the same palette pipeline so the
  user can change loop / fps / width (re-palettizing also often improves banding).

Controls:
- **FPS** — default 10, options 5/10/15/24.
- **Width** — default 480, height auto (`-1`). Presets 320 / 480 / 720 / SOURCE.
- **Loop** — Infinite (`-loop 0`) / Once (`-loop -1`) / custom count (`-loop N`, -1…65535).

### 1.2 Audio Filters (spec §2.2) — wireframe set only
Applied in the Convert **AUDIO** mode output. Wireframe set (reverb/echo deferred):
- **Volume** — dB slider, -20…+20 dB (`volume=`).
- **Normalize (EBU R128)** — toggle (`loudnorm`).
- **Noise Reduction** — toggle (`anlmdn`).
- **Tempo** — slider 0.5×…2.0× (`atempo`, output tempo label).
- **Pitch Shift** — slider -12…+12 semitones (`asetrate` rate + `aresample` to restore sample rate).
- **Equalizer** — 8 bands, default centre freqs 60/250/1k/4k/8k/12k/16k/20k Hz, gain
  -12…+12 dB each (`equalizer=f=...:t=q:w=1:g=...`).

Filters whether from the Wireframe; **Merge add-audio stays untouched** (scope control).

---

## 2. FFmpeg Command Design

### 2.1 GIF builders (new methods on `FFmpegCommandBuilder`)

`buildGif(inputPath, outputPath, width, fps, loopCount)` returns a single command using
inline split-palette generation (fragments piped in-memory, no separate palette temp file,
no two FFmpeg invocations — robust and atomic):

```
-y -i <input>
-filter_complex "fps=<fps>,scale=<width>:-1:flags=lanczos,split[s0][s1];[s0]palettegen[p];[s1][p]paletteuse=dither=bayer:bayer_scale=5"
-loop <loopCount> <output>
```

- `loopCount`: `0` = infinite, `-1` = once, `1..65535` = fixed repeat count.
- For GIF **input** (re-encode) the same pipeline is used; the `-loop` input flag is applied
  to the output so re-looped copies honour the chosen loop mode.

**No static `palette` file is created** — this keeps the existing cache-only workflow
(input temp + output temp + palette-in-memory) with nothing left behind beyond the two
transient inputs.

Tests: command builder unit tests covering the assembled `-filter_complex`, `-loop`
variants (0 / -1 / N), and width/fps interpolation.

### 2.2 Audio filter chain

New value object in the ffmpeg package:

```kotlin
data class AudioFilterSet(
    val volumeDb: Float = 0f,          // in dB; 0 = skip
    val normalize: Boolean = false,
    val noiseReduce: Boolean = false,
    val tempo: Float = 1f,             // 0.5f..2.0f; 1 = skip
    val pitchSemitones: Int = 0,       // -12..12; 0 = skip
    val eqGainsDb: List<Float> = List(8) { 0f }  // -12..12 per band; all 0 = skip
)
```

`FFmpegCommandBuilder.buildAudioFilterChain(set: AudioFilterSet): String?` returns a
comma-joined `-af` string, or `null` when no filter is active (so Convert can omit `-af`
entirely and keep lossless stream-copy behavior when nothing is applied).

Ordering (deliberate): `volume` → `loudnorm`/`anlmdn`/`equalizer` (static, order-stable) →
`atempo` → `asetrate`/`aresample` last (tempo/pitch are the only ones that change duration/
sample-rate, so they run after the spectral filters).

Pitch implementation (standard FFmpeg pitch-shift):
```
asetrate=44100*2^(<st>/12),aresample=44100
```
Because the input sample rate is unknown until runtime, the chain uses the *output* sample
rate known to Convert (default 44100). Rationale: `atempo` and `asetrate` both operate on
the re-sampled stream the user selected; keeping the explicit rate makes the command
deterministic and testable.

Normalize (`loudnorm`) is target -14 LUFS (the FFmpeg default) — acceptable for v0.2; no
control exposed yet.

Conversion of dB → linear volume uses the standard `volume=<db>dB` syntax (FFmpeg accepts
`dB` directly, e.g. `volume=3dB`), so no manual `10^(db/20)` math is required.

Tests: unit tests for the chain builder — empty set → null; each filter emits the expected
fragment; combined ordering; pitch math `2^(st/12)` formatted to 4 decimals.

### 2.3 Wired into `Request`

`FFmpegCommandBuilder` stays the single command source. Convert's AUDIO path composes
`AudioFilterSet` into a `-af` chain via the new builder. GIF uses `buildGif`. No changes to
the existing VIDEO/AUDIO/trim/merge builders.

---

## 3. ViewModel / UI / Export

### 3.1 GIF
- **`GifViewModel`** (AndroidViewModel, same shape as `TrimViewModel`):
  - State: `inputUri/inputName`, `fps`, `widthPx` (selected preset or SOURCE), `loopMode`
    (INFINITE / ONCE / COUNT) + `loopCount`, `jobState`, `message`.
  - `pickFile` (accepts `video/*` and `image/gif`), setters, `convert()`, `cancel()`.
  - Caches input temp, runs `repository.execute(FFmpegCommandBuilder.buildGif(...), totalDurationSec)`.
  - On `Completed`: `exportToMediaStore(displayName="<base>.gif")` then record history.
- **`GifScreen`** (Compose): mirror of `ConvertScreen`/`TrimScreen` patterns — file-zone
  picker, SegmentedTabs for FPS, `FfOutputChip` grid for width, loop mode dropdown / count
  field, Convert/Cancel buttons, inline job state + error message.

### 3.2 Audio filters — extend Convert AUDIO
- **`ConvertUiState`** gains the `AudioFilterSet` plus the per-band EQ state
  (`eqGainsDb: List<Float>`); the single `audioFilters` setter updates derived values.
- **`ConvertViewModel`** AUDIO path composes the `-af` chain and passes it through
  `FFmpegCommandBuilder.Request`.
- **`ConvertScreen`** AUDIO card gains an "Audio Filters" section: volume slider, normalize
  toggle, noise-reduction toggle, tempo slider, pitch slider, and a compact 8-band EQ
  (8 `FfSlider`s with 60/250/1k/4k/8k/12k/16k/20k labels; no visual bar-graph — matches the
  uppercase text-only design system, extended from the wireframe).

### 3.3 Export refactor (small, safe)
Extract the cache-temp → MediaStore copy currently duplicated in `ConvertViewModel.export`
(`isAudio`-aware) into a shared helper `exportToMediaStore(app, source, displayName, category)`
where `category` in VIDEO / AUDIO / IMAGE (GIF). `MediaStoreExport.exportConvertedFile`
gains an IMAGE path (`MediaStore.Images`, RELATIVE_PATH `Movies/FormatFactory`). The two
existing ViewModels (Convert, Trim) switch to the helper — behavior identical; GIF reuses it.

- **Existing call sites**: `ConvertViewModel.export`, `TrimViewModel.export`.

---

## 4. Data / Files

- `FFmpegCommandBuilder.kt` — add `buildGif`, `buildAudioFilterChain`, `AudioFilterSet`,
  constants for EQ centre frequencies.
- `data/media/MediaStoreExport.kt` — add IMAGE category.
- New: `data/export/ExportHelper.kt` (shared export helper), `ui/viewmodel/GifViewModel.kt`,
  `ui/screens/GifScreen.kt`.
- `ConvertViewModel.kt` / `ConvertScreen.kt` — audio filter fields + UI.
- `ui/theme/*` — no changes (existing palette covers it); possibly extend `Resolution`-like
  enums for GIF width/FPS inline in `GifViewModel`.

---

## 5. Error Handling

- GIF: if input stream can't be read → "CANNOT READ SELECTED FILE"; palette/GIF failure
  surfaces via the existing `FfJobState.Failed` message (truncated 120 chars) in the UI.
- Audio filters: `buildAudioFilterChain` returns null when nothing active — Convert keeps
  stream-copy (no accidental re-encode). EQ bands / sliders clamp to their value ranges at
  the ViewModel.
- Export failures already return a boolean; history records DONE vs EXPORT FAILED as today.

---

## 6. Testing

- Unit (JUnit, `app/src/test`):
  - `FFmpegCommandBuilderTest` — GIF command assembly (palette chain, `-loop` 0/-1/N,
    width/fps interpolation).
  - New `AudioFilterChainTest` — empty→null, per-filter fragment, ordering, pitch math.
- No instrumentation/UI tests (repo convention). Verification is `./gradlew assembleDebug`
  green + existing suite, then a manual device build exported to
  `~/storage/shared/Docs/Build/apk/FormatFactory-v0.2-<date>.apk` with `BUILD_MANIFEST.txt`.

---

## 7. Out of Scope (deferred)
- GIF → video export (only video→GIF and GIF re-encode).
- Reverb / echo audio filters.
- Audio filters on the Merge add-audio path or Trim path.
- Foreground-service-backed background jobs for GIF/filter (still on the later v0.2 list).
