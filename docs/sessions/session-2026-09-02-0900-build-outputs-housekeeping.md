# Session: 2026-09-02 09:00 — Build Outputs → project docs/ housekeeping
**Duration**: 09:00 – 09:10
**Project**: Format Factory (workflow change, applies globally)

## Objective
Update the build-output workflow to make each project's `docs/` directory the single home for build outputs, session logs, docs, and everything else — instead of exporting shipped artifacts to a shared-storage path outside the project. Applied to this repo and to the global agent config so every project uses the workflow going forward. Also reconciled the stale `Docs/` vs `docs/` case-collision.

## Implementation Steps
1. **Global workflow (`~/.config/opencode/AGENTS.md`)**:
   - Rewrote "Build Output Management" → "Project docs/ Is the Single Home": export artifacts to `docs/build/` (create if missing); never `./build/`, `./dist/`, `./out/`, or shared-storage paths. Name `[project]-[version]-[date].ext`, write `BUILD_MANIFEST.txt`, gitignore `docs/build/` but keep `BUILD.md`/sessions/manifests tracked.
   - Updated the canonical `docs/` tree, the session "Build Outputs Generated" path (`./docs/build/`), the BUILD.md "Build Outputs" location (`./docs/build/`), the Documentation Directory Structure, and Critical Rule 1.
2. **Project (`AGENTS.md` + repo)**:
   - Fixed `Docs/` → `docs/` source-of-truth references (case-collision).
   - Output convention → export to `docs/build/`, not `~/storage/shared/Docs/Build/<category>/`.
   - Added `docs/build/` to `.gitignore` (artifacts never versioned).
3. **Case-collision reconciliation**: the tracked-but-now-empty `Docs/` dir was removed and its three spec files (identical content) tracked at `docs/` — recorded as renames in git.
4. **Moved build outputs**: created `docs/build/`, moved the exported APKs (`v0.1-20260902`, `v0.2-20260902`, `v0.2-2026-09-02`) + `BUILD_MANIFEST.txt` from `~/storage/shared/Docs/Build/apk/` into it, and removed the now-empty legacy shared-storage dirs. (Other projects' historical artifacts left untouched in the shared dir.)
5. **Docs**: updated `docs/BUILD.md` output references/locations; updated current-session log path.

## Key Decisions Made
- Build outputs live in `docs/build/` (gitignored); `docs/BUILD.md`, session logs, and manifests stay tracked.
- Single source of truth for output location lives in the global AGENTS.md; project AGENTS.md points to it.
- Legacy shared-storage artifacts from *other* projects were left in place — migrating them belongs to their own repos.

## Build Outputs Generated
Path: `docs/build/`
Files created:
- `FormatFactory-v0.2-2026-09-02.apk` (moved inbound; 80727215 bytes)
- `BUILD_MANIFEST.txt` (moved inbound)

## Issues & Blockers
- None. Note: `~/storage/shared/Docs/Build/` still holds historical artifacts from other projects, intentionally left alone.

## Next Session Priorities
- [ ] Confirm future builds export to `docs/build/` per the updated global + project AGENTS.md.
