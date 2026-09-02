# Session: 2026-09-02 08:00 — GIF + Audio Filters v0.2
**Duration**: 08:00 – 08:55
**Project**: Format Factory

## Objective
Implement two v0.2 subsystems per `docs/superpowers/specs/2026-09-02-gif-audio-filters-design.md`: GIF import/loop/export (new GifScreen + GifViewModel) and audio filter tools (extend Convert), plus a 5-fix Merge patch pass (A-E). TDD throughout.

## Research Phase
- Reused existing patterns: `TrimViewModel`/`MergeViewModel` (cache→execute→export→history flow), `FFmpegRepository.execute(command, outputPath, totalDurationSec)`, `MediaDuration.ofUri`, `MediaStoreExport`, design-system components (`FfOutputChip`, `FfSegmentedTabs` incl. new `disabledIndices`, `FfSlider`, `FfDropdownRow`, `FfSectionHeader`, `FfCard`, `FfToggle`).
- Confirmed `HistoryEntry(timestamp, inputPath, outputPath, status, durationMs)` signature and `repository.execute(String,String,Double?)` overload before writing `GifViewModel`.

## Implementation Steps
1. **Merge patch fixes A-E** (before new subsystems):
   - FIX A: concat-demuxer runtime failure auto-retries with `buildConcatFilter` (`pendingReencode` + `ReencodeRetry`).
   - FIX B: `buildConcatFilter` emits `-ar 44100` after `-c:a aac`; tests updated.
   - FIX C: amix `duration=longest` → `duration=first`; test updated.
   - FIX D: ADD_AUDIO output extension hardcoded `.mp4` (removed `substringAfterLast` logic).
   - FIX E: already correct (MergeViewModel used `maxOf` durations); no change.
2. **SUBSYSTEM 2 — audio filters (TDD)**: `AudioFilterSet` + `buildAudioFilterChain(set, sampleRate): String?` + `EQ_FREQUENCIES_HZ` in `FFmpegCommandBuilder`; `Request.audioFilterSet/audioSampleRate`; `-af` emitted after `-crf`. 11 tests in `AudioFilterChainTest` (empty→null, volume, normalize+noise, tempo, pitch @44100/48000, full ordering, non-zero EQ bands, `-af` omission, `-af` emission).
3. **SUBSYSTEM 2 — Convert wiring**: `ConvertUiState` += `sampleRate`, `audioFilters`; setters; AUDIO path passes chain+sampleRate. `ConvertScreen`: tabs → `["VIDEO","AUDIO","IMAGE","GIF"]` with IMAGE disabled (Correction 3) and GIF → `onOpenGif()`; Audio Filters card (volume slider, normalize/noise toggles, tempo/pitch sliders, 8-band vertical EQ list, Correction 6).
4. **SUBSYSTEM 1 — GIF (TDD)**: 5 failing tests → `buildGif(input, output, width: Int?, fps, loopCount)` with palette 2-pass pipeline and `-loop` 0/1/N (Correction 1); width=null omits `scale` (SOURCE).
5. **Export refactor**: `MediaStoreExport` gained `ExportCategory` (VIDEO/AUDIO/IMAGE with `Pictures/FormatFactory` per Correction 2) + category overload; new `data/export/ExportHelper.kt`; Convert + Trim switched to helper (behavior identical). GIF uses IMAGE category.
6. **SUBSYSTEM 1 — VM + Screen**: `GifViewModel` (width/fps/loopMode/loopCount state, cache→execute→export IMAGE→history) + `GifScreen` (file picker `video/*`+`image/gif`, width chips, fps tabs, loop dropdown + count field, Convert/Cancel). Wire `gif` route in `FormatFactoryApp` NavHost → `ConvertScreen(onOpenGif = { navController.navigate("gif") })`.

## Bugs Discovered & Fixed
- Compile error: removed `VideoCodec` import while swapping in `FFmpegCommandBuilder` — `CodecDropdown` still referenced `VideoCodec` unqualified. Re-added both imports.
- `HistoryEntry` guessed signature was wrong (used `type/detail/state`); corrected to the real `timestamp/inputPath/outputPath/status/durationMs` per `TrimViewModel.recordHistory`.

## Testing Performed
- **Unit Tests**: `testDebugUnitTest` BUILD SUCCESSFUL — includes 11 audio-filter + 5 GIF + updated concat/amix tests. 31/31 green.
- **Integration**: `compileDebugKotlin` + `assembleDebug` both SUCCESS.
- **Manual**: none (repo convention: assembleDebug + suite, then device export).

## Key Decisions Made
- GIF loop counts: `INFINITE=0`, `ONCE=1`, `COUNT`→`loopCount` (2..65535), per Correction 1 (not `-1`).
- IMAGE export RELATIVE_PATH `Pictures/FormatFactory` (Correction 2, overriding the spec's `Movies/`).
- EQ rendered as 8 vertical sliders with text labels (design-system caption style, no visual bars) per Correction 6.

## Build Outputs Generated
Path: `docs/build/` (moved here from `~/storage/shared/Docs/Build/apk/` in a later housekeeping pass)
Files created:
  - `FormatFactory-v0.2-2026-09-02.apk` (80727215 bytes, md5 a46d33433269d88a682ec7961e32844b)
  - `BUILD_MANIFEST.txt` (updated)

## Issues & Blockers
- None. Stale-daemon sqlite issue did not recur this session.

## Next Session Priorities
- [ ] Manual device run of GIF + audio-filter flows; verify MediaStore images land in `Pictures/FormatFactory`.
- [ ] Wire IMAGE convert tab (currently disabled) to an image-conversion screen.
- [ ] Update `docs/BUILD.md` timeline entry for this v0.2 build.
