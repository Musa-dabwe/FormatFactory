# Format Factory — Build Pamphlet

## Overview
- Purpose: Android media conversion/processing app (video, audio, GIF) powered by FFmpegKit.
- Current Version: 0.3.2
- Status: In Active Development

## Development Timeline
### 2026-09-02 — Tasks 0-2 (scaffold → buildable skeleton)
Session: `docs/sessions/session-2026-09-02-0230-tasks-1-2.md`
Brief: git init; wired FFmpegKit (maintained fork), Room 2.8.4, Navigation 2.9.8, KSP; fixed the Termux bionic-vs-glibc sqlite-native build blocker; landed Room entities + DAOs with a green TDD test (`AppDatabaseTest`, 3/3).

### 2026-09-02 — Tasks 3-7 (ffmpeg core → convert workspace) — commits 8b6e40a, df8ce42, fff4dec
Brief: `FFmpegCommandBuilder` (TDD, 5 tests) + `FFmpegRepository` (`executeAsync`, `cancel`, StateFlow job/log/state); full dark design system (`ui/components/Design.kt`, `ui/theme/*`); permissions + FORMAT FACTORY label + dark themes.xml; bottom-nav shell (`FormatFactoryApp`, 5 destinations, flat uppercase nav); Convert screen with SAF pickers, codec/resolution/CRF/bitrate/two-pass/hwaccel controls, MediaStore export. 8/8 tests green.

### 2026-09-02 — Tasks 8-9 (trim + batch) — commit c783be8
Session: `docs/sessions/session-2026-09-02-0430-trim-batch.md`
Brief: `Timecode` parse/format (TDD, 3 tests); full Trim screen + `TrimViewModel` (SAF pick, start/end/duration timecode fields, FAST stream-copy vs PRECISE re-encode, trim→cache→MediaStore export `_cut_`); `FFmpegRepository` became a singleton; `FormatFactoryApp` Application + `FormatFactoryDb` Room singleton; history entries recorded on DONE/ERROR; Batch screen renders the running job (progress, live log box, cancel) + Room-backed recent history. 11/11 tests green. First APK exported to `docs/build/`.

### 2026-09-02 — v0.2.1 Merge — commits ef70d1e, 22f6659, d02dd21, e8e5fb9, a92d988, 2bb7b4e
Session: `docs/sessions/session-2026-09-02-0600-merge-v020.md`
 Brief: Concat (fast concat-demuxer auto-detect via FFprobeKit `StreamProbe` / mixed concat-filter re-encode), Add Audio (replace or `amix`), reorderable merge queue, full history + batch integration. Command builders TDD (6 tests) + `StreamProbe` TDD (7 tests); raw-command `execute` overload; `MergeViewModel`+`MergeScreen` (CONCAT queue with move/remove, VIDEO/AUDIO slots with clear, REPLACE/MIX tabs, auto-detected FAST/MIXED path badge). 24/24 tests green. v0.2 APK exported to `docs/build/FormatFactory-v0.2-20260902.apk`.

### 2026-09-02 — v0.2 GIF + Audio Filters — current build
Session: `docs/sessions/session-2026-09-02-0800-gif-audio-filters.md`
Brief: Added GIF create workspace (`buildGif` 2-pass palette, `-loop` 0/1/N; `GifViewModel`+`GifScreen`; IMAGE export to `Pictures/FormatFactory`) and AUDIO filter tools (volume/normalize/noise/tempo/pitch + 8-band EQ via `buildAudioFilterChain`; `ConvertScreen` Audio Filters card; 4-tab bar with IMAGE disabled + GIF→screen). Export refactored into shared `ExportHelper`. Merge patch fixes A-E. 31/31 tests green. APK: `docs/build/FormatFactory-v0.2-2026-09-02.apk`.

### 2026-09-02 — v0.3 Watermark + Subtitles + Metadata — commits 1aa9cf9..8aa470d
Session: `docs/sessions/session-2026-09-02-0900-watermark-subtitles-metadata.md`
Brief: Watermark (IMAGE option-8-position/TEXT drawtext/TIMESTAMP pts\:hms), Subtitles (SOFT mov_text/srt, HARD burn-in with filter-graph path escaping, EXTRACT .srt-enforced, REMOVE -sn), Metadata editor (FFprobe file info, editable tag fields via -metadata with year->date key, cover art -map 0:a -map 1:v, strip-all -map_metadata -1). Constant 4-tab VIDEO|AUDIO|EFFECTS|GIF bar with EFFECTS disabled in audio mode. 60/60 unit tests green (+20 new: 5 watermark + 7 subtitle + 6 metadata + 2 StreamProbe). APK: `docs/build/FormatFactory-v0.3-2026-09-02.apk`.

### 2026-09-03 — v0.3.1 Deferred Minors — commit 0f795a7
Brief: Removed unused `isMp4` local variable in `SubtitleViewModel` (was always true, output format hardcoded to mp4). Removed redundant mp3 check in `MetadataViewModel.isAudioExt()` (mp3 already contained in the audio extensions list). 60/60 unit tests unchanged green. APK: `FormatFactory-v0.3.1-2026-09-03.apk` (81,611,389 bytes, md5 e0c2c1b2ba54c5df11f932205c08e7df).

### 2026-09-03 — v0.3.2 Crash Fix + Smoke Tests — commits bd10239, 627ade8
Brief: Fixed critical crash when tapping EFFECTS tab — `WatermarkSubtitleScreen`'s root `Column` used `.fillMaxSize().verticalScroll()` nested inside `ConvertScreen`'s parent `Column` which already provided `.verticalScroll()`, causing Compose `IllegalStateException: Vertically scrollable component was measured with an infinity maximum height constraints`. Fix: removed redundant `fillMaxSize` + `verticalScroll` from `WatermarkSubtitleScreen`. Also wired `MainActivity` to call `FormatFactoryApp()` composable (was rendering bare "FORMAT FACTORY" title). Full device smoke test on OPPO PCLM50 (Android 12, wireless ADB): all 7 screens verified, zero crashes, tab round-trips, bottom nav, sub-routes all PASS. 60/60 unit tests unchanged green. APK: `FormatFactory-v0.3.2-debug.apk` (81,734,741 bytes, md5 97b6466d9a98cf64637f9dbc2ad97ccd).

## Architecture Overview
MVVM + Repository. UI: Jetpack Compose + Material3 + Navigation Compose. Data: Room DB (`convert_presets`, `history_entries`). FFmpeg: FFmpegKit full via `dev.ffmpegkit-maintained`. File access: SAF + MediaStore (pending).

## Bugs Discovered & Fixed
### Critical
- com.arthenica FFmpegKit artifacts removed from Maven Central → use `dev.ffmpegkit-maintained:ffmpeg-kit-full:6.0.3`.
- Room KSP DatabaseVerifier cannot load a sqlite native on Termux (glibc vs bionic) → sqlite-jdbc 3.45.1.0 `Linux-Android/aarch64` native + `org.sqlite.lib.path/name` on both jvmargs sets + `kotlin.compiler.execution.strategy=in-process`; stale Gradle/Kotlin daemons must be hard-killed after config edits.
- `WatermarkSubtitleScreen` nested `verticalScroll` inside `ConvertScreen`'s `verticalScroll` → Compose `IllegalStateException` (infinite height constraints). Fixed v0.3.2 by removing redundant scroll from child.
- `MainActivity` never called `FormatFactoryApp()` composable → app showed bare "FORMAT FACTORY" title with no navigation. Fixed v0.3.2.

## Testing Methodology
- JUnit 4 unit tests; pure logic (Room entities, command builder) in `app/src/test`.
- No instrumentation/UI tests yet; no Robolectric.

## Build Outputs
Location: `docs/build/` (gitignored).
- FormatFactory-v0.1-20260902.apk — v0.1 (Tasks 0-9).
- FormatFactory-v0.2-20260902.apk — v0.2.1 Merge (80644733 bytes, md5 529846318355adedef0bd5e76ec55816).
- FormatFactory-v0.2-2026-09-02.apk — v0.2 GIF + Audio Filters (80727215 bytes, md5 a46d33433269d88a682ec7961e32844b).
- FormatFactory-v0.3-2026-09-02.apk — v0.3 Watermark + Subtitles + Metadata (80866381 bytes, md5 d39c29df416983a6d645382f9b5a19ea).
- FormatFactory-v0.3.1-2026-09-03.apk — v0.3.1 Deferred Minors (81611389 bytes, md5 e0c2c1b2ba54c5df11f932205c08e7df).
- FormatFactory-v0.3.2-debug.apk — v0.3.2 Crash Fix + Smoke Tests (81734741 bytes, md5 97b6466d9a98cf64637f9dbc2ad97ccd).

## Future Roadmap
- [x] Task 3: FFmpegRepository (command builder, executeAsync, cancelSession)
- [x] Task 4: design system (dark KDE-Material, uppercase text-only)
- [x] Task 5: permissions + FORMAT FACTORY label
- [x] Task 6: bottom-nav shell (Convert/Trim/Merge/Batch/More)
- [x] Task 7: Convert screen + SAF picker
- [x] Task 8: Trim fast/precise re-encode
- [x] Task 9: progress/log UI + export manifest
- [x] v0.2: Merge (concat/add-audio) — done (2026-09-02)
- [x] v0.3: Watermark (image/text/timestamp) + Subtitles (soft/hard/extract/remove) + Metadata editor — done (2026-09-02)
- [x] v0.3.1: Deferred code cleanup — done (2026-09-03)
- [x] v0.3.2: Crash fix (nested scroll) + full device smoke tests — done (2026-09-03)
- [ ] v0.4: Thumbnail/image extraction screen
- [ ] v0.4: Video filters & effects (brightness/contrast/saturation/blur/sharpen/vignette/fade/speed/crop)
- [ ] v0.5: Presets CRUD in More screen
- [ ] v0.5: History detail view (tap to inspect job)
- [ ] v0.5: Batch queue backing from Room (multi-job sequential execution)
- [ ] v0.5: Notification + foreground service for long jobs
- [ ] v0.6: Frame rate / aspect ratio / rotation / deinterlace / speed preset in Convert
- [ ] v0.6: Audio VBR / channel layout controls