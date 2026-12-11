# Format Factory

**Format Factory** is an on-device media conversion and processing app for Android. It puts a desktop-grade FFmpeg pipeline behind a dark, terminal-inspired interface: convert, trim, merge, watermark, subtitle, and batch-process video, audio, and GIFs — with image overlays and cover art — without uploading anything.

- **Offline by design** — every job runs locally on the device.
- **FFmpeg on Android** — powered by FFmpeg 6.x through FFmpeg Kit (the maintained `dev.ffmpegkit-maintained` fork).
- **Modern Android** — Kotlin, Jetpack Compose, Material 3, Room, Navigation Compose.
- **Android 8.0 (API 26) and newer.**

## What it does

| Workspace | Capabilities |
|---|---|
| **Convert** | MP4, MKV, AVI, MOV, WEBM video; MP3, AAC, M4A, OGG, FLAC, WAV audio. Codec, resolution, quality, frame rate, and container-aware codec selection. |
| **Audio filters** | Volume, EBU R128 normalization (`loudnorm`), noise reduction (`anlmdn`), tempo (`atempo`), pitch shift (`asetrate`), and an 8-band equalizer. |
| **Trim** | Millisecond-accurate start/end/duration with a FAST stream-copy mode and a PRECISE frame-accurate mode. |
| **Merge** | Concatenate same-format files with the concat demuxer, re-encode mixed formats with the concat filter, and add or mix a separate audio track. |
| **GIF** | Video-to-GIF with two-pass palette generation, configurable width, frame rate, and loop count. |
| **Effects** | Image, text, and timestamp watermarks; subtitle soft-embed, burn-in, extraction, and removal. |
| **Metadata** | Edit title, artist, album, year, comment, and cover art; strip all metadata for a clean export. |
| **Batch** | Queue multiple jobs, follow live FFmpeg output, cancel, review history, clear history, and open finished outputs in the default media player. |

## How it works

Format Factory is an MVVM app wrapped around one FFmpeg execution pipeline.

### The pipeline

1. **Pick a source.** The SAF picker returns a content URI. Because FFmpeg Kit works on file paths, the app stages the input into its cache as `in_<timestamp>.src`. Media duration comes from `MediaMetadataRetriever`; stream details come from FFprobe (`StreamProbe`).
2. **Configure the job.** The Convert workspace builds a `Request` from the selected tab (`VIDEO`, `AUDIO`, `EFFECTS`, `GIF`), output format, codec/resolution presets derived from the source, and any audio filters. Trim, Merge, GIF, Watermark/Subtitle, and Metadata have their own builders.
3. **Build the command.** `FFmpegCommandBuilder` turns the request into a full FFmpeg argument list. Filter order is explicit and tested — for example, `loudnorm` resamples to 192 kHz, so it must run **after** `asetrate` and be followed by a single `aresample` back to the selected rate:
   ```bash
   # Audio extraction: +7 semitones, normalized, 48 kHz output
   ffmpeg -y -i input.mp4 -c:a pcm_s16le -vn \
     -af "volume=0dB,atempo=1.0,asetrate=48000*2^(7/12),loudnorm,aresample=48000" \
     output.wav
   ```
4. **Run it asynchronously.** `FFmpegRepository` calls `FFmpegKit.executeAsync`. The statistics callback feeds `ProgressEstimator` to produce progress, percentage, and ETA; the log callback feeds the live log `StateFlow`; cancel calls `FFmpegKit.cancel`. Each session also writes an `FFmpegResult` line to logcat with its return code, status, elapsed time, and output (the tail is kept on failure so the real error survives the version banner).
5. **Export and record.** An application-scoped `JobCompletionCoordinator` claims each result exactly once, copies the finished file into MediaStore (`Movies/FormatFactory`, `Music/FormatFactory`, or `Pictures/FormatFactory`), deletes the cache copy, and inserts a `HistoryEntry` into Room. The Batch screen observes that history; tapping a `DONE` row resolves the file through MediaStore and opens it with `ACTION_VIEW`.

### Architecture

```
Compose UI (screens + design system)
        │  state / events
        ▼
ViewModels (Convert, Trim, Merge, Batch, Gif, Watermark, Subtitle, Metadata)
        │
        ▼
FFmpegCommandBuilder ──► FFmpegRepository ──► FFmpeg Kit ──► FFmpeg 6.x
        │                       │
        │                       ├── progress / log / state flows
        │                       └── JobResult flow
        ▼                       ▼
Room (history, presets)   JobCompletionCoordinator ──► MediaStore
```

| Layer | Responsibility |
|---|---|
| **UI** | Jetpack Compose screens and the `Ff*` component set. |
| **ViewModel** | Holds UI state, validates settings, stages files, launches jobs. |
| **Command builder** | Pure Kotlin mapping from settings to FFmpeg arguments (unit-tested). |
| **Repository** | Singleton that runs sessions, exposes progress/log/state, and publishes results. |
| **Export + history** | MediaStore copy, cache cleanup, Room history rows. |

## Tech stack

| Layer | Technology |
|---|---|
| Language | Kotlin 2.1.0 |
| UI | Jetpack Compose + Material 3 |
| Architecture | MVVM + Repository |
| Navigation | Navigation Compose 2.9.8 |
| Database | Room 2.8.4 (history, presets) |
| Media engine | FFmpeg Kit 6.0.3 (`dev.ffmpegkit-maintained:ffmpeg-kit-full`) |
| Build | Gradle 9.0.0, AGP 8.13.0, Java 17 |
| Min / target / compile SDK | 26 / 34 / 36 |

## Design system

The UI follows a dark, KDE-Material terminal aesthetic: **zero corner radii**, **no icons**, and **uppercase, text-only controls** with wide letter spacing.

| Token | Value |
|---|---|
| Background | `#1B1B1B` |
| Surface / card | `#232323` |
| Elevated / input | `#2C2C2C` |
| Border | `#3A3A3A` |
| Primary text | `#FFFFFF` |
| Secondary text | `#9E9E9E` |
| Error | `#CF6679` |
| Log background | `#111111` |

Section headers are 11 sp uppercase with wide tracking; screen titles are 18 sp uppercase bold; logs are monospace.

## Screenshots

All screenshots captured from a real device (OPPO PCLM50, Android 12).

| Convert | Audio | Effects | GIF |
|---|---|---|---|
| ![Convert Video](docs/screenshots/01-convert-video.png) | ![Convert Audio](docs/screenshots/02-convert-audio.png) | ![Convert Effects](docs/screenshots/03-convert-effects.png) | ![Convert GIF](docs/screenshots/04-convert-gif.png) |

| Trim | Merge | Batch | More |
|---|---|---|---|
| ![Trim](docs/screenshots/05-trim.png) | ![Merge](docs/screenshots/06-merge.png) | ![Batch](docs/screenshots/07-batch.png) | ![More](docs/screenshots/08-more.png) |

| Watermark (Image) | Watermark (Text) | Watermark (Timestamp) | Subtitles |
|---|---|---|---|
| ![Watermark Image](docs/screenshots/10-effects-watermark-image.png) | ![Watermark Text](docs/screenshots/11-effects-watermark-text.png) | ![Watermark Timestamp](docs/screenshots/12-effects-watermark-timestamp.png) | ![Subtitles](docs/screenshots/13-effects-subtitles.png) |

## Build and run

Requirements: JDK 17, Android SDK with platform 36 and build-tools 36, and an Android device or emulator running API 26+.

```bash
# Point the build at your SDK
export ANDROID_HOME=$HOME/Android/Sdk

# Debug APK
./gradlew assembleDebug

# Install on a connected device
./gradlew installDebug

# Unit tests
./gradlew test
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

<details>
<summary>Building in Termux / AndroidIDE</summary>

The project is also developed on-device. Two host-specific details are required:

- Build with `ANDROID_HOME=/opt/android-sdk ANDROID_SDK_ROOT=/opt/android-sdk` and `-Pandroid.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2`.
- Room's KSP verifier needs an Android-compatible SQLite native on a bionic JVM. `AGENTS.md` documents the `sqlite-jdbc` staging and the `-Dorg.sqlite.lib.path` / `org.sqlite.lib.name` JVM arguments. If the build fails with `NativeLibraryNotFoundException`, kill stale Gradle and Kotlin daemons before retrying.

</details>

## Project structure

```
app/src/main/java/com/musadabwe/formatfactory/
├── data/
│   ├── db/            # Room database, DAOs, entities
│   ├── export/        # Job results, export names, MediaStore coordinator
│   ├── ffmpeg/        # Command builder, repository, filters, timecode, progress
│   ├── media/         # Duration/stream probing, MediaStore export, history opener
│   └── model/         # Shared models (presets, history)
├── ui/
│   ├── components/    # Reusable design-system components
│   ├── navigation/    # Bottom nav + routes
│   ├── screens/       # Convert, Trim, Merge, Batch, More, GIF, Effects, Metadata
│   ├── theme/         # Dark terminal palette and typography
│   └── viewmodel/     # One ViewModel per workspace
└── FormatFactoryApp.kt
```

Tests live in `app/src/test/java/com/musadabwe/formatfactory/` and cover the pure logic: command builders, filter chains, timecode parsing, progress estimation, and log formatting.

## Documentation

- [Full specification](docs/format-factory-spec.md) — feature domains, FFmpeg flags, architecture
- [Design system](docs/design%20system%20spec.md) — palette, typography, component rules
- [Wireframes](docs/format-factory-wireframe.html) — interactive HTML wireframes of every screen
- [Build log](docs/BUILD.md) — session notes, version history, known issues
- [Changelog](CHANGELOG.md) — notable changes by release

## License

The app itself is licensed under the **Apache License 2.0** — see [LICENSE](LICENSE).

### FFmpeg and FFmpeg Kit

Format Factory uses `dev.ffmpegkit-maintained:ffmpeg-kit-full:6.0.3`, the community-maintained continuation of the original `com.arthenica` artifacts (same package, same API).

- **FFmpeg core** is licensed under the **LGPL v2.1 or later**. FFmpeg Kit builds FFmpeg with `--enable-version3`, so the bundled FFmpeg libraries are effectively **LGPL v3.0**.
- **FFmpeg Kit** itself is **LGPL v3.0**.
- The **`ffmpeg-kit-full`** package is the **non-GPL** variant, so it is **LGPL-3.0**. It deliberately excludes the GPL-only components (`x264`, `x265`, `xvid`, `vid.stab`), which ship only in the `-gpl` packages.
- Bundled third-party libraries (for example `lame`, `opus`, `libvorbis`, `libvpx`, `libass`, `freetype`, `fontconfig`) retain their own licenses. FFmpeg Kit includes their notices inside the AAR as `THIRD-PARTY-NOTICES.txt`.

The complete notice and the full LGPL-3.0 text are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Upstream references:

- FFmpeg legal and licensing: <https://ffmpeg.org/legal.html>
- FFmpeg source: <https://github.com/FFmpeg/FFmpeg>
- Maintained FFmpeg Kit fork: <https://github.com/ffmpegkit-maintained/ffmpeg>

If you redistribute Format Factory, keep the LGPL notice and make the corresponding FFmpeg Kit source available; the maintained fork publishes corresponding source for each release.

---

Copyright 2026 Musa Dabwe
