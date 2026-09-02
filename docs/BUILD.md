# Format Factory — Build Pamphlet

## Overview
- Purpose: Android media conversion/processing app (video, audio, GIF) powered by FFmpegKit.
- Current Version: 0.1-dev
- Status: In Active Development

## Development Timeline
### 2026-09-02 — Tasks 0-2 (scaffold → buildable skeleton)
Session: `docs/sessions/session-2026-09-02-0230-tasks-1-2.md`
Brief: git init; wired FFmpegKit (maintained fork), Room 2.8.4, Navigation 2.9.8, KSP; fixed the Termux bionic-vs-glibc sqlite-native build blocker; landed Room entities + DAOs with a green TDD test (`AppDatabaseTest`, 3/3).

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
Location: `~/storage/shared/Docs/Build/` (not yet exported; debug APK at `app/build/outputs/apk/debug/`).

## Future Roadmap
- [ ] Task 3: FFmpegRepository (command builder, executeAsync, cancelSession)
- [ ] Task 4: design system (dark KDE-Material, uppercase text-only)
- [ ] Task 5: permissions + FORMAT FACTORY label
- [ ] Task 6: bottom-nav shell (Convert/Trim/Merge/Batch/More)
- [ ] Task 7: Convert screen + SAF picker
- [ ] Task 8: Trim fast/precise re-encode
- [ ] Task 9: progress/log UI + export manifest