# Research: Termux sqlite native loading (Room DatabaseVerifier)

## Search Terms Used
- NativeLibraryNotFoundException, org.sqlite, os.name=Linux, os.arch=aarch64
- sqlite-jdbc Linux-Android aarch64, bionic dlopen libm.so.6
- com.arthenica ffmpeg-kit maven central removed

## Existing Code Found
- Room 2.8.4's KSP `DatabaseVerifier` instantiates `org.sqlite` (via `:app:kspDebugKotlin` and `:app:kspDebugUnitTestKotlin`).
- Room declares transitive `org.xerial:sqlite-jdbc:3.41.2.2` (no Linux/aarch64 native → `os.name=Linux, os.arch=aarch64` not found).

## Findings
1. **JVM is bionic-hosted**: `java -XshowSettings:properties` → `java.library.path` lists Android bionic paths (`/apex/com.android.runtime/lib64/bionic/...`); `dlopen` of glibc `.so` fails with `library "libm.so.6" not found`.
2. **sqlite-jdbc version matrix**:
   - `3.41.2.2` (Room transitive): ships only `Linux/x86_64`, `Linux/arm`, etc. — no aarch64 at all.
   - `3.43.2.2`: has `Linux/aarch64` but it is **glibc** → `libm.so.6 not found` on bionic (the Common/NativeLibraryLoader catches `UnsatisfiedLinkError` and falls through to `NativeLibraryNotFoundException`).
   - `3.45.1.0`: bundles `Linux-Android/aarch64/libsqlitejdbc.so` — **works**.
   - `3.53.4.0`: natives split out of the base jar (needs `sqlite-jdbc-<v>-Linux-Android.jar`) — unusable here.
3. **Auto-detection defeated**: `uname -o` on Termux returns `GNU/Linux`, and the fork's `NativeLibraryLoader.getOSName()` lowercases `os.name` (already "linux"); `Linux-Android` detection keyed on `java.vendor==The Android Project` / `os.name==Linux-Android` does not trigger. `-Dos.name` overrides are silently re-forced by the JDK.
4. **Working recipe**:
   - Pin `sqliteJdbc = "3.45.1.0"` and add `ksp(libs.sqlite.jdbc)` to override Room's transitive 3.41.x on the KSP classpath.
   - Extract the native: `unzip -o -j -q <jar> "org/sqlite/native/Linux-Android/aarch64/libsqlitejdbc.so" -d ~/.config/format-factory/sqlite` (keep name EXACTLY `libsqlitejdbc.so`; loader does `new File(path, name)`, no `mapLibraryName`).
   - Set `-Dorg.sqlite.lib.path=<dir> -Dorg.sqlite.lib.name=libsqlitejdbc.so` on **both** `org.gradle.jvmargs` and `kotlin.daemon.jvmargs`, plus `kotlin.compiler.execution.strategy=in-process`.
   - **Stale daemons are the trap**: Gradle reuses daemons ignoring `gradle.properties` edits, and `./gradlew --stop` leaves Kotlin daemons alive. Always `pkill -9 -f GradleDaemon; pkill -9 -f KotlinCompileDaemon` after changing jvmargs; `rm -rf .kotlin app/build build .gradle` if task state goes flaky.

## Similar Patterns
- ffmpeg-kit same story: `com.arthenica` group removed from Maven Central; restored via `dev.ffmpegkit-maintained:ffmpeg-kit-full:6.0.3` (plain Maven Central, no custom repo).

## Implementation Plan
1. Dependencies + native extraction as above (DONE, committed).
2. Verified: `assembleDebug` and `kspDebugUnitTestKotlin` both load the native successfully.