# Changelog

All notable changes to **Format Factory** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.0.0] - 2026-12-11

The current release (`versionName` `1.0`) covering the work merged between September and December 2026.

### Added

- Real-time progress bar, percentage, and ETA for every FFmpeg job, driven by the statistics callback and `ProgressEstimator`.
- Resolution presets derived from the source aspect ratio, plus automatic encode defaults instead of raw CRF/bitrate sliders.
- Container-aware codec policy: the codec list follows the chosen output container, and an invalid manual `COPY` is blocked with a fallback to `AUTO`.
- Snapped audio slider values and accessibility semantics for the audio controls.
- `FFmpegResult` logcat line for every session: session id, return code, status, elapsed time, and output. Successful runs keep the head of the output; failures keep the tail so the real error survives the version banner.
- Batch log panel that renders one line per row with no wrapping, clips at the panel edge, draws faint row dividers, and follows the newest output. Scrolling up pauses following; returning to the bottom resumes it.
- `CLEAR HISTORY` action for the recent-history list.
- Clickable `DONE` history rows: the exported file is resolved through MediaStore and opened in the device's default media player.

### Changed

- Audio filter chain now runs `loudnorm` **after** `asetrate` and ends with a single `aresample` back to the selected rate. Previously `loudnorm` resampled to 192 kHz before the pitch stage, stretching the audio (a +7 semitone shift produced 243 s instead of ~61 s).
- Video rotation is baked into the pixels and scaling is portrait-aware, fixing sideways and letterboxed exports.
- Large-file staging now reports progress; bottom-navigation insets were corrected.

### Fixed

- Duplicate MediaStore exports and duplicate history rows for a single conversion.
- Pitch-shift jobs producing incorrect duration and pitch when normalization was enabled.
- Video rotation and letterboxing edge cases.
- Convert/video-tab crashes and several FFmpeg reliability issues.

## [0.3.2] - 2026-09-03

### Fixed

- Crash when opening the `EFFECTS` tab caused by a nested vertical scroll (infinite height constraints).
- `MainActivity` rendering only the bare title instead of the app shell.

### Changed

- Full on-device smoke test across all screens; debug APK exported.

## [0.3.1] - 2026-09-03

### Changed

- Removed an unused `isMp4` local in `SubtitleViewModel`.
- Removed a redundant MP3 check in `MetadataViewModel` (already covered by the audio extension list).

## [0.3.0] - 2026-09-02

### Added

- Watermarks: image overlays with position/opacity/scale, text watermarks, and timestamp overlays.
- Subtitles: soft embed, hard burn-in, extraction, and removal.
- Metadata editor with file-info probe, editable tag fields, cover art, and strip-all.
- Constant four-tab workspace bar (`VIDEO | AUDIO | EFFECTS | GIF`).

## [0.2.1] - 2026-09-02

### Added

- Merge workspace: concat demuxer for same-format files, concat filter for mixed formats, add-audio with replace or `amix`, and a reorderable queue.
- FFprobe-based stream comparator for the fast concat path.

## [0.2.0] - 2026-09-02

### Added

- GIF workspace with two-pass palette generation, configurable width, frame rate, and loop count.
- Audio filters: volume, EBU R128 normalization, noise reduction, tempo, pitch shift, and an 8-band equalizer.
- Shared export helper used across workspaces.

## [0.1.0] - 2026-09-02

### Added

- Initial Android app: FFmpeg Kit integration, Room schema, Compose design system, bottom navigation, Convert workspace, Trim, Batch queue, and conversion history.
- SAF file picking and MediaStore export to `Movies/FormatFactory`, `Music/FormatFactory`, and `Pictures/FormatFactory`.

### Fixed

- All `com.arthenica` FFmpeg Kit artifacts were removed from Maven Central; the project moved to `dev.ffmpegkit-maintained:ffmpeg-kit-full`.
- Termux/AndroidIDE build blocker where Room's KSP verifier could not load a glibc SQLite native on a bionic JVM.
