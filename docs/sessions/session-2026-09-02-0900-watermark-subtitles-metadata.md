# Session: 2026-09-02 09:00 — Watermark + Subtitles + Metadata v0.3
**Duration**: 09:00 – 14:45
**Project**: Format Factory

## Objective
Implement the v0.3 plan (`docs/superpowers/plans/2026-09-02-watermark-subtitles-metadata.md`): Watermark (image/text/timestamp), Subtitles (soft/hard/extract/remove), and a Metadata editor (probe info, editable tags, cover art, strip-all), wired into the EXTRACT/Convert EFFECTS tab and a new metadata nav route. TDD throughout via subagent-driven development (SDD) on `master`.

## Research Phase
- Reused existing patterns: cache→execute→export→history flow from `TrimViewModel`/`MergeViewModel`, `FFmpegRepository.instance.execute(command, outputPath, totalDurationSec?=null)`, `MediaDuration.ofUri`, `ExportHelper.exportToMediaStore(app, source, displayName, category)` with `ExportCategory` (VIDEO/AUDIO), `HistoryEntry` + `FormatFactoryDb.historyDao()`, and design-system components (`FfCard`, `FfSegmentedTabs` w/ `disabledIndices`, `FfSlider`, `FfDropdownRow`, `FfTextField`, `FfToggle`, `FfPrimaryButton`, `FfSecondaryButton`, `FfSectionHeader`, `FfScreenTitle`).
- Verified interfaces against the real code before writing each layer:
  - `FfJobState` (Idle/Running(progress)/Completed/Failed/Cancelled), `ExportHelper`, `HistoryEntry`, `MediaDuration`.
  - FFprobe `MediaInformation.getNumberProperty("duration")` returns `Long` on Android — so `ProbeResult.durationSec` uses `info.duration?.toDoubleOrNull()` (String seconds), not the Long number property.
  - `FFmpegRepository.execute` signature and the current `ConvertScreen.kt` tab block at lines 115-125 before the EFFECTS rework (Tasks 7/8).

## Implementation Steps
1. **Task 1 — Watermark builders (TDD)**: `buildWatermarkImage/Text/Timestamp` + `WatermarkPosition` (8) + `WatermarkColor` (4) + `escapeDrawtext` in `FFmpegCommandBuilder` (`FFmpegCommandBuilder.kt`). 5 new tests (16→21). Commit `1aa9cf9`.
2. **Task 2 — Subtitle builders (TDD)**: `buildSubtitleEmbed/BurnIn/Extract/Remove` + `escapeSubtitlePath` in `FFmpegCommandBuilder` (`FFmpegCommandBuilder.kt`). Burn-in uses a filter-graph with path escaping (space-and-colon vector); Extract enforces `.srt` extension. 7 new tests (21→28). Commit `05078ba`.
3. **Task 3 — Metadata builder (TDD)**: `MetadataSet` data class + `buildMetadataEdit(inputPath, outputPath, metadata)` in `FFmpegCommandBuilder` (`FFmpegCommandBuilder.kt`). Year maps to `date` key; cover art uses `-map 0:a -map 1:v` with `:v:0` labels; `-c copy` comes last; no faststart (spec §2.3). 6 new tests (28→34). Commit `90c90d9`.
4. **Task 4 — ProbeResult extension (TDD)**: `ProbeResult` gained `format/bitrate/durationSec` (5-field) and `StreamProbe.probe` fills them (`StreamProbe.kt`). 2 new probe tests (7→9). Commit `989a3c3`.
5. **Task 5 — Watermark + Subtitle ViewModels**: `WatermarkViewModel.kt` + `SubtitleViewModel.kt` created verbatim per plan (shared-input `pickFile` into both VMs per spec §3.5; ERROR guards; export + history). Compile gate passed. Commit `c10ed14`.
6. **Task 6 — MetadataViewModel**: `MetadataViewModel.kt` created verbatim per plan (probe-on-pick via cache, tag setters, cover art, strip-all, save→cache→export→history). Compile gate passed. Commit `5b72bd2`.
7. **Task 7 — EFFECTS tab + WatermarkSubtitleScreen**: created `WatermarkSubtitleScreen.kt` (single shared source-video drop zone feeds both VMs; watermark IMAGE/TEXT/TIMESTAMP + subtitle SOFT/HARD/EXTRACT/REMOVE pickers/dropdowns/sliders; deterministic APPLY: subtitle if a subtitle file is chosen, else watermark) and reworked `ConvertScreen` to a constant `VIDEO|AUDIO|EFFECTS|GIF` bar with EFFECTS greyed in AUDIO mode and VIDEO↔AUDIO resetting the tab. Commit `39a1473`.
8. **Task 8 — Metadata screen + nav**: created `MetadataScreen.kt` (file-info probe display, 7 editable tag fields, cover-art CHANGE/REMOVE, strip-all toggle, Save/Cancel); reworked `MoreScreen` in `PlaceholderScreens.kt` to a tappable METADATA EDITOR card; added the `metadata` route in `FormatFactoryApp.kt` NavHost. Commit `8aa470d`.
9. **Task 9 — Verification + docs + export**: full `testDebugUnitTest` + `assembleDebug` (60/60 green), exported `docs/build/FormatFactory-v0.3-2026-09-02.apk`, wrote `BUILD_MANIFEST.txt`, `BUILD.md` timeline entry, this session log.

## Bugs Discovered & Fixed
- None at runtime (no device run this session — manual smoke-test deferred to next session per repo convention). Build-level notes:
  - FFprobe `duration` is a `Long` number property on Android; `ProbeResult.durationSec` correctly reads the String `MediaInformation.duration` instead (Task 4).
- **Deferred minors (review-flagged, plan-mandated, zero functional impact)**:
  - `SubtitleViewModel.isMp4` unused local (kept per plan, Task 5).
  - `MetadataViewModel.export` redundant `ext.equals("mp3", true) ||` since `isAudioExt` already contains "mp3" (kept per plan, Task 6).

## Testing Performed
- **Unit Tests**: `testDebugUnitTest` BUILD SUCCESSFUL — 60/60 green across 5 files: `AppDatabaseTest` 3, `AudioFilterChainTest` 11, `FFmpegCommandBuilderTest` 34, `TimecodeTest` 3, `StreamProbeTest` 9 (+20 new: 5 watermark + 7 subtitle + 6 metadata + 2 StreamProbe). Includes the mandated space-and-colon burn-in path, `.srt` enforcement, year→date, and cover-art `:v:0` mapping vectors.
- **Integration**: `assembleDebug` BUILD SUCCESSFUL; APK produced.
- **Manual**: none (device smoke-test deferred — see Next Session Priorities).

## Key Decisions Made
- **One source video, two VMs**: the EFFECTS-tab drop zone stores the picked URI into BOTH `WatermarkViewModel` and `SubtitleViewModel` (each still holding its own `inputUri`, spec §3.5). The single-zone convenience was chosen over literal re-pick-per-tab.
- **Apply precedence**: watermark and subtitle share the single `FFmpegRepository` (one job at a time); APPLY runs subtitle when a subtitle file is chosen, else watermark. This keeps a subtitle-only pass from being blocked by an untouched default-IMAGE watermark section.
- **Faststart consistency**: watermark + subtitle burn/embed/remove add `-movflags +faststart` for `.mp4` (matching convert/merge builders); the metadata builder deliberately omits it (spec §2.3).
- **Constants**: tab reset rule (VIDEO↔AUDIO returns EFFECTS to its own index) keeps EFFECTS from persisting into disabled AUDIO mode.

## Build Outputs Generated
Path: `docs/build/`
Files created:
  - `FormatFactory-v0.3-2026-09-02.apk` (80866381 bytes, md5 d39c29df416983a6d645382f9b5a19ea)
  - `BUILD_MANIFEST.txt` (overwritten for v0.3)

## Issues & Blockers
- None. Stale-daemon sqlite issue did not recur.
- SDD `task-brief` scripts were patched for Termux (`/data/data/com.termux/files/usr/glibc/bin/bash` shebang) because the originals failed on `/usr/bin/env`.

## Next Session Priorities
- [ ] Manual device run: EFFECTS tab show/grey/reset; watermark TEXT+TIMESTAMP burn; subtitle HARD with space/colon path; metadata MP3 probe + year→date + single cover stream.
- [ ] Install `docs/build/FormatFactory-v0.3-2026-09-02.apk` via `./gradlew installDebug` and confirm MediaStore exports.
- [ ] Reconsider Image-convert tab (still disabled in ConvertScreen).
