# Device Smoke Test Specification — Format Factory v0.3.2

**Date:** 2026-09-03
**Status:** ACTIVE
**Device:** OPPO PCLM50 (Android 12, 1080×2400, wireless ADB)
**APK:** FormatFactory-v0.3.2-debug.apk (81,734,741 bytes)

---

## Test Environment

| Parameter | Value |
|---|---|
| Device | OPPO PCLM50 |
| Android | 12 (API 31) |
| Resolution | 1080×2400 physical |
| App area | 1080×2304 (96px status bar/cutout) |
| ADB | Wireless at `192.168.34.52:5555` |
| Package | `com.musadabwe.formatfactory` |
| Activity | `.MainActivity` |

## Coordinate Reference

### Tab Bar (ConvertScreen)
Parent clickable bounds (physical px):
| Tab | Bounds | Center |
|---|---|---|
| VIDEO | [41,569][290,692] | (165, 630) |
| AUDIO | [290,569][539,692] | (415, 630) |
| EFFECTS | [539,569][789,692] | (664, 630) |
| GIF | [789,569][1039,692] | (914, 630) |

### Bottom Navigation
| Item | Estimated Center (physical) |
|---|---|
| CONVERT | (108, 2293) |
| TRIM | (324, 2293) |
| MERGE | (540, 2293) |
| BATCH | (756, 2293) |
| MORE | (972, 2293) |

### Test Pattern
For each element: tap → dump UI → verify expected text/state → tap next.

---

## Screen 1: ConvertScreen (route: `convert`)

### S1-01: Screen Title
- **Action:** Launch app, observe top of screen
- **Expected:** "FORMAT FACTORY" in 18sp uppercase bold white text
- **PASS criteria:** Text visible, correct styling

### S1-02: File Drop Zone
- **Action:** Observe the drop zone area
- **Expected:** Dark card with text "TAP TO SELECT FILE OR DROP MEDIA HERE" in secondary gray text
- **Action:** Tap the drop zone
- **Expected:** System file picker opens with video/audio/image MIME types
- **Action:** Select a video file
- **Expected:** Drop zone text changes to the selected filename in uppercase white text

### S1-03: VIDEO Tab (default)
- **Action:** Observe tab bar on launch
- **Expected:** VIDEO tab is selected (white text, bold, 2dp underline), AUDIO/EFFECTS/GIF are inactive (gray text)
- **Expected:** Output Format section visible with format chips: MP4, MKV, AVI, MOV, WEBM
- **Expected:** Video Settings section visible with Codec, Resolution dropdowns, CRF/Bitrate sliders, Two-Pass/HW Accel toggles

### S1-04: AUDIO Tab
- **Action:** Tap AUDIO tab
- **Expected:** Tab switches — AUDIO becomes active (white, bold, underline), VIDEO becomes inactive
- **Expected:** Output Format chips change to: MP3, AAC, M4A, OGG, FLAC, WAV
- **Expected:** Video Settings section disappears
- **Expected:** Audio Filters section appears with Volume, Normalize, Noise Reduction, Tempo, Pitch Shift controls and 8-band Equalizer
- **Expected:** EFFECTS tab is visually disabled (dimmed/bordered, not tappable)

### S1-05: EFFECTS Tab (VIDEO mode only)
- **Action:** Switch to VIDEO tab, then tap EFFECTS
- **Expected:** Tab switches to EFFECTS, entire content area replaced by WatermarkSubtitleScreen
- **Expected:** "WATERMARK & SUBTITLES" screen title visible
- **Expected:** SOURCE VIDEO drop zone visible
- **Expected:** WATERMARK section with IMAGE/TEXT/TIMESTAMP tabs visible
- **Expected:** SUBTITLES section with SOFT/HARD/EXTRACT/REMOVE tabs visible
- **Expected:** "APPLY & EXPORT" button at bottom
- **Action:** Switch to AUDIO tab, try to tap EFFECTS
- **Expected:** EFFECTS tab does not respond (disabled in AUDIO mode)

### S1-06: GIF Tab
- **Action:** Tap GIF tab
- **Expected:** Navigates away from ConvertScreen to GIF sub-route
- **Expected:** "GIF (CREATE)" screen title visible
- **Expected:** Bottom nav bar still visible

### S1-07: Output Format Chips (VIDEO mode)
- **Action:** Tap each chip (MP4, MKV, AVI, MOV, WEBM)
- **Expected:** Tapped chip becomes selected (white border), previous selection deselects
- **Expected:** Default is MP4

### S1-08: Output Format Chips (AUDIO mode)
- **Action:** Switch to AUDIO tab, tap each chip (MP3, AAC, M4A, OGG, FLAC, WAV)
- **Expected:** Same selection behavior as video chips
- **Expected:** Default is MP3

### S1-09: Codec Dropdown
- **Action:** Tap Codec row
- **Expected:** Dropdown opens showing H264, H265, VP9
- **Action:** Tap H265
- **Expected:** Dropdown closes, row shows "H265"
- **Default:** H264

### S1-10: Resolution Dropdown
- **Action:** Tap Resolution row
- **Expected:** Dropdown opens showing SOURCE, 1080P, 720P, 480P, 360P
- **Action:** Tap 720P
- **Expected:** Dropdown closes, row shows "720P"
- **Default:** SOURCE

### S1-11: CRF Quality Slider
- **Action:** Drag the CRF slider thumb left/right
- **Expected:** Slider fills from left to thumb position (white fill, dark track)
- **Expected:** Numeric value updates (0–51 range)
- **Expected:** Default is 23
- **Action:** Drag to minimum
- **Expected:** Value shows 0
- **Action:** Drag to maximum
- **Expected:** Value shows 51

### S1-12: Bitrate Slider
- **Action:** Drag the Bitrate slider thumb
- **Expected:** Numeric value updates in kbps (0–20000)
- **Expected:** Default is 2000
- **Action:** Drag to minimum
- **Expected:** Value shows 0
- **Action:** Drag to maximum
- **Expected:** Value shows 20000

### S1-13: Two-Pass Encoding Toggle
- **Action:** Tap the Two-Pass toggle
- **Expected:** Toggle switches from OFF (dark pill with border) to ON (white pill, filled indicator)
- **Action:** Tap again
- **Expected:** Switches back to OFF
- **Default:** OFF

### S1-14: Hardware Acceleration Toggle
- **Action:** Tap the HW Accel toggle
- **Expected:** Same toggle behavior as Two-Pass
- **Default:** OFF

### S1-15: Audio Filters — Volume Slider
- **Action:** Switch to AUDIO tab, drag Volume slider
- **Expected:** Value updates from -20 to +20 dB
- **Expected:** Default is 0 dB
- **Expected:** Signed display (e.g., "+6 dB", "-3 dB", "0 dB")

### S1-16: Audio Filters — Normalize Toggle
- **Action:** Tap Normalize toggle
- **Expected:** Switches ON/OFF
- **Default:** OFF

### S1-17: Audio Filters — Noise Reduction Toggle
- **Action:** Tap Noise Reduction toggle
- **Expected:** Switches ON/OFF
- **Default:** OFF

### S1-18: Audio Filters — Tempo Slider
- **Action:** Drag Tempo slider
- **Expected:** Value updates from 0.50x to 2.00x
- **Expected:** Default is 1.00x
- **Expected:** Display shows multiplier format (e.g., "1.25x")

### S1-19: Audio Filters — Pitch Shift Slider
- **Action:** Drag Pitch Shift slider
- **Expected:** Value updates from -12 to +12 semitones
- **Expected:** Default is 0
- **Expected:** Signed display (e.g., "+3", "-5", "0")

### S1-20: Audio Filters — 8-Band Equalizer
- **Action:** Observe EQ section
- **Expected:** 8 rows labeled: 60 Hz, 250 Hz, 1K Hz, 4K Hz, 8K Hz, 12K Hz, 16K Hz, 20K Hz
- **Action:** Drag each EQ band slider
- **Expected:** Each band value updates independently
- **Expected:** All default to 0 dB

### S1-21: Convert / Cancel Buttons
- **Action:** Observe bottom of screen (without file selected)
- **Expected:** "CONVERT" primary button (white bg, black text) and "CANCEL" secondary button visible
- **Action:** Tap CONVERT without selecting a file
- **Expected:** Button may show error message or no-op (depends on ViewModel validation)
- **Action:** Select a file, tap CONVERT
- **Expected:** Job starts — button may change to show progress or "CANCEL" becomes active
- **Action:** Tap CANCEL during active job
- **Expected:** Job cancels, progress resets

### S1-22: PRESETS / SETTINGS Labels
- **Action:** Observe top-right area
- **Expected:** "PRESETS" and "SETTINGS" text labels visible in secondary gray
- **Action:** Tap either label
- **Expected:** No navigation occurs (placeholder — not yet implemented)

---

## Screen 2: TrimScreen (route: `trim`)

### S2-01: Screen Title
- **Action:** Tap TRIM in bottom nav
- **Expected:** "TRIM & CUT" screen title visible in 18sp uppercase bold white

### S2-02: File Preview Zone
- **Action:** Observe the file selection area
- **Expected:** Dark card with "TAP TO SELECT A FILE" in secondary gray
- **Action:** Tap the zone
- **Expected:** System file picker opens (video/* and audio/* MIME types)
- **Action:** Select a video file
- **Expected:** Zone text changes to filename, and duration info populates below

### S2-03: Preview Stream Display
- **Action:** After selecting a file, observe the preview area
- **Expected:** "PREVIEW STREAM [00:00:00]" or similar — shows total duration
- **Expected:** Timecode format is HH:MM:SS

### S2-04: Trim Range — Start Timecode
- **Action:** Tap the Start timecode field
- **Expected:** Keyboard opens (or field becomes editable)
- **Action:** Enter a timecode (e.g., "00:01:30")
- **Expected:** Field updates to show entered value
- **Expected:** Duration field auto-updates (end - start)

### S2-05: Trim Range — End Timecode
- **Action:** Tap the End timecode field
- **Expected:** Field becomes editable
- **Action:** Enter a timecode
- **Expected:** Field updates, Duration auto-recalculates

### S2-06: Trim Range — Duration Display
- **Action:** Observe Duration field after setting start/end
- **Expected:** Shows computed duration (end - start)
- **Expected:** Field is read-only (not editable)

### S2-07: FAST / PRECISE Tabs
- **Action:** Observe mode tabs
- **Expected:** Two tabs: "FAST (STREAM COPY)" and "PRECISE (RE-ENCODE)"
- **Expected:** FAST is selected by default
- **Action:** Tap PRECISE
- **Expected:** Tab switches — PRECISE becomes active (white, bold, underline)
- **Action:** Tap FAST
- **Expected:** Switches back

### S2-08: Preview Button
- **Action:** Tap PREVIEW button
- **Expected:** Currently a no-op stub (button visible but no action)

### S2-09: Trim File / Cancel Buttons
- **Action:** Observe bottom buttons
- **Expected:** "TRIM FILE" primary button and "CANCEL" secondary button
- **Action:** Tap TRIM FILE without selecting a file
- **Expected:** No-op or error message
- **Action:** Select file, set valid range, tap TRIM FILE
- **Expected:** Job starts — progress/log may appear
- **Action:** Tap CANCEL
- **Expected:** Job cancels

---

## Screen 3: MergeScreen (route: `merge`)

### S3-01: Screen Title
- **Action:** Tap MERGE in bottom nav
- **Expected:** "MERGE & COMBINE" screen title visible

### S3-02: CONCAT / ADD AUDIO Tabs
- **Action:** Observe mode tabs
- **Expected:** Two tabs: "CONCAT" and "ADD AUDIO"
- **Expected:** CONCAT is selected by default

### S3-03: CONCAT Mode — Add Files
- **Action:** Tap "+ ADD FILE" chip
- **Expected:** System file picker opens
- **Action:** Select a video file
- **Expected:** File appears in the list with name and duration
- **Action:** Add a second file
- **Expected:** Both files listed, clip count updates (e.g., "2 CLIPS · TOTAL 00:02:30.0")

### S3-04: CONCAT Mode — Reorder Files
- **Action:** With 2+ files in list, tap "MOVE DOWN" on the first item
- **Expected:** First item moves to second position, second moves to first
- **Action:** Tap "MOVE UP" on the last item
- **Expected:** Last item moves up one position
- **Expected:** "MOVE UP" is disabled/dimmed on the first item
- **Expected:** "MOVE DOWN" is disabled/dimmed on the last item

### S3-05: CONCAT Mode — Remove Files
- **Action:** Tap "REMOVE" on an item
- **Expected:** Item is removed from the list
- **Expected:** Clip count and total duration update
- **Expected:** If last item removed, shows empty state "0 CLIPS · TOTAL 00:00:00.0"

### S3-06: CONCAT Mode — Path Badge
- **Action:** Add files with same format (e.g., two MP4s)
- **Expected:** Badge shows "SAME FORMAT — FAST" or similar (concat demuxer fast path)
- **Action:** Add files with mixed formats (e.g., MP4 + MKV)
- **Expected:** Badge shows "MIXED — RE-ENCODE" (concat filter slow path)

### S3-07: ADD AUDIO Mode
- **Action:** Tap ADD AUDIO tab
- **Expected:** Tab switches, UI changes to show two slot cards: VIDEO and AUDIO

### S3-08: ADD AUDIO — Video Slot
- **Action:** Tap the VIDEO slot card
- **Expected:** File picker opens (video/*)
- **Action:** Select a video
- **Expected:** Card shows filename and duration
- **Action:** Tap CLEAR (if visible)
- **Expected:** Slot clears back to empty state

### S3-09: ADD AUDIO — Audio Slot
- **Action:** Tap the AUDIO slot card
- **Expected:** File picker opens (audio/*)
- **Action:** Select an audio file
- **Expected:** Card shows filename and duration

### S3-10: ADD AUDIO — REPLACE / MIX Tabs
- **Action:** Observe sub-tabs within ADD AUDIO mode
- **Expected:** "REPLACE" and "MIX" tabs
- **Expected:** REPLACE is selected by default
- **Action:** Tap MIX
- **Expected:** Tab switches — MIX becomes active

### S3-11: Merge / Cancel Buttons
- **Action:** Observe bottom buttons
- **Expected:** "MERGE" primary button and "CANCEL" secondary button
- **Action:** Tap MERGE without adding files
- **Expected:** No-op or error
- **Action:** Add files, tap MERGE
- **Expected:** Job starts
- **Action:** Tap CANCEL
- **Expected:** Job cancels

---

## Screen 4: BatchScreen (route: `batch`)

### S4-01: Screen Title
- **Action:** Tap BATCH in bottom nav
- **Expected:** "BATCH QUEUE" screen title visible

### S4-02: Empty State
- **Action:** Observe screen with no running jobs and no history
- **Expected:** "NO JOBS YET" text visible in secondary gray

### S4-03: Running Job Card (when active)
- **Action:** Start a conversion job, switch to BATCH screen
- **Expected:** Running job card visible at top
- **Expected:** Job label (uppercase) visible
- **Expected:** "RUNNING" status badge visible (elevated bg + border)
- **Expected:** Progress bar visible (white fill on dark track)
- **Expected:** Percentage text visible (e.g., "45%")
- **Expected:** Log box visible (dark bg, monospace text, ~140dp height)

### S4-04: Cancel Running Job
- **Action:** Tap "CANCEL" button on running job card
- **Expected:** Job cancels, progress stops, card may disappear or show error state

### S4-05: Recent History
- **Action:** After completing a job, observe history section
- **Expected:** "RECENT HISTORY" section header visible
- **Expected:** Completed job appears in list with input name, output path, and status badge
- **Expected:** Status badge shows "DONE" (for successful jobs)

### S4-06: History Error State
- **Action:** If a job fails, observe its entry
- **Expected:** Status badge shows "ERROR" in error color

### S4-07: Multiple History Entries
- **Action:** Run multiple jobs
- **Expected:** All completed jobs appear in reverse chronological order
- **Expected:** List scrolls if more entries than screen height

---

## Screen 5: MoreScreen (route: `more`)

### S5-01: Screen Title
- **Action:** Tap MORE in bottom nav
- **Expected:** "MORE" screen title visible

### S5-02: Metadata Editor Navigation
- **Action:** Observe "METADATA EDITOR" row
- **Expected:** Row with text "METADATA EDITOR" and ">" arrow indicator
- **Action:** Tap the row
- **Expected:** Navigates to Metadata sub-route
- **Expected:** Back arrow or bottom nav still accessible

### S5-03: Presets / History / Settings Label
- **Action:** Observe label below Metadata Editor
- **Expected:** "PRESETS / HISTORY / SETTINGS" text in secondary gray
- **Action:** Tap the label
- **Expected:** No navigation (placeholder — not yet implemented)

---

## Screen 6: GifScreen (route: `gif`)

### S6-01: Screen Title
- **Action:** Navigate to GIF screen (via ConvertScreen GIF tab or bottom nav)
- **Expected:** "GIF (CREATE)" screen title visible

### S6-02: File Drop Zone
- **Action:** Observe file selection area
- **Expected:** "TAP TO SELECT VIDEO OR GIF SOURCE" in secondary gray
- **Action:** Tap the zone
- **Expected:** File picker opens (video/*, image/gif MIME types)
- **Action:** Select a video
- **Expected:** Filename appears in the zone

### S6-03: Output Width Chips
- **Action:** Observe width options
- **Expected:** Chips: SOURCE, 320PX, 480PX, 720PX
- **Expected:** Default is SOURCE
- **Action:** Tap 480PX
- **Expected:** 480PX becomes selected (white border), SOURCE deselects

### S6-04: Frame Rate Tabs
- **Action:** Observe FPS options
- **Expected:** Segmented tabs: 10 FPS, 15 FPS, 24 FPS, 30 FPS
- **Expected:** Default is 15 FPS (or as configured)
- **Action:** Tap 30 FPS
- **Expected:** 30 FPS becomes active (white, bold, underline)

### S6-05: Loop Mode Dropdown
- **Action:** Tap Loop Mode dropdown row
- **Expected:** Dropdown opens with options: INFINITE, ONCE, COUNT
- **Default:** INFINITE
- **Action:** Tap COUNT
- **Expected:** Dropdown closes, row shows "COUNT"
- **Expected:** Loop Count input field appears (only visible when COUNT is selected)

### S6-06: Loop Count Field
- **Action:** With COUNT selected, observe Loop Count field
- **Expected:** Editable text field appears
- **Action:** Enter a number (e.g., "5")
- **Expected:** Field accepts numeric input
- **Expected:** Value is used for `-loop N` FFmpeg flag

### S6-07: Create GIF / Cancel Buttons
- **Action:** Observe bottom buttons
- **Expected:** "CREATE GIF" primary button and "CANCEL" secondary button
- **Action:** Tap CREATE GIF without selecting a file
- **Expected:** No-op or error
- **Action:** Select file, tap CREATE GIF
- **Expected:** Job starts
- **Action:** Tap CANCEL
- **Expected:** Job cancels

---

## Screen 7: WatermarkSubtitleScreen (embedded in ConvertScreen EFFECTS tab)

### S7-01: Screen Title
- **Action:** Navigate to EFFECTS tab in VIDEO mode
- **Expected:** "WATERMARK & SUBTITLES" screen title visible

### S7-02: Source Video Drop Zone
- **Action:** Observe the file selection area
- **Expected:** "SOURCE VIDEO" label, "TAP TO SELECT FILE" in secondary gray
- **Action:** Tap the zone
- **Expected:** File picker opens (video/*)
- **Action:** Select a video
- **Expected:** Filename appears in the zone

### S7-03: Watermark — IMAGE / TEXT / TIMESTAMP Tabs
- **Action:** Observe watermark mode tabs
- **Expected:** Three tabs: IMAGE, TEXT, TIMESTAMP
- **Expected:** IMAGE is selected by default

### S7-04: Watermark — IMAGE Mode
- **Action:** With IMAGE selected, observe controls
- **Expected:** "NO IMAGE SELECTED" text + "SELECT" button
- **Action:** Tap SELECT
- **Expected:** File picker opens (image/*)
- **Action:** Select an image
- **Expected:** Image filename appears, "SELECT" button may change to show selection

### S7-05: Watermark — TEXT Mode
- **Action:** Tap TEXT tab
- **Expected:** Tab switches, IMAGE controls replaced by TEXT controls
- **Expected:** Text input field visible (empty or with placeholder)
- **Action:** Type text (e.g., "WATERMARK")
- **Expected:** Field accepts text input
- **Expected:** Font Size slider visible (12–72 range)
- **Expected:** Color dropdown visible (WHITE, BLACK, RED, YELLOW)

### S7-06: Watermark — TEXT Font Size Slider
- **Action:** Drag Font Size slider
- **Expected:** Value updates from 12 to 72
- **Default:** 24 (or as configured)

### S7-07: Watermark — TEXT Color Dropdown
- **Action:** Tap Color dropdown
- **Expected:** Dropdown opens: WHITE, BLACK, RED, YELLOW
- **Default:** WHITE
- **Action:** Tap RED
- **Expected:** Dropdown closes, row shows "RED"

### S7-08: Watermark — TIMESTAMP Mode
- **Action:** Tap TIMESTAMP tab
- **Expected:** Tab switches, controls change to timestamp-specific
- **Expected:** Time Format dropdown visible (HH:MM:SS, MM:SS, SS)
- **Expected:** Font Size slider visible

### S7-09: Watermark — TIMESTAMP Time Format
- **Action:** Tap Time Format dropdown
- **Expected:** Dropdown opens: HH:MM:SS, MM:SS, SS
- **Default:** HH:MM:SS
- **Action:** Tap SS
- **Expected:** Row shows "SS"

### S7-10: Watermark — TIMESTAMP Font Size
- **Action:** Drag Font Size slider in TIMESTAMP mode
- **Expected:** Value updates from 12 to 72

### S7-11: Watermark — Position Dropdown (shared)
- **Action:** Observe Position dropdown (visible in all watermark modes)
- **Expected:** Default: BOTTOM_RIGHT
- **Action:** Tap Position dropdown
- **Expected:** Dropdown opens with 9 positions: TOP_LEFT, TOP_CENTER, TOP_RIGHT, MIDDLE_LEFT, MIDDLE_CENTER, MIDDLE_RIGHT, BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT
- **Action:** Tap TOP_LEFT
- **Expected:** Row shows "TOP_LEFT"

### S7-12: Watermark — Opacity Slider (shared)
- **Action:** Drag Opacity slider
- **Expected:** Value updates from 0% to 100%
- **Default:** 70%
- **Expected:** Display shows percentage (e.g., "70%")

### S7-13: Subtitles — SOFT / HARD / EXTRACT / REMOVE Tabs
- **Action:** Scroll down to SUBTITLES section
- **Expected:** Four tabs: SOFT, HARD, EXTRACT, REMOVE
- **Expected:** SOFT is selected by default

### S7-14: Subtitles — SOFT Mode
- **Action:** With SOFT selected
- **Expected:** "NO SUBTITLE FILE" text + "SELECT" button
- **Action:** Tap SELECT
- **Expected:** File picker opens (application/x-subrip, text/vtt, application/x-ass)
- **Action:** Select an SRT file
- **Expected:** Subtitle filename appears

### S7-15: Subtitles — HARD Mode
- **Action:** Tap HARD tab
- **Expected:** Tab switches, same file selection UI as SOFT
- **Expected:** "NO SUBTITLE FILE" + "SELECT" (or shows previously selected file)

### S7-16: Subtitles — EXTRACT Mode
- **Action:** Tap EXTRACT tab
- **Expected:** Tab switches, info text visible: "OPERATES ON THE EMBEDDED SUBS..."
- **Expected:** No file selection (extracts from video's embedded subtitles)

### S7-17: Subtitles — REMOVE Mode
- **Action:** Tap REMOVE tab
- **Expected:** Tab switches, info text visible about removing embedded subs
- **Expected:** No file selection

### S7-18: Apply & Export Button
- **Action:** Observe bottom button
- **Expected:** "APPLY & EXPORT" primary button and "CANCEL" secondary button
- **Action:** Tap APPLY & EXPORT without selecting source video
- **Expected:** No-op or error
- **Action:** Select source video, configure watermark/subtitle, tap APPLY & EXPORT
- **Expected:** Job starts — subtitle takes precedence if subtitle file is selected, otherwise watermark is applied

---

## Screen 8: MetadataScreen (route: `metadata`)

### S8-01: Screen Title
- **Action:** Navigate from MoreScreen → METADATA EDITOR
- **Expected:** "METADATA" screen title visible

### S8-02: File Drop Zone
- **Action:** Observe file selection area
- **Expected:** "TAP TO SELECT FILE" in secondary gray
- **Action:** Tap the zone
- **Expected:** File picker opens (video/*, audio/*)
- **Action:** Select a media file
- **Expected:** Filename appears, File Info card populates

### S8-03: File Info Card
- **Action:** After selecting a file, observe info card
- **Expected:** Read-only fields showing: Format (e.g., "MP4"), Bitrate (e.g., "2500 kbps"), Duration (e.g., "00:03:45")
- **Expected:** Values are populated from FFprobe analysis

### S8-04: Editable Tag Fields
- **Action:** Observe tag fields
- **Expected:** Text fields for: Title, Artist, Album, Year, Genre, Comment, Track Number
- **Action:** Tap each field and enter text
- **Expected:** Fields accept text input
- **Expected:** Fields start empty (or with placeholder)

### S8-05: Cover Art (Audio Files)
- **Action:** Select an audio file (e.g., MP3)
- **Expected:** Cover Art section appears (only for audio files)
- **Expected:** "CHANGE" button and "REMOVE" button visible
- **Action:** Tap CHANGE
- **Expected:** File picker opens (image/*)
- **Action:** Select an image
- **Expected:** Cover art is staged for embedding
- **Action:** Tap REMOVE
- **Expected:** Cover art is cleared

### S8-06: Cover Art (Video Files)
- **Action:** Select a video file
- **Expected:** Cover Art section is NOT visible (only shown for audio)

### S8-07: Strip All Metadata Toggle
- **Action:** Observe "STRIP ALL METADATA ON EXPORT" toggle
- **Expected:** Toggle present, default OFF
- **Action:** Tap toggle
- **Expected:** Switches ON — all metadata will be stripped on save
- **Action:** Tap again
- **Expected:** Switches OFF

### S8-08: Save Metadata / Cancel Buttons
- **Action:** Observe bottom buttons
- **Expected:** "SAVE METADATA" primary button and "CANCEL" secondary button
- **Action:** Tap SAVE METADATA without selecting a file
- **Expected:** No-op or error
- **Action:** Select file, edit tags, tap SAVE METADATA
- **Expected:** Job starts — metadata is written to the file
- **Action:** Tap CANCEL
- **Expected:** Job cancels or navigates back

---

## Cross-Screen Navigation Tests

### NAV-01: Bottom Nav — All Screens Load
- **Action:** Tap each bottom nav item sequentially: CONVERT → TRIM → MERGE → BATCH → MORE
- **Expected:** Each screen loads without crash, correct title visible
- **Expected:** Bottom nav highlights the active screen

### NAV-02: Bottom Nav — Return to Convert
- **Action:** Navigate to TRIM, then tap CONVERT
- **Expected:** Returns to ConvertScreen with previous state preserved (if any)

### NAV-03: Tab Bar Round-Trip
- **Action:** In ConvertScreen, tap VIDEO → AUDIO → EFFECTS → VIDEO
- **Expected:** Each tab loads its content, no crash, no blank screen
- **Expected:** AUDIO mode disables EFFECTS tab

### NAV-04: Sub-Route Navigation
- **Action:** From MoreScreen, tap METADATA EDITOR
- **Expected:** Navigates to MetadataScreen
- **Action:** Tap bottom nav CONVERT
- **Expected:** Returns to ConvertScreen (deep link out of sub-route)

### NAV-05: GIF Sub-Route
- **Action:** From ConvertScreen, tap GIF tab
- **Expected:** Navigates to GifScreen
- **Action:** Tap bottom nav CONVERT
- **Expected:** Returns to ConvertScreen

---

## Error State Tests

### ERR-01: No File Selected — Convert
- **Action:** Tap CONVERT without selecting any file
- **Expected:** No crash, error message or no-op

### ERR-02: No File Selected — Trim
- **Action:** Tap TRIM FILE without selecting any file
- **Expected:** No crash, error message or no-op

### ERR-03: No File Selected — Merge
- **Action:** Tap MERGE without adding any files
- **Expected:** No crash, error message or no-op

### ERR-04: No File Selected — GIF
- **Action:** Tap CREATE GIF without selecting a file
- **Expected:** No crash, error message or no-op

### ERR-05: No File Selected — Watermark/Subtitle
- **Action:** Tap APPLY & EXPORT without selecting source video
- **Expected:** No crash, error message or no-op

### ERR-06: No File Selected — Metadata
- **Action:** Tap SAVE METADATA without selecting a file
- **Expected:** No crash, error message or no-op

### ERR-07: Invalid Timecode in Trim
- **Action:** Enter invalid timecode (e.g., "99:99:99") in Trim start field
- **Expected:** No crash, field may reject or show error

### ERR-08: Start > End in Trim
- **Action:** Set start time after end time
- **Expected:** No crash, duration may show negative or zero

---

## Regression Tests (from v0.3.2 Fix)

### REG-01: EFFECTS Tab No Crash
- **Action:** Tap EFFECTS tab in VIDEO mode
- **Expected:** WatermarkSubtitleScreen renders fully, no `IllegalStateException`
- **Expected:** Both WATERMARK and SUBTITLES sections visible

### REG-02: EFFECTS Tab Round-Trip
- **Action:** VIDEO → EFFECTS → VIDEO → EFFECTS
- **Expected:** No crash on any transition, content loads correctly each time

### REG-03: App Launch
- **Action:** Force-stop app, relaunch
- **Expected:** App starts, shows ConvertScreen with full navigation
- **Expected:** No bare "FORMAT FACTORY" title without navigation (was the old bug)

---

## Test Execution Protocol

### Prerequisites
1. Device connected via wireless ADB: `adb connect 192.168.34.52:5555`
2. App installed: `adb -s $DEVICE install -r app/build/outputs/apk/debug/app-debug.apk`
3. App launched: `adb -s $DEVICE shell am start -n com.musadabwe.formatfactory/.MainActivity`

### For Each Test
1. `adb -s $DEVICE shell input tap X Y` — perform the action
2. `sleep 1` — wait for UI to settle
3. `adb -s $DEVICE shell uiautomator dump /sdcard/ui.xml` — capture UI state
4. `adb -s $DEVICE shell cat /sdcard/ui.xml | python3 -c "..."` — parse and verify

### Crash Detection
- After each test block: `adb -s $DEVICE logcat -d -t 100 --pid=$(adb -s $DEVICE shell pidof com.musadabwe.formatfactory) | grep -iE "FATAL|crash|Exception"`
- Zero crashes = PASS

### Report Format
```
TEST-ID: Description — PASS/FAIL
  Action: ...
  Expected: ...
  Actual: ...
  Notes: ...
```

---

## Test Matrix Summary

| Screen | Elements | Tests | Priority |
|---|---|---|---|
| ConvertScreen | 22 | S1-01..S1-22 | HIGH |
| TrimScreen | 9 | S2-01..S2-09 | HIGH |
| MergeScreen | 11 | S3-01..S3-11 | HIGH |
| BatchScreen | 7 | S4-01..S4-07 | MEDIUM |
| MoreScreen | 3 | S5-01..S5-03 | LOW |
| GifScreen | 7 | S6-01..S6-07 | MEDIUM |
| WatermarkSubtitle | 18 | S7-01..S7-18 | HIGH |
| MetadataScreen | 8 | S8-01..S8-08 | HIGH |
| Navigation | 5 | NAV-01..NAV-05 | HIGH |
| Error States | 8 | ERR-01..ERR-08 | MEDIUM |
| Regression | 3 | REG-01..REG-03 | CRITICAL |
| **TOTAL** | **93** | **101** | |
