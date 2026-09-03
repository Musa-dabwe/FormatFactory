# Format Factory

An Android media conversion and processing app that brings desktop-grade FFmpeg power to your phone. Convert, trim, merge, watermark, and subtitle video, audio, image, and GIF files — all from a dark, minimal terminal-inspired interface.

## Features

### Video & Audio Conversion
- Convert between formats: MP4, MKV, WEBM, AVI, FLV, MOV, TS, MP3, AAC, FLAC, OGG, WAV, OPUS
- Adjust resolution, bitrate, and codec settings
- Real-time progress tracking with FFmpeg output

### Trim & Cut
- Precise trimming with millisecond-accurate timecode input
- FAST mode for quick cuts, PRECISE frame-level mode
- Preview start/end positions before exporting

### Merge & Concat
- Combine multiple video/audio clips into one file
- Concat mode for same-format files, re-encode mode for mixed formats
- Drag-to-reorder queue with add/remove controls

### Batch Processing
- Queue multiple conversion jobs
- Track progress across all queued items
- View conversion history with status indicators

### GIF Creation
- Convert video clips to animated GIFs
- Configurable width (128–720px), FPS (5–30), and loop mode
- Preview-ready with optimized output

### Watermark & Subtitles
- **Image watermark** — overlay a PNG/JPG logo with position, opacity, and scale controls
- **Text watermark** — custom text with font size, color, and shadow options
- **Timestamp overlay** — burn elapsed/remaining time with configurable format and font size
- **Subtitle burn-in** — hardcode SRT/ASS/VTT subtitles into video
- **Subtitle extraction** — pull embedded or external subtitles into standalone files
- **Audio extraction** — separate subtitle tracks from video

### Metadata Editor
- Edit ID3 tags, title, artist, album, and cover art
- Strip all metadata for privacy-clean output
- Batch tag editing across multiple files

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Kotlin 2.1.0 |
| UI | Jetpack Compose + Material3 |
| Architecture | MVVM + Repository |
| Navigation | Navigation Compose 2.9.8 |
| Database | Room 2.8.4 (presets, history, batch queue) |
| Media Engine | FFmpeg Kit 6.0.3 (maintained fork) |
| Build | Gradle 9.0.0, AGP 8.13.0 |
| Min SDK | 26 (Android 8.0) |
| Target SDK | 34 (Android 14) |
| Compile SDK | 36 |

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

## Building

```bash
# Set Android SDK path
export ANDROID_HOME=$HOME/Android/Sdk

# Debug build
./gradlew assembleDebug

# Install on connected device
./gradlew installDebug

# Run tests
./gradlew test
```

## Project Structure

```
app/src/main/java/com/musadabwe/formatfactory/
├── data/
│   ├── db/            # Room database, DAO, entities
│   ├── export/        # MediaStore export helpers
│   ├── ffmpeg/        # FFmpeg command builder, repository, timecode
│   ├── media/         # Duration probe, stream probe, MediaStore export
│   └── model/         # Data models (ConvertMode, ExportCategory, etc.)
├── ui/
│   ├── components/    # Reusable design-system components (FfButton, FfCard, etc.)
│   ├── navigation/    # Bottom nav + screen routing
│   ├── screens/       # Convert, Trim, Merge, Batch, More, GIF, Watermark/Subtitle, Metadata
│   ├── theme/         # Dark terminal aesthetic (colors, typography)
│   └── viewmodel/     # ViewModels for each screen
└── FormatFactoryApp.kt
```

## Documentation

- [Full Specification](docs/format-factory-spec.md) — feature domains, FFmpeg flags, architecture
- [Design System](docs/design%20system%20spec.md) — UI palette, typography, component rules
- [Wireframes](docs/format-factory-wireframe.html) — interactive HTML wireframes of every screen
- [Build Log](docs/BUILD.md) — version history, session notes, known issues

## License

This project is licensed under the Apache License 2.0 — see the [LICENSE](LICENSE) file for details.

Copyright 2026 Musa Dabwe
