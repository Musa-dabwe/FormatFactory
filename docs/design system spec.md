The **Format Factory** Android UI Kit delivers a dark, terminal-inspired design system based on KDE Material Dark aesthetics. It relies on sharp geometry, zero border radii, strict typography, and monochrome functional contrast.
## 1. Design System Specification
### Color Palette
| Role | Hex Code | Usage |
|---|---|---|
| **Background** | #1B1B1B | Screen base background |
| **Card / Surface** | #232323 | Cards, top app bar, bottom navigation |
| **Elevated Input / Active** | #2C2C2C | Text fields, chip backgrounds, log box elements |
| **Border / Divider** | #3A3A3A | Card borders, horizontal dividers, tab separators |
| **Primary Text** | #FFFFFF | Titles, selected state text, active values |
| **Secondary Text** | #9E9E9E | Labels, placeholders, inactive states, hints |
| **Accent / Indicator** | #FFFFFF | Focus lines, active tabs, progress fills |
| **Error** | #CF6679 | Error state borders, destructive buttons, error badges |
### Typography Rules
 * **Font Family**: System Sans-Serif (Roboto / sans-serif-medium / monospace for logs).
 * **Section Headers**: 11sp • Uppercase • #9E9E9E • Wide letter-spacing (2dp).
 * **Screen Titles**: 18sp • Uppercase Bold • #FFFFFF.
 * **Body & Values**: 14sp • Regular • #FFFFFF.
 * **Hints & Subtitles**: 12sp • Regular • #9E9E9E.
 * **Icons**: **None**. All controls and navigational elements use uppercase plain text.
### UI Components
#### Buttons
 * **Primary Action**: Flat rectangle • #FFFFFF background • #000000 Bold Uppercase text • 0dp corner radius • Height 48dp.
 * **Secondary Action**: Flat rectangle • #2C2C2C background • 1dp border #3A3A3A • #FFFFFF text • 0dp corner radius • Height 48dp.
 * **Destructive Action**: Flat rectangle • #2C2C2C background • 1dp border #CF6679 • #CF6679 text • 0dp corner radius • Height 48dp.
#### Controls & Inputs
 * **Text Field**: Flat rectangle #2C2C2C • Placeholder #9E9E9E • Input text #FFFFFF • 1dp #FFFFFF bottom border when focused • 0dp corner radius.
 * **Dropdown Row**: Flat #232323 surface • Label #9E9E9E on left • Selected value #FFFFFF • Grey arrow character v or > on right.
 * **Slider**: 2dp flat track #3A3A3A • #FFFFFF filled progress • Square 12x12dp #FFFFFF thumb • Label left #9E9E9E, Value right #FFFFFF.
 * **Toggle**: Label #9E9E9E left • Rectangular pill right • **Off**: #3A3A3A pill • **On**: #FFFFFF pill with #1B1B1B inner indicator.
 * **Checkbox**: 16x16dp flat square border #3A3A3A • Filled #FFFFFF when checked.
 * **Segmented Tabs**: Flat row • Active tab #FFFFFF text with 2dp #FFFFFF bottom line • Inactive tabs #9E9E9E text • No background color fill.
#### Cards & Lists
 * **Card Container**: Flat #232323 rectangle • 1dp #3A3A3A border • 16dp inner padding • 0dp radius • 0dp elevation.
 * **List Item**: Full-width #232323 surface • 1dp #3A3A3A bottom divider • Active item adds 1dp #FFFFFF border on all sides.
 * **Error Row**: 2dp #CF6679 left border overlay.
 * **Status Badges**:
   * DONE: #FFFFFF text on #2C2C2C background.
   * QUEUE: #9E9E9E text on #2C2C2C background.
   * ERROR: #CF6679 text on #2C2C2C background.
## 2. Screen Specifications & Layout Architecture
### Screen 1: Convert (Main Workspace)
 1. **Top App Bar**:
   * Left: FORMAT FACTORY
   * Right: PRESETS | SETTINGS
 2. **File Drop / Input Zone**:
   * Rectangular #2C2C2C zone with 1dp #3A3A3A dashed border.
   * Text centered: TAP TO SELECT FILE OR DROP MEDIA HERE
 3. **Segmented Mode Selector**:
   * Tabs: VIDEO [Active] | AUDIO | IMAGE | GIF
 4. **Output Format Chips**:
   * Section Header: OUTPUT FORMAT
   * Chips: [ MP4 ] (Active, 1dp #FFFFFF border) | [ MKV ] | [ AVI ] | [ MOV ] | [ WEBM ]
 5. **Video Settings Card**:
   * Dropdown: CODEC -> H.264 (LIBX264)
   * Dropdown: RESOLUTION -> 1080P (1920X1080)
   * Slider: CRF QUALITY -> 23
   * Slider: BITRATE (KBPS) -> 2000
   * Toggle: TWO-PASS ENCODING [Off]
   * Toggle: HARDWARE ACCELERATION [On]
 6. **Primary Button (Sticky Bottom)**:
   * CONVERT NOW (#FFFFFF fill, #000000 text)
### Screen 2: Trim & Cut
 1. **Top App Bar**: TRIM & CUT
 2. **Video Preview Area**:
   * Rectangular #2C2C2C zone, 1dp #3A3A3A solid border.
   * Centered text: PREVIEW STREAM [00:02:14 / 00:08:42]
 3. **Waveform Timeline Component**:
   * #2C2C2C flat container, 56dp height.
   * #3A3A3A vertical bars across width.
   * Trim overlay: #333333 fill between handles.
   * Handles: 2dp #FFFFFF vertical lines at 00:01:30 (left) and 00:06:00 (right).
 4. **Timecode Fields**:
   * Text inputs side-by-side: START: 00:01:30 | END: 00:06:00 | DURATION: 04:30
 5. **Mode Toggle**:
   * Segmented Tab: FAST (STREAM COPY) [Active] | PRECISE (RE-ENCODE)
 6. **Action Bar**:
   * Secondary Button: PREVIEW
   * Primary Button: TRIM FILE
### Screen 3: Batch Queue
 1. **Top App Bar**: BATCH QUEUE | Right actions: CLEAR | ADD JOB
 2. **Active Item Row (Running Job)**:
   * Status Badge: RUNNING
   * Label: DOCUMENTARY_RAW.MP4 -> MP4 1080P
   * Progress Bar: 4dp track #3A3A3A, fill #FFFFFF (63%).
   * Monospaced Log Output Box (#111111 background):
     ```
     frame= 1890 fps=28.4 q=23.0 size= 14520kB
     time=00:01:03.00 bitrate=1886.4kbits/s speed=0.947x
     
     ```
   * Action: Destructive Button CANCEL
 3. **Queued Item Row**:
   * Status Badge: QUEUE
   * Label: PODCAST_EP12.WAV -> MP3 192k
 4. **Completed Item Row**:
   * Status Badge: DONE
   * Label: INTERVIEW_CUT.MP4 -> TRIMMED (4.3 MB)
 5. **Failed Item Row**:
   * Error Row style (2dp #CF6679 left line)
   * Status Badge: ERROR
   * Label: CORRUPT_FILE.AVI
   * Subtitle: Invalid data found when processing input stream
### Screen 4: Bottom Navigation Architecture
The bottom navigation bar is fixed across all primary screens:
```
+-------------------------------------------------------+
|  CONVERT  |   TRIM   |  MERGE   |  BATCH   |   MORE   |
+-------------------------------------------------------+

```
 * **Surface**: Flat #232323 rectangle
 * **Top Border**: 1dp #3A3A3A
 * **Active Tab**: Bold #FFFFFF text (CONVERT)
 * **Inactive Tabs**: Regular #9E9E9E text
