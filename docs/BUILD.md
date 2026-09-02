# Format Factory — Build Pamphlet

## Overview
- Purpose: Android media conversion/processing app (video, audio, GIF) powered by FFmpegKit.
- Current Version: 0.3-dev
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

## Architecture Overview
MVVM + Repository. UI: Jetpack Compose + Material3 + Navigation Compose. Data: Room DB (`convert_presets`, `history_entries`). FFmpeg: FFmpegKit full via `dev.ffmpegkit-maintained`. File access: SAF + MediaStore (pending).

## Bugs Discovered & Fixed
### Critical
- com.arthenica FFmpegKit artifacts removed from Maven Central → use `dev.ffmpegkit-maintained:ffmpeg-kit-full:6.0.3`.
- Room KSP DatabaseVerifier cannot load a sqlite native on Termux (glibc vs bionic) → sqlite-jdbc 3.45.1.0 `Linux-Android/aarch64` native + `org.sqlite.lib.path/name` on both jvmargs sets + `kotlin.compiler.execution.strategy=in-process`; stale Gradle/Kotlin daemons must be hard-killed after config edits.

## Testing Methodology
- JUnit 4 unit tests; pure logic (Room entities, command builder) in `app/src/test`.
- No instrumentation/UI tests yet; no Robolectric.

## Build Outputs
Location: `docs/build/` (gitignored).
- FormatFactory-v0.1-20260902.apk — v0.1 (Tasks 0-9).
- FormatFactory-v0.2-20260902.apk — v0.2.1 Merge (80644733 bytes, md5 529846318355adedef0bd5e76ec55816).
- FormatFactory-v0.2-2026-09-02.apk — v0.2 GIF + Audio Filters (80727215 bytes, md5 a46d33433269d88a682ec7961e32844b).
- FormatFactory-v0.3-2026-09-02.apk — v0.3 Watermark + Subtitles + Metadata (80866381 bytes, md5 d39c29df416983a6d645382f9b5a19ea).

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
- [ ] v0.2: presets CRUD in More, notification + foreground service for jobs, history detail view, batch queue backing from Room
- [ ] v0.2: GIF import/loop/export + audio filter tools (volume/normalize/equalizer, reverb/echo)