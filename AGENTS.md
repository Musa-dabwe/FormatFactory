# AGENTS.md

## What this is

**Format Factory** — an Android media conversion/processing app (video, audio, image, GIF) backed by FFmpeg Kit. Currently the repo is a fresh Jetpack Compose scaffold; the real product is specified in `Docs/`.

## Source of truth

- `Docs/format-factory-spec.md` — feature domains (each with exact FFmpeg flag), architecture, permissions, tech stack, milestones.
- `Docs/design system spec.md` — **mandatory UI spec**: dark KDE-Material terminal aesthetic, zero corner radii, uppercase text-only controls (no icons), exact hex palette.
- `Docs/format-factory-wireframe.html` — interactive wireframes of every screen.

**Treat the Docs as requirements.** The scaffolded code (`MainActivity` "Hello Android", default purple `ui/theme/*`) does NOT match the spec yet. Do not preserve scaffold conventions; implement toward the Docs.

## Design system (from `Docs/design system spec.md`)

Colors: Background `#1B1B1B`, Surface/Card `#232323`, Elevated input `#2C2C2C`, Border `#3A3A3A`, Primary text `#FFFFFF`, Secondary text `#9E9E9E`, Error `#CF6679`. Typography: 11sp uppercase wide-tracked section headers, 18sp uppercase-bold screen titles. **No icons** — uppercase plain text for controls. Replace the scaffold's dynamic-color Material3 default with these.

## Architecture target (from spec)

MVVM + Repository. `FFmpegRepository` with `buildCommand()` / `executeAsync()` / `cancelSession()`. Room DB for presets/history/batch queue. MediaStore or SAF for file access. Note: spec mentions Fragments + Navigation Component + LiveData, but the project uses Jetpack Compose + Material3 — reconcile toward Compose unless told otherwise.

## Toolchain (verify against `gradle/libs.versions.toml`)

- Gradle 9.0.0 wrapper, AGP 8.13.0, Kotlin 2.1.0, Compose BOM `2025.10.01`, Java 17.
- `compileSdk = 36`, `minSdk = 26`, `targetSdk = 34`.
- Package `com.musadabwe.formatfactory`, namespace = applicationId.

Add dependencies to `gradle/libs.versions.toml`, not inline versions in `app/build.gradle.kts`.

## FFmpeg Kit — NOT yet added

Spec requires `com.arthenica:ffmpeg-kit-full:6.0-2`. It is **not** in `libs.versions.toml` or `app/build.gradle.kts`. Only the FFmpegKit Maven repo (`https://github.com/arthenica/ffmpeg-kit-package`) serves it, so it must be added to `settings.gradle.kts` repositories before any FFmpeg work. This is a build-breaking gotcha.

## Permissions (from spec, not yet in manifest)

`READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`, `READ_MEDIA_IMAGES` (API 26+ uses `READ_MEDIA_*`), `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` (present), `POST_NOTIFICATIONS`. Add the media/notification ones when wiring file access and background jobs.

## Build environment

Developed in Termux / AndroidIDE on Android. Use `pkexec` (not `sudo`) for any elevated command. Build with the wrapper: `./gradlew assembleDebug`. Usual commands: `./gradlew build`, `./gradlew installDebug`.

## Output convention

Export build artifacts under `~/storage/shared/Docs/Build/<category>/` (see global `~/.config/opencode/AGENTS.md` for category rules) and create a `BUILD_MANIFEST.txt` per build.
