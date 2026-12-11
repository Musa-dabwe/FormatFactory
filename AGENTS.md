# AGENTS.md

## What this is

**Format Factory** — an Android media conversion/processing app (video, audio, image, GIF) backed by FFmpeg Kit. Currently the repo is a fresh Jetpack Compose scaffold; the real product is specified in `docs/`.

## Source of truth

- `docs/format-factory-spec.md` — feature domains (each with exact FFmpeg flag), architecture, permissions, tech stack, milestones.
- `docs/design system spec.md` — **mandatory UI spec**: dark KDE-Material terminal aesthetic, zero corner radii, uppercase text-only controls (no icons), exact hex palette.
- `docs/format-factory-wireframe.html` — interactive wireframes of every screen.

**Treat the Docs as requirements.** The scaffolded code (`MainActivity` "Hello Android", default purple `ui/theme/*`) does NOT match the spec yet. Do not preserve scaffold conventions; implement toward the Docs.

## Design system (from `docs/design system spec.md`)

Colors: Background `#1B1B1B`, Surface/Card `#232323`, Elevated input `#2C2C2C`, Border `#3A3A3A`, Primary text `#FFFFFF`, Secondary text `#9E9E9E`, Error `#CF6679`. Typography: 11sp uppercase wide-tracked section headers, 18sp uppercase-bold screen titles. **No icons** — uppercase plain text for controls. Replace the scaffold's dynamic-color Material3 default with these.

## Architecture target (from spec)

MVVM + Repository. `FFmpegRepository` with `buildCommand()` / `executeAsync()` / `cancelSession()`. Room DB for presets/history/batch queue. MediaStore or SAF for file access. Note: spec mentions Fragments + Navigation Component + LiveData, but the project uses Jetpack Compose + Material3 — reconcile toward Compose unless told otherwise.

## Toolchain (verify against `gradle/libs.versions.toml`)

- Gradle 9.0.0 wrapper, AGP 8.13.0, Kotlin 2.1.0, Compose BOM `2025.10.01`, Java 17.
- `compileSdk = 36`, `minSdk = 26`, `targetSdk = 34`.
- Package `com.musadabwe.formatfactory`, namespace = applicationId.

Add dependencies to `gradle/libs.versions.toml`, not inline versions in `app/build.gradle.kts`.

## FFmpeg Kit — use the maintained fork

Spec wants `com.arthenica:ffmpeg-kit-full:6.0-2`, but **all `com.arthenica` artifacts were removed from Maven Central** (404). Use `dev.ffmpegkit-maintained:ffmpeg-kit-full:6.0.3` (FFmpeg 6.0 line, FFmpeg 6-compatible flags) — same package `com.arthenica.ffmpegkit`, same API, served by plain Maven Central. No extra Maven repo needed. Verified Maven Central versions: `6.0.3`, `7.1.6`, `8.1.7`. Do NOT add `https://github.com/arthenica/ffmpeg-kit-package` as a repo — it does not serve Android artifacts.

## Room + Termux: sqlite native gotcha (build-breaking)

Room's KSP `DatabaseVerifier` needs `org.xerial:sqlite-jdbc` at build time (KSP tasks `:app:kspDebugKotlin`, `:app:kspDebugUnitTestKotlin`). On Termux the JVM is **bionic-hosted**, so the stock glibc `Linux/aarch64` native fails to `dlopen` (`libm.so.6 not found`), and sqlite-jdbc cannot auto-detect this. Workaround already configured in `gradle.properties`:
- `sqliteJdbc = "3.45.1.0"` in `libs.versions.toml` (bundles the `Linux-Android/aarch64` native; declared as a `ksp(...)` dep so it overrides Room's transitive 3.41.x).
- BOTH `org.gradle.jvmargs` AND `kotlin.daemon.jvmargs` pass `-Dorg.sqlite.lib.path=/data/data/com.termux/files/home/.config/format-factory/sqlite -Dorg.sqlite.lib.name=libsqlitejdbc.so`, and `kotlin.compiler.execution.strategy=in-process` forces KSP into a single fresh daemon. (Separate kotlin daemons have failed to `System.load` this native even with the property present.)
- The `.so` is extracted from the sqlite-jdbc jar: `unzip -o -j -q <sqlite-jdbc-3.45.1.0.jar> "org/sqlite/native/Linux-Android/aarch64/libsqlitejdbc.so" -d ~/.config/format-factory/sqlite`. Keep the file EXACTLY as `libsqlitejdbc.so` (the loader does `new File(path, name)` directly — no `mapLibraryName` re-prefixing).
- If the build fails with `NativeLibraryNotFoundException`, the `.so` is missing OR a stale daemon (spawned before the jvmargs change) is serving. Kill EVERYTHING: `pkill -9 -f GradleDaemon; pkill -9 -f KotlinCompileDaemon`, and if task state is flaky run `rm -rf .kotlin app/build build .gradle`. `./gradlew --stop` alone does not kill Kotlin daemons, and Gradle may reuse an old daemon despite jvmargs edits. `-Dos.name` overrides do NOT work (JDK overrides them).

## Permissions (from spec, not yet in manifest)

`READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`, `READ_MEDIA_IMAGES` (API 26+ uses `READ_MEDIA_*`), `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` (present), `POST_NOTIFICATIONS`. Add the media/notification ones when wiring file access and background jobs.

## Agent model workflow

- **Main session agent — DeepSeek V4.1 Flash Free.** Owns the session: planning, orchestrating subagents, running the test suite and builds, installing/exporting APKs, and maintaining docs (`docs/`, `AGENTS.md`, build manifests). Every completion claim must be backed by the actual command output.
- **Subagent model — Kimi K3 (`opencode-go/kimi-k3`).** Used through the `subagent` tool with `model: "opencode-go/kimi-k3"` for code review, debugging, and implementation. Each subagent starts with fresh context, so pass it self-contained scope and constraints. Reviews are read-only. Implementation subagents may run Gradle test/build commands to observe red/green and verify their own work; the main agent still runs the final suite and build and owns artifact export and docs. On this host, Gradle needs `ANDROID_HOME=/opt/android-sdk ANDROID_SDK_ROOT=/opt/android-sdk` and `-Pandroid.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2`.
- Typical loop: main investigates and plans → Kimi implements or reviews (running its own tests) → main runs `./gradlew test assembleDebug`, verifies the evidence, installs, and updates docs/manifests.

## Build environment

Developed in Termux / AndroidIDE on Android. Use `pkexec` (not `sudo`) for any elevated command. Build with the wrapper: `./gradlew assembleDebug`. Usual commands: `./gradlew build`, `./gradlew installDebug`.

## Output convention

Export build artifacts to `docs/build/` (create it if missing), not outside the project, and write a `BUILD_MANIFEST.txt` per build. Keep `docs/build/` gitignored; `docs/BUILD.md`, session logs, and manifests stay tracked. See global `~/.config/opencode/AGENTS.md` — "Build Output Management" for the canonical layout.
